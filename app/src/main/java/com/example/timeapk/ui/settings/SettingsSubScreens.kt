package com.example.timeapk.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.*
import com.example.timeapk.ui.components.SongDialogButton
import com.example.timeapk.ui.components.SongFormDialog
import com.example.timeapk.ui.common.SongMiniPreviewSurface
import com.example.timeapk.ui.theme.ColorContrastGuardrail
import com.example.timeapk.ui.theme.FONT_PRESET_DEFAULT
import com.example.timeapk.ui.theme.FONT_PRESET_NOTO_SERIF_SC
import com.example.timeapk.ui.theme.FONT_PRESET_SYSTEM_SANS
import com.example.timeapk.ui.theme.FONT_PRESET_SYSTEM_SERIF
import com.example.timeapk.ui.theme.FONT_PRESET_ZCOOL_XIAOWEI
import com.example.timeapk.ui.theme.FontPresetValues
import com.example.timeapk.ui.theme.SongColorBoundary
import com.example.timeapk.widget.WidgetUpdater
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import com.example.timeapk.ui.theme.SongColorSwatch
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongHexColorField
import com.example.timeapk.ui.theme.normalizeOpaqueThemeHex
import com.example.timeapk.ui.theme.typographyForFontPreset
import kotlin.math.roundToInt


