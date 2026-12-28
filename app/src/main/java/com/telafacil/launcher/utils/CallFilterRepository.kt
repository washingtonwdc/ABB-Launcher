package com.telafacil.launcher.utils

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class CallFilterEntry(
    val number: String,
    val label: String = ""
)

object CallFilterRepository {

    private const val PREF_NAME = "call_filter_prefs"
    private const val KEY_BLACKLIST = "call_blacklist_json"
    private const val KEY_ALLOWLIST = "call_allowlist_json"

    private val gson = Gson()
    private val listType = object : TypeToken<List<CallFilterEntry>>() {}.type

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getBlacklist(context: Context): List<CallFilterEntry> =
        readList(context, KEY_BLACKLIST)

    fun getAllowlist(context: Context): List<CallFilterEntry> =
        readList(context, KEY_ALLOWLIST)

    fun addToBlacklist(context: Context, number: String, label: String = "") {
        val clean = number.trim()
        if (!PhoneUtils.isValidPhoneNumber(clean)) return
        val current = getBlacklist(context).toMutableList()
        current.removeAll { PhoneUtils.numbersMatch(it.number, clean) }
        current.add(0, CallFilterEntry(clean, label.trim()))
        saveList(context, KEY_BLACKLIST, current)
    }

    fun removeFromBlacklist(context: Context, number: String) {
        val current = getBlacklist(context).filterNot { PhoneUtils.numbersMatch(it.number, number) }
        saveList(context, KEY_BLACKLIST, current)
    }

    fun addToAllowlist(context: Context, number: String, label: String = "") {
        val clean = number.trim()
        if (!PhoneUtils.isValidPhoneNumber(clean)) return
        val current = getAllowlist(context).toMutableList()
        current.removeAll { PhoneUtils.numbersMatch(it.number, clean) }
        current.add(0, CallFilterEntry(clean, label.trim()))
        saveList(context, KEY_ALLOWLIST, current)
    }

    fun removeFromAllowlist(context: Context, number: String) {
        val current = getAllowlist(context).filterNot { PhoneUtils.numbersMatch(it.number, number) }
        saveList(context, KEY_ALLOWLIST, current)
    }

    fun isBlacklisted(context: Context, incomingNumber: String): Boolean =
        getBlacklist(context).any { PhoneUtils.numbersMatch(it.number, incomingNumber) }

    fun isAllowlisted(context: Context, incomingNumber: String): Boolean =
        getAllowlist(context).any { PhoneUtils.numbersMatch(it.number, incomingNumber) }

    fun isFavorite(context: Context, incomingNumber: String): Boolean =
        FavoriteContactsRepository.getFavorites(context).any {
            PhoneUtils.numbersMatch(it.phone, incomingNumber)
        }

    private fun readList(context: Context, key: String): List<CallFilterEntry> {
        val json = prefs(context).getString(key, null) ?: return emptyList()
        return try {
            gson.fromJson<List<CallFilterEntry>>(json, listType) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveList(context: Context, key: String, list: List<CallFilterEntry>) {
        prefs(context).edit().putString(key, gson.toJson(list)).apply()
    }
}
