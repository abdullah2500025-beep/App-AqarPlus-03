package com.example.domain.payments

import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.LegalActionEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.ScheduledInstallmentEntity
import java.math.BigDecimal

enum class ClaimObligationGroup {
    RENT_SCHEDULE_CANONICAL,
    RENT_SCHEDULE_CONFLICT_DISPLAY_ONLY,
    RENT_SCHEDULE_PAID_RECEIPT,
    UNSCHEDULED_RENT_CLAIM,
    STANDALONE_FEE_OR_DEPOSIT,
    STANDALONE_DEBT,
    REVERSED_OR_CANCELLED
}

data class ClaimBalanceResult(
    val payment: PaymentEntity,
    val obligationGroup: ClaimObligationGroup,
    val linkedInstallmentId: Long?,
    val canonicalClaimId: Long?,
    val recordedAmountHalalas: Long,
    val effectiveExpectedHalalas: Long,
    val effectiveCollectedHalalas: Long,
    val effectiveRemainingHalalas: Long,
    val isCanonical: Boolean,
    val isDisplayOnlyConflict: Boolean,
    val isRepresentedInLedger: Boolean,
    val ledgerRepresentationState: LedgerRepresentationState,
    val hasAmountMismatch: Boolean,
    val hasDataAnomaly: Boolean,
    val anomalyReasons: List<String>,
    val hasArithmeticOverflow: Boolean = false
)

data class InstallmentBalanceResult(
    val installment: ScheduledInstallmentEntity,
    val isRentInstallment: Boolean,
    val expectedHalalas: Long,
    val txSumHalalas: Long,
    val unrepresentedPaidHalalas: Long,
    val rawCollectedHalalas: Long,
    val effectiveCollectedHalalas: Long,
    val pendingReviewHeldHalalas: Long,
    val remainingHalalas: Long,
    val isPendingReview: Boolean,
    val isCancelled: Boolean,
    val hasClaimConflict: Boolean,
    val canonicalClaim: ClaimBalanceResult?,
    val conflictDisplayOnlyClaims: List<ClaimBalanceResult>,
    val linkedPaidPayments: List<PaymentEntity>,
    val allocatedTransactions: List<PaymentCollectionTransactionEntity>,
    val hasAmountMismatch: Boolean,
    val hasReversedSliceOrPayment: Boolean,
    val hasDataAnomaly: Boolean,
    val anomalyReasons: List<String>,
    val hasArithmeticOverflow: Boolean = false
)

data class PortfolioBalanceSummary(
    val scheduledRentExpectedHalalas: Long,
    val scheduledRentCollectedHalalas: Long,
    val scheduledRentRemainingHalalas: Long,
    val unscheduledRentExpectedHalalas: Long,
    val unscheduledRentCollectedHalalas: Long,
    val unscheduledRentRemainingHalalas: Long,
    val standaloneFeeExpectedHalalas: Long,
    val standaloneFeeCollectedHalalas: Long,
    val standaloneFeeRemainingHalalas: Long,
    val standaloneDebtExpectedHalalas: Long,
    val standaloneDebtCollectedHalalas: Long,
    val standaloneDebtRemainingHalalas: Long,
    val pendingReviewHeldHalalas: Long,
    val pendingReviewInstallmentsCount: Int,
    val conflictedInstallmentsCount: Int,
    val conflictDisplayOnlyClaimsCount: Int,
    val eligibleUnallocatedCreditHalalas: Long,
    val manualReviewUnallocatedCreditHalalas: Long,
    val hasArithmeticOverflow: Boolean = false,
    val hasDataAnomaly: Boolean = false,
    val anomalyReasons: List<String> = emptyList()
)

data class BalanceResolutionResult(
    val installmentBalances: List<InstallmentBalanceResult>,
    val rentInstallmentBalances: List<InstallmentBalanceResult>,
    val claimBalances: List<ClaimBalanceResult>,
    val standaloneFeeAndDepositObligations: List<ClaimBalanceResult>,
    val standaloneDebtObligations: List<ClaimBalanceResult>,
    val unscheduledRentClaims: List<ClaimBalanceResult>,
    val creditProofResult: CreditProofPortfolioResult,
    val portfolioSummary: PortfolioBalanceSummary
) {
    private val installmentBalancesById: Map<Long, InstallmentBalanceResult> by lazy {
        installmentBalances.filter { it.installment.id > 0L }.associateBy { it.installment.id }
    }

    private val claimBalancesByPaymentId: Map<Long, ClaimBalanceResult> by lazy {
        claimBalances.filter { it.payment.id > 0L }.associateBy { it.payment.id }
    }

    fun installmentBalanceFor(installmentId: Long): InstallmentBalanceResult? =
        if (installmentId > 0L) installmentBalancesById[installmentId]
        else installmentBalances.firstOrNull { it.installment.id == installmentId }

    fun claimBalanceFor(paymentId: Long): ClaimBalanceResult? =
        if (paymentId > 0L) claimBalancesByPaymentId[paymentId]
        else claimBalances.firstOrNull { it.payment.id == paymentId }

    fun claimBalanceForPayment(payment: PaymentEntity): ClaimBalanceResult? =
        if (payment.id > 0L) {
            claimBalancesByPaymentId[payment.id]
        } else {
            claimBalances.firstOrNull { it.payment === payment }
                ?: if (!payment.sourceKey.isNullOrBlank() && payment.sourceSystem.isNotBlank()) {
                    claimBalances.firstOrNull {
                        it.payment.sourceSystem == payment.sourceSystem &&
                            it.payment.sourceKey == payment.sourceKey
                    }
                } else {
                    null
                }
        }

    fun isCollectibleOpenClaim(payment: PaymentEntity): Boolean {
        if (!payment.isUnpaidOpen || payment.statusEnum == PaymentStatus.REVERSED) return false
        val cb = claimBalanceForPayment(payment) ?: return payment.amount > 0.0
        if (!cb.isCanonical || cb.isDisplayOnlyConflict) return false
        if (cb.obligationGroup == ClaimObligationGroup.REVERSED_OR_CANCELLED) return false
        if (cb.effectiveRemainingHalalas <= 0L) return false
        val linkedInst = cb.linkedInstallmentId?.let { installmentBalanceFor(it) }
        if (linkedInst != null && (linkedInst.isCancelled || linkedInst.isPendingReview)) return false
        return true
    }

    fun resolvedDisplayAmountHalalas(payment: PaymentEntity): Long {
        if (!payment.isUnpaidOpen) {
            return MoneyHalala.toHalalas(payment.amount.coerceAtLeast(0.0))
        }
        val cb = claimBalanceForPayment(payment)
            ?: return MoneyHalala.toHalalas(payment.amount.coerceAtLeast(0.0))
        if (cb.obligationGroup == ClaimObligationGroup.REVERSED_OR_CANCELLED ||
            cb.isDisplayOnlyConflict ||
            !cb.isCanonical
        ) {
            return 0L
        }
        return cb.effectiveRemainingHalalas.coerceAtLeast(0L)
    }

    fun resolvedDisplayAmount(payment: PaymentEntity): Double =
        MoneyHalala.toDisplayDouble(resolvedDisplayAmountHalalas(payment))
}

