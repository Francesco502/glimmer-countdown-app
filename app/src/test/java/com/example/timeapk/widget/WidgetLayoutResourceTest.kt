package com.example.timeapk.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

class WidgetLayoutResourceTest {
    @Test
    fun widgetEmptyState_isCenteredWithinWidgetCanvas() {
        val defaultLayout = readLayoutText("layout/widget_countdown.xml")
        val v31Layout = readLayoutText("layout-v31/widget_countdown.xml")
        val sharedContent = readLayoutText("layout/widget_countdown_content.xml")

        listOf(defaultLayout, v31Layout).forEach { layout ->
            assertTrue(layout.contains("<include layout=\"@layout/widget_countdown_content\""))
        }
        assertTrue(v31Layout.contains("android:clipToOutline=\"true\""))
        val emptyBlock = sharedContent.substringAfter("android:id=\"@+id/widget_empty\"")
            .substringBefore("</TextView>")
        assertTrue(emptyBlock.contains("android:layout_height=\"match_parent\""))
        assertTrue(emptyBlock.contains("android:gravity=\"center\""))
        assertFalse(emptyBlock.contains("android:layout_marginTop=\"8dp\""))
    }

    @Test
    fun listWidget_usesTransparentRowDividerWithoutLineDrawables() {
        val sharedContent = readLayoutText("layout/widget_countdown_content.xml")
        assertTrue(sharedContent.contains("android:divider=\"@android:color/transparent\""))
        assertFalse(sharedContent.contains("widget_list_divider"))

        val resRoot = File("src/main/res").takeIf(File::exists) ?: File("app/src/main/res")
        assertFalse(File(resRoot, "drawable/widget_list_divider.xml").exists())
        assertFalse(File(resRoot, "drawable-night/widget_list_divider.xml").exists())
    }

    @Test
    fun singleEventCornerLayouts_keepDistinctBackgroundLayoutsAndV31ClipToOutline() {
        listOf(
            "layout/widget_single_event_corner_small.xml",
            "layout/widget_single_event_corner_medium.xml",
            "layout/widget_single_event_corner_large.xml"
        ).forEach { relative ->
            val xml = readLayoutText(relative)
            assertTrue("$relative missing top-level background id", xml.contains("android:id=\"@android:id/background\""))
            assertTrue("$relative missing shared single-event include", xml.contains("<include layout=\"@layout/widget_single_event_content\""))
        }
        listOf(
            "layout-v31/widget_countdown_corner_small.xml",
            "layout-v31/widget_single_event_corner_small.xml",
            "layout-v31/widget_single_event_corner_large.xml"
        ).forEach { relative ->
            val xml = readLayoutText(relative)
            assertTrue("$relative must clip to outline", xml.contains("android:clipToOutline=\"true\""))
        }
        val resRoot = File("src/main/res").takeIf(File::exists) ?: File("app/src/main/res")
        listOf("layout", "layout-v31").forEach { dir ->
            val redundant = File(resRoot, dir).listFiles { _, name ->
                name.startsWith("widget_") && name.contains("_transparent")
            }.orEmpty()
            assertTrue("Redundant transparent layouts should be deleted in $dir: ${redundant.toList()}", redundant.isEmpty())
        }
    }

    @Test
    fun translucentWidgetBackgrounds_keepOpaqueFillsForRuntimeAlphaIncludingHighlights() {
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        listOf("drawable", "drawable-night").forEach { directory ->
            listOf("", "_borderless").forEach { border ->
                listOf(25, 50, 75).forEach { opacity ->
                    val suffix = if (opacity == 75) "" else "_$opacity"
                    val relative = "$directory/widget_background_translucent$suffix$border.xml"
                    val document = parser.parse(readLayoutText(relative).byteInputStream())
                    val shapes = document.getElementsByTagName("shape")
                    // Runtime image alpha controls opacity; fills must not attenuate it again.
                    listOf(0.0, 0.5, 1.0).forEach { position ->
                        var alpha = 0.0
                        for (index in 0 until shapes.length) {
                            val shape = shapes.item(index) as org.w3c.dom.Element
                            val gradient = shape.getElementsByTagName("gradient").item(0) as? org.w3c.dom.Element
                            val solid = shape.getElementsByTagName("solid").item(0) as? org.w3c.dom.Element
                            fun colorAlpha(color: String) = color.substring(1, 3).toInt(16) / 255.0
                            val fillAlpha = if (gradient != null) {
                                val start = colorAlpha(gradient.getAttribute("android:startColor"))
                                val end = colorAlpha(gradient.getAttribute("android:endColor"))
                                start + (end - start) * position
                            } else {
                                colorAlpha(requireNotNull(solid).getAttribute("android:color"))
                            }
                            alpha = fillAlpha + alpha * (1.0 - fillAlpha)
                        }
                        assertEquals(
                            "$relative at $position", 255,
                            (alpha * 255).roundToInt()
                        )
                    }
                }
            }
        }
    }

