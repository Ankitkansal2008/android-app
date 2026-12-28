package com.studysetu.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.backup.BackupManager
import com.studysetu.app.backup.BackupValidationResult
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notes.NoteAttachmentStorage
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.practice.GeminiPracticeGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteAttachmentsTest {

    private lateinit var context: Context
    private lateinit var db: StudySetuDatabase
    private lateinit var repository: StudyRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = StudyPreferences(context)
        val scheduler = ReminderScheduler(context, db, prefs)
        repository = StudyRepository(db, prefs, scheduler)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun attachmentStorage_mimeResolutionExtensionAndFormatting() {
        assertTrue(NoteAttachmentStorage.isImageMime("image/jpeg"))
        assertTrue(NoteAttachmentStorage.isPdfMime("application/pdf"))
        assertTrue(NoteAttachmentStorage.isSupportedMime("image/png"))
        assertFalse(NoteAttachmentStorage.isSupportedMime("video/mp4"))

        assertEquals("application/pdf", NoteAttachmentStorage.resolveMimeType("application/octet-stream", "notes.PDF"))
        assertEquals("image/jpeg", NoteAttachmentStorage.resolveMimeType(null, "board.jpg"))
        assertEquals("pdf", NoteAttachmentStorage.sanitizeExtension("application/pdf", "lecture"))
        assertEquals("png", NoteAttachmentStorage.sanitizeExtension("image/png", "slide.png"))

        assertEquals("512 B", NoteAttachmentStorage.formatFileSize(512))
        assertEquals("2 KB", NoteAttachmentStorage.formatFileSize(2048))
        assertEquals("1.5 MB", NoteAttachmentStorage.formatFileSize(1_572_864))
    }

    @Test
    fun noteAttachments_crudDeletesFilesAndRoundTripsBackup() = runBlocking {
        val subjId = repository.addSubject("DBMS", "Teacher A", 4)
        val noteId = repository.addSubjectNote(subjId, "Indexing", "B+ tree summary")

        val tempDir = File(context.filesDir, "test_att").apply { mkdirs() }
        val imgFile = File(tempDir, "bplus.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val pdfFile = File(tempDir, "slides.pdf").apply { writeBytes(byteArrayOf(5, 6, 7)) }

        repository.addNoteAttachment(noteId, "bplus.jpg", "image/jpeg", imgFile.absolutePath, imgFile.length())
        repository.addNoteAttachment(noteId, "slides.pdf", "application/pdf", pdfFile.absolutePath, pdfFile.length())

        val attachments = repository.observeAttachmentsForNote(noteId).first()
        assertEquals(2, attachments.size)

        // Backup & validation includes note_attachments
        val json = repository.exportBackupJson()
        val validation = BackupManager.validateBackupJson(json)
        assertTrue(validation is BackupValidationResult.Valid)
        val valid = validation as BackupValidationResult.Valid
        assertEquals(2, valid.summary.attachmentsCount)

        // Delete one attachment removes DB row and local file
        repository.deleteNoteAttachment(attachments.first { it.displayName == "bplus.jpg" })
        assertEquals(1, repository.observeAttachmentsForNote(noteId).first().size)
        assertFalse(imgFile.exists())
        assertTrue(pdfFile.exists())

        // Delete parent note removes remaining DB row and local file
        val note = repository.observeSubjectNotes().first().first()
        repository.deleteSubjectNote(note)
        assertTrue(repository.observeAllNoteAttachments().first().isEmpty())
        assertFalse(pdfFile.exists())

        // Restore brings metadata rows back
        repository.restoreFromBackup(valid.payload)
        assertEquals(2, repository.observeAllNoteAttachments().first().size)
    }

    @Test
    fun backupValidation_rejectsBrokenNoteAttachmentReference() {
        val badJson = """{"app":"StudySetu","schemaVersion":1,"data":{"subjects":[{"id":1,"name":"OS"}],"subject_notes":[{"id":1,"subjectId":1,"title":"Ch1","content":""}],"note_attachments":[{"id":1,"noteId":999,"displayName":"x.pdf","mimeType":"application/pdf","localPath":"/tmp/x.pdf","sizeBytes":10}]}}"""
        val res = BackupManager.validateBackupJson(badJson)
        assertTrue(res is BackupValidationResult.Invalid)
        assertTrue((res as BackupValidationResult.Invalid).reason.contains("Broken reference", ignoreCase = true))
    }

    @Test
    fun geminiPracticeGenerator_includesNoteTextAndInlineImagesInPayloads() {
        val fakeImages = listOf("image/jpeg" to "QUJDRA==")

        val quizJson = GeminiPracticeGenerator.buildQuizRequestJson(
            subjectName = "OS",
            chapterName = "Deadlocks",
            notesText = "Banker's algorithm checks safe state.",
            images = fakeImages
        )
        val quizParts = quizJson.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(2, quizParts.length())
        assertTrue(quizParts.getJSONObject(0).getString("text").contains("Banker's algorithm"))
        val quizInline = quizParts.getJSONObject(1).getJSONObject("inlineData")
        assertEquals("image/jpeg", quizInline.getString("mimeType"))
        assertEquals("QUJDRA==", quizInline.getString("data"))

        val cardsJson = GeminiPracticeGenerator.buildFlashcardsRequestJson(
            subjectName = "OS",
            topicOrNotes = "Paging and TLB hit ratio",
            images = fakeImages
        )
        val cardParts = cardsJson.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(2, cardParts.length())
        assertTrue(cardParts.getJSONObject(0).getString("text").contains("TLB hit ratio"))
        assertEquals("QUJDRA==", cardParts.getJSONObject(1).getJSONObject("inlineData").getString("data"))
    }
}
