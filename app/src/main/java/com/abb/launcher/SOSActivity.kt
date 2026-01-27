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
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import com.abb.launcher.utils.ConfigLoader
import com.google.android.gms.location.*

class SOSActivity : AppCompatActivity() {

    private lateinit var statusTitle: TextView
    private lateinit var countdownText: TextView
    private lateinit var cancelButton: AppCompatButton
    private lateinit var locationStatus: TextView
    
    private var countDownTimer: CountDownTimer? = null
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var isEmergencyTriggered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Manter a tela ligada durante a emergência
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_sos)

        initViews()

        if (intent.getBooleanExtra("AUTO_SOS", false)) {
            statusTitle.text = "⚠️ QUEDA DETECTADA! ⚠️"
            // Opcional: Vibração imediata para chamar atenção
        }
        
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        val config = ConfigLoader.loadConfig(this)
        val sosConfig = config?.sosConfiguration
        val contacts = sosConfig?.contacts ?: emptyList()

        // Permitir configurar se lista vazia (mock: adiciona um dummy se vazio no json só pra teste, 
        // ou avisa que precisa configurar)
        // Para este MVP vamos assumir que o usuário deve configurar.
        // Se clicar no botão oculto de config, abre sms activity para adicionar? 
        // Vamos focar no fluxo principal.
        
        if (contacts.isEmpty()) {
            statusTitle.text = getString(R.string.msg_no_contacts_config)
            countdownText.text = "!"
            cancelButton.text = getString(R.string.sos_cancel) // Usando string existente, se tiver, ou "VOLTAR" se criar nova. Mas "sos_cancel" é "Cancelar". Talvez "VOLTAR" seja melhor.
            // Vou usar hardcoded "VOLTAR" se não tiver string, mas como estou padronizando...
            // "sos_cancel" é "Cancelar". Aqui seria "VOLTAR".
            // Vou manter o texto "VOLTAR" hardcoded por hora ou criar string se for muito pedante.
            // Melhor: criar string genérica "back_button" se não tiver. Já tem "back_button" no strings.xml
            cancelButton.text = getString(R.string.back_button).uppercase() 
            cancelButton.setOnClickListener { finish() }
            locationStatus.text = getString(R.string.msg_config_json)
            return
        }

        startEmergencyCountdown(contacts)
    }

    private fun initViews() {
        statusTitle = findViewById(R.id.statusTitle)
        countdownText = findViewById(R.id.countdownText)
        cancelButton = findViewById(R.id.cancelButton)
        locationStatus = findViewById(R.id.locationStatus)
        
        cancelButton.setOnClickListener {
            cancelEmergency()
        }
    }

    private fun cancelEmergency() {
        countDownTimer?.cancel()
        isEmergencyTriggered = false
        finish()
    }

    private fun startEmergencyCountdown(contacts: List<String>) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        
        val toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)

        // 5 segundos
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
                toneGenerator.startTone(ToneGenerator.TONE_CDMA_PIP, 150)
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
                toneGenerator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 500)
                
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
            Toast.makeText(this, getString(R.string.msg_sms_sent), Toast.LENGTH_LONG).show()
        }
    }

    private fun makeEmergencyCall(number: String) {
        if (!hasCallPermission()) return

        // Delay para garantir que o SMS foi enfileirado antes de mudar o foco para o discador
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            try {
                // Ativar Viva Voz
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.mode = AudioManager.MODE_IN_CALL
                audioManager.isSpeakerphoneOn = true
    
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
