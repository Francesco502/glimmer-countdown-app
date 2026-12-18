package com.example.timeapk.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.timeapk.R
import com.example.timeapk.data.Event
import com.example.timeapk.data.CATEGORY_OTHER
import com.example.timeapk.data.REPEAT_MONTHLY
import com.example.timeapk.ui.captureComponentUiEvidence
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class HomeMonthCompactHeightTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun selectedEventIsReachableBelowASixWeekGridInAShortWindow() {
        val selectedDate = LocalDate.of(2026, 3, 15)
        val event = EventUiState(
            event = Event(
                id = 981736,
                title = "Six-week calendar event",
                category = CATEGORY_OTHER,
                date = selectedDate.minusMonths(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                repeatType = REPEAT_MONTHLY
            ),
            daysRemaining = 0,
            isPast = false,
            nextOccurrenceDate = selectedDate
        )
        var clickedId = 0
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp).height(240.dp)) {
                    MonthCalendarView(
                        events = listOf(event),
                        selectedDate = selectedDate,
                        onEventClick = { clickedId = it },
                        onEventLongClick = null
                    )
                }
            }
        }
        captureComponentUiEvidence(
            composeRule, "home-six-week-grid-short-window",
            "Synthetic March 2026 six-week month; component viewport 360 x 240dp; initial grid position"
        )
        composeRule.onNode(
            hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        ).performScrollToNode(hasText(event.event.title))
        composeRule.onNodeWithText(event.event.title).assertIsDisplayed()
        val today = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.home_today_seal)
        composeRule.onNodeWithContentDescription("${event.event.title}, $today", substring = true).assertIsDisplayed()
        captureComponentUiEvidence(
            composeRule, "home-six-week-event-reachable",
            "Same 360 x 240dp component viewport after scrolling to the synthetic selected event"
        )
        composeRule.onNodeWithText(event.event.title).assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(event.event.id, clickedId) }
    }
}
