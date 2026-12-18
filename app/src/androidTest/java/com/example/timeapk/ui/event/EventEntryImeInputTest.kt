package com.example.timeapk.ui.event

import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.AnnotatedString
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.timeapk.MainActivity
import com.example.timeapk.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventEntryImeInputTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun composingCommitAndHardwareKeySurviveRecreationAndBack() {
        val titleLabel = composeRule.activity.getString(R.string.field_title)
        val discardTitle = composeRule.activity.getString(R.string.discard_changes_dialog_title)

        openEventEntry()
        composeRule.onNodeWithContentDescription(titleLabel).performClick()
        composeRule.waitForIdle()

        val composingConnection = focusedInputConnection()
        composeRule.runOnUiThread {
            assertTrue(composingConnection.setComposingText(PINYIN_COMPOSING_TEXT, 1))
            assertTrue(composingConnection.commitText(COMMITTED_CHINESE_TEXT, 1))
        }
        composeRule.waitForIdle()
        assertEquals(
            AnnotatedString(COMMITTED_CHINESE_TEXT),
            composeRule.onNodeWithContentDescription(titleLabel)
                .fetchSemanticsNode()
                .config[SemanticsProperties.EditableText]
        )

        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_1)
        composeRule.waitForIdle()
        val actualTitle = composeRule.onNodeWithContentDescription(titleLabel)
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
        assertEquals(AnnotatedString(EXPECTED_TITLE), actualTitle)

        composeRule.activityRule.scenario.recreate()
        composeRule.onNode(hasSetTextAction() and hasText(EXPECTED_TITLE)).assertExists()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) closeSoftKeyboard()
        val discardDialog = composeRule.onAllNodes(hasText(discardTitle))
        fun isImeVisible(): Boolean = composeRule.runOnUiThread {
            val decorView = composeRule.activity.window.decorView
            ViewCompat.getRootWindowInsets(decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        repeat(4) { attempt ->
            if (discardDialog.fetchSemanticsNodes().isNotEmpty()) return@repeat
            if (attempt > 0) {
                composeRule.onNode(hasSetTextAction() and hasText(EXPECTED_TITLE)).assertExists()
            }
            pressBack()
            composeRule.waitForIdle()
            if (discardDialog.fetchSemanticsNodes().isEmpty()) {
                if (isImeVisible()) {
                    composeRule.waitUntil(timeoutMillis = 5_000) {
                        discardDialog.fetchSemanticsNodes().isNotEmpty() || !isImeVisible()
                    }
                } else {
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
        composeRule.onNode(hasSetTextAction() and hasText(EXPECTED_TITLE)).assertExists()
    }

    @Test
    fun composingTextAlreadyDeliveredByImeSurvivesActivityRecreationAsDraft() {
        val titleLabel = composeRule.activity.getString(R.string.field_title)

        openEventEntry()
        composeRule.onNodeWithContentDescription(titleLabel).performClick()
        composeRule.waitForIdle()

        val inputConnection = focusedInputConnection()
        composeRule.runOnUiThread {
            assertTrue(inputConnection.setComposingText(PINYIN_COMPOSING_TEXT, 1))
        }
        composeRule.onNode(hasSetTextAction() and hasText(PINYIN_COMPOSING_TEXT)).assertExists()

        composeRule.activityRule.scenario.recreate()
        composeRule.onNode(hasSetTextAction() and hasText(PINYIN_COMPOSING_TEXT)).assertExists()
    }

    @Test
    fun completeShellInputTitleAndNoteSurviveRecreationWithoutPerKeyIdle() {
        val titleLabel = composeRule.activity.getString(R.string.field_title)
        val noteLabel = composeRule.activity.getString(R.string.field_note)
        val title = "OSDraft-20261009111042-73c7d7eb"
        val note = "OSNote-20261009111042-73c7d7eb"

        openEventEntry()
        val titleNodes = composeRule.onAllNodesWithContentDescription(titleLabel)
        composeRule.waitUntil(timeoutMillis = 5_000) { titleNodes.fetchSemanticsNodes().isNotEmpty() }
        val titleField = composeRule.onNodeWithContentDescription(titleLabel)
        if (titleField.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) != true) {
            titleField.performClick()
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            titleField.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true
        }
        waitForImeInputReady()
        composeRule.waitForIdle()
        shellInputText(title)
        val enteredTitle = composeRule.onAllNodes(hasSetTextAction() and hasText(title))
        runCatching {
            composeRule.waitUntil(timeoutMillis = 5_000) { enteredTitle.fetchSemanticsNodes().isNotEmpty() }
        }
        assertEquals(
            AnnotatedString(title),
            titleField.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)
        )
        composeRule.onNode(hasSetTextAction() and hasText(title)).assertExists()

        val moreOptionsLabel = composeRule.activity.getString(R.string.event_entry_more_options)
        composeRule.onNodeWithText(moreOptionsLabel).performScrollTo().performClick()
        val noteField = composeRule.onNodeWithContentDescription(noteLabel)
        noteField.performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            noteField.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true
        }
        waitForImeInputReady()
        composeRule.waitForIdle()
        shellInputText(note)
        val enteredNote = composeRule.onAllNodes(hasSetTextAction() and hasText(note))
        runCatching {
            composeRule.waitUntil(timeoutMillis = 5_000) { enteredNote.fetchSemanticsNodes().isNotEmpty() }
        }
        assertEquals(
            AnnotatedString(note),
            noteField.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)
        )
        composeRule.onNode(hasSetTextAction() and hasText(title)).assertExists()
        composeRule.onNode(hasSetTextAction() and hasText(note)).assertExists()

        composeRule.activityRule.scenario.recreate()
        composeRule.onNode(hasSetTextAction() and hasText(title)).assertExists()
        composeRule.onNode(hasSetTextAction() and hasText(note)).assertExists()
    }

    private fun shellCommand(command: String): String {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).use {
            it.readBytes().toString(Charsets.UTF_8)
        }
    }

    private fun shellInputText(value: String) {
        // Exercise the same unpaced native key stream as the host runtime smoke.
        shellCommand("input text $value")
    }

    private fun waitForImeInputReady() {
        var nextDumpUptimeMs = 0L
        var consecutiveReady = 0
        composeRule.waitUntil(timeoutMillis = 15_000) {
            val hasFocus = composeRule.runOnUiThread { composeRule.activity.currentFocus != null }
            if (!hasFocus) {
                consecutiveReady = 0
                return@waitUntil false
            }
            val now = SystemClock.uptimeMillis()
            if (now < nextDumpUptimeMs) return@waitUntil false
            nextDumpUptimeMs = now + IME_POLL_INTERVAL_MS
            val imeState = shellCommand("dumpsys input_method")
            if (IME_READY_FLAGS.all { it.containsMatchIn(imeState) }) {
                consecutiveReady += 1
            } else {
                consecutiveReady = 0
            }
            consecutiveReady >= REQUIRED_CONSECUTIVE_IME_READY_POLLS
        }
    }

    private fun focusedInputConnection(): InputConnection {
        var connection: InputConnection? = null
        composeRule.runOnUiThread {
            val focusedView = composeRule.activity.currentFocus
            assertNotNull("The title field should own Android input focus", focusedView)
            connection = focusedView?.onCreateInputConnection(EditorInfo())
        }
        return requireNotNull(connection) { "The focused Compose field did not expose an InputConnection" }
    }

    private fun openEventEntry() {
        val addDescription = composeRule.activity.getString(R.string.cd_add_event)
        val firstEventDescription = composeRule.activity.getString(R.string.home_empty_first_event_cta)
        val addNodes = composeRule.onAllNodesWithContentDescription(addDescription).fetchSemanticsNodes()
        if (addNodes.isNotEmpty()) {
            composeRule.onNodeWithContentDescription(addDescription).performClick()
        } else {
            composeRule.onNodeWithContentDescription(firstEventDescription).performClick()
        }
    }

    private companion object {
        const val PINYIN_COMPOSING_TEXT = "pin"
        const val COMMITTED_CHINESE_TEXT = "拼"
        const val EXPECTED_TITLE = "拼1"
        const val IME_POLL_INTERVAL_MS = 300L
        const val REQUIRED_CONSECUTIVE_IME_READY_POLLS = 3
        val IME_READY_FLAGS = listOf(
            Regex("""\bmInputShown=true\b"""),
            Regex("""\bmInputViewStarted=true\b"""),
            Regex("""\bmIsInputViewShown=true\b""")
        )
    }
}