/**
 * Pure Kotlin domain engine that computes deterministic halala-exact balances for every
 * [ScheduledInstallmentEntity] and [PaymentEntity] without mutating historical data.
 *
 * Key invariants:
 * - Only non-`REVERSED`, positive `ALLOCATED` slices contribute to [InstallmentBalanceResult.txSumHalalas].
 * - `PAID` [PaymentEntity] rows count only their genuinely unrepresented remainder when `NONE` or `PARTIAL`
 *   without `REVERSED` slices; `FULL`, `REVERSED_ONLY`, `AMOUNT_MISMATCH`, and `OVER_REPRESENTED` never add extra cash.
 * - `REVERSED` slices/payments and `PENDING_REVIEW` installments never count as valid collection.
 * - Multiple open claims on one installment deterministically resolve one canonical claim; others
 *   remain visible as `CONFLICT_DISPLAY_ONLY` with `0L` countable obligation.
 * - Standalone fees, security deposits, and independent `DEBT` rows stay isolated from rent schedules.
 * - Unallocated credits are delegated to [CashCreditProofResolver]; `NEEDS_MANUAL_REVIEW` is never eligible.
 */
object PaymentClaimBalanceResolver {

    private const val SOURCE_MICROSOFT_TODO = "MICROSOFT_TODO"
    private const val MAX_SUPPORTED_MAJOR_AMOUNT = 1_000_000_000_000.0
    private val LEGACY_TX_KEY_REGEX = Regex("""^LEGACY_TX_(\d+)$""")
    private val UNIFIED_TX_KEY_REGEX = Regex("""^UNIFIED_TX_(\d+)_.+$""")
    private val CARRY_OR_REM_KEY_REGEX = Regex("""^(?:CARRY|REM):(.+?):v\d+(?::.*)?$""")
    private val CREDIT_ROOT_TOKEN_REGEX = Regex("""\[CREDIT_ROOT=([^|\]]+)(?:\|ORIG_H=(\d+))?\]""")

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

