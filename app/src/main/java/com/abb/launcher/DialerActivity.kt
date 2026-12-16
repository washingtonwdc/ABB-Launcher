package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*

class DialerActivity : AppCompatActivity() {

    private lateinit var digitsDisplay: TextView
    private lateinit var headerTime: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dialer)

        digitsDisplay = findViewById(R.id.digitsDisplay)
        headerTime = findViewById(R.id.headerTime)

        setupClock()
        setupDialpad()
        setupActions()
    }

    private fun setupClock() {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        headerTime.text = timeFormat.format(Date())
    }

    private fun setupDialpad() {
        val parent = findViewById<ViewGroup>(R.id.dialpadGrid)
        for (i in 0 until parent.childCount) {
            val view = parent.getChildAt(i)
            // Os botões numéricos têm tags (0-9, *, #)
            if (view is TextView && view.tag != null) { // AppCompatButton é TextView
                view.setOnClickListener {
                    appendDigit(view.tag.toString())
                }
            }
        }
    }

    private fun setupActions() {
        findViewById<View>(R.id.backspaceButton).setOnClickListener {
            val text = digitsDisplay.text.toString()
            if (text.isNotEmpty()) {
                digitsDisplay.text = text.substring(0, text.length - 1)
            }
        }

        findViewById<View>(R.id.backspaceButton).setOnLongClickListener {
            digitsDisplay.text = ""
            true
        }

        findViewById<View>(R.id.callButton).setOnClickListener {
            makeCall()
        }

        findViewById<View>(R.id.sosButton).setOnClickListener {
             startActivity(Intent(this, SOSActivity::class.java))
        }
        
        findViewById<View>(R.id.addContactButton).setOnClickListener {
            val intent = Intent(Intent.ACTION_INSERT)
            intent.type = android.provider.ContactsContract.Contacts.CONTENT_TYPE
            intent.putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, digitsDisplay.text.toString())
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, "App de contatos não encontrado", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun appendDigit(digit: String) {
        if (digitsDisplay.text.length < 20) {
            digitsDisplay.append(digit)
        }
    }

    private fun makeCall() {
        val number = digitsDisplay.text.toString()
        if (number.isNotEmpty()) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                try {
                    val intent = Intent(Intent.ACTION_CALL)
                    intent.data = Uri.parse("tel:$number")
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this, "Não foi possível realizar a chamada", Toast.LENGTH_SHORT).show()
                }
            } else {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), 1)
            }
        } else {
            Toast.makeText(this, "Digite um número", Toast.LENGTH_SHORT).show()
        }
    }
}
