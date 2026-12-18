package com.example.timeapk.ui.event

import android.Manifest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.example.timeapk.ui.AppViewModelProvider
import com.example.timeapk.ui.components.PermissionActionDialog
import com.example.timeapk.ui.components.PermissionDialogSpec
import com.example.timeapk.ui.components.SongConfirmDialog
import com.example.timeapk.ui.common.SongEventPreviewCard
import com.example.timeapk.ui.common.categoryColor
import com.example.timeapk.ui.common.categoryLabel
import com.example.timeapk.ui.common.rememberEventImage
import com.example.timeapk.ui.common.rememberSongHaptics
import kotlinx.coroutines.launch
import com.example.timeapk.ui.sound.SongSoundEffect
import com.example.timeapk.ui.sound.rememberSongSoundscape
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.utils.eventDateToLocalDate
import com.example.timeapk.ui.utils.getUntilLabel
import com.example.timeapk.ui.utils.parseEventColorOrFallback
import com.example.timeapk.ui.home.toEventUiState
import androidx.compose.ui.res.pluralStringResource
import com.example.timeapk.ui.utils.getDisplayDateFormatter
import com.example.timeapk.ui.utils.formatLunarDateString
import kotlinx.coroutines.delay


private val EventEntryContentMaxWidth = SongDesignTokens.ContentMaxWidth.dp

