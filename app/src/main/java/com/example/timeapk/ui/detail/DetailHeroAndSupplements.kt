package com.example.timeapk.ui.detail

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.example.timeapk.data.CATEGORY_ANNIVERSARY
import com.example.timeapk.data.CATEGORY_BIRTHDAY
import com.example.timeapk.data.CATEGORY_OTHER
import com.example.timeapk.data.REPEAT_NONE
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.timeapk.R
import androidx.compose.ui.semantics.Role
import com.example.timeapk.data.REPEAT_YEARLY
import com.example.timeapk.permissions.openAppDetailsSettings
import com.example.timeapk.permissions.openAppNotificationSettings
import com.example.timeapk.ui.common.OpticalSingleLineCountdown
import com.example.timeapk.ui.common.SongBottomAction
import com.example.timeapk.ui.common.SongBottomActionBar
import com.example.timeapk.ui.common.SongReminderStatusStrip
import com.example.timeapk.ui.common.useLargeTextLayout
import com.example.timeapk.ui.home.EventUiState
import com.example.timeapk.ui.home.milestoneLabel
import com.example.timeapk.ui.reminder.ReminderStatusAction
import com.example.timeapk.ui.reminder.ReminderStatusSummary
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.theme.SongPaperSurface
import com.example.timeapk.ui.theme.SongSealLabel
import com.example.timeapk.ui.utils.formatDateWithWeekday
import com.example.timeapk.ui.utils.formatElapsedLiterary
import com.example.timeapk.ui.utils.formatElapsedDays
import com.example.timeapk.ui.utils.nextOccurrenceDate
import com.example.timeapk.ui.utils.agePeriod
import com.example.timeapk.ui.utils.constellationFromDate
import com.example.timeapk.ui.utils.zodiacAnimalFromDate
import com.example.timeapk.ui.utils.eventDateToLocalDate
import com.example.timeapk.ui.utils.getLunarElapsedPeriod
import com.example.timeapk.ui.utils.formatLunarDateString
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit


private val DetailSupplementContentMaxWidth = 340.dp
private val DetailSupplementLabelWidth = 64.dp
private val DetailSupplementValueMaxWidth = 228.dp

