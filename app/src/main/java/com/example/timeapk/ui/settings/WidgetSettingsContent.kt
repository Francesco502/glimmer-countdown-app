package com.example.timeapk.ui.settings

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.timeapk.ui.common.rememberSongHaptics
import com.example.timeapk.ui.components.SongConfirmDialog
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.theme.SongModeTabRow
import com.example.timeapk.ui.theme.SongPaperSurface
import com.example.timeapk.widget.SINGLE_EVENT_FOLLOW_NEAREST
import com.example.timeapk.widget.SingleEventWidgetConfigActivity
import com.example.timeapk.widget.SingleEventWidgetConfiguration
import com.example.timeapk.widget.SingleEventWidgetProvider
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongPalette
import com.example.timeapk.widget.APPEARANCE_CELADON
import com.example.timeapk.widget.APPEARANCE_LIQUID_GLASS
import com.example.timeapk.widget.APPEARANCE_SEAL
import com.example.timeapk.widget.APPEARANCE_SOLID
import com.example.timeapk.widget.APPEARANCE_SYSTEM
import com.example.timeapk.widget.APPEARANCE_TRANSLUCENT
import com.example.timeapk.widget.APPEARANCE_TRANSPARENT
import com.example.timeapk.widget.BORDER_AUTO
import com.example.timeapk.widget.BORDER_OFF
import com.example.timeapk.widget.BORDER_ON
import com.example.timeapk.widget.CONTENT_ALL
import com.example.timeapk.widget.CONTENT_BIRTHDAY
import com.example.timeapk.widget.CONTENT_FUTURE
import com.example.timeapk.widget.CONTENT_PINNED
import com.example.timeapk.widget.CONTRAST_AUTO
import com.example.timeapk.widget.CONTRAST_DARK_TEXT
import com.example.timeapk.widget.CONTRAST_LIGHT_TEXT
import com.example.timeapk.widget.CORNER_LARGE
import com.example.timeapk.widget.CORNER_MEDIUM
import com.example.timeapk.widget.CORNER_SMALL
import com.example.timeapk.widget.CORNER_SYSTEM
import com.example.timeapk.widget.DENSITY_COMFORTABLE
import com.example.timeapk.widget.DENSITY_COMPACT
import com.example.timeapk.widget.DENSITY_STANDARD
import com.example.timeapk.widget.DISPLAY_POLICY_AUTO
import com.example.timeapk.widget.DISPLAY_POLICY_FOLLOW_APP
import com.example.timeapk.widget.DISPLAY_POLICY_COUNTDOWN
import com.example.timeapk.widget.CountdownAppWidgetProvider
import com.example.timeapk.widget.SORT_HOME
import com.example.timeapk.widget.SORT_NEAREST_FIRST
import com.example.timeapk.widget.SORT_PINNED_FIRST
import com.example.timeapk.widget.WidgetConfigActivity
import com.example.timeapk.widget.WidgetConfig
import com.example.timeapk.widget.WidgetConfigRepository
import com.example.timeapk.widget.WidgetContentResolver
import com.example.timeapk.widget.WidgetContentSnapshot
import com.example.timeapk.widget.WidgetSizeBucket
import com.example.timeapk.widget.WidgetThemeResolver
import com.example.timeapk.widget.WidgetUpdater
import com.example.timeapk.widget.widgetLanguageContext
import com.example.timeapk.widget.buildWidgetItemRemoteViews
import com.example.timeapk.widget.setWidgetTextColors
import com.example.timeapk.widget.setWidgetBackground
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun WidgetSettingsContent(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val app = context.applicationContext as? TimeApplication ?: return
    val lifecycleOwner = LocalLifecycleOwner.current
    val widgetConfigRepository = remember(app) { WidgetConfigRepository(app) }
    val defaultWidgetConfig by widgetConfigRepository.defaultConfigFlow.collectAsStateWithLifecycle(initialValue = WidgetConfig.default())
    val widgetInstanceConfigs by widgetConfigRepository.instanceConfigsFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val allEvents by app.repository.getAllEvents().collectAsStateWithLifecycle(initialValue = emptyList())
    val activeEventTitles = remember(allEvents) {
        allEvents.filterNot { it.isArchived }.associate { it.id to it.title }
    }
    var appWidgetIds by remember { mutableStateOf(CountdownAppWidgetProvider.getAppWidgetIds(app).toList()) }
    var singleEventWidgetIds by remember { mutableStateOf(SingleEventWidgetProvider.getAppWidgetIds(app).toList()) }
    var singleEventConfigurations by remember { mutableStateOf<Map<Int, SingleEventWidgetConfiguration>>(emptyMap()) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var confirmApplyToAll by remember { mutableStateOf(false) }
    var confirmResetSingleAppearances by remember { mutableStateOf(false) }
    var pendingResetWidgetId by remember { mutableStateOf<Int?>(null) }
    var pendingResetSingleWidgetId by remember { mutableStateOf<Int?>(null) }
    val hasExistingWidgets = appWidgetIds.isNotEmpty() || singleEventWidgetIds.isNotEmpty()
    val customSingleAppearanceCount = singleEventConfigurations.values.count { it.appearance != null }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(app, resumeTick) {
        appWidgetIds = CountdownAppWidgetProvider.getAppWidgetIds(app).toList()
        singleEventWidgetIds = SingleEventWidgetProvider.getAppWidgetIds(app).toList()
        singleEventConfigurations = widgetConfigRepository.getAllSingleEventConfigurations()
    }

    fun launchWidgetSettingsUpdate(update: suspend () -> Unit) {
        app.launchAppTask {
            update()
            WidgetUpdater.refreshCountdownWidgets(app)
        }
    }

    fun openWidgetConfig(appWidgetId: Int) {
        context.startActivity(
            Intent(context, WidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )
    }

    fun openSingleEventWidgetConfig(appWidgetId: Int) {
        context.startActivity(
            Intent(context, SingleEventWidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )
    }

    if (confirmApplyToAll) {
        SongConfirmDialog(
            title = stringResource(R.string.widget_config_apply_to_all),
            message = stringResource(R.string.widget_config_apply_to_all_confirm),
            confirmText = stringResource(R.string.action_apply),
            dismissText = stringResource(R.string.delete_confirm_cancel),
            onConfirm = {
                confirmApplyToAll = false
                launchWidgetSettingsUpdate {
                    val ids = CountdownAppWidgetProvider.getAppWidgetIds(app)
                    val latestDefault = widgetConfigRepository.getDefaultConfig()
                    widgetConfigRepository.setAllInstanceConfigs(
                        ids.associateWith { latestDefault }
                    )
                    widgetConfigRepository.resetAllSingleEventAppearancesToDefault()
                    singleEventConfigurations = widgetConfigRepository.getAllSingleEventConfigurations()
                }
            },
            onDismiss = { confirmApplyToAll = false }
        )
    }
    if (confirmResetSingleAppearances) {
        SongConfirmDialog(
            title = stringResource(R.string.widget_config_reset_single_appearances),
            message = stringResource(R.string.widget_config_reset_single_appearances_confirm),
            confirmText = stringResource(R.string.action_apply),
            dismissText = stringResource(R.string.delete_confirm_cancel),
            onConfirm = {
                confirmResetSingleAppearances = false
                launchWidgetSettingsUpdate {
                    widgetConfigRepository.resetAllSingleEventAppearancesToDefault()
                    singleEventConfigurations = widgetConfigRepository.getAllSingleEventConfigurations()
                }
            },
            onDismiss = { confirmResetSingleAppearances = false }
        )
    }
    pendingResetWidgetId?.let { resetId ->
        SongConfirmDialog(
            title = stringResource(R.string.widget_config_reset_instance),
            message = stringResource(R.string.widget_config_reset_confirm),
            confirmText = stringResource(R.string.widget_config_reset_instance),
            dismissText = stringResource(R.string.delete_confirm_cancel),
            onConfirm = {
                pendingResetWidgetId = null
                launchWidgetSettingsUpdate {
                    widgetConfigRepository.removeConfigForWidget(resetId)
                }
            },
            onDismiss = { pendingResetWidgetId = null }
        )
    }
    pendingResetSingleWidgetId?.let { resetId ->
        SongConfirmDialog(
            title = stringResource(R.string.widget_config_reset_instance),
            message = stringResource(R.string.widget_config_reset_confirm),
            confirmText = stringResource(R.string.widget_config_reset_instance),
            dismissText = stringResource(R.string.delete_confirm_cancel),
            onConfirm = {
                pendingResetSingleWidgetId = null
                launchWidgetSettingsUpdate {
                    widgetConfigRepository.removeSingleEventSelection(resetId)
                    singleEventConfigurations = widgetConfigRepository.getAllSingleEventConfigurations()
                }
            },
            onDismiss = { pendingResetSingleWidgetId = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        val defaultSection: @Composable (Boolean) -> Unit = { expandedByDefault ->
            SettingsExpandableSection(
                title = stringResource(R.string.widget_config_defaults_title),
                summary = widgetConfigSummary(defaultWidgetConfig),
                initiallyExpanded = expandedByDefault
            ) {
                WidgetConfigEditor(
                    config = defaultWidgetConfig,
                    onConfigChange = { next ->
                        launchWidgetSettingsUpdate {
                            widgetConfigRepository.setDefaultConfig(next)
                        }
                    },
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (appWidgetIds.isNotEmpty() || customSingleAppearanceCount > 0) {
                    TextButton(
                        onClick = { confirmApplyToAll = true },
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(stringResource(R.string.widget_config_apply_to_all))
                    }
                }
            }
        }

        val existingSection: @Composable (Boolean) -> Unit = { expandedByDefault ->
            SettingsExpandableSection(
                title = stringResource(R.string.widget_config_existing_widgets),
                summary = if (appWidgetIds.isEmpty() && singleEventWidgetIds.isEmpty()) {
                    stringResource(R.string.settings_widget_summary_none)
                } else {
                    pluralStringResource(
                        R.plurals.settings_widget_summary_count,
                        appWidgetIds.size + singleEventWidgetIds.size,
                        appWidgetIds.size + singleEventWidgetIds.size
                    )
                },
                initiallyExpanded = expandedByDefault
            ) {
                WidgetInstanceManager(
                    appWidgetIds = appWidgetIds,
                    instanceConfigs = widgetInstanceConfigs,
                    defaultConfig = defaultWidgetConfig,
                    onEditWidget = ::openWidgetConfig,
                    onResetWidget = { appWidgetId -> pendingResetWidgetId = appWidgetId },
                    singleEventWidgetIds = singleEventWidgetIds,
                    singleEventConfigurations = singleEventConfigurations,
                    activeEventTitles = activeEventTitles,
                    onEditSingleEventWidget = ::openSingleEventWidgetConfig,
                    onResetSingleEventWidget = { appWidgetId -> pendingResetSingleWidgetId = appWidgetId },
                    customSingleAppearanceCount = customSingleAppearanceCount,
                    onResetAllSingleEventAppearances = { confirmResetSingleAppearances = true },
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        if (hasExistingWidgets) {
            existingSection(true)
            defaultSection(false)
        } else {
            defaultSection(true)
            existingSection(false)
        }

        WidgetPinSection(
            defaultConfig = defaultWidgetConfig,
            modifier = Modifier.padding(top = 16.dp)
        )
    }
}

@Composable
private fun WidgetPinSection(
    defaultConfig: WidgetConfig,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = rememberSongHaptics()
    val appWidgetManager = remember(context) { AppWidgetManager.getInstance(context) }
    val isPinSupported = remember(appWidgetManager) {
        runCatching { appWidgetManager.isRequestPinAppWidgetSupported }.getOrDefault(false)
    }
    if (!isPinSupported) return

    SongPaperSurface(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.widget_pin_section_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WidgetPinActionPill(
                    label = stringResource(R.string.widget_pin_list_button),
                    onClick = {
                        haptics.tick()
                        requestPinCountdownWidget(context, appWidgetManager, defaultConfig)
                    },
                    modifier = Modifier.weight(1f)
                )
                WidgetPinActionPill(
                    label = stringResource(R.string.widget_pin_single_button),
                    onClick = {
                        haptics.tick()
                        requestPinSingleEventWidget(context, appWidgetManager, defaultConfig)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun WidgetPinActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(SongDesignTokens.StandardRadius.dp))
            .background(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                RoundedCornerShape(SongDesignTokens.StandardRadius.dp)
            )
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.36f),
                RoundedCornerShape(SongDesignTokens.StandardRadius.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SongLineIcon(
            kind = SongLineIconKind.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            size = 16.dp
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun requestPinCountdownWidget(
    context: Context,
    appWidgetManager: AppWidgetManager,
    defaultConfig: WidgetConfig
) {
    val provider = ComponentName(context, CountdownAppWidgetProvider::class.java)
    val previewBundle = runCatching {
        val theme = WidgetThemeResolver.resolve(context)
        val preview = CountdownAppWidgetProvider.buildWidgetRemoteViews(
            context = widgetLanguageContext(context),
            appWidgetId = 0,
            sizeBucket = WidgetSizeBucket.STANDARD_SQUARE,
            config = defaultConfig,
            themeSnapshot = theme,
            attachRemoteAdapter = false,
            widthDp = 180,
            heightDp = 180
        )
        Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
    }.getOrNull()
    runCatching {
        if (!appWidgetManager.requestPinAppWidget(provider, previewBundle, null)) {
            appWidgetManager.requestPinAppWidget(provider, null, null)
        }
    }
}

private fun requestPinSingleEventWidget(
    context: Context,
    appWidgetManager: AppWidgetManager,
    defaultConfig: WidgetConfig
) {
    val provider = ComponentName(context, SingleEventWidgetProvider::class.java)
    val previewBundle = runCatching {
        val theme = WidgetThemeResolver.resolve(context)
        val preview = SingleEventWidgetProvider.buildViews(
            context = widgetLanguageContext(context),
            appWidgetId = 0,
            text = null,
            config = defaultConfig,
            theme = theme,
            widthDp = 180,
            heightDp = 180,
            attachClickIntent = false
        )
        Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
    }.getOrNull()
    runCatching {
        if (!appWidgetManager.requestPinAppWidget(provider, previewBundle, null)) {
            appWidgetManager.requestPinAppWidget(provider, null, null)
        }
    }
}

@Composable
fun WidgetConfigEditor(
    config: WidgetConfig,
    onConfigChange: (WidgetConfig) -> Unit,
    modifier: Modifier = Modifier,
    showPreview: Boolean = true
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var backdropMode by rememberSaveable { mutableStateOf(WidgetPreviewBackdropMode.AUTO) }
    Column(modifier = modifier.fillMaxWidth()) {
        if (showPreview) {
            WidgetSettingsLayerHeader(title = stringResource(R.string.widget_config_layer_preview))
            WidgetConfigPreview(
                config = config,
                backdropMode = backdropMode,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            WidgetPreviewBackdropSelector(
                selected = backdropMode,
                includeLiveOption = false,
                onSelected = { mode ->
                    backdropMode = if (backdropMode == mode) WidgetPreviewBackdropMode.AUTO else mode
                },
                modifier = Modifier.padding(bottom = 6.dp)
            )
            WidgetPreviewSizeStrip(
                widthCells = config.widthCells,
                heightCells = config.heightCells,
                onSizeSelected = { w, h ->
                    onConfigChange(config.copy(widthCells = w, heightCells = h).sanitize())
                },
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Text(
                text = stringResource(R.string.widget_config_preview_size_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }
        SongModeTabRow(
            options = listOf(
                0 to stringResource(R.string.widget_config_layer_appearance),
                1 to stringResource(R.string.widget_config_layer_content)
            ),
            selected = selectedTab,
            onSelected = { selectedTab = it },
            modifier = Modifier.fillMaxWidth()
        )
        if (selectedTab == 0) {
            WidgetAppearanceOptions(config, onConfigChange)
        } else {
            WidgetOptionGroup(
                title = stringResource(R.string.widget_config_content_scope),
                options = listOf(
                    CONTENT_ALL to stringResource(R.string.widget_config_content_all),
                    CONTENT_PINNED to stringResource(R.string.widget_config_content_pinned),
                    CONTENT_FUTURE to stringResource(R.string.widget_config_content_future),
                    CONTENT_BIRTHDAY to stringResource(R.string.widget_config_content_birthday)
                ),
                selected = config.contentScope,
                onSelected = { onConfigChange(config.copy(contentScope = it).sanitize()) }
            )
            WidgetOptionGroup(
                title = stringResource(R.string.widget_config_sort),
                options = listOf(
                    SORT_HOME to stringResource(R.string.widget_config_sort_home),
                    SORT_PINNED_FIRST to stringResource(R.string.widget_config_sort_pinned),
                    SORT_NEAREST_FIRST to stringResource(R.string.widget_config_sort_nearest)
                ),
                selected = config.sortMode,
                onSelected = { onConfigChange(config.copy(sortMode = it).sanitize()) }
            )
            WidgetOptionGroup(
                title = stringResource(R.string.widget_config_display_policy),
                options = listOf(
                    DISPLAY_POLICY_AUTO to stringResource(R.string.widget_config_display_auto),
                    DISPLAY_POLICY_FOLLOW_APP to stringResource(R.string.widget_config_display_follow_app),
                    DISPLAY_POLICY_COUNTDOWN to stringResource(R.string.widget_config_display_countdown)
                ),
                selected = config.displayPolicy,
                onSelected = { onConfigChange(config.copy(displayPolicy = it).sanitize()) }
            )
            Text(
                text = stringResource(R.string.widget_config_display_policy_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
            WidgetOptionGroup(
                title = stringResource(R.string.widget_config_density),
                options = listOf(
                    DENSITY_COMPACT to stringResource(R.string.widget_config_density_compact),
                    DENSITY_STANDARD to stringResource(R.string.widget_config_density_standard),
                    DENSITY_COMFORTABLE to stringResource(R.string.widget_config_density_comfortable)
                ),
                selected = config.densityMode,
                onSelected = { onConfigChange(config.copy(densityMode = it).sanitize()) }
            )
            WidgetSwitchRow(
                title = stringResource(R.string.widget_config_show_lunar_prefix),
                checked = config.showLunarPrefix,
                onCheckedChange = { onConfigChange(config.copy(showLunarPrefix = it).sanitize()) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WidgetAppearanceOptions(
    config: WidgetConfig,
    onConfigChange: (WidgetConfig) -> Unit,
    includeAdvanced: Boolean = true,
    enabled: Boolean = true
) {
    Text(
        text = stringResource(R.string.widget_config_appearance),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
    )
    val appearanceGroups = listOf(
        R.string.widget_config_appearance_group_glass to listOf(
            APPEARANCE_TRANSPARENT to stringResource(R.string.widget_config_appearance_transparent),
            APPEARANCE_TRANSLUCENT to stringResource(R.string.widget_config_appearance_translucent),
            APPEARANCE_LIQUID_GLASS to stringResource(R.string.widget_config_appearance_liquid_glass)
        ),
        R.string.widget_config_appearance_group_material to listOf(
            APPEARANCE_SYSTEM to stringResource(R.string.widget_config_appearance_system),
            APPEARANCE_SOLID to stringResource(R.string.widget_config_appearance_solid),
            APPEARANCE_CELADON to stringResource(R.string.widget_config_appearance_celadon),
            APPEARANCE_SEAL to stringResource(R.string.widget_config_appearance_seal)
        )
    )
    appearanceGroups.forEach { (groupTitleRes, groupOptions) ->
        Text(
            text = stringResource(groupTitleRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            groupOptions.forEach { (value, label) ->
                WidgetOptionPill(
                    label = label,
                    selected = config.appearancePreset == value,
                    swatch = appearanceSwatch(value),
                    isLiquidGlassSwatch = value == APPEARANCE_LIQUID_GLASS,
                    enabled = enabled,
                    onClick = { onConfigChange(config.copy(appearancePreset = value).sanitize()) }
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
    if (widgetAppearanceSupportsOpacity(config.appearancePreset)) {
        val isLiquidGlass = config.appearancePreset == APPEARANCE_LIQUID_GLASS
        WidgetOpacityControl(
            value = config.backgroundOpacityPercent,
            enabled = enabled,
            startLabel = stringResource(
                if (isLiquidGlass) R.string.widget_config_opacity_glass_clear else R.string.widget_config_opacity_transparent
            ),
            endLabel = stringResource(
                if (isLiquidGlass) R.string.widget_config_opacity_glass_dense else R.string.widget_config_opacity_opaque
            ),
            onValueChange = { onConfigChange(config.copy(backgroundOpacityPercent = it).sanitize()) }
        )
    } else {
        Text(
            text = stringResource(R.string.widget_config_opacity_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
    if (includeAdvanced) {
        WidgetOptionGroup(
            title = stringResource(R.string.widget_config_border),
            options = listOf(
                BORDER_AUTO to stringResource(R.string.widget_config_auto),
                BORDER_ON to stringResource(R.string.toggle_on),
                BORDER_OFF to stringResource(R.string.toggle_off)
            ),
            selected = config.borderMode,
            enabled = enabled,
            onSelected = { onConfigChange(config.copy(borderMode = it).sanitize()) }
        )
    }
    WidgetOptionGroup(
        title = stringResource(R.string.widget_config_corner),
        options = listOf(
            CORNER_SYSTEM to stringResource(R.string.widget_config_corner_system),
            CORNER_SMALL to stringResource(R.string.widget_config_corner_small),
            CORNER_MEDIUM to stringResource(R.string.widget_config_corner_medium),
            CORNER_LARGE to stringResource(R.string.widget_config_corner_large)
        ),
        selected = config.cornerMode,
        enabled = enabled,
        onSelected = { onConfigChange(config.copy(cornerMode = it).sanitize()) }
    )
    WidgetOptionGroup(
        title = stringResource(R.string.widget_config_contrast),
        options = listOf(
            CONTRAST_AUTO to stringResource(R.string.widget_config_contrast_auto),
            CONTRAST_LIGHT_TEXT to stringResource(R.string.widget_config_contrast_light),
            CONTRAST_DARK_TEXT to stringResource(R.string.widget_config_contrast_dark)
        ),
        selected = config.contrastMode,
        enabled = enabled,
        onSelected = { onConfigChange(config.copy(contrastMode = it).sanitize()) }
    )
    if (config.appearancePreset == APPEARANCE_LIQUID_GLASS) {
        Text(
            text = stringResource(R.string.widget_config_liquid_glass_contrast_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
    if (includeAdvanced) WidgetFontScaleControl(
        value = config.fontScale,
        enabled = enabled,
        onValueChange = { onConfigChange(config.copy(fontScale = it).sanitize()) }
    )
}

/** 预览常用尺寸（宽 × 高格数）。 */
internal val WidgetPreviewSizes: List<Pair<Int, Int>> = listOf(
    1 to 1, 2 to 1, 2 to 2, 3 to 2, 4 to 2, 4 to 3, 4 to 4
)

/** 只有“跟随系统”、磨砂玻璃与液态玻璃会随不透明度变化。 */
internal fun widgetAppearanceSupportsOpacity(appearancePreset: Int): Boolean =
    appearancePreset == APPEARANCE_SYSTEM ||
        appearancePreset == APPEARANCE_TRANSLUCENT ||
        appearancePreset == APPEARANCE_LIQUID_GLASS

@Composable
internal fun WidgetOpacityControl(
    value: Int,
    enabled: Boolean = true,
    startLabel: String = stringResource(R.string.widget_config_opacity_transparent),
    endLabel: String = stringResource(R.string.widget_config_opacity_opaque),
    onValueChange: (Int) -> Unit
) {
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val label = stringResource(R.string.widget_config_opacity)
    val percent = stringResource(R.string.widget_config_percent, draft.roundToInt())
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(percent, style = MaterialTheme.typography.bodyLarge)
    }
    Slider(
        value = draft,
        enabled = enabled,
        onValueChange = { draft = it.coerceIn(0f, 100f) },
        valueRange = 0f..100f,
        onValueChangeFinished = { onValueChange(draft.roundToInt()) },
        modifier = Modifier.semantics {
            contentDescription = label
            stateDescription = percent
        }
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(startLabel, style = MaterialTheme.typography.bodySmall)
        Text(endLabel, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun WidgetFontScaleControl(
    value: Float,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true
) {
    var draft by remember(value) { mutableFloatStateOf(value) }

    LaunchedEffect(value) {
        draft = value
    }

    Text(
        text = stringResource(R.string.settings_widget_font_scale_title),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(
                R.string.settings_widget_font_scale_value,
                (draft * 100).roundToInt()
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        TextButton(
            enabled = enabled,
            onClick = {
                draft = 1f
                onValueChange(1f)
            }
        ) {
            Text(stringResource(R.string.settings_widget_font_scale_reset_action))
        }
    }
    val sliderLabel = stringResource(R.string.settings_widget_font_scale_title)
    val sliderState = stringResource(
        R.string.settings_widget_font_scale_value,
        (draft * 100).roundToInt()
    )
    Slider(
        value = draft,
        enabled = enabled,
        onValueChange = {
            draft = it.coerceIn(
                SongDesignTokens.WidgetFontScaleMin,
                SongDesignTokens.WidgetFontScaleMax
            )
        },
        valueRange = SongDesignTokens.WidgetFontScaleMin..SongDesignTokens.WidgetFontScaleMax,
        onValueChangeFinished = { onValueChange(draft) },
        modifier = Modifier
            .padding(top = 4.dp)
            .semantics {
                contentDescription = sliderLabel
                stateDescription = sliderState
            }
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
}

@Composable
private fun WidgetSettingsLayerHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 14.dp, bottom = 6.dp)
    )
}

@Composable
internal fun WidgetInstanceManager(
    appWidgetIds: List<Int>,
    instanceConfigs: Map<Int, WidgetConfig>,
    defaultConfig: WidgetConfig,
    onEditWidget: (Int) -> Unit,
    onResetWidget: (Int) -> Unit,
    modifier: Modifier = Modifier,
    singleEventWidgetIds: List<Int> = emptyList(),
    singleEventConfigurations: Map<Int, SingleEventWidgetConfiguration> = emptyMap(),
    activeEventTitles: Map<Int, String> = emptyMap(),
    onEditSingleEventWidget: (Int) -> Unit = {},
    onResetSingleEventWidget: (Int) -> Unit = {},
    customSingleAppearanceCount: Int = 0,
    onResetAllSingleEventAppearances: () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (customSingleAppearanceCount > 0) {
            TextButton(
                onClick = onResetAllSingleEventAppearances,
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                Text(stringResource(R.string.widget_config_reset_single_appearances))
            }
        }
        singleEventWidgetIds.forEachIndexed { index, id ->
            val singleConfig = singleEventConfigurations[id]
            val targetTitle = when (val selection = singleConfig?.selection ?: SINGLE_EVENT_FOLLOW_NEAREST) {
                SINGLE_EVENT_FOLLOW_NEAREST -> stringResource(R.string.single_widget_follow_nearest)
                else -> activeEventTitles[selection] ?: stringResource(R.string.single_widget_follow_nearest)
            }
            val appearanceNote = singleConfig?.appearance?.let { cfg ->
                listOfNotNull(
                    stringResource(appearanceLabelRes(cfg.appearancePreset)),
                    stringResource(R.string.widget_config_percent, cfg.backgroundOpacityPercent)
                        .takeIf { widgetAppearanceSupportsOpacity(cfg.appearancePreset) },
                    stringResource(contrastSummaryLabelRes(cfg.contrastMode))
                ).joinToString(" · ")
            } ?: stringResource(R.string.single_widget_follow_appearance)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.widget_config_single_widget_title, index + 1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$targetTitle · $appearanceNote",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = { onEditSingleEventWidget(id) }) {
                    Text(stringResource(R.string.widget_config_edit))
                }
                TextButton(onClick = { onResetSingleEventWidget(id) }) {
                    Text(stringResource(R.string.widget_config_reset_instance))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
        }
        if (appWidgetIds.isEmpty() && singleEventWidgetIds.isEmpty()) {
            Text(
                text = stringResource(R.string.widget_config_no_existing_widgets),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
            return
        }
        appWidgetIds.forEachIndexed { index, id ->
            val config = instanceConfigs[id] ?: defaultConfig
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.widget_config_existing_widget_title, index + 1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = widgetConfigSummary(config),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { onEditWidget(id) }) {
                    Text(stringResource(R.string.widget_config_edit))
                }
                TextButton(onClick = { onResetWidget(id) }) {
                    Text(stringResource(R.string.widget_config_reset_instance))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WidgetOptionGroup(
    title: String,
    options: List<Pair<Int, String>>,
    selected: Int,
    onSelected: (Int) -> Unit,
    showSwatches: Boolean = false,
    enabled: Boolean = true
) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
    )
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            WidgetOptionPill(
                label = label,
                selected = selected == value,
                swatch = if (showSwatches) appearanceSwatch(value) else null,
                isLiquidGlassSwatch = showSwatches && value == APPEARANCE_LIQUID_GLASS,
                enabled = enabled,
                onClick = { onSelected(value) }
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
}

@Composable
internal fun WidgetConfigPreview(
    config: WidgetConfig,
    modifier: Modifier = Modifier,
    backdropMode: WidgetPreviewBackdropMode = WidgetPreviewBackdropMode.AUTO,
    maxPreviewHeight: Dp = 320.dp
) {
    val context = LocalContext.current
    val app = context.applicationContext as TimeApplication
    val configuration = LocalConfiguration.current
    val clean = config.sanitize()
    val previewAspectRatio = widgetPreviewDimensionDp(clean.widthCells).toFloat() /
        widgetPreviewDimensionDp(clean.heightCells)
    val desiredPreviewWidth = widgetPreviewDimensionDp(clean.widthCells).dp
    val changes = remember(app) {
        val prefs = app.userPrefs
        combine(
            listOf(
                app.repository.getAllEvents().map { Unit },
                prefs.customMilestonesFlow.map { Unit },
                prefs.pinnedEventIdsFlow.map { Unit },
                prefs.customEventOrderFlow.map { Unit },
                prefs.sortTypeFlow.map { Unit },
                prefs.dateDeltaDisplayModeFlow.map { Unit },
                prefs.perEventDateDeltaDisplayModesFlow.map { Unit },
                prefs.showMilestoneFlow.map { Unit },
                prefs.smartMilestonesEnabledFlow.map { Unit },
                prefs.themeModeFlow.map { Unit },
                prefs.fontPresetFlow.map { Unit },
                flow {
                    while (true) {
                        emit(Unit)
                        delay(60_000)
                    }
                }
            )
        ) { Unit }
    }
    var loadAttempt by remember { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val constrainedWidth = minOf(desiredPreviewWidth, maxWidth)
        val previewHeight = minOf(constrainedWidth / previewAspectRatio, maxPreviewHeight)
        val previewWidth = minOf(constrainedWidth, previewHeight * previewAspectRatio)
        val sizeBucket = resolveWidgetPreviewSizeBucket(previewWidth.value.roundToInt(), previewHeight.value.roundToInt())
        var snapshot by remember { mutableStateOf<WidgetContentSnapshot?>(null) }
        var loadFailed by remember { mutableStateOf(false) }
        LaunchedEffect(clean, sizeBucket, previewWidth, configuration, loadAttempt) {
            snapshot = null
            loadFailed = false
            try {
                changes.collectLatest {
                    snapshot = withContext(Dispatchers.IO) {
                        WidgetContentResolver.load(
                            context = context,
                            appWidgetId = null,
                            sizeBucket = sizeBucket,
                            configOverride = clean,
                            previewWidthDp = previewWidth.value.roundToInt(),
                            previewHeightDp = previewHeight.value.roundToInt()
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                snapshot = null
                loadFailed = true
            }
        }
        val content = snapshot
        WidgetPreviewBackdropStage(config = clean, backdropMode = backdropMode) {
            if (content == null) {
                Box(
                    modifier = Modifier.width(previewWidth).height(previewHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (loadFailed) R.string.widget_preview_load_failed else R.string.widget_preview_loading
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (loadFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = if (loadFailed) Modifier.clickable(role = Role.Button) { loadAttempt += 1 } else Modifier
                    )
                }
            } else {
                AndroidView(
                    modifier = Modifier.width(previewWidth).height(previewHeight),
                    factory = { FrameLayout(it) },
                    update = { host ->
                        if (host.tag != content) {
                            host.tag = content
                            host.removeAllViews()
                            val root = buildWidgetPreviewView(host, content)
                            host.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        }
                    }
                )
            }
        }
    }
}

// ponytail: Launcher cell sizes vary; use nominal dimensions until a specific host size is available.
internal fun widgetPreviewDimensionDp(cells: Int): Int = WidgetSizeBucket.nominalDimensionDp(cells)

internal fun resolveWidgetPreviewSizeBucket(widthDp: Int, heightDp: Int): Int =
    WidgetSizeBucket.resolve(widthDp, widthDp, heightDp, heightDp)

@SuppressLint("ClickableViewAccessibility")
internal fun buildWidgetPreviewView(host: ViewGroup, snapshot: WidgetContentSnapshot): View {
    val context = widgetLanguageContext(host.context)
    val style = snapshot.renderStyle
    val textStyle = snapshot.textStyle
    val root = RemoteViews(context.packageName, style.rootLayoutResId).apply {
        setWidgetBackground(context, style, snapshot.widthDp, snapshot.heightDp)
        setWidgetTextColors(context, style, secondaryIds = intArrayOf(R.id.widget_empty))
        setTextViewTextSize(R.id.widget_empty, TypedValue.COMPLEX_UNIT_SP, textStyle.emptyTextSp)
        setTextViewText(R.id.widget_empty, context.getString(R.string.home_empty_title))
    }.apply(context, host)
    val list = root.findViewById<ListView>(R.id.widget_list)
    list.isNestedScrollingEnabled = true
    list.setOnTouchListener { view, event ->
        if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE) {
            val canScroll = view.canScrollVertically(1) || view.canScrollVertically(-1)
            view.parent?.requestDisallowInterceptTouchEvent(canScroll)
        }
        false
    }
    list.emptyView = root.findViewById(R.id.widget_empty)
    list.adapter = object : BaseAdapter() {
        override fun getCount(): Int = snapshot.items.size
        override fun getItem(position: Int) = snapshot.items[position]
        override fun getItemId(position: Int): Long = getItem(position).eventId.toLong()
        override fun hasStableIds(): Boolean = true
        override fun isEnabled(position: Int): Boolean = false
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
            buildWidgetItemRemoteViews(
                context = context,
                item = getItem(position),
                textStyle = textStyle,
                renderStyle = style,
                widthDp = snapshot.widthDp,
                fontPreset = snapshot.fontPreset
            ).apply(context, parent).apply {
                // A preview has no launcher binding or event-opening action.
                setOnClickListener(null)
                isClickable = false
            }
    }
    return root
}

internal enum class WidgetPreviewBackdropMode {
    AUTO,
    LIVE_WALLPAPER,
    LIGHT_SIMULATED,
    DARK_SIMULATED
}

@Composable
internal fun WidgetPreviewBackdropSelector(
    selected: WidgetPreviewBackdropMode,
    includeLiveOption: Boolean,
    onSelected: (WidgetPreviewBackdropMode) -> Unit,
    modifier: Modifier = Modifier,
    translucentChrome: Boolean = false
) {
    val options = buildList {
        if (includeLiveOption) add(WidgetPreviewBackdropMode.LIVE_WALLPAPER to stringResource(R.string.widget_preview_backdrop_live))
        add(WidgetPreviewBackdropMode.LIGHT_SIMULATED to stringResource(R.string.widget_preview_backdrop_light))
        add(WidgetPreviewBackdropMode.DARK_SIMULATED to stringResource(R.string.widget_preview_backdrop_dark))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (mode, label) ->
            WidgetPreviewCompactChip(
                label = label,
                selected = selected == mode,
                translucentChrome = translucentChrome,
                onClick = { onSelected(mode) }
            )
        }
    }
}

@Composable
internal fun WidgetPreviewSizeStrip(
    widthCells: Int,
    heightCells: Int,
    onSizeSelected: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    translucentChrome: Boolean = false
) {
    val sizeStripLabel = stringResource(R.string.widget_config_preview_size)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = sizeStripLabel }
            .selectableGroup()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WidgetPreviewSizes.forEach { (w, h) ->
            WidgetPreviewCompactChip(
                label = stringResource(R.string.widget_config_size_summary, w, h),
                selected = widthCells == w && heightCells == h,
                translucentChrome = translucentChrome,
                onClick = { onSizeSelected(w, h) }
            )
        }
    }
}

@Composable
private fun WidgetPreviewCompactChip(
    label: String,
    selected: Boolean,
    translucentChrome: Boolean,
    onClick: () -> Unit
) {
    val backgroundColor = when {
        translucentChrome && selected -> Color.White.copy(alpha = 0.88f)
        translucentChrome -> Color.Black.copy(alpha = 0.36f)
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val borderColor = when {
        translucentChrome && selected -> Color.White
        translucentChrome -> Color.White.copy(alpha = 0.36f)
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
    }
    val textColor = when {
        translucentChrome && selected -> SongPalette.Ink
        translucentChrome -> Color.White
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            modifier = Modifier
                .background(backgroundColor, RoundedCornerShape(SongDesignTokens.StandardRadius.dp))
                .border(1.dp, borderColor, RoundedCornerShape(SongDesignTokens.StandardRadius.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

internal fun DrawScope.drawSimulatedWallpaperBackdrop(dark: Boolean) {
    if (dark) {
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color(0xFF141E30), Color(0xFF213148), Color(0xFF182231)),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0x52C9845B), Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.22f),
                radius = size.maxDimension * 0.72f
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0x475A8F9B), Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.78f),
                radius = size.maxDimension * 0.78f
            )
        )
    } else {
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color(0xFFD5E1EC), Color(0xFFE7E2DA), Color(0xFFC5D5E4)),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0x66F5D2BA), Color.Transparent),
                center = Offset(size.width * 0.22f, size.height * 0.25f),
                radius = size.maxDimension * 0.72f
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0x5789B5B0), Color.Transparent),
                center = Offset(size.width * 0.82f, size.height * 0.80f),
                radius = size.maxDimension * 0.78f
            )
        )
    }
}

@Composable
internal fun WidgetPreviewBackdropStage(
    config: WidgetConfig,
    modifier: Modifier = Modifier,
    backdropMode: WidgetPreviewBackdropMode = WidgetPreviewBackdropMode.AUTO,
    content: @Composable BoxScope.() -> Unit
) {
    val clean = config.sanitize()
    val systemDark = isSystemInDarkTheme()
    val (shouldDrawBackdrop, useDarkBackdrop) = when (backdropMode) {
        WidgetPreviewBackdropMode.LIVE_WALLPAPER -> false to systemDark
        WidgetPreviewBackdropMode.LIGHT_SIMULATED -> true to false
        WidgetPreviewBackdropMode.DARK_SIMULATED -> true to true
        WidgetPreviewBackdropMode.AUTO -> {
            val needsBackdrop = clean.appearancePreset == APPEARANCE_LIQUID_GLASS ||
                clean.appearancePreset == APPEARANCE_TRANSLUCENT ||
                clean.appearancePreset == APPEARANCE_TRANSPARENT ||
                (clean.appearancePreset == APPEARANCE_SYSTEM && clean.backgroundOpacityPercent < 100)
            val dark = when (clean.contrastMode) {
                CONTRAST_LIGHT_TEXT -> true
                CONTRAST_DARK_TEXT -> false
                else -> systemDark
            }
            needsBackdrop to dark
        }
    }
    if (!shouldDrawBackdrop) {
        Box(modifier = modifier, contentAlignment = Alignment.Center, content = content)
        return
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .drawBehind { drawSimulatedWallpaperBackdrop(useDarkBackdrop) }
            .padding(16.dp),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun WidgetOptionPill(
    label: String,
    selected: Boolean,
    swatch: Color?,
    isLiquidGlassSwatch: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
    }
    val backgroundColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .background(backgroundColor, RoundedCornerShape(SongDesignTokens.StandardRadius.dp))
            .border(1.dp, borderColor, RoundedCornerShape(SongDesignTokens.StandardRadius.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                onClick = onClick,
                role = Role.RadioButton
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatch?.let {
            if (isLiquidGlassSwatch) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xD9FFFFFF), Color(0x88A5C2DA)),
                                start = Offset.Zero,
                                end = Offset(24f, 24f)
                            ),
                            RoundedCornerShape(3.dp)
                        )
                        .border(
                            0.8.dp,
                            Brush.linearGradient(
                                colors = listOf(Color.White, Color(0x55758BA3)),
                                start = Offset.Zero,
                                end = Offset(24f, 24f)
                            ),
                            RoundedCornerShape(3.dp)
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(it, RoundedCornerShape(2.dp))
                        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f), RoundedCornerShape(2.dp))
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun appearanceSwatch(value: Int): Color? {
    return when (value) {
        APPEARANCE_SOLID -> SongPalette.Paper
        APPEARANCE_TRANSLUCENT -> SongPalette.Ink.copy(alpha = 0.42f)
        APPEARANCE_LIQUID_GLASS -> Color(0xFFEAF3FA)
        APPEARANCE_TRANSPARENT -> Color.Transparent
        APPEARANCE_CELADON -> SongPalette.CeladonWash
        APPEARANCE_SEAL -> SongPalette.Seal
        else -> SongPalette.PaperDeep
    }
}

@Composable
internal fun WidgetSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val stateDescriptionText = stringResource(if (checked) R.string.toggle_on else R.string.toggle_off)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .semantics(mergeDescendants = true) {
                stateDescription = stateDescriptionText
            }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        SongToggle(checked = checked, onCheckedChange = null)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
}

@Composable
private fun widgetConfigSummary(config: WidgetConfig): String {
    return listOfNotNull(
        stringResource(appearanceLabelRes(config.appearancePreset)),
        stringResource(R.string.widget_config_percent, config.backgroundOpacityPercent)
            .takeIf { widgetAppearanceSupportsOpacity(config.appearancePreset) },
        stringResource(contrastSummaryLabelRes(config.contrastMode)),
        stringResource(sortLabelRes(config.sortMode)),
        stringResource(densityLabelRes(config.densityMode))
    ).joinToString(" · ")
}

private fun appearanceLabelRes(value: Int): Int = when (value) {
    APPEARANCE_SOLID -> R.string.widget_config_appearance_solid
    APPEARANCE_TRANSLUCENT -> R.string.widget_config_appearance_translucent
    APPEARANCE_LIQUID_GLASS -> R.string.widget_config_appearance_liquid_glass
    APPEARANCE_TRANSPARENT -> R.string.widget_config_appearance_transparent
    APPEARANCE_CELADON -> R.string.widget_config_appearance_celadon
    APPEARANCE_SEAL -> R.string.widget_config_appearance_seal
    else -> R.string.widget_config_appearance_system
}

private fun contrastSummaryLabelRes(value: Int): Int = when (value) {
    CONTRAST_LIGHT_TEXT -> R.string.widget_config_contrast_light
    CONTRAST_DARK_TEXT -> R.string.widget_config_contrast_dark
    else -> R.string.widget_config_contrast_auto_short
}

private fun densityLabelRes(value: Int): Int = when (value) {
    DENSITY_COMPACT -> R.string.widget_config_density_compact
    DENSITY_COMFORTABLE -> R.string.widget_config_density_comfortable
    else -> R.string.widget_config_density_standard
}

private fun sortLabelRes(value: Int): Int = when (value) {
    SORT_HOME -> R.string.widget_config_sort_home
    SORT_PINNED_FIRST -> R.string.widget_config_sort_pinned
    SORT_NEAREST_FIRST -> R.string.widget_config_sort_nearest
    else -> R.string.widget_config_sort_home
}

private fun displayPolicyLabelRes(value: Int): Int = when (value) {
    DISPLAY_POLICY_FOLLOW_APP -> R.string.widget_config_display_follow_app
    DISPLAY_POLICY_COUNTDOWN -> R.string.widget_config_display_countdown
    else -> R.string.widget_config_display_auto
}

private fun contrastLabelRes(value: Int): Int = when (value) {
    CONTRAST_LIGHT_TEXT -> R.string.widget_config_contrast_light
    CONTRAST_DARK_TEXT -> R.string.widget_config_contrast_dark
    else -> R.string.widget_config_contrast_auto_summary
}
