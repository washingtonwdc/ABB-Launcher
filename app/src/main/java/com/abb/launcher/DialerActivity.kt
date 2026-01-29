package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.widget.GridLayout

class DialerActivity : AppCompatActivity() {

    private lateinit var digitsDisplay: TextView
    private lateinit var backspaceButton: ImageButton
    private lateinit var callButton: View
    private lateinit var addContactButton: View
    private lateinit var sosButton: Button
    private lateinit var gridLayout: GridLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dialer)

        initViews()
        setupKeypad()
        setupActions()
    }

    private fun initViews() {
        digitsDisplay = findViewById(R.id.digitsDisplay)
        backspaceButton = findViewById(R.id.backspaceButton)
        callButton = findViewById(R.id.callButton)
        addContactButton = findViewById(R.id.addContactButton)
        sosButton = findViewById(R.id.sosButton)
        gridLayout = findViewById(R.id.dialpadGrid)
    }

    private fun setupKeypad() {
        // Itera sobre os filhos do GridLayout para encontrar Botões numéricos
        for (i in 0 until gridLayout.childCount) {
            val view = gridLayout.getChildAt(i)
            // Filtra apenas botões padrão (ignora os layouts de função Add/Call)
            if (view is Button && view.id != R.id.sosButton) {
                view.setOnClickListener {
                    val digit = view.text.toString()
                    appendDigit(digit)
                }
                
                // Suporte ao "+" no 0
                if (view.text == "0") {
                    view.setOnLongClickListener {
                        appendDigit("+")
                        true
                    }
                }
            }
        }
    }

    private fun setupActions() {
        backspaceButton.setOnClickListener {
            val current = digitsDisplay.text.toString()
            if (current.isNotEmpty()) {
                digitsDisplay.text = current.substring(0, current.length - 1)
            }
        }

        backspaceButton.setOnLongClickListener {
            digitsDisplay.text = ""
            true
        }

        callButton.setOnClickListener {
            val number = digitsDisplay.text.toString()
            if (number.isNotEmpty()) {
                makeCall(number)
            } else {
                Toast.makeText(this, getString(R.string.error_enter_number), Toast.LENGTH_SHORT).show()
            }
        }

        addContactButton.setOnClickListener {
            val number = digitsDisplay.text.toString()
            val intent = Intent(Intent.ACTION_INSERT)
            intent.type = ContactsContract.Contacts.CONTENT_TYPE
            intent.putExtra(ContactsContract.Intents.Insert.PHONE, number)
            startActivity(intent)
        }

        sosButton.setOnClickListener {
            startActivity(Intent(this, SOSActivity::class.java))
        }
    }

    private fun appendDigit(digit: String) {
        val current = digitsDisplay.text.toString()
        if (current.length < 20) { // Limite razoável
            digitsDisplay.text = current + digit
        }
    }

    private fun makeCall(number: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) 
            == PackageManager.PERMISSION_GRANTED) {
            
            // Codifica # como %23 para URI parse correto
            val encodedNumber = number.replace("#", "%23")
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$encodedNumber"))
            startActivity(intent)
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CALL_PHONE),
                100
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() 
            && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            val number = digitsDisplay.text.toString()
            if (number.isNotEmpty()) {
                makeCall(number)
            }
        }
    }
}
