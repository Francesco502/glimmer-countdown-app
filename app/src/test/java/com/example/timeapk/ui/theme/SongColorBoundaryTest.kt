package com.example.timeapk.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongColorBoundaryTest {
    @Test
    fun recommendedPresetHexes_areLimitedToSongSemanticPalette() {
        assertEquals(
            listOf(
                "#A3462A",
                "#7D321B",
                "#3E6675",
                "#3B6B58",
                "#5B8E79",
                "#AC8F62",
                "#F6F3EB",
                "#FFFCF5",
                "#ECEAE2",
                "#242E2A",
                "#59635D"
            ),
            SongColorBoundary.recommendedPresetHexes()
        )
    }

    @Test
    fun classify_rejectsHighChromaColorsOutsideSongBoundary() {
        assertTrue(SongColorBoundary.classify("#A3462A").isRecommended)
        assertFalse(SongColorBoundary.classify("#FF00FF").isRecommended)
    }
}
