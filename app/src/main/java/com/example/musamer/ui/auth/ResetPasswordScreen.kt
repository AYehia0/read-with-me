package com.example.musamer.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.musamer.ui.components.AppCard
import com.example.musamer.ui.components.AppLogo
import com.example.musamer.ui.components.AppBrandNameText
import com.example.musamer.ui.components.PasswordField
import com.example.musamer.ui.theme.ThemeToggleButton
import kotlinx.coroutines.launch

/**
 * Shown after the user opens a password-reset link from their email, and from
 * the Profile tab when a signed-in user changes the password.
 * The user picks a new password and stays signed in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ResetPasswordScreen(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSetPassword: suspend (String) -> Unit,
    onDone: () -> Unit,
    title: String = "Set a new password",
    backLabel: String = "Back to sign in"
) {
    val scope = rememberCoroutineScope()
    var password by rememberSaveable { mutableStateOf("") }
    var confirmation by rememberSaveable { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    val fieldShape = RoundedCornerShape(14.dp)
    val passwordsMatch = password.isNotEmpty() && password == confirmation
    val canSubmit = !isBusy && password.length >= 6 && passwordsMatch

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
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Type the new password two times. Use at least 6 characters.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PasswordField(
                        value = password,
                        onValueChange = { password = it },
                        label = "New password",
                        shape = fieldShape,
                        imeAction = ImeAction.Next,
                        enabled = !isBusy
                    )
                    PasswordField(
                        value = confirmation,
                        onValueChange = { confirmation = it },
                        label = "Type it again",
                        shape = fieldShape,
                        imeAction = ImeAction.Done,
                        enabled = !isBusy
                    )
                    if (confirmation.isNotEmpty() && !passwordsMatch) {
                        Text(
                            text = "The two passwords are not the same.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    message?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            message = null
                            isBusy = true
                            scope.launch {
                                try {
                                    onSetPassword(password)
                                    onDone()
                                } catch (error: Exception) {
                                    isError = true
                                    message = error.message ?: "Unable to save the new password."
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = CircleShape,
                        enabled = canSubmit
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Save new password")
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onDone,
                enabled = !isBusy
            ) {
                Text(backLabel)
            }
        }
    }
}