@Composable
internal fun DetailHeroCard(
    eventState: EventUiState,
    heroImage: androidx.compose.ui.graphics.ImageBitmap?,
    categoryName: String,
    dateStr: String,
    timeDisplay: DetailTimeDisplay,
    detailBaseColor: Color,
    detailCardColor: Color,
    detailContentColor: Color,
    availableModes: List<Int>,
    mode: Int,
    onTimeDisplayClick: () -> Unit
) {
    SongPaperSurface(
        modifier = Modifier.fillMaxWidth(),
        backgroundColor = detailCardColor,
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
    ) {
        Column {
        if (heroImage != null) {
            // 配图作为纸笺题图，底部渐隐到纸色，保证下方文字清晰。
            Box(modifier = Modifier.fillMaxWidth().height(180.dp)) {
                androidx.compose.foundation.Image(
                    bitmap = heroImage,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0.55f to Color.Transparent,
                                1f to detailCardColor
                            )
                        )
                )
            }
        }
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SongSealLabel(
                    text = categoryName,
                    color = detailBaseColor
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.bodyLarge,
                    color = detailContentColor.copy(alpha = 0.75f)
                )
            }

            HorizontalDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp)
                    .height(SongDesignTokens.BorderWidth.dp),
                color = detailContentColor.copy(alpha = SongDesignTokens.BorderAlphaSoft)
            )

            val titleStyle = when {
                eventState.event.title.length > 18 -> MaterialTheme.typography.headlineMedium
                eventState.event.title.length > 10 -> MaterialTheme.typography.displaySmall
                else -> MaterialTheme.typography.displayMedium
            }.copy(letterSpacing = 0.sp)
            Text(
                text = eventState.event.title,
                style = titleStyle,
                textAlign = TextAlign.Center,
                color = detailContentColor.copy(alpha = 0.9f),
                maxLines = 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(40.dp))

            val maxDaysSp = (MaterialTheme.typography.displayLarge.fontSize.value * 1.25f).coerceAtMost(48f)
            val canCycleMode = availableModes.size > 1 && availableModes.contains(mode)
            val timeDisplayDescription = if (timeDisplay.label.isBlank()) {
                timeDisplay.value
            } else {
                stringResource(
                    R.string.detail_time_display_accessibility,
                    timeDisplay.value,
                    timeDisplay.label
                )
            }
            val timeDisplayModeDescription = stringResource(detailTimeDisplayModeLabelRes(mode))
            val cycleTimeDisplayDescription = stringResource(R.string.cd_toggle_date_delta_display)
            val timeDisplaySemantics = if (canCycleMode) {
                Modifier.clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = timeDisplayDescription
                    stateDescription = timeDisplayModeDescription
                    onClick(label = cycleTimeDisplayDescription) {
                        onTimeDisplayClick()
                        true
                    }
                }
            } else {
                Modifier.clearAndSetSemantics {
                    contentDescription = timeDisplayDescription
                    stateDescription = timeDisplayModeDescription
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = LocalIndication.current,
                        enabled = canCycleMode,
                        onClick = onTimeDisplayClick
                    )
                    .then(timeDisplaySemantics),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                OpticalSingleLineCountdown(
                    content = timeDisplay.value,
                    unit = "",
                    baseStyle = MaterialTheme.typography.displayLarge.copy(letterSpacing = 0.sp),
                    unitStyle = MaterialTheme.typography.labelMedium,
                    maxFontSizeSp = maxDaysSp,
                    minFontSizeSp = 14f,
                    color = detailContentColor,
                    textAlign = TextAlign.Center,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                if (timeDisplay.label.isNotBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = timeDisplay.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = detailContentColor.copy(alpha = 0.65f),
                        letterSpacing = 0.sp
                    )
                }
            }
        }
        }
    }
}

