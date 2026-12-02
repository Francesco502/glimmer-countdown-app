package com.example.timeapk.notifications

import android.content.Context
import android.content.Intent
import android.util.Log
import java.util.concurrent.TimeUnit
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.Event
import com.example.timeapk.permissions.hasCalendarReadWritePermission
import com.example.timeapk.ui.home.calendarCleanupRequired
import com.example.timeapk.ui.home.eventAfterCleanupAttempt
import com.example.timeapk.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.security.MessageDigest
import java.time.ZoneId

internal fun isForceRebuildPending(
    pendingGeneration: Long,
    completedGeneration: Long,
    legacyPendingFlag: Boolean
): Boolean = legacyPendingFlag || pendingGeneration > completedGeneration

internal fun resolvedCompletedForceGeneration(
    currentCompleted: Long,
    observedPending: Long
): Long = maxOf(currentCompleted, observedPending)

internal suspend fun cleanupRemovedCalendarEntries(
    removedEventIds: Iterable<Int>,
    cleanup: suspend (Int) -> CalendarCleanupResult
): Map<Int, CalendarCleanupResult> {
    val failures = linkedMapOf<Int, CalendarCleanupResult>()
    removedEventIds.forEach { eventId ->
        val result = cleanup(eventId)
        if (!result.isSuccess) {
            failures[eventId] = result
        }
    }
    return failures
}

class RescheduleAllWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TimeApplication ?: return Result.success()
        val repository = app.repository
        val prefs = app.userPrefs
        val reason = inputData.getString(KEY_REASON) ?: "unknown"

        return try {
            val observedForceState = readForceRebuildSnapshot(applicationContext)
            val preferredCalendarId = prefs.scheduleTargetCalendarIdFlow.first()
            val useRRuleSync = prefs.scheduleUseRRuleSyncFlow.first()
            val milestoneEnabled = prefs.milestoneRemindEnabledFlow.first()
            val milestoneRemindDaysAhead = prefs.milestoneRemindDaysAheadFlow.first()
            val milestoneRemindTime = prefs.milestoneRemindTimeMinutesOfDayFlow.first()
            val customMilestones = prefs.customMilestonesFlow.first()
            val smartMilestonesEnabled = prefs.smartMilestonesEnabledFlow.first()
            val languageMode = prefs.languageModeFlow.first()
            val events = repository.getAllEventsSnapshot()

            val state = loadState(applicationContext)
            val currentPathName = ExactReminderAlarms.currentPath(applicationContext).name
            val currentZoneId = ZoneId.systemDefault().id
            val preferencesFingerprint = fingerprint(
                listOf(
                    preferredCalendarId?.toString() ?: "auto_calendar",
                    useRRuleSync.toString(),
                    milestoneEnabled.toString(),
                    milestoneRemindDaysAhead.toString(),
                    milestoneRemindTime.toString(),
                    smartMilestonesEnabled.toString(),
                    customMilestones.sorted().joinToString(","),
                    languageMode.toString(),
                    // Revoking exact alarms sends no broadcast; a path change forces a full rebuild.
                    currentPathName,
                    currentZoneId
                ).joinToString("|")
            )
            val initialEventFingerprints = events.associate { event -> event.id to fingerprintEvent(event) }

            val milestoneRecoveryPending =
                MilestoneCalendarOwnershipStore.hasRecoveryPending(applicationContext)
            val pendingForceFull = isForceRebuildPending(
                pendingGeneration = observedForceState.pendingGeneration,
                completedGeneration = observedForceState.completedGeneration,
                legacyPendingFlag = observedForceState.legacyPendingFlag
            )
            val forceFullReschedule = milestoneRecoveryPending || pendingForceFull || shouldForceFullReschedule(
                reason = reason,
                previous = state,
                preferencesFingerprint = preferencesFingerprint
            )
            val removedEventIds = state.eventFingerprints.keys - initialEventFingerprints.keys
            val targetEvents = if (forceFullReschedule) {
                events
            } else {
                events.filter { event ->
                    state.eventFingerprints[event.id] != initialEventFingerprints[event.id]
                }
            }

            var shouldRetry = false
            var hasNonPermissionFailure = false
            val finalEventsById = events.associateBy { it.id }.toMutableMap()

            fun recordFailure(throwable: Throwable) {
                shouldRetry = true
                if (!isPermissionOnlyFailure(applicationContext, throwable)) {
                    hasNonPermissionFailure = true
                }
            }

            if (milestoneRecoveryPending) {
                val cleanup = clearAllPendingMilestoneCalendarOwnership(applicationContext)
                if (!cleanup.isSuccess) {
                    shouldRetry = true
                    if (cleanup != CalendarCleanupResult.PermissionRequired) {
                        hasNonPermissionFailure = true
                    }
                    Log.w(TAG, "Failed to recover milestone calendar ownership: ${cleanup.message}")
                }
            }

            val removedCleanupFailures = cleanupRemovedCalendarEntries(removedEventIds) { removedId ->
                try {
                    cancelReminder(applicationContext, removedId)
                    cancelMilestoneReminders(applicationContext, removedId)
                    recordManagedCalendarCleanupForMilestoneOwnership(
                        context = applicationContext,
                        eventId = removedId,
                        result = ScheduleSyncManager.removeManagedCalendarEntries(
                            context = applicationContext,
                            eventId = removedId,
                            calendarEventId = null
                        )
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to cleanup removed event $removedId", t)
                    CalendarCleanupResult.ProviderFailure(
                        t.message?.takeIf { it.isNotBlank() } ?: "Calendar cleanup failed"
                    )
                }
            }
            removedCleanupFailures.forEach { (removedId, cleanupResult) ->
                shouldRetry = true
                if (cleanupResult != CalendarCleanupResult.PermissionRequired) {
                    hasNonPermissionFailure = true
                }
                Log.w(TAG, "Failed to cleanup removed event $removedId: ${cleanupResult.message}")
            }

            targetEvents.forEach { event ->
                val updatedEvent = processEvent(
                    app = app,
                    event = event,
                    preferredCalendarId = preferredCalendarId,
                    useRRuleSync = useRRuleSync,
                    milestoneEnabled = milestoneEnabled
                ) { throwable ->
                    recordFailure(throwable)
                    Log.w(TAG, "Reschedule failed for eventId=${event.id}", throwable)
                }
                if (updatedEvent != null && updatedEvent != event) {
                    try {
                        val persisted = repository.updateScheduleSyncState(event, updatedEvent)
                        if (persisted) {
                            finalEventsById[event.id] = updatedEvent
                        } else {
                            shouldRetry = true
                            hasNonPermissionFailure = true
                            Log.w(
                                TAG,
                                "Event changed during schedule sync for eventId=${event.id}; retrying"
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (t: Throwable) {
                        recordFailure(t)
                        Log.w(TAG, "Failed to persist event sync state for eventId=${event.id}", t)
                    }
                }
            }

            if (!milestoneEnabled && (forceFullReschedule || removedEventIds.isNotEmpty() || targetEvents.isNotEmpty())) {
                try {
                    cancelAllMilestoneReminders(applicationContext)
                    val cleanup = clearAllPendingMilestoneCalendarOwnership(applicationContext)
                    if (!cleanup.isSuccess) {
                        shouldRetry = true
                        if (cleanup != CalendarCleanupResult.PermissionRequired) {
                            hasNonPermissionFailure = true
                        }
                        Log.w(TAG, "Failed to clear all milestone reminders: ${cleanup.message}")
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (t: Throwable) {
                    recordFailure(t)
                    Log.w(TAG, "Failed to clear all milestone reminders", t)
                }
            }

            try {
                WidgetUpdater.refreshCountdownWidgetsAndAwait(applicationContext)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                recordFailure(t)
                Log.w(TAG, "Failed to refresh widgets after reschedule", t)
            }

            val savedEventFingerprints = finalEventsById.values.associate { event ->
                event.id to fingerprintEvent(event)
            }
            val completedState = completedRescheduleState(
                candidate = RescheduleState(
                    preferencesFingerprint = preferencesFingerprint,
                    eventFingerprints = savedEventFingerprints,
                    lastSuccessAt = System.currentTimeMillis()
                ),
                shouldRetry = shouldRetry
            )
            if (completedState == null) {
                if (runAttemptCount >= MAX_RETRY_ATTEMPTS || !hasNonPermissionFailure) {
                    Log.w(
                        TAG,
                        "Stopping RescheduleAllWorker retries (attempt=$runAttemptCount, hasNonPermissionFailure=$hasNonPermissionFailure)"
                    )
                    Result.failure()
                } else {
                    Result.retry()
                }
            } else {
                saveState(
                    context = applicationContext,
                    state = completedState,
                    deliveryPath = currentPathName,
                    timeZoneId = currentZoneId,
                    observedForceState = observedForceState
                )
                if (isPendingForceFullReschedule(applicationContext)) {
                    enqueuePendingForceFollowUp(applicationContext)
                }
                Result.success()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            Log.w(TAG, "RescheduleAllWorker failed unexpectedly (reason=$reason)", t)
            if (runAttemptCount >= MAX_RETRY_ATTEMPTS) Result.failure() else Result.retry()
        }
    }

    private suspend fun processEvent(
        app: TimeApplication,
        event: Event,
        preferredCalendarId: Long?,
        useRRuleSync: Boolean,
        milestoneEnabled: Boolean,
        onFailure: (Throwable) -> Unit
    ): Event? {
        var updatedEvent = event

        try {
            scheduleReminder(applicationContext, event)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            onFailure(t)
        }

        updatedEvent = if (event.syncToScheduleEnabled || event.isArchived && calendarCleanupRequired(event)) {
            val syncResult = ScheduleSyncManager.syncReminderSeries(
                context = applicationContext,
                event = event,
                preferredCalendarId = preferredCalendarId,
                useRRuleSync = useRRuleSync
            )
            if (!syncResult.error.isNullOrBlank()) {
                onFailure(IllegalStateException(syncResult.error))
            }
            eventAfterScheduleSyncAttempt(event, syncResult)
        } else if (calendarCleanupRequired(event)) {
            val cleanup = ScheduleSyncManager.removeManagedCalendarEntries(
                context = applicationContext,
                event = event
            )
            if (!cleanup.isSuccess) {
                onFailure(IllegalStateException(cleanup.message ?: "Calendar cleanup failed"))
            }
            eventAfterCleanupAttempt(
                event = event,
                result = cleanup,
                nowMillis = System.currentTimeMillis()
            )
        } else {
            event
        }

        try {
            if (milestoneEnabled && !event.isArchived) {
                val milestoneResult = syncMilestoneReminderForEvent(
                    application = app,
                    event = updatedEvent,
                    persistScheduleStatus = false
                )
                updatedEvent = eventAfterMilestoneScheduleSyncAttempt(updatedEvent, milestoneResult)
                if (!milestoneResult?.error.isNullOrBlank()) {
                    onFailure(IllegalStateException(milestoneResult?.error))
                }
            } else {
                cancelMilestoneReminders(applicationContext, event.id)
                val cleanup = clearPendingMilestoneCalendarOwnership(
                    applicationContext,
                    event.id
                )
                if (!cleanup.isSuccess) {
                    updatedEvent = eventAfterMilestoneScheduleSyncAttempt(
                        updatedEvent,
                        ScheduleSyncManager.MilestoneScheduleSyncResult(
                            scheduleEventId = null,
                            targetCalendarId = updatedEvent.targetCalendarId,
                            lastSyncAt = System.currentTimeMillis(),
                            error = cleanup.message ?: "Calendar cleanup failed"
                        )
                    )
                    onFailure(IllegalStateException(cleanup.message ?: "Calendar cleanup failed"))
                } else {
                    updatedEvent = updatedEvent.copy(
                        lastScheduleSyncError = mergeMilestoneScheduleError(updatedEvent.lastScheduleSyncError, null)
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            onFailure(t)
        }
        return updatedEvent
    }

    private fun shouldForceFullReschedule(
        reason: String,
        previous: RescheduleState,
        preferencesFingerprint: String
    ): Boolean {
        if (reason in SYSTEM_REBUILD_REASONS) return true
        if (reason.startsWith("manual_")) return true
        if (previous.preferencesFingerprint.isBlank()) return true
        if (previous.preferencesFingerprint != preferencesFingerprint) return true
        if (reason == REASON_COLD_START && previous.lastSuccessAt <= 0L) return true
        return false
    }

    private fun isPermissionOnlyFailure(context: Context, throwable: Throwable): Boolean {
        val message = throwable.message.orEmpty()
        return !context.hasCalendarReadWritePermission() &&
            message.contains("permission", ignoreCase = true)
    }

    private fun fingerprintEvent(event: Event): String {
        val base = listOf(
            event.id.toString(),
            event.title,
            event.date.toString(),
            event.category,
            event.note,
            event.repeatType,
            event.isLunar.toString(),
            event.remindEnabled.toString(),
            event.remindDaysBefore.toString(),
            event.remindLeadDays.orEmpty(),
            event.isArchived.toString(),
            event.reminderTimeMinutesOfDay.toString(),
            event.syncToScheduleEnabled.toString(),
            event.scheduleEventId?.toString().orEmpty(),
            event.targetCalendarId?.toString().orEmpty(),
            event.colorHex.orEmpty()
        ).joinToString("|")
        return fingerprint(base)
    }

    private fun fingerprint(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun loadState(context: Context): RescheduleState {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val preferencesFingerprint = sp.getString(KEY_PREFS_FINGERPRINT, "") ?: ""
        val lastSuccessAt = sp.getLong(KEY_LAST_SUCCESS_AT, 0L)
        val json = sp.getString(KEY_EVENT_FINGERPRINTS, "{}") ?: "{}"
        val map = mutableMapOf<Int, String>()
        runCatching {
            val obj = JSONObject(json)
            obj.keys().forEach { key ->
                key.toIntOrNull()?.let { id ->
                    map[id] = obj.optString(key, "")
                }
            }
        }
        return RescheduleState(
            preferencesFingerprint = preferencesFingerprint,
            eventFingerprints = map,
            lastSuccessAt = lastSuccessAt
        )
    }

    private data class ForceRebuildSnapshot(
        val pendingGeneration: Long,
        val completedGeneration: Long,
        val legacyPendingFlag: Boolean
    )

    private fun isPendingForceFullReschedule(context: Context): Boolean {
        val snapshot = readForceRebuildSnapshot(context)
        return isForceRebuildPending(
            pendingGeneration = snapshot.pendingGeneration,
            completedGeneration = snapshot.completedGeneration,
            legacyPendingFlag = snapshot.legacyPendingFlag
        )
    }

    private fun saveState(
        context: Context,
        state: RescheduleState,
        deliveryPath: String,
        timeZoneId: String,
        observedForceState: ForceRebuildSnapshot
    ) {
        synchronized(stateLock) {
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val obj = JSONObject()
            state.eventFingerprints.forEach { (id, fp) ->
                obj.put(id.toString(), fp)
            }
            val currentPendingGen = sp.getLong(KEY_PENDING_FORCE_GENERATION, 0L)
            val currentCompletedGen = sp.getLong(KEY_COMPLETED_FORCE_GENERATION, 0L)
            val updatedCompletedGen = resolvedCompletedForceGeneration(
                currentCompleted = currentCompletedGen,
                observedPending = observedForceState.pendingGeneration
            )
            sp.edit(commit = true) {
                putString(KEY_PREFS_FINGERPRINT, state.preferencesFingerprint)
                putString(KEY_EVENT_FINGERPRINTS, obj.toString())
                putLong(KEY_LAST_SUCCESS_AT, state.lastSuccessAt)
                putString(KEY_LAST_DELIVERY_PATH, deliveryPath)
                putString(KEY_LAST_TIMEZONE_ID, timeZoneId)
                putLong(KEY_COMPLETED_FORCE_GENERATION, updatedCompletedGen)
                if (currentPendingGen == observedForceState.pendingGeneration) {
                    putBoolean(KEY_PENDING_FORCE_FULL, false)
                }
            }
        }
    }

    companion object {
        private const val TAG = "RescheduleAllWorker"
        private const val UNIQUE_WORK_NAME = "reschedule_all_work"
        private const val KEY_REASON = "reason"
        private const val PREFS_NAME = "reschedule_all_worker_state"
        private const val KEY_PREFS_FINGERPRINT = "prefs_fingerprint"
        private const val KEY_EVENT_FINGERPRINTS = "event_fingerprints"
        private const val KEY_LAST_SUCCESS_AT = "last_success_at"
        private const val KEY_LAST_DELIVERY_PATH = "last_delivery_path"
        private const val KEY_LAST_TIMEZONE_ID = "last_timezone_id"
        private const val KEY_PENDING_FORCE_FULL = "pending_force_full"
        private const val KEY_PENDING_FORCE_GENERATION = "pending_force_generation"
        private const val KEY_COMPLETED_FORCE_GENERATION = "completed_force_generation"
        private const val REASON_COLD_START = "cold_start"
        private const val MAX_RETRY_ATTEMPTS = 5
        private val stateLock = Any()
        private val SYSTEM_REBUILD_REASONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )

        private fun readForceRebuildSnapshot(context: Context): ForceRebuildSnapshot =
            synchronized(stateLock) {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ForceRebuildSnapshot(
                    pendingGeneration = prefs.getLong(KEY_PENDING_FORCE_GENERATION, 0L),
                    completedGeneration = prefs.getLong(KEY_COMPLETED_FORCE_GENERATION, 0L),
                    legacyPendingFlag = prefs.getBoolean(KEY_PENDING_FORCE_FULL, false)
                )
            }

        private fun enqueueWorkRequest(
            context: Context,
            reason: String,
            policy: ExistingWorkPolicy
        ) {
            val input: Data = workDataOf(KEY_REASON to reason)
            val request = OneTimeWorkRequestBuilder<RescheduleAllWorker>()
                .setInputData(input)
                .setInitialDelay(500, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                policy,
                request
            )
        }

        private fun enqueuePendingForceFollowUp(context: Context) {
            enqueueWorkRequest(context, "pending_force_followup", ExistingWorkPolicy.APPEND_OR_REPLACE)
        }

        fun enqueue(context: Context, reason: String) {
            if (reason in SYSTEM_REBUILD_REASONS || reason.startsWith("manual_")) {
                synchronized(stateLock) {
                    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val nextGeneration = prefs.getLong(KEY_PENDING_FORCE_GENERATION, 0L) + 1L
                    prefs.edit(commit = true) {
                        putLong(KEY_PENDING_FORCE_GENERATION, nextGeneration)
                        putBoolean(KEY_PENDING_FORCE_FULL, true)
                    }
                }
            }
            enqueueWorkRequest(context, reason, ExistingWorkPolicy.REPLACE)
        }

        private const val COLD_START_MIN_INTERVAL_MS = 15 * 60 * 1000L

        /**
         * Cold starts are frequent (launcher, widget, notification); skip the full rebuild when a
         * successful pass just ran so we never cancel an in-flight calendar sync for nothing.
         */
        fun enqueueColdStartIfStale(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val forceSnapshot = readForceRebuildSnapshot(context)
            val pendingForceFull = isForceRebuildPending(
                pendingGeneration = forceSnapshot.pendingGeneration,
                completedGeneration = forceSnapshot.completedGeneration,
                legacyPendingFlag = forceSnapshot.legacyPendingFlag
            )
            val lastSuccess = prefs.getLong(KEY_LAST_SUCCESS_AT, 0L)
            val now = System.currentTimeMillis()
            val clockMovedBackwards = lastSuccess > now
            val pathChanged = prefs.getString(KEY_LAST_DELIVERY_PATH, null) !=
                ExactReminderAlarms.currentPath(context).name
            val timeZoneChanged = prefs.getString(KEY_LAST_TIMEZONE_ID, null) != ZoneId.systemDefault().id
            val recoveryPending = MilestoneCalendarOwnershipStore.hasRecoveryPending(context)
            val fresh = lastSuccess > 0L && now - lastSuccess < COLD_START_MIN_INTERVAL_MS
            if (!pendingForceFull && !clockMovedBackwards && !pathChanged && !timeZoneChanged && !recoveryPending && fresh) {
                return
            }
            enqueue(context, REASON_COLD_START)
        }
    }
}

internal data class RescheduleState(
    val preferencesFingerprint: String,
    val eventFingerprints: Map<Int, String>,
    val lastSuccessAt: Long
)

internal fun completedRescheduleState(
    candidate: RescheduleState,
    shouldRetry: Boolean
): RescheduleState? = candidate.takeUnless { shouldRetry }