    fun resolve(
        installments: List<ScheduledInstallmentEntity>,
        payments: List<PaymentEntity>,
        transactions: List<PaymentCollectionTransactionEntity>,
        legalActions: List<LegalActionEntity> = emptyList(),
        auditLogs: List<ContractScheduleAuditLogEntity> = emptyList(),
        tenantNotesById: Map<Long, String> = emptyMap(),
        tenantSourceSystemsById: Map<Long, String> = emptyMap(),
        consumedRootKeys: Set<String> = emptySet(),
        consumedParentPaymentIds: Set<Long> = emptySet()
    ): BalanceResolutionResult {
        val dedupedInstallments = deduplicateInstallments(installments)
        val dedupedPayments = deduplicatePayments(payments)
        val dedupedTransactions = deduplicateTransactions(transactions)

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

        val installmentsById = dedupedInstallments
            .filter { it.id > 0L }
            .associateBy { it.id }

        val representationByPaymentKey = LinkedHashMap<String, PaymentLedgerRepresentation>(dedupedPayments.size)
        val paymentIndicesByInstallmentId = HashMap<Long, MutableList<Int>>(dedupedPayments.size)
        val paymentIdxById = HashMap<Long, Int>(dedupedPayments.size)
        val eligibleFallbackPaymentsByKey = HashMap<Triple<Long, Long, AppLocalDate>, MutableList<Pair<Int, PaymentEntity>>>()

        dedupedPayments.forEachIndexed { payIdx, p ->
            val key = paymentIdentityKey(p, payIdx)
            val rep = if (p.id > 0L) {
                creditProofResult.paymentRepresentations[p.id] ?: CashCreditProofResolver.emptyLedgerRepresentation(p)
            } else {
                CashCreditProofResolver.emptyLedgerRepresentation(p)
            }
            representationByPaymentKey[key] = rep
            if (p.id > 0L) {
                paymentIdxById.putIfAbsent(p.id, payIdx)
            }
            val payInstId = p.installmentId
            if (payInstId != null && payInstId > 0L) {
                paymentIndicesByInstallmentId.getOrPut(payInstId) { mutableListOf() }.add(payIdx)
            }
            if (p.installmentId == null &&
                p.statusEnum != PaymentStatus.REVERSED &&
                p.tenantId != null &&
                p.scheduleId != null &&
                !isStandaloneFeeOrDeposit(p, installmentsById)
            ) {
                val fallbackKey = Triple(p.tenantId, p.scheduleId, AppLocalDate.fromEpochMillis(p.dueDateMillis))
                eligibleFallbackPaymentsByKey.getOrPut(fallbackKey) { mutableListOf() }.add(payIdx to p)
            }
        }

        // Link each PaymentEntity to at most one installment cleanly so no payment ever contributes twice.
        // Active (non-CANCELLED) installments always take priority (CONFIRMED before PENDING_REVIEW)
        // before any CANCELLED installment fallback runs.
        val paymentsByInstallmentIdx = LinkedHashMap<Int, MutableList<Pair<Int, PaymentEntity>>>()
        val assignedPaymentIndices = HashSet<Int>(dedupedPayments.size)

        val activeInstIndicesOrdered = dedupedInstallments.indices
            .filter { dedupedInstallments[it].status != InstallmentStatus.CANCELLED.name }
            .sortedBy {
                if (dedupedInstallments[it].approvalState == InstallmentApprovalState.CONFIRMED.name) 0 else 1
            }
        val cancelledInstIndices = dedupedInstallments.indices
            .filter { dedupedInstallments[it].status == InstallmentStatus.CANCELLED.name }

        // Pass 1A: Direct payment.installmentId match on active installments
        activeInstIndicesOrdered.forEach { instIdx ->
            val inst = dedupedInstallments[instIdx]
            if (inst.id <= 0L) return@forEach
            val matchingIndices = paymentIndicesByInstallmentId[inst.id] ?: return@forEach
            val bucket = paymentsByInstallmentIdx.getOrPut(instIdx) { mutableListOf() }
            for (payIdx in matchingIndices) {
                if (assignedPaymentIndices.add(payIdx)) {
                    bucket += payIdx to dedupedPayments[payIdx]
                }
            }
        }

        // Pass 1B: Direct inst.legacyPaymentId match on active installments
        activeInstIndicesOrdered.forEach { instIdx ->
            val inst = dedupedInstallments[instIdx]
            val legacyId = inst.legacyPaymentId ?: return@forEach
            if (legacyId <= 0L) return@forEach
            val payIdx = paymentIdxById[legacyId] ?: return@forEach
            if (assignedPaymentIndices.add(payIdx)) {
                paymentsByInstallmentIdx.getOrPut(instIdx) { mutableListOf() }
                    .add(payIdx to dedupedPayments[payIdx])
            }
        }

        // Pass 2: Same-schedule + same-tenant + same-category + same-local-date (TimeZone.getDefault()) fallback for unlinked rent claims
        activeInstIndicesOrdered.forEach { instIdx ->
            val inst = dedupedInstallments[instIdx]
            val instTenantId = inst.tenantId ?: return@forEach
            val instScheduleId = inst.scheduleId ?: return@forEach
            val instDate = AppLocalDate.fromEpochMillis(inst.dueDateMillis)
            val candidates = eligibleFallbackPaymentsByKey[Triple(instTenantId, instScheduleId, instDate)]
                ?: return@forEach
            var bucket: MutableList<Pair<Int, PaymentEntity>>? = null
            for ((payIdx, pay) in candidates) {
                if (payIdx in assignedPaymentIndices) continue
                if (pay.categoryEnum.name != inst.category &&
                    !(inst.category == PaymentCategory.RENT.name && pay.categoryEnum == PaymentCategory.DEBT &&
                        PaymentBondClassifier.detectUnambiguousFeeCategoryFromNotes(pay.notes) == null)
                ) {
                    continue
                }
                if (bucket == null) {
                    bucket = paymentsByInstallmentIdx.getOrPut(instIdx) { mutableListOf() }
                }
                bucket += payIdx to pay
                assignedPaymentIndices += payIdx
            }
        }

        // Pass 1C: CANCELLED installments only receive payments not claimed by any active installment
        cancelledInstIndices.forEach { instIdx ->
            val inst = dedupedInstallments[instIdx]
            val candidateIndices = ArrayList<Int>(2)
            if (inst.id > 0L) {
                paymentIndicesByInstallmentId[inst.id]?.forEach { idx ->
                    if (idx !in assignedPaymentIndices) candidateIndices += idx
                }
            }
            val legacyId = inst.legacyPaymentId
            if (legacyId != null && legacyId > 0L) {
                paymentIdxById[legacyId]?.let { idx ->
                    if (idx !in assignedPaymentIndices && idx !in candidateIndices) {
                        candidateIndices += idx
                    }
                }
            }
            if (candidateIndices.isNotEmpty()) {
                candidateIndices.sort()
                val bucket = paymentsByInstallmentIdx.getOrPut(instIdx) { mutableListOf() }
                for (payIdx in candidateIndices) {
                    if (assignedPaymentIndices.add(payIdx)) {
                        bucket += payIdx to dedupedPayments[payIdx]
                    }
                }
            }
        }

        // Single-pass index of transactions for O(1) lookup per installment & per unlinked payment
        val txsByInstallmentId = HashMap<Long, MutableList<Pair<Int, PaymentCollectionTransactionEntity>>>(dedupedTransactions.size)
        val txsByNullIdInstallmentKey = HashMap<String, MutableList<Pair<Int, PaymentCollectionTransactionEntity>>>()
        val allocatedTxsByOwnerPaymentId = HashMap<Long, MutableList<Pair<Int, PaymentCollectionTransactionEntity>>>(dedupedTransactions.size)

        dedupedTransactions.forEachIndexed { txIdx, tx ->
            val txInstId = tx.installmentId
            val txInstKey = tx.installmentKey
            if (txInstId != null) {
                txsByInstallmentId.getOrPut(txInstId) { mutableListOf() }.add(txIdx to tx)
            } else if (!txInstKey.isNullOrBlank()) {
                txsByNullIdInstallmentKey.getOrPut(txInstKey) { mutableListOf() }.add(txIdx to tx)
            }
            if (tx.allocationStatus == CollectionAllocationStatus.ALLOCATED.name && tx.amountHalalas > 0L) {
                val ownerPaymentId = resolveAllocatedSliceOwnerPaymentId(tx)
                if (ownerPaymentId != null && ownerPaymentId > 0L) {
                    allocatedTxsByOwnerPaymentId.getOrPut(ownerPaymentId) { mutableListOf() }.add(txIdx to tx)
                }
            }
        }

        val installmentsByKey = HashMap<String, ScheduledInstallmentEntity>(dedupedInstallments.size)
        for (inst in dedupedInstallments) {
            if (inst.installmentKey.isNotBlank()) {
                installmentsByKey.putIfAbsent(inst.installmentKey, inst)
            }
        }

        val consumedUnrepresentedPaidIds = HashSet<Long>()
        val ownedInstallmentTxKeys = HashSet<String>(dedupedTransactions.size)
        val installmentBalances = ArrayList<InstallmentBalanceResult>(dedupedInstallments.size)
        val claimBalances = ArrayList<ClaimBalanceResult>(dedupedPayments.size)

        dedupedInstallments.forEachIndexed { instIdx, inst ->
            val isPendingReview = inst.approvalState == InstallmentApprovalState.PENDING_REVIEW.name
            val isCancelled = inst.status == InstallmentStatus.CANCELLED.name
            val isRentInstallment = inst.category == PaymentCategory.RENT.name

            val instOverflow = OverflowTracker()
            val anomalyReasons = ArrayList<String>()
            val expectedHalalas = if (inst.expectedHalalas < 0L) {
                anomalyReasons += "NEGATIVE_EXPECTED_HALALAS"
                0L
            } else {
                inst.expectedHalalas
            }
            val instCollectedField = if (inst.collectedHalalas < 0L) {
                anomalyReasons += "NEGATIVE_INSTALLMENT_COLLECTED_HALALAS"
                0L
            } else {
                inst.collectedHalalas
            }

            // Collect all transactions targeting this installment (by installmentId or installmentKey when un-ID'd)
            val idMatches = if (inst.id > 0L) txsByInstallmentId[inst.id].orEmpty() else emptyList()
            val keyMatches = if (inst.installmentKey.isNotBlank()) txsByNullIdInstallmentKey[inst.installmentKey].orEmpty() else emptyList()
            val matchingTxsIndexed = when {
                idMatches.isEmpty() -> keyMatches
                keyMatches.isEmpty() -> idMatches
                else -> (idMatches + keyMatches).sortedBy { it.first }
            }
            val matchingTxs = matchingTxsIndexed.map { it.second }
            val hasReversedTx = matchingTxs.any { it.allocationStatus == CollectionAllocationStatus.REVERSED.name }
            val allocatedValidIndexed = matchingTxsIndexed.filter { (_, tx) ->
                tx.allocationStatus == CollectionAllocationStatus.ALLOCATED.name && tx.amountHalalas > 0L
            }
            val allocatedValidTxs = allocatedValidIndexed.map { it.second }
            if (isCancelled && allocatedValidIndexed.isNotEmpty()) {
                anomalyReasons += "ALLOCATED_TX_ON_CANCELLED_INSTALLMENT"
            }
            if (!isCancelled) {
                allocatedValidIndexed.forEach { (txIdx, tx) ->
                    ownedInstallmentTxKeys += transactionIdentityKey(tx, txIdx)
                }
            }
            if (matchingTxs.any {
                    it.allocationStatus == CollectionAllocationStatus.ALLOCATED.name && it.amountHalalas <= 0L
                }
            ) {
                anomalyReasons += "NON_POSITIVE_ALLOCATED_TX"
            }

            var txSumHalalas = 0L
            allocatedValidTxs.forEach { tx ->
                txSumHalalas = instOverflow.add(txSumHalalas, tx.amountHalalas)
            }

            val linkedPaymentPairs = paymentsByInstallmentIdx[instIdx].orEmpty()
            val hasReversedLinkedPayment = linkedPaymentPairs.any { (payIdx, pay) ->
                pay.statusEnum == PaymentStatus.REVERSED ||
                    representationByPaymentKey[paymentIdentityKey(pay, payIdx)]?.hasReversedSlice == true
            }

            // Paid linked payments: count unrepresented paid ONLY for NONE or PARTIAL without REVERSED slices.
            val linkedPaidPayments = ArrayList<PaymentEntity>()
            val unrepresentedByPayKey = HashMap<String, Long>()
            var unrepresentedPaidHalalas = 0L
            var linkedPaidHasMismatch = false

            linkedPaymentPairs.forEach { (payIdx, pay) ->
                if (pay.statusEnum != PaymentStatus.PAID) return@forEach
                val payKey = paymentIdentityKey(pay, payIdx)
                val rep = representationByPaymentKey[payKey]
                val repState = rep?.state ?: LedgerRepresentationState.NONE
                val hasReversedSliceOnPay = rep?.hasReversedSlice == true
                if (repState != LedgerRepresentationState.REVERSED_ONLY) {
                    linkedPaidPayments += pay
                }

                var unrepresentedForPay = 0L
                when (repState) {
                    LedgerRepresentationState.NONE -> {
                        if (!hasReversedSliceOnPay) {
                            val alreadyCounted = pay.id > 0L && !consumedUnrepresentedPaidIds.add(pay.id)
                            if (!alreadyCounted) {
                                val validAmt = toValidPositiveHalalasOrNull(pay.amount)
                                if (validAmt == null) {
                                    anomalyReasons += "INVALID_PAID_PAYMENT_AMOUNT_${pay.id}"
                                } else {
                                    unrepresentedForPay = validAmt
                                    unrepresentedPaidHalalas = instOverflow.add(unrepresentedPaidHalalas, validAmt)
                                }
                            }
                        }
                    }
                    LedgerRepresentationState.PARTIAL -> {
                        if (!hasReversedSliceOnPay && rep?.parentAmountHalalas != null) {
                            val alreadyCounted = pay.id > 0L && !consumedUnrepresentedPaidIds.add(pay.id)
                            if (!alreadyCounted) {
                                val missingPart = (rep.parentAmountHalalas - rep.activeLedgerHalalas).coerceAtLeast(0L)
                                if (missingPart > 0L) {
                                    unrepresentedForPay = missingPart
                                    unrepresentedPaidHalalas = instOverflow.add(unrepresentedPaidHalalas, missingPart)
                                }
                            }
                        }
                    }
                    LedgerRepresentationState.FULL,
                    LedgerRepresentationState.REVERSED_ONLY -> Unit
                    LedgerRepresentationState.OVER_REPRESENTED -> {
                        linkedPaidHasMismatch = true
                        anomalyReasons += "LEDGER_OVER_REPRESENTED_PAYMENT_${pay.id}"
                    }
                    LedgerRepresentationState.AMOUNT_MISMATCH -> {
                        linkedPaidHasMismatch = true
                        anomalyReasons += "LEDGER_AMOUNT_MISMATCH_PAYMENT_${pay.id}"
                    }
                }
                unrepresentedByPayKey[payKey] = unrepresentedForPay
            }

            val combinedCollectedHalalas = instOverflow.add(txSumHalalas, unrepresentedPaidHalalas)
            val rawCollectedHalalas = maxOf(combinedCollectedHalalas, instCollectedField)

            val effectiveCollectedHalalas = if (isPendingReview || isCancelled) {
                0L
            } else {
                rawCollectedHalalas
            }
            val pendingReviewHeldHalalas = if (isPendingReview) rawCollectedHalalas else 0L
            val remainingHalalas = if (isPendingReview || isCancelled) {
                0L
            } else {
                (expectedHalalas - effectiveCollectedHalalas).coerceAtLeast(0L)
            }

            // Separate open unpaid claims on this installment and select canonical claim deterministically
            val openClaims = linkedPaymentPairs.filter { (_, pay) ->
                pay.isUnpaidOpen && pay.statusEnum != PaymentStatus.REVERSED
            }
            val sortedOpenClaims = openClaims.sortedWith(
                canonicalClaimComparator(
                    inst = inst,
                    remainingHalalas = remainingHalalas,
                    installmentsById = installmentsById
                )
            )
            val canonicalPair = sortedOpenClaims.firstOrNull()
            val hasClaimConflict = sortedOpenClaims.size > 1

            var canonicalClaimResult: ClaimBalanceResult? = null
            val conflictClaims = ArrayList<ClaimBalanceResult>()

            sortedOpenClaims.forEachIndexed { rank, (payIdx, pay) ->
                val rep = representationByPaymentKey[paymentIdentityKey(pay, payIdx)]!!
                val recordedHalalas = toValidNonNegativeHalalasOrNull(pay.amount)
                val payAnomalies = ArrayList<String>()
                if (recordedHalalas == null) payAnomalies += "INVALID_PAYMENT_AMOUNT"
                if (isRentInstallment && !isCategoryCompatibleWithInstallment(pay, inst, installmentsById)) {
                    payAnomalies += "NON_RENT_CLAIM_ON_RENT_INSTALLMENT"
                }

                val recordedSafe = recordedHalalas ?: 0L
                val isCanonical = rank == 0
                val claimInheritsInstOverflow = isCanonical && !isCancelled && instOverflow.overflowed
                if (claimInheritsInstOverflow) {
                    payAnomalies += "ARITHMETIC_OVERFLOW_SATURATED"
                }
                val claimRemaining = if (isCanonical && !isCancelled && !isPendingReview) remainingHalalas else 0L
                val claimExpected = if (isCanonical && !isCancelled) expectedHalalas else 0L
                val claimCollected = if (isCanonical && !isCancelled) effectiveCollectedHalalas else 0L
                val amountMismatch = (isCanonical && !isCancelled && !isPendingReview && recordedSafe != remainingHalalas) ||
                    rep.state == LedgerRepresentationState.AMOUNT_MISMATCH ||
                    rep.state == LedgerRepresentationState.OVER_REPRESENTED

                val group = if (isCancelled) {
                    ClaimObligationGroup.REVERSED_OR_CANCELLED
                } else if (isCanonical) {
                    ClaimObligationGroup.RENT_SCHEDULE_CANONICAL
                } else {
                    ClaimObligationGroup.RENT_SCHEDULE_CONFLICT_DISPLAY_ONLY
                }

                val claimRes = ClaimBalanceResult(
                    payment = pay,
                    obligationGroup = group,
                    linkedInstallmentId = inst.id.takeIf { it > 0L },
                    canonicalClaimId = canonicalPair?.second?.id?.takeIf { it > 0L },
                    recordedAmountHalalas = recordedSafe,
                    effectiveExpectedHalalas = claimExpected,
                    effectiveCollectedHalalas = claimCollected,
                    effectiveRemainingHalalas = claimRemaining,
                    isCanonical = isCanonical && !isCancelled,
                    isDisplayOnlyConflict = !isCanonical && !isCancelled,
                    isRepresentedInLedger = rep.isRepresentedInLedger,
                    ledgerRepresentationState = rep.state,
                    hasAmountMismatch = amountMismatch,
                    hasDataAnomaly = payAnomalies.isNotEmpty() || claimInheritsInstOverflow,
                    anomalyReasons = payAnomalies,
                    hasArithmeticOverflow = claimInheritsInstOverflow
                )
                claimBalances += claimRes
                if (isCanonical && !isCancelled) {
                    canonicalClaimResult = claimRes
                } else if (!isCanonical && !isCancelled) {
                    conflictClaims += claimRes
                }
            }

            // Record linked PAID / REVERSED payments in claimBalances for complete claim coverage
            linkedPaymentPairs.forEach { (payIdx, pay) ->
                if (pay.isUnpaidOpen && pay.statusEnum != PaymentStatus.REVERSED) return@forEach
                val payKey = paymentIdentityKey(pay, payIdx)
                val rep = representationByPaymentKey[payKey]!!
                val recordedHalalas = toValidNonNegativeHalalasOrNull(pay.amount)
                val payAnomalies = ArrayList<String>()
                if (recordedHalalas == null) payAnomalies += "INVALID_PAYMENT_AMOUNT"
                if (rep.state == LedgerRepresentationState.OVER_REPRESENTED) {
                    payAnomalies += "LEDGER_OVER_REPRESENTED"
                } else if (rep.state == LedgerRepresentationState.AMOUNT_MISMATCH) {
                    payAnomalies += "LEDGER_AMOUNT_MISMATCH"
                }

                val isRev = pay.statusEnum == PaymentStatus.REVERSED ||
                    rep.state == LedgerRepresentationState.REVERSED_ONLY
                val group = if (isRev || isCancelled) {
                    ClaimObligationGroup.REVERSED_OR_CANCELLED
                } else {
                    ClaimObligationGroup.RENT_SCHEDULE_PAID_RECEIPT
                }
                val receiptOverflow = OverflowTracker()
                if (isCancelled && allocatedValidIndexed.isNotEmpty()) {
                    payAnomalies += "ALLOCATED_TX_ON_CANCELLED_INSTALLMENT"
                }
                val collectedAmt = if (!isRev && !isPendingReview && !isCancelled && pay.statusEnum == PaymentStatus.PAID) {
                    when (rep.state) {
                        LedgerRepresentationState.NONE -> recordedHalalas ?: 0L
                        LedgerRepresentationState.PARTIAL -> {
                            val unrep = unrepresentedByPayKey[payKey] ?: 0L
                            receiptOverflow.add(rep.activeLedgerHalalas, unrep)
                        }
                        LedgerRepresentationState.FULL,
                        LedgerRepresentationState.OVER_REPRESENTED,
                        LedgerRepresentationState.AMOUNT_MISMATCH -> rep.activeLedgerHalalas
                        LedgerRepresentationState.REVERSED_ONLY -> 0L
                    }
                } else {
                    0L
                }
                if (receiptOverflow.overflowed) {
                    payAnomalies += "ARITHMETIC_OVERFLOW_SATURATED"
                }
                claimBalances += ClaimBalanceResult(
                    payment = pay,
                    obligationGroup = group,
                    linkedInstallmentId = inst.id.takeIf { it > 0L },
                    canonicalClaimId = canonicalPair?.second?.id?.takeIf { it > 0L },
                    recordedAmountHalalas = recordedHalalas ?: 0L,
                    effectiveExpectedHalalas = 0L,
                    effectiveCollectedHalalas = collectedAmt,
                    effectiveRemainingHalalas = 0L,
                    isCanonical = false,
                    isDisplayOnlyConflict = false,
                    isRepresentedInLedger = rep.isRepresentedInLedger,
                    ledgerRepresentationState = rep.state,
                    hasAmountMismatch = rep.state == LedgerRepresentationState.AMOUNT_MISMATCH ||
                        rep.state == LedgerRepresentationState.OVER_REPRESENTED,
                    hasDataAnomaly = payAnomalies.isNotEmpty() || receiptOverflow.overflowed,
                    anomalyReasons = payAnomalies,
                    hasArithmeticOverflow = receiptOverflow.overflowed
                )
            }

            if (instOverflow.overflowed) {
                anomalyReasons += "ARITHMETIC_OVERFLOW_SATURATED"
            }
            if (!isCancelled && expectedHalalas > 0L && effectiveCollectedHalalas > expectedHalalas) {
                anomalyReasons += "COLLECTED_EXCEEDS_EXPECTED"
            }

            val hasAmountMismatch = (!isCancelled && txSumHalalas != instCollectedField && (txSumHalalas > 0L || instCollectedField > 0L)) ||
                (canonicalClaimResult?.hasAmountMismatch == true) ||
                (!isCancelled && expectedHalalas > 0L && effectiveCollectedHalalas > expectedHalalas) ||
                (!isCancelled && linkedPaidHasMismatch)

            installmentBalances += InstallmentBalanceResult(
                installment = inst,
                isRentInstallment = isRentInstallment,
                expectedHalalas = expectedHalalas,
                txSumHalalas = txSumHalalas,
                unrepresentedPaidHalalas = unrepresentedPaidHalalas,
                rawCollectedHalalas = rawCollectedHalalas,
                effectiveCollectedHalalas = effectiveCollectedHalalas,
                pendingReviewHeldHalalas = pendingReviewHeldHalalas,
                remainingHalalas = remainingHalalas,
                isPendingReview = isPendingReview,
                isCancelled = isCancelled,
                hasClaimConflict = hasClaimConflict,
                canonicalClaim = canonicalClaimResult,
                conflictDisplayOnlyClaims = conflictClaims,
                linkedPaidPayments = linkedPaidPayments,
                allocatedTransactions = allocatedValidTxs,
                hasAmountMismatch = hasAmountMismatch,
                hasReversedSliceOrPayment = hasReversedTx || hasReversedLinkedPayment,
                hasDataAnomaly = anomalyReasons.isNotEmpty() || instOverflow.overflowed,
                anomalyReasons = anomalyReasons,
                hasArithmeticOverflow = instOverflow.overflowed
            )
        }

        // Process unlinked PaymentEntity records: standalone fees/deposits, standalone DEBT, and unscheduled rent
        dedupedPayments.forEachIndexed { payIdx, pay ->
            if (payIdx in assignedPaymentIndices) return@forEachIndexed
            val rep = representationByPaymentKey[paymentIdentityKey(pay, payIdx)]!!
            val claimOverflow = OverflowTracker()
            val validNonNeg = toValidNonNegativeHalalasOrNull(pay.amount)
            val validPositive = toValidPositiveHalalasOrNull(pay.amount)
            val payAnomalies = ArrayList<String>()
            if (validNonNeg == null) payAnomalies += "INVALID_PAYMENT_AMOUNT"
            val recordedSafe = validNonNeg ?: 0L

            val isReversed = pay.statusEnum == PaymentStatus.REVERSED ||
                rep.state == LedgerRepresentationState.REVERSED_ONLY

            if (isReversed) {
                claimBalances += ClaimBalanceResult(
                    payment = pay,
                    obligationGroup = ClaimObligationGroup.REVERSED_OR_CANCELLED,
                    linkedInstallmentId = null,
                    canonicalClaimId = null,
                    recordedAmountHalalas = recordedSafe,
                    effectiveExpectedHalalas = 0L,
                    effectiveCollectedHalalas = 0L,
                    effectiveRemainingHalalas = 0L,
                    isCanonical = false,
                    isDisplayOnlyConflict = false,
                    isRepresentedInLedger = rep.isRepresentedInLedger,
                    ledgerRepresentationState = rep.state,
                    hasAmountMismatch = false,
                    hasDataAnomaly = payAnomalies.isNotEmpty(),
                    anomalyReasons = payAnomalies
                )
                return@forEachIndexed
            }

            val group = when {
                isStandaloneFeeOrDeposit(pay, installmentsById) ->
                    ClaimObligationGroup.STANDALONE_FEE_OR_DEPOSIT
                pay.categoryEnum == PaymentCategory.DEBT ->
                    ClaimObligationGroup.STANDALONE_DEBT
                else ->
                    ClaimObligationGroup.UNSCHEDULED_RENT_CLAIM
            }

            // Partition ALLOCATED slices referencing this unlinked payment into installment-owned vs unowned
            // so slices already counted/held on an active or PENDING_REVIEW installment NEVER double-count in unscheduled rent.
            // Any unowned ALLOCATED slice targeting a CANCELLED installment stays visible in unscheduled rent with an anomaly flag.
            var ownedAllocatedTxSum = 0L
            var unownedAllocatedTxSum = 0L
            var targetsCancelledInstallment = false
            if (pay.id > 0L) {
                val ownedCandidateSlices = allocatedTxsByOwnerPaymentId[pay.id].orEmpty()
                for ((txIdx, tx) in ownedCandidateSlices) {
                    val txKey = transactionIdentityKey(tx, txIdx)
                    if (txKey in ownedInstallmentTxKeys) {
                        ownedAllocatedTxSum = claimOverflow.add(ownedAllocatedTxSum, tx.amountHalalas)
                    } else {
                        unownedAllocatedTxSum = claimOverflow.add(unownedAllocatedTxSum, tx.amountHalalas)
                        val linkedTargetInst = tx.installmentId?.let { installmentsById[it] }
                            ?: tx.installmentKey?.takeIf { it.isNotBlank() }?.let { k -> installmentsByKey[k] }
                        if (linkedTargetInst?.status == InstallmentStatus.CANCELLED.name) {
                            targetsCancelledInstallment = true
                        }
                    }
                }
            }

            if (targetsCancelledInstallment) {
                payAnomalies += "ALLOCATED_TX_ON_CANCELLED_INSTALLMENT"
            }
            if (rep.state == LedgerRepresentationState.OVER_REPRESENTED) {
                payAnomalies += "LEDGER_OVER_REPRESENTED"
            } else if (rep.state == LedgerRepresentationState.AMOUNT_MISMATCH) {
                payAnomalies += "LEDGER_AMOUNT_MISMATCH"
            }

            val collectedHalalas: Long
            val expectedHalalas: Long
            val remainingHalalas: Long

            when {
                pay.statusEnum == PaymentStatus.PAID -> {
                    val unrepresentedForPay = when (rep.state) {
                        LedgerRepresentationState.NONE -> {
                            if (!rep.hasReversedSlice && validPositive != null) {
                                val alreadyCounted = pay.id > 0L && !consumedUnrepresentedPaidIds.add(pay.id)
                                if (alreadyCounted) 0L else validPositive
                            } else {
                                0L
                            }
                        }
                        LedgerRepresentationState.PARTIAL -> {
                            if (!rep.hasReversedSlice && rep.parentAmountHalalas != null) {
                                val alreadyCounted = pay.id > 0L && !consumedUnrepresentedPaidIds.add(pay.id)
                                if (alreadyCounted) 0L else (rep.parentAmountHalalas - rep.activeLedgerHalalas).coerceAtLeast(0L)
                            } else {
                                0L
                            }
                        }
                        LedgerRepresentationState.FULL,
                        LedgerRepresentationState.OVER_REPRESENTED,
                        LedgerRepresentationState.AMOUNT_MISMATCH,
                        LedgerRepresentationState.REVERSED_ONLY -> 0L
                    }

                    collectedHalalas = claimOverflow.add(unownedAllocatedTxSum, unrepresentedForPay)
                    expectedHalalas = when {
                        group == ClaimObligationGroup.UNSCHEDULED_RENT_CLAIM && ownedAllocatedTxSum > 0L && collectedHalalas == 0L -> 0L
                        group == ClaimObligationGroup.UNSCHEDULED_RENT_CLAIM && ownedAllocatedTxSum > 0L -> collectedHalalas
                        else -> recordedSafe
                    }
                    remainingHalalas = 0L
                }
                pay.isUnpaidOpen -> {
                    val residualExpected = if (ownedAllocatedTxSum > 0L) {
                        (recordedSafe - ownedAllocatedTxSum).coerceAtLeast(0L)
                    } else {
                        recordedSafe
                    }
                    collectedHalalas = unownedAllocatedTxSum
                    expectedHalalas = maxOf(residualExpected, collectedHalalas)
                    remainingHalalas = (expectedHalalas - collectedHalalas).coerceAtLeast(0L)
                }
                else -> {
                    expectedHalalas = 0L
                    collectedHalalas = 0L
                    remainingHalalas = 0L
                }
            }

            if (claimOverflow.overflowed) {
                payAnomalies += "ARITHMETIC_OVERFLOW_SATURATED"
            }

            claimBalances += ClaimBalanceResult(
                payment = pay,
                obligationGroup = group,
                linkedInstallmentId = pay.installmentId,
                canonicalClaimId = pay.id.takeIf { it > 0L && pay.isUnpaidOpen },
                recordedAmountHalalas = recordedSafe,
                effectiveExpectedHalalas = expectedHalalas,
                effectiveCollectedHalalas = collectedHalalas,
                effectiveRemainingHalalas = remainingHalalas,
                isCanonical = pay.isUnpaidOpen,
                isDisplayOnlyConflict = false,
                isRepresentedInLedger = rep.isRepresentedInLedger,
                ledgerRepresentationState = rep.state,
                hasAmountMismatch = rep.state == LedgerRepresentationState.AMOUNT_MISMATCH ||
                    rep.state == LedgerRepresentationState.OVER_REPRESENTED,
                hasDataAnomaly = payAnomalies.isNotEmpty() || claimOverflow.overflowed,
                anomalyReasons = payAnomalies,
                hasArithmeticOverflow = claimOverflow.overflowed
            )
        }

        val rentInstallments = installmentBalances.filter { it.isRentInstallment }
        val standaloneFees = claimBalances.filter { it.obligationGroup == ClaimObligationGroup.STANDALONE_FEE_OR_DEPOSIT }
        val standaloneDebts = claimBalances.filter { it.obligationGroup == ClaimObligationGroup.STANDALONE_DEBT }
        val unscheduledRent = claimBalances.filter { it.obligationGroup == ClaimObligationGroup.UNSCHEDULED_RENT_CLAIM }

        val summary = buildPortfolioSummary(
            installmentBalances = installmentBalances,
            claimBalances = claimBalances,
            creditProofResult = creditProofResult
        )

        return BalanceResolutionResult(
            installmentBalances = installmentBalances,
            rentInstallmentBalances = rentInstallments,
            claimBalances = claimBalances,
            standaloneFeeAndDepositObligations = standaloneFees,
            standaloneDebtObligations = standaloneDebts,
            unscheduledRentClaims = unscheduledRent,
            creditProofResult = creditProofResult,
            portfolioSummary = summary
        )
    }

