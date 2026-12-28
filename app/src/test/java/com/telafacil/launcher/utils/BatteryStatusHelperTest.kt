package com.telafacil.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStatusHelperTest {

    @Test
    fun `formats battery levels in simple senior-friendly Portuguese`() {
        assertEquals("Bateria cheia (92%)", BatteryStatusHelper.formatSimpleLabel(92, isCharging = false))
        assertEquals("Bateria boa (65%)", BatteryStatusHelper.formatSimpleLabel(65, isCharging = false))
        assertEquals("Bateria média (35%)", BatteryStatusHelper.formatSimpleLabel(35, isCharging = false))
        assertEquals("Bateria baixa — carregue (18%)", BatteryStatusHelper.formatSimpleLabel(18, isCharging = false))
    }

    @Test
    fun `indicates charging and handles unavailable percentage safely`() {
        assertEquals("Carregando (54%)", BatteryStatusHelper.formatSimpleLabel(54, isCharging = true))
        assertEquals("Bateria completa (100%)", BatteryStatusHelper.formatSimpleLabel(100, isCharging = true))
        assertEquals("Bateria indisponível", BatteryStatusHelper.formatSimpleLabel(null, isCharging = false))
    }

    @Test
    fun `spoken phrase warns clearly when battery is low`() {
        val lowPhrase = BatteryStatusHelper.formatSpokenPhrase(15, isCharging = false)
        assertTrue(lowPhrase.contains("bateria baixa", ignoreCase = true))
        assertTrue(lowPhrase.contains("15"))
    }
}
