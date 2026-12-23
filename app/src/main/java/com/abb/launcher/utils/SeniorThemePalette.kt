package com.abb.launcher.utils

import android.app.Activity
import androidx.core.view.WindowInsetsControllerCompat

enum class SeniorTheme(val id: String) {
    LIGHT_HIGH_CONTRAST("light_high_contrast"),
    DARK_OLED("dark_oled"),
    YELLOW_ON_BLACK("yellow_on_black");

    companion object {
        fun fromId(id: String?): SeniorTheme {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: LIGHT_HIGH_CONTRAST
        }
    }
}

enum class FontTier(val id: String, val multiplier: Float) {
    NORMAL("normal", 1.0f),
    LARGE("large", 1.22f),
    EXTRA_LARGE("extra_large", 1.40f);

    companion object {
        fun fromId(id: String?): FontTier {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: LARGE
        }
    }
}

data class SeniorThemePalette(
    val theme: SeniorTheme,
    val backgroundColor: Int,
    val surfaceColor: Int,
    val primaryTextColor: Int,
    val secondaryTextColor: Int,
    val borderColor: Int,
    val accentButtonBg: Int,
    val accentButtonText: Int,
    val isLightStatusBar: Boolean,
    val forceHighContrastCards: Boolean,
    val highContrastCardBg: Int,
    val highContrastCardFg: Int,
    val highContrastCardStroke: Int
) {
    companion object {
        fun forTheme(theme: SeniorTheme): SeniorThemePalette {
            return when (theme) {
                SeniorTheme.LIGHT_HIGH_CONTRAST -> SeniorThemePalette(
                    theme = theme,
                    backgroundColor = 0xFFF1F5F9.toInt(),
                    surfaceColor = 0xFFFFFFFF.toInt(),
                    primaryTextColor = 0xFF0F172A.toInt(),
                    secondaryTextColor = 0xFF1D4ED8.toInt(),
                    borderColor = 0xFFCBD5E1.toInt(),
                    accentButtonBg = 0xFF1D4ED8.toInt(),
                    accentButtonText = 0xFFFFFFFF.toInt(),
                    isLightStatusBar = true,
                    forceHighContrastCards = false,
                    highContrastCardBg = 0xFFFFFFFF.toInt(),
                    highContrastCardFg = 0xFF0F172A.toInt(),
                    highContrastCardStroke = 0xFFCBD5E1.toInt()
                )

                SeniorTheme.DARK_OLED -> SeniorThemePalette(
                    theme = theme,
                    backgroundColor = 0xFF000000.toInt(),
                    surfaceColor = 0xFF111827.toInt(),
                    primaryTextColor = 0xFFFFFFFF.toInt(),
                    secondaryTextColor = 0xFF93C5FD.toInt(),
                    borderColor = 0xFF374151.toInt(),
                    accentButtonBg = 0xFF2563EB.toInt(),
                    accentButtonText = 0xFFFFFFFF.toInt(),
                    isLightStatusBar = false,
                    forceHighContrastCards = false,
                    highContrastCardBg = 0xFF111827.toInt(),
                    highContrastCardFg = 0xFFFFFFFF.toInt(),
                    highContrastCardStroke = 0xFF4B5563.toInt()
                )

                SeniorTheme.YELLOW_ON_BLACK -> SeniorThemePalette(
                    theme = theme,
                    backgroundColor = 0xFF000000.toInt(),
                    surfaceColor = 0xFF000000.toInt(),
                    primaryTextColor = 0xFFFFE600.toInt(),
                    secondaryTextColor = 0xFFFFFFFF.toInt(),
                    borderColor = 0xFFFFE600.toInt(),
                    accentButtonBg = 0xFFFFE600.toInt(),
                    accentButtonText = 0xFF000000.toInt(),
                    isLightStatusBar = false,
                    forceHighContrastCards = true,
                    highContrastCardBg = 0xFF000000.toInt(),
                    highContrastCardFg = 0xFFFFE600.toInt(),
                    highContrastCardStroke = 0xFFFFE600.toInt()
                )
            }
        }

        fun applySystemBars(activity: Activity, palette: SeniorThemePalette) {
            val window = activity.window ?: return
            window.statusBarColor = palette.backgroundColor
            window.navigationBarColor = palette.surfaceColor
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = palette.isLightStatusBar
            controller.isAppearanceLightNavigationBars = palette.isLightStatusBar
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        }
    }
}
