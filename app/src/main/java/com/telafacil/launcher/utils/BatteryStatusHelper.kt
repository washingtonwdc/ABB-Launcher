package com.telafacil.launcher.utils

/**
 * Formats battery percentage into plain, senior-friendly Portuguese descriptions
 * instead of showing only cryptic small icons or raw numbers.
 */
object BatteryStatusHelper {

    fun formatSimpleLabel(percentage: Int?, isCharging: Boolean = false): String {
        if (percentage == null) return "Bateria indisponível"
        val pct = percentage.coerceIn(0, 100)
        return when {
            isCharging && pct >= 98 -> "Bateria completa ($pct%)"
            isCharging -> "Carregando ($pct%)"
            pct >= 80 -> "Bateria cheia ($pct%)"
            pct >= 50 -> "Bateria boa ($pct%)"
            pct >= 25 -> "Bateria média ($pct%)"
            else -> "Bateria baixa — carregue ($pct%)"
        }
    }

    fun formatSpokenPhrase(percentage: Int?, isCharging: Boolean = false): String {
        if (percentage == null) return ""
        val pct = percentage.coerceIn(0, 100)
        return when {
            isCharging -> "O celular está carregando, com $pct por cento de bateria."
            pct <= 24 -> "Atenção: bateria baixa em $pct por cento. Coloque o celular para carregar."
            pct >= 80 -> "Bateria cheia, em $pct por cento."
            else -> "Bateria em $pct por cento."
        }
    }
}
