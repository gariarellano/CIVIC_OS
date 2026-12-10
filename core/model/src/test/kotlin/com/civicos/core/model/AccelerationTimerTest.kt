package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccelerationTimerTest {
    @Test
    fun `mide de 0 a 100 con interpolacion`() {
        val timer = AccelerationTimer(100.0)
        timer.update(0.0, 0)
        timer.update(0.0, 500)
        // Arranca entre 500 y 1000 ms (punto medio = 750 ms); 10 km/h por cada 500 ms después.
        var t = 1_000L
        var v = 2.0
        while (timer.state !is AccelerationTimer.State.Finished) {
            timer.update(v, t)
            t += 500
            v += 10.0
        }
        val result = timer.state as AccelerationTimer.State.Finished
        // 92 km/h a 5.5 s y 102 km/h a 6.0 s: cruce en 5.9 s, menos el arranque (0.75 s).
        assertEquals(5_150L, result.elapsedMs)
        assertEquals(250L, result.uncertaintyMs)
    }

    @Test
    fun `requiere detenerse antes de medir`() {
        val timer = AccelerationTimer()
        timer.update(40.0, 0)
        assertEquals(AccelerationTimer.State.WaitingForStop, timer.state)
        timer.update(0.0, 1_000)
        assertEquals(AccelerationTimer.State.Ready, timer.state)
    }

    @Test
    fun `aborta si la velocidad baja`() {
        val timer = AccelerationTimer()
        timer.update(0.0, 0)
        timer.update(20.0, 500)
        timer.update(40.0, 1_000)
        timer.update(30.0, 1_500)
        assertTrue(timer.state is AccelerationTimer.State.Aborted)
        timer.update(0.0, 2_000)
        assertTrue("conserva el resultado hasta reiniciar", timer.state is AccelerationTimer.State.Aborted)
        timer.reset()
        timer.update(0.0, 2_500)
        assertEquals(AccelerationTimer.State.Ready, timer.state)
    }
}