    internal fun buildPortfolioSummary(
        installmentBalances: List<InstallmentBalanceResult>,
        claimBalances: List<ClaimBalanceResult>,
        creditProofResult: CreditProofPortfolioResult
    ): PortfolioBalanceSummary {
        val rentInstallments = installmentBalances.filter { it.isRentInstallment }
        val standaloneFees = claimBalances.filter { it.obligationGroup == ClaimObligationGroup.STANDALONE_FEE_OR_DEPOSIT }
        val standaloneDebts = claimBalances.filter { it.obligationGroup == ClaimObligationGroup.STANDALONE_DEBT }
        val unscheduledRent = claimBalances.filter { it.obligationGroup == ClaimObligationGroup.UNSCHEDULED_RENT_CLAIM }

        val portfolioOverflow = OverflowTracker()
        var schedExpected = 0L
        var schedCollected = 0L
        var schedRemaining = 0L
        var pendingHeld = 0L
        var pendingCount = 0
        var conflictedCount = 0
        var conflictDisplayCount = 0

        rentInstallments.forEach { ib ->
            if (!ib.isCancelled && !ib.isPendingReview) {
                schedExpected = portfolioOverflow.add(schedExpected, ib.expectedHalalas)
                schedCollected = portfolioOverflow.add(schedCollected, ib.effectiveCollectedHalalas)
                schedRemaining = portfolioOverflow.add(schedRemaining, ib.remainingHalalas)
            }
            if (ib.isPendingReview && !ib.isCancelled) {
                pendingCount++
                pendingHeld = portfolioOverflow.add(pendingHeld, ib.pendingReviewHeldHalalas)
            }
            if (ib.hasClaimConflict) {
                conflictedCount++
                conflictDisplayCount += ib.conflictDisplayOnlyClaims.size
            }
        }

        val nonRentInstallments = installmentBalances.filter { !it.isRentInstallment && !it.isCancelled && !it.isPendingReview }
        var feeExpected = 0L
        var feeCollected = 0L
        var feeRemaining = 0L
        nonRentInstallments.forEach { ib ->
            feeExpected = portfolioOverflow.add(feeExpected, ib.expectedHalalas)
            feeCollected = portfolioOverflow.add(feeCollected, ib.effectiveCollectedHalalas)
            feeRemaining = portfolioOverflow.add(feeRemaining, ib.remainingHalalas)
        }
        standaloneFees.forEach { cb ->
            feeExpected = portfolioOverflow.add(feeExpected, cb.effectiveExpectedHalalas)
            feeCollected = portfolioOverflow.add(feeCollected, cb.effectiveCollectedHalalas)
            feeRemaining = portfolioOverflow.add(feeRemaining, cb.effectiveRemainingHalalas)
        }

        var debtExpected = 0L
        var debtCollected = 0L
        var debtRemaining = 0L
        standaloneDebts.forEach { cb ->
            debtExpected = portfolioOverflow.add(debtExpected, cb.effectiveExpectedHalalas)
            debtCollected = portfolioOverflow.add(debtCollected, cb.effectiveCollectedHalalas)
            debtRemaining = portfolioOverflow.add(debtRemaining, cb.effectiveRemainingHalalas)
        }

        var unschedRentExpected = 0L
        var unschedRentCollected = 0L
        var unschedRentRemaining = 0L
        unscheduledRent.forEach { cb ->
            unschedRentExpected = portfolioOverflow.add(unschedRentExpected, cb.effectiveExpectedHalalas)
            unschedRentCollected = portfolioOverflow.add(unschedRentCollected, cb.effectiveCollectedHalalas)
            unschedRentRemaining = portfolioOverflow.add(unschedRentRemaining, cb.effectiveRemainingHalalas)
        }

        var eligibleUnallocatedTotal = 0L
        creditProofResult.eligibleAssessments.forEach { assessment ->
            eligibleUnallocatedTotal = portfolioOverflow.add(
                eligibleUnallocatedTotal,
                assessment.eligibleHalalas.coerceAtLeast(0L)
            )
        }

        var manualReviewUnallocatedTotal = 0L
        creditProofResult.manualReviewAssessments.forEach { assessment ->
            manualReviewUnallocatedTotal = portfolioOverflow.add(
                manualReviewUnallocatedTotal,
                assessment.transaction.amountHalalas.coerceAtLeast(0L)
            )
        }

        val anyOverflow = portfolioOverflow.overflowed ||
            installmentBalances.any { it.hasArithmeticOverflow } ||
            claimBalances.any { it.hasArithmeticOverflow }
        val summaryAnomalies = ArrayList<String>()
        if (anyOverflow) {
            summaryAnomalies += "ARITHMETIC_OVERFLOW_SATURATED"
        }
        if (installmentBalances.any { it.hasDataAnomaly } || claimBalances.any { it.hasDataAnomaly }) {
            summaryAnomalies += "CHILD_DATA_ANOMALY_PRESENT"
        }

        return PortfolioBalanceSummary(
            scheduledRentExpectedHalalas = schedExpected,
            scheduledRentCollectedHalalas = schedCollected,
            scheduledRentRemainingHalalas = schedRemaining,
            unscheduledRentExpectedHalalas = unschedRentExpected,
            unscheduledRentCollectedHalalas = unschedRentCollected,
            unscheduledRentRemainingHalalas = unschedRentRemaining,
            standaloneFeeExpectedHalalas = feeExpected,
            standaloneFeeCollectedHalalas = feeCollected,
            standaloneFeeRemainingHalalas = feeRemaining,
            standaloneDebtExpectedHalalas = debtExpected,
            standaloneDebtCollectedHalalas = debtCollected,
            standaloneDebtRemainingHalalas = debtRemaining,
            pendingReviewHeldHalalas = pendingHeld,
            pendingReviewInstallmentsCount = pendingCount,
            conflictedInstallmentsCount = conflictedCount,
            conflictDisplayOnlyClaimsCount = conflictDisplayCount,
            eligibleUnallocatedCreditHalalas = eligibleUnallocatedTotal,
            manualReviewUnallocatedCreditHalalas = manualReviewUnallocatedTotal,
            hasArithmeticOverflow = anyOverflow,
            hasDataAnomaly = summaryAnomalies.isNotEmpty(),
            anomalyReasons = summaryAnomalies
        )
    }

