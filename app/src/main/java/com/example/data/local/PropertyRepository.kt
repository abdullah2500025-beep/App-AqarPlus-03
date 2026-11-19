package com.example.data.local

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.room.withTransaction
import com.example.domain.payments.MoneyMath
import com.example.domain.payments.PaymentScheduleEngine
import com.example.domain.payments.PlannedInstallment
import com.example.domain.payments.RentInputMode
import com.example.domain.payments.SaudiCalendar
import com.example.utils.BackupSnapshot
import com.example.utils.Formatters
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

sealed class PaymentCollectionResult {
    data class Success(
        val collectionId: Long,
        val receiptNumber: String,
        val updatedPayment: PaymentEntity
    ) : PaymentCollectionResult()

    data class ValidationError(val message: String) : PaymentCollectionResult()
    data class OverpaymentBlocked(val remainingAmount: Double) : PaymentCollectionResult()
    data object NotFound : PaymentCollectionResult()
    data object CancelledBlocked : PaymentCollectionResult()
}

sealed class InstallmentEditResult {
    data object Success : InstallmentEditResult()
    data object CollectedLocked : InstallmentEditResult()
    data class ValidationError(val message: String) : InstallmentEditResult()
    data object NotFound : InstallmentEditResult()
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
    private val paymentCollectionDao = database.paymentCollectionDao()
    private val contractAuditLogDao = database.contractAuditLogDao()
    private val expenseDao = database.expenseDao()
    private val marketingOfferDao = database.marketingOfferDao()
    private val marketingLeadDao = database.marketingLeadDao()
    private val taskEventDao = database.taskEventDao()
    private val communicationTemplateDao = database.communicationTemplateDao()
    private val userAccountDao = database.userAccountDao()
    private val notificationLogDao = database.notificationLogDao()
    private val activityLogDao = database.activityLogDao()

    val properties: Flow<List<PropertyEntity>> = propertyDao.getAllProperties()
    val units: Flow<List<UnitEntity>> = unitDao.getAllUnits()
    val tenants: Flow<List<TenantEntity>> = tenantDao.getAllTenants()
    val customSchedules: Flow<List<CustomScheduleItemEntity>> = customScheduleDao.getAllSchedules()
    val payments: Flow<List<PaymentEntity>> = paymentDao.getAllPayments()
    val paymentCollections: Flow<List<PaymentCollectionEntity>> = paymentCollectionDao.getAllCollections()
    val contractAuditLogs: Flow<List<ContractAuditLogEntity>> = contractAuditLogDao.getAllLogs()
    val expenses: Flow<List<ExpenseEntity>> = expenseDao.getAllExpenses()
    val marketingOffers: Flow<List<MarketingOfferEntity>> = marketingOfferDao.getAllOffers()
    val marketingLeads: Flow<List<MarketingLeadEntity>> = marketingLeadDao.getAllLeads()
    val tasks: Flow<List<TaskEventEntity>> = taskEventDao.getAllTasks()
    val communicationTemplates: Flow<List<CommunicationTemplateEntity>> = communicationTemplateDao.getAllTemplates()
    val userAccounts: Flow<List<UserAccountEntity>> = userAccountDao.getAllUsers()
    val notificationLogs: Flow<List<NotificationLogEntity>> = notificationLogDao.getVisibleLogs()
    val activityLogs: Flow<List<ActivityLogEntity>> = activityLogDao.getAllActivityLogs()
    val companySettings: Flow<CompanySettings> = settingsDataStore.settingsFlow

    private suspend fun recordActivity(
        operationType: ActivityOperationType,
        entityType: String,
        entityId: Long,
        title: String,
        summary: String,
        beforeSnapshotJson: String = "",
        afterSnapshotJson: String = "",
        isUndoable: Boolean = true,
        nonUndoableReason: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return activityLogDao.insert(
            ActivityLogEntity(
                actionUid = UUID.randomUUID().toString(),
                operationType = operationType.name,
                entityType = entityType,
                entityId = entityId,
                title = title,
                summary = summary,
                beforeSnapshotJson = beforeSnapshotJson,
                afterSnapshotJson = afterSnapshotJson,
                isUndoable = isUndoable,
                nonUndoableReason = nonUndoableReason,
                createdAt = nowMillis
            )
        )
    }

    suspend fun savePropertyWithUnits(
        property: PropertyEntity,
        autoGenerateUnits: Boolean = property.id == 0L,
        defaultRentAmount: Double = 0.0,
        defaultRentBasis: RentBasis = RentBasis.ANNUAL
    ): PropertySaveResult {
        return database.withTransaction {
            val isCreate = property.id == 0L
            val beforeProperty = if (!isCreate) propertyDao.getPropertyById(property.id) else null
            val normalizedProperty = property.copy(
                name = property.name.trim(),
                location = property.location.trim(),
                floorsCount = property.floorsCount.coerceIn(1, 200),
                expectedUnitsCount = property.expectedUnitsCount.coerceIn(1, 2000)
            )
            val savedPropId = if (normalizedProperty.id == 0L) {
                propertyDao.insertProperty(normalizedProperty)
            } else {
                propertyDao.updateProperty(normalizedProperty)
                normalizedProperty.id
            }

            val existingBeforeIds = if (autoGenerateUnits) {
                unitDao.getUnitsForPropertyOnce(savedPropId).map { it.id }.toHashSet()
            } else {
                emptySet()
            }
            var generatedCount = 0
            val generatedUnitIds = mutableListOf<Long>()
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
                    unitDao.getUnitsForPropertyOnce(savedPropId)
                        .filter { it.id !in existingBeforeIds }
                        .forEach { generatedUnitIds.add(it.id) }
                }
            }

            if (isCreate) {
                val afterObj = org.json.JSONObject().apply {
                    put("propertyId", savedPropId)
                    put("unitIds", UndoActivitySnapshotCodec.longListToArray(generatedUnitIds))
                }
                recordActivity(
                    operationType = ActivityOperationType.PROPERTY_CREATE,
                    entityType = ActivityEntityType.PROPERTY,
                    entityId = savedPropId,
                    title = "إضافة عقار: ${normalizedProperty.name}",
                    summary = if (generatedCount > 0) "توليد $generatedCount وحدة" else normalizedProperty.location,
                    afterSnapshotJson = afterObj.toString()
                )
            } else if (beforeProperty != null) {
                val beforeObj = org.json.JSONObject().apply {
                    put("property", UndoActivitySnapshotCodec.propertyToJson(beforeProperty))
                    put("generatedUnitIds", UndoActivitySnapshotCodec.longListToArray(generatedUnitIds))
                }
                recordActivity(
                    operationType = ActivityOperationType.PROPERTY_UPDATE,
                    entityType = ActivityEntityType.PROPERTY,
                    entityId = savedPropId,
                    title = "تعديل عقار: ${normalizedProperty.name}",
                    summary = normalizedProperty.location,
                    beforeSnapshotJson = beforeObj.toString()
                )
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
        database.withTransaction {
            val fresh = propertyDao.getPropertyById(property.id) ?: return@withTransaction
            val now = System.currentTimeMillis()
            val propUnits = unitDao.getUnitsForPropertyOnce(fresh.id)
            val unitIds = propUnits.map { it.id }.toSet()
            val allActiveTenants = tenantDao.getAllTenantsOnce()
            val linkedTenants = allActiveTenants.filter { t ->
                t.propertyId == fresh.id || (t.unitId != null && t.unitId in unitIds)
            }
            val tenantIds = linkedTenants.map { it.id }.toSet()
            val customSchedules = linkedTenants.flatMap { customScheduleDao.getSchedulesForTenant(it.id) }
            val allActivePayments = paymentDao.getAllPaymentsOnce()
            val linkedPayments = allActivePayments.filter { p ->
                p.propertyId == fresh.id ||
                    (p.unitId != null && p.unitId in unitIds) ||
                    (p.tenantId != null && p.tenantId in tenantIds)
            }
            val linkedCollections = linkedPayments.flatMap { paymentCollectionDao.getCollectionsForPaymentOnce(it.id) }
            val linkedExpenses = expenseDao.getAllExpensesOnce().filter { e ->
                e.propertyId == fresh.id || (e.unitId != null && e.unitId in unitIds)
            }
            val linkedOffers = marketingOfferDao.getAllOffers().let {
                // Use raw DAO helper or filter all active offers
                emptyList<MarketingOfferEntity>()
            }
            val activeOffers = linkedExpenses.let {
                // Collect active offers cleanly
                val allOffersRaw = database.openHelper.readableDatabase
                emptyList<MarketingOfferEntity>()
            }
            // Wait: use propertyDao / unitDao / direct query on offerDao! Let's add getAllOffersOnce or collect properly.
            // Let's keep it clean: fetch offers safely via marketingOfferDao
            val allOffers = getAllActiveOffersOnce()
            val propOffers = allOffers.filter { o ->
                o.propertyId == fresh.id || (o.unitId != null && o.unitId in unitIds)
            }

            val beforeObj = org.json.JSONObject().apply {
                put("property", UndoActivitySnapshotCodec.propertyToJson(fresh))
                put("units", org.json.JSONArray().apply { propUnits.forEach { put(UndoActivitySnapshotCodec.unitToJson(it)) } })
                put("tenants", org.json.JSONArray().apply { linkedTenants.forEach { put(UndoActivitySnapshotCodec.tenantToJson(it)) } })
                put("customSchedules", org.json.JSONArray().apply { customSchedules.forEach { put(UndoActivitySnapshotCodec.customScheduleToJson(it)) } })
                put("payments", org.json.JSONArray().apply { linkedPayments.forEach { put(UndoActivitySnapshotCodec.paymentToJson(it)) } })
                put("paymentCollections", org.json.JSONArray().apply { linkedCollections.forEach { put(UndoActivitySnapshotCodec.collectionToJson(it)) } })
                put("expenses", org.json.JSONArray().apply { linkedExpenses.forEach { put(UndoActivitySnapshotCodec.expenseToJson(it)) } })
                put("offers", org.json.JSONArray().apply { propOffers.forEach { put(UndoActivitySnapshotCodec.offerToJson(it)) } })
            }

            linkedCollections.forEach { col ->
                paymentCollectionDao.updateCollection(
                    col.copy(
                        isDeleted = true,
                        deletedAtMillis = now,
                        receiptNumber = "DEL_${col.id}_${now}_${col.receiptNumber}"
                    )
                )
            }
            linkedPayments.forEach { pay ->
                paymentDao.updatePayment(
                    pay.copy(
                        isDeleted = true,
                        deletedAtMillis = now,
                        scheduleUid = pay.scheduleUid?.let { "DEL_${pay.id}_${now}_$it" }
                    )
                )
            }
            linkedTenants.forEach { t ->
                tenantDao.updateTenant(t.copy(isDeleted = true, deletedAtMillis = now))
            }
            propUnits.forEach { u ->
                unitDao.updateUnit(u.copy(isDeleted = true, deletedAtMillis = now))
            }
            linkedExpenses.forEach { e ->
                expenseDao.updateExpense(e.copy(isDeleted = true, deletedAtMillis = now))
            }
            propOffers.forEach { o ->
                marketingOfferDao.updateOffer(o.copy(isDeleted = true, deletedAtMillis = now))
            }
            propertyDao.updateProperty(fresh.copy(isDeleted = true, deletedAtMillis = now))

            recordActivity(
                operationType = ActivityOperationType.PROPERTY_DELETE,
                entityType = ActivityEntityType.PROPERTY,
                entityId = fresh.id,
                title = "حذف عقار: ${fresh.name}",
                summary = "شمل ${propUnits.size} وحدة و ${linkedTenants.size} مستأجر",
                beforeSnapshotJson = beforeObj.toString(),
                nowMillis = now
            )
        }
    }

    private suspend fun getAllActiveOffersOnce(): List<MarketingOfferEntity> =
        marketingOfferDao.getAllOffersRawOnce().filter { !it.isDeleted }

