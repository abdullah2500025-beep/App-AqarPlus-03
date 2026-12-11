package com.example

import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.ScheduledInstallmentEntity
import com.example.domain.payments.ClaimObligationGroup
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.CreditEligibilityStatus
import com.example.domain.payments.CreditProofAssessment
import com.example.domain.payments.CreditProofPortfolioResult
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.LedgerRepresentationState
import com.example.domain.payments.PaymentClaimBalanceResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

class PaymentClaimBalanceResolverTest {

    private fun installment(
        id: Long,
        expectedHalalas: Long = 500_000L,
        collectedHalalas: Long = 0L,
        status: InstallmentStatus = InstallmentStatus.DUE,
        approvalState: InstallmentApprovalState = InstallmentApprovalState.CONFIRMED,
        category: PaymentCategory = PaymentCategory.RENT,
        tenantId: Long? = 10L,
        scheduleId: Long? = 1L,
        dueDateMillis: Long = 1_700_000_000_000L,
        legacyPaymentId: Long? = null,
        key: String = "INST_$id"
    ) = ScheduledInstallmentEntity(
        id = id,
        installmentKey = key,
        scheduleId = scheduleId,
        tenantId = tenantId,
        category = category.name,
        dueDateMillis = dueDateMillis,
        periodStartMillis = dueDateMillis - 86_400_000L,
        periodEndMillis = dueDateMillis + 86_400_000L,
        expectedHalalas = expectedHalalas,
        collectedHalalas = collectedHalalas,
        status = status.name,
        approvalState = approvalState.name,
        legacyPaymentId = legacyPaymentId
    )

    private fun payment(
        id: Long,
        amount: Double = 5000.0,
        status: PaymentStatus = PaymentStatus.PENDING,
        category: PaymentCategory = PaymentCategory.RENT,
        tenantId: Long? = 10L,
        installmentId: Long? = null,
        scheduleId: Long? = 1L,
        dueDateMillis: Long = 1_700_000_000_000L,
        receiptNumber: String = "REC-$id",
        notes: String = "",
        sourceSystem: String = "",
        isManuallyEdited: Boolean = false,
        installmentCode: String = "",
        createdAt: Long = 1_700_000_000_000L + id
    ) = PaymentEntity(
        id = id,
        receiptNumber = receiptNumber,
        tenantId = tenantId,
        tenantNameSnapshot = "Tenant $tenantId",
        category = category.name,
        amount = amount,
        dueDateMillis = dueDateMillis,
        paidDateMillis = if (status == PaymentStatus.PAID) dueDateMillis else null,
        status = status.name,
        notes = notes,
        createdAt = createdAt,
        sourceSystem = sourceSystem,
        isManuallyEdited = isManuallyEdited,
        scheduleId = scheduleId,
        installmentId = installmentId,
        installmentCode = installmentCode
    )

    private fun tx(
        id: Long,
        key: String = "TX_$id",
        installmentId: Long? = null,
        installmentKey: String? = null,
        legacyPaymentId: Long? = null,
        amountHalalas: Long = 500_000L,
        status: CollectionAllocationStatus = CollectionAllocationStatus.ALLOCATED,
        tenantId: Long? = 10L,
        notes: String = ""
    ) = PaymentCollectionTransactionEntity(
        id = id,
        transactionKey = key,
        installmentId = installmentId,
        installmentKey = installmentKey,
        tenantId = tenantId,
        receiptNumber = "REC-${legacyPaymentId ?: id}",
        amountHalalas = amountHalalas,
        collectedAtMillis = 1_700_000_000_000L,
        allocationStatus = status.name,
        notes = notes,
        legacyPaymentId = legacyPaymentId
    )

    @Test
    fun `full and partial collection on installment computes exact effectiveCollected and remaining`() {
        val fullInst = installment(id = 1L, expectedHalalas = 500_000L, collectedHalalas = 500_000L, status = InstallmentStatus.PAID)
        val fullTx = tx(id = 10L, installmentId = 1L, legacyPaymentId = 100L, amountHalalas = 500_000L)

        val partialInst = installment(id = 2L, expectedHalalas = 500_000L, collectedHalalas = 100_000L, status = InstallmentStatus.PARTIALLY_PAID)
        val partialTx = tx(id = 11L, installmentId = 2L, legacyPaymentId = 101L, amountHalalas = 200_000L)
        val openClaim = payment(id = 102L, amount = 5000.0, status = PaymentStatus.PENDING, installmentId = 2L)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(fullInst, partialInst),
            payments = listOf(openClaim),
            transactions = listOf(fullTx, partialTx)
        )

        val fullBal = res.installmentBalanceFor(1L)!!
        assertEquals(500_000L, fullBal.effectiveCollectedHalalas)
        assertEquals(0L, fullBal.remainingHalalas)

