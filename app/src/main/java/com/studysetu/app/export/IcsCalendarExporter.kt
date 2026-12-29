package com.studysetu.app.export

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.core.content.FileProvider
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.TaskWithSubject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Generates RFC 5545 compliant .ics calendars for exams and task due dates
 * (compatible with Google Calendar, Apple Calendar, and Outlook), and provides
 * one-tap ACTION_INSERT helpers for adding a single event directly to Google Calendar.
 */
object IcsCalendarExporter {

    private const val SHARED_DIR = "shared"
    const val COMBINED_FILE_NAME = "studysetu-calendar.ics"
    const val EXAMS_FILE_NAME = "studysetu-exams.ics"
    const val TASKS_FILE_NAME = "studysetu-tasks.ics"

    private val basicDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val utcStampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    fun generateExamsIcs(
        exams: List<ExamWithSubject>,
        now: Instant = Instant.now()
    ): String = generateCalendarIcs(
        exams = exams,
        tasks = emptyList(),
        calendarName = "StudySetu Exams",
        now = now
    )

    fun generateTasksIcs(
        tasks: List<TaskWithSubject>,
        includeCompleted: Boolean = false,
        now: Instant = Instant.now()
    ): String = generateCalendarIcs(
        exams = emptyList(),
        tasks = tasks,
        calendarName = "StudySetu Tasks",
        includeCompletedTasks = includeCompleted,
        now = now
    )

    fun generateCalendarIcs(
        exams: List<ExamWithSubject>,
        tasks: List<TaskWithSubject>,
        calendarName: String = "StudySetu Academic Calendar",
        includeCompletedTasks: Boolean = false,
        now: Instant = Instant.now()
    ): String {
        val dtStamp = utcStampFormatter.format(now)
        val lines = mutableListOf<String>()

        lines += "BEGIN:VCALENDAR"
        lines += "VERSION:2.0"
        lines += "PRODID:-//StudySetu//Academic Calendar//EN"
        lines += "CALSCALE:GREGORIAN"
        lines += "METHOD:PUBLISH"
        lines += "X-WR-CALNAME:${escapeIcsText(calendarName)}"

        exams.sortedBy { it.exam.dateEpochDay }.forEach { item ->
            val date = LocalDate.ofEpochDay(item.exam.dateEpochDay)
            val nextDate = date.plusDays(1)
            val summary = "${item.subjectName} (${item.exam.type.label} Exam)"
            val description = buildString {
                append("Exam type: ${item.exam.type.label}")
                if (item.teacherName.isNotBlank()) {
                    append("\nTeacher: ${item.teacherName}")
                }
                append("\nExported from StudySetu")
            }

            lines += "BEGIN:VEVENT"
            lines += "UID:studysetu-exam-${item.exam.id}@studysetu.app"
            lines += "DTSTAMP:$dtStamp"
            lines += "DTSTART;VALUE=DATE:${date.format(basicDateFormatter)}"
            lines += "DTEND;VALUE=DATE:${nextDate.format(basicDateFormatter)}"
            lines += "SUMMARY:${escapeIcsText(summary)}"
            lines += "DESCRIPTION:${escapeIcsText(description)}"
            lines += "CATEGORIES:Exam,${escapeIcsText(item.exam.type.label)}"
            lines += "BEGIN:VALARM"
            lines += "TRIGGER:-P1D"
            lines += "ACTION:DISPLAY"
            lines += "DESCRIPTION:${escapeIcsText("Exam tomorrow: $summary")}"
            lines += "END:VALARM"
            lines += "END:VEVENT"
        }

        val exportTasks = if (includeCompletedTasks) tasks else tasks.filter { !it.task.isDone }
        exportTasks.sortedBy { it.task.dueDateEpochDay }.forEach { item ->
            val date = LocalDate.ofEpochDay(item.task.dueDateEpochDay)
            val nextDate = date.plusDays(1)
            val summary = if (!item.subjectName.isNullOrBlank()) {
                "${item.task.title} (${item.subjectName})"
            } else {
                item.task.title
            }
            val description = buildString {
                append("StudySetu Task")
                if (!item.subjectName.isNullOrBlank()) {
                    append("\nSubject: ${item.subjectName}")
                }
                append("\nStatus: ${if (item.task.isDone) "Completed" else "Pending"}")
            }

            lines += "BEGIN:VEVENT"
            lines += "UID:studysetu-task-${item.task.id}@studysetu.app"
            lines += "DTSTAMP:$dtStamp"
            lines += "DTSTART;VALUE=DATE:${date.format(basicDateFormatter)}"
            lines += "DTEND;VALUE=DATE:${nextDate.format(basicDateFormatter)}"
            lines += "SUMMARY:${escapeIcsText("Due: $summary")}"
            lines += "DESCRIPTION:${escapeIcsText(description)}"
            lines += "CATEGORIES:Task"
            lines += "BEGIN:VALARM"
            lines += "TRIGGER:PT8H"
            lines += "ACTION:DISPLAY"
            lines += "DESCRIPTION:${escapeIcsText("Due today: $summary")}"
            lines += "END:VALARM"
            lines += "END:VEVENT"
        }

        lines += "END:VCALENDAR"
        return lines.joinToString(separator = "\r\n", postfix = "\r\n") { foldLine(it) }
    }

