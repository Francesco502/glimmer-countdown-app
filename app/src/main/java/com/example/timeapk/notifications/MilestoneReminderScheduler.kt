package com.example.timeapk.notifications

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.timeapk.LocaleUtils
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.Event
import com.example.timeapk.data.REPEAT_NONE
import com.example.timeapk.data.REPEAT_YEARLY
import com.example.timeapk.data.sanitizeReminderTimeMinutesOfDay
import com.example.timeapk.ui.home.getMilestoneLabel
import com.example.timeapk.ui.home.MilestoneReason
import com.example.timeapk.ui.home.upcomingAnniversaryMilestones
import com.example.timeapk.data.CATEGORY_BIRTHDAY
import com.example.timeapk.ui.utils.eventDateToLocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap

internal const val MILESTONE_REMIND_TAG = "milestone_remind"
private const val MILESTONE_WORK_PREFIX = "milestone_event_"
private const val TAG = "MilestoneScheduler"
private const val MILESTONE_ERROR_PREFIX = "[Milestone] "
internal const val EVENT_CHANGED_DURING_SCHEDULE_SYNC = "Event changed during schedule sync"
private val milestoneEventSyncLocks = ConcurrentHashMap<Int, Mutex>()
private val SMART_MILESTONE_REMIND_VALUES = listOf(
    1L, 3L, 7L, 14L, 30L, 60L, 90L, 100L, 180L, 365L, 520L, 730L, 1000L
)

internal data class MilestoneReminderPlan(
    val milestoneValue: Long,
    val remindAtMillis: Long,
    val milestoneReason: MilestoneReason? = null,
    val milestoneYears: Int? = null
)

internal enum class MilestoneSyncOrigin {
    CALLER,
    WORKER_AFTER_NOTIFICATION
}

internal data class MilestoneRescheduleResult(val error: String?) {
    val isSuccess: Boolean
        get() = error.isNullOrBlank()
}

internal data class MilestoneCalendarInsertionAttempt(
    val result: ScheduleSyncManager.MilestoneScheduleSyncResult,
    val providerEventMayExist: Boolean
)

internal suspend fun <T> withMilestoneEventSyncLock(
    eventId: Int,
    transaction: suspend () -> T
): T = milestoneEventSyncLocks.getOrPut(eventId) { Mutex() }.withLock {
    transaction()
}

