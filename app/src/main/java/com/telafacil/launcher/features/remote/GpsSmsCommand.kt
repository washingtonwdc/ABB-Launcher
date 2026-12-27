package com.telafacil.launcher.features.remote

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Comando SMS de localização: "GPS <senha>" (ex.: "GPS 1234").
 *
 * Segurança:
 * - A senha é definida pelo usuário nas Configurações; sem senha cadastrada a
 *   função fica desligada. Não existe senha padrão no código.
 * - A senha é guardada apenas como hash SHA-256 com salt aleatório
 *   (formato "saltHex:hashHex"), nunca em texto puro.
 * - Senha errada não gera resposta nenhuma (silêncio total), para não revelar
 *   que a função existe. O limite de tentativas fica em [GpsRateLimiter].
 */
object GpsSmsCommand {

    const val MIN_PASSWORD_LENGTH = 4
    const val MAX_PASSWORD_LENGTH = 12

    // Aceita "GPS 1234", "gps1234", "GPS:1234", "GPS+1234", espaços extras.
    private val COMMAND_REGEX = Regex(
        """^\s*GPS[\s:+\-]*([A-Za-z0-9]{$MIN_PASSWORD_LENGTH,$MAX_PASSWORD_LENGTH})\s*$""",
        RegexOption.IGNORE_CASE
    )

    /** Retorna a senha enviada, ou null se o SMS não for o comando GPS. */
    fun parsePassword(rawBody: String): String? =
        COMMAND_REGEX.matchEntire(rawBody.trim())?.groupValues?.get(1)

    fun isValidPassword(password: String?): Boolean {
        if (password.isNullOrBlank()) return false
        val trimmed = password.trim()
        return trimmed.length in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH &&
            trimmed.all { it.isLetterOrDigit() }
    }

    /** Gera "saltHex:hashHex" para guardar nas preferências. */
    fun hashPassword(password: String, saltHex: String = randomSaltHex()): String =
        "$saltHex:${digestHex(saltHex, password.trim())}"

    /** Confere a senha enviada contra o hash guardado, em tempo constante. */
    fun verify(password: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return false
        val parts = storedHash.split(":", limit = 2)
        if (parts.size != 2) return false
        val candidate = digestHex(parts[0], password.trim())
        return MessageDigest.isEqual(
            candidate.toByteArray(Charsets.UTF_8),
            parts[1].toByteArray(Charsets.UTF_8)
        )
    }

    private fun digestHex(saltHex: String, password: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$saltHex:$password".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun randomSaltHex(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Limite de tentativas do comando GPS (lógica pura; a persistência fica no
 * receiver): no máximo [MAX_RESPONSES_PER_HOUR] respostas por hora e bloqueio
 * temporário após [MAX_CONSECUTIVE_FAILURES] senhas erradas seguidas.
 */
object GpsRateLimiter {

    const val MAX_RESPONSES_PER_HOUR = 5
    const val WINDOW_MS = 60L * 60L * 1000L
    const val MAX_CONSECUTIVE_FAILURES = 5
    const val BLOCK_MS = 30L * 60L * 1000L

    data class State(
        val responseTimestampsMs: List<Long> = emptyList(),
        val consecutiveFailures: Int = 0,
        val blockedUntilMs: Long = 0L
    )

    fun isBlocked(state: State, nowMs: Long): Boolean = nowMs < state.blockedUntilMs

    fun canRespond(state: State, nowMs: Long): Boolean {
        if (isBlocked(state, nowMs)) return false
        val recent = state.responseTimestampsMs.count { nowMs - it < WINDOW_MS }
        return recent < MAX_RESPONSES_PER_HOUR
    }

    fun recordResponse(state: State, nowMs: Long): State = state.copy(
        responseTimestampsMs = state.responseTimestampsMs.filter { nowMs - it < WINDOW_MS } + nowMs,
        consecutiveFailures = 0
    )

    fun recordFailure(state: State, nowMs: Long): State {
        val failures = state.consecutiveFailures + 1
        return if (failures >= MAX_CONSECUTIVE_FAILURES) {
            state.copy(consecutiveFailures = 0, blockedUntilMs = nowMs + BLOCK_MS)
        } else {
            state.copy(consecutiveFailures = failures)
        }
    }
}