    internal fun escapeIcsText(raw: String): String = raw
        .replace("\\", "\\\\")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace(";", "\\;")
        .replace(",", "\\,")

    /**
     * Folds content lines longer than 75 UTF-8 octets per RFC 5545 Section 3.1.
     */
    internal fun foldLine(line: String, maxOctets: Int = 75): String {
        val bytes = line.toByteArray(Charsets.UTF_8)
        if (bytes.size <= maxOctets) return line

        val result = StringBuilder()
        var currentLineOctets = 0
        var i = 0
        while (i < line.length) {
            val codePoint = line.codePointAt(i)
            val charStr = String(Character.toChars(codePoint))
            val charOctets = charStr.toByteArray(Charsets.UTF_8).size
            val limit = if (result.isEmpty()) maxOctets else maxOctets - 1
            if (currentLineOctets > 0 && currentLineOctets + charOctets > limit) {
                result.append("\r\n ")
                currentLineOctets = 0
            }
            result.append(charStr)
            currentLineOctets += charOctets
            i += Character.charCount(codePoint)
        }
        return result.toString()
    }

    fun saveAndShareIcs(
        context: Context,
        fileName: String,
        icsContent: String,
        chooserTitle: String = "Export to Google Calendar (.ics)"
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(icsContent, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/calendar"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "StudySetu Academic Calendar")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
        file
    }

    fun openExamInCalendarApp(context: Context, item: ExamWithSubject): Result<Unit> = runCatching {
        val date = LocalDate.ofEpochDay(item.exam.dateEpochDay)
        val startMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val endMillis = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, "${item.subjectName} (${item.exam.type.label} Exam)")
            putExtra(
                CalendarContract.Events.DESCRIPTION,
                buildString {
                    append("Exam type: ${item.exam.type.label}")
                    if (item.teacherName.isNotBlank()) append("\nTeacher: ${item.teacherName}")
                    append("\nAdded from StudySetu")
                }
            )
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
        }
        context.startActivity(intent)
    }

    fun openTaskInCalendarApp(context: Context, item: TaskWithSubject): Result<Unit> = runCatching {
        val date = LocalDate.ofEpochDay(item.task.dueDateEpochDay)
        val startMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val endMillis = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val title = if (!item.subjectName.isNullOrBlank()) {
            "Due: ${item.task.title} (${item.subjectName})"
        } else {
            "Due: ${item.task.title}"
        }
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(
                CalendarContract.Events.DESCRIPTION,
                buildString {
                    append("StudySetu Assignment / Task")
                    if (!item.subjectName.isNullOrBlank()) append("\nSubject: ${item.subjectName}")
                }
            )
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
        }
        context.startActivity(intent)
    }
}
