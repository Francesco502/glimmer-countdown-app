package com.example.timeapk

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.example.timeapk.data.AppDatabase
import com.example.timeapk.data.CategoryRepository
import com.example.timeapk.data.EventRepository
import com.example.timeapk.data.UserPreferencesRepository
import com.example.timeapk.notifications.ExactReminderPreferenceMirror
import com.example.timeapk.notifications.ReminderNotificationDelivery
import com.example.timeapk.notifications.RescheduleAllWorker
import com.example.timeapk.update.UpdateChecker
import com.example.timeapk.update.CheckUpdateResult
import com.example.timeapk.update.UpdateCheckerFactory
import com.example.timeapk.update.UpdateDownloadState
import com.example.timeapk.update.UpdateInstallOutcome
import com.example.timeapk.update.UpdateInstaller
import com.example.timeapk.widget.CountdownAppWidgetProvider
import com.example.timeapk.widget.SingleEventWidgetProvider
import com.example.timeapk.widget.WidgetConfigRepository
import com.example.timeapk.widget.WidgetUpdater
import com.example.timeapk.ui.common.EventImageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

class TimeApplication : Application() {
    private var lastUiModeNight: Int = -1
    private var lastFontScale: Float = 1f
    private var lastLocaleTag: String = ""
    private var lastThemeMode: Int? = null
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database by lazy { AppDatabase.getDatabase(this) }
    val repository by lazy { EventRepository(database.eventDao()) }
    val categoryRepository by lazy { CategoryRepository(database.categoryDao()) }
    val userPrefs by lazy { UserPreferencesRepository(this) }
    internal val backupImportInProgress = MutableStateFlow(false)
    internal val backupImportProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    internal val backupExportInProgress = MutableStateFlow(false)
    val updateChecker: UpdateChecker by lazy { UpdateCheckerFactory.create() }
    private val _availableUpdate = MutableStateFlow<CheckUpdateResult?>(null)
    internal val availableUpdate = _availableUpdate.asStateFlow()
    private val _requestedUpdate = MutableStateFlow<CheckUpdateResult?>(null)
    internal val requestedUpdate = _requestedUpdate.asStateFlow()
    private val startupUpdateCheckInFlight = AtomicBoolean(false)

    internal fun checkForStartupUpdate() {
        if (!BuildConfig.DIRECT_APK_UPDATES_ENABLED) return
        if (!startupUpdateCheckInFlight.compareAndSet(false, true)) return
        appScope.launch(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                if (!userPrefs.canRunAutomaticUpdateCheck(now)) return@launch
                val result = updateChecker.checkUpdate()
                if (!result.checkFailed) {
                    userPrefs.recordAutomaticUpdateCheck(System.currentTimeMillis())
                    rememberAvailableUpdate(result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Startup checks are opportunistic. Manual checks report failures in Settings.
            } finally {
                startupUpdateCheckInFlight.set(false)
            }
        }
    }

    internal fun rememberAvailableUpdate(result: CheckUpdateResult) {
        if (BuildConfig.DIRECT_APK_UPDATES_ENABLED && !result.checkFailed) {
            _availableUpdate.value = result.takeIf { it.hasUpdate && it.downloadUrl != null }
        }
    }

    internal fun showUpdateDetails(result: CheckUpdateResult) {
        if (BuildConfig.DIRECT_APK_UPDATES_ENABLED && result.hasUpdate) _requestedUpdate.value = result
    }

    internal fun dismissUpdateDetails() {
        _requestedUpdate.value = null
    }

    internal fun postponeUpdate() {
        launchAppTask {
            userPrefs.postponeUpdate(System.currentTimeMillis())
            dismissUpdateDetails()
        }
    }

    internal fun skipUpdate(version: String) {
        launchAppTask {
            userPrefs.skipUpdate(version)
            dismissUpdateDetails()
        }
    }

    private val _updateDownloadState = MutableStateFlow(UpdateDownloadState())
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()
    private val updateDownloadLock = Any()
    private var updateDownloadJob: Job? = null
    private var cancellingDownloadJob: Job? = null
    private var updateDownloadGeneration: Long = 0L
    @Volatile
    private var pendingUpdateInstall = false

    private fun isCurrentUpdateDownload(generation: Long): Boolean = synchronized(updateDownloadLock) {
        updateDownloadGeneration == generation
    }

    /** Starts (or joins) the single in-flight update download; survives leaving the About screen. */
    fun startUpdateDownload(downloadUrl: String, expectedSha256: String?) {
        var generation = 0L
        var previousCancelledJob: Job? = null
        val launchedJob = synchronized(updateDownloadLock) {
            if (updateDownloadJob?.isActive == true || _updateDownloadState.value.downloading) return
            generation = ++updateDownloadGeneration
            previousCancelledJob = cancellingDownloadJob
            _updateDownloadState.value = UpdateDownloadState(downloading = true)
            appScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                try {
                    previousCancelledJob?.join()
                    if (!isCurrentUpdateDownload(generation)) return@launch
                    val outcome = UpdateInstaller.downloadAndInstall(
                        context = this@TimeApplication,
                        downloadUrl = downloadUrl,
                        expectedSha256 = expectedSha256
                    ) { progress ->
                        if (isCurrentUpdateDownload(generation)) {
                            _updateDownloadState.value = _updateDownloadState.value.copy(progress = progress)
                        }
                    }
                    if (isCurrentUpdateDownload(generation)) {
                        if (outcome == UpdateInstallOutcome.NEEDS_FOREGROUND) {
                            pendingUpdateInstall = true
                        }
                        _updateDownloadState.value = UpdateDownloadState(outcome = outcome)
                    }
                } catch (cancelled: CancellationException) {
                    if (isCurrentUpdateDownload(generation)) {
                        _updateDownloadState.value = UpdateDownloadState()
                    }
                    throw cancelled
                } finally {
                    synchronized(updateDownloadLock) {
                        if (updateDownloadGeneration == generation) {
                            updateDownloadJob = null
                        }
                        if (cancellingDownloadJob?.isCompleted == true) {
                            cancellingDownloadJob = null
                        }
                    }
                }
            }.also { updateDownloadJob = it }
        }
        launchedJob.start()
    }

