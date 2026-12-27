package com.telafacil.launcher.utils

import android.content.Context
import android.content.res.ColorStateList
import android.os.CountDownTimer
import android.view.Gravity
import android.view.MotionEvent
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import com.telafacil.launcher.R
import com.telafacil.launcher.features.remote.RemoteCommandParser

/**
 * Protects sensitive configuration or destructive actions when Caregiver Lock is active.
 * Uses an in-app numeric keypad for PIN entry/creation so the system keyboard never opens,
 * plus a safe 3-second press-and-hold fallback when no PIN is configured.
 */
object CaregiverLockDialog {

    private const val HOLD_UNLOCK_MS = 3_000L
    private const val MAX_PIN_LENGTH = 8

    fun runWithCaregiverGuard(context: Context, onAllowed: () -> Unit) {
        if (!SeniorPrefs.isCaregiverLockEnabled(context)) {
            onAllowed()
            return
        }
        runAlwaysGuarded(context, onAllowed)
    }

    /**
     * Always enforces caregiver verification (PIN when configured, or 3s press-and-hold),
     * used to protect entry into protected Settings / Family Area.
     */
    fun runAlwaysGuarded(context: Context, onAllowed: () -> Unit) {
        val savedPin = SeniorPrefs.getCaregiverPin(context)
        if (RemoteCommandParser.isValidPin(savedPin)) {
            showPinUnlockDialog(context, savedPin!!, onAllowed)
        } else {
            showHoldToUnlockDialog(context, onAllowed)
        }
    }

    private fun showPinUnlockDialog(context: Context, expectedPin: String, onAllowed: () -> Unit) {
        val palette = SeniorPrefs.getPalette(context)
        val (container, pinBuffer) = buildPinPadView(
            context = context,
            palette = palette,
            subtitle = context.getString(R.string.caregiver_lock_pin_message)
        )

        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.caregiver_lock_dialog_title)
            .setView(container)
            .setPositiveButton(R.string.caregiver_unlock_button, null)
            .setNegativeButton(R.string.sos_cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (pinBuffer.toString() == expectedPin) {
                    dialog.dismiss()
                    onAllowed()
                } else {
                    pinBuffer.clear()
                    container.findViewWithTag<TextView>("pin_display")?.text = ""
                    Toast.makeText(context, R.string.caregiver_wrong_pin, Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.show()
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
        val (container, pinBuffer) = buildPinPadView(
            context = context,
            palette = palette,
            subtitle = context.getString(messageRes)
        )

        val dialog = AlertDialog.Builder(context)
            .setTitle(titleRes)
            .setView(container)
            .setPositiveButton(positiveLabelRes, null)
            .setNegativeButton(negativeLabelRes) { _, _ ->
                onDeferredOrCanceled?.invoke()
            }
            .setCancelable(cancelable)
            .create()

        if (cancelable) {
            dialog.setOnCancelListener {
                onDeferredOrCanceled?.invoke()
            }
        }

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pin = pinBuffer.toString()
                if (RemoteCommandParser.isValidPin(pin)) {
                    dialog.dismiss()
                    onPinSaved(pin)
                } else {
                    Toast.makeText(context, R.string.remote_pin_invalid, Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.show()
    }

    private fun buildPinPadView(
        context: Context,
        palette: SeniorThemePalette,
        subtitle: String
    ): Pair<LinearLayout, StringBuilder> {
        val density = context.resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val pinBuffer = StringBuilder()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * density).toInt(), pad, (4 * density).toInt())
        }

        val subtitleView = TextView(context).apply {
            text = subtitle
            textSize = 16f
            setTextColor(palette.secondaryTextColor)
            setPadding(0, 0, 0, (12 * density).toInt())
        }
        container.addView(subtitleView)

        val display = TextView(context).apply {
            tag = "pin_display"
            hint = context.getString(R.string.caregiver_pin_hint)
            setHintTextColor(palette.secondaryTextColor)
            setTextColor(palette.primaryTextColor)
            textSize = 28f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = (58 * density).toInt()
            background = ContextCompat.getDrawable(context, R.drawable.bg_btn_standard)
            backgroundTintList = ColorStateList.valueOf(palette.backgroundColor)
            setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt())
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
        val btnHeightPx = (56 * density).toInt()

        keys.forEach { key ->
            val isAction = key == "C" || key == "⌫"
            val btn = AppCompatButton(context).apply {
                text = key
                textSize = if (isAction) 18f else 24f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                isAllCaps = false
                stateListAnimator = null
                background = ContextCompat.getDrawable(context, R.drawable.bg_btn_standard)
                backgroundTintList = ColorStateList.valueOf(
                    if (isAction) palette.borderColor else palette.surfaceColor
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

    private fun showHoldToUnlockDialog(context: Context, onAllowed: () -> Unit) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }

        val statusLabel = TextView(context).apply {
            text = context.getString(R.string.caregiver_hold_instruction)
            textSize = 20f
            setPadding(0, 0, 0, 24)
        }

        val holdButton = AppCompatButton(context).apply {
            text = context.getString(R.string.caregiver_hold_button)
            textSize = 20f
            isAllCaps = false
            stateListAnimator = null
            background = ContextCompat.getDrawable(context, R.drawable.bg_btn_standard)
            minHeight = 160
        }

        container.addView(statusLabel)
        container.addView(holdButton)

        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.caregiver_lock_dialog_title)
            .setView(container)
            .setNegativeButton(R.string.sos_cancel, null)
            .create()

        var holdTimer: CountDownTimer? = null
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
                            TouchGuard.performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(context))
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

        dialog.setOnDismissListener { holdTimer?.cancel() }
        dialog.show()
    }
}
