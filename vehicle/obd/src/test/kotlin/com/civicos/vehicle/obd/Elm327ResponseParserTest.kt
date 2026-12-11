package com.civicos.vehicle.obd

import com.civicos.core.model.DtcKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ResponseParserTest {

    private fun data(vararg lines: String) = Elm327Response.Data(lines.toList())

    @Test
    fun `cleans echo, searching and prompt`() {
        val r = Elm327ResponseParser.parse("010C\rSEARCHING...\r41 0C 1A F8\r\r>", "010C")
        assertEquals(data("41 0C 1A F8"), r)
    }

    @Test
    fun `NO DATA is reported as NoData`() {
        assertEquals(Elm327Response.NoData, Elm327ResponseParser.parse("NO DATA\r\r>", "015C"))
        assertEquals(Elm327Response.NoData, Elm327ResponseParser.parse("\r>", "015C"))
    }

    @Test
    fun `adapter errors are detected`() {
        assertEquals(Elm327ErrorType.UNKNOWN_COMMAND, (Elm327ResponseParser.parse("?\r>", "0A") as Elm327Response.Error).type)
        assertEquals(Elm327ErrorType.UNABLE_TO_CONNECT, (Elm327ResponseParser.parse("SEARCHING...\rUNABLE TO CONNECT\r>", "0100") as Elm327Response.Error).type)
        assertEquals(Elm327ErrorType.CAN_ERROR, (Elm327ResponseParser.parse("CAN ERROR\r>", "0100") as Elm327Response.Error).type)
        assertEquals(Elm327ErrorType.BUFFER_FULL, (Elm327ResponseParser.parse("BUFFER FULL\r>", "0100") as Elm327Response.Error).type)
        assertEquals(Elm327ErrorType.STOPPED, (Elm327ResponseParser.parse("STOPPED\r>", "0100") as Elm327Response.Error).type)
    }

    @Test
    fun `hex conversion with and without spaces`() {
        assertArrayEquals(intArrayOf(0x41, 0x0C, 0x1A, 0xF8), Elm327ResponseParser.hexToBytes("41 0C 1A F8"))
        assertArrayEquals(intArrayOf(0x41, 0x0C, 0x1A, 0xF8), Elm327ResponseParser.hexToBytes("410C1AF8"))
        assertNull(Elm327ResponseParser.hexToBytes("410C1AF"))
        assertNull(Elm327ResponseParser.hexToBytes("NO DATA"))
    }

    @Test
    fun `rpm 010C`() {
        assertEquals(1726.0, Elm327ResponseParser.decodePid(data("410C1AF8"), StandardPid.ENGINE_RPM)!!, 0.001)
    }

    @Test
    fun `speed 010D`() {
        assertEquals(88.0, Elm327ResponseParser.decodePid(data("41 0D 58"), StandardPid.VEHICLE_SPEED)!!, 0.001)
    }

    @Test
    fun `coolant 0105 and intake 010F and oil 015C`() {
        assertEquals(90.0, Elm327ResponseParser.decodePid(data("41 05 82"), StandardPid.COOLANT_TEMP)!!, 0.001)
        assertEquals(-40.0, Elm327ResponseParser.decodePid(data("41 0F 00"), StandardPid.INTAKE_AIR_TEMP)!!, 0.001)
        assertEquals(100.0, Elm327ResponseParser.decodePid(data("41 5C 8C"), StandardPid.ENGINE_OIL_TEMP)!!, 0.001)
        assertEquals(28.0, Elm327ResponseParser.decodePid(data("41 46 44"), StandardPid.AMBIENT_AIR_TEMP)!!, 0.001)
    }

    @Test
    fun `throttle, load and fuel level percentages`() {
        assertEquals(100.0, Elm327ResponseParser.decodePid(data("41 11 FF"), StandardPid.THROTTLE_POSITION)!!, 0.001)
        assertEquals(50.196, Elm327ResponseParser.decodePid(data("41 04 80"), StandardPid.ENGINE_LOAD)!!, 0.001)
        assertEquals(25.098, Elm327ResponseParser.decodePid(data("41 2F 40"), StandardPid.FUEL_LEVEL)!!, 0.001)
    }

    @Test
    fun `map, maf and module voltage`() {
        assertEquals(35.0, Elm327ResponseParser.decodePid(data("41 0B 23"), StandardPid.INTAKE_MANIFOLD_PRESSURE)!!, 0.001)
        assertEquals(2.75, Elm327ResponseParser.decodePid(data("41 10 01 13"), StandardPid.MAF_AIR_FLOW)!!, 0.001)
        assertEquals(14.2, Elm327ResponseParser.decodePid(data("41 42 37 78"), StandardPid.CONTROL_MODULE_VOLTAGE)!!, 0.001)
    }

    @Test
    fun `fuel trims 0106 and 0107`() {
        assertEquals(0.0, Elm327ResponseParser.decodePid(data("41 06 80"), StandardPid.SHORT_TERM_FUEL_TRIM_B1)!!, 0.001)
        assertEquals(-100.0, Elm327ResponseParser.decodePid(data("41 07 00"), StandardPid.LONG_TERM_FUEL_TRIM_B1)!!, 0.001)
        assertEquals(99.219, Elm327ResponseParser.decodePid(data("41 06 FF"), StandardPid.SHORT_TERM_FUEL_TRIM_B1)!!, 0.001)
    }

    @Test
    fun `truncated or mismatched responses are not invented`() {
        assertNull(Elm327ResponseParser.decodePid(data("41 0C 1A"), StandardPid.ENGINE_RPM))
        assertNull(Elm327ResponseParser.decodePid(data("41 0D 58"), StandardPid.ENGINE_RPM))
        assertNull(Elm327ResponseParser.decodePid(Elm327Response.NoData, StandardPid.ENGINE_RPM))
    }

    @Test
    fun `multiple ECUs answer - first valid response wins`() {
        assertEquals(88.0, Elm327ResponseParser.decodePid(data("41 0D 58", "41 0D 57"), StandardPid.VEHICLE_SPEED)!!, 0.001)
    }

    @Test
    fun `supported pids bitmask 0100`() {
        val pids = Elm327ResponseParser.parseSupportedPids(data("41 00 BE 1F A8 13"), 0x00)
        assertEquals(
            setOf(0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x13, 0x15, 0x1C, 0x1F, 0x20),
            pids,
        )
    }

    @Test
    fun `supported pids from second block 0120`() {
        val pids = Elm327ResponseParser.parseSupportedPids(data("41 20 80 01 00 01"), 0x20)
        assertEquals(setOf(0x21, 0x30, 0x40), pids)
    }

    @Test
    fun `monitor status 0101 reports MIL and count`() {
        val status = Elm327ResponseParser.parseMonitorStatus(data("41 01 83 07 65 04"))!!
        assertTrue(status.milOn)
        assertEquals(3, status.dtcCount)
    }

    @Test
    fun `adapter voltage ATRV`() {
        assertEquals(12.6, Elm327ResponseParser.parseAdapterVoltage(data("12.6V"))!!, 0.001)
        assertNull(Elm327ResponseParser.parseAdapterVoltage(data("?V?")))
    }

    @Test
    fun `dtc byte decoding`() {
        assertEquals("P0133", Elm327ResponseParser.decodeDtc(0x01, 0x33))
        assertEquals("C0300", Elm327ResponseParser.decodeDtc(0x43, 0x00))
        assertEquals("B1234", Elm327ResponseParser.decodeDtc(0x92, 0x34))
        assertEquals("U0100", Elm327ResponseParser.decodeDtc(0xC1, 0x00))
        assertEquals("P1A2F", Elm327ResponseParser.decodeDtc(0x1A, 0x2F))
        assertNull(Elm327ResponseParser.decodeDtc(0x00, 0x00))
    }

    @Test
    fun `stored dtcs on CAN single frame`() {
        val codes = Elm327ResponseParser.parseTroubleCodes(data("43 02 01 33 01 71"), DtcKind.STORED, isCan = true)
        assertEquals(listOf("P0133", "P0171"), codes.map { it.code })
        assertTrue(codes.all { it.kind == DtcKind.STORED })
    }

    @Test
    fun `no dtcs on CAN`() {
        assertTrue(Elm327ResponseParser.parseTroubleCodes(data("4300"), DtcKind.STORED, isCan = true).isEmpty())
    }

    @Test
    fun `stored dtcs on CAN multi frame`() {
        val response = data("00E", "0: 43 06 01 33 01 34", "1: 01 35 03 00 04 20", "2: C1 00 00 00 00 00")
        val codes = Elm327ResponseParser.parseTroubleCodes(response, DtcKind.STORED, isCan = true)
        assertEquals(listOf("P0133", "P0134", "P0135", "P0300", "P0420", "U0100"), codes.map { it.code })
    }

    @Test
    fun `pending and permanent dtc headers`() {
        assertEquals(listOf("P0455"), Elm327ResponseParser.parseTroubleCodes(data("47 01 04 55"), DtcKind.PENDING, true).map { it.code })
        assertEquals(listOf("P0420"), Elm327ResponseParser.parseTroubleCodes(data("4A 01 04 20"), DtcKind.PERMANENT, true).map { it.code })
    }

    @Test
    fun `stored dtcs on legacy ISO 9141 protocol`() {
        val codes = Elm327ResponseParser.parseTroubleCodes(
            data("43 01 33 00 00 00 00", "43 03 00 01 71 00 00"),
            DtcKind.STORED,
            isCan = false,
        )
        assertEquals(listOf("P0133", "P0300", "P0171"), codes.map { it.code })
    }

    @Test
    fun `protocol detection from ATDPN`() {
        assertEquals(Elm327Protocol.ISO_15765_4_CAN_11_500, Elm327Protocol.fromDpn("A6"))
        assertEquals(Elm327Protocol.ISO_9141_2, Elm327Protocol.fromDpn("3"))
        assertNull(Elm327Protocol.fromDpn("??"))
    }
}
