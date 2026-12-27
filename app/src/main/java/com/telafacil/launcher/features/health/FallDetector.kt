package com.telafacil.launcher.features.health

import kotlin.math.sqrt

/**
 * Multi-stage fall detector:
 * 1) Free-fall phase (acceleration magnitude drops below [FREE_FALL_THRESHOLD])
 * 2) High-G impact phase (magnitude exceeds [IMPACT_THRESHOLD] within [IMPACT_WINDOW_MS])
 * 3) Post-impact stillness confirmation ([STILLNESS_DURATION_MS] near 1g)
 *
 * Includes a [COOLDOWN_MS] window after triggering so monitoring resumes automatically.
 */
class FallDetector(
    private val freeFallThreshold: Double = FREE_FALL_THRESHOLD,
    private val impactThreshold: Double = IMPACT_THRESHOLD,
    private val impactWindowMs: Long = IMPACT_WINDOW_MS,
    private val stillnessDurationMs: Long = STILLNESS_DURATION_MS,
    private val cooldownMs: Long = COOLDOWN_MS
) {
    companion object {
        const val FREE_FALL_THRESHOLD = 3.5       // m/s^2 (~0.35g)
        const val IMPACT_THRESHOLD = 27.0         // m/s^2 (~2.75g)
        const val STILLNESS_MIN = 6.5             // m/s^2 (~0.66g)
        const val STILLNESS_MAX = 13.0            // m/s^2 (~1.32g)
        const val IMPACT_WINDOW_MS = 1_500L
        const val STILLNESS_DURATION_MS = 2_000L
        const val COOLDOWN_MS = 30_000L
    }

    private enum class State {
        MONITORING,
        FREE_FALL_DETECTED,
        IMPACT_DETECTED
    }

    private var state = State.MONITORING
    private var freeFallTimestampMs = 0L
    private var impactTimestampMs = 0L
    private var lastTriggerTimestampMs = Long.MIN_VALUE

    /**
     * Feeds a new 3-axis accelerometer reading (in m/s^2) at [timestampMs].
     * Returns true when a confirmed fall event triggers.
     */
    fun onAccelerometerSample(x: Float, y: Float, z: Float, timestampMs: Long): Boolean {
        if (lastTriggerTimestampMs != Long.MIN_VALUE &&
            timestampMs - lastTriggerTimestampMs < cooldownMs
        ) {
            return false
        }

        val magnitude = sqrt((x * x + y * y + z * z).toDouble())

        when (state) {
            State.MONITORING -> {
                if (magnitude < freeFallThreshold) {
                    state = State.FREE_FALL_DETECTED
                    freeFallTimestampMs = timestampMs
                }
            }

            State.FREE_FALL_DETECTED -> {
                val elapsed = timestampMs - freeFallTimestampMs
                if (elapsed > impactWindowMs) {
                    state = State.MONITORING
                } else if (magnitude > impactThreshold) {
                    state = State.IMPACT_DETECTED
                    impactTimestampMs = timestampMs
                }
            }

            State.IMPACT_DETECTED -> {
                val elapsed = timestampMs - impactTimestampMs
                if (magnitude > impactThreshold) {
                    // Bounce/secondary impact; reset stillness timer
                    impactTimestampMs = timestampMs
                    return false
                }
                if (elapsed >= stillnessDurationMs) {
                    if (magnitude in STILLNESS_MIN..STILLNESS_MAX) {
                        state = State.MONITORING
                        lastTriggerTimestampMs = timestampMs
                        return true
                    } else {
                        // Significant movement resumed -> likely picked up or false alarm
                        state = State.MONITORING
                    }
                }
            }
        }
        return false
    }

    fun reset() {
        state = State.MONITORING
        freeFallTimestampMs = 0L
        impactTimestampMs = 0L
        lastTriggerTimestampMs = Long.MIN_VALUE
    }
}
