package com.telafacil.launcher.features.health

import java.util.UUID

data class Medicine(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val dosage: String, // ex: "1 comprimido"
    val photoPath: String? = null,
    val timeHour: Int,
    val timeMinute: Int,
    val enabled: Boolean = true,
    val lastTakenDate: String? = null // yyyy-MM-dd
)
