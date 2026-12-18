package com.example.timeapk.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.example.timeapk.TimeApplication
import com.example.timeapk.ui.home.toEventUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * 在事件数据变更后主动刷新倒计时小组件，使列表即时同步，并在 API 35+ 上同步系统选择器实时预览。
 */
object WidgetUpdater {
    fun refreshCountdownWidgets(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        if (SingleEventWidgetProvider.getAppWidgetIds(context, appWidgetManager).isNotEmpty()) {
            SingleEventWidgetProvider.refreshAll(context)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            (context.applicationContext as? TimeApplication)?.launchAppTask {
                withContext(Dispatchers.IO) {
                    updateWidgetPreviewsIfSupported(context, appWidgetManager)
                }
            }
        }
        val ids = CountdownAppWidgetProvider.getAppWidgetIds(context, appWidgetManager)
        if (ids.isEmpty()) return
        CountdownAppWidgetProvider.refreshAllWidgets(context)
    }

    suspend fun refreshCountdownWidgetsAndAwait(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        if (SingleEventWidgetProvider.getAppWidgetIds(context, appWidgetManager).isNotEmpty()) {
            SingleEventWidgetProvider.refreshAllAndAwait(context)
        }
        if (CountdownAppWidgetProvider.getAppWidgetIds(context, appWidgetManager).isNotEmpty()) {
            CountdownAppWidgetProvider.refreshAllWidgetsAndAwait(context)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            withContext(Dispatchers.IO) {
                updateWidgetPreviewsIfSupported(context, appWidgetManager)
            }
        }
    }

    private suspend fun updateWidgetPreviewsIfSupported(
        context: Context,
        appWidgetManager: AppWidgetManager
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val app = context.applicationContext as? TimeApplication ?: return
        val categories = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or
            AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
        val localizedContext = widgetLanguageContext(context)
        val repository = WidgetConfigRepository(context)
        val defaultConfig = repository.getDefaultConfig().sanitize()
        val theme = WidgetThemeResolver.resolveFromPreferences(context)

        runCatching {
            val listSnapshot = WidgetContentResolver.load(
                context = context,
                appWidgetId = null,
                sizeBucket = WidgetSizeBucket.STANDARD_SQUARE,
                configOverride = defaultConfig,
                previewWidthDp = 220,
                previewHeightDp = 220
            )
            val cappedSnapshot = listSnapshot.copy(items = listSnapshot.items.take(8))
            val listPreview = CountdownAppWidgetProvider.buildWidgetRemoteViews(
                context = localizedContext,
                appWidgetId = 0,
                sizeBucket = WidgetSizeBucket.STANDARD_SQUARE,
                config = defaultConfig,
                themeSnapshot = theme,
                attachRemoteAdapter = true,
                widthDp = 220,
                heightDp = 220,
                snapshot = cappedSnapshot
            )
            appWidgetManager.setWidgetPreview(
                ComponentName(context, CountdownAppWidgetProvider::class.java),
                categories,
                listPreview
            )
        }

        runCatching {
            val prefs = app.userPrefs
            val milestones = prefs.customMilestonesFlow.first()
            val smartMilestones = prefs.smartMilestonesEnabledFlow.first()
            val showMilestone = prefs.showMilestoneFlow.first()
            val pinned = prefs.pinnedEventIdsFlow.first()
            val dateFormatMode = prefs.dateFormatModeFlow.first()
            val fontPreset = prefs.fontPresetFlow.first()
            val states = app.repository.getAllEventsSnapshot()
                .filterNot { it.isArchived }
                .map { it.toEventUiState(milestones, smartMilestones) }
            val target = SingleEventWidgetPolicy.resolveTarget(
                states = states,
                selectedEventId = SINGLE_EVENT_FOLLOW_NEAREST,
                today = LocalDate.now(),
                pinnedEventIds = pinned
            )
            val text = target?.let {
                SingleEventWidgetPolicy.buildText(
                    context = localizedContext,
                    state = it,
                    dateFormatMode = dateFormatMode,
                    displayMode = defaultConfig.displayMode,
                    showMilestone = showMilestone
                )
            }
            val singlePreview = SingleEventWidgetProvider.buildViews(
                context = localizedContext,
                appWidgetId = 0,
                text = text,
                config = defaultConfig,
                theme = theme,
                widthDp = 180,
                heightDp = 180,
                attachClickIntent = false,
                fontPreset = fontPreset
            )
            appWidgetManager.setWidgetPreview(
                ComponentName(context, SingleEventWidgetProvider::class.java),
                categories,
                singlePreview
            )
        }
    }
}
