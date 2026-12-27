package com.telafacil.launcher.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService
import com.telafacil.launcher.CallActivity

class CallService : InCallService() {

    private val callbacks = mutableMapOf<Call, Call.Callback>()

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.updateCall(call)

        val intent = Intent(this, CallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                super.onStateChanged(call, state)
                CallManager.updateCall(call)
                if (state == Call.STATE_DISCONNECTED) {
                    CallManager.updateCall(null)
                }
            }
        }
        callbacks[call] = callback
        call.registerCallback(callback)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        callbacks.remove(call)?.let { callback ->
            call.unregisterCallback(callback)
        }
        CallManager.updateCall(null)
    }
}
