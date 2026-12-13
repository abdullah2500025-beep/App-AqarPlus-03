package com.example.domain.payments

import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.toDomain

data class TodaysDueItem(
    val uniqueKey: String,
    val installmentId: Long?,
    val legacyPaymentId: Long?,
    val tenantId: Long?,
    val tenantName: String,
    val propertyName: String,
    val unitNumber: String,
    val periodIndex: Int,
    val totalInstallmentsCount: Int,
    val installmentCode: String,
    val expectedHalalas: Long,
    val collectedHalalas: Long,
    val remainingHalalas: Long,
    val status: InstallmentStatus,
    val dueDateMillis: Long,
    val actionPayment: PaymentEntity
) {
    val expectedAmount: Double
        get() = MoneyHalala.toDisplayDouble(expectedHalalas)

    val collectedAmount: Double
        get() = MoneyHalala.toDisplayDouble(collectedHalalas)

    val remainingAmount: Double
        get() = MoneyHalala.toDisplayDouble(remainingHalalas)

    val tenantDistinctKey: String
        get() = tenantId?.takeIf { it > 0L }?.let { "id:$it" }
            ?: "name:${tenantName.trim().lowercase()}"

    fun installmentLabel(lang: String): String {
        return if (lang == "en") {
            when {
                periodIndex > 0 && totalInstallmentsCount > 0 -> "Payment #$periodIndex of $totalInstallmentsCount"
                periodIndex > 0 -> "Payment #$periodIndex"
                installmentCode.isNotBlank() -> "Installment $installmentCode"
                else -> "Rent Installment"
            }
        } else {
            when {
                periodIndex > 0 && totalInstallmentsCount > 0 -> "دفعة رقم $periodIndex من $totalInstallmentsCount"
                periodIndex > 0 -> "دفعة رقم $periodIndex"
                installmentCode.isNotBlank() -> "دفعة $installmentCode"
                else -> "دفعة إيجار"
            }
        }
    }
}

data class TodaysDueSummary(
    val localDate: RiyadhDate,
    val items: List<TodaysDueItem>,
    val totalDueHalalas: Long,
    val duePaymentsCount: Int,
    val dueTenantsCount: Int
) {
    val totalDueAmount: Double
        get() = MoneyHalala.toDisplayDouble(totalDueHalalas)
}

/**
 * Idempotent status evaluator and portfolio metrics calculator for scheduled installments.
 *
 * Key invariants:
 * - [InstallmentStatus.PAID] is terminal with respect to time progression (never reverts on date ticks).
 * - [InstallmentStatus.CANCELLED] stays CANCELLED regardless of due date.
 * - [InstallmentStatus.PARTIALLY_PAID] retains PARTIALLY_PAID status even when past due;
 *   its remaining unpaid balance contributes directly to [PortfolioCollectionMetrics.totalOverdueBalanceHalalas].
 * - Uncollected scheduled installments NEVER count as collected revenue.
 */
object InstallmentStatusAutoUpdater {

    fun resolveInitialStatus(dueDate: RiyadhDate, today: RiyadhDate): InstallmentStatus {
        return when {
            dueDate < today -> InstallmentStatus.OVERDUE
            dueDate == today -> InstallmentStatus.DUE
            else -> InstallmentStatus.SCHEDULED
        }
    }

    fun resolveStatus(
        installment: ScheduledInstallmentRecord,
        today: RiyadhDate
    ): InstallmentStatus {
        if (installment.status == InstallmentStatus.CANCELLED) {
            return InstallmentStatus.CANCELLED
        }
        if (installment.expectedHalalas > 0L && installment.collectedHalalas >= installment.expectedHalalas) {
            return InstallmentStatus.PAID
        }
        if (installment.status == InstallmentStatus.PAID && installment.collectedHalalas == 0L && installment.expectedHalalas == 0L) {
            return InstallmentStatus.PAID
        }
        if (installment.collectedHalalas > 0L && installment.collectedHalalas < installment.expectedHalalas) {
            return InstallmentStatus.PARTIALLY_PAID
        }
        return resolveInitialStatus(installment.dueDate, today)
    }

    fun refreshStatuses(
        installments: List<ScheduledInstallmentRecord>,
        today: RiyadhDate = RiyadhDate.today()
    ): List<ScheduledInstallmentRecord> {
        return installments.map { item ->
            val resolved = resolveStatus(item, today)
            if (resolved == item.status) item else item.copy(status = resolved)
        }
    }

