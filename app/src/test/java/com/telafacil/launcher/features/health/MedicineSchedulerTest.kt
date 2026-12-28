package com.telafacil.launcher.features.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

class MedicineSchedulerTest {

    @Test
    fun `schedules future time today within 24 hours`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val delay = MedicineScheduler.calculateNextDelayMillis(10, 30, now)
        assertEquals(TimeUnit.MINUTES.toMillis(150), delay)
    }

    @Test
    fun `rolls past time over to the following day`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val delay = MedicineScheduler.calculateNextDelayMillis(8, 0, now)
        assertEquals(TimeUnit.HOURS.toMillis(18), delay)
    }

    @Test
    fun `handles corrupted medicines JSON safely`() {
        assertTrue(MedicineRepository.parseMedicinesJson(null).isEmpty())
        assertTrue(MedicineRepository.parseMedicinesJson("{bad json").isEmpty())
        val valid = MedicineRepository.parseMedicinesJson(
            """[{"id":"1","name":"Losartana","dosage":"1 comp","timeHour":8,"timeMinute":0,"enabled":true}]"""
        )
        assertEquals(1, valid.size)
        assertEquals("Losartana", valid[0].name)
    }
}
