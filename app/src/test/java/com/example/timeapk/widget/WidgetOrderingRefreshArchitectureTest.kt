package com.example.timeapk.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WidgetOrderingRefreshArchitectureTest {
    @Test
    fun collectionCallbackNeverWaitsForThePublishingProviderLock() {
        val service = mainSource("widget/CountdownWidgetService.kt").readText(Charsets.UTF_8)

        assertFalse(service.contains("WidgetRefreshCoordinator.runLatestSnapshot"))
        assertTrue(service.contains("Binder.clearCallingIdentity()"))
        assertTrue(service.contains("Binder.restoreCallingIdentity(identityToken)"))
    }

    @Test
    fun clockChangeRefreshUsesNonExportedInternalReceiverWithOwnedAsyncLifetime() {
        val provider = mainSource("widget/CountdownAppWidgetProvider.kt").readText(Charsets.UTF_8)
        val internalReceiver = mainSource("widget/WidgetRefreshReceiver.kt").readText(Charsets.UTF_8)
        val rescheduler = mainSource("notifications/RescheduleBroadcastReceiver.kt").readText(Charsets.UTF_8)
        val manifest = manifestSource().readText(Charsets.UTF_8)
        val clockChangeBranch = rescheduler.substringAfter("Intent.ACTION_TIME_CHANGED")
            .substringBefore("RescheduleAllWorker.enqueue")
        val receive = internalReceiver.substringAfter("override fun onReceive(")
        val providerReceive = provider.substringAfter("override fun onReceive(")
            .substringBefore("override fun onUpdate(")
        val internalManifestReceiver = manifest.substringAfter("android:name=\".widget.WidgetRefreshReceiver\"")
            .substringBefore("</receiver>")

        assertFalse(rescheduler.contains("refreshAllWidgets("))
        assertTrue(internalReceiver.contains("ACTION_REFRESH_CLOCK_CHANGED"))
        assertTrue(clockChangeBranch.contains("Intent(context, WidgetRefreshReceiver::class.java)"))
        assertTrue(clockChangeBranch.contains(".setAction(WidgetRefreshReceiver.ACTION_REFRESH_CLOCK_CHANGED)"))
        assertTrue(clockChangeBranch.contains("context.sendBroadcast"))
        assertTrue(receive.contains("ACTION_REFRESH_CLOCK_CHANGED"))
        assertTrue(receive.contains("if (action != ACTION_REFRESH_CLOCK_CHANGED)"))
        assertTrue(receive.contains("refreshNow("))
        assertTrue(receive.contains("goAsync()"))
        assertTrue(receive.substringAfter("ACTION_REFRESH_CLOCK_CHANGED").contains("if (countdownIds.isNotEmpty())"))
        assertFalse(providerReceive.contains("ACTION_REFRESH_CLOCK_CHANGED"))
        assertFalse(providerReceive.contains("ACTION_REFRESH_DATE_BOUNDARY"))
        assertTrue(internalManifestReceiver.contains("android:exported=\"false\""))
    }

    @Test
    fun widgetDateBoundaryAlarmIsExplicitAndRearmedAcrossLifecycleAndClockChanges() {
        val manifest = manifestSource().readText(Charsets.UTF_8)
        val provider = mainSource("widget/CountdownAppWidgetProvider.kt").readText(Charsets.UTF_8)
        val internalReceiver = mainSource("widget/WidgetRefreshReceiver.kt").readText(Charsets.UTF_8)
        val scheduler = mainSource("widget/WidgetDateBoundaryScheduler.kt").readText(Charsets.UTF_8)
        val rescheduler = mainSource("notifications/RescheduleBroadcastReceiver.kt").readText(Charsets.UTF_8)
        val application = mainSource("TimeApplication.kt").readText(Charsets.UTF_8)
        val widgetReceiver = manifest.substringAfter("android:name=\".widget.CountdownAppWidgetProvider\"")
            .substringBefore("</receiver>")

        assertFalse(widgetReceiver.contains("android.intent.action.CONFIGURATION_CHANGED"))
        val configurationCallback = application.substringAfter("override fun onConfigurationChanged(")
            .substringBefore("private fun refreshWidgetsOnThemeChange(")
        assertTrue(configurationCallback.contains("refreshWidgetsOnThemeChange()"))
        assertTrue(scheduler.contains("Intent(context, WidgetRefreshReceiver::class.java)"))
        assertTrue(scheduler.contains(".setAction(WidgetRefreshReceiver.ACTION_REFRESH_DATE_BOUNDARY)"))
        assertTrue(scheduler.contains("PendingIntent.FLAG_UPDATE_CURRENT"))
        assertTrue(scheduler.contains("PendingIntent.FLAG_IMMUTABLE"))
        assertTrue(scheduler.contains("AlarmManager.RTC_WAKEUP"))
        assertTrue(scheduler.contains("setExactAndAllowWhileIdle"))
        assertTrue(scheduler.contains("setAndAllowWhileIdle"))
        // 4.3: the widget boundary prefers an exact alarm when the user already granted exact
        // reminders, and stays inexact otherwise. USE_EXACT_ALARM is still never requested.
        assertFalse(manifest.contains("android.permission.USE_EXACT_ALARM"))
        assertTrue(
            listOf(java.io.File("src/play/AndroidManifest.xml"), java.io.File("app/src/play/AndroidManifest.xml"))
                .first { it.exists() }
                .readText(Charsets.UTF_8)
                .contains("android:name=\"android.permission.SCHEDULE_EXACT_ALARM\"")
        )

        listOf(
            "override fun onEnabled(",
            "override fun onUpdate(",
            "override fun onAppWidgetOptionsChanged(",
            "override fun onDeleted(",
            "override fun onRestored(",
            "override fun onDisabled("
        ).forEach { callback ->
            val section = provider.substringAfter(callback).substringBefore("override fun", provider.substringAfter(callback))
            assertTrue("$callback must maintain the date-boundary alarm", section.contains("WidgetDateBoundaryScheduler"))
        }
        assertTrue(internalReceiver.contains("ACTION_REFRESH_DATE_BOUNDARY"))
        assertTrue(internalReceiver.substringAfter("ACTION_REFRESH_DATE_BOUNDARY").contains("refreshNow("))
        assertTrue(internalReceiver.substringAfter("ACTION_REFRESH_DATE_BOUNDARY").contains("scheduleOrCancel("))

        listOf(
            "Intent.ACTION_BOOT_COMPLETED",
            "Intent.ACTION_TIME_CHANGED",
            "Intent.ACTION_TIMEZONE_CHANGED",
            "Intent.ACTION_MY_PACKAGE_REPLACED"
        ).forEach { action ->
            val branch = rescheduler.substringAfter(action)
            assertTrue("$action must re-arm the widget boundary alarm", branch.contains("WidgetDateBoundaryScheduler.scheduleOrCancel(context)"))
        }

        val receive = provider.substringAfter("override fun onReceive(").substringBefore("override fun onUpdate(")
        assertTrue(receive.contains("getAppWidgetIds(context, appWidgetManager)"))
        assertTrue(receive.contains("launchRefresh("))
        assertTrue(receive.contains("goAsync()"))
        assertTrue(receive.contains("if (appWidgetIds.isEmpty() && singleIds.isEmpty()) return"))
        assertEquals(1, receive.windowed("super.onReceive(context, intent)".length)
            .count { it == "super.onReceive(context, intent)" })
    }

    @Test
    fun providerUsesSuspendLoadingAndAlwaysFinishesPendingResult() {
        val provider = mainSource("widget/CountdownAppWidgetProvider.kt").readText(Charsets.UTF_8)
        val resolver = mainSource("widget/WidgetContentResolver.kt").readText(Charsets.UTF_8)
        val service = mainSource("widget/CountdownWidgetService.kt").readText(Charsets.UTF_8)

        assertFalse(provider.contains("runBlocking"))
        assertFalse(resolver.contains("runBlocking"))
        assertEquals(5, provider.windowed("goAsync()".length).count { it == "goAsync()" })
        val onRestored = provider.substringAfter("override fun onRestored(").substringBefore("override fun onDisabled(")
        assertTrue(onRestored.contains("finally {"))
        assertTrue(onRestored.substringAfter("finally {").contains("pending.finish()"))
        val launchRefresh = provider.substringAfter("private fun launchRefresh(")
            .substringBefore("internal fun buildWidgetRemoteViews(")
        val nullApplicationPath = launchRefresh.substringAfter("if (app == null) {").substringBefore("app.launchAppTask")
        val activeApplicationPath = launchRefresh.substringAfter("app.launchAppTask")
        assertTrue(nullApplicationPath.contains("pendingResult.finish()"))
        assertTrue(nullApplicationPath.contains("return"))
        assertTrue(activeApplicationPath.contains("try {"))
        assertTrue(activeApplicationPath.substringAfter("finally {").contains("pendingResult.finish()"))
        assertTrue(resolver.contains("suspend fun load("))
        assertTrue(service.contains("runBlocking(Dispatchers.IO)"))
        val identitySection = service.substringAfter("val identityToken = Binder.clearCallingIdentity()")
        assertTrue(identitySection.contains("finally {"))
        assertTrue(identitySection.substringAfter("finally {").contains("Binder.restoreCallingIdentity(identityToken)"))
    }

    @Test
    fun everyProviderRefreshPathUsesOneSharedCoordinator() {
        val provider = mainSource("widget/CountdownAppWidgetProvider.kt").readText(Charsets.UTF_8)
        val updater = mainSource("widget/WidgetUpdater.kt").readText(Charsets.UTF_8)
        val coordinator = mainSource("widget/WidgetRefreshCoordinator.kt").readText(Charsets.UTF_8)

        val refreshAll = provider.substringAfter("fun refreshAllWidgets(").substringBefore("fun getAppWidgetIds(")
        val coordinated = provider.substringAfter("private suspend fun runCoordinatedRefresh(")
            .substringBefore("private suspend fun refreshWidgets(")
        val launchRefresh = provider.substringAfter("private fun launchRefresh(").substringBefore("internal fun buildWidgetRemoteViews(")
        assertTrue(refreshAll.contains("runCoordinatedRefresh(app"))
        assertTrue(launchRefresh.contains("runCoordinatedRefresh(app"))
        assertTrue(coordinated.contains("WidgetRefreshCoordinator.runLatestSnapshot"))
        assertTrue(coordinated.contains("refreshWidgets(app"))
        assertEquals(1, provider.windowed("refreshWidgets(app".length).count { it == "refreshWidgets(app" })
        assertTrue(updater.contains("CountdownAppWidgetProvider.refreshAllWidgets(context)"))
        assertTrue(coordinator.contains("private val refreshMutex = Mutex()"))
        assertTrue(coordinator.contains("refreshMutex.withLock"))
        assertTrue(coordinator.contains("The refresh body reads"))
    }

    @Test
    fun widgetConfigSaveAwaitsLauncherRefreshBeforeClosing() {
        val provider = mainSource("widget/CountdownAppWidgetProvider.kt").readText(Charsets.UTF_8)
        val activity = mainSource("widget/WidgetConfigActivity.kt").readText(Charsets.UTF_8)
        val save = activity.substringAfter("onSaveClick = {")
            .substringBefore("onSaved()", missingDelimiterValue = "")

        assertTrue(provider.contains("suspend fun refreshAllWidgetsAndAwait("))
        assertTrue(provider.contains("suspend fun refreshWidgetAndAwait("))
        assertTrue(save.contains("repository.setConfigForWidget(appWidgetId, config)"))
        assertTrue(save.contains("CountdownAppWidgetProvider.refreshWidgetAndAwait(context, appWidgetId)"))
        assertFalse(save.contains("CountdownAppWidgetProvider.refreshAllWidgets(context)"))
        assertTrue(activity.substringAfter(save).contains("onSaved()"))
    }

    @Test
    fun allProviderCallbacksLaunchAsyncRefreshes() {
        val provider = mainSource("widget/CountdownAppWidgetProvider.kt").readText(Charsets.UTF_8)
        val configuration = provider.substringAfter("override fun onReceive(").substringBefore("override fun onUpdate(")
        val update = provider.substringAfter("override fun onUpdate(").substringBefore("override fun onAppWidgetOptionsChanged(")
        val options = provider.substringAfter("override fun onAppWidgetOptionsChanged(").substringBefore("override fun onDeleted(")

        listOf(configuration, update, options).forEach { callback ->
            assertTrue(callback.contains("launchRefresh("))
            assertTrue(callback.contains("goAsync()"))
        }
    }

    @Test
    fun widgetServiceIsTheOnlyWidgetBlockingBridge() {
        val widgetSources = mainSource("widget").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        val blockingSources = widgetSources.filter { it.readText(Charsets.UTF_8).contains("runBlocking") }

        assertEquals(listOf("CountdownWidgetService.kt"), blockingSources.map(File::getName))
    }

    @Test
    fun themeAdaptiveRemoteViewsReapplyColorsWithoutFreezingTheAutomaticPalette() {
        val provider = mainSource("widget/CountdownAppWidgetProvider.kt").readText(Charsets.UTF_8)
        val service = mainSource("widget/CountdownWidgetService.kt").readText(Charsets.UTF_8)
        val single = mainSource("widget/SingleEventWidgetProvider.kt").readText(Charsets.UTF_8)
        val colorApplier = mainSource("widget/WidgetTextColors.kt").readText(Charsets.UTF_8)
        val providerBuilder = provider.substringAfter("internal fun buildWidgetRemoteViews(")
            .substringBefore("private fun resolveSizeBucket(")
        val rowBuilder = service.substringAfter("internal fun buildWidgetItemRemoteViews(")
        val singleBuilder = single.substringAfter("internal fun buildViews(")
            .substringBefore("private fun openIntent(")

        listOf(providerBuilder, rowBuilder, singleBuilder).forEach { builder ->
            assertTrue(builder.contains("setWidgetTextColors("))
            assertFalse(builder.contains("if (!renderStyle.useThemeTextColors)"))
            assertFalse(builder.contains("if (!style.useThemeTextColors)"))
        }
        assertTrue(providerBuilder.contains("secondaryIds = intArrayOf(R.id.widget_empty)"))
        assertTrue(rowBuilder.contains("primaryIds = intArrayOf(R.id.widget_item_title)"))
        assertTrue(rowBuilder.contains("accentIds = intArrayOf(R.id.widget_item_value)"))
        assertTrue(colorApplier.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && style.useThemeTextColors"))
        assertTrue(colorApplier.contains("setColor(id, \"setTextColor\", colorResource)"))
        assertTrue(colorApplier.contains("setColorInt(id, \"setTextColor\", light, dark)"))
        assertTrue(colorApplier.contains("context.getColor(colorResource)"))
    }

    @Test
    fun homeDragCallbacksReadCurrentStateAndCaptureIdsAtFirstMove() {
        val source = com.example.timeapk.HomeSourceFiles.combined()
        val reorderSetup = source.substringAfter("val reorderState = rememberReorderableLazyListState(")
            .substringBefore("AnimatedContent(")
        val move = reorderSetup.substringAfter("onMove =").substringBefore("onDragEnd =")
        val dragEnd = source.substringAfter("val finishReorder: () -> Unit = {")
            .substringBefore("val reorderState =")

        assertTrue(source.contains("val latestDragEnabled by rememberUpdatedState(dragEnabled)"))
        assertTrue(source.contains("val latestDisplayedIds by rememberUpdatedState("))
        assertTrue(source.contains("val latestViewModel by rememberUpdatedState(viewModel)"))
        assertTrue(source.contains("var visibleIdsAtDragStart by remember { mutableStateOf<List<Int>?>(null) }"))
        assertTrue(move.contains("if (visibleIdsAtDragStart == null)"))
        assertTrue(move.contains("visibleIdsAtDragStart = latestDisplayedIds"))
        assertTrue(move.indexOf("visibleIdsAtDragStart = latestDisplayedIds") < move.indexOf("orderedList.removeAt"))
        assertTrue(dragEnd.contains("val visibleIds = visibleIdsAtDragStart"))
        assertTrue(dragEnd.contains("visibleIdsAtDragStart = null"))
        assertTrue(dragEnd.contains("visibleIds = persistenceRequest.visibleIds"))
        assertTrue(!source.contains("val visibleIdsBeforeDrag = displayedList.map"))
    }

    @Test
    fun homeKeepsAReorderedSnapshotOnlyWhileItsPersistenceIsPending() {
        val source = com.example.timeapk.HomeSourceFiles.combined()
        val sync = mainSource("ui/home/HomeListSync.kt").readText(Charsets.UTF_8)
        val dragEnd = source.substringAfter("val finishReorder: () -> Unit = {")
            .substringBefore("val reorderState =")

        assertTrue(source.contains("var pendingLocalReorder by remember"))
        assertTrue(source.contains("decideHomeListTargetSync("))
        assertTrue(!source.contains("shouldKeepCurrentCustomOrder("))
        assertTrue(sync.contains("targetIds == pending.upstreamIds"))
        assertTrue(sync.contains("currentIds == pending.reorderedIds"))
        assertTrue(sync.contains("sortType != SortType.Custom"))
        assertTrue(dragEnd.contains("homeReorderPersistenceRequestOrNull("))
        assertTrue(
            dragEnd.indexOf("pendingLocalReorder =") < dragEnd.indexOf("dragInProgress = false")
        )
        assertTrue(dragEnd.contains("onPersistenceResult ="))
        assertTrue(dragEnd.contains("if (pendingLocalReorder == persistenceRequest.snapshot)"))
    }

    @Test
    fun homeSerializesReorderPersistenceAndRejectsInvalidDragEnds() {
        val source = com.example.timeapk.HomeSourceFiles.combined()
        val reorderSetup = source.substringAfter("val reorderState = rememberReorderableLazyListState(")
            .substringBefore("AnimatedContent(")
        val move = reorderSetup.substringAfter("onMove =").substringBefore("onDragEnd =")
        val dragEnd = source.substringAfter("val finishReorder: () -> Unit = {")
            .substringBefore("val reorderState =")

        assertTrue(source.contains("val dragEnabled = canStartHomeReorder(sortType, pendingLocalReorder)"))
        assertTrue(move.contains("latestDragEnabled && pendingLocalReorder == null"))
        assertTrue(dragEnd.contains("homeReorderPersistenceRequestOrNull("))
        assertTrue(dragEnd.contains("dragEnabledAtEnd = latestDragEnabled"))
        assertTrue(dragEnd.contains("if (persistenceRequest != null)"))
        assertTrue(dragEnd.contains("pendingLocalReorder = persistenceRequest.snapshot"))
        assertTrue(dragEnd.contains("visibleIds = persistenceRequest.visibleIds"))
        assertTrue(dragEnd.contains("reorderedVisibleIds = persistenceRequest.reorderedVisibleIds"))
        assertTrue(
            dragEnd.indexOf("pendingLocalReorder = persistenceRequest.snapshot") <
                dragEnd.indexOf("latestViewModel.updateCustomEventOrder(")
        )
    }

    @Test
    fun dragEndingAfterSortModeChangeCannotLeavePendingWithoutAWrite() {
        val source = com.example.timeapk.HomeSourceFiles.combined()
        val dragEnd = source.substringAfter("val finishReorder: () -> Unit = {")
            .substringBefore("val reorderState =")

        assertTrue(dragEnd.contains("val persistenceRequest = homeReorderPersistenceRequestOrNull("))
        assertEquals(2, dragEnd.windowedSequence("if (persistenceRequest != null)".length)
            .count { it == "if (persistenceRequest != null)" })
        assertTrue(!dragEnd.contains("if (reorderSnapshot != null)"))
        assertTrue(!dragEnd.contains("latestDragEnabled && visibleIds"))
    }

    @Test
    fun persistedHomeReorderSettlesFromLatestAuthoritativeInputsBeforeUnlocking() {
        val source = com.example.timeapk.HomeSourceFiles.combined()
        val viewModel = mainSource("ui/home/HomeViewModel.kt").readText(Charsets.UTF_8)
        val dragEnd = source.substringAfter("val finishReorder: () -> Unit = {")
            .substringBefore("val reorderState =")
        val persistenceCallback = dragEnd.substringAfter("onPersistenceResult =")

        assertTrue(source.contains("val latestDisplayedItems by rememberUpdatedState(displayedList)"))
        assertTrue(source.contains("val latestPinnedEventIds by rememberUpdatedState(pinnedEventIds)"))
        assertTrue(persistenceCallback.contains("settlePersistedHomeReorder("))
        assertTrue(persistenceCallback.contains("persistedMergedIds = persistedMergedIds"))
        assertTrue(persistenceCallback.contains("pinnedEventIds = latestPinnedEventIds"))
        assertTrue(persistenceCallback.contains("orderedList.replaceWithOrderedItems("))
        assertTrue(
            persistenceCallback.indexOf("orderedList.replaceWithOrderedItems(") <
                persistenceCallback.indexOf("pendingLocalReorder = null")
        )
        assertTrue(viewModel.contains("onPersistenceResult: (List<Int>?) -> Unit"))
        assertTrue(viewModel.contains("onPersistenceResult(mergedIds)"))
        assertTrue(viewModel.contains("if (!persisted) onPersistenceResult(null)"))
    }

    @Test
    fun displayedTargetChangesNeverReleaseAnInFlightReorder() {
        val source = com.example.timeapk.HomeSourceFiles.combined()
        val snapshotSync = source.substringAfter("fun applyDisplayedListSnapshot(")
            .substringBefore("if (orderedList.isEmpty() && displayedList.isNotEmpty())")
        val dragEnd = source.substringAfter("val finishReorder: () -> Unit = {")
            .substringBefore("val reorderState =")
        val persistenceCallback = dragEnd.substringAfter("onPersistenceResult =")

        assertTrue(snapshotSync.contains("decideHomeListTargetSync("))
        assertTrue(!snapshotSync.contains("pendingLocalReorder = null"))
        assertEquals(1, source.windowedSequence("pendingLocalReorder = null".length)
            .count { it == "pendingLocalReorder = null" })
        assertTrue(persistenceCallback.contains("pendingLocalReorder = null"))
        assertTrue(!persistenceCallback.contains("updateCustomEventOrder("))
    }

    @Test
    fun widgetResolverReadsAndAppliesThePersistedHomeSortType() {
        val source = mainSource("widget/WidgetContentResolver.kt").readText(Charsets.UTF_8)

        assertTrue(source.contains("prefs.sortTypeFlow.first()"))
        assertTrue(source.contains("filterAndSortStates(it, config, pinnedEventIds, customEventOrder, homeSortType)"))
        assertTrue(source.contains("SORT_HOME -> applyHomeSort("))
        assertTrue(source.contains("sortType = homeSortType"))
    }

    @Test
    fun homeOrderingPreferenceChangesRefreshWidgetsAfterPersistence() {
        val viewModel = mainSource("ui/home/HomeViewModel.kt").readText(Charsets.UTF_8)
        val homeScreen = com.example.timeapk.HomeSourceFiles.combined()
        val detailScreen = com.example.timeapk.DetailSourceFiles.combined()

        assertPersistedBeforeRefresh(
            source = viewModel.substringAfter("fun updateSortType(type: SortType)").substringBefore("suspend fun deleteEvent"),
            persistence = "userPrefs.setSortType(type.ordinal)"
        )
        assertPersistedBeforeRefresh(
            source = viewModel.substringAfter("fun updateCustomEventOrder(").substringBefore("suspend fun deleteEvent"),
            persistence = "userPrefs.setCustomEventOrder(mergedIds)"
        )
        val dragEnd = homeScreen.substringAfter("val finishReorder: () -> Unit = {")
            .substringBefore("val reorderState =")
        assertTrue(dragEnd.contains("latestViewModel.updateCustomEventOrder("))
        assertTrue(!dragEnd.contains("prefs.setCustomEventOrder("))
        assertPersistedBeforeRefresh(
            source = detailScreen.substringAfter("onPinClick =").substringBefore("onEditClick ="),
            persistence = "prefs.togglePinnedEventId(eventState.event.id)"
        )
    }

    private fun assertPersistedBeforeRefresh(source: String, persistence: String) {
        val persistenceIndex = source.indexOf(persistence)
        val refreshIndex = source.indexOf("WidgetUpdater.refreshCountdownWidgets")
        assertTrue("Missing persistence call: $persistence", persistenceIndex >= 0)
        assertTrue("Widget refresh must follow persistence: $persistence", refreshIndex > persistenceIndex)
    }

    private fun mainSource(relative: String): File {
        return listOf(
            File("src/main/java/com/example/timeapk/$relative"),
            File("app/src/main/java/com/example/timeapk/$relative")
        ).firstOrNull(File::exists) ?: error("Missing source: $relative")
    }

    private fun manifestSource(): File {
        return listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).firstOrNull(File::exists) ?: error("Missing AndroidManifest.xml")
    }
}
