package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurboSimulatorTest {

    /** Corre la simulación a 30 Hz durante [ms] con entradas fijas. */
    private fun TurboSimulator.run(rpm: Double?, thr: Double?, fromMs: Long, ms: Long): List<TurboSimulator.Output> {
        val out = mutableListOf<TurboSimulator.Output>()
        var t = fromMs
        while (t < fromMs + ms) { out += update(rpm, thr, t); t += 33 }
        return out
    }

    @Test fun `sin RPM no hay turbo`() {
        val sim = TurboSimulator()
        val o = sim.run(null, null, 1_000, 2_000).last()
        assertFalse(o.active)
        assertEquals(0.0, o.boostPsi, 0.001)
        assertEquals(0.0, o.spool, 0.001)
    }

    @Test fun `en ralenti marca vacio y no silba`() {
        val sim = TurboSimulator()
        // Pedal cerrado ~15 % (absoluto) con el motor a 750 rpm; los datos cambian un poco.
        var t = 1_000L
        repeat(60) { i -> sim.update(750.0 + (i % 3), 15.0, t); t += 33 }
        val o = sim.output
        assertTrue(o.active)
        assertTrue("vacío esperado, fue ${o.boostPsi}", o.boostPsi < -7.0)
        assertEquals(0.0, o.spool, 0.001)
    }

    @Test fun `a fondo y altas RPM sube la presion con retraso`() {
        val sim = TurboSimulator(TurboSimulator.Config(maxBoostPsi = 9.0))
        sim.run(800.0, 15.0, 0, 500)
        // Primeros 150 ms: todavía no hay presión (turbo lag).
        var t = 500L
        val early = mutableListOf<TurboSimulator.Output>()
        repeat(5) { i -> early += sim.update(4_500.0 + i, 80.0, t); t += 33 }
        assertTrue("al inicio sigue bajo: ${early.last().boostPsi}", early.last().boostPsi < 3.0)
        repeat(90) { i -> sim.update(4_500.0 + (i % 5), 80.0, t); t += 33 }
        val o = sim.output
        assertTrue("debe llegar cerca de 9 psi: ${o.boostPsi}", o.boostPsi > 8.0)
        assertTrue(o.spool > 0.85)
    }

    @Test fun `bajas RPM con el pedal a fondo dan poca presion`() {
        val sim = TurboSimulator(TurboSimulator.Config(maxBoostPsi = 9.0))
        sim.run(800.0, 15.0, 0, 500)
        var t = 500L
        repeat(90) { i -> sim.update(1_500.0 + (i % 5), 80.0, t); t += 33 }
        assertTrue("a 1500 rpm no hay boost: ${sim.output.boostPsi}", sim.output.boostPsi < 0.5)
    }

    @Test fun `soltar el pedal con presion dispara un solo blow-off`() {
        val sim = TurboSimulator()
        sim.run(800.0, 15.0, 0, 500)
        var t = 500L
        repeat(90) { i -> sim.update(4_500.0 + (i % 5), 80.0, t); t += 33 }
        assertTrue(sim.output.boostPsi > 5.0)
        var blowOffs = 0
        repeat(40) { i -> if (sim.update(4_000.0 - i, 15.0, t).blowOff) blowOffs++; t += 33 }
        assertEquals(1, blowOffs)
        assertTrue("tras el blow-off ya no hay presión: ${sim.output.boostPsi}", sim.output.boostPsi < 0.0)
    }

    @Test fun `soltar el pedal sin presion no hace blow-off`() {
        val sim = TurboSimulator()
        sim.run(800.0, 15.0, 0, 500)
        var t = 500L
        repeat(30) { i -> sim.update(1_200.0 + i, 40.0, t); t += 33 }
        var blowOffs = 0
        repeat(30) { i -> if (sim.update(1_100.0 - i, 15.0, t).blowOff) blowOffs++; t += 33 }
        assertEquals(0, blowOffs)
    }

    @Test fun `datos viejos apagan el turbo`() {
        val sim = TurboSimulator()
        var t = 0L
        repeat(90) { i -> sim.update(4_500.0 + (i % 5), 80.0, t); t += 33 }
        assertTrue(sim.output.active)
        // El escáner dejó de mandar datos hace 2 s.
        val lastData = t
        repeat(70) { sim.update(4_504.0, 80.0, t, lastData); t += 33 }
        assertFalse(sim.output.active)
    }
}
