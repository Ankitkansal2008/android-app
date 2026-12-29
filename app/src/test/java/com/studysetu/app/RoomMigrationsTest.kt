package com.studysetu.app

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Executes every Room migration (1→2, 2→3, 3→4, 4→5, 5→6, 6→7, and full chain 1→7)
 * on a real SQLite database under Robolectric, validating every resulting table, column,
 * nullability, primary key, and index against the exported Room schema JSON files in app/schemas/.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomMigrationsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    private fun schemaFile(version: Int): File {
        val relative = "schemas/com.studysetu.app.data.local.StudySetuDatabase/$version.json"
        val candidates = listOf(File(relative), File("app/$relative"))
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate exported Room schema $version.json from ${File(".").absolutePath}")
    }

    private fun loadSchemaJson(version: Int): JSONObject =
        JSONObject(schemaFile(version).readText()).getJSONObject("database")

    private fun openEmptyDb(name: String, version: Int): SupportSQLiteDatabase {
        context.deleteDatabase(name)
        val callback = object : SupportSQLiteOpenHelper.Callback(version) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                // Schema is populated explicitly from the exported JSON
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(callback)
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
    }

    private fun createSchema(db: SupportSQLiteDatabase, version: Int) {
        val entities = loadSchemaJson(version).getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")
            val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
            db.execSQL(createSql)
            val indices = entity.optJSONArray("indices")
            if (indices != null) {
                for (j in 0 until indices.length()) {
                    val idxSql = indices.getJSONObject(j)
                        .getString("createSql")
                        .replace("\${TABLE_NAME}", tableName)
                    db.execSQL(idxSql)
                }
            }
        }
        db.version = version
    }

    private fun runAndValidate(
        name: String,
        fromVersion: Int,
        toVersion: Int,
        vararg migrations: Migration,
        seed: (SupportSQLiteDatabase) -> Unit = {}
    ): SupportSQLiteDatabase {
        val db = openEmptyDb(name, fromVersion)
        createSchema(db, fromVersion)
        seed(db)

        migrations.forEach { migration ->
            migration.migrate(db)
        }
        db.version = toVersion

        validateAgainstSchema(db, toVersion)
        return db
    }

    private fun validateAgainstSchema(db: SupportSQLiteDatabase, version: Int) {
        val entities = loadSchemaJson(version).getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")

            // Verify columns (name, type, notNull, primaryKey)
            val actualCols = mutableMapOf<String, Triple<String, Boolean, Boolean>>()
            db.query("PRAGMA table_info(`$tableName`)").use { c ->
                while (c.moveToNext()) {
                    val colName = c.getString(c.getColumnIndexOrThrow("name"))
                    val colType = c.getString(c.getColumnIndexOrThrow("type")).uppercase()
                    val notNull = c.getInt(c.getColumnIndexOrThrow("notnull")) == 1
                    val isPk = c.getInt(c.getColumnIndexOrThrow("pk")) > 0
                    actualCols[colName] = Triple(colType, notNull, isPk)
                }
            }
            assertTrue("Table $tableName missing after migration to v$version", actualCols.isNotEmpty())

            val expectedFields = entity.getJSONArray("fields")
            val pkCols = mutableSetOf<String>()
            val pkObj = entity.getJSONObject("primaryKey").getJSONArray("columnNames")
            for (k in 0 until pkObj.length()) pkCols.add(pkObj.getString(k))

            for (f in 0 until expectedFields.length()) {
                val field = expectedFields.getJSONObject(f)
                val colName = field.getString("columnName")
                val affinity = field.getString("affinity").uppercase()
                val notNull = field.optBoolean("notNull", false)
                val actual = actualCols[colName]
                    ?: error("Missing column $tableName.$colName in v$version")
                assertEquals("Type mismatch on $tableName.$colName", affinity, actual.first)
                if (colName !in pkCols) {
                    assertEquals("Nullability mismatch on $tableName.$colName", notNull, actual.second)
                }
                assertEquals("PK mismatch on $tableName.$colName", colName in pkCols, actual.third)
            }

            // Verify expected indices (name, unique, columns)
            val actualIndices = mutableMapOf<String, Pair<Boolean, List<String>>>()
            db.query("PRAGMA index_list(`$tableName`)").use { c ->
                while (c.moveToNext()) {
                    val idxName = c.getString(c.getColumnIndexOrThrow("name"))
                    val unique = c.getInt(c.getColumnIndexOrThrow("unique")) == 1
                    val idxCols = mutableListOf<String>()
                    db.query("PRAGMA index_info(`$idxName`)").use { ic ->
                        while (ic.moveToNext()) {
                            idxCols.add(ic.getString(ic.getColumnIndexOrThrow("name")))
                        }
                    }
                    actualIndices[idxName] = unique to idxCols
                }
            }

            val expectedIndices = entity.optJSONArray("indices")
            if (expectedIndices != null) {
                for (j in 0 until expectedIndices.length()) {
                    val idx = expectedIndices.getJSONObject(j)
                    val idxName = idx.getString("name")
                    val unique = idx.getBoolean("unique")
                    val colsArr = idx.getJSONArray("columnNames")
                    val expectedCols = (0 until colsArr.length()).map { colsArr.getString(it) }
                    val actual = actualIndices[idxName]
                        ?: error("Missing index $idxName on $tableName in v$version")
                    assertEquals("Unique flag mismatch on $idxName", unique, actual.first)
                    assertEquals("Columns mismatch on $idxName", expectedCols, actual.second)
                }
            }
        }
    }

    @Test
    fun migrate1To2_addsTargetPercentageAndGpaEntries() {
        val db = runAndValidate("mig_1_2.db", 1, 2, StudySetuDatabase.MIGRATION_1_2) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits) VALUES (1, 'OS', 'Dr A', 4)")
        }
        db.query("SELECT targetPercentage FROM subjects WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(75, c.getInt(0))
        }
        db.execSQL("INSERT INTO gpa_entries (semester, subjectName, credits, gradeLabel, gradePoint) VALUES (1, 'OS', 4, 'O', 10)")
        db.close()
    }

    @Test
    fun migrate2To3_addsStudyPlanSessionsTable() {
        val db = runAndValidate("mig_2_3.db", 2, 3, StudySetuDatabase.MIGRATION_2_3)
        db.execSQL("INSERT INTO study_plan_sessions (dateEpochDay, subjectName, topic, minutes, isDone, createdAtMillis) VALUES (20813, 'OS', 'Scheduling', 60, 0, 1)")
        db.close()
    }

    @Test
    fun migrate3To4_addsStudySessionsAndSyllabusChapters() {
        val db = runAndValidate("mig_3_4.db", 3, 4, StudySetuDatabase.MIGRATION_3_4) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits, targetPercentage) VALUES (1, 'OS', '', 4, 75)")
        }
        db.execSQL("INSERT INTO study_sessions (subjectId, subjectName, modeLabel, durationMinutes, dateEpochDay, completedAtMillis) VALUES (1, 'OS', '25/5', 25, 20813, 1)")
        db.execSQL("INSERT INTO syllabus_chapters (subjectId, title, isDone, createdAtMillis) VALUES (1, 'Threads', 0, 1)")
        db.close()
    }

    @Test
    fun migrate4To5_addsQuizAndFlashcardTables() {
        val db = runAndValidate("mig_4_5.db", 4, 5, StudySetuDatabase.MIGRATION_4_5)
        db.execSQL("INSERT INTO quizzes (id, title, subjectName, chapterName, totalQuestions, lastScore, createdAtMillis) VALUES (1, 'Q', 'OS', 'Ch1', 5, NULL, 1)")
        db.execSQL("INSERT INTO quiz_questions (quizId, question, optionA, optionB, optionC, optionD, correctIndex, explanation, lastSelectedIndex) VALUES (1, 'Q?', 'A', 'B', 'C', 'D', 0, 'Exp', NULL)")
        db.execSQL("INSERT INTO flashcard_decks (id, title, subjectName, sourceLabel, createdAtMillis) VALUES (1, 'D', 'OS', 'Notes', 1)")
        db.execSQL("INSERT INTO flashcards (deckId, front, back, status) VALUES (1, 'F', 'B', 'UNSEEN')")
        db.close()
    }

    @Test
    fun migrate5To6_addsRevisionItemsAndChatMessages() {
        val db = runAndValidate("mig_5_6.db", 5, 6, StudySetuDatabase.MIGRATION_5_6) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits, targetPercentage) VALUES (1, 'OS', '', 4, 75)")
            it.execSQL("INSERT INTO syllabus_chapters (id, subjectId, title, isDone, createdAtMillis) VALUES (1, 1, 'Deadlocks', 1, 1)")
        }
        db.execSQL("INSERT INTO revision_items (chapterId, subjectId, chapterTitle, subjectName, intervalDays, dueDateEpochDay, isDone, completedAtMillis) VALUES (1, 1, 'Deadlocks', 'OS', 1, 20814, 0, NULL)")
        db.execSQL("INSERT INTO chat_messages (role, content, subjectTag, createdAtMillis) VALUES ('user', 'Hi', 'OS', 1)")
        db.close()
    }

    @Test
    fun migrate6To7_deduplicatesAttendanceAndEnforcesUniqueIndex() {
        val db = runAndValidate("mig_6_7.db", 6, 7, StudySetuDatabase.MIGRATION_6_7) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits, targetPercentage) VALUES (1, 'Subject 1', '', 4, 75)")
            it.execSQL("INSERT INTO attendance_records (id, subjectId, dateEpochDay, isPresent) VALUES (1, 1, 20813, 1)")
            it.execSQL("INSERT INTO attendance_records (id, subjectId, dateEpochDay, isPresent) VALUES (2, 1, 20813, 0)")
            it.execSQL("INSERT INTO attendance_records (id, subjectId, dateEpochDay, isPresent) VALUES (3, 1, 20813, 1)")
            it.execSQL("INSERT INTO attendance_records (id, subjectId, dateEpochDay, isPresent) VALUES (4, 1, 20813, 0)")
            it.execSQL("INSERT INTO attendance_records (id, subjectId, dateEpochDay, isPresent) VALUES (5, 1, 20813, 1)")
        }

        db.query("SELECT id, isPresent FROM attendance_records WHERE subjectId = 1 AND dateEpochDay = 20813").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals(5, c.getInt(0))
            assertEquals(1, c.getInt(1))
        }

        var constraintFailed = false
        try {
            db.execSQL("INSERT INTO attendance_records (subjectId, dateEpochDay, isPresent) VALUES (1, 20813, 0)")
        } catch (_: SQLiteConstraintException) {
            constraintFailed = true
        }
        assertTrue("Expected unique constraint on (subjectId, dateEpochDay)", constraintFailed)
        db.close()
    }

    @Test
    fun migrate7To8_addsInternalMarksAndArchivedSemesters() {
        val db = runAndValidate("mig_7_8.db", 7, 8, StudySetuDatabase.MIGRATION_7_8) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits, targetPercentage) VALUES (1, 'DBMS', 'Dr C', 4, 75)")
        }
        db.execSQL(
            "INSERT INTO internal_marks (subjectId, test1, test1Max, test2, test2Max, assignment, assignmentMax, updatedAtMillis) " +
                "VALUES (1, 18.0, 20.0, 17.5, 20.0, 9.0, 10.0, 100)"
        )
        var duplicateFailed = false
        try {
            db.execSQL(
                "INSERT INTO internal_marks (subjectId, test1, test1Max, test2, test2Max, assignment, assignmentMax, updatedAtMillis) " +
                    "VALUES (1, 15.0, 20.0, NULL, 20.0, NULL, 10.0, 200)"
            )
        } catch (_: SQLiteConstraintException) {
            duplicateFailed = true
        }
        assertTrue("Expected unique constraint on internal_marks.subjectId", duplicateFailed)

        db.execSQL(
            "INSERT INTO archived_semesters (name, semesterNumber, archivedAtMillis, sgpa, cgpa, overallAttendancePercent, overallMarksPercent, subjectsJson, gpaEntriesJson) " +
                "VALUES ('Sem 3', 3, 1000, 8.5, 8.4, 82.0, 88.0, '[]', '[]')"
        )
        db.close()
    }

    @Test
    fun migrate8To9_addsSubjectNotesTable() {
        val db = runAndValidate("mig_8_9.db", 8, 9, StudySetuDatabase.MIGRATION_8_9) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits, targetPercentage) VALUES (1, 'OS', 'Dr D', 4, 75)")
        }
        db.execSQL(
            "INSERT INTO subject_notes (subjectId, title, content, updatedAtMillis) " +
                "VALUES (1, 'Deadlocks', 'Mutual exclusion, hold and wait...', 1000)"
        )
        db.query("SELECT title, content FROM subject_notes WHERE subjectId = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Deadlocks", c.getString(0))
            assertTrue(c.getString(1).contains("Mutual exclusion"))
        }
        db.close()
    }

    @Test
    fun migrate9To10_addsNoteAttachmentsTable() {
        val db = runAndValidate("mig_9_10.db", 9, 10, StudySetuDatabase.MIGRATION_9_10) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits, targetPercentage) VALUES (1, 'OS', 'Dr D', 4, 75)")
            it.execSQL("INSERT INTO subject_notes (id, subjectId, title, content, updatedAtMillis) VALUES (1, 1, 'Deadlocks', 'Notes', 1000)")
        }
        db.execSQL(
            "INSERT INTO note_attachments (noteId, displayName, mimeType, localPath, sizeBytes, createdAtMillis) " +
                "VALUES (1, 'diagram.png', 'image/png', '/tmp/diagram.png', 2048, 2000)"
        )
        db.query("SELECT displayName, mimeType, sizeBytes FROM note_attachments WHERE noteId = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("diagram.png", c.getString(0))
            assertEquals("image/png", c.getString(1))
            assertEquals(2048L, c.getLong(2))
        }
        db.close()
    }

    @Test
    fun migrate10To11_addsExtractedTextColumns() {
        val db = runAndValidate("mig_10_11.db", 10, 11, StudySetuDatabase.MIGRATION_10_11) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits, targetPercentage) VALUES (1, 'DBMS', 'Dr E', 4, 75)")
            it.execSQL("INSERT INTO subject_notes (id, subjectId, title, content, updatedAtMillis) VALUES (1, 1, 'Joins', 'Inner join basics', 1000)")
            it.execSQL(
                "INSERT INTO note_attachments (id, noteId, displayName, mimeType, localPath, sizeBytes, createdAtMillis) " +
                    "VALUES (1, 1, 'joins.pptx', 'application/vnd.openxmlformats-officedocument.presentationml.presentation', '/tmp/joins.pptx', 4096, 2000)"
            )
        }
        db.query("SELECT title, extractedText FROM subject_notes WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Joins", c.getString(0))
            assertEquals("", c.getString(1))
        }
        db.query("SELECT displayName, extractedText FROM note_attachments WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("joins.pptx", c.getString(0))
            assertEquals("", c.getString(1))
        }
        db.execSQL("UPDATE subject_notes SET extractedText = 'Natural join matches common columns' WHERE id = 1")
        db.query("SELECT extractedText FROM subject_notes WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Natural join matches common columns", c.getString(0))
        }
        db.close()
    }

    @Test
    fun migrate1To11_fullChainPreservesData() {
        val db = runAndValidate(
            "mig_1_11.db",
            1,
            11,
            StudySetuDatabase.MIGRATION_1_2,
            StudySetuDatabase.MIGRATION_2_3,
            StudySetuDatabase.MIGRATION_3_4,
            StudySetuDatabase.MIGRATION_4_5,
            StudySetuDatabase.MIGRATION_5_6,
            StudySetuDatabase.MIGRATION_6_7,
            StudySetuDatabase.MIGRATION_7_8,
            StudySetuDatabase.MIGRATION_8_9,
            StudySetuDatabase.MIGRATION_9_10,
            StudySetuDatabase.MIGRATION_10_11
        ) {
            it.execSQL("INSERT INTO subjects (id, name, teacher, credits) VALUES (1, 'DSA', 'Dr B', 4)")
            it.execSQL("INSERT INTO attendance_records (id, subjectId, dateEpochDay, isPresent) VALUES (1, 1, 20810, 1)")
            it.execSQL("INSERT INTO attendance_records (id, subjectId, dateEpochDay, isPresent) VALUES (2, 1, 20810, 0)")
        }

        db.query("SELECT name, teacher, targetPercentage FROM subjects WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("DSA", c.getString(0))
            assertEquals("Dr B", c.getString(1))
            assertEquals(75, c.getInt(2))
        }
        db.query("SELECT id, isPresent FROM attendance_records WHERE subjectId = 1").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals(2, c.getInt(0))
            assertEquals(0, c.getInt(1))
        }
        db.close()
    }
}
