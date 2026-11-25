package com.example.migration.mstodo

import com.example.data.local.PaymentCycle
import com.example.data.local.PropertyType
import com.example.data.local.UnitPersonRole
import org.json.JSONArray
import org.json.JSONObject

data class MsGraphUser(
    val id: String,
    val displayName: String,
    val email: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("displayName", displayName)
        put("email", email)
    }

    companion object {
        fun fromJson(obj: JSONObject): MsGraphUser = MsGraphUser(
            id = obj.optString("id", ""),
            displayName = obj.optString("displayName", ""),
            email = obj.optString("mail", "").ifBlank {
                obj.optString("userPrincipalName", obj.optString("email", ""))
            }
        )
    }
}

data class MsTodoList(
    val id: String,
    val displayName: String,
    val wellknownListName: String = "",
    val isOwner: Boolean = true,
    val isShared: Boolean = false,
    val rawExtraJson: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("displayName", displayName)
        put("wellknownListName", wellknownListName)
        put("isOwner", isOwner)
        put("isShared", isShared)
        if (rawExtraJson.isNotBlank()) put("rawExtraJson", rawExtraJson)
    }

    companion object {
        private val KNOWN_KEYS = setOf("id", "displayName", "wellknownListName", "isOwner", "isShared", "rawExtraJson")

        fun fromJson(obj: JSONObject): MsTodoList = MsTodoList(
            id = obj.optString("id", ""),
            displayName = obj.optString("displayName", ""),
            wellknownListName = obj.optString("wellknownListName", ""),
            isOwner = obj.optBoolean("isOwner", true),
            isShared = obj.optBoolean("isShared", false),
            rawExtraJson = extractRawExtraJson(obj, KNOWN_KEYS)
        )
    }
}

data class MsLinkedResource(
    val id: String,
    val webUrl: String,
    val applicationName: String = "",
    val displayName: String = "",
    val rawExtraJson: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("webUrl", webUrl)
        put("applicationName", applicationName)
        put("displayName", displayName)
        if (rawExtraJson.isNotBlank()) put("rawExtraJson", rawExtraJson)
    }

    companion object {
        private val KNOWN_KEYS = setOf("id", "webUrl", "applicationName", "displayName", "rawExtraJson")

        fun fromJson(obj: JSONObject): MsLinkedResource = MsLinkedResource(
            id = obj.optString("id", ""),
            webUrl = obj.optString("webUrl", ""),
            applicationName = obj.optString("applicationName", ""),
            displayName = obj.optString("displayName", ""),
            rawExtraJson = extractRawExtraJson(obj, KNOWN_KEYS)
        )
    }
}

data class MsTaskAttachment(
    val id: String,
    val name: String,
    val contentType: String = "application/octet-stream",
    val size: Long = 0L,
    val odataType: String = "",
    val contentBytesBase64: String = "",
    val sourceUrl: String = "",
    val providerType: String = "",
    val thumbnailUrl: String = "",
    val previewUrl: String = "",
    val isFolder: Boolean = false,
    val permission: String = "",
    val lastModifiedDateTimeIso: String = "",
    val rawExtraJson: String = ""
) {
    val isReferenceAttachment: Boolean
        get() = odataType.contains("referenceAttachment", ignoreCase = true) ||
            (contentBytesBase64.isBlank() && sourceUrl.isNotBlank())

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("contentType", contentType)
        put("size", size)
        put("odataType", odataType)
        val persistedBase64 = if (id.isNotBlank() && contentBytesBase64.length > MAX_INLINE_BASE64_CHARS) {
            ""
        } else {
            contentBytesBase64
        }
        put("contentBytesBase64", persistedBase64)
        put("sourceUrl", sourceUrl)
        if (providerType.isNotBlank()) put("providerType", providerType)
        if (thumbnailUrl.isNotBlank()) put("thumbnailUrl", thumbnailUrl)
        if (previewUrl.isNotBlank()) put("previewUrl", previewUrl)
        if (isFolder) put("isFolder", true)
        if (permission.isNotBlank()) put("permission", permission)
        if (lastModifiedDateTimeIso.isNotBlank()) put("lastModifiedDateTimeIso", lastModifiedDateTimeIso)
        if (rawExtraJson.isNotBlank()) put("rawExtraJson", rawExtraJson)
    }

    companion object {
        internal const val MAX_INLINE_BASE64_CHARS = 32_768
        private val KNOWN_KEYS = setOf(
            "id", "name", "contentType", "size", "@odata.type", "odataType",
            "contentBytes", "contentBytesBase64", "sourceUrl", "webUrl",
            "providerType", "thumbnailUrl", "previewUrl", "isFolder",
            "permission", "lastModifiedDateTime", "lastModifiedDateTimeIso", "rawExtraJson"
        )

        fun fromJson(obj: JSONObject): MsTaskAttachment {
            val id = obj.optString("id", "")
            val rawBase64 = obj.optString("contentBytes", obj.optString("contentBytesBase64", ""))
            val safeBase64 = if (id.isNotBlank() && rawBase64.length > MAX_INLINE_BASE64_CHARS) {
                ""
            } else {
                rawBase64
            }
            val resolvedSourceUrl = obj.optString("sourceUrl", "")
                .ifBlank { obj.optString("webUrl", "") }
                .ifBlank { obj.optString("previewUrl", "") }
            return MsTaskAttachment(
                id = id,
                name = obj.optString("name", "attachment"),
                contentType = obj.optString("contentType", "application/octet-stream"),
                size = obj.optLong("size", 0L),
                odataType = obj.optString("@odata.type", obj.optString("odataType", "")),
                contentBytesBase64 = safeBase64,
                sourceUrl = resolvedSourceUrl,
                providerType = obj.optString("providerType", ""),
                thumbnailUrl = obj.optString("thumbnailUrl", ""),
                previewUrl = obj.optString("previewUrl", ""),
                isFolder = obj.optBoolean("isFolder", false),
                permission = obj.optString("permission", ""),
                lastModifiedDateTimeIso = obj.optString(
                    "lastModifiedDateTime",
                    obj.optString("lastModifiedDateTimeIso", "")
                ),
                rawExtraJson = extractRawExtraJson(obj, KNOWN_KEYS)
            )
        }
    }
}

