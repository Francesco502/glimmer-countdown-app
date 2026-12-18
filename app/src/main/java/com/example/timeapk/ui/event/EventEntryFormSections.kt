package com.example.timeapk.ui.event

import android.Manifest
import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.example.timeapk.permissions.areAppNotificationsEnabledCompat
import com.example.timeapk.permissions.canPostAppNotifications
import com.example.timeapk.permissions.didGrantCalendarPermissionAfterRequest
import com.example.timeapk.permissions.didGrantNotificationPermissionAfterRequest
import com.example.timeapk.permissions.hasCalendarReadWritePermission
import com.example.timeapk.permissions.hasNotificationRuntimePermission
import com.example.timeapk.permissions.markCalendarPermissionRequested
import com.example.timeapk.permissions.markNotificationPermissionRequested
import com.example.timeapk.permissions.notificationRuntimePermissionName
import com.example.timeapk.permissions.openAppDetailsSettings
import com.example.timeapk.permissions.openAppNotificationSettings
import com.example.timeapk.permissions.shouldShowCalendarPermissionRationaleCompat
import com.example.timeapk.permissions.shouldShowNotificationPermissionRationaleCompat
import com.example.timeapk.permissions.wasCalendarPermissionRequestedBefore
import com.example.timeapk.permissions.wasNotificationPermissionRequestedBefore
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.CATEGORY_OTHER
import com.example.timeapk.data.REPEAT_DAILY
import com.example.timeapk.data.REPEAT_HALF_YEARLY
import com.example.timeapk.data.REPEAT_MONTHLY
import com.example.timeapk.data.MAX_REMINDER_LEADS
import androidx.compose.ui.semantics.Role
import com.example.timeapk.data.normalizeReminderLeadDays
import com.example.timeapk.data.REPEAT_NONE
import com.example.timeapk.data.REPEAT_WEEKLY
import com.example.timeapk.data.REPEAT_YEARLY
import com.example.timeapk.data.sanitizeReminderTimeMinutesOfDay
import com.example.timeapk.ui.components.PermissionActionDialog
import com.example.timeapk.ui.components.PermissionDialogSpec
import com.example.timeapk.ui.components.SongDateBottomSheetPicker
import com.example.timeapk.ui.components.SongDialogButton
import com.example.timeapk.ui.components.SongFormDialog
import com.example.timeapk.ui.components.SongWheelPickerDialog
import com.example.timeapk.ui.components.SnapWheelPicker
import com.example.timeapk.ui.common.CategoryColorChoices
import com.example.timeapk.ui.common.EventImageStore
import com.example.timeapk.ui.common.categoryOptions
import com.example.timeapk.ui.common.rememberEventImage
import com.example.timeapk.ui.common.rememberSongHaptics
import com.example.timeapk.data.CATEGORY_NAME_MAX_LENGTH
import com.example.timeapk.data.normalizeCategoryName
import androidx.activity.result.PickVisualMediaRequest
import kotlinx.coroutines.launch
import com.example.timeapk.ui.settings.SettingsSwitchRow
import com.example.timeapk.ui.theme.AnimationSpecs
import com.example.timeapk.ui.theme.SongColorSwatch
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongFilterChip
import com.example.timeapk.ui.theme.SongHexColorField
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.theme.SongPaperTextureOverlay
import com.example.timeapk.ui.utils.eventDateToLocalDate
import androidx.compose.ui.res.pluralStringResource
import com.example.timeapk.ui.utils.getDisplayDateFormatter
import com.example.timeapk.ui.utils.formatLunarDateString
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventInputForm(
    eventDetails: EventDetails,
    onValueChange: (EventDetails) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = rememberSongHaptics()
    val latestEventDetails by rememberUpdatedState(eventDetails)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val calendarPermissions = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    var pendingReminderEnableAfterPermission by remember { mutableStateOf(false) }
    var pendingScheduleEnableAfterPermission by remember { mutableStateOf(false) }
    var permissionDialog by remember { mutableStateOf<PermissionDialogSpec?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!pendingReminderEnableAfterPermission) {
            return@rememberLauncherForActivityResult
        }
        pendingReminderEnableAfterPermission = false
        if (context.didGrantNotificationPermissionAfterRequest(granted)) {
            latestOnValueChange(latestEventDetails.copy(remindEnabled = true))
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grantResults ->
        val granted = context.didGrantCalendarPermissionAfterRequest(grantResults)
        if (pendingScheduleEnableAfterPermission && granted) {
            latestOnValueChange(latestEventDetails.copy(syncToScheduleEnabled = true))
        }
        pendingScheduleEnableAfterPermission = false
    }
    val dateFormatMode by (context.applicationContext as TimeApplication).userPrefs.dateFormatModeFlow.collectAsStateWithLifecycle(initialValue = 0)
    val dateFormatter = remember(dateFormatMode) { getDisplayDateFormatter(dateFormatMode) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        SongDateBottomSheetPicker(
            initialDateMillis = eventDetails.date,
            initialIsLunar = eventDetails.isLunar,
            title = stringResource(R.string.field_date),
            onDismissRequest = { showDatePicker = false },
            onConfirm = { millis, isLunar ->
                onValueChange(
                    eventDetails.copy(
                        date = millis,
                        isLunar = isLunar,
                        repeatType = sanitizeRepeatTypeForLunar(isLunar, eventDetails.repeatType)
                    )
                )
            }
        )
    }
    permissionDialog?.let { dialog ->
        PermissionActionDialog(spec = dialog)
    }

    fun showTogglePermissionDialog(
        titleRes: Int,
        messageRes: Int,
        confirmRes: Int,
        onConfirm: () -> Unit
    ) {
        permissionDialog = PermissionDialogSpec(
            title = resources.getString(titleRes),
            message = resources.getString(messageRes),
            confirmText = resources.getString(confirmRes),
            dismissText = resources.getString(R.string.permission_dialog_button_not_now),
            onConfirm = {
                permissionDialog = null
                onConfirm()
            },
            onDismiss = { permissionDialog = null }
        )
    }

    fun launchNotificationPermissionRequest() {
        pendingReminderEnableAfterPermission = true
        context.markNotificationPermissionRequested()
        notificationPermissionLauncher.launch(notificationRuntimePermissionName())
    }

    fun launchCalendarPermissionRequest() {
        pendingScheduleEnableAfterPermission = true
        context.markCalendarPermissionRequested()
        calendarPermissionLauncher.launch(calendarPermissions)
    }

    fun requestNotificationAccessForToggle() {
        when {
            context.canPostAppNotifications() -> latestOnValueChange(latestEventDetails.copy(remindEnabled = true))
            context.hasNotificationRuntimePermission() &&
                !context.areAppNotificationsEnabledCompat() -> showTogglePermissionDialog(
                titleRes = R.string.permission_dialog_title_notifications,
                messageRes = R.string.notification_permission_settings_message,
                confirmRes = R.string.permission_dialog_button_open_settings,
                onConfirm = { context.openAppNotificationSettings() }
            )
            context.shouldShowNotificationPermissionRationaleCompat() -> showTogglePermissionDialog(
                titleRes = R.string.permission_dialog_title_notifications,
                messageRes = R.string.notification_permission_rationale_message,
                confirmRes = R.string.permission_dialog_button_continue,
                onConfirm = ::launchNotificationPermissionRequest
            )
            context.wasNotificationPermissionRequestedBefore() -> showTogglePermissionDialog(
                titleRes = R.string.permission_dialog_title_notifications,
                messageRes = R.string.notification_permission_settings_message,
                confirmRes = R.string.permission_dialog_button_open_settings,
                onConfirm = { context.openAppNotificationSettings() }
            )
            else -> launchNotificationPermissionRequest()
        }
    }

    fun requestCalendarAccessForToggle() {
        when {
            context.hasCalendarReadWritePermission() -> {
                latestOnValueChange(latestEventDetails.copy(syncToScheduleEnabled = true))
            }
            context.shouldShowCalendarPermissionRationaleCompat() -> showTogglePermissionDialog(
                titleRes = R.string.permission_dialog_title_calendar,
                messageRes = R.string.calendar_permission_rationale_message,
                confirmRes = R.string.permission_dialog_button_continue,
                onConfirm = ::launchCalendarPermissionRequest
            )
            context.wasCalendarPermissionRequestedBefore() -> showTogglePermissionDialog(
                titleRes = R.string.permission_dialog_title_calendar,
                messageRes = R.string.calendar_permission_settings_message,
                confirmRes = R.string.permission_dialog_button_open_settings,
                onConfirm = { context.openAppDetailsSettings() }
            )
            else -> launchCalendarPermissionRequest()
        }
    }

    var showCustomColorDialog by remember { mutableStateOf(false) }

    if (showCustomColorDialog) {
        SongColorSpectrumDialog(
            initialColor = eventDetails.colorHex,
            onColorSelected = {
                onValueChange(eventDetails.copy(colorHex = it))
                showCustomColorDialog = false
            },
            onDismiss = { showCustomColorDialog = false }
        )
    }

    val titleTouched = remember { mutableStateOf(false) }
    val showTitleError = titleTouched.value && eventDetails.title.isBlank()
    val reminderDayOptions = remember { (0..3650).toList() }
    val reminderDayPresets = remember { listOf(0, 1, 7, 30) }
    val reminderQuickDayPresets = remember { listOf(0, 1, 3, 7) }
    val primaryRepeatTypes = remember { setOf(REPEAT_NONE, REPEAT_YEARLY, REPEAT_MONTHLY) }
    val reminderHourPresets = remember { listOf(0, 7, 10, 12, 18) }
    val reminderHourOptions = remember { (0..23).toList() }
    val reminderMinuteOptions = remember { (0..59).toList() }
    val selectedRemindDays = eventDetails.selectedReminderLeadDays()
    fun toggleRemindDay(days: Int) {
        val updated = if (days in selectedRemindDays) {
            if (selectedRemindDays.size == 1) return
            selectedRemindDays - days
        } else {
            if (selectedRemindDays.size >= MAX_REMINDER_LEADS) return
            selectedRemindDays + days
        }
        val normalized = normalizeReminderLeadDays(updated)
        onValueChange(eventDetails.copy(remindDaysBefore = normalized.first(), remindLeadDays = normalized.joinToString(",")))
    }
    val selectedRemindHour = (eventDetails.reminderTimeMinutesOfDay / 60).coerceIn(0, 23)
    val selectedRemindMinute = (eventDetails.reminderTimeMinutesOfDay % 60).coerceIn(0, 59)
    fun remindDaysLabel(days: Int): String = formatRemindDaysBefore(days, context)
    val repeatOptions = supportedRepeatTypes(eventDetails.isLunar).map { repeatType ->
        repeatType to when (repeatType) {
            REPEAT_NONE -> stringResource(R.string.repeat_none)
            REPEAT_YEARLY -> stringResource(R.string.repeat_yearly)
            REPEAT_HALF_YEARLY -> stringResource(R.string.repeat_half_yearly)
            REPEAT_MONTHLY -> stringResource(R.string.repeat_monthly)
            REPEAT_WEEKLY -> stringResource(R.string.repeat_weekly)
            REPEAT_DAILY -> stringResource(R.string.repeat_daily)
            else -> repeatType
        }
    }
    var showCustomRepeatPicker by remember { mutableStateOf(false) }
    var showCustomRemindDaysPicker by remember { mutableStateOf(false) }
    var showCustomRemindTimePicker by remember { mutableStateOf(false) }
    val availableCategories = categoryOptions()
    val currentCategory = eventDetails.category.takeIf { id -> availableCategories.any { it.id == id } }
        ?: CATEGORY_OTHER
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val app = context.applicationContext as TimeApplication
    var imageLoading by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf(false) }
    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        imageLoading = true
        imageError = false
        scope.launch {
            val name = EventImageStore.importFromUri(context, uri)
            imageLoading = false
            if (name != null) {
                onValueChange(latestEventDetails.copy(imagePath = name))
            } else {
                imageError = true
            }
        }
    }

    if (showNewCategoryDialog) {
        NewCategoryDialog(
            onDismiss = { showNewCategoryDialog = false },
            onCreate = { name, colorHex ->
                scope.launch {
                    val created = app.categoryRepository.add(name, colorHex)
                    showNewCategoryDialog = false
                    if (created != null) {
                        onValueChange(latestEventDetails.copy(category = created.id))
                    }
                }
            }
        )
    }

    if (showCustomRepeatPicker) {
        var draftRepeat by remember(eventDetails.repeatType) {
            mutableStateOf(
                repeatOptions.firstOrNull { it.first == eventDetails.repeatType }?.first ?: REPEAT_NONE
            )
        }
        var isRepeatPickerScrolling by remember { mutableStateOf(false) }
        SongWheelPickerDialog(
            onDismissRequest = { showCustomRepeatPicker = false },
            title = stringResource(R.string.field_repeat),
            confirmEnabled = !isRepeatPickerScrolling,
            onConfirm = {
                onValueChange(eventDetails.copy(repeatType = draftRepeat))
                showCustomRepeatPicker = false
            }
        ) {
            SnapWheelPicker(
                items = repeatOptions.map { it.first },
                selectedItem = draftRepeat,
                onItemSelected = { draftRepeat = it },
                accessibilityLabel = stringResource(R.string.field_repeat),
                onScrollStateChanged = { isRepeatPickerScrolling = it },
                modifier = Modifier.fillMaxWidth(),
                itemLabel = { value ->
                    repeatOptions.firstOrNull { it.first == value }?.second ?: value
                }
            )
        }
    }

    if (showCustomRemindDaysPicker) {
        var draftDays by remember {
            mutableIntStateOf(14)
        }
        var isDaysPickerScrolling by remember { mutableStateOf(false) }
        SongWheelPickerDialog(
            onDismissRequest = { showCustomRemindDaysPicker = false },
            title = stringResource(R.string.custom_remind_days_label),
            confirmEnabled = !isDaysPickerScrolling && draftDays !in selectedRemindDays &&
                selectedRemindDays.size < MAX_REMINDER_LEADS,
            onConfirm = {
                toggleRemindDay(draftDays)
                showCustomRemindDaysPicker = false
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ReminderPresetChipRow(
                    items = reminderDayPresets,
                    isSelected = { days -> days == draftDays },
                    onSelected = { days -> draftDays = days },
                    itemLabel = { days -> remindDaysLabel(days) }
                )
                SnapWheelPicker(
                    items = reminderDayOptions,
                    selectedItem = draftDays,
                    onItemSelected = { draftDays = it },
                    accessibilityLabel = stringResource(R.string.custom_remind_days_label),
                    onScrollStateChanged = { isDaysPickerScrolling = it },
                    modifier = Modifier.fillMaxWidth(),
                    itemLabel = { days -> remindDaysLabel(days) }
                )
            }
        }
    }

    if (showCustomRemindTimePicker) {
        var draftHour by remember(eventDetails.reminderTimeMinutesOfDay) {
            mutableIntStateOf(selectedRemindHour)
        }
        var draftMinute by remember(eventDetails.reminderTimeMinutesOfDay) {
            mutableIntStateOf(selectedRemindMinute)
        }
        var isHourPickerScrolling by remember { mutableStateOf(false) }
        var isMinutePickerScrolling by remember { mutableStateOf(false) }
        SongWheelPickerDialog(
            onDismissRequest = { showCustomRemindTimePicker = false },
            title = stringResource(R.string.custom_reminder_time_label),
            confirmEnabled = !isHourPickerScrolling && !isMinutePickerScrolling,
            onConfirm = {
                onValueChange(
                    eventDetails.copy(reminderTimeMinutesOfDay = draftHour * 60 + draftMinute)
                )
                showCustomRemindTimePicker = false
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ReminderPresetChipRow(
                    items = reminderHourPresets,
                    isSelected = { hour -> hour == draftHour && draftMinute == 0 },
                    onSelected = { hour ->
                        draftHour = hour
                        draftMinute = 0
                    },
                    itemLabel = { hour -> stringResource(R.string.reminder_hour_preset_format, hour) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SnapWheelPicker(
                        items = reminderHourOptions,
                        selectedItem = draftHour,
                        onItemSelected = { draftHour = it },
                        accessibilityLabel = stringResource(R.string.reminder_time_hour),
                        onScrollStateChanged = { isHourPickerScrolling = it },
                        modifier = Modifier.weight(1f),
                        itemLabel = { value -> String.format(Locale.US, "%02d", value) }
                    )
                    SnapWheelPicker(
                        items = reminderMinuteOptions,
                        selectedItem = draftMinute,
                        onItemSelected = { draftMinute = it },
                        accessibilityLabel = stringResource(R.string.reminder_time_minute),
                        onScrollStateChanged = { isMinutePickerScrolling = it },
                        modifier = Modifier.weight(1f),
                        itemLabel = { value -> String.format(Locale.US, "%02d", value) }
                    )
                }
            }
        }
    }

    val baseDate = eventDateToLocalDate(eventDetails.date)
    val solarDate = baseDate.format(dateFormatter)
    val lunarDate = formatLunarDateString(baseDate, context)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SongInkSection(
            title = stringResource(R.string.event_entry_section_content)
        ) {
            SongInkTextField(
                value = eventDetails.title,
                onValueChange = {
                    titleTouched.value = true
                    onValueChange(eventDetails.copy(title = it))
                },
                label = stringResource(R.string.field_title),
                singleLine = true,
                requestInitialFocus = eventDetails.id == 0 && eventDetails.title.isBlank(),
                isError = showTitleError,
                errorText = stringResource(R.string.field_title_required)
            )
            // Date follows the title directly so it stays visible above the keyboard.
            SongInkChoiceRow(
                label = stringResource(R.string.field_date),
                value = if (eventDetails.isLunar) lunarDate else solarDate,
                secondaryValue = if (eventDetails.isLunar) solarDate else lunarDate,
                onClick = { showDatePicker = true }
            )
            SongInkChoiceRow(
                label = stringResource(R.string.field_category),
                value = availableCategories.firstOrNull { it.id == currentCategory }?.label.orEmpty()
            ) {
                availableCategories.forEach { option ->
                    SongFilterChip(
                        selected = currentCategory == option.id,
                        onClick = { onValueChange(applyTemplateForCategory(eventDetails, option.id)) },
                        label = option.label
                    )
                }
                SongFilterChip(
                    selected = false,
                    onClick = { showNewCategoryDialog = true },
                    label = stringResource(R.string.category_add_new),
                    selectionRole = null
                )
            }
        }

        SongInkSection(
            title = stringResource(R.string.event_entry_section_reminder)
        ) {
            SongInkChoiceRow(
                label = stringResource(R.string.field_repeat),
                value = repeatOptions.firstOrNull { it.first == eventDetails.repeatType }?.second ?: eventDetails.repeatType
            ) {
                // Common choices stay one tap away; the rest live behind "more".
                repeatOptions.filter { it.first in primaryRepeatTypes }.forEach { (value, label) ->
                    SongFilterChip(
                        selected = eventDetails.repeatType == value,
                        onClick = { onValueChange(eventDetails.copy(repeatType = value)) },
                        label = label
                    )
                }
                if (repeatOptions.any { it.first !in primaryRepeatTypes }) {
                    val customRepeatActive = repeatOptions.filter { it.first in primaryRepeatTypes }
                        .none { it.first == eventDetails.repeatType }
                    SongFilterChip(
                        selected = customRepeatActive,
                        onClick = { showCustomRepeatPicker = true },
                        label = stringResource(R.string.repeat_more),
                        selectionRole = null
                    )
                }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.field_remind),
                checked = eventDetails.remindEnabled,
                onCheckedChange = { enabled ->
                    haptics.toggle(enabled)
                    if (enabled) {
                        requestNotificationAccessForToggle()
                    } else {
                        onValueChange(eventDetails.copy(remindEnabled = false))
                    }
                }
            )

            if (eventDetails.remindEnabled || eventDetails.syncToScheduleEnabled) {
                SongInkChoiceRow(
                    label = stringResource(R.string.custom_remind_days_label),
                    value = pluralStringResource(
                        R.plurals.reminder_lead_selection_count,
                        selectedRemindDays.size,
                        selectedRemindDays.size,
                        MAX_REMINDER_LEADS
                    )
                ) {
                    (reminderQuickDayPresets + selectedRemindDays).distinct().sorted().forEach { days ->
                        val canToggle = if (days in selectedRemindDays) selectedRemindDays.size > 1
                        else selectedRemindDays.size < MAX_REMINDER_LEADS
                        SongFilterChip(
                            selected = days in selectedRemindDays,
                            enabled = canToggle,
                            onClick = { toggleRemindDay(days) },
                            label = remindDaysLabel(days),
                            selectionRole = Role.Checkbox
                        )
                    }
                    SongFilterChip(
                        selected = false,
                        enabled = selectedRemindDays.size < MAX_REMINDER_LEADS,
                        onClick = { showCustomRemindDaysPicker = true },
                        label = stringResource(R.string.repeat_more),
                        selectionRole = null
                    )
                }
                SongInkChoiceRow(
                    label = stringResource(R.string.custom_reminder_time_label),
                    value = formatMinutesOfDay(eventDetails.reminderTimeMinutesOfDay),
                    onClick = { showCustomRemindTimePicker = true }
                )
            }
        }

        val isEditingExisting = eventDetails.id != 0
        val hasOptionalCustomizations = eventDetails.colorHex != null ||
            eventDetails.imagePath != null ||
            eventDetails.syncToScheduleEnabled ||
            eventDetails.note.isNotBlank()
        var moreOptionsExpanded by rememberSaveable(eventDetails.id) {
            mutableStateOf(isEditingExisting && hasOptionalCustomizations)
        }
        LaunchedEffect(isEditingExisting, hasOptionalCustomizations) {
            if (isEditingExisting && hasOptionalCustomizations) {
                moreOptionsExpanded = true
            }
        }

        SongInkExpandableSection(
            title = stringResource(R.string.event_entry_more_options),
            summary = stringResource(R.string.event_entry_more_options_summary),
            expanded = moreOptionsExpanded,
            onToggle = {
                haptics.tick()
                moreOptionsExpanded = !moreOptionsExpanded
            }
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.sync_to_schedule),
                checked = eventDetails.syncToScheduleEnabled,
                onCheckedChange = { enabled ->
                    haptics.toggle(enabled)
                    if (enabled) {
                        requestCalendarAccessForToggle()
                    } else {
                        onValueChange(eventDetails.copy(syncToScheduleEnabled = false))
                    }
                }
            )
            HorizontalDivider(
                thickness = SongDesignTokens.BorderWidth.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.10f)
            )
            Text(
                stringResource(R.string.event_theme_color_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                songNamedColors.forEach { namedColor ->
                    val hex = namedColor.hex
                    val color = try { Color(hex.toColorInt()) } catch (_: Exception) { Color.Gray }
                    val selected = eventDetails.colorHex?.uppercase() == hex.uppercase()
                    SongColorSwatch(
                        color = color,
                        selected = selected,
                        onClick = { onValueChange(eventDetails.copy(colorHex = hex)) },
                        contentDescription = stringResource(
                            R.string.cd_event_color_option,
                            songColorDisplayName(namedColor.nameKey)
                        )
                    )
                }

                val noColorSelected = eventDetails.colorHex == null
                SongColorSwatch(
                    color = MaterialTheme.colorScheme.surface,
                    selected = noColorSelected,
                    onClick = { onValueChange(eventDetails.copy(colorHex = null)) },
                    contentDescription = stringResource(R.string.cd_no_event_color)
                )
            }
            val isCustomSelected = eventDetails.colorHex != null && !songNamedColors.any { it.hex.equals(eventDetails.colorHex, ignoreCase = true) }
            if (isCustomSelected) {
                Text(
                    text = stringResource(R.string.event_entry_custom_color_active, eventDetails.colorHex.orEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = { showCustomColorDialog = true },
                modifier = Modifier.align(Alignment.Start)
            ) {
                SongLineIcon(
                    kind = SongLineIconKind.Palette,
                    contentDescription = null,
                    size = 16.dp,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.custom_colors_title))
            }
            EventImagePickerRow(
                imagePath = eventDetails.imagePath,
                loading = imageLoading,
                failed = imageError,
                onPick = {
                    pickImageLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemove = {
                    imageError = false
                    onValueChange(eventDetails.copy(imagePath = null))
                }
            )
            HorizontalDivider(
                thickness = SongDesignTokens.BorderWidth.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.10f)
            )
            SongInkTextField(
                value = eventDetails.note,
                onValueChange = { onValueChange(eventDetails.copy(note = it)) },
                label = stringResource(R.string.field_note),
                minLines = 2,
                maxLines = 4
            )
        }
    }
}

