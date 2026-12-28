package com.telafacil.launcher.utils

import android.content.Context
import com.telafacil.launcher.model.FavoriteContact
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Manages senior favorite contacts directly inside Tela Fácil so users and families
 * never have to open an external Contacts app or search for hidden star icons.
 */
object FavoriteContactsRepository {

    private const val PREF_NAME = "abb_favorites_prefs"
    private const val KEY_FAVORITES_JSON = "favorites_list_json"
    private val gson = Gson()
    private val listType = object : TypeToken<List<FavoriteContact>>() {}.type

    fun getFavorites(context: Context): List<FavoriteContact> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAVORITES_JSON, null)
        return deserialize(raw)
    }

    fun addOrUpdate(context: Context, contact: FavoriteContact): List<FavoriteContact> {
        val updated = upsertInList(getFavorites(context), contact)
        saveAll(context, updated)
        return updated
    }

    fun removeById(context: Context, id: String): List<FavoriteContact> {
        val updated = getFavorites(context).filterNot { it.id == id }
        saveAll(context, updated)
        return updated
    }

    fun getAllContactsIncludingFavorites(context: Context): List<FavoriteContact> {
        val result = mutableListOf<FavoriteContact>()
        val seen = HashSet<String>()
        getFavorites(context).forEach { fav ->
            val key = PhoneUtils.normalizeForComparison(fav.phone)
            if (key.isNotEmpty() && seen.add(key)) {
                result.add(fav)
            }
        }
        val hasPerm = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CONTACTS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return result

        try {
            context.contentResolver.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                    android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_URI
                ),
                null,
                null,
                "${android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoIdx = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                while (cursor.moveToNext()) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    val photo = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                    val key = PhoneUtils.normalizeForComparison(num)
                    if (num.isNotEmpty() && key.isNotEmpty() && seen.add(key)) {
                        result.add(
                            FavoriteContact(
                                name = if (name.isNotEmpty()) name else num,
                                phone = num,
                                photoUri = photo
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore query failure and return whatever was collected
        }
        return result
    }

    private fun saveAll(context: Context, list: List<FavoriteContact>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAVORITES_JSON, serialize(list))
            .apply()
    }

    internal fun serialize(list: List<FavoriteContact>): String = gson.toJson(list)

    internal fun deserialize(json: String?): List<FavoriteContact> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val parsed: List<FavoriteContact>? = gson.fromJson(json, listType)
            parsed?.filter { !it.name.isNullOrBlank() && !it.phone.isNullOrBlank() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun upsertInList(
        current: List<FavoriteContact>,
        incoming: FavoriteContact
    ): List<FavoriteContact> {
        val cleanName = incoming.name.trim()
        val cleanPhone = incoming.phone.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty()) return current

        val normalized = incoming.copy(name = cleanName, phone = cleanPhone)
        val existingIndex = current.indexOfFirst {
            it.id == normalized.id || PhoneUtils.numbersMatch(it.phone, normalized.phone)
        }

        val mutable = current.toMutableList()
        if (existingIndex >= 0) {
            mutable[existingIndex] = normalized
        } else {
            mutable.add(normalized)
        }
        return mutable
    }
}
