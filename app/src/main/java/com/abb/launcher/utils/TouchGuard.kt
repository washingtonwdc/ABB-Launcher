package com.abb.launcher.utils

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.ProgressBar
import com.abb.launcher.R

/**
 * Protects seniors with hand tremors or low motor precision against accidental double-taps,
 * supports configurable tap-hold durations (0s, 1s, 2s), and provides gentle haptic confirmation.
 * Automatically cancels pending hold timers when views are rebound or detached from the window.
 */
object TouchGuard {

    const val STANDARD_DEBOUNCE_MS = 300L
    const val TREMOR_DEBOUNCE_MS = 650L
    const val DIALPAD_TREMOR_DEBOUNCE_MS = 180L
    private const val HOLD_TICK_MS = 35L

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

    /**
     * Cancels any active hold gesture and removes any stale detach/touch listeners on [view].
     * Critical for recycled RecyclerView ViewHolders switching between hold and click modes.
     */
    fun clearHoldState(view: View) {
        (view.getTag(R.id.tag_touch_guard_cancel) as? Runnable)?.run()
        view.setTag(R.id.tag_touch_guard_cancel, null)
        (view.getTag(R.id.tag_touch_guard_detach) as? View.OnAttachStateChangeListener)?.let {
            view.removeOnAttachStateChangeListener(it)
        }
        view.setTag(R.id.tag_touch_guard_detach, null)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachSafeClick(
        view: View,
        context: Context,
        key: String,
        isDialpad: Boolean = false,
        onClick: (View) -> Unit
    ) {
        clearHoldState(view)
        view.setOnTouchListener(null)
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
        onConfirmed: (View) -> Unit
    ) {
        val holdSeconds = SeniorPrefs.getTapHoldSeconds(context)
        if (holdSeconds <= 0) {
            progressBar?.progress = 0
            progressBar?.visibility = View.INVISIBLE
            attachSafeClick(view, context, key, onClick = onConfirmed)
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
     * Generic press-and-hold helper with optional progress bar, haptic feedback,
     * and automatic cleanup on detach or rebind to prevent stale callbacks.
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
        clearHoldState(view)

        var active = false
        var startMs = 0L

        val tick = object : Runnable {
            override fun run() {
                if (!active || !view.isAttachedToWindow) {
                    active = false
                    progressBar?.progress = 0
                    progressBar?.visibility = View.INVISIBLE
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
                    view.postDelayed(this, HOLD_TICK_MS)
                }
            }
        }

        val cancelSilently = Runnable {
            if (active) {
                active = false
                view.removeCallbacks(tick)
                progressBar?.progress = 0
                progressBar?.visibility = View.INVISIBLE
            }
        }

        val detachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                cancelSilently.run()
            }
        }

        view.setTag(R.id.tag_touch_guard_cancel, cancelSilently)
        view.setTag(R.id.tag_touch_guard_detach, detachListener)
        view.addOnAttachStateChangeListener(detachListener)

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    active = true
                    startMs = SystemClock.elapsedRealtime()
                    progressBar?.visibility = View.VISIBLE
                    progressBar?.progress = 0
                    performGentleHaptic(v, SeniorPrefs.isHapticFeedbackEnabled(context))
                    onStart?.invoke()
                    v.removeCallbacks(tick)
                    v.post(tick)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.performClick()
                    if (active) {
                        active = false
                        v.removeCallbacks(tick)
                        progressBar?.progress = 0
                        progressBar?.visibility = View.INVISIBLE
                        onCancel?.invoke()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (active) {
                        active = false
                        v.removeCallbacks(tick)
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
