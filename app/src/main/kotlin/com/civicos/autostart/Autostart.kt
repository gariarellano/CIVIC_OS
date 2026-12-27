package com.civicos.autostart

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.civicos.MainActivity
import com.civicos.core.datastore.UserPreferencesRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Abre Civic OS al encender el estéreo:
 * - al terminar de arrancar Android (BOOT_COMPLETED), y
 * - al prender la pantalla después de que el estéreo durmió (muchos estéreos
 *   no reinician al quitar la llave, sólo apagan la pantalla).
 * Android 10+ sólo deja abrir una app desde segundo plano si tiene el permiso
 * "Mostrar sobre otras apps"; sin él no se puede y se avisa en Ajustes.
 */
object Autostart {
    /** true mientras Civic OS está en pantalla. */
    @Volatile var visible: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun canOpenFromBackground(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(context)

    fun overlaySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Abre Civic OS si el usuario lo dejó activado. [delayMs] deja que el estéreo termine de mostrar su logo. */
    fun openIfEnabled(context: Context, delayMs: Long, onDone: () -> Unit = {}) {
        val app = context.applicationContext
        scope.launch {
            try {
                val prefs = EntryPointAccessors.fromApplication(app, AutostartEntryPoint::class.java).preferences()
                val enabled = withTimeoutOrNull(5_000) { prefs.preferences.first().autostartOnBoot } ?: true
                if (!enabled) return@launch
                delay(delayMs)
                if (visible) return@launch
                runCatching {
                    app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } finally {
                onDone()
            }
        }
    }

    /** Escucha cuando la pantalla se prende (estéreos que duermen en lugar de apagarse). */
    fun registerScreenOn(context: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_ON) openIfEnabled(c, SCREEN_ON_DELAY_MS)
            }
        }
        ContextCompat.registerReceiver(
            context.applicationContext, receiver, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    const val BOOT_DELAY_MS = 3_000L
    const val SCREEN_ON_DELAY_MS = 2_000L
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutostartEntryPoint {
    fun preferences(): UserPreferencesRepository
}

/** Recibe el fin del arranque de Android. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in BOOT_ACTIONS) return
        val pending = goAsync()
        Autostart.openIfEnabled(context, Autostart.BOOT_DELAY_MS) { pending.finish() }
    }

    companion object {
        val BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            // Al actualizarse, Android cierra la app: se vuelve a abrir sola.
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
        )
    }
}
