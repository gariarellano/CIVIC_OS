package com.civicos.vehicle.obd

import com.civicos.core.model.VehicleSnapshot
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El Civic real con un clon lento: bloques Honda de 0.8 s o más y tramas perdidas. */
@OptIn(ExperimentalCoroutinesApi::class)
class SlowCloneTest {
    private data class Result(
        val worstAgeMs: Long, val stalePercent: Int, val gear: Int, val transmission: Int, val ac: Int,
        val interruptions: Int, val connections: Int, val rpmPerSecond: Double,
    )

    private fun hex(b: List<Int>) = b.joinToString("") { it.toString(16).uppercase().padStart(2, '0') }

    private fun honda(did: Int, bytes: Map<Int, Int>, r: Random, losses: Boolean): String {
        val message = listOf(0x62, did shr 8, did and 0xFF) + List(54) { bytes[it] ?: 0 }
        val first = "18DAF10E" + hex(listOf(0x10, message.size) + message.take(6))
        val rest = message.drop(6).chunked(7).mapIndexed { i, c -> (i + 1) to "18DAF10E" + hex(listOf(0x20 or (i + 1)) + c) }
        // Pierde seguido la 21, a veces otra, y nunca entrega más de 5.
        val kept = rest.filter { (n, _) -> !losses || r.nextInt(100) >= if (n == 1) 50 else 15 }
        return (listOf(first) + kept.map { it.second }).take(5).joinToString("\r")
    }

    private fun simulate(hondaMs: IntRange, speed: Int = 0, seconds: Int = 180, losses: Boolean = true, ignores: Boolean = false): Result {
        lateinit var result: Result
        runTest {
            val transport = SlowCloneTransport(
                clock = { testScheduler.currentTime },
                answer = { c, r ->
                    when {
                        c == "ATZ" -> "ELM327 v2.1"
                        c == "ATDPN" -> "A7"
                        c == "ATRV" -> "14.1V"
                        c.startsWith("AT") -> "OK"
                        c == "0100" -> "4100983B0011"
                        c == "0101" -> "410100076500"
                        c == "010C" -> "410C0BB8"
                        c == "010D" -> "410D" + hex(listOf(speed))
                        c.startsWith("01") -> "41" + c.drop(2) + "4040"
                        c == "222221" -> honda(0x2221, mapOf(13 to 0x10), r, losses)
                        c == "222201" -> honda(0x2201, mapOf(26 to 110), r, losses)
                        c == "222610" -> honda(0x2610, mapOf(32 to 3), r, losses)
                        c == "222613" -> honda(0x2613, mapOf(15 to 3, 16 to 0), r, losses)
                        else -> "?"
                    }
                },
                ignoresWhileBusy = ignores,
                latencyMs = { c, r ->
                    when {
                        c.startsWith("22") -> r.nextInt(hondaMs.first, hondaMs.last + 1).toLong()
                        c.startsWith("AT") -> 40L
                        else -> r.nextInt(80, 130).toLong()
                    }
                },
            )
            val source = ObdVehicleDataSource({ transport }, backgroundScope, clock = { testScheduler.currentTime })
            source.start()
            advanceTimeBy(8_000)
            var worst = 0L
            var stale = 0; var gear = 0; var atf = 0; var ac = 0
            val samples = seconds * 4
            val rpmBefore = transport.sent.count { it == "010C" }
            repeat(samples) {
                advanceTimeBy(250)
                runCurrent()
                val s = source.snapshot.value
                val age = testScheduler.currentTime - s.timestampMs
                worst = maxOf(worst, age)
                if (age > VehicleSnapshot.DEFAULT_STALE_THRESHOLD_MS) stale++
                if (s.gear != null) gear++
                if (s.transmissionTempC != null) atf++
                if (s.acOn != null) ac++
            }
            fun pct(n: Int) = n * 100 / samples
            val rpm = (transport.sent.count { it == "010C" } - rpmBefore) / seconds.toDouble()
            result = Result(worst, pct(stale), pct(gear), pct(atf), pct(ac), transport.interruptions, transport.opened, rpm)
            source.stop()
        }
        return result
    }

    /** Con 0.13.0 y bloques de más de 1 s la palanca, la transmisión y el A/C quedaban en N/D para siempre. */
    @Test
    fun `slow blocks with lost frames still show Honda data and never starve the rest`() {
        for (block in listOf(700..900, 900..1200, 1100..1500)) for (speed in listOf(0, 60)) for (ignores in listOf(false, true)) {
            val r = simulate(block, speed, ignores = ignores)
            val case = "$block a $speed km/h: $r"
            assertTrue(case, r.gear >= 90 && r.transmission >= 80 && r.ac >= 60)
            assertTrue(case, r.worstAgeMs < 3_000 && r.rpmPerSecond > 0.6)
            assertEquals(case, 1, r.connections)
        }
    }

    /** Si el bloque nunca llega a tiempo se queda en N/D, pero sin datos obsoletos ni reconexiones. */
    @Test
    fun `blocks that never arrive do not make the other data stale`() {
        for (ignores in listOf(false, true)) for (speed in listOf(0, 60)) {
            val r = simulate(3_000..4_000, speed, ignores = ignores)
            assertEquals("$r", 0, r.stalePercent)
            assertEquals("$r", 1, r.connections)
            assertEquals("$r", 0, r.gear)
        }
    }
}
