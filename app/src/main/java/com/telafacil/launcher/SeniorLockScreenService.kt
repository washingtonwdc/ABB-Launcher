package com.telafacil.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.telafacil.launcher.telecom.CallManager
import com.telafacil.launcher.utils.SeniorPrefs

/**
 * Serviço leve dedicado à Tela de Bloqueio Sênior, independente da detecção de queda.
 * Garante que a tela de bloqueio não interrompa chamadas ativas nem a tela de emergência SOS.
 */
class SeniorLockScreenService : Service() {

    companion object {
        private const val CHANNEL_ID = "senior_lock_screen_channel"
        private const val NOTIFICATION_ID = 2042

        fun syncState(context: Context) {
            val intent = Intent(context, SeniorLockScreenService::class.java)
            if (SeniorPrefs.isSeniorLockScreenEnabled(context)) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                } catch (_: Exception) {
                }
            } else {
                try {
                    context.stopService(intent)
                } catch (_: Exception) {
                }
            }
        }
    }

    private var isReceiverRegistered = false

    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_ON) return
            if (!SeniorPrefs.isSeniorLockScreenEnabled(this@SeniorLockScreenService)) return
            if (LockScreenActivity.isCurrentlyShowing) return
            if (SOSActivity.isCurrentlyShowing) return
            if (CallManager.currentCall.value != null) return

            val lockIntent = Intent(this@SeniorLockScreenService, LockScreenActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            try {
                startActivity(lockIntent)
            } catch (_: Exception) {
                try {
                    val pi = android.app.PendingIntent.getActivity(
                        this@SeniorLockScreenService,
                        101,
                        lockIntent,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                    val fullScreenNotif = NotificationCompat.Builder(this@SeniorLockScreenService, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_launcher_foreground)
                        .setContentTitle(getString(R.string.app_name))
                        .setContentText(getString(R.string.lock_screen_service_active))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setFullScreenIntent(pi, true)
                        .setAutoCancel(true)
                        .build()
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(NOTIFICATION_ID + 1, fullScreenNotif)
                } catch (_: Exception) {}
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startAsForeground()
        registerReceiverSafe()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!SeniorPrefs.isSeniorLockScreenEnabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        registerReceiverSafe()
        return START_STICKY
    }

    override fun onDestroy() {
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(screenOnReceiver)
            } catch (_: Exception) {
            }
            isReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerReceiverSafe() {
        if (isReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOnReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenOnReceiver, filter)
        }
        isReceiverRegistered = true
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.settings_lock_screen_label),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun startAsForeground() {
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.lock_screen_service_active))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                androidx.core.app.ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
        }
    }
}
