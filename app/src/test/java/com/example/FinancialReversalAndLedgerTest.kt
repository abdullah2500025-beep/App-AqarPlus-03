package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ExtraPaymentLineItem
import com.example.data.local.InstallmentCollectionOperationResult
import com.example.data.local.PaymentCategory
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
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.OverpaymentHandlingPolicy
import com.example.domain.payments.PaymentSequenceResolver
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
}
