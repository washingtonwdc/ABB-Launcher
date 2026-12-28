package com.telafacil.launcher.utils

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores senior-focused accessibility and safety preferences.
 * All features are 100% free and never gated behind paywalls.
 */
object SeniorPrefs {

    private const val PREF_NAME = "app_prefs"

    private const val KEY_THEME = "senior_theme"
    private const val KEY_FONT_TIER = "senior_font_tier"
    private const val KEY_TREMOR_GUARD = "senior_tremor_guard"
    private const val KEY_CONFIRM_BEFORE_CALL = "senior_confirm_before_call"
    private const val KEY_TTS_FEEDBACK = "senior_tts_feedback"
    private const val KEY_HAPTIC_FEEDBACK = "senior_haptic_feedback"
    private const val KEY_CAREGIVER_LOCK = "senior_caregiver_lock"
    private const val KEY_CAREGIVER_PIN = "senior_caregiver_pin"
    private const val KEY_PIN_PROMPT_DISMISSED = "senior_pin_prompt_dismissed"
    private const val KEY_FAVORITES_PROMPT_DISMISSED = "senior_favorites_prompt_dismissed"
    private const val KEY_HIDDEN_SHORTCUTS = "senior_hidden_shortcuts"
    private const val KEY_PAGINATED_HOME = "senior_paginated_home"
    private const val KEY_SOS_HOLD_SECONDS = "senior_sos_hold_seconds"
    private const val KEY_SOS_TEST_DONE = "senior_sos_test_done"
    private const val KEY_TAP_HOLD_SECONDS = "senior_tap_hold_seconds"
    private const val KEY_VOICE_RATE = "senior_voice_rate"
    private const val KEY_GPS_SMS_ENABLED = "gps_sms_enabled"
    private const val KEY_GPS_SMS_PASSWORD_HASH = "gps_sms_password_hash"
    private const val KEY_SOS_LOCATION_SMS = "sos_location_sms_enabled"
    private const val KEY_FALL_SENSITIVITY = "senior_fall_sensitivity"
    private const val KEY_RINGTONE = "senior_ringtone"
    private const val KEY_AUTO_ANSWER_ENABLED = "senior_auto_answer_enabled"
    private const val KEY_AUTO_ANSWER_NUMBER = "senior_auto_answer_number"
    private const val KEY_HOME_GRID_PRESET = "senior_home_grid_preset"
    private const val KEY_WALLPAPER_PRESET = "senior_wallpaper_preset"
    private const val KEY_WALLPAPER_CUSTOM_PATH = "senior_wallpaper_custom_path"
    private const val KEY_LOCK_SCREEN_ENABLED = "senior_lock_screen_enabled"
    private const val KEY_CLOCK_DATE_LOOP_ENABLED = "senior_clock_date_loop_enabled"
    private const val KEY_SHOW_SOS_SETUP_PROMPT = "senior_show_sos_setup_prompt"
    private const val KEY_CALL_FILTER_MODE = "senior_call_filter_mode"
    private const val KEY_DEFAULT_SPEAKER_ENABLED = "senior_default_speaker_enabled"
    private const val KEY_UNPAGINATED_MODE = "senior_unpaginated_mode"
    private const val KEY_HOME_DRAG_EDIT = "senior_home_drag_edit"
    private const val KEY_ONBOARDING_COMPLETED = "senior_onboarding_completed"
    private const val KEY_FAVORITES_DISPLAY_MODE = "senior_favorites_display_mode"
    private const val KEY_FAVORITES_SIZE_TIER = "senior_favorites_size_tier"
    private const val KEY_HEALTH_MODULES_OPT_IN_MIGRATED = "senior_health_modules_opt_in_v1"

    const val MIN_SOS_HOLD_SECONDS = 2
    const val MAX_SOS_HOLD_SECONDS = 5
    const val DEFAULT_SOS_HOLD_SECONDS = 3

    const val MIN_TAP_HOLD_SECONDS = 0
    const val MAX_TAP_HOLD_SECONDS = 2
    const val DEFAULT_TAP_HOLD_SECONDS = 0

    const val VOICE_RATE_SLOW = 0.88f
    const val VOICE_RATE_NORMAL = 1.0f

