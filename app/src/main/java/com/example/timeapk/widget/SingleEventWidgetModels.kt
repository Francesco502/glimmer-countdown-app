package com.example.timeapk.widget

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import com.example.timeapk.R
import com.example.timeapk.data.CATEGORY_BIRTHDAY
import com.example.timeapk.data.REPEAT_NONE
import com.example.timeapk.ui.common.solveSingleLineFontSizeSp
import com.example.timeapk.ui.home.EventUiState
import com.example.timeapk.ui.home.getMilestoneLabel
import com.example.timeapk.ui.home.pickNearestUpcomingEvent
import com.example.timeapk.ui.utils.DATE_FORMAT_DASH
import com.example.timeapk.ui.utils.DisplayModes
import com.example.timeapk.ui.utils.eventDateToLocalDate
import com.example.timeapk.ui.utils.formatBetweenAsYMD
import com.example.timeapk.ui.utils.formatDays
import com.example.timeapk.ui.utils.getAvailableDisplayModes
import com.example.timeapk.ui.utils.getDisplayDateFormatter
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 单事件小组件选中“跟随最近事件”时保存的值。 */
const val SINGLE_EVENT_FOLLOW_NEAREST = -1

/** 单事件小组件渲染所需的文字；与 RemoteViews 解耦，便于测试。 */
internal data class SingleEventWidgetText(
    val eventId: Int,
    val title: String,
    val label: String,
    val number: String,
    val unit: String,
    val dateText: String,
    val isToday: Boolean
)

internal object SingleEventWidgetPolicy {
    private val SINGLE_EVENT_DISPLAY_MODES = listOf(
        DisplayModes.UNTIL_DAYS,
        DisplayModes.UNTIL_YMD,
        DisplayModes.PAST_DAYS,
        DisplayModes.MILESTONE
    )

    /** 选中的事件已被删除时回落到最近事件；没有任何事件时返回 null。 */
    fun resolveTarget(
        states: List<EventUiState>,
        selectedEventId: Int,
        today: LocalDate,
        pinnedEventIds: List<Int>
    ): EventUiState? {
        val active = states.filterNot { it.event.isArchived }
        if (selectedEventId != SINGLE_EVENT_FOLLOW_NEAREST) {
            active.firstOrNull { it.event.id == selectedEventId }?.let { return it }
        }
        return pickNearestUpcomingEvent(active, today, pinnedEventIds)
            ?: active.maxByOrNull { it.nextOccurrenceDate }
    }

    fun availableDisplayModes(
        state: EventUiState,
        showMilestone: Boolean = true,
        today: LocalDate = LocalDate.now()
    ): List<Int> {
        val supported = getAvailableDisplayModes(state, showMilestone, today)
            .filter { it in SINGLE_EVENT_DISPLAY_MODES }
        return supported.ifEmpty {
            listOf(if (state.isPast) DisplayModes.PAST_DAYS else DisplayModes.UNTIL_DAYS)
        }
    }

    fun resolveDisplayMode(
        state: EventUiState,
        requestedMode: Int?,
        showMilestone: Boolean = true,
        today: LocalDate = LocalDate.now()
    ): Int {
        val defaultMode = if (state.isPast) DisplayModes.PAST_DAYS else DisplayModes.UNTIL_DAYS
        if (requestedMode == null) return defaultMode
        val available = availableDisplayModes(state, showMilestone, today)
        return if (requestedMode in available) requestedMode else available.firstOrNull() ?: defaultMode
    }

    fun nextDisplayMode(
        state: EventUiState,
        currentMode: Int?,
        showMilestone: Boolean = true,
        today: LocalDate = LocalDate.now()
    ): Int {
        val available = availableDisplayModes(state, showMilestone, today)
        val resolvedCurrent = resolveDisplayMode(state, currentMode, showMilestone, today)
        val index = available.indexOf(resolvedCurrent)
        return available[(index + 1) % available.size]
    }

