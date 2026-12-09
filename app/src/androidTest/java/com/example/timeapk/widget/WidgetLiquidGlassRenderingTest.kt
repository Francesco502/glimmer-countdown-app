package com.example.timeapk.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.timeapk.R
import com.example.timeapk.ui.settings.buildWidgetPreviewView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetLiquidGlassRenderingTest {
    @Test
    fun liquidGlassRendersDirectionalFresnelRimEvenAtLowBodyOpacity() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val theme = WidgetThemeResolver.resolve(context)
            val config = WidgetConfig.default().copy(
                appearancePreset = APPEARANCE_LIQUID_GLASS,
                backgroundOpacityPercent = 20,
                borderMode = BORDER_AUTO,
                cornerMode = CORNER_MEDIUM
            )
            val roots = listOf(
                CountdownAppWidgetProvider.buildWidgetRemoteViews(
                    context, 63001, WidgetSizeBucket.WIDE_SHORT, config, theme,
                    attachRemoteAdapter = false, widthDp = 320, heightDp = 150
                ).apply(context, FrameLayout(context)),
                SingleEventWidgetProvider.buildViews(
                    context, 63002, null, config, theme, 220, 220
                ).apply(context, FrameLayout(context)),
                buildWidgetPreviewView(
                    FrameLayout(context),
                    WidgetContentSnapshot(
                        emptyList(),
                        WidgetStylePolicy.resolve(WidgetSizeBucket.WIDE_SHORT, 1f),
                        WidgetRenderPolicy.resolve(config, theme),
                        widthDp = 320,
                        heightDp = 150
                    )
                )
            )
            roots.forEach { root ->
                val rim = root.findViewById<ImageView>(R.id.widget_glass_rim)
                val body = root.findViewById<ImageView>(R.id.widget_background_image)
                assertEquals(View.VISIBLE, rim.visibility)
                assertEquals(View.VISIBLE, body.visibility)
                val rimBitmap = (rim.drawable as? BitmapDrawable)?.bitmap
                assertNotNull("Liquid glass rim must attach a BitmapDrawable", rimBitmap)
                assertTrue(rimBitmap!!.width * rimBitmap.height <= WidgetLiquidGlassRenderer.MAX_PIXELS)
            }

            val wideBitmap = WidgetLiquidGlassRenderer.render(
                context,
                WidgetLiquidGlassSpec(isDarkSurface = true, borderMode = BORDER_AUTO, cornerMode = CORNER_MEDIUM),
                widthDp = 320,
                heightDp = 150
            )
            val w = wideBitmap.width
            val h = wideBitmap.height
            val topLeftMaxAlpha = maxCornerAlpha(wideBitmap, 0, (w * 0.12f).toInt(), 0, (h * 0.16f).toInt())
            val topRightMaxAlpha = maxCornerAlpha(wideBitmap, (w * 0.88f).toInt(), w, 0, (h * 0.16f).toInt())
            val bottomRightMaxAlpha = maxCornerAlpha(wideBitmap, (w * 0.88f).toInt(), w, (h * 0.84f).toInt(), h)
            assertTrue("Top-left rim alpha ($topLeftMaxAlpha) should exceed top-right valley ($topRightMaxAlpha)", topLeftMaxAlpha > topRightMaxAlpha)
            assertTrue("Bottom-right rim alpha ($bottomRightMaxAlpha) should exceed top-right valley ($topRightMaxAlpha)", bottomRightMaxAlpha > topRightMaxAlpha)
        }
    }

    @Test
    fun reapplyingNonLiquidGlassPresetClearsRimLayerWithoutResidualPixels() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val theme = WidgetThemeResolver.resolve(context)
            fun listViews(preset: Int, opacity: Int) = CountdownAppWidgetProvider.buildWidgetRemoteViews(
                context, 63003, WidgetSizeBucket.STANDARD_SQUARE,
                WidgetConfig.default().copy(appearancePreset = preset, backgroundOpacityPercent = opacity),
                theme, attachRemoteAdapter = false, widthDp = 220, heightDp = 220
            )

            val root = listViews(APPEARANCE_LIQUID_GLASS, 50).apply(context, FrameLayout(context))
            assertEquals(View.VISIBLE, root.findViewById<ImageView>(R.id.widget_glass_rim).visibility)

            listViews(APPEARANCE_TRANSLUCENT, 50).reapply(context, root)
            val rimAfterSwitch = root.findViewById<ImageView>(R.id.widget_glass_rim)
            assertEquals(View.GONE, rimAfterSwitch.visibility)
            assertNull(rimAfterSwitch.drawable)

            root.findViewById<View>(R.id.widget_root).visibility = View.INVISIBLE
            val spec = View.MeasureSpec.makeMeasureSpec(160, View.MeasureSpec.EXACTLY)
            root.measure(spec, spec)
            root.layout(0, 0, 160, 160)
            val bitmap = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
            try {
                root.draw(Canvas(bitmap))
                assertTrue(Color.alpha(bitmap.getPixel(80, 80)) in 125..131)
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun maxCornerAlpha(bitmap: Bitmap, startX: Int, endX: Int, startY: Int, endY: Int): Int {
        var maxAlpha = 0
        for (y in startY until endY) {
            for (x in startX until endX) {
                val alpha = Color.alpha(bitmap.getPixel(x, y))
                if (alpha > maxAlpha) maxAlpha = alpha
            }
        }
        return maxAlpha
    }
}
