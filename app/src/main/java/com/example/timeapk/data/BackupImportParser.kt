package com.example.timeapk.data

import java.nio.ByteBuffer
import java.io.ByteArrayOutputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.charset.CodingErrorAction
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

enum class BackupSource {
    JSON,
    LEGACY_REMEMBER_DAYS_MDB,
    ZIP
}

enum class BackupParseFailure {
    EMPTY_FILE,
    TOO_LARGE,
    UNSUPPORTED_FORMAT,
    NO_EVENTS_FOUND
}

// ponytail: bound in-memory byte array parsing; file/stream JSON arrays stream item-by-item up to MAX_STREAMING_JSON_IMPORT_BYTES.
const val MAX_BACKUP_IMPORT_BYTES = 8 * 1024 * 1024
internal const val MAX_STREAMING_JSON_IMPORT_BYTES = MAX_BACKUP_ARCHIVE_BYTES
private const val MAX_SINGLE_JSON_EVENT_CHARS = 1 * 1024 * 1024

class BackupInputTooLargeException(internal val archive: Boolean = false) : IOException("Backup exceeds its size limit")

fun readBackupImportBytes(input: InputStream): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = input.read(buffer, 0, minOf(buffer.size, MAX_BACKUP_IMPORT_BYTES - output.size() + 1))
        if (count < 0) return output.toByteArray()
        if (output.size() + count > MAX_BACKUP_IMPORT_BYTES) throw BackupInputTooLargeException()
        output.write(buffer, 0, count)
    }
}

data class BackupParseResult(
    val events: List<Event>,
    val source: BackupSource?,
    val recognizedCount: Int,
    val parseErrorCount: Int,
    val skippedDuplicateCount: Int,
    val failure: BackupParseFailure?,
    val categoryDrafts: Map<String, ImportedCategoryDraft> = emptyMap()
)

internal fun parseBackupImport(input: InputStream): Pair<BackupParseResult, BackupArchivePayload?> {
    val buffered = BufferedInputStream(input)
    if (isZipHeader(buffered)) return handleZipReadErrors { BackupArchiveCodec.read(buffered) }
    if (isJsonArrayHeader(buffered)) return parseEventsFromJsonStream(buffered) to null
    return parseEventsFromBackupBytesDetailed(readBackupImportBytes(buffered)) to null
}

internal fun parseBackupImportToStagingDir(
    input: InputStream,
    stagingDir: File
): Pair<BackupParseResult, StagedBackupArchivePayload?> {
    val buffered = BufferedInputStream(input)
    if (isZipHeader(buffered)) return handleZipReadErrors { BackupArchiveCodec.readToStagingDir(buffered, stagingDir) }
    if (isJsonArrayHeader(buffered)) return parseEventsFromJsonStream(buffered) to null
    return parseEventsFromBackupBytesDetailed(readBackupImportBytes(buffered)) to null
}

private fun isZipHeader(buffered: BufferedInputStream): Boolean {
    buffered.mark(4)
    val zip = buffered.read() == 'P'.code && buffered.read() == 'K'.code &&
        buffered.read() == 3 && buffered.read() == 4
    buffered.reset()
    return zip
}

private fun isJsonArrayHeader(buffered: BufferedInputStream): Boolean {
    val markLimit = 1024
    buffered.mark(markLimit)
    var consumed = 0
    var foundArray = false
    try {
        val first = buffered.read()
        consumed++
        if (first == 0xEF) {
            val second = buffered.read()
            val third = buffered.read()
            consumed += 2
            if (second != 0xBB || third != 0xBF) {
                buffered.reset()
                buffered.mark(markLimit)
                consumed = 0
            }
        } else if (first != -1) {
            buffered.reset()
            buffered.mark(markLimit)
            consumed = 0
        }
        while (consumed < markLimit) {
            val byte = buffered.read()
            consumed++
            if (byte == -1) break
            if (byte == '['.code) {
                foundArray = true
                break
            }
            if (byte != ' '.code && byte != '\t'.code && byte != '\n'.code && byte != '\r'.code) {
                break
            }
        }
    } finally {
        buffered.reset()
    }
    return foundArray
}