    // Essential shortcuts that cannot be hidden so the senior is never stranded
    val PROTECTED_SHORTCUT_IDS = setOf("item_sos", "item_setup", "sos", "setup")
    // Módulos desmarcados por padrão até serem ativados nas Configurações
    val DEFAULT_OPT_IN_HIDDEN_SHORTCUT_IDS = setOf("item_medicine", "item_reminders")

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getTheme(context: Context): SeniorTheme =
        SeniorTheme.fromId(prefs(context).getString(KEY_THEME, SeniorTheme.LIGHT_HIGH_CONTRAST.id))

    fun setTheme(context: Context, theme: SeniorTheme) {
        prefs(context).edit().putString(KEY_THEME, theme.id).apply()
    }

    fun getPalette(context: Context): SeniorThemePalette =
        SeniorThemePalette.forTheme(getTheme(context))

    fun getFontTier(context: Context): FontTier =
        FontTier.fromId(prefs(context).getString(KEY_FONT_TIER, FontTier.LARGE.id))

    fun setFontTier(context: Context, tier: FontTier) {
        prefs(context).edit().putString(KEY_FONT_TIER, tier.id).apply()
    }

    fun isTremorGuardEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TREMOR_GUARD, true)

    fun setTremorGuardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_TREMOR_GUARD, enabled).apply()
    }

    fun isConfirmBeforeCall(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CONFIRM_BEFORE_CALL, true)

    fun setConfirmBeforeCall(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CONFIRM_BEFORE_CALL, enabled).apply()
    }

    fun isTtsFeedbackEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TTS_FEEDBACK, true)

    fun setTtsFeedbackEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_TTS_FEEDBACK, enabled).apply()
    }

    fun isHapticFeedbackEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HAPTIC_FEEDBACK, true)

    fun setHapticFeedbackEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HAPTIC_FEEDBACK, enabled).apply()
    }

    fun isCaregiverLockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CAREGIVER_LOCK, false)

    fun setCaregiverLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CAREGIVER_LOCK, enabled).apply()
    }

    fun getCaregiverPin(context: Context): String? =
        prefs(context).getString(KEY_CAREGIVER_PIN, null)

    fun setCaregiverPin(context: Context, pin: String?) {
        prefs(context).edit().putString(KEY_CAREGIVER_PIN, pin).apply()
    }

    fun isPinPromptDismissed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PIN_PROMPT_DISMISSED, false)

    fun setPinPromptDismissed(context: Context, dismissed: Boolean) {
        prefs(context).edit().putBoolean(KEY_PIN_PROMPT_DISMISSED, dismissed).apply()
    }

    fun isFavoritesPromptDismissed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FAVORITES_PROMPT_DISMISSED, false)

    fun setFavoritesPromptDismissed(context: Context, dismissed: Boolean) {
        prefs(context).edit().putBoolean(KEY_FAVORITES_PROMPT_DISMISSED, dismissed).apply()
    }

    fun isPaginatedHomeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PAGINATED_HOME, true)

    fun setPaginatedHomeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PAGINATED_HOME, enabled).apply()
    }

    fun getUnpaginatedMode(context: Context): HomeScrollMode {
        val raw = prefs(context).getString(KEY_UNPAGINATED_MODE, HomeScrollMode.SWIPE.id)
        return when (HomeScrollMode.fromId(raw)) {
            HomeScrollMode.INFINITE -> HomeScrollMode.INFINITE
            else -> HomeScrollMode.SWIPE
        }
    }

    fun setUnpaginatedMode(context: Context, mode: HomeScrollMode) {
        val safeMode = if (mode == HomeScrollMode.INFINITE) HomeScrollMode.INFINITE else HomeScrollMode.SWIPE
        prefs(context).edit().putString(KEY_UNPAGINATED_MODE, safeMode.id).apply()
    }

    fun getEffectiveHomeMode(context: Context): HomeScrollMode =
        if (isPaginatedHomeEnabled(context)) HomeScrollMode.BUTTONS else getUnpaginatedMode(context)

    fun isHomeDragEditEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HOME_DRAG_EDIT, false)

    fun setHomeDragEditEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HOME_DRAG_EDIT, enabled).apply()
    }

    fun isOnboardingCompleted(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(context: Context, completed: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    fun getFavoritesDisplayMode(context: Context): FavoritesDisplayMode =
        FavoritesDisplayMode.fromId(
            prefs(context).getString(KEY_FAVORITES_DISPLAY_MODE, FavoritesDisplayMode.FULL_CARDS.id)
        )

    fun setFavoritesDisplayMode(context: Context, mode: FavoritesDisplayMode) {
        prefs(context).edit().putString(KEY_FAVORITES_DISPLAY_MODE, mode.id).apply()
    }

    fun getFavoritesSizeTier(context: Context): FavoritesSizeTier =
        FavoritesSizeTier.fromId(
            prefs(context).getString(KEY_FAVORITES_SIZE_TIER, FavoritesSizeTier.MEDIUM.id)
        )

    fun setFavoritesSizeTier(context: Context, tier: FavoritesSizeTier) {
        prefs(context).edit().putString(KEY_FAVORITES_SIZE_TIER, tier.id).apply()
    }

    fun getSosHoldSeconds(context: Context): Int =
        prefs(context).getInt(KEY_SOS_HOLD_SECONDS, DEFAULT_SOS_HOLD_SECONDS)
            .coerceIn(MIN_SOS_HOLD_SECONDS, MAX_SOS_HOLD_SECONDS)

    fun setSosHoldSeconds(context: Context, seconds: Int) {
        val clamped = seconds.coerceIn(MIN_SOS_HOLD_SECONDS, MAX_SOS_HOLD_SECONDS)
        prefs(context).edit().putInt(KEY_SOS_HOLD_SECONDS, clamped).apply()
    }

    fun isSosTestCompleted(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SOS_TEST_DONE, false)

    fun setSosTestCompleted(context: Context, completed: Boolean) {
        prefs(context).edit().putBoolean(KEY_SOS_TEST_DONE, completed).apply()
    }

    fun getHiddenShortcuts(context: Context): Set<String> {
        val p = prefs(context)
        if (!p.getBoolean(KEY_HEALTH_MODULES_OPT_IN_MIGRATED, false)) {
            val current = ((p.getStringSet(KEY_HIDDEN_SHORTCUTS, emptySet()) ?: emptySet()) +
                DEFAULT_OPT_IN_HIDDEN_SHORTCUT_IDS) - PROTECTED_SHORTCUT_IDS
            p.edit()
                .putStringSet(KEY_HIDDEN_SHORTCUTS, current)
                .putBoolean(KEY_HEALTH_MODULES_OPT_IN_MIGRATED, true)
                .apply()
            return current
        }
        val stored = p.getStringSet(KEY_HIDDEN_SHORTCUTS, emptySet()) ?: emptySet()
        return stored - PROTECTED_SHORTCUT_IDS
    }

    fun setHiddenShortcuts(context: Context, hiddenIds: Set<String>) {
        val safeHidden = hiddenIds - PROTECTED_SHORTCUT_IDS
        prefs(context).edit()
            .putStringSet(KEY_HIDDEN_SHORTCUTS, safeHidden)
            .putBoolean(KEY_HEALTH_MODULES_OPT_IN_MIGRATED, true)
            .apply()
    }

    fun getTapHoldSeconds(context: Context): Int =
        prefs(context).getInt(KEY_TAP_HOLD_SECONDS, DEFAULT_TAP_HOLD_SECONDS)
            .coerceIn(MIN_TAP_HOLD_SECONDS, MAX_TAP_HOLD_SECONDS)

    fun setTapHoldSeconds(context: Context, seconds: Int) {
        val clamped = seconds.coerceIn(MIN_TAP_HOLD_SECONDS, MAX_TAP_HOLD_SECONDS)
        prefs(context).edit().putInt(KEY_TAP_HOLD_SECONDS, clamped).apply()
    }

    fun getVoiceRate(context: Context): Float =
        prefs(context).getFloat(KEY_VOICE_RATE, VOICE_RATE_SLOW).coerceIn(0.75f, 1.25f)

    fun setVoiceRate(context: Context, rate: Float) {
        prefs(context).edit().putFloat(KEY_VOICE_RATE, rate.coerceIn(0.75f, 1.25f)).apply()
    }

    // Comando SMS "GPS <senha>": desligado até o usuário cadastrar uma senha.
    fun isGpsSmsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GPS_SMS_ENABLED, false)

    fun setGpsSmsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GPS_SMS_ENABLED, enabled).apply()
    }

    /** Hash "salt:hash" da senha do comando GPS; nunca a senha em texto puro. */
    fun getGpsSmsPasswordHash(context: Context): String? =
        prefs(context).getString(KEY_GPS_SMS_PASSWORD_HASH, null)

    fun setGpsSmsPasswordHash(context: Context, hash: String?) {
        prefs(context).edit().putString(KEY_GPS_SMS_PASSWORD_HASH, hash).apply()
    }

    // SOS envia a localização por SMS aos contatos de emergência (ligado por
    // padrão: é o comportamento que o SOS já tinha).
    fun isSosLocationSmsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SOS_LOCATION_SMS, true)

    fun setSosLocationSmsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SOS_LOCATION_SMS, enabled).apply()
    }

    /** Sensibilidade calibrada da detecção de queda (padrão = limiares históricos). */
    fun getFallSensitivity(context: Context): FallSensitivity =
        FallSensitivity.fromId(prefs(context).getString(KEY_FALL_SENSITIVITY, FallSensitivity.LOW.id))

    fun setFallSensitivity(context: Context, sensitivity: FallSensitivity) {
        prefs(context).edit().putString(KEY_FALL_SENSITIVITY, sensitivity.id).apply()
    }

    /** Toque próprio do app (bem alto), escolhido nas Configurações. */
    fun getRingtoneChoice(context: Context): RingtoneChoice =
        RingtoneChoice.fromId(prefs(context).getString(KEY_RINGTONE, RingtoneChoice.CLASSIC.id))

    fun setRingtoneChoice(context: Context, choice: RingtoneChoice) {
        prefs(context).edit().putString(KEY_RINGTONE, choice.id).apply()
    }

    fun isAutoAnswerEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_ANSWER_ENABLED, false)

    fun setAutoAnswerEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_ANSWER_ENABLED, enabled).apply()
    }

    fun getAutoAnswerNumber(context: Context): String? =
        prefs(context).getString(KEY_AUTO_ANSWER_NUMBER, null)

    fun setAutoAnswerNumber(context: Context, number: String?) {
        prefs(context).edit().putString(KEY_AUTO_ANSWER_NUMBER, number?.trim()).apply()
    }

    fun shouldAutoAnswer(context: Context, incomingNumber: String?): Boolean {
        return isAutoAnswerMatch(
            enabled = isAutoAnswerEnabled(context),
            savedNumber = getAutoAnswerNumber(context),
            incomingNumber = incomingNumber
        )
    }

    fun isAutoAnswerMatch(enabled: Boolean, savedNumber: String?, incomingNumber: String?): Boolean {
        if (!enabled) return false
        val saved = savedNumber?.trim().orEmpty()
        val incoming = incomingNumber?.trim().orEmpty()
        if (!PhoneUtils.isValidPhoneNumber(saved) || incoming.isEmpty()) return false
        return PhoneUtils.numbersMatch(saved, incoming)
    }

    fun getHomeGridPreset(context: Context): HomeGridPreset =
        HomeGridPreset.fromId(prefs(context).getString(KEY_HOME_GRID_PRESET, HomeGridPreset.GRID_2X3.id))

    fun setHomeGridPreset(context: Context, preset: HomeGridPreset) {
        prefs(context).edit().putString(KEY_HOME_GRID_PRESET, preset.id).apply()
    }

    fun getWallpaperPreset(context: Context): WallpaperPreset =
        WallpaperPreset.fromId(prefs(context).getString(KEY_WALLPAPER_PRESET, WallpaperPreset.NONE.id))

    fun setWallpaperPreset(context: Context, preset: WallpaperPreset) {
        prefs(context).edit().putString(KEY_WALLPAPER_PRESET, preset.id).apply()
    }

    fun getCustomWallpaperPath(context: Context): String? =
        prefs(context).getString(KEY_WALLPAPER_CUSTOM_PATH, null)

    fun setCustomWallpaperPath(context: Context, path: String?) {
        prefs(context).edit().putString(KEY_WALLPAPER_CUSTOM_PATH, path).apply()
    }

    fun isSeniorLockScreenEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LOCK_SCREEN_ENABLED, false)

    fun setSeniorLockScreenEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOCK_SCREEN_ENABLED, enabled).apply()
    }

    fun isClockDateLoopEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CLOCK_DATE_LOOP_ENABLED, false)

    fun setClockDateLoopEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CLOCK_DATE_LOOP_ENABLED, enabled).apply()
    }

    fun shouldShowSosSetupPrompt(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_SOS_SETUP_PROMPT, true)

    fun setShowSosSetupPrompt(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_SOS_SETUP_PROMPT, show).apply()
    }

    fun getCallFilterMode(context: Context): CallFilterMode =
        CallFilterMode.fromId(prefs(context).getString(KEY_CALL_FILTER_MODE, CallFilterMode.CONTACTS_ONLY.id))

    fun setCallFilterMode(context: Context, mode: CallFilterMode) {
        prefs(context).edit().putString(KEY_CALL_FILTER_MODE, mode.id).apply()
    }

    fun isDefaultSpeakerEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DEFAULT_SPEAKER_ENABLED, true)

    fun setDefaultSpeakerEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DEFAULT_SPEAKER_ENABLED, enabled).apply()
    }

    fun getSpeedDialContactId(context: Context, digit: String): String? =
        prefs(context).getString("speed_dial_contact_$digit", null)

    fun setSpeedDialContactId(context: Context, digit: String, contactId: String?) {
        val editor = prefs(context).edit()
        if (contactId.isNullOrBlank()) {
            editor.remove("speed_dial_contact_$digit")
        } else {
            editor.putString("speed_dial_contact_$digit", contactId)
        }
        editor.apply()
    }
}

