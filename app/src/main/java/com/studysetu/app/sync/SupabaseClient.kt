package com.studysetu.app.sync

import com.studysetu.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class SupabaseException(
    val code: Int,
    override val message: String,
    val isOffline: Boolean = false
) : Exception(message)

class SupabaseClient(
    private val baseUrlProvider: () -> String = { BuildConfig.SUPABASE_URL },
    private val anonKeyProvider: () -> String = { BuildConfig.SUPABASE_ANON_KEY }
) {
    val isConfigured: Boolean
        get() = baseUrl().isNotEmpty() && anonKey().isNotEmpty()

    private fun baseUrl(): String = baseUrlProvider().trim().trimEnd('/')
    private fun anonKey(): String = anonKeyProvider().trim()

    suspend fun signUp(email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext AuthResult.Error("Cloud sync is not configured in this build.")
        }
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
        try {
            val response = request(
                method = "POST",
                path = "/auth/v1/signup",
                body = body.toString(),
                bearerToken = null
            )
            val json = runCatching { JSONObject(response.body) }.getOrNull()
                ?: return@withContext AuthResult.Error("Unexpected response from server.")
            if (response.code !in 200..299) {
                return@withContext AuthResult.Error(parseErrorMessage(json, response.code))
            }
            val session = parseSession(json, fallbackEmail = email.trim())
            if (session != null) {
                AuthResult.Success(session)
            } else {
                // Email confirmation is enabled on the Supabase project
                AuthResult.EmailConfirmationRequired(email.trim())
            }
        } catch (_: IOException) {
            AuthResult.Error("No internet connection. You can keep using StudySetu offline.")
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Sign up failed.")
        }
    }

    suspend fun signIn(email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext AuthResult.Error("Cloud sync is not configured in this build.")
        }
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
        try {
            val response = request(
                method = "POST",
                path = "/auth/v1/token?grant_type=password",
                body = body.toString(),
                bearerToken = null
            )
            val json = runCatching { JSONObject(response.body) }.getOrNull()
                ?: return@withContext AuthResult.Error("Unexpected response from server.")
            if (response.code !in 200..299) {
                return@withContext AuthResult.Error(parseErrorMessage(json, response.code))
            }
            val session = parseSession(json, fallbackEmail = email.trim())
                ?: return@withContext AuthResult.Error("Invalid sign-in response from server.")
            AuthResult.Success(session)
        } catch (_: IOException) {
            AuthResult.Error("No internet connection. You can keep using StudySetu offline.")
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Sign in failed.")
        }
    }

    suspend fun refreshSession(refreshToken: String): AuthResult = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext AuthResult.Error("Cloud sync is not configured in this build.")
        }
        val body = JSONObject().put("refresh_token", refreshToken)
        try {
            val response = request(
                method = "POST",
                path = "/auth/v1/token?grant_type=refresh_token",
                body = body.toString(),
                bearerToken = null
            )
            val json = runCatching { JSONObject(response.body) }.getOrNull()
                ?: return@withContext AuthResult.Error("Unexpected response from server.")
            if (response.code !in 200..299) {
                return@withContext AuthResult.Error(parseErrorMessage(json, response.code))
            }
            val session = parseSession(json, fallbackEmail = "")
                ?: return@withContext AuthResult.Error("Session expired. Please sign in again.")
            AuthResult.Success(session)
        } catch (_: IOException) {
            AuthResult.Error("No internet connection.")
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Could not refresh session.")
        }
    }

    suspend fun signOut(accessToken: String) = withContext(Dispatchers.IO) {
        if (!isConfigured || accessToken.isBlank()) return@withContext
        runCatching {
            request(
                method = "POST",
                path = "/auth/v1/logout",
                body = null,
                bearerToken = accessToken
            )
        }
    }

    /**
     * Permanently deletes the signed-in user's synced rows across all Supabase tables
     * (child-to-parent order via RLS) and invokes an optional `delete_my_account` RPC if deployed,
     * then signs out. Local Room data is never touched.
     */
    suspend fun deleteAccountData(accessToken: String, userId: String) = withContext(Dispatchers.IO) {
        if (!isConfigured || accessToken.isBlank() || userId.isBlank()) {
            throw SupabaseException(-1, "Not signed in to cloud sync")
        }
        try {
            // Delete child tables before parent tables to satisfy any foreign keys.
            val deleteOrder = SyncTable.entries.reversed()
            for (table in deleteOrder) {
                val response = request(
                    method = "DELETE",
                    path = "/rest/v1/${table.tableName}?user_id=eq.$userId",
                    body = null,
                    bearerToken = accessToken,
                    extraHeaders = mapOf("Prefer" to "return=minimal")
                )
                if (response.code !in 200..299 && response.code != 404) {
                    val msg = runCatching {
                        parseErrorMessage(JSONObject(response.body), response.code)
                    }.getOrDefault("Failed to delete ${table.tableName} (HTTP ${response.code})")
                    throw SupabaseException(response.code, msg)
                }
            }
            // Optional server-side RPC to remove the auth.users row when configured.
            runCatching {
                request(
                    method = "POST",
                    path = "/rest/v1/rpc/delete_my_account",
                    body = "{}",
                    bearerToken = accessToken
                )
            }
            signOut(accessToken)
        } catch (e: SupabaseException) {
            throw e
        } catch (_: IOException) {
            throw SupabaseException(-1, "No internet connection", isOffline = true)
        }
    }

    suspend fun fetchTable(accessToken: String, table: SyncTable): List<RemoteRow> =
        withContext(Dispatchers.IO) {
            try {
                val response = request(
                    method = "GET",
                    path = "/rest/v1/${table.tableName}?select=*&order=local_id.asc",
                    body = null,
                    bearerToken = accessToken
                )
                if (response.code !in 200..299) {
                    val msg = runCatching {
                        parseErrorMessage(JSONObject(response.body), response.code)
                    }.getOrDefault("Failed to fetch ${table.tableName} (HTTP ${response.code})")
                    throw SupabaseException(response.code, msg)
                }
                val arr = JSONArray(response.body)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            RemoteRow(
                                localId = obj.getLong("local_id"),
                                updatedAtMillis = obj.optLong("updated_at", 0L),
                                isDeleted = obj.optBoolean("is_deleted", false),
                                json = obj
                            )
                        )
                    }
                }
            } catch (e: SupabaseException) {
                throw e
            } catch (e: IOException) {
                throw SupabaseException(-1, "No internet connection", isOffline = true)
            }
        }

    suspend fun upsertRows(accessToken: String, table: SyncTable, rows: JSONArray) =
        withContext(Dispatchers.IO) {
            if (rows.length() == 0) return@withContext
            try {
                val response = request(
                    method = "POST",
                    path = "/rest/v1/${table.tableName}?on_conflict=user_id,local_id",
                    body = rows.toString(),
                    bearerToken = accessToken,
                    extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
                )
                if (response.code !in 200..299) {
                    val msg = runCatching {
                        parseErrorMessage(JSONObject(response.body), response.code)
                    }.getOrDefault("Failed to upload ${table.tableName} (HTTP ${response.code})")
                    throw SupabaseException(response.code, msg)
                }
            } catch (e: SupabaseException) {
                throw e
            } catch (_: IOException) {
                throw SupabaseException(-1, "No internet connection", isOffline = true)
            }
        }

    suspend fun markRowDeleted(
        accessToken: String,
        table: SyncTable,
        userId: String,
        localId: Long,
        updatedAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject()
                .put("is_deleted", true)
                .put("updated_at", updatedAtMillis)
            val response = request(
                method = "PATCH",
                path = "/rest/v1/${table.tableName}?user_id=eq.$userId&local_id=eq.$localId",
                body = body.toString(),
                bearerToken = accessToken,
                extraHeaders = mapOf("Prefer" to "return=minimal")
            )
            if (response.code !in 200..299) {
                val msg = runCatching {
                    parseErrorMessage(JSONObject(response.body), response.code)
                }.getOrDefault("Failed to delete ${table.tableName}/$localId (HTTP ${response.code})")
                throw SupabaseException(response.code, msg)
            }
        } catch (e: SupabaseException) {
            throw e
        } catch (_: IOException) {
            throw SupabaseException(-1, "No internet connection", isOffline = true)
        }
    }

    private fun parseSession(json: JSONObject, fallbackEmail: String): SupabaseSession? {
        val accessToken = json.optString("access_token", "")
        val refreshToken = json.optString("refresh_token", "")
        val userObj = json.optJSONObject("user")
        val userId = userObj?.optString("id", "").orEmpty()
        if (accessToken.isBlank() || refreshToken.isBlank() || userId.isBlank()) return null
        val email = userObj?.optString("email", "").orEmpty().ifBlank { fallbackEmail }
        val expiresInSec = json.optLong("expires_in", 3600L)
        val expiresAtMillis = System.currentTimeMillis() + expiresInSec * 1000L
        return SupabaseSession(
            userId = userId,
            email = email,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtMillis = expiresAtMillis
        )
    }

    private fun parseErrorMessage(json: JSONObject, code: Int): String {
        val candidates = listOf(
            json.optString("msg", ""),
            json.optString("error_description", ""),
            json.optString("message", ""),
            json.optString("error", "")
        )
        val msg = candidates.firstOrNull { it.isNotBlank() }
        return msg ?: when (code) {
            401 -> "Session expired or invalid credentials."
            403 -> "Access denied by server policy."
            else -> "Server returned HTTP $code."
        }
    }

    private data class HttpResponse(val code: Int, val body: String)

    private fun request(
        method: String,
        path: String,
        body: String?,
        bearerToken: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpResponse {
        val conn = (URL("${baseUrl()}$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("apikey", anonKey())
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) {
                doOutput = true
            }
        }
        return try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpResponse(code = code, body = text)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 20_000
    }
}
