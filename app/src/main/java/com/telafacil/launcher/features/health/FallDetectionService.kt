package com.telafacil.launcher.features.health

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.telafacil.launcher.R
import com.telafacil.launcher.SOSActivity
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorRingtoneHelper

class FallDetectionService : Service(), SensorEventListener {

    companion object {
        private const val TAG = "FallDetectionService"
        private const val MONITOR_CHANNEL_ID = "fall_detection_channel"
        private const val ALERT_CHANNEL_ID = "fall_alert_channel_v2"
        private const val FOREGROUND_NOTIFICATION_ID = 1
        private const val ALERT_NOTIFICATION_ID = 2
        const val PREF_FALL_DETECTION_ENABLED = "fall_detection_enabled"
    }

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private var fallDetector = FallDetector()
    private var isListenerRegistered = false
    private var isScreenReceiverRegistered = false

    private val screenOnReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_ON) return
            if (!SeniorPrefs.isSeniorLockScreenEnabled(this@FallDetectionService)) return
            if (com.telafacil.launcher.LockScreenActivity.isCurrentlyShowing) return
            val lockIntent = Intent(this@FallDetectionService, com.telafacil.launcher.LockScreenActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            try {
                startActivity(lockIntent)
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        createNotificationChannels()
        startAsForeground()
        registerScreenOnReceiver()
    }

    private fun registerScreenOnReceiver() {
        if (isScreenReceiverRegistered) return
        val filter = android.content.IntentFilter(Intent.ACTION_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOnReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenOnReceiver, filter)
        }
        isScreenReceiverRegistered = true
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)

            val monitorChannel = NotificationChannel(
                MONITOR_CHANNEL_ID,
                getString(R.string.fall_channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(monitorChannel)

            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID,
                getString(R.string.fall_channel_alert_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(alertChannel)
        }
    }

    private fun startAsForeground() {
        val notification: Notification = NotificationCompat.Builder(this, MONITOR_CHANNEL_ID)
            .setContentTitle(getString(R.string.fall_monitoring_title))
            .setContentText(getString(R.string.fall_monitoring_text))
            .setSmallIcon(R.drawable.ic_sos)
            .setOngoing(true)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao iniciar foreground service: ${e.message}")
            com.telafacil.launcher.utils.CrashReporter.recordException("FallDetectionService.startAsForeground", e)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PREF_FALL_DETECTION_ENABLED, false)) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Aplica a sensibilidade calibrada nas Configurações (padrão = limiares originais)
        val sensitivity = SeniorPrefs.getFallSensitivity(this)
        fallDetector = FallDetector(
            freeFallThreshold = sensitivity.freeFallThreshold,
            impactThreshold = sensitivity.impactThreshold
        )

        registerAccelerometer()
        return START_STICKY
    }

    private fun registerAccelerometer() {
        if (isListenerRegistered) return
        accelerometer?.let { sensor ->
            isListenerRegistered = sensorManager.registerListener(
                this,
                sensor,
                SensorManager.SENSOR_DELAY_GAME
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isListenerRegistered) {
            sensorManager.unregisterListener(this)
            isListenerRegistered = false
        }
        if (isScreenReceiverRegistered) {
            try {
                unregisterReceiver(screenOnReceiver)
            } catch (_: Exception) {
            }
            isScreenReceiverRegistered = false
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent?) {
        val sensorEvent = event ?: return
        if (sensorEvent.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val detected = fallDetector.onAccelerometerSample(
            x = sensorEvent.values[0],
            y = sensorEvent.values[1],
            z = sensorEvent.values[2],
            timestampMs = SystemClock.elapsedRealtime()
        )

        if (detected) {
            handleFallDetected()
        }
    }

    private fun handleFallDetected() {
        // Toque próprio bem alto junto do alerta de queda
        SeniorRingtoneHelper.preview(this, SeniorPrefs.getRingtoneChoice(this))
        val sosIntent = Intent(this, SOSActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("AUTO_SOS", true)
        }

        // Full-Screen Intent notification works reliably on Android 10-14 even when locked/backgrounded
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            ALERT_NOTIFICATION_ID,
            sosIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertNotification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sos)
            .setContentTitle(getString(R.string.fall_detected_title))
            .setContentText(getString(R.string.fall_detected_notification_text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .build()

        val canPostNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        if (canPostNotifications) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(ALERT_NOTIFICATION_ID, alertNotification)
        }

        // Also attempt direct launch when app is in foreground / permitted
        try {
            startActivity(sosIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Abertura direta da SOSActivity bloqueada; usando notificação Full-Screen.")
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not used
    }
}
