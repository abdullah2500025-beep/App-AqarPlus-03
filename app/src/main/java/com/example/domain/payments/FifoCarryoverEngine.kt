package com.example.domain.payments

import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.LegalActionEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.toDomain

data class FifoCarryoverAllocationSlice(
    val sourceTransactionId: Long,
    val sourceTransactionKey: String,
    val creditRootKey: String,
    val parentPaymentId: Long?,
    val sourceCreditHalalas: Long,
    val parentTotalHalalas: Long,
    val targetInstallmentId: Long,
    val targetInstallmentKey: String,
    val allocatedHalalas: Long,
    val sliceTransactionKey: String,
    val isOriginalSliceUpdate: Boolean
)

data class FifoCarryoverRootPlan(
    val sourceTransactionId: Long,
    val sourceTransactionKey: String,
    val creditRootKey: String,
    val parentPaymentId: Long?,
    val sourceAmountHalalas: Long,
    val parentTotalHalalas: Long,
    val updatedOriginalTransaction: PaymentCollectionTransactionEntity,
    val createdCarryTransactions: List<PaymentCollectionTransactionEntity>,
    val createdRemTransaction: PaymentCollectionTransactionEntity?,
    val allocations: List<FifoCarryoverAllocationSlice>,
    val allocatedTotalHalalas: Long,
    val unallocatedRemHalalas: Long,
    val conservedExactHalalas: Boolean
)

data class FifoCarryoverInstallmentUpdate(
    val beforeInstallment: ScheduledInstallmentEntity,
    val updatedInstallment: ScheduledInstallmentEntity,
    val addedCarryoverHalalas: Long,
    val newCollectedHalalas: Long,
    val remainingAfterHalalas: Long
)

data class FifoCarryoverRejectedCredit(
    val transaction: PaymentCollectionTransactionEntity,
    val assessment: CreditProofAssessment
)

data class FifoCarryoverPlan(
    val tenantId: Long,
    val rootPlans: List<FifoCarryoverRootPlan>,
    val updatedTransactions: List<PaymentCollectionTransactionEntity>,
    val insertedTransactions: List<PaymentCollectionTransactionEntity>,
    val installmentUpdates: List<FifoCarryoverInstallmentUpdate>,
    val skippedIneligibleCredits: List<FifoCarryoverRejectedCredit>,
    val totalEligibleInputHalalas: Long,
    val totalAllocatedHalalas: Long,
    val totalRemainingSurplusHalalas: Long,
    val alreadyProcessedOrNoOp: Boolean,
    val hasArithmeticOverflow: Boolean,
    val auditLogs: List<ContractScheduleAuditLogEntity>
)

/**
 * Pure Kotlin domain engine for Phase 4 FIFO Cash Credit Carryover.
 *
 * Strictly enforces:
 * - Only [CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT] assessments from [CashCreditProofResolver] are eligible.
 * - `NEEDS_MANUAL_REVIEW`, `UNALLOCATED_REVIEW`, `REVERSED`, and unverified credits are never touched.
 * - Oldest unpaid/partially-paid due installments of the SAME tenant receive credit first (FIFO).
 * - Actual remaining balances come from [PaymentClaimBalanceResolver] and never exceed installment remaining capacity.
 * - Updates original slice `T` for the first installment, creates `CARRY` slices for subsequent installments,
 *   and creates a `REM` (`UNALLOCATED_HISTORICAL`) slice when surplus remains, preserving exact halala conservation
 *   and full credit-root lineage without creating any new receipt or cash revenue record.
 */
object FifoCarryoverEngine {

    private val CREDIT_ROOT_TOKEN_REGEX = Regex("""\[CREDIT_ROOT=([^|\]]+)(?:\|ORIG_H=(\d+))?\]""")
    private val VERSION_SEGMENT_REGEX = Regex(""":v(\d+)(?::|$)""")
    private const val MAX_SUPPORTED_MAJOR_AMOUNT = 1_000_000_000_000.0

