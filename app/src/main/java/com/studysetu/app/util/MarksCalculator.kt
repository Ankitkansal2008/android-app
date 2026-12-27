package com.studysetu.app.util

import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.entity.InternalMarkEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class SubjectMarkSummary(
    val scored: Double,
    val maxTotal: Double,
    val percent: Float,
    val componentsCount: Int
)

data class ArchivedSubjectSnapshot(
    val name: String,
    val teacher: String,
    val credits: Int,
    val targetPercentage: Int,
    val presentCount: Int,
    val totalCount: Int,
    val attendancePercent: Float?,
    val test1: Double?,
    val test1Max: Double,
    val test2: Double?,
    val test2Max: Double,
    val assignment: Double?,
    val assignmentMax: Double,
    val marksPercent: Float?
)

object MarksCalculator {
    /**
     * Computes total scored / max total and % across whichever components
     * (Test 1, Test 2, Assignment) have been entered with positive max marks.
     */
    fun summarizeSubjectMark(mark: InternalMarkEntity?): SubjectMarkSummary? {
        if (mark == null) return null
        var scored = 0.0
        var maxTotal = 0.0
        var count = 0

        if (mark.test1 != null && mark.test1Max > 0.0) {
            scored += mark.test1
            maxTotal += mark.test1Max
            count++
        }
        if (mark.test2 != null && mark.test2Max > 0.0) {
            scored += mark.test2
            maxTotal += mark.test2Max
            count++
        }
        if (mark.assignment != null && mark.assignmentMax > 0.0) {
            scored += mark.assignment
            maxTotal += mark.assignmentMax
            count++
        }

        if (count == 0 || maxTotal <= 0.0) return null
        val pct = ((scored / maxTotal) * 100.0).toFloat()
        return SubjectMarkSummary(
            scored = scored,
            maxTotal = maxTotal,
            percent = pct,
            componentsCount = count
        )
    }

    /**
     * Computes the overall average % across all subjects that have at least one mark entered.
     */
    fun overallAveragePercent(marks: List<InternalMarkEntity>): Float? {
        val percentages = marks.mapNotNull { summarizeSubjectMark(it)?.percent }
        if (percentages.isEmpty()) return null
        return percentages.average().toFloat()
    }

    fun formatScore(value: Double): String =
        if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(Locale.ENGLISH, "%.1f", value)
        }

    fun encodeArchivedSubjects(items: List<ArchivedSubjectSnapshot>): String {
        val arr = JSONArray()
        items.forEach { s ->
            arr.put(
                JSONObject()
                    .put("name", s.name)
                    .put("teacher", s.teacher)
                    .put("credits", s.credits)
                    .put("targetPercentage", s.targetPercentage)
                    .put("presentCount", s.presentCount)
                    .put("totalCount", s.totalCount)
                    .put("attendancePercent", s.attendancePercent?.toDouble() ?: JSONObject.NULL)
                    .put("test1", s.test1 ?: JSONObject.NULL)
                    .put("test1Max", s.test1Max)
                    .put("test2", s.test2 ?: JSONObject.NULL)
                    .put("test2Max", s.test2Max)
                    .put("assignment", s.assignment ?: JSONObject.NULL)
                    .put("assignmentMax", s.assignmentMax)
                    .put("marksPercent", s.marksPercent?.toDouble() ?: JSONObject.NULL)
            )
        }
        return arr.toString()
    }

    fun decodeArchivedSubjects(raw: String): List<ArchivedSubjectSnapshot> = runCatching {
        val arr = JSONArray(raw)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    ArchivedSubjectSnapshot(
                        name = o.optString("name", ""),
                        teacher = o.optString("teacher", ""),
                        credits = o.optInt("credits", 4),
                        targetPercentage = o.optInt("targetPercentage", 75),
                        presentCount = o.optInt("presentCount", 0),
                        totalCount = o.optInt("totalCount", 0),
                        attendancePercent = if (o.isNull("attendancePercent")) null else o.optDouble("attendancePercent").toFloat(),
                        test1 = if (o.isNull("test1")) null else o.optDouble("test1"),
                        test1Max = o.optDouble("test1Max", 20.0),
                        test2 = if (o.isNull("test2")) null else o.optDouble("test2"),
                        test2Max = o.optDouble("test2Max", 20.0),
                        assignment = if (o.isNull("assignment")) null else o.optDouble("assignment"),
                        assignmentMax = o.optDouble("assignmentMax", 10.0),
                        marksPercent = if (o.isNull("marksPercent")) null else o.optDouble("marksPercent").toFloat()
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeGpaEntries(entries: List<GpaEntryEntity>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("semester", e.semester)
                    .put("subjectName", e.subjectName)
                    .put("credits", e.credits)
                    .put("gradePoint", e.gradePoint)
                    .put("gradeLabel", e.gradeLabel)
            )
        }
        return arr.toString()
    }

    fun decodeGpaEntries(raw: String): List<GpaEntryEntity> = runCatching {
        val arr = JSONArray(raw)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    GpaEntryEntity(
                        id = (i + 1).toLong(),
                        semester = o.optInt("semester", 1),
                        subjectName = o.optString("subjectName", ""),
                        credits = o.optInt("credits", 3),
                        gradePoint = o.optInt("gradePoint", 0),
                        gradeLabel = o.optString("gradeLabel", "F")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
