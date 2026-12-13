package com.example.domain.payments

import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.LegalActionEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.ScheduledInstallmentEntity
import java.math.BigDecimal

enum class CreditEligibilityStatus {
    ELIGIBLE_CASH_CREDIT,
    NEEDS_MANUAL_REVIEW
}

enum class CreditRejectionReason {
    UNALLOCATED_REVIEW_STATUS,
    ALREADY_ALLOCATED,
    REVERSED_SLICE_TAINTED,
    NON_POSITIVE_OR_INVALID_AMOUNT,
    MISSING_LEGACY_PAYMENT_ID_WITHOUT_ROOT,
    CONFLICTING_CREDIT_ROOT,
    MISSING_PARENT_PAYMENT,
    TENANT_MISMATCH,
    PARENT_NOT_PAID,
    PARENT_REVERSED,
    MICROSOFT_TODO_SOURCE,
    WAIVER_OR_SETTLEMENT_NOTE,
    MANUAL_EDIT_UNVERIFIED,
    PARENT_AMOUNT_MISMATCH,
    UNSUPPORTED_FEE_CATEGORY,
    MIXED_FEES_OR_DEPOSIT,
    SAME_PERIOD_CONFLICT_PENDING_REVIEW,
    OPEN_LEGAL_ACTION_DISPUTE,
    CREDIT_ROOT_ALREADY_CONSUMED
}

/**
 * Explicit ledger representation classification for a [PaymentEntity]:
 * - [NONE]: No slices in the ledger match the payment.
 * - [REVERSED_ONLY]: Matching slices exist, and every matching slice is `REVERSED`.
 * - [PARTIAL]: Active non-`REVERSED` positive slices cover strictly less than the parent amount (`0 < active < parent`).
 * - [FULL]: Active non-`REVERSED` positive slices equal the parent amount exactly (`active == parent`) with valid slices.
 * - [OVER_REPRESENTED]: Active non-`REVERSED` positive slices exceed the parent amount (`active > parent`).
 * - [AMOUNT_MISMATCH]: Invalid parent/slice amount, conflicting `ORIG_H`, or a direct 1:1 `LEGACY_TX_<id>` mirror slice whose amount disagrees with the parent payment.
 */
enum class LedgerRepresentationState {
    NONE,
    PARTIAL,
    FULL,
    OVER_REPRESENTED,
    REVERSED_ONLY,
    AMOUNT_MISMATCH
}

data class CreditProofAssessment(
    val transaction: PaymentCollectionTransactionEntity,
    val status: CreditEligibilityStatus,
    val eligibleHalalas: Long,
    val rootKey: String,
    val parentPaymentId: Long?,
    val reasons: List<CreditRejectionReason>,
    val explanation: String
) {
    val isEligible: Boolean
        get() = status == CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT
}

data class PaymentLedgerRepresentation(
    val paymentId: Long,
    val state: LedgerRepresentationState,
    val isRepresentedInLedger: Boolean,
    val activeLedgerHalalas: Long,
    val reversedLedgerHalalas: Long,
    val parentAmountHalalas: Long?,
    val amountMatchesParent: Boolean,
    val hasReversedSlice: Boolean,
    val hasUnallocatedReviewSlice: Boolean,
    val activeSliceKeys: List<String>
)

data class CreditProofPortfolioResult(
    val assessments: List<CreditProofAssessment>,
    val eligibleAssessments: List<CreditProofAssessment>,
    val manualReviewAssessments: List<CreditProofAssessment>,
    val eligibleTotalHalalas: Long,
    val manualReviewTotalHalalas: Long,
    val paymentRepresentations: Map<Long, PaymentLedgerRepresentation>
)

/**
 * Pure Kotlin domain engine that verifies whether unallocated collection slices represent
 * genuine, non-disputed, non-fee, unconsumed cash credits eligible for carryover, while
 * routing any unproven or tainted credit strictly to [CreditEligibilityStatus.NEEDS_MANUAL_REVIEW].
 */
object CashCreditProofResolver {

    private const val SOURCE_MICROSOFT_TODO = "MICROSOFT_TODO"
    private const val SOURCE_UNIFIED_EXTRA = "UNIFIED_EXTRA"
    private const val MAX_SUPPORTED_MAJOR_AMOUNT = 1_000_000_000_000.0

    private val WAIVER_OR_SETTLEMENT_KEYWORDS = listOf(
        "free", "gratis", "waiv", "discount", "settl", "excuse",
        "مجاني", "مجاناً", "مجانا", "إعفاء", "اعفاء", "خصم",
        "مسامح", "تخفيض", "سداد كامل", "شامل المدة", "خالص", "مقاصة", "تصفية"
    )

    private val MIXED_RECEIPT_MARKERS = listOf(
        "بنود مضافة:",
        "بنود مضافة",
        "added items:",
        "added items",
        "إيصال موحد",
        "unified receipt"
    )

    private val FEE_AND_UTILITY_NOTE_KEYWORDS = listOf(
        "عمولة سعي", "عمولة السعي", "عمولة وساطة", "عمولة الوساطة",
        "سعي", "وساطة", "سمسرة", "دلالة", "brokerage", "commission",
        "تأمين مسترد", "مبلغ تأمين", "تأمين عقد", "تأمين الوحدة", "تأمين العقار",
        "تأمين", "تامين", "security deposit", "refundable deposit", "damage deposit",
        "شرط جزائي", "إلغاء مبكر", "الغاء مبكر", "فسخ مبكر", "فسخ عقد",
        "early cancellation", "termination fee", "cancellation fee", "penalty",
        "رسوم إدارية", "رسوم ادارية", "رسوم العقد", "رسوم عقد",
        "رسوم خدمة", "رسوم خدمات", "رسوم صيانة", "رسوم نظافة", "رسوم",
        "مصاريف", "كهرباء", "مياه", "مرافق", "صيانة", "نظافة",
        "admin fee", "administrative fee", "service fee", "maintenance fee",
        "cleaning fee", "utility", "utilities", "electricity", "water fee", "other fee"
    )

    private val ENGLISH_FEE_WORD_REGEX = Regex("""\bfees?\b""", RegexOption.IGNORE_CASE)

