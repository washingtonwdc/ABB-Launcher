package com.abb.launcher

import android.os.Bundle
import android.telecom.Call
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import com.abb.launcher.telecom.CallManager

class CallActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var infoText: TextView
    private lateinit var btnAnswer: AppCompatButton
    private lateinit var btnReject: AppCompatButton // Serve como Hangup também

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call)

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
            @Suppress("DEPRECATION")
            if (call == null || call.state == Call.STATE_DISCONNECTED) {
                finish()
            } else {
                updateUI(call)
            }
        }
    }

    private fun updateUI(call: Call) {
        // Tenta pegar nome ou info
        /* Info extraction is complex, using generic for now */
        infoText.text = getString(R.string.call_info_generic)
        
        @Suppress("DEPRECATION")
        if (call.state == Call.STATE_RINGING) {
            statusText.text = getString(R.string.call_status_ringing)
            btnAnswer.visibility = View.VISIBLE
            btnReject.text = getString(R.string.call_action_reject)
        } else {
            statusText.text = getString(R.string.call_status_in_progress)
            btnAnswer.visibility = View.GONE // Esconde atender
            btnReject.text = getString(R.string.call_action_hangup)
            btnReject.setBackgroundColor(getColor(R.color.sos_red))
        }
    }
}