private class ByteLimitedInputStream(
    private val delegate: InputStream,
    private val maxBytes: Long
) : InputStream() {
    private var totalRead = 0L

    private fun account(bytes: Int): Int {
        if (bytes > 0) {
            totalRead += bytes
            if (totalRead > maxBytes) {
                throw BackupInputTooLargeException(archive = false)
            }
        }
        return bytes
    }

    override fun read(): Int {
        val value = delegate.read()
        if (value >= 0) account(1)
        return value
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int =
        account(delegate.read(b, off, len))
}

private fun invalidStreamingJson() = BackupParseResult(
    events = emptyList(),
    source = null,
    recognizedCount = 0,
    parseErrorCount = 0,
    skippedDuplicateCount = 0,
    failure = BackupParseFailure.UNSUPPORTED_FORMAT
)

private fun parseEventsFromJsonStream(input: InputStream): BackupParseResult {
    val limited = ByteLimitedInputStream(input, MAX_STREAMING_JSON_IMPORT_BYTES.toLong())
    val reader = limited.bufferedReader(Charsets.UTF_8)

    fun readNextNonWhitespace(firstChar: Int? = null): Int {
        var ch = firstChar ?: reader.read()
        while (ch != -1 && (ch == '\uFEFF'.code || ch.toChar().isWhitespace())) {
            ch = reader.read()
        }
        return ch
    }

    val opening = readNextNonWhitespace()
    if (opening != '['.code) return invalidStreamingJson()

    val events = mutableListOf<Event>()
    val drafts = linkedMapOf<String, ImportedCategoryDraft>()
    var errorCount = 0

    var next = readNextNonWhitespace()
    if (next == -1) return invalidStreamingJson()
    if (next != ']'.code) {
        val itemBuffer = StringBuilder(512)
        while (true) {
            itemBuffer.setLength(0)
            var depth = 0
            var inString = false
            var escaped = false
            var closedArray = false
            var finishedItem = false
            var cur = next

            while (cur != -1) {
                val ch = cur.toChar()
                if (!inString && depth == 0 && (ch == ',' || ch == ']')) {
                    closedArray = ch == ']'
                    finishedItem = true
                    break
                }
                if (itemBuffer.length >= MAX_SINGLE_JSON_EVENT_CHARS) {
                    throw BackupInputTooLargeException(archive = false)
                }
                itemBuffer.append(ch)
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '"') {
                        inString = false
                    }
                } else {
                    when (ch) {
                        '"' -> inString = true
                        '{', '[' -> depth++
                        '}', ']' -> {
                            depth--
                            if (depth < 0) return invalidStreamingJson()
                        }
                    }
                }
                cur = reader.read()
            }

            if (!finishedItem || inString || depth != 0) return invalidStreamingJson()
            val token = itemBuffer.toString().trim()
            if (token.isEmpty()) return invalidStreamingJson()

            try {
                val tokener = org.json.JSONTokener(token)
                val parsed = tokener.nextValue()
                if (parsed !is org.json.JSONObject || tokener.more()) {
                    errorCount++
                } else {
                    events.add(parseSingleEventJsonObject(parsed, archive = false, drafts = drafts))
                }
            } catch (_: Exception) {
                errorCount++
            }

            if (closedArray) break
            next = readNextNonWhitespace()
            if (next == -1) return invalidStreamingJson()
        }
    }

    if (readNextNonWhitespace() != -1) return invalidStreamingJson()

    val recognizedCount = events.size + errorCount
    return BackupParseResult(
        events = events,
        source = BackupSource.JSON,
        recognizedCount = recognizedCount,
        parseErrorCount = errorCount,
        skippedDuplicateCount = 0,
        failure = if (events.isEmpty()) BackupParseFailure.NO_EVENTS_FOUND else null,
        categoryDrafts = drafts
    )
}

