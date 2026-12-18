package com.example.timeapk.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.timeapk.ui.theme.LocalFontPreset
import com.example.timeapk.ui.theme.opticalDisplayFontWeight

/**
 * Finds the largest single-line font size in `[minSp, maxSp]` that satisfies [fits].
 */
internal fun solveSingleLineFontSizeSp(
    maxSp: Float,
    minSp: Float,
    fits: (Float) -> Boolean
): Float {
    val safeMin = minSp.coerceAtLeast(1f)
    val safeMax = maxSp.coerceAtLeast(safeMin)
    if (fits(safeMax)) return safeMax
    if (!fits(safeMin)) return safeMin
    var low = safeMin
    var high = safeMax
    repeat(12) {
        val mid = (low + high) / 2f
        if (fits(mid)) {
            low = mid
        } else {
            high = mid
        }
    }
    return low.coerceIn(safeMin, safeMax)
}

@Composable
internal fun OpticalSingleLineCountdown(
    content: String,
    unit: String,
    baseStyle: TextStyle,
    unitStyle: TextStyle,
    maxFontSizeSp: Float,
    color: Color,
    modifier: Modifier = Modifier,
    minFontSizeSp: Float = 12f,
    unitColor: Color = color.copy(alpha = 0.72f),
    fontPreset: Int = LocalFontPreset.current,
    textAlign: TextAlign = TextAlign.End,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.End,
    gap: Dp = 4.dp
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val boxAlignment = when (horizontalArrangement) {
        Arrangement.Center -> Alignment.Center
        Arrangement.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }
    BoxWithConstraints(modifier = modifier, contentAlignment = boxAlignment) {
        val maxWidthPx = constraints.maxWidth
        val gapPx = with(density) { gap.roundToPx() }
        val safeFontScale = density.fontScale.coerceAtLeast(1f)
        val effectiveMinSp = (minFontSizeSp / safeFontScale).coerceAtLeast(7f)
        val effectiveUnitFloorSp = (9f / safeFontScale).coerceAtLeast(6f)
        val safeMaxSp = maxFontSizeSp.coerceAtLeast(effectiveMinSp)
        val baseUnitSp = unitStyle.fontSize.value.takeIf { it > 0f } ?: 12f
        val (resolvedSp, resolvedUnitSp) = remember(
            content,
            unit,
            maxWidthPx,
            gapPx,
            safeMaxSp,
            effectiveMinSp,
            effectiveUnitFloorSp,
            fontPreset,
            density.density,
            density.fontScale,
            baseStyle,
            unitStyle
        ) {
            if (maxWidthPx <= 0 || content.isEmpty()) {
                safeMaxSp to baseUnitSp
            } else {
                val safeAvailablePx = (maxWidthPx - 2).coerceAtLeast(1)
                fun unitSpFor(numberSp: Float): Float {
                    if (unit.isEmpty()) return baseUnitSp
                    val ratio = (numberSp / safeMaxSp).coerceIn(0.45f, 1f)
                    val scaled = if (numberSp < safeMaxSp * 0.65f) {
                        (baseUnitSp * ratio.coerceAtLeast(0.78f)).coerceAtLeast(effectiveUnitFloorSp)
                    } else {
                        baseUnitSp
                    }
                    val proportionalCap = (numberSp * 0.65f).coerceAtLeast(effectiveUnitFloorSp)
                    return minOf(scaled, baseUnitSp, proportionalCap)
                }

                val chosenSp = solveSingleLineFontSizeSp(safeMaxSp, effectiveMinSp) { candidateSp ->
                    val candidateUnitSp = unitSpFor(candidateSp)
                    val unitWidthPx = if (unit.isEmpty()) {
                        0
                    } else {
                        textMeasurer.measure(
                            text = unit,
                            style = unitStyle.copy(
                                fontSize = candidateUnitSp.sp,
                                lineHeight = (candidateUnitSp * 1.25f).sp
                            ),
                            maxLines = 1,
                            softWrap = false
                        ).size.width + gapPx
                    }
                    val candidateStyle = baseStyle.copy(
                        fontSize = candidateSp.sp,
                        lineHeight = (candidateSp * 1.18f).sp,
                        fontWeight = opticalDisplayFontWeight(candidateSp, fontPreset)
                    )
                    val measured = textMeasurer.measure(
                        text = content,
                        style = candidateStyle,
                        maxLines = 1,
                        softWrap = false
                    )
                    !measured.hasVisualOverflow && measured.size.width + unitWidthPx <= safeAvailablePx
                }
                chosenSp to unitSpFor(chosenSp)
            }
        }

        val resolvedStyle = baseStyle.copy(
            fontSize = resolvedSp.sp,
            lineHeight = (resolvedSp * 1.18f).sp,
            fontWeight = opticalDisplayFontWeight(resolvedSp, fontPreset)
        )
        val resolvedUnitStyle = unitStyle.copy(
            fontSize = resolvedUnitSp.sp,
            lineHeight = (resolvedUnitSp * 1.25f).sp
        )

        Row(
            horizontalArrangement = if (horizontalArrangement == Arrangement.Center) {
                Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
            } else {
                Arrangement.spacedBy(gap)
            },
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = content,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .alignByBaseline(),
                style = resolvedStyle,
                color = color,
                maxLines = 1,
                softWrap = false,
                textAlign = textAlign,
                overflow = TextOverflow.Clip
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    modifier = Modifier.alignByBaseline(),
                    style = resolvedUnitStyle,
                    color = unitColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