@Composable
private fun EventImagePickerRow(
    imagePath: String?,
    loading: Boolean,
    failed: Boolean,
    onPick: () -> Unit,
    onRemove: () -> Unit
) {
    val thumbnail = rememberEventImage(imagePath, 256)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.event_entry_image_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (thumbnail != null) {
                androidx.compose.foundation.Image(
                    bitmap = thumbnail,
                    contentDescription = stringResource(R.string.event_entry_image_label),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(SongDesignTokens.RadiusSm.dp))
                        .border(
                            SongDesignTokens.BorderWidth.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong),
                            RoundedCornerShape(SongDesignTokens.RadiusSm.dp)
                        )
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 1.6.dp)
                Spacer(modifier = Modifier.width(12.dp))
            }
            TextButton(onClick = onPick, enabled = !loading) {
                Text(
                    stringResource(
                        if (imagePath == null) R.string.event_entry_image_add else R.string.event_entry_image_replace
                    )
                )
            }
            if (imagePath != null) {
                TextButton(onClick = onRemove, enabled = !loading) {
                    Text(stringResource(R.string.event_entry_image_remove))
                }
            }
        }
        if (failed) {
            Text(
                text = stringResource(R.string.event_entry_image_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewCategoryDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, colorHex: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var colorHex by remember { mutableStateOf(CategoryColorChoices.first()) }
    val normalized = normalizeCategoryName(name)
    SongFormDialog(
        title = stringResource(R.string.category_add_new),
        onDismissRequest = onDismiss,
        content = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(CATEGORY_NAME_MAX_LENGTH) },
                label = { Text(stringResource(R.string.category_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CategoryColorChoices.forEach { hex ->
                    SongColorSwatch(
                        color = Color(hex.toColorInt()),
                        selected = colorHex == hex,
                        size = 28.dp,
                        onClick = { colorHex = hex },
                        contentDescription = stringResource(
                            R.string.cd_event_color_option,
                            com.example.timeapk.ui.theme.songColorNameForHex(hex)
                        )
                    )
                }
            }
        },
        buttons = {
            SongDialogButton(text = stringResource(R.string.date_picker_cancel), onClick = onDismiss)
            Spacer(modifier = Modifier.width(4.dp))
            SongDialogButton(
                text = stringResource(R.string.category_create),
                enabled = normalized.isNotEmpty(),
                onClick = { onCreate(normalized, colorHex) }
            )
        }
    )
}

@Composable
private fun <T> ReminderPresetChipRow(
    items: List<T>,
    isSelected: (T) -> Boolean,
    onSelected: (T) -> Unit,
    itemLabel: @Composable (T) -> String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            SongFilterChip(
                selected = isSelected(item),
                onClick = { onSelected(item) },
                label = itemLabel(item)
            )
        }
    }
}

