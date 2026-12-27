package com.telafacil.launcher.features.health

import android.content.Context
import android.content.res.ColorStateList
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.FallSensitivity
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

    fun show(context: Context, sensitivity: FallSensitivity = SeniorPrefs.getFallSensitivity(context)) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accelerometer == null) {
            Toast.makeText(context, R.string.fall_test_no_sensor, Toast.LENGTH_LONG).show()
            return
        }

        val palette = SeniorPrefs.getPalette(context)
        val density = context.resources.displayMetrics.density
        val pad = (20 * density).toInt()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * density).toInt(), pad, (8 * density).toInt())
        }

        val sensitivityName = when (sensitivity) {
            FallSensitivity.HIGH -> context.getString(R.string.fall_sensitivity_high)
            FallSensitivity.MEDIUM -> context.getString(R.string.fall_sensitivity_medium)
            FallSensitivity.LOW -> context.getString(R.string.fall_sensitivity_low)
        }

        val instructionText = TextView(context).apply {
            text = context.getString(R.string.fall_test_instruction, sensitivityName)
            textSize = 17f
            setTextColor(palette.secondaryTextColor)
            setPadding(0, 0, 0, (12 * density).toInt())
        }

        val statusText = TextView(context).apply {
            text = context.getString(R.string.fall_test_waiting)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(palette.primaryTextColor)
            setPadding(0, 0, 0, (10 * density).toInt())
        }

        val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(palette.accentButtonBg)
        }

        val metricsText = TextView(context).apply {
            text = context.getString(R.string.fall_test_metrics, 1.0, 1.0, sensitivity.impactThreshold / GRAVITY)
            textSize = 16f
            setTextColor(palette.secondaryTextColor)
            setPadding(0, (10 * density).toInt(), 0, 0)
        }

        container.addView(instructionText)
        container.addView(statusText)
        container.addView(progressBar)
        container.addView(metricsText)

        val detector = FallDetector(
            freeFallThreshold = sensitivity.freeFallThreshold,
            impactThreshold = sensitivity.impactThreshold,
            cooldownMs = 2_000L
        )
        var peakMagnitude = GRAVITY
        var confirmedCount = 0
        var joltCount = 0
        var lastJoltUiMs = 0L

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
                val thresholdG = sensitivity.impactThreshold / GRAVITY
                val pct = ((magnitude / sensitivity.impactThreshold) * 100.0).toInt().coerceIn(0, 100)
                progressBar.progress = pct
                metricsText.text = String.format(
                    Locale.getDefault(),
                    context.getString(R.string.fall_test_metrics_fmt),
                    currentG,
                    peakG,
                    thresholdG
                )

                val fallConfirmed = detector.onAccelerometerSample(x, y, z, now)
                if (fallConfirmed) {
                    confirmedCount++
                    TouchGuard.performGentleHaptic(container, SeniorPrefs.isHapticFeedbackEnabled(context))
                    statusText.text = context.getString(R.string.fall_test_fall_confirmed, confirmedCount)
                    statusText.setTextColor(palette.accentButtonBg)
                } else if (magnitude > sensitivity.impactThreshold && now - lastJoltUiMs > 400L) {
                    joltCount++
                    lastJoltUiMs = now
                    TouchGuard.performGentleHaptic(container, SeniorPrefs.isHapticFeedbackEnabled(context))
                    statusText.text = context.getString(R.string.fall_test_jolt_detected, peakG)
                    statusText.setTextColor(palette.primaryTextColor)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.fall_test_dialog_title)
            .setView(container)
            .setNeutralButton(R.string.fall_test_reset, null)
            .setPositiveButton(R.string.close_button, null)
            .create()

        dialog.setOnShowListener {
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                detector.reset()
                peakMagnitude = GRAVITY
                confirmedCount = 0
                joltCount = 0
                progressBar.progress = 0
                statusText.text = context.getString(R.string.fall_test_waiting)
                statusText.setTextColor(palette.primaryTextColor)
                metricsText.text = String.format(
                    Locale.getDefault(),
                    context.getString(R.string.fall_test_metrics_fmt),
                    1.0,
                    1.0,
                    sensitivity.impactThreshold / GRAVITY
                )
            }
        }
        dialog.setOnDismissListener {
            sensorManager.unregisterListener(listener)
        }
        dialog.show()
    }
}