private inline fun <T> handleZipReadErrors(block: () -> Pair<BackupParseResult, T>): Pair<BackupParseResult, T?> =
    try {
        block()
    } catch (large: BackupInputTooLargeException) {
        throw large
    } catch (_: IllegalArgumentException) {
        invalidZipBackup() to null
    } catch (_: org.json.JSONException) {
        invalidZipBackup() to null
    } catch (_: java.util.zip.ZipException) {
        invalidZipBackup() to null
    } catch (_: java.io.EOFException) {
        invalidZipBackup() to null
    }

private fun invalidZipBackup() = BackupParseResult(
    emptyList(), BackupSource.ZIP, 0, 0, 0, BackupParseFailure.UNSUPPORTED_FORMAT
)

data class ExistingDuplicateFilterResult(
    val importableEvents: List<Event>,
    val existingDuplicateCount: Int,
    val matchedEventIds: Map<Int, Int> = emptyMap()
)

fun parseEventsFromBackupBytes(bytes: ByteArray): ParseResult {
    val result = parseEventsFromBackupBytesDetailed(bytes)
    return if (result.failure == BackupParseFailure.TOO_LARGE ||
        result.failure == BackupParseFailure.EMPTY_FILE ||
        result.failure == BackupParseFailure.UNSUPPORTED_FORMAT
    ) {
        ParseResult(emptyList(), -1)
    } else {
        ParseResult(result.events, result.parseErrorCount)
    }
}

fun parseEventsFromBackupBytesDetailed(bytes: ByteArray): BackupParseResult {
    if (bytes.size > MAX_BACKUP_IMPORT_BYTES) {
        return BackupParseResult(emptyList(), null, 0, 0, 0, BackupParseFailure.TOO_LARGE)
    }
    if (bytes.isEmpty()) {
        return BackupParseResult(
            events = emptyList(),
            source = null,
            recognizedCount = 0,
            parseErrorCount = 0,
            skippedDuplicateCount = 0,
            failure = BackupParseFailure.EMPTY_FILE
        )
    }

    val jsonText = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
    val jsonResult = parseEventsFromJson(jsonText)
    if (jsonResult.errorCount >= 0) {
        val recognizedCount = jsonResult.events.size + jsonResult.errorCount
        return BackupParseResult(
            events = jsonResult.events,
            source = BackupSource.JSON,
            recognizedCount = recognizedCount,
            parseErrorCount = jsonResult.errorCount,
            skippedDuplicateCount = 0,
            failure = if (jsonResult.events.isEmpty()) BackupParseFailure.NO_EVENTS_FOUND else null,
            categoryDrafts = jsonResult.categoryDrafts
        )
    }

    val legacyResult = parseEventsFromLegacyRememberDaysRealmDetailed(bytes)
    return if (legacyResult == null) {
        BackupParseResult(
            events = emptyList(),
            source = null,
            recognizedCount = 0,
            parseErrorCount = 0,
            skippedDuplicateCount = 0,
            failure = BackupParseFailure.UNSUPPORTED_FORMAT
        )
    } else {
        BackupParseResult(
            events = legacyResult.events,
            source = BackupSource.LEGACY_REMEMBER_DAYS_MDB,
            recognizedCount = legacyResult.recognizedCount,
            parseErrorCount = 0,
            skippedDuplicateCount = (legacyResult.recognizedCount - legacyResult.events.size).coerceAtLeast(0),
            failure = if (legacyResult.events.isEmpty()) BackupParseFailure.NO_EVENTS_FOUND else null
        )
    }
}

fun filterExistingDuplicateEvents(
    events: List<Event>,
    existingEvents: List<Event>
): ExistingDuplicateFilterResult {
    val seen = existingEvents.mapTo(mutableSetOf()) { it.importDuplicateKey() }
    val importableEvents = mutableListOf<Event>()
    var duplicateCount = 0

    events.forEach { event ->
        if (seen.add(event.importDuplicateKey())) {
            importableEvents += event
        } else {
            duplicateCount += 1
        }
    }

    return ExistingDuplicateFilterResult(importableEvents, duplicateCount)
}

