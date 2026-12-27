package com.telafacil.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.ContactsContract
import android.text.InputType
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.telafacil.launcher.model.FavoriteContact
import com.telafacil.launcher.model.GridLayout
import com.telafacil.launcher.model.LauncherConfig
import com.telafacil.launcher.model.Page
import com.telafacil.launcher.model.SosConfiguration
import com.telafacil.launcher.model.UserProfile
import com.telafacil.launcher.model.VisualSettings
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.FontTier
import com.telafacil.launcher.utils.HomeGridPreset
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SetupWizardActivity : AppCompatActivity() {

    private var selectedSosNumber: String? = null
    private lateinit var selectedContactText: TextView
    private lateinit var btnBack: AppCompatButton
    private lateinit var btnSelectContact: AppCompatButton
    private lateinit var btnSave: AppCompatButton

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            openInAppSosContactPicker()
        } else {
            showManualSosNumberDialog()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup_wizard)

        if (com.telafacil.launcher.utils.CaregiverLockDialog.hasConfiguredPin(this) &&
            !com.telafacil.launcher.utils.CaregiverLockDialog.isWithinGracePeriod()
        ) {
            val root = findViewById<android.view.View>(android.R.id.content)
            root.visibility = android.view.View.INVISIBLE
            com.telafacil.launcher.utils.CaregiverLockDialog.runAlwaysGuarded(
                context = this,
                onDenied = { finish() }
            ) {
                root.visibility = android.view.View.VISIBLE
            }
        }

        btnBack = findViewById(R.id.btnBackWizard)
        btnSave = findViewById(R.id.btnSaveProfile)
        btnSelectContact = findViewById(R.id.btnSelectContact)
        val visionGroup = findViewById<RadioGroup>(R.id.radioGroupVision)
        val motorGroup = findViewById<RadioGroup>(R.id.radioGroupMotor)
        selectedContactText = findViewById(R.id.selectedContactText)

        val existingConfig = ConfigLoader.loadConfig(this)
        if (existingConfig != null) {
            if (existingConfig.userProfile.visionLevel.equals("low_vision", ignoreCase = true)) {
                visionGroup.check(R.id.visionBaixa)
            } else {
                visionGroup.check(R.id.visionNormal)
            }
            if (existingConfig.userProfile.dexterity.equals("tremors", ignoreCase = true)) {
                motorGroup.check(R.id.motorTremor)
            } else {
                motorGroup.check(R.id.motorNormal)
            }
            val currentContact = existingConfig.sosConfiguration.contacts
                .firstOrNull { PhoneUtils.isValidPhoneNumber(it) }
            if (currentContact != null) {
                selectedSosNumber = currentContact
                selectedContactText.text = getString(R.string.selected_prefix) + " " + currentContact
            }
        }

        val initialVisionId = visionGroup.checkedRadioButtonId
        val initialMotorId = motorGroup.checkedRadioButtonId

        TouchGuard.attachSafeClick(btnBack, this, "wizard_back") { finish() }

        TouchGuard.attachSafeClick(btnSelectContact, this, "wizard_select_contact") {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED
            ) {
                openInAppSosContactPicker()
            } else {
                requestPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }

        TouchGuard.attachSafeClick(btnSave, this, "wizard_save") {
            val isLowVision = visionGroup.checkedRadioButtonId == R.id.visionBaixa
            val hasTremor = motorGroup.checkedRadioButtonId == R.id.motorTremor

            if (motorGroup.checkedRadioButtonId != initialMotorId) {
                SeniorPrefs.setTremorGuardEnabled(this, hasTremor)
            }
            if (visionGroup.checkedRadioButtonId != initialVisionId) {
                SeniorPrefs.setFontTier(
                    this,
                    if (isLowVision) FontTier.EXTRA_LARGE else FontTier.LARGE
                )
                SeniorPrefs.setHomeGridPreset(
                    this,
                    if (isLowVision) HomeGridPreset.GRID_1X3 else HomeGridPreset.GRID_2X3
                )
            }

            val config = buildPreservedProfileConfig(isLowVision, hasTremor, existingConfig)

            if (ConfigLoader.saveConfig(this, config)) {
                Toast.makeText(this, getString(R.string.profile_applied), Toast.LENGTH_SHORT).show()
                finish()
            } else {
                Toast.makeText(this, getString(R.string.error_saving), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        findViewById<android.view.View>(R.id.wizardRoot).setBackgroundColor(palette.backgroundColor)
        findViewById<TextView>(R.id.wizardTitle).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.wizardVisionQuestion).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.wizardMotorQuestion).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.wizardSosQuestion).setTextColor(palette.primaryTextColor)
        selectedContactText.setTextColor(palette.secondaryTextColor)

        listOf(R.id.visionNormal, R.id.visionBaixa, R.id.motorNormal, R.id.motorTremor).forEach { id ->
            findViewById<RadioButton>(id).apply {
                setTextColor(palette.primaryTextColor)
                buttonTintList = ColorStateList.valueOf(palette.accentButtonBg)
            }
        }

        SeniorOptionDialog.styleSecondaryButton(btnBack, palette)
        SeniorOptionDialog.styleDestructiveButton(btnSelectContact)
        SeniorOptionDialog.stylePrimaryButton(btnSave, palette)
    }

    private fun openInAppSosContactPicker() {
        lifecycleScope.launch(Dispatchers.IO) {
            val contacts = mutableListOf<FavoriteContact>()
            val seen = mutableSetOf<String>()
            try {
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (cursor.moveToNext()) {
                        val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                        val num = if (numIdx != -1) cursor.getString(numIdx) else null
                        if (name.isNullOrBlank() || num.isNullOrBlank()) continue
                        val key = PhoneUtils.normalizeForComparison(num)
                        if (key.isEmpty() || !seen.add(key)) continue
                        contacts.add(FavoriteContact(name = name, phone = num))
                    }
                }
            } catch (_: Exception) {
                // Falls back to manual entry
            }

            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed) return@withContext
                if (contacts.isEmpty()) {
                    showManualSosNumberDialog()
                    return@withContext
                }
                SeniorOptionDialog.show(
                    context = this@SetupWizardActivity,
                    title = getString(R.string.wizard_sos_question),
                    subtitle = getString(R.string.wizard_pick_contact_subtitle),
                    options = contacts.map { contact ->
                        SeniorOptionDialog.Option(
                            title = contact.name,
                            subtitle = contact.phone,
                            iconRes = R.drawable.ic_contacts
                        ) {
                            applySelectedSosNumber(contact.phone)
                        }
                    },
                    extraButton = SeniorOptionDialog.ActionButton(
                        label = getString(R.string.wizard_enter_number_manually)
                    ) {
                        showManualSosNumberDialog()
                    }
                )
            }
        }
    }

    private fun showManualSosNumberDialog() {
        val palette = SeniorPrefs.getPalette(this)
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_PHONE
            hint = getString(R.string.wizard_sos_number_hint)
            setText(selectedSosNumber.orEmpty())
            SeniorOptionDialog.styleEditText(this, palette)
        }
        var dialogRef: androidx.appcompat.app.AlertDialog? = null
        dialogRef = SeniorOptionDialog.showCustom(
            context = this,
            title = getString(R.string.wizard_sos_question),
            subtitle = getString(R.string.configure_emergency_contact),
            contentView = input,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.save_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val number = input.text.toString().trim()
                    if (PhoneUtils.isValidPhoneNumber(number)) {
                        applySelectedSosNumber(number)
                        dialogRef?.dismiss()
                    } else {
                        Toast.makeText(this, getString(R.string.dialer_invalid_number), Toast.LENGTH_LONG).show()
                    }
                },
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.sos_cancel)
                )
            )
        )
    }

    private fun applySelectedSosNumber(number: String) {
        val cleanNumber = number.trim()
        selectedSosNumber = cleanNumber
        selectedContactText.text = getString(R.string.selected_prefix) + " " + cleanNumber
    }

    /**
     * Preserva os atalhos reais de config_default.json / user_config.json em vez de
     * sobrescrever a tela inicial com cores fora da paleta ou remover Favoritos.
     */
    private fun buildPreservedProfileConfig(
        lowVision: Boolean,
        tremor: Boolean,
        existingConfig: LauncherConfig?
    ): LauncherConfig {
        val gridPreset = SeniorPrefs.getHomeGridPreset(this)
        val columns = gridPreset.columns
        val basePages = (existingConfig?.gridLayout?.pages
            ?.takeIf { it.isNotEmpty() }
            ?: ConfigLoader.loadDefaultConfig(this)?.gridLayout?.pages
            ?: emptyList()
        ).map { page ->
            Page(
                page.items.filterNot {
                    it.id == "item_family" ||
                        it.action.equals("FAMILY_AREA", ignoreCase = true) ||
                        it.action.equals("SOS", ignoreCase = true)
                }
            )
        }

        val existingValidContacts = existingConfig?.sosConfiguration?.contacts
            ?.filter { PhoneUtils.isValidPhoneNumber(it) }
            ?: emptyList()
        val sosContacts = if (selectedSosNumber != null) {
            listOf(selectedSosNumber!!) + existingValidContacts.filterNot {
                PhoneUtils.numbersMatch(it, selectedSosNumber!!)
            }
        } else {
            existingValidContacts
        }

        val rows = gridPreset.rows
        return LauncherConfig(
            userProfile = UserProfile(
                visionLevel = if (lowVision) "low_vision" else "normal",
                dexterity = if (tremor) "tremors" else "normal",
                cognitiveLoad = "low"
            ),
            visualSettings = VisualSettings(
                themeId = SeniorPrefs.getTheme(this).id,
                fontScale = SeniorPrefs.getFontTier(this).multiplier,
                animationScale = if (tremor) 0.5f else 1.0f,
                iconRenderMode = "normal",
                highContrastColors = true
            ),
            gridLayout = GridLayout(rows = rows, columns = columns, pages = basePages),
            sosConfiguration = SosConfiguration(
                active = true,
                triggerDelay = existingConfig?.sosConfiguration?.triggerDelay ?: 5,
                contacts = sosContacts,
                messageTemplate = existingConfig?.sosConfiguration?.messageTemplate
                    ?: getString(R.string.msg_sos_default_prefix)
            )
        )
    }
}
