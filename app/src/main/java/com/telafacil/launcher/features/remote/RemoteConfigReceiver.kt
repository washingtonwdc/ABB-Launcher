package com.telafacil.launcher.features.remote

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
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.HardwareUtils
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.SeniorPrefs
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class RemoteConfigReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "RemoteConfigReceiver"
        const val PREF_REMOTE_ENABLED = "remote_config_enabled"
        const val PREF_REMOTE_PIN = "remote_config_pin"
        // 5s: folga dentro do goAsync() (~10s) mesmo em aparelho lento.
        private const val LOCATION_TIMEOUT_MS = 5_000L
        private const val PREF_GPS_RATE_RESPONSES = "gps_rate_responses"
        private const val PREF_GPS_RATE_FAILURES = "gps_rate_failures"
        private const val PREF_GPS_RATE_BLOCKED_UNTIL = "gps_rate_blocked_until"
        private const val PREF_GPS_SMS_LOG = "gps_sms_log"
        private const val GPS_LOG_MAX_ENTRIES = 50
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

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

            // Comando "GPS <senha>": responde a localização ao solicitante.
            val gpsPassword = GpsSmsCommand.parsePassword(fullBody)
            if (gpsPassword != null) {
                handleGpsCommand(context, sender, gpsPassword)
                continue
            }

            if (!prefs.getBoolean(PREF_REMOTE_ENABLED, false)) continue
            val expectedPin = prefs.getString(PREF_REMOTE_PIN, null)
            if (!RemoteCommandParser.isValidPin(expectedPin)) continue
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

    /**
     * "GPS <senha>": se a função estiver ligada, houver senha cadastrada e ela
     * conferir, responde por SMS ao solicitante com o link do Google Maps.
     * Senha errada, função desligada, bloqueio ou limite atingido = silêncio
     * total, para não revelar que a função existe.
     */
    private fun handleGpsCommand(context: Context, sender: String, password: String) {
        if (!SeniorPrefs.isGpsSmsEnabled(context)) return
        val storedHash = SeniorPrefs.getGpsSmsPasswordHash(context) ?: return

        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        var state = loadGpsRateState(prefs)
        if (GpsRateLimiter.isBlocked(state, now)) return

        if (!GpsSmsCommand.verify(password, storedHash)) {
            saveGpsRateState(prefs, GpsRateLimiter.recordFailure(state, now))
            return
        }
        if (!GpsRateLimiter.canRespond(state, now)) return

        state = GpsRateLimiter.recordResponse(state, now)
        saveGpsRateState(prefs, state)
        logGpsResponse(prefs, sender, now)

        val pendingResult = goAsync()
        sendLocationAsync(context.applicationContext, sender, pendingResult)
    }

    private fun loadGpsRateState(prefs: android.content.SharedPreferences): GpsRateLimiter.State {
        val timestamps = prefs.getString(PREF_GPS_RATE_RESPONSES, null)
            ?.split(",")
            ?.mapNotNull { it.toLongOrNull() }
            ?: emptyList()
        return GpsRateLimiter.State(
            responseTimestampsMs = timestamps,
            consecutiveFailures = prefs.getInt(PREF_GPS_RATE_FAILURES, 0),
            blockedUntilMs = prefs.getLong(PREF_GPS_RATE_BLOCKED_UNTIL, 0L)
        )
    }

    private fun saveGpsRateState(
        prefs: android.content.SharedPreferences,
        state: GpsRateLimiter.State
    ) {
        prefs.edit()
            .putString(PREF_GPS_RATE_RESPONSES, state.responseTimestampsMs.joinToString(","))
            .putInt(PREF_GPS_RATE_FAILURES, state.consecutiveFailures)
            .putLong(PREF_GPS_RATE_BLOCKED_UNTIL, state.blockedUntilMs)
            .apply()
    }

    /** Log local (só no aparelho) de data/número de cada resposta GPS. */
    private fun logGpsResponse(
        prefs: android.content.SharedPreferences,
        sender: String,
        nowMs: Long
    ) {
        val existing = prefs.getString(PREF_GPS_SMS_LOG, null)
            ?.split("\n")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        val updated = (existing + "$nowMs|$sender").takeLast(GPS_LOG_MAX_ENTRIES)
        prefs.edit().putString(PREF_GPS_SMS_LOG, updated.joinToString("\n")).apply()
    }

    private fun sendLocationAsync(
        context: Context,
        sender: String,
        pendingResult: PendingResult
    ) {
        val hasLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (!hasLocation) {
            PhoneUtils.sendSms(
                context, sender,
                "ABB: Localização indisponível (sem permissão de localização no aparelho)."
            )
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
        val unavailable = "ABB: Localização indisponível no momento (GPS desligado ou sem sinal)."

        fun locationMessage(location: Location, isLastKnown: Boolean): String {
            val time = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR"))
                .format(Date(if (location.time > 0) location.time else System.currentTimeMillis()))
            val accuracy = if (location.hasAccuracy()) {
                "\nPrecisão: ~${location.accuracy.toInt()} m"
            } else {
                ""
            }
            // Última localização conhecida: dizer a idade, nunca fingir que é atual.
            val age = if (isLastKnown && location.time > 0) {
                val ageMin = ((System.currentTimeMillis() - location.time) / 60_000L).coerceAtLeast(0)
                "\nÚltima localização conhecida (há ~$ageMin min)"
            } else {
                ""
            }
            return "ABB Localização:\n" +
                "https://maps.google.com/?q=${location.latitude},${location.longitude}" +
                accuracy + age + "\nHorário: $time"
        }

        try {
            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
            // Fallback: sem ACCESS_BACKGROUND_LOCATION, com o app fechado o
            // getCurrentLocation tende a voltar null (permissão "durante o
            // uso"). A última localização conhecida costuma existir e é
            // muito melhor que "indisponível" para a família — com idade e
            // precisão declaradas. Pedir "o tempo todo" fica como opção do
            // cuidador (declaração extra no Play), documentado no PR.
            var lastKnown: Location? = null
            fusedLocationClient.lastLocation
                .addOnSuccessListener { lastKnown = it }
            mainHandler.postDelayed({
                val fallback = lastKnown
                if (fallback != null) finishOnce(locationMessage(fallback, isLastKnown = true))
                else finishOnce(unavailable)
            }, LOCATION_TIMEOUT_MS)
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener { location: Location? ->
                    val fallback = lastKnown
                    when {
                        location != null -> finishOnce(locationMessage(location, isLastKnown = false))
                        fallback != null -> finishOnce(locationMessage(fallback, isLastKnown = true))
                        else -> finishOnce(unavailable)
                    }
                }
                .addOnFailureListener {
                    val fallback = lastKnown
                    if (fallback != null) finishOnce(locationMessage(fallback, isLastKnown = true))
                    else finishOnce(unavailable)
                }
        } catch (e: SecurityException) {
            finishOnce(unavailable)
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
