package com.telafacil.launcher.features.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.PhoneUtils

class BatteryReceiver : BroadcastReceiver() {

    companion object {
        private const val PREF_LAST_ALERT_MS = "battery_last_alert_ms"
        private const val ALERT_COOLDOWN_MS = 30 * 60 * 1000L // 30 minutes
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_BATTERY_LOW == intent.action) {
            notifyCaregiver(context)
        }
    }

    private fun notifyCaregiver(context: Context) {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastAlert = prefs.getLong(PREF_LAST_ALERT_MS, 0L)
        if (now - lastAlert < ALERT_COOLDOWN_MS) return

        val config = ConfigLoader.loadConfig(context)
        val validContacts = config?.sosConfiguration?.contacts
            ?.filter { PhoneUtils.isValidPhoneNumber(it) }
            ?: emptyList()

        val primaryContact = validContacts.firstOrNull() ?: return
        val message = context.getString(R.string.battery_low_sms_message)

        if (PhoneUtils.sendSms(context, primaryContact, message)) {
            prefs.edit().putLong(PREF_LAST_ALERT_MS, now).apply()
            Toast.makeText(context, context.getString(R.string.battery_low_notified), Toast.LENGTH_LONG).show()
        }
    }
}
