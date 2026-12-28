package com.telafacil.launcher.features.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MedicineScheduleHelperTest {

    private val today = "2026-12-23"

    @Test
    fun `prioritizes earliest overdue untaken medicine`() {
        val meds = listOf(
            Medicine("1", "Losartana", "1 comp", null, 8, 0, enabled = true, lastTakenDate = null),
            Medicine("2", "Metformina", "1 comp", null, 12, 0, enabled = true, lastTakenDate = null),
            Medicine("3", "Sinvastatina", "1 comp", null, 20, 0, enabled = true, lastTakenDate = null)
        )

        val next = MedicineScheduleHelper.findNextPendingMedicine(meds, today, currentHour = 13, currentMinute = 0)
        assertEquals("1", next?.id)
        assertTrue(MedicineScheduleHelper.isOverdue(next!!, 13, 0))
    }

    @Test
    fun `skips medicines already marked taken today and selects next upcoming`() {
        val meds = listOf(
            Medicine("1", "Losartana", "1 comp", null, 8, 0, enabled = true, lastTakenDate = today),
            Medicine("2", "Metformina", "1 comp", null, 14, 30, enabled = true, lastTakenDate = "2026-12-22"),
            Medicine("3", "Sinvastatina", "1 comp", null, 20, 0, enabled = true, lastTakenDate = null)
        )

        val next = MedicineScheduleHelper.findNextPendingMedicine(meds, today, currentHour = 10, currentMinute = 0)
        assertEquals("2", next?.id)
        assertFalse(MedicineScheduleHelper.isTakenToday(meds[1], today))
        assertTrue(MedicineScheduleHelper.isTakenToday(meds[0], today))
    }

    @Test
    fun `returns null when all enabled medicines are taken today`() {
        val meds = listOf(
            Medicine("1", "Losartana", "1 comp", null, 8, 0, enabled = true, lastTakenDate = today),
            Medicine("2", "Desativado", "1 comp", null, 10, 0, enabled = false, lastTakenDate = null)
        )

        assertNull(MedicineScheduleHelper.findNextPendingMedicine(meds, today, currentHour = 9, currentMinute = 0))
    }
}
