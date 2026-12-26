package com.example.ui.viewmodel

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

object ListeningStatsCalculator {
    fun dayKeyForTimestamp(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(timestampMs))
    }

    /**
     * Returns the 7 yyyy-MM-dd date keys from Monday (index 0) through Sunday (index 6)
     * for the calendar week containing [nowMs].
     */
    fun currentWeekDayKeys(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            timeInMillis = nowMs
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val offsetFromMonday = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        cal.add(Calendar.DAY_OF_YEAR, -offsetFromMonday)

        return List(7) { dayIndex ->
            val key = dayKeyForTimestamp(cal.timeInMillis, timeZone)
            if (dayIndex < 6) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            key
        }
    }

    /**
     * Computes real listened minutes per day (Mon..Sun) and the formatted weekly total ("Xh Ym").
     */
    fun computeWeeklyStats(
        dailyMinutes: Map<String, Float>,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<List<Int>, String> {
        val weekKeys = currentWeekDayKeys(nowMs, timeZone)
        val minutesPerDay = weekKeys.map { key ->
            val raw = dailyMinutes[key] ?: 0f
            raw.coerceAtLeast(0f).roundToInt()
        }
        val total = minutesPerDay.sum()
        return minutesPerDay to "${total / 60}h ${total % 60}m"
    }

    /**
     * Computes unique calendar days with listening activity.
     */
    fun computeUniqueDaysListened(
        dailyMinutes: Map<String, Float>,
        historyTimestampsMs: List<Long>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val uniqueDays = mutableSetOf<String>()
        dailyMinutes.forEach { (dateKey, mins) ->
            if (dateKey.isNotBlank() && mins > 0f) {
                uniqueDays.add(dateKey)
            }
        }
        historyTimestampsMs.forEach { ts ->
            if (ts > 0L) {
                uniqueDays.add(dayKeyForTimestamp(ts, timeZone))
            }
        }
        return uniqueDays.size
    }
}
