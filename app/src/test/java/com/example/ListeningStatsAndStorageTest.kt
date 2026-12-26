package com.example

import com.example.data.repository.DownloadManager
import com.example.ui.viewmodel.ListeningStatsCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class ListeningStatsAndStorageTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun timestampUtc(year: Int, monthZeroBased: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance(utc, Locale.US).apply {
            set(year, monthZeroBased, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `computeUniqueDaysListened counts unique calendar days rather than episode count`() {
        val day1Morning = timestampUtc(2025, Calendar.MARCH, 10, 9)
        val day1Afternoon = timestampUtc(2025, Calendar.MARCH, 10, 15)
        val day1Evening = timestampUtc(2025, Calendar.MARCH, 10, 21)
        val day2 = timestampUtc(2025, Calendar.MARCH, 11, 10)

        val dailyMap = mapOf(
            "2025-03-10" to 45.0f,
            "2025-03-12" to 12.5f,
            "2025-03-13" to 0f // zero minutes should not count as listened day
        )

        val uniqueDays = ListeningStatsCalculator.computeUniqueDaysListened(
            dailyMinutes = dailyMap,
            historyTimestampsMs = listOf(day1Morning, day1Afternoon, day1Evening, day2),
            timeZone = utc
        )

        // Unique active days: 2025-03-10, 2025-03-11 (from history), 2025-03-12 (from dailyMap)
        assertEquals(3, uniqueDays)
    }

    @Test
    fun `currentWeekDayKeys always aligns Monday to Sunday even when now is Sunday`() {
        // 2025-03-16 is a Sunday
        val sundayMs = timestampUtc(2025, Calendar.MARCH, 16, 18)
        val weekKeys = ListeningStatsCalculator.currentWeekDayKeys(sundayMs, utc)

        assertEquals(
            listOf(
                "2025-03-10", // Mon
                "2025-03-11", // Tue
                "2025-03-12", // Wed
                "2025-03-13", // Thu
                "2025-03-14", // Fri
                "2025-03-15", // Sat
                "2025-03-16"  // Sun
            ),
            weekKeys
        )
    }

    @Test
    fun `computeWeeklyStats sums only real listened minutes in current Mon-Sun week`() {
        val wednesdayMs = timestampUtc(2025, Calendar.MARCH, 12, 14)
        val dailyMinutes = mapOf(
            "2025-03-09" to 120f, // previous week Sunday - excluded
            "2025-03-10" to 30.4f, // Mon -> 30
            "2025-03-11" to 45.6f, // Tue -> 46
            "2025-03-12" to 15.0f, // Wed -> 15
            "2025-03-15" to 60.0f  // Sat -> 60
        )

        val (bars, label) = ListeningStatsCalculator.computeWeeklyStats(
            dailyMinutes = dailyMinutes,
            nowMs = wednesdayMs,
            timeZone = utc
        )

        assertEquals(listOf(30, 46, 15, 0, 0, 60, 0), bars)
        // Total = 30 + 46 + 15 + 60 = 151 mins = 2h 31m
        assertEquals("2h 31m", label)
    }

    @Test
    fun `formatStorageSize formats bytes into KB, MB and GB accurately`() {
        assertEquals("0 MB", DownloadManager.formatStorageSize(0L))
        assertEquals("64 KB", DownloadManager.formatStorageSize(64 * 1024L))
        assertEquals("0.5 MB", DownloadManager.formatStorageSize(512 * 1024L))
        assertEquals("12.5 MB", DownloadManager.formatStorageSize((12.5 * 1024 * 1024).toLong()))
        assertEquals("1.50 GB", DownloadManager.formatStorageSize((1.5 * 1024 * 1024 * 1024).toLong()))
    }
}
