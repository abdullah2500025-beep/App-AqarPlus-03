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
    val planSequence: Int = 0,
    val isCustomSchedule: Boolean = false,
    val isFallback: Boolean = false
) {
    /**
     * Canonical installment code: `<planSequence>/<installmentIndex>` (e.g., `12/2`).
     * Empty when the payment is ad-hoc / not linked to an installment plan.
     */
    fun installmentCode(): String =
        if (planSequence > 0 && index > 0) "$planSequence/$index" else ""

    fun shortLabel(): String = if (total > 0) "$index/$total" else installmentCode()

    fun displayPaymentLabel(lang: String): String {
        return if (lang == "en") {
            if (total > 0) "Payment #$index of $total" else "Payment #$index"
        } else {
            if (total > 0) "دفعة رقم $index من $total" else "دفعة رقم $index"
        }
    }

    fun displayBadgeLabel(lang: String): String {
        return if (lang == "en") {
            if (total > 0) "Payment $index/$total" else "Payment #$index"
        } else {
            if (total > 0) "دفعة $index من $total" else "دفعة #$index"
        }
    }

    fun localizedFull(lang: String): String = displayPaymentLabel(lang)

    fun localizedCombined(lang: String): String = displayPaymentLabel(lang)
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

enum class FinancialBondType {
    CONTRACT_INSTALLMENT,
    BROKERAGE_COMMISSION,
    SECURITY_DEPOSIT,
    CANCELLATION_FEE,
    OTHER_FEE
}

data class BondClassification(
    val bondType: FinancialBondType,
    val effectiveCategory: PaymentCategory,
    val isContractInstallment: Boolean,
    val wasReclassifiedFromLegacy: Boolean = false
)

object PaymentBondClassifier {

    private val rentKeywords = listOf(
        "إيجار", "ايجار", "قسط", "دفعة عقد", "أجرة", "اجرة",
        "rent", "lease payment", "installment"
    )
    private val brokerageKeywords = listOf(
        "عمولة سعي", "عمولة السعي", "عمولة وساطة", "عمولة الوساطة",
        "سعي", "وساطة", "سمسرة", "دلالة", "brokerage", "commission"
    )
    private val depositKeywords = listOf(
        "تأمين مسترد", "مبلغ تأمين", "تأمين عقد", "تأمين الوحدة", "تأمين العقار",
        "تأمين", "تامين", "security deposit", "refundable deposit"
    )
    private val cancellationKeywords = listOf(
        "شرط جزائي", "إلغاء مبكر", "الغاء مبكر", "فسخ مبكر", "فسخ عقد",
        "early cancellation", "termination fee", "cancellation fee", "penalty"
    )

    fun isContractScheduleInstallment(inst: ScheduledInstallmentEntity): Boolean {
        return inst.status != InstallmentStatus.CANCELLED.name &&
            inst.category == PaymentCategory.RENT.name
    }

    fun canCategoryCarryContractSequence(
        category: PaymentCategory,
        linkedInstallment: ScheduledInstallmentEntity? = null
    ): Boolean {
        return when (category) {
            PaymentCategory.RENT -> linkedInstallment == null || linkedInstallment.category == PaymentCategory.RENT.name
            PaymentCategory.DEBT -> linkedInstallment?.category == PaymentCategory.RENT.name
            else -> false
        }
    }

    fun detectUnambiguousFeeCategoryFromNotes(notes: String): PaymentCategory? {
        val text = notes.trim().lowercase()
        if (text.isBlank()) return null
        if (rentKeywords.any { text.contains(it) }) return null

        val hasBrokerage = brokerageKeywords.any { text.contains(it) }
        val hasDeposit = depositKeywords.any { text.contains(it) }
        val hasCancellation = cancellationKeywords.any { text.contains(it) }

        val matchCount = listOf(hasBrokerage, hasDeposit, hasCancellation).count { it }
        if (matchCount != 1) return null

        return when {
            hasBrokerage -> PaymentCategory.BROKERAGE_FEE
            hasDeposit -> PaymentCategory.SECURITY_DEPOSIT
            hasCancellation -> PaymentCategory.CANCELLATION_FEE
            else -> null
        }
    }

    private fun hasValidInstallmentCodeFormat(rawCode: String): Boolean {
        val parts = rawCode.trim().split("/")
        if (parts.size != 2) return false
        val seq = parts[0].toIntOrNull() ?: return false
        val idx = parts[1].toIntOrNull() ?: return false
        return seq > 0 && idx > 0
    }

    private fun bondTypeForCategory(category: PaymentCategory): FinancialBondType = when (category) {
        PaymentCategory.RENT -> FinancialBondType.CONTRACT_INSTALLMENT
        PaymentCategory.BROKERAGE_FEE -> FinancialBondType.BROKERAGE_COMMISSION
        PaymentCategory.SECURITY_DEPOSIT -> FinancialBondType.SECURITY_DEPOSIT
        PaymentCategory.CANCELLATION_FEE -> FinancialBondType.CANCELLATION_FEE
        PaymentCategory.ADVANCE, PaymentCategory.DEBT, PaymentCategory.OTHER_FEE -> FinancialBondType.OTHER_FEE
    }

    fun classifyPayment(
        payment: PaymentEntity,
        installmentsById: Map<Long, ScheduledInstallmentEntity> = emptyMap()
    ): BondClassification {
        val linkedInst = payment.installmentId?.let { installmentsById[it] }
        return when (payment.categoryEnum) {
            PaymentCategory.BROKERAGE_FEE -> BondClassification(
                bondType = FinancialBondType.BROKERAGE_COMMISSION,
                effectiveCategory = PaymentCategory.BROKERAGE_FEE,
                isContractInstallment = false
            )
            PaymentCategory.SECURITY_DEPOSIT -> BondClassification(
                bondType = FinancialBondType.SECURITY_DEPOSIT,
                effectiveCategory = PaymentCategory.SECURITY_DEPOSIT,
                isContractInstallment = false
            )
            PaymentCategory.CANCELLATION_FEE -> BondClassification(
                bondType = FinancialBondType.CANCELLATION_FEE,
                effectiveCategory = PaymentCategory.CANCELLATION_FEE,
                isContractInstallment = false
            )
            PaymentCategory.OTHER_FEE -> BondClassification(
                bondType = FinancialBondType.OTHER_FEE,
                effectiveCategory = PaymentCategory.OTHER_FEE,
                isContractInstallment = false
            )
            PaymentCategory.ADVANCE -> {
                val hint = detectUnambiguousFeeCategoryFromNotes(payment.notes)
                when (hint) {
                    PaymentCategory.SECURITY_DEPOSIT -> BondClassification(
                        bondType = FinancialBondType.SECURITY_DEPOSIT,
                        effectiveCategory = PaymentCategory.SECURITY_DEPOSIT,
                        isContractInstallment = false,
                        wasReclassifiedFromLegacy = true
                    )
                    PaymentCategory.BROKERAGE_FEE -> BondClassification(
                        bondType = FinancialBondType.BROKERAGE_COMMISSION,
                        effectiveCategory = PaymentCategory.BROKERAGE_FEE,
                        isContractInstallment = false,
                        wasReclassifiedFromLegacy = true
                    )
                    else -> BondClassification(
                        bondType = FinancialBondType.OTHER_FEE,
                        effectiveCategory = PaymentCategory.ADVANCE,
                        isContractInstallment = false
                    )
                }
            }
            PaymentCategory.DEBT -> {
                when {
                    linkedInst != null && linkedInst.category == PaymentCategory.RENT.name -> BondClassification(
                        bondType = FinancialBondType.CONTRACT_INSTALLMENT,
                        effectiveCategory = PaymentCategory.DEBT,
                        isContractInstallment = true
                    )
                    linkedInst != null -> {
                        val linkedCat = PaymentCategory.entries.find { it.name == linkedInst.category }
                            ?: PaymentCategory.OTHER_FEE
                        BondClassification(
                            bondType = bondTypeForCategory(linkedCat),
                            effectiveCategory = PaymentCategory.DEBT,
                            isContractInstallment = false
                        )
                    }
                    payment.scheduleId != null && hasValidInstallmentCodeFormat(payment.installmentCode) -> {
                        val hint = detectUnambiguousFeeCategoryFromNotes(payment.notes)
                        if (hint != null) {
                            BondClassification(
                                bondType = bondTypeForCategory(hint),
                                effectiveCategory = PaymentCategory.DEBT,
                                isContractInstallment = false
                            )
                        } else {
                            BondClassification(
                                bondType = FinancialBondType.CONTRACT_INSTALLMENT,
                                effectiveCategory = PaymentCategory.DEBT,
                                isContractInstallment = true
                            )
                        }
                    }
                    else -> {
                        val hint = detectUnambiguousFeeCategoryFromNotes(payment.notes)
                        BondClassification(
                            bondType = hint?.let(::bondTypeForCategory) ?: FinancialBondType.OTHER_FEE,
                            effectiveCategory = PaymentCategory.DEBT,
                            isContractInstallment = false
                        )
                    }
                }
            }
            PaymentCategory.RENT -> {
                if (linkedInst != null) {
                    if (linkedInst.category == PaymentCategory.RENT.name) {
                        BondClassification(
                            bondType = FinancialBondType.CONTRACT_INSTALLMENT,
                            effectiveCategory = PaymentCategory.RENT,
                            isContractInstallment = true
                        )
                    } else {
                        val linkedCat = PaymentCategory.entries.find { it.name == linkedInst.category }
                            ?: PaymentCategory.OTHER_FEE
                        BondClassification(
                            bondType = bondTypeForCategory(linkedCat),
                            effectiveCategory = linkedCat,
                            isContractInstallment = false,
                            wasReclassifiedFromLegacy = true
                        )
                    }
                } else if (payment.scheduleId != null) {
                    BondClassification(
                        bondType = FinancialBondType.CONTRACT_INSTALLMENT,
                        effectiveCategory = PaymentCategory.RENT,
                        isContractInstallment = true
                    )
                } else {
                    val hint = detectUnambiguousFeeCategoryFromNotes(payment.notes)
                    if (hint != null) {
                        BondClassification(
                            bondType = bondTypeForCategory(hint),
                            effectiveCategory = hint,
                            isContractInstallment = false,
                            wasReclassifiedFromLegacy = true
                        )
                    } else {
                        BondClassification(
                            bondType = FinancialBondType.CONTRACT_INSTALLMENT,
                            effectiveCategory = PaymentCategory.RENT,
                            isContractInstallment = true
                        )
                    }
                }
            }
        }
    }
}

data class PaymentSequenceResolution(
    val paymentSequenceById: Map<Long, PaymentSequenceInfo>,
    val installmentSequenceById: Map<Long, PaymentSequenceInfo>,
    val collectionSequenceById: Map<Long, PaymentSequenceInfo> = emptyMap(),
    val tenantProgressById: Map<Long, TenantPaymentProgress>,
    val bondClassificationsByPaymentId: Map<Long, BondClassification> = emptyMap(),
    private val installmentsByIdSnapshot: Map<Long, ScheduledInstallmentEntity> = emptyMap()
) {
    fun sequenceForPayment(paymentId: Long): PaymentSequenceInfo? = paymentSequenceById[paymentId]
    fun sequenceForInstallment(installmentId: Long): PaymentSequenceInfo? = installmentSequenceById[installmentId]
    fun sequenceForCollection(collectionId: Long): PaymentSequenceInfo? = collectionSequenceById[collectionId]
    fun progressForTenant(tenantId: Long): TenantPaymentProgress? = tenantProgressById[tenantId]
    fun classificationForPayment(payment: PaymentEntity): BondClassification =
        bondClassificationsByPaymentId[payment.id]
            ?: PaymentBondClassifier.classifyPayment(payment, installmentsByIdSnapshot)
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
        val collectionSeqMap = linkedMapOf<Long, PaymentSequenceInfo>()
        val tenantProgressMap = linkedMapOf<Long, TenantPaymentProgress>()

        // Deterministic planSequence assignment for schedules: use persisted planSequence > 0,
        // or derive deterministic sequence after max explicit planSequence for legacy schedules.
        val orderedSchedules = schedules.sortedWith(compareBy({ it.createdAtMillis }, { it.id }))
        val maxPersistedSeq = orderedSchedules.maxOfOrNull { it.planSequence.coerceAtLeast(0) } ?: 0
        var nextFallbackSeq = maxPersistedSeq + 1
        val effectivePlanSeqByScheduleId = linkedMapOf<Long, Int>()
        orderedSchedules.forEach { sch ->
            val seq = if (sch.planSequence > 0) {
                sch.planSequence
            } else {
                nextFallbackSeq++
            }
            effectivePlanSeqByScheduleId[sch.id] = seq
        }

        val schedulesById = schedules.associateBy { it.id }
        val customSchedulesByTenant = customSchedules.groupBy { it.tenantId }
        val installmentsById = installments.associateBy { it.id }

        val bondClassificationMap = linkedMapOf<Long, BondClassification>()
        payments.forEach { pay ->
            bondClassificationMap[pay.id] = PaymentBondClassifier.classifyPayment(pay, installmentsById)
        }

        // ONLY contract rent schedule installments (category == RENT, non-CANCELLED) count toward
        // contract payment totals and 1..N installment numbering. Brokerage fees, security deposits,
        // cancellation fees, and other extra fees are strictly excluded from contract numbering.
        val activeContractInstallments = installments.filter {
            PaymentBondClassifier.isContractScheduleInstallment(it)
        }

        // Group canonical V14 contract installments by scheduleId (or synthetic negative key per tenant if scheduleId == null)
        val installmentsByScheduleGroup = activeContractInstallments.groupBy { inst ->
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
            val resolvedPlanSeq = if (groupKey > 0L) {
                effectivePlanSeqByScheduleId[groupKey] ?: scheduleEntity?.planSequence ?: 0
            } else {
                0
            }
            val isCustom = scheduleEntity?.cycle == PaymentCycle.CUSTOM.name ||
                ordered.any { it.originType == InstallmentOriginType.LEGACY_CUSTOM_SCHEDULE.name }

            val total = ordered.size
            if (total > 0) {
                ordered.forEachIndexed { idx, inst ->
                    val info = PaymentSequenceInfo(
                        index = idx + 1,
                        total = total,
                        planSequence = resolvedPlanSeq,
                        isCustomSchedule = isCustom,
                        isFallback = false
                    )
                    installmentSeqMap[inst.id] = info
                    inst.legacyPaymentId?.let { payId ->
                        val cls = bondClassificationMap[payId]
                        if (cls == null || cls.isContractInstallment) {
                            paymentSeqMap[payId] = info
                        }
                    }
                }
            }
        }

        // Link collection transactions pointing to an installmentId.
        // Multiple partial transfers linked to the SAME installmentId share that installment's exact
        // planSequence/installmentIndex (e.g. 12/2) without advancing or shifting indices.
        collections.forEach { tx ->
            val targetInstId = tx.installmentId ?: return@forEach
            val info = installmentSeqMap[targetInstId] ?: return@forEach
            collectionSeqMap[tx.id] = info
            tx.legacyPaymentId?.let { legacyPayId ->
                val cls = bondClassificationMap[legacyPayId]
                if (cls == null || cls.isContractInstallment) {
                    paymentSeqMap[legacyPayId] = info
                }
            }
        }

        // Link ONLY contract installment PaymentEntity records (RENT or DEBT tied to a RENT installment).
        // Brokerage commissions, security deposits, cancellation fees, and other extra fees MUST NEVER
        // receive a contract payment index or inflate contract totals.
        payments.forEach { pay ->
            val classification = bondClassificationMap[pay.id]
                ?: PaymentBondClassifier.classifyPayment(pay, installmentsById)
            if (!classification.isContractInstallment) return@forEach

            if (!paymentSeqMap.containsKey(pay.id)) {
                val linkedInstId = pay.installmentId
                val fromInst = linkedInstId?.let { installmentSeqMap[it] }
                if (fromInst != null) {
                    paymentSeqMap[pay.id] = fromInst
                } else {
                    val parts = pay.installmentCode.trim().split("/").takeIf { it.size == 2 }
                    val parsedPlanSeq = parts?.get(0)?.toIntOrNull() ?: 0
                    val parsedInstIdx = parts?.get(1)?.toIntOrNull() ?: 0

                    val matchedScheduleId = pay.scheduleId?.takeIf { orderedByScheduleGroup.containsKey(it) }
                        ?: parsedPlanSeq.takeIf { it > 0 }?.let { seq ->
                            effectivePlanSeqByScheduleId.entries.firstOrNull { (schId, effSeq) ->
                                effSeq == seq && (pay.tenantId == null || schedulesById[schId]?.tenantId == pay.tenantId)
                            }?.key
                        }

                    val scheduleInstallments = matchedScheduleId?.let { orderedByScheduleGroup[it] }.orEmpty()
                    if (scheduleInstallments.isNotEmpty()) {
                        val matchedInst = scheduleInstallments.firstOrNull { inst ->
                            parsedInstIdx > 0 && inst.periodIndex == parsedInstIdx
                        } ?: scheduleInstallments.firstOrNull { inst ->
                            inst.category == PaymentCategory.RENT.name &&
                                kotlin.math.abs(inst.dueDateMillis - pay.dueDateMillis) <= 43_200_000L
                        }
                        if (matchedInst != null) {
                            installmentSeqMap[matchedInst.id]?.let { info ->
                                paymentSeqMap[pay.id] = info
                            }
                        } else if (parsedInstIdx > 0) {
                            val schSeq = effectivePlanSeqByScheduleId[matchedScheduleId] ?: parsedPlanSeq
                            val boundedIndex = parsedInstIdx.coerceIn(1, scheduleInstallments.size)
                            paymentSeqMap[pay.id] = PaymentSequenceInfo(
                                index = boundedIndex,
                                total = scheduleInstallments.size,
                                planSequence = schSeq,
                                isCustomSchedule = false,
                                isFallback = false
                            )
                        }
                    } else if (parsedPlanSeq > 0 && parsedInstIdx > 0) {
                        paymentSeqMap[pay.id] = PaymentSequenceInfo(
                            index = parsedInstIdx,
                            total = 0,
                            planSequence = parsedPlanSeq,
                            isCustomSchedule = false,
                            isFallback = true
                        )
                    }
                }
            }
        }

        // Compute V14 Tenant Payment Progress strictly from real contract RENT installments.
        val tenantIdsWithSchedules = buildSet {
            schedules.forEach { if (it.tenantId > 0L) add(it.tenantId) }
            activeContractInstallments.forEach { it.tenantId?.let { tid -> if (tid > 0L) add(tid) } }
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

        // Only match custom schedules if a tenant explicitly has CustomScheduleItemEntity records
        // without a V14 PaymentScheduleEntity. Unlinked ad-hoc payments NEVER receive installment numbers.
        val customOnlyTenantIds = customSchedulesByTenant.keys.filter { it > 0L }
        val paymentsByTenant = payments.groupBy { it.tenantId }

        customOnlyTenantIds.forEach { tenantId ->
            val hasV14Progress = tenantProgressMap.containsKey(tenantId)
            val tenantCustom = customSchedulesByTenant[tenantId].orEmpty()
                .sortedWith(compareBy({ it.dueDateMillis }, { it.id }))
            if (tenantCustom.isEmpty()) return@forEach

            val tenantRentPayments = paymentsByTenant[tenantId].orEmpty()
                .filter { pay ->
                    val cls = bondClassificationMap[pay.id]
                    cls?.isContractInstallment == true && cls.effectiveCategory == PaymentCategory.RENT
                }
                .sortedWith(compareBy({ it.dueDateMillis }, { it.createdAt }, { it.id }))

            val total = tenantCustom.size
            tenantRentPayments.forEach { pay ->
                if (!paymentSeqMap.containsKey(pay.id)) {
                    val matchIdx = matchCustomItemIndex(pay, tenantCustom)
                    if (matchIdx >= 0) {
                        paymentSeqMap[pay.id] = PaymentSequenceInfo(
                            index = matchIdx + 1,
                            total = total,
                            planSequence = 1,
                            isCustomSchedule = true,
                            isFallback = true
                        )
                    }
                }
            }

            if (!hasV14Progress) {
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
                    hasSchedule = true
                )
            }
        }

        return PaymentSequenceResolution(
            paymentSequenceById = paymentSeqMap,
            installmentSequenceById = installmentSeqMap,
            collectionSequenceById = collectionSeqMap,
            tenantProgressById = tenantProgressMap,
            bondClassificationsByPaymentId = bondClassificationMap,
            installmentsByIdSnapshot = installmentsById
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
        return customItems.indices.minByOrNull { idx ->
            kotlin.math.abs(customItems[idx].dueDateMillis - payment.dueDateMillis)
        } ?: -1
    }

    private val ScheduledInstallmentEntity.resolvedStatus: InstallmentStatus
        get() = InstallmentStatus.entries.find { it.name == status } ?: InstallmentStatus.SCHEDULED
}