    private class OverflowTracker {
        var overflowed: Boolean = false
            private set

        fun add(a: Long, b: Long): Long {
            val left = a.coerceAtLeast(0L)
            val right = b.coerceAtLeast(0L)
            return if (left > Long.MAX_VALUE - right) {
                overflowed = true
                Long.MAX_VALUE
            } else {
                left + right
            }
        }
    }

    fun plan(
        tenantId: Long,
        installments: List<ScheduledInstallmentEntity>,
        payments: List<PaymentEntity>,
        transactions: List<PaymentCollectionTransactionEntity>,
        legalActions: List<LegalActionEntity> = emptyList(),
        auditLogs: List<ContractScheduleAuditLogEntity> = emptyList(),
        tenantNotesById: Map<Long, String> = emptyMap(),
        tenantSourceSystemsById: Map<Long, String> = emptyMap(),
        targetTransactionIds: Set<Long>? = null,
        targetInstallmentIds: Set<Long>? = null,
        consumedRootKeys: Set<String> = emptySet(),
        consumedParentPaymentIds: Set<Long> = emptySet(),
        today: RiyadhDate = RiyadhDate.today(),
        nowMillis: Long = System.currentTimeMillis()
    ): FifoCarryoverPlan {
        if (tenantId <= 0L) {
            return emptyNoOpPlan(tenantId = tenantId, skipped = emptyList(), overflowed = false)
        }

        val dedupedInstallments = deduplicateInstallments(installments)
        val dedupedPayments = deduplicatePayments(payments)
        val dedupedTransactions = deduplicateTransactions(transactions)
        val paymentsById = dedupedPayments.filter { it.id > 0L }.associateBy { it.id }

        val creditProofResult = CashCreditProofResolver.resolveAll(
            transactions = dedupedTransactions,
            payments = dedupedPayments,
            installments = dedupedInstallments,
            legalActions = legalActions,
            auditLogs = auditLogs,
            tenantNotesById = tenantNotesById,
            consumedRootKeys = consumedRootKeys,
            tenantSourceSystemsById = tenantSourceSystemsById,
            consumedParentPaymentIds = consumedParentPaymentIds
        )

        val tenantAssessments = creditProofResult.assessments.filter { assessment ->
            val tx = assessment.transaction
            val parentTenantId = assessment.parentPaymentId?.let { paymentsById[it]?.tenantId }
            val matchesTenant = tx.tenantId == tenantId && (parentTenantId == null || parentTenantId == tenantId)
            val matchesFilter = targetTransactionIds == null || tx.id in targetTransactionIds
            matchesTenant && matchesFilter
        }

        val skippedIneligible = tenantAssessments
            .filter { !it.isEligible || it.eligibleHalalas <= 0L }
            .map { FifoCarryoverRejectedCredit(it.transaction, it) }

        val eligibleAssessments = tenantAssessments
            .filter { it.isEligible && it.eligibleHalalas > 0L }
            .sortedWith(
                compareBy<CreditProofAssessment> { it.transaction.collectedAtMillis }
                    .thenBy { it.parentPaymentId ?: Long.MAX_VALUE }
                    .thenBy { it.transaction.id }
                    .thenBy { it.transaction.transactionKey }
            )

        val totalOverflow = OverflowTracker()
        var totalEligibleInputHalalas = 0L
        eligibleAssessments.forEach { assessment ->
            totalEligibleInputHalalas = totalOverflow.add(totalEligibleInputHalalas, assessment.eligibleHalalas)
        }

        if (eligibleAssessments.isEmpty()) {
            return emptyNoOpPlan(
                tenantId = tenantId,
                skipped = skippedIneligible,
                overflowed = totalOverflow.overflowed,
                totalEligibleInputHalalas = totalEligibleInputHalalas
            )
        }

        val balanceResolution = PaymentClaimBalanceResolver.resolve(
            installments = dedupedInstallments,
            payments = dedupedPayments,
            transactions = dedupedTransactions,
            legalActions = legalActions,
            auditLogs = auditLogs,
            tenantNotesById = tenantNotesById,
            tenantSourceSystemsById = tenantSourceSystemsById,
            consumedRootKeys = consumedRootKeys,
            consumedParentPaymentIds = consumedParentPaymentIds
        )
        var anyOverflow = totalOverflow.overflowed || balanceResolution.portfolioSummary.hasArithmeticOverflow

        val sqlAllocatedByInstId = HashMap<Long, Long>()
        dedupedTransactions.forEach { tx ->
            val instId = tx.installmentId
            if (instId != null && instId > 0L && tx.allocationStatus == CollectionAllocationStatus.ALLOCATED.name) {
                val txOverflow = OverflowTracker()
                val currentSum = sqlAllocatedByInstId[instId] ?: 0L
                val updatedSum = txOverflow.add(currentSum, tx.amountHalalas.coerceAtLeast(0L))
                if (txOverflow.overflowed) anyOverflow = true
                sqlAllocatedByInstId[instId] = updatedSum
            }
        }

        val candidateInstallments = dedupedInstallments
            .filter { inst ->
                inst.id > 0L &&
                    inst.tenantId == tenantId &&
                    inst.status != InstallmentStatus.CANCELLED.name &&
                    inst.approvalState == InstallmentApprovalState.CONFIRMED.name &&
                    inst.category == PaymentCategory.RENT.name &&
                    inst.expectedHalalas > 0L &&
                    (targetInstallmentIds == null || inst.id in targetInstallmentIds)
            }
            .sortedWith(
                compareBy<ScheduledInstallmentEntity> { it.dueDateMillis }
                    .thenBy { it.dueDateIso }
                    .thenBy { it.periodIndex }
                    .thenBy { it.id }
            )

        val mutableRemainingByInstId = LinkedHashMap<Long, Long>(candidateInstallments.size)
        val openInstallmentsFifo = ArrayList<ScheduledInstallmentEntity>(candidateInstallments.size)

        for (inst in candidateInstallments) {
            if (inst.status == InstallmentStatus.PAID.name) continue
            val bal = balanceResolution.installmentBalanceFor(inst.id)
            if (bal?.hasArithmeticOverflow == true) anyOverflow = true
            val sqlAlloc = sqlAllocatedByInstId[inst.id] ?: 0L
            val triggerRemainingCap = (inst.expectedHalalas - sqlAlloc).coerceAtLeast(0L)
            val resolverRemaining = bal?.remainingHalalas ?: (inst.expectedHalalas - inst.collectedHalalas).coerceAtLeast(0L)
            val effectiveRemaining = minOf(resolverRemaining, triggerRemainingCap)
            if (effectiveRemaining > 0L) {
                mutableRemainingByInstId[inst.id] = effectiveRemaining
                openInstallmentsFifo += inst
            }
        }

        if (openInstallmentsFifo.isEmpty()) {
            return emptyNoOpPlan(
                tenantId = tenantId,
                skipped = skippedIneligible,
                overflowed = anyOverflow,
                totalEligibleInputHalalas = totalEligibleInputHalalas
            )
        }

        val existingTxKeys = dedupedTransactions.mapTo(HashSet()) { it.transactionKey.trim() }
        val processedRoots = consumedRootKeys.toHashSet()
        val processedParents = consumedParentPaymentIds.toHashSet()

        val rootPlans = ArrayList<FifoCarryoverRootPlan>()
        val updatedTransactions = ArrayList<PaymentCollectionTransactionEntity>()
        val insertedTransactions = ArrayList<PaymentCollectionTransactionEntity>()
        val addedByInstId = LinkedHashMap<Long, Long>()
        val createdAuditLogs = ArrayList<ContractScheduleAuditLogEntity>()

        var totalAllocatedHalalas = 0L
        var totalSurplusHalalas = 0L

        for ((planIndex, assessment) in eligibleAssessments.withIndex()) {
            val sourceTx = assessment.transaction
            val rootKey = assessment.rootKey
            val parentId = assessment.parentPaymentId
            val parentPayment = parentId?.let { paymentsById[it] } ?: continue
            val parentTotalHalalas = toValidPositiveHalalasOrNull(parentPayment.amount) ?: continue

            if (sourceTx.amountHalalas <= 0L) continue
            if (rootKey in processedRoots) continue
            if (parentId in processedParents) continue
            if (sourceTx.allocationStatus != CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name) continue
            if (sourceTx.installmentId != null) continue
            if (parentPayment.categoryEnum == PaymentCategory.ADVANCE &&
                !ReceiptProvenance.isConfirmedContractAdvance(parentPayment)
            ) continue

            // Safety check against active/reversed sibling slices on the same root/parent
            val relatedSlices = dedupedTransactions.filter { candidate ->
                isSliceForParentOrRoot(parentId, rootKey, candidate)
            }
            if (relatedSlices.any { it.allocationStatus == CollectionAllocationStatus.REVERSED.name }) continue
            val activeSumAll = relatedSlices
                .filter { it.allocationStatus != CollectionAllocationStatus.REVERSED.name }
                .fold(0L) { acc, tx -> totalOverflow.add(acc, tx.amountHalalas.coerceAtLeast(0L)) }
            if (totalOverflow.overflowed) {
                anyOverflow = true
                continue
            }
            if (activeSumAll != parentTotalHalalas) continue

            // Allocate FIFO across open installments without ever modifying source slices if zero installments can accept credit
            var remainingCredit = sourceTx.amountHalalas
            val plannedPairs = ArrayList<Pair<ScheduledInstallmentEntity, Long>>()
            for (inst in openInstallmentsFifo) {
                if (remainingCredit <= 0L) break
                val instRem = mutableRemainingByInstId[inst.id] ?: 0L
                if (instRem <= 0L) continue
                val alloc = minOf(remainingCredit, instRem)
                if (alloc > 0L) {
                    plannedPairs += inst to alloc
                    mutableRemainingByInstId[inst.id] = instRem - alloc
                    remainingCredit -= alloc
                }
            }

            if (plannedPairs.isEmpty()) continue

            processedRoots += rootKey
            processedParents += parentId

            val canonicalRoot = "LEGACY_TX_$parentId"
            val canonicalToken = "[CREDIT_ROOT=$canonicalRoot|ORIG_H=$parentTotalHalalas]"
            val effectiveAllocatedAt = maxOf(nowMillis, sourceTx.collectedAtMillis + 1L)
            var nextVersion = resolveNextSliceVersion(
                canonicalRoot = canonicalRoot,
                alternateRoot = rootKey,
                allTransactions = dedupedTransactions,
                existingTxKeys = existingTxKeys
            )

            val firstInst = plannedPairs.first().first
            val firstAlloc = plannedPairs.first().second
            val firstInstAddOverflow = OverflowTracker()
            addedByInstId[firstInst.id] = firstInstAddOverflow.add(addedByInstId[firstInst.id] ?: 0L, firstAlloc)
            if (firstInstAddOverflow.overflowed) anyOverflow = true

            val updatedOriginalNotes = buildCarryoverNotes(
                baseNotes = sourceTx.notes,
                lineageNote = "ترحيل FIFO من الرصيد $canonicalRoot (${sourceTx.receiptNumber.ifBlank { sourceTx.transactionKey }}) إلى القسط ${firstInst.installmentKey}",
                canonicalToken = canonicalToken
            )
            val updatedOriginalTx = sourceTx.copy(
                installmentId = firstInst.id,
                installmentKey = firstInst.installmentKey,
                propertyId = sourceTx.propertyId ?: firstInst.propertyId,
                unitId = sourceTx.unitId ?: firstInst.unitId,
                amountHalalas = firstAlloc,
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = effectiveAllocatedAt,
                notes = updatedOriginalNotes,
                legacyPaymentId = parentId
            )
            updatedTransactions += updatedOriginalTx

            val slicesSummary = ArrayList<FifoCarryoverAllocationSlice>(plannedPairs.size)
            slicesSummary += FifoCarryoverAllocationSlice(
                sourceTransactionId = sourceTx.id,
                sourceTransactionKey = sourceTx.transactionKey,
                creditRootKey = canonicalRoot,
                parentPaymentId = parentId,
                sourceCreditHalalas = sourceTx.amountHalalas,
                parentTotalHalalas = parentTotalHalalas,
                targetInstallmentId = firstInst.id,
                targetInstallmentKey = firstInst.installmentKey,
                allocatedHalalas = firstAlloc,
                sliceTransactionKey = updatedOriginalTx.transactionKey,
                isOriginalSliceUpdate = true
            )

            val carryTxs = ArrayList<PaymentCollectionTransactionEntity>((plannedPairs.size - 1).coerceAtLeast(0))
            for (idx in 1 until plannedPairs.size) {
                val (nextInst, nextAlloc) = plannedPairs[idx]
                while ("CARRY:$canonicalRoot:v$nextVersion:${nextInst.id}" in existingTxKeys) {
                    nextVersion++
                }
                val carryKey = "CARRY:$canonicalRoot:v$nextVersion:${nextInst.id}"
                existingTxKeys += carryKey

                val carryAddOverflow = OverflowTracker()
                addedByInstId[nextInst.id] = carryAddOverflow.add(addedByInstId[nextInst.id] ?: 0L, nextAlloc)
                if (carryAddOverflow.overflowed) anyOverflow = true

                val carryNotes = buildCarryoverNotes(
                    baseNotes = "",
                    lineageNote = "شريحة ترحيل FIFO من $canonicalRoot (سند ${sourceTx.receiptNumber.ifBlank { parentPayment.receiptNumber }})",
                    canonicalToken = canonicalToken
                )
                val carryTx = PaymentCollectionTransactionEntity(
                    transactionKey = carryKey,
                    installmentId = nextInst.id,
                    installmentKey = nextInst.installmentKey,
                    tenantId = tenantId,
                    propertyId = nextInst.propertyId ?: sourceTx.propertyId,
                    unitId = nextInst.unitId ?: sourceTx.unitId,
                    tenantNameSnapshot = sourceTx.tenantNameSnapshot.ifBlank { nextInst.tenantNameSnapshot },
                    propertyNameSnapshot = sourceTx.propertyNameSnapshot.ifBlank { nextInst.propertyNameSnapshot },
                    unitNumberSnapshot = sourceTx.unitNumberSnapshot.ifBlank { nextInst.unitNumberSnapshot },
                    receiptNumber = sourceTx.receiptNumber.ifBlank { parentPayment.receiptNumber },
                    internalReferenceCode = sourceTx.internalReferenceCode,
                    amountHalalas = nextAlloc,
                    paymentMethod = sourceTx.paymentMethod,
                    collectedAtMillis = sourceTx.collectedAtMillis,
                    recordedAtMillis = effectiveAllocatedAt,
                    referenceNumber = sourceTx.referenceNumber,
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    allocatedAtMillis = effectiveAllocatedAt,
                    notes = carryNotes,
                    isApprovedOverpaymentAdjustment = false,
                    legacyPaymentId = parentId
                )
                carryTxs += carryTx
                insertedTransactions += carryTx
                slicesSummary += FifoCarryoverAllocationSlice(
                    sourceTransactionId = sourceTx.id,
                    sourceTransactionKey = sourceTx.transactionKey,
                    creditRootKey = canonicalRoot,
                    parentPaymentId = parentId,
                    sourceCreditHalalas = sourceTx.amountHalalas,
                    parentTotalHalalas = parentTotalHalalas,
                    targetInstallmentId = nextInst.id,
                    targetInstallmentKey = nextInst.installmentKey,
                    allocatedHalalas = nextAlloc,
                    sliceTransactionKey = carryKey,
                    isOriginalSliceUpdate = false
                )
            }

            val remTx = if (remainingCredit > 0L) {
                while ("REM:$canonicalRoot:v$nextVersion" in existingTxKeys) {
                    nextVersion++
                }
                val remKey = "REM:$canonicalRoot:v$nextVersion"
                existingTxKeys += remKey
                val remNotes = buildCarryoverNotes(
                    baseNotes = "",
                    lineageNote = "فائض متبقي بعد ترحيل FIFO من $canonicalRoot (سند ${sourceTx.receiptNumber.ifBlank { parentPayment.receiptNumber }})",
                    canonicalToken = canonicalToken
                )
                PaymentCollectionTransactionEntity(
                    transactionKey = remKey,
                    installmentId = null,
                    installmentKey = null,
                    tenantId = tenantId,
                    propertyId = sourceTx.propertyId,
                    unitId = sourceTx.unitId,
                    tenantNameSnapshot = sourceTx.tenantNameSnapshot,
                    propertyNameSnapshot = sourceTx.propertyNameSnapshot,
                    unitNumberSnapshot = sourceTx.unitNumberSnapshot,
                    receiptNumber = sourceTx.receiptNumber.ifBlank { parentPayment.receiptNumber },
                    internalReferenceCode = sourceTx.internalReferenceCode,
                    amountHalalas = remainingCredit,
                    paymentMethod = sourceTx.paymentMethod,
                    collectedAtMillis = sourceTx.collectedAtMillis,
                    recordedAtMillis = effectiveAllocatedAt,
                    referenceNumber = sourceTx.referenceNumber,
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                    allocatedAtMillis = null,
                    notes = remNotes,
                    isApprovedOverpaymentAdjustment = false,
                    legacyPaymentId = parentId
                ).also { insertedTransactions += it }
            } else {
                null
            }

            val carrySum = carryTxs.sumOf { it.amountHalalas }
            val allocatedSum = firstAlloc + carrySum
            val conserved = allocatedSum + remainingCredit == sourceTx.amountHalalas
            check(conserved) {
                "FIFO carryover conservation invariant violated for $canonicalRoot: $allocatedSum + $remainingCredit != ${sourceTx.amountHalalas}"
            }

            totalAllocatedHalalas = totalOverflow.add(totalAllocatedHalalas, allocatedSum)
            totalSurplusHalalas = totalOverflow.add(totalSurplusHalalas, remainingCredit)
            if (totalOverflow.overflowed) anyOverflow = true

            rootPlans += FifoCarryoverRootPlan(
                sourceTransactionId = sourceTx.id,
                sourceTransactionKey = sourceTx.transactionKey,
                creditRootKey = canonicalRoot,
                parentPaymentId = parentId,
                sourceAmountHalalas = sourceTx.amountHalalas,
                parentTotalHalalas = parentTotalHalalas,
                updatedOriginalTransaction = updatedOriginalTx,
                createdCarryTransactions = carryTxs,
                createdRemTransaction = remTx,
                allocations = slicesSummary,
                allocatedTotalHalalas = allocatedSum,
                unallocatedRemHalalas = remainingCredit,
                conservedExactHalalas = conserved
            )

            createdAuditLogs += ContractScheduleAuditLogEntity(
                auditKey = "AUDIT:FIFO_CARRY:$canonicalRoot:v$nextVersion:$effectiveAllocatedAt:$planIndex",
                tenantId = tenantId,
                scheduleId = firstInst.scheduleId,
                scheduleKey = firstInst.scheduleKey.ifBlank { canonicalRoot },
                actionType = "FIFO_CREDIT_CARRYOVER",
                reason = "ترحيل FIFO للرصيد المؤهل $canonicalRoot على ${plannedPairs.size} قسط/أقساط",
                previousValuesSummary = "sourceTx=${sourceTx.transactionKey},amountHalalas=${sourceTx.amountHalalas},status=${sourceTx.allocationStatus}",
                newValuesSummary = buildString {
                    append("root=$canonicalRoot,allocatedHalalas=$allocatedSum,remHalalas=$remainingCredit")
                    append(",targets=${plannedPairs.joinToString(",") { "${it.first.id}:${it.second}" }}")
                    if (remTx != null) append(",remKey=${remTx.transactionKey}")
                },
                recalculatedInstallmentsCount = plannedPairs.size,
                createdAtMillis = effectiveAllocatedAt
            )
        }

        if (rootPlans.isEmpty()) {
            return emptyNoOpPlan(
                tenantId = tenantId,
                skipped = skippedIneligible,
                overflowed = anyOverflow,
                totalEligibleInputHalalas = totalEligibleInputHalalas
            )
        }

        val instById = openInstallmentsFifo.associateBy { it.id }
        val installmentUpdates = addedByInstId.mapNotNull { (instId, addedHalalas) ->
            val beforeInst = instById[instId] ?: return@mapNotNull null
            val existingSqlAlloc = sqlAllocatedByInstId[instId] ?: 0L
            val instSumOverflow = OverflowTracker()
            val newCollected = instSumOverflow.add(existingSqlAlloc, addedHalalas)
            if (instSumOverflow.overflowed) anyOverflow = true
            val resolvedStatus = InstallmentStatusAutoUpdater.resolveStatus(
                beforeInst.toDomain().copy(collectedHalalas = newCollected),
                today
            )
            val updatedInst = beforeInst.copy(
                collectedHalalas = newCollected,
                status = resolvedStatus.name,
                updatedAtMillis = nowMillis
            )
            val remainingAfter = (beforeInst.expectedHalalas - newCollected).coerceAtLeast(0L)
            FifoCarryoverInstallmentUpdate(
                beforeInstallment = beforeInst,
                updatedInstallment = updatedInst,
                addedCarryoverHalalas = addedHalalas,
                newCollectedHalalas = newCollected,
                remainingAfterHalalas = remainingAfter
            )
        }

        return FifoCarryoverPlan(
            tenantId = tenantId,
            rootPlans = rootPlans,
            updatedTransactions = updatedTransactions,
            insertedTransactions = insertedTransactions,
            installmentUpdates = installmentUpdates,
            skippedIneligibleCredits = skippedIneligible,
            totalEligibleInputHalalas = totalEligibleInputHalalas,
            totalAllocatedHalalas = totalAllocatedHalalas,
            totalRemainingSurplusHalalas = totalSurplusHalalas,
            alreadyProcessedOrNoOp = false,
            hasArithmeticOverflow = anyOverflow,
            auditLogs = createdAuditLogs
        )
    }

