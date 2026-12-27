package com.telafacil.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialerBufferTest {

    @Test
    fun `supports visible plus symbol and digits up to max length`() {
        val buffer = DialerBuffer(maxLength = 6)
        assertTrue(buffer.append("+"))
        assertTrue(buffer.append("5"))
        assertTrue(buffer.append("5"))
        assertTrue(buffer.append("1"))
        assertTrue(buffer.append("1"))
        assertTrue(buffer.append("9"))
        assertFalse(buffer.append("8"))
        assertEquals("+55119", buffer.text)
    }

    @Test
    fun `restores deleted digit when undo is pressed after backspace`() {
        val buffer = DialerBuffer()
        buffer.append("99887")
        assertFalse(buffer.canUndo)

        assertTrue(buffer.backspace())
        assertEquals("9988", buffer.text)
        assertTrue(buffer.canUndo)

        assertTrue(buffer.undo())
        assertEquals("99887", buffer.text)
        assertFalse(buffer.canUndo)
    }

    @Test
    fun `restores entire number when undo is pressed after clearAll`() {
        val buffer = DialerBuffer()
        buffer.append("+5511999998888")

        assertTrue(buffer.clearAll())
        assertEquals("", buffer.text)
        assertTrue(buffer.canUndo)

        assertTrue(buffer.undo())
        assertEquals("+5511999998888", buffer.text)
    }

    @Test
    fun `plus only as first character and only once`() {
        val buffer = DialerBuffer()
        assertTrue(buffer.append("5"))
        assertFalse(buffer.append("+"))
        assertEquals("5", buffer.text)

        val international = DialerBuffer()
        assertTrue(international.append("+"))
        assertFalse(international.append("+"))
        assertTrue(international.append("55"))
        assertEquals("+55", international.text)
    }

    @Test
    fun `restore brings back typed number`() {
        val buffer = DialerBuffer()
        buffer.restore("+5511999998888")
        assertEquals("+5511999998888", buffer.text)
        assertFalse(buffer.canUndo)
    }
}
