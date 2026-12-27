package com.studysetu.app.sync

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

class SupabasePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSession(): SupabaseSession? {
        val userId = prefs.getString(KEY_USER_ID, null).orEmpty()
        val email = prefs.getString(KEY_EMAIL, null).orEmpty()
        val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null).orEmpty()
        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null).orEmpty()
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (userId.isBlank() || accessToken.isBlank() || refreshToken.isBlank()) return null
        return SupabaseSession(
            userId = userId,
            email = email,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtMillis = expiresAt
        )
    }

    fun saveSession(session: SupabaseSession) {
        prefs.edit()
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_REFRESH_TOKEN, session.refreshToken)
            .putLong(KEY_EXPIRES_AT, session.expiresAtMillis)
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .remove(KEY_LAST_SYNCED_AT)
            .apply()
    }

    fun getLastSyncedAtMillis(): Long = prefs.getLong(KEY_LAST_SYNCED_AT, 0L)

    fun setLastSyncedAtMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_SYNCED_AT, millis).apply()
    }

    fun recordLocalUpdate(table: SyncTable, localId: Long, updatedAtMillis: Long = System.currentTimeMillis()) {
        if (localId <= 0L) return
        val map = loadLongMap(KEY_TIMESTAMPS).toMutableMap()
        map[rowKey(table, localId)] = updatedAtMillis
        saveLongMap(KEY_TIMESTAMPS, map)

        val tombstones = loadLongMap(KEY_TOMBSTONES).toMutableMap()
        if (tombstones.remove(rowKey(table, localId)) != null) {
            saveLongMap(KEY_TOMBSTONES, tombstones)
        }
    }

    fun recordLocalDelete(table: SyncTable, localId: Long, deletedAtMillis: Long = System.currentTimeMillis()) {
        if (localId <= 0L) return
        val tombstones = loadLongMap(KEY_TOMBSTONES).toMutableMap()
        tombstones[rowKey(table, localId)] = deletedAtMillis
        saveLongMap(KEY_TOMBSTONES, tombstones)

        val timestamps = loadLongMap(KEY_TIMESTAMPS).toMutableMap()
        if (timestamps.remove(rowKey(table, localId)) != null) {
            saveLongMap(KEY_TIMESTAMPS, timestamps)
        }
    }

    fun getTimestampsForTable(table: SyncTable): Map<Long, Long> {
        val prefix = "${table.tableName}:"
        val result = mutableMapOf<Long, Long>()
        loadLongMap(KEY_TIMESTAMPS).forEach { (k, v) ->
            if (k.startsWith(prefix)) {
                k.removePrefix(prefix).toLongOrNull()?.let { result[it] = v }
            }
        }
        return result
    }

    fun getTombstonesForTable(table: SyncTable): Map<Long, Long> {
        val prefix = "${table.tableName}:"
        val result = mutableMapOf<Long, Long>()
        loadLongMap(KEY_TOMBSTONES).forEach { (k, v) ->
            if (k.startsWith(prefix)) {
                k.removePrefix(prefix).toLongOrNull()?.let { result[it] = v }
            }
        }
        return result
    }

    fun clearTombstones(table: SyncTable, ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val tombstones = loadLongMap(KEY_TOMBSTONES).toMutableMap()
        var changed = false
        ids.forEach { id ->
            if (tombstones.remove(rowKey(table, id)) != null) changed = true
        }
        if (changed) saveLongMap(KEY_TOMBSTONES, tombstones)
    }

    fun setTimestampsBatch(table: SyncTable, updates: Map<Long, Long>) {
        if (updates.isEmpty()) return
        val map = loadLongMap(KEY_TIMESTAMPS).toMutableMap()
        updates.forEach { (id, ts) ->
            map[rowKey(table, id)] = ts
        }
        saveLongMap(KEY_TIMESTAMPS, map)
    }

    private fun rowKey(table: SyncTable, localId: Long): String = "${table.tableName}:$localId"

    private fun loadLongMap(prefKey: String): Map<String, Long> {
        val raw = prefs.getString(prefKey, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = obj.optLong(key, 0L)
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun saveLongMap(prefKey: String, map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(prefKey, obj.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "studysetu_sync_prefs"
        private const val KEY_USER_ID = "sync_user_id"
        private const val KEY_EMAIL = "sync_email"
        private const val KEY_ACCESS_TOKEN = "sync_access_token"
        private const val KEY_REFRESH_TOKEN = "sync_refresh_token"
        private const val KEY_EXPIRES_AT = "sync_expires_at"
        private const val KEY_LAST_SYNCED_AT = "sync_last_synced_at"
        private const val KEY_TIMESTAMPS = "sync_row_timestamps"
        private const val KEY_TOMBSTONES = "sync_row_tombstones"
    }
}
