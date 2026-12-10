package com.civicos.vehicle.obd

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancedDataTest {
    @Test
    fun `positive single frame response is decoded`() {
        val result = EnhancedResponseParser.parse(Elm327Response.Data(listOf("62220173")), 0x2201)
        result as EnhancedReadResult.Value
        assertEquals("73", result.hex)
        assertEquals(75.0, HondaEnhancedCatalog.ATF_TEMP.decode(result.data)!!, 1e-9)
    }

    @Test
    fun `negative response reports unsupported identifier`() {
        val result = EnhancedResponseParser.parse(Elm327Response.Data(listOf("7F2231")), 0x2201)
        assertEquals(EnhancedReadResult.Negative(0x31), result)
        assertEquals("Identificador no soportado", (result as EnhancedReadResult.Negative).description)
    }

    @Test
    fun `multi frame response is assembled`() {
        val lines = listOf("00A", "0:62221001020304", "1:05060700000000")
        val result = EnhancedResponseParser.parse(Elm327Response.Data(lines), 0x2210)
        result as EnhancedReadResult.Value
        assertEquals("01 02 03 04 05 06 07", result.hex)
    }

    @Test
    fun `no data is not a value`() {
        assertEquals(EnhancedReadResult.NoResponse, EnhancedResponseParser.parse(Elm327Response.NoData, 0x2201))
        assertTrue(EnhancedResponseParser.parse(Elm327Response.Data(listOf("4100BE3EA813")), 0x2201) is EnhancedReadResult.Failure)
    }

    @Test
    fun `header is restored after a targeted query`() = runTest {
        val transport = FakeElm327Transport(mapOf("ATSH7E0" to "OK", "222201" to "62220173", "ATSH7DF" to "OK"))
        transport.open()
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        val response = conn.executeWithHeader("7E0", "222201")
        assertEquals(Elm327Response.Data(listOf("62220173")), response)
        assertEquals(listOf("ATSH7E0", "222201", "ATSH7DF"), transport.sent)
    }

    @Test
    fun `header is restored even if the ecu does not answer`() = runTest {
        val transport = FakeElm327Transport(mapOf("ATSH7E0" to "OK", "222201" to "NO DATA", "ATSH7DF" to "OK"))
        transport.open()
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        assertEquals(Elm327Response.NoData, conn.executeWithHeader("7E0", "222201"))
        assertEquals("ATSH7DF", transport.sent.last())
    }
}
