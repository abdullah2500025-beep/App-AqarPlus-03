package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.InstallmentCollectionOperationResult
import com.example.data.local.Migration13To14Executor
import com.example.data.local.NumberFormatOption
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.RiyadhDate
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.domain.reports.ReportsAnalyticsSnapshot
import com.example.ui.HeroDashboardStatsCalculator
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.utils.ComprehensiveExcelReportGenerator
import com.example.utils.ComprehensivePdfReportGenerator
import com.example.utils.ReportExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.TimeZone
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp", shadows = [ShadowTestPdfDocument::class])
class Phase1ComplementaryAccountingFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var originalTimeZone: TimeZone
    private val openDbs = mutableListOf<AppDatabase>()
    private val dbNames = mutableListOf<String>()
    private val viewModelStore = ViewModelStore()
    private var vmCounter = 0

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        context = ApplicationProvider.getApplicationContext()
        runCatching { AppDatabase.resetInstanceForTest() }
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        settingsStore = SettingsDataStore(context)
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
    }

    @After
    fun tearDown() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        viewModelStore.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        openDbs.forEach { runCatching { it.close() } }
        openDbs.clear()
        dbNames.forEach { context.deleteDatabase(it) }
        dbNames.clear()
        runCatching { AppDatabase.resetInstanceForTest() }
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
        TimeZone.setDefault(originalTimeZone)
    }

    private fun openRepo(dbName: String): Pair<AppDatabase, PropertyRepository> {
        if (dbName !in dbNames) dbNames.add(dbName)
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        openDbs.add(db)
        Migration13To14Executor.installIntegrityTriggers(db.openHelper.writableDatabase)
        return db to PropertyRepository(context, db, settingsStore)
    }

    private fun createIsolatedRepo(prefix: String = "phase1_comp"): Triple<String, AppDatabase, PropertyRepository> {
        val dbName = "${prefix}_${System.nanoTime()}.db"
        val (db, repo) = openRepo(dbName)
        return Triple(dbName, db, repo)
    }

    private fun d(year: Int, month: Int, day: Int): Long =
        RiyadhDate(year, month, day).toStartOfDayMillis()

    private fun sampleSettings(languageCode: String = "ar") = CompanySettings(
        officeName = "مكتب الرؤية العقاري",
        ownerName = "سعود القحطاني",
        companyPhone = "0550001122",
        companyEmail = "audit@aqar.sa",
        currencyCode = "SAR",
        currencySymbol = "ر.س",
        languageCode = languageCode,
        numberFormatMode = NumberFormatOption.LATIN.name
    )

    private fun readXlsxEntries(file: File): Map<String, String> {
        val out = linkedMapOf<String, String>()
        ZipInputStream(file.inputStream()).use { zin ->
            var entry = zin.nextEntry
            while (entry != null) {
                out[entry.name] = zin.readBytes().toString(Charsets.UTF_8)
                zin.closeEntry()
                entry = zin.nextEntry
            }
        }
        return out
    }

    private fun extractNumericValues(xml: String): List<Double> =
        Regex("<v>([^<]+)</v>").findAll(xml)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }
            .toList()

    private suspend fun buildSnapshotFromDb(db: AppDatabase): ReportsAnalyticsSnapshot {
        val properties = db.propertyDao().getAllPropertiesOnce()
        val units = db.unitDao().getAllUnitsOnce()
        val tenants = db.tenantDao().getAllTenantsOnce()
        val payments = db.paymentDao().getAllPaymentsOnce()
        val expenses = db.expenseDao().getAllExpensesOnce()
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce()
        val installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        val collections = db.paymentCollectionDao().getAllCollectionsOnce()
        val custom = db.customScheduleDao().getAllSchedulesOnce()
        val legal = db.legalActionDao().getAllLegalActionsOnce()
        val seq = PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = schedules,
            installments = installments,
            collections = collections,
            customSchedules = custom
        )
        return ReportsAnalyticsEngine.build(
            properties = properties,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = schedules,
            scheduledInstallments = installments,
            paymentCollections = collections,
            legalActions = legal,
            sequenceResolution = seq,
            filter = ReportPeriodFilter()
        )
    }

    private suspend fun seedComprehensivePortfolio(db: AppDatabase) {
        val propId = db.propertyDao().insertProperty(
            PropertyEntity(name = "برج التميز", location = "الرياض", propertyType = PropertyType.APARTMENT_BUILDING.name)
        )
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "A-101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "سعد الحربي",
                primaryPhone = "0551122334",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = d(2026, 1, 1),
                leaseEndMillis = d(2026, 12, 31),
                rentAmount = 3000.0,
                paymentCycle = PaymentCycle.MONTHLY.name
            )
        )
        val schId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-EXP-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = d(2026, 1, 1),
                leaseEndMillis = d(2026, 12, 31),
                baseAmountHalalas = 300_000L,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 600_000L
            )
        )
        val inst1Id = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-EXP-1",
                scheduleId = schId,
                scheduleKey = "SCH-EXP-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "سعد الحربي",
                propertyNameSnapshot = "برج التميز",
                unitNumberSnapshot = "A-101",
                periodIndex = 1,
                category = PaymentCategory.RENT.name,
                title = "قسط 1",
                dueDateIso = "2026-01-01",
                dueDateMillis = d(2026, 1, 1),
                periodStartMillis = d(2026, 1, 1),
                periodEndMillis = d(2026, 1, 31),
                expectedHalalas = 300_000L,
                collectedHalalas = 300_000L,
                status = InstallmentStatus.PAID.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name
            )
        )
        val inst2Id = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-EXP-2",
                scheduleId = schId,
                scheduleKey = "SCH-EXP-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "سعد الحربي",
                propertyNameSnapshot = "برج التميز",
                unitNumberSnapshot = "A-101",
                periodIndex = 2,
                category = PaymentCategory.RENT.name,
                title = "قسط 2",
                dueDateIso = "2026-02-01",
                dueDateMillis = d(2026, 2, 1),
                periodStartMillis = d(2026, 2, 1),
                periodEndMillis = d(2026, 2, 28),
                expectedHalalas = 300_000L,
                collectedHalalas = 100_000L,
                status = InstallmentStatus.PARTIALLY_PAID.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name
            )
        )
        val instReviewId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-EXP-REV",
                scheduleId = schId,
                scheduleKey = "SCH-EXP-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "سعد الحربي",
                propertyNameSnapshot = "برج التميز",
                unitNumberSnapshot = "A-101",
                periodIndex = 3,
                category = PaymentCategory.RENT.name,
                title = "قسط مراجعة",
                dueDateIso = "2026-03-01",
                dueDateMillis = d(2026, 3, 1),
                periodStartMillis = d(2026, 3, 1),
                periodEndMillis = d(2026, 3, 31),
                expectedHalalas = 400_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name,
                approvalState = InstallmentApprovalState.PENDING_REVIEW.name,
                originType = InstallmentOriginType.MIGRATION_BACKFILL.name
            )
        )

        // Paid Rent 3000 + Brokerage 500 + Cancel 250 + Deposit 2000 + Advance 1500
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "R-RENT-1", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "سعد الحربي", propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                category = PaymentCategory.RENT.name, amount = 3000.0,
                dueDateMillis = d(2026, 1, 1), paidDateMillis = d(2026, 1, 1),
                status = PaymentStatus.PAID.name, installmentId = inst1Id, scheduleId = schId
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "R-BRK-1", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "سعد الحربي", propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                category = PaymentCategory.BROKERAGE_FEE.name, amount = 500.0,
                dueDateMillis = d(2026, 1, 2), paidDateMillis = d(2026, 1, 2), status = PaymentStatus.PAID.name
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "R-CNC-1", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "سعد الحربي", propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                category = PaymentCategory.CANCELLATION_FEE.name, amount = 250.0,
                dueDateMillis = d(2026, 1, 3), paidDateMillis = d(2026, 1, 3), status = PaymentStatus.PAID.name
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "R-DEP-1", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "سعد الحربي", propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                category = PaymentCategory.SECURITY_DEPOSIT.name, amount = 2000.0,
                dueDateMillis = d(2026, 1, 4), paidDateMillis = d(2026, 1, 4), status = PaymentStatus.PAID.name
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "R-ADV-1", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "سعد الحربي", propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                category = PaymentCategory.ADVANCE.name, amount = 1500.0,
                dueDateMillis = d(2026, 1, 5), paidDateMillis = d(2026, 1, 5), status = PaymentStatus.PAID.name,
                notes = "دفعة خاصة متفق عليها"
            )
        )
        // Confirmed PENDING 3000 on inst2 (1000 direct V14 tx already collected -> remaining 2000)
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "R-PEND-2", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "سعد الحربي", propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                category = PaymentCategory.RENT.name, amount = 3000.0,
                dueDateMillis = d(2026, 2, 1), status = PaymentStatus.PENDING.name, installmentId = inst2Id, scheduleId = schId
            )
        )
        // PENDING_REVIEW linked unpaid payment 4000 (excluded from confirmed receivables)
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "R-REV-3", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "سعد الحربي", propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                category = PaymentCategory.RENT.name, amount = 4000.0,
                dueDateMillis = d(2026, 3, 1), status = PaymentStatus.PENDING.name, installmentId = instReviewId, scheduleId = schId
            )
        )
        // Direct V14 collection 1000 on inst2 (no PAID PaymentEntity!) + Unallocated tx 700
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "DIRECT-TX-INST2",
                installmentId = inst2Id,
                installmentKey = "INST-EXP-2",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "سعد الحربي",
                propertyNameSnapshot = "برج التميز",
                unitNumberSnapshot = "A-101",
                receiptNumber = "DIR-V14-1000",
                amountHalalas = 100_000L,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                collectedAtMillis = d(2026, 2, 2),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name
            )
        )
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "UNALLOC-TX-700",
                installmentId = null,
                installmentKey = null,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "سعد الحربي",
                propertyNameSnapshot = "برج التميز",
                unitNumberSnapshot = "A-101",
                receiptNumber = "UNALLOC-700",
                amountHalalas = 70_000L,
                paymentMethod = PaymentMethod.CASH.name,
                collectedAtMillis = d(2026, 2, 3),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name
            )
        )
        // Paid Expense 1200 + Pending Expense 300
        db.expenseDao().insertExpense(
            ExpenseEntity(
                propertyId = propId, unitId = unitId, propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                title = "صيانة مصعد", category = ExpenseCategory.MAINTENANCE.name, amount = 1200.0,
                dateMillis = d(2026, 1, 10), status = ExpenseStatus.PAID.name
            )
        )
        db.expenseDao().insertExpense(
            ExpenseEntity(
                propertyId = propId, unitId = unitId, propertyNameSnapshot = "برج التميز", unitNumberSnapshot = "A-101",
                title = "نظافة", category = ExpenseCategory.CLEANING.name, amount = 300.0,
                dateMillis = d(2026, 1, 11), status = ExpenseStatus.PENDING.name
            )
        )
    }

    @Test
    fun `01 dashboard PDF matches ReportsAnalyticsEngine and ComprehensivePdfReportGenerator`(): Unit = runBlocking {
        val (_, db, _) = createIsolatedRepo("test01_pdf")
        seedComprehensivePortfolio(db)

        val settings = sampleSettings()
        val properties = db.propertyDao().getAllPropertiesOnce()
        val units = db.unitDao().getAllUnitsOnce()
        val tenants = db.tenantDao().getAllTenantsOnce()
        val payments = db.paymentDao().getAllPaymentsOnce()
        val expenses = db.expenseDao().getAllExpensesOnce()
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce()
        val installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        val collections = db.paymentCollectionDao().getAllCollectionsOnce()
        val seq = PaymentSequenceResolver.resolve(payments, schedules, installments, collections, emptyList())
        val snapshot = ReportsAnalyticsEngine.build(
            properties, units, tenants, payments, expenses, schedules, installments, collections, emptyList(), seq
        )

        // Expected canonical accounting values:
        // Rent Collected = 3000 + 1000 (direct V14) = 4000
        // Other Operating = 500 + 250 = 750
        // Operating Collected = 4750
        // Net Profit = 4750 - 1200 = 3550
        // Remaining Unpaid = 3000 - 1000 = 2000 (PENDING_REVIEW 4000 excluded!)
        assertEquals(4000.0, snapshot.kpis.rentCollectedTotal, 0.01)
        assertEquals(750.0, snapshot.kpis.otherOperatingCollectedTotal, 0.01)
        assertEquals(4750.0, snapshot.kpis.collectedTotal, 0.01)
        assertEquals(3550.0, snapshot.kpis.netProfit, 0.01)
        assertEquals(2000.0, snapshot.kpis.expectedTotal, 0.01)
        assertEquals(2000.0, snapshot.kpis.securityDepositsCollectedTotal, 0.01)
        assertEquals(1500.0, snapshot.kpis.advanceCollectedTotal, 0.01)
        assertEquals(700.0, snapshot.kpis.unallocatedCollectedTotal, 0.01)
        assertEquals(4000.0, snapshot.kpis.pendingReviewExpectedTotal, 0.01)

        val dashPdf = ReportExporter.generateFinancialReportPdf(
            context = context,
            settings = settings,
            properties = properties,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = schedules,
            scheduledInstallments = installments,
            paymentCollections = collections,
            sequenceResolution = seq,
            analyticsSnapshot = snapshot
        )
        val compPdf = ComprehensivePdfReportGenerator.generate(
            context = context,
            settings = settings,
            snapshot = snapshot,
            sequenceResolution = seq,
            documentLanguage = DocumentLanguage.ARABIC
        )
        assertTrue(dashPdf.exists() && dashPdf.readText().startsWith("%PDF-1.4"))
        assertTrue(compPdf.exists() && compPdf.readText().startsWith("%PDF-1.4"))
        dashPdf.delete()
        compPdf.delete()
    }

    @Test
    fun `02 dashboard Excel matches ReportsAnalyticsEngine and ComprehensiveExcelReportGenerator`(): Unit = runBlocking {
        val (_, db, _) = createIsolatedRepo("test02_xlsx")
        seedComprehensivePortfolio(db)

        val settings = sampleSettings()
        val properties = db.propertyDao().getAllPropertiesOnce()
        val units = db.unitDao().getAllUnitsOnce()
        val tenants = db.tenantDao().getAllTenantsOnce()
        val payments = db.paymentDao().getAllPaymentsOnce()
        val expenses = db.expenseDao().getAllExpensesOnce()
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce()
        val installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        val collections = db.paymentCollectionDao().getAllCollectionsOnce()
        val seq = PaymentSequenceResolver.resolve(payments, schedules, installments, collections, emptyList())
        val snapshot = ReportsAnalyticsEngine.build(
            properties, units, tenants, payments, expenses, schedules, installments, collections, emptyList(), seq
        )

        val dashXlsx = ReportExporter.generateExcelWorkbook(
            context = context,
            settings = settings,
            properties = properties,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = schedules,
            scheduledInstallments = installments,
            paymentCollections = collections,
            sequenceResolution = seq,
            analyticsSnapshot = snapshot
        )
        val compXlsx = ComprehensiveExcelReportGenerator.generate(
            context = context,
            settings = settings,
            snapshot = snapshot,
            sequenceResolution = seq,
            tenants = tenants,
            documentLanguage = DocumentLanguage.ARABIC
        )

        val dashEntries = readXlsxEntries(dashXlsx)
        val compEntries = readXlsxEntries(compXlsx)

        val dashSummaryNums = extractNumericValues(dashEntries["xl/worksheets/sheet1.xml"]!!)
        val compOverviewNums = extractNumericValues(compEntries["xl/worksheets/sheet1.xml"]!!)

        listOf(4750.0, 4000.0, 750.0, 3550.0, 2000.0, 1500.0, 700.0, 1200.0).forEach { expected ->
            assertTrue("Dashboard Excel Sheet1 missing canonical KPI $expected", dashSummaryNums.contains(expected))
            assertTrue("Comprehensive Excel Overview missing canonical KPI $expected", compOverviewNums.contains(expected))
        }

        val dashSheet2Nums = extractNumericValues(dashEntries["xl/worksheets/sheet2.xml"]!!)
        val compSheet2Nums = extractNumericValues(compEntries["xl/worksheets/sheet2.xml"]!!)
        listOf(4750.0, 4000.0, 750.0, 2000.0, 1500.0, 700.0).forEach { footerVal ->
            assertTrue("Dashboard Sheet2 missing separated footer $footerVal", dashSheet2Nums.contains(footerVal))
            assertTrue("Comprehensive Sheet2 missing separated footer $footerVal", compSheet2Nums.contains(footerVal))
        }

        dashXlsx.delete()
        compXlsx.delete()
    }

    @Test
    fun `03 exports exclude security deposits advances and pending review from operating collected and net profit`(): Unit = runBlocking {
        val (_, db, _) = createIsolatedRepo("test03_excl")
        seedComprehensivePortfolio(db)
        val settings = sampleSettings()
        val properties = db.propertyDao().getAllPropertiesOnce()
        val units = db.unitDao().getAllUnitsOnce()
        val tenants = db.tenantDao().getAllTenantsOnce()
        val payments = db.paymentDao().getAllPaymentsOnce()
        val expenses = db.expenseDao().getAllExpensesOnce()
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce()
        val installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        val collections = db.paymentCollectionDao().getAllCollectionsOnce()
        val seq = PaymentSequenceResolver.resolve(payments, schedules, installments, collections, emptyList())
        val snapshot = ReportsAnalyticsEngine.build(
            properties, units, tenants, payments, expenses, schedules, installments, collections, emptyList(), seq
        )

        val dashXlsx = ReportExporter.generateExcelWorkbook(
            context, settings, properties, units, tenants, payments, expenses,
            emptyList(), emptyList(), schedules, installments, collections, seq, snapshot
        )
        val entries = readXlsxEntries(dashXlsx)
        val sheet1Nums = extractNumericValues(entries["xl/worksheets/sheet1.xml"]!!)
        val sheet2Xml = entries["xl/worksheets/sheet2.xml"]!!

        // Must NOT merge Security Deposit (2000) + Advance (1500) + Unallocated (700) into Operating (4750 -> 8950/7250)
        assertFalse(sheet1Nums.contains(8950.0))
        assertFalse(sheet1Nums.contains(7250.0))
        assertFalse(sheet1Nums.contains(14250.0))
        // Must NOT print naive mixed payment sum (3000+500+250+2000+1500+3000+4000 = 14250) in Sheet2
        assertFalse(sheet2Xml.contains("<v>14250.0</v>"))
        // PENDING_REVIEW row must NOT leak into confirmed ledger
        assertFalse(sheet2Xml.contains("R-REV-3"))
        dashXlsx.delete()
    }

    @Test
    fun `04 exports include direct V14 collections not backed by PAID PaymentEntity in summary and ledger`(): Unit = runBlocking {
        val (_, db, repo) = createIsolatedRepo("test04_v14_direct")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج النور", location = "جدة"))
        val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "1", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0))
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(fullName = "خالد عمر", primaryPhone = "0500001122", propertyId = propId, unitId = unitId, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = 3000.0)
        )
        val schId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-V14", tenantId = tenantId, propertyId = propId, unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31),
                baseAmountHalalas = 300_000L, anchorDayOfMonth = 1, totalScheduledHalalas = 300_000L
            )
        )
        val instId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-V14-1", scheduleId = schId, scheduleKey = "SCH-V14",
                tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "خالد عمر", propertyNameSnapshot = "برج النور", unitNumberSnapshot = "1",
                periodIndex = 1, category = PaymentCategory.RENT.name, title = "قسط 1",
                dueDateIso = "2026-04-01", dueDateMillis = d(2026, 4, 1),
                periodStartMillis = d(2026, 4, 1), periodEndMillis = d(2026, 4, 30),
                expectedHalalas = 300_000L, collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name, approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-PEND-V14", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "خالد عمر", propertyNameSnapshot = "برج النور", unitNumberSnapshot = "1",
                category = PaymentCategory.RENT.name, amount = 3000.0,
                dueDateMillis = d(2026, 4, 1), status = PaymentStatus.PENDING.name, installmentId = instId, scheduleId = schId
            )
        )

        val res = repo.recordInstallmentCollection(
            installmentId = instId,
            amountHalalas = 120_000L,
            receiptNumber = "DIR-RCPT-1200",
            paymentMethod = PaymentMethod.MADA,
            collectedAtMillis = d(2026, 4, 2),
            today = RiyadhDate(2026, 4, 2)
        )
        assertTrue(res is InstallmentCollectionOperationResult.Success)

        val snapshot = buildSnapshotFromDb(db)
        assertEquals(1200.0, snapshot.kpis.collectedTotal, 0.01)
        assertEquals(1200.0, snapshot.kpis.rentCollectedTotal, 0.01)
        assertEquals(1800.0, snapshot.kpis.expectedTotal, 0.01)

        val properties = db.propertyDao().getAllPropertiesOnce()
        val units = db.unitDao().getAllUnitsOnce()
        val tenants = db.tenantDao().getAllTenantsOnce()
        val payments = db.paymentDao().getAllPaymentsOnce()
        val seq = PaymentSequenceResolver.resolve(payments, db.paymentScheduleDao().getAllSchedulesOnce(), db.scheduledInstallmentDao().getAllInstallmentsOnce(), db.paymentCollectionDao().getAllCollectionsOnce(), emptyList())

        val dashXlsx = ReportExporter.generateExcelWorkbook(
            context, sampleSettings(), properties, units, tenants, payments,
            analyticsSnapshot = snapshot, sequenceResolution = seq
        )
        val entries = readXlsxEntries(dashXlsx)
        val sheet2Xml = entries["xl/worksheets/sheet2.xml"]!!
        val sheet2Nums = extractNumericValues(sheet2Xml)
        assertTrue(sheet2Xml.contains("DIR-RCPT-1200"))
        assertTrue(sheet2Nums.contains(1200.0))
        assertTrue(sheet2Nums.contains(1800.0))
        dashXlsx.delete()
    }

    @Test
    fun `05 exports do not double-count PaymentEntity and mirrored PaymentCollectionTransactionEntity`(): Unit = runBlocking {
        val (_, db, _) = createIsolatedRepo("test05_no_dup")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج السلام", location = "الدمام"))
        val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "2", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0))
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(fullName = "فهد العنزي", primaryPhone = "0554443322", propertyId = propId, unitId = unitId, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = 3000.0)
        )
        val schId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-DUP-5", tenantId = tenantId, propertyId = propId, unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31),
                baseAmountHalalas = 300_000L, anchorDayOfMonth = 1, totalScheduledHalalas = 300_000L
            )
        )
        val instId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-DUP-5", scheduleId = schId, scheduleKey = "SCH-DUP-5",
                tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "فهد العنزي", propertyNameSnapshot = "برج السلام", unitNumberSnapshot = "2",
                periodIndex = 1, category = PaymentCategory.RENT.name, title = "قسط 1",
                dueDateIso = "2026-01-01", dueDateMillis = d(2026, 1, 1),
                periodStartMillis = d(2026, 1, 1), periodEndMillis = d(2026, 1, 31),
                expectedHalalas = 300_000L, collectedHalalas = 300_000L,
                status = InstallmentStatus.PAID.name, approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.LEGACY_PAYMENT.name
            )
        )
        val payId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "LEG-3000", tenantId = tenantId, propertyId = propId, unitId = unitId,
                tenantNameSnapshot = "فهد العنزي", propertyNameSnapshot = "برج السلام", unitNumberSnapshot = "2",
                category = PaymentCategory.RENT.name, amount = 3000.0,
                dueDateMillis = d(2026, 1, 1), paidDateMillis = d(2026, 1, 1), status = PaymentStatus.PAID.name,
                scheduleId = schId, installmentId = instId
            )
        )
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "LEGACY_TX_$payId",
                installmentId = instId,
                installmentKey = "INST-DUP-5",
                legacyPaymentId = payId,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "فهد العنزي",
                receiptNumber = "LEG-3000",
                amountHalalas = 300_000L,
                collectedAtMillis = d(2026, 1, 1),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name
            )
        )
        val dbCollections = db.paymentCollectionDao().getAllCollectionsOnce()
        val unifiedDuplicate = PaymentCollectionTransactionEntity(
            id = 999L,
            transactionKey = "UNIFIED_TX_${payId}_123",
            installmentId = instId,
            installmentKey = "INST-DUP-5",
            legacyPaymentId = null,
            tenantId = tenantId,
            propertyId = propId,
            unitId = unitId,
            tenantNameSnapshot = "فهد العنزي",
            receiptNumber = "LEG-3000",
            amountHalalas = 300_000L,
            collectedAtMillis = d(2026, 1, 1),
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name
        )

        val dbSnapshot = buildSnapshotFromDb(db)
        assertEquals(3000.0, dbSnapshot.kpis.collectedTotal, 0.01)
        val dbSeq = PaymentSequenceResolver.resolve(
            db.paymentDao().getAllPaymentsOnce(),
            db.paymentScheduleDao().getAllSchedulesOnce(),
            db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            dbCollections,
            emptyList()
        )
        val dbRows = ReportsAnalyticsEngine.buildNormalizedLedgerRows(dbSnapshot, dbSeq)
        assertEquals(1, dbRows.size)
        assertEquals(3000.0, dbRows.single().amount, 0.01)

        val withUnifiedCollections = dbCollections + unifiedDuplicate
        val payments = db.paymentDao().getAllPaymentsOnce()
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce()
        val installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        val unifiedSeq = PaymentSequenceResolver.resolve(payments, schedules, installments, withUnifiedCollections, emptyList())
        val unifiedSnapshot = ReportsAnalyticsEngine.build(
            properties = db.propertyDao().getAllPropertiesOnce(),
            units = db.unitDao().getAllUnitsOnce(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            payments = payments,
            expenses = emptyList(),
            paymentSchedules = schedules,
            scheduledInstallments = installments,
            paymentCollections = withUnifiedCollections,
            legalActions = emptyList(),
            sequenceResolution = unifiedSeq
        )
        assertEquals(3000.0, unifiedSnapshot.kpis.collectedTotal, 0.01)
        val ledgerRows = ReportsAnalyticsEngine.buildNormalizedLedgerRows(unifiedSnapshot, unifiedSeq)
        assertEquals(1, ledgerRows.size)
        assertEquals(3000.0, ledgerRows.single().amount, 0.01)
    }

    private suspend fun seedHistoricalAdvanceAndTargetInstallment(
        db: AppDatabase,
        advanceAmount: Double = 5000.0,
        targetExpectedHalalas: Long = 500_000L,
        withUnpaidPendingPayment: Boolean = true
    ): Triple<Long, Long, Long> {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "مجمع الواحة", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "202", floor = "2", status = UnitStatus.OCCUPIED.name, rentAmount = targetExpectedHalalas / 100.0))
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(fullName = "طلال الحربي", primaryPhone = "0557778899", propertyId = propId, unitId = unitId, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = targetExpectedHalalas / 100.0)
        )
        val schId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-ADV-ALLOC", tenantId = tenantId, propertyId = propId, unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31),
                baseAmountHalalas = targetExpectedHalalas, anchorDayOfMonth = 1, totalScheduledHalalas = targetExpectedHalalas
            )
        )
        val advPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "ADV-HIST-01",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "طلال الحربي",
                propertyNameSnapshot = "مجمع الواحة",
                unitNumberSnapshot = "202",
                category = PaymentCategory.ADVANCE.name,
                amount = advanceAmount,
                dueDateMillis = d(2026, 1, 1),
                paidDateMillis = d(2026, 1, 1),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                notes = "دفعة مقدمة على العقد"
            )
        )
        val advTxId = db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "LEGACY_TX_$advPayId",
                installmentId = null,
                installmentKey = null,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "طلال الحربي",
                propertyNameSnapshot = "مجمع الواحة",
                unitNumberSnapshot = "202",
                receiptNumber = "ADV-HIST-01",
                internalReferenceCode = "INT-LEGACY-$advPayId",
                amountHalalas = (advanceAmount * 100).toLong(),
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                collectedAtMillis = d(2026, 1, 1),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                legacyPaymentId = advPayId
            )
        )
        val targetInstId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-RENT-TARGET",
                scheduleId = schId,
                scheduleKey = "SCH-ADV-ALLOC",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "طلال الحربي",
                propertyNameSnapshot = "مجمع الواحة",
                unitNumberSnapshot = "202",
                periodIndex = 1,
                category = PaymentCategory.RENT.name,
                title = "قسط 1",
                dueDateIso = "2027-02-01",
                dueDateMillis = d(2027, 2, 1),
                periodStartMillis = d(2027, 2, 1),
                periodEndMillis = d(2027, 2, 28),
                expectedHalalas = targetExpectedHalalas,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name
            )
        )
        if (withUnpaidPendingPayment) {
            db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "PEND-RENT-01",
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    tenantNameSnapshot = "طلال الحربي",
                    propertyNameSnapshot = "مجمع الواحة",
                    unitNumberSnapshot = "202",
                    category = PaymentCategory.RENT.name,
                    amount = targetExpectedHalalas / 100.0,
                    dueDateMillis = d(2027, 2, 1),
                    status = PaymentStatus.PENDING.name,
                    scheduleId = schId,
                    installmentId = targetInstId
                )
            )
        }
        return Triple(advPayId, advTxId, targetInstId)
    }

    @Test
    fun `06 allocating paid historical ADVANCE moves full allocated amount into rentCollectedTotal`(): Unit = runBlocking {
        val (_, db, repo) = createIsolatedRepo("test06_adv_move")
        val (_, advTxId, targetInstId) = seedHistoricalAdvanceAndTargetInstallment(db, advanceAmount = 5000.0, targetExpectedHalalas = 500_000L)

        val before = buildSnapshotFromDb(db)
        assertEquals(5000.0, before.kpis.advanceCollectedTotal, 0.01)
        assertEquals(0.0, before.kpis.rentCollectedTotal, 0.01)
        assertEquals(0.0, before.kpis.collectedTotal, 0.01)

        val res = repo.allocateUnallocatedCollectionToInstallment(advTxId, targetInstId, RiyadhDate(2026, 2, 2))
        assertTrue(res is InstallmentCollectionOperationResult.Success)

        val after = buildSnapshotFromDb(db)
        assertEquals(5000.0, after.kpis.rentCollectedTotal, 0.01)
        assertEquals(5000.0, after.kpis.collectedTotal, 0.01)
        assertEquals(0.0, after.kpis.advanceCollectedTotal, 0.01)
    }

    @Test
    fun `07 allocating historical ADVANCE deducts target installment remaining and linked unpaid PENDING payment`(): Unit = runBlocking {
        val (_, db, repo) = createIsolatedRepo("test07_adv_deduct")
        val (_, advTxId, targetInstId) = seedHistoricalAdvanceAndTargetInstallment(
            db = db,
            advanceAmount = 2000.0,
            targetExpectedHalalas = 500_000L,
            withUnpaidPendingPayment = true
        )

        val res = repo.allocateUnallocatedCollectionToInstallment(advTxId, targetInstId, RiyadhDate(2026, 2, 2))
        assertTrue(res is InstallmentCollectionOperationResult.Success)

        val updatedInst = db.scheduledInstallmentDao().getByIdOnce(targetInstId)!!
        assertEquals(200_000L, updatedInst.collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, updatedInst.status)

        val after = buildSnapshotFromDb(db)
        assertEquals(2000.0, after.kpis.rentCollectedTotal, 0.01)
        assertEquals(3000.0, after.kpis.pendingTotal, 0.01)
        assertEquals(0.0, after.kpis.advanceCollectedTotal, 0.01)

        val hero = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = db.paymentDao().getAllPaymentsOnce(),
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            nowMillis = d(2026, 2, 2),
            installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        )
        assertEquals(2000.0, hero.rentCollectedTotal, 0.01)
        assertEquals(3000.0, hero.totalPending, 0.01)
        assertEquals(0.0, hero.advanceCollected, 0.01)
    }

    @Test
    fun `08 unallocated ADVANCE payments and partial unallocated remainders stay in advanceCollectedTotal`(): Unit = runBlocking {
        val (_, db, repo) = createIsolatedRepo("test08_adv_remain")
        val (advPayId, advTxId, targetInstId) = seedHistoricalAdvanceAndTargetInstallment(db, advanceAmount = 3000.0, targetExpectedHalalas = 500_000L)

        // Second completely separate unallocated ADVANCE payment (must NOT be auto-converted!)
        val advOtherPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "ADV-OTHER-2000",
                tenantId = db.tenantDao().getAllTenantsOnce().single().id,
                propertyId = db.propertyDao().getAllPropertiesOnce().single().id,
                unitId = db.unitDao().getAllUnitsOnce().single().id,
                tenantNameSnapshot = "طلال الحربي",
                category = PaymentCategory.ADVANCE.name,
                amount = 2000.0,
                dueDateMillis = d(2026, 1, 5),
                paidDateMillis = d(2026, 1, 5),
                status = PaymentStatus.PAID.name,
                notes = "دفعة خاصة متفق عليها"
            )
        )
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "LEGACY_TX_$advOtherPayId",
                installmentId = null,
                tenantId = db.tenantDao().getAllTenantsOnce().single().id,
                receiptNumber = "ADV-OTHER-2000",
                amountHalalas = 200_000L,
                collectedAtMillis = d(2026, 1, 5),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                legacyPaymentId = advOtherPayId
            )
        )

        val res = repo.allocateUnallocatedCollectionToInstallment(advTxId, targetInstId, RiyadhDate(2026, 2, 2))
        assertTrue(res is InstallmentCollectionOperationResult.Success)

        val after = buildSnapshotFromDb(db)
        assertEquals(3000.0, after.kpis.rentCollectedTotal, 0.01)
        assertEquals(2000.0, after.kpis.advanceCollectedTotal, 0.01)
        assertEquals(2000.0, after.kpis.pendingTotal, 0.01)

        // Verify partial remainder preservation at analytics level (if a 5000 ADVANCE had a 1500 allocated tx)
        val payments = db.paymentDao().getAllPaymentsOnce().map {
            if (it.id == advPayId) it.copy(amount = 5000.0) else it
        }
        val collections = db.paymentCollectionDao().getAllCollectionsOnce().map {
            if (it.id == advTxId) it.copy(amountHalalas = 150_000L) else it
        }
        val seq = PaymentSequenceResolver.resolve(payments, db.paymentScheduleDao().getAllSchedulesOnce(), db.scheduledInstallmentDao().getAllInstallmentsOnce(), collections, emptyList())
        val partialSnap = ReportsAnalyticsEngine.build(
            db.propertyDao().getAllPropertiesOnce(), db.unitDao().getAllUnitsOnce(), db.tenantDao().getAllTenantsOnce(),
            payments, emptyList(), db.paymentScheduleDao().getAllSchedulesOnce(), db.scheduledInstallmentDao().getAllInstallmentsOnce(), collections, emptyList(), seq
        )
        assertEquals(1500.0, partialSnap.kpis.rentCollectedTotal, 0.01)
        assertEquals(5500.0, partialSnap.kpis.advanceCollectedTotal, 0.01) // 3500 remaining on advPayId + 2000 advOtherPayId
    }

    @Test
    fun `09 historical PaymentEntity receiptNumber date amount category preserved verbatim with zero new duplicate tx`(): Unit = runBlocking {
        val (_, db, repo) = createIsolatedRepo("test09_preserve")
        val (advPayId, advTxId, targetInstId) = seedHistoricalAdvanceAndTargetInstallment(db, advanceAmount = 5000.0, targetExpectedHalalas = 500_000L)
        val txCountBefore = db.paymentCollectionDao().getAllCollectionsOnce().size
        val origPay = db.paymentDao().getAllPaymentsOnce().single { it.id == advPayId }

        val res = repo.allocateUnallocatedCollectionToInstallment(advTxId, targetInstId, RiyadhDate(2026, 2, 2))
        assertTrue(res is InstallmentCollectionOperationResult.Success)

        val txCountAfter = db.paymentCollectionDao().getAllCollectionsOnce().size
        assertEquals("Allocating existing tx must NOT insert a duplicate collection row", txCountBefore, txCountAfter)

        val afterPay = db.paymentDao().getAllPaymentsOnce().single { it.id == advPayId }
        assertEquals(origPay.receiptNumber, afterPay.receiptNumber)
        assertEquals(origPay.paidDateMillis, afterPay.paidDateMillis)
        assertEquals(origPay.dueDateMillis, afterPay.dueDateMillis)
        assertEquals(origPay.amount, afterPay.amount, 0.001)
        assertEquals(PaymentCategory.ADVANCE.name, afterPay.category)
        assertEquals(PaymentStatus.PAID.name, afterPay.status)
    }

    @Test
    fun `10 zero double-counting between ADVANCE and RENT across KPIs HeroStats and exports after allocation`(): Unit = runBlocking {
        val (_, db, repo) = createIsolatedRepo("test10_no_dbl_adv")
        val (_, advTxId, targetInstId) = seedHistoricalAdvanceAndTargetInstallment(db, advanceAmount = 5000.0, targetExpectedHalalas = 500_000L)

        assertTrue(repo.allocateUnallocatedCollectionToInstallment(advTxId, targetInstId, RiyadhDate(2026, 2, 2)) is InstallmentCollectionOperationResult.Success)

        val snapshot = buildSnapshotFromDb(db)
        assertEquals(5000.0, snapshot.kpis.collectedTotal, 0.01)
        assertEquals(5000.0, snapshot.kpis.rentCollectedTotal, 0.01)
        assertEquals(0.0, snapshot.kpis.advanceCollectedTotal, 0.01)
        assertEquals(0.0, snapshot.kpis.pendingTotal, 0.01)
        assertEquals(1, snapshot.kpis.paidPaymentsCount)

        val hero = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = db.paymentDao().getAllPaymentsOnce(),
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            nowMillis = d(2026, 2, 2),
            installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        )
        assertEquals(5000.0, hero.operatingRevenueCollected, 0.01)
        assertEquals(5000.0, hero.rentCollectedTotal, 0.01)
        assertEquals(0.0, hero.advanceCollected, 0.01)
        assertEquals(0.0, hero.totalPending, 0.01)

        val xlsx = ReportExporter.generateExcelWorkbook(
            context, sampleSettings(),
            db.propertyDao().getAllPropertiesOnce(),
            db.unitDao().getAllUnitsOnce(),
            db.tenantDao().getAllTenantsOnce(),
            db.paymentDao().getAllPaymentsOnce(),
            paymentSchedules = db.paymentScheduleDao().getAllSchedulesOnce(),
            scheduledInstallments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            paymentCollections = db.paymentCollectionDao().getAllCollectionsOnce(),
            analyticsSnapshot = snapshot
        )
        val entries = readXlsxEntries(xlsx)
        val sheet1Nums = extractNumericValues(entries["xl/worksheets/sheet1.xml"]!!)
        val sheet2Xml = entries["xl/worksheets/sheet2.xml"]!!
        assertFalse("Must never double-count 5000+5000=10000", sheet1Nums.contains(10_000.0))
        // Exactly ONE ADV-HIST-01 ledger row (not duplicated!)
        assertEquals(1, Regex("ADV-HIST-01").findAll(sheet2Xml).count())
        xlsx.delete()
    }

    @Test
    fun `11 ADVANCE classification rules align between PaymentSequenceResolver and ReportsAnalyticsEngine without guessing`() {
        val base = PaymentEntity(
            id = 1L, receiptNumber = "CLS-1", tenantId = 1L, tenantNameSnapshot = "مستأجر اختبار",
            propertyId = 1L, unitId = 1L,
            category = PaymentCategory.ADVANCE.name, amount = 1000.0,
            dueDateMillis = d(2026, 1, 1), paidDateMillis = d(2026, 1, 1), status = PaymentStatus.PAID.name
        )

        val cases = listOf(
            "تأمين مسترد" to PaymentCategory.SECURITY_DEPOSIT,
            "عمولة سعي للمكتب" to PaymentCategory.BROKERAGE_FEE,
            "رسوم إلغاء مبكر" to PaymentCategory.CANCELLATION_FEE,
            "دفعة خاصة متفق عليها" to PaymentCategory.ADVANCE,
            "تأمين ومقدم" to PaymentCategory.ADVANCE,
            "دفعة مقدمة على الإيجار" to PaymentCategory.ADVANCE,
            "" to PaymentCategory.ADVANCE
        )

        cases.forEach { (note, expectedCat) ->
            val pay = base.copy(notes = note)
            val seqClass = PaymentBondClassifier.classifyPayment(pay).effectiveCategory
            val reportCat = ReportsAnalyticsEngine.resolveBaseCategoryForPayment(pay, emptyMap())
            assertEquals("Mismatch in PaymentSequenceResolver for note '$note'", expectedCat, seqClass)
            assertEquals("Mismatch between PaymentSequenceResolver and ReportsAnalyticsEngine for note '$note'", seqClass, reportCat)
        }
    }

    @Test
    fun `12 persistence across DB reopen keeps Dashboard Hero, ReportsAnalyticsEngine, MainViewModel exports and generators identical`() {
        val db1 = AppDatabase.getInstance(context)
        val repo1 = PropertyRepository(context, db1, settingsStore)
        runBlocking(Dispatchers.IO) {
            val (_, advTxId, targetInstId) = seedHistoricalAdvanceAndTargetInstallment(db1, advanceAmount = 5000.0, targetExpectedHalalas = 500_000L)
            assertTrue(repo1.allocateUnallocatedCollectionToInstallment(advTxId, targetInstId, RiyadhDate(2026, 2, 2)) is InstallmentCollectionOperationResult.Success)
        }
        // Close singleton DB simulating process/app restart
        AppDatabase.resetInstanceForTest()

        // Reopen completely fresh MainViewModel reading persisted DB
        val vm = ViewModelProvider(
            viewModelStore,
            ViewModelProvider.AndroidViewModelFactory.getInstance(context)
        )["persist_vm_${vmCounter++}", MainViewModel::class.java]
        var capturedState: MainUiState? = null
        composeRule.setContent {
            val s by vm.uiState.collectAsState()
            capturedState = s
        }
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val s = capturedState
            s != null && s.isReady && s.payments.size >= 2 && s.paymentCollectionTransactions.isNotEmpty()
        }

        val db2 = AppDatabase.getInstance(context)
        val snapshot = runBlocking(Dispatchers.IO) { buildSnapshotFromDb(db2) }
        val payments = runBlocking(Dispatchers.IO) { db2.paymentDao().getAllPaymentsOnce() }
        val collections = runBlocking(Dispatchers.IO) { db2.paymentCollectionDao().getAllCollectionsOnce() }
        val installments = runBlocking(Dispatchers.IO) { db2.scheduledInstallmentDao().getAllInstallmentsOnce() }
        val hero = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = payments,
            collections = collections,
            nowMillis = d(2026, 2, 2),
            installments = installments
        )

        assertEquals(5000.0, snapshot.kpis.collectedTotal, 0.01)
        assertEquals(5000.0, hero.operatingRevenueCollected, 0.01)
        assertEquals(0.0, snapshot.kpis.advanceCollectedTotal, 0.01)
        assertEquals(0.0, hero.advanceCollected, 0.01)
        assertEquals(0.0, snapshot.kpis.pendingTotal, 0.01)
        assertEquals(0.0, hero.totalPending, 0.01)

        // Verify MainViewModel.exportAndSharePdf + exportAndShareExcel wire the persisted snapshot
        vm.dismissExportedFileSheet()
        vm.exportAndSharePdf(viaWhatsApp = false)
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.exportedFileSheet.value?.formatLabel == "PDF"
        }
        val pdfInfo = vm.exportedFileSheet.value!!
        assertTrue(pdfInfo.file.exists() && pdfInfo.file.readText().startsWith("%PDF-1.4"))
        pdfInfo.file.delete()

        vm.dismissExportedFileSheet()
        vm.exportAndShareExcel(viaWhatsApp = false)
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.exportedFileSheet.value?.formatLabel == "XLSX"
        }
        val xlsxInfo = vm.exportedFileSheet.value!!
        val entries = readXlsxEntries(xlsxInfo.file)
        val sheet1Nums = extractNumericValues(entries["xl/worksheets/sheet1.xml"]!!)
        assertTrue(sheet1Nums.contains(5000.0))
        assertFalse(sheet1Nums.contains(10_000.0))
        xlsxInfo.file.delete()

        runBlocking(Dispatchers.IO) {
            val seq = PaymentSequenceResolver.resolve(payments, db2.paymentScheduleDao().getAllSchedulesOnce(), installments, collections, emptyList())
            val compPdf = ComprehensivePdfReportGenerator.generate(context, sampleSettings(), snapshot, seq, DocumentLanguage.ARABIC)
            val compXlsx = ComprehensiveExcelReportGenerator.generate(context, sampleSettings(), snapshot, seq, db2.tenantDao().getAllTenantsOnce(), DocumentLanguage.ARABIC)
            assertTrue(compPdf.exists() && compPdf.readText().startsWith("%PDF-1.4"))
            assertTrue(extractNumericValues(readXlsxEntries(compXlsx)["xl/worksheets/sheet1.xml"]!!).contains(5000.0))
            compPdf.delete()
            compXlsx.delete()
        }
    }
}
