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
import com.example.timeapk.ui.common.rememberSongHaptics
import com.example.timeapk.ui.components.SnapWheelPicker
import com.example.timeapk.ui.sound.SongSoundEffect
import com.example.timeapk.ui.sound.SongSoundscape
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
    val haptics = rememberSongHaptics()

    val languageMode by prefs.languageModeFlow.collectAsStateWithLifecycle(initialValue = LANG_ZH)
    val showHours by prefs.showHoursFlow.collectAsStateWithLifecycle(initialValue = true)
    val homeDensityMode by prefs.homeDensityModeFlow.collectAsStateWithLifecycle(initialValue = 1)
    val nearestBannerEnabled by prefs.homeNearestBannerEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
    val dateFormatMode by prefs.dateFormatModeFlow.collectAsStateWithLifecycle(initialValue = 0)
    val calendarWeekStart by prefs.calendarWeekStartFlow.collectAsStateWithLifecycle(
        initialValue = CALENDAR_WEEK_START_SYSTEM
    )
    val reduceMotionEnabled by prefs.reduceMotionEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    val songSoundEnabled by prefs.songSoundEnabledFlow.collectAsStateWithLifecycle(initialValue = false)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        SettingsGroupHeader(title = stringResource(R.string.settings_display_section_language_title))
        SettingsRadioGroup {
            listOf(
                LANG_ZH to stringResource(R.string.language_zh),
                LANG_EN to stringResource(R.string.language_en)
            ).forEach { (value, label) ->
                SettingsRadioRow(
                    label = label,
                    selected = languageMode == value,
                    onClick = {
                        haptics.tick()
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

        Spacer(modifier = Modifier.height(12.dp))
        SettingsGroupHeader(title = stringResource(R.string.settings_display_section_home_title))
        SettingsSwitchRow(
            title = stringResource(R.string.settings_show_hours),
            checked = showHours,
            onCheckedChange = { scope.launch { prefs.setShowHours(it) } }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))

        SettingsSwitchRow(
            title = stringResource(R.string.settings_nearest_banner_title),
            summary = stringResource(R.string.settings_nearest_banner_summary),
            checked = nearestBannerEnabled,
            onCheckedChange = { scope.launch { prefs.setHomeNearestBannerEnabled(it) } }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))

        SettingsRadioGroup {
            listOf(
                Triple(0, R.string.home_density_compact, R.string.home_density_compact_summary),
                Triple(1, R.string.home_density_detailed, R.string.home_density_detailed_summary)
            ).forEach { (value, titleRes, summaryRes) ->
                SettingsRadioRow(
                    label = stringResource(titleRes),
                    selected = homeDensityMode == value,
                    onClick = {
                        haptics.tick()
                        scope.launch { prefs.setHomeDensityMode(value) }
                    },
                    supportingText = stringResource(summaryRes)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        SettingsGroupHeader(title = stringResource(R.string.settings_display_section_date_title))
        SettingsRadioGroup {
            listOf(
                0 to R.string.date_format_dot,
                1 to R.string.date_format_dash
            ).forEach { (value, labelRes) ->
                SettingsRadioRow(
                    label = stringResource(labelRes),
                    selected = dateFormatMode == value,
                    onClick = {
                        haptics.tick()
                        scope.launch { prefs.setDateFormatMode(value) }
                    }
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft))
        Text(
            text = stringResource(R.string.calendar_week_start_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
        )
        SettingsRadioGroup {
            listOf(
                CALENDAR_WEEK_START_SYSTEM to R.string.calendar_week_start_system,
                CALENDAR_WEEK_START_MONDAY to R.string.calendar_week_start_monday,
                CALENDAR_WEEK_START_SUNDAY to R.string.calendar_week_start_sunday
            ).forEach { (value, labelRes) ->
                SettingsRadioRow(
                    label = stringResource(labelRes),
                    selected = calendarWeekStart == value,
                    onClick = {
                        haptics.tick()
                        scope.launch { prefs.setCalendarWeekStart(value) }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        SettingsGroupHeader(title = stringResource(R.string.settings_motion_sound_title))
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
            onCheckedChange = {
                if (it) {
                    SongSoundscape.preview(context, SongSoundEffect.Action)
                }
                scope.launch { prefs.setSongSoundEnabled(it) }
            }
        )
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
