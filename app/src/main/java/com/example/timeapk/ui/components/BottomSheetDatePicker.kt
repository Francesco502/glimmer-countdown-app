package com.example.timeapk.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.timeapk.R
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongFilterChip
import com.example.timeapk.ui.utils.eventDateToLocalDate
import com.example.timeapk.ui.utils.formatLunarDateString
import com.example.timeapk.ui.utils.formatDateWithWeekday
import com.nlf.calendar.Lunar
import com.nlf.calendar.LunarMonth
import com.nlf.calendar.LunarYear
import com.nlf.calendar.Solar
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@Composable
fun SongDateWheelPickerDialog(
    initialDateMillis: Long,
    onDismissRequest: () -> Unit,
    onConfirm: (Long, Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    initialIsLunar: Boolean = false,
    yearRange: IntRange = 1900..2100
) {
    val state = rememberDateWheelPickerState(
        initialDateMillis = initialDateMillis,
        initialIsLunar = initialIsLunar,
        yearRange = yearRange
    )
    val focusManager = LocalFocusManager.current

    SongWheelPickerDialog(
        title = title,
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirmClick@{
            focusManager.clearFocus()
            if (!state.validateAndSyncInputWheels()) {
                return@onConfirmClick
            }
            onConfirm(state.confirmedEpochMillis(), state.isLunarMode)
            onDismissRequest()
        },
        modifier = modifier,
        confirmEnabled = !state.isAnyWheelScrolling
    ) {
        DateWheelPickerBody(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongDateBottomSheetPicker(
    initialDateMillis: Long,
    onDismissRequest: () -> Unit,
    onConfirm: (Long, Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    initialIsLunar: Boolean = false,
    yearRange: IntRange = 1900..2100
) {
    val state = rememberDateWheelPickerState(
        initialDateMillis = initialDateMillis,
        initialIsLunar = initialIsLunar,
        yearRange = yearRange
    )
    val focusManager = LocalFocusManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DateWheelPickerBody(state = state)
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SongDialogButton(
                    text = stringResource(R.string.date_picker_cancel),
                    onClick = onDismissRequest
                )
                Spacer(modifier = Modifier.width(8.dp))
                SongDialogButton(
                    text = stringResource(R.string.date_picker_ok),
                    enabled = !state.isAnyWheelScrolling,
                    emphasized = true,
                    onClick = onConfirmClick@{
                        focusManager.clearFocus()
                        if (!state.validateAndSyncInputWheels()) {
                            return@onConfirmClick
                        }
                        onConfirm(state.confirmedEpochMillis(), state.isLunarMode)
                        onDismissRequest()
                    }
                )
            }
        }
    }
}

private class DateWheelPickerState(
    initialDate: LocalDate,
    initialIsLunar: Boolean,
    val yearRange: IntRange,
    private val invalidDateInputMessage: String
) {
    var selectedDate by mutableStateOf(initialDate)
    var isLunarMode by mutableStateOf(initialIsLunar)
    var yearInput by mutableStateOf(initialDate.year.toString())
    var monthInput by mutableStateOf(initialDate.monthValue.toString().padStart(2, '0'))
    var dayInput by mutableStateOf(initialDate.dayOfMonth.toString().padStart(2, '0'))
    var lunarYearInput by mutableStateOf(initialDate.year.toString())
    var solarInputError by mutableStateOf<String?>(null)
    var lunarInputError by mutableStateOf<String?>(null)
    var isYearPickerScrolling by mutableStateOf(false)
    var isMonthPickerScrolling by mutableStateOf(false)
    var isDayPickerScrolling by mutableStateOf(false)

    val isAnyWheelScrolling: Boolean
        get() = isYearPickerScrolling || isMonthPickerScrolling || isDayPickerScrolling

    fun syncInputFields(date: LocalDate = selectedDate) {
        yearInput = date.year.toString()
        monthInput = date.monthValue.toString().padStart(2, '0')
        dayInput = date.dayOfMonth.toString().padStart(2, '0')
    }

    fun commitSolarDate(year: Int, month: Int, day: Int) {
        val safeMonth = month.coerceIn(1, 12)
        val ym = YearMonth.of(year.coerceIn(yearRange), safeMonth)
        val updated = LocalDate.of(ym.year, ym.monthValue, day.coerceIn(1, ym.lengthOfMonth()))
        selectedDate = updated
        syncInputFields(updated)
        solarInputError = null
        lunarInputError = null
    }

    private fun lunarToSolarDate(year: Int, month: Int, day: Int): LocalDate? {
        val requestedMonthObj = try {
            LunarMonth.fromYm(year, month)
        } catch (_: Throwable) {
            null
        }
        val effectiveMonth = if (requestedMonthObj == null && month < 0) {
            kotlin.math.abs(month)
        } else {
            month
        }
        val monthObj = requestedMonthObj ?: try {
            LunarMonth.fromYm(year, effectiveMonth)
        } catch (_: Throwable) {
            null
        }
        val safeDay = if (monthObj != null) {
            day.coerceIn(1, monthObj.dayCount)
        } else {
            day.coerceAtLeast(1)
        }
        val solar = try {
            Lunar.fromYmd(year, effectiveMonth, safeDay).solar
        } catch (_: Throwable) {
            return null
        }
        return runCatching {
            LocalDate.of(solar.year, solar.month, solar.day)
        }.getOrNull()
    }

    fun commitLunarDate(year: Int, month: Int, day: Int): Boolean {
        val updated = lunarToSolarDate(year, month, day) ?: return false
        selectedDate = updated
        syncInputFields(updated)
        lunarYearInput = year.toString()
        solarInputError = null
        lunarInputError = null
        return true
    }

    fun validateAndSyncInputWheels(): Boolean {
        if (isLunarMode) {
            val currentLunar = try {
                Solar.fromYmd(selectedDate.year, selectedDate.monthValue, selectedDate.dayOfMonth).lunar
            } catch (_: Throwable) {
                null
            }
            val targetYear = lunarYearInput.toIntOrNull()
            val targetMonth = currentLunar?.month ?: selectedDate.monthValue
            val targetDay = currentLunar?.day ?: selectedDate.dayOfMonth
            if (targetYear == null || targetYear !in yearRange ||
                !commitLunarDate(targetYear, targetMonth, targetDay)
            ) {
                lunarInputError = invalidDateInputMessage
                return false
            }
            return true
        }

        val parsedDate = parseSolarDateInput(yearInput, monthInput, dayInput, yearRange)
        if (parsedDate == null) {
            solarInputError = invalidDateInputMessage
            return false
        }
        selectedDate = parsedDate
        syncInputFields(parsedDate)
        solarInputError = null
        return true
    }

    fun confirmedEpochMillis(): Long = selectedDate
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
}

@Composable
private fun rememberDateWheelPickerState(
    initialDateMillis: Long,
    initialIsLunar: Boolean,
    yearRange: IntRange
): DateWheelPickerState {
    val initialDate = remember(initialDateMillis) {
        eventDateToLocalDate(initialDateMillis)
    }
    val invalidDateInputMessage = stringResource(R.string.date_picker_invalid_input)
    return remember(initialDate, initialIsLunar, yearRange, invalidDateInputMessage) {
        DateWheelPickerState(
            initialDate = initialDate,
            initialIsLunar = initialIsLunar,
            yearRange = yearRange,
            invalidDateInputMessage = invalidDateInputMessage
        )
    }
}

@Composable
private fun DateWheelPickerBody(
    state: DateWheelPickerState
) {
    val focusManager = LocalFocusManager.current
    val yearRange = state.yearRange
    val years = remember(yearRange.first, yearRange.last) { yearRange.toList() }
    val solarMonths = remember { (1..12).toList() }
    val daysInMonth = remember(state.selectedDate.year, state.selectedDate.monthValue) {
        YearMonth.of(state.selectedDate.year, state.selectedDate.monthValue).lengthOfMonth()
    }
    val solarDays = remember(daysInMonth) { (1..daysInMonth).toList() }
    val currentLunar: Lunar? = remember(state.selectedDate) {
        try {
            Solar.fromYmd(
                state.selectedDate.year,
                state.selectedDate.monthValue,
                state.selectedDate.dayOfMonth
            ).lunar
        } catch (_: Throwable) {
            null
        }
    }
    val lunarMonths = remember(currentLunar?.year) {
        currentLunar?.let { lunar ->
            try {
                @Suppress("UNCHECKED_CAST")
                (LunarYear.fromYear(lunar.year).monthsInYear as List<LunarMonth>).map { it.month }
            } catch (_: Throwable) {
                emptyList()
            }
        } ?: emptyList()
    }
    val lunarDayCount = remember(currentLunar?.year, currentLunar?.month) {
        currentLunar?.let { lunar ->
            try {
                LunarMonth.fromYm(lunar.year, lunar.month).dayCount
            } catch (_: Throwable) {
                0
            }
        } ?: 0
    }
    val lunarDays = remember(lunarDayCount) {
        if (lunarDayCount <= 0) emptyList() else (1..lunarDayCount).toList()
    }
    val monthItems = if (state.isLunarMode && currentLunar != null && lunarMonths.isNotEmpty()) {
        lunarMonths
    } else {
        solarMonths
    }
    val dayItems = if (state.isLunarMode && currentLunar != null && lunarDays.isNotEmpty()) {
        lunarDays
    } else {
        solarDays
    }
    val lunarMonthSuffix = stringResource(R.string.lunar_month_suffix)
    val isEnglish = LocalConfiguration.current.locales[0].language == "en"
    val leapMonthValue = lunarMonths.firstOrNull { it < 0 }
    val leapMonthEnglishLabel = leapMonthValue?.let {
        stringResource(R.string.lunar_leap_month_number_format, kotlin.math.abs(it))
    }
    val lunarMonthLabels = remember(currentLunar?.year, lunarMonths, lunarMonthSuffix, isEnglish, leapMonthEnglishLabel) {
        val lunar = currentLunar
        if (lunar == null || lunarMonths.isEmpty()) {
            emptyMap()
        } else {
            lunarMonths.associateWith { value ->
                if (isEnglish) {
                    if (value < 0) leapMonthEnglishLabel ?: "Leap ${kotlin.math.abs(value)}"
                    else value.toString().padStart(2, '0')
                } else {
                    try {
                        Lunar.fromYmd(lunar.year, value, 1).monthInChinese + lunarMonthSuffix
                    } catch (_: Throwable) {
                        value.toString()
                    }
                }
            }
        }
    }
    val lunarDayLabels = remember(currentLunar?.year, currentLunar?.month, lunarDays, isEnglish) {
        val lunar = currentLunar
        if (lunar == null || lunarDays.isEmpty()) {
            emptyMap()
        } else {
            lunarDays.associateWith { value ->
                if (isEnglish) {
                    value.toString().padStart(2, '0')
                } else {
                    try {
                        Lunar.fromYmd(lunar.year, lunar.month, value).dayInChinese
                    } catch (_: Throwable) {
                        value.toString()
                    }
                }
            }
        }
    }

    fun monthLabel(value: Int): String {
        return if (!state.isLunarMode || currentLunar == null || lunarMonths.isEmpty()) {
            value.toString().padStart(2, '0')
        } else {
            lunarMonthLabels[value] ?: value.toString()
        }
    }

    fun dayLabel(value: Int): String {
        return if (!state.isLunarMode || currentLunar == null || lunarDays.isEmpty()) {
            value.toString().padStart(2, '0')
        } else {
            lunarDayLabels[value] ?: value.toString()
        }
    }

    val selectedWheelYear = if (state.isLunarMode && currentLunar != null) {
        currentLunar.year.coerceIn(yearRange)
    } else {
        state.selectedDate.year.coerceIn(yearRange)
    }
    val selectedWheelMonth = if (state.isLunarMode && currentLunar != null) {
        currentLunar.month.takeIf { it in monthItems } ?: monthItems.first()
    } else {
        state.selectedDate.monthValue.takeIf { it in monthItems } ?: monthItems.first()
    }
    val selectedWheelDay = if (state.isLunarMode && currentLunar != null) {
        currentLunar.day.takeIf { it in dayItems } ?: dayItems.first()
    } else {
        state.selectedDate.dayOfMonth.takeIf { it in dayItems } ?: dayItems.first()
    }

    LaunchedEffect(state.isLunarMode, currentLunar?.year) {
        if (state.isLunarMode) {
            state.lunarYearInput = currentLunar?.year?.toString() ?: state.selectedDate.year.toString()
            state.lunarInputError = null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SongFilterChip(
            selected = !state.isLunarMode,
            onClick = {
                state.isLunarMode = false
                state.solarInputError = null
                state.lunarInputError = null
                state.syncInputFields()
            },
            label = stringResource(R.string.solar_calendar)
        )
        SongFilterChip(
            selected = state.isLunarMode,
            onClick = {
                state.isLunarMode = true
                state.lunarYearInput = currentLunar?.year?.toString() ?: state.selectedDate.year.toString()
                state.solarInputError = null
                state.lunarInputError = null
            },
            label = stringResource(R.string.lunar_calendar)
        )
    }

    if (!state.isLunarMode) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DatePartField(
                label = stringResource(R.string.date_part_year),
                value = state.yearInput,
                onValueChange = { new ->
                    state.solarInputError = null
                    state.yearInput = new.filter { it.isDigit() }.take(4)
                },
                onDone = {
                    focusManager.clearFocus()
                    state.validateAndSyncInputWheels()
                },
                isError = state.solarInputError != null,
                modifier = Modifier.weight(1.4f)
            )
            DatePartField(
                label = stringResource(R.string.date_part_month),
                value = state.monthInput,
                onValueChange = { new ->
                    state.solarInputError = null
                    state.monthInput = new.filter { it.isDigit() }.take(2)
                },
                onDone = {
                    focusManager.clearFocus()
                    state.validateAndSyncInputWheels()
                },
                isError = state.solarInputError != null,
                modifier = Modifier.weight(1f)
            )
            DatePartField(
                label = stringResource(R.string.date_part_day),
                value = state.dayInput,
                onValueChange = { new ->
                    state.solarInputError = null
                    state.dayInput = new.filter { it.isDigit() }.take(2)
                },
                onDone = {
                    focusManager.clearFocus()
                    state.validateAndSyncInputWheels()
                },
                isError = state.solarInputError != null,
                modifier = Modifier.weight(1f)
            )
        }
        state.solarInputError?.let { errorMessage ->
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DatePartField(
                label = stringResource(R.string.date_part_year),
                value = state.lunarYearInput,
                onValueChange = { new ->
                    state.lunarInputError = null
                    state.lunarYearInput = new.filter { it.isDigit() }.take(4)
                },
                onDone = {
                    focusManager.clearFocus()
                    state.validateAndSyncInputWheels()
                },
                isError = state.lunarInputError != null,
                modifier = Modifier.weight(1.4f)
            )
            Text(
                text = currentLunar?.let { lunar ->
                    "${monthLabel(lunar.month)} ${dayLabel(lunar.day)}"
                }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(2f)
            )
        }
        state.lunarInputError?.let { errorMessage ->
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }

    val dateContext = LocalContext.current
    Text(
        text = if (state.isLunarMode) formatDateWithWeekday(state.selectedDate, dateContext)
        else formatLunarDateString(state.selectedDate, dateContext),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SnapWheelPicker(
            items = years,
            selectedItem = selectedWheelYear,
            accessibilityLabel = stringResource(R.string.date_part_year),
            onItemSelected = { year ->
                if (state.isLunarMode && currentLunar != null) {
                    state.commitLunarDate(year, selectedWheelMonth, selectedWheelDay)
                } else {
                    state.commitSolarDate(year, state.selectedDate.monthValue, state.selectedDate.dayOfMonth)
                }
            },
            onScrollStateChanged = { state.isYearPickerScrolling = it },
            modifier = Modifier.weight(1.4f),
            itemLabel = { it.toString() }
        )
        SnapWheelPicker(
            items = monthItems,
            selectedItem = selectedWheelMonth,
            accessibilityLabel = stringResource(R.string.date_part_month),
            onItemSelected = { month ->
                if (state.isLunarMode && currentLunar != null) {
                    state.commitLunarDate(selectedWheelYear, month, selectedWheelDay)
                } else {
                    state.commitSolarDate(state.selectedDate.year, month, state.selectedDate.dayOfMonth)
                }
            },
            onScrollStateChanged = { state.isMonthPickerScrolling = it },
            modifier = Modifier.weight(1f),
            itemLabel = { monthLabel(it) }
        )
        SnapWheelPicker(
            items = dayItems,
            selectedItem = selectedWheelDay,
            accessibilityLabel = stringResource(R.string.date_part_day),
            onItemSelected = { day ->
                if (state.isLunarMode && currentLunar != null) {
                    state.commitLunarDate(selectedWheelYear, selectedWheelMonth, day)
                } else {
                    state.commitSolarDate(state.selectedDate.year, state.selectedDate.monthValue, day)
                }
            },
            onScrollStateChanged = { state.isDayPickerScrolling = it },
            modifier = Modifier.weight(1f),
            itemLabel = { dayLabel(it) }
        )
    }
}

@Composable
private fun DatePartField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                onDone()
                focusManager.clearFocus()
            }
        ),
        isError = isError,
        shape = MaterialTheme.shapes.small,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong),
            disabledIndicatorColor = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft)
        ),
        modifier = modifier.onFocusChanged { state ->
            val nowFocused = state.isFocused
            if (hasFocus && !nowFocused) {
                onDone()
            }
            hasFocus = nowFocused
        }
    )
}

internal fun parseSolarDateInput(
    yearInput: String,
    monthInput: String,
    dayInput: String,
    yearRange: IntRange
): LocalDate? {
    val year = yearInput.toIntOrNull() ?: return null
    val month = monthInput.toIntOrNull() ?: return null
    val day = dayInput.toIntOrNull() ?: return null
    if (year !in yearRange || month !in 1..12) return null

    val yearMonth = runCatching { YearMonth.of(year, month) }.getOrNull() ?: return null
    if (day !in 1..yearMonth.lengthOfMonth()) return null

    return LocalDate.of(year, month, day)
}
