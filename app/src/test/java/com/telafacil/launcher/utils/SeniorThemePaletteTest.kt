package com.telafacil.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeniorThemePaletteTest {

    @Test
    fun `all senior palettes satisfy WCAG AAA contrast for primary text on background`() {
        for (theme in SeniorTheme.entries) {
            val palette = SeniorThemePalette.forTheme(theme)
            val ratio = ColorContrastUtils.contrastRatio(palette.primaryTextColor, palette.backgroundColor)
            assertTrue("Theme $theme contrast $ratio < 7.0", ratio >= 7.0)
        }
    }

    @Test
    fun `yellow on black palette achieves extreme high contrast and enables dark status bar`() {
        val palette = SeniorThemePalette.forTheme(SeniorTheme.YELLOW_ON_BLACK)
        assertFalse(palette.isLightStatusBar)
        assertTrue(palette.forceHighContrastCards)
        val ratio = ColorContrastUtils.contrastRatio(palette.highContrastCardFg, palette.highContrastCardBg)
        assertTrue("Yellow on black contrast $ratio should exceed 15:1", ratio >= 15.0)
    }

    @Test
    fun `falls back cleanly on unknown theme or font tier IDs`() {
        assertEquals(SeniorTheme.LIGHT_HIGH_CONTRAST, SeniorTheme.fromId("unknown"))
        assertEquals(SeniorTheme.DARK_OLED, SeniorTheme.fromId("dark_oled"))
        assertEquals(FontTier.LARGE, FontTier.fromId(null))
        assertEquals(FontTier.EXTRA_LARGE, FontTier.fromId("extra_large"))
    }
}
