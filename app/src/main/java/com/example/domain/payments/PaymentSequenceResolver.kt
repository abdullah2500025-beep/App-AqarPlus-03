package com.example.domain.payments

import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.RentBasis
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import kotlin.math.abs
import kotlin.math.roundToLong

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

    private val explicitAdvanceKeywords = listOf(
        "دفعة مقدمة", "تأمين ومقدم", "مبلغ مقدم", "عربون",
        "earnest", "advance payment"
    )

    fun detectUnambiguousFeeCategoryFromNotes(notes: String): PaymentCategory? {
        val text = notes.trim().lowercase()
        if (text.isBlank()) return null
        if (rentKeywords.any { text.contains(it) }) return null
        if (explicitAdvanceKeywords.any { text.contains(it) }) return null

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
                when {
                    hint == PaymentCategory.SECURITY_DEPOSIT -> BondClassification(
                        bondType = FinancialBondType.SECURITY_DEPOSIT,
                        effectiveCategory = PaymentCategory.SECURITY_DEPOSIT,
                        isContractInstallment = false,
                        wasReclassifiedFromLegacy = true
                    )
                    hint == PaymentCategory.BROKERAGE_FEE -> BondClassification(
                        bondType = FinancialBondType.BROKERAGE_COMMISSION,
                        effectiveCategory = PaymentCategory.BROKERAGE_FEE,
                        isContractInstallment = false,
                        wasReclassifiedFromLegacy = true
                    )
                    hint == PaymentCategory.CANCELLATION_FEE -> BondClassification(
                        bondType = FinancialBondType.CANCELLATION_FEE,
                        effectiveCategory = PaymentCategory.CANCELLATION_FEE,
                        isContractInstallment = false,
                        wasReclassifiedFromLegacy = true
                    )
                    ReceiptProvenance.isConfirmedContractAdvance(payment) -> BondClassification(
                        bondType = FinancialBondType.CONTRACT_INSTALLMENT,
                        effectiveCategory = PaymentCategory.ADVANCE,
                        isContractInstallment = true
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
            if (tx.allocationStatus == CollectionAllocationStatus.REVERSED.name) return@forEach
            val targetInstId = tx.installmentId ?: return@forEach
            val info = installmentSeqMap[targetInstId] ?: return@forEach
            collectionSeqMap[tx.id] = info
            tx.legacyPaymentId?.let { legacyPayId ->
                val cls = bondClassificationMap[legacyPayId]
                if (cls == null || cls.isContractInstallment) {
                    val existing = paymentSeqMap[legacyPayId]
                    val shouldReplace = existing == null ||
                        info.planSequence < existing.planSequence ||
                        (info.planSequence == existing.planSequence && info.index < existing.index)
                    if (shouldReplace) {
                        paymentSeqMap[legacyPayId] = info
                    }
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
                val nextDueIdx = tenantRentPayments.indexOfFirst { it.isUnpaidOpen }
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

enum class UnitRentSource {
    ACTIVE_CONTRACT_SCHEDULE,
    ACTIVE_TENANT_TERMS,
    UNIT_ASKING_PRICE,
    UNLEASED_NO_PRICE,
    UNAVAILABLE_NOT_ELIGIBLE
}

data class UnitAnnualRentResolution(
    val unitId: Long,
    val source: UnitRentSource,
    val annualRentAmount: Double?,
    val contractTotalRentAmount: Double? = null,
    val perInstallmentAmount: Double? = null,
    val cycle: PaymentCycle? = null,
    val installmentCount: Int = 0,
    val leaseStartMillis: Long? = null,
    val leaseEndMillis: Long? = null,
    val leaseDays: Int = 0,
    val isMultiUnitSharedLease: Boolean = false,
    val sharedUnitCount: Int = 1,
    val activeTenantId: Long? = null,
    val activeTenantName: String? = null,
    val activeScheduleId: Long? = null
) {
    val isActiveLease: Boolean
        get() = source == UnitRentSource.ACTIVE_CONTRACT_SCHEDULE || source == UnitRentSource.ACTIVE_TENANT_TERMS

    val isAskingPrice: Boolean
        get() = source == UnitRentSource.UNIT_ASKING_PRICE

    val periodsPerYear: Int?
        get() = when (cycle) {
            PaymentCycle.MONTHLY -> 12
            PaymentCycle.QUARTERLY -> 4
            PaymentCycle.SEMI_ANNUALLY -> 2
            PaymentCycle.ANNUALLY -> 1
            PaymentCycle.CUSTOM, null -> null
        }
}

sealed class UnitContractHistoryItem {
    abstract val sortTimestampMillis: Long

    data class PreviousTenantContract(
        val tenant: TenantEntity,
        val annualizedRentAmount: Double?,
        val perInstallmentAmount: Double,
        val cycle: PaymentCycle,
        val preservedPaidInstallmentsCount: Int,
        val preservedTotalInstallmentsCount: Int,
        override val sortTimestampMillis: Long
    ) : UnitContractHistoryItem()

    data class ContractAuditRecord(
        val auditLog: ContractScheduleAuditLogEntity,
        val tenantName: String,
        val previousRentAmount: Double?,
        val previousCycle: PaymentCycle?,
        val previousEndIso: String?,
        val newRentAmount: Double?,
        val newCycle: PaymentCycle?,
        val newEndIso: String?,
        override val sortTimestampMillis: Long
    ) : UnitContractHistoryItem()
}

/**
 * Computes authoritative annual rent and contract history for a property unit using existing
 * contract schedules, RENT-only scheduled installments, active tenant terms, and fallback RENT payments.
 *
 * Rules:
 * - When an active contract exists, NEVER falls back to stale `UnitEntity.rentAmount`.
 * - Strictly excludes brokerage fees, security deposits, cancellation penalties, debts, and extra fees.
 * - Normalizes multi-payment cycles and non-1-year lease durations cleanly to an annual figure.
 * - Treats unleased units safely without displaying misleading `0.00` or stale contract amounts.
 */
object UnitAnnualRentResolver {

    fun resolve(
        unit: UnitEntity,
        tenants: List<TenantEntity>,
        schedules: List<PaymentScheduleEntity>,
        installments: List<ScheduledInstallmentEntity>,
        customSchedules: List<CustomScheduleItemEntity> = emptyList(),
        payments: List<PaymentEntity> = emptyList()
    ): UnitAnnualRentResolution {
        val activeTenant = tenants
            .filter { it.isActive && unit.id in it.allUnitIds }
            .sortedWith(compareByDescending<TenantEntity> { it.leaseStartMillis }.thenByDescending { it.id })
            .firstOrNull()

        if (activeTenant == null) {
            return resolveUnleasedUnit(unit)
        }

        val sharedUnits = activeTenant.allUnitIds.distinct()
        val isMultiUnitShared = sharedUnits.size > 1
        val sharedCount = sharedUnits.size.coerceAtLeast(1)

        val tenantSchedules = schedules
            .filter { it.tenantId == activeTenant.id }
            .sortedWith(
                compareByDescending<PaymentScheduleEntity> { it.isActive }
                    .thenByDescending { it.updatedAtMillis }
                    .thenByDescending { it.id }
            )
        val activeSchedule = tenantSchedules.firstOrNull { it.isActive } ?: tenantSchedules.firstOrNull()

        val installmentsById = installments.associateBy { it.id }
        val activeRentInstallments = if (activeSchedule != null) {
            installments.filter {
                it.scheduleId == activeSchedule.id &&
                    PaymentBondClassifier.isContractScheduleInstallment(it)
            }
        } else {
            installments.filter {
                it.tenantId == activeTenant.id &&
                    PaymentBondClassifier.isContractScheduleInstallment(it)
            }
        }.sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }, { it.id }))

        val tenantCustomItems = customSchedules
            .filter { it.tenantId == activeTenant.id && it.amount > 0.0 }
            .sortedWith(compareBy({ it.dueDateMillis }, { it.id }))

        val tenantRentPayments = payments
            .filter { pay ->
                pay.tenantId == activeTenant.id &&
                    PaymentBondClassifier.classifyPayment(pay, installmentsById).let {
                        it.isContractInstallment && it.effectiveCategory == PaymentCategory.RENT
                    }
            }
            .sortedWith(compareBy({ it.dueDateMillis }, { it.createdAt }, { it.id }))

        val resolvedCycle = activeSchedule?.let { sch ->
            PaymentCycle.entries.find { it.name == sch.cycle }
        } ?: activeTenant.cycleEnum

        val leaseStartMillis = activeSchedule?.leaseStartMillis ?: activeTenant.leaseStartMillis
        val leaseEndMillis = activeSchedule?.leaseEndMillis ?: activeTenant.leaseEndMillis
        val startDate = RiyadhDate.fromEpochMillis(leaseStartMillis)
        val endDate = RiyadhDate.fromEpochMillis(leaseEndMillis)
        val leaseDays = if (endDate >= startDate) (startDate.daysUntil(endDate) + 1).coerceAtLeast(1) else 0

        if (resolvedCycle != PaymentCycle.CUSTOM) {
            val periodsPerYear = 12.0 / resolvedCycle.monthsInterval.coerceAtLeast(1).toDouble()
            val amountMode = activeSchedule?.amountMode?.let { mode ->
                ScheduleAmountMode.entries.find { it.name == mode }
            } ?: ScheduleAmountMode.PER_INSTALLMENT

            if (activeSchedule != null && amountMode == ScheduleAmountMode.TOTAL_CONTRACT) {
                val contractTotal = when {
                    activeRentInstallments.isNotEmpty() ->
                        halalasToMajor(activeRentInstallments.sumOf { it.expectedHalalas })
                    activeSchedule.baseAmountHalalas > 0L ->
                        halalasToMajor(activeSchedule.baseAmountHalalas)
                    activeTenant.rentAmount > 0.0 ->
                        roundMajor(activeTenant.rentAmount)
                    tenantRentPayments.isNotEmpty() ->
                        roundMajor(tenantRentPayments.sumOf { it.amount })
                    else -> 0.0
                }
                if (contractTotal > 0.0) {
                    val annualized = annualizeContractTotal(contractTotal, leaseStartMillis, leaseEndMillis)
                    return UnitAnnualRentResolution(
                        unitId = unit.id,
                        source = UnitRentSource.ACTIVE_CONTRACT_SCHEDULE,
                        annualRentAmount = annualized,
                        contractTotalRentAmount = contractTotal,
                        perInstallmentAmount = if (activeRentInstallments.isNotEmpty()) {
                            roundMajor(contractTotal / activeRentInstallments.size.toDouble())
                        } else null,
                        cycle = resolvedCycle,
                        installmentCount = activeRentInstallments.size,
                        leaseStartMillis = leaseStartMillis,
                        leaseEndMillis = leaseEndMillis,
                        leaseDays = leaseDays,
                        isMultiUnitSharedLease = isMultiUnitShared,
                        sharedUnitCount = sharedCount,
                        activeTenantId = activeTenant.id,
                        activeTenantName = activeTenant.fullName,
                        activeScheduleId = activeSchedule.id
                    )
                }
            } else {
                val latestNonProratedInstHalalas = activeRentInstallments
                    .lastOrNull { !it.isProratedFinal && it.expectedHalalas > 0L }
                    ?.expectedHalalas
                    ?: activeRentInstallments.lastOrNull { it.expectedHalalas > 0L }?.expectedHalalas

                val perInstallment = when {
                    activeSchedule != null && activeSchedule.baseAmountHalalas > 0L ->
                        halalasToMajor(activeSchedule.baseAmountHalalas)
                    latestNonProratedInstHalalas != null && latestNonProratedInstHalalas > 0L ->
                        halalasToMajor(latestNonProratedInstHalalas)
                    activeTenant.rentAmount > 0.0 ->
                        roundMajor(activeTenant.rentAmount)
                    tenantRentPayments.isNotEmpty() ->
                        roundMajor(tenantRentPayments.last().amount)
                    else -> 0.0
                }

                if (perInstallment > 0.0) {
                    val annualized = roundMajor(perInstallment * periodsPerYear)
                    val contractTotal = when {
                        activeRentInstallments.isNotEmpty() ->
                            halalasToMajor(activeRentInstallments.sumOf { it.expectedHalalas })
                        tenantRentPayments.isNotEmpty() ->
                            roundMajor(tenantRentPayments.sumOf { it.amount })
                        else -> null
                    }
                    val source = if (activeSchedule != null || activeRentInstallments.isNotEmpty()) {
                        UnitRentSource.ACTIVE_CONTRACT_SCHEDULE
                    } else {
                        UnitRentSource.ACTIVE_TENANT_TERMS
                    }
                    return UnitAnnualRentResolution(
                        unitId = unit.id,
                        source = source,
                        annualRentAmount = annualized,
                        contractTotalRentAmount = contractTotal,
                        perInstallmentAmount = perInstallment,
                        cycle = resolvedCycle,
                        installmentCount = activeRentInstallments.size.takeIf { it > 0 } ?: tenantRentPayments.size,
                        leaseStartMillis = leaseStartMillis,
                        leaseEndMillis = leaseEndMillis,
                        leaseDays = leaseDays,
                        isMultiUnitSharedLease = isMultiUnitShared,
                        sharedUnitCount = sharedCount,
                        activeTenantId = activeTenant.id,
                        activeTenantName = activeTenant.fullName,
                        activeScheduleId = activeSchedule?.id
                    )
                }
            }
        } else {
            // PaymentCycle.CUSTOM: sum strictly RENT contract items, never brokerage/deposit/penalties
            val customContractTotal: Double
            val customCount: Int
            val customSource: UnitRentSource

            when {
                activeRentInstallments.isNotEmpty() -> {
                    customContractTotal = halalasToMajor(activeRentInstallments.sumOf { it.expectedHalalas })
                    customCount = activeRentInstallments.size
                    customSource = UnitRentSource.ACTIVE_CONTRACT_SCHEDULE
                }
                tenantCustomItems.isNotEmpty() -> {
                    customContractTotal = roundMajor(tenantCustomItems.sumOf { it.amount })
                    customCount = tenantCustomItems.size
                    customSource = UnitRentSource.ACTIVE_TENANT_TERMS
                }
                tenantRentPayments.isNotEmpty() -> {
                    customContractTotal = roundMajor(tenantRentPayments.sumOf { it.amount })
                    customCount = tenantRentPayments.size
                    customSource = UnitRentSource.ACTIVE_TENANT_TERMS
                }
                activeTenant.rentAmount > 0.0 -> {
                    customContractTotal = roundMajor(activeTenant.rentAmount)
                    customCount = 1
                    customSource = UnitRentSource.ACTIVE_TENANT_TERMS
                }
                else -> {
                    customContractTotal = 0.0
                    customCount = 0
                    customSource = UnitRentSource.UNLEASED_NO_PRICE
                }
            }

            if (customContractTotal > 0.0) {
                val annualized = annualizeContractTotal(customContractTotal, leaseStartMillis, leaseEndMillis)
                return UnitAnnualRentResolution(
                    unitId = unit.id,
                    source = customSource,
                    annualRentAmount = annualized,
                    contractTotalRentAmount = customContractTotal,
                    perInstallmentAmount = null,
                    cycle = PaymentCycle.CUSTOM,
                    installmentCount = customCount,
                    leaseStartMillis = leaseStartMillis,
                    leaseEndMillis = leaseEndMillis,
                    leaseDays = leaseDays,
                    isMultiUnitSharedLease = isMultiUnitShared,
                    sharedUnitCount = sharedCount,
                    activeTenantId = activeTenant.id,
                    activeTenantName = activeTenant.fullName,
                    activeScheduleId = activeSchedule?.id
                )
            }
        }

        // Active tenant exists with 0.0 rent / missing figures — do NOT fall back to Unit.rentAmount
        return UnitAnnualRentResolution(
            unitId = unit.id,
            source = UnitRentSource.ACTIVE_TENANT_TERMS,
            annualRentAmount = null,
            contractTotalRentAmount = null,
            perInstallmentAmount = null,
            cycle = resolvedCycle,
            installmentCount = 0,
            leaseStartMillis = leaseStartMillis,
            leaseEndMillis = leaseEndMillis,
            leaseDays = leaseDays,
            isMultiUnitSharedLease = isMultiUnitShared,
            sharedUnitCount = sharedCount,
            activeTenantId = activeTenant.id,
            activeTenantName = activeTenant.fullName,
            activeScheduleId = activeSchedule?.id
        )
    }

    private fun resolveUnleasedUnit(unit: UnitEntity): UnitAnnualRentResolution {
        return when (unit.statusEnum) {
            UnitStatus.NOT_ELIGIBLE -> UnitAnnualRentResolution(
                unitId = unit.id,
                source = UnitRentSource.UNAVAILABLE_NOT_ELIGIBLE,
                annualRentAmount = null
            )
            UnitStatus.MAINTENANCE, UnitStatus.OCCUPIED -> UnitAnnualRentResolution(
                unitId = unit.id,
                source = UnitRentSource.UNLEASED_NO_PRICE,
                annualRentAmount = null
            )
            UnitStatus.VACANT -> {
                if (unit.rentAmount > 0.0) {
                    val askingAnnual = if (unit.rentBasisEnum == RentBasis.ANNUAL) {
                        roundMajor(unit.rentAmount)
                    } else {
                        roundMajor(unit.rentAmount * 12.0)
                    }
                    UnitAnnualRentResolution(
                        unitId = unit.id,
                        source = UnitRentSource.UNIT_ASKING_PRICE,
                        annualRentAmount = askingAnnual,
                        perInstallmentAmount = if (unit.rentBasisEnum == RentBasis.MONTHLY) roundMajor(unit.rentAmount) else null,
                        cycle = if (unit.rentBasisEnum == RentBasis.MONTHLY) PaymentCycle.MONTHLY else PaymentCycle.ANNUALLY
                    )
                } else {
                    UnitAnnualRentResolution(
                        unitId = unit.id,
                        source = UnitRentSource.UNLEASED_NO_PRICE,
                        annualRentAmount = null
                    )
                }
            }
        }
    }

    fun annualizeContractTotal(
        contractTotalAmount: Double,
        leaseStartMillis: Long,
        leaseEndMillis: Long
    ): Double {
        if (contractTotalAmount <= 0.0) return 0.0
        if (leaseEndMillis <= leaseStartMillis) return roundMajor(contractTotalAmount)

        val startDate = RiyadhDate.fromEpochMillis(leaseStartMillis)
        val endDate = RiyadhDate.fromEpochMillis(leaseEndMillis)
        if (endDate <= startDate) return roundMajor(contractTotalAmount)

        val anchorDay = startDate.dayOfMonth
        for (months in 1..120) {
            val expectedEnd = startDate.addMonthsPreservingAnchor(months, anchorDay)
            if (endDate == expectedEnd || endDate == expectedEnd.minusDays(1)) {
                return roundMajor(contractTotalAmount * 12.0 / months.toDouble())
            }
        }

        val daysBetween = startDate.daysUntil(endDate)
        if (daysBetween in 360..366) {
            return roundMajor(contractTotalAmount)
        }
        val inclusiveDays = (daysBetween + 1).coerceAtLeast(1)
        return roundMajor(contractTotalAmount * 365.0 / inclusiveDays.toDouble())
    }

    fun resolveContractHistory(
        unit: UnitEntity,
        tenants: List<TenantEntity>,
        schedules: List<PaymentScheduleEntity>,
        installments: List<ScheduledInstallmentEntity>,
        auditLogs: List<ContractScheduleAuditLogEntity>
    ): List<UnitContractHistoryItem> {
        val unitTenants = tenants.filter { unit.id in it.allUnitIds }
        val tenantById = unitTenants.associateBy { it.id }
        val unitTenantIds = unitTenants.mapTo(mutableSetOf()) { it.id }
        val unitScheduleKeys = schedules
            .filter { it.unitId == unit.id || it.tenantId in unitTenantIds }
            .mapTo(mutableSetOf()) { it.scheduleKey }

        val items = mutableListOf<UnitContractHistoryItem>()

        unitTenants
            .filter { !it.isActive }
            .forEach { prevTenant ->
                val prevSchedules = schedules.filter { it.tenantId == prevTenant.id }
                val prevScheduleIds = prevSchedules.mapTo(mutableSetOf()) { it.id }
                val prevRentInstallments = installments.filter { inst ->
                    (inst.tenantId == prevTenant.id || inst.scheduleId in prevScheduleIds) &&
                        inst.category == PaymentCategory.RENT.name &&
                        inst.status != InstallmentStatus.CANCELLED.name
                }
                val cycle = prevTenant.cycleEnum
                val annualized = when {
                    prevTenant.rentAmount <= 0.0 -> null
                    cycle == PaymentCycle.CUSTOM ->
                        annualizeContractTotal(prevTenant.rentAmount, prevTenant.leaseStartMillis, prevTenant.leaseEndMillis)
                    else ->
                        roundMajor(prevTenant.rentAmount * (12.0 / cycle.monthsInterval.coerceAtLeast(1).toDouble()))
                }
                items.add(
                    UnitContractHistoryItem.PreviousTenantContract(
                        tenant = prevTenant,
                        annualizedRentAmount = annualized,
                        perInstallmentAmount = roundMajor(prevTenant.rentAmount),
                        cycle = cycle,
                        preservedPaidInstallmentsCount = prevRentInstallments.count { it.status == InstallmentStatus.PAID.name },
                        preservedTotalInstallmentsCount = prevRentInstallments.size,
                        sortTimestampMillis = prevTenant.evictedAtMillis ?: prevTenant.leaseEndMillis
                    )
                )
            }

        auditLogs
            .filter { log ->
                (log.tenantId != null && log.tenantId in unitTenantIds) ||
                    log.scheduleKey in unitScheduleKeys
            }
            .forEach { log ->
                val prevVals = parseSummaryValues(log.previousValuesSummary)
                val newVals = parseSummaryValues(log.newValuesSummary)
                val matchedTenantName = log.tenantId?.let { tenantById[it]?.fullName }
                    ?: unitTenants.firstOrNull { log.scheduleKey == "TENANT_${it.id}" }?.fullName
                    ?: ""
                items.add(
                    UnitContractHistoryItem.ContractAuditRecord(
                        auditLog = log,
                        tenantName = matchedTenantName,
                        previousRentAmount = prevVals["rentHalalas"]?.toLongOrNull()?.let(::halalasToMajor),
                        previousCycle = prevVals["cycle"]?.let { c -> PaymentCycle.entries.find { it.name == c } },
                        previousEndIso = prevVals["end"],
                        newRentAmount = newVals["rentHalalas"]?.toLongOrNull()?.let(::halalasToMajor),
                        newCycle = newVals["cycle"]?.let { c -> PaymentCycle.entries.find { it.name == c } },
                        newEndIso = newVals["end"],
                        sortTimestampMillis = log.createdAtMillis
                    )
                )
            }

        return items.sortedByDescending { it.sortTimestampMillis }
    }

    private fun parseSummaryValues(summary: String): Map<String, String> {
        if (summary.isBlank()) return emptyMap()
        return summary.split(",").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
        }.toMap()
    }

    private fun halalasToMajor(halalas: Long): Double {
        if (halalas <= 0L) return 0.0
        return halalas / 100.0
    }

    private fun roundMajor(amount: Double): Double {
        if (abs(amount) < 0.005) return 0.0
        return (amount * 100.0).roundToLong() / 100.0
    }
}
