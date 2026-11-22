package com.example.domain.payments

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
}
