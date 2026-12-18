package com.example.timeapk.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import com.example.timeapk.data.THEME_PRESET_CELADON
import com.example.timeapk.data.THEME_PRESET_INK_BAMBOO
import com.example.timeapk.data.THEME_PRESET_SOFT_DYNAMIC
import com.example.timeapk.data.THEME_PRESET_XUAN
import com.example.timeapk.ui.utils.findActivity

private val DarkColorScheme = darkColorScheme(
    primary = SongDarkPrimary,
    secondary = SongDarkSecondary,
    tertiary = SongDarkTertiary,
    background = SongDarkBackground,
    surface = SongDarkSurface,
    surfaceVariant = SongDarkSurfaceVariant,
    onPrimary = SongDarkOnPrimary,
    onSecondary = Color(0xFF1B2220),
    onTertiary = Color.White,
    onBackground = SongDarkTextOnBG,
    onSurface = SongDarkTextOnSurface,
    onSurfaceVariant = SongDarkTextSecondary,
    error = SongDarkError,
    onError = SongDarkOnError,
    outline = SongDarkTextOnBG.copy(alpha = SongDesignTokens.BorderAlphaSoft)
)

private val LightColorScheme = lightColorScheme(
    primary = SongLightPrimary,
    secondary = SongLightSecondary,
    tertiary = SongLightTertiary,
    background = SongLightBackground,
    surface = SongLightSurface,
    surfaceVariant = SongLightSurfaceVariant,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = SongLightTextOnBG,
    onSurface = SongLightTextOnSurface,
    onSurfaceVariant = SongLightTextSecondary,
    error = SongLightError,
    onError = SongLightOnError,
    outline = SongLightTextOnBG.copy(alpha = SongDesignTokens.BorderAlphaSoft)
)

private val CeladonLightColorScheme = lightColorScheme(
    primary = SongPalette.Celadon,
    secondary = SongPalette.Jade,
    tertiary = SongPalette.Seal,
    background = SongPalette.CeladonPaper,
    surface = SongPalette.CeladonSurface,
    surfaceVariant = Color(0xFFE1EAE5),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = SongLightTextOnBG,
    onSurface = SongLightTextOnSurface,
    onSurfaceVariant = SongLightTextSecondary,
    error = SongLightError,
    onError = SongLightOnError,
    outline = SongLightTextOnBG.copy(alpha = SongDesignTokens.BorderAlphaSoft)
)

private val CeladonDarkColorScheme = darkColorScheme(
    primary = SongPalette.CeladonBright,
    secondary = SongPalette.BambooOnDark,
    tertiary = SongPalette.SealOnDark,
    background = Color(0xFF17201E),
    surface = Color(0xFF1F2A27),
    surfaceVariant = Color(0xFF283632),
    onPrimary = Color(0xFF132224),
    onSecondary = Color(0xFF14241D),
    onTertiary = Color(0xFF241714),
    onBackground = SongDarkTextOnBG,
    onSurface = SongDarkTextOnSurface,
    onSurfaceVariant = SongDarkTextSecondary,
    error = SongDarkError,
    onError = SongDarkOnError,
    outline = SongDarkTextOnBG.copy(alpha = SongDesignTokens.BorderAlphaSoft)
)

private val InkBambooLightColorScheme = lightColorScheme(
    primary = SongPalette.BambooPrimary,
    secondary = SongPalette.Celadon,
    tertiary = SongPalette.Gold,
    background = SongPalette.BambooPaper,
    surface = SongPalette.BambooSurface,
    surfaceVariant = Color(0xFFE4E9DF),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = SongLightTextOnBG,
    onSurface = SongLightTextOnSurface,
    onSurfaceVariant = SongLightTextSecondary,
    error = SongLightError,
    onError = SongLightOnError,
    outline = SongLightTextOnBG.copy(alpha = SongDesignTokens.BorderAlphaSoft)
)

private val InkBambooDarkColorScheme = darkColorScheme(
    primary = SongPalette.BambooOnDark,
    secondary = SongPalette.CeladonBright,
    tertiary = SongPalette.Gold,
    background = Color(0xFF181F1B),
    surface = Color(0xFF202924),
    surfaceVariant = Color(0xFF2A352F),
    onPrimary = Color(0xFF13231C),
    onSecondary = Color(0xFF132224),
    onTertiary = Color(0xFF1B1914),
    onBackground = SongDarkTextOnBG,
    onSurface = SongDarkTextOnSurface,
    onSurfaceVariant = SongDarkTextSecondary,
    error = SongDarkError,
    onError = SongDarkOnError,
    outline = SongDarkTextOnBG.copy(alpha = SongDesignTokens.BorderAlphaSoft)
)

