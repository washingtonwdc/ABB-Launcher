package com.abb.launcher.utils

import android.content.Context
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Protects seniors with hand tremors or low motor precision against accidental double-taps
 * and provides gentle haptic confirmation on accepted taps.
 */
object TouchGuard {

    const val STANDARD_DEBOUNCE_MS = 300L
    const val TREMOR_DEBOUNCE_MS = 650L
    const val DIALPAD_TREMOR_DEBOUNCE_MS = 180L

    private val lastClickByKey = mutableMapOf<String, Long>()

    fun intervalFor(tremorGuardEnabled: Boolean, isDialpad: Boolean = false): Long {
        return when {
            isDialpad && tremorGuardEnabled -> DIALPAD_TREMOR_DEBOUNCE_MS
            isDialpad -> 60L
            tremorGuardEnabled -> TREMOR_DEBOUNCE_MS
            else -> STANDARD_DEBOUNCE_MS
        }
    }

    /**
     * Pure testable debounce check using an explicit monotonic timestamp.
     */
    @Synchronized
    fun shouldAcceptClick(key: String, nowMs: Long, minIntervalMs: Long): Boolean {
        val previous = lastClickByKey[key]
        if (previous != null && nowMs - previous < minIntervalMs) {
            return false
        }
        lastClickByKey[key] = nowMs
        return true
    }

    @Synchronized
    fun reset() {
        lastClickByKey.clear()
    }

    fun performGentleHaptic(view: View, enabled: Boolean) {
        if (!enabled) return
        try {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        } catch (_: Exception) {}
    }

    fun attachSafeClick(
        view: View,
        context: Context,
        key: String,
        isDialpad: Boolean = false,
        onClick: (View) -> Unit
    ) {
        view.setOnClickListener { clicked ->
            val tremorOn = SeniorPrefs.isTremorGuardEnabled(context)
            val interval = intervalFor(tremorOn, isDialpad)
            if (!shouldAcceptClick(key, SystemClock.elapsedRealtime(), interval)) {
                return@setOnClickListener
            }
            performGentleHaptic(clicked, SeniorPrefs.isHapticFeedbackEnabled(context))
            onClick(clicked)
        }
    }
}
