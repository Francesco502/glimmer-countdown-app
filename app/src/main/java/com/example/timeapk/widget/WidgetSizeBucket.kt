package com.example.timeapk.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.annotation.RequiresApi
import kotlin.math.roundToInt

object WidgetSizeBucket {
    const val EXTRA_SIZE_BUCKET = "widget_size_bucket"

    const val COMPACT_SQUARE = 0
    const val STANDARD_SQUARE = 1
    const val WIDE_SHORT = 2
    const val TALL = 3

    const val SMALL = COMPACT_SQUARE
    const val MEDIUM = STANDARD_SQUARE
    const val LARGE = WIDE_SHORT

    private const val SMALL_MAX_WIDTH_DP = 130
    private const val MEDIUM_MAX_WIDTH_DP = 250
    private const val STANDARD_MIN_WIDTH_DP = 170
    private const val STANDARD_MIN_HEIGHT_DP = 170
    private const val WIDE_MIN_WIDTH_DP = 250
    private const val WIDE_MAX_HEIGHT_DP = 180
    private const val TALL_MIN_HEIGHT_DP = 240
    private const val TALL_MAX_WIDTH_DP = 200

    fun resolve(minWidthDp: Int, maxWidthDp: Int = minWidthDp): Int {
        val effectiveWidthDp = maxOf(minWidthDp, maxWidthDp)
        return when {
            effectiveWidthDp < SMALL_MAX_WIDTH_DP -> SMALL
            effectiveWidthDp < MEDIUM_MAX_WIDTH_DP -> MEDIUM
            else -> LARGE
        }
    }

    fun resolve(
        minWidthDp: Int,
        maxWidthDp: Int = minWidthDp,
        minHeightDp: Int,
        maxHeightDp: Int = minHeightDp
    ): Int {
        val effectiveWidthDp = maxOf(minWidthDp, maxWidthDp)
        val effectiveHeightDp = maxOf(minHeightDp, maxHeightDp)
        return when {
            effectiveWidthDp >= WIDE_MIN_WIDTH_DP && effectiveHeightDp <= WIDE_MAX_HEIGHT_DP -> WIDE_SHORT
            effectiveHeightDp >= TALL_MIN_HEIGHT_DP && effectiveWidthDp <= TALL_MAX_WIDTH_DP -> TALL
            effectiveWidthDp >= STANDARD_MIN_WIDTH_DP && effectiveHeightDp >= STANDARD_MIN_HEIGHT_DP -> STANDARD_SQUARE
            effectiveWidthDp <= SMALL_MAX_WIDTH_DP -> COMPACT_SQUARE
            effectiveWidthDp < MEDIUM_MAX_WIDTH_DP -> STANDARD_SQUARE
            else -> WIDE_SHORT
        }
    }

    internal fun nominalDimensionDp(cells: Int): Int = 40 + 70 * cells.coerceIn(1, 4)

    internal fun resolveRenderSizeDp(
        context: Context,
        options: Bundle?,
        fallbackWidthDp: Int = 220,
        fallbackHeightDp: Int = 220
    ): Pair<Int, Int> {
        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (options != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = readAppWidgetSizes(options)
            if (sizes.isNotEmpty()) {
                val chosen = if (isLandscape) {
                    sizes.maxByOrNull { it.width }
                } else {
                    sizes.minByOrNull { it.width }
                }
                if (chosen != null) {
                    return chosen.width.roundToInt().coerceAtLeast(1) to
                        chosen.height.roundToInt().coerceAtLeast(1)
                }
            }
        }
        val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val maxW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
        val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        val widthDp = if (isLandscape) {
            maxW.takeIf { it > 0 } ?: minW.takeIf { it > 0 } ?: fallbackWidthDp
        } else {
            minW.takeIf { it > 0 } ?: maxW.takeIf { it > 0 } ?: fallbackWidthDp
        }
        val heightDp = if (isLandscape) {
            minH.takeIf { it > 0 } ?: maxH.takeIf { it > 0 } ?: fallbackHeightDp
        } else {
            maxH.takeIf { it > 0 } ?: minH.takeIf { it > 0 } ?: fallbackHeightDp
        }
        return widthDp.coerceAtLeast(1) to heightDp.coerceAtLeast(1)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @Suppress("DEPRECATION")
    private fun readAppWidgetSizes(options: Bundle): List<SizeF> {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        } else {
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        }
        return raw?.filter { it.width > 0f && it.height > 0f }.orEmpty()
    }
}
