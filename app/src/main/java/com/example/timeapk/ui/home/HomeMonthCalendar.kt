package com.example.timeapk.ui.home

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.ui.common.LocalCustomCategories
import com.example.timeapk.ui.common.categoryColor
import com.example.timeapk.ui.common.rememberSongHaptics
import com.example.timeapk.ui.components.SongDateWheelPickerDialog
import com.example.timeapk.ui.sound.SongSoundEffect
import com.example.timeapk.ui.sound.rememberSongSoundscape
import com.example.timeapk.ui.theme.InkRuleLine
import com.example.timeapk.ui.theme.SongCalendarCell
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.theme.SongLunarCellKind
import com.example.timeapk.ui.utils.eventDateToLocalDate
import com.example.timeapk.ui.utils.formatLunarDateString
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

private const val CALENDAR_PAGER_PAGE_COUNT = 2401
private const val CALENDAR_PAGER_ORIGIN_PAGE = 1200

@Composable
internal fun MonthCalendarView(
    events: List<EventUiState>,
    selectedDate: LocalDate,
    onEventClick: (Int) -> Unit,
    onEventLongClick: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
    pickedDate: LocalDate? = null,
    onPickedDateChange: ((LocalDate) -> Unit)? = null,
    eventMenu: @Composable (EventUiState) -> Unit = {}
) {
    // selectedDate is today. The picked day can be hoisted to prefill a new event.
    var internalPickedDate by remember(selectedDate) { mutableStateOf(selectedDate) }
    val currentPickedDate = pickedDate ?: internalPickedDate
    val updatePickedDate: (LocalDate) -> Unit = { date ->
        if (onPickedDateChange != null) onPickedDateChange(date) else internalPickedDate = date
    }
    var currentMonth by remember(selectedDate) { mutableStateOf(YearMonth.from(currentPickedDate)) }
    val anchorMonth = remember { YearMonth.from(currentPickedDate) }
    fun pageForMonth(month: YearMonth): Int {
        val diff = ChronoUnit.MONTHS.between(anchorMonth, month).toInt()
        return (CALENDAR_PAGER_ORIGIN_PAGE + diff).coerceIn(0, CALENDAR_PAGER_PAGE_COUNT - 1)
    }
    fun monthForPage(page: Int): YearMonth =
        anchorMonth.plusMonths((page - CALENDAR_PAGER_ORIGIN_PAGE).toLong())

    val pagerState = rememberPagerState(
        initialPage = pageForMonth(currentMonth),
        pageCount = { CALENDAR_PAGER_PAGE_COUNT }
    )
    val scope = rememberCoroutineScope()
    val haptics = rememberSongHaptics()
    val soundscape = rememberSongSoundscape()

    var showMonthPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val app = context.applicationContext as? TimeApplication
    val weekStartMode by remember(app) {
        app?.userPrefs?.calendarWeekStartFlow ?: flowOf(0)
    }.collectAsStateWithLifecycle(initialValue = 0)

    val locale = LocalConfiguration.current.locales[0]
    val showLunarInCells = locale.language != "en"
    val firstDayOfWeek = remember(weekStartMode, locale) {
        resolveCalendarFirstDayOfWeek(weekStartMode, locale)
    }
    val orderedWeekdays = remember(firstDayOfWeek) { orderedDaysOfWeek(firstDayOfWeek) }
    val monthPattern = stringResource(R.string.calendar_month_title_pattern)
    val selectedDatePattern = stringResource(R.string.calendar_selected_date_pattern)
    val monthFormatter = remember(locale, monthPattern) { DateTimeFormatter.ofPattern(monthPattern, locale) }
    val selectedDateFormatter = remember(locale, selectedDatePattern) {
        DateTimeFormatter.ofPattern(selectedDatePattern, locale)
    }
    val currentMonthTitle = currentMonth.atDay(1).format(monthFormatter)
    val lunarMonthTitle = if (showLunarInCells) remember(currentMonth) { calendarLunarMonthTitle(currentMonth) } else null
    val eventsByDate = remember(events, currentMonth) {
        calendarOccurrencesForMonth(events, currentMonth).groupBy { it.date }
    }
    val colors = MaterialTheme.colorScheme

    fun scrollToMonthPage(month: YearMonth) {
        val targetPage = pageForMonth(month)
        if (targetPage != pagerState.currentPage) {
            scope.launch {
                if (abs(targetPage - pagerState.currentPage) <= 6) {
                    pagerState.animateScrollToPage(targetPage)
                } else {
                    pagerState.scrollToPage(targetPage)
                }
            }
        }
    }

    fun showMonth(month: YearMonth) {
        currentMonth = month
        if (YearMonth.from(currentPickedDate) != month) {
            updatePickedDate(if (YearMonth.from(selectedDate) == month) selectedDate else month.atDay(1))
        }
        scrollToMonthPage(month)
    }

    val latestMonth by rememberUpdatedState(currentMonth)
    val latestPickedDate by rememberUpdatedState(currentPickedDate)
    val latestSelectedDate by rememberUpdatedState(selectedDate)
    val latestUpdatePickedDate by rememberUpdatedState(updatePickedDate)
    var lastSettledMonth by remember { mutableStateOf(currentMonth) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val settledMonth = monthForPage(page)
                if (settledMonth != latestMonth) {
                    currentMonth = settledMonth
                    if (YearMonth.from(latestPickedDate) != settledMonth) {
                        latestUpdatePickedDate(
                            if (YearMonth.from(latestSelectedDate) == settledMonth) latestSelectedDate
                            else settledMonth.atDay(1)
                        )
                    }
                }
                if (settledMonth != lastSettledMonth) {
                    lastSettledMonth = settledMonth
                    haptics.tick()
                    soundscape.play(SongSoundEffect.PageTurn)
                }
            }
    }

    if (showMonthPicker) {
        val monthPickerInitialDate = remember(currentMonth, currentPickedDate) {
            val day = currentPickedDate.dayOfMonth.coerceAtMost(currentMonth.lengthOfMonth())
            currentMonth.atDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        SongDateWheelPickerDialog(
            initialDateMillis = monthPickerInitialDate,
            initialIsLunar = false,
            title = stringResource(R.string.field_date),
            onDismissRequest = { showMonthPicker = false },
            onConfirm = { millis, _ ->
                val picked = eventDateToLocalDate(millis)
                currentMonth = YearMonth.from(picked)
                updatePickedDate(picked)
                scrollToMonthPage(currentMonth)
                showMonthPicker = false
            }
        )
    }

    val selectedEvents = eventsByDate[currentPickedDate].orEmpty()
    val showTodayJump = currentPickedDate != selectedDate || currentMonth != YearMonth.from(selectedDate)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideCalendar = maxWidth >= 600.dp
        if (isWideCalendar) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp, end = 12.dp, bottom = SongDesignTokens.FabClearance.dp)
                ) {
                    MonthCalendarHeader(
                        currentMonth = currentMonth,
                        currentMonthTitle = currentMonthTitle,
                        lunarMonthTitle = lunarMonthTitle,
                        showTodayJump = showTodayJump,
                        onPrevMonth = { showMonth(currentMonth.minusMonths(1)) },
                        onNextMonth = { showMonth(currentMonth.plusMonths(1)) },
                        onPickMonth = { showMonthPicker = true },
                        onJumpToToday = {
                            showMonth(YearMonth.from(selectedDate))
                            updatePickedDate(selectedDate)
                        }
                    )
                    MonthCalendarWeekdayRow(orderedWeekdays = orderedWeekdays, locale = locale)
                    InkRuleLine()
                    MonthCalendarPager(
                        pagerState = pagerState,
                        monthForPage = ::monthForPage,
                        currentMonth = currentMonth,
                        currentMonthEventsByDate = eventsByDate,
                        events = events,
                        firstDayOfWeek = firstDayOfWeek,
                        showLunarInCells = showLunarInCells,
                        currentPickedDate = currentPickedDate,
                        selectedDate = selectedDate,
                        selectedDateFormatter = selectedDateFormatter,
                        onSelectDate = updatePickedDate
                    )
                }
                InkVerticalRuleLine(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight()
                        .padding(start = 12.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = SongDesignTokens.FabClearance.dp)
                ) {
                    item {
                        SelectedDateHeader(
                            currentPickedDate = currentPickedDate,
                            selectedDateFormatter = selectedDateFormatter,
                            context = context,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    selectedDayOccurrenceItems(
                        selectedEvents = selectedEvents,
                        selectedDate = selectedDate,
                        onEventClick = onEventClick,
                        onEventLongClick = onEventLongClick,
                        eventMenu = eventMenu,
                        emptyTextColor = colors.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = SongDesignTokens.FabClearance.dp)
            ) {
                item {
                    MonthCalendarHeader(
                        currentMonth = currentMonth,
                        currentMonthTitle = currentMonthTitle,
                        lunarMonthTitle = lunarMonthTitle,
                        showTodayJump = showTodayJump,
                        onPrevMonth = { showMonth(currentMonth.minusMonths(1)) },
                        onNextMonth = { showMonth(currentMonth.plusMonths(1)) },
                        onPickMonth = { showMonthPicker = true },
                        onJumpToToday = {
                            showMonth(YearMonth.from(selectedDate))
                            updatePickedDate(selectedDate)
                        }
                    )
                    MonthCalendarWeekdayRow(orderedWeekdays = orderedWeekdays, locale = locale)
                    InkRuleLine()
                    MonthCalendarPager(
                        pagerState = pagerState,
                        monthForPage = ::monthForPage,
                        currentMonth = currentMonth,
                        currentMonthEventsByDate = eventsByDate,
                        events = events,
                        firstDayOfWeek = firstDayOfWeek,
                        showLunarInCells = showLunarInCells,
                        currentPickedDate = currentPickedDate,
                        selectedDate = selectedDate,
                        selectedDateFormatter = selectedDateFormatter,
                        onSelectDate = updatePickedDate
                    )
                    SelectedDateHeader(
                        currentPickedDate = currentPickedDate,
                        selectedDateFormatter = selectedDateFormatter,
                        context = context,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                    )
                }
                selectedDayOccurrenceItems(
                    selectedEvents = selectedEvents,
                    selectedDate = selectedDate,
                    onEventClick = onEventClick,
                    onEventLongClick = onEventLongClick,
                    eventMenu = eventMenu,
                    emptyTextColor = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MonthCalendarHeader(
    currentMonth: YearMonth,
    currentMonthTitle: String,
    lunarMonthTitle: String?,
    showTodayJump: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onPickMonth: () -> Unit,
    onJumpToToday: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val todayActionDescription = stringResource(R.string.calendar_back_to_today)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrevMonth) {
            SongLineIcon(
                kind = SongLineIconKind.ChevronLeft,
                contentDescription = stringResource(R.string.calendar_prev_month),
                tint = colors.onBackground
            )
        }
        // Symmetrical 48dp slot balancing the right-side "今" button so the month title stays dead center.
        Spacer(Modifier.width(48.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(onClick = onPickMonth)
                .semantics {
                    role = Role.Button
                    contentDescription = currentMonthTitle
                    heading()
                }
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (lunarMonthTitle != null) {
                Text(
                    text = lunarMonthTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = currentMonthTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
            if (showTodayJump) {
                IconButton(
                    onClick = onJumpToToday,
                    modifier = Modifier.semantics { contentDescription = todayActionDescription }
                ) {
                    Text(
                        stringResource(R.string.calendar_today_short),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary
                    )
                }
            }
        }
        IconButton(onClick = onNextMonth) {
            SongLineIcon(
                kind = SongLineIconKind.ChevronRight,
                contentDescription = stringResource(R.string.calendar_next_month),
                tint = colors.onBackground
            )
        }
    }
}

@Composable
private fun MonthCalendarWeekdayRow(
    orderedWeekdays: List<DayOfWeek>,
    locale: Locale
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        orderedWeekdays.forEach { dayOfWeek ->
            val shortLabel = remember(dayOfWeek, locale) {
                dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
            }
            val fullLabel = remember(dayOfWeek, locale) {
                dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            }
            Text(
                text = shortLabel,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = fullLabel },
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MonthCalendarPager(
    pagerState: PagerState,
    monthForPage: (Int) -> YearMonth,
    currentMonth: YearMonth,
    currentMonthEventsByDate: Map<LocalDate, List<CalendarEventOccurrence>>,
    events: List<EventUiState>,
    firstDayOfWeek: DayOfWeek,
    showLunarInCells: Boolean,
    currentPickedDate: LocalDate,
    selectedDate: LocalDate,
    selectedDateFormatter: DateTimeFormatter,
    onSelectDate: (LocalDate) -> Unit
) {
    val customCategories = LocalCustomCategories.current
    val colors = MaterialTheme.colorScheme
    HorizontalPager(
        state = pagerState,
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) { page ->
        val month = monthForPage(page)
        val monthEventsByDate = remember(events, month, currentMonth, currentMonthEventsByDate) {
            if (month == currentMonth) currentMonthEventsByDate
            else calendarOccurrencesForMonth(events, month).groupBy { it.date }
        }
        val lunarLabelsByDate = remember(month, showLunarInCells) {
            if (!showLunarInCells) {
                emptyMap()
            } else {
                (1..month.lengthOfMonth()).associate { day ->
                    val date = month.atDay(day)
                    date to calendarLunarCellLabel(date)
                }
            }
        }
        val weeks = remember(month, firstDayOfWeek) {
            buildMonthCalendarWeeks(month, firstDayOfWeek)
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            weeks.forEachIndexed { index, week ->
                if (index > 0) InkRuleLine()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(Modifier.weight(1f).height(SongDesignTokens.CalendarCellMinHeight.dp))
                        } else {
                            val dayEvents = monthEventsByDate[date].orEmpty()
                            val isSelected = date == currentPickedDate
                            val isToday = date == selectedDate
                            val cellContent = calendarDayCellContent(date, dayEvents)
                            val eventCount = pluralStringResource(
                                R.plurals.calendar_day_event_count, dayEvents.size, dayEvents.size
                            )
                            val dayState = buildList {
                                if (isToday) add(stringResource(R.string.calendar_day_today))
                                if (isSelected) add(stringResource(R.string.calendar_day_selected))
                                add(eventCount)
                            }.joinToString(stringResource(R.string.calendar_day_state_separator))
                            val dayAccessibilityLabel = stringResource(
                                R.string.calendar_day_accessibility,
                                date.format(selectedDateFormatter),
                                dayState
                            )
                            val lunar = lunarLabelsByDate[date]
                            val bars = calendarCellBarCategories(dayEvents).map { category ->
                                HomeEventColorPolicy.categoryMarker(
                                    categoryColor(category, customCategories), colors.onBackground, colors.background
                                )
                            }
                            SongCalendarCell(
                                dayText = cellContent.dayText,
                                eventIndicatorText = cellContent.eventIndicatorText,
                                selected = isSelected,
                                today = isToday,
                                hasEvents = dayEvents.isNotEmpty(),
                                lunarText = lunar?.text,
                                lunarKind = lunar?.kind ?: SongLunarCellKind.Day,
                                eventBarColors = bars,
                                modifier = Modifier.weight(1f).semantics {
                                    contentDescription = dayAccessibilityLabel
                                },
                                onClick = { onSelectDate(date) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedDateHeader(
    currentPickedDate: LocalDate,
    selectedDateFormatter: DateTimeFormatter,
    context: Context,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(
                R.string.calendar_selected_date_events, currentPickedDate.format(selectedDateFormatter)
            ),
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = stringResource(
                R.string.calendar_selected_date_lunar, formatLunarDateString(currentPickedDate, context)
            ),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun LazyListScope.selectedDayOccurrenceItems(
    selectedEvents: List<CalendarEventOccurrence>,
    selectedDate: LocalDate,
    onEventClick: (Int) -> Unit,
    onEventLongClick: ((Int) -> Unit)?,
    eventMenu: @Composable (EventUiState) -> Unit,
    emptyTextColor: Color
) {
    if (selectedEvents.isEmpty()) {
        item {
            Text(
                text = stringResource(R.string.calendar_no_events),
                style = MaterialTheme.typography.bodyMedium,
                color = emptyTextColor
            )
        }
    } else {
        items(selectedEvents, key = { "${it.eventState.event.id}-${it.date}" }) { occurrence ->
            val eventId = occurrence.eventState.event.id
            Box {
                CalendarOccurrenceRow(
                    occurrence = occurrence,
                    today = selectedDate,
                    onClick = { onEventClick(eventId) },
                    onLongClick = onEventLongClick?.let { action -> { action(eventId) } }
                )
                eventMenu(occurrence.eventState)
            }
        }
    }
}

@Composable
private fun InkVerticalRuleLine(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = SongDesignTokens.RuleAlpha),
    thickness: Dp = SongDesignTokens.RuleLineWidth.dp
) {
    val pixel = with(LocalDensity.current) { 1.toDp() }
    Canvas(modifier.width(maxOf(thickness, pixel))) {
        drawLine(color, Offset(center.x, 0f), Offset(center.x, size.height), thickness.toPx())
    }
}
