package com.example.timeapk.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.net.toUri
import com.example.timeapk.AppShortcutManager
import com.example.timeapk.MainActivity
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.ui.theme.DEFAULT_FONT_PRESET
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CountdownAppWidgetProvider : AppWidgetProvider() {
    companion object {
        private const val QUICK_ADD_REQUEST_CODE_BASE = 30_000

        fun refreshAllWidgets(context: Context) {
            val app = context.applicationContext as? TimeApplication ?: return
            app.launchAppTask {
                refreshAllWidgetsAndAwait(context)
            }
        }

        suspend fun refreshAllWidgetsAndAwait(context: Context) {
            val app = context.applicationContext as? TimeApplication ?: return
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = getAppWidgetIds(context, appWidgetManager)
            if (ids.isEmpty()) return
            withContext(Dispatchers.IO) {
                runCoordinatedRefresh(app, appWidgetManager, ids)
            }
        }

        suspend fun refreshWidgetAndAwait(context: Context, appWidgetId: Int) {
            val app = context.applicationContext as? TimeApplication ?: return
            val appWidgetManager = AppWidgetManager.getInstance(context)
            withContext(Dispatchers.IO) {
                runCoordinatedRefresh(app, appWidgetManager, intArrayOf(appWidgetId))
            }
        }

        fun getAppWidgetIds(
            context: Context,
            appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context)
        ): IntArray {
            val provider = ComponentName(context, CountdownAppWidgetProvider::class.java)
            return appWidgetManager.getAppWidgetIds(provider)
        }

        private suspend fun runCoordinatedRefresh(
            app: TimeApplication,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            WidgetRefreshCoordinator.runLatestSnapshot {
                refreshWidgets(app, appWidgetManager, appWidgetIds)
            }
        }

        private suspend fun refreshWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            if (appWidgetIds.isEmpty()) return
            val repository = WidgetConfigRepository(context)
            val defaultConfig = repository.getDefaultConfig()
            val instanceConfigs = repository.getInstanceConfigs()
            val themeSnapshot = WidgetThemeResolver.resolveFromPreferences(context)
            appWidgetIds.forEach { appWidgetId ->
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                val sizeBucket = resolveSizeBucket(options)
                val config = instanceConfigs[appWidgetId] ?: defaultConfig
                val (widthDp, heightDp) = WidgetSizeBucket.resolveRenderSizeDp(
                    context = context,
                    options = options,
                    fallbackWidthDp = WidgetSizeBucket.nominalDimensionDp(config.widthCells),
                    fallbackHeightDp = WidgetSizeBucket.nominalDimensionDp(config.heightCells)
                )
                val snapshot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    WidgetContentResolver.load(
                        context = context,
                        appWidgetId = appWidgetId,
                        sizeBucket = sizeBucket,
                        configOverride = config,
                        previewWidthDp = widthDp,
                        previewHeightDp = heightDp
                    )
                } else {
                    null
                }
                val views = buildWidgetRemoteViews(
                    context = context,
                    appWidgetId = appWidgetId,
                    sizeBucket = sizeBucket,
                    config = config,
                    themeSnapshot = themeSnapshot,
                    widthDp = widthDp,
                    heightDp = heightDp,
                    snapshot = snapshot
                )
                appWidgetManager.updateAppWidget(appWidgetId, views)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    notifyWidgetListChanged(appWidgetManager, appWidgetId)
                }
            }
        }

        internal suspend fun refreshNow(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val app = context.applicationContext as? TimeApplication ?: return
            withContext(Dispatchers.IO) {
                runCoordinatedRefresh(app, appWidgetManager, appWidgetIds)
            }
        }

        internal fun launchRefresh(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            pendingResult: PendingResult,
            includeSingleEventWidgets: Boolean = false
        ) {
            val app = context.applicationContext as? TimeApplication
            if (app == null) {
                pendingResult.finish()
                return
            }
            app.launchAppTask {
                try {
                    withContext(Dispatchers.IO) {
                        if (appWidgetIds.isNotEmpty()) {
                            runCoordinatedRefresh(app, appWidgetManager, appWidgetIds)
                        }
                        if (includeSingleEventWidgets) {
                            SingleEventWidgetProvider.refreshAllAndAwait(app)
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }

        internal fun buildWidgetRemoteViews(
            context: Context,
            appWidgetId: Int,
            sizeBucket: Int,
            config: WidgetConfig,
            themeSnapshot: WidgetThemeSnapshot,
            attachRemoteAdapter: Boolean = true,
            widthDp: Int = 220,
            heightDp: Int = 220,
            snapshot: WidgetContentSnapshot? = null
        ): RemoteViews {
            val openAppPendingIntent = createOpenAppPendingIntent(context, appWidgetId)
            val quickAddPendingIntent = createQuickAddPendingIntent(context, appWidgetId)
            val renderStyle = snapshot?.renderStyle ?: WidgetRenderPolicy.resolve(config, themeSnapshot)
            val textStyle = snapshot?.textStyle ?: WidgetStylePolicy.resolve(sizeBucket, config.fontScale, config.densityMode)

            return RemoteViews(context.packageName, renderStyle.rootLayoutResId).apply {
                setWidgetBackground(context, renderStyle, widthDp, heightDp)
                setWidgetTextColors(context, renderStyle, secondaryIds = intArrayOf(R.id.widget_empty))
                setTextViewTextSize(R.id.widget_empty, TypedValue.COMPLEX_UNIT_SP, textStyle.emptyTextSp)
                setTextViewText(R.id.widget_empty, widgetLanguageContext(context).getString(R.string.home_empty_title))
                if (attachRemoteAdapter) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && snapshot != null) {
                        val builder = RemoteViews.RemoteCollectionItems.Builder()
                            .setHasStableIds(true)
                            .setViewTypeCount(2)
                        snapshot.items.forEach { item ->
                            builder.addItem(
                                item.eventId.toLong(),
                                buildWidgetItemRemoteViews(
                                    context = context,
                                    item = item,
                                    textStyle = snapshot.textStyle,
                                    renderStyle = renderStyle,
                                    widthDp = snapshot.widthDp,
                                    fontPreset = snapshot.fontPreset
                                )
                            )
                        }
                        setRemoteAdapter(R.id.widget_list, builder.build())
                    } else {
                        setWidgetListRemoteAdapter(
                            createRemoteAdapterIntent(
                                context = context,
                                appWidgetId = appWidgetId,
                                sizeBucket = sizeBucket,
                                config = config,
                                themeSnapshot = themeSnapshot,
                                fontPreset = snapshot?.fontPreset ?: DEFAULT_FONT_PRESET
                            )
                        )
                    }
                    setPendingIntentTemplate(R.id.widget_list, openAppPendingIntent)
                }
                setEmptyView(R.id.widget_list, R.id.widget_empty)
                setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)
                setOnClickPendingIntent(R.id.widget_empty, quickAddPendingIntent)
            }
        }

        private fun resolveSizeBucket(options: Bundle): Int {
            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
            val maxWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidthDp)
            val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val maxHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeightDp)
            return WidgetSizeBucket.resolve(minWidthDp, maxWidthDp, minHeightDp, maxHeightDp)
        }

        private fun createOpenAppPendingIntent(
            context: Context,
            appWidgetId: Int
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            return PendingIntent.getActivity(
                context,
                appWidgetId,
                intent,
                flags
            )
        }

        private fun createQuickAddPendingIntent(
            context: Context,
            appWidgetId: Int
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = AppShortcutManager.ADD_DATE
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getActivity(
                context,
                QUICK_ADD_REQUEST_CODE_BASE + appWidgetId,
                intent,
                flags
            )
        }

        private fun createRemoteAdapterIntent(
            context: Context,
            appWidgetId: Int,
            sizeBucket: Int,
            config: WidgetConfig,
            themeSnapshot: WidgetThemeSnapshot,
            fontPreset: Int = DEFAULT_FONT_PRESET
        ): Intent {
            return Intent(context, CountdownWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(WidgetSizeBucket.EXTRA_SIZE_BUCKET, sizeBucket)
                data = buildWidgetRemoteAdapterDataUri(
                    appWidgetId = appWidgetId,
                    sizeBucket = sizeBucket,
                    config = config,
                    themeKey = "${themeSnapshot.remoteCollectionKey}-f$fontPreset"
                )
            }
        }

        @Suppress("DEPRECATION")
        private fun RemoteViews.setWidgetListRemoteAdapter(intent: Intent) {
            setRemoteAdapter(R.id.widget_list, intent)
        }

        @Suppress("DEPRECATION")
        private fun notifyWidgetListChanged(
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_list)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_DATE_CHANGED) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val appWidgetIds = getAppWidgetIds(context, appWidgetManager)
            val singleIds = SingleEventWidgetProvider.getAppWidgetIds(context, appWidgetManager)
            WidgetDateBoundaryScheduler.scheduleOrCancel(context)
            // Single-event widgets rely on the same date boundary, so refresh both families.
            if (appWidgetIds.isEmpty() && singleIds.isEmpty()) return
            launchRefresh(
                context,
                appWidgetManager,
                appWidgetIds,
                goAsync(),
                includeSingleEventWidgets = singleIds.isNotEmpty()
            )
            return
        }
        super.onReceive(context, intent)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetDateBoundaryScheduler.scheduleOrCancel(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        WidgetDateBoundaryScheduler.scheduleOrCancel(context)
        launchRefresh(context, appWidgetManager, appWidgetIds, goAsync())
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetDateBoundaryScheduler.scheduleOrCancel(context)
        launchRefresh(context, appWidgetManager, intArrayOf(appWidgetId), goAsync())
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetDateBoundaryScheduler.scheduleOrCancel(context)
        val pending = goAsync()
        val app = context.applicationContext as? TimeApplication
        if (app == null) {
            pending.finish()
            return
        }
        app.launchAppTask {
            try {
                val repository = WidgetConfigRepository(app)
                appWidgetIds.forEach { id ->
                    repository.removeConfigForWidget(id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray?, newWidgetIds: IntArray?) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        WidgetDateBoundaryScheduler.scheduleOrCancel(context)
        val pending = goAsync()
        val app = context.applicationContext as? TimeApplication
        if (app == null) {
            pending.finish()
            return
        }
        app.launchAppTask {
            try {
                withContext(Dispatchers.IO) {
                    WidgetConfigRepository(app).remapListWidgetIds(oldWidgetIds, newWidgetIds)
                    val validNewIds = newWidgetIds
                        ?.filter { it != AppWidgetManager.INVALID_APPWIDGET_ID && it > 0 }
                        ?.toIntArray()
                    if (validNewIds != null && validNewIds.isNotEmpty()) {
                        refreshNow(app, AppWidgetManager.getInstance(app), validNewIds)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetDateBoundaryScheduler.scheduleOrCancel(context)
    }
}

internal fun buildWidgetRemoteAdapterDataUri(
    appWidgetId: Int,
    sizeBucket: Int,
    config: WidgetConfig,
    themeKey: String
): android.net.Uri {
    return buildWidgetRemoteAdapterDataUriString(
        appWidgetId = appWidgetId,
        sizeBucket = sizeBucket,
        config = config,
        themeKey = themeKey
    ).toUri()
}

internal fun buildWidgetRemoteAdapterDataUriString(
    appWidgetId: Int,
    sizeBucket: Int,
    config: WidgetConfig,
    themeKey: String
): String {
    val clean = config.sanitize()
    return ("glimmer://widget/$appWidgetId" +
        "?size=$sizeBucket" +
        "&width=${clean.widthCells}" +
        "&height=${clean.heightCells}" +
        "&appearance=${clean.appearancePreset}" +
        "&opacity=${clean.backgroundOpacityPercent}" +
        "&density=${clean.densityMode}" +
        "&scope=${clean.contentScope}" +
        "&sort=${clean.sortMode}" +
        "&font=${(clean.fontScale * 100).toInt()}" +
        "&theme=$themeKey" +
        "&key=${clean.cacheKey}")
}
