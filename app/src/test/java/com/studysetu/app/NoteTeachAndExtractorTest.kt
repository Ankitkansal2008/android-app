package com.studysetu.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.backup.BackupManager
import com.studysetu.app.backup.BackupValidationResult
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notes.GeminiNoteTutorClient
import com.studysetu.app.notes.NoteAttachmentStorage
import com.studysetu.app.notes.NoteTeachTurn
import com.studysetu.app.notes.NoteTextExtractor
import com.studysetu.app.notifications.ReminderScheduler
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteTeachAndExtractorTest {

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

    private fun buildZip(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun extractTextFromDocxStream_parsesParagraphsAndEntities() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Operating Systems &amp; Deadlocks</w:t></w:r></w:p>
                <w:p><w:r><w:t>Mutual exclusion</w:t><w:br/><w:t>Hold &lt;and&gt; wait</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val bytes = buildZip(mapOf("word/document.xml" to xml))

        val extracted = NoteTextExtractor.extractTextFromDocxStream(ByteArrayInputStream(bytes))

        assertTrue(extracted.contains("Operating Systems & Deadlocks"))
        assertTrue(extracted.contains("Mutual exclusion"))
        assertTrue(extracted.contains("Hold <and> wait"))
    }

    @Test
    fun extractTextFromPptxStream_ordersSlidesNumerically() {
        val slide1 = """<p:sld><a:t>Intro to Normalization</a:t></p:sld>"""
        val slide2 = """<p:sld><a:t>First Normal Form (1NF)</a:t></p:sld>"""
        val slide10 = """<p:sld><a:t>BCNF Summary</a:t></p:sld>"""
        val bytes = buildZip(
            mapOf(
                "ppt/slides/slide10.xml" to slide10,
                "ppt/slides/slide2.xml" to slide2,
                "ppt/slides/slide1.xml" to slide1
            )
        )

        val extracted = NoteTextExtractor.extractTextFromPptxStream(ByteArrayInputStream(bytes))

        val idx1 = extracted.indexOf("--- Slide 1 ---")
        val idx2 = extracted.indexOf("--- Slide 2 ---")
        val idx10 = extracted.indexOf("--- Slide 10 ---")
        assertTrue("Slide 1 marker missing", idx1 >= 0)
        assertTrue("Slide 2 should follow Slide 1", idx2 > idx1)
        assertTrue("Slide 10 should follow Slide 2", idx10 > idx2)
        assertTrue(extracted.contains("Intro to Normalization"))
        assertTrue(extracted.contains("First Normal Form (1NF)"))
        assertTrue(extracted.contains("BCNF Summary"))
    }

    @Test
    fun extractEmbeddedTextFromPdfBytes_readsUncompressedAndFlateStreams() {
        val contentUncompressed = "BT /F1 12 Tf 72 720 Td (Hello from uncompressed PDF stream!) Tj ET"
        val contentFlate = "BT /F1 12 Tf 72 700 Td (Second line compressed with FlateDecode!) Tj ET"
        val deflater = Deflater()
        deflater.setInput(contentFlate.toByteArray(Charsets.ISO_8859_1))
        deflater.finish()
        val deflatedOut = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            deflatedOut.write(buf, 0, n)
        }
        deflater.end()

        val pdfBytes = ByteArrayOutputStream().apply {
            write("%PDF-1.4\n1 0 obj\n<< /Length ${contentUncompressed.length} >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
            write(contentUncompressed.toByteArray(Charsets.ISO_8859_1))
            write("\nendstream\nendobj\n2 0 obj\n<< /Filter /FlateDecode /Length ${deflatedOut.size()} >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
            write(deflatedOut.toByteArray())
            write("\nendstream\nendobj\n%%EOF\n".toByteArray(Charsets.ISO_8859_1))
        }.toByteArray()

        val extracted = NoteTextExtractor.extractEmbeddedTextFromPdfBytes(pdfBytes)

        assertTrue(extracted.contains("Hello from uncompressed PDF stream!"))
        assertTrue(extracted.contains("Second line compressed with FlateDecode!"))
    }

    @Test
    fun noteAttachmentStorage_supportsOfficeMimeAndLabels() {
        assertTrue(NoteAttachmentStorage.isSupportedMime("application/vnd.openxmlformats-officedocument.presentationml.presentation", "deck.pptx"))
        assertTrue(NoteAttachmentStorage.isSupportedMime("application/vnd.ms-powerpoint", "deck.ppt"))
        assertTrue(NoteAttachmentStorage.isSupportedMime("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "notes.docx"))
        assertTrue(NoteAttachmentStorage.isSupportedMime("application/msword", "notes.doc"))
        assertTrue(NoteAttachmentStorage.isSupportedMime("application/octet-stream", "unit1.pptx"))
        val resolvedPptx = NoteAttachmentStorage.resolveMimeType("application/octet-stream", "unit1.pptx")
        assertTrue(NoteAttachmentStorage.isSupportedMime(resolvedPptx, "unit1.pptx"))
        assertFalse(NoteAttachmentStorage.isSupportedMime("application/octet-stream", "archive.zip"))
        assertFalse(NoteAttachmentStorage.isSupportedMime("application/zip", "archive.zip"))

        assertEquals("PDF", NoteAttachmentStorage.fileKindLabel("application/pdf", "ch1.pdf"))
        assertEquals("Image", NoteAttachmentStorage.fileKindLabel("image/png", "board.png"))
        assertEquals("PPTX", NoteAttachmentStorage.fileKindLabel("", "slides.pptx"))
        assertEquals("PPT", NoteAttachmentStorage.fileKindLabel("", "slides.ppt"))
        assertEquals("DOCX", NoteAttachmentStorage.fileKindLabel("", "report.docx"))
        assertEquals("DOC", NoteAttachmentStorage.fileKindLabel("", "report.doc"))
    }

    @Test
    fun geminiNoteTutorClient_groundsSystemPromptAndAttachesImagesOnFirstTurn() {
        val json = GeminiNoteTutorClient.buildNoteTeachRequestJson(
            subjectName = "Operating Systems",
            noteTitle = "Deadlocks",
            noteSourceText = "Coffman conditions: Mutual exclusion, Hold and wait, No preemption, Circular wait.",
            images = listOf("image/jpeg" to "ZmFrZS1iYXNlNjQ="),
            history = listOf(
                NoteTeachTurn(id = 1L, isUser = true, text = "Explain this note simply."),
                NoteTeachTurn(id = 2L, isUser = false, text = "Here are the 4 conditions..."),
                NoteTeachTurn(id = 3L, isUser = true, text = "Give an example of circular wait.")
            )
        )

        val systemText = json.getJSONObject("systemInstruction")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
        assertTrue(systemText.contains("Operating Systems"))
        assertTrue(systemText.contains("Deadlocks"))
        assertTrue(systemText.contains("plain text"))

        val contents = json.getJSONArray("contents")
        assertEquals(3, contents.length())
        val firstParts = contents.getJSONObject(0).getJSONArray("parts")
        val firstText = firstParts.getJSONObject(0).getString("text")
        assertTrue(firstText.contains("NOTE CONTENT:"))
        assertTrue(firstText.contains("Coffman conditions"))
        assertEquals(2, firstParts.length())
        val inline = firstParts.getJSONObject(1).getJSONObject("inlineData")
        assertEquals("image/jpeg", inline.getString("mimeType"))
        assertEquals("ZmFrZS1iYXNlNjQ=", inline.getString("data"))

        val lastParts = contents.getJSONObject(2).getJSONArray("parts")
        assertEquals(1, lastParts.length())
        assertEquals("Give an example of circular wait.", lastParts.getJSONObject(0).getString("text"))
    }

    @Test
    fun repositoryAndBackup_recomputeAndRoundTripExtractedText() = runBlocking {
        val subjectId = repository.addSubject("DBMS", "Teacher A", 4)
        val noteId = repository.addSubjectNote(subjectId, "Unit 3", "")

        val att1Id = repository.addNoteAttachment(
            noteId = noteId,
            displayName = "slides.pptx",
            mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            localPath = "/tmp/slides.pptx",
            sizeBytes = 2048,
            extractedText = "ACID properties guarantee reliable transactions."
        )
        val att2Id = repository.addNoteAttachment(
            noteId = noteId,
            displayName = "handout.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            localPath = "/tmp/handout.docx",
            sizeBytes = 1024,
            extractedText = "Two-phase locking prevents lost updates."
        )

        val afterAdd = repository.getSubjectNoteById(noteId)!!
        assertTrue(afterAdd.extractedText.contains("[slides.pptx]"))
        assertTrue(afterAdd.extractedText.contains("ACID properties"))
        assertTrue(afterAdd.extractedText.contains("[handout.docx]"))
        assertTrue(afterAdd.extractedText.contains("Two-phase locking"))

        // Verify backup exports and restores extractedText cleanly
        val json = repository.exportBackupJson()
        val result = BackupManager.validateBackupJson(json)
        assertTrue("Expected valid backup but got $result", result is BackupValidationResult.Valid)
        val parsed = (result as BackupValidationResult.Valid).payload
        assertEquals(1, parsed.subjectNotes.size)
        assertTrue(parsed.subjectNotes[0].extractedText.contains("ACID properties"))
        assertEquals(2, parsed.noteAttachments.size)
        assertTrue(parsed.noteAttachments.any { it.id == att1Id && it.extractedText.contains("ACID") })
        assertTrue(parsed.noteAttachments.any { it.id == att2Id && it.extractedText.contains("Two-phase") })

        val att1 = parsed.noteAttachments.first { it.id == att1Id }
        repository.deleteNoteAttachment(att1)
        val afterDelete = repository.getSubjectNoteById(noteId)!!
        assertFalse(afterDelete.extractedText.contains("ACID properties"))
        assertTrue(afterDelete.extractedText.contains("Two-phase locking"))
    }
}
