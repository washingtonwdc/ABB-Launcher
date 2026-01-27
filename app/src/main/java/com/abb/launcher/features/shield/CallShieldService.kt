package com.abb.launcher.features.shield

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import android.widget.Toast
import com.abb.launcher.utils.ConfigLoader

class CallShieldService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val phoneNumber = callDetails.handle?.schemeSpecificPart ?: return
        var responseBuilder = CallResponse.Builder()

        // Verifica se o recurso está ativado (default: false para evitar sustos)
        // Idealmente viria de ConfigLoader ou SharedPreferences
        val isShieldEnabled = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            .getBoolean("shield_enabled", false)

        if (!isShieldEnabled) {
            respondToCall(callDetails, responseBuilder.build())
            return
        }

        if (isContact(phoneNumber)) {
            // É contato salvo -> Permitir
            responseBuilder = responseBuilder
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSkipCallLog(false)
                .setSkipNotification(false)
        } else {
            // Não é contato -> Bloquear (Spam/Desconhecido)
            Log.d("CallShield", "Bloqueando chamada de: $phoneNumber")
            
            responseBuilder = responseBuilder
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false) // Manter no histórico para saber que ligou
                .setSkipNotification(true) // Não tocar/vibrar
            
            // Opcional: Mostrar Toast (pode não aparecer em background no Android 10+)
            // Handler(Looper.getMainLooper()).post { 
            //    Toast.makeText(applicationContext, "Chamada Bloqueada: $phoneNumber", Toast.LENGTH_LONG).show() 
            // }
        }

        respondToCall(callDetails, responseBuilder.build())
    }

    private fun isContact(number: String): Boolean {
        if (number.isEmpty()) return false
        
        // Normalização simples para comparação
        val cleanNumber = Uri.encode(number)
        
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, cleanNumber)
        val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
        
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(uri, projection, null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                return true // Encontrou contato
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            cursor?.close()
        }
        return false
    }
}
