package com.example.timeapk.widget

import android.content.res.Configuration
import com.example.timeapk.data.THEME_DARK
import com.example.timeapk.data.THEME_FOLLOW_SYSTEM
import com.example.timeapk.data.THEME_LIGHT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetThemeResolverTest {

    @Test
    fun resolveIsDark_followsSystemNightMode() {
        assertTrue(WidgetThemeResolver.resolveIsDark(Configuration.UI_MODE_NIGHT_YES))
        assertFalse(WidgetThemeResolver.resolveIsDark(Configuration.UI_MODE_NIGHT_NO))
        assertTrue(WidgetThemeResolver.resolveIsDark(Configuration.UI_MODE_NIGHT_YES, THEME_FOLLOW_SYSTEM))
        assertFalse(WidgetThemeResolver.resolveIsDark(Configuration.UI_MODE_NIGHT_NO, THEME_FOLLOW_SYSTEM))
    }

    @Test
    fun resolveIsDark_respectsForcedInAppLightAndDarkThemeMode() {
        assertFalse(WidgetThemeResolver.resolveIsDark(Configuration.UI_MODE_NIGHT_YES, THEME_LIGHT))
        assertTrue(WidgetThemeResolver.resolveIsDark(Configuration.UI_MODE_NIGHT_NO, THEME_DARK))
    }

    @Test
    fun normalizeNightMode_masksUnrelatedUiModeBits() {
        val uiMode = Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_YES

        assertEquals(
            Configuration.UI_MODE_NIGHT_YES,
            WidgetThemeResolver.normalizeNightMode(uiMode)
        )
    }
}
