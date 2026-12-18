package com.example.timeapk.ui.event

import android.os.Build
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.timeapk.MainActivity
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.CATEGORY_OTHER
import com.example.timeapk.data.Event
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class EventEditRecreationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: TimeApplication
    private var eventId = 0

    @Before
    fun seedEditableEvent() = runBlocking {
        app = composeRule.activity.application as TimeApplication
        val date = LocalDate.now().plusDays(7)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        eventId = app.repository.insertEvent(
            Event(
                title = SEED_TITLE,
                date = date,
                category = CATEGORY_OTHER,
                remindEnabled = false,
                syncToScheduleEnabled = false
            )
        ).toInt()
    }

    @After
    fun removeEditableEvent() = runBlocking {
        if (eventId != 0) {
            app.repository.getEvent(eventId)?.let { app.repository.deleteEvent(it) }
        }
    }

    @Test
    fun editedTitleSurvivesActivityRecreationAndBackConfirmationBeforeSaving() {
        val editDescription = composeRule.activity.getString(R.string.cd_edit)
        val saveDescription = composeRule.activity.getString(R.string.button_save_event)
        val discardTitle = composeRule.activity.getString(R.string.discard_changes_dialog_title)
        val stayLabel = composeRule.activity.getString(R.string.discard_changes_dialog_dismiss)

        openSeededEvent()
        composeRule.onNodeWithContentDescription(editDescription).performClick()
        composeRule.onNode(hasSetTextAction() and hasText(SEED_TITLE))
            .performTextReplacement(UPDATED_TITLE)

        composeRule.activityRule.scenario.recreate()

        composeRule.onNode(hasSetTextAction() and hasText(UPDATED_TITLE)).assertExists()
        // Only legacy devices need this IME synchronization after recreation.
        // Modern devices use Back below without Espresso's legacy result callback.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) closeSoftKeyboard()
        val discardDialog = composeRule.onAllNodes(hasText(discardTitle))
        fun isImeVisible(): Boolean = composeRule.runOnUiThread {
            val decorView = composeRule.activity.window.decorView
            ViewCompat.getRootWindowInsets(decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        repeat(4) { attempt ->
            if (discardDialog.fetchSemanticsNodes().isNotEmpty()) return@repeat
            if (attempt > 0) {
                // Keep asserting the unsaved editor stays intact after a Back consumed by IME.
                composeRule.onNode(hasSetTextAction() and hasText(UPDATED_TITLE)).assertExists()
            }
            pressBack()
            composeRule.waitForIdle()
            if (discardDialog.fetchSemanticsNodes().isEmpty()) {
                if (isImeVisible()) {
                    // Wait for the dismissed IME to finish hiding before sending page Back.
                    composeRule.waitUntil(timeoutMillis = 5_000) {
                        discardDialog.fetchSemanticsNodes().isNotEmpty() || !isImeVisible()
                    }
                } else {
                    // A cold-starting IME can swallow Back before its insets report visible.
                    // Allow a brief settle window so it either shows or the dialog composes.
                    runCatching {
                        composeRule.waitUntil(timeoutMillis = 1_500) {
                            discardDialog.fetchSemanticsNodes().isNotEmpty() || isImeVisible()
                        }
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            discardDialog.fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(discardTitle).assertExists()
        composeRule.onNodeWithText(stayLabel).performClick()
        composeRule.onNode(hasSetTextAction() and hasText(UPDATED_TITLE)).assertExists()
        assertEquals(SEED_TITLE, runBlocking { app.repository.getEvent(eventId)?.title })
        composeRule.onNodeWithContentDescription(saveDescription).performClick()

        val saveActions = composeRule.onAllNodesWithContentDescription(saveDescription)
        val savedTitle = composeRule.onNodeWithText(UPDATED_TITLE)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runBlocking { app.repository.getEvent(eventId)?.title == UPDATED_TITLE } &&
                saveActions.fetchSemanticsNodes().isEmpty() && savedTitle.isDisplayed()
        }
        composeRule.onNodeWithContentDescription(saveDescription).assertDoesNotExist()
        savedTitle.assertExists()
        assertEquals(UPDATED_TITLE, runBlocking { app.repository.getEvent(eventId)?.title })
    }

    @Test
    fun editableFieldsExposeTheirVisibleLabelsToAccessibilityServices() {
        val editDescription = composeRule.activity.getString(R.string.cd_edit)
        val titleLabel = composeRule.activity.getString(R.string.field_title)
        val moreOptionsLabel = composeRule.activity.getString(R.string.event_entry_more_options)
        val noteLabel = composeRule.activity.getString(R.string.field_note)

        openSeededEvent()
        composeRule.onNodeWithContentDescription(editDescription).performClick()

        composeRule.onNodeWithContentDescription(titleLabel).assertExists()
        composeRule.onNodeWithText(moreOptionsLabel).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(noteLabel).performScrollTo().assertExists()
    }

    private fun openSeededEvent() {
        val event = composeRule.onNodeWithContentDescription("$SEED_TITLE, ", substring = true)
        composeRule.waitUntil(timeoutMillis = 5_000) { event.isDisplayed() }
        event.performClick()
    }

    private companion object {
        const val SEED_TITLE = "E2EEdit-Recreate-Seed"
        const val UPDATED_TITLE = "E2EEdit-Recreate-Saved"
    }
}
