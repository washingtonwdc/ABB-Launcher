package com.telafacil.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomShortcutsAndTtsTest {

    @Test
    fun `custom shortcut slot calculation respects 1x1 2x1 2x2 2x3 limits`() {
        val list = listOf(
            CustomShortcut("1", CustomShortcutType.CONTACT, "Filha Maria", phone = "11999998888", colSpan = 2, rowSpan = 2),
            CustomShortcut("2", CustomShortcutType.APP, "WhatsApp", packageName = "com.whatsapp", colSpan = 1, rowSpan = 1)
        )
        assertEquals(5, CustomShortcutsRepository.usedSlots(list))
        assertEquals(1, CustomShortcutsRepository.freeSlots(list))
        assertTrue(CustomShortcutsRepository.canAdd(list, colSpan = 1, rowSpan = 1))
        assertFalse(CustomShortcutsRepository.canAdd(list, colSpan = 2, rowSpan = 1))
    }

    @Test
    fun `tts voice scoring prioritizes natural pt-BR voices over compact or non-Portuguese`() {
        val naturalBr = SeniorTtsHelper.scoreVoiceName("pt-br-x-ptd-network-natural", "pt-BR", isNetwork = true, quality = 400)
        val compactBr = SeniorTtsHelper.scoreVoiceName("espeak-compact", "pt-BR", isNetwork = false, quality = 200)
        val english = SeniorTtsHelper.scoreVoiceName("en-us-neural", "en-US", isNetwork = true, quality = 400)

        assertTrue(naturalBr > compactBr)
        assertEquals(-1, english)
    }
}
