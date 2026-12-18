package com.example.timeapk.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.timeapk.LocalePreferenceMirror
import com.example.timeapk.LocaleUtils
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.LANG_ZH
import com.example.timeapk.data.THEME_PRESET_XUAN
import com.example.timeapk.ui.components.SongConfirmDialog
import com.example.timeapk.ui.settings.WidgetConfigEditor
import com.example.timeapk.ui.settings.WidgetConfigPreview
import com.example.timeapk.ui.settings.WidgetPreviewBackdropMode
import com.example.timeapk.ui.settings.WidgetPreviewBackdropSelector
import com.example.timeapk.ui.settings.WidgetPreviewSizeStrip
import com.example.timeapk.ui.settings.drawSimulatedWallpaperBackdrop
import com.example.timeapk.ui.theme.DEFAULT_FONT_PRESET
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.theme.TimeAPKTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val mode = LocalePreferenceMirror.read(newBase) ?: LANG_ZH
        super.attachBaseContext(LocaleUtils.wrapContext(newBase, mode))
    }

    private val appWidgetId: Int
        get() = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setResult(Activity.RESULT_CANCELED)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            val app = applicationContext as TimeApplication
            val prefs = app.userPrefs
            val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = 0)
            val dynamicColor by prefs.dynamicColorEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
            val customBackgroundHex by prefs.customBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customSurfaceHex by prefs.customSurfaceHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customPrimaryHex by prefs.customPrimaryHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customOnBackgroundHex by prefs.customOnBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val fontPreset by prefs.fontPresetFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_FONT_PRESET)
            val themePreset by prefs.themePresetFlow.collectAsStateWithLifecycle(initialValue = THEME_PRESET_XUAN)
            val appBaseFontScale by prefs.appBaseFontScaleFlow.collectAsStateWithLifecycle(initialValue = 1f)
            var backdropMode by rememberSaveable { mutableStateOf(WidgetPreviewBackdropMode.LIVE_WALLPAPER) }

            TimeAPKTheme(
                themeMode = themeMode,
                darkTheme = isSystemInDarkTheme(),
                dynamicColor = dynamicColor,
                themePreset = themePreset,
                fontPreset = fontPreset,
                baseFontScale = appBaseFontScale,
                customBackgroundHex = customBackgroundHex,
                customSurfaceHex = customSurfaceHex,
                customPrimaryHex = customPrimaryHex,
                customOnBackgroundHex = customOnBackgroundHex,
                transparentStatusBar = true,
                lightStatusBarIcons = backdropMode == WidgetPreviewBackdropMode.LIGHT_SIMULATED
            ) {
                WidgetConfigRoute(
                    appWidgetId = appWidgetId,
                    backdropMode = backdropMode,
                    onBackdropModeChange = { backdropMode = it },
                    onCancel = { finish() },
                    onSaved = {
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        )
                        finish()
                    }
                )
            }
        }
    }
}

internal fun applyHostWidgetDimensions(
    context: Context,
    appWidgetId: Int,
    base: WidgetConfig
): WidgetConfig {
    val options = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
    }.getOrNull() ?: return base
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
    val hasSizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        @Suppress("DEPRECATION")
        !options.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).isNullOrEmpty()
    } else {
        false
    }
    if (!hasSizes && minW <= 0 && maxW <= 0 && minH <= 0 && maxH <= 0) {
        return base
    }
    val (widthDp, heightDp) = WidgetSizeBucket.resolveRenderSizeDp(
        context = context,
        options = options,
        fallbackWidthDp = WidgetSizeBucket.nominalDimensionDp(base.widthCells),
        fallbackHeightDp = WidgetSizeBucket.nominalDimensionDp(base.heightCells)
    )
    return base.copy(
        widthCells = cellsFromWidgetDp(widthDp),
        heightCells = cellsFromWidgetDp(heightDp)
    ).sanitize()
}

private fun cellsFromWidgetDp(dp: Int): Int = ((dp - 40 + 35) / 70).coerceIn(1, 4)

