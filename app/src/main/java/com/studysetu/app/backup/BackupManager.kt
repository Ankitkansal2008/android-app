package com.studysetu.app.backup

import androidx.room.withTransaction
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.entity.ArchivedSemesterEntity
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.local.entity.FlashcardDeckEntity
import com.studysetu.app.data.local.entity.FlashcardEntity
import com.studysetu.app.data.local.entity.FlashcardStatus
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
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class BackupPayload(
    val exportedAtMillis: Long,
    val schemaVersion: Int,
    val subjects: List<SubjectEntity>,
    val timetableEntries: List<TimetableEntryEntity>,
    val attendanceRecords: List<AttendanceRecordEntity>,
    val exams: List<ExamEntity>,
    val tasks: List<TaskEntity>,
    val gpaEntries: List<GpaEntryEntity>,
    val studyPlanSessions: List<StudyPlanSessionEntity>,
    val studySessions: List<StudySessionEntity>,
    val syllabusChapters: List<SyllabusChapterEntity>,
    val quizzes: List<QuizEntity>,
    val quizQuestions: List<QuizQuestionEntity>,
    val flashcardDecks: List<FlashcardDeckEntity>,
    val flashcards: List<FlashcardEntity>,
    val revisionItems: List<RevisionItemEntity>,
    val chatMessages: List<ChatMessageEntity>,
    val internalMarks: List<InternalMarkEntity>,
    val archivedSemesters: List<ArchivedSemesterEntity>,
    val subjectNotes: List<SubjectNoteEntity> = emptyList(),
    val noteAttachments: List<NoteAttachmentEntity> = emptyList()
) {
    val totalRecords: Int
        get() = subjects.size +
            timetableEntries.size +
            attendanceRecords.size +
            exams.size +
            tasks.size +
            gpaEntries.size +
            studyPlanSessions.size +
            studySessions.size +
            syllabusChapters.size +
            quizzes.size +
            quizQuestions.size +
            flashcardDecks.size +
            flashcards.size +
            revisionItems.size +
            chatMessages.size +
            internalMarks.size +
            archivedSemesters.size +
            subjectNotes.size +
            noteAttachments.size

    fun summary(): BackupSummary = BackupSummary(
        exportedAtMillis = exportedAtMillis,
        schemaVersion = schemaVersion,
        subjectsCount = subjects.size,
        timetableCount = timetableEntries.size,
        attendanceCount = attendanceRecords.size,
        examsCount = exams.size,
        tasksCount = tasks.size,
        gpaCount = gpaEntries.size,
        marksCount = internalMarks.size,
        archivedSemestersCount = archivedSemesters.size,
        notesCount = subjectNotes.size,
        attachmentsCount = noteAttachments.size,
        studySessionsCount = studySessions.size,
        chaptersCount = syllabusChapters.size,
        quizzesCount = quizzes.size,
        flashcardDecksCount = flashcardDecks.size,
        chatsCount = chatMessages.size,
        totalRecords = totalRecords
    )
}

data class BackupSummary(
    val exportedAtMillis: Long,
    val schemaVersion: Int,
    val subjectsCount: Int,
    val timetableCount: Int,
    val attendanceCount: Int,
    val examsCount: Int,
    val tasksCount: Int,
    val gpaCount: Int,
    val marksCount: Int,
    val archivedSemestersCount: Int,
    val notesCount: Int = 0,
    val attachmentsCount: Int = 0,
    val studySessionsCount: Int,
    val chaptersCount: Int,
    val quizzesCount: Int,
    val flashcardDecksCount: Int,
    val chatsCount: Int,
    val totalRecords: Int
)

sealed interface BackupValidationResult {
    data class Valid(val payload: BackupPayload, val summary: BackupSummary) : BackupValidationResult
    data class Invalid(val reason: String) : BackupValidationResult
}

data class RestoreSummary(
    val totalRestored: Int,
    val subjectsCount: Int,
    val archivedSemestersCount: Int
)

