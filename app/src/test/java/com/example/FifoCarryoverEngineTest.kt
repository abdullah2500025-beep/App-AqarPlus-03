package com.example

import com.example.data.local.LegalActionEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.ScheduledInstallmentEntity
import com.example.domain.payments.CashCreditProofResolver
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.CreditEligibilityStatus
import com.example.domain.payments.FifoCarryoverEngine
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.RiyadhDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FifoCarryoverEngineTest {

    private fun dateMillis(year: Int, month: Int, day: Int): Long =
        RiyadhDate(year, month, day).toStartOfDayMillis()

    private fun inst(
        id: Long,
        tenantId: Long = 1L,
        periodIndex: Int = id.toInt(),
        year: Int = 2026,
        month: Int = periodIndex.coerceIn(1, 12),
        expectedHalalas: Long = 100_000L,
        collectedHalalas: Long = 0L,
        status: InstallmentStatus = InstallmentStatus.SCHEDULED,
        approvalState: InstallmentApprovalState = InstallmentApprovalState.CONFIRMED
    ): ScheduledInstallmentEntity {
        val date = RiyadhDate(year, month, 1)
        return ScheduledInstallmentEntity(
            id = id,
            installmentKey = "SCH-$tenantId-$periodIndex",
            scheduleId = tenantId * 100L,
            scheduleKey = "SCH-$tenantId",
            tenantId = tenantId,
            propertyId = 10L,
            unitId = 20L,
            tenantNameSnapshot = "مستأجر $tenantId",
            propertyNameSnapshot = "عقار أ",
            unitNumberSnapshot = "101",
            periodIndex = periodIndex,
            category = PaymentCategory.RENT.name,
            title = "قسط $periodIndex",
            dueDateIso = date.toIsoDate(),
            dueDateMillis = date.toStartOfDayMillis(),
            periodStartMillis = date.toStartOfDayMillis(),
            periodEndMillis = date.plusDays(27).toEndOfDayMillis(),
            expectedHalalas = expectedHalalas,
            collectedHalalas = collectedHalalas,
            status = status.name,
            approvalState = approvalState.name
        )
    }

    private fun paidPayment(
        id: Long,
        tenantId: Long = 1L,
        amountMajor: Double,
        status: PaymentStatus = PaymentStatus.PAID,
        sourceSystem: String = "",
        notes: String = "",
        installmentId: Long? = null,
        collectedAtMillis: Long = dateMillis(2026, 1, 5)
    ): PaymentEntity = PaymentEntity(
        id = id,
        receiptNumber = "REC-$id",
        tenantId = tenantId,
        tenantNameSnapshot = "مستأجر $tenantId",
        propertyId = 10L,
        propertyNameSnapshot = "عقار أ",
        unitId = 20L,
        unitNumberSnapshot = "101",
        category = PaymentCategory.RENT.name,
        amount = amountMajor,
        dueDateMillis = collectedAtMillis,
        paidDateMillis = if (status == PaymentStatus.PAID) collectedAtMillis else null,
        status = status.name,
        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
        notes = notes,
        sourceSystem = sourceSystem,
        installmentId = installmentId
    )

    private fun tx(
        id: Long,
        key: String,
        tenantId: Long? = 1L,
        legacyPaymentId: Long? = null,
        installmentId: Long? = null,
        installmentKey: String? = null,
        amountHalalas: Long,
        status: CollectionAllocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL,
        collectedAtMillis: Long = dateMillis(2026, 1, 5),
        notes: String = ""
    ): PaymentCollectionTransactionEntity = PaymentCollectionTransactionEntity(
        id = id,
        transactionKey = key,
        installmentId = installmentId,
        installmentKey = installmentKey,
        tenantId = tenantId,
        propertyId = 10L,
        unitId = 20L,
        tenantNameSnapshot = "مستأجر ${tenantId ?: 0}",
        propertyNameSnapshot = "عقار أ",
        unitNumberSnapshot = "101",
        receiptNumber = "REC-${legacyPaymentId ?: id}",
        amountHalalas = amountHalalas,
        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
        collectedAtMillis = collectedAtMillis,
        allocationStatus = status.name,
        allocatedAtMillis = if (status == CollectionAllocationStatus.ALLOCATED) collectedAtMillis else null,
        notes = notes,
        legacyPaymentId = legacyPaymentId
    )

    @Test
    fun `single installment exact carryover updates original slice T with zero CARRY and zero REM`() {
        val pay = paidPayment(id = 101L, amountMajor = 1000.0)
        val sourceTx = tx(id = 1L, key = "LEGACY_TX_101", legacyPaymentId = 101L, amountHalalas = 100_000L)
        val inst1 = inst(id = 11L, periodIndex = 1, month = 2, expectedHalalas = 100_000L)

        val plan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = listOf(inst1),
            payments = listOf(pay),
            transactions = listOf(sourceTx),
            today = RiyadhDate(2026, 3, 1),
            nowMillis = dateMillis(2026, 3, 1)
        )

        assertFalse(plan.alreadyProcessedOrNoOp)
        assertEquals(1, plan.rootPlans.size)
        val rootPlan = plan.rootPlans.single()
        assertEquals("LEGACY_TX_101", rootPlan.creditRootKey)
        assertEquals(100_000L, rootPlan.allocatedTotalHalalas)
        assertEquals(0L, rootPlan.unallocatedRemHalalas)
        assertTrue(rootPlan.conservedExactHalalas)
        assertTrue(rootPlan.createdCarryTransactions.isEmpty())
        assertNull(rootPlan.createdRemTransaction)

        val updatedT = rootPlan.updatedOriginalTransaction
        assertEquals(sourceTx.id, updatedT.id)
        assertEquals(sourceTx.transactionKey, updatedT.transactionKey)
        assertEquals(inst1.id, updatedT.installmentId)
        assertEquals(CollectionAllocationStatus.ALLOCATED.name, updatedT.allocationStatus)
        assertEquals(100_000L, updatedT.amountHalalas)
        assertEquals(sourceTx.collectedAtMillis, updatedT.collectedAtMillis)
        assertTrue(updatedT.notes.contains("[CREDIT_ROOT=LEGACY_TX_101|ORIG_H=100000]"))

        assertEquals(1, plan.installmentUpdates.size)
        val instUpdate = plan.installmentUpdates.single()
        assertEquals(100_000L, instUpdate.newCollectedHalalas)
        assertEquals(0L, instUpdate.remainingAfterHalalas)
        assertEquals(InstallmentStatus.PAID.name, instUpdate.updatedInstallment.status)
    }

    @Test
    fun `multi-installment FIFO carryover covers oldest full installment plus partial next installment`() {
        val pay = paidPayment(id = 102L, amountMajor = 2500.0)
        val sourceTx = tx(id = 2L, key = "LEGACY_TX_102", legacyPaymentId = 102L, amountHalalas = 250_000L)
        // Intentionally unsorted input list to verify FIFO ordering by oldest dueDate first
        val inst3 = inst(id = 23L, periodIndex = 3, month = 5, expectedHalalas = 150_000L)
        val inst1 = inst(id = 21L, periodIndex = 1, month = 3, expectedHalalas = 150_000L)
        val inst2 = inst(id = 22L, periodIndex = 2, month = 4, expectedHalalas = 150_000L)

        val plan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = listOf(inst3, inst2, inst1),
            payments = listOf(pay),
            transactions = listOf(sourceTx),
            today = RiyadhDate(2026, 6, 1),
            nowMillis = dateMillis(2026, 6, 1)
        )

        assertFalse(plan.alreadyProcessedOrNoOp)
        val rootPlan = plan.rootPlans.single()
        assertEquals(250_000L, rootPlan.allocatedTotalHalalas)
        assertEquals(0L, rootPlan.unallocatedRemHalalas)
        assertTrue(rootPlan.conservedExactHalalas)

        // First slice T covers oldest inst1 (150,000) in full
        assertEquals(inst1.id, rootPlan.updatedOriginalTransaction.installmentId)
        assertEquals(150_000L, rootPlan.updatedOriginalTransaction.amountHalalas)

        // CARRY covers second oldest inst2 (100,000 partial of 150,000); inst3 receives nothing
        assertEquals(1, rootPlan.createdCarryTransactions.size)
        val carry = rootPlan.createdCarryTransactions.single()
        assertEquals("CARRY:LEGACY_TX_102:v1:${inst2.id}", carry.transactionKey)
        assertEquals(inst2.id, carry.installmentId)
        assertEquals(100_000L, carry.amountHalalas)
        assertEquals(CollectionAllocationStatus.ALLOCATED.name, carry.allocationStatus)
        assertEquals(102L, carry.legacyPaymentId)
        assertEquals(sourceTx.collectedAtMillis, carry.collectedAtMillis)
        assertTrue(carry.notes.contains("[CREDIT_ROOT=LEGACY_TX_102|ORIG_H=250000]"))

        val upd1 = plan.installmentUpdates.first { it.updatedInstallment.id == inst1.id }
        val upd2 = plan.installmentUpdates.first { it.updatedInstallment.id == inst2.id }
        assertEquals(InstallmentStatus.PAID.name, upd1.updatedInstallment.status)
        assertEquals(0L, upd1.remainingAfterHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, upd2.updatedInstallment.status)
        assertEquals(50_000L, upd2.remainingAfterHalalas)
        assertTrue(plan.installmentUpdates.none { it.updatedInstallment.id == inst3.id })
    }

    @Test
    fun `carryover surplus creates REM slice that stays ELIGIBLE_CASH_CREDIT and conserves halala sum`() {
        val pay = paidPayment(id = 103L, amountMajor = 3250.0)
        val sourceTx = tx(id = 3L, key = "LEGACY_TX_103", legacyPaymentId = 103L, amountHalalas = 325_000L)
        val inst1 = inst(id = 31L, periodIndex = 1, month = 2, expectedHalalas = 100_000L)
        val inst2 = inst(id = 32L, periodIndex = 2, month = 3, expectedHalalas = 120_000L)

        val plan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = listOf(inst1, inst2),
            payments = listOf(pay),
            transactions = listOf(sourceTx),
            today = RiyadhDate(2026, 4, 1),
            nowMillis = dateMillis(2026, 4, 1)
        )

        val rootPlan = plan.rootPlans.single()
        assertEquals(220_000L, rootPlan.allocatedTotalHalalas)
        assertEquals(105_000L, rootPlan.unallocatedRemHalalas)
        assertTrue(rootPlan.conservedExactHalalas)

        val rem = rootPlan.createdRemTransaction!!
        assertEquals("REM:LEGACY_TX_103:v1", rem.transactionKey)
        assertNull(rem.installmentId)
        assertEquals(105_000L, rem.amountHalalas)
        assertEquals(CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name, rem.allocationStatus)
        assertEquals(103L, rem.legacyPaymentId)
        assertEquals(sourceTx.collectedAtMillis, rem.collectedAtMillis)
        assertTrue(rem.notes.contains("[CREDIT_ROOT=LEGACY_TX_103|ORIG_H=325000]"))

        // Verify post-carryover ledger state with CashCreditProofResolver & PaymentClaimBalanceResolver
        val postTxs = listOf(rootPlan.updatedOriginalTransaction) + rootPlan.createdCarryTransactions + listOf(rem)
        val postInsts = listOf(
            plan.installmentUpdates.first { it.updatedInstallment.id == inst1.id }.updatedInstallment,
            plan.installmentUpdates.first { it.updatedInstallment.id == inst2.id }.updatedInstallment
        )
        val proofAfter = CashCreditProofResolver.resolveAll(
            transactions = postTxs,
            payments = listOf(pay),
            installments = postInsts
        )
        assertEquals(1, proofAfter.eligibleAssessments.size)
        assertEquals(105_000L, proofAfter.eligibleTotalHalalas)
        assertEquals("REM:LEGACY_TX_103:v1", proofAfter.eligibleAssessments.single().transaction.transactionKey)

        // Verify idempotency: running FIFO carryover immediately again with no new open installments is a no-op
        val repeatPlan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = postInsts,
            payments = listOf(pay),
            transactions = postTxs,
            today = RiyadhDate(2026, 4, 1),
            nowMillis = dateMillis(2026, 4, 2)
        )
        assertTrue(repeatPlan.alreadyProcessedOrNoOp)
        assertTrue(repeatPlan.rootPlans.isEmpty())
        assertTrue(repeatPlan.insertedTransactions.isEmpty())

        // Later when inst3 arrives, REM:LEGACY_TX_103:v1 carries over cleanly using v2 without colliding with v1
        val inst3 = inst(id = 33L, periodIndex = 3, month = 4, expectedHalalas = 80_000L)
        val remCarryPlan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = postInsts + inst3,
            payments = listOf(pay),
            transactions = postTxs,
            today = RiyadhDate(2026, 4, 15),
            nowMillis = dateMillis(2026, 4, 15)
        )
        assertFalse(remCarryPlan.alreadyProcessedOrNoOp)
        val v2Plan = remCarryPlan.rootPlans.single()
        assertEquals(80_000L, v2Plan.allocatedTotalHalalas)
        assertEquals(25_000L, v2Plan.unallocatedRemHalalas)
        assertEquals(inst3.id, v2Plan.updatedOriginalTransaction.installmentId)
        assertEquals("REM:LEGACY_TX_103:v2", v2Plan.createdRemTransaction?.transactionKey)
        assertEquals(325_000L, 100_000L + 120_000L + 80_000L + 25_000L)
    }

    @Test
    fun `already consumed or REVERSED root is strictly rejected and never reallocated`() {
        val payReversed = paidPayment(id = 104L, amountMajor = 1000.0, status = PaymentStatus.REVERSED)
        val txFromReversedPay = tx(id = 4L, key = "LEGACY_TX_104", legacyPaymentId = 104L, amountHalalas = 100_000L)

        val payTainted = paidPayment(id = 105L, amountMajor = 2000.0)
        val sliceAllocated = tx(id = 5L, key = "LEGACY_TX_105", legacyPaymentId = 105L, installmentId = 40L, installmentKey = "SCH-1-1", amountHalalas = 100_000L, status = CollectionAllocationStatus.ALLOCATED)
        val sliceReversed = tx(id = 6L, key = "CARRY:LEGACY_TX_105:v1:41", legacyPaymentId = 105L, installmentId = 41L, amountHalalas = 50_000L, status = CollectionAllocationStatus.REVERSED)
        val sliceRem = tx(id = 7L, key = "REM:LEGACY_TX_105:v1", legacyPaymentId = 105L, amountHalalas = 50_000L, status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL, notes = "[CREDIT_ROOT=LEGACY_TX_105|ORIG_H=200000]")

        val openInst = inst(id = 42L, periodIndex = 2, month = 5, expectedHalalas = 150_000L)

        val plan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = listOf(openInst),
            payments = listOf(payReversed, payTainted),
            transactions = listOf(txFromReversedPay, sliceAllocated, sliceReversed, sliceRem)
        )

        assertTrue(plan.alreadyProcessedOrNoOp)
        assertTrue(plan.rootPlans.isEmpty())
        assertEquals(2, plan.skippedIneligibleCredits.size)
        assertTrue(plan.skippedIneligibleCredits.none { it.assessment.isEligible })
    }

    @Test
    fun `ineligible MANUAL_REVIEW UNALLOCATED_REVIEW and unproven sources are excluded while eligible root proceeds`() {
        val todoPay = paidPayment(id = 201L, amountMajor = 1000.0, sourceSystem = "MICROSOFT_TODO")
        val todoTx = tx(id = 21L, key = "LEGACY_TX_201", legacyPaymentId = 201L, amountHalalas = 100_000L)

        val reviewPay = paidPayment(id = 202L, amountMajor = 1000.0)
        val reviewTx = tx(id = 22L, key = "LEGACY_TX_202", legacyPaymentId = 202L, amountHalalas = 100_000L, status = CollectionAllocationStatus.UNALLOCATED_REVIEW)

        val waiverPay = paidPayment(id = 203L, amountMajor = 1000.0, notes = "إعفاء كامل")
        val waiverTx = tx(id = 23L, key = "LEGACY_TX_203", legacyPaymentId = 203L, amountHalalas = 100_000L)

        val disputePay = paidPayment(id = 204L, amountMajor = 1000.0)
        val disputeTx = tx(id = 24L, key = "LEGACY_TX_204", legacyPaymentId = 204L, amountHalalas = 100_000L)
        val legalDispute = LegalActionEntity(id = 900L, tenantId = 1L, title = "نزاع", linkedPaymentIdsJoined = "204", status = "OPEN")

        val validPay = paidPayment(id = 205L, amountMajor = 600.0)
        val validTx = tx(id = 25L, key = "LEGACY_TX_205", legacyPaymentId = 205L, amountHalalas = 60_000L)

        val targetInst = inst(id = 51L, periodIndex = 1, month = 6, expectedHalalas = 100_000L)

        val plan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = listOf(targetInst),
            payments = listOf(todoPay, reviewPay, waiverPay, disputePay, validPay),
            transactions = listOf(todoTx, reviewTx, waiverTx, disputeTx, validTx),
            legalActions = listOf(legalDispute)
        )

        assertFalse(plan.alreadyProcessedOrNoOp)
        assertEquals(1, plan.rootPlans.size)
        assertEquals(205L, plan.rootPlans.single().parentPaymentId)
        assertEquals(60_000L, plan.totalAllocatedHalalas)
        assertEquals(4, plan.skippedIneligibleCredits.size)
        assertTrue(plan.skippedIneligibleCredits.all { it.assessment.status == CreditEligibilityStatus.NEEDS_MANUAL_REVIEW })
    }

    @Test
    fun `never exceeds actual remaining balance respecting existing ALLOCATED slice unrepresented PAID CANCELLED and PENDING_REVIEW`() {
        val creditPay = paidPayment(id = 301L, amountMajor = 300_0.0 / 10.0 * 10.0) // 3000.0 SAR
        val creditTx = tx(id = 31L, key = "LEGACY_TX_301", legacyPaymentId = 301L, amountHalalas = 300_000L)

        // Inst 1: CANCELLED -> MUST skip
        val cancelledInst = inst(id = 61L, periodIndex = 1, month = 1, expectedHalalas = 100_000L, status = InstallmentStatus.CANCELLED)
        // Inst 2: PENDING_REVIEW -> MUST skip
        val pendingReviewInst = inst(id = 62L, periodIndex = 2, month = 2, expectedHalalas = 100_000L, approvalState = InstallmentApprovalState.PENDING_REVIEW)
        // Inst 3: CONFIRMED partially paid with 60,000 ALLOCATED slice -> only 40,000 remaining!
        val partialInst = inst(id = 63L, periodIndex = 3, month = 3, expectedHalalas = 100_000L, collectedHalalas = 60_000L, status = InstallmentStatus.PARTIALLY_PAID)
        val existingAllocPay = paidPayment(id = 302L, amountMajor = 600.0, installmentId = 63L)
        val existingAllocTx = tx(id = 32L, key = "LEGACY_TX_302", legacyPaymentId = 302L, installmentId = 63L, installmentKey = partialInst.installmentKey, amountHalalas = 60_000L, status = CollectionAllocationStatus.ALLOCATED)
        // Inst 4: CONFIRMED covered by unrepresented PAID receipt 700.0 -> only 30,000 remaining!
        val unrepPaidInst = inst(id = 64L, periodIndex = 4, month = 4, expectedHalalas = 100_000L, collectedHalalas = 0L)
        val unrepPay = paidPayment(id = 303L, amountMajor = 700.0, installmentId = 64L)

        val plan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = listOf(cancelledInst, pendingReviewInst, partialInst, unrepPaidInst),
            payments = listOf(creditPay, existingAllocPay, unrepPay),
            transactions = listOf(creditTx, existingAllocTx)
        )

        assertFalse(plan.alreadyProcessedOrNoOp)
        val rootPlan = plan.rootPlans.single()
        assertEquals(70_000L, rootPlan.allocatedTotalHalalas) // 40,000 + 30,000 only!
        assertEquals(230_000L, rootPlan.unallocatedRemHalalas)
        assertTrue(rootPlan.conservedExactHalalas)

        assertTrue(rootPlan.allocations.none { it.targetInstallmentId == cancelledInst.id || it.targetInstallmentId == pendingReviewInst.id })
        assertEquals(40_000L, rootPlan.allocations.first { it.targetInstallmentId == partialInst.id }.allocatedHalalas)
        assertEquals(30_000L, rootPlan.allocations.first { it.targetInstallmentId == unrepPaidInst.id }.allocatedHalalas)
    }

    @Test
    fun `isolates different tenants and isolates separate credit roots within same tenant`() {
        val payT1 = paidPayment(id = 401L, tenantId = 1L, amountMajor = 800.0)
        val txT1 = tx(id = 41L, key = "LEGACY_TX_401", tenantId = 1L, legacyPaymentId = 401L, amountHalalas = 80_000L)

        val payT2 = paidPayment(id = 402L, tenantId = 2L, amountMajor = 1200.0)
        val txT2 = tx(id = 42L, key = "LEGACY_TX_402", tenantId = 2L, legacyPaymentId = 402L, amountHalalas = 120_000L)

        val instT1 = inst(id = 71L, tenantId = 1L, periodIndex = 1, month = 2, expectedHalalas = 200_000L)
        val instT2 = inst(id = 72L, tenantId = 2L, periodIndex = 1, month = 2, expectedHalalas = 200_000L)

        // Carryover for Tenant 1 must NEVER use Tenant 2's credit or touch Tenant 2's installment
        val planT1 = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = listOf(instT1, instT2),
            payments = listOf(payT1, payT2),
            transactions = listOf(txT1, txT2)
        )

        assertEquals(1, planT1.rootPlans.size)
        assertEquals(80_000L, planT1.totalAllocatedHalalas)
        assertTrue(planT1.installmentUpdates.all { it.updatedInstallment.tenantId == 1L })
        assertTrue(planT1.updatedTransactions.none { it.id == txT2.id })
        assertTrue(planT1.insertedTransactions.none { it.tenantId == 2L })
    }

    @Test
    fun `handles boundary cases and prevents silent arithmetic overflow on huge amounts`() {
        // 1) Parent above MAX_SUPPORTED_MAJOR_AMOUNT or NaN/negative rejected safely without Long wrap-around
        val hugePay = paidPayment(id = 501L, amountMajor = 2_000_000_000_000.0)
        val hugeTx = tx(id = 51L, key = "LEGACY_TX_501", legacyPaymentId = 501L, amountHalalas = Long.MAX_VALUE - 10L)

        val validPay = paidPayment(id = 502L, amountMajor = 500.0)
        val validTx = tx(id = 52L, key = "LEGACY_TX_502", legacyPaymentId = 502L, amountHalalas = 50_000L)

        // Installment whose existing collectedHalalas + allocated overflows Long.MAX_VALUE
        val saturatedInst = inst(
            id = 81L,
            periodIndex = 1,
            month = 1,
            expectedHalalas = 100_000L,
            collectedHalalas = Long.MAX_VALUE - 50L
        )
        val saturatedSlice = tx(
            id = 53L,
            key = "BIG_ALLOC_1",
            installmentId = 81L,
            installmentKey = saturatedInst.installmentKey,
            amountHalalas = Long.MAX_VALUE - 100L,
            status = CollectionAllocationStatus.ALLOCATED
        )
        val saturatedSlice2 = tx(
            id = 54L,
            key = "BIG_ALLOC_2",
            installmentId = 81L,
            installmentKey = saturatedInst.installmentKey,
            amountHalalas = 5_000L,
            status = CollectionAllocationStatus.ALLOCATED
        )

        // Normal open installment after saturated one
        val normalInst = inst(id = 82L, periodIndex = 2, month = 2, expectedHalalas = 100_000L)

        val plan = FifoCarryoverEngine.plan(
            tenantId = 1L,
            installments = listOf(saturatedInst, normalInst),
            payments = listOf(hugePay, validPay),
            transactions = listOf(hugeTx, validTx, saturatedSlice, saturatedSlice2)
        )

        assertTrue("Overflow must be surfaced, never wrapped to negative", plan.hasArithmeticOverflow)
        assertTrue(plan.totalEligibleInputHalalas >= 0L)
        assertTrue(plan.totalAllocatedHalalas >= 0L)
        // hugeTx was rejected cleanly; validTx skipped saturatedInst and allocated 50,000 to normalInst
        assertEquals(1, plan.rootPlans.size)
        assertEquals(502L, plan.rootPlans.single().parentPaymentId)
        assertEquals(normalInst.id, plan.rootPlans.single().allocations.single().targetInstallmentId)
        assertEquals(50_000L, plan.rootPlans.single().allocatedTotalHalalas)

        // Also check PaymentClaimBalanceResolver on resulting transactions has zero unexpected negative wrap
        val balanceCheck = PaymentClaimBalanceResolver.resolve(
            installments = listOf(saturatedInst, normalInst),
            payments = listOf(validPay),
            transactions = listOf(plan.rootPlans.single().updatedOriginalTransaction, saturatedSlice, saturatedSlice2)
        )
        assertTrue(balanceCheck.portfolioSummary.hasArithmeticOverflow)
        assertEquals(50_000L, balanceCheck.installmentBalanceFor(normalInst.id)!!.remainingHalalas)
    }
}
