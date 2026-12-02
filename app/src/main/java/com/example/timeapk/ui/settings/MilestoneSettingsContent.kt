package com.example.timeapk.ui.settings

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import com.example.timeapk.permissions.canPostEventReminderNotifications
import com.example.timeapk.permissions.hasCalendarReadWritePermission
import com.example.timeapk.permissions.markCalendarPermissionRequested
import com.example.timeapk.permissions.openAppDetailsSettings
import com.example.timeapk.permissions.openAppNotificationSettings
import com.example.timeapk.permissions.shouldShowCalendarPermissionRationaleCompat
import com.example.timeapk.permissions.wasCalendarPermissionRequestedBefore
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.*
import com.example.timeapk.notifications.RescheduleAllWorker
import com.example.timeapk.notifications.rescheduleMilestoneReminders
import com.example.timeapk.notifications.ScheduleSyncManager
import com.example.timeapk.ui.components.PermissionActionDialog
import com.example.timeapk.ui.components.PermissionDialogSpec
import com.example.timeapk.ui.components.SongWheelPickerDialog
import com.example.timeapk.ui.common.SongReminderStatusStrip
import com.example.timeapk.ui.reminder.ReminderStatusAction
import com.example.timeapk.ui.reminder.ReminderStatusSummary
import com.example.timeapk.ui.reminder.buildReminderStatus
import com.example.timeapk.widget.WidgetUpdater
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongFilterChip
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MilestoneSettingsContent(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as? TimeApplication
    if (app == null) return
    val prefs = app.userPrefs
    val scope = rememberCoroutineScope()

    val showMilestone by prefs.showMilestoneFlow.collectAsStateWithLifecycle(initialValue = true)
    val smartMilestonesEnabled by prefs.smartMilestonesEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
    val milestoneRemindEnabled by prefs.milestoneRemindEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    val milestoneRemindDaysAhead by prefs.milestoneRemindDaysAheadFlow.collectAsStateWithLifecycle(initialValue = 7)
    val milestoneRemindTimeMinutesOfDay by prefs.milestoneRemindTimeMinutesOfDayFlow.collectAsStateWithLifecycle(initialValue = 480)
    val defaultEventRemindEnabled by prefs.defaultEventRemindEnabledFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_NEW_EVENT_REMIND_ENABLED
    )
    val defaultEventRemindDaysBefore by prefs.defaultEventRemindDaysBeforeFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_NEW_EVENT_REMIND_DAYS_BEFORE
    )
    val defaultEventRemindTimeMinutesOfDay by prefs.defaultEventRemindTimeMinutesOfDayFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_NEW_EVENT_REMIND_TIME_MINUTES_OF_DAY
    )
    val customMilestones by prefs.customMilestonesFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_MILESTONE_DAYS)
    val scheduleTargetCalendarId by prefs.scheduleTargetCalendarIdFlow.collectAsStateWithLifecycle(initialValue = null)
    val scheduleUseRRuleSync by prefs.scheduleUseRRuleSyncFlow.collectAsStateWithLifecycle(initialValue = true)
    val onLabel = stringResource(R.string.toggle_on)
    val offLabel = stringResource(R.string.toggle_off)
    val defaultReminderSummary = if (defaultEventRemindEnabled) stringResource(
        R.string.settings_section_reminder_timing,
        reminderLeadLabel(defaultEventRemindDaysBefore),
        formatMinutesOfDay(defaultEventRemindTimeMinutesOfDay)
    ) else offLabel
    val milestoneReminderSummary = if (milestoneRemindEnabled) stringResource(
        R.string.settings_section_reminder_timing,
        reminderLeadLabel(milestoneRemindDaysAhead),
        formatMinutesOfDay(milestoneRemindTimeMinutesOfDay)
    ) else offLabel

    var newMilestoneInput by remember { mutableStateOf("") }
    val leadTimePresets = remember { listOf(0, 1, 3, 7, 30) }
    var defaultReminderCustomDaysInput by rememberSaveable { mutableStateOf("") }
    var milestoneReminderCustomDaysInput by rememberSaveable { mutableStateOf("") }
    val remindHourOptions = remember { (0..23).toList() }
    val remindMinuteOptions = remember { (0..59).toList() }
    var showDefaultEventReminderTimePicker by rememberSaveable { mutableStateOf(false) }
    var showMilestoneReminderTimePicker by rememberSaveable { mutableStateOf(false) }

    var writableCalendars by remember { mutableStateOf<List<ScheduleSyncManager.CalendarOption>>(emptyList()) }
    var latestScheduleSyncEvent by remember { mutableStateOf<Event?>(null) }
    var syncStatusLoading by remember { mutableStateOf(false) }
    var scheduleSyncStatusLoaded by rememberSaveable { mutableStateOf(false) }
    var permissionDialog by remember { mutableStateOf<PermissionDialogSpec?>(null) }
    val calendarPermissions = remember {
        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    }

    fun hasCalendarPermission(): Boolean {
        return context.hasCalendarReadWritePermission()
    }

    val refreshScheduleSyncStatus: suspend () -> Unit = {
        syncStatusLoading = true
        try {
            latestScheduleSyncEvent = withContext(Dispatchers.IO) {
                app.repository.getLatestScheduleSyncEvent()
            }
            writableCalendars = if (hasCalendarPermission()) {
                withContext(Dispatchers.IO) {
                    ScheduleSyncManager.getWritableCalendars(context)
                }
            } else {
                emptyList()
            }
            scheduleSyncStatusLoaded = true
        } finally {
            syncStatusLoading = false
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        scope.launch {
            refreshScheduleSyncStatus()
        }
    }

    fun launchCalendarPermissionRequest() {
        context.markCalendarPermissionRequested()
        calendarPermissionLauncher.launch(calendarPermissions)
    }

    fun requestCalendarPermissionAccess() {
        when {
            hasCalendarPermission() -> scope.launch { refreshScheduleSyncStatus() }
            context.shouldShowCalendarPermissionRationaleCompat() -> {
                permissionDialog = PermissionDialogSpec(
                    title = resources.getString(R.string.permission_dialog_title_calendar),
                    message = resources.getString(R.string.calendar_permission_rationale_message),
                    confirmText = resources.getString(R.string.permission_dialog_button_continue),
                    dismissText = resources.getString(R.string.permission_dialog_button_not_now),
                    onConfirm = {
                        permissionDialog = null
                        launchCalendarPermissionRequest()
                    },
                    onDismiss = { permissionDialog = null }
                )
            }
            context.wasCalendarPermissionRequestedBefore() -> {
                permissionDialog = PermissionDialogSpec(
                    title = resources.getString(R.string.permission_dialog_title_calendar),
                    message = resources.getString(R.string.calendar_permission_settings_message),
                    confirmText = resources.getString(R.string.permission_dialog_button_open_settings),
                    dismissText = resources.getString(R.string.permission_dialog_button_not_now),
                    onConfirm = {
                        permissionDialog = null
                        context.openAppDetailsSettings()
                    },
                    onDismiss = { permissionDialog = null }
                )
            }
            else -> launchCalendarPermissionRequest()
        }
    }

    LaunchedEffect(writableCalendars, scheduleTargetCalendarId, scheduleSyncStatusLoaded) {
        if (!scheduleSyncStatusLoaded) return@LaunchedEffect
        if (!hasCalendarPermission()) return@LaunchedEffect
        val selected = scheduleTargetCalendarId
        if (selected != null && writableCalendars.none { it.id == selected }) {
            prefs.setScheduleTargetCalendarId(null)
        }
    }

    if (showDefaultEventReminderTimePicker) {
        var draftHour by remember(defaultEventRemindTimeMinutesOfDay) {
            mutableIntStateOf((defaultEventRemindTimeMinutesOfDay / 60).coerceIn(0, 23))
        }
        var draftMinute by remember(defaultEventRemindTimeMinutesOfDay) {
            mutableIntStateOf((defaultEventRemindTimeMinutesOfDay % 60).coerceIn(0, 59))
        }
        var isHourPickerScrolling by remember { mutableStateOf(false) }
        var isMinutePickerScrolling by remember { mutableStateOf(false) }

        SongWheelPickerDialog(
            title = stringResource(R.string.settings_default_event_remind_time_title),
            onDismissRequest = { showDefaultEventReminderTimePicker = false },
            confirmEnabled = !isHourPickerScrolling && !isMinutePickerScrolling,
            onConfirm = {
                val updatedMinutes = draftHour * 60 + draftMinute
                if (updatedMinutes != defaultEventRemindTimeMinutesOfDay) {
                    scope.launch {
                        prefs.setDefaultEventRemindTimeMinutesOfDay(updatedMinutes)
                    }
                }
                showDefaultEventReminderTimePicker = false
            }
        ) {
            SettingsReminderTimePickerWheels(
                hourOptions = remindHourOptions,
                minuteOptions = remindMinuteOptions,
                selectedHour = draftHour,
                selectedMinute = draftMinute,
                onHourSelected = { draftHour = it },
                onMinuteSelected = { draftMinute = it },
                onHourScrollStateChanged = { isHourPickerScrolling = it },
                onMinuteScrollStateChanged = { isMinutePickerScrolling = it }
            )
        }
    }

    if (showMilestoneReminderTimePicker) {
        var draftHour by remember(milestoneRemindTimeMinutesOfDay) {
            mutableIntStateOf((milestoneRemindTimeMinutesOfDay / 60).coerceIn(0, 23))
        }
        var draftMinute by remember(milestoneRemindTimeMinutesOfDay) {
            mutableIntStateOf((milestoneRemindTimeMinutesOfDay % 60).coerceIn(0, 59))
        }
        var isHourPickerScrolling by remember { mutableStateOf(false) }
        var isMinutePickerScrolling by remember { mutableStateOf(false) }

        SongWheelPickerDialog(
            title = stringResource(R.string.settings_milestone_remind_time_title),
            onDismissRequest = { showMilestoneReminderTimePicker = false },
            confirmEnabled = !isHourPickerScrolling && !isMinutePickerScrolling,
            onConfirm = {
                val updatedMinutes = draftHour * 60 + draftMinute
                if (updatedMinutes != milestoneRemindTimeMinutesOfDay) {
                    scope.launch {
                        prefs.setMilestoneRemindTimeMinutesOfDay(updatedMinutes)
                        RescheduleAllWorker.enqueue(context, "milestone_remind_time_changed")
                    }
                }
                showMilestoneReminderTimePicker = false
            }
        ) {
            SettingsReminderTimePickerWheels(
                hourOptions = remindHourOptions,
                minuteOptions = remindMinuteOptions,
                selectedHour = draftHour,
                selectedMinute = draftMinute,
                onHourSelected = { draftHour = it },
                onMinuteSelected = { draftMinute = it },
                onHourScrollStateChanged = { isHourPickerScrolling = it },
                onMinuteScrollStateChanged = { isMinutePickerScrolling = it }
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        permissionDialog?.let { dialog ->
            PermissionActionDialog(spec = dialog)
        }
        SettingsExpandableSection(
            title = stringResource(R.string.settings_section_default_reminder_title),
            summary = defaultReminderSummary,
            initiallyExpanded = true
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_default_event_remind_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SettingsSupportText(text = stringResource(R.string.settings_default_event_remind_summary))
            }
            ClassicalToggle(
                checked = defaultEventRemindEnabled,
                onCheckedChange = {
                    scope.launch {
                        prefs.setDefaultEventRemindEnabled(it)
                    }
                }
            )
        }
        if (defaultEventRemindEnabled) {
            val selectedDays = defaultEventRemindDaysBefore.coerceIn(0, 3650)

            Text(
                text = stringResource(R.string.settings_default_event_remind_days_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )
            ReminderLeadTimePresetRow(
                selectedDays = selectedDays,
                leadTimePresets = leadTimePresets,
                onSelected = { days ->
                    if (days != defaultEventRemindDaysBefore) {
                        scope.launch {
                            prefs.setDefaultEventRemindDaysBefore(days)
                        }
                    }
                    defaultReminderCustomDaysInput = ""
                }
            )
            OutlinedTextField(
                value = defaultReminderCustomDaysInput,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(4)
                    defaultReminderCustomDaysInput = filtered
                    filtered.toIntOrNull()?.coerceIn(0, 3650)?.let { days ->
                        if (days != defaultEventRemindDaysBefore) {
                            scope.launch {
                                prefs.setDefaultEventRemindDaysBefore(days)
                            }
                        }
                    }
                },
                label = { Text(stringResource(R.string.settings_reminder_custom_days_label)) },
                placeholder = { Text(stringResource(R.string.settings_reminder_custom_days_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            )

            SettingsValueRow(
                label = stringResource(R.string.settings_default_event_remind_time_title),
                value = formatMinutesOfDay(defaultEventRemindTimeMinutesOfDay),
                onClick = { showDefaultEventReminderTimePicker = true },
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        ExactReminderSettingRow()
        }

        SettingsExpandableSection(
            title = stringResource(R.string.settings_section_milestone_display_title),
            summary = stringResource(
                R.string.settings_section_milestone_display_summary,
                if (showMilestone) onLabel else offLabel,
                if (smartMilestonesEnabled) onLabel else offLabel
            )
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_show_milestone),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SettingsSupportText(text = stringResource(R.string.settings_show_milestone_summary))
            }
            ClassicalToggle(
                checked = showMilestone,
                onCheckedChange = {
                    scope.launch {
                        prefs.setShowMilestone(it)
                        WidgetUpdater.refreshCountdownWidgets(app)
                    }
                }
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_smart_milestones_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SettingsSupportText(text = stringResource(R.string.settings_smart_milestones_summary))
            }
            ClassicalToggle(
                checked = smartMilestonesEnabled,
                onCheckedChange = {
                    scope.launch {
                        prefs.setSmartMilestonesEnabled(it)
                        rescheduleMilestoneReminders(app)
                        WidgetUpdater.refreshCountdownWidgets(app)
                    }
                }
            )
        }
        }

        SettingsExpandableSection(
            title = stringResource(R.string.settings_section_milestone_reminder_title),
            summary = milestoneReminderSummary
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_milestone_remind_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SettingsSupportText(text = stringResource(R.string.settings_milestone_remind_summary))
            }
            ClassicalToggle(
                checked = milestoneRemindEnabled,
                onCheckedChange = {
                    scope.launch {
                        prefs.setMilestoneRemindEnabled(it)
                        RescheduleAllWorker.enqueue(context, "milestone_remind_toggle")
                    }
                }
            )
        }
        if (milestoneRemindEnabled) {
            val selectedDays = milestoneRemindDaysAhead.coerceIn(0, 3650)

            Text(
                text = stringResource(R.string.settings_milestone_remind_days_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )
            ReminderLeadTimePresetRow(
                selectedDays = selectedDays,
                leadTimePresets = leadTimePresets,
                onSelected = { days ->
                    if (days != milestoneRemindDaysAhead) {
                        scope.launch {
                            prefs.setMilestoneRemindDaysAhead(days)
                            RescheduleAllWorker.enqueue(context, "milestone_remind_days_changed")
                        }
                    }
                    milestoneReminderCustomDaysInput = ""
                }
            )
            OutlinedTextField(
                value = milestoneReminderCustomDaysInput,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(4)
                    milestoneReminderCustomDaysInput = filtered
                    filtered.toIntOrNull()?.coerceIn(0, 3650)?.let { days ->
                        if (days != milestoneRemindDaysAhead) {
                            scope.launch {
                                prefs.setMilestoneRemindDaysAhead(days)
                                RescheduleAllWorker.enqueue(context, "milestone_remind_days_changed")
                            }
                        }
                    }
                },
                label = { Text(stringResource(R.string.settings_reminder_custom_days_label)) },
                placeholder = { Text(stringResource(R.string.settings_reminder_custom_days_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            )

            SettingsValueRow(
                label = stringResource(R.string.settings_milestone_remind_time_title),
                value = formatMinutesOfDay(milestoneRemindTimeMinutesOfDay),
                onClick = { showMilestoneReminderTimePicker = true },
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        }

        SettingsExpandableSection(
            title = stringResource(R.string.settings_section_schedule_sync_title),
            summary = when {
                !hasCalendarPermission() -> stringResource(R.string.reminder_status_calendar_permission_needed)
                !scheduleSyncStatusLoaded -> stringResource(R.string.settings_schedule_sync_summary)
                writableCalendars.isEmpty() -> stringResource(R.string.settings_calendar_none_available)
                else -> writableCalendars.firstOrNull { it.id == scheduleTargetCalendarId }?.displayName
                    ?: stringResource(R.string.settings_schedule_calendar_auto)
            },
            onExpandedChange = { expanded ->
                if (expanded && !scheduleSyncStatusLoaded) {
                    scope.launch { refreshScheduleSyncStatus() }
                }
            }
        ) {

        Text(
            text = stringResource(R.string.settings_schedule_target_calendar_title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp)
        )
        val calendarPermissionGranted = hasCalendarPermission()
        val scheduleHealthEvent = latestScheduleSyncEvent ?: Event(
            id = 0,
            title = stringResource(R.string.settings_section_schedule_sync_title),
            date = System.currentTimeMillis(),
            category = CATEGORY_OTHER,
            remindEnabled = true,
            syncToScheduleEnabled = true
        )
        val scheduleHealthStatus = buildReminderStatus(
            event = scheduleHealthEvent.copy(remindEnabled = true, syncToScheduleEnabled = true),
            notificationsEnabled = context.canPostEventReminderNotifications(),
            calendarPermissionGranted = calendarPermissionGranted,
            hasWritableCalendar = writableCalendars.isNotEmpty()
        )
        SongReminderStatusStrip(
            status = scheduleHealthStatus,
            title = settingsReminderStatusTitle(context, scheduleHealthStatus),
            actionLabel = settingsReminderStatusActionLabel(
                context = context,
                action = scheduleHealthStatus.primaryAction
            ),
            onActionClick = settingsReminderStatusAction(
                context = context,
                action = scheduleHealthStatus.primaryAction,
                onRequestCalendarPermissionAccess = { requestCalendarPermissionAccess() },
                onRebuildScheduleSync = {
                    RescheduleAllWorker.enqueue(context, "manual_settings_reschedule_all")
                }
            ),
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
        )

        SettingsRadioGroup {
            SettingsRadioRow(
                label = stringResource(R.string.settings_schedule_calendar_auto),
                selected = scheduleTargetCalendarId == null,
                onClick = {
                        if (!calendarPermissionGranted) {
                            requestCalendarPermissionAccess()
                        } else {
                            scope.launch {
                                prefs.setScheduleTargetCalendarId(null)
                                RescheduleAllWorker.enqueue(context, "schedule_target_calendar_changed")
                            }
                        }
                    }
            )

            if (!calendarPermissionGranted) {
                Text(
                    text = stringResource(R.string.calendar_permission_required_for_sync),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                OutlinedButton(
                    onClick = { requestCalendarPermissionAccess() },
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Text(stringResource(R.string.settings_schedule_request_calendar_permission))
                }
            } else if (writableCalendars.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_schedule_calendar_no_writable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                writableCalendars.forEach { calendar ->
                    SettingsRadioRow(
                        label = calendar.label,
                        selected = scheduleTargetCalendarId == calendar.id,
                        onClick = {
                                if (!calendarPermissionGranted) {
                                    requestCalendarPermissionAccess()
                                } else {
                                    scope.launch {
                                        prefs.setScheduleTargetCalendarId(calendar.id)
                                        RescheduleAllWorker.enqueue(context, "schedule_target_calendar_changed")
                                    }
                                }
                            }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_schedule_rrule_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SettingsSupportText(text = stringResource(R.string.settings_schedule_rrule_summary))
            }
            ClassicalToggle(
                checked = scheduleUseRRuleSync,
                onCheckedChange = { enabled ->
                    scope.launch {
                        prefs.setScheduleUseRRuleSync(enabled)
                        RescheduleAllWorker.enqueue(context, "schedule_rrule_changed")
                    }
                }
            )
        }

        Text(
            text = stringResource(R.string.settings_schedule_status_title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp)
        )

        val lastSyncText = latestScheduleSyncEvent?.lastScheduleSyncAt?.let {
            formatScheduleSyncTime(it)
        } ?: stringResource(R.string.settings_schedule_status_never)
        Text(
            text = stringResource(R.string.settings_schedule_status_last_sync, lastSyncText),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        val targetCalendarText = latestScheduleSyncEvent?.targetCalendarId?.let { calendarId ->
            writableCalendars.firstOrNull { it.id == calendarId }?.label ?: calendarId.toString()
        } ?: stringResource(R.string.settings_schedule_calendar_auto)
        Text(
            text = stringResource(R.string.settings_schedule_status_calendar_format, targetCalendarText),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
        val lastSyncError = latestScheduleSyncEvent?.lastScheduleSyncError
        Text(
            text = if (lastSyncError.isNullOrBlank()) {
                stringResource(R.string.settings_schedule_status_ok)
            } else {
                stringResource(R.string.settings_schedule_status_error_format, lastSyncError)
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (lastSyncError.isNullOrBlank()) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
            modifier = Modifier.padding(top = 2.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { RescheduleAllWorker.enqueue(context, "manual_settings_reschedule_all") },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_schedule_rebuild_now))
            }
            OutlinedButton(
                onClick = { scope.launch { refreshScheduleSyncStatus() } },
                enabled = !syncStatusLoading,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_schedule_refresh_status))
            }
        }
        }

        SettingsExpandableSection(
            title = stringResource(R.string.settings_section_custom_milestones_title),
            summary = stringResource(R.string.settings_section_custom_milestones_summary, customMilestones.size)
        ) {
        Text(
            text = stringResource(R.string.settings_custom_milestones_title),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newMilestoneInput,
                onValueChange = { newMilestoneInput = it.filter { c -> c.isDigit() } },
                placeholder = { Text(stringResource(R.string.settings_custom_milestones_add_hint)) },
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    val v = newMilestoneInput.trim().toLongOrNull()
                    if (v != null && v > 0) {
                        scope.launch {
                            prefs.setCustomMilestones(customMilestones + v)
                            newMilestoneInput = ""
                            RescheduleAllWorker.enqueue(context, "custom_milestones_changed")
                        }
                    }
                }
            ) {
                Text(stringResource(R.string.settings_custom_milestones_add))
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            customMilestones.forEach { days ->
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(SongDesignTokens.StandardRadius.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "$days",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = {
                            scope.launch {
                                prefs.setCustomMilestones(customMilestones.filter { it != days })
                                RescheduleAllWorker.enqueue(context, "custom_milestones_changed")
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        SongLineIcon(
                            kind = SongLineIconKind.Delete,
                            contentDescription = stringResource(R.string.cd_delete_custom_milestone, days),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 16.dp
                        )
                    }
                }
            }
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    prefs.setCustomMilestones(DEFAULT_MILESTONE_DAYS)
                    RescheduleAllWorker.enqueue(context, "custom_milestones_reset")
                }
            },
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text(stringResource(R.string.settings_custom_milestones_restore))
        }
        }
    }
}

private fun formatMinutesOfDay(minutesOfDay: Int): String {
    val safe = sanitizeReminderTimeMinutesOfDay(minutesOfDay)
    val hour = safe / 60
    val minute = safe % 60
    return String.format(Locale.US, "%02d:%02d", hour, minute)
}

private fun formatScheduleSyncTime(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}

private fun settingsReminderStatusTitle(
    context: Context,
    status: ReminderStatusSummary
): String {
    val resId = when (status.messageKey) {
        "reminder_status_off" -> R.string.reminder_status_off
        "reminder_status_notification_permission_needed" -> R.string.reminder_status_notification_permission_needed
        "reminder_status_calendar_permission_needed" -> R.string.reminder_status_calendar_permission_needed
        "reminder_status_no_writable_calendar" -> R.string.reminder_status_no_writable_calendar
        "reminder_status_schedule_sync_failed" -> R.string.reminder_status_schedule_sync_failed
        "reminder_status_app_and_schedule_ready" -> R.string.reminder_status_app_and_schedule_ready
        "reminder_status_schedule_ready" -> R.string.reminder_status_schedule_ready
        "reminder_status_app_ready" -> R.string.reminder_status_app_ready
        else -> R.string.reminder_status_schedule_pending
    }
    return context.getString(resId)
}

private fun settingsReminderStatusActionLabel(
    context: Context,
    action: ReminderStatusAction
): String? {
    val resId = when (action) {
        ReminderStatusAction.OpenNotificationSettings,
        ReminderStatusAction.OpenCalendarSettings -> R.string.reminder_status_action_open_settings
        ReminderStatusAction.RebuildScheduleSync -> R.string.settings_schedule_rebuild_now
        ReminderStatusAction.None,
        ReminderStatusAction.EnableReminder,
        ReminderStatusAction.DisableScheduleSync -> return null
    }
    return context.getString(resId)
}

private fun settingsReminderStatusAction(
    context: Context,
    action: ReminderStatusAction,
    onRequestCalendarPermissionAccess: () -> Unit,
    onRebuildScheduleSync: () -> Unit
): (() -> Unit)? {
    return when (action) {
        ReminderStatusAction.OpenNotificationSettings -> {
            { context.openAppNotificationSettings() }
        }
        ReminderStatusAction.OpenCalendarSettings -> onRequestCalendarPermissionAccess
        ReminderStatusAction.RebuildScheduleSync -> onRebuildScheduleSync
        ReminderStatusAction.None,
        ReminderStatusAction.EnableReminder,
        ReminderStatusAction.DisableScheduleSync -> null
    }
}


private fun parseReminderTimeInput(input: String): Int? {
    val raw = input.trim()
    if (raw.isBlank()) return null

    val parsed = if (raw.contains(":")) {
        val parts = raw.split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        hour to minute
    } else {
        val digits = raw.filter { it.isDigit() }
        when (digits.length) {
            1, 2 -> (digits.toIntOrNull() ?: return null) to 0
            3 -> {
                val hour = digits.substring(0, 1).toIntOrNull() ?: return null
                val minute = digits.substring(1, 3).toIntOrNull() ?: return null
                hour to minute
            }
            4 -> {
                val hour = digits.substring(0, 2).toIntOrNull() ?: return null
                val minute = digits.substring(2, 4).toIntOrNull() ?: return null
                hour to minute
            }
            else -> return null
        }
    }

    val (hour, minute) = parsed
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}



@Composable
private fun reminderLeadLabel(days: Int): String =
    if (days == 0) stringResource(R.string.remind_same_day)
    else pluralStringResource(R.plurals.remind_days_before_format, days, days)

@Composable
private fun ReminderLeadTimePresetRow(
    selectedDays: Int,
    leadTimePresets: List<Int>,
    onSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadTimePresets.forEach { days ->
            val label = if (days == 0) {
                stringResource(R.string.remind_same_day)
            } else {
                pluralStringResource(R.plurals.remind_days_before_format, days, days)
            }
            SongFilterChip(
                selected = selectedDays == days,
                onClick = { onSelected(days) },
                label = label
            )
        }
    }
}
