package com.telafacil.launcher.utils

import android.content.Context
import android.net.Uri
import android.util.Log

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

        // Only match by suffix when one omits DDD (8-9 digits) and the other includes DDD (10+ digits)
        val shorter = if (normA.length <= normB.length) normA else normB
        val longer = if (normA.length <= normB.length) normB else normA
        return shorter.length in 8..9 && longer.length >= 10 && longer.endsWith(shorter)
    }

    fun isValidPhoneNumber(number: String): Boolean {
        val trimmed = number.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.drop(1).contains('+')) return false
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

    fun hasSendSmsPermission(context: Context): Boolean {
        return androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.SEND_SMS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun sendSms(context: Context, number: String, message: String): Boolean {
        if (!isValidPhoneNumber(number)) {
            Log.w(TAG, "Número inválido para envio de SMS.")
            return false
        }
        val cleanNumber = number.trim()

        if (hasSendSmsPermission(context)) {
            return try {
                val smsManager = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    context.getSystemService(android.telephony.SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    android.telephony.SmsManager.getDefault()
                }
                if (smsManager != null) {
                    val parts = smsManager.divideMessage(message)
                    if (parts.size > 1) {
                        smsManager.sendMultipartTextMessage(cleanNumber, null, parts, null, null)
                    } else {
                        smsManager.sendTextMessage(cleanNumber, null, message, null, null)
                    }
                    return true
                }
                false
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao enviar SMS automático: ${e.message}")
                false
            }
        }

        return try {
            val smsIntent = android.content.Intent(
                android.content.Intent.ACTION_SENDTO,
                Uri.parse("smsto:${Uri.encode(cleanNumber)}")
            ).apply {
                putExtra("sms_body", message)
                if (context !is android.app.Activity) {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(smsIntent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao abrir aplicativo de SMS: ${e.message}")
            false
        }
    }
}
