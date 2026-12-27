package com.telafacil.launcher.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat

object PhoneUtils {

    private const val TAG = "PhoneUtils"
    private val EMERGENCY_NUMBERS = setOf(
        "190", "192", "193", "199", "180", "188", "911", "112"
    )
    private val PLACEHOLDER_NUMBERS = setOf("123456", "000000", "00000000")

    fun digitsOnly(number: String): String = number.filter { it.isDigit() }

    /**
     * Strips leading Brazilian carrier/country prefixes (0, 55) for comparison.
     */
    fun normalizeForComparison(number: String): String {
        var digits = digitsOnly(number)
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
        }
        if (digits.startsWith("55") && digits.length >= 12) {
            digits = digits.drop(2)
        }
        if (digits.startsWith("0") && digits.length >= 11) {
            digits = digits.drop(1)
        }
        return digits
    }

    /**
     * Checks whether two phone numbers refer to the same line, handling +55, DDD, and formatting.
     */
    fun numbersMatch(first: String, second: String): Boolean {
        val normA = normalizeForComparison(first)
        val normB = normalizeForComparison(second)
        if (normA.isEmpty() || normB.isEmpty()) return false
        if (normA == normB) return true

        // Match when one omits DDD (8-9 digits) and the other includes DDD (10-11 digits)
        val shorter = if (normA.length <= normB.length) normA else normB
        val longer = if (normA.length <= normB.length) normB else normA
        return shorter.length >= 8 && longer.endsWith(shorter)
    }

    fun isValidPhoneNumber(number: String): Boolean {
        val trimmed = number.trim()
        if (trimmed.isEmpty()) return false
        if (!trimmed.all { it.isDigit() || it in "+-() *" || it == '#' }) return false
        val digits = digitsOnly(trimmed)
        if (digits in PLACEHOLDER_NUMBERS) return false
        return digits.length in 3..15
    }

    fun isEmergencyNumber(number: String): Boolean {
        val digits = digitsOnly(number)
        return digits in EMERGENCY_NUMBERS
    }

    fun buildTelUri(number: String): Uri {
        return Uri.parse("tel:${Uri.encode(number.trim())}")
    }

    fun getSmsManager(context: Context): SmsManager? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    }

    fun sendSms(context: Context, number: String, message: String): Boolean {
        if (!isValidPhoneNumber(number)) {
            Log.w(TAG, "Número inválido para envio de SMS.")
            return false
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Permissão SEND_SMS não concedida.")
            return false
        }

        return try {
            val smsManager = getSmsManager(context) ?: return false
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(number.trim(), null, parts, null, null)
            } else {
                smsManager.sendTextMessage(number.trim(), null, message, null, null)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao enviar SMS: ${e.message}")
            false
        }
    }
}
