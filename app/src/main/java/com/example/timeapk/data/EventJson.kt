package com.example.timeapk.data

import com.example.timeapk.ui.utils.eventDateToLocalDate
import com.example.timeapk.ui.utils.nextOccurrenceDate
import org.json.JSONArray
import org.json.JSONObject

fun List<Event>.toJsonString(categories: List<Category> = emptyList()): String {
    val categoriesById = categories.associateBy { it.id }
    val arr = JSONArray()
    for (e in this) {
        val customCategory = categoriesById[e.category]
        arr.put(
            JSONObject().apply {
                put("id", e.id)
                put("title", e.title)
                put("date", e.date)
                put("category", e.category)
                if (customCategory != null) {
                    // 自定义分类随事件导出名称与颜色，导入时按名称合并。
                    put("categoryName", customCategory.name)
                    put("categoryColorHex", customCategory.colorHex ?: JSONObject.NULL)
                }
                put("note", e.note)
                put("colorHex", e.colorHex ?: JSONObject.NULL)
                put("repeatType", e.repeatType)
                put("remindDaysBefore", e.remindDaysBefore)
                put("remindLeadDays", e.remindLeadDays ?: JSONObject.NULL)
                put("reminderTimeMinutesOfDay", e.reminderTimeMinutesOfDay)
                put("remindEnabled", e.remindEnabled)
                put("syncToScheduleEnabled", e.syncToScheduleEnabled)
                put("createdAt", e.createdAt)
                put("isLunar", e.isLunar)
                put("isArchived", e.isArchived)
            }
        )
    }
    return arr.toString()
}

/** 备份中声明的自定义分类：原 id → 名称与颜色。 */
data class ImportedCategoryDraft(val name: String, val colorHex: String?)

data class ParseResult(
    val events: List<Event>,
    val errorCount: Int,
    val categoryDrafts: Map<String, ImportedCategoryDraft> = emptyMap()
)

private const val MIN_EVENT_DATE_MILLIS = -2208988800000L
private val VALID_CATEGORIES = setOf(CATEGORY_BIRTHDAY, CATEGORY_ANNIVERSARY, CATEGORY_OTHER)

fun parseEventsFromJson(json: String): ParseResult = parseEventsJson(json, archive = false)

internal fun parseEventsJson(json: String, archive: Boolean): ParseResult {
    val list = mutableListOf<Event>()
    val drafts = linkedMapOf<String, ImportedCategoryDraft>()
    var errorCount = 0
    try {
        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                val repeatType = normalizeRepeatType(o.optionalString("repeatType", REPEAT_NONE))
                val title = if (archive) {
                    (o.get("title") as? String)?.takeIf(String::isNotBlank) ?: error("Empty title in backup")
                } else o.requiredString("title")
                val date = o.requiredLong("date").also {
                    require(it >= MIN_EVENT_DATE_MILLIS) { "Date before 1900" }
                }
                val category = o.requiredString("category")
                if (category !in VALID_CATEGORIES) {
                    require(isCustomCategoryId(category)) { "Unknown category" }
                    val name = normalizeCategoryName(o.requiredString("categoryName"))
                    require(name.isNotEmpty()) { "Empty category name" }
                    drafts.putIfAbsent(category, ImportedCategoryDraft(name, o.optionalNullableString("categoryColorHex")))
                }
                list.add(
                    Event(
                        id = if (archive) o.getInt("id").also { require(it > 0) } else 0,
                        title = title,
                        date = date,
                        category = category,
                        note = o.optionalString("note", ""),
                        colorHex = o.optionalNullableString("colorHex"),
                        repeatType = repeatType,
                        remindDaysBefore = sanitizeRemindDaysBefore(o.optionalInt("remindDaysBefore", 0)),
                        remindLeadDays = o.optionalNullableString("remindLeadDays"),
                        reminderTimeMinutesOfDay = sanitizeReminderTimeMinutesOfDay(o.optionalInt("reminderTimeMinutesOfDay", 480)),
                        remindEnabled = o.optionalBoolean("remindEnabled", false),
                        syncToScheduleEnabled = o.optionalBoolean("syncToScheduleEnabled", false),
                        scheduleEventId = null,
                        targetCalendarId = null,
                        lastScheduleSyncAt = null,
                        lastScheduleSyncError = null,
                        createdAt = o.optionalLong("createdAt", System.currentTimeMillis()),
                        isLunar = o.optionalBoolean("isLunar", false),
                        isArchived = repeatType == REPEAT_NONE && o.optionalBoolean("isArchived", false),
                        imagePath = if (archive) o.optionalNullableString("imagePath") else null
                    ).sanitizedReminderConfig()
                )
            } catch (_: Exception) {
                errorCount++
            }
        }
    } catch (_: Exception) {
        return ParseResult(emptyList(), -1)
    }
    return ParseResult(list, errorCount, drafts)
}

data class ImportCategoryResolution(
    val events: List<Event>,
    val newCategories: List<Category>
)

/**
 * 把备份里的自定义分类合并到本机：同名（忽略大小写）复用已有分类，否则新建。
 * 无对应声明的未知分类回落为“其他”。
 */
