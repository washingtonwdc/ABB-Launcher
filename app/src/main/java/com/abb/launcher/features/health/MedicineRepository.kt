package com.abb.launcher.features.health

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object MedicineRepository {
    private const val PREF_NAME = "medicine_prefs"
    private const val KEY_MEDICINES = "medicines_list"

    fun saveMedicine(context: Context, medicine: Medicine) {
        val list = getMedicines(context).toMutableList()
        list.add(medicine)
        saveList(context, list)
    }

    fun getMedicines(context: Context): List<Medicine> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_MEDICINES, null) ?: return emptyList()
        val type = object : TypeToken<List<Medicine>>() {}.type
        return Gson().fromJson(json, type)
    }

    private fun saveList(context: Context, list: List<Medicine>) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = Gson().toJson(list)
        prefs.edit().putString(KEY_MEDICINES, json).apply()
    }
}
