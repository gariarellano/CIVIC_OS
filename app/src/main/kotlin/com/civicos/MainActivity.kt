package com.civicos

import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.civicos.autostart.Autostart
import com.civicos.core.datastore.DataSourceMode
import com.civicos.vehicle.usb.UsbObdDevices
import kotlinx.coroutines.launch
import android.os.PowerManager
import com.civicos.core.designsystem.IntroState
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
    @Inject lateinit var sportMode: com.civicos.sport.SportModeController

    private var stoppedWithScreenOff = false

    override fun onStop() {
        super.onStop()
        Autostart.visible = false
        // En el estéreo, apagar el auto (ACC) apaga la pantalla pero la app sigue viva.
        stoppedWithScreenOff = !getSystemService(PowerManager::class.java).isInteractive
    }

    override fun onStart() {
        super.onStart()
        Autostart.visible = true
        if (stoppedWithScreenOff) {
            stoppedWithScreenOff = false
            IntroState.onScreenWake()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sportMode.start()
        handleUsbAttached(intent)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUsbAttached(intent)
    }

    /**
     * Android abre Civic OS al conectar un escáner USB (filtro en el manifiesto)
     * y en ese caso ya trae el permiso: se guarda como adaptador y se usa.
     */
    private fun handleUsbAttached(intent: Intent?) {
        if (intent?.action != UsbManager.ACTION_USB_DEVICE_ATTACHED) return
        val device = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java) ?: return
        val obd = UsbObdDevices.describe(this, device) ?: return
        lifecycleScope.launch {
            preferences.setObdAdapter(obd.address, obd.label)
            preferences.setDataSourceMode(DataSourceMode.OBD_BLUETOOTH)
        }
    }
}
