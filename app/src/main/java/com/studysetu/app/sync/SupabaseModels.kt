package com.studysetu.app.sync

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SupabaseSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long
) {
    fun isExpiringSoon(nowMillis: Long = System.currentTimeMillis(), bufferMillis: Long = 60_000L): Boolean =
        nowMillis + bufferMillis >= expiresAtMillis
}

sealed interface AuthResult {
    data class Success(val session: SupabaseSession) : AuthResult
    data class EmailConfirmationRequired(val email: String) : AuthResult
    data class Error(val message: String) : AuthResult
}

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Syncing : SyncStatus
    data class Synced(val atMillis: Long) : SyncStatus
    data object Offline : SyncStatus
    data class Error(val message: String) : SyncStatus
}

sealed interface SyncResult {
    data class Success(
        val uploadedCount: Int,
        val downloadedCount: Int,
        val deletedCount: Int,
        val syncedAtMillis: Long
    ) : SyncResult
    data object Skipped : SyncResult
    data object Offline : SyncResult
    data class Error(val message: String) : SyncResult
}

data class SyncState(
    val isConfigured: Boolean = false,
    val session: SupabaseSession? = null,
    val status: SyncStatus = SyncStatus.Idle,
    val lastSyncedAtMillis: Long = 0L,
    val isAuthBusy: Boolean = false,
    val authError: String? = null,
    val authMessage: String? = null
) {
    val isSignedIn: Boolean get() = session != null
}

/**
 * All 15 Room tables synced with Supabase in strict parent -> child topological order
 * so foreign key relationships exist before dependent rows are inserted locally.
 */
enum class SyncTable(val tableName: String) {
    SUBJECTS("subjects"),
    TIMETABLE_ENTRIES("timetable_entries"),
    ATTENDANCE_RECORDS("attendance_records"),
    EXAMS("exams"),
    TASKS("tasks"),
    GPA_ENTRIES("gpa_entries"),
    STUDY_PLAN_SESSIONS("study_plan_sessions"),
    STUDY_SESSIONS("study_sessions"),
    SYLLABUS_CHAPTERS("syllabus_chapters"),
    QUIZZES("quizzes"),
    QUIZ_QUESTIONS("quiz_questions"),
    FLASHCARD_DECKS("flashcard_decks"),
    FLASHCARDS("flashcards"),
    REVISION_ITEMS("revision_items"),
    CHAT_MESSAGES("chat_messages")
}

data class RemoteRow(
    val localId: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean,
    val json: JSONObject
)

data class MergePlan(
    val toDownload: List<RemoteRow>,
    val toDeleteLocal: List<Long>,
    val toUploadIds: List<Long>,
    val toPushTombstones: Map<Long, Long>
)

/**
 * Pure last-write-wins merge planner comparing local row IDs + timestamps against
 * remote Supabase rows + local tombstones.
 */
object LastWriteWinsMerger {
    fun planMerge(
        localIds: Set<Long>,
        localUpdatedAt: Map<Long, Long>,
        localTombstones: Map<Long, Long>,
        remoteRows: List<RemoteRow>
    ): MergePlan {
        val remoteById = remoteRows.associateBy { it.localId }
        val toDownload = mutableListOf<RemoteRow>()
        val toDeleteLocal = mutableListOf<Long>()
        val toUploadIds = mutableListOf<Long>()
        val toPushTombstones = mutableMapOf<Long, Long>()

        // 1. Inspect every remote row against local state / tombstones
        remoteRows.forEach { remote ->
            val id = remote.localId
            val tombstoneTs = localTombstones[id]
            val hasLocal = id in localIds
            val localTs = localUpdatedAt[id] ?: 0L

            when {
                // Local tombstone wins if newer or equal to remote row
                tombstoneTs != null && tombstoneTs >= remote.updatedAtMillis -> {
                    if (!remote.isDeleted) {
                        toPushTombstones[id] = tombstoneTs
                    }
                    if (hasLocal) {
                        toDeleteLocal.add(id)
                    }
                }
                // Remote tombstone wins if newer than local row
                remote.isDeleted -> {
                    if (hasLocal && remote.updatedAtMillis >= localTs) {
                        toDeleteLocal.add(id)
                    } else if (hasLocal && localTs > remote.updatedAtMillis) {
                        toUploadIds.add(id)
                    }
                }
                // Both exist locally and remotely -> latest updated_at wins
                hasLocal -> {
                    if (remote.updatedAtMillis > localTs) {
                        toDownload.add(remote)
                    } else if (localTs > remote.updatedAtMillis) {
                        toUploadIds.add(id)
                    }
                }
                // Exists only remotely -> download into Room
                else -> {
                    toDownload.add(remote)
                }
            }
        }

        // 2. Inspect local-only rows (never pushed before or created while offline)
        localIds.forEach { id ->
            if (id !in remoteById && id !in localTombstones) {
                toUploadIds.add(id)
            }
        }

        return MergePlan(
            toDownload = toDownload,
            toDeleteLocal = toDeleteLocal,
            toUploadIds = toUploadIds,
            toPushTombstones = toPushTombstones
        )
    }

    fun formatLastSynced(
        lastSyncedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (lastSyncedAtMillis <= 0L) return "Not synced yet"
        val diffMs = (nowMillis - lastSyncedAtMillis).coerceAtLeast(0L)
        return when {
            diffMs < 60_000L -> "Just now"
            diffMs < 3_600_000L -> "${diffMs / 60_000L} min ago"
            else -> {
                val syncedDateTime = Instant.ofEpochMilli(lastSyncedAtMillis).atZone(zoneId)
                val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
                val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
                if (syncedDateTime.toLocalDate() == today) {
                    "Today, ${syncedDateTime.format(timeFmt)}"
                } else {
                    val dateFmt = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)
                    syncedDateTime.format(dateFmt)
                }
            }
        }
    }

    fun formatSyncDateForTest(epochMillis: Long, zoneId: ZoneId): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
}
