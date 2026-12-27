package com.telafacil.launcher.features.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsSmsCommandTest {

    @Test
    fun `aceita formatos razoaveis do comando GPS`() {
        assertEquals("1234", GpsSmsCommand.parsePassword("GPS 1234"))
        assertEquals("1234", GpsSmsCommand.parsePassword("gps 1234"))
        assertEquals("1234", GpsSmsCommand.parsePassword("GPS1234"))
        assertEquals("Ab12Cd", GpsSmsCommand.parsePassword("  GPS: Ab12Cd  "))
        assertEquals("1234", GpsSmsCommand.parsePassword("GPS+1234"))
        assertEquals("1234", GpsSmsCommand.parsePassword("GPS - 1234"))
    }

    @Test
    fun `recusa SMS que nao e o comando GPS`() {
        assertNull(GpsSmsCommand.parsePassword("Oi mãe, tudo bem?"))
        assertNull(GpsSmsCommand.parsePassword("GPS"))
        assertNull(GpsSmsCommand.parsePassword("GPS 123"))
        assertNull(GpsSmsCommand.parsePassword("GPS 1234567890123"))
        assertNull(GpsSmsCommand.parsePassword("Onde está o GPS 1234?"))
        assertNull(GpsSmsCommand.parsePassword("GPS 1234 por favor"))
        assertNull(GpsSmsCommand.parsePassword("ABB_CMD:4821:STATUS"))
    }

    @Test
    fun `valida senha cadastrada`() {
        assertTrue(GpsSmsCommand.isValidPassword("1234"))
        assertTrue(GpsSmsCommand.isValidPassword("familia2026"))
        assertFalse(GpsSmsCommand.isValidPassword("123"))
        assertFalse(GpsSmsCommand.isValidPassword("senha com espaco"))
        assertFalse(GpsSmsCommand.isValidPassword(null))
        assertFalse(GpsSmsCommand.isValidPassword(""))
    }

    @Test
    fun `hash confere a senha certa e recusa a errada`() {
        val stored = GpsSmsCommand.hashPassword("familia2026", saltHex = "0011223344556677")
        assertFalse(stored.contains("familia2026"))
        assertTrue(GpsSmsCommand.verify("familia2026", stored))
        assertFalse(GpsSmsCommand.verify("familia2027", stored))
        assertFalse(GpsSmsCommand.verify("familia2026", null))
        assertFalse(GpsSmsCommand.verify("familia2026", "lixo-sem-formato"))
    }

    @Test
    fun `limita respostas por hora`() {
        val now = 1_000_000_000L
        var state = GpsRateLimiter.State()
        repeat(GpsRateLimiter.MAX_RESPONSES_PER_HOUR) { i ->
            assertTrue(GpsRateLimiter.canRespond(state, now + i))
            state = GpsRateLimiter.recordResponse(state, now + i)
        }
        assertFalse(GpsRateLimiter.canRespond(state, now + 10))
        // Depois da janela de 1 hora, volta a responder.
        assertTrue(GpsRateLimiter.canRespond(state, now + GpsRateLimiter.WINDOW_MS + 10))
    }

    @Test
    fun `bloqueia apos senhas erradas seguidas e libera depois`() {
        val now = 1_000_000_000L
        var state = GpsRateLimiter.State()
        repeat(GpsRateLimiter.MAX_CONSECUTIVE_FAILURES) {
            state = GpsRateLimiter.recordFailure(state, now)
        }
        assertTrue(GpsRateLimiter.isBlocked(state, now + 1))
        assertFalse(GpsRateLimiter.canRespond(state, now + 1))
        assertFalse(GpsRateLimiter.isBlocked(state, now + GpsRateLimiter.BLOCK_MS + 1))
    }

    @Test
    fun `resposta certa zera o contador de falhas`() {
        val now = 1_000_000_000L
        var state = GpsRateLimiter.State()
        repeat(3) { state = GpsRateLimiter.recordFailure(state, now) }
        state = GpsRateLimiter.recordResponse(state, now)
        assertEquals(0, state.consecutiveFailures)
    }
}
