package com.example.timeapk.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import android.graphics.fonts.FontVariationAxis
import android.os.Build
import android.util.TypedValue
import androidx.annotation.RequiresApi
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.example.timeapk.R
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

const val SONG_OPTICAL_WGHT_LARGE = 220
const val SONG_OPTICAL_WGHT_MID = 285
const val SONG_OPTICAL_WGHT_SMALL = 400

val SongSerifComposeWeightStops = intArrayOf(220, 245, 270, 285, 300, 340, 370, 400, 500, 600)

internal val LocalFontPreset = staticCompositionLocalOf { FONT_PRESET_NOTO_SERIF_SC }

/**
 * Computes the optical variable font weight (`wght`) for Song Serif based on rendered size in sp.
 * Larger numerals stay slender (220), while compact sizes gain stroke weight (up to 400) for legibility.
 */
fun opticalSongWeightValue(sizeSp: Float): Int {
    val weight = when {
        sizeSp >= 34f -> SONG_OPTICAL_WGHT_LARGE.toFloat()
        sizeSp >= 24f -> SONG_OPTICAL_WGHT_LARGE + ((34f - sizeSp) / 10f) *
            (SONG_OPTICAL_WGHT_MID - SONG_OPTICAL_WGHT_LARGE)
        sizeSp > 16f -> SONG_OPTICAL_WGHT_MID + ((24f - sizeSp) / 8f) *
            (SONG_OPTICAL_WGHT_SMALL - SONG_OPTICAL_WGHT_MID)
        else -> SONG_OPTICAL_WGHT_SMALL.toFloat()
    }
    return weight.roundToInt().coerceIn(SONG_OPTICAL_WGHT_LARGE, SONG_OPTICAL_WGHT_SMALL)
}

fun snapSongComposeWeight(wght: Int): FontWeight {
    val nearest = SongSerifComposeWeightStops.minByOrNull { abs(it - wght) } ?: SONG_OPTICAL_WGHT_SMALL
    return FontWeight(nearest)
}

fun usesSongSerifForNumbers(fontPreset: Int): Boolean {
    return when (sanitizeFontPreset(fontPreset)) {
        FONT_PRESET_NOTO_SERIF_SC,
        FONT_PRESET_SONG_TITLE_SANS_BODY,
        FONT_PRESET_ZCOOL_XIAOWEI -> true
        else -> false
    }
}

fun opticalDisplayFontWeight(sizeSp: Float, fontPreset: Int): FontWeight {
    val sanitized = sanitizeFontPreset(fontPreset)
    return when {
        usesSongSerifForNumbers(sanitized) -> snapSongComposeWeight(opticalSongWeightValue(sizeSp))
        sanitized == FONT_PRESET_SYSTEM_SANS -> if (sizeSp >= 32f) FontWeight.Light else FontWeight.Normal
        else -> FontWeight.Normal
    }
}

internal object SongOpticalTypefaceResolver {
    private val cache = ConcurrentHashMap<Pair<Int, Int>, Typeface>()

    fun resolveNumberTypeface(context: Context, fontPreset: Int, sizeSp: Float): Typeface {
        val sanitized = sanitizeFontPreset(fontPreset)
        return when {
            usesSongSerifForNumbers(sanitized) ->
                resolveSongSerifTypeface(context, opticalSongWeightValue(sizeSp))
            sanitized == FONT_PRESET_SYSTEM_SANS -> resolveSystemSansTypeface(sizeSp)
            sanitized == FONT_PRESET_SYSTEM_SERIF -> Typeface.SERIF
            else -> Typeface.DEFAULT
        }
    }

    fun resolveTodayTypeface(context: Context, fontPreset: Int, sizeSp: Float): Typeface {
        val sanitized = sanitizeFontPreset(fontPreset)
        if (sanitized == FONT_PRESET_ZCOOL_XIAOWEI) {
            return ResourcesCompat.getFont(context, R.font.glimmer_xiaowei_regular)
                ?: resolveSongSerifTypeface(context, opticalSongWeightValue(sizeSp))
        }
        return resolveNumberTypeface(context, sanitized, sizeSp)
    }

    fun resolveUnitTypeface(context: Context, fontPreset: Int): Typeface {
        val sanitized = sanitizeFontPreset(fontPreset)
        return when (sanitized) {
            FONT_PRESET_NOTO_SERIF_SC,
            FONT_PRESET_ZCOOL_XIAOWEI -> resolveSongSerifTypeface(context, SONG_OPTICAL_WGHT_SMALL)
            FONT_PRESET_SONG_TITLE_SANS_BODY,
            FONT_PRESET_SYSTEM_SANS -> Typeface.SANS_SERIF
            FONT_PRESET_SYSTEM_SERIF -> Typeface.SERIF
            else -> Typeface.DEFAULT
        }
    }

    fun resolveSongSerifTypeface(context: Context, weight: Int): Typeface {
        val clamped = weight.coerceIn(SONG_OPTICAL_WGHT_LARGE, SONG_OPTICAL_WGHT_SMALL)
        val quantized = (((clamped + 2) / 5) * 5).coerceIn(SONG_OPTICAL_WGHT_LARGE, SONG_OPTICAL_WGHT_SMALL)
        val key = R.font.glimmer_serif to quantized
        cache[key]?.let { return it }

        val built = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                buildApi29VariableSerif(context, quantized)
            } else {
                buildLegacyVariableSerif(context, quantized)
            }
        }.getOrNull() ?: ResourcesCompat.getFont(context, R.font.glimmer_serif) ?: Typeface.SERIF

        return cache.putIfAbsent(key, built) ?: built
    }

    private fun resolveSystemSansTypeface(sizeSp: Float): Typeface {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val weight = if (sizeSp >= 32f) 300 else 400
            return Typeface.create(Typeface.SANS_SERIF, weight, false)
        }
        return Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun buildApi29VariableSerif(context: Context, weight: Int): Typeface {
        val font = PlatformFont.Builder(context.resources, R.font.glimmer_serif)
            .setFontVariationSettings("'wght' $weight")
            .build()
        val family = PlatformFontFamily.Builder(font).build()
        return Typeface.CustomFallbackBuilder(family)
            .setSystemFallback("serif")
            .build()
    }

    private fun buildLegacyVariableSerif(context: Context, weight: Int): Typeface {
        val typedValue = TypedValue()
        context.resources.getValue(R.font.glimmer_serif, typedValue, true)
        val assetPath = requireNotNull(typedValue.string?.toString()) { "Missing font asset path" }
        return Typeface.Builder(context.assets, assetPath)
            .setFontVariationSettings(arrayOf(FontVariationAxis("wght", weight.toFloat())))
            .build()
    }
}
