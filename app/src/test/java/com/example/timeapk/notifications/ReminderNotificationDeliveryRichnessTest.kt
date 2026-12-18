package com.example.timeapk.notifications

import com.example.timeapk.data.CATEGORY_ANNIVERSARY
import com.example.timeapk.data.Event
import com.example.timeapk.data.REPEAT_NONE
import com.example.timeapk.data.REPEAT_YEARLY
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderNotificationDeliveryRichnessTest {

    private val today = LocalDate.of(2026, 12, 18)

    private fun eventOn(
        date: LocalDate,
        repeatType: String = REPEAT_NONE,
        isArchived: Boolean = false
    ): Event = Event(
        id = 42,
        title = "Lantern Festival",
        date = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        category = CATEGORY_ANNIVERSARY,
        repeatType = repeatType,
        isArchived = isArchived
    )

    @Test
    fun shouldOfferArchiveAction_onlyForPastNonRepeatingUnarchivedEvents() {
        assertTrue(
            ReminderNotificationDelivery.shouldOfferArchiveAction(
                eventOn(today.minusDays(1), repeatType = REPEAT_NONE, isArchived = false),
                today
            )
        )
        assertFalse(
            ReminderNotificationDelivery.shouldOfferArchiveAction(
                eventOn(today, repeatType = REPEAT_NONE, isArchived = false),
                today
            )
        )
        assertFalse(
            ReminderNotificationDelivery.shouldOfferArchiveAction(
                eventOn(today.minusDays(1), repeatType = REPEAT_YEARLY, isArchived = false),
                today
            )
        )
        assertFalse(
            ReminderNotificationDelivery.shouldOfferArchiveAction(
                eventOn(today.minusDays(1), repeatType = REPEAT_NONE, isArchived = true),
                today
            )
        )
        assertFalse(ReminderNotificationDelivery.shouldOfferArchiveAction(null, today))
    }

    @Test
    fun buildGroupSummaryLines_trimsDropsBlanksAndCapsAtFive() {
        val lines = ReminderNotificationDelivery.buildGroupSummaryLines(
            listOf("  Birthday ", "", "   ", "Anniversary", "Exam", "Trip", "Meeting", "Extra")
        )
        assertEquals(listOf("Birthday", "Anniversary", "Exam", "Trip", "Meeting"), lines)
    }

    @Test
    fun buildSnoozeWorkData_roundTripsAllFields() {
        val data = ReminderNotificationActionReceiver.buildSnoozeWorkData(
            eventId = 19,
            title = "Tea Tasting",
            isMilestone = true,
            daysLeft = 3,
            milestoneLabel = "100-day mark",
            milestoneDays = 100L,
            milestoneYears = null
        )

        assertEquals(19, data.getInt(ReminderNotificationActionReceiver.EXTRA_EVENT_ID, -1))
        assertEquals("Tea Tasting", data.getString(ReminderNotificationActionReceiver.EXTRA_TITLE))
        assertTrue(data.getBoolean(ReminderNotificationActionReceiver.EXTRA_IS_MILESTONE, false))
        assertEquals(3, data.getInt(ReminderNotificationActionReceiver.EXTRA_DAYS_LEFT, -1))
        assertEquals("100-day mark", data.getString(ReminderNotificationActionReceiver.EXTRA_MILESTONE_LABEL))
        assertEquals(100L, data.getLong(ReminderNotificationActionReceiver.EXTRA_MILESTONE_DAYS, -1L))
        assertEquals(-1, data.getInt(ReminderNotificationActionReceiver.EXTRA_MILESTONE_YEARS, -1))
    }

    @Test
    fun deliveryUsesRichNotificationMetadataActionsAndInboxSummary() {
        val delivery = listOf(
            File("src/main/java/com/example/timeapk/notifications/ReminderNotificationDelivery.kt"),
            File("app/src/main/java/com/example/timeapk/notifications/ReminderNotificationDelivery.kt")
        ).first(File::exists).readText(Charsets.UTF_8)

        assertTrue(delivery.contains("0xFFA3462A.toInt()"))
        assertTrue(delivery.contains("channel.description = channelDescription") || delivery.contains("description = channelDescription"))
        assertTrue(delivery.contains("setLargeIcon("))
        assertTrue(delivery.contains("setSubText("))
        assertTrue(delivery.contains("notification_action_snooze_1h"))
        assertTrue(delivery.contains("notification_action_share"))
        assertTrue(delivery.contains("notification_action_archive"))
        assertTrue(delivery.contains("NotificationCompat.InboxStyle()"))
        assertFalse(delivery.contains("notification_action_view"))
    }
}
