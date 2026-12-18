package com.example.timeapk

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

internal object AppShortcutManager {
    const val SHORTCUT_ADD_DATE = "add_date"
    const val SHORTCUT_OPEN_CALENDAR = "open_calendar"
    const val ADD_DATE = "com.example.timeapk.action.ADD_DATE"
    const val OPEN_CALENDAR = "com.example.timeapk.action.OPEN_CALENDAR"
    private const val PINNED_PREFIX = "pinned_event_"
    private const val EXTRA_FROM_SHORTCUT = "from_shortcut"

    fun reportUsed(context: Context, shortcutId: String) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        runCatching { manager.reportShortcutUsed(shortcutId) }
    }

    fun reportPinnedEventUsedIfApplicable(context: Context, eventId: Int, fromShortcut: Boolean = false) {
        if (fromShortcut) {
            reportUsed(context, "$PINNED_PREFIX$eventId")
        }
    }

    fun isPinnedShortcutIntent(intent: Intent?): Boolean =
        intent?.getBooleanExtra(EXTRA_FROM_SHORTCUT, false) == true

    suspend fun observePinnedEvents(app: TimeApplication) = withContext(Dispatchers.IO) {
        val manager = app.getSystemService(ShortcutManager::class.java) ?: return@withContext
        val component = ComponentName(app, MainActivity::class.java)
        combine(
            app.repository.getAllEvents(),
            app.userPrefs.pinnedEventIdsFlow,
            app.userPrefs.languageModeFlow
        ) { events, pinned, _ ->
            val active = events.filterNot { it.isArchived }.associateBy { it.id }
            val dynamic = pinned.mapNotNull { id -> active[id]?.let { id to it.title } }.take(2)
            active.mapValues { it.value.title } to dynamic
        }.distinctUntilChanged().collect { (activeTitlesById, pinned) ->
            try {
                val localized = LocaleUtils.localizedContext(app)
                val fallbackLabel = localized.getString(R.string.app_name)
                val limit = (manager.maxShortcutCountPerActivity - manager.manifestShortcuts.size).coerceIn(0, 2)
                val targetPinned = pinned.take(limit)
                val shortcuts = targetPinned.mapIndexed { rank, (id, title) ->
                    buildShortcut(app, component, id, title, fallbackLabel, rank)
                }

                val currentDynamicSignature = manager.dynamicShortcuts.map { info ->
                    ShortcutSignature(
                        id = info.id,
                        shortLabel = info.shortLabel?.toString(),
                        longLabel = info.longLabel?.toString(),
                        rank = info.rank
                    )
                }
                val targetDynamicSignature = shortcuts.map { info ->
                    ShortcutSignature(
                        id = info.id,
                        shortLabel = info.shortLabel?.toString(),
                        longLabel = info.longLabel?.toString(),
                        rank = info.rank
                    )
                }
                if (currentDynamicSignature != targetDynamicSignature) {
                    if (!manager.setDynamicShortcuts(shortcuts)) {
                        Log.w("AppShortcuts", "Shortcut updates are rate limited")
                    }
                }

                syncPinnedLauncherShortcuts(app, manager, component, activeTitlesById, fallbackLabel)
            } catch (locked: IllegalStateException) {
                Log.w("AppShortcuts", "Unable to update launcher shortcuts", locked)
            }
        }
    }

    private fun syncPinnedLauncherShortcuts(
        app: TimeApplication,
        manager: ShortcutManager,
        component: ComponentName,
        activeTitlesById: Map<Int, String>,
        fallbackLabel: String
    ) {
        val pinnedShortcuts = manager.pinnedShortcuts
        if (pinnedShortcuts.isEmpty()) return

        val toUpdate = mutableListOf<ShortcutInfo>()
        val toEnable = mutableListOf<String>()
        val toDisable = mutableListOf<String>()

        pinnedShortcuts.forEach { info ->
            if (!info.id.startsWith(PINNED_PREFIX)) return@forEach
            val eventId = info.id.removePrefix(PINNED_PREFIX).toIntOrNull() ?: return@forEach
            val activeTitle = activeTitlesById[eventId]
            if (activeTitle == null) {
                if (info.isEnabled) toDisable += info.id
            } else {
                if (!info.isEnabled) toEnable += info.id
                val fullLabel = activeTitle.trim().ifEmpty { fallbackLabel }
                val shortLabel = fullLabel.take(10)
                if (info.shortLabel?.toString() != shortLabel || info.longLabel?.toString() != fullLabel) {
                    toUpdate += buildShortcut(app, component, eventId, activeTitle, fallbackLabel, info.rank)
                }
            }
        }
        if (toEnable.isNotEmpty()) manager.enableShortcuts(toEnable)
        if (toUpdate.isNotEmpty()) manager.updateShortcuts(toUpdate)
        if (toDisable.isNotEmpty()) {
            manager.disableShortcuts(
                toDisable,
                LocaleUtils.localizedContext(app).getString(R.string.shortcut_event_unavailable)
            )
        }
    }

    private fun buildShortcut(
        app: Context,
        component: ComponentName,
        id: Int,
        title: String,
        fallbackLabel: String,
        rank: Int
    ): ShortcutInfo {
        val fullLabel = title.trim().ifEmpty { fallbackLabel }
        val shortLabel = fullLabel.take(10)
        return ShortcutInfo.Builder(app, "$PINNED_PREFIX$id")
            .setActivity(component)
            .setRank(rank)
            .setShortLabel(shortLabel)
            .setLongLabel(fullLabel)
            .setIcon(Icon.createWithResource(app, R.drawable.ic_shortcut_event))
            .setIntent(Intent(Intent.ACTION_VIEW).setComponent(component).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("open_event_id", id)
                putExtra(EXTRA_FROM_SHORTCUT, true)
            })
            .build()
    }

    private data class ShortcutSignature(
        val id: String,
        val shortLabel: String?,
        val longLabel: String?,
        val rank: Int
    )
}
