package com.telafacil.launcher.model

import java.util.UUID

data class FavoriteContact(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String,
    val photoUri: String? = null
)
