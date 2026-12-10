package com.example.timeapk.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.timeapk.R
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetConfigRepositoryInstrumentationTest {
    @Test
    fun persistedVersionOneDefaultsAndInstancesMigrateWithoutChangingOtherFields() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = context.widgetConfigDataStore
        val defaultsKey = stringPreferencesKey("widget_default_config_json")
        val instancesKey = stringPreferencesKey("widget_instance_configs_json")
        val original = store.data.first()
        val legacy = """{"version":1,"widthCells":3,"heightCells":2,"appearancePreset":5,"backgroundOpacityPercent":50,"borderMode":2,"cornerMode":3,"densityMode":0,"contentScope":3,"sortMode":2,"showLunarPrefix":false,"contrastMode":1,"fontScale":1.6}"""
        try {
            store.edit {
                it[defaultsKey] = legacy
                it[instancesKey] = """{"61001":$legacy,"61002":{"version":1,"appearancePreset":3,"displayPolicy":99}}"""
            }
            val repository = WidgetConfigRepository(context)
            val expected = WidgetConfig(
                widthCells = 3, heightCells = 2, appearancePreset = APPEARANCE_SEAL,
                backgroundOpacityPercent = 50, borderMode = BORDER_OFF, cornerMode = CORNER_LARGE,
                densityMode = DENSITY_COMPACT, contentScope = CONTENT_BIRTHDAY,
                sortMode = SORT_NEAREST_FIRST, showLunarPrefix = false,
                contrastMode = CONTRAST_LIGHT_TEXT, fontScale = 1.6f
            )
            assertEquals(expected, repository.getDefaultConfig())
            assertEquals(expected, repository.getConfigForWidget(61001))
            assertEquals(expected, repository.getConfigForWidget(61003))
            assertEquals(DISPLAY_POLICY_AUTO, repository.getConfigForWidget(61002).displayPolicy)
            repository.setConfigForWidget(61001, expected.copy(displayPolicy = DISPLAY_POLICY_FOLLOW_APP))
            val reopened = WidgetConfigRepository(context)
            assertEquals(DISPLAY_POLICY_FOLLOW_APP, reopened.getConfigForWidget(61001).displayPolicy)
            assertEquals(DISPLAY_POLICY_AUTO, reopened.getConfigForWidget(61002).displayPolicy)
            assertEquals(expected, reopened.getDefaultConfig())
            reopened.removeConfigForWidget(61001)
            assertEquals(expected, reopened.getConfigForWidget(61001))
        } finally {
            store.edit { prefs ->
                listOf(defaultsKey, instancesKey).forEach { key ->
                    original[key]?.let { prefs[key] = it } ?: prefs.remove(key)
                }
            }
        }
    }

    @Test
    fun widgetRootLayoutsExposeTopLevelLauncherBackground() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rootLayouts = listOf(
            R.layout.widget_countdown,
            R.layout.widget_countdown_corner_small,
            R.layout.widget_countdown_corner_medium,
            R.layout.widget_countdown_corner_large,
            R.layout.widget_countdown_transparent,
            R.layout.widget_countdown_transparent_corner_small,
            R.layout.widget_countdown_transparent_corner_medium,
            R.layout.widget_countdown_transparent_corner_large
        )

        rootLayouts.forEach { layoutResId ->
            val root = LayoutInflater.from(context).inflate(layoutResId, null, false)

            assertEquals(
                "Android 12+ Launcher background must be the top-level view for layout $layoutResId",
                android.R.id.background,
                root.id
            )
            assertTrue(
                "Clickable widget content root is missing for layout $layoutResId",
                root.findViewById<View>(R.id.widget_root) != null
            )
        }
    }

    @Test
    fun transparentRootLayoutsStartWithIdentifiableLauncherBackground() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val transparentLayouts = listOf(
            R.layout.widget_countdown_transparent,
            R.layout.widget_countdown_transparent_corner_small,
            R.layout.widget_countdown_transparent_corner_medium,
            R.layout.widget_countdown_transparent_corner_large
        )

        transparentLayouts.forEach { layoutResId ->
            val root = LayoutInflater.from(context).inflate(layoutResId, null, false)
            val background = root.findViewById<View>(android.R.id.background).background
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            background.setBounds(0, 0, bitmap.width, bitmap.height)
            background.draw(Canvas(bitmap))

            assertTrue(
                "Launcher must be able to identify the initial widget background for layout $layoutResId",
                Color.alpha(bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)) > 0
            )
        }
    }

    @Test
    fun cornerModesSelectDistinctRemoteViewsLayouts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val provider = CountdownAppWidgetProvider.Companion
        val theme = WidgetThemeSnapshot(isDark = false, usesSystemPalette = true)

        val systemLayout = provider.buildWidgetRemoteViews(
            context = context,
            appWidgetId = 62_000,
            sizeBucket = WidgetSizeBucket.STANDARD_SQUARE,
            config = WidgetConfig.default().copy(cornerMode = CORNER_SYSTEM),
            themeSnapshot = theme,
            attachRemoteAdapter = false
        ).layoutId
        val smallLayout = provider.buildWidgetRemoteViews(
            context = context,
            appWidgetId = 62_001,
            sizeBucket = WidgetSizeBucket.STANDARD_SQUARE,
            config = WidgetConfig.default().copy(cornerMode = CORNER_SMALL),
            themeSnapshot = theme,
            attachRemoteAdapter = false
        ).layoutId
        val mediumLayout = provider.buildWidgetRemoteViews(
            context = context,
            appWidgetId = 62_002,
            sizeBucket = WidgetSizeBucket.STANDARD_SQUARE,
            config = WidgetConfig.default().copy(cornerMode = CORNER_MEDIUM),
            themeSnapshot = theme,
            attachRemoteAdapter = false
        ).layoutId
        val largeLayout = provider.buildWidgetRemoteViews(
            context = context,
            appWidgetId = 62_003,
            sizeBucket = WidgetSizeBucket.STANDARD_SQUARE,
            config = WidgetConfig.default().copy(cornerMode = CORNER_LARGE),
            themeSnapshot = theme,
            attachRemoteAdapter = false
        ).layoutId

        assertEquals(R.layout.widget_countdown, systemLayout)
        assertNotEquals(systemLayout, smallLayout)
        assertNotEquals(smallLayout, mediumLayout)
        assertNotEquals(mediumLayout, largeLayout)
        assertNotEquals(systemLayout, largeLayout)
    }

    @Test
    fun multipleWidgetInstancesKeepIndependentConfigsAndFallbackToLatestDefault() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = WidgetConfigRepository(context)
        val originalDefault = repository.getDefaultConfig()
        val originalInstances = repository.getInstanceConfigs()
        val firstWidgetId = 61_001
        val secondWidgetId = 61_002
        val unconfiguredWidgetId = 61_003

        val firstConfig = WidgetConfig.default().copy(
            appearancePreset = APPEARANCE_SEAL,
            contentScope = CONTENT_PINNED,
            displayPolicy = DISPLAY_POLICY_FOLLOW_APP,
            sortMode = SORT_HOME
        )
        val secondConfig = WidgetConfig.default().copy(
            widthCells = 4,
            heightCells = 2,
            appearancePreset = APPEARANCE_TRANSPARENT,
            displayPolicy = DISPLAY_POLICY_COUNTDOWN,
            sortMode = SORT_NEAREST_FIRST
        )
        val latestDefault = WidgetConfig.default().copy(
            appearancePreset = APPEARANCE_CELADON,
            contentScope = CONTENT_FUTURE
        )

        try {
            repository.setConfigForWidget(firstWidgetId, firstConfig)
            repository.setConfigForWidget(secondWidgetId, secondConfig)
            repository.setDefaultConfig(latestDefault)

            assertEquals(firstConfig, repository.getConfigForWidget(firstWidgetId))
            assertEquals(secondConfig, repository.getConfigForWidget(secondWidgetId))
            assertEquals(latestDefault, repository.getConfigForWidget(unconfiguredWidgetId))

            repository.removeConfigForWidget(firstWidgetId)

            assertEquals(latestDefault, repository.getConfigForWidget(firstWidgetId))
            assertEquals(secondConfig, repository.getConfigForWidget(secondWidgetId))
        } finally {
            repository.setDefaultConfig(originalDefault)
            repository.setAllInstanceConfigs(originalInstances)
        }
    }

    @Test
    fun resetAllSingleEventAppearancesToDefaultPreservesSelectionsAndListConfigs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = context.widgetConfigDataStore
        val selectionsKey = stringPreferencesKey("single_event_widget_selections_json")
        val singleAppearancesKey = stringPreferencesKey("single_event_widget_appearances_json")
        val listInstancesKey = stringPreferencesKey("widget_instance_configs_json")
        val original = store.data.first()
        val repository = WidgetConfigRepository(context)
        val customSingle = WidgetConfig.default().copy(appearancePreset = APPEARANCE_LIQUID_GLASS, backgroundOpacityPercent = 40)
        val customList = WidgetConfig.default().copy(appearancePreset = APPEARANCE_SEAL)

        try {
            repository.setConfigForWidget(71_001, customList)
            repository.setSingleEventConfiguration(71_002, SingleEventWidgetConfiguration(selection = 42, appearance = customSingle))
            repository.setSingleEventConfiguration(71_003, SingleEventWidgetConfiguration(selection = SINGLE_EVENT_FOLLOW_NEAREST, appearance = null))

            repository.resetAllSingleEventAppearancesToDefault()

            assertEquals(customList, repository.getConfigForWidget(71_001))
            val updatedFirstSingle = repository.getSingleEventConfiguration(71_002)
            assertEquals(42, updatedFirstSingle.selection)
            assertEquals(null, updatedFirstSingle.appearance)
            val updatedSecondSingle = repository.getSingleEventConfiguration(71_003)
            assertEquals(SINGLE_EVENT_FOLLOW_NEAREST, updatedSecondSingle.selection)
            assertEquals(null, updatedSecondSingle.appearance)
        } finally {
            store.edit { prefs ->
                listOf(selectionsKey, singleAppearancesKey, listInstancesKey).forEach { key ->
                    original[key]?.let { prefs[key] = it } ?: prefs.remove(key)
                }
            }
        }
    }
}
