package com.example.migration.mstodo

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.LeadAndTenantDedupHelper
import com.example.data.local.LeaseGroupUnitCrossRef
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.utils.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Non-destructive auditor for existing database records.
 * - Separates original local records (sourceSystem != MICROSOFT_TODO) from imported records.
 * - Detects duplicate properties, units, people/tenants, payments, expenses, tasks, and attachments.
 * - Flags suspicious legacy imported units (auto-generated from notes/tasks) and unverified PAID payments.
 * - NEVER executes cleanup, merge, or deletion automatically — only on explicit user approval.
 */
class ExistingImportAuditor(
    private val database: AppDatabase
) {
    private val propertyDao = database.propertyDao()
    private val unitDao = database.unitDao()
    private val tenantDao = database.tenantDao()
    private val paymentDao = database.paymentDao()
    private val expenseDao = database.expenseDao()
    private val taskEventDao = database.taskEventDao()
    private val leaseGroupDao = database.leaseGroupDao()
    private val personUnitRoleDao = database.personUnitRoleDao()
    private val attachmentDao = database.importedAttachmentDao()

    suspend fun scanDatabase(): ExistingDuplicateAuditReport = withContext(Dispatchers.IO) {
        val properties = propertyDao.getAllPropertiesOnce()
        val units = unitDao.getAllUnitsOnce()
        val tenants = tenantDao.getAllTenantsOnce()
        val payments = paymentDao.getAllPaymentsOnce()
        val expenses = expenseDao.getAllExpensesOnce()
        val tasks = taskEventDao.getAllTasksOnce()
        val attachments = attachmentDao.getAllAttachmentsOnce()

        val groups = mutableListOf<DuplicateCandidateGroup>()
        val suspects = mutableListOf<AuditRecordSummary>()

        // 1. Property duplicates
        val propClusters = properties.groupBy { LeadAndTenantDedupHelper.normalizeArabicComparable(it.name) }
            .filter { (key, list) -> key.isNotBlank() && list.size > 1 }
        propClusters.forEach { (key, list) ->
            val sorted = list.sortedWith(
                compareBy<PropertyEntity> { it.isImportedFromMicrosoft }
                    .thenByDescending { it.isManuallyEdited }
                    .thenBy { it.id }
            )
            groups.add(
                DuplicateCandidateGroup(
                    groupKey = "prop:$key",
                    entityType = AuditEntityType.PROPERTY,
                    reasonAr = "تطابق اسم العقار (${list.size} سجلات)",
                    reasonEn = "Duplicate property name (${list.size} records)",
                    recommendedKeepId = sorted.first().id,
                    records = sorted.map { p ->
                        AuditRecordSummary(
                            entityId = p.id,
                            entityType = AuditEntityType.PROPERTY,
                            primaryLabel = p.name,
                            secondaryLabel = p.location.ifBlank { p.typeEnum.arabicLabel },
                            sourceSystem = p.sourceSystem,
                            sourceKey = p.sourceKey,
                            isManuallyEdited = p.isManuallyEdited
                        )
                    }
                )
            )
        }

        // 2. Unit duplicates (within same property by normalized unit number) + suspect auto-created units
        val unitClusters = units.groupBy { u ->
            "${u.propertyId}|${MicrosoftToDoParser.normalizeUnitComparable(u.unitNumber)}"
        }.filter { (key, list) -> !key.endsWith("|") && list.size > 1 }
        unitClusters.forEach { (key, list) ->
            val sorted = list.sortedWith(
                compareBy<UnitEntity> { it.isImportedFromMicrosoft }
                    .thenByDescending { it.isManuallyEdited }
                    .thenBy { it.id }
            )
            groups.add(
                DuplicateCandidateGroup(
                    groupKey = "unit:$key",
                    entityType = AuditEntityType.UNIT,
                    reasonAr = "وحدة مكررة داخل نفس العقار (${sorted.first().unitNumber})",
                    reasonEn = "Duplicate unit inside the same property (${sorted.first().unitNumber})",
                    recommendedKeepId = sorted.first().id,
                    records = sorted.map { u ->
                        AuditRecordSummary(
                            entityId = u.id,
                            entityType = AuditEntityType.UNIT,
                            primaryLabel = u.unitNumber,
                            secondaryLabel = "عقار #${u.propertyId} • ${u.rentAmount}",
                            sourceSystem = u.sourceSystem,
                            sourceKey = u.sourceKey,
                            isManuallyEdited = u.isManuallyEdited
                        )
                    }
                )
            )
        }

        val unitNumberPattern = Regex("""^(?:شقة|فيلا|محل|مكتب|غرفة|وحدة|apartment|apt|unit|shop|villa|office)?\s*\d+[a-zA-Z]?$""", RegexOption.IGNORE_CASE)
        units.forEach { u ->
            val isLegacySuspect = (u.isImportedFromMicrosoft || u.notes.contains("يحتاج مراجعة بعد الاستيراد")) &&
                (!unitNumberPattern.matches(Formatters.toLatinDigits(u.unitNumber).trim()) ||
                    u.unitNumber.contains("صيانة") ||
                    u.unitNumber.contains("متابعة") ||
                    u.unitNumber.contains("تذكير") ||
                    u.unitNumber.contains("مهمة"))
            if (isLegacySuspect) {
                suspects.add(
                    AuditRecordSummary(
                        entityId = u.id,
                        entityType = AuditEntityType.UNIT,
                        primaryLabel = u.unitNumber,
                        secondaryLabel = "عقار #${u.propertyId} • ${u.notes.take(40)}",
                        sourceSystem = u.sourceSystem.ifBlank { "LEGACY_IMPORT" },
                        sourceKey = u.sourceKey,
                        isManuallyEdited = u.isManuallyEdited,
                        isSuspectAutoGenerated = true,
                        suspectReasonAr = "وحدة محتمل إنشاؤها آلياً من عنوان مهمة/ملاحظة سابقة",
                        suspectReasonEn = "Unit likely auto-created from a non-unit task title"
                    )
                )
            }
        }

        // 3. Tenant / Person duplicates (cluster by phone or national ID or normalized Arabic name)
        val tenantBuckets = linkedMapOf<String, MutableList<TenantEntity>>()
        for (t in tenants) {
            val phone = LeadAndTenantDedupHelper.normalizePhoneKey(t.primaryPhone)
            val natId = LeadAndTenantDedupHelper.normalizeNationalIdKey(t.nationalIdNumber)
            val normName = LeadAndTenantDedupHelper.normalizeNameKey(t.fullName)
            val bucketKey = when {
                phone.isNotBlank() -> "phone:$phone"
                natId.isNotBlank() -> "id:$natId"
                normName.isNotBlank() -> "name:$normName"
                else -> "uniq:${t.id}"
            }
            tenantBuckets.getOrPut(bucketKey) { mutableListOf() }.add(t)
        }
        tenantBuckets.filterValues { it.size > 1 }.forEach { (key, list) ->
            val sorted = list.sortedWith(
                compareBy<TenantEntity> { it.isImportedFromMicrosoft }
                    .thenByDescending { it.isManuallyEdited }
                    .thenBy { it.id }
            )
            groups.add(
                DuplicateCandidateGroup(
                    groupKey = "tenant:$key",
                    entityType = AuditEntityType.TENANT,
                    reasonAr = "تكرار شخص/مستأجر (${sorted.first().fullName})",
                    reasonEn = "Duplicate person/tenant (${sorted.first().fullName})",
                    recommendedKeepId = sorted.first().id,
                    records = sorted.map { t ->
                        AuditRecordSummary(
                            entityId = t.id,
                            entityType = AuditEntityType.TENANT,
                            primaryLabel = t.fullName,
                            secondaryLabel = t.primaryPhone.ifBlank { t.notes.take(36) },
                            sourceSystem = t.sourceSystem,
                            sourceKey = t.sourceKey,
                            isManuallyEdited = t.isManuallyEdited
                        )
                    }
                )
            )
        }

        // 4. Payment duplicates & suspect PAID entries
        payments.groupBy { p ->
            val dayBucket = p.dueDateMillis / 86_400_000L
            "${p.propertyId}|${p.unitId}|${LeadAndTenantDedupHelper.normalizeArabicComparable(p.tenantNameSnapshot)}|${p.amount.toLong()}|$dayBucket"
        }.filter { (key, list) -> list.size > 1 && !key.startsWith("null|null||0") }
            .forEach { (key, list) ->
                val sorted = list.sortedWith(
                    compareBy<com.example.data.local.PaymentEntity> { it.sourceSystem == "MICROSOFT_TODO" }
                        .thenByDescending { it.isManuallyEdited }
                        .thenBy { it.id }
                )
                groups.add(
                    DuplicateCandidateGroup(
                        groupKey = "pay:$key",
                        entityType = AuditEntityType.PAYMENT,
                        reasonAr = "دفعة مكررة بنفس القيمة والتاريخ (${sorted.first().amount})",
                        reasonEn = "Duplicate payment with same amount and due date (${sorted.first().amount})",
                        recommendedKeepId = sorted.first().id,
                        records = sorted.map { p ->
                            AuditRecordSummary(
                                entityId = p.id,
                                entityType = AuditEntityType.PAYMENT,
                                primaryLabel = "${p.tenantNameSnapshot} (${p.amount})",
                                secondaryLabel = "${p.statusEnum.arabicLabel} • ${Formatters.formatDate(p.dueDateMillis)}",
                                sourceSystem = p.sourceSystem,
                                sourceKey = p.sourceKey,
                                isManuallyEdited = p.isManuallyEdited
                            )
                        }
                    )
                )
            }

        payments.forEach { p ->
            val isSuspectPaid = p.statusEnum == PaymentStatus.PAID &&
                (p.sourceSystem == "MICROSOFT_TODO" || p.notes.startsWith("مستورد من Microsoft To Do")) &&
                !p.notes.contains("تم السداد") &&
                !p.notes.contains("تم الدفع") &&
                !p.notes.contains("مدفوع") &&
                !p.notes.contains("paid", ignoreCase = true)
            if (isSuspectPaid) {
                suspects.add(
                    AuditRecordSummary(
                        entityId = p.id,
                        entityType = AuditEntityType.PAYMENT,
                        primaryLabel = "${p.tenantNameSnapshot} — ${p.amount}",
                        secondaryLabel = Formatters.formatDate(p.dueDateMillis),
                        sourceSystem = p.sourceSystem.ifBlank { "LEGACY_IMPORT" },
                        sourceKey = p.sourceKey,
                        isManuallyEdited = p.isManuallyEdited,
                        isSuspectAutoGenerated = true,
                        suspectReasonAr = "دفعة مسجلة كـ «مدفوعة» من استيراد قديم دون إثبات سداد",
                        suspectReasonEn = "Imported payment marked PAID without explicit payment proof"
                    )
                )
            }
        }

        // 5. Expense duplicates
        expenses.groupBy { e ->
            "${e.propertyId}|${LeadAndTenantDedupHelper.normalizeArabicComparable(e.title)}|${e.amount.toLong()}"
        }.filter { (key, list) -> !key.contains("||") && list.size > 1 }
            .forEach { (key, list) ->
                val sorted = list.sortedBy { it.id }
                groups.add(
                    DuplicateCandidateGroup(
                        groupKey = "exp:$key",
                        entityType = AuditEntityType.EXPENSE,
                        reasonAr = "مصروف مكرر (${sorted.first().title})",
                        reasonEn = "Duplicate expense (${sorted.first().title})",
                        recommendedKeepId = sorted.first().id,
                        records = sorted.map { e ->
                            AuditRecordSummary(
                                entityId = e.id,
                                entityType = AuditEntityType.EXPENSE,
                                primaryLabel = e.title,
                                secondaryLabel = "${e.amount} • ${Formatters.formatDate(e.dateMillis)}",
                                sourceSystem = e.sourceSystem,
                                sourceKey = e.sourceKey,
                                isManuallyEdited = e.isManuallyEdited
                            )
                        }
                    )
                )
            }

        // 6. Task duplicates
        tasks.groupBy { t ->
            val dayBucket = t.dueDateMillis / 86_400_000L
            "${LeadAndTenantDedupHelper.normalizeArabicComparable(t.title)}|$dayBucket"
        }.filter { (key, list) -> !key.startsWith("|") && list.size > 1 }
            .forEach { (key, list) ->
                val sorted = list.sortedBy { it.id }
                groups.add(
                    DuplicateCandidateGroup(
                        groupKey = "task:$key",
                        entityType = AuditEntityType.TASK,
                        reasonAr = "مهمة مكررة (${sorted.first().title})",
                        reasonEn = "Duplicate task (${sorted.first().title})",
                        recommendedKeepId = sorted.first().id,
                        records = sorted.map { t ->
                            AuditRecordSummary(
                                entityId = t.id,
                                entityType = AuditEntityType.TASK,
                                primaryLabel = t.title,
                                secondaryLabel = t.categoryEnum.arabicLabel,
                                sourceSystem = t.sourceSystem,
                                sourceKey = t.sourceKey,
                                isManuallyEdited = t.isManuallyEdited
                            )
                        }
                    )
                )
            }

        // 7. Attachment duplicates (identical sha256 on same unit/property)
        attachments.filter { it.sha256.isNotBlank() }
            .groupBy { a -> "${a.sha256}|${a.propertyId}|${a.unitId}|${a.tenantId}" }
            .filterValues { it.size > 1 }
            .forEach { (key, list) ->
                val sorted = list.sortedBy { it.id }
                groups.add(
                    DuplicateCandidateGroup(
                        groupKey = "att:$key",
                        entityType = AuditEntityType.ATTACHMENT,
                        reasonAr = "مرفق مكرر بنفس البصمة (${sorted.first().fileName})",
                        reasonEn = "Duplicate attachment with identical SHA-256 (${sorted.first().fileName})",
                        recommendedKeepId = sorted.first().id,
                        records = sorted.map { a ->
                            AuditRecordSummary(
                                entityId = a.id,
                                entityType = AuditEntityType.ATTACHMENT,
                                primaryLabel = a.fileName,
                                secondaryLabel = "${a.sizeBytes} bytes",
                                sourceSystem = a.sourceSystem,
                                sourceKey = a.sourceKey,
                                isManuallyEdited = false
                            )
                        }
                    )
                )
            }

        ExistingDuplicateAuditReport(
            scannedAtMillis = System.currentTimeMillis(),
            originalPropertiesCount = properties.count { !it.isImportedFromMicrosoft },
            importedPropertiesCount = properties.count { it.isImportedFromMicrosoft },
            originalUnitsCount = units.count { !it.isImportedFromMicrosoft },
            importedUnitsCount = units.count { it.isImportedFromMicrosoft },
            originalTenantsCount = tenants.count { !it.isImportedFromMicrosoft },
            importedTenantsCount = tenants.count { it.isImportedFromMicrosoft },
            originalPaymentsCount = payments.count { it.sourceSystem != MicrosoftToDoImportRepository.SOURCE_SYSTEM },
            importedPaymentsCount = payments.count { it.sourceSystem == MicrosoftToDoImportRepository.SOURCE_SYSTEM },
            originalExpensesCount = expenses.count { it.sourceSystem != MicrosoftToDoImportRepository.SOURCE_SYSTEM },
            importedExpensesCount = expenses.count { it.sourceSystem == MicrosoftToDoImportRepository.SOURCE_SYSTEM },
            originalTasksCount = tasks.count { it.sourceSystem != MicrosoftToDoImportRepository.SOURCE_SYSTEM },
            importedTasksCount = tasks.count { it.sourceSystem == MicrosoftToDoImportRepository.SOURCE_SYSTEM },
            suspectAutoCreatedUnitsCount = suspects.count { it.entityType == AuditEntityType.UNIT },
            suspectPaidPaymentsCount = suspects.count { it.entityType == AuditEntityType.PAYMENT },
            duplicateGroups = groups,
            suspectRecords = suspects
        )
    }

    /**
     * Merges a duplicate group ONLY AFTER explicit user confirmation.
     * Reassigns child relations safely onto the surviving record before removing duplicate rows.
     */
    suspend fun mergeApprovedDuplicateGroup(
        group: DuplicateCandidateGroup,
        keepRecordId: Long = group.recommendedKeepId
    ): Int = withContext(Dispatchers.IO) {
        val duplicateIds = group.records.map { it.entityId }.filter { it != keepRecordId }
        if (duplicateIds.isEmpty()) return@withContext 0

        database.withTransaction {
            when (group.entityType) {
                AuditEntityType.PROPERTY -> {
                    val keep = propertyDao.getPropertyById(keepRecordId) ?: return@withTransaction 0
                    var mergedLocation = keep.location
                    var mergedNotes = keep.notes
                    for (dupId in duplicateIds) {
                        val dup = propertyDao.getPropertyById(dupId) ?: continue
                        if (mergedLocation.isBlank() && dup.location.isNotBlank()) mergedLocation = dup.location
                        if (mergedNotes.isBlank() && dup.notes.isNotBlank()) mergedNotes = dup.notes
                        unitDao.reassignProperty(dupId, keepRecordId)
                        tenantDao.reassignProperty(dupId, keepRecordId)
                        paymentDao.reassignProperty(dupId, keepRecordId)
                        expenseDao.reassignProperty(dupId, keepRecordId)
                        leaseGroupDao.reassignProperty(dupId, keepRecordId)
                        attachmentDao.reassignProperty(dupId, keepRecordId)
                        propertyDao.deleteProperty(dup)
                    }
                    if (mergedLocation != keep.location || mergedNotes != keep.notes) {
                        propertyDao.updateProperty(keep.copy(location = mergedLocation, notes = mergedNotes))
                    }
                }
                AuditEntityType.UNIT -> {
                    val keep = unitDao.getUnitById(keepRecordId) ?: return@withTransaction 0
                    val allCrossRefs = leaseGroupDao.getAllCrossRefsOnce()
                    var mergedNotes = keep.notes
                    for (dupId in duplicateIds) {
                        val dup = unitDao.getUnitById(dupId) ?: continue
                        if (mergedNotes.isBlank() && dup.notes.isNotBlank()) mergedNotes = dup.notes
                        tenantDao.reassignUnit(dupId, keepRecordId)
                        paymentDao.reassignUnit(dupId, keepRecordId)
                        expenseDao.reassignUnit(dupId, keepRecordId)
                        personUnitRoleDao.reassignUnit(dupId, keepRecordId)
                        attachmentDao.reassignUnit(dupId, keepRecordId)
                        allCrossRefs.filter { it.unitId == dupId }.forEach { ref ->
                            leaseGroupDao.insertCrossRef(
                                LeaseGroupUnitCrossRef(leaseGroupId = ref.leaseGroupId, unitId = keepRecordId)
                            )
                        }
                        unitDao.deleteUnit(dup)
                    }
                    if (mergedNotes != keep.notes) {
                        unitDao.updateUnit(keep.copy(notes = mergedNotes))
                    }
                }
                AuditEntityType.TENANT -> {
                    val keep = tenantDao.getTenantById(keepRecordId) ?: return@withTransaction 0
                    var updated = keep
                    for (dupId in duplicateIds) {
                        val dup = tenantDao.getTenantById(dupId) ?: continue
                        updated = updated.copy(
                            primaryPhone = updated.primaryPhone.ifBlank { dup.primaryPhone },
                            secondaryPhone = updated.secondaryPhone.ifBlank { dup.secondaryPhone },
                            nationalIdNumber = updated.nationalIdNumber.ifBlank { dup.nationalIdNumber },
                            idDocumentPath = updated.idDocumentPath.ifBlank { dup.idDocumentPath },
                            contractDocumentPath = updated.contractDocumentPath.ifBlank { dup.contractDocumentPath },
                            contractDocumentMime = updated.contractDocumentMime.ifBlank { dup.contractDocumentMime },
                            ejarContractNumber = updated.ejarContractNumber.ifBlank { dup.ejarContractNumber },
                            notes = updated.notes.ifBlank { dup.notes }
                        )
                        paymentDao.reassignTenant(dupId, keepRecordId)
                        personUnitRoleDao.reassignTenant(dupId, keepRecordId)
                        attachmentDao.reassignTenant(dupId, keepRecordId)
                        tenantDao.deleteTenant(dup)
                    }
                    if (updated != keep) {
                        tenantDao.updateTenant(updated)
                    }
                }
                AuditEntityType.PAYMENT -> {
                    val all = paymentDao.getAllPaymentsOnce()
                    duplicateIds.forEach { dupId ->
                        all.find { it.id == dupId }?.let { paymentDao.deletePayment(it) }
                    }
                }
                AuditEntityType.EXPENSE -> {
                    val all = expenseDao.getAllExpensesOnce()
                    duplicateIds.forEach { dupId ->
                        all.find { it.id == dupId }?.let { expenseDao.deleteExpense(it) }
                    }
                }
                AuditEntityType.TASK -> {
                    val all = taskEventDao.getAllTasksOnce()
                    duplicateIds.forEach { dupId ->
                        all.find { it.id == dupId }?.let { taskEventDao.deleteTask(it) }
                    }
                }
                AuditEntityType.ATTACHMENT -> {
                    val all = attachmentDao.getAllAttachmentsOnce()
                    duplicateIds.forEach { dupId ->
                        all.find { it.id == dupId }?.let { attachmentDao.deleteAttachment(it) }
                    }
                }
            }
        }
        duplicateIds.size
    }
}
