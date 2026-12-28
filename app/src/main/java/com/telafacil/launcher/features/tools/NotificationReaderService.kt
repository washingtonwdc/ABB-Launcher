package com.telafacil.launcher.features.tools

import android.app.Notification
import android.content.Context
import android.media.AudioManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale
import java.util.UUID

class NotificationReaderService : NotificationListenerService(), TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "NotificationReader"
        const val ACTION_INBOX_UPDATED = "com.telafacil.launcher.ACTION_NOTIF_INBOX_UPDATED"
        private val WHITELIST_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.mms",
            "org.telegram.messenger"
        )
    }

    private var tts: TextToSpeech? = null
    @Volatile
    private var isTtsReady = false

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = com.telafacil.launcher.utils.SeniorTtsHelper.configureBestPortugueseVoice(this, tts)
            if (!isTtsReady) {
                Log.e(TAG, "Idioma pt-BR não suportado pelo TTS")
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        if (packageName !in WHITELIST_PACKAGES) return

        // Ignore group summary and ongoing background notifications
        val flags = sbn.notification.flags
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0 ||
            (flags and Notification.FLAG_ONGOING_EVENT) != 0
        ) {
            return
        }

        val (title, text) = try {
            val extras = sbn.notification.extras ?: return
            val t = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            t to body
        } catch (_: Exception) {
            return
        }

        if (text.isNotEmpty()) {
            val appName = getAppName(packageName)
            com.telafacil.launcher.utils.NotificationInboxRepository.addItem(
                this,
                com.telafacil.launcher.utils.HomeNotificationItem(
                    id = "${packageName}_${sbn.id}",
                    title = if (title.isNotEmpty()) "$appName • $title" else appName,
                    message = text,
                    packageName = packageName
                )
            )
            sendBroadcast(android.content.Intent(ACTION_INBOX_UPDATED).setPackage(this.packageName))

            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            if (isTtsReady && prefs.getBoolean("notification_reader_enabled", false) && !isInPhoneCall()) {
                val speech = if (title.isNotEmpty()) {
                    "Mensagem de $appName. $title disse: $text"
                } else {
                    "Mensagem de $appName: $text"
                }
                tts?.speak(speech, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg !in WHITELIST_PACKAGES) return
        com.telafacil.launcher.utils.NotificationInboxRepository.dismissById(this, "${pkg}_${sbn.id}")
        sendBroadcast(android.content.Intent(ACTION_INBOX_UPDATED).setPackage(this.packageName))
    }

    private fun isInPhoneCall(): Boolean {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_RINGTONE ||
            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun getAppName(packageName: String): String {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            "Aplicativo"
        }
    }
}
