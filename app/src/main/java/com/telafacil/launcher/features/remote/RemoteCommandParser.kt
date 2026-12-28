package com.telafacil.launcher.features.remote

import com.telafacil.launcher.utils.PhoneUtils

sealed class RemoteCommand {
    data object Status : RemoteCommand()
    data class UpdateSosNumber(val phoneNumber: String) : RemoteCommand()
    data class Invalid(val reason: String) : RemoteCommand()
}

/**
 * Parses caregiver SMS commands in the format:
 *   ABB_CMD:<PIN>:STATUS
 *   ABB_CMD:<PIN>:SOS_NUM:<phone>
 */
object RemoteCommandParser {

    const val PREFIX = "ABB_CMD:"
    const val MIN_PIN_LENGTH = 4

    fun isValidPin(pin: String?): Boolean {
        if (pin.isNullOrBlank()) return false
        val trimmed = pin.trim()
        return trimmed.length in MIN_PIN_LENGTH..8 && trimmed.all { it.isDigit() }
    }

    fun parse(rawBody: String, expectedPin: String?): RemoteCommand? {
        val trimmedBody = rawBody.trim()
        if (!trimmedBody.startsWith(PREFIX, ignoreCase = true)) {
            return null
        }

        if (!isValidPin(expectedPin)) {
            return RemoteCommand.Invalid("PIN remoto não configurado no aparelho.")
        }

        val payload = trimmedBody.substring(PREFIX.length).trim()
        val parts = payload.split(":", limit = 3)
        if (parts.size < 2) {
            return RemoteCommand.Invalid("Formato inválido. Use ABB_CMD:<PIN>:STATUS ou ABB_CMD:<PIN>:SOS_NUM:<NUMERO>.")
        }

        val providedPin = parts[0].trim()
        if (providedPin != expectedPin!!.trim()) {
            return RemoteCommand.Invalid("PIN incorreto.")
        }

        val command = parts[1].trim().uppercase()
        val arg = if (parts.size >= 3) parts[2].trim() else ""

        return when (command) {
            "STATUS" -> RemoteCommand.Status
            "SOS_NUM" -> {
                if (PhoneUtils.isValidPhoneNumber(arg)) {
                    RemoteCommand.UpdateSosNumber(arg)
                } else {
                    RemoteCommand.Invalid("Número de telefone inválido.")
                }
            }
            else -> RemoteCommand.Invalid("Comando desconhecido: $command")
        }
    }
}
