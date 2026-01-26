package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.telephony.SmsManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class SmsActivity : AppCompatActivity() {

    private lateinit var recipientInput: EditText
    private lateinit var messageInput: EditText
    private lateinit var pickContactButton: ImageButton
    private lateinit var sendButton: AppCompatButton

    private val pickContactLauncher = registerForActivityResult(ActivityResultContracts.PickContact()) { uri: Uri? ->
        if (uri != null) {
            loadContactNumber(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sms)

        initViews()
        setupActions()
    }

    private fun initViews() {
        recipientInput = findViewById(R.id.recipientInput)
        messageInput = findViewById(R.id.messageInput)
        pickContactButton = findViewById(R.id.pickContactButton)
        sendButton = findViewById(R.id.sendButton)
    }

    private fun setupActions() {
        pickContactButton.setOnClickListener {
            // Abre seletor de contatos
            pickContactLauncher.launch(null)
        }

        sendButton.setOnClickListener {
            val destination = recipientInput.text.toString()
            val message = messageInput.text.toString()

            if (destination.isEmpty()) {
                Toast.makeText(this, "Informe o destinatário", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (message.isEmpty()) {
                Toast.makeText(this, "Digite uma mensagem", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            checkPermissionAndSend(destination, message)
        }
    }

    private fun loadContactNumber(contactUri: Uri) {
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        
        // Cuidado: PickContact pode retornar URI de Contato (id) ou Data (dado especifico como telefone)
        // Se for CONTENT_TYPE normal de contato, precisamos buscar o telefone.
        // O helper ActivityResultContracts.PickContact geralmente retorna URI de um contato específico.
        // Vamos tentar simplificar query.
        
        // Melhor abordagem robusta: consultar CommonDataKinds.Phone
        // Mas se o URI for direto para o numero, é mais facil.
        
        // Vamos tentar query simples primeiro.
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(contactUri, null, null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                 // Tenta encontrar coluna de numero
                 val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                 if (numberIndex != -1) {
                     val number = cursor.getString(numberIndex)
                     recipientInput.setText(number)
                 } else {
                     // Se nao achou direto, talvez seja ID do contato
                     val idIndex = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                     if (idIndex != -1) {
                         val id = cursor.getString(idIndex)
                         findPhoneNumberById(id)
                     }
                 }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Erro ao carregar contato", Toast.LENGTH_SHORT).show()
        } finally {
            cursor?.close()
        }
    }

    private fun findPhoneNumberById(contactId: String) {
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            null,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
            arrayOf(contactId),
            null
        )
        
        cursor?.use {
            if (it.moveToFirst()) {
                val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (numberIndex != -1) {
                    recipientInput.setText(it.getString(numberIndex))
                }
            }
        }
    }

    private fun checkPermissionAndSend(destination: String, message: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) 
            == PackageManager.PERMISSION_GRANTED) {
            sendSms(destination, message)
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.SEND_SMS), 101)
        }
    }

    private fun sendSms(destination: String, message: String) {
        try {
            val smsManager = SmsManager.getDefault()
            smsManager.sendTextMessage(destination, null, message, null, null)
            Toast.makeText(this, "Mensagem Enviada!", Toast.LENGTH_LONG).show()
            messageInput.setText("")
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Erro ao enviar SMS: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
             val destination = recipientInput.text.toString()
             val message = messageInput.text.toString()
             sendSms(destination, message)
        }
    }
}
