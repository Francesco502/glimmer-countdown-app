package com.example.timeapk.ui.detail

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import com.example.timeapk.data.REPEAT_NONE
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.REPEAT_DAILY
import com.example.timeapk.data.REPEAT_HALF_YEARLY
import com.example.timeapk.data.REPEAT_MONTHLY
import com.example.timeapk.data.canArchiveOn
import com.example.timeapk.data.DEFAULT_MILESTONE_DAYS
import com.example.timeapk.notifications.ScheduleSyncManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.core.content.res.ResourcesCompat
import com.example.timeapk.ui.common.categoryColor
import com.example.timeapk.ui.theme.FONT_PRESET_DEFAULT
import com.example.timeapk.ui.theme.FONT_PRESET_NOTO_SERIF_SC
import com.example.timeapk.ui.theme.FONT_PRESET_SONG_TITLE_SANS_BODY
import com.example.timeapk.ui.theme.FONT_PRESET_SYSTEM_SANS
import com.example.timeapk.ui.theme.FONT_PRESET_SYSTEM_SERIF
import com.example.timeapk.ui.theme.FONT_PRESET_ZCOOL_XIAOWEI
import com.example.timeapk.ui.theme.SONG_OPTICAL_WGHT_SMALL
import com.example.timeapk.ui.theme.SongFilterChip
import com.example.timeapk.ui.theme.SongOpticalTypefaceResolver
import com.example.timeapk.data.REPEAT_WEEKLY
import com.example.timeapk.data.REPEAT_YEARLY
import com.example.timeapk.permissions.canPostEventReminderNotifications
import com.example.timeapk.permissions.hasCalendarReadWritePermission
import com.example.timeapk.ui.common.EventImageStore
import com.example.timeapk.ui.common.categoryLabel
import com.example.timeapk.ui.common.rememberEventImage
import com.example.timeapk.ui.components.SongConfirmDialog
import com.example.timeapk.ui.components.SongDialogButton
import com.example.timeapk.ui.components.SongFormDialog
import com.example.timeapk.ui.home.EventUiState
import com.example.timeapk.ui.home.milestoneLabel
import com.example.timeapk.ui.reminder.buildReminderStatus
import com.example.timeapk.ui.theme.AnimationSpecs
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.utils.formatBetweenAsYMD
import com.example.timeapk.ui.utils.formatDaysSmart
import com.example.timeapk.ui.utils.getDisplayDateFormatter
import com.example.timeapk.ui.utils.parseEventColorOrFallback
import com.example.timeapk.ui.utils.eventDateToLocalDate
import com.example.timeapk.ui.utils.DisplayModes
import com.example.timeapk.ui.utils.getAvailableDisplayModes
import com.example.timeapk.ui.utils.formatLunarDateString
import com.example.timeapk.widget.WidgetUpdater
import java.time.LocalDate
import java.util.Locale


