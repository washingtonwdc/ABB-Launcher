package com.telafacil.launcher.features.health

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.FallSensitivity
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.TouchGuard
import java.util.Locale
import kotlin.math.sqrt

/**
 * Interactive live accelerometer test dialog so caregivers can test fall sensitivity
 * by shaking/jolting the phone without triggering real SOS calls or SMS.
 */
object FallCalibrationTestDialog {

    private const val GRAVITY = 9.81

    fun show(
        context: Context,
        initialSensitivity: FallSensitivity = SeniorPrefs.getFallSensitivity(context),
        onSaved: ((FallSensitivity) -> Unit)? = null
    ) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accelerometer == null) {
            Toast.makeText(context, R.string.fall_test_no_sensor, Toast.LENGTH_LONG).show()
            return
        }

        val palette = SeniorPrefs.getPalette(context)
        val density = context.resources.displayMetrics.density

        var selectedSensitivity = initialSensitivity

        fun sensitivityLabel(s: FallSensitivity): String = when (s) {
            FallSensitivity.LOW -> "Baixa"
            FallSensitivity.MEDIUM -> "Média"
            FallSensitivity.HIGH -> "Alta"
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Seletor de calibração ao vivo (Baixa / Média / Alta)
        val selectorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, (12 * density).toInt())
        }

        val detector = FallDetector(
            freeFallThreshold = selectedSensitivity.freeFallThreshold,
            impactThreshold = selectedSensitivity.impactThreshold,
            cooldownMs = 2_000L
        )
        var activeDetector = detector
        var peakMagnitude = GRAVITY
        var confirmedCount = 0
        var lastJoltUiMs = 0L

        val statusText = TextView(context).apply {
            text = context.getString(R.string.fall_test_waiting)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.primaryTextColor)
            setPadding(0, 0, 0, (10 * density).toInt())
        }

        val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(palette.accentButtonBg)
            progressBackgroundTintList = ColorStateList.valueOf(palette.borderColor)
        }

        val metricsText = TextView(context).apply {
            text = context.getString(
                R.string.fall_test_metrics_fmt,
                1.0,
                1.0,
                selectedSensitivity.impactThreshold / GRAVITY
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(palette.secondaryTextColor)
            setPadding(0, (10 * density).toInt(), 0, 0)
        }

        val presetButtons = mutableMapOf<FallSensitivity, androidx.appcompat.widget.AppCompatButton>()
        fun refreshPresetButtons() {
            presetButtons.forEach { (preset, btn) ->
                if (preset == selectedSensitivity) {
                    SeniorOptionDialog.stylePrimaryButton(btn, palette)
                } else {
                    SeniorOptionDialog.styleSecondaryButton(btn, palette)
                }
            }
        }

        listOf(FallSensitivity.LOW, FallSensitivity.MEDIUM, FallSensitivity.HIGH).forEachIndexed { idx, preset ->
            val btn = androidx.appcompat.widget.AppCompatButton(context).apply {
                text = sensitivityLabel(preset)
                isAllCaps = false
                stateListAnimator = null
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                minHeight = (54 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    if (idx < 2) marginEnd = (6 * density).toInt()
                }
                setOnClickListener {
                    selectedSensitivity = preset
                    activeDetector = FallDetector(
                        freeFallThreshold = preset.freeFallThreshold,
                        impactThreshold = preset.impactThreshold,
                        cooldownMs = 2_000L
                    )
                    peakMagnitude = GRAVITY
                    confirmedCount = 0
                    progressBar.progress = 0
                    statusText.text = context.getString(R.string.fall_test_waiting)
                    statusText.setTextColor(palette.primaryTextColor)
                    metricsText.text = String.format(
                        Locale.getDefault(),
                        context.getString(R.string.fall_test_metrics_fmt),
                        1.0,
                        1.0,
                        preset.impactThreshold / GRAVITY
                    )
                    refreshPresetButtons()
                }
            }
            presetButtons[preset] = btn
            selectorRow.addView(btn)
        }
        refreshPresetButtons()

        container.addView(selectorRow)
        container.addView(statusText)
        container.addView(progressBar)
        container.addView(metricsText)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val now = System.currentTimeMillis()
                val magnitude = sqrt((x * x + y * y + z * z).toDouble())

                if (magnitude > peakMagnitude) {
                    peakMagnitude = magnitude
                }

                val currentG = magnitude / GRAVITY
                val peakG = peakMagnitude / GRAVITY
                val thresholdG = selectedSensitivity.impactThreshold / GRAVITY
                val pct = ((magnitude / selectedSensitivity.impactThreshold) * 100.0).toInt().coerceIn(0, 100)
                progressBar.progress = pct
                metricsText.text = String.format(
                    Locale.getDefault(),
                    context.getString(R.string.fall_test_metrics_fmt),
                    currentG,
                    peakG,
                    thresholdG
                )

                val fallConfirmed = activeDetector.onAccelerometerSample(x, y, z, now)
                if (fallConfirmed) {
                    confirmedCount++
                    TouchGuard.performGentleHaptic(container, SeniorPrefs.isHapticFeedbackEnabled(context))
                    statusText.text = context.getString(R.string.fall_test_fall_confirmed, confirmedCount)
                    statusText.setTextColor(palette.accentButtonBg)
                } else if (magnitude > selectedSensitivity.impactThreshold && now - lastJoltUiMs > 400L) {
                    lastJoltUiMs = now
                    TouchGuard.performGentleHaptic(container, SeniorPrefs.isHapticFeedbackEnabled(context))
                    statusText.text = context.getString(R.string.fall_test_jolt_detected, peakG)
                    statusText.setTextColor(palette.primaryTextColor)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        SeniorOptionDialog.showCustom(
            context = context,
            title = context.getString(R.string.fall_test_dialog_title),
            subtitle = context.getString(R.string.fall_test_instruction, sensitivityLabel(selectedSensitivity)),
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = context.getString(R.string.fall_test_reset),
                    dismissOnClick = false
                ) {
                    activeDetector.reset()
                    peakMagnitude = GRAVITY
                    confirmedCount = 0
                    progressBar.progress = 0
                    statusText.text = context.getString(R.string.fall_test_waiting)
                    statusText.setTextColor(palette.primaryTextColor)
                    metricsText.text = String.format(
                        Locale.getDefault(),
                        context.getString(R.string.fall_test_metrics_fmt),
                        1.0,
                        1.0,
                        selectedSensitivity.impactThreshold / GRAVITY
                    )
                },
                SeniorOptionDialog.ActionButton(
                    label = context.getString(R.string.save_button),
                    isPrimary = true
                ) {
                    SeniorPrefs.setFallSensitivity(context, selectedSensitivity)
                    onSaved?.invoke(selectedSensitivity)
                    Toast.makeText(
                        context,
                        context.getString(R.string.fall_sensitivity_saved, sensitivityLabel(selectedSensitivity)),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                SeniorOptionDialog.ActionButton(
                    label = context.getString(R.string.close_button)
                )
            ),
            onShow = {
                sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
            },
            onDismiss = {
                sensorManager.unregisterListener(listener)
            }
        )
    }
}
