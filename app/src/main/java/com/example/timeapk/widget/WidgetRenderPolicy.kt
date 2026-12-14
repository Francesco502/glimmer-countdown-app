package com.example.timeapk.widget

import com.example.timeapk.R

internal data class WidgetTextColors(val primary: Int, val secondary: Int, val accent: Int)

internal data class WidgetRenderStyle(
    val rootLayoutResId: Int,
    val backgroundResId: Int,
    val backgroundAlpha: Int,
    val itemLayoutResId: Int,
    val useThemeTextColors: Boolean,
    val lightTextColors: WidgetTextColors,
    val darkTextColors: WidgetTextColors,
    val isDark: Boolean,
    val rootFrameResId: Int = R.drawable.widget_background_transparent,
    val liquidGlassSpec: WidgetLiquidGlassSpec? = null
) {
    private val textColors get() = if (isDark) darkTextColors else lightTextColors
    val primaryTextColor get() = textColors.primary
    val secondaryTextColor get() = textColors.secondary
    val accentTextColor get() = textColors.accent

    val cacheKey: String
        get() = listOf(
            rootLayoutResId,
            rootFrameResId,
            backgroundResId,
            backgroundAlpha,
            itemLayoutResId,
            if (useThemeTextColors) 1 else 0,
            primaryTextColor,
            secondaryTextColor,
            accentTextColor,
            liquidGlassSpec?.cacheKey ?: "none"
        )
            .joinToString("-") { it.toString() }
}

internal object WidgetRenderPolicy {
    private const val InkText = 0xFF242E2A.toInt()
    private const val InkSecondary = 0xFF59635D.toInt()
    private const val SealAccent = 0xFFA3462A.toInt()
    private const val NativeGlassText = 0xFF202124.toInt()
    private const val NativeGlassSecondary = 0xCC202124.toInt()
    private const val NativeGlassAccent = 0xFFB45A4E.toInt()
    private const val LiquidGlassDarkText = 0xFFF5F6F8.toInt()
    private const val LiquidGlassDarkSecondary = 0xFFD8DDE6.toInt()
    private const val LiquidGlassLightText = 0xFF1D2024.toInt()
    private const val PaperText = 0xFFFFFBF5.toInt()
    private const val PaperSecondary = 0xFFEEDFD2.toInt()
    private const val GoldAccent = 0xFFF6D9A6.toInt()
    private const val DarkText = 0xFFEEECE3.toInt()
    private const val DarkSecondary = 0xFFBAC7BD.toInt()
    private const val DarkAccent = 0xFFE29881.toInt()
    private const val MAX_LIQUID_GLASS_BODY_ALPHA = 112

    fun resolve(config: WidgetConfig, theme: WidgetThemeSnapshot): WidgetRenderStyle {
        val clean = config.sanitize()
        val useLightText = resolveUseLightText(clean, theme)
        val liquidGlass = isLiquidGlassSurface(clean)
        return WidgetRenderStyle(
            rootLayoutResId = resolveRootLayoutResId(clean),
            backgroundResId = resolveBackgroundResId(clean),
            backgroundAlpha = when {
                liquidGlass -> liquidGlassBodyAlpha(clean.backgroundOpacityPercent)
                isMilkyGlassSurface(clean) -> (clean.backgroundOpacityPercent * 255 + 50) / 100
                else -> 255
            },
            itemLayoutResId = resolveItemLayoutResId(clean, useLightText, theme.isDark),
            useThemeTextColors = resolveUseThemeTextColors(clean),
            lightTextColors = resolveTextColors(clean, resolveUseLightText(clean, theme.copy(isDark = false))),
            darkTextColors = resolveTextColors(clean, resolveUseLightText(clean, theme.copy(isDark = true))),
            isDark = theme.isDark,
            rootFrameResId = resolveRootFrameResId(clean),
            liquidGlassSpec = if (liquidGlass) {
                WidgetLiquidGlassSpec(
                    isDarkSurface = useLightText,
                    borderMode = clean.borderMode,
                    cornerMode = clean.cornerMode
                )
            } else {
                null
            }
        )
    }

    internal fun liquidGlassBodyAlpha(opacityPercent: Int): Int {
        val clamped = opacityPercent.coerceIn(0, 100)
        if (clamped == 0) return 0
        return ((clamped * MAX_LIQUID_GLASS_BODY_ALPHA + 50) / 100).coerceIn(1, MAX_LIQUID_GLASS_BODY_ALPHA)
    }

