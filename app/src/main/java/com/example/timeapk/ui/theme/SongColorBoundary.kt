package com.example.timeapk.ui.theme

data class SongColorClassification(
    val normalizedHex: String?,
    val isRecommended: Boolean
)

object SongColorBoundary {
    private val recommendedHexes = listOf(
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
    )

    fun recommendedPresetHexes(): List<String> = recommendedHexes

    fun classify(hex: String?): SongColorClassification {
        val normalized = normalizeHex(hex)
        return SongColorClassification(
            normalizedHex = normalized,
            isRecommended = normalized != null && normalized in recommendedHexes
        )
    }

    private fun normalizeHex(hex: String?): String? {
        if (hex.isNullOrBlank()) return null
        val trimmed = hex.trim()
        val prefixed = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
        if (!Regex("^#[0-9A-Fa-f]{6}$").matches(prefixed)) return null
        return prefixed.uppercase()
    }
}
