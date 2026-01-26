package com.abb.launcher.utils

import android.content.Context
import com.abb.launcher.model.LauncherConfig
import com.google.gson.Gson
import java.io.InputStreamReader

object ConfigLoader {
    
    private const val CONFIG_FILENAME = "user_config.json"

    fun loadConfig(context: Context): LauncherConfig? {
        val gson = Gson()
        
        // 1. Tentar ler do armazenamento interno (Configuração personalizada)
        try {
            val file = java.io.File(context.filesDir, CONFIG_FILENAME)
            if (file.exists()) {
                val reader = java.io.FileReader(file)
                return gson.fromJson(reader, LauncherConfig::class.java).also { reader.close() }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 2. Fallback para padrão (Assets)
        return try {
            val assets = context.assets
            val inputStream = assets.open("config_default.json")
            val reader = InputStreamReader(inputStream)
            gson.fromJson(reader, LauncherConfig::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    fun saveConfig(context: Context, config: LauncherConfig): Boolean {
        return try {
            val file = java.io.File(context.filesDir, CONFIG_FILENAME)
            val writer = java.io.FileWriter(file)
            val gson = Gson()
            gson.toJson(config, writer)
            writer.close()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
