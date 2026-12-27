package com.civicos.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import com.civicos.BuildConfig
import com.civicos.core.model.AppVersion
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Versión publicada que todavía no está instalada. */
data class Release(val version: AppVersion, val url: String, val bytes: Long, val sha256: String)

data class UpdateState(
    val release: Release? = null,
    val checking: Boolean = false,
    /** De 0 a 1 mientras descarga. */
    val progress: Float? = null,
    /** Ya se descargó y se comprobó. */
    val ready: Boolean = false,
    val message: String? = null,
)

/** El problema ya viene explicado para el usuario. */
private class UpdateException(message: String) : Exception(message)

/**
 * Actualizaciones desde los Releases públicos de GitHub. Nada se descarga ni se instala solo:
 * el usuario toca cada paso y Android pide confirmar. Antes de instalar se comprueba que el
 * archivo sea el publicado (SHA-256), que sea Civic OS, más nuevo y con la misma firma.
 */
@Singleton
class UpdateManager @Inject constructor(@ApplicationContext private val context: Context) {
    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private val busy = Mutex()
    private val file = File(context.cacheDir, "updates/civic-os.apk")

    /** Pregunta al abrir la app y luego dos veces al día; sin internet lo intenta más tarde. */
    suspend fun watch() {
        while (true) delay(if (check(silent = true)) 12 * HOUR_MS else HOUR_MS / 2)
    }

    /** @return false si no se pudo preguntar. */
    suspend fun check(silent: Boolean = false): Boolean {
        if (!busy.tryLock()) return true
        try {
            _state.update { it.copy(checking = !silent, message = null) }
            val release = withContext(Dispatchers.IO) { latest() }
            _state.update { old ->
                if (release == null) file.delete()
                val same = release != null && release == old.release
                UpdateState(
                    release = release, ready = same && old.ready,
                    message = if (release == null && !silent) "Ya tienes la versión más reciente." else null,
                )
            }
            return true
        } catch (e: CancellationException) {
            _state.update { it.copy(checking = false) }
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(checking = false, message = if (silent) it.message else "No se pudo buscar. Revisa el internet del estéreo.") }
            return false
        } finally {
            busy.unlock()
        }
    }

    suspend fun download() {
        val release = _state.value.release ?: return
        if (!busy.tryLock()) return
        try {
            _state.update { it.copy(progress = 0f, ready = false, message = null) }
            withContext(Dispatchers.IO) {
                fetch(release)
                verify(release)
            }
            _state.update { it.copy(progress = null, ready = true) }
        } catch (e: CancellationException) {
            file.delete()
            _state.update { it.copy(progress = null) }
            throw e
        } catch (e: Exception) {
            file.delete()
            val reason = (e as? UpdateException)?.message ?: "Se cortó la descarga. Vuelve a intentarlo."
            _state.update { it.copy(progress = null, message = reason) }
        } finally {
            busy.unlock()
        }
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Pantalla de Android donde se permite que Civic OS instale sus actualizaciones. */
    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Entrega el archivo a Android, que muestra su propia confirmación. */
    suspend fun install() {
        val release = _state.value.release ?: return
        if (!busy.tryLock()) return
        try {
            _state.update { it.copy(message = "Preparando la instalación…") }
            withContext(Dispatchers.IO) {
                // Se comprueba otra vez: pudo pasar tiempo desde la descarga.
                verify(release)
                val installer = context.packageManager.packageInstaller
                installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(context.packageName)
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("civic-os", 0, file.length()).use { out ->
                        file.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val result = PendingIntent.getBroadcast(
                        context, id, Intent(context, InstallResultReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                    )
                    session.commit(result.intentSender)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UpdateException) {
            file.delete()
            _state.update { it.copy(ready = false, message = e.message) }
        } catch (e: Exception) {
            _state.update { it.copy(message = "Android no pudo abrir la instalación.") }
        } finally {
            busy.unlock()
        }
    }

    internal fun onInstallResult(message: String?) = _state.update { it.copy(message = message) }

    private fun latest(): Release? {
        val json = JSONObject(open(LATEST).use { it.inputStream.bufferedReader().readText() })
        val version = AppVersion.parse(json.getString("tag_name")) ?: return null
        val installed = AppVersion.parse(BuildConfig.VERSION_NAME)
        if (installed != null && version <= installed) return null
        val assets = json.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val url = a.getString("browser_download_url")
            val digest = a.optString("digest").removePrefix("sha256:").lowercase()
            if (url.startsWith(DOWNLOADS) && url.endsWith(".apk") && digest.matches(Regex("[0-9a-f]{64}"))) {
                return Release(version, url, a.getLong("size"), digest)
            }
        }
        return null
    }

    private fun fetch(release: Release) {
        if (release.bytes !in 1..MAX_BYTES) throw UpdateException("El archivo publicado tiene un tamaño inesperado.")
        file.parentFile?.mkdirs()
        if (context.cacheDir.usableSpace < release.bytes * 3) throw UpdateException("No hay espacio suficiente en el estéreo.")
        open(release.url).use { http ->
            http.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > release.bytes) throw UpdateException("El archivo descargado no coincide con el publicado.")
                        out.write(buffer, 0, n)
                        _state.update { it.copy(progress = total.toFloat() / release.bytes) }
                    }
                }
            }
        }
    }

    private fun verify(release: Release) {
        if (!file.exists()) throw UpdateException("La descarga ya no está. Vuelve a descargarla.")
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        if (digest.digest().hex() != release.sha256) throw UpdateException("El archivo descargado no coincide con el publicado.")
        val pm = context.packageManager
        val new = pm.getPackageArchiveInfo(file.path, SIGNATURE_FLAGS) ?: throw UpdateException("El archivo descargado está dañado.")
        val current = pm.getPackageInfo(context.packageName, SIGNATURE_FLAGS)
        if (new.packageName != context.packageName) throw UpdateException("El archivo publicado no es Civic OS.")
        if (PackageInfoCompat.getLongVersionCode(new) <= PackageInfoCompat.getLongVersionCode(current)) {
            throw UpdateException("El archivo publicado no es más nuevo que el instalado.")
        }
        val signers = signers(new)
        if (signers.isEmpty() || signers != signers(current)) {
            throw UpdateException("La firma no coincide con la de tu Civic OS, así que no se instala.")
        }
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val all = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners else info.signatures
        return all.orEmpty().map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() }.toSet()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    private fun open(url: String): HttpURLConnection {
        val http = URL(url).openConnection() as HttpURLConnection
        http.connectTimeout = 10_000
        http.readTimeout = 20_000
        http.setRequestProperty("User-Agent", "CivicOS/${BuildConfig.VERSION_NAME}")
        if (http.responseCode != 200) {
            http.disconnect()
            throw IOException("HTTP ${http.responseCode}")
        }
        return http
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T = try { block(this) } finally { disconnect() }

    private companion object {
        const val REPO = "gariarellano/CIVIC_OS"
        const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
        const val DOWNLOADS = "https://github.com/$REPO/releases/download/"
        const val MAX_BYTES = 300L * 1024 * 1024
        const val HOUR_MS = 3_600_000L

        @Suppress("DEPRECATION")
        val SIGNATURE_FLAGS =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    }
}
