package com.example.timeapk.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HomeInteractionPolicyTest {
    @Test
    fun emptyStateFirstEventCtaIsTheOnlyAccessibleAddAction() {
        val source = readSource("ui/home/HomeScreen.kt")
        val emptyState = source.substringAfter("private fun EmptyState(")
            .substringBefore("@OptIn(ExperimentalFoundationApi::class)")
        val firstEvent = emptyState.substringAfter("HomeEmptyStateKind.FirstEvent ->")
            .substringBefore("HomeEmptyStateKind.NoMatches ->")

        assertTrue(firstEvent.contains("Surface("))
        assertTrue(firstEvent.contains("onClick = onFirstEventClick"))
        assertTrue(firstEvent.contains(".fillMaxWidth()"))
        assertTrue(firstEvent.contains(".heightIn(min = 48.dp)"))
        assertTrue(firstEvent.contains("role = Role.Button"))
        assertTrue(firstEvent.contains("stringResource(R.string.home_empty_first_event_cta)"))
        assertTrue(firstEvent.contains("contentDescription = firstEventCta"))
        assertTrue(firstEvent.contains("kind = SongLineIconKind.Add"))
        assertTrue(firstEvent.contains("contentDescription = null"))
        assertFalse(firstEvent.contains(".clickable("))
    }

    @Test
    fun homeEmptyStateUsesUnfilteredCalendarEventsAndClearsEveryActiveConstraintForNoMatches() {
        val source = readSource("ui/home/HomeScreen.kt")
        val screen = source.substringAfter("fun HomeScreen(")
            .substringBefore("@Composable\ninternal fun HomeDisplayModeSegmentedControl")

        assertTrue(screen.contains("resolveHomeEmptyStateKind(unfilteredCalendarUiState.isEmpty())"))
        assertTrue(screen.contains("viewModel.updateSearchQuery(\"\")"))
        assertTrue(screen.contains("viewModel.updateFilterType(FilterType.All)"))
        assertTrue(screen.contains("timelineFocus = null"))
        assertTrue(screen.contains("kind = emptyStateKind"))
        assertTrue(screen.contains("onClearConstraints = clearEmptyStateConstraints"))
    }

    @Test
    fun homeOmitsBottomAddForFirstEventButKeepsItForNoMatches() {
        val source = readSource("ui/home/HomeScreen.kt")
        val fab = source.substringAfter("floatingActionButton = {")
            .substringBefore("    ) { innerPadding ->")

        assertTrue(fab.contains("emptyStateKind != HomeEmptyStateKind.FirstEvent"))
        assertTrue(fab.contains("HomeAddButton("))
        assertTrue(fab.contains("else navigateToItemEntry"))
        assertTrue(source.contains("internal fun HomeAddButton("))
    }


    @Test
    fun homeCardDragSortEnabled_isEnabledOnlyForCustomSort() {
        assertTrue(homeCardDragSortEnabled(SortType.Custom))
        assertFalse(homeCardDragSortEnabled(SortType.ByDays))
        assertFalse(homeCardDragSortEnabled(SortType.ByDate))
    }

    @Test
    fun customReorderOnlyMovesUnpinnedEventsInsideTheirSection() {
        assertTrue(homeReorderAllowed(2, 3, listOf(1)))
        assertFalse(homeReorderAllowed(1, 2, listOf(1)))
        assertFalse(homeReorderAllowed(2, 1, listOf(1)))
        assertFalse(homeReorderAllowed(2, 2, listOf(1)))
    }

    @Test
    fun rowsOwnLongPressDragAndTheListOnlyHostsTheReorderState() {
        val source = readSource("ui/home/HomeScreen.kt")
        val listBlock = source.substringAfter("LazyColumn(\n                                    state = reorderState.listState")
            .substringBefore("items(orderedList")

        assertTrue(listBlock.contains("Modifier.reorderable(reorderState)"))
        assertFalse(listBlock.contains("detectReorderAfterLongPress"))
    }

    @Test
    fun homeCardsFillTheRowWithoutADedicatedReorderRail() {
        val source = readSource("ui/home/HomeScreen.kt")
        val itemBlock = source
            .substringAfter("items(orderedList")
            .substringBefore("// Compose 1.6's Popup handles legacy Back key events.")

        assertFalse(itemBlock.contains("Modifier.padding(end = 48.dp)"))
        assertFalse(itemBlock.contains("R.string.cd_reorder_event"))
        assertFalse(itemBlock.contains("kind = SongLineIconKind.More"))
        assertTrue(itemBlock.contains("detectReorderAfterLongPress(reorderState)"))
    }

    @Test
    fun homeScreenKeepsTimelineDigestInActionMenuAndRemovesMonthHighlights() {
        val source = readSource("ui/home/HomeScreen.kt")

        assertTrue(source.contains("HomeOverflowActionMenu("))
        assertFalse(source.contains("HomeTimelineDigestRow("))
        assertFalse(source.contains("MonthHighlightsSection("))
        assertTrue(source.contains("buildHomeTimelineDigest("))
        assertTrue(source.contains("filterEventsForTimelineBucket("))
        assertFalse(source.contains("monthHighlightsForOccurrences("))
    }

    @Test
    fun homeListItemUsesSharedLedgerStyle() {
        val source = readSource("ui/home/HomeScreen.kt")
        val listItemSource = source
            .substringAfter("internal fun EventListItem(")
            .substringBefore("internal fun MonthCalendarView(")

        assertTrue(listItemSource.contains("EventLedgerRow("))
        assertTrue(listItemSource.contains("compact = true, onToggle = onToggleTime"))
        assertFalse(listItemSource.contains("val metaLine = buildList"))
        assertFalse(listItemSource.contains("val supportLine = buildList"))
        assertFalse(listItemSource.contains("dateLine = targetLocalDate.format(dateFormatter)"))
    }

    @Test
    fun homeCardViewKeepsCategoryRepeatAndReminderOnOneAuxiliaryLine() {
        val source = readSource("ui/home/HomeScreen.kt")
        val cardSource = source
            .substringAfter("fun EventCard(")
            .substringBefore("internal fun EventListItem(")

        assertTrue(cardSource.contains("val cardAuxiliaryLine = eventAuxiliaryText("))
        assertTrue(cardSource.contains("eventState.event.category"))
        assertTrue(cardSource.contains("eventState.event.repeatType"))
        assertTrue(cardSource.contains("eventState.event.remindEnabled"))
        assertTrue(cardSource.contains("R.string.field_remind"))
        assertFalse(cardSource.contains("cardSupportLine"))
    }

    @Test
    fun homeCardKeepsMultilineTitlesInStackedLayouts() {
        val source = readSource("ui/home/HomeScreen.kt")
        val cardSource = source
            .substringAfter("fun EventCard(")
            .substringBefore("internal fun EventListItem(")

        assertTrue(cardSource.contains("val titleMaxLines = homeCardTitleMaxLines(LocalDensity.current.fontScale)"))
        assertTrue(cardSource.contains("maxLines = if (stacked) maxOf(2, titleMaxLines) else titleMaxLines"))
        assertTrue(cardSource.contains("overflow = TextOverflow.Ellipsis"))
    }

    @Test
    fun categoryInkSurfacesEventColorPolicyAcrossCardsListAndCalendar() {
        val source = readSource("ui/home/HomeScreen.kt")
        val cardSource = source.substringAfter("fun EventCard(")
            .substringBefore("internal fun EventListItem(")
        val listSource = source.substringAfter("private fun EventLedgerRow(")
            .substringBefore("internal fun MonthCalendarView(")
        val monthSource = source.substringAfter("internal fun MonthCalendarView(")

        assertTrue(cardSource.contains("event.colorHex"))
        assertTrue(cardSource.contains("parseEventColorOrFallback"))
        assertTrue(cardSource.contains("HomeEventColorPolicy.categoryMarker("))
        assertTrue(listSource.contains("HomeEventColorPolicy.categoryMarker("))
        assertTrue(listSource.contains(".background(marker, CircleShape)"))
        assertTrue(monthSource.contains("HomeEventColorPolicy.categoryMarker("))
        assertTrue(monthSource.contains("eventBarColors = bars"))
    }

    @Test
    fun homeTimeToggleTargetsExposeAccessibleButtonSemantics() {
        val source = readSource("ui/home/HomeScreen.kt")
        val toggle = source.substringAfter("private fun Modifier.timeToggle(")
            .substringBefore("private fun CardCountdown(")
        val cardTime = source.substringAfter("private fun CardCountdown(")
            .substringBefore("internal fun EventListItem(")
        assertTrue(toggle.contains("R.string.cd_toggle_date_delta_display"))
        assertTrue(toggle.contains("clickable(role = Role.Button"))
        assertTrue(toggle.contains("contentDescription = label"))
        assertTrue(cardTime.contains(".timeToggle(onToggle)"))
    }

    @Test
    fun monthCalendarAndSelectedEventsShareOneScrollContainer() {
        val source = readSource("ui/home/HomeScreen.kt")
        val monthSource = source.substringAfter("internal fun MonthCalendarView(")
            .substringBefore("@OptIn(ExperimentalFoundationApi::class)\n@Composable\nprivate fun CalendarOccurrenceRow")

        assertTrue(monthSource.contains("modifier = Modifier"))
        assertTrue(monthSource.contains("LazyColumn("))
        assertTrue(monthSource.contains("items(selectedEvents"))
        assertFalse(monthSource.contains(".weight(1f, fill = true)"))
        assertTrue(monthSource.contains("CalendarCellMinHeight.dp"))
        assertFalse(monthSource.contains(".height(60.dp)"))
    }

    @Test
    fun longPressReorderCatchesPointerEventTimeoutException() {
        val gestureFile = listOf(
            File("src/main/java/org/burnoutcrew/reorderable/DragGesture.kt"),
            File("app/src/main/java/org/burnoutcrew/reorderable/DragGesture.kt")
        ).firstOrNull(File::exists)?.readText(Charsets.UTF_8)
            ?: error("Missing DragGesture.kt")

        assertTrue(gestureFile.contains("import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException"))
        assertTrue(gestureFile.contains("catch (_: PointerEventTimeoutCancellationException)"))
        assertFalse(gestureFile.contains("catch (_: TimeoutCancellationException)"))
    }

    private fun readSource(relative: String): String {
        // 4.2 split the home screen into three files; contract checks read them in order.
        if (relative == "ui/home/HomeScreen.kt") {
            return listOf("HomeScreen.kt", "HomeChrome.kt", "HomeEventCards.kt", "HomeMonthCalendar.kt")
                .joinToString("\n") { readSingleSource("ui/home/$it") }
        }
        return readSingleSource(relative)
    }

    private fun readSingleSource(relative: String): String {
        val direct = File("src/main/java/com/example/timeapk/$relative")
        if (direct.exists()) {
            return direct.readText(Charsets.UTF_8)
        }
        val fromRoot = File("app/src/main/java/com/example/timeapk/$relative")
        require(fromRoot.exists()) { "Missing source file: $relative" }
        return fromRoot.readText(Charsets.UTF_8)
    }
}
