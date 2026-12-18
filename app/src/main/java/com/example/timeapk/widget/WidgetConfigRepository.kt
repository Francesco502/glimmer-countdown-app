package com.example.timeapk.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal val Context.widgetConfigDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "widget_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

private val WIDGET_DEFAULT_CONFIG_JSON = stringPreferencesKey("widget_default_config_json")
private val WIDGET_INSTANCE_CONFIGS_JSON = stringPreferencesKey("widget_instance_configs_json")
private val SINGLE_EVENT_SELECTIONS_JSON = stringPreferencesKey("single_event_widget_selections_json")
private val SINGLE_EVENT_APPEARANCES_JSON = stringPreferencesKey("single_event_widget_appearances_json")
private val SINGLE_EVENT_DISPLAY_MODES_JSON = stringPreferencesKey("single_event_widget_display_modes_json")

internal fun decodeSingleEventSelections(raw: String?): Map<Int, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    return try {
        val json = org.json.JSONObject(raw)
        json.keys().asSequence().mapNotNull { key ->
            val widgetId = key.toIntOrNull() ?: return@mapNotNull null
            widgetId to json.optInt(key, SINGLE_EVENT_FOLLOW_NEAREST)
        }.toMap()
    } catch (_: Exception) {
        emptyMap()
    }
}

internal fun encodeSingleEventSelections(selections: Map<Int, Int>): String =
    org.json.JSONObject().apply { selections.forEach { (widgetId, eventId) -> put(widgetId.toString(), eventId) } }.toString()

internal fun decodeSingleEventDisplayModes(raw: String?): Map<Int, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    return try {
        val json = org.json.JSONObject(raw)
        json.keys().asSequence().mapNotNull { key ->
            val widgetId = key.toIntOrNull() ?: return@mapNotNull null
            val mode = json.optInt(key, -1).takeIf { it in SUPPORTED_WIDGET_DISPLAY_MODES } ?: return@mapNotNull null
            widgetId to mode
        }.toMap()
    } catch (_: Exception) {
        emptyMap()
    }
}

internal fun encodeSingleEventDisplayModes(modes: Map<Int, Int>): String =
    org.json.JSONObject().apply {
        modes.forEach { (widgetId, mode) ->
            if (mode in SUPPORTED_WIDGET_DISPLAY_MODES) {
                put(widgetId.toString(), mode)
            }
        }
    }.toString()

internal data class SingleEventWidgetConfiguration(
    val selection: Int,
    val appearance: WidgetConfig? = null,
    val displayMode: Int? = null
)

class WidgetConfigRepository(private val context: Context) {
    val defaultConfigFlow: Flow<WidgetConfig> = context.widgetConfigDataStore.data.map { prefs ->
        WidgetConfig.fromJson(prefs[WIDGET_DEFAULT_CONFIG_JSON])
    }

    val instanceConfigsFlow: Flow<Map<Int, WidgetConfig>> = context.widgetConfigDataStore.data.map { prefs ->
        decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
    }

    suspend fun getDefaultConfig(): WidgetConfig {
        return defaultConfigFlow.first()
    }

    suspend fun setDefaultConfig(config: WidgetConfig) {
        context.widgetConfigDataStore.edit { prefs ->
            prefs[WIDGET_DEFAULT_CONFIG_JSON] = config.sanitize().toJson()
        }
    }

    suspend fun getConfigForWidget(appWidgetId: Int): WidgetConfig {
        val prefs = context.widgetConfigDataStore.data.first()
        val instances = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
        return instances[appWidgetId] ?: WidgetConfig.fromJson(prefs[WIDGET_DEFAULT_CONFIG_JSON])
    }

    suspend fun setConfigForWidget(appWidgetId: Int, config: WidgetConfig) {
        context.widgetConfigDataStore.edit { prefs ->
            val current = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
            prefs[WIDGET_INSTANCE_CONFIGS_JSON] = encodeWidgetInstanceConfigs(
                current + (appWidgetId to config.sanitize())
            )
        }
    }

    suspend fun getInstanceConfigs(): Map<Int, WidgetConfig> {
        val prefs = context.widgetConfigDataStore.data.first()
        return decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
    }

