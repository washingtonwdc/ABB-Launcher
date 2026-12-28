package com.telafacil.launcher.features.shield

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import androidx.core.content.ContextCompat
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.PhoneUtils

class CallShieldService : CallScreeningService() {

    companion object {
        private const val TAG = "CallShieldService"
    }

    override fun onScreenCall(callDetails: Call.Details) {
        val allowResponse = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()

        // Never block outgoing calls on Android 10+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondToCall(callDetails, allowResponse)
            return
        }

        val isShieldEnabled = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            .getBoolean("shield_enabled", false)
        if (!isShieldEnabled) {
            respondToCall(callDetails, allowResponse)
            return
        }

        val phoneNumber = callDetails.handle?.schemeSpecificPart
        val filterMode = com.telafacil.launcher.utils.SeniorPrefs.getCallFilterMode(this)
        if (phoneNumber.isNullOrBlank()) {
            if (filterMode != com.telafacil.launcher.utils.CallFilterMode.ALLOW_ALL_EXCEPT_BLACKLIST) {
                Log.d(TAG, "Bloqueando chamada com número oculto/restrito (modo $filterMode).")
                respondBlocked(callDetails)
            } else {
                respondToCall(callDetails, allowResponse)
            }
            return
        }

        // Always allow emergency numbers, configured SOS contacts, and trusted auto-answer family number
        if (PhoneUtils.isEmergencyNumber(phoneNumber) ||
            isSosContact(phoneNumber) ||
            com.telafacil.launcher.utils.SeniorPrefs.shouldAutoAnswer(this, phoneNumber)
        ) {
            respondToCall(callDetails, allowResponse)
            return
        }

        // 1. Explicit Blacklist always blocks (except emergency/SOS above)
        if (com.telafacil.launcher.utils.CallFilterRepository.isBlacklisted(this, phoneNumber)) {
            Log.d(TAG, "Bloqueando chamada da Lista Negra.")
            respondBlocked(callDetails)
            return
        }

        val allowlisted = com.telafacil.launcher.utils.CallFilterRepository.isAllowlisted(this, phoneNumber)
        val isFavorite = com.telafacil.launcher.utils.CallFilterRepository.isFavorite(this, phoneNumber)

        when (com.telafacil.launcher.utils.SeniorPrefs.getCallFilterMode(this)) {
            com.telafacil.launcher.utils.CallFilterMode.ALLOW_ALL_EXCEPT_BLACKLIST -> {
                respondToCall(callDetails, allowResponse)
                return
            }
            com.telafacil.launcher.utils.CallFilterMode.ALLOWLIST_ONLY -> {
                if (allowlisted) {
                    respondToCall(callDetails, allowResponse)
                } else {
                    Log.d(TAG, "Bloqueando chamada fora da Lista Permitida.")
                    respondBlocked(callDetails)
                }
                return
            }
            com.telafacil.launcher.utils.CallFilterMode.FAVORITES_AND_ALLOWLIST -> {
                if (allowlisted || isFavorite) {
                    respondToCall(callDetails, allowResponse)
                } else {
                    Log.d(TAG, "Bloqueando chamada fora de Favoritos e Lista Permitida.")
                    respondBlocked(callDetails)
                }
                return
            }
            com.telafacil.launcher.utils.CallFilterMode.CONTACTS_ONLY -> {
                if (allowlisted || isFavorite) {
                    respondToCall(callDetails, allowResponse)
                    return
                }
                // Fail-open if READ_CONTACTS permission is missing so family calls are never blocked
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    Log.w(TAG, "READ_CONTACTS não concedida; permitindo chamada (fail-open).")
                    respondToCall(callDetails, allowResponse)
                    return
                }
                val contactCheck = isSavedContact(phoneNumber)
                if (contactCheck == null || contactCheck) {
                    respondToCall(callDetails, allowResponse)
                    return
                }
                Log.d(TAG, "Bloqueando chamada de número desconhecido.")
                respondBlocked(callDetails)
            }
        }
    }

    private fun respondBlocked(callDetails: Call.Details) {
        val blockResponse = CallResponse.Builder()
            .setDisallowCall(true)
            .setRejectCall(true)
            .setSkipCallLog(false)
            .setSkipNotification(true)
            .build()
        respondToCall(callDetails, blockResponse)
    }

    private fun isSosContact(number: String): Boolean {
        val sosContacts = ConfigLoader.loadConfig(this)?.sosConfiguration?.contacts ?: emptyList()
        return sosContacts.any { PhoneUtils.isValidPhoneNumber(it) && PhoneUtils.numbersMatch(it, number) }
    }

    /**
     * Returns true if found in contacts, false if definitely not found, or null on query error (fail-open).
     */
    private fun isSavedContact(number: String): Boolean? {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao consultar contatos (fail-open): ${e.message}")
            null
        }
    }
}
