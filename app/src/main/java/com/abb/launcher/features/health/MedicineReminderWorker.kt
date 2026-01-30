package com.abb.launcher.features.health

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.abb.launcher.R

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat

class MedicineReminderWorker(context: Context, workerParams: WorkerParameters) : Worker(context, workerParams) {

    override fun doWork(): Result {
        val medName = inputData.getString("MED_NAME") ?: applicationContext.getString(R.string.medicine_default_name)
        val medDosage = inputData.getString("MED_DOSAGE") ?: ""

        showNotification(medName, medDosage)

        return Result.success()
    }

    @SuppressLint("NotificationPermission", "MissingPermission")
    private fun showNotification(name: String, dosage: String) {
        if (Build.VERSION.SDK_INT >= 33) {
            if (ActivityCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                // Permissão não concedida, não podemos mostrar notificação
                return
            }
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "medication_channel"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                applicationContext.getString(R.string.medicine_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val builder = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground) // Use um ícone apropriado se tiver
            .setContentTitle(applicationContext.getString(R.string.medicine_notification_title, name))
            .setContentText(applicationContext.getString(R.string.medicine_notification_text, dosage))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
        
        // TODO: Adicionar PendingIntent para abrir Activity com foto do remédio

        manager.notify(name.hashCode(), builder.build())
    }
}
