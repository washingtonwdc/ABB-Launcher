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
        infoText.text = "Chamada..." 
        
        @Suppress("DEPRECATION")
        if (call.state == Call.STATE_RINGING) {
            statusText.text = "RECEBENDO CHAMADA"
            btnAnswer.visibility = View.VISIBLE
            btnReject.text = "REJEITAR"
        } else {
            statusText.text = "EM CHAMADA"
            btnAnswer.visibility = View.GONE // Esconde atender
            btnReject.text = "DESLIGAR"
            btnReject.setBackgroundColor(getColor(R.color.sos_red))
        }
    }
}
