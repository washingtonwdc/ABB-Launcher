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

    private var isFlashlightOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        initViews()
        setupControls()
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

    private fun setupBrightness() {
        try {
            // Verifica permissão para alterar brilho
            if (!Settings.System.canWrite(this)) {
                brightnessSeekBar.isEnabled = false
                brightnessValue.text = "Toque para permitir"
                brightnessSeekBar.setOnClickListener {
                    val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                    startActivity(intent)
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
            brightnessValue.text = "Indisponível"
        }
    }

    private fun setupVolume() {
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_RING)
            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_RING)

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
            volumeValue.text = "Indisponível"
        }
    }

    private fun setupWifi() {
        wifiSwitch.setOnCheckedChangeListener { _, isChecked ->
            // Android 10+ não permite ligar/desligar WiFi programaticamente
            // Abre as configurações de WiFi
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            Toast.makeText(this, "Use as configurações do sistema para alterar o Wi-Fi", Toast.LENGTH_SHORT).show()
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
            val cameraId = cameraManager.cameraIdList[0]
            cameraManager.setTorchMode(cameraId, turnOn)
            isFlashlightOn = turnOn
        } catch (e: Exception) {
            Toast.makeText(this, "Não foi possível usar a lanterna", Toast.LENGTH_SHORT).show()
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
