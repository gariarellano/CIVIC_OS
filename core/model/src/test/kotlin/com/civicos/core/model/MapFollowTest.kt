package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapFollowTest {
    @Test
    fun zoomGetsFartherWithSpeed() {
        assertEquals(MapFollow.DEFAULT_ZOOM, MapFollow.zoomForSpeed(null), 0.0)
        assertEquals(17.5, MapFollow.zoomForSpeed(10.0), 0.0)
        assertEquals(17.0, MapFollow.zoomForSpeed(45.0), 0.0)
        assertEquals(16.0, MapFollow.zoomForSpeed(80.0), 0.0)
        assertEquals(15.0, MapFollow.zoomForSpeed(110.0), 0.0)
    }

    @Test
    fun smallZoomChangesAreIgnored() {
        assertFalse(MapFollow.shouldChangeZoom(17.0, 17.2))
        assertTrue(MapFollow.shouldChangeZoom(17.0, 16.0))
    }

    @Test
    fun bearingPointsToCardinalDirections() {
        assertEquals(0.0, MapFollow.bearingDegrees(18.0, -100.0, 18.01, -100.0), 0.5)
        assertEquals(90.0, MapFollow.bearingDegrees(18.0, -100.0, 18.0, -99.99), 0.5)
        assertEquals(180.0, MapFollow.bearingDegrees(18.01, -100.0, 18.0, -100.0), 0.5)
        assertEquals(270.0, MapFollow.bearingDegrees(18.0, -100.0, 18.0, -100.01), 0.5)
    }

    @Test
    fun distanceIsAboutOneKmPerHundredthDegreeLatitude() {
        assertEquals(1112.0, MapFollow.distanceMeters(18.0, -100.0, 18.01, -100.0), 5.0)
    }

    @Test
    fun speedFallsBackToPositionsWhenGpsSendsNoneOrZero() {
        assertEquals(16.0, MapFollow.effectiveSpeed(null, 16.0)!!, 0.0)
        assertEquals(16.0, MapFollow.effectiveSpeed(0.0, 16.0)!!, 0.0)
        assertEquals(12.0, MapFollow.effectiveSpeed(12.0, 16.0)!!, 0.0)
        assertEquals(0.0, MapFollow.effectiveSpeed(0.0, 0.3)!!, 0.0)
        assertEquals(null, MapFollow.effectiveSpeed(null, null))
    }
}