data class MsTodoTask(
    val id: String,
    val listId: String,
    val title: String,
    val bodyContent: String = "",
    val status: String = "notStarted",
    val importance: String = "normal",
    val dueDateIso: String = "",
    val reminderDateTimeIso: String = "",
    val recurrencePatternType: String = "",
    val recurrenceInterval: Int = 1,
    val recurrenceDayOfMonth: Int? = null,
    val recurrenceMonth: Int? = null,
    val createdDateTimeIso: String = "",
    val lastModifiedDateTimeIso: String = "",
    val hasAttachments: Boolean = false,
    val linkedResources: List<MsLinkedResource> = emptyList(),
    val attachments: List<MsTaskAttachment> = emptyList(),
    // Phase 2 lossless Graph task metadata (completedDateTime kept strictly separate from dueDateTime)
    val completedDateTimeIso: String = "",
    val completedDateTimeZone: String = "",
    val dueDateTimeZone: String = "",
    val reminderDateTimeZone: String = "",
    val startDateTimeIso: String = "",
    val startDateTimeZone: String = "",
    val bodyContentType: String = "text",
    val isReminderOn: Boolean = false,
    val recurrenceDaysOfWeek: List<String> = emptyList(),
    val recurrenceFirstDayOfWeek: String = "",
    val recurrenceIndex: String = "",
    val recurrenceRangeType: String = "",
    val recurrenceStartDate: String = "",
    val recurrenceEndDate: String = "",
    val recurrenceNumberOfOccurrences: Int? = null,
    val recurrenceTimeZone: String = "",
    val categories: List<String> = emptyList(),
    val rawExtraJson: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("listId", listId)
        put("title", title)
        put("bodyContent", bodyContent)
        put("bodyContentType", bodyContentType)
        put("status", status)
        put("importance", importance)
        put("isReminderOn", isReminderOn)
        put("dueDateIso", dueDateIso)
        put("dueDateTimeZone", dueDateTimeZone)
        put("completedDateTimeIso", completedDateTimeIso)
        put("completedDateTimeZone", completedDateTimeZone)
        put("reminderDateTimeIso", reminderDateTimeIso)
        put("reminderDateTimeZone", reminderDateTimeZone)
        put("startDateTimeIso", startDateTimeIso)
        put("startDateTimeZone", startDateTimeZone)
        put("recurrencePatternType", recurrencePatternType)
        put("recurrenceInterval", recurrenceInterval)
        put("recurrenceDayOfMonth", recurrenceDayOfMonth ?: JSONObject.NULL)
        put("recurrenceMonth", recurrenceMonth ?: JSONObject.NULL)
        put("recurrenceDaysOfWeek", JSONArray(recurrenceDaysOfWeek))
        put("recurrenceFirstDayOfWeek", recurrenceFirstDayOfWeek)
        put("recurrenceIndex", recurrenceIndex)
        put("recurrenceRangeType", recurrenceRangeType)
        put("recurrenceStartDate", recurrenceStartDate)
        put("recurrenceEndDate", recurrenceEndDate)
        put("recurrenceNumberOfOccurrences", recurrenceNumberOfOccurrences ?: JSONObject.NULL)
        put("recurrenceTimeZone", recurrenceTimeZone)
        put("categories", JSONArray(categories))
        put("createdDateTimeIso", createdDateTimeIso)
        put("lastModifiedDateTimeIso", lastModifiedDateTimeIso)
        put("hasAttachments", hasAttachments)
        put("linkedResources", JSONArray().apply { linkedResources.forEach { put(it.toJson()) } })
        put("attachments", JSONArray().apply { attachments.forEach { put(it.toJson()) } })
        if (rawExtraJson.isNotBlank()) put("rawExtraJson", rawExtraJson)
    }

    companion object {
        private val KNOWN_KEYS = setOf(
            "id", "listId", "title", "body", "bodyContent", "bodyContentType",
            "status", "importance", "isReminderOn",
            "dueDateTime", "dueDateIso", "dueDateTimeZone",
            "completedDateTime", "completedDateTimeIso", "completedDateTimeZone",
            "reminderDateTime", "reminderDateTimeIso", "reminderDateTimeZone",
            "startDateTime", "startDateTimeIso", "startDateTimeZone",
            "recurrence", "recurrencePatternType", "recurrenceInterval",
            "recurrenceDayOfMonth", "recurrenceMonth", "recurrenceDaysOfWeek",
            "recurrenceFirstDayOfWeek", "recurrenceIndex",
            "recurrenceRangeType", "recurrenceStartDate", "recurrenceEndDate",
            "recurrenceNumberOfOccurrences", "recurrenceTimeZone",
            "categories", "createdDateTime", "createdDateTimeIso",
            "lastModifiedDateTime", "lastModifiedDateTimeIso",
            "hasAttachments", "linkedResources", "attachments", "rawExtraJson"
        )

        fun fromGraphJson(listId: String, obj: JSONObject): MsTodoTask {
            val bodyObj = obj.optJSONObject("body")
            val bodyContent = bodyObj?.optString("content", "")
                ?: obj.optString("bodyContent", "")
            val bodyContentType = bodyObj?.optString("contentType", "text")
                ?: obj.optString("bodyContentType", "text")

            val dueObj = obj.optJSONObject("dueDateTime")
            val dueIso = dueObj?.optString("dateTime", "")
                ?: obj.optString("dueDateIso", "")
            val dueTz = dueObj?.optString("timeZone", "")
                ?: obj.optString("dueDateTimeZone", "")

            val completedObj = obj.optJSONObject("completedDateTime")
            val completedIso = completedObj?.optString("dateTime", "")
                ?: obj.optString("completedDateTimeIso", "")
            val completedTz = completedObj?.optString("timeZone", "")
                ?: obj.optString("completedDateTimeZone", "")

            val remObj = obj.optJSONObject("reminderDateTime")
            val remIso = remObj?.optString("dateTime", "")
                ?: obj.optString("reminderDateTimeIso", "")
            val remTz = remObj?.optString("timeZone", "")
                ?: obj.optString("reminderDateTimeZone", "")

            val startObj = obj.optJSONObject("startDateTime")
            val startIso = startObj?.optString("dateTime", "")
                ?: obj.optString("startDateTimeIso", "")
            val startTz = startObj?.optString("timeZone", "")
                ?: obj.optString("startDateTimeZone", "")

            val recObj = obj.optJSONObject("recurrence")
            val patObj = recObj?.optJSONObject("pattern")
            val patType = patObj?.optString("type", "")
                ?: obj.optString("recurrencePatternType", "")
            val patInterval = patObj?.optInt("interval", 1)
                ?: obj.optInt("recurrenceInterval", 1)
            val patDay = if (patObj != null && patObj.has("dayOfMonth") && !patObj.isNull("dayOfMonth")) {
                patObj.optInt("dayOfMonth")
            } else if (obj.has("recurrenceDayOfMonth") && !obj.isNull("recurrenceDayOfMonth")) {
                obj.optInt("recurrenceDayOfMonth")
            } else null
            val patMonth = if (patObj != null && patObj.has("month") && !patObj.isNull("month")) {
                patObj.optInt("month")
            } else if (obj.has("recurrenceMonth") && !obj.isNull("recurrenceMonth")) {
                obj.optInt("recurrenceMonth")
            } else null
            val daysOfWeekArr = patObj?.optJSONArray("daysOfWeek") ?: obj.optJSONArray("recurrenceDaysOfWeek")
            val daysOfWeek = parseStringArray(daysOfWeekArr)
            val firstDayOfWeek = patObj?.optString("firstDayOfWeek", "")
                ?: obj.optString("recurrenceFirstDayOfWeek", "")
            val patIndex = patObj?.optString("index", "")
                ?: obj.optString("recurrenceIndex", "")

            val rangeObj = recObj?.optJSONObject("range")
            val rangeType = rangeObj?.optString("type", "")
                ?: obj.optString("recurrenceRangeType", "")
            val rangeStart = rangeObj?.optString("startDate", "")
                ?: obj.optString("recurrenceStartDate", "")
            val rangeEnd = rangeObj?.optString("endDate", "")
                ?: obj.optString("recurrenceEndDate", "")
            val rangeOccurrences = if (rangeObj != null && rangeObj.has("numberOfOccurrences") && !rangeObj.isNull("numberOfOccurrences")) {
                rangeObj.optInt("numberOfOccurrences")
            } else if (obj.has("recurrenceNumberOfOccurrences") && !obj.isNull("recurrenceNumberOfOccurrences")) {
                obj.optInt("recurrenceNumberOfOccurrences")
            } else null
            val rangeTz = rangeObj?.optString("recurrenceTimeZone", "")
                ?: obj.optString("recurrenceTimeZone", "")

            val categories = parseStringArray(obj.optJSONArray("categories"))

            val linkedArr = obj.optJSONArray("linkedResources") ?: JSONArray()
            val linked = buildList {
                for (i in 0 until linkedArr.length()) {
                    add(MsLinkedResource.fromJson(linkedArr.getJSONObject(i)))
                }
            }
            val attArr = obj.optJSONArray("attachments") ?: JSONArray()
            val atts = buildList {
                for (i in 0 until attArr.length()) {
                    add(MsTaskAttachment.fromJson(attArr.getJSONObject(i)))
                }
            }
            return MsTodoTask(
                id = obj.optString("id", ""),
                listId = listId,
                title = obj.optString("title", ""),
                bodyContent = bodyContent,
                status = obj.optString("status", "notStarted"),
                importance = obj.optString("importance", "normal"),
                dueDateIso = dueIso,
                reminderDateTimeIso = remIso,
                recurrencePatternType = patType,
                recurrenceInterval = patInterval.coerceAtLeast(1),
                recurrenceDayOfMonth = patDay,
                recurrenceMonth = patMonth,
                createdDateTimeIso = obj.optString("createdDateTime", obj.optString("createdDateTimeIso", "")),
                lastModifiedDateTimeIso = obj.optString("lastModifiedDateTime", obj.optString("lastModifiedDateTimeIso", "")),
                hasAttachments = obj.optBoolean("hasAttachments", atts.isNotEmpty()),
                linkedResources = linked,
                attachments = atts,
                completedDateTimeIso = completedIso,
                completedDateTimeZone = completedTz,
                dueDateTimeZone = dueTz,
                reminderDateTimeZone = remTz,
                startDateTimeIso = startIso,
                startDateTimeZone = startTz,
                bodyContentType = bodyContentType,
                isReminderOn = obj.optBoolean("isReminderOn", false),
                recurrenceDaysOfWeek = daysOfWeek,
                recurrenceFirstDayOfWeek = firstDayOfWeek,
                recurrenceIndex = patIndex,
                recurrenceRangeType = rangeType,
                recurrenceStartDate = rangeStart,
                recurrenceEndDate = rangeEnd,
                recurrenceNumberOfOccurrences = rangeOccurrences,
                recurrenceTimeZone = rangeTz,
                categories = categories,
                rawExtraJson = extractRawExtraJson(obj, KNOWN_KEYS)
            )
        }
    }
}