    private val CREDIT_ROOT_TOKEN_REGEX = Regex("""\[CREDIT_ROOT=([^|\]]+)(?:\|ORIG_H=(\d+))?\]""")
    private val LEGACY_TX_KEY_REGEX = Regex("""^LEGACY_TX_(\d+)$""")
    private val UNIFIED_TX_KEY_REGEX = Regex("""^UNIFIED_TX_(\d+)_.+$""")
    private val CARRY_OR_REM_KEY_REGEX = Regex("""^(?:CARRY|REM):(.+?):v\d+(?::.*)?$""")

    private val NON_CASH_FEE_CATEGORIES = setOf(
        PaymentCategory.BROKERAGE_FEE,
        PaymentCategory.SECURITY_DEPOSIT,
        PaymentCategory.CANCELLATION_FEE,
        PaymentCategory.OTHER_FEE
    )

    /**
     * Evaluates the exact ledger representation state ([LedgerRepresentationState]) for [payment]
     * across deduplicated [transactions].
     */
    fun resolveLedgerRepresentation(
        payment: PaymentEntity,
        transactions: List<PaymentCollectionTransactionEntity>
    ): PaymentLedgerRepresentation {
        val parentAmountHalalas = toValidPositiveHalalasOrNull(payment.amount)
        if (payment.id <= 0L) {
            return PaymentLedgerRepresentation(
                paymentId = payment.id,
                state = LedgerRepresentationState.NONE,
                isRepresentedInLedger = false,
                activeLedgerHalalas = 0L,
                reversedLedgerHalalas = 0L,
                parentAmountHalalas = parentAmountHalalas,
                amountMatchesParent = false,
                hasReversedSlice = false,
                hasUnallocatedReviewSlice = false,
                activeSliceKeys = emptyList()
            )
        }

        val dedupedTxs = deduplicateTransactions(transactions)
        val matchingSlices = dedupedTxs.filter { tx -> isAnyLedgerSliceForPayment(payment.id, tx) }
        return computeLedgerRepresentationFromSlices(
            payment = payment,
            parentAmountHalalas = parentAmountHalalas,
            matchingSlices = matchingSlices
        )
    }

    internal fun emptyLedgerRepresentation(payment: PaymentEntity): PaymentLedgerRepresentation =
        PaymentLedgerRepresentation(
            paymentId = payment.id,
            state = LedgerRepresentationState.NONE,
            isRepresentedInLedger = false,
            activeLedgerHalalas = 0L,
            reversedLedgerHalalas = 0L,
            parentAmountHalalas = toValidPositiveHalalasOrNull(payment.amount),
            amountMatchesParent = false,
            hasReversedSlice = false,
            hasUnallocatedReviewSlice = false,
            activeSliceKeys = emptyList()
        )

    private fun computeLedgerRepresentationFromSlices(
        payment: PaymentEntity,
        parentAmountHalalas: Long?,
        matchingSlices: List<PaymentCollectionTransactionEntity>
    ): PaymentLedgerRepresentation {
        if (matchingSlices.isEmpty()) {
            return PaymentLedgerRepresentation(
                paymentId = payment.id,
                state = LedgerRepresentationState.NONE,
                isRepresentedInLedger = false,
                activeLedgerHalalas = 0L,
                reversedLedgerHalalas = 0L,
                parentAmountHalalas = parentAmountHalalas,
                amountMatchesParent = false,
                hasReversedSlice = false,
                hasUnallocatedReviewSlice = false,
                activeSliceKeys = emptyList()
            )
        }

        val reversedSlices = matchingSlices.filter { it.allocationStatus == CollectionAllocationStatus.REVERSED.name }
        val nonReversedSlices = matchingSlices.filter { it.allocationStatus != CollectionAllocationStatus.REVERSED.name }
        val activePositiveSlices = nonReversedSlices.filter { it.amountHalalas > 0L }
        val hasInvalidNonReversedSlice = nonReversedSlices.any { it.amountHalalas <= 0L }

        val activeSum = activePositiveSlices.sumOf { it.amountHalalas }
        val reversedSum = reversedSlices.filter { it.amountHalalas > 0L }.sumOf { it.amountHalalas }
        val hasReversed = reversedSlices.isNotEmpty()
        val hasReview = activePositiveSlices.any { it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_REVIEW.name }

        val hasOrigHalalasMismatch = parentAmountHalalas != null && nonReversedSlices.any { slice ->
            val origH = parseCreditRootToken(slice.notes)?.second
            origH != null && origH != parentAmountHalalas
        }
        val isSingleLegacyDirectMirrorMismatch = parentAmountHalalas != null &&
            nonReversedSlices.size == 1 &&
            nonReversedSlices.single().transactionKey.trim() == "LEGACY_TX_${payment.id}" &&
            activeSum != parentAmountHalalas

        val state = when {
            activePositiveSlices.isEmpty() && hasReversed && !hasInvalidNonReversedSlice ->
                LedgerRepresentationState.REVERSED_ONLY
            parentAmountHalalas == null || hasInvalidNonReversedSlice || hasOrigHalalasMismatch || isSingleLegacyDirectMirrorMismatch ->
                LedgerRepresentationState.AMOUNT_MISMATCH
            activeSum == parentAmountHalalas ->
                LedgerRepresentationState.FULL
            activeSum < parentAmountHalalas ->
                LedgerRepresentationState.PARTIAL
            else ->
                LedgerRepresentationState.OVER_REPRESENTED
        }

        val amountMatchesParent = state == LedgerRepresentationState.FULL

        return PaymentLedgerRepresentation(
            paymentId = payment.id,
            state = state,
            isRepresentedInLedger = activePositiveSlices.isNotEmpty(),
            activeLedgerHalalas = activeSum,
            reversedLedgerHalalas = reversedSum,
            parentAmountHalalas = parentAmountHalalas,
            amountMatchesParent = amountMatchesParent,
            hasReversedSlice = hasReversed,
            hasUnallocatedReviewSlice = hasReview,
            activeSliceKeys = activePositiveSlices.map { it.transactionKey }
        )
    }

