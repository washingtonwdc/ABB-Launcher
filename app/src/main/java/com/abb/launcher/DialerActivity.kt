package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.abb.launcher.utils.PhoneUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DialerActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_CALL_PHONE = 1
        private const val MAX_DIGITS = 20
    }

    private lateinit var digitsDisplay: TextView
    private lateinit var headerTime: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dialer)

        digitsDisplay = findViewById(R.id.digitsDisplay)
        headerTime = findViewById(R.id.headerTime)

        updateClock()
        setupDialpad()
        setupActions()
    }

    override fun onResume() {
        super.onResume()
        updateClock()
    }

    private fun updateClock() {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        headerTime.text = timeFormat.format(Date())
    }

    private fun setupDialpad() {
        val parent = findViewById<ViewGroup>(R.id.dialpadGrid)
        for (i in 0 until parent.childCount) {
            val view = parent.getChildAt(i)
            val tag = view.tag?.toString()
            if (view is TextView && tag != null) {
                view.setOnClickListener {
                    appendDigit(tag)
                }
                if (tag == "0") {
                    view.setOnLongClickListener {
                        appendDigit("+")
                        true
                    }
                }
            }
        }
    }

    private fun setupActions() {
        val backspaceButton = findViewById<View>(R.id.backspaceButton)
        backspaceButton.setOnClickListener {
            val text = digitsDisplay.text.toString()
            if (text.isNotEmpty()) {
                digitsDisplay.text = text.substring(0, text.length - 1)
            }
        }

        backspaceButton.setOnLongClickListener {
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
            val intent = Intent(Intent.ACTION_INSERT).apply {
                type = ContactsContract.Contacts.CONTENT_TYPE
                putExtra(ContactsContract.Intents.Insert.PHONE, digitsDisplay.text.toString())
            }
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, getString(R.string.error_open_contacts), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun appendDigit(digit: String) {
        if (digitsDisplay.text.length < MAX_DIGITS) {
            digitsDisplay.append(digit)
        }
    }

    private fun makeCall() {
        val number = digitsDisplay.text.toString().trim()
        if (number.isEmpty()) {
            Toast.makeText(this, getString(R.string.error_enter_number), Toast.LENGTH_SHORT).show()
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCallIntent(number)
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CALL_PHONE),
                REQUEST_CALL_PHONE
            )
        }
    }

    private fun startCallIntent(number: String) {
        try {
            val intent = Intent(Intent.ACTION_CALL, PhoneUtils.buildTelUri(number))
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_call_failed), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CALL_PHONE) {
            val number = digitsDisplay.text.toString().trim()
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (number.isNotEmpty()) startCallIntent(number)
            } else {
                Toast.makeText(this, getString(R.string.permission_call), Toast.LENGTH_LONG).show()
            }
        }
    }
}
