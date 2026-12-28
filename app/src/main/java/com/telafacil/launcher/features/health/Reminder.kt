package com.telafacil.launcher.features.health

import java.util.UUID

data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val timeHour: Int,
    val timeMinute: Int,
    val repeatDaily: Boolean = true,
    val enabled: Boolean = true,
    val lastDoneDate: String? = null
)
