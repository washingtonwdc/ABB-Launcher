package com.telafacil.launcher.features.health

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object ReminderScheduler {

    fun schedule(context: Context, reminder: Reminder) {
        if (!reminder.enabled) {
            cancel(context, reminder.id)
            return
        }

        val delayMs = MedicineScheduler.calculateNextDelayMillis(reminder.timeHour, reminder.timeMinute)
        val data = Data.Builder()
            .putString(ReminderWorker.KEY_REMINDER_ID, reminder.id)
            .putString(ReminderWorker.KEY_REMINDER_TITLE, reminder.title)
            .putInt(ReminderWorker.KEY_REMINDER_HOUR, reminder.timeHour)
            .putInt(ReminderWorker.KEY_REMINDER_MINUTE, reminder.timeMinute)
            .build()

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag(reminder.id)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(reminder.id),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context, reminderId: String) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(uniqueWorkName(reminderId))
        wm.cancelAllWorkByTag(reminderId)
    }

    fun rescheduleAll(context: Context) {
        RemindersRepository.getReminders(context)
            .filter { it.enabled }
            .forEach { schedule(context, it) }
    }

    private fun uniqueWorkName(reminderId: String) = "general_reminder_$reminderId"
}
