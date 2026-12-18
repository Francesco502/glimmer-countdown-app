package com.example.timeapk.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.timeapk.R

private fun scaleSp(value: Int, scale: Float): TextUnit = (value * scale).sp

// glimmer_serif.ttf is a single variable font (wght 200-900); each declared weight
// pins its wght axis explicitly so rendering matches the weight Compose selects.
@OptIn(ExperimentalTextApi::class)
private fun glimmerSerif(weight: FontWeight) = Font(
    R.font.glimmer_serif,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private val SongSerifFontFamily = FontFamily(
    SongSerifComposeWeightStops.map { glimmerSerif(FontWeight(it)) }
)

private val ZcoolXiaoWeiFontFamily = FontFamily(
    Font(R.font.glimmer_xiaowei_regular, weight = FontWeight.Normal)
)

fun typographyForFontPreset(preset: Int, baseScale: Float = 1f): Typography {
    val scale = baseScale.coerceIn(SongDesignTokens.BaseFontScaleMin, SongDesignTokens.BaseFontScaleMax)
    val sanitizedPreset = sanitizeFontPreset(preset)
    val isSongThinSerif = sanitizedPreset == FONT_PRESET_NOTO_SERIF_SC
    val isSongTitleSansBody = sanitizedPreset == FONT_PRESET_SONG_TITLE_SANS_BODY
    val isDisplaySerif = sanitizedPreset == FONT_PRESET_ZCOOL_XIAOWEI
    val bodyFamily = when (sanitizedPreset) {
        FONT_PRESET_NOTO_SERIF_SC -> SongSerifFontFamily
        FONT_PRESET_SONG_TITLE_SANS_BODY -> FontFamily.SansSerif
        FONT_PRESET_SYSTEM_SANS -> FontFamily.SansSerif
        FONT_PRESET_ZCOOL_XIAOWEI -> SongSerifFontFamily
        FONT_PRESET_SYSTEM_SERIF -> FontFamily.Serif
        else -> FontFamily.Default
    }
    val displayFamily = when (sanitizedPreset) {
        FONT_PRESET_NOTO_SERIF_SC -> SongSerifFontFamily
        FONT_PRESET_SONG_TITLE_SANS_BODY -> SongSerifFontFamily
        FONT_PRESET_SYSTEM_SANS -> FontFamily.SansSerif
        FONT_PRESET_ZCOOL_XIAOWEI -> ZcoolXiaoWeiFontFamily
        FONT_PRESET_SYSTEM_SERIF -> FontFamily.Serif
        else -> FontFamily.Default
    }
    val numbersFamily = when (sanitizedPreset) {
        FONT_PRESET_NOTO_SERIF_SC -> SongSerifFontFamily
        FONT_PRESET_SONG_TITLE_SANS_BODY -> SongSerifFontFamily
        FONT_PRESET_SYSTEM_SANS -> FontFamily.SansSerif
        FONT_PRESET_ZCOOL_XIAOWEI -> SongSerifFontFamily
        FONT_PRESET_SYSTEM_SERIF -> FontFamily.Serif
        else -> FontFamily.Default
    }

    val displayWeight = when {
        isSongThinSerif || isSongTitleSansBody -> opticalDisplayFontWeight(34f * scale, sanitizedPreset)
        isDisplaySerif -> FontWeight.Normal
        else -> opticalDisplayFontWeight(34f * scale, sanitizedPreset)
    }
    val titleWeight = if (isSongThinSerif || isSongTitleSansBody || isDisplaySerif) {
        FontWeight.Normal
    } else {
        FontWeight.Medium
    }
    val bodyWeight = FontWeight.Normal
    val labelWeight = when {
        isSongThinSerif || isDisplaySerif -> FontWeight.Normal
        isSongTitleSansBody -> FontWeight.Medium
        else -> FontWeight.Medium
    }

    return Typography(
        displayLarge = TextStyle(
            fontFamily = numbersFamily,
            fontWeight = opticalDisplayFontWeight(34f * scale, sanitizedPreset),
            fontSize = scaleSp(34, scale),
            lineHeight = scaleSp(42, scale),
            letterSpacing = (-0.5).sp,
            fontFeatureSettings = "tnum"
        ),
        displayMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = if (isDisplaySerif) displayWeight else opticalDisplayFontWeight(30f * scale, sanitizedPreset),
            fontSize = scaleSp(30, scale),
            lineHeight = scaleSp(38, scale),
            letterSpacing = (-0.5).sp,
            fontFeatureSettings = "tnum"
        ),
        displaySmall = TextStyle(
            fontFamily = numbersFamily,
            fontWeight = opticalDisplayFontWeight(26f * scale, sanitizedPreset),
            fontSize = scaleSp(26, scale),
            lineHeight = scaleSp(34, scale),
            letterSpacing = (-0.5).sp,
            fontFeatureSettings = "tnum"
        ),
        headlineLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = titleWeight,
            fontSize = scaleSp(28, scale),
            lineHeight = scaleSp(36, scale),
            letterSpacing = 0.2.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = titleWeight,
            fontSize = scaleSp(24, scale),
            lineHeight = scaleSp(32, scale),
            letterSpacing = 0.2.sp
        ),
        headlineSmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = titleWeight,
            fontSize = scaleSp(21, scale),
            lineHeight = scaleSp(28, scale),
            letterSpacing = 0.2.sp
        ),
        titleLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = titleWeight,
            fontSize = scaleSp(20, scale),
            lineHeight = scaleSp(28, scale),
            letterSpacing = 0.2.sp
        ),
        titleMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = titleWeight,
            fontSize = scaleSp(17, scale),
            lineHeight = scaleSp(24, scale),
            letterSpacing = 0.2.sp
        ),
        titleSmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = titleWeight,
            fontSize = scaleSp(15, scale),
            lineHeight = scaleSp(22, scale),
            letterSpacing = 0.2.sp,
            fontFeatureSettings = "tnum"
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyWeight,
            fontSize = scaleSp(16, scale),
            lineHeight = scaleSp(26, scale),
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyWeight,
            fontSize = scaleSp(14, scale),
            lineHeight = scaleSp(22, scale),
            letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyWeight,
            fontSize = scaleSp(13, scale),
            lineHeight = scaleSp(18, scale),
            letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = labelWeight,
            fontSize = scaleSp(14, scale),
            lineHeight = scaleSp(20, scale),
            letterSpacing = 0.sp
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = labelWeight,
            fontSize = scaleSp(12, scale),
            lineHeight = scaleSp(16, scale),
            letterSpacing = 0.4.sp,
            fontFeatureSettings = "tnum"
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = labelWeight,
            fontSize = scaleSp(11, scale),
            lineHeight = scaleSp(16, scale),
            letterSpacing = 0.4.sp
        )
    )
}