    suspend fun setAllInstanceConfigs(configs: Map<Int, WidgetConfig>) {
        val sanitized = configs.mapValues { (_, config) -> config.sanitize() }
        context.widgetConfigDataStore.edit { prefs ->
            // Migrate any single-event appearances previously stored in WIDGET_INSTANCE_CONFIGS_JSON.
            val selections = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])
            if (selections.isNotEmpty()) {
                val legacyConfigs = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
                val migratedSingleAppearances = legacyConfigs.filterKeys { it in selections && it !in sanitized }
                if (migratedSingleAppearances.isNotEmpty()) {
                    val existingAppearances = decodeWidgetInstanceConfigs(prefs[SINGLE_EVENT_APPEARANCES_JSON])
                    prefs[SINGLE_EVENT_APPEARANCES_JSON] = encodeWidgetInstanceConfigs(
                        migratedSingleAppearances + existingAppearances
                    )
                }
            }
            prefs[WIDGET_INSTANCE_CONFIGS_JSON] = encodeWidgetInstanceConfigs(sanitized)
        }
    }

    /** 单事件小组件选中的事件 id；未配置时跟随最近事件。 */
    suspend fun getSingleEventSelection(appWidgetId: Int): Int {
        val prefs = context.widgetConfigDataStore.data.first()
        return decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])[appWidgetId]
            ?: SINGLE_EVENT_FOLLOW_NEAREST
    }

    internal suspend fun getSingleEventConfiguration(appWidgetId: Int): SingleEventWidgetConfiguration {
        val prefs = context.widgetConfigDataStore.data.first()
        val appearances = decodeWidgetInstanceConfigs(prefs[SINGLE_EVENT_APPEARANCES_JSON])
        val legacyInstances = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
        val displayModes = decodeSingleEventDisplayModes(prefs[SINGLE_EVENT_DISPLAY_MODES_JSON])
        val resolvedAppearance = appearances[appWidgetId] ?: legacyInstances[appWidgetId]
        return SingleEventWidgetConfiguration(
            selection = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])[appWidgetId]
                ?: SINGLE_EVENT_FOLLOW_NEAREST,
            appearance = resolvedAppearance,
            displayMode = displayModes[appWidgetId] ?: resolvedAppearance?.displayMode
        )
    }

    internal suspend fun getAllSingleEventConfigurations(): Map<Int, SingleEventWidgetConfiguration> {
        val prefs = context.widgetConfigDataStore.data.first()
        val selections = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])
        val appearances = decodeWidgetInstanceConfigs(prefs[SINGLE_EVENT_APPEARANCES_JSON])
        val legacyInstances = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
        val displayModes = decodeSingleEventDisplayModes(prefs[SINGLE_EVENT_DISPLAY_MODES_JSON])
        val ids = selections.keys + appearances.keys + displayModes.keys
        return ids.associateWith { widgetId ->
            val resolvedAppearance = appearances[widgetId] ?: legacyInstances[widgetId]
            SingleEventWidgetConfiguration(
                selection = selections[widgetId] ?: SINGLE_EVENT_FOLLOW_NEAREST,
                appearance = resolvedAppearance,
                displayMode = displayModes[widgetId] ?: resolvedAppearance?.displayMode
            )
        }
    }

    internal suspend fun setSingleEventConfiguration(appWidgetId: Int, configuration: SingleEventWidgetConfiguration) {
        context.widgetConfigDataStore.edit { prefs ->
            val selections = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])
            val appearances = decodeWidgetInstanceConfigs(prefs[SINGLE_EVENT_APPEARANCES_JSON])
            val legacyInstances = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
            val displayModes = decodeSingleEventDisplayModes(prefs[SINGLE_EVENT_DISPLAY_MODES_JSON])
            prefs[SINGLE_EVENT_SELECTIONS_JSON] = encodeSingleEventSelections(selections + (appWidgetId to configuration.selection))
            val appearance = configuration.appearance
            prefs[SINGLE_EVENT_APPEARANCES_JSON] = encodeWidgetInstanceConfigs(
                if (appearance == null) appearances - appWidgetId else appearances + (appWidgetId to appearance.sanitize())
            )
            val resolvedMode = configuration.displayMode?.takeIf { it in SUPPORTED_WIDGET_DISPLAY_MODES }
            prefs[SINGLE_EVENT_DISPLAY_MODES_JSON] = encodeSingleEventDisplayModes(
                if (resolvedMode == null) displayModes - appWidgetId else displayModes + (appWidgetId to resolvedMode)
            )
            if (appWidgetId in legacyInstances) {
                prefs[WIDGET_INSTANCE_CONFIGS_JSON] = encodeWidgetInstanceConfigs(legacyInstances - appWidgetId)
            }
        }
    }

    suspend fun getSingleEventDisplayMode(appWidgetId: Int): Int? {
        return getSingleEventConfiguration(appWidgetId).displayMode
    }

    suspend fun setSingleEventDisplayMode(appWidgetId: Int, displayMode: Int?) {
        val sanitized = displayMode?.takeIf { it in SUPPORTED_WIDGET_DISPLAY_MODES }
        context.widgetConfigDataStore.edit { prefs ->
            val displayModes = decodeSingleEventDisplayModes(prefs[SINGLE_EVENT_DISPLAY_MODES_JSON])
            prefs[SINGLE_EVENT_DISPLAY_MODES_JSON] = encodeSingleEventDisplayModes(
                if (sanitized == null) displayModes - appWidgetId else displayModes + (appWidgetId to sanitized)
            )
            val appearances = decodeWidgetInstanceConfigs(prefs[SINGLE_EVENT_APPEARANCES_JSON])
            appearances[appWidgetId]?.let { existing ->
                prefs[SINGLE_EVENT_APPEARANCES_JSON] = encodeWidgetInstanceConfigs(
                    appearances + (appWidgetId to existing.copy(displayMode = sanitized).sanitize())
                )
            }
        }
    }

    internal suspend fun resetAllSingleEventAppearancesToDefault() {
        context.widgetConfigDataStore.edit { prefs ->
            prefs[SINGLE_EVENT_APPEARANCES_JSON] = encodeWidgetInstanceConfigs(emptyMap())
            val selections = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])
            if (selections.isNotEmpty()) {
                val legacyInstances = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
                val cleaned = legacyInstances.filterKeys { it !in selections }
                if (cleaned.size != legacyInstances.size) {
                    prefs[WIDGET_INSTANCE_CONFIGS_JSON] = encodeWidgetInstanceConfigs(cleaned)
                }
            }
        }
    }

    suspend fun setSingleEventSelection(appWidgetId: Int, eventId: Int) {
        context.widgetConfigDataStore.edit { prefs ->
            val current = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])
            prefs[SINGLE_EVENT_SELECTIONS_JSON] = encodeSingleEventSelections(current + (appWidgetId to eventId))
        }
    }

    suspend fun removeSingleEventSelection(appWidgetId: Int) {
        context.widgetConfigDataStore.edit { prefs ->
            val current = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])
            prefs[SINGLE_EVENT_SELECTIONS_JSON] = encodeSingleEventSelections(current - appWidgetId)
            val appearances = decodeWidgetInstanceConfigs(prefs[SINGLE_EVENT_APPEARANCES_JSON])
            if (appWidgetId in appearances) {
                prefs[SINGLE_EVENT_APPEARANCES_JSON] = encodeWidgetInstanceConfigs(appearances - appWidgetId)
            }
            val legacy = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
            if (appWidgetId in legacy) {
                prefs[WIDGET_INSTANCE_CONFIGS_JSON] = encodeWidgetInstanceConfigs(legacy - appWidgetId)
            }
            val displayModes = decodeSingleEventDisplayModes(prefs[SINGLE_EVENT_DISPLAY_MODES_JSON])
            if (appWidgetId in displayModes) {
                prefs[SINGLE_EVENT_DISPLAY_MODES_JSON] = encodeSingleEventDisplayModes(displayModes - appWidgetId)
            }
        }
    }

    suspend fun removeConfigForWidget(appWidgetId: Int) {
        context.widgetConfigDataStore.edit { prefs ->
            prefs[WIDGET_INSTANCE_CONFIGS_JSON] = removeWidgetInstanceConfig(
                prefs[WIDGET_INSTANCE_CONFIGS_JSON],
                appWidgetId
            )
        }
    }

    suspend fun remapListWidgetIds(oldWidgetIds: IntArray?, newWidgetIds: IntArray?) {
        val mapping = buildWidgetIdRemap(oldWidgetIds, newWidgetIds)
        if (mapping.isEmpty()) return
        widgetLifecycleMutex.withLock {
            context.widgetConfigDataStore.edit { prefs ->
                val listInstances = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
                val remapped = remapWidgetIdMap(listInstances, mapping)
                if (remapped != listInstances) {
                    prefs[WIDGET_INSTANCE_CONFIGS_JSON] = encodeWidgetInstanceConfigs(remapped)
                }
            }
        }
    }

    suspend fun remapSingleEventWidgetIds(oldWidgetIds: IntArray?, newWidgetIds: IntArray?) {
        val mapping = buildWidgetIdRemap(oldWidgetIds, newWidgetIds)
        if (mapping.isEmpty()) return
        widgetLifecycleMutex.withLock {
            context.widgetConfigDataStore.edit { prefs ->
                val selections = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])
                val remappedSelections = remapWidgetIdMap(selections, mapping)
                if (remappedSelections != selections) {
                    prefs[SINGLE_EVENT_SELECTIONS_JSON] = encodeSingleEventSelections(remappedSelections)
                }

                val appearances = decodeWidgetInstanceConfigs(prefs[SINGLE_EVENT_APPEARANCES_JSON])
                val remappedAppearances = remapWidgetIdMap(appearances, mapping)
                if (remappedAppearances != appearances) {
                    prefs[SINGLE_EVENT_APPEARANCES_JSON] = encodeWidgetInstanceConfigs(remappedAppearances)
                }

                val displayModes = decodeSingleEventDisplayModes(prefs[SINGLE_EVENT_DISPLAY_MODES_JSON])
                val remappedDisplayModes = remapWidgetIdMap(displayModes, mapping)
                if (remappedDisplayModes != displayModes) {
                    prefs[SINGLE_EVENT_DISPLAY_MODES_JSON] = encodeSingleEventDisplayModes(remappedDisplayModes)
                }

                val legacyInstances = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
                val singleLegacyKeys = mapping.filterKeys { it in selections || it in legacyInstances }
                if (singleLegacyKeys.isNotEmpty()) {
                    val remappedLegacy = remapWidgetIdMap(legacyInstances, singleLegacyKeys)
                    if (remappedLegacy != legacyInstances) {
                        prefs[WIDGET_INSTANCE_CONFIGS_JSON] = encodeWidgetInstanceConfigs(remappedLegacy)
                    }
                }
            }
        }
    }

    suspend fun pruneOrphanedWidgets(activeListIds: Set<Int>, activeSingleIds: Set<Int>) {
        widgetLifecycleMutex.withLock {
            context.widgetConfigDataStore.edit { prefs ->
                val listInstances = decodeWidgetInstanceConfigs(prefs[WIDGET_INSTANCE_CONFIGS_JSON])
                // Preserve legacy single-event appearances until migrated or orphaned.
                val selections = decodeSingleEventSelections(prefs[SINGLE_EVENT_SELECTIONS_JSON])
                val keptInstances = listInstances.filterKeys { id ->
                    id in activeListIds || (id in activeSingleIds && id in selections)
                }
                if (keptInstances.size != listInstances.size) {
                    prefs[WIDGET_INSTANCE_CONFIGS_JSON] = encodeWidgetInstanceConfigs(keptInstances)
                }

                val keptSelections = selections.filterKeys { it in activeSingleIds }
                if (keptSelections.size != selections.size) {
                    prefs[SINGLE_EVENT_SELECTIONS_JSON] = encodeSingleEventSelections(keptSelections)
                }

                val appearances = decodeWidgetInstanceConfigs(prefs[SINGLE_EVENT_APPEARANCES_JSON])
                val keptAppearances = appearances.filterKeys { it in activeSingleIds }
                if (keptAppearances.size != appearances.size) {
                    prefs[SINGLE_EVENT_APPEARANCES_JSON] = encodeWidgetInstanceConfigs(keptAppearances)
                }

                val displayModes = decodeSingleEventDisplayModes(prefs[SINGLE_EVENT_DISPLAY_MODES_JSON])
                val keptDisplayModes = displayModes.filterKeys { it in activeSingleIds }
                if (keptDisplayModes.size != displayModes.size) {
                    prefs[SINGLE_EVENT_DISPLAY_MODES_JSON] = encodeSingleEventDisplayModes(keptDisplayModes)
                }
            }
        }
    }

    companion object {
        private val widgetLifecycleMutex = Mutex()
    }
}

