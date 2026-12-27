package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapMotionTest {
    @Test
    fun parkedKeepsTheLastHeading() {
        val h = HeadingTracker()
        assertEquals(90.0, h.update(19.0, -101.0, 0, 10.0, 90.0).bearingDeg!!, 0.0)
        // Semáforo: el GPS manda rumbos al azar y la posición baila un par de metros.
        val stopped = h.update(19.00006, -101.00004, 1_000, 0.2, 250.0)
        assertEquals(90.0, stopped.bearingDeg!!, 0.0)
        assertFalse(stopped.moving)
    }

    @Test
    fun headingComesFromPositionsWhenTheReceiverSendsNone() {
        val h = HeadingTracker()
        assertNull(h.update(19.0, -101.0, 0, null, null).bearingDeg)
        val m = h.update(19.0001, -101.0, 1_000, null, null)
        assertEquals(0.0, m.bearingDeg!!, 0.5)
        assertTrue(m.moving)
    }

    @Test
    fun exactZeroBearingIsNotTrusted() {
        val h = HeadingTracker()
        h.update(19.0, -101.0, 0, 10.0, 0.0)
        assertEquals(90.0, h.update(19.0, -100.9999, 1_000, 10.0, 0.0).bearingDeg!!, 0.5)
    }

    @Test
    fun turnTakesTheShortWay() {
        assertEquals(20.0, HeadingTracker.turn(350.0, 10.0), 1e-9)
        assertEquals(-20.0, HeadingTracker.turn(10.0, 350.0), 1e-9)
    }

    @Test
    fun whatIsAheadIsDrawnAboveTheCar() {
        // Yendo al este, un punto 100 m al este queda justo arriba del auto.
        val cam = MapCamera(0.0, 0.0, 90.0, 3f, 600f, 400f, 40f)
        val ahead = cam.ahead(100f, 0f)
        assertEquals(100f, ahead, 0.01f)
        assertEquals(600f, cam.screenX(cam.right(100f, 0f), ahead), 0.1f)
        assertTrue(cam.screenY(ahead) < 400f)
        // El sur queda a la derecha y nada pasa del horizonte.
        assertTrue(cam.right(0f, -50f) > 0f)
        assertTrue(cam.screenY(1e6f) >= 40f)
        assertEquals(400f, cam.screenY(0f), 0f)
    }
}
