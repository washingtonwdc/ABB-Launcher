package com.telafacil.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorContrastUtilsTest {

    private val white = 0xFFFFFFFF.toInt()
    private val darkSlate = 0xFF0F172A.toInt()

    @Test
    fun `selects dark text on bright yellow and amber cards for WCAG compliance`() {
        val yellow = 0xFFFBC02D.toInt()
        val amber = 0xFFFFA000.toInt()

        assertEquals(darkSlate, ColorContrastUtils.bestTextColorForBackground(yellow))
        assertEquals(darkSlate, ColorContrastUtils.bestTextColorForBackground(amber))
        assertTrue(ColorContrastUtils.contrastRatio(darkSlate, yellow) >= 7.0)
    }

    @Test
    fun `selects white text on dark red and dark green cards`() {
        val darkRed = 0xFFB91C1C.toInt()
        val darkGreen = 0xFF166534.toInt()

        assertEquals(white, ColorContrastUtils.bestTextColorForBackground(darkRed))
        assertEquals(white, ColorContrastUtils.bestTextColorForBackground(darkGreen))
        assertTrue(ColorContrastUtils.contrastRatio(white, darkRed) >= 4.5)
        assertTrue(ColorContrastUtils.contrastRatio(white, darkGreen) >= 4.5)
    }
}
