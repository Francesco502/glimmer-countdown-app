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

internal data class ReconciledReminderEntryInput(
    val key: String,
    val triggerAtMillis: Long
)

internal fun reconcileReminderSeriesEntries(
    event: Event,
    targetCalendarId: Long,
    expectedEntries: List<ReconciledReminderEntryInput>,
    existingEntries: List<ExistingReminderEntry>,
    lastSyncAt: Long,
    upsertEntry: (entry: ReconciledReminderEntryInput, reusableSameCalendarId: Long?) -> Long?,
    cleanupSeries: (expectedEntriesPresent: Boolean, staleIds: Set<Long>) -> CalendarCleanupResult,
    onAllNewEntriesFailedWithoutPreservedExisting: () -> ScheduleSyncManager.ScheduleSyncResult
): ScheduleSyncManager.ScheduleSyncResult {
    var failedEntries = 0
    val existingByKey = existingEntries.mapNotNull { entry ->
        entry.key?.let { key -> key to entry }
    }.toMap()
    val allExistingIds = existingEntries.map { it.calendarEventId }.toMutableSet()
    val usedIds = mutableSetOf<Long>()
    var primaryId: Long? = null
    var preservedFallbackId: Long? = null
    var preservedFallbackCalendarId: Long? = null

    expectedEntries.sortedBy { it.triggerAtMillis }.forEach { entry ->
        val existingEntry = existingByKey[entry.key]
        val reusableSameCalendarId = if (
            existingEntry != null &&
            existingEntry.calendarId == targetCalendarId
        ) {
            existingEntry.calendarEventId
        } else {
            null
        }
        val syncedId = upsertEntry(entry, reusableSameCalendarId)
        if (syncedId != null) {
            usedIds += syncedId
            if (primaryId == null) {
                primaryId = syncedId
            }
        } else {
            failedEntries += 1
            if (existingEntry != null) {
                // Keep the previous working entry intact when migration or update fails.
                usedIds += existingEntry.calendarEventId
                if (preservedFallbackId == null) {
                    preservedFallbackId = existingEntry.calendarEventId
                    preservedFallbackCalendarId = existingEntry.calendarId
                }
            }
        }
    }

    val cleanupResult = cleanupSeries(
        expectedEntries.isNotEmpty(),
        allExistingIds - usedIds
    )
    if (!cleanupResult.isSuccess) {
        return ScheduleSyncManager.scheduleSyncResultAfterCleanup(
            event = event,
            primaryScheduleEventId = primaryId ?: preservedFallbackId,
            targetCalendarId = if (primaryId != null) {
                targetCalendarId
            } else {
                preservedFallbackCalendarId ?: targetCalendarId
            },
            lastSyncAt = lastSyncAt,
            cleanupResult = cleanupResult,
            baseError = if (failedEntries > 0) "$failedEntries calendar entry sync(s) failed" else null
        )
    }

    if (expectedEntries.isNotEmpty() && primaryId == null) {
        if (preservedFallbackId != null) {
            return ScheduleSyncManager.ScheduleSyncResult(
                primaryScheduleEventId = preservedFallbackId,
                targetCalendarId = preservedFallbackCalendarId ?: event.targetCalendarId,
                lastSyncAt = lastSyncAt,
                error = "$failedEntries calendar entry sync(s) failed"
            )
        }
        return onAllNewEntriesFailedWithoutPreservedExisting()
    }

    val partialFailureError = if (failedEntries > 0) {
        "$failedEntries calendar entry sync(s) failed"
    } else {
        null
    }
    return ScheduleSyncManager.scheduleSyncResultAfterCleanup(
        event = event,
        primaryScheduleEventId = primaryId,
        targetCalendarId = targetCalendarId.takeIf { expectedEntries.isNotEmpty() },
        lastSyncAt = lastSyncAt,
        cleanupResult = cleanupResult,
        baseError = partialFailureError
    )
}

internal fun buildReminderMetadataCandidatesFromActive(
    activeCalendarByEventId: Map<Long, Long?>?,
    loadPropertiesByEventId: (List<Long>) -> Map<Long, Map<String, String>>?
): List<ReminderDiscoveryMetadataCandidate>? {
    val activeMap = activeCalendarByEventId ?: return null
    val activeIds = activeMap.keys.toList()
    if (activeIds.isEmpty()) return emptyList()
    val propsByEventId = loadPropertiesByEventId(activeIds) ?: return null
    return propsByEventId.map { (candidateId, properties) ->
        ReminderDiscoveryMetadataCandidate(
            calendarEventId = candidateId,
            kind = properties["timeapk_kind"],
            occurrenceEpochDay = properties["timeapk_occ_epoch_day"]?.toLongOrNull(),
            daysLeft = properties["timeapk_days_left"]?.toIntOrNull(),
            calendarId = activeMap[candidateId]
        )
    }
}

internal data class LegacyReminderInsertOutcome(
    val insertedIds: List<Long>,
    val failedCount: Int
)

internal fun scheduleSyncResultAfterLegacyInsert(
    event: Event,
    targetCalendarId: Long,
    lastSyncAt: Long,
    outcome: LegacyReminderInsertOutcome,
    cleanupResult: CalendarCleanupResult
): ScheduleSyncManager.ScheduleSyncResult? {
    val primaryId = outcome.insertedIds.firstOrNull() ?: return null
    val partialError = if (outcome.failedCount > 0) {
        "${outcome.failedCount} calendar entry sync(s) failed"
    } else {
        null
    }
    return ScheduleSyncManager.scheduleSyncResultAfterCleanup(
        event = event,
        primaryScheduleEventId = primaryId,
        targetCalendarId = targetCalendarId,
        lastSyncAt = lastSyncAt,
        cleanupResult = cleanupResult,
        baseError = partialError
    )
}
