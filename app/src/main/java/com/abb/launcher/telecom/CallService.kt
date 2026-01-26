package com.abb.launcher.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService
import com.abb.launcher.CallActivity

class CallService : InCallService() {

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.updateCall(call)
        
        // Inicia a tela de chamada
        val intent = Intent(this, CallActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        
        // Listener para saber quando desligou
        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                super.onStateChanged(call, state)
                CallManager.updateCall(call)
                if (state == Call.STATE_DISCONNECTED) {
                    CallManager.updateCall(null)
                }
            }
        })
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.updateCall(null)
    }
}
