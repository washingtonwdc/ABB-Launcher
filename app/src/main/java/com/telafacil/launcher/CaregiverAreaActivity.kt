package com.telafacil.launcher

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.telafacil.launcher.features.health.FallDetectionService
import com.telafacil.launcher.features.remote.RemoteCommandParser
import com.telafacil.launcher.features.remote.RemoteConfigReceiver
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.FavoriteContactsRepository
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import com.google.android.material.card.MaterialCardView

/**
 * Separated, protected area dedicated to family members and caregivers.
 * Groups the initial setup checklist, SOS hold duration (2-5s), safe simulated SOS test,
 * caregiver PIN, Remote SMS configuration, home shortcut customization, and protection toggles.
 */
class CaregiverAreaActivity : AppCompatActivity() {

    private lateinit var statusSosContact: TextView
    private lateinit var statusFavorites: TextView
    private lateinit var statusPermissions: TextView
    private lateinit var statusSosTest: TextView
    private lateinit var statusPin: TextView
    private lateinit var sosHoldDurationValue: TextView
    private lateinit var familyPinValue: TextView
    private lateinit var remotePinStatus: TextView
    private lateinit var switchRemoteConfig: SwitchCompat
    private lateinit var switchCaregiverLock: SwitchCompat
    private lateinit var switchFallDetection: SwitchCompat
    private lateinit var switchSpam: SwitchCompat
    private lateinit var switchNotificationReader: SwitchCompat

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
        setContentView(R.layout.activity_caregiver_area)