fun resolveImportedCategories(
    events: List<Event>,
    drafts: Map<String, ImportedCategoryDraft>,
    existing: List<Category>,
    newId: () -> String = ::newCustomCategoryId,
    nowMillis: Long = System.currentTimeMillis()
): ImportCategoryResolution {
    val existingIds = existing.mapTo(mutableSetOf()) { it.id }
    val byName = existing.associateBy { it.name.lowercase() }.toMutableMap()
    var nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
    val created = mutableListOf<Category>()
    val idMap = mutableMapOf<String, String>()
    drafts.forEach { (sourceId, draft) ->
        val match = byName[draft.name.lowercase()]
        val targetId = when {
            match != null -> match.id
            else -> {
                val category = Category(
                    id = newId(),
                    name = draft.name,
                    colorHex = draft.colorHex,
                    sortOrder = nextOrder++,
                    createdAt = nowMillis
                )
                created += category
                byName[draft.name.lowercase()] = category
                category.id
            }
        }
        idMap[sourceId] = targetId
    }
    val knownIds = existingIds + created.map { it.id }
    val remapped = events.map { event ->
        val mapped = idMap[event.category] ?: event.category
        val resolved = resolveCategoryId(mapped, knownIds)
        if (resolved == event.category) event else event.copy(category = resolved)
    }
    return ImportCategoryResolution(remapped, created)
}

private fun JSONObject.requiredString(name: String): String =
    (get(name) as? String)?.trim()?.takeIf { it.isNotEmpty() }
        ?: throw IllegalArgumentException("Expected non-empty string for $name")

private fun JSONObject.requiredLong(name: String): Long =
    (get(name) as? Number)?.toLong()
        ?: throw IllegalArgumentException("Expected number for $name")

private fun JSONObject.optionalString(name: String, defaultValue: String): String {
    if (!has(name) || isNull(name)) return defaultValue
    return get(name) as? String ?: throw IllegalArgumentException("Expected string for $name")
}

private fun JSONObject.optionalNullableString(name: String): String? {
    if (!has(name) || isNull(name)) return null
    return get(name) as? String ?: throw IllegalArgumentException("Expected string for $name")
}

private fun JSONObject.optionalLong(name: String, defaultValue: Long): Long {
    if (!has(name) || isNull(name)) return defaultValue
    return (get(name) as? Number)?.toLong() ?: throw IllegalArgumentException("Expected number for $name")
}

private fun JSONObject.optionalInt(name: String, defaultValue: Int): Int {
    if (!has(name) || isNull(name)) return defaultValue
    return (get(name) as? Number)?.toInt() ?: throw IllegalArgumentException("Expected number for $name")
}

private fun JSONObject.optionalBoolean(name: String, defaultValue: Boolean): Boolean {
    if (!has(name) || isNull(name)) return defaultValue
    return get(name) as? Boolean ?: throw IllegalArgumentException("Expected boolean for $name")
}

private fun normalizeRepeatType(value: String): String {
    return when (value) {
        REPEAT_NONE,
        REPEAT_DAILY,
        REPEAT_WEEKLY,
        REPEAT_MONTHLY,
        REPEAT_HALF_YEARLY,
        REPEAT_YEARLY -> value

        else -> REPEAT_NONE
    }
}

private fun escapeCsvField(s: String): String {
    return if (s.contains(',') || s.contains('"') || s.contains('\n') || s.contains('\r')) {
        "\"" + s.replace("\"", "\"\"") + "\""
    } else {
        s
    }
}

fun List<Event>.toCsvString(): String {
    val header = "title,date,category,note,colorHex,repeatType,remindDaysBefore,reminderTimeMinutesOfDay,remindEnabled,syncToScheduleEnabled,createdAt,isLunar,isArchived,remindLeadDays"
    val lines = mutableListOf(header)
    for (e in this) {
        lines.add(
            listOf(
                escapeCsvField(e.title),
                e.date.toString(),
                escapeCsvField(e.category),
                escapeCsvField(e.note),
                e.colorHex ?: "",
                e.repeatType,
                e.remindDaysBefore.toString(),
                e.reminderTimeMinutesOfDay.toString(),
                e.remindEnabled.toString(),
                e.syncToScheduleEnabled.toString(),
                e.createdAt.toString(),
                e.isLunar.toString(),
                e.isArchived.toString(),
                escapeCsvField(e.remindLeadDays.orEmpty())
            ).joinToString(",")
        )
    }
    return lines.joinToString("\n")
}

fun List<Event>.toPlainTextListString(daysLeftLabel: String, daysPastLabel: String, daysUnit: String): String {
    val today = java.time.LocalDate.now()
    return this.sortedBy { it.date }.map { e ->
        val targetDate = eventDateToLocalDate(e.date)
        val hasStarted = !targetDate.isAfter(today)
        val nextTargetDate = when {
            e.repeatType != REPEAT_NONE && hasStarted -> nextOccurrenceDate(targetDate, today, e.repeatType, e.isLunar)
            else -> targetDate
        }

        val days = java.time.temporal.ChronoUnit.DAYS.between(today, nextTargetDate).toInt()
        val (label, count) = when {
            days > 0 -> daysLeftLabel to days
            days < 0 -> daysPastLabel to -days
            else -> "" to 0
        }
        if (count == 0) "${e.title}: $daysLeftLabel 0 $daysUnit" else "${e.title}: $label $count $daysUnit"
    }.joinToString("\n")
}
