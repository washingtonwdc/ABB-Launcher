package com.telafacil.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SosHoldHelperTest {

    @Test
    fun `clamps SOS hold duration strictly between 2 and 5 seconds`() {
        assertEquals(2, SosHoldHelper.clampHoldSeconds(0))
        assertEquals(2, SosHoldHelper.clampHoldSeconds(1))
        assertEquals(3, SosHoldHelper.clampHoldSeconds(3))
        assertEquals(5, SosHoldHelper.clampHoldSeconds(5))
        assertEquals(5, SosHoldHelper.clampHoldSeconds(12))
    }

    @Test
    fun `computes smooth bounded progress percentage`() {
        assertEquals(0, SosHoldHelper.calculateProgressPercent(0L, 3000L))
        assertEquals(50, SosHoldHelper.calculateProgressPercent(1500L, 3000L))
        assertEquals(100, SosHoldHelper.calculateProgressPercent(3000L, 3000L))
        assertEquals(100, SosHoldHelper.calculateProgressPercent(4500L, 3000L))
    }

    @Test
    fun `never dispatches real emergency call or SMS in test simulation mode`() {
        assertFalse(SosHoldHelper.shouldDispatchRealEmergency(isTestMode = true, validContactsCount = 3))
        assertFalse(SosHoldHelper.shouldDispatchRealEmergency(isTestMode = false, validContactsCount = 0))
        assertTrue(SosHoldHelper.shouldDispatchRealEmergency(isTestMode = false, validContactsCount = 1))
    }
}