    @Test
    fun widgetChrome_usesNativeRoundedGlassMetrics() {
        val dimens = readLayoutText("values/dimens.xml")
        val v31Dimens = readLayoutText("values-v31/dimens.xml")

        assertTrue(dimens.contains("<dimen name=\"widget_background_radius\">22dp</dimen>"))
        assertTrue(dimens.contains("<dimen name=\"widget_stroke_width\">0.5dp</dimen>"))
        assertTrue(v31Dimens.contains("@android:dimen/system_app_widget_background_radius"))
    }

    @Test
    fun placedWidgets_areReconfigurableOnAndroid9Through12PlusLaunchers() {
        val v31ProviderInfo = readLayoutText("xml-v31/countdown_widget_info.xml")
        val v31SingleProviderInfo = readLayoutText("xml-v31/single_event_widget_info.xml")
        val v28ProviderInfo = readLayoutText("xml-v28/countdown_widget_info.xml")
        val v28SingleProviderInfo = readLayoutText("xml-v28/single_event_widget_info.xml")

        assertTrue(v31ProviderInfo.contains("android:configure=\"com.example.timeapk.widget.WidgetConfigActivity\""))
        assertTrue(v31ProviderInfo.contains("android:widgetFeatures=\"reconfigurable|configuration_optional\""))
        assertTrue(v31ProviderInfo.contains("android:widgetCategory=\"home_screen|keyguard\""))
        assertTrue(v31SingleProviderInfo.contains("android:widgetCategory=\"home_screen|keyguard\""))
        assertTrue(v28ProviderInfo.contains("android:configure=\"com.example.timeapk.widget.WidgetConfigActivity\""))
        assertTrue(v28ProviderInfo.contains("android:widgetFeatures=\"reconfigurable\""))
        assertTrue(v28SingleProviderInfo.contains("android:configure=\"com.example.timeapk.widget.SingleEventWidgetConfigActivity\""))
        assertTrue(v28SingleProviderInfo.contains("android:widgetFeatures=\"reconfigurable\""))
    }

