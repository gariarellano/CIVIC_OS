package com.civicos.vehicle.obd

import com.civicos.core.model.ClearCodesConfirmation
import com.civicos.core.model.DtcPriority
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreezeFrameAndClearTest {
    @Test
    fun `freeze frame values are decoded from mode 02`() {
        val rpm = Elm327ResponseParser.decodeFreezeFramePid(Elm327Response.Data(listOf("420C001AF8")), StandardPid.ENGINE_RPM)
        assertEquals(1726.0, rpm!!, 1e-9)
        val coolant = Elm327ResponseParser.decodeFreezeFramePid(Elm327Response.Data(listOf("42 05 00 7B")), StandardPid.COOLANT_TEMP)
        assertEquals(83.0, coolant!!, 1e-9)
        // Una respuesta del modo 01 no debe confundirse con la del modo 02.
        assertNull(Elm327ResponseParser.decodeFreezeFramePid(Elm327Response.Data(listOf("410C1AF8")), StandardPid.ENGINE_RPM))
    }

    @Test
    fun `freeze frame trigger code is decoded`() {
        assertEquals("P0133", Elm327ResponseParser.parseFreezeFrameDtc(Elm327Response.Data(listOf("4202000133"))))
        assertNull(Elm327ResponseParser.parseFreezeFrameDtc(Elm327Response.Data(listOf("4202000000"))))
    }

    @Test
    fun `mode 04 stays blocked for normal commands`() {
        assertFalse(ReadOnlyCommandPolicy.isAllowed("04"))
    }

    @Test(expected = ForbiddenCommandException::class)
    fun `execute refuses mode 04`() = runTest {
        val conn = Elm327Connection(FakeElm327Transport(mapOf("04" to "44")).also { it.open() }, ObdCommunicationLog())
        conn.execute("04")
    }

    @Test
    fun `clear codes requires confirmation path and detects acceptance`() = runTest {
        val transport = FakeElm327Transport(mapOf("04" to "44"))
        transport.open()
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        val response = conn.clearTroubleCodes(ClearCodesConfirmation(123L))
        assertEquals(listOf("04"), transport.sent)
        assertTrue(Elm327ResponseParser.isClearCodesAccepted(response))
        assertFalse(Elm327ResponseParser.isClearCodesAccepted(Elm327Response.Data(listOf("7F0422"))))
    }

    @Test
    fun `catalog explains known codes and groups unknown ones`() {
        val known = DtcCatalog.describe("p0420")
        assertTrue(known.fromCatalog)
        assertTrue(known.explanation.isNotBlank())
        val honda = DtcCatalog.describe("P1259")
        assertTrue(honda.hondaSpecific)
        val unknown = DtcCatalog.describe("P0999")
        assertFalse(unknown.fromCatalog)
        assertEquals("Transmisión", DtcCatalog.groupOf("P0999"))
        assertEquals(DtcPriority.CRITICAL, DtcCatalog.describe("P0217").priority)
        assertTrue(DtcCatalog.size >= 90)
    }
}
