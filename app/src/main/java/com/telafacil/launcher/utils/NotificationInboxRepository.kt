package com.telafacil.launcher.utils

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class HomeNotificationItem(
    val id: String,
    val title: String,
    val message: String,
    val packageName: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Persists recent senior-friendly notifications from whitelisted apps so Page 1 can rotate
 * through them every 20 seconds and stay completely hidden when empty.
 */
object NotificationInboxRepository {

    private const val PREF_NAME = "abb_notif_inbox_prefs"
    private const val KEY_ITEMS_JSON = "inbox_items_json"
    private const val MAX_ITEMS = 8
    private const val MAX_AGE_MS = 24L * 60L * 60L * 1000L

    private val gson = Gson()
    private val listType = object : TypeToken<List<HomeNotificationItem>>() {}.type

    fun getItems(context: Context): List<HomeNotificationItem> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS_JSON, null)
        if (raw.isNullOrBlank()) return emptyList()
        val now = System.currentTimeMillis()
        return try {
            val parsed = gson.fromJson<List<HomeNotificationItem>>(raw, listType) ?: emptyList()
            parsed.filter { now - it.timestampMs <= MAX_AGE_MS }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addItem(context: Context, item: HomeNotificationItem) {
        val updated = (listOf(item) + getItems(context).filterNot { it.id == item.id }).take(MAX_ITEMS)
        saveAll(context, updated)
    }

    fun dismissById(context: Context, id: String) {
        val updated = getItems(context).filterNot { it.id == id }
        saveAll(context, updated)
    }

    private fun saveAll(context: Context, list: List<HomeNotificationItem>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS_JSON, gson.toJson(list))
            .apply()
    }
}
