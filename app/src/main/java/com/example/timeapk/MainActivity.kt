package com.example.timeapk

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import com.example.timeapk.ui.theme.FONT_PRESET_NOTO_SERIF_SC
import com.example.timeapk.ui.theme.AnimationSpecs
import com.example.timeapk.ui.theme.TimeAPKTheme
import com.example.timeapk.widget.WidgetDateBoundaryScheduler
import com.example.timeapk.widget.WidgetUpdater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val openEventIdState = mutableStateOf<Int?>(null)
    private val shortcutActionState = mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        val mode = LocalePreferenceMirror.read(newBase) ?: LANG_ZH
        super.attachBaseContext(LocaleUtils.wrapContext(newBase, mode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            updateOpenEventIdFromIntent(intent)
        }
        migrateLocaleMirror()
        setContent {
            val openEventId by openEventIdState
            val shortcutAction by shortcutActionState
            val app = applicationContext as TimeApplication
            val prefs = app.userPrefs
            val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = 0)
            val customBackgroundHex by prefs.customBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customSurfaceHex by prefs.customSurfaceHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customPrimaryHex by prefs.customPrimaryHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val customOnBackgroundHex by prefs.customOnBackgroundHexFlow.collectAsStateWithLifecycle(initialValue = null)
            val fontPreset by prefs.fontPresetFlow.collectAsStateWithLifecycle(initialValue = FONT_PRESET_NOTO_SERIF_SC)
            val appBaseFontScale by prefs.appBaseFontScaleFlow.collectAsStateWithLifecycle(initialValue = 1f)
            val reduceMotionEnabled by prefs.reduceMotionEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
            val dynamicColorEnabled by prefs.dynamicColorEnabledFlow.collectAsStateWithLifecycle(initialValue = false)

            SideEffect {
                val systemReducedMotion = !ValueAnimator.areAnimatorsEnabled()
                AnimationSpecs.setReducedMotionEnabled(reduceMotionEnabled || systemReducedMotion)
            }

            TimeAPKTheme(
                themeMode = themeMode,
                darkTheme = isSystemInDarkTheme(),
                dynamicColor = dynamicColorEnabled,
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
                            intent?.removeExtra("open_event_id")
                            intent?.removeExtra("from_shortcut")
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
        val openEventId = intent.getIntExtra("open_event_id", -1).takeIf { it >= 0 }
        openEventIdState.value = openEventId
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
}
