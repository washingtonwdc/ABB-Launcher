package com.telafacil.launcher.utils

import android.content.Context
import android.graphics.Typeface
import android.os.CountDownTimer
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import com.telafacil.launcher.R
import com.telafacil.launcher.features.remote.RemoteCommandParser

/**
 * Protects sensitive configuration or destructive actions when Caregiver Lock is active.
 * Uses an in-app numeric keypad inside SeniorOptionDialog so the system keyboard never opens,
 * plus a safe 3-second press-and-hold fallback when no PIN is configured.
 */
object CaregiverLockDialog {

    private const val HOLD_UNLOCK_MS = 3_000L
    private const val MAX_PIN_LENGTH = 8
    private const val UNLOCK_GRACE_PERIOD_MS = 60_000L

    @Volatile
    private var unlockedUntilMs: Long = 0L

    fun markUnlockedForGracePeriod() {
        unlockedUntilMs = System.currentTimeMillis() + UNLOCK_GRACE_PERIOD_MS
    }

    fun lockNow() {
        unlockedUntilMs = 0L
    }

    fun isWithinGracePeriod(): Boolean = System.currentTimeMillis() < unlockedUntilMs

    fun hasConfiguredPin(context: Context): Boolean =
        RemoteCommandParser.isValidPin(SeniorPrefs.getCaregiverPin(context))

    fun runWithCaregiverGuard(
        context: Context,
        onDenied: (() -> Unit)? = null,
        onAllowed: () -> Unit
    ) {
        if (!hasConfiguredPin(context) && !SeniorPrefs.isCaregiverLockEnabled(context)) {
            onAllowed()
            return
        }
        runAlwaysGuarded(context, onDenied = onDenied, onAllowed = onAllowed)
    }

    fun runAlwaysGuarded(
        context: Context,
        onDenied: (() -> Unit)? = null,
        onAllowed: () -> Unit
    ) {
        if (isWithinGracePeriod()) {
            markUnlockedForGracePeriod()
            onAllowed()
            return
        }
        val savedPin = SeniorPrefs.getCaregiverPin(context)
        if (RemoteCommandParser.isValidPin(savedPin)) {
            showPinUnlockDialog(context, savedPin!!, onDenied, onAllowed)
        } else {
            showHoldToUnlockDialog(context, onDenied, onAllowed)
        }
    }