        initViews()
        setupToggles()
    }

    override fun onResume() {
        super.onResume()
        SeniorThemePalette.applySystemBars(this, SeniorPrefs.getPalette(this))
        refreshChecklistAndSummaries()
    }

    private fun initViews() {
        statusSosContact = findViewById(R.id.statusSosContact)
        statusFavorites = findViewById(R.id.statusFavorites)
        statusPermissions = findViewById(R.id.statusPermissions)
        statusSosTest = findViewById(R.id.statusSosTest)
        statusPin = findViewById(R.id.statusPin)
        sosHoldDurationValue = findViewById(R.id.sosHoldDurationValue)
        familyPinValue = findViewById(R.id.familyPinValue)
        remotePinStatus = findViewById(R.id.remotePinStatus)
        switchRemoteConfig = findViewById(R.id.switchRemoteConfig)
        switchCaregiverLock = findViewById(R.id.switchCaregiverLock)
        switchFallDetection = findViewById(R.id.switchFallDetection)
        switchSpam = findViewById(R.id.switchSpam)
        switchNotificationReader = findViewById(R.id.switchNotificationReader)

        TouchGuard.attachSafeClick(findViewById<AppCompatButton>(R.id.backButton), this, "fam_back") {
            finish()
        }

        // Interactive checklist rows
        TouchGuard.attachSafeClick(findViewById<View>(R.id.checkRowSosContact), this, "fam_chk_sos") {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }
        TouchGuard.attachSafeClick(findViewById<View>(R.id.checkRowFavorites), this, "fam_chk_fav") {
            startActivity(Intent(this, ContactsActivity::class.java))
        }
        TouchGuard.attachSafeClick(findViewById<View>(R.id.checkRowPermissions), this, "fam_chk_perm") {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
            startActivity(intent)
        }
        TouchGuard.attachSafeClick(findViewById<View>(R.id.checkRowSosTest), this, "fam_chk_test") {
            launchSimulatedSosTest()
        }
        TouchGuard.attachSafeClick(findViewById<View>(R.id.checkRowPin), this, "fam_chk_pin") {
            showConfigureFamilyPinDialog(enableRemoteOnSave = false)
        }

        // Safe SOS Test CTA
        TouchGuard.attachSafeClick(findViewById<AppCompatButton>(R.id.btnTestSosSimulated), this, "fam_test_sos") {
            launchSimulatedSosTest()
        }

        // Inline SOS hold duration buttons (2s - 5s)
        listOf(
            2 to R.id.btnHold2s,
            3 to R.id.btnHold3s,
            4 to R.id.btnHold4s,
            5 to R.id.btnHold5s
        ).forEach { (sec, viewId) ->
            TouchGuard.attachSafeClick(findViewById<AppCompatButton>(viewId), this, "fam_hold_${sec}s") {
                SeniorPrefs.setSosHoldSeconds(this, sec)
                refreshChecklistAndSummaries()
                Toast.makeText(this, getString(R.string.sos_hold_duration_saved, sec), Toast.LENGTH_SHORT).show()
            }
        }

        // Family PIN setup
        TouchGuard.attachSafeClick(findViewById<View>(R.id.cardFamilyPin), this, "fam_pin") {
            showConfigureFamilyPinDialog(enableRemoteOnSave = false)
        }

        TouchGuard.attachSafeClick(findViewById<AppCompatButton>(R.id.btnFamilySetupWizard), this, "fam_wizard") {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }

        TouchGuard.attachSafeClick(findViewById<AppCompatButton>(R.id.btnFamilyCustomizeHome), this, "fam_customize") {
            showCustomizeHomeShortcutsDialog()
        }

        TouchGuard.attachSafeClick(remotePinStatus, this, "fam_remote_pin") {
            showConfigureFamilyPinDialog(enableRemoteOnSave = false)
        }

        TouchGuard.attachSafeClick(findViewById<AppCompatButton>(R.id.btnSystemSettings), this, "fam_sys_set") {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun launchSimulatedSosTest() {
        val intent = Intent(this, SOSActivity::class.java).apply {
            putExtra(SOSActivity.EXTRA_TEST_MODE, true)
        }
        startActivity(intent)
    }

    private fun showConfigureFamilyPinDialog(enableRemoteOnSave: Boolean) {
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
                    SeniorPrefs.setCaregiverPin(this, pin)
                    prefs.edit().putString(RemoteConfigReceiver.PREF_REMOTE_PIN, pin).apply()
                    if (enableRemoteOnSave) {
                        prefs.edit().putBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, true).apply()
                    }
                    refreshChecklistAndSummaries()
                    Toast.makeText(this, getString(R.string.remote_pin_saved), Toast.LENGTH_SHORT).show()
                } else {
                    if (enableRemoteOnSave) switchRemoteConfig.isChecked = false
                    Toast.makeText(this, getString(R.string.remote_pin_invalid), Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.sos_cancel) { _, _ ->
                if (enableRemoteOnSave) switchRemoteConfig.isChecked = false
            }
            .setOnCancelListener {
                if (enableRemoteOnSave) switchRemoteConfig.isChecked = false
            }
            .show()
    }

    private fun showCustomizeHomeShortcutsDialog() {
        val config = ConfigLoader.loadConfig(this) ?: return
        val customizableItems = config.gridLayout.pages.firstOrNull()?.items
            ?.filterNot { it.id in SeniorPrefs.PROTECTED_SHORTCUT_IDS || it.action.equals("SOS", ignoreCase = true) }
            ?: emptyList()

        if (customizableItems.isEmpty()) return

        val hidden = SeniorPrefs.getHiddenShortcuts(this).toMutableSet()
        val labels = customizableItems.map { it.label }.toTypedArray()
        val checked = BooleanArray(customizableItems.size) { idx ->
            customizableItems[idx].id !in hidden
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

    private fun setupToggles() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        switchCaregiverLock.isChecked = SeniorPrefs.isCaregiverLockEnabled(this)
        switchCaregiverLock.setOnCheckedChangeListener { _, isChecked ->
            SeniorPrefs.setCaregiverLockEnabled(this, isChecked)
            val msgRes = if (isChecked) R.string.caregiver_lock_enabled_msg else R.string.caregiver_lock_disabled_msg
            Toast.makeText(this, getString(msgRes), Toast.LENGTH_SHORT).show()
        }

        switchRemoteConfig.isChecked = prefs.getBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, false)
        switchRemoteConfig.setOnCheckedChangeListener { _, isChecked ->
            if (!isChecked) {
                prefs.edit().putBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, false).apply()
                refreshChecklistAndSummaries()
            } else {
                val existingPin = prefs.getString(RemoteConfigReceiver.PREF_REMOTE_PIN, null)
                    ?: SeniorPrefs.getCaregiverPin(this)
                if (RemoteCommandParser.isValidPin(existingPin)) {
                    prefs.edit()
                        .putString(RemoteConfigReceiver.PREF_REMOTE_PIN, existingPin)
                        .putBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, true)
                        .apply()
                    refreshChecklistAndSummaries()
                } else {
                    showConfigureFamilyPinDialog(enableRemoteOnSave = true)
                }
            }
        }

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

        switchSpam.isChecked = prefs.getBoolean("shield_enabled", false)
        switchSpam.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                requestCallScreeningRoleIfNeeded(prefs)
            } else {
                prefs.edit().putBoolean("shield_enabled", false).apply()
            }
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

    private fun refreshChecklistAndSummaries() {
        val config = ConfigLoader.loadConfig(this)
        val hasSosContact = config?.sosConfiguration?.contacts?.any { PhoneUtils.isValidPhoneNumber(it) } == true
        val hasFavorites = FavoriteContactsRepository.getFavorites(this).isNotEmpty()
        val hasCorePermissions = listOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION
        ).all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
        val sosTestDone = SeniorPrefs.isSosTestCompleted(this)
        val hasPin = RemoteCommandParser.isValidPin(SeniorPrefs.getCaregiverPin(this))

        bindChecklistStatus(statusSosContact, hasSosContact)
        bindChecklistStatus(statusFavorites, hasFavorites)
        bindChecklistStatus(statusPermissions, hasCorePermissions)
        bindChecklistStatus(statusSosTest, sosTestDone)
        bindChecklistStatus(statusPin, hasPin)

        val palette = SeniorPrefs.getPalette(this)
        val rootView = findViewById<View>(R.id.familyAreaRoot)
        rootView.setBackgroundColor(palette.backgroundColor)
        applyCardSurfaceTheme(rootView, palette)
        findViewById<TextView>(R.id.familyHeaderTitle).setTextColor(palette.primaryTextColor)
        findViewById<AppCompatButton>(R.id.backButton).apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(palette.borderColor)
            setTextColor(palette.primaryTextColor)
        }
        findViewById<AppCompatButton>(R.id.btnTestSosSimulated).apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(palette.accentButtonBg)
            setTextColor(palette.accentButtonText)
        }

        val holdSecs = SeniorPrefs.getSosHoldSeconds(this)
        sosHoldDurationValue.text = getString(R.string.sos_hold_duration_value, holdSecs)
        sosHoldDurationValue.setTextColor(palette.accentButtonBg)
        listOf(
            2 to R.id.btnHold2s,
            3 to R.id.btnHold3s,
            4 to R.id.btnHold4s,
            5 to R.id.btnHold5s
        ).forEach { (sec, viewId) ->
            val btn = findViewById<AppCompatButton>(viewId)
            val isSelected = sec == holdSecs
            btn.backgroundTintList = android.content.res.ColorStateList.valueOf(
                if (isSelected) palette.accentButtonBg else palette.borderColor
            )
            btn.setTextColor(if (isSelected) palette.accentButtonText else palette.primaryTextColor)
        }

        familyPinValue.text = getString(
            if (hasPin) R.string.family_pin_set_status else R.string.family_pin_not_set_status
        )

        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val remoteEnabled = prefs.getBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, false)
        val hasRemotePin = RemoteCommandParser.isValidPin(prefs.getString(RemoteConfigReceiver.PREF_REMOTE_PIN, null))
        remotePinStatus.text = when {
            remoteEnabled && hasRemotePin -> getString(R.string.remote_pin_configured_active)
            hasRemotePin -> getString(R.string.remote_pin_configured_inactive)
            else -> getString(R.string.remote_pin_not_set)
        }
    }

    private fun applyCardSurfaceTheme(view: View, palette: SeniorThemePalette) {
        if (view is MaterialCardView) {
            view.setCardBackgroundColor(palette.surfaceColor)
            if (view.strokeWidth > 0) {
                view.strokeColor = palette.borderColor
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyCardSurfaceTheme(view.getChildAt(i), palette)
            }
        }
    }

    private fun bindChecklistStatus(target: TextView, done: Boolean) {
        target.text = getString(if (done) R.string.family_check_done else R.string.family_check_pending)
        target.setTextColor(
            ContextCompat.getColor(
                this,
                if (done) R.color.success_green_dark else R.color.sos_red
            )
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
}
