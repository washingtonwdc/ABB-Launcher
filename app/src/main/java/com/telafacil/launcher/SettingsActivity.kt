package com.telafacil.launcher

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.telafacil.launcher.features.health.FallCalibrationTestDialog
import com.telafacil.launcher.features.health.FallDetectionService
import com.telafacil.launcher.features.remote.RemoteCommandParser
import com.telafacil.launcher.model.GridItem
import com.telafacil.launcher.model.ItemType
import com.telafacil.launcher.utils.CaregiverLockDialog
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.CustomShortcut
import com.telafacil.launcher.utils.CustomShortcutType
import com.telafacil.launcher.utils.CustomShortcutsRepository
import com.telafacil.launcher.utils.DefaultLauncherHelper
import com.telafacil.launcher.utils.FallSensitivity
import com.telafacil.launcher.utils.FavoriteContactsRepository
import com.telafacil.launcher.utils.FontTier
import com.telafacil.launcher.utils.HomeGridPreset
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.RingtoneChoice
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorRingtoneHelper
import com.telafacil.launcher.utils.SeniorTheme
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tela unificada de Configurações e Área da Família do Tela Fácil.
 * Reúne checklist inicial, segurança/SOS, chamadas, acessibilidade e ajustes do aparelho
 * sem duplicidades, com suporte completo aos 3 temas e popups padronizados SeniorOptionDialog.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var backButton: AppCompatButton
    private lateinit var settingsHeaderTitle: TextView
    private lateinit var contentContainer: ViewGroup

    private lateinit var defaultLauncherCard: MaterialCardView
    private lateinit var defaultLauncherStatusText: TextView
    private lateinit var statusSosContact: TextView
    private lateinit var settingsScrollRoot: android.widget.ScrollView
    private lateinit var settingsSearchInput: EditText
    private lateinit var btnClearSettingsSearch: android.widget.ImageView
    private lateinit var settingsSearchEmptyText: TextView
    private lateinit var settingsCategoryHub: android.widget.LinearLayout
    private lateinit var sectionContainers: List<android.widget.LinearLayout>
    private var activeSectionIndex: Int = 0

    private lateinit var statusFavorites: TextView
    private lateinit var statusPermissions: TextView
    private lateinit var statusSosTest: TextView
    private lateinit var statusPin: TextView
    private lateinit var setupWizardButton: AppCompatButton

    private lateinit var settingsFamilyPinValue: TextView
    private lateinit var btnLockPinNow: AppCompatButton
    private var skipGracePeriodOnPause: Boolean = false
    private lateinit var switchCaregiverLock: SwitchCompat
    private lateinit var sosHoldDurationValue: TextView
    private lateinit var switchSosLocationSms: SwitchCompat
    private lateinit var switchSosSetupPrompt: SwitchCompat
    private lateinit var switchFallDetection: SwitchCompat
    private lateinit var btnFallSensitivity: AppCompatButton

    private lateinit var autoAnswerStatusText: TextView
    private lateinit var switchConfirmCall: SwitchCompat
    private lateinit var switchDefaultSpeaker: SwitchCompat
    private lateinit var switchSpam: SwitchCompat
    private lateinit var btnCallFilterMode: AppCompatButton
    private lateinit var btnCallBlacklist: AppCompatButton
    private lateinit var btnCallAllowlist: AppCompatButton
    private lateinit var ringtoneValueText: TextView
    private lateinit var favoritesDisplayValueText: TextView
    private lateinit var favoritesSizeValueText: TextView

    private lateinit var themeValueText: TextView
    private lateinit var fontTierValueText: TextView
    private lateinit var gridSizeValueText: TextView
    private lateinit var wallpaperValueText: TextView
    private lateinit var switchSeniorLockScreen: SwitchCompat
    private lateinit var switchClockDateLoop: SwitchCompat
    private lateinit var switchPaginatedHome: SwitchCompat
    private lateinit var unpaginatedModeRow: android.widget.LinearLayout
    private lateinit var unpaginatedModeValue: TextView
    private lateinit var switchHomeDragEdit: SwitchCompat

    private val wallpaperPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val ok = com.telafacil.launcher.utils.WallpaperHelper.saveGalleryWallpaper(this, uri)
            if (ok) {
                updateAllLabelsAndChecklist()
                Toast.makeText(this, getString(R.string.wallpaper_applied), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, getString(R.string.wallpaper_error), Toast.LENGTH_SHORT).show()
            }
        }
    }
    private lateinit var switchTremorGuard: SwitchCompat
    private lateinit var tapHoldValueText: TextView
    private lateinit var switchTtsFeedback: SwitchCompat
    private lateinit var voiceRateValueText: TextView
    private lateinit var switchHapticFeedback: SwitchCompat
    private lateinit var switchNotificationReader: SwitchCompat

    private lateinit var brightnessSeekBar: SeekBar
    private lateinit var volumeSeekBar: SeekBar
    private lateinit var btnBrightnessDown: AppCompatButton
    private lateinit var btnBrightnessUp: AppCompatButton
    private lateinit var btnVolumeDown: AppCompatButton
    private lateinit var btnVolumeUp: AppCompatButton
    private lateinit var brightnessValue: TextView
    private lateinit var volumeValue: TextView
    private lateinit var systemSettingsButton: AppCompatButton

    private var suppressCaregiverSwitchCallback = false
    private var suppressSosSwitchCallback = false
    private var suppressSyncCallbacks = false

    private val defaultHomeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updateAllLabelsAndChecklist()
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
        setupUnifiedControls()
        setupDeviceControls()
        val savedSection = savedInstanceState?.getInt("active_section_index", 0) ?: 0
        if (savedSection != 0) {
            openSettingsSection(savedSection)
        }
        if (CaregiverLockDialog.hasConfiguredPin(this) && !CaregiverLockDialog.isWithinGracePeriod()) {
            contentContainer.visibility = View.INVISIBLE
            CaregiverLockDialog.runAlwaysGuarded(
                context = this,
                onDenied = {
                    skipGracePeriodOnPause = true
                    super.finish()
                }
            ) {
                contentContainer.visibility = View.VISIBLE
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("active_section_index", activeSectionIndex)
    }

    override fun onResume() {
        super.onResume()
        refreshBrightnessState()
        updateAllLabelsAndChecklist()
        applySettingsTheme()
        com.telafacil.launcher.utils.FontScaleHelper.applyToActivity(this)
    }

    override fun onPause() {
        super.onPause()
        if (!isFinishing && !skipGracePeriodOnPause) {
            CaregiverLockDialog.markUnlockedForGracePeriod()
        }
    }

    override fun finish() {
        if (CaregiverLockDialog.hasConfiguredPin(this)) {
            skipGracePeriodOnPause = true
            CaregiverLockDialog.lockNow()
        }
        super.finish()
    }

    private fun initViews() {
        contentContainer = findViewById(R.id.settingsContentContainer)
        backButton = findViewById(R.id.backButton)
        settingsHeaderTitle = findViewById(R.id.settingsHeaderTitle)

        defaultLauncherCard = findViewById(R.id.defaultLauncherCard)
        defaultLauncherStatusText = findViewById(R.id.defaultLauncherStatusText)
        statusSosContact = findViewById(R.id.statusSosContact)
        statusFavorites = findViewById(R.id.statusFavorites)
        statusPermissions = findViewById(R.id.statusPermissions)
        statusSosTest = findViewById(R.id.statusSosTest)
        statusPin = findViewById(R.id.statusPin)
        setupWizardButton = findViewById(R.id.setupWizardButton)

        settingsFamilyPinValue = findViewById(R.id.settingsFamilyPinValue)
        btnLockPinNow = findViewById(R.id.btnLockPinNow)
        switchCaregiverLock = findViewById(R.id.switchCaregiverLock)
        sosHoldDurationValue = findViewById(R.id.sosHoldDurationValue)
        switchSosLocationSms = findViewById(R.id.switchSosLocationSms)
        switchSosSetupPrompt = findViewById(R.id.switchSosSetupPrompt)
        switchFallDetection = findViewById(R.id.switchFallDetection)
        btnFallSensitivity = findViewById(R.id.btnFallSensitivity)

        autoAnswerStatusText = findViewById(R.id.autoAnswerStatusText)
        switchConfirmCall = findViewById(R.id.switchConfirmCall)
        switchDefaultSpeaker = findViewById(R.id.switchDefaultSpeaker)
        switchSpam = findViewById(R.id.switchSpam)
        btnCallFilterMode = findViewById(R.id.btnCallFilterMode)
        btnCallBlacklist = findViewById(R.id.btnCallBlacklist)
        btnCallAllowlist = findViewById(R.id.btnCallAllowlist)
        ringtoneValueText = findViewById(R.id.ringtoneValueText)
        favoritesDisplayValueText = findViewById(R.id.favoritesDisplayValueText)
        favoritesSizeValueText = findViewById(R.id.favoritesSizeValueText)

        themeValueText = findViewById(R.id.themeValueText)
        fontTierValueText = findViewById(R.id.fontTierValueText)
        gridSizeValueText = findViewById(R.id.gridSizeValueText)
        wallpaperValueText = findViewById(R.id.wallpaperValueText)
        switchSeniorLockScreen = findViewById(R.id.switchSeniorLockScreen)
        switchClockDateLoop = findViewById(R.id.switchClockDateLoop)
        switchPaginatedHome = findViewById(R.id.switchPaginatedHome)
        unpaginatedModeRow = findViewById(R.id.unpaginatedModeRow)
        unpaginatedModeValue = findViewById(R.id.unpaginatedModeValue)
        switchHomeDragEdit = findViewById(R.id.switchHomeDragEdit)
        switchTremorGuard = findViewById(R.id.switchTremorGuard)
        tapHoldValueText = findViewById(R.id.tapHoldValueText)
        switchTtsFeedback = findViewById(R.id.switchTtsFeedback)
        voiceRateValueText = findViewById(R.id.voiceRateValueText)
        switchHapticFeedback = findViewById(R.id.switchHapticFeedback)
        switchNotificationReader = findViewById(R.id.switchNotificationReader)

        brightnessSeekBar = findViewById(R.id.brightnessSeekBar)
        volumeSeekBar = findViewById(R.id.volumeSeekBar)
        btnBrightnessDown = findViewById(R.id.btnBrightnessDown)
        btnBrightnessUp = findViewById(R.id.btnBrightnessUp)
        btnVolumeDown = findViewById(R.id.btnVolumeDown)
        btnVolumeUp = findViewById(R.id.btnVolumeUp)
        brightnessValue = findViewById(R.id.brightnessValue)
        volumeValue = findViewById(R.id.volumeValue)
        systemSettingsButton = findViewById(R.id.systemSettingsButton)

        settingsScrollRoot = findViewById(R.id.settingsScrollRoot)
        settingsSearchInput = findViewById(R.id.settingsSearchInput)
        btnClearSettingsSearch = findViewById(R.id.btnClearSettingsSearch)
        settingsSearchEmptyText = findViewById(R.id.settingsSearchEmptyText)
        settingsCategoryHub = findViewById(R.id.settingsCategoryHub)
        sectionContainers = listOf(
            findViewById(R.id.settingsSection1),
            findViewById(R.id.settingsSection2),
            findViewById(R.id.settingsSection3),
            findViewById(R.id.settingsSection4),
            findViewById(R.id.settingsSection4Home),
            findViewById(R.id.settingsSection4A11y),
            findViewById(R.id.settingsSection5)
        )

        TouchGuard.attachSafeClick(findViewById(R.id.hubModuleQuick), this, "hub_quick") {
            openSettingsSection(1)
        }
        TouchGuard.attachSafeClick(findViewById(R.id.hubModuleSafety), this, "hub_safety") {
            openSettingsSection(2)
        }
        TouchGuard.attachSafeClick(findViewById(R.id.hubModuleCalls), this, "hub_calls") {
            openSettingsSection(3)
        }
        TouchGuard.attachSafeClick(findViewById(R.id.hubModuleAppearance), this, "hub_appearance") {
            openSettingsSection(4)
        }
        TouchGuard.attachSafeClick(findViewById(R.id.hubModuleHomeLayout), this, "hub_home_layout") {
            openSettingsSection(5)
        }
        TouchGuard.attachSafeClick(findViewById(R.id.hubModuleVoiceA11y), this, "hub_voice_a11y") {
            openSettingsSection(6)
        }
        TouchGuard.attachSafeClick(findViewById(R.id.hubModuleSystem), this, "hub_system") {
            openSettingsSection(7)
        }

        TouchGuard.attachSafeClick(btnClearSettingsSearch, this, "settings_clear_search") {
            settingsSearchInput.setText("")
        }
        settingsSearchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applySettingsSearch(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        TouchGuard.attachSafeClick(backButton, this, "settings_back") { handleSettingsBack() }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleSettingsBack()
            }
        })

        TouchGuard.attachSafeClick(defaultLauncherCard, this, "settings_default_launcher") {
            try {
                defaultHomeRoleLauncher.launch(DefaultLauncherHelper.createSetDefaultHomeIntent(this))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
        }

        // Checklist rows
        TouchGuard.attachSafeClick(findViewById(R.id.checkRowSosContact), this, "chk_sos") {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }
        TouchGuard.attachSafeClick(findViewById(R.id.checkRowFavorites), this, "chk_fav") {
            startActivity(Intent(this, ContactsActivity::class.java))
        }
        TouchGuard.attachSafeClick(findViewById(R.id.checkRowPermissions), this, "chk_perm") {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
            startActivity(intent)
        }
        TouchGuard.attachSafeClick(findViewById(R.id.checkRowSosTest), this, "chk_sos_test") {
            launchSimulatedSosTest()
        }
        TouchGuard.attachSafeClick(findViewById(R.id.checkRowPin), this, "chk_pin") {
            showSettingsFamilyPinDialog()
        }

        TouchGuard.attachSafeClick(setupWizardButton, this, "settings_wizard") {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }

        TouchGuard.attachSafeClick(findViewById(R.id.settingsFamilyPinCard), this, "settings_family_pin") {
            showSettingsFamilyPinDialog()
        }

        TouchGuard.attachSafeClick(findViewById(R.id.btnTestSosSimulated), this, "settings_test_sos") {
            launchSimulatedSosTest()
        }

        listOf(
            2 to R.id.btnHold2s,
            3 to R.id.btnHold3s,
            4 to R.id.btnHold4s,
            5 to R.id.btnHold5s
        ).forEach { (sec, viewId) ->
            TouchGuard.attachSafeClick(findViewById<AppCompatButton>(viewId), this, "sos_hold_${sec}s") {
                SeniorPrefs.setSosHoldSeconds(this, sec)
                updateAllLabelsAndChecklist()
                applyHoldDurationButtonStyles(SeniorPrefs.getPalette(this))
                Toast.makeText(this, getString(R.string.sos_hold_duration_saved, sec), Toast.LENGTH_SHORT).show()
            }
        }

        TouchGuard.attachSafeClick(btnFallSensitivity, this, "settings_fall_sensitivity") {
            showFallSensitivityDialog()
        }
        TouchGuard.attachSafeClick(findViewById(R.id.btnTestFallCalibration), this, "settings_fall_test") {
            FallCalibrationTestDialog.show(this) {
                updateAllLabelsAndChecklist()
            }
        }

        TouchGuard.attachSafeClick(findViewById(R.id.autoAnswerCard), this, "settings_auto_answer") {
            showAutoAnswerConfigDialog()
        }

        TouchGuard.attachSafeClick(findViewById(R.id.ringtoneCard), this, "settings_ringtone") {
            showRingtoneDialog()
        }

        TouchGuard.attachSafeClick(findViewById(R.id.favoritesDisplaySelectorCard), this, "settings_favorites_display") {
            showFavoritesDisplayModeDialog()
        }

        TouchGuard.attachSafeClick(findViewById(R.id.favoritesSizeSelectorCard), this, "settings_favorites_size") {
            showFavoritesSizeDialog()
        }

        TouchGuard.attachSafeClick(findViewById(R.id.themeSelectorCard), this, "settings_theme") {
            showThemePickerDialog()
        }
        TouchGuard.attachSafeClick(findViewById(R.id.fontTierSelectorCard), this, "settings_font") {
            showFontTierPickerDialog()
        }
        TouchGuard.attachSafeClick(findViewById(R.id.gridSizeSelectorCard), this, "settings_grid_size") {
            showGridSizePickerDialog()
        }
        TouchGuard.attachSafeClick(findViewById(R.id.wallpaperSelectorCard), this, "settings_wallpaper") {
            showWallpaperPickerDialog()
        }
        TouchGuard.attachSafeClick(btnLockPinNow, this, "settings_lock_pin_now") {
            skipGracePeriodOnPause = true
            CaregiverLockDialog.lockNow()
            Toast.makeText(this, getString(R.string.settings_lock_pin_now_toast), Toast.LENGTH_SHORT).show()
            finish()
        }
        switchSeniorLockScreen.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSyncCallbacks) return@setOnCheckedChangeListener
            SeniorPrefs.setSeniorLockScreenEnabled(this, isChecked)
            SeniorLockScreenService.syncState(this)
        }
        switchClockDateLoop.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSyncCallbacks) return@setOnCheckedChangeListener
            SeniorPrefs.setClockDateLoopEnabled(this, isChecked)
        }
        TouchGuard.attachSafeClick(findViewById(R.id.btnPreviewLockScreen), this, "settings_preview_lock") {
            startActivity(Intent(this, LockScreenActivity::class.java))
        }
        TouchGuard.attachSafeClick(findViewById(R.id.btnAndroidSecurity), this, "settings_android_security") {
            try {
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
        TouchGuard.attachSafeClick(findViewById(R.id.customizeHomeCard), this, "settings_customize_home") {
            showOrganizeIconsMenu()
        }
        TouchGuard.attachSafeClick(findViewById(R.id.tapHoldSelectorCard), this, "settings_tap_hold") {
            showTapHoldPickerDialog()
        }
        TouchGuard.attachSafeClick(findViewById(R.id.voiceRateSelectorCard), this, "settings_voice_rate") {
            showVoiceRatePickerDialog()
        }

        TouchGuard.attachSafeClick(findViewById(R.id.wifiCard), this, "settings_wifi") {
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            Toast.makeText(this, getString(R.string.wifi_system_settings_hint), Toast.LENGTH_SHORT).show()
        }

        TouchGuard.attachSafeClick(systemSettingsButton, this, "settings_system") {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun setupUnifiedControls() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        switchCaregiverLock.isChecked = SeniorPrefs.isCaregiverLockEnabled(this)
        switchCaregiverLock.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCaregiverSwitchCallback) return@setOnCheckedChangeListener
            if (isChecked) {
                if (!RemoteCommandParser.isValidPin(SeniorPrefs.getCaregiverPin(this))) {
                    suppressCaregiverSwitchCallback = true
                    switchCaregiverLock.isChecked = false
                    suppressCaregiverSwitchCallback = false
                    showSettingsFamilyPinDialog()
                } else {
                    SeniorPrefs.setCaregiverLockEnabled(this, true)
                    Toast.makeText(this, getString(R.string.caregiver_lock_enabled_msg), Toast.LENGTH_LONG).show()
                }
            } else {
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

        switchSosSetupPrompt.isChecked = SeniorPrefs.shouldShowSosSetupPrompt(this)
        switchSosSetupPrompt.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setShowSosSetupPrompt(this, isChecked)
        }

        switchFallDetection.isChecked = prefs.getBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, false)
        switchFallDetection.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSyncCallbacks) return@setOnCheckedChangeListener
            val serviceIntent = Intent(this, FallDetectionService::class.java)
            if (isChecked) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                    prefs.edit().putBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, true).apply()
                } catch (_: Exception) {
                    prefs.edit().putBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, false).apply()
                    suppressSyncCallbacks = true
                    switchFallDetection.isChecked = false
                    suppressSyncCallbacks = false
                    Toast.makeText(this, getString(R.string.unavailable), Toast.LENGTH_SHORT).show()
                }
            } else {
                prefs.edit().putBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, false).apply()
                stopService(serviceIntent)
            }
        }

        switchConfirmCall.isChecked = SeniorPrefs.isConfirmBeforeCall(this)
        switchConfirmCall.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setConfirmBeforeCall(this, isChecked)
        }

        switchDefaultSpeaker.isChecked = SeniorPrefs.isDefaultSpeakerEnabled(this)
        switchDefaultSpeaker.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setDefaultSpeakerEnabled(this, isChecked)
        }

        switchSpam.isChecked = prefs.getBoolean("shield_enabled", false)
        switchSpam.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                requestCallScreeningRoleIfNeeded(prefs)
            } else {
                prefs.edit().putBoolean("shield_enabled", false).apply()
            }
        }
        TouchGuard.attachSafeClick(btnCallFilterMode, this, "settings_call_filter_mode") {
            showCallFilterModeDialog()
        }
        TouchGuard.attachSafeClick(btnCallBlacklist, this, "settings_call_blacklist") {
            showCallFilterListDialog(isBlacklist = true)
        }
        TouchGuard.attachSafeClick(btnCallAllowlist, this, "settings_call_allowlist") {
            showCallFilterListDialog(isBlacklist = false)
        }

        switchPaginatedHome.isChecked = SeniorPrefs.isPaginatedHomeEnabled(this)
        updateUnpaginatedModeRow()
        switchPaginatedHome.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setPaginatedHomeEnabled(this, isChecked)
            updateUnpaginatedModeRow()
        }
        TouchGuard.attachSafeClick(unpaginatedModeRow, this, "settings_unpaginated_mode") {
            showUnpaginatedModeDialog()
        }

        switchHomeDragEdit.isChecked = SeniorPrefs.isHomeDragEditEnabled(this)
        switchHomeDragEdit.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setHomeDragEditEnabled(this, isChecked)
        }

        switchTremorGuard.isChecked = SeniorPrefs.isTremorGuardEnabled(this)
        switchTremorGuard.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setTremorGuardEnabled(this, isChecked)
        }

        switchTtsFeedback.isChecked = SeniorPrefs.isTtsFeedbackEnabled(this)
        switchTtsFeedback.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setTtsFeedbackEnabled(this, isChecked)
        }

        switchHapticFeedback.isChecked = SeniorPrefs.isHapticFeedbackEnabled(this)
        switchHapticFeedback.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setHapticFeedbackEnabled(this, isChecked)
        }

        switchNotificationReader.isChecked = prefs.getBoolean("notification_reader_enabled", false)
        switchNotificationReader.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("notification_reader_enabled", isChecked).apply()
            if (isChecked && !isNotificationServiceEnabled()) {
                Toast.makeText(this, getString(R.string.notification_listener_hint), Toast.LENGTH_LONG).show()
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            }
        }
    }

    private fun updateAllLabelsAndChecklist() {
        val isDefaultHome = DefaultLauncherHelper.isDefaultHomeLauncher(this)
        defaultLauncherStatusText.text = getString(
            if (isDefaultHome) R.string.default_launcher_active else R.string.default_launcher_inactive
        )

        val config = ConfigLoader.loadConfig(this)
        val hasSosContact = config?.sosConfiguration?.contacts?.any { PhoneUtils.isValidPhoneNumber(it) } == true
        val hasFavorites = FavoriteContactsRepository.getFavorites(this).isNotEmpty()
        val hasCorePermissions = listOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.ACCESS_FINE_LOCATION
        ).all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
        val sosTestDone = SeniorPrefs.isSosTestCompleted(this)
        val hasPin = RemoteCommandParser.isValidPin(SeniorPrefs.getCaregiverPin(this))

        val palette = SeniorPrefs.getPalette(this)
        bindChecklistStatus(statusSosContact, hasSosContact, palette)
        bindChecklistStatus(statusFavorites, hasFavorites, palette)
        bindChecklistStatus(statusPermissions, hasCorePermissions, palette)
        bindChecklistStatus(statusSosTest, sosTestDone, palette)
        bindChecklistStatus(statusPin, hasPin, palette)

        settingsFamilyPinValue.text = getString(
            if (hasPin) R.string.family_pin_set_status else R.string.family_pin_not_set_status
        )
        btnLockPinNow.visibility = if (hasPin) View.VISIBLE else View.GONE

        val holdSecs = SeniorPrefs.getSosHoldSeconds(this)
        sosHoldDurationValue.text = getString(R.string.sos_hold_duration_value, holdSecs)

        btnFallSensitivity.text = getString(
            R.string.fall_sensitivity_button,
            fallSensitivityLabel(SeniorPrefs.getFallSensitivity(this))
        )

        val autoAnswerOn = SeniorPrefs.isAutoAnswerEnabled(this)
        val autoAnswerNum = SeniorPrefs.getAutoAnswerNumber(this).orEmpty()
        autoAnswerStatusText.text = if (autoAnswerOn && autoAnswerNum.isNotBlank()) {
            getString(R.string.auto_answer_status_active, autoAnswerNum)
        } else {
            getString(R.string.auto_answer_status_inactive)
        }

        ringtoneValueText.text = ringtoneLabel(SeniorPrefs.getRingtoneChoice(this))
        favoritesDisplayValueText.text = getString(
            if (SeniorPrefs.getFavoritesDisplayMode(this) == com.telafacil.launcher.utils.FavoritesDisplayMode.PHOTO_NAME_PILLS) {
                R.string.favorites_mode_pills
            } else {
                R.string.favorites_mode_full
            }
        )
        favoritesSizeValueText.text = getString(
            when (SeniorPrefs.getFavoritesSizeTier(this)) {
                com.telafacil.launcher.utils.FavoritesSizeTier.COMPACT -> R.string.favorites_size_compact
                com.telafacil.launcher.utils.FavoritesSizeTier.MEDIUM -> R.string.favorites_size_medium
                com.telafacil.launcher.utils.FavoritesSizeTier.LARGE -> R.string.favorites_size_large
            }
        )

        themeValueText.text = getString(SeniorPrefs.getTheme(this).labelRes)

        btnCallFilterMode.text = getString(
            R.string.call_filter_mode_button,
            callFilterModeLabel(SeniorPrefs.getCallFilterMode(this))
        )
        btnCallBlacklist.text = getString(
            R.string.call_blacklist_button,
            com.telafacil.launcher.utils.CallFilterRepository.getBlacklist(this).size
        )
        btnCallAllowlist.text = getString(
            R.string.call_allowlist_button,
            com.telafacil.launcher.utils.CallFilterRepository.getAllowlist(this).size
        )

        fontTierValueText.text = when (SeniorPrefs.getFontTier(this)) {
            FontTier.NORMAL -> getString(R.string.font_tier_normal)
            FontTier.LARGE -> getString(R.string.font_tier_large)
            FontTier.EXTRA_LARGE -> getString(R.string.font_tier_extra_large)
        }

        gridSizeValueText.text = gridPresetLabel(SeniorPrefs.getHomeGridPreset(this))
        wallpaperValueText.text = wallpaperPresetLabel(SeniorPrefs.getWallpaperPreset(this))
        suppressCaregiverSwitchCallback = true
        switchCaregiverLock.isChecked = SeniorPrefs.isCaregiverLockEnabled(this)
        suppressCaregiverSwitchCallback = false
        suppressSyncCallbacks = true
        switchSeniorLockScreen.isChecked = SeniorPrefs.isSeniorLockScreenEnabled(this)
        switchClockDateLoop.isChecked = SeniorPrefs.isClockDateLoopEnabled(this)
        suppressSyncCallbacks = false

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
    }

    private fun bindChecklistStatus(target: TextView, done: Boolean, palette: SeniorThemePalette) {
        target.text = getString(if (done) R.string.family_check_done else R.string.family_check_pending)
        target.setTextColor(
            if (done) palette.accentButtonBg else ContextCompat.getColor(this, R.color.abb_sos)
        )
    }

    private fun applySettingsTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        findViewById<View>(R.id.settingsScrollRoot).setBackgroundColor(palette.backgroundColor)
        settingsHeaderTitle.setTextColor(palette.primaryTextColor)
        applyThemeRecursively(contentContainer, palette, insidePrimaryCta = false)
        applyHoldDurationButtonStyles(palette)
        updateAllLabelsAndChecklist()
    }

    private fun applyThemeRecursively(view: View, palette: SeniorThemePalette, insidePrimaryCta: Boolean) {
        val tag = view.tag as? String
        if (view is MaterialCardView) {
            if (tag == "cta_primary") {
                view.setCardBackgroundColor(palette.accentButtonBg)
                view.strokeColor = palette.accentButtonBg
                for (i in 0 until view.childCount) {
                    applyThemeRecursively(view.getChildAt(i), palette, insidePrimaryCta = true)
                }
                return
            } else {
                view.setCardBackgroundColor(palette.surfaceColor)
                view.strokeColor = palette.borderColor
            }
        } else if (view is AppCompatButton) {
            when (tag) {
                "btn_primary" -> SeniorOptionDialog.stylePrimaryButton(view, palette)
                "btn_secondary" -> SeniorOptionDialog.styleSecondaryButton(view, palette)
                "btn_sos" -> SeniorOptionDialog.styleDestructiveButton(view)
                "hold_btn" -> Unit
            }
            return
        } else if (view is SwitchCompat) {
            view.thumbTintList = ColorStateList.valueOf(palette.accentButtonBg)
            view.trackTintList = ColorStateList.valueOf(palette.borderColor)
            return
        } else if (view is SeekBar) {
            view.thumbTintList = ColorStateList.valueOf(palette.accentButtonBg)
            view.progressTintList = ColorStateList.valueOf(palette.accentButtonBg)
            view.progressBackgroundTintList = ColorStateList.valueOf(palette.borderColor)
            return
        } else if (view is ImageView) {
            val tintColor = if (tag == "icon_accent") palette.accentButtonBg else palette.secondaryTextColor
            view.imageTintList = ColorStateList.valueOf(tintColor)
            return
        } else if (view is TextView) {
            if (view is EditText) {
                view.setHintTextColor(palette.secondaryTextColor)
            }
            when {
                insidePrimaryCta || tag == "cta_text" -> view.setTextColor(palette.accentButtonText)
                tag == "section_header" || tag == "value_text" -> view.setTextColor(palette.accentButtonBg)
                tag == "secondary_text" -> view.setTextColor(palette.secondaryTextColor)
                tag == "check_status" -> Unit
                else -> view.setTextColor(palette.primaryTextColor)
            }
            return
        } else if (tag == "divider") {
            view.setBackgroundColor(palette.borderColor)
            return
        }

        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyThemeRecursively(view.getChildAt(i), palette, insidePrimaryCta)
            }
        }
    }

    private fun applyHoldDurationButtonStyles(palette: SeniorThemePalette) {
        val holdSecs = SeniorPrefs.getSosHoldSeconds(this)
        listOf(
            2 to R.id.btnHold2s,
            3 to R.id.btnHold3s,
            4 to R.id.btnHold4s,
            5 to R.id.btnHold5s
        ).forEach { (sec, viewId) ->
            val btn = findViewById<AppCompatButton>(viewId)
            if (sec == holdSecs) {
                SeniorOptionDialog.stylePrimaryButton(btn, palette)
            } else {
                SeniorOptionDialog.styleSecondaryButton(btn, palette)
            }
        }
    }

    private fun launchSimulatedSosTest() {
        val intent = Intent(this, SOSActivity::class.java).apply {
            putExtra(SOSActivity.EXTRA_TEST_MODE, true)
        }
        startActivity(intent)
    }

    private fun showAutoAnswerConfigDialog() {
        val palette = SeniorPrefs.getPalette(this)
        val currentNum = SeniorPrefs.getAutoAnswerNumber(this).orEmpty()
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_PHONE
            hint = getString(R.string.auto_answer_number_hint)
            setText(currentNum)
            SeniorOptionDialog.styleEditText(this, palette)
        }

        val favorites = FavoriteContactsRepository.getFavorites(this)
        val actions = mutableListOf<SeniorOptionDialog.ActionButton>()
        actions.add(
            SeniorOptionDialog.ActionButton(
                label = getString(R.string.save_button),
                isPrimary = true
            ) {
                val number = input.text.toString().trim()
                if (PhoneUtils.isValidPhoneNumber(number)) {
                    SeniorPrefs.setAutoAnswerNumber(this, number)
                    SeniorPrefs.setAutoAnswerEnabled(this, true)
                    com.telafacil.launcher.utils.CallFilterRepository.removeFromBlacklist(this, number)
                    com.telafacil.launcher.utils.CallFilterRepository.addToAllowlist(
                        this,
                        number,
                        getString(R.string.auto_answer_title)
                    )
                    updateAllLabelsAndChecklist()
                    Toast.makeText(this, getString(R.string.auto_answer_saved, number), Toast.LENGTH_LONG).show()
                    ensureDefaultDialerForAutoAnswer()
                } else {
                    Toast.makeText(this, getString(R.string.dialer_invalid_number), Toast.LENGTH_LONG).show()
                }
            }
        )
        if (favorites.isNotEmpty()) {
            actions.add(
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.auto_answer_pick_favorite)
                ) {
                    SeniorOptionDialog.show(
                        context = this,
                        title = getString(R.string.auto_answer_pick_favorite),
                        options = favorites.map { chosen ->
                            SeniorOptionDialog.Option(
                                title = chosen.name,
                                subtitle = chosen.phone,
                                iconRes = R.drawable.ic_contacts
                            ) {
                                SeniorPrefs.setAutoAnswerNumber(this, chosen.phone)
                                SeniorPrefs.setAutoAnswerEnabled(this, true)
                                com.telafacil.launcher.utils.CallFilterRepository.removeFromBlacklist(this, chosen.phone)
                                com.telafacil.launcher.utils.CallFilterRepository.addToAllowlist(
                                    this,
                                    chosen.phone,
                                    chosen.name
                                )
                                updateAllLabelsAndChecklist()
                                Toast.makeText(
                                    this,
                                    getString(R.string.auto_answer_saved, chosen.name),
                                    Toast.LENGTH_LONG
                                ).show()
                                ensureDefaultDialerForAutoAnswer()
                            }
                        }
                    )
                }
            )
        }
        actions.add(
            SeniorOptionDialog.ActionButton(
                label = getString(R.string.auto_answer_disable),
                isDestructive = SeniorPrefs.isAutoAnswerEnabled(this)
            ) {
                SeniorPrefs.setAutoAnswerEnabled(this, false)
                updateAllLabelsAndChecklist()
                Toast.makeText(this, getString(R.string.auto_answer_disabled), Toast.LENGTH_SHORT).show()
            }
        )

        SeniorOptionDialog.showCustom(
            context = this,
            title = getString(R.string.auto_answer_title),
            subtitle = getString(R.string.auto_answer_dialog_message),
            contentView = input,
            actions = actions
        )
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
                updateAllLabelsAndChecklist()
                Toast.makeText(this, getString(R.string.startup_pin_saved), Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun showTapHoldPickerDialog() {
        val current = SeniorPrefs.getTapHoldSeconds(this)
        val entries = listOf(
            0 to getString(R.string.tap_hold_immediate),
            1 to getString(R.string.tap_hold_1s),
            2 to getString(R.string.tap_hold_2s)
        )
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_tap_hold_label),
            options = entries.map { (value, label) ->
                SeniorOptionDialog.Option(
                    title = label,
                    selected = value == current
                ) {
                    SeniorPrefs.setTapHoldSeconds(this, value)
                    updateAllLabelsAndChecklist()
                }
            }
        )
    }

    private fun showVoiceRatePickerDialog() {
        val isSlow = SeniorPrefs.getVoiceRate(this) < 0.94f
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_voice_rate_label),
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.voice_rate_slow),
                    selected = isSlow
                ) {
                    SeniorPrefs.setVoiceRate(this, SeniorPrefs.VOICE_RATE_SLOW)
                    updateAllLabelsAndChecklist()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.voice_rate_normal),
                    selected = !isSlow
                ) {
                    SeniorPrefs.setVoiceRate(this, SeniorPrefs.VOICE_RATE_NORMAL)
                    updateAllLabelsAndChecklist()
                }
            )
        )
    }

    private fun showThemePickerDialog() {
        val current = SeniorPrefs.getTheme(this)
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_theme_label),
            options = SeniorTheme.values().map { theme ->
                SeniorOptionDialog.Option(
                    title = getString(theme.labelRes),
                    selected = theme == current
                ) {
                    SeniorPrefs.setTheme(this, theme)
                    applySettingsTheme()
                    updateAllLabelsAndChecklist()
                    Toast.makeText(this, getString(R.string.settings_theme_applied), Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun callFilterModeLabel(mode: com.telafacil.launcher.utils.CallFilterMode): String = getString(
        when (mode) {
            com.telafacil.launcher.utils.CallFilterMode.ALLOW_ALL_EXCEPT_BLACKLIST -> R.string.call_filter_mode_blacklist_only
            com.telafacil.launcher.utils.CallFilterMode.CONTACTS_ONLY -> R.string.call_filter_mode_contacts_only
            com.telafacil.launcher.utils.CallFilterMode.FAVORITES_AND_ALLOWLIST -> R.string.call_filter_mode_favorites_allowlist
            com.telafacil.launcher.utils.CallFilterMode.ALLOWLIST_ONLY -> R.string.call_filter_mode_allowlist_only
        }
    )

    private fun callFilterModeDesc(mode: com.telafacil.launcher.utils.CallFilterMode): String = getString(
        when (mode) {
            com.telafacil.launcher.utils.CallFilterMode.ALLOW_ALL_EXCEPT_BLACKLIST -> R.string.call_filter_mode_blacklist_only_desc
            com.telafacil.launcher.utils.CallFilterMode.CONTACTS_ONLY -> R.string.call_filter_mode_contacts_only_desc
            com.telafacil.launcher.utils.CallFilterMode.FAVORITES_AND_ALLOWLIST -> R.string.call_filter_mode_favorites_allowlist_desc
            com.telafacil.launcher.utils.CallFilterMode.ALLOWLIST_ONLY -> R.string.call_filter_mode_allowlist_only_desc
        }
    )

    private fun ensureCallShieldEnabled() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("shield_enabled", false)) {
            switchSpam.isChecked = true
        }
    }

    private fun showCallFilterModeDialog() {
        val current = SeniorPrefs.getCallFilterMode(this)
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.call_filter_mode_title),
            options = com.telafacil.launcher.utils.CallFilterMode.values().map { mode ->
                SeniorOptionDialog.Option(
                    title = callFilterModeLabel(mode),
                    subtitle = callFilterModeDesc(mode),
                    selected = mode == current
                ) {
                    SeniorPrefs.setCallFilterMode(this, mode)
                    ensureCallShieldEnabled()
                    updateAllLabelsAndChecklist()
                }
            }
        )
    }

    private fun showCallFilterListDialog(isBlacklist: Boolean) {
        val entries = if (isBlacklist) {
            com.telafacil.launcher.utils.CallFilterRepository.getBlacklist(this)
        } else {
            com.telafacil.launcher.utils.CallFilterRepository.getAllowlist(this)
        }
        val title = getString(if (isBlacklist) R.string.call_blacklist_title else R.string.call_allowlist_title)
        val subtitle = getString(if (isBlacklist) R.string.call_blacklist_subtitle else R.string.call_allowlist_subtitle)
        val addLabel = getString(if (isBlacklist) R.string.call_blacklist_add else R.string.call_allowlist_add)

        val options = listOf(
            SeniorOptionDialog.Option(
                title = addLabel,
                iconRes = android.R.drawable.ic_input_add
            ) {
                showAddCallFilterEntryDialog(isBlacklist)
            }
        ) + entries.map { entry ->
            val display = if (entry.label.isNotBlank()) entry.label else entry.number
            val sub = if (entry.label.isNotBlank()) entry.number else null
            SeniorOptionDialog.Option(
                title = display,
                subtitle = sub,
                iconRes = if (isBlacklist) android.R.drawable.ic_delete else android.R.drawable.ic_menu_call
            ) {
                if (isBlacklist) {
                    com.telafacil.launcher.utils.CallFilterRepository.removeFromBlacklist(this, entry.number)
                    Toast.makeText(this, getString(R.string.call_blacklist_removed), Toast.LENGTH_SHORT).show()
                } else {
                    com.telafacil.launcher.utils.CallFilterRepository.removeFromAllowlist(this, entry.number)
                    Toast.makeText(this, getString(R.string.call_allowlist_removed), Toast.LENGTH_SHORT).show()
                }
                updateAllLabelsAndChecklist()
                showCallFilterListDialog(isBlacklist)
            }
        }

        SeniorOptionDialog.show(
            context = this,
            title = title,
            subtitle = subtitle,
            options = options
        )
    }

    private fun showAddCallFilterEntryDialog(isBlacklist: Boolean) {
        val title = getString(if (isBlacklist) R.string.call_blacklist_add else R.string.call_allowlist_add)
        val options = mutableListOf(
            SeniorOptionDialog.Option(
                title = getString(R.string.call_filter_add_manual),
                iconRes = android.R.drawable.ic_menu_edit
            ) {
                showManualAddCallFilterDialog(isBlacklist)
            },
            SeniorOptionDialog.Option(
                title = getString(R.string.call_filter_add_from_contacts),
                iconRes = android.R.drawable.ic_menu_myplaces
            ) {
                showPickContactForCallFilter(isBlacklist)
            }
        )
        if (FavoriteContactsRepository.getFavorites(this).isNotEmpty()) {
            options.add(
                SeniorOptionDialog.Option(
                    title = getString(R.string.call_filter_add_from_favorites),
                    iconRes = android.R.drawable.btn_star_big_on
                ) {
                    showPickFavoriteForCallFilter(isBlacklist)
                }
            )
        }
        SeniorOptionDialog.show(
            context = this,
            title = title,
            options = options
        )
    }

    private fun isProtectedCallNumber(number: String): Boolean {
        if (PhoneUtils.isEmergencyNumber(number)) return true
        val sosContacts = ConfigLoader.loadConfig(this)?.sosConfiguration?.contacts ?: emptyList()
        if (sosContacts.any { PhoneUtils.isValidPhoneNumber(it) && PhoneUtils.numbersMatch(it, number) }) {
            return true
        }
        val autoNum = SeniorPrefs.getAutoAnswerNumber(this)
        if (SeniorPrefs.isAutoAnswerEnabled(this) &&
            !autoNum.isNullOrBlank() &&
            PhoneUtils.numbersMatch(autoNum, number)
        ) {
            return true
        }
        return false
    }

    private fun saveCallFilterEntry(isBlacklist: Boolean, number: String, label: String) {
        if (isBlacklist) {
            if (isProtectedCallNumber(number)) {
                Toast.makeText(
                    this,
                    getString(R.string.call_blacklist_protected_error),
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            com.telafacil.launcher.utils.CallFilterRepository.addToBlacklist(this, number, label)
            Toast.makeText(this, getString(R.string.call_blacklist_added), Toast.LENGTH_SHORT).show()
        } else {
            com.telafacil.launcher.utils.CallFilterRepository.addToAllowlist(this, number, label)
            Toast.makeText(this, getString(R.string.call_allowlist_added), Toast.LENGTH_SHORT).show()
        }
        ensureCallShieldEnabled()
        updateAllLabelsAndChecklist()
    }

    private fun showManualAddCallFilterDialog(isBlacklist: Boolean) {
        val palette = SeniorPrefs.getPalette(this)
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
        }
        val numberInput = EditText(this).apply {
            hint = getString(R.string.call_filter_number_hint)
            inputType = InputType.TYPE_CLASS_PHONE
            textSize = 20f
            setTextColor(palette.primaryTextColor)
            setHintTextColor(palette.secondaryTextColor)
            setPadding(24, 20, 24, 20)
        }
        val labelInput = EditText(this).apply {
            hint = getString(R.string.call_filter_label_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            textSize = 18f
            setTextColor(palette.primaryTextColor)
            setHintTextColor(palette.secondaryTextColor)
            setPadding(24, 20, 24, 20)
        }
        container.addView(numberInput)
        container.addView(labelInput)

        var dialogRef: androidx.appcompat.app.AlertDialog? = null
        dialogRef = SeniorOptionDialog.showCustom(
            context = this,
            title = getString(if (isBlacklist) R.string.call_blacklist_add else R.string.call_allowlist_add),
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.save_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val number = numberInput.text?.toString()?.trim().orEmpty()
                    if (!PhoneUtils.isValidPhoneNumber(number)) {
                        Toast.makeText(this, getString(R.string.dialer_invalid_number), Toast.LENGTH_SHORT).show()
                        return@ActionButton
                    }
                    saveCallFilterEntry(isBlacklist, number, labelInput.text?.toString()?.trim().orEmpty())
                    dialogRef?.dismiss()
                    showCallFilterListDialog(isBlacklist)
                },
                SeniorOptionDialog.ActionButton(label = getString(R.string.sos_cancel))
            )
        )
    }

    private fun showPickFavoriteForCallFilter(isBlacklist: Boolean) {
        val favorites = FavoriteContactsRepository.getFavorites(this)
        if (favorites.isEmpty()) return
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.call_filter_add_from_favorites),
            options = favorites.map { contact ->
                SeniorOptionDialog.Option(
                    title = contact.name,
                    subtitle = contact.phone
                ) {
                    saveCallFilterEntry(isBlacklist, contact.phone, contact.name)
                    showCallFilterListDialog(isBlacklist)
                }
            }
        )
    }

    private fun showPickContactForCallFilter(isBlacklist: Boolean) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, getString(R.string.call_filter_no_contacts), Toast.LENGTH_LONG).show()
            return
        }
        val loading = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.call_filter_add_from_contacts),
            message = getString(R.string.shortcut_loading_apps)
        )
        lifecycleScope.launch {
            val contacts = withContext(Dispatchers.IO) {
                val list = mutableListOf<Pair<String, String>>()
                val seen = HashSet<String>()
                contentResolver.query(
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null,
                    null,
                    "${android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { c ->
                    val nameIdx = c.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = c.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (c.moveToNext()) {
                        val name = if (nameIdx >= 0) c.getString(nameIdx)?.trim().orEmpty() else ""
                        val num = if (numIdx >= 0) c.getString(numIdx)?.trim().orEmpty() else ""
                        if (num.isNotEmpty() && seen.add(num)) {
                            list.add((if (name.isNotEmpty()) name else num) to num)
                        }
                    }
                }
                list
            }
            if (isFinishing || isDestroyed) return@launch
            if (loading.isShowing) loading.dismiss()
            if (contacts.isEmpty()) {
                Toast.makeText(this@SettingsActivity, getString(R.string.call_filter_no_contacts), Toast.LENGTH_SHORT).show()
                return@launch
            }
            SeniorOptionDialog.showSearchableOptions(
                context = this@SettingsActivity,
                title = getString(R.string.call_filter_add_from_contacts),
                searchHint = getString(R.string.call_filter_search_contact_hint),
                options = contacts.map { (name, num) ->
                    SeniorOptionDialog.Option(title = name, subtitle = num) {
                        saveCallFilterEntry(isBlacklist, num, name)
                        showCallFilterListDialog(isBlacklist)
                    }
                }
            )
        }
    }

    private fun showFontTierPickerDialog() {
        val current = SeniorPrefs.getFontTier(this)
        val entries = listOf(
            FontTier.NORMAL to getString(R.string.font_tier_normal),
            FontTier.LARGE to getString(R.string.font_tier_large),
            FontTier.EXTRA_LARGE to getString(R.string.font_tier_extra_large)
        )
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_font_size_label),
            options = entries.map { (tier, label) ->
                SeniorOptionDialog.Option(
                    title = label,
                    selected = tier == current
                ) {
                    SeniorPrefs.setFontTier(this, tier)
                    updateAllLabelsAndChecklist()
                    com.telafacil.launcher.utils.FontScaleHelper.applyToActivity(this)
                    Toast.makeText(this, getString(R.string.settings_font_applied), Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun gridPresetLabel(preset: HomeGridPreset): String = getString(
        when (preset) {
            HomeGridPreset.GRID_1X3 -> R.string.grid_preset_1x3
            HomeGridPreset.GRID_2X2 -> R.string.grid_preset_2x2
            HomeGridPreset.GRID_2X3 -> R.string.grid_preset_2x3
            HomeGridPreset.GRID_3X3 -> R.string.grid_preset_3x3
        }
    )

    private fun showGridSizePickerDialog() {
        val current = SeniorPrefs.getHomeGridPreset(this)
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_grid_size_label),
            options = HomeGridPreset.values().map { preset ->
                SeniorOptionDialog.Option(
                    title = gridPresetLabel(preset),
                    selected = preset == current
                ) {
                    SeniorPrefs.setHomeGridPreset(this, preset)
                    updateAllLabelsAndChecklist()
                    Toast.makeText(
                        this,
                        getString(R.string.settings_grid_size_applied),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    private fun wallpaperPresetLabel(preset: com.telafacil.launcher.utils.WallpaperPreset): String = getString(
        when (preset) {
            com.telafacil.launcher.utils.WallpaperPreset.NONE -> R.string.wallpaper_none
            com.telafacil.launcher.utils.WallpaperPreset.GATINHO -> R.string.wallpaper_gatinho
            com.telafacil.launcher.utils.WallpaperPreset.CACHORRO -> R.string.wallpaper_cachorro
            com.telafacil.launcher.utils.WallpaperPreset.COISAS_FOFAS -> R.string.wallpaper_coisas_fofas
            com.telafacil.launcher.utils.WallpaperPreset.UNIVERSO -> R.string.wallpaper_universo
            com.telafacil.launcher.utils.WallpaperPreset.FLORES -> R.string.wallpaper_flores
            com.telafacil.launcher.utils.WallpaperPreset.PAISAGEM -> R.string.wallpaper_paisagem
            com.telafacil.launcher.utils.WallpaperPreset.CUSTOM_PHOTO -> R.string.wallpaper_custom_photo
        }
    )

    private fun showWallpaperPickerDialog() {
        val current = SeniorPrefs.getWallpaperPreset(this)
        val presets = listOf(
            com.telafacil.launcher.utils.WallpaperPreset.NONE,
            com.telafacil.launcher.utils.WallpaperPreset.GATINHO,
            com.telafacil.launcher.utils.WallpaperPreset.CACHORRO,
            com.telafacil.launcher.utils.WallpaperPreset.COISAS_FOFAS,
            com.telafacil.launcher.utils.WallpaperPreset.UNIVERSO,
            com.telafacil.launcher.utils.WallpaperPreset.FLORES,
            com.telafacil.launcher.utils.WallpaperPreset.PAISAGEM
        )
        val options = presets.map { preset ->
            SeniorOptionDialog.Option(
                title = wallpaperPresetLabel(preset),
                selected = preset == current
            ) {
                SeniorPrefs.setWallpaperPreset(this, preset)
                updateAllLabelsAndChecklist()
                Toast.makeText(this, getString(R.string.wallpaper_applied), Toast.LENGTH_SHORT).show()
            }
        } + listOf(
            SeniorOptionDialog.Option(
                title = getString(R.string.wallpaper_pick_gallery),
                selected = current == com.telafacil.launcher.utils.WallpaperPreset.CUSTOM_PHOTO
            ) {
                wallpaperPickerLauncher.launch("image/*")
            }
        )

        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_wallpaper_label),
            options = options
        )
    }

    private fun showOrganizeIconsMenu() {
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.organize_icons_menu_title),
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.organize_icons_home_title),
                    subtitle = getString(R.string.organize_icons_home_desc)
                ) {
                    showOrganizeHomePagesDialog()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.organize_icons_page3_title),
                    subtitle = getString(R.string.organize_icons_page3_desc)
                ) {
                    showOrganizePage3Dialog()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.organize_icons_visibility_title),
                    subtitle = getString(R.string.organize_icons_visibility_desc)
                ) {
                    showCustomizeHomeShortcutsDialog()
                }
            )
        )
    }

    private fun isProtectedHomeItem(item: GridItem): Boolean {
        return item.id in SeniorPrefs.PROTECTED_SHORTCUT_IDS ||
            item.id == "item_family" ||
            item.action.equals("SOS", ignoreCase = true)
    }

    private fun showOrganizeHomePagesDialog() {
        val config = ConfigLoader.loadConfig(this) ?: return
        val firstPage = config.gridLayout.pages.firstOrNull() ?: return
        val pageSize = SeniorPrefs.getHomeGridPreset(this).pageSize.coerceAtLeast(1)

        val options = firstPage.items.mapIndexed { idx, item ->
            val pageNum = (idx / pageSize) + 1
            val posInPage = (idx % pageSize) + 1
            SeniorOptionDialog.Option(
                title = item.label,
                subtitle = getString(R.string.organize_item_position, pageNum, posInPage)
            ) {
                showHomeItemActionsDialog(idx)
            }
        } + listOf(
            SeniorOptionDialog.Option(
                title = getString(R.string.organize_restore_defaults)
            ) {
                SeniorOptionDialog.showConfirm(
                    context = this,
                    title = getString(R.string.organize_restore_defaults),
                    message = getString(R.string.organize_icons_home_desc),
                    positiveLabel = getString(R.string.organize_restore_defaults),
                    negativeLabel = getString(R.string.sos_cancel),
                    onPositive = {
                        val defaultItems = ConfigLoader.loadDefaultConfig(this)
                            ?.gridLayout?.pages?.firstOrNull()?.items ?: return@showConfirm
                        val updatedPages = config.gridLayout.pages.mapIndexed { pIdx, page ->
                            if (pIdx == 0) page.copy(items = defaultItems) else page
                        }
                        ConfigLoader.saveConfig(
                            this,
                            config.copy(gridLayout = config.gridLayout.copy(pages = updatedPages))
                        )
                        Toast.makeText(this, getString(R.string.organize_updated), Toast.LENGTH_SHORT).show()
                        showOrganizeHomePagesDialog()
                    }
                )
            }
        )

        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.organize_icons_home_title),
            subtitle = getString(R.string.organize_pick_item_subtitle),
            options = options
        )
    }

    private fun saveReorderedHomeItems(newItems: List<GridItem>) {
        val config = ConfigLoader.loadConfig(this) ?: return
        val updatedPages = config.gridLayout.pages.mapIndexed { pIdx, page ->
            if (pIdx == 0) page.copy(items = newItems) else page
        }
        ConfigLoader.saveConfig(
            this,
            config.copy(gridLayout = config.gridLayout.copy(pages = updatedPages))
        )
        Toast.makeText(this, getString(R.string.organize_updated), Toast.LENGTH_SHORT).show()
    }

    private fun showHomeItemActionsDialog(index: Int) {
        val config = ConfigLoader.loadConfig(this) ?: return
        val items = config.gridLayout.pages.firstOrNull()?.items?.toMutableList() ?: return
        if (index !in items.indices) return
        val item = items[index]

        val options = mutableListOf<SeniorOptionDialog.Option>()
        if (index > 0) {
            options.add(
                SeniorOptionDialog.Option(title = getString(R.string.organize_move_up)) {
                    val moved = items[index]
                    items[index] = items[index - 1]
                    items[index - 1] = moved
                    saveReorderedHomeItems(items)
                    showOrganizeHomePagesDialog()
                }
            )
        }
        if (index < items.lastIndex) {
            options.add(
                SeniorOptionDialog.Option(title = getString(R.string.organize_move_down)) {
                    val moved = items[index]
                    items[index] = items[index + 1]
                    items[index + 1] = moved
                    saveReorderedHomeItems(items)
                    showOrganizeHomePagesDialog()
                }
            )
        }
        if (index > 0) {
            options.add(
                SeniorOptionDialog.Option(title = getString(R.string.organize_move_first)) {
                    val moved = items.removeAt(index)
                    items.add(0, moved)
                    saveReorderedHomeItems(items)
                    showOrganizeHomePagesDialog()
                }
            )
        }
        if (items.size > 1) {
            options.add(
                SeniorOptionDialog.Option(title = getString(R.string.organize_swap_with)) {
                    showSwapHomeItemDialog(index)
                }
            )
        }
        if (!isProtectedHomeItem(item)) {
            options.add(
                SeniorOptionDialog.Option(title = getString(R.string.organize_replace_app)) {
                    showReplaceHomeItemWithAppPicker(index)
                }
            )
        }

        SeniorOptionDialog.show(
            context = this,
            title = item.label,
            options = options
        )
    }

    private fun showSwapHomeItemDialog(sourceIndex: Int) {
        val config = ConfigLoader.loadConfig(this) ?: return
        val items = config.gridLayout.pages.firstOrNull()?.items?.toMutableList() ?: return
        if (sourceIndex !in items.indices) return
        val sourceItem = items[sourceIndex]
        val pageSize = SeniorPrefs.getHomeGridPreset(this).pageSize.coerceAtLeast(1)

        val options = items.mapIndexedNotNull { idx, candidate ->
            if (idx == sourceIndex) return@mapIndexedNotNull null
            val pageNum = (idx / pageSize) + 1
            val posInPage = (idx % pageSize) + 1
            SeniorOptionDialog.Option(
                title = candidate.label,
                subtitle = getString(R.string.organize_item_position, pageNum, posInPage)
            ) {
                items[sourceIndex] = candidate
                items[idx] = sourceItem
                saveReorderedHomeItems(items)
                showOrganizeHomePagesDialog()
            }
        }

        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.organize_swap_with),
            subtitle = getString(R.string.organize_swap_pick_subtitle, sourceItem.label),
            options = options
        )
    }

    private fun showReplaceHomeItemWithAppPicker(targetIndex: Int) {
        var cancelled = false
        val loadingDialog = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.organize_replace_app),
            message = getString(R.string.shortcut_loading_apps)
        ) {
            cancelled = true
        }

        lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                packageManager.queryIntentActivities(mainIntent, 0)
                    .mapNotNull { resolveInfo ->
                        val pkg = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
                        if (pkg == packageName) return@mapNotNull null
                        val label = resolveInfo.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                        if (label.isEmpty()) return@mapNotNull null
                        val icon = try {
                            resolveInfo.loadIcon(packageManager)
                        } catch (_: Exception) {
                            null
                        }
                        Triple(label, pkg, icon)
                    }
                    .distinctBy { it.second }
                    .sortedBy { it.first.lowercase() }
            }

            if (isFinishing || isDestroyed || cancelled) return@launch
            if (loadingDialog.isShowing) loadingDialog.dismiss()

            val options = apps.map { (label, pkg, icon) ->
                SeniorOptionDialog.Option(
                    title = label,
                    subtitle = pkg,
                    iconDrawable = icon
                ) {
                    val config = ConfigLoader.loadConfig(this@SettingsActivity) ?: return@Option
                    val items = config.gridLayout.pages.firstOrNull()?.items?.toMutableList() ?: return@Option
                    if (targetIndex !in items.indices) return@Option
                    val old = items[targetIndex]
                    items[targetIndex] = old.copy(
                        type = ItemType.APP,
                        label = label,
                        packageName = pkg,
                        iconName = null,
                        action = null,
                        photoUri = null
                    )
                    saveReorderedHomeItems(items)
                    showOrganizeHomePagesDialog()
                }
            }

            SeniorOptionDialog.showSearchableOptions(
                context = this@SettingsActivity,
                title = getString(R.string.organize_replace_app),
                subtitle = getString(R.string.shortcut_pick_app_subtitle),
                searchHint = getString(R.string.shortcut_search_app_hint),
                options = options
            )
        }
    }

    private fun showOrganizePage3Dialog() {
        val shortcuts = CustomShortcutsRepository.getShortcuts(this)
        if (shortcuts.isEmpty()) {
            Toast.makeText(this, getString(R.string.organize_page3_empty), Toast.LENGTH_SHORT).show()
            return
        }

        val options = shortcuts.mapIndexed { idx, shortcut ->
            SeniorOptionDialog.Option(
                title = shortcut.label,
                subtitle = getString(R.string.organize_item_position, 3, idx + 1)
            ) {
                showPage3ItemActionsDialog(idx)
            }
        }

        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.organize_icons_page3_title),
            subtitle = getString(R.string.organize_pick_item_subtitle),
            options = options
        )
    }

    private fun savePage3Shortcuts(updated: List<CustomShortcut>) {
        CustomShortcutsRepository.saveShortcuts(this, updated)
        Toast.makeText(this, getString(R.string.organize_updated), Toast.LENGTH_SHORT).show()
    }

    private fun showPage3ItemActionsDialog(index: Int) {
        val shortcuts = CustomShortcutsRepository.getShortcuts(this).toMutableList()
        if (index !in shortcuts.indices) return
        val shortcut = shortcuts[index]

        val options = mutableListOf<SeniorOptionDialog.Option>()
        if (index > 0) {
            options.add(
                SeniorOptionDialog.Option(title = getString(R.string.organize_move_up)) {
                    val moved = shortcuts[index]
                    shortcuts[index] = shortcuts[index - 1]
                    shortcuts[index - 1] = moved
                    savePage3Shortcuts(shortcuts)
                    showOrganizePage3Dialog()
                }
            )
        }
        if (index < shortcuts.lastIndex) {
            options.add(
                SeniorOptionDialog.Option(title = getString(R.string.organize_move_down)) {
                    val moved = shortcuts[index]
                    shortcuts[index] = shortcuts[index + 1]
                    shortcuts[index + 1] = moved
                    savePage3Shortcuts(shortcuts)
                    showOrganizePage3Dialog()
                }
            )
        }
        if (shortcuts.size > 1) {
            options.add(
                SeniorOptionDialog.Option(title = getString(R.string.organize_swap_with)) {
                    showSwapPage3ItemDialog(index)
                }
            )
        }
        options.add(
            SeniorOptionDialog.Option(title = getString(R.string.organize_replace_app)) {
                showReplacePage3WithAppPicker(index)
            }
        )
        options.add(
            SeniorOptionDialog.Option(title = getString(R.string.organize_replace_contact)) {
                showReplacePage3WithContactPicker(index)
            }
        )
        options.add(
            SeniorOptionDialog.Option(title = getString(R.string.organize_remove_shortcut)) {
                shortcuts.removeAt(index)
                savePage3Shortcuts(shortcuts)
                if (shortcuts.isNotEmpty()) showOrganizePage3Dialog()
            }
        )

        SeniorOptionDialog.show(
            context = this,
            title = shortcut.label,
            options = options
        )
    }

    private fun showSwapPage3ItemDialog(sourceIndex: Int) {
        val shortcuts = CustomShortcutsRepository.getShortcuts(this).toMutableList()
        if (sourceIndex !in shortcuts.indices) return
        val source = shortcuts[sourceIndex]

        val options = shortcuts.mapIndexedNotNull { idx, candidate ->
            if (idx == sourceIndex) return@mapIndexedNotNull null
            SeniorOptionDialog.Option(
                title = candidate.label,
                subtitle = getString(R.string.organize_item_position, 3, idx + 1)
            ) {
                shortcuts[sourceIndex] = candidate
                shortcuts[idx] = source
                savePage3Shortcuts(shortcuts)
                showOrganizePage3Dialog()
            }
        }

        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.organize_swap_with),
            subtitle = getString(R.string.organize_swap_pick_subtitle, source.label),
            options = options
        )
    }

    private fun showReplacePage3WithAppPicker(targetIndex: Int) {
        var cancelled = false
        val loadingDialog = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.organize_replace_app),
            message = getString(R.string.shortcut_loading_apps)
        ) {
            cancelled = true
        }

        lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                packageManager.queryIntentActivities(mainIntent, 0)
                    .mapNotNull { resolveInfo ->
                        val pkg = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
                        if (pkg == packageName) return@mapNotNull null
                        val label = resolveInfo.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                        if (label.isEmpty()) return@mapNotNull null
                        val icon = try {
                            resolveInfo.loadIcon(packageManager)
                        } catch (_: Exception) {
                            null
                        }
                        Triple(label, pkg, icon)
                    }
                    .distinctBy { it.second }
                    .sortedBy { it.first.lowercase() }
            }

            if (isFinishing || isDestroyed || cancelled) return@launch
            if (loadingDialog.isShowing) loadingDialog.dismiss()

            val options = apps.map { (label, pkg, icon) ->
                SeniorOptionDialog.Option(
                    title = label,
                    subtitle = pkg,
                    iconDrawable = icon
                ) {
                    val shortcuts = CustomShortcutsRepository.getShortcuts(this@SettingsActivity).toMutableList()
                    if (targetIndex !in shortcuts.indices) return@Option
                    val old = shortcuts[targetIndex]
                    shortcuts[targetIndex] = old.copy(
                        type = CustomShortcutType.APP,
                        label = label,
                        packageName = pkg,
                        phone = null,
                        photoUri = null
                    )
                    savePage3Shortcuts(shortcuts)
                    showOrganizePage3Dialog()
                }
            }

            SeniorOptionDialog.showSearchableOptions(
                context = this@SettingsActivity,
                title = getString(R.string.organize_replace_app),
                subtitle = getString(R.string.shortcut_pick_app_subtitle),
                searchHint = getString(R.string.shortcut_search_app_hint),
                options = options
            )
        }
    }

    private fun showReplacePage3WithContactPicker(targetIndex: Int) {
        val loading = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.organize_replace_contact),
            message = getString(R.string.shortcut_loading_apps)
        )
        lifecycleScope.launch {
            val allContacts = withContext(Dispatchers.IO) {
                FavoriteContactsRepository.getAllContactsIncludingFavorites(this@SettingsActivity)
            }
            if (isFinishing || isDestroyed) return@launch
            if (loading.isShowing) loading.dismiss()
            if (allContacts.isEmpty()) {
                Toast.makeText(this@SettingsActivity, getString(R.string.call_filter_no_contacts), Toast.LENGTH_SHORT).show()
                return@launch
            }

            SeniorOptionDialog.showSearchableOptions(
                context = this@SettingsActivity,
                title = getString(R.string.organize_replace_contact),
                subtitle = getString(R.string.shortcut_pick_contact_subtitle),
                searchHint = getString(R.string.call_filter_search_contact_hint),
                options = allContacts.map { contact ->
                    SeniorOptionDialog.Option(
                        title = contact.name,
                        subtitle = contact.phone,
                        iconRes = R.drawable.ic_contacts
                    ) {
                        val shortcuts = CustomShortcutsRepository.getShortcuts(this@SettingsActivity).toMutableList()
                        if (targetIndex !in shortcuts.indices) return@Option
                        val old = shortcuts[targetIndex]
                        shortcuts[targetIndex] = old.copy(
                            type = CustomShortcutType.CONTACT,
                            label = contact.name,
                            phone = contact.phone,
                            photoUri = contact.photoUri,
                            packageName = null
                        )
                        savePage3Shortcuts(shortcuts)
                        showOrganizePage3Dialog()
                    }
                }
            )
        }
    }

    private fun showCustomizeHomeShortcutsDialog() {
        val config = ConfigLoader.loadConfig(this) ?: return
        val customizableItems = config.gridLayout.pages.firstOrNull()?.items
            ?.filterNot { isProtectedHomeItem(it) }
            ?: emptyList()
        if (customizableItems.isEmpty()) return

        val hidden = SeniorPrefs.getHiddenShortcuts(this).toMutableSet()
        SeniorOptionDialog.showMultiChoice(
            context = this,
            title = getString(R.string.settings_customize_home_title),
            subtitle = getString(R.string.settings_customize_home_subtitle),
            items = customizableItems.map { it.label to (it.id !in hidden) },
            positiveLabel = getString(R.string.save_button),
            onSave = { checked ->
                customizableItems.forEachIndexed { idx, item ->
                    if (checked[idx]) hidden.remove(item.id) else hidden.add(item.id)
                }
                SeniorPrefs.setHiddenShortcuts(this, hidden)
                Toast.makeText(this, getString(R.string.settings_customize_home_saved), Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun fallSensitivityLabel(sensitivity: FallSensitivity): String = getString(
        when (sensitivity) {
            FallSensitivity.HIGH -> R.string.fall_sensitivity_high
            FallSensitivity.MEDIUM -> R.string.fall_sensitivity_medium
            FallSensitivity.LOW -> R.string.fall_sensitivity_low
        }
    )

    private fun showFallSensitivityDialog() {
        val current = SeniorPrefs.getFallSensitivity(this)
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.fall_sensitivity_title),
            options = FallSensitivity.values().map { option ->
                SeniorOptionDialog.Option(
                    title = fallSensitivityLabel(option),
                    selected = option == current
                ) {
                    SeniorPrefs.setFallSensitivity(this, option)
                    updateAllLabelsAndChecklist()
                    val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    if (prefs.getBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, false)) {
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
                        getString(R.string.fall_sensitivity_saved, fallSensitivityLabel(option)),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            extraButton = SeniorOptionDialog.ActionButton(
                label = getString(R.string.fall_test_cta)
            ) {
                FallCalibrationTestDialog.show(this) {
                updateAllLabelsAndChecklist()
            }
            }
        )
    }

    private fun ringtoneLabel(choice: RingtoneChoice): String = getString(
        when (choice) {
            RingtoneChoice.CLASSIC -> R.string.ringtone_classic
            RingtoneChoice.BELLS -> R.string.ringtone_bells
            RingtoneChoice.ALERT -> R.string.ringtone_alert
        }
    )

    private fun showFavoritesDisplayModeDialog() {
        val current = SeniorPrefs.getFavoritesDisplayMode(this)
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_favorites_display_title),
            subtitle = getString(R.string.settings_favorites_display_subtitle),
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_mode_full),
                    subtitle = getString(R.string.favorites_mode_full_desc),
                    selected = current == com.telafacil.launcher.utils.FavoritesDisplayMode.FULL_CARDS
                ) {
                    SeniorPrefs.setFavoritesDisplayMode(this, com.telafacil.launcher.utils.FavoritesDisplayMode.FULL_CARDS)
                    updateAllLabelsAndChecklist()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_mode_pills),
                    subtitle = getString(R.string.favorites_mode_pills_desc),
                    selected = current == com.telafacil.launcher.utils.FavoritesDisplayMode.PHOTO_NAME_PILLS
                ) {
                    SeniorPrefs.setFavoritesDisplayMode(this, com.telafacil.launcher.utils.FavoritesDisplayMode.PHOTO_NAME_PILLS)
                    updateAllLabelsAndChecklist()
                }
            )
        )
    }

    private fun showFavoritesSizeDialog() {
        val current = SeniorPrefs.getFavoritesSizeTier(this)
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_favorites_size_title),
            subtitle = getString(R.string.settings_favorites_size_subtitle),
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_size_compact),
                    subtitle = getString(R.string.favorites_size_compact_desc),
                    selected = current == com.telafacil.launcher.utils.FavoritesSizeTier.COMPACT
                ) {
                    SeniorPrefs.setFavoritesSizeTier(this, com.telafacil.launcher.utils.FavoritesSizeTier.COMPACT)
                    updateAllLabelsAndChecklist()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_size_medium),
                    subtitle = getString(R.string.favorites_size_medium_desc),
                    selected = current == com.telafacil.launcher.utils.FavoritesSizeTier.MEDIUM
                ) {
                    SeniorPrefs.setFavoritesSizeTier(this, com.telafacil.launcher.utils.FavoritesSizeTier.MEDIUM)
                    updateAllLabelsAndChecklist()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_size_large),
                    subtitle = getString(R.string.favorites_size_large_desc),
                    selected = current == com.telafacil.launcher.utils.FavoritesSizeTier.LARGE
                ) {
                    SeniorPrefs.setFavoritesSizeTier(this, com.telafacil.launcher.utils.FavoritesSizeTier.LARGE)
                    updateAllLabelsAndChecklist()
                }
            )
        )
    }

    private fun showRingtoneDialog() {
        val current = SeniorPrefs.getRingtoneChoice(this)
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.ringtone_title),
            dismissOnOptionClick = false,
            options = RingtoneChoice.values().map { choice ->
                SeniorOptionDialog.Option(
                    title = ringtoneLabel(choice),
                    selected = choice == current
                ) {
                    SeniorPrefs.setRingtoneChoice(this, choice)
                    updateAllLabelsAndChecklist()
                    SeniorRingtoneHelper.preview(this, choice)
                }
            },
            extraButton = SeniorOptionDialog.ActionButton(
                label = getString(R.string.save_button),
                isPrimary = true
            ) {
                SeniorRingtoneHelper.stop()
            },
            onDismiss = {
                SeniorRingtoneHelper.stop()
            }
        )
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

    private fun isNotificationServiceEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat != null && flat.contains(packageName)
    }

    private fun setupDeviceControls() {
        registerBrightnessListeners()
        refreshBrightnessState()
        setupVolume()
    }

    private fun registerBrightnessListeners() {
        val applyBrightness: (Int) -> Unit = { target ->
            if (Settings.System.canWrite(this)) {
                val adjusted = target.coerceIn(15, 255)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, adjusted)
                brightnessSeekBar.progress = adjusted
                brightnessValue.text = "${(adjusted * 100 / 255)}%"
            }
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
    }

    private fun refreshBrightnessState() {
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
                try {
                    audioManager.setStreamVolume(AudioManager.STREAM_RING, adjusted, AudioManager.FLAG_SHOW_UI)
                } catch (_: SecurityException) {
                    Toast.makeText(this, getString(R.string.volume_dnd_blocked), Toast.LENGTH_LONG).show()
                    try {
                        val maxMusic = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        if (maxMusic > 0) {
                            val musicTarget = (adjusted * maxMusic / maxVolume).coerceIn(0, maxMusic)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, musicTarget, AudioManager.FLAG_SHOW_UI)
                        }
                    } catch (_: Exception) {}
                } catch (_: Exception) {
                    Toast.makeText(this, getString(R.string.unavailable), Toast.LENGTH_SHORT).show()
                }
                val actual = try {
                    audioManager.getStreamVolume(AudioManager.STREAM_RING).coerceIn(0, maxVolume)
                } catch (_: Exception) {
                    adjusted
                }
                volumeSeekBar.progress = actual
                volumeValue.text = "${(actual * 100 / maxVolume)}%"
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

    private fun updateUnpaginatedModeRow() {
        val paginated = SeniorPrefs.isPaginatedHomeEnabled(this)
        unpaginatedModeRow.visibility = if (paginated) View.GONE else View.VISIBLE
        val mode = SeniorPrefs.getUnpaginatedMode(this)
        val modeLabel = getString(
            if (mode == com.telafacil.launcher.utils.HomeScrollMode.INFINITE) {
                R.string.home_mode_infinite
            } else {
                R.string.home_mode_swipe
            }
        )
        unpaginatedModeValue.text = getString(R.string.settings_unpaginated_mode_label, modeLabel)
    }

    private fun showUnpaginatedModeDialog() {
        val current = SeniorPrefs.getUnpaginatedMode(this)
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.settings_unpaginated_mode_title),
            subtitle = getString(R.string.settings_unpaginated_mode_subtitle),
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.home_mode_swipe),
                    subtitle = getString(R.string.home_mode_swipe_desc),
                    selected = current == com.telafacil.launcher.utils.HomeScrollMode.SWIPE
                ) {
                    SeniorPrefs.setUnpaginatedMode(this, com.telafacil.launcher.utils.HomeScrollMode.SWIPE)
                    updateUnpaginatedModeRow()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.home_mode_infinite),
                    subtitle = getString(R.string.home_mode_infinite_desc),
                    selected = current == com.telafacil.launcher.utils.HomeScrollMode.INFINITE
                ) {
                    SeniorPrefs.setUnpaginatedMode(this, com.telafacil.launcher.utils.HomeScrollMode.INFINITE)
                    updateUnpaginatedModeRow()
                }
            )
        )
    }

    private fun openSettingsSection(index: Int, resetScroll: Boolean = true) {
        activeSectionIndex = index
        settingsCategoryHub.visibility = if (index == 0) View.VISIBLE else View.GONE
        settingsSearchEmptyText.visibility = View.GONE
        sectionContainers.forEachIndexed { i, container ->
            restoreAllChildrenVisibility(container)
            container.visibility = if (index == i + 1) View.VISIBLE else View.GONE
        }
        updateUnpaginatedModeRow()
        settingsHeaderTitle.text = when (index) {
            1 -> getString(R.string.settings_section_quick_setup)
            2 -> getString(R.string.settings_section_safety)
            3 -> getString(R.string.settings_section_calls)
            4 -> getString(R.string.settings_section_style)
            5 -> getString(R.string.settings_section_home_layout)
            6 -> getString(R.string.settings_section_voice_a11y)
            7 -> getString(R.string.settings_section_device)
            else -> getString(R.string.settings_title)
        }
        if (resetScroll) {
            settingsScrollRoot.post { settingsScrollRoot.scrollTo(0, 0) }
        }
    }

    private fun handleSettingsBack() {
        if (!settingsSearchInput.text.isNullOrBlank()) {
            settingsSearchInput.setText("")
            return
        }
        if (activeSectionIndex != 0) {
            openSettingsSection(0)
            return
        }
        finish()
    }

    private fun applySettingsSearch(rawQuery: String) {
        val query = normalizeForSearch(rawQuery)
        btnClearSettingsSearch.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
        if (query.isEmpty()) {
            openSettingsSection(activeSectionIndex, resetScroll = false)
            return
        }

        settingsCategoryHub.visibility = View.GONE
        settingsHeaderTitle.text = getString(R.string.settings_title)
        var totalMatches = 0

        sectionContainers.forEach { container ->
            var sectionMatches = 0
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i)
                if (child.tag == "section_header") {
                    child.visibility = View.GONE
                    continue
                }
                val matched = viewContainsSearchText(child, query)
                child.visibility = if (matched) View.VISIBLE else View.GONE
                if (matched) {
                    sectionMatches++
                    totalMatches++
                }
            }
            container.visibility = if (sectionMatches > 0) View.VISIBLE else View.GONE
        }

        if (totalMatches == 0) {
            settingsSearchEmptyText.text = getString(R.string.settings_search_empty, rawQuery.trim())
            settingsSearchEmptyText.visibility = View.VISIBLE
        } else {
            settingsSearchEmptyText.visibility = View.GONE
        }
    }

    private fun restoreAllChildrenVisibility(container: android.view.ViewGroup) {
        for (i in 0 until container.childCount) {
            container.getChildAt(i).visibility = View.VISIBLE
        }
    }

    private fun viewContainsSearchText(view: View, normalizedQuery: String): Boolean {
        if (view.visibility == View.GONE) return false
        if (view is TextView && view !is EditText) {
            val text = normalizeForSearch(view.text?.toString().orEmpty())
            if (text.contains(normalizedQuery)) return true
        }
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                if (viewContainsSearchText(view.getChildAt(i), normalizedQuery)) return true
            }
        }
        return false
    }

    private fun normalizeForSearch(input: String): String {
        val decomposed = java.text.Normalizer.normalize(input.trim().lowercase(), java.text.Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}
