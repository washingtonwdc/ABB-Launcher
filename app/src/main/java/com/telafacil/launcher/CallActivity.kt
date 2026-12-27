package com.telafacil.launcher

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.telecom.Call
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import com.telafacil.launcher.telecom.CallManager
import com.telafacil.launcher.utils.SeniorRingtoneHelper

class CallActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var infoText: TextView
    private lateinit var btnAnswer: AppCompatButton
    private lateinit var btnReject: AppCompatButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()
        setContentView(R.layout.activity_call)
        com.telafacil.launcher.utils.SeniorThemePalette.applySystemBars(
            this,
            com.telafacil.launcher.utils.SeniorPrefs.getPalette(this)
        )

        statusText = findViewById(R.id.callStatus)
        infoText = findViewById(R.id.callerInfo)
        btnAnswer = findViewById(R.id.btnAnswer)
        btnReject = findViewById(R.id.btnReject)

        btnAnswer.setOnClickListener {
            CallManager.answer()
        }

        btnReject.setOnClickListener {
            CallManager.hangup()
        }

        CallManager.currentCall.observe(this) { call ->
            if (call == null || CallManager.getCallState(call) == Call.STATE_DISCONNECTED) {
                finish()
            } else {
                updateUI(call)
            }
        }
    }

    override fun onDestroy() {
        SeniorRingtoneHelper.stop()
        restoreAudioMode()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun restoreAudioMode() {
        runCatching {
            val audioManager = getSystemService(android.content.Context.AUDIO_SERVICE)
                as? android.media.AudioManager ?: return
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                audioManager.isSpeakerphoneOn = false
            }
            audioManager.mode = android.media.AudioManager.MODE_NORMAL
        }
    }

    private fun enableLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun updateUI(call: Call) {
        val number = call.details?.handle?.schemeSpecificPart
        val callerDisplay = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: number?.let { lookupContactName(it) ?: it }
            ?: getString(R.string.unknown_contact)
        val isAutoAnswer = com.telafacil.launcher.utils.SeniorPrefs.shouldAutoAnswer(this, number)

        infoText.text = callerDisplay

        if (CallManager.getCallState(call) == Call.STATE_RINGING) {
            if (!isAutoAnswer) {
                // Toque próprio bem alto (respeita silencioso/vibrar do aparelho)
                SeniorRingtoneHelper.startRinging(this)
            } else {
                SeniorRingtoneHelper.stop()
            }
            statusText.text = getString(R.string.call_incoming)
            btnAnswer.visibility = View.VISIBLE
            btnReject.text = getString(R.string.call_reject)
        } else {
            SeniorRingtoneHelper.stop()
            if (isAutoAnswer || com.telafacil.launcher.utils.SeniorPrefs.isDefaultSpeakerEnabled(this)) {
                enableSpeakerphoneFallback()
            }
            statusText.text = getString(R.string.call_in_progress)
            btnAnswer.visibility = View.GONE
            btnReject.text = getString(R.string.call_hangup)
            btnReject.backgroundTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.abb_sos)
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun enableSpeakerphoneFallback() {
        runCatching {
            val audioManager = getSystemService(android.content.Context.AUDIO_SERVICE)
                as? android.media.AudioManager ?: return
            audioManager.mode = android.media.AudioManager.MODE_IN_CALL
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val speaker = audioManager.availableCommunicationDevices.firstOrNull {
                    it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speaker != null) {
                    audioManager.setCommunicationDevice(speaker)
                }
            } else {
                audioManager.isSpeakerphoneOn = true
            }
        }
    }

    private fun lookupContactName(phoneNumber: String): String? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
