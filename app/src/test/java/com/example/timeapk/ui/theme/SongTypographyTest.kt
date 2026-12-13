package com.example.timeapk.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SongTypographyTest {
    @Test
    fun songThinSerifPreset_usesNonNegativeLetterSpacingForDisplayText() {
        val typography = typographyForFontPreset(preset = FONT_PRESET_NOTO_SERIF_SC, baseScale = 1f)

        assertTrue(typography.displayLarge.letterSpacing.value >= 0f)
        assertTrue(typography.displayMedium.letterSpacing.value >= 0f)
        assertTrue(typography.displaySmall.letterSpacing.value >= 0f)
        assertEquals(FontWeight.Normal, typography.bodyLarge.fontWeight)
        assertEquals("tnum", typography.displayLarge.fontFeatureSettings)
        assertEquals("tnum", typography.displaySmall.fontFeatureSettings)
    }

    @Test
    fun songTitleSansBodyPreset_combinesSerifHeadingsAndSansBody() {
        val typography = typographyForFontPreset(preset = FONT_PRESET_SONG_TITLE_SANS_BODY, baseScale = 1f)

        assertEquals(FontFamily.SansSerif, typography.bodyLarge.fontFamily)
        assertEquals(FontWeight.Normal, typography.bodyLarge.fontWeight)
        assertEquals("tnum", typography.displayLarge.fontFeatureSettings)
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
