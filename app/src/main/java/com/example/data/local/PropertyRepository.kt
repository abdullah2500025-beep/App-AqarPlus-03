package com.example.data.local

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.annotation.VisibleForTesting
import androidx.room.withTransaction
import com.example.domain.payments.CashCreditProofResolver
import com.example.domain.payments.CollectionAllocationEngine
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.CollectionRequest
import com.example.domain.payments.CollectionOutcome
import com.example.domain.payments.ContractScheduleLifecycleEngine
import com.example.domain.payments.CustomInstallmentSpec
import com.example.domain.payments.FifoCarryoverEngine
import com.example.domain.payments.FifoCarryoverPlan
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentScheduleGenerator
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.LegacyReconciliationPlan
import com.example.domain.payments.LegacyScheduleReconciler
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.OverpaymentHandlingPolicy
import com.example.domain.payments.PartialFinalInstallmentPolicy
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.PortfolioCollectionMetrics
import com.example.domain.payments.ReceiptProvenance
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.ScheduleAmountMode
import com.example.domain.payments.ScheduleGenerationRequest
import com.example.domain.payments.ScheduleModificationOutcome
import com.example.domain.payments.TimeStatusRefreshHelper
import com.example.forms.AttachmentHelper
import com.example.forms.DraftApprovalResult
import com.example.forms.DraftManager
import com.example.forms.DraftUpsertRequest
import com.example.localization.localizedLabel
import com.example.notifications.NotificationPlanner
import com.example.security.PinChangeOutcome
import com.example.security.PinVerifyOutcome
import com.example.storage.BatchOptimizationReport
import com.example.storage.FileOptimizationEngine
import com.example.storage.LocalFileCryptoEngine
import com.example.storage.OrphanFileCandidate
import com.example.storage.StorageOptimizationStats
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

data class CustomScheduleDraft(
    val id: Long = 0,
    val dueDateMillis: Long,
    val amount: Double,
    val label: String
)

data class PropertySaveResult(
    val propertyId: Long,
    val generatedUnitsCount: Int
)

sealed class UnitSaveResult {
    data class Success(val unitId: Long) : UnitSaveResult()
    data class DuplicateNumber(val unitNumber: String) : UnitSaveResult()
}

sealed class TenantSaveResult {
    data class Success(val tenantId: Long) : TenantSaveResult()
    data class DuplicateTenant(val existingTenant: TenantEntity, val reason: String) : TenantSaveResult()
}

sealed class LeadSaveResult {
    data class Success(val leadId: Long) : LeadSaveResult()
    data class ValidationError(val message: String) : LeadSaveResult()
    data class DuplicateLead(val existingLead: MarketingLeadEntity, val reason: String) : LeadSaveResult()
    data class AlreadyApprovedLocked(val lead: MarketingLeadEntity) : LeadSaveResult()
}

sealed class LeadApprovalResult {
    data class Success(
        val leadId: Long,
        val tenantId: Long,
        val unitId: Long,
        val unitNumber: String,
        val propertyName: String
    ) : LeadApprovalResult()

    data class ValidationError(val message: String) : LeadApprovalResult()
    data class DuplicateLead(val existingLead: MarketingLeadEntity, val reason: String) : LeadApprovalResult()
    data class DuplicateTenant(val existingTenant: TenantEntity, val reason: String) : LeadApprovalResult()
    data class AlreadyApproved(val lead: MarketingLeadEntity) : LeadApprovalResult()
    data class UnitNotAvailable(val unit: UnitEntity?, val reason: String) : LeadApprovalResult()
}

data class CopiedMediaItem(
    val filePath: String,
    val mimeType: String,
    val displayName: String,
    val isVideo: Boolean
)

data class FailedMediaPick(
    val displayName: String,
    val reason: String
)

data class MediaBatchCopyResult(
    val copiedItems: List<CopiedMediaItem>,
    val failedItems: List<FailedMediaPick>
)

data class LegacyBondReclassificationReport(
    val scannedCount: Int = 0,
    val reclassifiedCount: Int = 0,
    val clearedCodeCount: Int = 0,
    val preservedAmbiguousCount: Int = 0
)

sealed interface ContactExportTemplateDeleteResult {
    data object Deleted : ContactExportTemplateDeleteResult
    data object CannotDeleteDefault : ContactExportTemplateDeleteResult
    data object NotFound : ContactExportTemplateDeleteResult
}

class PropertyRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsDataStore: SettingsDataStore
) {
    private val propertyDao = database.propertyDao()
    private val unitDao = database.unitDao()
    private val tenantDao = database.tenantDao()
    private val customScheduleDao = database.customScheduleDao()
    private val paymentDao = database.paymentDao()
    private val expenseDao = database.expenseDao()
    private val marketingOfferDao = database.marketingOfferDao()
    private val marketingLeadDao = database.marketingLeadDao()
    private val taskEventDao = database.taskEventDao()
    private val communicationTemplateDao = database.communicationTemplateDao()
    private val contactExportTemplateDao = database.contactExportTemplateDao()
    private val userAccountDao = database.userAccountDao()
    private val notificationLogDao = database.notificationLogDao()
    private val leaseGroupDao = database.leaseGroupDao()
    private val personUnitRoleDao = database.personUnitRoleDao()
    private val importedAttachmentDao = database.importedAttachmentDao()
    private val importBatchDao = database.importBatchDao()
    private val formDraftDao = database.formDraftDao()
    private val paymentScheduleDao = database.paymentScheduleDao()
    private val scheduledInstallmentDao = database.scheduledInstallmentDao()
    private val paymentCollectionDao = database.paymentCollectionDao()
    private val contractScheduleAuditDao = database.contractScheduleAuditDao()
    private val legalActionDao = database.legalActionDao()
    private val legalActionEventDao = database.legalActionEventDao()
    private val receiptSeq = AtomicInteger(0)

    @VisibleForTesting
    internal var midRestoreFailureHook: (() -> Unit)? = null

    val properties: Flow<List<PropertyEntity>> = propertyDao.getAllProperties()
    val units: Flow<List<UnitEntity>> = unitDao.getAllUnits()
    val tenants: Flow<List<TenantEntity>> = tenantDao.getAllTenants()
    val customSchedules: Flow<List<CustomScheduleItemEntity>> = customScheduleDao.getAllSchedules()
    val payments: Flow<List<PaymentEntity>> = paymentDao.getAllPayments()
    val expenses: Flow<List<ExpenseEntity>> = expenseDao.getAllExpenses()
    val marketingOffers: Flow<List<MarketingOfferEntity>> = marketingOfferDao.getAllOffers()
    val marketingLeads: Flow<List<MarketingLeadEntity>> = marketingLeadDao.getAllLeads()
    val tasks: Flow<List<TaskEventEntity>> = taskEventDao.getAllTasks()
    val communicationTemplates: Flow<List<CommunicationTemplateEntity>> = communicationTemplateDao.getAllTemplates()
    val contactExportTemplates: Flow<List<ContactExportTemplateEntity>> = contactExportTemplateDao.getAllTemplates()
    val userAccounts: Flow<List<UserAccountEntity>> = userAccountDao.getAllUsers()
    val notificationLogs: Flow<List<NotificationLogEntity>> = notificationLogDao.getVisibleLogs()
    val leaseGroups: Flow<List<LeaseGroupEntity>> = leaseGroupDao.getAllLeaseGroups()
    val leaseGroupUnits: Flow<List<LeaseGroupUnitCrossRef>> = leaseGroupDao.getAllLeaseGroupUnits()
    val personUnitRoles: Flow<List<PersonUnitRoleEntity>> = personUnitRoleDao.getAllRoles()
    val importedAttachments: Flow<List<ImportedAttachmentEntity>> = importedAttachmentDao.getAllAttachments()
    val importBatches: Flow<List<ImportBatchEntity>> = importBatchDao.getAllBatches()
    val importItemLogs: Flow<List<ImportItemLogEntity>> = importBatchDao.getAllItemLogs()
    val activeDrafts: Flow<List<FormDraftEntity>> = formDraftDao.getActiveDrafts()
    val paymentSchedules: Flow<List<PaymentScheduleEntity>> = paymentScheduleDao.getAllSchedules()
    val scheduledInstallments: Flow<List<ScheduledInstallmentEntity>> = scheduledInstallmentDao.getAllInstallments()
    val paymentCollectionTransactions: Flow<List<PaymentCollectionTransactionEntity>> = paymentCollectionDao.getAllCollections()
    val contractScheduleAuditLogs: Flow<List<ContractScheduleAuditLogEntity>> = contractScheduleAuditDao.getAllAuditLogs()
    val legalActions: Flow<List<LegalActionEntity>> = legalActionDao.getAllLegalActions()
    val legalActionEvents: Flow<List<LegalActionEventEntity>> = legalActionEventDao.getAllEvents()
    val companySettings: Flow<CompanySettings> = settingsDataStore.settingsFlow
    val securityState: Flow<SecuritySettingsLoadResult> = settingsDataStore.securityStateFlow

    suspend fun readSecurityStateOnce(): SecuritySettingsLoadResult = settingsDataStore.readSecurityStateOnce()
    fun triggerSecurityReload() = settingsDataStore.triggerSecurityReload()

    suspend fun getPaymentSchedulesOnce(): List<PaymentScheduleEntity> = paymentScheduleDao.getAllSchedulesOnce()
    suspend fun getScheduledInstallmentsOnce(): List<ScheduledInstallmentEntity> = scheduledInstallmentDao.getAllInstallmentsOnce()
    suspend fun getPaymentCollectionTransactionsOnce(): List<PaymentCollectionTransactionEntity> = paymentCollectionDao.getAllCollectionsOnce()
    suspend fun getContractScheduleAuditLogsOnce(): List<ContractScheduleAuditLogEntity> = contractScheduleAuditDao.getAllAuditLogsOnce()
    suspend fun getLegalActionsOnce(): List<LegalActionEntity> = legalActionDao.getAllLegalActionsOnce()
    suspend fun getLegalActionEventsOnce(): List<LegalActionEventEntity> = legalActionEventDao.getAllEventsOnce()

    private class DraftAlreadyApprovedException(val convertedEntityId: Long?) : RuntimeException()

    suspend fun getActiveDraftsOnce(): List<FormDraftEntity> = formDraftDao.getActiveDraftsOnce()

    suspend fun getDraftById(id: Long): FormDraftEntity? = formDraftDao.getDraftByIdOnce(id)

    suspend fun getDraftByUuid(uuid: String): FormDraftEntity? = formDraftDao.getDraftByUuidOnce(uuid)

    suspend fun upsertFormDraft(request: DraftUpsertRequest): FormDraftEntity {
        return database.withTransaction {
            val existing = when {
                request.draftId != null && request.draftId > 0L -> formDraftDao.getDraftByIdOnce(request.draftId)
                request.draftUuid.isNotBlank() -> formDraftDao.getDraftByUuidOnce(request.draftUuid)
                else -> null
            }
            if (existing != null && existing.status == "APPROVED") {
                return@withTransaction existing
            }
            val candidate = DraftManager.toEntity(request = request, existing = existing)
            val savedId = if (existing == null || existing.id == 0L) {
                formDraftDao.insertDraft(candidate)
            } else {
                formDraftDao.updateDraft(candidate)
                existing.id
            }
            candidate.copy(id = savedId)
        }
    }

    suspend fun deleteFormDraft(draftId: Long) {
        formDraftDao.deleteDraftById(draftId)
    }

    suspend fun approveExpenseDraft(
        draftId: Long?,
        draftUuid: String?,
        expense: ExpenseEntity
    ): DraftApprovalResult<Long> {
        return try {
            database.withTransaction {
                val draft = when {
                    draftId != null && draftId > 0L -> formDraftDao.getDraftByIdOnce(draftId)
                    !draftUuid.isNullOrBlank() -> formDraftDao.getDraftByUuidOnce(draftUuid)
                    else -> null
                }
                if (draft != null && draft.status == "APPROVED") {
                    return@withTransaction DraftApprovalResult.AlreadyApproved(draft.convertedEntityId)
                }

                val savedExpenseId = saveExpense(expense)
                if (draft != null) {
                    val now = System.currentTimeMillis()
                    val updatedRows = formDraftDao.markDraftApprovedIfPending(
                        draftId = draft.id,
                        convertedEntityId = savedExpenseId,
                        approvedAtMillis = now
                    )
                    if (updatedRows != 1) {
                        throw DraftAlreadyApprovedException(draft.convertedEntityId)
                    }
                }
                DraftApprovalResult.Approved(
                    data = savedExpenseId,
                    convertedEntityId = savedExpenseId,
                    draftId = draft?.id
                )
            }
        } catch (already: DraftAlreadyApprovedException) {
            DraftApprovalResult.AlreadyApproved(already.convertedEntityId)
        }
    }

    suspend fun approvePropertyDraft(
        draftId: Long?,
        draftUuid: String?,
        property: PropertyEntity,
        autoGenerateUnits: Boolean,
        defaultRentAmount: Double,
        defaultRentBasis: RentBasis
    ): DraftApprovalResult<PropertySaveResult> {
        return try {
            database.withTransaction {
                val draft = when {
                    draftId != null && draftId > 0L -> formDraftDao.getDraftByIdOnce(draftId)
                    !draftUuid.isNullOrBlank() -> formDraftDao.getDraftByUuidOnce(draftUuid)
                    else -> null
                }
                if (draft != null && draft.status == "APPROVED") {
                    return@withTransaction DraftApprovalResult.AlreadyApproved(draft.convertedEntityId)
                }

                val saveResult = savePropertyWithUnits(
                    property = property,
                    autoGenerateUnits = autoGenerateUnits,
                    defaultRentAmount = defaultRentAmount,
                    defaultRentBasis = defaultRentBasis
                )
                if (draft != null) {
                    val now = System.currentTimeMillis()
                    val updatedRows = formDraftDao.markDraftApprovedIfPending(
                        draftId = draft.id,
                        convertedEntityId = saveResult.propertyId,
                        approvedAtMillis = now
                    )
                    if (updatedRows != 1) {
                        throw DraftAlreadyApprovedException(draft.convertedEntityId)
                    }
                }
                DraftApprovalResult.Approved(
                    data = saveResult,
                    convertedEntityId = saveResult.propertyId,
                    draftId = draft?.id
                )
            }
        } catch (already: DraftAlreadyApprovedException) {
            DraftApprovalResult.AlreadyApproved(already.convertedEntityId)
        }
    }

    suspend fun savePropertyWithUnits(
        property: PropertyEntity,
        autoGenerateUnits: Boolean = property.id == 0L,
        defaultRentAmount: Double = 0.0,
        defaultRentBasis: RentBasis = RentBasis.ANNUAL
    ): PropertySaveResult {
        return database.withTransaction {
            val cleanCity = property.city.trim()
            val cleanDistrict = property.district.trim()
            val resolvedLocation = PropertyEntity.composeLocation(
                city = cleanCity,
                district = cleanDistrict,
                fallbackLocation = property.location
            )
            val (resolvedCity, resolvedDistrict) = if (cleanCity.isNotBlank() || cleanDistrict.isNotBlank()) {
                cleanCity to cleanDistrict
            } else {
                PropertyEntity.splitLocation(resolvedLocation)
            }
            val normalizedProperty = property.copy(
                name = property.name.trim(),
                location = resolvedLocation,
                city = resolvedCity,
                district = resolvedDistrict,
                floorsCount = property.floorsCount.coerceIn(1, 200),
                expectedUnitsCount = property.expectedUnitsCount.coerceIn(1, 2000)
            )
            val existingProp = if (normalizedProperty.id != 0L) propertyDao.getPropertyById(normalizedProperty.id) else null
            val effectiveProperty = when {
                normalizedProperty.id != 0L && existingProp == null -> {
                    normalizedProperty.copy(id = 0L)
                }
                existingProp != null -> {
                    val preservedNotes = normalizedProperty.notes.ifBlank { existingProp.notes }
                    if (existingProp.sourceSystem == "MICROSOFT_TODO") {
                        normalizedProperty.copy(
                            notes = preservedNotes,
                            createdAt = existingProp.createdAt,
                            sourceSystem = existingProp.sourceSystem,
                            sourceListId = existingProp.sourceListId,
                            sourceKey = existingProp.sourceKey,
                            sourceContentHash = existingProp.sourceContentHash,
                            lastSyncedAtMillis = existingProp.lastSyncedAtMillis,
                            isManuallyEdited = true
                        )
                    } else {
                        normalizedProperty.copy(
                            notes = preservedNotes,
                            createdAt = existingProp.createdAt
                        )
                    }
                }
                else -> normalizedProperty
            }
            val savedPropId = if (effectiveProperty.id == 0L) {
                propertyDao.insertProperty(effectiveProperty)
            } else {
                propertyDao.updateProperty(effectiveProperty)
                effectiveProperty.id
            }

            var generatedCount = 0
            if (autoGenerateUnits) {
                val existingUnits = unitDao.getUnitsForPropertyOnce(savedPropId)
                val existingNumbers = existingUnits.map { it.unitNumber }
                val newUnits = UnitNumberingHelper.generateOrganizedUnits(
                    propertyId = savedPropId,
                    propertyType = normalizedProperty.typeEnum,
                    floorsCount = normalizedProperty.floorsCount,
                    targetTotalUnits = normalizedProperty.expectedUnitsCount,
                    existingUnitNumbers = existingNumbers,
                    defaultRentAmount = defaultRentAmount,
                    defaultRentBasis = defaultRentBasis,
                    numberingStyle = normalizedProperty.numberingStyleEnum,
                    floorUnitCounts = normalizedProperty.parsedFloorUnitCounts(),
                    existingUnits = existingUnits
                )
                if (newUnits.isNotEmpty()) {
                    unitDao.insertUnits(newUnits)
                    generatedCount = newUnits.size
                }
            }
            PropertySaveResult(propertyId = savedPropId, generatedUnitsCount = generatedCount)
        }
    }

    suspend fun saveProperty(property: PropertyEntity): Long {
        return savePropertyWithUnits(
            property = property,
            autoGenerateUnits = property.id == 0L
        ).propertyId
    }

    suspend fun refreshTimeDependentStatuses(nowMillis: Long = System.currentTimeMillis()): Int {
        return TimeStatusRefreshHelper.refreshTimeDependentStatuses(database, nowMillis)
    }

    private suspend fun stripDeletedPaymentIdsFromLegalActionsLocked(deletedPaymentIds: Set<Long>) {
        if (deletedPaymentIds.isEmpty()) return
        val actions = legalActionDao.getAllLegalActionsOnce()
        for (action in actions) {
            val currentIds = action.linkedPaymentIds
            if (currentIds.any { it in deletedPaymentIds }) {
                val updatedIds = currentIds.filterNot { it in deletedPaymentIds }.joinToString(",")
                legalActionDao.updateLegalAction(
                    action.copy(
                        linkedPaymentIdsJoined = updatedIds,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun deleteProperty(property: PropertyEntity) {
        deletePropertyCollectingNotificationPrefixes(property)
    }

    suspend fun deletePropertyCollectingNotificationPrefixes(property: PropertyEntity): List<String> {
        return database.withTransaction {
            val prefixes = mutableListOf<String>()
            val propUnits = unitDao.getUnitsForPropertyOnce(property.id)
            val propUnitIds = propUnits.map { it.id }.toSet()
            propUnitIds.forEach { uid -> prefixes.add("unit_maint_${uid}_") }

            val allPayments = paymentDao.getAllPaymentsOnce()
            val affectedPayments = allPayments.filter { p ->
                p.propertyId == property.id || (p.unitId != null && p.unitId in propUnitIds)
            }
            val deletedUnpaidPaymentIds = mutableSetOf<Long>()
            for (pay in affectedPayments) {
                prefixes.add("pay_upcoming_${pay.id}_")
                prefixes.add("pay_due_${pay.id}_")
                prefixes.add("pay_overdue_${pay.id}_")
                if (pay.isUnpaidOpen) {
                    deletedUnpaidPaymentIds.add(pay.id)
                    paymentDao.deletePayment(pay)
                } else {
                    paymentDao.updatePayment(pay.copy(propertyId = null, unitId = null))
                }
            }
            stripDeletedPaymentIdsFromLegalActionsLocked(deletedUnpaidPaymentIds)

            expenseDao.getAllExpensesOnce()
                .filter { it.propertyId == property.id || (it.unitId != null && it.unitId in propUnitIds) }
                .forEach { exp -> prefixes.add("expense_${exp.id}_") }

            val allTenants = tenantDao.getAllTenantsOnce()
            for (tenant in allTenants) {
                val referencesProperty = tenant.propertyId == property.id
                val referencesDeletedUnit = tenant.allUnitIds.any { it in propUnitIds }
                if (!referencesProperty && !referencesDeletedUnit) continue

                val survivingUnits = tenant.allUnitIds
                    .filter { it !in propUnitIds }
                    .mapNotNull { uid -> unitDao.getUnitById(uid)?.takeIf { it.propertyId != property.id } }
                if (survivingUnits.isNotEmpty()) {
                    val nextPrimary = survivingUnits.first()
                    tenantDao.updateTenant(
                        tenant.copy(
                            unitId = nextPrimary.id,
                            propertyId = nextPrimary.propertyId,
                            linkedUnitIdsJoined = TenantEntity.encodeLinkedUnitIds(
                                unitIds = survivingUnits.map { it.id },
                                vatMode = tenant.vatMode,
                                vatRatePercent = tenant.customVatRatePercent
                            )
                        )
                    )
                } else {
                    prefixes.add("contract_${tenant.id}_")
                    prefixes.add("contract_expired_${tenant.id}_")
                    tenantDao.updateTenant(
                        tenant.copy(
                            propertyId = null,
                            unitId = null,
                            linkedUnitIdsJoined = TenantEntity.encodeLinkedUnitIds(
                                unitIds = emptyList(),
                                vatMode = tenant.vatMode,
                                vatRatePercent = tenant.customVatRatePercent
                            ),
                            isActive = false
                        )
                    )
                }
            }

            leaseGroupDao.getGroupIdsForPropertyOnce(property.id).forEach { groupId ->
                leaseGroupDao.deleteCrossRefsForGroup(groupId)
            }
            leaseGroupDao.deleteGroupsForProperty(property.id)
            propUnitIds.forEach { uid ->
                val crossRefs = leaseGroupDao.getCrossRefsForUnitOnce(uid)
                leaseGroupDao.deleteCrossRefsForUnit(uid)
                crossRefs.map { it.leaseGroupId }.distinct().forEach { gid ->
                    if (leaseGroupDao.countCrossRefsForGroupOnce(gid) == 0) {
                        leaseGroupDao.deleteById(gid)
                    }
                }
            }

            val propertyInstallments = scheduledInstallmentDao.getAllInstallmentsOnce()
                .filter { it.propertyId == property.id || (it.unitId != null && it.unitId in propUnitIds) }
            for (inst in propertyInstallments) {
                val txCount = paymentCollectionDao.countAnyForInstallmentOnce(inst.id)
                if (inst.collectedHalalas == 0L && inst.status != InstallmentStatus.PAID.name && txCount == 0) {
                    paymentDao.clearInstallmentReference(inst.id)
                    scheduledInstallmentDao.deleteById(inst.id)
                } else {
                    scheduledInstallmentDao.updateInstallment(inst.copy(propertyId = null, unitId = null))
                }
            }

            paymentCollectionDao.clearPropertyAndUnitForProperty(property.id)
            propUnitIds.forEach { uid -> paymentCollectionDao.clearUnitReference(uid) }

            val affectedSchedules = paymentScheduleDao.getAllSchedulesOnce()
                .filter { it.propertyId == property.id || (it.unitId != null && it.unitId in propUnitIds) }
            for (schedule in affectedSchedules) {
                if (paymentScheduleDao.countInstallmentsForScheduleOnce(schedule.id) == 0) {
                    paymentScheduleDao.deleteById(schedule.id)
                } else {
                    paymentScheduleDao.updateSchedule(
                        schedule.copy(
                            propertyId = if (schedule.propertyId == property.id) null else schedule.propertyId,
                            unitId = if (schedule.unitId in propUnitIds) null else schedule.unitId,
                            isActive = false
                        )
                    )
                }
            }

            expenseDao.clearPropertyAndUnitForProperty(property.id)
            legalActionDao.clearPropertyAndUnitForProperty(property.id)
            marketingOfferDao.clearPropertyAndUnitForProperty(property.id)
            marketingLeadDao.clearPropertyAndUnitForProperty(property.id)
            importedAttachmentDao.clearPropertyAndUnitForProperty(property.id)
            propUnitIds.forEach { uid ->
                expenseDao.clearUnitReference(uid)
                legalActionDao.clearUnitReference(uid)
                marketingOfferDao.clearUnitReference(uid)
                marketingLeadDao.clearDesiredUnitReference(uid)
                marketingLeadDao.clearApprovedUnitReference(uid)
                importedAttachmentDao.clearUnitReference(uid)
                personUnitRoleDao.clearUnitReference(uid)
            }

            propertyDao.deleteProperty(property)
            prefixes.distinct()
        }
    }

    suspend fun saveUnitChecked(unit: UnitEntity): UnitSaveResult {
        return database.withTransaction {
            val cleanedNumber = unit.unitNumber.trim()
            val candidateKey = UnitNumberingHelper.normalizeUnitKey(cleanedNumber)
            val siblings = unitDao.getUnitsForPropertyOnce(unit.propertyId)
            val hasDuplicate = candidateKey.isBlank() || siblings.any { sibling ->
                sibling.id != unit.id && UnitNumberingHelper.normalizeUnitKey(sibling.unitNumber) == candidateKey
            }
            if (hasDuplicate) {
                UnitSaveResult.DuplicateNumber(cleanedNumber)
            } else {
                val normalizedUnit = unit.copy(
                    unitNumber = cleanedNumber,
                    floor = unit.floor.trim().ifBlank { "الأول" },
                    rentAmount = unit.rentAmount.coerceAtLeast(0.0),
                    notes = unit.notes.trim()
                )
                val existingUnit = if (normalizedUnit.id != 0L) unitDao.getUnitById(normalizedUnit.id) else null
                val effectiveUnit = if (existingUnit != null && existingUnit.sourceSystem == "MICROSOFT_TODO") {
                    normalizedUnit.copy(
                        sourceSystem = existingUnit.sourceSystem,
                        sourceListId = existingUnit.sourceListId,
                        sourceTaskId = existingUnit.sourceTaskId,
                        sourceKey = existingUnit.sourceKey,
                        sourceContentHash = existingUnit.sourceContentHash,
                        lastSyncedAtMillis = existingUnit.lastSyncedAtMillis,
                        isManuallyEdited = true
                    )
                } else {
                    normalizedUnit
                }
                val savedId = if (effectiveUnit.id == 0L) {
                    unitDao.insertUnit(effectiveUnit)
                } else {
                    unitDao.updateUnit(effectiveUnit)
                    effectiveUnit.id
                }
                UnitSaveResult.Success(savedId)
            }
        }
    }

    suspend fun saveUnit(unit: UnitEntity): Long {
        return when (val result = saveUnitChecked(unit)) {
            is UnitSaveResult.Success -> result.unitId
            is UnitSaveResult.DuplicateNumber ->
                throw IllegalStateException("Duplicate unit number: ${result.unitNumber}")
        }
    }

    suspend fun updateUnitStatus(unitId: Long, newStatus: UnitStatus) {
        unitDao.updateUnitStatus(unitId, newStatus.name)
    }

    suspend fun deleteUnit(unit: UnitEntity) {
        deleteUnitCollectingNotificationPrefixes(unit)
    }

    suspend fun deleteUnitCollectingNotificationPrefixes(unit: UnitEntity): List<String> {
        return database.withTransaction {
            val prefixes = mutableListOf("unit_maint_${unit.id}_")

            val allTenants = tenantDao.getAllTenantsOnce()
            for (tenant in allTenants) {
                val holdsUnit = tenant.unitId == unit.id || unit.id in tenant.allUnitIds
                if (!holdsUnit) continue

                val remainingUnitIds = tenant.allUnitIds.filter { it != unit.id }
                if (remainingUnitIds.isNotEmpty()) {
                    val nextPrimaryId = remainingUnitIds.first()
                    val nextPrimaryUnit = unitDao.getUnitById(nextPrimaryId)
                    tenantDao.updateTenant(
                        tenant.copy(
                            unitId = nextPrimaryId,
                            propertyId = nextPrimaryUnit?.propertyId ?: tenant.propertyId,
                            linkedUnitIdsJoined = TenantEntity.encodeLinkedUnitIds(
                                unitIds = remainingUnitIds,
                                vatMode = tenant.vatMode,
                                vatRatePercent = tenant.customVatRatePercent
                            )
                        )
                    )
                } else {
                    prefixes.add("contract_${tenant.id}_")
                    prefixes.add("contract_expired_${tenant.id}_")
                    tenantDao.updateTenant(
                        tenant.copy(
                            unitId = null,
                            linkedUnitIdsJoined = TenantEntity.encodeLinkedUnitIds(
                                unitIds = emptyList(),
                                vatMode = tenant.vatMode,
                                vatRatePercent = tenant.customVatRatePercent
                            ),
                            isActive = false
                        )
                    )
                }
            }

            val crossRefs = leaseGroupDao.getCrossRefsForUnitOnce(unit.id)
            leaseGroupDao.deleteCrossRefsForUnit(unit.id)
            crossRefs.map { it.leaseGroupId }.distinct().forEach { gid ->
                if (leaseGroupDao.countCrossRefsForGroupOnce(gid) == 0) {
                    leaseGroupDao.deleteById(gid)
                }
            }

            val unitInstallments = scheduledInstallmentDao.getInstallmentsForUnitOnce(unit.id)
            for (inst in unitInstallments) {
                val txCount = paymentCollectionDao.countAnyForInstallmentOnce(inst.id)
                if (inst.collectedHalalas == 0L && inst.status != InstallmentStatus.PAID.name && txCount == 0) {
                    paymentDao.clearInstallmentReference(inst.id)
                    scheduledInstallmentDao.deleteById(inst.id)
                } else {
                    scheduledInstallmentDao.updateInstallment(inst.copy(unitId = null))
                }
            }

            val deletedUnpaidPaymentIds = mutableSetOf<Long>()
            paymentDao.getAllPaymentsOnce()
                .filter { it.unitId == unit.id }
                .forEach { pay ->
                    if (pay.isUnpaidOpen) {
                        prefixes.add("pay_upcoming_${pay.id}_")
                        prefixes.add("pay_due_${pay.id}_")
                        prefixes.add("pay_overdue_${pay.id}_")
                        deletedUnpaidPaymentIds.add(pay.id)
                        paymentDao.deletePayment(pay)
                    } else {
                        paymentDao.updatePayment(pay.copy(unitId = null))
                    }
                }
            stripDeletedPaymentIdsFromLegalActionsLocked(deletedUnpaidPaymentIds)

            paymentCollectionDao.clearUnitReference(unit.id)

            paymentScheduleDao.getSchedulesForUnitOnce(unit.id).forEach { schedule ->
                if (paymentScheduleDao.countInstallmentsForScheduleOnce(schedule.id) == 0) {
                    paymentScheduleDao.deleteById(schedule.id)
                } else {
                    paymentScheduleDao.updateSchedule(schedule.copy(unitId = null))
                }
            }

            expenseDao.clearUnitReference(unit.id)
            legalActionDao.clearUnitReference(unit.id)
            marketingOfferDao.clearUnitReference(unit.id)
            marketingLeadDao.clearDesiredUnitReference(unit.id)
            marketingLeadDao.clearApprovedUnitReference(unit.id)
            importedAttachmentDao.clearUnitReference(unit.id)
            personUnitRoleDao.clearUnitReference(unit.id)

            unitDao.deleteUnit(unit)
            prefixes.distinct()
        }
    }

    suspend fun saveTenantChecked(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialSchedulePayments: Boolean,
        languageCode: String = "ar",
        firstDueDateMillis: Long? = null,
        responsiblePersons: List<ResponsiblePersonDraft> = emptyList(),
        syncResponsiblePersons: Boolean = false
    ): TenantSaveResult {
        return database.withTransaction {
            val existingTenants = tenantDao.getAllTenantsOnce()
            val duplicate = LeadAndTenantDedupHelper.findDuplicateTenant(
                primaryPhone = tenant.primaryPhone,
                secondaryPhone = tenant.secondaryPhone,
                nationalIdNumber = tenant.nationalIdNumber,
                existingTenants = existingTenants,
                excludeTenantId = tenant.id,
                languageCode = languageCode,
                additionalPhones = tenant.allPhones
            )
            if (duplicate != null) {
                TenantSaveResult.DuplicateTenant(duplicate.first, duplicate.second)
            } else {
                val savedId = saveTenantWithSchedule(
                    tenant = tenant,
                    customItems = customItems,
                    generateInitialSchedulePayments = generateInitialSchedulePayments,
                    languageCode = languageCode,
                    firstDueDateMillis = firstDueDateMillis,
                    responsiblePersons = responsiblePersons,
                    syncResponsiblePersons = syncResponsiblePersons
                )
                TenantSaveResult.Success(savedId)
            }
        }
    }

    suspend fun saveTenantWithSchedule(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialSchedulePayments: Boolean,
        languageCode: String = "ar",
        firstDueDateMillis: Long? = null,
        responsiblePersons: List<ResponsiblePersonDraft> = emptyList(),
        syncResponsiblePersons: Boolean = false
    ): Long {
        return database.withTransaction {
            val previousTenant = if (tenant.id != 0L) tenantDao.getTenantById(tenant.id) else null
            val previousUnitIds = previousTenant?.allUnitIds.orEmpty().toSet()

            val resolvedUnitIds = tenant.allUnitIds.filter { uid ->
                val unit = unitDao.getUnitById(uid)
                unit != null && (unit.statusEnum != UnitStatus.NOT_ELIGIBLE || uid in previousUnitIds)
            }.distinct()

            val primaryUnitId = resolvedUnitIds.firstOrNull()
            val primaryUnit = primaryUnitId?.let { unitDao.getUnitById(it) }
            val resolvedPropId = tenant.propertyId ?: primaryUnit?.propertyId
            val normalizedLinkedUnits = TenantEntity.encodeLinkedUnitIds(
                unitIds = resolvedUnitIds,
                vatMode = tenant.vatMode,
                vatRatePercent = tenant.customVatRatePercent
            )
            val normalizedExtraPhones = tenant.extraPhones
            val effectiveSecondaryPhone = normalizedExtraPhones.firstOrNull().orEmpty()
            val normalizedIdDocs = tenant.allIdDocumentPaths
            val normalizedContractDocs = tenant.allContractDocuments
            val normalizedCommercialRegDocs = tenant.commercialRegistrationDocuments

            val effectiveTenant = tenant.copy(
                unitId = primaryUnitId,
                propertyId = resolvedPropId,
                secondaryPhone = effectiveSecondaryPhone,
                additionalPhonesJoined = LeadAndTenantDedupHelper.encodeExtraPhones(normalizedExtraPhones),
                linkedUnitIdsJoined = normalizedLinkedUnits,
                idDocumentPath = normalizedIdDocs.firstOrNull().orEmpty(),
                idDocumentPathsJoined = DelimitedPathCodec.encodePaths(normalizedIdDocs),
                contractDocumentPath = normalizedContractDocs.firstOrNull()?.first.orEmpty(),
                contractDocumentMime = normalizedContractDocs.firstOrNull()?.second.orEmpty(),
                contractDocumentPathsJoined = DelimitedPathCodec.encodePathMimePairs(normalizedContractDocs),
                commercialRegistrationPathsJoined = DelimitedPathCodec.encodePathMimePairs(normalizedCommercialRegDocs)
            )

            val provenanceTenant = if (previousTenant != null && previousTenant.sourceSystem == "MICROSOFT_TODO") {
                effectiveTenant.copy(
                    sourceSystem = previousTenant.sourceSystem,
                    sourceListId = previousTenant.sourceListId,
                    sourceTaskId = previousTenant.sourceTaskId,
                    sourceKey = previousTenant.sourceKey,
                    sourceContentHash = previousTenant.sourceContentHash,
                    lastSyncedAtMillis = previousTenant.lastSyncedAtMillis,
                    isManuallyEdited = true
                )
            } else {
                effectiveTenant
            }

            val savedId = if (provenanceTenant.id == 0L) {
                tenantDao.insertTenant(provenanceTenant)
            } else {
                tenantDao.updateTenant(provenanceTenant)
                provenanceTenant.id
            }

            val otherActiveUnitIds = tenantDao.getAllTenantsOnce()
                .asSequence()
                .filter { it.id != savedId && it.isActive }
                .flatMap { it.allUnitIds.asSequence() }
                .toSet()

            val newActiveUnitIds = if (provenanceTenant.isActive) resolvedUnitIds.toSet() else emptySet()
            for (prevUid in previousUnitIds) {
                if (prevUid !in newActiveUnitIds && prevUid !in otherActiveUnitIds) {
                    val prevUnit = unitDao.getUnitById(prevUid)
                    if (prevUnit != null && prevUnit.statusEnum == UnitStatus.OCCUPIED) {
                        unitDao.updateUnitStatus(prevUid, UnitStatus.VACANT.name)
                    }
                }
            }

            if (provenanceTenant.isActive) {
                for (uid in resolvedUnitIds) {
                    val target = unitDao.getUnitById(uid)
                    if (target != null && target.statusEnum != UnitStatus.NOT_ELIGIBLE) {
                        unitDao.updateUnitStatus(uid, UnitStatus.OCCUPIED.name)
                    }
                }
            }

            val multiUnitGroupSourceKey = "TENANT_GROUP_$savedId"
            val existingMultiGroup = leaseGroupDao.getBySourceKey("LOCAL_MULTI_UNIT", multiUnitGroupSourceKey)
            if (resolvedUnitIds.size > 1) {
                val unitNumbersTitle = resolvedUnitIds.mapNotNull { unitDao.getUnitById(it)?.unitNumber }.joinToString("، ")
                val groupId = if (existingMultiGroup != null) {
                    leaseGroupDao.updateLeaseGroup(
                        existingMultiGroup.copy(
                            propertyId = resolvedPropId,
                            title = "${provenanceTenant.fullName} ($unitNumbersTitle)",
                            rentAmount = provenanceTenant.rentAmount,
                            paymentCycle = provenanceTenant.paymentCycle,
                            isManuallyEdited = true
                        )
                    )
                    existingMultiGroup.id
                } else {
                    leaseGroupDao.insertLeaseGroup(
                        LeaseGroupEntity(
                            propertyId = resolvedPropId,
                            title = "${provenanceTenant.fullName} ($unitNumbersTitle)",
                            rentAmount = provenanceTenant.rentAmount,
                            paymentCycle = provenanceTenant.paymentCycle,
                            sourceSystem = "LOCAL_MULTI_UNIT",
                            sourceKey = multiUnitGroupSourceKey,
                            isManuallyEdited = true
                        )
                    )
                }
                leaseGroupDao.deleteCrossRefsForGroup(groupId)
                leaseGroupDao.insertCrossRefs(
                    resolvedUnitIds.map { uid -> LeaseGroupUnitCrossRef(leaseGroupId = groupId, unitId = uid) }
                )
            } else if (existingMultiGroup != null) {
                leaseGroupDao.deleteCrossRefsForGroup(existingMultiGroup.id)
                leaseGroupDao.deleteLeaseGroup(existingMultiGroup)
            }

            if (syncResponsiblePersons) {
                personUnitRoleDao.deleteSecondaryRolesForTenant(savedId)
                val cleanedRoles = responsiblePersons
                    .filter { it.name.isNotBlank() || it.phone.isNotBlank() || it.extraPhones.any { p -> p.isNotBlank() } }
                    .mapIndexed { idx, draft ->
                        val encodedPhones = LeadAndTenantDedupHelper.encodeExtraPhones(
                            listOf(draft.phone) + draft.extraPhones
                        )
                        PersonUnitRoleEntity(
                            tenantId = savedId,
                            unitId = primaryUnitId,
                            role = draft.role.name,
                            isPrimaryContact = false,
                            phoneOverride = encodedPhones,
                            notes = draft.notes.trim(),
                            sourceSystem = "LOCAL_TENANT_FORM",
                            sourceKey = "TENANT_${savedId}_ROLE_${idx}_${UUID.randomUUID()}",
                            personName = draft.name.trim()
                        )
                    }
                if (cleanedRoles.isNotEmpty()) {
                    personUnitRoleDao.insertRoles(cleanedRoles)
                }
            }

            customScheduleDao.deleteForTenant(savedId)
            val isEn = languageCode == "en"
            val sortedCustomItems = customItems.sortedBy { it.dueDateMillis }
            if (tenant.cycleEnum == PaymentCycle.CUSTOM && sortedCustomItems.isNotEmpty()) {
                customScheduleDao.insertAll(
                    sortedCustomItems.map {
                        CustomScheduleItemEntity(
                            tenantId = savedId,
                            dueDateMillis = it.dueDateMillis,
                            amount = it.amount,
                            label = it.label.ifBlank { if (isEn) "Scheduled Payment" else "دفعة مجدولة" }
                        )
                    }
                )
            }

            if (generateInitialSchedulePayments) {
                val unit = provenanceTenant.unitId?.let { unitDao.getUnitById(it) }
                val property = (provenanceTenant.propertyId ?: unit?.propertyId)?.let { propertyDao.getPropertyById(it) }
                syncTenantPaymentsAndScheduleLocked(
                    savedTenant = provenanceTenant.copy(id = savedId),
                    unit = unit,
                    property = property,
                    customItems = sortedCustomItems,
                    firstDueDateMillis = firstDueDateMillis,
                    languageCode = languageCode,
                    replaceUnpaidExisting = (tenant.id != 0L)
                )
            }

            savedId
        }
    }

    suspend fun addResponsiblePersonForTenant(
        tenantId: Long,
        unitId: Long?,
        draft: ResponsiblePersonDraft
    ): Long {
        if (draft.name.isBlank() && draft.phone.isBlank() && draft.extraPhones.none { it.isNotBlank() }) return 0L
        val encodedPhones = LeadAndTenantDedupHelper.encodeExtraPhones(
            listOf(draft.phone) + draft.extraPhones
        )
        return personUnitRoleDao.insertRole(
            PersonUnitRoleEntity(
                tenantId = tenantId,
                unitId = unitId,
                role = draft.role.name,
                isPrimaryContact = false,
                phoneOverride = encodedPhones,
                notes = draft.notes.trim(),
                sourceSystem = "LOCAL_TENANT_FORM",
                sourceKey = "TENANT_${tenantId}_ROLE_${UUID.randomUUID()}",
                personName = draft.name.trim()
            )
        )
    }

    suspend fun deletePersonUnitRole(role: PersonUnitRoleEntity) {
        personUnitRoleDao.deleteRole(role)
    }

    // --- Legal Actions & Chronological Timeline Events ---
    suspend fun saveLegalAction(
        action: LegalActionEntity,
        initialEventTitle: String? = null,
        initialEventNotes: String = "",
        languageCode: String = "ar"
    ): Long {
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val isEn = languageCode == "en"
            val tenant = tenantDao.getTenantById(action.tenantId)
            val resolvedUnitId = action.unitId ?: tenant?.unitId
            val unit = resolvedUnitId?.let { unitDao.getUnitById(it) }
            val resolvedPropertyId = action.propertyId ?: unit?.propertyId ?: tenant?.propertyId
            val property = resolvedPropertyId?.let { propertyDao.getPropertyById(it) }

            val existing = if (action.id != 0L) legalActionDao.getByIdOnce(action.id) else null
            val statusEnum = action.statusEnum
            val resolvedClosedAt = if (statusEnum.isClosedState) {
                action.closedAtMillis ?: now
            } else {
                null
            }

            val normalized = action.copy(
                propertyId = resolvedPropertyId,
                unitId = resolvedUnitId,
                ejarContractNumberSnapshot = action.ejarContractNumberSnapshot.ifBlank {
                    tenant?.ejarContractNumber.orEmpty()
                }.trim(),
                unitNumberSnapshot = action.unitNumberSnapshot.ifBlank {
                    unit?.unitNumber.orEmpty()
                }.trim(),
                propertyNameSnapshot = action.propertyNameSnapshot.ifBlank {
                    property?.name.orEmpty()
                }.trim(),
                title = action.title.trim().ifBlank {
                    action.actionTypeEnum.localizedLabel(languageCode)
                },
                caseOrRequestNumber = action.caseOrRequestNumber.trim(),
                authorityName = action.authorityName.trim(),
                financialPeriodLabel = action.financialPeriodLabel.trim(),
                claimedAmount = action.claimedAmount.coerceAtLeast(0.0),
                linkedInstallmentIdsJoined = action.linkedInstallmentIds.joinToString(","),
                linkedPaymentIdsJoined = action.linkedPaymentIds.joinToString(","),
                closedAtMillis = resolvedClosedAt,
                notes = action.notes.trim(),
                createdAt = existing?.createdAt ?: action.createdAt,
                updatedAt = now
            )

            if (existing == null || normalized.id == 0L) {
                val insertedId = legalActionDao.insertLegalAction(normalized)
                val firstTitle = initialEventTitle?.takeIf { it.isNotBlank() }
                    ?: if (isEn) {
                        "Opened: ${normalized.title}"
                    } else {
                        "فتح إجراء: ${normalized.title}"
                    }
                legalActionEventDao.insertEvent(
                    LegalActionEventEntity(
                        legalActionId = insertedId,
                        tenantId = normalized.tenantId,
                        eventType = LegalEventType.CREATED.name,
                        eventTitle = firstTitle,
                        stageStatus = normalized.status,
                        resultSummary = statusEnum.localizedLabel(languageCode),
                        eventDateMillis = normalized.actionDateMillis,
                        nextFollowUpDateMillis = normalized.nextFollowUpDateMillis,
                        notes = initialEventNotes.ifBlank { normalized.notes },
                        attachmentsJoined = normalized.attachmentsJoined,
                        createdAt = now
                    )
                )
                insertedId
            } else {
                legalActionDao.updateLegalAction(normalized)
                if (existing.status != normalized.status ||
                    existing.nextFollowUpDateMillis != normalized.nextFollowUpDateMillis
                ) {
                    val transitionTitle = if (isEn) {
                        "Updated to ${statusEnum.localizedLabel("en")}"
                    } else {
                        "تحديث الحالة إلى: ${statusEnum.localizedLabel("ar")}"
                    }
                    legalActionEventDao.insertEvent(
                        LegalActionEventEntity(
                            legalActionId = normalized.id,
                            tenantId = normalized.tenantId,
                            eventType = if (statusEnum.isClosedState) LegalEventType.CLOSED.name else LegalEventType.STAGE_UPDATE.name,
                            eventTitle = transitionTitle,
                            stageStatus = normalized.status,
                            resultSummary = normalized.caseOrRequestNumber.takeIf { it.isNotBlank() }
                                ?.let { if (isEn) "Ref #$it" else "مرجع رقم $it" }
                                ?: statusEnum.localizedLabel(languageCode),
                            eventDateMillis = now,
                            nextFollowUpDateMillis = normalized.nextFollowUpDateMillis,
                            notes = normalized.notes,
                            createdAt = now
                        )
                    )
                }
                normalized.id
            }
        }
    }

    suspend fun addLegalActionTimelineEvent(
        event: LegalActionEventEntity,
        updateParentStatus: Boolean = true
    ): Long {
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val normalizedEvent = event.copy(
                eventTitle = event.eventTitle.trim(),
                resultSummary = event.resultSummary.trim(),
                notes = event.notes.trim(),
                createdAt = if (event.id == 0L) now else event.createdAt
            )
            val savedId = if (normalizedEvent.id == 0L) {
                legalActionEventDao.insertEvent(normalizedEvent)
            } else {
                legalActionEventDao.updateEvent(normalizedEvent)
                normalizedEvent.id
            }

            if (updateParentStatus) {
                legalActionDao.getByIdOnce(normalizedEvent.legalActionId)?.let { parent ->
                    val newStatus = normalizedEvent.stageStatusEnum
                    val closedMillis = if (newStatus.isClosedState) {
                        parent.closedAtMillis ?: normalizedEvent.eventDateMillis
                    } else {
                        null
                    }
                    legalActionDao.updateLegalAction(
                        parent.copy(
                            status = newStatus.name,
                            nextFollowUpDateMillis = normalizedEvent.nextFollowUpDateMillis ?: parent.nextFollowUpDateMillis,
                            closedAtMillis = closedMillis,
                            updatedAt = now
                        )
                    )
                }
            }
            savedId
        }
    }

    suspend fun deleteLegalAction(action: LegalActionEntity) {
        database.withTransaction {
            legalActionEventDao.deleteEventsForAction(action.id)
            legalActionDao.deleteLegalAction(action)
        }
    }

    suspend fun deleteLegalActionEvent(event: LegalActionEventEntity) {
        legalActionEventDao.deleteEvent(event)
    }

    suspend fun renewTenantContract(
        tenant: TenantEntity,
        newEndMillis: Long,
        newRentAmount: Double,
        languageCode: String = "ar"
    ) {
        if (newRentAmount <= 0.0 || newEndMillis < tenant.leaseStartMillis) return
        database.withTransaction {
            val now = System.currentTimeMillis()
            val today = RiyadhDate.today(now)
            val isEn = languageCode == "en"
            val prevTenant = tenantDao.getTenantById(tenant.id) ?: tenant
            val updated = prevTenant.copy(
                leaseEndMillis = newEndMillis,
                rentAmount = newRentAmount,
                isActive = true,
                evictionReason = "",
                evictedAtMillis = null,
                isManuallyEdited = prevTenant.isManuallyEdited || prevTenant.sourceSystem == "MICROSOFT_TODO"
            )
            tenantDao.updateTenant(updated)
            updated.allUnitIds.forEach { unitId ->
                val target = unitDao.getUnitById(unitId)
                if (target != null && target.statusEnum != UnitStatus.NOT_ELIGIBLE) {
                    unitDao.updateUnitStatus(unitId, UnitStatus.OCCUPIED.name)
                }
            }

            val unit = updated.unitId?.let { unitDao.getUnitById(it) }
            val prop = (updated.propertyId ?: unit?.propertyId)?.let { propertyDao.getPropertyById(it) }
            val unitNum = if (updated.allUnitIds.size > 1) {
                updated.allUnitIds.mapNotNull { unitDao.getUnitById(it)?.unitNumber }.joinToString("، ")
            } else {
                unit?.unitNumber ?: ""
            }
            val propName = prop?.name ?: ""
            val existingPaymentsSnapshot = paymentDao.getPaymentsForTenantOnce(updated.id)
            val existingSchedules = paymentScheduleDao.getSchedulesForTenantOnce(updated.id)
            val targetSchedule = existingSchedules.firstOrNull { it.isActive } ?: existingSchedules.firstOrNull()

            suspend fun ensureRentPaymentForInstallmentLocked(
                inst: ScheduledInstallmentEntity,
                scheduleId: Long,
                planSequence: Int
            ): Long? {
                if (inst.category != PaymentCategory.RENT.name ||
                    inst.status == InstallmentStatus.CANCELLED.name ||
                    inst.expectedHalalas <= 0L
                ) return inst.legacyPaymentId

                val currentPayments = paymentDao.getPaymentsForTenantOnce(updated.id)
                    .filter { it.statusEnum != PaymentStatus.REVERSED }
                val existingPay = inst.legacyPaymentId?.let { lid -> currentPayments.firstOrNull { it.id == lid } }
                    ?: currentPayments.firstOrNull { it.installmentId == inst.id }
                    ?: currentPayments.firstOrNull { p ->
                        p.categoryEnum == PaymentCategory.RENT &&
                            RiyadhDate.fromEpochMillis(p.dueDateMillis).toIsoDate() == inst.dueDateIso
                    }
                if (existingPay != null) {
                    val code = if (planSequence > 0 && inst.periodIndex > 0) "$planSequence/${inst.periodIndex}" else existingPay.installmentCode
                    if (existingPay.scheduleId != scheduleId || existingPay.installmentId != inst.id || existingPay.installmentCode != code) {
                        paymentDao.updatePayment(
                            existingPay.copy(
                                scheduleId = scheduleId,
                                installmentId = inst.id,
                                installmentCode = code
                            )
                        )
                    }
                    if (inst.legacyPaymentId == null || currentPayments.none { it.id == inst.legacyPaymentId }) {
                        scheduledInstallmentDao.updateInstallment(inst.copy(legacyPaymentId = existingPay.id, updatedAtMillis = now))
                    }
                    return existingPay.id
                }

                val slotDueMillis = inst.dueDateMillis + 12 * 3_600_000L
                val initialStatus = if (inst.status == InstallmentStatus.PAID.name) {
                    PaymentStatus.PAID
                } else {
                    resolveUnpaidPaymentStatus(slotDueMillis, now)
                }
                val newPay = PaymentEntity(
                    receiptNumber = generateReceiptNumber("RNT-${inst.periodIndex.coerceAtLeast(1)}"),
                    tenantId = updated.id,
                    tenantNameSnapshot = updated.fullName,
                    propertyId = updated.propertyId ?: unit?.propertyId,
                    propertyNameSnapshot = propName,
                    unitId = updated.unitId,
                    unitNumberSnapshot = unitNum,
                    category = PaymentCategory.RENT.name,
                    amount = MoneyHalala.toBigDecimalMajor(inst.expectedHalalas).toDouble(),
                    dueDateMillis = slotDueMillis,
                    paidDateMillis = if (initialStatus == PaymentStatus.PAID) now else null,
                    status = initialStatus.name,
                    notes = inst.title.ifBlank { if (isEn) "Renewal rent installment" else "دفعة إيجار تجديد العقد" },
                    scheduleId = scheduleId,
                    installmentId = inst.id,
                    installmentCode = if (planSequence > 0 && inst.periodIndex > 0) "$planSequence/${inst.periodIndex}" else ""
                )
                val insertedPayId = paymentDao.insertPayment(newPay)
                scheduledInstallmentDao.updateInstallment(inst.copy(legacyPaymentId = insertedPayId, updatedAtMillis = now))
                return insertedPayId
            }

            if (targetSchedule != null && targetSchedule.cycle != PaymentCycle.CUSTOM.name) {
                val existingInstallments = scheduledInstallmentDao.getInstallmentsForScheduleOnce(targetSchedule.id)
                val scheduleEndDate = RiyadhDate.fromEpochMillis(targetSchedule.leaseEndMillis)
                val lastRentEndDate = existingInstallments
                    .filter { it.category == PaymentCategory.RENT.name && it.status != InstallmentStatus.CANCELLED.name }
                    .maxOfOrNull { RiyadhDate.fromEpochMillis(it.periodEndMillis) }
                val effectiveBoundary = if (lastRentEndDate != null && newEndMillis > targetSchedule.leaseEndMillis && lastRentEndDate >= scheduleEndDate) {
                    lastRentEndDate.plusDays(1)
                } else {
                    scheduleEndDate
                }
                val outcome = ContractScheduleLifecycleEngine.modifyOrRenewSchedule(
                    existingSchedule = targetSchedule.toDomain(),
                    existingInstallments = existingInstallments.map { it.toDomain() },
                    newLeaseEndMillis = newEndMillis,
                    newRentAmountHalalas = MoneyHalala.toHalalas(newRentAmount),
                    effectiveFromDate = effectiveBoundary,
                    reason = "Contract renewed via AqarPlus",
                    tenantNameSnapshot = updated.fullName,
                    propertyNameSnapshot = propName,
                    unitNumberSnapshot = unitNum,
                    languageCode = languageCode,
                    nowMillis = now
                )
                if (outcome is ScheduleModificationOutcome.Success) {
                    val effectivePlanSeq = if (targetSchedule.planSequence > 0) {
                        targetSchedule.planSequence
                    } else {
                        (paymentScheduleDao.getMaxPlanSequenceOnce() + 1).coerceAtLeast(1)
                    }
                    val updatedScheduleEntity = outcome.updatedSchedule.toEntity().copy(
                        id = targetSchedule.id,
                        planSequence = effectivePlanSeq
                    )
                    paymentScheduleDao.updateSchedule(updatedScheduleEntity)
                    val existingByKey = existingInstallments.associateBy { it.installmentKey }
                    val resultingKeys = outcome.resultingInstallments.mapTo(mutableSetOf()) { it.installmentKey }
                    val legalPayIds = legalActionDao.getAllLegalActionsOnce()
                        .flatMap { it.linkedPaymentIds }
                        .toSet()

                    for (existingInst in existingInstallments) {
                        if (existingInst.installmentKey !in resultingKeys &&
                            existingInst.collectedHalalas == 0L &&
                            paymentCollectionDao.getAllocatedSumForInstallmentOnce(existingInst.id) == 0L
                        ) {
                            scheduledInstallmentDao.updateInstallment(
                                existingInst.copy(
                                    status = InstallmentStatus.CANCELLED.name,
                                    cancelledAtMillis = now,
                                    cancellationReason = "Superseded by contract renewal",
                                    updatedAtMillis = now
                                )
                            )
                            existingInst.legacyPaymentId?.let { lid ->
                                val linkedPay = existingPaymentsSnapshot.firstOrNull { it.id == lid }
                                if (linkedPay != null &&
                                    linkedPay.isUnpaidOpen &&
                                    !linkedPay.isManuallyEdited &&
                                    linkedPay.id !in legalPayIds
                                ) {
                                    paymentDao.deletePayment(linkedPay)
                                }
                            }
                        }
                    }

                    val savedInstallments = mutableListOf<ScheduledInstallmentEntity>()
                    for (rec in outcome.resultingInstallments) {
                        val existingInst = existingByKey[rec.installmentKey]
                        val persistedInst = if (existingInst != null) {
                            val entity = rec.toEntity(resolvedScheduleId = targetSchedule.id, updatedAtMillis = now)
                                .copy(id = existingInst.id, legacyPaymentId = existingInst.legacyPaymentId)
                            scheduledInstallmentDao.updateInstallment(entity)
                            entity
                        } else {
                            val draft = rec.toEntity(resolvedScheduleId = targetSchedule.id, updatedAtMillis = now)
                            val newId = scheduledInstallmentDao.insertInstallment(draft)
                            draft.copy(id = newId)
                        }
                        savedInstallments.add(persistedInst)
                    }

                    for (inst in savedInstallments) {
                        if (inst.category == PaymentCategory.RENT.name &&
                            inst.status != InstallmentStatus.CANCELLED.name &&
                            inst.approvalState == InstallmentApprovalState.CONFIRMED.name
                        ) {
                            ensureRentPaymentForInstallmentLocked(inst, targetSchedule.id, effectivePlanSeq)
                        }
                    }

                    linkTenantPaymentsToScheduleInstallmentsLocked(
                        tenantId = updated.id,
                        scheduleId = targetSchedule.id,
                        planSequence = effectivePlanSeq,
                        installments = scheduledInstallmentDao.getInstallmentsForScheduleOnce(targetSchedule.id)
                    )
                    contractScheduleAuditDao.insertAuditLog(outcome.auditEntry.toEntity(resolvedScheduleId = targetSchedule.id))
                }
                } else if (targetSchedule != null && targetSchedule.cycle == PaymentCycle.CUSTOM.name) {
                    val existingInstallments = scheduledInstallmentDao.getInstallmentsForScheduleOnce(targetSchedule.id)
                    val newVersion = targetSchedule.version + 1
                    val newRentHalalas = MoneyHalala.toHalalas(newRentAmount)
                    val effectivePlanSeq = if (targetSchedule.planSequence > 0) {
                        targetSchedule.planSequence
                    } else {
                        (paymentScheduleDao.getMaxPlanSequenceOnce() + 1).coerceAtLeast(1)
                    }
                    val prevEndDate = RiyadhDate.fromEpochMillis(targetSchedule.leaseEndMillis)
                    val newEndDate = RiyadhDate.fromEpochMillis(newEndMillis)
                    var addedCustomCount = 0
                    if (newEndMillis > targetSchedule.leaseEndMillis && newRentHalalas > 0L) {
                        val renewalDueDate = prevEndDate.plusDays(1).let { if (it <= newEndDate) it else newEndDate }
                        val alreadyExists = existingInstallments.any {
                            it.category == PaymentCategory.RENT.name &&
                                it.status != InstallmentStatus.CANCELLED.name &&
                                it.dueDateIso == renewalDueDate.toIsoDate()
                        }
                        if (!alreadyExists) {
                            val nextIdx = (existingInstallments.maxOfOrNull { it.periodIndex } ?: 0) + 1
                            val renewalKey = InstallmentScheduleGenerator.buildInstallmentKey(
                                scheduleKey = targetSchedule.scheduleKey,
                                category = PaymentCategory.RENT,
                                periodIndex = nextIdx,
                                dueDate = renewalDueDate
                            )
                            val title = if (isEn) "Contract Renewal Installment" else "دفعة تجديد العقد"
                            val instDraft = ScheduledInstallmentEntity(
                                installmentKey = renewalKey,
                                scheduleId = targetSchedule.id,
                                scheduleKey = targetSchedule.scheduleKey,
                                tenantId = updated.id,
                                leaseGroupId = targetSchedule.leaseGroupId,
                                propertyId = updated.propertyId ?: unit?.propertyId,
                                unitId = updated.unitId,
                                tenantNameSnapshot = updated.fullName,
                                propertyNameSnapshot = propName,
                                unitNumberSnapshot = unitNum,
                                periodIndex = nextIdx,
                                category = PaymentCategory.RENT.name,
                                title = title,
                                dueDateIso = renewalDueDate.toIsoDate(),
                                dueDateMillis = renewalDueDate.toStartOfDayMillis(),
                                periodStartMillis = renewalDueDate.toStartOfDayMillis(),
                                periodEndMillis = newEndDate.toEndOfDayMillis(),
                                expectedHalalas = newRentHalalas,
                                status = InstallmentStatusAutoUpdater.resolveInitialStatus(renewalDueDate, today).name,
                                approvalState = InstallmentApprovalState.CONFIRMED.name,
                                originType = InstallmentOriginType.LEGACY_CUSTOM_SCHEDULE.name,
                                isHistorical = renewalDueDate < today,
                                notes = title,
                                createdAtMillis = now,
                                updatedAtMillis = now
                            )
                            val insertedInstId = scheduledInstallmentDao.insertInstallment(instDraft)
                            customScheduleDao.insertAll(
                                listOf(
                                    CustomScheduleItemEntity(
                                        tenantId = updated.id,
                                        dueDateMillis = renewalDueDate.toStartOfDayMillis() + 12 * 3_600_000L,
                                        amount = newRentAmount,
                                        label = title
                                    )
                                )
                            )
                            ensureRentPaymentForInstallmentLocked(
                                instDraft.copy(id = insertedInstId),
                                targetSchedule.id,
                                effectivePlanSeq
                            )
                            addedCustomCount = 1
                        }
                    }

                    paymentScheduleDao.updateSchedule(
                        targetSchedule.copy(
                            leaseEndMillis = newEndMillis,
                            baseAmountHalalas = newRentHalalas,
                            planSequence = effectivePlanSeq,
                            isActive = true,
                            version = newVersion,
                            updatedAtMillis = now
                        )
                    )
                    val refreshedSchedule = recalculateScheduleTotalLocked(targetSchedule.id, now)
                    linkTenantPaymentsToScheduleInstallmentsLocked(
                        tenantId = updated.id,
                        scheduleId = targetSchedule.id,
                        planSequence = effectivePlanSeq,
                        installments = scheduledInstallmentDao.getInstallmentsForScheduleOnce(targetSchedule.id)
                    )
                    val prevEndIso = prevEndDate.toIsoDate()
                    val newEndIso = newEndDate.toIsoDate()
                    val updatedTotalHalalas = refreshedSchedule?.totalScheduledHalalas ?: targetSchedule.totalScheduledHalalas
                    contractScheduleAuditDao.insertAuditLog(
                        ContractScheduleAuditLogEntity(
                            auditKey = "AUDIT:${targetSchedule.scheduleKey}:CUSTOM_RENEW:v$newVersion:$now",
                            scheduleId = targetSchedule.id,
                            tenantId = updated.id,
                            scheduleKey = targetSchedule.scheduleKey,
                            actionType = "MODIFY_OR_RENEW",
                            reason = "Contract renewed via AqarPlus",
                            previousValuesSummary = "cycle=${targetSchedule.cycle},rentHalalas=${targetSchedule.baseAmountHalalas},end=$prevEndIso,totalHalalas=${targetSchedule.totalScheduledHalalas}",
                            newValuesSummary = "cycle=${targetSchedule.cycle},rentHalalas=$newRentHalalas,end=$newEndIso,totalHalalas=$updatedTotalHalalas",
                            recalculatedInstallmentsCount = addedCustomCount,
                            preservedPaidCount = existingInstallments.count { it.status == InstallmentStatus.PAID.name },
                            preservedPartialCount = existingInstallments.count { it.status == InstallmentStatus.PARTIALLY_PAID.name },
                            cancelledInstallmentsCount = 0,
                            createdAtMillis = now
                        )
                    )
                } else {
                    val prevEndDate = RiyadhDate.fromEpochMillis(prevTenant.leaseEndMillis)
                    val newEndDate = RiyadhDate.fromEpochMillis(newEndMillis)
                    val prevEndIso = prevEndDate.toIsoDate()
                    val newEndIso = newEndDate.toIsoDate()
                    val prevRentHalalas = MoneyHalala.toHalalas(prevTenant.rentAmount.coerceAtLeast(0.0))
                    val newRentHalalas = MoneyHalala.toHalalas(newRentAmount)
                    val scheduleKey = "TENANT_${updated.id}"
                    val nextPlanSeq = (paymentScheduleDao.getMaxPlanSequenceOnce() + 1).coerceAtLeast(1)
                    val anchorDay = RiyadhDate.fromEpochMillis(prevTenant.leaseStartMillis).dayOfMonth
                    val scheduleId = paymentScheduleDao.insertSchedule(
                        PaymentScheduleEntity(
                            scheduleKey = scheduleKey,
                            planSequence = nextPlanSeq,
                            tenantId = updated.id,
                            propertyId = updated.propertyId ?: unit?.propertyId,
                            unitId = updated.unitId,
                            cycle = updated.cycleEnum.name,
                            leaseStartMillis = prevTenant.leaseStartMillis,
                            leaseEndMillis = newEndMillis,
                            baseAmountHalalas = newRentHalalas,
                            amountMode = if (updated.cycleEnum == PaymentCycle.CUSTOM) {
                                ScheduleAmountMode.TOTAL_CONTRACT.name
                            } else {
                                ScheduleAmountMode.PER_INSTALLMENT.name
                            },
                            anchorDayOfMonth = anchorDay,
                            totalScheduledHalalas = 0L,
                            isActive = true,
                            version = 1,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )

                    val historicalRentPayments = existingPaymentsSnapshot
                        .filter {
                            it.categoryEnum == PaymentCategory.RENT &&
                                it.statusEnum != PaymentStatus.REVERSED
                        }
                        .sortedWith(compareBy({ it.dueDateMillis }, { it.id }))
                    var nextPeriodIdx = 1
                    var preservedPaid = 0
                    val occupiedRentDates = mutableSetOf<RiyadhDate>()

                    for (histPay in historicalRentPayments) {
                        val dueDate = RiyadhDate.fromEpochMillis(histPay.dueDateMillis)
                        occupiedRentDates.add(dueDate)
                        val expHalalas = MoneyHalala.toHalalas(histPay.amount.coerceAtLeast(0.0)).coerceAtLeast(1L)
                        val isPaid = histPay.statusEnum == PaymentStatus.PAID
                        if (isPaid) preservedPaid++
                        val histInstDraft = ScheduledInstallmentEntity(
                            installmentKey = InstallmentScheduleGenerator.buildInstallmentKey(
                                scheduleKey = scheduleKey,
                                category = PaymentCategory.RENT,
                                periodIndex = nextPeriodIdx,
                                dueDate = dueDate
                            ),
                            scheduleId = scheduleId,
                            scheduleKey = scheduleKey,
                            tenantId = updated.id,
                            propertyId = updated.propertyId ?: unit?.propertyId,
                            unitId = updated.unitId,
                            tenantNameSnapshot = updated.fullName,
                            propertyNameSnapshot = propName,
                            unitNumberSnapshot = unitNum,
                            periodIndex = nextPeriodIdx,
                            category = PaymentCategory.RENT.name,
                            title = histPay.notes.ifBlank { if (isEn) "Installment #$nextPeriodIdx" else "دفعة إيجار #$nextPeriodIdx" },
                            dueDateIso = dueDate.toIsoDate(),
                            dueDateMillis = dueDate.toStartOfDayMillis(),
                            periodStartMillis = dueDate.toStartOfDayMillis(),
                            periodEndMillis = dueDate.toEndOfDayMillis(),
                            expectedHalalas = expHalalas,
                            collectedHalalas = if (isPaid) expHalalas else 0L,
                            status = if (isPaid) InstallmentStatus.PAID.name else InstallmentStatusAutoUpdater.resolveInitialStatus(dueDate, today).name,
                            approvalState = InstallmentApprovalState.CONFIRMED.name,
                            originType = InstallmentOriginType.LEGACY_PAYMENT.name,
                            legacyPaymentId = histPay.id,
                            isHistorical = dueDate < today,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                        val insertedHistInstId = scheduledInstallmentDao.insertInstallment(histInstDraft)
                        paymentDao.updatePayment(
                            histPay.copy(
                                scheduleId = scheduleId,
                                installmentId = insertedHistInstId,
                                installmentCode = "$nextPlanSeq/$nextPeriodIdx"
                            )
                        )
                        nextPeriodIdx++
                    }

                    var generatedRenewalCount = 0
                    val renewalStartDate = prevEndDate.plusDays(1).let { if (it <= newEndDate) it else newEndDate }
                    if (updated.cycleEnum == PaymentCycle.CUSTOM) {
                        if (newEndMillis > prevTenant.leaseEndMillis && newRentHalalas > 0L && renewalStartDate !in occupiedRentDates) {
                            val title = if (isEn) "Contract Renewal Installment" else "دفعة تجديد العقد"
                            val instDraft = ScheduledInstallmentEntity(
                                installmentKey = InstallmentScheduleGenerator.buildInstallmentKey(
                                    scheduleKey = scheduleKey,
                                    category = PaymentCategory.RENT,
                                    periodIndex = nextPeriodIdx,
                                    dueDate = renewalStartDate
                                ),
                                scheduleId = scheduleId,
                                scheduleKey = scheduleKey,
                                tenantId = updated.id,
                                propertyId = updated.propertyId ?: unit?.propertyId,
                                unitId = updated.unitId,
                                tenantNameSnapshot = updated.fullName,
                                propertyNameSnapshot = propName,
                                unitNumberSnapshot = unitNum,
                                periodIndex = nextPeriodIdx,
                                category = PaymentCategory.RENT.name,
                                title = title,
                                dueDateIso = renewalStartDate.toIsoDate(),
                                dueDateMillis = renewalStartDate.toStartOfDayMillis(),
                                periodStartMillis = renewalStartDate.toStartOfDayMillis(),
                                periodEndMillis = newEndDate.toEndOfDayMillis(),
                                expectedHalalas = newRentHalalas,
                                status = InstallmentStatusAutoUpdater.resolveInitialStatus(renewalStartDate, today).name,
                                approvalState = InstallmentApprovalState.CONFIRMED.name,
                                originType = InstallmentOriginType.LEGACY_CUSTOM_SCHEDULE.name,
                                isHistorical = renewalStartDate < today,
                                notes = title,
                                createdAtMillis = now,
                                updatedAtMillis = now
                            )
                            val instId = scheduledInstallmentDao.insertInstallment(instDraft)
                            customScheduleDao.insertAll(
                                listOf(
                                    CustomScheduleItemEntity(
                                        tenantId = updated.id,
                                        dueDateMillis = renewalStartDate.toStartOfDayMillis() + 12 * 3_600_000L,
                                        amount = newRentAmount,
                                        label = title
                                    )
                                )
                            )
                            ensureRentPaymentForInstallmentLocked(instDraft.copy(id = instId), scheduleId, nextPlanSeq)
                            generatedRenewalCount = 1
                        }
                    } else if (newRentHalalas > 0L && renewalStartDate <= newEndDate) {
                        val renewalPlan = InstallmentScheduleGenerator.generate(
                            ScheduleGenerationRequest(
                                scheduleKey = scheduleKey,
                                tenantId = updated.id,
                                propertyId = updated.propertyId ?: unit?.propertyId,
                                unitId = updated.unitId,
                                tenantNameSnapshot = updated.fullName,
                                propertyNameSnapshot = propName,
                                unitNumberSnapshot = unitNum,
                                leaseStartMillis = renewalStartDate.toStartOfDayMillis(),
                                leaseEndMillis = newEndMillis,
                                cycle = updated.cycleEnum,
                                amountHalalas = newRentHalalas,
                                amountMode = ScheduleAmountMode.PER_INSTALLMENT,
                                partialFinalPolicy = PartialFinalInstallmentPolicy.INCLUDE_FULL_PERIOD,
                                firstDueDateMillis = renewalStartDate.toStartOfDayMillis(),
                                allowHistoricalDates = true,
                                languageCode = languageCode,
                                today = today
                            )
                        )
                        for (rec in renewalPlan.installments.filter { it.category == PaymentCategory.RENT }) {
                            if (rec.dueDate in occupiedRentDates) continue
                            val idx = nextPeriodIdx++
                            val key = InstallmentScheduleGenerator.buildInstallmentKey(scheduleKey, PaymentCategory.RENT, idx, rec.dueDate)
                            val draft = rec.copy(
                                scheduleId = scheduleId,
                                scheduleKey = scheduleKey,
                                periodIndex = idx,
                                installmentKey = key
                            ).toEntity(resolvedScheduleId = scheduleId, updatedAtMillis = now)
                            val insertedId = scheduledInstallmentDao.insertInstallment(draft)
                            ensureRentPaymentForInstallmentLocked(draft.copy(id = insertedId), scheduleId, nextPlanSeq)
                            generatedRenewalCount++
                        }
                    }

                    val refreshedSchedule = recalculateScheduleTotalLocked(scheduleId, now)
                    linkTenantPaymentsToScheduleInstallmentsLocked(
                        tenantId = updated.id,
                        scheduleId = scheduleId,
                        planSequence = nextPlanSeq,
                        installments = scheduledInstallmentDao.getInstallmentsForScheduleOnce(scheduleId)
                    )
                    contractScheduleAuditDao.insertAuditLog(
                        ContractScheduleAuditLogEntity(
                            auditKey = "AUDIT:$scheduleKey:LEGACY_RENEW:$now",
                            scheduleId = scheduleId,
                            tenantId = updated.id,
                            scheduleKey = scheduleKey,
                            actionType = "MODIFY_OR_RENEW",
                            reason = "Contract renewed via AqarPlus",
                            previousValuesSummary = "cycle=${prevTenant.cycleEnum.name},rentHalalas=$prevRentHalalas,end=$prevEndIso,totalHalalas=0",
                            newValuesSummary = "cycle=${updated.cycleEnum.name},rentHalalas=$newRentHalalas,end=$newEndIso,totalHalalas=${refreshedSchedule?.totalScheduledHalalas ?: 0L}",
                            recalculatedInstallmentsCount = generatedRenewalCount,
                            preservedPaidCount = preservedPaid,
                            preservedPartialCount = 0,
                            cancelledInstallmentsCount = 0,
                            createdAtMillis = now
                        )
                    )
                }
            applyFifoCarryoverForTenantLocked(
                tenantId = updated.id,
                today = today,
                nowMillis = now
            )
        }
    }

    sealed class TenantDeleteResult {
        data class Deleted(val cancelledNotificationPrefixes: List<String>) : TenantDeleteResult()
        data class Blocked(val reasonAr: String, val reasonEn: String) : TenantDeleteResult()
    }

    suspend fun deleteTenant(tenant: TenantEntity) {
        deleteTenantResult(tenant)
    }

    suspend fun deleteTenantCollectingNotificationPrefixes(tenant: TenantEntity): List<String> {
        return when (val result = deleteTenantResult(tenant)) {
            is TenantDeleteResult.Deleted -> result.cancelledNotificationPrefixes
            is TenantDeleteResult.Blocked -> emptyList()
        }
    }

    suspend fun deleteTenantResult(tenant: TenantEntity): TenantDeleteResult {
        return database.withTransaction {
            val tenantPayments = paymentDao.getPaymentsForTenantOnce(tenant.id)
            val tenantPaymentIds = tenantPayments.map { it.id }.toSet()
            val tenantInstallments = scheduledInstallmentDao.getInstallmentsForTenantOnce(tenant.id)
            val tenantInstallmentIds = tenantInstallments.map { it.id }.toSet()

            val hasCollections = paymentCollectionDao.getAllCollectionsOnce().any { tx ->
                tx.tenantId == tenant.id ||
                    (tx.installmentId != null && tx.installmentId in tenantInstallmentIds) ||
                    (tx.legacyPaymentId != null && tx.legacyPaymentId in tenantPaymentIds)
            }
            val hasPaidReceipts = tenantPayments.any {
                it.statusEnum == PaymentStatus.PAID || it.statusEnum == PaymentStatus.REVERSED
            }
            val hasCollectedOrPaidInstallments = tenantInstallments.any {
                it.collectedHalalas > 0L ||
                    it.status == InstallmentStatus.PAID.name ||
                    it.status == InstallmentStatus.PARTIALLY_PAID.name
            }
            val hasLegalActions = legalActionDao.getAllLegalActionsOnce().any { it.tenantId == tenant.id }

            if (hasCollections || hasPaidReceipts || hasCollectedOrPaidInstallments || hasLegalActions) {
                return@withTransaction TenantDeleteResult.Blocked(
                    reasonAr = "لا يمكن حذف المستأجر نهائياً لوجود تحصيلات أو سندات مدفوعة أو إجراءات قانونية مرتبطة به. استخدم الأرشفة أو الإخلاء لحفظ السجل المالي.",
                    reasonEn = "Cannot permanently delete tenant because collection records, paid receipts, or legal actions exist. Use Archive / Vacate to preserve financial history."
                )
            }

            val prefixes = mutableListOf(
                "contract_${tenant.id}_",
                "contract_expired_${tenant.id}_"
            )
            val otherActiveUnitIds = tenantDao.getAllTenantsOnce()
                .asSequence()
                .filter { it.id != tenant.id && it.isActive }
                .flatMap { it.allUnitIds.asSequence() }
                .toSet()
            tenant.allUnitIds.forEach { unitId ->
                if (unitId !in otherActiveUnitIds) {
                    val unit = unitDao.getUnitById(unitId)
                    if (unit != null && unit.statusEnum == UnitStatus.OCCUPIED) {
                        unitDao.updateUnitStatus(unitId, UnitStatus.VACANT.name)
                    }
                }
            }
            leaseGroupDao.getBySourceKey("LOCAL_MULTI_UNIT", "TENANT_GROUP_${tenant.id}")?.let { group ->
                leaseGroupDao.deleteCrossRefsForGroup(group.id)
                leaseGroupDao.deleteLeaseGroup(group)
            }

            tenantPayments
                .filter { it.isUnpaidOpen }
                .forEach { pay ->
                    prefixes.add("pay_upcoming_${pay.id}_")
                    prefixes.add("pay_due_${pay.id}_")
                    prefixes.add("pay_overdue_${pay.id}_")
                }
            paymentDao.deleteUnpaidForTenant(tenant.id)
            paymentDao.clearTenantReference(tenant.id)

            for (inst in tenantInstallments) {
                val txCount = paymentCollectionDao.countAnyForInstallmentOnce(inst.id)
                if (inst.collectedHalalas == 0L && inst.status != InstallmentStatus.PAID.name && txCount == 0) {
                    paymentDao.clearInstallmentReference(inst.id)
                    scheduledInstallmentDao.deleteById(inst.id)
                } else {
                    scheduledInstallmentDao.updateInstallment(
                        inst.copy(tenantId = null, scheduleId = null)
                    )
                }
            }
            paymentScheduleDao.getSchedulesForTenantOnce(tenant.id).forEach { schedule ->
                if (paymentScheduleDao.countInstallmentsForScheduleOnce(schedule.id) == 0) {
                    paymentScheduleDao.deleteById(schedule.id)
                }
            }

            paymentCollectionDao.clearTenantReference(tenant.id)
            contractScheduleAuditDao.clearTenantReference(tenant.id)
            importedAttachmentDao.clearTenantReference(tenant.id)
            marketingLeadDao.clearConvertedTenantReference(tenant.id)

            tenantDao.deleteTenant(tenant)
            TenantDeleteResult.Deleted(prefixes.distinct())
        }
    }

    suspend fun vacateTenantUnit(
        tenant: TenantEntity,
        reason: String,
        applyCancellationFee: Boolean,
        languageCode: String = "ar"
    ) {
        vacateTenantUnitCollectingNotificationPrefixes(tenant, reason, applyCancellationFee, languageCode)
    }

    suspend fun vacateTenantUnitCollectingNotificationPrefixes(
        tenant: TenantEntity,
        reason: String,
        applyCancellationFee: Boolean,
        languageCode: String = "ar"
    ): List<String> {
        val isEn = languageCode == "en"
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val todayRiyadh = RiyadhDate.fromEpochMillis(now)
            val cleanReason = reason.trim()
            val currentTenant = tenantDao.getTenantById(tenant.id) ?: tenant
            val prefixes = mutableListOf(
                "contract_${currentTenant.id}_",
                "contract_expired_${currentTenant.id}_"
            )

            val otherActiveUnitIds = tenantDao.getAllTenantsOnce()
                .asSequence()
                .filter { it.id != currentTenant.id && it.isActive }
                .flatMap { it.allUnitIds.asSequence() }
                .toSet()
            currentTenant.allUnitIds.forEach { unitId ->
                if (unitId !in otherActiveUnitIds) {
                    val unit = unitDao.getUnitById(unitId)
                    if (unit != null && unit.statusEnum == UnitStatus.OCCUPIED) {
                        unitDao.updateUnitStatus(unitId, UnitStatus.VACANT.name)
                    }
                }
            }
            tenantDao.updateTenant(
                currentTenant.copy(
                    isActive = false,
                    evictionReason = cleanReason,
                    evictedAtMillis = now,
                    isManuallyEdited = currentTenant.isManuallyEdited || currentTenant.sourceSystem == "MICROSOFT_TODO"
                )
            )

            val tenantPaymentsBefore = paymentDao.getPaymentsForTenantOnce(currentTenant.id)
            val existingUnpaidCancellationFee = tenantPaymentsBefore.firstOrNull {
                it.categoryEnum == PaymentCategory.CANCELLATION_FEE && it.isUnpaidOpen
            }
            val insertedPenaltyPaymentId = if (applyCancellationFee &&
                currentTenant.earlyCancellationFee > 0.0 &&
                existingUnpaidCancellationFee == null
            ) {
                val unit = currentTenant.unitId?.let { unitDao.getUnitById(it) }
                paymentDao.insertPayment(
                    PaymentEntity(
                        receiptNumber = generateReceiptNumber("PEN"),
                        tenantId = currentTenant.id,
                        tenantNameSnapshot = currentTenant.fullName,
                        propertyId = currentTenant.propertyId,
                        unitId = currentTenant.unitId,
                        unitNumberSnapshot = unit?.unitNumber ?: "",
                        category = PaymentCategory.CANCELLATION_FEE.name,
                        amount = currentTenant.earlyCancellationFee,
                        dueDateMillis = now,
                        status = PaymentStatus.PENDING.name,
                        notes = if (isEn) {
                            if (cleanReason.isNotBlank()) "Early cancellation fee - Reason: $cleanReason" else "Early contract cancellation penalty"
                        } else {
                            if (cleanReason.isNotBlank()) "رسوم إلغاء مبكر - سبب الإخلاء: $cleanReason" else "شرط جزائي / رسوم إلغاء مبكر للعقد"
                        }
                    )
                )
            } else {
                existingUnpaidCancellationFee?.id
            }

            val existingSchedules = paymentScheduleDao.getSchedulesForTenantOnce(currentTenant.id)
            val targetSchedule = existingSchedules.firstOrNull { it.isActive } ?: existingSchedules.firstOrNull()
            if (targetSchedule != null) {
                val existingInstallments = scheduledInstallmentDao.getInstallmentsForScheduleOnce(targetSchedule.id)
                val unit = currentTenant.unitId?.let { unitDao.getUnitById(it) }
                val prop = (currentTenant.propertyId ?: unit?.propertyId)?.let { propertyDao.getPropertyById(it) }
                val hasActivePenaltyInst = existingInstallments.any {
                    it.category == PaymentCategory.CANCELLATION_FEE.name &&
                        it.status != InstallmentStatus.CANCELLED.name &&
                        it.status != InstallmentStatus.PAID.name
                }
                val feeHalalas = if (applyCancellationFee && currentTenant.earlyCancellationFee > 0.0 && !hasActivePenaltyInst) {
                    MoneyHalala.toHalalas(currentTenant.earlyCancellationFee)
                } else 0L
                val outcome = ContractScheduleLifecycleEngine.terminateSchedule(
                    existingSchedule = targetSchedule.toDomain(),
                    existingInstallments = existingInstallments.map { it.toDomain() },
                    terminationDate = todayRiyadh,
                    reason = cleanReason,
                    cancellationFeeHalalas = feeHalalas,
                    tenantNameSnapshot = currentTenant.fullName,
                    propertyNameSnapshot = prop?.name ?: "",
                    unitNumberSnapshot = unit?.unitNumber ?: "",
                    languageCode = languageCode,
                    nowMillis = now
                )
                if (outcome is ScheduleModificationOutcome.Success) {
                    paymentScheduleDao.updateSchedule(
                        outcome.updatedSchedule.toEntity().copy(id = targetSchedule.id)
                    )
                    val existingByKey = existingInstallments.associateBy { it.installmentKey }
                    for (rec in outcome.resultingInstallments) {
                        val existingInst = existingByKey[rec.installmentKey]
                        if (existingInst != null) {
                            scheduledInstallmentDao.updateInstallment(
                                rec.toEntity(resolvedScheduleId = targetSchedule.id, updatedAtMillis = now)
                                    .copy(id = existingInst.id, legacyPaymentId = existingInst.legacyPaymentId)
                            )
                        } else {
                            val withLegacyId = if (rec.category == PaymentCategory.CANCELLATION_FEE && insertedPenaltyPaymentId != null) {
                                rec.copy(legacyPaymentId = insertedPenaltyPaymentId)
                            } else rec
                            scheduledInstallmentDao.insertInstallment(
                                withLegacyId.toEntity(resolvedScheduleId = targetSchedule.id, updatedAtMillis = now)
                            )
                        }
                    }
                    contractScheduleAuditDao.insertAuditLog(outcome.auditEntry.toEntity(resolvedScheduleId = targetSchedule.id))
                }
            }

            // Cancel ONLY future uncollected RENT PaymentEntity rows (preserving pre-eviction overdue arrears,
            // PAID receipts, partial collection receipts, DEBT remainders, and fee/penalty claims).
            val installmentsById = scheduledInstallmentDao.getInstallmentsForTenantOnce(currentTenant.id).associateBy { it.id }
            val allCollections = paymentCollectionDao.getAllCollectionsOnce()
            val legalLinkedPaymentIds = legalActionDao.getAllLegalActionsOnce()
                .flatMap { it.linkedPaymentIds }
                .toSet()
            val paymentsToEvaluate = paymentDao.getPaymentsForTenantOnce(currentTenant.id)
            for (pay in paymentsToEvaluate) {
                val isFutureRent = pay.categoryEnum == PaymentCategory.RENT &&
                    pay.isUnpaidOpen &&
                    pay.statusEnum != PaymentStatus.OVERDUE &&
                    RiyadhDate.fromEpochMillis(pay.dueDateMillis) > todayRiyadh
                if (!isFutureRent) continue

                val linkedInst = pay.installmentId?.let { installmentsById[it] }
                    ?: installmentsById.values.firstOrNull { it.legacyPaymentId == pay.id }
                val instHasCollections = linkedInst != null && (
                    linkedInst.collectedHalalas > 0L ||
                        linkedInst.status == InstallmentStatus.PAID.name ||
                        linkedInst.status == InstallmentStatus.PARTIALLY_PAID.name ||
                        linkedInst.approvalState == InstallmentApprovalState.PENDING_REVIEW.name ||
                        allCollections.any { it.installmentId == linkedInst.id }
                    )
                val payHasCollections = allCollections.any { it.legacyPaymentId == pay.id }
                val payInLegalAction = pay.id in legalLinkedPaymentIds
                if (!instHasCollections && !payHasCollections && !payInLegalAction) {
                    prefixes.add("pay_upcoming_${pay.id}_")
                    prefixes.add("pay_due_${pay.id}_")
                    prefixes.add("pay_overdue_${pay.id}_")
                    scheduledInstallmentDao.clearLegacyPaymentReference(pay.id)
                    paymentDao.deletePayment(pay)
                }
            }

            prefixes.distinct()
        }
    }

    suspend fun terminateContractWithPenalty(
        tenant: TenantEntity,
        applyCancellationFee: Boolean,
        reason: String = "",
        languageCode: String = "ar"
    ) {
        vacateTenantUnitCollectingNotificationPrefixes(tenant, reason, applyCancellationFee, languageCode)
    }

    private suspend fun resolveCurrentIssuerNameLocked(): String {
        val currentUser = userAccountDao.getCurrentUserOnce()?.fullName?.trim().orEmpty()
        if (currentUser.isNotBlank()) return currentUser
        val settings = settingsDataStore.settingsFlow.first()
        return settings.ownerName.trim()
    }

    @androidx.annotation.VisibleForTesting
    internal var midSavePaymentFailureHook: (() -> Unit)? = null

    private fun parseValidPositiveHalalas(amount: Double): Long {
        if (!amount.isFinite() || amount <= 0.0 || amount > 1_000_000_000_000.0) {
            throw IllegalArgumentException("يرجى إدخال مبلغ صحيح أكبر من صفر.")
        }
        val decimal = runCatching { BigDecimal.valueOf(amount) }.getOrNull()
            ?: throw IllegalArgumentException("صيغة المبلغ غير صالحة.")
        if (decimal.stripTrailingZeros().scale() > 2) {
            throw IllegalArgumentException("الحد الأقصى للمنازل العشرية في المبلغ هو منزلتان.")
        }
        val halalas = runCatching { MoneyHalala.toHalalas(decimal) }.getOrNull() ?: 0L
        if (halalas <= 0L) {
            throw IllegalArgumentException("يرجى إدخال مبلغ صحيح أكبر من صفر.")
        }
        return halalas
    }

    data class SavePaymentOutcome(
        val paymentId: Long,
        val receiptNumber: String,
        val unallocatedNoScheduleRent: Boolean = false
    )

    suspend fun savePayment(payment: PaymentEntity): Long =
        savePaymentWithOutcome(payment).paymentId

    suspend fun savePaymentWithOutcome(payment: PaymentEntity): SavePaymentOutcome {
        return database.withTransaction {
            Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)
            val now = System.currentTimeMillis()
            val amountHalalas = parseValidPositiveHalalas(payment.amount)

            val tenant = payment.tenantId?.let { tid -> tenantDao.getTenantById(tid) }
            if (payment.tenantId != null && tenant == null) {
                throw IllegalStateException("المستأجر المحدد غير موجود.")
            }

            val resolvedPayerName = payment.tenantNameSnapshot.trim()
                .ifBlank { tenant?.fullName?.trim().orEmpty() }
            if (resolvedPayerName.isBlank()) {
                throw IllegalArgumentException("يرجى اختيار المستأجر أو إدخال اسم الدافع.")
            }

            if (payment.id == 0L && !payment.sourceKey.isNullOrBlank()) {
                val existingBySource = paymentDao.getBySourceKey(payment.sourceSystem, payment.sourceKey)
                if (existingBySource != null) {
                    throw IllegalStateException("تم تسجيل هذا السند مسبقاً ولا يمكن تكرار التخصيص.")
                }
            }

            val tenantSchedules = payment.tenantId?.let { tid ->
                paymentScheduleDao.getSchedulesForTenantOnce(tid)
                    .sortedWith(
                        compareByDescending<PaymentScheduleEntity> { it.isActive }
                            .thenByDescending { it.updatedAtMillis }
                            .thenByDescending { it.id }
                    )
            }.orEmpty()
            val tenantInstallments = payment.tenantId?.let { tid ->
                scheduledInstallmentDao.getInstallmentsForTenantOnce(tid)
            }.orEmpty()
            val confirmedRentInstallments = tenantInstallments.filter {
                PaymentBondClassifier.isContractScheduleInstallment(it) &&
                    it.approvalState == InstallmentApprovalState.CONFIRMED.name
            }

            if (payment.sourceSystem == ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT) {
                if (payment.categoryEnum != PaymentCategory.ADVANCE) {
                    throw IllegalArgumentException("نوع السند غير متوافق مع دفعة الإيجار المقدمة.")
                }
                if (ReceiptProvenance.containsExplicitNonRentFeeOrEarnest(payment.notes)) {
                    throw IllegalArgumentException("العربون أو التأمين أو الرسوم يجب تسجيلها كمبلغ إضافي خارج الإيجار وليس كدفعة مقدمة للإيجار.")
                }
                val hasActiveContract = tenant != null &&
                    tenant.isActive &&
                    (tenantSchedules.any { it.isActive } || confirmedRentInstallments.isNotEmpty())
                if (!hasActiveContract) {
                    throw IllegalStateException("لا يمكن تسجيل دفعة مقدمة للإيجار بدون مستأجر مرتبط بعقد نشط وجدول دفعات.")
                }
            }

            if (payment.sourceSystem == ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT) {
                if (payment.categoryEnum != PaymentCategory.RENT) {
                    throw IllegalArgumentException("نوع السند غير متوافق مع سند تحصيل الإيجار.")
                }
                if (ReceiptProvenance.containsExplicitNonRentFeeOrEarnest(payment.notes)) {
                    throw IllegalArgumentException("الوصف يتضمن عربوناً أو تأميناً أو رسوماً صريحة؛ أُوقف التخصيص التلقائي للإيجار. يرجى اختيار التصنيف الصحيح.")
                }
            } else if (
                payment.id == 0L &&
                payment.categoryEnum == PaymentCategory.RENT &&
                payment.installmentId == null &&
                payment.statusEnum == PaymentStatus.PAID &&
                payment.sourceSystem.isBlank() &&
                ReceiptProvenance.containsExplicitNonRentFeeOrEarnest(payment.notes)
            ) {
                throw IllegalArgumentException("الوصف يتضمن عربوناً أو تأميناً أو رسوماً صريحة؛ أُوقف التخصيص التلقائي للإيجار. يرجى اختيار التصنيف الصحيح.")
            }

            val isRentOrAdvanceFifoCandidate = payment.id == 0L &&
                payment.statusEnum == PaymentStatus.PAID &&
                (
                    payment.sourceSystem == ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT ||
                        (payment.categoryEnum == PaymentCategory.RENT &&
                            payment.installmentId == null &&
                            (payment.sourceSystem == ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT ||
                                payment.sourceSystem.isBlank()))
                    )

            val preferredScheduleId = if (payment.scheduleId == null && isRentOrAdvanceFifoCandidate && payment.tenantId != null) {
                tenantSchedules.firstOrNull { it.isActive }?.id
                    ?: tenantSchedules.firstOrNull()?.id
                    ?: confirmedRentInstallments.firstOrNull()?.scheduleId
            } else {
                payment.scheduleId
            }

            val issuer = if (payment.statusEnum == PaymentStatus.PAID && payment.issuedByName.isBlank()) {
                resolveCurrentIssuerNameLocked()
            } else {
                payment.issuedByName
            }
            val normalizedPaidMillis = if (payment.statusEnum == PaymentStatus.PAID) {
                payment.paidDateMillis ?: now
            } else {
                payment.paidDateMillis
            }
            val normalized = payment.copy(
                tenantNameSnapshot = resolvedPayerName,
                receiptNumber = if (payment.receiptNumber.isBlank()) generateReceiptNumber("REC") else payment.receiptNumber,
                issuedByName = issuer,
                paidDateMillis = normalizedPaidMillis,
                scheduleId = preferredScheduleId
            )

            val savedId = if (normalized.id == 0L) {
                paymentDao.insertPayment(normalized)
            } else {
                val updated = if (normalized.sourceSystem == "MICROSOFT_TODO") {
                    normalized.copy(isManuallyEdited = true)
                } else normalized
                paymentDao.updatePayment(updated)
                updated.id
            }

            val savedPayment = normalized.copy(id = savedId)
            var unallocatedNoScheduleRent = false
            if (savedPayment.statusEnum == PaymentStatus.PAID) {
                val existingLinkedTxs = paymentCollectionDao.getByLegacyPaymentIdOnce(savedId)
                val existingDirectTx = paymentCollectionDao.getByTransactionKey("LEGACY_TX_$savedId")
                if (existingLinkedTxs.isEmpty() && existingDirectTx == null) {
                    when {
                        savedPayment.sourceSystem == ReceiptProvenance.SOURCE_DIRECT_ADDITIONAL_RECEIPT -> {
                            insertIsolatedAdditionalReceiptSliceLocked(
                                payment = savedPayment,
                                amountHalalas = amountHalalas,
                                paidAtMillis = normalizedPaidMillis ?: now
                            )
                        }
                        isRentOrAdvanceFifoCandidate &&
                            savedPayment.tenantId != null &&
                            confirmedRentInstallments.isNotEmpty() -> {
                            distributePaidReceiptFifoLocked(
                                savedPayment = savedPayment,
                                amountHalalas = amountHalalas,
                                confirmedRentInstallments = confirmedRentInstallments,
                                paidAtMillis = normalizedPaidMillis ?: now,
                                nowMillis = now
                            )
                        }
                        isRentOrAdvanceFifoCandidate &&
                            savedPayment.categoryEnum == PaymentCategory.RENT -> {
                            insertUnscheduledRentReceiptForReviewLocked(
                                payment = savedPayment,
                                amountHalalas = amountHalalas,
                                paidAtMillis = normalizedPaidMillis ?: now,
                                nowMillis = now,
                                scheduleId = preferredScheduleId,
                                scheduleKey = tenantSchedules.firstOrNull()?.scheduleKey
                            )
                            unallocatedNoScheduleRent = true
                        }
                        else -> {
                            syncLegacyPaidPaymentIntoV14Locked(savedPayment)
                        }
                    }
                }
            }

            midSavePaymentFailureHook?.invoke()
            SavePaymentOutcome(
                paymentId = savedId,
                receiptNumber = savedPayment.receiptNumber,
                unallocatedNoScheduleRent = unallocatedNoScheduleRent
            )
        }
    }

    private suspend fun insertIsolatedAdditionalReceiptSliceLocked(
        payment: PaymentEntity,
        amountHalalas: Long,
        paidAtMillis: Long
    ) {
        val txKey = "LEGACY_TX_${payment.id}"
        if (paymentCollectionDao.getByTransactionKey(txKey) != null) return
        paymentCollectionDao.insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = txKey,
                installmentId = null,
                installmentKey = null,
                tenantId = payment.tenantId,
                propertyId = payment.propertyId,
                unitId = payment.unitId,
                tenantNameSnapshot = payment.tenantNameSnapshot,
                propertyNameSnapshot = payment.propertyNameSnapshot,
                unitNumberSnapshot = payment.unitNumberSnapshot,
                receiptNumber = payment.receiptNumber,
                internalReferenceCode = if (payment.receiptNumber.isBlank()) "INT-PAY-${payment.id}" else "",
                amountHalalas = amountHalalas,
                paymentMethod = payment.paymentMethod,
                collectedAtMillis = paidAtMillis,
                recordedAtMillis = payment.createdAt.takeIf { it > 0L } ?: paidAtMillis,
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name,
                allocatedAtMillis = null,
                notes = payment.notes,
                legacyPaymentId = payment.id
            )
        )
    }

    private suspend fun insertUnscheduledRentReceiptForReviewLocked(
        payment: PaymentEntity,
        amountHalalas: Long,
        paidAtMillis: Long,
        nowMillis: Long,
        scheduleId: Long?,
        scheduleKey: String?
    ) {
        val txKey = "LEGACY_TX_${payment.id}"
        if (paymentCollectionDao.getByTransactionKey(txKey) != null) return
        val rootToken = "[CREDIT_ROOT=$txKey|ORIG_H=$amountHalalas]"
        val cleanNotes = payment.notes
            .replace(Regex("""\[CREDIT_ROOT=[^\]]+\]"""), "")
            .trim()
        val reviewLine = "تحصيل إيجار بانتظار المراجعة: لا يوجد جدول أقساط معتمد للمستأجر"
        val combinedNotes = listOf(cleanNotes, reviewLine, rootToken)
            .filter { it.isNotBlank() }
            .joinToString("\n")

        paymentCollectionDao.insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = txKey,
                installmentId = null,
                installmentKey = null,
                tenantId = payment.tenantId,
                propertyId = payment.propertyId,
                unitId = payment.unitId,
                tenantNameSnapshot = payment.tenantNameSnapshot,
                propertyNameSnapshot = payment.propertyNameSnapshot,
                unitNumberSnapshot = payment.unitNumberSnapshot,
                receiptNumber = payment.receiptNumber,
                internalReferenceCode = if (payment.receiptNumber.isBlank()) "INT-PAY-${payment.id}" else "",
                amountHalalas = amountHalalas,
                paymentMethod = payment.paymentMethod,
                collectedAtMillis = paidAtMillis,
                recordedAtMillis = payment.createdAt.takeIf { it > 0L } ?: paidAtMillis,
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name,
                allocatedAtMillis = null,
                notes = combinedNotes,
                legacyPaymentId = payment.id
            )
        )
        contractScheduleAuditDao.insertAuditLog(
            ContractScheduleAuditLogEntity(
                auditKey = "AUDIT:UNSCHEDULED_RENT:$txKey:$nowMillis",
                tenantId = payment.tenantId,
                scheduleId = scheduleId,
                scheduleKey = scheduleKey ?: "NO_SCHEDULE_${payment.tenantId ?: 0L}",
                actionType = "UNSCHEDULED_RENT_RECEIPT_SAVED",
                reason = "حفظ سند الإيجار (${payment.receiptNumber}) كتحصيل غير مخصص للمراجعة لعدم وجود جدول أقساط معتمد مع حفظ مصدره (${payment.sourceSystem.ifBlank { PaymentCategory.RENT.name }}).",
                previousValuesSummary = "receiptId=${payment.id},category=${payment.category},sourceSystem=${payment.sourceSystem}",
                newValuesSummary = "txKey=$txKey,status=UNALLOCATED_REVIEW,origH=$amountHalalas",
                createdAtMillis = nowMillis
            )
        )
    }

    private suspend fun distributePaidReceiptFifoLocked(
        savedPayment: PaymentEntity,
        amountHalalas: Long,
        confirmedRentInstallments: List<ScheduledInstallmentEntity>,
        paidAtMillis: Long,
        nowMillis: Long
    ) {
        val rootKey = "LEGACY_TX_${savedPayment.id}"
        val rootToken = "[CREDIT_ROOT=$rootKey|ORIG_H=$amountHalalas]"
        val cleanNotes = savedPayment.notes
            .replace(Regex("""\[CREDIT_ROOT=[^\]]+\]"""), "")
            .trim()
        val sliceNotes = listOf(cleanNotes, rootToken)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val recordedAt = savedPayment.createdAt.takeIf { it > 0L } ?: paidAtMillis
        val today = RiyadhDate.today(nowMillis)

        val orderedOpenInstallments = confirmedRentInstallments
            .sortedWith(
                compareBy<ScheduledInstallmentEntity>(
                    { it.dueDateMillis },
                    { it.dueDateIso },
                    { it.periodIndex.takeIf { p -> p > 0 } ?: Int.MAX_VALUE },
                    { it.id }
                )
            )
            .mapNotNull { inst ->
                val alreadyAllocated = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
                val remaining = (inst.expectedHalalas - alreadyAllocated).coerceAtLeast(0L)
                if (remaining > 0L) inst to remaining else null
            }

        var remainingToAllocate = amountHalalas
        var isFirstSlice = true
        val touchedScheduleIds = linkedSetOf<Long>()
        val allocatedDescriptions = mutableListOf<String>()

        for ((inst, openRemaining) in orderedOpenInstallments) {
            if (remainingToAllocate <= 0L) break
            val allocateNow = minOf(remainingToAllocate, openRemaining)
            val txKey = if (isFirstSlice) rootKey else "CARRY:$rootKey:v1:${inst.id}"
            if (paymentCollectionDao.getByTransactionKey(txKey) == null) {
                paymentCollectionDao.insertCollection(
                    PaymentCollectionTransactionEntity(
                        transactionKey = txKey,
                        installmentId = inst.id,
                        installmentKey = inst.installmentKey,
                        tenantId = inst.tenantId ?: savedPayment.tenantId,
                        propertyId = savedPayment.propertyId ?: inst.propertyId,
                        unitId = savedPayment.unitId ?: inst.unitId,
                        tenantNameSnapshot = savedPayment.tenantNameSnapshot.ifBlank { inst.tenantNameSnapshot },
                        propertyNameSnapshot = savedPayment.propertyNameSnapshot.ifBlank { inst.propertyNameSnapshot },
                        unitNumberSnapshot = savedPayment.unitNumberSnapshot.ifBlank { inst.unitNumberSnapshot },
                        receiptNumber = savedPayment.receiptNumber,
                        internalReferenceCode = if (savedPayment.receiptNumber.isBlank()) "INT-PAY-${savedPayment.id}" else "",
                        amountHalalas = allocateNow,
                        paymentMethod = savedPayment.paymentMethod,
                        collectedAtMillis = paidAtMillis,
                        recordedAtMillis = recordedAt,
                        allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                        allocatedAtMillis = paidAtMillis,
                        notes = sliceNotes,
                        legacyPaymentId = savedPayment.id
                    )
                )
            }
            val verifiedSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
            check(verifiedSum <= inst.expectedHalalas) {
                "FIFO allocation exceeded expectedHalalas for installment ${inst.id}: $verifiedSum > ${inst.expectedHalalas}"
            }
            val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                inst.toDomain().copy(collectedHalalas = verifiedSum),
                today
            )
            scheduledInstallmentDao.updateInstallment(
                inst.copy(
                    collectedHalalas = verifiedSum,
                    status = resolvedStatus.name,
                    updatedAtMillis = nowMillis
                )
            )
            inst.scheduleId?.let { touchedScheduleIds += it }
            allocatedDescriptions += "${inst.installmentKey}=${allocateNow}H(${resolvedStatus.name})"
            remainingToAllocate -= allocateNow
            isFirstSlice = false
        }

        if (remainingToAllocate > 0L) {
            val remKey = if (isFirstSlice) rootKey else "REM:$rootKey:v1"
            if (paymentCollectionDao.getByTransactionKey(remKey) == null) {
                paymentCollectionDao.insertCollection(
                    PaymentCollectionTransactionEntity(
                        transactionKey = remKey,
                        installmentId = null,
                        installmentKey = null,
                        tenantId = savedPayment.tenantId,
                        propertyId = savedPayment.propertyId,
                        unitId = savedPayment.unitId,
                        tenantNameSnapshot = savedPayment.tenantNameSnapshot,
                        propertyNameSnapshot = savedPayment.propertyNameSnapshot,
                        unitNumberSnapshot = savedPayment.unitNumberSnapshot,
                        receiptNumber = savedPayment.receiptNumber,
                        internalReferenceCode = if (savedPayment.receiptNumber.isBlank()) "INT-PAY-${savedPayment.id}" else "",
                        amountHalalas = remainingToAllocate,
                        paymentMethod = savedPayment.paymentMethod,
                        collectedAtMillis = paidAtMillis,
                        recordedAtMillis = recordedAt,
                        allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                        allocatedAtMillis = null,
                        notes = sliceNotes,
                        legacyPaymentId = savedPayment.id
                    )
                )
            }
        }

        for (schId in touchedScheduleIds) {
            recalculateScheduleTotalLocked(schId, nowMillis)
        }

        val actionType = if (savedPayment.categoryEnum == PaymentCategory.ADVANCE) {
            "ADVANCE_RENT_FIFO_APPLIED"
        } else {
            "RENT_RECEIPT_FIFO_APPLIED"
        }
        val firstSchId = touchedScheduleIds.firstOrNull() ?: savedPayment.scheduleId
        val firstSchKey = orderedOpenInstallments.firstOrNull()?.first?.scheduleKey ?: "SCHED_${firstSchId ?: 0L}"
        contractScheduleAuditDao.insertAuditLog(
            ContractScheduleAuditLogEntity(
                auditKey = "AUDIT:FIFO_SAVE:$rootKey:$nowMillis",
                tenantId = savedPayment.tenantId,
                scheduleId = firstSchId,
                scheduleKey = firstSchKey,
                actionType = actionType,
                reason = "توزيع FIFO تلقائي للسند ${savedPayment.receiptNumber} (${MoneyHalala.toBigDecimalMajor(amountHalalas)})",
                previousValuesSummary = "receiptId=${savedPayment.id},origH=$amountHalalas",
                newValuesSummary = "allocated=[${allocatedDescriptions.joinToString(";")}],unallocatedH=$remainingToAllocate",
                createdAtMillis = nowMillis
            )
        )
    }

    @androidx.annotation.VisibleForTesting
    internal var midReversalFailureHook: (() -> Unit)? = null

    suspend fun markPaymentPaid(payment: PaymentEntity) {
        database.withTransaction {
            val current = if (payment.id > 0L) {
                paymentDao.getAllPaymentsOnce().find { it.id == payment.id } ?: return@withTransaction
            } else {
                payment
            }
            if (current.statusEnum == PaymentStatus.PAID) {
                syncLegacyPaidPaymentIntoV14Locked(current)
                return@withTransaction
            }
            val linkedInst = current.installmentId?.let { scheduledInstallmentDao.getByIdOnce(it) }
                ?: if (current.id > 0L) {
                    current.tenantId?.let { tid ->
                        scheduledInstallmentDao.getInstallmentsForTenantOnce(tid)
                            .firstOrNull { it.legacyPaymentId == current.id }
                    }
                } else null
            if (linkedInst != null &&
                linkedInst.status != InstallmentStatus.CANCELLED.name &&
                linkedInst.approvalState != InstallmentApprovalState.CONFIRMED.name
            ) {
                throw IllegalStateException(
                    "لا يمكن التحصيل على قسط غير معتمد بانتظار المراجعة (${linkedInst.installmentKey}). يرجى اعتماده أولاً."
                )
            }
            if (linkedInst != null && linkedInst.status != InstallmentStatus.CANCELLED.name) {
                val alreadyAllocated = paymentCollectionDao.getAllocatedSumForInstallmentOnce(linkedInst.id)
                val remainingOnInst = (linkedInst.expectedHalalas - alreadyAllocated).coerceAtLeast(0L)
                if (remainingOnInst <= 0L) {
                    throw IllegalStateException("تم سداد هذا القسط بالكامل مسبقاً ولا يمكن إعادة تحصيله.")
                }
            }
            val issuer = if (current.issuedByName.isBlank()) resolveCurrentIssuerNameLocked() else current.issuedByName
            val updated = current.copy(
                status = PaymentStatus.PAID.name,
                paidDateMillis = System.currentTimeMillis(),
                issuedByName = issuer,
                isManuallyEdited = current.isManuallyEdited || current.sourceSystem == "MICROSOFT_TODO"
            )
            paymentDao.updatePayment(updated)
            syncLegacyPaidPaymentIntoV14Locked(updated)
        }
    }

    data class UnifiedPaymentConfirmationResult(
        val paidReceipt: PaymentEntity,
        val createdDebt: PaymentEntity?,
        val settledCount: Int
    )

    suspend fun confirmPaymentsUnified(
        sourcePayments: List<PaymentEntity>,
        extraItems: List<ExtraPaymentLineItem>,
        isPartial: Boolean,
        paidAmount: Double,
        paymentMethod: PaymentMethod,
        userNotes: String,
        languageCode: String = "ar"
    ): UnifiedPaymentConfirmationResult {
        return database.withTransaction {
            val currentPaymentsById = paymentDao.getAllPaymentsOnce().associateBy { it.id }
            val resolvedAll = sourcePayments
                .mapNotNull { src -> currentPaymentsById[src.id] ?: src.takeIf { it.id == 0L } }
                .distinctBy { it.id }
                .sortedWith(compareBy<PaymentEntity> { it.dueDateMillis }.thenBy { it.id })

            require(resolvedAll.isNotEmpty()) { "At least one payment is required for confirmation." }
            val unpaidSources = resolvedAll.filter { it.isUnpaidOpen }
            if (unpaidSources.isEmpty()) {
                return@withTransaction UnifiedPaymentConfirmationResult(
                    paidReceipt = resolvedAll.first(),
                    createdDebt = null,
                    settledCount = 0
                )
            }
            val resolvedSources = unpaidSources

            val allInstallmentsSnapshot = scheduledInstallmentDao.getAllInstallmentsOnce()
            val allInstallmentsById = allInstallmentsSnapshot.associateBy { it.id }
            val blockingPendingReview = resolvedSources.firstNotNullOfOrNull { src ->
                val direct = src.installmentId?.let { allInstallmentsById[it] }
                val byLegacy = if (src.id > 0L) {
                    allInstallmentsSnapshot.firstOrNull { it.legacyPaymentId == src.id }
                } else null
                val candidate = direct ?: byLegacy
                candidate?.takeIf {
                    it.status != InstallmentStatus.CANCELLED.name &&
                        it.approvalState != InstallmentApprovalState.CONFIRMED.name
                }
            }
            if (blockingPendingReview != null) {
                throw IllegalStateException(
                    if (languageCode == "en") {
                        "Cannot collect payment for an unapproved (pending review) installment (${blockingPendingReview.installmentKey}). Please confirm it first."
                    } else {
                        "لا يمكن التحصيل على قسط غير معتمد بانتظار المراجعة (${blockingPendingReview.installmentKey}). يرجى اعتماده أولاً."
                    }
                )
            }

            val isEn = languageCode == "en"
            val now = System.currentTimeMillis()
            val cleanExtras = extraItems
                .filter { it.amount > 0.0 }
                .map { item ->
                    item.copy(
                        title = item.title.trim().ifBlank {
                            if (isEn) "Additional Item" else "بند إضافي"
                        }
                    )
                }

            fun fmtPlain(value: Double): String {
                val rounded = kotlin.math.round(value * 100.0) / 100.0
                return if (kotlin.math.abs(rounded - rounded.toLong()) < 0.005) {
                    rounded.toLong().toString()
                } else {
                    String.format(java.util.Locale.US, "%.2f", rounded)
                }
            }

            val remainingInstHalalasCache = mutableMapOf<Long, Long>()
            var baseTotalHalalas = 0L
            for (src in resolvedSources) {
                val recordedHalalas = MoneyHalala.toHalalas(src.amount.coerceAtLeast(0.0))
                val linkedInst = (src.installmentId?.let { allInstallmentsById[it] }
                    ?: if (src.id > 0L) allInstallmentsSnapshot.firstOrNull { it.legacyPaymentId == src.id } else null)
                    ?.takeIf { it.status != InstallmentStatus.CANCELLED.name }
                if (linkedInst != null) {
                    val availableOnInst = remainingInstHalalasCache.getOrPut(linkedInst.id) {
                        val allocatedSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(linkedInst.id)
                        (linkedInst.expectedHalalas - allocatedSum).coerceAtLeast(0L)
                    }
                    val allocatedSumBefore = (linkedInst.expectedHalalas - availableOnInst).coerceAtLeast(0L)
                    val collectibleHalalas = if (allocatedSumBefore > 0L) {
                        minOf(recordedHalalas, availableOnInst)
                    } else {
                        recordedHalalas
                    }
                    remainingInstHalalasCache[linkedInst.id] = (availableOnInst - collectibleHalalas).coerceAtLeast(0L)
                    baseTotalHalalas += collectibleHalalas
                } else {
                    baseTotalHalalas += recordedHalalas
                }
            }
            if (baseTotalHalalas <= 0L && cleanExtras.isEmpty()) {
                throw IllegalStateException(
                    if (isEn) "Selected obligations are already settled in full."
                    else "المستحقات المحددة مسددة بالكامل مسبقاً."
                )
            }
            val baseTotal = MoneyHalala.toDisplayDouble(baseTotalHalalas)
            val extrasTotal = cleanExtras.sumOf { it.amount }
            val grandTotal = (kotlin.math.round((baseTotal + extrasTotal) * 100.0) / 100.0).coerceAtLeast(0.0)
            val effectivePaid = if (isPartial && grandTotal >= 0.01) {
                (kotlin.math.round(paidAmount.coerceIn(0.01, grandTotal) * 100.0) / 100.0)
            } else {
                grandTotal
            }
            val rawRemaining = grandTotal - effectivePaid
            val remainingDebt = if (rawRemaining < 0.01) 0.0 else (kotlin.math.round(rawRemaining * 100.0) / 100.0)

            val primary = resolvedSources.first()
            val isSettlingDebtOnly = resolvedSources.all { it.categoryEnum == PaymentCategory.DEBT }
            val unifiedReceiptNumber = when {
                resolvedSources.size == 1 && !isSettlingDebtOnly && primary.receiptNumber.isNotBlank() -> primary.receiptNumber
                else -> generateReceiptNumber("REC")
            }
            val singleSourceCategory = resolvedSources.map { it.category }.distinct().singleOrNull()
            val unifiedCategory = when {
                resolvedSources.size == 1 && !isSettlingDebtOnly -> primary.category
                isSettlingDebtOnly -> PaymentCategory.DEBT.name
                singleSourceCategory != null -> singleSourceCategory
                resolvedSources.all { it.category == PaymentCategory.RENT.name } -> PaymentCategory.RENT.name
                else -> PaymentCategory.OTHER_FEE.name
            }

            val mergedNoteParts = mutableListOf<String>()
            if (resolvedSources.size > 1) {
                val refs = resolvedSources.joinToString(if (isEn) ", " else "، ") { src ->
                    "${src.receiptNumber.ifBlank { "#${src.id}" }} (${fmtPlain(src.amount)})"
                }
                mergedNoteParts += if (isEn) {
                    "Unified receipt for ${resolvedSources.size} items: $refs"
                } else {
                    "إيصال موحد لـ ${resolvedSources.size} سندات: $refs"
                }
            } else if (isSettlingDebtOnly) {
                mergedNoteParts += if (isEn) {
                    "Debt settlement (${primary.receiptNumber})"
                } else {
                    "سداد مديونية (${primary.receiptNumber})"
                }
            }
            if (cleanExtras.isNotEmpty()) {
                val extrasDesc = cleanExtras.joinToString(if (isEn) ", " else "، ") {
                    "+ ${it.title} (${fmtPlain(it.amount)})"
                }
                mergedNoteParts += if (isEn) "Added items: $extrasDesc" else "بنود مضافة: $extrasDesc"
            }
            if (remainingDebt > 0.0) {
                mergedNoteParts += if (isEn) {
                    "Partial payment: Total ${fmtPlain(grandTotal)} • Paid ${fmtPlain(effectivePaid)} • Remaining balance ${fmtPlain(remainingDebt)}"
                } else {
                    "دفع جزئي: الإجمالي ${fmtPlain(grandTotal)} • المدفوع ${fmtPlain(effectivePaid)} • المتبقي على السند ${fmtPlain(remainingDebt)}"
                }
            }
            val cleanUserNotes = userNotes.trim()
            if (cleanUserNotes.isNotBlank()) {
                mergedNoteParts += cleanUserNotes
            }
            val combinedNotes = mergedNoteParts.joinToString("\n").ifBlank { primary.notes }

            val distinctTenants = resolvedSources.mapNotNull { it.tenantId }.distinct()
            val singleTenantId = if (distinctTenants.size == 1) distinctTenants.first() else primary.tenantId
            val tenantSnapshot = resolvedSources.map { it.tenantNameSnapshot.trim() }.filter { it.isNotBlank() }.distinct().let { names ->
                if (names.size <= 1) primary.tenantNameSnapshot else names.joinToString(" • ")
            }
            val distinctUnitIds = resolvedSources.mapNotNull { it.unitId }.distinct()
            val unifiedUnitId = if (distinctUnitIds.size <= 1) primary.unitId else null
            val unitSnapshot = resolvedSources.map { it.unitNumberSnapshot.trim() }.filter { it.isNotBlank() }.distinct().let { units ->
                if (units.isEmpty()) primary.unitNumberSnapshot
                else if (units.size == 1) units.first()
                else units.joinToString(if (isEn) ", " else "، ")
            }
            val propertySnapshot = resolvedSources.map { it.propertyNameSnapshot.trim() }.filter { it.isNotBlank() }.distinct().let { props ->
                if (props.isEmpty()) primary.propertyNameSnapshot
                else if (props.size == 1) props.first()
                else props.joinToString(" • ")
            }

            // Resolve linked installment metadata cleanly ONLY for contract rent payments or
            // remainder debts tied to a contract rent installment. Brokerage fees, security deposits,
            // and other extra fees MUST NEVER receive schedule installment codes or indices.
            val schedulesById = paymentScheduleDao.getAllSchedulesOnce().associateBy { it.id }
            val tenantInstallments = singleTenantId?.let {
                scheduledInstallmentDao.getInstallmentsForTenantOnce(it)
                    .filter { inst -> inst.status != InstallmentStatus.CANCELLED.name }
            }.orEmpty()
            val primaryDueIso = RiyadhDate.fromEpochMillis(primary.dueDateMillis).toIsoDate()
            val candidateLinkedInstallment = primary.installmentId?.let { iid ->
                scheduledInstallmentDao.getByIdOnce(iid)
            } ?: resolvedSources.firstNotNullOfOrNull { src ->
                tenantInstallments.firstOrNull { inst ->
                    (src.id > 0L && inst.legacyPaymentId == src.id) ||
                        (src.category == PaymentCategory.RENT.name &&
                            inst.category == PaymentCategory.RENT.name &&
                            RiyadhDate.fromEpochMillis(src.dueDateMillis).toIsoDate() == inst.dueDateIso)
                }
            } ?: if (primary.category == PaymentCategory.RENT.name) {
                tenantInstallments.firstOrNull {
                    it.category == PaymentCategory.RENT.name && it.dueDateIso == primaryDueIso
                }
            } else null

            val allowContractSequenceLink = PaymentBondClassifier.canCategoryCarryContractSequence(
                category = PaymentCategory.entries.find { it.name == unifiedCategory } ?: primary.categoryEnum,
                linkedInstallment = candidateLinkedInstallment
            )
            val linkedInstallment = if (allowContractSequenceLink) {
                candidateLinkedInstallment?.takeIf { PaymentBondClassifier.isContractScheduleInstallment(it) }
            } else null
            val resolvedScheduleId = if (allowContractSequenceLink) {
                primary.scheduleId ?: linkedInstallment?.scheduleId
            } else null
            val resolvedInstallmentId = if (allowContractSequenceLink) {
                primary.installmentId ?: linkedInstallment?.id
            } else null
            val resolvedInstallmentCode = if (allowContractSequenceLink) {
                when {
                    linkedInstallment != null -> {
                        val sch = (linkedInstallment.scheduleId ?: resolvedScheduleId)?.let { schedulesById[it] }
                        val seq = sch?.planSequence ?: 0
                        if (seq > 0 && linkedInstallment.periodIndex > 0) {
                            "$seq/${linkedInstallment.periodIndex}"
                        } else {
                            primary.installmentCode
                        }
                    }
                    primary.installmentCode.isNotBlank() -> primary.installmentCode
                    else -> ""
                }
            } else ""
            val issuerName = primary.issuedByName.ifBlank { resolveCurrentIssuerNameLocked() }

            val deletedMergedIds = resolvedSources.drop(1).mapNotNull { it.id.takeIf { id -> id != 0L } }.toSet()
            resolvedSources.drop(1).forEach { extraSource ->
                if (extraSource.id != 0L) {
                    scheduledInstallmentDao.clearLegacyPaymentReference(extraSource.id)
                    paymentDao.deletePayment(extraSource)
                }
            }
            stripDeletedPaymentIdsFromLegalActionsLocked(deletedMergedIds)

            val savedReceipt = if (remainingDebt > 0.0) {
                // P0 Decision 1: Partial payment remains on the original installment/claim without creating PaymentCategory.DEBT.
                val remainingStatus = resolveUnpaidPaymentStatus(primary.dueDateMillis, now)
                val remainingNotes = buildString {
                    append(primary.notes.trim())
                    if (cleanUserNotes.isNotBlank() && !primary.notes.contains(cleanUserNotes)) {
                        if (isNotEmpty()) append("\n")
                        append(cleanUserNotes)
                    }
                }
                val openPrimaryDraft = primary.copy(
                    receiptNumber = primary.receiptNumber.ifBlank { unifiedReceiptNumber },
                    tenantId = singleTenantId,
                    tenantNameSnapshot = tenantSnapshot,
                    propertyNameSnapshot = propertySnapshot,
                    unitId = unifiedUnitId,
                    unitNumberSnapshot = unitSnapshot,
                    category = unifiedCategory,
                    amount = remainingDebt,
                    paidDateMillis = null,
                    status = remainingStatus.name,
                    paymentMethod = paymentMethod.name,
                    notes = remainingNotes,
                    isManuallyEdited = primary.isManuallyEdited || primary.sourceSystem == "MICROSOFT_TODO",
                    scheduleId = resolvedScheduleId,
                    installmentId = resolvedInstallmentId,
                    installmentCode = resolvedInstallmentCode,
                    issuedByName = issuerName
                )
                val persistedOpenPrimary = if (openPrimaryDraft.id == 0L) {
                    val openId = paymentDao.insertPayment(openPrimaryDraft)
                    openPrimaryDraft.copy(id = openId)
                } else {
                    paymentDao.updatePayment(openPrimaryDraft)
                    openPrimaryDraft
                }

                val partialReceiptNumber = generateReceiptNumber("REC")
                val partialReceiptDraft = PaymentEntity(
                    receiptNumber = partialReceiptNumber,
                    tenantId = singleTenantId,
                    tenantNameSnapshot = tenantSnapshot,
                    propertyId = primary.propertyId,
                    propertyNameSnapshot = propertySnapshot,
                    unitId = unifiedUnitId,
                    unitNumberSnapshot = unitSnapshot,
                    category = unifiedCategory,
                    amount = effectivePaid,
                    dueDateMillis = primary.dueDateMillis,
                    paidDateMillis = now,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = paymentMethod.name,
                    notes = combinedNotes,
                    createdAt = now,
                    sourceSystem = "PARTIAL_RECEIPT",
                    sourceTaskId = persistedOpenPrimary.id.toString(),
                    sourceKey = "PARTIAL_${persistedOpenPrimary.id}_${now}_$partialReceiptNumber",
                    isManuallyEdited = primary.isManuallyEdited || primary.sourceSystem == "MICROSOFT_TODO",
                    scheduleId = resolvedScheduleId,
                    installmentId = resolvedInstallmentId,
                    installmentCode = resolvedInstallmentCode,
                    issuedByName = issuerName
                )
                val newReceiptId = paymentDao.insertPayment(partialReceiptDraft)
                val receiptEntity = partialReceiptDraft.copy(id = newReceiptId)

                syncUnifiedPaymentIntoV14Locked(
                    savedReceipt = receiptEntity,
                    settledSources = listOf(persistedOpenPrimary) + resolvedSources.drop(1),
                    effectivePaid = effectivePaid
                )
                receiptEntity
            } else {
                val updatedPrimary = primary.copy(
                    receiptNumber = unifiedReceiptNumber,
                    tenantId = singleTenantId,
                    tenantNameSnapshot = tenantSnapshot,
                    propertyNameSnapshot = propertySnapshot,
                    unitId = unifiedUnitId,
                    unitNumberSnapshot = unitSnapshot,
                    category = unifiedCategory,
                    amount = effectivePaid,
                    paidDateMillis = now,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = paymentMethod.name,
                    notes = combinedNotes,
                    isManuallyEdited = primary.isManuallyEdited || primary.sourceSystem == "MICROSOFT_TODO",
                    scheduleId = resolvedScheduleId,
                    installmentId = resolvedInstallmentId,
                    installmentCode = resolvedInstallmentCode,
                    issuedByName = issuerName
                )
                val receiptEntity = if (updatedPrimary.id == 0L) {
                    val newId = paymentDao.insertPayment(updatedPrimary)
                    updatedPrimary.copy(id = newId)
                } else {
                    paymentDao.updatePayment(updatedPrimary)
                    updatedPrimary
                }

                syncUnifiedPaymentIntoV14Locked(
                    savedReceipt = receiptEntity,
                    settledSources = resolvedSources,
                    effectivePaid = effectivePaid
                )
                receiptEntity
            }

            UnifiedPaymentConfirmationResult(
                paidReceipt = savedReceipt,
                createdDebt = null,
                settledCount = resolvedSources.size
            )
        }
    }

    private suspend fun syncUnifiedPaymentIntoV14Locked(
        savedReceipt: PaymentEntity,
        settledSources: List<PaymentEntity>,
        effectivePaid: Double
    ) {
        if (savedReceipt.id <= 0L) return
        val totalHalalas = MoneyHalala.toHalalas(effectivePaid.coerceAtLeast(0.0))
        if (totalHalalas <= 0L) return
        Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)

        val paidAt = savedReceipt.paidDateMillis ?: System.currentTimeMillis()
        var remainingToAllocate = totalHalalas
        val tenantIds = settledSources.mapNotNull { it.tenantId }.distinct()
        val candidateInstallments = if (tenantIds.isNotEmpty()) {
            tenantIds.flatMap { tid ->
                scheduledInstallmentDao.getInstallmentsForTenantOnce(tid)
            }
                .distinctBy { it.id }
                .filter {
                    it.status != InstallmentStatus.CANCELLED.name &&
                        it.approvalState == InstallmentApprovalState.CONFIRMED.name
                }
                .sortedWith(
                    compareByDescending<ScheduledInstallmentEntity> { inst ->
                        settledSources.any { it.id > 0L && inst.legacyPaymentId == it.id }
                    }.thenBy { it.dueDateIso }
                )
        } else emptyList()

        for (inst in candidateInstallments) {
            if (remainingToAllocate <= 0L) break
            val alreadyAllocated = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
            val remainingOnInst = (inst.expectedHalalas - alreadyAllocated).coerceAtLeast(0L)
            if (remainingOnInst <= 0L) continue

            val matchesSource = settledSources.any { src ->
                (src.installmentId != null && src.installmentId == inst.id) ||
                    (src.id > 0L && inst.legacyPaymentId == src.id) ||
                    (src.category == inst.category &&
                        RiyadhDate.fromEpochMillis(src.dueDateMillis).toIsoDate() == inst.dueDateIso)
            }
            if (!matchesSource) continue

            val allocateNow = minOf(remainingToAllocate, remainingOnInst)
            val txKey = "UNIFIED_TX_${savedReceipt.id}_INST_${inst.id}_$paidAt"
            if (paymentCollectionDao.getByTransactionKey(txKey) == null && allocateNow > 0L) {
                paymentCollectionDao.insertCollection(
                    PaymentCollectionTransactionEntity(
                        transactionKey = txKey,
                        installmentId = inst.id,
                        installmentKey = inst.installmentKey,
                        tenantId = inst.tenantId,
                        propertyId = inst.propertyId,
                        unitId = inst.unitId,
                        tenantNameSnapshot = savedReceipt.tenantNameSnapshot.ifBlank { inst.tenantNameSnapshot },
                        propertyNameSnapshot = savedReceipt.propertyNameSnapshot.ifBlank { inst.propertyNameSnapshot },
                        unitNumberSnapshot = savedReceipt.unitNumberSnapshot.ifBlank { inst.unitNumberSnapshot },
                        receiptNumber = savedReceipt.receiptNumber,
                        internalReferenceCode = "",
                        amountHalalas = allocateNow,
                        paymentMethod = savedReceipt.paymentMethod,
                        collectedAtMillis = paidAt,
                        recordedAtMillis = paidAt,
                        allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                        allocatedAtMillis = paidAt,
                        notes = savedReceipt.notes,
                        legacyPaymentId = savedReceipt.id
                    )
                )
                val newSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
                val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                    inst.toDomain().copy(collectedHalalas = newSum),
                    RiyadhDate.today()
                )
                scheduledInstallmentDao.updateInstallment(
                    inst.copy(
                        collectedHalalas = newSum,
                        status = resolvedStatus.name,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                remainingToAllocate -= allocateNow
            }
        }

        if (remainingToAllocate > 0L) {
            val unallocatedKey = "UNIFIED_TX_${savedReceipt.id}_UNALLOC_$paidAt"
            if (paymentCollectionDao.getByTransactionKey(unallocatedKey) == null) {
                paymentCollectionDao.insertCollection(
                    PaymentCollectionTransactionEntity(
                        transactionKey = unallocatedKey,
                        installmentId = null,
                        installmentKey = null,
                        tenantId = savedReceipt.tenantId,
                        propertyId = savedReceipt.propertyId,
                        unitId = savedReceipt.unitId,
                        tenantNameSnapshot = savedReceipt.tenantNameSnapshot,
                        propertyNameSnapshot = savedReceipt.propertyNameSnapshot,
                        unitNumberSnapshot = savedReceipt.unitNumberSnapshot,
                        receiptNumber = savedReceipt.receiptNumber,
                        internalReferenceCode = "",
                        amountHalalas = remainingToAllocate,
                        paymentMethod = savedReceipt.paymentMethod,
                        collectedAtMillis = paidAt,
                        recordedAtMillis = paidAt,
                        allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name,
                        allocatedAtMillis = null,
                        notes = savedReceipt.notes,
                        legacyPaymentId = savedReceipt.id
                    )
                )
            }
        }
    }

    suspend fun deletePayment(payment: PaymentEntity) {
        database.withTransaction {
            Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)
            val allPaymentsSnapshot = paymentDao.getAllPaymentsOnce()
            val current = if (payment.id > 0L) {
                allPaymentsSnapshot.find { it.id == payment.id }
            } else {
                payment
            } ?: return@withTransaction

            // Idempotency guard: never delete REVERSED receipts or stale PAID snapshots that were already reversed.
            if (current.statusEnum == PaymentStatus.REVERSED ||
                (payment.statusEnum == PaymentStatus.PAID && current.statusEnum != PaymentStatus.PAID)
            ) {
                return@withTransaction
            }

            if (current.statusEnum == PaymentStatus.PAID) {
                val defaultReason = "Reversed / Cancelled receipt #${current.receiptNumber.ifBlank { current.id.toString() }}"
                revertPaidPaymentLocked(
                    payment = payment,
                    current = current,
                    reason = defaultReason,
                    languageCode = "ar",
                    allPaymentsSnapshotInitial = allPaymentsSnapshot
                )
                return@withTransaction
            }

            val linkedCollections = paymentCollectionDao.getByLegacyPaymentIdOnce(current.id)
            val affectedInstallmentIds = linkedCollections.mapNotNull { it.installmentId }.toMutableSet()
            current.installmentId?.let { affectedInstallmentIds.add(it) }

            val now = System.currentTimeMillis()
            scheduledInstallmentDao.clearLegacyPaymentReference(current.id)
            stripDeletedPaymentIdsFromLegalActionsLocked(setOf(current.id))
            paymentDao.deletePayment(current)

            val today = RiyadhDate.today(now)
            for (instId in affectedInstallmentIds) {
                val inst = scheduledInstallmentDao.getByIdOnce(instId) ?: continue
                if (inst.status == InstallmentStatus.CANCELLED.name) continue
                val newSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(instId)
                val resolved = InstallmentStatusAutoUpdater.resolveStatus(
                    inst.toDomain().copy(collectedHalalas = newSum),
                    today
                )
                scheduledInstallmentDao.updateInstallment(
                    inst.copy(
                        collectedHalalas = newSum,
                        status = resolved.name,
                        updatedAtMillis = now
                    )
                )
            }
        }
    }

    data class PaymentReversalResult(
        val paymentId: Long,
        val wasPaid: Boolean,
        val updatedPayment: PaymentEntity?,
        val deletedUnpaid: Boolean,
        val reversedTransactionsCount: Int,
        val updatedInstallmentsCount: Int,
        val cleanedRemainderDebtId: Long? = null,
        val alreadyProcessed: Boolean = false,
        val rejectedUnpaidReversal: Boolean = false,
        val reopenedClaimId: Long? = null,
        val reopenedClaimIds: List<Long> = emptyList()
    )

    data class UnpaidClaimCancellationResult(
        val paymentId: Long,
        val cancelled: Boolean,
        val rejected: Boolean = false,
        val rejectionReason: String = "",
        val cancelledInstallmentId: Long? = null
    )

    private fun extractDirectPaymentIdFromTxKey(rawKey: String): Long? {
        val key = rawKey.trim()
        REV_LEGACY_TX_KEY_REGEX.matchEntire(key)?.let { return it.groupValues[1].toLongOrNull() }
        REV_UNIFIED_TX_KEY_REGEX.matchEntire(key)?.let { return it.groupValues[1].toLongOrNull() }
        return null
    }

    private fun normalizeReversalRootKey(rawRoot: String): String {
        val trimmed = rawRoot.trim()
        REV_LEGACY_TX_KEY_REGEX.matchEntire(trimmed)?.let { return "LEGACY_TX_${it.groupValues[1]}" }
        REV_UNIFIED_TX_KEY_REGEX.matchEntire(trimmed)?.let { return "LEGACY_TX_${it.groupValues[1]}" }
        return trimmed
    }

    private fun extractPaymentIdFromReversalRoot(root: String): Long? {
        val trimmed = root.trim()
        REV_LEGACY_TX_KEY_REGEX.matchEntire(trimmed)?.let { return it.groupValues[1].toLongOrNull() }
        REV_UNIFIED_TX_KEY_REGEX.matchEntire(trimmed)?.let { return it.groupValues[1].toLongOrNull() }
        return null
    }

    private fun extractCarryOrRemRawRoot(rawKey: String): String? {
        val key = rawKey.trim()
        REV_CARRY_OR_REM_KEY_REGEX.matchEntire(key)?.let { return it.groupValues[1].trim() }
        if (key.startsWith("CARRY:") || key.startsWith("REM:")) {
            val base = key.substringAfter(':').substringBefore(':').trim()
            if (base.isNotEmpty()) return base
        }
        return null
    }

    private fun collectMatchingReversalTransactions(
        paymentId: Long,
        allCollections: List<PaymentCollectionTransactionEntity>
    ): List<PaymentCollectionTransactionEntity> {
        if (paymentId <= 0L) return emptyList()

        val directSlices = allCollections.filter { tx ->
            tx.legacyPaymentId == paymentId ||
                extractDirectPaymentIdFromTxKey(tx.transactionKey) == paymentId
        }

        val ownedNormalizedRoots = linkedSetOf("LEGACY_TX_$paymentId")
        val ownedRawRootAliases = linkedSetOf("LEGACY_TX_$paymentId")

        for (tx in directSlices) {
            val rawKey = tx.transactionKey.trim()
            if (rawKey.isNotEmpty()) {
                val normalizedKeyRoot = normalizeReversalRootKey(rawKey)
                val keyPid = extractPaymentIdFromReversalRoot(normalizedKeyRoot)
                if (keyPid == null || keyPid == paymentId) {
                    ownedRawRootAliases += rawKey
                    ownedNormalizedRoots += normalizedKeyRoot
                }
            }
            val tokenRoot = REV_CREDIT_ROOT_TOKEN_REGEX.find(tx.notes)?.groupValues?.getOrNull(1)?.trim()
            if (!tokenRoot.isNullOrEmpty()) {
                val normalizedTokenRoot = normalizeReversalRootKey(tokenRoot)
                val tokenPid = extractPaymentIdFromReversalRoot(normalizedTokenRoot)
                if (tokenPid == null || tokenPid == paymentId) {
                    ownedRawRootAliases += tokenRoot
                    ownedNormalizedRoots += normalizedTokenRoot
                }
            }
            val proofRoot = CashCreditProofResolver.extractCreditRootKey(tx)
            val proofPid = extractPaymentIdFromReversalRoot(proofRoot)
            if (proofRoot.isNotBlank() && (proofPid == null || proofPid == paymentId)) {
                ownedNormalizedRoots += proofRoot
            }
        }

        val directIds = directSlices.map { if (it.id > 0L) "ID:${it.id}" else "KEY:${it.transactionKey}" }.toSet()

        return allCollections.filter { tx ->
            val identity = if (tx.id > 0L) "ID:${tx.id}" else "KEY:${tx.transactionKey}"
            if (identity in directIds) return@filter true
            if (tx.legacyPaymentId != null && tx.legacyPaymentId != paymentId) return@filter false

            val keyDirectPid = extractDirectPaymentIdFromTxKey(tx.transactionKey)
            if (keyDirectPid != null && keyDirectPid != paymentId) return@filter false

            val proofRoot = CashCreditProofResolver.extractCreditRootKey(tx)
            if (proofRoot in ownedNormalizedRoots) return@filter true

            val carryOrRemRaw = extractCarryOrRemRawRoot(tx.transactionKey)
            if (carryOrRemRaw != null &&
                (carryOrRemRaw in ownedRawRootAliases || normalizeReversalRootKey(carryOrRemRaw) in ownedNormalizedRoots)
            ) {
                return@filter true
            }

            val tokenRoot = REV_CREDIT_ROOT_TOKEN_REGEX.find(tx.notes)?.groupValues?.getOrNull(1)?.trim()
            if (!tokenRoot.isNullOrEmpty() &&
                (tokenRoot in ownedRawRootAliases || normalizeReversalRootKey(tokenRoot) in ownedNormalizedRoots)
            ) {
                return@filter true
            }

            false
        }.distinctBy { if (it.id > 0L) "ID:${it.id}" else "KEY:${it.transactionKey}" }
    }

    suspend fun revertPaymentTransaction(
        payment: PaymentEntity,
        reason: String,
        languageCode: String = "ar"
    ): PaymentReversalResult {
        return database.withTransaction {
            Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)
            val allPaymentsSnapshot = paymentDao.getAllPaymentsOnce()
            val current = if (payment.id > 0L) {
                allPaymentsSnapshot.find { it.id == payment.id }
            } else {
                payment
            } ?: return@withTransaction PaymentReversalResult(
                paymentId = payment.id,
                wasPaid = false,
                updatedPayment = null,
                deletedUnpaid = false,
                reversedTransactionsCount = 0,
                updatedInstallmentsCount = 0,
                alreadyProcessed = true
            )

            // Idempotency guard: if already REVERSED or PAID snapshot was already reverted, do nothing.
            if (current.statusEnum == PaymentStatus.REVERSED ||
                (payment.statusEnum == PaymentStatus.PAID && current.statusEnum != PaymentStatus.PAID)
            ) {
                return@withTransaction PaymentReversalResult(
                    paymentId = current.id,
                    wasPaid = false,
                    updatedPayment = current,
                    deletedUnpaid = false,
                    reversedTransactionsCount = 0,
                    updatedInstallmentsCount = 0,
                    alreadyProcessed = true
                )
            }

            // Reject reversal requests on non-PAID claims before mutating collections or installments.
            if (current.statusEnum != PaymentStatus.PAID) {
                return@withTransaction PaymentReversalResult(
                    paymentId = current.id,
                    wasPaid = false,
                    updatedPayment = current,
                    deletedUnpaid = false,
                    reversedTransactionsCount = 0,
                    updatedInstallmentsCount = 0,
                    rejectedUnpaidReversal = true
                )
            }

            revertPaidPaymentLocked(
                payment = payment,
                current = current,
                reason = reason,
                languageCode = languageCode,
                allPaymentsSnapshotInitial = allPaymentsSnapshot
            )
        }
    }

    private suspend fun revertPaidPaymentLocked(
        payment: PaymentEntity,
        current: PaymentEntity,
        reason: String,
        languageCode: String,
        allPaymentsSnapshotInitial: List<PaymentEntity>
    ): PaymentReversalResult {
        val isEn = languageCode == "en"
        val now = System.currentTimeMillis()
        val cleanReason = reason.trim()
        val isUnifiedExtra = current.sourceSystem == "UNIFIED_EXTRA"

        val allCollectionsSnapshot = paymentCollectionDao.getAllCollectionsOnce()
        val matchingTxs = collectMatchingReversalTransactions(current.id, allCollectionsSnapshot)

        val linkedUnpaidDebt = if (!isUnifiedExtra && current.receiptNumber.isNotBlank()) {
            allPaymentsSnapshotInitial.firstOrNull { candidate ->
                candidate.id != current.id &&
                    candidate.categoryEnum == PaymentCategory.DEBT &&
                    candidate.isUnpaidOpen &&
                    candidate.tenantId == current.tenantId &&
                    (
                        candidate.notes.contains("من الإيصال ${current.receiptNumber} (") ||
                            candidate.notes.contains("from receipt ${current.receiptNumber} (")
                        )
            }
        } else null

        val allInstallmentsSnapshot = scheduledInstallmentDao.getAllInstallmentsOnce()
        val affectedInstallmentIds = linkedSetOf<Long>()
        if (!isUnifiedExtra) {
            current.installmentId?.let { affectedInstallmentIds.add(it) }
            matchingTxs.mapNotNull { it.installmentId }.forEach { affectedInstallmentIds.add(it) }
            allInstallmentsSnapshot
                .filter { inst ->
                    inst.legacyPaymentId == current.id ||
                        (linkedUnpaidDebt != null && inst.legacyPaymentId == linkedUnpaidDebt.id)
                }
                .forEach { affectedInstallmentIds.add(it.id) }
        }

        val reversalTxNote = when {
            isEn && cleanReason.isNotBlank() -> "Reversed: $cleanReason"
            isEn -> "Reversed"
            cleanReason.isNotBlank() -> "تم عكس التحصيل: $cleanReason"
            else -> "تم عكس التحصيل"
        }
        var reversedTransactionsCount = 0
        for (tx in matchingTxs) {
            if (tx.allocationStatus != CollectionAllocationStatus.REVERSED.name) {
                paymentCollectionDao.updateCollection(
                    tx.copy(
                        allocationStatus = CollectionAllocationStatus.REVERSED.name,
                        notes = listOf(tx.notes.trim(), reversalTxNote)
                            .filter { it.isNotBlank() }
                            .joinToString("\n")
                    )
                )
                reversedTransactionsCount++
            }
        }

        var updatedInstallmentsCount = 0
        val today = RiyadhDate.today(now)
        for (instId in affectedInstallmentIds) {
            val inst = scheduledInstallmentDao.getByIdOnce(instId) ?: continue
            if (inst.status == InstallmentStatus.CANCELLED.name) {
                if (inst.legacyPaymentId == current.id ||
                    (linkedUnpaidDebt != null && inst.legacyPaymentId == linkedUnpaidDebt.id)
                ) {
                    scheduledInstallmentDao.updateInstallment(
                        inst.copy(legacyPaymentId = null, updatedAtMillis = now)
                    )
                }
                continue
            }
            val newSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
            val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                inst.toDomain().copy(collectedHalalas = newSum),
                today
            )
            scheduledInstallmentDao.updateInstallment(
                inst.copy(
                    collectedHalalas = newSum,
                    status = resolvedStatus.name,
                    updatedAtMillis = now
                )
            )
            updatedInstallmentsCount++
        }

        // Intentional test hook inside the atomic DB transaction to verify full SQLite rollback on mid-reversal failures
        midReversalFailureHook?.invoke()

        val reversalAuditLine = when {
            isEn && cleanReason.isNotBlank() -> "Reversed / Refunded: $cleanReason"
            isEn -> "Reversed / Refunded"
            cleanReason.isNotBlank() -> "تراجع عن التحصيل / استرداد: $cleanReason"
            else -> "تراجع عن التحصيل / استرداد"
        }
        val updatedNotes = listOf(current.notes.trim(), reversalAuditLine)
            .filter { it.isNotBlank() }
            .joinToString("\n")

        // Preserve current PAID receipt strictly as REVERSED audit record (never deleted)
        val reversedReceipt = current.copy(
            status = PaymentStatus.REVERSED.name,
            paidDateMillis = null,
            notes = updatedNotes,
            isManuallyEdited = current.isManuallyEdited || current.sourceSystem == "MICROSOFT_TODO"
        )
        if (reversedReceipt.id > 0L) {
            paymentDao.updatePayment(reversedReceipt)
        }

        if (linkedUnpaidDebt != null) {
            val reversedDebt = linkedUnpaidDebt.copy(
                status = PaymentStatus.REVERSED.name,
                paidDateMillis = null,
                notes = listOf(linkedUnpaidDebt.notes.trim(), reversalAuditLine)
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
            )
            paymentDao.updatePayment(reversedDebt)
        }

        val openParentByTask = if (!isUnifiedExtra && current.sourceSystem == "PARTIAL_RECEIPT") {
            current.sourceTaskId.toLongOrNull()?.let { parentId ->
                allPaymentsSnapshotInitial.firstOrNull {
                    it.id == parentId &&
                        it.id != current.id &&
                        it.id != linkedUnpaidDebt?.id &&
                        it.sourceSystem != "UNIFIED_EXTRA" &&
                        it.isUnpaidOpen
                }
            }
        } else null
        val openParentByInst = if (!isUnifiedExtra && openParentByTask == null && current.installmentId != null) {
            allPaymentsSnapshotInitial.firstOrNull {
                it.id != current.id &&
                    it.id != linkedUnpaidDebt?.id &&
                    it.installmentId == current.installmentId &&
                    it.categoryEnum != PaymentCategory.DEBT &&
                    it.sourceSystem != "UNIFIED_EXTRA" &&
                    it.isUnpaidOpen
            }
        } else null
        val openParent = openParentByTask ?: openParentByInst

        val affectedInstallmentEntities = affectedInstallmentIds
            .mapNotNull { scheduledInstallmentDao.getByIdOnce(it) }
            .sortedWith(compareBy<ScheduledInstallmentEntity> { it.dueDateMillis }.thenBy { it.periodIndex }.thenBy { it.id })
        val firstAffectedInst = affectedInstallmentEntities.firstOrNull()
        val resolvedScheduleKey = firstAffectedInst?.scheduleKey
            ?: current.installmentCode.ifBlank { "PAY_${current.id}" }

        val reopenedClaimIds = mutableListOf<Long>()
        var primaryReopenedClaimId: Long? = null

        if (!isUnifiedExtra && affectedInstallmentEntities.isNotEmpty()) {
            // Recompute conservative post-reversal balances via PaymentClaimBalanceResolver
            // (current & all reversed slices including CARRY/REM are now REVERSED in DB).
            val postPaymentsAll = paymentDao.getAllPaymentsOnce()
            val postCollectionsAll = paymentCollectionDao.getAllCollectionsOnce()
            val postInstallmentsAll = scheduledInstallmentDao.getAllInstallmentsOnce()
            val relevantTenantIds = (setOfNotNull(current.tenantId) +
                affectedInstallmentEntities.mapNotNull { it.tenantId }).filter { it > 0L }.toSet()
            val scopedPayments = if (relevantTenantIds.isNotEmpty()) {
                postPaymentsAll.filter { it.tenantId in relevantTenantIds || it.installmentId in affectedInstallmentIds }
            } else postPaymentsAll
            val scopedCollections = if (relevantTenantIds.isNotEmpty()) {
                postCollectionsAll.filter { it.tenantId in relevantTenantIds || it.installmentId in affectedInstallmentIds }
            } else postCollectionsAll
            val scopedInstallments = if (relevantTenantIds.isNotEmpty()) {
                postInstallmentsAll.filter { it.tenantId in relevantTenantIds || it.id in affectedInstallmentIds }
            } else postInstallmentsAll

            val schedulesById = paymentScheduleDao.getAllSchedulesOnce().associateBy { it.id }
            val postResolution = PaymentClaimBalanceResolver.resolve(
                installments = scopedInstallments,
                payments = scopedPayments,
                transactions = scopedCollections
            )

            for (inst in affectedInstallmentEntities) {
                if (inst.status == InstallmentStatus.CANCELLED.name ||
                    inst.approvalState != InstallmentApprovalState.CONFIRMED.name
                ) {
                    if (inst.legacyPaymentId == current.id ||
                        (linkedUnpaidDebt != null && inst.legacyPaymentId == linkedUnpaidDebt.id)
                    ) {
                        scheduledInstallmentDao.updateInstallment(
                            inst.copy(legacyPaymentId = null, updatedAtMillis = now)
                        )
                    }
                    continue
                }

                val instBal = postResolution.installmentBalanceFor(inst.id)
                val remainingDebtHalalas = instBal?.remainingHalalas
                    ?: (inst.expectedHalalas - inst.collectedHalalas).coerceAtLeast(0L)

                val existingOpenClaimsOnInst = postPaymentsAll.filter { pay ->
                    pay.id != current.id &&
                        pay.id != linkedUnpaidDebt?.id &&
                        pay.sourceSystem != "UNIFIED_EXTRA" &&
                        pay.isUnpaidOpen &&
                        (pay.installmentId == inst.id || inst.legacyPaymentId == pay.id)
                }

                if (remainingDebtHalalas <= 0L) {
                    val preservedOpen = existingOpenClaimsOnInst.firstOrNull { it.id == inst.legacyPaymentId }
                        ?: existingOpenClaimsOnInst.firstOrNull()
                    if (inst.legacyPaymentId == current.id ||
                        (linkedUnpaidDebt != null && inst.legacyPaymentId == linkedUnpaidDebt.id)
                    ) {
                        scheduledInstallmentDao.updateInstallment(
                            inst.copy(legacyPaymentId = preservedOpen?.id, updatedAtMillis = now)
                        )
                    }
                    continue
                }

                val targetRemainingMajor = MoneyHalala.toBigDecimalMajor(remainingDebtHalalas).toDouble()
                val targetStatus = resolveUnpaidPaymentStatus(inst.dueDateMillis, now)
                val existingOpenToUpdate = when {
                    openParent != null &&
                        (openParent.installmentId == inst.id || inst.legacyPaymentId == openParent.id) -> openParent
                    else -> existingOpenClaimsOnInst.firstOrNull { it.id == inst.legacyPaymentId }
                        ?: instBal?.canonicalClaim?.payment?.takeIf {
                            it.id != current.id && it.id != linkedUnpaidDebt?.id && it.isUnpaidOpen
                        }
                        ?: existingOpenClaimsOnInst.firstOrNull()
                }

                if (existingOpenToUpdate != null) {
                    val updatedOpen = existingOpenToUpdate.copy(
                        amount = targetRemainingMajor,
                        status = targetStatus.name,
                        paidDateMillis = null,
                        installmentId = existingOpenToUpdate.installmentId ?: inst.id,
                        scheduleId = existingOpenToUpdate.scheduleId ?: inst.scheduleId
                    )
                    paymentDao.updatePayment(updatedOpen)
                    if (inst.legacyPaymentId != existingOpenToUpdate.id) {
                        scheduledInstallmentDao.updateInstallment(
                            inst.copy(legacyPaymentId = existingOpenToUpdate.id, updatedAtMillis = now)
                        )
                    }
                    reopenedClaimIds += existingOpenToUpdate.id
                    if (primaryReopenedClaimId == null || inst.id == current.installmentId) {
                        primaryReopenedClaimId = existingOpenToUpdate.id
                    }
                } else {
                    val planSeq = inst.scheduleId?.let { schedulesById[it]?.planSequence } ?: 0
                    val resolvedCode = when {
                        planSeq > 0 && inst.periodIndex > 0 -> "$planSeq/${inst.periodIndex}"
                        affectedInstallmentEntities.size == 1 -> current.installmentCode
                        else -> ""
                    }
                    val reopenedClaimDraft = PaymentEntity(
                        receiptNumber = generateReceiptNumber("REC"),
                        tenantId = inst.tenantId ?: current.tenantId,
                        tenantNameSnapshot = current.tenantNameSnapshot.ifBlank { inst.tenantNameSnapshot },
                        propertyId = inst.propertyId ?: current.propertyId,
                        propertyNameSnapshot = current.propertyNameSnapshot.ifBlank { inst.propertyNameSnapshot },
                        unitId = inst.unitId ?: current.unitId,
                        unitNumberSnapshot = current.unitNumberSnapshot.ifBlank { inst.unitNumberSnapshot },
                        category = inst.category,
                        amount = targetRemainingMajor,
                        dueDateMillis = inst.dueDateMillis,
                        paidDateMillis = null,
                        status = targetStatus.name,
                        paymentMethod = current.paymentMethod,
                        notes = reversalAuditLine,
                        createdAt = now,
                        scheduleId = inst.scheduleId ?: current.scheduleId,
                        installmentId = inst.id,
                        installmentCode = resolvedCode,
                        issuedByName = current.issuedByName
                    )
                    val insertedReopenedId = paymentDao.insertPayment(reopenedClaimDraft)
                    scheduledInstallmentDao.updateInstallment(
                        inst.copy(legacyPaymentId = insertedReopenedId, updatedAtMillis = now)
                    )
                    reopenedClaimIds += insertedReopenedId
                    if (primaryReopenedClaimId == null || inst.id == current.installmentId) {
                        primaryReopenedClaimId = insertedReopenedId
                    }
                }
            }
        } else if (!isUnifiedExtra &&
            !ReceiptProvenance.isConfirmedContractAdvance(current) &&
            !ReceiptProvenance.isExplicitAdditionalReceipt(current)
        ) {
            // Standalone non-installment receipt (e.g., BROKERAGE_FEE, SECURITY_DEPOSIT, unscheduled RENT)
            val revertedStatus = resolveUnpaidPaymentStatus(current.dueDateMillis, now)
            when {
                openParent != null -> {
                    val restoredOpenAmt = kotlin.math.round((openParent.amount + current.amount) * 100.0) / 100.0
                    val parentStatus = resolveUnpaidPaymentStatus(openParent.dueDateMillis, now)
                    paymentDao.updatePayment(
                        openParent.copy(
                            amount = restoredOpenAmt,
                            status = parentStatus.name,
                            paidDateMillis = null
                        )
                    )
                    primaryReopenedClaimId = openParent.id
                    reopenedClaimIds += openParent.id
                }
                linkedUnpaidDebt != null -> {
                    val restoredAmount = kotlin.math.round((current.amount + linkedUnpaidDebt.amount) * 100.0) / 100.0
                    val reopenedClaimDraft = PaymentEntity(
                        receiptNumber = generateReceiptNumber("REC"),
                        tenantId = current.tenantId,
                        tenantNameSnapshot = current.tenantNameSnapshot,
                        propertyId = current.propertyId,
                        propertyNameSnapshot = current.propertyNameSnapshot,
                        unitId = current.unitId,
                        unitNumberSnapshot = current.unitNumberSnapshot,
                        category = current.category,
                        amount = restoredAmount,
                        dueDateMillis = current.dueDateMillis,
                        paidDateMillis = null,
                        status = revertedStatus.name,
                        paymentMethod = current.paymentMethod,
                        notes = reversalAuditLine,
                        createdAt = now,
                        scheduleId = current.scheduleId,
                        installmentId = null,
                        installmentCode = current.installmentCode,
                        issuedByName = current.issuedByName
                    )
                    val insertedReopenedId = paymentDao.insertPayment(reopenedClaimDraft)
                    primaryReopenedClaimId = insertedReopenedId
                    reopenedClaimIds += insertedReopenedId
                }
                else -> {
                    val reopenedClaimDraft = PaymentEntity(
                        receiptNumber = generateReceiptNumber("REC"),
                        tenantId = current.tenantId,
                        tenantNameSnapshot = current.tenantNameSnapshot,
                        propertyId = current.propertyId,
                        propertyNameSnapshot = current.propertyNameSnapshot,
                        unitId = current.unitId,
                        unitNumberSnapshot = current.unitNumberSnapshot,
                        category = current.category,
                        amount = current.amount,
                        dueDateMillis = current.dueDateMillis,
                        paidDateMillis = null,
                        status = revertedStatus.name,
                        paymentMethod = current.paymentMethod,
                        notes = reversalAuditLine,
                        createdAt = now,
                        scheduleId = current.scheduleId,
                        installmentId = null,
                        installmentCode = current.installmentCode,
                        issuedByName = current.issuedByName
                    )
                    val insertedReopenedId = paymentDao.insertPayment(reopenedClaimDraft)
                    primaryReopenedClaimId = insertedReopenedId
                    reopenedClaimIds += insertedReopenedId
                }
            }
        }

        val distinctReopenedIds = reopenedClaimIds.distinct()
        val logNewSummary = buildString {
            append("status=REVERSED")
            if (isUnifiedExtra) append(",unifiedExtra=true")
            append(",reversedTxs=$reversedTransactionsCount")
            append(",updatedInsts=$updatedInstallmentsCount")
            if (distinctReopenedIds.isNotEmpty()) {
                append(",reopenedClaimIds=${distinctReopenedIds.joinToString(",")}")
            }
            if (linkedUnpaidDebt != null) {
                append(",reversedDebtId=${linkedUnpaidDebt.id}")
            }
        }

        contractScheduleAuditDao.insertAuditLog(
            ContractScheduleAuditLogEntity(
                auditKey = "AUDIT:REV:${current.id}:$now:${UUID.randomUUID().toString().take(8)}",
                tenantId = current.tenantId,
                scheduleId = current.scheduleId ?: firstAffectedInst?.scheduleId,
                scheduleKey = resolvedScheduleKey,
                actionType = "REVERSE_PAYMENT_COLLECTION",
                reason = reversalAuditLine,
                previousValuesSummary = "status=PAID,amount=${current.amount},txs=${matchingTxs.size}",
                newValuesSummary = logNewSummary,
                createdAtMillis = now
            )
        )

        return PaymentReversalResult(
            paymentId = current.id,
            wasPaid = true,
            updatedPayment = reversedReceipt,
            deletedUnpaid = false,
            reversedTransactionsCount = reversedTransactionsCount,
            updatedInstallmentsCount = updatedInstallmentsCount,
            cleanedRemainderDebtId = linkedUnpaidDebt?.id,
            reopenedClaimId = primaryReopenedClaimId,
            reopenedClaimIds = distinctReopenedIds
        )
    }

    suspend fun cancelUnpaidClaim(
        payment: PaymentEntity,
        reason: String,
        languageCode: String = "ar"
    ): UnpaidClaimCancellationResult {
        return database.withTransaction {
            Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)
            val isEn = languageCode == "en"
            val now = System.currentTimeMillis()
            val cleanReason = reason.trim()
            if (cleanReason.isBlank()) {
                return@withTransaction UnpaidClaimCancellationResult(
                    paymentId = payment.id,
                    cancelled = false,
                    rejected = true,
                    rejectionReason = if (isEn) "Cancellation reason is required." else "سبب إلغاء المطالبة مطلوب."
                )
            }

            val allPaymentsSnapshot = paymentDao.getAllPaymentsOnce()
            val current = if (payment.id > 0L) {
                allPaymentsSnapshot.find { it.id == payment.id }
            } else {
                null
            } ?: return@withTransaction UnpaidClaimCancellationResult(
                paymentId = payment.id,
                cancelled = false,
                rejected = true,
                rejectionReason = if (isEn) "Claim was not found." else "المطالبة غير موجودة."
            )

            if (!current.isUnpaidOpen) {
                return@withTransaction UnpaidClaimCancellationResult(
                    paymentId = current.id,
                    cancelled = false,
                    rejected = true,
                    rejectionReason = if (isEn) {
                        "Only unpaid pending or overdue claims can be cancelled."
                    } else {
                        "لا يمكن إلغاء هذا السند؛ الإلغاء متاح فقط للمطالبات المفتوحة غير المدفوعة."
                    }
                )
            }

            val tenantInstallments = current.tenantId?.let { scheduledInstallmentDao.getInstallmentsForTenantOnce(it) }.orEmpty()
            val linkedInst = current.installmentId?.let { instId ->
                scheduledInstallmentDao.getByIdOnce(instId) ?: tenantInstallments.firstOrNull { it.id == instId }
            } ?: tenantInstallments.firstOrNull { it.legacyPaymentId == current.id }
            val targetInstallmentId = linkedInst?.id ?: current.installmentId

            val allLegalActions = legalActionDao.getAllLegalActionsOnce()
            val relevantLegalActions = if (current.tenantId != null) {
                allLegalActions.filter { action ->
                    action.tenantId == current.tenantId ||
                        current.id in action.linkedPaymentIds ||
                        (targetInstallmentId != null && targetInstallmentId in action.linkedInstallmentIds)
                }
            } else {
                allLegalActions
            }
            val legalLinkedPaymentIds = relevantLegalActions
                .flatMap { action ->
                    (action.linkedPaymentIds + action.linkedPaymentIdsJoined
                        .split(",")
                        .mapNotNull { token -> token.trim().toLongOrNull() })
                        .filter { it > 0L }
                }
                .toSet()
            val legalLinkedInstallmentIds = relevantLegalActions
                .flatMap { action ->
                    (action.linkedInstallmentIds + action.linkedInstallmentIdsJoined
                        .split(",")
                        .mapNotNull { token -> token.trim().toLongOrNull() })
                        .filter { it > 0L }
                }
                .toSet()
            val isLinkedToLegalByPayment = current.id > 0L && current.id in legalLinkedPaymentIds
            val isLinkedToLegalByInstallment =
                targetInstallmentId != null && targetInstallmentId > 0L && targetInstallmentId in legalLinkedInstallmentIds
            if (isLinkedToLegalByPayment || isLinkedToLegalByInstallment) {
                return@withTransaction UnpaidClaimCancellationResult(
                    paymentId = current.id,
                    cancelled = false,
                    rejected = true,
                    rejectionReason = if (isEn) {
                        "Cannot cancel a claim linked to a legal action."
                    } else {
                        "لا يمكن إلغاء مطالبة مرتبطة بإجراء قانوني."
                    }
                )
            }

            val allCollections = paymentCollectionDao.getAllCollectionsOnce()
            val hasAllocatedForPayment = allCollections.any {
                it.legacyPaymentId == current.id && it.allocationStatus == CollectionAllocationStatus.ALLOCATED.name
            }
            val hasAllocatedForInstallment = targetInstallmentId != null && allCollections.any {
                it.installmentId == targetInstallmentId && it.allocationStatus == CollectionAllocationStatus.ALLOCATED.name
            }
            val instAllocatedSum = linkedInst?.let { paymentCollectionDao.getAllocatedSumForInstallmentOnce(it.id) } ?: 0L
            val instHasPartialCollection = linkedInst != null && (
                linkedInst.collectedHalalas > 0L ||
                    instAllocatedSum > 0L ||
                    linkedInst.status == InstallmentStatus.PAID.name ||
                    linkedInst.status == InstallmentStatus.PARTIALLY_PAID.name
                )
            if (hasAllocatedForPayment || hasAllocatedForInstallment || instHasPartialCollection) {
                return@withTransaction UnpaidClaimCancellationResult(
                    paymentId = current.id,
                    cancelled = false,
                    rejected = true,
                    rejectionReason = if (isEn) {
                        "Cannot cancel a claim with active or partial collections."
                    } else {
                        "لا يمكن إلغاء مطالبة تحتوي على تحصيل جزئي أو حركات تحصيل نشطة."
                    }
                )
            }

            var cancelledInstallmentId: Long? = null
            if (linkedInst != null && linkedInst.status != InstallmentStatus.CANCELLED.name) {
                scheduledInstallmentDao.updateInstallment(
                    linkedInst.copy(
                        status = InstallmentStatus.CANCELLED.name,
                        cancelledAtMillis = now,
                        cancellationReason = cleanReason,
                        legacyPaymentId = null,
                        updatedAtMillis = now
                    )
                )
                cancelledInstallmentId = linkedInst.id
            }
            if (current.id > 0L) {
                scheduledInstallmentDao.clearLegacyPaymentReference(current.id)
                paymentDao.deletePayment(current)
            }
            recalculateScheduleTotalLocked(linkedInst?.scheduleId ?: current.scheduleId, now)

            val resolvedScheduleKey = linkedInst?.scheduleKey
                ?: current.installmentCode.ifBlank { "PAY_${current.id}" }
            val cancelAuditLine = if (isEn) {
                "Cancelled unpaid claim ${current.receiptNumber}: $cleanReason"
            } else {
                "إلغاء المطالبة غير المدفوعة ${current.receiptNumber}: $cleanReason"
            }
            contractScheduleAuditDao.insertAuditLog(
                ContractScheduleAuditLogEntity(
                    auditKey = "AUDIT:CANCEL_CLAIM:${current.id}:$now",
                    tenantId = current.tenantId,
                    scheduleId = linkedInst?.scheduleId ?: current.scheduleId,
                    scheduleKey = resolvedScheduleKey,
                    actionType = "CANCEL_UNPAID_CLAIM",
                    reason = cancelAuditLine,
                    previousValuesSummary = "status=${current.status},amount=${current.amount}",
                    newValuesSummary = "deleted=true,cancelledInstallmentId=${cancelledInstallmentId ?: 0L}",
                    createdAtMillis = now
                )
            )

            UnpaidClaimCancellationResult(
                paymentId = current.id,
                cancelled = true,
                cancelledInstallmentId = cancelledInstallmentId
            )
        }
    }

    /**
     * Condition 1 (Repository + @Transaction):
     * Atomically records a collection against a single [ScheduledInstallmentEntity], validating:
     * - Positive amount & non-blank receipt number
     * - Target installment exists and is not CANCELLED
     * - Transaction key is not duplicated or already allocated to another installment
     * - Total ALLOCATED sum from SQL never exceeds `expectedHalalas` unless explicitly approved
     * - SQLite triggers are active on the database connection
     */
    suspend fun recordInstallmentCollection(
        installmentId: Long,
        amountHalalas: Long,
        receiptNumber: String,
        paymentMethod: PaymentMethod,
        collectedAtMillis: Long,
        transactionKey: String = "TX-${UUID.randomUUID()}",
        referenceNumber: String = "",
        notes: String = "",
        overpaymentPolicy: OverpaymentHandlingPolicy = OverpaymentHandlingPolicy.REJECT,
        explicitOverpaymentApproved: Boolean = false,
        overpaymentApprovalNote: String = "",
        today: RiyadhDate = RiyadhDate.today()
    ): InstallmentCollectionOperationResult {
        return database.withTransaction {
            Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)

            val instEntity = scheduledInstallmentDao.getByIdOnce(installmentId)
                ?: return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "INSTALLMENT_NOT_FOUND",
                    messageAr = "القسط المحدد غير موجود.",
                    messageEn = "Target scheduled installment does not exist."
                )

            if (instEntity.status == InstallmentStatus.CANCELLED.name) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "INSTALLMENT_CANCELLED",
                    messageAr = "لا يمكن التحصيل على دفعة ملغاة.",
                    messageEn = "Cannot collect payment against a cancelled installment."
                )
            }

            if (instEntity.approvalState != InstallmentApprovalState.CONFIRMED.name) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "INSTALLMENT_PENDING_REVIEW",
                    messageAr = "لا يمكن التحصيل على قسط غير معتمد (بانتظار المراجعة). يرجى اعتماده أولاً.",
                    messageEn = "Cannot collect payment against an unapproved (pending review) installment. Please confirm it first."
                )
            }

            if (amountHalalas <= 0L) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "NON_POSITIVE_AMOUNT",
                    messageAr = "يجب أن يكون مبلغ التحصيل أكبر من صفر.",
                    messageEn = "Collection amount must be greater than zero."
                )
            }

            if (receiptNumber.isBlank()) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "INVALID_RECEIPT_NUMBER",
                    messageAr = "رقم السند مطلوب لكل عملية تحصيل.",
                    messageEn = "A receipt number is required for every collection transaction."
                )
            }

            val cleanTxKey = transactionKey.trim().ifBlank { "TX-${UUID.randomUUID()}" }
            val existingTx = paymentCollectionDao.getByTransactionKey(cleanTxKey)
            if (existingTx != null) {
                if (existingTx.installmentId != null && existingTx.installmentId != instEntity.id) {
                    return@withTransaction InstallmentCollectionOperationResult.Rejected(
                        code = "COLLECTION_ALREADY_ALLOCATED_TO_OTHER_INSTALLMENT",
                        messageAr = "عملية التحصيل هذه مخصصة مسبقاً لقسط آخر ولا يمكن تخصيصها لأكثر من قسط.",
                        messageEn = "Collection transaction is already allocated to another installment."
                    )
                }
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "DUPLICATE_TRANSACTION_KEY",
                    messageAr = "عملية التحصيل هذه مسجلة مسبقاً.",
                    messageEn = "This collection transaction has already been recorded."
                )
            }

            val existingAllocated = paymentCollectionDao.getAllocatedCollectionsForInstallmentOnce(instEntity.id)
            val sqlAllocatedSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(instEntity.id)
            val remainingBefore = (instEntity.expectedHalalas - sqlAllocatedSum).coerceAtLeast(0L)

            if (amountHalalas > remainingBefore &&
                (overpaymentPolicy == OverpaymentHandlingPolicy.REJECT || !explicitOverpaymentApproved)
            ) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "OVERPAYMENT_NOT_ALLOWED",
                    messageAr = "مبلغ التحصيل (${MoneyHalala.toBigDecimalMajor(amountHalalas)}) يتجاوز المتبقي للقسط (${MoneyHalala.toBigDecimalMajor(remainingBefore)}).",
                    messageEn = "Collection amount exceeds installment remaining balance (${MoneyHalala.toBigDecimalMajor(remainingBefore)})."
                )
            }

            val instDomain = instEntity.toDomain().copy(collectedHalalas = sqlAllocatedSum)
            val request = CollectionRequest(
                transactionKey = cleanTxKey,
                receiptNumber = receiptNumber.trim(),
                amountHalalas = amountHalalas,
                paymentMethod = paymentMethod,
                collectedAtMillis = collectedAtMillis,
                referenceNumber = referenceNumber.trim(),
                notes = notes.trim(),
                overpaymentPolicy = overpaymentPolicy,
                explicitOverpaymentApproved = explicitOverpaymentApproved,
                overpaymentApprovalNote = overpaymentApprovalNote.trim()
            )
            when (
                val outcome = CollectionAllocationEngine.applyCollection(
                    installment = instDomain,
                    existingTransactions = existingAllocated.map { it.toDomain() },
                    request = request,
                    today = today
                )
            ) {
                is CollectionOutcome.Rejected -> {
                    InstallmentCollectionOperationResult.Rejected(
                        code = outcome.reason.name,
                        messageAr = outcome.messageAr,
                        messageEn = outcome.messageEn
                    )
                }
                is CollectionOutcome.Success -> {
                    val now = System.currentTimeMillis()
                    if (outcome.updatedInstallment.expectedHalalas != instEntity.expectedHalalas) {
                        scheduledInstallmentDao.updateInstallment(
                            instEntity.copy(
                                expectedHalalas = outcome.updatedInstallment.expectedHalalas,
                                updatedAtMillis = now
                            )
                        )
                    }
                    val newTxEntity = outcome.createdTransaction.toEntity(
                        resolvedInstallmentId = instEntity.id,
                        resolvedInstallmentKey = instEntity.installmentKey
                    ).copy(
                        tenantNameSnapshot = instEntity.tenantNameSnapshot,
                        propertyNameSnapshot = instEntity.propertyNameSnapshot,
                        unitNumberSnapshot = instEntity.unitNumberSnapshot,
                        allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                        allocatedAtMillis = now
                    )
                    val txRowId = paymentCollectionDao.insertCollection(newTxEntity)
                    val insertedTx = newTxEntity.copy(id = txRowId)

                    val verifiedCollectedSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(instEntity.id)
                    val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                        outcome.updatedInstallment.copy(collectedHalalas = verifiedCollectedSum),
                        today
                    )
                    val updatedInst = instEntity.copy(
                        expectedHalalas = outcome.updatedInstallment.expectedHalalas,
                        collectedHalalas = verifiedCollectedSum,
                        status = resolvedStatus.name,
                        updatedAtMillis = now
                    )
                    scheduledInstallmentDao.updateInstallment(updatedInst)

                    val updatedSchedule = if (updatedInst.expectedHalalas != instEntity.expectedHalalas) {
                        recalculateScheduleTotalLocked(instEntity.scheduleId, now)
                    } else null

                    InstallmentCollectionOperationResult.Success(
                        transaction = insertedTx,
                        installment = updatedInst,
                        updatedSchedule = updatedSchedule
                    )
                }
            }
        }
    }

    /**
     * Condition 1 (Repository + @Transaction):
     * Links an existing unallocated collection transaction to at most one installment.
     * Strictly rejects if the collection is already allocated to any installment or if its amount
     * exceeds the target installment's remaining balance.
     */
    suspend fun allocateUnallocatedCollectionToInstallment(
        transactionId: Long,
        targetInstallmentId: Long,
        today: RiyadhDate = RiyadhDate.today()
    ): InstallmentCollectionOperationResult {
        return database.withTransaction {
            Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)

            val tx = paymentCollectionDao.getByIdOnce(transactionId)
                ?: return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "COLLECTION_NOT_FOUND",
                    messageAr = "سجل التحصيل غير موجود.",
                    messageEn = "Collection transaction not found."
                )

            if (tx.installmentId != null || tx.allocationStatus == CollectionAllocationStatus.ALLOCATED.name) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "COLLECTION_ALREADY_ALLOCATED",
                    messageAr = "لا يمكن تخصيص نفس التحصيل لأكثر من قسط واحد.",
                    messageEn = "Cannot allocate the same collection transaction to more than one installment."
                )
            }

            if (tx.amountHalalas <= 0L) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "NON_POSITIVE_AMOUNT",
                    messageAr = "لا يمكن تخصيص تحصيل بمبلغ غير موجب.",
                    messageEn = "Collection amount must be positive."
                )
            }

            val inst = scheduledInstallmentDao.getByIdOnce(targetInstallmentId)
                ?: return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "INSTALLMENT_NOT_FOUND",
                    messageAr = "القسط المستهدف غير موجود.",
                    messageEn = "Target installment does not exist."
                )

            if (inst.status == InstallmentStatus.CANCELLED.name) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "INSTALLMENT_CANCELLED",
                    messageAr = "لا يمكن تخصيص تحصيل لقسط ملغى.",
                    messageEn = "Cannot allocate collection to a cancelled installment."
                )
            }

            if (inst.approvalState != InstallmentApprovalState.CONFIRMED.name) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "INSTALLMENT_PENDING_REVIEW",
                    messageAr = "لا يمكن تخصيص تحصيل لقسط غير معتمد (بانتظار المراجعة). يرجى اعتماده أولاً.",
                    messageEn = "Cannot allocate collection to an unapproved (pending review) installment. Please confirm it first."
                )
            }

            val currentAllocatedSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
            val remaining = (inst.expectedHalalas - currentAllocatedSum).coerceAtLeast(0L)
            if (tx.amountHalalas > remaining && !tx.isApprovedOverpaymentAdjustment) {
                return@withTransaction InstallmentCollectionOperationResult.Rejected(
                    code = "EXCEEDS_INSTALLMENT_REMAINING",
                    messageAr = "مبلغ التحصيل (${MoneyHalala.toBigDecimalMajor(tx.amountHalalas)}) يتجاوز المتبقي من القسط (${MoneyHalala.toBigDecimalMajor(remaining)}).",
                    messageEn = "Collection amount exceeds remaining installment balance (${MoneyHalala.toBigDecimalMajor(remaining)})."
                )
            }

            val now = System.currentTimeMillis()
            val updatedTx = tx.copy(
                installmentId = inst.id,
                installmentKey = inst.installmentKey,
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = now
            )
            paymentCollectionDao.updateCollection(updatedTx)

            val verifiedSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
            val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                inst.toDomain().copy(collectedHalalas = verifiedSum),
                today
            )
            val updatedInst = inst.copy(
                collectedHalalas = verifiedSum,
                status = resolvedStatus.name,
                updatedAtMillis = now
            )
            scheduledInstallmentDao.updateInstallment(updatedInst)

            contractScheduleAuditDao.insertAuditLog(
                ContractScheduleAuditLogEntity(
                    auditKey = "AUDIT:ALLOC:${updatedTx.transactionKey}:$now",
                    tenantId = inst.tenantId,
                    scheduleId = inst.scheduleId,
                    scheduleKey = inst.scheduleKey,
                    actionType = "ALLOCATE_COLLECTION",
                    reason = "تخصيص يدوي لتحصيل سابق رقم (${updatedTx.receiptNumber.ifBlank { updatedTx.transactionKey }}) إلى القسط ${inst.installmentKey}",
                    previousValuesSummary = "instCollected=$currentAllocatedSum,txAlloc=${tx.allocationStatus}",
                    newValuesSummary = "instCollected=$verifiedSum,txAlloc=ALLOCATED,inst=${inst.installmentKey}",
                    createdAtMillis = now
                )
            )

            InstallmentCollectionOperationResult.Success(
                transaction = updatedTx,
                installment = updatedInst,
                updatedSchedule = recalculateScheduleTotalLocked(inst.scheduleId, now)
            )
        }
    }

    data class FifoCarryoverExecutionResult(
        val tenantId: Long,
        val plan: FifoCarryoverPlan,
        val applied: Boolean,
        val alreadyProcessed: Boolean = !applied,
        val updatedTransactionsCount: Int = plan.updatedTransactions.size,
        val insertedTransactionsCount: Int = plan.insertedTransactions.size,
        val updatedInstallmentsCount: Int = plan.installmentUpdates.size,
        val allocatedTotalHalalas: Long = plan.totalAllocatedHalalas,
        val remainingSurplusHalalas: Long = plan.totalRemainingSurplusHalalas
    )

    suspend fun applyFifoCarryoverForTenant(
        tenantId: Long,
        targetInstallmentIds: Set<Long>? = null,
        targetTransactionIds: Set<Long>? = null,
        today: RiyadhDate = RiyadhDate.today()
    ): FifoCarryoverExecutionResult {
        return database.withTransaction {
            applyFifoCarryoverForTenantLocked(
                tenantId = tenantId,
                targetInstallmentIds = targetInstallmentIds,
                targetTransactionIds = targetTransactionIds,
                today = today,
                nowMillis = System.currentTimeMillis()
            )
        }
    }

    suspend fun applyFifoCarryoverForTransaction(
        transactionId: Long,
        targetInstallmentIds: Set<Long>? = null,
        today: RiyadhDate = RiyadhDate.today()
    ): FifoCarryoverExecutionResult {
        return database.withTransaction {
            val tx = paymentCollectionDao.getByIdOnce(transactionId)
            val resolvedTenantId = tx?.tenantId
                ?: tx?.legacyPaymentId?.let { pid -> paymentDao.getAllPaymentsOnce().firstOrNull { it.id == pid }?.tenantId }
            if (resolvedTenantId == null || resolvedTenantId <= 0L) {
                val noop = FifoCarryoverEngine.plan(
                    tenantId = -1L,
                    installments = emptyList(),
                    payments = emptyList(),
                    transactions = emptyList()
                )
                return@withTransaction FifoCarryoverExecutionResult(
                    tenantId = -1L,
                    plan = noop,
                    applied = false
                )
            }
            applyFifoCarryoverForTenantLocked(
                tenantId = resolvedTenantId,
                targetInstallmentIds = targetInstallmentIds,
                targetTransactionIds = setOf(transactionId),
                today = today,
                nowMillis = System.currentTimeMillis()
            )
        }
    }

    private suspend fun applyFifoCarryoverForTenantLocked(
        tenantId: Long,
        targetInstallmentIds: Set<Long>? = null,
        targetTransactionIds: Set<Long>? = null,
        today: RiyadhDate = RiyadhDate.today(),
        nowMillis: Long = System.currentTimeMillis()
    ): FifoCarryoverExecutionResult {
        Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)

        val tenant = tenantDao.getTenantById(tenantId)
        val allInstallments = scheduledInstallmentDao.getInstallmentsForTenantOnce(tenantId)
        val allPayments = paymentDao.getPaymentsForTenantOnce(tenantId)
        val allCollections = paymentCollectionDao.getAllCollectionsOnce()
        val legalActions = legalActionDao.getAllLegalActionsOnce()
        val auditLogs = contractScheduleAuditDao.getAllAuditLogsOnce()

        val plan = FifoCarryoverEngine.plan(
            tenantId = tenantId,
            installments = allInstallments,
            payments = allPayments,
            transactions = allCollections,
            legalActions = legalActions,
            auditLogs = auditLogs,
            tenantNotesById = tenant?.let { mapOf(it.id to it.notes) }.orEmpty(),
            tenantSourceSystemsById = tenant?.let { mapOf(it.id to it.sourceSystem) }.orEmpty(),
            targetTransactionIds = targetTransactionIds,
            targetInstallmentIds = targetInstallmentIds,
            today = today,
            nowMillis = nowMillis
        )

        if (plan.alreadyProcessedOrNoOp) {
            return FifoCarryoverExecutionResult(
                tenantId = tenantId,
                plan = plan,
                applied = false
            )
        }

        for (updatedTx in plan.updatedTransactions) {
            paymentCollectionDao.updateCollection(updatedTx)
        }

        for (insertedTx in plan.insertedTransactions) {
            if (paymentCollectionDao.getByTransactionKey(insertedTx.transactionKey) == null) {
                paymentCollectionDao.insertCollection(insertedTx)
            }
        }

        val touchedScheduleIds = linkedSetOf<Long>()
        for (instUpdate in plan.installmentUpdates) {
            val latestInst = scheduledInstallmentDao.getByIdOnce(instUpdate.beforeInstallment.id)
                ?: continue
            val verifiedSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(latestInst.id)
            check(verifiedSum <= latestInst.expectedHalalas) {
                "FIFO carryover exceeded expectedHalalas for installment ${latestInst.id}: $verifiedSum > ${latestInst.expectedHalalas}"
            }
            val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                latestInst.toDomain().copy(collectedHalalas = verifiedSum),
                today
            )
            scheduledInstallmentDao.updateInstallment(
                latestInst.copy(
                    collectedHalalas = verifiedSum,
                    status = resolvedStatus.name,
                    updatedAtMillis = nowMillis
                )
            )
            latestInst.scheduleId?.let { touchedScheduleIds += it }
        }

        for (scheduleId in touchedScheduleIds) {
            recalculateScheduleTotalLocked(scheduleId, nowMillis)
        }

        for (auditLog in plan.auditLogs) {
            contractScheduleAuditDao.insertAuditLog(auditLog)
        }

        return FifoCarryoverExecutionResult(
            tenantId = tenantId,
            plan = plan,
            applied = true
        )
    }

    /**
     * Condition 2 (Repository + @Transaction):
     * Atomically confirms a [InstallmentApprovalState.PENDING_REVIEW] installment:
     * - Re-verifies every ALLOCATED collection linked by [ScheduledInstallmentEntity.id]
     * - Never modifies any receiptNumber and never performs automatic reallocation
     * - Updates collectedHalalas, status, approvalState, approvedAtMillis, approvedBy, and parent schedule total atomically.
     */
    suspend fun confirmPendingReviewInstallment(
        installmentId: Long,
        approvedBy: String = "SYSTEM_USER",
        reviewNote: String = "",
        today: RiyadhDate = RiyadhDate.today()
    ): PendingReviewConfirmationResult {
        return database.withTransaction {
            Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)

            val inst = scheduledInstallmentDao.getByIdOnce(installmentId)
                ?: return@withTransaction PendingReviewConfirmationResult.Rejected(
                    code = "INSTALLMENT_NOT_FOUND",
                    messageAr = "القسط المحدد غير موجود.",
                    messageEn = "Target installment not found."
                )

            if (inst.status == InstallmentStatus.CANCELLED.name) {
                return@withTransaction PendingReviewConfirmationResult.Rejected(
                    code = "INSTALLMENT_CANCELLED",
                    messageAr = "لا يمكن اعتماد قسط ملغى.",
                    messageEn = "Cannot confirm a cancelled installment."
                )
            }

            if (inst.approvalState != InstallmentApprovalState.PENDING_REVIEW.name) {
                return@withTransaction PendingReviewConfirmationResult.Rejected(
                    code = "NOT_PENDING_REVIEW",
                    messageAr = "هذا القسط معتمد بالفعل ولا ينتظر المراجعة.",
                    messageEn = "Installment is not in PENDING_REVIEW state."
                )
            }

            val linkedCollections = paymentCollectionDao.getAllocatedCollectionsForInstallmentOnce(inst.id)
            if (linkedCollections.any { it.amountHalalas <= 0L || it.installmentId != inst.id }) {
                return@withTransaction PendingReviewConfirmationResult.Rejected(
                    code = "INVALID_LINKED_COLLECTION",
                    messageAr = "توجد عملية تحصيل غير صالحة مرتبطة بهذا القسط.",
                    messageEn = "Invalid linked collection transaction found on installment."
                )
            }

            val sqlCollectedSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
            val listSum = linkedCollections.sumOf { it.amountHalalas }
            if (sqlCollectedSum != listSum) {
                return@withTransaction PendingReviewConfirmationResult.Rejected(
                    code = "COLLECTION_SUM_MISMATCH",
                    messageAr = "تعارض في مجموع التحصيلات المرتبطة بالقسط.",
                    messageEn = "SQL sum mismatch across linked collection transactions."
                )
            }

            if (sqlCollectedSum > inst.expectedHalalas &&
                linkedCollections.none { it.isApprovedOverpaymentAdjustment }
            ) {
                return@withTransaction PendingReviewConfirmationResult.Rejected(
                    code = "ALLOCATED_COLLECTIONS_EXCEED_EXPECTED",
                    messageAr = "مجموع التحصيلات المرتبطة (${MoneyHalala.toBigDecimalMajor(sqlCollectedSum)}) يتجاوز قيمة القسط (${MoneyHalala.toBigDecimalMajor(inst.expectedHalalas)}).",
                    messageEn = "Linked allocated collections exceed installment expected amount."
                )
            }

            val now = System.currentTimeMillis()
            val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                inst.toDomain().copy(
                    collectedHalalas = sqlCollectedSum,
                    approvalState = InstallmentApprovalState.CONFIRMED
                ),
                today
            )

            val approverClean = approvedBy.trim().ifBlank { "USER" }
            val updatedNote = reviewNote.trim().ifBlank { inst.reviewReason }
            val updatedInst = inst.copy(
                collectedHalalas = sqlCollectedSum,
                status = resolvedStatus.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                approvedAtMillis = now,
                approvedBy = approverClean,
                reviewReason = updatedNote,
                updatedAtMillis = now
            )
            scheduledInstallmentDao.updateInstallment(updatedInst)

            val updatedSchedule = recalculateScheduleTotalLocked(inst.scheduleId, now)

            contractScheduleAuditDao.insertAuditLog(
                ContractScheduleAuditLogEntity(
                    auditKey = "AUDIT:CONFIRM_REVIEW:${inst.installmentKey}:$now",
                    tenantId = inst.tenantId,
                    scheduleId = inst.scheduleId,
                    scheduleKey = inst.scheduleKey,
                    actionType = "CONFIRM_PENDING_REVIEW",
                    reason = updatedNote.ifBlank { "اعتماد قسط بعد مراجعة التحصيلات المرتبطة" },
                    previousValuesSummary = "approval=PENDING_REVIEW,status=${inst.status},collected=${inst.collectedHalalas}",
                    newValuesSummary = "approval=CONFIRMED,status=${updatedInst.status},collected=$sqlCollectedSum,verifiedTxCount=${linkedCollections.size}",
                    recalculatedInstallmentsCount = 1,
                    preservedPaidCount = if (resolvedStatus == InstallmentStatus.PAID) 1 else 0,
                    preservedPartialCount = if (resolvedStatus == InstallmentStatus.PARTIALLY_PAID) 1 else 0,
                    createdAtMillis = now
                )
            )

            PendingReviewConfirmationResult.Confirmed(
                updatedInstallment = updatedInst,
                verifiedCollectionsCount = linkedCollections.size,
                verifiedCollectedHalalas = sqlCollectedSum,
                updatedSchedule = updatedSchedule
            )
        }
    }

    suspend fun computePortfolioMetricsSnapshot(today: RiyadhDate = RiyadhDate.today()): PortfolioCollectionMetrics {
        return database.withTransaction {
            val installments = scheduledInstallmentDao.getAllInstallmentsOnce().map { it.toDomain() }
            val collections = paymentCollectionDao.getAllCollectionsOnce().map { it.toDomain() }
            InstallmentStatusAutoUpdater.computePortfolioMetrics(installments, collections, today)
        }
    }

    private suspend fun recalculateScheduleTotalLocked(scheduleId: Long?, nowMillis: Long): PaymentScheduleEntity? {
        if (scheduleId == null) return null
        val allForSchedule = scheduledInstallmentDao.getInstallmentsForScheduleOnce(scheduleId)
        val firstKey = allForSchedule.firstOrNull()?.scheduleKey
        val parentSchedule = firstKey?.let { paymentScheduleDao.getByScheduleKey(it) }
            ?: paymentScheduleDao.getAllSchedulesOnce().firstOrNull { it.id == scheduleId }
            ?: return null
        val newTotal = allForSchedule
            .filter {
                it.status != InstallmentStatus.CANCELLED.name &&
                    it.approvalState == InstallmentApprovalState.CONFIRMED.name
            }
            .sumOf { it.expectedHalalas }
        val updatedSchedule = parentSchedule.copy(
            totalScheduledHalalas = newTotal,
            updatedAtMillis = nowMillis
        )
        paymentScheduleDao.updateSchedule(updatedSchedule)
        return updatedSchedule
    }

    private fun resolveUnpaidPaymentStatus(
        dueDateMillis: Long,
        referenceMillis: Long = System.currentTimeMillis()
    ): PaymentStatus {
        val localPast = NotificationPlanner.startOfDay(dueDateMillis) < NotificationPlanner.startOfDay(referenceMillis)
        return if (localPast) PaymentStatus.OVERDUE else PaymentStatus.PENDING
    }

    private suspend fun syncTenantPaymentsAndScheduleLocked(
        savedTenant: TenantEntity,
        unit: UnitEntity?,
        property: PropertyEntity?,
        customItems: List<CustomScheduleDraft>,
        firstDueDateMillis: Long?,
        languageCode: String,
        replaceUnpaidExisting: Boolean
    ) {
        val isEn = languageCode == "en"
        val now = System.currentTimeMillis()
        val propName = property?.name ?: ""
        val unitNum = if (savedTenant.allUnitIds.size > 1) {
            savedTenant.allUnitIds.mapNotNull { unitDao.getUnitById(it)?.unitNumber }.joinToString("، ")
        } else {
            unit?.unitNumber ?: ""
        }
        val sortedCustomItems = customItems.sortedBy { it.dueDateMillis }
        val allExistingPayments = paymentDao.getPaymentsForTenantOnce(savedTenant.id)
        val existingInstallmentsForTenant = scheduledInstallmentDao.getInstallmentsForTenantOnce(savedTenant.id)
        val existingInstallmentsById = existingInstallmentsForTenant.associateBy { it.id }
        val allCollections = paymentCollectionDao.getAllCollectionsOnce()
        val legalLinkedPaymentIds = legalActionDao.getAllLegalActionsOnce()
            .flatMap { it.linkedPaymentIds }
            .toSet()

        fun isProtectedObligation(p: PaymentEntity): Boolean {
            if (p.statusEnum == PaymentStatus.PAID || p.statusEnum == PaymentStatus.REVERSED) return true
            if (p.isManuallyEdited || p.sourceSystem == "MICROSOFT_TODO") return true
            if (p.categoryEnum in setOf(
                    PaymentCategory.DEBT,
                    PaymentCategory.CANCELLATION_FEE,
                    PaymentCategory.OTHER_FEE,
                    PaymentCategory.ADVANCE
                )
            ) return true
            if (p.id in legalLinkedPaymentIds) return true
            if (allCollections.any { it.legacyPaymentId == p.id && it.allocationStatus == CollectionAllocationStatus.ALLOCATED.name }) {
                return true
            }
            val linkedInst = p.installmentId?.let { existingInstallmentsById[it] }
                ?: existingInstallmentsForTenant.firstOrNull { it.legacyPaymentId == p.id }
            if (linkedInst != null && (
                    linkedInst.collectedHalalas > 0L ||
                        linkedInst.status == InstallmentStatus.PAID.name ||
                        linkedInst.status == InstallmentStatus.PARTIALLY_PAID.name ||
                        linkedInst.approvalState == InstallmentApprovalState.PENDING_REVIEW.name ||
                        allCollections.any { it.installmentId == linkedInst.id && it.allocationStatus == CollectionAllocationStatus.ALLOCATED.name }
                    )
            ) {
                return true
            }
            return false
        }

        val survivingPayments = if (replaceUnpaidExisting) {
            allExistingPayments.toMutableList()
        } else {
            emptyList<PaymentEntity>().toMutableList()
        }

        var brokerageHandled = false
        var depositHandled = false
        val deletedReplaceablePaymentIds = mutableSetOf<Long>()

        if (replaceUnpaidExisting) {
            val iterator = survivingPayments.iterator()
            while (iterator.hasNext()) {
                val p = iterator.next()
                if (isProtectedObligation(p)) continue
                when (p.categoryEnum) {
                    PaymentCategory.BROKERAGE_FEE -> {
                        if (!brokerageHandled && savedTenant.brokerageFee > 0.0) {
                            val updatedFee = p.copy(
                                tenantNameSnapshot = savedTenant.fullName,
                                propertyId = savedTenant.propertyId ?: unit?.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = savedTenant.unitId,
                                unitNumberSnapshot = unitNum,
                                amount = savedTenant.brokerageFee,
                                dueDateMillis = savedTenant.leaseStartMillis,
                                status = resolveUnpaidPaymentStatus(savedTenant.leaseStartMillis, now).name
                            )
                            paymentDao.updatePayment(updatedFee)
                            brokerageHandled = true
                        } else {
                            scheduledInstallmentDao.clearLegacyPaymentReference(p.id)
                            paymentDao.deletePayment(p)
                            deletedReplaceablePaymentIds.add(p.id)
                            iterator.remove()
                        }
                    }
                    PaymentCategory.SECURITY_DEPOSIT -> {
                        if (!depositHandled && savedTenant.securityDeposit > 0.0) {
                            val updatedDep = p.copy(
                                tenantNameSnapshot = savedTenant.fullName,
                                propertyId = savedTenant.propertyId ?: unit?.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = savedTenant.unitId,
                                unitNumberSnapshot = unitNum,
                                amount = savedTenant.securityDeposit,
                                dueDateMillis = savedTenant.leaseStartMillis,
                                status = resolveUnpaidPaymentStatus(savedTenant.leaseStartMillis, now).name
                            )
                            paymentDao.updatePayment(updatedDep)
                            depositHandled = true
                        } else {
                            scheduledInstallmentDao.clearLegacyPaymentReference(p.id)
                            paymentDao.deletePayment(p)
                            deletedReplaceablePaymentIds.add(p.id)
                            iterator.remove()
                        }
                    }
                    PaymentCategory.RENT -> {
                        scheduledInstallmentDao.clearLegacyPaymentReference(p.id)
                        paymentDao.deletePayment(p)
                        deletedReplaceablePaymentIds.add(p.id)
                        iterator.remove()
                    }
                    else -> Unit
                }
            }
            if (deletedReplaceablePaymentIds.isNotEmpty()) {
                stripDeletedPaymentIdsFromLegalActionsLocked(deletedReplaceablePaymentIds)
            }
        }

        val protectedCollectedInstallments = existingInstallmentsForTenant.filter {
            it.status != InstallmentStatus.CANCELLED.name && (
                it.collectedHalalas > 0L ||
                    it.status == InstallmentStatus.PAID.name ||
                    it.status == InstallmentStatus.PARTIALLY_PAID.name ||
                    it.approvalState == InstallmentApprovalState.PENDING_REVIEW.name
                )
        }
        val matchedPreservedIds = mutableSetOf<Long>()
        val matchedProtectedInstIds = mutableSetOf<Long>()
        fun isAlreadyCoveredByPaidOrProtected(
            category: String,
            dueMillis: Long,
            periodStartMillis: Long? = null,
            periodEndMillis: Long? = null
        ): Boolean {
            val targetDay = RiyadhDate.fromEpochMillis(dueMillis)
            val matchPayment = survivingPayments.firstOrNull { p ->
                if (p.statusEnum == PaymentStatus.REVERSED || p.id in matchedPreservedIds || p.category != category) return@firstOrNull false
                val linkedInst = p.installmentId?.let { existingInstallmentsById[it] }
                val payDayMatch = RiyadhDate.fromEpochMillis(p.dueDateMillis) == targetDay
                val instDayMatch = linkedInst?.dueDateIso == targetDay.toIsoDate()
                val periodMatch = periodStartMillis != null &&
                    periodEndMillis != null &&
                    (p.dueDateMillis in periodStartMillis..periodEndMillis ||
                        (linkedInst != null && linkedInst.dueDateMillis in periodStartMillis..periodEndMillis))
                payDayMatch || instDayMatch || periodMatch
            }
            if (matchPayment != null) {
                matchedPreservedIds.add(matchPayment.id)
                matchPayment.installmentId?.let { matchedProtectedInstIds.add(it) }
                return true
            }
            if (category == PaymentCategory.RENT.name) {
                val matchInst = protectedCollectedInstallments.firstOrNull { inst ->
                    if (inst.id in matchedProtectedInstIds || inst.category != category) return@firstOrNull false
                    val dayMatch = inst.dueDateIso == targetDay.toIsoDate()
                    val periodMatch = periodStartMillis != null &&
                        periodEndMillis != null &&
                        inst.dueDateMillis in periodStartMillis..periodEndMillis
                    dayMatch || periodMatch
                }
                if (matchInst != null) {
                    matchedProtectedInstIds.add(matchInst.id)
                    return true
                }
            }
            return false
        }

        val newPayments = mutableListOf<PaymentEntity>()
        if (savedTenant.brokerageFee > 0.0 &&
            !brokerageHandled &&
            !isAlreadyCoveredByPaidOrProtected(PaymentCategory.BROKERAGE_FEE.name, savedTenant.leaseStartMillis)
        ) {
            newPayments.add(
                PaymentEntity(
                    receiptNumber = generateReceiptNumber("FEE"),
                    tenantId = savedTenant.id,
                    tenantNameSnapshot = savedTenant.fullName,
                    propertyId = savedTenant.propertyId ?: unit?.propertyId,
                    propertyNameSnapshot = propName,
                    unitId = savedTenant.unitId,
                    unitNumberSnapshot = unitNum,
                    category = PaymentCategory.BROKERAGE_FEE.name,
                    amount = savedTenant.brokerageFee,
                    dueDateMillis = savedTenant.leaseStartMillis,
                    status = resolveUnpaidPaymentStatus(savedTenant.leaseStartMillis, now).name,
                    notes = if (isEn) "Contract brokerage commission fee" else "عمولة السعي / الوساطة للعقد"
                )
            )
        }
        val depositAlreadyCovered = survivingPayments.any { p ->
            p.statusEnum != PaymentStatus.REVERSED &&
                p.id !in matchedPreservedIds &&
                PaymentBondClassifier.classifyPayment(p, existingInstallmentsById).effectiveCategory == PaymentCategory.SECURITY_DEPOSIT
        }
        if (savedTenant.securityDeposit > 0.0 &&
            !depositHandled &&
            !depositAlreadyCovered &&
            !isAlreadyCoveredByPaidOrProtected(PaymentCategory.SECURITY_DEPOSIT.name, savedTenant.leaseStartMillis)
        ) {
            newPayments.add(
                PaymentEntity(
                    receiptNumber = generateReceiptNumber("DEP"),
                    tenantId = savedTenant.id,
                    tenantNameSnapshot = savedTenant.fullName,
                    propertyId = savedTenant.propertyId ?: unit?.propertyId,
                    propertyNameSnapshot = propName,
                    unitId = savedTenant.unitId,
                    unitNumberSnapshot = unitNum,
                    category = PaymentCategory.SECURITY_DEPOSIT.name,
                    amount = savedTenant.securityDeposit,
                    dueDateMillis = savedTenant.leaseStartMillis,
                    status = resolveUnpaidPaymentStatus(savedTenant.leaseStartMillis, now).name,
                    notes = if (isEn) "Contract security deposit" else "مبلغ التأمين للعقد"
                )
            )
        }

        if (savedTenant.cycleEnum == PaymentCycle.CUSTOM && sortedCustomItems.isNotEmpty()) {
            sortedCustomItems.forEachIndexed { idx, item ->
                if (!isAlreadyCoveredByPaidOrProtected(PaymentCategory.RENT.name, item.dueDateMillis)) {
                    newPayments.add(
                        PaymentEntity(
                            receiptNumber = generateReceiptNumber("SCH-${idx + 1}"),
                            tenantId = savedTenant.id,
                            tenantNameSnapshot = savedTenant.fullName,
                            propertyId = savedTenant.propertyId ?: unit?.propertyId,
                            propertyNameSnapshot = propName,
                            unitId = savedTenant.unitId,
                            unitNumberSnapshot = unitNum,
                            category = PaymentCategory.RENT.name,
                            amount = item.amount,
                            dueDateMillis = item.dueDateMillis,
                            status = resolveUnpaidPaymentStatus(item.dueDateMillis, now).name,
                            notes = item.label.ifBlank { if (isEn) "Scheduled Payment" else "دفعة مجدولة" }
                        )
                    )
                }
            }
        } else if (savedTenant.rentAmount > 0.0) {
            val effectiveFirstDueMillis = firstDueDateMillis ?: savedTenant.leaseStartMillis
            val previewPlan = InstallmentScheduleGenerator.generate(
                ScheduleGenerationRequest(
                    scheduleKey = "TENANT_${savedTenant.id}",
                    tenantId = savedTenant.id,
                    propertyId = savedTenant.propertyId ?: unit?.propertyId,
                    unitId = savedTenant.unitId,
                    tenantNameSnapshot = savedTenant.fullName,
                    propertyNameSnapshot = propName,
                    unitNumberSnapshot = unitNum,
                    leaseStartMillis = savedTenant.leaseStartMillis,
                    leaseEndMillis = savedTenant.leaseEndMillis,
                    cycle = savedTenant.cycleEnum,
                    amountHalalas = MoneyHalala.toHalalas(savedTenant.rentAmount),
                    amountMode = ScheduleAmountMode.PER_INSTALLMENT,
                    partialFinalPolicy = PartialFinalInstallmentPolicy.INCLUDE_FULL_PERIOD,
                    firstDueDateMillis = effectiveFirstDueMillis,
                    allowHistoricalDates = true,
                    languageCode = languageCode
                )
            )
            val rentInstallments = previewPlan.installments.filter { it.category == PaymentCategory.RENT }
            if (rentInstallments.isNotEmpty()) {
                rentInstallments.forEachIndexed { idx, inst ->
                    val slotDueMillis = if (idx == 0) {
                        effectiveFirstDueMillis
                    } else {
                        inst.dueDate.toStartOfDayMillis() + 12 * 3_600_000L
                    }
                    if (!isAlreadyCoveredByPaidOrProtected(
                            category = PaymentCategory.RENT.name,
                            dueMillis = slotDueMillis,
                            periodStartMillis = inst.periodStartMillis,
                            periodEndMillis = inst.periodEndMillis
                        )
                    ) {
                        newPayments.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("RNT-${idx + 1}"),
                                tenantId = savedTenant.id,
                                tenantNameSnapshot = savedTenant.fullName,
                                propertyId = savedTenant.propertyId ?: unit?.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = savedTenant.unitId,
                                unitNumberSnapshot = unitNum,
                                category = PaymentCategory.RENT.name,
                                amount = MoneyHalala.toBigDecimalMajor(inst.expectedHalalas).toDouble(),
                                dueDateMillis = slotDueMillis,
                                status = resolveUnpaidPaymentStatus(slotDueMillis, now).name,
                                notes = inst.title
                            )
                        )
                    }
                }
            } else if (!isAlreadyCoveredByPaidOrProtected(PaymentCategory.RENT.name, effectiveFirstDueMillis)) {
                newPayments.add(
                    PaymentEntity(
                        receiptNumber = generateReceiptNumber("RNT"),
                        tenantId = savedTenant.id,
                        tenantNameSnapshot = savedTenant.fullName,
                        propertyId = savedTenant.propertyId ?: unit?.propertyId,
                        propertyNameSnapshot = propName,
                        unitId = savedTenant.unitId,
                        unitNumberSnapshot = unitNum,
                        category = PaymentCategory.RENT.name,
                        amount = savedTenant.rentAmount,
                        dueDateMillis = effectiveFirstDueMillis,
                        status = resolveUnpaidPaymentStatus(effectiveFirstDueMillis, now).name,
                        notes = if (isEn) {
                            "Rent payment (${savedTenant.cycleEnum.localizedLabel("en")})"
                        } else {
                            "دفعة إيجار (${savedTenant.cycleEnum.arabicLabel})"
                        }
                    )
                )
            }
        }

        if (newPayments.isNotEmpty()) {
            paymentDao.insertPayments(newPayments)
        }

        val existingSchedules = paymentScheduleDao.getSchedulesForTenantOnce(savedTenant.id)
        val targetSchedule = existingSchedules.firstOrNull { it.isActive } ?: existingSchedules.firstOrNull()
        if (targetSchedule == null) {
            syncNewContractScheduleLockedFromDrafts(
                tenant = savedTenant,
                unit = unit,
                property = property,
                customItems = sortedCustomItems,
                languageCode = languageCode,
                firstDueDateMillis = firstDueDateMillis
            )
        } else {
            val existingInstallments = scheduledInstallmentDao.getInstallmentsForScheduleOnce(targetSchedule.id)
            val hasAnyCollected = existingInstallments.any {
                it.collectedHalalas > 0L ||
                    it.status == InstallmentStatus.PAID.name ||
                    it.status == InstallmentStatus.PARTIALLY_PAID.name
            }
            val effectiveBoundaryMillis = firstDueDateMillis ?: savedTenant.leaseStartMillis
            val domainSchedule = if (hasAnyCollected) {
                targetSchedule.toDomain()
            } else {
                targetSchedule.toDomain().copy(
                    leaseStartMillis = savedTenant.leaseStartMillis,
                    anchorDayOfMonth = RiyadhDate.fromEpochMillis(effectiveBoundaryMillis).dayOfMonth
                )
            }
            val outcome = ContractScheduleLifecycleEngine.modifyOrRenewSchedule(
                existingSchedule = domainSchedule,
                existingInstallments = existingInstallments.map { it.toDomain() },
                newLeaseEndMillis = savedTenant.leaseEndMillis,
                newRentAmountHalalas = MoneyHalala.toHalalas(savedTenant.rentAmount.coerceAtLeast(0.0)),
                newCycle = savedTenant.cycleEnum,
                partialFinalPolicy = PartialFinalInstallmentPolicy.INCLUDE_FULL_PERIOD,
                customFutureItems = sortedCustomItems.map {
                    CustomInstallmentSpec(
                        dueDateMillis = it.dueDateMillis,
                        amountHalalas = MoneyHalala.toHalalas(it.amount),
                        label = it.label
                    )
                },
                effectiveFromDate = RiyadhDate.fromEpochMillis(effectiveBoundaryMillis),
                reason = "Tenant schedule updated",
                tenantNameSnapshot = savedTenant.fullName,
                propertyNameSnapshot = propName,
                unitNumberSnapshot = unitNum,
                languageCode = languageCode,
                nowMillis = now
            )
            if (outcome is ScheduleModificationOutcome.Success) {
                val effectivePlanSeq = if (targetSchedule.planSequence > 0) {
                    targetSchedule.planSequence
                } else {
                    (paymentScheduleDao.getMaxPlanSequenceOnce() + 1).coerceAtLeast(1)
                }
                val updatedScheduleEntity = outcome.updatedSchedule.toEntity().let {
                    if (hasAnyCollected) it.copy(id = targetSchedule.id, planSequence = effectivePlanSeq)
                    else it.copy(
                        id = targetSchedule.id,
                        planSequence = effectivePlanSeq,
                        leaseStartMillis = savedTenant.leaseStartMillis,
                        anchorDayOfMonth = RiyadhDate.fromEpochMillis(effectiveBoundaryMillis).dayOfMonth
                    )
                }
                paymentScheduleDao.updateSchedule(updatedScheduleEntity)
                val existingByKey = existingInstallments.associateBy { it.installmentKey }
                val resultingKeys = outcome.resultingInstallments.mapTo(mutableSetOf()) { it.installmentKey }
                for (existingInst in existingInstallments) {
                    if (existingInst.installmentKey !in resultingKeys &&
                        existingInst.collectedHalalas == 0L &&
                        paymentCollectionDao.getAllocatedSumForInstallmentOnce(existingInst.id) == 0L
                    ) {
                        scheduledInstallmentDao.updateInstallment(
                            existingInst.copy(
                                status = InstallmentStatus.CANCELLED.name,
                                cancelledAtMillis = now,
                                cancellationReason = "Superseded by tenant schedule update",
                                updatedAtMillis = now
                            )
                        )
                    }
                }
                for (rec in outcome.resultingInstallments) {
                    val existingInst = existingByKey[rec.installmentKey]
                    if (existingInst != null) {
                        scheduledInstallmentDao.updateInstallment(
                            rec.toEntity(resolvedScheduleId = targetSchedule.id, updatedAtMillis = now)
                                .copy(id = existingInst.id, legacyPaymentId = existingInst.legacyPaymentId)
                        )
                    } else {
                        scheduledInstallmentDao.insertInstallment(
                            rec.toEntity(resolvedScheduleId = targetSchedule.id, updatedAtMillis = now)
                        )
                    }
                }
                linkTenantPaymentsToScheduleInstallmentsLocked(
                    tenantId = savedTenant.id,
                    scheduleId = targetSchedule.id,
                    planSequence = effectivePlanSeq,
                    installments = scheduledInstallmentDao.getInstallmentsForScheduleOnce(targetSchedule.id)
                )
                contractScheduleAuditDao.insertAuditLog(outcome.auditEntry.toEntity(resolvedScheduleId = targetSchedule.id))
            }
        }
    }

    private suspend fun syncNewContractScheduleLocked(
        tenant: TenantEntity,
        unit: UnitEntity?,
        property: PropertyEntity?,
        customItems: List<CustomInstallmentSpec>,
        languageCode: String,
        firstDueDateMillis: Long? = null
    ) {
        syncNewContractScheduleLockedFromDrafts(
            tenant = tenant,
            unit = unit,
            property = property,
            customItems = customItems.map { CustomScheduleDraft(dueDateMillis = it.dueDateMillis, amount = it.amountHalalas / 100.0, label = it.label) },
            languageCode = languageCode,
            firstDueDateMillis = firstDueDateMillis
        )
    }

    @JvmName("syncNewContractScheduleLockedFromDrafts")
    private suspend fun syncNewContractScheduleLockedFromDrafts(
        tenant: TenantEntity,
        unit: UnitEntity?,
        property: PropertyEntity?,
        customItems: List<CustomScheduleDraft>,
        languageCode: String,
        firstDueDateMillis: Long? = null
    ) {
        val scheduleKey = "TENANT_${tenant.id}"
        if (paymentScheduleDao.getByScheduleKey(scheduleKey) != null) return
        val rentHalalas = MoneyHalala.toHalalas(tenant.rentAmount.coerceAtLeast(0.0))
        if (rentHalalas <= 0L && customItems.isEmpty()) return

        val plan = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = scheduleKey,
                tenantId = tenant.id,
                propertyId = tenant.propertyId ?: unit?.propertyId,
                unitId = tenant.unitId,
                tenantNameSnapshot = tenant.fullName,
                propertyNameSnapshot = property?.name ?: "",
                unitNumberSnapshot = unit?.unitNumber ?: "",
                leaseStartMillis = tenant.leaseStartMillis,
                leaseEndMillis = tenant.leaseEndMillis,
                cycle = tenant.cycleEnum,
                amountHalalas = rentHalalas,
                amountMode = ScheduleAmountMode.PER_INSTALLMENT,
                partialFinalPolicy = PartialFinalInstallmentPolicy.INCLUDE_FULL_PERIOD,
                firstDueDateMillis = firstDueDateMillis,
                allowHistoricalDates = true,
                customItems = customItems.sortedBy { it.dueDateMillis }.map {
                    CustomInstallmentSpec(
                        dueDateMillis = it.dueDateMillis,
                        amountHalalas = MoneyHalala.toHalalas(it.amount),
                        label = it.label
                    )
                },
                brokerageFeeHalalas = 0L,
                languageCode = languageCode
            )
        )
        if (!plan.isValid || plan.installments.isEmpty()) return
        val nextPlanSeq = (paymentScheduleDao.getMaxPlanSequenceOnce() + 1).coerceAtLeast(1)
        val scheduleId = paymentScheduleDao.insertSchedule(
            plan.schedule.toEntity().copy(planSequence = nextPlanSeq)
        )
        val now = System.currentTimeMillis()
        val insertedInstallments = mutableListOf<ScheduledInstallmentEntity>()
        for (inst in plan.installments) {
            val entityDraft = inst.toEntity(resolvedScheduleId = scheduleId, updatedAtMillis = now)
            val instId = scheduledInstallmentDao.insertInstallment(entityDraft)
            insertedInstallments.add(entityDraft.copy(id = instId))
        }
        linkTenantPaymentsToScheduleInstallmentsLocked(
            tenantId = tenant.id,
            scheduleId = scheduleId,
            planSequence = nextPlanSeq,
            installments = insertedInstallments
        )
    }

    private suspend fun linkTenantPaymentsToScheduleInstallmentsLocked(
        tenantId: Long,
        scheduleId: Long,
        planSequence: Int,
        installments: List<ScheduledInstallmentEntity>
    ) {
        if (planSequence <= 0 || installments.isEmpty()) return
        val allTenantPayments = paymentDao.getPaymentsForTenantOnce(tenantId)
        val contractRentPayments = allTenantPayments
            .filter { it.category == PaymentCategory.RENT.name && it.statusEnum != PaymentStatus.REVERSED }
        val activeContractInst = installments
            .filter { PaymentBondClassifier.isContractScheduleInstallment(it) }
            .sortedWith(compareBy({ it.periodIndex }, { it.dueDateMillis }, { it.id }))

        // Clear any stale schedule/installment code on non-contract fee/deposit payments for this tenant
        for (pay in allTenantPayments) {
            if (pay.statusEnum == PaymentStatus.REVERSED) continue
            if (pay.categoryEnum in setOf(
                    PaymentCategory.BROKERAGE_FEE,
                    PaymentCategory.SECURITY_DEPOSIT,
                    PaymentCategory.CANCELLATION_FEE,
                    PaymentCategory.OTHER_FEE
                ) && (pay.installmentCode.isNotBlank() || pay.scheduleId != null || pay.installmentId != null)
            ) {
                paymentDao.updatePayment(
                    pay.copy(
                        scheduleId = null,
                        installmentId = null,
                        installmentCode = ""
                    )
                )
            }
        }

        if (contractRentPayments.isEmpty() || activeContractInst.isEmpty()) return

        val repairedInstIds = mutableSetOf<Long>()
        for (pay in contractRentPayments) {
            val dueIso = RiyadhDate.fromEpochMillis(pay.dueDateMillis).toIsoDate()
            val matchedInst = pay.installmentId?.let { id -> activeContractInst.firstOrNull { it.id == id } }
                ?: activeContractInst.firstOrNull { it.legacyPaymentId == pay.id }
                ?: activeContractInst.firstOrNull { it.category == pay.category && it.dueDateIso == dueIso }
                ?: activeContractInst.firstOrNull {
                    it.category == pay.category &&
                        kotlin.math.abs(it.dueDateMillis - pay.dueDateMillis) <= 43_200_000L
                }
            if (matchedInst != null) {
                val contractIndex = activeContractInst.indexOfFirst { it.id == matchedInst.id } + 1
                val code = "$planSequence/$contractIndex"
                if (pay.scheduleId != scheduleId ||
                    pay.installmentId != matchedInst.id ||
                    pay.installmentCode != code
                ) {
                    paymentDao.updatePayment(
                        pay.copy(
                            scheduleId = scheduleId,
                            installmentId = matchedInst.id,
                            installmentCode = code
                        )
                    )
                }
                if (pay.isUnpaidOpen && matchedInst.id !in repairedInstIds) {
                    val currentLegacyPay = matchedInst.legacyPaymentId?.let { legId ->
                        allTenantPayments.firstOrNull { it.id == legId }
                    }
                    if (currentLegacyPay == null || currentLegacyPay.statusEnum == PaymentStatus.REVERSED) {
                        scheduledInstallmentDao.updateInstallment(
                            matchedInst.copy(legacyPaymentId = pay.id)
                        )
                        repairedInstIds.add(matchedInst.id)
                    }
                }
            }
        }
    }

    /**
     * Inspects existing payment records non-destructively to:
     * 1) Strip erroneous contract installment codes/links from brokerage fees, security deposits, and other fees.
     * 2) Safely reclassify legacy records whose notes/relations unambiguously identify them as
     *    security deposit or brokerage/cancellation fee (without touching ambiguous records or deleting anything).
     */
    suspend fun reclassifyLegacyFeeBondsSafely(): LegacyBondReclassificationReport {
        val prePayments = paymentDao.getAllPaymentsOnce()
        val preInstallmentsById = scheduledInstallmentDao.getAllInstallmentsOnce().associateBy { it.id }
        var needsMutation = false
        var preAmbiguous = 0

        for (pay in prePayments) {
            val cls = PaymentBondClassifier.classifyPayment(pay, preInstallmentsById)
            if (!cls.isContractInstallment) {
                val newCategory = if (cls.wasReclassifiedFromLegacy) {
                    cls.effectiveCategory.name
                } else {
                    pay.category
                }
                val keepDebtInstLink = pay.categoryEnum == PaymentCategory.DEBT &&
                    pay.installmentId != null &&
                    preInstallmentsById[pay.installmentId] != null
                val newScheduleId = if (keepDebtInstLink) pay.scheduleId else null
                val newInstallmentId = if (keepDebtInstLink) pay.installmentId else null
                val newInstallmentCode = ""

                if (newCategory != pay.category ||
                    pay.installmentCode != newInstallmentCode ||
                    newScheduleId != pay.scheduleId ||
                    newInstallmentId != pay.installmentId
                ) {
                    needsMutation = true
                    break
                } else if (pay.categoryEnum == PaymentCategory.ADVANCE && pay.notes.isNotBlank()) {
                    preAmbiguous++
                }
            } else if (pay.categoryEnum == PaymentCategory.RENT &&
                pay.installmentId == null &&
                pay.scheduleId == null &&
                pay.notes.isNotBlank()
            ) {
                preAmbiguous++
            }
        }
        if (!needsMutation) {
            return LegacyBondReclassificationReport(
                scannedCount = prePayments.size,
                reclassifiedCount = 0,
                clearedCodeCount = 0,
                preservedAmbiguousCount = preAmbiguous
            )
        }

        return database.withTransaction {
            val allPayments = paymentDao.getAllPaymentsOnce()
            val installmentsById = scheduledInstallmentDao.getAllInstallmentsOnce().associateBy { it.id }
            var reclassified = 0
            var clearedCodes = 0
            var ambiguousPreserved = 0

            for (pay in allPayments) {
                val cls = PaymentBondClassifier.classifyPayment(pay, installmentsById)
                if (!cls.isContractInstallment) {
                    val newCategory = if (cls.wasReclassifiedFromLegacy) {
                        cls.effectiveCategory.name
                    } else {
                        pay.category
                    }
                    val keepDebtInstLink = pay.categoryEnum == PaymentCategory.DEBT &&
                        pay.installmentId != null &&
                        installmentsById[pay.installmentId] != null
                    val newScheduleId = if (keepDebtInstLink) pay.scheduleId else null
                    val newInstallmentId = if (keepDebtInstLink) pay.installmentId else null
                    val newInstallmentCode = ""

                    val categoryChanged = newCategory != pay.category
                    val codeCleared = pay.installmentCode != newInstallmentCode ||
                        newScheduleId != pay.scheduleId ||
                        newInstallmentId != pay.installmentId

                    if (categoryChanged || codeCleared) {
                        paymentDao.updatePayment(
                            pay.copy(
                                category = newCategory,
                                scheduleId = newScheduleId,
                                installmentId = newInstallmentId,
                                installmentCode = newInstallmentCode
                            )
                        )
                        if (categoryChanged) reclassified++
                        if (codeCleared) clearedCodes++
                    } else if (pay.categoryEnum == PaymentCategory.ADVANCE && pay.notes.isNotBlank()) {
                        ambiguousPreserved++
                    }
                } else if (pay.categoryEnum == PaymentCategory.RENT &&
                    pay.installmentId == null &&
                    pay.scheduleId == null &&
                    pay.notes.isNotBlank()
                ) {
                    ambiguousPreserved++
                }
            }

            LegacyBondReclassificationReport(
                scannedCount = allPayments.size,
                reclassifiedCount = reclassified,
                clearedCodeCount = clearedCodes,
                preservedAmbiguousCount = ambiguousPreserved
            )
        }
    }

    private suspend fun syncLegacyPaidPaymentIntoV14Locked(payment: PaymentEntity) {
        if (payment.id <= 0L || payment.statusEnum != PaymentStatus.PAID) return
        val txKey = "LEGACY_TX_${payment.id}"
        if (paymentCollectionDao.getByTransactionKey(txKey) != null) return
        Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)

        val amountHalalas = MoneyHalala.toHalalas(payment.amount.coerceAtLeast(0.0))
        if (amountHalalas <= 0L) return

        val paidAt = payment.paidDateMillis ?: payment.createdAt.takeIf { it > 0L } ?: payment.dueDateMillis
        val paymentDueIso = RiyadhDate.fromEpochMillis(payment.dueDateMillis).toIsoDate()
        val eligibleInstallments = payment.tenantId?.let { tid ->
            scheduledInstallmentDao.getInstallmentsForTenantOnce(tid)
                .filter { inst ->
                    inst.status != InstallmentStatus.CANCELLED.name &&
                        inst.approvalState == InstallmentApprovalState.CONFIRMED.name &&
                        (inst.category == payment.category ||
                            (payment.categoryEnum == PaymentCategory.DEBT &&
                                payment.installmentId != null &&
                                inst.id == payment.installmentId))
                }
                .filter { inst ->
                    val alreadyAllocated = paymentCollectionDao.getAllocatedSumForInstallmentOnce(inst.id)
                    val remaining = (inst.expectedHalalas - alreadyAllocated).coerceAtLeast(0L)
                    (inst.legacyPaymentId == payment.id ||
                        (payment.installmentId != null && inst.id == payment.installmentId) ||
                        remaining == amountHalalas) &&
                        remaining >= amountHalalas
                }
        }.orEmpty()
        val candidateInstallment = eligibleInstallments.firstOrNull { payment.installmentId != null && it.id == payment.installmentId }
            ?: eligibleInstallments.firstOrNull { it.legacyPaymentId == payment.id }
            ?: eligibleInstallments.firstOrNull { it.dueDateIso == paymentDueIso }
            ?: eligibleInstallments.firstOrNull()

        if (candidateInstallment != null) {
            val insertedTx = PaymentCollectionTransactionEntity(
                transactionKey = txKey,
                installmentId = candidateInstallment.id,
                installmentKey = candidateInstallment.installmentKey,
                tenantId = payment.tenantId,
                propertyId = payment.propertyId ?: candidateInstallment.propertyId,
                unitId = payment.unitId ?: candidateInstallment.unitId,
                tenantNameSnapshot = payment.tenantNameSnapshot.ifBlank { candidateInstallment.tenantNameSnapshot },
                propertyNameSnapshot = payment.propertyNameSnapshot.ifBlank { candidateInstallment.propertyNameSnapshot },
                unitNumberSnapshot = payment.unitNumberSnapshot.ifBlank { candidateInstallment.unitNumberSnapshot },
                receiptNumber = payment.receiptNumber,
                internalReferenceCode = if (payment.receiptNumber.isBlank()) "INT-PAY-${payment.id}" else "",
                amountHalalas = amountHalalas,
                paymentMethod = payment.paymentMethod,
                collectedAtMillis = paidAt,
                recordedAtMillis = payment.createdAt,
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = paidAt,
                notes = payment.notes,
                legacyPaymentId = payment.id
            )
            paymentCollectionDao.insertCollection(insertedTx)
            val newSum = paymentCollectionDao.getAllocatedSumForInstallmentOnce(candidateInstallment.id)
            val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                candidateInstallment.toDomain().copy(collectedHalalas = newSum),
                RiyadhDate.today()
            )
            scheduledInstallmentDao.updateInstallment(
                candidateInstallment.copy(
                    collectedHalalas = newSum,
                    status = resolvedStatus.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        } else {
            paymentCollectionDao.insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = txKey,
                    installmentId = null,
                    installmentKey = null,
                    tenantId = payment.tenantId,
                    propertyId = payment.propertyId,
                    unitId = payment.unitId,
                    tenantNameSnapshot = payment.tenantNameSnapshot,
                    propertyNameSnapshot = payment.propertyNameSnapshot,
                    unitNumberSnapshot = payment.unitNumberSnapshot,
                    receiptNumber = payment.receiptNumber,
                    internalReferenceCode = if (payment.receiptNumber.isBlank()) "INT-PAY-${payment.id}" else "",
                    amountHalalas = amountHalalas,
                    paymentMethod = payment.paymentMethod,
                    collectedAtMillis = paidAt,
                    recordedAtMillis = payment.createdAt,
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name,
                    allocatedAtMillis = null,
                    notes = payment.notes,
                    legacyPaymentId = payment.id
                )
            )
        }
    }

    suspend fun saveExpense(expense: ExpenseEntity): Long {
        return database.withTransaction {
            if (expense.id == 0L) {
                expenseDao.insertExpense(expense)
            } else {
                val existingDb = expenseDao.getExpenseById(expense.id)
                if (existingDb == null) {
                    expenseDao.insertExpense(expense.copy(id = 0L))
                } else {
                    val merged = expense.copy(
                        createdAt = existingDb.createdAt,
                        sourceSystem = existingDb.sourceSystem,
                        sourceListId = existingDb.sourceListId,
                        sourceTaskId = existingDb.sourceTaskId,
                        sourceKey = existingDb.sourceKey,
                        sourceContentHash = existingDb.sourceContentHash,
                        lastSyncedAtMillis = existingDb.lastSyncedAtMillis,
                        isManuallyEdited = existingDb.isManuallyEdited ||
                            expense.isManuallyEdited ||
                            existingDb.sourceSystem == "MICROSOFT_TODO"
                    )
                    expenseDao.updateExpense(merged)
                    merged.id
                }
            }
        }
    }

    suspend fun markExpensePaid(expense: ExpenseEntity) {
        expenseDao.updateExpense(
            expense.copy(
                status = ExpenseStatus.PAID.name,
                isManuallyEdited = expense.isManuallyEdited || expense.sourceSystem == "MICROSOFT_TODO"
            )
        )
    }

    suspend fun deleteExpense(expense: ExpenseEntity) {
        expenseDao.deleteExpense(expense)
    }

    // --- Marketing Offers ---
    suspend fun saveMarketingOffer(offer: MarketingOfferEntity): Long {
        return if (offer.id == 0L) {
            marketingOfferDao.insertOffer(offer)
        } else {
            marketingOfferDao.updateOffer(offer)
            offer.id
        }
    }

    suspend fun deleteMarketingOffer(offer: MarketingOfferEntity) {
        marketingOfferDao.deleteOffer(offer)
    }

    // --- Marketing Leads & Conversion ---
    suspend fun saveMarketingLeadChecked(
        lead: MarketingLeadEntity,
        languageCode: String = "ar"
    ): LeadSaveResult {
        val isEn = languageCode == "en"
        val cleanedName = lead.fullName.trim()
        val cleanedPhone = lead.primaryPhone.trim()
        if (cleanedName.isBlank() || cleanedPhone.isBlank()) {
            return LeadSaveResult.ValidationError(
                if (isEn) "Please enter the lead name and primary phone number" else "يرجى إدخال اسم المهتم ورقم الجوال الأساسي"
            )
        }
        if (lead.isCompany && lead.nationalIdNumber.isNotBlank() &&
            !LeadAndTenantDedupHelper.isValidCommercialRegNumber(lead.nationalIdNumber)
        ) {
            return LeadSaveResult.ValidationError(
                if (isEn) "Commercial Reg. / Unified No. must be 10 digits" else "رقم السجل التجاري / الموحد يجب أن يتكون من 10 أرقام"
            )
        }

        val encodedExtraPhones = LeadAndTenantDedupHelper.encodeExtraPhones(lead.extraPhones)

        return database.withTransaction {
            val existingDbLead = if (lead.id != 0L) marketingLeadDao.getLeadById(lead.id) else null
            if (existingDbLead != null && existingDbLead.isApproved) {
                return@withTransaction LeadSaveResult.AlreadyApprovedLocked(existingDbLead)
            }

            val existingLeads = marketingLeadDao.getAllLeadsOnce()
            val dupLead = LeadAndTenantDedupHelper.findDuplicateLead(
                primaryPhone = cleanedPhone,
                secondaryPhone = encodedExtraPhones,
                nationalIdNumber = lead.nationalIdNumber,
                existingLeads = existingLeads,
                excludeLeadId = lead.id,
                languageCode = languageCode,
                additionalPhones = lead.extraPhones
            )
            if (dupLead != null) {
                return@withTransaction LeadSaveResult.DuplicateLead(dupLead.first, dupLead.second)
            }

            val resolvedUnit = lead.unitId?.let { unitDao.getUnitById(it) }
            val resolvedPropertyId = resolvedUnit?.propertyId ?: lead.propertyId
            val resolvedProperty = resolvedPropertyId?.let { propertyDao.getPropertyById(it) }
            val safeStatus = if (lead.statusEnum == LeadStatus.APPROVED) LeadStatus.NEW.name else lead.statusEnum.name
            val now = System.currentTimeMillis()

            val normalizedLead = lead.copy(
                fullName = cleanedName,
                primaryPhone = cleanedPhone,
                secondaryPhone = encodedExtraPhones,
                nationalIdNumber = lead.nationalIdNumber.trim(),
                propertyId = resolvedPropertyId,
                propertyNameSnapshot = resolvedProperty?.name ?: lead.propertyNameSnapshot.trim(),
                unitId = resolvedUnit?.id ?: lead.unitId,
                unitNumberSnapshot = resolvedUnit?.unitNumber ?: lead.unitNumberSnapshot.trim(),
                desiredUnitIdsJoined = MarketingLeadEntity.encodeDesiredUnitsAndType(
                    unitIds = lead.desiredUnitIds,
                    tenantType = lead.tenantTypeEnum
                ),
                proposedRentAmount = lead.proposedRentAmount.coerceAtLeast(0.0),
                brokerageFee = lead.brokerageFee.coerceAtLeast(0.0),
                securityDeposit = lead.securityDeposit.coerceAtLeast(0.0),
                earlyCancellationFee = lead.earlyCancellationFee.coerceAtLeast(0.0),
                status = safeStatus,
                notes = lead.notes.trim(),
                updatedAt = now
            )

            val savedId = if (normalizedLead.id == 0L) {
                marketingLeadDao.insertLead(normalizedLead.copy(createdAt = now))
            } else {
                marketingLeadDao.updateLead(normalizedLead)
                normalizedLead.id
            }
            LeadSaveResult.Success(savedId)
        }
    }

    suspend fun updateMarketingLeadStatus(lead: MarketingLeadEntity, newStatus: LeadStatus): Boolean {
        if (lead.isApproved || newStatus == LeadStatus.APPROVED) return false
        return database.withTransaction {
            val fresh = marketingLeadDao.getLeadById(lead.id) ?: return@withTransaction false
            if (fresh.isApproved) return@withTransaction false
            marketingLeadDao.updateLead(
                fresh.copy(
                    status = newStatus.name,
                    updatedAt = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun deleteMarketingLead(lead: MarketingLeadEntity): Boolean {
        return database.withTransaction {
            val fresh = marketingLeadDao.getLeadById(lead.id) ?: return@withTransaction false
            if (fresh.isApproved) {
                false
            } else {
                marketingLeadDao.deleteLead(fresh)
                true
            }
        }
    }

    suspend fun approveLeadAndConvertToTenant(
        lead: MarketingLeadEntity,
        targetUnitId: Long?,
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        rentAmountOverride: Double? = null,
        paymentCycle: PaymentCycle = lead.cycleEnum,
        brokerageFee: Double = lead.brokerageFee,
        securityDeposit: Double = lead.securityDeposit,
        earlyCancellationFee: Double = lead.earlyCancellationFee,
        approvalNote: String = "",
        customItems: List<CustomScheduleDraft> = emptyList(),
        generateInitialSchedulePayments: Boolean = true,
        languageCode: String = "ar",
        firstDueDateMillis: Long? = null
    ): LeadApprovalResult {
        val isEn = languageCode == "en"
        val cleanedName = lead.fullName.trim()
        val cleanedPhone = lead.primaryPhone.trim()
        if (cleanedName.isBlank() || cleanedPhone.isBlank()) {
            return LeadApprovalResult.ValidationError(
                if (isEn) "Please enter the lead name and primary phone before approval" else "يرجى إدخال اسم المهتم ورقم الجوال الأساسي قبل الاعتماد"
            )
        }
        if (leaseEndMillis <= leaseStartMillis) {
            return LeadApprovalResult.ValidationError(
                if (isEn) "Lease end date must be after start date" else "تاريخ نهاية العقد يجب أن يكون بعد تاريخ البداية"
            )
        }
        if (lead.isCompany && lead.nationalIdNumber.isNotBlank() &&
            !LeadAndTenantDedupHelper.isValidCommercialRegNumber(lead.nationalIdNumber)
        ) {
            return LeadApprovalResult.ValidationError(
                if (isEn) "Commercial Reg. / Unified No. must be 10 digits" else "رقم السجل التجاري / الموحد يجب أن يتكون من 10 أرقام"
            )
        }

        val normalizedExtraPhones = lead.extraPhones
        val encodedExtraPhones = LeadAndTenantDedupHelper.encodeExtraPhones(normalizedExtraPhones)

        return database.withTransaction {
            val existingDbLead = if (lead.id != 0L) marketingLeadDao.getLeadById(lead.id) else null
            if (existingDbLead != null && existingDbLead.isApproved) {
                return@withTransaction LeadApprovalResult.AlreadyApproved(existingDbLead)
            }

            val allLeads = marketingLeadDao.getAllLeadsOnce()
            val duplicateLead = LeadAndTenantDedupHelper.findDuplicateLead(
                primaryPhone = cleanedPhone,
                secondaryPhone = encodedExtraPhones,
                nationalIdNumber = lead.nationalIdNumber,
                existingLeads = allLeads,
                excludeLeadId = lead.id,
                languageCode = languageCode,
                additionalPhones = normalizedExtraPhones
            )
            if (duplicateLead != null) {
                return@withTransaction LeadApprovalResult.DuplicateLead(duplicateLead.first, duplicateLead.second)
            }

            val allTenants = tenantDao.getAllTenantsOnce()
            val duplicateTenant = LeadAndTenantDedupHelper.findDuplicateTenant(
                primaryPhone = cleanedPhone,
                secondaryPhone = encodedExtraPhones,
                nationalIdNumber = lead.nationalIdNumber,
                existingTenants = allTenants,
                languageCode = languageCode,
                additionalPhones = normalizedExtraPhones
            )
            if (duplicateTenant != null) {
                return@withTransaction LeadApprovalResult.DuplicateTenant(duplicateTenant.first, duplicateTenant.second)
            }

            val resolvedUnitId = targetUnitId ?: existingDbLead?.unitId ?: lead.unitId
                ?: return@withTransaction LeadApprovalResult.ValidationError(
                    if (isEn) "Please select the target unit before approving this lead" else "يرجى تحديد الوحدة العقارية المطلوبة لاعتماد المهتم"
                )

            val unit = unitDao.getUnitById(resolvedUnitId)
                ?: return@withTransaction LeadApprovalResult.UnitNotAvailable(
                    null,
                    if (isEn) "Selected unit not found" else "الوحدة المحددة غير موجودة"
                )

            if (unit.statusEnum != UnitStatus.VACANT) {
                return@withTransaction LeadApprovalResult.UnitNotAvailable(
                    unit = unit,
                    reason = if (isEn) {
                        "Cannot approve lead for unit ${unit.unitNumber} because its status is: ${unit.statusEnum.localizedLabel("en")}"
                    } else {
                        "لا يمكن اعتماد المهتم على الوحدة ${unit.unitNumber} لأن حالتها الحالية: ${unit.statusEnum.arabicLabel}"
                    }
                )
            }

            val property = propertyDao.getPropertyById(unit.propertyId)
            val finalRent = (rentAmountOverride ?: lead.proposedRentAmount)
                .takeIf { it > 0.0 } ?: unit.rentAmount.coerceAtLeast(0.0)
            val now = System.currentTimeMillis()
            val cleanedApprovalNote = approvalNote.trim()
            val combinedTenantNotes = listOfNotNull(
                lead.notes.trim().takeIf { it.isNotBlank() },
                cleanedApprovalNote.takeIf { it.isNotBlank() }?.let {
                    if (isEn) "Approval note: $it" else "ملاحظة الاعتماد: $it"
                }
            ).joinToString("\n")

            val leadIdDocPaths = listOfNotNull(lead.idDocumentPath.trim().takeIf { it.isNotBlank() })
            val newTenant = TenantEntity(
                fullName = cleanedName,
                primaryPhone = cleanedPhone,
                secondaryPhone = normalizedExtraPhones.firstOrNull().orEmpty(),
                additionalPhonesJoined = encodedExtraPhones,
                tenantType = lead.tenantTypeEnum.name,
                nationalIdNumber = lead.nationalIdNumber.trim(),
                unitId = unit.id,
                propertyId = unit.propertyId,
                linkedUnitIdsJoined = unit.id.toString(),
                leaseStartMillis = leaseStartMillis,
                leaseEndMillis = leaseEndMillis,
                rentAmount = finalRent,
                paymentCycle = paymentCycle.name,
                brokerageFee = brokerageFee.coerceAtLeast(0.0),
                earlyCancellationFee = earlyCancellationFee.coerceAtLeast(0.0),
                securityDeposit = securityDeposit.coerceAtLeast(0.0),
                birthDateMillis = lead.birthDateMillis,
                idDocumentPath = lead.idDocumentPath,
                idDocumentPathsJoined = DelimitedPathCodec.encodePaths(leadIdDocPaths),
                isActive = true,
                notes = combinedTenantNotes,
                createdAt = now
            )

            val savedTenantId = tenantDao.insertTenant(newTenant)
            unitDao.updateUnitStatus(unit.id, UnitStatus.OCCUPIED.name)

            val sortedCustomItems = customItems.sortedBy { it.dueDateMillis }
            if (paymentCycle == PaymentCycle.CUSTOM && sortedCustomItems.isNotEmpty()) {
                customScheduleDao.insertAll(
                    sortedCustomItems.map {
                        CustomScheduleItemEntity(
                            tenantId = savedTenantId,
                            dueDateMillis = it.dueDateMillis,
                            amount = it.amount,
                            label = it.label.ifBlank { if (isEn) "Scheduled Payment" else "دفعة مجدولة" }
                        )
                    }
                )
            }

            val savedTenantWithId = newTenant.copy(id = savedTenantId)
            if (generateInitialSchedulePayments) {
                syncTenantPaymentsAndScheduleLocked(
                    savedTenant = savedTenantWithId,
                    unit = unit,
                    property = property,
                    customItems = sortedCustomItems,
                    firstDueDateMillis = firstDueDateMillis,
                    languageCode = languageCode,
                    replaceUnpaidExisting = false
                )
            } else {
                syncNewContractScheduleLockedFromDrafts(
                    tenant = savedTenantWithId,
                    unit = unit,
                    property = property,
                    customItems = sortedCustomItems,
                    languageCode = languageCode,
                    firstDueDateMillis = firstDueDateMillis
                )
            }

            val baseLead = existingDbLead ?: lead
            val approvedLead = baseLead.copy(
                fullName = cleanedName,
                primaryPhone = cleanedPhone,
                secondaryPhone = encodedExtraPhones,
                nationalIdNumber = lead.nationalIdNumber.trim(),
                propertyId = unit.propertyId,
                propertyNameSnapshot = property?.name ?: baseLead.propertyNameSnapshot,
                unitId = unit.id,
                unitNumberSnapshot = unit.unitNumber,
                desiredUnitIdsJoined = MarketingLeadEntity.encodeDesiredUnitsAndType(
                    unitIds = baseLead.desiredUnitIds,
                    tenantType = lead.tenantTypeEnum
                ),
                proposedRentAmount = finalRent,
                paymentCycle = paymentCycle.name,
                brokerageFee = brokerageFee.coerceAtLeast(0.0),
                securityDeposit = securityDeposit.coerceAtLeast(0.0),
                earlyCancellationFee = earlyCancellationFee.coerceAtLeast(0.0),
                status = LeadStatus.APPROVED.name,
                convertedTenantId = savedTenantId,
                convertedUnitId = unit.id,
                convertedUnitNumberSnapshot = unit.unitNumber,
                convertedPropertyNameSnapshot = property?.name ?: "",
                approvedAtMillis = now,
                approvalNote = cleanedApprovalNote,
                updatedAt = now
            )

            val savedLeadId = if (approvedLead.id == 0L) {
                marketingLeadDao.insertLead(approvedLead.copy(createdAt = now))
            } else {
                marketingLeadDao.updateLead(approvedLead)
                approvedLead.id
            }

            LeadApprovalResult.Success(
                leadId = savedLeadId,
                tenantId = savedTenantId,
                unitId = unit.id,
                unitNumber = unit.unitNumber,
                propertyName = property?.name ?: ""
            )
        }
    }

    // --- Calendar Tasks & Events ---
    suspend fun saveTask(task: TaskEventEntity): Long {
        return if (task.id == 0L) {
            taskEventDao.insertTask(task)
        } else {
            val updated = if (task.sourceSystem == "MICROSOFT_TODO") {
                task.copy(isManuallyEdited = true)
            } else task
            taskEventDao.updateTask(updated)
            updated.id
        }
    }

    suspend fun toggleTaskCompleted(task: TaskEventEntity) {
        taskEventDao.updateTask(
            task.copy(
                isCompleted = !task.isCompleted,
                isManuallyEdited = task.isManuallyEdited || task.sourceSystem == "MICROSOFT_TODO"
            )
        )
    }

    suspend fun deleteTask(task: TaskEventEntity) {
        taskEventDao.deleteTask(task)
    }

    // --- Communication Templates ---
    suspend fun saveCommunicationTemplate(template: CommunicationTemplateEntity): Long {
        return if (template.id == 0L) {
            communicationTemplateDao.insertTemplate(template)
        } else {
            communicationTemplateDao.updateTemplate(template)
            template.id
        }
    }

    suspend fun deleteCommunicationTemplate(template: CommunicationTemplateEntity) {
        communicationTemplateDao.deleteTemplate(template)
    }

    suspend fun seedDefaultTemplatesIfEmpty(languageCode: String = "ar") {
        if (communicationTemplateDao.getTemplateCount() > 0) return
        val isEn = languageCode == "en"
        val templates = if (isEn) {
            listOf(
                CommunicationTemplateEntity(
                    title = "Rent Due Reminder",
                    category = TemplateCategory.RENT_REMINDER.name,
                    body = "Hello {الاسم}, this is a reminder regarding the upcoming rent payment for {العقار} - Unit {الوحدة} of {المبلغ}. Thank you."
                ),
                CommunicationTemplateEntity(
                    title = "Overdue Payment Notice",
                    category = TemplateCategory.OVERDUE_NOTICE.name,
                    body = "Hello {الاسم}, please note there is an overdue rent payment for Unit {الوحدة} in {العقار} of {المبلغ}. Kindly settle it and share the transfer receipt."
                ),
                CommunicationTemplateEntity(
                    title = "Lease Renewal Invitation",
                    category = TemplateCategory.RENEWAL.name,
                    body = "Dear {الاسم}, your lease agreement for {العقار} (Unit {الوحدة}) is nearing expiry. Please contact us to confirm renewal for the next term."
                ),
                CommunicationTemplateEntity(
                    title = "New Tenant Welcome",
                    category = TemplateCategory.WELCOME.name,
                    body = "Welcome {الاسم} to {العقار} - Unit {الوحدة}. We wish you a pleasant stay and are happy to help with any inquiry or maintenance request."
                ),
                CommunicationTemplateEntity(
                    title = "Scheduled Maintenance Notice",
                    category = TemplateCategory.MAINTENANCE.name,
                    body = "Hello {الاسم}, we would like to inform you of a scheduled maintenance visit at {العقار} - Unit {الوحدة}. Please confirm a convenient time."
                )
            )
        } else {
            listOf(
                CommunicationTemplateEntity(
                    title = "تذكير بموعد سداد الإيجار",
                    category = TemplateCategory.RENT_REMINDER.name,
                    body = "السلام عليكم {الاسم}، نود تذكيركم بقرب موعد استحقاق دفعة الإيجار الخاصة بـ {العقار} - وحدة {الوحدة} بمبلغ {المبلغ}. شاكرين تعاونكم الدائم."
                ),
                CommunicationTemplateEntity(
                    title = "إشعار تأخر عن السداد",
                    category = TemplateCategory.OVERDUE_NOTICE.name,
                    body = "مرحباً {الاسم}، نلفت عنايتكم إلى وجود دفعة إيجار متأخرة لوحدة {الوحدة} في {العقار} بقيمة {المبلغ}. يرجى المبادرة بالسداد وإرسال إيصال التحويل."
                ),
                CommunicationTemplateEntity(
                    title = "دعوة لتجديد عقد الإيجار",
                    category = TemplateCategory.RENEWAL.name,
                    body = "عزيزي المستأجر {الاسم}، يقترب عقد الإيجار الخاص بـ {العقار} (وحدة {الوحدة}) من الانتهاء. نرجو التواصل معنا لتأكيد الرغبة في التجديد للفترة القادمة."
                ),
                CommunicationTemplateEntity(
                    title = "رسالة ترحيب بمستأجر جديد",
                    category = TemplateCategory.WELCOME.name,
                    body = "أهلاً بكم {الاسم} في {العقار} - وحدة {الوحدة}. نتمنى لكم إقامة مريحة وموفقة، ويسعدنا تواصلكم لأي استفسار أو طلب صيانة."
                ),
                CommunicationTemplateEntity(
                    title = "إشعار موعد صيانة دورية",
                    category = TemplateCategory.MAINTENANCE.name,
                    body = "السلام عليكم {الاسم}، نود إشعاركم بوجود زيارة لفريق الصيانة في {العقار} - وحدة {الوحدة}. يرجى تأكيد الموعد المناسب لتواجدكم."
                )
            )
        }
        communicationTemplateDao.insertTemplates(templates)
    }

    // --- Contact Export Templates ---
    suspend fun getContactExportTemplatesOnce(): List<ContactExportTemplateEntity> =
        contactExportTemplateDao.getAllTemplatesOnce()

    suspend fun getDefaultContactExportTemplateOnce(): ContactExportTemplateEntity? =
        contactExportTemplateDao.getDefaultTemplateOnce()

    suspend fun seedDefaultContactExportTemplateIfEmpty(languageCode: String = "ar") {
        val preAll = contactExportTemplateDao.getAllTemplatesOnce()
        if (preAll.isNotEmpty() && preAll.count { it.isDefault } == 1) {
            return
        }
        database.withTransaction {
            val all = contactExportTemplateDao.getAllTemplatesOnce()
            val now = System.currentTimeMillis()
            if (all.isEmpty()) {
                val isEn = languageCode == "en"
                contactExportTemplateDao.insertTemplate(
                    ContactExportTemplateEntity(
                        name = if (isEn) "Default Contact Template" else "النموذج الافتراضي",
                        namePattern = "{tenant_name} - {unit_no}",
                        companyPattern = "{building_name} - {neighborhood}",
                        notesPattern = if (isEn) {
                            "Rent: {rent_amount}\nLease Start: {start_date_short}"
                        } else {
                            "الإيجار: {rent_amount}\nبداية العقد: {start_date_short}"
                        },
                        phonePattern = "{phone}",
                        isDefault = true,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            } else {
                ensureSingleDefaultContactExportTemplateLocked(all, now)
            }
        }
    }

    suspend fun saveContactExportTemplate(template: ContactExportTemplateEntity): Long {
        val cleanName = template.name.trim()
        require(cleanName.isNotEmpty()) { "Contact export template name cannot be blank" }
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val existingAll = contactExportTemplateDao.getAllTemplatesOnce()
            val existing = if (template.id != 0L) existingAll.find { it.id == template.id } else null
            val otherTemplates = existingAll.filter { it.id != template.id }

            // Enforce single default invariant:
            // - First template must be default.
            // - Setting this template as default clears all other defaults first.
            // - Updating the sole/current default with isDefault=false keeps it default so we never end up with 0 defaults.
            val effectiveDefault = when {
                existingAll.isEmpty() -> true
                otherTemplates.isEmpty() -> true
                template.isDefault -> true
                existing?.isDefault == true -> true
                else -> otherTemplates.none { it.isDefault }
            }

            if (effectiveDefault) {
                contactExportTemplateDao.clearAllDefaultFlags()
            }

            val savedId = if (existing == null || template.id == 0L) {
                contactExportTemplateDao.insertTemplate(
                    template.copy(
                        id = 0L,
                        name = cleanName,
                        isDefault = effectiveDefault,
                        createdAtMillis = if (template.createdAtMillis > 0L) template.createdAtMillis else now,
                        updatedAtMillis = now
                    )
                )
            } else {
                contactExportTemplateDao.updateTemplate(
                    template.copy(
                        name = cleanName,
                        isDefault = effectiveDefault,
                        createdAtMillis = existing.createdAtMillis,
                        updatedAtMillis = now
                    )
                )
                existing.id
            }

            ensureSingleDefaultContactExportTemplateLocked(contactExportTemplateDao.getAllTemplatesOnce(), now)
            savedId
        }
    }

    suspend fun setDefaultContactExportTemplate(templateId: Long): Boolean {
        return database.withTransaction {
            val target = contactExportTemplateDao.getTemplateById(templateId) ?: return@withTransaction false
            val now = System.currentTimeMillis()
            contactExportTemplateDao.clearAllDefaultFlags()
            contactExportTemplateDao.setDefaultById(target.id, now)
            true
        }
    }

    suspend fun duplicateContactExportTemplate(
        template: ContactExportTemplateEntity,
        languageCode: String = "ar"
    ): Long {
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val existingNames = contactExportTemplateDao.getAllTemplatesOnce().map { it.name }.toSet()
            val basePrefix = if (languageCode == "en") "Copy of " else "نسخة من "
            var candidateName = "$basePrefix${template.name}".trim()
            var suffix = 2
            while (candidateName in existingNames) {
                candidateName = "$basePrefix${template.name} ($suffix)"
                suffix++
            }
            contactExportTemplateDao.insertTemplate(
                template.copy(
                    id = 0L,
                    name = candidateName,
                    isDefault = false,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun deleteContactExportTemplate(templateId: Long): ContactExportTemplateDeleteResult {
        return database.withTransaction {
            val target = contactExportTemplateDao.getTemplateById(templateId)
                ?: return@withTransaction ContactExportTemplateDeleteResult.NotFound
            if (target.isDefault) {
                return@withTransaction ContactExportTemplateDeleteResult.CannotDeleteDefault
            }
            contactExportTemplateDao.deleteById(templateId)
            val remaining = contactExportTemplateDao.getAllTemplatesOnce()
            if (remaining.isNotEmpty()) {
                ensureSingleDefaultContactExportTemplateLocked(remaining, System.currentTimeMillis())
            }
            ContactExportTemplateDeleteResult.Deleted
        }
    }

    private suspend fun ensureSingleDefaultContactExportTemplateLocked(
        templates: List<ContactExportTemplateEntity>,
        now: Long
    ) {
        if (templates.isEmpty()) return
        val defaults = templates.filter { it.isDefault }
        when {
            defaults.isEmpty() -> {
                val chosen = templates.first()
                contactExportTemplateDao.setDefaultById(chosen.id, now)
            }
            defaults.size > 1 -> {
                val winner = defaults.first()
                contactExportTemplateDao.clearAllDefaultFlags()
                contactExportTemplateDao.setDefaultById(winner.id, now)
            }
        }
    }

    suspend fun updateCompanyInfo(
        officeName: String,
        ownerName: String,
        companyPhone: String,
        companyEmail: String,
        companyAddress: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String,
        crNumber: String,
        vatNumber: String,
        taxRatePercent: Double,
        receiptFooterNote: String
    ) = settingsDataStore.updateCompanyInfo(
        officeName = officeName,
        ownerName = ownerName,
        companyPhone = companyPhone,
        companyEmail = companyEmail,
        companyAddress = companyAddress,
        countryCode = countryCode,
        currencyCode = currencyCode,
        currencySymbol = currencySymbol,
        crNumber = crNumber,
        vatNumber = vatNumber,
        taxRatePercent = taxRatePercent,
        receiptFooterNote = receiptFooterNote
    )

    suspend fun updateAppPreferences(
        languageCode: String,
        dateFormatPattern: String,
        numberFormatMode: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String
    ) = settingsDataStore.updateAppPreferences(
        languageCode = languageCode,
        dateFormatPattern = dateFormatPattern,
        numberFormatMode = numberFormatMode,
        countryCode = countryCode,
        currencyCode = currencyCode,
        currencySymbol = currencySymbol
    )

    suspend fun updateLogoPath(path: String) = settingsDataStore.updateLogoPath(path)

    suspend fun verifyAndMigratePin(enteredPin: String, nowMillis: Long = System.currentTimeMillis()): PinVerifyOutcome =
        settingsDataStore.verifyAndMigratePin(enteredPin, nowMillis)

    suspend fun enablePin(newPin: String): PinChangeOutcome =
        settingsDataStore.enablePin(newPin)

    suspend fun changePin(currentPin: String, newPin: String, nowMillis: Long = System.currentTimeMillis()): PinChangeOutcome =
        settingsDataStore.changePin(currentPin, newPin, nowMillis)

    suspend fun disablePin(currentPin: String, nowMillis: Long = System.currentTimeMillis()): PinChangeOutcome =
        settingsDataStore.disablePin(currentPin, nowMillis)

    suspend fun updateTheme(themeKey: String) = settingsDataStore.updateTheme(themeKey)

    suspend fun updateThemeMode(themeMode: String) = settingsDataStore.updateThemeMode(themeMode)

    suspend fun updateUseDynamicColor(enabled: Boolean) = settingsDataStore.updateUseDynamicColor(enabled)

    suspend fun updateDashboardQuickShortcuts(shortcutKeys: List<String>) =
        settingsDataStore.updateDashboardQuickShortcuts(shortcutKeys)

    suspend fun updateLastBackupMillis(millis: Long) = settingsDataStore.updateLastBackupMillis(millis)

    suspend fun updateLeadRoutingSettings(leadRecipientPhone: String, leadGroupLink: String) =
        settingsDataStore.updateLeadRoutingSettings(leadRecipientPhone, leadGroupLink)

    suspend fun updateFontPreference(
        appFontKey: String,
        customFontPath: String? = null,
        customFontName: String? = null
    ) = settingsDataStore.updateFontPreference(appFontKey, customFontPath, customFontName)

    suspend fun updateFontScale(fontScale: Float) =
        settingsDataStore.updateFontScale(fontScale)

    suspend fun copyCustomFontFromUri(uri: Uri): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                var displayName = "خط مخصص"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val rawName = cursor.getString(idx).orEmpty()
                            if (rawName.isNotBlank()) {
                                displayName = rawName.substringBeforeLast('.')
                            }
                        }
                    }
                }
                val ext = resolver.getType(uri)?.let { mime ->
                    when {
                        mime.contains("otf", ignoreCase = true) -> "otf"
                        else -> "ttf"
                    }
                } ?: "ttf"
                val dir = File(context.filesDir, "custom_fonts").apply {
                    if (!exists()) mkdirs()
                    listFiles()?.forEach { it.delete() }
                }
                val destFile = File(dir, "custom_font_${System.currentTimeMillis()}.$ext")
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null

                // Validate font file can be parsed into a Typeface
                val parsed = Typeface.createFromFile(destFile)
                if (parsed == null || destFile.length() == 0L) {
                    destFile.delete()
                    return@withContext null
                }
                destFile.absolutePath to displayName
            } catch (_: Exception) {
                null
            }
        }

    suspend fun updateReceiptAndReportPreferences(
        receiptTemplateStyle: String,
        receiptShowLogo: Boolean,
        receiptShowTaxInfo: Boolean,
        receiptShowTenantPhone: Boolean,
        receiptShowUnitDetails: Boolean,
        receiptShowNotes: Boolean,
        reportShowSummaryCards: Boolean,
        reportShowExpensesSection: Boolean,
        reportShowContractsSection: Boolean
    ) = settingsDataStore.updateReceiptAndReportPreferences(
        receiptTemplateStyle = receiptTemplateStyle,
        receiptShowLogo = receiptShowLogo,
        receiptShowTaxInfo = receiptShowTaxInfo,
        receiptShowTenantPhone = receiptShowTenantPhone,
        receiptShowUnitDetails = receiptShowUnitDetails,
        receiptShowNotes = receiptShowNotes,
        reportShowSummaryCards = reportShowSummaryCards,
        reportShowExpensesSection = reportShowExpensesSection,
        reportShowContractsSection = reportShowContractsSection
    )

    suspend fun saveFullReceiptCustomization(settings: CompanySettings) =
        settingsDataStore.saveFullReceiptCustomization(settings)

    suspend fun restoreDefaultReceiptSettings() =
        settingsDataStore.restoreDefaultReceiptSettings()

    suspend fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        notifyRentDue: Boolean,
        notifyContractExpiry: Boolean,
        notifyTasks: Boolean,
        notifyMaintenance: Boolean,
        rentReminderDaysBefore: Int,
        contractReminderDaysBefore: Int,
        reminderHourOfDay: Int
    ) = settingsDataStore.updateNotificationPreferences(
        notificationsEnabled = notificationsEnabled,
        notifyRentDue = notifyRentDue,
        notifyContractExpiry = notifyContractExpiry,
        notifyTasks = notifyTasks,
        notifyMaintenance = notifyMaintenance,
        rentReminderDaysBefore = rentReminderDaysBefore,
        contractReminderDaysBefore = contractReminderDaysBefore,
        reminderHourOfDay = reminderHourOfDay
    )

    suspend fun markNotificationRead(id: Long) = notificationLogDao.markRead(id)

    suspend fun markNotificationReadByDedupKey(dedupKey: String) {
        if (dedupKey.isNotBlank()) {
            notificationLogDao.markReadByDedupKey(dedupKey)
        }
    }

    suspend fun markAllNotificationsRead() = notificationLogDao.markAllRead()

    suspend fun dismissNotificationLog(id: Long) = notificationLogDao.dismissLog(id)

    // --- User Accounts ---
    suspend fun saveUserAccount(user: UserAccountEntity, makeCurrent: Boolean): Long {
        val savedId = database.withTransaction {
            if (makeCurrent) {
                userAccountDao.clearCurrentFlags()
            }
            val entity = user.copy(isCurrent = makeCurrent || user.isCurrent)
            if (entity.id == 0L) {
                userAccountDao.insertUser(entity)
            } else {
                userAccountDao.updateUser(entity)
                entity.id
            }
        }
        if (makeCurrent) {
            settingsDataStore.updateOwnerName(user.fullName)
        }
        return savedId
    }

    suspend fun switchActiveUser(user: UserAccountEntity) {
        database.withTransaction {
            userAccountDao.clearCurrentFlags()
            userAccountDao.setCurrentUser(user.id)
        }
        settingsDataStore.updateOwnerName(user.fullName)
    }

    suspend fun deleteUserAccount(user: UserAccountEntity) {
        userAccountDao.deleteUser(user)
    }

    suspend fun restoreBackupSnapshot(
        snapshot: BackupSnapshot,
        applySettingsToDataStore: Boolean = true,
        onProgress: ((fraction: Float, processedCount: Int, totalCount: Int, stageAr: String, stageEn: String) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val totalRecords = (
            snapshot.properties.size +
                snapshot.units.size +
                snapshot.tenants.size +
                snapshot.customSchedules.size +
                snapshot.payments.size +
                snapshot.expenses.size +
                snapshot.marketingOffers.size +
                snapshot.marketingLeads.size +
                snapshot.tasks.size +
                snapshot.communicationTemplates.size +
                snapshot.contactExportTemplates.size +
                snapshot.userAccounts.size +
                snapshot.leaseGroups.size +
                snapshot.leaseGroupUnits.size +
                snapshot.personUnitRoles.size +
                snapshot.importedAttachments.size +
                snapshot.importBatches.size +
                snapshot.importItemLogs.size +
                snapshot.formDrafts.size +
                snapshot.legalActions.size +
                snapshot.legalActionEvents.size +
                snapshot.paymentSchedules.size +
                snapshot.scheduledInstallments.size +
                snapshot.paymentCollectionTransactions.size +
                snapshot.contractScheduleAuditLogs.size
            ).coerceAtLeast(1)

        var restoredRecords = 0
        var maxFraction = 0f
        fun emitDbProgress(fraction: Float, stageAr: String, stageEn: String) {
            if (onProgress == null) return
            val clamped = fraction.coerceIn(maxFraction, 1f)
            maxFraction = clamped
            onProgress(clamped, restoredRecords.coerceAtMost(totalRecords), totalRecords, stageAr, stageEn)
        }

        fun advanceRecords(count: Int, stageAr: String, stageEn: String) {
            if (count <= 0) return
            restoredRecords = (restoredRecords + count).coerceAtMost(totalRecords)
            val ratio = (restoredRecords.toFloat() / totalRecords.toFloat()).coerceIn(0f, 1f)
            emitDbProgress(0.06f + ratio * 0.84f, stageAr, stageEn)
        }

        emitDbProgress(
            fraction = 0.02f,
            stageAr = "جاري تجهيز قاعدة البيانات للاستعادة...",
            stageEn = "Preparing local database for restore..."
        )

        database.withTransaction {
            Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)

            // Delete v14 tables FIRST in strict child-to-parent order (payment_collection_transactions has RESTRICT FK)
            contractScheduleAuditDao.deleteAll()
            paymentCollectionDao.deleteAll()
            scheduledInstallmentDao.deleteAll()
            paymentScheduleDao.deleteAll()

            importBatchDao.deleteAllLogs()
            importBatchDao.deleteAllBatches()
            importedAttachmentDao.deleteAll()
            database.managedFileDao().deleteAll()
            leaseGroupDao.deleteAllCrossRefs()
            personUnitRoleDao.deleteAll()
            leaseGroupDao.deleteAllLeaseGroups()
            legalActionEventDao.deleteAll()
            legalActionDao.deleteAll()
            formDraftDao.deleteAll()
            notificationLogDao.deleteAll()
            userAccountDao.deleteAll()
            communicationTemplateDao.deleteAll()
            contactExportTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()

            emitDbProgress(
                fraction = 0.06f,
                stageAr = "جاري استعادة العقارات والوحدات والمستأجرين...",
                stageEn = "Restoring properties, units & tenants..."
            )

            val chunkSize = 40
            snapshot.properties.forEachIndexed { idx, prop ->
                propertyDao.insertProperty(prop)
                if ((idx + 1) % 20 == 0 || idx == snapshot.properties.lastIndex) {
                    val doneInBatch = (idx % 20) + 1
                    advanceRecords(doneInBatch, "جاري استعادة العقارات والوحدات...", "Restoring properties & units...")
                }
            }
            snapshot.units.chunked(chunkSize).forEach { chunk ->
                unitDao.insertUnits(chunk)
                advanceRecords(chunk.size, "جاري استعادة العقارات والوحدات...", "Restoring properties & units...")
            }
            snapshot.tenants.forEachIndexed { idx, tenant ->
                tenantDao.insertTenant(tenant)
                if ((idx + 1) % 20 == 0 || idx == snapshot.tenants.lastIndex) {
                    val doneInBatch = (idx % 20) + 1
                    advanceRecords(doneInBatch, "جاري استعادة بيانات المستأجرين...", "Restoring tenant records...")
                }
            }
            if (snapshot.customSchedules.isNotEmpty()) {
                snapshot.customSchedules.chunked(chunkSize).forEach { chunk ->
                    customScheduleDao.insertAll(chunk)
                    advanceRecords(chunk.size, "جاري استعادة الجداول المخصصة...", "Restoring custom schedules...")
                }
            }
            if (snapshot.payments.isNotEmpty()) {
                snapshot.payments.chunked(chunkSize).forEach { chunk ->
                    paymentDao.insertPayments(chunk)
                    advanceRecords(chunk.size, "جاري استعادة السندات والدفعات...", "Restoring receipts & payments...")
                }
            }
            if (snapshot.expenses.isNotEmpty()) {
                snapshot.expenses.chunked(chunkSize).forEach { chunk ->
                    expenseDao.insertExpenses(chunk)
                    advanceRecords(chunk.size, "جاري استعادة المصروفات...", "Restoring expenses...")
                }
            }
            if (snapshot.marketingOffers.isNotEmpty()) {
                snapshot.marketingOffers.chunked(chunkSize).forEach { chunk ->
                    marketingOfferDao.insertOffers(chunk)
                    advanceRecords(chunk.size, "جاري استعادة العروض والمهام...", "Restoring offers & tasks...")
                }
            }
            if (snapshot.marketingLeads.isNotEmpty()) {
                snapshot.marketingLeads.chunked(chunkSize).forEach { chunk ->
                    marketingLeadDao.insertLeads(chunk)
                    advanceRecords(chunk.size, "جاري استعادة العروض والمهام...", "Restoring offers & tasks...")
                }
            }
            if (snapshot.tasks.isNotEmpty()) {
                snapshot.tasks.chunked(chunkSize).forEach { chunk ->
                    taskEventDao.insertTasks(chunk)
                    advanceRecords(chunk.size, "جاري استعادة العروض والمهام...", "Restoring offers & tasks...")
                }
            }
            if (snapshot.communicationTemplates.isNotEmpty()) {
                communicationTemplateDao.insertTemplates(snapshot.communicationTemplates)
                advanceRecords(snapshot.communicationTemplates.size, "جاري استعادة القوالب والإعدادات...", "Restoring templates & accounts...")
            }
            if (snapshot.contactExportTemplates.isNotEmpty()) {
                contactExportTemplateDao.insertTemplates(snapshot.contactExportTemplates)
                ensureSingleDefaultContactExportTemplateLocked(
                    contactExportTemplateDao.getAllTemplatesOnce(),
                    System.currentTimeMillis()
                )
                advanceRecords(snapshot.contactExportTemplates.size, "جاري استعادة القوالب والإعدادات...", "Restoring templates & accounts...")
            }
            if (snapshot.userAccounts.isNotEmpty()) {
                userAccountDao.insertUsers(snapshot.userAccounts)
                advanceRecords(snapshot.userAccounts.size, "جاري استعادة القوالب والإعدادات...", "Restoring templates & accounts...")
            }
            if (snapshot.leaseGroups.isNotEmpty()) {
                leaseGroupDao.insertLeaseGroups(snapshot.leaseGroups)
                advanceRecords(snapshot.leaseGroups.size, "جاري استعادة مجموعات العقود والمرفقات...", "Restoring lease groups & attachments...")
            }
            if (snapshot.leaseGroupUnits.isNotEmpty()) {
                leaseGroupDao.insertCrossRefs(snapshot.leaseGroupUnits)
                advanceRecords(snapshot.leaseGroupUnits.size, "جاري استعادة مجموعات العقود والمرفقات...", "Restoring lease groups & attachments...")
            }
            if (snapshot.personUnitRoles.isNotEmpty()) {
                personUnitRoleDao.insertRoles(snapshot.personUnitRoles)
                advanceRecords(snapshot.personUnitRoles.size, "جاري استعادة مجموعات العقود والمرفقات...", "Restoring lease groups & attachments...")
            }
            if (snapshot.importedAttachments.isNotEmpty()) {
                importedAttachmentDao.insertAttachments(snapshot.importedAttachments)
                advanceRecords(snapshot.importedAttachments.size, "جاري استعادة مجموعات العقود والمرفقات...", "Restoring lease groups & attachments...")
            }
            if (snapshot.importBatches.isNotEmpty()) {
                importBatchDao.insertBatches(snapshot.importBatches)
                advanceRecords(snapshot.importBatches.size, "جاري استعادة سجلات الاستيراد...", "Restoring import logs...")
            }
            if (snapshot.importItemLogs.isNotEmpty()) {
                snapshot.importItemLogs.chunked(chunkSize).forEach { chunk ->
                    importBatchDao.insertItemLogs(chunk)
                    advanceRecords(chunk.size, "جاري استعادة سجلات الاستيراد...", "Restoring import logs...")
                }
            }
            if (snapshot.formDrafts.isNotEmpty()) {
                formDraftDao.insertDrafts(snapshot.formDrafts)
                advanceRecords(snapshot.formDrafts.size, "جاري استعادة المسودات...", "Restoring saved drafts...")
            }

            if (snapshot.legalActions.isNotEmpty()) {
                val validTenantIds = tenantDao.getAllTenantsOnce().mapTo(mutableSetOf()) { it.id }
                val legalActionIdMap = linkedMapOf<Long, Long>()
                for (la in snapshot.legalActions) {
                    if (la.tenantId !in validTenantIds) continue
                    val insertedId = legalActionDao.insertLegalAction(la)
                    val finalId = if (la.id > 0L) la.id else insertedId
                    legalActionIdMap[la.id] = finalId
                }
                advanceRecords(snapshot.legalActions.size, "جاري استعادة الإجراءات القانونية...", "Restoring legal actions...")
                if (snapshot.legalActionEvents.isNotEmpty()) {
                    val validEvents = snapshot.legalActionEvents.mapNotNull { ev ->
                        val resolvedActionId = legalActionIdMap[ev.legalActionId] ?: return@mapNotNull null
                        if (ev.tenantId !in validTenantIds) return@mapNotNull null
                        ev.copy(legalActionId = resolvedActionId)
                    }
                    if (validEvents.isNotEmpty()) {
                        legalActionEventDao.insertEvents(validEvents)
                    }
                    advanceRecords(snapshot.legalActionEvents.size, "جاري استعادة الإجراءات القانونية...", "Restoring legal actions...")
                }
            }

            val isLegacyBackup = snapshot.sourceSchemaVersion < BackupManager.CURRENT_SCHEMA_VERSION ||
                (
                    !snapshot.hasV8SchedulePayload &&
                        snapshot.paymentSchedules.isEmpty() &&
                        snapshot.scheduledInstallments.isEmpty() &&
                        snapshot.paymentCollectionTransactions.isEmpty() &&
                        (snapshot.tenants.isNotEmpty() || snapshot.payments.isNotEmpty() || snapshot.customSchedules.isNotEmpty())
                )

            if (isLegacyBackup) {
                emitDbProgress(
                    fraction = 0.85f,
                    stageAr = "جاري مصالحة جداول الأقساط للنسخة القديمة...",
                    stageEn = "Reconciling legacy installment schedules..."
                )
                val dbProperties = propertyDao.getAllPropertiesOnce()
                val dbUnits = unitDao.getAllUnitsOnce()
                val dbTenants = tenantDao.getAllTenantsOnce()
                val dbPayments = paymentDao.getAllPaymentsOnce()
                val dbCustom = customScheduleDao.getAllSchedulesOnce()
                val dbRoles = personUnitRoleDao.getAllRolesOnce()

                val plan = LegacyScheduleReconciler.buildReconciliationPlan(
                    properties = dbProperties,
                    units = dbUnits,
                    tenants = dbTenants,
                    payments = dbPayments,
                    customSchedules = dbCustom,
                    personUnitRoles = dbRoles,
                    today = RiyadhDate.today()
                )
                if (!plan.canMigrateSafely) {
                    val err = plan.issues.firstOrNull()?.messageEn ?: "Legacy backup failed reconciliation safety check."
                    throw IllegalStateException("Legacy backup v${snapshot.sourceSchemaVersion} restore aborted: $err")
                }

                persistReconciliationPlanLocked(
                    plan = plan,
                    actionType = "RESTORE_LEGACY_V${snapshot.sourceSchemaVersion}",
                    reason = "استعادة نسخة احتياطية قديمة (الإصدار ${snapshot.sourceSchemaVersion}) ومصالحة جدول الأقساط والتحصيلات ذرياً",
                    invokeFailureHook = true
                )
            } else {
                val scheduleIdByKey = linkedMapOf<String, Long>()
                val scheduleIdByOldId = linkedMapOf<Long, Long>()
                snapshot.paymentSchedules.forEachIndexed { idx, sch ->
                    val rowId = paymentScheduleDao.insertSchedule(sch)
                    val finalId = if (sch.id > 0L) sch.id else rowId
                    scheduleIdByKey[sch.scheduleKey] = finalId
                    if (sch.id > 0L) scheduleIdByOldId[sch.id] = finalId
                    if ((idx + 1) % 25 == 0 || idx == snapshot.paymentSchedules.lastIndex) {
                        advanceRecords((idx % 25) + 1, "جاري استعادة جداول الأقساط...", "Restoring payment schedules...")
                    }
                }

                val installmentIdByKey = linkedMapOf<String, Long>()
                val installmentIdByOldId = linkedMapOf<Long, Long>()
                snapshot.scheduledInstallments.forEachIndexed { idx, inst ->
                    val resolvedScheduleId = scheduleIdByKey[inst.scheduleKey] ?: inst.scheduleId
                    val insertedId = scheduledInstallmentDao.insertInstallment(
                        inst.copy(scheduleId = resolvedScheduleId)
                    )
                    val finalId = if (inst.id > 0L) inst.id else insertedId
                    installmentIdByKey[inst.installmentKey] = finalId
                    if (inst.id > 0L) installmentIdByOldId[inst.id] = finalId
                    if ((idx + 1) % 25 == 0 || idx == snapshot.scheduledInstallments.lastIndex) {
                        advanceRecords((idx % 25) + 1, "جاري استعادة الأقساط المجدولة...", "Restoring scheduled installments...")
                    }
                }

                for (p in snapshot.payments) {
                    val remappedScheduleId = p.scheduleId?.let { scheduleIdByOldId[it] ?: it }
                    val remappedInstallmentId = p.installmentId?.let { installmentIdByOldId[it] ?: it }
                    if (remappedScheduleId != p.scheduleId || remappedInstallmentId != p.installmentId) {
                        paymentDao.updatePayment(
                            p.copy(
                                scheduleId = remappedScheduleId,
                                installmentId = remappedInstallmentId
                            )
                        )
                    }
                }

                midRestoreFailureHook?.invoke()

                snapshot.paymentCollectionTransactions.forEachIndexed { idx, tx ->
                    val isAllocated = tx.allocationStatus == CollectionAllocationStatus.ALLOCATED.name
                    val resolvedInstId = if (isAllocated) {
                        tx.installmentKey?.let { installmentIdByKey[it] }
                            ?: tx.installmentId?.let { installmentIdByOldId[it] ?: it }
                            ?: throw IllegalStateException("v8 restore: ALLOCATED tx '${tx.transactionKey}' missing target installment.")
                    } else null
                    val resolvedInstKey = if (resolvedInstId != null) tx.installmentKey else null
                    paymentCollectionDao.insertCollection(
                        tx.copy(
                            installmentId = resolvedInstId,
                            installmentKey = resolvedInstKey
                        )
                    )
                    if ((idx + 1) % 25 == 0 || idx == snapshot.paymentCollectionTransactions.lastIndex) {
                        advanceRecords((idx % 25) + 1, "جاري استعادة عمليات التحصيل...", "Restoring collection transactions...")
                    }
                }

                snapshot.contractScheduleAuditLogs.forEachIndexed { idx, log ->
                    val resolvedScheduleId = scheduleIdByKey[log.scheduleKey] ?: log.scheduleId
                    contractScheduleAuditDao.insertAuditLog(
                        log.copy(scheduleId = resolvedScheduleId)
                    )
                    if ((idx + 1) % 25 == 0 || idx == snapshot.contractScheduleAuditLogs.lastIndex) {
                        advanceRecords((idx % 25) + 1, "جاري استعادة سجل التدقيق...", "Restoring schedule audit logs...")
                    }
                }
            }

            emitDbProgress(
                fraction = 0.93f,
                stageAr = "جاري التحقق النهائي من سلامة قاعدة البيانات...",
                stageEn = "Verifying final database integrity..."
            )
            verifyDatabaseIntegrityLocked()
        }
        if (applySettingsToDataStore) {
            settingsDataStore.restoreFromBackupAtomically(
                settings = snapshot.settings,
                lastBackupMillis = System.currentTimeMillis()
            )
        }
        restoredRecords = totalRecords
        emitDbProgress(
            fraction = 1.0f,
            stageAr = "تمت استعادة قاعدة البيانات والتحقق من سلامتها",
            stageEn = "Database restored and verified"
        )
    }

    private suspend fun persistReconciliationPlanLocked(
        plan: LegacyReconciliationPlan,
        actionType: String,
        reason: String,
        invokeFailureHook: Boolean
    ) {
        val scheduleIdByKey = linkedMapOf<String, Long>()
        for (sch in plan.schedules) {
            val rowId = paymentScheduleDao.insertSchedule(sch.toEntity())
            scheduleIdByKey[sch.scheduleKey] = rowId
        }
        val installmentIdByKey = linkedMapOf<String, Long>()
        val now = System.currentTimeMillis()
        for (inst in plan.installments) {
            val resolvedScheduleId = scheduleIdByKey[inst.scheduleKey]
            val rowId = scheduledInstallmentDao.insertInstallment(
                inst.toEntity(resolvedScheduleId = resolvedScheduleId, updatedAtMillis = now)
            )
            installmentIdByKey[inst.installmentKey] = rowId
        }
        if (invokeFailureHook) {
            midRestoreFailureHook?.invoke()
        }
        for (tx in plan.transactions) {
            val isAllocated = tx.allocationStatus == CollectionAllocationStatus.ALLOCATED
            val resolvedInstId = if (isAllocated) {
                tx.installmentKey?.let { installmentIdByKey[it] }
                    ?: throw IllegalStateException("Allocated transaction '${tx.transactionKey}' missing installment '${tx.installmentKey}'")
            } else null
            paymentCollectionDao.insertCollection(
                tx.toEntity(
                    resolvedInstallmentId = resolvedInstId,
                    resolvedInstallmentKey = if (resolvedInstId != null) tx.installmentKey else null
                )
            )
        }
        val summary = plan.balanceSummary
        contractScheduleAuditDao.insertAuditLog(
            ContractScheduleAuditLogEntity(
                auditKey = "AUDIT:$actionType:$now",
                tenantId = null,
                scheduleId = null,
                scheduleKey = "SYSTEM_$actionType",
                actionType = actionType,
                reason = reason,
                previousValuesSummary = "payments=${summary.legacyPaymentsCount},custom=${summary.legacyCustomItemsCount},preCollectedH=${summary.prePaymentsCollectedHalalas}",
                newValuesSummary = "schedules=${plan.schedules.size},installments=${plan.installments.size},txs=${plan.transactions.size},actualCollectedH=${summary.totalActualCollectedHalalas}",
                recalculatedInstallmentsCount = plan.installments.size,
                preservedPaidCount = plan.installments.count { it.status == InstallmentStatus.PAID },
                preservedPartialCount = summary.partialSingleRowCount,
                cancelledInstallmentsCount = 0,
                createdAtMillis = now
            )
        )
        val sqlCollectedSum = database.openHelper.writableDatabase.query(
            "SELECT COALESCE(SUM(amountHalalas), 0) FROM `payment_collection_transactions`"
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
        if (sqlCollectedSum != summary.prePaymentsCollectedHalalas) {
            throw IllegalStateException(
                "Collected balance mismatch during $actionType: expected=${summary.prePaymentsCollectedHalalas}, actual=$sqlCollectedSum"
            )
        }
    }

    private fun verifyDatabaseIntegrityLocked() {
        val db = database.openHelper.writableDatabase
        db.query("PRAGMA foreign_key_check").use { c ->
            if (c.moveToFirst()) {
                val tbl = c.getString(0)
                val rowId = c.getLong(1)
                val parent = c.getString(2)
                throw IllegalStateException("Foreign key violation on $tbl(rowid=$rowId -> $parent)")
            }
        }
    }

    suspend fun completeOnboarding(
        ownerName: String,
        officeName: String,
        pinEnabled: Boolean,
        pinCode: String
    ): Boolean {
        val persisted = settingsDataStore.completeOnboarding(ownerName, officeName, pinEnabled, pinCode)
        if (!persisted) {
            return false
        }
        if (ownerName.isNotBlank()) {
            database.withTransaction {
                userAccountDao.clearCurrentFlags()
                userAccountDao.insertUser(
                    UserAccountEntity(
                        fullName = ownerName.trim(),
                        phone = "",
                        role = UserRole.OWNER.name,
                        pinCode = "",
                        isCurrent = true
                    )
                )
            }
        }
        return true
    }

    private val fileSeq = AtomicInteger(0)

    private fun queryDisplayName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx).orEmpty() else ""
                } else ""
            }.orEmpty().ifBlank {
                uri.lastPathSegment?.substringAfterLast('/').orEmpty()
            }.ifBlank { "ملف مرفق" }
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "ملف مرفق" }
        }
    }

    private fun resolveExtensionAndMime(uri: Uri, prefix: String, displayName: String): Pair<String, String> {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri).orEmpty().lowercase()
        val nameExt = displayName.substringAfterLast('.', "").lowercase()
            .takeIf { it.isNotBlank() && it.length <= 6 && it.all { ch -> ch.isLetterOrDigit() } }

        val effectiveMime = when {
            rawMime.isNotBlank() && rawMime != "application/octet-stream" -> rawMime
            nameExt != null -> {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(nameExt)
                    ?: OfferMediaHelper.inferMediaMimeType("file.$nameExt")
            }
            prefix.contains("vid", ignoreCase = true) -> "video/mp4"
            else -> "application/octet-stream"
        }

        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(effectiveMime)
            ?: nameExt
            ?: when {
                effectiveMime.contains("pdf") -> "pdf"
                effectiveMime.startsWith("video/") || prefix.contains("vid", ignoreCase = true) -> "mp4"
                else -> "jpg"
            }
        return ext to effectiveMime
    }

    enum class TenantDocumentField {
        EXTRA,
        ID,
        CONTRACT,
        COMMERCIAL_REG
    }

    suspend fun copyUriToInternalFile(uri: Uri, prefix: String): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            val prefs = runCatching { settingsDataStore.settingsFlow.first() }.getOrNull()
            val autoOptimize = prefs?.autoOptimizeMediaOnImport ?: true
            val encryptLocal = prefs?.compressBeforeEncryptLocal ?: false
            val result = FileOptimizationEngine.ingestUri(
                context = context,
                db = database,
                uri = uri,
                prefix = prefix,
                subDirName = "documents",
                autoOptimize = autoOptimize,
                compressBeforeEncrypt = encryptLocal
            ) ?: return@withContext null
            result.filePath to result.mimeType
        }

    suspend fun copyDocumentUrisOrdered(
        uris: List<Uri>,
        prefix: String
    ): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyList()
        val prefs = runCatching { settingsDataStore.settingsFlow.first() }.getOrNull()
        val autoOptimize = prefs?.autoOptimizeMediaOnImport ?: true
        val encryptLocal = prefs?.compressBeforeEncryptLocal ?: false
        val copied = mutableListOf<Pair<String, String>>()
        val seenPaths = linkedSetOf<String>()
        for (uri in uris) {
            val ingested = FileOptimizationEngine.ingestUri(
                context = context,
                db = database,
                uri = uri,
                prefix = prefix,
                subDirName = "documents",
                autoOptimize = autoOptimize,
                compressBeforeEncrypt = encryptLocal
            )
            if (ingested != null && ingested.filePath.isNotBlank() && seenPaths.add(ingested.filePath)) {
                copied.add(ingested.filePath to ingested.mimeType)
            }
        }
        copied
    }

    suspend fun appendTenantDocuments(
        tenantId: Long,
        field: TenantDocumentField,
        uris: List<Uri>
    ): List<Pair<String, String>> {
        if (uris.isEmpty()) return emptyList()
        val prefix = when (field) {
            TenantDocumentField.EXTRA -> "tenant_doc"
            TenantDocumentField.ID -> "tenant_id"
            TenantDocumentField.CONTRACT -> "tenant_contract"
            TenantDocumentField.COMMERCIAL_REG -> "tenant_commercial_reg"
        }
        val copied = copyDocumentUrisOrdered(uris, prefix)
        if (copied.isEmpty()) return emptyList()
        return database.withTransaction {
            val freshTenant = tenantDao.getTenantById(tenantId) ?: return@withTransaction emptyList()
            val updated = when (field) {
                TenantDocumentField.EXTRA -> {
                    val merged = (freshTenant.extraDocuments + copied)
                        .distinctBy { it.first }
                    freshTenant.copy(
                        extraDocumentsJoined = DelimitedPathCodec.encodePathMimePairs(merged),
                        isManuallyEdited = freshTenant.isManuallyEdited || freshTenant.sourceSystem == "MICROSOFT_TODO"
                    )
                }
                TenantDocumentField.ID -> {
                    val merged = (freshTenant.allIdDocumentPaths + copied.map { it.first })
                        .distinct()
                    freshTenant.copy(
                        idDocumentPath = merged.firstOrNull().orEmpty(),
                        idDocumentPathsJoined = DelimitedPathCodec.encodePaths(merged),
                        isManuallyEdited = freshTenant.isManuallyEdited || freshTenant.sourceSystem == "MICROSOFT_TODO"
                    )
                }
                TenantDocumentField.CONTRACT -> {
                    val merged = (freshTenant.allContractDocuments + copied)
                        .distinctBy { it.first }
                    freshTenant.copy(
                        contractDocumentPath = merged.firstOrNull()?.first.orEmpty(),
                        contractDocumentMime = merged.firstOrNull()?.second.orEmpty(),
                        contractDocumentPathsJoined = DelimitedPathCodec.encodePathMimePairs(merged),
                        isManuallyEdited = freshTenant.isManuallyEdited || freshTenant.sourceSystem == "MICROSOFT_TODO"
                    )
                }
                TenantDocumentField.COMMERCIAL_REG -> {
                    val merged = (freshTenant.commercialRegistrationDocuments + copied)
                        .distinctBy { it.first }
                    freshTenant.copy(
                        commercialRegistrationPathsJoined = DelimitedPathCodec.encodePathMimePairs(merged),
                        isManuallyEdited = freshTenant.isManuallyEdited || freshTenant.sourceSystem == "MICROSOFT_TODO"
                    )
                }
            }
            tenantDao.updateTenant(updated)
            copied
        }
    }

    suspend fun copyOrderedMediaUris(
        uris: List<Uri>,
        defaultPrefix: String,
        languageCode: String = "ar"
    ): MediaBatchCopyResult =
        withContext(Dispatchers.IO) {
            val isEn = languageCode == "en"
            val copied = mutableListOf<CopiedMediaItem>()
            val failed = mutableListOf<FailedMediaPick>()
            val resolver = context.contentResolver
            val prefs = runCatching { settingsDataStore.settingsFlow.first() }.getOrNull()
            val autoOptimize = prefs?.autoOptimizeMediaOnImport ?: true
            val encryptLocal = prefs?.compressBeforeEncryptLocal ?: false

            for (uri in uris) {
                val displayName = queryDisplayName(uri)
                try {
                    val rawMime = resolver.getType(uri).orEmpty().lowercase()
                    val (ext, effectiveMime) = resolveExtensionAndMime(uri, defaultPrefix, displayName)
                    val isVideo = effectiveMime.startsWith("video/") ||
                        OfferMediaHelper.isVideoPath("file.$ext") ||
                        (rawMime.isBlank() && defaultPrefix.contains("vid", ignoreCase = true))
                    val isImage = effectiveMime.startsWith("image/") ||
                        ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")

                    if (!isVideo && !isImage) {
                        failed.add(
                            FailedMediaPick(
                                displayName = displayName,
                                reason = if (isEn) {
                                    "File \"$displayName\" type is not supported as an image or video ($effectiveMime)"
                                } else {
                                    "نوع الملف «$displayName» غير مدعوم كصورة أو فيديو ($effectiveMime)"
                                }
                            )
                        )
                        continue
                    }

                    val itemPrefix = if (isVideo) "offer_vid" else "offer_img"
                    val ingested = FileOptimizationEngine.ingestUri(
                        context = context,
                        db = database,
                        uri = uri,
                        prefix = itemPrefix,
                        subDirName = "documents",
                        autoOptimize = autoOptimize,
                        compressBeforeEncrypt = encryptLocal
                    )

                    if (ingested == null) {
                        failed.add(
                            FailedMediaPick(
                                displayName = displayName,
                                reason = if (isEn) {
                                    "File \"$displayName\" is empty or unreadable"
                                } else {
                                    "الملف «$displayName» فارغ أو تعذر قراءته"
                                }
                            )
                        )
                        continue
                    }

                    copied.add(
                        CopiedMediaItem(
                            filePath = ingested.filePath,
                            mimeType = ingested.mimeType,
                            displayName = displayName,
                            isVideo = isVideo
                        )
                    )
                } catch (e: SecurityException) {
                    failed.add(
                        FailedMediaPick(
                            displayName = displayName,
                            reason = if (isEn) {
                                "Permission denied to access \"$displayName\""
                            } else {
                                "لا توجد صلاحية للوصول إلى الملف «$displayName»"
                            }
                        )
                    )
                } catch (e: Exception) {
                    failed.add(
                        FailedMediaPick(
                            displayName = displayName,
                            reason = if (isEn) {
                                "Failed to attach \"$displayName\": ${e.localizedMessage ?: "Unexpected error"}"
                            } else {
                                "فشل إرفاق «$displayName»: ${e.localizedMessage ?: "خطأ غير متوقع"}"
                            }
                        )
                    )
                }
            }
            MediaBatchCopyResult(copiedItems = copied, failedItems = failed)
        }

    suspend fun getStorageOptimizationStats(includeOrphanScan: Boolean = true): StorageOptimizationStats {
        val settings = runCatching { settingsDataStore.settingsFlow.first() }.getOrElse { CompanySettings() }
        return FileOptimizationEngine.computeStorageDashboardStats(context, database, settings, includeOrphanScan)
    }

    suspend fun optimizeExistingFiles(): BatchOptimizationReport {
        val settings = runCatching { settingsDataStore.settingsFlow.first() }.getOrElse { CompanySettings() }
        return FileOptimizationEngine.optimizeExistingManagedFiles(context, database, settings)
    }

    suspend fun scanOrphanFiles(): List<OrphanFileCandidate> {
        val settings = runCatching { settingsDataStore.settingsFlow.first() }.getOrElse { CompanySettings() }
        return FileOptimizationEngine.scanOrphanFiles(context, database, settings)
    }

    suspend fun cleanOrphanFiles(paths: List<String>): Int {
        val settings = runCatching { settingsDataStore.settingsFlow.first() }.getOrElse { CompanySettings() }
        return FileOptimizationEngine.cleanOrphanFiles(context, database, settings, paths)
    }

    suspend fun clearNonCriticalCaches(): Long = FileOptimizationEngine.clearNonCriticalCaches(context)

    suspend fun safeDeleteFileIfUnreferenced(path: String): Boolean {
        val settings = runCatching { settingsDataStore.settingsFlow.first() }.getOrElse { CompanySettings() }
        return FileOptimizationEngine.safeDeleteFileIfUnreferenced(context, database, settings, path)
    }

    suspend fun updateStorageOptimizationPrefs(
        autoOptimizeMediaOnImport: Boolean,
        compressBeforeEncryptLocal: Boolean
    ) {
        settingsDataStore.updateStorageOptimizationPrefs(autoOptimizeMediaOnImport, compressBeforeEncryptLocal)
    }

    suspend fun clearAllData() {
        database.withTransaction {
            contractScheduleAuditDao.deleteAll()
            paymentCollectionDao.deleteAll()
            scheduledInstallmentDao.deleteAll()
            paymentScheduleDao.deleteAll()
            importBatchDao.deleteAllLogs()
            importBatchDao.deleteAllBatches()
            importedAttachmentDao.deleteAll()
            leaseGroupDao.deleteAllCrossRefs()
            personUnitRoleDao.deleteAll()
            leaseGroupDao.deleteAllLeaseGroups()
            legalActionEventDao.deleteAll()
            legalActionDao.deleteAll()
            formDraftDao.deleteAll()
            notificationLogDao.deleteAll()
            communicationTemplateDao.deleteAll()
            contactExportTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()
            database.managedFileDao().deleteAll()
        }
        withContext(Dispatchers.IO) {
            LocalFileCryptoEngine.clearDecryptedViewCache(context)
        }
    }

    suspend fun wipeAllDataAndAccounts() {
        database.withTransaction {
            contractScheduleAuditDao.deleteAll()
            paymentCollectionDao.deleteAll()
            scheduledInstallmentDao.deleteAll()
            paymentScheduleDao.deleteAll()
            importBatchDao.deleteAllLogs()
            importBatchDao.deleteAllBatches()
            importedAttachmentDao.deleteAll()
            leaseGroupDao.deleteAllCrossRefs()
            personUnitRoleDao.deleteAll()
            leaseGroupDao.deleteAllLeaseGroups()
            legalActionEventDao.deleteAll()
            legalActionDao.deleteAll()
            formDraftDao.deleteAll()
            notificationLogDao.deleteAll()
            userAccountDao.deleteAll()
            communicationTemplateDao.deleteAll()
            contactExportTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()
            database.managedFileDao().deleteAll()
        }
        withContext(Dispatchers.IO) {
            File(context.filesDir, "documents").deleteRecursively()
            File(context.filesDir, "smart_form_attachments").deleteRecursively()
            File(context.filesDir, "ms_todo_attachments").deleteRecursively()
            File(context.filesDir, "restored_backup_files").deleteRecursively()
            File(context.filesDir, "thumbnails").deleteRecursively()
            File(context.filesDir, "media_thumbnails").deleteRecursively()
            File(context.cacheDir, "media_thumbnails").deleteRecursively()
            File(context.filesDir, "custom_fonts").deleteRecursively()
            File(context.cacheDir, "reports").deleteRecursively()
            File(context.cacheDir, "backups").deleteRecursively()
            File(context.cacheDir, "image_cache").deleteRecursively()
            File(context.cacheDir, "ingest_stage").deleteRecursively()
            File(context.cacheDir, "opt_stage").deleteRecursively()
            File(context.cacheDir, "thumb_stage").deleteRecursively()
            File(context.cacheDir, "restore_staging").deleteRecursively()
            File(context.cacheDir, "inapp_restore_staging").deleteRecursively()
            File(context.cacheDir, "recovery_restore_staging").deleteRecursively()
            File(context.cacheDir, "backup_export_staging").deleteRecursively()
            LocalFileCryptoEngine.clearDecryptedViewCache(context)
        }
        settingsDataStore.clearAllSettings()
    }

    suspend fun seedDemoPortfolio() {
        database.withTransaction {
            contractScheduleAuditDao.deleteAll()
            paymentCollectionDao.deleteAll()
            scheduledInstallmentDao.deleteAll()
            paymentScheduleDao.deleteAll()
            importBatchDao.deleteAllLogs()
            importBatchDao.deleteAllBatches()
            importedAttachmentDao.deleteAll()
            leaseGroupDao.deleteAllCrossRefs()
            personUnitRoleDao.deleteAll()
            leaseGroupDao.deleteAllLeaseGroups()
            legalActionEventDao.deleteAll()
            legalActionDao.deleteAll()
            notificationLogDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()

            val p1Id = propertyDao.insertProperty(
                PropertyEntity(
                    name = "برج النخيل السكني",
                    location = "الرياض - حي الملقا",
                    propertyType = PropertyType.APARTMENT_BUILDING.name,
                    floorsCount = 2,
                    expectedUnitsCount = 4
                )
            )
            val p2Id = propertyDao.insertProperty(
                PropertyEntity(
                    name = "مجمع الياسمين فلل",
                    location = "جدة - حي الشاطئ",
                    propertyType = PropertyType.VILLA_COMPLEX.name,
                    floorsCount = 1,
                    expectedUnitsCount = 2
                )
            )

            val u1 = unitDao.insertUnit(
                UnitEntity(
                    propertyId = p1Id,
                    unitNumber = "101",
                    floor = "الأول",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 36000.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )
            val u2 = unitDao.insertUnit(
                UnitEntity(
                    propertyId = p1Id,
                    unitNumber = "102",
                    floor = "الأول",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 3200.0,
                    rentBasis = RentBasis.MONTHLY.name
                )
            )
            val u3 = unitDao.insertUnit(
                UnitEntity(
                    propertyId = p1Id,
                    unitNumber = "201",
                    floor = "الثاني",
                    status = UnitStatus.VACANT.name,
                    rentAmount = 38000.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )
            val u4 = unitDao.insertUnit(
                UnitEntity(
                    propertyId = p2Id,
                    unitNumber = "فيلا 4",
                    floor = "أرضي + أول",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 85000.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )

            val cal = Calendar.getInstance()
            val now = cal.timeInMillis
            val monthAgo = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -2) }.timeInMillis
            val yearAgo = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -13) }.timeInMillis
            val in15Days = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 15) }.timeInMillis
            val in10Months = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 10) }.timeInMillis
            val in4Months = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 4) }.timeInMillis
            val nextMonth = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
            val tenDaysAgo = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -10) }.timeInMillis

            val t1 = tenantDao.insertTenant(
                TenantEntity(
                    fullName = "عبدالله محمد العتيبي",
                    primaryPhone = "0551234567",
                    secondaryPhone = "0509876543",
                    nationalIdNumber = "1088442211",
                    ejarContractNumber = "EJ-102948571",
                    unitId = u1,
                    propertyId = p1Id,
                    leaseStartMillis = monthAgo,
                    leaseEndMillis = in15Days,
                    rentAmount = 18000.0,
                    paymentCycle = PaymentCycle.SEMI_ANNUALLY.name,
                    brokerageFee = 900.0,
                    earlyCancellationFee = 3000.0,
                    hasAc = true,
                    includesElectricity = false,
                    electricityMeterNumber = "ELEC-40192837",
                    includesWater = true,
                    waterMeterNumber = ""
                )
            )
            val t2 = tenantDao.insertTenant(
                TenantEntity(
                    fullName = "فهد خالد القحطاني",
                    primaryPhone = "0543322110",
                    secondaryPhone = "0567788990",
                    nationalIdNumber = "1099331122",
                    ejarContractNumber = "EJ-103847210",
                    unitId = u2,
                    propertyId = p1Id,
                    leaseStartMillis = monthAgo,
                    leaseEndMillis = in10Months,
                    rentAmount = 3200.0,
                    paymentCycle = PaymentCycle.MONTHLY.name,
                    brokerageFee = 500.0,
                    earlyCancellationFee = 1500.0,
                    hasAc = true,
                    includesElectricity = false,
                    electricityMeterNumber = "ELEC-40192899",
                    includesWater = false,
                    waterMeterNumber = "WAT-883201"
                )
            )
            val t3 = tenantDao.insertTenant(
                TenantEntity(
                    fullName = "سارة عبدالعزيز الدوسري",
                    primaryPhone = "0534455667",
                    secondaryPhone = "0556677889",
                    nationalIdNumber = "1077223344",
                    ejarContractNumber = "EJ-209184552",
                    unitId = u4,
                    propertyId = p2Id,
                    leaseStartMillis = monthAgo,
                    leaseEndMillis = in10Months,
                    rentAmount = 85000.0,
                    paymentCycle = PaymentCycle.CUSTOM.name,
                    brokerageFee = 2125.0,
                    earlyCancellationFee = 5000.0,
                    hasAc = false,
                    includesElectricity = false,
                    electricityMeterNumber = "ELEC-99100231",
                    includesWater = false,
                    waterMeterNumber = "WAT-774120"
                )
            )
            // Archived / Ended historical contract for Archive showcase
            tenantDao.insertTenant(
                TenantEntity(
                    fullName = "ناصر سالم الشهري",
                    primaryPhone = "0501122334",
                    nationalIdNumber = "1066554433",
                    unitId = null,
                    propertyId = p1Id,
                    leaseStartMillis = yearAgo,
                    leaseEndMillis = monthAgo,
                    rentAmount = 34000.0,
                    paymentCycle = PaymentCycle.ANNUALLY.name,
                    isActive = false,
                    notes = "عقد منتهي ومؤرشف"
                )
            )

            customScheduleDao.insertAll(
                listOf(
                    CustomScheduleItemEntity(tenantId = t3, dueDateMillis = monthAgo, amount = 45000.0, label = "الدفعة الأولى"),
                    CustomScheduleItemEntity(tenantId = t3, dueDateMillis = in4Months, amount = 40000.0, label = "الدفعة الثانية")
                )
            )

            paymentDao.insertPayments(
                listOf(
                    PaymentEntity(
                        receiptNumber = "REC-2601",
                        tenantId = t1,
                        tenantNameSnapshot = "عبدالله محمد العتيبي",
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        unitId = u1,
                        unitNumberSnapshot = "101",
                        category = PaymentCategory.RENT.name,
                        amount = 18000.0,
                        dueDateMillis = monthAgo,
                        paidDateMillis = monthAgo,
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "دفعة إيجار نصف سنوية أولى"
                    ),
                    PaymentEntity(
                        receiptNumber = "FEE-2602",
                        tenantId = t1,
                        tenantNameSnapshot = "عبدالله محمد العتيبي",
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        unitId = u1,
                        unitNumberSnapshot = "101",
                        category = PaymentCategory.BROKERAGE_FEE.name,
                        amount = 900.0,
                        dueDateMillis = monthAgo,
                        paidDateMillis = monthAgo,
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.MADA.name,
                        notes = "عمولة السعي والوساطة"
                    ),
                    PaymentEntity(
                        receiptNumber = "REC-2603",
                        tenantId = t2,
                        tenantNameSnapshot = "فهد خالد القحطاني",
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        unitId = u2,
                        unitNumberSnapshot = "102",
                        category = PaymentCategory.RENT.name,
                        amount = 3200.0,
                        dueDateMillis = tenDaysAgo,
                        status = PaymentStatus.OVERDUE.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "إيجار الشهر الحالي"
                    ),
                    PaymentEntity(
                        receiptNumber = "REC-2604",
                        tenantId = t3,
                        tenantNameSnapshot = "سارة عبدالعزيز الدوسري",
                        propertyId = p2Id,
                        propertyNameSnapshot = "مجمع الياسمين فلل",
                        unitId = u4,
                        unitNumberSnapshot = "فيلا 4",
                        category = PaymentCategory.RENT.name,
                        amount = 45000.0,
                        dueDateMillis = monthAgo,
                        paidDateMillis = monthAgo,
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "الدفعة الأولى - جدول مخصص"
                    ),
                    PaymentEntity(
                        receiptNumber = "REC-2605",
                        tenantId = t3,
                        tenantNameSnapshot = "سارة عبدالعزيز الدوسري",
                        propertyId = p2Id,
                        propertyNameSnapshot = "مجمع الياسمين فلل",
                        unitId = u4,
                        unitNumberSnapshot = "فيلا 4",
                        category = PaymentCategory.SECURITY_DEPOSIT.name,
                        amount = 5000.0,
                        dueDateMillis = nextMonth,
                        status = PaymentStatus.PENDING.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "تأمين مسترد"
                    ),
                    PaymentEntity(
                        receiptNumber = "FEE-2606",
                        tenantId = t3,
                        tenantNameSnapshot = "سارة عبدالعزيز الدوسري",
                        propertyId = p2Id,
                        propertyNameSnapshot = "مجمع الياسمين فلل",
                        unitId = u4,
                        unitNumberSnapshot = "فيلا 4",
                        category = PaymentCategory.BROKERAGE_FEE.name,
                        amount = 2125.0,
                        dueDateMillis = now,
                        paidDateMillis = now,
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "عمولة سعي 2.5%"
                    )
                )
            )

            expenseDao.insertExpenses(
                listOf(
                    ExpenseEntity(
                        title = "صيانة مصعد برج النخيل الدورية",
                        category = ExpenseCategory.MAINTENANCE.name,
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        amount = 1450.0,
                        dateMillis = tenDaysAgo,
                        vendorName = "مؤسسة المصاعد الحديثة",
                        status = ExpenseStatus.PAID.name,
                        notes = "فحص دوري وتغيير حساسات الباب"
                    ),
                    ExpenseEntity(
                        title = "فاتورة مياه المجمع المشتركة",
                        category = ExpenseCategory.UTILITIES.name,
                        propertyId = p2Id,
                        propertyNameSnapshot = "مجمع الياسمين فلل",
                        amount = 680.0,
                        dateMillis = now,
                        vendorName = "شركة المياه الوطنية",
                        status = ExpenseStatus.PENDING.name,
                        notes = "استهلاك الربع الحالي"
                    )
                )
            )

            marketingLeadDao.insertLeads(
                listOf(
                    MarketingLeadEntity(
                        fullName = "خالد سلمان الغامدي",
                        primaryPhone = "0558765432",
                        nationalIdNumber = "1055443322",
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        unitId = u3,
                        unitNumberSnapshot = "201",
                        proposedRentAmount = 38000.0,
                        paymentCycle = PaymentCycle.SEMI_ANNUALLY.name,
                        brokerageFee = 950.0,
                        securityDeposit = 2000.0,
                        earlyCancellationFee = 2500.0,
                        status = LeadStatus.VIEWING_SCHEDULED.name,
                        notes = "مهتم جداً بالوحدة الشاغرة 201 وموعد المعاينة غداً مساءً",
                        createdAt = tenDaysAgo,
                        updatedAt = now
                    ),
                    MarketingLeadEntity(
                        fullName = "عبدالله محمد العتيبي",
                        primaryPhone = "0551234567",
                        secondaryPhone = "0509876543",
                        nationalIdNumber = "1088442211",
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        unitId = u1,
                        unitNumberSnapshot = "101",
                        proposedRentAmount = 18000.0,
                        paymentCycle = PaymentCycle.SEMI_ANNUALLY.name,
                        brokerageFee = 900.0,
                        earlyCancellationFee = 3000.0,
                        status = LeadStatus.APPROVED.name,
                        notes = "تواصل عبر عرض العقار وتم توقيع العقد",
                        convertedTenantId = t1,
                        convertedUnitId = u1,
                        convertedUnitNumberSnapshot = "101",
                        convertedPropertyNameSnapshot = "برج النخيل السكني",
                        approvedAtMillis = monthAgo,
                        approvalNote = "تم التحويل وتسكين المستأجر بنجاح",
                        createdAt = monthAgo,
                        updatedAt = monthAgo
                    )
                )
            )

            val demoPlan = LegacyScheduleReconciler.buildReconciliationPlan(
                properties = propertyDao.getAllPropertiesOnce(),
                units = unitDao.getAllUnitsOnce(),
                tenants = tenantDao.getAllTenantsOnce(),
                payments = paymentDao.getAllPaymentsOnce(),
                customSchedules = customScheduleDao.getAllSchedulesOnce(),
                personUnitRoles = emptyList(),
                today = RiyadhDate.today()
            )
            if (demoPlan.canMigrateSafely) {
                Migration13To14Executor.installIntegrityTriggers(database.openHelper.writableDatabase)
                persistReconciliationPlanLocked(
                    plan = demoPlan,
                    actionType = "SEED_DEMO_PORTFOLIO",
                    reason = "تهيئة جداول الجدولة والتحصيلات للبيانات النموذجية",
                    invokeFailureHook = false
                )
            }

            val t2OverduePayment = paymentDao.getAllPaymentsOnce()
                .firstOrNull { it.tenantId == t2 && it.status == PaymentStatus.OVERDUE.name }
            val t2OverdueInstallment = scheduledInstallmentDao.getAllInstallmentsOnce()
                .firstOrNull { it.tenantId == t2 && it.status != InstallmentStatus.PAID.name && it.status != InstallmentStatus.CANCELLED.name }
            val sampleLegalId = legalActionDao.insertLegalAction(
                LegalActionEntity(
                    tenantId = t2,
                    propertyId = p1Id,
                    unitId = u2,
                    ejarContractNumberSnapshot = "EJ-103847210",
                    unitNumberSnapshot = "102",
                    propertyNameSnapshot = "برج النخيل السكني",
                    actionType = LegalActionType.ENFORCEMENT_REQUEST.name,
                    title = "طلب تنفيذ سند لأمر / إيجار متأخر",
                    caseOrRequestNumber = "EXEC-46-10982",
                    authorityName = "محكمة التنفيذ بالرياض",
                    financialPeriodLabel = "إيجار الشهر المتأخر",
                    periodStartMillis = tenDaysAgo,
                    periodEndMillis = now,
                    claimedAmount = 3200.0,
                    linkedInstallmentIdsJoined = t2OverdueInstallment?.id?.toString().orEmpty(),
                    linkedPaymentIdsJoined = t2OverduePayment?.id?.toString().orEmpty(),
                    status = LegalActionStatus.NOTICE_SENT.name,
                    actionDateMillis = tenDaysAgo,
                    nextFollowUpDateMillis = in15Days,
                    notes = "مرتبط بسند الإيجار المتأخر للوحدة 102 دون احتساب مديونية مكررة.",
                    createdAt = tenDaysAgo,
                    updatedAt = now
                )
            )
            legalActionEventDao.insertEvents(
                listOf(
                    LegalActionEventEntity(
                        legalActionId = sampleLegalId,
                        tenantId = t2,
                        eventType = LegalEventType.CREATED.name,
                        eventTitle = "إصدار إنذار سداد رسمي للمستأجر",
                        stageStatus = LegalActionStatus.OPEN.name,
                        resultSummary = "تم إعداد مطالبة الإيجار المتأخر بقيمة 3,200",
                        eventDateMillis = tenDaysAgo,
                        notes = "توجيه إشعار عبر إيجار والواتساب"
                    ),
                    LegalActionEventEntity(
                        legalActionId = sampleLegalId,
                        tenantId = t2,
                        eventType = LegalEventType.NOTICE_SERVED.name,
                        eventTitle = "تبليغ الإنذار وتجهيز ملف محكمة التنفيذ",
                        stageStatus = LegalActionStatus.NOTICE_SENT.name,
                        resultSummary = "بانتظار السداد خلال المهلة النظامية قبل الرفع للتنفيذ",
                        eventDateMillis = now,
                        nextFollowUpDateMillis = in15Days,
                        notes = "متابعة السداد أو الرفع المباشر في الموعد المحدد"
                    )
                )
            )
        }
        withContext(Dispatchers.IO) {
            LocalFileCryptoEngine.clearDecryptedViewCache(context)
        }
    }

    private fun generateReceiptNumber(prefix: String): String {
        val tail = (System.currentTimeMillis() % 100000).toString().padStart(5, '0')
        val seq = (receiptSeq.getAndIncrement() % 1000).toString().padStart(3, '0')
        return "$prefix-$tail-$seq"
    }

    companion object {
        private const val DAY_MILLIS = 86_400_000L
        private val REV_LEGACY_TX_KEY_REGEX = Regex("""^LEGACY_TX_(\d+)$""")
        private val REV_UNIFIED_TX_KEY_REGEX = Regex("""^UNIFIED_TX_(\d+)_.+$""")
        private val REV_CARRY_OR_REM_KEY_REGEX = Regex("""^(?:CARRY|REM):(.+?):v\d+(?::.*)?$""")
        private val REV_CREDIT_ROOT_TOKEN_REGEX = Regex("""\[CREDIT_ROOT=([^|\]]+)(?:\|ORIG_H=(\d+))?\]""")
    }
}
