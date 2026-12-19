package com.civicos.vehicle.obd

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HondaLabTest {

    /** Respuesta sintética de 48 bytes para 22 2660 (no es una captura real). */
    private fun odometerFixture(): IntArray = IntArray(48).also {
        it[43] = 0x01; it[44] = 0xE2; it[45] = 0x40 // 123456 km
        it[46] = 0x00; it[47] = 0x78 // 120 s
    }

    @Test
    fun `odometer and runtime decode from OBDb bit offsets`() {
        val did = HondaSignalCatalog.ODOMETER_RUNTIME
        val data = odometerFixture()
        assertEquals(123_456.0, did.signals[0].decode(data)!!, 0.0)
        assertEquals(120.0, did.signals[1].decode(data)!!, 0.0)
    }

    @Test
    fun `short responses decode to null instead of inventing values`() {
        val short = IntArray(40)
        HondaSignalCatalog.ODOMETER_RUNTIME.signals.forEach { assertNull(it.decode(short)) }
    }

    @Test
    fun `scaled signals apply multiplier divisor and offset`() {
        val alternator = HondaSignalCatalog.ALTERNATOR.signals.single()
        val data = IntArray(24).also { it[23] = 255 }
        assertEquals(100.0, alternator.decode(data)!!, 1e-9)

        val afr = HondaSignalCatalog.AIR_FUEL.signals.single()
        val afrData = IntArray(10).also { it[8] = 0xFF; it[9] = 0xFF }
        assertEquals(29.4, afr.decode(afrData)!!, 1e-9)

        val atf = HondaSignalCatalog.ATF_EXPERIMENTAL.signals.single()
        val atfData = IntArray(27).also { it[26] = 120 }
        assertEquals(80.0, atf.decode(atfData)!!, 0.0)
    }

    @Test
    fun `misfire counters read big endian per cylinder`() {
        val data = IntArray(42).also { it[34] = 0x01; it[35] = 0x02; it[40] = 0x00; it[41] = 0x07 }
        val signals = HondaSignalCatalog.MISFIRES.signals
        assertEquals(258.0, signals.first { it.id == "mis_1" }.decode(data)!!, 0.0)
        assertEquals(7.0, signals.first { it.id == "mis_4" }.decode(data)!!, 0.0)
    }

    @Test
    fun `bit fields that are not byte aligned are extracted`() {
        val s = BitSignal("x", "x", "", startBit = 4, lengthBits = 8)
        assertEquals(0xAB.toLong(), s.raw(intArrayOf(0x0A, 0xB0)))
    }

    @Test
    fun `catalog ids are unique and documented ones have signals`() {
        val dids = HondaSignalCatalog.all.map { it.did }
        assertEquals(dids.size, dids.toSet().size)
        HondaSignalCatalog.all.filter { it.evidence == Evidence.MODEL_YEAR_SUPPORTED }.forEach { assertTrue(it.signals.isNotEmpty()) }
        HondaSignalCatalog.all.forEach { assertTrue(ReadOnlyCommandPolicy.isAllowed(it.command)) }
    }

    @Test
    fun `29 bit route commands are allowed and others stay blocked`() {
        (EcuRoute.PCM_29.setupCommands + EcuRoute.TCM_29.setupCommands + "ATCRA").forEach {
            assertTrue("$it debería permitirse", ReadOnlyCommandPolicy.isAllowed(it))
        }
        listOf("ATSHDA28F1", "ATSH18DA0EF1", "ATCP10", "ATCRA18DAF128", "ATSHDB33F2").forEach {
            assertFalse("$it debería bloquearse", ReadOnlyCommandPolicy.isAllowed(it))
        }
    }

    @Test
    fun `29 bit query sets route then restores the normal protocol`() = runTest {
        val transport = FakeElm327Transport(
            mapOf(
                "ATSP7" to "OK", "ATCP18" to "OK", "ATSHDA0EF1" to "OK", "ATCRA18DAF10E" to "OK",
                "222660" to "62266001020304", "ATCRA" to "OK", "ATSP0" to "OK", "ATSH7DF" to "OK",
            ),
        )
        transport.open()
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        val response = conn.executeOnRoute(EcuRoute.PCM_29, "222660")
        val parsed = EnhancedResponseParser.parse(response, 0x2660)
        assertTrue(parsed is EnhancedReadResult.Value)
        assertEquals(
            listOf("ATSP7", "ATCP18", "ATSHDA0EF1", "ATCRA18DAF10E", "222660", "ATCRA", "ATSP0", "ATSH7DF"),
            transport.sent,
        )
    }

    @Test
    fun `29 bit route stops if the adapter rejects a setup command`() = runTest {
        val transport = FakeElm327Transport(mapOf("ATSP7" to "OK", "ATCRA" to "OK", "ATSP0" to "OK", "ATSH7DF" to "OK"))
        transport.open()
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        val response = conn.executeOnRoute(EcuRoute.PCM_29, "222660")
        assertTrue(response is Elm327Response.Error)
        assertFalse("222660" in transport.sent)
        assertEquals(listOf("ATCRA", "ATSP0", "ATSH7DF"), transport.sent.takeLast(3))
    }

    /** Conexión ya inicializada en un auto que contesta en CAN de 29 bits (como el Civic real). */
    private suspend fun connected29Bit(extra: Map<String, String>): Pair<FakeElm327Transport, Elm327Connection> {
        val transport = FakeElm327Transport(
            mapOf(
                "ATZ" to "ELM327 v2.1", "ATE0" to "OK", "ATL0" to "OK", "ATS0" to "OK", "ATH0" to "OK",
                "ATAT1" to "OK", "ATSP0" to "OK", "0100" to "4100BE3FA813", "ATDPN" to "A7",
            ) + extra,
        )
        transport.open()
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        conn.initialize()
        transport.sent.clear()
        return transport to conn
    }

    @Test
    fun `on a 29 bit bus the route restores the 29 bit functional header`() = runTest {
        val (transport, conn) = connected29Bit(
            mapOf(
                "ATSP7" to "OK", "ATCP18" to "OK", "ATSHDA0EF1" to "OK", "ATCRA18DAF10E" to "OK",
                "222660" to "62266001020304", "ATCRA" to "OK", "ATSHDB33F1" to "OK",
            ),
        )
        assertTrue(conn.is29BitBus)
        conn.executeOnRoute(EcuRoute.PCM_29, "222660")
        assertEquals(listOf("ATCRA", "ATSP7", "ATSHDB33F1"), transport.sent.takeLast(3))
        assertFalse("ATSH7DF" in transport.sent)
    }

    @Test
    fun `on a 29 bit bus an 11 bit header is never sent`() = runTest {
        val (transport, conn) = connected29Bit(emptyMap())
        val response = conn.executeWithHeader("7E0", "222201")
        assertEquals(Elm327Response.NoData, response)
        assertTrue(transport.sent.isEmpty())
    }

    @Test
    fun `restore default header uses the bus type`() = runTest {
        val (transport, conn) = connected29Bit(mapOf("ATCRA" to "OK", "ATSHDB33F1" to "OK"))
        conn.restoreDefaultHeader()
        assertEquals(listOf("ATCRA", "ATSHDB33F1"), transport.sent)
        assertTrue(ReadOnlyCommandPolicy.isAllowed("ATSHDB33F1"))
    }

    @Test
    fun `odometer definition needs more bytes than the 24 your Civic sends`() {
        val did = HondaSignalCatalog.all.first { it.did == 0x2660 }
        assertEquals(48, did.bytesNeeded)
        // Respuesta real de tu Civic (video del 19 de diciembre): 24 bytes de datos.
        val real = "801FFF00000000000000000000491E020100040040008300".chunked(2).map { it.toInt(16) }.toIntArray()
        assertEquals(24, real.size)
        assertTrue(did.bytesNeeded > real.size)
    }

    @Test
    fun `benchmark stats compute rate and percentiles`() {
        val r = BenchmarkResult.from(10_000, listOf(40L, 50L, 60L, 70L, 200L), requests = 8, noData = 1, errors = 1, timeouts = 1)
        assertEquals(0.5, r.validPerSecond, 1e-9)
        assertEquals(60L, r.latencyP50Ms)
        assertEquals(70L, r.latencyP95Ms)
        assertEquals(37.5, r.errorRatePercent, 1e-9)
    }

    @Test
    fun `pid names cover inventory`() {
        assertEquals("RPM", SaePidNames.name(0x0C))
        assertEquals("Mapa de PIDs soportados", SaePidNames.name(0x20))
        assertEquals("PID 01 99", SaePidNames.name(0x99))
    }
}