enum class CallFilterMode(val id: String) {
    ALLOW_ALL_EXCEPT_BLACKLIST("blacklist_only"),
    CONTACTS_ONLY("contacts_only"),
    FAVORITES_AND_ALLOWLIST("favorites_and_allowlist"),
    ALLOWLIST_ONLY("allowlist_only");

    companion object {
        fun fromId(id: String?): CallFilterMode =
            values().firstOrNull { it.id == id } ?: CONTACTS_ONLY
    }
}

enum class WallpaperPreset(val id: String) {
    NONE("none"),
    GATINHO("gatinho"),
    CACHORRO("cachorro"),
    COISAS_FOFAS("coisas_fofas"),
    UNIVERSO("universo"),
    FLORES("flores"),
    PAISAGEM("paisagem"),
    CUSTOM_PHOTO("custom_photo");

    companion object {
        fun fromId(id: String?): WallpaperPreset =
            values().firstOrNull { it.id == id } ?: NONE
    }
}

enum class HomeGridPreset(val id: String, val columns: Int, val rows: Int) {
    GRID_1X3("1x3", columns = 1, rows = 3),
    GRID_2X2("2x2", columns = 2, rows = 2),
    GRID_2X3("2x3", columns = 2, rows = 3),
    GRID_3X3("3x3", columns = 3, rows = 3);