private fun withThreeTierDepth(scheme: ColorScheme, dark: Boolean): ColorScheme {
    val surface = scheme.surface
    val background = scheme.background
    val variant = scheme.surfaceVariant
    return if (dark) {
        scheme.copy(
            surfaceContainerLowest = lerp(background, surface, 0.45f),
            surfaceContainerLow = lerp(background, surface, 0.85f),
            surfaceContainer = surface,
            surfaceContainerHigh = lerp(surface, variant, 0.55f),
            surfaceContainerHighest = variant,
            surfaceBright = variant,
            surfaceDim = background,
            surfaceTint = Color.Transparent
        )
    } else {
        scheme.copy(
            surfaceContainerLowest = surface,
            surfaceContainerLow = lerp(surface, background, 0.35f),
            surfaceContainer = lerp(surface, background, 0.65f),
            surfaceContainerHigh = lerp(background, variant, 0.55f),
            surfaceContainerHighest = variant,
            surfaceBright = surface,
            surfaceDim = lerp(background, variant, 0.45f),
            surfaceTint = Color.Transparent
        )
    }
}

private fun presetColorScheme(themePreset: Int, dark: Boolean): ColorScheme {
    val base = when (themePreset) {
        THEME_PRESET_CELADON -> if (dark) CeladonDarkColorScheme else CeladonLightColorScheme
        THEME_PRESET_INK_BAMBOO -> if (dark) InkBambooDarkColorScheme else InkBambooLightColorScheme
        else -> if (dark) DarkColorScheme else LightColorScheme
    }
    return withThreeTierDepth(base, dark)
}

private fun parseHexOrNull(hex: String?): Color? {
    val normalized = normalizeOpaqueThemeHex(hex) ?: return null
    return Color(normalized.toColorInt())
}

private fun parseCustomColor(hex: String?, dark: Boolean, role: CustomColorRole): Color? {
    val color = parseHexOrNull(hex) ?: return null
    if (!dark) return color
    val rgb = color.toArgb() and 0xFFFFFF
    return Color(0xFF000000.toInt() or adaptCustomColorForDark(rgb, role))
}

/** 柔化动态取色：提取壁纸色相，与宋韵宣纸底面及墨色系统融合，避免高饱和粉紫溢出。 */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private fun songDynamicColorScheme(
    context: android.content.Context,
    dark: Boolean
): ColorScheme {
    val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val base = if (dark) DarkColorScheme else LightColorScheme
    val paperTintStrength = if (dark) 0.10f else 0.08f
    val accentSoftness = 0.18f

    val blendedBackground = lerp(base.background, dynamic.primary, paperTintStrength)
    val blendedSurface = lerp(base.surface, dynamic.primary, paperTintStrength * 0.7f)
    val blendedSurfaceVariant = lerp(base.surfaceVariant, dynamic.secondary, paperTintStrength * 1.25f)

    val softenedPrimary = lerp(dynamic.primary, base.primary, accentSoftness)
    val softenedSecondary = lerp(dynamic.secondary, base.secondary, accentSoftness)
    val softenedTertiary = lerp(dynamic.tertiary, base.tertiary, accentSoftness)

    val preferredOnAccent = if (dark) SongDarkOnPrimary else Color.White
    val softened = base.copy(
        primary = softenedPrimary,
        onPrimary = ColorContrastGuardrail.ensureReadableText(preferredOnAccent, softenedPrimary),
        secondary = softenedSecondary,
        onSecondary = ColorContrastGuardrail.ensureReadableText(preferredOnAccent, softenedSecondary),
        tertiary = softenedTertiary,
        onTertiary = ColorContrastGuardrail.ensureReadableText(preferredOnAccent, softenedTertiary),
        background = blendedBackground,
        surface = blendedSurface,
        surfaceVariant = blendedSurfaceVariant,
        outline = base.onBackground.copy(alpha = SongDesignTokens.BorderAlphaSoft)
    )
    return withThreeTierDepth(softened, dark)
}

