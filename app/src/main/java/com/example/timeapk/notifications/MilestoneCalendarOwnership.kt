package com.example.timeapk.notifications

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import com.example.timeapk.data.Event
import com.example.timeapk.ui.home.calendarCleanupRequired
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class MilestoneCleanupScope {
    EVENT,
    GLOBAL
}

internal fun cleanupCalendarOwnershipForEvent(
    event: Event,
    cleanupManagedEntries: () -> CalendarCleanupResult,
    cleanupPendingMilestones: () -> CalendarCleanupResult
): CalendarCleanupResult = if (calendarCleanupRequired(event)) {
    cleanupManagedEntries()
} else {
    cleanupPendingMilestones()
}

internal data class MilestoneOwnershipRegistryState(
    val exactEventIds: Set<Int>,
    val inflightEventIds: Set<Int>,
    val legacyScanPending: Boolean,
    val initialized: Boolean,
    val generation: Long = 0L,
    val eventVersions: Map<Int, Long> = emptyMap()
)

internal fun clearObservedMilestoneOwnership(
    current: MilestoneOwnershipRegistryState,
    observedExactIds: Set<Int>,
    observedInflightIds: Set<Int>,
    observedGeneration: Long
): MilestoneOwnershipRegistryState {
    val remainingExact = current.exactEventIds.filterTo(linkedSetOf()) { id ->
        id !in observedExactIds || (current.eventVersions[id] ?: 0L) > observedGeneration
    }
    val remainingInflight = current.inflightEventIds.filterTo(linkedSetOf()) { id ->
        id !in observedInflightIds || (current.eventVersions[id] ?: 0L) > observedGeneration
    }
    val remainingVersions = current.eventVersions.filterKeys { id ->
        id in remainingExact || id in remainingInflight
    }
    return current.copy(
        exactEventIds = remainingExact,
        inflightEventIds = remainingInflight,
        eventVersions = remainingVersions
    )
}

internal fun commitMilestoneOwnershipStateWithRollback(
    oldState: MilestoneOwnershipRegistryState,
    newState: MilestoneOwnershipRegistryState,
    write: (MilestoneOwnershipRegistryState) -> Boolean
): Boolean {
    if (write(newState)) return true
    write(oldState)
    return false
}

internal fun shouldInitializeLegacyMilestoneScan(
    firstInstallTimeMillis: Long,
    lastUpdateTimeMillis: Long
): Boolean = lastUpdateTimeMillis > firstInstallTimeMillis

@Suppress("UNUSED_PARAMETER")
internal fun shouldForceMilestoneRecovery(
    activeOwnershipPending: Boolean,
    inflightRecoveryPending: Boolean,
    legacyScanPending: Boolean
): Boolean = inflightRecoveryPending || legacyScanPending

internal fun cleanupPendingMilestoneOwnership(
    exactOwnershipPending: Boolean,
    legacyScanPending: Boolean,
    scope: MilestoneCleanupScope,
    cleanup: () -> CalendarCleanupResult,
    clearExactOwnership: () -> Boolean,
    clearLegacyScan: () -> Boolean
): CalendarCleanupResult {
    if (!exactOwnershipPending && !legacyScanPending) {
        return CalendarCleanupResult.RemovedOrNotPresent
    }
    val result = cleanup()
    if (result.isSuccess) {
        if (exactOwnershipPending && !clearExactOwnership()) {
            return CalendarCleanupResult.ProviderFailure("Calendar ownership registry update failed")
        }
        if (
            legacyScanPending &&
            scope == MilestoneCleanupScope.GLOBAL &&
            !clearLegacyScan()
        ) {
            return CalendarCleanupResult.ProviderFailure("Calendar ownership registry update failed")
        }
        return result
    }
    return if (
        result == CalendarCleanupResult.PermissionRequired &&
        legacyScanPending &&
        !exactOwnershipPending
    ) {
        CalendarCleanupResult.RemovedOrNotPresent
    } else {
        result
    }
}