    /**
     * Backward-compatible boolean helper checking whether [payment] has active positive slices in [transactions].
     * Callers needing to distinguish `PARTIAL`, `FULL`, `OVER_REPRESENTED`, `REVERSED_ONLY`, `AMOUNT_MISMATCH`,
     * and `NONE` should call [resolveLedgerRepresentation] or [summarizePaymentLedgerRepresentation].
     */
    fun isRepresentedInLedger(
        payment: PaymentEntity,
        transactions: List<PaymentCollectionTransactionEntity>
    ): Boolean = resolveLedgerRepresentation(payment, transactions).isRepresentedInLedger

    fun summarizePaymentLedgerRepresentation(
        payment: PaymentEntity,
        transactions: List<PaymentCollectionTransactionEntity>
    ): PaymentLedgerRepresentation = resolveLedgerRepresentation(payment, transactions)

    /**
     * Evaluates all unallocated transactions (`UNALLOCATED_HISTORICAL` and `UNALLOCATED_REVIEW`)
     * in [transactions], enforces root-level and parent-level single-use / conservation invariants,
     * and computes ledger representation for [payments].
     */
    fun resolveAll(
        transactions: List<PaymentCollectionTransactionEntity>,
        payments: List<PaymentEntity>,
        installments: List<ScheduledInstallmentEntity> = emptyList(),
        legalActions: List<LegalActionEntity> = emptyList(),
        auditLogs: List<ContractScheduleAuditLogEntity> = emptyList(),
        tenantNotesById: Map<Long, String> = emptyMap(),
        consumedRootKeys: Set<String> = emptySet(),
        tenantSourceSystemsById: Map<Long, String> = emptyMap(),
        consumedParentPaymentIds: Set<Long> = emptySet()
    ): CreditProofPortfolioResult {
        val dedupedTransactions = deduplicateTransactions(transactions)
        val paymentsById = payments.filter { it.id > 0L }.associateBy { it.id }
        val installmentsById = installments.filter { it.id > 0L }.associateBy { it.id }

        // Single-pass index of slices by candidate paymentId, rootKey, and transactionKey to avoid O(P*T) and O(U*T)
        val slicesByPaymentId = HashMap<Long, MutableList<PaymentCollectionTransactionEntity>>(dedupedTransactions.size)
        val slicesByRootKey = HashMap<String, MutableList<PaymentCollectionTransactionEntity>>(dedupedTransactions.size)
        val slicesByTxKey = HashMap<String, MutableList<PaymentCollectionTransactionEntity>>(dedupedTransactions.size)
        val txRootKeys = ArrayList<String>(dedupedTransactions.size)

        dedupedTransactions.forEach { tx ->
            val rk = extractCreditRootKey(tx)
            txRootKeys += rk
            if (rk.isNotBlank()) {
                slicesByRootKey.getOrPut(rk) { mutableListOf() }.add(tx)
            }
            if (tx.transactionKey.isNotBlank()) {
                slicesByTxKey.getOrPut(tx.transactionKey) { mutableListOf() }.add(tx)
            }
            val legacyId = tx.legacyPaymentId?.takeIf { it > 0L }
            val keyPaymentId = extractLegacyPaymentIdFromTransactionKey(tx.transactionKey)?.takeIf { it > 0L }
            val rootPaymentId = extractLegacyPaymentIdFromRootKey(rk)?.takeIf { it > 0L }
            if (legacyId != null) {
                slicesByPaymentId.getOrPut(legacyId) { mutableListOf() }.add(tx)
            }
            if (keyPaymentId != null && keyPaymentId != legacyId) {
                slicesByPaymentId.getOrPut(keyPaymentId) { mutableListOf() }.add(tx)
            }
            if (rootPaymentId != null && rootPaymentId != legacyId && rootPaymentId != keyPaymentId) {
                slicesByPaymentId.getOrPut(rootPaymentId) { mutableListOf() }.add(tx)
            }
        }

        val unallocatedTxs = dedupedTransactions.filter { tx ->
            tx.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name ||
                tx.allocationStatus == CollectionAllocationStatus.UNALLOCATED_REVIEW.name
        }

        val unallocatedCountByRoot = unallocatedTxs
            .groupBy { extractCreditRootKey(it) }
            .mapValues { (_, list) -> list.size }

        val unallocatedCountByParentId = unallocatedTxs
            .mapNotNull { tx -> resolveEffectiveParentId(tx)?.let { parentId -> parentId to tx } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.size }

        val pendingReviewInstallments = installments.filter {
            it.status != InstallmentStatus.CANCELLED.name &&
                it.approvalState == InstallmentApprovalState.PENDING_REVIEW.name
        }
        val openLegalActions = legalActions.filter { !it.isClosed }
        val cashConfirmedAudits = auditLogs.filter { it.actionType == "CASH_RECEIPT_CONFIRMED" }

        val assessments = unallocatedTxs.map { tx ->
            val txRoot = extractCreditRootKey(tx)
            val txParentId = resolveEffectiveParentId(tx)
            val relatedCandidateSet = LinkedHashSet<PaymentCollectionTransactionEntity>()
            if (txParentId != null) {
                slicesByPaymentId[txParentId]?.let { relatedCandidateSet.addAll(it) }
            }
            if (txRoot.isNotBlank()) {
                slicesByRootKey[txRoot]?.let { relatedCandidateSet.addAll(it) }
            }
            if (tx.transactionKey.isNotBlank()) {
                slicesByTxKey[tx.transactionKey]?.let { relatedCandidateSet.addAll(it) }
            }
            val candidateTransactions = relatedCandidateSet.toList()
            assessSingleTransaction(
                tx = tx,
                allTransactions = candidateTransactions,
                paymentsById = paymentsById,
                installments = pendingReviewInstallments,
                installmentsById = installmentsById,
                legalActions = openLegalActions,
                auditLogs = cashConfirmedAudits,
                tenantNotesById = tenantNotesById,
                tenantSourceSystemsById = tenantSourceSystemsById,
                consumedRootKeys = consumedRootKeys,
                consumedParentPaymentIds = consumedParentPaymentIds,
                unallocatedCountByRoot = unallocatedCountByRoot,
                unallocatedCountByParentId = unallocatedCountByParentId
            )
        }

        val eligible = assessments.filter { it.isEligible }
        val manualReview = assessments.filter { !it.isEligible }
        val paymentRepresentations = HashMap<Long, PaymentLedgerRepresentation>(payments.size)
        for (payment in payments) {
            if (payment.id <= 0L || payment.id in paymentRepresentations) continue
            val parentAmountHalalas = toValidPositiveHalalasOrNull(payment.amount)
            val matchingSlices = slicesByPaymentId[payment.id].orEmpty()
            paymentRepresentations[payment.id] = computeLedgerRepresentationFromSlices(
                payment = payment,
                parentAmountHalalas = parentAmountHalalas,
                matchingSlices = matchingSlices
            )
        }

        return CreditProofPortfolioResult(
            assessments = assessments,
            eligibleAssessments = eligible,
            manualReviewAssessments = manualReview,
            eligibleTotalHalalas = eligible.sumOf { it.eligibleHalalas },
            manualReviewTotalHalalas = manualReview.sumOf { it.transaction.amountHalalas.coerceAtLeast(0L) },
            paymentRepresentations = paymentRepresentations
        )
    }

