package com.example.timeapk

import java.io.File

/**
 * 4.3.5 split EventEntryScreen into EventEntryScreen.kt and EventEntryFormSections.kt.
 * Source-contract tests read them concatenated in their original declaration order
 * so section anchors (EventEntryScreen -> EventEntryBody -> EventInputForm -> SongInk*) hold.
 */
object EventEntrySourceFiles {
    private val files = listOf(
        "EventEntryScreen.kt",
        "EventEntryFormSections.kt"
    )

    fun combined(): String = files.joinToString("\n") { name ->
        val relative = "com/example/timeapk/ui/event/$name"
        listOf(
            File("src/main/java/$relative"),
            File("app/src/main/java/$relative")
        ).firstOrNull(File::exists)?.readText(Charsets.UTF_8)
            ?: error("Missing event entry source: $name")
    }
}
