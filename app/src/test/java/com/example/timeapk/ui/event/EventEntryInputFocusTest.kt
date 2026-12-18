package com.example.timeapk.ui.event

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EventEntryInputFocusTest {
    @Test
    fun newEventTitleFieldRequestsInitialFocusAndAcceptsLabelTaps() {
        val source = readSource("ui/event/EventEntryScreen.kt")
        val titleFieldCall = source.substringAfter("value = eventDetails.title,")
            .substringBefore("SongInkChoiceRow(")
        val textField = source.substringAfter("private fun SongInkTextField(")
            .substringBefore("@Composable\nprivate fun SongInkChoiceRow(")

        assertTrue(titleFieldCall.contains("requestInitialFocus = eventDetails.id == 0 && eventDetails.title.isBlank()"))
        assertTrue(textField.contains("val focusRequester = remember { FocusRequester() }"))
        assertTrue(textField.contains(".focusRequester(focusRequester)"))
        assertTrue(textField.contains("focusRequester.requestFocus()"))
        assertTrue(textField.contains("keyboardController?.show()"))
    }

    @Test
    fun inkTextFieldUsesNativeImeStateWithoutDelayedTextEcho() {
        val source = readSource("ui/event/EventEntryScreen.kt")
        val textField = source.substringAfter("private fun SongInkTextField(")
            .substringBefore("@Composable\nprivate fun SongInkChoiceRow(")

        assertTrue(textField.contains("value = value"))
        assertTrue(textField.contains("onValueChange = onValueChange"))
        assertFalse(textField.contains("LaunchedEffect(value)"))
        assertFalse(textField.contains("TextFieldValue("))
    }

    @Test
    fun inkTextFieldExposesItsVisibleLabelToAccessibilityServices() {
        val source = readSource("ui/event/EventEntryScreen.kt")
        val textField = source.substringAfter("private fun SongInkTextField(")
            .substringBefore("@Composable\nprivate fun SongInkChoiceRow(")

        assertTrue(source.contains("import androidx.compose.ui.semantics.contentDescription"))
        assertTrue(textField.contains(".semantics { contentDescription = label }"))
    }

    @Test
    fun inkTextFieldForcesImeVisibleWhenFocusedFromHardwareKeyboardMode() {
        val source = readSource("ui/event/EventEntryScreen.kt")
        val textField = source.substringAfter("private fun SongInkTextField(")
            .substringBefore("@Composable\nprivate fun SongInkChoiceRow(")

        assertTrue(source.contains("import android.view.inputmethod.InputMethodManager"))
        assertTrue(source.contains("import androidx.compose.ui.platform.LocalView"))
        assertTrue(textField.contains("val view = LocalView.current"))
        assertTrue(textField.contains("Context.INPUT_METHOD_SERVICE"))
        assertTrue(textField.contains("InputMethodManager.SHOW_FORCED"))
        assertTrue(textField.contains("inputMethodManager.showSoftInput(view, InputMethodManager.SHOW_FORCED)"))
    }

    @Test
    fun saveMessagesResolveFromLocaleWrappedScreenContext() {
        val viewModelSource = readSource("ui/event/EventEntryViewModel.kt")
        val screenSource = readSource("ui/event/EventEntryScreen.kt")

        assertTrue(viewModelSource.contains("data class PartialSuccess(@param:StringRes val messageResId: Int)"))
        assertTrue(viewModelSource.contains("data class Failure(@param:StringRes val messageResId: Int)"))
        assertFalse(viewModelSource.contains("application.getString(R.string.save_event"))
        assertTrue(screenSource.contains("val resources = LocalResources.current"))
        assertTrue(screenSource.contains("resources.getString(result.messageResId)"))
        assertFalse(screenSource.contains("showSnackbar(result.message)"))
    }

    @Test
    fun activityRecreationDoesNotReinitializeTheSameEventDraft() {
        val viewModelSource = readSource("ui/event/EventEntryViewModel.kt")

        assertTrue(viewModelSource.contains("private data class PreparedEventKey(val eventId: Int?)"))
        assertTrue(viewModelSource.contains("if (preparedEventKey == requestedKey) return"))
        assertTrue(viewModelSource.contains("markPrepared(requestedKey)"))
    }

    @Test
    fun predictiveBackOnlyInterceptsWhenUnsavedChangesExistAndPostSavePlaysFeedback() {
        val screenSource = readSource("ui/event/EventEntryScreen.kt")
        val formSource = readSource("ui/event/EventEntryFormSections.kt")

        assertTrue(screenSource.contains("BackHandler(enabled = hasUnsavedChanges && !showDiscardChangesDialog && permissionDialog == null)"))
        assertTrue(screenSource.contains("LaunchedEffect(saveResult)"))
        assertTrue(screenSource.contains("soundscape.play(SongSoundEffect.Commit)"))
        assertTrue(screenSource.contains("haptics.confirm()"))
        assertTrue(screenSource.contains("haptics.reject()"))
        assertTrue(screenSource.contains("role = Role.Button"))
        assertTrue(formSource.contains("SongDateBottomSheetPicker("))
        assertTrue(formSource.contains("SettingsSwitchRow("))
        assertTrue(formSource.contains("SongInkExpandableSection("))
        assertTrue(formSource.contains("liveRegion = LiveRegionMode.Polite"))
    }

    private fun readSource(relative: String): String {
        if (relative == "ui/event/EventEntryScreen.kt") return com.example.timeapk.EventEntrySourceFiles.combined()
        val direct = File("src/main/java/com/example/timeapk/$relative")
        if (direct.exists()) return direct.readText(Charsets.UTF_8)
        val fromRoot = File("app/src/main/java/com/example/timeapk/$relative")
        require(fromRoot.exists()) { "Missing source file: $relative" }
        return fromRoot.readText(Charsets.UTF_8)
    }
}
