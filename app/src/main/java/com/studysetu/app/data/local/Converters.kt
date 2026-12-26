package com.studysetu.app.data.local

import androidx.room.TypeConverter
import com.studysetu.app.data.local.entity.ExamType

class Converters {
    @TypeConverter
    fun fromExamType(value: ExamType): String = value.name

    @TypeConverter
    fun toExamType(value: String): ExamType = ExamType.valueOf(value)
}
