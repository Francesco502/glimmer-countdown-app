package com.example.timeapk.notifications

import android.content.ContentValues
import android.provider.CalendarContract
import com.example.timeapk.data.Event
import kotlinx.coroutines.CancellationException

internal fun isManagedReminderMetadataKind(kind: String?): Boolean {
    return kind == null || kind == "reminder_v2" || kind == "reminder_rrule_v2"
}

internal data class CalendarEventTiming(
    val dtEndMillis: Long?,
    val duration: String?,
    val rrule: String?
)

internal fun resolveCalendarEventTiming(
    triggerAtMillis: Long,
    rrule: String?
): CalendarEventTiming {
    return if (!rrule.isNullOrBlank()) {
        CalendarEventTiming(
            dtEndMillis = null,
            duration = "PT1H",
            rrule = rrule
        )
    } else {
        CalendarEventTiming(
            dtEndMillis = triggerAtMillis + 60 * 60 * 1000L,
            duration = null,
            rrule = null
        )
    }
}

internal fun ContentValues.applyCalendarEventTiming(
    triggerAtMillis: Long,
    rrule: String?
) {
    val timing = resolveCalendarEventTiming(triggerAtMillis, rrule)
    put(CalendarContract.Events.DTSTART, triggerAtMillis)
    if (timing.dtEndMillis != null) {
        put(CalendarContract.Events.DTEND, timing.dtEndMillis)
        putNull(CalendarContract.Events.DURATION)
        putNull(CalendarContract.Events.RRULE)
    } else {
        putNull(CalendarContract.Events.DTEND)
        put(CalendarContract.Events.DURATION, timing.duration)
        put(CalendarContract.Events.RRULE, timing.rrule)
    }
}

internal data class ExistingReminderEntry(
    val calendarEventId: Long,
    val key: String?,
    val calendarId: Long? = null
)

internal data class ReminderDiscoveryDescriptionCandidate(
    val calendarEventId: Long,
    val description: String,
    val calendarId: Long? = null
)

internal data class ReminderDiscoveryMetadataCandidate(
    val calendarEventId: Long,
    val kind: String?,
    val occurrenceEpochDay: Long?,
    val daysLeft: Int?,
    val calendarId: Long? = null
)

internal sealed interface ReminderDiscoveryResult {
    data class Success(val entries: List<ExistingReminderEntry>) : ReminderDiscoveryResult
    data class Failure(val error: String) : ReminderDiscoveryResult
}

internal fun providerDiscoveryFailureMessage(error: Throwable): String =
    error.message
        ?.takeIf(String::isNotBlank)
        ?.take(180)
        ?: "Calendar provider discovery failed"

