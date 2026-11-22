package com.example.domain.payments

import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class PaymentsEnginePhase2Test {

    private fun dateMillis(year: Int, month: Int, day: Int): Long {
        return RiyadhDate(year, month, day).toStartOfDayMillis()
    }

    @Test
    fun `money halala arithmetic divides evenly with remainder placed on final installment`() {
        val totalHalalas = MoneyHalala.toHalalas(BigDecimal("35000.00"))
        assertEquals(3_500_000L, totalHalalas)

        val parts = MoneyHalala.allocateTotalEvenly(totalHalalas, 12)
        assertEquals(12, parts.size)
        assertEquals(3_500_000L, parts.sum())
        assertEquals(291_666L, parts.first())
        assertEquals(291_674L, parts.last())

        // Arabic-Indic digits + Arabic decimal separator
        assertEquals(123_450L, MoneyHalala.parseMajorInputToHalalas("١٬٢٣٤٫٥"))
        assertNull(MoneyHalala.parseMajorInputToHalalas("abc"))
    }

    @Test
    fun `riyadh date preserves day 31 across short months and leap years`() {
        val anchorLeap = RiyadhDate(2024, 1, 31)
        assertEquals(RiyadhDate(2024, 2, 29), anchorLeap.addMonthsPreservingAnchor(1, 31))
        assertEquals(RiyadhDate(2024, 3, 31), anchorLeap.addMonthsPreservingAnchor(2, 31))
        assertEquals(RiyadhDate(2024, 4, 30), anchorLeap.addMonthsPreservingAnchor(3, 31))
        assertEquals(RiyadhDate(2024, 5, 31), anchorLeap.addMonthsPreservingAnchor(4, 31))

        val anchorNonLeap = RiyadhDate(2025, 1, 31)
        assertEquals(RiyadhDate(2025, 2, 28), anchorNonLeap.addMonthsPreservingAnchor(1, 31))
        assertEquals(RiyadhDate(2025, 3, 31), anchorNonLeap.addMonthsPreservingAnchor(2, 31))
    }

    @Test
    fun `generate monthly quarterly semi-annually annually and custom schedules accurately`() {
        val start = dateMillis(2026, 1, 15)
        val endAnniversary = dateMillis(2027, 1, 15)
        val today = RiyadhDate(2026, 1, 15)

        val monthly = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-M",
                tenantId = 1L,
                tenantNameSnapshot = "أحمد",
                leaseStartMillis = start,
                leaseEndMillis = endAnniversary,
                cycle = PaymentCycle.MONTHLY,
                amountHalalas = 250_000L,
                amountMode = ScheduleAmountMode.PER_INSTALLMENT,
                today = today
            )
        )
        assertTrue(monthly.isValid)
        assertEquals(12, monthly.installments.size)
        assertEquals(RiyadhDate(2026, 1, 15), monthly.installments.first().dueDate)
        assertEquals(RiyadhDate(2026, 12, 15), monthly.installments.last().dueDate)
        assertEquals(3_000_000L, monthly.schedule.totalScheduledHalalas)

        val quarterly = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-Q",
                tenantId = 1L,
                tenantNameSnapshot = "أحمد",
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                cycle = PaymentCycle.QUARTERLY,
                amountHalalas = 3_600_000L,
                amountMode = ScheduleAmountMode.TOTAL_CONTRACT,
                today = today
            )
        )
        assertTrue(quarterly.isValid)
        assertEquals(4, quarterly.installments.size)
        assertEquals(
            listOf(
                RiyadhDate(2026, 1, 1),
                RiyadhDate(2026, 4, 1),
                RiyadhDate(2026, 7, 1),
                RiyadhDate(2026, 10, 1)
            ),
            quarterly.installments.map { it.dueDate }
        )
        assertEquals(3_600_000L, quarterly.installments.sumOf { it.expectedHalalas })

        val semi = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-S",
                tenantId = 1L,
                tenantNameSnapshot = "أحمد",
                leaseStartMillis = start,
                leaseEndMillis = endAnniversary,
                cycle = PaymentCycle.SEMI_ANNUALLY,
                amountHalalas = 1_500_000L,
                today = today
            )
        )
        assertEquals(2, semi.installments.size)

        val annual = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-A",
                tenantId = 1L,
                tenantNameSnapshot = "أحمد",
                leaseStartMillis = start,
                leaseEndMillis = endAnniversary,
                cycle = PaymentCycle.ANNUALLY,
                amountHalalas = 3_000_000L,
                today = today
            )
        )
        assertEquals(1, annual.installments.size)

        val custom = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-C",
                tenantId = 1L,
                tenantNameSnapshot = "أحمد",
                leaseStartMillis = start,
                leaseEndMillis = endAnniversary,
                cycle = PaymentCycle.CUSTOM,
                amountHalalas = 0L,
                customItems = listOf(
                    CustomInstallmentSpec(dateMillis(2026, 2, 1), 1_000_000L, "دفعة أولى"),
                    CustomInstallmentSpec(dateMillis(2026, 8, 1), 2_000_000L, "دفعة ثانية")
                ),
                today = today
            )
        )
        assertTrue(custom.isValid)
        assertEquals(2, custom.installments.size)
        assertEquals(3_000_000L, custom.schedule.totalScheduledHalalas)
    }

    @Test
    fun `anchor day 31 and pro-rated partial final installment are calculated accurately`() {
        val plan = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-31-PRO",
                tenantId = 2L,
                tenantNameSnapshot = "خالد",
                leaseStartMillis = dateMillis(2024, 1, 31),
                leaseEndMillis = dateMillis(2024, 6, 15),
                cycle = PaymentCycle.MONTHLY,
                amountHalalas = 300_000L,
                amountMode = ScheduleAmountMode.PER_INSTALLMENT,
                partialFinalPolicy = PartialFinalInstallmentPolicy.PRORATE_BY_DAYS,
                today = RiyadhDate(2024, 1, 1)
            )
        )
        assertTrue(plan.isValid)
        assertEquals(
            listOf(
                RiyadhDate(2024, 1, 31),
                RiyadhDate(2024, 2, 29),
                RiyadhDate(2024, 3, 31),
                RiyadhDate(2024, 4, 30),
                RiyadhDate(2024, 5, 31)
            ),
            plan.installments.map { it.dueDate }
        )
        assertFalse(plan.installments[3].isProratedFinal)
        assertTrue(plan.installments[4].isProratedFinal)
        // May 31..Jun 15 inclusive = 16 days out of 30 days (May 31 -> Jun 30 = 30 days)
        assertEquals(160_000L, plan.installments[4].expectedHalalas)
    }

    @Test
    fun `historical schedules classify past due dates overdue and respect flag`() {
        val allowed = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-HIST-OK",
                tenantId = 3L,
                tenantNameSnapshot = "فهد",
                leaseStartMillis = dateMillis(2025, 10, 1),
                leaseEndMillis = dateMillis(2026, 2, 1),
                cycle = PaymentCycle.MONTHLY,
                amountHalalas = 100_000L,
                allowHistoricalDates = true,
                today = RiyadhDate(2025, 12, 1)
            )
        )
        assertTrue(allowed.isValid)
        assertEquals(InstallmentStatus.OVERDUE, allowed.installments[0].status) // Oct 1
        assertEquals(InstallmentStatus.OVERDUE, allowed.installments[1].status) // Nov 1
        assertEquals(InstallmentStatus.DUE, allowed.installments[2].status)     // Dec 1
        assertEquals(InstallmentStatus.SCHEDULED, allowed.installments[3].status) // Jan 1

        val disallowed = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-HIST-NO",
                tenantId = 3L,
                tenantNameSnapshot = "فهد",
                leaseStartMillis = dateMillis(2025, 10, 1),
                leaseEndMillis = dateMillis(2026, 2, 1),
                cycle = PaymentCycle.MONTHLY,
                amountHalalas = 100_000L,
                allowHistoricalDates = false,
                today = RiyadhDate(2025, 12, 1)
            )
        )
        assertFalse(disallowed.isValid)
    }

    @Test
    fun `partial multi-part collections update balances issue independent receipts and block silent overpayment`() {
        val today = RiyadhDate(2026, 5, 10)
        val inst = ScheduledInstallmentRecord(
            installmentId = 10L,
            installmentKey = "INST-10",
            scheduleId = 1L,
            scheduleKey = "SCH-1",
            tenantId = 5L,
            tenantNameSnapshot = "سعيد",
            periodIndex = 1,
            category = PaymentCategory.RENT,
            title = "دفعة 1",
            dueDate = RiyadhDate(2026, 5, 1),
            expectedHalalas = 300_000L
        )
        val txs = mutableListOf<CollectionTransactionRecord>()

        // Collection 1: Partial 1000 SAR
        val out1 = CollectionAllocationEngine.applyCollection(
            installment = inst,
            existingTransactions = txs,
            request = CollectionRequest(
                transactionKey = "TX-1",
                receiptNumber = "REC-001",
                amountHalalas = 100_000L,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                collectedAtMillis = dateMillis(2026, 5, 2)
            ),
            today = today
        ) as CollectionOutcome.Success
        txs.add(out1.createdTransaction)
        assertEquals(InstallmentStatus.PARTIALLY_PAID, out1.updatedInstallment.status)
        assertEquals(200_000L, out1.newRemainingHalalas)
        // Because due date 2026-05-01 < today 2026-05-10, remaining 200,000 halalas counts toward overdue arrears!
        assertEquals(200_000L, out1.updatedInstallment.overdueBalanceHalalas(today))

        // Attempt silent overpayment of 250,000 when 200,000 remains -> REJECTED
        val overRejected = CollectionAllocationEngine.applyCollection(
            installment = out1.updatedInstallment,
            existingTransactions = txs,
            request = CollectionRequest(
                transactionKey = "TX-OVER",
                receiptNumber = "REC-OVER",
                amountHalalas = 250_000L,
                paymentMethod = PaymentMethod.MADA,
                collectedAtMillis = dateMillis(2026, 5, 5)
            ),
            today = today
        ) as CollectionOutcome.Rejected
        assertEquals(CollectionRejectionReason.OVERPAYMENT_NOT_ALLOWED, overRejected.reason)

        // Attempt duplicate transactionKey -> REJECTED
        val dupRejected = CollectionAllocationEngine.applyCollection(
            installment = out1.updatedInstallment,
            existingTransactions = txs,
            request = CollectionRequest(
                transactionKey = "TX-1",
                receiptNumber = "REC-DUP",
                amountHalalas = 50_000L,
                paymentMethod = PaymentMethod.CASH,
                collectedAtMillis = dateMillis(2026, 5, 6)
            ),
            today = today
        ) as CollectionOutcome.Rejected
        assertEquals(CollectionRejectionReason.DUPLICATE_TRANSACTION_KEY, dupRejected.reason)

        // Collection 2: Partial 1000 SAR
        val out2 = CollectionAllocationEngine.applyCollection(
            installment = out1.updatedInstallment,
            existingTransactions = txs,
            request = CollectionRequest(
                transactionKey = "TX-2",
                receiptNumber = "REC-002",
                amountHalalas = 100_000L,
                paymentMethod = PaymentMethod.CASH,
                collectedAtMillis = dateMillis(2026, 5, 6)
            ),
            today = today
        ) as CollectionOutcome.Success
        txs.add(out2.createdTransaction)
        assertEquals(InstallmentStatus.PARTIALLY_PAID, out2.updatedInstallment.status)
        assertEquals(100_000L, out2.newRemainingHalalas)

        // Collection 3: Final 1000 SAR -> PAID
        val out3 = CollectionAllocationEngine.applyCollection(
            installment = out2.updatedInstallment,
            existingTransactions = txs,
            request = CollectionRequest(
                transactionKey = "TX-3",
                receiptNumber = "REC-003",
                amountHalalas = 100_000L,
                paymentMethod = PaymentMethod.MADA,
                collectedAtMillis = dateMillis(2026, 5, 10)
            ),
            today = today
        ) as CollectionOutcome.Success
        txs.add(out3.createdTransaction)
        assertEquals(InstallmentStatus.PAID, out3.updatedInstallment.status)
        assertEquals(0L, out3.newRemainingHalalas)
        assertEquals(3, txs.size)
        assertEquals(setOf("REC-001", "REC-002", "REC-003"), txs.map { it.receiptNumber }.toSet())

        // Date advancing further must NEVER revert PAID status
        val ticked = InstallmentStatusAutoUpdater.refreshStatuses(
            listOf(out3.updatedInstallment),
            today = RiyadhDate(2028, 1, 1)
        )
        assertEquals(InstallmentStatus.PAID, ticked.first().status)
    }

    @Test
    fun `scheduled installments never count as collected revenue in portfolio metrics`() {
        val today = RiyadhDate(2026, 4, 15)
        val plan = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-METRIC",
                tenantId = 7L,
                tenantNameSnapshot = "نواف",
                leaseStartMillis = dateMillis(2026, 3, 15),
                leaseEndMillis = dateMillis(2026, 6, 15),
                cycle = PaymentCycle.MONTHLY,
                amountHalalas = 200_000L,
                today = today
            )
        )
        assertEquals(3, plan.installments.size) // Mar 15 (overdue), Apr 15 (due), May 15 (scheduled)
        val partialMar = plan.installments[0].copy(
            collectedHalalas = 50_000L,
            status = InstallmentStatus.PARTIALLY_PAID
        )
        val updatedList = listOf(partialMar, plan.installments[1], plan.installments[2])
        val metrics = InstallmentStatusAutoUpdater.computePortfolioMetrics(updatedList, today)

        assertEquals(600_000L, metrics.totalExpectedActiveHalalas)
        assertEquals(50_000L, metrics.totalCollectedHalalas)
        assertEquals(550_000L, metrics.totalRemainingActiveHalalas)
        assertEquals(150_000L, metrics.totalOverdueBalanceHalalas)
        assertEquals(200_000L, metrics.totalDueTodayHalalas)
        assertEquals(200_000L, metrics.totalScheduledFutureHalalas)
        assertEquals(0, metrics.paidCount)
        assertEquals(1, metrics.partiallyPaidCount)
    }

    @Test
    fun `contract renewal and termination preserve paid and partial installments and audit changes`() {
        val initialPlan = InstallmentScheduleGenerator.generate(
            ScheduleGenerationRequest(
                scheduleKey = "SCH-LIFE",
                tenantId = 9L,
                tenantNameSnapshot = "ماجد",
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 5, 1),
                cycle = PaymentCycle.MONTHLY,
                amountHalalas = 200_000L,
                today = RiyadhDate(2026, 1, 1)
            )
        )
        assertEquals(4, initialPlan.installments.size) // Jan 1, Feb 1, Mar 1, Apr 1

        // Mark Jan 1 PAID and Feb 1 PARTIALLY_PAID
        val installmentsWithCollections = initialPlan.installments.mapIndexed { idx, item ->
            when (idx) {
                0 -> item.copy(collectedHalalas = 200_000L, status = InstallmentStatus.PAID)
                1 -> item.copy(collectedHalalas = 75_000L, status = InstallmentStatus.PARTIALLY_PAID)
                else -> item
            }
        }

        // Renew / modify rent from Mar 1 through Jul 1 at 250,000 halalas/month
        val renewal = ContractScheduleLifecycleEngine.modifyOrRenewSchedule(
            existingSchedule = initialPlan.schedule,
            existingInstallments = installmentsWithCollections,
            newLeaseEndMillis = dateMillis(2026, 7, 1),
            newRentAmountHalalas = 250_000L,
            effectiveFromDate = RiyadhDate(2026, 3, 1),
            reason = "تمديد شهرين وتعديل الإيجار",
            tenantNameSnapshot = "ماجد",
            nowMillis = dateMillis(2026, 2, 15)
        ) as ScheduleModificationOutcome.Success

        assertEquals(6, renewal.resultingInstallments.size) // Jan (paid), Feb (partial), Mar..Jun (new @ 250,000)
        assertEquals(InstallmentStatus.PAID, renewal.resultingInstallments[0].status)
        assertEquals(200_000L, renewal.resultingInstallments[0].collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID, renewal.resultingInstallments[1].status)
        assertEquals(75_000L, renewal.resultingInstallments[1].collectedHalalas)
        assertEquals(250_000L, renewal.resultingInstallments[2].expectedHalalas)
        assertEquals(250_000L, renewal.resultingInstallments[5].expectedHalalas)
        assertEquals(1, renewal.auditEntry.preservedPaidCount)
        assertEquals(1, renewal.auditEntry.preservedPartialCount)

        // Calling renewal identically a second time produces NO duplicate installments
        val idempotentRenewal = ContractScheduleLifecycleEngine.modifyOrRenewSchedule(
            existingSchedule = renewal.updatedSchedule,
            existingInstallments = renewal.resultingInstallments,
            newLeaseEndMillis = dateMillis(2026, 7, 1),
            newRentAmountHalalas = 250_000L,
            effectiveFromDate = RiyadhDate(2026, 3, 1),
            reason = "إعادة حفظ",
            tenantNameSnapshot = "ماجد",
            nowMillis = dateMillis(2026, 2, 15)
        ) as ScheduleModificationOutcome.Success
        assertEquals(6, idempotentRenewal.resultingInstallments.size)

        // Terminate contract on 2026-04-01 with penalty 50,000 halalas
        val terminated = ContractScheduleLifecycleEngine.terminateSchedule(
            existingSchedule = renewal.updatedSchedule,
            existingInstallments = renewal.resultingInstallments,
            terminationDate = RiyadhDate(2026, 4, 1),
            reason = "إخلاء مبكر باتفاق الطرفين",
            cancellationFeeHalalas = 50_000L,
            tenantNameSnapshot = "ماجد",
            nowMillis = dateMillis(2026, 4, 1)
        ) as ScheduleModificationOutcome.Success

        assertFalse(terminated.updatedSchedule.isActive)
        // May 1 & Jun 1 uncollected rent cancelled; Jan(PAID), Feb(PARTIAL), Mar/Apr kept + 1 cancellation fee
        val cancelledItems = terminated.resultingInstallments.filter { it.status == InstallmentStatus.CANCELLED }
        assertEquals(2, cancelledItems.size)
        assertTrue(terminated.resultingInstallments.any { it.category == PaymentCategory.CANCELLATION_FEE && it.expectedHalalas == 50_000L })
        assertEquals(200_000L, terminated.resultingInstallments.first { it.dueDate == RiyadhDate(2026, 1, 1) }.collectedHalalas)
        assertEquals(75_000L, terminated.resultingInstallments.first { it.dueDate == RiyadhDate(2026, 2, 1) }.collectedHalalas)
    }

    @Test
    fun `legacy reconciler preserves receipts matches halala totals and fails safely on blocking conflict`() {
        val prop = PropertyEntity(id = 1L, name = "برج النخيل", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", rentAmount = 3000.0)
        val tenant = TenantEntity(
            id = 100L,
            fullName = "عبدالله",
            primaryPhone = "0500000000",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = dateMillis(2026, 1, 1),
            leaseEndMillis = dateMillis(2026, 12, 31),
            rentAmount = 3000.0,
            paymentCycle = PaymentCycle.CUSTOM.name
        )

        val payments = listOf(
            PaymentEntity(
                id = 1L,
                receiptNumber = "REC-1001",
                tenantId = 100L,
                tenantNameSnapshot = "عبدالله",
                propertyId = 1L,
                unitId = 10L,
                category = PaymentCategory.RENT.name,
                amount = 1500.50,
                dueDateMillis = dateMillis(2026, 1, 1),
                paidDateMillis = dateMillis(2026, 1, 2),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.MADA.name,
                createdAt = dateMillis(2026, 1, 2)
            ),
            PaymentEntity(
                id = 2L,
                receiptNumber = "REC-1002",
                tenantId = 100L,
                tenantNameSnapshot = "عبدالله",
                propertyId = 1L,
                unitId = 10L,
                category = PaymentCategory.RENT.name,
                amount = 1500.00,
                dueDateMillis = dateMillis(2026, 2, 1),
                paidDateMillis = null,
                status = PaymentStatus.PENDING.name
            )
        )

        val customItems = listOf(
            CustomScheduleItemEntity(id = 50L, tenantId = 100L, dueDateMillis = dateMillis(2026, 1, 1), amount = 1500.50, label = "قسط 1"),
            CustomScheduleItemEntity(id = 51L, tenantId = 100L, dueDateMillis = dateMillis(2026, 6, 1), amount = 2000.00, label = "قسط مفقود")
        )

        val plan = LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments,
            customSchedules = customItems,
            today = RiyadhDate(2026, 3, 1)
        )

        assertTrue(plan.canMigrateSafely)
        assertTrue(plan.balanceSummary.isLegacyPaymentsBalanceExactMatch)
        assertEquals(300_050L, plan.balanceSummary.prePaymentsExpectedHalalas)
        assertEquals(150_050L, plan.balanceSummary.prePaymentsCollectedHalalas)
        assertEquals(150_000L, plan.balanceSummary.prePaymentsRemainingHalalas)
        assertEquals(200_000L, plan.balanceSummary.unmaterializedCustomItemsHalalas)
        // 2 payments + 1 unmaterialized custom item (first custom item matched existing payment without duplicating!)
        assertEquals(3, plan.installments.size)
        // Only 1 PAID row -> 1 receipt transaction preserving REC-1001 & MADA & paidDateMillis
        assertEquals(1, plan.transactions.size)
        assertEquals("REC-1001", plan.transactions.first().receiptNumber)
        assertEquals(PaymentMethod.MADA, plan.transactions.first().paymentMethod)
        assertEquals("برج النخيل", plan.installments.first().propertyNameSnapshot)

        // Blocking conflict case: negative payment amount aborts safely
        val brokenPlan = LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments + payments.first().copy(id = 99L, amount = -50.0),
            customSchedules = emptyList()
        )
        assertFalse(brokenPlan.canMigrateSafely)
        assertTrue(brokenPlan.hasBlockingConflicts)
        assertTrue(brokenPlan.installments.isEmpty())
    }
}