@Composable
internal fun DetailSupplementSections(
    eventState: EventUiState,
    targetLocalDate: LocalDate,
    today: LocalDate,
    calendarMetaLine: String,
    reminderStatus: ReminderStatusSummary?,
    customMilestones: List<Long>,
    detailContentColor: Color,
    onReminderActionClick: (() -> Unit)?
) {
    val context = LocalContext.current
    val effectiveCategory = eventState.event.category
        .takeIf { it in listOf(CATEGORY_BIRTHDAY, CATEGORY_ANNIVERSARY, CATEGORY_OTHER) }
        ?: CATEGORY_OTHER
    val isRepeating = eventState.event.repeatType != REPEAT_NONE

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DetailSupplementTable {
            if (calendarMetaLine.isNotBlank()) {
                Text(
                    text = calendarMetaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = detailContentColor.copy(alpha = 0.62f),
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            val lunarText = formatLunarDateString(targetLocalDate, context)
            DetailLabelRow(
                stringResource(R.string.detail_birthday_lunar),
                lunarText,
                detailContentColor
            )

            if (effectiveCategory == CATEGORY_ANNIVERSARY && isRepeating) {
                val originDate = targetLocalDate
                val isLunarAnniversary = eventState.event.isLunar && eventState.event.repeatType == REPEAT_YEARLY
                val nextDate = eventState.nextOccurrenceDate
                val safeToday = if (originDate.isAfter(today)) originDate else today
                val elapsedPeriod = if (isLunarAnniversary) {
                    getLunarElapsedPeriod(originDate, safeToday)
                } else {
                    Period.between(originDate, safeToday)
                }
                val elapsedDays = ChronoUnit.DAYS.between(originDate, safeToday)
                DetailLabelRow(
                    stringResource(R.string.detail_repeat_origin),
                    if (isLunarAnniversary) {
                        "${formatLunarDateString(originDate, context)} · ${formatDateWithWeekday(originDate, context)}"
                    } else {
                        "${formatDateWithWeekday(originDate, context)} · ${formatLunarDateString(originDate, context)}"
                    },
                    detailContentColor
                )
                DetailLabelRow(
                    stringResource(R.string.detail_repeat_elapsed),
                    "${formatElapsedLiterary(elapsedPeriod, context)} · ${formatElapsedDays(kotlin.math.abs(elapsedDays), context)}",
                    detailContentColor
                )
                DetailLabelRow(
                    stringResource(R.string.detail_repeat_next),
                    if (isLunarAnniversary) {
                        "${formatLunarDateString(nextDate, context)} · ${formatDateWithWeekday(nextDate, context)}"
                    } else {
                        "${formatDateWithWeekday(nextDate, context)} · ${formatLunarDateString(nextDate, context)}"
                    },
                    detailContentColor
                )
            }

            if (effectiveCategory == CATEGORY_BIRTHDAY) {
                val period = agePeriod(targetLocalDate, today)
                val ageYmd = stringResource(
                    R.string.detail_birthday_age_format_ymd,
                    period.years,
                    period.months,
                    period.days
                )
                val zodiac = zodiacAnimalFromDate(targetLocalDate)
                val constellationText = constellationDisplayText(context, targetLocalDate)
                DetailLabelRow(
                    stringResource(R.string.detail_birthday_age),
                    ageYmd,
                    detailContentColor
                )
                if (zodiac != null) {
                    val zodiacText = zodiacDisplayText(context, zodiac)
                    DetailLabelRow(
                        stringResource(R.string.detail_birthday_zodiac),
                        zodiacText,
                        detailContentColor
                    )
                }
                DetailLabelRow(
                    stringResource(R.string.detail_birthday_constellation),
                    constellationText,
                    detailContentColor
                )
            }

            if (eventState.event.note.isNotBlank()) {
                DetailLabelRow(stringResource(R.string.field_note), eventState.event.note, detailContentColor)
            }
        }

        val nodes = remember(eventState, today, customMilestones) {
            upcomingDetailNodes(eventState, today, customMilestones)
        }
        if (nodes.isNotEmpty()) DetailSupplementTable {
            Text(stringResource(R.string.detail_recent_dates), style = MaterialTheme.typography.titleSmall, color = detailContentColor)
            nodes.forEach { (date, milestone) ->
                val days = ChronoUnit.DAYS.between(today, date)
                val delta = if (days == 0L) stringResource(R.string.home_today_seal) else detailDaysValue(days, LocalConfiguration.current.locales[0])
                val dateLabel = formatDateWithWeekday(date, context)
                DetailLabelRow(
                    milestone?.let { com.example.timeapk.ui.home.milestoneLabel(it) } ?: dateLabel,
                    if (milestone != null) "$dateLabel · $delta" else delta,
                    detailContentColor
                )
            }
        }
        if (eventState.event.isArchived && !eventState.event.lastScheduleSyncError.isNullOrBlank()) {
            DetailSupplementTable {
                Text(stringResource(R.string.calendar_cleanup_blocked), color = MaterialTheme.colorScheme.error)
            }
        }
        if (reminderStatus != null) SongReminderStatusStrip(
            status = reminderStatus,
            title = reminderStatusTitle(context, reminderStatus),
            modifier = Modifier
                .widthIn(max = DetailSupplementContentMaxWidth)
                .fillMaxWidth(),
            actionLabel = reminderStatusActionLabel(context, reminderStatus),
            onActionClick = onReminderActionClick
        )
    }
}

@Composable
private fun DetailSupplementTable(
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = DetailSupplementContentMaxWidth)
            .width(IntrinsicSize.Max)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content
    )
}

