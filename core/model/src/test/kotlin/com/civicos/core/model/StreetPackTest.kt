package com.civicos.core.model

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class StreetPackTest {
    private val ways = listOf(
        StreetWay("Avenida Francisco I. Madero", doubleArrayOf(19.70265, 19.7031), doubleArrayOf(-101.1960, -101.1905), RoadKind.MAJOR),
        StreetWay(null, doubleArrayOf(19.70, 19.71, 19.70), doubleArrayOf(-101.2, -101.21, -101.22)),
        StreetWay("Calle Ñandú", doubleArrayOf(19.7, 19.8), doubleArrayOf(-101.0, -101.0), RoadKind.MEDIUM),
    )

    private fun check(decoded: List<StreetWay>) {
        assertEquals(ways.map { it.name to it.kind }, decoded.map { it.name to it.kind })
        ways.zip(decoded).forEach { (a, b) ->
            for (i in a.lats.indices) {
                assertEquals(a.lats[i], b.lats[i], 3e-6)
                assertEquals(a.lons[i], b.lons[i], 3e-6)
            }
        }
    }

    @Test
    fun cellSurvivesTheRoundTrip() = check(StreetCodec.decode(StreetCodec.encode(ways)))

    @Test
    fun packReadsOnlyTheAskedCell() {
        val cell = StreetCell.of(19.7, -101.19)
        val blob = StreetCodec.encode(ways)
        val start = 12 + 32
        val file = ByteBuffer.allocate(start + blob.size).put("CIVMAP1\n".toByteArray()).putInt(2)
            .putInt(cell.row).putInt(cell.col).putInt(start).putInt(blob.size)
            .putInt(cell.row).putInt(cell.col + 1).putInt(start).putInt(0)
            .put(blob).array()
        val pack = StreetPack { p, n -> file.copyOfRange(p.toInt(), p.toInt() + n) }
        check(pack.streets(cell)!!)
        assertEquals(0, pack.streets(StreetCell(cell.row, cell.col + 1))!!.size)
        assertNull(pack.streets(StreetCell(0, 0)))
    }

    @Test
    fun damagedDataIsRejected() {
        val blob = StreetCodec.encode(ways)
        assertThrows(IllegalArgumentException::class.java) { StreetCodec.decode(blob.copyOf(blob.size / 2)) }
        assertThrows(IllegalArgumentException::class.java) { StreetPack { _, n -> ByteArray(n) } }
    }
}
