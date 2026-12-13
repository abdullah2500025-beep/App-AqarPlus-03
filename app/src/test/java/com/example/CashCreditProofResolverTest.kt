package com.example

import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.ScheduledInstallmentEntity
import com.example.domain.payments.CashCreditProofResolver
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.CreditEligibilityStatus
import com.example.domain.payments.CreditRejectionReason
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.LedgerRepresentationState
import com.example.domain.payments.ReceiptProvenance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CashCreditProofResolverTest {

    private fun payment(
        id: Long,
        amount: Double = 5000.0,
        status: PaymentStatus = PaymentStatus.PAID,
        category: PaymentCategory = PaymentCategory.RENT,
        tenantId: Long? = 10L,
        notes: String = "",
        sourceSystem: String = "",
        sourceTaskId: String = "",
        isManuallyEdited: Boolean = false,
        dueDateMillis: Long = 1_700_000_000_000L,
        receiptNumber: String = "REC-$id",
        installmentId: Long? = null,
        scheduleId: Long? = null,
        installmentCode: String = ""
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
        sourceSystem = sourceSystem,
        sourceTaskId = sourceTaskId,
        isManuallyEdited = isManuallyEdited,
        installmentId = installmentId,
        scheduleId = scheduleId,
        installmentCode = installmentCode
    )

    private fun tx(
        id: Long,
        key: String = "LEGACY_TX_$id",
        legacyPaymentId: Long? = id,
        amountHalalas: Long = 500_000L,
        status: CollectionAllocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL,
        installmentId: Long? = null,
        tenantId: Long? = 10L,
        notes: String = "",
        collectedAtMillis: Long = 1_700_000_000_000L,
        receiptNumber: String = "REC-${legacyPaymentId ?: id}"
    ) = PaymentCollectionTransactionEntity(
        id = id,
        transactionKey = key,
        installmentId = installmentId,
        tenantId = tenantId,
        receiptNumber = receiptNumber,
        amountHalalas = amountHalalas,
        collectedAtMillis = collectedAtMillis,
        allocationStatus = status.name,
        notes = notes,
        legacyPaymentId = legacyPaymentId
    )

    @Test
    fun `valid unallocated historical rent receipt classifies as ELIGIBLE_CASH_CREDIT`() {
        val parent = payment(id = 101L, amount = 5000.0, category = PaymentCategory.RENT)
        val creditTx = tx(id = 1L, key = "LEGACY_TX_101", legacyPaymentId = 101L, amountHalalas = 500_000L)

        val result = CashCreditProofResolver.resolveAll(
            transactions = listOf(creditTx),
            payments = listOf(parent)
        )

        assertEquals(1, result.eligibleAssessments.size)
        assertEquals(0, result.manualReviewAssessments.size)
        assertEquals(500_000L, result.eligibleTotalHalalas)
        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, result.assessments.single().status)
        assertTrue(result.assessments.single().reasons.isEmpty())
    }

    @Test
    fun `valid unallocated historical confirmed contract advance classifies as ELIGIBLE_CASH_CREDIT while legacy unknown advance is isolated`() {
        val confirmedParent = payment(
            id = 102L,
            amount = 2500.0,
            category = PaymentCategory.ADVANCE,
            notes = "دفعة مقدمة عن تجديد العقد",
            sourceSystem = ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT
        )
        val confirmedTx = tx(id = 2L, key = "LEGACY_TX_102", legacyPaymentId = 102L, amountHalalas = 250_000L)

        val confirmedAssessment = CashCreditProofResolver.classifyTransaction(
            transaction = confirmedTx,
            allTransactions = listOf(confirmedTx),
            payments = listOf(confirmedParent)
        )

        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, confirmedAssessment.status)
        assertEquals(250_000L, confirmedAssessment.eligibleHalalas)

        val legacyUnknownParent = payment(
            id = 1020L,
            amount = 2500.0,
            category = PaymentCategory.ADVANCE,
            notes = "دفعة مقدمة عن تجديد العقد",
            sourceSystem = ""
        )
        val legacyUnknownTx = tx(id = 20L, key = "LEGACY_TX_1020", legacyPaymentId = 1020L, amountHalalas = 250_000L)

        val legacyAssessment = CashCreditProofResolver.classifyTransaction(
            transaction = legacyUnknownTx,
            allTransactions = listOf(legacyUnknownTx),
            payments = listOf(legacyUnknownParent)
        )

        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, legacyAssessment.status)
        assertTrue(legacyAssessment.reasons.contains(CreditRejectionReason.UNSUPPORTED_FEE_CATEGORY))
        assertEquals(0L, legacyAssessment.eligibleHalalas)
    }

    @Test
    fun `UNALLOCATED_REVIEW never classifies as eligible even with PAID parent`() {
        val parent = payment(id = 103L, amount = 3000.0)
        val reviewTx = tx(
            id = 3L,
            key = "LEGACY_TX_103",
            legacyPaymentId = 103L,
            amountHalalas = 300_000L,
            status = CollectionAllocationStatus.UNALLOCATED_REVIEW
        )

        val result = CashCreditProofResolver.resolveAll(
            transactions = listOf(reviewTx),
            payments = listOf(parent)
        )

        assertEquals(0, result.eligibleAssessments.size)
        assertEquals(1, result.manualReviewAssessments.size)
        assertEquals(0L, result.eligibleTotalHalalas)
        assertEquals(300_000L, result.manualReviewTotalHalalas)
        assertTrue(
            result.manualReviewAssessments.single().reasons
                .contains(CreditRejectionReason.UNALLOCATED_REVIEW_STATUS)
        )
    }

    @Test
    fun `receipt tainted by any REVERSED slice routes to NEEDS_MANUAL_REVIEW`() {
        val parent = payment(id = 104L, amount = 5000.0)
        val unallocTx = tx(id = 4L, key = "REM:LEGACY_TX_104:v1", legacyPaymentId = 104L, amountHalalas = 200_000L)
        val reversedTx = tx(
            id = 5L,
            key = "CARRY:LEGACY_TX_104:v1:1",
            legacyPaymentId = 104L,
            amountHalalas = 300_000L,
            status = CollectionAllocationStatus.REVERSED
        )

        val assessment = CashCreditProofResolver.classifyTransaction(
            transaction = unallocTx,
            allTransactions = listOf(unallocTx, reversedTx),
            payments = listOf(parent)
        )

        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, assessment.status)
        assertTrue(assessment.reasons.contains(CreditRejectionReason.REVERSED_SLICE_TAINTED))
    }

    @Test
    fun `parent PENDING OVERDUE or REVERSED routes to NEEDS_MANUAL_REVIEW`() {
        val pendingParent = payment(id = 105L, status = PaymentStatus.PENDING)
        val overdueParent = payment(id = 106L, status = PaymentStatus.OVERDUE)
        val reversedParent = payment(id = 107L, status = PaymentStatus.REVERSED)

        val pendingTx = tx(id = 6L, key = "LEGACY_TX_105", legacyPaymentId = 105L)
        val overdueTx = tx(id = 7L, key = "LEGACY_TX_106", legacyPaymentId = 106L)
        val reversedTx = tx(id = 8L, key = "LEGACY_TX_107", legacyPaymentId = 107L)

        val result = CashCreditProofResolver.resolveAll(
            transactions = listOf(pendingTx, overdueTx, reversedTx),
            payments = listOf(pendingParent, overdueParent, reversedParent)
        )

        assertEquals(0, result.eligibleAssessments.size)
        assertEquals(3, result.manualReviewAssessments.size)
        assertTrue(result.assessments[0].reasons.contains(CreditRejectionReason.PARENT_NOT_PAID))
        assertTrue(result.assessments[1].reasons.contains(CreditRejectionReason.PARENT_NOT_PAID))
        assertTrue(result.assessments[2].reasons.contains(CreditRejectionReason.PARENT_REVERSED))
    }

    @Test
    fun `waiver or settlement keyword in parent tx or tenant notes routes to NEEDS_MANUAL_REVIEW`() {
        val p1 = payment(id = 108L, notes = "إعفاء عن الشهر الأخير")
        val p2 = payment(id = 109L, notes = "سداد منتظم")
        val p3 = payment(id = 110L, tenantId = 20L, notes = "سداد منتظم")

        val t1 = tx(id = 9L, key = "LEGACY_TX_108", legacyPaymentId = 108L)
        val t2 = tx(id = 10L, key = "LEGACY_TX_109", legacyPaymentId = 109L, notes = "تسوية ومقاصة ودية")
        val t3 = tx(id = 11L, key = "LEGACY_TX_110", legacyPaymentId = 110L, tenantId = 20L)

        val result = CashCreditProofResolver.resolveAll(
            transactions = listOf(t1, t2, t3),
            payments = listOf(p1, p2, p3),
            tenantNotesById = mapOf(20L to "Waiver discount agreed with owner")
        )

        assertEquals(0, result.eligibleAssessments.size)
        assertEquals(3, result.manualReviewAssessments.size)
        result.assessments.forEach {
            assertTrue(it.reasons.contains(CreditRejectionReason.WAIVER_OR_SETTLEMENT_NOTE))
        }
    }

    @Test
    fun `MICROSOFT_TODO source payment tenant source or sourceTaskId routes to NEEDS_MANUAL_REVIEW`() {
        val todoParent = payment(id = 111L, sourceSystem = "MICROSOFT_TODO")
        val taskParent = payment(id = 1110L, sourceSystem = "", sourceTaskId = "todo-task-abc")
        val tenantTodoParent = payment(id = 1111L, tenantId = 77L, sourceSystem = "")

        val t1 = tx(id = 12L, key = "LEGACY_TX_111", legacyPaymentId = 111L)
        val t2 = tx(id = 120L, key = "LEGACY_TX_1110", legacyPaymentId = 1110L)
        val t3 = tx(id = 121L, key = "LEGACY_TX_1111", legacyPaymentId = 1111L, tenantId = 77L)

        val result = CashCreditProofResolver.resolveAll(
            transactions = listOf(t1, t2, t3),
            payments = listOf(todoParent, taskParent, tenantTodoParent),
            tenantSourceSystemsById = mapOf(77L to "MICROSOFT_TODO")
        )

        assertEquals(0, result.eligibleAssessments.size)
        assertEquals(3, result.manualReviewAssessments.size)
        result.assessments.forEach {
            assertTrue(it.reasons.contains(CreditRejectionReason.MICROSOFT_TODO_SOURCE))
        }
    }

    @Test
    fun `manually edited payment rejects substring collision on short IDs and requires exact audit match`() {
        val editedShortParent = payment(
            id = 1L,
            amount = 100.0,
            receiptNumber = "1",
            isManuallyEdited = true
        )
        val creditTx = tx(
            id = 13L,
            key = "LEGACY_TX_1",
            legacyPaymentId = 1L,
            amountHalalas = 10_000L,
            receiptNumber = "1"
        )

        // Unrelated log for payment 10 / receipt 10 / 100000 halalas must NOT satisfy payment 1 / receipt 1 / 10000
        val collisionLog = ContractScheduleAuditLogEntity(
            auditKey = "AUDIT_LEGACY_TX_10",
            tenantId = 10L,
            scheduleKey = "SCHED_10",
            actionType = "CASH_RECEIPT_CONFIRMED",
            reason = "RECEIPT=10 verified",
            previousValuesSummary = "LEGACY_TX_10",
            newValuesSummary = "CONFIRMED_HALALAS=100000"
        )
        val rejectedCollision = CashCreditProofResolver.classifyTransaction(
            transaction = creditTx,
            allTransactions = listOf(creditTx),
            payments = listOf(editedShortParent),
            auditLogs = listOf(collisionLog)
        )
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, rejectedCollision.status)
        assertTrue(rejectedCollision.reasons.contains(CreditRejectionReason.MANUAL_EDIT_UNVERIFIED))

        val exactVerifiedLog = ContractScheduleAuditLogEntity(
            auditKey = "AUDIT_LEGACY_TX_1",
            tenantId = 10L,
            scheduleKey = "SCHED_10",
            actionType = "CASH_RECEIPT_CONFIRMED",
            reason = "RECEIPT=1 verified",
            previousValuesSummary = "LEGACY_TX_1",
            newValuesSummary = "CONFIRMED_HALALAS=10000"
        )
        val acceptedExact = CashCreditProofResolver.classifyTransaction(
            transaction = creditTx,
            allTransactions = listOf(creditTx),
            payments = listOf(editedShortParent),
            auditLogs = listOf(exactVerifiedLog)
        )
        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, acceptedExact.status)
    }

    @Test
    fun `parent amount mismatch vs sum of active slices routes to NEEDS_MANUAL_REVIEW`() {
        val parent = payment(id = 113L, amount = 5000.0)
        val allocatedSlice = tx(
            id = 14L,
            key = "CARRY:LEGACY_TX_113:v1:1",
            legacyPaymentId = 113L,
            amountHalalas = 300_000L,
            status = CollectionAllocationStatus.ALLOCATED,
            installmentId = 99L
        )
        val mismatchedRemainder = tx(
            id = 15L,
            key = "REM:LEGACY_TX_113:v1",
            legacyPaymentId = 113L,
            amountHalalas = 150_000L
        )

        val assessment = CashCreditProofResolver.classifyTransaction(
            transaction = mismatchedRemainder,
            allTransactions = listOf(allocatedSlice, mismatchedRemainder),
            payments = listOf(parent)
        )

        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, assessment.status)
        assertTrue(assessment.reasons.contains(CreditRejectionReason.PARENT_AMOUNT_MISMATCH))
    }

    @Test
    fun `fees security deposit utilities and multi-category mixed notes route to NEEDS_MANUAL_REVIEW`() {
        val brokerage = payment(id = 114L, category = PaymentCategory.BROKERAGE_FEE)
        val legacyDeposit = payment(
            id = 115L,
            category = PaymentCategory.ADVANCE,
            notes = "تأمين مسترد للوحدة"
        )
        val mixedRentAndFees = payment(
            id = 116L,
            category = PaymentCategory.RENT,
            notes = "إيجار شهري\nبنود مضافة: عمولة سعي (500)"
        )
        val unifiedExtra = payment(
            id = 117L,
            category = PaymentCategory.RENT,
            sourceSystem = "UNIFIED_EXTRA"
        )
        val multiCategoryAdvance = payment(
            id = 1180L,
            category = PaymentCategory.ADVANCE,
            notes = "تأمين ومقدم مع عمولة سعي"
        )
        val utilityMixedRent = payment(
            id = 1181L,
            category = PaymentCategory.RENT,
            notes = "إيجار وكهرباء ومياه ورسوم إدارية"
        )

        val t14 = tx(id = 16L, key = "LEGACY_TX_114", legacyPaymentId = 114L)
        val t15 = tx(id = 17L, key = "LEGACY_TX_115", legacyPaymentId = 115L)
        val t16 = tx(id = 18L, key = "LEGACY_TX_116", legacyPaymentId = 116L)
        val t17 = tx(id = 19L, key = "LEGACY_TX_117", legacyPaymentId = 117L)
        val t18 = tx(id = 20L, key = "LEGACY_TX_1180", legacyPaymentId = 1180L)
        val t19 = tx(id = 21L, key = "LEGACY_TX_1181", legacyPaymentId = 1181L)

        val result = CashCreditProofResolver.resolveAll(
            transactions = listOf(t14, t15, t16, t17, t18, t19),
            payments = listOf(brokerage, legacyDeposit, mixedRentAndFees, unifiedExtra, multiCategoryAdvance, utilityMixedRent)
        )

        assertEquals(0, result.eligibleAssessments.size)
        assertEquals(6, result.manualReviewAssessments.size)
        assertTrue(result.assessments[0].reasons.contains(CreditRejectionReason.UNSUPPORTED_FEE_CATEGORY))
        assertTrue(result.assessments[1].reasons.contains(CreditRejectionReason.UNSUPPORTED_FEE_CATEGORY))
        assertTrue(result.assessments[2].reasons.contains(CreditRejectionReason.MIXED_FEES_OR_DEPOSIT))
        assertTrue(result.assessments[3].reasons.contains(CreditRejectionReason.MIXED_FEES_OR_DEPOSIT))
        assertTrue(result.assessments[4].reasons.contains(CreditRejectionReason.MIXED_FEES_OR_DEPOSIT))
        assertTrue(result.assessments[5].reasons.contains(CreditRejectionReason.MIXED_FEES_OR_DEPOSIT))
    }

    @Test
    fun `standalone DEBT or installmentCode-only DEBT rejects while DEBT linked to confirmed RENT installment passes`() {
        val standaloneDebt = payment(
            id = 130L,
            amount = 2000.0,
            category = PaymentCategory.DEBT,
            scheduleId = 5L,
            installmentCode = "12/2",
            installmentId = null
        )
        val feeLinkedDebt = payment(
            id = 131L,
            amount = 2000.0,
            category = PaymentCategory.DEBT,
            installmentId = 701L
        )
        val rentLinkedDebt = payment(
            id = 132L,
            amount = 2000.0,
            category = PaymentCategory.DEBT,
            installmentId = 702L
        )

        val feeInst = ScheduledInstallmentEntity(
            id = 701L,
            installmentKey = "FEE_701",
            tenantId = 10L,
            category = PaymentCategory.OTHER_FEE.name,
            dueDateMillis = 1_700_000_000_000L,
            periodStartMillis = 1_699_000_000_000L,
            periodEndMillis = 1_701_000_000_000L,
            expectedHalalas = 200_000L,
            status = InstallmentStatus.PAID.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name
        )
        val rentInst = ScheduledInstallmentEntity(
            id = 702L,
            installmentKey = "RENT_702",
            tenantId = 10L,
            category = PaymentCategory.RENT.name,
            dueDateMillis = 1_700_000_000_000L,
            periodStartMillis = 1_699_000_000_000L,
            periodEndMillis = 1_701_000_000_000L,
            expectedHalalas = 200_000L,
            status = InstallmentStatus.PAID.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name
        )

        val tStandalone = tx(id = 300L, key = "LEGACY_TX_130", legacyPaymentId = 130L, amountHalalas = 200_000L)
        val tFeeDebt = tx(id = 301L, key = "LEGACY_TX_131", legacyPaymentId = 131L, amountHalalas = 200_000L)
        val tRentDebt = tx(id = 302L, key = "LEGACY_TX_132", legacyPaymentId = 132L, amountHalalas = 200_000L)

        val result = CashCreditProofResolver.resolveAll(
            transactions = listOf(tStandalone, tFeeDebt, tRentDebt),
            payments = listOf(standaloneDebt, feeLinkedDebt, rentLinkedDebt),
            installments = listOf(feeInst, rentInst)
        )

        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, result.assessments[0].status)
        assertTrue(result.assessments[0].reasons.contains(CreditRejectionReason.UNSUPPORTED_FEE_CATEGORY))

        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, result.assessments[1].status)
        assertTrue(result.assessments[1].reasons.contains(CreditRejectionReason.UNSUPPORTED_FEE_CATEGORY))

        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, result.assessments[2].status)
        assertEquals(200_000L, result.assessments[2].eligibleHalalas)
    }

    @Test
    fun `CARRY and REM slices without legacyPaymentId pass with valid root token and fail without proof`() {
        val orphanTx = tx(
            id = 20L,
            key = "ORPHAN_TX_20",
            legacyPaymentId = null,
            amountHalalas = 200_000L
        )
        val orphanAssessment = CashCreditProofResolver.classifyTransaction(
            transaction = orphanTx,
            allTransactions = listOf(orphanTx),
            payments = emptyList()
        )
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, orphanAssessment.status)
        assertTrue(orphanAssessment.reasons.contains(CreditRejectionReason.MISSING_LEGACY_PAYMENT_ID_WITHOUT_ROOT))

        val parent = payment(id = 118L, amount = 5000.0)
        val carriedSlice = tx(
            id = 21L,
            key = "CARRY:LEGACY_TX_118:v1:55",
            legacyPaymentId = null,
            amountHalalas = 300_000L,
            status = CollectionAllocationStatus.ALLOCATED,
            installmentId = 55L,
            notes = "[CREDIT_ROOT=LEGACY_TX_118|ORIG_H=500000]"
        )
        val splitRemainder = tx(
            id = 22L,
            key = "REM:LEGACY_TX_118:v1",
            legacyPaymentId = null,
            amountHalalas = 200_000L,
            notes = "[CREDIT_ROOT=LEGACY_TX_118|ORIG_H=500000]"
        )

        val splitAssessment = CashCreditProofResolver.classifyTransaction(
            transaction = splitRemainder,
            allTransactions = listOf(carriedSlice, splitRemainder),
            payments = listOf(parent)
        )
        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, splitAssessment.status)
        assertEquals(200_000L, splitAssessment.eligibleHalalas)
    }

    @Test
    fun `conflicting CREDIT_ROOT with legacyPaymentId is rejected`() {
        val parent101 = payment(id = 101L, amount = 5000.0)
        val parent202 = payment(id = 202L, amount = 5000.0)
        val conflictingTx = tx(
            id = 230L,
            key = "REM:LEGACY_TX_202:v1",
            legacyPaymentId = 101L,
            amountHalalas = 500_000L,
            notes = "[CREDIT_ROOT=LEGACY_TX_202|ORIG_H=500000]"
        )

        val assessment = CashCreditProofResolver.classifyTransaction(
            transaction = conflictingTx,
            allTransactions = listOf(conflictingTx),
            payments = listOf(parent101, parent202)
        )

        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, assessment.status)
        assertTrue(assessment.reasons.contains(CreditRejectionReason.CONFLICTING_CREDIT_ROOT))
    }

    @Test
    fun `tenantId mismatch between transaction and parent payment routes to NEEDS_MANUAL_REVIEW`() {
        val parent = payment(id = 140L, amount = 3000.0, tenantId = 10L)
        val mismatchedTx = tx(
            id = 240L,
            key = "LEGACY_TX_140",
            legacyPaymentId = 140L,
            amountHalalas = 300_000L,
            tenantId = 99L
        )

        val assessment = CashCreditProofResolver.classifyTransaction(
            transaction = mismatchedTx,
            allTransactions = listOf(mismatchedTx),
            payments = listOf(parent)
        )

        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, assessment.status)
        assertTrue(assessment.reasons.contains(CreditRejectionReason.TENANT_MISMATCH))
    }

    @Test
    fun `negative and zero slices and invalid parent amounts route to NEEDS_MANUAL_REVIEW`() {
        val parentValid = payment(id = 150L, amount = 5000.0)
        val zeroSlice = tx(
            id = 250L,
            key = "LEGACY_TX_150",
            legacyPaymentId = 150L,
            amountHalalas = 0L
        )
        val negCarry = tx(
            id = 251L,
            key = "CARRY:LEGACY_TX_150:v1:1",
            legacyPaymentId = 150L,
            amountHalalas = -100_000L,
            status = CollectionAllocationStatus.ALLOCATED,
            installmentId = 1L
        )
        val inflatedRem = tx(
            id = 252L,
            key = "REM:LEGACY_TX_150:v1",
            legacyPaymentId = 150L,
            amountHalalas = 600_000L
        )

        val zeroRes = CashCreditProofResolver.classifyTransaction(
            transaction = zeroSlice,
            allTransactions = listOf(zeroSlice),
            payments = listOf(parentValid)
        )
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, zeroRes.status)
        assertTrue(zeroRes.reasons.contains(CreditRejectionReason.NON_POSITIVE_OR_INVALID_AMOUNT))

        val negComboRes = CashCreditProofResolver.classifyTransaction(
            transaction = inflatedRem,
            allTransactions = listOf(negCarry, inflatedRem),
            payments = listOf(parentValid)
        )
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, negComboRes.status)
        assertTrue(negComboRes.reasons.contains(CreditRejectionReason.NON_POSITIVE_OR_INVALID_AMOUNT))

        val nanParent = payment(id = 151L, amount = Double.NaN)
        val subHalalaParent = payment(id = 152L, amount = 100.125)
        val zeroParent = payment(id = 153L, amount = 0.0)
        val nanTx = tx(id = 253L, key = "LEGACY_TX_151", legacyPaymentId = 151L, amountHalalas = 10_000L)
        val subTx = tx(id = 254L, key = "LEGACY_TX_152", legacyPaymentId = 152L, amountHalalas = 10_013L)
        val zeroParentTx = tx(id = 255L, key = "LEGACY_TX_153", legacyPaymentId = 153L, amountHalalas = 10_000L)

        val invalidResult = CashCreditProofResolver.resolveAll(
            transactions = listOf(nanTx, subTx, zeroParentTx),
            payments = listOf(nanParent, subHalalaParent, zeroParent)
        )
        assertEquals(0, invalidResult.eligibleAssessments.size)
        assertEquals(3, invalidResult.manualReviewAssessments.size)
        invalidResult.assessments.forEach {
            assertTrue(it.reasons.contains(CreditRejectionReason.NON_POSITIVE_OR_INVALID_AMOUNT))
        }
    }

    @Test
    fun `open legal action blocks on linked parent parentInstallmentId and tenant-wide empty links while closed allows`() {
        val parent = payment(id = 119L, amount = 4500.0, installmentId = 880L)
        val creditTx = tx(id = 23L, key = "LEGACY_TX_119", legacyPaymentId = 119L, amountHalalas = 450_000L)

        val linkedByParentInst = LegalActionEntity(
            id = 1L,
            tenantId = 10L,
            linkedInstallmentIdsJoined = "880",
            status = LegalActionStatus.IN_PROGRESS.name
        )
        val blockedByInst = CashCreditProofResolver.classifyTransaction(
            transaction = creditTx,
            allTransactions = listOf(creditTx),
            payments = listOf(parent),
            legalActions = listOf(linkedByParentInst)
        )
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, blockedByInst.status)
        assertTrue(blockedByInst.reasons.contains(CreditRejectionReason.OPEN_LEGAL_ACTION_DISPUTE))

        val tenantWideOpen = LegalActionEntity(
            id = 2L,
            tenantId = 10L,
            linkedPaymentIdsJoined = "",
            linkedInstallmentIdsJoined = "",
            status = LegalActionStatus.ENFORCEMENT_ACTIVE.name
        )
        val blockedTenantWide = CashCreditProofResolver.classifyTransaction(
            transaction = creditTx,
            allTransactions = listOf(creditTx),
            payments = listOf(parent),
            legalActions = listOf(tenantWideOpen)
        )
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, blockedTenantWide.status)
        assertTrue(blockedTenantWide.reasons.contains(CreditRejectionReason.OPEN_LEGAL_ACTION_DISPUTE))

        val closedDispute = tenantWideOpen.copy(status = LegalActionStatus.RESOLVED_CLOSED.name)
        val unblocked = CashCreditProofResolver.classifyTransaction(
            transaction = creditTx,
            allTransactions = listOf(creditTx),
            payments = listOf(parent),
            legalActions = listOf(closedDispute)
        )
        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, unblocked.status)
    }

    @Test
    fun `PENDING_REVIEW check avoids short ID collision and blocks overlapping period`() {
        val dueMillis = 1_700_050_000_000L
        val parentOne = payment(id = 1L, amount = 5000.0, receiptNumber = "1", dueDateMillis = dueMillis)
        val creditTxOne = tx(
            id = 24L,
            key = "LEGACY_TX_1",
            legacyPaymentId = 1L,
            amountHalalas = 500_000L,
            collectedAtMillis = dueMillis,
            receiptNumber = "1"
        )

        // Different period installment mentioning #10 and receipt 10 must NOT block payment #1
        val unrelatedPeriodInst = ScheduledInstallmentEntity(
            id = 501L,
            installmentKey = "LEGACY_PAY_10",
            tenantId = 10L,
            dueDateMillis = dueMillis + 5_000_000_000L,
            periodStartMillis = dueMillis + 4_000_000_000L,
            periodEndMillis = dueMillis + 6_000_000_000L,
            expectedHalalas = 500_000L,
            approvalState = InstallmentApprovalState.PENDING_REVIEW.name,
            status = InstallmentStatus.OVERDUE.name,
            reviewReason = "تعارض السجل #10 رقم الإيصال 10"
        )
        val allowed = CashCreditProofResolver.classifyTransaction(
            transaction = creditTxOne,
            allTransactions = listOf(creditTxOne),
            payments = listOf(parentOne),
            installments = listOf(unrelatedPeriodInst)
        )
        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, allowed.status)

        // Overlapping period PENDING_REVIEW (even without Arabic 'تعارض' wording) MUST block
        val overlappingPeriodInst = ScheduledInstallmentEntity(
            id = 502L,
            installmentKey = "LEGACY_PAY_999",
            tenantId = 10L,
            dueDateMillis = dueMillis,
            periodStartMillis = dueMillis - 86_400_000L,
            periodEndMillis = dueMillis + 86_400_000L,
            expectedHalalas = 500_000L,
            approvalState = InstallmentApprovalState.PENDING_REVIEW.name,
            status = InstallmentStatus.OVERDUE.name,
            reviewReason = "بانتظار مطابقة القسط"
        )
        val blocked = CashCreditProofResolver.classifyTransaction(
            transaction = creditTxOne,
            allTransactions = listOf(creditTxOne),
            payments = listOf(parentOne),
            installments = listOf(overlappingPeriodInst)
        )
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, blocked.status)
        assertTrue(blocked.reasons.contains(CreditRejectionReason.SAME_PERIOD_CONFLICT_PENDING_REVIEW))
    }

    @Test
    fun `consumed root and duplicate parentPaymentId across distinct rootKeys cannot be reused`() {
        val parent = payment(id = 121L, amount = 4000.0)
        val sliceA = tx(
            id = 25L,
            key = "LEGACY_TX_121",
            legacyPaymentId = 121L,
            amountHalalas = 200_000L
        )
        val sliceB = tx(
            id = 26L,
            key = "UNIFIED_TX_121_UNALLOC_1700000",
            legacyPaymentId = 121L,
            amountHalalas = 200_000L,
            notes = "[CREDIT_ROOT=ALT_ROOT_121|ORIG_H=400000]"
        )

        val duplicateResult = CashCreditProofResolver.resolveAll(
            transactions = listOf(sliceA, sliceB),
            payments = listOf(parent)
        )
        assertEquals(0, duplicateResult.eligibleAssessments.size)
        assertEquals(2, duplicateResult.manualReviewAssessments.size)
        duplicateResult.assessments.forEach {
            assertTrue(it.reasons.contains(CreditRejectionReason.CREDIT_ROOT_ALREADY_CONSUMED))
        }

        val singleTx = tx(id = 27L, key = "LEGACY_TX_121", legacyPaymentId = 121L, amountHalalas = 400_000L)
        val alreadyConsumedById = CashCreditProofResolver.resolveAll(
            transactions = listOf(singleTx),
            payments = listOf(parent),
            consumedParentPaymentIds = setOf(121L)
        )
        assertEquals(0, alreadyConsumedById.eligibleAssessments.size)
        assertTrue(
            alreadyConsumedById.assessments.single().reasons
                .contains(CreditRejectionReason.CREDIT_ROOT_ALREADY_CONSUMED)
        )
    }

    @Test
    fun `resolveLedgerRepresentation explicitly distinguishes NONE PARTIAL FULL OVER_REPRESENTED REVERSED_ONLY and AMOUNT_MISMATCH`() {
        val pNone = payment(id = 200L, amount = 5000.0)
        val pFull = payment(id = 201L, amount = 5000.0)
        val pPartial = payment(id = 202L, amount = 5000.0)
        val pOver = payment(id = 203L, amount = 5000.0)
        val pReversedOnly = payment(id = 204L, amount = 5000.0)
        val pMismatch = payment(id = 205L, amount = 5000.0)

        val txs = listOf(
            // FULL: 300,000 + 200,000 == 500,000 (passed twice with same id to verify no double-counting)
            tx(id = 30L, key = "CARRY:LEGACY_TX_201:v1:1", legacyPaymentId = 201L, amountHalalas = 300_000L, status = CollectionAllocationStatus.ALLOCATED, installmentId = 10L),
            tx(id = 30L, key = "CARRY:LEGACY_TX_201:v1:1", legacyPaymentId = 201L, amountHalalas = 300_000L, status = CollectionAllocationStatus.ALLOCATED, installmentId = 10L),
            tx(id = 31L, key = "REM:LEGACY_TX_201:v1", legacyPaymentId = 201L, amountHalalas = 200_000L, status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL),

            // PARTIAL: 300,000 active + 200,000 REVERSED
            tx(id = 32L, key = "CARRY:LEGACY_TX_202:v1:2", legacyPaymentId = 202L, amountHalalas = 300_000L, status = CollectionAllocationStatus.ALLOCATED, installmentId = 11L),
            tx(id = 33L, key = "CARRY:LEGACY_TX_202:v1:3", legacyPaymentId = 202L, amountHalalas = 200_000L, status = CollectionAllocationStatus.REVERSED, installmentId = 12L),

            // OVER_REPRESENTED: 350,000 + 250,000 = 600,000 > 500,000
            tx(id = 34L, key = "CARRY:LEGACY_TX_203:v1:4", legacyPaymentId = 203L, amountHalalas = 350_000L, status = CollectionAllocationStatus.ALLOCATED, installmentId = 13L),
            tx(id = 35L, key = "REM:LEGACY_TX_203:v1", legacyPaymentId = 203L, amountHalalas = 250_000L, status = CollectionAllocationStatus.UNALLOCATED_HISTORICAL),

            // REVERSED_ONLY: only REVERSED slices
            tx(id = 36L, key = "LEGACY_TX_204", legacyPaymentId = 204L, amountHalalas = 500_000L, status = CollectionAllocationStatus.REVERSED),

            // AMOUNT_MISMATCH: direct 1:1 mirror LEGACY_TX_205 with 450,000 != 500,000
            tx(id = 37L, key = "LEGACY_TX_205", legacyPaymentId = 205L, amountHalalas = 450_000L, status = CollectionAllocationStatus.ALLOCATED, installmentId = 14L)
        )

        val repNone = CashCreditProofResolver.resolveLedgerRepresentation(pNone, txs)
        assertEquals(LedgerRepresentationState.NONE, repNone.state)
        assertFalse(repNone.isRepresentedInLedger)
        assertFalse(CashCreditProofResolver.isRepresentedInLedger(pNone, txs))

        val repFull = CashCreditProofResolver.resolveLedgerRepresentation(pFull, txs)
        assertEquals(LedgerRepresentationState.FULL, repFull.state)
        assertTrue(repFull.isRepresentedInLedger)
        assertTrue(repFull.amountMatchesParent)
        assertEquals(500_000L, repFull.activeLedgerHalalas)

        val repPartial = CashCreditProofResolver.resolveLedgerRepresentation(pPartial, txs)
        assertEquals(LedgerRepresentationState.PARTIAL, repPartial.state)
        assertTrue(repPartial.isRepresentedInLedger)
        assertFalse(repPartial.amountMatchesParent)
        assertTrue(repPartial.hasReversedSlice)
        assertEquals(300_000L, repPartial.activeLedgerHalalas)
        assertEquals(200_000L, repPartial.reversedLedgerHalalas)

        val repOver = CashCreditProofResolver.resolveLedgerRepresentation(pOver, txs)
        assertEquals(LedgerRepresentationState.OVER_REPRESENTED, repOver.state)
        assertTrue(repOver.isRepresentedInLedger)
        assertFalse(repOver.amountMatchesParent)
        assertEquals(600_000L, repOver.activeLedgerHalalas)

        val repRevOnly = CashCreditProofResolver.resolveLedgerRepresentation(pReversedOnly, txs)
        assertEquals(LedgerRepresentationState.REVERSED_ONLY, repRevOnly.state)
        assertFalse(repRevOnly.isRepresentedInLedger)
        assertTrue(repRevOnly.hasReversedSlice)
        assertEquals(500_000L, repRevOnly.reversedLedgerHalalas)

        val repMismatch = CashCreditProofResolver.resolveLedgerRepresentation(pMismatch, txs)
        assertEquals(LedgerRepresentationState.AMOUNT_MISMATCH, repMismatch.state)
        assertTrue(repMismatch.isRepresentedInLedger)
        assertFalse(repMismatch.amountMatchesParent)
        assertEquals(450_000L, repMismatch.activeLedgerHalalas)
    }
}
