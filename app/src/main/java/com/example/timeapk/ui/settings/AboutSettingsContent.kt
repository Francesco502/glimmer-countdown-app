package com.example.timeapk.ui.settings

import androidx.core.net.toUri
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.timeapk.BuildConfig
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.example.timeapk.ui.theme.SongDesignTokens



@Composable
fun AboutSettingsContent(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as? TimeApplication
    if (app == null) return
    val scope = rememberCoroutineScope()
    val directApkUpdatesEnabled = BuildConfig.DIRECT_APK_UPDATES_ENABLED

    var updateCheckInProgress by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    val automaticUpdate by app.userPrefs.automaticUpdateSettings.collectAsStateWithLifecycle(
        com.example.timeapk.update.AutomaticUpdateSettings()
    )

    fun startUpdateCheck() {
        if (updateCheckInProgress) return
        updateCheckInProgress = true
        scope.launch {
            val result = try {
                app.updateChecker.checkUpdate()
            } catch (cancellation: CancellationException) {
                updateCheckInProgress = false
                throw cancellation
            } catch (_: Exception) {
                updateCheckInProgress = false
                snackbarHostState.showSnackbar(
                    resources.getString(R.string.update_error),
                    withDismissAction = true
                )
                return@launch
            }
            updateCheckInProgress = false
            app.rememberAvailableUpdate(result)
            if (result.hasUpdate) app.showUpdateDetails(result)
            when {
                result.checkFailed -> snackbarHostState.showSnackbar(
                    resources.getString(
                        when (result.failureKind) {
                            com.example.timeapk.update.UpdateFailureKind.VERSION_UNRECOGNIZED ->
                                R.string.update_error_version_unrecognized
                            com.example.timeapk.update.UpdateFailureKind.INVALID_RELEASE ->
                                R.string.update_error_invalid_release
                            else -> R.string.update_error
                        }
                    ),
                    withDismissAction = true
                )
                !result.hasUpdate -> snackbarHostState.showSnackbar(
                    resources.getString(R.string.update_latest),
                    withDismissAction = true
                )
            }
        }
    }

    if (showLicensesDialog) {
        FontLicensesDialog(context = context, onDismissRequest = { showLicensesDialog = false })
    }

    fun openExternalPage(url: String) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: android.content.ActivityNotFoundException) {
            scope.launch { snackbarHostState.showSnackbar(url, withDismissAction = true) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        // The sub-screen top bar already shows the page title; no duplicate header here.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME ?: ""),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))

        if (directApkUpdatesEnabled) {
            SettingsSwitchRow(
                title = stringResource(R.string.update_auto_check),
                checked = automaticUpdate.enabled,
                onCheckedChange = { enabled -> scope.launch { app.userPrefs.setAutomaticUpdateEnabled(enabled) } }
            )
            SettingsActionRow(
                label = stringResource(R.string.settings_check_update),
                supportingText = if (updateCheckInProgress) {
                    stringResource(R.string.settings_check_update_loading)
                } else {
                    null
                },
                onClick = { startUpdateCheck() }
            )
        } else {
            Text(
                text = stringResource(R.string.settings_updates_managed_by_store),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))

        SettingsActionRow(
            label = stringResource(R.string.about_source_code),
            supportingText = GLIMMER_SOURCE_URL.removePrefix("https://"),
            onClick = { openExternalPage(GLIMMER_SOURCE_URL) }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))

        SettingsActionRow(
            label = stringResource(R.string.about_feedback),
            supportingText = stringResource(R.string.about_feedback_desc),
            onClick = { openExternalPage(GLIMMER_ISSUES_URL) }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))

        SettingsActionRow(
            label = stringResource(R.string.about_licenses),
            supportingText = stringResource(R.string.about_licenses_fonts),
            onClick = { showLicensesDialog = true }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = com.example.timeapk.ui.theme.SongDesignTokens.BorderAlphaStrong))
    }
}
