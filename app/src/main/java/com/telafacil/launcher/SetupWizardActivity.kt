package com.telafacil.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.View
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import com.telafacil.launcher.model.GridItem
import com.telafacil.launcher.model.GridLayout
import com.telafacil.launcher.model.ItemType
import com.telafacil.launcher.model.LauncherConfig
import com.telafacil.launcher.model.Page
import com.telafacil.launcher.model.SosConfiguration
import com.telafacil.launcher.model.UserProfile
import com.telafacil.launcher.model.VisualSettings
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.PhoneUtils

class SetupWizardActivity : AppCompatActivity() {

    private var selectedSosNumber: String? = null
    private lateinit var selectedContactText: TextView

    private val pickContactLauncher = registerForActivityResult(ActivityResultContracts.PickContact()) { uri: Uri? ->
        if (uri != null) {
            resolveContactNumber(uri)
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            pickContactLauncher.launch(null)
        } else {
            Toast.makeText(this, getString(R.string.permission_denied_number), Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup_wizard)

        val btnBack = findViewById<View>(R.id.btnBackWizard)
        val btnSave = findViewById<AppCompatButton>(R.id.btnSaveProfile)
        val btnSelectContact = findViewById<AppCompatButton>(R.id.btnSelectContact)
        val visionGroup = findViewById<RadioGroup>(R.id.radioGroupVision)
        val motorGroup = findViewById<RadioGroup>(R.id.radioGroupMotor)
        selectedContactText = findViewById(R.id.selectedContactText)

        // Pre-populate current settings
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
                selectedContactText.text = "${getString(R.string.selected_prefix)}$currentContact"
            }
        }

        btnBack.setOnClickListener { finish() }

        btnSelectContact.setOnClickListener {
            checkPermissionAndPickContact()
        }

        btnSave.setOnClickListener {
            val isLowVision = visionGroup.checkedRadioButtonId == R.id.visionBaixa
            val hasTremor = motorGroup.checkedRadioButtonId == R.id.motorTremor

            com.telafacil.launcher.utils.SeniorPrefs.setTremorGuardEnabled(this, hasTremor)
            com.telafacil.launcher.utils.SeniorPrefs.setFontTier(
                this,
                if (isLowVision) com.telafacil.launcher.utils.FontTier.EXTRA_LARGE else com.telafacil.launcher.utils.FontTier.LARGE
            )

            val config = generateAiConfig(isLowVision, hasTremor, existingConfig)

            if (ConfigLoader.saveConfig(this, config)) {
                Toast.makeText(this, getString(R.string.profile_applied), Toast.LENGTH_SHORT).show()
                val intent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
            } else {
                Toast.makeText(this, getString(R.string.error_saving), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun checkPermissionAndPickContact() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            pickContactLauncher.launch(null)
        } else {
            requestPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    private fun resolveContactNumber(contactUri: Uri) {
        var number: String? = null
        try {
            contentResolver.query(contactUri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    if (numberIndex != -1) {
                        number = cursor.getString(numberIndex)
                    } else {
                        val idIndex = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                        if (idIndex != -1) {
                            val id = cursor.getString(idIndex)
                            number = getPhoneNumberById(id)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val cleanNumber = number?.trim()
        if (cleanNumber != null && PhoneUtils.isValidPhoneNumber(cleanNumber)) {
            selectedSosNumber = cleanNumber
            selectedContactText.text = "${getString(R.string.selected_prefix)}$cleanNumber"
        } else {
            Toast.makeText(this, getString(R.string.error_number_not_found), Toast.LENGTH_LONG).show()
        }
    }

    private fun getPhoneNumberById(id: String): String? {
        return try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(id),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun generateAiConfig(
        lowVision: Boolean,
        tremor: Boolean,
        existingConfig: LauncherConfig?
    ): LauncherConfig {
        val columns = if (lowVision) 1 else 2
        val sosSpan = if (columns == 1) 1 else 2
        val items = mutableListOf<GridItem>()

        // Preserve valid existing secondary SOS contacts when updating the primary contact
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

        // Both profiles retain all essential shortcuts including SETUP, SMS, MEDICINE, and MAGNIFIER
        items.add(GridItem("item_phone", ItemType.SHORTCUT, getString(R.string.phone), "ic_phone", null, "DIALER", 1, 1, "#166534"))
        items.add(GridItem("item_whatsapp", ItemType.APP, getString(R.string.whatsapp), null, "com.whatsapp", null, 1, 1, "#15803D"))
        items.add(GridItem("item_sms", ItemType.SHORTCUT, getString(R.string.messages), "ic_message", null, "SMS", 1, 1, "#B45309"))
        items.add(GridItem("item_all_apps", ItemType.SHORTCUT, getString(R.string.apps_label), "ic_apps", null, "ALL_APPS", 1, 1, "#334155"))
        items.add(GridItem("item_sos", ItemType.SHORTCUT, getString(R.string.sos_label), "ic_sos", null, "SOS", 1, sosSpan, "#B91C1C"))
        items.add(GridItem("item_medicine", ItemType.SHORTCUT, getString(R.string.medicine_label), "ic_pill", null, "MEDICINE", 1, 1, "#0E7490"))
        items.add(GridItem("item_flashlight", ItemType.SHORTCUT, getString(R.string.flashlight), "ic_flashlight", null, "FLASHLIGHT", 1, 1, "#CA8A04"))
        items.add(GridItem("item_magnifier", ItemType.SHORTCUT, getString(R.string.magnifier_label), "ic_search", null, "MAGNIFIER", 1, 1, "#6D28D9"))
        items.add(GridItem("item_camera", ItemType.SHORTCUT, getString(R.string.camera), "ic_camera", null, "CAMERA", 1, 1, "#334155"))
        items.add(GridItem("item_gallery", ItemType.SHORTCUT, getString(R.string.gallery), "ic_gallery", null, "GALLERY", 1, 1, "#C2410C"))
        items.add(GridItem("item_setup", ItemType.SHORTCUT, getString(R.string.setup_label), "ic_settings", null, "SETUP", 1, 1, "#475569"))

        return LauncherConfig(
            userProfile = UserProfile(
                visionLevel = if (lowVision) "low_vision" else "normal",
                dexterity = if (tremor) "tremors" else "normal",
                cognitiveLoad = "low"
            ),
            visualSettings = VisualSettings(
                themeId = "high_contrast",
                fontScale = if (lowVision) 1.5f else 1.15f,
                animationScale = if (tremor) 0.5f else 1.0f,
                iconRenderMode = "normal",
                highContrastColors = true
            ),
            gridLayout = GridLayout(rows = 6, columns = columns, pages = listOf(Page(items))),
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
