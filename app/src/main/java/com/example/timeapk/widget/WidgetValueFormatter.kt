package com.example.timeapk.widget

import com.example.timeapk.ui.common.solveSingleLineFontSizeSp
import java.util.Locale

internal data class WidgetValueLayout(val text: String, val stacked: Boolean)
internal data class WidgetValueLayoutWithSize(val text: String, val stacked: Boolean, val valueSp: Float)

object WidgetValueFormatter {

    internal fun fitMeasuredValue(
        candidates: List<String>,
        availableWidth: Float,
        gap: Float,
        measure: (String) -> Float
    ): WidgetValueLayout {
        require(candidates.isNotEmpty())
        // Reserve half of the horizontal row for a readable title.
        candidates.firstOrNull { measure(it) <= (availableWidth - gap) / 2f }?.let {
            return WidgetValueLayout(it, stacked = false)
        }
        // The shortest semantic text may wrap, but must never lose direction or units.
        return WidgetValueLayout(
            candidates.firstOrNull { measure(it) <= availableWidth } ?: candidates.last(),
            stacked = true
        )
    }

    internal fun fitMeasuredValueWithShrink(
        candidates: List<String>,
        availableWidth: Float,
        gap: Float,
        baseSp: Float,
        minSp: Float = 9.5f,
        measureAtSp: (String, Float) -> Float
    ): WidgetValueLayoutWithSize {
        require(candidates.isNotEmpty())
        val safeMin = minSp.coerceAtLeast(1f)
        val safeBase = baseSp.coerceAtLeast(safeMin)
        val singleLineBudget = ((availableWidth - gap) * 0.52f).coerceAtLeast(1f)
        candidates.firstOrNull { measureAtSp(it, safeBase) <= (availableWidth - gap) / 2f }?.let {
            return WidgetValueLayoutWithSize(it, stacked = false, valueSp = safeBase)
        }
        val shortest = candidates.last()
        if (measureAtSp(shortest, safeMin) <= singleLineBudget) {
            val resolvedSp = solveSingleLineFontSizeSp(safeBase, safeMin) { sp ->
                measureAtSp(shortest, sp) <= singleLineBudget
            }
            return WidgetValueLayoutWithSize(shortest, stacked = false, valueSp = resolvedSp)
        }
        val stackedText = candidates.firstOrNull { measureAtSp(it, safeMin) <= availableWidth } ?: shortest
        val stackedSp = solveSingleLineFontSizeSp(safeBase, safeMin) { sp ->
            measureAtSp(stackedText, sp) <= availableWidth
        }
        return WidgetValueLayoutWithSize(stackedText, stacked = true, valueSp = stackedSp)
    }

    fun semanticValueOrFallback(
        preferredText: String,
        fallbackText: String,
        maxChars: Int
    ): String {
        if (preferredText.isBlank()) return fallbackText
        val visibleLength = preferredText.count { !it.isWhitespace() }
        return if (visibleLength <= maxChars) preferredText else fallbackText
    }

    internal fun compactDayCount(value: Long): String {
        val absValue = value.coerceAtLeast(0L)
        val compact = when {
            absValue < 100_000L -> absValue.toString()
            absValue < 1_000_000L -> "${absValue / 1_000L}k"
            absValue < 1_000_000_000L -> formatWithUnit(absValue, 1_000_000.0, "m")
            else -> formatWithUnit(absValue, 1_000_000_000.0, "b")
        }
        return compact
    }

    private fun formatWithUnit(value: Long, base: Double, unit: String): String {
        val scaled = value / base
        val text = if (scaled >= 10) scaled.toLong().toString() else String.format(Locale.US, "%.1f", scaled)
        val trimmed = text.removeSuffix(".0")
        return "$trimmed$unit"
    }
}