@Composable
internal fun WidgetConfigRoute(
    appWidgetId: Int,
    backdropMode: WidgetPreviewBackdropMode = WidgetPreviewBackdropMode.LIVE_WALLPAPER,
    onBackdropModeChange: (WidgetPreviewBackdropMode) -> Unit = {},
    onCancel: () -> Unit,
    onSaved: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember(context) { WidgetConfigRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var initialConfig by rememberSaveable(appWidgetId, stateSaver = WidgetConfigDraftSaver) {
        mutableStateOf(WidgetConfig.default())
    }
    var config by rememberSaveable(appWidgetId, stateSaver = WidgetConfigDraftSaver) {
        mutableStateOf(WidgetConfig.default())
    }
    var configLoaded by rememberSaveable(appWidgetId) { mutableStateOf(false) }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var loadFailed by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(appWidgetId, loadAttempt) {
        if (!configLoaded) {
            loadFailed = false
            try {
                val loaded = applyHostWidgetDimensions(
                    context = context,
                    appWidgetId = appWidgetId,
                    base = repository.getConfigForWidget(appWidgetId)
                )
                initialConfig = loaded
                config = loaded
                configLoaded = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadFailed = true
            }
        }
    }

    val hasUnsavedChanges = configLoaded && config != initialConfig
    val handleBack: () -> Unit = {
        if (!isSaving) {
            if (hasUnsavedChanges) {
                showDiscardConfirm = true
            } else {
                onCancel()
            }
        }
    }

    val onSaveClick: () -> Unit = {
        if (configLoaded && !isSaving) {
            isSaving = true
            saveFailed = false
            scope.launch {
                try {
                    repository.setConfigForWidget(appWidgetId, config)
                    CountdownAppWidgetProvider.refreshWidgetAndAwait(context, appWidgetId)
                    onSaved()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    saveFailed = true
                } finally {
                    isSaving = false
                }
            }
        }
    }

    BackHandler(enabled = isSaving || hasUnsavedChanges) {
        if (!isSaving && hasUnsavedChanges) {
            showDiscardConfirm = true
        }
    }

    if (showDiscardConfirm) {
        SongConfirmDialog(
            title = stringResource(R.string.widget_config_discard_title),
            message = stringResource(R.string.widget_config_discard_message),
            confirmText = stringResource(R.string.widget_config_discard_confirm),
            dismissText = stringResource(R.string.widget_config_keep_editing),
            destructiveConfirm = true,
            onConfirm = {
                showDiscardConfirm = false
                onCancel()
            },
            onDismiss = { showDiscardConfirm = false }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                when (backdropMode) {
                    WidgetPreviewBackdropMode.LIGHT_SIMULATED -> drawSimulatedWallpaperBackdrop(false)
                    WidgetPreviewBackdropMode.DARK_SIMULATED -> drawSimulatedWallpaperBackdrop(true)
                    else -> drawRect(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent),
                            endY = 260f
                        )
                    )
                }
            }
    ) {
        val isWideLayout = maxWidth >= 600.dp

        @Composable
        fun PreviewStagePane(modifier: Modifier, maxPreviewHeightDp: Int) {
            Column(
                modifier = modifier,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                WidgetConfigStageTopBar(
                    title = stringResource(R.string.widget_config_title),
                    backEnabled = !isSaving,
                    onBackClick = handleBack
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (configLoaded) {
                        WidgetConfigPreview(
                            config = config,
                            backdropMode = WidgetPreviewBackdropMode.LIVE_WALLPAPER,
                            maxPreviewHeight = maxPreviewHeightDp.dp
                        )
                    } else if (!loadFailed) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
                if (configLoaded) {
                    WidgetPreviewBackdropSelector(
                        selected = backdropMode,
                        includeLiveOption = true,
                        onSelected = onBackdropModeChange,
                        translucentChrome = true,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    WidgetPreviewSizeStrip(
                        widthCells = config.widthCells,
                        heightCells = config.heightCells,
                        onSizeSelected = { w, h ->
                            if (!isSaving) {
                                config = config.copy(widthCells = w, heightCells = h).sanitize()
                                saveFailed = false
                            }
                        },
                        translucentChrome = true,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
        }

        @Composable
        fun ControlsSheetPane(modifier: Modifier, shape: RoundedCornerShape, showDragHandle: Boolean) {
            Surface(
                modifier = modifier,
                shape = shape,
                color = MaterialTheme.colorScheme.background,
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (showDragHandle) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 4.dp)
                                    .background(
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 6.dp)
                    ) {
                        if (loadFailed) {
                            Text(
                                text = stringResource(R.string.widget_load_failed),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .clickable(role = Role.Button) { loadAttempt += 1 }
                                    .padding(vertical = 16.dp)
                            )
                        } else if (!configLoaded || isSaving) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        } else {
                            if (saveFailed) {
                                Text(
                                    text = stringResource(R.string.widget_save_failed),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }
                            WidgetConfigEditor(
                                config = config,
                                showPreview = false,
                                onConfigChange = {
                                    if (!isSaving) {
                                        config = it
                                        saveFailed = false
                                    }
                                }
                            )
                        }
                    }
                    WidgetConfigSaveBar(
                        enabled = configLoaded && !isSaving,
                        isSaving = isSaving,
                        onSaveClick = onSaveClick
                    )
                }
            }
        }

        if (isWideLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                PreviewStagePane(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    maxPreviewHeightDp = 240
                )
                ControlsSheetPane(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                        .statusBarsPadding(),
                    shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                    showDragHandle = false
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                PreviewStagePane(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.42f)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    maxPreviewHeightDp = 196
                )
                ControlsSheetPane(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.58f),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    showDragHandle = true
                )
            }
        }
    }
}

@Composable
internal fun WidgetConfigStageTopBar(
    title: String,
    backEnabled: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val backDesc = stringResource(R.string.nav_back)
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(Color.Black.copy(alpha = 0.34f), RoundedCornerShape(24.dp))
                .clickable(enabled = backEnabled, role = Role.Button, onClick = onBackClick)
                .semantics { contentDescription = backDesc },
            contentAlignment = Alignment.Center
        ) {
            SongLineIcon(
                kind = SongLineIconKind.Back,
                contentDescription = null,
                tint = Color.White
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.34f), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )
        Spacer(modifier = Modifier.width(48.dp))
    }
}

@Composable
internal fun WidgetConfigSaveBar(
    enabled: Boolean,
    isSaving: Boolean,
    onSaveClick: () -> Unit,
    label: String = stringResource(R.string.widget_config_save)
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.20f))
        Surface(
            onClick = onSaveClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .heightIn(min = 48.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = label
                },
            shape = RoundedCornerShape(SongDesignTokens.StandardRadius.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.38f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(12.dp)
                            .size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

internal val WidgetConfigDraftSaver = Saver<WidgetConfig, String>(
    save = { it.toJson() },
    restore = { WidgetConfig.fromJson(it) }
)
