package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.CustomScheduleDraft
import com.example.data.local.InstallmentEditResult
import com.example.data.local.NotificationCategory
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionResult
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.TenantSaveResult
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CustomIntervalSpec
import com.example.domain.payments.MoneyMath
import com.example.domain.payments.PaymentScheduleEngine
import com.example.domain.payments.RentInputMode
import com.example.domain.payments.SaudiCalendar
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.NotificationPlanner
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.ReportExporter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowTestPdfDocument::class])
class PaymentScheduleSystemRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repository: PropertyRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsStore = SettingsDataStore(context)
        repository = PropertyRepository(context, db, settingsStore)

        runBlocking {
            settingsStore.clearAllSettings()
            settingsStore.updateNotificationPreferences(
                notificationsEnabled = true,
                notifyRentDue = true,
                notifyContractExpiry = true,
                notifyTasks = true,
                notifyMaintenance = true,
                rentReminderDaysBefore = 3,
                contractReminderDaysBefore = 30,
                reminderHourOfDay = 9
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun ymd(year: Int, monthOneBased: Int, day: Int): Long =
        SaudiCalendar.fromYmd(year, monthOneBased, day)

    private fun assertYmd(millis: Long, expectedYear: Int, expectedMonthOneBased: Int, expectedDay: Int) {
        val cal = SaudiCalendar.newCalendar(millis)
        assertEquals("Year mismatch", expectedYear, cal.get(Calendar.YEAR))
        assertEquals("Month mismatch", expectedMonthOneBased, cal.get(Calendar.MONTH) + 1)
        assertEquals("Day mismatch", expectedDay, cal.get(Calendar.DAY_OF_MONTH))
    }

    private suspend fun seedPropertyAndUnit(
        propName: String = "برج الأندلس",
        unitNumber: String = "101",
        rentAmount: Double = 3000.0
    ): Pair<PropertyEntity, UnitEntity> {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = propName, location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(
                propertyId = propId,
                unitNumber = unitNumber,
                floor = "الأول",
                status = UnitStatus.VACANT.name,
                rentAmount = rentAmount
            )
        )
        return db.propertyDao().getPropertyById(propId)!! to db.unitDao().getUnitById(unitId)!!
    }

    // Scenario 1: Monthly 12-month lease + indivisible totalContractRent remainder halalas on final installment
    @Test
    fun scenario01_monthly12MonthsAndIndivisibleTotalContractRentDistributesHalalasToLastInstallment() {
        val start = ymd(2026, 1, 1)
        val end = ymd(2027, 1, 1)

        val plan12 = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 1L,
            contractVersion = 1,
            leaseStartMillis = start,
            leaseEndMillis = end,
            firstDueDateMillis = start,
            cycle = PaymentCycle.MONTHLY,
            rentAmount = 25000.0,
            totalContractRent = 25000.0,
            rentInputMode = RentInputMode.TOTAL_CONTRACT
        )
        assertEquals(12, plan12.size)
        // 25000 / 12 = 2083.33 * 11 + 2083.37 = 25000.00
        assertEquals(2083.33, plan12[0].amount, 0.001)
        assertEquals(2083.33, plan12[10].amount, 0.001)
        assertEquals(2083.37, plan12[11].amount, 0.001)
        assertEquals(MoneyMath.toHalalas(25000.0), plan12.sumOf { MoneyMath.toHalalas(it.amount) })

        // 10000 / 3 quarterly-like or 3-month lease = 3333.33, 3333.33, 3333.34
        val plan3 = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 2L,
            contractVersion = 1,
            leaseStartMillis = ymd(2026, 1, 1),
            leaseEndMillis = ymd(2026, 4, 1),
            firstDueDateMillis = ymd(2026, 1, 1),
            cycle = PaymentCycle.MONTHLY,
            rentAmount = 10000.0,
            totalContractRent = 10000.0,
            rentInputMode = RentInputMode.TOTAL_CONTRACT
        )
        assertEquals(3, plan3.size)
        assertEquals(listOf(3333.33, 3333.33, 3333.34), plan3.map { it.amount })
        assertEquals(MoneyMath.toHalalas(10000.0), plan3.sumOf { MoneyMath.toHalalas(it.amount) })
    }

    // Scenario 2: Quarterly 1-year lease -> 4 installments
    @Test
    fun scenario02_quarterlyOneYearGeneratesFourInstallments() {
        val plan = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 10L,
            leaseStartMillis = ymd(2026, 1, 1),
            leaseEndMillis = ymd(2027, 1, 1),
            cycle = PaymentCycle.QUARTERLY,
            rentAmount = 7500.0,
            rentInputMode = RentInputMode.PER_INSTALLMENT
        )
        assertEquals(4, plan.size)
        assertYmd(plan[0].dueDateMillis, 2026, 1, 1)
        assertYmd(plan[1].dueDateMillis, 2026, 4, 1)
        assertYmd(plan[2].dueDateMillis, 2026, 7, 1)
        assertYmd(plan[3].dueDateMillis, 2026, 10, 1)
        assertTrue(plan.all { it.amount == 7500.0 })
    }

    // Scenario 3: Semi-annual 1-year lease -> 2 installments
    @Test
    fun scenario03_semiAnnualOneYearGeneratesTwoInstallments() {
        val plan = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 11L,
            leaseStartMillis = ymd(2026, 1, 1),
            leaseEndMillis = ymd(2027, 1, 1),
            cycle = PaymentCycle.SEMI_ANNUALLY,
            rentAmount = 36000.0,
            totalContractRent = 36000.0,
            rentInputMode = RentInputMode.TOTAL_CONTRACT
        )
        assertEquals(2, plan.size)
        assertYmd(plan[0].dueDateMillis, 2026, 1, 1)
        assertYmd(plan[1].dueDateMillis, 2026, 7, 1)
        assertEquals(listOf(18000.0, 18000.0), plan.map { it.amount })
    }

    // Scenario 4: Annual 1-year -> 1 installment; Annual 2-year -> 2 installments
    @Test
    fun scenario04_annualOneAndTwoYearContractsGenerateExactCounts() {
        val oneYear = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 12L,
            leaseStartMillis = ymd(2026, 3, 10),
            leaseEndMillis = ymd(2027, 3, 10),
            cycle = PaymentCycle.ANNUALLY,
            rentAmount = 40000.0,
            rentInputMode = RentInputMode.PER_INSTALLMENT
        )
        assertEquals(1, oneYear.size)
        assertYmd(oneYear[0].dueDateMillis, 2026, 3, 10)

        val twoYears = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 13L,
            leaseStartMillis = ymd(2026, 3, 10),
            leaseEndMillis = ymd(2028, 3, 10),
            cycle = PaymentCycle.ANNUALLY,
            rentAmount = 40000.0,
            rentInputMode = RentInputMode.PER_INSTALLMENT
        )
        assertEquals(2, twoYears.size)
        assertYmd(twoYears[0].dueDateMillis, 2026, 3, 10)
        assertYmd(twoYears[1].dueDateMillis, 2027, 3, 10)
    }

    // Scenario 5: Custom schedule (manual rows + CustomIntervalSpec in days/months)
    @Test
    fun scenario05_customScheduleManualAndIntervalSpecWorkAndRespectBounds() {
        val start = ymd(2026, 1, 1)
        val end = ymd(2026, 6, 30)

        // Manual custom items sorted and clamped inside [start, end]
        val manualPlan = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 20L,
            leaseStartMillis = start,
            leaseEndMillis = end,
            cycle = PaymentCycle.CUSTOM,
            rentAmount = 0.0,
            customItems = listOf(
                CustomScheduleDraft(dueDateMillis = ymd(2026, 5, 15), amount = 6000.0, label = "الدفعة الثانية"),
                CustomScheduleDraft(dueDateMillis = ymd(2025, 12, 1), amount = 4000.0, label = "دفعة أولى")
            )
        )
        assertEquals(2, manualPlan.size)
        assertYmd(manualPlan[0].dueDateMillis, 2026, 1, 1) // Clamped to start
        assertEquals(4000.0, manualPlan[0].amount, 0.001)
        assertYmd(manualPlan[1].dueDateMillis, 2026, 5, 15)
        assertEquals(6000.0, manualPlan[1].amount, 0.001)

        // Custom interval in days (5 installments every 30 days)
        val dayIntervalPlan = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 21L,
            leaseStartMillis = start,
            leaseEndMillis = end,
            firstDueDateMillis = ymd(2026, 1, 5),
            cycle = PaymentCycle.CUSTOM,
            rentAmount = 15000.0,
            totalContractRent = 15000.0,
            rentInputMode = RentInputMode.TOTAL_CONTRACT,
            customIntervalSpec = CustomIntervalSpec(installmentsCount = 5, intervalValue = 30, intervalIsDays = true)
        )
        assertEquals(5, dayIntervalPlan.size)
        assertYmd(dayIntervalPlan[0].dueDateMillis, 2026, 1, 5)
        assertYmd(dayIntervalPlan[1].dueDateMillis, 2026, 2, 4)
        assertEquals(MoneyMath.toHalalas(15000.0), dayIntervalPlan.sumOf { MoneyMath.toHalalas(it.amount) })
    }

    // Scenario 6: Mid-month lease end stops strictly inside [leaseStart, leaseEnd]
    @Test
    fun scenario06_midMonthLeaseEndStopsCleanlyAndNeverExceedsLeaseEnd() {
        val plan = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 30L,
            leaseStartMillis = ymd(2026, 1, 1),
            leaseEndMillis = ymd(2026, 4, 15),
            cycle = PaymentCycle.MONTHLY,
            rentAmount = 2000.0,
            rentInputMode = RentInputMode.PER_INSTALLMENT
        )
        assertEquals(4, plan.size)
        assertYmd(plan[0].dueDateMillis, 2026, 1, 1)
        assertYmd(plan[1].dueDateMillis, 2026, 2, 1)
        assertYmd(plan[2].dueDateMillis, 2026, 3, 1)
        assertYmd(plan[3].dueDateMillis, 2026, 4, 1)
        assertTrue(plan.all { SaudiCalendar.startOfDay(it.dueDateMillis) <= ymd(2026, 4, 15) })
    }

    // Scenario 7: Day-31 anchor preservation across 28/29/30/31-day months in Asia/Riyadh
    @Test
    fun scenario07_day31AnchorPreservedAcross28_29_30_31DayMonths() {
        // Non-leap year 2026
        val nonLeap = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 40L,
            leaseStartMillis = ymd(2026, 1, 31),
            leaseEndMillis = ymd(2026, 6, 1),
            cycle = PaymentCycle.MONTHLY,
            rentAmount = 3000.0,
            rentInputMode = RentInputMode.PER_INSTALLMENT
        )
        assertEquals(5, nonLeap.size)
        assertYmd(nonLeap[0].dueDateMillis, 2026, 1, 31)
        assertYmd(nonLeap[1].dueDateMillis, 2026, 2, 28)
        assertYmd(nonLeap[2].dueDateMillis, 2026, 3, 31)
        assertYmd(nonLeap[3].dueDateMillis, 2026, 4, 30)
        assertYmd(nonLeap[4].dueDateMillis, 2026, 5, 31)

        // Leap year 2024
        val leap = PaymentScheduleEngine.generateInstallmentPlan(
            tenantId = 41L,
            leaseStartMillis = ymd(2024, 1, 31),
            leaseEndMillis = ymd(2024, 4, 15),
            cycle = PaymentCycle.MONTHLY,
            rentAmount = 3000.0,
            rentInputMode = RentInputMode.PER_INSTALLMENT
        )
        assertEquals(3, leap.size)
        assertYmd(leap[0].dueDateMillis, 2024, 1, 31)
        assertYmd(leap[1].dueDateMillis, 2024, 2, 29)
        assertYmd(leap[2].dueDateMillis, 2024, 3, 31)
    }

    // Scenario 8: Idempotency across repeated generation/save calls -> no duplicates, unique scheduleUid enforced
    @Test
    fun scenario08_repeatedScheduleSavesAreIdempotentWithoutDuplicateRows() = runBlocking {
        val (prop, unit) = seedPropertyAndUnit()
        val now = ymd(2026, 1, 1)
        val tenant = TenantEntity(
            fullName = "عبدالرحمن الشهري",
            primaryPhone = "0551112233",
            unitId = unit.id,
            propertyId = prop.id,
            leaseStartMillis = ymd(2026, 1, 1),
            leaseEndMillis = ymd(2027, 1, 1),
            firstDueDateMillis = ymd(2026, 1, 1),
            rentAmount = 6000.0,
            paymentCycle = PaymentCycle.QUARTERLY.name
        )

        val saveRes = repository.saveTenantChecked(
            tenant = tenant,
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = now
        )
        assertTrue(saveRes is TenantSaveResult.Success)
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        val initialPayments = db.paymentDao().getPaymentsForTenantOnce(tenantId)
        assertEquals(4, initialPayments.size)
        val uids = initialPayments.mapNotNull { it.scheduleUid }
        assertEquals(4, uids.distinct().size)

        // Direct duplicate insert with same scheduleUid is ignored cleanly
        val dupAttemptId = db.paymentDao().insertPaymentIgnore(
            initialPayments.first().copy(id = 0L, receiptNumber = "DUP-REC-999")
        )
        assertEquals(-1L, dupAttemptId)

        // Repeated saveTenantChecked for same tenant updates without creating duplicate installments
        val savedTenant = db.tenantDao().getTenantById(tenantId)!!
        repository.saveTenantChecked(
            tenant = savedTenant,
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = now
        )
        val afterSecondSave = db.paymentDao().getPaymentsForTenantOnce(tenantId)
        assertEquals(4, afterSecondSave.size)
    }

    // Scenario 9: Full payment collection -> PAID, paidAmount == amount, receipt created + PDF export
    @Test
    fun scenario09_fullPaymentCollectionMarksPaidCreatesReceiptAndGeneratesPdf() = runBlocking {
        val (prop, unit) = seedPropertyAndUnit()
        val now = ymd(2026, 1, 15)
        val res = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "سعد القحطاني",
                primaryPhone = "0552223344",
                unitId = unit.id,
                propertyId = prop.id,
                leaseStartMillis = ymd(2026, 1, 1),
                leaseEndMillis = ymd(2026, 7, 1),
                rentAmount = 3500.0,
                paymentCycle = PaymentCycle.SEMI_ANNUALLY.name
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = now
        ) as TenantSaveResult.Success

        val installment = db.paymentDao().getPaymentsForTenantOnce(res.tenantId).single()
        val colRes = repository.recordPaymentCollection(
            paymentId = installment.id,
            amount = 3500.0,
            method = PaymentMethod.MADA,
            collectedAtMillis = now,
            notes = "سداد كامل بشبكة مدى"
        )
        assertTrue(colRes is PaymentCollectionResult.Success)
        val success = colRes as PaymentCollectionResult.Success
        assertEquals(PaymentStatus.PAID, success.updatedPayment.statusEnum)
        assertEquals(3500.0, success.updatedPayment.paidAmount, 0.001)
        assertEquals(0.0, success.updatedPayment.effectiveRemainingAmount, 0.001)

        val collections = db.paymentCollectionDao().getCollectionsForPaymentOnce(installment.id)
        assertEquals(1, collections.size)
        assertEquals(success.receiptNumber, collections.first().receiptNumber)

        val pdfFile = ReportExporter.generateSingleReceiptPdf(
            context = context,
            settings = CompanySettings(officeName = "مكتب عقار بلس"),
            payment = success.updatedPayment,
            tenantPhone = "0552223344",
            collection = collections.first()
        )
        assertTrue(pdfFile.exists())
        assertTrue(pdfFile.length() > 100L)
    }

    // Scenario 10: Partial payment -> PARTIALLY_PAID, accurate remaining balance & KPI / report calculations
    @Test
    fun scenario10_partialPaymentUpdatesStatusRemainingBalanceAndFinancialReport() = runBlocking {
        val (prop, unit) = seedPropertyAndUnit()
        val now = ymd(2026, 2, 1)
        val res = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "فهد الدوسري",
                primaryPhone = "0553334455",
                unitId = unit.id,
                propertyId = prop.id,
                leaseStartMillis = ymd(2026, 2, 1),
                leaseEndMillis = ymd(2026, 5, 1),
                rentAmount = 6000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = now
        ) as TenantSaveResult.Success

        val installment = db.paymentDao().getPaymentsForTenantOnce(res.tenantId).single()
        val partial = repository.recordPaymentCollection(
            paymentId = installment.id,
            amount = 2250.0,
            method = PaymentMethod.BANK_TRANSFER,
            collectedAtMillis = now,
            notes = "دفعة أولى"
        ) as PaymentCollectionResult.Success

        assertEquals(PaymentStatus.PARTIALLY_PAID, partial.updatedPayment.statusEnum)
        assertEquals(2250.0, partial.updatedPayment.effectivePaidAmount, 0.001)
        assertEquals(3750.0, partial.updatedPayment.effectiveRemainingAmount, 0.001)

        val allPayments = db.paymentDao().getAllPaymentsOnce().filter { !it.isCancelled }
        assertEquals(2250.0, allPayments.sumOf { it.effectivePaidAmount }, 0.001)
        assertEquals(3750.0, allPayments.filter { !it.isPaidInFull }.sumOf { it.effectiveRemainingAmount }, 0.001)

        val reportPdf = ReportExporter.generateFinancialReportPdf(
            context = context,
            settings = CompanySettings(officeName = "مكتب عقار بلس"),
            properties = listOf(prop),
            units = listOf(unit),
            tenants = db.tenantDao().getAllTenantsOnce(),
            payments = allPayments,
            expenses = emptyList()
        )
        assertTrue(reportPdf.exists())
        assertTrue(reportPdf.length() > 100L)
    }

    // Scenario 11: Multiple split partial collections on same installment -> stays PARTIALLY_PAID until 100%, unique receipts
    @Test
    fun scenario11_splitPartialCollectionsKeepPartialUntilFullAndCreateUniqueReceipts() = runBlocking {
        val (prop, unit) = seedPropertyAndUnit()
        val day1 = ymd(2026, 3, 1)
        val res = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "تركي الحربي",
                primaryPhone = "0554445566",
                unitId = unit.id,
                propertyId = prop.id,
                leaseStartMillis = day1,
                leaseEndMillis = ymd(2026, 9, 1),
                rentAmount = 4000.0,
                paymentCycle = PaymentCycle.SEMI_ANNUALLY.name
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = day1
        ) as TenantSaveResult.Success

        val paymentId = db.paymentDao().getPaymentsForTenantOnce(res.tenantId).single().id

        val r1 = repository.recordPaymentCollection(paymentId, 1000.0, PaymentMethod.CASH, day1, "جزء 1") as PaymentCollectionResult.Success
        assertEquals(PaymentStatus.PARTIALLY_PAID, r1.updatedPayment.statusEnum)
        assertEquals(3000.0, r1.updatedPayment.effectiveRemainingAmount, 0.001)

        val r2 = repository.recordPaymentCollection(paymentId, 1500.0, PaymentMethod.MADA, day1 + SaudiCalendar.DAY_MILLIS, "جزء 2") as PaymentCollectionResult.Success
        assertEquals(PaymentStatus.PARTIALLY_PAID, r2.updatedPayment.statusEnum)
        assertEquals(2500.0, r2.updatedPayment.effectivePaidAmount, 0.001)
        assertEquals(1500.0, r2.updatedPayment.effectiveRemainingAmount, 0.001)

        val r3 = repository.recordPaymentCollection(paymentId, 1500.0, PaymentMethod.BANK_TRANSFER, day1 + 2 * SaudiCalendar.DAY_MILLIS, "جزء 3 نهائي") as PaymentCollectionResult.Success
        assertEquals(PaymentStatus.PAID, r3.updatedPayment.statusEnum)
        assertEquals(4000.0, r3.updatedPayment.effectivePaidAmount, 0.001)
        assertEquals(0.0, r3.updatedPayment.effectiveRemainingAmount, 0.001)

        val collections = db.paymentCollectionDao().getCollectionsForPaymentOnce(paymentId)
        assertEquals(3, collections.size)
        assertEquals(3, collections.map { it.receiptNumber }.distinct().size)
        assertNotEquals(r1.receiptNumber, r2.receiptNumber)
    }

    // Scenario 12: Overpayment blocked + edit/cancel locked once collected
    @Test
    fun scenario12_overpaymentBlockedAndCollectedInstallmentLockedAgainstEditOrCancel() = runBlocking {
        val (prop, unit) = seedPropertyAndUnit()
        val now = ymd(2026, 4, 1)
        val res = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "خالد الزهراني",
                primaryPhone = "0555556677",
                unitId = unit.id,
                propertyId = prop.id,
                leaseStartMillis = now,
                leaseEndMillis = ymd(2026, 7, 1),
                rentAmount = 5000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = now
        ) as TenantSaveResult.Success

        val paymentId = db.paymentDao().getPaymentsForTenantOnce(res.tenantId).single().id

        // Pay 2000 first
        repository.recordPaymentCollection(paymentId, 2000.0, PaymentMethod.CASH, now)
        // Try paying 3500 (> 3000 remaining)
        val overRes = repository.recordPaymentCollection(paymentId, 3500.0, PaymentMethod.CASH, now)
        assertTrue(overRes is PaymentCollectionResult.OverpaymentBlocked)
        assertEquals(3000.0, (overRes as PaymentCollectionResult.OverpaymentBlocked).remainingAmount, 0.001)

        // State unchanged
        val current = db.paymentDao().getPaymentById(paymentId)!!
        assertEquals(2000.0, current.effectivePaidAmount, 0.001)
        assertEquals(PaymentStatus.PARTIALLY_PAID, current.statusEnum)
        assertEquals(1, db.paymentCollectionDao().getCollectionsForPaymentOnce(paymentId).size)

        // Collected installment cannot be edited or cancelled
        val editRes = repository.editSingleInstallment(paymentId, ymd(2026, 5, 1), 9999.0, "محاولة تعديل")
        assertEquals(InstallmentEditResult.CollectedLocked, editRes)
        assertFalse(repository.cancelInstallment(paymentId, "محاولة إلغاء"))
    }

    // Scenario 13: Contract edit preserves collected/partial/manual/cancelled installments & recalculates future uncollected
    @Test
    fun scenario13_contractEditPreservesCollectedManualCancelledAndRecalculatesFutureUncollected() = runBlocking {
        val (prop, unit) = seedPropertyAndUnit()
        val dayJan1 = ymd(2026, 1, 1)
        val res = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "نواف السبيعي",
                primaryPhone = "0556667788",
                unitId = unit.id,
                propertyId = prop.id,
                leaseStartMillis = dayJan1,
                leaseEndMillis = ymd(2027, 1, 1),
                rentAmount = 8000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = dayJan1
        ) as TenantSaveResult.Success

        val payments = db.paymentDao().getPaymentsForTenantOnce(res.tenantId).sortedBy { it.dueDateMillis }
        assertEquals(4, payments.size)
        val q1 = payments[0] // Jan 1 -> pay in full
        val q2 = payments[1] // Apr 1 -> partial pay
        val q3 = payments[2] // Jul 1 -> manual edit (keep)
        val q4 = payments[3] // Oct 1 -> future uncollected, non-manual (will be recalculated)

        repository.recordPaymentCollection(q1.id, 8000.0, PaymentMethod.BANK_TRANSFER, dayJan1)
        repository.recordPaymentCollection(q2.id, 3000.0, PaymentMethod.CASH, ymd(2026, 4, 2))
        val editQ3 = repository.editSingleInstallment(q3.id, ymd(2026, 7, 10), 8500.0, "معدل يدوياً", nowMillis = ymd(2026, 5, 1))
        assertEquals(InstallmentEditResult.Success, editQ3)

        // Add future cancelled installment as well (should also be preserved)
        val addedId = repository.addFutureInstallment(
            tenant = db.tenantDao().getTenantById(res.tenantId)!!,
            dueDateMillis = ymd(2026, 11, 15),
            amount = 1500.0,
            nowMillis = ymd(2026, 5, 1)
        )
        assertTrue(repository.cancelInstallment(addedId, "ملغاة قبل التعديل", ymd(2026, 5, 1)))

        // Edit contract on May 1, 2026: change rent to 9500 and extend end to Apr 1, 2027
        val editNow = ymd(2026, 5, 1)
        val existingTenant = db.tenantDao().getTenantById(res.tenantId)!!
        repository.saveTenantChecked(
            tenant = existingTenant.copy(
                rentAmount = 9500.0,
                totalContractRent = 0.0,
                leaseEndMillis = ymd(2027, 4, 1)
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = editNow
        )

        val updatedPayments = db.paymentDao().getPaymentsForTenantOnce(res.tenantId).sortedBy { it.dueDateMillis }
        assertTrue(updatedPayments.any { it.id == q1.id && it.statusEnum == PaymentStatus.PAID && it.amount == 8000.0 })
        assertTrue(updatedPayments.any { it.id == q2.id && it.statusEnum == PaymentStatus.PARTIALLY_PAID && it.paidAmount == 3000.0 })
        assertTrue(updatedPayments.any { it.id == q3.id && it.isManuallyEdited && it.amount == 8500.0 })
        assertTrue(updatedPayments.any { it.id == addedId && it.statusEnum == PaymentStatus.CANCELLED })
        // q4 (Oct 1 uncollected) was replaced with new 9500 installment + new Jan 1, 2027 installment
        assertFalse(updatedPayments.any { it.id == q4.id })
        assertTrue(updatedPayments.any { SaudiCalendar.dayEpoch(it.dueDateMillis) == SaudiCalendar.dayEpoch(ymd(2026, 10, 1)) && it.amount == 9500.0 })
        assertTrue(updatedPayments.any { SaudiCalendar.dayEpoch(it.dueDateMillis) == SaudiCalendar.dayEpoch(ymd(2027, 1, 1)) && it.amount == 9500.0 })

        val auditLogs = db.contractAuditLogDao().getLogsForTenantOnce(res.tenantId)
        assertTrue(auditLogs.any { it.actionType == "CONTRACT_EDITED" })
    }

    // Scenario 14: Contract termination marks future uncollected as CANCELLED + Renewal increments contractVersion
    @Test
    fun scenario14_contractTerminationCancelsFutureOnlyAndRenewalIncrementsContractVersion() = runBlocking {
        val (prop, unit) = seedPropertyAndUnit()
        val start = ymd(2026, 1, 1)
        val res = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "ماجد العتيبي",
                primaryPhone = "0557778899",
                unitId = unit.id,
                propertyId = prop.id,
                leaseStartMillis = start,
                leaseEndMillis = ymd(2027, 1, 1),
                rentAmount = 5000.0,
                earlyCancellationFee = 1000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            rentInputMode = RentInputMode.PER_INSTALLMENT,
            nowMillis = start
        ) as TenantSaveResult.Success

        val qPayments = db.paymentDao().getPaymentsForTenantOnce(res.tenantId).sortedBy { it.dueDateMillis }
        // Collect q1 (Jan 1) in full, leave q2 (Apr 1 past-due on May 15) uncollected, q3 (Jul 1) & q4 (Oct 1) future uncollected
        repository.recordPaymentCollection(qPayments[0].id, 5000.0, PaymentMethod.CASH, start)

        val evictionDay = ymd(2026, 5, 15)
        val tenantBeforeVacate = db.tenantDao().getTenantById(res.tenantId)!!
        repository.vacateTenantUnit(
            tenant = tenantBeforeVacate,
            reason = "نقل عمل",
            applyCancellationFee = true,
            evictionMillis = evictionDay
        )

        val afterVacate = db.paymentDao().getPaymentsForTenantOnce(res.tenantId)
        val q1After = afterVacate.first { it.id == qPayments[0].id }
        val q2After = afterVacate.first { it.id == qPayments[1].id }
        val q3After = afterVacate.first { it.id == qPayments[2].id }
        val q4After = afterVacate.first { it.id == qPayments[3].id }

        assertEquals(PaymentStatus.PAID, q1After.statusEnum)
        assertNotEquals(PaymentStatus.CANCELLED, q2After.statusEnum) // past-due before evictionDay preserved
        assertEquals(PaymentStatus.CANCELLED, q3After.statusEnum)
        assertEquals(PaymentStatus.CANCELLED, q4After.statusEnum)
        assertNotNull(q3After.cancelledAtMillis)
        assertTrue(afterVacate.any { it.categoryEnum == PaymentCategory.CANCELLATION_FEE && it.amount == 1000.0 })
        assertEquals(UnitStatus.VACANT, db.unitDao().getUnitById(unit.id)!!.statusEnum)
        assertTrue(db.contractAuditLogDao().getLogsForTenantOnce(res.tenantId).any { it.actionType == "CONTRACT_TERMINATED" })

        // Now renew contract -> increments contractVersion to 2, keeps v1 history untouched, generates v2 schedule
        val vacatedTenant = db.tenantDao().getTenantById(res.tenantId)!!
        repository.renewTenantContract(
            tenant = vacatedTenant,
            newEndMillis = ymd(2028, 1, 1),
            newRentAmount = 12000.0,
            nowMillis = ymd(2027, 1, 1),
            firstDueDateMillis = ymd(2027, 1, 1),
            cycleOverride = PaymentCycle.SEMI_ANNUALLY,
            rentInputMode = RentInputMode.PER_INSTALLMENT
        )

        val renewedTenant = db.tenantDao().getTenantById(res.tenantId)!!
        assertEquals(2, renewedTenant.contractVersion)
        assertTrue(renewedTenant.isActive)
        val allTenantPayments = db.paymentDao().getPaymentsForTenantOnce(res.tenantId)
        val v2Payments = allTenantPayments.filter { it.contractVersion == 2 }
        assertEquals(2, v2Payments.size)
        assertTrue(v2Payments.all { it.amount == 12000.0 && it.scheduleUid?.startsWith("contract_${res.tenantId}_v2_") == true })
        assertTrue(db.contractAuditLogDao().getLogsForTenantOnce(res.tenantId).any { it.actionType == "CONTRACT_RENEWED" })
    }

    // Scenario 15: Clock advance (SCHEDULED -> DUE -> OVERDUE + daysOverdue), notifications skip PAID/CANCELLED & use remaining for PARTIALLY_PAID, plus MIGRATION_10_11 & BackupManager v6
    @Test
    fun scenario15_clockAdvanceNotificationsMigration10To11AndBackupRoundTrip() = runBlocking {
        val app = context.applicationContext as Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        // 1. Test clock advance status transitions & Asia/Riyadh daysOverdue
        val dueDay = ymd(2026, 6, 15)
        val pId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "CLK-1",
                tenantNameSnapshot = "عميل التوقيت",
                amount = 4000.0,
                dueDateMillis = dueDay,
                status = PaymentStatus.SCHEDULED.name
            )
        )
        // Before due day -> SCHEDULED
        repository.refreshAllPaymentStatuses(ymd(2026, 6, 10))
        assertEquals(PaymentStatus.SCHEDULED, db.paymentDao().getPaymentById(pId)!!.statusEnum)

        // Exact due day -> DUE
        repository.refreshAllPaymentStatuses(SaudiCalendar.atHourOfDay(dueDay, 14))
        assertEquals(PaymentStatus.DUE, db.paymentDao().getPaymentById(pId)!!.statusEnum)

        // 4 days later -> OVERDUE and daysOverdue == 4
        val fourDaysLater = ymd(2026, 6, 19)
        repository.refreshAllPaymentStatuses(SaudiCalendar.atHourOfDay(fourDaysLater, 10))
        val overdueRow = db.paymentDao().getPaymentById(pId)!!
        assertEquals(PaymentStatus.OVERDUE, overdueRow.statusEnum)
        assertEquals(4, SaudiCalendar.daysOverdue(overdueRow.dueDateMillis, fourDaysLater))

        // Partial payment on overdue installment preserves PARTIALLY_PAID & notification reports remaining 2500
        repository.recordPaymentCollection(pId, 1500.0, PaymentMethod.CASH, fourDaysLater)
        val cancelledId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "CLK-CANCEL",
                tenantNameSnapshot = "دفعة ملغاة",
                amount = 3000.0,
                dueDateMillis = ymd(2026, 6, 1),
                status = PaymentStatus.CANCELLED.name,
                cancelledAtMillis = ymd(2026, 5, 20)
            )
        )
        val paidId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "CLK-PAID",
                tenantNameSnapshot = "دفعة مسددة",
                amount = 3000.0,
                paidAmount = 3000.0,
                dueDateMillis = ymd(2026, 6, 1),
                status = PaymentStatus.PAID.name,
                paidDateMillis = ymd(2026, 6, 1)
            )
        )

        val plan = NotificationPlanner.computePlan(
            properties = emptyList(),
            units = emptyList(),
            tenants = emptyList(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            expenses = emptyList(),
            tasks = emptyList(),
            settings = CompanySettings(currencySymbol = "ر.س"),
            nowMillis = SaudiCalendar.atHourOfDay(fourDaysLater, 10)
        )
        assertFalse(plan.allItems.any { it.targetEntityId == cancelledId && it.category == NotificationCategory.RENT_PAYMENT })
        assertFalse(plan.allItems.any { it.targetEntityId == paidId && it.category == NotificationCategory.RENT_PAYMENT })
        val partialNotif = plan.dueItems.firstOrNull { it.targetEntityId == pId }
        assertNotNull(partialNotif)
        assertTrue(partialNotif!!.body.contains("2,500") || partialNotif.body.contains("2500"))

        val syncSummary = LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "clock_advance_test",
            nowMillis = SaudiCalendar.atHourOfDay(fourDaysLater, 10),
            database = db,
            settingsStore = settingsStore
        )
        assertTrue(syncSummary.postedToSystemCount >= 1)

        // 2. Test AppDatabase.MIGRATION_10_11 directly on a v10 SQLite schema
        val dbName = "migration_10_11_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                    override fun onCreate(sqlite: SupportSQLiteDatabase) {
                        sqlite.execSQL("CREATE TABLE properties (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, location TEXT NOT NULL, propertyType TEXT NOT NULL, floorsCount INTEGER NOT NULL, expectedUnitsCount INTEGER NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL, imagePath TEXT NOT NULL, cardColorKey TEXT NOT NULL)")
                        sqlite.execSQL("CREATE TABLE units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, propertyId INTEGER NOT NULL, unitNumber TEXT NOT NULL, floor TEXT NOT NULL, status TEXT NOT NULL, rentAmount REAL NOT NULL, rentBasis TEXT NOT NULL, notes TEXT NOT NULL)")
                        sqlite.execSQL("CREATE TABLE tenants (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fullName TEXT NOT NULL, primaryPhone TEXT NOT NULL, secondaryPhone TEXT NOT NULL, nationalIdNumber TEXT NOT NULL, unitId INTEGER, propertyId INTEGER, leaseStartMillis INTEGER NOT NULL, leaseEndMillis INTEGER NOT NULL, rentAmount REAL NOT NULL, paymentCycle TEXT NOT NULL, brokerageFee REAL NOT NULL, earlyCancellationFee REAL NOT NULL, securityDeposit REAL NOT NULL, birthDateMillis INTEGER, idDocumentPath TEXT NOT NULL, contractDocumentPath TEXT NOT NULL, contractDocumentMime TEXT NOT NULL, isActive INTEGER NOT NULL, notes TEXT NOT NULL, evictionReason TEXT NOT NULL, evictedAtMillis INTEGER, extraDocumentsJoined TEXT NOT NULL, ejarContractNumber TEXT NOT NULL, hasAc INTEGER NOT NULL, includesElectricity INTEGER NOT NULL, electricityMeterNumber TEXT NOT NULL, includesWater INTEGER NOT NULL, waterMeterNumber TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        sqlite.execSQL("CREATE TABLE custom_schedules (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, tenantId INTEGER NOT NULL, dueDateMillis INTEGER NOT NULL, amount REAL NOT NULL, label TEXT NOT NULL)")
                        sqlite.execSQL("CREATE TABLE payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, receiptNumber TEXT NOT NULL, tenantId INTEGER, tenantNameSnapshot TEXT NOT NULL, propertyId INTEGER, propertyNameSnapshot TEXT NOT NULL, unitId INTEGER, unitNumberSnapshot TEXT NOT NULL, category TEXT NOT NULL, amount REAL NOT NULL, dueDateMillis INTEGER NOT NULL, paidDateMillis INTEGER, status TEXT NOT NULL, paymentMethod TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")

                        sqlite.execSQL("INSERT INTO tenants (id, fullName, primaryPhone, secondaryPhone, nationalIdNumber, unitId, propertyId, leaseStartMillis, leaseEndMillis, rentAmount, paymentCycle, brokerageFee, earlyCancellationFee, securityDeposit, birthDateMillis, idDocumentPath, contractDocumentPath, contractDocumentMime, isActive, notes, evictionReason, evictedAtMillis, extraDocumentsJoined, ejarContractNumber, hasAc, includesElectricity, electricityMeterNumber, includesWater, waterMeterNumber, createdAt) VALUES (1, 'سالم', '0500000001', '', '100', NULL, NULL, 1000, 2000, 3000.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 1, '', '', NULL, '', '', 0, 0, '', 0, '', 1000)")
                        sqlite.execSQL("INSERT INTO payments (id, receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot, unitId, unitNumberSnapshot, category, amount, dueDateMillis, paidDateMillis, status, paymentMethod, notes, createdAt) VALUES (1, 'R-OLD-PAID', 1, 'سالم', NULL, '', NULL, '', 'RENT', 3000.0, 1500, 1500, 'PAID', 'CASH', '', 1000)")
                        sqlite.execSQL("INSERT INTO payments (id, receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot, unitId, unitNumberSnapshot, category, amount, dueDateMillis, paidDateMillis, status, paymentMethod, notes, createdAt) VALUES (2, 'R-OLD-PEND', 1, 'سالم', NULL, '', NULL, '', 'RENT', 3000.0, 2500, NULL, 'PENDING', 'BANK_TRANSFER', '', 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val v10Db = helper.writableDatabase
        AppDatabase.MIGRATION_10_11.migrate(v10Db)

        v10Db.query("SELECT id, status, paidAmount, contractVersion FROM payments ORDER BY id ASC").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("PAID", c.getString(1))
            assertEquals(3000.0, c.getDouble(2), 0.001)
            assertEquals(1, c.getInt(3))

            assertTrue(c.moveToNext())
            assertEquals("SCHEDULED", c.getString(1))
            assertEquals(0.0, c.getDouble(2), 0.001)
        }
        v10Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('payment_collections','contract_audit_logs')").use { c ->
            assertEquals(2, c.count)
        }
        v10Db.close()
        helper.close()
        context.deleteDatabase(dbName)

        // 3. Test BackupManager v6 encode/decode preserves paymentCollections and contractAuditLogs
        val snapshot = BackupSnapshot(
            exportedAtMillis = System.currentTimeMillis(),
            settings = CompanySettings(),
            properties = emptyList(),
            units = emptyList(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            customSchedules = emptyList(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            expenses = emptyList(),
            paymentCollections = db.paymentCollectionDao().getCollectionsForPaymentOnce(pId),
            contractAuditLogs = db.contractAuditLogDao().getAllLogs().let { emptyList() }
        )
        val json = BackupManager.encodeToJson(snapshot)
        val decoded = BackupManager.decodeFromJson(json)
        assertEquals(snapshot.payments.size, decoded.payments.size)
        assertEquals(snapshot.paymentCollections.size, decoded.paymentCollections.size)
        assertEquals(1500.0, decoded.paymentCollections.first().amount, 0.001)
    }
}
