package com.telafacil.launcher.utils

/**
 * Pure helper for press-and-hold SOS timing and simulation safety guarantees.
 */
object SosHoldHelper {

    const val MIN_SECONDS = 2
    const val MAX_SECONDS = 5
    const val DEFAULT_SECONDS = 3

    fun clampHoldSeconds(seconds: Int): Int = seconds.coerceIn(MIN_SECONDS, MAX_SECONDS)

    fun holdDurationMs(seconds: Int): Long = clampHoldSeconds(seconds) * 1000L

    fun calculateProgressPercent(elapsedMs: Long, totalDurationMs: Long): Int {
        if (totalDurationMs <= 0L) return 100
        val clampedElapsed = elapsedMs.coerceIn(0L, totalDurationMs)
        return ((clampedElapsed * 100L) / totalDurationMs).toInt().coerceIn(0, 100)
    }

    /**
     * Guarantees that SOS simulation / test mode NEVER initiates real phone calls or SMS.
     */
    fun shouldDispatchRealEmergency(isTestMode: Boolean, validContactsCount: Int): Boolean {
        return !isTestMode && validContactsCount > 0
    }
}
