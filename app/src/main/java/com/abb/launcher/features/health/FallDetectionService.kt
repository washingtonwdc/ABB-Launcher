package com.abb.launcher.features.health

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.abb.launcher.R
import com.abb.launcher.SOSActivity
import kotlin.math.sqrt

class FallDetectionService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private val FALL_THRESHOLD = 25.0f // m/s^2 (aprox 2.5g)
    private val CHANNEL_ID = "fall_detection_channel"

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        
        startForegroundService()
    }

    private fun startForegroundService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fall_detection_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.fall_detection_notification_title))
            .setContentText(getString(R.string.fall_detection_notification_text))
            .setSmallIcon(R.drawable.ic_sos)
            .build()

        // Para Android 14+, precisaria especificar foregroundServiceType="health" no manifesto
        startForeground(1, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        accelerometer?.also {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        sensorManager.unregisterListener(this)
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event?.let {
            if (it.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                val x = it.values[0]
                val y = it.values[1]
                val z = it.values[2]

                val magnitude = sqrt((x * x + y * y + z * z).toDouble())

                if (magnitude > FALL_THRESHOLD) {
                    handleFallDetected()
                }
            }
        }
    }

    private fun handleFallDetected() {
        // Evitar disparos múltiplos
        sensorManager.unregisterListener(this)
        
        // Disparar SOS
        val intent = Intent(this, SOSActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.putExtra("AUTO_SOS", true) // Sinalizar que foi automático
        startActivity(intent)

        // Reiniciar monitoramento após um tempo (simulado aqui apenas com Toast)
        Toast.makeText(this, getString(R.string.fall_detected_toast), Toast.LENGTH_LONG).show()
        
        // Re-registrar listener após delay se necessário (ex: via Handler)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Não utilizado
    }
}
