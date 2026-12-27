package com.civicos.data

import android.content.Context
import android.util.JsonReader
import com.civicos.BuildConfig
import com.civicos.core.model.StreetCell
import com.civicos.core.model.StreetWay
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Identifica a la app ante los servicios de OpenStreetMap, como pide su política de uso. */
val OSM_USER_AGENT = "CivicOS/${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})"

/**
 * Nombres de calles de OpenStreetMap (Overpass). Se pide un cuadro de 1.3 km una sola vez y se guarda:
 * después funciona sin internet, no se consulta el servicio en cada movimiento y sólo se
 * envía la zona, nunca la posición exacta.
 */
@Singleton
class StreetRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dir = File(context.filesDir, "streets")
    private val lock = Mutex()
    private var loaded: Pair<StreetCell, List<StreetWay>>? = null
    private var retryAtMs = 0L
    private var failures = 0

    /** Calles del cuadro, o null si todavía no se tienen y no se pudieron bajar. */
    suspend fun streets(cell: StreetCell): List<StreetWay>? = lock.withLock {
        loaded?.takeIf { it.first == cell }?.let { return it.second }
        withContext(Dispatchers.IO) {
            val file = File(dir, "${cell.row}_${cell.col}.txt")
            val saved = if (file.exists()) runCatching { read(file) }.getOrNull() else null
            val now = System.currentTimeMillis()
            val expired = saved == null || now - file.lastModified() > MAX_AGE_MS
            val fresh = if (expired && now >= retryAtMs) {
                runCatching { download(cell) }
                    .onSuccess { ways ->
                        failures = 0
                        runCatching { write(file, ways) }
                    }
                    .onFailure {
                        // Espera cada vez más: 15 s, 30 s, 1 min... hasta 8 min.
                        retryAtMs = now + (15_000L shl failures.coerceAtMost(5))
                        failures++
                    }
                    .getOrNull()
            } else {
                null
            }
            (fresh ?: saved)?.also { loaded = cell to it }
        }
    }

    private fun download(cell: StreetCell): List<StreetWay> {
        // Un margen para no perder las calles que corren justo en la orilla del cuadro.
        val box = String.format(
            Locale.US, "%.4f,%.4f,%.4f,%.4f",
            cell.south - MARGIN_DEG, cell.west - MARGIN_DEG, cell.north + MARGIN_DEG, cell.east + MARGIN_DEG,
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
        return if (lats.size < 2 || lats.size != lons.size) null else StreetWay(label, lats.toDoubleArray(), lons.toDoubleArray())
    }

    /** Un renglón por calle: nombre, tabulador y puntos. */
    private fun write(file: File, ways: List<StreetWay>) {
        dir.mkdirs()
        val temp = File(dir, file.name + ".tmp")
        temp.bufferedWriter().use { out ->
            ways.forEach { w ->
                out.append(w.name ?: "").append('\t')
                w.lats.indices.joinTo(out, " ") { "${w.lats[it]},${w.lons[it]}" }
                out.append('\n')
            }
        }
        if (!temp.renameTo(file)) temp.delete()
        dir.listFiles { f -> f.name.endsWith(".txt") }?.sortedByDescending { it.lastModified() }?.drop(MAX_CELLS)?.forEach { it.delete() }
    }

    private fun read(file: File): List<StreetWay> = file.readLines().map { line ->
        val (name, points) = line.split('\t')
        val pairs = points.split(' ').map { it.split(',') }
        StreetWay(name.ifEmpty { null }, DoubleArray(pairs.size) { pairs[it][0].toDouble() }, DoubleArray(pairs.size) { pairs[it][1].toDouble() })
    }

    private companion object {
        const val ENDPOINT = "https://overpass-api.de/api/interpreter"
        const val ROADS = "motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street"
        const val MARGIN_DEG = 0.0006
        const val MAX_AGE_MS = 90L * 24 * 3600 * 1000
        const val MAX_CELLS = 400
    }
}