private fun parseStringArray(arr: JSONArray?): List<String> {
    if (arr == null || arr.length() == 0) return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val value = arr.optString(i, "").trim()
            if (value.isNotBlank()) add(value)
        }
    }
}

private fun extractRawExtraJson(obj: JSONObject, knownKeys: Set<String>): String {
    val merged = JSONObject()
    val existingExtra = obj.optString("rawExtraJson", "").trim()
    if (existingExtra.startsWith("{")) {
        runCatching {
            val existingObj = JSONObject(existingExtra)
            val keys = existingObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                merged.put(k, existingObj.get(k))
            }
        }
    }
    val keys = obj.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        if (k !in knownKeys && !obj.isNull(k)) {
            merged.put(k, obj.get(k))
        }
    }
    return if (merged.length() > 0) merged.toString() else ""
}

data class MsToDoRawListBundle(
    val list: MsTodoList,
    val tasks: List<MsTodoTask>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("list", list.toJson())
        put("tasks", JSONArray().apply { tasks.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): MsToDoRawListBundle {
            val list = MsTodoList.fromJson(obj.getJSONObject("list"))
            val tasksArr = obj.optJSONArray("tasks") ?: JSONArray()
            val tasks = buildList {
                for (i in 0 until tasksArr.length()) {
                    add(MsTodoTask.fromGraphJson(list.id, tasksArr.getJSONObject(i)))
                }
            }
            return MsToDoRawListBundle(list = list, tasks = tasks)
        }
    }
}