internal fun applyManagedCalendarCleanupOwnershipPolicy(
    result: CalendarCleanupResult,
    clearOwnership: () -> Boolean,
    enqueueRepair: () -> Unit
): CalendarCleanupResult {
    if (!result.isSuccess) {
        enqueueRepair()
        return result
    }
    if (clearOwnership()) return result
    enqueueRepair()
    return CalendarCleanupResult.ProviderFailure("Calendar ownership registry update failed")
}

internal object MilestoneCalendarOwnershipStore {
    private const val PREFS_NAME = "milestone_calendar_ownership"
    private const val KEY_INITIALIZED = "registry_initialized"
    private const val KEY_LEGACY_SCAN_PENDING = "legacy_scan_pending"
    private const val KEY_PENDING_EVENT_IDS = "pending_event_ids"
    private const val KEY_INFLIGHT_EVENT_IDS = "inflight_event_ids"
    private const val KEY_GENERATION = "registry_generation"
    private const val KEY_EVENT_VERSIONS = "event_versions"
    private val lock = Any()

    private data class InitializedPreferences(
        val prefs: SharedPreferences,
        val isDurable: Boolean
    )

    fun markPendingDurably(context: Context, eventId: Int): Boolean = synchronized(lock) {
        val initialized = initializedPreferences(context)
        if (!initialized.isDurable) return@synchronized false
        updateRegistryState(initialized.prefs) { state ->
            val nextGeneration = state.generation + 1L
            state.copy(
                exactEventIds = state.exactEventIds + eventId,
                inflightEventIds = state.inflightEventIds + eventId,
                generation = nextGeneration,
                eventVersions = state.eventVersions + (eventId to nextGeneration)
            )
        }
    }

    fun clearPendingWithoutProviderDurably(context: Context, eventId: Int): Boolean = synchronized(lock) {
        val initialized = initializedPreferences(context)
        if (!initialized.isDurable) return@synchronized false
        updateRegistryState(initialized.prefs) { state ->
            state.copy(
                exactEventIds = state.exactEventIds - eventId,
                inflightEventIds = state.inflightEventIds - eventId,
                eventVersions = state.eventVersions - eventId
            )
        }
    }

    fun transitionInflightToActiveDurably(context: Context, eventId: Int): Boolean = synchronized(lock) {
        val initialized = initializedPreferences(context)
        if (!initialized.isDurable) return@synchronized false
        val state = readRegistryState(initialized.prefs)
        if (eventId !in state.inflightEventIds) return@synchronized false
        updateRegistryState(initialized.prefs) {
            it.copy(inflightEventIds = it.inflightEventIds - eventId)
        }
    }

    fun restoreInflightDurably(context: Context, eventId: Int): Boolean = synchronized(lock) {
        val initialized = initializedPreferences(context)
        if (!initialized.isDurable) return@synchronized false
        updateRegistryState(initialized.prefs) { state ->
            val nextGeneration = state.generation + 1L
            state.copy(
                exactEventIds = state.exactEventIds + eventId,
                inflightEventIds = state.inflightEventIds + eventId,
                generation = nextGeneration,
                eventVersions = state.eventVersions + (eventId to nextGeneration)
            )
        }
    }

    fun hasRecoveryPending(context: Context): Boolean = synchronized(lock) {
        val initialized = initializedPreferences(context)
        if (!initialized.isDurable) return@synchronized true
        val state = readRegistryState(initialized.prefs)
        shouldForceMilestoneRecovery(
            activeOwnershipPending = state.exactEventIds.isNotEmpty(),
            inflightRecoveryPending = state.inflightEventIds.isNotEmpty(),
            legacyScanPending = state.legacyScanPending
        )
    }