    private fun isCategoryCompatibleWithInstallment(
        payment: PaymentEntity,
        inst: ScheduledInstallmentEntity,
        installmentsById: Map<Long, ScheduledInstallmentEntity>
    ): Boolean {
        return if (inst.category == PaymentCategory.RENT.name) {
            payment.categoryEnum == PaymentCategory.RENT ||
                (payment.categoryEnum == PaymentCategory.DEBT && !isStandaloneFeeOrDeposit(payment, installmentsById))
        } else {
            payment.categoryEnum.name == inst.category
        }
    }

    private fun canonicalClaimComparator(
        inst: ScheduledInstallmentEntity,
        remainingHalalas: Long,
        installmentsById: Map<Long, ScheduledInstallmentEntity>
    ): Comparator<Pair<Int, PaymentEntity>> {
        return compareByDescending<Pair<Int, PaymentEntity>> { (_, p) ->
            isCategoryCompatibleWithInstallment(p, inst, installmentsById)
        }
            .thenByDescending { (_, p) -> toValidPositiveHalalasOrNull(p.amount) == remainingHalalas }
            .thenByDescending { (_, p) -> p.installmentId != null && p.installmentId == inst.id }
            .thenByDescending { (_, p) -> inst.legacyPaymentId != null && p.id == inst.legacyPaymentId }
            .thenBy { (_, p) ->
                when (p.categoryEnum) {
                    PaymentCategory.RENT -> 0
                    PaymentCategory.DEBT -> 1
                    else -> 2
                }
            }
            .thenBy { (_, p) -> if (p.sourceSystem == SOURCE_MICROSOFT_TODO) 1 else 0 }
            .thenBy { (_, p) -> if (p.isManuallyEdited) 1 else 0 }
            .thenBy { (_, p) -> p.dueDateMillis }
            .thenBy { (_, p) -> if (p.id > 0L) 0 else 1 }
            .thenBy { (_, p) -> p.id }
            .thenBy { (_, p) -> p.createdAt }
            .thenBy { (_, p) -> p.receiptNumber }
            .thenBy { (idx, _) -> idx }
    }