    /**
     * Evaluates a single [transaction] against the full ledger context. Any non-unallocated row
     * (`ALLOCATED` or `REVERSED`) strictly evaluates to [CreditEligibilityStatus.NEEDS_MANUAL_REVIEW].
     */
    fun classifyTransaction(
        transaction: PaymentCollectionTransactionEntity,
        allTransactions: List<PaymentCollectionTransactionEntity>,
        payments: List<PaymentEntity>,
        installments: List<ScheduledInstallmentEntity> = emptyList(),
        legalActions: List<LegalActionEntity> = emptyList(),
        auditLogs: List<ContractScheduleAuditLogEntity> = emptyList(),
        tenantNotesById: Map<Long, String> = emptyMap(),
        consumedRootKeys: Set<String> = emptySet(),
        tenantSourceSystemsById: Map<Long, String> = emptyMap(),
        consumedParentPaymentIds: Set<Long> = emptySet()
    ): CreditProofAssessment {
        val dedupedTransactions = deduplicateTransactions(allTransactions)
        val paymentsById = payments.filter { it.id > 0L }.associateBy { it.id }
        val installmentsById = installments.filter { it.id > 0L }.associateBy { it.id }

        val unallocatedTxs = dedupedTransactions.filter {
            it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name ||
                it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_REVIEW.name
        }
        val unallocatedCountByRoot = unallocatedTxs
            .groupBy { extractCreditRootKey(it) }
            .mapValues { (_, list) -> list.size }
        val unallocatedCountByParentId = unallocatedTxs
            .mapNotNull { tx -> resolveEffectiveParentId(tx)?.let { parentId -> parentId to tx } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.size }

        return assessSingleTransaction(
            tx = transaction,
            allTransactions = dedupedTransactions,
            paymentsById = paymentsById,
            installments = installments,
            installmentsById = installmentsById,
            legalActions = legalActions,
            auditLogs = auditLogs,
            tenantNotesById = tenantNotesById,
            tenantSourceSystemsById = tenantSourceSystemsById,
            consumedRootKeys = consumedRootKeys,
            consumedParentPaymentIds = consumedParentPaymentIds,
            unallocatedCountByRoot = unallocatedCountByRoot,
            unallocatedCountByParentId = unallocatedCountByParentId
        )
    }

    fun extractCreditRootKey(tx: PaymentCollectionTransactionEntity): String {
        val token = parseCreditRootToken(tx.notes)
        if (token != null) {
            return normalizeRootKey(token.first)
        }

        val key = tx.transactionKey.trim()
        if (key.isNotEmpty()) {
            LEGACY_TX_KEY_REGEX.matchEntire(key)?.let { return "LEGACY_TX_${it.groupValues[1]}" }
            UNIFIED_TX_KEY_REGEX.matchEntire(key)?.let { return "LEGACY_TX_${it.groupValues[1]}" }
            CARRY_OR_REM_KEY_REGEX.matchEntire(key)?.let { return normalizeRootKey(it.groupValues[1]) }
            if (key.startsWith("CARRY:") || key.startsWith("REM:")) {
                val remainder = key.substringAfter(':')
                val base = remainder.substringBefore(':').trim()
                if (base.isNotEmpty()) return normalizeRootKey(base)
            }
        }

        tx.legacyPaymentId?.takeIf { it > 0L }?.let { return "LEGACY_TX_$it" }
        return key.ifBlank { "TX_ID_${tx.id}" }
    }

