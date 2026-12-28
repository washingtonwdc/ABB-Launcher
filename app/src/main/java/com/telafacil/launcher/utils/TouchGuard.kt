package com.telafacil.launcher.utils

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.ProgressBar

/**
 * Protects seniors with hand tremors or low motor precision against accidental double-taps,
 * supports configurable tap-hold durations (0s, 1s, 2s), and provides gentle haptic confirmation.
 */
object TouchGuard {

    const val STANDARD_DEBOUNCE_MS = 300L
    const val TREMOR_DEBOUNCE_MS = 650L
    const val DIALPAD_TREMOR_DEBOUNCE_MS = 180L
    private const val HOLD_TICK_MS = 35L

    private val lastClickByKey = mutableMapOf<String, Long>()
    private val mainHandler = Handler(Looper.getMainLooper())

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

    /**
     * Respects SeniorPrefs.getTapHoldSeconds (0 = immediate, 1s or 2s press-and-hold with progress & vibration).
     */
    @SuppressLint("ClickableViewAccessibility")
    fun attachConfigurableHoldClick(
        view: View,
        progressBar: ProgressBar?,
        context: Context,
        key: String,
        onLongEditHold: (() -> Unit)? = null,
        onConfirmed: (View) -> Unit
    ) {
        val holdSeconds = SeniorPrefs.getTapHoldSeconds(context)
        if (holdSeconds <= 0) {
            progressBar?.progress = 0
            progressBar?.visibility = View.INVISIBLE
            view.setOnTouchListener(null)
            attachSafeClick(view, context, key, onClick = onConfirmed)
            if (onLongEditHold != null) {
                var active = false
                var longTriggered = false
                var startMs = 0L
                val longHoldDurationMs = 10_000L
                val tick = object : Runnable {
                    override fun run() {
                        if (!active || !view.isAttachedToWindow) {
                            active = false
                            return
                        }
                        val elapsed = SystemClock.elapsedRealtime() - startMs
                        if (elapsed >= 1_500L) {
                            progressBar?.visibility = View.VISIBLE
                            val pct = (((elapsed - 1_500L) * 100L) / (longHoldDurationMs - 1_500L))
                                .toInt().coerceIn(0, 100)
                            progressBar?.progress = pct
                        }
                        if (elapsed >= longHoldDurationMs) {
                            active = false
                            longTriggered = true
                            progressBar?.progress = 0
                            progressBar?.visibility = View.INVISIBLE
                            performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(context))
                            onLongEditHold()
                        } else {
                            mainHandler.postDelayed(this, HOLD_TICK_MS)
                        }
                    }
                }
                view.setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            active = true
                            longTriggered = false
                            startMs = SystemClock.elapsedRealtime()
                            mainHandler.removeCallbacks(tick)
                            mainHandler.postDelayed(tick, 1_500L)
                            false
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            active = false
                            mainHandler.removeCallbacks(tick)
                            progressBar?.progress = 0
                            progressBar?.visibility = View.INVISIBLE
                            longTriggered
                        }
                        else -> false
                    }
                }
            }
            return
        }

        view.setOnClickListener(null)
        attachHoldAction(
            view = view,
            progressBar = progressBar,
            context = context,
            durationMs = holdSeconds * 1000L,
            onConfirmed = onConfirmed
        )
    }

    /**
     * Generic press-and-hold helper with optional progress bar and haptic feedback.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun attachHoldAction(
        view: View,
        progressBar: ProgressBar?,
        context: Context,
        durationMs: Long,
        onStart: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null,
        onConfirmed: (View) -> Unit
    ) {
        var active = false
        var startMs = 0L

        val tick = object : Runnable {
            override fun run() {
                if (!active || !view.isAttachedToWindow) {
                    active = false
                    return
                }
                val elapsed = SystemClock.elapsedRealtime() - startMs
                val pct = ((elapsed * 100L) / durationMs.coerceAtLeast(1L)).toInt().coerceIn(0, 100)
                progressBar?.progress = pct
                if (elapsed >= durationMs) {
                    active = false
                    progressBar?.progress = 0
                    progressBar?.visibility = View.INVISIBLE
                    performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(context))
                    onConfirmed(view)
                } else {
                    mainHandler.postDelayed(this, HOLD_TICK_MS)
                }
            }
        }

        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                active = false
                mainHandler.removeCallbacks(tick)
                progressBar?.progress = 0
                progressBar?.visibility = View.INVISIBLE
            }
        })

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    active = true
                    startMs = SystemClock.elapsedRealtime()
                    progressBar?.visibility = View.VISIBLE
                    progressBar?.progress = 0
                    performGentleHaptic(v, SeniorPrefs.isHapticFeedbackEnabled(context))
                    onStart?.invoke()
                    mainHandler.removeCallbacks(tick)
                    mainHandler.post(tick)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (active) {
                        active = false
                        mainHandler.removeCallbacks(tick)
                        progressBar?.progress = 0
                        progressBar?.visibility = View.INVISIBLE
                        v.performClick()
                        onCancel?.invoke()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (active) {
                        active = false
                        mainHandler.removeCallbacks(tick)
                        progressBar?.progress = 0
                        progressBar?.visibility = View.INVISIBLE
                        onCancel?.invoke()
                    }
                    true
                }
                else -> false
            }
        }
    }
}
