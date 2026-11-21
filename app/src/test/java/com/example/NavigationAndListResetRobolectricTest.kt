package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.LeadStatus
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.components.DashboardAlertsDrawerSheet
import com.example.ui.components.EmeraldBottomBar
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.NavRoutes
import com.example.ui.screens.AboutSupportScreen
import com.example.ui.screens.ContractsArchiveScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.MarketingScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PropertiesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.TenantsScreen
import com.example.ui.screens.UnitDetailScreen
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class NavigationAndListResetRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun buildRichSampleUiState(): MainUiState {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val properties = (1L..10L).map { id ->
            PropertyEntity(
                id = id,
                name = if (id == 1L) "برج النخيل" else "عمارة رقم $id",
                location = "الرياض - حي الياسمين",
                floorsCount = 3,
                expectedUnitsCount = 2,
                propertyType = PropertyType.APARTMENT_BUILDING.name,
                cardColorKey = PropertyCardColor.SAGE.name
            )
        }
        val units = properties.flatMap { prop ->
            listOf(
                UnitEntity(
                    id = prop.id * 10 + 1,
                    propertyId = prop.id,
                    unitNumber = "${prop.id}01",
                    floor = "الأول",
                    status = UnitStatus.VACANT.name,
                    rentAmount = 3200.0
                ),
                UnitEntity(
                    id = prop.id * 10 + 2,
                    propertyId = prop.id,
                    unitNumber = "${prop.id}02",
                    floor = "الثاني",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 3800.0
                )
            )
        }
        val tenants = (1L..8L).map { id ->
            val isEnded = id > 5L
            TenantEntity(
                id = id,
                fullName = if (id == 1L) "خالد المنصور" else "مستأجر رقم $id",
                primaryPhone = "055100000$id",
                unitId = id * 10 + 2,
                propertyId = id,
                leaseStartMillis = now - 200 * day,
                leaseEndMillis = if (isEnded) now - 10 * day else now + 165 * day,
                rentAmount = 3800.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                isActive = !isEnded,
                notes = "ملاحظة مستأجر $id"
            )
        }
        val payments = (1L..10L).map { id ->
            val tId = ((id - 1) % 5L) + 1L
            PaymentEntity(
                id = id,
                receiptNumber = "REC-10$id",
                tenantId = tId,
                tenantNameSnapshot = if (tId == 1L) "خالد المنصور" else "مستأجر رقم $tId",
                amount = 3800.0,
                dueDateMillis = now - id * day,
                paidDateMillis = if (id % 2L == 0L) now else null,
                status = if (id % 2L == 0L) PaymentStatus.PAID.name else PaymentStatus.OVERDUE.name
            )
        }
        val expenses = (1L..6L).map { id ->
            ExpenseEntity(
                id = id,
                title = "صيانة دورية #$id",
                propertyId = 1L,
                unitId = 11L,
                category = ExpenseCategory.MAINTENANCE.name,
                amount = 450.0,
                dateMillis = now - id * day,
                status = ExpenseStatus.PENDING.name
            )
        }
        val leads = (1L..6L).map { id ->
            MarketingLeadEntity(
                id = id,
                fullName = if (id == 1L) "سالم الدوسري" else "مهتم رقم $id",
                primaryPhone = "050200000$id",
                propertyId = 1L,
                propertyNameSnapshot = "برج النخيل",
                unitId = 11L,
                unitNumberSnapshot = "101",
                status = if (id == 1L) LeadStatus.NEW.name else LeadStatus.CONTACTED.name
            )
        }
        val offers = (1L..6L).map { id ->
            MarketingOfferEntity(
                id = id,
                title = "عرض شقة #$id",
                offerMessage = "شقة مميزة متاحة للإيجار",
                propertyId = 1L,
                propertyNameSnapshot = "برج النخيل",
                unitId = 11L,
                unitNumberSnapshot = "101",
                rentAmount = 3200.0
            )
        }
        return MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(
                officeName = "مكتب النخبة العقاري",
                ownerName = "فيصل",
                themeMode = ThemeMode.LIGHT.name,
                themeKey = AppThemePreset.EMERALD_ESTATE.name,
                useDynamicColor = false,
                currencySymbol = "ر.س"
            ),
            properties = properties,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            marketingLeads = leads,
            marketingOffers = offers,
            metrics = DashboardMetrics(
                totalProperties = 10,
                totalUnits = 20,
                leasableUnits = 20,
                occupiedUnits = 10,
                vacantUnits = 10,
                occupancyRate = 50f,
                totalCollected = 19000.0,
                totalPending = 19000.0,
                totalExpenses = 2700.0,
                netProfit = 16300.0,
                overduePaymentsCount = 5,
                expiringSoonContractsCount = 0,
                activeTenantsCount = 5
            )
        )
    }

    @Test
    fun `bottom tab and subscreen navigation resets scroll, search, filters, tabs, and expanded cards without data loss`() {
        val state = buildRichSampleUiState()
        var savedPrefsCount = 0

        composeTestRule.setContent {
            EmeraldEstateTheme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: NavRoutes.DASHBOARD

                fun navigateTab(route: String) {
                    if (currentRoute != route) {
                        navController.navigate(route) {
                            popUpTo(NavRoutes.DASHBOARD) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = NavRoutes.DASHBOARD,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(NavRoutes.DASHBOARD) { entry ->
                            val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                            CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                                DashboardScreen(
                                    uiState = state,
                                    onAddTenantClick = {},
                                    onAddPaymentClick = {},
                                    onAddMaintenanceClick = {},
                                    onAddTaskClick = {},
                                    onOpenFinancials = { navigateTab(NavRoutes.FINANCIALS) },
                                    onOpenProperties = { navigateTab(NavRoutes.PROPERTIES) },
                                    onExportPdf = {},
                                    onExportExcel = {},
                                    isRouteActive = isEntryActive
                                )
                            }
                        }

                        composable(NavRoutes.PROPERTIES) { entry ->
                            val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                            CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                                PropertiesScreen(
                                    uiState = state,
                                    onAddProperty = {},
                                    onEditProperty = {},
                                    onDeleteProperty = {},
                                    onAddUnit = {},
                                    onEditUnit = {},
                                    onDeleteUnit = {},
                                    onAssignTenantToUnit = {},
                                    onOpenUnitDetail = { unit ->
                                        navController.navigate(NavRoutes.unitDetail(unit.id)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    isRouteActive = isEntryActive
                                )
                            }
                        }

                        composable(NavRoutes.FINANCIALS) { entry ->
                            val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                            CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                                FinancialsScreen(
                                    uiState = state,
                                    onAddPaymentClick = {},
                                    onAddExpenseClick = {},
                                    onMarkPaid = {},
                                    onDeletePayment = {},
                                    onMarkExpensePaid = {},
                                    onDeleteExpense = {},
                                    onExportPdf = {},
                                    onExportExcel = {},
                                    onExportSingleReceiptPdf = { _, _ -> },
                                    isRouteActive = isEntryActive
                                )
                            }
                        }

                        composable(NavRoutes.MORE) { entry ->
                            val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                            CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                                MoreScreen(
                                    uiState = state,
                                    onOpenSettings = { navController.navigate(NavRoutes.SETTINGS) },
                                    onOpenCompanyInfo = {},
                                    onOpenExpectedCollections = {},
                                    onOpenTenants = {},
                                    onOpenContractsArchive = { navController.navigate(NavRoutes.CONTRACTS_ARCHIVE) },
                                    onOpenReports = {},
                                    onOpenMarketing = {},
                                    onOpenCommunicationTemplates = {},
                                    onOpenCalendarTasks = {},
                                    onOpenBackup = {},
                                    onOpenUserAccounts = {},
                                    onOpenAboutApp = {},
                                    onLockApp = {},
                                    isRouteActive = isEntryActive
                                )
                            }
                        }

                        composable(
                            route = NavRoutes.UNIT_DETAIL,
                            arguments = listOf(navArgument("unitId") { type = NavType.LongType })
                        ) { entry ->
                            val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                            val unitId = entry.arguments?.getLong("unitId") ?: -1L
                            CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                                UnitDetailScreen(
                                    unitId = unitId,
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
                                    onBack = { navController.popBackStack() },
                                    onChangeUnitStatus = { _, _ -> },
                                    isRouteActive = isEntryActive
                                )
                            }
                        }

                        composable(NavRoutes.CONTRACTS_ARCHIVE) { entry ->
                            val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                            CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                                ContractsArchiveScreen(
                                    uiState = state,
                                    onOpenTenantDetail = {},
                                    onRenewContract = { _, _, _ -> },
                                    onTerminateContract = { _, _ -> },
                                    isRouteActive = isEntryActive
                                )
                            }
                        }

                        composable(NavRoutes.SETTINGS) { entry ->
                            val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                            CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                                SettingsScreen(
                                    settings = state.settings,
                                    onSavePreferences = { _, _, _, _, _, _ -> savedPrefsCount++ },
                                    onSelectFont = {},
                                    onImportCustomFont = {},
                                    onRemoveCustomFont = {},
                                    onUpdatePinSecurity = { _, _ -> },
                                    onLockNow = {},
                                    onLoadDemoData = {},
                                    onClearAllData = {},
                                    onUpdateNotificationPrefs = { _, _, _, _, _, _, _, _ -> },
                                    isRouteActive = isEntryActive
                                )
                            }
                        }
                    }

                    EmeraldBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = ::navigateTab,
                        onCenterFabClick = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1. Dashboard: scroll down past hero card, switch to Properties, return -> hero back at top
        composeTestRule.onNodeWithTag("hero_view_financials").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(4)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_properties").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_dashboard").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_view_financials").assertIsDisplayed()

        // 2. Properties: filter + grid mode + expand card, switch tab to Financials, return -> completely reset
        composeTestRule.onNodeWithTag("nav_properties").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("property_toggle_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_details_1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("units_view_grid").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_grid_card_11").assertIsDisplayed()

        composeTestRule.onNodeWithTag("filter_status_vacant").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_financials").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_properties").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_card_1").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("unit_grid_card_11")).fetchSemanticsNodes().isNotEmpty())
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())

        // 3. Properties -> expand card -> push UnitDetail subscreen -> pop back -> collapsed & scrolled to top
        composeTestRule.onNodeWithTag("property_toggle_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_card_11").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("برج النخيل • الدور الأول").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_properties").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_card_1").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())

        // 4. Financials: switch to Expenses tab -> switch to More -> back to Financials -> Receipts tab active
        composeTestRule.onNodeWithTag("nav_financials").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_expenses").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_expense_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_financials").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_payment_button").assertIsDisplayed()

        // 5. More -> Archive subscreen: switch tab to ENDED -> return via bottom tabs -> reopen Archive -> defaults to ACTIVE tab
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("الأرشيف والعقود"))
        composeTestRule.onNodeWithText("الأرشيف والعقود").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archive_tab_ENDED").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archive_contract_card_6").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_properties").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("الأرشيف والعقود"))
        composeTestRule.onNodeWithText("الأرشيف والعقود").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archive_contract_card_1").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("archive_contract_card_6")).fetchSemanticsNodes().isNotEmpty())
        assertEquals(0, savedPrefsCount)
    }

    @Test
    fun `marketing screen resets active tab, lead search, status filter, and unsaved draft when leaving and returning`() {
        val state = buildRichSampleUiState()
        var routeActive by mutableStateOf(true)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                MarketingScreen(
                    uiState = state,
                    onCopyDocumentUri = { _, _, _ -> },
                    onSaveOffer = {},
                    onDeleteOffer = {},
                    onConvertLeadToTenant = { _, _ -> },
                    onOpenCompanyInfo = {},
                    isRouteActive = routeActive
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lead_search_input").performTextInput("سالم")
        composeTestRule.waitForIdle()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("lead_card_2")).fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithTag("lead_card_1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("marketing_tab_lead").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lead_name_input").performTextInput("مهتم مؤقت غير محفوظ")
        composeTestRule.waitForIdle()

        routeActive = false
        composeTestRule.waitForIdle()
        routeActive = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lead_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lead_card_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lead_card_2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("marketing_tab_lead").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("مهتم مؤقت غير محفوظ").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `tenants, tenant detail, settings drafts, and about FAQ reset when pushed behind in NavHost and popped back`() {
        val state = buildRichSampleUiState()
        lateinit var popBack: () -> Unit
        lateinit var navigateToAbout: () -> Unit

        composeTestRule.setContent {
            EmeraldEstateTheme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                popBack = { navController.popBackStack() }
                navigateToAbout = { navController.navigate(NavRoutes.ABOUT_APP) }

                NavHost(
                    navController = navController,
                    startDestination = NavRoutes.TENANTS,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(NavRoutes.TENANTS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            TenantsScreen(
                                uiState = state,
                                onAddTenantClick = {},
                                onOpenTenantDetail = { t -> navController.navigate(NavRoutes.tenantDetail(t.id)) },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(
                        route = NavRoutes.TENANT_DETAIL,
                        arguments = listOf(navArgument("tenantId") { type = NavType.LongType })
                    ) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        val tenantId = entry.arguments?.getLong("tenantId") ?: 1L
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            TenantDetailScreen(
                                tenantId = tenantId,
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
                                onBack = { navController.navigate(NavRoutes.ABOUT_APP) },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.ABOUT_APP) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            AboutSupportScreen(
                                uiState = state,
                                onOpenUserAccounts = { navController.navigate(NavRoutes.SETTINGS) },
                                onDeleteAllConfirmed = {},
                                onLogout = {},
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.SETTINGS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            SettingsScreen(
                                settings = state.settings,
                                onSavePreferences = { _, _, _, _, _, _ -> },
                                onSelectFont = {},
                                onImportCustomFont = {},
                                onRemoveCustomFont = {},
                                onUpdatePinSecurity = { _, _ -> },
                                onLockNow = {},
                                onLoadDemoData = {},
                                onClearAllData = {},
                                onUpdateNotificationPrefs = { _, _, _, _, _, _, _, _ -> },
                                isRouteActive = isEntryActive
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1. TenantsScreen: search filters down to tenant 1, navigate to TenantDetail -> pushed behind
        composeTestRule.onNode(hasText("بحث بالاسم أو رقم الجوال...")).performTextInput("خالد")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_card_1").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("tenant_card_2")).fetchSemanticsNodes().isNotEmpty())

        composeTestRule.onNodeWithTag("tenant_card_1").performClick()
        composeTestRule.waitForIdle()

        // 2. TenantDetailScreen: starts on OVERVIEW, switch to UTILITIES_NOTES & scroll down, then push AboutSupport
        composeTestRule.onNodeWithText("البيانات الشخصية والتواصل").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenant_section_UTILITIES_NOTES").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("tenant_notes_card"))
        composeTestRule.onNodeWithTag("tenant_notes_card").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithText("البيانات الشخصية والتواصل").fetchSemanticsNodes().isEmpty())

        composeTestRule.runOnUiThread { navigateToAbout() }
        composeTestRule.waitForIdle()

        // 3. AboutSupportScreen: open FAQ accordion, then push Settings on top
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("about_support_help"))
        composeTestRule.onNodeWithTag("about_support_help").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الأسئلة الشائعة للدعم الفني:").assertIsDisplayed()

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("إدارة وتسجيل المستخدمين"))
        composeTestRule.onNodeWithText("إدارة وتسجيل المستخدمين").performClick()
        composeTestRule.waitForIdle()

        // 4. SettingsScreen: verify loaded at top, scroll down
        composeTestRule.onNodeWithTag("theme_mode_LIGHT").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(4)
        composeTestRule.waitForIdle()

        // Pop Settings -> AboutSupportScreen FAQ must now be collapsed and scrolled to top!
        composeTestRule.runOnUiThread { popBack() }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("الأسئلة الشائعة للدعم الفني:").fetchSemanticsNodes().isEmpty())

        // Pop About -> TenantDetailScreen must now be back at top on OVERVIEW!
        composeTestRule.runOnUiThread { popBack() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("البيانات الشخصية والتواصل").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("tenant_notes_card")).fetchSemanticsNodes().isNotEmpty())

        // Pop TenantDetail -> TenantsScreen search cleared & all tenants visible!
        composeTestRule.runOnUiThread { popBack() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_card_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenant_card_2").assertIsDisplayed()
    }

    @Test
    fun `dashboard alerts drawer resets scroll when closed and reopened`() {
        val state = buildRichSampleUiState()
        var isOpen by mutableStateOf(true)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                DashboardAlertsDrawerSheet(
                    uiState = state,
                    onCloseDrawer = { isOpen = false },
                    onMarkPaymentPaid = {},
                    onOpenFinancials = {},
                    onAssignTenantToUnit = {},
                    onOpenProperties = {},
                    onOpenMarketing = {},
                    isOpen = isOpen
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("عمارة رقم 10 - وحدة 1001").performScrollTo().assertIsDisplayed()
        isOpen = false
        composeTestRule.waitForIdle()
        isOpen = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("القائمة السريعة والتنبيهات").assertIsDisplayed()
    }
}
