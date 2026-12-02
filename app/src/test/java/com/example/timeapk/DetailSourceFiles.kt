package com.example.timeapk

import java.io.File

/**
 * 4.3.5 split DetailScreen into DetailScreen.kt and DetailHeroAndSupplements.kt.
 * Source-contract tests read them concatenated in their original declaration order
 * so section anchors (DetailScreen -> DetailHeroCard -> DetailSupplementSections -> DetailBottomActions) hold.
 */
object DetailSourceFiles {
    private val files = listOf(
        "DetailScreen.kt",
        "DetailHeroAndSupplements.kt"
    )

    fun combined(): String = files.joinToString("\n") { name ->
        val relative = "com/example/timeapk/ui/detail/$name"
        listOf(
            File("src/main/java/$relative"),
            File("app/src/main/java/$relative")
        ).firstOrNull(File::exists)?.readText(Charsets.UTF_8)
            ?: error("Missing detail source: $name")
    }
}
