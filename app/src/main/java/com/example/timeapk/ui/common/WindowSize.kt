package com.example.timeapk.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowMetricsCalculator
import kotlinx.coroutines.CancellationException

/** 窗口宽度分级，与 Material 窗口尺寸类断点一致：600dp / 840dp。 */
enum class WindowWidthClass { Compact, Medium, Expanded }

fun windowWidthClassFor(width: Dp): WindowWidthClass = when {
    width < 600.dp -> WindowWidthClass.Compact
    width < 840.dp -> WindowWidthClass.Medium
    else -> WindowWidthClass.Expanded
}

sealed interface FoldablePosture {
    data object Normal : FoldablePosture
    data class BookPosture(val hingeRatio: Float) : FoldablePosture
}

internal fun computeBookPosture(
    isSeparating: Boolean,
    isVertical: Boolean,
    hingeLeft: Int,
    hingeRight: Int,
    containerWidth: Int
): FoldablePosture {
    if (!isSeparating || !isVertical || containerWidth <= 0) {
        return FoldablePosture.Normal
    }
    val hingeCenter = (hingeLeft + hingeRight) / 2f
    val ratio = (hingeCenter / containerWidth.toFloat()).coerceIn(0.25f, 0.75f)
    return FoldablePosture.BookPosture(hingeRatio = ratio)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun rememberFoldablePosture(): FoldablePosture {
    val activity = LocalContext.current.findActivity()
    if (activity == null) return FoldablePosture.Normal
    val posture by produceState<FoldablePosture>(initialValue = FoldablePosture.Normal, activity) {
        try {
            WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .collect { layoutInfo ->
                    val foldingFeature = layoutInfo.displayFeatures
                        .filterIsInstance<FoldingFeature>()
                        .firstOrNull {
                            it.isSeparating && it.orientation == FoldingFeature.Orientation.VERTICAL
                        }
                    if (foldingFeature == null) {
                        value = FoldablePosture.Normal
                    } else {
                        val bounds = foldingFeature.bounds
                        val containerWidth = runCatching {
                            WindowMetricsCalculator.getOrCreate()
                                .computeCurrentWindowMetrics(activity)
                                .bounds
                                .width()
                        }.getOrDefault(activity.resources.displayMetrics.widthPixels)
                        value = computeBookPosture(
                            isSeparating = foldingFeature.isSeparating,
                            isVertical = foldingFeature.orientation == FoldingFeature.Orientation.VERTICAL,
                            hingeLeft = bounds.left,
                            hingeRight = bounds.right,
                            containerWidth = containerWidth
                        )
                    }
                }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            value = FoldablePosture.Normal
        }
    }
    return posture
}
