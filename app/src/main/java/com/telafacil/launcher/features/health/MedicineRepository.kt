package com.telafacil.launcher.features.health

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

object MedicineRepository {
    private const val TAG = "MedicineRepository"
    private const val PREF_NAME = "medicine_prefs"
    private const val KEY_MEDICINES = "medicines_list"
    private val gson = Gson()

    fun saveMedicine(context: Context, medicine: Medicine) {
        val list = getMedicines(context).toMutableList()
        val existingIndex = list.indexOfFirst { it.id == medicine.id }
        if (existingIndex >= 0) {
            list[existingIndex] = medicine
        } else {
            list.add(medicine)
        }
        saveList(context, list)
    }

    fun deleteMedicine(context: Context, medicineId: String): Medicine? {
        val list = getMedicines(context).toMutableList()
        val index = list.indexOfFirst { it.id == medicineId }
        if (index < 0) return null
        val removed = list.removeAt(index)
        saveList(context, list)

        // Clean up local photo file if present
        removed.photoPath?.let { path ->
            try {
                File(path).takeIf { it.exists() }?.delete()
            } catch (_: Exception) {}
        }
        return removed
    }

    fun getMedicineById(context: Context, medicineId: String): Medicine? {
        return getMedicines(context).firstOrNull { it.id == medicineId }
    }

    fun markTakenForDate(context: Context, medicineId: String, dateKey: String?): Boolean {
        val list = getMedicines(context).toMutableList()
        val index = list.indexOfFirst { it.id == medicineId }
        if (index < 0) return false
        list[index] = list[index].copy(lastTakenDate = dateKey)
        saveList(context, list)
        return true
    }

    fun getMedicines(context: Context): List<Medicine> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_MEDICINES, null)
        return parseMedicinesJson(json)
    }

    internal fun parseMedicinesJson(json: String?): List<Medicine> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<Medicine>>() {}.type
            gson.fromJson<List<Medicine>>(json, type) ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao ler medicamentos salvos: ${e.message}")
            emptyList()
        }
    }

    private fun saveList(context: Context, list: List<Medicine>) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = gson.toJson(list)
        prefs.edit().putString(KEY_MEDICINES, json).apply()
    }
}
