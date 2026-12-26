package com.studysetu.app.data.local.model

import androidx.room.Embedded
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity

data class TimetableWithSubject(
    @Embedded val entry: TimetableEntryEntity,
    val subjectName: String,
    val teacherName: String
)

data class AttendanceWithSubject(
    @Embedded val record: AttendanceRecordEntity,
    val subjectName: String
)

data class ExamWithSubject(
    @Embedded val exam: ExamEntity,
    val subjectName: String,
    val teacherName: String
)

data class TaskWithSubject(
    @Embedded val task: TaskEntity,
    val subjectName: String?
)

data class SubjectAttendanceSummary(
    val subjectId: Long,
    val subjectName: String,
    val teacher: String,
    val credits: Int,
    val targetPercentage: Int,
    val presentCount: Int,
    val totalCount: Int
) {
    val absentCount: Int get() = (totalCount - presentCount).coerceAtLeast(0)
    val percentage: Float? get() = if (totalCount == 0) null else (presentCount * 100f) / totalCount
}

data class OverallAttendanceSummary(
    val presentCount: Int,
    val totalCount: Int
) {
    val absentCount: Int get() = (totalCount - presentCount).coerceAtLeast(0)
    val percentage: Float? get() = if (totalCount == 0) null else (presentCount * 100f) / totalCount
}