    private fun assessSingleTransaction(
        tx: PaymentCollectionTransactionEntity,
        allTransactions: List<PaymentCollectionTransactionEntity>,
        paymentsById: Map<Long, PaymentEntity>,
        installments: List<ScheduledInstallmentEntity>,
        installmentsById: Map<Long, ScheduledInstallmentEntity>,
        legalActions: List<LegalActionEntity>,
        auditLogs: List<ContractScheduleAuditLogEntity>,
        tenantNotesById: Map<Long, String>,
        tenantSourceSystemsById: Map<Long, String>,
        consumedRootKeys: Set<String>,
        consumedParentPaymentIds: Set<Long>,
        unallocatedCountByRoot: Map<String, Int>,
        unallocatedCountByParentId: Map<Long, Int>
    ): CreditProofAssessment {
        val reasons = linkedSetOf<CreditRejectionReason>()
        val rootKey = extractCreditRootKey(tx)
        val rootToken = parseCreditRootToken(tx.notes)

        when (tx.allocationStatus) {
            CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name -> Unit
            CollectionAllocationStatus.UNALLOCATED_REVIEW.name ->
                reasons += CreditRejectionReason.UNALLOCATED_REVIEW_STATUS
            CollectionAllocationStatus.ALLOCATED.name ->
                reasons += CreditRejectionReason.ALREADY_ALLOCATED
            CollectionAllocationStatus.REVERSED.name ->
                reasons += CreditRejectionReason.REVERSED_SLICE_TAINTED
            else ->
                reasons += CreditRejectionReason.UNALLOCATED_REVIEW_STATUS
        }

        if (tx.installmentId != null) {
            reasons += CreditRejectionReason.ALREADY_ALLOCATED
        }

        if (tx.amountHalalas <= 0L) {
            reasons += CreditRejectionReason.NON_POSITIVE_OR_INVALID_AMOUNT
        }

        if (hasConflictingRootProvenance(tx, rootToken)) {
            reasons += CreditRejectionReason.CONFLICTING_CREDIT_ROOT
        }

        val effectiveParentId = resolveEffectiveParentId(tx)
        val parent: PaymentEntity? = effectiveParentId?.let { paymentsById[it] }

        if (rootKey in consumedRootKeys ||
            (effectiveParentId != null && effectiveParentId in consumedParentPaymentIds) ||
            (unallocatedCountByRoot[rootKey] ?: 0) > 1 ||
            (effectiveParentId != null && (unallocatedCountByParentId[effectiveParentId] ?: 0) > 1)
        ) {
            reasons += CreditRejectionReason.CREDIT_ROOT_ALREADY_CONSUMED
        }

        val relatedSlices = allTransactions.filter { other ->
            isRelatedSlice(tx, other, rootKey, effectiveParentId)
        }

        if (relatedSlices.any { it.allocationStatus == CollectionAllocationStatus.REVERSED.name }) {
            reasons += CreditRejectionReason.REVERSED_SLICE_TAINTED
        }

        if (relatedSlices.any {
                it.allocationStatus != CollectionAllocationStatus.REVERSED.name && it.amountHalalas <= 0L
            }
        ) {
            reasons += CreditRejectionReason.NON_POSITIVE_OR_INVALID_AMOUNT
        }

        if (tx.legacyPaymentId == null) {
            val origHalalas = rootToken?.second
            val hasProvenParentFromRoot = parent != null && origHalalas != null && origHalalas > 0L
            if (!hasProvenParentFromRoot) {
                reasons += CreditRejectionReason.MISSING_LEGACY_PAYMENT_ID_WITHOUT_ROOT
            }
        }

        val effectiveTenantId = tx.tenantId ?: parent?.tenantId
        val tenantSourceSystem = effectiveTenantId?.let { tenantSourceSystemsById[it] }.orEmpty()

        if (parent == null || parent.id <= 0L) {
            reasons += CreditRejectionReason.MISSING_PARENT_PAYMENT
        } else {
            if (tx.tenantId != null && parent.tenantId != null && tx.tenantId != parent.tenantId) {
                reasons += CreditRejectionReason.TENANT_MISMATCH
            } else if ((tx.tenantId == null) != (parent.tenantId == null) || effectiveTenantId == null) {
                reasons += CreditRejectionReason.TENANT_MISMATCH
            }

            when (parent.statusEnum) {
                PaymentStatus.PAID -> Unit
                PaymentStatus.REVERSED -> reasons += CreditRejectionReason.PARENT_REVERSED
                PaymentStatus.PENDING, PaymentStatus.OVERDUE -> reasons += CreditRejectionReason.PARENT_NOT_PAID
            }

            if (isMicrosoftTodoOrigin(parent, tx, tenantSourceSystem)) {
                reasons += CreditRejectionReason.MICROSOFT_TODO_SOURCE
            }

            if (parent.isManuallyEdited && !hasVerifiedManualEditAudit(parent, auditLogs)) {
                reasons += CreditRejectionReason.MANUAL_EDIT_UNVERIFIED
            }

            val parentHalalas = toValidPositiveHalalasOrNull(parent.amount)
            if (parentHalalas == null) {
                reasons += CreditRejectionReason.NON_POSITIVE_OR_INVALID_AMOUNT
            } else {
                val activeSlicesForParent = allTransactions.filter { other ->
                    other.allocationStatus != CollectionAllocationStatus.REVERSED.name &&
                        isSliceForParentOrRoot(parent.id, rootKey, other)
                }
                if (activeSlicesForParent.any { it.amountHalalas <= 0L }) {
                    reasons += CreditRejectionReason.NON_POSITIVE_OR_INVALID_AMOUNT
                } else {
                    val activeSumHalalas = activeSlicesForParent.sumOf { it.amountHalalas }
                    if (activeSumHalalas != parentHalalas) {
                        reasons += CreditRejectionReason.PARENT_AMOUNT_MISMATCH
                    }
                }
                if (rootToken?.second != null && rootToken.second != parentHalalas) {
                    reasons += CreditRejectionReason.PARENT_AMOUNT_MISMATCH
                }
            }

            val isMixed = hasMixedReceiptIndicators(parent, tx, relatedSlices)
            if (isMixed) {
                reasons += CreditRejectionReason.MIXED_FEES_OR_DEPOSIT
            }
            if (hasUnsupportedOrFeeClassification(parent, tx, relatedSlices, installmentsById)) {
                if (!isMixed) {
                    reasons += CreditRejectionReason.UNSUPPORTED_FEE_CATEGORY
                }
            }
        }

        if (parent == null && rootToken?.second != null) {
            val activeSumForRoot = relatedSlices
                .filter { it.allocationStatus != CollectionAllocationStatus.REVERSED.name }
                .sumOf { it.amountHalalas }
            if (activeSumForRoot != rootToken.second) {
                reasons += CreditRejectionReason.PARENT_AMOUNT_MISMATCH
            }
        }

        val tenantNote = effectiveTenantId?.let { tenantNotesById[it] }.orEmpty()
        if (containsWaiverOrSettlement(tx.notes) ||
            containsWaiverOrSettlement(parent?.notes.orEmpty()) ||
            containsWaiverOrSettlement(tenantNote)
        ) {
            reasons += CreditRejectionReason.WAIVER_OR_SETTLEMENT_NOTE
        }

        if (hasOpenLegalDispute(effectiveTenantId, parent, tx, legalActions)) {
            reasons += CreditRejectionReason.OPEN_LEGAL_ACTION_DISPUTE
        }

        if (hasSamePeriodConflictPendingReview(
                tx = tx,
                parent = parent,
                effectiveTenantId = effectiveTenantId,
                installments = installments
            )
        ) {
            reasons += CreditRejectionReason.SAME_PERIOD_CONFLICT_PENDING_REVIEW
        }

        val status = if (reasons.isEmpty()) {
            CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT
        } else {
            CreditEligibilityStatus.NEEDS_MANUAL_REVIEW
        }

        val explanation = if (status == CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT) {
            "Verified cash credit ($rootKey, ${tx.amountHalalas} halalas)"
        } else {
            "Manual review required: ${reasons.joinToString(", ") { it.name }}"
        }

        return CreditProofAssessment(
            transaction = tx,
            status = status,
            eligibleHalalas = if (status == CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT) tx.amountHalalas else 0L,
            rootKey = rootKey,
            parentPaymentId = parent?.id ?: effectiveParentId,
            reasons = reasons.toList(),
            explanation = explanation
        )
    }

