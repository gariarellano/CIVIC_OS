package com.civicos.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import com.civicos.core.common.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class NowPlaying(
    val title: String?,
    val artist: String?,
    val art: ImageBitmap?,
    val isPlaying: Boolean,
    val durationMs: Long?,
    /** Posición conocida en [positionUpdatedAt] (reloj elapsedRealtime). */
    val positionMs: Long?,
    val positionUpdatedAt: Long,
    val playbackSpeed: Float,
    val sourcePackage: String,
) {
    fun currentPositionMs(nowElapsed: Long = SystemClock.elapsedRealtime()): Long? {
        val base = positionMs ?: return null
        val advanced = if (isPlaying) base + ((nowElapsed - positionUpdatedAt) * playbackSpeed).toLong() else base
        return durationMs?.let { advanced.coerceIn(0, it) } ?: advanced
    }
}

/**
 * "Ahora suena": sigue la sesión multimedia activa de cualquier app (Spotify,
 * YouTube Music, radio del estéreo, Bluetooth...). Requiere que el usuario
 * habilite el acceso a notificaciones de Civic OS una sola vez.
 */
@Singleton
class NowPlayingRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val listenerComponent = ComponentName(context, MediaNotificationListener::class.java)

    private val _hasPermission = MutableStateFlow(checkPermission())
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    private var controller: MediaController? = null
    private var registered = false

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() {
            handler.post { pickController(currentSessions()) }
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        pickController(list.orEmpty())
    }

    init {
        // Revisa periódicamente si el usuario ya concedió el permiso.
        scope.launch {
            while (true) {
                val granted = checkPermission()
                _hasPermission.value = granted
                if (granted && !registered) handler.post { register() }
                delay(if (registered) 30_000 else 3_000)
            }
        }
    }

    private fun checkPermission(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    private val sessionManager: MediaSessionManager?
        get() = context.getSystemService(MediaSessionManager::class.java)

    private fun currentSessions(): List<MediaController> = try {
        sessionManager?.getActiveSessions(listenerComponent).orEmpty()
    } catch (_: SecurityException) {
        emptyList()
    }

    private fun register() {
        if (registered) return
        try {
            sessionManager?.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, handler)
            registered = true
            pickController(currentSessions())
        } catch (_: SecurityException) {
            registered = false
        }
    }

    private fun pickController(list: List<MediaController>) {
        val best = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        if (best?.sessionToken == controller?.sessionToken) {
            publish()
            return
        }
        controller?.unregisterCallback(controllerCallback)
        controller = best
        best?.registerCallback(controllerCallback, handler)
        publish()
    }

    private fun publish() {
        val c = controller
        if (c == null) {
            _nowPlaying.value = null
            return
        }
        val md = c.metadata
        val state = c.playbackState
        val art: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        _nowPlaying.value = NowPlaying(
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            art = art?.let { runCatching { it.asImageBitmap() }.getOrNull() },
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0 },
            positionMs = state?.position?.takeIf { it >= 0 },
            positionUpdatedAt = state?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            playbackSpeed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            sourcePackage = c.packageName,
        )
    }

    fun playPause() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }

    fun openSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun sourceLaunchIntent(): Intent? =
        controller?.packageName?.let { context.packageManager.getLaunchIntentForPackage(it) }
}
