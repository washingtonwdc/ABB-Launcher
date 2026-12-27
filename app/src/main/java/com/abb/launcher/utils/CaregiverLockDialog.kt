package com.abb.launcher.utils

import android.annotation.SuppressLint
import android.content.Context
import android.os.CountDownTimer
import android.text.InputFilter
import android.text.InputType
import android.view.MotionEvent
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import com.abb.launcher.R
import com.abb.launcher.features.remote.RemoteCommandParser

/**
 * Protects sensitive configuration or destructive actions when Caregiver Lock is active.
 * Supports either a configured caregiver PIN or a safe 3-second press-and-hold unlock
 * so caregivers are never permanently locked out.
 */
object CaregiverLockDialog {

    private const val HOLD_UNLOCK_MS = 3_000L

    fun runWithCaregiverGuard(context: Context, onAllowed: () -> Unit) {
        if (!SeniorPrefs.isCaregiverLockEnabled(context)) {
            onAllowed()
            return
        }
        runAlwaysGuarded(context, onAllowed)
    }

    /**
     * Always enforces caregiver verification (PIN when configured, or 3s press-and-hold),
     * used to protect entry into the separated Family / Caregiver Area.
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
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = context.getString(R.string.caregiver_pin_hint)
            filters = arrayOf(InputFilter.LengthFilter(8))
            setPadding(48, 32, 48, 32)
            textSize = 22f
        }

        AlertDialog.Builder(context)
            .setTitle(R.string.caregiver_lock_dialog_title)
            .setMessage(R.string.caregiver_lock_pin_message)
            .setView(input)
            .setPositiveButton(R.string.caregiver_unlock_button) { _, _ ->
                if (input.text.toString().trim() == expectedPin) {
                    onAllowed()
                } else {
                    Toast.makeText(context, R.string.caregiver_wrong_pin, Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    @SuppressLint("ClickableViewAccessibility")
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