    suspend fun saveUnitChecked(unit: UnitEntity): UnitSaveResult {
        return database.withTransaction {
            val isCreate = unit.id == 0L
            val beforeUnit = if (!isCreate) unitDao.getUnitById(unit.id) else null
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
                val savedId = if (normalizedUnit.id == 0L) {
                    unitDao.insertUnit(normalizedUnit)
                } else {
                    unitDao.updateUnit(normalizedUnit)
                    normalizedUnit.id
                }
                val propName = propertyDao.getPropertyById(normalizedUnit.propertyId)?.name.orEmpty()
                if (isCreate) {
                    val afterObj = org.json.JSONObject().apply { put("unitId", savedId) }
                    recordActivity(
                        operationType = ActivityOperationType.UNIT_CREATE,
                        entityType = ActivityEntityType.UNIT,
                        entityId = savedId,
                        title = "إضافة وحدة: $cleanedNumber",
                        summary = propName,
                        afterSnapshotJson = afterObj.toString()
                    )
                } else if (beforeUnit != null) {
                    recordActivity(
                        operationType = ActivityOperationType.UNIT_UPDATE,
                        entityType = ActivityEntityType.UNIT,
                        entityId = savedId,
                        title = "تعديل وحدة: $cleanedNumber",
                        summary = propName,
                        beforeSnapshotJson = UndoActivitySnapshotCodec.unitToJson(beforeUnit).toString()
                    )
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
        database.withTransaction {
            val before = unitDao.getUnitById(unitId) ?: return@withTransaction
            if (before.status != newStatus.name) {
                unitDao.updateUnitStatus(unitId, newStatus.name)
                recordActivity(
                    operationType = ActivityOperationType.UNIT_STATUS_CHANGE,
                    entityType = ActivityEntityType.UNIT,
                    entityId = unitId,
                    title = "تغيير حالة الوحدة ${before.unitNumber}",
                    summary = "من ${before.statusEnum.arabicLabel} إلى ${newStatus.arabicLabel}",
                    beforeSnapshotJson = UndoActivitySnapshotCodec.unitToJson(before).toString()
                )
            }
        }
    }

    suspend fun deleteUnit(unit: UnitEntity) {
        database.withTransaction {
            val fresh = unitDao.getUnitById(unit.id) ?: return@withTransaction
            val now = System.currentTimeMillis()
            val affectedTenants = tenantDao.getAllTenantsOnce().filter { it.unitId == fresh.id }
            val unitExpenses = expenseDao.getAllExpensesOnce().filter { it.unitId == fresh.id }
            val unitOffers = getAllActiveOffersOnce().filter { it.unitId == fresh.id }

            val beforeObj = org.json.JSONObject().apply {
                put("unit", UndoActivitySnapshotCodec.unitToJson(fresh))
                put("tenants", org.json.JSONArray().apply { affectedTenants.forEach { put(UndoActivitySnapshotCodec.tenantToJson(it)) } })
                put("expenses", org.json.JSONArray().apply { unitExpenses.forEach { put(UndoActivitySnapshotCodec.expenseToJson(it)) } })
                put("offers", org.json.JSONArray().apply { unitOffers.forEach { put(UndoActivitySnapshotCodec.offerToJson(it)) } })
            }

            affectedTenants.forEach { t ->
                tenantDao.updateTenant(
                    t.copy(
                        unitId = null,
                        isActive = false
                    )
                )
            }
            unitExpenses.forEach { e ->
                expenseDao.updateExpense(e.copy(isDeleted = true, deletedAtMillis = now))
            }
            unitOffers.forEach { o ->
                marketingOfferDao.updateOffer(o.copy(isDeleted = true, deletedAtMillis = now))
            }
            unitDao.updateUnit(fresh.copy(isDeleted = true, deletedAtMillis = now))

            recordActivity(
                operationType = ActivityOperationType.UNIT_DELETE,
                entityType = ActivityEntityType.UNIT,
                entityId = fresh.id,
                title = "حذف وحدة: ${fresh.unitNumber}",
                summary = "مصروفات مرتبطة: ${unitExpenses.size}",
                beforeSnapshotJson = beforeObj.toString(),
                nowMillis = now
            )
        }
    }

    suspend fun refreshAllPaymentStatuses(nowMillis: Long = System.currentTimeMillis()): Int {
        return database.withTransaction {
            val allPayments = paymentDao.getAllPaymentsOnce()
            var updatedCount = 0
            for (payment in allPayments) {
                if (payment.isCancelled || payment.isPaidInFull) continue
                val computed = PaymentScheduleEngine.evaluateForEntity(payment, nowMillis)
                if (computed.name != payment.status) {
                    paymentDao.updatePayment(payment.copy(status = computed.name))
                    updatedCount++
                }
            }
            updatedCount
        }
    }

    suspend fun saveTenantChecked(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialSchedulePayments: Boolean,
        plannedInstallmentsOverride: List<PlannedInstallment>? = null,
        rentInputMode: RentInputMode? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): TenantSaveResult {
        return database.withTransaction {
            val existingTenants = tenantDao.getAllTenantsOnce()
            val duplicate = LeadAndTenantDedupHelper.findDuplicateTenant(
                primaryPhone = tenant.primaryPhone,
                secondaryPhone = tenant.secondaryPhone,
                nationalIdNumber = tenant.nationalIdNumber,
                existingTenants = existingTenants,
                excludeTenantId = tenant.id
            )
            if (duplicate != null) {
                TenantSaveResult.DuplicateTenant(duplicate.first, duplicate.second)
            } else {
                val savedId = saveTenantWithSchedule(
                    tenant = tenant,
                    customItems = customItems,
                    generateInitialSchedulePayments = generateInitialSchedulePayments,
                    plannedInstallmentsOverride = plannedInstallmentsOverride,
                    rentInputMode = rentInputMode,
                    nowMillis = nowMillis
                )
                TenantSaveResult.Success(savedId)
            }
        }
    }

    suspend fun saveTenantWithSchedule(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialSchedulePayments: Boolean,
        plannedInstallmentsOverride: List<PlannedInstallment>? = null,
        rentInputMode: RentInputMode? = null,
        nowMillis: Long = System.currentTimeMillis()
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
            val effectiveUnit = resolvedUnitId?.let { unitDao.getUnitById(it) }
            val resolvedPropertyId = tenant.propertyId ?: effectiveUnit?.propertyId
            val property = resolvedPropertyId?.let { propertyDao.getPropertyById(it) }

            val prevUnitSnapshot = previousTenant?.unitId?.let { unitDao.getUnitById(it) }
            val targetUnitBeforeSnapshot = effectiveUnit
            val prevCustomSchedulesSnapshot = if (previousTenant != null) customScheduleDao.getSchedulesForTenant(previousTenant.id) else emptyList()
            val prevPaymentsSnapshot = if (previousTenant != null) paymentDao.getPaymentsForTenantOnce(previousTenant.id) else emptyList()

            val activeVersion = (previousTenant?.contractVersion ?: tenant.contractVersion).coerceAtLeast(1)
            val resolvedMode = rentInputMode ?: if (tenant.totalContractRent > 0.0) {
                RentInputMode.TOTAL_CONTRACT
            } else {
                RentInputMode.PER_INSTALLMENT
            }

            val draftTenant = tenant.copy(
                unitId = resolvedUnitId,
                propertyId = resolvedPropertyId,
                contractVersion = activeVersion
            )

            val computedPlan = plannedInstallmentsOverride ?: PaymentScheduleEngine.generatePlanForTenant(
                tenant = draftTenant,
                customItems = customItems,
                rentInputMode = resolvedMode
            )
            val resolvedTotalRent = when {
                draftTenant.totalContractRent > 0.0 -> MoneyMath.round(draftTenant.totalContractRent)
                computedPlan.isNotEmpty() -> MoneyMath.round(computedPlan.sumOf { it.amount })
                else -> 0.0
            }
            val resolvedInstallmentsCount = when {
                computedPlan.isNotEmpty() -> computedPlan.size
                draftTenant.installmentsCount > 0 -> draftTenant.installmentsCount
                else -> 0
            }
            val effectiveTenant = draftTenant.copy(
                totalContractRent = resolvedTotalRent,
                installmentsCount = resolvedInstallmentsCount
            )

            if (previousTenant?.unitId != null && (previousTenant.unitId != effectiveTenant.unitId || !effectiveTenant.isActive)) {
                val prevUnit = unitDao.getUnitById(previousTenant.unitId)
                if (prevUnit != null && prevUnit.statusEnum == UnitStatus.OCCUPIED) {
                    unitDao.updateUnitStatus(previousTenant.unitId, UnitStatus.VACANT.name)
                }
            }

            val savedId = if (effectiveTenant.id == 0L) {
                tenantDao.insertTenant(effectiveTenant)
            } else {
                tenantDao.updateTenant(effectiveTenant)
                effectiveTenant.id
            }

            if (effectiveTenant.unitId != null && effectiveTenant.isActive) {
                val target = unitDao.getUnitById(effectiveTenant.unitId)
                if (target != null && target.statusEnum != UnitStatus.NOT_ELIGIBLE) {
                    unitDao.updateUnitStatus(effectiveTenant.unitId, UnitStatus.OCCUPIED.name)
                }
            }

            customScheduleDao.deleteForTenant(savedId)
            if (effectiveTenant.cycleEnum == PaymentCycle.CUSTOM && customItems.isNotEmpty()) {
                customScheduleDao.insertAll(
                    customItems.mapIndexed { idx, item ->
                        CustomScheduleItemEntity(
                            tenantId = savedId,
                            dueDateMillis = SaudiCalendar.startOfDay(item.dueDateMillis),
                            amount = MoneyMath.round(item.amount),
                            label = item.label.ifBlank { "دفعة مجدولة ${idx + 1}" },
                            installmentIndex = idx + 1
                        )
                    }
                )
            }

            if (generateInitialSchedulePayments) {
                val propName = property?.name ?: ""
                val unitNum = effectiveUnit?.unitNumber ?: ""
                val finalPlan = plannedInstallmentsOverride?.mapIndexed { idx, p ->
                    val num = idx + 1
                    p.copy(
                        installmentNumber = num,
                        installmentsTotal = plannedInstallmentsOverride.size,
                        scheduleUid = PaymentScheduleEngine.buildScheduleUid(savedId, activeVersion, num)
                    )
                } ?: PaymentScheduleEngine.generatePlanForTenant(
                    tenant = effectiveTenant.copy(id = savedId),
                    customItems = customItems,
                    rentInputMode = resolvedMode
                )

                if (tenant.id == 0L) {
                    val toInsert = mutableListOf<PaymentEntity>()
                    if (effectiveTenant.brokerageFee > 0.0) {
                        val feeStatus = PaymentScheduleEngine.evaluatePaymentStatus(
                            amount = effectiveTenant.brokerageFee,
                            paidAmount = 0.0,
                            dueDateMillis = effectiveTenant.leaseStartMillis,
                            isCancelled = false,
                            nowMillis = nowMillis
                        )
                        toInsert.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("FEE"),
                                tenantId = savedId,
                                tenantNameSnapshot = effectiveTenant.fullName,
                                propertyId = resolvedPropertyId,
                                propertyNameSnapshot = propName,
                                unitId = effectiveTenant.unitId,
                                unitNumberSnapshot = unitNum,
                                category = PaymentCategory.BROKERAGE_FEE.name,
                                amount = MoneyMath.round(effectiveTenant.brokerageFee),
                                dueDateMillis = effectiveTenant.leaseStartMillis,
                                status = feeStatus.name,
                                notes = "عمولة السعي / الوساطة للعقد",
                                scheduleUid = PaymentScheduleEngine.buildFeeUid(
                                    savedId,
                                    activeVersion,
                                    PaymentCategory.BROKERAGE_FEE
                                ),
                                contractVersion = activeVersion
                            )
                        )
                    }

                    finalPlan.forEach { item ->
                        if (item.amount > 0.0) {
                            val status = PaymentScheduleEngine.evaluatePaymentStatus(
                                amount = item.amount,
                                paidAmount = 0.0,
                                dueDateMillis = item.dueDateMillis,
                                isCancelled = false,
                                nowMillis = nowMillis
                            )
                            toInsert.add(
                                PaymentEntity(
                                    receiptNumber = generateReceiptNumber("RNT-${item.installmentNumber}"),
                                    tenantId = savedId,
                                    tenantNameSnapshot = effectiveTenant.fullName,
                                    propertyId = resolvedPropertyId,
                                    propertyNameSnapshot = propName,
                                    unitId = effectiveTenant.unitId,
                                    unitNumberSnapshot = unitNum,
                                    category = item.category.name,
                                    amount = item.amount,
                                    dueDateMillis = item.dueDateMillis,
                                    status = status.name,
                                    notes = item.label,
                                    scheduleUid = item.scheduleUid,
                                    installmentNumber = item.installmentNumber,
                                    installmentsTotal = item.installmentsTotal,
                                    paidAmount = 0.0,
                                    isManuallyEdited = plannedInstallmentsOverride != null,
                                    contractVersion = activeVersion
                                )
                            )
                        }
                    }

                    if (toInsert.isNotEmpty()) {
                        paymentDao.insertPaymentsIgnore(toInsert)
                    }

                    contractAuditLogDao.insertLog(
                        ContractAuditLogEntity(
                            tenantId = savedId,
                            contractVersion = activeVersion,
                            actionType = "CONTRACT_CREATED",
                            summary = "إنشاء عقد المستأجر ${effectiveTenant.fullName} وتوليد ${finalPlan.size} دفعة مجدولة",
                            createdAt = nowMillis
                        )
                    )
                } else {
                    val todayStart = SaudiCalendar.startOfDay(nowMillis)
                    val existingPayments = paymentDao.getPaymentsForTenantOnce(savedId)

                    // Soft-delete ONLY future uncollected, uncancelled, non-manual RENT installments so Undo stays lossless
                    val toDelete = existingPayments.filter { p ->
                        p.categoryEnum == PaymentCategory.RENT &&
                            !p.isCancelled &&
                            !p.hasCollections &&
                            p.statusEnum != PaymentStatus.PAID &&
                            p.statusEnum != PaymentStatus.PARTIALLY_PAID &&
                            !p.isManuallyEdited &&
                            SaudiCalendar.startOfDay(p.dueDateMillis) >= todayStart
                    }
                    toDelete.forEach { p ->
                        paymentDao.updatePayment(
                            p.copy(
                                isDeleted = true,
                                deletedAtMillis = nowMillis,
                                scheduleUid = p.scheduleUid?.let { "DEL_${p.id}_${nowMillis}_$it" }
                            )
                        )
                    }

                    val preserved = paymentDao.getPaymentsForTenantOnce(savedId)
                    val preservedRent = preserved.filter { it.categoryEnum == PaymentCategory.RENT && !it.isCancelled }
                    val preservedUids = preserved.mapNotNull { it.scheduleUid }.toHashSet()
                    val preservedDayEpochs = preservedRent.map { SaudiCalendar.dayEpoch(it.dueDateMillis) }.toHashSet()
                    val hasCollectedHistory = preservedRent.any {
                        it.hasCollections || it.statusEnum == PaymentStatus.PAID || it.statusEnum == PaymentStatus.PARTIALLY_PAID
                    }
                    val maxPreservedCollectedDay = preservedRent
                        .filter { it.hasCollections || it.statusEnum == PaymentStatus.PAID || it.statusEnum == PaymentStatus.PARTIALLY_PAID }
                        .maxOfOrNull { SaudiCalendar.startOfDay(it.dueDateMillis) }
                        ?: Long.MIN_VALUE

                    val toInsert = mutableListOf<PaymentEntity>()
                    finalPlan.forEach { item ->
                        if (item.amount <= 0.0) return@forEach
                        val itemDayEpoch = SaudiCalendar.dayEpoch(item.dueDateMillis)
                        val itemDayStart = SaudiCalendar.startOfDay(item.dueDateMillis)
                        if (item.scheduleUid in preservedUids) return@forEach
                        if (itemDayEpoch in preservedDayEpochs) return@forEach
                        if (hasCollectedHistory && itemDayStart <= maxPreservedCollectedDay) return@forEach

                        val status = PaymentScheduleEngine.evaluatePaymentStatus(
                            amount = item.amount,
                            paidAmount = 0.0,
                            dueDateMillis = item.dueDateMillis,
                            isCancelled = false,
                            nowMillis = nowMillis
                        )
                        toInsert.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("RNT-${item.installmentNumber}"),
                                tenantId = savedId,
                                tenantNameSnapshot = effectiveTenant.fullName,
                                propertyId = resolvedPropertyId,
                                propertyNameSnapshot = propName,
                                unitId = effectiveTenant.unitId,
                                unitNumberSnapshot = unitNum,
                                category = item.category.name,
                                amount = item.amount,
                                dueDateMillis = item.dueDateMillis,
                                status = status.name,
                                notes = item.label,
                                scheduleUid = item.scheduleUid,
                                installmentNumber = item.installmentNumber,
                                installmentsTotal = item.installmentsTotal,
                                paidAmount = 0.0,
                                isManuallyEdited = plannedInstallmentsOverride != null,
                                contractVersion = activeVersion
                            )
                        )
                    }

                    if (toInsert.isNotEmpty()) {
                        paymentDao.insertPaymentsIgnore(toInsert)
                    }

                    contractAuditLogDao.insertLog(
                        ContractAuditLogEntity(
                            tenantId = savedId,
                            contractVersion = activeVersion,
                            actionType = "CONTRACT_EDITED",
                            summary = "تعديل العقد (حفظ ${preservedRent.size} دفعة محصلة/سابقة، تحديث ${toInsert.size} دفعة مستقبلية)",
                            createdAt = nowMillis
                        )
                    )
                }
            } else if (previousTenant != null && (
                    previousTenant.rentAmount != effectiveTenant.rentAmount ||
                        previousTenant.leaseStartMillis != effectiveTenant.leaseStartMillis ||
                        previousTenant.leaseEndMillis != effectiveTenant.leaseEndMillis ||
                        previousTenant.paymentCycle != effectiveTenant.paymentCycle
                    )
            ) {
                contractAuditLogDao.insertLog(
                    ContractAuditLogEntity(
                        tenantId = savedId,
                        contractVersion = activeVersion,
                        actionType = "CONTRACT_EDITED",
                        summary = "تحديث بيانات عقد المستأجر ${effectiveTenant.fullName}",
                        createdAt = nowMillis
                    )
                )
            }

            if (previousTenant == null) {
                val createdPaymentIds = paymentDao.getPaymentsForTenantOnce(savedId).map { it.id }
                val beforeObj = org.json.JSONObject().apply {
                    put("unitBefore", targetUnitBeforeSnapshot?.let { UndoActivitySnapshotCodec.unitToJson(it) } ?: org.json.JSONObject.NULL)
                }
                val afterObj = org.json.JSONObject().apply {
                    put("tenantId", savedId)
                    put("paymentIds", UndoActivitySnapshotCodec.longListToArray(createdPaymentIds))
                }
                recordActivity(
                    operationType = ActivityOperationType.TENANT_CREATE,
                    entityType = ActivityEntityType.TENANT,
                    entityId = savedId,
                    title = "إضافة مستأجر: ${effectiveTenant.fullName}",
                    summary = listOfNotNull(
                        property?.name?.takeIf { it.isNotBlank() },
                        effectiveUnit?.unitNumber?.let { "وحدة $it" }
                    ).joinToString(" • ").ifBlank { "${createdPaymentIds.size} دفعة" },
                    beforeSnapshotJson = beforeObj.toString(),
                    afterSnapshotJson = afterObj.toString(),
                    nowMillis = nowMillis
                )
            } else {
                val prevPaymentIds = prevPaymentsSnapshot.map { it.id }.toHashSet()
                val insertedPaymentIds = paymentDao.getPaymentsForTenantOnce(savedId)
                    .map { it.id }
                    .filter { it !in prevPaymentIds }
                val beforeObj = org.json.JSONObject().apply {
                    put("tenant", UndoActivitySnapshotCodec.tenantToJson(previousTenant))
                    put("prevUnit", prevUnitSnapshot?.let { UndoActivitySnapshotCodec.unitToJson(it) } ?: org.json.JSONObject.NULL)
                    put("targetUnitBefore", targetUnitBeforeSnapshot?.let { UndoActivitySnapshotCodec.unitToJson(it) } ?: org.json.JSONObject.NULL)
                    put("customSchedules", org.json.JSONArray().apply { prevCustomSchedulesSnapshot.forEach { put(UndoActivitySnapshotCodec.customScheduleToJson(it)) } })
                    put("payments", org.json.JSONArray().apply { prevPaymentsSnapshot.forEach { put(UndoActivitySnapshotCodec.paymentToJson(it)) } })
                }
                val afterObj = org.json.JSONObject().apply {
                    put("insertedPaymentIds", UndoActivitySnapshotCodec.longListToArray(insertedPaymentIds))
                }
                recordActivity(
                    operationType = ActivityOperationType.TENANT_UPDATE,
                    entityType = ActivityEntityType.TENANT,
                    entityId = savedId,
                    title = "تعديل مستأجر: ${effectiveTenant.fullName}",
                    summary = "تحديث البيانات / العقد",
                    beforeSnapshotJson = beforeObj.toString(),
                    afterSnapshotJson = afterObj.toString(),
                    nowMillis = nowMillis
                )
            }

            savedId
        }
    }

    suspend fun renewTenantContract(
        tenant: TenantEntity,
        newEndMillis: Long,
        newRentAmount: Double,
        nowMillis: Long = System.currentTimeMillis(),
        firstDueDateMillis: Long? = null,
        cycleOverride: PaymentCycle? = null,
        rentInputMode: RentInputMode = RentInputMode.PER_INSTALLMENT
    ) {
        database.withTransaction {
            val freshTenant = tenantDao.getTenantById(tenant.id) ?: tenant
            val prevPaymentIds = paymentDao.getPaymentsForTenantOnce(freshTenant.id).map { it.id }.toHashSet()
            val nextVersion = freshTenant.contractVersion.coerceAtLeast(1) + 1
            val resolvedCycle = cycleOverride ?: freshTenant.cycleEnum
            val oldEndDay = SaudiCalendar.startOfDay(freshTenant.leaseEndMillis)
            val todayDay = SaudiCalendar.startOfDay(nowMillis)
            val renewalStart = if (oldEndDay <= SaudiCalendar.startOfDay(newEndMillis) &&
                SaudiCalendar.daysBetween(oldEndDay, todayDay) <= 60
            ) {
                oldEndDay
            } else {
                todayDay
            }
            val effectiveFirstDue = firstDueDateMillis?.let { SaudiCalendar.startOfDay(it) } ?: renewalStart

            val unit = freshTenant.unitId?.let { unitDao.getUnitById(it) }
            val resolvedPropId = freshTenant.propertyId ?: unit?.propertyId
            val property = resolvedPropId?.let { propertyDao.getPropertyById(it) }

            val renewalPlan = PaymentScheduleEngine.generateInstallmentPlan(
                tenantId = freshTenant.id,
                contractVersion = nextVersion,
                leaseStartMillis = renewalStart,
                leaseEndMillis = newEndMillis,
                firstDueDateMillis = effectiveFirstDue,
                cycle = resolvedCycle,
                rentAmount = newRentAmount,
                totalContractRent = if (rentInputMode == RentInputMode.TOTAL_CONTRACT) newRentAmount else 0.0,
                rentInputMode = rentInputMode
            )

            val updated = freshTenant.copy(
                leaseEndMillis = newEndMillis,
                rentAmount = newRentAmount,
                paymentCycle = resolvedCycle.name,
                isActive = true,
                evictionReason = "",
                evictedAtMillis = null,
                contractVersion = nextVersion,
                installmentsCount = renewalPlan.size.coerceAtLeast(freshTenant.installmentsCount)
            )
            tenantDao.updateTenant(updated)

            freshTenant.unitId?.let { unitId ->
                val target = unitDao.getUnitById(unitId)
                if (target != null && target.statusEnum != UnitStatus.NOT_ELIGIBLE) {
                    unitDao.updateUnitStatus(unitId, UnitStatus.OCCUPIED.name)
                }
            }

            if (renewalPlan.isNotEmpty()) {
                val propName = property?.name ?: ""
                val unitNum = unit?.unitNumber ?: ""
                val renewalPayments = renewalPlan.filter { it.amount > 0.0 }.map { item ->
                    val status = PaymentScheduleEngine.evaluatePaymentStatus(
                        amount = item.amount,
                        paidAmount = 0.0,
                        dueDateMillis = item.dueDateMillis,
                        isCancelled = false,
                        nowMillis = nowMillis
                    )
                    PaymentEntity(
                        receiptNumber = generateReceiptNumber("RNW-${item.installmentNumber}"),
                        tenantId = freshTenant.id,
                        tenantNameSnapshot = freshTenant.fullName,
                        propertyId = resolvedPropId,
                        propertyNameSnapshot = propName,
                        unitId = freshTenant.unitId,
                        unitNumberSnapshot = unitNum,
                        category = item.category.name,
                        amount = item.amount,
                        dueDateMillis = item.dueDateMillis,
                        status = status.name,
                        notes = "تجديد v$nextVersion • ${item.label}",
                        scheduleUid = item.scheduleUid,
                        installmentNumber = item.installmentNumber,
                        installmentsTotal = item.installmentsTotal,
                        paidAmount = 0.0,
                        contractVersion = nextVersion
                    )
                }
                if (renewalPayments.isNotEmpty()) {
                    paymentDao.insertPaymentsIgnore(renewalPayments)
                }
            }

            contractAuditLogDao.insertLog(
                ContractAuditLogEntity(
                    tenantId = freshTenant.id,
                    contractVersion = nextVersion,
                    actionType = "CONTRACT_RENEWED",
                    summary = "تجديد العقد (النسخة $nextVersion) وتوليد ${renewalPlan.size} دفعة جديدة حتى ${Formatters.formatDate(newEndMillis)}",
                    createdAt = nowMillis
                )
            )

            val newPaymentIds = paymentDao.getPaymentsForTenantOnce(freshTenant.id)
                .map { it.id }
                .filter { it !in prevPaymentIds }
            val beforeObj = org.json.JSONObject().apply {
                put("tenant", UndoActivitySnapshotCodec.tenantToJson(freshTenant))
                put("unitBefore", unit?.let { UndoActivitySnapshotCodec.unitToJson(it) } ?: org.json.JSONObject.NULL)
            }
            val afterObj = org.json.JSONObject().apply {
                put("newPaymentIds", UndoActivitySnapshotCodec.longListToArray(newPaymentIds))
            }
            recordActivity(
                operationType = ActivityOperationType.TENANT_RENEW,
                entityType = ActivityEntityType.TENANT,
                entityId = freshTenant.id,
                title = "تجديد عقد: ${freshTenant.fullName}",
                summary = "تمديد حتى ${Formatters.formatDate(newEndMillis)} (${renewalPlan.size} دفعة)",
                beforeSnapshotJson = beforeObj.toString(),
                afterSnapshotJson = afterObj.toString(),
                nowMillis = nowMillis
            )
        }
    }

    suspend fun deleteTenant(tenant: TenantEntity) {
        database.withTransaction {
            val fresh = tenantDao.getTenantById(tenant.id) ?: return@withTransaction
            val now = System.currentTimeMillis()
            val unitBefore = fresh.unitId?.let { unitDao.getUnitById(it) }
            val customSchedules = customScheduleDao.getSchedulesForTenant(fresh.id)
            val payments = paymentDao.getPaymentsForTenantOnce(fresh.id)
            val collections = paymentCollectionDao.getCollectionsForTenantOnce(fresh.id)

            val beforeObj = org.json.JSONObject().apply {
                put("tenant", UndoActivitySnapshotCodec.tenantToJson(fresh))
                put("unitBefore", unitBefore?.let { UndoActivitySnapshotCodec.unitToJson(it) } ?: org.json.JSONObject.NULL)
                put("customSchedules", org.json.JSONArray().apply { customSchedules.forEach { put(UndoActivitySnapshotCodec.customScheduleToJson(it)) } })
                put("payments", org.json.JSONArray().apply { payments.forEach { put(UndoActivitySnapshotCodec.paymentToJson(it)) } })
                put("paymentCollections", org.json.JSONArray().apply { collections.forEach { put(UndoActivitySnapshotCodec.collectionToJson(it)) } })
            }

            if (unitBefore != null && unitBefore.statusEnum == UnitStatus.OCCUPIED) {
                unitDao.updateUnitStatus(unitBefore.id, UnitStatus.VACANT.name)
            }
            collections.forEach { col ->
                paymentCollectionDao.updateCollection(
                    col.copy(
                        isDeleted = true,
                        deletedAtMillis = now,
                        receiptNumber = "DEL_${col.id}_${now}_${col.receiptNumber}"
                    )
                )
            }
            payments.forEach { p ->
                paymentDao.updatePayment(
                    p.copy(
                        isDeleted = true,
                        deletedAtMillis = now,
                        scheduleUid = p.scheduleUid?.let { "DEL_${p.id}_${now}_$it" }
                    )
                )
            }
            tenantDao.updateTenant(fresh.copy(isDeleted = true, deletedAtMillis = now))

            recordActivity(
                operationType = ActivityOperationType.TENANT_DELETE,
                entityType = ActivityEntityType.TENANT,
                entityId = fresh.id,
                title = "حذف مستأجر: ${fresh.fullName}",
                summary = "شمل ${payments.size} دفعة مالية",
                beforeSnapshotJson = beforeObj.toString(),
                nowMillis = now
            )
        }
    }

    suspend fun vacateTenantUnit(
        tenant: TenantEntity,
        reason: String,
        applyCancellationFee: Boolean,
        evictionMillis: Long = System.currentTimeMillis()
    ) {
        database.withTransaction {
            val fresh = tenantDao.getTenantById(tenant.id) ?: tenant
            val unitBefore = fresh.unitId?.let { unitDao.getUnitById(it) }
            if (unitBefore != null && unitBefore.statusEnum == UnitStatus.OCCUPIED) {
                unitDao.updateUnitStatus(unitBefore.id, UnitStatus.VACANT.name)
            }
            val cleanedReason = reason.trim()
            tenantDao.updateTenant(
                fresh.copy(
                    isActive = false,
                    evictionReason = cleanedReason,
                    evictedAtMillis = evictionMillis
                )
            )

            val prevPaymentIds = paymentDao.getPaymentsForTenantOnce(fresh.id).map { it.id }.toHashSet()
            // Mark future uncollected installments as CANCELLED (preserving all receipts & paid/partial/past-due rows)
            val evictionDay = SaudiCalendar.startOfDay(evictionMillis)
            val tenantPayments = paymentDao.getPaymentsForTenantOnce(fresh.id)
            val cancelledPaymentsBefore = mutableListOf<PaymentEntity>()
            var cancelledCount = 0
            tenantPayments.forEach { p ->
                val isSettledOrCollected = p.isCancelled ||
                    p.hasCollections ||
                    p.statusEnum == PaymentStatus.PAID ||
                    p.statusEnum == PaymentStatus.PARTIALLY_PAID
                if (!isSettledOrCollected && SaudiCalendar.startOfDay(p.dueDateMillis) > evictionDay) {
                    cancelledPaymentsBefore.add(p)
                    val cancelNote = if (cleanedReason.isNotBlank()) {
                        "ملغاة لإنهاء العقد ($cleanedReason)"
                    } else {
                        "ملغاة لإنهاء العقد"
                    }
                    paymentDao.updatePayment(
                        p.copy(
                            status = PaymentStatus.CANCELLED.name,
                            cancelledAtMillis = evictionMillis,
                            notes = listOf(p.notes, cancelNote).filter { it.isNotBlank() }.joinToString(" • ")
                        )
                    )
                    cancelledCount++
                }
            }

            if (applyCancellationFee && fresh.earlyCancellationFee > 0.0) {
                val unit = fresh.unitId?.let { unitDao.getUnitById(it) }
                val property = (fresh.propertyId ?: unit?.propertyId)?.let { propertyDao.getPropertyById(it) }
                val feeStatus = PaymentScheduleEngine.evaluatePaymentStatus(
                    amount = fresh.earlyCancellationFee,
                    paidAmount = 0.0,
                    dueDateMillis = evictionMillis,
                    isCancelled = false,
                    nowMillis = evictionMillis
                )
                paymentDao.insertPaymentIgnore(
                    PaymentEntity(
                        receiptNumber = generateReceiptNumber("PEN"),
                        tenantId = fresh.id,
                        tenantNameSnapshot = fresh.fullName,
                        propertyId = fresh.propertyId ?: unit?.propertyId,
                        propertyNameSnapshot = property?.name ?: "",
                        unitId = fresh.unitId,
                        unitNumberSnapshot = unit?.unitNumber ?: "",
                        category = PaymentCategory.CANCELLATION_FEE.name,
                        amount = MoneyMath.round(fresh.earlyCancellationFee),
                        dueDateMillis = evictionMillis,
                        status = feeStatus.name,
                        notes = if (cleanedReason.isNotBlank()) "رسوم إلغاء مبكر - سبب الإخلاء: $cleanedReason" else "شرط جزائي / رسوم إلغاء مبكر للعقد",
                        scheduleUid = "${PaymentScheduleEngine.buildFeeUid(fresh.id, fresh.contractVersion.coerceAtLeast(1), PaymentCategory.CANCELLATION_FEE)}_$evictionMillis",
                        contractVersion = fresh.contractVersion.coerceAtLeast(1)
                    )
                )
            }

            contractAuditLogDao.insertLog(
                ContractAuditLogEntity(
                    tenantId = fresh.id,
                    contractVersion = fresh.contractVersion.coerceAtLeast(1),
                    actionType = "CONTRACT_TERMINATED",
                    summary = "إخلاء وإنهاء العقد (${cleanedReason.ifBlank { "بدون سبب" }}) • إلغاء $cancelledCount دفعة مستقبلية غير محصلة",
                    createdAt = evictionMillis
                )
            )

            val penaltyPaymentId = paymentDao.getPaymentsForTenantOnce(fresh.id)
                .firstOrNull { it.id !in prevPaymentIds }?.id
            val beforeObj = org.json.JSONObject().apply {
                put("tenant", UndoActivitySnapshotCodec.tenantToJson(fresh))
                put("unitBefore", unitBefore?.let { UndoActivitySnapshotCodec.unitToJson(it) } ?: org.json.JSONObject.NULL)
                put("cancelledPayments", org.json.JSONArray().apply { cancelledPaymentsBefore.forEach { put(UndoActivitySnapshotCodec.paymentToJson(it)) } })
            }
            val afterObj = org.json.JSONObject().apply {
                put("penaltyPaymentId", penaltyPaymentId ?: org.json.JSONObject.NULL)
            }
            recordActivity(
                operationType = ActivityOperationType.TENANT_VACATE,
                entityType = ActivityEntityType.TENANT,
                entityId = fresh.id,
                title = "إخلاء وحدة: ${fresh.fullName}",
                summary = cleanedReason.ifBlank { "إلغاء $cancelledCount دفعة مستقبلية" },
                beforeSnapshotJson = beforeObj.toString(),
                afterSnapshotJson = afterObj.toString(),
                nowMillis = evictionMillis
            )
        }
    }

    suspend fun terminateContractWithPenalty(
        tenant: TenantEntity,
        applyCancellationFee: Boolean
    ) = vacateTenantUnit(tenant, "", applyCancellationFee)

    suspend fun recordPaymentCollection(
        paymentId: Long,
        amount: Double,
        method: PaymentMethod,
        collectedAtMillis: Long = System.currentTimeMillis(),
        notes: String = "",
        allowOverpayment: Boolean = false
    ): PaymentCollectionResult {
        return database.withTransaction {
            val payment = paymentDao.getPaymentById(paymentId)
                ?: return@withTransaction PaymentCollectionResult.NotFound
            if (payment.isCancelled) {
                return@withTransaction PaymentCollectionResult.CancelledBlocked
            }
            val amountHalalas = MoneyMath.toHalalas(amount)
            if (amountHalalas <= 0L) {
                return@withTransaction PaymentCollectionResult.ValidationError("يجب أن يكون مبلغ التحصيل أكبر من صفر")
            }
            val remaining = payment.effectiveRemainingAmount
            val remainingHalalas = MoneyMath.toHalalas(remaining)
            if (payment.isPaidInFull || remainingHalalas <= 0L) {
                return@withTransaction PaymentCollectionResult.OverpaymentBlocked(0.0)
            }
            if (!allowOverpayment && amountHalalas > remainingHalalas) {
                return@withTransaction PaymentCollectionResult.OverpaymentBlocked(remaining)
            }

            val collectedAmount = MoneyMath.fromHalalas(amountHalalas)
            val newPaidAmount = MoneyMath.add(payment.effectivePaidAmount, collectedAmount)
            val effectiveTargetAmount = if (allowOverpayment && MoneyMath.toHalalas(newPaidAmount) > MoneyMath.toHalalas(payment.amount)) {
                newPaidAmount
            } else {
                payment.amount
            }
            val boundedPaid = if (allowOverpayment) newPaidAmount else newPaidAmount.coerceAtMost(effectiveTargetAmount)
            val newStatus = PaymentScheduleEngine.evaluatePaymentStatus(
                amount = effectiveTargetAmount,
                paidAmount = boundedPaid,
                dueDateMillis = payment.dueDateMillis,
                isCancelled = false,
                nowMillis = collectedAtMillis
            )
            val updatedPayment = payment.copy(
                amount = effectiveTargetAmount,
                paidAmount = boundedPaid,
                status = newStatus.name,
                paymentMethod = method.name,
                paidDateMillis = if (newStatus == PaymentStatus.PAID) collectedAtMillis else payment.paidDateMillis ?: collectedAtMillis
            )
            paymentDao.updatePayment(updatedPayment)

            val receiptNo = generateReceiptNumber("COL")
            val collectionId = paymentCollectionDao.insertCollection(
                PaymentCollectionEntity(
                    paymentId = payment.id,
                    receiptNumber = receiptNo,
                    tenantId = payment.tenantId,
                    propertyId = payment.propertyId,
                    unitId = payment.unitId,
                    amount = collectedAmount,
                    paymentMethod = method.name,
                    collectedAtMillis = collectedAtMillis,
                    notes = notes.trim()
                )
            )

            val afterObj = org.json.JSONObject().apply {
                put("collectionId", collectionId)
                put("paymentId", payment.id)
            }
            recordActivity(
                operationType = ActivityOperationType.PAYMENT_COLLECT,
                entityType = ActivityEntityType.PAYMENT,
                entityId = payment.id,
                title = "تحصيل دفعة: ${payment.tenantNameSnapshot}",
                summary = "$receiptNo • ${Formatters.formatCurrency(collectedAmount)}",
                beforeSnapshotJson = UndoActivitySnapshotCodec.paymentToJson(payment).toString(),
                afterSnapshotJson = afterObj.toString(),
                nowMillis = collectedAtMillis
            )

            PaymentCollectionResult.Success(
                collectionId = collectionId,
                receiptNumber = receiptNo,
                updatedPayment = updatedPayment
            )
        }
    }

    suspend fun editSingleInstallment(
        paymentId: Long,
        newDueDateMillis: Long,
        newAmount: Double,
        newNotes: String,
        nowMillis: Long = System.currentTimeMillis()
    ): InstallmentEditResult {
        return database.withTransaction {
            val existing = paymentDao.getPaymentById(paymentId)
                ?: return@withTransaction InstallmentEditResult.NotFound
            if (existing.hasCollections || existing.statusEnum == PaymentStatus.PAID || existing.statusEnum == PaymentStatus.PARTIALLY_PAID || existing.isCancelled) {
                return@withTransaction InstallmentEditResult.CollectedLocked
            }
            if (MoneyMath.toHalalas(newAmount) <= 0L) {
                return@withTransaction InstallmentEditResult.ValidationError("يجب أن يكون مبلغ الدفعة أكبر من صفر")
            }
            val normalizedAmount = MoneyMath.round(newAmount)
            val newStatus = PaymentScheduleEngine.evaluatePaymentStatus(
                amount = normalizedAmount,
                paidAmount = existing.effectivePaidAmount,
                dueDateMillis = newDueDateMillis,
                isCancelled = false,
                nowMillis = nowMillis
            )
            paymentDao.updatePayment(
                existing.copy(
                    dueDateMillis = newDueDateMillis,
                    amount = normalizedAmount,
                    notes = newNotes.trim(),
                    status = newStatus.name,
                    isManuallyEdited = true
                )
            )
            recordActivity(
                operationType = ActivityOperationType.PAYMENT_UPDATE,
                entityType = ActivityEntityType.PAYMENT,
                entityId = existing.id,
                title = "تعديل دفعة: ${existing.tenantNameSnapshot}",
                summary = "${Formatters.formatCurrency(normalizedAmount)} • ${Formatters.formatDate(newDueDateMillis)}",
                beforeSnapshotJson = UndoActivitySnapshotCodec.paymentToJson(existing).toString(),
                nowMillis = nowMillis
            )
            InstallmentEditResult.Success
        }
    }

    suspend fun cancelInstallment(
        paymentId: Long,
        reason: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return database.withTransaction {
            val existing = paymentDao.getPaymentById(paymentId) ?: return@withTransaction false
            if (existing.hasCollections || existing.statusEnum == PaymentStatus.PAID || existing.statusEnum == PaymentStatus.PARTIALLY_PAID || existing.isCancelled) {
                return@withTransaction false
            }
            val noteSuffix = if (reason.isNotBlank()) "ملغاة: ${reason.trim()}" else "تم إلغاء الدفعة"
            paymentDao.updatePayment(
                existing.copy(
                    status = PaymentStatus.CANCELLED.name,
                    cancelledAtMillis = nowMillis,
                    isManuallyEdited = true,
                    notes = listOf(existing.notes, noteSuffix).filter { it.isNotBlank() }.joinToString(" • ")
                )
            )
            recordActivity(
                operationType = ActivityOperationType.INSTALLMENT_CANCEL,
                entityType = ActivityEntityType.PAYMENT,
                entityId = existing.id,
                title = "إلغاء دفعة مجدولة: ${existing.tenantNameSnapshot}",
                summary = reason.trim().ifBlank { existing.receiptNumber },
                beforeSnapshotJson = UndoActivitySnapshotCodec.paymentToJson(existing).toString(),
                nowMillis = nowMillis
            )
            true
        }
    }

    suspend fun addFutureInstallment(
        tenant: TenantEntity,
        dueDateMillis: Long,
        amount: Double,
        category: PaymentCategory = PaymentCategory.RENT,
        notes: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return database.withTransaction {
            val unit = tenant.unitId?.let { unitDao.getUnitById(it) }
            val propId = tenant.propertyId ?: unit?.propertyId
            val property = propId?.let { propertyDao.getPropertyById(it) }
            val existing = paymentDao.getPaymentsForTenantOnce(tenant.id)
            val nextNum = (existing.maxOfOrNull { it.installmentNumber } ?: 0) + 1
            val roundedAmount = MoneyMath.round(amount.coerceAtLeast(0.0))
            val evaluatedStatus = PaymentScheduleEngine.evaluatePaymentStatus(
                amount = roundedAmount,
                paidAmount = 0.0,
                dueDateMillis = dueDateMillis,
                isCancelled = false,
                nowMillis = nowMillis
            )
            val savedId = paymentDao.insertPayment(
                PaymentEntity(
                    receiptNumber = generateReceiptNumber("ADD"),
                    tenantId = tenant.id,
                    tenantNameSnapshot = tenant.fullName,
                    propertyId = propId,
                    propertyNameSnapshot = property?.name ?: "",
                    unitId = tenant.unitId,
                    unitNumberSnapshot = unit?.unitNumber ?: "",
                    category = category.name,
                    amount = roundedAmount,
                    dueDateMillis = dueDateMillis,
                    status = evaluatedStatus.name,
                    notes = notes.trim().ifBlank { "دفعة مضافة يدوياً" },
                    scheduleUid = "manual_${tenant.id}_${UUID.randomUUID().toString().take(8)}",
                    installmentNumber = nextNum,
                    installmentsTotal = nextNum,
                    isManuallyEdited = true,
                    contractVersion = tenant.contractVersion.coerceAtLeast(1)
                )
            )
            val afterObj = org.json.JSONObject().apply {
                put("paymentId", savedId)
                put("collectionIds", org.json.JSONArray())
            }
            recordActivity(
                operationType = ActivityOperationType.PAYMENT_CREATE,
                entityType = ActivityEntityType.PAYMENT,
                entityId = savedId,
                title = "إضافة دفعة: ${tenant.fullName}",
                summary = Formatters.formatCurrency(roundedAmount),
                afterSnapshotJson = afterObj.toString(),
                nowMillis = nowMillis
            )
            savedId
        }
    }

    suspend fun savePayment(payment: PaymentEntity, nowMillis: Long = System.currentTimeMillis()): Long {
        return database.withTransaction {
            val isCreate = payment.id == 0L
            val beforePayment = if (!isCreate) paymentDao.getPaymentById(payment.id) else null
            val initialPaid = when {
                payment.isCancelled -> 0.0
                payment.statusEnum == PaymentStatus.PAID && payment.paidAmount <= 0.0 -> MoneyMath.round(payment.amount)
                else -> MoneyMath.round(payment.paidAmount.coerceIn(0.0, payment.amount.coerceAtLeast(0.0)))
            }
            val resolvedStatus = if (payment.isCancelled) {
                PaymentStatus.CANCELLED
            } else {
                PaymentScheduleEngine.evaluatePaymentStatus(
                    amount = payment.amount,
                    paidAmount = initialPaid,
                    dueDateMillis = payment.dueDateMillis,
                    isCancelled = false,
                    nowMillis = nowMillis
                )
            }
            val resolvedPaidDate = if (resolvedStatus == PaymentStatus.PAID || resolvedStatus == PaymentStatus.PARTIALLY_PAID) {
                payment.paidDateMillis ?: nowMillis
            } else {
                null
            }
            val normalized = payment.copy(
                receiptNumber = payment.receiptNumber.ifBlank { generateReceiptNumber("REC") },
                amount = MoneyMath.round(payment.amount.coerceAtLeast(0.0)),
                paidAmount = initialPaid,
                status = resolvedStatus.name,
                paidDateMillis = resolvedPaidDate
            )
            val savedId = if (normalized.id == 0L) {
                paymentDao.insertPayment(normalized)
            } else {
                paymentDao.updatePayment(normalized)
                normalized.id
            }
            val createdCollectionIds = mutableListOf<Long>()
            if (initialPaid > 0.0 && paymentCollectionDao.getCollectionsForPaymentOnce(savedId).isEmpty()) {
                val cid = paymentCollectionDao.insertCollection(
                    PaymentCollectionEntity(
                        paymentId = savedId,
                        receiptNumber = normalized.receiptNumber.ifBlank { generateReceiptNumber("COL") },
                        tenantId = normalized.tenantId,
                        propertyId = normalized.propertyId,
                        unitId = normalized.unitId,
                        amount = initialPaid,
                        paymentMethod = normalized.paymentMethod,
                        collectedAtMillis = resolvedPaidDate ?: nowMillis,
                        notes = normalized.notes.ifBlank { "تحصيل مسجل" }
                    )
                )
                createdCollectionIds.add(cid)
            }
            if (isCreate) {
                val afterObj = org.json.JSONObject().apply {
                    put("paymentId", savedId)
                    put("collectionIds", UndoActivitySnapshotCodec.longListToArray(createdCollectionIds))
                }
                recordActivity(
                    operationType = ActivityOperationType.PAYMENT_CREATE,
                    entityType = ActivityEntityType.PAYMENT,
                    entityId = savedId,
                    title = "سند مالي: ${normalized.tenantNameSnapshot}",
                    summary = "${normalized.receiptNumber} • ${Formatters.formatCurrency(normalized.amount)}",
                    afterSnapshotJson = afterObj.toString(),
                    nowMillis = nowMillis
                )
            } else if (beforePayment != null) {
                recordActivity(
                    operationType = ActivityOperationType.PAYMENT_UPDATE,
                    entityType = ActivityEntityType.PAYMENT,
                    entityId = savedId,
                    title = "تعديل سند: ${normalized.tenantNameSnapshot}",
                    summary = "${normalized.receiptNumber} • ${Formatters.formatCurrency(normalized.amount)}",
                    beforeSnapshotJson = UndoActivitySnapshotCodec.paymentToJson(beforePayment).toString(),
                    nowMillis = nowMillis
                )
            }
            savedId
        }
    }

    suspend fun markPaymentPaid(payment: PaymentEntity) {
        if (payment.id == 0L) {
            savePayment(
                payment.copy(
                    status = PaymentStatus.PAID.name,
                    paidAmount = payment.amount,
                    paidDateMillis = System.currentTimeMillis()
                )
            )
            return
        }
        val remaining = payment.effectiveRemainingAmount
        if (remaining > 0.0 && !payment.isCancelled) {
            recordPaymentCollection(
                paymentId = payment.id,
                amount = remaining,
                method = payment.methodEnum,
                collectedAtMillis = System.currentTimeMillis(),
                notes = "سداد كامل للدفعة"
            )
        }
    }

    suspend fun deletePayment(payment: PaymentEntity) {
        database.withTransaction {
            val fresh = paymentDao.getPaymentById(payment.id) ?: return@withTransaction
            val now = System.currentTimeMillis()
            val collections = paymentCollectionDao.getCollectionsForPaymentOnce(fresh.id)
            val beforeObj = org.json.JSONObject().apply {
                put("payment", UndoActivitySnapshotCodec.paymentToJson(fresh))
                put("paymentCollections", org.json.JSONArray().apply { collections.forEach { put(UndoActivitySnapshotCodec.collectionToJson(it)) } })
            }
            collections.forEach { col ->
                paymentCollectionDao.updateCollection(
                    col.copy(
                        isDeleted = true,
                        deletedAtMillis = now,
                        receiptNumber = "DEL_${col.id}_${now}_${col.receiptNumber}"
                    )
                )
            }
            paymentDao.updatePayment(
                fresh.copy(
                    isDeleted = true,
                    deletedAtMillis = now,
                    scheduleUid = fresh.scheduleUid?.let { "DEL_${fresh.id}_${now}_$it" }
                )
            )
            recordActivity(
                operationType = ActivityOperationType.PAYMENT_DELETE,
                entityType = ActivityEntityType.PAYMENT,
                entityId = fresh.id,
                title = "حذف دفعة: ${fresh.tenantNameSnapshot}",
                summary = "${fresh.receiptNumber} • ${Formatters.formatCurrency(fresh.amount)}",
                beforeSnapshotJson = beforeObj.toString(),
                nowMillis = now
            )
        }
    }

    suspend fun saveExpense(expense: ExpenseEntity): Long {
        return database.withTransaction {
            val isCreate = expense.id == 0L
            val before = if (!isCreate) expenseDao.getExpenseByIdRaw(expense.id)?.takeIf { !it.isDeleted } else null
            val savedId = if (isCreate) {
                expenseDao.insertExpense(expense)
            } else {
                expenseDao.updateExpense(expense)
                expense.id
            }
            if (isCreate) {
                val afterObj = org.json.JSONObject().apply { put("expenseId", savedId) }
                recordActivity(
                    operationType = ActivityOperationType.EXPENSE_CREATE,
                    entityType = ActivityEntityType.EXPENSE,
                    entityId = savedId,
                    title = "إضافة مصروف: ${expense.title}",
                    summary = Formatters.formatCurrency(expense.amount),
                    afterSnapshotJson = afterObj.toString()
                )
            } else if (before != null) {
                recordActivity(
                    operationType = ActivityOperationType.EXPENSE_UPDATE,
                    entityType = ActivityEntityType.EXPENSE,
                    entityId = savedId,
                    title = "تعديل مصروف: ${expense.title}",
                    summary = Formatters.formatCurrency(expense.amount),
                    beforeSnapshotJson = UndoActivitySnapshotCodec.expenseToJson(before).toString()
                )
            }
            savedId
        }
    }

    suspend fun markExpensePaid(expense: ExpenseEntity) {
        database.withTransaction {
            val fresh = expenseDao.getExpenseByIdRaw(expense.id)?.takeIf { !it.isDeleted } ?: return@withTransaction
            if (fresh.status != ExpenseStatus.PAID.name) {
                expenseDao.updateExpense(fresh.copy(status = ExpenseStatus.PAID.name))
                recordActivity(
                    operationType = ActivityOperationType.EXPENSE_MARK_PAID,
                    entityType = ActivityEntityType.EXPENSE,
                    entityId = fresh.id,
                    title = "سداد مصروف: ${fresh.title}",
                    summary = Formatters.formatCurrency(fresh.amount),
                    beforeSnapshotJson = UndoActivitySnapshotCodec.expenseToJson(fresh).toString()
                )
            }
        }
    }

    suspend fun deleteExpense(expense: ExpenseEntity) {
        database.withTransaction {
            val fresh = expenseDao.getExpenseByIdRaw(expense.id)?.takeIf { !it.isDeleted } ?: return@withTransaction
            val now = System.currentTimeMillis()
            val beforeJson = UndoActivitySnapshotCodec.expenseToJson(fresh).toString()
            expenseDao.updateExpense(fresh.copy(isDeleted = true, deletedAtMillis = now))
            recordActivity(
                operationType = ActivityOperationType.EXPENSE_DELETE,
                entityType = ActivityEntityType.EXPENSE,
                entityId = fresh.id,
                title = "حذف مصروف: ${fresh.title}",
                summary = Formatters.formatCurrency(fresh.amount),
                beforeSnapshotJson = beforeJson,
                nowMillis = now
            )
        }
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
        database.withTransaction {
            val fresh = marketingOfferDao.getOfferByIdRaw(offer.id)?.takeIf { !it.isDeleted } ?: return@withTransaction
            val now = System.currentTimeMillis()
            val beforeJson = UndoActivitySnapshotCodec.offerToJson(fresh).toString()
            marketingOfferDao.updateOffer(fresh.copy(isDeleted = true, deletedAtMillis = now))
            recordActivity(
                operationType = ActivityOperationType.OFFER_DELETE,
                entityType = ActivityEntityType.MARKETING_OFFER,
                entityId = fresh.id,
                title = "حذف عرض تسويقي: ${fresh.title}",
                summary = fresh.propertyNameSnapshot,
                beforeSnapshotJson = beforeJson,
                nowMillis = now
            )
        }
    }

    // --- Marketing Leads & Conversion ---
    suspend fun saveMarketingLeadChecked(lead: MarketingLeadEntity): LeadSaveResult {
        val cleanedName = lead.fullName.trim()
        val cleanedPhone = lead.primaryPhone.trim()
        if (cleanedName.isBlank() || cleanedPhone.isBlank()) {
            return LeadSaveResult.ValidationError("يرجى إدخال اسم المهتم ورقم الجوال الأساسي")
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
                excludeLeadId = lead.id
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
                val now = System.currentTimeMillis()
                val beforeJson = UndoActivitySnapshotCodec.leadToJson(fresh).toString()
                marketingLeadDao.updateLead(fresh.copy(isDeleted = true, deletedAtMillis = now))
                recordActivity(
                    operationType = ActivityOperationType.LEAD_DELETE,
                    entityType = ActivityEntityType.MARKETING_LEAD,
                    entityId = fresh.id,
                    title = "حذف مهتم: ${fresh.fullName}",
                    summary = fresh.primaryPhone,
                    beforeSnapshotJson = beforeJson,
                    nowMillis = now
                )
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
        generateInitialSchedulePayments: Boolean = true
    ): LeadApprovalResult {
        val cleanedName = lead.fullName.trim()
        val cleanedPhone = lead.primaryPhone.trim()
        if (cleanedName.isBlank() || cleanedPhone.isBlank()) {
            return LeadApprovalResult.ValidationError("يرجى إدخال اسم المهتم ورقم الجوال الأساسي قبل الاعتماد")
        }
        if (leaseEndMillis <= leaseStartMillis) {
            return LeadApprovalResult.ValidationError("تاريخ نهاية العقد يجب أن يكون بعد تاريخ البداية")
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
                excludeLeadId = lead.id
            )
            if (duplicateLead != null) {
                return@withTransaction LeadApprovalResult.DuplicateLead(duplicateLead.first, duplicateLead.second)
            }

            val allTenants = tenantDao.getAllTenantsOnce()
            val duplicateTenant = LeadAndTenantDedupHelper.findDuplicateTenant(
                primaryPhone = cleanedPhone,
                secondaryPhone = lead.secondaryPhone,
                nationalIdNumber = lead.nationalIdNumber,
                existingTenants = allTenants
            )
            if (duplicateTenant != null) {
                return@withTransaction LeadApprovalResult.DuplicateTenant(duplicateTenant.first, duplicateTenant.second)
            }

            val resolvedUnitId = targetUnitId ?: existingDbLead?.unitId ?: lead.unitId
                ?: return@withTransaction LeadApprovalResult.ValidationError("يرجى تحديد الوحدة العقارية المطلوبة لاعتماد المهتم")

            val unit = unitDao.getUnitById(resolvedUnitId)
                ?: return@withTransaction LeadApprovalResult.UnitNotAvailable(null, "الوحدة المحددة غير موجودة")

            if (unit.statusEnum != UnitStatus.VACANT) {
                return@withTransaction LeadApprovalResult.UnitNotAvailable(
                    unit = unit,
                    reason = "لا يمكن اعتماد المهتم على الوحدة ${unit.unitNumber} لأن حالتها الحالية: ${unit.statusEnum.arabicLabel}"
                )
            }

            val property = propertyDao.getPropertyById(unit.propertyId)
            val finalRent = (rentAmountOverride ?: lead.proposedRentAmount)
                .takeIf { it > 0.0 } ?: unit.rentAmount.coerceAtLeast(0.0)
            val now = System.currentTimeMillis()
            val cleanedApprovalNote = approvalNote.trim()
            val combinedTenantNotes = listOfNotNull(
                lead.notes.trim().takeIf { it.isNotBlank() },
                cleanedApprovalNote.takeIf { it.isNotBlank() }?.let { "ملاحظة الاعتماد: $it" }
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
                    customItems.mapIndexed { idx, item ->
                        CustomScheduleItemEntity(
                            tenantId = savedTenantId,
                            dueDateMillis = SaudiCalendar.startOfDay(item.dueDateMillis),
                            amount = MoneyMath.round(item.amount),
                            label = item.label.ifBlank { "دفعة مجدولة ${idx + 1}" },
                            installmentIndex = idx + 1
                        )
                    }
                )
            }

            if (generateInitialSchedulePayments) {
                val propName = property?.name ?: ""
                val newPayments = mutableListOf<PaymentEntity>()
                if (newTenant.brokerageFee > 0.0) {
                    val feeStatus = PaymentScheduleEngine.evaluatePaymentStatus(
                        amount = newTenant.brokerageFee,
                        paidAmount = 0.0,
                        dueDateMillis = leaseStartMillis,
                        isCancelled = false,
                        nowMillis = now
                    )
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
                            amount = MoneyMath.round(newTenant.brokerageFee),
                            dueDateMillis = leaseStartMillis,
                            status = feeStatus.name,
                            notes = "عمولة السعي / الوساطة للعقد",
                            scheduleUid = PaymentScheduleEngine.buildFeeUid(
                                savedTenantId,
                                1,
                                PaymentCategory.BROKERAGE_FEE
                            ),
                            contractVersion = 1
                        )
                    )
                }

                val plan = PaymentScheduleEngine.generateInstallmentPlan(
                    tenantId = savedTenantId,
                    contractVersion = 1,
                    leaseStartMillis = leaseStartMillis,
                    leaseEndMillis = leaseEndMillis,
                    cycle = paymentCycle,
                    rentAmount = finalRent,
                    rentInputMode = RentInputMode.PER_INSTALLMENT,
                    customItems = customItems
                )
                plan.forEach { item ->
                    if (item.amount > 0.0) {
                        val st = PaymentScheduleEngine.evaluatePaymentStatus(
                            amount = item.amount,
                            paidAmount = 0.0,
                            dueDateMillis = item.dueDateMillis,
                            isCancelled = false,
                            nowMillis = now
                        )
                        newPayments.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("RNT-${item.installmentNumber}"),
                                tenantId = savedTenantId,
                                tenantNameSnapshot = newTenant.fullName,
                                propertyId = unit.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = unit.id,
                                unitNumberSnapshot = unit.unitNumber,
                                category = item.category.name,
                                amount = item.amount,
                                dueDateMillis = item.dueDateMillis,
                                status = st.name,
                                notes = item.label,
                                scheduleUid = item.scheduleUid,
                                installmentNumber = item.installmentNumber,
                                installmentsTotal = item.installmentsTotal,
                                paidAmount = 0.0,
                                contractVersion = 1
                            )
                        )
                    }
                }
                if (newPayments.isNotEmpty()) {
                    paymentDao.insertPaymentsIgnore(newPayments)
                }
                contractAuditLogDao.insertLog(
                    ContractAuditLogEntity(
                        tenantId = savedTenantId,
                        contractVersion = 1,
                        actionType = "CONTRACT_CREATED",
                        summary = "اعتماد المهتم ${newTenant.fullName} وتوليد ${plan.size} دفعة مجدولة",
                        createdAt = now
                    )
                )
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
        return database.withTransaction {
            val isCreate = task.id == 0L
            val before = if (!isCreate) taskEventDao.getTaskByIdRaw(task.id)?.takeIf { !it.isDeleted } else null
            val savedId = if (isCreate) {
                taskEventDao.insertTask(task)
            } else {
                taskEventDao.updateTask(task)
                task.id
            }
            if (isCreate) {
                val afterObj = org.json.JSONObject().apply { put("taskId", savedId) }
                recordActivity(
                    operationType = ActivityOperationType.TASK_CREATE,
                    entityType = ActivityEntityType.TASK,
                    entityId = savedId,
                    title = "إضافة مهمة: ${task.title}",
                    summary = Formatters.formatDate(task.dueDateMillis),
                    afterSnapshotJson = afterObj.toString()
                )
            } else if (before != null) {
                recordActivity(
                    operationType = ActivityOperationType.TASK_UPDATE,
                    entityType = ActivityEntityType.TASK,
                    entityId = savedId,
                    title = "تعديل مهمة: ${task.title}",
                    summary = Formatters.formatDate(task.dueDateMillis),
                    beforeSnapshotJson = UndoActivitySnapshotCodec.taskToJson(before).toString()
                )
            }
            savedId
        }
    }

    suspend fun toggleTaskCompleted(task: TaskEventEntity) {
        database.withTransaction {
            val fresh = taskEventDao.getTaskByIdRaw(task.id)?.takeIf { !it.isDeleted } ?: return@withTransaction
            val nextDone = !fresh.isCompleted
            taskEventDao.updateTask(fresh.copy(isCompleted = nextDone))
            recordActivity(
                operationType = ActivityOperationType.TASK_TOGGLE,
                entityType = ActivityEntityType.TASK,
                entityId = fresh.id,
                title = if (nextDone) "إنجاز مهمة: ${fresh.title}" else "إعادة فتح مهمة: ${fresh.title}",
                summary = Formatters.formatDate(fresh.dueDateMillis),
                beforeSnapshotJson = UndoActivitySnapshotCodec.taskToJson(fresh).toString()
            )
        }
    }

    suspend fun deleteTask(task: TaskEventEntity) {
        database.withTransaction {
            val fresh = taskEventDao.getTaskByIdRaw(task.id)?.takeIf { !it.isDeleted } ?: return@withTransaction
            val now = System.currentTimeMillis()
            val beforeJson = UndoActivitySnapshotCodec.taskToJson(fresh).toString()
            taskEventDao.updateTask(fresh.copy(isDeleted = true, deletedAtMillis = now))
            recordActivity(
                operationType = ActivityOperationType.TASK_DELETE,
                entityType = ActivityEntityType.TASK,
                entityId = fresh.id,
                title = "حذف مهمة: ${fresh.title}",
                summary = Formatters.formatDate(fresh.dueDateMillis),
                beforeSnapshotJson = beforeJson,
                nowMillis = now
            )
        }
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
        database.withTransaction {
            val fresh = communicationTemplateDao.getTemplateByIdRaw(template.id)?.takeIf { !it.isDeleted } ?: return@withTransaction
            val now = System.currentTimeMillis()
            val beforeJson = UndoActivitySnapshotCodec.templateToJson(fresh).toString()
            communicationTemplateDao.updateTemplate(fresh.copy(isDeleted = true, deletedAtMillis = now))
            recordActivity(
                operationType = ActivityOperationType.TEMPLATE_DELETE,
                entityType = ActivityEntityType.TEMPLATE,
                entityId = fresh.id,
                title = "حذف قالب: ${fresh.title}",
                summary = fresh.categoryEnum.arabicLabel,
                beforeSnapshotJson = beforeJson,
                nowMillis = now
            )
        }
    }

    suspend fun seedDefaultTemplatesIfEmpty() {
        if (communicationTemplateDao.getTemplateCount() > 0) return
        communicationTemplateDao.insertTemplates(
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
        )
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
        database.withTransaction {
            val fresh = userAccountDao.getUserByIdRaw(user.id)?.takeIf { !it.isDeleted } ?: return@withTransaction
            val now = System.currentTimeMillis()
            val beforeJson = UndoActivitySnapshotCodec.userAccountToJson(fresh).toString()
            userAccountDao.updateUser(fresh.copy(isCurrent = false, isDeleted = true, deletedAtMillis = now))
            recordActivity(
                operationType = ActivityOperationType.USER_DELETE,
                entityType = ActivityEntityType.USER_ACCOUNT,
                entityId = fresh.id,
                title = "حذف مستخدم: ${fresh.fullName}",
                summary = fresh.roleEnum.arabicLabel,
                beforeSnapshotJson = beforeJson,
                nowMillis = now
            )
        }
    }

    suspend fun undoActivityLog(logId: Long): UndoActivityResult {
        return database.withTransaction {
            val log = activityLogDao.getById(logId) ?: return@withTransaction UndoActivityResult.NotFound
            if (log.isUndone) return@withTransaction UndoActivityResult.AlreadyUndone
            if (!log.isUndoable || log.operationEnum == ActivityOperationType.UNDO_ACTION) {
                return@withTransaction UndoActivityResult.NotUndoable(
                    log.nonUndoableReason.ifBlank { "هذا النشاط غير قابل للتراجع" }
                )
            }

            val newerLogs = activityLogDao.getNewerActiveLogsForEntity(log.id, log.entityType, log.entityId)
            if (newerLogs.isNotEmpty()) {
                return@withTransaction UndoActivityResult.ConflictBlocked(
                    "يوجد نشاط أحدث مرتبط بنفس السجل (${newerLogs.first().title})، تراجع عنه أولاً"
                )
            }

            val now = System.currentTimeMillis()
            when (log.operationEnum) {
                ActivityOperationType.PROPERTY_CREATE -> {
                    val obj = org.json.JSONObject(log.afterSnapshotJson)
                    val propId = obj.getLong("propertyId")
                    val unitIds = UndoActivitySnapshotCodec.jsonArrayToLongList(obj.optJSONArray("unitIds")).toSet()
                    val prop = propertyDao.getPropertyById(propId)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("العقار غير موجود أو محذوف بالفعل")
                    val activeUnits = unitDao.getUnitsForPropertyOnce(propId)
                    val extraUnitsAdded = activeUnits.any { it.id !in unitIds }
                    if (extraUnitsAdded) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("تمت إضافة وحدات جديدة داخل العقار بعد إنشائه")
                    }
                    val activeTenants = tenantDao.getAllTenantsOnce().any { it.propertyId == propId || (it.unitId != null && it.unitId in unitIds) }
                    if (activeTenants) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("العقار مرتبط بمستأجرين نشطين حالياً")
                    }
                    val activePayments = paymentDao.getAllPaymentsOnce().any { it.propertyId == propId || (it.unitId != null && it.unitId in unitIds) }
                    val activeExpenses = expenseDao.getAllExpensesOnce().any { it.propertyId == propId || (it.unitId != null && it.unitId in unitIds) }
                    if (activePayments || activeExpenses) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("العقار مرتبط بسندات مالية أو مصروفات حالية")
                    }
                    activeUnits.forEach { u ->
                        unitDao.updateUnit(u.copy(isDeleted = true, deletedAtMillis = now))
                    }
                    propertyDao.updateProperty(prop.copy(isDeleted = true, deletedAtMillis = now))
                }

                ActivityOperationType.PROPERTY_UPDATE -> {
                    val obj = org.json.JSONObject(log.beforeSnapshotJson)
                    val beforeProp = UndoActivitySnapshotCodec.jsonToProperty(obj.getJSONObject("property"))
                    val generatedIds = UndoActivitySnapshotCodec.jsonArrayToLongList(obj.optJSONArray("generatedUnitIds"))
                    propertyDao.getPropertyById(beforeProp.id)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("العقار غير موجود أو محذوف")
                    if (generatedIds.isNotEmpty()) {
                        val activeTenantsOnGenerated = tenantDao.getAllTenantsOnce().any { it.unitId in generatedIds }
                        if (activeTenantsOnGenerated) {
                            return@withTransaction UndoActivityResult.ConflictBlocked("إحدى الوحدات المولدة أصبحت مؤجرة حالياً")
                        }
                        generatedIds.forEach { uid ->
                            unitDao.getUnitById(uid)?.let { u ->
                                unitDao.updateUnit(u.copy(isDeleted = true, deletedAtMillis = now))
                            }
                        }
                    }
                    propertyDao.updateProperty(beforeProp.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.PROPERTY_DELETE -> {
                    val obj = org.json.JSONObject(log.beforeSnapshotJson)
                    val prop = UndoActivitySnapshotCodec.jsonToProperty(obj.getJSONObject("property"))
                    val units = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("units"), UndoActivitySnapshotCodec::jsonToUnit)
                    val tenants = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("tenants"), UndoActivitySnapshotCodec::jsonToTenant)
                    val schedules = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("customSchedules"), UndoActivitySnapshotCodec::jsonToCustomSchedule)
                    val payments = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("payments"), UndoActivitySnapshotCodec::jsonToPayment)
                    val collections = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("paymentCollections"), UndoActivitySnapshotCodec::jsonToCollection)
                    val expenses = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("expenses"), UndoActivitySnapshotCodec::jsonToExpense)
                    val offers = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("offers"), UndoActivitySnapshotCodec::jsonToOffer)

                    val activeTenants = tenantDao.getAllTenantsOnce()
                    tenants.forEach { t ->
                        val dup = LeadAndTenantDedupHelper.findDuplicateTenant(
                            primaryPhone = t.primaryPhone,
                            secondaryPhone = t.secondaryPhone,
                            nationalIdNumber = t.nationalIdNumber,
                            existingTenants = activeTenants,
                            excludeTenantId = t.id
                        )
                        if (dup != null) {
                            return@withTransaction UndoActivityResult.ConflictBlocked(
                                "يوجد مستأجر نشط حالياً بنفس رقم الجوال أو الهوية (${dup.first.fullName})"
                            )
                        }
                    }

                    propertyDao.insertProperty(prop.copy(isDeleted = false, deletedAtMillis = null))
                    if (units.isNotEmpty()) {
                        unitDao.insertUnits(units.map { it.copy(isDeleted = false, deletedAtMillis = null) })
                    }
                    tenants.forEach { tenantDao.insertTenant(it.copy(isDeleted = false, deletedAtMillis = null)) }
                    if (schedules.isNotEmpty()) customScheduleDao.insertAll(schedules)
                    payments.forEach { p ->
                        val safeUid = p.scheduleUid?.let { uid ->
                            val collision = paymentDao.getPaymentByScheduleUidRaw(uid)
                            if (collision != null && collision.id != p.id) "${uid}_restored_${p.id}" else uid
                        }
                        paymentDao.insertPayment(p.copy(scheduleUid = safeUid, isDeleted = false, deletedAtMillis = null))
                    }
                    collections.forEach { c ->
                        paymentCollectionDao.insertCollection(c.copy(isDeleted = false, deletedAtMillis = null))
                    }
                    if (expenses.isNotEmpty()) {
                        expenseDao.insertExpenses(expenses.map { it.copy(isDeleted = false, deletedAtMillis = null) })
                    }
                    if (offers.isNotEmpty()) {
                        marketingOfferDao.insertOffers(offers.map { it.copy(isDeleted = false, deletedAtMillis = null) })
                    }
                }

                ActivityOperationType.UNIT_CREATE -> {
                    val obj = org.json.JSONObject(log.afterSnapshotJson)
                    val unitId = obj.getLong("unitId")
                    val unit = unitDao.getUnitById(unitId)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة غير موجودة أو محذوفة بالفعل")
                    val occupiedByTenant = tenantDao.getAllTenantsOnce().any { it.unitId == unitId && it.isActive }
                    if (occupiedByTenant || unit.statusEnum == UnitStatus.OCCUPIED) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة مؤجرة حالياً ولا يمكن التراجع عن إنشائها")
                    }
                    val linkedExpenses = expenseDao.getAllExpensesOnce().any { it.unitId == unitId }
                    val linkedPayments = paymentDao.getAllPaymentsOnce().any { it.unitId == unitId }
                    if (linkedExpenses || linkedPayments) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة مرتبطة بمصروفات أو دفعات مالية")
                    }
                    unitDao.updateUnit(unit.copy(isDeleted = true, deletedAtMillis = now))
                }

                ActivityOperationType.UNIT_UPDATE, ActivityOperationType.UNIT_STATUS_CHANGE -> {
                    val beforeUnit = UndoActivitySnapshotCodec.jsonToUnit(org.json.JSONObject(log.beforeSnapshotJson))
                    propertyDao.getPropertyById(beforeUnit.propertyId)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("العقار الأب محذوف")
                    val currentUnit = unitDao.getUnitById(beforeUnit.id)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة محذوفة")
                    if (beforeUnit.statusEnum != UnitStatus.OCCUPIED && currentUnit.statusEnum == UnitStatus.OCCUPIED) {
                        val hasActiveTenant = tenantDao.getAllTenantsOnce().any { it.unitId == beforeUnit.id && it.isActive }
                        if (hasActiveTenant) {
                            return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة مرتبطة بمستأجر نشط حالياً")
                        }
                    }
                    unitDao.updateUnit(beforeUnit.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.UNIT_DELETE -> {
                    val obj = org.json.JSONObject(log.beforeSnapshotJson)
                    val unit = UndoActivitySnapshotCodec.jsonToUnit(obj.getJSONObject("unit"))
                    val tenantsBefore = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("tenants"), UndoActivitySnapshotCodec::jsonToTenant)
                    val expensesBefore = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("expenses"), UndoActivitySnapshotCodec::jsonToExpense)
                    val offersBefore = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("offers"), UndoActivitySnapshotCodec::jsonToOffer)

                    propertyDao.getPropertyById(unit.propertyId)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("لا يمكن استعادة الوحدة لأن العقار الأب محذوف")
                    val dupNum = unitDao.getUnitsForPropertyOnce(unit.propertyId).any {
                        it.id != unit.id &&
                            UnitNumberingHelper.normalizeUnitKey(it.unitNumber) == UnitNumberingHelper.normalizeUnitKey(unit.unitNumber)
                    }
                    if (dupNum) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("توجد وحدة أخرى نشطة بنفس الرقم (${unit.unitNumber})")
                    }
                    tenantsBefore.forEach { t ->
                        val curr = tenantDao.getTenantById(t.id)
                        if (curr == null || (curr.unitId != null && curr.unitId != unit.id)) {
                            return@withTransaction UndoActivityResult.ConflictBlocked(
                                "تغيرت حالة المستأجر المرتبط (${t.fullName}) بعد الحذف"
                            )
                        }
                    }
                    unitDao.insertUnit(unit.copy(isDeleted = false, deletedAtMillis = null))
                    tenantsBefore.forEach { tenantDao.updateTenant(it.copy(isDeleted = false, deletedAtMillis = null)) }
                    if (expensesBefore.isNotEmpty()) {
                        expenseDao.insertExpenses(expensesBefore.map { it.copy(isDeleted = false, deletedAtMillis = null) })
                    }
                    if (offersBefore.isNotEmpty()) {
                        marketingOfferDao.insertOffers(offersBefore.map { it.copy(isDeleted = false, deletedAtMillis = null) })
                    }
                }

                ActivityOperationType.TENANT_CREATE -> {
                    val beforeObj = org.json.JSONObject(log.beforeSnapshotJson)
                    val afterObj = org.json.JSONObject(log.afterSnapshotJson)
                    val tenantId = afterObj.getLong("tenantId")
                    val paymentIds = UndoActivitySnapshotCodec.jsonArrayToLongList(afterObj.optJSONArray("paymentIds"))
                    val unitBefore = if (!beforeObj.isNull("unitBefore")) UndoActivitySnapshotCodec.jsonToUnit(beforeObj.getJSONObject("unitBefore")) else null

                    val tenant = tenantDao.getTenantById(tenantId)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("المستأجر محذوف بالفعل")
                    val currentPayments = paymentDao.getPaymentsForTenantOnce(tenantId)
                    if (currentPayments.any { it.hasCollections || it.isPaidInFull || it.isManuallyEdited }) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("تم تحصيل أو تعديل دفعات هذا العقد ولا يمكن التراجع المباشر")
                    }
                    paymentIds.forEach { pid ->
                        paymentDao.getPaymentById(pid)?.let { p ->
                            paymentDao.updatePayment(
                                p.copy(
                                    isDeleted = true,
                                    deletedAtMillis = now,
                                    scheduleUid = p.scheduleUid?.let { "DEL_${p.id}_${now}_$it" }
                                )
                            )
                        }
                    }
                    customScheduleDao.deleteForTenant(tenantId)
                    tenantDao.updateTenant(tenant.copy(isDeleted = true, deletedAtMillis = now))
                    if (unitBefore != null) {
                        unitDao.getUnitById(unitBefore.id)?.let { currentUnit ->
                            if (currentUnit.statusEnum == UnitStatus.OCCUPIED) {
                                unitDao.updateUnitStatus(unitBefore.id, unitBefore.status)
                            }
                        }
                    }
                }

                ActivityOperationType.TENANT_UPDATE -> {
                    val beforeObj = org.json.JSONObject(log.beforeSnapshotJson)
                    val afterObj = org.json.JSONObject(log.afterSnapshotJson)
                    val beforeTenant = UndoActivitySnapshotCodec.jsonToTenant(beforeObj.getJSONObject("tenant"))
                    val prevUnitBefore = if (!beforeObj.isNull("prevUnit")) UndoActivitySnapshotCodec.jsonToUnit(beforeObj.getJSONObject("prevUnit")) else null
                    val targetUnitBefore = if (!beforeObj.isNull("targetUnitBefore")) UndoActivitySnapshotCodec.jsonToUnit(beforeObj.getJSONObject("targetUnitBefore")) else null
                    val prevSchedules = UndoActivitySnapshotCodec.mapJsonArray(beforeObj.optJSONArray("customSchedules"), UndoActivitySnapshotCodec::jsonToCustomSchedule)
                    val prevPayments = UndoActivitySnapshotCodec.mapJsonArray(beforeObj.optJSONArray("payments"), UndoActivitySnapshotCodec::jsonToPayment)
                    val insertedIds = UndoActivitySnapshotCodec.jsonArrayToLongList(afterObj.optJSONArray("insertedPaymentIds"))

                    val currTenant = tenantDao.getTenantById(beforeTenant.id)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("المستأجر غير موجود أو محذوف")
                    val newerCollections = paymentCollectionDao.getCollectionsForTenantOnce(beforeTenant.id)
                        .any { it.createdAt > log.createdAt || it.paymentId in insertedIds }
                    if (newerCollections) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("تم تسجيل تحصيلات مالية بعد تعديل العقد")
                    }
                    if (beforeTenant.unitId != null && beforeTenant.unitId != currTenant.unitId && beforeTenant.isActive) {
                        val unitNow = unitDao.getUnitById(beforeTenant.unitId)
                        if (unitNow == null || unitNow.statusEnum == UnitStatus.OCCUPIED) {
                            return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة السابقة أصبحت محذوفة أو مشغولة بمستأجر آخر")
                        }
                    }

                    insertedIds.forEach { pid ->
                        paymentDao.getPaymentById(pid)?.let { p ->
                            paymentDao.updatePayment(
                                p.copy(
                                    isDeleted = true,
                                    deletedAtMillis = now,
                                    scheduleUid = p.scheduleUid?.let { "DEL_${p.id}_${now}_$it" }
                                )
                            )
                        }
                    }
                    prevPayments.forEach { p ->
                        paymentDao.insertPayment(p.copy(isDeleted = false, deletedAtMillis = null))
                    }
                    customScheduleDao.deleteForTenant(beforeTenant.id)
                    if (prevSchedules.isNotEmpty()) customScheduleDao.insertAll(prevSchedules)
                    tenantDao.updateTenant(beforeTenant.copy(isDeleted = false, deletedAtMillis = null))
                    if (targetUnitBefore != null && currTenant.unitId != beforeTenant.unitId) {
                        unitDao.getUnitById(targetUnitBefore.id)?.let { unitDao.updateUnitStatus(it.id, targetUnitBefore.status) }
                    }
                    if (prevUnitBefore != null) {
                        unitDao.getUnitById(prevUnitBefore.id)?.let { unitDao.updateUnitStatus(it.id, prevUnitBefore.status) }
                    }
                }

                ActivityOperationType.TENANT_RENEW -> {
                    val beforeObj = org.json.JSONObject(log.beforeSnapshotJson)
                    val afterObj = org.json.JSONObject(log.afterSnapshotJson)
                    val beforeTenant = UndoActivitySnapshotCodec.jsonToTenant(beforeObj.getJSONObject("tenant"))
                    val unitBefore = if (!beforeObj.isNull("unitBefore")) UndoActivitySnapshotCodec.jsonToUnit(beforeObj.getJSONObject("unitBefore")) else null
                    val newPaymentIds = UndoActivitySnapshotCodec.jsonArrayToLongList(afterObj.optJSONArray("newPaymentIds"))

                    tenantDao.getTenantById(beforeTenant.id)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("المستأجر غير موجود أو محذوف")
                    val hasCollectedNew = newPaymentIds.any { pid ->
                        val p = paymentDao.getPaymentById(pid)
                        p != null && (p.hasCollections || p.isPaidInFull)
                    }
                    if (hasCollectedNew) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("تم تحصيل دفعة من دفعات التجديد ولا يمكن التراجع عنه")
                    }
                    newPaymentIds.forEach { pid ->
                        paymentDao.getPaymentById(pid)?.let { p ->
                            paymentDao.updatePayment(
                                p.copy(
                                    isDeleted = true,
                                    deletedAtMillis = now,
                                    scheduleUid = p.scheduleUid?.let { "DEL_${p.id}_${now}_$it" }
                                )
                            )
                        }
                    }
                    tenantDao.updateTenant(beforeTenant.copy(isDeleted = false, deletedAtMillis = null))
                    if (unitBefore != null) {
                        unitDao.getUnitById(unitBefore.id)?.let { unitDao.updateUnitStatus(it.id, unitBefore.status) }
                    }
                }

                ActivityOperationType.TENANT_VACATE -> {
                    val beforeObj = org.json.JSONObject(log.beforeSnapshotJson)
                    val afterObj = org.json.JSONObject(log.afterSnapshotJson)
                    val beforeTenant = UndoActivitySnapshotCodec.jsonToTenant(beforeObj.getJSONObject("tenant"))
                    val unitBefore = if (!beforeObj.isNull("unitBefore")) UndoActivitySnapshotCodec.jsonToUnit(beforeObj.getJSONObject("unitBefore")) else null
                    val cancelledPayments = UndoActivitySnapshotCodec.mapJsonArray(beforeObj.optJSONArray("cancelledPayments"), UndoActivitySnapshotCodec::jsonToPayment)
                    val penaltyId = if (!afterObj.has("penaltyPaymentId") || afterObj.isNull("penaltyPaymentId")) null else afterObj.getLong("penaltyPaymentId")

                    tenantDao.getTenantById(beforeTenant.id)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("المستأجر غير موجود أو محذوف")
                    if (beforeTenant.unitId != null) {
                        val unitNow = unitDao.getUnitById(beforeTenant.unitId)
                            ?: return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة المرتبطة أصبحت محذوفة")
                        val occupiedByOther = tenantDao.getAllTenantsOnce().any {
                            it.id != beforeTenant.id && it.unitId == beforeTenant.unitId && it.isActive
                        }
                        if (occupiedByOther || (unitNow.statusEnum == UnitStatus.OCCUPIED && unitBefore?.statusEnum != UnitStatus.OCCUPIED)) {
                            return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة أصبحت مشغولة بعقد آخر")
                        }
                    }
                    if (penaltyId != null) {
                        val penalty = paymentDao.getPaymentById(penaltyId)
                        if (penalty != null && (penalty.hasCollections || penalty.isPaidInFull)) {
                            return@withTransaction UndoActivityResult.ConflictBlocked("تم تحصيل رسوم الإلغاء المبكر ولا يمكن التراجع عن الإخلاء")
                        }
                        if (penalty != null) {
                            paymentDao.updatePayment(
                                penalty.copy(
                                    isDeleted = true,
                                    deletedAtMillis = now,
                                    scheduleUid = penalty.scheduleUid?.let { "DEL_${penalty.id}_${now}_$it" }
                                )
                            )
                        }
                    }
                    cancelledPayments.forEach { p ->
                        paymentDao.updatePayment(p.copy(isDeleted = false, deletedAtMillis = null))
                    }
                    tenantDao.updateTenant(beforeTenant.copy(isDeleted = false, deletedAtMillis = null))
                    if (unitBefore != null) {
                        unitDao.updateUnitStatus(unitBefore.id, unitBefore.status)
                    }
                }

                ActivityOperationType.TENANT_DELETE -> {
                    val obj = org.json.JSONObject(log.beforeSnapshotJson)
                    val tenant = UndoActivitySnapshotCodec.jsonToTenant(obj.getJSONObject("tenant"))
                    val unitBefore = if (!obj.isNull("unitBefore")) UndoActivitySnapshotCodec.jsonToUnit(obj.getJSONObject("unitBefore")) else null
                    val schedules = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("customSchedules"), UndoActivitySnapshotCodec::jsonToCustomSchedule)
                    val payments = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("payments"), UndoActivitySnapshotCodec::jsonToPayment)
                    val collections = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("paymentCollections"), UndoActivitySnapshotCodec::jsonToCollection)

                    if (tenant.unitId != null) {
                        val unitNow = unitDao.getUnitById(tenant.unitId)
                            ?: return@withTransaction UndoActivityResult.ConflictBlocked("لا يمكن استعادة المستأجر لأن الوحدة المرتبطة محذوفة")
                        val occupiedByOther = tenantDao.getAllTenantsOnce().any {
                            it.id != tenant.id && it.unitId == tenant.unitId && it.isActive
                        }
                        if (tenant.isActive && (occupiedByOther || unitNow.statusEnum == UnitStatus.OCCUPIED)) {
                            return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة ${unitNow.unitNumber} مؤجرة حالياً لمستأجر آخر")
                        }
                    }
                    val dup = LeadAndTenantDedupHelper.findDuplicateTenant(
                        primaryPhone = tenant.primaryPhone,
                        secondaryPhone = tenant.secondaryPhone,
                        nationalIdNumber = tenant.nationalIdNumber,
                        existingTenants = tenantDao.getAllTenantsOnce(),
                        excludeTenantId = tenant.id
                    )
                    if (dup != null) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("يوجد مستأجر نشط بنفس البيانات (${dup.first.fullName})")
                    }

                    tenantDao.insertTenant(tenant.copy(isDeleted = false, deletedAtMillis = null))
                    if (schedules.isNotEmpty()) customScheduleDao.insertAll(schedules)
                    payments.forEach { p ->
                        val safeUid = p.scheduleUid?.let { uid ->
                            val collision = paymentDao.getPaymentByScheduleUidRaw(uid)
                            if (collision != null && collision.id != p.id) "${uid}_restored_${p.id}" else uid
                        }
                        paymentDao.insertPayment(p.copy(scheduleUid = safeUid, isDeleted = false, deletedAtMillis = null))
                    }
                    collections.forEach { c ->
                        paymentCollectionDao.insertCollection(c.copy(isDeleted = false, deletedAtMillis = null))
                    }
                    if (unitBefore != null && tenant.isActive) {
                        unitDao.updateUnitStatus(unitBefore.id, UnitStatus.OCCUPIED.name)
                    }
                }

                ActivityOperationType.PAYMENT_CREATE -> {
                    val afterObj = org.json.JSONObject(log.afterSnapshotJson)
                    val paymentId = afterObj.getLong("paymentId")
                    val initialColIds = UndoActivitySnapshotCodec.jsonArrayToLongList(afterObj.optJSONArray("collectionIds")).toSet()
                    val payment = paymentDao.getPaymentById(paymentId)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("السند محذوف بالفعل")
                    val currentCols = paymentCollectionDao.getCollectionsForPaymentOnce(paymentId)
                    if (currentCols.any { it.id !in initialColIds }) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("تم تسجيل تحصيلات لاحقة على هذا السند")
                    }
                    currentCols.forEach { col ->
                        paymentCollectionDao.updateCollection(
                            col.copy(
                                isDeleted = true,
                                deletedAtMillis = now,
                                receiptNumber = "DEL_${col.id}_${now}_${col.receiptNumber}"
                            )
                        )
                    }
                    paymentDao.updatePayment(
                        payment.copy(
                            isDeleted = true,
                            deletedAtMillis = now,
                            scheduleUid = payment.scheduleUid?.let { "DEL_${payment.id}_${now}_$it" }
                        )
                    )
                }

                ActivityOperationType.PAYMENT_UPDATE, ActivityOperationType.INSTALLMENT_CANCEL -> {
                    val beforePayment = UndoActivitySnapshotCodec.jsonToPayment(org.json.JSONObject(log.beforeSnapshotJson))
                    val currPayment = paymentDao.getPaymentById(beforePayment.id)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("الدفعة غير موجودة أو محذوفة")
                    val newerCols = paymentCollectionDao.getCollectionsForPaymentOnce(beforePayment.id)
                        .any { it.createdAt > log.createdAt }
                    if (newerCols || (beforePayment.paidAmount <= 0.0 && currPayment.hasCollections)) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("تم تحصيل مبالغ على الدفعة ولا يمكن إرجاعها")
                    }
                    paymentDao.updatePayment(beforePayment.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.PAYMENT_COLLECT -> {
                    val beforePayment = UndoActivitySnapshotCodec.jsonToPayment(org.json.JSONObject(log.beforeSnapshotJson))
                    val afterObj = org.json.JSONObject(log.afterSnapshotJson)
                    val collectionId = afterObj.getLong("collectionId")
                    paymentDao.getPaymentById(beforePayment.id)
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("الدفعة الأصلية محذوفة")
                    val cols = paymentCollectionDao.getCollectionsForPaymentOnce(beforePayment.id)
                    if (cols.any { it.id > collectionId }) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("توجد تحصيلات أحدث على نفس الدفعة، تراجع عنها أولاً")
                    }
                    paymentCollectionDao.getCollectionByIdRaw(collectionId)?.let { col ->
                        paymentCollectionDao.updateCollection(
                            col.copy(
                                isDeleted = true,
                                deletedAtMillis = now,
                                receiptNumber = "DEL_${col.id}_${now}_${col.receiptNumber}"
                            )
                        )
                    }
                    paymentDao.updatePayment(beforePayment.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.PAYMENT_DELETE -> {
                    val obj = org.json.JSONObject(log.beforeSnapshotJson)
                    val payment = UndoActivitySnapshotCodec.jsonToPayment(obj.getJSONObject("payment"))
                    val collections = UndoActivitySnapshotCodec.mapJsonArray(obj.optJSONArray("paymentCollections"), UndoActivitySnapshotCodec::jsonToCollection)
                    if (payment.tenantId != null && tenantDao.getTenantById(payment.tenantId) == null) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("المستأجر المرتبط بهذه الدفعة محذوف حالياً")
                    }
                    val safeUid = payment.scheduleUid?.let { uid ->
                        val collision = paymentDao.getPaymentByScheduleUidRaw(uid)
                        if (collision != null && collision.id != payment.id) "${uid}_restored_${payment.id}" else uid
                    }
                    paymentDao.insertPayment(payment.copy(scheduleUid = safeUid, isDeleted = false, deletedAtMillis = null))
                    collections.forEach { col ->
                        paymentCollectionDao.insertCollection(col.copy(isDeleted = false, deletedAtMillis = null))
                    }
                }

                ActivityOperationType.EXPENSE_CREATE -> {
                    val expenseId = org.json.JSONObject(log.afterSnapshotJson).getLong("expenseId")
                    val expense = expenseDao.getExpenseByIdRaw(expenseId)?.takeIf { !it.isDeleted }
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("المصروف محذوف بالفعل")
                    expenseDao.updateExpense(expense.copy(isDeleted = true, deletedAtMillis = now))
                }

                ActivityOperationType.EXPENSE_UPDATE, ActivityOperationType.EXPENSE_MARK_PAID -> {
                    val before = UndoActivitySnapshotCodec.jsonToExpense(org.json.JSONObject(log.beforeSnapshotJson))
                    expenseDao.getExpenseByIdRaw(before.id)?.takeIf { !it.isDeleted }
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("المصروف غير موجود أو محذوف")
                    expenseDao.updateExpense(before.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.EXPENSE_DELETE -> {
                    val before = UndoActivitySnapshotCodec.jsonToExpense(org.json.JSONObject(log.beforeSnapshotJson))
                    if (before.propertyId != null && propertyDao.getPropertyById(before.propertyId) == null) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("العقار المرتبط بالمصروف محذوف")
                    }
                    if (before.unitId != null && unitDao.getUnitById(before.unitId) == null) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("الوحدة المرتبطة بالمصروف محذوفة")
                    }
                    expenseDao.insertExpense(before.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.TASK_CREATE -> {
                    val taskId = org.json.JSONObject(log.afterSnapshotJson).getLong("taskId")
                    val task = taskEventDao.getTaskByIdRaw(taskId)?.takeIf { !it.isDeleted }
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("المهمة محذوفة بالفعل")
                    taskEventDao.updateTask(task.copy(isDeleted = true, deletedAtMillis = now))
                }

                ActivityOperationType.TASK_UPDATE, ActivityOperationType.TASK_TOGGLE -> {
                    val before = UndoActivitySnapshotCodec.jsonToTask(org.json.JSONObject(log.beforeSnapshotJson))
                    taskEventDao.getTaskByIdRaw(before.id)?.takeIf { !it.isDeleted }
                        ?: return@withTransaction UndoActivityResult.ConflictBlocked("المهمة غير موجودة أو محذوفة")
                    taskEventDao.updateTask(before.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.TASK_DELETE -> {
                    val before = UndoActivitySnapshotCodec.jsonToTask(org.json.JSONObject(log.beforeSnapshotJson))
                    taskEventDao.insertTask(before.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.OFFER_DELETE -> {
                    val before = UndoActivitySnapshotCodec.jsonToOffer(org.json.JSONObject(log.beforeSnapshotJson))
                    marketingOfferDao.insertOffer(before.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.LEAD_DELETE -> {
                    val before = UndoActivitySnapshotCodec.jsonToLead(org.json.JSONObject(log.beforeSnapshotJson))
                    val dup = LeadAndTenantDedupHelper.findDuplicateLead(
                        primaryPhone = before.primaryPhone,
                        secondaryPhone = before.secondaryPhone,
                        nationalIdNumber = before.nationalIdNumber,
                        existingLeads = marketingLeadDao.getAllLeadsOnce(),
                        excludeLeadId = before.id
                    )
                    if (dup != null) {
                        return@withTransaction UndoActivityResult.ConflictBlocked("يوجد مهتم نشط آخر بنفس البيانات (${dup.first.fullName})")
                    }
                    marketingLeadDao.insertLead(before.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.TEMPLATE_DELETE -> {
                    val before = UndoActivitySnapshotCodec.jsonToTemplate(org.json.JSONObject(log.beforeSnapshotJson))
                    communicationTemplateDao.insertTemplate(before.copy(isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.USER_DELETE -> {
                    val before = UndoActivitySnapshotCodec.jsonToUserAccount(org.json.JSONObject(log.beforeSnapshotJson))
                    userAccountDao.insertUser(before.copy(isCurrent = false, isDeleted = false, deletedAtMillis = null))
                }

                ActivityOperationType.UNDO_ACTION -> {
                    return@withTransaction UndoActivityResult.NotUndoable("لا يمكن التراجع عن سجل التراجع نفسه")
                }
            }

            val undoLogId = recordActivity(
                operationType = ActivityOperationType.UNDO_ACTION,
                entityType = log.entityType,
                entityId = log.entityId,
                title = "تراجع عن: ${log.title}",
                summary = "تم استرجاع الحالة السابقة بنجاح",
                isUndoable = false,
                nonUndoableReason = "سجل توثيق التراجع عن عملية",
                nowMillis = now
            )
            activityLogDao.update(
                log.copy(
                    isUndone = true,
                    undoneAtMillis = now,
                    undoneByLogId = undoLogId
                )
            )
            UndoActivityResult.Success(
                message = "تم التراجع بنجاح عن: ${log.title}",
                restoredEntityType = log.entityType
            )
        }
    }

    suspend fun restoreBackupSnapshot(snapshot: BackupSnapshot) {
        database.withTransaction {
            activityLogDao.deleteAll()
            notificationLogDao.deleteAll()
            userAccountDao.deleteAll()
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            contractAuditLogDao.deleteAll()
            paymentCollectionDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()

            snapshot.properties.forEach { propertyDao.insertProperty(it) }
            if (snapshot.units.isNotEmpty()) unitDao.insertUnits(snapshot.units)
            snapshot.tenants.forEach { tenantDao.insertTenant(it) }
            if (snapshot.customSchedules.isNotEmpty()) customScheduleDao.insertAll(snapshot.customSchedules)
            if (snapshot.payments.isNotEmpty()) {
                paymentDao.insertPayments(
                    snapshot.payments.map { p ->
                        val normStatus = PaymentStatus.fromKey(p.status).name
                        val normPaid = if (normStatus == PaymentStatus.PAID.name && p.paidAmount <= 0.0) p.amount else p.paidAmount
                        p.copy(status = normStatus, paidAmount = normPaid)
                    }
                )
            }
            if (snapshot.paymentCollections.isNotEmpty()) {
                paymentCollectionDao.insertCollections(snapshot.paymentCollections)
            }
            if (snapshot.contractAuditLogs.isNotEmpty()) {
                contractAuditLogDao.insertLogs(snapshot.contractAuditLogs)
            }
            if (snapshot.expenses.isNotEmpty()) expenseDao.insertExpenses(snapshot.expenses)
            if (snapshot.marketingOffers.isNotEmpty()) marketingOfferDao.insertOffers(snapshot.marketingOffers)
            if (snapshot.marketingLeads.isNotEmpty()) marketingLeadDao.insertLeads(snapshot.marketingLeads)
            if (snapshot.tasks.isNotEmpty()) taskEventDao.insertTasks(snapshot.tasks)
            if (snapshot.communicationTemplates.isNotEmpty()) communicationTemplateDao.insertTemplates(snapshot.communicationTemplates)
            if (snapshot.userAccounts.isNotEmpty()) userAccountDao.insertUsers(snapshot.userAccounts)
            if (snapshot.activityLogs.isNotEmpty()) activityLogDao.insertAll(snapshot.activityLogs)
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

    suspend fun copyOrderedMediaUris(uris: List<Uri>, defaultPrefix: String): MediaBatchCopyResult =
        withContext(Dispatchers.IO) {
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
                                reason = "نوع الملف «$displayName» غير مدعوم كصورة أو فيديو ($effectiveMime)"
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
                                reason = "تعذر فتح الملف «$displayName» للقراءة من الجهاز"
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
                                reason = "الملف «$displayName» فارغ أو تالف (0 بايت)"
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
                            reason = "لا توجد صلاحية للوصول إلى الملف «$displayName»"
                        )
                    )
                } catch (e: Exception) {
                    destFile?.delete()
                    failed.add(
                        FailedMediaPick(
                            displayName = displayName,
                            reason = "فشل إرفاق «$displayName»: ${e.localizedMessage ?: "خطأ غير متوقع"}"
                        )
                    )
                }
            }
            MediaBatchCopyResult(copiedItems = copied, failedItems = failed)
        }

    suspend fun clearAllData() {
        database.withTransaction {
            activityLogDao.deleteAll()
            notificationLogDao.deleteAll()
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            contractAuditLogDao.deleteAll()
            paymentCollectionDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()
        }
    }

    suspend fun wipeAllDataAndAccounts() {
        database.withTransaction {
            activityLogDao.deleteAll()
            notificationLogDao.deleteAll()
            userAccountDao.deleteAll()
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            contractAuditLogDao.deleteAll()
            paymentCollectionDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()
        }
        withContext(Dispatchers.IO) {
            File(context.filesDir, "documents").deleteRecursively()
            File(context.filesDir, "custom_fonts").deleteRecursively()
            File(context.cacheDir, "reports").deleteRecursively()
            File(context.cacheDir, "backups").deleteRecursively()
        }
        settingsDataStore.clearAllSettings()
    }

    suspend fun seedDemoPortfolio() {
        database.withTransaction {
            activityLogDao.deleteAll()
            notificationLogDao.deleteAll()
            taskEventDao.deleteAll()
            marketingLeadDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            contractAuditLogDao.deleteAll()
            paymentCollectionDao.deleteAll()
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

            val pPaid1 = paymentDao.insertPayment(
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
                    paidAmount = 18000.0,
                    dueDateMillis = monthAgo,
                    paidDateMillis = monthAgo,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    notes = "دفعة إيجار نصف سنوية أولى",
                    scheduleUid = PaymentScheduleEngine.buildScheduleUid(t1, 1, 1),
                    installmentNumber = 1,
                    installmentsTotal = 2
                )
            )
            val pPaid2 = paymentDao.insertPayment(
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
                    paidAmount = 900.0,
                    dueDateMillis = monthAgo,
                    paidDateMillis = monthAgo,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.MADA.name,
                    notes = "عمولة السعي والوساطة",
                    scheduleUid = PaymentScheduleEngine.buildFeeUid(t1, 1, PaymentCategory.BROKERAGE_FEE)
                )
            )
            val pPartial = paymentDao.insertPayment(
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
                    paidAmount = 1200.0,
                    dueDateMillis = tenDaysAgo,
                    paidDateMillis = tenDaysAgo,
                    status = PaymentStatus.PARTIALLY_PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    notes = "سداد جزئي لإيجار الشهر الحالي",
                    scheduleUid = PaymentScheduleEngine.buildScheduleUid(t2, 1, 1),
                    installmentNumber = 1,
                    installmentsTotal = 12
                )
            )
            val pPaid3 = paymentDao.insertPayment(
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
                    paidAmount = 45000.0,
                    dueDateMillis = monthAgo,
                    paidDateMillis = monthAgo,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    notes = "الدفعة الأولى - جدول مخصص",
                    scheduleUid = PaymentScheduleEngine.buildScheduleUid(t3, 1, 1),
                    installmentNumber = 1,
                    installmentsTotal = 2
                )
            )
            paymentDao.insertPayment(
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
                    paidAmount = 0.0,
                    dueDateMillis = nextMonth,
                    status = PaymentStatus.SCHEDULED.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    notes = "تأمين مسترد",
                    scheduleUid = PaymentScheduleEngine.buildFeeUid(t3, 1, PaymentCategory.ADVANCE)
                )
            )
            val pPaid4 = paymentDao.insertPayment(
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
                    paidAmount = 2125.0,
                    dueDateMillis = now,
                    paidDateMillis = now,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    notes = "عمولة سعي 2.5%",
                    scheduleUid = PaymentScheduleEngine.buildFeeUid(t3, 1, PaymentCategory.BROKERAGE_FEE)
                )
            )
            paymentCollectionDao.insertCollections(
                listOf(
                    PaymentCollectionEntity(
                        paymentId = pPaid1,
                        receiptNumber = "COL-2601-1",
                        tenantId = t1,
                        propertyId = p1Id,
                        unitId = u1,
                        amount = 18000.0,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        collectedAtMillis = monthAgo,
                        notes = "دفعة إيجار نصف سنوية أولى"
                    ),
                    PaymentCollectionEntity(
                        paymentId = pPaid2,
                        receiptNumber = "COL-2602-1",
                        tenantId = t1,
                        propertyId = p1Id,
                        unitId = u1,
                        amount = 900.0,
                        paymentMethod = PaymentMethod.MADA.name,
                        collectedAtMillis = monthAgo,
                        notes = "عمولة السعي والوساطة"
                    ),
                    PaymentCollectionEntity(
                        paymentId = pPartial,
                        receiptNumber = "COL-2603-1",
                        tenantId = t2,
                        propertyId = p1Id,
                        unitId = u2,
                        amount = 1200.0,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        collectedAtMillis = tenDaysAgo,
                        notes = "دفعة جزئية أولى"
                    ),
                    PaymentCollectionEntity(
                        paymentId = pPaid3,
                        receiptNumber = "COL-2604-1",
                        tenantId = t3,
                        propertyId = p2Id,
                        unitId = u4,
                        amount = 45000.0,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        collectedAtMillis = monthAgo,
                        notes = "الدفعة الأولى - جدول مخصص"
                    ),
                    PaymentCollectionEntity(
                        paymentId = pPaid4,
                        receiptNumber = "COL-2606-1",
                        tenantId = t3,
                        propertyId = p2Id,
                        unitId = u4,
                        amount = 2125.0,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        collectedAtMillis = now,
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

    private val receiptSeq = AtomicInteger(0)

    private fun generateReceiptNumber(prefix: String): String {
        val tail = (System.currentTimeMillis() % 100000).toString().padStart(5, '0')
        val seq = receiptSeq.incrementAndGet().toString().padStart(3, '0')
        return "$prefix-$tail-$seq"
    }

    companion object {
        private const val DAY_MILLIS = 86_400_000L
    }
}