    fun buildText(
        context: Context,
        state: EventUiState,
        dateFormatMode: Int = 0,
        displayMode: Int? = null,
        showMilestone: Boolean = true,
        today: LocalDate = LocalDate.now()
    ): SingleEventWidgetText {
        val locale = context.resources.configuration.locales[0]
        val isRepeating = state.event.repeatType != REPEAT_NONE
        val isToday = state.daysRemaining == 0L && !state.isPast
        val dateText = if (dateFormatMode == DATE_FORMAT_DASH) {
            state.nextOccurrenceDate.format(getDisplayDateFormatter(DATE_FORMAT_DASH))
        } else {
            val datePattern = context.getString(R.string.calendar_selected_date_pattern)
            state.nextOccurrenceDate.format(DateTimeFormatter.ofPattern(datePattern, locale))
        }
        val resolvedMode = resolveDisplayMode(state, displayMode, showMilestone, today)
        if (isToday && resolvedMode != DisplayModes.PAST_DAYS && resolvedMode != DisplayModes.MILESTONE) {
            return SingleEventWidgetText(
                eventId = state.event.id,
                title = state.event.title,
                label = "",
                number = context.getString(
                    if (state.event.category == CATEGORY_BIRTHDAY) R.string.widget_birthday_today else R.string.widget_today_compact
                ),
                unit = "",
                dateText = dateText,
                isToday = true
            )
        }
        return when (resolvedMode) {
            DisplayModes.UNTIL_YMD -> {
                val days = if (isRepeating) state.daysLeft else state.daysRemaining
                SingleEventWidgetText(
                    eventId = state.event.id,
                    title = state.event.title,
                    label = context.getString(R.string.days_until_label),
                    number = formatBetweenAsYMD(today, today.plusDays(days), locale),
                    unit = "",
                    dateText = dateText,
                    isToday = false
                )
            }
            DisplayModes.PAST_DAYS -> {
                val days = if (isRepeating) state.daysPassed else state.daysElapsed
                val dayCount = days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                SingleEventWidgetText(
                    eventId = state.event.id,
                    title = state.event.title,
                    label = context.getString(R.string.days_past_label),
                    number = formatDays(days, locale),
                    unit = context.resources.getQuantityString(R.plurals.days_unit, dayCount),
                    dateText = dateText,
                    isToday = false
                )
            }
            DisplayModes.MILESTONE -> {
                val days = state.nextMilestoneDays ?: 0L
                val dayCount = days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                val milestoneName = state.nextMilestoneValue?.let {
                    getMilestoneLabel(context, it, state.nextMilestoneReason, state.nextMilestoneYears)
                }
                val label = if (milestoneName != null) {
                    context.getString(R.string.home_until_milestone, milestoneName)
                } else {
                    context.getString(R.string.days_until_label)
                }
                SingleEventWidgetText(
                    eventId = state.event.id,
                    title = state.event.title,
                    label = label,
                    number = formatDays(days, locale),
                    unit = context.resources.getQuantityString(R.plurals.days_unit, dayCount),
                    dateText = dateText,
                    isToday = false
                )
            }
            else -> {
                val days = when {
                    state.isPast -> if (isRepeating) state.daysPassed else state.daysElapsed
                    isRepeating -> state.daysLeft
                    else -> state.daysRemaining
                }
                val dayCount = days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                SingleEventWidgetText(
                    eventId = state.event.id,
                    title = state.event.title,
                    label = context.getString(if (state.isPast) R.string.days_past_label else R.string.days_until_label),
                    number = formatDays(days, locale),
                    unit = context.resources.getQuantityString(R.plurals.days_unit, dayCount),
                    dateText = dateText,
                    isToday = false
                )
            }
        }
    }

    fun containerPaddingDp(widthDp: Int, heightDp: Int): Int {
        val minSide = minOf(widthDp, heightDp)
        return when {
            minSide <= 100 -> 6
            minSide < 160 -> 12
            else -> 16
        }
    }

    fun titleMaxLines(widthDp: Int, heightDp: Int): Int =
        if (minOf(widthDp, heightDp) <= 100) 1 else 2

    fun labelTextSp(widthDp: Int, heightDp: Int, fontScale: Float): Float {
        val minSide = minOf(widthDp, heightDp)
        val base = if (minSide <= 100) 9.5f else if (minSide < 160) 11f else 12f
        val max = if (minSide <= 100) 11f else if (minSide < 160) 14f else 16f
        return (base * fontScale).coerceIn(8.5f, max)
    }

