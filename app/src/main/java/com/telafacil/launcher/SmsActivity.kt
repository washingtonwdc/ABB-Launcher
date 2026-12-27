package com.telafacil.launcher

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard

/**
 * Redireciona para o aplicativo de mensagens do aparelho, sem permissões de SMS
 * e sem barra inferior antiga que contornava o PIN das Configurações.
 */
class SmsActivity : AppCompatActivity() {

    private lateinit var smsRoot: LinearLayout
    private lateinit var smsHeader: LinearLayout
    private lateinit var smsTitle: TextView
    private lateinit var backButton: AppCompatButton
    private lateinit var newMessageButton: AppCompatButton
    private lateinit var emptyMessagesText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sms)

        smsRoot = findViewById(R.id.smsRoot)
        smsHeader = findViewById(R.id.smsHeader)
        smsTitle = findViewById(R.id.smsTitle)
        backButton = findViewById(R.id.backButton)
        newMessageButton = findViewById(R.id.newMessageButton)
        emptyMessagesText = findViewById(R.id.emptyMessagesText)

        TouchGuard.attachSafeClick(backButton, this, "sms_back") { finish() }
        TouchGuard.attachSafeClick(newMessageButton, this, "sms_open") { openNewMessage() }

        applyTheme()
        tryOpenDefaultMessagingApp()
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        smsRoot.setBackgroundColor(palette.backgroundColor)
        smsHeader.setBackgroundColor(palette.surfaceColor)
        smsTitle.setTextColor(palette.primaryTextColor)
        emptyMessagesText.setTextColor(palette.secondaryTextColor)
        SeniorOptionDialog.styleSecondaryButton(backButton, palette)
        SeniorOptionDialog.stylePrimaryButton(newMessageButton, palette)
    }

    private fun tryOpenDefaultMessagingApp() {
        try {
            val messagingIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_MESSAGING)
            }
            if (messagingIntent.resolveActivity(packageManager) != null) {
                startActivity(messagingIntent)
                finish()
            }
        } catch (_: Exception) {
            // Keep friendly fallback screen visible
        }
    }

    private fun openNewMessage() {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_open_sms), Toast.LENGTH_SHORT).show()
        }
    }
}