        val partialBal = res.installmentBalanceFor(2L)!!
        assertEquals(200_000L, partialBal.txSumHalalas)
        assertEquals(200_000L, partialBal.effectiveCollectedHalalas)
        assertEquals(300_000L, partialBal.remainingHalalas)
        assertEquals(300_000L, partialBal.canonicalClaim!!.effectiveRemainingHalalas)
        assertTrue(partialBal.canonicalClaim.hasAmountMismatch)
        assertEquals(1_000_000L, res.portfolioSummary.scheduledRentExpectedHalalas)
        assertEquals(700_000L, res.portfolioSummary.scheduledRentCollectedHalalas)
        assertEquals(300_000L, res.portfolioSummary.scheduledRentRemainingHalalas)
    }

    @Test
    fun `fully represented PAID payment in V14 is NOT double-counted with V14 slices`() {
        val inst = installment(id = 1L, expectedHalalas = 500_000L, collectedHalalas = 0L)
        val paidPay = payment(id = 201L, amount = 5000.0, status = PaymentStatus.PAID, installmentId = 1L)
        val v14Tx = tx(id = 1L, key = "LEGACY_TX_201", installmentId = 1L, legacyPaymentId = 201L, amountHalalas = 500_000L)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(paidPay),
            transactions = listOf(v14Tx)
        )

        val bal = res.installmentBalanceFor(1L)!!
        assertEquals(500_000L, bal.txSumHalalas)
        assertEquals(0L, bal.unrepresentedPaidHalalas)
        assertEquals(500_000L, bal.effectiveCollectedHalalas)
        assertEquals(0L, bal.remainingHalalas)
        assertEquals(500_000L, res.portfolioSummary.scheduledRentCollectedHalalas)
    }

    @Test
    fun `unrepresented PAID payment counts once when absent from V14 and respects max with collectedHalalas`() {
        val inst1 = installment(id = 1L, expectedHalalas = 500_000L, collectedHalalas = 0L, legacyPaymentId = 301L)
        val unrepresentedPaid = payment(id = 301L, amount = 3000.0, status = PaymentStatus.PAID, installmentId = 1L)

        val inst2 = installment(id = 2L, expectedHalalas = 500_000L, collectedHalalas = 400_000L)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst1, inst2),
            payments = listOf(unrepresentedPaid),
            transactions = emptyList()
        )

        val bal1 = res.installmentBalanceFor(1L)!!
        assertEquals(0L, bal1.txSumHalalas)
        assertEquals(300_000L, bal1.unrepresentedPaidHalalas)
        assertEquals(300_000L, bal1.effectiveCollectedHalalas)
        assertEquals(200_000L, bal1.remainingHalalas)

        val bal2 = res.installmentBalanceFor(2L)!!
        assertEquals(400_000L, bal2.effectiveCollectedHalalas)
        assertEquals(100_000L, bal2.remainingHalalas)
    }

    @Test
    fun `multiple ALLOCATED slices on same installment sum accurately without duplication`() {
        val inst = installment(id = 5L, expectedHalalas = 600_000L, collectedHalalas = 150_000L)
        val s1 = tx(id = 1L, key = "TX_5_A", installmentId = 5L, legacyPaymentId = 50L, amountHalalas = 150_000L)
        val s2 = tx(id = 2L, key = "TX_5_B", installmentId = 5L, legacyPaymentId = 51L, amountHalalas = 200_000L)
        val s3 = tx(id = 3L, key = "TX_5_C", installmentId = 5L, legacyPaymentId = 52L, amountHalalas = 100_000L)
        val duplicateS1 = s1.copy()

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = emptyList(),
            transactions = listOf(s1, s2, s3, duplicateS1)
        )

        val bal = res.installmentBalanceFor(5L)!!
        assertEquals(3, bal.allocatedTransactions.size)
        assertEquals(450_000L, bal.txSumHalalas)
        assertEquals(450_000L, bal.effectiveCollectedHalalas)
        assertEquals(150_000L, bal.remainingHalalas)
    }

    @Test
    fun `REVERSED slices or REVERSED payments and PENDING_REVIEW installments do not count as valid collection`() {
        val instRev = installment(id = 1L, expectedHalalas = 500_000L, collectedHalalas = 0L)
        val revTx = tx(id = 1L, key = "LEGACY_TX_401", installmentId = 1L, legacyPaymentId = 401L, amountHalalas = 500_000L, status = CollectionAllocationStatus.REVERSED)
        val stalePaid = payment(id = 401L, amount = 5000.0, status = PaymentStatus.PAID, installmentId = 1L)

        val instPendingReview = installment(
            id = 2L,
            expectedHalalas = 500_000L,
            collectedHalalas = 500_000L,
            approvalState = InstallmentApprovalState.PENDING_REVIEW
        )
        val pendingReviewTx = tx(id = 2L, key = "LEGACY_TX_402", installmentId = 2L, legacyPaymentId = 402L, amountHalalas = 500_000L)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(instRev, instPendingReview),
            payments = listOf(stalePaid),
            transactions = listOf(revTx, pendingReviewTx)
        )

        val b1 = res.installmentBalanceFor(1L)!!
        assertEquals(0L, b1.txSumHalalas)
        assertEquals(0L, b1.unrepresentedPaidHalalas)
        assertEquals(0L, b1.effectiveCollectedHalalas)
        assertEquals(500_000L, b1.remainingHalalas)
        assertTrue(b1.hasReversedSliceOrPayment)

        val b2 = res.installmentBalanceFor(2L)!!
        assertTrue(b2.isPendingReview)
        assertEquals(0L, b2.effectiveCollectedHalalas)
        assertEquals(0L, b2.remainingHalalas)
        assertEquals(500_000L, b2.pendingReviewHeldHalalas)
        assertEquals(0L, res.portfolioSummary.scheduledRentCollectedHalalas)
        assertEquals(500_000L, res.portfolioSummary.pendingReviewHeldHalalas)
    }

    @Test
    fun `multiple open claims on same installment pick deterministic canonical claim regardless of input order`() {
        val inst = installment(id = 7L, expectedHalalas = 500_000L, collectedHalalas = 200_000L, legacyPaymentId = 700L)
        val exactMatchingRemainder = payment(
            id = 701L,
            amount = 3000.0,
            status = PaymentStatus.PENDING,
            category = PaymentCategory.DEBT,
            installmentId = 7L
        )
        val staleOriginalClaim = payment(
            id = 700L,
            amount = 5000.0,
            status = PaymentStatus.OVERDUE,
            category = PaymentCategory.RENT,
            installmentId = 7L
        )
        val duplicateExtraClaim = payment(
            id = 702L,
            amount = 5000.0,
            status = PaymentStatus.PENDING,
            category = PaymentCategory.RENT,
            installmentId = 7L
        )

        val resOrderA = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(staleOriginalClaim, duplicateExtraClaim, exactMatchingRemainder),
            transactions = emptyList()
        )
        val resOrderB = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(exactMatchingRemainder, duplicateExtraClaim, staleOriginalClaim),
            transactions = emptyList()
        )

        val balA = resOrderA.installmentBalanceFor(7L)!!
        val balB = resOrderB.installmentBalanceFor(7L)!!

        assertTrue(balA.hasClaimConflict)
        assertEquals(701L, balA.canonicalClaim!!.payment.id)
        assertEquals(701L, balB.canonicalClaim!!.payment.id)
        assertEquals(300_000L, balA.canonicalClaim.effectiveRemainingHalalas)
        assertEquals(2, balA.conflictDisplayOnlyClaims.size)
        balA.conflictDisplayOnlyClaims.forEach { conflict ->
            assertTrue(conflict.isDisplayOnlyConflict)
            assertFalse(conflict.isCanonical)
            assertEquals(ClaimObligationGroup.RENT_SCHEDULE_CONFLICT_DISPLAY_ONLY, conflict.obligationGroup)
            assertEquals(0L, conflict.effectiveRemainingHalalas)
            assertEquals(0L, conflict.effectiveExpectedHalalas)
            assertEquals(701L, conflict.canonicalClaimId)
        }
        // Obligation is counted once at installment level (300,000 remaining, not 300k + 500k + 500k)
        assertEquals(500_000L, resOrderA.portfolioSummary.scheduledRentExpectedHalalas)
        assertEquals(300_000L, resOrderA.portfolioSummary.scheduledRentRemainingHalalas)
        assertEquals(1, resOrderA.portfolioSummary.conflictedInstallmentsCount)
        assertEquals(2, resOrderA.portfolioSummary.conflictDisplayOnlyClaimsCount)
    }

    @Test
    fun `standalone fees security deposits and standalone DEBT stay isolated from rent schedules`() {
        val rentInst = installment(id = 1L, expectedHalalas = 400_000L, collectedHalalas = 0L)
        val brokerage = payment(id = 801L, amount = 500.0, status = PaymentStatus.PENDING, category = PaymentCategory.BROKERAGE_FEE)
        val deposit = payment(id = 802L, amount = 1000.0, status = PaymentStatus.PAID, category = PaymentCategory.SECURITY_DEPOSIT)
        val standaloneDebt = payment(
            id = 803L,
            amount = 750.0,
            status = PaymentStatus.OVERDUE,
            category = PaymentCategory.DEBT,
            scheduleId = null,
            installmentId = null
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(rentInst),
            payments = listOf(brokerage, deposit, standaloneDebt),
            transactions = emptyList()
        )

        assertEquals(400_000L, res.portfolioSummary.scheduledRentExpectedHalalas)
        assertEquals(400_000L, res.portfolioSummary.scheduledRentRemainingHalalas)
        assertEquals(2, res.standaloneFeeAndDepositObligations.size)
        assertEquals(150_000L, res.portfolioSummary.standaloneFeeExpectedHalalas)
        assertEquals(100_000L, res.portfolioSummary.standaloneFeeCollectedHalalas)
        assertEquals(50_000L, res.portfolioSummary.standaloneFeeRemainingHalalas)

        assertEquals(1, res.standaloneDebtObligations.size)
        assertEquals(75_000L, res.portfolioSummary.standaloneDebtExpectedHalalas)
        assertEquals(75_000L, res.portfolioSummary.standaloneDebtRemainingHalalas)
    }

    @Test
    fun `unallocated credits delegate to CashCreditProofResolver and exclude NEEDS_MANUAL_REVIEW`() {
        val eligibleParent = payment(id = 901L, amount = 2500.0, status = PaymentStatus.PAID, category = PaymentCategory.RENT)
        val reviewParent = payment(id = 902L, amount = 3000.0, status = PaymentStatus.PAID, category = PaymentCategory.RENT, sourceSystem = "MICROSOFT_TODO")
        val legalDisputedParent = payment(id = 903L, amount = 1500.0, status = PaymentStatus.PAID, category = PaymentCategory.RENT)

        val eligibleTx = tx(id = 1L, key = "LEGACY_TX_901", legacyPaymentId = 901L, amountHalalas = 250_000L, status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL)
        val todoTx = tx(id = 2L, key = "LEGACY_TX_902", legacyPaymentId = 902L, amountHalalas = 300_000L, status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL)
        val reviewStatusTx = tx(id = 3L, key = "LEGACY_TX_903", legacyPaymentId = 903L, amountHalalas = 150_000L, status = CollectionAllocationStatus.UNALLOCATED_REVIEW)

        val openDispute = LegalActionEntity(id = 1L, tenantId = 10L, linkedPaymentIdsJoined = "903", status = LegalActionStatus.OPEN.name)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = emptyList(),
            payments = listOf(eligibleParent, reviewParent, legalDisputedParent),
            transactions = listOf(eligibleTx, todoTx, reviewStatusTx),
            legalActions = listOf(openDispute)
        )

        assertEquals(250_000L, res.portfolioSummary.eligibleUnallocatedCreditHalalas)
        assertEquals(450_000L, res.portfolioSummary.manualReviewUnallocatedCreditHalalas)
        assertEquals(1, res.creditProofResult.eligibleAssessments.size)
        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, res.creditProofResult.eligibleAssessments.single().status)
        assertEquals(2, res.creditProofResult.manualReviewAssessments.size)
        // Unallocated V14-represented RENT payments must NOT also inflate unscheduledRentCollectedHalalas
        assertEquals(0L, res.portfolioSummary.unscheduledRentCollectedHalalas)
    }

    @Test
    fun `zero negative invalid amounts and Long overflow are safely handled without wraparound`() {
        val negInst = installment(id = 1L, expectedHalalas = -500L, collectedHalalas = -100L)
        val largeInst1 = installment(id = 2L, expectedHalalas = Long.MAX_VALUE - 10L, collectedHalalas = 0L)
        val largeInst2 = installment(id = 3L, expectedHalalas = 1_000L, collectedHalalas = 0L)
        val negTx = tx(id = 1L, key = "ZERO_TX", installmentId = 1L, amountHalalas = -50_000L)
        val invalidPay = payment(id = 950L, amount = Double.NaN, status = PaymentStatus.PENDING, installmentId = 1L)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(negInst, largeInst1, largeInst2),
            payments = listOf(invalidPay),
            transactions = listOf(negTx)
        )

        val bNeg = res.installmentBalanceFor(1L)!!
        assertEquals(0L, bNeg.expectedHalalas)
        assertEquals(0L, bNeg.effectiveCollectedHalalas)
        assertEquals(0L, bNeg.remainingHalalas)
        assertTrue(bNeg.hasDataAnomaly)
        assertTrue(bNeg.canonicalClaim!!.hasDataAnomaly)

        // Saturated at Long.MAX_VALUE instead of wrapping to negative!
        assertEquals(Long.MAX_VALUE, res.portfolioSummary.scheduledRentExpectedHalalas)
        assertEquals(Long.MAX_VALUE, res.portfolioSummary.scheduledRentRemainingHalalas)
    }

    @Test
    fun `detects amount mismatch and handles missing or orphan data cleanly`() {
        val inst = installment(id = 1L, expectedHalalas = 500_000L, collectedHalalas = 100_000L, legacyPaymentId = 999L)
        val txPartial = tx(id = 1L, key = "PARTIAL_1", installmentId = 1L, amountHalalas = 300_000L)
        val unlinkedPending = payment(id = 960L, amount = 1200.0, status = PaymentStatus.PENDING, scheduleId = null, installmentId = null)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(unlinkedPending),
            transactions = listOf(txPartial)
        )

        val bal = res.installmentBalanceFor(1L)!!
        assertTrue(bal.hasAmountMismatch)
        assertEquals(300_000L, bal.effectiveCollectedHalalas)
        assertEquals(200_000L, bal.remainingHalalas)

        val orphanClaim = res.claimBalanceFor(960L)!!
        assertNotNull(orphanClaim)
        assertEquals(ClaimObligationGroup.UNSCHEDULED_RENT_CLAIM, orphanClaim.obligationGroup)
        assertEquals(120_000L, orphanClaim.effectiveRemainingHalalas)
        assertEquals(120_000L, res.portfolioSummary.unscheduledRentRemainingHalalas)
    }

    @Test
    fun `partial V14 representation 600 ALLOCATED plus 400 unrepresented equals 1000 effective collected`() {
        val inst = installment(id = 1L, expectedHalalas = 100_000L, collectedHalalas = 60_000L)
        val paidPay = payment(id = 1001L, amount = 1000.0, status = PaymentStatus.PAID, installmentId = 1L)
        val partialSlice = tx(
            id = 1L,
            key = "UNIFIED_TX_1001_RENT",
            installmentId = 1L,
            legacyPaymentId = 1001L,
            amountHalalas = 60_000L,
            status = CollectionAllocationStatus.ALLOCATED
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(paidPay),
            transactions = listOf(partialSlice)
        )

        val bal = res.installmentBalanceFor(1L)!!
        assertEquals(60_000L, bal.txSumHalalas)
        assertEquals(40_000L, bal.unrepresentedPaidHalalas)
        assertEquals(100_000L, bal.effectiveCollectedHalalas)
        assertEquals(0L, bal.remainingHalalas)
        assertFalse(bal.hasAmountMismatch)
        assertEquals(100_000L, res.portfolioSummary.scheduledRentCollectedHalalas)
        assertEquals(0L, res.portfolioSummary.scheduledRentRemainingHalalas)

        val claim = res.claimBalanceFor(1001L)!!
        assertEquals(LedgerRepresentationState.PARTIAL, claim.ledgerRepresentationState)
        assertEquals(100_000L, claim.effectiveCollectedHalalas)
    }

    @Test
    fun `partial V14 with REVERSED slice 600 ALLOCATED plus 400 REVERSED does NOT compensate reversed portion`() {
        val inst = installment(id = 1L, expectedHalalas = 100_000L, collectedHalalas = 0L)
        val paidPay = payment(id = 1002L, amount = 1000.0, status = PaymentStatus.PAID, installmentId = 1L)
        val activeSlice = tx(
            id = 1L,
            key = "UNIFIED_TX_1002_RENT",
            installmentId = 1L,
            legacyPaymentId = 1002L,
            amountHalalas = 60_000L,
            status = CollectionAllocationStatus.ALLOCATED
        )
        val reversedSlice = tx(
            id = 2L,
            key = "UNIFIED_TX_1002_REV",
            installmentId = 1L,
            legacyPaymentId = 1002L,
            amountHalalas = 40_000L,
            status = CollectionAllocationStatus.REVERSED
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(paidPay),
            transactions = listOf(activeSlice, reversedSlice)
        )

        val bal = res.installmentBalanceFor(1L)!!
        assertEquals(60_000L, bal.txSumHalalas)
        assertEquals(0L, bal.unrepresentedPaidHalalas)
        assertEquals(60_000L, bal.effectiveCollectedHalalas)
        assertEquals(40_000L, bal.remainingHalalas)
        assertTrue(bal.hasReversedSliceOrPayment)

        val claim = res.claimBalanceFor(1002L)!!
        assertEquals(LedgerRepresentationState.PARTIAL, claim.ledgerRepresentationState)
        assertEquals(60_000L, claim.effectiveCollectedHalalas)
    }

    @Test
    fun `split representation 600 ALLOCATED plus 400 UNALLOCATED_HISTORICAL is FULL without double counting`() {
        val inst = installment(id = 1L, expectedHalalas = 100_000L, collectedHalalas = 0L)
        val paidPay = payment(id = 1003L, amount = 1000.0, status = PaymentStatus.PAID, installmentId = 1L)
        val allocatedSlice = tx(
            id = 1L,
            key = "UNIFIED_TX_1003_RENT",
            installmentId = 1L,
            legacyPaymentId = 1003L,
            amountHalalas = 60_000L,
            status = CollectionAllocationStatus.ALLOCATED,
            notes = "[CREDIT_ROOT=LEGACY_TX_1003|ORIG_H=100000]"
        )
        val unallocSlice = tx(
            id = 2L,
            key = "UNIFIED_TX_1003_UNALLOC_0",
            installmentId = null,
            legacyPaymentId = 1003L,
            amountHalalas = 40_000L,
            status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL,
            notes = "[CREDIT_ROOT=LEGACY_TX_1003|ORIG_H=100000]"
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(paidPay),
            transactions = listOf(allocatedSlice, unallocSlice)
        )

        val bal = res.installmentBalanceFor(1L)!!
        assertEquals(60_000L, bal.txSumHalalas)
        assertEquals(0L, bal.unrepresentedPaidHalalas)
        assertEquals(60_000L, bal.effectiveCollectedHalalas)
        assertEquals(40_000L, bal.remainingHalalas)

        val claim = res.claimBalanceFor(1003L)!!
        assertEquals(LedgerRepresentationState.FULL, claim.ledgerRepresentationState)
        assertEquals(60_000L, res.portfolioSummary.scheduledRentCollectedHalalas)
        assertEquals(40_000L, res.portfolioSummary.eligibleUnallocatedCreditHalalas)
        assertEquals(0L, res.portfolioSummary.unscheduledRentCollectedHalalas)
    }

    @Test
    fun `OVER_REPRESENTED 1200 in ledger against 1000 receipt flags mismatch without adding unrepresented cash`() {
        val inst = installment(id = 1L, expectedHalalas = 100_000L, collectedHalalas = 120_000L)
        val paidPay = payment(id = 1004L, amount = 1000.0, status = PaymentStatus.PAID, installmentId = 1L)
        val slice1 = tx(id = 1L, key = "TX_OVER_1", installmentId = 1L, legacyPaymentId = 1004L, amountHalalas = 60_000L)
        val slice2 = tx(id = 2L, key = "TX_OVER_2", installmentId = 1L, legacyPaymentId = 1004L, amountHalalas = 60_000L)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(paidPay),
            transactions = listOf(slice1, slice2)
        )

        val bal = res.installmentBalanceFor(1L)!!
        assertEquals(120_000L, bal.txSumHalalas)
        assertEquals(0L, bal.unrepresentedPaidHalalas)
        assertEquals(120_000L, bal.effectiveCollectedHalalas)
        assertTrue(bal.hasAmountMismatch)
        assertTrue(bal.hasDataAnomaly)
        assertTrue(bal.anomalyReasons.contains("LEDGER_OVER_REPRESENTED_PAYMENT_1004"))

        val claim = res.claimBalanceFor(1004L)!!
        assertEquals(LedgerRepresentationState.OVER_REPRESENTED, claim.ledgerRepresentationState)
        assertTrue(claim.hasAmountMismatch)
    }

    @Test
    fun `AMOUNT_MISMATCH direct LEGACY_TX mirror flags mismatch and never guesses missing difference`() {
        val inst = installment(id = 1L, expectedHalalas = 100_000L, collectedHalalas = 60_000L)
        val paidPay = payment(id = 1005L, amount = 1000.0, status = PaymentStatus.PAID, installmentId = 1L)
        val mismatchLegacyTx = tx(
            id = 1L,
            key = "LEGACY_TX_1005",
            installmentId = 1L,
            legacyPaymentId = 1005L,
            amountHalalas = 60_000L,
            status = CollectionAllocationStatus.ALLOCATED
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(paidPay),
            transactions = listOf(mismatchLegacyTx)
        )

        val bal = res.installmentBalanceFor(1L)!!
        assertEquals(60_000L, bal.txSumHalalas)
        assertEquals(0L, bal.unrepresentedPaidHalalas)
        assertEquals(60_000L, bal.effectiveCollectedHalalas)
        assertEquals(40_000L, bal.remainingHalalas)
        assertTrue(bal.hasAmountMismatch)
        assertTrue(bal.hasDataAnomaly)
        assertTrue(bal.anomalyReasons.contains("LEDGER_AMOUNT_MISMATCH_PAYMENT_1005"))

        val claim = res.claimBalanceFor(1005L)!!
        assertEquals(LedgerRepresentationState.AMOUNT_MISMATCH, claim.ledgerRepresentationState)
        assertTrue(claim.hasAmountMismatch)
    }

    @Test
    fun `unlinked payment with ALLOCATED slice owned by installment does NOT double count in unscheduledRentCollectedHalalas`() {
        val inst = installment(id = 1L, expectedHalalas = 100_000L, collectedHalalas = 0L, legacyPaymentId = null)
        val unlinkedPaid = payment(
            id = 1006L,
            amount = 1000.0,
            status = PaymentStatus.PAID,
            category = PaymentCategory.RENT,
            installmentId = null,
            scheduleId = null
        )
        val ownedAllocatedSlice = tx(
            id = 1L,
            key = "TX_OWNED_1006",
            installmentId = 1L,
            legacyPaymentId = 1006L,
            amountHalalas = 100_000L,
            status = CollectionAllocationStatus.ALLOCATED
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(unlinkedPaid),
            transactions = listOf(ownedAllocatedSlice)
        )

        assertEquals(100_000L, res.portfolioSummary.scheduledRentCollectedHalalas)
        assertEquals(0L, res.portfolioSummary.scheduledRentRemainingHalalas)
        assertEquals(0L, res.portfolioSummary.unscheduledRentCollectedHalalas)
        assertEquals(0L, res.portfolioSummary.unscheduledRentExpectedHalalas)

        val claim = res.claimBalanceFor(1006L)!!
        assertEquals(0L, claim.effectiveCollectedHalalas)
        assertEquals(LedgerRepresentationState.FULL, claim.ledgerRepresentationState)
    }

    @Test
    fun `canonicalClaim prioritizes RENT over BROKERAGE_FEE even when BROKERAGE_FEE matches remaining amount`() {
        val inst = installment(id = 7L, expectedHalalas = 500_000L, collectedHalalas = 200_000L)
        val feeClaimMatchingRemainder = payment(
            id = 1007L,
            amount = 3000.0,
            status = PaymentStatus.PENDING,
            category = PaymentCategory.BROKERAGE_FEE,
            installmentId = 7L
        )
        val rentClaim = payment(
            id = 1008L,
            amount = 5000.0,
            status = PaymentStatus.OVERDUE,
            category = PaymentCategory.RENT,
            installmentId = 7L
        )

        val resOrderA = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(feeClaimMatchingRemainder, rentClaim),
            transactions = emptyList()
        )
        val resOrderB = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(rentClaim, feeClaimMatchingRemainder),
            transactions = emptyList()
        )

        val balA = resOrderA.installmentBalanceFor(7L)!!
        val balB = resOrderB.installmentBalanceFor(7L)!!
        assertEquals(1008L, balA.canonicalClaim!!.payment.id)
        assertEquals(1008L, balB.canonicalClaim!!.payment.id)
        assertEquals(300_000L, balA.canonicalClaim.effectiveRemainingHalalas)
        assertEquals(1, balA.conflictDisplayOnlyClaims.size)
        val conflict = balA.conflictDisplayOnlyClaims.single()
        assertEquals(1007L, conflict.payment.id)
        assertEquals(ClaimObligationGroup.RENT_SCHEDULE_CONFLICT_DISPLAY_ONLY, conflict.obligationGroup)
        assertEquals(0L, conflict.effectiveExpectedHalalas)
        assertEquals(0L, conflict.effectiveRemainingHalalas)
        assertTrue(conflict.isDisplayOnlyConflict)
        assertEquals(300_000L, resOrderA.portfolioSummary.scheduledRentRemainingHalalas)
    }

    @Test
    fun `CANCELLED installment does NOT swallow open payment when valid active installment exists`() {
        val cancelledInst = installment(
            id = 1L,
            expectedHalalas = 500_000L,
            collectedHalalas = 0L,
            status = InstallmentStatus.CANCELLED,
            legacyPaymentId = 1009L
        )
        val activeInst = installment(
            id = 2L,
            expectedHalalas = 500_000L,
            collectedHalalas = 0L,
            status = InstallmentStatus.DUE,
            approvalState = InstallmentApprovalState.CONFIRMED,
            legacyPaymentId = 1009L
        )
        val openClaim = payment(
            id = 1009L,
            amount = 5000.0,
            status = PaymentStatus.PENDING,
            category = PaymentCategory.RENT,
            installmentId = 2L
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(cancelledInst, activeInst),
            payments = listOf(openClaim),
            transactions = emptyList()
        )

        val cancelledBal = res.installmentBalanceFor(1L)!!
        assertNull(cancelledBal.canonicalClaim)

        val activeBal = res.installmentBalanceFor(2L)!!
        assertNotNull(activeBal.canonicalClaim)
        assertEquals(1009L, activeBal.canonicalClaim!!.payment.id)
        assertEquals(500_000L, activeBal.remainingHalalas)

        val claim = res.claimBalanceFor(1009L)!!
        assertEquals(ClaimObligationGroup.RENT_SCHEDULE_CANONICAL, claim.obligationGroup)
        assertEquals(2L, claim.linkedInstallmentId)
        assertEquals(500_000L, res.portfolioSummary.scheduledRentRemainingHalalas)
    }

    @Test
    fun `Long overflow is explicitly flagged as anomaly rather than silent saturation`() {
        val inst = installment(id = 1L, expectedHalalas = Long.MAX_VALUE, collectedHalalas = 0L)
        val openClaimOnOverflowInst = payment(
            id = 1099L,
            amount = 1000.0,
            status = PaymentStatus.PENDING,
            installmentId = 1L
        )
        val sliceA = tx(id = 1L, key = "BIG_A", installmentId = 1L, amountHalalas = Long.MAX_VALUE - 500L)
        val sliceB = tx(id = 2L, key = "BIG_B", installmentId = 1L, amountHalalas = 2_000L)
        val secondInst = installment(id = 2L, expectedHalalas = 10_000L, collectedHalalas = 0L)

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst, secondInst),
            payments = listOf(openClaimOnOverflowInst),
            transactions = listOf(sliceA, sliceB)
        )

        val bal1 = res.installmentBalanceFor(1L)!!
        assertTrue(bal1.hasArithmeticOverflow)
        assertTrue(bal1.hasDataAnomaly)
        assertTrue(bal1.anomalyReasons.contains("ARITHMETIC_OVERFLOW_SATURATED"))
        assertEquals(Long.MAX_VALUE, bal1.txSumHalalas)
        assertEquals(0L, bal1.remainingHalalas)

        val canonical = bal1.canonicalClaim!!
        assertTrue(canonical.hasArithmeticOverflow)
        assertTrue(canonical.hasDataAnomaly)
        assertTrue(canonical.anomalyReasons.contains("ARITHMETIC_OVERFLOW_SATURATED"))

        assertTrue(res.portfolioSummary.hasArithmeticOverflow)
        assertTrue(res.portfolioSummary.hasDataAnomaly)
        assertTrue(res.portfolioSummary.anomalyReasons.contains("ARITHMETIC_OVERFLOW_SATURATED"))
        assertEquals(Long.MAX_VALUE, res.portfolioSummary.scheduledRentExpectedHalalas)
    }

    @Test
    fun `rejects BigDecimal and payment amounts exceeding 2 decimal places such as 100_125 without silent rounding`() {
        assertNull(PaymentClaimBalanceResolver.toValidPositiveHalalasOrNull(BigDecimal("100.125")))
        assertNull(PaymentClaimBalanceResolver.toValidNonNegativeHalalasOrNull(BigDecimal("100.125")))
        assertNull(PaymentClaimBalanceResolver.toValidPositiveHalalasOrNull(BigDecimal("100.12500")))
        assertNull(PaymentClaimBalanceResolver.toValidNonNegativeHalalasOrNull(BigDecimal("100.12500")))
        assertEquals(10_012L, PaymentClaimBalanceResolver.toValidPositiveHalalasOrNull(BigDecimal("100.12")))
        assertEquals(10_012L, PaymentClaimBalanceResolver.toValidPositiveHalalasOrNull(BigDecimal("100.1200")))
        assertEquals(10_012L, PaymentClaimBalanceResolver.toValidNonNegativeHalalasOrNull(BigDecimal("100.1200")))

        val inst = installment(id = 1L, expectedHalalas = 10_012L, collectedHalalas = 0L)
        val subHalalaPaid = payment(
            id = 1010L,
            amount = 100.125,
            status = PaymentStatus.PAID,
            installmentId = 1L
        )
        val subHalalaPending = payment(
            id = 1011L,
            amount = 100.125,
            status = PaymentStatus.PENDING,
            installmentId = null,
            scheduleId = null
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst),
            payments = listOf(subHalalaPaid, subHalalaPending),
            transactions = emptyList()
        )

        val instBal = res.installmentBalanceFor(1L)!!
        assertEquals(0L, instBal.unrepresentedPaidHalalas)
        assertEquals(0L, instBal.effectiveCollectedHalalas)
        assertTrue(instBal.hasDataAnomaly)
        assertTrue(instBal.anomalyReasons.contains("INVALID_PAID_PAYMENT_AMOUNT_1010"))

        val paidClaim = res.claimBalanceFor(1010L)!!
        assertEquals(0L, paidClaim.recordedAmountHalalas)
        assertEquals(0L, paidClaim.effectiveCollectedHalalas)
        assertTrue(paidClaim.hasDataAnomaly)
        assertTrue(paidClaim.anomalyReasons.contains("INVALID_PAYMENT_AMOUNT"))

        val pendingClaim = res.claimBalanceFor(1011L)!!
        assertEquals(0L, pendingClaim.recordedAmountHalalas)
        assertEquals(0L, pendingClaim.effectiveRemainingHalalas)
        assertTrue(pendingClaim.hasDataAnomaly)
        assertTrue(pendingClaim.anomalyReasons.contains("INVALID_PAYMENT_AMOUNT"))
    }

    @Test
    fun `Pass 2 matches unlinked rent claims using TimeZone_getDefault rather than hardcoded Asia_Riyadh and restores timezone in try_finally`() {
        val originalTz = TimeZone.getDefault()
        try {
            val utcTz = TimeZone.getTimeZone("UTC")
            fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
                GregorianCalendar(utcTz, Locale.US).apply {
                    clear()
                    set(year, month - 1, day, hour, minute, 0)
                }.timeInMillis

            // Switch device default timezone to America/Los_Angeles (UTC-8)
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))

            // 2026-03-01 12:00 UTC => 2026-03-01 04:00 LA (March 1) | 2026-03-01 15:00 Riyadh (March 1)
            val noonUtc = utcMillis(2026, 3, 1, 12, 0)
            // 2026-03-01 21:30 UTC => 2026-03-01 13:30 LA (March 1!) | 2026-03-02 00:30 Riyadh (March 2!)
            val sameDayLaNextDayRiyadh = utcMillis(2026, 3, 1, 21, 30)
            // 2026-03-02 12:00 UTC => 2026-03-02 04:00 LA (March 2) | 2026-03-02 15:00 Riyadh (March 2!)
            val nextDayLaSameDayRiyadh = utcMillis(2026, 3, 2, 12, 0)

            val inst = installment(
                id = 50L,
                expectedHalalas = 500_000L,
                collectedHalalas = 0L,
                tenantId = 10L,
                scheduleId = 1L,
                dueDateMillis = noonUtc
            )
            val matchingLocalDayPay = payment(
                id = 1012L,
                amount = 5000.0,
                status = PaymentStatus.PAID,
                category = PaymentCategory.RENT,
                tenantId = 10L,
                scheduleId = 1L,
                installmentId = null,
                dueDateMillis = sameDayLaNextDayRiyadh
            )

            // Same Riyadh date (March 2) as matchingLocalDayPay if Riyadh were hardcoded, but NOT same LA date as noonUtc
            val instOther = installment(
                id = 51L,
                expectedHalalas = 300_000L,
                collectedHalalas = 0L,
                tenantId = 20L,
                scheduleId = 2L,
                dueDateMillis = nextDayLaSameDayRiyadh
            )
            val wrongLaDaySameRiyadhDayPay = payment(
                id = 1013L,
                amount = 3000.0,
                status = PaymentStatus.PAID,
                category = PaymentCategory.RENT,
                tenantId = 20L,
                scheduleId = 2L,
                installmentId = null,
                dueDateMillis = sameDayLaNextDayRiyadh
            )

            val res = PaymentClaimBalanceResolver.resolve(
                installments = listOf(inst, instOther),
                payments = listOf(matchingLocalDayPay, wrongLaDaySameRiyadhDayPay),
                transactions = emptyList()
            )

            // Matches inst 50 because both fall on 2026-03-01 in TimeZone.getDefault() (LA)
            val bal50 = res.installmentBalanceFor(50L)!!
            assertEquals(500_000L, bal50.unrepresentedPaidHalalas)
            assertEquals(500_000L, bal50.effectiveCollectedHalalas)
            assertEquals(50L, res.claimBalanceFor(1012L)!!.linkedInstallmentId)

            // Does NOT match inst 51 because 2026-03-02 != 2026-03-01 in TimeZone.getDefault() (LA)
            val bal51 = res.installmentBalanceFor(51L)!!
            assertEquals(0L, bal51.unrepresentedPaidHalalas)
            assertEquals(0L, bal51.effectiveCollectedHalalas)
            assertEquals(ClaimObligationGroup.UNSCHEDULED_RENT_CLAIM, res.claimBalanceFor(1013L)!!.obligationGroup)
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun `ALLOCATED slice on CANCELLED installment is NOT silently dropped or double counted and flags anomaly`() {
        val cancelledInst = installment(
            id = 1L,
            expectedHalalas = 100_000L,
            collectedHalalas = 0L,
            status = InstallmentStatus.CANCELLED
        )
        val unlinkedPaid = payment(
            id = 2001L,
            amount = 1000.0,
            status = PaymentStatus.PAID,
            category = PaymentCategory.RENT,
            installmentId = null,
            scheduleId = null
        )
        val sliceOnCancelled = tx(
            id = 1L,
            key = "TX_ON_CANCELLED_2001",
            installmentId = 1L,
            legacyPaymentId = 2001L,
            amountHalalas = 100_000L,
            status = CollectionAllocationStatus.ALLOCATED
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = listOf(cancelledInst),
            payments = listOf(unlinkedPaid),
            transactions = listOf(sliceOnCancelled)
        )

        val cancelledBal = res.installmentBalanceFor(1L)!!
        assertEquals(0L, cancelledBal.effectiveCollectedHalalas)
        assertTrue(cancelledBal.hasDataAnomaly)
        assertTrue(cancelledBal.anomalyReasons.contains("ALLOCATED_TX_ON_CANCELLED_INSTALLMENT"))

        // Never counted on cancelled installment, never silently dropped, and counted once in unscheduled
        assertEquals(0L, res.portfolioSummary.scheduledRentCollectedHalalas)
        assertEquals(100_000L, res.portfolioSummary.unscheduledRentCollectedHalalas)
        assertTrue(res.portfolioSummary.hasDataAnomaly)

        val claim = res.claimBalanceFor(2001L)!!
        assertEquals(100_000L, claim.effectiveCollectedHalalas)
        assertTrue(claim.hasDataAnomaly)
        assertTrue(claim.anomalyReasons.contains("ALLOCATED_TX_ON_CANCELLED_INSTALLMENT"))
    }

    @Test
    fun `single payment split across two installments plus unrepresented remainder never double counts`() {
        val inst1 = installment(id = 1L, expectedHalalas = 60_000L, collectedHalalas = 40_000L)
        val inst2 = installment(id = 2L, expectedHalalas = 40_000L, collectedHalalas = 40_000L)
        val slice1 = tx(
            id = 1L,
            key = "UNIFIED_TX_2002_I1",
            installmentId = 1L,
            legacyPaymentId = 2002L,
            amountHalalas = 40_000L
        )
        val slice2 = tx(
            id = 2L,
            key = "UNIFIED_TX_2002_I2",
            installmentId = 2L,
            legacyPaymentId = 2002L,
            amountHalalas = 40_000L
        )

        // Variant A: linked to inst1 -> 40k + 20k on inst1, 40k on inst2, 0 unscheduled
        val linkedPay = payment(id = 2002L, amount = 1000.0, status = PaymentStatus.PAID, installmentId = 1L)
        val resLinked = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst1, inst2),
            payments = listOf(linkedPay),
            transactions = listOf(slice1, slice2)
        )
        val bal1 = resLinked.installmentBalanceFor(1L)!!
        val bal2 = resLinked.installmentBalanceFor(2L)!!
        assertEquals(40_000L, bal1.txSumHalalas)
        assertEquals(20_000L, bal1.unrepresentedPaidHalalas)
        assertEquals(60_000L, bal1.effectiveCollectedHalalas)
        assertEquals(40_000L, bal2.txSumHalalas)
        assertEquals(0L, bal2.unrepresentedPaidHalalas)
        assertEquals(40_000L, bal2.effectiveCollectedHalalas)
        assertEquals(100_000L, resLinked.portfolioSummary.scheduledRentCollectedHalalas)
        assertEquals(0L, resLinked.portfolioSummary.unscheduledRentCollectedHalalas)

        // Variant B: unlinked payment -> 40k on inst1 + 40k on inst2 = 80k scheduled, and only 20k unscheduled
        val unlinkedPay = payment(
            id = 2002L,
            amount = 1000.0,
            status = PaymentStatus.PAID,
            installmentId = null,
            scheduleId = null
        )
        val resUnlinked = PaymentClaimBalanceResolver.resolve(
            installments = listOf(inst1, inst2),
            payments = listOf(unlinkedPay),
            transactions = listOf(slice1, slice2)
        )
        assertEquals(80_000L, resUnlinked.portfolioSummary.scheduledRentCollectedHalalas)
        assertEquals(20_000L, resUnlinked.portfolioSummary.unscheduledRentCollectedHalalas)
        assertEquals(20_000L, resUnlinked.claimBalanceFor(2002L)!!.effectiveCollectedHalalas)
    }

    @Test
    fun `overflow in eligibleAssessments flags arithmetic overflow and saturates without negative wraparound`() {
        val tx1 = tx(id = 1L, key = "ELIG_BIG_1", amountHalalas = Long.MAX_VALUE - 500L, status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL)
        val tx2 = tx(id = 2L, key = "ELIG_BIG_2", amountHalalas = 2_000L, status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL)
        val syntheticCreditProof = CreditProofPortfolioResult(
            assessments = listOf(
                CreditProofAssessment(
                    transaction = tx1,
                    status = CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT,
                    eligibleHalalas = Long.MAX_VALUE - 500L,
                    rootKey = "ROOT_1",
                    parentPaymentId = 1L,
                    reasons = emptyList(),
                    explanation = "Eligible 1"
                ),
                CreditProofAssessment(
                    transaction = tx2,
                    status = CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT,
                    eligibleHalalas = 2_000L,
                    rootKey = "ROOT_2",
                    parentPaymentId = 2L,
                    reasons = emptyList(),
                    explanation = "Eligible 2"
                )
            ),
            eligibleAssessments = listOf(
                CreditProofAssessment(
                    transaction = tx1,
                    status = CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT,
                    eligibleHalalas = Long.MAX_VALUE - 500L,
                    rootKey = "ROOT_1",
                    parentPaymentId = 1L,
                    reasons = emptyList(),
                    explanation = "Eligible 1"
                ),
                CreditProofAssessment(
                    transaction = tx2,
                    status = CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT,
                    eligibleHalalas = 2_000L,
                    rootKey = "ROOT_2",
                    parentPaymentId = 2L,
                    reasons = emptyList(),
                    explanation = "Eligible 2"
                )
            ),
            manualReviewAssessments = emptyList(),
            eligibleTotalHalalas = Long.MIN_VALUE + 1499L, // Simulate raw sumOf wraparound from Phase 1
            manualReviewTotalHalalas = 0L,
            paymentRepresentations = emptyMap()
        )

        val summary = PaymentClaimBalanceResolver.buildPortfolioSummary(
            installmentBalances = emptyList(),
            claimBalances = emptyList(),
            creditProofResult = syntheticCreditProof
        )

        assertEquals(Long.MAX_VALUE, summary.eligibleUnallocatedCreditHalalas)
        assertTrue(summary.hasArithmeticOverflow)
        assertTrue(summary.hasDataAnomaly)
        assertTrue(summary.anomalyReasons.contains("ARITHMETIC_OVERFLOW_SATURATED"))
    }

    @Test
    fun `overflow in manualReviewAssessments flags arithmetic overflow and saturates without negative wraparound`() {
        val reviewTx1 = tx(
            id = 1L,
            key = "REV_BIG_1",
            legacyPaymentId = 2003L,
            amountHalalas = Long.MAX_VALUE - 500L,
            status = CollectionAllocationStatus.UNALLOCATED_REVIEW
        )
        val reviewTx2 = tx(
            id = 2L,
            key = "REV_BIG_2",
            legacyPaymentId = 2004L,
            amountHalalas = 2_000L,
            status = CollectionAllocationStatus.UNALLOCATED_REVIEW
        )

        val res = PaymentClaimBalanceResolver.resolve(
            installments = emptyList(),
            payments = emptyList(),
            transactions = listOf(reviewTx1, reviewTx2)
        )

        assertEquals(Long.MAX_VALUE, res.portfolioSummary.manualReviewUnallocatedCreditHalalas)
        assertTrue(res.portfolioSummary.hasArithmeticOverflow)
        assertTrue(res.portfolioSummary.hasDataAnomaly)
        assertTrue(res.portfolioSummary.anomalyReasons.contains("ARITHMETIC_OVERFLOW_SATURATED"))
    }
}
