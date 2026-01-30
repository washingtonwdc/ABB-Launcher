package com.abb.launcher.features.tools

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import com.abb.launcher.R
import java.util.Locale

class NotificationReaderService : NotificationListenerService(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private val WHITELIST_PACKAGES = listOf("com.whatsapp", "com.google.android.talk", "com.android.mms")

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("pt", "BR"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TTS", "Linguagem não suportada")
            } else {
                isTtsReady = true
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!isTtsReady) return

        val packageName = sbn.packageName
        // Verificar se é um app permitido e se o recurso está ativado
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val isReaderEnabled = prefs.getBoolean("notification_reader_enabled", false)

        if (!isReaderEnabled) return
        if (!WHITELIST_PACKAGES.contains(packageName)) return

        val extras = sbn.notification.extras
        val title = extras.getString(Notification.EXTRA_TITLE) ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        if (text.isNotEmpty()) {
            val appName = getAppName(packageName)
            // "Mensagem de WhatsApp. João disse: Olá tudo bem?"
            val speech = getString(R.string.notification_reader_speech, appName, title, text)
            
            // Não falar se estiver em chamada (opcional, requer verificação de estado)
            tts?.speak(speech, TextToSpeech.QUEUE_ADD, null, "NotificationID")
        }
    }

    private fun getAppName(packageName: String): String {
        return try {
            val pm = packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (e: Exception) {
            getString(R.string.notification_reader_fallback_app)
        }
    }
}