    private fun resolveUseThemeTextColors(config: WidgetConfig): Boolean {
        if (config.contrastMode != CONTRAST_AUTO) return false
        return when (config.appearancePreset) {
            APPEARANCE_SYSTEM,
            APPEARANCE_TRANSLUCENT -> config.backgroundOpacityPercent == 0 ||
                config.backgroundOpacityPercent == 100
            APPEARANCE_SOLID,
            APPEARANCE_TRANSPARENT,
            APPEARANCE_CELADON -> true
            else -> false
        }
    }

    private fun resolveRootLayoutResId(config: WidgetConfig): Int {
        if (isTransparentSurface(config)) {
            return when (config.cornerMode) {
                CORNER_SMALL -> R.layout.widget_countdown_transparent_corner_small
                CORNER_MEDIUM -> R.layout.widget_countdown_transparent_corner_medium
                CORNER_LARGE -> R.layout.widget_countdown_transparent_corner_large
                else -> R.layout.widget_countdown_transparent
            }
        }
        return when (config.cornerMode) {
            CORNER_SMALL -> R.layout.widget_countdown_corner_small
            CORNER_MEDIUM -> R.layout.widget_countdown_corner_medium
            CORNER_LARGE -> R.layout.widget_countdown_corner_large
            else -> R.layout.widget_countdown
        }
    }

    /** 单事件小组件的根布局，圆角与透明表面规则与列表小组件一致。 */
    fun resolveSingleEventLayoutResId(config: WidgetConfig): Int {
        val clean = config.sanitize()
        if (isTransparentSurface(clean)) {
            return when (clean.cornerMode) {
                CORNER_SMALL -> R.layout.widget_single_event_transparent_corner_small
                CORNER_MEDIUM -> R.layout.widget_single_event_transparent_corner_medium
                CORNER_LARGE -> R.layout.widget_single_event_transparent_corner_large
                else -> R.layout.widget_single_event_transparent
            }
        }
        return when (clean.cornerMode) {
            CORNER_SMALL -> R.layout.widget_single_event_corner_small
            CORNER_MEDIUM -> R.layout.widget_single_event_corner_medium
            CORNER_LARGE -> R.layout.widget_single_event_corner_large
            else -> R.layout.widget_single_event
        }
    }

    private fun isTransparentSurface(config: WidgetConfig): Boolean {
        return config.appearancePreset == APPEARANCE_TRANSPARENT ||
            config.appearancePreset == APPEARANCE_LIQUID_GLASS ||
            ((config.appearancePreset == APPEARANCE_SYSTEM || config.appearancePreset == APPEARANCE_TRANSLUCENT) &&
                config.backgroundOpacityPercent == 0)
    }

    private fun isLiquidGlassSurface(config: WidgetConfig): Boolean =
        config.appearancePreset == APPEARANCE_LIQUID_GLASS

    private fun resolveRootFrameResId(config: WidgetConfig): Int {
        if (!isLiquidGlassSurface(config)) return R.drawable.widget_background_transparent
        if (config.borderMode == BORDER_OFF) return R.drawable.widget_background_transparent
        return when (config.contrastMode) {
            CONTRAST_LIGHT_TEXT -> R.drawable.widget_background_liquid_glass_frame_dark
            CONTRAST_DARK_TEXT -> R.drawable.widget_background_liquid_glass_frame_light
            else -> R.drawable.widget_background_liquid_glass_frame
        }
    }

    private fun resolveBackgroundResId(config: WidgetConfig): Int {
        val borderless = config.borderMode == BORDER_OFF
        return when (config.appearancePreset) {
            APPEARANCE_LIQUID_GLASS -> when {
                config.backgroundOpacityPercent == 0 -> R.drawable.widget_background_transparent
                config.contrastMode == CONTRAST_LIGHT_TEXT -> R.drawable.widget_background_liquid_glass_body_dark
                config.contrastMode == CONTRAST_DARK_TEXT -> R.drawable.widget_background_liquid_glass_body_light
                else -> R.drawable.widget_background_liquid_glass_body
            }
            APPEARANCE_SOLID -> if (borderless) {
                R.drawable.widget_background_solid_borderless
            } else {
                R.drawable.widget_background_solid
            }
            APPEARANCE_TRANSPARENT -> if (config.borderMode == BORDER_ON) {
                R.drawable.widget_background_transparent_border
            } else {
                R.drawable.widget_background_transparent
            }
            APPEARANCE_CELADON -> if (borderless) {
                R.drawable.widget_background_celadon_borderless
            } else {
                R.drawable.widget_background_celadon
            }
            APPEARANCE_SEAL -> if (borderless) {
                R.drawable.widget_background_seal_borderless
            } else {
                R.drawable.widget_background_seal
            }
            else -> resolveOpacityBackgroundResId(config, borderless)
        }
    }

