package com.example.migration.mstodo

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.ImportBatchEntity
import com.example.data.local.ImportItemLogEntity
import com.example.data.local.LeadAndTenantDedupHelper
import com.example.data.local.LeaseGroupEntity
import com.example.data.local.LeaseGroupUnitCrossRef
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.RentBasis
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.utils.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

class MicrosoftToDoImportRepository(
    context: Context,
    private val database: AppDatabase,
    private val graphClient: MicrosoftGraphClient
) {
    private val propertyDao = database.propertyDao()
    private val unitDao = database.unitDao()
    private val tenantDao = database.tenantDao()
    private val paymentDao = database.paymentDao()
    private val expenseDao = database.expenseDao()
    private val taskEventDao = database.taskEventDao()
    private val leaseGroupDao = database.leaseGroupDao()
    private val personUnitRoleDao = database.personUnitRoleDao()
    private val importedAttachmentDao = database.importedAttachmentDao()
    private val importBatchDao = database.importBatchDao()
    private val attachmentTransferManager = AttachmentTransferManager(
        context = context,
        graphClient = graphClient,
        attachmentDao = importedAttachmentDao
    )
    private val auditor = ExistingImportAuditor(database)

    suspend fun getLatestInProgressBatch(): ImportBatchEntity? =
        importBatchDao.getLatestInProgressBatch()

    suspend fun scanExistingDataAudit(): ExistingDuplicateAuditReport =
        auditor.scanDatabase()

    suspend fun approveAndMergeDuplicateGroup(
        group: DuplicateCandidateGroup,
        keepRecordId: Long = group.recommendedKeepId
    ): Int = auditor.mergeApprovedDuplicateGroup(group, keepRecordId)

    suspend fun fetchAndBuildPreview(
        existingProperties: List<PropertyEntity>,
        existingUnits: List<UnitEntity>,
        existingTenants: List<TenantEntity>,
        onStatusMessage: (String) -> Unit = {}
    ): Pair<ImportBatchEntity, MsToDoPreviewState> = withContext(Dispatchers.IO) {
        val snapshot = graphClient.fetchFullSnapshot(onProgress = onStatusMessage)
        val preview = parseWithFullContext(
            snapshot = snapshot,
            existingProperties = existingProperties,
            existingUnits = existingUnits,
            existingTenants = existingTenants
        )
        val rawJson = snapshot.toJsonString()
        val batch = ImportBatchEntity(
            sourceSystem = SOURCE_SYSTEM,
            accountEmail = snapshot.user.email,
            accountName = snapshot.user.displayName,
            status = "PREVIEW",
            totalItems = preview.includedTasksCount,
            needsReviewCount = preview.needsReviewCount,
            rawSnapshotJson = rawJson
        )
        val batchId = importBatchDao.insertBatch(batch)
        batch.copy(id = batchId) to preview
    }

    suspend fun buildPreviewFromBatch(
        batch: ImportBatchEntity,
        existingProperties: List<PropertyEntity>,
        existingUnits: List<UnitEntity>,
        existingTenants: List<TenantEntity>
    ): MsToDoPreviewState? = withContext(Dispatchers.IO) {
        if (batch.rawSnapshotJson.isBlank()) return@withContext null
        val snapshot = MsToDoRawSnapshot.fromJsonString(batch.rawSnapshotJson)
        parseWithFullContext(
            snapshot = snapshot,
            existingProperties = existingProperties,
            existingUnits = existingUnits,
            existingTenants = existingTenants
        )
    }

    private suspend fun parseWithFullContext(
        snapshot: MsToDoRawSnapshot,
        existingProperties: List<PropertyEntity>,
        existingUnits: List<UnitEntity>,
        existingTenants: List<TenantEntity>
    ): MsToDoPreviewState {
        val dbProps = existingProperties.ifEmpty { propertyDao.getAllPropertiesOnce() }
        val dbUnits = existingUnits.ifEmpty { unitDao.getAllUnitsOnce() }
        val dbTenants = existingTenants.ifEmpty { tenantDao.getAllTenantsOnce() }
        val dbExpenses = expenseDao.getAllExpensesOnce()
        val dbTasks = taskEventDao.getAllTasksOnce()
        val dbLeaseGroups = leaseGroupDao.getAllLeaseGroupsOnce()
        val dbLogs = importBatchDao.getAllLogsOnce().filter { it.sourceSystem == SOURCE_SYSTEM }
        return MicrosoftToDoParser.parseSnapshot(
            snapshot = snapshot,
            existingProperties = dbProps,
            existingUnits = dbUnits,
            existingTenants = dbTenants,
            existingExpenses = dbExpenses,
            existingTasks = dbTasks,
            existingLeaseGroups = dbLeaseGroups,
            existingImportLogs = dbLogs
        )
    }

    suspend fun commitImport(
        batchId: Long,
        preview: MsToDoPreviewState,
        onProgress: (MsToDoImportProgress) -> Unit = {}
    ): MsToDoImportReport = withContext(Dispatchers.IO) {
        val existingBatch = importBatchDao.getAllBatchesOnce().find { it.id == batchId }
        val activeGroups = preview.propertyGroups.filter {
            it.includeInImport &&
                it.syncAction != SyncItemAction.EXCLUDE &&
                it.listClassification != MsListClassification.NEEDS_REVIEW
        }
        val totalItems = activeGroups.sumOf { g ->
            g.items.count { it.includeInImport && it.syncAction != SyncItemAction.EXCLUDE }
        }.coerceAtLeast(1)

        var currentBatch = (existingBatch ?: ImportBatchEntity(
            sourceSystem = SOURCE_SYSTEM,
            accountEmail = preview.accountEmail,
            accountName = preview.accountName
        )).copy(
            id = batchId,
            status = "IN_PROGRESS",
            totalItems = totalItems,
            needsReviewCount = preview.needsReviewCount
        )
        val persistedBatchId = if (batchId > 0L) {
            importBatchDao.updateBatch(currentBatch)
            batchId
        } else {
            importBatchDao.insertBatch(currentBatch)
        }
        currentBatch = currentBatch.copy(id = persistedBatchId)

        var processedItems = existingBatch?.processedItems ?: 0
        var importedProperties = existingBatch?.importedProperties ?: 0
        var importedUnits = existingBatch?.importedUnits ?: 0
        var importedTenants = existingBatch?.importedTenants ?: 0
        var importedLeaseGroups = existingBatch?.importedLeaseGroups ?: 0
        var importedPayments = existingBatch?.importedPayments ?: 0
        var importedExpenses = 0
        var importedTasks = 0
        var importedAttachments = existingBatch?.importedAttachments ?: 0
        var updatedRecords = 0
        var skippedDuplicates = existingBatch?.skippedDuplicates ?: 0
        var manualConflictSkippedCount = 0
        val failedFiles = mutableListOf<FailedFileEntry>()

        for (propGroup in activeGroups) {
            val now = System.currentTimeMillis()
            val propKey = "list:${propGroup.sourceListId}"

            // Resolve PropertyEntity ONLY when listClassification creates a Property / Building
            val propertyResolution = if (propGroup.listClassification.createsPropertyRecord) {
                resolveOrPersistProperty(propGroup, persistedBatchId, now)
            } else {
                PropertyResolveOutcome(propertyId = null, created = false, updated = false, skipped = false)
            }
            if (propertyResolution.created) importedProperties++
            if (propertyResolution.updated) updatedRecords++

            val propertyId = propertyResolution.propertyId
            val includedTasks = propGroup.items.filter {
                it.includeInImport && it.syncAction != SyncItemAction.EXCLUDE
            }

            for (taskItem in includedTasks) {
                val taskKey = "task:${taskItem.sourceListId}:${taskItem.sourceTaskId}"
                val existingTaskLog = importBatchDao.getLogBySourceKey(SOURCE_SYSTEM, taskKey)

                onProgress(
                    MsToDoImportProgress(
                        processedItems = processedItems,
                        totalItems = totalItems,
                        currentLabel = "${propGroup.propertyName} • ${taskItem.rawTitle}",
                        importedProperties = importedProperties,
                        importedUnits = importedUnits,
                        importedTenants = importedTenants,
                        importedLeaseGroups = importedLeaseGroups,
                        importedPayments = importedPayments,
                        importedExpenses = importedExpenses,
                        importedTasks = importedTasks,
                        importedAttachments = importedAttachments,
                        updatedRecords = updatedRecords,
                        skippedDuplicates = skippedDuplicates
                    )
                )

                // Unapproved ambiguous items NEVER pollute core tables
                if (taskItem.needsReview || taskItem.recordKind == MsTaskRecordKind.NEEDS_REVIEW) {
                    skippedDuplicates++
                    processedItems = (processedItems + 1).coerceAtMost(totalItems)
                    continue
                }

                // Respect manual edit conflict default (KEEP_LOCAL_SKIP_UPDATE)
                if (taskItem.syncAction == SyncItemAction.KEEP_LOCAL_SKIP_UPDATE) {
                    manualConflictSkippedCount++
                    skippedDuplicates++
                    processedItems = (processedItems + 1).coerceAtMost(totalItems)
                    continue
                }

                // Idempotent incremental skip ONLY when previous hash matches current contentHash cleanly
                val sameHashAlreadySynced = existingTaskLog != null &&
                    (existingTaskLog.status == "IMPORTED" || existingTaskLog.status == "UPDATED" || existingTaskLog.status == "SKIPPED") &&
                    existingTaskLog.contentHash.isNotBlank() &&
                    existingTaskLog.contentHash == taskItem.contentHash &&
                    taskItem.syncAction != SyncItemAction.UPDATE_FROM_MICROSOFT
                if (sameHashAlreadySynced || taskItem.syncAction == SyncItemAction.SKIP_UNCHANGED_DUPLICATE) {
                    skippedDuplicates++
                    processedItems = (processedItems + 1).coerceAtMost(totalItems)
                    continue
                }

                val allowOverwriteManual = taskItem.syncAction == SyncItemAction.UPDATE_FROM_MICROSOFT

                val taskResult = database.withTransaction {
                    when (taskItem.recordKind) {
                        MsTaskRecordKind.UNIT_RENT_RECORD -> {
                            commitUnitRentTask(
                                batchId = persistedBatchId,
                                propertyId = propertyId,
                                propertyName = propGroup.propertyName,
                                taskItem = taskItem,
                                taskKey = taskKey,
                                allowOverwriteManual = allowOverwriteManual,
                                now = now
                            )
                        }
                        MsTaskRecordKind.PERSON_CONTACT -> {
                            commitPersonContactTask(
                                batchId = persistedBatchId,
                                propertyId = propertyId,
                                taskItem = taskItem,
                                taskKey = taskKey,
                                allowOverwriteManual = allowOverwriteManual,
                                now = now
                            )
                        }
                        MsTaskRecordKind.MAINTENANCE_EXPENSE -> {
                            commitMaintenanceOrExpenseTask(
                                batchId = persistedBatchId,
                                propertyId = propertyId,
                                propertyName = if (propertyId != null) propGroup.propertyName else "",
                                taskItem = taskItem,
                                taskKey = taskKey,
                                allowOverwriteManual = allowOverwriteManual,
                                now = now
                            )
                        }
                        MsTaskRecordKind.TASK_REMINDER -> {
                            commitReminderTask(
                                batchId = persistedBatchId,
                                propertyName = if (propertyId != null) propGroup.propertyName else "",
                                taskItem = taskItem,
                                taskKey = taskKey,
                                allowOverwriteManual = allowOverwriteManual,
                                now = now
                            )
                        }
                        MsTaskRecordKind.ATTACHMENT_ONLY -> {
                            importBatchDao.upsertItemLog(
                                ImportItemLogEntity(
                                    batchId = persistedBatchId,
                                    sourceSystem = SOURCE_SYSTEM,
                                    sourceKey = taskKey,
                                    contentHash = taskItem.contentHash,
                                    entityType = "ATTACHMENT_TASK",
                                    targetEntityId = propertyId,
                                    status = "IMPORTED",
                                    message = taskItem.rawTitle
                                )
                            )
                            TaskCommitOutcome(
                                primaryUnitId = taskItem.unitNumbers.firstOrNull()?.let { uNum ->
                                    if (propertyId != null) findUnitInProperty(propertyId, uNum)?.id else null
                                }
                            )
                        }
                        MsTaskRecordKind.NOTE_OR_INFO -> {
                            if (taskItem.dueDateMillis != null) {
                                commitReminderTask(
                                    batchId = persistedBatchId,
                                    propertyName = if (propertyId != null) propGroup.propertyName else "",
                                    taskItem = taskItem,
                                    taskKey = taskKey,
                                    allowOverwriteManual = allowOverwriteManual,
                                    now = now
                                )
                            } else {
                                importBatchDao.upsertItemLog(
                                    ImportItemLogEntity(
                                        batchId = persistedBatchId,
                                        sourceSystem = SOURCE_SYSTEM,
                                        sourceKey = taskKey,
                                        contentHash = taskItem.contentHash,
                                        entityType = "NOTE_SKIPPED",
                                        targetEntityId = null,
                                        status = "SKIPPED",
                                        message = taskItem.rawTitle
                                    )
                                )
                                TaskCommitOutcome(skipped = true)
                            }
                        }
                        MsTaskRecordKind.NEEDS_REVIEW -> TaskCommitOutcome(skipped = true)
                    }
                }

                importedUnits += taskResult.newUnits
                importedTenants += taskResult.newTenants
                importedLeaseGroups += taskResult.newLeaseGroups
                importedPayments += taskResult.newPayments
                importedExpenses += taskResult.newExpenses
                importedTasks += taskResult.newTasks
                if (taskResult.updated) updatedRecords++
                if (taskResult.skipped) skippedDuplicates++

                for (attDraft in taskItem.attachments) {
                    val attKey = "att:${attDraft.sourceListId}:${attDraft.sourceTaskId}:${attDraft.sourceAttachmentId}"
                    val existingAtt = importedAttachmentDao.getBySourceKey(SOURCE_SYSTEM, attKey)
                    if (existingAtt != null && existingAtt.validationStatus == "VERIFIED") {
                        continue
                    }

                    when (
                        val transferResult = attachmentTransferManager.transferAndVerify(
                            draft = attDraft,
                            propertyId = propertyId,
                            unitId = taskResult.primaryUnitId,
                            tenantId = taskResult.primaryTenantId,
                            leaseGroupId = taskResult.leaseGroupId
                        )
                    ) {
                        is AttachmentTransferResult.Verified -> {
                            if (!transferResult.deduplicated) {
                                importedAttachments++
                            } else if (existingAtt == null) {
                                importedAttachments++
                            }
                            linkVerifiedAttachmentToTenants(
                                attachment = transferResult.entity,
                                category = attDraft.category,
                                tenantIds = taskResult.allTenantIds
                            )
                            importBatchDao.upsertItemLog(
                                ImportItemLogEntity(
                                    batchId = persistedBatchId,
                                    sourceSystem = SOURCE_SYSTEM,
                                    sourceKey = attKey,
                                    contentHash = taskItem.contentHash,
                                    entityType = "ATTACHMENT",
                                    targetEntityId = transferResult.entity.id,
                                    status = "IMPORTED",
                                    message = transferResult.entity.fileName
                                )
                            )
                        }
                        is AttachmentTransferResult.Failed -> {
                            failedFiles.add(
                                FailedFileEntry(
                                    fileName = transferResult.entity.fileName,
                                    taskTitle = taskItem.rawTitle,
                                    reason = transferResult.entity.failureReason,
                                    externalUrl = transferResult.entity.externalUrl
                                )
                            )
                            importBatchDao.upsertItemLog(
                                ImportItemLogEntity(
                                    batchId = persistedBatchId,
                                    sourceSystem = SOURCE_SYSTEM,
                                    sourceKey = attKey,
                                    contentHash = taskItem.contentHash,
                                    entityType = "ATTACHMENT",
                                    targetEntityId = transferResult.entity.id,
                                    status = "FAILED",
                                    message = transferResult.entity.failureReason
                                )
                            )
                        }
                    }
                }

                processedItems = (processedItems + 1).coerceAtMost(totalItems)
                currentBatch = currentBatch.copy(
                    processedItems = processedItems,
                    importedProperties = importedProperties,
                    importedUnits = importedUnits,
                    importedTenants = importedTenants,
                    importedLeaseGroups = importedLeaseGroups,
                    importedPayments = importedPayments,
                    importedAttachments = importedAttachments,
                    skippedDuplicates = skippedDuplicates,
                    failedFilesCount = failedFiles.size,
                    checkpointJson = encodeCheckpoint(propGroup.sourceListId, taskItem.sourceTaskId)
                )
                importBatchDao.updateBatch(currentBatch)
            }
        }

        val completedAt = System.currentTimeMillis()
        currentBatch = currentBatch.copy(
            status = "COMPLETED",
            processedItems = totalItems,
            importedProperties = importedProperties,
            importedUnits = importedUnits,
            importedTenants = importedTenants,
            importedLeaseGroups = importedLeaseGroups,
            importedPayments = importedPayments,
            importedAttachments = importedAttachments,
            skippedDuplicates = skippedDuplicates,
            failedFilesCount = failedFiles.size,
            rawSnapshotJson = "",
            completedAt = completedAt
        )
        importBatchDao.updateBatch(currentBatch)

        MsToDoImportReport(
            batchId = persistedBatchId,
            accountEmail = preview.accountEmail,
            status = "COMPLETED",
            importedProperties = importedProperties,
            importedUnits = importedUnits,
            importedTenants = importedTenants,
            importedLeaseGroups = importedLeaseGroups,
            importedPayments = importedPayments,
            importedExpenses = importedExpenses,
            importedTasks = importedTasks,
            importedAttachments = importedAttachments,
            updatedRecords = updatedRecords,
            skippedDuplicates = skippedDuplicates,
            needsReviewCount = preview.needsReviewCount,
            manualConflictSkippedCount = manualConflictSkippedCount,
            failedFiles = failedFiles,
            completedAtMillis = completedAt
        )
    }

    private suspend fun resolveOrPersistProperty(
        propGroup: DraftPropertyGroup,
        batchId: Long,
        now: Long
    ): PropertyResolveOutcome {
        val propKey = "list:${propGroup.sourceListId}"
        val existingByKey = propertyDao.getBySourceKey(SOURCE_SYSTEM, propKey)
        val existingMatched = existingByKey
            ?: propGroup.matchedExistingPropertyId?.let { propertyDao.getPropertyById(it) }
            ?: propertyDao.getAllPropertiesOnce().find {
                LeadAndTenantDedupHelper.normalizeArabicComparable(it.name) ==
                    LeadAndTenantDedupHelper.normalizeArabicComparable(propGroup.propertyName)
            }

        if (existingMatched != null) {
            val shouldUpdateFromRemote = propGroup.syncAction == SyncItemAction.UPDATE_FROM_MICROSOFT &&
                (!existingMatched.isManuallyEdited || propGroup.conflictChoice == ConflictResolutionChoice.CREATE_NEW || !propGroup.isLocalManuallyEditedConflict)
            var didUpdate = false
            if (shouldUpdateFromRemote && existingMatched.name != propGroup.propertyName) {
                propertyDao.updateProperty(
                    existingMatched.copy(
                        name = propGroup.propertyName,
                        propertyType = propGroup.propertyType.name,
                        sourceSystem = existingMatched.sourceSystem.ifBlank { SOURCE_SYSTEM },
                        sourceListId = existingMatched.sourceListId.ifBlank { propGroup.sourceListId },
                        sourceKey = existingMatched.sourceKey ?: propKey,
                        sourceContentHash = propGroup.listContentHash,
                        lastSyncedAtMillis = now
                    )
                )
                didUpdate = true
            }
            importBatchDao.upsertItemLog(
                ImportItemLogEntity(
                    batchId = batchId,
                    sourceSystem = SOURCE_SYSTEM,
                    sourceKey = propKey,
                    contentHash = propGroup.listContentHash,
                    entityType = "PROPERTY",
                    targetEntityId = existingMatched.id,
                    status = if (didUpdate) "UPDATED" else "IMPORTED",
                    message = existingMatched.name
                )
            )
            return PropertyResolveOutcome(
                propertyId = existingMatched.id,
                created = false,
                updated = didUpdate,
                skipped = !didUpdate
            )
        }

        val expectedUnits = propGroup.items
            .filter { it.includeInImport && it.recordKind == MsTaskRecordKind.UNIT_RENT_RECORD }
            .flatMap { it.unitNumbers }
            .distinct()
            .size
            .coerceAtLeast(1)

        val newProp = PropertyEntity(
            name = propGroup.propertyName,
            location = propGroup.location,
            propertyType = propGroup.propertyType.name,
            floorsCount = 1,
            expectedUnitsCount = expectedUnits,
            notes = "مستورد من Microsoft To Do",
            sourceSystem = SOURCE_SYSTEM,
            sourceListId = propGroup.sourceListId,
            sourceKey = propKey,
            sourceContentHash = propGroup.listContentHash,
            lastSyncedAtMillis = now,
            isManuallyEdited = false
        )
        val newId = propertyDao.insertProperty(newProp)
        importBatchDao.upsertItemLog(
            ImportItemLogEntity(
                batchId = batchId,
                sourceSystem = SOURCE_SYSTEM,
                sourceKey = propKey,
                contentHash = propGroup.listContentHash,
                entityType = "PROPERTY",
                targetEntityId = newId,
                status = "IMPORTED",
                message = propGroup.propertyName
            )
        )
        return PropertyResolveOutcome(propertyId = newId, created = true, updated = false, skipped = false)
    }

    private suspend fun commitUnitRentTask(
        batchId: Long,
        propertyId: Long?,
        propertyName: String,
        taskItem: DraftTaskLeaseItem,
        taskKey: String,
        allowOverwriteManual: Boolean,
        now: Long
    ): TaskCommitOutcome {
        if (propertyId == null || taskItem.unitNumbers.isEmpty()) {
            return TaskCommitOutcome(skipped = true)
        }

        val existingUnitsInProp = unitDao.getUnitsForPropertyOnce(propertyId)
        val unitIds = mutableListOf<Long>()
        var localNewUnits = 0
        var anyUpdated = false

        val confirmedRent = taskItem.rentAmount ?: 0.0
        val perUnitRent = if (confirmedRent > 0.0 && taskItem.unitNumbers.isNotEmpty()) {
            confirmedRent / taskItem.unitNumbers.size
        } else 0.0

        val hasNonOwnerOccupant = taskItem.people.any {
            it.role != UnitPersonRole.OWNER && it.role != UnitPersonRole.CONTACT_PERSON
        }
        val shouldMarkOccupied = taskItem.hasConfirmedLeaseEvidence && hasNonOwnerOccupant

        for (uNum in taskItem.unitNumbers) {
            val normUnit = MicrosoftToDoParser.normalizeUnitComparable(uNum)
            val uKey = "unit:$propertyId:$normUnit"
            val existingUnit = unitDao.getBySourceKey(SOURCE_SYSTEM, uKey)
                ?: existingUnitsInProp.find {
                    MicrosoftToDoParser.normalizeUnitComparable(it.unitNumber) == normUnit
                }
                ?: taskItem.matchedUnitIds[uNum]?.let { unitDao.getUnitById(it) }

            val resolvedUnitId = if (existingUnit != null) {
                val canModify = allowOverwriteManual || !existingUnit.isManuallyEdited
                val updatedStatus = if (shouldMarkOccupied) UnitStatus.OCCUPIED.name else existingUnit.status
                val updatedRent = if (perUnitRent > 0.0 && (existingUnit.rentAmount <= 0.0 || allowOverwriteManual)) {
                    perUnitRent
                } else existingUnit.rentAmount

                if (canModify && (updatedStatus != existingUnit.status || updatedRent != existingUnit.rentAmount || existingUnit.sourceContentHash != taskItem.contentHash)) {
                    unitDao.updateUnit(
                        existingUnit.copy(
                            status = updatedStatus,
                            rentAmount = updatedRent,
                            sourceSystem = existingUnit.sourceSystem.ifBlank { SOURCE_SYSTEM },
                            sourceListId = existingUnit.sourceListId.ifBlank { taskItem.sourceListId },
                            sourceTaskId = existingUnit.sourceTaskId.ifBlank { taskItem.sourceTaskId },
                            sourceKey = existingUnit.sourceKey ?: uKey,
                            sourceContentHash = taskItem.contentHash,
                            lastSyncedAtMillis = now
                        )
                    )
                    anyUpdated = true
                }
                existingUnit.id
            } else {
                val basis = if (taskItem.paymentCycle == PaymentCycle.ANNUALLY) {
                    RentBasis.ANNUAL.name
                } else {
                    RentBasis.MONTHLY.name
                }
                val inserted = unitDao.insertUnit(
                    UnitEntity(
                        propertyId = propertyId,
                        unitNumber = uNum,
                        floor = "الأرضي",
                        status = if (shouldMarkOccupied) UnitStatus.OCCUPIED.name else UnitStatus.VACANT.name,
                        rentAmount = perUnitRent,
                        rentBasis = basis,
                        notes = if (taskItem.needsReview) "يحتاج مراجعة" else "",
                        sourceSystem = SOURCE_SYSTEM,
                        sourceListId = taskItem.sourceListId,
                        sourceTaskId = taskItem.sourceTaskId,
                        sourceKey = uKey,
                        sourceContentHash = taskItem.contentHash,
                        lastSyncedAtMillis = now
                    )
                )
                localNewUnits++
                inserted
            }
            unitIds.add(resolvedUnitId)
        }

        val primaryUnitId = unitIds.firstOrNull()
        val lgKey = "lg:${taskItem.sourceListId}:${taskItem.sourceTaskId}"
        var leaseGroupId: Long? = null
        var newLeaseGroupsCount = 0

        if (taskItem.hasConfirmedLeaseEvidence && confirmedRent > 0.0) {
            val existingLg = leaseGroupDao.getBySourceKey(SOURCE_SYSTEM, lgKey)
            leaseGroupId = if (existingLg != null) {
                if (allowOverwriteManual || !existingLg.isManuallyEdited) {
                    leaseGroupDao.updateLeaseGroup(
                        existingLg.copy(
                            title = taskItem.rawTitle.ifBlank { taskItem.unitNumbers.joinToString(" + ") },
                            rentAmount = confirmedRent,
                            currencyCode = taskItem.currencyCode,
                            paymentCycle = taskItem.paymentCycle.name,
                            dueDayOfMonth = taskItem.dueDayOfMonth,
                            dueMonthOfYear = taskItem.dueMonthOfYear,
                            reminderHour = taskItem.reminderHour,
                            reminderMinute = taskItem.reminderMinute,
                            notes = taskItem.notes,
                            sourceContentHash = taskItem.contentHash,
                            sourceBatchId = batchId,
                            lastSyncedAtMillis = now
                        )
                    )
                    anyUpdated = true
                }
                existingLg.id
            } else {
                newLeaseGroupsCount++
                leaseGroupDao.insertLeaseGroup(
                    LeaseGroupEntity(
                        propertyId = propertyId,
                        title = taskItem.rawTitle.ifBlank { taskItem.unitNumbers.joinToString(" + ") },
                        rentAmount = confirmedRent,
                        currencyCode = taskItem.currencyCode,
                        paymentCycle = taskItem.paymentCycle.name,
                        dueDayOfMonth = taskItem.dueDayOfMonth,
                        dueMonthOfYear = taskItem.dueMonthOfYear,
                        reminderHour = taskItem.reminderHour,
                        reminderMinute = taskItem.reminderMinute,
                        notes = taskItem.notes,
                        sourceSystem = SOURCE_SYSTEM,
                        sourceListId = taskItem.sourceListId,
                        sourceTaskId = taskItem.sourceTaskId,
                        sourceKey = lgKey,
                        sourceContentHash = taskItem.contentHash,
                        sourceBatchId = batchId,
                        lastSyncedAtMillis = now
                    )
                )
            }
            for (uId in unitIds) {
                leaseGroupDao.insertCrossRef(LeaseGroupUnitCrossRef(leaseGroupId = leaseGroupId, unitId = uId))
            }
        }

        val (tenantIds, primaryTenantId, primaryTenantName, localNewTenants) = persistTaskPeople(
            propertyId = propertyId,
            unitIds = unitIds,
            leaseGroupId = leaseGroupId,
            taskItem = taskItem,
            assignContractDetails = taskItem.hasConfirmedLeaseEvidence,
            allowOverwriteManual = allowOverwriteManual,
            now = now
        )

        var localNewPayments = 0
        if (taskItem.hasConfirmedLeaseEvidence && confirmedRent > 0.0) {
            val payKey = "pay:${taskItem.sourceListId}:${taskItem.sourceTaskId}"
            val existingPay = paymentDao.getBySourceKey(SOURCE_SYSTEM, payKey)
            val paymentStatus = when {
                taskItem.hasExplicitPaymentProof -> PaymentStatus.PAID
                taskItem.isExplicitlyOverdue -> PaymentStatus.OVERDUE
                else -> PaymentStatus.PENDING
            }
            val dueMillis = taskItem.dueDateMillis ?: computeNextDueDate(taskItem.dueDayOfMonth, taskItem.dueMonthOfYear)
            if (existingPay != null) {
                if (allowOverwriteManual || !existingPay.isManuallyEdited) {
                    paymentDao.updatePayment(
                        existingPay.copy(
                            tenantId = primaryTenantId ?: existingPay.tenantId,
                            tenantNameSnapshot = primaryTenantName.ifBlank { taskItem.rawTitle },
                            amount = confirmedRent,
                            dueDateMillis = dueMillis,
                            status = if (existingPay.statusEnum == PaymentStatus.PAID) existingPay.status else paymentStatus.name,
                            sourceContentHash = taskItem.contentHash,
                            lastSyncedAtMillis = now
                        )
                    )
                    anyUpdated = true
                }
            } else {
                paymentDao.insertPayment(
                    PaymentEntity(
                        receiptNumber = "IMP-${UUID.randomUUID().toString().take(6).uppercase()}",
                        tenantId = primaryTenantId,
                        tenantNameSnapshot = primaryTenantName.ifBlank { taskItem.rawTitle },
                        propertyId = propertyId,
                        propertyNameSnapshot = propertyName,
                        unitId = primaryUnitId,
                        unitNumberSnapshot = taskItem.unitNumbers.joinToString(" + "),
                        category = PaymentCategory.RENT.name,
                        amount = confirmedRent,
                        dueDateMillis = dueMillis,
                        paidDateMillis = if (paymentStatus == PaymentStatus.PAID) now else null,
                        status = paymentStatus.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "مستورد من Microsoft To Do: ${taskItem.rawTitle}",
                        sourceSystem = SOURCE_SYSTEM,
                        sourceListId = taskItem.sourceListId,
                        sourceTaskId = taskItem.sourceTaskId,
                        sourceKey = payKey,
                        sourceContentHash = taskItem.contentHash,
                        lastSyncedAtMillis = now
                    )
                )
                localNewPayments++
            }
        }

        var localNewTasks = 0
        if (taskItem.reminderHour != null || taskItem.dueDateMillis != null) {
            val targetCal = Calendar.getInstance().apply {
                timeInMillis = taskItem.dueDateMillis ?: computeNextDueDate(taskItem.dueDayOfMonth, taskItem.dueMonthOfYear)
                taskItem.reminderHour?.let { set(Calendar.HOUR_OF_DAY, it) }
                taskItem.reminderMinute?.let { set(Calendar.MINUTE, it) }
            }
            val remKey = "rem:${taskItem.sourceListId}:${taskItem.sourceTaskId}"
            val existingRem = taskEventDao.getBySourceKey(SOURCE_SYSTEM, remKey)
            val taskTitle = "متابعة تحصيل: $propertyName - ${taskItem.unitNumbers.joinToString(" و ")}"
            if (existingRem != null) {
                if (allowOverwriteManual || !existingRem.isManuallyEdited) {
                    taskEventDao.updateTask(
                        existingRem.copy(
                            title = taskTitle,
                            dueDateMillis = targetCal.timeInMillis,
                            notes = taskItem.notes,
                            sourceContentHash = taskItem.contentHash,
                            lastSyncedAtMillis = now
                        )
                    )
                }
            } else {
                taskEventDao.insertTask(
                    TaskEventEntity(
                        title = taskTitle,
                        category = TaskCategory.COLLECTION.name,
                        dueDateMillis = targetCal.timeInMillis,
                        isCompleted = taskItem.isTaskCompleted,
                        notes = taskItem.notes,
                        sourceSystem = SOURCE_SYSTEM,
                        sourceListId = taskItem.sourceListId,
                        sourceTaskId = taskItem.sourceTaskId,
                        sourceKey = remKey,
                        sourceContentHash = taskItem.contentHash,
                        lastSyncedAtMillis = now
                    )
                )
                localNewTasks++
            }
        }

        importBatchDao.upsertItemLog(
            ImportItemLogEntity(
                batchId = batchId,
                sourceSystem = SOURCE_SYSTEM,
                sourceKey = taskKey,
                contentHash = taskItem.contentHash,
                entityType = "TASK_LEASE",
                targetEntityId = leaseGroupId ?: primaryUnitId,
                status = if (anyUpdated) "UPDATED" else "IMPORTED",
                message = taskItem.rawTitle
            )
        )

        return TaskCommitOutcome(
            newUnits = localNewUnits,
            newTenants = localNewTenants,
            newLeaseGroups = newLeaseGroupsCount,
            newPayments = localNewPayments,
            newTasks = localNewTasks,
            leaseGroupId = leaseGroupId,
            primaryUnitId = primaryUnitId,
            primaryTenantId = primaryTenantId,
            allTenantIds = tenantIds,
            updated = anyUpdated
        )
    }

    private suspend fun commitPersonContactTask(
        batchId: Long,
        propertyId: Long?,
        taskItem: DraftTaskLeaseItem,
        taskKey: String,
        allowOverwriteManual: Boolean,
        now: Long
    ): TaskCommitOutcome {
        val resolvedUnitIds = if (propertyId != null && taskItem.unitNumbers.isNotEmpty()) {
            val unitsInProp = unitDao.getUnitsForPropertyOnce(propertyId)
            taskItem.unitNumbers.mapNotNull { uNum ->
                val norm = MicrosoftToDoParser.normalizeUnitComparable(uNum)
                unitsInProp.find { MicrosoftToDoParser.normalizeUnitComparable(it.unitNumber) == norm }?.id
            }
        } else emptyList()

        val (tenantIds, primaryTenantId, _, localNewTenants) = persistTaskPeople(
            propertyId = propertyId,
            unitIds = resolvedUnitIds,
            leaseGroupId = null,
            taskItem = taskItem,
            assignContractDetails = false,
            allowOverwriteManual = allowOverwriteManual,
            now = now
        )

        importBatchDao.upsertItemLog(
            ImportItemLogEntity(
                batchId = batchId,
                sourceSystem = SOURCE_SYSTEM,
                sourceKey = taskKey,
                contentHash = taskItem.contentHash,
                entityType = "PERSON_CONTACT",
                targetEntityId = primaryTenantId,
                status = "IMPORTED",
                message = taskItem.rawTitle
            )
        )

        return TaskCommitOutcome(
            newTenants = localNewTenants,
            primaryUnitId = resolvedUnitIds.firstOrNull(),
            primaryTenantId = primaryTenantId,
            allTenantIds = tenantIds
        )
    }

    private suspend fun commitMaintenanceOrExpenseTask(
        batchId: Long,
        propertyId: Long?,
        propertyName: String,
        taskItem: DraftTaskLeaseItem,
        taskKey: String,
        allowOverwriteManual: Boolean,
        now: Long
    ): TaskCommitOutcome {
        val unitEntity = if (propertyId != null && taskItem.unitNumbers.isNotEmpty()) {
            findUnitInProperty(propertyId, taskItem.unitNumbers.first())
        } else null

        val confirmedExpense = taskItem.expenseAmount
        var newExpenses = 0
        var newTasks = 0
        var updated = false
        var targetId: Long? = null

        if (confirmedExpense != null && confirmedExpense > 0.0) {
            val expKey = "exp:${taskItem.sourceListId}:${taskItem.sourceTaskId}"
            val existingExp = expenseDao.getBySourceKey(SOURCE_SYSTEM, expKey)
            val dateMillis = taskItem.dueDateMillis ?: now
            val expTitle = taskItem.expenseTitle.ifBlank { taskItem.rawTitle }
            targetId = if (existingExp != null) {
                if (allowOverwriteManual || !existingExp.isManuallyEdited) {
                    expenseDao.updateExpense(
                        existingExp.copy(
                            title = expTitle,
                            amount = confirmedExpense,
                            dateMillis = dateMillis,
                            notes = taskItem.notes,
                            sourceContentHash = taskItem.contentHash,
                            lastSyncedAtMillis = now
                        )
                    )
                    updated = true
                }
                existingExp.id
            } else {
                newExpenses++
                expenseDao.insertExpense(
                    ExpenseEntity(
                        title = expTitle,
                        category = ExpenseCategory.MAINTENANCE.name,
                        propertyId = propertyId,
                        propertyNameSnapshot = propertyName,
                        unitId = unitEntity?.id,
                        unitNumberSnapshot = unitEntity?.unitNumber ?: taskItem.unitNumbers.firstOrNull().orEmpty(),
                        amount = confirmedExpense,
                        dateMillis = dateMillis,
                        vendorName = taskItem.expenseVendor,
                        status = if (taskItem.hasExplicitPaymentProof || taskItem.isTaskCompleted) {
                            ExpenseStatus.PAID.name
                        } else {
                            ExpenseStatus.PENDING.name
                        },
                        notes = taskItem.notes,
                        sourceSystem = SOURCE_SYSTEM,
                        sourceListId = taskItem.sourceListId,
                        sourceTaskId = taskItem.sourceTaskId,
                        sourceKey = expKey,
                        sourceContentHash = taskItem.contentHash,
                        lastSyncedAtMillis = now
                    )
                )
            }
        } else {
            val maintTaskKey = "task:${taskItem.sourceListId}:${taskItem.sourceTaskId}"
            val existingTask = taskEventDao.getBySourceKey(SOURCE_SYSTEM, maintTaskKey)
            val dateMillis = taskItem.dueDateMillis ?: now
            targetId = if (existingTask != null) {
                if (allowOverwriteManual || !existingTask.isManuallyEdited) {
                    taskEventDao.updateTask(
                        existingTask.copy(
                            title = taskItem.rawTitle,
                            category = TaskCategory.MAINTENANCE.name,
                            dueDateMillis = dateMillis,
                            isCompleted = taskItem.isTaskCompleted,
                            notes = taskItem.notes,
                            sourceContentHash = taskItem.contentHash,
                            lastSyncedAtMillis = now
                        )
                    )
                    updated = true
                }
                existingTask.id
            } else {
                newTasks++
                taskEventDao.insertTask(
                    TaskEventEntity(
                        title = taskItem.rawTitle,
                        category = TaskCategory.MAINTENANCE.name,
                        dueDateMillis = dateMillis,
                        isCompleted = taskItem.isTaskCompleted,
                        notes = taskItem.notes,
                        sourceSystem = SOURCE_SYSTEM,
                        sourceListId = taskItem.sourceListId,
                        sourceTaskId = taskItem.sourceTaskId,
                        sourceKey = maintTaskKey,
                        sourceContentHash = taskItem.contentHash,
                        lastSyncedAtMillis = now
                    )
                )
            }
        }

        importBatchDao.upsertItemLog(
            ImportItemLogEntity(
                batchId = batchId,
                sourceSystem = SOURCE_SYSTEM,
                sourceKey = taskKey,
                contentHash = taskItem.contentHash,
                entityType = if (newExpenses > 0) "EXPENSE" else "MAINTENANCE_TASK",
                targetEntityId = targetId,
                status = if (updated) "UPDATED" else "IMPORTED",
                message = taskItem.rawTitle
            )
        )

        return TaskCommitOutcome(
            newExpenses = newExpenses,
            newTasks = newTasks,
            primaryUnitId = unitEntity?.id,
            updated = updated
        )
    }

    private suspend fun commitReminderTask(
        batchId: Long,
        propertyName: String,
        taskItem: DraftTaskLeaseItem,
        taskKey: String,
        allowOverwriteManual: Boolean,
        now: Long
    ): TaskCommitOutcome {
        val remKey = "task:${taskItem.sourceListId}:${taskItem.sourceTaskId}"
        val existingTask = taskEventDao.getBySourceKey(SOURCE_SYSTEM, remKey)
        val dateMillis = taskItem.dueDateMillis ?: now
        val prefix = if (propertyName.isNotBlank()) "$propertyName: " else ""
        val finalTitle = if (prefix.isNotBlank() && !taskItem.rawTitle.contains(propertyName)) {
            "$prefix${taskItem.rawTitle}"
        } else {
            taskItem.rawTitle
        }

        var newTasks = 0
        var updated = false
        val targetId = if (existingTask != null) {
            if (allowOverwriteManual || !existingTask.isManuallyEdited) {
                taskEventDao.updateTask(
                    existingTask.copy(
                        title = finalTitle,
                        dueDateMillis = dateMillis,
                        isCompleted = taskItem.isTaskCompleted,
                        notes = taskItem.notes,
                        sourceContentHash = taskItem.contentHash,
                        lastSyncedAtMillis = now
                    )
                )
                updated = true
            }
            existingTask.id
        } else {
            newTasks++
            taskEventDao.insertTask(
                TaskEventEntity(
                    title = finalTitle,
                    category = TaskCategory.GENERAL.name,
                    dueDateMillis = dateMillis,
                    isCompleted = taskItem.isTaskCompleted,
                    notes = taskItem.notes,
                    sourceSystem = SOURCE_SYSTEM,
                    sourceListId = taskItem.sourceListId,
                    sourceTaskId = taskItem.sourceTaskId,
                    sourceKey = remKey,
                    sourceContentHash = taskItem.contentHash,
                    lastSyncedAtMillis = now
                )
            )
        }

        importBatchDao.upsertItemLog(
            ImportItemLogEntity(
                batchId = batchId,
                sourceSystem = SOURCE_SYSTEM,
                sourceKey = taskKey,
                contentHash = taskItem.contentHash,
                entityType = "TASK_EVENT",
                targetEntityId = targetId,
                status = if (updated) "UPDATED" else "IMPORTED",
                message = taskItem.rawTitle
            )
        )

        return TaskCommitOutcome(newTasks = newTasks, updated = updated)
    }

    private suspend fun persistTaskPeople(
        propertyId: Long?,
        unitIds: List<Long>,
        leaseGroupId: Long?,
        taskItem: DraftTaskLeaseItem,
        assignContractDetails: Boolean,
        allowOverwriteManual: Boolean,
        now: Long
    ): PeoplePersistOutcome {
        val allTenants = tenantDao.getAllTenantsOnce()
        val primaryUnitId = unitIds.firstOrNull()
        val startMillis = taskItem.dueDateMillis ?: now
        val endCal = Calendar.getInstance().apply {
            timeInMillis = startMillis
            add(Calendar.YEAR, 1)
        }

        val tenantIds = mutableListOf<Long>()
        var primaryTenantId: Long? = null
        var primaryTenantName = ""
        var localNewTenants = 0

        for (person in taskItem.people) {
            if (person.conflictChoice == ConflictResolutionChoice.SKIP && person.matchedExistingTenantId != null) {
                continue
            }

            val normPhone = LeadAndTenantDedupHelper.normalizePhoneKey(person.primaryPhone)
            val normName = LeadAndTenantDedupHelper.normalizeNameKey(person.fullName)
            val personKey = "person:${normName.ifBlank { person.tempId }}:${normPhone.ifBlank { "nophone" }}"

            val matchedExisting = person.matchedExistingTenantId?.let { id ->
                allTenants.find { it.id == id } ?: tenantDao.getTenantById(id)
            } ?: tenantDao.getBySourceKey(SOURCE_SYSTEM, personKey)
                ?: findBestTenantMatch(person, allTenants)

            val resolvedTenantId = if (matchedExisting != null && person.conflictChoice != ConflictResolutionChoice.CREATE_NEW) {
                val canModify = allowOverwriteManual || !matchedExisting.isManuallyEdited
                if (canModify) {
                    tenantDao.updateTenant(
                        matchedExisting.copy(
                            primaryPhone = matchedExisting.primaryPhone.ifBlank { normPhone },
                            unitId = if (assignContractDetails && person.role != UnitPersonRole.OWNER) {
                                matchedExisting.unitId ?: primaryUnitId
                            } else matchedExisting.unitId,
                            propertyId = matchedExisting.propertyId ?: propertyId,
                            ejarContractNumber = if (assignContractDetails) {
                                matchedExisting.ejarContractNumber.ifBlank { taskItem.explicitEjarContractNumber }
                            } else matchedExisting.ejarContractNumber,
                            sourceSystem = matchedExisting.sourceSystem.ifBlank { SOURCE_SYSTEM },
                            sourceKey = matchedExisting.sourceKey ?: personKey,
                            lastSyncedAtMillis = now
                        )
                    )
                }
                matchedExisting.id
            } else {
                val isFormalTenant = assignContractDetails && person.role != UnitPersonRole.OWNER && person.role != UnitPersonRole.CONTACT_PERSON
                val inserted = tenantDao.insertTenant(
                    TenantEntity(
                        fullName = person.fullName,
                        primaryPhone = normPhone,
                        unitId = if (isFormalTenant) primaryUnitId else null,
                        propertyId = if (person.role != UnitPersonRole.OWNER) propertyId else propertyId,
                        leaseStartMillis = if (isFormalTenant) startMillis else 0L,
                        leaseEndMillis = if (isFormalTenant) endCal.timeInMillis else 0L,
                        rentAmount = if (isFormalTenant) (taskItem.rentAmount ?: 0.0) else 0.0,
                        paymentCycle = taskItem.paymentCycle.name,
                        ejarContractNumber = if (assignContractDetails) taskItem.explicitEjarContractNumber else "",
                        isActive = isFormalTenant,
                        notes = buildTenantImportNotes(taskItem, person),
                        sourceSystem = SOURCE_SYSTEM,
                        sourceListId = taskItem.sourceListId,
                        sourceTaskId = taskItem.sourceTaskId,
                        sourceKey = if (person.conflictChoice == ConflictResolutionChoice.CREATE_NEW) {
                            "${personKey}:${taskItem.sourceTaskId}"
                        } else personKey,
                        sourceContentHash = taskItem.contentHash,
                        lastSyncedAtMillis = now
                    )
                )
                localNewTenants++
                inserted
            }

            tenantIds.add(resolvedTenantId)
            if (person.isPrimaryContact || primaryTenantId == null) {
                primaryTenantId = resolvedTenantId
                primaryTenantName = person.fullName
            }

            if (unitIds.isEmpty()) {
                val roleKey = "role:${taskItem.sourceListId}:${taskItem.sourceTaskId}:${resolvedTenantId}:0"
                val existingRole = personUnitRoleDao.getBySourceKey(SOURCE_SYSTEM, roleKey)
                personUnitRoleDao.insertRole(
                    PersonUnitRoleEntity(
                        id = existingRole?.id ?: 0L,
                        tenantId = resolvedTenantId,
                        unitId = null,
                        leaseGroupId = leaseGroupId,
                        role = person.role.name,
                        isPrimaryContact = person.isPrimaryContact,
                        whatsappLink = person.whatsappLink,
                        phoneOverride = normPhone,
                        notes = person.notes,
                        sourceSystem = SOURCE_SYSTEM,
                        sourceTaskId = taskItem.sourceTaskId,
                        sourceKey = roleKey
                    )
                )
            } else {
                for (uId in unitIds) {
                    val roleKey = "role:${taskItem.sourceListId}:${taskItem.sourceTaskId}:${resolvedTenantId}:$uId"
                    val existingRole = personUnitRoleDao.getBySourceKey(SOURCE_SYSTEM, roleKey)
                    personUnitRoleDao.insertRole(
                        PersonUnitRoleEntity(
                            id = existingRole?.id ?: 0L,
                            tenantId = resolvedTenantId,
                            unitId = uId,
                            leaseGroupId = leaseGroupId,
                            role = person.role.name,
                            isPrimaryContact = person.isPrimaryContact,
                            whatsappLink = person.whatsappLink,
                            phoneOverride = normPhone,
                            notes = person.notes,
                            sourceSystem = SOURCE_SYSTEM,
                            sourceTaskId = taskItem.sourceTaskId,
                            sourceKey = roleKey
                        )
                    )
                }
            }
        }

        return PeoplePersistOutcome(tenantIds, primaryTenantId, primaryTenantName, localNewTenants)
    }

    private fun findBestTenantMatch(person: DraftPersonItem, existingTenants: List<TenantEntity>): TenantEntity? {
        val normPhone = LeadAndTenantDedupHelper.normalizePhoneKey(person.primaryPhone)
        if (normPhone.isNotBlank()) {
            val dup = LeadAndTenantDedupHelper.findDuplicateTenant(
                primaryPhone = normPhone,
                existingTenants = existingTenants
            )?.first
            if (dup != null) return dup
        }
        val normName = LeadAndTenantDedupHelper.normalizeNameKey(person.fullName)
        if (normName.isBlank()) return null
        return existingTenants.find { LeadAndTenantDedupHelper.normalizeNameKey(it.fullName) == normName }
    }

    private suspend fun findUnitInProperty(propertyId: Long, rawUnitNum: String): UnitEntity? {
        val norm = MicrosoftToDoParser.normalizeUnitComparable(rawUnitNum)
        return unitDao.getUnitsForPropertyOnce(propertyId).find {
            MicrosoftToDoParser.normalizeUnitComparable(it.unitNumber) == norm
        }
    }

    private suspend fun linkVerifiedAttachmentToTenants(
        attachment: com.example.data.local.ImportedAttachmentEntity,
        category: DraftAttachmentCategory,
        tenantIds: List<Long>
    ) {
        if (attachment.localPath.isBlank() || tenantIds.isEmpty()) return
        for (tid in tenantIds) {
            val t = tenantDao.getTenantById(tid) ?: continue
            val updated = when (category) {
                DraftAttachmentCategory.ID_DOCUMENT ->
                    if (t.idDocumentPath.isBlank()) t.copy(idDocumentPath = attachment.localPath) else t
                DraftAttachmentCategory.CONTRACT ->
                    if (t.contractDocumentPath.isBlank()) {
                        t.copy(contractDocumentPath = attachment.localPath, contractDocumentMime = attachment.mimeType)
                    } else t
                DraftAttachmentCategory.GENERAL -> {
                    val entry = "${attachment.localPath}|${attachment.mimeType}"
                    val alreadyLinked = t.extraDocumentsJoined.split(";;").any {
                        it.startsWith(attachment.localPath)
                    }
                    if (alreadyLinked) t else {
                        val joined = listOf(t.extraDocumentsJoined, entry).filter { it.isNotBlank() }.joinToString(";;")
                        t.copy(extraDocumentsJoined = joined)
                    }
                }
            }
            if (updated != t) {
                tenantDao.updateTenant(updated)
            }
        }
    }

    private fun buildTenantImportNotes(taskItem: DraftTaskLeaseItem, person: DraftPersonItem): String {
        val parts = mutableListOf<String>()
        parts.add("مستورد من Microsoft To Do")
        if (person.role == UnitPersonRole.OWNER) parts.add("الصفة: مالك")
        if (person.whatsappLink.isNotBlank()) parts.add("WhatsApp: ${person.whatsappLink}")
        if (taskItem.extraLinks.isNotEmpty()) parts.add("روابط: ${taskItem.extraLinks.joinToString(", ")}")
        if (taskItem.needsReview) parts.add("يحتاج مراجعة: ${taskItem.reviewReasonsAr.joinToString(" • ")}")
        return parts.joinToString("\n")
    }

    private fun computeNextDueDate(dueDayOfMonth: Int?, dueMonthOfYear: Int?): Long {
        val cal = Calendar.getInstance()
        if (dueMonthOfYear != null) {
            cal.set(Calendar.MONTH, (dueMonthOfYear - 1).coerceIn(0, 11))
        }
        if (dueDayOfMonth != null) {
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, dueDayOfMonth.coerceIn(1, maxDay))
        }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun encodeCheckpoint(lastListId: String, lastTaskId: String): String {
        return JSONObject().apply {
            put("lastListId", lastListId)
            put("lastTaskId", lastTaskId)
            put("updatedAt", System.currentTimeMillis())
        }.toString()
    }

    private data class PropertyResolveOutcome(
        val propertyId: Long?,
        val created: Boolean,
        val updated: Boolean,
        val skipped: Boolean
    )

    private data class PeoplePersistOutcome(
        val allTenantIds: List<Long>,
        val primaryTenantId: Long?,
        val primaryTenantName: String,
        val newTenantsCount: Int
    )

    private data class TaskCommitOutcome(
        val newUnits: Int = 0,
        val newTenants: Int = 0,
        val newLeaseGroups: Int = 0,
        val newPayments: Int = 0,
        val newExpenses: Int = 0,
        val newTasks: Int = 0,
        val leaseGroupId: Long? = null,
        val primaryUnitId: Long? = null,
        val primaryTenantId: Long? = null,
        val allTenantIds: List<Long> = emptyList(),
        val updated: Boolean = false,
        val skipped: Boolean = false
    )

    companion object {
        const val SOURCE_SYSTEM = "MICROSOFT_TODO"
    }
}
