package com.abb.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Vibrator
import android.os.VibratorManager
import android.telephony.SmsManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class SOSActivity : AppCompatActivity() {

    private lateinit var sosButton: CardView
    private lateinit var cancelButton: CardView
    private lateinit var configureButton: CardView
    private lateinit var contactName: TextView
    private lateinit var instructionText: TextView

    private val PREFS_NAME = "abb_sos_prefs"
    private val KEY_EMERGENCY_NUMBER = "emergency_number"
    private val KEY_EMERGENCY_NAME = "emergency_name"

    // Novo ActivityResultLauncher para substituir startActivityForResult deprecado
    private val pickContactLauncher = registerForActivityResult(
        ActivityResultContracts.PickContact()
    ) { contactUri ->
        if (contactUri != null) {
            handleContactPicked(contactUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sos)

        initViews()
        loadEmergencyContact()
        setupButtons()
    }

    private fun initViews() {
        sosButton = findViewById(R.id.sosCallButton)
        cancelButton = findViewById(R.id.cancelButton)
        configureButton = findViewById(R.id.configureButton)
        contactName = findViewById(R.id.emergencyContactName)
        instructionText = findViewById(R.id.instructionText)
    }

    private fun loadEmergencyContact() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_EMERGENCY_NAME, null)
        val number = prefs.getString(KEY_EMERGENCY_NUMBER, null)

        if (name != null && number != null) {
            contactName.text = name
            instructionText.text = "Toque no botão vermelho para ligar"
        } else {
            contactName.text = "Nenhum contato configurado"
            instructionText.text = "Configure um contato de emergência"
        }
    }

    private fun setupButtons() {
        sosButton.setOnClickListener {
            triggerSOS()
        }

        cancelButton.setOnClickListener {
            finish()
        }

        configureButton.setOnClickListener {
            showConfigureDialog()
        }
    }

    private fun triggerSOS() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val number = prefs.getString(KEY_EMERGENCY_NUMBER, null)

        if (number == null) {
            Toast.makeText(this, "Configure um contato de emergência primeiro!", Toast.LENGTH_LONG).show()
            showConfigureDialog()
            return
        }

        // Vibra para feedback
        vibrate()

        // Faz a ligação
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) 
            == PackageManager.PERMISSION_GRANTED) {
            
            // Tenta enviar SMS com localização
            sendLocationSMS(number)
            
            // Faz a ligação
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
            startActivity(intent)
            finish()
            
        } else {
            // Se não tem permissão, abre o discador
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
            startActivity(intent)
        }
    }

    private fun vibrate() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                val vibrator = vibratorManager.defaultVibrator
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(500, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                vibrator.vibrate(500)
            }
        } catch (e: Exception) {
            // Ignora se não conseguir vibrar
        }
    }

    private fun sendLocationSMS(number: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) 
            != PackageManager.PERMISSION_GRANTED) {
            return
        }
        
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) 
            != PackageManager.PERMISSION_GRANTED) {
            return
        }

        try {
            val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val location: Location? = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

            val message = if (location != null) {
                "🆘 EMERGÊNCIA! Preciso de ajuda!\n" +
                "📍 Minha localização:\n" +
                "https://maps.google.com/?q=${location.latitude},${location.longitude}"
            } else {
                "🆘 EMERGÊNCIA! Preciso de ajuda! (Localização não disponível)"
            }

            // Usando a nova API para SmsManager (Android 12+)
            val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager.sendTextMessage(number, null, message, null, null)
            
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun showConfigureDialog() {
        // Abre os contatos para selecionar (usando nova API)
        val intent = Intent(Intent.ACTION_PICK).apply {
            type = android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
        }
        pickContactLauncher.launch(intent.data)
    }

    private fun handleContactPicked(contactUri: android.net.Uri) {
        val cursor = contentResolver.query(
            contactUri,
            arrayOf(
                android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null, null
        )

        cursor?.use {
            if (it.moveToFirst()) {
                val nameIndex = it.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = it.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                
                val name = if (nameIndex >= 0) it.getString(nameIndex) else null
                val number = if (numberIndex >= 0) it.getString(numberIndex) else null

                if (name != null && number != null) {
                    // Salva o contato
                    val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit()
                        .putString(KEY_EMERGENCY_NAME, name)
                        .putString(KEY_EMERGENCY_NUMBER, number)
                        .apply()

                    // Atualiza a UI
                    contactName.text = name
                    instructionText.text = "Toque no botão vermelho para ligar"
                    
                    Toast.makeText(this, "Contato de emergência salvo!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
