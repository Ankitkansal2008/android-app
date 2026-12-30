package com.studysetu.app.updates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val latestTag: String,
    val downloadUrl: String,
    val releaseNotes: String
)

object AppUpdateChecker {
    const val GITHUB_RELEASES_LATEST_API =
        "https://api.github.com/repos/Ankitkansal2008/android-app/releases/latest"
    const val GITHUB_RELEASES_URL =
        "https://github.com/Ankitkansal2008/android-app/releases/latest"
    const val GITHUB_REPO_URL =
        "https://github.com/Ankitkansal2008/android-app"
    const val GITHUB_ISSUES_NEW_URL =
        "https://github.com/Ankitkansal2008/android-app/issues/new"

    const val UPDATE_CHECK_INTERVAL_MILLIS = 24L * 60L * 60L * 1000L
    const val BACKUP_REMINDER_INTERVAL_MILLIS = 14L * 24L * 60L * 60L * 1000L
    const val BACKUP_SNOOZE_INTERVAL_MILLIS = 7L * 24L * 60L * 60L * 1000L

    fun shouldCheckForUpdates(lastCheckMillis: Long, nowMillis: Long): Boolean {
        if (lastCheckMillis <= 0L) return true
        return (nowMillis - lastCheckMillis) >= UPDATE_CHECK_INTERVAL_MILLIS
    }

    fun isBackupReminderDue(
        lastBackupMillis: Long,
        hasData: Boolean,
        snoozedUntilMillis: Long,
        nowMillis: Long
    ): Boolean {
        if (!hasData) return false
        if (snoozedUntilMillis > nowMillis) return false
        if (lastBackupMillis <= 0L) return false
        return (nowMillis - lastBackupMillis) >= BACKUP_REMINDER_INTERVAL_MILLIS
    }

    fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        val latest = parseVersionParts(latestTag)
        val current = parseVersionParts(currentVersion)
        if (latest.isEmpty()) return false
        val maxLen = maxOf(latest.size, current.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split(".")
            .map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }
    }

    fun parseLatestReleaseJson(rawJson: String, currentVersion: String): UpdateInfo? {
        return runCatching {
            val root = JSONObject(rawJson)
            val tag = root.optString("tag_name").trim()
            if (tag.isEmpty() || !isNewerVersion(tag, currentVersion)) {
                return@runCatching null
            }
            val htmlUrl = root.optString("html_url").trim()
                .ifEmpty { GITHUB_RELEASES_URL }
            var apkUrl = ""
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").lowercase()
                    if (name.endsWith(".apk")) {
                        apkUrl = asset.optString("browser_download_url").trim()
                        break
                    }
                }
            }
            UpdateInfo(
                latestTag = tag,
                downloadUrl = apkUrl.ifEmpty { htmlUrl },
                releaseNotes = root.optString("body").trim()
            )
        }.getOrNull()
    }

    suspend fun fetchLatestUpdate(currentVersion: String): UpdateInfo? =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(GITHUB_RELEASES_LATEST_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "StudySetu/$currentVersion")
                }
                if (connection.responseCode !in 200..299) {
                    return@withContext null
                }
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseLatestReleaseJson(body, currentVersion)
            } catch (_: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }
}