object BackupManager {
    const val APP_IDENTIFIER = "StudySetu"
    const val CURRENT_SCHEMA_VERSION = 1

    private val KNOWN_TABLES = setOf(
        "subjects",
        "timetable_entries",
        "attendance_records",
        "exams",
        "tasks",
        "gpa_entries",
        "study_plan_sessions",
        "study_sessions",
        "syllabus_chapters",
        "quizzes",
        "quiz_questions",
        "flashcard_decks",
        "flashcards",
        "revision_items",
        "chat_messages",
        "internal_marks",
        "archived_semesters",
        "subject_notes",
        "note_attachments"
    )

    suspend fun exportBackupJson(
        db: StudySetuDatabase,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val subjects = db.subjectDao().getAll()
        val timetable = db.timetableDao().observeAll().first().map { it.entry }
        val attendance = db.attendanceDao().observeAll().first()
        val exams = db.examDao().observeAll().first().map { it.exam }
        val tasks = db.taskDao().observeAll().first().map { it.task }
        val gpa = db.gpaDao().observeAll().first()
        val studyPlan = db.studyPlanDao().observeAll().first()
        val studySessions = db.studySessionDao().observeAll().first()
        val chapters = db.syllabusDao().observeAll().first()
        val quizzesWithQ = db.quizDao().observeAllWithQuestions().first()
        val quizzes = quizzesWithQ.map { it.quiz }
        val quizQuestions = quizzesWithQ.flatMap { it.questions }
        val decksWithCards = db.flashcardDao().observeAllDecksWithCards().first()
        val decks = decksWithCards.map { it.deck }
        val cards = decksWithCards.flatMap { it.cards }
        val revisions = db.revisionDao().observeAll().first()
        val chats = db.chatDao().observeAll().first()
        val internalMarks = db.internalMarkDao().getAll()
        val archivedSemesters = db.archivedSemesterDao().getAll()
        val subjectNotes = db.subjectNoteDao().getAll()
        val noteAttachments = db.noteAttachmentDao().getAll()

        val data = JSONObject()
            .put("subjects", JSONArray().apply {
                subjects.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("name", e.name)
                            .put("teacher", e.teacher)
                            .put("credits", e.credits)
                            .put("targetPercentage", e.targetPercentage)
                    )
                }
            })
            .put("timetable_entries", JSONArray().apply {
                timetable.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("subjectId", e.subjectId)
                            .put("dayOfWeek", e.dayOfWeek)
                            .put("startMinutes", e.startMinutes)
                            .put("endMinutes", e.endMinutes)
                            .put("room", e.room)
                    )
                }
            })
            .put("attendance_records", JSONArray().apply {
                attendance.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("subjectId", e.subjectId)
                            .put("dateEpochDay", e.dateEpochDay)
                            .put("isPresent", e.isPresent)
                    )
                }
            })
            .put("exams", JSONArray().apply {
                exams.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("subjectId", e.subjectId)
                            .put("dateEpochDay", e.dateEpochDay)
                            .put("type", e.type.name)
                    )
                }
            })
            .put("tasks", JSONArray().apply {
                tasks.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("title", e.title)
                            .put("subjectId", e.subjectId ?: JSONObject.NULL)
                            .put("dueDateEpochDay", e.dueDateEpochDay)
                            .put("isDone", e.isDone)
                            .put("createdAtMillis", e.createdAtMillis)
                    )
                }
            })
            .put("gpa_entries", JSONArray().apply {
                gpa.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("semester", e.semester)
                            .put("subjectName", e.subjectName)
                            .put("credits", e.credits)
                            .put("gradePoint", e.gradePoint)
                            .put("gradeLabel", e.gradeLabel)
                    )
                }
            })
            .put("study_plan_sessions", JSONArray().apply {
                studyPlan.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("dateEpochDay", e.dateEpochDay)
                            .put("subjectName", e.subjectName)
                            .put("topic", e.topic)
                            .put("minutes", e.minutes)
                            .put("isDone", e.isDone)
                            .put("createdAtMillis", e.createdAtMillis)
                    )
                }
            })
            .put("study_sessions", JSONArray().apply {
                studySessions.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("subjectId", e.subjectId ?: JSONObject.NULL)
                            .put("subjectName", e.subjectName)
                            .put("modeLabel", e.modeLabel)
                            .put("durationMinutes", e.durationMinutes)
                            .put("dateEpochDay", e.dateEpochDay)
                            .put("completedAtMillis", e.completedAtMillis)
                    )
                }
            })
            .put("syllabus_chapters", JSONArray().apply {
                chapters.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("subjectId", e.subjectId)
                            .put("title", e.title)
                            .put("isDone", e.isDone)
                            .put("createdAtMillis", e.createdAtMillis)
                    )
                }
            })
            .put("quizzes", JSONArray().apply {
                quizzes.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("title", e.title)
                            .put("subjectName", e.subjectName)
                            .put("chapterName", e.chapterName)
                            .put("totalQuestions", e.totalQuestions)
                            .put("lastScore", e.lastScore ?: JSONObject.NULL)
                            .put("createdAtMillis", e.createdAtMillis)
                    )
                }
            })
            .put("quiz_questions", JSONArray().apply {
                quizQuestions.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("quizId", e.quizId)
                            .put("question", e.question)
                            .put("optionA", e.optionA)
                            .put("optionB", e.optionB)
                            .put("optionC", e.optionC)
                            .put("optionD", e.optionD)
                            .put("correctIndex", e.correctIndex)
                            .put("explanation", e.explanation)
                            .put("lastSelectedIndex", e.lastSelectedIndex ?: JSONObject.NULL)
                    )
                }
            })
            .put("flashcard_decks", JSONArray().apply {
                decks.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("title", e.title)
                            .put("subjectName", e.subjectName)
                            .put("sourceLabel", e.sourceLabel)
                            .put("createdAtMillis", e.createdAtMillis)
                    )
                }
            })
            .put("flashcards", JSONArray().apply {
                cards.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("deckId", e.deckId)
                            .put("front", e.front)
                            .put("back", e.back)
                            .put("status", e.status)
                    )
                }
            })
            .put("revision_items", JSONArray().apply {
                revisions.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("chapterId", e.chapterId)
                            .put("subjectId", e.subjectId)
                            .put("chapterTitle", e.chapterTitle)
                            .put("subjectName", e.subjectName)
                            .put("intervalDays", e.intervalDays)
                            .put("dueDateEpochDay", e.dueDateEpochDay)
                            .put("isDone", e.isDone)
                            .put("completedAtMillis", e.completedAtMillis ?: JSONObject.NULL)
                    )
                }
            })
            .put("chat_messages", JSONArray().apply {
                chats.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("role", e.role)
                            .put("content", e.content)
                            .put("subjectTag", e.subjectTag)
                            .put("createdAtMillis", e.createdAtMillis)
                    )
                }
            })
            .put("internal_marks", JSONArray().apply {
                internalMarks.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("subjectId", e.subjectId)
                            .put("test1", e.test1 ?: JSONObject.NULL)
                            .put("test1Max", e.test1Max)
                            .put("test2", e.test2 ?: JSONObject.NULL)
                            .put("test2Max", e.test2Max)
                            .put("assignment", e.assignment ?: JSONObject.NULL)
                            .put("assignmentMax", e.assignmentMax)
                            .put("updatedAtMillis", e.updatedAtMillis)
                    )
                }
            })
            .put("archived_semesters", JSONArray().apply {
                archivedSemesters.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("name", e.name)
                            .put("semesterNumber", e.semesterNumber)
                            .put("archivedAtMillis", e.archivedAtMillis)
                            .put("sgpa", e.sgpa?.toDouble() ?: JSONObject.NULL)
                            .put("cgpa", e.cgpa?.toDouble() ?: JSONObject.NULL)
                            .put("overallAttendancePercent", e.overallAttendancePercent?.toDouble() ?: JSONObject.NULL)
                            .put("overallMarksPercent", e.overallMarksPercent?.toDouble() ?: JSONObject.NULL)
                            .put("subjectsJson", e.subjectsJson)
                            .put("gpaEntriesJson", e.gpaEntriesJson)
                    )
                }
            })
            .put("subject_notes", JSONArray().apply {
                subjectNotes.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("subjectId", e.subjectId)
                            .put("title", e.title)
                            .put("content", e.content)
                            .put("extractedText", e.extractedText)
                            .put("updatedAtMillis", e.updatedAtMillis)
                    )
                }
            })
            .put("note_attachments", JSONArray().apply {
                noteAttachments.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("noteId", e.noteId)
                            .put("displayName", e.displayName)
                            .put("mimeType", e.mimeType)
                            .put("localPath", e.localPath)
                            .put("sizeBytes", e.sizeBytes)
                            .put("extractedText", e.extractedText)
                            .put("createdAtMillis", e.createdAtMillis)
                    )
                }
            })

        return JSONObject()
            .put("app", APP_IDENTIFIER)
            .put("schemaVersion", CURRENT_SCHEMA_VERSION)
            .put("exportedAtMillis", exportedAtMillis)
            .put("data", data)
            .toString(2)
    }

    fun validateBackupJson(rawJson: String): BackupValidationResult {
        if (rawJson.isBlank()) {
            return BackupValidationResult.Invalid("Backup file is empty.")
        }

        val root = try {
            JSONObject(rawJson)
        } catch (_: JSONException) {
            return BackupValidationResult.Invalid("This file is not valid JSON.")
        }

        val appName = root.optString("app", "")
        if (appName != APP_IDENTIFIER) {
            return BackupValidationResult.Invalid("This file is not a valid StudySetu backup.")
        }

        if (!root.has("schemaVersion") || root.isNull("schemaVersion")) {
            return BackupValidationResult.Invalid("Backup schema version is missing.")
        }
        val schemaVersion = try {
            root.getInt("schemaVersion")
        } catch (_: JSONException) {
            return BackupValidationResult.Invalid("Backup schema version is invalid.")
        }
        if (schemaVersion !in 1..CURRENT_SCHEMA_VERSION) {
            return BackupValidationResult.Invalid(
                "Unsupported backup version ($schemaVersion). Update StudySetu to restore it."
            )
        }

        val data = root.optJSONObject("data")
            ?: return BackupValidationResult.Invalid("Backup is missing its data section.")

        val presentKnownTables = KNOWN_TABLES.filter { data.has(it) }
        if (presentKnownTables.isEmpty()) {
            return BackupValidationResult.Invalid("Backup does not contain any StudySetu tables.")
        }

        presentKnownTables.forEach { key ->
            if (data.optJSONArray(key) == null) {
                return BackupValidationResult.Invalid("Backup table '$key' is malformed.")
            }
        }

        return try {
            val subjects = parseArray(data, "subjects") { o ->
                val name = o.requireNonBlankString("name", "subjects")
                SubjectEntity(
                    id = o.requirePositiveId("subjects"),
                    name = name,
                    teacher = o.optString("teacher", ""),
                    credits = o.optInt("credits", 4),
                    targetPercentage = o.optInt("targetPercentage", 75).coerceIn(1, 100)
                )
            }
            val subjectIds = subjects.map { it.id }.toSet()

            val timetableEntries = parseArray(data, "timetable_entries") { o ->
                val subjectId = o.requireFkId("subjectId", subjectIds, "timetable_entries")
                TimetableEntryEntity(
                    id = o.requirePositiveId("timetable_entries"),
                    subjectId = subjectId,
                    dayOfWeek = o.getInt("dayOfWeek").coerceIn(1, 7),
                    startMinutes = o.getInt("startMinutes"),
                    endMinutes = o.getInt("endMinutes"),
                    room = o.optString("room", "")
                )
            }

            val attendanceRecords = parseArray(data, "attendance_records") { o ->
                val subjectId = o.requireFkId("subjectId", subjectIds, "attendance_records")
                AttendanceRecordEntity(
                    id = o.requirePositiveId("attendance_records"),
                    subjectId = subjectId,
                    dateEpochDay = o.getLong("dateEpochDay"),
                    isPresent = o.getBoolean("isPresent")
                )
            }

            val exams = parseArray(data, "exams") { o ->
                val subjectId = o.requireFkId("subjectId", subjectIds, "exams")
                val typeStr = o.optString("type", ExamType.INTERNAL.name)
                val examType = runCatching { ExamType.valueOf(typeStr) }
                    .getOrElse { throw IllegalArgumentException("Invalid exam type '$typeStr'.") }
                ExamEntity(
                    id = o.requirePositiveId("exams"),
                    subjectId = subjectId,
                    dateEpochDay = o.getLong("dateEpochDay"),
                    type = examType
                )
            }

            val tasks = parseArray(data, "tasks") { o ->
                val subjectId = o.optNullableLong("subjectId")
                TaskEntity(
                    id = o.requirePositiveId("tasks"),
                    title = o.requireNonBlankString("title", "tasks"),
                    subjectId = if (subjectId != null && subjectId in subjectIds) subjectId else null,
                    dueDateEpochDay = o.getLong("dueDateEpochDay"),
                    isDone = o.optBoolean("isDone", false),
                    createdAtMillis = o.optLong("createdAtMillis", 0L)
                )
            }

            val gpaEntries = parseArray(data, "gpa_entries") { o ->
                GpaEntryEntity(
                    id = o.requirePositiveId("gpa_entries"),
                    semester = o.optInt("semester", 1).coerceIn(1, 12),
                    subjectName = o.requireNonBlankString("subjectName", "gpa_entries"),
                    credits = o.optInt("credits", 3).coerceIn(1, 12),
                    gradePoint = o.optInt("gradePoint", 0).coerceIn(0, 10),
                    gradeLabel = o.optString("gradeLabel", "F")
                )
            }

            val studyPlanSessions = parseArray(data, "study_plan_sessions") { o ->
                StudyPlanSessionEntity(
                    id = o.requirePositiveId("study_plan_sessions"),
                    dateEpochDay = o.getLong("dateEpochDay"),
                    subjectName = o.optString("subjectName", ""),
                    topic = o.optString("topic", ""),
                    minutes = o.optInt("minutes", 60),
                    isDone = o.optBoolean("isDone", false),
                    createdAtMillis = o.optLong("createdAtMillis", 0L)
                )
            }

            val studySessions = parseArray(data, "study_sessions") { o ->
                val subjectId = o.optNullableLong("subjectId")
                StudySessionEntity(
                    id = o.requirePositiveId("study_sessions"),
                    subjectId = if (subjectId != null && subjectId in subjectIds) subjectId else null,
                    subjectName = o.optString("subjectName", "General"),
                    modeLabel = o.optString("modeLabel", "25/5"),
                    durationMinutes = o.optInt("durationMinutes", 25).coerceAtLeast(1),
                    dateEpochDay = o.getLong("dateEpochDay"),
                    completedAtMillis = o.optLong("completedAtMillis", 0L)
                )
            }

            val syllabusChapters = parseArray(data, "syllabus_chapters") { o ->
                val subjectId = o.requireFkId("subjectId", subjectIds, "syllabus_chapters")
                SyllabusChapterEntity(
                    id = o.requirePositiveId("syllabus_chapters"),
                    subjectId = subjectId,
                    title = o.requireNonBlankString("title", "syllabus_chapters"),
                    isDone = o.optBoolean("isDone", false),
                    createdAtMillis = o.optLong("createdAtMillis", 0L)
                )
            }
            val chapterIds = syllabusChapters.map { it.id }.toSet()

            val quizzes = parseArray(data, "quizzes") { o ->
                QuizEntity(
                    id = o.requirePositiveId("quizzes"),
                    title = o.optString("title", "Quiz"),
                    subjectName = o.optString("subjectName", ""),
                    chapterName = o.optString("chapterName", ""),
                    totalQuestions = o.optInt("totalQuestions", 0),
                    lastScore = o.optNullableInt("lastScore"),
                    createdAtMillis = o.optLong("createdAtMillis", 0L)
                )
            }
            val quizIds = quizzes.map { it.id }.toSet()

            val quizQuestions = parseArray(data, "quiz_questions") { o ->
                val quizId = o.requireFkId("quizId", quizIds, "quiz_questions")
                QuizQuestionEntity(
                    id = o.requirePositiveId("quiz_questions"),
                    quizId = quizId,
                    question = o.optString("question", ""),
                    optionA = o.optString("optionA", ""),
                    optionB = o.optString("optionB", ""),
                    optionC = o.optString("optionC", ""),
                    optionD = o.optString("optionD", ""),
                    correctIndex = o.optInt("correctIndex", 0).coerceIn(0, 3),
                    explanation = o.optString("explanation", ""),
                    lastSelectedIndex = o.optNullableInt("lastSelectedIndex")
                )
            }

            val flashcardDecks = parseArray(data, "flashcard_decks") { o ->
                FlashcardDeckEntity(
                    id = o.requirePositiveId("flashcard_decks"),
                    title = o.optString("title", "Deck"),
                    subjectName = o.optString("subjectName", ""),
                    sourceLabel = o.optString("sourceLabel", ""),
                    createdAtMillis = o.optLong("createdAtMillis", 0L)
                )
            }
            val deckIds = flashcardDecks.map { it.id }.toSet()

            val flashcards = parseArray(data, "flashcards") { o ->
                val deckId = o.requireFkId("deckId", deckIds, "flashcards")
                FlashcardEntity(
                    id = o.requirePositiveId("flashcards"),
                    deckId = deckId,
                    front = o.optString("front", ""),
                    back = o.optString("back", ""),
                    status = o.optString("status", FlashcardStatus.UNSEEN)
                )
            }

            val revisionItems = parseArray(data, "revision_items") { o ->
                val chapterId = o.requireFkId("chapterId", chapterIds, "revision_items")
                val subjectId = o.requireFkId("subjectId", subjectIds, "revision_items")
                RevisionItemEntity(
                    id = o.requirePositiveId("revision_items"),
                    chapterId = chapterId,
                    subjectId = subjectId,
                    chapterTitle = o.optString("chapterTitle", ""),
                    subjectName = o.optString("subjectName", ""),
                    intervalDays = o.optInt("intervalDays", 1),
                    dueDateEpochDay = o.getLong("dueDateEpochDay"),
                    isDone = o.optBoolean("isDone", false),
                    completedAtMillis = o.optNullableLong("completedAtMillis")
                )
            }

            val chatMessages = parseArray(data, "chat_messages") { o ->
                ChatMessageEntity(
                    id = o.requirePositiveId("chat_messages"),
                    role = o.optString("role", "user"),
                    content = o.optString("content", ""),
                    subjectTag = o.optString("subjectTag", ""),
                    createdAtMillis = o.optLong("createdAtMillis", 0L)
                )
            }

            val internalMarks = parseArray(data, "internal_marks") { o ->
                val subjectId = o.requireFkId("subjectId", subjectIds, "internal_marks")
                InternalMarkEntity(
                    id = o.requirePositiveId("internal_marks"),
                    subjectId = subjectId,
                    test1 = o.optNullableDouble("test1"),
                    test1Max = o.optDouble("test1Max", 20.0),
                    test2 = o.optNullableDouble("test2"),
                    test2Max = o.optDouble("test2Max", 20.0),
                    assignment = o.optNullableDouble("assignment"),
                    assignmentMax = o.optDouble("assignmentMax", 10.0),
                    updatedAtMillis = o.optLong("updatedAtMillis", 0L)
                )
            }

            val archivedSemesters = parseArray(data, "archived_semesters") { o ->
                ArchivedSemesterEntity(
                    id = o.requirePositiveId("archived_semesters"),
                    name = o.requireNonBlankString("name", "archived_semesters"),
                    semesterNumber = o.optInt("semesterNumber", 1).coerceIn(1, 20),
                    archivedAtMillis = o.optLong("archivedAtMillis", 0L),
                    sgpa = o.optNullableFloat("sgpa"),
                    cgpa = o.optNullableFloat("cgpa"),
                    overallAttendancePercent = o.optNullableFloat("overallAttendancePercent"),
                    overallMarksPercent = o.optNullableFloat("overallMarksPercent"),
                    subjectsJson = o.optString("subjectsJson", "[]"),
                    gpaEntriesJson = o.optString("gpaEntriesJson", "[]")
                )
            }

            val subjectNotes = parseArray(data, "subject_notes") { o ->
                val subjectId = o.requireFkId("subjectId", subjectIds, "subject_notes")
                SubjectNoteEntity(
                    id = o.requirePositiveId("subject_notes"),
                    subjectId = subjectId,
                    title = o.requireNonBlankString("title", "subject_notes"),
                    content = o.optString("content", ""),
                    extractedText = o.optString("extractedText", ""),
                    updatedAtMillis = o.optLong("updatedAtMillis", 0L)
                )
            }
            val noteIds = subjectNotes.map { it.id }.toSet()

            val noteAttachments = parseArray(data, "note_attachments") { o ->
                val noteId = o.requireFkId("noteId", noteIds, "note_attachments")
                NoteAttachmentEntity(
                    id = o.requirePositiveId("note_attachments"),
                    noteId = noteId,
                    displayName = o.requireNonBlankString("displayName", "note_attachments"),
                    mimeType = o.optString("mimeType", "application/octet-stream"),
                    localPath = o.optString("localPath", ""),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    extractedText = o.optString("extractedText", ""),
                    createdAtMillis = o.optLong("createdAtMillis", 0L)
                )
            }

            val payload = BackupPayload(
                exportedAtMillis = root.optLong("exportedAtMillis", 0L),
                schemaVersion = schemaVersion,
                subjects = subjects,
                timetableEntries = timetableEntries,
                attendanceRecords = attendanceRecords,
                exams = exams,
                tasks = tasks,
                gpaEntries = gpaEntries,
                studyPlanSessions = studyPlanSessions,
                studySessions = studySessions,
                syllabusChapters = syllabusChapters,
                quizzes = quizzes,
                quizQuestions = quizQuestions,
                flashcardDecks = flashcardDecks,
                flashcards = flashcards,
                revisionItems = revisionItems,
                chatMessages = chatMessages,
                internalMarks = internalMarks,
                archivedSemesters = archivedSemesters,
                subjectNotes = subjectNotes,
                noteAttachments = noteAttachments
            )
            BackupValidationResult.Valid(payload, payload.summary())
        } catch (e: IllegalArgumentException) {
            BackupValidationResult.Invalid(e.message ?: "Backup contains invalid records.")
        } catch (e: JSONException) {
            BackupValidationResult.Invalid("Backup contains malformed fields: ${e.message ?: "unknown error"}.")
        }
    }

    suspend fun restoreBackup(db: StudySetuDatabase, payload: BackupPayload): RestoreSummary {
        db.withTransaction {
            val sqlDb = db.openHelper.writableDatabase
            // Clear child tables before parent tables to respect foreign keys.
            listOf(
                "revision_items",
                "internal_marks",
                "note_attachments",
                "subject_notes",
                "syllabus_chapters",
                "timetable_entries",
                "attendance_records",
                "exams",
                "tasks",
                "study_sessions",
                "quiz_questions",
                "quizzes",
                "flashcards",
                "flashcard_decks",
                "study_plan_sessions",
                "gpa_entries",
                "chat_messages",
                "archived_semesters",
                "subjects"
            ).forEach { table ->
                sqlDb.execSQL("DELETE FROM `$table`")
            }

            // Insert parents before children with explicit IDs preserved.
            payload.subjects.forEach { db.subjectDao().insert(it) }
            payload.timetableEntries.forEach { db.timetableDao().insert(it) }
            payload.attendanceRecords.forEach { db.attendanceDao().insert(it) }
            payload.exams.forEach { db.examDao().insert(it) }
            payload.tasks.forEach { db.taskDao().insert(it) }
            if (payload.gpaEntries.isNotEmpty()) db.gpaDao().insertAll(payload.gpaEntries)
            if (payload.studyPlanSessions.isNotEmpty()) db.studyPlanDao().insertAll(payload.studyPlanSessions)
            if (payload.studySessions.isNotEmpty()) db.studySessionDao().insertAll(payload.studySessions)
            if (payload.syllabusChapters.isNotEmpty()) db.syllabusDao().insertAll(payload.syllabusChapters)
            payload.quizzes.forEach { db.quizDao().insertQuiz(it) }
            if (payload.quizQuestions.isNotEmpty()) db.quizDao().insertQuestions(payload.quizQuestions)
            payload.flashcardDecks.forEach { db.flashcardDao().insertDeck(it) }
            if (payload.flashcards.isNotEmpty()) db.flashcardDao().insertCards(payload.flashcards)
            if (payload.revisionItems.isNotEmpty()) db.revisionDao().insertAll(payload.revisionItems)
            payload.chatMessages.forEach { db.chatDao().insert(it) }
            if (payload.internalMarks.isNotEmpty()) db.internalMarkDao().insertAll(payload.internalMarks)
            if (payload.subjectNotes.isNotEmpty()) db.subjectNoteDao().insertAll(payload.subjectNotes)
            if (payload.noteAttachments.isNotEmpty()) db.noteAttachmentDao().insertAll(payload.noteAttachments)
            if (payload.archivedSemesters.isNotEmpty()) db.archivedSemesterDao().insertAll(payload.archivedSemesters)
        }

        return RestoreSummary(
            totalRestored = payload.totalRecords,
            subjectsCount = payload.subjects.size,
            archivedSemestersCount = payload.archivedSemesters.size
        )
    }

    private fun <T> parseArray(
        data: JSONObject,
        key: String,
        mapper: (JSONObject) -> T
    ): List<T> {
        val arr = data.optJSONArray(key) ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i)
                    ?: throw IllegalArgumentException("Entry #$i in '$key' is not an object.")
                add(mapper(obj))
            }
        }
    }

    private fun JSONObject.requirePositiveId(table: String): Long {
        if (!has("id") || isNull("id")) {
            throw IllegalArgumentException("Missing 'id' in '$table'.")
        }
        val id = getLong("id")
        if (id <= 0L) {
            throw IllegalArgumentException("Invalid 'id' ($id) in '$table'.")
        }
        return id
    }

    private fun JSONObject.requireFkId(field: String, validIds: Set<Long>, table: String): Long {
        if (!has(field) || isNull(field)) {
            throw IllegalArgumentException("Missing '$field' in '$table'.")
        }
        val fk = getLong(field)
        if (fk !in validIds) {
            throw IllegalArgumentException("Broken reference '$field'=$fk in '$table'.")
        }
        return fk
    }

    private fun JSONObject.requireNonBlankString(field: String, table: String): String {
        if (!has(field) || isNull(field)) {
            throw IllegalArgumentException("Missing '$field' in '$table'.")
        }
        val value = getString(field).trim()
        if (value.isEmpty()) {
            throw IllegalArgumentException("Blank '$field' in '$table'.")
        }
        return value
    }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)

    private fun JSONObject.optNullableDouble(key: String): Double? =
        if (!has(key) || isNull(key)) null else optDouble(key)

    private fun JSONObject.optNullableFloat(key: String): Float? =
        if (!has(key) || isNull(key)) null else optDouble(key).toFloat()
}