internal fun matchArchiveDuplicates(
    events: List<Event>,
    existingEvents: List<Event>,
    sameImage: (source: Event, existing: Event) -> Boolean
): ExistingDuplicateFilterResult {
    val existingByKey = existingEvents.groupBy { it.createdAt to it.importDuplicateKey() }
    val matched = linkedMapOf<Int, Int>()
    val usedIds = mutableSetOf<Int>()
    val importable = events.filter { source ->
        val existing = existingByKey[source.createdAt to source.importDuplicateKey()]
            ?.firstOrNull { it.id !in usedIds && sameImage(source, it) }
        if (existing == null) true else {
            usedIds += existing.id
            matched[source.id] = existing.id
            false
        }
    }
    return ExistingDuplicateFilterResult(importable, matched.size, matched)
}

private data class LegacyEncodedString(
    val offset: Int,
    val value: String,
    val nextOffset: Int
)

private data class LegacyDayRecord(
    val sourceOffset: Int,
    val oid: String,
    val title: String,
    val targetIso: String,
    val createIso: String,
    val modifyIso: String,
    val reminderTime: String?,
    val remark: String
)

private data class LegacyParseResult(
    val events: List<Event>,
    val recognizedCount: Int
)

private data class ImportDuplicateKey(
    val title: String,
    val date: Long,
    val category: String,
    val note: String,
    val colorHex: String?,
    val repeatType: String,
    val remindLeadDays: List<Int>,
    val reminderTimeMinutesOfDay: Int,
    val remindEnabled: Boolean,
    val syncToScheduleEnabled: Boolean,
    val isLunar: Boolean,
    val isArchived: Boolean
)

