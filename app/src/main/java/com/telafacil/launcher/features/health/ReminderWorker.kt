package com.telafacil.launcher.features.health

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.telafacil.launcher.R

class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    companion object {
        const val KEY_REMINDER_ID = "reminder_id"
        const val KEY_REMINDER_TITLE = "reminder_title"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
        private const val CHANNEL_ID = "telafacil_reminders_channel"
    }

    override fun doWork(): Result {
        val reminderId = inputData.getString(KEY_REMINDER_ID) ?: return Result.success()
        val title = inputData.getString(KEY_REMINDER_TITLE) ?: return Result.success()
        val hour = inputData.getInt(KEY_REMINDER_HOUR, 8)
        val minute = inputData.getInt(KEY_REMINDER_MINUTE, 0)

        val current = RemindersRepository.getReminders(applicationContext).firstOrNull { it.id == reminderId }
            ?: return Result.success()
        if (!current.enabled) return Result.success()

        showNotification(reminderId, title, hour, minute)

        if (current.repeatDaily) {
            ReminderScheduler.schedule(applicationContext, current)
        } else {
            RemindersRepository.saveReminder(applicationContext, current.copy(enabled = false))
        }
        return Result.success()
    }

    private fun showNotification(id: String, title: String, hour: Int, minute: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.reminders_label),
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channel)
        }

        val intent = Intent(applicationContext, RemindersActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(applicationContext.getString(R.string.reminders_notification_title, title))
            .setContentText(applicationContext.getString(R.string.reminders_notification_body, hour, minute))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        try {
            nm.notify(id.hashCode(), notif)
        } catch (_: SecurityException) {
        }
    }
}