@Composable
fun ClassicalToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val stateDescription = stringResource(if (checked) R.string.toggle_on else R.string.toggle_off)
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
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
    fun launchAppearanceUpdate(update: suspend () -> Unit) {
        app.launchAppTask {
            update()
            WidgetUpdater.refreshCountdownWidgets(app)
        }
    }

    val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = THEME_FOLLOW_SYSTEM)
    val customBackgroundHex by prefs.customBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
    val customSurfaceHex by prefs.customSurfaceHexFlow.collectAsStateWithLifecycle(initialValue = null)
    val customPrimaryHex by prefs.customPrimaryHexFlow.collectAsStateWithLifecycle(initialValue = null)
    val customOnBackgroundHex by prefs.customOnBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
    val fontPreset by prefs.fontPresetFlow.collectAsStateWithLifecycle(initialValue = 4)
    val appBaseFontScale by prefs.appBaseFontScaleFlow.collectAsStateWithLifecycle(initialValue = 1f)
    val dynamicColorEnabled by prefs.dynamicColorEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    val reduceMotionEnabled by prefs.reduceMotionEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    val songSoundEnabled by prefs.songSoundEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    var appBaseFontScaleDraft by remember(appBaseFontScale) { mutableFloatStateOf(appBaseFontScale) }
    var colorPickerKey by remember { mutableStateOf<String?>(null) }
    var showFontPresetDialog by remember { mutableStateOf(false) }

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
                            launchAppearanceUpdate {
                                prefs.setThemeMode(value)
                            }
                        }
                    )
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft))
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dynamic_color_title),
                    summary = stringResource(R.string.settings_dynamic_color_summary),
                    checked = dynamicColorEnabled,
                    onCheckedChange = { enabled -> scope.launch { prefs.setDynamicColorEnabled(enabled) } }
                )
            }
        }

        val customColorCount = listOf(customBackgroundHex, customSurfaceHex, customPrimaryHex, customOnBackgroundHex)
            .count { !it.isNullOrBlank() }
        SettingsExpandableSection(
            title = stringResource(R.string.custom_colors_title),
            summary = when {
                dynamicColorEnabled -> stringResource(R.string.settings_custom_colors_dynamic_note)
                customColorCount == 0 -> stringResource(R.string.settings_value_default)
                else -> pluralStringResource(R.plurals.settings_custom_colors_count, customColorCount, customColorCount)
            }
        ) {
            CustomColorRow(
                label = stringResource(R.string.custom_color_background),
                currentHex = customBackgroundHex,
                defaultColor = MaterialTheme.colorScheme.background,
                onPick = { colorPickerKey = "background" },
                onReset = { scope.launch { prefs.setCustomBackgroundHex(null) } }
            )
            CustomColorRow(
                label = stringResource(R.string.custom_color_surface),
                currentHex = customSurfaceHex,
                defaultColor = MaterialTheme.colorScheme.surfaceVariant,
                onPick = { colorPickerKey = "surface" },
                onReset = { scope.launch { prefs.setCustomSurfaceHex(null) } }
            )
            CustomColorRow(
                label = stringResource(R.string.custom_color_primary),
                currentHex = customPrimaryHex,
                defaultColor = MaterialTheme.colorScheme.primary,
                onPick = { colorPickerKey = "primary" },
                onReset = { scope.launch { prefs.setCustomPrimaryHex(null) } }
            )
            CustomColorRow(
                label = stringResource(R.string.custom_color_on_background),
                currentHex = customOnBackgroundHex,
                defaultColor = MaterialTheme.colorScheme.onBackground,
                showBorder = true,
                onPick = { colorPickerKey = "on_background" },
                onReset = { scope.launch { prefs.setCustomOnBackgroundHex(null) } }
            )
        }

        colorPickerKey?.let { key ->
            val (label, setter) = when (key) {
                "background" -> stringResource(R.string.custom_color_background) to { hex: String ->
                    scope.launch { prefs.setCustomBackgroundHex(hex) }
                }
                "surface" -> stringResource(R.string.custom_color_surface) to { hex: String ->
                    scope.launch { prefs.setCustomSurfaceHex(hex) }
                }
                "primary" -> stringResource(R.string.custom_color_primary) to { hex: String ->
                    scope.launch { prefs.setCustomPrimaryHex(hex) }
                }
                "on_background" -> stringResource(R.string.custom_color_on_background) to { hex: String ->
                    scope.launch { prefs.setCustomOnBackgroundHex(hex) }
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))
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
                    scope.launch { prefs.setFontPreset(preset) }
                    showFontPresetDialog = false
                },
                onDismiss = { showFontPresetDialog = false }
            )
        }

        SettingsExpandableSection(
            title = stringResource(R.string.font_title),
            summary = stringResource(R.string.settings_section_font_summary, fontPresetTitle(fontPreset))
        ) {
            SettingsPressableRow(onClick = { showFontPresetDialog = true }) {
                val description = fontPresetDescription(fontPreset)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_font_picker_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SettingsSupportText(text = description)
                }
                Text(
                    text = fontPresetTitle(fontPreset),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        SettingsExpandableSection(
            title = stringResource(R.string.settings_typography_scale_title),
            summary = stringResource(R.string.settings_font_scale_summary, (appBaseFontScaleDraft * 100).roundToInt())
        ) {
            Text(
                text = stringResource(R.string.settings_app_font_scale_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.settings_font_scale_summary, (appBaseFontScaleDraft * 100).roundToInt()),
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
                    scope.launch { prefs.setAppBaseFontScale(appBaseFontScaleDraft) }
                },
                modifier = Modifier.padding(top = 4.dp)
            )
            TextButton(
                onClick = {
                    appBaseFontScaleDraft = 1f
                    scope.launch { prefs.setAppBaseFontScale(1f) }
                }
            ) {
                Text(stringResource(R.string.settings_font_scale_reset))
            }
        }

        SettingsExpandableSection(
            title = stringResource(R.string.settings_motion_sound_title),
            summary = listOfNotNull(
                stringResource(R.string.settings_reduce_motion_title).takeIf { reduceMotionEnabled },
                stringResource(R.string.settings_song_sound_title).takeIf { songSoundEnabled }
            ).joinToString(" · ").ifEmpty { stringResource(R.string.settings_value_default) }
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_reduce_motion_title),
                summary = stringResource(R.string.settings_reduce_motion_summary),
                checked = reduceMotionEnabled,
                onCheckedChange = { scope.launch { prefs.setReduceMotionEnabled(it) } }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft))
            SettingsSwitchRow(
                title = stringResource(R.string.settings_song_sound_title),
                summary = stringResource(R.string.settings_song_sound_summary),
                checked = songSoundEnabled,
                onCheckedChange = { scope.launch { prefs.setSongSoundEnabled(it) } }
            )
        }
    }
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
