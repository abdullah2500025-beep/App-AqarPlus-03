package com.example

import android.app.Application
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.ExtraPaymentLineItem
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.components.DashboardAlertsDrawerSheet
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.PaymentConfirmationSheet
import com.example.ui.theme.EmeraldEstateTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class PaymentConfirmationAndDrawerTest {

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
    fun `drawer top menu button closes open drawer`() {
        var isClosedObserved = false
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(languageCode = "ar")
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Open)
                val scope = rememberCoroutineScope()
                isClosedObserved = drawerState.isClosed

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        DashboardAlertsDrawerSheet(
                            uiState = state,
                            onCloseDrawer = { scope.launch { drawerState.close() } },
                            onMarkPaymentPaid = {},
                            onOpenFinancials = {},
                            onAssignTenantToUnit = {},
                            onOpenProperties = {},
                            onOpenMarketing = {},
                            isOpen = drawerState.isOpen
                        )
                    }
                ) {}
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_close_menu_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("drawer_close_menu_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(isClosedObserved)
        composeTestRule.onNodeWithTag("drawer_marketing_button").assertIsNotDisplayed()
    }

    @Test
    fun `modal drawer stays closed and offscreen from frame 1 in RTL`() {
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(languageCode = "ar")
        )
        var currentValueObserved: DrawerValue? = null
        var targetValueObserved: DrawerValue? = null
        var isOpenObserved = false

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            EmeraldEstateTheme(languageCode = "ar") {
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val scope = rememberCoroutineScope()

                currentValueObserved = drawerState.currentValue
                targetValueObserved = drawerState.targetValue
                isOpenObserved = drawerState.isOpen

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = true,
                    drawerContent = {
                        DashboardAlertsDrawerSheet(
                            uiState = state,
                            onCloseDrawer = { scope.launch { drawerState.close() } },
                            onMarkPaymentPaid = {},
                            onOpenFinancials = {},
                            onAssignTenantToUnit = {},
                            onOpenProperties = {},
                            onOpenMarketing = {},
                            isOpen = drawerState.isOpen
                        )
                    }
                ) {
                    androidx.compose.material3.Text("Main Content")
                }
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        val frame1Bounds = composeTestRule.onNodeWithTag("dashboard_drawer_sheet", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        val settledBounds = composeTestRule.onNodeWithTag("dashboard_drawer_sheet", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

        assertEquals(DrawerValue.Closed, currentValueObserved)
        assertEquals(DrawerValue.Closed, targetValueObserved)
        assertTrue(!isOpenObserved)
        assertTrue("Expected drawer offscreen right on frame 1, was $frame1Bounds", frame1Bounds.left >= 412f)
        assertTrue("Expected drawer offscreen right when settled, was $settledBounds", settledBounds.left >= 412f)
        composeTestRule.onNodeWithTag("dashboard_drawer_sheet", useUnmergedTree = true).assertIsNotDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithTag("drawer_marketing_button", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `repository confirmPaymentsUnified unifies batch with extras and creates debt on partial`() = runBlocking {
        val now = System.currentTimeMillis()
        val p1 = PaymentEntity(
            receiptNumber = "RNT-101",
            tenantNameSnapshot = "أحمد السالم",
            propertyNameSnapshot = "برج النخيل",
            unitNumberSnapshot = "101",
            category = PaymentCategory.RENT.name,
            amount = 2000.0,
            dueDateMillis = now + 86_400_000L,
            status = PaymentStatus.PENDING.name
        )
        val p2 = PaymentEntity(
            receiptNumber = "FEE-102",
            tenantNameSnapshot = "أحمد السالم",
            propertyNameSnapshot = "برج النخيل",
            unitNumberSnapshot = "101",
            category = PaymentCategory.OTHER_FEE.name,
            amount = 300.0,
            dueDateMillis = now + 86_400_000L,
            status = PaymentStatus.PENDING.name
        )
        val id1 = repository.savePayment(p1)
        val id2 = repository.savePayment(p2)
        val savedList = db.paymentDao().getAllPaymentsOnce().filter { it.id == id1 || it.id == id2 }

        val result = repository.confirmPaymentsUnified(
            sourcePayments = savedList,
            extraItems = listOf(ExtraPaymentLineItem(title = "صيانة", amount = 200.0)),
            isPartial = true,
            paidAmount = 1500.0,
            paymentMethod = PaymentMethod.EJAR_PLATFORM,
            userNotes = "تحصيل عبر منصة إيجار مع صيانة",
            languageCode = "ar"
        )

        // Grand total = 2000 + 300 + 200 = 2500; paid = 1500; debt = 1000
        assertEquals(1500.0, result.paidReceipt.amount, 0.01)
        assertEquals(PaymentStatus.PAID.name, result.paidReceipt.status)
        assertEquals(PaymentMethod.EJAR_PLATFORM.name, result.paidReceipt.paymentMethod)
        assertTrue(result.paidReceipt.notes.contains("صيانة"))

        val createdDebt = result.createdDebt
        assertNotNull(createdDebt)
        assertEquals(PaymentCategory.DEBT.name, createdDebt!!.category)
        assertEquals(1000.0, createdDebt.amount, 0.01)
        assertEquals(PaymentStatus.PENDING.name, createdDebt.status)

        val allPayments = db.paymentDao().getAllPaymentsOnce()
        // Unified receipt + created debt = 2 rows total (no duplicate pending base rows left!)
        assertEquals(2, allPayments.size)
        assertEquals(1500.0, allPayments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }, 0.01)
        assertEquals(1000.0, allPayments.filter { it.statusEnum != PaymentStatus.PAID }.sumOf { it.amount }, 0.01)

        // Settling the remaining debt in full
        val debtSettle = repository.confirmPaymentsUnified(
            sourcePayments = listOf(createdDebt),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = 1000.0,
            paymentMethod = PaymentMethod.CASH,
            userNotes = "سداد كامل المديونية",
            languageCode = "ar"
        )
        assertNull(debtSettle.createdDebt)
        assertEquals(PaymentStatus.PAID.name, debtSettle.paidReceipt.status)
        assertEquals(PaymentMethod.CASH.name, debtSettle.paidReceipt.paymentMethod)
        assertEquals(2500.0, db.paymentDao().getAllPaymentsOnce().filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }, 0.01)
    }

    @Test
    fun `payment confirmation sheet supports adding extra items, partial calculation, method selection, and notes`() {
        val now = System.currentTimeMillis()
        val p1 = PaymentEntity(
            id = 10L,
            receiptNumber = "RNT-500",
            tenantNameSnapshot = "خالد الحربي",
            propertyNameSnapshot = "عمارة الياسمين",
            unitNumberSnapshot = "202",
            category = PaymentCategory.RENT.name,
            amount = 2000.0,
            dueDateMillis = now,
            status = PaymentStatus.PENDING.name
        )

        var capturedExtras: List<ExtraPaymentLineItem> = emptyList()
        var capturedPartial = false
        var capturedPaid = 0.0
        var capturedMethod: PaymentMethod? = null
        var capturedNotes = ""

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PaymentConfirmationSheet(
                    payments = listOf(p1),
                    currency = "ر.س",
                    onDismiss = {},
                    onConfirm = { _, extras, isPartial, paidAmount, method, notes, _ ->
                        capturedExtras = extras
                        capturedPartial = isPartial
                        capturedPaid = paidAmount
                        capturedMethod = method
                        capturedNotes = notes
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Click '+' icon next to amount to add an extra item (+500)
        composeTestRule.onNodeWithTag("payment_confirm_add_item_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_confirm_extra_title_input").performTextInput("مياه")
        composeTestRule.onNodeWithTag("payment_confirm_extra_amount_input").performTextInput("500")
        composeTestRule.onNodeWithTag("payment_confirm_extra_save_button").performClick()
        composeTestRule.waitForIdle()

        // Total becomes 2500
        composeTestRule.onNodeWithText("+ مياه").assertIsDisplayed()

        // Choose Partial mode and pay 1800 -> remaining debt = 700
        composeTestRule.onNodeWithTag("payment_confirm_mode_partial").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_confirm_partial_input").performTextInput("1800")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_confirm_remaining_debt_card").assertIsDisplayed()

        // Select Ejar Platform method & add notes & submit
        composeTestRule.onNodeWithTag("payment_method_ejar").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_confirm_notes_input").performScrollTo().performTextInput("دفعة أولى")
        composeTestRule.onNodeWithTag("payment_confirm_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, capturedExtras.size)
        assertEquals("مياه", capturedExtras.first().title)
        assertEquals(500.0, capturedExtras.first().amount, 0.01)
        assertTrue(capturedPartial)
        assertEquals(1800.0, capturedPaid, 0.01)
        assertEquals(PaymentMethod.EJAR_PLATFORM, capturedMethod)
        assertEquals("دفعة أولى", capturedNotes)
    }

    @Test
    fun `financials screen supports long-press batch selection and debts tab`() {
        val now = System.currentTimeMillis()
        val p1 = PaymentEntity(
            id = 1L,
            receiptNumber = "RNT-1",
            tenantNameSnapshot = "فهد",
            category = PaymentCategory.RENT.name,
            amount = 1000.0,
            dueDateMillis = now,
            status = PaymentStatus.PENDING.name
        )
        val p2 = PaymentEntity(
            id = 2L,
            receiptNumber = "FEE-2",
            tenantNameSnapshot = "فهد",
            category = PaymentCategory.OTHER_FEE.name,
            amount = 250.0,
            dueDateMillis = now,
            status = PaymentStatus.OVERDUE.name
        )
        val debt = PaymentEntity(
            id = 3L,
            receiptNumber = "DEBT-3",
            tenantNameSnapshot = "ناصر",
            category = PaymentCategory.DEBT.name,
            amount = 600.0,
            dueDateMillis = now,
            status = PaymentStatus.PENDING.name
        )
        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            payments = listOf(p1, p2, debt),
            metrics = DashboardMetrics(totalPending = 1600.0, totalOverdue = 250.0),
            settings = CompanySettings(languageCode = "ar")
        )

        var batchPaid: List<PaymentEntity> = emptyList()

        composeTestRule.setContent {
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = uiState,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onDeletePayment = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportPdf = {},
                    onExportExcel = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onBatchPay = { batchPaid = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Long-press payment_card_1 to enter multi-select mode, then tap payment_card_2
        composeTestRule.onNodeWithTag("payment_card_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("batch_payment_bar").assertIsDisplayed()

        composeTestRule.onNodeWithTag("payment_card_2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("batch_pay_confirm_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, batchPaid.size)
        assertEquals(listOf(1L, 2L), batchPaid.map { it.id }.sorted())

        // Switch to Debts tab and verify debt_card_3 is displayed
        composeTestRule.onNodeWithTag("tab_debts").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("debts_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("debt_card_3").assertIsDisplayed()
    }
}