    private fun showPinUnlockDialog(
        context: Context,
        expectedPin: String,
        onDenied: (() -> Unit)?,
        onAllowed: () -> Unit
    ) {
        val palette = SeniorPrefs.getPalette(context)
        val (container, pinBuffer) = buildPinPadView(context, palette)
        var unlocked = false
        lateinit var dialog: AlertDialog

        dialog = SeniorOptionDialog.showCustom(
            context = context,
            title = context.getString(R.string.caregiver_lock_dialog_title),
            subtitle = context.getString(R.string.caregiver_lock_pin_message),
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = context.getString(R.string.caregiver_unlock_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    if (pinBuffer.toString() == expectedPin) {
                        unlocked = true
                        markUnlockedForGracePeriod()
                        dialog.dismiss()
                        onAllowed()
                    } else {
                        pinBuffer.clear()
                        container.findViewWithTag<TextView>("pin_display")?.text = ""
                        Toast.makeText(context, R.string.caregiver_wrong_pin, Toast.LENGTH_LONG).show()
                    }
                },
                SeniorOptionDialog.ActionButton(
                    label = context.getString(R.string.sos_cancel)
                ) {
                    onDenied?.invoke()
                }
            ),
            cancelable = true,
            onCancel = {
                if (!unlocked) onDenied?.invoke()
            }
        )
    }

    /**
     * Shows a senior-friendly PIN creation dialog using the in-app numeric keypad
     * (never opens the Android system keyboard).
     */
    fun showCreatePinDialog(
        context: Context,
        titleRes: Int,
        messageRes: Int,
        positiveLabelRes: Int,
        negativeLabelRes: Int,
        cancelable: Boolean = true,
        onPinSaved: (String) -> Unit,
        onDeferredOrCanceled: (() -> Unit)? = null
    ) {
        val palette = SeniorPrefs.getPalette(context)
        val (container, pinBuffer) = buildPinPadView(context, palette)
        lateinit var dialog: AlertDialog

        dialog = SeniorOptionDialog.showCustom(
            context = context,
            title = context.getString(titleRes),
            subtitle = context.getString(messageRes),
            contentView = container,
            cancelable = cancelable,
            onCancel = onDeferredOrCanceled,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = context.getString(positiveLabelRes),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val pin = pinBuffer.toString()
                    if (RemoteCommandParser.isValidPin(pin)) {
                        dialog.dismiss()
                        onPinSaved(pin)
                    } else {
                        Toast.makeText(context, R.string.remote_pin_invalid, Toast.LENGTH_LONG).show()
                    }
                },
                SeniorOptionDialog.ActionButton(
                    label = context.getString(negativeLabelRes),
                    onClick = { onDeferredOrCanceled?.invoke() }
                )
            )
        )
    }

    private fun buildPinPadView(
        context: Context,
        palette: SeniorThemePalette
    ): Pair<LinearLayout, StringBuilder> {
        val density = context.resources.displayMetrics.density
        val pinBuffer = StringBuilder()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val display = TextView(context).apply {
            tag = "pin_display"
            hint = context.getString(R.string.caregiver_pin_hint)
            setHintTextColor(palette.secondaryTextColor)
            setTextColor(palette.primaryTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = (60 * density).toInt()
            background = SeniorOptionDialog.roundedBoxDrawable(
                context = context,
                fillColor = palette.backgroundColor,
                strokeColor = palette.borderColor,
                cornerDp = 18,
                strokeDp = 2
            )
            setPadding((12 * density).toInt(), (10 * density).toInt(), (12 * density).toInt(), (10 * density).toInt())
        }
        val displayLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = (12 * density).toInt()
        }
        container.addView(display, displayLp)

        fun refreshDisplay() {
            display.text = "• ".repeat(pinBuffer.length).trim()
        }

        val grid = GridLayout(context).apply {
            columnCount = 3
            rowCount = 4
        }

        val keys = listOf(
            "1", "2", "3",
            "4", "5", "6",
            "7", "8", "9",
            "C", "0", "⌫"
        )
        val marginPx = (4 * density).toInt()
        val btnHeightPx = (58 * density).toInt()

        keys.forEach { key ->
            val isAction = key == "C" || key == "⌫"
            val btn = AppCompatButton(context).apply {
                text = key
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isAction) 18f else 24f)
                setTypeface(typeface, Typeface.BOLD)
                isAllCaps = false
                stateListAnimator = null
                background = SeniorOptionDialog.roundedBoxDrawable(
                    context = context,
                    fillColor = if (isAction) palette.backgroundColor else palette.surfaceColor,
                    strokeColor = palette.borderColor,
                    cornerDp = 16,
                    strokeDp = 2
                )
                setTextColor(palette.primaryTextColor)
                contentDescription = when (key) {
                    "C" -> "Limpar"
                    "⌫" -> "Apagar"
                    else -> key
                }
                setOnClickListener {
                    TouchGuard.performGentleHaptic(this, SeniorPrefs.isHapticFeedbackEnabled(context))
                    when (key) {
                        "C" -> pinBuffer.clear()
                        "⌫" -> if (pinBuffer.isNotEmpty()) pinBuffer.deleteCharAt(pinBuffer.length - 1)
                        else -> if (pinBuffer.length < MAX_PIN_LENGTH) pinBuffer.append(key)
                    }
                    refreshDisplay()
                }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = btnHeightPx
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(marginPx, marginPx, marginPx, marginPx)
            }
            grid.addView(btn, lp)
        }

        container.addView(grid)
        return container to pinBuffer
    }

    private fun showHoldToUnlockDialog(
        context: Context,
        onDenied: (() -> Unit)?,
        onAllowed: () -> Unit
    ) {
        val palette = SeniorPrefs.getPalette(context)
        val density = context.resources.displayMetrics.density
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val holdButton = AppCompatButton(context).apply {
            text = context.getString(R.string.caregiver_hold_button)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            stateListAnimator = null
            minimumHeight = (78 * density).toInt()
            SeniorOptionDialog.stylePrimaryButton(this, palette)
        }
        container.addView(
            holdButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        var holdTimer: CountDownTimer? = null
        var unlocked = false
        lateinit var dialog: AlertDialog

        dialog = SeniorOptionDialog.showCustom(
            context = context,
            title = context.getString(R.string.caregiver_lock_dialog_title),
            subtitle = context.getString(R.string.caregiver_hold_instruction),
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(label = context.getString(R.string.sos_cancel)) {
                    if (!unlocked) onDenied?.invoke()
                }
            ),
            cancelable = true,
            onCancel = {
                if (!unlocked) onDenied?.invoke()
            },
            onDismiss = {
                holdTimer?.cancel()
            }
        )

        holdButton.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    holdTimer?.cancel()
                    holdTimer = object : CountDownTimer(HOLD_UNLOCK_MS, 250L) {
                        override fun onTick(millisUntilFinished: Long) {
                            val sec = ((millisUntilFinished / 1000L) + 1L)
                            holdButton.text = context.getString(R.string.caregiver_hold_counting, sec)
                        }

                        override fun onFinish() {
                            unlocked = true
                            TouchGuard.performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(context))
                            markUnlockedForGracePeriod()
                            dialog.dismiss()
                            onAllowed()
                        }
                    }.start()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    holdTimer?.cancel()
                    holdButton.text = context.getString(R.string.caregiver_hold_button)
                    view.performClick()
                    true
                }
                else -> false
            }
        }
    }
}
