package com.example.timeapk

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.example.timeapk.data.LANG_ZH
import com.example.timeapk.data.THEME_PRESET_XUAN
import com.example.timeapk.ui.theme.DEFAULT_FONT_PRESET
import com.example.timeapk.ui.theme.AnimationSpecs
import com.example.timeapk.ui.theme.TimeAPKTheme
import com.example.timeapk.widget.WidgetDateBoundaryScheduler
import com.example.timeapk.widget.WidgetUpdater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val openEventIdState = mutableStateOf<Int?>(null)
    private val openShareEventIdState = mutableStateOf<Int?>(null)
    private val shortcutActionState = mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        val mode = LocalePreferenceMirror.read(newBase) ?: LANG_ZH
        super.attachBaseContext(LocaleUtils.wrapContext(newBase, mode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            updateOpenEventIdFromIntent(intent)
        }
        migrateLocaleMirror()
        setContent {
            val openEventId by openEventIdState
            val openShareEventId by openShareEventIdState
            val shortcutAction by shortcutActionState
            val app = applicationContext as TimeApplication
            val prefs = app.userPrefs
            val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = 0)
            val customBackgroundHex by prefs.customBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customSurfaceHex by prefs.customSurfaceHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customPrimaryHex by prefs.customPrimaryHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customOnBackgroundHex by prefs.customOnBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val fontPreset by prefs.fontPresetFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_FONT_PRESET)
            val appBaseFontScale by prefs.appBaseFontScaleFlow.collectAsStateWithLifecycle(initialValue = 1f)
            val reduceMotionEnabled by prefs.reduceMotionEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
            val dynamicColorEnabled by prefs.dynamicColorEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
            val themePreset by prefs.themePresetFlow.collectAsStateWithLifecycle(initialValue = THEME_PRESET_XUAN)

            SideEffect {
                val systemReducedMotion = !ValueAnimator.areAnimatorsEnabled()
                AnimationSpecs.setReducedMotionEnabled(reduceMotionEnabled || systemReducedMotion)
            }

            TimeAPKTheme(
                themeMode = themeMode,
                darkTheme = isSystemInDarkTheme(),
                dynamicColor = dynamicColorEnabled,
                themePreset = themePreset,
                fontPreset = fontPreset,
                baseFontScale = appBaseFontScale,
                customBackgroundHex = customBackgroundHex,
                customSurfaceHex = customSurfaceHex,
                customPrimaryHex = customPrimaryHex,
                customOnBackgroundHex = customOnBackgroundHex
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TimeApp(
                        initialOpenEventId = openEventId,
                        onOpenEventIdConsumed = {
                            openEventIdState.value = null
                            intent?.removeExtra(EXTRA_OPEN_EVENT_ID)
                            intent?.removeExtra("from_shortcut")
                            if (intent?.data?.scheme == DEEP_LINK_SCHEME) {
                                intent?.data = null
                            }
                        },
                        initialOpenShareEventId = openShareEventId,
                        onOpenShareEventIdConsumed = {
                            openShareEventIdState.value = null
                            intent?.removeExtra(EXTRA_OPEN_SHARE_EVENT_ID)
                            intent?.removeExtra(EXTRA_OPEN_SHARE)
                        },
                        shortcutAction = shortcutAction,
                        onShortcutConsumed = {
                            shortcutActionState.value = null
                            if (intent?.action == AppShortcutManager.ADD_DATE ||
                                intent?.action == AppShortcutManager.OPEN_CALENDAR
                            ) {
                                intent?.action = null
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateOpenEventIdFromIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Cheap safety net for the date boundary: the widget alarm can be delayed under Doze.
        WidgetUpdater.refreshCountdownWidgets(this)
        WidgetDateBoundaryScheduler.scheduleOrCancel(this)
        (application as? TimeApplication)?.installPendingUpdate(this)
    }

    private fun updateOpenEventIdFromIntent(intent: Intent) {
        val deepLinkEventId = parseDeepLinkEventId(intent)
        val openShareEventId = parseOpenShareEventId(intent, deepLinkEventId)
        val openEventId = intent.getIntExtra(EXTRA_OPEN_EVENT_ID, -1).takeIf { it >= 0 }
            ?: deepLinkEventId
            ?: openShareEventId
        openEventIdState.value = openEventId
        openShareEventIdState.value = openShareEventId
        if (openEventId != null) {
            AppShortcutManager.reportPinnedEventUsedIfApplicable(
                this,
                openEventId,
                AppShortcutManager.isPinnedShortcutIntent(intent)
            )
        }
        val shortcut = intent.action?.takeIf {
            it == AppShortcutManager.ADD_DATE || it == AppShortcutManager.OPEN_CALENDAR
        }
        shortcutActionState.value = shortcut
        when (shortcut) {
            AppShortcutManager.ADD_DATE -> AppShortcutManager.reportUsed(this, AppShortcutManager.SHORTCUT_ADD_DATE)
            AppShortcutManager.OPEN_CALENDAR -> AppShortcutManager.reportUsed(this, AppShortcutManager.SHORTCUT_OPEN_CALENDAR)
        }
    }

    private fun migrateLocaleMirror() {
        val app = applicationContext as TimeApplication
        lifecycleScope.launch {
            val stored = app.userPrefs.languageModeFlow.first()
            val mirrored = LocalePreferenceMirror.read(this@MainActivity)
            val platform = LocaleUtils.platformLocaleMode(this@MainActivity)
            val decision = resolveLocaleMirrorMigration(stored, mirrored, platform)
            if (decision.writeMirror) {
                LocalePreferenceMirror.write(this@MainActivity, platform ?: stored)
                if (decision.recreateActivity) recreate()
            }
            if (platform != null && platform != stored) {
                app.syncPlatformLocaleIfNeeded(enqueueRescheduleOnChange = true)
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_EVENT_ID = "open_event_id"
        const val EXTRA_OPEN_SHARE_EVENT_ID = "open_share_event_id"
        const val EXTRA_OPEN_SHARE = "open_share"
        private const val DEEP_LINK_SCHEME = "glimmer"
        private const val DEEP_LINK_HOST_EVENT = "event"

        internal fun parseDeepLinkEventId(intent: Intent?): Int? {
            val data = intent?.data ?: return null
            if (data.scheme != DEEP_LINK_SCHEME || data.host != DEEP_LINK_HOST_EVENT) return null
            return data.lastPathSegment?.toIntOrNull()?.takeIf { it >= 0 }
        }

        internal fun parseOpenShareEventId(intent: Intent?, fallbackEventId: Int? = null): Int? {
            if (intent == null) return null
            val explicitShareId = intent.getIntExtra(EXTRA_OPEN_SHARE_EVENT_ID, -1).takeIf { it >= 0 }
            if (explicitShareId != null) return explicitShareId
            if (intent.getBooleanExtra(EXTRA_OPEN_SHARE, false)) {
                return intent.getIntExtra(EXTRA_OPEN_EVENT_ID, -1).takeIf { it >= 0 } ?: fallbackEventId
            }
            return null
        }
    }
}