    private fun deduplicateTransactions(
        transactions: List<PaymentCollectionTransactionEntity>
    ): List<PaymentCollectionTransactionEntity> {
        if (transactions.size <= 1) return transactions
        val seen = LinkedHashSet<String>(transactions.size)
        val result = ArrayList<PaymentCollectionTransactionEntity>(transactions.size)
        transactions.forEachIndexed { index, tx ->
            val identityKey = when {
                tx.id > 0L -> "ID:${tx.id}"
                tx.transactionKey.isNotBlank() -> "KEY:${tx.transactionKey.trim()}"
                else -> "POS:$index:${System.identityHashCode(tx)}"
            }
            if (seen.add(identityKey)) {
                result += tx
            }
        }
        return result
    }

    private fun normalizeRootKey(rawRoot: String): String {
        val trimmed = rawRoot.trim()
        LEGACY_TX_KEY_REGEX.matchEntire(trimmed)?.let { return "LEGACY_TX_${it.groupValues[1]}" }
        UNIFIED_TX_KEY_REGEX.matchEntire(trimmed)?.let { return "LEGACY_TX_${it.groupValues[1]}" }
        return trimmed
    }

    private fun resolveEffectiveParentId(tx: PaymentCollectionTransactionEntity): Long? {
        if (tx.legacyPaymentId != null && tx.legacyPaymentId > 0L) return tx.legacyPaymentId
        val fromRoot = extractLegacyPaymentIdFromRootKey(extractCreditRootKey(tx))
        if (fromRoot != null && fromRoot > 0L) return fromRoot
        return extractLegacyPaymentIdFromTransactionKey(tx.transactionKey)
    }

    private fun hasConflictingRootProvenance(
        tx: PaymentCollectionTransactionEntity,
        rootToken: Pair<String, Long?>?
    ): Boolean {
        val legacyId = tx.legacyPaymentId?.takeIf { it > 0L }
        val keyPaymentId = extractLegacyPaymentIdFromTransactionKey(tx.transactionKey)

        if (legacyId != null && keyPaymentId != null && legacyId != keyPaymentId) {
            return true
        }

        if (rootToken != null) {
            val normalizedTokenRoot = normalizeRootKey(rootToken.first)
            val tokenPaymentId = extractLegacyPaymentIdFromRootKey(normalizedTokenRoot)
            if (legacyId != null) {
                if (tokenPaymentId == null || tokenPaymentId != legacyId) {
                    return true
                }
            }
            if (keyPaymentId != null) {
                if (tokenPaymentId == null || tokenPaymentId != keyPaymentId) {
                    return true
                }
            }
        }
        return false
    }

    private fun isAnyLedgerSliceForPayment(
        paymentId: Long,
        tx: PaymentCollectionTransactionEntity
    ): Boolean {
        if (paymentId <= 0L) return false
        if (tx.legacyPaymentId == paymentId) return true
        val keyPaymentId = extractLegacyPaymentIdFromTransactionKey(tx.transactionKey)
        if (keyPaymentId == paymentId) return true
        val rootPaymentId = extractLegacyPaymentIdFromRootKey(extractCreditRootKey(tx))
        return rootPaymentId == paymentId
    }

    private fun isSliceForParentOrRoot(
        paymentId: Long,
        rootKey: String,
        candidate: PaymentCollectionTransactionEntity
    ): Boolean {
        if (isAnyLedgerSliceForPayment(paymentId, candidate)) return true
        return rootKey.isNotBlank() && extractCreditRootKey(candidate) == rootKey
    }

    private fun isRelatedSlice(
        target: PaymentCollectionTransactionEntity,
        candidate: PaymentCollectionTransactionEntity,
        targetRootKey: String,
        targetParentId: Long?
    ): Boolean {
        if (targetParentId != null && isAnyLedgerSliceForPayment(targetParentId, candidate)) {
            return true
        }
        if (targetRootKey.isNotBlank() && extractCreditRootKey(candidate) == targetRootKey) return true
        return target.transactionKey.isNotBlank() && candidate.transactionKey == target.transactionKey
    }

    private fun parseCreditRootToken(notes: String): Pair<String, Long?>? {
        val match = CREDIT_ROOT_TOKEN_REGEX.find(notes) ?: return null
        val root = match.groupValues[1].trim()
        if (root.isEmpty()) return null
        val origH = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.toLongOrNull()
        return root to origH
    }

    private fun extractLegacyPaymentIdFromRootKey(rootKey: String): Long? {
        val trimmed = rootKey.trim()
        LEGACY_TX_KEY_REGEX.matchEntire(trimmed)?.let {
            return it.groupValues[1].toLongOrNull()
        }
        UNIFIED_TX_KEY_REGEX.matchEntire(trimmed)?.let {
            return it.groupValues[1].toLongOrNull()
        }
        return null
    }

    private fun extractLegacyPaymentIdFromTransactionKey(rawKey: String): Long? {
        val key = rawKey.trim()
        if (key.isEmpty()) return null
        LEGACY_TX_KEY_REGEX.matchEntire(key)?.let { return it.groupValues[1].toLongOrNull() }
        UNIFIED_TX_KEY_REGEX.matchEntire(key)?.let { return it.groupValues[1].toLongOrNull() }
        CARRY_OR_REM_KEY_REGEX.matchEntire(key)?.let {
            return extractLegacyPaymentIdFromRootKey(it.groupValues[1])
        }
        if (key.startsWith("CARRY:") || key.startsWith("REM:")) {
            val base = key.substringAfter(':').substringBefore(':').trim()
            return extractLegacyPaymentIdFromRootKey(base)
        }
        return null
    }

