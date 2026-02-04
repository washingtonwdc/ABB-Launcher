package com.abb.launcher.features.remote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.BatteryManager
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.abb.launcher.R
import com.abb.launcher.utils.ConfigLoader
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class RemoteConfigReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            
            for (sms in messages) {
                val body = sms.messageBody ?: ""
                val sender = sms.originatingAddress ?: continue
                
                if (body.startsWith("ABB_CMD:")) {
                    if (isAuthorizedSender(context, sender)) {
                        handleCommand(context, sender, body.substring("ABB_CMD:".length).trim())
                    } else {
                        Log.w("RemoteConfig", "Remetente não autorizado: $sender")
                    }
                }
            }
        }
    }

    private fun handleCommand(context: Context, sender: String, commandStr: String) {
        val parts = commandStr.split(":")
        val command = parts[0].uppercase()
        val args = if (parts.size > 1) parts[1] else ""

        when (command) {
            "SOS_NUM" -> updateSosNumber(context, sender, args)
            "STATUS" -> sendStatus(context, sender)
            else -> sendSms(context, sender, context.getString(R.string.remote_command_unknown, command))
        }
    }

    private fun updateSosNumber(context: Context, sender: String, newNumber: String) {
        if (newNumber.isBlank()) {
            sendSms(context, sender, context.getString(R.string.remote_error_invalid_number))
            return
        }

        try {
            val config = ConfigLoader.loadConfig(context)
            if (config != null) {
                // Atualiza a lista de contatos SOS
                val newSosConfig = config.sosConfiguration.copy(contacts = listOf(newNumber))
                val newConfig = config.copy(sosConfiguration = newSosConfig)
                
                if (ConfigLoader.saveConfig(context, newConfig)) {
                    sendSms(context, sender, context.getString(R.string.remote_config_updated, newNumber))
                } else {
                    sendSms(context, sender, context.getString(R.string.remote_config_save_error))
                }
            } else {
                sendSms(context, sender, context.getString(R.string.remote_config_save_error))
            }
        } catch (e: Exception) {
            Log.e("RemoteConfig", "Erro ao atualizar SOS: ${e.message}")
            sendSms(context, sender, context.getString(R.string.remote_config_save_error))
        }
    }

    private fun sendStatus(context: Context, sender: String) {
        // 1. Bateria
        val batteryStatus: Intent? = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level != -1 && scale != -1) (level * 100 / scale) else 0

        var statusMsg = context.getString(R.string.remote_status_header, batteryPct)

        // 2. Localização (Async)
        try {
            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener { location: Location? ->
                    if (location != null) {
                        statusMsg += "\n" + context.getString(
                            R.string.remote_status_location,
                            location.latitude.toString(),
                            location.longitude.toString()
                        )
                    } else {
                        statusMsg += "\n" + context.getString(R.string.remote_status_location_unavailable)
                    }
                    sendSms(context, sender, statusMsg)
                }
                .addOnFailureListener {
                    statusMsg += "\n" + context.getString(R.string.remote_status_location_error)
                    sendSms(context, sender, statusMsg)
                }
        } catch (e: SecurityException) {
            statusMsg += "\n" + context.getString(R.string.remote_status_location_no_permission)
            sendSms(context, sender, statusMsg)
        } catch (e: Exception) {
            Log.e("RemoteConfig", "Erro ao obter localização: ${e.message}")
            statusMsg += "\n" + context.getString(R.string.remote_status_location_error)
            sendSms(context, sender, statusMsg)
        }
    }

    private fun sendSms(context: Context, number: String, message: String) {
        try {
            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
                Log.w("RemoteConfig", "Permissão SEND_SMS não concedida.")
                return
            }
            val smsManager = context.getSystemService(SmsManager::class.java) ?: run {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager.sendTextMessage(number, null, message, null, null)
        } catch (e: Exception) {
            Log.e("RemoteConfig", "Erro ao enviar SMS: ${e.message}")
        }
    }

    private fun isAuthorizedSender(context: Context, sender: String): Boolean {
        val sosContacts = try {
            val config = ConfigLoader.loadConfig(context)
            config?.sosConfiguration?.contacts ?: emptyList()
        } catch (e: Exception) {
            Log.e("RemoteConfig", "Erro ao carregar configuração: ${e.message}")
            emptyList()
        }
        if (sosContacts.isEmpty()) return false
        val normalizedSender = normalizePhone(sender)
        return sosContacts.any { normalizePhone(it) == normalizedSender }
    }

    private fun normalizePhone(number: String): String {
        return number.filter { it.isDigit() }
    }
}
