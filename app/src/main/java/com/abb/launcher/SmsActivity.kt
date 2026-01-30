package com.abb.launcher

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class SmsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Redirecionar para o app de SMS padrão do sistema
        // Isso garante a melhor experiência e compatibilidade
        try {
            val intent = Intent(Intent.ACTION_MAIN)
            intent.addCategory(Intent.CATEGORY_APP_MESSAGING)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val smsIntent = Intent(Intent.ACTION_VIEW)
                smsIntent.type = "vnd.android-dir/mms-sms"
                startActivity(smsIntent)
            } catch (e2: Exception) {
                Toast.makeText(this, getString(R.string.error_open_messages_app), Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }
}