    private fun isMicrosoftTodoOrigin(
        parent: PaymentEntity,
        tx: PaymentCollectionTransactionEntity,
        tenantSourceSystem: String
    ): Boolean {
        return parent.sourceSystem.equals(SOURCE_MICROSOFT_TODO, ignoreCase = true) ||
            tenantSourceSystem.equals(SOURCE_MICROSOFT_TODO, ignoreCase = true) ||
            parent.sourceTaskId.isNotBlank() ||
            containsMicrosoftTodoMarker(parent.notes) ||
            containsMicrosoftTodoMarker(tx.notes)
    }

    private fun hasVerifiedManualEditAudit(
        payment: PaymentEntity,
        auditLogs: List<ContractScheduleAuditLogEntity>
    ): Boolean {
        val parentHalalas = toValidPositiveHalalasOrNull(payment.amount) ?: return false
        val legacyKeyRegex = Regex("""(?:^|[\s|,;\[\]()=:])LEGACY_TX_${payment.id}(?=$|[\s|,;\[\]()=:])""")
        val paymentIdRegex = Regex("""(?:^|[\s|,;\[\]()])PAYMENT_ID=${payment.id}(?=$|[\s|,;\[\]()])""")
        val receiptTrimmed = payment.receiptNumber.trim()
        val receiptRegex = if (receiptTrimmed.isNotEmpty()) {
            Regex("""(?:^|[\s|,;\[\]()])RECEIPT=${Regex.escape(receiptTrimmed)}(?=$|[\s|,;\[\]()])""")
        } else {
            null
        }
        val halalasRegex = Regex(
            """(?:^|[\s|,;\[\]()])(?:CONFIRMED_HALALAS|AMOUNT_HALALAS|HALALAS)=$parentHalalas(?=$|[\s|,;\[\]()])"""
        )

        return auditLogs.any { log ->
            if (log.actionType != "CASH_RECEIPT_CONFIRMED") return@any false
            if (log.tenantId != null && payment.tenantId != null && log.tenantId != payment.tenantId) {
                return@any false
            }
            val combined = "${log.auditKey} | ${log.reason} | ${log.previousValuesSummary} | ${log.newValuesSummary}"
            if (containsMicrosoftTodoMarker(combined) || containsWaiverOrSettlement(combined)) {
                return@any false
            }
            val referencesPayment = legacyKeyRegex.containsMatchIn(combined) ||
                paymentIdRegex.containsMatchIn(combined) ||
                (receiptRegex?.containsMatchIn(combined) == true)
            val referencesExactAmount = halalasRegex.containsMatchIn(combined)
            referencesPayment && referencesExactAmount
        }
    }

    private fun hasUnsupportedOrFeeClassification(
        parent: PaymentEntity,
        tx: PaymentCollectionTransactionEntity,
        relatedSlices: List<PaymentCollectionTransactionEntity>,
        installmentsById: Map<Long, ScheduledInstallmentEntity>
    ): Boolean {
        if (parent.categoryEnum in NON_CASH_FEE_CATEGORIES) return true
        if (ReceiptProvenance.isExplicitAdditionalReceipt(parent)) return true
        if (ReceiptProvenance.containsEarnestKeyword(parent.notes) ||
            ReceiptProvenance.containsEarnestKeyword(tx.notes)
        ) {
            return true
        }
        if (containsAnyFeeOrUtilityNote(parent.notes) || containsAnyFeeOrUtilityNote(tx.notes)) return true
        if (PaymentBondClassifier.detectUnambiguousFeeCategoryFromNotes(parent.notes) != null) return true
        if (PaymentBondClassifier.detectUnambiguousFeeCategoryFromNotes(tx.notes) != null) return true
        if (ReceiptProvenance.containsExplicitNonRentFeeOrEarnest(parent.notes) ||
            ReceiptProvenance.containsExplicitNonRentFeeOrEarnest(tx.notes)
        ) {
            return true
        }

        if (parent.categoryEnum == PaymentCategory.ADVANCE) {
            return !ReceiptProvenance.isConfirmedContractAdvance(parent)
        }

        if (parent.categoryEnum == PaymentCategory.DEBT) {
            val linkedInst = parent.installmentId?.let { installmentsById[it] } ?: return true
            if (linkedInst.category != PaymentCategory.RENT.name) return true
            if (linkedInst.status == InstallmentStatus.CANCELLED.name) return true
            if (linkedInst.approvalState != InstallmentApprovalState.CONFIRMED.name) return true
            if (parent.tenantId != null && linkedInst.tenantId != null && parent.tenantId != linkedInst.tenantId) {
                return true
            }
            if (relatedSlices.any { containsAnyFeeOrUtilityNote(it.notes) }) return true
            return false
        }

        val classification = PaymentBondClassifier.classifyPayment(parent, installmentsById)
        return when (classification.effectiveCategory) {
            PaymentCategory.RENT -> false
            PaymentCategory.ADVANCE -> !ReceiptProvenance.isConfirmedContractAdvance(parent)
            else -> true
        }
    }

    private fun hasMixedReceiptIndicators(
        parent: PaymentEntity,
        tx: PaymentCollectionTransactionEntity,
        relatedSlices: List<PaymentCollectionTransactionEntity>
    ): Boolean {
        if (parent.sourceSystem == SOURCE_UNIFIED_EXTRA) return true
        val combinedNotes = "${parent.notes}\n${tx.notes}"
        if (MIXED_RECEIPT_MARKERS.any { combinedNotes.contains(it, ignoreCase = true) }) {
            return true
        }
        val unifiedPrefix = "UNIFIED_TX_${parent.id}_"
        val hasUnifiedSlices = relatedSlices.any { it.transactionKey.startsWith(unifiedPrefix) }
        if (hasUnifiedSlices) {
            val hasNonRentSlice = relatedSlices.any { slice ->
                slice.transactionKey.startsWith(unifiedPrefix) &&
                    !slice.transactionKey.endsWith("_RENT") &&
                    !slice.transactionKey.contains("_UNALLOC_")
            }
            if (hasNonRentSlice) return true
        }

        // Mixed rent/advance wording + fee/utility notes in a single receipt
        val hasExplicitFeeNote = containsAnyFeeOrUtilityNote(parent.notes) || containsAnyFeeOrUtilityNote(tx.notes)
        val hasRentOrAdvanceContext = parent.categoryEnum == PaymentCategory.RENT ||
            combinedNotes.contains("إيجار") ||
            combinedNotes.contains("ايجار") ||
            combinedNotes.contains("مقدم") ||
            combinedNotes.contains("عربون") ||
            combinedNotes.contains("rent", ignoreCase = true) ||
            combinedNotes.contains("advance", ignoreCase = true)
        if (hasExplicitFeeNote && hasRentOrAdvanceContext) return true

        // Multiple distinct fee indicators in notes (e.g. "عمولة سعي وتأمين")
        if (countMatchedFeeCategoriesInNotes(combinedNotes) > 1) return true

        return false
    }