private val DetailContentMaxWidth = 760.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    eventState: EventUiState?,
    onNavigateBack: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: suspend () -> Boolean,
    modifier: Modifier = Modifier,
    eventMissing: Boolean = false,
    showBackButton: Boolean = true,
    onArchiveChange: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val prefs = (context.applicationContext as TimeApplication).userPrefs
    val scope = rememberCoroutineScope()
    val showMilestone by prefs.showMilestoneFlow.collectAsStateWithLifecycle(initialValue = true)
    val customMilestones by prefs.customMilestonesFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_MILESTONE_DAYS)
    val dateFormatMode by prefs.dateFormatModeFlow.collectAsStateWithLifecycle(initialValue = 0)
    val dateDeltaDisplayMode by prefs.dateDeltaDisplayModeFlow.collectAsStateWithLifecycle(initialValue = 0)
    val perEventDateDeltaModes by prefs.perEventDateDeltaDisplayModesFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val pinnedEventIds by prefs.pinnedEventIdsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val dateFormatter = remember(dateFormatMode) { getDisplayDateFormatter(dateFormatMode) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isDeleteInProgress by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var shareInProgress by remember { mutableStateOf(false) }
    // Share results are shown inside the dialog: a snackbar would sit behind the dialog window.
    var shareStatusMessage by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    if (eventState == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (eventMissing) {
                    Text(
                        text = stringResource(R.string.event_load_error),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                } else {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                TextButton(onClick = onNavigateBack) {
                    Text(stringResource(R.string.nav_back))
                }
            }
        }
        return
    }

    if (showDeleteConfirm) {
        SongConfirmDialog(
            title = stringResource(R.string.delete_confirm_title),
            message = stringResource(R.string.delete_confirm_message, eventState.event.title),
            confirmText = stringResource(
                if (isDeleteInProgress) R.string.delete_in_progress else R.string.delete_confirm_ok
            ),
            dismissText = stringResource(R.string.delete_confirm_cancel),
            destructiveConfirm = true,
            confirmEnabled = !isDeleteInProgress,
            onConfirm = {
                if (!isDeleteInProgress) {
                    isDeleteInProgress = true
                    scope.launch {
                        val deleted = try {
                            onDeleteClick()
                        } finally {
                            isDeleteInProgress = false
                        }
                        if (deleted) {
                            showDeleteConfirm = false
                            onNavigateBack()
                        }
                    }
                }
            },
            onDismiss = {
                if (!isDeleteInProgress) showDeleteConfirm = false
            }
        )
    }

    val detailBaseColor = parseEventColorOrFallback(
        hex = eventState.event.colorHex,
        fallback = categoryColor(eventState.event.category)
    )
    
    // Use the resolved theme background, not the system night flag: the user can force
    // light/dark independently of the system setting in 设置 → 主题与动效.
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val detailCardColor = androidx.compose.ui.graphics.lerp(
        MaterialTheme.colorScheme.surface,
        detailBaseColor,
        if (isDark) 0.15f else 0.08f
    )
    val detailContentColor = MaterialTheme.colorScheme.onSurface
    val today by produceState(initialValue = LocalDate.now()) {
        while (true) {
            val now = java.time.ZonedDateTime.now()
            val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            val delayMs = java.time.Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000L)
            kotlinx.coroutines.delay(delayMs)
            value = LocalDate.now()
        }
    }
    val targetLocalDate = eventDateToLocalDate(eventState.event.date)
    val dateStr = targetLocalDate.format(dateFormatter)
    val categoryName = categoryLabel(eventState.event.category)
    val heroImage = rememberEventImage(eventState.event.imagePath, 1200)
    val repeatLabel = when (eventState.event.repeatType) {
        REPEAT_DAILY -> stringResource(R.string.repeat_daily)
        REPEAT_WEEKLY -> stringResource(R.string.repeat_weekly)
        REPEAT_MONTHLY -> stringResource(R.string.repeat_monthly)
        REPEAT_HALF_YEARLY -> stringResource(R.string.repeat_half_yearly)
        REPEAT_YEARLY -> stringResource(R.string.repeat_yearly)
        else -> null
    }
    val calendarMetaLine = buildList {
        if (eventState.event.isLunar) add(formatLunarDateString(targetLocalDate, context))
        repeatLabel?.let(::add)
        if (eventState.event.isArchived) add(stringResource(R.string.archive_title))
        else {
            if (eventState.event.remindEnabled) add(stringResource(R.string.field_remind))
            if (eventState.event.syncToScheduleEnabled) add(stringResource(R.string.sync_to_schedule))
        }
    }.joinToString(" · ")
    val detailDisplayModeRaw = perEventDateDeltaModes[eventState.event.id] ?: dateDeltaDisplayMode
    val availableModes = getAvailableDisplayModes(eventState, showMilestone = showMilestone, today = today)
    val modeIndex = availableModes.indexOf(detailDisplayModeRaw)
    val mode = if (modeIndex != -1) detailDisplayModeRaw else availableModes.first()
    val timeDisplay = detailTimeDisplay(
        eventState = eventState,
        mode = mode,
        targetLocalDate = targetLocalDate,
        today = today,
        locale = locale
    )
    var resumeCount by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeCount++ }
    val permissions = remember(context, resumeCount) {
        context.canPostEventReminderNotifications() to context.hasCalendarReadWritePermission()
    }
    val writableCalendar by produceState<Boolean?>(null, context, permissions.second, resumeCount) {
        value = permissions.second && ScheduleSyncManager.hasWritableCalendar(context)
    }
    val reminderStatus = writableCalendar?.takeUnless { eventState.event.isArchived }?.let { writable ->
        buildReminderStatus(eventState.event, permissions.first, permissions.second, writable)
    }
    val fontPreset by prefs.fontPresetFlow.collectAsStateWithLifecycle(initialValue = FONT_PRESET_NOTO_SERIF_SC)
    var sharePaper by rememberSaveable(eventState.event.id) { mutableStateOf(SharePaper.Xuan) }
    var shareLunar by rememberSaveable(eventState.event.id) { mutableStateOf(eventState.event.isLunar) }
    var shareNote by rememberSaveable(eventState.event.id) { mutableStateOf(false) }
    val shareAssets by produceState<ShareCardAssets?>(null, context, eventState.event.imagePath, fontPreset, showShareDialog) {
        value = null
        if (showShareDialog) {
            value = withContext(Dispatchers.IO) {
                val background = eventState.event.imagePath?.let { EventImageStore.loadBitmap(context, it, 1200) }
                val typeface = when (fontPreset) {
                    FONT_PRESET_DEFAULT -> android.graphics.Typeface.DEFAULT
                    FONT_PRESET_SYSTEM_SERIF -> android.graphics.Typeface.SERIF
                    FONT_PRESET_SYSTEM_SANS -> android.graphics.Typeface.SANS_SERIF
                    FONT_PRESET_ZCOOL_XIAOWEI -> ResourcesCompat.getFont(context, R.font.glimmer_xiaowei_regular)
                    FONT_PRESET_NOTO_SERIF_SC,
                    FONT_PRESET_SONG_TITLE_SANS_BODY ->
                        SongOpticalTypefaceResolver.resolveSongSerifTypeface(context, SONG_OPTICAL_WGHT_SMALL)
                    else -> SongOpticalTypefaceResolver.resolveSongSerifTypeface(context, SONG_OPTICAL_WGHT_SMALL)
                }
                val numberTypeface = SongOpticalTypefaceResolver.resolveNumberTypeface(context, fontPreset, 40f)
                ShareCardAssets(
                    backgroundImage = background,
                    typeface = typeface,
                    numberTypeface = numberTypeface
                )
            }
        }
    }
    val shareAssetsReady = shareAssets != null
    val shareData = buildEventShareCardData(
        title = eventState.event.title,
        categoryLabel = categoryName,
        dateText = dateStr,
        timeText = timeDisplay.value,
        timeLabel = timeDisplay.label,
        accentColor = detailBaseColor,
        brandText = stringResource(R.string.app_name),
        backgroundImage = shareAssets?.backgroundImage
    ).copy(
        paper = sharePaper,
        typeface = shareAssets?.typeface,
        numberTypeface = shareAssets?.numberTypeface,
        lunarText = if (shareLunar) formatLunarDateString(targetLocalDate, context) else null,
        note = eventState.event.note.trim().take(240).takeIf { shareNote && it.isNotEmpty() }
    )
    val shareImageName = remember(eventState.event.title) {
        ShareImageStore.shareImageName(eventState.event.title)
    }

    if (showShareDialog) {
        SongFormDialog(
            title = stringResource(R.string.share_card_title),
            onDismissRequest = { if (!shareInProgress) showShareDialog = false },
            content = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SharePaper.entries.forEach { paper ->
                        SongFilterChip(
                            selected = sharePaper == paper,
                            label = stringResource(when (paper) {
                                SharePaper.Xuan -> R.string.share_paper_xuan
                                SharePaper.Ink -> R.string.share_paper_ink
                                SharePaper.Celadon -> R.string.share_paper_celadon
                            }),
                            enabled = !shareInProgress,
                            onClick = { sharePaper = paper }
                        )
                    }
                    SongFilterChip(
                        selected = shareLunar,
                        label = stringResource(R.string.share_include_lunar),
                        selectionRole = Role.Checkbox,
                        enabled = !shareInProgress,
                        onClick = { shareLunar = !shareLunar }
                    )
                    if (eventState.event.note.isNotBlank()) {
                        SongFilterChip(
                            selected = shareNote,
                            label = stringResource(R.string.share_include_note),
                            selectionRole = Role.Checkbox,
                            enabled = !shareInProgress,
                            onClick = { shareNote = !shareNote }
                        )
                    }
                }
                // Scale the 4:5 preview to fit instead of letting the dialog crop it.
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val previewWidth = minOf(maxWidth, 300.dp)
                    EventShareCard(
                        data = shareData,
                        modifier = Modifier.width(previewWidth).aspectRatio(4f / 5f)
                    )
                }
                if (shareInProgress) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                shareStatusMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            },
            buttons = {
                val shareImageSavedText = stringResource(R.string.share_image_saved)
                val shareImageFailedText = stringResource(R.string.share_image_failed)
                val shareChooserTitle = stringResource(R.string.share_chooser_title)
                SongDialogButton(
                    text = stringResource(R.string.delete_confirm_cancel),
                    enabled = !shareInProgress,
                    onClick = { if (!shareInProgress) showShareDialog = false }
                )
                Spacer(modifier = Modifier.width(4.dp))
                SongDialogButton(
                    text = stringResource(R.string.share_save_image),
                    enabled = !shareInProgress && shareAssetsReady,
                    onClick = {
                        if (!shareInProgress && shareAssetsReady) {
                            shareInProgress = true
                            scope.launch {
                                val savedUri = try {
                                    withRenderedShareImage(shareData) { bitmap ->
                                        ShareImageStore.saveShareImage(context, bitmap, shareImageName)
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    null
                                } catch (_: OutOfMemoryError) {
                                    null
                                } finally {
                                    shareInProgress = false
                                }
                                shareStatusMessage = if (savedUri != null) {
                                    shareImageSavedText
                                } else {
                                    shareImageFailedText
                                }
                            }
                        }
                    }
                )
                Spacer(modifier = Modifier.width(4.dp))
                SongDialogButton(
                    text = stringResource(R.string.share_send_image),
                    enabled = !shareInProgress && shareAssetsReady,
                    onClick = {
                        if (!shareInProgress && shareAssetsReady) {
                            shareInProgress = true
                            scope.launch {
                                val shared = try {
                                    val uri = withRenderedShareImage(shareData) { bitmap ->
                                        ShareImageStore.cacheShareImage(context, bitmap, shareImageName)
                                    }
                                    ShareImageStore.shareImage(context, uri, shareChooserTitle)
                                    true
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    false
                                } catch (_: OutOfMemoryError) {
                                    false
                                } finally {
                                    shareInProgress = false
                                }
                                if (shared) {
                                    showShareDialog = false
                                } else {
                                    shareStatusMessage = shareImageFailedText
                                }
                            }
                        }
                    }
                )
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Box(
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.widthIn(max = DetailContentMaxWidth)) {
                    DetailBottomActions(
                        isPinned = eventState.event.id in pinnedEventIds,
                        onPinClick = {
                            scope.launch {
                                prefs.togglePinnedEventId(eventState.event.id)
                                WidgetUpdater.refreshCountdownWidgets(context)
                            }
                        },
                        onEditClick = onEditClick,
                        archived = eventState.event.isArchived,
                        onArchiveClick = if (onArchiveChange != null &&
                            (eventState.event.isArchived || eventState.event.canArchiveOn(today))
                        ) {
                            { onArchiveChange(!eventState.event.isArchived) }
                        } else null,
                        onShareClick = {
                            shareStatusMessage = null
                            showShareDialog = true
                        },
                        onDeleteClick = { showDeleteConfirm = true }
                    )
                }
            }
        },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.detail_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onNavigateBack
                        ) {
                            SongLineIcon(
                                kind = SongLineIconKind.Back,
                                contentDescription = stringResource(R.string.nav_back),
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
                            )
                        }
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
        val scrollState = rememberScrollState()
        var contentVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { contentVisible = true }
        AnimatedVisibility(
            visible = contentVisible,
            enter = fadeIn(animationSpec = AnimationSpecs.mediumTween()) + slideInVertically(animationSpec = AnimationSpecs.mediumTweenIntOffset()) { it / 8 }
        ) {
        Box(
            modifier = modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(scrollState)
        ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = DetailContentMaxWidth)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DetailHeroCard(
                eventState = eventState,
                heroImage = heroImage,
                categoryName = categoryName,
                dateStr = dateStr,
                timeDisplay = timeDisplay,
                detailBaseColor = detailBaseColor,
                detailCardColor = detailCardColor,
                detailContentColor = detailContentColor,
                availableModes = availableModes,
                mode = mode,
                onTimeDisplayClick = {
                    val nextModeIndex = (availableModes.indexOf(mode) + 1) % availableModes.size
                    val nextMode = availableModes[nextModeIndex]
                    (context.applicationContext as TimeApplication).saveEventDisplayMode(eventState.event.id, nextMode)
                }
            )

            Spacer(modifier = Modifier.height(18.dp))

            DetailSupplementSections(
                eventState = eventState,
                targetLocalDate = targetLocalDate,
                today = today,
                calendarMetaLine = calendarMetaLine,
                reminderStatus = reminderStatus,
                customMilestones = if (showMilestone) customMilestones else emptyList(),
                detailContentColor = detailContentColor,
                onReminderActionClick = reminderStatus?.let {
                    detailReminderStatusAction(context, it.primaryAction, onEditClick)
                }
            )


        }
        }
        }
    }
}

