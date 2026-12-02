package com.example.timeapk.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.*
import com.example.timeapk.notifications.RescheduleAllWorker
import com.example.timeapk.ui.components.SnapWheelPicker
import com.example.timeapk.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.utils.findActivity
import java.util.Locale


@Composable
fun DisplaySettingsContent(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val app = context.applicationContext as? TimeApplication
    if (app == null) return
    val prefs = app.userPrefs
    val scope = rememberCoroutineScope()
    val activity = context.findActivity()

    val languageMode by prefs.languageModeFlow.collectAsStateWithLifecycle(initialValue = LANG_ZH)
    val showHours by prefs.showHoursFlow.collectAsStateWithLifecycle(initialValue = true)
    val homeDensityMode by prefs.homeDensityModeFlow.collectAsStateWithLifecycle(initialValue = 1)
    val nearestBannerEnabled by prefs.homeNearestBannerEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
    val dateFormatMode by prefs.dateFormatModeFlow.collectAsStateWithLifecycle(initialValue = 0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        SettingsExpandableSection(
            title = stringResource(R.string.settings_display_section_language_title),
            summary = stringResource(if (languageMode == LANG_EN) R.string.language_en else R.string.language_zh),
            initiallyExpanded = true
        ) {
            SettingsRadioGroup {
                listOf(
                    LANG_ZH to stringResource(R.string.language_zh),
                    LANG_EN to stringResource(R.string.language_en)
                ).forEach { (value, label) ->
                    SettingsRadioRow(
                        label = label,
                        selected = languageMode == value,
                        onClick = {
                            scope.launch {
                                val app = context.applicationContext as TimeApplication
                                prefs.setLanguageMode(value)
                                WidgetUpdater.refreshCountdownWidgets(app)
                                com.example.timeapk.notifications.ReminderNotificationDelivery.ensureChannels(app)
                                RescheduleAllWorker.enqueue(app, "manual_language_changed")
                                val appliedByPlatform = com.example.timeapk.LocaleUtils.applyPlatformLocale(context, value)
                                if (!appliedByPlatform) {
                                    withContext(Dispatchers.Main) { activity?.recreate() }
                                }
                            }
                        }
                    )
                }
            }
        }

        SettingsExpandableSection(
            title = stringResource(R.string.settings_display_section_home_title),
            summary = stringResource(if (homeDensityMode == 0) R.string.home_density_compact else R.string.home_density_detailed)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_show_hours),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface
                )
                ClassicalToggle(
                    checked = showHours,
                    onCheckedChange = { scope.launch { prefs.setShowHours(it) } }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))

            SettingsSwitchRow(
                title = stringResource(R.string.settings_nearest_banner_title),
                summary = stringResource(R.string.settings_nearest_banner_summary),
                checked = nearestBannerEnabled,
                onCheckedChange = { scope.launch { prefs.setHomeNearestBannerEnabled(it) } }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))

            SettingsRadioGroup {
                listOf(
                    Triple(0, R.string.home_density_compact, R.string.home_density_compact_summary),
                    Triple(1, R.string.home_density_detailed, R.string.home_density_detailed_summary)
                ).forEach { (value, titleRes, summaryRes) ->
                    SettingsRadioRow(
                        label = stringResource(titleRes),
                        selected = homeDensityMode == value,
                        onClick = { scope.launch { prefs.setHomeDensityMode(value) } },
                        supportingText = stringResource(summaryRes)
                    )
                }
            }
        }

        SettingsExpandableSection(
            title = stringResource(R.string.settings_display_section_date_title),
            summary = stringResource(if (dateFormatMode == 1) R.string.date_format_dash else R.string.date_format_dot)
        ) {
            SettingsRadioGroup {
                listOf(
                    0 to R.string.date_format_dot,
                    1 to R.string.date_format_dash
                ).forEach { (value, labelRes) ->
                    SettingsRadioRow(
                        label = stringResource(labelRes),
                        selected = dateFormatMode == value,
                        onClick = { scope.launch { prefs.setDateFormatMode(value) } }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsReminderTimePickerWheels(
    hourOptions: List<Int>,
    minuteOptions: List<Int>,
    selectedHour: Int,
    selectedMinute: Int,
    onHourSelected: (Int) -> Unit,
    onMinuteSelected: (Int) -> Unit,
    onHourScrollStateChanged: (Boolean) -> Unit,
    onMinuteScrollStateChanged: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.reminder_time_hour),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SnapWheelPicker(
                items = hourOptions,
                selectedItem = selectedHour,
                onItemSelected = onHourSelected,
                accessibilityLabel = stringResource(R.string.reminder_time_hour),
                onScrollStateChanged = onHourScrollStateChanged,
                modifier = Modifier.fillMaxWidth(),
                itemLabel = { value -> String.format(Locale.US, "%02d", value) }
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.reminder_time_minute),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SnapWheelPicker(
                items = minuteOptions,
                selectedItem = selectedMinute,
                onItemSelected = onMinuteSelected,
                accessibilityLabel = stringResource(R.string.reminder_time_minute),
                onScrollStateChanged = onMinuteScrollStateChanged,
                modifier = Modifier.fillMaxWidth(),
                itemLabel = { value -> String.format(Locale.US, "%02d", value) }
            )
        }
    }
}

