package com.telafacil.launcher.utils

import android.content.Context
import android.util.Log
import com.telafacil.launcher.model.LauncherConfig
import com.google.gson.Gson
import java.io.File
import java.io.FileReader
import java.io.FileWriter
import java.io.InputStreamReader

object ConfigLoader {

    private const val TAG = "ConfigLoader"
    private const val CONFIG_FILENAME = "user_config.json"
    private const val DEFAULT_ASSET_FILENAME = "config_default.json"
    private val gson = Gson()
    private val lock = Any()

    fun loadConfig(context: Context): LauncherConfig? {
        synchronized(lock) {
            val file = File(context.filesDir, CONFIG_FILENAME)
            val customConfig = loadFromFile(file)
            if (customConfig != null) {
                val pages = customConfig.gridLayout.pages
                val hasReminders = pages.any { page ->
                    page.items.any { it.id == "item_reminders" || it.action == "REMINDERS" }
                }
                if (!hasReminders && "item_reminders" !in SeniorPrefs.getHiddenShortcuts(context)) {
                    val defaultReminderItem = loadFromAssets(context)
                        ?.gridLayout?.pages?.firstOrNull()?.items
                        ?.firstOrNull { it.id == "item_reminders" }
                    if (defaultReminderItem != null && pages.isNotEmpty()) {
                        val updatedPages = pages.mapIndexed { idx, page ->
                            if (idx == 0) page.copy(items = page.items + defaultReminderItem) else page
                        }
                        val migrated = customConfig.copy(
                            gridLayout = customConfig.gridLayout.copy(pages = updatedPages)
                        )
                        saveToFile(file, migrated)
                        return migrated
                    }
                }
                return customConfig
            }

            return loadFromAssets(context)
        }
    }

    fun loadFromFile(file: File): LauncherConfig? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            FileReader(file).use { reader ->
                parseConfigJson(reader.readText())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao ler configuração personalizada: ${e.message}")
            null
        }
    }

    fun loadDefaultConfig(context: Context): LauncherConfig? = loadFromAssets(context)

    private fun loadFromAssets(context: Context): LauncherConfig? {
        return try {
            context.assets.open(DEFAULT_ASSET_FILENAME).use { inputStream ->
                InputStreamReader(inputStream, Charsets.UTF_8).use { reader ->
                    parseConfigJson(reader.readText())
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao ler configuração padrão: ${e.message}")
            null
        }
    }

    internal fun parseConfigJson(json: String): LauncherConfig? {
        if (json.isBlank()) return null
        return try {
            val parsed = gson.fromJson(json, LauncherConfig::class.java) ?: return null
            // Gson bypasses Kotlin null-safety via reflection when required JSON fields are absent
            val requiredFields: List<Any?> = listOf(
                parsed.userProfile,
                parsed.visualSettings,
                parsed.gridLayout,
                parsed.sosConfiguration
            )
            if (requiredFields.all { it != null }) parsed else null
        } catch (e: Exception) {
            null
        }
    }

    fun saveConfig(context: Context, config: LauncherConfig): Boolean {
        synchronized(lock) {
            return saveToFile(File(context.filesDir, CONFIG_FILENAME), config)
        }
    }

    internal fun saveToFile(targetFile: File, config: LauncherConfig): Boolean {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        return try {
            FileWriter(tempFile).use { writer ->
                gson.toJson(config, writer)
            }
            if (targetFile.exists() && !targetFile.delete()) {
                // Fallback overwrite if delete fails
                FileWriter(targetFile).use { writer ->
                    gson.toJson(config, writer)
                }
                tempFile.delete()
                true
            } else {
                tempFile.renameTo(targetFile)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao salvar configuração: ${e.message}")
            CrashReporter.recordException("ConfigLoader.saveToFile", e)
            tempFile.delete()
            false
        }
    }
}
