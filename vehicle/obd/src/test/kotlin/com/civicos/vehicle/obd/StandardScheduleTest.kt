package com.civicos.vehicle.obd

import com.civicos.vehicle.obd.StandardSchedule.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StandardScheduleTest {
    private var now = 0L
    private val all = StandardPid.entries.map { it.pidNumber }.toSet() + 0x01

    private fun StandardSchedule.ask(answered: Boolean = true): Item? = next()?.also { onAsked(it, now, answered) }

    /** Turnos de [turnMs]; regresa cuándo se pidió cada dato. */
    private fun run(schedule: StandardSchedule, turnMs: Long, untilMs: Long): Map<Item, List<Long>> {
        val asked = mutableMapOf<Item, MutableList<Long>>()
        while (now < untilMs) {
            schedule.ask()?.let { asked.getOrPut(it) { mutableListOf() } += now }
            now += turnMs
        }
        return asked
    }

    private fun List<Long>.averageGap() = zipWithNext { a, b -> b - a }.average()

    @Test
    fun `everything is known soon after connecting`() {
        val schedule = StandardSchedule({ now }, all)
        assertEquals(Item.SPEED, schedule.next())
        assertEquals(Item.entries.toSet(), run(schedule, 300, 15_000).keys)
    }

    @Test
    fun `a fast scanner gets the chosen frequencies and gives the free turns to the rpm`() {
        val asked = run(StandardSchedule({ now }, all), 50, 600_000)
        for ((item, times) in asked) assertEquals("$item", item.everyMs.toDouble(), times.averageGap(), item.everyMs * 0.1 + 100)
        assertTrue(asked.values.sumOf { it.size } < 600_000 / 50 / 2)
    }

    @Test
    fun `a slow scanner keeps the speed close and starves nobody`() {
        val asked = run(StandardSchedule({ now }, all), 400, 600_000)
        assertTrue(asked.getValue(Item.SPEED).averageGap() < 1_000)
        for ((item, times) in asked) assertTrue("$item", times.size > 2 && times.averageGap() < item.everyMs * 4)
    }

    @Test
    fun `a lost slow answer is asked again soon`() {
        val schedule = StandardSchedule({ now }, setOf(StandardPid.FUEL_LEVEL.pidNumber))
        assertEquals(Item.FUEL, schedule.ask(answered = false))
        assertEquals(Item.ADAPTER_VOLTAGE, schedule.ask())
        assertNull(schedule.next())
        now = 5_000
        assertEquals(Item.FUEL, schedule.ask())
        now = 64_000
        assertFalse(schedule.next() == Item.FUEL)
    }

    @Test
    fun `unsupported data is never asked`() {
        val asked = run(StandardSchedule({ now }, setOf(0x0D)), 300, 120_000)
        assertEquals(setOf(Item.SPEED, Item.ADAPTER_VOLTAGE), asked.keys)
    }
}
