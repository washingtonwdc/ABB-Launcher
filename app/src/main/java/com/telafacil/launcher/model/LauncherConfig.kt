package com.telafacil.launcher.model

import com.google.gson.annotations.SerializedName

data class LauncherConfig(
    @SerializedName("user_profile_meta") val userProfile: UserProfile,
    @SerializedName("visual_settings") val visualSettings: VisualSettings,
    @SerializedName("grid_layout") val gridLayout: GridLayout,
    @SerializedName("sos_configuration") val sosConfiguration: SosConfiguration
)

data class UserProfile(
    @SerializedName("vision_level") val visionLevel: String, // ex: "low_vision"
    @SerializedName("dexterity") val dexterity: String, // ex: "tremors"
    @SerializedName("cognitive_load") val cognitiveLoad: String // ex: "minimal"
)

data class VisualSettings(
    @SerializedName("theme_id") val themeId: String,
    @SerializedName("font_scale_multiplier") val fontScale: Float,
    @SerializedName("animation_duration_scale") val animationScale: Float,
    @SerializedName("icon_render_mode") val iconRenderMode: String,
    @SerializedName("high_contrast_colors") val highContrastColors: Boolean = true
)

data class GridLayout(
    val rows: Int,
    val columns: Int,
    val pages: List<Page>
)

data class Page(
    val items: List<GridItem>
)

data class GridItem(
    val id: String,
    val type: ItemType,
    val label: String,
    @SerializedName("icon_name") val iconName: String? = null, // Nome do drawable local ou nulo
    @SerializedName("package_name") val packageName: String? = null, // Para apps
    @SerializedName("action") val action: String? = null, // Ação especial: "SOS", "ALL_APPS", "DIALER"
    @SerializedName("row_span") val rowSpan: Int = 1,
    @SerializedName("col_span") val colSpan: Int = 1,
    @SerializedName("background_color_hex") val backgroundColor: String? = null, // Opcional, override
    @SerializedName("photo_uri") val photoUri: String? = null // Foto do contato (atalho de contato)
)

enum class ItemType {
    @SerializedName("app") APP,
    @SerializedName("shortcut") SHORTCUT, // Ações do sistema (SOS, Configs)
    @SerializedName("widget") WIDGET,
    @SerializedName("spacer") SPACER
}

data class SosConfiguration(
    val active: Boolean,
    @SerializedName("trigger_delay_seconds") val triggerDelay: Int,
    val contacts: List<String>,
    @SerializedName("message_template") val messageTemplate: String
)
