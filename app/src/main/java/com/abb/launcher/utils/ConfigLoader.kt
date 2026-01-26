package com.abb.launcher.utils

import android.content.Context
import com.abb.launcher.model.LauncherConfig
import com.google.gson.Gson
import java.io.InputStreamReader

object ConfigLoader {
    
    fun loadConfig(context: Context): LauncherConfig? {
        return try {
            val assets = context.assets
            val inputStream = assets.open("config_default.json")
            val reader = InputStreamReader(inputStream)
            val gson = Gson()
            gson.fromJson(reader, LauncherConfig::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
