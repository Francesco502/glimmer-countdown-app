package com.example.timeapk.ui.settings

import androidx.core.net.toUri
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.timeapk.BuildConfig
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongPaperSurface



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
        SongPaperSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            backgroundColor = MaterialTheme.colorScheme.surface,
            borderColor = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val brandShape = RoundedCornerShape(SongDesignTokens.RadiusLg.dp)
                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                val emblemBg = if (isDark) Color(0xFF1B2220) else Color(0xFFF6F3EB)
                val emblemInk = if (isDark) Color(0xFFEEECE3) else Color(0xFF242E2A)
                val emblemCeladon = if (isDark) Color(0xFF8BB3B8) else Color(0xFF3E6675)
                val inkPath = remember {
                    PathParser().parsePathString(
                        "M 824.66,290.57 C 962.65,383.65 1020.46,558.11 965.36,715.17 " +
                            "C 910.26,872.23 756.12,972.33 590.22,958.79 " +
                            "C 424.33,945.24 288.46,821.47 259.56,657.56 " +
                            "C 326.42,755.43 439.77,810.98 558.08,803.86 " +
                            "C 676.40,796.73 782.27,727.98 836.90,622.79 " +
                            "C 891.53,517.61 886.88,391.46 824.66,290.57 Z"
                    ).toPath()
                }
                val celadonPath = remember {
                    PathParser().parsePathString(
                        "M 670.00,352.00 C 638.00,460.00 514.00,620.00 354.00,620.00 " +
                            "C 322.00,620.00 302.00,610.00 302.00,594.00 " +
                            "C 302.00,570.00 328.00,542.00 362.00,542.00 " +
                            "C 490.00,542.00 602.00,460.00 670.00,352.00 Z"
                    ).toPath()
                }
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(brandShape)
                        .background(emblemBg, brandShape)
                        .border(
                            BorderStroke(
                                SongDesignTokens.BorderWidth.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
                            ),
                            brandShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        scale(scale = size.minDimension / 1254f, pivot = Offset.Zero) {
                            drawPath(path = inkPath, color = emblemInk)
                            drawPath(path = celadonPath, color = emblemCeladon)
                        }
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.about_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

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
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.about_family_signature),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
