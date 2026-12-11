package com.civicos

import android.os.Bundle
import androidx.compose.runtime.CompositionLocalProvider
import com.civicos.core.designsystem.LocalAnimationsEnabled
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.datastore.ThemeMode
import com.civicos.core.datastore.UserPreferencesRepository
import com.civicos.core.designsystem.CivicOsTheme
import com.civicos.feature.shell.CivicOsRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var preferences: UserPreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Pantalla completa inmersiva: el estéreo no necesita barras del sistema visibles.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            val prefs by preferences.preferences.collectAsStateWithLifecycle(initialValue = null)
            val dark = when (prefs?.themeMode ?: ThemeMode.DARK) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            CivicOsTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalAnimationsEnabled provides (prefs?.animationsEnabled ?: true)) {
                    CivicOsRoot()
                }
            }
        }
    }
}
