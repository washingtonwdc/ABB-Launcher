package com.telafacil.launcher.features.health

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Pure schedule logic for daily medication tracking so seniors can see their next dose
 * and mark medicines as taken today to prevent accidental double-dosing.
 */
object MedicineScheduleHelper {

    fun todayKey(calendar: Calendar = Calendar.getInstance()): String {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return format.format(calendar.time)
    }

    fun isTakenToday(medicine: Medicine, todayDateKey: String): Boolean {
        return medicine.lastTakenDate == todayDateKey
    }

    /**
     * Returns the most urgent untaken medicine for today:
     * 1) If any enabled medicine scheduled earlier today has not been marked taken, returns the earliest overdue one.
     * 2) Otherwise returns the next upcoming untaken enabled medicine today.
     * 3) Returns null when all medicines for today are taken or list is empty.
     */
    fun findNextPendingMedicine(
        medicines: List<Medicine>,
        todayDateKey: String,
        currentHour: Int,
        currentMinute: Int
    ): Medicine? {
        val pending = medicines
            .filter { it.enabled && !isTakenToday(it, todayDateKey) }
            .sortedBy { it.timeHour * 60 + it.timeMinute }

        if (pending.isEmpty()) return null

        val nowMinutes = currentHour * 60 + currentMinute
        val overdue = pending.firstOrNull { (it.timeHour * 60 + it.timeMinute) <= nowMinutes }
        return overdue ?: pending.first()
    }

    fun isOverdue(medicine: Medicine, currentHour: Int, currentMinute: Int): Boolean {
        return (medicine.timeHour * 60 + medicine.timeMinute) <= (currentHour * 60 + currentMinute)
    }
}