    @Test
    fun widgetConfigActivities_useLiveWallpaperTransparentTheme() {
        val manifest = File("src/main/AndroidManifest.xml").takeIf(File::exists)
            ?.readText(Charsets.UTF_8)
            ?: File("app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifest.contains("android:name=\".widget.WidgetConfigActivity\""))
        assertTrue(manifest.contains("android:name=\".widget.SingleEventWidgetConfigActivity\""))
        assertEquals(2, Regex("""android:theme="@style/Theme\.TimeAPK\.WidgetConfig"""").findAll(manifest).count())

        listOf("values/themes.xml", "values-v31/themes.xml").forEach { relative ->
            val themes = readLayoutText(relative)
            assertTrue("$relative missing Theme.TimeAPK.WidgetConfig", themes.contains("name=\"Theme.TimeAPK.WidgetConfig\""))
            assertTrue("$relative missing windowShowWallpaper", themes.contains("<item name=\"android:windowShowWallpaper\">true</item>"))
            assertTrue("$relative missing transparent windowBackground", themes.contains("<item name=\"android:windowBackground\">@android:color/transparent</item>"))
        }
    }

    @Test
    fun shadowWidgetItemLayouts_keepRequiredIdsAndTextProtection() {
        val darkShadowLayout = readLayoutText("layout/widget_countdown_item_shadow_dark.xml")
        val lightShadowLayout = readLayoutText("layout/widget_countdown_item_shadow_light.xml")

        listOf(darkShadowLayout, lightShadowLayout).forEach { layout ->
            assertTrue(layout.contains("android:id=\"@+id/widget_item_root\""))
            assertTrue(layout.contains("android:id=\"@+id/widget_item_title\""))
            assertTrue(layout.contains("android:id=\"@+id/widget_item_value\""))
            assertTrue(layout.contains("android:shadowRadius=\""))
        }
        assertTrue(darkShadowLayout.contains("android:shadowColor=\"#99000000\""))
        assertTrue(lightShadowLayout.contains("android:shadowColor=\"#CCFFFFFF\""))
    }

    @Test
    fun listWidgetValues_useRegularSerifWithoutBoldAndSingleEventIncludesHeroImage() {
        listOf(
            "layout/widget_countdown_item.xml",
            "layout/widget_countdown_item_shadow_dark.xml",
            "layout/widget_countdown_item_shadow_light.xml",
            "layout/widget_countdown_item_stacked.xml",
            "layout/widget_countdown_item_stacked_shadow_dark.xml",
            "layout/widget_countdown_item_stacked_shadow_light.xml",
            "layout/widget_preview_list.xml"
        ).forEach { relative ->
            val xml = readLayoutText(relative)
            assertFalse("$relative must not bold widget values", xml.contains("android:textStyle=\"bold\""))
            assertTrue("$relative must use serif fontFamily", xml.contains("android:fontFamily=\"serif\""))
        }

        listOf(
            "layout/widget_countdown_item.xml",
            "layout/widget_countdown_item_shadow_dark.xml",
            "layout/widget_countdown_item_shadow_light.xml",
            "layout/widget_countdown_item_stacked.xml",
            "layout/widget_countdown_item_stacked_shadow_dark.xml",
            "layout/widget_countdown_item_stacked_shadow_light.xml"
        ).forEach { relative ->
            val xml = readLayoutText(relative)
            assertTrue("$relative missing widget_item_dot", xml.contains("android:id=\"@+id/widget_item_dot\""))
        }

        val singleContent = readLayoutText("layout/widget_single_event_content.xml")
        assertTrue(singleContent.contains("android:id=\"@+id/single_hero_image\""))
        assertTrue(singleContent.contains("android:id=\"@+id/single_text_hero_row\""))
    }

    @Test
    fun liquidGlassRimOverlayAndDrawables_arePresentAndValid() {
        listOf("layout/widget_countdown_content.xml", "layout/widget_single_event_content.xml").forEach { relative ->
            val xml = readLayoutText(relative)
            assertTrue("$relative missing widget_glass_rim", xml.contains("android:id=\"@+id/widget_glass_rim\""))
            val rimBlock = xml.substringAfter("android:id=\"@+id/widget_glass_rim\"").substringBefore("/>")
            assertTrue("$relative rim must default to gone", rimBlock.contains("android:visibility=\"gone\""))
        }

        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        listOf(
            "drawable/widget_background_liquid_glass_body.xml",
            "drawable-night/widget_background_liquid_glass_body.xml",
            "drawable/widget_background_liquid_glass_body_light.xml",
            "drawable/widget_background_liquid_glass_body_dark.xml",
            "drawable/widget_background_liquid_glass_frame.xml",
            "drawable-night/widget_background_liquid_glass_frame.xml",
            "drawable/widget_background_liquid_glass_frame_light.xml",
            "drawable/widget_background_liquid_glass_frame_dark.xml"
        ).forEach { relative ->
            val text = readLayoutText(relative)
            assertTrue("$relative must use widgetBackgroundRadius", text.contains("?attr/widgetBackgroundRadius"))
            val doc = parser.parse(text.byteInputStream())
            assertEquals("shape", doc.documentElement.tagName)
        }
    }

    private fun readLayoutText(relative: String): String {
        val direct = File("src/main/res/$relative")
        if (direct.exists()) {
            return direct.readText(Charsets.UTF_8)
        }
        val fromRoot = File("app/src/main/res/$relative")
        require(fromRoot.exists()) { "Missing layout file: $relative" }
        return fromRoot.readText(Charsets.UTF_8)
    }
}
