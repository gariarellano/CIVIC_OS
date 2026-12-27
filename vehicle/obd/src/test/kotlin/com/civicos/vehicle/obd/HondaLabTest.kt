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
        val alternator = HondaSignalCatalog.ALTERNATOR.signals.first { it.id == "generator" }
        val data = IntArray(24).also { it[23] = 255 }
        assertEquals(100.0, alternator.decode(data)!!, 1e-9)

        val afr = HondaSignalCatalog.AIR_FUEL.signals.single()
        val afrData = IntArray(10).also { it[8] = 0xFF; it[9] = 0xFF }
        assertEquals(29.4, afr.decode(afrData)!!, 1e-9)

        val atf = HondaSignalCatalog.TRANSMISSION_TEMP.signals.single()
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
        (EcuRoute.PCM_29.setupCommands + EcuRoute.TCM_29.setupCommands + EcuRoute.PCM_29.optionalSetupCommands +
            EcuRoute.TCM_29.optionalSetupCommands + listOf("ATCRA", "ATFCSM0", "ATST32", "ATH0")).forEach {
            assertTrue("$it debería permitirse", ReadOnlyCommandPolicy.isAllowed(it))
        }
        listOf("ATSHDA28F1", "ATSH18DA28F1", "ATSH10DA0EF1", "ATCP10", "ATCRA18DAF128", "ATSHDB33F2").forEach {
            assertFalse("$it debería bloquearse", ReadOnlyCommandPolicy.isAllowed(it))
        }
    }

    @Test
    fun `29 bit query sets route then restores the normal protocol`() = runTest {
        val transport = FakeElm327Transport(
            mapOf(
                "ATSP7" to "OK", "ATCP18" to "OK", "ATSHDA0EF1" to "OK", "ATCRA18DAF10E" to "OK", "ATH1" to "OK",
                "222660" to "62266001020304", "ATCRA" to "OK", "ATSP0" to "OK", "ATSH7DF" to "OK",
            ),
        )
        transport.open()
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        val response = conn.executeOnRoute(EcuRoute.PCM_29, "222660")
        val parsed = EnhancedResponseParser.parse(response, 0x2660)
        assertTrue(parsed is EnhancedReadResult.Value)
        // Los opcionales (control de flujo, tiempo) se mandan aunque el clon conteste "?".
        assertEquals(
            listOf(
                "ATSP7", "ATCP18", "ATSHDA0EF1", "ATCRA18DAF10E", "ATH1",
                "ATFCSH18DA0EF1", "ATFCSD300014", "ATFCSM1", "ATST96",
                "222660",
                "ATFCSM0", "ATST32", "ATH0", "ATCRA", "ATSP0", "ATSH7DF",
            ),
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
        assertEquals(listOf("ATH0", "ATCRA", "ATSHDB33F1"), transport.sent)
        assertTrue(ReadOnlyCommandPolicy.isAllowed("ATSHDB33F1"))
    }

    /** Escaneo real de un Civic 2013 por DA0E con ATH1 (OBDb Honda-Civic, CC BY-SA 4.0). */
    private val obdb2660 = listOf(
        "18DAF10E1039622660801FFF", "18DAF10E21F3F7F300000000", "18DAF10E2200000000000000",
        "18DAF10E2300000B111E0001", "18DAF10E2400040040408300", "18DAF10E250101B1000008E2",
        "18DAF10E26053C05A00003FA", "18DAF10E27C2003200080000", "18DAF10E28019E5555555555",
    )

    @Test
    fun `real 2013 scan decodes odometer and runtime like OBDb`() {
        val r = EnhancedResponseParser.parse(Elm327Response.Data(obdb2660), 0x2660)
        assertTrue(r is EnhancedReadResult.Value)
        val data = (r as EnhancedReadResult.Value).data
        assertEquals(54, data.size)
        val did = HondaSignalCatalog.ODOMETER_RUNTIME
        assertEquals(260_802.0, did.signals.first { it.id == "odometer" }.decode(data)!!, 0.0)
        assertEquals(50.0, did.signals.first { it.id == "runtime" }.decode(data)!!, 0.0)
    }

    @Test
    fun `real 2013 scans decode the other blocks like OBDb`() {
        fun decode(did: HondaDid, id: String, lines: List<String>): Double {
            val r = EnhancedResponseParser.parse(Elm327Response.Data(lines), did.did) as EnhancedReadResult.Value
            return did.signals.first { it.id == id }.decode(r.data)!!
        }
        val k = listOf(
            "18DAF10E10396226622F0030", "18DAF10E21017F8400000000", "18DAF10E227D89061A000000",
            "18DAF10E2300000000000000", "18DAF10E2401010000002828", "18DAF10E252800000000007F",
            "18DAF10E26004942014E0106", "18DAF10E271F000000000042", "18DAF10E2800005555555555",
        )
        assertEquals(0.98039, decode(HondaSignalCatalog.KNOCK, "knock", k), 1e-4)
        val ac = listOf(
            "18DAF10E1039622613FFE000", "18DAF10E210000F00086007F", "18DAF10E224EBE02ED28010D",
            "18DAF10E2300000000000000", "18DAF10E2400000000000000", "18DAF10E2500000000000000",
            "18DAF10E2600000000000000", "18DAF10E2700FF6100000000", "18DAF10E2800005555555555",
        )
        assertEquals(269.0, decode(HondaSignalCatalog.AC_PRESSURE, "ac_pressure", ac), 0.0)
        val mix = listOf(
            "18DAF10E103962266DFF0000", "18DAF10E21E50000705B132E", "18DAF10E2200D90000000000",
            "18DAF10E2300000000000000", "18DAF10E2400000000000011", "18DAF10E258588000071009A",
            "18DAF10E2600000000000000", "18DAF10E2700000000000000", "18DAF10E2800005555555555",
        )
        assertEquals(23.0, decode(HondaSignalCatalog.AIR_FUEL_MIX, "air_fuel_mix", mix), 0.0)
        val bat = listOf(
            "18DAF10E1027622240FFFFFC", "18DAF10E2100800000010000", "18DAF10E220000FFFF2868BB",
            "18DAF10E23B3326576FD0000", "18DAF10E2400000000000000", "18DAF10E2500000000005555",
        )
        assertEquals(65_535.0, decode(HondaSignalCatalog.BATTERY_DISTANCE, "battery_distance", bat), 0.0)
    }

    @Test
    fun `a lost frame is reported as incomplete instead of a short value`() {
        // Como en tu Civic: falta la trama 1 y las del final.
        val lines = listOf(obdb2660[0], obdb2660[2], obdb2660[3], obdb2660[4])
        val r = EnhancedResponseParser.parse(Elm327Response.Data(lines), 0x2660)
        assertTrue("fue $r", r is EnhancedReadResult.Incomplete)
        assertEquals(57, (r as EnhancedReadResult.Incomplete).expected)
        val a = IsoTpFrames.assemble(lines)!!
        assertEquals(listOf(1, 5, 6, 7, 8), a.missingFrames)
    }

    @Test
    fun `odometer definition needs more bytes than the 24 your Civic sends`() {
        val did = HondaSignalCatalog.ODOMETER_RUNTIME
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
