package com.example.timeapk.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.THEME_DARK
import com.example.timeapk.data.THEME_FOLLOW_SYSTEM
import com.example.timeapk.data.THEME_LIGHT
import kotlinx.coroutines.flow.first

internal data class WidgetThemeSnapshot(
    val isDark: Boolean,
    val usesSystemPalette: Boolean,
    val followsSystemTheme: Boolean = true
) {
    val remoteCollectionKey: String
        get() = "${if (isDark) "dark" else "light"}-${if (usesSystemPalette) "system" else "fallback"}-${if (followsSystemTheme) "auto" else "forced"}"
}

internal object WidgetThemeResolver {
    fun resolve(context: Context, themeMode: Int = THEME_FOLLOW_SYSTEM): WidgetThemeSnapshot {
        val systemNightMode = normalizeNightMode(context.resources.configuration.uiMode)
        val followsSystem = themeMode != THEME_LIGHT && themeMode != THEME_DARK
        return WidgetThemeSnapshot(
            isDark = resolveIsDark(systemNightMode, themeMode),
            usesSystemPalette = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            followsSystemTheme = followsSystem
        )
    }

    suspend fun resolveFromPreferences(context: Context): WidgetThemeSnapshot {
        val themeMode = (context.applicationContext as? TimeApplication)
            ?.userPrefs
            ?.themeModeFlow
            ?.first()
            ?: THEME_FOLLOW_SYSTEM
        return resolve(context, themeMode)
    }

    internal fun resolveIsDark(systemNightMode: Int, themeMode: Int = THEME_FOLLOW_SYSTEM): Boolean {
        return when (themeMode) {
            THEME_LIGHT -> false
            THEME_DARK -> true
            else -> normalizeNightMode(systemNightMode) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    internal fun normalizeNightMode(uiMode: Int): Int {
        return uiMode and Configuration.UI_MODE_NIGHT_MASK
    }
}
