package com.example.timeapk.data

import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupImportSizeTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun readsCompleteBackupWithinLimit() {
        val bytes = "[]".toByteArray()
        assertArrayEquals(bytes, readBackupImportBytes(ByteArrayInputStream(bytes)))
    }

    @Test
    fun acceptsExactLimitWithoutReadingPastEnd() {
        val bytes = ByteArray(MAX_BACKUP_IMPORT_BYTES)
        assertEquals(bytes.size, readBackupImportBytes(ByteArrayInputStream(bytes)).size)
    }

    @Test
    fun stopsStreamAtLimitInsteadOfReadingWholeFile() {
        val input = ByteArrayInputStream(ByteArray(MAX_BACKUP_IMPORT_BYTES + 8192))
        try {
            readBackupImportBytes(input)
            fail("Oversized input must fail")
        } catch (_: BackupInputTooLargeException) {
            assertEquals(8191, input.available())
        }
    }

    @Test
    fun directParserRejectsOversizedBytesBeforeParsing() {
        val bytes = ByteArray(MAX_BACKUP_IMPORT_BYTES + 1)
        assertEquals(BackupParseFailure.TOO_LARGE, parseEventsFromBackupBytesDetailed(bytes).failure)
        assertEquals(-1, parseEventsFromBackupBytes(bytes).errorCount)
    }

    @Test
    fun streamingJsonImport_roundTripsExportLargerThanEightMiB() {
        val note = "N".repeat(640)
        val events = (1..10_500).map { index ->
            Event(
                id = index,
                title = "Event $index",
                date = 1_700_000_000_000L + index * 86_400_000L,
                category = CATEGORY_OTHER,
                note = note
            )
        }
        val jsonBytes = events.toJsonString().toByteArray(Charsets.UTF_8)
        assertTrue("Expected > 8 MiB export payload, got ${jsonBytes.size}", jsonBytes.size > MAX_BACKUP_IMPORT_BYTES)

        val (result, staged) = parseBackupImportToStagingDir(
            ByteArrayInputStream(jsonBytes),
            File(temp.root, "stage")
        )

        assertNull(staged)
        assertNull(result.failure)
        assertEquals(BackupSource.JSON, result.source)
        assertEquals(0, result.parseErrorCount)
        assertEquals(10_500, result.events.size)
        assertEquals("Event 1", result.events.first().title)
        assertEquals("Event 10500", result.events.last().title)
    }

    @Test
    fun streamingJsonImport_handlesEscapesPartialErrorsEmptyAndMalformedTrailingText() {
        val mixed = """
            [
                {"title":"Quote \"[a,b]\"","date":1700000000000,"category":"other","note":"line1\\line2}"},
                {"title":123,"date":"bad"},
                {"title":"Second","date":1700086400000,"category":"birthday"}
            ]
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val (mixedResult, _) = parseBackupImport(ByteArrayInputStream(mixed))
        assertNull(mixedResult.failure)
        assertEquals(1, mixedResult.parseErrorCount)
        assertEquals(listOf("Quote \"[a,b]\"", "Second"), mixedResult.events.map { it.title })

        val (emptyResult, _) = parseBackupImport(ByteArrayInputStream(" \n [] ".toByteArray(Charsets.UTF_8)))
        assertEquals(BackupParseFailure.NO_EVENTS_FOUND, emptyResult.failure)

        val (trailingResult, _) = parseBackupImport(ByteArrayInputStream("""[{"title":"A","date":1700000000000,"category":"other"}] junk""".toByteArray(Charsets.UTF_8)))
        assertEquals(BackupParseFailure.UNSUPPORTED_FORMAT, trailingResult.failure)
    }

    @Test
    fun streamingJsonImport_rejectsSingleElementAboveBound() {
        val hugeNote = "x".repeat(1_100_000)
        val payload = """[{"title":"Huge","date":1700000000000,"category":"other","note":"$hugeNote"}]"""
            .toByteArray(Charsets.UTF_8)

        assertThrows(BackupInputTooLargeException::class.java) {
            parseBackupImport(ByteArrayInputStream(payload))
        }
    }
}