private fun formatRemindDaysBefore(days: Int, context: Context): String {
    val safeDays = days.coerceIn(0, 3650)
    return if (safeDays == 0) {
        context.getString(R.string.remind_same_day)
    } else if (safeDays == 1) {
        context.getString(R.string.remind_one_day_before)
    } else {
        context.resources.getQuantityString(
            R.plurals.remind_days_before_format,
            safeDays,
            safeDays
        )
    }
}

private fun formatMinutesOfDay(minutesOfDay: Int): String {
    val safe = sanitizeReminderTimeMinutesOfDay(minutesOfDay)
    val hour = safe / 60
    val minute = safe % 60
    return String.format(Locale.US, "%02d:%02d", hour, minute)
}

@Composable
private fun songColorDisplayName(nameKey: String): String {
    return when (nameKey) {
        "ink" -> stringResource(R.string.song_color_ink)
        "dailan" -> stringResource(R.string.song_color_indigo)
        "pine_green" -> stringResource(R.string.song_color_pine_green)
        "celadon" -> stringResource(R.string.song_color_ru_celadon)
        "cinnabar" -> stringResource(R.string.song_color_cinnabar)
        "ochre" -> stringResource(R.string.song_color_ocher)
        "old_gold" -> stringResource(R.string.song_color_old_gold)
        "tea_brown" -> stringResource(R.string.song_color_tea_brown)
        "lotus_mauve" -> stringResource(R.string.song_color_lotus_mauve)
        else -> nameKey
    }
}

