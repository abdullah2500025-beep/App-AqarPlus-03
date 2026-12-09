package com.example.domain.payments

import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle

sealed class ScheduleModificationOutcome {
    data class Success(
        val updatedSchedule: PaymentScheduleRecord,
        val resultingInstallments: List<ScheduledInstallmentRecord>,
        val auditEntry: ContractScheduleAuditEntry
    ) : ScheduleModificationOutcome()

    data class Rejected(
        val messageAr: String,
        val messageEn: String
    ) : ScheduleModificationOutcome()
}

/**
 * Manages contract modification, renewal, and termination safely while strictly protecting
 * all collected and partially collected installments and every issued payment receipt.
 */
object ContractScheduleLifecycleEngine {

    /**
     * Renews or modifies a contract schedule starting from [effectiveFromDate]:
     * - Paid installments are NEVER modified or deleted.
     * - Partially paid installments keep all collected amounts and transactions intact
     *   (and their expected amount cannot be reduced below what is already collected).
     * - Only future uncollected (collectedHalalas == 0, non-cancelled, dueDate >= effectiveFromDate)
     *   RENT installments are replaced cleanly by the recalculated future slots without duplicates.
     */
    fun modifyOrRenewSchedule(
        existingSchedule: PaymentScheduleRecord,
        existingInstallments: List<ScheduledInstallmentRecord>,
        newLeaseEndMillis: Long,
        newRentAmountHalalas: Long,
        newCycle: PaymentCycle = existingSchedule.cycle,
        newAmountMode: ScheduleAmountMode = existingSchedule.amountMode,
        partialFinalPolicy: PartialFinalInstallmentPolicy = PartialFinalInstallmentPolicy.EXCLUDE_PARTIAL_TAIL,
        customFutureItems: List<CustomInstallmentSpec> = emptyList(),
        effectiveFromDate: RiyadhDate = RiyadhDate.fromEpochMillis(existingSchedule.leaseEndMillis).let {
            val today = RiyadhDate.today()
            if (it >= today) it else today
        },
        reason: String,
        tenantNameSnapshot: String,
        propertyNameSnapshot: String = "",
        unitNumberSnapshot: String = "",
        languageCode: String = "ar",
        nowMillis: Long = System.currentTimeMillis()
    ): ScheduleModificationOutcome {
        val isEn = languageCode == "en"
        val endDate = RiyadhDate.fromEpochMillis(newLeaseEndMillis)
        val leaseStartDate = RiyadhDate.fromEpochMillis(existingSchedule.leaseStartMillis)

        if (endDate < leaseStartDate) {
            return ScheduleModificationOutcome.Rejected(
                messageAr = "تاريخ نهاية العقد الجديد لا يمكن أن يسبق تاريخ بداية العقد.",
                messageEn = "New lease end date cannot precede contract start date."
            )
        }
        if (newRentAmountHalalas <= 0L && newCycle != PaymentCycle.CUSTOM) {
            return ScheduleModificationOutcome.Rejected(
                messageAr = "يجب أن تكون قيمة الإيجار الجديدة أكبر من صفر.",
                messageEn = "New rent amount must be greater than zero."
            )
        }

        val today = RiyadhDate.fromEpochMillis(nowMillis)
        val refreshedExisting = InstallmentStatusAutoUpdater.refreshStatuses(existingInstallments, today)

        val preservedInstallments = mutableListOf<ScheduledInstallmentRecord>()
        val replacedUncollectedKeys = mutableSetOf<String>()

        for (item in refreshedExisting) {
            val isRentItem = item.category == PaymentCategory.RENT
            val isFullyPaid = item.status == InstallmentStatus.PAID
            val isPartiallyPaid = item.status == InstallmentStatus.PARTIALLY_PAID || item.collectedHalalas > 0L
            val isCancelled = item.status == InstallmentStatus.CANCELLED
            val isPendingReview = item.approvalState == InstallmentApprovalState.PENDING_REVIEW
            val isBeforeEffectiveBoundary = item.dueDate < effectiveFromDate

            if (!isRentItem || isFullyPaid || isPartiallyPaid || isCancelled || isPendingReview || isBeforeEffectiveBoundary) {
                preservedInstallments.add(item)
            } else {
                replacedUncollectedKeys.add(item.installmentKey)
            }
        }

        val candidateStartMillis = effectiveFromDate.toStartOfDayMillis().coerceAtLeast(existingSchedule.leaseStartMillis)
        val candidateStartDate = RiyadhDate.fromEpochMillis(candidateStartMillis)

        val generatedFuture = if (candidateStartDate <= endDate) {
            val plan = InstallmentScheduleGenerator.generate(
                ScheduleGenerationRequest(
                    scheduleKey = "${existingSchedule.scheduleKey}:v${existingSchedule.version + 1}",
                    tenantId = existingSchedule.tenantId,
                    leaseGroupId = existingSchedule.leaseGroupId,
                    propertyId = existingSchedule.propertyId,
                    unitId = existingSchedule.unitId,
                    tenantNameSnapshot = tenantNameSnapshot,
                    propertyNameSnapshot = propertyNameSnapshot,
                    unitNumberSnapshot = unitNumberSnapshot,
                    leaseStartMillis = candidateStartMillis,
                    leaseEndMillis = newLeaseEndMillis,
                    cycle = newCycle,
                    amountHalalas = newRentAmountHalalas,
                    amountMode = newAmountMode,
                    partialFinalPolicy = partialFinalPolicy,
                    firstDueDateMillis = candidateStartMillis,
                    allowHistoricalDates = true,
                    customItems = customFutureItems,
                    languageCode = languageCode,
                    today = today
                )
            )
            if (!plan.isValid) {
                return ScheduleModificationOutcome.Rejected(
                    messageAr = plan.validationErrors.first(),
                    messageEn = plan.validationErrors.first()
                )
            }
            plan.installments
        } else {
            emptyList()
        }

        // Prevent duplicate generation on the exact same due date & category already preserved (e.g. paid/partial)
        val occupiedDatesByCategory = preservedInstallments
            .filter { it.status != InstallmentStatus.CANCELLED }
            .map { it.category to it.dueDate }
            .toSet()

        val maxExistingPeriod = preservedInstallments.maxOfOrNull { it.periodIndex } ?: 0
        var nextPeriod = maxExistingPeriod + 1
        val deduplicatedFuture = mutableListOf<ScheduledInstallmentRecord>()

        for (candidate in generatedFuture) {
            if ((candidate.category to candidate.dueDate) !in occupiedDatesByCategory) {
                val periodNum = nextPeriod++
                deduplicatedFuture.add(
                    candidate.copy(
                        scheduleId = existingSchedule.scheduleId,
                        scheduleKey = existingSchedule.scheduleKey,
                        periodIndex = periodNum,
                        installmentKey = InstallmentScheduleGenerator.buildInstallmentKey(
                            scheduleKey = existingSchedule.scheduleKey,
                            category = candidate.category,
                            periodIndex = periodNum,
                            dueDate = candidate.dueDate
                        )
                    )
                )
            }
        }

        val combined = InstallmentStatusAutoUpdater.refreshStatuses(
            (preservedInstallments + deduplicatedFuture).sortedWith(compareBy({ it.dueDate }, { it.periodIndex })),
            today
        )

        val totalActiveExpected = combined
            .filter {
                it.status != InstallmentStatus.CANCELLED &&
                    it.approvalState == InstallmentApprovalState.CONFIRMED
            }
            .sumOf { it.expectedHalalas }

        val updatedSchedule = existingSchedule.copy(
            cycle = newCycle,
            leaseEndMillis = newLeaseEndMillis,
            baseAmountHalalas = newRentAmountHalalas,
            amountMode = newAmountMode,
            totalScheduledHalalas = totalActiveExpected,
            isActive = true,
            version = existingSchedule.version + 1,
            updatedAtMillis = nowMillis
        )

        val paidCount = preservedInstallments.count { it.status == InstallmentStatus.PAID }
        val partialCount = preservedInstallments.count { it.status == InstallmentStatus.PARTIALLY_PAID }

        val prevEndDate = RiyadhDate.fromEpochMillis(existingSchedule.leaseEndMillis).toIsoDate()
        val newEndDateStr = endDate.toIsoDate()
        val audit = ContractScheduleAuditEntry(
            auditKey = "AUDIT:${existingSchedule.scheduleKey}:v${updatedSchedule.version}:$nowMillis",
            tenantId = existingSchedule.tenantId,
            scheduleKey = existingSchedule.scheduleKey,
            actionType = "MODIFY_OR_RENEW",
            reason = reason.trim().ifBlank { if (isEn) "Contract modified or renewed" else "تعديل أو تجديد العقد" },
            previousValuesSummary = "cycle=${existingSchedule.cycle.name},rentHalalas=${existingSchedule.baseAmountHalalas},end=$prevEndDate,totalHalalas=${existingSchedule.totalScheduledHalalas}",
            newValuesSummary = "cycle=${newCycle.name},rentHalalas=$newRentAmountHalalas,end=$newEndDateStr,totalHalalas=$totalActiveExpected",
            recalculatedInstallmentsCount = deduplicatedFuture.size,
            preservedPaidCount = paidCount,
            preservedPartialCount = partialCount,
            cancelledInstallmentsCount = 0,
            createdAtMillis = nowMillis
        )

        return ScheduleModificationOutcome.Success(
            updatedSchedule = updatedSchedule,
            resultingInstallments = combined,
            auditEntry = audit
        )
    }

