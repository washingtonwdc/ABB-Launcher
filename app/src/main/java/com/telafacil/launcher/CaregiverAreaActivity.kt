package com.telafacil.launcher

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * Redireciona para SettingsActivity, que agora concentra todas as configurações
 * e recursos da Área da Família em uma única tela organizada sem duplicidades.
 */
class CaregiverAreaActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, SettingsActivity::class.java))
        finish()
    }
}
