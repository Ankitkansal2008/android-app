package com.studysetu.app.sync

import com.studysetu.app.data.local.StudySetuDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

class CloudSyncManager(
    private val db: StudySetuDatabase,
    private val prefs: SupabasePreferences,
    private val client: SupabaseClient = SupabaseClient(),
    private val onRemoteDataApplied: () -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private var debouncedSyncJob: Job? = null

    private val _state = MutableStateFlow(
        SyncState(
            isConfigured = client.isConfigured,
            session = prefs.loadSession(),
            lastSyncedAtMillis = prefs.getLastSyncedAtMillis(),
            status = if (prefs.getLastSyncedAtMillis() > 0L) {
                SyncStatus.Synced(prefs.getLastSyncedAtMillis())
            } else {
                SyncStatus.Idle
            }
        )
    )
    val state: StateFlow<SyncState> = _state.asStateFlow()

    val isSignedIn: Boolean
        get() = _state.value.session != null

    fun clearAuthMessages() {
        _state.update { it.copy(authError = null, authMessage = null) }
    }

    suspend fun signUp(email: String, password: String): AuthResult {
        val cleanEmail = email.trim()
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            val err = AuthResult.Error("Enter a valid email address.")
            _state.update { it.copy(authError = err.message, authMessage = null) }
            return err
        }
        if (password.length < 6) {
            val err = AuthResult.Error("Password must be at least 6 characters.")
            _state.update { it.copy(authError = err.message, authMessage = null) }
            return err
        }

        _state.update { it.copy(isAuthBusy = true, authError = null, authMessage = null) }
        val result = client.signUp(cleanEmail, password)
        when (result) {
            is AuthResult.Success -> {
                prefs.saveSession(result.session)
                _state.update {
                    it.copy(
                        session = result.session,
                        isAuthBusy = false,
                        authMessage = "Account created! Syncing your data…"
                    )
                }
                syncNow()
            }
            is AuthResult.EmailConfirmationRequired -> {
                _state.update {
                    it.copy(
                        isAuthBusy = false,
                        authMessage = "Check ${result.email} to confirm your account, then sign in."
                    )
                }
            }
            is AuthResult.Error -> {
                _state.update { it.copy(isAuthBusy = false, authError = result.message) }
            }
        }
        return result
    }

    suspend fun signIn(email: String, password: String): AuthResult {
        val cleanEmail = email.trim()
        if (!cleanEmail.contains("@") || password.isEmpty()) {
            val err = AuthResult.Error("Enter both your email and password.")
            _state.update { it.copy(authError = err.message, authMessage = null) }
            return err
        }

        _state.update { it.copy(isAuthBusy = true, authError = null, authMessage = null) }
        val result = client.signIn(cleanEmail, password)
        when (result) {
            is AuthResult.Success -> {
                prefs.saveSession(result.session)
                _state.update {
                    it.copy(
                        session = result.session,
                        isAuthBusy = false,
                        authMessage = "Signed in! Syncing your data…"
                    )
                }
                syncNow()
            }
            is AuthResult.EmailConfirmationRequired -> {
                _state.update {
                    it.copy(
                        isAuthBusy = false,
                        authMessage = "Confirm your email before signing in."
                    )
                }
            }
            is AuthResult.Error -> {
                _state.update { it.copy(isAuthBusy = false, authError = result.message) }
            }
        }
        return result
    }

    suspend fun signOut() {
        debouncedSyncJob?.cancel()
        val token = _state.value.session?.accessToken.orEmpty()
        _state.update { it.copy(isAuthBusy = true, authError = null, authMessage = null) }
        client.signOut(token)
        prefs.clearSession()
        _state.update {
            SyncState(
                isConfigured = client.isConfigured,
                session = null,
                status = SyncStatus.Idle,
                lastSyncedAtMillis = 0L,
                isAuthBusy = false,
                authMessage = "Signed out. Your local data stays safely on this device."
            )
        }
    }

    suspend fun deleteAccount(): Result<Unit> {
        debouncedSyncJob?.cancel()
        val session = _state.value.session
            ?: return Result.failure(IllegalStateException("Not signed in to cloud sync"))
        _state.update { it.copy(isAuthBusy = true, authError = null, authMessage = null) }
        return try {
            client.deleteAccountData(session.accessToken, session.userId)
            prefs.clearSession()
            _state.update {
                SyncState(
                    isConfigured = client.isConfigured,
                    session = null,
                    status = SyncStatus.Idle,
                    lastSyncedAtMillis = 0L,
                    isAuthBusy = false,
                    authMessage = "Cloud account data deleted and signed out. Your local data stays on this device."
                )
            }
            Result.success(Unit)
        } catch (e: SupabaseException) {
            _state.update { it.copy(isAuthBusy = false, authError = e.message) }
            Result.failure(e)
        }
    }

    fun recordLocalChange(table: SyncTable, localId: Long) {
        if (localId <= 0L) return
        prefs.recordLocalUpdate(table, localId, System.currentTimeMillis())
        scheduleDebouncedSync()
    }

    fun recordLocalDelete(table: SyncTable, localId: Long) {
        if (localId <= 0L) return
        prefs.recordLocalDelete(table, localId, System.currentTimeMillis())
        scheduleDebouncedSync()
    }

    fun syncOnAppStartAsync() {
        if (!client.isConfigured || _state.value.session == null) return
        scope.launch {
            syncNow()
        }
    }

    fun scheduleDebouncedSync(delayMillis: Long = 2_000L) {
        if (!client.isConfigured || _state.value.session == null) return
        debouncedSyncJob?.cancel()
        debouncedSyncJob = scope.launch {
            delay(delayMillis)
            syncNow()
        }
    }

    /**
     * Full bidirectional last-write-wins sync across all 15 Room tables in topological order.
     * - If local has rows missing remotely -> uploads them.
     * - If remote has rows missing locally -> downloads them.
     * - If both exist -> latest updated_at wins.
     */
    suspend fun syncNow(): SyncResult {
        if (!client.isConfigured) return SyncResult.Skipped
        var session = _state.value.session ?: return SyncResult.Skipped

        return syncMutex.withLock {
            _state.update { it.copy(status = SyncStatus.Syncing) }

            if (session.isExpiringSoon()) {
                when (val refreshed = client.refreshSession(session.refreshToken)) {
                    is AuthResult.Success -> {
                        session = refreshed.session
                        prefs.saveSession(session)
                        _state.update { it.copy(session = session) }
                    }
                    is AuthResult.Error -> {
                        val isOffline = refreshed.message.contains("internet", ignoreCase = true)
                        _state.update {
                            it.copy(
                                status = if (isOffline) SyncStatus.Offline else SyncStatus.Error(refreshed.message)
                            )
                        }
                        return@withLock if (isOffline) SyncResult.Offline else SyncResult.Error(refreshed.message)
                    }
                    is AuthResult.EmailConfirmationRequired -> {
                        return@withLock SyncResult.Skipped
                    }
                }
            }

            try {
                var uploaded = 0
                var downloaded = 0
                var deleted = 0
                val now = System.currentTimeMillis()
                val userId = session.userId
                val token = session.accessToken

                // Pull + merge + push every table in strict parent -> child order
                SyncTable.entries.forEach { table ->
                    val stats = syncTable(token, userId, table, now)
                    uploaded += stats.uploaded
                    downloaded += stats.downloaded
                    deleted += stats.deleted
                }

                prefs.setLastSyncedAtMillis(now)
                _state.update {
                    it.copy(
                        lastSyncedAtMillis = now,
                        status = SyncStatus.Synced(now)
                    )
                }
                if (downloaded > 0 || deleted > 0) {
                    onRemoteDataApplied()
                }
                SyncResult.Success(uploaded, downloaded, deleted, now)
            } catch (e: SupabaseException) {
                val nextStatus = if (e.isOffline) SyncStatus.Offline else SyncStatus.Error(e.message)
                _state.update { it.copy(status = nextStatus) }
                if (e.isOffline) SyncResult.Offline else SyncResult.Error(e.message)
            } catch (e: Exception) {
                val msg = e.message ?: "Sync failed."
                _state.update { it.copy(status = SyncStatus.Error(msg)) }
                SyncResult.Error(msg)
            }
        }
    }

    private data class TableStats(val uploaded: Int, val downloaded: Int, val deleted: Int)

    private suspend fun syncTable(
        accessToken: String,
        userId: String,
        table: SyncTable,
        nowMillis: Long
    ): TableStats {
        val remoteRows = client.fetchTable(accessToken, table)
        val localTimestamps = prefs.getTimestampsForTable(table)
        val localTombstones = prefs.getTombstonesForTable(table)

        val localJsonById = loadLocalRowsAsJson(table, userId, localTimestamps, nowMillis)
        val plan = LastWriteWinsMerger.planMerge(
            localIds = localJsonById.keys,
            localUpdatedAt = localTimestamps,
            localTombstones = localTombstones,
            remoteRows = remoteRows
        )

        // 1. Apply remote deletions locally
        var deletedCount = 0
        if (plan.toDeleteLocal.isNotEmpty()) {
            deleteLocalRows(table, plan.toDeleteLocal)
            deletedCount = plan.toDeleteLocal.size
        }

        // 2. Apply remote inserts/updates locally
        val downloadedTimestamps = mutableMapOf<Long, Long>()
        if (plan.toDownload.isNotEmpty()) {
            upsertRemoteRowsLocally(table, plan.toDownload)
            plan.toDownload.forEach { row ->
                downloadedTimestamps[row.localId] = row.updatedAtMillis
            }
        }
        prefs.setTimestampsBatch(table, downloadedTimestamps)

        // 3. Push local inserts/updates remotely
        val uploadedTimestamps = mutableMapOf<Long, Long>()
        if (plan.toUploadIds.isNotEmpty()) {
            val payload = JSONArray()
            plan.toUploadIds.forEach { id ->
                val pair = localJsonById[id] ?: return@forEach
                payload.put(pair.first)
                uploadedTimestamps[id] = pair.second
            }
            if (payload.length() > 0) {
                client.upsertRows(accessToken, table, payload)
                prefs.setTimestampsBatch(table, uploadedTimestamps)
            }
        }

        // 4. Push local tombstones remotely and clear flushed tombstones
        if (plan.toPushTombstones.isNotEmpty()) {
            plan.toPushTombstones.forEach { (id, ts) ->
                client.markRowDeleted(accessToken, table, userId, id, ts)
            }
            prefs.clearTombstones(table, plan.toPushTombstones.keys)
        }
        // Any tombstone already marked deleted on remote can also be cleared locally
        val alreadyRemoteDeleted = remoteRows
            .filter { it.isDeleted && it.localId in localTombstones }
            .map { it.localId }
        if (alreadyRemoteDeleted.isNotEmpty()) {
            prefs.clearTombstones(table, alreadyRemoteDeleted)
        }

        return TableStats(
            uploaded = uploadedTimestamps.size,
            downloaded = plan.toDownload.size,
            deleted = deletedCount
        )
    }

    private suspend fun loadLocalRowsAsJson(
        table: SyncTable,
        userId: String,
        localTimestamps: Map<Long, Long>,
        fallbackNow: Long
    ): Map<Long, Pair<JSONObject, Long>> {
        fun ts(id: Long): Long = localTimestamps[id] ?: fallbackNow
        return when (table) {
            SyncTable.SUBJECTS -> db.subjectDao().observeAll().first().associate {
                val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
            }
            SyncTable.TIMETABLE_ENTRIES -> db.timetableDao().observeAll().first().associate {
                val e = it.entry; val t = ts(e.id); e.id to (SyncEntityCodec.toJson(e, userId, t) to t)
            }
            SyncTable.ATTENDANCE_RECORDS -> db.attendanceDao().observeAll().first().associate {
                val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
            }
            SyncTable.EXAMS -> db.examDao().observeAll().first().associate {
                val e = it.exam; val t = ts(e.id); e.id to (SyncEntityCodec.toJson(e, userId, t) to t)
            }
            SyncTable.TASKS -> db.taskDao().observeAll().first().associate {
                val e = it.task; val t = ts(e.id); e.id to (SyncEntityCodec.toJson(e, userId, t) to t)
            }
            SyncTable.GPA_ENTRIES -> db.gpaDao().observeAll().first().associate {
                val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
            }
            SyncTable.STUDY_PLAN_SESSIONS -> db.studyPlanDao().observeAll().first().associate {
                val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
            }
            SyncTable.STUDY_SESSIONS -> db.studySessionDao().observeAll().first().associate {
                val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
            }
            SyncTable.SYLLABUS_CHAPTERS -> db.syllabusDao().observeAll().first().associate {
                val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
            }
            SyncTable.QUIZZES -> db.quizDao().observeAllWithQuestions().first().associate {
                val q = it.quiz; val t = ts(q.id); q.id to (SyncEntityCodec.toJson(q, userId, t) to t)
            }
            SyncTable.QUIZ_QUESTIONS -> db.quizDao().observeAllWithQuestions().first()
                .flatMap { it.questions }.associate {
                    val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
                }
            SyncTable.FLASHCARD_DECKS -> db.flashcardDao().observeAllDecksWithCards().first().associate {
                val d = it.deck; val t = ts(d.id); d.id to (SyncEntityCodec.toJson(d, userId, t) to t)
            }
            SyncTable.FLASHCARDS -> db.flashcardDao().observeAllDecksWithCards().first()
                .flatMap { it.cards }.associate {
                    val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
                }
            SyncTable.REVISION_ITEMS -> db.revisionDao().observeAll().first().associate {
                val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
            }
            SyncTable.CHAT_MESSAGES -> db.chatDao().observeAll().first().associate {
                val t = ts(it.id); it.id to (SyncEntityCodec.toJson(it, userId, t) to t)
            }
        }
    }

    private suspend fun upsertRemoteRowsLocally(table: SyncTable, rows: List<RemoteRow>) {
        when (table) {
            SyncTable.SUBJECTS -> rows.forEach { db.subjectDao().insert(SyncEntityCodec.subjectFromJson(it.json)) }
            SyncTable.TIMETABLE_ENTRIES -> rows.forEach { db.timetableDao().insert(SyncEntityCodec.timetableFromJson(it.json)) }
            SyncTable.ATTENDANCE_RECORDS -> rows.forEach { db.attendanceDao().insert(SyncEntityCodec.attendanceFromJson(it.json)) }
            SyncTable.EXAMS -> rows.forEach { db.examDao().insert(SyncEntityCodec.examFromJson(it.json)) }
            SyncTable.TASKS -> rows.forEach { db.taskDao().insert(SyncEntityCodec.taskFromJson(it.json)) }
            SyncTable.GPA_ENTRIES -> db.gpaDao().insertAll(rows.map { SyncEntityCodec.gpaFromJson(it.json) })
            SyncTable.STUDY_PLAN_SESSIONS -> db.studyPlanDao().insertAll(rows.map { SyncEntityCodec.studyPlanFromJson(it.json) })
            SyncTable.STUDY_SESSIONS -> db.studySessionDao().insertAll(rows.map { SyncEntityCodec.studySessionFromJson(it.json) })
            SyncTable.SYLLABUS_CHAPTERS -> db.syllabusDao().insertAll(rows.map { SyncEntityCodec.syllabusFromJson(it.json) })
            SyncTable.QUIZZES -> rows.forEach { db.quizDao().insertQuiz(SyncEntityCodec.quizFromJson(it.json)) }
            SyncTable.QUIZ_QUESTIONS -> db.quizDao().insertQuestions(rows.map { SyncEntityCodec.quizQuestionFromJson(it.json) })
            SyncTable.FLASHCARD_DECKS -> rows.forEach { db.flashcardDao().insertDeck(SyncEntityCodec.flashcardDeckFromJson(it.json)) }
            SyncTable.FLASHCARDS -> db.flashcardDao().insertCards(rows.map { SyncEntityCodec.flashcardFromJson(it.json) })
            SyncTable.REVISION_ITEMS -> db.revisionDao().insertAll(rows.map { SyncEntityCodec.revisionFromJson(it.json) })
            SyncTable.CHAT_MESSAGES -> rows.forEach { db.chatDao().insert(SyncEntityCodec.chatMessageFromJson(it.json)) }
        }
    }

    private suspend fun deleteLocalRows(table: SyncTable, ids: List<Long>) {
        val idSet = ids.toSet()
        when (table) {
            SyncTable.SUBJECTS -> db.subjectDao().observeAll().first()
                .filter { it.id in idSet }.forEach { db.subjectDao().delete(it) }
            SyncTable.TIMETABLE_ENTRIES -> db.timetableDao().observeAll().first()
                .map { it.entry }.filter { it.id in idSet }.forEach { db.timetableDao().delete(it) }
            SyncTable.ATTENDANCE_RECORDS -> ids.forEach { db.attendanceDao().deleteById(it) }
            SyncTable.EXAMS -> db.examDao().observeAll().first()
                .map { it.exam }.filter { it.id in idSet }.forEach { db.examDao().delete(it) }
            SyncTable.TASKS -> db.taskDao().observeAll().first()
                .map { it.task }.filter { it.id in idSet }.forEach { db.taskDao().delete(it) }
            SyncTable.GPA_ENTRIES -> db.gpaDao().observeAll().first()
                .filter { it.id in idSet }.forEach { db.gpaDao().delete(it) }
            SyncTable.STUDY_PLAN_SESSIONS -> db.studyPlanDao().observeAll().first()
                .filter { it.id in idSet }.forEach { db.studyPlanDao().delete(it) }
            SyncTable.STUDY_SESSIONS -> db.studySessionDao().observeAll().first()
                .filter { it.id in idSet }.forEach { db.studySessionDao().delete(it) }
            SyncTable.SYLLABUS_CHAPTERS -> db.syllabusDao().observeAll().first()
                .filter { it.id in idSet }.forEach { db.syllabusDao().delete(it) }
            SyncTable.QUIZZES -> db.quizDao().observeAllWithQuestions().first()
                .map { it.quiz }.filter { it.id in idSet }.forEach { db.quizDao().deleteQuiz(it) }
            SyncTable.QUIZ_QUESTIONS -> ids.forEach { db.quizDao().deleteQuestionById(it) }
            SyncTable.FLASHCARD_DECKS -> db.flashcardDao().observeAllDecksWithCards().first()
                .map { it.deck }.filter { it.id in idSet }.forEach { db.flashcardDao().deleteDeck(it) }
            SyncTable.FLASHCARDS -> ids.forEach { db.flashcardDao().deleteCardById(it) }
            SyncTable.REVISION_ITEMS -> db.revisionDao().observeAll().first()
                .filter { it.id in idSet }.forEach { db.revisionDao().delete(it) }
            SyncTable.CHAT_MESSAGES -> ids.forEach { db.chatDao().deleteById(it) }
        }
    }
}
