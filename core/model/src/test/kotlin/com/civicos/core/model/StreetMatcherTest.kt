package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreetMatcherTest {
    // Cruce en (19.0, -101.0). 0.0001° de latitud son unos 11 m.
    private val northSouth = StreetWay("Morelos", doubleArrayOf(18.998, 19.002), doubleArrayOf(-101.0, -101.0))
    private val eastWest = StreetWay("Hidalgo", doubleArrayOf(19.0, 19.0), doubleArrayOf(-101.002, -100.998))
    private val ways = listOf(northSouth, eastWest)

    @Test
    fun nearestStreetWins() {
        assertEquals("Morelos", StreetMatcher().match(ways, 19.001, -101.00005, null, 5.0)?.name)
    }

    @Test
    fun crossingStreetIsIgnoredWhileDrivingStraight() {
        // Justo en el cruce, un poco más cerca de Hidalgo pero yendo al norte o al sur.
        assertEquals("Morelos", StreetMatcher().match(ways, 19.0, -101.00005, 2.0, 5.0)?.name)
        assertEquals("Morelos", StreetMatcher().match(ways, 19.0, -101.00005, 181.0, 5.0)?.name)
        assertEquals("Hidalgo", StreetMatcher().match(ways, 19.00005, -101.0, 92.0, 5.0)?.name)
    }

    @Test
    fun turningChangesTheStreet() {
        val m = StreetMatcher()
        assertEquals("Morelos", m.match(ways, 18.9995, -101.0, 0.0, 5.0)?.name)
        assertEquals("Hidalgo", m.match(ways, 19.0, -100.9995, 90.0, 5.0)?.name)
    }

    @Test
    fun stoppedAtTheCornerKeepsTheStreet() {
        val m = StreetMatcher()
        m.match(ways, 18.9995, -101.0, 0.0, 5.0)
        assertEquals("Morelos", m.match(ways, 18.99998, -101.00003, null, 5.0)?.name)
    }

    @Test
    fun farFromEveryStreetIsNull() {
        assertNull(StreetMatcher().match(ways, 19.0015, -100.999, null, 5.0))
    }

    @Test
    fun cellContainsItsPoint() {
        val c = StreetCell.of(18.6347, -100.8936)
        assertEquals(true, 18.6347 in c.south..c.north && -100.8936 in c.west..c.east)
    }
}
