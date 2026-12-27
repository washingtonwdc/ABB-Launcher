package com.telafacil.launcher.utils

import com.telafacil.launcher.model.FavoriteContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteContactsRepositoryTest {

    @Test
    fun `serializes and deserializes favorites round-trip`() {
        val list = listOf(
            FavoriteContact(id = "1", name = "Filha Maria", phone = "+55 11 99999-8888", photoUri = "/tmp/maria.jpg"),
            FavoriteContact(id = "2", name = "Dr. Carlos", phone = "11 3333-4444", photoUri = null)
        )
        val json = FavoriteContactsRepository.serialize(list)
        val restored = FavoriteContactsRepository.deserialize(json)

        assertEquals(2, restored.size)
        assertEquals("Filha Maria", restored[0].name)
        assertEquals("/tmp/maria.jpg", restored[0].photoUri)
        assertEquals("Dr. Carlos", restored[1].name)
    }

    @Test
    fun `handles empty or corrupted favorites JSON gracefully`() {
        assertTrue(FavoriteContactsRepository.deserialize(null).isEmpty())
        assertTrue(FavoriteContactsRepository.deserialize("").isEmpty())
        assertTrue(FavoriteContactsRepository.deserialize("{bad json").isEmpty())
    }

    @Test
    fun `upserts duplicate phone numbers instead of creating duplicate cards`() {
        val initial = listOf(
            FavoriteContact(id = "a", name = "Maria", phone = "11999998888")
        )
        val updated = FavoriteContactsRepository.upsertInList(
            initial,
            FavoriteContact(id = "b", name = "Filha Maria", phone = "(11) 99999-8888", photoUri = "photo.jpg")
        )

        assertEquals(1, updated.size)
        assertEquals("Filha Maria", updated[0].name)
        assertEquals("photo.jpg", updated[0].photoUri)
    }
}
