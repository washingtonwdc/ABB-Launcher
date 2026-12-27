package com.telafacil.launcher.features.health

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.Calendar
import java.util.concurrent.TimeUnit

object MedicineScheduler {

    fun calculateNextDelayMillis(hour: Int, minute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val target = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!target.after(now)) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
    }

    fun scheduleDaily(context: Context, medicine: Medicine) {
        if (!medicine.enabled) {
            cancel(context, medicine.id)
            return
        }

        val delayMs = calculateNextDelayMillis(medicine.timeHour, medicine.timeMinute)
        val data = Data.Builder()
            .putString(MedicineReminderWorker.KEY_MED_ID, medicine.id)
            .putString(MedicineReminderWorker.KEY_MED_NAME, medicine.name)
            .putString(MedicineReminderWorker.KEY_MED_DOSAGE, medicine.dosage)
            .build()

        val request = OneTimeWorkRequestBuilder<MedicineReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag(medicine.id)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(medicine.id),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context, medicineId: String) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(uniqueWorkName(medicineId))
        wm.cancelAllWorkByTag(medicineId)
    }

    fun rescheduleAll(context: Context) {
        val medicines = MedicineRepository.getMedicines(context)
        medicines.filter { it.enabled }.forEach { scheduleDaily(context, it) }
    }

    private fun uniqueWorkName(medicineId: String) = "medicine_reminder_$medicineId"
}
