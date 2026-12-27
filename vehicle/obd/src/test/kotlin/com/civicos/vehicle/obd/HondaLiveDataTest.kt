package com.civicos.vehicle.obd

import com.civicos.core.model.DtcKind
import com.civicos.core.model.DtcModule
import com.civicos.core.model.GearPosition
import com.civicos.core.model.HondaReading
import com.civicos.core.model.ModuleReadStatus
import com.civicos.core.model.VehicleSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HondaLiveDataTest {

    /** Tramas CAN con encabezado para 62 [did] + 54 bytes de datos, sin las tramas [lost]. */
    private fun frames(did: Int, bytes: Map<Int, Int>, lost: Set<Int> = emptySet(), max: Int = 5): List<String> {
        val message = listOf(0x62, did shr 8, did and 0xFF) + List(54) { bytes[it] ?: 0 }
        fun hex(b: List<Int>) = b.joinToString("") { it.toString(16).uppercase().padStart(2, '0') }
        val first = "18DAF10E" + hex(listOf(0x10, message.size) + message.take(6))
        val rest = message.drop(6).chunked(7).mapIndexed { i, c -> (i + 1) to "18DAF10E" + hex(listOf(0x20 or (i + 1)) + c) }
        return (listOf(first) + rest.filter { it.first !in lost }.map { it.second }).take(max)
    }

    private fun message(did: Int, bytes: Map<Int, Int>, lost: Set<Int> = emptySet()) =
        HondaLiveDecoder.message(Elm327Response.Data(frames(did, bytes, lost)), did)!!

    @Test
    fun `every lever position decodes and unknown combinations do not`() {
        val expected = mapOf(
            (0x80 to 0x00) to GearPosition.PARK, (0x40 to 0x00) to GearPosition.REVERSE,
            (0x20 to 0x00) to GearPosition.NEUTRAL, (0x10 to 0x00) to GearPosition.DRIVE,
            (0x00 to 0x20) to GearPosition.THIRD, (0x00 to 0x10) to GearPosition.SECOND, (0x00 to 0x08) to GearPosition.FIRST,
        )
        expected.forEach { (b, gear) ->
            assertEquals(gear, HondaLiveDecoder.lever(message(0x2221, mapOf(13 to b.first, 15 to b.second))))
        }
        // Entre dos posiciones, o con dos a la vez, no se adivina.
        listOf(0x00 to 0x00, 0x90 to 0x00, 0x10 to 0x20).forEach { (a, b) ->
            assertNull(HondaLiveDecoder.lever(message(0x2221, mapOf(13 to a, 15 to b))))
        }
    }

    @Test
    fun `a lost frame keeps every other byte in its place`() {
        val lost21 = message(0x2221, mapOf(13 to 0x80, 25 to 0x40), lost = setOf(1))
        assertEquals(GearPosition.PARK, HondaLiveDecoder.lever(lost21))
        assertEquals(true, HondaLiveDecoder.brakePressed(lost21))
        val lost22 = message(0x2221, mapOf(13 to 0x80, 25 to 0x40), lost = setOf(2))
        assertNull(HondaLiveDecoder.lever(lost22))
        assertEquals(true, HondaLiveDecoder.brakePressed(lost22))
    }

    @Test
    fun `air conditioning is only known when its frame arrives`() {
        // Con 5 tramas como máximo, la 25 sólo cabe si se perdió otra.
        assertNull(HondaLiveDecoder.acOn(message(0x2610, mapOf(32 to 3))))
        assertEquals(true, HondaLiveDecoder.acOn(message(0x2610, mapOf(32 to 3), lost = setOf(1))))
        assertEquals(false, HondaLiveDecoder.acOn(message(0x2610, emptyMap(), lost = setOf(1))))
        assertNull(HondaLiveDecoder.acOn(message(0x2610, mapOf(32 to 1), lost = setOf(1))))
    }

    @Test
    fun `pressure and transmission temperature decode the observed values`() {
        assertEquals(1_351.0, HondaLiveDecoder.acPressureKpa(message(0x2613, mapOf(15 to 0x05, 16 to 0x47)))!!, 0.0)
        assertEquals(54.0, HondaLiveDecoder.transmissionTempC(message(0x2201, mapOf(26 to 94)))!!, 0.0)
        assertNull(HondaLiveDecoder.transmissionTempC(message(0x2201, mapOf(26 to 0xFF))))
    }

    @Test
    fun `mixed or out of order frames are rejected`() {
        val f = frames(0x2221, mapOf(13 to 0x80))
        assertNull(IsoTpFrames.assembleSparse(listOf(f[0], f[2], f[1]), "0E"))
        assertNull(IsoTpFrames.assembleSparse(listOf(f[0], f[1], f[1]), "0E"))
        assertNull(IsoTpFrames.assembleSparse(f.drop(1), "0E"))
        assertNull(IsoTpFrames.assembleSparse(f, "53"))
        assertNull(HondaLiveDecoder.message(Elm327Response.Data(f), 0x2610))
        assertNull(HondaLiveDecoder.message(Elm327Response.Data(listOf("18DAF10E037F2231")), 0x2221))
    }

    @Test
    fun `values expire and the brake is hidden while moving`() {
        var now = 0L
        val poller = HondaLivePoller { now }
        poller.onResponse(0x2221, Elm327Response.Data(frames(0x2221, mapOf(13 to 0x10, 25 to 0x40))), stopped = true)
        poller.onResponse(0x2201, Elm327Response.Data(frames(0x2201, mapOf(26 to 120))), stopped = true)
        val s = poller.applyTo(VehicleSnapshot.EMPTY, stopped = true)
        assertEquals(GearPosition.DRIVE, s.gear)
        assertEquals(true, s.brakePressed)
        assertNull(poller.applyTo(s, stopped = false).brakePressed)
        assertEquals(emptyMap<HondaReading, Int>(), s.agedReadings)
        now = 8_000
        val aged = poller.applyTo(s, stopped = true)
        assertEquals(GearPosition.DRIVE, aged.gear)
        assertEquals(mapOf(HondaReading.GEAR to 8, HondaReading.TRANSMISSION_TEMP to 8), aged.agedReadings)
        now = 20_000
        val later = poller.applyTo(s, stopped = true)
        assertNull(later.gear)
        assertNull(later.brakePressed)
        assertEquals(80.0, later.transmissionTempC!!, 0.0)
        now = 70_000
        assertNull(poller.applyTo(s, stopped = true).transmissionTempC)
    }

    @Test
    fun `identifiers that keep failing rest and are asked again`() {
        var now = 0L
        val poller = HondaLivePoller { now }
        assertEquals(listOf(0x2221, 0x2201, 0x2221, 0x2610, 0x2221, 0x2613, 0x2221, 0x2610), List(8) { poller.nextDid() })
        repeat(5) { poller.onResponse(0x2201, Elm327Response.NoData, stopped = true) }
        assertFalse(0x2201 in List(8) { poller.nextDid() })
        listOf(0x2221, 0x2610, 0x2613).forEach { did -> repeat(5) { poller.onResponse(did, Elm327Response.NoData, stopped = true) } }
        assertNull(poller.nextDid())
        now = 30_000
        assertEquals(setOf(0x2221, 0x2201, 0x2610, 0x2613), List(8) { poller.nextDid() }.toSet())
        // Una respuesta buena borra la cuenta de fallas.
        repeat(4) { poller.onResponse(0x2221, Elm327Response.NoData, stopped = true) }
        poller.onResponse(0x2221, Elm327Response.Data(frames(0x2221, emptyMap())), stopped = true)
        repeat(4) { poller.onResponse(0x2221, Elm327Response.NoData, stopped = true) }
        assertTrue(0x2221 in List(2) { poller.nextDid() })
    }

    @Test
    fun `airbag code of the Civic is stored but not failing now`() {
        val r = HondaAirbag.parse(Elm327Response.Data(listOf("18DAF153075902FF80021308")))
        assertEquals(ModuleReadStatus.OK, r.status)
        val code = r.codes.single()
        assertEquals("B0002-13", code.displayCode)
        assertEquals(DtcKind.STORED, code.kind)
        assertEquals(DtcModule.AIRBAG, code.module)
        assertEquals(false, code.activeNow)
        assertTrue(DtcCatalog.describe(code.displayCode).fromCatalog)
    }

    @Test
    fun `airbag silence or cut answers are never reported as no codes`() {
        assertEquals(ModuleReadStatus.NO_RESPONSE, HondaAirbag.parse(Elm327Response.NoData).status)
        assertEquals(ModuleReadStatus.NO_RESPONSE, HondaAirbag.parse(Elm327Response.Data(listOf("18DAF153037F1911"))).status)
        val clean = HondaAirbag.parse(Elm327Response.Data(listOf("18DAF153035902FF")))
        assertEquals(ModuleReadStatus.OK, clean.status)
        assertTrue(clean.codes.isEmpty())
        // Dos códigos (11 bytes) y se pierde la segunda trama.
        val cut = HondaAirbag.parse(Elm327Response.Data(listOf("18DAF153100B5902FF800213")))
        assertEquals(ModuleReadStatus.INCOMPLETE, cut.status)
        assertTrue(cut.codes.isEmpty())
    }

    @Test
    fun `policy only opens the airbag module for reading its codes`() {
        listOf("1902FF", "ATSHDA53F1", "ATSH18DA53F1", "ATCRA18DAF153").forEach { assertTrue(it, ReadOnlyCommandPolicy.isAllowed(it)) }
        listOf("19", "1901FF", "1902", "1902FF00", "14FFFFFF", "1001", "3101", "ATFCSH18DA53F1", "ATSHDA54F1").forEach {
            assertFalse(it, ReadOnlyCommandPolicy.isAllowed(it))
        }
    }

    private fun hex(did: Int) = "22" + did.toString(16).uppercase()

    private fun civic29(extra: Map<String, String> = emptyMap()) = mapOf(
        "ATZ" to "ELM327 v2.1", "ATE0" to "OK", "ATL0" to "OK", "ATS0" to "OK", "ATH0" to "OK", "ATH1" to "OK",
        "ATAT1" to "OK", "ATSP0" to "OK", "ATDPN" to "A7", "0100" to "410000180000", "010C" to "410C0BB8", "010D" to "410D00",
        "ATRV" to "12.5V", "ATSP7" to "OK", "ATSH18DA0EF1" to "OK", "ATSHDA0EF1" to "OK", "ATCRA18DAF10E" to "OK", "ATCRA" to "OK", "ATSHDB33F1" to "OK",
        "ATSH18DA53F1" to "OK", "ATCRA18DAF153" to "OK", "1902FF" to "18DAF153075902FF80021308",
        "03" to "4300", "07" to "4700", "0A" to "4A00",
        hex(0x2221) to frames(0x2221, mapOf(13 to 0x80, 25 to 0x40)).joinToString("\r"),
        hex(0x2201) to frames(0x2201, mapOf(26 to 94)).joinToString("\r"),
        hex(0x2610) to frames(0x2610, mapOf(32 to 3), lost = setOf(1)).joinToString("\r"),
        hex(0x2613) to frames(0x2613, mapOf(15 to 0x02, 16 to 0xE5)).joinToString("\r"),
    ) + extra

    @Test
    fun `data source shows Honda data and reads airbag codes`() = runTest {
        val transport = FakeElm327Transport(civic29())
        val source = ObdVehicleDataSource(
            { transport }, backgroundScope, ObdPollingConfig(fastIntervalMs = 100, autoReconnect = false), clock = { testScheduler.currentTime },
        )
        source.start()
        advanceTimeBy(3_000)
        runCurrent()
        val s = source.snapshot.value
        assertEquals(GearPosition.PARK, s.gear)
        assertEquals(true, s.brakePressed)
        assertEquals(true, s.acOn)
        assertEquals(741.0, s.acPressureKpa!!, 0.0)
        assertEquals(54.0, s.transmissionTempC!!, 0.0)
        assertEquals(750.0, s.rpm!!, 0.0)

        val dtc = source.readTroubleCodes()
        assertEquals(ModuleReadStatus.OK, dtc.airbagStatus)
        assertEquals(listOf("B0002-13"), dtc.airbagCodes.map { it.displayCode })
        assertTrue(dtc.engineCodes.isEmpty())
        // Después de hablarle al módulo 53 todo vuelve al encabezado normal.
        val after = transport.sent.drop(transport.sent.indexOf("1902FF") + 1).take(3)
        assertEquals(listOf("ATH0", "ATCRA", "ATSHDB33F1"), after)
        source.stop()
    }

    private fun liveGear(extra: Map<String, String>): Pair<GearPosition?, List<String>> {
        var gear: GearPosition? = null
        val transport = FakeElm327Transport(civic29(extra))
        runTest {
            val source = ObdVehicleDataSource(
                { transport }, backgroundScope, ObdPollingConfig(fastIntervalMs = 100, autoReconnect = false), clock = { testScheduler.currentTime },
            )
            source.start()
            advanceTimeBy(12_000)
            runCurrent()
            gear = source.snapshot.value.gear
            source.stop()
        }
        return gear to transport.sent
    }

    @Test
    fun `good frames are used even if the adapter ends with a warning`() {
        val lever = frames(0x2221, mapOf(13 to 0x80, 25 to 0x40)).joinToString("\r")
        listOf("BUFFER FULL", "NO DATA", "<DATA ERROR", "?", "STOPPED").forEach { end ->
            assertEquals(end, GearPosition.PARK, liveGear(mapOf(hex(0x2221) to "$lever\r$end")).first)
        }
        // Una trama marcada como dañada no se usa.
        val f = frames(0x2221, mapOf(13 to 0x80))
        val damaged = Elm327ResponseParser.parse((f.take(2) + (f[2] + " <DATA ERROR") + f.drop(3)).joinToString("\r"), hex(0x2221))
        assertNull(HondaLiveDecoder.lever(HondaLiveDecoder.message(damaged, 0x2221)!!))
    }

    @Test
    fun `an adapter that only knows one header form still works`() {
        assertEquals(GearPosition.PARK, liveGear(mapOf("ATSHDA0EF1" to "?")).first)
        assertEquals(GearPosition.PARK, liveGear(mapOf("ATSH18DA0EF1" to "?")).first)
        val (gear, sent) = liveGear(mapOf("ATSHDB33F1" to "?", "ATSH18DB33F1" to "OK"))
        assertEquals(GearPosition.PARK, gear)
        assertTrue("ATSH18DB33F1" in sent)
    }

    @Test
    fun `airbag codes are read with the short header when the long one is rejected`() = runTest {
        val transport = FakeElm327Transport(civic29(mapOf("ATSH18DA53F1" to "?", "ATSHDA53F1" to "OK")))
        val source = ObdVehicleDataSource(
            { transport }, backgroundScope, ObdPollingConfig(fastIntervalMs = 100, autoReconnect = false), clock = { testScheduler.currentTime },
        )
        source.start()
        advanceTimeBy(3_000)
        runCurrent()
        val dtc = source.readTroubleCodes()
        assertEquals(ModuleReadStatus.OK, dtc.airbagStatus)
        assertEquals(1, dtc.airbagCodes.size)
        source.stop()
    }

    @Test
    fun `the protocol found automatically stays fixed`() {
        assertTrue("ATSP7" in liveGear(emptyMap()).second)
        val (gear, sent) = liveGear(mapOf("ATSP7" to "?"))
        assertEquals(GearPosition.PARK, gear)
        assertEquals(2, sent.count { it == "ATSP0" })
    }

    @Test
    fun `a car without Honda answers stays connected with everything unknown`() = runTest {
        val silent = listOf(0x2221, 0x2201, 0x2610, 0x2613).associate { hex(it) to "NO DATA" }
        val source = ObdVehicleDataSource(
            { FakeElm327Transport(civic29(silent)) }, backgroundScope,
            ObdPollingConfig(fastIntervalMs = 100, autoReconnect = false), clock = { testScheduler.currentTime },
        )
        source.start()
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue(source.connectionState.value.isConnected)
        assertNull(source.snapshot.value.gear)
        assertNull(source.snapshot.value.acOn)
        assertEquals(750.0, source.snapshot.value.rpm!!, 0.0)
        source.stop()
    }

    @Test
    fun `if automatic search fails the Civic protocol is tried directly`() = runTest {
        var searches = 0
        val inner = FakeElm327Transport(civic29(mapOf("ATSP7" to "OK", "ATDPN" to "7")))
        val transport = object : ObdTransport by inner {
            override suspend fun write(data: ByteArray) {
                val c = String(data, Charsets.US_ASCII).trim()
                // La primera búsqueda no encuentra el auto.
                inner.write(if (c == "0100" && searches++ == 0) "NODATA\r".toByteArray() else data)
            }
        }
        transport.open()
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        assertEquals(Elm327Protocol.ISO_15765_4_CAN_29_500, conn.initialize())
        assertTrue("ATSP7" in inner.sent)
    }
}