    fun cancelUpdateDownload() {
        val jobToCancel = synchronized(updateDownloadLock) {
            updateDownloadGeneration += 1L
            val current = updateDownloadJob
            if (current != null && !current.isCompleted) {
                cancellingDownloadJob = current
            }
            updateDownloadJob = null
            _updateDownloadState.value = UpdateDownloadState()
            current
        }
        jobToCancel?.cancel(CancellationException("User cancelled update download"))
    }

    /** Called from Activity.onResume: installs a verified APK that finished downloading in background. */
    fun installPendingUpdate(context: Context) {
        if (!pendingUpdateInstall && !UpdateInstaller.hasPendingDownloadedApk(context)) return
        if (UpdateInstaller.installDownloadedApk(context)) {
            pendingUpdateInstall = false
            clearUpdateOutcome()
        }
    }

    fun clearUpdateOutcome() {
        if (_updateDownloadState.value.downloading) return
        _updateDownloadState.value = UpdateDownloadState()
    }
    var initialCategoryForAdd: String? = null
    /** 月历中选中的日期（UTC 零点毫秒），新建页读取一次后清空。 */
    var initialDateForAdd: Long? = null

    fun launchAppTask(block: suspend CoroutineScope.() -> Unit) {
        appScope.launch(block = block)
    }

    internal fun saveEventDisplayMode(eventId: Int, mode: Int, markHomeHintSeen: Boolean = false) {
        // Enter DataStore in click order while keeping the save alive after navigation.
        appScope.launch(Dispatchers.Main.immediate) {
            userPrefs.setDateDeltaDisplayModeForEvent(eventId, mode)
            WidgetUpdater.refreshCountdownWidgets(this@TimeApplication)
            if (markHomeHintSeen) userPrefs.markHomeTimeToggleHintSeen()
        }
    }

