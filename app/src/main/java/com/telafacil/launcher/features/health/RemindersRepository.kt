package com.telafacil.launcher.features.health

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object RemindersRepository {

    private const val PREFS_NAME = "telafacil_reminders_prefs"
    private const val KEY_LIST = "reminders_json"
    private val gson = Gson()
    private val lock = Any()

    fun getReminders(context: Context): List<Reminder> {
        synchronized(lock) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_LIST, null) ?: return emptyList()
            return try {
                val type = object : TypeToken<List<Reminder>>() {}.type
                val list: List<Reminder>? = gson.fromJson(json, type)
                (list ?: emptyList()).sortedWith(compareBy<Reminder> { it.timeHour }.thenBy { it.timeMinute })
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    fun saveReminder(context: Context, reminder: Reminder) {
        synchronized(lock) {
            val current = getReminders(context).filterNot { it.id == reminder.id }.toMutableList()
            current.add(reminder)
            persist(context, current)
        }
    }

    fun deleteReminder(context: Context, reminderId: String) {
        synchronized(lock) {
            val updated = getReminders(context).filterNot { it.id == reminderId }
            persist(context, updated)
        }
    }

    fun markDone(context: Context, reminderId: String, dateKey: String?) {
        synchronized(lock) {
            val updated = getReminders(context).map {
                if (it.id == reminderId) it.copy(lastDoneDate = dateKey) else it
            }
            persist(context, updated)
        }
    }

    private fun persist(context: Context, list: List<Reminder>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LIST, gson.toJson(list)).apply()
    }
}
