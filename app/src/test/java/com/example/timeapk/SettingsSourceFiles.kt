package com.example.timeapk

import java.io.File

/**
 * 4.3.5 split the settings sub-screens into five files under ui/settings/.
 * Source-contract tests read them concatenated in their original declaration order
 * so cross-section anchors remain stable.
 */
object SettingsSourceFiles {
    val files = listOf(
        "SettingsSubScreens.kt",
        "DisplaySettingsContent.kt",
        "MilestoneSettingsContent.kt",
        "DataSettingsContent.kt",
        "AboutSettingsContent.kt"
    )

    val relativePaths: List<String> = files.map { "ui/settings/$it" }

    fun combined(): String = relativePaths.joinToString("\n") { relative ->
        listOf(
            File("src/main/java/com/example/timeapk/$relative"),
            File("app/src/main/java/com/example/timeapk/$relative")
        ).firstOrNull(File::exists)?.readText(Charsets.UTF_8)
            ?: error("Missing settings source: $relative")
    }
}