@Composable
internal fun DetailBottomActions(
    isPinned: Boolean,
    onPinClick: () -> Unit,
    onEditClick: () -> Unit,
    onShareClick: () -> Unit,
    onDeleteClick: () -> Unit,
    archived: Boolean,
    onArchiveClick: (() -> Unit)?
) {
    SongBottomActionBar(
        actions = buildList {
            if (!archived) add(SongBottomAction(
                label = if (isPinned) stringResource(R.string.button_unpin) else stringResource(R.string.button_pin),
                icon = SongLineIconKind.Pin,
                tint = if (isPinned) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                onClick = onPinClick
            ))
            if (!archived) add(SongBottomAction(
                label = stringResource(R.string.button_edit),
                icon = SongLineIconKind.Edit,
                contentDescription = stringResource(R.string.cd_edit),
                onClick = onEditClick
            ))
            if (onArchiveClick != null) add(SongBottomAction(
                label = stringResource(if (archived) R.string.archive_restore else R.string.archive_event),
                icon = SongLineIconKind.Book,
                onClick = onArchiveClick
            ))
            add(SongBottomAction(
                label = stringResource(R.string.button_share),
                icon = SongLineIconKind.Share,
                onClick = onShareClick
            ))
            add(SongBottomAction(
                label = stringResource(R.string.button_delete),
                icon = SongLineIconKind.Delete,
                tint = MaterialTheme.colorScheme.error,
                onClick = onDeleteClick
            ))
        },
        outlined = false
    )
}

private fun upcomingDetailNodes(
    state: EventUiState,
    today: LocalDate,
    customMilestones: List<Long>
): List<Pair<LocalDate, Long?>> {
    val event = state.event
    if (event.isArchived) return emptyList()
    val origin = eventDateToLocalDate(event.date)
    val nodes = sortedMapOf<LocalDate, Long?>()
    if (event.repeatType == REPEAT_NONE) {
        if (!origin.isBefore(today)) nodes[origin] = null
    } else {
        var next = state.nextOccurrenceDate
        repeat(4) {
            if (!next.isBefore(today)) nodes[next] = null
            val following = nextOccurrenceDate(origin, next.plusDays(1), event.repeatType, event.isLunar)
            if (!following.isAfter(next)) return@repeat
            next = following
        }
    }
    if (event.repeatType in setOf(REPEAT_NONE, REPEAT_YEARLY)) {
        customMilestones.forEach { milestone ->
            val date = if (event.repeatType == REPEAT_NONE && origin.isAfter(today)) origin.minusDays(milestone)
            else origin.plusDays(milestone)
            if (!date.isBefore(today) && !nodes.containsKey(date)) nodes[date] = milestone
        }
    }
    return nodes.entries.take(4).map { it.key to it.value }
}

internal fun detailReminderStatusAction(
    context: android.content.Context,
    action: ReminderStatusAction,
    onEditClick: () -> Unit
): (() -> Unit)? {
    return when (action) {
        ReminderStatusAction.None -> null
        ReminderStatusAction.EnableReminder,
        ReminderStatusAction.DisableScheduleSync,
        ReminderStatusAction.RebuildScheduleSync -> onEditClick
        ReminderStatusAction.OpenNotificationSettings -> {
            { context.openAppNotificationSettings() }
        }
        ReminderStatusAction.OpenCalendarSettings -> {
            { context.openAppDetailsSettings() }
        }
    }
}

