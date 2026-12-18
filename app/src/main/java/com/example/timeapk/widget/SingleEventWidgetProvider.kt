package com.example.timeapk.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.timeapk.AppShortcutManager
import com.example.timeapk.MainActivity
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.ui.home.toEventUiState
import com.example.timeapk.ui.theme.DEFAULT_FONT_PRESET
import com.example.timeapk.ui.theme.sanitizeFontPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * 单事件大数字小组件：显示一个选定事件（或最近事件）的天数。
 * 背景、圆角、边框与文字对比可沿用默认配置或保存为实例独立配置，实例同时保存选中的事件。
 */
class SingleEventWidgetProvider : AppWidgetProvider() {
    companion object {
        private const val REQUEST_CODE_BASE = 60_000
        private const val QUICK_ADD_REQUEST_CODE_BASE = 70_000
        private const val CYCLE_MODE_REQUEST_CODE_BASE = 80_000
        internal const val ACTION_CYCLE_DISPLAY_MODE =
            "com.example.timeapk.action.CYCLE_SINGLE_EVENT_DISPLAY_MODE"

        fun getAppWidgetIds(
            context: Context,
            appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context)
        ): IntArray = appWidgetManager.getAppWidgetIds(
            ComponentName(context, SingleEventWidgetProvider::class.java)
        )

        fun refreshAll(context: Context) {
            val app = context.applicationContext as? TimeApplication ?: return
            app.launchAppTask { refreshAllAndAwait(app) }
        }

        suspend fun refreshAllAndAwait(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = getAppWidgetIds(context, appWidgetManager)
            if (ids.isEmpty()) return
            withContext(Dispatchers.IO) { refresh(context, appWidgetManager, ids) }
        }

        internal suspend fun refresh(context: Context, appWidgetManager: AppWidgetManager, ids: IntArray) {
            WidgetRefreshCoordinator.runLatestSnapshot {
                refreshLatestSnapshot(context, appWidgetManager, ids)
            }
        }

        private suspend fun refreshLatestSnapshot(context: Context, appWidgetManager: AppWidgetManager, ids: IntArray) {
            val app = context.applicationContext as? TimeApplication ?: return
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
            val repository = WidgetConfigRepository(context)
            val config = repository.getDefaultConfig().sanitize()
            val configurations = repository.getAllSingleEventConfigurations()
            val theme = WidgetThemeResolver.resolveFromPreferences(context)
            val today = LocalDate.now()
            val localizedContext = widgetLanguageContext(context)
            ids.forEach { appWidgetId ->
                val instance = configurations[appWidgetId] ?: SingleEventWidgetConfiguration(SINGLE_EVENT_FOLLOW_NEAREST)
                val target = SingleEventWidgetPolicy.resolveTarget(states, instance.selection, today, pinned)
                val effectiveConfig = instance.appearance ?: config
                val displayMode = instance.displayMode ?: effectiveConfig.displayMode
                val text = target?.let {
                    SingleEventWidgetPolicy.buildText(
                        context = localizedContext,
                        state = it,
                        dateFormatMode = dateFormatMode,
                        displayMode = displayMode,
                        showMilestone = showMilestone,
                        today = today
                    )
                }
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                val (widthDp, heightDp) = WidgetSizeBucket.resolveRenderSizeDp(
                    context = context,
                    options = options,
                    fallbackWidthDp = WidgetSizeBucket.nominalDimensionDp(effectiveConfig.widthCells),
                    fallbackHeightDp = WidgetSizeBucket.nominalDimensionDp(effectiveConfig.heightCells)
                )
                appWidgetManager.updateAppWidget(
                    appWidgetId,
                    buildViews(localizedContext, appWidgetId, text, effectiveConfig, theme, widthDp, heightDp, fontPreset = fontPreset)
                )
            }
        }

