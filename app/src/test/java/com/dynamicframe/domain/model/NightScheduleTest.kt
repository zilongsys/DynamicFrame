package com.dynamicframe.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightScheduleTest {

    private fun at(h: Int, m: Int = 0) = h * 60 + m

    @Test
    fun `desactivado nunca es noche`() {
        assertFalse(NightSchedule.isNight(false, 23, 7, at(2)))
    }

    @Test
    fun `horario que cruza medianoche`() {
        assertTrue(NightSchedule.isNight(true, 23, 7, at(23)))
        assertTrue(NightSchedule.isNight(true, 23, 7, at(0, 30)))
        assertTrue(NightSchedule.isNight(true, 23, 7, at(6, 59)))
        assertFalse(NightSchedule.isNight(true, 23, 7, at(7)))
        assertFalse(NightSchedule.isNight(true, 23, 7, at(22, 59)))
        assertFalse(NightSchedule.isNight(true, 23, 7, at(12)))
    }

    @Test
    fun `horario dentro del mismo dia`() {
        assertTrue(NightSchedule.isNight(true, 1, 6, at(3)))
        assertFalse(NightSchedule.isNight(true, 1, 6, at(6)))
        assertFalse(NightSchedule.isNight(true, 1, 6, at(0, 59)))
    }

    @Test
    fun `inicio igual a fin no activa`() {
        assertFalse(NightSchedule.isNight(true, 5, 5, at(5)))
    }

    @Test
    fun `reloj siempre dentro del margen seguro`() {
        for (m in 0 until NightSchedule.MINUTES_PER_DAY) {
            val (x, y) = NightSchedule.clockDrift(m)
            assertTrue(x in 0.15f..0.85f)
            assertTrue(y in 0.15f..0.85f)
        }
    }

    @Test
    fun `desplazamiento acotado y cero si se desactiva`() {
        assertEquals(0 to 0, NightSchedule.pixelShift(100, 0))
        for (m in 0 until NightSchedule.MINUTES_PER_DAY step 7) {
            val (dx, dy) = NightSchedule.pixelShift(m, 4)
            assertTrue(dx in -4..4 && dy in -4..4)
        }
    }
}
