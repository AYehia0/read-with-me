package com.example.musamer

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.musamer.ui.auth.AuthGate
import com.example.musamer.ui.theme.MusamerTheme

class MainActivity : ComponentActivity() {
    /** Set when the app opens from a password-reset link in an email. */
    private var passwordResetUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        passwordResetUrl = intent?.data?.toString()
        setContent {
            val preferences = remember {
                getSharedPreferences("app_preferences", Context.MODE_PRIVATE)
            }
            val systemDarkTheme = isSystemInDarkTheme()
            var savedDarkTheme by remember {
                mutableStateOf<Boolean?>(
                    if (preferences.contains("dark_theme")) {
                        preferences.getBoolean("dark_theme", systemDarkTheme)
                    } else null
                )
            }
            val darkTheme = savedDarkTheme ?: systemDarkTheme
            MusamerTheme(darkTheme = darkTheme) {
                AuthGate(
                    darkTheme = darkTheme,
                    recoveryUrl = passwordResetUrl,
                    onToggleTheme = {
                        val nextTheme = !darkTheme
                        savedDarkTheme = nextTheme
                        preferences.edit().putBoolean("dark_theme", nextTheme).apply()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        passwordResetUrl = intent.data?.toString()
    }
}
