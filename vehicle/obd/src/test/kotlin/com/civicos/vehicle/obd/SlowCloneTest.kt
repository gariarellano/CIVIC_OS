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
        /** Cada comando que se mandó durante la medición, con su hora. */
        val sent: List<Pair<String, Long>>,
    ) {
        override fun toString() = "peor $worstAgeMs ms, obsoleto $stalePercent %, palanca $gear %, transmisión $transmission %, A/C $ac %, " +
            "interrupciones $interruptions, conexiones $connections, RPM %.1f/s".format(rpmPerSecond)
        fun gaps(command: String): List<Long> = sent.filter { it.first == command }.map { it.second }.zipWithNext { a, b -> b - a }
    }

    private fun hex(b: List<Int>) = b.joinToString("") { it.toString(16).uppercase().padStart(2, '0') }

    private fun honda(did: Int, bytes: Map<Int, Int>, r: Random, losses: Boolean): String {
        val message = listOf(0x62, did shr 8, did and 0xFF) + List(54) { bytes[it] ?: 0 }
        val first = "18DAF10E" + hex(listOf(0x10, message.size) + message.take(6))
        val rest = message.drop(6).chunked(7).mapIndexed { i, c -> (i + 1) to "18DAF10E" + hex(listOf(0x20 or (i + 1)) + c) }
        // Pierde seguido la 21, a veces otra, y nunca entrega más de 5.
        val kept = rest.filter { (n, _) -> !losses || r.nextInt(100) >= if (n == 1) 50 else 15 }
        return (listOf(first) + kept.map { it.second }).take(5).joinToString("\r")
    }

    private fun simulate(hondaMs: IntRange, speed: Int = 0, seconds: Int = 180, losses: Boolean = true, ignores: Boolean = false, real: Boolean = false, shortcuts: Boolean = false, fast: Boolean = false, hangMs: Long = 20, standard: Boolean = false): Result {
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
                        c == "0100" -> if (standard) "4100983B8011" else "4100983B0011"
                        c == "0120" && standard -> "412080020001"
                        c == "0140" && standard -> "414044000000"
                        c == "0101" -> "410100076500"
                        c == "010C" -> "410C0BB8"
                        c == "010D" -> "410D" + hex(listOf(speed))
                        c.startsWith("01") && c.length > 4 -> if (!shortcuts) "?" else "41" + c.drop(2).take((c.length - 2) / 2 * 2).chunked(2).joinToString("") { p ->
                            p + when (p) { "0C" -> "0BB8"; "0D" -> hex(listOf(speed)); "10", "42", "31" -> "4040"; else -> "40" }
                        }
                        c.startsWith("01") -> "41" + c.drop(2) + "4040"
                        c == "222221" -> honda(0x2221, mapOf(13 to 0x10), r, losses)
                        c == "222201" -> honda(0x2201, mapOf(26 to 110), r, losses)
                        c == "222610" -> honda(0x2610, mapOf(32 to 3), r, losses)
                        c == "222613" -> honda(0x2613, mapOf(15 to 3, 16 to 0), r, losses)
                        else -> "?"
                    }
                },
                ignoresWhileBusy = ignores,
                hangMs = hangMs,
                firstTextMs = if (real) { c -> if (c.startsWith("22")) 150L else null } else null,
                latencyMs = { c, r ->
                    when {
                        c.startsWith("22") -> r.nextInt(hondaMs.first, hondaMs.last + 1).toLong()
                        c.startsWith("AT") -> 40L
                        c.length % 2 == 1 -> 45L
                        else -> r.nextInt(80, 130).toLong()
                    }
                },
            )
            val source = ObdVehicleDataSource({ transport }, backgroundScope, ObdPollingConfig(shortcuts = fast), clock = { testScheduler.currentTime })
            source.start()
            advanceTimeBy(8_000)
            var worst = 0L
            var stale = 0; var gear = 0; var atf = 0; var ac = 0
            val samples = seconds * 4
            val sentBefore = transport.sent.size
            val rpmBefore = transport.sent.count { it.startsWith("010C") }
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
            val rpm = (transport.sent.count { it.startsWith("010C") } - rpmBefore) / seconds.toDouble()
            result = Result(worst, pct(stale), pct(gear), pct(atf), pct(ac), transport.interruptions, transport.opened, rpm, transport.sent.zip(transport.sentAt).drop(sentBefore))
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
            assertTrue(case, r.gear >= 85 && r.transmission >= 80 && r.ac >= 60)
            assertTrue(case, r.worstAgeMs < 3_000 && r.rpmPerSecond > 0.6)
            assertEquals(case, 1, r.connections)
        }
    }

    /** Lo que pidió el usuario en la 0.15.0: las RPM un turno sí y uno no, y lo lento de uno en uno. */
    @Test
    fun `rpm goes first and every other datum shares the remaining turns`() {
        for (speed in listOf(0, 60)) for (block in listOf(550..700, 700..900, 1100..1500)) {
            val r = simulate(block, speed, seconds = 300, real = true, standard = true)
            println("$block a $speed km/h: $r; " + r.sent.map { it.first }.distinct().filter { !it.startsWith("AT") || it == "ATRV" }.sorted()
                .joinToString { c -> "$c %.1f".format(r.gaps(c).average() / 1000) })
            // Entre dos consultas de RPM nunca hay más de una cosa (los AT del bloque Honda son parte de él).
            var between = 0
            for ((command, _) in r.sent) {
                if (command == "010C") between = 0
                else if (!command.startsWith("AT") || command == "ATRV") assertTrue("$command de más: $r", ++between <= 1)
            }
            assertTrue("$r", r.rpmPerSecond > 1.7 && r.stalePercent == 0 && r.connections == 1)
            assertTrue("010D: $r", r.gaps("010D").average() < 1_500)
            for (c in listOf("0110", "0111")) assertTrue("$c: $r", r.gaps(c).average() < 5_000)
            assertTrue("0105: $r", r.gaps("0105").average() < 30_000)
            // Nada se queda sin turno.
            for (c in listOf("012F", "0142", "0146", "010F", "010B", "0101", "ATRV")) assertTrue("$c: $r", r.gaps(c).max() < 180_000)
        }
    }

    /** Como el escáner del Civic: las tramas salen pronto y lo que tarda es la espera del final. */
    @Test
    fun `a scanner that can be cut short is read much faster`() {
        for (speed in listOf(0, 60)) for (shortcuts in listOf(false, true)) {
            val r = simulate(700..900, speed, real = true, shortcuts = shortcuts, fast = true)
            assertTrue("$r", r.gear >= 98 && r.transmission >= 95 && r.ac >= 90)
            assertTrue("$r", r.worstAgeMs < 2_000 && r.rpmPerSecond > if (shortcuts) 1.1 else 0.7)
            assertEquals("$r", 1, r.connections)
        }
    }

    /** Pasó la prueba al conectar, pero después revuelve los datos: se regresa solo a pedir uno por uno. */
    @Test
    fun `shortcuts are dropped when they start to fail`() = runTest {
        var asked = 0
        val transport = SlowCloneTransport(
            clock = { testScheduler.currentTime },
            answer = { c, _ ->
                when {
                    c == "ATZ" -> "ELM327 v2.1"
                    c == "ATDPN" -> "A6"
                    c.startsWith("AT") -> "OK"
                    c == "0100" -> "410000180000"
                    c == "010C" -> "410C0BB8"
                    c == "010D" -> "410D3C"
                    c.startsWith("010C") -> if (asked++ < 25) "410C0BB80D3C" else "410C0BB80D"
                    else -> "?"
                }
            },
            latencyMs = { c, _ -> if (c.length > 4) 40L else 100L },
        )
        val source = ObdVehicleDataSource({ transport }, backgroundScope, ObdPollingConfig(shortcuts = true), clock = { testScheduler.currentTime })
        source.start()
        advanceTimeBy(4_000)
        assertTrue(source.hondaLink.value.readMode.grouped)
        advanceTimeBy(20_000)
        assertEquals(ReadMode.SAFE, source.hondaLink.value.readMode)
        assertEquals(60.0, source.snapshot.value.speedKmh!!, 0.0)
        assertTrue(testScheduler.currentTime - source.snapshot.value.timestampMs < 1_000)
        assertEquals(1, transport.opened)
        source.stop()
    }

    /** Reportado con la 0.13.2: un clon que se traba al cortarle la respuesta. Sin atajos no pasa. */
    @Test
    fun `a scanner that hangs when interrupted stays fresh without shortcuts`() {
        for (speed in listOf(0, 60)) for (hang in listOf(2_500L, 6_000L)) {
            val before = simulate(700..900, speed, real = true, fast = true, hangMs = hang)
            val now = simulate(700..900, speed, real = true, hangMs = hang)
            println("traba $hang ms a $speed km/h: con atajos $before | sin atajos $now")
            assertEquals("$now", 0, now.stalePercent)
            assertEquals("$now", 1, now.connections)
            assertTrue("$now", now.worstAgeMs < 3_000 && now.gear >= 90 && now.interruptions == 0)
        }
    }

    @Test
    fun `stale gaps are counted with the cause of the longest one and pauses are not`() = runTest {
        var mute = false
        val transport = SlowCloneTransport(
            clock = { testScheduler.currentTime },
            answer = { c, _ ->
                when {
                    c == "ATZ" -> "ELM327 v2.1"
                    c == "ATDPN" -> "A6"
                    c.startsWith("AT") -> "OK"
                    c == "0100" -> "410000180000"
                    c == "010C" -> "410C0BB8"
                    c == "010D" -> "410D3C"
                    else -> "?"
                }
            },
            latencyMs = { _, _ -> if (mute) 60_000L else 50L },
        )
        val source = ObdVehicleDataSource({ transport }, backgroundScope, clock = { testScheduler.currentTime })
        source.start()
        advanceTimeBy(5_000)
        source.pollingPaused = true
        advanceTimeBy(8_000)
        source.pollingPaused = false
        advanceTimeBy(2_000)
        assertEquals(0, source.hondaLink.value.gaps)
        mute = true
        advanceTimeBy(9_000)
        mute = false
        advanceTimeBy(20_000)
        val link = source.hondaLink.value
        assertEquals(1, link.gaps)
        assertTrue("$link", link.longestGapMs > 5_000 && link.longestGapCause == link.lastDrop)
        source.stop()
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
