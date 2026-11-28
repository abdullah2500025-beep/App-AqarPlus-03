package com.example

import android.app.Application
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.RiyadhDate
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportPeriodPreset
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.components.DashboardAlertsDrawerSheet
import com.example.ui.screens.ExpectedCollectionsScreen
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.PaymentReversalSheet
import com.example.ui.theme.EmeraldEstateTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class PaymentsReversalDrawerAndCollectionsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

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
        db.close()
    }

    @Test
    fun `navigation drawer sheet width is narrowed below 270dp`() {
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(languageCode = "ar")
        )
        composeTestRule.setContent {
            EmeraldEstateTheme {
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Open)
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        DashboardAlertsDrawerSheet(
                            uiState = state,
                            onCloseDrawer = {},
                            onMarkPaymentPaid = {},
                            onOpenFinancials = {},
                            onAssignTenantToUnit = {},
                            onOpenProperties = {},
                            onOpenMarketing = {},
                            isOpen = true
                        )
                    }
                ) {}
            }
        }
        composeTestRule.waitForIdle()
        val bounds = composeTestRule.onNodeWithTag("dashboard_drawer_sheet").fetchSemanticsNode().boundsInRoot
        val widthDp = bounds.width / context.resources.displayMetrics.density
        assertTrue("Expected narrowed drawer width <= 270dp, was ${widthDp}dp", widthDp in 180f..270f)
    }

    @Test
    fun `payment reversal sheet requires reason and animates circle X stage on confirm`() {
        val payment = PaymentEntity(
            id = 55L,
            receiptNumber = "RNT-550",
            tenantNameSnapshot = "فهد العتيبي",
            propertyNameSnapshot = "برج العليا",
            unitNumberSnapshot = "304",
            category = PaymentCategory.RENT.name,
            amount = 3500.0,
            dueDateMillis = System.currentTimeMillis(),
            paidDateMillis = System.currentTimeMillis(),
            status = PaymentStatus.PAID.name
        )

        var capturedReason = ""
        composeTestRule.setContent {
            EmeraldEstateTheme {
                PaymentReversalSheet(
                    payment = payment,
                    currency = "ر.س",
                    onDismiss = {},
                    onConfirmReversal = { _, reason, onComplete ->
                        capturedReason = reason
                        onComplete()
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Clicking confirm without reason displays validation error
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_reversal_validation_error").assertIsDisplayed()
        assertEquals("", capturedReason)

        // Enter reason and confirm -> transitions to animated Circle-X stage
        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("تم التحويل بالخطأ")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("تم التحويل بالخطأ", capturedReason)
        composeTestRule.onNodeWithTag("payment_reversal_animation_stage").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payment_reversal_done_button").assertIsDisplayed()
    }

    @Test
    fun `repository revertPaymentTransaction rolls back paid receipt, V14 ledger, installment status, and audit log`() = runBlocking {
        val propId = repository.savePropertyWithUnits(
            property = PropertyEntity(
                name = "برج المروج",
                location = "الرياض",
                propertyType = PropertyType.APARTMENT_BUILDING.name,
                expectedUnitsCount = 1
            ),
            autoGenerateUnits = false
        ).propertyId
        val unitId = repository.saveUnit(
            UnitEntity(propertyId = propId, unitNumber = "101", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 24000.0)
        )
        val start = RiyadhDate(2026, 1, 1).toStartOfDayMillis()
        val end = RiyadhDate(2026, 12, 31).toEndOfDayMillis()
        val tenantId = repository.saveTenantWithSchedule(
            tenant = TenantEntity(
                fullName = "عبدالله الحربي",
                primaryPhone = "0550001122",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = start,
                leaseEndMillis = end,
                rentAmount = 24000.0,
                paymentCycle = PaymentCycle.SEMI_ANNUALLY.name,
                isActive = true
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            firstDueDateMillis = start
        )
        assertTrue(tenantId > 0L)

        val firstPayment = db.paymentDao().getAllPaymentsOnce().first { it.tenantId == tenantId }
        val confirmResult = repository.confirmPaymentsUnified(
            sourcePayments = listOf(firstPayment),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = firstPayment.amount,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            userNotes = "دفعة أولى",
            languageCode = "ar"
        )
        assertEquals(PaymentStatus.PAID.name, confirmResult.paidReceipt.status)
        assertTrue(db.paymentCollectionDao().getAllCollectionsOnce().isNotEmpty())
        val paidMetrics = repository.computePortfolioMetricsSnapshot(RiyadhDate(2026, 1, 1))
        assertTrue(paidMetrics.totalCollectedHalalas > 0L)

        // Execute accounting reversal with reason
        val reversal = repository.revertPaymentTransaction(
            payment = confirmResult.paidReceipt,
            reason = "استرداد بنكي للعميل",
            languageCode = "ar"
        )

        assertTrue(reversal.wasPaid)
        assertFalse(reversal.deletedUnpaid)
        assertTrue(reversal.reversedTransactionsCount >= 1)

        val refreshedPayment = db.paymentDao().getAllPaymentsOnce().first { it.id == confirmResult.paidReceipt.id }
        assertFalse(refreshedPayment.statusEnum == PaymentStatus.PAID)
        assertNull(refreshedPayment.paidDateMillis)
        assertTrue(refreshedPayment.notes.contains("استرداد بنكي للعميل"))

        // V14 collection transactions removed and installment reverted to 0 collected
        assertTrue(db.paymentCollectionDao().getAllCollectionsOnce().isEmpty())
        val instAfter = confirmResult.paidReceipt.installmentId?.let { db.scheduledInstallmentDao().getByIdOnce(it) }
        if (instAfter != null) {
            assertEquals(0L, instAfter.collectedHalalas)
            assertFalse(instAfter.status == InstallmentStatus.PAID.name)
        }
        val afterMetrics = repository.computePortfolioMetricsSnapshot(RiyadhDate(2026, 1, 1))
        assertEquals(0L, afterMetrics.totalCollectedHalalas)
        assertTrue(db.contractScheduleAuditDao().getAllAuditLogsOnce().any { it.actionType == "REVERSE_PAYMENT_COLLECTION" })
    }

    @Test
    fun `expected collections paid receipts toggle supports sorting, filtering, receipt preview, and revert sheet`() {
        val now = System.currentTimeMillis()
        val p1 = PaymentEntity(
            id = 11L,
            receiptNumber = "RNT-011",
            tenantNameSnapshot = "سعيد القحطاني",
            propertyNameSnapshot = "فيلا النرجس",
            unitNumberSnapshot = "1",
            category = PaymentCategory.RENT.name,
            amount = 1500.0,
            dueDateMillis = now - 86_400_000L,
            paidDateMillis = now - 3_600_000L,
            status = PaymentStatus.PAID.name,
            paymentMethod = PaymentMethod.CASH.name
        )
        val p2 = PaymentEntity(
            id = 12L,
            receiptNumber = "FEE-012",
            tenantNameSnapshot = "ناصر الدوسري",
            propertyNameSnapshot = "برج الياسمين",
            unitNumberSnapshot = "202",
            category = PaymentCategory.BROKERAGE_FEE.name,
            amount = 4200.0,
            dueDateMillis = now - 172_800_000L,
            paidDateMillis = now - 7_200_000L,
            status = PaymentStatus.PAID.name,
            paymentMethod = PaymentMethod.BANK_TRANSFER.name
        )
        val pending = PaymentEntity(
            id = 13L,
            receiptNumber = "RNT-013",
            tenantNameSnapshot = "ماجد السالم",
            category = PaymentCategory.RENT.name,
            amount = 2000.0,
            dueDateMillis = now + 86_400_000L,
            status = PaymentStatus.PENDING.name
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            payments = listOf(p1, p2, pending),
            metrics = DashboardMetrics(expectedTotalCollections = 2000.0, totalCollected = 5700.0),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ExpectedCollectionsScreen(
                    uiState = state,
                    onMarkPaid = {},
                    onAddPaymentClick = {},
                    onRevertPayment = { _, _, done -> done() }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Tap Paid Receipts button at the top
        composeTestRule.onNodeWithTag("expected_collections_paid_receipts_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("paid_receipts_controls").assertIsDisplayed()
        composeTestRule.onNodeWithTag("paid_receipt_card_11").assertIsDisplayed()

        // Filter by BANK_TRANSFER -> only p2 (12) matches; p1 (CASH) hidden
        composeTestRule.onNodeWithTag("paid_filter_method_BANK_TRANSFER").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("paid_receipt_card_11")).fetchSemanticsNodes().size)
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("paid_receipt_card_12"))
        composeTestRule.onNodeWithTag("paid_receipt_card_12").assertIsDisplayed()

        // Open Receipt preview via 'السند' button
        composeTestRule.onNodeWithTag("paid_receipt_btn_12").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("receipt_preview_share_pdf_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `expected collections revert button triggers reversal sheet and callback`() {
        val now = System.currentTimeMillis()
        val p1 = PaymentEntity(
            id = 21L,
            receiptNumber = "RNT-021",
            tenantNameSnapshot = "علي الغامدي",
            category = PaymentCategory.RENT.name,
            amount = 3000.0,
            dueDateMillis = now,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name,
            paymentMethod = PaymentMethod.CASH.name
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            payments = listOf(p1),
            settings = CompanySettings(languageCode = "ar")
        )
        var revertedReason = ""
        composeTestRule.setContent {
            EmeraldEstateTheme {
                ExpectedCollectionsScreen(
                    uiState = state,
                    onMarkPaid = {},
                    onAddPaymentClick = {},
                    onRevertPayment = { _, reason, done ->
                        revertedReason = reason
                        done()
                    }
                )
            }
        }
        composeTestRule.onNodeWithTag("expected_collections_paid_receipts_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("paid_revert_btn_21"))
        composeTestRule.onNodeWithTag("paid_revert_btn_21").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("إلغاء تجربة")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("إلغاء تجربة", revertedReason)
        composeTestRule.onNodeWithTag("payment_reversal_animation_stage").assertIsDisplayed()
    }

    @Test
    fun `financials card uses undo revert button instead of report export card`() {
        val now = System.currentTimeMillis()
        val p1 = PaymentEntity(
            id = 99L,
            receiptNumber = "RNT-099",
            tenantNameSnapshot = "ياسر",
            category = PaymentCategory.RENT.name,
            amount = 1800.0,
            dueDateMillis = now,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            payments = listOf(p1),
            settings = CompanySettings(languageCode = "ar")
        )
        var revertedReason = ""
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
                    onRevertPayment = { _, reason, done ->
                        revertedReason = reason
                        done()
                    }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("payment_revert_button_99"))
        composeTestRule.onNodeWithTag("payment_revert_button_99").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("تصحيح حسابي")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("تصحيح حسابي", revertedReason)
        composeTestRule.onNodeWithTag("payment_reversal_animation_stage").assertIsDisplayed()
    }

    @Test
    fun `RiyadhDate and ReportPeriodFilter unify on device default timezone across shifts`() {
        val original = TimeZone.getDefault()
        try {
            listOf("America/New_York", "Asia/Riyadh", "UTC").forEach { tzId ->
                TimeZone.setDefault(TimeZone.getTimeZone(tzId))
                val date = RiyadhDate(2026, 5, 1)
                val startMillis = date.toStartOfDayMillis()
                val cal = Calendar.getInstance().apply { timeInMillis = startMillis }

                assertEquals(2026, cal.get(Calendar.YEAR))
                assertEquals(Calendar.MAY, cal.get(Calendar.MONTH))
                assertEquals(1, cal.get(Calendar.DAY_OF_MONTH))
                assertEquals(0, cal.get(Calendar.HOUR_OF_DAY))
                assertEquals(date, RiyadhDate.fromEpochMillis(startMillis))

                val monthFilter = ReportPeriodFilter(
                    preset = ReportPeriodPreset.SPECIFIC_MONTH,
                    year = 2026,
                    monthOneBased = 5
                )
                assertTrue(
                    "Expected start-of-month in $tzId to match SPECIFIC_MONTH filter",
                    monthFilter.contains(startMillis)
                )
                val prevDayEnd = RiyadhDate(2026, 4, 30).toEndOfDayMillis()
                assertFalse(
                    "Expected previous day end in $tzId to stay outside May filter",
                    monthFilter.contains(prevDayEnd)
                )
            }
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