private suspend fun <T> withRenderedShareImage(
    data: EventShareCardData,
    storeImage: (Bitmap) -> T
): T {
    val bitmap = withContext(Dispatchers.Default) {
        EventShareImageRenderer().render(data)
    }
    return try {
        withContext(Dispatchers.IO) {
            storeImage(bitmap)
        }
    } finally {
        bitmap.recycle()
    }
}

internal data class DetailTimeDisplay(
    val value: String,
    val label: String
)

internal fun detailTimeDisplayModeLabelRes(mode: Int): Int = when (mode) {
    DisplayModes.PAST_DAYS -> R.string.detail_time_mode_past_days
    DisplayModes.PAST_YMD -> R.string.detail_time_mode_past_ymd
    DisplayModes.UNTIL_DAYS -> R.string.detail_time_mode_until_days
    DisplayModes.UNTIL_YMD -> R.string.detail_time_mode_until_ymd
    DisplayModes.MILESTONE -> R.string.detail_time_mode_milestone
    else -> R.string.detail_time_mode_until_days
}

@Composable
internal fun detailDaysValue(days: Long, locale: Locale): String = stringResource(
    R.string.quantity_with_unit,
    formatDaysSmart(days, false, locale),
    pluralStringResource(
        R.plurals.days_unit,
        days.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    )
)