    fun dateTextSp(widthDp: Int, heightDp: Int, fontScale: Float): Float {
        val minSide = minOf(widthDp, heightDp)
        val base = if (minSide < 160) 10.5f else 11f
        val max = if (minSide < 160) 13f else 15f
        return (base * fontScale).coerceIn(8.5f, max)
    }

    fun fitTitleTextSp(
        context: Context,
        title: String,
        widthDp: Int,
        heightDp: Int,
        paddingDp: Int,
        fontScale: Float
    ): Float {
        val minSide = minOf(widthDp, heightDp)
        val base = if (minSide <= 100) 11f else if (minSide < 160) 13f else 14f
        val maxSp = (base * fontScale).coerceAtMost(
            when {
                minSide <= 100 -> 12.5f
                minSide < 160 -> 16f
                else -> 21f
            }
        )
        val minSp = if (minSide <= 100) 9f else 10.5f
        if (title.isBlank()) return maxSp.coerceAtLeast(minSp)
        val metrics = context.resources.displayMetrics
        val maxLines = titleMaxLines(widthDp, heightDp)
        val availableWidth = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            (widthDp - 2 * paddingDp).coerceAtLeast(24).toFloat(),
            metrics
        )
        val lineBudget = availableWidth * maxLines * 0.92f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        return solveSingleLineFontSizeSp(maxSp.coerceAtLeast(minSp), minSp) { candidateSp ->
            paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, candidateSp, metrics)
            paint.measureText(title) <= lineBudget
        }
    }

    /** 数字字号随宽度和高度格数变化；1×1 只保留数字与标题。 */
    fun numberTextSp(widthDp: Int, heightDp: Int): Float = when {
        widthDp < 120 || heightDp < 100 -> 28f
        widthDp < 200 -> 36f
        else -> 44f
    }

    fun fitNumberTextSp(
        context: Context,
        numberText: String,
        unitText: String,
        widthDp: Int,
        heightDp: Int,
        fontScale: Float,
        paddingDp: Float = containerPaddingDp(widthDp, heightDp).toFloat()
    ): Float {
        val resources = context.resources
        val metrics = resources.displayMetrics
        val paddingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, paddingDp, metrics)
        val availableWidth = (
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, widthDp.toFloat(), metrics) -
                2 * paddingPx
            ).coerceAtLeast(1f)
        val gapPx = if (unitText.isEmpty()) 0f else TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 3f, metrics)
        val unitPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f * fontScale, metrics)
        }
        val unitWidth = if (unitText.isEmpty()) 0f else gapPx + unitPaint.measureText(unitText)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.SERIF }
        fun fits(sizeSp: Float): Boolean {
            paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
            return paint.measureText(numberText) + unitWidth <= availableWidth - 1f
        }
        val maximum = numberTextSp(widthDp, heightDp) * fontScale
        if (fits(maximum)) return maximum
        val minimum = if (widthDp < 100) 10f else 12f
        if (!fits(minimum)) return minimum
        var low = minimum
        var high = maximum
        repeat(12) {
            val candidate = (low + high) / 2f
            if (fits(candidate)) low = candidate else high = candidate
        }
        return low.coerceIn(minimum, maximum)
    }

    fun todayTextSp(
        context: Context,
        text: String,
        widthDp: Int,
        heightDp: Int,
        fontScale: Float,
        paddingDp: Float = containerPaddingDp(widthDp, heightDp).toFloat()
    ): Float {
        val resources = context.resources
        val metrics = resources.displayMetrics
        val paddingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, paddingDp, metrics)
        val availableWidth = (
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, widthDp.toFloat(), metrics) -
                2 * paddingPx
            ).coerceAtLeast(1f)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.SERIF }
        fun fits(sizeSp: Float): Boolean {
            paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
            return paint.measureText(text) <= availableWidth - 1f
        }
        val maximum = numberTextSp(widthDp, heightDp) * fontScale
        if (fits(maximum)) return maximum
        var low = 0f
        var high = maximum
        repeat(12) {
            val candidate = (low + high) / 2f
            if (fits(candidate)) low = candidate else high = candidate
        }
        return low.coerceAtLeast(1f)
    }

    fun showsDate(widthDp: Int, heightDp: Int): Boolean = widthDp >= 120 && heightDp >= 100
}
