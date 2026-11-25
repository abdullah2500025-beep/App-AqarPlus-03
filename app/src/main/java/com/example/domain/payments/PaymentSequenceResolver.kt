package com.example.domain.payments

import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.ScheduledInstallmentEntity

data class PaymentSequenceInfo(
    val index: Int,
    val total: Int,
    val isCustomSchedule: Boolean = false,
    val isFallback: Boolean = false
) {
    fun shortLabel(): String = "$index/$total"

    fun localizedFull(lang: String): String =
        if (lang == "en") "Payment $index of $total" else "الدفعة $index من $total"

    fun localizedCombined(lang: String): String =
        if (lang == "en") "Payment $index of $total ($index/$total)" else "الدفعة $index من $total ($index/$total)"
}

data class TenantPaymentProgress(
    val totalInstallments: Int,
    val paidCount: Int,
    val remainingCount: Int,
    val partialCount: Int,
    val lastPaidIndex: Int?,
    val nextDueIndex: Int?,
    val hasSchedule: Boolean
) {
    fun localizedCompactSummary(lang: String): String {
        if (!hasSchedule || totalInstallments <= 0) return ""
        return if (lang == "en") {
            when {
                paidCount >= totalInstallments -> "Completed $paidCount/$totalInstallments installments"
                lastPaidIndex != null && nextDueIndex != null ->
                    "Paid $paidCount/$totalInstallments (Last #$lastPaidIndex) • Next #$nextDueIndex"
                nextDueIndex != null ->
                    "Paid $paidCount/$totalInstallments • Next #$nextDueIndex of $totalInstallments"
                else -> "Paid $paidCount/$totalInstallments • Remaining $remainingCount"
            }
        } else {
            when {
                paidCount >= totalInstallments -> "مكتمل السداد $paidCount من $totalInstallments"
                lastPaidIndex != null && nextDueIndex != null ->
                    "المدفوعة $paidCount من $totalInstallments (آخرها #$lastPaidIndex) • القادمة $nextDueIndex من $totalInstallments"
                nextDueIndex != null ->
                    "المدفوعة $paidCount من $totalInstallments • القادمة $nextDueIndex من $totalInstallments"
                else -> "المدفوعة $paidCount من $totalInstallments • المتبقي $remainingCount"
            }
        }
    }
}

data class PaymentSequenceResolution(
    val paymentSequenceById: Map<Long, PaymentSequenceInfo>,
    val installmentSequenceById: Map<Long, PaymentSequenceInfo>,
    val tenantProgressById: Map<Long, TenantPaymentProgress>
) {
    fun sequenceForPayment(paymentId: Long): PaymentSequenceInfo? = paymentSequenceById[paymentId]
    fun sequenceForInstallment(installmentId: Long): PaymentSequenceInfo? = installmentSequenceById[installmentId]
    fun progressForTenant(tenantId: Long): TenantPaymentProgress? = tenantProgressById[tenantId]
}

object PaymentSequenceResolver {

