package com.civicos.core.model

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.roundToInt

/**
 * Calles de un cuadro en binario compacto: nombres sin repetir y puntos como diferencias
 * de medio metro. Es el mismo formato que escribe `tools/mapa/recortar_estado.py`.
 */
object StreetCodec {
    /** Unidades por grado: medio metro. */
    private const val UNITS = 200_000.0

    fun encode(ways: List<StreetWay>): ByteArray {
        val out = ByteArrayOutputStream()
        fun varint(value: Int) {
            var v = value
            while (v and 0x7F.inv() != 0) {
                out.write(v and 0x7F or 0x80)
                v = v ushr 7
            }
            out.write(v)
        }
        fun signed(v: Int) = varint((v shl 1) xor (v shr 31))
        val names = ways.mapNotNull { it.name }.distinct()
        val index = names.withIndex().associate { (i, n) -> n to i + 1 }
        varint(names.size)
        names.forEach {
            val b = it.toByteArray()
            varint(b.size)
            out.write(b, 0, b.size)
        }
        varint(ways.size)
        ways.forEach { w ->
            varint(w.kind.ordinal)
            varint(w.name?.let(index::getValue) ?: 0)
            varint(w.lats.size)
            var lat = 0
            var lon = 0
            for (i in w.lats.indices) {
                val la = (w.lats[i] * UNITS).roundToInt()
                val lo = (w.lons[i] * UNITS).roundToInt()
                signed(la - lat)
                signed(lo - lon)
                lat = la
                lon = lo
            }
        }
        val deflater = Deflater(9)
        deflater.setInput(out.toByteArray())
        deflater.finish()
        val packed = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (!deflater.finished()) packed.write(buffer, 0, deflater.deflate(buffer))
        deflater.end()
        return packed.toByteArray()
    }

    /** @throws IllegalArgumentException si los datos están dañados. */
    fun decode(packed: ByteArray): List<StreetWay> {
        if (packed.isEmpty()) return emptyList()
        val inflater = Inflater()
        inflater.setInput(packed)
        val raw = ByteArrayOutputStream()
        val buffer = ByteArray(16_384)
        try {
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                require(n > 0) { "Mapa incompleto" }
                raw.write(buffer, 0, n)
            }
        } catch (e: java.util.zip.DataFormatException) {
            throw IllegalArgumentException("Mapa dañado", e)
        } finally {
            inflater.end()
        }
        val data = raw.toByteArray()
        var at = 0
        fun varint(): Int {
            var result = 0
            var shift = 0
            while (true) {
                require(at < data.size && shift < 35) { "Mapa dañado" }
                val b = data[at++].toInt()
                result = result or ((b and 0x7F) shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
            }
        }
        fun signed(): Int = varint().let { (it ushr 1) xor -(it and 1) }
        fun count(): Int = varint().also { require(it in 0..data.size) { "Mapa dañado" } }
        val names = List(count()) {
            val size = count()
            require(at + size <= data.size) { "Mapa dañado" }
            String(data, at, size).also { at += size }
        }
        return List(count()) {
            val kind = RoadKind.entries.getOrElse(varint()) { RoadKind.MINOR }
            val name = names.getOrNull(varint() - 1)
            val size = count()
            require(size >= 2) { "Mapa dañado" }
            val lats = DoubleArray(size)
            val lons = DoubleArray(size)
            var lat = 0
            var lon = 0
            for (i in 0 until size) {
                lat += signed()
                lon += signed()
                lats[i] = lat / UNITS
                lons[i] = lon / UNITS
            }
            StreetWay(name, lats, lons, kind)
        }
    }
}

/**
 * Mapa de un estado completo en un solo archivo, con índice para leer sólo el cuadro que toca:
 * «CIVMAP1\n», número de cuadros y, ordenados, fila, columna, posición y tamaño de cada uno.
 * Un cuadro de tamaño 0 está cubierto pero no tiene calles.
 */
class StreetPack(private val read: (position: Long, length: Int) -> ByteArray) {
    private val index: Map<StreetCell, Pair<Int, Int>>

    init {
        val head = ByteBuffer.wrap(read(0, HEADER))
        val magic = ByteArray(MAGIC.length).also { head.get(it) }
        require(String(magic, Charsets.US_ASCII) == MAGIC) { "No es un mapa de Civic OS" }
        val count = head.int
        val table = ByteBuffer.wrap(read(HEADER.toLong(), count * 16))
        index = HashMap<StreetCell, Pair<Int, Int>>(count * 2).apply {
            repeat(count) { put(StreetCell(table.int, table.int), table.int to table.int) }
        }
    }

    val cellCount: Int get() = index.size

    /** Calles del cuadro, o null si el mapa no lo cubre. */
    fun streets(cell: StreetCell): List<StreetWay>? {
        val (position, length) = index[cell] ?: return null
        return if (length == 0) emptyList() else StreetCodec.decode(read(position.toLong(), length))
    }

    private companion object {
        const val MAGIC = "CIVMAP1\n"
        const val HEADER = 12
    }
}