@Suppress("DEPRECATION")
private fun applyStatusBarStyle(
    view: android.view.View,
    backgroundColorArgb: Int,
    darkIcons: Boolean,
    transparentStatusBar: Boolean = false,
    lightStatusBarIcons: Boolean? = null
) {
    val window = view.context.findActivity()?.window ?: return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        window.statusBarColor = if (transparentStatusBar) android.graphics.Color.TRANSPARENT else backgroundColorArgb
        window.navigationBarColor = backgroundColorArgb
    }
    WindowCompat.getInsetsController(window, view).apply {
        isAppearanceLightStatusBars = if (transparentStatusBar) {
            lightStatusBarIcons ?: darkIcons
        } else {
            darkIcons
        }
        isAppearanceLightNavigationBars = darkIcons
    }
}

@Composable
fun TimeAPKTheme(
    themeMode: Int = 0,
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    themePreset: Int = THEME_PRESET_XUAN,
    fontPreset: Int = 0,
    baseFontScale: Float = 1f,
    customBackgroundHex: String? = null,
    customSurfaceHex: String? = null,
    customPrimaryHex: String? = null,
    customOnBackgroundHex: String? = null,
    transparentStatusBar: Boolean = false,
    lightStatusBarIcons: Boolean? = null,
    content: @Composable () -> Unit
) {
    val resolvedDark = when (themeMode) {
        1 -> false
        2 -> true
        else -> darkTheme
    }

    val useDynamicColor = (themePreset == THEME_PRESET_SOFT_DYNAMIC || dynamicColor) &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val context = LocalContext.current
    val dynamicScheme = if (useDynamicColor) {
        remember(context, resolvedDark) { songDynamicColorScheme(context, resolvedDark) }
    } else {
        null
    }
    val colorScheme = remember(
        dynamicScheme,
        themePreset,
        resolvedDark,
        customBackgroundHex,
        customSurfaceHex,
        customPrimaryHex,
        customOnBackgroundHex
    ) {
        var scheme = dynamicScheme ?: presetColorScheme(themePreset, resolvedDark)

        // 动态取色开启时自定义颜色不生效（设置页有说明）。
        if (dynamicScheme == null) {
            parseCustomColor(customBackgroundHex, resolvedDark, CustomColorRole.Background)?.let {
                scheme = scheme.copy(background = it)
            }
            parseCustomColor(customSurfaceHex, resolvedDark, CustomColorRole.Surface)?.let {
                scheme = scheme.copy(surface = it, surfaceVariant = it.copy(alpha = 0.95f))
            }
            parseCustomColor(customPrimaryHex, resolvedDark, CustomColorRole.Primary)?.let {
                scheme = scheme.copy(primary = it)
            }
            parseCustomColor(customOnBackgroundHex, resolvedDark, CustomColorRole.OnBackground)?.let {
                scheme = scheme.copy(
                    onBackground = it,
                    onSurface = it,
                    onSurfaceVariant = it.copy(alpha = 0.74f),
                    outline = it.copy(alpha = SongDesignTokens.BorderAlphaSoft)
                )
            }
            scheme = withThreeTierDepth(scheme, resolvedDark)
        }
        scheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // onCreate can compose before the window attaches; apply after attachment.
            view.post {
                applyStatusBarStyle(
                    view = view,
                    backgroundColorArgb = colorScheme.background.toArgb(),
                    darkIcons = ColorContrastGuardrail.ensureReadableText(
                        Color.Black, colorScheme.background
                    ) == Color.Black,
                    transparentStatusBar = transparentStatusBar,
                    lightStatusBarIcons = lightStatusBarIcons
                )
            }
        }
    }

    val songShapes = remember {
        Shapes(
            extraSmall = RoundedCornerShape(SongDesignTokens.RadiusXs.dp),
            small = RoundedCornerShape(SongDesignTokens.RadiusSm.dp),
            medium = RoundedCornerShape(SongDesignTokens.RadiusMd.dp),
            large = RoundedCornerShape(SongDesignTokens.RadiusLg.dp),
            extraLarge = RoundedCornerShape(SongDesignTokens.RadiusLg.dp)
        )
    }
    val resolvedFontPreset = sanitizeFontPreset(fontPreset)
    val typography = remember(resolvedFontPreset, baseFontScale) {
        typographyForFontPreset(resolvedFontPreset, baseFontScale)
    }

    CompositionLocalProvider(LocalFontPreset provides resolvedFontPreset) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = songShapes
        ) {
            // Compose 1.10: RippleTheme/LocalRippleTheme were removed in favour of the new
            // indication API; Material3 defaults now provide the press feedback.
            content()
        }
    }
}
