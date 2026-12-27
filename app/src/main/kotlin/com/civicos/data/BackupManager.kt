package com.civicos.data

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.system.Os
import androidx.room.RoomDatabase
import com.civicos.BuildConfig
import com.civicos.core.database.CivicOsDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Respaldo de viajes, mantenimiento, kilometraje, historial y ajustes en un solo archivo que
 * el usuario guarda donde quiera. Al restaurar, primero se revisa todo y se aparta; el cambio
 * se hace al abrir la app de nuevo, antes de que alguien use la base de datos.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: CivicOsDatabase,
) {
    suspend fun save(target: Uri) = withContext(Dispatchers.IO) {
        val copy = File(context.cacheDir, "respaldo.db")
        try {
            // La transacción detiene las escrituras: la base y su WAL (lo más reciente) se copian juntos.
            // Al abrir la copia para revisarla, SQLite junta los dos en un solo archivo.
            clean(copy)
            database.runInTransaction {
                val live = context.getDatabasePath(DATABASE)
                live.copyTo(copy)
                File(live.path + "-wal").takeIf { it.exists() }?.copyTo(File(copy.path + "-wal"))
            }
            check(problem(copy) == null && File(copy.path + "-wal").length() == 0L) { "La copia salió incompleta" }
            val out = checkNotNull(context.contentResolver.openOutputStream(target, "wt")) { "No se pudo abrir el archivo" }
            ZipOutputStream(out).use { zip ->
                fun add(name: String, bytes: InputStream) = bytes.use {
                    zip.putNextEntry(ZipEntry(name))
                    it.copyTo(zip)
                    zip.closeEntry()
                }
                add(INFO, "Civic OS ${BuildConfig.VERSION_NAME}".byteInputStream())
                add(DATABASE, copy.inputStream())
                val preferences = preferencesFile(context)
                if (preferences.exists()) add(PREFERENCES, preferences.inputStream())
            }
        } finally {
            clean(copy)
        }
    }

    /** @return por qué no sirve el archivo, o null si sólo falta que el usuario confirme. */
    suspend fun prepareRestore(source: Uri): String? = withContext(Dispatchers.IO) {
        val staged = stagedDir(context)
        staged.deleteRecursively()
        staged.mkdirs()
        val problem = try {
            unpack(source, staged)
            // Un respaldo sin ajustes los deja de fábrica: un archivo vacío son ajustes vacíos.
            File(staged, PREFERENCES).createNewFile()
            problem(File(staged, DATABASE)) ?: schemaProblem(File(staged, DATABASE))
        } catch (e: Exception) {
            "No se pudo leer ese archivo."
        }
        if (problem != null) staged.deleteRecursively()
        problem
    }

    fun cancelRestore() {
        stagedDir(context).deleteRecursively()
    }

    /** El usuario confirmó: cierra la app y la abre otra vez para terminar de restaurar. */
    fun confirmRestore() {
        File(stagedDir(context), READY).writeText("ok")
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
        exitProcess(0)
    }

    private fun unpack(source: Uri, staged: File) {
        val input = checkNotNull(context.contentResolver.openInputStream(source))
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                // Sólo los nombres conocidos: lo demás del archivo se ignora.
                if (entry.name != DATABASE && entry.name != PREFERENCES) continue
                File(staged, entry.name).outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= MAX_BYTES) { "Archivo demasiado grande" }
                        out.write(buffer, 0, n)
                    }
                }
            }
        }
    }

    private fun problem(db: File): String? {
        if (!db.exists()) return "Ese archivo no es un respaldo de Civic OS."
        return try {
            SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READWRITE).use { d ->
                val tables = d.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                    buildSet { while (c.moveToNext()) add(c.getString(0)) }
                }
                val healthy = d.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                when {
                    d.version > CivicOsDatabase.VERSION -> "Ese respaldo es de una versión más nueva. Actualiza Civic OS primero."
                    !healthy -> "El respaldo está dañado."
                    d.version < 1 || "dtc_history" !in tables -> "Ese archivo no es un respaldo de Civic OS."
                    else -> null
                }
            }
        } catch (e: Exception) {
            "El respaldo está dañado."
        }
    }

    /** Room la abre como lo hará después: aplica las migraciones y compara todas las tablas. */
    private fun schemaProblem(db: File): String? {
        val room = CivicOsDatabase.builder(context, db.path).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()
        return try {
            room.openHelper.writableDatabase
            null
        } catch (e: Exception) {
            "Ese respaldo no es compatible con esta versión."
        } finally {
            room.close()
        }
    }

    private fun clean(db: File) = listOf("", "-wal", "-shm", "-journal").forEach { File(db.path + it).delete() }

    companion object {
        const val DATABASE = "civic_os.db"
        const val PREFERENCES = "civic_os_preferences.preferences_pb"
        private const val INFO = "civic-os.txt"
        private const val READY = "listo"
        private const val MAX_BYTES = 500L * 1024 * 1024

        private fun stagedDir(context: Context) = File(context.noBackupFilesDir, "restaurar")
        private fun preferencesFile(context: Context) = File(context.filesDir, "datastore/$PREFERENCES")

        /** Se llama al arrancar, antes de abrir la base de datos y los ajustes. */
        fun finishRestore(context: Context) {
            val staged = stagedDir(context)
            if (!staged.exists()) return
            if (File(staged, READY).exists()) {
                val db = context.getDatabasePath(DATABASE)
                db.parentFile?.mkdirs()
                val preferences = preferencesFile(context)
                preferences.parentFile?.mkdirs()
                // Renombrar es de un solo paso y no ocupa espacio: nunca queda un archivo a medias.
                // Si se apaga entre los dos, al abrir de nuevo se mueve el que falta.
                val newDb = File(staged, DATABASE)
                if (newDb.exists()) {
                    // Los archivos auxiliares de la base anterior dañarían la restaurada.
                    listOf("-wal", "-shm", "-journal").forEach { File(db.path + it).delete() }
                    Os.rename(newDb.path, db.path)
                }
                val newPreferences = File(staged, PREFERENCES)
                if (newPreferences.exists()) Os.rename(newPreferences.path, preferences.path)
            }
            staged.deleteRecursively()
        }
    }
}