@Composable
private fun SongInkExpandableSection(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(3.dp)
    val stateText = stringResource(
        if (expanded) R.string.settings_section_state_expanded else R.string.settings_section_state_collapsed
    )
    val toggleDescription = stringResource(
        if (expanded) R.string.settings_section_collapse else R.string.settings_section_expand
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.22f), shape)
            .border(
                width = SongDesignTokens.BorderWidth.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.10f),
                shape = shape
            )
    ) {
        SongPaperTextureOverlay(
            modifier = Modifier.matchParentSize(),
            paperTextureAlpha = 0.012f
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(SongDesignTokens.BorderWidth.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f))
        )
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 6.dp, end = 15.dp, bottom = if (expanded) 15.dp else 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = stateText
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!expanded && summary.isNotBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                SongLineIcon(
                    kind = if (expanded) SongLineIconKind.ChevronUp else SongLineIconKind.ChevronDown,
                    contentDescription = toggleDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 20.dp
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(AnimationSpecs.smallTween()) + expandVertically(),
                exit = fadeOut(AnimationSpecs.microTween()) + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(
                        thickness = SongDesignTokens.BorderWidth.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.10f)
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun SongInkSection(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.22f), shape)
            .border(
                width = SongDesignTokens.BorderWidth.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.10f),
                shape = shape
            )
    ) {
        SongPaperTextureOverlay(
            modifier = Modifier.matchParentSize(),
            paperTextureAlpha = 0.012f
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(SongDesignTokens.BorderWidth.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f))
        )
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 15.dp, bottom = 15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HorizontalDivider(
                thickness = SongDesignTokens.BorderWidth.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.10f)
            )
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun SongInkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    requestInitialFocus: Boolean = false,
    isError: Boolean = false,
    errorText: String? = null
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val clickInteractionSource = remember { MutableInteractionSource() }
    val requestInputFocus = {
        focusRequester.requestFocus()
        keyboardController?.show()
        view.post {
            val inputMethodManager = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            @Suppress("DEPRECATION")
            inputMethodManager.showSoftInput(view, InputMethodManager.SHOW_FORCED)
        }
    }

    LaunchedEffect(requestInitialFocus) {
        if (requestInitialFocus) {
            requestInputFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = clickInteractionSource,
                indication = null
            ) {
                requestInputFocus()
            }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        // The String overload preserves IME selection/composition internally. An asynchronous
        // upstream echo into a second text buffer can overwrite newer keys and restart input.
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .semantics { contentDescription = label }
                .border(
                    SongDesignTokens.BorderWidth.dp,
                    if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.72f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong),
                    RoundedCornerShape(SongDesignTokens.StandardRadius.dp)
                ),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            isError = isError,
            shape = RoundedCornerShape(SongDesignTokens.StandardRadius.dp),
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        if (isError && !errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SongInkChoiceRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    secondaryValue: String? = null,
    choices: (@Composable FlowRowScope.() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(2f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                secondaryValue?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        choices?.let { choiceContent ->
            Spacer(modifier = Modifier.height(6.dp))
            // Choices wrap onto new lines so none hide behind a sideways scroll.
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = choiceContent
            )
        }
    }
}