@Composable
private fun detailTimeDisplay(
    eventState: EventUiState,
    mode: Int,
    targetLocalDate: LocalDate,
    today: LocalDate,
    locale: Locale
): DetailTimeDisplay {
    val isToday = eventState.daysRemaining == 0L && !eventState.isPast
    val todayLabel = stringResource(R.string.days_today_label)
    val isRepeating = eventState.event.repeatType != REPEAT_NONE
    return when (mode) {
        DisplayModes.PAST_DAYS -> {
            val days = if (isRepeating) eventState.daysPassed else eventState.daysElapsed
            DetailTimeDisplay(
                value = detailDaysValue(days, locale),
                label = stringResource(R.string.days_past_label)
            )
        }
        DisplayModes.PAST_YMD -> {
            DetailTimeDisplay(
                value = formatBetweenAsYMD(targetLocalDate, today, locale),
                label = stringResource(R.string.days_past_label)
            )
        }
        DisplayModes.UNTIL_DAYS -> {
            if (isToday) {
                DetailTimeDisplay(value = todayLabel, label = "")
            } else {
                val days = if (isRepeating) eventState.daysLeft else eventState.daysRemaining
                DetailTimeDisplay(
                    value = detailDaysValue(days, locale),
                    label = com.example.timeapk.ui.utils.getUntilLabel(LocalContext.current, eventState)
                )
            }
        }
        DisplayModes.UNTIL_YMD -> {
            if (isToday) {
                DetailTimeDisplay(value = todayLabel, label = "")
            } else {
                val days = if (isRepeating) eventState.daysLeft else eventState.daysRemaining
                DetailTimeDisplay(
                    value = formatBetweenAsYMD(today, today.plusDays(days), locale),
                    label = com.example.timeapk.ui.utils.getUntilLabel(LocalContext.current, eventState)
                )
            }
        }
        DisplayModes.MILESTONE -> {
            val milestoneVal = eventState.nextMilestoneValue ?: 0L
            DetailTimeDisplay(
                value = detailDaysValue(eventState.nextMilestoneDays ?: 0L, locale),
                label = stringResource(R.string.milestone_label_prefix, milestoneLabel(milestoneVal, eventState.nextMilestoneReason, eventState.nextMilestoneYears))
            )
        }
        else -> DetailTimeDisplay(value = "", label = "")
    }
}

private data class ShareCardAssets(
    val backgroundImage: Bitmap? = null,
    val typeface: android.graphics.Typeface? = null,
    val numberTypeface: android.graphics.Typeface? = null
)