internal suspend fun insertMilestoneWithDurableOwnership(
    markPendingDurably: () -> Boolean,
    clearPendingDurably: () -> Boolean,
    transitionInflightToActiveDurably: () -> Boolean,
    restoreInflightDurably: () -> Boolean,
    insertion: suspend () -> MilestoneCalendarInsertionAttempt,
    insertionFailure: (Throwable) -> ScheduleSyncManager.MilestoneScheduleSyncResult,
    registryFailure: () -> ScheduleSyncManager.MilestoneScheduleSyncResult
): ScheduleSyncManager.MilestoneScheduleSyncResult {
    if (!markPendingDurably()) return registryFailure()
    val attempt = try {
        insertion()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (t: Throwable) {
        return insertionFailure(t)
    }
    if (attempt.result.scheduleEventId == null && !attempt.providerEventMayExist) {
        if (!clearPendingDurably()) return registryFailure()
    } else if (attempt.result.scheduleEventId != null) {
        if (!transitionInflightToActiveDurably()) {
            restoreInflightDurably()
            return registryFailure()
        }
    }
    return attempt.result
}

internal fun shouldCancelMilestoneWorkBeforeSync(origin: MilestoneSyncOrigin): Boolean =
    origin != MilestoneSyncOrigin.WORKER_AFTER_NOTIFICATION

internal fun mergeScheduleSyncErrors(vararg errors: String?): String? = errors
    .asSequence()
    .filterNotNull()
    .flatMap { it.split("; ").asSequence() }
    .map(String::trim)
    .filter(String::isNotBlank)
    .distinct()
    .joinToString("; ")
    .ifBlank { null }

internal fun mergeMilestoneScheduleError(
    existingError: String?,
    milestoneError: String?
): String? {
    val nonMilestoneComponents = existingError
        ?.split("; ")
        .orEmpty()
        .map(String::trim)
        .filter { it.isNotBlank() && !it.startsWith(MILESTONE_ERROR_PREFIX) }
    val taggedMilestoneError = milestoneError
        ?.removePrefix(MILESTONE_ERROR_PREFIX)
        ?.trim()
        ?.takeIf(String::isNotBlank)
        ?.let { "$MILESTONE_ERROR_PREFIX$it" }
    return (nonMilestoneComponents + listOfNotNull(taggedMilestoneError))
        .distinct()
        .joinToString("; ")
        .ifBlank { null }
}

internal fun eventAfterMilestoneScheduleSyncAttempt(
    event: Event,
    result: ScheduleSyncManager.MilestoneScheduleSyncResult?
): Event {
    if (result == null) return event
    val targetCalendarId = result.targetCalendarId ?: event.targetCalendarId
    val mergedError = mergeMilestoneScheduleError(event.lastScheduleSyncError, result.error)
    val shouldStampSyncTime =
        event.lastScheduleSyncAt == null ||
            targetCalendarId != event.targetCalendarId ||
            mergedError != event.lastScheduleSyncError
    return event.copy(
        targetCalendarId = targetCalendarId,
        lastScheduleSyncAt = if (shouldStampSyncTime) result.lastSyncAt else event.lastScheduleSyncAt,
        lastScheduleSyncError = mergedError
    )
}

internal fun requestMilestoneScheduleRetryOnFailure(
    error: String?,
    enqueueRetry: () -> Unit
): Boolean {
    if (error.isNullOrBlank()) return false
    enqueueRetry()
    return true
}

internal fun milestoneRescheduleResult(errors: Iterable<String?>): MilestoneRescheduleResult =
    MilestoneRescheduleResult(mergeScheduleSyncErrors(*errors.toList().toTypedArray()))

internal fun enqueueMilestoneScheduleRetry(context: Context) {
    RescheduleAllWorker.enqueue(context, "manual_milestone_schedule_retry")
}

fun cancelMilestoneReminders(context: android.content.Context, eventId: Int) {
    val wm = WorkManager.getInstance(context)
    wm.cancelUniqueWork("$MILESTONE_WORK_PREFIX$eventId")
    wm.cancelUniqueWork("$MILESTONE_EXACT_FOLLOW_UP_WORK_PREFIX$eventId")
    wm.cancelAllWorkByTag("${MILESTONE_REMIND_TAG}_$eventId")
    ExactReminderAlarms.cancel(context, ExactAlarmKind.MILESTONE_REMINDER, eventId)
}

fun cancelAllMilestoneReminders(context: android.content.Context) {
    WorkManager.getInstance(context).cancelAllWorkByTag(MILESTONE_REMIND_TAG)
    ExactReminderAlarms.cancelAllMilestones(context)
}

internal fun shouldClearCalendarBeforeMilestoneSync(
    calendarCleanupHandledExternally: Boolean
): Boolean = !calendarCleanupHandledExternally

internal suspend fun syncMilestoneCalendarReplacement(
    cleanup: suspend () -> CalendarCleanupResult,
    onCleanupFailure: suspend (CalendarCleanupResult) -> ScheduleSyncManager.MilestoneScheduleSyncResult?,
    replacement: suspend () -> ScheduleSyncManager.MilestoneScheduleSyncResult?
): ScheduleSyncManager.MilestoneScheduleSyncResult? {
    val cleanupResult = cleanup()
    return if (cleanupResult.isSuccess) {
        replacement()
    } else {
        onCleanupFailure(cleanupResult)
    }
}

internal suspend fun syncMilestoneReminderForEvent(
    application: Application,
    event: Event,
    calendarCleanupHandledExternally: Boolean = false,
    origin: MilestoneSyncOrigin = MilestoneSyncOrigin.CALLER,
    persistScheduleStatus: Boolean = true
): ScheduleSyncManager.MilestoneScheduleSyncResult? {
    val app = application as? TimeApplication ?: return null
    val context = application
    return withMilestoneEventSyncLock(event.id) {
        if (shouldCancelMilestoneWorkBeforeSync(origin)) {
            cancelMilestoneReminders(context, event.id)
        }

        syncMilestoneCalendarReplacement(
        cleanup = {
            if (shouldClearCalendarBeforeMilestoneSync(calendarCleanupHandledExternally)) {
                clearPendingMilestoneCalendarOwnership(context, event.id)
            } else {
                CalendarCleanupResult.RemovedOrNotPresent
            }
        },
        onCleanupFailure = { cleanupResult ->
            val failure = ScheduleSyncManager.MilestoneScheduleSyncResult(
                scheduleEventId = null,
                targetCalendarId = event.targetCalendarId,
                lastSyncAt = System.currentTimeMillis(),
                error = cleanupResult.message ?: "Calendar cleanup failed"
            )
            if (persistScheduleStatus) {
                persistMilestoneScheduleStatus(app, event, failure)
            } else {
                failure
            }
        },
        replacement = {
            val enabled = app.userPrefs.milestoneRemindEnabledFlow.first()
            if (!enabled) {
                clearStaleMilestoneErrorIfNeeded(app, event, persistScheduleStatus)
                return@syncMilestoneCalendarReplacement null
            }

            val daysAhead = app.userPrefs.milestoneRemindDaysAheadFlow.first()
            val remindMinuteOfDay = app.userPrefs.milestoneRemindTimeMinutesOfDayFlow.first()
            val milestones = app.userPrefs.customMilestonesFlow.first()
            val smartMilestonesEnabled = app.userPrefs.smartMilestonesEnabledFlow.first()
            val preferredCalendarId = app.userPrefs.scheduleTargetCalendarIdFlow.first()

            val scheduleResult = scheduleMilestoneReminderForEvent(
                context = context,
                event = event,
                milestones = milestones,
                remindDaysAhead = daysAhead,
                remindMinuteOfDay = remindMinuteOfDay,
                smartMilestonesEnabled = smartMilestonesEnabled,
                targetCalendarId = preferredCalendarId,
                origin = origin
            )
            if (scheduleResult != null) {
                if (persistScheduleStatus) {
                    persistMilestoneScheduleStatus(app, event, scheduleResult)
                } else {
                    scheduleResult
                }
            } else {
                clearStaleMilestoneErrorIfNeeded(app, event, persistScheduleStatus)
                null
            }
        }
        )
    }
}

private suspend fun clearStaleMilestoneErrorIfNeeded(
    app: TimeApplication,
    event: Event,
    persistScheduleStatus: Boolean
) {
    if (!persistScheduleStatus) return
    val clearedError = mergeMilestoneScheduleError(event.lastScheduleSyncError, null)
    if (clearedError != event.lastScheduleSyncError) {
        val clearedEvent = event.copy(lastScheduleSyncError = clearedError)
        runCatching { app.repository.updateScheduleSyncState(event, clearedEvent) }
    }
}

private suspend fun persistMilestoneScheduleStatus(
    app: TimeApplication,
    event: Event,
    scheduleResult: ScheduleSyncManager.MilestoneScheduleSyncResult
): ScheduleSyncManager.MilestoneScheduleSyncResult {
    if (!event.syncToScheduleEnabled && scheduleResult.error.isNullOrBlank()) return scheduleResult

    val updatedEvent = eventAfterMilestoneScheduleSyncAttempt(event, scheduleResult)
    if (updatedEvent != event) {
        try {
            if (!app.repository.updateScheduleSyncState(event, updatedEvent)) {
                Log.w(TAG, "$EVENT_CHANGED_DURING_SCHEDULE_SYNC for eventId=${event.id}; retrying")
                return scheduleResult.copy(
                    error = mergeScheduleSyncErrors(
                        scheduleResult.error,
                        EVENT_CHANGED_DURING_SCHEDULE_SYNC
                    )
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to persist milestone schedule status for eventId=${event.id}", t)
            return scheduleResult.copy(
                error = mergeScheduleSyncErrors(
                    scheduleResult.error,
                    t.message ?: "Schedule state persistence failed"
                )
            )
        }
    }
    if (!scheduleResult.error.isNullOrBlank()) {
        Log.w(TAG, "Milestone schedule sync warning for eventId=${event.id}: ${scheduleResult.error}")
    }
    return scheduleResult
}

internal suspend fun rescheduleMilestoneReminders(application: Application): MilestoneRescheduleResult {
    val app = application as? TimeApplication ?: return MilestoneRescheduleResult(null)
    val enabled = app.userPrefs.milestoneRemindEnabledFlow.first()
    if (!enabled) {
        cancelAllMilestoneReminders(application)
        val cleanup = clearAllPendingMilestoneCalendarOwnership(application)
        val result = milestoneRescheduleResult(listOf(cleanup.message))
        requestMilestoneScheduleRetryOnFailure(result.error) {
            enqueueMilestoneScheduleRetry(application)
        }
        return result
    }

    val legacyCleanup = if (MilestoneCalendarOwnershipStore.hasRecoveryPending(application)) {
        clearAllPendingMilestoneCalendarOwnership(application)
    } else {
        CalendarCleanupResult.RemovedOrNotPresent
    }
    if (!legacyCleanup.isSuccess) {
        val result = milestoneRescheduleResult(listOf(legacyCleanup.message))
        requestMilestoneScheduleRetryOnFailure(result.error) {
            enqueueMilestoneScheduleRetry(application)
        }
        return result
    }

    val events = app.repository.getAllEventsSnapshot()
    val errors = events.map { event ->
        syncMilestoneReminderForEvent(application, event)?.error
    }
    val result = milestoneRescheduleResult(errors)
    requestMilestoneScheduleRetryOnFailure(result.error) {
        enqueueMilestoneScheduleRetry(application)
    }
    return result
}

private suspend fun scheduleMilestoneReminderForEvent(
    context: android.content.Context,
    event: Event,
    milestones: List<Long>,
    remindDaysAhead: Int,
    remindMinuteOfDay: Int,
    smartMilestonesEnabled: Boolean,
    targetCalendarId: Long?,
    origin: MilestoneSyncOrigin = MilestoneSyncOrigin.CALLER
): ScheduleSyncManager.MilestoneScheduleSyncResult? {
    val plan = computeNextMilestoneReminderPlan(
        event = event,
        milestones = milestones,
        remindDaysAhead = remindDaysAhead,
        remindMinuteOfDay = remindMinuteOfDay,
        smartMilestonesEnabled = smartMilestonesEnabled
    ) ?: return null

    val delayMillis = plan.remindAtMillis - System.currentTimeMillis()
    if (delayMillis <= 0) return null

    val localizedContext = LocaleUtils.localizedContext(context)
    val milestoneLabel = getMilestoneLabel(
        localizedContext,
        plan.milestoneValue,
        plan.milestoneReason,
        plan.milestoneYears
    )
    val data: Data = workDataOf(
        MilestoneReminderWorker.KEY_TITLE to event.title,
        MilestoneReminderWorker.KEY_EVENT_ID to event.id,
        MilestoneReminderWorker.KEY_MILESTONE_LABEL to milestoneLabel,
        MilestoneReminderWorker.KEY_DAYS_LEFT to remindDaysAhead,
        MilestoneReminderWorker.KEY_MILESTONE_VALUE to plan.milestoneValue,
        MilestoneReminderWorker.KEY_MILESTONE_YEARS to (plan.milestoneYears ?: 0)
    )
    val armedExact = ExactReminderAlarms.currentPath(context) == ReminderDeliveryPath.EXACT_ALARM &&
        ExactReminderAlarms.schedule(
            context = context,
            kind = ExactAlarmKind.MILESTONE_REMINDER,
            eventId = event.id,
            triggerAtMillis = plan.remindAtMillis,
            payload = data
        )
    if (!armedExact) {
        val request = OneTimeWorkRequestBuilder<MilestoneReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag(MILESTONE_REMIND_TAG)
            .addTag("${MILESTONE_REMIND_TAG}_${event.id}")
            .build()
        val policy = if (origin == MilestoneSyncOrigin.WORKER_AFTER_NOTIFICATION) {
            ExistingWorkPolicy.APPEND_OR_REPLACE
        } else {
            ExistingWorkPolicy.REPLACE
        }
        WorkManager.getInstance(context).enqueueUniqueWork(
            "$MILESTONE_WORK_PREFIX${event.id}",
            policy,
            request
        )
    }

    var milestoneScheduleResult: ScheduleSyncManager.MilestoneScheduleSyncResult? = null
    if (event.syncToScheduleEnabled) {
        val scheduleTitle = if (remindDaysAhead == 0) {
            localizedContext.getString(
                R.string.schedule_milestone_reminder_title_today_format,
                event.title,
                milestoneLabel
            )
        } else {
            localizedContext.resources.getQuantityString(
                R.plurals.schedule_milestone_reminder_title_format,
                remindDaysAhead,
                event.title,
                milestoneLabel,
                remindDaysAhead
            )
        }
        milestoneScheduleResult = insertMilestoneWithDurableOwnership(
            markPendingDurably = {
                MilestoneCalendarOwnershipStore.markPendingDurably(context, event.id)
            },
            clearPendingDurably = {
                MilestoneCalendarOwnershipStore.clearPendingWithoutProviderDurably(context, event.id)
            },
            transitionInflightToActiveDurably = {
                MilestoneCalendarOwnershipStore.transitionInflightToActiveDurably(context, event.id)
            },
            restoreInflightDurably = {
                MilestoneCalendarOwnershipStore.restoreInflightDurably(context, event.id)
            },
            insertion = {
                ScheduleSyncManager.insertMilestoneScheduleReminderAttempt(
                    context = context,
                    eventId = event.id,
                    title = scheduleTitle,
                    description = event.note,
                    triggerAtMillis = plan.remindAtMillis,
                    targetCalendarId = targetCalendarId
                )
            },
            insertionFailure = { throwable ->
                ScheduleSyncManager.MilestoneScheduleSyncResult(
                    scheduleEventId = null,
                    targetCalendarId = targetCalendarId,
                    lastSyncAt = System.currentTimeMillis(),
                    error = (throwable.message ?: "Unknown milestone schedule sync error").take(180)
                )
            },
            registryFailure = {
                ScheduleSyncManager.MilestoneScheduleSyncResult(
                    scheduleEventId = null,
                    targetCalendarId = targetCalendarId,
                    lastSyncAt = System.currentTimeMillis(),
                    error = "Unable to record milestone calendar ownership"
                )
            }
        )
    }
    return milestoneScheduleResult
}

internal fun computeNextMilestoneReminderPlan(
    event: Event,
    milestones: List<Long>,
    remindDaysAhead: Int,
    remindMinuteOfDay: Int,
    smartMilestonesEnabled: Boolean,
    today: LocalDate = LocalDate.now(),
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): MilestoneReminderPlan? {
    if (event.isArchived) return null
    if (event.repeatType != REPEAT_YEARLY && event.repeatType != REPEAT_NONE) return null

    val targetDate = eventDateToLocalDate(event.date)
    val daysSinceEvent = ChronoUnit.DAYS.between(targetDate, today)
    val safeMinutes = sanitizeReminderTimeMinutesOfDay(remindMinuteOfDay)
    val anniversaries = if (smartMilestonesEnabled) event.upcomingAnniversaryMilestones(today) else emptyList()
    val anniversariesByValue = anniversaries.associateBy { ChronoUnit.DAYS.between(targetDate, it.date) }
    val list = (buildMilestonePool(milestones, smartMilestonesEnabled) + anniversariesByValue.keys).distinct().sorted()
    for (milestoneValue in list) {
        if (milestoneValue < daysSinceEvent) continue

        val anniversary = anniversariesByValue[milestoneValue]
        val milestoneDate = anniversary?.date ?: targetDate.plusDays(milestoneValue)
        val remindDate = milestoneDate.minusDays(remindDaysAhead.toLong())
        val remindAt = remindDate
            .atTime(safeMinutes / 60, safeMinutes % 60)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (remindAt <= nowMillis) continue

        return MilestoneReminderPlan(
            milestoneValue = milestoneValue,
            remindAtMillis = remindAt,
            milestoneReason = anniversary?.let {
                if (event.category == CATEGORY_BIRTHDAY) MilestoneReason.BIRTHDAY_YEAR else MilestoneReason.ANNIVERSARY_YEAR
            },
            milestoneYears = anniversary?.years
        )
    }
    return null
}

private fun buildMilestonePool(milestones: List<Long>, smartMilestonesEnabled: Boolean): List<Long> {
    val base = milestones.filter { it > 0 }
    return if (smartMilestonesEnabled) {
        (base + SMART_MILESTONE_REMIND_VALUES).distinct().sorted()
    } else {
        base.distinct().sorted()
    }
}
