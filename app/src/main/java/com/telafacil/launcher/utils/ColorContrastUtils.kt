package com.telafacil.launcher.utils

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object ColorContrastUtils {

    private const val WHITE_ARGB = 0xFFFFFFFF.toInt()
    private const val DARK_SLATE_ARGB = 0xFF0F172A.toInt()

    /**
     * Calculates WCAG 2.1 relative luminance for an ARGB color integer.
     */
    fun relativeLuminance(argb: Int): Double {
        val r = linearize(((argb shr 16) and 0xFF) / 255.0)
        val g = linearize(((argb shr 8) and 0xFF) / 255.0)
        val b = linearize((argb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /**
     * Calculates WCAG 2.1 contrast ratio between two ARGB colors (1.0 to 21.0).
     */
    fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Picks white or dark slate text/icon color yielding higher WCAG contrast against [backgroundArgb].
     */
    fun bestTextColorForBackground(backgroundArgb: Int): Int {
        val whiteContrast = contrastRatio(WHITE_ARGB, backgroundArgb)
        val darkContrast = contrastRatio(DARK_SLATE_ARGB, backgroundArgb)
        return if (whiteContrast >= darkContrast) WHITE_ARGB else DARK_SLATE_ARGB
    }

    private fun linearize(channel: Double): Double {
        return if (channel <= 0.03928) {
            channel / 12.92
        } else {
            ((channel + 0.055) / 1.055).pow(2.4)
        }
    }
}
