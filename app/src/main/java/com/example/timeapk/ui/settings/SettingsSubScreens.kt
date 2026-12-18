package com.example.timeapk.ui.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.*
import com.example.timeapk.ui.common.SongMiniPreviewSurface
import com.example.timeapk.ui.common.rememberSongHaptics
import com.example.timeapk.ui.components.SongDialogButton
import com.example.timeapk.ui.components.SongFormDialog
import com.example.timeapk.ui.theme.ColorContrastGuardrail
import com.example.timeapk.ui.theme.DEFAULT_FONT_PRESET
import com.example.timeapk.ui.theme.FONT_PRESET_DEFAULT
import com.example.timeapk.ui.theme.FONT_PRESET_NOTO_SERIF_SC
import com.example.timeapk.ui.theme.FONT_PRESET_SONG_TITLE_SANS_BODY
import com.example.timeapk.ui.theme.FONT_PRESET_SYSTEM_SANS
import com.example.timeapk.ui.theme.FONT_PRESET_SYSTEM_SERIF
import com.example.timeapk.ui.theme.FONT_PRESET_ZCOOL_XIAOWEI
import com.example.timeapk.ui.theme.FontPresetValues
import com.example.timeapk.ui.theme.SongColorBoundary
import com.example.timeapk.ui.theme.SongColorSwatch
import com.example.timeapk.ui.theme.SongDarkBackground
import com.example.timeapk.ui.theme.SongDarkPrimary
import com.example.timeapk.ui.theme.SongDarkSecondary
import com.example.timeapk.ui.theme.SongDarkSurface
import com.example.timeapk.ui.theme.SongDarkTextOnBG
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongHexColorField
import com.example.timeapk.ui.theme.SongLightBackground
import com.example.timeapk.ui.theme.SongLightPrimary
import com.example.timeapk.ui.theme.SongLightSecondary
import com.example.timeapk.ui.theme.SongLightSurface
import com.example.timeapk.ui.theme.SongLightTextOnBG
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.theme.SongPalette
import com.example.timeapk.ui.theme.normalizeOpaqueThemeHex
import com.example.timeapk.ui.theme.typographyForFontPreset
import com.example.timeapk.widget.WidgetUpdater
import kotlinx.coroutines.launch
import kotlin.math.roundToInt


@Composable
fun ClassicalToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val stateDescription = stringResource(if (checked) R.string.toggle_on else R.string.toggle_off)
    val haptics = rememberSongHaptics()
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { next ->
                    haptics.toggle(next)
                    onCheckedChange(next)
                }
            )
            .semantics {
                role = Role.Switch
                this.stateDescription = stateDescription
            }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        com.example.timeapk.ui.theme.SongSwitchVisual(checked = checked)
    }
}

private val PRESET_COLOR_HEX = SongColorBoundary.recommendedPresetHexes()

