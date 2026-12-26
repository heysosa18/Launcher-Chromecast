package dev.heyner.tvhome.ui.home

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class ClockFormatTest {
    @Test
    fun formato24h() {
        assertEquals("00:00", formatClock(0, 0, is24Hour = true))
        assertEquals("09:05", formatClock(9, 5, is24Hour = true))
        assertEquals("12:08", formatClock(12, 8, is24Hour = true))
        assertEquals("23:59", formatClock(23, 59, is24Hour = true))
    }

    @Test
    fun formato12h() {
        assertEquals("12:00 a. m.", formatClock(0, 0, is24Hour = false))
        assertEquals("9:05 a. m.", formatClock(9, 5, is24Hour = false))
        assertEquals("12:08 p. m.", formatClock(12, 8, is24Hour = false))
        assertEquals("11:59 p. m.", formatClock(23, 59, is24Hour = false))
    }

    @Test
    fun formatoDeFecha() {
        assertEquals("Lunes 30", formatDate(Calendar.MONDAY, 30))
        assertEquals("Domingo 1", formatDate(Calendar.SUNDAY, 1))
        assertEquals("Sábado 31", formatDate(Calendar.SATURDAY, 31))
    }

    @Test
    fun msHastaElProximoMinuto() {
        assertEquals(60_000L, millisToNextMinute(120_000L))
        assertEquals(1L, millisToNextMinute(119_999L))
    }
}