        internal fun buildViews(
            context: Context,
            appWidgetId: Int,
            text: SingleEventWidgetText?,
            config: WidgetConfig,
            theme: WidgetThemeSnapshot,
            widthDp: Int,
            heightDp: Int,
            attachClickIntent: Boolean = true,
            fontPreset: Int = DEFAULT_FONT_PRESET
        ): RemoteViews {
            val safeWidthDp = widthDp.coerceAtLeast(1)
            val safeHeightDp = heightDp.coerceAtLeast(1)
            val cleanConfig = config.sanitize()
            val sanitizedFontPreset = sanitizeFontPreset(fontPreset)
            val style = WidgetRenderPolicy.resolve(cleanConfig, theme)
            val layout = WidgetRenderPolicy.resolveSingleEventLayoutResId(cleanConfig)
            val padDp = SingleEventWidgetPolicy.containerPaddingDp(safeWidthDp, safeHeightDp)
            val padPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                padDp.toFloat(),
                context.resources.displayMetrics
            ).roundToInt()
            return RemoteViews(context.packageName, layout).apply {
                setViewPadding(R.id.widget_root, padPx, padPx, padPx, padPx)
                setWidgetBackground(context, style, safeWidthDp, safeHeightDp)
                setWidgetTextColors(
                    context, style,
                    primaryIds = intArrayOf(R.id.single_unit, R.id.single_title),
                    secondaryIds = intArrayOf(R.id.single_label, R.id.single_date),
                    accentIds = intArrayOf(R.id.single_number)
                )
                val scale = cleanConfig.fontScale
                val fallbackNumberSp = if (text?.isToday == true) {
                    SingleEventWidgetPolicy.todayTextSp(
                        context = context,
                        text = text.number,
                        widthDp = safeWidthDp,
                        heightDp = safeHeightDp,
                        fontScale = scale,
                        paddingDp = padDp.toFloat()
                    )
                } else {
                    SingleEventWidgetPolicy.fitNumberTextSp(
                        context = context,
                        numberText = text?.number.orEmpty(),
                        unitText = text?.unit.orEmpty(),
                        widthDp = safeWidthDp,
                        heightDp = safeHeightDp,
                        fontScale = scale,
                        paddingDp = padDp.toFloat()
                    )
                }
                val titleSp = SingleEventWidgetPolicy.fitTitleTextSp(
                    context = context,
                    title = text?.title.orEmpty(),
                    widthDp = safeWidthDp,
                    heightDp = safeHeightDp,
                    paddingDp = padDp,
                    fontScale = scale
                )
                val labelSp = SingleEventWidgetPolicy.labelTextSp(safeWidthDp, safeHeightDp, scale)
                val dateSp = SingleEventWidgetPolicy.dateTextSp(safeWidthDp, safeHeightDp, scale)
                setTextViewTextSize(R.id.single_number, TypedValue.COMPLEX_UNIT_SP, fallbackNumberSp)
                setTextViewTextSize(R.id.single_title, TypedValue.COMPLEX_UNIT_SP, titleSp)
                setInt(R.id.single_title, "setMaxLines", SingleEventWidgetPolicy.titleMaxLines(safeWidthDp, safeHeightDp))
                setTextViewTextSize(R.id.single_label, TypedValue.COMPLEX_UNIT_SP, labelSp)
                setTextViewTextSize(R.id.single_date, TypedValue.COMPLEX_UNIT_SP, dateSp)

                if (text == null) {
                    setContentDescription(R.id.widget_root, context.getString(R.string.home_empty_title))
                    setTextViewText(R.id.single_label, "")
                    setViewVisibility(R.id.single_label, View.GONE)
                    setImageViewResource(R.id.single_hero_image, 0)
                    setViewVisibility(R.id.single_hero_image, View.GONE)
                    setViewVisibility(R.id.single_text_hero_row, View.GONE)
                    setTextViewText(R.id.single_number, "")
                    setViewVisibility(R.id.single_number, View.GONE)
                    setTextViewText(R.id.single_unit, "")
                    setViewVisibility(R.id.single_unit, View.GONE)
                    setTextViewText(R.id.single_title, context.getString(R.string.home_empty_title))
                    setViewVisibility(R.id.single_title, View.VISIBLE)
                    setViewVisibility(R.id.single_date, View.GONE)
                } else {
                    val valuePhrase = listOf(text.label, text.number, text.unit)
                        .filter(String::isNotBlank)
                        .joinToString(" ")
                    setContentDescription(
                        R.id.widget_root,
                        listOf(text.title, valuePhrase, text.dateText)
                            .filter(String::isNotBlank)
                            .joinToString(", ")
                    )
                    setTextViewText(R.id.single_label, text.label)
                    setViewVisibility(R.id.single_label, if (text.label.isEmpty()) View.GONE else View.VISIBLE)
                    setTextViewText(R.id.single_number, text.number)
                    setViewVisibility(R.id.single_number, View.VISIBLE)
                    setTextViewText(R.id.single_unit, text.unit)
                    setViewVisibility(R.id.single_unit, if (text.unit.isEmpty()) View.GONE else View.VISIBLE)

                    val lightUseLightText = WidgetRenderPolicy.resolveUseLightText(cleanConfig, theme.copy(isDark = false))
                    val darkUseLightText = WidgetRenderPolicy.resolveUseLightText(cleanConfig, theme.copy(isDark = true))
                    val lightShadow = heroShadowColor(cleanConfig, lightUseLightText, isDark = false)
                    val darkShadow = heroShadowColor(cleanConfig, darkUseLightText, isDark = true)
                    val (lightAccent, lightPrimary) = resolveModeColors(context, style, isDark = false)
                    val (darkAccent, darkPrimary) = resolveModeColors(context, style, isDark = true)
                    if (style.followsSystemTheme &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        (lightAccent != darkAccent || lightPrimary != darkPrimary || lightShadow != darkShadow)
                    ) {
                        val lightBitmap = SingleEventHeroBitmapRenderer.render(
                            context = context,
                            text = text,
                            fontPreset = sanitizedFontPreset,
                            numberColor = lightAccent,
                            unitColor = lightPrimary,
                            shadowColor = lightShadow,
                            widthDp = safeWidthDp,
                            heightDp = safeHeightDp,
                            fontScale = scale,
                            paddingDp = padDp.toFloat()
                        )
                        val darkBitmap = SingleEventHeroBitmapRenderer.render(
                            context = context,
                            text = text,
                            fontPreset = sanitizedFontPreset,
                            numberColor = darkAccent,
                            unitColor = darkPrimary,
                            shadowColor = darkShadow,
                            widthDp = safeWidthDp,
                            heightDp = safeHeightDp,
                            fontScale = scale,
                            paddingDp = padDp.toFloat()
                        )
                        setIcon(
                            R.id.single_hero_image,
                            "setImageIcon",
                            Icon.createWithBitmap(lightBitmap),
                            Icon.createWithBitmap(darkBitmap)
                        )
                    } else {
                        val isDark = style.isDark
                        val accent = if (isDark) darkAccent else lightAccent
                        val primary = if (isDark) darkPrimary else lightPrimary
                        val shadow = if (isDark) darkShadow else lightShadow
                        val bitmap = SingleEventHeroBitmapRenderer.render(
                            context = context,
                            text = text,
                            fontPreset = sanitizedFontPreset,
                            numberColor = accent,
                            unitColor = primary,
                            shadowColor = shadow,
                            widthDp = safeWidthDp,
                            heightDp = safeHeightDp,
                            fontScale = scale,
                            paddingDp = padDp.toFloat()
                        )
                        setImageViewBitmap(R.id.single_hero_image, bitmap)
                    }
                    setViewVisibility(R.id.single_hero_image, View.VISIBLE)
                    setViewVisibility(R.id.single_text_hero_row, View.GONE)

                    setTextViewText(R.id.single_title, text.title)
                    setViewVisibility(R.id.single_title, View.VISIBLE)
                    setTextViewText(R.id.single_date, text.dateText)
                    setViewVisibility(
                        R.id.single_date,
                        if (SingleEventWidgetPolicy.showsDate(safeWidthDp, safeHeightDp)) View.VISIBLE else View.GONE
                    )
                }
                if (attachClickIntent) {
                    if (text == null) {
                        setOnClickPendingIntent(R.id.widget_root, quickAddIntent(context, appWidgetId))
                    } else {
                        setOnClickPendingIntent(R.id.widget_root, openIntent(context, appWidgetId, text.eventId))
                        if (SingleEventWidgetPolicy.showsDate(safeWidthDp, safeHeightDp)) {
                            val cycleIntent = cycleDisplayModeIntent(context, appWidgetId)
                            setOnClickPendingIntent(R.id.single_label, cycleIntent)
                            setOnClickPendingIntent(R.id.single_date, cycleIntent)
                        }
                    }
                }
            }
        }

        private fun heroShadowColor(config: WidgetConfig, useLightText: Boolean, isDark: Boolean): Int? {
            if (!WidgetRenderPolicy.needsTextProtection(config, useLightText, isDark)) return null
            return if (useLightText) 0x99000000.toInt() else 0xCCFFFFFF.toInt()
        }

        private fun resolveModeColors(
            context: Context,
            style: WidgetRenderStyle,
            isDark: Boolean
        ): Pair<Int, Int> {
            if (style.useThemeTextColors) {
                val baseConfig = context.resources.configuration
                val modeMask = if (isDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                val themedContext = context.createConfigurationContext(
                    Configuration(baseConfig).apply {
                        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or modeMask
                    }
                )
                return themedContext.getColor(R.color.widget_text_accent_color) to
                    themedContext.getColor(R.color.widget_text_primary_color)
            }
            val colors = if (isDark) style.darkTextColors else style.lightTextColors
            return colors.accent to colors.primary
        }

        private fun openIntent(context: Context, appWidgetId: Int, eventId: Int?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                if (eventId != null) putExtra("open_event_id", eventId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getActivity(context, REQUEST_CODE_BASE + appWidgetId, intent, flags)
        }

        private fun quickAddIntent(context: Context, appWidgetId: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = AppShortcutManager.ADD_DATE
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getActivity(context, QUICK_ADD_REQUEST_CODE_BASE + appWidgetId, intent, flags)
        }

        private fun cycleDisplayModeIntent(context: Context, appWidgetId: Int): PendingIntent {
            val intent = Intent(context, SingleEventWidgetProvider::class.java).apply {
                action = ACTION_CYCLE_DISPLAY_MODE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(context, CYCLE_MODE_REQUEST_CODE_BASE + appWidgetId, intent, flags)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CYCLE_DISPLAY_MODE) {
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
            val pending = goAsync()
            val app = context.applicationContext as? TimeApplication
            if (app == null) {
                pending.finish()
                return
            }
            app.launchAppTask {
                try {
                    withContext(Dispatchers.IO) {
                        val prefs = app.userPrefs
                        val milestones = prefs.customMilestonesFlow.first()
                        val smartMilestones = prefs.smartMilestonesEnabledFlow.first()
                        val showMilestone = prefs.showMilestoneFlow.first()
                        val pinned = prefs.pinnedEventIdsFlow.first()
                        val today = LocalDate.now()
                        val states = app.repository.getAllEventsSnapshot()
                            .filterNot { it.isArchived }
                            .map { it.toEventUiState(milestones, smartMilestones) }
                        val repository = WidgetConfigRepository(app)
                        val instance = repository.getSingleEventConfiguration(appWidgetId)
                        val target = SingleEventWidgetPolicy.resolveTarget(states, instance.selection, today, pinned)
                        if (target != null) {
                            val currentMode = instance.displayMode ?: instance.appearance?.displayMode
                            val nextMode = SingleEventWidgetPolicy.nextDisplayMode(
                                state = target,
                                currentMode = currentMode,
                                showMilestone = showMilestone,
                                today = today
                            )
                            repository.setSingleEventDisplayMode(appWidgetId, nextMode)
                        }
                        refresh(app, AppWidgetManager.getInstance(app), intArrayOf(appWidgetId))
                    }
                } finally {
                    pending.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetDateBoundaryScheduler.scheduleOrCancel(context)
        val pending = goAsync()
        val app = context.applicationContext as? TimeApplication
        if (app == null) {
            pending.finish()
            return
        }
        app.launchAppTask {
            try {
                withContext(Dispatchers.IO) { refresh(app, appWidgetManager, appWidgetIds) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetDateBoundaryScheduler.scheduleOrCancel(context)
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
                appWidgetIds.forEach { repository.removeSingleEventSelection(it) }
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
                    WidgetConfigRepository(app).remapSingleEventWidgetIds(oldWidgetIds, newWidgetIds)
                    val validNewIds = newWidgetIds
                        ?.filter { it != AppWidgetManager.INVALID_APPWIDGET_ID && it > 0 }
                        ?.toIntArray()
                    if (validNewIds != null && validNewIds.isNotEmpty()) {
                        refresh(app, AppWidgetManager.getInstance(app), validNewIds)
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
