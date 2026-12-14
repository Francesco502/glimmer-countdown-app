package com.example.timeapk.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.timeapk.R
import com.example.timeapk.data.CATEGORY_OTHER
import com.example.timeapk.data.Event
import com.example.timeapk.ui.captureComponentUiEvidence
import com.example.timeapk.ui.utils.DisplayModes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@RunWith(AndroidJUnit4::class)
class HomeEventCardDisplayTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun hourPreferenceChangesTheVisibleValueAndKeepsNarrowLargeTextActionsReachable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val event = EventUiState(
            event = Event(
                id = 981734,
                title = "A longer countdown title",
                category = CATEGORY_OTHER,
                date = tomorrow.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            ),
            daysRemaining = 1,
            isPast = false,
            daysLeft = 1,
            hoursRemaining = 13,
            nextOccurrenceDate = tomorrow
        )
        var showHours by mutableStateOf(true)
        var timeClicks = 0
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                MaterialTheme {
                    Box(Modifier.width(320.dp)) {
                        EventCard(
                            eventState = event,
                            today = today,
                            dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE,
                            dateDeltaDisplayMode = DisplayModes.UNTIL_DAYS,
                            onToggleDateDeltaDisplayMode = { timeClicks += 1 },
                            onClick = {},
                            onLongClick = null,
                            showHours = showHours
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("13", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(context.resources.getQuantityString(R.plurals.hours_unit, 13), useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText(event.event.title, useUnmergedTree = true).assertIsDisplayed()
        val hourQuantity = context.getString(R.string.quantity_with_unit, "13",
            context.resources.getQuantityString(R.plurals.hours_unit, 13))
        val card = composeRule.onNodeWithContentDescription(hourQuantity, substring = true)
        val toggleLabel = context.getString(R.string.cd_toggle_date_delta_display)
        assertTrue(card.fetchSemanticsNode().config[SemanticsActions.CustomActions].any { it.label == toggleLabel })
        composeRule.onNodeWithContentDescription(
            context.getString(R.string.category_other), useUnmergedTree = true
        ).assertIsDisplayed()
        captureComponentUiEvidence(
            composeRule, "home-card-narrow-large-text",
            "Synthetic future event; card width 320dp; Compose font scale 1.6; hours enabled and 13 hours visible"
        )
        composeRule.onNodeWithContentDescription(toggleLabel)
            .assertIsDisplayed().assertHasClickAction().performClick()
        composeRule.runOnIdle { assertEquals(1, timeClicks); showHours = false }
        composeRule.onNodeWithText("13", useUnmergedTree = true).assertDoesNotExist()
        val dayUnit = context.resources.getQuantityString(R.plurals.days_unit, 1)
        composeRule.onNodeWithText(dayUnit, useUnmergedTree = true).assertIsDisplayed()
        val dayQuantity = context.getString(R.string.quantity_with_unit, "1", dayUnit)
        composeRule.onNodeWithContentDescription(dayQuantity, substring = true).assertExists()
    }

    @Test
    fun longFiveDigitCountdownRendersSingleLineWithoutTruncation() {
        val today = LocalDate.now()
        val farFuture = today.plusDays(12_345)
        val event = EventUiState(
            event = Event(
                id = 981735,
                title = "Far milestone",
                category = CATEGORY_OTHER,
                date = farFuture.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            ),
            daysRemaining = 12_345,
            isPast = false,
            daysLeft = 12_345,
            nextOccurrenceDate = farFuture
        )
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    EventCard(
                        eventState = event,
                        today = today,
                        dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE,
                        dateDeltaDisplayMode = DisplayModes.UNTIL_DAYS,
                        onToggleDateDeltaDisplayMode = {},
                        onClick = {},
                        onLongClick = null
                    )
                }
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val expectedText = com.example.timeapk.ui.utils.formatDays(12_345L, context.resources.configuration.locales[0])
        composeRule.onNodeWithText(expectedText, useUnmergedTree = true).assertIsDisplayed()
    }
}
