package com.example.timeapk.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.room.withTransaction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.*
import com.example.timeapk.notifications.RescheduleAllWorker
import com.example.timeapk.notifications.rescheduleMilestoneReminders
import com.example.timeapk.notifications.scheduleReminder
import com.example.timeapk.notifications.ScheduleSyncManager
import com.example.timeapk.notifications.eventAfterScheduleSyncAttempt
import com.example.timeapk.notifications.enqueueMilestoneScheduleRetry
import com.example.timeapk.ui.components.SongDialogButton
import com.example.timeapk.ui.components.SongFormDialog
import com.example.timeapk.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.utils.eventDateToLocalDate
import com.example.timeapk.ui.common.EventImageStore
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import java.time.format.DateTimeFormatter


@Composable
fun DataSettingsContent(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as? TimeApplication
    if (app == null) return
    val repository = app.repository
    val scope = rememberCoroutineScope()

    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var importResultMessage by remember { mutableStateOf<String?>(null) }
    var pendingImportPreview by remember { mutableStateOf<PendingImportPreview?>(null) }
    val handedOffStagingDirs = remember { mutableSetOf<File>() }
    val currentPreview by rememberUpdatedState(pendingImportPreview)
    val importBusy by app.backupImportInProgress.collectAsStateWithLifecycle()
    val importProgress by app.backupImportProgress.collectAsStateWithLifecycle()
    val exportBusy by app.backupExportInProgress.collectAsStateWithLifecycle()
    var parseBusy by remember { mutableStateOf(false) }
    val backupBusy = importBusy || parseBusy
    val transferBusy = backupBusy || exportBusy

    fun clearPendingImportPreview(deleteStaging: Boolean = true) {
        if (deleteStaging) {
            pendingImportPreview?.stagedArchive?.stagingDir
                ?.takeIf { it !in handedOffStagingDirs }
                ?.deleteRecursively()
        }
        pendingImportPreview = null
    }

    DisposableEffect(Unit) {
        onDispose {
            val stagingDir = currentPreview?.stagedArchive?.stagingDir
            if (stagingDir != null && stagingDir !in handedOffStagingDirs) {
                stagingDir.deleteRecursively()
            }
        }
    }

    fun importFailureText(parseResult: BackupParseResult): String {
        return when (parseResult.failure) {
            BackupParseFailure.TOO_LARGE -> resources.getString(R.string.import_error_too_large)
            BackupParseFailure.EMPTY_FILE -> resources.getString(R.string.import_error_empty_file)
            BackupParseFailure.NO_EVENTS_FOUND -> resources.getString(R.string.import_error_no_events)
            BackupParseFailure.UNSUPPORTED_FORMAT,
            null -> resources.getString(R.string.import_error_unsupported_format)
        }
    }

    fun importResultText(
        preview: PendingImportPreview,
        executionResult: ImportExecutionResult
    ): String {
        return resources.getString(
            R.string.import_completed_detailed,
            preview.parseResult.recognizedCount,
            executionResult.successCount,
            preview.totalSkippedDuplicates,
            preview.parseResult.parseErrorCount + executionResult.failedCount,
            executionResult.warningCount
        )
    }

    suspend fun buildImportPreview(
        parseResult: BackupParseResult,
        stagedArchive: StagedBackupArchivePayload? = null
    ): PendingImportPreview? {
        if (parseResult.failure != null) {
            stagedArchive?.stagingDir?.deleteRecursively()
            importResultMessage = importFailureText(parseResult)
            return null
        }
        val existingEvents = repository.getAllEventsSnapshot()
        val categoryResolution = com.example.timeapk.data.resolveImportedCategories(
            events = parseResult.events,
            drafts = parseResult.categoryDrafts,
            existing = app.categoryRepository.getAllSnapshot()
        )
        val duplicateFilter = if (stagedArchive == null) {
            filterExistingDuplicateEvents(categoryResolution.events, existingEvents)
        } else {
            matchArchiveDuplicates(categoryResolution.events, existingEvents) { source, existing ->
                val stagedFile = source.imagePath?.let(stagedArchive.stagedImages::get)
                val file = existing.imagePath?.let { EventImageStore.fileFor(context, it) }
                when {
                    stagedFile == null -> existing.imagePath == null
                    file == null -> false
                    else -> filesHaveIdenticalBytes(stagedFile, file)
                }
            }
        }
        val usedCategoryIds = duplicateFilter.importableEvents.mapTo(mutableSetOf()) { it.category }
        return PendingImportPreview(
            parseResult = parseResult,
            importableEvents = duplicateFilter.importableEvents,
            existingDuplicateCount = duplicateFilter.existingDuplicateCount,
            newCategories = categoryResolution.newCategories.filter { stagedArchive != null || it.id in usedCategoryIds },
            stagedArchive = stagedArchive,
            matchedEventIds = duplicateFilter.matchedEventIds,
            hadExistingEvents = existingEvents.isNotEmpty()
        )
    }

    suspend fun importEvents(preview: PendingImportPreview): Pair<PendingImportPreview, ImportExecutionResult> {
        var warningCount = 0
        val preferredCalendarId = app.userPrefs.scheduleTargetCalendarIdFlow.first()
        val useRRuleSync = app.userPrefs.scheduleUseRRuleSyncFlow.first()
        val imageOwner = "backup-${UUID.randomUUID()}"
        val restoredImages = mutableMapOf<String, String>()
        val eventIds = mutableMapOf<Int, Int>()
        val freshPreview = checkNotNull(buildImportPreview(preview.parseResult, preview.stagedArchive))
        val inserted = try {
            freshPreview.stagedArchive?.let { staged ->
                freshPreview.importableEvents.mapNotNullTo(linkedSetOf(), Event::imagePath).forEach { source ->
                    val stagedFile = staged.stagedImages[source]
                        ?: throw IOException("Missing staged backup image")
                    restoredImages[source] = EventImageStore.importBackupImageFromFile(
                        context = context,
                        owner = imageOwner,
                        stagedFile = stagedFile
                    )
                }
            }
            app.database.withTransaction {
                eventIds.putAll(freshPreview.matchedEventIds)
                app.categoryRepository.insertAll(freshPreview.newCategories)
                freshPreview.importableEvents.map { event ->
                    val image = event.imagePath?.let(restoredImages::getValue)
                    val pending = event.copy(id = 0, imagePath = image).sanitizedReminderConfig()
                    val id = repository.insertEvent(pending).toInt()
                    eventIds[event.id] = id
                    pending.copy(id = id)
                }
            }
        } finally {
            if (restoredImages.isNotEmpty() || freshPreview.stagedArchive != null) {
                withContext(NonCancellable + Dispatchers.IO) {
                    EventImageStore.replaceDraftReferences(context, imageOwner, emptySet())
                }
            }
        }

        freshPreview.stagedArchive?.let { archive ->
            app.userPrefs.restoreBackupOrdering(archive.ordering, eventIds, freshPreview.hadExistingEvents)
        }

        // Reminders and widgets are updated after the database transaction commits.
        var successCount = 0
        val totalToImport = inserted.size
        inserted.forEachIndexed { index, savedEvent ->
            app.backupImportProgress.value = (index + 1) to totalToImport
            var hasWarning = false
            if (!savedEvent.isArchived && (savedEvent.remindEnabled || savedEvent.syncToScheduleEnabled)) {
                try {
                    scheduleReminder(context, savedEvent)
                } catch (_: Exception) {
                    hasWarning = true
                }
            }

            val syncResult = try {
                if (!savedEvent.isArchived && savedEvent.syncToScheduleEnabled) {
                    ScheduleSyncManager.syncReminderSeries(
                        context = context,
                        event = savedEvent,
                        preferredCalendarId = preferredCalendarId,
                        useRRuleSync = useRRuleSync
                    )
                } else null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                hasWarning = true
                null
            }

            if (syncResult != null) {
                if (syncResult.error != null) hasWarning = true
                try {
                    if (!repository.updateScheduleSyncState(
                        savedEvent, eventAfterScheduleSyncAttempt(savedEvent, syncResult)
                    )) {
                        hasWarning = true
                        RescheduleAllWorker.enqueue(app, "import_schedule_conflict")
                    }
                } catch (_: Exception) {
                    hasWarning = true
                }
            }

            successCount += 1
            if (hasWarning) {
                warningCount += 1
            }
        }

        if (successCount > 0 || freshPreview.stagedArchive != null) {
            try {
                val milestoneResult = rescheduleMilestoneReminders(app)
                if (!milestoneResult.isSuccess) {
                    warningCount += 1
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                warningCount += 1
                enqueueMilestoneScheduleRetry(context)
            }
            try {
                WidgetUpdater.refreshCountdownWidgets(context)
            } catch (_: Exception) {
                warningCount += 1
            }
        }

        return freshPreview to ImportExecutionResult(successCount, 0, warningCount)
    }

    suspend fun parseBytesForPreview(bytes: ByteArray) {
        clearPendingImportPreview()
        val parseResult = withContext(Dispatchers.Default) { parseEventsFromBackupBytesDetailed(bytes) }
        pendingImportPreview = buildImportPreview(parseResult)
    }

    suspend fun writeExportBytes(uri: Uri, bytes: ByteArray): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(bytes)
                } != null
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun showExportSaveResult(success: Boolean) {
        snackbarHostState.showSnackbar(
            resources.getString(
                if (success) R.string.export_file_saved else R.string.export_file_failed
            )
        )
    }

    suspend fun shareTextOrFileExport(payload: String, mimeType: String, fileName: String) {
        val bytes = withContext(Dispatchers.Default) { payload.toByteArray(Charsets.UTF_8) }
        val sent = withContext(Dispatchers.IO) {
            try {
                if (mimeType == "application/json" && bytes.size > MAX_STREAMING_JSON_IMPORT_BYTES) {
                    return@withContext false
                }
                val intent = if (bytes.size > SHARE_INLINE_TEXT_LIMIT_BYTES) {
                    val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
                    val cutoff = System.currentTimeMillis() - SHARE_CACHE_TTL_MS
                    shareDir.listFiles()?.forEach { old ->
                        if (old.isFile && old.lastModified() < cutoff) old.delete()
                    }
                    val baseName = fileName.substringBeforeLast('.')
                    val ext = fileName.substringAfterLast('.', "txt")
                    val tempFile = File.createTempFile("$baseName-", ".$ext", shareDir)
                    tempFile.outputStream().use { out -> out.write(bytes) }
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        tempFile
                    )
                    Intent(Intent.ACTION_SEND).apply {
                        type = mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = android.content.ClipData.newUri(context.contentResolver, fileName, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } else {
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, payload as CharSequence)
                    }
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(Intent.createChooser(intent, null))
                }
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        }
        if (!sent) {
            snackbarHostState.showSnackbar(resources.getString(R.string.export_file_failed))
        }
    }

    val importFromFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        if (parseBusy || app.backupImportInProgress.value) return@rememberLauncherForActivityResult
        parseBusy = true
        scope.launch {
            val stagingDir = File(context.cacheDir, "backup-stage-${UUID.randomUUID()}")
            try {
                importResultMessage = null
                clearPendingImportPreview()
                val preview = withContext(Dispatchers.IO) {
                    val (parsed, staged) = context.contentResolver.openInputStream(uri)?.use { stream ->
                        parseBackupImportToStagingDir(stream, stagingDir)
                    } ?: throw IOException("Backup stream unavailable")
                    buildImportPreview(parsed, staged)
                }
                pendingImportPreview = preview
            } catch (cancelled: CancellationException) {
                stagingDir.deleteRecursively()
                throw cancelled
            } catch (large: BackupInputTooLargeException) {
                stagingDir.deleteRecursively()
                importResultMessage = resources.getString(
                    if (large.archive) R.string.import_error_zip_limits else R.string.import_error_too_large
                )
                clearPendingImportPreview()
            } catch (_: Exception) {
                stagingDir.deleteRecursively()
                importResultMessage = resources.getString(R.string.import_error_read_failed)
                clearPendingImportPreview()
            } finally {
                parseBusy = false
            }
        }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        if (!app.backupExportInProgress.compareAndSet(false, true)) return@rememberLauncherForActivityResult
        app.launchAppTask {
            val saved = try {
                withContext(Dispatchers.IO) {
                    try {
                        val (events, categories) = app.database.withTransaction {
                            repository.getAllEventsSnapshot() to app.categoryRepository.getAllSnapshot()
                        }
                        val bytes = events.toJsonString(categories).toByteArray(Charsets.UTF_8)
                        if (bytes.size > MAX_STREAMING_JSON_IMPORT_BYTES) {
                            false
                        } else {
                            writeExportBytes(uri, bytes)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        false
                    }
                }
            } finally {
                app.backupExportInProgress.value = false
            }
            scope.launch(Dispatchers.Main) { showExportSaveResult(saved) }
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        if (!app.backupExportInProgress.compareAndSet(false, true)) return@rememberLauncherForActivityResult
        app.launchAppTask {
            val saved = try {
                withContext(Dispatchers.IO) {
                    try {
                        val bytes = repository.getAllEventsSnapshot().toCsvString().toByteArray(Charsets.UTF_8)
                        writeExportBytes(uri, bytes)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        false
                    }
                }
            } finally {
                app.backupExportInProgress.value = false
            }
            scope.launch(Dispatchers.Main) { showExportSaveResult(saved) }
        }
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        if (!app.backupExportInProgress.compareAndSet(false, true)) return@rememberLauncherForActivityResult
        app.launchAppTask {
            val owner = "backup-${UUID.randomUUID()}"
            val saved = try {
                withContext(Dispatchers.IO) {
                    var temp: File? = null
                    try {
                        temp = File.createTempFile("glimmer-backup-", ".zip", context.cacheDir)
                        val (events, categories) = app.database.withTransaction {
                            repository.getAllEventsSnapshot() to app.categoryRepository.getAllSnapshot()
                        }
                        val images = events.mapNotNullTo(mutableSetOf(), Event::imagePath)
                        check(images.isEmpty() || EventImageStore.retainDraftReferences(context, owner, images))
                        val ordering = app.userPrefs.getBackupOrdering()
                        temp.outputStream().use { output ->
                            BackupArchiveCodec.write(output, events, categories, ordering) { image ->
                                EventImageStore.fileFor(context, image)?.inputStream()
                                    ?: throw IOException("Backup image unavailable")
                            }
                        }
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            temp.inputStream().use { it.copyTo(output) }
                        } != null
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        false
                    } finally {
                        temp?.delete()
                        withContext(NonCancellable) {
                            EventImageStore.replaceDraftReferences(context, owner, emptySet())
                        }
                    }
                }
            } finally {
                app.backupExportInProgress.value = false
            }
            scope.launch(Dispatchers.Main) { showExportSaveResult(saved) }
        }
    }

    if (showImportDialog) {
        val importCompleted = importProgress?.first ?: 0
        val importTotal = importProgress?.second ?: 0
        SongFormDialog(
            title = stringResource(R.string.import_events),
            onDismissRequest = {
                if (!backupBusy) {
                    showImportDialog = false
                    importResultMessage = null
                    clearPendingImportPreview()
                }
            },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = importJsonText,
                        enabled = !backupBusy,
                        onValueChange = {
                            if (it.length > MAX_BACKUP_IMPORT_BYTES) {
                                importResultMessage = resources.getString(R.string.import_error_too_large)
                                return@OutlinedTextField
                            }
                            importJsonText = it
                            clearPendingImportPreview()
                            importResultMessage = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                        placeholder = { Text(stringResource(R.string.import_hint)) },
                        maxLines = 8,
                        shape = RoundedCornerShape(4.dp)
                    )
                    OutlinedButton(
                        onClick = { importFromFileLauncher.launch("*/*") },
                        enabled = !backupBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(stringResource(R.string.import_from_file))
                    }
                    importResultMessage?.let { msg ->
                        Text(msg, color = MaterialTheme.colorScheme.primary)
                    }
                    if (backupBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            if (importBusy && importTotal > 0) {
                                stringResource(R.string.import_progress, importCompleted, importTotal)
                            } else stringResource(R.string.import_working)
                        )
                    }
                    pendingImportPreview?.let { preview ->
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
                        )
                        Text(
                            text = stringResource(
                                R.string.import_preview_summary,
                                preview.parseResult.recognizedCount,
                                preview.importableEvents.size,
                                preview.totalSkippedDuplicates,
                                preview.parseResult.parseErrorCount
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (preview.importableEvents.isEmpty() && preview.stagedArchive == null) {
                            Text(
                                text = stringResource(R.string.import_preview_empty_after_duplicates),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val sampleEvents = preview.importableEvents.take(5)
                            sampleEvents.forEach { event ->
                                Text(
                                    text = "${event.title} · ${formatImportPreviewDate(event)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val remaining = preview.importableEvents.size - sampleEvents.size
                            if (remaining > 0) {
                                Text(
                                    text = pluralStringResource(R.plurals.import_preview_more, remaining, remaining),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            buttons = {
                SongDialogButton(
                    text = stringResource(R.string.delete_confirm_cancel),
                    enabled = !backupBusy,
                    onClick = {
                        showImportDialog = false
                        importResultMessage = null
                        clearPendingImportPreview()
                    }
                )
                Spacer(modifier = Modifier.width(4.dp))
                SongDialogButton(
                    text = stringResource(
                        if (pendingImportPreview == null) {
                            R.string.import_preview_action
                        } else {
                            R.string.import_events
                        }
                    ),
                    enabled = !backupBusy && (pendingImportPreview?.let {
                        it.stagedArchive != null || it.importableEvents.isNotEmpty()
                    } ?: importJsonText.isNotBlank()),
                    onClick = {
                        if (parseBusy || app.backupImportInProgress.value) return@SongDialogButton
                        val preview = pendingImportPreview
                        if (preview == null) {
                            parseBusy = true
                            val inputText = importJsonText
                            scope.launch {
                                try {
                                    importResultMessage = null
                                    val bytes = withContext(Dispatchers.Default) {
                                        inputText.toByteArray(Charsets.UTF_8)
                                    }
                                    parseBytesForPreview(bytes)
                                } finally { parseBusy = false }
                            }
                        } else if (app.backupImportInProgress.compareAndSet(false, true)) {
                            val stagingDir = preview.stagedArchive?.stagingDir
                            stagingDir?.let(handedOffStagingDirs::add)
                            app.backupImportProgress.value = 0 to preview.importableEvents.size
                            app.launchAppTask {
                                try {
                                    val (freshPreview, executionResult) = withContext(Dispatchers.IO) {
                                        importEvents(preview)
                                    }
                                    withContext(Dispatchers.Main) {
                                        importResultMessage = importResultText(freshPreview, executionResult)
                                        clearPendingImportPreview(deleteStaging = false)
                                        if (executionResult.successCount > 0) importJsonText = ""
                                    }
                                } catch (cancelled: CancellationException) {
                                    RescheduleAllWorker.enqueue(app, "import_interrupted")
                                    throw cancelled
                                } catch (_: Exception) {
                                    RescheduleAllWorker.enqueue(app, "import_interrupted")
                                    withContext(Dispatchers.Main) {
                                        clearPendingImportPreview(deleteStaging = false)
                                        importResultMessage = resources.getString(R.string.import_execution_failed)
                                    }
                                } finally {
                                    stagingDir?.deleteRecursively()
                                    app.backupImportProgress.value = null
                                    app.backupImportInProgress.value = false
                                }
                            }
                        }
                    }
                )
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        SettingsGroupHeader(title = stringResource(R.string.settings_data_primary_group_title))
        Text(
            text = stringResource(R.string.export_images_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
        )
        if (importBusy) {
            val completed = importProgress?.first ?: 0
            val total = importProgress?.second ?: 0
            Text(
                if (total > 0) stringResource(R.string.import_progress, completed, total)
                else stringResource(R.string.import_working)
            )
        }

        SettingsActionRow(
            label = stringResource(R.string.export_complete_zip),
            supportingText = stringResource(R.string.export_complete_zip_summary),
            onClick = {
                if (!transferBusy) saveZipLauncher.launch("glimmer-backup.zip")
            }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))

        SettingsActionRow(
            label = stringResource(R.string.import_events),
            supportingText = stringResource(R.string.import_events_summary),
            onClick = {
                if (!transferBusy) {
                    showImportDialog = true
                    importJsonText = ""
                    importResultMessage = null
                    clearPendingImportPreview()
                }
            }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))

        Spacer(modifier = Modifier.height(12.dp))
        SettingsExpandableSection(
            title = stringResource(R.string.settings_data_other_exports_title),
            summary = stringResource(R.string.settings_data_other_exports_summary),
            initiallyExpanded = false
        ) {
            SettingsActionRow(
                label = stringResource(R.string.export_events),
                onClick = {
                    if (!transferBusy) scope.launch {
                        val events = repository.getAllEventsSnapshot()
                        val json = events.toJsonString(app.categoryRepository.getAllSnapshot())
                        shareTextOrFileExport(json, "application/json", "timeapk-events.json")
                    }
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))

            SettingsActionRow(
                label = stringResource(R.string.export_events_file),
                onClick = {
                    if (!transferBusy) saveJsonLauncher.launch("timeapk-events.json")
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))

            SettingsActionRow(
                label = stringResource(R.string.export_csv),
                onClick = {
                    if (!transferBusy) scope.launch {
                        val events = repository.getAllEventsSnapshot()
                        val csv = events.toCsvString()
                        shareTextOrFileExport(csv, "text/csv", "timeapk-events.csv")
                    }
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))

            SettingsActionRow(
                label = stringResource(R.string.export_csv_file),
                onClick = {
                    if (!transferBusy) saveCsvLauncher.launch("timeapk-events.csv")
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))

            SettingsActionRow(
                label = stringResource(R.string.export_plain_text),
                onClick = {
                    if (!transferBusy) scope.launch {
                        val events = repository.getAllEventsSnapshot()
                        val text = events.toPlainTextListString(
                            resources.getString(R.string.days_left_label),
                            resources.getString(R.string.days_past_label),
                            resources.getString(R.string.days_left)
                        )
                        shareTextOrFileExport(text, "text/plain", "timeapk-events.txt")
                    }
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong))
        }
    }
}

private data class PendingImportPreview(
    val parseResult: BackupParseResult,
    val importableEvents: List<Event>,
    val existingDuplicateCount: Int,
    val newCategories: List<com.example.timeapk.data.Category> = emptyList(),
    val stagedArchive: StagedBackupArchivePayload? = null,
    val matchedEventIds: Map<Int, Int> = emptyMap(),
    val hadExistingEvents: Boolean = false
) {
    val totalSkippedDuplicates: Int
        get() = parseResult.skippedDuplicateCount + existingDuplicateCount
}

private data class ImportExecutionResult(
    val successCount: Int,
    val failedCount: Int,
    val warningCount: Int
)



private const val SHARE_INLINE_TEXT_LIMIT_BYTES = 128 * 1024
private const val SHARE_CACHE_TTL_MS = 24L * 60 * 60 * 1000L

private fun filesHaveIdenticalBytes(first: File, second: File): Boolean {
    if (!first.isFile || !second.isFile || first.length() != second.length()) return false
    val bufferA = ByteArray(DEFAULT_BUFFER_SIZE)
    val bufferB = ByteArray(DEFAULT_BUFFER_SIZE)
    return first.inputStream().use { streamA ->
        second.inputStream().use { streamB ->
            while (true) {
                val readA = streamA.read(bufferA)
                val readB = streamB.read(bufferB)
                if (readA != readB) return@use false
                if (readA < 0) return@use true
                for (i in 0 until readA) {
                    if (bufferA[i] != bufferB[i]) return@use false
                }
            }
            false
        }
    }
}


private fun formatImportPreviewDate(event: Event): String {
    return eventDateToLocalDate(event.date).format(DateTimeFormatter.ISO_LOCAL_DATE)
}