    fun clearEventIfPending(
        context: Context,
        eventId: Int,
        cleanup: () -> CalendarCleanupResult
    ): CalendarCleanupResult {
        val state = synchronized(lock) {
            val initialized = initializedPreferences(context)
            if (!initialized.isDurable) return@synchronized null
            readRegistryState(initialized.prefs)
        } ?: return CalendarCleanupResult.ProviderFailure("Calendar ownership registry update failed")
        val exactOwnershipPending = eventId in state.exactEventIds || eventId in state.inflightEventIds
        val legacyScanPending = state.legacyScanPending
        val cleanupResult = if (exactOwnershipPending || legacyScanPending) {
            cleanup()
        } else {
            CalendarCleanupResult.RemovedOrNotPresent
        }
        return cleanupPendingMilestoneOwnership(
            exactOwnershipPending = exactOwnershipPending,
            legacyScanPending = legacyScanPending,
            scope = MilestoneCleanupScope.EVENT,
            cleanup = { cleanupResult },
            clearExactOwnership = {
                synchronized(lock) {
                    val initialized = initializedPreferences(context)
                    if (!initialized.isDurable) return@synchronized false
                    updateRegistryState(initialized.prefs) {
                        clearObservedMilestoneOwnership(
                            current = it,
                            observedExactIds = setOf(eventId),
                            observedInflightIds = setOf(eventId),
                            observedGeneration = state.generation
                        )
                    }
                }
            },
            clearLegacyScan = { true }
        )
    }

    fun clearAllIfPending(
        context: Context,
        cleanup: () -> CalendarCleanupResult
    ): CalendarCleanupResult {
        val state = synchronized(lock) {
            val initialized = initializedPreferences(context)
            if (!initialized.isDurable) return@synchronized null
            readRegistryState(initialized.prefs)
        } ?: return CalendarCleanupResult.ProviderFailure("Calendar ownership registry update failed")
        val exactOwnershipPending = state.exactEventIds.isNotEmpty() || state.inflightEventIds.isNotEmpty()
        val legacyScanPending = state.legacyScanPending
        val cleanupResult = if (exactOwnershipPending || legacyScanPending) {
            cleanup()
        } else {
            CalendarCleanupResult.RemovedOrNotPresent
        }
        return cleanupPendingMilestoneOwnership(
            exactOwnershipPending = exactOwnershipPending,
            legacyScanPending = legacyScanPending,
            scope = MilestoneCleanupScope.GLOBAL,
            cleanup = { cleanupResult },
            clearExactOwnership = {
                synchronized(lock) {
                    val initialized = initializedPreferences(context)
                    if (!initialized.isDurable) return@synchronized false
                    updateRegistryState(initialized.prefs) {
                        clearObservedMilestoneOwnership(
                            current = it,
                            observedExactIds = state.exactEventIds,
                            observedInflightIds = state.inflightEventIds,
                            observedGeneration = state.generation
                        )
                    }
                }
            },
            clearLegacyScan = {
                synchronized(lock) {
                    val initialized = initializedPreferences(context)
                    if (!initialized.isDurable) return@synchronized false
                    updateRegistryState(initialized.prefs) {
                        it.copy(legacyScanPending = false)
                    }
                }
            }
        )
    }

    fun recordManagedCleanup(
        context: Context,
        eventId: Int,
        result: CalendarCleanupResult,
        enqueueRepair: () -> Unit
    ): CalendarCleanupResult = applyManagedCalendarCleanupOwnershipPolicy(
            result = result,
            clearOwnership = {
                synchronized(lock) {
                    val initialized = initializedPreferences(context)
                    if (!initialized.isDurable) return@synchronized false
                    updateRegistryState(initialized.prefs) {
                        it.copy(
                            exactEventIds = it.exactEventIds - eventId,
                            inflightEventIds = it.inflightEventIds - eventId,
                            eventVersions = it.eventVersions - eventId
                        )
                    }
                }
            },
            enqueueRepair = enqueueRepair
        )

    private fun initializedPreferences(context: Context): InitializedPreferences {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val state = readRegistryState(prefs)
        if (!state.initialized) {
            val legacyScanPending = runCatching {
                val packageInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                shouldInitializeLegacyMilestoneScan(
                    firstInstallTimeMillis = packageInfo.firstInstallTime,
                    lastUpdateTimeMillis = packageInfo.lastUpdateTime
                )
            }.getOrDefault(true)
            val initialized = commitMilestoneOwnershipStateWithRollback(
                oldState = state,
                newState = state.copy(
                    initialized = true,
                    legacyScanPending = legacyScanPending
                ),
                write = { writeRegistryState(prefs, it) }
            )
            return InitializedPreferences(prefs, initialized)
        }
        return InitializedPreferences(prefs, true)
    }

