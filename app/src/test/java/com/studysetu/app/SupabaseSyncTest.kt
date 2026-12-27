package com.studysetu.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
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
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.sync.AuthResult
import com.studysetu.app.sync.CloudSyncManager
import com.studysetu.app.sync.LastWriteWinsMerger
import com.studysetu.app.sync.RemoteRow
import com.studysetu.app.sync.SupabaseClient
import com.studysetu.app.sync.SupabasePreferences
import com.studysetu.app.sync.SupabaseSession
import com.studysetu.app.sync.SyncEntityCodec
import com.studysetu.app.sync.SyncResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SupabaseSyncTest {

    private lateinit var context: Context
    private lateinit var db: StudySetuDatabase
    private lateinit var syncPrefs: SupabasePreferences
    private lateinit var serverSocket: ServerSocket
    private lateinit var baseUrl: String
    private val running = AtomicBoolean(true)
    private val remoteTables = ConcurrentHashMap<String, MutableMap<Long, JSONObject>>()
    private val requestCount = AtomicInteger(0)
    @Volatile private var confirmEmailOnSignUp = false
    private val refreshCalled = AtomicInteger(0)
    private val remoteDataCallbacks = AtomicInteger(0)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("studysetu_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        syncPrefs = SupabasePreferences(context)
        remoteTables.clear()
        requestCount.set(0)
        refreshCalled.set(0)
        remoteDataCallbacks.set(0)
        confirmEmailOnSignUp = false
        running.set(true)

        serverSocket = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
        baseUrl = "http://127.0.0.1:${serverSocket.localPort}"

        thread(isDaemon = true, name = "supabase-mock-http") {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                try {
                    client.use { socket ->
                        val input = BufferedInputStream(socket.getInputStream())
                        var contentLength = 0

                        fun readLine(): String {
                            val sb = StringBuilder()
                            while (true) {
                                val b = input.read()
                                if (b == -1 || b == '\n'.code) break
                                if (b != '\r'.code) sb.append(b.toChar())
                            }
                            return sb.toString()
                        }

                        val requestLine = readLine()
                        if (requestLine.isBlank()) return@use
                        val parts = requestLine.split(" ")
                        val method = parts.getOrElse(0) { "GET" }
                        val rawTarget = parts.getOrElse(1) { "/" }
                        val path = rawTarget.substringBefore("?")
                        val query = rawTarget.substringAfter("?", "")

                        while (true) {
                            val line = readLine()
                            if (line.isEmpty()) break
                            val colon = line.indexOf(':')
                            if (colon > 0) {
                                val k = line.substring(0, colon).trim().lowercase()
                                val v = line.substring(colon + 1).trim()
                                if (k == "content-length") contentLength = v.toIntOrNull() ?: 0
                            }
                        }

                        val bodyBytes = ByteArray(contentLength)
                        var read = 0
                        while (read < contentLength) {
                            val n = input.read(bodyBytes, read, contentLength - read)
                            if (n <= 0) break
                            read += n
                        }
                        val body = String(bodyBytes, 0, read, Charsets.UTF_8)

                        val (code, respBody) = handleRequest(method, path, query, body)
                        val respBytes = respBody.toByteArray(Charsets.UTF_8)
                        val header = buildString {
                            append("HTTP/1.1 $code OK\r\n")
                            append("Content-Type: application/json\r\n")
                            append("Content-Length: ${respBytes.size}\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        val out = socket.getOutputStream()
                        out.write(header.toByteArray(Charsets.UTF_8))
                        if (respBytes.isNotEmpty()) out.write(respBytes)
                        out.flush()
                    }
                } catch (_: Exception) {
                    // Ignore transient test socket close
                }
            }
        }
    }

    private fun handleRequest(method: String, path: String, query: String, body: String): Pair<Int, String> {
        requestCount.incrementAndGet()
        return when {
            path == "/auth/v1/signup" -> {
                val email = JSONObject(body).optString("email", "user@example.com")
                val resp = if (confirmEmailOnSignUp) {
                    JSONObject().put("id", "user-123").put("email", email).toString()
                } else {
                    sessionJson("user-123", email, "tok-1", "ref-1", 3600)
                }
                200 to resp
            }
            path == "/auth/v1/token" -> {
                val json = JSONObject(body)
                if (query.contains("refresh_token")) {
                    refreshCalled.incrementAndGet()
                    200 to sessionJson("user-123", "student@example.com", "tok-refreshed", "ref-2", 3600)
                } else {
                    val email = json.optString("email", "student@example.com")
                    200 to sessionJson("user-123", email, "tok-1", "ref-1", 3600)
                }
            }
            path == "/auth/v1/logout" -> 204 to ""
            path.startsWith("/rest/v1/") -> {
                val tableName = path.removePrefix("/rest/v1/").substringBefore("/")
                val table = remoteTables.getOrPut(tableName) { ConcurrentHashMap() }
                when (method) {
                    "GET" -> {
                        val arr = JSONArray()
                        table.values.sortedBy { it.getLong("local_id") }.forEach { arr.put(it) }
                        200 to arr.toString()
                    }
                    "POST" -> {
                        val arr = JSONArray(body)
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            table[obj.getLong("local_id")] = obj
                        }
                        201 to ""
                    }
                    "PATCH" -> {
                        val localId = Regex("local_id=eq\\.(\\d+)").find(query)?.groupValues?.get(1)?.toLongOrNull()
                        val patch = JSONObject(body)
                        if (localId != null) {
                            val existing = table[localId]
                            if (existing != null) {
                                existing.put("is_deleted", patch.optBoolean("is_deleted", true))
                                existing.put("updated_at", patch.optLong("updated_at", 0L))
                            }
                        }
                        204 to ""
                    }
                    else -> 405 to "{}"
                }
            }
            else -> 404 to "{}"
        }
    }

    @After
    fun tearDown() {
        running.set(false)
        runCatching { serverSocket.close() }
        db.close()
    }

    private fun createManager(url: String = baseUrl, key: String = "sb_publishable_test"): CloudSyncManager {
        val client = SupabaseClient(baseUrlProvider = { url }, anonKeyProvider = { key })
        return CloudSyncManager(
            db = db,
            prefs = syncPrefs,
            client = client,
            onRemoteDataApplied = { remoteDataCallbacks.incrementAndGet() }
        )
    }

    private fun sessionJson(userId: String, email: String, token: String, refresh: String, expiresIn: Long): String =
        JSONObject()
            .put("access_token", token)
            .put("refresh_token", refresh)
            .put("expires_in", expiresIn)
            .put("user", JSONObject().put("id", userId).put("email", email))
            .toString()

    @Test
    fun lastWriteWinsMerger_handlesUploadDownloadConflictsAndTombstones() {
        val remoteRows = listOf(
            RemoteRow(1L, updatedAtMillis = 200L, isDeleted = false, json = JSONObject()), // remote newer than local(100)
            RemoteRow(2L, updatedAtMillis = 100L, isDeleted = false, json = JSONObject()), // local(250) newer than remote
            RemoteRow(3L, updatedAtMillis = 500L, isDeleted = false, json = JSONObject()), // remote only
            RemoteRow(4L, updatedAtMillis = 300L, isDeleted = true, json = JSONObject()),  // remote tombstone newer than local(100)
            RemoteRow(5L, updatedAtMillis = 100L, isDeleted = false, json = JSONObject())  // local tombstone(400) newer
        )
        val plan = LastWriteWinsMerger.planMerge(
            localIds = setOf(1L, 2L, 4L, 6L),
            localUpdatedAt = mapOf(1L to 100L, 2L to 250L, 4L to 100L, 6L to 50L),
            localTombstones = mapOf(5L to 400L),
            remoteRows = remoteRows
        )

        assertEquals(listOf(1L, 3L), plan.toDownload.map { it.localId }.sorted())
        assertEquals(listOf(2L, 6L), plan.toUploadIds.sorted())
        assertEquals(listOf(4L), plan.toDeleteLocal)
        assertEquals(mapOf(5L to 400L), plan.toPushTombstones)
    }

    @Test
    fun formatLastSynced_formatsAllRanges() {
        val now = 1_700_000_000_000L
        val zone = ZoneOffset.UTC
        assertEquals("Not synced yet", LastWriteWinsMerger.formatLastSynced(0L, now, zone))
        assertEquals("Just now", LastWriteWinsMerger.formatLastSynced(now - 10_000L, now, zone))
        assertEquals("5 min ago", LastWriteWinsMerger.formatLastSynced(now - 5 * 60_000L, now, zone))
        assertTrue(LastWriteWinsMerger.formatLastSynced(now - 2 * 3_600_000L, now, zone).startsWith("Today,"))
        assertTrue(LastWriteWinsMerger.formatLastSynced(now - 48 * 3_600_000L, now, zone).contains(","))
    }

    @Test
    fun entityCodec_roundTripsAll15Tables() {
        val uid = "user-abc"
        val ts = 123456789L

        val subject = SubjectEntity(1, "Subject 1", "Teacher A", 4, 80)
        assertEquals(subject, SyncEntityCodec.subjectFromJson(SyncEntityCodec.toJson(subject, uid, ts)))

        val tt = TimetableEntryEntity(2, 1, 1, 540, 600, "Room-101")
        assertEquals(tt, SyncEntityCodec.timetableFromJson(SyncEntityCodec.toJson(tt, uid, ts)))

        val att = AttendanceRecordEntity(3, 1, 20468L, true)
        assertEquals(att, SyncEntityCodec.attendanceFromJson(SyncEntityCodec.toJson(att, uid, ts)))

        val exam = ExamEntity(4, 1, 20480L, ExamType.END_SEM)
        assertEquals(exam, SyncEntityCodec.examFromJson(SyncEntityCodec.toJson(exam, uid, ts)))

        val task = TaskEntity(5, "Submit record", null, 20470L, true, 100L)
        assertEquals(task, SyncEntityCodec.taskFromJson(SyncEntityCodec.toJson(task, uid, ts)))

        val gpa = GpaEntryEntity(6, 2, "Maths", 4, 9, "A+")
        assertEquals(gpa, SyncEntityCodec.gpaFromJson(SyncEntityCodec.toJson(gpa, uid, ts)))

        val plan = StudyPlanSessionEntity(7, 20468L, "Subject 1", "Topic", 60, true, 200L)
        assertEquals(plan, SyncEntityCodec.studyPlanFromJson(SyncEntityCodec.toJson(plan, uid, ts)))

        val session = StudySessionEntity(8, 1, "Subject 1", "25/5", 25, 20468L, 300L)
        assertEquals(session, SyncEntityCodec.studySessionFromJson(SyncEntityCodec.toJson(session, uid, ts)))

        val chapter = SyllabusChapterEntity(9, 1, "Unit 1", true, 400L)
        assertEquals(chapter, SyncEntityCodec.syllabusFromJson(SyncEntityCodec.toJson(chapter, uid, ts)))

        val quiz = QuizEntity(10, "Quiz", "Subject 1", "Unit 1", 5, 4, 500L)
        assertEquals(quiz, SyncEntityCodec.quizFromJson(SyncEntityCodec.toJson(quiz, uid, ts)))

        val qq = QuizQuestionEntity(11, 10, "Q?", "A", "B", "C", "D", 2, "Exp", 1)
        assertEquals(qq, SyncEntityCodec.quizQuestionFromJson(SyncEntityCodec.toJson(qq, uid, ts)))

        val deck = FlashcardDeckEntity(12, "Deck", "Subject 1", "Notes", 600L)
        assertEquals(deck, SyncEntityCodec.flashcardDeckFromJson(SyncEntityCodec.toJson(deck, uid, ts)))

        val card = FlashcardEntity(13, 12, "Front", "Back", FlashcardStatus.KNOWN)
        assertEquals(card, SyncEntityCodec.flashcardFromJson(SyncEntityCodec.toJson(card, uid, ts)))

        val rev = RevisionItemEntity(14, 9, 1, "Unit 1", "Subject 1", 3, 20471L, false, null)
        assertEquals(rev, SyncEntityCodec.revisionFromJson(SyncEntityCodec.toJson(rev, uid, ts)))

        val chat = ChatMessageEntity(15, "model", "Answer", "Subject 1", 700L)
        assertEquals(chat, SyncEntityCodec.chatMessageFromJson(SyncEntityCodec.toJson(chat, uid, ts)))
    }

    @Test
    fun offlineWithoutLogin_skipsNetworkCallsCompletely() = runBlocking {
        val manager = createManager()
        val result = manager.syncNow()
        assertEquals(SyncResult.Skipped, result)
        assertEquals(0, requestCount.get())
    }

    @Test
    fun signUp_handlesEmailConfirmationRequired() = runBlocking {
        confirmEmailOnSignUp = true
        val manager = createManager()
        val result = manager.signUp("student@example.com", "secret123")
        assertTrue(result is AuthResult.EmailConfirmationRequired)
        assertNull(manager.state.value.session)
        assertTrue(manager.state.value.authMessage.orEmpty().contains("confirm"))
    }

    @Test
    fun signIn_uploadsLocalDataDownloadsRemoteDataAndSignOutKeepsLocalData() = runBlocking {
        db.subjectDao().insert(SubjectEntity(1, "Local Subject", "Teacher L", 4, 75))
        db.chatDao().insert(ChatMessageEntity(1, "user", "Hello cloud", "Local Subject", 100L))

        remoteTables.getOrPut("subjects") { ConcurrentHashMap() }[2L] =
            SyncEntityCodec.toJson(SubjectEntity(2, "Cloud Subject", "Teacher C", 3, 80), "user-123", 999_999L)

        val manager = createManager()
        val auth = manager.signIn("student@example.com", "password123")
        assertTrue(auth is AuthResult.Success)
        assertNotNull(manager.state.value.session)
        assertTrue(manager.state.value.lastSyncedAtMillis > 0L)

        assertNotNull(remoteTables["subjects"]?.get(1L))
        assertNotNull(remoteTables["chat_messages"]?.get(1L))
        val localNames = db.subjectDao().getAll().map { it.name }.sorted()
        assertEquals(listOf("Cloud Subject", "Local Subject"), localNames)
        assertTrue(remoteDataCallbacks.get() >= 1)

        manager.signOut()
        assertNull(manager.state.value.session)
        assertEquals(0L, manager.state.value.lastSyncedAtMillis)
        assertEquals(2, db.subjectDao().count())
        assertEquals(1, db.chatDao().observeAll().first().size)
    }

    @Test
    fun syncNow_refreshesExpiredTokenAndAppliesRemoteTombstone() = runBlocking {
        val manager = createManager()
        val prefs = StudyPreferences(context)
        val repo = StudyRepository(db, prefs, ReminderScheduler(context, db, prefs), syncManager = manager)

        val id = repo.addSubject("To Delete", "", 4)
        syncPrefs.saveSession(
            SupabaseSession(
                userId = "user-123",
                email = "student@example.com",
                accessToken = "old-token",
                refreshToken = "old-refresh",
                expiresAtMillis = System.currentTimeMillis() - 10_000L
            )
        )
        val mgr2 = createManager()
        remoteTables.getOrPut("subjects") { ConcurrentHashMap() }[id] =
            SyncEntityCodec.toJson(SubjectEntity(id, "To Delete", "", 4, 75), "user-123", System.currentTimeMillis() + 60_000L)
                .put("is_deleted", true)

        val res = mgr2.syncNow()
        assertTrue(res is SyncResult.Success)
        assertEquals(1, refreshCalled.get())
        assertEquals(0, db.subjectDao().count())
    }
}
