package com.example.timeapk.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderSanitizerTest {

    @Test
    fun sanitizeRemindDaysBefore_clampsToValidRange() {
        assertEquals(0, sanitizeRemindDaysBefore(-10))
        assertEquals(3650, sanitizeRemindDaysBefore(99999))
    }

    @Test
    fun sanitizeReminderTimeMinutesOfDay_clampsToValidRange() {
        assertEquals(0, sanitizeReminderTimeMinutesOfDay(-1))
        assertEquals(1439, sanitizeReminderTimeMinutesOfDay(1440))
        assertEquals(1439, sanitizeReminderTimeMinutesOfDay(9999))
    }

    @Test
    fun sanitizedReminderConfig_trimsLeadDaysAndAlignsRemindDaysBefore() {
        val raw = Event(
            title = "Trim test",
            date = 0L,
            category = CATEGORY_OTHER,
            remindDaysBefore = -3,
            remindLeadDays = " 1 , 7 , 7 , invalid ",
            reminderTimeMinutesOfDay = 9 * 60
        )

        val sanitized = raw.sanitizedReminderConfig()

        assertEquals(7, sanitized.remindDaysBefore)
        assertEquals("7,1", sanitized.remindLeadDays)
    }
}
