package com.example.musamer.ui.auth

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.musamer.BuildConfig
import com.example.musamer.R
import com.example.musamer.ui.components.AppCard
import com.example.musamer.ui.components.AppLogo
import com.example.musamer.data.remote.SupabaseAuthRepository
import com.example.musamer.domain.model.UserProfile
import com.example.musamer.domain.repository.AuthLinkResult
import com.example.musamer.domain.repository.AuthRepository
import com.example.musamer.domain.repository.AuthState
import com.example.musamer.domain.repository.SignUpResult
import com.example.musamer.ui.components.AppBrandNameText
import com.example.musamer.ui.components.PasswordField
import com.example.musamer.ui.reader.PdfReaderScreen
import com.example.musamer.ui.components.LaunchSplashScreen
import com.example.musamer.ui.theme.ThemeToggleButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val AUTH_LOG_TAG = "MusamerAuth"
private const val PREFERENCES_NAME = "app_preferences"
private const val KEY_LAST_EMAIL = "last_email"

/**
 * Turns a reset-email error into a message the user can act on. The server's own
 * text goes to the log only, so the form never shows a code the user cannot read.
 */
private fun resetEmailErrorMessage(error: Exception): String {
    val text = error.message.orEmpty().lowercase()
    return when {
        "rate limit" in text || "rate_limit" in text || "too many" in text ->
            "Too many reset emails. Wait an hour, then try again, or sign in and open Profile > Change password."
        else ->
            "Unable to send the reset email. Check your internet connection and try again."
    }
}

/**
 * Turns a sign-in error into a message the user can act on. Supabase sends the
 * same error for a wrong password, an unknown email, and an account without a
 * password, so the message covers both fields.
 */
private fun signInErrorMessage(error: Exception): String {
    val text = error.message.orEmpty().lowercase()
    return when {
        "invalid_credentials" in text || "invalid login credentials" in text ||
            "invalid grant" in text ->
            "Wrong email or password."
        "email_not_confirmed" in text || "email not confirmed" in text ->
            "Confirm your email first. Open the link in the email we sent, then sign in."
        "rate limit" in text || "rate_limit" in text || "too many" in text ->
            "Too many tries. Wait a minute, then try again."
        else ->
            "Unable to sign in. Check your internet connection and try again."
    }
}

/**
 * Turns a sign-up error into a message the user can act on. When "Confirm email"
 * is on, Supabase also sends a confirmation email, and that email uses the same
 * small hourly limit as the reset email.
 */
private fun signUpErrorMessage(error: Exception): String {
    val text = error.message.orEmpty().lowercase()
    return when {
        "already registered" in text || "user_already_exists" in text ->
            "An account already uses this email. Sign in, or use Forgot password."
        "signup_disabled" in text || "signups not allowed" in text ->
            "New accounts are closed right now. Try again later."
        "rate limit" in text || "rate_limit" in text || "too many" in text ->
            "Too many emails. Wait an hour, then try again."
        else ->
            "Unable to create the account. Check your internet connection and try again."
    }
}

