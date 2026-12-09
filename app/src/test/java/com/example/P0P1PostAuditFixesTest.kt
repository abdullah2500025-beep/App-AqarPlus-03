package com.example

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.payments.RiyadhDate
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptContextResolver
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportPeriodPreset
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.ui.DashboardMetrics
import com.example.ui.HeroDashboardStatsCalculator
import com.example.ui.HeroPeriodKind
import com.example.ui.MainUiState
import com.example.ui.screens.HeroFinancialOverviewCard
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.UnitDetailScreen
import com.example.ui.theme.AppColors
import com.example.ui.theme.EmeraldEstateTheme
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.example.data.local.LegalActionEntity
import com.example.ui.HeroPortfolioSummary
import com.example.ui.screens.ExpectedCollectionsScreen
import com.example.ui.screens.PaymentReversalFeedbackBus
import com.example.ui.screens.PaymentReversalSheet
import com.example.utils.ComprehensiveExcelReportGenerator
import com.example.utils.ComprehensivePdfReportGenerator
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp", shadows = [ShadowTestPdfDocument::class])
class P0P1PostAuditFixesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var repo: PropertyRepository
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        val defaults = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        Formatters.configure(
            dateFormatKey = defaults.dateFormatPattern,
            numberFormatKey = defaults.numberFormatMode,
            languageCode = "ar"
        )
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PropertyRepository(context, db, SettingsDataStore(context))
    }

    @After
    fun tearDown() {
        db.close()
        TimeZone.setDefault(originalTimeZone)
    }

    private fun emptyResolution() = PaymentSequenceResolution(
        paymentSequenceById = emptyMap(),
        installmentSequenceById = emptyMap(),
        collectionSequenceById = emptyMap(),
        tenantProgressById = emptyMap()
    )

    private fun d(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        return Calendar.getInstance(TimeZone.getDefault()).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `01 FinancialsScreen renders Section 3 Expected Collections and Section 4 Unallocated Collections properly`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val prop = PropertyEntity(id = 1L, name = "برج النخيل", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        val tenant = TenantEntity(
            id = 100L, fullName = "خالد القحطاني", primaryPhone = "0500000001",
            propertyId = 1L, unitId = 10L, leaseStartMillis = today.toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(180).toEndOfDayMillis(), rentAmount = 3000.0
        )
        val expectedPayment = PaymentEntity(
            id = 201L, receiptNumber = "EXP-201", tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "خالد القحطاني", propertyNameSnapshot = "برج النخيل", unitNumberSnapshot = "101",
            category = PaymentCategory.RENT.name, amount = 3000.0,
            dueDateMillis = today.toNoonMillis(), status = PaymentStatus.PENDING.name
        )
        val unallocTx = PaymentCollectionTransactionEntity(
            id = 301L,
            transactionKey = "UNALLOC-301",
            installmentId = null,
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantNameSnapshot = "خالد القحطاني",
            propertyNameSnapshot = "برج النخيل",
            unitNumberSnapshot = "101",
            receiptNumber = "UNA-301",
            amountHalalas = 150_000L,
            paymentMethod = PaymentMethod.BANK_TRANSFER.name,
            collectedAtMillis = nowMillis,
            allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name
        )

        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(expectedPayment),
            paymentCollectionTransactions = listOf(unallocTx),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    referenceTimeMillis = nowMillis
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tab_expected_collections").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("expected_collections_summary_card").assertIsDisplayed()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("expected_payment_card_201"))
        composeTestRule.onNodeWithTag("expected_payment_card_201").assertIsDisplayed()

        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("financials_sections_bar"))
        composeTestRule.onNodeWithTag("tab_unallocated_collections").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unallocated_collections_summary_card").assertIsDisplayed()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("unallocated_collection_card_301"))
        composeTestRule.onNodeWithTag("unallocated_collection_card_301").assertIsDisplayed()
    }

    @Test
    fun `02 batch selection works cleanly across Section 0 Receipts, Section 2 Debts, and Section 3 Expected`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val rent1 = PaymentEntity(
            id = 1L, receiptNumber = "R-1", tenantId = 10L, tenantNameSnapshot = "سعد",
            category = PaymentCategory.RENT.name, amount = 1000.0,
            dueDateMillis = nowMillis, status = PaymentStatus.PENDING.name
        )
        val rent2 = PaymentEntity(
            id = 2L, receiptNumber = "R-2", tenantId = 10L, tenantNameSnapshot = "سعد",
            category = PaymentCategory.RENT.name, amount = 1500.0,
            dueDateMillis = nowMillis + 86_400_000L, status = PaymentStatus.PENDING.name
        )
        val debt1 = PaymentEntity(
            id = 3L, receiptNumber = "D-3", tenantId = 10L, tenantNameSnapshot = "سعد",
            category = PaymentCategory.DEBT.name, amount = 400.0,
            dueDateMillis = nowMillis - 86_400_000L, status = PaymentStatus.OVERDUE.name
        )
        val debt2 = PaymentEntity(
            id = 4L, receiptNumber = "D-4", tenantId = 10L, tenantNameSnapshot = "سعد",
            category = PaymentCategory.DEBT.name, amount = 600.0,
            dueDateMillis = nowMillis, status = PaymentStatus.PENDING.name
        )

        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            payments = listOf(rent1, rent2, debt1, debt2),
            settings = CompanySettings(languageCode = "en", currencySymbol = "SAR")
        )

        val collectedBatches = mutableListOf<List<Long>>()
        composeTestRule.setContent {
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onBatchPay = { selected -> collectedBatches += selected.map { it.id } },
                    referenceTimeMillis = nowMillis
                )
            }
        }
        composeTestRule.waitForIdle()

        // Section 0: select 1 via longClick, then select all, then confirm batch
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("payment_card_1"))
        composeTestRule.onNodeWithTag("payment_card_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("batch_payment_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("batch_select_all_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("batch_pay_confirm_button").performClick()
        composeTestRule.waitForIdle()
        // Section 0 excludes unpaid DEBT items (shown in Section 2 tab_debts)
        assertEquals(listOf(1L, 2L), collectedBatches.last())

        // Section 2 (Debts): select debt_card_3, select all -> {3, 4}
        composeTestRule.onNodeWithTag("tab_debts").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("debt_card_3"))
        composeTestRule.onNodeWithTag("debt_card_3").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("batch_payment_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("batch_select_all_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("batch_pay_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(3L, 4L), collectedBatches.last())

        // Section 3 (Expected): select expected_payment_card_1, select all -> {1, 2, 3, 4}
        composeTestRule.onNodeWithTag("tab_expected_collections").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("expected_payment_card_1"))
        composeTestRule.onNodeWithTag("expected_payment_card_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("batch_payment_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("batch_select_all_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("batch_pay_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(1L, 2L, 3L, 4L), collectedBatches.last())
    }

    @Test
    fun `03 ReceiptDocumentBuilder parses both legacy and new partial payment notes in AR and EN`() {
        val settingsAr = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        val settingsEn = CompanySettings(languageCode = "en", currencySymbol = "SAR")

        val arNewNotes = PaymentEntity(
            id = 10L, receiptNumber = "REC-10", tenantNameSnapshot = "مستأجر", category = PaymentCategory.RENT.name,
            amount = 1200.0, dueDateMillis = d(2026, 3, 1), paidDateMillis = d(2026, 3, 2),
            status = PaymentStatus.PAID.name,
            notes = "دفعة جزئية | الإجمالي 3,000.00 | المدفوع 1,200.00 | المتبقي على السند 1,800.00"
        )
        val arOldNotes = arNewNotes.copy(
            id = 11L,
            notes = "دفعة جزئية | الإجمالي ٣٠٠٠ | المدفوع ١٢٠٠ | المتبقي مديونية ١٨٠٠"
        )
        val enNewNotes = arNewNotes.copy(
            id = 12L,
            notes = "Partial payment | Total 3,000.00 | Paid 1,200.00 | Remaining balance 1,800.00"
        )
        val enOldNotes = arNewNotes.copy(
            id = 13L,
            notes = "Partial payment | Total 3000.00 | Paid 1200.00 | Remaining debt 1800.00"
        )

        val arCanonical = arNewNotes.copy(
            id = 14L,
            notes = "دفع جزئي: الإجمالي 3,000.00 • المدفوع 1,200.00 • المتبقي على السند 1,800.00"
        )
        val enCanonical = arNewNotes.copy(
            id = 15L,
            notes = "Partial payment: Total 3,000.00 • Paid 1,200.00 • Remaining balance 1,800.00"
        )

        val docArNew = ReceiptDocumentBuilder.build(payment = arNewNotes, settings = settingsAr)
        val docArOld = ReceiptDocumentBuilder.build(payment = arOldNotes, settings = settingsAr)
        val docEnNew = ReceiptDocumentBuilder.build(payment = enNewNotes, settings = settingsEn)
        val docEnOld = ReceiptDocumentBuilder.build(payment = enOldNotes, settings = settingsEn)
        val docArCanonical = ReceiptDocumentBuilder.build(payment = arCanonical, settings = settingsAr)
        val docEnCanonical = ReceiptDocumentBuilder.build(payment = enCanonical, settings = settingsEn)

        assertEquals(1800.0, docArNew.remainingBalanceNumeric, 0.01)
        assertEquals(1800.0, docArOld.remainingBalanceNumeric, 0.01)
        assertEquals(1800.0, docEnNew.remainingBalanceNumeric, 0.01)
        assertEquals(1800.0, docEnOld.remainingBalanceNumeric, 0.01)
        assertEquals(1800.0, docArCanonical.remainingBalanceNumeric, 0.01)
        assertEquals(1800.0, docEnCanonical.remainingBalanceNumeric, 0.01)
        assertTrue(docArNew.hasTableRemainingColumn)
        assertTrue(docArOld.hasTableRemainingColumn)
        assertTrue(docEnNew.hasTableRemainingColumn)
        assertTrue(docEnOld.hasTableRemainingColumn)
        assertTrue(docArCanonical.hasTableRemainingColumn)
        assertTrue(docEnCanonical.hasTableRemainingColumn)
    }

    @Test
    fun `04 ReceiptContextResolver and ReceiptDocumentBuilder hide remaining balances on REVERSED receipts`() {
        val inst = ScheduledInstallmentEntity(
            id = 50L, installmentKey = "INST-50", scheduleId = 5L, scheduleKey = "SCH-5",
            tenantId = 10L, propertyId = 1L, unitId = 2L,
            tenantNameSnapshot = "فهد", propertyNameSnapshot = "برج", unitNumberSnapshot = "102",
            periodIndex = 1, category = PaymentCategory.RENT.name, title = "دفعة 1",
            dueDateIso = "2026-03-01", dueDateMillis = d(2026, 3, 1),
            periodStartMillis = d(2026, 3, 1), periodEndMillis = d(2026, 3, 31),
            expectedHalalas = 400_000L, collectedHalalas = 100_000L,
            status = InstallmentStatus.PARTIALLY_PAID.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name
        )
        val reversedPay = PaymentEntity(
            id = 500L, receiptNumber = "REC-500", tenantId = 10L, propertyId = 1L, unitId = 2L,
            tenantNameSnapshot = "فهد", installmentId = 50L, category = PaymentCategory.RENT.name,
            amount = 1000.0, dueDateMillis = d(2026, 3, 1), paidDateMillis = d(2026, 3, 2),
            status = PaymentStatus.REVERSED.name,
            notes = "دفعة جزئية | الإجمالي 4,000.00 | المدفوع 1,000.00 | المتبقي على السند 3,000.00"
        )
        val ctx = ReceiptContextResolver.resolve(
            payment = reversedPay,
            tenants = emptyList(),
            properties = emptyList(),
            units = emptyList(),
            payments = listOf(reversedPay),
            scheduledInstallments = listOf(inst),
            sequenceResolution = emptyResolution(),
            userAccounts = emptyList(),
            ownerName = "Admin"
        )
        assertEquals(0.0, ctx.remainingBalanceAmount, 0.001)

        val doc = ReceiptDocumentBuilder.build(
            payment = reversedPay,
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س"),
            linkedInstallment = inst,
            remainingBalanceAmount = 3000.0 // Even if caller passes stale remaining
        )
        assertEquals(0.0, doc.remainingBalanceNumeric, 0.001)
        assertEquals("", doc.remainingBalanceFormatted)
        assertFalse(doc.hasTableRemainingColumn)
        assertEquals("", doc.totalRemainingTableFormatted)
        assertTrue(doc.paymentLineItems.all { it.remainingFormatted == "—" })
    }

    @Test
    fun `05 Analytics and HeroStats preserve UNALLOCATED_REVIEW and UNALLOCATED_HISTORICAL linked to PAID RENT`() {
        val prop = PropertyEntity(id = 1L, name = "برج العليا", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "A1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        val tenant = TenantEntity(
            id = 100L, fullName = "سلطان العتيبي", primaryPhone = "0550000010",
            propertyId = 1L, unitId = 10L, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = 3000.0
        )
        val paidRentReview = PaymentEntity(
            id = 11L, receiptNumber = "REV-11", tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "سلطان العتيبي",
            category = PaymentCategory.RENT.name, amount = 1200.0,
            dueDateMillis = d(2026, 4, 1), paidDateMillis = d(2026, 4, 2),
            status = PaymentStatus.PAID.name
        )
        val paidRentHist = PaymentEntity(
            id = 12L, receiptNumber = "HIST-12", tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "سلطان العتيبي",
            category = PaymentCategory.RENT.name, amount = 2300.0,
            dueDateMillis = d(2026, 4, 3), paidDateMillis = d(2026, 4, 3),
            status = PaymentStatus.PAID.name
        )
        val txReview = PaymentCollectionTransactionEntity(
            id = 201L, transactionKey = "UNIFIED_TX_11_UNALLOC",
            tenantId = 100L, propertyId = 1L, unitId = 10L,
            receiptNumber = "REV-11", amountHalalas = 120_000L,
            paymentMethod = PaymentMethod.BANK_TRANSFER.name,
            collectedAtMillis = d(2026, 4, 2),
            allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name,
            legacyPaymentId = 11L
        )
        val txHist = PaymentCollectionTransactionEntity(
            id = 202L, transactionKey = "LEGACY_TX_12",
            tenantId = 100L, propertyId = 1L, unitId = 10L,
            receiptNumber = "HIST-12", amountHalalas = 230_000L,
            paymentMethod = PaymentMethod.CASH.name,
            collectedAtMillis = d(2026, 4, 3),
            allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
            legacyPaymentId = 12L
        )

        val snap = ReportsAnalyticsEngine.build(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(paidRentReview, paidRentHist),
            expenses = emptyList(),
            paymentSchedules = emptyList(),
            scheduledInstallments = emptyList(),
            paymentCollections = listOf(txReview, txHist),
            legalActions = emptyList(),
            sequenceResolution = emptyResolution(),
            filter = ReportPeriodFilter(preset = ReportPeriodPreset.ALL_RECORDS)
        )

        assertEquals(2, snap.unallocatedCollections.size)
        assertEquals(3500.0, snap.kpis.unallocatedCollectedTotal, 0.01)
        assertEquals(0.0, snap.kpis.collectedTotal, 0.01)
        assertEquals(3500.0, snap.kpis.grossCashInflowTotal, 0.01)

        val heroStats = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.MONTHLY,
            payments = listOf(paidRentReview, paidRentHist),
            collections = listOf(txReview, txHist),
            nowMillis = d(2026, 4, 15)
        )
        assertEquals(3500.0, heroStats.unallocatedCollected, 0.01)
        assertEquals(3500.0, heroStats.collectedTotal, 0.01) // Unified Gross Cash Inflow includes both UNALLOCATED_HISTORICAL and UNALLOCATED_REVIEW
        assertEquals(0.0, heroStats.operatingRevenueCollected, 0.01)
    }

    @Test
    fun `06 zero double-counting when PAID RENT receipt splits between ALLOCATED and UNALLOCATED_REVIEW`() {
        val prop = PropertyEntity(id = 1L, name = "مجمع الشرق", location = "الدمام")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "B1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        val tenant = TenantEntity(
            id = 100L, fullName = "ماجد الدوسري", primaryPhone = "0550000020",
            propertyId = 1L, unitId = 10L, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = 3000.0
        )
        val inst = ScheduledInstallmentEntity(
            id = 70L, installmentKey = "INST-70", scheduleId = 7L, scheduleKey = "SCH-7",
            tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "ماجد الدوسري", propertyNameSnapshot = "مجمع الشرق", unitNumberSnapshot = "B1",
            periodIndex = 1, category = PaymentCategory.RENT.name, title = "دفعة 1",
            dueDateIso = "2026-04-01", dueDateMillis = d(2026, 4, 1),
            periodStartMillis = d(2026, 4, 1), periodEndMillis = d(2026, 4, 30),
            expectedHalalas = 300_000L, collectedHalalas = 300_000L,
            status = InstallmentStatus.PAID.name, approvalState = InstallmentApprovalState.CONFIRMED.name
        )
        val splitPayment = PaymentEntity(
            id = 77L, receiptNumber = "PAY-77", tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "ماجد الدوسري",
            category = PaymentCategory.RENT.name, amount = 5000.0,
            dueDateMillis = d(2026, 4, 1), paidDateMillis = d(2026, 4, 5),
            status = PaymentStatus.PAID.name
        )
        val allocTx = PaymentCollectionTransactionEntity(
            id = 801L, transactionKey = "UNIFIED_TX_77_INST_70",
            installmentId = 70L, installmentKey = "INST-70",
            tenantId = 100L, propertyId = 1L, unitId = 10L,
            receiptNumber = "PAY-77", amountHalalas = 300_000L,
            collectedAtMillis = d(2026, 4, 5), allocatedAtMillis = d(2026, 4, 5),
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
            legacyPaymentId = 77L
        )
        val unallocExcessTx = PaymentCollectionTransactionEntity(
            id = 802L, transactionKey = "UNIFIED_TX_77_UNALLOC",
            installmentId = null,
            tenantId = 100L, propertyId = 1L, unitId = 10L,
            receiptNumber = "PAY-77", amountHalalas = 200_000L,
            collectedAtMillis = d(2026, 4, 5),
            allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name,
            legacyPaymentId = 77L
        )

        val snap = ReportsAnalyticsEngine.build(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(splitPayment),
            expenses = emptyList(),
            paymentSchedules = emptyList(),
            scheduledInstallments = listOf(inst),
            paymentCollections = listOf(allocTx, unallocExcessTx),
            legalActions = emptyList(),
            sequenceResolution = emptyResolution(),
            filter = ReportPeriodFilter(preset = ReportPeriodPreset.ALL_RECORDS)
        )

        assertEquals(3000.0, snap.kpis.rentCollectedTotal, 0.01)
        assertEquals(3000.0, snap.kpis.collectedTotal, 0.01)
        assertEquals(2000.0, snap.kpis.unallocatedCollectedTotal, 0.01)
        assertEquals(5000.0, snap.kpis.grossCashInflowTotal, 0.01)

        val ledgerRows = ReportsAnalyticsEngine.buildNormalizedLedgerRows(
            snapshot = snap,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            sequenceResolution = emptyResolution()
        )
        assertEquals(5000.0, ledgerRows.sumOf { it.amount }, 0.01)
        assertEquals(1, ledgerRows.count { it.isUnallocatedCollection })
    }

    @Test
    fun `07 HeroFinancialOverviewCard wires installments to exclude PENDING_REVIEW and deduct direct collections`() {
        val nowMillis = d(2026, 6, 15, 10, 0)
        val approvedInst = ScheduledInstallmentEntity(
            id = 1L, installmentKey = "INST-1", scheduleId = 1L, scheduleKey = "SCH-1",
            tenantId = 10L, propertyId = 1L, unitId = 1L,
            tenantNameSnapshot = "أحمد", propertyNameSnapshot = "برج", unitNumberSnapshot = "101",
            periodIndex = 1, category = PaymentCategory.RENT.name, title = "قسط 1",
            dueDateIso = "2026-06-20", dueDateMillis = d(2026, 6, 20),
            periodStartMillis = d(2026, 6, 1), periodEndMillis = d(2026, 6, 30),
            expectedHalalas = 400_000L, collectedHalalas = 100_000L,
            status = InstallmentStatus.PARTIALLY_PAID.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name,
            legacyPaymentId = 10L
        )
        val pendingReviewInst = ScheduledInstallmentEntity(
            id = 2L, installmentKey = "INST-2", scheduleId = 1L, scheduleKey = "SCH-1",
            tenantId = 10L, propertyId = 1L, unitId = 1L,
            tenantNameSnapshot = "أحمد", propertyNameSnapshot = "برج", unitNumberSnapshot = "101",
            periodIndex = 2, category = PaymentCategory.RENT.name, title = "قسط 2",
            dueDateIso = "2026-06-25", dueDateMillis = d(2026, 6, 25),
            periodStartMillis = d(2026, 6, 1), periodEndMillis = d(2026, 6, 30),
            expectedHalalas = 500_000L, collectedHalalas = 0L,
            status = InstallmentStatus.SCHEDULED.name,
            approvalState = InstallmentApprovalState.PENDING_REVIEW.name,
            legacyPaymentId = 20L
        )
        val openApprovedPay = PaymentEntity(
            id = 10L, receiptNumber = "P-10", tenantId = 10L, propertyId = 1L, unitId = 1L,
            tenantNameSnapshot = "أحمد",
            installmentId = 1L, category = PaymentCategory.RENT.name, amount = 4000.0,
            dueDateMillis = d(2026, 6, 20), status = PaymentStatus.PENDING.name
        )
        val openPendingReviewPay = PaymentEntity(
            id = 20L, receiptNumber = "P-20", tenantId = 10L, propertyId = 1L, unitId = 1L,
            tenantNameSnapshot = "أحمد",
            installmentId = 2L, category = PaymentCategory.RENT.name, amount = 5000.0,
            dueDateMillis = d(2026, 6, 25), status = PaymentStatus.PENDING.name
        )
        val directTx = PaymentCollectionTransactionEntity(
            id = 101L, transactionKey = "DIR-101", installmentId = 1L, installmentKey = "INST-1",
            tenantId = 10L, propertyId = 1L, unitId = 1L, receiptNumber = "D-101",
            amountHalalas = 100_000L, collectedAtMillis = nowMillis,
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                HeroFinancialOverviewCard(
                    metrics = DashboardMetrics(),
                    payments = listOf(openApprovedPay, openPendingReviewPay),
                    collections = listOf(directTx),
                    installments = listOf(approvedInst, pendingReviewInst),
                    currency = "ر.س",
                    isEn = false,
                    colors = AppColors.current,
                    referenceTimeMillis = nowMillis,
                    onOpenFinancials = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Remaining pending = 4000 - 1000 = 3000 (5000 PENDING_REVIEW excluded)
        composeTestRule.onNodeWithTag("hero_collected_submetric_value", useUnmergedTree = true)
            .assertTextContains("1,000", substring = true)
        composeTestRule.onNodeWithTag("hero_pending_submetric_value", useUnmergedTree = true)
            .assertTextContains("3,000", substring = true)
    }

    @Test
    fun `08 device local timezone changes accurately drive date localization, period filters, and analytics`() {
        try {
            // Instant: 2026-06-30T22:30:00Z -> Jun 30 in UTC, July 1 in Asia/Riyadh (UTC+3), Jun 30 in America/New_York
            val utcBoundaryMillis = 1782858600000L

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
            val riyadhLocalDate = RiyadhDate.fromEpochMillis(utcBoundaryMillis)
            assertEquals(RiyadhDate(2026, 7, 1), riyadhLocalDate)

            val docRiyadh = DocumentFormattingContext.forReport(
                CompanySettings(languageCode = "en", dateFormatPattern = "yyyy/MM/dd"),
                DocumentLanguage.ENGLISH
            )
            assertEquals("2026/07/01", docRiyadh.formatDate(utcBoundaryMillis))

            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val nyLocalDate = RiyadhDate.fromEpochMillis(utcBoundaryMillis)
            assertEquals(RiyadhDate(2026, 6, 30), nyLocalDate)

            val docNy = DocumentFormattingContext.forReport(
                CompanySettings(languageCode = "en", dateFormatPattern = "yyyy/MM/dd"),
                DocumentLanguage.ENGLISH
            )
            assertEquals("2026/06/30", docNy.formatDate(utcBoundaryMillis))

            val payment = PaymentEntity(
                id = 91L, receiptNumber = "TZ-91", tenantId = 1L, propertyId = 1L, unitId = 1L,
                tenantNameSnapshot = "مستأجر",
                category = PaymentCategory.RENT.name, amount = 2500.0,
                dueDateMillis = utcBoundaryMillis, paidDateMillis = utcBoundaryMillis,
                status = PaymentStatus.PAID.name
            )
            val juneFilter = ReportPeriodFilter(preset = ReportPeriodPreset.SPECIFIC_MONTH, year = 2026, monthOneBased = 6)
            val nySnap = ReportsAnalyticsEngine.build(
                properties = listOf(PropertyEntity(id = 1L, name = "P1", location = "الرياض")),
                units = emptyList(), tenants = emptyList(),
                payments = listOf(payment), expenses = emptyList(),
                paymentSchedules = emptyList(), scheduledInstallments = emptyList(),
                paymentCollections = emptyList(), legalActions = emptyList(),
                sequenceResolution = emptyResolution(), filter = juneFilter
            )
            assertEquals(2500.0, nySnap.kpis.collectedTotal, 0.01)

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
            val riyadhSnap = ReportsAnalyticsEngine.build(
                properties = listOf(PropertyEntity(id = 1L, name = "P1", location = "الرياض")),
                units = emptyList(), tenants = emptyList(),
                payments = listOf(payment), expenses = emptyList(),
                paymentSchedules = emptyList(), scheduledInstallments = emptyList(),
                paymentCollections = emptyList(), legalActions = emptyList(),
                sequenceResolution = emptyResolution(), filter = juneFilter
            )
            assertEquals(0.0, riyadhSnap.kpis.collectedTotal, 0.01)
        } finally {
            TimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    fun `09 partial payment reversal restores installment balance cleanly and second reversal is idempotent`() = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الأمان", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "101", status = UnitStatus.VACANT.name, rentAmount = 4000.0))
        val tenantId = repo.saveTenantWithSchedule(
            tenant = TenantEntity(
                propertyId = propId, unitId = unitId, fullName = "نايف الحربي", primaryPhone = "0551234567",
                leaseStartMillis = RiyadhDate(2026, 1, 1).toStartOfDayMillis(),
                leaseEndMillis = RiyadhDate(2026, 12, 31).toEndOfDayMillis(),
                rentAmount = 4000.0, paymentCycle = PaymentCycle.SEMI_ANNUALLY.name
            ),
            customItems = emptyList(), generateInitialSchedulePayments = true, languageCode = "ar"
        )
        val claim = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.categoryEnum == PaymentCategory.RENT }
        val instBefore = db.scheduledInstallmentDao().getByIdOnce(claim.installmentId!!)!!
        assertEquals(400_000L, instBefore.expectedHalalas)

        val partialResult = repo.confirmPaymentsUnified(
            sourcePayments = listOf(claim),
            extraItems = emptyList(),
            isPartial = true,
            paidAmount = 1500.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            userNotes = "سداد جزئي أول",
            languageCode = "ar"
        )
        val partialReceipt = partialResult.paidReceipt
        // Decision #1: Partial payment stays on original installment/claim without creating a duplicate DEBT bond
        assertEquals(null, partialResult.createdDebt)
        val instAfterPartial = db.scheduledInstallmentDao().getByIdOnce(instBefore.id)!!
        assertEquals(150_000L, instAfterPartial.collectedHalalas)
        assertEquals(1500.0, partialReceipt.amount, 0.01)
        assertEquals(PaymentStatus.PAID, partialReceipt.statusEnum)

        val openClaimAfterPartial = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == claim.id }
        assertTrue(openClaimAfterPartial.isUnpaidOpen)
        assertEquals(2500.0, openClaimAfterPartial.amount, 0.01)
        assertTrue(db.paymentDao().getPaymentsForTenantOnce(tenantId).none { it.categoryEnum == PaymentCategory.DEBT })

        val rev1 = repo.revertPaymentTransaction(partialReceipt, "تحصيل خاطئ", "ar")
        assertTrue(rev1.wasPaid)
        assertFalse(rev1.alreadyProcessed)

        // Decision #2: Reversed receipt is preserved as REVERSED, original claim restored to 4,000, tx marked REVERSED (never deleted)
        val tenantPaymentsAfterRev = db.paymentDao().getPaymentsForTenantOnce(tenantId)
        val reversedReceiptRow = tenantPaymentsAfterRev.first { it.id == partialReceipt.id }
        assertEquals(PaymentStatus.REVERSED, reversedReceiptRow.statusEnum)
        val restoredClaim = tenantPaymentsAfterRev.first { it.id == claim.id }
        assertTrue(restoredClaim.isUnpaidOpen)
        assertEquals(4000.0, restoredClaim.amount, 0.01)
        assertEquals(0L, db.scheduledInstallmentDao().getByIdOnce(instBefore.id)!!.collectedHalalas)
        val collectionsAfterRev = db.paymentCollectionDao().getAllCollectionsOnce()
        assertTrue(collectionsAfterRev.any { it.legacyPaymentId == partialReceipt.id && it.allocationStatus == CollectionAllocationStatus.REVERSED.name })
        assertTrue(
            db.contractScheduleAuditDao().getAllAuditLogsOnce().any {
                it.actionType == "REVERSE_PAYMENT_COLLECTION" && it.reason.contains("تحصيل خاطئ")
            }
        )

        val reversedReceiptDoc = ReceiptDocumentBuilder.build(
            payment = reversedReceiptRow,
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س"),
            linkedInstallment = db.scheduledInstallmentDao().getByIdOnce(instBefore.id)
        )
        assertEquals("", reversedReceiptDoc.remainingBalanceFormatted)
        assertEquals(0.0, reversedReceiptDoc.remainingBalanceNumeric, 0.001)

        // Calling revert again with the stale PAID snapshot must be idempotent
        val rev2 = repo.revertPaymentTransaction(partialReceipt, "إعادة محاولة", "ar")
        assertTrue(rev2.alreadyProcessed)
        assertFalse(rev2.deletedUnpaid)
    }

    @Test
    fun `10 physical delete fallback disabled in FinancialsScreen and reversal sheet wired in Tenant and Unit screens`() {
        val deleteCalled = AtomicBoolean(false)
        val paidPay = PaymentEntity(
            id = 404L, receiptNumber = "R-404", tenantId = 20L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "عمر الشهري", propertyNameSnapshot = "برج السلام", unitNumberSnapshot = "305",
            category = PaymentCategory.RENT.name, amount = 2200.0,
            dueDateMillis = d(2026, 6, 1), paidDateMillis = d(2026, 6, 2), status = PaymentStatus.PAID.name
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(PropertyEntity(id = 1L, name = "برج السلام", location = "الرياض")),
            units = listOf(UnitEntity(id = 10L, propertyId = 1L, unitNumber = "305", status = UnitStatus.OCCUPIED.name, rentAmount = 2200.0)),
            tenants = listOf(
                TenantEntity(
                    id = 20L, fullName = "عمر الشهري", primaryPhone = "0550009999",
                    propertyId = 1L, unitId = 10L, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = 2200.0
                )
            ),
            payments = listOf(paidPay),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )

        var tenantRevertedId: Long? = null
        var unitRevertedId: Long? = null
        var activeMode by mutableIntStateOf(0)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                when (activeMode) {
                    0 -> FinancialsScreen(
                        uiState = state,
                        onAddPaymentClick = {},
                        onAddExpenseClick = {},
                        onMarkPaid = {},
                        onDeletePayment = { deleteCalled.set(true) },
                        onMarkExpensePaid = {},
                        onDeleteExpense = {},
                        onExportSingleReceiptPdf = { _, _ -> },
                        onRevertPayment = null
                    )
                    1 -> TenantDetailScreen(
                        tenantId = 20L,
                        uiState = state,
                        onCopyDocumentUri = { _, _, _ -> },
                        onUpdateTenant = {},
                        onEditTenant = {},
                        onRenewContract = { _, _, _ -> },
                        onVacateUnitWithReason = { _, _, _ -> },
                        onDeleteTenant = {},
                        onMarkPaymentPaid = {},
                        onExportSingleReceiptPdf = { _, _ -> },
                        onAddPaymentForTenant = {},
                        onBack = {},
                        onRevertPayment = { pay, _, onDone ->
                            tenantRevertedId = pay.id
                            onDone()
                        }
                    )
                    2 -> UnitDetailScreen(
                        unitId = 10L,
                        uiState = state,
                        onEditUnit = {},
                        onDeleteUnit = {},
                        onAssignTenantToUnit = {},
                        onOpenTenantDetail = {},
                        onAddExpenseForUnit = {},
                        onMarkExpensePaid = {},
                        onDeleteExpense = {},
                        onMarkPaymentPaid = {},
                        onExportSingleReceiptPdf = { _, _ -> },
                        onBack = {},
                        onRevertPayment = { pay, _, onDone ->
                            unitRevertedId = pay.id
                            onDone()
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1. FinancialsScreen with null onRevertPayment must NEVER invoke physical delete fallback
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("payment_revert_button_404"))
        composeTestRule.onNodeWithTag("payment_revert_button_404").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_reversal_preset_0").performClick()
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse("Physical delete fallback must NEVER be invoked", deleteCalled.get())

        // 2. TenantDetailScreen exposes per-receipt reversal button and triggers onRevertPayment
        composeTestRule.runOnUiThread { activeMode = 1 }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_sections_bar"))
        composeTestRule.onNodeWithTag("tenant_section_PAYMENTS").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_payment_revert_404"))
        composeTestRule.onNodeWithTag("tenant_payment_revert_404").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_reversal_preset_0").performClick()
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(404L, tenantRevertedId)

        // 3. UnitDetailScreen exposes per-receipt reversal button and triggers onRevertPayment
        composeTestRule.runOnUiThread { activeMode = 2 }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("unit_payment_revert_404"))
        composeTestRule.onNodeWithTag("unit_payment_revert_404").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_reversal_preset_0").performClick()
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(404L, unitRevertedId)
    }

    @Test
    fun `11 sole full PAID reversal preserves REVERSED receipt and tx, creates one reopened claim, repoints legacyPaymentId, and stays idempotent`() = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج النخيل", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "102", status = UnitStatus.VACANT.name, rentAmount = 6000.0))
        val tenantId = repo.saveTenantWithSchedule(
            tenant = TenantEntity(
                propertyId = propId, unitId = unitId, fullName = "خالد المطيري", primaryPhone = "0557778899",
                leaseStartMillis = RiyadhDate(2026, 1, 1).toStartOfDayMillis(),
                leaseEndMillis = RiyadhDate(2026, 12, 31).toEndOfDayMillis(),
                rentAmount = 6000.0, paymentCycle = PaymentCycle.SEMI_ANNUALLY.name
            ),
            customItems = emptyList(), generateInitialSchedulePayments = true, languageCode = "ar"
        )
        val firstClaim = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.categoryEnum == PaymentCategory.RENT }
        val instId = firstClaim.installmentId!!

        val paidRes = repo.confirmPaymentsUnified(
            sourcePayments = listOf(firstClaim),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = firstClaim.amount,
            paymentMethod = PaymentMethod.MADA,
            userNotes = "سداد أول",
            languageCode = "ar"
        )
        assertEquals(PaymentStatus.PAID, paidRes.paidReceipt.statusEnum)

        val rev1 = repo.revertPaymentTransaction(paidRes.paidReceipt, "إدخال خاطئ", "ar")
        assertTrue(rev1.wasPaid)
        assertFalse(rev1.alreadyProcessed)
        assertNotNull(rev1.reopenedClaimId)

        val tenantPayments = db.paymentDao().getPaymentsForTenantOnce(tenantId)
        val reversedOriginal = tenantPayments.first { it.id == paidRes.paidReceipt.id }
        assertEquals(PaymentStatus.REVERSED, reversedOriginal.statusEnum)
        assertNull(reversedOriginal.paidDateMillis)
        val reopenedList = tenantPayments.filter { it.installmentId == instId && it.isUnpaidOpen }
        assertEquals("Exactly one reopened open claim must exist for the reversed installment", 1, reopenedList.size)
        val reopened = reopenedList.single()
        assertEquals(rev1.reopenedClaimId, reopened.id)
        assertEquals(firstClaim.amount, reopened.amount, 0.01)

        val instAfter = db.scheduledInstallmentDao().getByIdOnce(instId)!!
        assertEquals(0L, instAfter.collectedHalalas)
        assertEquals(reopened.id, instAfter.legacyPaymentId)

        val txs = db.paymentCollectionDao().getAllCollectionsOnce()
        assertEquals(1, txs.size)
        assertEquals(CollectionAllocationStatus.REVERSED.name, txs.single().allocationStatus)

        // Idempotent retry on stale PAID snapshot creates zero duplicate reopened claims
        val rev2 = repo.revertPaymentTransaction(paidRes.paidReceipt, "إعادة محاولة", "ar")
        assertTrue(rev2.alreadyProcessed)
        assertEquals(tenantPayments.size, db.paymentDao().getPaymentsForTenantOnce(tenantId).size)
    }

    @Test
    fun `12 revertPaymentTransaction rejects unpaid PENDING or OVERDUE claims and cancelUnpaidClaim enforces guards`() = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج البدر", location = "جدة"))
        val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "201", status = UnitStatus.VACANT.name, rentAmount = 3000.0))
        val tenantId = repo.saveTenantWithSchedule(
            tenant = TenantEntity(
                propertyId = propId, unitId = unitId, fullName = "سلطان الزهراني", primaryPhone = "0553334455",
                leaseStartMillis = RiyadhDate(2026, 1, 1).toStartOfDayMillis(),
                leaseEndMillis = RiyadhDate(2026, 12, 31).toEndOfDayMillis(),
                rentAmount = 3000.0, paymentCycle = PaymentCycle.SEMI_ANNUALLY.name
            ),
            customItems = emptyList(), generateInitialSchedulePayments = true, languageCode = "ar"
        )
        val claims = db.paymentDao().getPaymentsForTenantOnce(tenantId).filter { it.categoryEnum == PaymentCategory.RENT }
        assertEquals(2, claims.size)
        val firstClaim = claims[0]
        val secondClaim = claims[1]

        // 1. revertPaymentTransaction MUST reject unpaid claims cleanly without deleting
        val rejectUnpaid = repo.revertPaymentTransaction(firstClaim, "محاولة عكس مطالبة غير مدفوعة", "ar")
        assertTrue(rejectUnpaid.rejectedUnpaidReversal)
        assertFalse(rejectUnpaid.deletedUnpaid)
        assertNotNull(db.paymentDao().getPaymentsForTenantOnce(tenantId).find { it.id == firstClaim.id })

        // 2. Partial collection prevents cancelUnpaidClaim
        repo.confirmPaymentsUnified(
            sourcePayments = listOf(firstClaim),
            extraItems = emptyList(),
            isPartial = true,
            paidAmount = 1000.0,
            paymentMethod = PaymentMethod.CASH,
            userNotes = "",
            languageCode = "ar"
        )
        val openPartialRemainder = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == firstClaim.id }
        val rejectPartialCancel = repo.cancelUnpaidClaim(openPartialRemainder, "إلغاء مرفوض", "ar")
        assertTrue(rejectPartialCancel.rejected)
        assertFalse(rejectPartialCancel.cancelled)

        // 3. Legal-linked claim prevents cancelUnpaidClaim
        db.legalActionDao().insertLegalAction(
            LegalActionEntity(
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                title = "إنذار سداد",
                claimedAmount = secondClaim.amount,
                linkedPaymentIdsJoined = secondClaim.id.toString()
            )
        )
        val rejectLegalCancel = repo.cancelUnpaidClaim(secondClaim, "إلغاء مرفوض قانونيا", "ar")
        assertTrue(rejectLegalCancel.rejected)
        assertFalse(rejectLegalCancel.cancelled)

        // 4. Standalone uncollected unpaid claim CAN be cancelled cleanly with audit log & CANCELLED installment
        db.legalActionDao().deleteLegalAction(db.legalActionDao().getAllLegalActionsOnce().single())
        val okCancel = repo.cancelUnpaidClaim(secondClaim, "تعديل جدول الدفعات", "ar")
        assertTrue(okCancel.cancelled)
        assertFalse(okCancel.rejected)
        assertNull(db.paymentDao().getPaymentsForTenantOnce(tenantId).find { it.id == secondClaim.id })
        val inst2 = db.scheduledInstallmentDao().getByIdOnce(secondClaim.installmentId!!)!!
        assertEquals(InstallmentStatus.CANCELLED.name, inst2.status)
        assertNull(inst2.legacyPaymentId)
        assertTrue(
            db.contractScheduleAuditDao().getAllAuditLogsOnce().any {
                it.actionType == "CANCEL_UNPAID_CLAIM" && it.reason.contains("تعديل جدول الدفعات")
            }
        )
    }

    @Test
    fun `13 UI gates accounting reversal to PAID only across all screens and exposes cancel claim on unpaid open claims`() {
        val paidPay = PaymentEntity(
            id = 501L, receiptNumber = "P-501", tenantId = 20L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "فهد", propertyNameSnapshot = "برج", unitNumberSnapshot = "1",
            category = PaymentCategory.RENT.name, amount = 2000.0,
            dueDateMillis = d(2026, 6, 1), paidDateMillis = d(2026, 6, 1), status = PaymentStatus.PAID.name
        )
        val pendingPay = PaymentEntity(
            id = 502L, receiptNumber = "P-502", tenantId = 20L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "فهد", propertyNameSnapshot = "برج", unitNumberSnapshot = "1",
            category = PaymentCategory.RENT.name, amount = 2000.0,
            dueDateMillis = d(2026, 7, 1), status = PaymentStatus.PENDING.name
        )
        val overduePay = PaymentEntity(
            id = 503L, receiptNumber = "P-503", tenantId = 20L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "فهد", propertyNameSnapshot = "برج", unitNumberSnapshot = "1",
            category = PaymentCategory.RENT.name, amount = 1500.0,
            dueDateMillis = d(2026, 5, 1), status = PaymentStatus.OVERDUE.name
        )
        val reversedPay = PaymentEntity(
            id = 504L, receiptNumber = "P-504", tenantId = 20L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "فهد", propertyNameSnapshot = "برج", unitNumberSnapshot = "1",
            category = PaymentCategory.RENT.name, amount = 1000.0,
            dueDateMillis = d(2026, 4, 1), status = PaymentStatus.REVERSED.name
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(PropertyEntity(id = 1L, name = "برج", location = "الرياض")),
            units = listOf(UnitEntity(id = 10L, propertyId = 1L, unitNumber = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2000.0)),
            tenants = listOf(
                TenantEntity(
                    id = 20L, fullName = "فهد", primaryPhone = "0550001111",
                    propertyId = 1L, unitId = 10L, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = 2000.0
                )
            ),
            payments = listOf(paidPay, pendingPay, overduePay, reversedPay),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )

        var screenMode by mutableIntStateOf(0)
        var cancelledClaimId: Long? = null
        var cancelledReason = ""
        var sheetConfirmCalled = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                when (screenMode) {
                    0 -> FinancialsScreen(
                        uiState = state,
                        onAddPaymentClick = {}, onAddExpenseClick = {}, onMarkPaid = {},
                        onMarkExpensePaid = {}, onDeleteExpense = {},
                        onExportSingleReceiptPdf = { _, _ -> },
                        onRevertPayment = { _, _, done -> done() },
                        onCancelUnpaidClaim = { pay, rsn, done ->
                            cancelledClaimId = pay.id
                            cancelledReason = rsn
                            done()
                        }
                    )
                    1 -> TenantDetailScreen(
                        tenantId = 20L, uiState = state,
                        onCopyDocumentUri = { _, _, _ -> }, onUpdateTenant = {}, onEditTenant = {},
                        onRenewContract = { _, _, _ -> }, onVacateUnitWithReason = { _, _, _ -> },
                        onDeleteTenant = {}, onMarkPaymentPaid = {},
                        onExportSingleReceiptPdf = { _, _ -> }, onAddPaymentForTenant = {},
                        onBack = {}, onRevertPayment = { _, _, done -> done() }
                    )
                    2 -> UnitDetailScreen(
                        unitId = 10L, uiState = state,
                        onEditUnit = {}, onDeleteUnit = {}, onAssignTenantToUnit = {},
                        onOpenTenantDetail = {}, onAddExpenseForUnit = {},
                        onMarkExpensePaid = {}, onDeleteExpense = {},
                        onMarkPaymentPaid = {}, onExportSingleReceiptPdf = { _, _ -> },
                        onBack = {}, onRevertPayment = { _, _, done -> done() }
                    )
                    3 -> PaymentReversalSheet(
                        payment = pendingPay,
                        currency = "ر.س",
                        onDismiss = {},
                        onConfirmReversal = { _, _, _ -> sheetConfirmCalled = true }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Financials: PAID has revert (501), non-PAID (502/503/504) do NOT have revert; PENDING/OVERDUE have cancel claim button
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasTestTag("payment_revert_button_501"))
        composeTestRule.onNodeWithTag("payment_revert_button_501").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_revert_button_502")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_revert_button_503")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_revert_button_504")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_cancel_claim_button_501")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_cancel_claim_button_504")).fetchSemanticsNodes().size)

        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasTestTag("payment_cancel_claim_button_502"))
        composeTestRule.onNodeWithTag("payment_cancel_claim_button_502").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_reason_input").performScrollTo().performTextInput("إلغاء قسط")
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(502L, cancelledClaimId)
        assertEquals("إلغاء قسط", cancelledReason)

        // TenantDetail: PAID 501 shows revert, PENDING 502 / OVERDUE 503 / REVERSED 504 do NOT
        composeTestRule.runOnUiThread { screenMode = 1 }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasTestTag("tenant_sections_bar"))
        composeTestRule.onNodeWithTag("tenant_section_PAYMENTS").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasTestTag("tenant_payment_revert_501"))
        composeTestRule.onNodeWithTag("tenant_payment_revert_501").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("tenant_payment_revert_502")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("tenant_payment_revert_503")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("tenant_payment_revert_504")).fetchSemanticsNodes().size)

        // UnitDetail: PAID 501 shows revert, non-PAID do NOT
        composeTestRule.runOnUiThread { screenMode = 2 }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasTestTag("unit_payment_revert_501"))
        composeTestRule.onNodeWithTag("unit_payment_revert_501").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("unit_payment_revert_502")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("unit_payment_revert_503")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("unit_payment_revert_504")).fetchSemanticsNodes().size)

        // PaymentReversalSheet opened directly on non-PAID rejects confirm
        composeTestRule.runOnUiThread { screenMode = 3 }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("محاولة")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertFalse("PaymentReversalSheet must block confirmation on non-PAID claims", sheetConfirmCalled)
        composeTestRule.onNodeWithTag("payment_reversal_validation_error").assertIsDisplayed()
    }

    @Test
    fun `14 ExpectedCollectionsScreen fails closed when onRevertPayment is null`() {
        val paidPay = PaymentEntity(
            id = 601L, receiptNumber = "R-601", tenantNameSnapshot = "سالم",
            category = PaymentCategory.RENT.name, amount = 2500.0,
            dueDateMillis = d(2026, 6, 1), paidDateMillis = d(2026, 6, 1), status = PaymentStatus.PAID.name
        )
        val state = MainUiState(
            isReady = true, isUnlocked = true,
            payments = listOf(paidPay),
            settings = CompanySettings(languageCode = "ar")
        )
        var capturedFailureId: Long? = null
        runBlocking {
            val collector = launch(start = CoroutineStart.UNDISPATCHED) {
                val signal = withTimeout(5_000L) { PaymentReversalFeedbackBus.failures.first() }
                capturedFailureId = signal.paymentId
            }
            composeTestRule.setContent {
                EmeraldEstateTheme {
                    ExpectedCollectionsScreen(
                        uiState = state,
                        onMarkPaid = {},
                        onAddPaymentClick = {},
                        onRevertPayment = null
                    )
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("expected_collections_paid_receipts_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasTestTag("paid_revert_btn_601"))
            composeTestRule.onNodeWithTag("paid_revert_btn_601").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("payment_reversal_preset_0").performClick()
            composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performClick()
            composeTestRule.waitForIdle()
            collector.join()
        }
        assertEquals(601L, capturedFailureId)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_reversal_animation_stage")).fetchSemanticsNodes().size)
        composeTestRule.onNodeWithTag("payment_reversal_validation_error").assertIsDisplayed()
    }

    @Test
    fun `15 HeroDashboardStatsCalculator, DashboardMetrics, ReportsAnalyticsEngine, PDF and Excel unify gross cash inflow cleanly`() = runBlocking {
        val prop = PropertyEntity(id = 1L, name = "برج النيل", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "A1", status = UnitStatus.OCCUPIED.name, rentAmount = 4000.0)
        val tenant = TenantEntity(
            id = 100L, fullName = "ماجد الحربي", primaryPhone = "0551112233",
            propertyId = 1L, unitId = 10L, leaseStartMillis = d(2026, 1, 1), leaseEndMillis = d(2026, 12, 31), rentAmount = 4000.0
        )
        val inst1 = ScheduledInstallmentEntity(
            id = 70L, installmentKey = "I-70", scheduleId = 7L, scheduleKey = "S-7",
            tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "ماجد الحربي", propertyNameSnapshot = "برج النيل", unitNumberSnapshot = "A1",
            periodIndex = 1, category = PaymentCategory.RENT.name, title = "قسط 1",
            dueDateIso = "2026-04-01", dueDateMillis = d(2026, 4, 1),
            periodStartMillis = d(2026, 4, 1), periodEndMillis = d(2026, 4, 30),
            expectedHalalas = 400_000L, collectedHalalas = 400_000L,
            status = InstallmentStatus.PAID.name, approvalState = InstallmentApprovalState.CONFIRMED.name
        )
        val paidRentSplit = PaymentEntity(
            id = 1L, receiptNumber = "R-1", tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "ماجد الحربي", category = PaymentCategory.RENT.name, amount = 5200.0,
            dueDateMillis = d(2026, 4, 1), paidDateMillis = d(2026, 4, 2), status = PaymentStatus.PAID.name
        )
        val paidDeposit = PaymentEntity(
            id = 2L, receiptNumber = "D-2", tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "ماجد الحربي", category = PaymentCategory.SECURITY_DEPOSIT.name, amount = 1000.0,
            dueDateMillis = d(2026, 4, 1), paidDateMillis = d(2026, 4, 2), status = PaymentStatus.PAID.name
        )
        val paidHistorical = PaymentEntity(
            id = 3L, receiptNumber = "H-3", tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "ماجد الحربي", category = PaymentCategory.RENT.name, amount = 700.0,
            dueDateMillis = d(2026, 4, 1), paidDateMillis = d(2026, 4, 3), status = PaymentStatus.PAID.name
        )
        val reversedRent = PaymentEntity(
            id = 4L, receiptNumber = "REV-4", tenantId = 100L, propertyId = 1L, unitId = 10L,
            tenantNameSnapshot = "ماجد الحربي", category = PaymentCategory.RENT.name, amount = 3000.0,
            dueDateMillis = d(2026, 4, 1), paidDateMillis = null, status = PaymentStatus.REVERSED.name
        )
        val txAlloc = PaymentCollectionTransactionEntity(
            id = 10L, transactionKey = "UNIFIED_TX_1_INST_70", installmentId = 70L, installmentKey = "I-70",
            tenantId = 100L, propertyId = 1L, unitId = 10L, receiptNumber = "R-1",
            amountHalalas = 400_000L, collectedAtMillis = d(2026, 4, 2),
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name, legacyPaymentId = 1L
        )
        val txUnallocRev = PaymentCollectionTransactionEntity(
            id = 11L, transactionKey = "UNIFIED_TX_1_UNALLOC", installmentId = null,
            tenantId = 100L, propertyId = 1L, unitId = 10L, receiptNumber = "R-1",
            amountHalalas = 120_000L, collectedAtMillis = d(2026, 4, 2),
            allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name, legacyPaymentId = 1L
        )
        val txUnallocHist = PaymentCollectionTransactionEntity(
            id = 12L, transactionKey = "LEGACY_TX_3", installmentId = null,
            tenantId = 100L, propertyId = 1L, unitId = 10L, receiptNumber = "H-3",
            amountHalalas = 70_000L, collectedAtMillis = d(2026, 4, 3),
            allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name, legacyPaymentId = 3L
        )
        val txReversed = PaymentCollectionTransactionEntity(
            id = 13L, transactionKey = "LEGACY_TX_4", installmentId = null,
            tenantId = 100L, propertyId = 1L, unitId = 10L, receiptNumber = "REV-4",
            amountHalalas = 300_000L, collectedAtMillis = d(2026, 4, 4),
            allocationStatus = CollectionAllocationStatus.REVERSED.name, legacyPaymentId = 4L
        )

        val payments = listOf(paidRentSplit, paidDeposit, paidHistorical, reversedRent)
        val collections = listOf(txAlloc, txUnallocRev, txUnallocHist, txReversed)
        val installments = listOf(inst1)

        // Expected: Operating = 4000; Deposit = 1000; Unallocated = 1200 + 700 = 1900; Gross Cash = 6900; REVERSED 3000 excluded.
        val snap = ReportsAnalyticsEngine.build(
            properties = listOf(prop), units = listOf(unit), tenants = listOf(tenant),
            payments = payments, expenses = emptyList(),
            paymentSchedules = emptyList(), scheduledInstallments = installments,
            paymentCollections = collections, legalActions = emptyList(),
            sequenceResolution = emptyResolution(),
            filter = ReportPeriodFilter(preset = ReportPeriodPreset.ALL_RECORDS)
        )
        assertEquals(4000.0, snap.kpis.collectedTotal, 0.01)
        assertEquals(1000.0, snap.kpis.securityDepositsCollectedTotal, 0.01)
        assertEquals(1900.0, snap.kpis.unallocatedCollectedTotal, 0.01)
        assertEquals(6900.0, snap.kpis.grossCashInflowTotal, 0.01)

        val heroMonth = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.MONTHLY, payments = payments, collections = collections,
            nowMillis = d(2026, 4, 15), installments = installments
        )
        val summary: HeroPortfolioSummary = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = payments, collections = collections,
            nowMillis = d(2026, 4, 15), installments = installments
        )
        assertEquals(6900.0, heroMonth.collectedTotal, 0.01)
        assertEquals(4000.0, heroMonth.operatingRevenueCollected, 0.01)
        assertEquals(1900.0, heroMonth.unallocatedCollected, 0.01)
        assertEquals(6900.0, summary.totalCollected, 0.01)
        assertEquals(4000.0, summary.operatingRevenueCollected, 0.01)

        val settings = CompanySettings(languageCode = "en", currencyCode = "SAR", currencySymbol = "SAR")
        val compExcel = ComprehensiveExcelReportGenerator.generate(
            context = context, settings = settings, snapshot = snap,
            sequenceResolution = emptyResolution(), tenants = listOf(tenant),
            documentLanguage = DocumentLanguage.ENGLISH
        )
        val legacyExcel = ReportExporter.generateExcelWorkbook(
            context = context, settings = settings,
            properties = listOf(prop), units = listOf(unit), tenants = listOf(tenant),
            payments = payments, scheduledInstallments = installments,
            paymentCollections = collections, analyticsSnapshot = snap
        )
        val compPdf = ComprehensivePdfReportGenerator.generate(
            context = context, settings = settings, snapshot = snap,
            sequenceResolution = emptyResolution(), documentLanguage = DocumentLanguage.ENGLISH
        )
        val legacyPdf = ReportExporter.generateFinancialReportPdf(
            context = context, settings = settings,
            properties = listOf(prop), units = listOf(unit), tenants = listOf(tenant),
            payments = payments, scheduledInstallments = installments,
            paymentCollections = collections, analyticsSnapshot = snap
        )
        assertTrue(compPdf.exists() && compPdf.length() > 500L)
        assertTrue(legacyPdf.exists() && legacyPdf.length() > 500L)

        fun readZipXml(xlsx: File): String {
            ZipFile(xlsx).use { zip ->
                val sb = StringBuilder()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.name.endsWith(".xml")) {
                        sb.append(zip.getInputStream(entry).bufferedReader().readText())
                    }
                }
                return sb.toString()
            }
        }
        val compXml = readZipXml(compExcel)
        assertTrue(compXml.contains("Gross Cash Collected"))
        assertTrue(compXml.contains("Total Operating Collected Revenue"))
        assertTrue(compXml.contains("6900"))
        assertTrue(compXml.contains("4000"))

        val legacyXml = readZipXml(legacyExcel)
        assertTrue(legacyXml.contains("Gross Cash Collected"))
        assertTrue(legacyXml.contains("Total Operating Collected"))
        assertTrue(legacyXml.contains("6900"))
        assertTrue(legacyXml.contains("4000"))
    }

    @Test
    fun `16 syncTenantPaymentsAndSchedule after REVERSED preserves REVERSED receipt and regenerates open claims without re-attaching REVERSED`() = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الروضة", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "404", status = UnitStatus.VACANT.name, rentAmount = 3000.0))
        val tenantId = repo.saveTenantWithSchedule(
            tenant = TenantEntity(
                propertyId = propId, unitId = unitId, fullName = "ناصر العجمي", primaryPhone = "0559988776",
                leaseStartMillis = RiyadhDate(2026, 1, 1).toStartOfDayMillis(),
                leaseEndMillis = RiyadhDate(2026, 12, 31).toEndOfDayMillis(),
                rentAmount = 3000.0, paymentCycle = PaymentCycle.SEMI_ANNUALLY.name,
                securityDeposit = 500.0, brokerageFee = 300.0
            ),
            customItems = emptyList(), generateInitialSchedulePayments = true, languageCode = "ar"
        )

        val initial = db.paymentDao().getPaymentsForTenantOnce(tenantId)
        val firstRent = initial.first { it.categoryEnum == PaymentCategory.RENT }
        val brokerage = initial.first { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }
        val deposit = initial.first { it.categoryEnum == PaymentCategory.SECURITY_DEPOSIT }

        val paidRent = repo.confirmPaymentsUnified(listOf(firstRent), emptyList(), false, firstRent.amount, PaymentMethod.CASH, "", "ar").paidReceipt
        val paidBrok = repo.confirmPaymentsUnified(listOf(brokerage), emptyList(), false, brokerage.amount, PaymentMethod.CASH, "", "ar").paidReceipt
        val paidDep = repo.confirmPaymentsUnified(listOf(deposit), emptyList(), false, deposit.amount, PaymentMethod.CASH, "", "ar").paidReceipt

        val revRent = repo.revertPaymentTransaction(paidRent, "عكس إيجار", "ar")
        repo.revertPaymentTransaction(paidBrok, "عكس سعي", "ar")
        repo.revertPaymentTransaction(paidDep, "عكس تأمين", "ar")

        // Delete the reopened rent claim to verify sync regenerates it WITHOUT touching REVERSED receipts
        val rentInstId = firstRent.installmentId!!
        val reopenedRent = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.id == revRent.reopenedClaimId }
        repo.cancelUnpaidClaim(reopenedRent, "تنظيف قبل إعادة مزامنة", "ar")
        // Re-activate the cancelled installment for tenant edit sync test
        val instObj = db.scheduledInstallmentDao().getByIdOnce(rentInstId)!!
        db.scheduledInstallmentDao().updateInstallment(instObj.copy(status = InstallmentStatus.SCHEDULED.name, cancelledAtMillis = null, cancellationReason = ""))

        // Trigger full edit/sync via saveTenantWithSchedule update
        val tenantEntity = db.tenantDao().getTenantById(tenantId)!!
        repo.saveTenantWithSchedule(
            tenant = tenantEntity.copy(notes = "تحديث العقد"),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar"
        )

        val afterSyncPayments = db.paymentDao().getPaymentsForTenantOnce(tenantId)
        // All 3 original REVERSED receipts MUST remain intact as REVERSED audit records
        assertEquals(PaymentStatus.REVERSED, afterSyncPayments.first { it.id == paidRent.id }.statusEnum)
        assertEquals(PaymentStatus.REVERSED, afterSyncPayments.first { it.id == paidBrok.id }.statusEnum)
        assertEquals(PaymentStatus.REVERSED, afterSyncPayments.first { it.id == paidDep.id }.statusEnum)

        // Fresh unpaid obligations must exist for rent, brokerage, and deposit, and legacyPaymentId must never point to REVERSED
        val openRentForInst = afterSyncPayments.filter { it.installmentId == rentInstId && it.isUnpaidOpen }
        assertEquals(1, openRentForInst.size)
        val refreshedInst = db.scheduledInstallmentDao().getByIdOnce(rentInstId)!!
        assertFalse(refreshedInst.legacyPaymentId == paidRent.id)
        assertEquals(openRentForInst.single().id, refreshedInst.legacyPaymentId)
    }
}
