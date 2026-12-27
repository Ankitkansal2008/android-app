package com.studysetu.app.sync

import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.local.entity.FlashcardDeckEntity
import com.studysetu.app.data.local.entity.FlashcardEntity
import com.studysetu.app.data.local.entity.FlashcardStatus
import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.entity.QuizEntity
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.data.local.entity.RevisionItemEntity
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import org.json.JSONObject

/**
 * Serializes all 15 Room entities to/from Supabase PostgREST snake_case JSON objects
 * matching supabase/schema.sql column-for-column.
 */
object SyncEntityCodec {
    private fun base(userId: String, localId: Long, updatedAt: Long): JSONObject = JSONObject()
        .put("user_id", userId)
        .put("local_id", localId)
        .put("updated_at", updatedAt)
        .put("is_deleted", false)

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (isNull(key) || !has(key)) null else optLong(key)

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (isNull(key) || !has(key)) null else optInt(key)

    fun toJson(e: SubjectEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("name", e.name)
            .put("teacher", e.teacher)
            .put("credits", e.credits)
            .put("target_percentage", e.targetPercentage)

    fun subjectFromJson(j: JSONObject): SubjectEntity = SubjectEntity(
        id = j.getLong("local_id"),
        name = j.optString("name", ""),
        teacher = j.optString("teacher", ""),
        credits = j.optInt("credits", 4),
        targetPercentage = j.optInt("target_percentage", 75)
    )

    fun toJson(e: TimetableEntryEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("subject_id", e.subjectId)
            .put("day_of_week", e.dayOfWeek)
            .put("start_minutes", e.startMinutes)
            .put("end_minutes", e.endMinutes)
            .put("room", e.room)

    fun timetableFromJson(j: JSONObject): TimetableEntryEntity = TimetableEntryEntity(
        id = j.getLong("local_id"),
        subjectId = j.getLong("subject_id"),
        dayOfWeek = j.getInt("day_of_week"),
        startMinutes = j.getInt("start_minutes"),
        endMinutes = j.getInt("end_minutes"),
        room = j.optString("room", "")
    )

    fun toJson(e: AttendanceRecordEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("subject_id", e.subjectId)
            .put("date_epoch_day", e.dateEpochDay)
            .put("is_present", e.isPresent)

    fun attendanceFromJson(j: JSONObject): AttendanceRecordEntity = AttendanceRecordEntity(
        id = j.getLong("local_id"),
        subjectId = j.getLong("subject_id"),
        dateEpochDay = j.getLong("date_epoch_day"),
        isPresent = j.getBoolean("is_present")
    )

    fun toJson(e: ExamEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("subject_id", e.subjectId)
            .put("date_epoch_day", e.dateEpochDay)
            .put("type", e.type.name)

    fun examFromJson(j: JSONObject): ExamEntity = ExamEntity(
        id = j.getLong("local_id"),
        subjectId = j.getLong("subject_id"),
        dateEpochDay = j.getLong("date_epoch_day"),
        type = runCatching { ExamType.valueOf(j.optString("type", "INTERNAL")) }
            .getOrDefault(ExamType.INTERNAL)
    )

    fun toJson(e: TaskEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("title", e.title)
            .put("subject_id", e.subjectId ?: JSONObject.NULL)
            .put("due_date_epoch_day", e.dueDateEpochDay)
            .put("is_done", e.isDone)
            .put("created_at_millis", e.createdAtMillis)

    fun taskFromJson(j: JSONObject): TaskEntity = TaskEntity(
        id = j.getLong("local_id"),
        title = j.optString("title", ""),
        subjectId = j.optNullableLong("subject_id"),
        dueDateEpochDay = j.getLong("due_date_epoch_day"),
        isDone = j.optBoolean("is_done", false),
        createdAtMillis = j.optLong("created_at_millis", 0L)
    )

    fun toJson(e: GpaEntryEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("semester", e.semester)
            .put("subject_name", e.subjectName)
            .put("credits", e.credits)
            .put("grade_point", e.gradePoint)
            .put("grade_label", e.gradeLabel)

    fun gpaFromJson(j: JSONObject): GpaEntryEntity = GpaEntryEntity(
        id = j.getLong("local_id"),
        semester = j.optInt("semester", 1),
        subjectName = j.optString("subject_name", ""),
        credits = j.optInt("credits", 3),
        gradePoint = j.optInt("grade_point", 0),
        gradeLabel = j.optString("grade_label", "F")
    )

    fun toJson(e: StudyPlanSessionEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("date_epoch_day", e.dateEpochDay)
            .put("subject_name", e.subjectName)
            .put("topic", e.topic)
            .put("minutes", e.minutes)
            .put("is_done", e.isDone)
            .put("created_at_millis", e.createdAtMillis)

    fun studyPlanFromJson(j: JSONObject): StudyPlanSessionEntity = StudyPlanSessionEntity(
        id = j.getLong("local_id"),
        dateEpochDay = j.getLong("date_epoch_day"),
        subjectName = j.optString("subject_name", ""),
        topic = j.optString("topic", ""),
        minutes = j.optInt("minutes", 60),
        isDone = j.optBoolean("is_done", false),
        createdAtMillis = j.optLong("created_at_millis", 0L)
    )

    fun toJson(e: StudySessionEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("subject_id", e.subjectId ?: JSONObject.NULL)
            .put("subject_name", e.subjectName)
            .put("mode_label", e.modeLabel)
            .put("duration_minutes", e.durationMinutes)
            .put("date_epoch_day", e.dateEpochDay)
            .put("completed_at_millis", e.completedAtMillis)

    fun studySessionFromJson(j: JSONObject): StudySessionEntity = StudySessionEntity(
        id = j.getLong("local_id"),
        subjectId = j.optNullableLong("subject_id"),
        subjectName = j.optString("subject_name", ""),
        modeLabel = j.optString("mode_label", "25/5"),
        durationMinutes = j.optInt("duration_minutes", 25),
        dateEpochDay = j.getLong("date_epoch_day"),
        completedAtMillis = j.optLong("completed_at_millis", 0L)
    )

    fun toJson(e: SyllabusChapterEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("subject_id", e.subjectId)
            .put("title", e.title)
            .put("is_done", e.isDone)
            .put("created_at_millis", e.createdAtMillis)

    fun syllabusFromJson(j: JSONObject): SyllabusChapterEntity = SyllabusChapterEntity(
        id = j.getLong("local_id"),
        subjectId = j.getLong("subject_id"),
        title = j.optString("title", ""),
        isDone = j.optBoolean("is_done", false),
        createdAtMillis = j.optLong("created_at_millis", 0L)
    )

    fun toJson(e: QuizEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("title", e.title)
            .put("subject_name", e.subjectName)
            .put("chapter_name", e.chapterName)
            .put("total_questions", e.totalQuestions)
            .put("last_score", e.lastScore ?: JSONObject.NULL)
            .put("created_at_millis", e.createdAtMillis)

    fun quizFromJson(j: JSONObject): QuizEntity = QuizEntity(
        id = j.getLong("local_id"),
        title = j.optString("title", ""),
        subjectName = j.optString("subject_name", ""),
        chapterName = j.optString("chapter_name", ""),
        totalQuestions = j.optInt("total_questions", 0),
        lastScore = j.optNullableInt("last_score"),
        createdAtMillis = j.optLong("created_at_millis", 0L)
    )

    fun toJson(e: QuizQuestionEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("quiz_id", e.quizId)
            .put("question", e.question)
            .put("option_a", e.optionA)
            .put("option_b", e.optionB)
            .put("option_c", e.optionC)
            .put("option_d", e.optionD)
            .put("correct_index", e.correctIndex)
            .put("explanation", e.explanation)
            .put("last_selected_index", e.lastSelectedIndex ?: JSONObject.NULL)

    fun quizQuestionFromJson(j: JSONObject): QuizQuestionEntity = QuizQuestionEntity(
        id = j.getLong("local_id"),
        quizId = j.getLong("quiz_id"),
        question = j.optString("question", ""),
        optionA = j.optString("option_a", ""),
        optionB = j.optString("option_b", ""),
        optionC = j.optString("option_c", ""),
        optionD = j.optString("option_d", ""),
        correctIndex = j.optInt("correct_index", 0),
        explanation = j.optString("explanation", ""),
        lastSelectedIndex = j.optNullableInt("last_selected_index")
    )

    fun toJson(e: FlashcardDeckEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("title", e.title)
            .put("subject_name", e.subjectName)
            .put("source_label", e.sourceLabel)
            .put("created_at_millis", e.createdAtMillis)

    fun flashcardDeckFromJson(j: JSONObject): FlashcardDeckEntity = FlashcardDeckEntity(
        id = j.getLong("local_id"),
        title = j.optString("title", ""),
        subjectName = j.optString("subject_name", ""),
        sourceLabel = j.optString("source_label", ""),
        createdAtMillis = j.optLong("created_at_millis", 0L)
    )

    fun toJson(e: FlashcardEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("deck_id", e.deckId)
            .put("front", e.front)
            .put("back", e.back)
            .put("status", e.status)

    fun flashcardFromJson(j: JSONObject): FlashcardEntity = FlashcardEntity(
        id = j.getLong("local_id"),
        deckId = j.getLong("deck_id"),
        front = j.optString("front", ""),
        back = j.optString("back", ""),
        status = j.optString("status", FlashcardStatus.UNSEEN)
    )

    fun toJson(e: RevisionItemEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("chapter_id", e.chapterId)
            .put("subject_id", e.subjectId)
            .put("chapter_title", e.chapterTitle)
            .put("subject_name", e.subjectName)
            .put("interval_days", e.intervalDays)
            .put("due_date_epoch_day", e.dueDateEpochDay)
            .put("is_done", e.isDone)
            .put("completed_at_millis", e.completedAtMillis ?: JSONObject.NULL)

    fun revisionFromJson(j: JSONObject): RevisionItemEntity = RevisionItemEntity(
        id = j.getLong("local_id"),
        chapterId = j.getLong("chapter_id"),
        subjectId = j.getLong("subject_id"),
        chapterTitle = j.optString("chapter_title", ""),
        subjectName = j.optString("subject_name", ""),
        intervalDays = j.optInt("interval_days", 1),
        dueDateEpochDay = j.getLong("due_date_epoch_day"),
        isDone = j.optBoolean("is_done", false),
        completedAtMillis = j.optNullableLong("completed_at_millis")
    )

    fun toJson(e: ChatMessageEntity, userId: String, updatedAt: Long): JSONObject =
        base(userId, e.id, updatedAt)
            .put("role", e.role)
            .put("content", e.content)
            .put("subject_tag", e.subjectTag)
            .put("created_at_millis", e.createdAtMillis)

    fun chatMessageFromJson(j: JSONObject): ChatMessageEntity = ChatMessageEntity(
        id = j.getLong("local_id"),
        role = j.optString("role", "user"),
        content = j.optString("content", ""),
        subjectTag = j.optString("subject_tag", ""),
        createdAtMillis = j.optLong("created_at_millis", 0L)
    )
}
