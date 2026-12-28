package com.telafacil.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TouchGuardTest {

    @Before
    fun setUp() {
        TouchGuard.reset()
    }

    @Test
    fun `blocks accidental tremor double-taps within debounce window`() {
        val interval = TouchGuard.intervalFor(tremorGuardEnabled = true)
        assertEquals(TouchGuard.TREMOR_DEBOUNCE_MS, interval)

        assertTrue(TouchGuard.shouldAcceptClick("grid_sos", 1_000L, interval))
        assertFalse(TouchGuard.shouldAcceptClick("grid_sos", 1_200L, interval))
        assertFalse(TouchGuard.shouldAcceptClick("grid_sos", 1_649L, interval))
        assertTrue(TouchGuard.shouldAcceptClick("grid_sos", 1_650L, interval))
    }

    @Test
    fun `allows tapping distinct buttons sequentially without blocking`() {
        val interval = TouchGuard.TREMOR_DEBOUNCE_MS
        assertTrue(TouchGuard.shouldAcceptClick("dial_1", 1_000L, interval))
        assertTrue(TouchGuard.shouldAcceptClick("dial_2", 1_100L, interval))
    }

    @Test
    fun `uses shorter debounce interval on dialpad keys`() {
        assertEquals(TouchGuard.DIALPAD_TREMOR_DEBOUNCE_MS, TouchGuard.intervalFor(tremorGuardEnabled = true, isDialpad = true))
        assertTrue(TouchGuard.intervalFor(tremorGuardEnabled = false, isDialpad = true) < TouchGuard.DIALPAD_TREMOR_DEBOUNCE_MS)
    }
}
