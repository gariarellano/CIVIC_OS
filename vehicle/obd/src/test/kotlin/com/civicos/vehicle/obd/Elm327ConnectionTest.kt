package com.civicos.vehicle.obd

import com.civicos.core.model.ConnectionState
import com.civicos.core.model.DataSourceType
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
class Elm327ConnectionTest {

    private val civicResponses = mapOf(
        "ATZ" to "ELM327 v1.5",
        "ATE0" to "OK", "ATL0" to "OK", "ATS0" to "OK", "ATH0" to "OK", "ATAT1" to "OK", "ATSP0" to "OK",
        // Soporta 01, 04, 05, 0C, 0D, 0F, 11 y el bloque 0x20.
        "0100" to "SEARCHING...\r4100" + "98" + "1A" + "80" + "01",
        "0120" to "4120" + "00020000",
        "0140" to "NO DATA",
        "ATDPN" to "A6",
        "0101" to "4101" + "81076504",
        "010C" to "410C0BB8",
        "010D" to "410D32",
        "0104" to "410440",
        "0105" to "41057E",
        "010F" to "410F46",
        "0111" to "411133",
        "012F" to "412F80",
        "ATRV" to "14.1V",
        "03" to "43010133",
        "07" to "4300",
        "0A" to "?",
    )

    @Test
    fun `initialization detects CAN protocol and supported pids`() = runTest {
        val log = ObdCommunicationLog()
        val conn = Elm327Connection(FakeElm327Transport(civicResponses).also { it.open() }, log) { 0L }
        val protocol = conn.initialize()
        assertEquals(Elm327Protocol.ISO_15765_4_CAN_11_500, protocol)
        assertEquals("ELM327 V1.5", conn.adapterVersion)
        val pids = conn.detectSupportedPids()
        assertTrue(0x0C in pids && 0x0D in pids && 0x05 in pids && 0x2F in pids)
        assertFalse(0x42 in pids)
        assertTrue(log.entries.value.isNotEmpty())
    }

    @Test
    fun `timeouts are reported instead of hanging`() = runTest {
        val transport = FakeElm327Transport(civicResponses, silentCommands = setOf("010C")).also { it.open() }
        val conn = Elm327Connection(transport, ObdCommunicationLog()) { 0L }
        val response = conn.execute("010C", timeoutMs = 500)
        assertTrue(response is Elm327Response.Timeout)
    }

    @Test(expected = ForbiddenCommandException::class)
    fun `connection refuses to send clear-codes command`() = runTest {
        val transport = FakeElm327Transport(mapOf("04" to "44")).also { it.open() }
        try {
            Elm327Connection(transport, ObdCommunicationLog()) { 0L }.execute("04")
        } finally {
            assertTrue(transport.sent.isEmpty())
        }
    }

    @Test
    fun `data source polls only supported pids and reads dtcs`() = runTest {
        var now = 1_000L
        val source = ObdVehicleDataSource(
            transportFactory = { FakeElm327Transport(civicResponses) },
            scope = backgroundScope,
            config = ObdPollingConfig(fastIntervalMs = 100, slowEveryNCycles = 1, autoReconnect = false),
            clock = { now },
        )
        source.start()
        advanceTimeBy(2_000)
        runCurrent()

        assertTrue(source.connectionState.value is ConnectionState.Connected)
        val s = source.snapshot.value
        assertEquals(DataSourceType.OBD_BLUETOOTH, s.source)
        assertEquals(750.0, s.rpm!!, 0.01)
        assertEquals(50.0, s.speedKmh!!, 0.01)
        assertEquals(86.0, s.coolantTempC!!, 0.01)
        assertEquals(14.1, s.adapterVoltage!!, 0.01)
        assertEquals(true, s.checkEngineOn)
        assertEquals(true, s.engineRunning)
        // 0142 no está soportado: jamás se consulta ni se inventa.
        assertNull(s.controlModuleVoltage)
        assertNull(s.oilTempC)

        val dtcs = source.readTroubleCodes()
        assertEquals(listOf("P0133"), dtcs.codes.map { it.code })
        assertEquals(setOf(com.civicos.core.model.DtcKind.PERMANENT), dtcs.unsupportedKinds)
        source.stop()
    }

    @Test
    fun `lost adapter ends in failed state without crashing`() = runTest {
        val source = ObdVehicleDataSource(
            transportFactory = { FakeElm327Transport(civicResponses, silentCommands = setOf("ATZ")) },
            scope = backgroundScope,
            config = ObdPollingConfig(autoReconnect = false),
            clock = { 0L },
        )
        source.start()
        advanceTimeBy(10_000)
        runCurrent()
        assertTrue(source.connectionState.value is ConnectionState.Failed)
    }
}
