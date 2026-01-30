package com.abb.launcher.features.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.abb.launcher.utils.ConfigLoader

class BatteryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_BATTERY_LOW == intent.action) {
            // Nível de bateria baixo (geralmente <= 15% ou dependente do sistema)
            notifyCaregiver(context)
        }
    }

    private fun notifyCaregiver(context: Context) {
        val config = ConfigLoader.loadConfig(context)
        // Adaptando para a estrutura de contatos que já existe
        val sosContacts = config?.sosConfiguration?.contacts ?: emptyList()
        
        if (sosContacts.isNotEmpty()) {
            val primaryContact = sosContacts[0]
            val number = primaryContact
            
            try {
                if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.SEND_SMS)
                    != PackageManager.PERMISSION_GRANTED) {
                    Log.w("BatteryReceiver", "Permissão SEND_SMS não concedida.")
                    return
                }
                val smsManager = context.getSystemService(SmsManager::class.java)
                val message = "ABB Launcher Alerta: A bateria do usuário está abaixo de 15%. Por favor, verifique."
                
                smsManager.sendTextMessage(number, null, message, null, null)
                Toast.makeText(context, "Bateria fraca. Cuidador notificado via SMS.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.e("BatteryReceiver", "Erro ao enviar SMS de bateria: ${e.message}")
            }
        }
    }
}
