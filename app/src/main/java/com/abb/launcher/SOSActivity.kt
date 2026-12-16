package com.abb.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telephony.SmsManager
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.app.ActivityCompat
import com.abb.launcher.utils.ConfigLoader
import com.google.android.gms.location.*

class SOSActivity : AppCompatActivity() {

    // Views Containers
    private lateinit var sosMenuContainer: ConstraintLayout
    private lateinit var sosActiveContainer: LinearLayout

    // Menu Views
    private lateinit var btnBack: LinearLayout
    private lateinit var btnSosCall: FrameLayout
    private lateinit var btnNotifyFamily: LinearLayout
    private lateinit var btnShareLocation: LinearLayout
    private lateinit var textBatteryLevel: TextView

    // Active Views
    private lateinit var statusTitle: TextView
    private lateinit var countdownText: TextView
    private lateinit var cancelButton: AppCompatButton
    private lateinit var locationStatus: TextView
    private lateinit var titleEmergency: TextView
    private lateinit var subtitleEmergency: TextView
    private lateinit var textSosMainLabel: TextView
    private lateinit var textNotifyFamily: TextView
    private lateinit var textShareLocation: TextView
    
    private lateinit var audioManager: AudioManager
    private var countDownTimer: CountDownTimer? = null
    private var toneGenerator: ToneGenerator? = null
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var isEmergencyTriggered = false
    private var contacts: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Manter a tela ligada durante a emergência
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_sos)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        
        val config = ConfigLoader.loadConfig(this)
        val sosConfig = config?.sosConfiguration
        contacts = sosConfig?.contacts ?: emptyList()

        initViews()
        applyAccessibilityScale(config)
        updateBatteryLevel()

        val isAutoSos = intent.getBooleanExtra("AUTO_SOS", false)

        if (contacts.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_no_contacts_config), Toast.LENGTH_LONG).show()
        }

        if (isAutoSos) {
            showActiveState()
            statusTitle.text = getString(R.string.fall_detected_title)
            startEmergencyCountdown()
        } else {
            showMenuState()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        countDownTimer?.cancel()
        toneGenerator?.release()
        toneGenerator = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        }
    }

    private fun initViews() {
        // Containers
        sosMenuContainer = findViewById(R.id.sosMenuContainer)
        sosActiveContainer = findViewById(R.id.sosActiveContainer)

        // Menu
        btnBack = findViewById(R.id.btnBack)
        btnSosCall = findViewById(R.id.btnSosCall)
        btnNotifyFamily = findViewById(R.id.btnNotifyFamily)
        btnShareLocation = findViewById(R.id.btnShareLocation)
        textBatteryLevel = findViewById(R.id.textBatteryLevel)

        // Active
        statusTitle = findViewById(R.id.statusTitle)
        countdownText = findViewById(R.id.countdownText)
        cancelButton = findViewById(R.id.cancelButton)
        locationStatus = findViewById(R.id.locationStatus)
        titleEmergency = findViewById(R.id.titleEmergency)
        subtitleEmergency = findViewById(R.id.subtitleEmergency)
        textSosMainLabel = findViewById(R.id.textSosMainLabel)
        textNotifyFamily = findViewById(R.id.textNotifyFamily)
        textShareLocation = findViewById(R.id.textShareLocation)
        
        // Listeners
        btnBack.setOnClickListener { finish() }
        
        btnSosCall.setOnClickListener {
            if (contacts.isEmpty()) {
                Toast.makeText(this, getString(R.string.msg_no_contacts_config), Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            showActiveState()
            statusTitle.text = "ENVIANDO SOCORRO"
            startEmergencyCountdown()
        }

        btnNotifyFamily.setOnClickListener {
            if (contacts.isEmpty()) {
                Toast.makeText(this, getString(R.string.msg_no_contacts_config), Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            Toast.makeText(this, "Enviando alertas para a família...", Toast.LENGTH_SHORT).show()
            getLocationAndSendSms(contacts)
        }

        btnShareLocation.setOnClickListener {
             if (contacts.isEmpty()) {
                Toast.makeText(this, getString(R.string.msg_no_contacts_config), Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            Toast.makeText(this, "Compartilhando localização...", Toast.LENGTH_SHORT).show()
            getLocationAndSendSms(contacts)
        }

        cancelButton.setOnClickListener {
            cancelEmergency()
        }
    }

    private fun applyAccessibilityScale(config: com.abb.launcher.model.LauncherConfig?) {
        val fontScale = config?.visualSettings?.fontScale ?: 1.0f
        val safeScale = fontScale.coerceIn(1.0f, 1.6f)

        fun TextView.scaleFrom(baseSp: Float) {
            this.textSize = baseSp * safeScale
        }

        // Menu principal
        titleEmergency.scaleFrom(40f)
        subtitleEmergency.scaleFrom(16f)
        textSosMainLabel.scaleFrom(24f)
        textNotifyFamily.scaleFrom(20f)
        textShareLocation.scaleFrom(20f)
        textBatteryLevel.scaleFrom(18f)

        // Tela ativa de SOS
        statusTitle.scaleFrom(32f)
        countdownText.scaleFrom(72f) // reduz um pouco para evitar estouro em telas pequenas
        cancelButton.textSize = 32f * safeScale
        locationStatus.scaleFrom(18f)
    }

    private fun updateBatteryLevel() {
        val batteryManager = getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        val level = batteryManager.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        textBatteryLevel.text = "$level%"
    }

    private fun showMenuState() {
        sosMenuContainer.visibility = View.VISIBLE
        sosActiveContainer.visibility = View.GONE
    }

    private fun showActiveState() {
        sosMenuContainer.visibility = View.GONE
        sosActiveContainer.visibility = View.VISIBLE
    }

    private fun cancelEmergency() {
        countDownTimer?.cancel()
        isEmergencyTriggered = false
        // Return to menu instead of finishing
        showMenuState()
        // Reset texts
        countdownText.text = "5"
        statusTitle.text = "ENVIANDO SOCORRO"
        locationStatus.text = "Buscando Localização..."
        cancelButton.text = "CANCELAR"
    }

    private fun startEmergencyCountdown() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        
        toneGenerator?.release()
        toneGenerator = try {
            ToneGenerator(AudioManager.STREAM_ALARM, 100)
        } catch (e: Exception) {
            null
        }

        // 5 segundos
        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(5000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                countdownText.text = (millisUntilFinished / 1000 + 1).toString()
                
                // Feedback Haptico (Vibração)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(200)
                }

                // Feedback Sonoro (Beep)
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_PIP, 150)
            }

            override fun onFinish() {
                countdownText.text = "SOS"
                // Vibrate long on finish
                 if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(1000, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(1000)
                }
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 500)
                
                triggerEmergencyActions(contacts)
            }
        }.start()
    }

    private fun triggerEmergencyActions(contacts: List<String>) {
        if (isEmergencyTriggered) return
        isEmergencyTriggered = true
        
        statusTitle.text = getString(R.string.msg_sending_sos)
        cancelButton.text = getString(R.string.sos_end)

        // 1. Obter Localização e Enviar SMS
        getLocationAndSendSms(contacts)

        // 2. Fazer Chamada (para o primeiro contato)
        if (contacts.isNotEmpty()) {
            makeEmergencyCall(contacts[0])
        }
    }

    @SuppressLint("MissingPermission")
    private fun getLocationAndSendSms(contacts: List<String>) {
        if (!hasLocationPermission()) {
            sendSmsToAll(contacts, getString(R.string.status_sos_no_location))
            return
        }

        locationStatus.text = getString(R.string.status_gps_fetching)
        
        // Tenta última localização conhecida (Rápido)
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                sendSmsToAll(contacts, createMessage(location))
                locationStatus.text = getString(R.string.status_gps_sent_cache)
            } else {
                // Se null, tenta request location (Demorado)
                requestFreshLocation(contacts)
            }
        }.addOnFailureListener {
            sendSmsToAll(contacts, getString(R.string.status_sos_gps_error))
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestFreshLocation(contacts: List<String>) {
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10000)
            .setWaitForAccurateLocation(true)
            .setMaxUpdates(1)
            .build()
            
        val locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation
                if (location != null) {
                    sendSmsToAll(contacts, createMessage(location))
                    locationStatus.text = getString(R.string.status_gps_sent_fresh)
                }
                fusedLocationClient.removeLocationUpdates(this)
            }
        }
        
        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, null)
    }

    private fun createMessage(location: Location): String {
        return "${getString(R.string.msg_sos_link)}${location.latitude},${location.longitude}"
    }

    private fun sendSmsToAll(contacts: List<String>, message: String) {
        if (!hasSmsPermission()) {
            Toast.makeText(this, getString(R.string.permission_sms), Toast.LENGTH_LONG).show()
            return
        }
        
        val smsManager = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        var sentCount = 0
        for (phone in contacts) {
            try {
                smsManager.sendTextMessage(phone, null, message, null, null)
                sentCount++
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        
        if (sentCount > 0) {
            // Only show toast if we are not in the active emergency state (avoid clutter)
            if (sosMenuContainer.visibility == View.VISIBLE) {
                 Toast.makeText(this, getString(R.string.msg_sms_sent), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun makeEmergencyCall(number: String) {
        if (!hasCallPermission()) return

        // Delay para garantir que o SMS foi enfileirado antes de mudar o foco para o discador
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            try {
                // Ativar Viva Voz
                audioManager.mode = AudioManager.MODE_IN_CALL
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val devices = audioManager.availableCommunicationDevices
                    val speakerDevice = devices.find { it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speakerDevice != null) {
                        audioManager.setCommunicationDevice(speakerDevice)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = true
                }
    
                val intent = Intent(Intent.ACTION_CALL)
                intent.data = Uri.parse("tel:$number")
                startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this, getString(R.string.error_call_failed), Toast.LENGTH_SHORT).show()
            }
        }, 1500)
    }

    private fun hasLocationPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    
    private fun hasSmsPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
    }
    
    private fun hasCallPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    }
}