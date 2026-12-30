package com.studysetu.app.util

import com.studysetu.app.data.local.model.TimetableWithSubject
import org.json.JSONArray
import org.json.JSONObject

data class TimetableClash(
    val existing: TimetableWithSubject,
    val dayOfWeek: Int,
    val startMinutes: Int,
    val endMinutes: Int
)

data class ArchivedTimetableItem(
    val subjectName: String,
    val dayOfWeek: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val room: String
)

object TimetableExtras {

    /**
     * Half-open interval overlap: [startA, endA) clashes with [startB, endB)
     * iff startA < endB && startB < endA. Back-to-back classes (e.g. 10:00–11:00
     * and 11:00–12:00) do NOT clash.
     */
    fun timesOverlap(startA: Int, endA: Int, startB: Int, endB: Int): Boolean =
        startA < endB && startB < endA

    fun detectClashes(
        dayOfWeek: Int,
        startMinutes: Int,
        endMinutes: Int,
        existingEntries: List<TimetableWithSubject>,
        excludeEntryId: Long? = null
    ): List<TimetableClash> {
        if (endMinutes <= startMinutes) return emptyList()
        return existingEntries.filter { item ->
            item.entry.dayOfWeek == dayOfWeek &&
                (excludeEntryId == null || item.entry.id != excludeEntryId) &&
                timesOverlap(startMinutes, endMinutes, item.entry.startMinutes, item.entry.endMinutes)
        }.map { item ->
            TimetableClash(
                existing = item,
                dayOfWeek = dayOfWeek,
                startMinutes = startMinutes,
                endMinutes = endMinutes
            )
        }
    }

    fun encodeTimetableSnapshot(entries: List<TimetableWithSubject>): String {
        val arr = JSONArray()
        entries.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("subjectName", item.subjectName)
                    put("dayOfWeek", item.entry.dayOfWeek)
                    put("startMinutes", item.entry.startMinutes)
                    put("endMinutes", item.entry.endMinutes)
                    put("room", item.entry.room)
                }
            )
        }
        return arr.toString()
    }

    fun decodeTimetableSnapshot(rawJson: String?): List<ArchivedTimetableItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val subject = obj.optString("subjectName").trim()
                    val day = obj.optInt("dayOfWeek", 0)
                    val start = obj.optInt("startMinutes", -1)
                    val end = obj.optInt("endMinutes", -1)
                    if (subject.isNotEmpty() && day in 1..6 && start >= 0 && end > start) {
                        add(
                            ArchivedTimetableItem(
                                subjectName = subject,
                                dayOfWeek = day,
                                startMinutes = start,
                                endMinutes = end,
                                room = obj.optString("room").trim()
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
