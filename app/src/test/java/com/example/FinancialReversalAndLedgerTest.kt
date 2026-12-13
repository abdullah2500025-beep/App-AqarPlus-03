package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ExtraPaymentLineItem
import com.example.data.local.InstallmentCollectionOperationResult
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CashCreditProofResolver
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.OverpaymentHandlingPolicy
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.ReceiptProvenance
import com.example.domain.payments.RiyadhDate
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportPeriodPreset
import com.example.domain.reports.ReportsAnalyticsEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class FinancialReversalAndLedgerTest {

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var repository: PropertyRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PropertyRepository(
            context = context,
            database = db,
            settingsDataStore = SettingsDataStore(context)
        )
    }

    @After
    fun tearDown() {
        repository.midReversalFailureHook = null
        db.close()
    }

    private suspend fun seedTenantWithRentAndFee(
        name: String = "أحمد السعيد",
        unitNumber: String = "101",
        rent: Double = 2500.0,
        brokerageFee: Double = 500.0,
        cycle: PaymentCycle = PaymentCycle.QUARTERLY
    ): Long {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج التجربة", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = unitNumber, status = UnitStatus.VACANT.name, rentAmount = rent)
        )
        val start = RiyadhDate(2026, 1, 1).toStartOfDayMillis()
        val end = RiyadhDate(2026, 12, 31).toStartOfDayMillis()
        return repository.saveTenantWithSchedule(
            tenant = TenantEntity(
                propertyId = propId,
                unitId = unitId,
                fullName = name,
                primaryPhone = "055${(1000000..9999999).random()}",
                leaseStartMillis = start,
                leaseEndMillis = end,
                rentAmount = rent,
                paymentCycle = cycle.name,
                brokerageFee = brokerageFee
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar"
        )
    }

    @Test
    fun `full unified payment and atomic reversal resets KPIs, collections, installments, and audit log`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 3000.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val paymentsBefore = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            val firstRent = paymentsBefore.first { it.categoryEnum == PaymentCategory.RENT }
            val instBefore = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
                .first { it.id == firstRent.installmentId }
            assertEquals(0L, instBefore.collectedHalalas)

            val confirmed = repository.confirmPaymentsUnified(
                sourcePayments = listOf(firstRent),
                extraItems = emptyList(),
                isPartial = false,
                paidAmount = firstRent.amount,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                userNotes = "سداد كامل",
                languageCode = "ar"
            )
            assertEquals(PaymentStatus.PAID, confirmed.paidReceipt.statusEnum)
            assertEquals(1, db.paymentCollectionDao().getAllCollectionsOnce().size)
            val instPaid = db.scheduledInstallmentDao().getByIdOnce(instBefore.id)!!
            assertEquals(300_000L, instPaid.collectedHalalas)
            assertEquals(InstallmentStatus.PAID.name, instPaid.status)

            val rev = repository.revertPaymentTransaction(
                payment = confirmed.paidReceipt,
                reason = "شيك مرتجع",
                languageCode = "ar"
            )
            assertTrue(rev.wasPaid)
            assertFalse(rev.alreadyProcessed)
            assertFalse(rev.deletedUnpaid)
            assertNotNull(rev.reopenedClaimId)
            assertEquals(1, rev.reversedTransactionsCount)
            assertEquals(1, rev.updatedInstallmentsCount)

            val allPaymentsAfter = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            val revertedRow = allPaymentsAfter.first { it.id == confirmed.paidReceipt.id }
            assertEquals(PaymentStatus.REVERSED, revertedRow.statusEnum)
            assertNull(revertedRow.paidDateMillis)
            assertTrue(revertedRow.notes.contains("شيك مرتجع"))

            val reopenedRow = allPaymentsAfter.first { it.id == rev.reopenedClaimId }
            assertTrue(reopenedRow.isUnpaidOpen)
            assertEquals(firstRent.amount, reopenedRow.amount, 0.01)

            val allTxsAfter = db.paymentCollectionDao().getAllCollectionsOnce()
            assertEquals(1, allTxsAfter.size)
            assertEquals(CollectionAllocationStatus.REVERSED.name, allTxsAfter.single().allocationStatus)

            val instAfter = db.scheduledInstallmentDao().getByIdOnce(instBefore.id)!!
            assertEquals(0L, instAfter.collectedHalalas)
            assertEquals(reopenedRow.id, instAfter.legacyPaymentId)
            assertFalse(instAfter.status == InstallmentStatus.PAID.name)

            val audits = db.contractScheduleAuditDao().getAllAuditLogsOnce()
            assertTrue(audits.any { it.actionType == "REVERSE_PAYMENT_COLLECTION" && it.reason.contains("شيك مرتجع") })

            val report = ReportsAnalyticsEngine.build(
                properties = db.propertyDao().getAllPropertiesOnce(),
                units = db.unitDao().getAllUnitsOnce(),
                tenants = db.tenantDao().getAllTenantsOnce(),
                payments = db.paymentDao().getAllPaymentsOnce(),
                expenses = emptyList(),
                paymentSchedules = db.paymentScheduleDao().getAllSchedulesOnce(),
                scheduledInstallments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
                paymentCollections = db.paymentCollectionDao().getAllCollectionsOnce(),
                legalActions = emptyList(),
                sequenceResolution = PaymentSequenceResolver.resolve(
                    payments = db.paymentDao().getAllPaymentsOnce(),
                    schedules = db.paymentScheduleDao().getAllSchedulesOnce(),
                    installments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
                    collections = db.paymentCollectionDao().getAllCollectionsOnce(),
                    customSchedules = emptyList()
                ),
                filter = ReportPeriodFilter(preset = ReportPeriodPreset.ALL_RECORDS)
            )
            assertEquals(0.0, report.kpis.collectedTotal, 0.01)
        }
    }

    @Test
    fun `reversing partial payment preserves REVERSED receipt and restores full open parent without creating DEBT`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 2500.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val firstRent = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.categoryEnum == PaymentCategory.RENT }

            val confirmed = repository.confirmPaymentsUnified(
                sourcePayments = listOf(firstRent),
                extraItems = emptyList(),
                isPartial = true,
                paidAmount = 1000.0,
                paymentMethod = PaymentMethod.CASH,
                userNotes = "دفعة أولى",
                languageCode = "ar"
            )
            assertNull("Partial payment must NOT create duplicate DEBT receipt", confirmed.createdDebt)
            assertEquals(1000.0, confirmed.paidReceipt.amount, 0.01)

            val openParentMid = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == firstRent.id }
            assertEquals(1500.0, openParentMid.amount, 0.01)
            assertTrue(openParentMid.isUnpaidOpen)

            val rev = repository.revertPaymentTransaction(
                payment = confirmed.paidReceipt,
                reason = "إلغاء السداد الجزئي",
                languageCode = "ar"
            )
            assertTrue(rev.wasPaid)
            assertEquals(firstRent.id, rev.reopenedClaimId)

            val allPayments = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            val reversedPartial = allPayments.first { it.id == confirmed.paidReceipt.id }
            assertEquals(PaymentStatus.REVERSED, reversedPartial.statusEnum)
            assertNull(reversedPartial.paidDateMillis)
            val restoredParent = allPayments.first { it.id == firstRent.id }
            assertEquals(2500.0, restoredParent.amount, 0.01)
            assertTrue(restoredParent.isUnpaidOpen)

            val inst = db.scheduledInstallmentDao().getByIdOnce(firstRent.installmentId!!)!!
            assertEquals(0L, inst.collectedHalalas)
            assertEquals(restoredParent.id, inst.legacyPaymentId)
        }
    }

    @Test
    fun `reversing first partial collection after second partial completed installment preserves second PAID and opens claim for first`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 2500.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val firstRent = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.categoryEnum == PaymentCategory.RENT }

            val partialRes = repository.confirmPaymentsUnified(
                sourcePayments = listOf(firstRent),
                extraItems = emptyList(),
                isPartial = true,
                paidAmount = 1000.0,
                paymentMethod = PaymentMethod.CASH,
                userNotes = "",
                languageCode = "en"
            )
            val openRemainder = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == firstRent.id }
            assertEquals(1500.0, openRemainder.amount, 0.01)

            val secondPaidRes = repository.confirmPaymentsUnified(
                sourcePayments = listOf(openRemainder),
                extraItems = emptyList(),
                isPartial = false,
                paidAmount = openRemainder.amount,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                userNotes = "",
                languageCode = "en"
            )
            assertEquals(PaymentStatus.PAID, secondPaidRes.paidReceipt.statusEnum)

            val rev = repository.revertPaymentTransaction(partialRes.paidReceipt, "Refund initial cash", "en")
            assertTrue(rev.wasPaid)
            assertNotNull(rev.reopenedClaimId)

            val allPayments = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            val firstReversed = allPayments.first { it.id == partialRes.paidReceipt.id }
            assertEquals(PaymentStatus.REVERSED, firstReversed.statusEnum)
            val remainingSecondPaid = allPayments.first { it.id == secondPaidRes.paidReceipt.id }
            assertEquals(PaymentStatus.PAID, remainingSecondPaid.statusEnum)
            assertEquals(1500.0, remainingSecondPaid.amount, 0.01)
            val reopenedClaim = allPayments.first { it.id == rev.reopenedClaimId }
            assertTrue(reopenedClaim.isUnpaidOpen)
            assertEquals(1000.0, reopenedClaim.amount, 0.01)

            val inst = db.scheduledInstallmentDao().getByIdOnce(firstRent.installmentId!!)!!
            assertEquals(150_000L, inst.collectedHalalas)
            assertEquals(InstallmentStatus.PARTIALLY_PAID.name, inst.status)
            assertEquals(reopenedClaim.id, inst.legacyPaymentId)
        }
    }

    @Test
    fun `multi-installment unified receipt and brokerage fee reversal isolate tenants cleanly`() {
        runBlocking {
            val tenantA = seedTenantWithRentAndFee(name = "المستأجر أ", unitNumber = "A1", rent = 2000.0, brokerageFee = 400.0, cycle = PaymentCycle.QUARTERLY)
            val tenantB = seedTenantWithRentAndFee(name = "المستأجر ب", unitNumber = "B1", rent = 5000.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)

            val rentPaymentsA = db.paymentDao().getPaymentsForTenantOnce(tenantA)
                .filter { it.categoryEnum == PaymentCategory.RENT }
                .take(2)
            assertEquals(2, rentPaymentsA.size)
            val instIdsA = rentPaymentsA.mapNotNull { it.installmentId }
            assertEquals(2, instIdsA.size)

            val brokerageA = db.paymentDao().getPaymentsForTenantOnce(tenantA).first { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }
            val rentB = db.paymentDao().getPaymentsForTenantOnce(tenantB).first { it.categoryEnum == PaymentCategory.RENT }

            // Pay Tenant B full & Tenant A unified multi-installment + brokerage fee
            val paidB = repository.confirmPaymentsUnified(listOf(rentB), emptyList(), false, rentB.amount, PaymentMethod.MADA, "", "ar")
            val paidUnifiedA = repository.confirmPaymentsUnified(rentPaymentsA, listOf(ExtraPaymentLineItem("مياه", 100.0)), false, 4100.0, PaymentMethod.BANK_TRANSFER, "", "ar")
            val paidBrokerageA = repository.confirmPaymentsUnified(listOf(brokerageA), emptyList(), false, 400.0, PaymentMethod.CASH, "", "ar")

            assertEquals(200_000L, db.scheduledInstallmentDao().getByIdOnce(instIdsA[0])!!.collectedHalalas)
            assertEquals(200_000L, db.scheduledInstallmentDao().getByIdOnce(instIdsA[1])!!.collectedHalalas)

            // Reverse Tenant A unified + brokerage
            val revUnifiedA = repository.revertPaymentTransaction(paidUnifiedA.paidReceipt, "إلغاء موحد", "ar")
            val revBrokerageA = repository.revertPaymentTransaction(paidBrokerageA.paidReceipt, "استرداد سعي", "ar")
            assertEquals(2, revUnifiedA.updatedInstallmentsCount)
            assertEquals(0L, db.scheduledInstallmentDao().getByIdOnce(instIdsA[0])!!.collectedHalalas)
            assertEquals(0L, db.scheduledInstallmentDao().getByIdOnce(instIdsA[1])!!.collectedHalalas)
            assertTrue(revBrokerageA.wasPaid)
            assertFalse(db.paymentDao().getPaymentsForTenantOnce(tenantA).first { it.id == paidBrokerageA.paidReceipt.id }.statusEnum == PaymentStatus.PAID)

            // Verify Tenant B is completely untouched
            val checkB = db.paymentDao().getPaymentsForTenantOnce(tenantB).first { it.id == paidB.paidReceipt.id }
            assertEquals(PaymentStatus.PAID, checkB.statusEnum)
            val instB = db.scheduledInstallmentDao().getByIdOnce(rentB.installmentId!!)!!
            assertEquals(500_000L, instB.collectedHalalas)
        }
    }

    @Test
    fun `double reversal of stale PAID snapshot is idempotent and does not delete pending receipt`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 1800.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val rent = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.categoryEnum == PaymentCategory.RENT }

            val paidRes = repository.confirmPaymentsUnified(listOf(rent), emptyList(), false, 1800.0, PaymentMethod.MADA, "", "ar")
            val stalePaidSnapshot = paidRes.paidReceipt

            val firstRev = repository.revertPaymentTransaction(stalePaidSnapshot, "المرة الأولى", "ar")
            assertTrue(firstRev.wasPaid)
            assertFalse(firstRev.alreadyProcessed)

            // Second call using stale PAID snapshot MUST NOT fall into deletePayment!
            val secondRev = repository.revertPaymentTransaction(stalePaidSnapshot, "ضغطة مكررة", "ar")
            assertTrue(secondRev.alreadyProcessed)
            assertFalse(secondRev.deletedUnpaid)
            assertFalse(secondRev.wasPaid)

            val stillExists = db.paymentDao().getPaymentsForTenantOnce(tenantId).find { it.id == stalePaidSnapshot.id }
            assertNotNull("Reverted receipt must NOT be deleted on duplicate reversal attempt", stillExists)
            assertEquals(PaymentStatus.REVERSED, stillExists!!.statusEnum)

            // Calling revertPaymentTransaction on an unpaid reopened claim MUST reject, not delete
            val reopenedClaim = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == firstRev.reopenedClaimId }
            val rejectedUnpaid = repository.revertPaymentTransaction(reopenedClaim, "محاولة عكس غير مدفوع", "ar")
            assertTrue(rejectedUnpaid.rejectedUnpaidReversal)
            assertFalse(rejectedUnpaid.deletedUnpaid)
            assertNotNull(db.paymentDao().getPaymentsForTenantOnce(tenantId).find { it.id == reopenedClaim.id })

            // Explicit cancelUnpaidClaim cancels the unpaid claim and linked uncollected installment
            val cancelRes = repository.cancelUnpaidClaim(reopenedClaim, "إلغاء نهائي", "ar")
            assertTrue(cancelRes.cancelled)
            assertFalse(cancelRes.rejected)
            assertNull(db.paymentDao().getPaymentsForTenantOnce(tenantId).find { it.id == reopenedClaim.id })
        }
    }

    @Test
    fun `mid-reversal exception rolls back entire SQLite transaction atomically`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 2200.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val rent = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.categoryEnum == PaymentCategory.RENT }
            val paidRes = repository.confirmPaymentsUnified(listOf(rent), emptyList(), false, 2200.0, PaymentMethod.BANK_TRANSFER, "", "ar")

            val collectionsBefore = db.paymentCollectionDao().getAllCollectionsOnce().size
            val auditsBefore = db.contractScheduleAuditDao().getAllAuditLogsOnce().size
            assertEquals(1, collectionsBefore)

            repository.midReversalFailureHook = {
                throw IllegalStateException("Simulated SQLite IO failure mid-reversal")
            }

            var caught = false
            try {
                repository.revertPaymentTransaction(paidRes.paidReceipt, "محاولة فاشلة", "ar")
            } catch (e: IllegalStateException) {
                caught = true
            }
            assertTrue("Expected simulated exception", caught)

            // Entire transaction must roll back: collections, installment, payment, and audits stay untouched
            assertEquals(collectionsBefore, db.paymentCollectionDao().getAllCollectionsOnce().size)
            assertEquals(auditsBefore, db.contractScheduleAuditDao().getAllAuditLogsOnce().size)
            val paymentAfter = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == paidRes.paidReceipt.id }
            assertEquals(PaymentStatus.PAID, paymentAfter.statusEnum)
            val instAfter = db.scheduledInstallmentDao().getByIdOnce(rent.installmentId!!)!!
            assertEquals(220_000L, instAfter.collectedHalalas)
            assertEquals(InstallmentStatus.PAID.name, instAfter.status)
        }
    }

    @Test
    fun `legacy markPaymentPaid and recordInstallmentCollection enforce ledger invariants`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 1500.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val rent = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.categoryEnum == PaymentCategory.RENT }
            val otherInst = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId).last()

            // Legacy pay + idempotent double pay
            repository.markPaymentPaid(rent)
            val afterFirstPay = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == rent.id }
            assertEquals(PaymentStatus.PAID, afterFirstPay.statusEnum)
            repository.markPaymentPaid(rent) // Idempotent!
            assertEquals(1, db.paymentCollectionDao().getByLegacyPaymentIdOnce(rent.id).size)

            val rev = repository.revertPaymentTransaction(afterFirstPay, "رجوع إرثي", "ar")
            assertTrue(rev.wasPaid)
            val legacyTxs = db.paymentCollectionDao().getByLegacyPaymentIdOnce(rent.id)
            assertEquals(1, legacyTxs.size)
            assertEquals(com.example.domain.payments.CollectionAllocationStatus.REVERSED.name, legacyTxs.single().allocationStatus)

            // Overpayment rejection & duplicate txKey guard on recordInstallmentCollection
            val overpay = repository.recordInstallmentCollection(
                installmentId = otherInst.id,
                amountHalalas = 200_000L,
                receiptNumber = "REC-OVP",
                paymentMethod = PaymentMethod.CASH,
                collectedAtMillis = System.currentTimeMillis(),
                transactionKey = "TX-TEST-1",
                overpaymentPolicy = OverpaymentHandlingPolicy.REJECT
            )
            assertTrue(overpay is InstallmentCollectionOperationResult.Rejected)

            val ok = repository.recordInstallmentCollection(
                installmentId = otherInst.id,
                amountHalalas = 100_000L,
                receiptNumber = "REC-OK-1",
                paymentMethod = PaymentMethod.CASH,
                collectedAtMillis = System.currentTimeMillis(),
                transactionKey = "TX-TEST-1"
            )
            assertTrue(ok is InstallmentCollectionOperationResult.Success)

            val dup = repository.recordInstallmentCollection(
                installmentId = otherInst.id,
                amountHalalas = 50_000L,
                receiptNumber = "REC-OK-2",
                paymentMethod = PaymentMethod.CASH,
                collectedAtMillis = System.currentTimeMillis(),
                transactionKey = "TX-TEST-1"
            )
            assertTrue(dup is InstallmentCollectionOperationResult.Rejected)
        }
    }

    @Test
    fun `phase3 multi-installment reversal creates one clean reopened claim per installment without combined bloat`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 2000.0, brokerageFee = 0.0, cycle = PaymentCycle.QUARTERLY)
            val rents = db.paymentDao().getPaymentsForTenantOnce(tenantId)
                .filter { it.categoryEnum == PaymentCategory.RENT }
                .sortedBy { it.dueDateMillis }
                .take(2)
            assertEquals(2, rents.size)
            val inst1Id = rents[0].installmentId!!
            val inst2Id = rents[1].installmentId!!

            val paidUnified = repository.confirmPaymentsUnified(
                sourcePayments = rents,
                extraItems = listOf(ExtraPaymentLineItem("مياه", 100.0)),
                isPartial = false,
                paidAmount = 4100.0,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                userNotes = "سداد قسطين مع مياه",
                languageCode = "ar"
            )
            val txsBeforeRev = db.paymentCollectionDao().getAllCollectionsOnce()
            assertEquals(3, txsBeforeRev.size) // 2 rent slices + 1 EXTRA slice

            val rev = repository.revertPaymentTransaction(paidUnified.paidReceipt, "شيك مرفوض", "ar")
            assertTrue(rev.wasPaid)
            assertEquals(3, rev.reversedTransactionsCount)
            assertEquals(2, rev.updatedInstallmentsCount)
            assertEquals(2, rev.reopenedClaimIds.size)

            val allPaymentsAfter = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            val reopenedClaims = allPaymentsAfter.filter { it.id in rev.reopenedClaimIds }
            assertEquals(2, reopenedClaims.size)
            assertTrue("No combined 4100.0 reopened claim allowed", reopenedClaims.none { it.amount > 2000.01 })
            val claim1 = reopenedClaims.first { it.installmentId == inst1Id }
            val claim2 = reopenedClaims.first { it.installmentId == inst2Id }
            assertTrue(claim1.isUnpaidOpen)
            assertTrue(claim2.isUnpaidOpen)
            assertEquals(2000.0, claim1.amount, 0.01)
            assertEquals(2000.0, claim2.amount, 0.01)

            val allTxsAfter = db.paymentCollectionDao().getAllCollectionsOnce()
            assertEquals(3, allTxsAfter.size) // No synthetic negative tx added, no row deleted
            assertTrue(allTxsAfter.all { it.allocationStatus == CollectionAllocationStatus.REVERSED.name })

            val inst1After = db.scheduledInstallmentDao().getByIdOnce(inst1Id)!!
            val inst2After = db.scheduledInstallmentDao().getByIdOnce(inst2Id)!!
            assertEquals(0L, inst1After.collectedHalalas)
            assertEquals(0L, inst2After.collectedHalalas)
            assertEquals(claim1.id, inst1After.legacyPaymentId)
            assertEquals(claim2.id, inst2After.legacyPaymentId)

            val audits = db.contractScheduleAuditDao().getAllAuditLogsOnce()
            assertTrue(audits.any { it.actionType == "REVERSE_PAYMENT_COLLECTION" && it.newValuesSummary.contains("reopenedClaimIds=") })
        }
    }

    @Test
    fun `phase3 reversing receipt with CARRY and REM slices reverses same root only and honors surviving sibling receipts`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 2000.0, brokerageFee = 0.0, cycle = PaymentCycle.QUARTERLY)
            val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
                .sortedBy { it.periodIndex }
            assertEquals(4, installments.size)
            val inst1 = installments[0]
            val inst2 = installments[1]
            val inst3 = installments[2]
            val inst4 = installments[3]

            // Remove auto-generated unpaid claims on inst1..inst4 so we control exact state cleanly
            val initialUnpaid = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            initialUnpaid.forEach { db.paymentDao().deletePayment(it) }
            installments.forEach { inst ->
                db.scheduledInstallmentDao().updateInstallment(inst.copy(legacyPaymentId = null))
            }

            val now = System.currentTimeMillis()
            // P1: PAID receipt 3000.0 with ALLOCATED on inst1 (2000), CARRY on inst2 (700), REM unallocated (300)
            val p1Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-P1",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.RENT.name,
                    amount = 3000.0,
                    dueDateMillis = inst1.dueDateMillis,
                    paidDateMillis = now - 5_000L,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    scheduleId = inst1.scheduleId,
                    installmentId = inst1.id,
                    notes = "[CREDIT_ROOT=LEGACY_TX_P1|ORIG_H=300000]"
                )
            )
            // Sibling P2 on same tenant: ALLOCATED 500.0 on inst2
            val p2Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-P2",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.RENT.name,
                    amount = 500.0,
                    dueDateMillis = inst2.dueDateMillis,
                    paidDateMillis = now - 4_000L,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    scheduleId = inst2.scheduleId,
                    installmentId = inst2.id
                )
            )
            // Sibling P3 on same tenant: unrepresented PAID 400.0 on inst3 (no V14 slices)
            val p3Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-P3",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.RENT.name,
                    amount = 400.0,
                    dueDateMillis = inst3.dueDateMillis,
                    paidDateMillis = now - 3_000L,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    scheduleId = inst3.scheduleId,
                    installmentId = inst3.id
                )
            )
            // Sibling P4 on same tenant (separate credit root): ALLOCATED on inst4 + REM unallocated
            val p4Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-P4",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.RENT.name,
                    amount = 600.0,
                    dueDateMillis = inst4.dueDateMillis,
                    paidDateMillis = now - 2_000L,
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    scheduleId = inst4.scheduleId,
                    installmentId = inst4.id
                )
            )

            // P1 slices: LEGACY_TX_<p1Id>, CARRY:LEGACY_TX_<p1Id>:v1:2, REM:LEGACY_TX_<p1Id>:v1
            val p1Root = "LEGACY_TX_$p1Id"
            val txP1AllocId = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = p1Root,
                    installmentId = inst1.id,
                    installmentKey = inst1.installmentKey,
                    tenantId = tenantId,
                    receiptNumber = "REC-P1",
                    amountHalalas = 200_000L,
                    collectedAtMillis = now - 5_000L,
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    notes = "[CREDIT_ROOT=$p1Root|ORIG_H=300000]",
                    legacyPaymentId = p1Id
                )
            )
            val txP1CarryId = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "CARRY:$p1Root:v1:${inst2.id}",
                    installmentId = inst2.id,
                    installmentKey = inst2.installmentKey,
                    tenantId = tenantId,
                    receiptNumber = "REC-P1",
                    amountHalalas = 70_000L,
                    collectedAtMillis = now - 5_000L,
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    notes = "ترحيل من $p1Root [CREDIT_ROOT=$p1Root|ORIG_H=300000]",
                    legacyPaymentId = null
                )
            )
            val txP1RemId = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "REM:$p1Root:v1",
                    installmentId = null,
                    installmentKey = null,
                    tenantId = tenantId,
                    receiptNumber = "REC-P1",
                    amountHalalas = 30_000L,
                    collectedAtMillis = now - 5_000L,
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                    notes = "فائض متبقي [CREDIT_ROOT=$p1Root|ORIG_H=300000]",
                    legacyPaymentId = null
                )
            )
            // P2 slice on inst2
            val txP2Id = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "LEGACY_TX_$p2Id",
                    installmentId = inst2.id,
                    installmentKey = inst2.installmentKey,
                    tenantId = tenantId,
                    receiptNumber = "REC-P2",
                    amountHalalas = 50_000L,
                    collectedAtMillis = now - 4_000L,
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    legacyPaymentId = p2Id
                )
            )
            // P4 slices (different root)
            val p4Root = "LEGACY_TX_$p4Id"
            val txP4AllocId = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = p4Root,
                    installmentId = inst4.id,
                    installmentKey = inst4.installmentKey,
                    tenantId = tenantId,
                    receiptNumber = "REC-P4",
                    amountHalalas = 30_000L,
                    collectedAtMillis = now - 2_000L,
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    notes = "[CREDIT_ROOT=$p4Root|ORIG_H=60000]",
                    legacyPaymentId = p4Id
                )
            )
            val txP4RemId = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "REM:$p4Root:v1",
                    installmentId = null,
                    installmentKey = null,
                    tenantId = tenantId,
                    receiptNumber = "REC-P4",
                    amountHalalas = 30_000L,
                    collectedAtMillis = now - 2_000L,
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                    notes = "فائض متبقي [CREDIT_ROOT=$p4Root|ORIG_H=60000]",
                    legacyPaymentId = null
                )
            )

            db.scheduledInstallmentDao().updateInstallment(inst1.copy(collectedHalalas = 200_000L, status = InstallmentStatus.PAID.name, legacyPaymentId = p1Id))
            db.scheduledInstallmentDao().updateInstallment(inst2.copy(collectedHalalas = 120_000L, status = InstallmentStatus.PARTIALLY_PAID.name, legacyPaymentId = p2Id))
            db.scheduledInstallmentDao().updateInstallment(inst4.copy(collectedHalalas = 30_000L, status = InstallmentStatus.PARTIALLY_PAID.name, legacyPaymentId = p4Id))

            val p1Entity = db.paymentDao().getAllPaymentsOnce().first { it.id == p1Id }
            val rev = repository.revertPaymentTransaction(p1Entity, "عكس جذر كامل", "ar")
            assertTrue(rev.wasPaid)
            assertEquals(3, rev.reversedTransactionsCount) // ALLOCATED + CARRY + REM of P1
            assertEquals(2, rev.updatedInstallmentsCount) // inst1 + inst2
            assertEquals(2, rev.reopenedClaimIds.size)

            val allTxs = db.paymentCollectionDao().getAllCollectionsOnce().associateBy { it.id }
            assertEquals(CollectionAllocationStatus.REVERSED.name, allTxs[txP1AllocId]!!.allocationStatus)
            assertEquals(CollectionAllocationStatus.REVERSED.name, allTxs[txP1CarryId]!!.allocationStatus)
            assertEquals(CollectionAllocationStatus.REVERSED.name, allTxs[txP1RemId]!!.allocationStatus)

            // Other receipts & roots for same tenant MUST remain untouched
            assertEquals(CollectionAllocationStatus.ALLOCATED.name, allTxs[txP2Id]!!.allocationStatus)
            assertEquals(CollectionAllocationStatus.ALLOCATED.name, allTxs[txP4AllocId]!!.allocationStatus)
            assertEquals(CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name, allTxs[txP4RemId]!!.allocationStatus)

            val paymentsAfter = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            assertEquals(PaymentStatus.REVERSED, paymentsAfter.first { it.id == p1Id }.statusEnum)
            assertEquals(PaymentStatus.PAID, paymentsAfter.first { it.id == p2Id }.statusEnum)
            assertEquals(PaymentStatus.PAID, paymentsAfter.first { it.id == p3Id }.statusEnum)
            assertEquals(PaymentStatus.PAID, paymentsAfter.first { it.id == p4Id }.statusEnum)

            // Inst1: 2000 - 0 = 2000.0 reopened claim; Inst2: 2000 - 500 (P2) = 1500.0 reopened claim
            val inst1After = db.scheduledInstallmentDao().getByIdOnce(inst1.id)!!
            val inst2After = db.scheduledInstallmentDao().getByIdOnce(inst2.id)!!
            assertEquals(0L, inst1After.collectedHalalas)
            assertEquals(50_000L, inst2After.collectedHalalas)
            assertEquals(InstallmentStatus.PARTIALLY_PAID.name, inst2After.status)

            val inst1Claim = paymentsAfter.first { it.id == inst1After.legacyPaymentId }
            val inst2Claim = paymentsAfter.first { it.id == inst2After.legacyPaymentId }
            assertTrue(inst1Claim.isUnpaidOpen)
            assertEquals(2000.0, inst1Claim.amount, 0.01)
            assertTrue(inst2Claim.isUnpaidOpen)
            assertEquals(1500.0, inst2Claim.amount, 0.01)

            // CashCreditProofResolver MUST treat P1's REM as ineligible (0L) while keeping P4's REM intact (30000L)
            val creditProof = CashCreditProofResolver.resolveAll(
                transactions = db.paymentCollectionDao().getAllCollectionsOnce(),
                payments = paymentsAfter,
                installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId),
                legalActions = emptyList(),
                auditLogs = db.contractScheduleAuditDao().getAllAuditLogsOnce()
            )
            val p1Proof = creditProof.assessments.firstOrNull { it.transaction.id == txP1RemId }
            if (p1Proof != null) {
                assertFalse(p1Proof.isEligible)
                assertEquals(0L, p1Proof.eligibleHalalas)
            }
            val p4Proof = creditProof.assessments.first { it.transaction.id == txP4RemId }
            assertTrue(p4Proof.isEligible)
            assertEquals(30_000L, p4Proof.eligibleHalalas)
        }
    }

    @Test
    fun `phase3 deletePayment on PAID routes through unified reversal and duplicate calls are strictly idempotent`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 1800.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val rent = db.paymentDao().getPaymentsForTenantOnce(tenantId)
                .first { it.categoryEnum == PaymentCategory.RENT }
            val inst1Id = rent.installmentId!!

            val paidRes = repository.confirmPaymentsUnified(
                sourcePayments = listOf(rent),
                extraItems = emptyList(),
                isPartial = false,
                paidAmount = 1800.0,
                paymentMethod = PaymentMethod.CASH,
                userNotes = "سداد نقدي",
                languageCode = "ar"
            )
            val stalePaidSnapshot = paidRes.paidReceipt
            // Add a REM slice tied to the same root to prove deletePayment(PAID) reverses REM slices too
            db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "REM:UNIFIED_TX_${stalePaidSnapshot.id}_$inst1Id:v1",
                    installmentId = null,
                    tenantId = tenantId,
                    receiptNumber = stalePaidSnapshot.receiptNumber,
                    amountHalalas = 20_000L,
                    collectedAtMillis = System.currentTimeMillis(),
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                    notes = "[CREDIT_ROOT=LEGACY_TX_${stalePaidSnapshot.id}]",
                    legacyPaymentId = null
                )
            )

            // Call deletePayment(PAID) instead of revertPaymentTransaction
            repository.deletePayment(stalePaidSnapshot)

            val paymentsAfterFirst = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            val preservedReversed = paymentsAfterFirst.find { it.id == stalePaidSnapshot.id }
            assertNotNull("deletePayment(PAID) must NOT physically delete historical receipt", preservedReversed)
            assertEquals(PaymentStatus.REVERSED, preservedReversed!!.statusEnum)
            assertNull(preservedReversed.paidDateMillis)

            val txsAfterFirst = db.paymentCollectionDao().getAllCollectionsOnce()
            assertEquals(2, txsAfterFirst.size)
            assertTrue(txsAfterFirst.all { it.allocationStatus == CollectionAllocationStatus.REVERSED.name })

            val instAfterFirst = db.scheduledInstallmentDao().getByIdOnce(inst1Id)!!
            assertEquals(0L, instAfterFirst.collectedHalalas)
            val reopenedClaimId = instAfterFirst.legacyPaymentId
            assertNotNull(reopenedClaimId)
            val reopenedClaim = paymentsAfterFirst.first { it.id == reopenedClaimId }
            assertTrue(reopenedClaim.isUnpaidOpen)
            assertEquals(1800.0, reopenedClaim.amount, 0.01)

            val auditCountAfterFirst = db.contractScheduleAuditDao().getAllAuditLogsOnce()
                .count { it.actionType == "REVERSE_PAYMENT_COLLECTION" }
            assertEquals(1, auditCountAfterFirst)

            // Duplicate calls via both deletePayment(stalePaidSnapshot) and revertPaymentTransaction(stale/reversed)
            repository.deletePayment(stalePaidSnapshot)
            val dupRev1 = repository.revertPaymentTransaction(stalePaidSnapshot, "تكرار 1", "ar")
            val dupRev2 = repository.revertPaymentTransaction(preservedReversed, "تكرار 2", "ar")
            assertTrue(dupRev1.alreadyProcessed)
            assertFalse(dupRev1.wasPaid)
            assertFalse(dupRev1.deletedUnpaid)
            assertTrue(dupRev2.alreadyProcessed)
            assertFalse(dupRev2.wasPaid)

            assertNotNull(db.paymentDao().getPaymentsForTenantOnce(tenantId).find { it.id == stalePaidSnapshot.id })
            assertEquals(
                1,
                db.contractScheduleAuditDao().getAllAuditLogsOnce()
                    .count { it.actionType == "REVERSE_PAYMENT_COLLECTION" }
            )
            assertEquals(
                1,
                db.paymentDao().getPaymentsForTenantOnce(tenantId).count { it.installmentId == inst1Id && it.isUnpaidOpen }
            )
        }
    }

    @Test
    fun `phase3 reversing UNIFIED_EXTRA receipt reverses own slices without altering rent installments or reopening rent claims`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 2400.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val rentList = db.paymentDao().getPaymentsForTenantOnce(tenantId)
                .filter { it.categoryEnum == PaymentCategory.RENT }
                .sortedBy { it.dueDateMillis }
            val firstRent = rentList[0]
            val inst1Id = firstRent.installmentId!!

            val paidRentRes = repository.confirmPaymentsUnified(
                sourcePayments = listOf(firstRent),
                extraItems = emptyList(),
                isPartial = false,
                paidAmount = 2400.0,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                userNotes = "سداد إيجار",
                languageCode = "ar"
            )

            // Independent UNIFIED_EXTRA PAID receipt for the same tenant
            val extraId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-EXT-1",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.OTHER_FEE.name,
                    amount = 150.0,
                    dueDateMillis = firstRent.dueDateMillis,
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    sourceSystem = "UNIFIED_EXTRA",
                    installmentId = null,
                    notes = "رسوم كهرباء إضافية"
                )
            )
            db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "UNIFIED_TX_${extraId}_EXTRA",
                    installmentId = null,
                    tenantId = tenantId,
                    receiptNumber = "REC-EXT-1",
                    amountHalalas = 15_000L,
                    collectedAtMillis = System.currentTimeMillis(),
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name,
                    legacyPaymentId = extraId
                )
            )
            val extraPaid = db.paymentDao().getAllPaymentsOnce().first { it.id == extraId }

            // Reverse UNIFIED_EXTRA
            val revExtra = repository.revertPaymentTransaction(extraPaid, "استرداد رسوم كهرباء", "ar")
            assertTrue(revExtra.wasPaid)
            assertNull(revExtra.reopenedClaimId)
            assertTrue(revExtra.reopenedClaimIds.isEmpty())
            assertEquals(0, revExtra.updatedInstallmentsCount)
            assertEquals(1, revExtra.reversedTransactionsCount)

            val extraAfter = db.paymentDao().getAllPaymentsOnce().first { it.id == extraId }
            assertEquals(PaymentStatus.REVERSED, extraAfter.statusEnum)
            assertNull(extraAfter.paidDateMillis)
            val extraSliceAfter = db.paymentCollectionDao().getByLegacyPaymentIdOnce(extraId).single()
            assertEquals(CollectionAllocationStatus.REVERSED.name, extraSliceAfter.allocationStatus)

            // Rent installment and rent receipt stay untouched
            val inst1AfterExtraRev = db.scheduledInstallmentDao().getByIdOnce(inst1Id)!!
            assertEquals(240_000L, inst1AfterExtraRev.collectedHalalas)
            assertEquals(InstallmentStatus.PAID.name, inst1AfterExtraRev.status)
            assertEquals(PaymentStatus.PAID, db.paymentDao().getAllPaymentsOnce().first { it.id == paidRentRes.paidReceipt.id }.statusEnum)

            // AuditLog logged for UNIFIED_EXTRA reversal
            val extraAudit = db.contractScheduleAuditDao().getAllAuditLogsOnce()
                .first { it.actionType == "REVERSE_PAYMENT_COLLECTION" }
            assertTrue(extraAudit.newValuesSummary.contains("unifiedExtra=true"))

            // Now add a second independent UNIFIED_EXTRA PAID receipt and reverse the RENT receipt: UNIFIED_EXTRA stays PAID!
            val extra2Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-EXT-2",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.OTHER_FEE.name,
                    amount = 200.0,
                    dueDateMillis = firstRent.dueDateMillis,
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    sourceSystem = "UNIFIED_EXTRA",
                    installmentId = null
                )
            )
            val revRent = repository.revertPaymentTransaction(paidRentRes.paidReceipt, "إلغاء الإيجار فقط", "ar")
            assertTrue(revRent.wasPaid)
            assertEquals(1, revRent.updatedInstallmentsCount)
            assertEquals(PaymentStatus.PAID, db.paymentDao().getAllPaymentsOnce().first { it.id == extra2Id }.statusEnum)
        }
    }

    @Test
    fun `phase3 reversal accounts for surviving unrepresented PAID receipt via effectiveCollectedAfterReversal`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 2000.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
                .sortedBy { it.periodIndex }
            val inst1 = installments[0]
            val inst2 = installments[1]

            // Clear auto-generated claims for clean isolated scenario
            db.paymentDao().getPaymentsForTenantOnce(tenantId).forEach { db.paymentDao().deletePayment(it) }
            installments.forEach { db.scheduledInstallmentDao().updateInstallment(it.copy(legacyPaymentId = null)) }

            val now = System.currentTimeMillis()
            // inst1 has: represented PAID receipt R1 (1000.0) + surviving unrepresented PAID receipt U1 (2000.0) -> effective remaining = 0 after reversing R1
            // inst2 has: represented PAID receipt R2 (1000.0) + surviving unrepresented PAID receipt U2 (1000.0) -> effective remaining = 1000.0 after reversing R2
            val r1Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-R1",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.RENT.name,
                    amount = 1000.0,
                    dueDateMillis = inst1.dueDateMillis,
                    paidDateMillis = now - 5_000L,
                    status = PaymentStatus.PAID.name,
                    scheduleId = inst1.scheduleId,
                    installmentId = inst1.id
                )
            )
            db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-U1",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.RENT.name,
                    amount = 2000.0,
                    dueDateMillis = inst1.dueDateMillis,
                    paidDateMillis = now - 2_000L,
                    status = PaymentStatus.PAID.name,
                    scheduleId = inst1.scheduleId,
                    installmentId = inst1.id
                )
            )
            db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "LEGACY_TX_$r1Id",
                    installmentId = inst1.id,
                    installmentKey = inst1.installmentKey,
                    tenantId = tenantId,
                    receiptNumber = "REC-R1",
                    amountHalalas = 100_000L,
                    collectedAtMillis = now - 5_000L,
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    legacyPaymentId = r1Id
                )
            )
            db.scheduledInstallmentDao().updateInstallment(inst1.copy(collectedHalalas = 100_000L, status = InstallmentStatus.PARTIALLY_PAID.name, legacyPaymentId = r1Id))

            val r2Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-R2",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.RENT.name,
                    amount = 1000.0,
                    dueDateMillis = inst2.dueDateMillis,
                    paidDateMillis = now - 5_000L,
                    status = PaymentStatus.PAID.name,
                    scheduleId = inst2.scheduleId,
                    installmentId = inst2.id
                )
            )
            db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-U2",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.RENT.name,
                    amount = 1000.0,
                    dueDateMillis = inst2.dueDateMillis,
                    paidDateMillis = now - 2_000L,
                    status = PaymentStatus.PAID.name,
                    scheduleId = inst2.scheduleId,
                    installmentId = inst2.id
                )
            )
            db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "LEGACY_TX_$r2Id",
                    installmentId = inst2.id,
                    installmentKey = inst2.installmentKey,
                    tenantId = tenantId,
                    receiptNumber = "REC-R2",
                    amountHalalas = 100_000L,
                    collectedAtMillis = now - 5_000L,
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    legacyPaymentId = r2Id
                )
            )
            db.scheduledInstallmentDao().updateInstallment(inst2.copy(collectedHalalas = 100_000L, status = InstallmentStatus.PARTIALLY_PAID.name, legacyPaymentId = r2Id))

            val r1Entity = db.paymentDao().getAllPaymentsOnce().first { it.id == r1Id }
            val rev1 = repository.revertPaymentTransaction(r1Entity, "عكس جزئي مع وجود سند آخر كامل", "ar")
            assertTrue(rev1.wasPaid)
            assertNull("No reopened claim when surviving unrepresented PAID covers expected amount", rev1.reopenedClaimId)
            assertTrue(rev1.reopenedClaimIds.isEmpty())
            assertTrue(db.paymentDao().getPaymentsForTenantOnce(tenantId).none { it.installmentId == inst1.id && it.isUnpaidOpen })

            val r2Entity = db.paymentDao().getAllPaymentsOnce().first { it.id == r2Id }
            val rev2 = repository.revertPaymentTransaction(r2Entity, "عكس جزئي مع وجود سند آخر نصف القسط", "ar")
            assertTrue(rev2.wasPaid)
            assertNotNull(rev2.reopenedClaimId)
            val inst2Claim = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == rev2.reopenedClaimId }
            assertEquals(1000.0, inst2Claim.amount, 0.01)
            assertTrue(inst2Claim.isUnpaidOpen)
        }
    }

    @Test
    fun `phase4 repository FIFO carryover splits eligible credit into T CARRY and REM preserving halalas audit log and ReportsAnalyticsEngine total`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 1500.0, brokerageFee = 0.0, cycle = PaymentCycle.QUARTERLY)
            val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
                .sortedBy { it.dueDateMillis }
            assertEquals(4, installments.size)
            val inst1 = installments[0]
            val inst2 = installments[1]
            val inst3 = installments[2]

            // Mark inst1 as PAID via its own payment so FIFO must skip inst1 and target inst2 (1500) + inst3 (1500)
            val inst1Pay = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.installmentId == inst1.id }
            repository.confirmPaymentsUnified(listOf(inst1Pay), emptyList(), false, 1500.0, PaymentMethod.CASH, "", "ar")

            // Add eligible unallocated historical cash credit of 3,500 SAR (should pay inst2 1500 + inst3 1500 and inst4 500 partial OR let's make it 3,500 vs 2 open: mark inst4 PAID or test all 3!)
            // Here 3 open installments (inst2, inst3, inst4 = 4500 total); let's test 2500 -> covers inst2 1500 + inst3 1000 partial, OR 5000 -> covers inst2+inst3+inst4 (4500) + 500 REM!
            val histPayId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-HIST-5000",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.ADVANCE.name,
                    amount = 5000.0,
                    dueDateMillis = RiyadhDate(2025, 12, 15).toStartOfDayMillis(),
                    paidDateMillis = RiyadhDate(2025, 12, 15).toStartOfDayMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    notes = "رصيد دفعة مقدمة",
                    sourceSystem = ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT
                )
            )
            val histTxId = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "LEGACY_TX_$histPayId",
                    installmentId = null,
                    installmentKey = null,
                    tenantId = tenantId,
                    receiptNumber = "REC-HIST-5000",
                    amountHalalas = 500_000L,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    collectedAtMillis = RiyadhDate(2025, 12, 15).toStartOfDayMillis(),
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                    legacyPaymentId = histPayId
                )
            )
            val paymentCountBefore = db.paymentDao().getPaymentsForTenantOnce(tenantId).size

            val result = repository.applyFifoCarryoverForTransaction(
                transactionId = histTxId,
                today = RiyadhDate(2026, 2, 1)
            )
            assertTrue(result.applied)
            assertFalse(result.alreadyProcessed)
            assertEquals(450_000L, result.allocatedTotalHalalas)
            assertEquals(50_000L, result.remainingSurplusHalalas)

            // No new PaymentEntity receipt created, no historical record deleted!
            assertEquals(paymentCountBefore, db.paymentDao().getPaymentsForTenantOnce(tenantId).size)

            val allTxs = db.paymentCollectionDao().getAllCollectionsOnce()
            val updatedT = allTxs.first { it.id == histTxId }
            assertEquals(inst2.id, updatedT.installmentId)
            assertEquals(CollectionAllocationStatus.ALLOCATED.name, updatedT.allocationStatus)
            assertEquals(150_000L, updatedT.amountHalalas)

            val carry3 = allTxs.first { it.transactionKey == "CARRY:LEGACY_TX_$histPayId:v1:${inst3.id}" }
            assertEquals(CollectionAllocationStatus.ALLOCATED.name, carry3.allocationStatus)
            assertEquals(150_000L, carry3.amountHalalas)
            assertEquals(histPayId, carry3.legacyPaymentId)

            val rem = allTxs.first { it.transactionKey == "REM:LEGACY_TX_$histPayId:v1" }
            assertNull(rem.installmentId)
            assertEquals(CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name, rem.allocationStatus)
            assertEquals(50_000L, rem.amountHalalas)
            assertEquals(histPayId, rem.legacyPaymentId)

            // ReportsAnalyticsEngine total collected MUST remain exact cash inflow (1500 + 5000 = 6500), never inflated!
            val report = ReportsAnalyticsEngine.build(
                properties = db.propertyDao().getAllPropertiesOnce(),
                units = db.unitDao().getAllUnitsOnce(),
                tenants = db.tenantDao().getAllTenantsOnce(),
                payments = db.paymentDao().getAllPaymentsOnce(),
                expenses = emptyList(),
                paymentSchedules = db.paymentScheduleDao().getAllSchedulesOnce(),
                scheduledInstallments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
                paymentCollections = allTxs,
                legalActions = emptyList(),
                sequenceResolution = PaymentSequenceResolver.resolve(
                    payments = db.paymentDao().getAllPaymentsOnce(),
                    schedules = db.paymentScheduleDao().getAllSchedulesOnce(),
                    installments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
                    collections = allTxs,
                    customSchedules = emptyList()
                ),
                filter = ReportPeriodFilter(preset = ReportPeriodPreset.ALL_RECORDS)
            )
            assertEquals(6000.0, report.kpis.collectedTotal, 0.01)
            assertEquals(500.0, report.kpis.advanceCollectedTotal, 0.01)
            assertEquals(6500.0, report.kpis.grossCashInflowTotal, 0.01)

            val auditLogsAfter = db.contractScheduleAuditDao().getAllAuditLogsOnce()
            assertTrue(auditLogsAfter.any { it.actionType == "FIFO_CREDIT_CARRYOVER" && it.tenantId == tenantId })

            // Idempotency: immediate second call does nothing and creates no duplicate REM/CARRY/audit
            val auditCountBefore = auditLogsAfter.size
            val repeatRes = repository.applyFifoCarryoverForTenant(tenantId, today = RiyadhDate(2026, 2, 1))
            assertFalse(repeatRes.applied)
            assertTrue(repeatRes.alreadyProcessed)
            assertEquals(auditCountBefore, db.contractScheduleAuditDao().getAllAuditLogsOnce().size)
        }
    }

    @Test
    fun `phase4 renewTenantContract auto-carries REM credit FIFO and reversal disables entire root`() {
        runBlocking {
            val tenantId = seedTenantWithRentAndFee(rent = 2000.0, brokerageFee = 0.0, cycle = PaymentCycle.SEMI_ANNUALLY)
            val initialInsts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId).sortedBy { it.dueDateMillis }
            assertEquals(2, initialInsts.size)

            // Eligible historical cash credit 5,000 SAR (> 4,000 SAR total of the 2 initial installments)
            val creditPayId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-CR-5000",
                    tenantId = tenantId,
                    tenantNameSnapshot = "أحمد السعيد",
                    category = PaymentCategory.ADVANCE.name,
                    amount = 5000.0,
                    dueDateMillis = RiyadhDate(2025, 12, 20).toStartOfDayMillis(),
                    paidDateMillis = RiyadhDate(2025, 12, 20).toStartOfDayMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    sourceSystem = ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT
                )
            )
            db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "LEGACY_TX_$creditPayId",
                    installmentId = null,
                    tenantId = tenantId,
                    receiptNumber = "REC-CR-5000",
                    amountHalalas = 500_000L,
                    paymentMethod = PaymentMethod.CASH.name,
                    collectedAtMillis = RiyadhDate(2025, 12, 20).toStartOfDayMillis(),
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                    legacyPaymentId = creditPayId
                )
            )

            // First carryover allocates 4,000 SAR across the 2 initial installments and leaves 1,000 SAR in REM:v1
            val firstRes = repository.applyFifoCarryoverForTenant(tenantId, today = RiyadhDate(2026, 2, 1))
            assertTrue(firstRes.applied)
            assertEquals(400_000L, firstRes.allocatedTotalHalalas)
            assertEquals(100_000L, firstRes.remainingSurplusHalalas)

            // Renew contract for 6 months (2027-01-01..2027-06-30) -> renewal automatically carries over the 1,000 SAR REM:v1 onto first renewal installment!
            val tenantEntity = db.tenantDao().getTenantById(tenantId)!!
            repository.renewTenantContract(
                tenant = tenantEntity,
                newEndMillis = RiyadhDate(2027, 6, 30).toEndOfDayMillis(),
                newRentAmount = 2000.0,
                languageCode = "ar"
            )

            val renewedInsts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
                .filter { it.dueDateIso >= "2027-01-01" && it.status != InstallmentStatus.CANCELLED.name }
                .sortedBy { it.dueDateMillis }
            assertTrue(renewedInsts.isNotEmpty())
            val firstRenewed = renewedInsts.first()
            assertEquals(100_000L, firstRenewed.collectedHalalas)
            assertEquals(InstallmentStatus.PARTIALLY_PAID.name, firstRenewed.status)

            // Now reverse the original credit receipt: Phase 3 MUST reverse T + CARRY + REM across both initial and renewed installments!
            val creditPayment = db.paymentDao().getAllPaymentsOnce().first { it.id == creditPayId }
            val rev = repository.revertPaymentTransaction(creditPayment, "إلغاء الدفعة المقدمة", "ar")
            assertTrue(rev.wasPaid)
            assertEquals(3, rev.reversedTransactionsCount) // T (inst1) + CARRY (inst2) + REM:v1 (now on firstRenewed)
            assertEquals(0L, db.scheduledInstallmentDao().getByIdOnce(initialInsts[0].id)!!.collectedHalalas)
            assertEquals(0L, db.scheduledInstallmentDao().getByIdOnce(initialInsts[1].id)!!.collectedHalalas)
            assertEquals(0L, db.scheduledInstallmentDao().getByIdOnce(firstRenewed.id)!!.collectedHalalas)

            // Attempting carryover again after reversal must be a strict no-op (zero reuse of reversed root!)
            val postReversalCarry = repository.applyFifoCarryoverForTenant(tenantId, today = RiyadhDate(2027, 1, 5))
            assertFalse(postReversalCarry.applied)
            assertTrue(postReversalCarry.alreadyProcessed)
        }
    }
}
