package com.example

import android.app.Application
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class NavigationAndStabilityRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var viewModel: MainViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        viewModel = MainViewModel(context)
        viewModel.completeOnboarding(
            ownerName = "فيصل",
            officeName = "مكتب النخبة العقاري",
            pinEnabled = false,
            pinCode = "",
            loadDemoData = true
        )
        viewModel.unlockWithoutPin()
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
    fun `drawer stays closed and lazy on launch then opens and closes cleanly`() {
        composeTestRule.setContent {
            EmeraldEstateRoot(viewModel = viewModel)
        }

        waitForTag("dashboard_alerts_menu_button")
        composeTestRule.onNodeWithTag("dashboard_alerts_menu_button").assertIsDisplayed()

        // Drawer must remain closed and lazy when inactive
        composeTestRule.onNodeWithTag("dashboard_drawer_sheet", useUnmergedTree = true)
            .assertIsNotDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithTag("drawer_marketing_button", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Open drawer
        composeTestRule.onNodeWithTag("dashboard_alerts_menu_button").performClick()
        waitForTag("drawer_marketing_button")
        composeTestRule.onNodeWithTag("drawer_marketing_button").assertIsDisplayed()

        // Close drawer via close button
        composeTestRule.onNodeWithTag("drawer_close_menu_button").performClick()
        waitForTagGone("drawer_marketing_button")
        composeTestRule.onNodeWithTag("dashboard_drawer_sheet", useUnmergedTree = true)
            .assertIsNotDisplayed()
    }

    @Test
    fun `financials to reports navigation renders cleanly without overlapping topbars and returns cleanly`() {
        composeTestRule.setContent {
            EmeraldEstateRoot(viewModel = viewModel)
        }

        waitForTag("nav_financials")
        composeTestRule.onNodeWithTag("nav_financials").performClick()
        waitForTag("financials_reports_button")
        composeTestRule.onNodeWithTag("financials_reports_button").assertIsDisplayed()

        // Open ReportsScreen
        composeTestRule.onNodeWithTag("financials_reports_button").performClick()
        waitForTag("reports_reconciliation_card")
        composeTestRule.onNodeWithTag("reports_reconciliation_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reports_back_button").assertIsDisplayed()

        // Financials TopBar must not overlap ReportsScreen
        waitForTagGone("financials_reports_button")

        // Return to Financials
        composeTestRule.onNodeWithTag("reports_back_button").performClick()
        waitForTag("financials_reports_button")
        composeTestRule.onNodeWithTag("financials_reports_button").assertIsDisplayed()
        waitForTagGone("reports_reconciliation_card")
    }

    @Test
    fun `system back on unit detail pops unit detail instead of triggering background expanded property backhandler`() {
        var backDispatcher: OnBackPressedDispatcher? = null

        composeTestRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            EmeraldEstateRoot(viewModel = viewModel)
        }

        waitForTag("nav_properties")
        composeTestRule.onNodeWithTag("nav_properties").performClick()

        // Wait for demo properties & units to populate
        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            val s = viewModel.uiState.value
            s.properties.isNotEmpty() && s.units.isNotEmpty()
        }
        val state = viewModel.uiState.value
        val firstProp = state.properties.first()
        val firstUnit = state.units.first { it.propertyId == firstProp.id }

        waitForTag("property_toggle_${firstProp.id}")
        composeTestRule.onNodeWithTag("property_toggle_${firstProp.id}").performClick()
        waitForTag("unit_card_${firstUnit.id}")
        composeTestRule.onNodeWithTag("unit_card_${firstUnit.id}").performClick()

        // UnitDetailScreen must appear cleanly
        waitForTag("unit_detail_title")
        composeTestRule.onNodeWithTag("unit_detail_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_back_button").assertIsDisplayed()

        // Press system Back: must pop UnitDetailScreen back to PropertiesScreen
        composeTestRule.runOnUiThread {
            backDispatcher?.onBackPressed()
        }
        waitForTag("property_card_${firstProp.id}")
        waitForTagGone("unit_detail_title")
        composeTestRule.onNodeWithTag("property_card_${firstProp.id}").assertIsDisplayed()
    }

    @Test
    fun `rapid double taps on navigate and back do not corrupt stack or double pop`() {
        composeTestRule.setContent {
            EmeraldEstateRoot(viewModel = viewModel)
        }

        waitForTag("nav_financials")
        composeTestRule.onNodeWithTag("nav_financials").performClick()
        waitForTag("financials_reports_button")

        // Double tap navigate
        composeTestRule.onNodeWithTag("financials_reports_button").performClick()
        composeTestRule.onAllNodesWithTag("financials_reports_button", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .takeIf { it.isNotEmpty() }
            ?.let { composeTestRule.onNodeWithTag("financials_reports_button").performClick() }

        waitForTag("reports_back_button")
        composeTestRule.onNodeWithTag("reports_reconciliation_card").assertIsDisplayed()

        // Double tap back -> must pop once back to Financials (not pop through Financials to Dashboard)
        composeTestRule.onNodeWithTag("reports_back_button").performClick()
        composeTestRule.onAllNodesWithTag("reports_back_button", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .takeIf { it.isNotEmpty() }
            ?.let { composeTestRule.onNodeWithTag("reports_back_button").performClick() }

        waitForTag("financials_reports_button")
        composeTestRule.onNodeWithTag("financials_reports_button").assertIsDisplayed()
    }

    @Test
    fun `heavy dataset reports screen computes analytics asynchronously off main thread and displays`() {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val properties = (1L..5L).map { pid ->
            PropertyEntity(id = pid, name = "عقار $pid", location = "الرياض")
        }
        val units = (1L..60L).map { uid ->
            UnitEntity(
                id = uid,
                propertyId = ((uid - 1L) % 5L) + 1L,
                unitNumber = "$uid",
                floor = "الأول",
                status = if (uid % 2L == 0L) UnitStatus.OCCUPIED.name else UnitStatus.VACANT.name,
                rentAmount = 3000.0
            )
        }
        val payments = (1L..200L).map { payId ->
            PaymentEntity(
                id = payId,
                receiptNumber = "REC-$payId",
                tenantId = null,
                tenantNameSnapshot = "مستأجر $payId",
                propertyId = ((payId - 1L) % 5L) + 1L,
                unitId = ((payId - 1L) % 60L) + 1L,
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
            metrics = DashboardMetrics(
                totalProperties = 5,
                totalUnits = 60,
                occupiedUnits = 30,
                vacantUnits = 30
            )
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ReportsScreen(
                    uiState = heavyState,
                    onExportPdf = { _, _ -> },
                    onExportContractsPdf = { _, _ -> },
                    onExportExcel = { _ -> },
                    onBack = {}
                )
            }
        }

        // TopBar renders immediately even while Dispatchers.Default calculates
        composeTestRule.onNodeWithTag("reports_back_button").assertIsDisplayed()

        // Async snapshot finishes cleanly on Dispatchers.Default
        waitForTag("reports_reconciliation_card")
        composeTestRule.onNodeWithTag("reports_reconciliation_card").assertIsDisplayed()
    }
}