private enum class SaveRequestOrigin {
    Standard,
    PermissionFallback
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEntryScreen(
    eventId: Int?,
    navigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventEntryViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val soundscape = rememberSongSoundscape()
    val haptics = rememberSongHaptics()
    val eventUiState by viewModel.eventUiState.collectAsStateWithLifecycle()
    val latestEventDetails by rememberUpdatedState(eventUiState.eventDetails)
    val latestNavigateBack by rememberUpdatedState(navigateBack)
    val snackbarHostState = remember { SnackbarHostState() }
    val calendarPermissions = remember {
        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    }
    var pendingSaveAfterNotificationPermission by rememberSaveable { mutableStateOf(false) }
    var pendingSaveAfterCalendarPermission by rememberSaveable { mutableStateOf(false) }
    var pendingSaveDetailsOverride by remember { mutableStateOf<EventDetails?>(null) }
    var pendingSaveOrigin by rememberSaveable { mutableStateOf(SaveRequestOrigin.Standard) }
    var permissionDialog by remember { mutableStateOf<PermissionDialogSpec?>(null) }
    var showDiscardChangesDialog by remember { mutableStateOf(false) }
    var isEntryInitialized by remember(eventId) { mutableStateOf(false) }
    LaunchedEffect(eventId) {
        isEntryInitialized = false
        try {
            viewModel.prepareForEvent(eventId)
        } finally {
            isEntryInitialized = true
        }
    }
    LaunchedEffect(eventUiState.loadError) {
        if (eventUiState.loadError) {
            snackbarHostState.showSnackbar(resources.getString(R.string.event_load_error))
            delay(1200)
            latestNavigateBack()
        }
    }

    var isRequestingSave by remember { mutableStateOf(false) }
    val isPersisting by viewModel.isSaving.collectAsStateWithLifecycle()
    val draftRecoveryError by viewModel.draftRecoveryError.collectAsStateWithLifecycle()
    val imageProtectionError by viewModel.imageProtectionError.collectAsStateWithLifecycle()
    val saveResult by viewModel.saveResult.collectAsStateWithLifecycle()
    val isSaving = isRequestingSave || isPersisting || saveResult != null ||
        pendingSaveAfterNotificationPermission || pendingSaveAfterCalendarPermission

    LaunchedEffect(draftRecoveryError) {
        if (draftRecoveryError) {
            snackbarHostState.showSnackbar(resources.getString(R.string.event_draft_recovery_failed))
            viewModel.consumeDraftRecoveryError()
        }
    }

    LaunchedEffect(imageProtectionError) {
        if (imageProtectionError) {
            snackbarHostState.showSnackbar(resources.getString(R.string.event_entry_image_failed))
            viewModel.consumeImageProtectionError()
        }
    }

    LaunchedEffect(saveResult) {
        val result = saveResult ?: return@LaunchedEffect
        pendingSaveOrigin = SaveRequestOrigin.Standard
        isRequestingSave = false
        when (result) {
            is SaveEventResult.Success -> {
                soundscape.play(SongSoundEffect.Commit)
                haptics.confirm()
                viewModel.consumeSaveResult()
                latestNavigateBack()
            }
            is SaveEventResult.PartialSuccess -> {
                soundscape.play(SongSoundEffect.Commit)
                haptics.confirm()
                snackbarHostState.showSnackbar(resources.getString(result.messageResId))
                viewModel.consumeSaveResult()
                latestNavigateBack()
            }
            is SaveEventResult.Failure -> {
                haptics.reject()
                snackbarHostState.showSnackbar(resources.getString(result.messageResId))
                viewModel.consumeSaveResult()
            }
        }
    }

    fun hasCalendarPermission(): Boolean {
        return context.hasCalendarReadWritePermission()
    }

    var saveWithoutReminder: (() -> Unit)? by remember { mutableStateOf(null) }
    var saveWithoutCalendarSync: (() -> Unit)? by remember { mutableStateOf(null) }
    var launchNotificationPermissionRequest: (() -> Unit)? by remember { mutableStateOf(null) }
    var launchCalendarPermissionRequest: (() -> Unit)? by remember { mutableStateOf(null) }

    fun showSavePermissionDialog(
        titleRes: Int,
        messageRes: Int,
        confirmRes: Int,
        dismissRes: Int,
        onConfirm: () -> Unit,
        onDismiss: () -> Unit
    ) {
        permissionDialog = PermissionDialogSpec(
            title = resources.getString(titleRes),
            message = resources.getString(messageRes),
            confirmText = resources.getString(confirmRes),
            dismissText = resources.getString(dismissRes),
            onConfirm = {
                permissionDialog = null
                onConfirm()
            },
            onDismiss = {
                permissionDialog = null
                onDismiss()
            },
            onRequestDismiss = {
                permissionDialog = null
                pendingSaveOrigin = SaveRequestOrigin.Standard
                isRequestingSave = false
            }
        )
    }

    fun showNotificationPermissionRationaleForSave() {
        showSavePermissionDialog(
            titleRes = R.string.permission_dialog_title_notifications,
            messageRes = R.string.notification_permission_rationale_message,
            confirmRes = R.string.permission_dialog_button_continue,
            dismissRes = R.string.permission_dialog_button_save_without_reminder,
            onConfirm = { launchNotificationPermissionRequest?.invoke() },
            onDismiss = { saveWithoutReminder?.invoke() }
        )
    }

    fun showNotificationSettingsForSave() {
        showSavePermissionDialog(
            titleRes = R.string.permission_dialog_title_notifications,
            messageRes = R.string.notification_permission_settings_message,
            confirmRes = R.string.permission_dialog_button_open_settings,
            dismissRes = R.string.permission_dialog_button_save_without_reminder,
            onConfirm = {
                pendingSaveOrigin = SaveRequestOrigin.Standard
                isRequestingSave = false
                context.openAppNotificationSettings()
            },
            onDismiss = { saveWithoutReminder?.invoke() }
        )
    }

    fun showCalendarPermissionRationaleForSave() {
        showSavePermissionDialog(
            titleRes = R.string.permission_dialog_title_calendar,
            messageRes = R.string.calendar_permission_rationale_message,
            confirmRes = R.string.permission_dialog_button_continue,
            dismissRes = R.string.permission_dialog_button_save_without_sync,
            onConfirm = { launchCalendarPermissionRequest?.invoke() },
            onDismiss = { saveWithoutCalendarSync?.invoke() }
        )
    }

    fun showCalendarSettingsForSave() {
        showSavePermissionDialog(
            titleRes = R.string.permission_dialog_title_calendar,
            messageRes = R.string.calendar_permission_settings_message,
            confirmRes = R.string.permission_dialog_button_open_settings,
            dismissRes = R.string.permission_dialog_button_save_without_sync,
            onConfirm = {
                pendingSaveOrigin = SaveRequestOrigin.Standard
                isRequestingSave = false
                context.openAppDetailsSettings()
            },
            onDismiss = { saveWithoutCalendarSync?.invoke() }
        )
    }

    var requestNotificationAccessForSave: ((EventDetails) -> Unit)? by remember { mutableStateOf(null) }

    fun launchSave(
        detailsOverride: EventDetails = pendingSaveDetailsOverride ?: latestEventDetails,
        saveOrigin: SaveRequestOrigin = pendingSaveOrigin
    ) {
        pendingSaveDetailsOverride = null
        viewModel.updateUiState(detailsOverride)
        pendingSaveOrigin = saveOrigin
        viewModel.saveEvent()
        isRequestingSave = false
    }

    fun continueSaveAfterPermissionChecks(
        details: EventDetails = pendingSaveDetailsOverride ?: latestEventDetails,
        saveOrigin: SaveRequestOrigin = pendingSaveOrigin
    ) {
        pendingSaveDetailsOverride = details
        pendingSaveOrigin = saveOrigin
        val shouldCheckCalendarPermission = details.syncToScheduleEnabled
        if (shouldCheckCalendarPermission && !hasCalendarPermission()) {
            when {
                context.shouldShowCalendarPermissionRationaleCompat() -> showCalendarPermissionRationaleForSave()
                context.wasCalendarPermissionRequestedBefore() -> showCalendarSettingsForSave()
                else -> launchCalendarPermissionRequest?.invoke()
            }
            return
        }
        launchSave(detailsOverride = details, saveOrigin = saveOrigin)
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grantResults ->
        val granted = context.didGrantCalendarPermissionAfterRequest(grantResults)

        if (!pendingSaveAfterCalendarPermission) {
            return@rememberLauncherForActivityResult
        }

        pendingSaveAfterCalendarPermission = false
        if (granted) {
            continueSaveAfterPermissionChecks(saveOrigin = pendingSaveOrigin)
        } else {
            saveWithoutCalendarSync?.invoke()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!pendingSaveAfterNotificationPermission) {
            return@rememberLauncherForActivityResult
        }

        pendingSaveAfterNotificationPermission = false
        if (context.didGrantNotificationPermissionAfterRequest(granted)) {
            continueSaveAfterPermissionChecks(saveOrigin = pendingSaveOrigin)
        } else {
            saveWithoutReminder?.invoke()
        }
    }

    launchNotificationPermissionRequest = {
        pendingSaveAfterNotificationPermission = true
        context.markNotificationPermissionRequested()
        notificationPermissionLauncher.launch(notificationRuntimePermissionName())
    }

    launchCalendarPermissionRequest = {
        pendingSaveAfterCalendarPermission = true
        context.markCalendarPermissionRequested()
        calendarPermissionLauncher.launch(calendarPermissions)
    }

    saveWithoutReminder = {
        val downgradedDetails = (pendingSaveDetailsOverride ?: latestEventDetails).copy(
            remindEnabled = false
        )
        viewModel.updateUiState(downgradedDetails)
        pendingSaveOrigin = SaveRequestOrigin.PermissionFallback
        continueSaveAfterPermissionChecks(
            details = downgradedDetails,
            saveOrigin = SaveRequestOrigin.PermissionFallback
        )
    }

    saveWithoutCalendarSync = {
        val downgradedDetails = (pendingSaveDetailsOverride ?: latestEventDetails).copy(
            syncToScheduleEnabled = false
        )
        viewModel.updateUiState(downgradedDetails)
        pendingSaveOrigin = SaveRequestOrigin.PermissionFallback
        launchSave(
            detailsOverride = downgradedDetails,
            saveOrigin = SaveRequestOrigin.PermissionFallback
        )
    }

    requestNotificationAccessForSave = { details ->
        pendingSaveDetailsOverride = details
        pendingSaveOrigin = SaveRequestOrigin.Standard
        when {
            context.hasNotificationRuntimePermission() -> continueSaveAfterPermissionChecks(details)
            context.shouldShowNotificationPermissionRationaleCompat() -> showNotificationPermissionRationaleForSave()
            context.wasNotificationPermissionRequestedBefore() -> showNotificationSettingsForSave()
            else -> launchNotificationPermissionRequest?.invoke()
        }
    }

    val isEditing = eventId != null && eventId != 0
    val hasUnsavedChanges = eventUiState.hasUnsavedChanges()

    fun requestNavigateBack() {
        when {
            isSaving -> Unit
            hasUnsavedChanges -> showDiscardChangesDialog = true
            else -> navigateBack()
        }
    }

    fun requestSave() {
        if (isSaving) return

        val details = eventUiState.eventDetails
        pendingSaveOrigin = SaveRequestOrigin.Standard
        if (details.remindEnabled && !context.hasNotificationRuntimePermission()) {
            isRequestingSave = true
            requestNotificationAccessForSave?.invoke(details) ?: run {
                isRequestingSave = false
            }
            return
        }

        isRequestingSave = true
        continueSaveAfterPermissionChecks(details)
    }

    BackHandler(enabled = hasUnsavedChanges && !showDiscardChangesDialog && permissionDialog == null) {
        requestNavigateBack()
    }

    permissionDialog?.let { dialog ->
        PermissionActionDialog(spec = dialog)
    }
    if (showDiscardChangesDialog) {
        SongConfirmDialog(
            title = stringResource(R.string.discard_changes_dialog_title),
            message = stringResource(R.string.discard_changes_dialog_message),
            confirmText = stringResource(R.string.discard_changes_dialog_confirm),
            dismissText = stringResource(R.string.discard_changes_dialog_dismiss),
            onConfirm = {
                showDiscardChangesDialog = false
                navigateBack()
            },
            onDismiss = { showDiscardChangesDialog = false }
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isEntryInitialized) {
                EventEntrySaveBar(
                    enabled = eventUiState.isEntryValid && !isSaving,
                    isSaving = isSaving,
                    onSaveClick = { requestSave() }
                )
            }
        },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = if (isEditing) stringResource(R.string.title_edit_event)
                        else stringResource(R.string.title_new_event),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = ::requestNavigateBack,
                        enabled = !isSaving
                    ) {
                        SongLineIcon(
                            kind = SongLineIconKind.Back,
                            contentDescription = stringResource(R.string.nav_back),
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        if (!isEntryInitialized) {
            Box(
                modifier = modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            EventEntryBody(
                eventUiState = eventUiState,
                onEventValueChange = viewModel::updateUiState,
                modifier = modifier.padding(innerPadding)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEntryBody(
    eventUiState: EventEntryUiState,
    onEventValueChange: (EventDetails) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dateFormatMode by (context.applicationContext as TimeApplication).userPrefs.dateFormatModeFlow.collectAsStateWithLifecycle(initialValue = 0)
    val dateFormatter = remember(dateFormatMode) { getDisplayDateFormatter(dateFormatMode) }
    val previewDetails = eventUiState.eventDetails
    val previewDate = eventDateToLocalDate(previewDetails.date)
    val previewDateText = if (previewDetails.isLunar) {
        formatLunarDateString(previewDate, context)
    } else {
        previewDate.format(dateFormatter)
    }
    val previewCategoryLabel = categoryLabel(previewDetails.category)
    val previewAccentColor = parseEventColorOrFallback(
        hex = previewDetails.colorHex,
        fallback = categoryColor(previewDetails.category)
    )
    val previewImage = rememberEventImage(previewDetails.imagePath, 400)
    val previewState = remember(previewDetails.date, previewDetails.isLunar, previewDetails.repeatType, previewDetails.category) {
        previewDetails.toEvent().toEventUiState(smartMilestonesEnabled = false)
    }
    val previewDays = previewState.daysRemaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val previewTime = if (previewDays == 0) stringResource(R.string.home_today_seal) else {
        stringResource(R.string.quantity_with_unit, previewDays, pluralStringResource(R.plurals.days_unit, previewDays))
    }
    val daysUntilLabel = stringResource(R.string.days_until_label)
    val previewTimeLabel = when {
        previewState.isPast -> stringResource(R.string.days_past_label)
        previewDays == 0 -> getUntilLabel(context, previewState, onOccurrence = true)
            .takeUnless { it == daysUntilLabel }.orEmpty()
        else -> getUntilLabel(context, previewState)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = EventEntryContentMaxWidth),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            EventInputForm(
                eventDetails = eventUiState.eventDetails,
                onValueChange = onEventValueChange,
                modifier = Modifier.fillMaxWidth()
            )
            // Preview sits below the form so the keyboard never hides the fields being edited.
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (previewImage != null) {
                    val stripShape = RoundedCornerShape(SongDesignTokens.StandardRadius.dp)
                    Image(
                        bitmap = previewImage,
                        contentDescription = stringResource(R.string.event_entry_image_label),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .clip(stripShape)
                            .border(
                                SongDesignTokens.BorderWidth.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong),
                                stripShape
                            )
                    )
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    SongEventPreviewCard(
                        title = previewDetails.title.ifBlank { stringResource(R.string.event_preview_untitled) },
                        categoryLabel = previewCategoryLabel,
                        dateText = previewDateText,
                        timeLabel = previewTimeLabel,
                        timeText = previewTime,
                        reminderText = if (previewDetails.remindEnabled) {
                            stringResource(R.string.cd_reminder_on)
                        } else {
                            stringResource(R.string.cd_reminder_off)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = SongDesignTokens.StandardRadius.dp,
                                    topEnd = SongDesignTokens.StandardRadius.dp
                                )
                            )
                            .background(previewAccentColor)
                            .align(Alignment.TopCenter)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 18.dp, end = 16.dp)
                            .size(8.dp)
                            .background(previewAccentColor, CircleShape)
                    )
                }
            }

        }
    }
}

@Composable
private fun EventEntrySaveBar(
    enabled: Boolean,
    isSaving: Boolean,
    onSaveClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column {
            HorizontalDivider(
                thickness = SongDesignTokens.BorderWidth.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                SongSaveSlip(
                    onClick = onSaveClick,
                    enabled = enabled,
                    isSaving = isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = EventEntryContentMaxWidth)
                )
            }
        }
    }
}

@Composable
private fun SongSaveSlip(
    enabled: Boolean,
    isSaving: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val label = stringResource(R.string.button_save_event)
    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    }
    val contentColor = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                enabled = enabled && !isSaving,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                contentDescription = label
            },
        shape = RoundedCornerShape(SongDesignTokens.StandardRadius.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 1.6.dp,
                    color = contentColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor
            )
        }
    }
}