    fun resolve(
        payments: List<PaymentEntity>,
        schedules: List<PaymentScheduleEntity>,
        installments: List<ScheduledInstallmentEntity>,
        collections: List<PaymentCollectionTransactionEntity>,
        customSchedules: List<CustomScheduleItemEntity>
    ): PaymentSequenceResolution {
        val paymentSeqMap = linkedMapOf<Long, PaymentSequenceInfo>()
        val installmentSeqMap = linkedMapOf<Long, PaymentSequenceInfo>()
        val tenantProgressMap = linkedMapOf<Long, TenantPaymentProgress>()

        val schedulesById = schedules.associateBy { it.id }
        val customSchedulesByTenant = customSchedules.groupBy { it.tenantId }

        val activeInstallments = installments.filter {
            it.resolvedStatus != InstallmentStatus.CANCELLED
        }

        // Group canonical V14 installments by scheduleId (or synthetic negative key per tenant if scheduleId == null)
        val installmentsByScheduleGroup = activeInstallments.groupBy { inst ->
            inst.scheduleId ?: -(inst.tenantId ?: 0L)
        }

        val orderedByScheduleGroup = linkedMapOf<Long, List<ScheduledInstallmentEntity>>()
        installmentsByScheduleGroup.forEach { (groupKey, groupList) ->
            val ordered = groupList.sortedWith(
                compareBy<ScheduledInstallmentEntity>(
                    { it.periodIndex },
                    { it.dueDateMillis },
                    { it.id }
                )
            )
            orderedByScheduleGroup[groupKey] = ordered

            val scheduleEntity = if (groupKey > 0L) schedulesById[groupKey] else null
            val isCustom = scheduleEntity?.cycle == PaymentCycle.CUSTOM.name ||
                ordered.any { it.originType == InstallmentOriginType.LEGACY_CUSTOM_SCHEDULE.name }

            val total = ordered.size
            if (total > 0) {
                ordered.forEachIndexed { idx, inst ->
                    val info = PaymentSequenceInfo(
                        index = idx + 1,
                        total = total,
                        isCustomSchedule = isCustom,
                        isFallback = false
                    )
                    installmentSeqMap[inst.id] = info
                    inst.legacyPaymentId?.let { payId ->
                        paymentSeqMap[payId] = info
                    }
                }
            }
        }

        // Link collection transactions pointing to an installmentId via tx.legacyPaymentId.
        // Multiple partial transfers linked to the SAME installmentId automatically receive
        // that installment's exact sequence info without advancing or shifting indices.
        collections.forEach { tx ->
            val legacyPayId = tx.legacyPaymentId ?: return@forEach
            val targetInstId = tx.installmentId ?: return@forEach
            val info = installmentSeqMap[targetInstId] ?: return@forEach
            paymentSeqMap[legacyPayId] = info
        }

        // Compute V14 Tenant Payment Progress strictly from real PAID installments.
        val tenantIdsWithSchedules = buildSet {
            schedules.forEach { if (it.tenantId > 0L) add(it.tenantId) }
            activeInstallments.forEach { it.tenantId?.let { tid -> if (tid > 0L) add(tid) } }
        }

        tenantIdsWithSchedules.forEach { tenantId ->
            val preferredSchedule = schedules
                .filter { it.tenantId == tenantId }
                .sortedWith(
                    compareByDescending<PaymentScheduleEntity> { it.isActive }
                        .thenByDescending { it.updatedAtMillis }
                        .thenByDescending { it.id }
                )
                .firstOrNull()

            val ordered = if (preferredSchedule != null) {
                orderedByScheduleGroup[preferredSchedule.id].orEmpty()
            } else {
                orderedByScheduleGroup[-tenantId].orEmpty()
            }

            if (ordered.isNotEmpty()) {
                val total = ordered.size
                val paidCount = ordered.count { it.resolvedStatus == InstallmentStatus.PAID }
                val partialCount = ordered.count { it.resolvedStatus == InstallmentStatus.PARTIALLY_PAID }
                val remainingCount = (total - paidCount).coerceAtLeast(0)
                val lastPaidIdx = ordered.indexOfLast { it.resolvedStatus == InstallmentStatus.PAID }
                    .takeIf { it >= 0 }
                    ?.plus(1)
                val nextDueIdx = ordered.indexOfFirst { it.resolvedStatus != InstallmentStatus.PAID }
                    .takeIf { it >= 0 }
                    ?.plus(1)

                tenantProgressMap[tenantId] = TenantPaymentProgress(
                    totalInstallments = total,
                    paidCount = paidCount,
                    remainingCount = remainingCount,
                    partialCount = partialCount,
                    lastPaidIndex = lastPaidIdx,
                    nextDueIndex = nextDueIdx,
                    hasSchedule = true
                )
            }
        }

        // Safe, deterministic fallback for legacy / non-V14-migrated tenants or custom schedules.
        val paymentsByTenant = payments.groupBy { it.tenantId }
        val allCandidateTenantIds = buildSet {
            paymentsByTenant.keys.filterNotNull().forEach { add(it) }
            customSchedulesByTenant.keys.forEach { add(it) }
        }

        allCandidateTenantIds.forEach { tenantId ->
            val hasV14Progress = tenantProgressMap.containsKey(tenantId)
            val tenantCustom = customSchedulesByTenant[tenantId].orEmpty()
                .sortedWith(compareBy({ it.dueDateMillis }, { it.id }))
            val tenantRentPayments = paymentsByTenant[tenantId].orEmpty()
                .filter { it.categoryEnum == PaymentCategory.RENT }
                .sortedWith(compareBy({ it.dueDateMillis }, { it.createdAt }, { it.id }))

            // Assign sequence to any rent payments not already resolved via V14 relations
            if (tenantCustom.isNotEmpty()) {
                val total = tenantCustom.size
                tenantRentPayments.forEach { pay ->
                    if (!paymentSeqMap.containsKey(pay.id)) {
                        val matchIdx = matchCustomItemIndex(pay, tenantCustom)
                        if (matchIdx >= 0) {
                            paymentSeqMap[pay.id] = PaymentSequenceInfo(
                                index = matchIdx + 1,
                                total = total,
                                isCustomSchedule = true,
                                isFallback = true
                            )
                        }
                    }
                }
            } else if (tenantRentPayments.size > 1) {
                val total = tenantRentPayments.size
                tenantRentPayments.forEachIndexed { idx, pay ->
                    if (!paymentSeqMap.containsKey(pay.id)) {
                        paymentSeqMap[pay.id] = PaymentSequenceInfo(
                            index = idx + 1,
                            total = total,
                            isCustomSchedule = false,
                            isFallback = true
                        )
                    }
                }
            }

            if (!hasV14Progress) {
                if (tenantRentPayments.isNotEmpty()) {
                    val total = maxOf(tenantCustom.size, tenantRentPayments.size)
                    val paidCount = tenantRentPayments.count { it.statusEnum == PaymentStatus.PAID }
                    val remainingCount = (total - paidCount).coerceAtLeast(0)
                    val lastPaidIdx = tenantRentPayments.indexOfLast { it.statusEnum == PaymentStatus.PAID }
                        .takeIf { it >= 0 }
                        ?.let { idx -> paymentSeqMap[tenantRentPayments[idx].id]?.index ?: (idx + 1) }
                    val nextDueIdx = tenantRentPayments.indexOfFirst { it.statusEnum != PaymentStatus.PAID }
                        .takeIf { it >= 0 }
                        ?.let { idx -> paymentSeqMap[tenantRentPayments[idx].id]?.index ?: (idx + 1) }

                    tenantProgressMap[tenantId] = TenantPaymentProgress(
                        totalInstallments = total,
                        paidCount = paidCount,
                        remainingCount = remainingCount,
                        partialCount = 0,
                        lastPaidIndex = lastPaidIdx,
                        nextDueIndex = nextDueIdx,
                        hasSchedule = total > 0
                    )
                } else if (tenantCustom.isNotEmpty()) {
                    tenantProgressMap[tenantId] = TenantPaymentProgress(
                        totalInstallments = tenantCustom.size,
                        paidCount = 0,
                        remainingCount = tenantCustom.size,
                        partialCount = 0,
                        lastPaidIndex = null,
                        nextDueIndex = 1,
                        hasSchedule = true
                    )
                }
            }
        }

        return PaymentSequenceResolution(
            paymentSequenceById = paymentSeqMap,
            installmentSequenceById = installmentSeqMap,
            tenantProgressById = tenantProgressMap
        )
    }

    private fun matchCustomItemIndex(
        payment: PaymentEntity,
        customItems: List<CustomScheduleItemEntity>
    ): Int {
        val sameDateIndices = customItems.indices.filter { idx ->
            kotlin.math.abs(customItems[idx].dueDateMillis - payment.dueDateMillis) <= 43_200_000L
        }
        if (sameDateIndices.size == 1) return sameDateIndices.first()
        if (sameDateIndices.size > 1) {
            return sameDateIndices.minByOrNull { idx ->
                kotlin.math.abs(customItems[idx].amount - payment.amount)
            } ?: sameDateIndices.first()
        }
        // Fallback nearest by date if no exact day match
        return customItems.indices.minByOrNull { idx ->
            kotlin.math.abs(customItems[idx].dueDateMillis - payment.dueDateMillis)
        } ?: -1
    }

    private val ScheduledInstallmentEntity.resolvedStatus: InstallmentStatus
        get() = InstallmentStatus.entries.find { it.name == status } ?: InstallmentStatus.SCHEDULED
}
