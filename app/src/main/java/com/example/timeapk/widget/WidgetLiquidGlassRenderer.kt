package com.example.timeapk.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import com.example.timeapk.R
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class WidgetLiquidGlassSpec(
    val isDarkSurface: Boolean,
    val borderMode: Int,
    val cornerMode: Int
) {
    val cacheKey: String
        get() = "${if (isDarkSurface) 1 else 0}-$borderMode-$cornerMode"
}

/**
 * Generates an aspect-normalized directional Fresnel specular rim and subtle
 * convex interior sheen for Liquid Glass widgets within RemoteViews bitmap limits.
 */
internal object WidgetLiquidGlassRenderer {
    const val MAX_PIXELS = 180_000
    private const val MAX_RENDER_SCALE = 2.0f
    private const val MIN_SIDE_PX = 24
    private const val CACHE_MAX_BYTES = 4 * 1024 * 1024

    private val bitmapCache = object : LruCache<String, Bitmap>(CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    internal fun computeBitmapDimensions(
        widthDp: Int,
        heightDp: Int,
        density: Float
    ): Triple<Int, Int, Float> {
        val safeW = widthDp.coerceAtLeast(1)
        val safeH = heightDp.coerceAtLeast(1)
        val baseScale = density.coerceIn(1.0f, MAX_RENDER_SCALE)
        var rawW = safeW * baseScale
        var rawH = safeH * baseScale
        val rawArea = rawW * rawH
        if (rawArea > MAX_PIXELS) {
            val factor = sqrt(MAX_PIXELS.toFloat() / rawArea)
            rawW *= factor
            rawH *= factor
        }
        var w = rawW.roundToInt().coerceAtLeast(MIN_SIDE_PX)
        var h = rawH.roundToInt().coerceAtLeast(MIN_SIDE_PX)
        while (w * h > MAX_PIXELS) {
            if (w >= h && w > MIN_SIDE_PX) {
                w -= 1
            } else if (h > MIN_SIDE_PX) {
                h -= 1
            } else {
                break
            }
        }
        val effectiveScale = w.toFloat() / safeW.toFloat()
        return Triple(w, h, effectiveScale)
    }

    internal fun resolveCornerRadiusDimenRes(cornerMode: Int): Int {
        return when (cornerMode) {
            CORNER_SMALL -> R.dimen.widget_background_radius_small
            CORNER_MEDIUM -> R.dimen.widget_background_radius_medium
            CORNER_LARGE -> R.dimen.widget_background_radius_large
            else -> R.dimen.widget_background_radius
        }
    }

    internal fun clampCornerRadiusPx(radiusPx: Float, widthPx: Int, heightPx: Int): Float =
        radiusPx.coerceIn(0f, minOf(widthPx, heightPx) / 2f)

    fun render(
        context: Context,
        spec: WidgetLiquidGlassSpec,
        widthDp: Int,
        heightDp: Int
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        val (w, h, scale) = computeBitmapDimensions(widthDp, heightDp, density)
        val radiusDp = context.resources.getDimension(resolveCornerRadiusDimenRes(spec.cornerMode)) / density
        val radiusPx = clampCornerRadiusPx(radiusDp * scale, w, h)
        val cacheKey = "$w-$h-${radiusPx.roundToInt()}-${spec.cacheKey}"

        synchronized(bitmapCache) {
            bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
        }

        val bitmap = createBitmap(w, h)
        drawGlassEffects(Canvas(bitmap), w.toFloat(), h.toFloat(), scale, radiusPx, spec)

        synchronized(bitmapCache) {
            bitmapCache.put(cacheKey, bitmap)
        }
        return bitmap
    }

    private fun drawGlassEffects(
        canvas: Canvas,
        width: Float,
        height: Float,
        scale: Float,
        radiusPx: Float,
        spec: WidgetLiquidGlassSpec
    ) {
        val outerRect = RectF(0f, 0f, width, height)
        val clipPath = Path().apply {
            addRoundRect(outerRect, radiusPx, radiusPx, Path.Direction.CW)
        }
        val scaleMatrix = Matrix().apply { setScale(width, height) }

        // Pass 1: Interior convex glass sheen clipped to the exact rounded silhouette.
        canvas.withClip(clipPath) {
            val sheenColors = if (spec.isDarkSurface) {
                intArrayOf(0x24FFFFFF, 0x0AFFFFFF, 0x00FFFFFF, 0x10FFFFFF)
            } else {
                intArrayOf(0x3DFFFFFF, 0x12FFFFFF, 0x00FFFFFF, 0x1AFFFFFF)
            }
            val sheenStops = if (spec.isDarkSurface) {
                floatArrayOf(0f, 0.30f, 0.62f, 1f)
            } else {
                floatArrayOf(0f, 0.32f, 0.65f, 1f)
            }
            val sheenShader = LinearGradient(
                0f, 0f, 1f, 1f,
                sheenColors,
                sheenStops,
                Shader.TileMode.CLAMP
            ).apply { setLocalMatrix(scaleMatrix) }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = sheenShader
            }
            drawRect(outerRect, fillPaint)

            val domeHeight = (height * 0.24f).coerceAtLeast(1f)
            val domeShader = LinearGradient(
                0f, 0f, 0f, domeHeight,
                intArrayOf(if (spec.isDarkSurface) 0x1CFFFFFF else 0x2CFFFFFF, 0x00FFFFFF),
                null,
                Shader.TileMode.CLAMP
            )
            fillPaint.shader = domeShader
            drawRect(0f, 0f, width, domeHeight, fillPaint)
        }

        if (spec.borderMode == BORDER_OFF) return

        val boost = if (spec.borderMode == BORDER_ON) 1.22f else 1.0f
        fun scaleWhiteAlpha(baseAlpha: Int): Int {
            val scaled = (baseAlpha * boost).roundToInt().coerceIn(0, 255)
            return (scaled shl 24) or 0x00FFFFFF
        }

        val rimWidth = (if (spec.borderMode == BORDER_ON) 1.5f else 1.25f) * scale
        val halfRim = rimWidth / 2f
        val rimRect = RectF(halfRim, halfRim, width - halfRim, height - halfRim)
        val rimRadius = (radiusPx - halfRim).coerceAtLeast(0f)

        // Pass 2: Primary directional Fresnel specular rim normalized by aspect ratio.
        val rimAlphas = if (spec.isDarkSurface) {
            intArrayOf(0xC8, 0x4D, 0x1C, 0x42, 0x94)
        } else {
            intArrayOf(0xEB, 0x75, 0x2E, 0x66, 0xB8)
        }
        val rimColors = IntArray(rimAlphas.size) { index -> scaleWhiteAlpha(rimAlphas[index]) }
        val rimShader = LinearGradient(
            0f, 0f, 1f, 1f,
            rimColors,
            floatArrayOf(0f, 0.22f, 0.50f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        ).apply { setLocalMatrix(scaleMatrix) }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = rimWidth
            shader = rimShader
        }
        canvas.drawRoundRect(rimRect, rimRadius, rimRadius, strokePaint)

        // Pass 3: Top-lip specular catchlight across the upper curved edge.
        val catchlightHeight = (height * 0.18f).coerceAtLeast(1f)
        strokePaint.shader = LinearGradient(
            0f, 0f, 0f, catchlightHeight,
            intArrayOf(scaleWhiteAlpha(if (spec.isDarkSurface) 0x59 else 0x73), 0x00FFFFFF),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rimRect, rimRadius, rimRadius, strokePaint)

        // Pass 4: Inner optical thickness bevel.
        val innerInset = rimWidth * 1.15f
        if (width > innerInset * 2f + 4f && height > innerInset * 2f + 4f) {
            val innerRect = RectF(innerInset, innerInset, width - innerInset, height - innerInset)
            val innerRadius = (radiusPx - innerInset).coerceAtLeast(0f)
            val innerStrokeWidth = 0.85f * scale
            strokePaint.strokeWidth = innerStrokeWidth
            strokePaint.shader = LinearGradient(
                0f, 0f, 1f, 1f,
                intArrayOf(scaleWhiteAlpha(0x2E), 0x00FFFFFF, scaleWhiteAlpha(0x1C)),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            ).apply { setLocalMatrix(scaleMatrix) }
            canvas.drawRoundRect(innerRect, innerRadius, innerRadius, strokePaint)
        }
    }
}
