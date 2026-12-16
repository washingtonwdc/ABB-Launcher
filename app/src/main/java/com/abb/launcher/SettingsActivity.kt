package com.abb.launcher

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.widget.SeekBar
import androidx.appcompat.widget.SwitchCompat
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView

class SettingsActivity : AppCompatActivity() {

    private lateinit var backButton: CardView
    private lateinit var brightnessSeekBar: SeekBar
    private lateinit var volumeSeekBar: SeekBar
    private lateinit var wifiSwitch: SwitchCompat
    private lateinit var flashlightSwitch: SwitchCompat
    private lateinit var brightnessValue: TextView
    private lateinit var volumeValue: TextView
    private lateinit var systemSettingsButton: CardView
    private lateinit var switchSpam: SwitchCompat
    private lateinit var switchNotificationReader: SwitchCompat

    private var isFlashlightOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        initViews()
        setupControls()
        setupExtraFeatures()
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
        switchSpam = findViewById(R.id.switchSpam)
        switchNotificationReader = findViewById(R.id.switchNotificationReader)

        backButton.setOnClickListener {
            finish()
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

        // Spam Shield
        switchSpam.isChecked = prefs.getBoolean("shield_enabled", false)
        switchSpam.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("shield_enabled", isChecked).apply()
            if (isChecked) {
                // Request role (API 29+) or warn user
                Toast.makeText(this, "Bloqueador ativado. Permissão de chamadas pode ser necessária.", Toast.LENGTH_LONG).show()
                // Ideal: RoleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            }
        }

        // Notification Reader
        switchNotificationReader.isChecked = prefs.getBoolean("notification_reader_enabled", false)
        switchNotificationReader.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("notification_reader_enabled", isChecked).apply()
            if (isChecked) {
                // Check permission
                if (!isNotificationServiceEnabled()) {
                     Toast.makeText(this, "Ative o ABB Launcher nas configurações", Toast.LENGTH_LONG).show()
                     startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                }
            }
        }
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val pkgName = packageName
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat != null && flat.contains(pkgName)
    }

    private fun setupBrightness() {
        try {
            // Verifica permissão para alterar brilho
            if (!Settings.System.canWrite(this)) {
                brightnessSeekBar.isEnabled = false
                brightnessValue.text = getString(R.string.tap_to_allow)
                brightnessValue.setOnClickListener {
                    try {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            android.net.Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    } catch (e: Exception) {
                        Toast.makeText(this, "Não foi possível abrir permissões", Toast.LENGTH_SHORT).show()
                    }
                }
                return
            }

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
                        val adjustedProgress = maxOf(progress, 10) // Mínimo 10 para não ficar escuro demais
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
        } catch (e: Exception) {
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
        } catch (e: Exception) {
            volumeSeekBar.isEnabled = false
            volumeValue.text = getString(R.string.unavailable)
        }
    }

    private fun setupWifi() {
        wifiSwitch.setOnCheckedChangeListener { _, _ ->
            // Android 10+ não permite ligar/desligar WiFi programaticamente
            // Abre as configurações de WiFi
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
            val cameraId = cameraManager.cameraIdList.firstOrNull()
            if (cameraId == null) {
                Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
                flashlightSwitch.isChecked = false
                return
            }
            cameraManager.setTorchMode(cameraId, turnOn)
            isFlashlightOn = turnOn
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
            flashlightSwitch.isChecked = false
        }
    }

    override fun onPause() {
        super.onPause()
        // Desliga a lanterna ao sair
        if (isFlashlightOn) {
            toggleFlashlight(false)
            flashlightSwitch.isChecked = false
        }
    }
}
