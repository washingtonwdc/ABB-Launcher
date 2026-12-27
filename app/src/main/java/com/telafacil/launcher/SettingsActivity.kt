package com.telafacil.launcher

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.SwitchCompat
import androidx.cardview.widget.CardView
import com.telafacil.launcher.features.health.FallDetectionService
import com.telafacil.launcher.features.remote.GpsSmsCommand
import com.telafacil.launcher.features.remote.RemoteCommandParser
import com.telafacil.launcher.features.remote.RemoteConfigReceiver
import com.telafacil.launcher.utils.CaregiverLockDialog
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.FallSensitivity
import com.telafacil.launcher.utils.RingtoneChoice
import com.telafacil.launcher.utils.SeniorRingtoneHelper
import com.telafacil.launcher.utils.FontTier
import com.telafacil.launcher.utils.HardwareUtils
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorTheme
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard

class SettingsActivity : AppCompatActivity() {

    private lateinit var backButton: CardView
    private lateinit var brightnessSeekBar: SeekBar
    private lateinit var volumeSeekBar: SeekBar
    private lateinit var btnBrightnessDown: AppCompatButton
    private lateinit var btnBrightnessUp: AppCompatButton
    private lateinit var btnVolumeDown: AppCompatButton
    private lateinit var btnVolumeUp: AppCompatButton
    private lateinit var wifiSwitch: SwitchCompat
    private lateinit var flashlightSwitch: SwitchCompat
    private lateinit var brightnessValue: TextView
    private lateinit var volumeValue: TextView
    private lateinit var systemSettingsButton: CardView
    private lateinit var setupWizardButton: CardView
    private lateinit var themeSelectorCard: CardView
    private lateinit var themeValueText: TextView
    private lateinit var fontTierSelectorCard: CardView
    private lateinit var fontTierValueText: TextView
    private lateinit var tapHoldSelectorCard: CardView
    private lateinit var tapHoldValueText: TextView
    private lateinit var voiceRateSelectorCard: CardView
    private lateinit var voiceRateValueText: TextView
    private lateinit var customizeHomeCard: CardView
    private lateinit var switchPaginatedHome: SwitchCompat
    private lateinit var switchTremorGuard: SwitchCompat
    private lateinit var switchConfirmCall: SwitchCompat
    private lateinit var switchTtsFeedback: SwitchCompat
    private lateinit var switchHapticFeedback: SwitchCompat
    private lateinit var switchCaregiverLock: SwitchCompat
    private lateinit var switchSpam: SwitchCompat
    private lateinit var switchNotificationReader: SwitchCompat
    private lateinit var switchFallDetection: SwitchCompat
    private lateinit var btnFallSensitivity: AppCompatButton
    private lateinit var btnRingtoneChoice: AppCompatButton
    private lateinit var switchRemoteConfig: SwitchCompat
    private lateinit var remotePinStatus: TextView
    private lateinit var switchGpsSms: SwitchCompat
    private lateinit var gpsPasswordStatus: TextView
    private lateinit var switchSosLocationSms: SwitchCompat

    private var isFlashlightOn = false
    private var suppressCaregiverSwitchCallback = false
    private var suppressGpsSwitchCallback = false
    private var suppressSosSwitchCallback = false

    private lateinit var defaultLauncherCard: CardView
    private lateinit var defaultLauncherStatusText: TextView