@Composable
fun SongColorSpectrumDialog(
    initialColor: String?,
    onColorSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var hexCode by remember { mutableStateOf(initialColor?.removePrefix("#") ?: "FFFFFF") }
    var isError by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(initialColor) {
        hexCode = initialColor?.removePrefix("#")?.uppercase()?.take(8) ?: "FFFFFF"
        isError = false
    }

    SongFormDialog(
        title = stringResource(R.string.custom_colors_title),
        onDismissRequest = onDismiss,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    songNamedColors.forEach { namedColor ->
                        val color = try { Color(namedColor.hex.toColorInt()) } catch (_: Exception) { Color.Gray }
                        SongColorSwatch(
                            color = color,
                            selected = namedColor.hex.equals(initialColor, ignoreCase = true),
                            onClick = { onColorSelected(namedColor.hex) },
                            contentDescription = stringResource(
                                R.string.cd_event_color_option,
                                songColorDisplayName(namedColor.nameKey)
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { advancedExpanded = !advancedExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.event_entry_custom_color_advanced),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SongLineIcon(
                        kind = if (advancedExpanded) SongLineIconKind.ChevronUp else SongLineIconKind.ChevronDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 18.dp
                    )
                }
                if (advancedExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SongHexColorField(
                            value = hexCode,
                            onValueChange = { newHex ->
                                hexCode = newHex.take(8).uppercase()
                                isError = try {
                                    hexCode.length !in listOf(6, 8) || run {
                                        Color("#$hexCode".toColorInt())
                                        false
                                    }
                                } catch (_: Exception) {
                                    true
                                }
                            },
                            isError = isError,
                            label = stringResource(R.string.custom_color_hex_hint),
                            previewColor = try {
                                Color("#$hexCode".toColorInt())
                            } catch (_: Exception) {
                                null
                            }
                        )
                    }
                }
            }
        },
        buttons = {
            SongDialogButton(
                text = stringResource(R.string.date_picker_cancel),
                onClick = onDismiss
            )
            Spacer(modifier = Modifier.width(4.dp))
            SongDialogButton(
                text = stringResource(R.string.date_picker_ok),
                onClick = {
                    val fullHex = "#$hexCode"
                    try {
                        fullHex.toColorInt()
                        onColorSelected(fullHex)
                    } catch (_: Exception) {
                        isError = true
                    }
                },
                enabled = advancedExpanded && !isError
            )
        }
    )
}
