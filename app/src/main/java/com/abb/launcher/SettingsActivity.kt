package com.abb.launcher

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
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.cardview.widget.CardView
import com.abb.launcher.features.health.FallDetectionService
import com.abb.launcher.features.remote.RemoteCommandParser
import com.abb.launcher.features.remote.RemoteConfigReceiver
import com.abb.launcher.utils.HardwareUtils

class SettingsActivity : AppCompatActivity() {

    private lateinit var backButton: CardView
    private lateinit var brightnessSeekBar: SeekBar
    private lateinit var volumeSeekBar: SeekBar
    private lateinit var wifiSwitch: SwitchCompat
    private lateinit var flashlightSwitch: SwitchCompat
    private lateinit var brightnessValue: TextView
    private lateinit var volumeValue: TextView
    private lateinit var systemSettingsButton: CardView
    private lateinit var setupWizardButton: CardView
    private lateinit var switchSpam: SwitchCompat
    private lateinit var switchNotificationReader: SwitchCompat
    private lateinit var switchFallDetection: SwitchCompat
    private lateinit var switchRemoteConfig: SwitchCompat
    private lateinit var remotePinStatus: TextView

    private var isFlashlightOn = false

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
        setupControls()
        setupExtraFeatures()
    }

    override fun onResume() {
        super.onResume()
        // Refresh brightness slider after returning from ACTION_MANAGE_WRITE_SETTINGS
        setupBrightness()
        updateRemotePinSummary()
    }

    private fun initViews() {
        backButton = findViewById(R.id.backButton)
        brightnessSeekBar = findViewById(R.id.brightnessSeekBar)
        volumeSeekBar = findViewById(R.id.volumeSeekBar)
        wifiSwitch = findViewById(R.id.wifiSwitch)
        flashlightSwitch = findViewById(R.id.flashlightSwitch)
        brightnessValue = findViewById(R.id.brightnessValue)
        volumeValue = findViewById(R.id.volumeValue)
        systemSettingsButton = findViewById(R.id.systemSettingsButton)
        setupWizardButton = findViewById(R.id.setupWizardButton)
        switchSpam = findViewById(R.id.switchSpam)
        switchNotificationReader = findViewById(R.id.switchNotificationReader)
        switchFallDetection = findViewById(R.id.switchFallDetection)
        switchRemoteConfig = findViewById(R.id.switchRemoteConfig)
        remotePinStatus = findViewById(R.id.remotePinStatus)

        backButton.setOnClickListener { finish() }

        setupWizardButton.setOnClickListener {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }

        systemSettingsButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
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

        // Caregiver Remote SMS Config (opt-in + PIN)
        switchRemoteConfig.isChecked = prefs.getBoolean(RemoteConfigReceiver.PREF_REMOTE_ENABLED, false)
        updateRemotePinSummary()
        remotePinStatus.setOnClickListener {
            showConfigureRemotePinDialog(enableOnSave = false)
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
            brightnessValue.setOnClickListener(null)

            val currentBrightness = Settings.System.getInt(
                contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                128
            )
            brightnessSeekBar.max = 255
            brightnessSeekBar.progress = currentBrightness
            brightnessValue.text = "${(currentBrightness * 100 / 255)}%"

            brightnessSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val adjustedProgress = maxOf(progress, 10)
                        Settings.System.putInt(
                            contentResolver,
                            Settings.System.SCREEN_BRIGHTNESS,
                            adjustedProgress
                        )
                        brightnessValue.text = "${(adjustedProgress * 100 / 255)}%"
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        } catch (_: Exception) {
            brightnessSeekBar.isEnabled = false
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
                volumeValue.text = getString(R.string.unavailable)
                return
            }

            volumeSeekBar.max = maxVolume
            volumeSeekBar.progress = currentVolume
            volumeValue.text = "${(currentVolume * 100 / maxVolume)}%"

            volumeSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        audioManager.setStreamVolume(
                            AudioManager.STREAM_RING,
                            progress,
                            AudioManager.FLAG_SHOW_UI
                        )
                        volumeValue.text = "${(progress * 100 / maxVolume)}%"
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        } catch (_: Exception) {
            volumeSeekBar.isEnabled = false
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