private val legacyIsoRegex =
    Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$""")
private val legacyHex32Regex = Regex("""^[0-9a-f]{32}$""")
private val legacyReminderTimeRegex = Regex("""^\d{1,2}:\d{2}$""")
private val legacyNumberListRegex = Regex("""^\d+(,\d+)+$""")

private fun parseEventsFromLegacyRememberDaysRealmDetailed(bytes: ByteArray): LegacyParseResult? {
    if (!bytes.containsAscii("DayDTO") || !bytes.containsAscii("target_time")) {
        return null
    }

    val encodedStrings = extractLegacyEncodedStrings(bytes)
    if (encodedStrings.isEmpty()) {
        return LegacyParseResult(emptyList(), 0)
    }

    val records = encodedStrings
        .filter { legacyIsoRegex.matches(it.value) }
        .mapNotNull { targetString ->
            parseLegacyDayRecord(bytes, encodedStrings, targetString)
        }

    if (records.isEmpty()) {
        return LegacyParseResult(emptyList(), 0)
    }

    val events = records
        .groupBy { it.oid }
        .values
        .mapNotNull { candidates ->
            candidates.maxWithOrNull(
                compareBy<LegacyDayRecord> { it.modifyIso }
                    .thenBy { it.sourceOffset }
            )
        }
        .sortedBy { it.sourceOffset }
        .mapNotNull { it.toEvent() }

    return LegacyParseResult(events, records.size)
}

private fun parseLegacyDayRecord(
    bytes: ByteArray,
    encodedStrings: List<LegacyEncodedString>,
    targetString: LegacyEncodedString
): LegacyDayRecord? {
    val createString = nextLegacyString(bytes, targetString.nextOffset) ?: return null
    if (!legacyIsoRegex.matches(createString.value)) return null

    val modifyString = nextLegacyString(bytes, createString.nextOffset) ?: return null
    if (!legacyIsoRegex.matches(modifyString.value)) return null

    val firstIdentityOrTitle = nextLegacyString(bytes, modifyString.nextOffset, maxSkipBytes = 96) ?: return null
    val titleString: LegacyEncodedString
    val oidString: LegacyEncodedString

    if (legacyHex32Regex.matches(firstIdentityOrTitle.value)) {
        titleString = nextLegacyString(bytes, firstIdentityOrTitle.nextOffset, maxSkipBytes = 32) ?: return null
        oidString = nextLegacyString(bytes, titleString.nextOffset, maxSkipBytes = 32) ?: return null
    } else {
        titleString = firstIdentityOrTitle
        oidString = nextLegacyString(bytes, titleString.nextOffset, maxSkipBytes = 32) ?: return null
    }

    val title = titleString.value.trim()
    if (title.isBlank() || !legacyHex32Regex.matches(oidString.value)) return null

    val previousStrings = encodedStrings
        .asSequence()
        .filter { it.offset < targetString.offset && targetString.offset - it.offset <= 360 }
        .sortedBy { it.offset }
        .toList()
    val reminderTimeString = previousStrings.lastOrNull {
        legacyReminderTimeRegex.matches(it.value)
    }
    val remark = previousStrings
        .asSequence()
        .filter { reminderTimeString == null || it.offset > reminderTimeString.offset }
        .map { it.value.trim() }
        .filter { it.isPossibleLegacyRemark() }
        .lastOrNull()
        .orEmpty()

    return LegacyDayRecord(
        sourceOffset = targetString.offset,
        oid = oidString.value,
        title = title,
        targetIso = targetString.value,
        createIso = createString.value,
        modifyIso = modifyString.value,
        reminderTime = reminderTimeString?.value,
        remark = remark
    )
}

private fun LegacyDayRecord.toEvent(): Event? {
    val targetDateMillis = runCatching {
        val localDate = Instant.parse(targetIso)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }.getOrNull() ?: return null

    val createdAtMillis = runCatching {
        Instant.parse(createIso).toEpochMilli()
    }.getOrDefault(System.currentTimeMillis())

    val birthday = title.isLegacyBirthdayTitle()
    val category = when {
        birthday -> CATEGORY_BIRTHDAY
        title.isLegacyAnniversaryTitle() -> CATEGORY_ANNIVERSARY
        else -> CATEGORY_OTHER
    }

    return Event(
        id = 0,
        title = title,
        date = targetDateMillis,
        category = category,
        note = remark,
        colorHex = null,
        repeatType = if (birthday) REPEAT_YEARLY else REPEAT_NONE,
        remindDaysBefore = 0,
        reminderTimeMinutesOfDay = parseLegacyReminderMinutes(reminderTime) ?: 480,
        remindEnabled = false,
        syncToScheduleEnabled = false,
        scheduleEventId = null,
        targetCalendarId = null,
        lastScheduleSyncAt = null,
        lastScheduleSyncError = null,
        createdAt = createdAtMillis,
        isLunar = false
    )
}

private fun extractLegacyEncodedStrings(bytes: ByteArray): List<LegacyEncodedString> {
    val result = mutableListOf<LegacyEncodedString>()
    var offset = 0
    while (offset <= bytes.size - 5) {
        val encoded = parseLegacyStringAt(bytes, offset)
        if (encoded != null) {
            result += encoded
        }
        offset += 1
    }
    return result.distinctBy { it.offset }
}

private fun nextLegacyString(
    bytes: ByteArray,
    startOffset: Int,
    maxSkipBytes: Int = 64
): LegacyEncodedString? {
    val lastOffset = minOf(bytes.size - 5, startOffset + maxSkipBytes)
    var offset = startOffset.coerceAtLeast(0)
    while (offset <= lastOffset) {
        parseLegacyStringAt(bytes, offset)?.let { return it }
        offset += 1
    }
    return null
}

private fun parseLegacyStringAt(bytes: ByteArray, offset: Int): LegacyEncodedString? {
    if (offset < 0 || offset + 5 > bytes.size) return null
    val length = bytes.readIntLe(offset)
    if (length !in 1..512) return null

    val contentStart = offset + 4
    val contentEnd = contentStart + length
    val nextOffset = offset + 4 + alignToFour(length + 1)
    if (contentEnd >= bytes.size || nextOffset > bytes.size) return null

    for (i in contentEnd until nextOffset) {
        if (bytes[i].toInt() != 0) return null
    }

    val value = decodeUtf8Strict(bytes, contentStart, length) ?: return null
    if (!value.isLikelyLegacyString()) return null
    return LegacyEncodedString(offset, value, nextOffset)
}

private fun decodeUtf8Strict(bytes: ByteArray, offset: Int, length: Int): String? {
    return try {
        Charsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, offset, length))
            .toString()
    } catch (_: Exception) {
        null
    }
}

private fun String.isLikelyLegacyString(): Boolean {
    if (isBlank()) return false
    if (indexOf('\u0000') >= 0 || indexOf('\uFFFD') >= 0) return false
    return none { it.isISOControl() }
}

private fun String.isPossibleLegacyRemark(): Boolean {
    if (isBlank()) return false
    if (legacyIsoRegex.matches(this)) return false
    if (legacyHex32Regex.matches(this)) return false
    if (legacyReminderTimeRegex.matches(this)) return false
    if (legacyNumberListRegex.matches(this)) return false
    if (this in legacySchemaNames) return false

    val hasNonAscii = any { it.code > 0x7f }
    val hasWhitespace = any { it.isWhitespace() }
    return hasNonAscii || hasWhitespace || length >= 8
}

private fun String.isLegacyBirthdayTitle(): Boolean {
    return contains("生日") || contains("出生") || contains("破壳")
}

private fun String.isLegacyAnniversaryTitle(): Boolean {
    return contains("纪念") ||
        contains("周年") ||
        contains("结婚") ||
        contains("领证") ||
        contains("同居") ||
        contains("恋爱") ||
        contains("相识")
}

private fun parseLegacyReminderMinutes(value: String?): Int? {
    if (value.isNullOrBlank()) return null
    val parts = value.split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return sanitizeReminderTimeMinutesOfDay(hour * 60 + minute)
}

private fun Event.importDuplicateKey(): ImportDuplicateKey {
    return ImportDuplicateKey(
        title = title.trim(),
        date = date,
        category = category,
        note = note.trim(),
        colorHex = colorHex?.trim()?.uppercase(),
        repeatType = repeatType,
        remindLeadDays = resolvedRemindLeadDays(),
        reminderTimeMinutesOfDay = reminderTimeMinutesOfDay,
        remindEnabled = remindEnabled,
        syncToScheduleEnabled = syncToScheduleEnabled,
        isLunar = isLunar,
        isArchived = isArchived
    )
}

private fun ByteArray.containsAscii(value: String): Boolean {
    val needle = value.toByteArray(Charsets.US_ASCII)
    if (needle.isEmpty() || needle.size > size) return false
    outer@ for (offset in 0..size - needle.size) {
        for (i in needle.indices) {
            if (this[offset + i] != needle[i]) continue@outer
        }
        return true
    }
    return false
}

private fun ByteArray.readIntLe(offset: Int): Int {
    return (this[offset].toInt() and 0xff) or
        ((this[offset + 1].toInt() and 0xff) shl 8) or
        ((this[offset + 2].toInt() and 0xff) shl 16) or
        ((this[offset + 3].toInt() and 0xff) shl 24)
}

private fun alignToFour(value: Int): Int = ((value + 3) / 4) * 4

private val legacySchemaNames = setOf(
    "DayDTO",
    "preview_style",
    "background_setting",
    "cover_setting",
    "left_day_format",
    "background_url",
    "weight",
    "hide_desktop",
    "recycle_end_date",
    "recycle_end_num",
    "cover_url",
    "reminder_special",
    "reminder_end_time",
    "reminder_time",
    "reminder_mode",
    "advanced_days",
    "isremind",
    "istop",
    "show_notification",
    "sync",
    "recycle_num",
    "recycle",
    "isarchived",
    "remark",
    "color_custom",
    "color_type",
    "isdelete",
    "modify_num",
    "end_time",
    "islunar",
    "target_time",
    "create_time",
    "modify_time",
    "uid",
    "title",
    "id",
    "oid"
)
