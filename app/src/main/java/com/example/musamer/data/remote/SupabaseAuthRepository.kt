package com.example.musamer.data.remote

import com.example.musamer.domain.model.UserProfile
import com.example.musamer.domain.repository.AuthRepository
import com.example.musamer.domain.repository.AuthLinkResult
import com.example.musamer.domain.repository.AuthState
import com.example.musamer.domain.repository.SignUpResult
import android.util.Log
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLDecoder

/** Supabase-backed implementation of the app's auth/profile contract. */
class SupabaseAuthRepository private constructor(
    private val client: io.github.jan.supabase.SupabaseClient,
    private val workerUrl: String = ""
) : AuthRepository {
    private val refreshMutex = Mutex()

    override val state: Flow<AuthState> = client.auth.sessionStatus
        .mapLatest { status ->
            when (status) {
                SessionStatus.Initializing -> AuthState.Loading
                is SessionStatus.NotAuthenticated -> AuthState.SignedOut
                is SessionStatus.Authenticated,
                is SessionStatus.RefreshFailure -> {
                    val user = client.auth.currentUserOrNull()
                    if (user == null) {
                        AuthState.SignedOut
                    } else {
                        AuthState.SignedIn(user.toProfile())
                    }
                }
            }
        }
        .catch { exception ->
            emit(AuthState.Unavailable(exception.message ?: "Could not read the login session"))
        }

    override suspend fun signIn(email: String, password: String) {
        // Clear any stale session left in storage from a previous account so the
        // new sign-in cannot reuse another user's refresh token.
        runCatching { client.auth.signOut() }
        client.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        client.auth.currentUserOrNull()?.let { user -> runCatching { user.ensureProfile() } }
    }

    override suspend fun signUp(
        displayName: String,
        email: String,
        password: String
    ): SignUpResult {
        val normalizedName = displayName.trim()
        require(normalizedName.isNotEmpty()) { "Display name cannot be empty" }
        require(normalizedName.length <= 80) { "Display name must be 80 characters or fewer" }
        val signedUpUser = client.auth.signUpWith(Email, redirectUrl = AUTH_LINK_URL) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject { put("display_name", normalizedName) }
        }
        val user = client.auth.currentUserOrNull()
        if (user != null) {
            runCatching { user.ensureProfile(normalizedName) }
            return SignUpResult.SIGNED_IN
        }
        // With "Confirm email" on, an email that already has an account comes back as a
        // fake user with an empty identity list, and no email is sent. A real new
        // sign-up carries one email identity. The fake id lacks a profile, so skip it.
        if (signedUpUser?.identities?.isEmpty() == true) {
            return SignUpResult.EMAIL_ALREADY_USED
        }
        return SignUpResult.EMAIL_CONFIRMATION_REQUIRED
    }

    override suspend fun updateDisplayName(displayName: String) {
        val normalizedName = displayName.trim()
        require(normalizedName.isNotEmpty()) { "Display name cannot be empty" }
        require(normalizedName.length <= 80) { "Display name must be 80 characters or fewer" }
        updateProfileField(
            field = "display_name",
            value = normalizedName,
            fallbackError = "The display name could not be saved. Try again."
        )
    }

    override suspend fun updateUsername(username: String) {
        val normalizedUsername = username.trim().lowercase()
        require(USERNAME_PATTERN.matches(normalizedUsername)) {
            "Username must be 3–24 characters using letters, numbers, or underscores."
        }
        updateProfileField(
            field = "username",
            value = normalizedUsername,
            fallbackError = "The username could not be saved. Try again."
        )
    }

    private suspend fun updateProfileField(
        field: String,
        value: String,
        fallbackError: String
    ) {
        val user = client.auth.currentUserOrNull()
            ?: error("Sign in before editing your profile")
        if (isWorkerConfigured()) {
            val token = currentAccessToken()
                ?: throw IllegalStateException("Sign in before editing your profile")
            withContext(Dispatchers.IO) {
                val connection = java.net.URL("$workerUrl/v1/profile")
                    .openConnection() as java.net.HttpURLConnection
                try {
                    connection.requestMethod = "PATCH"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    val body = org.json.JSONObject().put(field, value).toString()
                    connection.outputStream.use { it.write(body.toByteArray()) }
                    if (connection.responseCode !in 200..299) {
                        val error = connection.errorStream?.bufferedReader()?.use { it.readText() }
                        val message = runCatching {
                            org.json.JSONObject(error.orEmpty()).optString("error", "")
                        }.getOrNull()
                        throw IllegalStateException(
                            if (message.isNullOrBlank()) fallbackError else message
                        )
                    }
                } finally {
                    connection.disconnect()
                }
            }
            return
        }
        client.from("profiles").update(
            { set(field, value) }
        ) {
            filter { eq("id", user.id) }
        }
    }

    override suspend fun requestPasswordReset(email: String) {
        val normalizedEmail = email.trim()
        require(normalizedEmail.isNotEmpty()) { "Enter your email first." }
        client.auth.resetPasswordForEmail(
            email = normalizedEmail,
            redirectUrl = AUTH_LINK_URL
        )
    }

    override suspend fun updatePassword(newPassword: String) {
        require(newPassword.length >= 6) { "Password must have at least 6 characters." }
        client.auth.updateUser {
            password = newPassword
        }
    }

    override suspend fun acceptAuthLink(url: String): AuthLinkResult {
        if (!isAuthLink(url)) {
            Log.e(AUTH_LOG_TAG, "Link was not for this app")
            return AuthLinkResult.IGNORED
        }
        // Tokens arrive after '#'. Some servers send them after '?', so read both.
        val params = parseLinkParams(url)
        if (params.isEmpty()) {
            Log.e(AUTH_LOG_TAG, "Link has no parameters")
            return AuthLinkResult.IGNORED
        }
        // A link that was used before, or that is too old, carries an error instead of tokens.
        val linkError = params["error_code"] ?: params["error"]
        if (linkError != null) {
            Log.e(AUTH_LOG_TAG, "Link failed: $linkError ${params["error_description"].orEmpty()}")
            return AuthLinkResult.IGNORED
        }
        val accessToken = params["access_token"]
        val refreshToken = params["refresh_token"]
        if (accessToken == null || refreshToken == null) {
            Log.e(AUTH_LOG_TAG, "Link keys=${params.keys}")
            return AuthLinkResult.IGNORED
        }
        val type = params["type"]
        val imported = runCatching {
            client.auth.importAuthToken(
                accessToken = accessToken,
                refreshToken = refreshToken,
                retrieveUser = true
            )
        }.onFailure { error -> Log.e(AUTH_LOG_TAG, "Link import failed for type=$type", error) }
            .isSuccess
        if (!imported) return AuthLinkResult.IGNORED
        client.auth.currentUserOrNull()?.let { user -> runCatching { user.ensureProfile() } }
        return if (type == RECOVERY_LINK_TYPE) AuthLinkResult.PASSWORD_RESET else AuthLinkResult.SIGNED_IN
    }

    /** True when the link uses this app's scheme and a host we listen for. */
    private fun isAuthLink(url: String): Boolean =
        AUTH_LINK_HOSTS.any { host -> url.startsWith("$AUTH_LINK_SCHEME://$host") }

    /** Reads `key=value` pairs from the fragment and the query of a link. */
    private fun parseLinkParams(url: String): Map<String, String> {
        val sources = listOf(url.substringAfter('#', ""), url.substringAfter('?', "").substringBefore('#'))
        return sources
            .flatMap { source -> source.split('&') }
            .mapNotNull { part ->
                val separator = part.indexOf('=')
                if (separator <= 0) null else {
                    val key = part.substring(0, separator)
                    val value = URLDecoder.decode(part.substring(separator + 1), "UTF-8")
                    key to value
                }
            }
            .toMap()
    }

    override suspend fun currentAccessToken(): String? {
        // Make sure the session is loaded from storage before reading the token.
        // After process death (Honor kill) the in-memory session is empty until
        // awaitInitialization() completes.
        client.auth.awaitInitialization()
        var token = client.auth.currentAccessTokenOrNull()
        if (token == null) {
            // Session not found in memory; try reloading explicitly from storage.
            runCatching { client.auth.loadFromStorage() }
            token = client.auth.currentAccessTokenOrNull()
        }
        // Refresh when the token is missing or expired (or about to expire).
        // currentAccessTokenOrNull() can return an expired token after a failed
        // auto-refresh, which the Worker rejects with "Sign in is required."
        if (token == null || isTokenExpiredOrExpiring(token)) {
            refreshMutex.withLock {
                val current = client.auth.currentAccessTokenOrNull()
                if (current == null || isTokenExpiredOrExpiring(current)) {
                    runCatching { client.auth.refreshCurrentSession() }
                }
            }
            token = client.auth.currentAccessTokenOrNull()
        }
        return token
    }

    /** True when the JWT access token is expired or expires within 60 seconds. */
    private fun isTokenExpiredOrExpiring(token: String): Boolean =
        try {
            val parts = token.split(".")
            if (parts.size < 2) return true
            val payloadBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
            )
            val payload = org.json.JSONObject(String(payloadBytes, Charsets.UTF_8))
            val exp = payload.optLong("exp", 0L)
            if (exp <= 0L) return false
            (System.currentTimeMillis() / 1000L) >= (exp - 60L)
        } catch (error: Exception) {
            false
        }

    override suspend fun refreshSession() {
        runCatching { client.auth.refreshCurrentSession() }
    }

    override suspend fun signOut() {
        client.auth.signOut()
    }

    private fun isWorkerConfigured(): Boolean =
        workerUrl.isNotBlank() && workerUrl.startsWith("https://")

    /** Reads the saved profile from the Worker, which has service access to profiles. */
    private suspend fun fetchWorkerProfile(): ProfileRecord? {
        if (!isWorkerConfigured()) return null
        val token = currentAccessToken() ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val connection = java.net.URL("$workerUrl/v1/profile")
                    .openConnection() as java.net.HttpURLConnection
                try {
                    connection.requestMethod = "GET"
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    if (connection.responseCode !in 200..299) return@runCatching null
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = org.json.JSONObject(body)
                    Log.d(AUTH_LOG_TAG, "Worker profile: $body")
                    ProfileRecord(
                        id = json.optString("id"),
                        displayName = json.optString("display_name"),
                        username = json.optString("username").takeIf { it.isNotBlank() }
                    )
                } finally {
                    connection.disconnect()
                }
            }.onFailure { Log.e(AUTH_LOG_TAG, "Worker profile read failed", it) }.getOrNull()
        }
    }

    private suspend fun io.github.jan.supabase.auth.user.UserInfo.toProfile(): UserProfile {
        val savedProfile = fetchWorkerProfile() ?: runCatching {
            client.from("profiles").select {
                filter { eq("id", id) }
            }.decodeList<ProfileRecord>().firstOrNull()
        }.onFailure { Log.e(AUTH_LOG_TAG, "Profile read failed for $id", it) }.getOrNull()
        return UserProfile(
            id = id,
            email = email.orEmpty(),
            displayName = savedProfile?.displayName
                ?: metadataDisplayName()
                ?: fallbackDisplayName(),
            avatarPath = savedProfile?.avatarPath,
            username = savedProfile?.username.orEmpty()
        )
    }

    private suspend fun io.github.jan.supabase.auth.user.UserInfo.ensureProfile(
        requestedName: String? = null
    ) {
        val existing = client.from("profiles").select {
            filter { eq("id", id) }
        }.decodeList<ProfileRecord>().firstOrNull()
        if (existing == null) {
            client.from("profiles").insert(
                ProfileRecord(
                    id = id,
                    displayName = (requestedName ?: metadataDisplayName() ?: fallbackDisplayName())
                        .take(80),
                    username = defaultUsername(id)
                )
            )
        }
    }

    private fun io.github.jan.supabase.auth.user.UserInfo.metadataDisplayName(): String? =
        userMetadata
            ?.get("display_name")
            ?.jsonPrimitive
            ?.contentOrNull
            ?.takeIf(String::isNotBlank)

    private fun io.github.jan.supabase.auth.user.UserInfo.fallbackDisplayName(): String =
        email?.substringBefore('@').orEmpty().ifBlank { "Reader" }

    companion object {
        /** The deep link that every email link opens. It serves reset and sign-up. */
        const val AUTH_LINK_URL = "musamer://auth"

        private const val AUTH_LOG_TAG = "MusamerAuth"
        private const val AUTH_LINK_SCHEME = "musamer"

        /** `auth` is the current host; `reset-password` stays for older mails. */
        private val AUTH_LINK_HOSTS = listOf("auth", "reset-password")
        private const val RECOVERY_LINK_TYPE = "recovery"
        private val USERNAME_PATTERN = Regex("^[a-z0-9_]{3,24}$")

        private fun defaultUsername(userId: String): String =
            "reader_" + userId.replace("-", "").take(12).lowercase()

        fun createIfConfigured(
            projectUrl: String,
            publishableKey: String,
            workerUrl: String = ""
        ): AuthRepository? {
            val normalizedUrl = projectUrl.trim().trimEnd('/')
            val normalizedKey = publishableKey.trim()
            if (!normalizedUrl.startsWith("https://") || normalizedKey.isBlank()) return null

            val client = createSupabaseClient(
                supabaseUrl = normalizedUrl,
                supabaseKey = normalizedKey
            ) {
                install(Auth) {
                    scheme = AUTH_LINK_SCHEME
                    host = AUTH_LINK_HOSTS.first()
                }
                install(Postgrest)
            }
            return SupabaseAuthRepository(client, workerUrl)
        }
    }
}

@Serializable
private data class ProfileRecord(
    val id: String,
    @SerialName("display_name") val displayName: String = "",
    val username: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null
)