    private fun resolveOpacityBackgroundResId(config: WidgetConfig, borderless: Boolean): Int {
        return when (config.backgroundOpacityPercent) {
            0 -> if (config.borderMode == BORDER_ON) {
                R.drawable.widget_background_transparent_border
            } else {
                R.drawable.widget_background_transparent
            }
            in 1..25 -> if (borderless) {
                R.drawable.widget_background_translucent_25_borderless
            } else {
                R.drawable.widget_background_translucent_25
            }
            in 26..50 -> if (borderless) {
                R.drawable.widget_background_translucent_50_borderless
            } else {
                R.drawable.widget_background_translucent_50
            }
            100 -> if (borderless) {
                R.drawable.widget_background_borderless
            } else {
                R.drawable.widget_background
            }
            else -> if (borderless) {
                R.drawable.widget_background_translucent_borderless
            } else {
                R.drawable.widget_background_translucent
            }
        }
    }

    private fun resolveTextColors(config: WidgetConfig, useLightText: Boolean): WidgetTextColors {
        return when {
            config.appearancePreset == APPEARANCE_LIQUID_GLASS && useLightText -> WidgetTextColors(
                primary = LiquidGlassDarkText,
                secondary = LiquidGlassDarkSecondary,
                accent = GoldAccent
            )
            config.appearancePreset == APPEARANCE_LIQUID_GLASS && !useLightText -> WidgetTextColors(
                primary = LiquidGlassLightText,
                secondary = NativeGlassSecondary,
                accent = NativeGlassAccent
            )
            config.appearancePreset == APPEARANCE_SEAL && useLightText -> WidgetTextColors(
                primary = PaperText,
                secondary = PaperSecondary,
                accent = GoldAccent
            )
            isMilkyGlassSurface(config) && !useLightText -> WidgetTextColors(
                primary = NativeGlassText,
                secondary = NativeGlassSecondary,
                accent = NativeGlassAccent
            )
            useLightText -> WidgetTextColors(
                primary = DarkText,
                secondary = DarkSecondary,
                accent = DarkAccent
            )
            else -> WidgetTextColors(
                primary = InkText,
                secondary = InkSecondary,
                accent = SealAccent
            )
        }
    }

    private fun resolveItemLayoutResId(config: WidgetConfig, useLightText: Boolean, isDark: Boolean): Int {
        if (!needsTextProtection(config, useLightText, isDark)) return R.layout.widget_countdown_item
        return if (useLightText) {
            R.layout.widget_countdown_item_shadow_dark
        } else {
            R.layout.widget_countdown_item_shadow_light
        }
    }

    internal fun needsTextProtection(config: WidgetConfig, useLightText: Boolean, isDark: Boolean): Boolean {
        if (isLiquidGlassSurface(config)) return true
        // Wallpaper shows through low-opacity glass; protect text in either theme.
        if (isMilkyGlassSurface(config)) {
            return config.backgroundOpacityPercent <= 50 || useLightText != isDark
        }
        return when (config.appearancePreset) {
            APPEARANCE_TRANSPARENT -> true
            APPEARANCE_SYSTEM,
            APPEARANCE_TRANSLUCENT -> config.backgroundOpacityPercent < 100
            else -> false
        }
    }

    internal fun resolveUseLightText(config: WidgetConfig, theme: WidgetThemeSnapshot): Boolean {
        return when (config.contrastMode) {
            CONTRAST_LIGHT_TEXT -> true
            CONTRAST_DARK_TEXT -> false
            // Glass follows the theme: milky glass with ink text by day, deep glass with light text by night.
            else -> config.appearancePreset == APPEARANCE_SEAL || theme.isDark
        }
    }

    private fun isMilkyGlassSurface(config: WidgetConfig): Boolean {
        return (config.appearancePreset == APPEARANCE_TRANSLUCENT ||
            config.appearancePreset == APPEARANCE_SYSTEM) && config.backgroundOpacityPercent in 1..99
    }
}