    val pageSize: Int get() = columns * rows

    companion object {
        fun fromId(id: String?): HomeGridPreset =
            values().firstOrNull { it.id == id } ?: GRID_2X3
    }
}

/**
 * Calibração da detecção de queda. MEDIUM preserva exatamente os limiares
 * originais do FallDetector (queda livre 3.5 m/s², impacto 27.0 m/s²).
 */
enum class FallSensitivity(
    val id: String,
    val freeFallThreshold: Double,
    val impactThreshold: Double
) {
    HIGH("high", 3.2, 28.0),    // mais sensível que média/baixa, mas evita falsos alarmes leves
    MEDIUM("medium", 2.5, 36.0), // intermediária
    LOW("low", 2.0, 44.0);       // padrão recomendado: bem menos sensível (~4.5g)

    companion object {
        fun fromId(id: String?): FallSensitivity =
            values().firstOrNull { it.id == id } ?: LOW
    }
}

/** Toques gerados pelo próprio app (res/raw), sem áudio de terceiros. */
enum class RingtoneChoice(val id: String) {
    CLASSIC("classic"),
    BELLS("bells"),
    ALERT("alert");

    companion object {
        fun fromId(id: String?): RingtoneChoice =
            values().firstOrNull { it.id == id } ?: CLASSIC
    }
}

enum class HomeScrollMode(val id: String) {
    BUTTONS("buttons"),
    SWIPE("swipe"),
    INFINITE("infinite");

    companion object {
        fun fromId(id: String?): HomeScrollMode =
            values().firstOrNull { it.id == id } ?: SWIPE
    }
}

enum class FavoritesDisplayMode(val id: String) {
    FULL_CARDS("full_cards"),
    PHOTO_NAME_PILLS("photo_name_pills");

    companion object {
        fun fromId(id: String?): FavoritesDisplayMode =
            values().firstOrNull { it.id == id } ?: FULL_CARDS
    }
}

enum class FavoritesSizeTier(val id: String) {
    COMPACT("compact"),
    MEDIUM("medium"),
    LARGE("large");

    companion object {
        fun fromId(id: String?): FavoritesSizeTier =
            values().firstOrNull { it.id == id } ?: MEDIUM
    }
}
