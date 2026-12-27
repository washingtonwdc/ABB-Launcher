package com.abb.launcher.utils

import android.content.Context
import android.content.SharedPreferences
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

    const val PREF_NAME = "abb_notif_inbox_prefs"
    private const val KEY_ITEMS_JSON = "inbox_items_json"
    private const val MAX_ITEMS = 8

    private val gson = Gson()
    private val listType = object : TypeToken<List<HomeNotificationItem>>() {}.type

    fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getItems(context: Context): List<HomeNotificationItem> {
        val raw = preferences(context).getString(KEY_ITEMS_JSON, null)
        return deserialize(raw)
    }

    internal fun deserialize(raw: String?): List<HomeNotificationItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val parsed: List<HomeNotificationItem>? = gson.fromJson(raw, listType)
            parsed?.filter { item ->
                val required: List<Any?> = listOf(item.id, item.title, item.message)
                required.all { it != null } && item.title.isNotBlank() && item.message.isNotBlank()
            } ?: emptyList()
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
        preferences(context)
            .edit()
            .putString(KEY_ITEMS_JSON, gson.toJson(list))
            .apply()
    }
}
