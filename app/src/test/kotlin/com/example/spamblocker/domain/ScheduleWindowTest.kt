package com.example.spamblocker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleWindowTest {

    @Test
    fun daytimeWindow_matchesStartInclusiveEndExclusive() {
        val window = ScheduleWindow(enabled = true, startHour = 7, endHour = 19)
        assertFalse(window.isActiveAt(6))
        assertTrue(window.isActiveAt(7))
        assertTrue(window.isActiveAt(12))
        assertTrue(window.isActiveAt(18))
        assertFalse(window.isActiveAt(19))
        assertFalse(window.isActiveAt(23))
    }

    @Test
    fun overnightWindow_wrapsAcrossMidnight() {
        val window = ScheduleWindow(enabled = true, startHour = 22, endHour = 6)
        assertFalse(window.isActiveAt(21))
        assertTrue(window.isActiveAt(22))
        assertTrue(window.isActiveAt(0))
        assertTrue(window.isActiveAt(5))
        assertFalse(window.isActiveAt(6))
        assertFalse(window.isActiveAt(14))
    }

    @Test
    fun equalStartAndEnd_isAlwaysActive() {
        val window = ScheduleWindow(enabled = true, startHour = 8, endHour = 8)
        assertTrue(window.isActiveAt(0))
        assertTrue(window.isActiveAt(8))
        assertTrue(window.isActiveAt(23))
    }

    @Test
    fun clampHour_boundsOutOfRangeValues() {
        assertEquals(0, ScheduleWindow.clampHour(-5))
        assertEquals(23, ScheduleWindow.clampHour(99))
        assertEquals(15, ScheduleWindow.clampHour(15))
    }
}