internal fun buildWidgetIdRemap(oldWidgetIds: IntArray?, newWidgetIds: IntArray?): Map<Int, Int> {
    if (oldWidgetIds == null || newWidgetIds == null) return emptyMap()
    val count = minOf(oldWidgetIds.size, newWidgetIds.size)
    val mapping = linkedMapOf<Int, Int>()
    for (index in 0 until count) {
        val oldId = oldWidgetIds[index]
        val newId = newWidgetIds[index]
        if (oldId != AppWidgetManager.INVALID_APPWIDGET_ID &&
            newId != AppWidgetManager.INVALID_APPWIDGET_ID &&
            oldId > 0 &&
            newId > 0 &&
            oldId != newId
        ) {
            mapping[oldId] = newId
        }
    }
    return mapping
}

internal fun <T> remapWidgetIdMap(existing: Map<Int, T>, mapping: Map<Int, Int>): Map<Int, T> {
    if (existing.isEmpty() || mapping.isEmpty()) return existing
    val movedValues = linkedMapOf<Int, T>()
    mapping.forEach { (oldId, newId) ->
        val value = existing[oldId] ?: return@forEach
        movedValues[newId] = value
    }
    if (movedValues.isEmpty()) return existing
    val result = existing.toMutableMap()
    mapping.forEach { (oldId, _) ->
        if (oldId in existing) {
            result.remove(oldId)
        }
    }
    result.putAll(movedValues)
    return result
}
