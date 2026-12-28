package com.telafacil.launcher.telecom

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.telafacil.launcher.CallActivity
import com.telafacil.launcher.utils.SeniorPrefs

class CallService : InCallService() {

    private val callbacks = mutableMapOf<Call, Call.Callback>()
    private val autoAnsweredCalls = mutableSetOf<Call>()

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.updateCall(call)

        val incomingNumber = call.details?.handle?.schemeSpecificPart
        val shouldAutoAnswer = SeniorPrefs.shouldAutoAnswer(this, incomingNumber) &&
            CallManager.getCallState(call) == Call.STATE_RINGING

        val intent = Intent(this, CallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                super.onStateChanged(call, state)
                CallManager.updateCall(call)
                if (state == Call.STATE_ACTIVE &&
                    (autoAnsweredCalls.contains(call) ||
                        com.telafacil.launcher.utils.SeniorPrefs.isDefaultSpeakerEnabled(this@CallService))
                ) {
                    enableSpeakerphone()
                } else if (state == Call.STATE_DISCONNECTED) {
                    autoAnsweredCalls.remove(call)
                    CallManager.updateCall(null)
                }
            }
        }
        callbacks[call] = callback
        call.registerCallback(callback)

        if (shouldAutoAnswer) {
            autoAnsweredCalls.add(call)
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
            enableSpeakerphone()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        autoAnsweredCalls.remove(call)
        callbacks.remove(call)?.let { callback ->
            call.unregisterCallback(callback)
        }
        CallManager.updateCall(null)
    }

    @Suppress("DEPRECATION")
    private fun enableSpeakerphone() {
        runCatching {
            setAudioRoute(CallAudioState.ROUTE_SPEAKER)
        }
        runCatching {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioManager.mode = AudioManager.MODE_IN_CALL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = audioManager.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speaker != null) {
                    audioManager.setCommunicationDevice(speaker)
                }
            } else {
                audioManager.isSpeakerphoneOn = true
            }
        }
    }
}
