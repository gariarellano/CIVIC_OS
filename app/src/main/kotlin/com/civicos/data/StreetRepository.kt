package com.civicos.data

import android.content.Context
import android.util.JsonReader
import com.civicos.BuildConfig
import com.civicos.core.model.RoadKind
import com.civicos.core.model.StreetCell
import com.civicos.core.model.StreetCodec
import com.civicos.core.model.StreetPack
import com.civicos.core.model.StreetWay
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Identifica a la app ante los servicios de OpenStreetMap, como pide su política de uso. */
val OSM_USER_AGENT = "CivicOS/${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})"

/**
 * Calles por cuadros de 3 km. Michoacán viene completo dentro de la app y no necesita
 * internet. Fuera del estado cada cuadro se pide una sola vez a OpenStreetMap (Overpass) y se
 * guarda; sólo se envía la zona, nunca la posición exacta.
 */
@Singleton
class StreetRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val dir = File(context.filesDir, "calles")
    private val lock = Mutex()
    private val recent = object : LinkedHashMap<StreetCell, List<StreetWay>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<StreetCell, List<StreetWay>>) = size > MAX_IN_MEMORY
    }
    private var retryAtMs = 0L
    private var failures = 0

    /** Mapa incluido. El archivo va sin comprimir en el APK para leer sólo el cuadro que toca. */
    private val pack: StreetPack? by lazy {
        runCatching {
            val asset = context.assets.openFd(PACK)
            val channel = FileInputStream(asset.fileDescriptor).channel
            StreetPack { position, length ->
                val buffer = ByteBuffer.allocate(length)
                while (buffer.hasRemaining()) {
                    check(channel.read(buffer, asset.startOffset + position + buffer.position()) > 0) { "Mapa incompleto" }
                }
                buffer.array()
            }
        }.getOrNull()
    }

    /** Calles del cuadro, o null si no se tienen y no se pudieron bajar. */
    suspend fun streets(cell: StreetCell): List<StreetWay>? = lock.withLock {
        recent[cell] ?: withContext(Dispatchers.IO) {
            runCatching { pack?.streets(cell) }.getOrNull() ?: savedOrDownloaded(cell)
        }?.also { recent[cell] = it }
    }

    private fun savedOrDownloaded(cell: StreetCell): List<StreetWay>? {
        val file = File(dir, "${cell.row}_${cell.col}.bin")
        val saved = if (file.exists()) runCatching { StreetCodec.decode(file.readBytes()) }.getOrNull() else null
        val now = System.currentTimeMillis()
        val expired = saved == null || now - file.lastModified() > MAX_AGE_MS
        if (!expired || now < retryAtMs) return saved
        return runCatching { download(cell) }
            .onSuccess { ways ->
                failures = 0
                runCatching { save(file, ways) }
            }
            .onFailure {
                // Espera cada vez más: 15 s, 30 s, 1 min... hasta 8 min.
                retryAtMs = now + (15_000L shl failures.coerceAtMost(5))
                failures++
            }
            .getOrNull() ?: saved
    }

    private fun download(cell: StreetCell): List<StreetWay> {
        val box = String.format(
            Locale.US, "%.4f,%.4f,%.4f,%.4f",
            cell.south, cell.west, cell.north, cell.east,
        )
        val query = "[out:json][timeout:20];way[highway~\"^($ROADS)(_link)?$\"]($box);out tags geom;"
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 25_000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("User-Agent", OSM_USER_AGENT)
            connection.outputStream.use { it.write("data=${URLEncoder.encode(query, "UTF-8")}".toByteArray()) }
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            return connection.inputStream.bufferedReader().use { parse(JsonReader(it)) }
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(json: JsonReader): List<StreetWay> {
        val ways = mutableListOf<StreetWay>()
        json.beginObject()
        while (json.hasNext()) {
            when (json.nextName()) {
                // Overpass contesta 200 con «remark» cuando se quedó a medias: no se guarda.
                "remark" -> error(json.nextString())
                "elements" -> {
                    json.beginArray()
                    while (json.hasNext()) parseWay(json)?.let { ways += it }
                    json.endArray()
                }
                else -> json.skipValue()
            }
        }
        json.endObject()
        return ways
    }

    private fun parseWay(json: JsonReader): StreetWay? {
        var name: String? = null
        var ref: String? = null
        var highway = ""
        val lats = mutableListOf<Double>()
        val lons = mutableListOf<Double>()
        json.beginObject()
        while (json.hasNext()) {
            when (json.nextName()) {
                "geometry" -> {
                    json.beginArray()
                    while (json.hasNext()) {
                        json.beginObject()
                        while (json.hasNext()) if (json.nextName() == "lat") lats += json.nextDouble() else lons += json.nextDouble()
                        json.endObject()
                    }
                    json.endArray()
                }
                "tags" -> {
                    json.beginObject()
                    while (json.hasNext()) {
                        when (json.nextName()) {
                            "name" -> name = json.nextString()
                            "ref" -> ref = json.nextString()
                            "highway" -> highway = json.nextString().removeSuffix("_link")
                            else -> json.skipValue()
                        }
                    }
                    json.endObject()
                }
                else -> json.skipValue()
            }
        }
        json.endObject()
        val label = (name ?: ref)?.replace(Regex("[\\t\\n]"), " ")?.trim()?.ifEmpty { null }
        return if (lats.size < 2 || lats.size != lons.size) null else StreetWay(label, lats.toDoubleArray(), lons.toDoubleArray(), kindOf(highway))
    }

    private fun kindOf(highway: String) = when (highway) {
        "motorway", "trunk", "primary" -> RoadKind.MAJOR
        "secondary", "tertiary" -> RoadKind.MEDIUM
        else -> RoadKind.MINOR
    }

    private fun save(file: File, ways: List<StreetWay>) {
        dir.mkdirs()
        val temp = File(dir, file.name + ".tmp")
        temp.writeBytes(StreetCodec.encode(ways))
        if (!temp.renameTo(file)) temp.delete()
        dir.listFiles { f -> f.name.endsWith(".bin") }?.sortedByDescending { it.lastModified() }?.drop(MAX_CELLS)?.forEach { it.delete() }
    }

    private companion object {
        const val ENDPOINT = "https://overpass-api.de/api/interpreter"
        const val ROADS = "motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street"
        const val PACK = "michoacan.civmap"
        const val MAX_IN_MEMORY = 24
        const val MAX_AGE_MS = 90L * 24 * 3600 * 1000
        const val MAX_CELLS = 400
    }
}
