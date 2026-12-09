package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.Migration13To14Executor
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PendingReviewConfirmationResult
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.data.local.InstallmentCollectionOperationResult
import com.example.data.local.toDomain
import com.example.domain.payments.CollectionAllocationEngine
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.CollectionOutcome
import com.example.domain.payments.CollectionRejectionReason
import com.example.domain.payments.CollectionRequest
import com.example.domain.payments.ContractScheduleLifecycleEngine
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.LegacyScheduleReconciler
import com.example.domain.payments.OverpaymentHandlingPolicy
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.ScheduleModificationOutcome
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.ui.HeroDashboardStatsCalculator
import com.example.ui.HeroPeriodKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class Phase1AccountingReconciliationFixesTest {

    private lateinit var context: Application
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var originalTimeZone: TimeZone
    private val openDbs = mutableListOf<AppDatabase>()
    private val dbNames = mutableListOf<String>()

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        context = ApplicationProvider.getApplicationContext()
        settingsStore = SettingsDataStore(context)
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
    }

    @After
    fun tearDown() {
        openDbs.forEach { runCatching { it.close() } }
        openDbs.clear()
        dbNames.forEach { context.deleteDatabase(it) }
        dbNames.clear()
        runCatching { AppDatabase.resetInstanceForTest() }
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
        TimeZone.setDefault(originalTimeZone)
    }

    private fun createIsolatedRepo(prefix: String = "phase1_fix"): Pair<AppDatabase, PropertyRepository> {
        val name = "${prefix}_${System.nanoTime()}.db"
        dbNames.add(name)
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .allowMainThreadQueries()
            .build()
        openDbs.add(db)
        Migration13To14Executor.installIntegrityTriggers(db.openHelper.writableDatabase)
        return db to PropertyRepository(context, db, settingsStore)
    }

    private fun d(year: Int, month: Int, day: Int): Long =
        RiyadhDate(year, month, day).toStartOfDayMillis()

    private suspend fun seedFourPendingAndOptionalConfirmed(
        db: AppDatabase,
        confirmedCount: Int = 0,
        perInstallmentHalalas: Long = 100_000L
    ): Triple<Long, List<Long>, Long> {
        val propId = db.propertyDao().insertProperty(
            PropertyEntity(name = "برج الأفق", location = "الرياض", propertyType = PropertyType.APARTMENT_BUILDING.name)
        )
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 1000.0, rentBasis = RentBasis.MONTHLY.name)
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "فيصل السبيعي",
                primaryPhone = "0551112233",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = d(2026, 1, 1),
                leaseEndMillis = d(2026, 12, 31),
                rentAmount = perInstallmentHalalas / 100.0,
                paymentCycle = PaymentCycle.MONTHLY.name
            )
        )
        val scheduleId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-P1-${System.nanoTime()}",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = d(2026, 1, 1),
                leaseEndMillis = d(2026, 12, 31),
                baseAmountHalalas = perInstallmentHalalas,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = confirmedCount * perInstallmentHalalas,
                sourceOrigin = "LEGACY_MIGRATION"
            )
        )

        val insertedIds = mutableListOf<Long>()
        val total = confirmedCount + 4
        for (idx in 1..total) {
            val isConfirmed = idx <= confirmedCount
            val due = RiyadhDate(2026, idx, 1)
            val id = db.scheduledInstallmentDao().insertInstallment(
                ScheduledInstallmentEntity(
                    installmentKey = "INST-P1-$scheduleId-$idx",
                    scheduleId = scheduleId,
                    scheduleKey = "SCH-P1-$scheduleId",
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    tenantNameSnapshot = "فيصل السبيعي",
                    propertyNameSnapshot = "برج الأفق",
                    unitNumberSnapshot = "101",
                    periodIndex = idx,
                    category = PaymentCategory.RENT.name,
                    title = "قسط رقم $idx",
                    dueDateIso = due.toIsoDate(),
                    dueDateMillis = due.toStartOfDayMillis(),
                    periodStartMillis = due.toStartOfDayMillis(),
                    periodEndMillis = RiyadhDate(2026, idx, 28).toStartOfDayMillis(),
                    expectedHalalas = perInstallmentHalalas,
                    collectedHalalas = 0L,
                    status = InstallmentStatus.SCHEDULED.name,
                    approvalState = if (isConfirmed) {
                        InstallmentApprovalState.CONFIRMED.name
                    } else {
                        InstallmentApprovalState.PENDING_REVIEW.name
                    },
                    originType = if (isConfirmed) {
                        InstallmentOriginType.LEGACY_PAYMENT.name
                    } else {
                        InstallmentOriginType.MIGRATION_BACKFILL.name
                    }
                )
            )
            insertedIds.add(id)
        }
        return Triple(scheduleId, insertedIds, tenantId)
    }

    @Test
    fun `01 pending review installments are excluded from parent schedule totalScheduledHalalas`() = runBlocking {
        val (db, _) = createIsolatedRepo("t01")
        val (scheduleId, instIds, _) = seedFourPendingAndOptionalConfirmed(db, confirmedCount = 0, perInstallmentHalalas = 150_000L)

        val initialSchedule = db.paymentScheduleDao().getAllSchedulesOnce().single { it.id == scheduleId }
        assertEquals(0L, initialSchedule.totalScheduledHalalas)

        val domainSchedule = initialSchedule.toDomain()
        val domainInstallments = db.scheduledInstallmentDao().getAllInstallmentsOnce().map { it.toDomain() }
        assertEquals(4, domainInstallments.size)

        val renewalOutcome = ContractScheduleLifecycleEngine.modifyOrRenewSchedule(
            existingSchedule = domainSchedule.copy(totalScheduledHalalas = 600_000L),
            existingInstallments = domainInstallments,
            newLeaseEndMillis = d(2026, 6, 30),
            newRentAmountHalalas = 150_000L,
            newCycle = PaymentCycle.MONTHLY,
            effectiveFromDate = RiyadhDate(2026, 5, 1),
            reason = "اختبار استبعاد الأقساط غير المعتمدة من الإجمالي",
            tenantNameSnapshot = "فيصل السبيعي"
        )
        assertTrue(renewalOutcome is ScheduleModificationOutcome.Success)
        val success = renewalOutcome as ScheduleModificationOutcome.Success

        val expectedConfirmedSum = success.resultingInstallments
            .filter { it.status != InstallmentStatus.CANCELLED && it.approvalState == InstallmentApprovalState.CONFIRMED }
            .sumOf { it.expectedHalalas }
        assertEquals(expectedConfirmedSum, success.updatedSchedule.totalScheduledHalalas)
        val pendingCount = success.resultingInstallments.count { it.approvalState == InstallmentApprovalState.PENDING_REVIEW }
        assertEquals(4, pendingCount)
        assertFalse(success.updatedSchedule.totalScheduledHalalas >= expectedConfirmedSum + 600_000L)
        assertEquals(4, instIds.size)
    }

    @Test
    fun `02 confirming one pending review installment updates only that installment and schedule total cleanly`() = runBlocking {
        val (db, repo) = createIsolatedRepo("t02")
        // 1 CONFIRMED (100_000) + 4 PENDING_REVIEW (100_000 each) -> initial totalScheduledHalalas = 100_000
        val (scheduleId, instIds, _) = seedFourPendingAndOptionalConfirmed(db, confirmedCount = 1, perInstallmentHalalas = 100_000L)
        val confirmedId = instIds[0]
        val firstPendingId = instIds[1]
        val otherPendingIds = instIds.drop(2)

        val result = repo.confirmPendingReviewInstallment(
            installmentId = firstPendingId,
            approvedBy = "المدير المالي",
            reviewNote = "اعتماد قسط شهر فبراير",
            today = RiyadhDate(2026, 1, 15)
        )
        assertTrue(result is PendingReviewConfirmationResult.Confirmed)
        val confirmedRes = result as PendingReviewConfirmationResult.Confirmed
        assertEquals(InstallmentApprovalState.CONFIRMED.name, confirmedRes.updatedInstallment.approvalState)
        assertEquals(200_000L, confirmedRes.updatedSchedule?.totalScheduledHalalas)

        val persistedSchedule = db.paymentScheduleDao().getAllSchedulesOnce().single { it.id == scheduleId }
        assertEquals(200_000L, persistedSchedule.totalScheduledHalalas)

        val allInst = db.scheduledInstallmentDao().getAllInstallmentsOnce().associateBy { it.id }
        assertEquals(InstallmentApprovalState.CONFIRMED.name, allInst[confirmedId]?.approvalState)
        assertEquals(InstallmentApprovalState.CONFIRMED.name, allInst[firstPendingId]?.approvalState)
        otherPendingIds.forEach { pid ->
            assertEquals(InstallmentApprovalState.PENDING_REVIEW.name, allInst[pid]?.approvalState)
            assertEquals(0L, allInst[pid]?.collectedHalalas)
        }
    }

    @Test
    fun `03 collecting against pending review installment is rejected across domain and repository layers`() = runBlocking {
        val (db, repo) = createIsolatedRepo("t03")
        val (_, instIds, tenantId) = seedFourPendingAndOptionalConfirmed(db, confirmedCount = 0, perInstallmentHalalas = 200_000L)
        val pendingInstId = instIds.first()
        val pendingInstEntity = db.scheduledInstallmentDao().getByIdOnce(pendingInstId)!!

        // 1. Domain CollectionAllocationEngine rejection
        val domainRes = CollectionAllocationEngine.applyCollection(
            installment = pendingInstEntity.toDomain(),
            existingTransactions = emptyList(),
            request = CollectionRequest(
                transactionKey = "TX-DOM-BLOCK",
                receiptNumber = "REC-BLOCK-1",
                amountHalalas = 200_000L,
                paymentMethod = PaymentMethod.CASH,
                collectedAtMillis = d(2026, 1, 5)
            ),
            today = RiyadhDate(2026, 1, 5)
        )
        assertTrue(domainRes is CollectionOutcome.Rejected)
        assertEquals(CollectionRejectionReason.INSTALLMENT_PENDING_REVIEW, (domainRes as CollectionOutcome.Rejected).reason)

        // 2. Repository recordInstallmentCollection rejection
        val directRes = repo.recordInstallmentCollection(
            installmentId = pendingInstId,
            amountHalalas = 200_000L,
            receiptNumber = "REC-BLOCK-2",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            collectedAtMillis = d(2026, 1, 5),
            today = RiyadhDate(2026, 1, 5)
        )
        assertTrue(directRes is InstallmentCollectionOperationResult.Rejected)
        assertEquals("INSTALLMENT_PENDING_REVIEW", (directRes as InstallmentCollectionOperationResult.Rejected).code)

        // 3. Repository allocateUnallocatedCollectionToInstallment rejection
        val unallocTxId = db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "TX-UNALLOC-1",
                installmentId = null,
                tenantId = tenantId,
                receiptNumber = "REC-UNALLOC-1",
                amountHalalas = 200_000L,
                paymentMethod = PaymentMethod.CASH.name,
                collectedAtMillis = d(2026, 1, 5),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name
            )
        )
        val allocRes = repo.allocateUnallocatedCollectionToInstallment(
            transactionId = unallocTxId,
            targetInstallmentId = pendingInstId,
            today = RiyadhDate(2026, 1, 5)
        )
        assertTrue(allocRes is InstallmentCollectionOperationResult.Rejected)
        assertEquals("INSTALLMENT_PENDING_REVIEW", (allocRes as InstallmentCollectionOperationResult.Rejected).code)

        // 4. Legacy PaymentEntity linked to PENDING_REVIEW installment -> markPaymentPaid & confirmPaymentsUnified rejected
        val linkedPaymentId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "PEND-LEGACY-PR",
                tenantId = tenantId,
                tenantNameSnapshot = "فيصل السبيعي",
                installmentId = pendingInstId,
                category = PaymentCategory.RENT.name,
                amount = 2000.0,
                dueDateMillis = pendingInstEntity.dueDateMillis,
                status = PaymentStatus.PENDING.name
            )
        )
        val linkedPayment = db.paymentDao().getAllPaymentsOnce().single { it.id == linkedPaymentId }

        var markPaidFailed = false
        try {
            repo.markPaymentPaid(linkedPayment)
        } catch (e: IllegalStateException) {
            markPaidFailed = true
        }
        assertTrue("Expected markPaymentPaid to throw for PENDING_REVIEW installment", markPaidFailed)

        var unifiedFailed = false
        try {
            repo.confirmPaymentsUnified(
                sourcePayments = listOf(linkedPayment),
                extraItems = emptyList(),
                isPartial = false,
                paidAmount = 2000.0,
                paymentMethod = PaymentMethod.CASH,
                userNotes = "",
                languageCode = "ar"
            )
        } catch (e: IllegalStateException) {
            unifiedFailed = true
        }
        assertTrue("Expected confirmPaymentsUnified to throw for PENDING_REVIEW installment", unifiedFailed)
    }

    @Test
    fun `04 rejected pending review collection leaves zero transactions zero payment mutations and zero receipts`() = runBlocking {
        val (db, repo) = createIsolatedRepo("t04")
        val (_, instIds, tenantId) = seedFourPendingAndOptionalConfirmed(db, confirmedCount = 0, perInstallmentHalalas = 300_000L)
        val pendingInstId = instIds.first()
        val pendingInst = db.scheduledInstallmentDao().getByIdOnce(pendingInstId)!!

        val legacyPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "ORIG-PEND-1",
                tenantId = tenantId,
                tenantNameSnapshot = "فيصل السبيعي",
                installmentId = pendingInstId,
                category = PaymentCategory.RENT.name,
                amount = 3000.0,
                dueDateMillis = pendingInst.dueDateMillis,
                status = PaymentStatus.PENDING.name
            )
        )
        val paymentBefore = db.paymentDao().getAllPaymentsOnce().single { it.id == legacyPayId }
        val txCountBefore = db.paymentCollectionDao().getAllCollectionsOnce().size
        val paymentsCountBefore = db.paymentDao().getAllPaymentsOnce().size

        // Attempt direct collection
        val directRes = repo.recordInstallmentCollection(
            installmentId = pendingInstId,
            amountHalalas = 300_000L,
            receiptNumber = "REC-SHOULD-NOT-EXIST",
            paymentMethod = PaymentMethod.CASH,
            collectedAtMillis = d(2026, 2, 1)
        )
        assertTrue(directRes is InstallmentCollectionOperationResult.Rejected)

        // Attempt unified confirmation
        runCatching {
            repo.confirmPaymentsUnified(
                sourcePayments = listOf(paymentBefore),
                extraItems = emptyList(),
                isPartial = true,
                paidAmount = 1000.0,
                paymentMethod = PaymentMethod.CASH,
                userNotes = "",
                languageCode = "ar"
            )
        }

        val txAfter = db.paymentCollectionDao().getAllCollectionsOnce()
        val paymentsAfter = db.paymentDao().getAllPaymentsOnce()
        val instAfter = db.scheduledInstallmentDao().getByIdOnce(pendingInstId)!!

        assertEquals(txCountBefore, txAfter.size)
        assertEquals(paymentsCountBefore, paymentsAfter.size)
        assertEquals(PaymentStatus.PENDING.name, paymentsAfter.single { it.id == legacyPayId }.status)
        assertEquals("ORIG-PEND-1", paymentsAfter.single { it.id == legacyPayId }.receiptNumber)
        assertEquals(0L, instAfter.collectedHalalas)
        assertEquals(InstallmentApprovalState.PENDING_REVIEW.name, instAfter.approvalState)
    }

    @Test
    fun `05 paid and pending in same period resolves without duplicate obligations emits conflict issue and preserves paid records`() = runBlocking {
        val prop = PropertyEntity(id = 1L, name = "مجمع الياسمين", location = "الرياض", propertyType = PropertyType.APARTMENT_BUILDING.name)
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "A1", status = UnitStatus.OCCUPIED.name, rentAmount = 2000.0, rentBasis = RentBasis.MONTHLY.name)
        val tenant = TenantEntity(
            id = 100L,
            propertyId = 1L,
            unitId = 10L,
            fullName = "خالد الدوسري",
            primaryPhone = "0501234567",
            leaseStartMillis = d(2026, 1, 1),
            leaseEndMillis = d(2026, 2, 28),
            rentAmount = 2000.0,
            paymentCycle = PaymentCycle.MONTHLY.name
        )

        // Period 1 (Jan 2026): BOTH a PAID 1,200 payment AND a PENDING 2,000 payment (same period conflict!)
        val janPaid = PaymentEntity(
            id = 501L,
            receiptNumber = "REC-JAN-PAID",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantNameSnapshot = "خالد الدوسري",
            category = PaymentCategory.RENT.name,
            amount = 1200.0,
            dueDateMillis = d(2026, 1, 5),
            paidDateMillis = d(2026, 1, 5),
            status = PaymentStatus.PAID.name
        )
        val janPending = PaymentEntity(
            id = 502L,
            receiptNumber = "PEND-JAN",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantNameSnapshot = "خالد الدوسري",
            category = PaymentCategory.RENT.name,
            amount = 2000.0,
            dueDateMillis = d(2026, 1, 12),
            status = PaymentStatus.PENDING.name
        )

        val plan = LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(janPaid, janPending),
            customSchedules = emptyList(),
            today = RiyadhDate(2026, 1, 20)
        )

        val janConflictIssues = plan.issues.filter { it.code == "PAID_PENDING_SAME_PERIOD_CONFLICT" }
        assertTrue("Expected conflict issue when PAID and PENDING share same period", janConflictIssues.isNotEmpty())

        // January slot must NOT emit 2 competing obligations (neither double-due nor paid+unpaid side-by-side duplicate)
        val janInstallments = plan.installments.filter { it.dueDate.year == 2026 && it.dueDate.month == 1 }
        assertEquals(1, janInstallments.size)
        val singleJan = janInstallments.single()
        assertEquals(InstallmentStatus.PARTIALLY_PAID, singleJan.status)
        assertEquals(InstallmentApprovalState.PENDING_REVIEW, singleJan.approvalState)
        assertEquals(200_000L, singleJan.expectedHalalas)
        assertEquals(120_000L, singleJan.collectedHalalas)

        val paidTx = plan.transactions.single { it.legacyPaymentId == 501L }
        assertEquals("REC-JAN-PAID", paidTx.receiptNumber)
        assertEquals(120_000L, paidTx.amountHalalas)

        // Also test Repository syncTenantPaymentsAndScheduleLocked: paid receipt in Jan blocks regenerating Jan PENDING payment
        val (db, repo) = createIsolatedRepo("t05_repo")
        val pId = db.propertyDao().insertProperty(PropertyEntity(name = "برج النخيل", location = "جدة"))
        val uId = db.unitDao().insertUnit(UnitEntity(propertyId = pId, unitNumber = "202", rentAmount = 2000.0, status = UnitStatus.VACANT.name))
        val savedTenantId = repo.saveTenantWithSchedule(
            tenant = TenantEntity(
                fullName = "سعد الحربي",
                primaryPhone = "0559998877",
                propertyId = pId,
                unitId = uId,
                leaseStartMillis = d(2026, 1, 1),
                leaseEndMillis = d(2026, 3, 31),
                rentAmount = 2000.0,
                paymentCycle = PaymentCycle.MONTHLY.name
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true
        )
        val firstTenantPay = db.paymentDao().getAllPaymentsOnce().single {
            RiyadhDate.fromEpochMillis(it.dueDateMillis).month == 1
        }
        repo.markPaymentPaid(firstTenantPay)

        // Edit tenant contract (different rent/name) -> must NOT emit another PENDING for paid Jan period
        val reloadedTenant = db.tenantDao().getTenantById(savedTenantId)!!
        repo.saveTenantWithSchedule(
            tenant = reloadedTenant.copy(fullName = "سعد الحربي المعدل"),
            customItems = emptyList(),
            generateInitialSchedulePayments = true
        )
        val janPaymentsAfterUpdate = db.paymentDao().getAllPaymentsOnce().filter {
            it.tenantId == savedTenantId && RiyadhDate.fromEpochMillis(it.dueDateMillis).month == 1
        }
        assertEquals(1, janPaymentsAfterUpdate.size)
        assertEquals(PaymentStatus.PAID.name, janPaymentsAfterUpdate.single().status)
    }

    @Test
    fun `06 duplicate and blank receipt numbers are preserved verbatim across reconciliation and reporting`() {
        val prop = PropertyEntity(id = 1L, name = "عمارة النور", location = "الدمام")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "301", rentAmount = 1500.0, rentBasis = RentBasis.MONTHLY.name)
        val tenant = TenantEntity(
            id = 200L,
            propertyId = 1L,
            unitId = 10L,
            fullName = "عمر القحطاني",
            primaryPhone = "0504445566",
            leaseStartMillis = d(2026, 1, 1),
            leaseEndMillis = d(2026, 3, 31),
            rentAmount = 1500.0,
            paymentCycle = PaymentCycle.MONTHLY.name
        )
        val p1 = PaymentEntity(
            id = 1L, receiptNumber = "REC-DUP", tenantId = 200L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "عمر القحطاني", amount = 1500.0,
            dueDateMillis = d(2026, 1, 1), paidDateMillis = d(2026, 1, 1), status = PaymentStatus.PAID.name
        )
        val p2 = PaymentEntity(
            id = 2L, receiptNumber = "REC-DUP", tenantId = 200L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "عمر القحطاني", amount = 1500.0,
            dueDateMillis = d(2026, 2, 1), paidDateMillis = d(2026, 2, 1), status = PaymentStatus.PAID.name
        )
        val p3Blank = PaymentEntity(
            id = 3L, receiptNumber = "", tenantId = 200L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "عمر القحطاني", amount = 1500.0,
            dueDateMillis = d(2026, 3, 1), paidDateMillis = d(2026, 3, 1), status = PaymentStatus.PAID.name
        )

        val plan = LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(p1, p2, p3Blank),
            customSchedules = emptyList(),
            today = RiyadhDate(2026, 3, 10)
        )
        assertTrue(plan.canMigrateSafely)
        assertTrue(plan.issues.any { it.code == "DUPLICATE_RECEIPT_NUMBER" })
        assertEquals(3, plan.transactions.size)
        assertEquals(2, plan.transactions.count { it.receiptNumber == "REC-DUP" })
        assertEquals(1, plan.transactions.count { it.receiptNumber == "" })

        val snapshot = ReportsAnalyticsEngine.build(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(p1, p2, p3Blank),
            expenses = emptyList(),
            paymentSchedules = emptyList(),
            scheduledInstallments = emptyList(),
            paymentCollections = emptyList(),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolution(emptyMap(), emptyMap(), tenantProgressById = emptyMap()),
            filter = ReportPeriodFilter()
        )
        assertEquals(4500.0, snapshot.kpis.rentCollectedTotal, 0.01)
    }

    @Test
    fun `07 reports and dashboard strictly separate rent from advance deposit brokerage multi-line fees unallocated and pending review`() {
        val now = d(2026, 3, 15)
        val prop = PropertyEntity(id = 1L, name = "مجمع الواحة", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        val tenant = TenantEntity(
            id = 100L, propertyId = 1L, unitId = 10L, fullName = "ماجد",
            primaryPhone = "0500000001", leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = 3000.0
        )

        val payments = listOf(
            // Pure rent PAID 3,000 + multi-line receipt total 2,100 (2,000 RENT + 100 water fee)
            PaymentEntity(
                id = 1L, receiptNumber = "R-RENT", tenantId = 100L, propertyId = 1L, unitId = 10L,
                tenantNameSnapshot = "ماجد", category = PaymentCategory.RENT.name, amount = 3000.0,
                dueDateMillis = now, paidDateMillis = now, status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 2L, receiptNumber = "R-MULTI", tenantId = 100L, propertyId = 1L, unitId = 10L,
                tenantNameSnapshot = "ماجد", category = PaymentCategory.RENT.name, amount = 2100.0,
                dueDateMillis = now, paidDateMillis = now, status = PaymentStatus.PAID.name,
                notes = "سداد إيجار\nبنود مضافة: + مياه (100)"
            ),
            // Brokerage fee PAID 500
            PaymentEntity(
                id = 3L, receiptNumber = "R-BRK", tenantId = 100L, propertyId = 1L, unitId = 10L,
                tenantNameSnapshot = "ماجد", category = PaymentCategory.BROKERAGE_FEE.name, amount = 500.0,
                dueDateMillis = now, paidDateMillis = now, status = PaymentStatus.PAID.name
            ),
            // Security deposit PAID 1,500 (refundable liability - NOT operating income!)
            PaymentEntity(
                id = 4L, receiptNumber = "R-SEC", tenantId = 100L, propertyId = 1L, unitId = 10L,
                tenantNameSnapshot = "ماجد", category = PaymentCategory.SECURITY_DEPOSIT.name, amount = 1500.0,
                dueDateMillis = now, paidDateMillis = now, status = PaymentStatus.PAID.name
            ),
            // Advance PAID 800 (earnest money - NOT rent revenue!)
            PaymentEntity(
                id = 5L, receiptNumber = "R-ADV", tenantId = 100L, propertyId = 1L, unitId = 10L,
                tenantNameSnapshot = "ماجد", category = PaymentCategory.ADVANCE.name, amount = 800.0,
                dueDateMillis = now, paidDateMillis = now, status = PaymentStatus.PAID.name
            ),
            // Pending payment backed by PENDING_REVIEW installment -> MUST NOT enter confirmed expectedTotal
            PaymentEntity(
                id = 6L, receiptNumber = "P-PR", tenantId = 100L, propertyId = 1L, unitId = 10L,
                installmentId = 99L, tenantNameSnapshot = "ماجد", category = PaymentCategory.RENT.name,
                amount = 4000.0, dueDateMillis = now + 86_400_000L, status = PaymentStatus.PENDING.name
            )
        )

        val installments = listOf(
            ScheduledInstallmentEntity(
                id = 99L,
                installmentKey = "INST-PR-99",
                scheduleId = 1L,
                scheduleKey = "SCH-1",
                tenantId = 100L,
                propertyId = 1L,
                unitId = 10L,
                periodIndex = 4,
                category = PaymentCategory.RENT.name,
                dueDateIso = "2026-04-01",
                dueDateMillis = now + 86_400_000L,
                periodStartMillis = now,
                periodEndMillis = now + 30L * 86_400_000L,
                expectedHalalas = 400_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name,
                approvalState = InstallmentApprovalState.PENDING_REVIEW.name,
                originType = InstallmentOriginType.MIGRATION_BACKFILL.name
            )
        )

        val unallocatedTx = PaymentCollectionTransactionEntity(
            id = 700L,
            transactionKey = "TX-UNALLOC-REPORT",
            installmentId = null,
            legacyPaymentId = null,
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            receiptNumber = "REC-UNALLOC",
            amountHalalas = 60_000L,
            collectedAtMillis = now,
            allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name
        )

        val snapshot = ReportsAnalyticsEngine.build(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments,
            expenses = emptyList(),
            paymentSchedules = emptyList(),
            scheduledInstallments = installments,
            paymentCollections = listOf(unallocatedTx),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolution(emptyMap(), emptyMap(), tenantProgressById = emptyMap())
        )

        // Operating revenue = Rent (3000 + 2000) + Water (100) + Brokerage (500) = 5600
        assertEquals(5000.0, snapshot.kpis.rentCollectedTotal, 0.01)
        assertEquals(100.0, snapshot.kpis.otherFeesCollectedTotal, 0.01)
        assertEquals(500.0, snapshot.kpis.brokerageFeesTotal, 0.01)
        assertEquals(5600.0, snapshot.kpis.collectedTotal, 0.01)
        assertEquals(5600.0, snapshot.kpis.netProfit, 0.01)
        assertEquals(1500.0, snapshot.kpis.securityDepositsCollectedTotal, 0.01)
        assertEquals(800.0, snapshot.kpis.advanceCollectedTotal, 0.01)
        assertEquals(600.0, snapshot.kpis.unallocatedCollectedTotal, 0.01)
        assertEquals(4000.0, snapshot.kpis.pendingReviewExpectedTotal, 0.01)
        assertEquals(0.0, snapshot.kpis.expectedTotal, 0.01)
        assertTrue(snapshot.reconciliation.isReconciled)

        // Dashboard calculator checks
        val heroSummary = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = payments,
            collections = listOf(unallocatedTx),
            nowMillis = now,
            installments = installments
        )
        assertEquals(5000.0, heroSummary.rentCollectedTotal, 0.01)
        assertEquals(5600.0, heroSummary.operatingRevenueCollected, 0.01)
        assertEquals(1500.0, heroSummary.securityDepositsCollected, 0.01)
        assertEquals(800.0, heroSummary.advanceCollected, 0.01)
        assertEquals(100.0, heroSummary.otherFeesCollected, 0.01)
        assertEquals(600.0, heroSummary.unallocatedCollected, 0.01)
        assertEquals(4000.0, heroSummary.pendingReviewExpected, 0.01)
        assertEquals(0.0, heroSummary.totalPending, 0.01)
    }

    @Test
    fun `08 same collection across payment entity and v14 collection transactions is never double counted`() {
        val now = d(2026, 3, 15)
        val prop = PropertyEntity(id = 1L, name = "برج التوحيد", location = "جدة")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "5", rentAmount = 4000.0)
        val tenant = TenantEntity(
            id = 100L, propertyId = 1L, unitId = 10L, fullName = "نايف",
            primaryPhone = "0500000002", leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31),
            rentAmount = 4000.0
        )

        // Paid PaymentEntity (4,000) WITH BOTH a legacyPaymentId mirror tx AND a UNIFIED_TX_<id> mirror key (where legacyPaymentId was null)
        val paidPayment = PaymentEntity(
            id = 50L,
            receiptNumber = "REC-50",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantNameSnapshot = "نايف",
            category = PaymentCategory.RENT.name,
            amount = 4000.0,
            dueDateMillis = now,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name
        )
        // Also an unpaid payment (3,000) linked to CONFIRMED installment #20 which has 1,000 direct collection
        val unpaidLinkedPayment = PaymentEntity(
            id = 51L,
            receiptNumber = "PEND-51",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            installmentId = 20L,
            tenantNameSnapshot = "نايف",
            category = PaymentCategory.RENT.name,
            amount = 3000.0,
            dueDateMillis = now + 86_400_000L,
            status = PaymentStatus.PENDING.name
        )
        val inst20 = ScheduledInstallmentEntity(
            id = 20L,
            installmentKey = "INST-20",
            scheduleId = 1L,
            scheduleKey = "SCH-1",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            periodIndex = 2,
            category = PaymentCategory.RENT.name,
            dueDateIso = "2026-03-16",
            dueDateMillis = now + 86_400_000L,
            periodStartMillis = now,
            periodEndMillis = now + 30L * 86_400_000L,
            expectedHalalas = 300_000L,
            collectedHalalas = 100_000L,
            status = InstallmentStatus.PARTIALLY_PAID.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name,
            originType = InstallmentOriginType.NEW_SCHEDULE.name
        )

        val txs = listOf(
            PaymentCollectionTransactionEntity(
                id = 101L, transactionKey = "LEGACY_TX_50", legacyPaymentId = 50L,
                amountHalalas = 400_000L, collectedAtMillis = now, allocationStatus = CollectionAllocationStatus.ALLOCATED.name
            ),
            PaymentCollectionTransactionEntity(
                id = 102L, transactionKey = "UNIFIED_TX_50_1234", legacyPaymentId = null,
                amountHalalas = 400_000L, collectedAtMillis = now, allocationStatus = CollectionAllocationStatus.ALLOCATED.name
            ),
            PaymentCollectionTransactionEntity(
                id = 103L, transactionKey = "DIRECT-V14-1000", legacyPaymentId = null, installmentId = 20L,
                tenantId = 100L, propertyId = 1L, unitId = 10L,
                amountHalalas = 100_000L, collectedAtMillis = now, allocationStatus = CollectionAllocationStatus.ALLOCATED.name
            )
        )

        val snapshot = ReportsAnalyticsEngine.build(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(paidPayment, unpaidLinkedPayment),
            expenses = emptyList(),
            paymentSchedules = emptyList(),
            scheduledInstallments = listOf(inst20),
            paymentCollections = txs,
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolution(emptyMap(), emptyMap(), tenantProgressById = emptyMap())
        )
        // Collected = 4000 (REC-50, never 8000 or 12000!) + 1000 (DIRECT-V14-1000) = 5000
        // Pending = 3000 - 1000 = 2000 (never 3000 + 1000 collected = 4000 on a 3000 obligation!)
        assertEquals(5000.0, snapshot.kpis.collectedTotal, 0.01)
        assertEquals(5000.0, snapshot.kpis.rentCollectedTotal, 0.01)
        assertEquals(2000.0, snapshot.kpis.expectedTotal, 0.01)

        val heroStats = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.MONTHLY,
            payments = listOf(paidPayment, unpaidLinkedPayment),
            collections = txs,
            nowMillis = now,
            installments = listOf(inst20)
        )
        assertEquals(5000.0, heroStats.collectedTotal, 0.01)
        assertEquals(5000.0, heroStats.rentCollected, 0.01)
        assertEquals(2000.0, heroStats.pendingAmount, 0.01)
    }

    @Test
    fun `09 reconciliation re-run is idempotent with zero duplicate records or data loss`() {
        val prop = PropertyEntity(id = 1L, name = "عمارة المروة", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "1", rentAmount = 2500.0, rentBasis = RentBasis.MONTHLY.name)
        val tenant = TenantEntity(
            id = 100L, propertyId = 1L, unitId = 10L, fullName = "سلطان",
            primaryPhone = "0550009999", leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 4, 30),
            rentAmount = 2500.0, paymentCycle = PaymentCycle.MONTHLY.name
        )
        val payments = listOf(
            PaymentEntity(
                id = 1L, receiptNumber = "REC-DUP", tenantId = 100L, propertyId = 1L, unitId = 10L,
                tenantNameSnapshot = "سلطان", category = PaymentCategory.RENT.name, amount = 2500.0,
                dueDateMillis = d(2026, 1, 1), paidDateMillis = d(2026, 1, 1), status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 2L, receiptNumber = "REC-DUP", tenantId = 100L, propertyId = 1L, unitId = 10L,
                tenantNameSnapshot = "سلطان", category = PaymentCategory.RENT.name, amount = 1000.0,
                dueDateMillis = d(2026, 2, 1), paidDateMillis = d(2026, 2, 5), status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 3L, receiptNumber = "", tenantId = 100L, propertyId = 1L, unitId = 10L,
                tenantNameSnapshot = "سلطان", category = PaymentCategory.RENT.name, amount = 2500.0,
                dueDateMillis = d(2026, 2, 10), status = PaymentStatus.PENDING.name
            )
        )

        val run1 = LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments,
            customSchedules = emptyList(),
            today = RiyadhDate(2026, 3, 1)
        )
        val run2 = LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments,
            customSchedules = emptyList(),
            today = RiyadhDate(2026, 3, 1)
        )

        assertEquals(run1.schedules, run2.schedules)
        assertEquals(
            run1.installments.map { it.copy(createdAtMillis = 0L) },
            run2.installments.map { it.copy(createdAtMillis = 0L) }
        )
        assertEquals(run1.transactions, run2.transactions)
        assertEquals(run1.issues, run2.issues)
        assertEquals(run1.balanceSummary, run2.balanceSummary)
        assertEquals(run1.installments.size, run1.installments.map { it.installmentKey }.toSet().size)
        assertEquals(run1.transactions.size, run1.transactions.map { it.transactionKey }.toSet().size)
    }

    @Test
    fun `10 historical paid and partial installments collections and receipts remain intact across confirmation and schedule updates`() = runBlocking {
        val (db, repo) = createIsolatedRepo("t10")
        val (scheduleId, instIds, tenantId) = seedFourPendingAndOptionalConfirmed(db, confirmedCount = 1, perInstallmentHalalas = 200_000L)
        val confirmedInstId = instIds[0]
        val pendingInstId = instIds[1]

        // Record partial collection on confirmedInstId (120,000 of 200,000) + paid receipt
        val colRes = repo.recordInstallmentCollection(
            installmentId = confirmedInstId,
            amountHalalas = 120_000L,
            receiptNumber = "HIST-PARTIAL-01",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            collectedAtMillis = d(2026, 1, 10),
            today = RiyadhDate(2026, 1, 10)
        )
        assertTrue(colRes is InstallmentCollectionOperationResult.Success)
        val histPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "HIST-PAID-LEGACY",
                tenantId = tenantId,
                tenantNameSnapshot = "فيصل السبيعي",
                category = PaymentCategory.RENT.name,
                amount = 1200.0,
                dueDateMillis = d(2026, 1, 10),
                paidDateMillis = d(2026, 1, 10),
                status = PaymentStatus.PAID.name,
                installmentId = confirmedInstId
            )
        )

        // Confirm pendingInstId
        val confirmRes = repo.confirmPendingReviewInstallment(
            installmentId = pendingInstId,
            approvedBy = "مراجع",
            reviewNote = "اعتماد"
        )
        assertTrue(confirmRes is PendingReviewConfirmationResult.Confirmed)

        // Apply contract schedule renewal via lifecycle engine
        val schedule = db.paymentScheduleDao().getAllSchedulesOnce().single { it.id == scheduleId }.toDomain()
        val instDomains = db.scheduledInstallmentDao().getAllInstallmentsOnce().map { it.toDomain() }
        val modOutcome = ContractScheduleLifecycleEngine.modifyOrRenewSchedule(
            existingSchedule = schedule,
            existingInstallments = instDomains,
            newLeaseEndMillis = d(2026, 12, 31),
            newRentAmountHalalas = 250_000L,
            effectiveFromDate = RiyadhDate(2026, 3, 1),
            reason = "تعديل الإيجار للأشهر المستقبلية",
            tenantNameSnapshot = "فيصل السبيعي"
        )
        assertTrue(modOutcome is ScheduleModificationOutcome.Success)
        val modSuccess = modOutcome as ScheduleModificationOutcome.Success

        // Partial historical installment in engine output retains exact 120,000 collectedHalalas & 200,000 expectedHalalas
        val partialInPlan = modSuccess.resultingInstallments.single { it.installmentKey == db.scheduledInstallmentDao().getByIdOnce(confirmedInstId)!!.installmentKey }
        assertEquals(InstallmentStatus.PARTIALLY_PAID, partialInPlan.status)
        assertEquals(120_000L, partialInPlan.collectedHalalas)
        assertEquals(200_000L, partialInPlan.expectedHalalas)

        // Historical DB collection transaction and receipt remain verbatim
        val dbTx = db.paymentCollectionDao().getAllocatedCollectionsForInstallmentOnce(confirmedInstId).single()
        assertEquals("HIST-PARTIAL-01", dbTx.receiptNumber)
        assertEquals(120_000L, dbTx.amountHalalas)
        val dbPay = db.paymentDao().getAllPaymentsOnce().single { it.id == histPayId }
        assertEquals("HIST-PAID-LEGACY", dbPay.receiptNumber)
        assertEquals(PaymentStatus.PAID.name, dbPay.status)
        assertEquals(1200.0, dbPay.amount, 0.01)
    }
}
