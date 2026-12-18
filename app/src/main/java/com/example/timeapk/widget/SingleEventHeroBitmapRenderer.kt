package com.example.timeapk.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.LruCache
import android.util.TypedValue
import androidx.core.graphics.createBitmap
import com.example.timeapk.ui.common.solveSingleLineFontSizeSp
import com.example.timeapk.ui.theme.SongOpticalTypefaceResolver
import com.example.timeapk.ui.theme.opticalSongWeightValue
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class SingleEventHeroMetrics(
    val numberSp: Float,
    val unitSp: Float,
    val opticalWeight: Int
)

internal object SingleEventHeroBitmapRenderer {
    private const val MAX_PIXELS = 120_000
    private const val MAX_RENDER_SCALE = 3.0f
    private const val CACHE_MAX_BYTES = 2 * 1024 * 1024
    private const val UNIT_GAP_DP = 3f
    private const val SHADOW_PAD_DP = 3f

    private val bitmapCache = object : LruCache<String, Bitmap>(CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    internal fun computeHeroMetrics(
        unit: String,
        widthDp: Int,
        heightDp: Int,
        fontScale: Float,
        systemFontScale: Float,
        paddingDp: Float,
        measureNumberPx: (sizeSp: Float, weight: Int) -> Float,
        measureUnitPx: (sizeSp: Float) -> Float,
        availableWidthPx: Float,
        gapPx: Float
    ): SingleEventHeroMetrics {
        val safeSystemScale = systemFontScale.coerceAtLeast(0.5f)
        val showsDate = SingleEventWidgetPolicy.showsDate(widthDp, heightDp)
        val maxContentHeightDp = (heightDp - 2f * paddingDp).coerceAtLeast(16f) *
            if (showsDate) 0.42f else 0.54f
        val heightCappedMaxSp = maxContentHeightDp / (1.15f * safeSystemScale)
        val minSp = (6f / safeSystemScale).coerceAtLeast(4f)
        val baseMaxSp = (SingleEventWidgetPolicy.numberTextSp(widthDp, heightDp) * fontScale)
            .coerceAtMost(heightCappedMaxSp.coerceAtLeast(minSp))
            .coerceAtLeast(minSp)

        fun unitSpFor(numberSp: Float): Float {
            if (unit.isEmpty()) return 0f
            val unitFloorSp = (7f / safeSystemScale).coerceAtLeast(4f)
            val cap = (numberSp * 0.45f).coerceAtLeast(unitFloorSp).coerceAtMost(numberSp * 0.8f)
            return (13f * fontScale).coerceIn(unitFloorSp, cap.coerceAtLeast(unitFloorSp))
        }

        val safeWidthPx = (availableWidthPx - 2f).coerceAtLeast(1f)
        val resolvedNumberSp = solveSingleLineFontSizeSp(baseMaxSp, minSp) { candidateSp ->
            val wght = opticalSongWeightValue(candidateSp)
            val numberWidth = measureNumberPx(candidateSp, wght)
            val unitWidth = if (unit.isEmpty()) 0f else gapPx + measureUnitPx(unitSpFor(candidateSp))
            numberWidth + unitWidth <= safeWidthPx
        }
        return SingleEventHeroMetrics(
            numberSp = resolvedNumberSp,
            unitSp = unitSpFor(resolvedNumberSp),
            opticalWeight = opticalSongWeightValue(resolvedNumberSp)
        )
    }

    fun render(
        context: Context,
        text: SingleEventWidgetText,
        fontPreset: Int,
        numberColor: Int,
        unitColor: Int,
        shadowColor: Int?,
        widthDp: Int,
        heightDp: Int,
        fontScale: Float,
        paddingDp: Float = SingleEventWidgetPolicy.containerPaddingDp(widthDp, heightDp).toFloat()
    ): Bitmap {
        val resources = context.resources
        val metrics = resources.displayMetrics
        val density = metrics.density.coerceAtLeast(1f)
        val systemFontScale = resources.configuration.fontScale.coerceAtLeast(0.5f)
        val paddingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, paddingDp, metrics)
        val shadowHorizontalPadPx = if (shadowColor != null) {
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, SHADOW_PAD_DP * 2f, metrics)
        } else {
            0f
        }
        val availableWidthPx = (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, widthDp.toFloat(), metrics) -
            2f * paddingPx - shadowHorizontalPadPx).coerceAtLeast(1f)
        val gapPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, UNIT_GAP_DP, metrics)

        val numberPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = numberColor
            fontFeatureSettings = "tnum"
        }
        val unitPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = unitColor
            typeface = SongOpticalTypefaceResolver.resolveUnitTypeface(context, fontPreset)
        }

        val heroMetrics = computeHeroMetrics(
            unit = text.unit,
            widthDp = widthDp,
            heightDp = heightDp,
            fontScale = fontScale,
            systemFontScale = systemFontScale,
            paddingDp = paddingDp,
            measureNumberPx = { sizeSp, _ ->
                numberPaint.typeface = if (text.isToday) {
                    SongOpticalTypefaceResolver.resolveTodayTypeface(context, fontPreset, sizeSp)
                } else {
                    SongOpticalTypefaceResolver.resolveNumberTypeface(context, fontPreset, sizeSp)
                }
                numberPaint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
                numberPaint.measureText(text.number)
            },
            measureUnitPx = { unitSp ->
                unitPaint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, unitSp, metrics)
                unitPaint.measureText(text.unit)
            },
            availableWidthPx = availableWidthPx,
            gapPx = gapPx
        )

        val cacheKey = listOf(
            text.number,
            text.unit,
            if (text.isToday) 1 else 0,
            fontPreset,
            numberColor,
            unitColor,
            shadowColor ?: 0,
            widthDp,
            heightDp,
            (fontScale * 100).roundToInt(),
            (density * 100).roundToInt(),
            (systemFontScale * 100).roundToInt()
        ).joinToString("|")

        synchronized(bitmapCache) {
            bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
        }

        val desiredScale = density.coerceIn(1f, MAX_RENDER_SCALE)
        val numberSpPxAtScale = heroMetrics.numberSp * systemFontScale
        val unitSpPxAtScale = heroMetrics.unitSp * systemFontScale
        val numberPaintDraw = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = numberColor
            fontFeatureSettings = "tnum"
            typeface = if (text.isToday) {
                SongOpticalTypefaceResolver.resolveTodayTypeface(context, fontPreset, heroMetrics.numberSp)
            } else {
                SongOpticalTypefaceResolver.resolveNumberTypeface(context, fontPreset, heroMetrics.numberSp)
            }
            textSize = numberSpPxAtScale * desiredScale
        }
        val unitPaintDraw = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = unitColor
            typeface = SongOpticalTypefaceResolver.resolveUnitTypeface(context, fontPreset)
            textSize = unitSpPxAtScale * desiredScale
        }

        val shadowPadAtScale = if (shadowColor != null) SHADOW_PAD_DP * desiredScale else 0f
        val gapAtScale = if (text.unit.isNotEmpty()) UNIT_GAP_DP * desiredScale else 0f
        val numWidth = numberPaintDraw.measureText(text.number)
        val unitWidth = if (text.unit.isNotEmpty()) unitPaintDraw.measureText(text.unit) else 0f
        val numFm = numberPaintDraw.fontMetrics
        val unitFm = if (text.unit.isNotEmpty()) unitPaintDraw.fontMetrics else numFm
        val ascent = minOf(numFm.ascent, unitFm.ascent)
        val descent = maxOf(numFm.descent, unitFm.descent)

        var rawW = ceil(numWidth + gapAtScale + unitWidth + shadowPadAtScale * 2f).toInt().coerceAtLeast(1)
        var rawH = ceil(descent - ascent + shadowPadAtScale * 2f).toInt().coerceAtLeast(1)
        var effectiveScale = desiredScale
        if (rawW * rawH > MAX_PIXELS) {
            val downscale = sqrt(MAX_PIXELS.toFloat() / (rawW * rawH).toFloat())
            effectiveScale = (desiredScale * downscale).coerceAtLeast(0.5f)
            numberPaintDraw.textSize = numberSpPxAtScale * effectiveScale
            unitPaintDraw.textSize = unitSpPxAtScale * effectiveScale
            val sNumFm = numberPaintDraw.fontMetrics
            val sUnitFm = if (text.unit.isNotEmpty()) unitPaintDraw.fontMetrics else sNumFm
            val sAscent = minOf(sNumFm.ascent, sUnitFm.ascent)
            val sDescent = maxOf(sNumFm.descent, sUnitFm.descent)
            val sShadowPad = if (shadowColor != null) SHADOW_PAD_DP * effectiveScale else 0f
            val sGap = if (text.unit.isNotEmpty()) UNIT_GAP_DP * effectiveScale else 0f
            rawW = ceil(
                numberPaintDraw.measureText(text.number) + sGap +
                    (if (text.unit.isNotEmpty()) unitPaintDraw.measureText(text.unit) else 0f) +
                    sShadowPad * 2f
            ).toInt().coerceAtLeast(1)
            rawH = ceil(sDescent - sAscent + sShadowPad * 2f).toInt().coerceAtLeast(1)
        }

        val finalShadowPad = if (shadowColor != null) SHADOW_PAD_DP * effectiveScale else 0f
        val finalGap = if (text.unit.isNotEmpty()) UNIT_GAP_DP * effectiveScale else 0f
        val finalNumFm = numberPaintDraw.fontMetrics
        val finalUnitFm = if (text.unit.isNotEmpty()) unitPaintDraw.fontMetrics else finalNumFm
        val finalAscent = minOf(finalNumFm.ascent, finalUnitFm.ascent)

        if (shadowColor != null) {
            val radius = (2.0f * effectiveScale).coerceAtLeast(1f)
            val dy = 1.0f * effectiveScale
            numberPaintDraw.setShadowLayer(radius, 0f, dy, shadowColor)
            unitPaintDraw.setShadowLayer(radius, 0f, dy, shadowColor)
        }

        val bitmap = createBitmap(rawW, rawH).apply {
            this.density = (DisplayMetrics.DENSITY_DEFAULT * effectiveScale).roundToInt().coerceAtLeast(1)
        }
        val canvas = Canvas(bitmap)
        val baseline = -finalAscent + finalShadowPad
        canvas.drawText(text.number, finalShadowPad, baseline, numberPaintDraw)
        if (text.unit.isNotEmpty()) {
            val unitX = finalShadowPad + numberPaintDraw.measureText(text.number) + finalGap
            canvas.drawText(text.unit, unitX, baseline, unitPaintDraw)
        }

        synchronized(bitmapCache) {
            bitmapCache.put(cacheKey, bitmap)
        }
        return bitmap
    }

    internal fun clearCacheForTest() {
        synchronized(bitmapCache) {
            bitmapCache.evictAll()
        }
    }
}
