package com.example

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.RiyadhDate
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.screens.ExpectedCollectionsScreen
import com.example.ui.screens.FinancialsScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class FinancialsTodaysDueExpectedRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var viewModel: MainViewModel
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getInstance(context)
        runBlocking {
            withContext(Dispatchers.IO) {
                db.clearAllTables()
            }
        }
        viewModel = MainViewModel(context)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
        if (::db.isInitialized) {
            runBlocking {
                withContext(Dispatchers.IO) {
                    db.clearAllTables()
                }
            }
        }
    }

    private fun installment(
        id: Long,
        key: String,
        scheduleId: Long,
        tenantId: Long,
        propertyId: Long,
        unitId: Long,
        tenantName: String,
        propertyName: String,
        unitNumber: String,
        periodIndex: Int,
        dueDate: RiyadhDate,
        expectedHalalas: Long,
        collectedHalalas: Long = 0L,
        status: InstallmentStatus = InstallmentStatus.DUE,
        category: PaymentCategory = PaymentCategory.RENT,
        legacyPaymentId: Long? = null
    ): ScheduledInstallmentEntity {
        val dueMillis = dueDate.toNoonMillis()
        return ScheduledInstallmentEntity(
            id = id,
            installmentKey = key,
            scheduleId = scheduleId,
            scheduleKey = "SCH-$scheduleId",
            tenantId = tenantId,
            propertyId = propertyId,
            unitId = unitId,
            tenantNameSnapshot = tenantName,
            propertyNameSnapshot = propertyName,
            unitNumberSnapshot = unitNumber,
            periodIndex = periodIndex,
            category = category.name,
            title = "دفعة رقم $periodIndex",
            dueDateIso = dueDate.toIsoDate(),
            dueDateMillis = dueMillis,
            periodStartMillis = dueDate.toStartOfDayMillis(),
            periodEndMillis = dueDate.toEndOfDayMillis(),
            expectedHalalas = expectedHalalas,
            collectedHalalas = collectedHalalas,
            status = status.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name,
            legacyPaymentId = legacyPaymentId
        )
    }

    @Test
    fun `1_uncollected_due_today_shows_correct_totals_counts_and_details_in_financials_and_expected_screen`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 30)

        val prop = PropertyEntity(id = 1L, name = "برج الياسمين", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "203", rentAmount = 3000.0)
        val tenant = TenantEntity(
            id = 100L,
            fullName = "أحمد العتيبي",
            primaryPhone = "0500000001",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = today.toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(90).toEndOfDayMillis(),
            rentAmount = 3000.0
        )
        val schedule = PaymentScheduleEntity(
            id = 50L,
            scheduleKey = "SCH-50",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            cycle = PaymentCycle.MONTHLY.name,
            leaseStartMillis = today.toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(90).toEndOfDayMillis(),
            baseAmountHalalas = 300_000L,
            anchorDayOfMonth = 15,
            totalScheduledHalalas = 900_000L,
            planSequence = 4
        )
        val instDue = installment(
            id = 1L,
            key = "SCH-50-P2",
            scheduleId = 50L,
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantName = "أحمد العتيبي",
            propertyName = "برج الياسمين",
            unitNumber = "203",
            periodIndex = 2,
            dueDate = today,
            expectedHalalas = 300_000L,
            collectedHalalas = 0L,
            status = InstallmentStatus.DUE,
            legacyPaymentId = 501L
        )
        val linkedPayment = PaymentEntity(
            id = 501L,
            receiptNumber = "REC-501",
            tenantId = 100L,
            tenantNameSnapshot = "أحمد العتيبي",
            propertyId = 1L,
            propertyNameSnapshot = "برج الياسمين",
            unitId = 10L,
            unitNumberSnapshot = "203",
            category = PaymentCategory.RENT.name,
            amount = 3000.0,
            dueDateMillis = today.toNoonMillis(),
            status = PaymentStatus.PENDING.name,
            scheduleId = 50L,
            installmentId = 1L,
            installmentCode = "4/2"
        )
        val futureInst = installment(
            id = 2L,
            key = "SCH-50-P3",
            scheduleId = 50L,
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantName = "أحمد العتيبي",
            propertyName = "برج الياسمين",
            unitNumber = "203",
            periodIndex = 3,
            dueDate = today.plusDays(30),
            expectedHalalas = 300_000L,
            status = InstallmentStatus.SCHEDULED
        )
        val instList = listOf(instDue, futureInst)
        val payList = listOf(linkedPayment)
        val seqRes = PaymentSequenceResolver.resolve(
            payments = payList,
            schedules = listOf(schedule),
            installments = instList,
            collections = emptyList(),
            customSchedules = emptyList()
        )
        val summary = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = instList,
            collectionTransactions = emptyList(),
            payments = payList,
            tenants = listOf(tenant),
            properties = listOf(prop),
            units = listOf(unit),
            sequenceResolution = seqRes,
            nowMillis = nowMillis
        )
        assertEquals(300_000L, summary.totalDueHalalas)
        assertEquals(1, summary.duePaymentsCount)
        assertEquals(1, summary.dueTenantsCount)
        assertEquals("SCH-50-P2", summary.items.single().uniqueKey)

        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payList,
            paymentSchedules = listOf(schedule),
            scheduledInstallments = instList,
            paymentSequenceResolution = seqRes,
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onDeletePayment = {},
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

        composeTestRule.onNodeWithTag("todays_due_expected_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("todays_due_total_amount", useUnmergedTree = true)
            .assertTextContains(Formatters.formatAmount(3000.0, "ر.س"), substring = true)
        composeTestRule.onNodeWithTag("todays_due_payments_count", useUnmergedTree = true)
            .assertTextContains("1", substring = true)
        composeTestRule.onNodeWithTag("todays_due_tenants_count", useUnmergedTree = true)
            .assertTextContains("1", substring = true)

        // Open details sheet and verify tenant, property, unit, payment number, due amount, remaining, status
        composeTestRule.onNodeWithTag("todays_due_expected_card").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("todays_due_sheet_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("todays_due_detail_item_SCH-50-P2").assertIsDisplayed()
        composeTestRule.onNodeWithText("أحمد العتيبي", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("برج الياسمين", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("203", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("دفعة رقم 2", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("غير محصل (مستحق اليوم)", substring = true).assertIsDisplayed()
    }

    @Test
    fun `2_partially_collected_due_today_counts_only_remaining_balance_and_prevents_double_counting`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(11, 0)

        val prop = PropertyEntity(id = 1L, name = "مجمع الواحة", location = "جدة")
        val unit = UnitEntity(id = 11L, propertyId = 1L, unitNumber = "101", rentAmount = 4000.0)
        val tenant = TenantEntity(
            id = 101L,
            fullName = "فهد الدوسري",
            primaryPhone = "0500000002",
            unitId = 11L,
            propertyId = 1L,
            leaseStartMillis = today.toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(60).toEndOfDayMillis(),
            rentAmount = 4000.0
        )
        val inst = installment(
            id = 11L,
            key = "SCH-2-P1",
            scheduleId = 2L,
            tenantId = 101L,
            propertyId = 1L,
            unitId = 11L,
            tenantName = "فهد الدوسري",
            propertyName = "مجمع الواحة",
            unitNumber = "101",
            periodIndex = 1,
            dueDate = today,
            expectedHalalas = 400_000L, // 4,000
            collectedHalalas = 150_000L, // 1,500 already collected
            status = InstallmentStatus.PARTIALLY_PAID,
            legacyPaymentId = 601L
        )
        val tx = PaymentCollectionTransactionEntity(
            id = 1L,
            transactionKey = "TX-601",
            installmentId = 11L,
            installmentKey = "SCH-2-P1",
            tenantId = 101L,
            amountHalalas = 150_000L,
            collectedAtMillis = nowMillis,
            receiptNumber = "REC-601",
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
            legacyPaymentId = 601L
        )
        val paidReceipt = PaymentEntity(
            id = 601L,
            receiptNumber = "REC-601",
            tenantId = 101L,
            tenantNameSnapshot = "فهد الدوسري",
            category = PaymentCategory.RENT.name,
            amount = 1500.0,
            dueDateMillis = today.toNoonMillis(),
            paidDateMillis = nowMillis,
            status = PaymentStatus.PAID.name,
            scheduleId = 2L,
            installmentId = 11L
        )
        val debtRemainder = PaymentEntity(
            id = 602L,
            receiptNumber = "DEBT-602",
            tenantId = 101L,
            tenantNameSnapshot = "فهد الدوسري",
            propertyId = 1L,
            propertyNameSnapshot = "مجمع الواحة",
            unitId = 11L,
            unitNumberSnapshot = "101",
            category = PaymentCategory.DEBT.name,
            amount = 2500.0,
            dueDateMillis = today.toNoonMillis(),
            status = PaymentStatus.PENDING.name,
            scheduleId = 2L,
            installmentId = 11L
        )

        val summary = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = listOf(inst),
            collectionTransactions = listOf(tx),
            payments = listOf(paidReceipt, debtRemainder),
            tenants = listOf(tenant),
            properties = listOf(prop),
            units = listOf(unit),
            nowMillis = nowMillis
        )

        assertEquals(250_000L, summary.totalDueHalalas)
        assertEquals(1, summary.duePaymentsCount)
        assertEquals(1, summary.dueTenantsCount)
        val item = summary.items.single()
        assertEquals(400_000L, item.expectedHalalas)
        assertEquals(150_000L, item.collectedHalalas)
        assertEquals(250_000L, item.remainingHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID, item.status)
        assertEquals(602L, item.actionPayment.id)

        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(paidReceipt, debtRemainder),
            scheduledInstallments = listOf(inst),
            paymentCollectionTransactions = listOf(tx),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )
        composeTestRule.setContent {
            EmeraldEstateTheme {
                ExpectedCollectionsScreen(
                    uiState = state,
                    onMarkPaid = {},
                    onAddPaymentClick = {},
                    referenceTimeMillis = nowMillis
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("todays_due_total_amount", useUnmergedTree = true)
            .assertTextContains(Formatters.formatAmount(2500.0, "ر.س"), substring = true)
        composeTestRule.onNodeWithTag("todays_due_expected_card").performClick()
        composeTestRule.waitForIdle()

        val cardNode = composeTestRule.onNodeWithTag("todays_due_detail_item_SCH-2-P1")
        cardNode.assertIsDisplayed()
        composeTestRule.onNode(
            hasTestTag("todays_due_detail_item_SCH-2-P1") and
                hasAnyDescendant(hasText(Formatters.formatAmount(4000.0, "ر.س"), substring = true)) and
                hasAnyDescendant(hasText(Formatters.formatAmount(2500.0, "ر.س"), substring = true)) and
                hasAnyDescendant(hasText("محصل جزئياً", substring = true))
        ).assertIsDisplayed()
    }

    @Test
    fun `3_and_4_excludes_paid_cancelled_overdue_future_and_non_rent_fees_and_keeps_revenue_zero`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(12, 0)

        val prop = PropertyEntity(id = 1L, name = "عمارة الروضة", location = "الدمام")
        val unit = UnitEntity(id = 12L, propertyId = 1L, unitNumber = "301", rentAmount = 2000.0)
        val tenant = TenantEntity(
            id = 102L,
            fullName = "سعيد المالكي",
            primaryPhone = "0500000003",
            unitId = 12L,
            propertyId = 1L,
            leaseStartMillis = today.minusDays(30).toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(60).toEndOfDayMillis(),
            rentAmount = 2000.0
        )

        val installments = listOf(
            // Fully paid today -> excluded
            installment(
                id = 201L, key = "PAID-TODAY", scheduleId = 10L, tenantId = 102L, propertyId = 1L, unitId = 12L,
                tenantName = "سعيد المالكي", propertyName = "عمارة الروضة", unitNumber = "301",
                periodIndex = 1, dueDate = today, expectedHalalas = 200_000L, collectedHalalas = 200_000L,
                status = InstallmentStatus.PAID
            ),
            // Cancelled today -> excluded
            installment(
                id = 202L, key = "CANCELLED-TODAY", scheduleId = 10L, tenantId = 102L, propertyId = 1L, unitId = 12L,
                tenantName = "سعيد المالكي", propertyName = "عمارة الروضة", unitNumber = "301",
                periodIndex = 2, dueDate = today, expectedHalalas = 200_000L, collectedHalalas = 0L,
                status = InstallmentStatus.CANCELLED
            ),
            // Overdue yesterday -> excluded from Today's Due
            installment(
                id = 203L, key = "OVERDUE-YESTERDAY", scheduleId = 10L, tenantId = 102L, propertyId = 1L, unitId = 12L,
                tenantName = "سعيد المالكي", propertyName = "عمارة الروضة", unitNumber = "301",
                periodIndex = 3, dueDate = today.minusDays(1), expectedHalalas = 200_000L, status = InstallmentStatus.OVERDUE
            ),
            // Future tomorrow -> excluded from Today's Due
            installment(
                id = 204L, key = "FUTURE-TOMORROW", scheduleId = 10L, tenantId = 102L, propertyId = 1L, unitId = 12L,
                tenantName = "سعيد المالكي", propertyName = "عمارة الروضة", unitNumber = "301",
                periodIndex = 4, dueDate = today.plusDays(1), expectedHalalas = 200_000L, status = InstallmentStatus.SCHEDULED
            ),
            // Fees due today (Brokerage / Deposit / Cancellation) -> excluded from Rent Today's Due
            installment(
                id = 205L, key = "BROKERAGE-TODAY", scheduleId = 10L, tenantId = 102L, propertyId = 1L, unitId = 12L,
                tenantName = "سعيد المالكي", propertyName = "عمارة الروضة", unitNumber = "301",
                periodIndex = 5, dueDate = today, expectedHalalas = 100_000L, status = InstallmentStatus.DUE,
                category = PaymentCategory.BROKERAGE_FEE
            ),
            installment(
                id = 206L, key = "DEPOSIT-TODAY", scheduleId = 10L, tenantId = 102L, propertyId = 1L, unitId = 12L,
                tenantName = "سعيد المالكي", propertyName = "عمارة الروضة", unitNumber = "301",
                periodIndex = 6, dueDate = today, expectedHalalas = 100_000L, status = InstallmentStatus.DUE,
                category = PaymentCategory.SECURITY_DEPOSIT
            ),
            // Single valid uncollected rent due today -> ONLY this counts
            installment(
                id = 207L, key = "RENT-VALID-TODAY", scheduleId = 10L, tenantId = 102L, propertyId = 1L, unitId = 12L,
                tenantName = "سعيد المالكي", propertyName = "عمارة الروضة", unitNumber = "301",
                periodIndex = 7, dueDate = today, expectedHalalas = 180_000L, status = InstallmentStatus.DUE,
                category = PaymentCategory.RENT
            )
        )
        val unbackedFeesDueToday = listOf(
            PaymentEntity(
                id = 801L, receiptNumber = "BRK-801", tenantId = 102L, tenantNameSnapshot = "سعيد المالكي",
                category = PaymentCategory.BROKERAGE_FEE.name, amount = 500.0, dueDateMillis = nowMillis,
                status = PaymentStatus.PENDING.name
            ),
            PaymentEntity(
                id = 802L, receiptNumber = "DEP-802", tenantId = 102L, tenantNameSnapshot = "سعيد المالكي",
                category = PaymentCategory.SECURITY_DEPOSIT.name, amount = 1000.0, dueDateMillis = nowMillis,
                status = PaymentStatus.PENDING.name
            ),
            PaymentEntity(
                id = 803L, receiptNumber = "CANC-803", tenantId = 102L, tenantNameSnapshot = "سعيد المالكي",
                category = PaymentCategory.CANCELLATION_FEE.name, amount = 400.0, dueDateMillis = nowMillis,
                status = PaymentStatus.PENDING.name
            )
        )

        val summary = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = installments,
            collectionTransactions = emptyList(),
            payments = unbackedFeesDueToday,
            tenants = listOf(tenant),
            properties = listOf(prop),
            units = listOf(unit),
            nowMillis = nowMillis
        )

        assertEquals(180_000L, summary.totalDueHalalas)
        assertEquals(1, summary.duePaymentsCount)
        assertEquals(1, summary.dueTenantsCount)
        assertEquals("RENT-VALID-TODAY", summary.items.single().uniqueKey)

        // Verify scheduled uncollected rent commitment never counts as collected revenue
        val portfolioMetrics = InstallmentStatusAutoUpdater.computePortfolioMetrics(
            installments = installments.map {
                com.example.data.local.ScheduledInstallmentEntity(
                    id = it.id, installmentKey = it.installmentKey, scheduleId = it.scheduleId,
                    scheduleKey = it.scheduleKey, tenantId = it.tenantId, propertyId = it.propertyId,
                    unitId = it.unitId, tenantNameSnapshot = it.tenantNameSnapshot,
                    propertyNameSnapshot = it.propertyNameSnapshot, unitNumberSnapshot = it.unitNumberSnapshot,
                    periodIndex = it.periodIndex, category = it.category, title = it.title,
                    dueDateIso = it.dueDateIso, dueDateMillis = it.dueDateMillis,
                    periodStartMillis = it.periodStartMillis, periodEndMillis = it.periodEndMillis,
                    expectedHalalas = it.expectedHalalas, collectedHalalas = it.collectedHalalas,
                    status = it.status, approvalState = it.approvalState
                )
            }.map { entity ->
                com.example.domain.payments.ScheduledInstallmentRecord(
                    installmentId = entity.id,
                    installmentKey = entity.installmentKey,
                    scheduleId = entity.scheduleId ?: 0L,
                    scheduleKey = entity.scheduleKey,
                    tenantId = entity.tenantId,
                    tenantNameSnapshot = entity.tenantNameSnapshot,
                    periodIndex = entity.periodIndex,
                    title = entity.title,
                    dueDate = today,
                    dueDateMillis = entity.dueDateMillis,
                    expectedHalalas = entity.expectedHalalas,
                    collectedHalalas = entity.collectedHalalas,
                    status = InstallmentStatus.entries.first { it.name == entity.status }
                )
            }.filter { it.installmentKey == "RENT-VALID-TODAY" },
            today = today
        )
        assertEquals(0L, portfolioMetrics.totalCollectedHalalas)
        assertEquals(180_000L, portfolioMetrics.totalDueTodayHalalas)
    }

    @Test
    fun `5_multiple_payments_for_same_tenant_today_counts_all_payments_and_one_tenant`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(14, 0)

        val prop = PropertyEntity(id = 1L, name = "أبراج الفيصل", location = "الخبر")
        val u1 = UnitEntity(id = 21L, propertyId = 1L, unitNumber = "A1", rentAmount = 1500.0)
        val u2 = UnitEntity(id = 22L, propertyId = 1L, unitNumber = "A2", rentAmount = 2200.0)
        val tenantSame = TenantEntity(
            id = 200L,
            fullName = "خالد الغامدي",
            primaryPhone = "0500000010",
            unitId = 21L,
            propertyId = 1L,
            linkedUnitIdsJoined = "21,22",
            leaseStartMillis = today.toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(90).toEndOfDayMillis(),
            rentAmount = 3700.0
        )

        val inst1 = installment(
            id = 301L, key = "T200-U1", scheduleId = 21L, tenantId = 200L, propertyId = 1L, unitId = 21L,
            tenantName = "خالد الغامدي", propertyName = "أبراج الفيصل", unitNumber = "A1",
            periodIndex = 1, dueDate = today, expectedHalalas = 150_000L, status = InstallmentStatus.DUE
        )
        val inst2 = installment(
            id = 302L, key = "T200-U2", scheduleId = 22L, tenantId = 200L, propertyId = 1L, unitId = 22L,
            tenantName = "خالد الغامدي", propertyName = "أبراج الفيصل", unitNumber = "A2",
            periodIndex = 1, dueDate = today, expectedHalalas = 220_000L, status = InstallmentStatus.DUE
        )

        val summary = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = listOf(inst1, inst2),
            collectionTransactions = emptyList(),
            payments = emptyList(),
            tenants = listOf(tenantSame),
            properties = listOf(prop),
            units = listOf(u1, u2),
            nowMillis = nowMillis
        )

        assertEquals(370_000L, summary.totalDueHalalas)
        assertEquals(2, summary.duePaymentsCount)
        assertEquals(1, summary.dueTenantsCount)
    }

    @Test
    fun `6_live_database_update_after_partial_collection_and_after_receipt_reversal`() {
        val today = RiyadhDate.today()
        val nowMillis = today.toAtHourMillis(9, 30)
        val repository = PropertyRepository(context, db, SettingsDataStore(context))

        val seeded = runBlocking {
            withContext(Dispatchers.IO) {
                val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج السلام", location = "الرياض"))
                val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "405", rentAmount = 3000.0))
                val tenantId = db.tenantDao().insertTenant(
                    TenantEntity(
                        fullName = "ماجد السبيعي",
                        primaryPhone = "0501234567",
                        unitId = unitId,
                        propertyId = propId,
                        leaseStartMillis = today.toStartOfDayMillis(),
                        leaseEndMillis = today.plusDays(60).toEndOfDayMillis(),
                        rentAmount = 3000.0
                    )
                )
                val schId = db.paymentScheduleDao().insertSchedule(
                    PaymentScheduleEntity(
                        scheduleKey = "SCH-LIVE-1",
                        tenantId = tenantId,
                        propertyId = propId,
                        unitId = unitId,
                        cycle = PaymentCycle.MONTHLY.name,
                        leaseStartMillis = today.toStartOfDayMillis(),
                        leaseEndMillis = today.plusDays(60).toEndOfDayMillis(),
                        baseAmountHalalas = 300_000L,
                        anchorDayOfMonth = today.dayOfMonth,
                        totalScheduledHalalas = 300_000L,
                        planSequence = 1
                    )
                )
                val instEntity = installment(
                    id = 0L,
                    key = "SCH-LIVE-1-P1",
                    scheduleId = schId,
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    tenantName = "ماجد السبيعي",
                    propertyName = "برج السلام",
                    unitNumber = "405",
                    periodIndex = 1,
                    dueDate = today,
                    expectedHalalas = 300_000L,
                    status = InstallmentStatus.DUE
                )
                val instId = db.scheduledInstallmentDao().insertInstallment(instEntity)
                val payId = db.paymentDao().insertPayment(
                    PaymentEntity(
                        receiptNumber = "RNT-LIVE-1",
                        tenantId = tenantId,
                        tenantNameSnapshot = "ماجد السبيعي",
                        propertyId = propId,
                        propertyNameSnapshot = "برج السلام",
                        unitId = unitId,
                        unitNumberSnapshot = "405",
                        category = PaymentCategory.RENT.name,
                        amount = 3000.0,
                        dueDateMillis = today.toNoonMillis(),
                        status = PaymentStatus.PENDING.name,
                        scheduleId = schId,
                        installmentId = instId,
                        installmentCode = "1/1"
                    )
                )
                db.scheduledInstallmentDao().updateInstallment(
                    instEntity.copy(id = instId, legacyPaymentId = payId)
                )
                db.paymentDao().getAllPaymentsOnce().first { it.id == payId }
            }
        }

        // Wait for ViewModel initial load
        composeTestRule.setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            EmeraldEstateTheme {
                ExpectedCollectionsScreen(
                    uiState = uiState,
                    onMarkPaid = {},
                    onAddPaymentClick = {},
                    referenceTimeMillis = nowMillis
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            viewModel.uiState.value.scheduledInstallments.isNotEmpty()
        }
        composeTestRule.waitForIdle()

        // Initially 3,000 SAR due today
        composeTestRule.onNodeWithTag("todays_due_total_amount", useUnmergedTree = true)
            .assertTextContains(Formatters.formatAmount(3000.0, viewModel.uiState.value.settings.currencySymbol), substring = true)

        // Perform partial collection of 1,000 SAR -> Remaining must update live to 2,000 SAR!
        val partialResult = runBlocking {
            withContext(Dispatchers.IO) {
                repository.confirmPaymentsUnified(
                    sourcePayments = listOf(seeded),
                    extraItems = emptyList(),
                    isPartial = true,
                    paidAmount = 1000.0,
                    paymentMethod = PaymentMethod.BANK_TRANSFER,
                    userNotes = "تحصيل جزئي",
                    languageCode = "ar"
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val s = viewModel.uiState.value
            val summary = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
                scheduledInstallments = s.scheduledInstallments,
                collectionTransactions = s.paymentCollectionTransactions,
                payments = s.payments,
                tenants = s.tenants,
                properties = s.properties,
                units = s.units,
                nowMillis = nowMillis
            )
            summary.totalDueHalalas == 200_000L
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("todays_due_total_amount", useUnmergedTree = true)
            .assertTextContains(Formatters.formatAmount(2000.0, viewModel.uiState.value.settings.currencySymbol), substring = true)

        // Reverse the partial collection receipt -> Remaining must restore live to 3,000 SAR!
        var reversalDone = false
        viewModel.revertPayment(partialResult.paidReceipt, "إدخال خاطئ") {
            reversalDone = true
        }
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            if (!reversalDone) return@waitUntil false
            val s = viewModel.uiState.value
            val summary = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
                scheduledInstallments = s.scheduledInstallments,
                collectionTransactions = s.paymentCollectionTransactions,
                payments = s.payments,
                tenants = s.tenants,
                properties = s.properties,
                units = s.units,
                nowMillis = nowMillis
            )
            summary.totalDueHalalas == 300_000L
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("todays_due_total_amount", useUnmergedTree = true)
            .assertTextContains(Formatters.formatAmount(3000.0, viewModel.uiState.value.settings.currencySymbol), substring = true)
    }

    @Test
    fun `7_day_rollover_and_device_timezone_boundaries_update_todays_due_automatically`() {
        val day1 = RiyadhDate(2026, 7, 1)
        val day2 = RiyadhDate(2026, 7, 2)
        val day1Time = day1.toAtHourMillis(23, 50)
        val day2Time = day2.toAtHourMillis(0, 10)

        val prop = PropertyEntity(id = 1L, name = "مجمع الشرق", location = "الرياض")
        val u1 = UnitEntity(id = 1L, propertyId = 1L, unitNumber = "1", rentAmount = 1200.0)
        val t1 = TenantEntity(
            id = 1L, fullName = "يوسف الشهري", primaryPhone = "0500000021",
            unitId = 1L, propertyId = 1L,
            leaseStartMillis = day1.toStartOfDayMillis(),
            leaseEndMillis = day2.plusDays(30).toEndOfDayMillis(),
            rentAmount = 1200.0
        )
        val t2 = TenantEntity(
            id = 2L, fullName = "سلطان الحربي", primaryPhone = "0500000022",
            unitId = 1L, propertyId = 1L,
            leaseStartMillis = day2.toStartOfDayMillis(),
            leaseEndMillis = day2.plusDays(30).toEndOfDayMillis(),
            rentAmount = 2500.0
        )

        val instDay1 = installment(
            id = 1L, key = "D1", scheduleId = 1L, tenantId = 1L, propertyId = 1L, unitId = 1L,
            tenantName = "يوسف الشهري", propertyName = "مجمع الشرق", unitNumber = "1",
            periodIndex = 1, dueDate = day1, expectedHalalas = 120_000L, status = InstallmentStatus.DUE
        )
        val instDay2 = installment(
            id = 2L, key = "D2", scheduleId = 2L, tenantId = 2L, propertyId = 1L, unitId = 1L,
            tenantName = "سلطان الحربي", propertyName = "مجمع الشرق", unitNumber = "1",
            periodIndex = 1, dueDate = day2, expectedHalalas = 250_000L, status = InstallmentStatus.SCHEDULED
        )

        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(u1),
            tenants = listOf(t1, t2),
            scheduledInstallments = listOf(instDay1, instDay2),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )

        var currentMillisState by mutableLongStateOf(day1Time)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ExpectedCollectionsScreen(
                    uiState = state,
                    onMarkPaid = {},
                    onAddPaymentClick = {},
                    referenceTimeMillis = currentMillisState
                )
            }
        }
        composeTestRule.waitForIdle()

        // On Day 1 (23:50 local): only Day 1's 1,200 SAR is due today
        composeTestRule.onNodeWithTag("todays_due_total_amount", useUnmergedTree = true)
            .assertTextContains(Formatters.formatAmount(1200.0, "ر.س"), substring = true)

        // Simulate automatic transition past midnight into Day 2 without notifications
        currentMillisState = day2Time
        composeTestRule.waitForIdle()

        // Day 1 became OVERDUE (excluded), Day 2 became DUE (2,500 SAR)
        composeTestRule.onNodeWithTag("todays_due_total_amount", useUnmergedTree = true)
            .assertTextContains(Formatters.formatAmount(2500.0, "ر.س"), substring = true)

        // Device local timezone boundary check (same instant evaluated in UTC-7 LA vs UTC+3 Riyadh)
        val boundaryInstantUtc = RiyadhDate(2026, 7, 2).toAtHourMillis(1, 0) // 2026-07-02 01:00 Riyadh == 2026-07-01 15:00 LA
        val unbackedPayment = PaymentEntity(
            id = 900L,
            receiptNumber = "REC-TZ",
            tenantId = 2L,
            tenantNameSnapshot = "سلطان الحربي",
            category = PaymentCategory.RENT.name,
            amount = 900.0,
            dueDateMillis = boundaryInstantUtc,
            status = PaymentStatus.PENDING.name
        )
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        val laCheckInstant = RiyadhDate(2026, 7, 1).toAtHourMillis(20, 0)
        val laSummary = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = emptyList(),
            collectionTransactions = emptyList(),
            payments = listOf(unbackedPayment),
            tenants = listOf(t2),
            properties = listOf(prop),
            units = listOf(u1),
            nowMillis = laCheckInstant
        )
        assertEquals(RiyadhDate(2026, 7, 1), laSummary.localDate)
        assertEquals(90_000L, laSummary.totalDueHalalas)

        val nextDayInLa = RiyadhDate(2026, 7, 2).toAtHourMillis(8, 0)
        val laNextSummary = InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = emptyList(),
            collectionTransactions = emptyList(),
            payments = listOf(unbackedPayment),
            tenants = listOf(t2),
            properties = listOf(prop),
            units = listOf(u1),
            nowMillis = nextDayInLa
        )
        assertEquals(RiyadhDate(2026, 7, 2), laNextSummary.localDate)
        assertEquals(0L, laNextSummary.totalDueHalalas)
    }
}
