package com.civicos.vehicle.obd

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadOnlyCommandPolicyTest {
    @Test
    fun `read commands are allowed`() {
        listOf("010C", "0100", "03", "07", "0A", "0902", "ATZ", "ATE0", "ATSP0", "ATRV", "ATDPN", "ATST32").forEach {
            assertTrue("$it debería permitirse", ReadOnlyCommandPolicy.isAllowed(it))
        }
    }

    @Test
    fun `clear codes and write services are blocked`() {
        listOf("04", "0400", "08", "2E1234FF", "2F", "31", "3B", "1003", "27", "ATMA", "ATPP", "", "HELLO").forEach {
            assertFalse("$it debería bloquearse", ReadOnlyCommandPolicy.isAllowed(it))
        }
    }

    @Test
    fun `only single-identifier read by identifier and diagnostic headers are allowed`() {
        listOf("222201", "22 26 15", "ATSH7E0", "ATSH7DF", "ATSH7E7").forEach {
            assertTrue("$it debería permitirse", ReadOnlyCommandPolicy.isAllowed(it))
        }
        // 22 con dos identificadores o incompleto, encabezados fuera del rango de diagnóstico.
        listOf("22", "2222", "2222012202", "ATSH7E8", "ATSH720", "ATSH18DA10F1", "ATCRA7E8").forEach {
            assertFalse("$it debería bloquearse", ReadOnlyCommandPolicy.isAllowed(it))
        }
    }

    @Test(expected = ForbiddenCommandException::class)
    fun `requireAllowed throws on mode 04`() {
        ReadOnlyCommandPolicy.requireAllowed("04")
    }
}
