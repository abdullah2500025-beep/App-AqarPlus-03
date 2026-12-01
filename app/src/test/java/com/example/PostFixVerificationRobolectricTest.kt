package com.example

import android.app.Application
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.EmeraldEstateTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class PostFixVerificationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var viewModel: MainViewModel

    @Before
    fun setUp() {
        AppDatabase.resetInstanceForTest()
        context = ApplicationProvider.getApplicationContext()
        viewModelStore = ViewModelStore()
        viewModel = ViewModelProvider(
            viewModelStore,
            ViewModelProvider.AndroidViewModelFactory.getInstance(context)
        )[MainViewModel::class.java]
        viewModel.completeOnboarding(
            ownerName = "فيصل",
            officeName = "مكتب النخبة العقاري",
            pinEnabled = false,
            pinCode = "",
            loadDemoData = true
        )
    }

    @After
    fun tearDown() {
        val vmJob = viewModel.viewModelScope.coroutineContext[Job]
        viewModelStore.clear()
        runBlocking {
            vmJob?.children?.toList()?.forEach { child -> runCatching { child.join() } }
        }
        runCatching {
            androidx.work.WorkManager.getInstance(context).cancelAllWork().result.get()
        }
        AppDatabase.resetInstanceForTest()
    }

    private fun waitForTag(tag: String, timeoutMs: Long = 8_000L) {
        composeTestRule.waitUntil(timeoutMillis = timeoutMs) {
            composeTestRule.onAllNodesWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
    }

    private fun waitForTagGone(tag: String, timeoutMs: Long = 8_000L) {
        composeTestRule.waitUntil(timeoutMillis = timeoutMs) {
            composeTestRule.onAllNodesWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `deep stack properties to property detail to unit detail pops one level at a time cleanly`() {
        var backDispatcher: OnBackPressedDispatcher? = null

        composeTestRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            EmeraldEstateRoot(viewModel = viewModel)
        }

        waitForTag("nav_properties")
        composeTestRule.onNodeWithTag("nav_properties").performClick()
        waitForTag("properties_tenants_button")

        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            val s = viewModel.uiState.value
            s.properties.isNotEmpty() && s.units.isNotEmpty()
        }
        val state = viewModel.uiState.value
        val firstProp = state.properties.first()

        // Open PropertyDetailScreen by clicking property card header (name text inside combinedClickable)
        waitForTag("property_card_${firstProp.id}")
        composeTestRule.onNodeWithText(firstProp.name).performClick()

        waitForTag("property_detail_title")
        composeTestRule.onNodeWithTag("property_detail_title").assertIsDisplayed()
        waitForTagGone("nav_properties")

        // Scroll PropertyDetailScreen LazyColumn to any inspector_open_unit_* button and open UnitDetailScreen
        val inspectorOpenMatcher = SemanticsMatcher("inspector_open_unit_prefix") { node ->
            node.config.getOrElse(SemanticsProperties.TestTag) { "" }
                .startsWith("inspector_open_unit_")
        }
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(inspectorOpenMatcher)
        composeTestRule.onAllNodes(inspectorOpenMatcher, useUnmergedTree = true)
            .onFirst()
            .performClick()

        waitForTag("unit_detail_title")
        composeTestRule.onNodeWithTag("unit_detail_title").assertIsDisplayed()
        waitForTagGone("property_detail_title")

        // First system Back: pops UnitDetailScreen -> returns to PropertyDetailScreen
        composeTestRule.runOnUiThread { backDispatcher?.onBackPressed() }
        waitForTag("property_detail_title")
        waitForTagGone("unit_detail_title")
        composeTestRule.onNodeWithTag("property_detail_title").assertIsDisplayed()

        // Second Back (via detail_back_button): pops PropertyDetailScreen -> returns to PropertiesScreen
        composeTestRule.onNodeWithTag("detail_back_button").performClick()
        waitForTag("property_card_${firstProp.id}")
        waitForTagGone("property_detail_title")
        composeTestRule.onNodeWithTag("nav_properties").assertIsDisplayed()
    }

    @Test
    fun `drawer shortcut navigates cleanly closes drawer and keeps drawer closed on return`() {
        var backDispatcher: OnBackPressedDispatcher? = null

        composeTestRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            EmeraldEstateRoot(viewModel = viewModel)
        }

        waitForTag("dashboard_alerts_menu_button")
        composeTestRule.onNodeWithTag("dashboard_alerts_menu_button").performClick()
        waitForTag("drawer_marketing_button")

        composeTestRule.onNodeWithTag("drawer_marketing_button").performClick()
        waitForTagGone("drawer_marketing_button")
        waitForTagGone("nav_dashboard")

        // Return from MarketingScreen -> Dashboard must show with drawer closed & lazy
        composeTestRule.runOnUiThread { backDispatcher?.onBackPressed() }
        waitForTag("dashboard_alerts_menu_button")
        composeTestRule.onNodeWithTag("dashboard_alerts_menu_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_drawer_sheet", useUnmergedTree = true)
            .assertIsNotDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithTag("drawer_marketing_button", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `secondary screens render topbar trailing actions and company banner cleanly without overlapping`() {
        var backDispatcher: OnBackPressedDispatcher? = null

        composeTestRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            EmeraldEstateRoot(viewModel = viewModel)
        }

        // Properties -> Tenants (verifies SecondaryScreenTopBar trailing action add_tenant_button)
        waitForTag("nav_properties")
        composeTestRule.onNodeWithTag("nav_properties").performClick()
        waitForTag("properties_tenants_button")
        composeTestRule.onNodeWithTag("properties_tenants_button").performClick()
        waitForTag("add_tenant_button")
        composeTestRule.onNodeWithTag("add_tenant_button").assertIsDisplayed()
        waitForTagGone("properties_tenants_button")

        composeTestRule.runOnUiThread { backDispatcher?.onBackPressed() }
        waitForTag("properties_tenants_button")

        // More -> CompanyInfo (verifies CompanyInfoScreen AsyncImage size-bounded render + back)
        composeTestRule.onNodeWithTag("nav_more").performClick()
        waitForTag("more_company_banner")
        composeTestRule.onNodeWithTag("more_company_banner").performClick()
        waitForTag("upload_company_logo_button")
        composeTestRule.onNodeWithTag("upload_company_logo_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_company_info_button").performScrollTo().assertIsDisplayed()
        waitForTagGone("more_company_banner")

        composeTestRule.runOnUiThread { backDispatcher?.onBackPressed() }
        waitForTag("more_company_banner")
        composeTestRule.onNodeWithTag("more_company_banner").assertIsDisplayed()
    }

    @Test
    fun `financials tabs remain intact and heavy reports produceState cancels cleanly when leaving screen`() {
        var showReports by mutableStateOf(true)
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val properties = (1L..4L).map { PropertyEntity(id = it, name = "عقار $it", location = "الرياض") }
        val units = (1L..40L).map {
            UnitEntity(
                id = it,
                propertyId = ((it - 1L) % 4L) + 1L,
                unitNumber = "$it",
                floor = "الأول",
                status = UnitStatus.OCCUPIED.name,
                rentAmount = 3000.0
            )
        }
        val payments = (1L..180L).map { payId ->
            PaymentEntity(
                id = payId,
                receiptNumber = "REC-$payId",
                tenantId = null,
                tenantNameSnapshot = "مستأجر $payId",
                propertyId = ((payId - 1L) % 4L) + 1L,
                unitId = ((payId - 1L) % 40L) + 1L,
                amount = 1500.0,
                dueDateMillis = now - payId * day,
                paidDateMillis = if (payId % 2L == 0L) now else null,
                status = if (payId % 2L == 0L) PaymentStatus.PAID.name else PaymentStatus.OVERDUE.name
            )
        }
        val heavyState = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(officeName = "مكتب اختبار"),
            properties = properties,
            units = units,
            payments = payments,
            metrics = DashboardMetrics(totalProperties = 4, totalUnits = 40, occupiedUnits = 40)
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                if (showReports) {
                    ReportsScreen(
                        uiState = heavyState,
                        onExportPdf = { _, _ -> },
                        onExportContractsPdf = { _, _ -> },
                        onExportExcel = { _ -> },
                        onBack = { showReports = false }
                    )
                } else {
                    com.example.ui.screens.FinancialsScreen(
                        uiState = heavyState,
                        onAddPaymentClick = {},
                        onAddExpenseClick = {},
                        onMarkPaid = {},
                        onDeletePayment = {},
                        onMarkExpensePaid = {},
                        onDeleteExpense = {},
                        onExportSingleReceiptPdf = { _, _ -> }
                    )
                }
            }
        }

        // Leave ReportsScreen immediately via back callback while heavy produceState may be running
        waitForTag("reports_back_button")
        composeTestRule.onNodeWithTag("reports_back_button").performClick()

        // FinancialsScreen renders cleanly and all 3 tabs switch without crash or stale Reports update
        waitForTag("tab_receipts")
        composeTestRule.onNodeWithTag("tab_expenses").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_debts").performClick()
        waitForTag("debts_summary_card")
        composeTestRule.onNodeWithTag("debts_summary_card").assertIsDisplayed()
    }

    @Test
    fun `drawer vacant unit assignment closes drawer completely before showing tenant form`() {
        var backDispatcher: OnBackPressedDispatcher? = null

        composeTestRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            EmeraldEstateRoot(viewModel = viewModel)
        }

        waitForTag("dashboard_alerts_menu_button")
        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            viewModel.uiState.value.units.any { it.statusEnum == UnitStatus.VACANT }
        }

        composeTestRule.onNodeWithTag("dashboard_alerts_menu_button").performClick()
        waitForTag("drawer_marketing_button")

        // Scroll drawer LazyColumn (scoped to dashboard_drawer_sheet) and click "تسكين" on a vacant unit
        composeTestRule.onNode(
            hasScrollToIndexAction().and(hasAnyAncestor(hasTestTag("dashboard_drawer_sheet"))),
            useUnmergedTree = true
        ).performScrollToNode(hasText("تسكين"))
        composeTestRule.onAllNodes(
            hasText("تسكين").and(hasAnyAncestor(hasTestTag("dashboard_drawer_sheet"))),
            useUnmergedTree = true
        )
            .onFirst()
            .performClick()

        waitForTag("tenant_form_title")
        composeTestRule.onNodeWithTag("tenant_form_title").assertIsDisplayed()

        // Drawer must already be completely closed and inactive behind TenantFormScreen
        waitForTagGone("drawer_marketing_button")
        composeTestRule.onNodeWithTag("dashboard_drawer_sheet", useUnmergedTree = true)
            .assertIsNotDisplayed()

        // Dismiss TenantFormScreen via system Back -> Dashboard shows cleanly with drawer closed
        composeTestRule.runOnUiThread { backDispatcher?.onBackPressed() }
        waitForTagGone("tenant_form_title")
        waitForTag("dashboard_alerts_menu_button")
        composeTestRule.onNodeWithTag("dashboard_drawer_sheet", useUnmergedTree = true)
            .assertIsNotDisplayed()
    }

    @Test
    fun `switching primary bottom tabs resets scroll and display filters without restoring stale tab state`() {
        composeTestRule.setContent {
            EmeraldEstateRoot(viewModel = viewModel)
        }

        waitForTag("nav_dashboard")
        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            viewModel.uiState.value.properties.isNotEmpty()
        }
        val firstPropId = viewModel.uiState.value.properties.first().id

        // 1. Dashboard: scroll down past hero card, switch to More, return to Dashboard -> starts fresh at top
        composeTestRule.onNodeWithTag("hero_view_financials").assertIsDisplayed()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(4)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_more").performClick()
        waitForTag("more_company_banner")

        composeTestRule.onNodeWithTag("nav_dashboard").performClick()
        waitForTag("hero_view_financials")
        composeTestRule.onNodeWithTag("hero_view_financials").assertIsDisplayed()

        // 2. Properties: switch to grid view -> switch to Financials (Expenses tab) -> back to Properties -> grid NOT restored
        composeTestRule.onNodeWithTag("nav_properties").performClick()
        waitForTag("units_view_grid")
        composeTestRule.onNodeWithTag("units_view_grid").performClick()
        composeTestRule.waitForIdle()
        assertFalse(
            composeTestRule.onAllNodesWithTag("property_toggle_$firstPropId", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        composeTestRule.onNodeWithTag("nav_financials").performClick()
        waitForTag("tab_expenses")
        composeTestRule.onNodeWithTag("tab_expenses").performClick()
        waitForTag("add_expense_button")

        composeTestRule.onNodeWithTag("nav_properties").performClick()
        waitForTag("property_toggle_$firstPropId")
        composeTestRule.onNodeWithTag("property_toggle_$firstPropId").assertIsDisplayed()

        // 3. Return to Financials -> Expenses tab was NOT restored; defaults back to Receipts
        composeTestRule.onNodeWithTag("nav_financials").performClick()
        waitForTag("add_payment_button")
        composeTestRule.onNodeWithTag("add_payment_button").assertIsDisplayed()
    }
}