    private fun resolveAllocatedSliceOwnerPaymentId(
        tx: PaymentCollectionTransactionEntity
    ): Long? {
        if (tx.legacyPaymentId != null) return tx.legacyPaymentId.takeIf { it > 0L }
        val key = tx.transactionKey.trim()
        LEGACY_TX_KEY_REGEX.matchEntire(key)?.let {
            return it.groupValues[1].toLongOrNull()?.takeIf { id -> id > 0L }
        }
        UNIFIED_TX_KEY_REGEX.matchEntire(key)?.let {
            return it.groupValues[1].toLongOrNull()?.takeIf { id -> id > 0L }
        }
        CARRY_OR_REM_KEY_REGEX.matchEntire(key)?.let { match ->
            val root = match.groupValues[1].trim()
            LEGACY_TX_KEY_REGEX.matchEntire(root)?.let { return it.groupValues[1].toLongOrNull()?.takeIf { id -> id > 0L } }
            UNIFIED_TX_KEY_REGEX.matchEntire(root)?.let { return it.groupValues[1].toLongOrNull()?.takeIf { id -> id > 0L } }
        }
        val tokenRoot = CREDIT_ROOT_TOKEN_REGEX.find(tx.notes)?.groupValues?.getOrNull(1)?.trim()
        if (!tokenRoot.isNullOrEmpty()) {
            LEGACY_TX_KEY_REGEX.matchEntire(tokenRoot)?.let { return it.groupValues[1].toLongOrNull()?.takeIf { id -> id > 0L } }
            UNIFIED_TX_KEY_REGEX.matchEntire(tokenRoot)?.let { return it.groupValues[1].toLongOrNull()?.takeIf { id -> id > 0L } }
        }
        return null
    }

