package com.telafacil.launcher.features.health

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FallDetectorTest {

    @Test
    fun `triggers only after free-fall, impact, and stillness confirmation`() {
        val detector = FallDetector()

        // Normal gravity
        assertFalse(detector.onAccelerometerSample(0f, 9.8f, 0f, 1_000L))
        // Stage 1: Free-fall (< 3.5 m/s^2)
        assertFalse(detector.onAccelerometerSample(0.5f, 0.5f, 0.5f, 1_200L))
        // Stage 2: High impact (> 27.0 m/s^2)
        assertFalse(detector.onAccelerometerSample(20f, 25f, 10f, 1_500L))
        // Stage 3: Stillness before 2000ms elapses -> not yet
        assertFalse(detector.onAccelerometerSample(0f, 9.8f, 0f, 2_500L))
        // Stage 3: Stillness confirmed after 2000ms -> triggers!
        assertTrue(detector.onAccelerometerSample(0f, 9.8f, 0f, 3_600L))
    }

    @Test
    fun `ignores isolated impact without free-fall such as placing phone on table`() {
        val detector = FallDetector()

        assertFalse(detector.onAccelerometerSample(0f, 9.8f, 0f, 1_000L))
        assertFalse(detector.onAccelerometerSample(0f, 30f, 0f, 1_200L))
        assertFalse(detector.onAccelerometerSample(0f, 9.8f, 0f, 4_000L))
    }

    @Test
    fun `resumes monitoring automatically after cooldown period`() {
        val detector = FallDetector(cooldownMs = 10_000L)

        // First confirmed fall at t=3_600
        detector.onAccelerometerSample(0.2f, 0.2f, 0.2f, 1_000L)
        detector.onAccelerometerSample(0f, 30f, 0f, 1_500L)
        assertTrue(detector.onAccelerometerSample(0f, 9.8f, 0f, 3_600L))

        // During cooldown -> ignored
        detector.onAccelerometerSample(0.2f, 0.2f, 0.2f, 5_000L)
        detector.onAccelerometerSample(0f, 30f, 0f, 5_500L)
        assertFalse(detector.onAccelerometerSample(0f, 9.8f, 0f, 8_000L))

        // After cooldown (t >= 13_600) -> resumes and detects again
        detector.onAccelerometerSample(0.2f, 0.2f, 0.2f, 15_000L)
        detector.onAccelerometerSample(0f, 30f, 0f, 15_500L)
        assertTrue(detector.onAccelerometerSample(0f, 9.8f, 0f, 17_600L))
    }
}
