package com.civicos.vehicle.obd

import com.civicos.core.model.ConnectionState
import com.civicos.core.model.GearPosition
import com.civicos.core.model.ModuleReadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.ServerSocket
import java.net.Socket

/**
 * Prueba de punta a punta contra el emulador del Civic (tools/emulador-civic)
 * por TCP, igual que la app con un escáner WiFi. Si la PC no tiene Python 3
 * la prueba se salta.
 */
class CivicEmulatorIntegrationTest {

    private var process: Process? = null
    private var port = 0

    @Before
    fun startEmulator() = launchEmulator("--sin-perdidas")

    private fun launchEmulator(vararg extraArgs: String) {
        val script = findScript()
        val python = listOf("python3", "python").firstOrNull { works(it) }
        assumeTrue("Se necesita Python 3 y tools/emulador-civic para esta prueba", script != null && python != null)
        port = ServerSocket(0).use { it.localPort }
        process = ProcessBuilder(python, "-I", script!!.absolutePath, "--puerto", "$port", "--host", "127.0.0.1", "--sin-consola", "--latencia", "5", *extraArgs)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { Socket("127.0.0.1", port).close() }.isSuccess) return
            Thread.sleep(100)
        }
        error("El emulador no abrió el puerto $port")
    }

    @After
    fun stopEmulator() {
        process?.destroy()
    }

    @Test
    fun `connection detects 29 bit CAN and the 38 PIDs of the Civic`(): Unit = runBlocking {
        val transport = WifiTcpTransport("127.0.0.1", port).also { it.open() }
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        conn.initialize()
        val pids = conn.detectSupportedPids() - setOf(0x20, 0x40)
        conn.close()
        assertEquals(Elm327Protocol.ISO_15765_4_CAN_29_500, conn.protocol)
        assertEquals(38, pids.size)
        assertTrue(0x0C in pids && 0x0D in pids && 0x51 in pids)
    }

    @Test
    fun `old 7DF header gets NO DATA on the 29 bit bus and the default header recovers`(): Unit = runBlocking {
        val transport = WifiTcpTransport("127.0.0.1", port).also { it.open() }
        val conn = Elm327Connection(transport, ObdCommunicationLog())
        conn.initialize()
        assertTrue(conn.execute("010C") is Elm327Response.Data)
        // Lo que hacía la v0.10.0 después de una consulta del Laboratorio Honda.
        conn.execute("ATSH7DF")
        assertEquals(Elm327Response.NoData, conn.execute("010C"))
        conn.restoreDefaultHeader()
        assertTrue(conn.execute("010C") is Elm327Response.Data)
        conn.close()
    }

    @Test
    fun `speed test after a Honda lab query gets valid answers`(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val source = ObdVehicleDataSource(
            transportFactory = { WifiTcpTransport("127.0.0.1", port) },
            scope = scope,
            config = ObdPollingConfig(autoReconnect = false),
        )
        try {
            source.start()
            withTimeout(15_000) { source.connectionState.first { it is ConnectionState.Connected } }

            // Consulta Honda por la ruta de 29 bits (cambia protocolo, encabezado y filtro).
            val lab = source.readOnRoute(EcuRoute.PCM_29, 0x2241)
            assertEquals(EnhancedReadResult.Value(0x2241, intArrayOf(0x01, 0x00, 0x00)), lab)

            // Bloque largo (57 bytes, varias tramas ISO-TP con ATH1): el odómetro del escaneo de OBDb.
            val odo = source.readOnRoute(EcuRoute.PCM_29, 0x2660)
            assertTrue("Respuesta: $odo", odo is EnhancedReadResult.Value)
            val data = (odo as EnhancedReadResult.Value).data
            assertEquals(54, data.size)
            assertEquals(260_802.0, HondaSignalCatalog.ODOMETER_RUNTIME.signals.first { it.id == "odometer" }.decode(data)!!, 0.0)

            val result = source.benchmark(listOf("010C", "010D"), durationMs = 3_000)!!
            assertEquals(0, result.noData)
            assertEquals(0, result.errors + result.timeouts)
            assertTrue("Lecturas por segundo: ${result.validPerSecond}", result.validPerSecond > 5.0)

            // El sondeo normal también sigue recibiendo RPM.
            withTimeout(5_000) { source.snapshot.first { it.rpm != null && it.rpm!! > 500 } }
        } finally {
            source.stop()
            scope.cancel()
        }
    }

    /** Con las pérdidas del escáner real: 5 tramas como máximo y a veces sin la 21. */
    @Test
    fun `live Honda data and airbag code arrive through a lossy adapter`(): Unit = runBlocking {
        stopEmulator()
        launchEmulator("--escenario", "estacionado", "--palanca", "D3", "--aire")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val source = ObdVehicleDataSource(
            transportFactory = { WifiTcpTransport("127.0.0.1", port) },
            scope = scope,
            config = ObdPollingConfig(fastIntervalMs = 20, autoReconnect = false),
        )
        try {
            source.start()
            val s = withTimeout(40_000) {
                source.snapshot.first { it.gear != null && it.brakePressed != null && it.acOn != null && it.acPressureKpa != null && it.transmissionTempC != null && it.distanceSinceClearKm != null }
            }
            assertEquals(GearPosition.THIRD, s.gear)
            assertEquals(true, s.acOn)
            assertEquals(false, s.brakePressed)
            val codes = source.readTroubleCodes()
            assertEquals(ModuleReadStatus.OK, codes.airbagStatus)
            assertEquals("B0002-13", codes.airbagCodes.single().displayCode)
        } finally {
            source.stop()
            scope.cancel()
        }
    }

    private fun works(cmd: String): Boolean = runCatching {
        val p = ProcessBuilder(cmd, "--version").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor() == 0 && out.contains("Python 3")
    }.getOrDefault(false)

    private fun findScript(): File? {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, "tools/emulador-civic/civic_emulador.py")
            if (f.isFile) return f
            dir = dir.parentFile
        }
        return null
    }
}
