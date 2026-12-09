package com.example.timeapk.widget

import com.example.timeapk.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLiquidGlassRendererTest {
    @Test
    fun computeBitmapDimensions_neverExceedsPixelBudgetAndPreservesAspectRatio() {
        val cases = listOf(
            Triple(110, 110, 3.0f),
            Triple(220, 220, 3.0f),
            Triple(320, 180, 3.0f),
            Triple(390, 110, 4.0f),
            Triple(320, 320, 4.0f),
            Triple(600, 600, 4.0f)
        )
        cases.forEach { (widthDp, heightDp, density) ->
            val (w, h, scale) = WidgetLiquidGlassRenderer.computeBitmapDimensions(widthDp, heightDp, density)
            assertTrue("Pixels $w x $h exceeded budget for $widthDp x $heightDp", w * h <= WidgetLiquidGlassRenderer.MAX_PIXELS)
            assertTrue(w >= 24 && h >= 24)
            assertTrue(scale > 0f)
            val expectedRatio = widthDp.toFloat() / heightDp.toFloat()
            val actualRatio = w.toFloat() / h.toFloat()
            assertEquals("Aspect ratio drifted for $widthDp x $heightDp", expectedRatio, actualRatio, 0.08f)
        }
    }

    @Test
    fun computeBitmapDimensions_clampsZeroOrNegativeInputsSafely() {
        val (w, h, scale) = WidgetLiquidGlassRenderer.computeBitmapDimensions(0, -10, 0.5f)
        assertTrue(w >= 24 && h >= 24)
        assertTrue(w * h <= WidgetLiquidGlassRenderer.MAX_PIXELS)
        assertTrue(scale > 0f)
    }

    @Test
    fun cornerHelpers_mapAllCornerModesAndClampRadius() {
        assertEquals(R.dimen.widget_background_radius, WidgetLiquidGlassRenderer.resolveCornerRadiusDimenRes(CORNER_SYSTEM))
        assertEquals(R.dimen.widget_background_radius_small, WidgetLiquidGlassRenderer.resolveCornerRadiusDimenRes(CORNER_SMALL))
        assertEquals(R.dimen.widget_background_radius_medium, WidgetLiquidGlassRenderer.resolveCornerRadiusDimenRes(CORNER_MEDIUM))
        assertEquals(R.dimen.widget_background_radius_large, WidgetLiquidGlassRenderer.resolveCornerRadiusDimenRes(CORNER_LARGE))

        assertEquals(20f, WidgetLiquidGlassRenderer.clampCornerRadiusPx(50f, 40, 80), 0.01f)
        assertEquals(0f, WidgetLiquidGlassRenderer.clampCornerRadiusPx(-5f, 40, 80), 0.01f)
    }
}
