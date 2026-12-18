package com.example.timeapk.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongPaletteTest {
    @Test
    fun coreLightPalette_exposesSongSemanticColors() {
        assertEquals(Color(0xFFF6F3EB), SongPalette.Paper)
        assertEquals(Color(0xFFF1EEE6), SongPalette.PaperMuted)
        assertEquals(Color(0xFFECEAE2), SongPalette.PaperDeep)
        assertEquals(Color(0xFF242E2A), SongPalette.Ink)
        assertEquals(Color(0xFFA3462A), SongPalette.Seal)
        assertEquals(Color(0xFFE8EEE6), SongPalette.CeladonWash)
        assertEquals(Color(0xFF8BB3B8), SongPalette.CeladonBright)
        assertEquals(Color(0xFF3B6B58), SongPalette.BambooPrimary)
        assertEquals(Color(0xFF8FC4AE), SongPalette.BambooOnDark)
        assertEquals(Color(0xFFEEF3F0), SongPalette.CeladonPaper)
        assertEquals(Color(0xFFF8FBF9), SongPalette.CeladonSurface)
        assertEquals(Color(0xFFF2F4EE), SongPalette.BambooPaper)
        assertEquals(Color(0xFFFBFBF7), SongPalette.BambooSurface)
        assertEquals(Color(0xFF1B2220), SongDarkBackground)
        assertEquals(Color(0xFF242E29), SongDarkSurface)
        assertEquals(Color(0xFF2E3833), SongDarkSurfaceVariant)
        assertEquals(Color(0xFFE29881), SongDarkPrimary)
        assertEquals(Color(0xFFEEECE3), SongDarkTextOnSurface)
        assertEquals(Color(0xFFB3261E), SongLightError)
        assertEquals(Color(0xFFFF8A80), SongDarkError)
    }

    @Test
    fun lightThemeSurface_usesWarmPaperInsteadOfPureWhite() {
        assertEquals(Color(0xFFFFFCF5), SongLightSurface)
    }

    @Test
    fun coreLightPalette_meetsTextContrastOnPaper() {
        val contrast = ColorContrastGuardrail.contrastRatio(
            foreground = SongPalette.Ink,
            background = SongPalette.Paper
        )

        assertTrue(contrast >= ColorContrastGuardrail.AaNormalText)
    }
}
