package com.abb.launcher.utils

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

enum class CustomShortcutType {
    CONTACT,
    APP
}

data class CustomShortcut(
    val id: String,
    val type: CustomShortcutType,
    val label: String,
    val phone: String? = null,
    val packageName: String? = null,
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    val backgroundColorHex: String = "#1565C0"
) {
    val slotCost: Int
        get() = (colSpan.coerceIn(1, 2) * rowSpan.coerceIn(1, 3)).coerceIn(1, 6)
}

/**
 * Manages Page 3 customizable shortcuts (Contacts with variable grid sizing 1x1..2x3 and Apps).
 */
object CustomShortcutsRepository {

    const val MAX_SLOTS = 6
    private const val PREF_NAME = "abb_custom_shortcuts_prefs"
    private const val KEY_SHORTCUTS_JSON = "custom_shortcuts_json"

    private val gson = Gson()
    private val listType = object : TypeToken<List<CustomShortcut>>() {}.type

    fun getShortcuts(context: Context): List<CustomShortcut> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SHORTCUTS_JSON, null)
        return deserialize(raw)
    }

    fun usedSlots(list: List<CustomShortcut>): Int = list.sumOf { it.slotCost }

    fun freeSlots(list: List<CustomShortcut>): Int = (MAX_SLOTS - usedSlots(list)).coerceAtLeast(0)

    fun canAdd(list: List<CustomShortcut>, colSpan: Int, rowSpan: Int): Boolean {
        val needed = colSpan.coerceIn(1, 2) * rowSpan.coerceIn(1, 3)
        return needed <= freeSlots(list)
    }

    fun addShortcut(context: Context, shortcut: CustomShortcut): Boolean {
        val current = getShortcuts(context)
        if (!canAdd(current, shortcut.colSpan, shortcut.rowSpan)) return false
        saveAll(context, current + shortcut)
        return true
    }

    fun removeById(context: Context, id: String): List<CustomShortcut> {
        val updated = getShortcuts(context).filterNot { it.id == id }
        saveAll(context, updated)
        return updated
    }

    private fun saveAll(context: Context, list: List<CustomShortcut>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SHORTCUTS_JSON, gson.toJson(list))
            .apply()
    }

    internal fun deserialize(json: String?): List<CustomShortcut> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val parsed: List<CustomShortcut>? = gson.fromJson(json, listType)
            parsed?.filter { item ->
                val requiredFields: List<Any?> = listOf(item.id, item.type, item.label, item.backgroundColorHex)
                requiredFields.all { it != null } && item.label.isNotBlank()
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
