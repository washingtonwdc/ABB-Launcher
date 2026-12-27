package com.telafacil.launcher.utils

import android.app.Activity
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Paleta runtime. O tema padrão (LIGHT_HIGH_CONTRAST) é a identidade única
 * "Papel Quente" (tokens abb_*). DARK_OLED e YELLOW_ON_BLACK são opções de
 * acessibilidade escolhidas explicitamente pelo usuário/cuidador nas
 * Configurações (baixa visão noturna), não identidade padrão.
 */
enum class SeniorTheme(val id: String, @androidx.annotation.StringRes val labelRes: Int) {
    LIGHT_HIGH_CONTRAST("light_high_contrast", com.telafacil.launcher.R.string.theme_light_name),
    DARK_OLED("dark_oled", com.telafacil.launcher.R.string.theme_dark_name),
    YELLOW_ON_BLACK("yellow_on_black", com.telafacil.launcher.R.string.theme_yellow_black_name),
    SAGE_SERENE("sage_serene", com.telafacil.launcher.R.string.theme_sage_serene_name),
    NAVY_CLASSIC("navy_classic", com.telafacil.launcher.R.string.theme_navy_classic_name);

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
                // Tema padrão = paleta única "Papel Quente", derivada dos
                // tokens abb_* de colors.xml (mesmos hex). Não divergir:
                // mudar a identidade é mudar colors.xml e estes valores juntos.
                SeniorTheme.LIGHT_HIGH_CONTRAST -> SeniorThemePalette(
                    theme = theme,
                    backgroundColor = 0xFFFFF8EC.toInt(), // abb_background
                    surfaceColor = 0xFFFFFFFF.toInt(), // abb_surface
                    primaryTextColor = 0xFF1A1207.toInt(), // abb_text_primary
                    secondaryTextColor = 0xFF4A3826.toInt(), // abb_text_secondary
                    borderColor = 0xFFD9C29C.toInt(), // abb_border
                    accentButtonBg = 0xFF7A3E00.toInt(), // abb_primary
                    accentButtonText = 0xFFFFFFFF.toInt(), // abb_on_primary
                    isLightStatusBar = true,
                    forceHighContrastCards = false,
                    highContrastCardBg = 0xFFFFFFFF.toInt(), // abb_surface
                    highContrastCardFg = 0xFF1A1207.toInt(), // abb_text_primary
                    highContrastCardStroke = 0xFFD9C29C.toInt() // abb_border
                )

                SeniorTheme.DARK_OLED -> SeniorThemePalette(
                    theme = theme,
                    backgroundColor = 0xFF000000.toInt(),
                    surfaceColor = 0xFF14171F.toInt(),
                    primaryTextColor = 0xFFFFFFFF.toInt(),
                    secondaryTextColor = 0xFFCBD5E1.toInt(),
                    borderColor = 0xFF475569.toInt(),
                    accentButtonBg = 0xFFF59E0B.toInt(),
                    accentButtonText = 0xFF111827.toInt(),
                    isLightStatusBar = false,
                    forceHighContrastCards = false,
                    highContrastCardBg = 0xFF14171F.toInt(),
                    highContrastCardFg = 0xFFFFFFFF.toInt(),
                    highContrastCardStroke = 0xFF475569.toInt()
                )

                SeniorTheme.YELLOW_ON_BLACK -> SeniorThemePalette(
                    theme = theme,
                    backgroundColor = 0xFF000000.toInt(),
                    surfaceColor = 0xFF0A0A0A.toInt(),
                    primaryTextColor = 0xFFFFE600.toInt(),
                    secondaryTextColor = 0xFFFFFFFF.toInt(),
                    borderColor = 0xFFFFE600.toInt(),
                    accentButtonBg = 0xFFFFE600.toInt(),
                    accentButtonText = 0xFF000000.toInt(),
                    isLightStatusBar = false,
                    forceHighContrastCards = true,
                    highContrastCardBg = 0xFF0A0A0A.toInt(),
                    highContrastCardFg = 0xFFFFE600.toInt(),
                    highContrastCardStroke = 0xFFFFE600.toInt()
                )

                SeniorTheme.SAGE_SERENE -> SeniorThemePalette(
                    theme = theme,
                    backgroundColor = 0xFFF1F7F2.toInt(),
                    surfaceColor = 0xFFFFFFFF.toInt(),
                    primaryTextColor = 0xFF0F291E.toInt(),
                    secondaryTextColor = 0xFF355445.toInt(),
                    borderColor = 0xFF9CC2A4.toInt(),
                    accentButtonBg = 0xFF146B3A.toInt(),
                    accentButtonText = 0xFFFFFFFF.toInt(),
                    isLightStatusBar = true,
                    forceHighContrastCards = false,
                    highContrastCardBg = 0xFFFFFFFF.toInt(),
                    highContrastCardFg = 0xFF0F291E.toInt(),
                    highContrastCardStroke = 0xFF9CC2A4.toInt()
                )

                SeniorTheme.NAVY_CLASSIC -> SeniorThemePalette(
                    theme = theme,
                    backgroundColor = 0xFFF4F7FB.toInt(),
                    surfaceColor = 0xFFFFFFFF.toInt(),
                    primaryTextColor = 0xFF0B1B33.toInt(),
                    secondaryTextColor = 0xFF334155.toInt(),
                    borderColor = 0xFFCBD5E1.toInt(),
                    accentButtonBg = 0xFF0F3D75.toInt(),
                    accentButtonText = 0xFFFFFFFF.toInt(),
                    isLightStatusBar = true,
                    forceHighContrastCards = false,
                    highContrastCardBg = 0xFFFFFFFF.toInt(),
                    highContrastCardFg = 0xFF0B1B33.toInt(),
                    highContrastCardStroke = 0xFFCBD5E1.toInt()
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
