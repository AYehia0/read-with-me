package com.example.musamer.domain.repository

import com.example.musamer.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val profile: UserProfile) : AuthState
    data class Unavailable(val message: String) : AuthState
}

enum class SignUpResult {
    SIGNED_IN,
    EMAIL_CONFIRMATION_REQUIRED,

    /** The email already belongs to an account, so no account was made. */
    EMAIL_ALREADY_USED
}

/** The result of a link that the user opened from an email. */
enum class AuthLinkResult {
    /** The link was not for this app, or it was used up or broken. */
    IGNORED,

    /** The user is signed in and must set a new password. */
    PASSWORD_RESET,

    /** The user is signed in, for example after a sign-up confirmation. */
    SIGNED_IN
}

/** App-facing authentication contract; the UI does not depend on the Supabase SDK. */
interface AuthRepository {
    val state: Flow<AuthState>

    suspend fun signIn(email: String, password: String)

    suspend fun signUp(displayName: String, email: String, password: String): SignUpResult

    suspend fun updateDisplayName(displayName: String)

    suspend fun updateUsername(username: String)

    /** Sends a password-reset email to [email]. */
    suspend fun requestPasswordReset(email: String)

    /** Sets a new password for the signed-in user. */
    suspend fun updatePassword(newPassword: String)

    /**
     * Opens a link that the user received by email. The same path serves every
     * email link: password reset, sign-up confirmation and email change.
     */
    suspend fun acceptAuthLink(url: String): AuthLinkResult

    suspend fun currentAccessToken(): String? = null

    /** Forces a refresh of the stored session, if one exists. */
    suspend fun refreshSession() {}

    suspend fun signOut()
}