@Composable
fun AuthGate(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    recoveryUrl: String? = null
) {
    val repository: AuthRepository? = remember {
        SupabaseAuthRepository.createIfConfigured(
            BuildConfig.SUPABASE_URL,
            BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            BuildConfig.CLOUDFLARE_WORKER_URL
        )
    }
    val authState by repository?.state?.collectAsState(initial = AuthState.Loading)
        ?: remember { mutableStateOf(AuthState.Unavailable("Supabase is not configured on this build.")) }
    val scope = rememberCoroutineScope()
    var offlineMode by rememberSaveable { mutableStateOf(false) }
    var profileOverride by remember { mutableStateOf<UserProfile?>(null) }
    var startupDelayElapsed by rememberSaveable { mutableStateOf(false) }
    var isSettingNewPassword by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(2_000)
        startupDelayElapsed = true
    }

    // A link from an email opens the app. Reset and confirmation use the same path.
    LaunchedEffect(recoveryUrl) {
        val url = recoveryUrl ?: return@LaunchedEffect
        val repository = repository ?: return@LaunchedEffect
        val result = runCatching { repository.acceptAuthLink(url) }
            .getOrDefault(AuthLinkResult.IGNORED)
        if (result == AuthLinkResult.PASSWORD_RESET) isSettingNewPassword = true
    }

    when {
        isSettingNewPassword && repository != null -> ResetPasswordScreen(
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
            onSetPassword = { newPassword -> repository.updatePassword(newPassword) },
            onDone = { isSettingNewPassword = false }
        )
        !startupDelayElapsed -> LaunchSplashScreen()
        offlineMode || repository == null -> PdfReaderScreen(
            guestMode = true,
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
            onRequestSignIn = if (repository == null) null else { { offlineMode = false } }
        )
        authState is AuthState.Loading -> LaunchSplashScreen()
        authState is AuthState.SignedIn -> {
            val currentProfile = (authState as AuthState.SignedIn).profile
            val profile = profileOverride?.takeIf { it.id == currentProfile.id } ?: currentProfile
            PdfReaderScreen(
                profile = profile,
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
                cloudWorkerUrl = BuildConfig.CLOUDFLARE_WORKER_URL,
                cloudAuthRepository = repository,
                onUpdateDisplayName = { name ->
                    repository.updateDisplayName(name)
                    val currentProfile = profileOverride?.takeIf { it.id == profile.id } ?: profile
                    profileOverride = currentProfile.copy(displayName = name.trim())
                },
                onUpdateUsername = { username ->
                    repository.updateUsername(username)
                    val currentProfile = profileOverride?.takeIf { it.id == profile.id } ?: profile
                    profileOverride = currentProfile.copy(username = username.trim().lowercase())
                },
                onChangePassword = { newPassword -> repository.updatePassword(newPassword) },
                onSignOut = { scope.launch { repository.signOut() } }
            )
        }
        else -> AuthScreen(
            state = authState,
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
            onContinueOffline = { offlineMode = true },
            onSignIn = { email, password -> repository.signIn(email, password) },
            onRequestPasswordReset = { email -> repository.requestPasswordReset(email) },
            onSignUp = { name, email, password -> repository.signUp(name, email, password) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthScreen(
    state: AuthState,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onContinueOffline: () -> Unit,
    onSignIn: suspend (String, String) -> Unit,
    onSignUp: suspend (String, String, String) -> SignUpResult,
    onRequestPasswordReset: suspend (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }
    val focusManager = LocalFocusManager.current
    var isCreatingAccount by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    // Remember the last email so the user does not type it again.
    var email by rememberSaveable {
        mutableStateOf(preferences.getString(KEY_LAST_EMAIL, "").orEmpty())
    }
    var password by rememberSaveable { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showForgotPassword by remember { mutableStateOf(false) }
    var forgotEmail by remember { mutableStateOf("") }
    var forgotBusy by remember { mutableStateOf(false) }
    var forgotMessage by remember { mutableStateOf<String?>(null) }
    val fieldShape = RoundedCornerShape(14.dp)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                ),
                actions = {
                    ThemeToggleButton(darkTheme = darkTheme, onToggle = onToggleTheme)
                }
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AppLogo(Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            AppBrandNameText(
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isCreatingAccount) "Create your account" else "Welcome back",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Sign in to sync your profile, or continue as a guest on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isCreatingAccount) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Display name") },
                            singleLine = true,
                            shape = fieldShape,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.PersonFullName },
                            enabled = !isBusy
                        )
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email") },
                        singleLine = true,
                        shape = fieldShape,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentType = ContentType.EmailAddress },
                        enabled = !isBusy
                    )
                    PasswordField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password",
                        shape = fieldShape,
                        imeAction = ImeAction.Done,
                        enabled = !isBusy
                    )
                    if (!isCreatingAccount) {
                        TextButton(
                            onClick = {
                                forgotEmail = email
                                forgotMessage = null
                                showForgotPassword = true
                            },
                            enabled = !isBusy,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Forgot password?")
                        }
                    }
                    message?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (state is AuthState.Unavailable) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            message = null
                            isBusy = true
                            preferences.edit()
                                .putString(KEY_LAST_EMAIL, email.trim())
                                .apply()
                            scope.launch {
                                try {
                                    if (isCreatingAccount) {
                                        val result = onSignUp(displayName, email, password)
                                        message = when (result) {
                                            SignUpResult.EMAIL_CONFIRMATION_REQUIRED ->
                                                "Check your email to confirm your account, then sign in."
                                            SignUpResult.EMAIL_ALREADY_USED ->
                                                "An account already uses ${email.trim()}. Sign in, or use Forgot password."
                                            SignUpResult.SIGNED_IN -> null
                                        }
                                    } else {
                                        onSignIn(email, password)
                                    }
                                } catch (error: Exception) {
                                    Log.e(
                                        AUTH_LOG_TAG,
                                        if (isCreatingAccount) "Sign up failed" else "Sign in failed",
                                        error
                                    )
                                    message = if (isCreatingAccount) {
                                        signUpErrorMessage(error)
                                    } else {
                                        signInErrorMessage(error)
                                    }
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = CircleShape,
                        enabled = !isBusy && email.isNotBlank() && password.length >= 6 &&
                            (!isCreatingAccount || displayName.isNotBlank())
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(if (isCreatingAccount) "Create account" else "Sign in")
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = onContinueOffline,
                enabled = !isBusy,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Continue as guest")
            }
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(
                    onClick = {
                        isCreatingAccount = !isCreatingAccount
                        message = null
                    },
                    enabled = !isBusy
                ) {
                    Text(
                        if (isCreatingAccount) "Already have an account? Sign in"
                        else "New here? Create an account"
                    )
                }
            }
        }

        if (showForgotPassword) {
            AlertDialog(
                onDismissRequest = { if (!forgotBusy) showForgotPassword = false },
                title = { Text("Reset your password") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "We send a reset link to your email. Open the link on this phone to set a new password.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = forgotEmail,
                            onValueChange = { forgotEmail = it },
                            label = { Text("Email") },
                            singleLine = true,
                            shape = fieldShape,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.EmailAddress },
                            enabled = !forgotBusy
                        )
                        forgotMessage?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            forgotBusy = true
                            forgotMessage = null
                            scope.launch {
                                try {
                                    onRequestPasswordReset(forgotEmail)
                                    forgotMessage = "Check your email for the reset link."
                                } catch (error: Exception) {
                                    Log.e(AUTH_LOG_TAG, "Reset email failed", error)
                                    forgotMessage = resetEmailErrorMessage(error)
                                } finally {
                                    forgotBusy = false
                                }
                            }
                        },
                        enabled = !forgotBusy && forgotEmail.isNotBlank()
                    ) {
                        Text(if (forgotBusy) "Sending…" else "Send link")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showForgotPassword = false },
                        enabled = !forgotBusy
                    ) {
                        Text(if (forgotMessage == null) "Cancel" else "Close")
                    }
                }
            )
        }
    }
}