private fun zodiacDisplayText(
    context: android.content.Context,
    zodiac: String
): String {
    val labels = when (zodiac) {
        "鼠" -> R.string.zodiac_animal_rat to R.string.zodiac_branch_rat
        "牛" -> R.string.zodiac_animal_ox to R.string.zodiac_branch_ox
        "虎" -> R.string.zodiac_animal_tiger to R.string.zodiac_branch_tiger
        "兔" -> R.string.zodiac_animal_rabbit to R.string.zodiac_branch_rabbit
        "龙" -> R.string.zodiac_animal_dragon to R.string.zodiac_branch_dragon
        "蛇" -> R.string.zodiac_animal_snake to R.string.zodiac_branch_snake
        "马" -> R.string.zodiac_animal_horse to R.string.zodiac_branch_horse
        "羊" -> R.string.zodiac_animal_goat to R.string.zodiac_branch_goat
        "猴" -> R.string.zodiac_animal_monkey to R.string.zodiac_branch_monkey
        "鸡" -> R.string.zodiac_animal_rooster to R.string.zodiac_branch_rooster
        "狗" -> R.string.zodiac_animal_dog to R.string.zodiac_branch_dog
        "猪" -> R.string.zodiac_animal_pig to R.string.zodiac_branch_pig
        else -> null
    } ?: return zodiac
    return context.getString(
        R.string.detail_zodiac_value_format,
        context.getString(labels.first),
        context.getString(labels.second)
    )
}

private fun constellationDisplayText(
    context: android.content.Context,
    date: LocalDate
): String {
    return context.getString(
        R.string.detail_constellation_value_format,
        constellationFromDate(date, context).removeSuffix("座"),
        context.getString(constellationElementResId(date))
    )
}

private fun constellationElementResId(date: LocalDate): Int {
    val month = date.monthValue
    val day = date.dayOfMonth
    return when {
        month == 3 && day >= 21 || month == 4 && day <= 19 -> R.string.constellation_element_fire
        month == 4 && day >= 20 || month == 5 && day <= 20 -> R.string.constellation_element_earth
        month == 5 && day >= 21 || month == 6 && day <= 21 -> R.string.constellation_element_air
        month == 6 && day >= 22 || month == 7 && day <= 22 -> R.string.constellation_element_water
        month == 7 && day >= 23 || month == 8 && day <= 22 -> R.string.constellation_element_fire
        month == 8 && day >= 23 || month == 9 && day <= 22 -> R.string.constellation_element_earth
        month == 9 && day >= 23 || month == 10 && day <= 23 -> R.string.constellation_element_air
        month == 10 && day >= 24 || month == 11 && day <= 22 -> R.string.constellation_element_water
        month == 11 && day >= 23 || month == 12 && day <= 21 -> R.string.constellation_element_fire
        month == 12 && day >= 22 || month == 1 && day <= 19 -> R.string.constellation_element_earth
        month == 1 && day >= 20 || month == 2 && day <= 18 -> R.string.constellation_element_air
        else -> R.string.constellation_element_water
    }
}

private fun reminderStatusTitle(
    context: android.content.Context,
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

private fun reminderStatusActionLabel(
    context: android.content.Context,
    status: ReminderStatusSummary
): String? {
    val resId = when (status.primaryAction) {
        ReminderStatusAction.None -> return null
        ReminderStatusAction.EnableReminder -> R.string.reminder_status_action_edit
        ReminderStatusAction.OpenNotificationSettings -> R.string.reminder_status_action_open_settings
        ReminderStatusAction.OpenCalendarSettings -> R.string.reminder_status_action_open_settings
        ReminderStatusAction.DisableScheduleSync -> R.string.reminder_status_action_edit
        ReminderStatusAction.RebuildScheduleSync -> R.string.reminder_status_action_edit
    }
    return context.getString(resId)
}

@Composable
private fun DetailLabelRow(
    label: String,
    value: String,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val largeTextLayout = useLargeTextLayout(LocalDensity.current.fontScale)
    val labelText = stringResource(R.string.detail_label_format, label)

    Column(
        modifier = modifier
            .widthIn(max = DetailSupplementContentMaxWidth)
            .padding(vertical = 8.dp)
    ) {
        if (largeTextLayout) {
            Text(
                text = labelText,
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor.copy(alpha = 0.75f),
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor.copy(alpha = 0.95f),
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor.copy(alpha = 0.75f),
                    modifier = Modifier.widthIn(min = DetailSupplementLabelWidth, max = 96.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor.copy(alpha = 0.95f),
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f, fill = false).widthIn(max = DetailSupplementValueMaxWidth)
                )
            }
        }
    }
}
