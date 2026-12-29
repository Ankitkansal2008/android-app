package com.studysetu.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.studysetu.app.data.local.dao.ArchivedSemesterDao
import com.studysetu.app.data.local.dao.AttendanceDao
import com.studysetu.app.data.local.dao.ChatDao
import com.studysetu.app.data.local.dao.ExamDao
import com.studysetu.app.data.local.dao.FlashcardDao
import com.studysetu.app.data.local.dao.GpaDao
import com.studysetu.app.data.local.dao.InternalMarkDao
import com.studysetu.app.data.local.dao.NoteAttachmentDao
import com.studysetu.app.data.local.dao.QuizDao
import com.studysetu.app.data.local.dao.RevisionDao
import com.studysetu.app.data.local.dao.StudyPlanDao
import com.studysetu.app.data.local.dao.StudySessionDao
import com.studysetu.app.data.local.dao.SubjectDao
import com.studysetu.app.data.local.dao.SubjectNoteDao
import com.studysetu.app.data.local.dao.SyllabusDao
import com.studysetu.app.data.local.dao.TaskDao
import com.studysetu.app.data.local.dao.TimetableDao
import com.studysetu.app.data.local.entity.ArchivedSemesterEntity
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.FlashcardDeckEntity
import com.studysetu.app.data.local.entity.FlashcardEntity
import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.entity.InternalMarkEntity
import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import com.studysetu.app.data.local.entity.QuizEntity
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.data.local.entity.RevisionItemEntity
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity

@Database(
    entities = [
        SubjectEntity::class,
        TimetableEntryEntity::class,
        AttendanceRecordEntity::class,
        ExamEntity::class,
        TaskEntity::class,
        GpaEntryEntity::class,
        StudyPlanSessionEntity::class,
        StudySessionEntity::class,
        SyllabusChapterEntity::class,
        QuizEntity::class,
        QuizQuestionEntity::class,
        FlashcardDeckEntity::class,
        FlashcardEntity::class,
        RevisionItemEntity::class,
        ChatMessageEntity::class,
        InternalMarkEntity::class,
        ArchivedSemesterEntity::class,
        SubjectNoteEntity::class,
        NoteAttachmentEntity::class
    ],
    version = 11,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class StudySetuDatabase : RoomDatabase() {
    abstract fun subjectDao(): SubjectDao
    abstract fun timetableDao(): TimetableDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun examDao(): ExamDao
    abstract fun taskDao(): TaskDao
    abstract fun gpaDao(): GpaDao
    abstract fun studyPlanDao(): StudyPlanDao
    abstract fun studySessionDao(): StudySessionDao
    abstract fun syllabusDao(): SyllabusDao
    abstract fun quizDao(): QuizDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun revisionDao(): RevisionDao
    abstract fun chatDao(): ChatDao
    abstract fun internalMarkDao(): InternalMarkDao
    abstract fun archivedSemesterDao(): ArchivedSemesterDao
    abstract fun subjectNoteDao(): SubjectNoteDao
    abstract fun noteAttachmentDao(): NoteAttachmentDao

    companion object {
        private const val DATABASE_NAME = "studysetu.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE subjects ADD COLUMN targetPercentage INTEGER NOT NULL DEFAULT 75"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gpa_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `semester` INTEGER NOT NULL,
                        `subjectName` TEXT NOT NULL,
                        `credits` INTEGER NOT NULL,
                        `gradePoint` INTEGER NOT NULL,
                        `gradeLabel` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_gpa_entries_semester` ON `gpa_entries` (`semester`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_plan_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dateEpochDay` INTEGER NOT NULL,
                        `subjectName` TEXT NOT NULL,
                        `topic` TEXT NOT NULL,
                        `minutes` INTEGER NOT NULL,
                        `isDone` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_plan_sessions_dateEpochDay` ON `study_plan_sessions` (`dateEpochDay`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `subjectId` INTEGER,
                        `subjectName` TEXT NOT NULL,
                        `modeLabel` TEXT NOT NULL,
                        `durationMinutes` INTEGER NOT NULL,
                        `dateEpochDay` INTEGER NOT NULL,
                        `completedAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_sessions_subjectId` ON `study_sessions` (`subjectId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_sessions_dateEpochDay` ON `study_sessions` (`dateEpochDay`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `syllabus_chapters` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `subjectId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `isDone` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_syllabus_chapters_subjectId` ON `syllabus_chapters` (`subjectId`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quizzes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subjectName` TEXT NOT NULL,
                        `chapterName` TEXT NOT NULL,
                        `totalQuestions` INTEGER NOT NULL,
                        `lastScore` INTEGER,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quiz_questions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `quizId` INTEGER NOT NULL,
                        `question` TEXT NOT NULL,
                        `optionA` TEXT NOT NULL,
                        `optionB` TEXT NOT NULL,
                        `optionC` TEXT NOT NULL,
                        `optionD` TEXT NOT NULL,
                        `correctIndex` INTEGER NOT NULL,
                        `explanation` TEXT NOT NULL,
                        `lastSelectedIndex` INTEGER,
                        FOREIGN KEY(`quizId`) REFERENCES `quizzes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_quiz_questions_quizId` ON `quiz_questions` (`quizId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `flashcard_decks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subjectName` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `flashcards` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `deckId` INTEGER NOT NULL,
                        `front` TEXT NOT NULL,
                        `back` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        FOREIGN KEY(`deckId`) REFERENCES `flashcard_decks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_flashcards_deckId` ON `flashcards` (`deckId`)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `revision_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `chapterId` INTEGER NOT NULL,
                        `subjectId` INTEGER NOT NULL,
                        `chapterTitle` TEXT NOT NULL,
                        `subjectName` TEXT NOT NULL,
                        `intervalDays` INTEGER NOT NULL,
                        `dueDateEpochDay` INTEGER NOT NULL,
                        `isDone` INTEGER NOT NULL,
                        `completedAtMillis` INTEGER,
                        FOREIGN KEY(`chapterId`) REFERENCES `syllabus_chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_revision_items_chapterId` ON `revision_items` (`chapterId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_revision_items_subjectId` ON `revision_items` (`subjectId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_revision_items_dueDateEpochDay` ON `revision_items` (`dueDateEpochDay`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `subjectTag` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Keep only the latest entry per (subjectId, dateEpochDay) before creating the unique index
                db.execSQL(
                    """
                    DELETE FROM `attendance_records`
                    WHERE `id` NOT IN (
                        SELECT MAX(`id`)
                        FROM `attendance_records`
                        GROUP BY `subjectId`, `dateEpochDay`
                    )
                    """.trimIndent()
                )
                db.execSQL("DROP INDEX IF EXISTS `index_attendance_records_subjectId`")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_attendance_records_subjectId_dateEpochDay` ON `attendance_records` (`subjectId`, `dateEpochDay`)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `internal_marks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `subjectId` INTEGER NOT NULL,
                        `test1` REAL,
                        `test1Max` REAL NOT NULL,
                        `test2` REAL,
                        `test2Max` REAL NOT NULL,
                        `assignment` REAL,
                        `assignmentMax` REAL NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_internal_marks_subjectId` ON `internal_marks` (`subjectId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `archived_semesters` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `semesterNumber` INTEGER NOT NULL,
                        `archivedAtMillis` INTEGER NOT NULL,
                        `sgpa` REAL,
                        `cgpa` REAL,
                        `overallAttendancePercent` REAL,
                        `overallMarksPercent` REAL,
                        `subjectsJson` TEXT NOT NULL,
                        `gpaEntriesJson` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subject_notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `subjectId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_subject_notes_subjectId` ON `subject_notes` (`subjectId`)"
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `note_attachments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `noteId` INTEGER NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`noteId`) REFERENCES `subject_notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_note_attachments_noteId` ON `note_attachments` (`noteId`)"
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `subject_notes` ADD COLUMN `extractedText` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE `note_attachments` ADD COLUMN `extractedText` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        @Volatile
        private var INSTANCE: StudySetuDatabase? = null

        fun getInstance(context: Context): StudySetuDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudySetuDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