internal fun executeCalendarMetadataWrite(
    write: () -> Boolean,
    onPermissionFailure: (SecurityException) -> Unit,
    onProviderFailure: (Throwable) -> Unit
): Boolean = try {
    write()
} catch (permission: SecurityException) {
    onPermissionFailure(permission)
    false
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (t: Throwable) {
    onProviderFailure(t)
    false
}

internal fun discoverExistingReminderEntries(
    readGranted: Boolean,
    queryDescriptionCandidates: () -> List<ReminderDiscoveryDescriptionCandidate>?,
    queryMetadataCandidates: () -> List<ReminderDiscoveryMetadataCandidate>?,
    eventId: Int
): ReminderDiscoveryResult {
    if (!readGranted) {
        return ReminderDiscoveryResult.Failure("Calendar read permission required")
    }
    return try {
        val descriptions = queryDescriptionCandidates()
            ?: return ReminderDiscoveryResult.Failure("Calendar events query returned no cursor")
        val metadata = queryMetadataCandidates()
            ?: return ReminderDiscoveryResult.Failure(
                "Calendar extended-properties query returned no cursor"
            )
        val entries = mutableListOf<ExistingReminderEntry>()
        descriptions.forEach { candidate ->
            if (
                ScheduleSyncManager.isManagedCalendarDescriptionForEvent(
                    description = candidate.description,
                    eventId = eventId,
                    includeReminders = true,
                    includeMilestones = false
                )
            ) {
                entries += ExistingReminderEntry(
                    calendarEventId = candidate.calendarEventId,
                    key = ScheduleSyncManager.reminderKeyFromDescription(candidate.description),
                    calendarId = candidate.calendarId
                )
            }
        }
        metadata.forEach { candidate ->
            if (entries.any { it.calendarEventId == candidate.calendarEventId }) return@forEach
            if (!isManagedReminderMetadataKind(candidate.kind)) return@forEach
            val key = if (candidate.occurrenceEpochDay != null && candidate.daysLeft != null) {
                ScheduleSyncManager.buildReminderEntryKey(
                    occurrenceEpochDay = candidate.occurrenceEpochDay,
                    daysLeft = candidate.daysLeft,
                    useRRule = candidate.kind == "reminder_rrule_v2"
                )
            } else {
                null
            }
            entries += ExistingReminderEntry(
                calendarEventId = candidate.calendarEventId,
                key = key,
                calendarId = candidate.calendarId
            )
        }
        ReminderDiscoveryResult.Success(entries)
    } catch (_: SecurityException) {
        ReminderDiscoveryResult.Failure("Calendar permission denied")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (t: Throwable) {
        ReminderDiscoveryResult.Failure(providerDiscoveryFailureMessage(t))
    }
}

internal fun syncAfterReminderDiscovery(
    event: Event,
    lastSyncAt: Long,
    discovery: ReminderDiscoveryResult,
    sync: (List<ExistingReminderEntry>) -> ScheduleSyncManager.ScheduleSyncResult
): ScheduleSyncManager.ScheduleSyncResult = when (discovery) {
    is ReminderDiscoveryResult.Success -> sync(discovery.entries)
    is ReminderDiscoveryResult.Failure -> ScheduleSyncManager.ScheduleSyncResult(
        primaryScheduleEventId = event.scheduleEventId,
        targetCalendarId = event.targetCalendarId,
        lastSyncAt = lastSyncAt,
        error = discovery.error
    )
}

internal sealed interface WritableCalendarDiscoveryResult {
    data class Success(
        val calendars: List<ScheduleSyncManager.CalendarOption>
    ) : WritableCalendarDiscoveryResult

    data class Failure(val error: String) : WritableCalendarDiscoveryResult
}

internal fun discoverWritableCalendars(
    queryDetailed: () -> List<ScheduleSyncManager.CalendarOption>?,
    queryLegacy: () -> List<ScheduleSyncManager.CalendarOption>?
): WritableCalendarDiscoveryResult {
    return try {
        val detailed = queryDetailed()
            ?: return WritableCalendarDiscoveryResult.Failure(
                "Calendar query returned no cursor"
            )
        if (detailed.isNotEmpty()) {
            WritableCalendarDiscoveryResult.Success(detailed)
        } else {
            val legacy = queryLegacy()
                ?: return WritableCalendarDiscoveryResult.Failure(
                    "Calendar query returned no cursor"
                )
            WritableCalendarDiscoveryResult.Success(legacy)
        }
    } catch (_: SecurityException) {
        WritableCalendarDiscoveryResult.Failure("Calendar permission denied")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (t: Throwable) {
        WritableCalendarDiscoveryResult.Failure(providerDiscoveryFailureMessage(t))
    }
}

internal fun syncAfterWritableCalendarDiscovery(
    event: Event,
    preferredCalendarId: Long?,
    lastSyncAt: Long,
    discovery: WritableCalendarDiscoveryResult,
    onNoWritableCalendar: () -> ScheduleSyncManager.ScheduleSyncResult,
    onWritableCalendar: (Long) -> ScheduleSyncManager.ScheduleSyncResult
): ScheduleSyncManager.ScheduleSyncResult = when (discovery) {
    is WritableCalendarDiscoveryResult.Failure -> ScheduleSyncManager.ScheduleSyncResult(
        primaryScheduleEventId = event.scheduleEventId,
        targetCalendarId = event.targetCalendarId,
        lastSyncAt = lastSyncAt,
        error = discovery.error
    )

    is WritableCalendarDiscoveryResult.Success -> {
        val writableIds = discovery.calendars.mapTo(mutableSetOf()) { it.id }
        val resolvedCalendarId = preferredCalendarId?.takeIf { it in writableIds }
            ?: event.targetCalendarId?.takeIf { it in writableIds }
            ?: discovery.calendars.firstOrNull()?.id
        if (resolvedCalendarId == null) {
            onNoWritableCalendar()
        } else {
            onWritableCalendar(resolvedCalendarId)
        }
    }
}
