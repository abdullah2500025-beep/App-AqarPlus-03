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
    val isOwner: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("displayName", displayName)
        put("wellknownListName", wellknownListName)
        put("isOwner", isOwner)
    }

    companion object {
        fun fromJson(obj: JSONObject): MsTodoList = MsTodoList(
            id = obj.optString("id", ""),
            displayName = obj.optString("displayName", ""),
            wellknownListName = obj.optString("wellknownListName", ""),
            isOwner = obj.optBoolean("isOwner", true)
        )
    }
}

data class MsLinkedResource(
    val id: String,
    val webUrl: String,
    val applicationName: String = "",
    val displayName: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("webUrl", webUrl)
        put("applicationName", applicationName)
        put("displayName", displayName)
    }

    companion object {
        fun fromJson(obj: JSONObject): MsLinkedResource = MsLinkedResource(
            id = obj.optString("id", ""),
            webUrl = obj.optString("webUrl", ""),
            applicationName = obj.optString("applicationName", ""),
            displayName = obj.optString("displayName", "")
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
    val sourceUrl: String = ""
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
    }

    companion object {
        internal const val MAX_INLINE_BASE64_CHARS = 32_768

        fun fromJson(obj: JSONObject): MsTaskAttachment {
            val id = obj.optString("id", "")
            val rawBase64 = obj.optString("contentBytes", obj.optString("contentBytesBase64", ""))
            val safeBase64 = if (id.isNotBlank() && rawBase64.length > MAX_INLINE_BASE64_CHARS) {
                ""
            } else {
                rawBase64
            }
            return MsTaskAttachment(
                id = id,
                name = obj.optString("name", "attachment"),
                contentType = obj.optString("contentType", "application/octet-stream"),
                size = obj.optLong("size", 0L),
                odataType = obj.optString("@odata.type", obj.optString("odataType", "")),
                contentBytesBase64 = safeBase64,
                sourceUrl = obj.optString("sourceUrl", "")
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
    val attachments: List<MsTaskAttachment> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("listId", listId)
        put("title", title)
        put("bodyContent", bodyContent)
        put("status", status)
        put("importance", importance)
        put("dueDateIso", dueDateIso)
        put("reminderDateTimeIso", reminderDateTimeIso)
        put("recurrencePatternType", recurrencePatternType)
        put("recurrenceInterval", recurrenceInterval)
        put("recurrenceDayOfMonth", recurrenceDayOfMonth ?: JSONObject.NULL)
        put("recurrenceMonth", recurrenceMonth ?: JSONObject.NULL)
        put("createdDateTimeIso", createdDateTimeIso)
        put("lastModifiedDateTimeIso", lastModifiedDateTimeIso)
        put("hasAttachments", hasAttachments)
        put("linkedResources", JSONArray().apply { linkedResources.forEach { put(it.toJson()) } })
        put("attachments", JSONArray().apply { attachments.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromGraphJson(listId: String, obj: JSONObject): MsTodoTask {
            val bodyObj = obj.optJSONObject("body")
            val bodyContent = bodyObj?.optString("content", "")
                ?: obj.optString("bodyContent", "")
            val dueObj = obj.optJSONObject("dueDateTime")
            val dueIso = dueObj?.optString("dateTime", "")
                ?: obj.optString("dueDateIso", "")
            val remObj = obj.optJSONObject("reminderDateTime")
            val remIso = remObj?.optString("dateTime", "")
                ?: obj.optString("reminderDateTimeIso", "")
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
                attachments = atts
            )
        }
    }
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
    val conflictChoice: ConflictResolutionChoice = ConflictResolutionChoice.MERGE_EXISTING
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
    val contentBytesBase64: String = ""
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
    val notes: String = ""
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
    val items: List<DraftTaskLeaseItem> = emptyList()
)

data class MsToDoPreviewState(
    val accountEmail: String = "",
    val accountName: String = "",
    val propertyGroups: List<DraftPropertyGroup> = emptyList(),
    val totalRawLists: Int = 0,
    val totalRawTasks: Int = 0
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
