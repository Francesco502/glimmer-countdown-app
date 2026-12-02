package com.example.timeapk.ui.utils

import com.example.timeapk.data.CATEGORY_OTHER
import com.example.timeapk.data.Event
import com.example.timeapk.data.REPEAT_YEARLY
import com.example.timeapk.ui.home.EventUiState
import com.example.timeapk.ui.home.calendarOccurrencesForMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Locale

class LunarEventUtilsTest {

    @Test
    fun nextLunarOccurrence_beforeLunarNewYear_searchesCurrentLunarYear() {
        val origin = LocalDate.of(1996, 1, 25) // lunar 1995-12-06
        val pivot = LocalDate.of(2026, 1, 20) // still lunar year 2025

        val actual = getNextLunarOccurrence(origin, pivot)

        assertEquals(LocalDate.of(2026, 1, 24), actual)
    }

    @Test
    fun previousLunarOccurrence_beforeLunarNewYear_usesCurrentLunarYear() {
        val origin = LocalDate.of(1996, 1, 25)
        val pivot = LocalDate.of(2026, 1, 20)

        assertEquals(LocalDate.of(2025, 1, 5), getPreviousLunarOccurrence(origin, pivot))
    }

    @Test
    fun nextLunarOccurrence_onOccurrenceDay_returnsPivotDay() {
        val origin = LocalDate.of(1996, 1, 25)
        val pivot = LocalDate.of(2026, 1, 24)

        assertEquals(pivot, getNextLunarOccurrence(origin, pivot))
    }

    @Test
    fun nextLunarOccurrence_afterCurrentOccurrence_crossesGregorianYear() {
        val origin = LocalDate.of(1996, 1, 25) // lunar 1995-12-06
        val pivot = LocalDate.of(2026, 1, 25)

        assertEquals(LocalDate.of(2027, 1, 13), getNextLunarOccurrence(origin, pivot))
    }

    @Test
    fun englishLunarDate_usesLocalizedGanzhiAndNumericMonthDay() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)

            val actual = formatLunarDateString(LocalDate.of(2026, 7, 20))

            assertEquals("Ganzhi Bing-Wu · Lunar month 6, day 7", actual)
            assertFalse("English lunar text must not contain Han characters", Regex("\\p{IsHan}").containsMatchIn(actual))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun nextLunarOccurrence_lunarDec30_clampsTo29thInShortYear() {
        val origin = LocalDate.of(2024, 2, 9) // Lunar 2023-12-30

        assertEquals(
            LocalDate.of(2025, 1, 28), // Lunar 2024-12-29 (12th month has 29 days)
            getNextLunarOccurrence(origin, LocalDate.of(2025, 1, 1))
        )
        assertEquals(
            LocalDate.of(2030, 2, 2), // Returns to Lunar 12/30 when next full 30-day 12th month occurs
            getNextLunarOccurrence(origin, LocalDate.of(2030, 1, 1))
        )
    }

    @Test
    fun previousLunarOccurrence_lunarDec30_clampsTo29thInShortYear() {
        val origin = LocalDate.of(2024, 2, 9) // Lunar 2023-12-30

        assertEquals(
            LocalDate.of(2025, 1, 28), // Lunar 2024-12-29
            getPreviousLunarOccurrence(origin, LocalDate.of(2025, 2, 1))
        )
    }

    @Test
    fun lunarElapsedPeriod_lunarDec30_countsShortYearAnniversary() {
        val origin = LocalDate.of(2024, 2, 9)

        assertEquals(
            Period.of(1, 0, 0),
            getLunarElapsedPeriod(origin, LocalDate.of(2025, 1, 28))
        )
    }

    @Test
    fun calendarMonthOccurrences_lunarDec30_includesShortYearLastDay() {
        val origin = LocalDate.of(2024, 2, 9)
        val originMillis = origin.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val eventState = EventUiState(
            event = Event(
                id = 1,
                title = "New Year's Eve",
                date = originMillis,
                category = CATEGORY_OTHER,
                repeatType = REPEAT_YEARLY,
                isLunar = true
            ),
            daysRemaining = 0L,
            isPast = false,
            nextOccurrenceDate = origin
        )

        val occurrences = calendarOccurrencesForMonth(
            events = listOf(eventState),
            month = YearMonth.of(2025, 1)
        )

        assertEquals(listOf(LocalDate.of(2025, 1, 28)), occurrences.map { it.date })
    }
}