    fun computePortfolioMetrics(
        installments: List<ScheduledInstallmentRecord>,
        today: RiyadhDate = RiyadhDate.today()
    ): PortfolioCollectionMetrics {
        return computePortfolioMetrics(installments, emptyList(), today)
    }

    fun computePortfolioMetrics(
        installments: List<ScheduledInstallmentRecord>,
        transactions: List<CollectionTransactionRecord>,
        today: RiyadhDate = RiyadhDate.today()
    ): PortfolioCollectionMetrics {
        val hasExplicitTransactions = transactions.isNotEmpty()
        val allocatedByKey: Map<String, Long> = if (hasExplicitTransactions) {
            transactions
                .filter { it.allocationStatus == CollectionAllocationStatus.ALLOCATED && !it.installmentKey.isNullOrBlank() }
                .groupBy { it.installmentKey!! }
                .mapValues { (_, list) -> list.sumOf { it.amountHalalas } }
        } else {
            emptyMap()
        }

        val normalizedInstallments = installments.map { item ->
            val effectiveCollected = if (hasExplicitTransactions) {
                allocatedByKey[item.installmentKey] ?: 0L
            } else {
                item.collectedHalalas
            }
            val withCollected = if (effectiveCollected == item.collectedHalalas) item else item.copy(collectedHalalas = effectiveCollected)
            val resolved = resolveStatus(withCollected, today)
            if (resolved == withCollected.status) withCollected else withCollected.copy(status = resolved)
        }

        val installmentByKey = normalizedInstallments.associateBy { it.installmentKey }

        var expectedConfirmed = 0L
        var confirmedLegacyExpected = 0L
        var confirmedBackfilledExpected = 0L
        var remainingConfirmed = 0L
        var scheduledFutureConfirmed = 0L
        var dueTodayConfirmed = 0L
        var overdueBalanceConfirmed = 0L
        var partialRemainingConfirmed = 0L
        var cancelledExpected = 0L
        var pendingReviewExpected = 0L

        var paidCount = 0
        var partialCount = 0
        var dueCount = 0
        var overdueCount = 0
        var scheduledCount = 0
        var cancelledCount = 0
        var pendingReviewCount = 0

        for (item in normalizedInstallments) {
            if (item.status == InstallmentStatus.CANCELLED) {
                cancelledExpected += item.expectedHalalas
                cancelledCount++
                continue
            }
            if (item.approvalState == InstallmentApprovalState.PENDING_REVIEW) {
                pendingReviewExpected += item.expectedHalalas
                pendingReviewCount++
                continue
            }

            // Strictly CONFIRMED & !CANCELLED only below
            expectedConfirmed += item.expectedHalalas
            if (item.originType == InstallmentOriginType.MIGRATION_BACKFILL) {
                confirmedBackfilledExpected += item.expectedHalalas
            } else {
                confirmedLegacyExpected += item.expectedHalalas
            }

            // Per-installment remaining (never deducts overpayments on other installments or unallocated cash)
            val rem = MoneyHalala.calculateRemainingHalalas(item.expectedHalalas, item.collectedHalalas)
            when (item.status) {
                InstallmentStatus.PAID -> {
                    paidCount++
                }
                InstallmentStatus.PARTIALLY_PAID -> {
                    remainingConfirmed += rem
                    partialRemainingConfirmed += rem
                    if (item.dueDate < today) {
                        overdueBalanceConfirmed += rem
                    } else if (item.dueDate == today) {
                        dueTodayConfirmed += rem
                        if (rem > 0L) dueCount++
                    } else {
                        scheduledFutureConfirmed += rem
                    }
                    partialCount++
                }
                InstallmentStatus.OVERDUE -> {
                    remainingConfirmed += rem
                    overdueBalanceConfirmed += rem
                    overdueCount++
                }
                InstallmentStatus.DUE -> {
                    remainingConfirmed += rem
                    dueTodayConfirmed += rem
                    dueCount++
                }
                InstallmentStatus.SCHEDULED -> {
                    remainingConfirmed += rem
                    scheduledFutureConfirmed += rem
                    scheduledCount++
                }
                InstallmentStatus.CANCELLED -> Unit
            }
        }

        val totalCollected: Long
        val allocatedConfirmedCollected: Long
        val allocatedReviewOrCancelledCollected: Long
        val unallocatedCollected: Long

        if (hasExplicitTransactions) {
            var allocConf = 0L
            var allocOther = 0L
            var unalloc = 0L
            for (tx in transactions) {
                if (tx.allocationStatus == CollectionAllocationStatus.REVERSED || tx.amountHalalas <= 0L) continue
                if (tx.allocationStatus == CollectionAllocationStatus.ALLOCATED && !tx.installmentKey.isNullOrBlank()) {
                    val linked = installmentByKey[tx.installmentKey]
                    if (linked != null && linked.isConfirmedActive) {
                        allocConf += tx.amountHalalas
                    } else {
                        allocOther += tx.amountHalalas
                    }
                } else {
                    unalloc += tx.amountHalalas
                }
            }
            allocatedConfirmedCollected = allocConf
            allocatedReviewOrCancelledCollected = allocOther
            unallocatedCollected = unalloc
            totalCollected = allocConf + allocOther + unalloc
        } else {
            allocatedConfirmedCollected = normalizedInstallments
                .filter { it.isConfirmedActive }
                .sumOf { it.collectedHalalas }
            allocatedReviewOrCancelledCollected = normalizedInstallments
                .filter { !it.isConfirmedActive }
                .sumOf { it.collectedHalalas }
            unallocatedCollected = 0L
            totalCollected = allocatedConfirmedCollected + allocatedReviewOrCancelledCollected
        }

        return PortfolioCollectionMetrics(
            totalExpectedActiveHalalas = expectedConfirmed,
            totalCollectedHalalas = totalCollected,
            totalRemainingActiveHalalas = remainingConfirmed,
            totalScheduledFutureHalalas = scheduledFutureConfirmed,
            totalDueTodayHalalas = dueTodayConfirmed,
            totalOverdueBalanceHalalas = overdueBalanceConfirmed,
            totalPartiallyPaidRemainingHalalas = partialRemainingConfirmed,
            totalCancelledHalalas = cancelledExpected,
            paidCount = paidCount,
            partiallyPaidCount = partialCount,
            dueTodayCount = dueCount,
            overdueCount = overdueCount,
            scheduledCount = scheduledCount,
            cancelledCount = cancelledCount,
            confirmedLegacyExpectedHalalas = confirmedLegacyExpected,
            confirmedBackfilledExpectedHalalas = confirmedBackfilledExpected,
            allocatedConfirmedCollectedHalalas = allocatedConfirmedCollected,
            allocatedReviewOrCancelledCollectedHalalas = allocatedReviewOrCancelledCollected,
            unallocatedCollectedHalalas = unallocatedCollected,
            pendingReviewExpectedHalalas = pendingReviewExpected,
            pendingReviewCount = pendingReviewCount
        )
    }