    private fun emptyNoOpPlan(
        tenantId: Long,
        skipped: List<FifoCarryoverRejectedCredit>,
        overflowed: Boolean,
        totalEligibleInputHalalas: Long = 0L
    ): FifoCarryoverPlan = FifoCarryoverPlan(
        tenantId = tenantId,
        rootPlans = emptyList(),
        updatedTransactions = emptyList(),
        insertedTransactions = emptyList(),
        installmentUpdates = emptyList(),
        skippedIneligibleCredits = skipped,
        totalEligibleInputHalalas = totalEligibleInputHalalas,
        totalAllocatedHalalas = 0L,
        totalRemainingSurplusHalalas = totalEligibleInputHalalas,
        alreadyProcessedOrNoOp = true,
        hasArithmeticOverflow = overflowed,
        auditLogs = emptyList()
    )

    private fun resolveNextSliceVersion(
        canonicalRoot: String,
        alternateRoot: String,
        allTransactions: List<PaymentCollectionTransactionEntity>,
        existingTxKeys: Set<String>
    ): Int {
        var maxVersion = 0
        val relevantKeys = allTransactions.asSequence().map { it.transactionKey.trim() } + existingTxKeys.asSequence()
        relevantKeys.forEach { key ->
            val belongs = key.startsWith("CARRY:$canonicalRoot:") ||
                key.startsWith("REM:$canonicalRoot:") ||
                key.startsWith("CARRY:$alternateRoot:") ||
                key.startsWith("REM:$alternateRoot:")
            if (belongs) {
                val ver = VERSION_SEGMENT_REGEX.find(key)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                if (ver > maxVersion) maxVersion = ver
            }
        }
        return (maxVersion + 1).coerceAtLeast(1)
    }

