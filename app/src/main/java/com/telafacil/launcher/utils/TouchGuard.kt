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
import com.telafacil.launcher.R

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

    internal fun cleanupPreviousTouchGuard(view: View) {
        (view.getTag(R.id.tag_touch_guard_cleanup) as? Runnable)?.run()
        view.setTag(R.id.tag_touch_guard_cleanup, null)
        view.setOnTouchListener(null)
    }

    fun attachSafeClick(
        view: View,
        context: Context,
        key: String,
        isDialpad: Boolean = false,
        onClick: (View) -> Unit
    ) {
        cleanupPreviousTouchGuard(view)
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
            cleanupPreviousTouchGuard(view)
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
                val attachListener = object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {}
                    override fun onViewDetachedFromWindow(v: View) {
                        active = false
                        mainHandler.removeCallbacks(tick)
                        progressBar?.progress = 0
                        progressBar?.visibility = View.INVISIBLE
                    }
                }
                view.addOnAttachStateChangeListener(attachListener)
                view.setTag(R.id.tag_touch_guard_cleanup, Runnable {
                    active = false
                    mainHandler.removeCallbacks(tick)
                    progressBar?.progress = 0
                    progressBar?.visibility = View.INVISIBLE
                    view.removeOnAttachStateChangeListener(attachListener)
                })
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
                            if (longTriggered) {
                                view.isPressed = false
                            }
                            longTriggered
                        }
                        else -> false
                    }
                }
            }
            return
        }

        attachHoldAction(
            view = view,
            progressBar = progressBar,
            context = context,
            durationMs = holdSeconds * 1000L,
            onLongEditHold = onLongEditHold,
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
        onLongEditHold: (() -> Unit)? = null,
        longEditHoldMs: Long = 10_000L,
        onConfirmed: (View) -> Unit
    ) {
        view.setOnClickListener(null)
        var active = false
        var tapConfirmedPendingRelease = false
        var startMs = 0L

        val tick = object : Runnable {
            override fun run() {
                if (!active || !view.isAttachedToWindow) {
                    active = false
                    tapConfirmedPendingRelease = false
                    return
                }
                val elapsed = SystemClock.elapsedRealtime() - startMs
                if (onLongEditHold != null && longEditHoldMs > durationMs) {
                    if (!tapConfirmedPendingRelease) {
                        val pct = ((elapsed * 100L) / durationMs.coerceAtLeast(1L)).toInt().coerceIn(0, 100)
                        progressBar?.progress = pct
                        if (elapsed >= durationMs) {
                            tapConfirmedPendingRelease = true
                            progressBar?.progress = 0
                            performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(context))
                        }
                    } else {
                        val editPct = (((elapsed - durationMs) * 100L) / (longEditHoldMs - durationMs).coerceAtLeast(1L))
                            .toInt().coerceIn(0, 100)
                        progressBar?.progress = editPct
                    }
                    if (elapsed >= longEditHoldMs) {
                        active = false
                        tapConfirmedPendingRelease = false
                        progressBar?.progress = 0
                        progressBar?.visibility = View.INVISIBLE
                        view.isPressed = false
                        performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(context))
                        onLongEditHold()
                    } else {
                        mainHandler.postDelayed(this, HOLD_TICK_MS)
                    }
                } else {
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
        }

        cleanupPreviousTouchGuard(view)
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                active = false
                tapConfirmedPendingRelease = false
                mainHandler.removeCallbacks(tick)
                progressBar?.progress = 0
                progressBar?.visibility = View.INVISIBLE
            }
        }
        view.addOnAttachStateChangeListener(attachListener)
        view.setTag(R.id.tag_touch_guard_cleanup, Runnable {
            active = false
            tapConfirmedPendingRelease = false
            mainHandler.removeCallbacks(tick)
            progressBar?.progress = 0
            progressBar?.visibility = View.INVISIBLE
            view.removeOnAttachStateChangeListener(attachListener)
        })

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    active = true
                    tapConfirmedPendingRelease = false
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
                        val shouldConfirmTap = tapConfirmedPendingRelease
                        active = false
                        tapConfirmedPendingRelease = false
                        mainHandler.removeCallbacks(tick)
                        progressBar?.progress = 0
                        progressBar?.visibility = View.INVISIBLE
                        if (shouldConfirmTap) {
                            onConfirmed(v)
                        } else {
                            v.performClick()
                            onCancel?.invoke()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (active) {
                        active = false
                        tapConfirmedPendingRelease = false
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