data class MsToDoRawSnapshot(
    val user: MsGraphUser,
    val lists: List<MsToDoRawListBundle>,
    val fetchedAtMillis: Long = System.currentTimeMillis()
) {
    val totalTasksCount: Int
        get() = lists.sumOf { it.tasks.size }

    fun toJsonString(): String = JSONObject().apply {
        put("user", user.toJson())
        put("fetchedAtMillis", fetchedAtMillis)
        put("lists", JSONArray().apply { lists.forEach { put(it.toJson()) } })
    }.toString()

    companion object {
        fun fromJsonString(json: String): MsToDoRawSnapshot {
            val obj = JSONObject(json)
            val user = MsGraphUser.fromJson(obj.getJSONObject("user"))
            val fetchedAt = obj.optLong("fetchedAtMillis", System.currentTimeMillis())
            val listsArr = obj.optJSONArray("lists") ?: JSONArray()
            val bundles = buildList {
                for (i in 0 until listsArr.length()) {
                    add(MsToDoRawListBundle.fromJson(listsArr.getJSONObject(i)))
                }
            }
            return MsToDoRawSnapshot(user = user, lists = bundles, fetchedAtMillis = fetchedAt)
        }
    }
}

enum class ConflictResolutionChoice(val arabicLabel: String, val englishLabel: String) {
    MERGE_EXISTING("دمج مع السجل الحالي", "Merge with Existing"),
    SKIP("تخطي دون استيراد", "Skip"),
    CREATE_NEW("إنشاء سجل مستقل جديد", "Create New");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class MsListClassification(val arabicLabel: String, val englishLabel: String) {
    PROPERTY("عقار", "Property"),
    BUILDING("مبنى / مجمع", "Building / Complex"),
    MAINTENANCE_AND_EXPENSES("قائمة صيانة ومصروفات", "Maintenance & Expenses"),
    GENERAL_TASKS("قائمة مهام عامة", "General Tasks"),
    NEEDS_REVIEW("يحتاج مراجعة", "Needs Review");

    val createsPropertyRecord: Boolean
        get() = this == PROPERTY || this == BUILDING

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class MsTaskRecordKind(val arabicLabel: String, val englishLabel: String) {
    UNIT_RENT_RECORD("وحدة وإيجار", "Unit & Rent Record"),
    PERSON_CONTACT("شخص / جهة تواصل", "Person / Contact"),
    TASK_REMINDER("مهمة / تذكير", "Task / Reminder"),
    MAINTENANCE_EXPENSE("صيانة / مصروف", "Maintenance / Expense"),
    ATTACHMENT_ONLY("مرفقات فقط", "Attachments Only"),
    NOTE_OR_INFO("ملاحظة / معلومة عامة", "General Note / Info"),
    NEEDS_REVIEW("غير واضح — يحتاج مراجعة", "Unclear — Needs Review");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class SyncItemAction(val arabicLabel: String, val englishLabel: String) {
    CREATE_NEW("إنشاء جديد", "Create New"),
    MERGE_EXISTING("دمج مع الموجود", "Merge with Existing"),
    UPDATE_FROM_MICROSOFT("تحديث من Microsoft", "Update from Microsoft"),
    KEEP_LOCAL_SKIP_UPDATE("إبقاء التعديل المحلي", "Keep Local Edit"),
    SKIP_UNCHANGED_DUPLICATE("متطابق — تخطي", "Unchanged — Skip"),
    EXCLUDE("استبعاد", "Exclude");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class DraftAttachmentCategory {
    ID_DOCUMENT,
    CONTRACT,
    GENERAL
}

enum class AttachmentActualFormat(
    val defaultMimeType: String,
    val arabicLabel: String,
    val englishLabel: String
) {
    TXT("text/plain", "ملف نصي (TXT)", "Plain Text (TXT)"),
    CSV("text/csv", "جدول بيانات (CSV)", "CSV Spreadsheet"),
    JSON("application/json", "ملف JSON", "JSON Document"),
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "مستند Word (DOCX)", "Word Document (DOCX)"),
    PDF_TEXT("application/pdf", "ملف PDF نصي", "Text-Layer PDF"),
    PDF_SCANNED_OR_IMAGE_ONLY("application/pdf", "PDF ممسوح ضوئياً (يحتاج OCR مستقبلاً)", "Scanned/Image PDF (Needs Future OCR)"),
    PDF_ENCRYPTED("application/pdf", "ملف PDF مشفر", "Encrypted PDF"),
    PDF_CORRUPT("application/pdf", "ملف PDF تالف", "Corrupt PDF"),
    IMAGE_JPEG("image/jpeg", "صورة JPEG (تحتاج OCR مستقبلاً)", "JPEG Image (Needs Future OCR)"),
    IMAGE_PNG("image/png", "صورة PNG (تحتاج OCR مستقبلاً)", "PNG Image (Needs Future OCR)"),
    IMAGE_GIF("image/gif", "صورة GIF", "GIF Image"),
    IMAGE_WEBP("image/webp", "صورة WebP", "WebP Image"),
    LEGACY_BINARY_OFFICE("application/msword", "مستند Office قديم غير مدعوم نصياً", "Legacy Binary Office (Unsupported)"),
    UNSUPPORTED_OFFICE_OPENXML("application/octet-stream", "ملف Office غير مدعوم للاستخراج", "Unsupported Office OpenXML"),
    UNSUPPORTED_ZIP("application/zip", "أرشيف ZIP غير مدعوم للاستخراج", "ZIP Archive (Unsupported)"),
    HTML_OR_ERROR_PAGE("text/html", "صفحة HTML أو استجابة خطأ", "HTML / Error Payload"),
    EMPTY("application/octet-stream", "ملف فارغ (0 بايت)", "Empty File (0 bytes)"),
    CORRUPT("application/octet-stream", "ملف تالف", "Corrupt File"),
    UNKNOWN_BINARY("application/octet-stream", "ملف ثنائي غير مدعوم", "Unsupported Binary File"),
    CLOUD_REFERENCE("application/octet-stream", "مرفق سحابي مرتبط (OneDrive/SharePoint)", "Cloud Reference Attachment");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class AttachmentExtractionStatus(val arabicLabel: String, val englishLabel: String) {
    NOT_RUN("لم يُفحص بعد", "Not Inspected"),
    EXTRACTED("تم استخراج النص محلياً", "Text Extracted Locally"),
    NEEDS_OCR_IMAGE("صورة — يتطلب OCR مستقبلاً (غير مفعّل)", "Image — Requires Future OCR (Not Enabled)"),
    NEEDS_OCR_SCANNED_PDF("PDF ممسوح ضوئياً بدون طبقة نصية — يتطلب OCR مستقبلاً", "Scanned PDF (No Text Layer) — Requires Future OCR"),
    UNSUPPORTED_FORMAT("صيغة غير مدعومة لاستخراج النص", "Unsupported Format for Text Extraction"),
    EMPTY_FILE("الملف فارغ", "Empty File"),
    TOO_LARGE("يتجاوز الحد الأقصى لحجم الاستخراج النصي", "Exceeds Max Text Extraction Size"),
    CLOUD_REFERENCE_UNAVAILABLE("رابط سحابي محفوظ دون تنزيل", "Cloud Reference Link Preserved Without Download"),
    FAILED("فشل استخراج النص مع حفظ الملف الأصلي", "Text Extraction Failed (Original File Preserved)");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

data class AttachmentExtractionResult(
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val sourceAttachmentId: String = "",
    val fileName: String = "",
    val declaredMimeType: String = "application/octet-stream",
    val declaredExtension: String = "",
    val actualFormat: AttachmentActualFormat,
    val actualMimeType: String,
    val extensionMismatch: Boolean = false,
    val status: AttachmentExtractionStatus,
    val extractedText: String = "",
    val failureReasonAr: String = "",
    val failureReasonEn: String = "",
    val needsOcr: Boolean = false,
    val sha256: String = "",
    val localPath: String = "",
    val sizeBytes: Long = 0L
)

enum class TaskTemporalStatus(val arabicLabel: String, val englishLabel: String) {
    COMPLETED_WITH_DUE_DATE("مهمة مكتملة", "Completed Task"),
    OVERDUE_UNPAID("متأخرة / غير مسددة", "Overdue / Unpaid"),
    UPCOMING("قادمة", "Upcoming"),
    COMPLETED_GENERAL("مكتملة عامة", "Completed General"),
    OPEN_NOTE_OR_FOLLOWUP("ملاحظة أو متابعة مفتوحة", "Open Note / Follow-up");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class TaskLifecycleState(val arabicLabel: String, val englishLabel: String) {
    ACTIVE("نشطة", "Active"),
    CANCELLED("ملغاة", "Cancelled"),
    DUPLICATE("مكررة", "Duplicate");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class TenantTenureStatus(val arabicLabel: String, val englishLabel: String) {
    CURRENT_TENANT("مستأجر حالي", "Current Tenant"),
    FORMER_TENANT("مستأجر سابق", "Former Tenant"),
    ASSOCIATED_ROLE("طرف مرتبط", "Associated Role"),
    AMBIGUOUS_PERSON("شخص يحتاج مراجعة", "Ambiguous Person");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class UtilityFieldType(val arabicLabel: String, val englishLabel: String) {
    ELECTRICITY_ACCOUNT("حساب الكهرباء", "Electricity Account"),
    ELECTRICITY_METER("عداد الكهرباء", "Electricity Meter"),
    WATER_ACCOUNT("حساب المياه", "Water Account"),
    WATER_METER("عداد المياه", "Water Meter"),
    SUBSCRIBER_NUMBER("رقم المشترك", "Subscriber Number");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

enum class FinancialObligationKind(val arabicLabel: String, val englishLabel: String) {
    RENT("إيجار", "Rent"),
    SECURITY_DEPOSIT("تأمين", "Security Deposit"),
    BROKERAGE("عمولة سعي", "Brokerage Fee"),
    EARLY_CANCELLATION("رسوم إلغاء مبكر", "Early Cancellation Fee"),
    DEBT_ARREARS("مديونية / متأخرات", "Debt / Arrears"),
    PAYMENT_METHOD_TERMS("طريقة الدفع والشروط", "Payment Method & Terms");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

data class ContextualInferenceMetadata(
    val rawListName: String = "",
    val parsedPropertyName: String = "",
    val parsedUnitName: String = "",
    val isSingleUnitList: Boolean = false,
    val isMultiUnitBuildingList: Boolean = false,
    val confidence: Double = 0.0,
    val inferenceSource: String = "",
    val inferredAtStep: Int = 1
)

data class ContextualPersonRelation(
    val person: DraftPersonItem,
    val tenureStatus: TenantTenureStatus,
    val unitLabel: String = "",
    val confidence: Double = 0.8,
    val sourceLabel: String = "",
    val sourceDetails: String = "",
    val notes: String = ""
)

data class RecurrenceCycleAnalysis(
    val sourceTaskId: String = "",
    val title: String = "",
    val unitLabel: String = "",
    val hasRecurrence: Boolean = false,
    val patternType: String = "",
    val interval: Int = 1,
    val daysOfWeek: List<String> = emptyList(),
    val rangeType: String = "",
    val startDateIso: String = "",
    val endDateIso: String = "",
    val numberOfOccurrences: Int? = null,
    val expectedOccurrencesCount: Int = 0,
    val completedWithProofCount: Int = 0,
    val completedWithoutProofCount: Int = 0,
    val overdueUnpaidCount: Int = 0,
    val upcomingCount: Int = 0,
    val excludedCancelledOrDuplicateCount: Int = 0,
    val stopDoesNotImplyEviction: Boolean = true,
    val summaryAr: String = "",
    val summaryEn: String = ""
)

data class UtilityMeterRecord(
    val fieldType: UtilityFieldType,
    val value: String,
    val unitLabel: String = "",
    val sourceLabel: String = "",
    val isAmbiguous: Boolean = false,
    val confidence: Double = 0.9,
    val rawSnippet: String = ""
)

data class FinancialObligationItem(
    val kind: FinancialObligationKind,
    val amount: Double? = null,
    val currencyCode: String = "SAR",
    val description: String = "",
    val hasExplicitPaymentProof: Boolean = false,
    val isPaid: Boolean = hasExplicitPaymentProof,
    val isAmbiguous: Boolean = false,
    val unitLabel: String = "",
    val sourceLabel: String = "",
    val confidence: Double = 0.85,
    val rawSnippet: String = ""
)

data class EvidenceTaggedNote(
    val category: String,
    val text: String,
    val sourceLabel: String,
    val unitLabel: String = "",
    val attachmentId: String = "",
    val needsReview: Boolean = false
)

data class ReviewDataItem(
    val id: String,
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val propertyName: String = "",
    val unitLabel: String = "",
    val reasonAr: String,
    val reasonEn: String,
    val rawValue: String = "",
    val sourceLabel: String = "",
    val confidence: Double = 0.0
)

data class UnitContextualSummary(
    val propertyName: String,
    val unitLabel: String,
    val listContextSource: String = "",
    val isInheritedFromListName: Boolean = false,
    val confidence: Double = 0.0,
    val currentTenants: List<ContextualPersonRelation> = emptyList(),
    val formerTenants: List<ContextualPersonRelation> = emptyList(),
    val associatedRoles: List<ContextualPersonRelation> = emptyList(),
    val confirmedRentAmount: Double? = null,
    val currencyCode: String = "SAR",
    val paymentCycle: PaymentCycle = PaymentCycle.MONTHLY,
    val explicitEjarNumber: String = "",
    val contractStartDateIso: String = "",
    val contractEndDateIso: String = "",
    val utilities: List<UtilityMeterRecord> = emptyList(),
    val obligations: List<FinancialObligationItem> = emptyList(),
    val recurrenceCycles: List<RecurrenceCycleAnalysis> = emptyList(),
    val handoverAndEvictionNotes: List<EvidenceTaggedNote> = emptyList(),
    val maintenanceNotes: List<EvidenceTaggedNote> = emptyList(),
    val generalNotes: List<EvidenceTaggedNote> = emptyList(),
    val attachmentSources: List<String> = emptyList(),
    val reviewItems: List<ReviewDataItem> = emptyList(),
    val hasEvictionConfirmed: Boolean = false,
    val hasActiveDebtOrArrears: Boolean = false
)

data class ActiveTasksCountAudit(
    val totalTasks: Int = 0,
    val completedTasks: Int = 0,
    val incompleteTasks: Int = 0,
    val tasksWithDueDate: Int = 0,
    val tasksWithoutDueDate: Int = 0,
    val completedWithDueDateCount: Int = 0,
    val overdueUnpaidCount: Int = 0,
    val upcomingCount: Int = 0,
    val completedGeneralCount: Int = 0,
    val openNotesOrFollowUpsCount: Int = 0,
    val cancelledCount: Int = 0,
    val duplicateCount: Int = 0,
    val needsReviewTasksCount: Int = 0,
    val completedScheduledNonPaymentCount: Int = 0,
    val confirmedPaidPaymentTasksCount: Int = 0
) {
    val auditPartitionSum: Int
        get() = completedWithDueDateCount +
            overdueUnpaidCount +
            upcomingCount +
            completedGeneralCount +
            openNotesOrFollowUpsCount +
            cancelledCount +
            duplicateCount

    val isBalanced: Boolean
        get() = (completedTasks + incompleteTasks == totalTasks) &&
            (tasksWithDueDate + tasksWithoutDueDate == totalTasks) &&
            (auditPartitionSum == totalTasks)
}

data class DraftPersonItem(
    val tempId: String,
    val fullName: String,
    val primaryPhone: String = "",
    val whatsappLink: String = "",
    val role: UnitPersonRole = UnitPersonRole.TENANT,
    val isPrimaryContact: Boolean = false,
    val notes: String = "",
    val matchedExistingTenantId: Long? = null,
    val matchedExistingTenantName: String? = null,
    val conflictChoice: ConflictResolutionChoice = ConflictResolutionChoice.MERGE_EXISTING,
    val tenureStatus: TenantTenureStatus = TenantTenureStatus.CURRENT_TENANT,
    val sourceEvidenceLabel: String = "",
    val confidenceScore: Double = 0.85
)

data class DraftAttachmentItem(
    val sourceListId: String,
    val sourceTaskId: String,
    val sourceAttachmentId: String,
    val fileName: String,
    val contentType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val category: DraftAttachmentCategory = DraftAttachmentCategory.GENERAL,
    val isReferenceAttachment: Boolean = false,
    val externalUrl: String = "",
    val contentBytesBase64: String = "",
    val actualMimeType: String = "",
    val detectedFormat: AttachmentActualFormat? = null,
    val extensionMismatch: Boolean = false,
    val extractionStatus: AttachmentExtractionStatus = AttachmentExtractionStatus.NOT_RUN,
    val extractedText: String = "",
    val extractionFailureReason: String = "",
    val needsOcr: Boolean = false,
    val sha256: String = "",
    val localPath: String = ""
)

data class DraftTaskLeaseItem(
    val sourceListId: String,
    val sourceTaskId: String,
    val rawTitle: String,
    val rawBody: String,
    val recordKind: MsTaskRecordKind = MsTaskRecordKind.UNIT_RENT_RECORD,
    val unitNumbers: List<String>,
    val rentAmount: Double?,
    val currencyCode: String = "SAR",
    val paymentCycle: PaymentCycle = PaymentCycle.MONTHLY,
    val dueDayOfMonth: Int? = null,
    val dueMonthOfYear: Int? = null,
    val reminderHour: Int? = null,
    val reminderMinute: Int? = null,
    val explicitEjarContractNumber: String = "",
    val hasExplicitPaymentProof: Boolean = false,
    val hasConfirmedLeaseEvidence: Boolean = false,
    val isExplicitlyOverdue: Boolean = false,
    val dueDateMillis: Long? = null,
    val expenseAmount: Double? = null,
    val expenseTitle: String = "",
    val expenseVendor: String = "",
    val isTaskCompleted: Boolean = false,
    val people: List<DraftPersonItem> = emptyList(),
    val attachments: List<DraftAttachmentItem> = emptyList(),
    val extraLinks: List<String> = emptyList(),
    val needsReview: Boolean = false,
    val reviewReasonsAr: List<String> = emptyList(),
    val reviewReasonsEn: List<String> = emptyList(),
    val includeInImport: Boolean = true,
    val matchedUnitIds: Map<String, Long> = emptyMap(),
    val unitConflictChoice: ConflictResolutionChoice = ConflictResolutionChoice.MERGE_EXISTING,
    val contentHash: String = "",
    val syncAction: SyncItemAction = SyncItemAction.CREATE_NEW,
    val isLocalManuallyEditedConflict: Boolean = false,
    val isUnchangedFromPreviousSync: Boolean = false,
    val matchedExistingTargetId: Long? = null,
    val matchedExistingTargetLabel: String = "",
    val conflictReasonAr: String = "",
    val conflictReasonEn: String = "",
    val notes: String = "",
    // Phase 3 contextual analysis & separation of completedDateTime vs dueDateTime
    val temporalStatus: TaskTemporalStatus = TaskTemporalStatus.OPEN_NOTE_OR_FOLLOWUP,
    val lifecycleState: TaskLifecycleState = TaskLifecycleState.ACTIVE,
    val dueDateIso: String = "",
    val completedDateTimeIso: String = "",
    val inheritedUnitFromList: Boolean = false,
    val confidenceScore: Double = 0.75,
    val recurrenceAnalysis: RecurrenceCycleAnalysis? = null,
    val extractedUtilities: List<UtilityMeterRecord> = emptyList(),
    val extractedObligations: List<FinancialObligationItem> = emptyList(),
    val contextualNotes: List<EvidenceTaggedNote> = emptyList(),
    val contractStartMillis: Long? = null,
    val contractEndMillis: Long? = null,
    val contractStartDateIso: String = "",
    val contractEndDateIso: String = "",
    val evictionConfirmed: Boolean = false,
    val evictionReason: String = "",
    val sourceEvidenceLabel: String = ""
)

data class DraftPropertyGroup(
    val sourceListId: String,
    val propertyName: String,
    val propertyType: PropertyType = PropertyType.APARTMENT_BUILDING,
    val listClassification: MsListClassification = MsListClassification.PROPERTY,
    val location: String = "",
    val matchedExistingPropertyId: Long? = null,
    val matchedExistingPropertyName: String? = null,
    val conflictChoice: ConflictResolutionChoice = ConflictResolutionChoice.MERGE_EXISTING,
    val syncAction: SyncItemAction = SyncItemAction.CREATE_NEW,
    val isLocalManuallyEditedConflict: Boolean = false,
    val listContentHash: String = "",
    val similarListWarningAr: String = "",
    val similarListWarningEn: String = "",
    val includeInImport: Boolean = true,
    val items: List<DraftTaskLeaseItem> = emptyList(),
    val listContext: ContextualInferenceMetadata? = null,
    val unitSummaries: List<UnitContextualSummary> = emptyList(),
    val reviewItems: List<ReviewDataItem> = emptyList()
)

data class MsToDoPreviewState(
    val accountEmail: String = "",
    val accountName: String = "",
    val propertyGroups: List<DraftPropertyGroup> = emptyList(),
    val totalRawLists: Int = 0,
    val totalRawTasks: Int = 0,
    val contextualUnitSummaries: List<UnitContextualSummary> = emptyList(),
    val tasksCountAudit: ActiveTasksCountAudit = ActiveTasksCountAudit(),
    val reviewQueue: List<ReviewDataItem> = emptyList()
) {
    val discoveredListsCount: Int
        get() = totalRawLists.coerceAtLeast(propertyGroups.size)

    val discoveredTasksCount: Int
        get() = totalRawTasks.coerceAtLeast(propertyGroups.sumOf { it.items.size })

    val includedPropertiesCount: Int
        get() = propertyGroups.count {
            it.includeInImport &&
                it.listClassification.createsPropertyRecord &&
                it.syncAction != SyncItemAction.EXCLUDE &&
                it.syncAction != SyncItemAction.SKIP_UNCHANGED_DUPLICATE &&
                it.items.any { item ->
                    item.includeInImport &&
                        !item.needsReview &&
                        item.recordKind != MsTaskRecordKind.NEEDS_REVIEW &&
                        item.syncAction != SyncItemAction.EXCLUDE &&
                        item.syncAction != SyncItemAction.SKIP_UNCHANGED_DUPLICATE &&
                        item.syncAction != SyncItemAction.KEEP_LOCAL_SKIP_UPDATE
                }
        }

    val suggestedPropertiesCount: Int
        get() = propertyGroups.count {
            it.includeInImport && it.listClassification.createsPropertyRecord
        }

    val includedTasksCount: Int
        get() = propertyGroups.filter { it.includeInImport }
            .sumOf { g ->
                g.items.count { item ->
                    item.includeInImport &&
                        item.syncAction != SyncItemAction.EXCLUDE
                }
            }

    val actionableTasksCount: Int
        get() = propertyGroups.filter {
            it.includeInImport && it.listClassification != MsListClassification.NEEDS_REVIEW
        }.sumOf { g ->
            g.items.count { item ->
                item.includeInImport &&
                    !item.needsReview &&
                    item.recordKind != MsTaskRecordKind.NEEDS_REVIEW &&
                    item.syncAction != SyncItemAction.EXCLUDE &&
                    item.syncAction != SyncItemAction.SKIP_UNCHANGED_DUPLICATE &&
                    item.syncAction != SyncItemAction.KEEP_LOCAL_SKIP_UPDATE
            }
        }

    val totalUnitsCount: Int
        get() = propertyGroups.filter { it.includeInImport && it.listClassification.createsPropertyRecord }
            .sumOf { g ->
                g.items.filter { it.includeInImport && it.recordKind == MsTaskRecordKind.UNIT_RENT_RECORD }
                    .flatMap { it.unitNumbers }
                    .distinct()
                    .size
            }

    val suggestedPropertiesAndUnitsCount: Int
        get() = suggestedPropertiesCount + totalUnitsCount

    val totalPeopleCount: Int
        get() = propertyGroups.filter { it.includeInImport }
            .sumOf { g ->
                g.items.filter { it.includeInImport }
                    .sumOf { it.people.size }
            }

    val totalAttachmentsCount: Int
        get() = propertyGroups.filter { it.includeInImport }
            .sumOf { g -> g.items.filter { it.includeInImport }.sumOf { it.attachments.size } }

    val newRecordsCount: Int
        get() = propertyGroups.filter { it.includeInImport }.sumOf { g ->
            val propNew = if (
                g.listClassification.createsPropertyRecord &&
                g.matchedExistingPropertyId == null &&
                g.syncAction == SyncItemAction.CREATE_NEW
            ) 1 else 0
            val taskNew = g.items.count { item ->
                item.includeInImport &&
                    !item.needsReview &&
                    item.recordKind != MsTaskRecordKind.NEEDS_REVIEW &&
                    item.syncAction == SyncItemAction.CREATE_NEW
            }
            propNew + taskNew
        }

    val existingMatchedOrUpdatedCount: Int
        get() = propertyGroups.filter { it.includeInImport }.sumOf { g ->
            val propMatched = if (
                g.matchedExistingPropertyId != null &&
                (g.syncAction == SyncItemAction.MERGE_EXISTING || g.syncAction == SyncItemAction.UPDATE_FROM_MICROSOFT)
            ) 1 else 0
            val taskMatched = g.items.count { item ->
                item.includeInImport &&
                    !item.needsReview &&
                    (item.syncAction == SyncItemAction.MERGE_EXISTING ||
                        item.syncAction == SyncItemAction.UPDATE_FROM_MICROSOFT ||
                        item.matchedUnitIds.isNotEmpty() ||
                        item.people.any { it.matchedExistingTenantId != null })
            }
            propMatched + taskMatched
        }

    val needsReviewCount: Int
        get() = propertyGroups.filter { it.includeInImport }.sumOf { g ->
            val listReview = if (g.listClassification == MsListClassification.NEEDS_REVIEW) 1 else 0
            val taskReview = g.items.count { item ->
                item.includeInImport &&
                    (item.needsReview ||
                        item.recordKind == MsTaskRecordKind.NEEDS_REVIEW ||
                        item.isLocalManuallyEditedConflict)
            }
            listReview + taskReview
        }

    val skippedDuplicatesCount: Int
        get() = propertyGroups.sumOf { g ->
            val listSkipped = if (!g.includeInImport ||
                g.syncAction == SyncItemAction.SKIP_UNCHANGED_DUPLICATE ||
                g.syncAction == SyncItemAction.EXCLUDE
            ) 1 else 0
            val taskSkipped = g.items.count { item ->
                !item.includeInImport ||
                    item.syncAction == SyncItemAction.SKIP_UNCHANGED_DUPLICATE ||
                    item.syncAction == SyncItemAction.KEEP_LOCAL_SKIP_UPDATE ||
                    item.syncAction == SyncItemAction.EXCLUDE ||
                    item.isUnchangedFromPreviousSync
            }
            listSkipped + taskSkipped
        }

    val conflictsCount: Int
        get() = propertyGroups.count { it.matchedExistingPropertyId != null || it.isLocalManuallyEditedConflict } +
            propertyGroups.sumOf { g ->
                g.items.count { item ->
                    item.isLocalManuallyEditedConflict ||
                        item.matchedUnitIds.isNotEmpty() ||
                        item.people.any { it.matchedExistingTenantId != null }
                }
            }
}

enum class MsToDoMigrationStage {
    CONNECT,
    FETCHING_ANALYZING,
    PREVIEW,
    IMPORTING,
    REPORT
}

data class MsToDoImportProgress(
    val processedItems: Int = 0,
    val totalItems: Int = 0,
    val currentLabel: String = "",
    val importedProperties: Int = 0,
    val importedUnits: Int = 0,
    val importedTenants: Int = 0,
    val importedLeaseGroups: Int = 0,
    val importedPayments: Int = 0,
    val importedExpenses: Int = 0,
    val importedTasks: Int = 0,
    val importedAttachments: Int = 0,
    val updatedRecords: Int = 0,
    val skippedDuplicates: Int = 0
)

data class FailedFileEntry(
    val fileName: String,
    val taskTitle: String,
    val reason: String,
    val externalUrl: String = ""
)

data class MsToDoImportReport(
    val batchId: Long,
    val accountEmail: String,
    val status: String,
    val importedProperties: Int,
    val importedUnits: Int,
    val importedTenants: Int,
    val importedLeaseGroups: Int,
    val importedPayments: Int,
    val importedExpenses: Int = 0,
    val importedTasks: Int = 0,
    val importedAttachments: Int,
    val updatedRecords: Int = 0,
    val skippedDuplicates: Int,
    val needsReviewCount: Int,
    val manualConflictSkippedCount: Int = 0,
    val failedFiles: List<FailedFileEntry>,
    val completedAtMillis: Long = System.currentTimeMillis()
)

data class MsToDoDiagnosticEntry(
    val timestampMillis: Long = System.currentTimeMillis(),
    val level: String = "INFO",
    val code: String = "",
    val summaryAr: String,
    val summaryEn: String
)

enum class AuditEntityType(val arabicLabel: String, val englishLabel: String) {
    PROPERTY("عقار", "Property"),
    UNIT("وحدة", "Unit"),
    TENANT("شخص / مستأجر", "Person / Tenant"),
    PAYMENT("دفعة مالية", "Payment"),
    EXPENSE("مصروف", "Expense"),
    TASK("مهمة", "Task"),
    ATTACHMENT("مرفق", "Attachment");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

data class AuditRecordSummary(
    val entityId: Long,
    val entityType: AuditEntityType,
    val primaryLabel: String,
    val secondaryLabel: String,
    val sourceSystem: String,
    val sourceKey: String?,
    val isManuallyEdited: Boolean,
    val isSuspectAutoGenerated: Boolean = false,
    val suspectReasonAr: String = "",
    val suspectReasonEn: String = ""
) {
    val isImported: Boolean
        get() = sourceSystem == "MICROSOFT_TODO"
}

data class DuplicateCandidateGroup(
    val groupKey: String,
    val entityType: AuditEntityType,
    val reasonAr: String,
    val reasonEn: String,
    val recommendedKeepId: Long,
    val records: List<AuditRecordSummary>
) {
    val hasOriginalRecord: Boolean get() = records.any { !it.isImported }
    val hasImportedRecord: Boolean get() = records.any { it.isImported }
}

data class ExistingDuplicateAuditReport(
    val scannedAtMillis: Long = System.currentTimeMillis(),
    val originalPropertiesCount: Int = 0,
    val importedPropertiesCount: Int = 0,
    val originalUnitsCount: Int = 0,
    val importedUnitsCount: Int = 0,
    val originalTenantsCount: Int = 0,
    val importedTenantsCount: Int = 0,
    val originalPaymentsCount: Int = 0,
    val importedPaymentsCount: Int = 0,
    val originalExpensesCount: Int = 0,
    val importedExpensesCount: Int = 0,
    val originalTasksCount: Int = 0,
    val importedTasksCount: Int = 0,
    val suspectAutoCreatedUnitsCount: Int = 0,
    val suspectPaidPaymentsCount: Int = 0,
    val duplicateGroups: List<DuplicateCandidateGroup> = emptyList(),
    val suspectRecords: List<AuditRecordSummary> = emptyList()
) {
    val hasFindings: Boolean
        get() = duplicateGroups.isNotEmpty() || suspectRecords.isNotEmpty()
}
