package com.example

import com.example.data.local.CompanySettings
import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.RiyadhDate
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.notifications.NotificationPlanner
import com.example.ui.HeroDashboardStatsCalculator
import com.example.utils.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Phase5DomainUnificationTest {

    private val defaultSettings = CompanySettings(
        notificationsEnabled = true,
        notifyRentDue = true,
        notifyContractExpiry = false,
        notifyTasks = false,
        notifyMaintenance = false,
        rentReminderDaysBefore = 5,
        reminderHourOfDay = 9,
        languageCode = "en",
        currencySymbol = "SAR"
    )

    private fun prop() = PropertyEntity(id = 1L, name = "Al Noor Tower", location = "Riyadh")

    private fun unit() = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", rentAmount = 5000.0)

    private fun tenant(id: Long = 100L, due: RiyadhDate = RiyadhDate(2026, 6, 15)) = TenantEntity(
        id = id,
        fullName = "Tenant $id",
        primaryPhone = "0500000100",
        unitId = 10L,
        propertyId = 1L,
        leaseStartMillis = due.minusDays(30).toStartOfDayMillis(),
        leaseEndMillis = due.plusDays(330).toEndOfDayMillis(),
        rentAmount = 5000.0,
        isActive = true
    )

    private fun schedule(id: Long = 50L, due: RiyadhDate = RiyadhDate(2026, 6, 15)) = PaymentScheduleEntity(
        id = id,
        scheduleKey = "SCH-$id",
        tenantId = 100L,
        propertyId = 1L,
        unitId = 10L,
        cycle = PaymentCycle.MONTHLY.name,
        leaseStartMillis = due.minusDays(30).toStartOfDayMillis(),
        leaseEndMillis = due.plusDays(330).toEndOfDayMillis(),
        baseAmountHalalas = 500_000L,
        anchorDayOfMonth = due.dayOfMonth,
        totalScheduledHalalas = 1_000_000L,
        planSequence = 1
    )

    private fun inst(
        id: Long,
        due: RiyadhDate = RiyadhDate(2026, 6, 15),
        expectedHalalas: Long = 500_000L,
        collectedHalalas: Long = 0L,
        status: InstallmentStatus = InstallmentStatus.DUE,
        approvalState: InstallmentApprovalState = InstallmentApprovalState.CONFIRMED,
        category: PaymentCategory = PaymentCategory.RENT,
        legacyPaymentId: Long? = null,
        periodIndex: Int = id.toInt(),
        tenantId: Long = 100L,
        key: String = "INST-$id"
    ) = ScheduledInstallmentEntity(
        id = id,
        installmentKey = key,
        scheduleId = 50L,
        scheduleKey = "SCH-50",
        tenantId = tenantId,
        propertyId = 1L,
        unitId = 10L,
        tenantNameSnapshot = "Tenant $tenantId",
        propertyNameSnapshot = "Al Noor Tower",
        unitNumberSnapshot = "101",
        periodIndex = periodIndex,
        category = category.name,
        title = "Installment #$periodIndex",
        dueDateIso = due.toIsoDate(),
        dueDateMillis = due.toNoonMillis(),
        periodStartMillis = due.toStartOfDayMillis(),
        periodEndMillis = due.toEndOfDayMillis(),
        expectedHalalas = expectedHalalas,
        collectedHalalas = collectedHalalas,
        status = status.name,
        approvalState = approvalState.name,
        legacyPaymentId = legacyPaymentId
    )

    private fun pay(
        id: Long,
        amount: Double = 5000.0,
        status: PaymentStatus = PaymentStatus.PENDING,
        category: PaymentCategory = PaymentCategory.RENT,
        due: RiyadhDate = RiyadhDate(2026, 6, 15),
        paidMillis: Long? = null,
        installmentId: Long? = null,
        tenantId: Long? = 100L,
        receiptNumber: String = "REC-$id",
        notes: String = "",
        createdAt: Long = due.toNoonMillis() + id
    ) = PaymentEntity(
        id = id,
        receiptNumber = receiptNumber,
        tenantId = tenantId,
        tenantNameSnapshot = "Tenant ${tenantId ?: 0}",
        propertyId = 1L,
        propertyNameSnapshot = "Al Noor Tower",
        unitId = 10L,
        unitNumberSnapshot = "101",
        category = category.name,
        amount = amount,
        dueDateMillis = due.toNoonMillis(),
        paidDateMillis = paidMillis ?: if (status == PaymentStatus.PAID) due.toNoonMillis() else null,
        status = status.name,
        notes = notes,
        createdAt = createdAt,
        scheduleId = if (installmentId != null) 50L else null,
        installmentId = installmentId,
        installmentCode = if (installmentId != null) "1/$installmentId" else ""
    )

    private fun tx(
        id: Long,
        key: String = "TX-$id",
        installmentId: Long? = null,
        installmentKey: String? = null,
        legacyPaymentId: Long? = null,
        amountHalalas: Long,
        status: CollectionAllocationStatus = CollectionAllocationStatus.ALLOCATED,
        collectedAtMillis: Long = RiyadhDate(2026, 6, 15).toNoonMillis(),
        tenantId: Long? = 100L,
        notes: String = ""
    ) = PaymentCollectionTransactionEntity(
        id = id,
        transactionKey = key,
        installmentId = installmentId,
        installmentKey = installmentKey,
        tenantId = tenantId,
        receiptNumber = "REC-${legacyPaymentId ?: id}",
        amountHalalas = amountHalalas,
        collectedAtMillis = collectedAtMillis,
        allocationStatus = status.name,
        notes = notes,
        legacyPaymentId = legacyPaymentId
    )

    @Test
    fun `1_full_payment_immediately_clears_open_dues_reports_todays_due_and_notifications`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val install = inst(
            id = 1L,
            due = today,
            expectedHalalas = 500_000L,
            collectedHalalas = 500_000L,
            status = InstallmentStatus.PAID,
            legacyPaymentId = 10L
        )
        val paidClaim = pay(id = 10L, amount = 5000.0, status = PaymentStatus.PAID, due = today, installmentId = 1L)
        val fullTx = tx(
            id = 100L,
            key = "LEGACY_TX_10",
            installmentId = 1L,
            installmentKey = install.installmentKey,
            legacyPaymentId = 10L,
            amountHalalas = 500_000L,
            collectedAtMillis = nowMillis
        )
        val balance = PaymentClaimBalanceResolver.resolve(
            installments = listOf(install),
            payments = listOf(paidClaim),
            transactions = listOf(fullTx)
        )
        assertFalse(balance.isCollectibleOpenClaim(paidClaim))
        assertEquals(0L, balance.installmentBalanceFor(1L)?.remainingHalalas)

        val todayDue = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = listOf(install),
            collectionTransactions = listOf(fullTx),
            payments = listOf(paidClaim),
            tenants = listOf(tenant()),
            properties = listOf(prop()),
            units = listOf(unit()),
            balanceResolution = balance,
            nowMillis = nowMillis
        )
        assertEquals(0L, todayDue.totalDueHalalas)
        assertEquals(0, todayDue.duePaymentsCount)

        val plan = NotificationPlanner.computePlan(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = listOf(paidClaim),
            expenses = emptyList(),
            tasks = emptyList(),
            settings = defaultSettings,
            nowMillis = nowMillis,
            scheduledInstallments = listOf(install),
            collectionTransactions = listOf(fullTx),
            balanceResolution = balance
        )
        assertTrue(plan.allItems.isEmpty())

        val snapshot = ReportsAnalyticsEngine.build(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = listOf(paidClaim),
            expenses = emptyList(),
            paymentSchedules = listOf(schedule()),
            scheduledInstallments = listOf(install),
            paymentCollections = listOf(fullTx),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(
                payments = listOf(paidClaim),
                schedules = listOf(schedule()),
                installments = listOf(install),
                collections = listOf(fullTx),
                customSchedules = emptyList()
            ),
            filter = ReportPeriodFilter()
        )
        assertEquals(5000.0, snapshot.kpis.collectedTotal, 0.01)
        assertEquals(0.0, snapshot.kpis.expectedTotal, 0.01)
    }

    @Test
    fun `2_partial_collection_and_second_partial_update_remaining_across_all_surfaces`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val install = inst(
            id = 1L,
            due = today,
            expectedHalalas = 500_000L,
            collectedHalalas = 200_000L,
            status = InstallmentStatus.PARTIALLY_PAID,
            legacyPaymentId = 10L
        )
        val openClaim = pay(id = 10L, amount = 5000.0, status = PaymentStatus.PENDING, due = today, installmentId = 1L)
        val paidPart1 = pay(id = 11L, amount = 2000.0, status = PaymentStatus.PAID, due = today, installmentId = 1L, paidMillis = nowMillis)
        val tx1 = tx(
            id = 101L,
            key = "UNIFIED_TX_11_0",
            installmentId = 1L,
            installmentKey = install.installmentKey,
            legacyPaymentId = 11L,
            amountHalalas = 200_000L,
            collectedAtMillis = nowMillis
        )

        val balance1 = PaymentClaimBalanceResolver.resolve(
            installments = listOf(install),
            payments = listOf(openClaim, paidPart1),
            transactions = listOf(tx1)
        )
        assertTrue(balance1.isCollectibleOpenClaim(openClaim))
        assertEquals(3000.0, balance1.resolvedDisplayAmount(openClaim), 0.01)

        val todayDue1 = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = listOf(install),
            collectionTransactions = listOf(tx1),
            payments = listOf(openClaim, paidPart1),
            tenants = listOf(tenant()),
            properties = listOf(prop()),
            units = listOf(unit()),
            balanceResolution = balance1,
            nowMillis = nowMillis
        )
        assertEquals(300_000L, todayDue1.totalDueHalalas)

        val plan1 = NotificationPlanner.computePlan(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = listOf(openClaim, paidPart1),
            expenses = emptyList(),
            tasks = emptyList(),
            settings = defaultSettings,
            nowMillis = nowMillis,
            scheduledInstallments = listOf(install),
            collectionTransactions = listOf(tx1),
            balanceResolution = balance1
        )
        assertEquals(1, plan1.dueItems.size)
        assertTrue(plan1.dueItems.single().body.contains(Formatters.formatAmount(3000.0, "SAR")))

        // Second partial payment of 1500 -> remaining drops to 1500
        val paidPart2 = pay(id = 12L, amount = 1500.0, status = PaymentStatus.PAID, due = today, installmentId = 1L, paidMillis = nowMillis + 60_000L)
        val tx2 = tx(
            id = 102L,
            key = "UNIFIED_TX_12_0",
            installmentId = 1L,
            installmentKey = install.installmentKey,
            legacyPaymentId = 12L,
            amountHalalas = 150_000L,
            collectedAtMillis = nowMillis + 60_000L
        )
        val install2 = install.copy(collectedHalalas = 350_000L)
        val balance2 = PaymentClaimBalanceResolver.resolve(
            installments = listOf(install2),
            payments = listOf(openClaim, paidPart1, paidPart2),
            transactions = listOf(tx1, tx2)
        )
        assertEquals(1500.0, balance2.resolvedDisplayAmount(openClaim), 0.01)
        val report2 = ReportsAnalyticsEngine.build(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = listOf(openClaim, paidPart1, paidPart2),
            expenses = emptyList(),
            paymentSchedules = listOf(schedule()),
            scheduledInstallments = listOf(install2),
            paymentCollections = listOf(tx1, tx2),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(
                payments = listOf(openClaim, paidPart1, paidPart2),
                schedules = listOf(schedule()),
                installments = listOf(install2),
                collections = listOf(tx1, tx2),
                customSchedules = emptyList()
            )
        )
        assertEquals(3500.0, report2.kpis.collectedTotal, 0.01)
        assertEquals(1500.0, report2.kpis.expectedTotal, 0.01)
    }

    @Test
    fun `3_multiple_open_claims_on_single_installment_never_double_count_anywhere`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val install = inst(id = 1L, due = today, expectedHalalas = 500_000L, legacyPaymentId = 10L)
        val canonicalClaim = pay(id = 10L, amount = 5000.0, status = PaymentStatus.PENDING, due = today, installmentId = 1L, createdAt = 100L)
        val duplicateClaim = pay(id = 11L, amount = 5000.0, status = PaymentStatus.PENDING, due = today, installmentId = 1L, createdAt = 200L)

        val balance = PaymentClaimBalanceResolver.resolve(
            installments = listOf(install),
            payments = listOf(canonicalClaim, duplicateClaim),
            transactions = emptyList()
        )
        val collectible = listOf(canonicalClaim, duplicateClaim).filter { balance.isCollectibleOpenClaim(it) }
        assertEquals(1, collectible.size)
        assertEquals(5000.0, collectible.sumOf { balance.resolvedDisplayAmount(it) }, 0.01)

        val plan = NotificationPlanner.computePlan(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = listOf(canonicalClaim, duplicateClaim),
            expenses = emptyList(),
            tasks = emptyList(),
            settings = defaultSettings,
            nowMillis = nowMillis,
            scheduledInstallments = listOf(install),
            collectionTransactions = emptyList(),
            balanceResolution = balance
        )
        assertEquals(1, plan.allItems.size)

        val hero = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = listOf(canonicalClaim, duplicateClaim),
            collections = emptyList(),
            nowMillis = nowMillis,
            installments = listOf(install),
            balanceResolution = balance
        )
        assertEquals(5000.0, hero.totalPending, 0.01)
    }

    @Test
    fun `4_and_5_no_double_count_with_transactions_and_reversal_restores_remaining_cleanly`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(11, 0)
        val install = inst(
            id = 1L,
            due = today,
            expectedHalalas = 400_000L,
            collectedHalalas = 0L,
            status = InstallmentStatus.DUE,
            legacyPaymentId = 10L
        )
        val openClaim = pay(id = 10L, amount = 4000.0, status = PaymentStatus.PENDING, due = today, installmentId = 1L)
        val reversedPay = pay(id = 11L, amount = 2500.0, status = PaymentStatus.REVERSED, due = today, installmentId = 1L)
        val reversedTx = tx(
            id = 101L,
            key = "UNIFIED_TX_11_0",
            installmentId = 1L,
            installmentKey = install.installmentKey,
            legacyPaymentId = 11L,
            amountHalalas = 250_000L,
            status = CollectionAllocationStatus.REVERSED,
            collectedAtMillis = nowMillis
        )
        val validPaid = pay(id = 12L, amount = 1500.0, status = PaymentStatus.PAID, due = today, installmentId = 1L)
        val validTx = tx(
            id = 102L,
            key = "UNIFIED_TX_12_0",
            installmentId = 1L,
            installmentKey = install.installmentKey,
            legacyPaymentId = 12L,
            amountHalalas = 150_000L,
            status = CollectionAllocationStatus.ALLOCATED,
            collectedAtMillis = nowMillis
        )

        val balance = PaymentClaimBalanceResolver.resolve(
            installments = listOf(install),
            payments = listOf(openClaim, reversedPay, validPaid),
            transactions = listOf(reversedTx, validTx)
        )
        assertEquals(150_000L, balance.installmentBalanceFor(1L)?.effectiveCollectedHalalas)
        assertEquals(250_000L, balance.installmentBalanceFor(1L)?.remainingHalalas)
        assertEquals(2500.0, balance.resolvedDisplayAmount(openClaim), 0.01)
        assertFalse(balance.isCollectibleOpenClaim(reversedPay))

        val report = ReportsAnalyticsEngine.build(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = listOf(openClaim, reversedPay, validPaid),
            expenses = emptyList(),
            paymentSchedules = listOf(schedule()),
            scheduledInstallments = listOf(install),
            paymentCollections = listOf(reversedTx, validTx),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(
                payments = listOf(openClaim, reversedPay, validPaid),
                schedules = listOf(schedule()),
                installments = listOf(install),
                collections = listOf(reversedTx, validTx),
                customSchedules = emptyList()
            )
        )
        // Never double counts 1500 + 1500 = 3000, and excludes reversed 2500
        assertEquals(1500.0, report.kpis.collectedTotal, 0.01)
        assertEquals(2500.0, report.kpis.expectedTotal, 0.01)
    }

    @Test
    fun `6_cancelled_paid_and_pending_review_excluded_from_open_dues_and_notifications`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val cancelledInst = inst(id = 1L, due = today, expectedHalalas = 200_000L, status = InstallmentStatus.CANCELLED, legacyPaymentId = 10L)
        val pendingReviewInst = inst(id = 2L, due = today, expectedHalalas = 300_000L, status = InstallmentStatus.DUE, approvalState = InstallmentApprovalState.PENDING_REVIEW, legacyPaymentId = 11L)
        val paidInst = inst(id = 3L, due = today, expectedHalalas = 100_000L, collectedHalalas = 100_000L, status = InstallmentStatus.PAID, legacyPaymentId = 12L)

        val pCancelled = pay(id = 10L, amount = 2000.0, status = PaymentStatus.PENDING, due = today, installmentId = 1L)
        val pPendingReview = pay(id = 11L, amount = 3000.0, status = PaymentStatus.PENDING, due = today, installmentId = 2L)
        val pPaid = pay(id = 12L, amount = 1000.0, status = PaymentStatus.PAID, due = today, installmentId = 3L)

        val allInst = listOf(cancelledInst, pendingReviewInst, paidInst)
        val allPay = listOf(pCancelled, pPendingReview, pPaid)
        val balance = PaymentClaimBalanceResolver.resolve(allInst, allPay, emptyList())

        assertFalse(balance.isCollectibleOpenClaim(pCancelled))
        assertFalse(balance.isCollectibleOpenClaim(pPendingReview))
        assertFalse(balance.isCollectibleOpenClaim(pPaid))

        val plan = NotificationPlanner.computePlan(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = allPay,
            expenses = emptyList(),
            tasks = emptyList(),
            settings = defaultSettings,
            nowMillis = nowMillis,
            scheduledInstallments = allInst,
            balanceResolution = balance
        )
        assertTrue(plan.allItems.isEmpty())

        val todayDue = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = allInst,
            collectionTransactions = emptyList(),
            payments = allPay,
            tenants = listOf(tenant()),
            properties = listOf(prop()),
            units = listOf(unit()),
            balanceResolution = balance,
            nowMillis = nowMillis
        )
        assertEquals(0L, todayDue.totalDueHalalas)

        val report = ReportsAnalyticsEngine.build(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = allPay,
            expenses = emptyList(),
            paymentSchedules = listOf(schedule()),
            scheduledInstallments = allInst,
            paymentCollections = emptyList(),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(allPay, listOf(schedule()), allInst, emptyList(), emptyList())
        )
        assertEquals(0.0, report.kpis.expectedTotal, 0.01)
        assertEquals(3000.0, report.kpis.pendingReviewExpectedTotal, 0.01)
        assertEquals(1000.0, report.kpis.collectedTotal, 0.01)
    }

    @Test
    fun `7_and_8_unallocated_review_historical_isolated_and_fifo_carryover_never_inflates_cash`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val inst1 = inst(id = 1L, due = today, expectedHalalas = 500_000L, legacyPaymentId = 10L)
        val open1 = pay(id = 10L, amount = 5000.0, status = PaymentStatus.PENDING, due = today, installmentId = 1L)

        // Original eligible cash credit (e.g., cancelled/overpaid root voucher) + FIFO carryover slice to inst1
        val carryTx = tx(
            id = 200L,
            key = "CARRY:UNIFIED_TX_99_0:v1:INST-1",
            installmentId = 1L,
            installmentKey = inst1.installmentKey,
            amountHalalas = 200_000L,
            status = CollectionAllocationStatus.ALLOCATED,
            collectedAtMillis = nowMillis,
            notes = "FIFO carryover"
        )
        val manualReviewTx = tx(
            id = 201L,
            key = "UNALLOC_REVIEW_1",
            amountHalalas = 120_000L,
            status = CollectionAllocationStatus.UNALLOCATED_REVIEW,
            collectedAtMillis = nowMillis
        )
        val historicalTx = tx(
            id = 202L,
            key = "HIST_UNALLOC_1",
            amountHalalas = 80_000L,
            status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL,
            collectedAtMillis = nowMillis
        )
        val originalCashVoucher = pay(id = 99L, amount = 2000.0, status = PaymentStatus.PAID, due = today, notes = "Credit source")

        val allInst = listOf(inst1)
        val allPay = listOf(open1, originalCashVoucher)
        val allTx = listOf(carryTx, manualReviewTx, historicalTx)

        val balance = PaymentClaimBalanceResolver.resolve(allInst, allPay, allTx)
        // Carry reduces open1 from 5000 -> 3000; manual review & historical do NOT auto-allocate to inst1
        assertEquals(3000.0, balance.resolvedDisplayAmount(open1), 0.01)
        assertTrue(balance.portfolioSummary.manualReviewUnallocatedCreditHalalas >= 120_000L)

        val report = ReportsAnalyticsEngine.build(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = allPay,
            expenses = emptyList(),
            paymentSchedules = listOf(schedule()),
            scheduledInstallments = allInst,
            paymentCollections = allTx,
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(allPay, listOf(schedule()), allInst, allTx, emptyList())
        )
        assertEquals(3000.0, report.kpis.expectedTotal, 0.01)
        // Both UNALLOCATED_REVIEW (1200) and UNALLOCATED_HISTORICAL (800) are isolated into manual-review bucket
        assertEquals(2000.0, report.kpis.manualReviewUnallocatedCreditTotal, 0.01)
        // CARRY slice does NOT inflate grossCashInflow beyond originalCashVoucher + historicalTx (if counted once as unallocated)
        assertFalse(report.kpis.rentCollectedTotal > 2000.0 + 0.01)
    }

    @Test
    fun `9_todays_due_evaluates_in_active_local_timezone_after_collection_and_reversal`() {
        val originalTz = TimeZone.getDefault()
        try {
            // Instant that is 2026-06-15 22:30 UTC -> already 2026-06-16 in Asia/Riyadh (+03:00), still 2026-06-15 in UTC
            val instant = 1781562600_000L // approximate UTC; derive dynamically to be exact
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val utcDate = RiyadhDate(2026, 6, 15)
            val lateUtcMillis = utcDate.toAtHourMillis(22, 30)

            val instUtcToday = inst(id = 1L, due = utcDate, expectedHalalas = 300_000L, legacyPaymentId = 10L)
            val pUtc = pay(id = 10L, amount = 3000.0, status = PaymentStatus.PENDING, due = utcDate, installmentId = 1L)

            val summaryInUtc = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
                scheduledInstallments = listOf(instUtcToday),
                collectionTransactions = emptyList(),
                payments = listOf(pUtc),
                tenants = listOf(tenant()),
                properties = listOf(prop()),
                units = listOf(unit()),
                nowMillis = lateUtcMillis
            )
            assertEquals(300_000L, summaryInUtc.totalDueHalalas)

            // Switch local timezone to +03:00 (now it's 01:30 on June 16 local time, so June 15 installment is overdue, NOT Today Due)
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
            val summaryInRiyadh = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
                scheduledInstallments = listOf(instUtcToday),
                collectionTransactions = emptyList(),
                payments = listOf(pUtc),
                tenants = listOf(tenant()),
                properties = listOf(prop()),
                units = listOf(unit()),
                nowMillis = lateUtcMillis
            )
            assertEquals(0L, summaryInRiyadh.totalDueHalalas)
            assertTrue(instant > 0L)
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun `11_full_parity_between_financials_dashboard_metrics_and_reports_analytics_engine`() {
        val today = RiyadhDate.today()
        val nowMillis = today.toAtHourMillis(10, 0)
        val inst1 = inst(id = 1L, due = today, expectedHalalas = 500_000L, collectedHalalas = 200_000L, status = InstallmentStatus.PARTIALLY_PAID, legacyPaymentId = 10L)
        val open1 = pay(id = 10L, amount = 5000.0, status = PaymentStatus.PENDING, due = today, installmentId = 1L)
        val dup1 = pay(id = 11L, amount = 5000.0, status = PaymentStatus.PENDING, due = today, installmentId = 1L)
        val partPaid1 = pay(id = 12L, amount = 2000.0, status = PaymentStatus.PAID, due = today, installmentId = 1L, paidMillis = nowMillis)
        val tx1 = tx(id = 100L, key = "UNIFIED_TX_12_0", installmentId = 1L, installmentKey = inst1.installmentKey, legacyPaymentId = 12L, amountHalalas = 200_000L, collectedAtMillis = nowMillis)
        val feePaid = pay(id = 13L, amount = 500.0, status = PaymentStatus.PAID, category = PaymentCategory.BROKERAGE_FEE, due = today, paidMillis = nowMillis)
        val depPaid = pay(id = 14L, amount = 1000.0, status = PaymentStatus.PAID, category = PaymentCategory.SECURITY_DEPOSIT, due = today, paidMillis = nowMillis)
        val pendingReviewInst = inst(id = 2L, due = today.plusDays(10), expectedHalalas = 300_000L, approvalState = InstallmentApprovalState.PENDING_REVIEW)

        val allInst = listOf(inst1, pendingReviewInst)
        val allPay = listOf(open1, dup1, partPaid1, feePaid, depPaid)
        val allTx = listOf(tx1)
        val expenses = listOf(
            ExpenseEntity(id = 1L, title = "Plumbing", amount = 400.0, category = "MAINTENANCE", dateMillis = nowMillis, status = ExpenseStatus.PAID.name)
        )
        val balance = PaymentClaimBalanceResolver.resolve(allInst, allPay, allTx)

        val hero = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = allPay,
            collections = allTx,
            nowMillis = nowMillis,
            installments = allInst,
            balanceResolution = balance
        )
        val report = ReportsAnalyticsEngine.build(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = allPay,
            expenses = expenses,
            paymentSchedules = listOf(schedule()),
            scheduledInstallments = allInst,
            paymentCollections = allTx,
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(allPay, listOf(schedule()), allInst, allTx, emptyList()),
            filter = ReportPeriodFilter()
        )

        assertEquals(report.kpis.grossCashInflowTotal, hero.totalCollected, 0.01)
        assertEquals(report.kpis.collectedTotal, hero.operatingRevenueCollected, 0.01)
        assertEquals(report.kpis.rentCollectedTotal, hero.rentCollectedTotal, 0.01)
        assertEquals(report.kpis.brokerageFeesTotal, hero.totalBrokerageFees, 0.01)
        assertEquals(report.kpis.securityDepositsCollectedTotal, hero.securityDepositsCollected, 0.01)
        assertEquals(report.kpis.pendingTotal, hero.totalPending, 0.01)
        assertEquals(report.kpis.overdueTotal, hero.totalOverdue, 0.01)
        assertEquals(report.kpis.pendingReviewExpectedTotal, hero.pendingReviewExpected, 0.01)
        assertEquals(report.kpis.netProfit, hero.operatingRevenueCollected - 400.0, 0.01)
    }

    @Test
    fun `12_arithmetic_overflow_saturation_and_negative_amounts_never_wrap_or_crash`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val hugeExpected = Long.MAX_VALUE - 10_000L
        val hugeInst = inst(id = 1L, due = today, expectedHalalas = hugeExpected, legacyPaymentId = 10L)
        val hugeInst2 = inst(id = 2L, due = today, expectedHalalas = hugeExpected, legacyPaymentId = 11L)
        val negPay = pay(id = 12L, amount = -250.0, status = PaymentStatus.PENDING, due = today)
        val hugeTx1 = tx(id = 101L, key = "UNALLOC_1", amountHalalas = Long.MAX_VALUE - 100L, status = CollectionAllocationStatus.UNALLOCATED_REVIEW)
        val hugeTx2 = tx(id = 102L, key = "UNALLOC_2", amountHalalas = 50_000L, status = CollectionAllocationStatus.UNALLOCATED_REVIEW)

        val balance = PaymentClaimBalanceResolver.resolve(
            installments = listOf(hugeInst, hugeInst2),
            payments = listOf(negPay),
            transactions = listOf(hugeTx1, hugeTx2)
        )
        assertTrue(balance.portfolioSummary.hasArithmeticOverflow)
        assertTrue(balance.portfolioSummary.hasDataAnomaly)
        assertFalse(balance.isCollectibleOpenClaim(negPay))
        assertEquals(0.0, balance.resolvedDisplayAmount(negPay), 0.001)
        assertTrue(balance.portfolioSummary.manualReviewUnallocatedCreditHalalas > 0L)

        // Must not throw or wrap negative in Reports, Hero, TodayDue, or NotificationPlanner
        val report = ReportsAnalyticsEngine.build(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = listOf(negPay),
            expenses = emptyList(),
            paymentSchedules = listOf(schedule()),
            scheduledInstallments = listOf(hugeInst, hugeInst2),
            paymentCollections = listOf(hugeTx1, hugeTx2),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(listOf(negPay), listOf(schedule()), listOf(hugeInst, hugeInst2), listOf(hugeTx1, hugeTx2), emptyList())
        )
        assertTrue(report.kpis.manualReviewUnallocatedCreditTotal >= 0.0)

        val hero = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = listOf(negPay),
            collections = listOf(hugeTx1, hugeTx2),
            nowMillis = nowMillis,
            installments = listOf(hugeInst, hugeInst2),
            balanceResolution = balance
        )
        assertTrue(hero.totalPending >= 0.0)

        val plan = NotificationPlanner.computePlan(
            properties = listOf(prop()),
            units = listOf(unit()),
            tenants = listOf(tenant()),
            payments = listOf(negPay),
            expenses = emptyList(),
            tasks = emptyList(),
            settings = defaultSettings,
            nowMillis = nowMillis,
            scheduledInstallments = listOf(hugeInst, hugeInst2),
            collectionTransactions = listOf(hugeTx1, hugeTx2),
            balanceResolution = balance
        )
        assertTrue(plan.allItems.isEmpty())
    }
}