    internal fun syncPlatformLocaleIfNeeded(enqueueRescheduleOnChange: Boolean) {
        val systemMode = LocaleUtils.platformLocaleMode(this) ?: return
        LocaleUtils.syncMirrorFromSystem(this)
        appScope.launch {
            if (userPrefs.languageModeFlow.first() != systemMode) {
                userPrefs.setLanguageMode(systemMode)
                ReminderNotificationDelivery.ensureChannels(this@TimeApplication)
                WidgetUpdater.refreshCountdownWidgets(this@TimeApplication)
                if (enqueueRescheduleOnChange) {
                    RescheduleAllWorker.enqueue(this@TimeApplication, "manual_language_changed")
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        lastUiModeNight = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        lastFontScale = resources.configuration.fontScale
        lastLocaleTag = resources.configuration.locales.toLanguageTags()
        ReminderNotificationDelivery.ensureChannels(this)
        syncPlatformLocaleIfNeeded(enqueueRescheduleOnChange = true)
        appScope.launch {
            val exactEnabled = userPrefs.exactRemindersEnabledFlow.first()
            if (ExactReminderPreferenceMirror.isEnabled(this@TimeApplication) != exactEnabled) {
                ExactReminderPreferenceMirror.setEnabled(this@TimeApplication, exactEnabled)
                com.example.timeapk.widget.WidgetDateBoundaryScheduler.scheduleOrCancel(this@TimeApplication)
                RescheduleAllWorker.enqueue(this@TimeApplication, "manual_exact_reminder_mirror_sync")
            }
        }
        // Throttled: a reschedule already completed in the last 15 minutes is not repeated.
        RescheduleAllWorker.enqueueColdStartIfStale(this)
        appScope.launch { AppShortcutManager.observePinnedEvents(this@TimeApplication) }
        appScope.launch(Dispatchers.IO) {
            UpdateInstaller.cleanupStaleUpdates(this@TimeApplication)
            runCatching {
                if (!backupImportInProgress.value) {
                    cacheDir.listFiles()?.forEach { entry ->
                        if (entry.isDirectory && entry.name.startsWith("backup-stage-")) {
                            entry.deleteRecursively()
                        }
                    }
                }
            }
        }
        appScope.launch(Dispatchers.IO) {
            // Allow launcher widget-restore broadcasts to remap IDs before pruning orphaned configs.
            kotlinx.coroutines.delay(5_000L)
            runCatching {
                val activeListIds = CountdownAppWidgetProvider.getAppWidgetIds(this@TimeApplication).toSet()
                val activeSingleIds = SingleEventWidgetProvider.getAppWidgetIds(this@TimeApplication).toSet()
                WidgetConfigRepository(this@TimeApplication).pruneOrphanedWidgets(activeListIds, activeSingleIds)
            }
        }
        observeThemeModeChanges()
        appScope.launch(Dispatchers.IO) {
            // Finish owners from the previous process before any Activity can register a new undo.
            EventImageStore.releasePreviousUndoReferences(this@TimeApplication)
            kotlinx.coroutines.delay(1000)
            try {
                EventImageStore.cleanupRegisteredImages(this@TimeApplication) {
                    var retries = 5
                    var result: Set<String>? = null
                    while (retries > 0 && result == null) {
                        try {
                            result = repository.getAllEventsSnapshot().mapNotNullTo(mutableSetOf()) { it.imagePath }
                        } catch (e: Exception) {
                            retries--
                            if (retries == 0) throw e
                            kotlinx.coroutines.delay(2000)
                        }
                    }
                    result ?: emptySet()
                }
            } catch (e: Exception) {
                android.util.Log.e("TimeApplication", "Image cleanup failed safely", e)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val current = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val localeTag = newConfig.locales.toLanguageTags()
        val localeChanged = localeTag != lastLocaleTag && lastLocaleTag.isNotEmpty()
        if (localeChanged) {
            syncPlatformLocaleIfNeeded(enqueueRescheduleOnChange = true)
            ReminderNotificationDelivery.ensureChannels(this)
        }
        if ((lastUiModeNight != current && lastUiModeNight != -1) ||
            lastFontScale != newConfig.fontScale ||
            localeChanged
        ) {
            refreshWidgetsOnThemeChange()
        }
        lastUiModeNight = current
        lastFontScale = newConfig.fontScale
        lastLocaleTag = localeTag
    }

    /** 系统深浅模式切换时刷新小组件，使桌面小组件跟随系统主题 */
    private fun refreshWidgetsOnThemeChange() {
        WidgetUpdater.refreshCountdownWidgets(this)
    }

    private fun observeThemeModeChanges() {
        appScope.launch {
            userPrefs.themeModeFlow.collectLatest { themeMode ->
                val previous = lastThemeMode
                lastThemeMode = themeMode
                if (previous != null && previous != themeMode) {
                    refreshWidgetsOnThemeChange()
                }
            }
        }
    }
}
