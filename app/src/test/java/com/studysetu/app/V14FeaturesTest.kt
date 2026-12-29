package com.studysetu.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.export.IcsCalendarExporter
import com.studysetu.app.export.TimetablePngExporter
import com.studysetu.app.util.GlobalSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V14FeaturesTest {

    private fun sampleTimetable(): List<TimetableWithSubject> = listOf(
        TimetableWithSubject(
            entry = TimetableEntryEntity(id = 1, subjectId = 1, dayOfWeek = 1, startMinutes = 9 * 60, endMinutes = 10 * 60, room = "A-101"),
            subjectName = "DBMS",
            teacherName = "Teacher A"
        ),
        TimetableWithSubject(
            entry = TimetableEntryEntity(id = 2, subjectId = 2, dayOfWeek = 3, startMinutes = 14 * 60, endMinutes = 16 * 60, room = "Lab-2"),
            subjectName = "Operating Systems Lab",
            teacherName = "Teacher B"
        )
    )

    @Test
    fun timetablePngExporter_computesBoundsAndWritesValidPng() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val entries = sampleTimetable()

        assertEquals(8 to 17, TimetablePngExporter.computeHourBounds(emptyList()))
        assertEquals(8 to 17, TimetablePngExporter.computeHourBounds(entries))

        val lateAndEarly = entries + TimetableWithSubject(
            entry = TimetableEntryEntity(id = 3, subjectId = 3, dayOfWeek = 5, startMinutes = 7 * 60, endMinutes = 18 * 60 + 30, room = "B-202"),
            subjectName = "Extra Seminar",
            teacherName = "Teacher C"
        )
        assertEquals(7 to 19, TimetablePngExporter.computeHourBounds(lateAndEarly))

        val lightFile = TimetablePngExporter.saveTimetablePng(context, entries, isDarkTheme = false, fileName = "test_light.png")
        assertTrue(lightFile.exists())
        val bytes = lightFile.readBytes()
        assertTrue(bytes.size > 100)
        // PNG magic header: 89 50 4E 47
        assertEquals(0x89.toByte(), bytes[0])
        assertEquals(0x50.toByte(), bytes[1])
        assertEquals(0x4E.toByte(), bytes[2])
        assertEquals(0x47.toByte(), bytes[3])
        lightFile.delete()

        val darkBitmap = TimetablePngExporter.renderTimetableBitmap(entries, isDarkTheme = true)
        assertEquals(1600, darkBitmap.width)
        assertTrue(darkBitmap.height > 800)
        darkBitmap.recycle()
    }

    @Test
    fun icsCalendarExporter_generatesValidRfc5545ForExamsAndTasks() {
        val examDate = LocalDate.of(2027, 1, 15)
        val taskDate = LocalDate.of(2027, 1, 10)
        val exams = listOf(
            ExamWithSubject(
                exam = ExamEntity(id = 11, subjectId = 1, dateEpochDay = examDate.toEpochDay(), type = ExamType.END_SEM),
                subjectName = "Data Structures, Algorithms",
                teacherName = "Teacher A; Dept"
            )
        )
        val tasks = listOf(
            TaskWithSubject(
                task = TaskEntity(id = 21, title = "Lab Record\nPart 1", subjectId = 1, dueDateEpochDay = taskDate.toEpochDay(), isDone = false),
                subjectName = "DSA"
            ),
            TaskWithSubject(
                task = TaskEntity(id = 22, title = "Finished Homework", subjectId = 1, dueDateEpochDay = taskDate.toEpochDay(), isDone = true),
                subjectName = "DSA"
            )
        )
        val fixedNow = Instant.parse("2026-12-29T10:00:00Z")

        val ics = IcsCalendarExporter.generateCalendarIcs(exams, tasks, now = fixedNow)

        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.contains("VERSION:2.0\r\n"))
        assertTrue(ics.contains("UID:studysetu-exam-11@studysetu.app\r\n"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270115\r\n"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20270116\r\n"))
        assertTrue(ics.contains("Data Structures\\, Algorithms (End-Sem Exam)"))
        assertTrue(ics.contains("Teacher A\\; Dept"))
        assertTrue(ics.contains("TRIGGER:-P1D\r\n"))

        assertTrue(ics.contains("UID:studysetu-task-21@studysetu.app\r\n"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270110\r\n"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20270111\r\n"))
        assertTrue(ics.contains("Lab Record\\nPart 1"))
        assertFalse("Completed tasks should be excluded by default", ics.contains("Finished Homework"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))

        val withCompleted = IcsCalendarExporter.generateTasksIcs(tasks, includeCompleted = true, now = fixedNow)
        assertTrue(withCompleted.contains("Finished Homework"))

        val longLine = "DESCRIPTION:" + "A".repeat(120)
        val folded = IcsCalendarExporter.foldLine(longLine)
        assertTrue(folded.contains("\r\n "))
        folded.split("\r\n").forEach { segment ->
            assertTrue("Folded segment exceeded 75 octets: ${segment.length}", segment.toByteArray(Charsets.UTF_8).size <= 75)
        }
    }

    @Test
    fun globalSearchEngine_searchesAcrossAllFourEntities() {
        val subjects = listOf(
            SubjectEntity(id = 1, name = "Operating Systems", teacher = "Dr. Sharma", credits = 4),
            SubjectEntity(id = 2, name = "Database Systems", teacher = "Prof. Rao", credits = 4)
        )
        val tasks = listOf(
            TaskWithSubject(
                task = TaskEntity(id = 1, title = "Deadlock Assignment", subjectId = 1, dueDateEpochDay = LocalDate.of(2027, 1, 5).toEpochDay(), isDone = false),
                subjectName = "Operating Systems"
            ),
            TaskWithSubject(
                task = TaskEntity(id = 2, title = "ER Diagram", subjectId = 2, dueDateEpochDay = LocalDate.of(2027, 1, 6).toEpochDay(), isDone = false),
                subjectName = "Database Systems"
            )
        )
        val notes = listOf(
            SubjectNoteEntity(id = 1, subjectId = 1, title = "Unit 2 Notes", content = "Process scheduling", extractedText = "Banker algorithm handles deadlock avoidance."),
            SubjectNoteEntity(id = 2, subjectId = 2, title = "Joins", content = "Inner and outer joins", extractedText = "")
        )
        val attachments = listOf(
            NoteAttachmentEntity(id = 1, noteId = 2, displayName = "bcnf_deadlock_comparison.pdf", mimeType = "application/pdf", localPath = "/tmp/x.pdf", sizeBytes = 100, extractedText = "")
        )
        val exams = listOf(
            ExamWithSubject(
                exam = ExamEntity(id = 1, subjectId = 1, dateEpochDay = LocalDate.of(2027, 2, 1).toEpochDay(), type = ExamType.INTERNAL),
                subjectName = "Operating Systems",
                teacherName = "Dr. Sharma"
            ),
            ExamWithSubject(
                exam = ExamEntity(id = 2, subjectId = 2, dateEpochDay = LocalDate.of(2027, 2, 5).toEpochDay(), type = ExamType.END_SEM),
                subjectName = "Database Systems",
                teacherName = "Prof. Rao"
            )
        )

        assertTrue(GlobalSearchEngine.search("   ", subjects, tasks, notes, attachments, exams).isEmpty)

        val deadlockHits = GlobalSearchEngine.search("deadlock", subjects, tasks, notes, attachments, exams)
        assertEquals(0, deadlockHits.subjects.size)
        assertEquals(1, deadlockHits.tasks.size)
        assertEquals(2, deadlockHits.notes.size) // extractedText + attachment filename
        assertEquals(0, deadlockHits.exams.size)
        assertTrue(deadlockHits.notes.first { it.note.id == 1L }.snippet.contains("deadlock", ignoreCase = true))

        val osHits = GlobalSearchEngine.search("sharma", subjects, tasks, notes, attachments, exams)
        assertEquals(1, osHits.subjects.size)
        assertEquals(1, osHits.exams.size)
        assertEquals(2, osHits.totalCount)

        val dateHits = GlobalSearchEngine.search("End-Sem", subjects, tasks, notes, attachments, exams)
        assertEquals(1, dateHits.exams.size)
        assertEquals("Database Systems", dateHits.exams[0].subjectName)
    }
}
