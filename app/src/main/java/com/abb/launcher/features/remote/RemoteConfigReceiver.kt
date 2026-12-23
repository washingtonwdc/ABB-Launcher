package com.abb.launcher.features.remote

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.util.Log
import androidx.core.content.ContextCompat
import com.abb.launcher.utils.ConfigLoader
import com.abb.launcher.utils.HardwareUtils
import com.abb.launcher.utils.PhoneUtils
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.concurrent.atomic.AtomicBoolean

class RemoteConfigReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "RemoteConfigReceiver"
        const val PREF_REMOTE_ENABLED = "remote_config_enabled"
        const val PREF_REMOTE_PIN = "remote_config_pin"
        private const val LOCATION_TIMEOUT_MS = 8_000L
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PREF_REMOTE_ENABLED, false)) return

        val expectedPin = prefs.getString(PREF_REMOTE_PIN, null)
        if (!RemoteCommandParser.isValidPin(expectedPin)) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Concatenate multi-part SMS PDUs per sender
        val groupedBySender = linkedMapOf<String, StringBuilder>()
        for (sms in messages) {
            val sender = sms.originatingAddress ?: continue
            val body = sms.messageBody ?: continue
            groupedBySender.getOrPut(sender) { StringBuilder() }.append(body)
        }

        for ((sender, bodyBuilder) in groupedBySender) {
            val fullBody = bodyBuilder.toString().trim()
            if (!fullBody.startsWith(RemoteCommandParser.PREFIX, ignoreCase = true)) continue

            if (!isAuthorizedSender(context, sender)) {
                Log.w(TAG, "Remetente não autorizado bloqueado.")
                continue
            }

            when (val command = RemoteCommandParser.parse(fullBody, expectedPin)) {
                is RemoteCommand.UpdateSosNumber -> {
                    updateSosNumber(context, sender, command.phoneNumber)
                }
                is RemoteCommand.Status -> {
                    val pendingResult = goAsync()
                    sendStatusAsync(context.applicationContext, sender, pendingResult)
                }
                is RemoteCommand.Invalid -> {
                    PhoneUtils.sendSms(context, sender, "ABB Erro: ${command.reason}")
                }
                null -> Unit
            }
        }
    }

    private fun updateSosNumber(context: Context, sender: String, newNumber: String) {
        val config = ConfigLoader.loadConfig(context) ?: return
        val existingValid = config.sosConfiguration.contacts
            .filter { PhoneUtils.isValidPhoneNumber(it) && !PhoneUtils.numbersMatch(it, newNumber) }
        val updatedContacts = listOf(newNumber) + existingValid
        val newSosConfig = config.sosConfiguration.copy(contacts = updatedContacts)
        val newConfig = config.copy(sosConfiguration = newSosConfig)

        if (ConfigLoader.saveConfig(context, newConfig)) {
            PhoneUtils.sendSms(context, sender, "ABB: Contato principal SOS atualizado para $newNumber")
        } else {
            PhoneUtils.sendSms(context, sender, "ABB Erro: Não foi possível salvar configuração.")
        }
    }

    private fun sendStatusAsync(
        context: Context,
        sender: String,
        pendingResult: PendingResult
    ) {
        val batteryPct = HardwareUtils.readBatteryPercentage(context)
        val batteryLabel = batteryPct?.let { "$it%" } ?: "Indisponível"
        val baseMsg = "ABB Status:\nBateria: $batteryLabel"

        val hasLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (!hasLocation) {
            PhoneUtils.sendSms(context, sender, "$baseMsg\nLoc: Sem permissão")
            pendingResult.finish()
            return
        }

        val completed = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())
        val finishOnce: (String) -> Unit = { finalMsg ->
            if (completed.compareAndSet(false, true)) {
                mainHandler.removeCallbacksAndMessages(null)
                PhoneUtils.sendSms(context, sender, finalMsg)
                pendingResult.finish()
            }
        }

        mainHandler.postDelayed({
            finishOnce("$baseMsg\nLoc: Tempo esgotado (GPS indisponível)")
        }, LOCATION_TIMEOUT_MS)

        try {
            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener { location: Location? ->
                    if (location != null) {
                        finishOnce("$baseMsg\nLoc: https://maps.google.com/?q=${location.latitude},${location.longitude}")
                    } else {
                        finishOnce("$baseMsg\nLoc: Indisponível (GPS)")
                    }
                }
                .addOnFailureListener {
                    finishOnce("$baseMsg\nLoc: Erro ao obter")
                }
        } catch (e: SecurityException) {
            finishOnce("$baseMsg\nLoc: Sem permissão")
        }
    }

    private fun isAuthorizedSender(context: Context, sender: String): Boolean {
        val config = ConfigLoader.loadConfig(context)
        val sosContacts = config?.sosConfiguration?.contacts
            ?.filter { PhoneUtils.isValidPhoneNumber(it) }
            ?: emptyList()
        if (sosContacts.isEmpty()) return false
        return sosContacts.any { PhoneUtils.numbersMatch(it, sender) }
    }
}
