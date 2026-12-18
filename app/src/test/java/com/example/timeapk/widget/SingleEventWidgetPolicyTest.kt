package com.example.timeapk.widget

import com.example.timeapk.data.CATEGORY_OTHER
import com.example.timeapk.data.Event
import com.example.timeapk.ui.home.EventUiState
import com.example.timeapk.ui.settings.WidgetPreviewSizes
import com.example.timeapk.ui.settings.widgetAppearanceSupportsOpacity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SingleEventWidgetPolicyTest {
    private val today = LocalDate.of(2026, 10, 12)

    private fun state(id: Int, next: LocalDate, past: Boolean = false) = EventUiState(
        event = Event(id = id, title = "e$id", date = 0L, category = CATEGORY_OTHER),
        daysRemaining = 0,
        isPast = past,
        nextOccurrenceDate = next
    )

    @Test
    fun selectedEventWins_deletedSelectionFallsBackToNearest() {
        val events = listOf(state(1, today.plusDays(9)), state(2, today.plusDays(3)))
        assertEquals(1, SingleEventWidgetPolicy.resolveTarget(events, 1, today, emptyList())?.event?.id)
        assertEquals(2, SingleEventWidgetPolicy.resolveTarget(events, 99, today, emptyList())?.event?.id)
        assertEquals(
            2,
            SingleEventWidgetPolicy.resolveTarget(events, SINGLE_EVENT_FOLLOW_NEAREST, today, emptyList())?.event?.id
        )
    }

    @Test
    fun onlyPastEvents_showTheMostRecentOne() {
        val events = listOf(state(1, today.minusDays(40), past = true), state(2, today.minusDays(2), past = true))
        assertEquals(2, SingleEventWidgetPolicy.resolveTarget(events, SINGLE_EVENT_FOLLOW_NEAREST, today, emptyList())?.event?.id)
        assertNull(SingleEventWidgetPolicy.resolveTarget(emptyList(), SINGLE_EVENT_FOLLOW_NEAREST, today, emptyList()))
    }

    @Test
    fun numberSizeGrowsWithWidthAndDateHidesOnTinyWidgets() {
        assertTrue(SingleEventWidgetPolicy.numberTextSp(60, 60) < SingleEventWidgetPolicy.numberTextSp(180, 180))
        assertTrue(SingleEventWidgetPolicy.numberTextSp(180, 180) < SingleEventWidgetPolicy.numberTextSp(300, 180))
        assertFalse(SingleEventWidgetPolicy.showsDate(60, 60))
        assertTrue(SingleEventWidgetPolicy.showsDate(180, 180))
    }

    @Test
    fun heroMetrics_shrinkLongDayCountsAndBoostOpticalWeight() {
        val shortMetrics = SingleEventHeroBitmapRenderer.computeHeroMetrics(
            unit = "天",
            widthDp = 160,
            heightDp = 160,
            fontScale = 1f,
            systemFontScale = 1f,
            paddingDp = 16f,
            measureNumberPx = { sp, _ -> sp * 1.2f },
            measureUnitPx = { sp -> sp },
            availableWidthPx = 128f,
            gapPx = 3f
        )
        val longMetrics = SingleEventHeroBitmapRenderer.computeHeroMetrics(
            unit = "days",
            widthDp = 160,
            heightDp = 160,
            fontScale = 1.6f,
            systemFontScale = 1.6f,
            paddingDp = 16f,
            measureNumberPx = { sp, _ -> sp * 4.6f },
            measureUnitPx = { sp -> sp * 2.2f },
            availableWidthPx = 128f,
            gapPx = 3f
        )
        assertTrue(shortMetrics.numberSp >= 34f)
        assertEquals(220, shortMetrics.opticalWeight)
        assertTrue(longMetrics.numberSp < shortMetrics.numberSp)
        assertTrue(longMetrics.opticalWeight > shortMetrics.opticalWeight)
        assertTrue(longMetrics.numberSp > 0f && longMetrics.numberSp * 1.6f >= 6f)
        assertTrue(longMetrics.unitSp < longMetrics.numberSp)
    }

    @Test
    fun selections_roundTripThroughJson() {
        val encoded = encodeSingleEventSelections(mapOf(12 to 5, 13 to SINGLE_EVENT_FOLLOW_NEAREST))
        assertEquals(mapOf(12 to 5, 13 to SINGLE_EVENT_FOLLOW_NEAREST), decodeSingleEventSelections(encoded))
        assertTrue(decodeSingleEventSelections("not json").isEmpty())
    }

    @Test
    fun singleEventLayoutsFollowCornerModesCleanly() {
        assertEquals(
            com.example.timeapk.R.layout.widget_single_event,
            WidgetRenderPolicy.resolveSingleEventLayoutResId(WidgetConfig(appearancePreset = APPEARANCE_TRANSPARENT))
        )
        assertEquals(
            com.example.timeapk.R.layout.widget_single_event_corner_small,
            WidgetRenderPolicy.resolveSingleEventLayoutResId(
                WidgetConfig(appearancePreset = APPEARANCE_TRANSPARENT, cornerMode = CORNER_SMALL)
            )
        )
        assertEquals(
            com.example.timeapk.R.layout.widget_single_event_corner_medium,
            WidgetRenderPolicy.resolveSingleEventLayoutResId(
                WidgetConfig(appearancePreset = APPEARANCE_SYSTEM, backgroundOpacityPercent = 0, cornerMode = CORNER_MEDIUM)
            )
        )
        assertEquals(
            com.example.timeapk.R.layout.widget_single_event_corner_large,
            WidgetRenderPolicy.resolveSingleEventLayoutResId(
                WidgetConfig(appearancePreset = APPEARANCE_TRANSPARENT, cornerMode = CORNER_LARGE)
            )
        )
        assertEquals(
            com.example.timeapk.R.layout.widget_single_event_corner_large,
            WidgetRenderPolicy.resolveSingleEventLayoutResId(WidgetConfig(cornerMode = CORNER_LARGE))
        )
    }

    @Test
    fun oneByOneSizingHelpersAndDisplayModeCyclingStayWithinBounds() {
        assertEquals(6, SingleEventWidgetPolicy.containerPaddingDp(90, 90))
        assertEquals(12, SingleEventWidgetPolicy.containerPaddingDp(140, 140))
        assertEquals(16, SingleEventWidgetPolicy.containerPaddingDp(180, 180))
        assertEquals(1, SingleEventWidgetPolicy.titleMaxLines(90, 90))
        assertEquals(2, SingleEventWidgetPolicy.titleMaxLines(180, 180))
        assertTrue(SingleEventWidgetPolicy.labelTextSp(90, 90, 1.6f) <= 11f)
        assertTrue(SingleEventWidgetPolicy.dateTextSp(140, 140, 1.6f) <= 13f)

        val repeatingState = EventUiState(
            event = Event(
                id = 7,
                title = "Anniversary",
                date = 0L,
                category = com.example.timeapk.data.CATEGORY_ANNIVERSARY,
                repeatType = com.example.timeapk.data.REPEAT_YEARLY
            ),
            daysRemaining = 20,
            isPast = false,
            nextOccurrenceDate = today.plusDays(20),
            nextMilestoneDays = 80,
            nextMilestoneValue = 100
        )
        val firstNext = SingleEventWidgetPolicy.nextDisplayMode(
            state = repeatingState,
            currentMode = com.example.timeapk.ui.utils.DisplayModes.UNTIL_DAYS,
            showMilestone = true,
            today = today
        )
        assertEquals(com.example.timeapk.ui.utils.DisplayModes.UNTIL_YMD, firstNext)
    }

    @Test
    fun previewHelpers_matchRemoteViewsBehaviour() {
        assertTrue(widgetAppearanceSupportsOpacity(APPEARANCE_SYSTEM))
        assertTrue(widgetAppearanceSupportsOpacity(APPEARANCE_TRANSLUCENT))
        assertFalse(widgetAppearanceSupportsOpacity(APPEARANCE_SEAL))
        assertFalse(widgetAppearanceSupportsOpacity(APPEARANCE_SOLID))
        assertTrue((2 to 2) in WidgetPreviewSizes)
    }
}
