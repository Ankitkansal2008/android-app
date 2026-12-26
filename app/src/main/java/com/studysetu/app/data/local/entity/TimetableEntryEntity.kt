package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "timetable_entries",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subjectId"), Index("dayOfWeek")]
)
data class TimetableEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val subjectId: Long,
    /** 1 = Monday ... 6 = Saturday (matches java.time.DayOfWeek.value) */
    val dayOfWeek: Int,
    /** Minutes since midnight, e.g. 540 = 09:00 AM */
    val startMinutes: Int,
    /** Minutes since midnight, e.g. 600 = 10:00 AM */
    val endMinutes: Int,
    val room: String
)