    private fun updateRegistryState(
        prefs: SharedPreferences,
        transform: (MilestoneOwnershipRegistryState) -> MilestoneOwnershipRegistryState
    ): Boolean {
        val oldState = readRegistryState(prefs)
        val newState = transform(oldState)
        if (newState == oldState) return true
        return commitMilestoneOwnershipStateWithRollback(
            oldState = oldState,
            newState = newState,
            write = { writeRegistryState(prefs, it) }
        )
    }

    private fun readRegistryState(prefs: SharedPreferences): MilestoneOwnershipRegistryState {
        fun eventIds(key: String): Set<Int> = prefs.getStringSet(key, emptySet())
            .orEmpty()
            .mapNotNull(String::toIntOrNull)
            .toSet()
        val versions = prefs.getStringSet(KEY_EVENT_VERSIONS, emptySet())
            .orEmpty()
            .mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size != 2) return@mapNotNull null
                val id = parts[0].toIntOrNull() ?: return@mapNotNull null
                val ver = parts[1].toLongOrNull() ?: return@mapNotNull null
                id to ver
            }
            .toMap()
        return MilestoneOwnershipRegistryState(
            exactEventIds = eventIds(KEY_PENDING_EVENT_IDS),
            inflightEventIds = eventIds(KEY_INFLIGHT_EVENT_IDS),
            legacyScanPending = prefs.getBoolean(KEY_LEGACY_SCAN_PENDING, false),
            initialized = prefs.getBoolean(KEY_INITIALIZED, false),
            generation = prefs.getLong(KEY_GENERATION, 0L),
            eventVersions = versions
        )
    }

    @SuppressLint("UseKtx") // The KTX helper discards commit(), but registry durability requires its Boolean result.
    private fun writeRegistryState(
        prefs: SharedPreferences,
        state: MilestoneOwnershipRegistryState
    ): Boolean {
        val editor = prefs.edit()
            .putBoolean(KEY_INITIALIZED, state.initialized)
            .putBoolean(KEY_LEGACY_SCAN_PENDING, state.legacyScanPending)
            .putLong(KEY_GENERATION, state.generation)
        if (state.exactEventIds.isEmpty()) {
            editor.remove(KEY_PENDING_EVENT_IDS)
        } else {
            editor.putStringSet(
                KEY_PENDING_EVENT_IDS,
                state.exactEventIds.map(Int::toString).toSet()
            )
        }
        if (state.inflightEventIds.isEmpty()) {
            editor.remove(KEY_INFLIGHT_EVENT_IDS)
        } else {
            editor.putStringSet(
                KEY_INFLIGHT_EVENT_IDS,
                state.inflightEventIds.map(Int::toString).toSet()
            )
        }
        if (state.eventVersions.isEmpty()) {
            editor.remove(KEY_EVENT_VERSIONS)
        } else {
            editor.putStringSet(
                KEY_EVENT_VERSIONS,
                state.eventVersions.entries.map { (id, ver) -> "$id:$ver" }.toSet()
            )
        }
        return editor.commit()
    }
}

internal suspend fun clearPendingMilestoneCalendarOwnership(
    context: Context,
    eventId: Int
): CalendarCleanupResult = withScheduleEventProviderLock(eventId) {
    MilestoneCalendarOwnershipStore.clearEventIfPending(context, eventId) {
        ScheduleSyncManager.clearMilestoneScheduleRemindersByEventIdLocked(context, eventId)
    }
}

internal suspend fun clearAllPendingMilestoneCalendarOwnership(
    context: Context
): CalendarCleanupResult = withContext(Dispatchers.IO) {
    MilestoneCalendarOwnershipStore.clearAllIfPending(context) {
        ScheduleSyncManager.clearAllMilestoneScheduleRemindersBlocking(context)
    }
}

internal fun recordManagedCalendarCleanupForMilestoneOwnership(
    context: Context,
    eventId: Int,
    result: CalendarCleanupResult,
    repairReason: String? = null
): CalendarCleanupResult = MilestoneCalendarOwnershipStore.recordManagedCleanup(
        context = context,
        eventId = eventId,
        result = result,
        enqueueRepair = {
            repairReason?.let { reason -> RescheduleAllWorker.enqueue(context, reason) }
        }
    )