    private fun containsAnyFeeOrUtilityNote(notes: String): Boolean {
        if (notes.isBlank()) return false
        val lower = notes.lowercase()
        if (FEE_AND_UTILITY_NOTE_KEYWORDS.any { lower.contains(it) }) return true
        return ENGLISH_FEE_WORD_REGEX.containsMatchIn(lower)
    }

    private fun countMatchedFeeCategoriesInNotes(notes: String): Int {
        if (notes.isBlank()) return 0
        val lower = notes.lowercase()
        val hasBrokerage = listOf("سعي", "وساطة", "سمسرة", "دلالة", "brokerage", "commission")
            .any { lower.contains(it) }
        val hasDeposit = listOf("تأمين", "تامين", "security deposit", "refundable deposit", "damage deposit")
            .any { lower.contains(it) }
        val hasCancellation = listOf("شرط جزائي", "إلغاء مبكر", "الغاء مبكر", "فسخ مبكر", "فسخ عقد", "cancellation fee", "termination fee", "penalty")
            .any { lower.contains(it) }
        val hasUtilityOrAdmin = listOf("رسوم", "مصاريف", "كهرباء", "مياه", "مرافق", "صيانة", "نظافة", "admin fee", "utility", "utilities", "electricity", "water fee")
            .any { lower.contains(it) } || ENGLISH_FEE_WORD_REGEX.containsMatchIn(lower)
        return listOf(hasBrokerage, hasDeposit, hasCancellation, hasUtilityOrAdmin).count { it }
    }

    private fun hasOpenLegalDispute(
        tenantId: Long?,
        parent: PaymentEntity?,
        tx: PaymentCollectionTransactionEntity,
        legalActions: List<LegalActionEntity>
    ): Boolean {
        return legalActions.any { action ->
            if (action.isClosed) return@any false
            if (tenantId != null && action.tenantId != tenantId) return@any false

            val linkedPayments = action.linkedPaymentIds
            val linkedInstallments = action.linkedInstallmentIds

            val matchesPayment = parent != null && parent.id in linkedPayments
            val matchesTxInstallment = tx.installmentId != null && tx.installmentId in linkedInstallments
            val matchesParentInstallment = parent?.installmentId != null && parent.installmentId in linkedInstallments

            val start = action.periodStartMillis
            val end = action.periodEndMillis
            val matchesPeriod = start != null && end != null && start <= end && (
                (parent != null && parent.dueDateMillis in start..end) ||
                    (tx.collectedAtMillis in start..end)
                )

            val isTenantWideOpenAction = linkedPayments.isEmpty() &&
                linkedInstallments.isEmpty() &&
                (start == null || end == null || matchesPeriod)

            matchesPayment || matchesTxInstallment || matchesParentInstallment || matchesPeriod || isTenantWideOpenAction
        }
    }

    private fun hasSamePeriodConflictPendingReview(
        tx: PaymentCollectionTransactionEntity,
        parent: PaymentEntity?,
        effectiveTenantId: Long?,
        installments: List<ScheduledInstallmentEntity>
    ): Boolean {
        return installments.any { inst ->
            if (inst.status == InstallmentStatus.CANCELLED.name) return@any false
            if (inst.approvalState != InstallmentApprovalState.PENDING_REVIEW.name) return@any false

            val directLink = (parent != null && parent.id > 0L && inst.legacyPaymentId == parent.id) ||
                (parent?.installmentId != null && inst.id == parent.installmentId) ||
                (tx.installmentId != null && inst.id == tx.installmentId)
            if (directLink) return@any true

            if (effectiveTenantId != null && inst.tenantId != effectiveTenantId) return@any false

            val exactHashIdMention = if (parent != null && parent.id > 0L) {
                Regex("""#${parent.id}(?![0-9])""").containsMatchIn(inst.reviewReason)
            } else {
                false
            }
            if (exactHashIdMention) return@any true

            val hasValidPeriod = inst.periodEndMillis >= inst.periodStartMillis
            if (!hasValidPeriod) return@any false

            val parentDueOverlaps = parent != null && parent.dueDateMillis in inst.periodStartMillis..inst.periodEndMillis
            val txCollectedOverlaps = tx.collectedAtMillis in inst.periodStartMillis..inst.periodEndMillis

            parentDueOverlaps || txCollectedOverlaps
        }
    }

    private fun containsWaiverOrSettlement(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        return WAIVER_OR_SETTLEMENT_KEYWORDS.any { lower.contains(it) }
    }

    private fun containsMicrosoftTodoMarker(text: String): Boolean {
        if (text.isBlank()) return false
        return text.contains(SOURCE_MICROSOFT_TODO, ignoreCase = true) ||
            text.contains("[تاريخ إكمال المهمة")
    }

    private fun toValidPositiveHalalasOrNull(amount: Double): Long? {
        if (!amount.isFinite() || amount <= 0.0 || amount > MAX_SUPPORTED_MAJOR_AMOUNT) return null
        val decimal = runCatching { BigDecimal.valueOf(amount) }.getOrNull() ?: return null
        if (decimal.stripTrailingZeros().scale() > 2) return null
        return runCatching { MoneyHalala.toHalalas(decimal) }.getOrNull()?.takeIf { it > 0L }
    }
}
