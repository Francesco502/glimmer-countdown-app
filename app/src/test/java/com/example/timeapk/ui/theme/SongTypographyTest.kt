package com.example.timeapk.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.timeapk.ui.common.solveSingleLineFontSizeSp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SongTypographyTest {
    @Test
    fun opticalSongWeightCurve_interpolatesSmoothlyBetweenStops() {
        assertEquals(220, opticalSongWeightValue(40f))
        assertEquals(220, opticalSongWeightValue(34f))
        assertEquals(253, opticalSongWeightValue(29f))
        assertEquals(285, opticalSongWeightValue(24f))
        assertEquals(343, opticalSongWeightValue(20f))
        assertEquals(400, opticalSongWeightValue(16f))
        assertEquals(400, opticalSongWeightValue(12f))
    }

    @Test
    fun snapSongComposeWeight_mapsToRegisteredStops() {
        val registered = SongSerifComposeWeightStops.toSet()
        for (sp in 12..44) {
            val snapped = snapSongComposeWeight(opticalSongWeightValue(sp.toFloat()))
            assertTrue("Unexpected weight ${snapped.weight}", snapped.weight in registered)
        }
    }

    @Test
    fun songThinSerifPreset_usesNonNegativeLetterSpacingForDisplayText() {
        val typography = typographyForFontPreset(preset = FONT_PRESET_NOTO_SERIF_SC, baseScale = 1f)

        assertTrue(typography.displayLarge.letterSpacing.value >= 0f)
        assertTrue(typography.displayMedium.letterSpacing.value >= 0f)
        assertTrue(typography.displaySmall.letterSpacing.value >= 0f)
        assertEquals(FontWeight(220), typography.displayLarge.fontWeight)
        assertEquals(FontWeight.Normal, typography.bodyLarge.fontWeight)
        assertEquals("tnum", typography.displayLarge.fontFeatureSettings)
        assertEquals("tnum", typography.displaySmall.fontFeatureSettings)
    }

    @Test
    fun songTitleSansBodyPreset_combinesSerifHeadingsAndSansBody() {
        val typography = typographyForFontPreset(preset = FONT_PRESET_SONG_TITLE_SANS_BODY, baseScale = 1f)

        assertEquals(FontFamily.SansSerif, typography.bodyLarge.fontFamily)
        assertEquals(FontWeight(220), typography.displayLarge.fontWeight)
        assertEquals(FontWeight.Normal, typography.bodyLarge.fontWeight)
        assertEquals("tnum", typography.displayLarge.fontFeatureSettings)
    }

    @Test
    fun nonSongPresets_neverUseHeavySemiBoldNumbers() {
        listOf(FONT_PRESET_DEFAULT, FONT_PRESET_SYSTEM_SERIF, FONT_PRESET_SYSTEM_SANS).forEach { preset ->
            val typography = typographyForFontPreset(preset = preset, baseScale = 1f)
            assertNotEquals(FontWeight.SemiBold, typography.displayLarge.fontWeight)
            assertNotEquals(FontWeight.SemiBold, typography.displayMedium.fontWeight)
            assertNotEquals(FontWeight.SemiBold, typography.displaySmall.fontWeight)
        }
    }

    @Test
    fun singleLineSolver_shrinksWithinBoundsAndRespectsFloor() {
        val fitted = solveSingleLineFontSizeSp(maxSp = 34f, minSp = 12f) { sp ->
            sp * 5f <= 105f
        }
        assertTrue(fitted in 20.5f..21.1f)

        val floored = solveSingleLineFontSizeSp(maxSp = 34f, minSp = 12f) { false }
        assertEquals(12f, floored, 0.01f)
    }

    @Test
    fun bundledFontPresets_referenceMultiplePackagedChineseFonts() {
        val source = readSource("ui/theme/Type.kt")
        val presetSource = readSource("ui/theme/FontPresets.kt")

        assertTrue(source.contains("R.font.glimmer_serif"))
        assertTrue(source.contains("R.font.glimmer_xiaowei_regular"))
        assertTrue(source.contains("FontVariation.weight("))
        assertTrue(source.contains("FontFamily.SansSerif"))
        assertTrue(source.contains("FONT_PRESET_NOTO_SERIF_SC"))
        assertTrue(source.contains("FONT_PRESET_SONG_TITLE_SANS_BODY"))
        assertTrue(source.contains("FONT_PRESET_SYSTEM_SANS"))
        assertTrue(source.contains("FONT_PRESET_ZCOOL_XIAOWEI"))
        assertTrue(presetSource.contains("FONT_PRESET_SYSTEM_SANS"))
        assertTrue(presetSource.contains("FONT_PRESET_SONG_TITLE_SANS_BODY"))
    }

    private fun readSource(relative: String): String {
        val direct = File("src/main/java/com/example/timeapk/$relative")
        if (direct.exists()) {
            return direct.readText(Charsets.UTF_8)
        }
        val fromRoot = File("app/src/main/java/com/example/timeapk/$relative")
        require(fromRoot.exists()) { "Missing source file: $relative" }
        return fromRoot.readText(Charsets.UTF_8)
    }
}