    private fun transactionIdentityKey(tx: PaymentCollectionTransactionEntity, idx: Int): String = when {
        tx.id > 0L -> "ID:${tx.id}"
        tx.transactionKey.isNotBlank() -> "KEY:${tx.transactionKey.trim()}"
        else -> "POS:$idx:${System.identityHashCode(tx)}"
    }

    private fun isStandaloneFeeOrDeposit(
        payment: PaymentEntity,
        installmentsById: Map<Long, ScheduledInstallmentEntity>
    ): Boolean {
        val cat = payment.categoryEnum
        if (cat == PaymentCategory.BROKERAGE_FEE ||
            cat == PaymentCategory.SECURITY_DEPOSIT ||
            cat == PaymentCategory.CANCELLATION_FEE ||
            cat == PaymentCategory.OTHER_FEE
        ) {
            return true
        }
        if (cat == PaymentCategory.DEBT) {
            val linkedInst = payment.installmentId?.let { installmentsById[it] }
            if (linkedInst != null && linkedInst.category != PaymentCategory.RENT.name) return true
            return PaymentBondClassifier.detectUnambiguousFeeCategoryFromNotes(payment.notes) != null
        }
        val classification = PaymentBondClassifier.classifyPayment(payment, installmentsById)
        return when (classification.effectiveCategory) {
            PaymentCategory.BROKERAGE_FEE,
            PaymentCategory.SECURITY_DEPOSIT,
            PaymentCategory.CANCELLATION_FEE,
            PaymentCategory.OTHER_FEE -> true
            else -> false
        }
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
            val key = transactionIdentityKey(tx, idx)
            if (seen.add(key)) out += tx
        }
        return out
    }

    private fun paymentIdentityKey(payment: PaymentEntity, index: Int): String =
        if (payment.id > 0L) "ID:${payment.id}" else "IDX:$index"

    internal fun toValidPositiveHalalasOrNull(decimal: BigDecimal): Long? {
        if (decimal.signum() <= 0) return null
        if (decimal.compareTo(BigDecimal.valueOf(MAX_SUPPORTED_MAJOR_AMOUNT)) > 0) return null
        if (decimal.stripTrailingZeros().scale() > 2) return null
        return runCatching { MoneyHalala.toHalalas(decimal) }.getOrNull()?.takeIf { it > 0L }
    }

    internal fun toValidNonNegativeHalalasOrNull(decimal: BigDecimal): Long? {
        if (decimal.signum() < 0) return null
        if (decimal.compareTo(BigDecimal.valueOf(MAX_SUPPORTED_MAJOR_AMOUNT)) > 0) return null
        if (decimal.compareTo(BigDecimal.ZERO) != 0 && decimal.stripTrailingZeros().scale() > 2) return null
        return runCatching { MoneyHalala.toHalalas(decimal) }.getOrNull()?.takeIf { it >= 0L }
    }

    private fun toValidPositiveHalalasOrNull(amount: Double): Long? {
        if (!amount.isFinite() || amount <= 0.0 || amount > MAX_SUPPORTED_MAJOR_AMOUNT) return null
        val decimal = runCatching { BigDecimal.valueOf(amount) }.getOrNull() ?: return null
        return toValidPositiveHalalasOrNull(decimal)
    }

    private fun toValidNonNegativeHalalasOrNull(amount: Double): Long? {
        if (!amount.isFinite() || amount < 0.0 || amount > MAX_SUPPORTED_MAJOR_AMOUNT) return null
        val decimal = runCatching { BigDecimal.valueOf(amount) }.getOrNull() ?: return null
        return toValidNonNegativeHalalasOrNull(decimal)
    }
}
