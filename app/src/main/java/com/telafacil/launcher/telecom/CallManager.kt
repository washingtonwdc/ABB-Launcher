package com.telafacil.launcher.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.VideoProfile
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

object CallManager {
    private val _currentCall = MutableLiveData<Call?>()
    val currentCall: LiveData<Call?> = _currentCall

    fun updateCall(call: Call?) {
        _currentCall.postValue(call)
    }

    fun getCallState(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
    }

    fun answer() {
        _currentCall.value?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun hangup() {
        val call = _currentCall.value ?: return
        if (getCallState(call) == Call.STATE_RINGING) {
            call.reject(false, null)
        } else {
            call.disconnect()
        }
    }
}
