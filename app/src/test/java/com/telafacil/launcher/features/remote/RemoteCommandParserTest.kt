package com.telafacil.launcher.features.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteCommandParserTest {

    @Test
    fun `validates PIN length and numeric characters`() {
        assertTrue(RemoteCommandParser.isValidPin("4821"))
        assertTrue(RemoteCommandParser.isValidPin("12345678"))
        assertFalse(RemoteCommandParser.isValidPin("123"))
        assertFalse(RemoteCommandParser.isValidPin("12a4"))
        assertFalse(RemoteCommandParser.isValidPin(null))
    }

    @Test
    fun `parses authenticated STATUS and SOS_NUM commands`() {
        assertEquals(RemoteCommand.Status, RemoteCommandParser.parse("ABB_CMD:4821:STATUS", "4821"))
        assertEquals(
            RemoteCommand.UpdateSosNumber("+5511999998888"),
            RemoteCommandParser.parse("ABB_CMD:4821:SOS_NUM:+5511999998888", "4821")
        )
    }

    @Test
    fun `rejects wrong PIN, invalid phone, and ignores non-command SMS`() {
        assertNull(RemoteCommandParser.parse("Oi mãe, tudo bem?", "4821"))
        assertTrue(RemoteCommandParser.parse("ABB_CMD:9999:STATUS", "4821") is RemoteCommand.Invalid)
        assertTrue(RemoteCommandParser.parse("ABB_CMD:4821:SOS_NUM:123456", "4821") is RemoteCommand.Invalid)
        assertTrue(RemoteCommandParser.parse("ABB_CMD:4821:STATUS", null) is RemoteCommand.Invalid)
    }
}
