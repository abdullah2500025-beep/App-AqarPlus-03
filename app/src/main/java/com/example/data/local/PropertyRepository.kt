package com.example.data.local

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.room.withTransaction
import com.example.forms.AttachmentHelper
import com.example.forms.DraftApprovalResult
import com.example.forms.DraftManager
import com.example.forms.DraftUpsertRequest
import com.example.localization.localizedLabel
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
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
    private val userAccountDao = database.userAccountDao()
    private val notificationLogDao = database.notificationLogDao()
    private val leaseGroupDao = database.leaseGroupDao()
    private val personUnitRoleDao = database.personUnitRoleDao()
    private val importedAttachmentDao = database.importedAttachmentDao()
    private val importBatchDao = database.importBatchDao()
    private val formDraftDao = database.formDraftDao()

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
    val userAccounts: Flow<List<UserAccountEntity>> = userAccountDao.getAllUsers()
    val notificationLogs: Flow<List<NotificationLogEntity>> = notificationLogDao.getVisibleLogs()
    val leaseGroups: Flow<List<LeaseGroupEntity>> = leaseGroupDao.getAllLeaseGroups()
    val leaseGroupUnits: Flow<List<LeaseGroupUnitCrossRef>> = leaseGroupDao.getAllLeaseGroupUnits()
    val personUnitRoles: Flow<List<PersonUnitRoleEntity>> = personUnitRoleDao.getAllRoles()
    val importedAttachments: Flow<List<ImportedAttachmentEntity>> = importedAttachmentDao.getAllAttachments()
    val importBatches: Flow<List<ImportBatchEntity>> = importBatchDao.getAllBatches()
    val importItemLogs: Flow<List<ImportItemLogEntity>> = importBatchDao.getAllItemLogs()
    val activeDrafts: Flow<List<FormDraftEntity>> = formDraftDao.getActiveDrafts()
    val companySettings: Flow<CompanySettings> = settingsDataStore.settingsFlow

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
            val normalizedProperty = property.copy(
                name = property.name.trim(),
                location = property.location.trim(),
                floorsCount = property.floorsCount.coerceIn(1, 200),
                expectedUnitsCount = property.expectedUnitsCount.coerceIn(1, 2000)
            )
            val existingProp = if (normalizedProperty.id != 0L) propertyDao.getPropertyById(normalizedProperty.id) else null
            val effectiveProperty = if (existingProp != null && existingProp.sourceSystem == "MICROSOFT_TODO") {
                normalizedProperty.copy(
                    sourceSystem = existingProp.sourceSystem,
                    sourceListId = existingProp.sourceListId,
                    sourceKey = existingProp.sourceKey,
                    sourceContentHash = existingProp.sourceContentHash,
                    lastSyncedAtMillis = existingProp.lastSyncedAtMillis,
                    isManuallyEdited = true
                )
            } else {
                normalizedProperty
            }
            val savedPropId = if (effectiveProperty.id == 0L) {
                propertyDao.insertProperty(effectiveProperty)
            } else {
                propertyDao.updateProperty(effectiveProperty)
                effectiveProperty.id
            }

            var generatedCount = 0
            if (autoGenerateUnits) {
                val existingNumbers = unitDao.getUnitsForPropertyOnce(savedPropId).map { it.unitNumber }
                val newUnits = UnitNumberingHelper.generateOrganizedUnits(
                    propertyId = savedPropId,
                    propertyType = normalizedProperty.typeEnum,
                    floorsCount = normalizedProperty.floorsCount,
                    targetTotalUnits = normalizedProperty.expectedUnitsCount,
                    existingUnitNumbers = existingNumbers,
                    defaultRentAmount = defaultRentAmount,
                    defaultRentBasis = defaultRentBasis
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

    suspend fun deleteProperty(property: PropertyEntity) {
        propertyDao.deleteProperty(property)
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
        unitDao.deleteUnit(unit)
    }

    suspend fun saveTenantChecked(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialSchedulePayments: Boolean,
        languageCode: String = "ar"
    ): TenantSaveResult {
        return database.withTransaction {
            val existingTenants = tenantDao.getAllTenantsOnce()
            val duplicate = LeadAndTenantDedupHelper.findDuplicateTenant(
                primaryPhone = tenant.primaryPhone,
                secondaryPhone = tenant.secondaryPhone,
                nationalIdNumber = tenant.nationalIdNumber,
                existingTenants = existingTenants,
                excludeTenantId = tenant.id,
                languageCode = languageCode
            )
            if (duplicate != null) {
                TenantSaveResult.DuplicateTenant(duplicate.first, duplicate.second)
            } else {
                val savedId = saveTenantWithSchedule(
                    tenant = tenant,
                    customItems = customItems,
                    generateInitialSchedulePayments = generateInitialSchedulePayments,
                    languageCode = languageCode
                )
                TenantSaveResult.Success(savedId)
            }
        }
    }

    suspend fun saveTenantWithSchedule(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialSchedulePayments: Boolean,
        languageCode: String = "ar"
    ): Long {
        return database.withTransaction {
            val previousTenant = if (tenant.id != 0L) tenantDao.getTenantById(tenant.id) else null
            val requestedUnit = tenant.unitId?.let { unitDao.getUnitById(it) }
            val resolvedUnitId = if (
                requestedUnit != null &&
                requestedUnit.statusEnum == UnitStatus.NOT_ELIGIBLE &&
                previousTenant?.unitId != requestedUnit.id
            ) {
                null
            } else {
                tenant.unitId
            }
            val effectiveTenant = if (resolvedUnitId == tenant.unitId) {
                tenant
            } else {
                tenant.copy(unitId = null)
            }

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

            if (previousTenant?.unitId != null && (previousTenant.unitId != provenanceTenant.unitId || !provenanceTenant.isActive)) {
                val prevUnit = unitDao.getUnitById(previousTenant.unitId)
                if (prevUnit != null && prevUnit.statusEnum == UnitStatus.OCCUPIED) {
                    unitDao.updateUnitStatus(previousTenant.unitId, UnitStatus.VACANT.name)
                }
            }

            val savedId = if (provenanceTenant.id == 0L) {
                tenantDao.insertTenant(provenanceTenant)
            } else {
                tenantDao.updateTenant(provenanceTenant)
                provenanceTenant.id
            }

            if (effectiveTenant.unitId != null && effectiveTenant.isActive) {
                val target = unitDao.getUnitById(effectiveTenant.unitId)
                if (target != null && target.statusEnum != UnitStatus.NOT_ELIGIBLE) {
                    unitDao.updateUnitStatus(effectiveTenant.unitId, UnitStatus.OCCUPIED.name)
                }
            }

            customScheduleDao.deleteForTenant(savedId)
            val isEn = languageCode == "en"
            if (tenant.cycleEnum == PaymentCycle.CUSTOM && customItems.isNotEmpty()) {
                customScheduleDao.insertAll(
                    customItems.map {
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
                val unit = tenant.unitId?.let { unitDao.getUnitById(it) }
                val propName = ""
                val unitNum = unit?.unitNumber ?: ""
                val now = System.currentTimeMillis()
                val newPayments = mutableListOf<PaymentEntity>()

                if (tenant.id == 0L) {
                    if (tenant.brokerageFee > 0.0) {
                        newPayments.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("FEE"),
                                tenantId = savedId,
                                tenantNameSnapshot = tenant.fullName,
                                propertyId = tenant.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = tenant.unitId,
                                unitNumberSnapshot = unitNum,
                                category = PaymentCategory.BROKERAGE_FEE.name,
                                amount = tenant.brokerageFee,
                                dueDateMillis = tenant.leaseStartMillis,
                                status = PaymentStatus.PENDING.name,
                                notes = if (isEn) "Contract brokerage commission fee" else "عمولة السعي / الوساطة للعقد"
                            )
                        )
                    }

                    if (tenant.cycleEnum == PaymentCycle.CUSTOM && customItems.isNotEmpty()) {
                        customItems.forEachIndexed { idx, item ->
                            val status = if (item.dueDateMillis < now - DAY_MILLIS) {
                                PaymentStatus.OVERDUE.name
                            } else {
                                PaymentStatus.PENDING.name
                            }
                            newPayments.add(
                                PaymentEntity(
                                    receiptNumber = generateReceiptNumber("SCH-${idx + 1}"),
                                    tenantId = savedId,
                                    tenantNameSnapshot = tenant.fullName,
                                    propertyId = tenant.propertyId,
                                    propertyNameSnapshot = propName,
                                    unitId = tenant.unitId,
                                    unitNumberSnapshot = unitNum,
                                    category = PaymentCategory.RENT.name,
                                    amount = item.amount,
                                    dueDateMillis = item.dueDateMillis,
                                    status = status,
                                    notes = item.label
                                )
                            )
                        }
                    } else if (tenant.rentAmount > 0.0) {
                        newPayments.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("RNT"),
                                tenantId = savedId,
                                tenantNameSnapshot = tenant.fullName,
                                propertyId = tenant.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = tenant.unitId,
                                unitNumberSnapshot = unitNum,
                                category = PaymentCategory.RENT.name,
                                amount = tenant.rentAmount,
                                dueDateMillis = tenant.leaseStartMillis,
                                status = PaymentStatus.PENDING.name,
                                notes = if (isEn) {
                                    "Rent payment (${tenant.cycleEnum.localizedLabel("en")})"
                                } else {
                                    "دفعة إيجار (${tenant.cycleEnum.arabicLabel})"
                                }
                            )
                        )
                    }
                }

                if (newPayments.isNotEmpty()) {
                    paymentDao.insertPayments(newPayments)
                }
            }

            savedId
        }
    }

    suspend fun renewTenantContract(tenant: TenantEntity, newEndMillis: Long, newRentAmount: Double) {
        database.withTransaction {
            val updated = tenant.copy(
                leaseEndMillis = newEndMillis,
                rentAmount = newRentAmount,
                isActive = true,
                evictionReason = "",
                evictedAtMillis = null,
                isManuallyEdited = tenant.isManuallyEdited || tenant.sourceSystem == "MICROSOFT_TODO"
            )
            tenantDao.updateTenant(updated)
            tenant.unitId?.let { unitId ->
                val target = unitDao.getUnitById(unitId)
                if (target != null && target.statusEnum != UnitStatus.NOT_ELIGIBLE) {
                    unitDao.updateUnitStatus(unitId, UnitStatus.OCCUPIED.name)
                }
            }
        }
    }

    suspend fun deleteTenant(tenant: TenantEntity) {
        database.withTransaction {
            tenant.unitId?.let { unitId ->
                val unit = unitDao.getUnitById(unitId)
                if (unit != null && unit.statusEnum == UnitStatus.OCCUPIED) {
                    unitDao.updateUnitStatus(unitId, UnitStatus.VACANT.name)
                }
            }
            tenantDao.deleteTenant(tenant)
        }
    }

    suspend fun vacateTenantUnit(
        tenant: TenantEntity,
        reason: String,
        applyCancellationFee: Boolean,
        languageCode: String = "ar"
    ) {
        val isEn = languageCode == "en"
        database.withTransaction {
            tenant.unitId?.let { unitId ->
                val unit = unitDao.getUnitById(unitId)
                if (unit != null && unit.statusEnum == UnitStatus.OCCUPIED) {
                    unitDao.updateUnitStatus(unitId, UnitStatus.VACANT.name)
                }
            }
            tenantDao.updateTenant(
                tenant.copy(
                    isActive = false,
                    evictionReason = reason.trim(),
                    evictedAtMillis = System.currentTimeMillis(),
                    isManuallyEdited = tenant.isManuallyEdited || tenant.sourceSystem == "MICROSOFT_TODO"
                )
            )
            if (applyCancellationFee && tenant.earlyCancellationFee > 0.0) {
                val unit = tenant.unitId?.let { unitDao.getUnitById(it) }
                paymentDao.insertPayment(
                    PaymentEntity(
                        receiptNumber = generateReceiptNumber("PEN"),
                        tenantId = tenant.id,
                        tenantNameSnapshot = tenant.fullName,
                        propertyId = tenant.propertyId,
                        unitId = tenant.unitId,
                        unitNumberSnapshot = unit?.unitNumber ?: "",
                        category = PaymentCategory.CANCELLATION_FEE.name,
                        amount = tenant.earlyCancellationFee,
                        dueDateMillis = System.currentTimeMillis(),
                        status = PaymentStatus.PENDING.name,
                        notes = if (isEn) {
                            if (reason.isNotBlank()) "Early cancellation fee - Reason: ${reason.trim()}" else "Early contract cancellation penalty"
                        } else {
                            if (reason.isNotBlank()) "رسوم إلغاء مبكر - سبب الإخلاء: ${reason.trim()}" else "شرط جزائي / رسوم إلغاء مبكر للعقد"
                        }
                    )
                )
            }
        }
    }

    suspend fun terminateContractWithPenalty(
        tenant: TenantEntity,
        applyCancellationFee: Boolean
    ) = vacateTenantUnit(tenant, "", applyCancellationFee)

    suspend fun savePayment(payment: PaymentEntity): Long {
        val normalized = if (payment.receiptNumber.isBlank()) {
            payment.copy(receiptNumber = generateReceiptNumber("REC"))
        } else {
            payment
        }
        return if (normalized.id == 0L) {
            paymentDao.insertPayment(normalized)
        } else {
            val updated = if (normalized.sourceSystem == "MICROSOFT_TODO") {
                normalized.copy(isManuallyEdited = true)
            } else normalized
            paymentDao.updatePayment(updated)
            updated.id
        }
    }

    suspend fun markPaymentPaid(payment: PaymentEntity) {
        paymentDao.updatePayment(
            payment.copy(
                status = PaymentStatus.PAID.name,
                paidDateMillis = System.currentTimeMillis(),
                isManuallyEdited = payment.isManuallyEdited || payment.sourceSystem == "MICROSOFT_TODO"
            )
        )
    }

    suspend fun deletePayment(payment: PaymentEntity) {
        paymentDao.deletePayment(payment)
    }

    suspend fun saveExpense(expense: ExpenseEntity): Long {
        return if (expense.id == 0L) {
            expenseDao.insertExpense(expense)
        } else {
            val updated = if (expense.sourceSystem == "MICROSOFT_TODO") {
                expense.copy(isManuallyEdited = true)
            } else expense
            expenseDao.updateExpense(updated)
            updated.id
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

        return database.withTransaction {
            val existingDbLead = if (lead.id != 0L) marketingLeadDao.getLeadById(lead.id) else null
            if (existingDbLead != null && existingDbLead.isApproved) {
                return@withTransaction LeadSaveResult.AlreadyApprovedLocked(existingDbLead)
            }

            val existingLeads = marketingLeadDao.getAllLeadsOnce()
            val dupLead = LeadAndTenantDedupHelper.findDuplicateLead(
                primaryPhone = cleanedPhone,
                secondaryPhone = lead.secondaryPhone,
                nationalIdNumber = lead.nationalIdNumber,
                existingLeads = existingLeads,
                excludeLeadId = lead.id,
                languageCode = languageCode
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
                secondaryPhone = lead.secondaryPhone.trim(),
                nationalIdNumber = lead.nationalIdNumber.trim(),
                propertyId = resolvedPropertyId,
                propertyNameSnapshot = resolvedProperty?.name ?: lead.propertyNameSnapshot.trim(),
                unitId = resolvedUnit?.id ?: lead.unitId,
                unitNumberSnapshot = resolvedUnit?.unitNumber ?: lead.unitNumberSnapshot.trim(),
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
        languageCode: String = "ar"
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

        return database.withTransaction {
            val existingDbLead = if (lead.id != 0L) marketingLeadDao.getLeadById(lead.id) else null
            if (existingDbLead != null && existingDbLead.isApproved) {
                return@withTransaction LeadApprovalResult.AlreadyApproved(existingDbLead)
            }

            val allLeads = marketingLeadDao.getAllLeadsOnce()
            val duplicateLead = LeadAndTenantDedupHelper.findDuplicateLead(
                primaryPhone = cleanedPhone,
                secondaryPhone = lead.secondaryPhone,
                nationalIdNumber = lead.nationalIdNumber,
                existingLeads = allLeads,
                excludeLeadId = lead.id,
                languageCode = languageCode
            )
            if (duplicateLead != null) {
                return@withTransaction LeadApprovalResult.DuplicateLead(duplicateLead.first, duplicateLead.second)
            }

            val allTenants = tenantDao.getAllTenantsOnce()
            val duplicateTenant = LeadAndTenantDedupHelper.findDuplicateTenant(
                primaryPhone = cleanedPhone,
                secondaryPhone = lead.secondaryPhone,
                nationalIdNumber = lead.nationalIdNumber,
                existingTenants = allTenants,
                languageCode = languageCode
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

            val newTenant = TenantEntity(
                fullName = cleanedName,
                primaryPhone = cleanedPhone,
                secondaryPhone = lead.secondaryPhone.trim(),
                nationalIdNumber = lead.nationalIdNumber.trim(),
                unitId = unit.id,
                propertyId = unit.propertyId,
                leaseStartMillis = leaseStartMillis,
                leaseEndMillis = leaseEndMillis,
                rentAmount = finalRent,
                paymentCycle = paymentCycle.name,
                brokerageFee = brokerageFee.coerceAtLeast(0.0),
                earlyCancellationFee = earlyCancellationFee.coerceAtLeast(0.0),
                securityDeposit = securityDeposit.coerceAtLeast(0.0),
                birthDateMillis = lead.birthDateMillis,
                idDocumentPath = lead.idDocumentPath,
                isActive = true,
                notes = combinedTenantNotes,
                createdAt = now
            )

            val savedTenantId = tenantDao.insertTenant(newTenant)
            unitDao.updateUnitStatus(unit.id, UnitStatus.OCCUPIED.name)

            if (paymentCycle == PaymentCycle.CUSTOM && customItems.isNotEmpty()) {
                customScheduleDao.insertAll(
                    customItems.map {
                        CustomScheduleItemEntity(
                            tenantId = savedTenantId,
                            dueDateMillis = it.dueDateMillis,
                            amount = it.amount,
                            label = it.label.ifBlank { if (isEn) "Scheduled Payment" else "دفعة مجدولة" }
                        )
                    }
                )
            }

            if (generateInitialSchedulePayments) {
                val propName = property?.name ?: ""
                val newPayments = mutableListOf<PaymentEntity>()
                if (newTenant.brokerageFee > 0.0) {
                    newPayments.add(
                        PaymentEntity(
                            receiptNumber = generateReceiptNumber("FEE"),
                            tenantId = savedTenantId,
                            tenantNameSnapshot = newTenant.fullName,
                            propertyId = unit.propertyId,
                            propertyNameSnapshot = propName,
                            unitId = unit.id,
                            unitNumberSnapshot = unit.unitNumber,
                            category = PaymentCategory.BROKERAGE_FEE.name,
                            amount = newTenant.brokerageFee,
                            dueDateMillis = leaseStartMillis,
                            status = PaymentStatus.PENDING.name,
                            notes = if (isEn) "Contract brokerage commission fee" else "عمولة السعي / الوساطة للعقد"
                        )
                    )
                }
                if (paymentCycle == PaymentCycle.CUSTOM && customItems.isNotEmpty()) {
                    customItems.forEachIndexed { idx, item ->
                        val status = if (item.dueDateMillis < now - DAY_MILLIS) {
                            PaymentStatus.OVERDUE.name
                        } else {
                            PaymentStatus.PENDING.name
                        }
                        newPayments.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("SCH-${idx + 1}"),
                                tenantId = savedTenantId,
                                tenantNameSnapshot = newTenant.fullName,
                                propertyId = unit.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = unit.id,
                                unitNumberSnapshot = unit.unitNumber,
                                category = PaymentCategory.RENT.name,
                                amount = item.amount,
                                dueDateMillis = item.dueDateMillis,
                                status = status,
                                notes = item.label
                            )
                        )
                    }
                } else if (finalRent > 0.0) {
                    newPayments.add(
                        PaymentEntity(
                            receiptNumber = generateReceiptNumber("RNT"),
                            tenantId = savedTenantId,
                            tenantNameSnapshot = newTenant.fullName,
                            propertyId = unit.propertyId,
                            propertyNameSnapshot = propName,
                            unitId = unit.id,
                            unitNumberSnapshot = unit.unitNumber,
                            category = PaymentCategory.RENT.name,
                            amount = finalRent,
                            dueDateMillis = leaseStartMillis,
                            status = PaymentStatus.PENDING.name,
                            notes = if (isEn) {
                                "Rent payment (${paymentCycle.localizedLabel("en")})"
                            } else {
                                "دفعة إيجار (${paymentCycle.arabicLabel})"
                            }
                        )
                    )
                }
                if (newPayments.isNotEmpty()) {
                    paymentDao.insertPayments(newPayments)
                }
            }

            val baseLead = existingDbLead ?: lead
            val approvedLead = baseLead.copy(
                fullName = cleanedName,
                primaryPhone = cleanedPhone,
                secondaryPhone = lead.secondaryPhone.trim(),
                nationalIdNumber = lead.nationalIdNumber.trim(),
                propertyId = unit.propertyId,
                propertyNameSnapshot = property?.name ?: baseLead.propertyNameSnapshot,
                unitId = unit.id,
                unitNumberSnapshot = unit.unitNumber,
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

    suspend fun updatePinSecurity(enabled: Boolean, pinCode: String) =
        settingsDataStore.updatePinSecurity(enabled, pinCode)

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

    suspend fun restoreBackupSnapshot(snapshot: BackupSnapshot) {
        database.withTransaction {
            importBatchDao.deleteAllLogs()
            importBatchDao.deleteAllBatches()
            importedAttachmentDao.deleteAll()
            leaseGroupDao.deleteAllCrossRefs()
            personUnitRoleDao.deleteAll()
            leaseGroupDao.deleteAllLeaseGroups()
            formDraftDao.deleteAll()
            notificationLogDao.deleteAll()
            userAccountDao.deleteAll()
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()

            snapshot.properties.forEach { propertyDao.insertProperty(it) }
            if (snapshot.units.isNotEmpty()) unitDao.insertUnits(snapshot.units)
            snapshot.tenants.forEach { tenantDao.insertTenant(it) }
            if (snapshot.customSchedules.isNotEmpty()) customScheduleDao.insertAll(snapshot.customSchedules)
            if (snapshot.payments.isNotEmpty()) paymentDao.insertPayments(snapshot.payments)
            if (snapshot.expenses.isNotEmpty()) expenseDao.insertExpenses(snapshot.expenses)
            if (snapshot.marketingOffers.isNotEmpty()) marketingOfferDao.insertOffers(snapshot.marketingOffers)
            if (snapshot.marketingLeads.isNotEmpty()) marketingLeadDao.insertLeads(snapshot.marketingLeads)
            if (snapshot.tasks.isNotEmpty()) taskEventDao.insertTasks(snapshot.tasks)
            if (snapshot.communicationTemplates.isNotEmpty()) communicationTemplateDao.insertTemplates(snapshot.communicationTemplates)
            if (snapshot.userAccounts.isNotEmpty()) userAccountDao.insertUsers(snapshot.userAccounts)
            if (snapshot.leaseGroups.isNotEmpty()) leaseGroupDao.insertLeaseGroups(snapshot.leaseGroups)
            if (snapshot.leaseGroupUnits.isNotEmpty()) leaseGroupDao.insertCrossRefs(snapshot.leaseGroupUnits)
            if (snapshot.personUnitRoles.isNotEmpty()) personUnitRoleDao.insertRoles(snapshot.personUnitRoles)
            if (snapshot.importedAttachments.isNotEmpty()) importedAttachmentDao.insertAttachments(snapshot.importedAttachments)
            if (snapshot.importBatches.isNotEmpty()) importBatchDao.insertBatches(snapshot.importBatches)
            if (snapshot.importItemLogs.isNotEmpty()) importBatchDao.insertItemLogs(snapshot.importItemLogs)
            if (snapshot.formDrafts.isNotEmpty()) formDraftDao.insertDrafts(snapshot.formDrafts)
        }
        settingsDataStore.restoreFromBackup(snapshot.settings)
        settingsDataStore.updateLastBackupMillis(System.currentTimeMillis())
    }

    suspend fun completeOnboarding(
        ownerName: String,
        officeName: String,
        pinEnabled: Boolean,
        pinCode: String
    ) {
        settingsDataStore.completeOnboarding(ownerName, officeName, pinEnabled, pinCode)
        if (ownerName.isNotBlank()) {
            database.withTransaction {
                userAccountDao.clearCurrentFlags()
                userAccountDao.insertUser(
                    UserAccountEntity(
                        fullName = ownerName.trim(),
                        phone = "",
                        role = UserRole.OWNER.name,
                        pinCode = if (pinEnabled) pinCode else "",
                        isCurrent = true
                    )
                )
            }
        }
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

    suspend fun copyUriToInternalFile(uri: Uri, prefix: String): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            var destFile: File? = null
            try {
                AttachmentHelper.takePersistableReadPermissionIfPossible(context, uri)
                val resolver = context.contentResolver
                val displayName = queryDisplayName(uri)
                val (ext, mimeType) = resolveExtensionAndMime(uri, prefix, displayName)
                val dir = File(context.filesDir, "documents").apply { if (!exists()) mkdirs() }
                val seq = fileSeq.incrementAndGet()
                val shortId = UUID.randomUUID().toString().substring(0, 6)
                val candidate = File(dir, "${prefix}_${System.currentTimeMillis()}_${seq}_$shortId.$ext")
                destFile = candidate

                val copiedBytes = resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(candidate).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null

                if (copiedBytes <= 0L || !candidate.exists() || candidate.length() <= 0L) {
                    candidate.delete()
                    return@withContext null
                }
                candidate.absolutePath to mimeType
            } catch (_: Exception) {
                destFile?.let { if (it.exists() && it.length() == 0L) it.delete() }
                null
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
            val dir = File(context.filesDir, "documents").apply { if (!exists()) mkdirs() }

            for ((index, uri) in uris.withIndex()) {
                val displayName = queryDisplayName(uri)
                var destFile: File? = null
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
                    val seq = fileSeq.incrementAndGet()
                    val shortId = UUID.randomUUID().toString().substring(0, 6)
                    val candidate = File(dir, "${itemPrefix}_${System.currentTimeMillis()}_${index}_$seq-$shortId.$ext")
                    destFile = candidate

                    val stream = resolver.openInputStream(uri)
                    if (stream == null) {
                        failed.add(
                            FailedMediaPick(
                                displayName = displayName,
                                reason = if (isEn) {
                                    "Unable to open file \"$displayName\" from device"
                                } else {
                                    "تعذر فتح الملف «$displayName» للقراءة من الجهاز"
                                }
                            )
                        )
                        continue
                    }

                    val copiedBytes = stream.use { input ->
                        FileOutputStream(candidate).use { output ->
                            input.copyTo(output)
                        }
                    }

                    if (copiedBytes <= 0L || !candidate.exists() || candidate.length() <= 0L) {
                        candidate.delete()
                        failed.add(
                            FailedMediaPick(
                                displayName = displayName,
                                reason = if (isEn) {
                                    "File \"$displayName\" is empty or corrupted (0 bytes)"
                                } else {
                                    "الملف «$displayName» فارغ أو تالف (0 بايت)"
                                }
                            )
                        )
                        continue
                    }

                    copied.add(
                        CopiedMediaItem(
                            filePath = candidate.absolutePath,
                            mimeType = effectiveMime,
                            displayName = displayName,
                            isVideo = isVideo
                        )
                    )
                } catch (e: SecurityException) {
                    destFile?.delete()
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
                    destFile?.delete()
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

    suspend fun clearAllData() {
        database.withTransaction {
            importBatchDao.deleteAllLogs()
            importBatchDao.deleteAllBatches()
            importedAttachmentDao.deleteAll()
            leaseGroupDao.deleteAllCrossRefs()
            personUnitRoleDao.deleteAll()
            leaseGroupDao.deleteAllLeaseGroups()
            formDraftDao.deleteAll()
            notificationLogDao.deleteAll()
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()
        }
    }

    suspend fun wipeAllDataAndAccounts() {
        database.withTransaction {
            importBatchDao.deleteAllLogs()
            importBatchDao.deleteAllBatches()
            importedAttachmentDao.deleteAll()
            leaseGroupDao.deleteAllCrossRefs()
            personUnitRoleDao.deleteAll()
            leaseGroupDao.deleteAllLeaseGroups()
            formDraftDao.deleteAll()
            notificationLogDao.deleteAll()
            userAccountDao.deleteAll()
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()
        }
        withContext(Dispatchers.IO) {
            File(context.filesDir, "documents").deleteRecursively()
            File(context.filesDir, "smart_form_attachments").deleteRecursively()
            File(context.filesDir, "ms_todo_attachments").deleteRecursively()
            File(context.filesDir, "custom_fonts").deleteRecursively()
            File(context.cacheDir, "reports").deleteRecursively()
            File(context.cacheDir, "backups").deleteRecursively()
        }
        settingsDataStore.clearAllSettings()
    }

    suspend fun seedDemoPortfolio() {
        database.withTransaction {
            importBatchDao.deleteAllLogs()
            importBatchDao.deleteAllBatches()
            importedAttachmentDao.deleteAll()
            leaseGroupDao.deleteAllCrossRefs()
            personUnitRoleDao.deleteAll()
            leaseGroupDao.deleteAllLeaseGroups()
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
                        category = PaymentCategory.ADVANCE.name,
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
        }
    }

    private fun generateReceiptNumber(prefix: String): String {
        val tail = (System.currentTimeMillis() % 100000).toString().padStart(5, '0')
        return "$prefix-$tail"
    }

    companion object {
        private const val DAY_MILLIS = 86_400_000L
    }
}