    private fun buildCarryoverNotes(
        baseNotes: String,
        lineageNote: String,
        canonicalToken: String
    ): String {
        val cleanedBase = CREDIT_ROOT_TOKEN_REGEX.replace(baseNotes, "").trim()
        val lines = listOf(cleanedBase, lineageNote.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
        return if (lines.isBlank()) canonicalToken else "$lines\n$canonicalToken"
    }

    private fun isSliceForParentOrRoot(
        paymentId: Long,
        rootKey: String,
        candidate: PaymentCollectionTransactionEntity
    ): Boolean {
        if (paymentId > 0L && candidate.legacyPaymentId == paymentId) return true
        val candidateRoot = CashCreditProofResolver.extractCreditRootKey(candidate)
        if (candidateRoot == rootKey) return true
        if (paymentId > 0L && candidateRoot == "LEGACY_TX_$paymentId") return true
        return false
    }

    private fun toValidPositiveHalalasOrNull(amount: Double): Long? {
        if (!amount.isFinite() || amount <= 0.0 || amount > MAX_SUPPORTED_MAJOR_AMOUNT) return null
        val halalas = MoneyHalala.toHalalas(amount)
        return halalas.takeIf { it > 0L }
    }

    private fun deduplicateInstallments(
        installments: List<ScheduledInstallmentEntity>
    ): List<ScheduledInstallmentEntity> {
        if (installments.size <= 1) return installments
        val seen = LinkedHashSet<String>(installments.size)
        val out = ArrayList<ScheduledInstallmentEntity>(installments.size)
        installments.forEachIndexed { idx, inst ->
            val key = when {
                inst.id > 0L -> "ID:${inst.id}"
                inst.installmentKey.isNotBlank() -> "KEY:${inst.installmentKey.trim()}"
                else -> "POS:$idx:${System.identityHashCode(inst)}"
            }
            if (seen.add(key)) out += inst
        }
        return out
    }

    private fun deduplicatePayments(payments: List<PaymentEntity>): List<PaymentEntity> {
        if (payments.size <= 1) return payments
        val seen = LinkedHashSet<String>(payments.size)
        val out = ArrayList<PaymentEntity>(payments.size)
        payments.forEachIndexed { idx, pay ->
            val key = when {
                pay.id > 0L -> "ID:${pay.id}"
                !pay.sourceKey.isNullOrBlank() && pay.sourceSystem.isNotBlank() ->
                    "SRC:${pay.sourceSystem}:${pay.sourceKey}"
                else -> "POS:$idx:${System.identityHashCode(pay)}"
            }
            if (seen.add(key)) out += pay
        }
        return out
    }

    private fun deduplicateTransactions(
        transactions: List<PaymentCollectionTransactionEntity>
    ): List<PaymentCollectionTransactionEntity> {
        if (transactions.size <= 1) return transactions
        val seen = LinkedHashSet<String>(transactions.size)
        val out = ArrayList<PaymentCollectionTransactionEntity>(transactions.size)
        transactions.forEachIndexed { idx, tx ->
            val key = when {
                tx.id > 0L -> "ID:${tx.id}"
                tx.transactionKey.isNotBlank() -> "KEY:${tx.transactionKey.trim()}"
                else -> "POS:$idx:${System.identityHashCode(tx)}"
            }
            if (seen.add(key)) out += tx
        }
        return out
    }
}