    /**
     * Terminates a contract safely as of [terminationDate]:
     * - Cancels ONLY uncollected future installments (dueDate > terminationDate and collectedHalalas == 0).
     * - Preserves all PAID, PARTIALLY_PAID, and already-accrued historical balances + receipts.
     * - Optionally adds an early termination penalty claim installment.
     */
    fun terminateSchedule(
        existingSchedule: PaymentScheduleRecord,
        existingInstallments: List<ScheduledInstallmentRecord>,
        terminationDate: RiyadhDate,
        reason: String,
        cancellationFeeHalalas: Long = 0L,
        tenantNameSnapshot: String,
        propertyNameSnapshot: String = "",
        unitNumberSnapshot: String = "",
        languageCode: String = "ar",
        nowMillis: Long = System.currentTimeMillis()
    ): ScheduleModificationOutcome {
        val isEn = languageCode == "en"
        val refreshed = InstallmentStatusAutoUpdater.refreshStatuses(
            existingInstallments,
            RiyadhDate.fromEpochMillis(nowMillis)
        )

        var cancelledCount = 0
        var paidCount = 0
        var partialCount = 0
        val cleanReason = reason.trim().ifBlank {
            if (isEn) "Contract terminated early" else "إنهاء العقد مبكراً"
        }

        val updatedInstallments = refreshed.map { item ->
            when {
                item.status == InstallmentStatus.PAID -> {
                    paidCount++
                    item
                }
                item.status == InstallmentStatus.PARTIALLY_PAID || item.collectedHalalas > 0L -> {
                    partialCount++
                    item
                }
                item.status == InstallmentStatus.CANCELLED -> item
                item.dueDate > terminationDate && item.collectedHalalas == 0L -> {
                    cancelledCount++
                    item.copy(
                        status = InstallmentStatus.CANCELLED,
                        cancelledAtMillis = nowMillis,
                        cancellationReason = cleanReason
                    )
                }
                else -> item
            }
        }.toMutableList()

        if (cancellationFeeHalalas > 0L) {
            val nextIdx = (updatedInstallments.maxOfOrNull { it.periodIndex } ?: 0) + 1
            val penaltyKey = InstallmentScheduleGenerator.buildInstallmentKey(
                scheduleKey = existingSchedule.scheduleKey,
                category = PaymentCategory.CANCELLATION_FEE,
                periodIndex = nextIdx,
                dueDate = terminationDate
            )
            if (updatedInstallments.none { it.installmentKey == penaltyKey }) {
                updatedInstallments.add(
                    ScheduledInstallmentRecord(
                        installmentKey = penaltyKey,
                        scheduleId = existingSchedule.scheduleId,
                        scheduleKey = existingSchedule.scheduleKey,
                        tenantId = existingSchedule.tenantId,
                        leaseGroupId = existingSchedule.leaseGroupId,
                        propertyId = existingSchedule.propertyId,
                        unitId = existingSchedule.unitId,
                        tenantNameSnapshot = tenantNameSnapshot,
                        propertyNameSnapshot = propertyNameSnapshot,
                        unitNumberSnapshot = unitNumberSnapshot,
                        periodIndex = nextIdx,
                        category = PaymentCategory.CANCELLATION_FEE,
                        title = if (isEn) "Early Cancellation Penalty" else "شرط جزائي / رسوم إلغاء مبكر",
                        dueDate = terminationDate,
                        dueDateMillis = terminationDate.toStartOfDayMillis(),
                        expectedHalalas = cancellationFeeHalalas,
                        status = InstallmentStatusAutoUpdater.resolveInitialStatus(
                            terminationDate,
                            RiyadhDate.fromEpochMillis(nowMillis)
                        ),
                        notes = cleanReason,
                        createdAtMillis = nowMillis
                    )
                )
            }
        }

        val activeExpected = updatedInstallments
            .filter {
                it.status != InstallmentStatus.CANCELLED &&
                    it.approvalState == InstallmentApprovalState.CONFIRMED
            }
            .sumOf { it.expectedHalalas }

        val updatedSchedule = existingSchedule.copy(
            isActive = false,
            totalScheduledHalalas = activeExpected,
            version = existingSchedule.version + 1,
            updatedAtMillis = nowMillis
        )

        val audit = ContractScheduleAuditEntry(
            auditKey = "AUDIT:${existingSchedule.scheduleKey}:TERM:v${updatedSchedule.version}:$nowMillis",
            tenantId = existingSchedule.tenantId,
            scheduleKey = existingSchedule.scheduleKey,
            actionType = "TERMINATE",
            reason = cleanReason,
            previousValuesSummary = "active=${existingSchedule.isActive},totalHalalas=${existingSchedule.totalScheduledHalalas}",
            newValuesSummary = "active=false,terminationDate=${terminationDate.toIsoDate()},totalHalalas=$activeExpected",
            recalculatedInstallmentsCount = if (cancellationFeeHalalas > 0L) 1 else 0,
            preservedPaidCount = paidCount,
            preservedPartialCount = partialCount,
            cancelledInstallmentsCount = cancelledCount,
            createdAtMillis = nowMillis
        )

        return ScheduleModificationOutcome.Success(
            updatedSchedule = updatedSchedule,
            resultingInstallments = updatedInstallments,
            auditEntry = audit
        )
    }
}