private data class CuratedThemePreviewPalette(
    val paper: Color,
    val surface: Color,
    val ink: Color,
    val primary: Color,
    val secondary: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsContent(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val app = context.applicationContext as? TimeApplication
    if (app == null) return
    val prefs = app.userPrefs
    val scope = rememberCoroutineScope()
    val haptics = rememberSongHaptics()
    fun launchAppearanceUpdate(update: suspend () -> Unit) {
        app.launchAppTask {
            update()
            WidgetUpdater.refreshCountdownWidgets(app)
        }
    }

    val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = THEME_FOLLOW_SYSTEM)
    val themePreset by prefs.themePresetFlow.collectAsStateWithLifecycle(initialValue = THEME_PRESET_XUAN)
    val customBackgroundHex by prefs.customBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
    val customSurfaceHex by prefs.customSurfaceHexFlow.collectAsStateWithLifecycle(initialValue = null)
    val customPrimaryHex by prefs.customPrimaryHexFlow.collectAsStateWithLifecycle(initialValue = null)
    val customOnBackgroundHex by prefs.customOnBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
    val fontPreset by prefs.fontPresetFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_FONT_PRESET)
    val appBaseFontScale by prefs.appBaseFontScaleFlow.collectAsStateWithLifecycle(initialValue = 1f)
    var appBaseFontScaleDraft by remember(appBaseFontScale) { mutableFloatStateOf(appBaseFontScale) }
    var colorPickerKey by remember { mutableStateOf<String?>(null) }
    var showFontPresetDialog by remember { mutableStateOf(false) }

    val resolvedDark = when (themeMode) {
        THEME_LIGHT -> false
        THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val isSoftDynamic = themePreset == THEME_PRESET_SOFT_DYNAMIC && supportsDynamic

    LaunchedEffect(appBaseFontScale) {
        appBaseFontScaleDraft = appBaseFontScale
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        SongMiniPreviewSurface(
            contentDescription = stringResource(R.string.settings_appearance_preview_cd),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.settings_appearance_preview_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.widget_config_preview_event_primary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.widget_config_preview_value_primary),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Text(
            text = stringResource(R.string.theme_preset_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        CuratedThemePresetGrid(
            selectedPreset = if (supportsDynamic) themePreset else themePreset.coerceAtMost(THEME_PRESET_INK_BAMBOO),
            resolvedDark = resolvedDark,
            supportsDynamic = supportsDynamic,
            onSelectPreset = { preset ->
                haptics.tick()
                launchAppearanceUpdate {
                    prefs.setThemePreset(preset)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        )

        SettingsExpandableSection(
            title = stringResource(R.string.theme_title),
            summary = stringResource(themeModeLabelRes(themeMode)),
            initiallyExpanded = true
        ) {
            SettingsRadioGroup {
                listOf(
                    THEME_FOLLOW_SYSTEM to stringResource(R.string.theme_follow_system),
                    THEME_LIGHT to stringResource(R.string.theme_light),
                    THEME_DARK to stringResource(R.string.theme_dark)
                ).forEach { (value, label) ->
                    SettingsRadioRow(
                        label = label,
                        selected = themeMode == value,
                        onClick = {
                            haptics.tick()
                            launchAppearanceUpdate {
                                prefs.setThemeMode(value)
                            }
                        }
                    )
                }
            }
        }

        val customColorCount = listOf(customBackgroundHex, customSurfaceHex, customPrimaryHex, customOnBackgroundHex)
            .count { !it.isNullOrBlank() }
        SettingsExpandableSection(
            title = stringResource(R.string.settings_custom_colors_advanced_title),
            summary = when {
                isSoftDynamic -> stringResource(R.string.settings_custom_colors_dynamic_note)
                customColorCount == 0 -> stringResource(R.string.settings_value_default)
                else -> pluralStringResource(R.plurals.settings_custom_colors_count, customColorCount, customColorCount)
            },
            initiallyExpanded = false
        ) {
            if (isSoftDynamic) {
                Text(
                    text = stringResource(R.string.settings_custom_colors_dynamic_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            CustomColorRow(
                label = stringResource(R.string.custom_color_background),
                currentHex = customBackgroundHex,
                defaultColor = MaterialTheme.colorScheme.background,
                onPick = { if (!isSoftDynamic) colorPickerKey = "background" },
                onReset = {
                    if (!isSoftDynamic) {
                        launchAppearanceUpdate { prefs.setCustomBackgroundHex(null) }
                    }
                }
            )
            CustomColorRow(
                label = stringResource(R.string.custom_color_surface),
                currentHex = customSurfaceHex,
                defaultColor = MaterialTheme.colorScheme.surfaceVariant,
                onPick = { if (!isSoftDynamic) colorPickerKey = "surface" },
                onReset = {
                    if (!isSoftDynamic) {
                        launchAppearanceUpdate { prefs.setCustomSurfaceHex(null) }
                    }
                }
            )
            CustomColorRow(
                label = stringResource(R.string.custom_color_primary),
                currentHex = customPrimaryHex,
                defaultColor = MaterialTheme.colorScheme.primary,
                onPick = { if (!isSoftDynamic) colorPickerKey = "primary" },
                onReset = {
                    if (!isSoftDynamic) {
                        launchAppearanceUpdate { prefs.setCustomPrimaryHex(null) }
                    }
                }
            )
            CustomColorRow(
                label = stringResource(R.string.custom_color_on_background),
                currentHex = customOnBackgroundHex,
                defaultColor = MaterialTheme.colorScheme.onBackground,
                showBorder = true,
                onPick = { if (!isSoftDynamic) colorPickerKey = "on_background" },
                onReset = {
                    if (!isSoftDynamic) {
                        launchAppearanceUpdate { prefs.setCustomOnBackgroundHex(null) }
                    }
                }
            )
        }

        colorPickerKey?.let { key ->
            val (label, setter) = when (key) {
                "background" -> stringResource(R.string.custom_color_background) to { hex: String ->
                    launchAppearanceUpdate { prefs.setCustomBackgroundHex(hex) }
                }
                "surface" -> stringResource(R.string.custom_color_surface) to { hex: String ->
                    launchAppearanceUpdate { prefs.setCustomSurfaceHex(hex) }
                }
                "primary" -> stringResource(R.string.custom_color_primary) to { hex: String ->
                    launchAppearanceUpdate { prefs.setCustomPrimaryHex(hex) }
                }
                "on_background" -> stringResource(R.string.custom_color_on_background) to { hex: String ->
                    launchAppearanceUpdate { prefs.setCustomOnBackgroundHex(hex) }
                }
                else -> return@let
            }
            var customHexInput by remember(key) { mutableStateOf("") }
            var contrastErrorRatio by remember(key) { mutableStateOf<Double?>(null) }
            val currentColorScheme = MaterialTheme.colorScheme
            val normalizedCustomHex = remember(customHexInput) {
                normalizeOpaqueThemeHex(customHexInput).orEmpty()
            }
            val isValidHex = normalizedCustomHex.isNotEmpty()
            val candidateAudit = remember(key, customHexInput, currentColorScheme) {
                parseHexColor(normalizedCustomHex)?.let {
                    evaluateContrastAuditForKey(currentColorScheme, key, it)
                }
            }
            fun tryApplyColor(hex: String) {
                val parsed = parseHexColor(hex) ?: return
                val audit = evaluateContrastAuditForKey(currentColorScheme, key, parsed)
                if (audit.isPass) {
                    setter(hex)
                    colorPickerKey = null
                    contrastErrorRatio = null
                } else {
                    contrastErrorRatio = audit.minRatio
                }
            }

            SongFormDialog(
                title = label,
                onDismissRequest = { colorPickerKey = null },
                content = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PRESET_COLOR_HEX.forEach { hex ->
                                SongColorSwatch(
                                    color = Color(hex.toColorInt()),
                                    onClick = { tryApplyColor(hex) },
                                    selected = false,
                                    showBorder = true,
                                    contentDescription = stringResource(
                                        R.string.cd_event_color_option,
                                        com.example.timeapk.ui.theme.songColorNameForHex(hex)
                                    )
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))
                        SongHexColorField(
                            value = customHexInput,
                            onValueChange = {
                                customHexInput = it.removePrefix("#").take(6).uppercase()
                                contrastErrorRatio = null
                            },
                            label = stringResource(R.string.custom_color_hex_hint),
                            placeholder = "RRGGBB",
                            isError = customHexInput.isNotEmpty() && (!isValidHex || candidateAudit?.isPass == false),
                            previewColor = if (isValidHex) Color(normalizedCustomHex.toColorInt()) else null,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val customAuditFailed = isValidHex && candidateAudit?.isPass == false
                        if (customAuditFailed) {
                            Text(
                                text = stringResource(
                                    R.string.custom_color_contrast_error,
                                    candidateAudit?.minRatio ?: 0.0
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        contrastErrorRatio?.let { minRatio ->
                            Text(
                                text = stringResource(R.string.custom_color_contrast_error, minRatio),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                buttons = {
                    SongDialogButton(
                        text = stringResource(android.R.string.cancel),
                        onClick = { colorPickerKey = null }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    SongDialogButton(
                        text = stringResource(android.R.string.ok),
                        onClick = { tryApplyColor(normalizedCustomHex) },
                        enabled = isValidHex && candidateAudit?.isPass == true
                    )
                }
            )
        }

        if (showFontPresetDialog) {
            FontPresetPickerDialog(
                selectedPreset = fontPreset,
                onPresetSelected = { preset ->
                    haptics.tick()
                    scope.launch {
                        prefs.setFontPreset(preset)
                        WidgetUpdater.refreshCountdownWidgets(context.applicationContext)
                    }
                    showFontPresetDialog = false
                },
                onDismiss = { showFontPresetDialog = false }
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
        SettingsPressableRow(onClick = { showFontPresetDialog = true }) {
            val description = fontPresetDescription(fontPreset)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.font_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SettingsSupportText(text = description)
            }
            Text(
                text = fontPresetTitle(fontPreset),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(6.dp))
            SongLineIcon(
                kind = SongLineIconKind.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                size = 18.dp
            )
        }

        val fontScalePercent = (appBaseFontScaleDraft * 100).roundToInt()
        val fontScaleSummary = stringResource(R.string.settings_font_scale_summary, fontScalePercent)
        val fontScaleSliderCd = stringResource(R.string.settings_app_font_scale_slider_cd)
        SettingsExpandableSection(
            title = stringResource(R.string.settings_typography_scale_title),
            summary = fontScaleSummary
        ) {
            Text(
                text = stringResource(R.string.settings_app_font_scale_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = fontScaleSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
            Slider(
                value = appBaseFontScaleDraft,
                onValueChange = {
                    appBaseFontScaleDraft = it.coerceIn(
                        SongDesignTokens.BaseFontScaleMin,
                        SongDesignTokens.BaseFontScaleMax
                    )
                },
                valueRange = SongDesignTokens.BaseFontScaleMin..SongDesignTokens.BaseFontScaleMax,
                onValueChangeFinished = {
                    haptics.tick()
                    scope.launch { prefs.setAppBaseFontScale(appBaseFontScaleDraft) }
                },
                modifier = Modifier
                    .padding(top = 4.dp)
                    .semantics {
                        contentDescription = fontScaleSliderCd
                        stateDescription = fontScaleSummary
                    }
            )
            TextButton(
                onClick = {
                    haptics.tick()
                    appBaseFontScaleDraft = 1f
                    scope.launch { prefs.setAppBaseFontScale(1f) }
                }
            ) {
                Text(stringResource(R.string.settings_font_scale_reset))
            }
        }
    }
}

@Composable
private fun CuratedThemePresetGrid(
    selectedPreset: Int,
    resolvedDark: Boolean,
    supportsDynamic: Boolean,
    onSelectPreset: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val presets = remember(supportsDynamic) {
        buildList {
            add(THEME_PRESET_XUAN)
            add(THEME_PRESET_CELADON)
            add(THEME_PRESET_INK_BAMBOO)
            if (supportsDynamic) add(THEME_PRESET_SOFT_DYNAMIC)
        }
    }
    Column(
        modifier = modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        presets.chunked(2).forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowPresets.forEach { preset ->
                    CuratedThemeCard(
                        preset = preset,
                        selected = selectedPreset == preset,
                        resolvedDark = resolvedDark,
                        onClick = { onSelectPreset(preset) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowPresets.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CuratedThemeCard(
    preset: Int,
    selected: Boolean,
    resolvedDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = remember(preset, resolvedDark, context) {
        curatedThemePreviewPalette(context, preset, resolvedDark)
    }
    val label = stringResource(themePresetLabelRes(preset))
    val selectedState = stringResource(R.string.settings_theme_preset_selected)
    val shape = RoundedCornerShape(SongDesignTokens.RadiusMd.dp)
    val borderStroke = if (selected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(
            SongDesignTokens.BorderWidth.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
        )
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                if (selected) stateDescription = selectedState
            },
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = borderStroke,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(SongDesignTokens.RadiusSm.dp))
                    .background(palette.paper)
                    .border(
                        SongDesignTokens.BorderWidth.dp,
                        palette.ink.copy(alpha = 0.16f),
                        RoundedCornerShape(SongDesignTokens.RadiusSm.dp)
                    )
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.ink.copy(alpha = 0.78f))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(palette.primary)
                            )
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(palette.secondary)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(SongDesignTokens.RadiusXs.dp))
                            .background(palette.surface)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(palette.ink.copy(alpha = 0.34f))
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Spacer(modifier = Modifier.width(4.dp))
                    SongLineIcon(
                        kind = SongLineIconKind.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 16.dp
                    )
                }
            }
        }
    }
}

private fun curatedThemePreviewPalette(
    context: android.content.Context,
    preset: Int,
    dark: Boolean
): CuratedThemePreviewPalette {
    return when (preset) {
        THEME_PRESET_CELADON -> if (dark) {
            CuratedThemePreviewPalette(
                paper = Color(0xFF17201E),
                surface = Color(0xFF1F2A27),
                ink = SongPalette.DarkInk,
                primary = SongPalette.CeladonBright,
                secondary = SongPalette.BambooOnDark
            )
        } else {
            CuratedThemePreviewPalette(
                paper = SongPalette.CeladonPaper,
                surface = SongPalette.CeladonSurface,
                ink = SongPalette.Ink,
                primary = SongPalette.Celadon,
                secondary = SongPalette.Jade
            )
        }
        THEME_PRESET_INK_BAMBOO -> if (dark) {
            CuratedThemePreviewPalette(
                paper = Color(0xFF181F1B),
                surface = Color(0xFF202924),
                ink = SongPalette.DarkInk,
                primary = SongPalette.BambooOnDark,
                secondary = SongPalette.CeladonBright
            )
        } else {
            CuratedThemePreviewPalette(
                paper = SongPalette.BambooPaper,
                surface = SongPalette.BambooSurface,
                ink = SongPalette.Ink,
                primary = SongPalette.BambooPrimary,
                secondary = SongPalette.Celadon
            )
        }
        THEME_PRESET_SOFT_DYNAMIC -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            val basePaper = if (dark) SongDarkBackground else SongLightBackground
            val baseSurface = if (dark) SongDarkSurface else SongLightSurface
            val baseInk = if (dark) SongDarkTextOnBG else SongLightTextOnBG
            val basePrimary = if (dark) SongDarkPrimary else SongLightPrimary
            val baseSecondary = if (dark) SongDarkSecondary else SongLightSecondary
            val paperTintStrength = if (dark) 0.10f else 0.08f
            CuratedThemePreviewPalette(
                paper = lerp(basePaper, dynamic.primary, paperTintStrength),
                surface = lerp(baseSurface, dynamic.primary, paperTintStrength * 0.7f),
                ink = baseInk,
                primary = lerp(dynamic.primary, basePrimary, 0.18f),
                secondary = lerp(dynamic.secondary, baseSecondary, 0.18f)
            )
        } else {
            CuratedThemePreviewPalette(
                paper = if (dark) SongDarkBackground else SongLightBackground,
                surface = if (dark) SongDarkSurface else SongLightSurface,
                ink = if (dark) SongDarkTextOnBG else SongLightTextOnBG,
                primary = if (dark) SongDarkPrimary else SongLightPrimary,
                secondary = if (dark) SongDarkSecondary else SongLightSecondary
            )
        }
        else -> CuratedThemePreviewPalette(
            paper = if (dark) SongDarkBackground else SongLightBackground,
            surface = if (dark) SongDarkSurface else SongLightSurface,
            ink = if (dark) SongDarkTextOnBG else SongLightTextOnBG,
            primary = if (dark) SongDarkPrimary else SongLightPrimary,
            secondary = if (dark) SongDarkSecondary else SongLightSecondary
        )
    }
}

internal fun themePresetLabelRes(themePreset: Int): Int = when (themePreset) {
    THEME_PRESET_CELADON -> R.string.theme_preset_celadon
    THEME_PRESET_INK_BAMBOO -> R.string.theme_preset_ink_bamboo
    THEME_PRESET_SOFT_DYNAMIC -> R.string.theme_preset_soft_dynamic
    else -> R.string.theme_preset_xuan
}

internal fun themeModeLabelRes(themeMode: Int): Int = when (themeMode) {
    THEME_LIGHT -> R.string.theme_light
    THEME_DARK -> R.string.theme_dark
    else -> R.string.theme_follow_system
}

@Composable
private fun FontPresetPickerDialog(
    selectedPreset: Int,
    onPresetSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    SongFormDialog(
        title = stringResource(R.string.settings_font_picker_title),
        onDismissRequest = onDismiss,
        content = {
            SettingsRadioGroup(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FontPresetValues.forEach { preset ->
                    val previewTypography = typographyForFontPreset(preset)
                    val description = fontPresetDescription(preset)
                    SettingsRadioRow(
                        label = fontPresetTitle(preset),
                        selected = selectedPreset == preset,
                        onClick = { onPresetSelected(preset) },
                        labelStyle = previewTypography.titleMedium,
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.settings_font_preview_text),
                                style = previewTypography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            SettingsSupportText(
                                text = description,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    )
                }
            }
        },
        buttons = {
            SongDialogButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss
            )
        }
    )
}

@Composable
internal fun fontPresetTitle(preset: Int): String {
    return stringResource(
        when (preset) {
            FONT_PRESET_NOTO_SERIF_SC -> R.string.font_noto_serif_sc
            FONT_PRESET_SONG_TITLE_SANS_BODY -> R.string.font_song_title_sans_body
            FONT_PRESET_SYSTEM_SANS -> R.string.font_system_sans
            FONT_PRESET_ZCOOL_XIAOWEI -> R.string.font_zcool_xiaowei
            FONT_PRESET_SYSTEM_SERIF -> R.string.font_serif
            FONT_PRESET_DEFAULT -> R.string.font_default
            else -> R.string.font_noto_serif_sc
        }
    )
}

@Composable
private fun fontPresetDescription(preset: Int): String {
    return stringResource(
        when (preset) {
            FONT_PRESET_NOTO_SERIF_SC -> R.string.font_noto_serif_sc_desc
            FONT_PRESET_SONG_TITLE_SANS_BODY -> R.string.font_song_title_sans_body_desc
            FONT_PRESET_SYSTEM_SANS -> R.string.font_system_sans_desc
            FONT_PRESET_ZCOOL_XIAOWEI -> R.string.font_zcool_xiaowei_desc
            FONT_PRESET_SYSTEM_SERIF -> R.string.font_serif_desc
            FONT_PRESET_DEFAULT -> R.string.font_default_desc
            else -> R.string.font_noto_serif_sc_desc
        }
    )
}

@Composable
internal fun SettingsSupportText(
    text: String,
    modifier: Modifier = Modifier
) {
    if (text.isBlank()) return
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
private fun SettingsTrailingSupportText(text: String) {
    if (text.isBlank()) return
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}


private fun parseHexColor(hex: String): Color? {
    val normalized = normalizeOpaqueThemeHex(hex) ?: return null
    return Color(normalized.toColorInt())
}

private fun evaluateContrastAuditForKey(
    colorScheme: ColorScheme,
    key: String,
    candidate: Color
): com.example.timeapk.ui.theme.ContrastAudit {
    val background = if (key == "background") candidate else colorScheme.background
    val surface = if (key == "surface") candidate else colorScheme.surface
    val primary = if (key == "primary") candidate else colorScheme.primary
    val onBackground = if (key == "on_background") candidate else colorScheme.onBackground
    val onSurface = if (key == "on_background") candidate else colorScheme.onSurface
    val onPrimary = colorScheme.onPrimary
    return ColorContrastGuardrail.audit(
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        primary = primary,
        onPrimary = onPrimary
    )
}
