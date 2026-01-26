package com.abb.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.telephony.SmsManager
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
        setContentView(R.layout.activity_sos)

        initViews()
        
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
            statusTitle.text = "SEM CONTATOS"
            countdownText.text = "!"
            cancelButton.text = "VOLTAR"
            cancelButton.setOnClickListener { finish() }
            locationStatus.text = "Configure contatos no arquivo JSON"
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
        // 5 segundos
        countDownTimer = object : CountDownTimer(5000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                countdownText.text = (millisUntilFinished / 1000 + 1).toString()
                // Feedback sonoro/vibração aqui (TODO)
            }

            override fun onFinish() {
                countdownText.text = "SOS"
                triggerEmergencyActions(contacts)
            }
        }.start()
    }

    private fun triggerEmergencyActions(contacts: List<String>) {
        if (isEmergencyTriggered) return
        isEmergencyTriggered = true
        
        statusTitle.text = "ENVIANDO..."
        cancelButton.text = "ENCERRAR"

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
            sendSmsToAll(contacts, "PEDIDO DE AJUDA! (Sem localização)")
            return
        }

        locationStatus.text = "Obtendo GPS..."
        
        // Tenta última localização conhecida (Rápido)
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                sendSmsToAll(contacts, createMessage(location))
                locationStatus.text = "Localização enviada (Cache)"
            } else {
                // Se null, tenta request location (Demorado)
                requestFreshLocation(contacts)
            }
        }.addOnFailureListener {
            sendSmsToAll(contacts, "PEDIDO DE AJUDA! (Erro GPS)")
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
                    locationStatus.text = "Localização enviada (GPS Preciso)"
                }
            }
        }
        
        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, null)
    }

    private fun createMessage(location: Location): String {
        return "SOS! Preciso de ajuda. Estou aqui: https://maps.google.com/?q=${location.latitude},${location.longitude}"
    }

    private fun sendSmsToAll(contacts: List<String>, message: String) {
        if (!hasSmsPermission()) {
            Toast.makeText(this, "Sem permissão de SMS", Toast.LENGTH_LONG).show()
            return
        }
        
        val smsManager = SmsManager.getDefault()
        for (phone in contacts) {
            try {
                smsManager.sendTextMessage(phone, null, message, null, null)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        Toast.makeText(this, "SMS de Emergência Enviado!", Toast.LENGTH_LONG).show()
    }

    private fun makeEmergencyCall(number: String) {
        if (!hasCallPermission()) return

        // Ativar Viva Voz
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_IN_CALL
        audioManager.isSpeakerphoneOn = true

        val intent = Intent(Intent.ACTION_CALL)
        intent.data = Uri.parse("tel:$number")
        startActivity(intent)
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
