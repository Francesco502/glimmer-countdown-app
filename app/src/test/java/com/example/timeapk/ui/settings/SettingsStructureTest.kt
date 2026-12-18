package com.example.timeapk.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsStructureTest {
    @Test
    fun appearanceSettings_useFocusedSectionsAndDirectFontPicker() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val appearance = source.substringBetween(
            "fun AppearanceSettingsContent(",
            "@Composable\nprivate fun FontPresetPickerDialog"
        )

        assertTrue(appearance.countOccurrences("SettingsExpandableSection(") == 3)
        assertTrue(appearance.contains("CuratedThemePresetGrid("))
        assertTrue(appearance.contains("settings_custom_colors_advanced_title"))
        assertTrue(appearance.contains("settings_app_font_scale_slider_cd"))
        assertTrue(appearance.contains("SettingsPressableRow(onClick = { showFontPresetDialog = true })"))
        assertTrue(appearance.contains("FontPresetPickerDialog("))
        assertTrue(appearance.contains("showFontPresetDialog"))
        assertFalse(appearance.contains("settings_motion_sound_title"))
        assertFalse(appearance.contains("4 to stringResource(R.string.font_slender_gold)"))
    }

    @Test
    fun reminderAndMilestoneSettings_areSplitWithNestedDiagnosticsAndSwitchRows() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val reminders = source.substringBetween(
            "fun ReminderSettingsContent(",
            "fun MilestoneNodesSettingsContent("
        )
        val milestones = source.substringBetween(
            "fun MilestoneNodesSettingsContent(",
            "@Composable\nfun DataSettingsContent"
        )

        assertTrue(reminders.countOccurrences("SettingsExpandableSection(") >= 3)
        assertTrue(reminders.contains("settings_section_default_reminder_title"))
        assertTrue(reminders.contains("settings_section_schedule_sync_title"))
        assertTrue(reminders.contains("settings_schedule_advanced_title"))
        assertTrue(reminders.contains("settings_schedule_rrule_title"))
        assertTrue(reminders.contains("SettingsSwitchRow("))
        assertFalse(reminders.contains("ClassicalToggle("))

        assertTrue(milestones.countOccurrences("SettingsExpandableSection(") >= 2)
        assertTrue(milestones.contains("settings_section_milestone_display_title"))
        assertTrue(milestones.contains("settings_section_custom_milestones_title"))
        assertTrue(milestones.contains("settings_section_milestone_reminder_title"))
        assertTrue(milestones.contains("SettingsSwitchRow("))
        assertFalse(milestones.contains("ClassicalToggle("))
    }

    @Test
    fun reminderSettings_refreshScheduleSyncOnlyAfterSectionExpands() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val reminders = source.substringBetween(
            "fun ReminderSettingsContent(",
            "fun MilestoneNodesSettingsContent("
        )

        assertFalse(reminders.contains("LaunchedEffect(Unit) {\n        refreshScheduleSyncStatus()"))
        assertTrue(reminders.contains("scheduleSyncStatusLoaded"))
        assertTrue(reminders.contains("onExpandedChange = { expanded ->"))
        assertTrue(reminders.contains("if (expanded && !scheduleSyncStatusLoaded)"))
    }

    @Test
    fun expandableSettingsSectionsExposeAccessibleToggleSemantics() {
        val source = readSource("ui/settings/SettingsComponents.kt")
        val section = source.substring(source.indexOf("fun SettingsExpandableSection("))

        assertTrue(section.contains("onExpandedChange: ((Boolean) -> Unit)? = null"))
        assertTrue(section.contains("role = Role.Button"))
        assertTrue(section.contains("stateDescription ="))
        assertTrue(section.contains("contentDescription = toggleContentDescription"))
    }

    @Test
    fun songSharedUiComponentsProvide315PolishBuildingBlocks() {
        val source = readSource("ui/common/SongUiComponents.kt")

        assertTrue(source.contains("fun SongSectionHeader("))
        assertTrue(source.contains("fun SongReminderStatusStrip("))
        assertTrue(source.contains("fun SongEventPreviewCard("))
        assertTrue(source.contains("fun SongBottomActionBar("))
        assertTrue(source.contains("outlined: Boolean = true"))
        assertTrue(source.contains("fun SongMiniPreviewSurface("))
        assertTrue(source.contains("contentDescription"))
        assertTrue(source.contains("Role.Button"))
        assertTrue(source.contains("useLargeTextLayout(LocalDensity.current.fontScale)"))
        assertTrue(source.contains("titleMaxLines = 2"))
        assertTrue(source.contains("Modifier.align(Alignment.End)"))
        assertTrue(source.contains(".defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)"))
    }

    @Test
    fun detailScreenUses315ReminderStatusAndBottomActions() {
        val source = readSource("ui/detail/DetailScreen.kt")

        assertTrue(source.contains("SongReminderStatusStrip("))
        assertTrue(source.contains("buildReminderStatus("))
        assertTrue(source.contains("SongBottomActionBar("))
    }

    @Test
    fun detailScreenRoutesReminderStatusActionsToMatchingDestinations() {
        val source = readSource("ui/detail/DetailScreen.kt")
        val screenBlock = source.substringBetween(
            "fun DetailScreen(",
            "internal data class DetailTimeDisplay("
        )
        val supplementBlock = source.substringBetween(
            "internal fun DetailSupplementSections(",
            "@Composable\ninternal fun DetailBottomActions("
        )

        assertTrue(screenBlock.contains("detailReminderStatusAction("))
        assertTrue(supplementBlock.contains("onActionClick = onReminderActionClick"))
        assertTrue(source.contains("ReminderStatusAction.OpenNotificationSettings ->"))
        assertTrue(source.contains("context.openAppNotificationSettings()"))
        assertTrue(source.contains("ReminderStatusAction.OpenCalendarSettings ->"))
        assertTrue(source.contains("context.openAppDetailsSettings()"))
        assertFalse(screenBlock.contains("ReminderStatusAction.None }?.let {\n                            { onEditClick() }"))
    }

    @Test
    fun reminderSettingsRouteStatusActionsToMatchingScheduleDestinations() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val reminders = source.substringBetween(
            "fun ReminderSettingsContent(",
            "fun MilestoneNodesSettingsContent("
        )

        assertTrue(reminders.contains("settingsReminderStatusActionLabel("))
        assertTrue(reminders.contains("settingsReminderStatusAction("))
        assertTrue(source.contains("ReminderStatusAction.OpenNotificationSettings ->"))
        assertTrue(source.contains("{ context.openAppNotificationSettings() }"))
        assertTrue(source.contains("ReminderStatusAction.OpenCalendarSettings ->"))
        assertTrue(source.contains("requestCalendarPermissionAccess"))
        assertTrue(source.contains("ReminderStatusAction.RebuildScheduleSync ->"))
        assertTrue(source.contains("RescheduleAllWorker.enqueue(context, \"manual_settings_reschedule_all\")"))
        assertTrue(
            Regex(
                """ReminderStatusAction\.None,\s*""" +
                    """ReminderStatusAction\.EnableReminder,\s*""" +
                    """ReminderStatusAction\.DisableScheduleSync\s*->\s*null"""
            ).containsMatchIn(source)
        )
    }

    @Test
    fun detailScreenSeparatesCoreHeroCardFromSupplementalSections() {
        val source = readSource("ui/detail/DetailScreen.kt")
        val heroBlock = source.substringBetween(
            "internal fun DetailHeroCard(",
            "@Composable\ninternal fun DetailSupplementSections("
        )
        val supplementBlock = source.substringBetween(
            "internal fun DetailSupplementSections(",
            "@Composable\ninternal fun DetailBottomActions("
        )

        assertTrue(heroBlock.contains("SongPaperSurface("))
        assertTrue(heroBlock.contains("val titleStyle = when"))
        assertTrue(heroBlock.contains("OpticalSingleLineCountdown("))
        assertFalse(heroBlock.contains("calendarMetaLine"))
        assertFalse(heroBlock.contains("SongDetailNoteBlock("))
        assertFalse(heroBlock.contains("SongReminderStatusStrip("))
        assertFalse(heroBlock.contains("DetailLabelRow("))
        assertFalse(heroBlock.contains("detail_repeat_origin"))
        assertFalse(heroBlock.contains("detail_birthday_age"))

        assertTrue(supplementBlock.contains("SongReminderStatusStrip("))
        assertFalse(supplementBlock.contains("SongDetailNoteBlock("))
        assertTrue(supplementBlock.contains("DetailLabelRow("))
        assertTrue(supplementBlock.contains("calendarMetaLine"))
        assertTrue(supplementBlock.contains("detail_repeat_origin"))
        assertTrue(supplementBlock.contains("DetailLabelRow(stringResource(R.string.field_note)"))
        assertTrue(source.contains("eventState.event.syncToScheduleEnabled"))
        assertFalse(supplementBlock.contains("Text(\n                            text = eventState.event.note"))
    }

    @Test
    fun detailScreenHeroDateAndNodeLabelUseDetailTextScale() {
        val source = readSource("ui/detail/DetailScreen.kt")
        val heroBlock = source.substringBetween(
            "internal fun DetailHeroCard(",
            "@Composable\ninternal fun DetailSupplementSections("
        )

        assertTrue(heroBlock.contains("text = dateStr,\n                    style = MaterialTheme.typography.bodyLarge"))
        assertTrue(heroBlock.contains("text = timeDisplay.label,\n                        style = MaterialTheme.typography.bodyLarge"))
        assertFalse(heroBlock.contains("style = MaterialTheme.typography.bodyMedium"))
        assertFalse(heroBlock.contains("style = MaterialTheme.typography.titleLarge"))
    }

    @Test
    fun detailScreenBirthdayRowsUseSpacedAgeAndDescriptiveZodiacText() {
        val source = readSource("ui/detail/DetailScreen.kt")
        val supplementBlock = source.substringBetween(
            "internal fun DetailSupplementSections(",
            "@Composable\nprivate fun DetailSupplementTable("
        )

        assertTrue(supplementBlock.contains("R.string.detail_birthday_age_format_ymd"))
        assertTrue(supplementBlock.contains("zodiacDisplayText("))
        assertTrue(supplementBlock.contains("constellationDisplayText("))
        assertFalse(supplementBlock.contains("valueParts = detailValueParts(ageYmd)"))
        assertFalse(supplementBlock.contains("valueParts = detailValueParts(zodiacText)"))
        assertFalse(supplementBlock.contains("valueParts = detailValueParts(constellationText)"))
        assertFalse(source.contains("R.string.zodiac_yang"))
        assertFalse(source.contains("R.string.zodiac_yin"))
        assertFalse(source.contains("constellationRulerResId("))
        assertFalse(source.contains("R.string.constellation_ruler_neptune"))
        assertTrue(source.contains(".removeSuffix(\"座\")"))
        assertTrue(supplementBlock.contains("stringResource(R.string.detail_birthday_zodiac)"))
        assertTrue(supplementBlock.contains("zodiacText"))
        assertTrue(supplementBlock.contains("stringResource(R.string.detail_birthday_constellation)"))
        assertTrue(supplementBlock.contains("constellationText"))
        assertFalse(supplementBlock.contains("DetailLabelRow(stringResource(R.string.detail_birthday_zodiac), zodiac, detailContentColor)"))
        assertFalse(supplementBlock.contains("DetailLabelRow(stringResource(R.string.detail_birthday_constellation), constellation, detailContentColor)"))
    }

    @Test
    fun detailScreenCentersSupplementalContentAndKeepsWarningsBelowDetails() {
        val source = readSource("ui/detail/DetailScreen.kt")
        val supplementBlock = source.substringBetween(
            "internal fun DetailSupplementSections(",
            "@Composable\ninternal fun DetailBottomActions("
        )
        val labelRowBlock = source.substringAfter("private fun DetailLabelRow(")

        assertTrue(source.contains("private val DetailSupplementContentMaxWidth = 340.dp"))
        assertTrue(source.contains("private val DetailSupplementLabelWidth ="))
        assertTrue(supplementBlock.contains("horizontalAlignment = Alignment.CenterHorizontally"))
        assertTrue(supplementBlock.contains("if (nodes.isNotEmpty()) DetailSupplementTable {"))
        assertTrue(supplementBlock.contains("R.string.detail_recent_dates"))
        assertTrue(supplementBlock.contains(".widthIn(max = DetailSupplementContentMaxWidth)"))
        assertTrue(labelRowBlock.contains("modifier = modifier"))
        assertTrue(labelRowBlock.contains(".widthIn(max = DetailSupplementContentMaxWidth)"))
        assertTrue(labelRowBlock.contains("val largeTextLayout = useLargeTextLayout(LocalDensity.current.fontScale)"))
        assertTrue(labelRowBlock.contains("if (largeTextLayout)"))
        assertTrue(labelRowBlock.contains("modifier = Modifier.fillMaxWidth()"))
        assertTrue(labelRowBlock.contains("maxLines = 1"))
        assertTrue(labelRowBlock.contains("Modifier.widthIn(min = DetailSupplementLabelWidth, max = 96.dp)"))
        assertFalse(labelRowBlock.contains("valueParts: List<String>? = null"))
        assertFalse(labelRowBlock.contains("DetailSegmentedValue("))
        assertFalse(source.contains("private val DetailValueSegmentWidths ="))
        assertFalse(source.contains("private val DetailValueSegmentGap ="))
        assertFalse(source.contains("private fun detailValueParts("))
        assertTrue(labelRowBlock.contains("textAlign = TextAlign.Start"))
        assertFalse(supplementBlock.contains("HorizontalDivider("))
        assertFalse(supplementBlock.contains("SongDetailNoteBlock("))
        assertFalse(supplementBlock.contains("R.string.field_date"))
        assertFalse(supplementBlock.contains("dateStr"))

        val detailsIndex = supplementBlock.indexOf("DetailLabelRow(")
        val noteIndex = supplementBlock.indexOf("SongDetailNoteBlock(")
        val warningIndex = supplementBlock.indexOf("SongReminderStatusStrip(")

        assertTrue(detailsIndex >= 0)
        assertTrue(warningIndex > detailsIndex)
        assertTrue(noteIndex < 0 || warningIndex > noteIndex)
    }

    @Test
    fun detailScreenUsesFourPrimaryBottomActionsWithoutOverflow() {
        val source = readSource("ui/detail/DetailScreen.kt")
        val bottomBlock = source.substringBetween(
            "internal fun DetailBottomActions(",
            "internal fun detailReminderStatusAction("
        )

        assertTrue(bottomBlock.contains("SongBottomActionBar("))
        assertTrue(bottomBlock.contains("outlined = false"))
        assertTrue(bottomBlock.contains("R.string.button_pin"))
        assertTrue(bottomBlock.contains("R.string.button_edit"))
        assertTrue(bottomBlock.contains("R.string.button_share"))
        assertTrue(bottomBlock.contains("R.string.button_delete"))
        assertTrue(bottomBlock.contains("SongLineIconKind.Share"))
        assertTrue(bottomBlock.contains("SongLineIconKind.Delete"))
        assertTrue(bottomBlock.contains("MaterialTheme.colorScheme.error"))
        assertTrue(bottomBlock.contains("onDeleteClick"))
        assertFalse(source.contains("DetailOverflowActionMenu("))
        assertFalse(source.contains("ResponsiveDetailActionButtons("))
    }

    @Test
    fun detailScreenUsesSongSharePreviewBeforeNativeShare() {
        val source = readSource("ui/detail/DetailScreen.kt")

        assertTrue(source.contains("SongFormDialog("))
        assertTrue(source.contains("EventShareCard("))
        assertTrue(source.contains("EventShareImageRenderer"))
        assertTrue(source.contains("ShareImageStore"))
        assertTrue(source.contains("R.string.share_save_image"))
        assertTrue(source.contains("R.string.share_send_image"))
    }

    @Test
    fun eventEntryUsesCategoryDrivenTemplatesPreviewAndNamedColors() {
        val source = readSource("ui/event/EventEntryScreen.kt")

        assertTrue(source.contains("SongEventPreviewCard("))
        assertTrue(source.contains("songNamedColors"))
        assertTrue(source.contains("applyTemplateForCategory("))
        assertFalse(source.contains("eventEntryTemplates.forEach"))
    }

    @Test
    fun eventEntryReminderLeadTimeUsesWheelPickerRow() {
        val source = readSource("ui/event/EventEntryScreen.kt")
        val eventEntry = source.substringAfter("fun EventInputForm(")
            .substringBefore("private fun formatMinutesOfDay(")

        assertTrue(eventEntry.contains("val reminderDayOptions = remember { (0..3650).toList() }"))
        assertTrue(eventEntry.contains("val reminderDayPresets = remember { listOf(0, 1, 7, 30) }"))
        assertTrue(eventEntry.contains("val reminderHourPresets = remember { listOf(0, 7, 10, 12, 18) }"))
        assertTrue(eventEntry.contains("var showCustomRemindDaysPicker by remember"))
        assertTrue(eventEntry.contains("SongWheelPickerDialog("))
        assertTrue(eventEntry.contains("title = stringResource(R.string.custom_remind_days_label)"))
        assertTrue(eventEntry.contains("items = reminderDayOptions"))
        assertTrue(eventEntry.contains("items = reminderDayPresets"))
        assertTrue(eventEntry.contains("items = reminderHourPresets"))
        assertTrue(eventEntry.contains("ReminderPresetChipRow("))
        assertTrue(eventEntry.contains("draftHour = hour"))
        assertFalse(eventEntry.contains("hour == 24"))
        assertFalse(eventEntry.contains("draftHour = if (hour == 24) 0 else hour"))
        assertTrue(eventEntry.contains("draftMinute = 0"))
        assertTrue(eventEntry.contains("label = stringResource(R.string.custom_remind_days_label)"))
        assertTrue(eventEntry.contains("onClick = { showCustomRemindDaysPicker = true }"))
        assertFalse(eventEntry.contains("EventReminderLeadTimePresetRow("))
        assertFalse(eventEntry.contains("customRemindDaysInput"))
        assertFalse(eventEntry.contains("KeyboardOptions("))
    }

    @Test
    fun settingsScreensExpose315PreviewsAndReminderHealth() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")

        assertTrue(source.contains("SongMiniPreviewSurface("))
        assertTrue(source.contains("SongReminderStatusStrip("))
        assertTrue(source.contains("buildReminderStatus("))
    }

    @Test
    fun classicalToggleHasSwitchSemanticsAndComfortableTouchTarget() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val toggle = source.substringBetween(
            "fun ClassicalToggle(",
            "private val PRESET_COLOR_HEX"
        )

        assertTrue(toggle.contains(".defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)"))
        assertTrue(toggle.contains("role = Role.Switch"))
        assertTrue(toggle.contains("stateDescription ="))
        assertTrue(toggle.contains("contentAlignment = Alignment.Center"))
    }

    @Test
    fun displaySettingsExposeDirectControlsAndMotionSound() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val display = source.substringBetween(
            "fun DisplaySettingsContent(",
            "@Composable\nfun ReminderSettingsContent"
        )

        assertTrue(display.contains("settings_display_section_language_title"))
        assertTrue(display.contains("settings_display_section_home_title"))
        assertTrue(display.contains("settings_display_section_date_title"))
        assertTrue(display.contains("calendar_week_start_title"))
        assertTrue(display.contains("settings_motion_sound_title"))
        assertTrue(display.contains("SongSoundscape.preview("))
        assertTrue(display.contains("SettingsSwitchRow("))
        assertFalse(display.contains("ClassicalToggle("))
        assertFalse(display.contains("SettingsExpandableSection("))
        assertFalse(display.contains("SettingsGroupHeader(title = stringResource(R.string.settings_category_display_title))"))
    }

    @Test
    fun settingsScreenSupportsTwoPaneTabletPredictiveBackAndGroupedCards() {
        val screen = readSource("ui/settings/SettingsScreen.kt")
        val components = readSource("ui/settings/SettingsComponents.kt")
        val about = readSource("ui/settings/AboutSettingsContent.kt")

        assertTrue(screen.contains("windowWidthClassFor("))
        assertTrue(screen.contains("WindowWidthClass.Expanded"))
        assertTrue(screen.contains("SettingsCategory.APPEARANCE"))
        assertTrue(screen.contains("PredictiveBackHandler("))
        assertTrue(screen.contains("AnimatedContent("))
        assertTrue(screen.contains("AnimationSpecs.lateralTweenIntOffset()"))
        assertTrue(screen.contains("SongPaperSurface("))
        assertTrue(screen.contains("InkRuleLine("))

        assertTrue(components.contains("MaterialTheme.colorScheme.secondary.copy(alpha = 0.88f)"))
        assertTrue(components.contains("AnimatedVisibility("))
        assertTrue(components.contains("semantics { heading() }"))
        assertFalse(components.contains(".heightIn(min = 44.dp)"))

        assertTrue(about.contains("MaterialTheme.colorScheme.background.luminance() < 0.5f"))
        assertTrue(about.contains("PathParser()"))
        assertFalse(about.contains("colorResource(R.color.logo_background)"))
    }

    @Test
    fun dataSettingsSeparatePrimaryBackupFromSecondaryExportFormats() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val data = source.substringBetween(
            "fun DataSettingsContent(",
            "@Composable\nfun AboutSettingsContent"
        )

        assertTrue(data.contains("settings_data_primary_group_title"))
        assertTrue(data.contains("settings_data_other_exports_title"))
        assertTrue(data.contains("SettingsExpandableSection("))
        assertFalse(data.contains("SettingsGroupHeader(title = stringResource(R.string.export_import))"))
    }

    @Test
    fun milestoneReminderLeadTimeUsesPresetChipsAndAccessibleDeleteTargets() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val milestones = source.substringBetween(
            "fun MilestoneNodesSettingsContent(",
            "@Composable\nfun DataSettingsContent"
        )

        assertTrue(milestones.contains("ReminderLeadTimePresetRow("))
        assertTrue(milestones.contains("leadTimePresets"))
        assertFalse(milestones.contains("SnapWheelPicker(\n                items = remindDayOptions"))
        assertTrue(milestones.contains(".size(40.dp)"))
        assertTrue(milestones.contains("cd_delete_custom_milestone"))
        assertFalse(milestones.contains("contentDescription = null"))
    }

    @Test
    fun reminderTimeSettingsUseValueRowsAndUnifiedWheelDialogs() {
        val source = readSource("ui/settings/SettingsSubScreens.kt")
        val remindersAndMilestones = source.substringBetween(
            "fun ReminderSettingsContent(",
            "@Composable\nfun DataSettingsContent"
        )

        assertTrue(remindersAndMilestones.contains("showDefaultEventReminderTimePicker"))
        assertTrue(remindersAndMilestones.contains("showMilestoneReminderTimePicker"))
        assertTrue(remindersAndMilestones.contains("SettingsValueRow("))
        assertTrue(remindersAndMilestones.countOccurrences("SongWheelPickerDialog(") >= 2)
        assertFalse(remindersAndMilestones.contains("SnapWheelPicker("))
        assertFalse(remindersAndMilestones.contains("items = remindHourOptions"))
        assertFalse(remindersAndMilestones.contains("items = remindMinuteOptions"))
    }

    @Test
    fun settingsUseUnifiedRowsAndSongToggles() {
        val componentSource = readSource("ui/settings/SettingsComponents.kt")
        val settingsSource = readSource("ui/settings/SettingsSubScreens.kt")
        val widgetSource = readSource("ui/settings/WidgetSettingsContent.kt")

        assertTrue(componentSource.contains("fun SongToggle("))
        assertTrue(componentSource.contains("fun SettingsRadioRow("))
        assertTrue(componentSource.contains("fun SettingsValueRow("))
        assertTrue(componentSource.contains("fun SettingsActionRow("))

        assertTrue(settingsSource.contains("SettingsRadioRow("))
        assertTrue(settingsSource.contains("SettingsValueRow("))
        assertTrue(settingsSource.contains("SettingsActionRow("))
        assertFalse(settingsSource.contains("private fun SettingsPickerValueRow("))
        assertFalse(settingsSource.contains("RadioButton("))

        assertTrue(widgetSource.contains("SongToggle("))
        assertFalse(widgetSource.contains("Switch("))
    }

    private fun String.substringBetween(start: String, end: String): String {
        val startIndex = indexOf(start)
        val endIndex = indexOf(end, startIndex + start.length)
        require(startIndex >= 0) { "Missing start marker: $start" }
        require(endIndex > startIndex) { "Missing end marker: $end" }
        return substring(startIndex, endIndex)
    }

    private fun String.countOccurrences(needle: String): Int {
        return Regex(Regex.escape(needle)).findAll(this).count()
    }

    private fun readSource(relative: String): String {
        if (relative == "ui/settings/SettingsSubScreens.kt") return com.example.timeapk.SettingsSourceFiles.combined()
        if (relative == "ui/detail/DetailScreen.kt") return com.example.timeapk.DetailSourceFiles.combined()
        if (relative == "ui/event/EventEntryScreen.kt") return com.example.timeapk.EventEntrySourceFiles.combined()
        val direct = File("src/main/java/com/example/timeapk/$relative")
        if (direct.exists()) {
            return direct.readText(Charsets.UTF_8)
        }
        val fromRoot = File("app/src/main/java/com/example/timeapk/$relative")
        require(fromRoot.exists()) { "Missing source file: $relative" }
        return fromRoot.readText(Charsets.UTF_8)
    }
}
