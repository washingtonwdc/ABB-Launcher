package com.telafacil.launcher.features.health

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.telafacil.launcher.R

class MedicineReminderWorker(
    context: Context,
    workerParams: WorkerParameters
) : Worker(context, workerParams) {

    companion object {
        const val KEY_MED_ID = "MED_ID"
        const val KEY_MED_NAME = "MED_NAME"
        const val KEY_MED_DOSAGE = "MED_DOSAGE"
        private const val CHANNEL_ID = "medication_channel"
    }

    override fun doWork(): Result {
        val medId = inputData.getString(KEY_MED_ID)
        val storedMedicine = medId?.let { MedicineRepository.getMedicineById(applicationContext, it) }

        // If the medicine was deleted or disabled, do not notify or reschedule
        if (medId != null && (storedMedicine == null || !storedMedicine.enabled)) {
            return Result.success()
        }

        val medName = storedMedicine?.name ?: inputData.getString(KEY_MED_NAME) ?: "Remédio"
        val medDosage = storedMedicine?.dosage ?: inputData.getString(KEY_MED_DOSAGE) ?: ""

        showNotification(medId ?: medName, medName, medDosage)

        // Reschedule for the next day so the reminder repeats daily
        storedMedicine?.let { MedicineScheduler.scheduleDaily(applicationContext, it) }

        return Result.success()
    }

    @SuppressLint("NotificationPermission", "MissingPermission")
    private fun showNotification(id: String, name: String, dosage: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(
                    applicationContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.medicine_label),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(applicationContext, MedicineActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle(applicationContext.getString(R.string.medicine_notification_title, name))
            .setContentText(applicationContext.getString(R.string.medicine_notification_body, dosage))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        manager.notify(id.hashCode(), builder.build())
    }
}