    private val defaultHomeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updateSeniorControlLabels()
    }

    private val callScreeningRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        if (result.resultCode == RESULT_OK) {
            prefs.edit().putBoolean("shield_enabled", true).apply()
            Toast.makeText(this, getString(R.string.spam_shield_activated), Toast.LENGTH_SHORT).show()
        } else {
            prefs.edit().putBoolean("shield_enabled", false).apply()
            switchSpam.isChecked = false
            Toast.makeText(this, getString(R.string.spam_shield_role_denied), Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        initViews()
        setupSeniorAccessibilityControls()
        setupControls()
        setupExtraFeatures()
    }

    override fun onResume() {
        super.onResume()
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        findViewById<View>(R.id.settingsScrollRoot).setBackgroundColor(palette.backgroundColor)
        setupBrightness()
        updateSeniorControlLabels()
        updateRemotePinSummary()
        updateGpsPasswordSummary()
    }

    private fun initViews() {
        backButton = findViewById(R.id.backButton)
        brightnessSeekBar = findViewById(R.id.brightnessSeekBar)
        volumeSeekBar = findViewById(R.id.volumeSeekBar)
        btnBrightnessDown = findViewById(R.id.btnBrightnessDown)
        btnBrightnessUp = findViewById(R.id.btnBrightnessUp)
        btnVolumeDown = findViewById(R.id.btnVolumeDown)
        btnVolumeUp = findViewById(R.id.btnVolumeUp)
        wifiSwitch = findViewById(R.id.wifiSwitch)
        flashlightSwitch = findViewById(R.id.flashlightSwitch)
        brightnessValue = findViewById(R.id.brightnessValue)
        volumeValue = findViewById(R.id.volumeValue)
        systemSettingsButton = findViewById(R.id.systemSettingsButton)
        setupWizardButton = findViewById(R.id.setupWizardButton)
        themeSelectorCard = findViewById(R.id.themeSelectorCard)
        themeValueText = findViewById(R.id.themeValueText)
        fontTierSelectorCard = findViewById(R.id.fontTierSelectorCard)
        fontTierValueText = findViewById(R.id.fontTierValueText)
        tapHoldSelectorCard = findViewById(R.id.tapHoldSelectorCard)
        tapHoldValueText = findViewById(R.id.tapHoldValueText)
        voiceRateSelectorCard = findViewById(R.id.voiceRateSelectorCard)
        voiceRateValueText = findViewById(R.id.voiceRateValueText)
        customizeHomeCard = findViewById(R.id.customizeHomeCard)
        switchPaginatedHome = findViewById(R.id.switchPaginatedHome)
        switchTremorGuard = findViewById(R.id.switchTremorGuard)
        switchConfirmCall = findViewById(R.id.switchConfirmCall)
        switchTtsFeedback = findViewById(R.id.switchTtsFeedback)
        switchHapticFeedback = findViewById(R.id.switchHapticFeedback)
        switchCaregiverLock = findViewById(R.id.switchCaregiverLock)
        switchSpam = findViewById(R.id.switchSpam)
        switchNotificationReader = findViewById(R.id.switchNotificationReader)
        switchFallDetection = findViewById(R.id.switchFallDetection)
        btnFallSensitivity = findViewById(R.id.btnFallSensitivity)
        btnRingtoneChoice = findViewById(R.id.btnRingtoneChoice)
        switchRemoteConfig = findViewById(R.id.switchRemoteConfig)
        remotePinStatus = findViewById(R.id.remotePinStatus)
        switchGpsSms = findViewById(R.id.switchGpsSms)
        gpsPasswordStatus = findViewById(R.id.gpsPasswordStatus)
        switchSosLocationSms = findViewById(R.id.switchSosLocationSms)

        TouchGuard.attachSafeClick(backButton, this, "settings_back") { finish() }

        defaultLauncherCard = findViewById(R.id.defaultLauncherCard)
        defaultLauncherStatusText = findViewById(R.id.defaultLauncherStatusText)
        TouchGuard.attachSafeClick(defaultLauncherCard, this, "settings_default_launcher") {
            try {
                defaultHomeRoleLauncher.launch(
                    com.telafacil.launcher.utils.DefaultLauncherHelper.createSetDefaultHomeIntent(this)
                )
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
        }

        TouchGuard.attachSafeClick(findViewById(R.id.familyAreaCard), this, "settings_family_area") {
            startActivity(Intent(this, CaregiverAreaActivity::class.java))
        }

        TouchGuard.attachSafeClick(findViewById(R.id.settingsFamilyPinCard), this, "settings_family_pin") {
            showSettingsFamilyPinDialog()
        }

        TouchGuard.attachSafeClick(findViewById(R.id.autoAnswerCard), this, "settings_auto_answer") {
            showAutoAnswerConfigDialog()
        }

        TouchGuard.attachSafeClick(setupWizardButton, this, "settings_wizard") {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }

        TouchGuard.attachSafeClick(systemSettingsButton, this, "settings_system") {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun setupSeniorAccessibilityControls() {
        updateSeniorControlLabels()

        TouchGuard.attachSafeClick(themeSelectorCard, this, "settings_theme") {
            showThemePickerDialog()
        }

        TouchGuard.attachSafeClick(fontTierSelectorCard, this, "settings_font") {
            showFontTierPickerDialog()
        }

        TouchGuard.attachSafeClick(tapHoldSelectorCard, this, "settings_tap_hold") {
            showTapHoldPickerDialog()
        }

        TouchGuard.attachSafeClick(voiceRateSelectorCard, this, "settings_voice_rate") {
            showVoiceRatePickerDialog()
        }

        TouchGuard.attachSafeClick(customizeHomeCard, this, "settings_customize_home") {
            showCustomizeHomeShortcutsDialog()
        }

        switchPaginatedHome.isChecked = SeniorPrefs.isPaginatedHomeEnabled(this)
        switchPaginatedHome.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setPaginatedHomeEnabled(this, isChecked)
        }

        switchTremorGuard.isChecked = SeniorPrefs.isTremorGuardEnabled(this)
        switchTremorGuard.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setTremorGuardEnabled(this, isChecked)
        }

        switchConfirmCall.isChecked = SeniorPrefs.isConfirmBeforeCall(this)
        switchConfirmCall.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setConfirmBeforeCall(this, isChecked)
        }

        switchTtsFeedback.isChecked = SeniorPrefs.isTtsFeedbackEnabled(this)
        switchTtsFeedback.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setTtsFeedbackEnabled(this, isChecked)
        }

        switchHapticFeedback.isChecked = SeniorPrefs.isHapticFeedbackEnabled(this)
        switchHapticFeedback.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setHapticFeedbackEnabled(this, isChecked)
        }

        switchCaregiverLock.isChecked = SeniorPrefs.isCaregiverLockEnabled(this)
        switchCaregiverLock.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCaregiverSwitchCallback) return@setOnCheckedChangeListener
            if (isChecked) {
                SeniorPrefs.setCaregiverLockEnabled(this, true)
                Toast.makeText(this, getString(R.string.caregiver_lock_enabled_msg), Toast.LENGTH_LONG).show()
            } else {
                // Turning OFF Caregiver Lock requires passing the guard
                suppressCaregiverSwitchCallback = true
                switchCaregiverLock.isChecked = true
                suppressCaregiverSwitchCallback = false
                CaregiverLockDialog.runWithCaregiverGuard(this) {
                    SeniorPrefs.setCaregiverLockEnabled(this, false)
                    suppressCaregiverSwitchCallback = true
                    switchCaregiverLock.isChecked = false
                    suppressCaregiverSwitchCallback = false
                    Toast.makeText(this, getString(R.string.caregiver_lock_disabled_msg), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateSeniorControlLabels() {
        val currentTheme = SeniorPrefs.getTheme(this)
        themeValueText.text = when (currentTheme) {
            SeniorTheme.LIGHT_HIGH_CONTRAST -> getString(R.string.theme_light_name)
            SeniorTheme.DARK_OLED -> getString(R.string.theme_dark_name)
            SeniorTheme.YELLOW_ON_BLACK -> getString(R.string.theme_yellow_black_name)
        }

        val currentTier = SeniorPrefs.getFontTier(this)
        fontTierValueText.text = when (currentTier) {
            FontTier.NORMAL -> getString(R.string.font_tier_normal)
            FontTier.LARGE -> getString(R.string.font_tier_large)
            FontTier.EXTRA_LARGE -> getString(R.string.font_tier_extra_large)
        }

        tapHoldValueText.text = when (SeniorPrefs.getTapHoldSeconds(this)) {
            1 -> getString(R.string.tap_hold_1s)
            2 -> getString(R.string.tap_hold_2s)
            else -> getString(R.string.tap_hold_immediate)
        }

        voiceRateValueText.text = if (SeniorPrefs.getVoiceRate(this) < 0.94f) {
            getString(R.string.voice_rate_slow)
        } else {
            getString(R.string.voice_rate_normal)
        }

        val isDefaultHome = com.telafacil.launcher.utils.DefaultLauncherHelper.isDefaultHomeLauncher(this)
        defaultLauncherStatusText.text = getString(
            if (isDefaultHome) R.string.default_launcher_active else R.string.default_launcher_inactive
        )

        val hasPin = RemoteCommandParser.isValidPin(SeniorPrefs.getCaregiverPin(this))
        findViewById<TextView>(R.id.settingsFamilyPinValue).text = getString(
            if (hasPin) R.string.family_pin_set_status else R.string.family_pin_not_set_status
        )

        val autoAnswerOn = SeniorPrefs.isAutoAnswerEnabled(this)
        val autoAnswerNum = SeniorPrefs.getAutoAnswerNumber(this).orEmpty()
        findViewById<TextView>(R.id.autoAnswerStatusText).text = if (autoAnswerOn && autoAnswerNum.isNotBlank()) {
            getString(R.string.auto_answer_status_active, autoAnswerNum)
        } else {
            getString(R.string.auto_answer_status_inactive)
        }
    }

    private fun showAutoAnswerConfigDialog() {
        val currentNum = SeniorPrefs.getAutoAnswerNumber(this).orEmpty()
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_PHONE
            hint = getString(R.string.auto_answer_number_hint)
            setText(currentNum)
            setPadding(48, 32, 48, 32)
            textSize = 21f
        }

        val favorites = com.telafacil.launcher.utils.FavoriteContactsRepository.getFavorites(this)
        val builder = AlertDialog.Builder(this)
            .setTitle(R.string.auto_answer_title)
            .setMessage(R.string.auto_answer_dialog_message)
            .setView(input)
            .setPositiveButton(R.string.save_button) { _, _ ->
                val number = input.text.toString().trim()
                if (com.telafacil.launcher.utils.PhoneUtils.isValidPhoneNumber(number)) {
                    SeniorPrefs.setAutoAnswerNumber(this, number)
                    SeniorPrefs.setAutoAnswerEnabled(this, true)
                    updateSeniorControlLabels()
                    Toast.makeText(this, getString(R.string.auto_answer_saved, number), Toast.LENGTH_LONG).show()
                    ensureDefaultDialerForAutoAnswer()
                } else {
                    Toast.makeText(this, getString(R.string.dialer_invalid_number), Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.auto_answer_disable) { _, _ ->
                SeniorPrefs.setAutoAnswerEnabled(this, false)
                updateSeniorControlLabels()
                Toast.makeText(this, getString(R.string.auto_answer_disabled), Toast.LENGTH_SHORT).show()
            }

        if (favorites.isNotEmpty()) {
            builder.setNeutralButton(R.string.auto_answer_pick_favorite) { _, _ ->
                val names = favorites.map { "${it.name} (${it.phone})" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle(R.string.auto_answer_pick_favorite)
                    .setItems(names) { _, idx ->
                        val chosen = favorites[idx]
                        SeniorPrefs.setAutoAnswerNumber(this, chosen.phone)
                        SeniorPrefs.setAutoAnswerEnabled(this, true)
                        updateSeniorControlLabels()
                        Toast.makeText(
                            this,
                            getString(R.string.auto_answer_saved, "${chosen.name} (${chosen.phone})"),
                            Toast.LENGTH_LONG
                        ).show()
                        ensureDefaultDialerForAutoAnswer()
                    }
                    .setNegativeButton(R.string.sos_cancel, null)
                    .show()
            }
        }
        builder.show()
    }

    private fun ensureDefaultDialerForAutoAnswer() {
        val telecomManager = getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager ?: return
        if (telecomManager.defaultDialerPackage == packageName) return

        Toast.makeText(this, getString(R.string.auto_answer_need_dialer_role), Toast.LENGTH_LONG).show()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = getSystemService(RoleManager::class.java)
                if (roleManager != null &&
                    roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                    !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
                ) {
                    startActivity(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                    return
                }
            }
            @Suppress("DEPRECATION")
            val intent = Intent(android.telecom.TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(android.telecom.TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
            }
            startActivity(intent)
        } catch (_: Exception) {
            // System may restrict role change on some OEMs
        }
    }

    private fun showSettingsFamilyPinDialog() {
        CaregiverLockDialog.showCreatePinDialog(
            context = this,
            titleRes = R.string.settings_family_pin_title,
            messageRes = R.string.remote_pin_dialog_message,
            positiveLabelRes = R.string.save_button,
            negativeLabelRes = R.string.sos_cancel,
            cancelable = true,
            onPinSaved = { pin ->
                SeniorPrefs.setCaregiverPin(this, pin)
                SeniorPrefs.setCaregiverLockEnabled(this, true)
                SeniorPrefs.setPinPromptDismissed(this, true)
                updateSeniorControlLabels()
                Toast.makeText(this, getString(R.string.startup_pin_saved), Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun showTapHoldPickerDialog() {
        val values = intArrayOf(0, 1, 2)
        val labels = arrayOf(
            getString(R.string.tap_hold_immediate),
            getString(R.string.tap_hold_1s),
            getString(R.string.tap_hold_2s)
        )
        val currentIdx = values.indexOf(SeniorPrefs.getTapHoldSeconds(this)).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(R.string.settings_tap_hold_label)
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                SeniorPrefs.setTapHoldSeconds(this, values[which])
                updateSeniorControlLabels()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    private fun showVoiceRatePickerDialog() {
        val rates = floatArrayOf(SeniorPrefs.VOICE_RATE_SLOW, SeniorPrefs.VOICE_RATE_NORMAL)
        val labels = arrayOf(
            getString(R.string.voice_rate_slow),
            getString(R.string.voice_rate_normal)
        )
        val currentIdx = if (SeniorPrefs.getVoiceRate(this) < 0.94f) 0 else 1
        AlertDialog.Builder(this)
            .setTitle(R.string.settings_voice_rate_label)
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                SeniorPrefs.setVoiceRate(this, rates[which])
                updateSeniorControlLabels()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    private fun showThemePickerDialog() {
        val themes = arrayOf(
            SeniorTheme.LIGHT_HIGH_CONTRAST,
            SeniorTheme.DARK_OLED,
            SeniorTheme.YELLOW_ON_BLACK
        )
        val labels = arrayOf(
            getString(R.string.theme_light_name),
            getString(R.string.theme_dark_name),
            getString(R.string.theme_yellow_black_name)
        )
        val currentIdx = themes.indexOf(SeniorPrefs.getTheme(this)).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(R.string.settings_theme_label)
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                SeniorPrefs.setTheme(this, themes[which])
                val palette = SeniorPrefs.getPalette(this)
                SeniorThemePalette.applySystemBars(this, palette)
                findViewById<View>(R.id.settingsScrollRoot).setBackgroundColor(palette.backgroundColor)
                updateSeniorControlLabels()
                Toast.makeText(this, getString(R.string.settings_theme_applied), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    private fun showFontTierPickerDialog() {
        val tiers = arrayOf(FontTier.NORMAL, FontTier.LARGE, FontTier.EXTRA_LARGE)
        val labels = arrayOf(
            getString(R.string.font_tier_normal),
            getString(R.string.font_tier_large),
            getString(R.string.font_tier_extra_large)
        )
        val currentIdx = tiers.indexOf(SeniorPrefs.getFontTier(this)).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(R.string.settings_font_size_label)
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                SeniorPrefs.setFontTier(this, tiers[which])
                updateSeniorControlLabels()
                Toast.makeText(this, getString(R.string.settings_font_applied), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    private fun showCustomizeHomeShortcutsDialog() {
        val config = ConfigLoader.loadConfig(this) ?: return
        val customizableItems = config.gridLayout.pages.firstOrNull()?.items
            ?.filterNot { it.id in SeniorPrefs.PROTECTED_SHORTCUT_IDS }
            ?: emptyList()

        if (customizableItems.isEmpty()) return

        val hidden = SeniorPrefs.getHiddenShortcuts(this).toMutableSet()
        val labels = customizableItems.map { it.label }.toTypedArray()
        val checked = BooleanArray(customizableItems.size) { index ->
            customizableItems[index].id !in hidden
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.settings_customize_home_title)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val id = customizableItems[which].id
                if (isChecked) hidden.remove(id) else hidden.add(id)
            }
            .setPositiveButton(R.string.save_button) { _, _ ->
                SeniorPrefs.setHiddenShortcuts(this, hidden)
                Toast.makeText(this, getString(R.string.settings_customize_home_saved), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    private fun setupControls() {
        setupBrightness()
        setupVolume()
        setupWifi()
        setupFlashlight()
    }

    private fun setupExtraFeatures() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        // Spam Shield with Android 10+ ROLE_CALL_SCREENING request
        switchSpam.isChecked = prefs.getBoolean("shield_enabled", false)
        switchSpam.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                requestCallScreeningRoleIfNeeded(prefs)
            } else {
                prefs.edit().putBoolean("shield_enabled", false).apply()
            }
        }

        // Notification Reader
        switchNotificationReader.isChecked = prefs.getBoolean("notification_reader_enabled", false)
        switchNotificationReader.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("notification_reader_enabled", isChecked).apply()
            if (isChecked && !isNotificationServiceEnabled()) {
                Toast.makeText(this, getString(R.string.notification_listener_hint), Toast.LENGTH_LONG).show()
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            }
        }

        // Fall Detection toggle
        switchFallDetection.isChecked = prefs.getBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, true)
        switchFallDetection.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, isChecked).apply()
            val serviceIntent = Intent(this, FallDetectionService::class.java)
            if (isChecked) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                } catch (_: Exception) {
                    Toast.makeText(this, getString(R.string.unavailable), Toast.LENGTH_SHORT).show()
                }
            } else {
                stopService(serviceIntent)
            }
        }

        // Calibrador de detecção de queda
        updateFallSensitivityLabel()
        TouchGuard.attachSafeClick(btnFallSensitivity, this, "settings_fall_sensitivity") {
            showFallSensitivityDialog()
        }
        TouchGuard.attachSafeClick(findViewById(R.id.btnTestFallCalibration), this, "settings_fall_test") {
            com.telafacil.launcher.features.health.FallCalibrationTestDialog.show(this)
        }

        // Toque próprio bem alto (prévia ao escolher)
        updateRingtoneLabel()
        TouchGuard.attachSafeClick(btnRingtoneChoice, this, "settings_ringtone") {
            showRingtoneDialog()
        }

        // Caregiver Remote SMS Config (opt-in + PIN)
        switchRemoteConfig.isChecked = prefs.getBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, false)
        updateRemotePinSummary()
        TouchGuard.attachSafeClick(remotePinStatus, this, "settings_remote_pin") {
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                showConfigureRemotePinDialog(enableOnSave = false)
            }
        }
        switchRemoteConfig.setOnCheckedChangeListener { _, isChecked ->
            if (!isChecked) {
                prefs.edit().putBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, false).apply()
                updateRemotePinSummary()
            } else {
                val existingPin = prefs.getString(RemoteConfigReceiver.PREF_REMOTE_PIN, null)
                if (RemoteCommandParser.isValidPin(existingPin)) {
                    prefs.edit().putBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, true).apply()
                    updateRemotePinSummary()
                } else {
                    showConfigureRemotePinDialog(enableOnSave = true)
                }
            }
        }

        // Comando SMS "GPS <senha>" (opt-in + senha guardada só como hash)
        switchGpsSms.isChecked = SeniorPrefs.isGpsSmsEnabled(this)
        updateGpsPasswordSummary()
        TouchGuard.attachSafeClick(gpsPasswordStatus, this, "settings_gps_password") {
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                showConfigureGpsPasswordDialog(enableOnSave = false)
            }
        }
        // Ligar/desligar o comando GPS exige a mesma trava do cuidador que
        // trocar a senha: sem isso, qualquer pessoa com o celular na mão
        // desliga a função que a família usa para localizar.
        switchGpsSms.setOnCheckedChangeListener { _, isChecked ->
            if (suppressGpsSwitchCallback) return@setOnCheckedChangeListener
            suppressGpsSwitchCallback = true
            switchGpsSms.isChecked = !isChecked
            suppressGpsSwitchCallback = false
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                if (!isChecked) {
                    SeniorPrefs.setGpsSmsEnabled(this, false)
                    suppressGpsSwitchCallback = true
                    switchGpsSms.isChecked = false
                    suppressGpsSwitchCallback = false
                    updateGpsPasswordSummary()
                } else if (SeniorPrefs.getGpsSmsPasswordHash(this) != null) {
                    SeniorPrefs.setGpsSmsEnabled(this, true)
                    suppressGpsSwitchCallback = true
                    switchGpsSms.isChecked = true
                    suppressGpsSwitchCallback = false
                    updateGpsPasswordSummary()
                } else {
                    suppressGpsSwitchCallback = true
                    switchGpsSms.isChecked = true
                    suppressGpsSwitchCallback = false
                    showConfigureGpsPasswordDialog(enableOnSave = true)
                }
            }
        }

        // SOS: enviar a localização por SMS (ligado por padrão). Também com
        // trava do cuidador, pelo mesmo motivo do comando GPS.
        switchSosLocationSms.isChecked = SeniorPrefs.isSosLocationSmsEnabled(this)
        switchSosLocationSms.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSosSwitchCallback) return@setOnCheckedChangeListener
            suppressSosSwitchCallback = true
            switchSosLocationSms.isChecked = !isChecked
            suppressSosSwitchCallback = false
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                SeniorPrefs.setSosLocationSmsEnabled(this, isChecked)
                suppressSosSwitchCallback = true
                switchSosLocationSms.isChecked = isChecked
                suppressSosSwitchCallback = false
            }
        }
    }

    private fun showConfigureGpsPasswordDialog(enableOnSave: Boolean) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = getString(R.string.gps_password_hint)
            filters = arrayOf(InputFilter.LengthFilter(GpsSmsCommand.MAX_PASSWORD_LENGTH))
            setPadding(48, 32, 48, 32)
            textSize = 22f
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.gps_password_dialog_title)
            .setMessage(R.string.gps_password_dialog_message)
            .setView(input)
            .setPositiveButton(R.string.save_button) { _, _ ->
                val password = input.text.toString().trim()
                if (GpsSmsCommand.isValidPassword(password)) {
                    SeniorPrefs.setGpsSmsPasswordHash(this, GpsSmsCommand.hashPassword(password))
                    if (enableOnSave) {
                        SeniorPrefs.setGpsSmsEnabled(this, true)
                    }
                    updateGpsPasswordSummary()
                    Toast.makeText(this, getString(R.string.gps_password_saved), Toast.LENGTH_SHORT).show()
                } else {
                    if (enableOnSave) {
                        suppressGpsSwitchCallback = true
                        switchGpsSms.isChecked = false
                        suppressGpsSwitchCallback = false
                    }
                    Toast.makeText(this, getString(R.string.gps_password_invalid), Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.sos_cancel) { _, _ ->
                if (enableOnSave) {
                        suppressGpsSwitchCallback = true
                        switchGpsSms.isChecked = false
                        suppressGpsSwitchCallback = false
                    }
            }
            .setOnCancelListener {
                if (enableOnSave) {
                        suppressGpsSwitchCallback = true
                        switchGpsSms.isChecked = false
                        suppressGpsSwitchCallback = false
                    }
            }
            .show()
    }

    private fun updateGpsPasswordSummary() {
        val enabled = SeniorPrefs.isGpsSmsEnabled(this)
        val hasPassword = SeniorPrefs.getGpsSmsPasswordHash(this) != null
        gpsPasswordStatus.text = when {
            enabled && hasPassword -> getString(R.string.gps_password_configured_active)
            hasPassword -> getString(R.string.gps_password_configured_inactive)
            else -> getString(R.string.gps_password_not_set)
        }
    }

    private fun fallSensitivityLabel(sensitivity: FallSensitivity): String = getString(
        when (sensitivity) {
            FallSensitivity.HIGH -> R.string.fall_sensitivity_high
            FallSensitivity.MEDIUM -> R.string.fall_sensitivity_medium
            FallSensitivity.LOW -> R.string.fall_sensitivity_low
        }
    )

    private fun updateFallSensitivityLabel() {
        btnFallSensitivity.text = getString(
            R.string.fall_sensitivity_button,
            fallSensitivityLabel(SeniorPrefs.getFallSensitivity(this))
        )
    }

    private fun showFallSensitivityDialog() {
        val options = FallSensitivity.values()
        val labels = options.map { fallSensitivityLabel(it) }.toTypedArray()
        val current = options.indexOf(SeniorPrefs.getFallSensitivity(this))
        AlertDialog.Builder(this)
            .setTitle(R.string.fall_sensitivity_title)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                val chosen = options[which]
                SeniorPrefs.setFallSensitivity(this, chosen)
                updateFallSensitivityLabel()
                // Reinicia o monitoramento para aplicar a nova calibração já
                val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                if (prefs.getBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, true)) {
                    val serviceIntent = Intent(this, FallDetectionService::class.java)
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(serviceIntent)
                        } else {
                            startService(serviceIntent)
                        }
                    } catch (_: Exception) {
                    }
                }
                Toast.makeText(
                    this,
                    getString(R.string.fall_sensitivity_saved, fallSensitivityLabel(chosen)),
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
            }
            .setNeutralButton(R.string.fall_test_cta) { _, _ ->
                com.telafacil.launcher.features.health.FallCalibrationTestDialog.show(this)
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    private fun ringtoneLabel(choice: RingtoneChoice): String = getString(
        when (choice) {
            RingtoneChoice.CLASSIC -> R.string.ringtone_classic
            RingtoneChoice.BELLS -> R.string.ringtone_bells
            RingtoneChoice.ALERT -> R.string.ringtone_alert
        }
    )

    private fun updateRingtoneLabel() {
        btnRingtoneChoice.text = getString(
            R.string.ringtone_button,
            ringtoneLabel(SeniorPrefs.getRingtoneChoice(this))
        )
    }

    private fun showRingtoneDialog() {
        val options = RingtoneChoice.values()
        val labels = options.map { ringtoneLabel(it) }.toTypedArray()
        val current = options.indexOf(SeniorPrefs.getRingtoneChoice(this))
        AlertDialog.Builder(this)
            .setTitle(R.string.ringtone_title)
            .setSingleChoiceItems(labels, current) { _, which ->
                val chosen = options[which]
                SeniorPrefs.setRingtoneChoice(this, chosen)
                updateRingtoneLabel()
                SeniorRingtoneHelper.preview(this, chosen)
            }
            .setPositiveButton(R.string.save_button) { dialog, _ ->
                SeniorRingtoneHelper.stop()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.sos_cancel) { dialog, _ ->
                SeniorRingtoneHelper.stop()
                dialog.dismiss()
            }
            .show()
    }

    private fun requestCallScreeningRoleIfNeeded(prefs: android.content.SharedPreferences) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
            ) {
                callScreeningRoleLauncher.launch(
                    roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                )
                return
            }
        }
        prefs.edit().putBoolean("shield_enabled", true).apply()
        Toast.makeText(this, getString(R.string.spam_shield_activated), Toast.LENGTH_SHORT).show()
    }

    private fun showConfigureRemotePinDialog(enableOnSave: Boolean) {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = getString(R.string.remote_pin_hint)
            filters = arrayOf(InputFilter.LengthFilter(8))
            setPadding(48, 32, 48, 32)
            textSize = 22f
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.remote_pin_dialog_title)
            .setMessage(R.string.remote_pin_dialog_message)
            .setView(input)
            .setPositiveButton(R.string.save_button) { _, _ ->
                val pin = input.text.toString().trim()
                if (RemoteCommandParser.isValidPin(pin)) {
                    prefs.edit()
                        .putString(RemoteConfigReceiver.PREF_REMOTE_PIN, pin)
                        .apply()
                    // Also allow the caregiver PIN to serve as Caregiver Lock PIN if none is set
                    if (SeniorPrefs.getCaregiverPin(this).isNullOrBlank()) {
                        SeniorPrefs.setCaregiverPin(this, pin)
                    }
                    if (enableOnSave) {
                        prefs.edit().putBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, true).apply()
                    }
                    updateRemotePinSummary()
                    Toast.makeText(this, getString(R.string.remote_pin_saved), Toast.LENGTH_SHORT).show()
                } else {
                    if (enableOnSave) switchRemoteConfig.isChecked = false
                    Toast.makeText(this, getString(R.string.remote_pin_invalid), Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.sos_cancel) { _, _ ->
                if (enableOnSave) switchRemoteConfig.isChecked = false
            }
            .setOnCancelListener {
                if (enableOnSave) switchRemoteConfig.isChecked = false
            }
            .show()
    }

    private fun updateRemotePinSummary() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, false)
        val hasPin = RemoteCommandParser.isValidPin(prefs.getString(RemoteConfigReceiver.PREF_REMOTE_PIN, null))
        remotePinStatus.text = when {
            enabled && hasPin -> getString(R.string.remote_pin_configured_active)
            hasPin -> getString(R.string.remote_pin_configured_inactive)
            else -> getString(R.string.remote_pin_not_set)
        }
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat != null && flat.contains(packageName)
    }

    private fun setupBrightness() {
        try {
            if (!Settings.System.canWrite(this)) {
                brightnessSeekBar.isEnabled = false
                btnBrightnessDown.isEnabled = false
                btnBrightnessUp.isEnabled = false
                brightnessValue.text = getString(R.string.tap_to_allow)
                brightnessValue.setOnClickListener {
                    try {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(this, getString(R.string.unavailable), Toast.LENGTH_SHORT).show()
                    }
                }
                return
            }

            brightnessSeekBar.isEnabled = true
            btnBrightnessDown.isEnabled = true
            btnBrightnessUp.isEnabled = true
            brightnessValue.setOnClickListener(null)

            val currentBrightness = Settings.System.getInt(
                contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                128
            )
            brightnessSeekBar.max = 255
            brightnessSeekBar.progress = currentBrightness
            brightnessValue.text = "${(currentBrightness * 100 / 255)}%"

            val applyBrightness: (Int) -> Unit = { target ->
                val adjusted = target.coerceIn(15, 255)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, adjusted)
                brightnessSeekBar.progress = adjusted
                brightnessValue.text = "${(adjusted * 100 / 255)}%"
            }

            TouchGuard.attachSafeClick(btnBrightnessDown, this, "bright_down", isDialpad = true) {
                applyBrightness(brightnessSeekBar.progress - 30)
            }
            TouchGuard.attachSafeClick(btnBrightnessUp, this, "bright_up", isDialpad = true) {
                applyBrightness(brightnessSeekBar.progress + 30)
            }

            brightnessSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) applyBrightness(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        } catch (_: Exception) {
            brightnessSeekBar.isEnabled = false
            btnBrightnessDown.isEnabled = false
            btnBrightnessUp.isEnabled = false
            brightnessValue.text = getString(R.string.unavailable)
        }
    }

    private fun setupVolume() {
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_RING)
            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_RING)
            if (maxVolume <= 0) {
                volumeSeekBar.isEnabled = false
                btnVolumeDown.isEnabled = false
                btnVolumeUp.isEnabled = false
                volumeValue.text = getString(R.string.unavailable)
                return
            }

            volumeSeekBar.max = maxVolume
            volumeSeekBar.progress = currentVolume
            volumeValue.text = "${(currentVolume * 100 / maxVolume)}%"

            val applyVolume: (Int) -> Unit = { target ->
                val adjusted = target.coerceIn(0, maxVolume)
                audioManager.setStreamVolume(AudioManager.STREAM_RING, adjusted, AudioManager.FLAG_SHOW_UI)
                volumeSeekBar.progress = adjusted
                volumeValue.text = "${(adjusted * 100 / maxVolume)}%"
            }

            TouchGuard.attachSafeClick(btnVolumeDown, this, "vol_down", isDialpad = true) {
                applyVolume(volumeSeekBar.progress - 1)
            }
            TouchGuard.attachSafeClick(btnVolumeUp, this, "vol_up", isDialpad = true) {
                applyVolume(volumeSeekBar.progress + 1)
            }

            volumeSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) applyVolume(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        } catch (_: Exception) {
            volumeSeekBar.isEnabled = false
            btnVolumeDown.isEnabled = false
            btnVolumeUp.isEnabled = false
            volumeValue.text = getString(R.string.unavailable)
        }
    }

    private fun setupWifi() {
        wifiSwitch.setOnCheckedChangeListener { _, _ ->
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            Toast.makeText(this, getString(R.string.wifi_system_settings_hint), Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupFlashlight() {
        flashlightSwitch.setOnCheckedChangeListener { _, isChecked ->
            toggleFlashlight(isChecked)
        }
    }

    private fun toggleFlashlight(turnOn: Boolean) {
        try {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = HardwareUtils.findFlashCameraId(cameraManager)
            if (cameraId == null) {
                Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
                flashlightSwitch.isChecked = false
                return
            }
            cameraManager.setTorchMode(cameraId, turnOn)
            isFlashlightOn = turnOn
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
            flashlightSwitch.isChecked = false
        }
    }

    override fun onPause() {
        super.onPause()
        if (isFlashlightOn) {
            toggleFlashlight(false)
            flashlightSwitch.isChecked = false
        }
    }
}
