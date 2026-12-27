package com.telafacil.launcher.features.health

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class MedicineBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            MedicineScheduler.rescheduleAll(context.applicationContext)
            ReminderScheduler.rescheduleAll(context.applicationContext)
        }
    }
}
