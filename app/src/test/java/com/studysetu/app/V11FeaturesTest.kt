package com.studysetu.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.backup.BackupManager
import com.studysetu.app.backup.BackupValidationResult
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.local.entity.InternalMarkEntity
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.practice.FlashcardDraft
import com.studysetu.app.practice.QuizQuestionDraft
import com.studysetu.app.util.ArchivedSubjectSnapshot
import com.studysetu.app.util.MarksCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V11FeaturesTest {

    private lateinit var context: Context
    private lateinit var db: StudySetuDatabase
    private lateinit var repository: StudyRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = StudyPreferences(context)
        val scheduler = ReminderScheduler(context, db, prefs)
        repository = StudyRepository(db, prefs, scheduler)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // --- MarksCalculator ---

    @Test
    fun marksCalculator_computesPartialAndFullSummariesAndOverallAverage() {
        assertNull(MarksCalculator.summarizeSubjectMark(null))
        assertNull(MarksCalculator.summarizeSubjectMark(InternalMarkEntity(subjectId = 1)))

        val partial = InternalMarkEntity(
            subjectId = 1,
            test1 = 15.0,
            test1Max = 20.0,
            test2 = null,
            test2Max = 20.0,
            assignment = 9.0,
            assignmentMax = 10.0
        )
        val s1 = MarksCalculator.summarizeSubjectMark(partial)
        assertNotNull(s1)
        assertEquals(24.0, s1!!.scored, 0.001)
        assertEquals(30.0, s1.maxTotal, 0.001)
        assertEquals(80.0f, s1.percent, 0.01f)
        assertEquals(2, s1.componentsCount)

        val full = InternalMarkEntity(
            subjectId = 2,
            test1 = 18.0,
            test1Max = 20.0,
            test2 = 16.0,
            test2Max = 20.0,
            assignment = 6.0,
            assignmentMax = 10.0
        )
        val s2 = MarksCalculator.summarizeSubjectMark(full)
        assertEquals(80.0f, s2!!.percent, 0.01f)

        val customMax = InternalMarkEntity(
            subjectId = 3,
            test1 = 25.0,
            test1Max = 25.0
        )
        val overall = MarksCalculator.overallAveragePercent(listOf(partial, full, customMax))
        assertNotNull(overall)
        assertEquals((80.0f + 80.0f + 100.0f) / 3f, overall!!, 0.01f)
    }

    @Test
    fun marksCalculator_formatScoreAndArchiveJsonRoundTrip() {
        assertEquals("18", MarksCalculator.formatScore(18.0))
        assertEquals("17.5", MarksCalculator.formatScore(17.5))

        val original = listOf(
            ArchivedSubjectSnapshot(
                name = "Algorithms",
                teacher = "Teacher A",
                credits = 4,
                targetPercentage = 75,
                presentCount = 9,
                totalCount = 10,
                attendancePercent = 90.0f,
                test1 = 17.5,
                test1Max = 20.0,
                test2 = null,
                test2Max = 20.0,
                assignment = 9.0,
                assignmentMax = 10.0,
                marksPercent = 88.3f
            )
        )
        val decoded = MarksCalculator.decodeArchivedSubjects(MarksCalculator.encodeArchivedSubjects(original))
        assertEquals(1, decoded.size)
        assertEquals("Algorithms", decoded[0].name)
        assertEquals(9, decoded[0].presentCount)
        assertEquals(17.5, decoded[0].test1!!, 0.001)
        assertNull(decoded[0].test2)
        assertEquals(9.0, decoded[0].assignment!!, 0.001)
    }

    // --- InternalMarkDao unique constraint ---

    @Test
    fun internalMarkUpsert_updatesExistingSubjectRowWithoutDuplicates() = runTest {
        val subjId = repository.addSubject("Operating Systems", "Teacher B", 4)
        repository.upsertInternalMark(subjId, 14.0, 20.0, null, 20.0, 8.0, 10.0)
        repository.upsertInternalMark(subjId, 16.0, 20.0, 18.0, 20.0, 9.0, 10.0)

        val marks = repository.observeInternalMarks().first()
        assertEquals(1, marks.size)
        assertEquals(16.0, marks[0].test1!!, 0.001)
        assertEquals(18.0, marks[0].test2!!, 0.001)
        assertEquals(9.0, marks[0].assignment!!, 0.001)
    }

    // --- Semester Archive ---

    @Test
    fun archiveCurrentSemester_snapshotsDataAndClearsActiveTables() = runTest {
        val today = LocalDate.now()
        val s1 = repository.addSubject("DBMS", "Teacher A", 4)
        val s2 = repository.addSubject("Networks", "Teacher B", 3)
        repository.addTimetableEntry(s1, 1, 540, 600, "Room 101")
        repository.markAttendance(s1, today.minusDays(1), true, today = today)
        repository.markAttendance(s1, today, false, today = today)
        repository.markAttendance(s2, today, true, today = today)
        repository.upsertInternalMark(s1, 18.0, 20.0, 16.0, 20.0, 9.0, 10.0) // 43/50 = 86%
        repository.upsertInternalMark(s2, 15.0, 20.0, null, 20.0, null, 10.0) // 15/20 = 75%
        repository.addExam(s1, today.plusDays(10), ExamType.END_SEM)
        repository.addTask("Assignment 1", s1, today.plusDays(2))
        repository.addGpaEntry(3, "DBMS", 4, "A+", 9)
        repository.addGpaEntry(3, "Networks", 3, "A", 8)

        val archiveId = repository.archiveCurrentSemesterAndStartNew(
            archiveName = "Semester 3 (Sample)",
            semesterNumber = 3,
            keepGpaHistory = true
        )
        assertTrue(archiveId > 0L)

        // Active semester tables cleared
        assertTrue(repository.observeSubjects().first().isEmpty())
        assertTrue(repository.observeAllTimetable().first().isEmpty())
        assertTrue(repository.observeAllAttendanceRecords().first().isEmpty())
        assertTrue(repository.observeInternalMarks().first().isEmpty())
        assertTrue(repository.observeExams().first().isEmpty())
        assertTrue(repository.observeTasks().first().isEmpty())
        // GPA kept because keepGpaHistory = true
        assertEquals(2, repository.observeGpaEntries().first().size)

        val archives = repository.observeArchivedSemesters().first()
        assertEquals(1, archives.size)
        val arch = archives[0]
        assertEquals("Semester 3 (Sample)", arch.name)
        assertEquals(3, arch.semesterNumber)
        assertEquals(66.67f, arch.overallAttendancePercent!!, 0.2f)
        assertEquals(80.5f, arch.overallMarksPercent!!, 0.2f)
        assertEquals((4 * 9 + 3 * 8) / 7f, arch.sgpa!!, 0.01f)
        assertEquals(arch.sgpa!!, arch.cgpa!!, 0.01f)

        val archivedSubjects = MarksCalculator.decodeArchivedSubjects(arch.subjectsJson)
        assertEquals(2, archivedSubjects.size)
        val dbmsSnap = archivedSubjects.first { it.name == "DBMS" }
        assertEquals(1, dbmsSnap.presentCount)
        assertEquals(2, dbmsSnap.totalCount)
        assertEquals(86.0f, dbmsSnap.marksPercent!!, 0.1f)

        // Archiving again with keepGpaHistory = false clears GPA entries too
        repository.archiveCurrentSemesterAndStartNew(
            archiveName = "Semester 4",
            semesterNumber = 4,
            keepGpaHistory = false
        )
        assertTrue(repository.observeGpaEntries().first().isEmpty())
        assertEquals(2, repository.observeArchivedSemesters().first().size)
    }

    // --- Backup & Restore ---

    @Test
    fun backupExportValidateAndRestore_roundTripsAllTables() = runTest {
        val today = LocalDate.now()
        val s1 = repository.addSubject("Subject 1", "Teacher A", 4)
        repository.addTimetableEntry(s1, 1, 540, 600, "R-1")
        repository.markAttendance(s1, today, true, today = today)
        repository.addExam(s1, today.plusDays(5), ExamType.INTERNAL)
        repository.addTask("Read Chapter 1", s1, today.plusDays(1))
        repository.addGpaEntry(1, "Subject 1", 4, "O", 10)
        repository.logCompletedStudySession(s1, "Subject 1", "25/5", 25, today)
        val ch1 = repository.addSyllabusChapter(s1, "Chapter 1")
        repository.setSyllabusChapterDone(ch1, true)
        repository.upsertInternalMark(s1, 19.0, 20.0, 17.0, 20.0, 9.0, 10.0)
        repository.saveGeneratedQuiz(
            "Subject 1",
            "Chapter 1",
            listOf(
                QuizQuestionDraft(
                    question = "Sample Q?",
                    options = listOf("A", "B", "C", "D"),
                    correctIndex = 1,
                    explanation = "Because B."
                )
            )
        )
        repository.saveGeneratedFlashcardDeck(
            "Subject 1",
            "Notes",
            listOf(FlashcardDraft("Front", "Back"))
        )
        repository.addChatMessage("user", "What is OS?", "Subject 1")
        // Add an archived semester snapshot
        db.archivedSemesterDao().insert(
            com.studysetu.app.data.local.entity.ArchivedSemesterEntity(
                name = "Old Sem",
                semesterNumber = 1,
                sgpa = 8.5f,
                cgpa = 8.5f,
                overallAttendancePercent = 90f,
                overallMarksPercent = 85f,
                subjectsJson = "[]",
                gpaEntriesJson = "[]"
            )
        )

        val json = repository.exportBackupJson()
        val validation = BackupManager.validateBackupJson(json)
        assertTrue("Expected valid backup, got $validation", validation is BackupValidationResult.Valid)
        val valid = validation as BackupValidationResult.Valid
        assertEquals(1, valid.summary.subjectsCount)
        assertEquals(1, valid.summary.marksCount)
        assertEquals(1, valid.summary.archivedSemestersCount)
        assertEquals(1, valid.summary.quizzesCount)
        assertEquals(1, valid.summary.flashcardDecksCount)
        assertEquals(1, valid.summary.chatsCount)

        // Wipe DB completely before restoring
        db.openHelper.writableDatabase.execSQL("DELETE FROM `subjects`")
        db.openHelper.writableDatabase.execSQL("DELETE FROM `archived_semesters`")
        db.openHelper.writableDatabase.execSQL("DELETE FROM `gpa_entries`")
        db.openHelper.writableDatabase.execSQL("DELETE FROM `tasks`")
        db.openHelper.writableDatabase.execSQL("DELETE FROM `chat_messages`")
        db.openHelper.writableDatabase.execSQL("DELETE FROM `quizzes`")
        db.openHelper.writableDatabase.execSQL("DELETE FROM `flashcard_decks`")
        assertTrue(repository.observeSubjects().first().isEmpty())

        val restored = repository.restoreFromBackup(valid.payload)
        assertTrue(restored.totalRestored >= 12)
        assertEquals(1, repository.observeSubjects().first().size)
        assertEquals("Subject 1", repository.observeSubjects().first()[0].name)
        assertEquals(1, repository.observeInternalMarks().first().size)
        assertEquals(19.0, repository.observeInternalMarks().first()[0].test1!!, 0.001)
        assertEquals(1, repository.observeArchivedSemesters().first().size)
        assertEquals("Old Sem", repository.observeArchivedSemesters().first()[0].name)
        assertEquals(1, repository.observeQuizzes().first().size)
        assertEquals(1, repository.observeFlashcardDecks().first().size)
        assertEquals(1, repository.observeChatMessages().first().size)
        assertEquals(4, repository.observeRevisions().first().size)
    }

    @Test
    fun validateBackupJson_rejectsInvalidFilesWithoutTouchingDatabase() = runTest {
        repository.addSubject("Keep Me", "Teacher A", 4)

        val cases = listOf(
            "" to "empty",
            "not json {{{" to "not valid JSON",
            """{"app":"OtherApp","schemaVersion":1,"data":{"subjects":[]}}""" to "StudySetu",
            """{"app":"StudySetu","schemaVersion":99,"data":{"subjects":[]}}""" to "Unsupported",
            """{"app":"StudySetu","schemaVersion":1}""" to "missing its data",
            """{"app":"StudySetu","schemaVersion":1,"data":{"unknown":[]}}""" to "does not contain",
            """{"app":"StudySetu","schemaVersion":1,"data":{"subjects":[{"id":1,"name":"   "}]}}""" to "Blank 'name'",
            """{"app":"StudySetu","schemaVersion":1,"data":{"subjects":[],"timetable_entries":[{"id":1,"subjectId":99,"dayOfWeek":1,"startMinutes":540,"endMinutes":600}]}}""" to "Broken reference"
        )

        cases.forEach { (raw, expectedFragment) ->
            val res = BackupManager.validateBackupJson(raw)
            assertTrue("Expected Invalid for: $raw", res is BackupValidationResult.Invalid)
            val reason = (res as BackupValidationResult.Invalid).reason
            assertTrue("Expected '$expectedFragment' in '$reason'", reason.contains(expectedFragment, ignoreCase = true))
        }

        // Database untouched
        assertEquals(1, repository.observeSubjects().first().size)
        assertEquals("Keep Me", repository.observeSubjects().first()[0].name)
    }
}
