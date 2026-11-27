package com.example.data.local

import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.CollectionTransactionRecord
import com.example.domain.payments.ContractScheduleAuditEntry
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentScheduleRecord
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.ScheduleAmountMode
import com.example.domain.payments.ScheduledInstallmentRecord

sealed class InstallmentCollectionOperationResult {
    data class Success(
        val transaction: PaymentCollectionTransactionEntity,
        val installment: ScheduledInstallmentEntity,
        val updatedSchedule: PaymentScheduleEntity? = null
    ) : InstallmentCollectionOperationResult()

    data class Rejected(
        val code: String,
        val messageAr: String,
        val messageEn: String
    ) : InstallmentCollectionOperationResult()
}

sealed class PendingReviewConfirmationResult {
    data class Confirmed(
        val updatedInstallment: ScheduledInstallmentEntity,
        val verifiedCollectionsCount: Int,
        val verifiedCollectedHalalas: Long,
        val updatedSchedule: PaymentScheduleEntity? = null
    ) : PendingReviewConfirmationResult()

    data class Rejected(
        val code: String,
        val messageAr: String,
        val messageEn: String
    ) : PendingReviewConfirmationResult()
}

fun PaymentScheduleRecord.toEntity(): PaymentScheduleEntity = PaymentScheduleEntity(
    id = scheduleId,
    scheduleKey = scheduleKey,
    tenantId = tenantId,
    leaseGroupId = leaseGroupId,
    propertyId = propertyId,
    unitId = unitId,
    cycle = cycle.name,
    leaseStartMillis = leaseStartMillis,
    leaseEndMillis = leaseEndMillis,
    baseAmountHalalas = baseAmountHalalas,
    amountMode = amountMode.name,
    anchorDayOfMonth = anchorDayOfMonth,
    totalScheduledHalalas = totalScheduledHalalas,
    isActive = isActive,
    version = version,
    planSequence = planSequence,
    sourceOrigin = sourceOrigin.name,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun PaymentScheduleEntity.toDomain(): PaymentScheduleRecord = PaymentScheduleRecord(
    scheduleId = id,
    scheduleKey = scheduleKey,
    tenantId = tenantId,
    leaseGroupId = leaseGroupId,
    propertyId = propertyId,
    unitId = unitId,
    cycle = PaymentCycle.entries.find { it.name == cycle } ?: PaymentCycle.MONTHLY,
    leaseStartMillis = leaseStartMillis,
    leaseEndMillis = leaseEndMillis,
    baseAmountHalalas = baseAmountHalalas,
    amountMode = ScheduleAmountMode.entries.find { it.name == amountMode } ?: ScheduleAmountMode.PER_INSTALLMENT,
    anchorDayOfMonth = anchorDayOfMonth,
    totalScheduledHalalas = totalScheduledHalalas,
    isActive = isActive,
    version = version,
    planSequence = planSequence,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    sourceOrigin = InstallmentOriginType.entries.find { it.name == sourceOrigin } ?: InstallmentOriginType.NEW_SCHEDULE
)

fun ScheduledInstallmentRecord.toEntity(
    resolvedScheduleId: Long? = scheduleId.takeIf { it > 0L },
    updatedAtMillis: Long = System.currentTimeMillis()
): ScheduledInstallmentEntity = ScheduledInstallmentEntity(
    id = installmentId,
    installmentKey = installmentKey,
    scheduleId = resolvedScheduleId,
    scheduleKey = scheduleKey,
    tenantId = tenantId,
    leaseGroupId = leaseGroupId,
    propertyId = propertyId,
    unitId = unitId,
    tenantNameSnapshot = tenantNameSnapshot,
    propertyNameSnapshot = propertyNameSnapshot,
    unitNumberSnapshot = unitNumberSnapshot,
    periodIndex = periodIndex,
    category = category.name,
    title = title,
    dueDateIso = dueDate.toIsoDate(),
    dueDateMillis = dueDateMillis,
    periodStartMillis = periodStartMillis,
    periodEndMillis = periodEndMillis,
    expectedHalalas = expectedHalalas,
    contractReferenceExpectedHalalas = contractReferenceExpectedHalalas,
    collectedHalalas = collectedHalalas,
    status = status.name,
    approvalState = approvalState.name,
    originType = originType.name,
    isHistorical = isHistorical,
    isProratedFinal = isProratedFinal,
    reviewReason = reviewReason,
    cancelledAtMillis = cancelledAtMillis,
    cancellationReason = cancellationReason,
    approvedAtMillis = approvedAtMillis,
    approvedBy = approvedBy,
    legacyPaymentId = legacyPaymentId,
    notes = notes,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun ScheduledInstallmentEntity.toDomain(): ScheduledInstallmentRecord {
    val parsedDue: RiyadhDate = runCatching {
        val parts = dueDateIso.trim().split("-")
        if (parts.size == 3) {
            RiyadhDate(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
        } else {
            RiyadhDate.fromEpochMillis(dueDateMillis)
        }
    }.getOrElse { RiyadhDate.fromEpochMillis(dueDateMillis) }
    return ScheduledInstallmentRecord(
        installmentId = id,
        installmentKey = installmentKey,
        scheduleId = scheduleId ?: 0L,
        scheduleKey = scheduleKey,
        tenantId = tenantId,
        leaseGroupId = leaseGroupId,
        propertyId = propertyId,
        unitId = unitId,
        tenantNameSnapshot = tenantNameSnapshot,
        propertyNameSnapshot = propertyNameSnapshot,
        unitNumberSnapshot = unitNumberSnapshot,
        periodIndex = periodIndex,
        category = PaymentCategory.entries.find { it.name == category } ?: PaymentCategory.RENT,
        title = title,
        dueDate = parsedDue,
        dueDateMillis = dueDateMillis,
        periodStartMillis = periodStartMillis,
        periodEndMillis = periodEndMillis,
        expectedHalalas = expectedHalalas,
        collectedHalalas = collectedHalalas,
        status = InstallmentStatus.entries.find { it.name == status } ?: InstallmentStatus.SCHEDULED,
        isHistorical = isHistorical,
        isProratedFinal = isProratedFinal,
        cancelledAtMillis = cancelledAtMillis,
        cancellationReason = cancellationReason,
        legacyPaymentId = legacyPaymentId,
        notes = notes,
        createdAtMillis = createdAtMillis,
        approvalState = InstallmentApprovalState.entries.find { it.name == approvalState }
            ?: InstallmentApprovalState.CONFIRMED,
        originType = InstallmentOriginType.entries.find { it.name == originType }
            ?: InstallmentOriginType.NEW_SCHEDULE,
        contractReferenceExpectedHalalas = contractReferenceExpectedHalalas,
        reviewReason = reviewReason,
        approvedAtMillis = approvedAtMillis,
        approvedBy = approvedBy
    )
}

fun CollectionTransactionRecord.toEntity(
    resolvedInstallmentId: Long? = installmentId,
    resolvedInstallmentKey: String? = installmentKey
): PaymentCollectionTransactionEntity {
    val isAllocated = allocationStatus == CollectionAllocationStatus.ALLOCATED && resolvedInstallmentId != null
    return PaymentCollectionTransactionEntity(
        id = transactionId,
        transactionKey = transactionKey,
        installmentId = if (isAllocated) resolvedInstallmentId else null,
        installmentKey = if (isAllocated) resolvedInstallmentKey else null,
        tenantId = tenantId,
        propertyId = propertyId,
        unitId = unitId,
        tenantNameSnapshot = tenantNameSnapshot,
        propertyNameSnapshot = propertyNameSnapshot,
        unitNumberSnapshot = unitNumberSnapshot,
        receiptNumber = receiptNumber,
        internalReferenceCode = internalReferenceCode,
        amountHalalas = amountHalalas,
        paymentMethod = paymentMethod.name,
        collectedAtMillis = collectedAtMillis,
        recordedAtMillis = recordedAtMillis,
        referenceNumber = referenceNumber,
        allocationStatus = allocationStatus.name,
        allocatedAtMillis = if (isAllocated) (allocatedAtMillis ?: collectedAtMillis) else null,
        notes = notes,
        isApprovedOverpaymentAdjustment = isApprovedOverpaymentAdjustment,
        legacyPaymentId = legacyPaymentId
    )
}

fun PaymentCollectionTransactionEntity.toDomain(): CollectionTransactionRecord = CollectionTransactionRecord(
    transactionId = id,
    transactionKey = transactionKey,
    installmentId = installmentId,
    installmentKey = installmentKey,
    tenantId = tenantId,
    propertyId = propertyId,
    unitId = unitId,
    receiptNumber = receiptNumber,
    amountHalalas = amountHalalas,
    paymentMethod = PaymentMethod.entries.find { it.name == paymentMethod } ?: PaymentMethod.BANK_TRANSFER,
    collectedAtMillis = collectedAtMillis,
    recordedAtMillis = recordedAtMillis,
    referenceNumber = referenceNumber,
    notes = notes,
    isApprovedOverpaymentAdjustment = isApprovedOverpaymentAdjustment,
    legacyPaymentId = legacyPaymentId,
    tenantNameSnapshot = tenantNameSnapshot,
    propertyNameSnapshot = propertyNameSnapshot,
    unitNumberSnapshot = unitNumberSnapshot,
    internalReferenceCode = internalReferenceCode,
    allocationStatus = CollectionAllocationStatus.entries.find { it.name == allocationStatus }
        ?: CollectionAllocationStatus.ALLOCATED,
    allocatedAtMillis = allocatedAtMillis
)

fun ContractScheduleAuditEntry.toEntity(resolvedScheduleId: Long?): ContractScheduleAuditLogEntity =
    ContractScheduleAuditLogEntity(
        auditKey = auditKey,
        tenantId = tenantId,
        scheduleId = resolvedScheduleId,
        scheduleKey = scheduleKey,
        actionType = actionType,
        reason = reason,
        previousValuesSummary = previousValuesSummary,
        newValuesSummary = newValuesSummary,
        recalculatedInstallmentsCount = recalculatedInstallmentsCount,
        preservedPaidCount = preservedPaidCount,
        preservedPartialCount = preservedPartialCount,
        cancelledInstallmentsCount = cancelledInstallmentsCount,
        createdAtMillis = createdAtMillis
    )
