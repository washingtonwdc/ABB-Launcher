package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.abb.launcher.model.*
import com.abb.launcher.utils.ConfigLoader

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
            Toast.makeText(this, "Permissão negada. Não será possível obter o número.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup_wizard)

        val btnSave = findViewById<AppCompatButton>(R.id.btnSaveProfile)
        val btnSelectContact = findViewById<AppCompatButton>(R.id.btnSelectContact)
        val visionGroup = findViewById<RadioGroup>(R.id.radioGroupVision)
        val motorGroup = findViewById<RadioGroup>(R.id.radioGroupMotor)
        selectedContactText = findViewById(R.id.selectedContactText)

        btnSelectContact.setOnClickListener {
            checkPermissionAndPickContact()
        }

        btnSave.setOnClickListener {
            val isLowVision = visionGroup.checkedRadioButtonId == R.id.visionBaixa
            val hasTremor = motorGroup.checkedRadioButtonId == R.id.motorTremor

            val config = generateAiConfig(isLowVision, hasTremor)
            
            if (ConfigLoader.saveConfig(this, config)) {
                Toast.makeText(this, "Perfil IA Aplicado!", Toast.LENGTH_SHORT).show()
                val intent = Intent(this, MainActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
            } else {
                Toast.makeText(this, "Erro ao salvar", Toast.LENGTH_SHORT).show()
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
        // Tenta pegar o número do contato selecionado
        var number: String? = null
        val cursor = contentResolver.query(contactUri, null, null, null, null)
        
        try {
            if (cursor != null && cursor.moveToFirst()) {
                 // Tenta coluna NUMBER direta (se for pick phone)
                 val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                 if (numberIndex != -1) {
                     number = cursor.getString(numberIndex)
                 } else {
                     // Tenta via ID (se for pick contact genérico)
                     val idIndex = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                     if (idIndex != -1) {
                         val id = cursor.getString(idIndex)
                         number = getPhoneNumberById(id)
                     }
                 }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            cursor?.close()
        }

        if (number != null) {
            selectedSosNumber = number
            selectedContactText.text = "Selecionado: $number"
        } else {
            Toast.makeText(this, "Número não encontrado para este contato", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun getPhoneNumberById(id: String): String? {
        var number: String? = null
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            null,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
            arrayOf(id),
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (idx != -1) number = it.getString(idx)
            }
        }
        return number
    }

    private fun generateAiConfig(lowVision: Boolean, tremor: Boolean): LauncherConfig {
        val columns = if (lowVision) 1 else 2
        val items = mutableListOf<GridItem>()
        
        // Determina contatos SOS
        val sosContacts = if (selectedSosNumber != null) listOf(selectedSosNumber!!) else listOf("123456")

        if (columns == 1) {
             items.add(GridItem("phone", ItemType.SHORTCUT, "TELEFONE", "ic_phone", null, "DIALER", 1, 1, "#2E7D32"))
             items.add(GridItem("sos", ItemType.SHORTCUT, "SOS", "ic_sos", null, "SOS", 1, 1, "#D32F2F"))
             items.add(GridItem("sms", ItemType.SHORTCUT, "MENSAGENS", "ic_message", null, "SMS", 1, 1, "#FFA000"))
             items.add(GridItem("apps", ItemType.SHORTCUT, "APPS", "ic_apps", null, "ALL_APPS", 1, 1, "#424242"))
             items.add(GridItem("setup", ItemType.SHORTCUT, "CONFIGURAR", "ic_settings", null, "SETUP", 1, 1, "#607D8B"))
        } else {
             items.add(GridItem("phone", ItemType.SHORTCUT, "Telefone", "ic_phone", null, "DIALER", 1, 1, "#2E7D32"))
             items.add(GridItem("whatsapp", ItemType.APP, "WhatsApp", null, "com.whatsapp", null, 1, 1, "#25D366"))
             items.add(GridItem("sms", ItemType.SHORTCUT, "Mensagens", "ic_message", null, "SMS", 1, 1, "#FFA000"))
             items.add(GridItem("apps", ItemType.SHORTCUT, "Apps", "ic_apps", null, "ALL_APPS", 1, 1, "#424242"))
             items.add(GridItem("sos", ItemType.SHORTCUT, "SOS", "ic_sos", null, "SOS", 1, 2, "#D32F2F"))
             items.add(GridItem("setup", ItemType.SHORTCUT, "Configurar", "ic_settings", null, "SETUP", 1, 2, "#607D8B"))
        }

        return LauncherConfig(
            userProfile = UserProfile(if (lowVision) "low" else "normal", if (tremor) "low" else "normal", "low"),
            visualSettings = VisualSettings("dark", if (lowVision) 2.0f else 1.2f, 1.0f, "normal"),
            gridLayout = GridLayout(4, columns, listOf(Page(items))),
            sosConfiguration = SosConfiguration(true, 5, sosContacts, "Preciso de ajuda!")
        )
    }
}