    /**
     * Computes Today's Due rent obligations evaluated in the device's active local timezone ([TimeZone.getDefault()]).
     *
     * Rules enforced:
     * - Reuses [resolveStatus] + [MoneyHalala.calculateRemainingHalalas] so only remaining unpaid balances are counted.
     * - Excludes [InstallmentStatus.PAID], [InstallmentStatus.CANCELLED], [InstallmentStatus.OVERDUE] (< today),
     *   [InstallmentStatus.SCHEDULED] (> today), and PENDING_REVIEW installments.
     * - Excludes brokerage fees, security deposits, cancellation fees, and other fees via [PaymentCategory.RENT] check
     *   and [PaymentBondClassifier].
     * - Prevents double-counting across scheduled installments and their linked [PaymentEntity] / remainder DEBT records.
     */
    fun computeTodaysDueSummary(
        scheduledInstallments: List<ScheduledInstallmentEntity>,
        collectionTransactions: List<PaymentCollectionTransactionEntity>,
        payments: List<PaymentEntity>,
        tenants: List<TenantEntity>,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        sequenceResolution: PaymentSequenceResolution? = null,
        nowMillis: Long = System.currentTimeMillis(),
        balanceResolution: BalanceResolutionResult? = null,
        legalActions: List<com.example.data.local.LegalActionEntity> = emptyList()
    ): TodaysDueSummary {
        val today = RiyadhDate.fromEpochMillis(nowMillis)
        val distinctInstallments = scheduledInstallments.distinctBy {
            it.installmentKey.ifBlank { "id:${it.id}" }
        }
        val distinctPayments = payments.distinctBy { it.id }
        val distinctTransactions = collectionTransactions.distinctBy {
            it.transactionKey.ifBlank { "id:${it.id}" }
        }
        val resolvedBalances = balanceResolution ?: PaymentClaimBalanceResolver.resolve(
            installments = distinctInstallments,
            payments = distinctPayments,
            transactions = distinctTransactions,
            legalActions = legalActions
        )

        val tenantsById = tenants.associateBy { it.id }
        val propertiesById = properties.associateBy { it.id }
        val unitsById = units.associateBy { it.id }
        val installmentsById = distinctInstallments.associateBy { it.id }
        val paymentsById = distinctPayments.associateBy { it.id }

        val unpaidPaymentsByInstId = HashMap<Long, MutableList<PaymentEntity>>()
        val unpaidPaymentById = HashMap<Long, PaymentEntity>()
        for (p in distinctPayments) {
            if (p.isUnpaidOpen) {
                p.installmentId?.let { instId ->
                    unpaidPaymentsByInstId.getOrPut(instId) { ArrayList(2) }.add(p)
                }
                unpaidPaymentById[p.id] = p
            }
        }

        val coveredInstallmentIds = HashSet<Long>()
        val coveredPaymentIds = HashSet<Long>()
        val resultItems = ArrayList<TodaysDueItem>()

        for (inst in distinctInstallments) {
            if (inst.id > 0L) coveredInstallmentIds += inst.id
            inst.legacyPaymentId?.let { coveredPaymentIds += it }

            val ib = if (inst.id > 0L) {
                resolvedBalances.installmentBalanceFor(inst.id)
            } else {
                resolvedBalances.installmentBalances.firstOrNull {
                    it.installment.installmentKey.isNotBlank() &&
                        it.installment.installmentKey == inst.installmentKey
                }
            }
            ib?.canonicalClaim?.payment?.id?.takeIf { it > 0L }?.let { coveredPaymentIds += it }
            ib?.conflictDisplayOnlyClaims?.forEach { c ->
                c.payment.id.takeIf { it > 0L }?.let { coveredPaymentIds += it }
            }
            ib?.linkedPaidPayments?.forEach { lp ->
                lp.id.takeIf { it > 0L }?.let { coveredPaymentIds += it }
            }

            val byInst = unpaidPaymentsByInstId[inst.id]
            val byLegacy = inst.legacyPaymentId?.let { unpaidPaymentById[it] }
            val linkedUnpaidPayments = when {
                byInst.isNullOrEmpty() && byLegacy == null -> emptyList()
                byInst.isNullOrEmpty() -> listOf(byLegacy!!)
                byLegacy == null || byInst.any { it.id == byLegacy.id } -> byInst
                else -> byInst + byLegacy
            }
            linkedUnpaidPayments.forEach { coveredPaymentIds += it.id }

            if (inst.status == InstallmentStatus.CANCELLED.name || ib?.isCancelled == true) continue
            if (inst.approvalState == InstallmentApprovalState.PENDING_REVIEW.name || ib?.isPendingReview == true) continue
            if (inst.category != PaymentCategory.RENT.name) continue

            val legacyPay = inst.legacyPaymentId?.let { paymentsById[it] }
            if (legacyPay != null && legacyPay.categoryEnum != PaymentCategory.DEBT) {
                val classification = PaymentBondClassifier.classifyPayment(legacyPay, installmentsById)
                if (!classification.isContractInstallment) continue
            }

            val domain = inst.toDomain()
            val effectiveCollected = ib?.effectiveCollectedHalalas ?: domain.collectedHalalas
            val effectiveDomain = if (effectiveCollected == domain.collectedHalalas) {
                domain
            } else {
                domain.copy(collectedHalalas = effectiveCollected)
            }
            val resolvedStatus = resolveStatus(effectiveDomain, today)
            if (resolvedStatus != InstallmentStatus.DUE && resolvedStatus != InstallmentStatus.PARTIALLY_PAID) {
                continue
            }
            if (effectiveDomain.dueDate != today) continue

            val remainingHalalas = ib?.remainingHalalas ?: MoneyHalala.calculateRemainingHalalas(
                effectiveDomain.expectedHalalas,
                effectiveDomain.collectedHalalas
            )
            if (remainingHalalas <= 0L) continue

            val tenant = inst.tenantId?.let { tenantsById[it] }
            val unitId = inst.unitId ?: tenant?.unitId
            val unit = unitId?.let { unitsById[it] }
            val propertyId = inst.propertyId ?: unit?.propertyId ?: tenant?.propertyId
            val property = propertyId?.let { propertiesById[it] }

            val tenantName = tenant?.fullName?.takeIf { it.isNotBlank() }
                ?: inst.tenantNameSnapshot.trim()
            val propertyName = property?.name?.takeIf { it.isNotBlank() }
                ?: inst.propertyNameSnapshot.trim()
            val unitNumber = unit?.unitNumber?.takeIf { it.isNotBlank() }
                ?: inst.unitNumberSnapshot.trim()

            val seqInfo = if (inst.id > 0L) sequenceResolution?.sequenceForInstallment(inst.id) else null
            val periodIdx = inst.periodIndex.takeIf { it > 0 } ?: seqInfo?.index ?: 0
            val totalForSchedule = seqInfo?.total?.takeIf { it > 0 && it >= periodIdx } ?: 0
            val canonicalLinkedPayment = ib?.canonicalClaim?.payment?.takeIf { it.isUnpaidOpen }
            val instCode = seqInfo?.installmentCode().orEmpty().ifBlank {
                canonicalLinkedPayment?.installmentCode.orEmpty().ifBlank {
                    linkedUnpaidPayments.firstOrNull()?.installmentCode.orEmpty()
                }
            }

            val remainingMajor = MoneyHalala.toDisplayDouble(remainingHalalas)
            val matchedUnpaidPayment = canonicalLinkedPayment ?: linkedUnpaidPayments
                .sortedWith(
                    compareByDescending<PaymentEntity> { it.categoryEnum == PaymentCategory.DEBT }
                        .thenByDescending { it.id == inst.legacyPaymentId }
                        .thenBy { it.id }
                )
                .firstOrNull()

            // Also claim any unlinked remainder/rent duplicate created for the exact same installment date & amount
            if (matchedUnpaidPayment == null && inst.tenantId != null) {
                distinctPayments.firstOrNull { p ->
                    p.id !in coveredPaymentIds &&
                        p.isUnpaidOpen &&
                        p.tenantId == inst.tenantId &&
                        RiyadhDate.fromEpochMillis(p.dueDateMillis) == today &&
                        (p.scheduleId == inst.scheduleId || p.scheduleId == null) &&
                        MoneyHalala.toHalalas(p.amount.coerceAtLeast(0.0)) == remainingHalalas &&
                        PaymentBondClassifier.classifyPayment(p, installmentsById).isContractInstallment
                }?.let { coveredPaymentIds += it.id }
            }

            val actionPayment = matchedUnpaidPayment ?: PaymentEntity(
                id = 0L,
                receiptNumber = "",
                tenantId = inst.tenantId,
                tenantNameSnapshot = tenantName,
                propertyId = propertyId,
                propertyNameSnapshot = propertyName,
                unitId = unitId,
                unitNumberSnapshot = unitNumber,
                category = PaymentCategory.RENT.name,
                amount = remainingMajor,
                dueDateMillis = inst.dueDateMillis,
                paidDateMillis = null,
                status = PaymentStatus.PENDING.name,
                scheduleId = inst.scheduleId,
                installmentId = inst.id.takeIf { it > 0L },
                installmentCode = instCode
            )

            resultItems += TodaysDueItem(
                uniqueKey = inst.installmentKey.ifBlank { "inst_${inst.id}" },
                installmentId = inst.id.takeIf { it > 0L },
                legacyPaymentId = inst.legacyPaymentId,
                tenantId = inst.tenantId,
                tenantName = tenantName,
                propertyName = propertyName,
                unitNumber = unitNumber,
                periodIndex = periodIdx,
                totalInstallmentsCount = totalForSchedule,
                installmentCode = instCode,
                expectedHalalas = effectiveDomain.expectedHalalas,
                collectedHalalas = effectiveDomain.collectedHalalas,
                remainingHalalas = remainingHalalas,
                status = resolvedStatus,
                dueDateMillis = inst.dueDateMillis,
                actionPayment = actionPayment
            )
        }

        // Handle unbacked due-today rent payments via PaymentClaimBalanceResolver so carryover/partial receipts reflect accurately
        for (payment in distinctPayments) {
            if (payment.id in coveredPaymentIds) continue
            if (payment.installmentId != null && payment.installmentId in coveredInstallmentIds) continue
            if (!resolvedBalances.isCollectibleOpenClaim(payment)) continue
            if (payment.statusEnum == PaymentStatus.OVERDUE) continue

            val payDueDate = RiyadhDate.fromEpochMillis(payment.dueDateMillis)
            if (payDueDate != today) continue

            val cb = resolvedBalances.claimBalanceForPayment(payment)
            val remainingHalalas = cb?.effectiveRemainingHalalas
                ?: MoneyHalala.toHalalas(payment.amount.coerceAtLeast(0.0))
            if (remainingHalalas <= 0L) continue

            val classification = PaymentBondClassifier.classifyPayment(payment, installmentsById)
            val paidPartialSibling = if (!classification.isContractInstallment &&
                payment.categoryEnum == PaymentCategory.DEBT &&
                PaymentBondClassifier.detectUnambiguousFeeCategoryFromNotes(payment.notes) == null &&
                payment.tenantId != null
            ) {
                distinctPayments.firstOrNull { paid ->
                    paid.id != payment.id &&
                        paid.statusEnum == PaymentStatus.PAID &&
                        paid.tenantId == payment.tenantId &&
                        paid.categoryEnum == PaymentCategory.RENT &&
                        RiyadhDate.fromEpochMillis(paid.dueDateMillis) == today &&
                        payment.notes.contains(paid.receiptNumber, ignoreCase = true)
                }
            } else {
                null
            }

            if (!classification.isContractInstallment && paidPartialSibling == null) continue

            coveredPaymentIds += payment.id

            val resolvedCollectedFromLedger = cb?.effectiveCollectedHalalas ?: 0L
            val collectedHalalas = if (resolvedCollectedFromLedger > 0L) {
                resolvedCollectedFromLedger
            } else {
                paidPartialSibling?.let {
                    MoneyHalala.toHalalas(it.amount.coerceAtLeast(0.0))
                } ?: 0L
            }
            val expectedHalalas = maxOf(
                cb?.effectiveExpectedHalalas ?: 0L,
                remainingHalalas + collectedHalalas
            )
            val itemStatus = if (collectedHalalas > 0L) {
                InstallmentStatus.PARTIALLY_PAID
            } else {
                InstallmentStatus.DUE
            }

            val tenant = payment.tenantId?.let { tenantsById[it] }
            val unitId = payment.unitId ?: tenant?.unitId
            val unit = unitId?.let { unitsById[it] }
            val propertyId = payment.propertyId ?: unit?.propertyId ?: tenant?.propertyId
            val property = propertyId?.let { propertiesById[it] }

            val tenantName = tenant?.fullName?.takeIf { it.isNotBlank() }
                ?: payment.tenantNameSnapshot.trim()
            val propertyName = property?.name?.takeIf { it.isNotBlank() }
                ?: payment.propertyNameSnapshot.trim()
            val unitNumber = unit?.unitNumber?.takeIf { it.isNotBlank() }
                ?: payment.unitNumberSnapshot.trim()
            val seqInfo = sequenceResolution?.sequenceForPayment(payment.id)

            resultItems += TodaysDueItem(
                uniqueKey = "pay_${payment.id}",
                installmentId = payment.installmentId,
                legacyPaymentId = payment.id,
                tenantId = payment.tenantId,
                tenantName = tenantName,
                propertyName = propertyName,
                unitNumber = unitNumber,
                periodIndex = seqInfo?.index ?: 0,
                totalInstallmentsCount = seqInfo?.total ?: 0,
                installmentCode = payment.installmentCode.ifBlank { seqInfo?.installmentCode().orEmpty() },
                expectedHalalas = expectedHalalas,
                collectedHalalas = collectedHalalas,
                remainingHalalas = remainingHalalas,
                status = itemStatus,
                dueDateMillis = payment.dueDateMillis,
                actionPayment = payment
            )
        }

        val sortedItems = resultItems.sortedWith(
            compareBy<TodaysDueItem>(
                { it.tenantName },
                { it.periodIndex },
                { it.dueDateMillis },
                { it.uniqueKey }
            )
        )
        val totalDueHalalas = sortedItems.sumOf { it.remainingHalalas }
        val dueTenantsCount = sortedItems.map { it.tenantDistinctKey }.distinct().size

        return TodaysDueSummary(
            localDate = today,
            items = sortedItems,
            totalDueHalalas = totalDueHalalas,
            duePaymentsCount = sortedItems.size,
            dueTenantsCount = dueTenantsCount
        )
    }
}

