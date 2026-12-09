package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.storage.LocalFileCryptoEngine
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.components.DashboardAlertsDrawerSheet
import com.example.ui.components.EmeraldBottomBar
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.NavRoutes
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.rememberDisplayImageModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinancialsScreen
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ThemeMode
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.launch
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
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class Phase3EPerformanceAndUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
        LocalFileCryptoEngine.testKeyProvider = {
            SecretKeySpec(ByteArray(32) { (it + 7).toByte() }, "AES")
        }
    }

    @After
    fun tearDown() {
        LocalFileCryptoEngine.testKeyProvider = null
        val context: Context = ApplicationProvider.getApplicationContext()
        LocalFileCryptoEngine.clearDecryptedViewCache(context)
    }

    @Test
    fun emerald_bottom_bar_keeps_scaffold_clearance_constant_while_collapsing_smoothly() {
        var compact by mutableStateOf(false)
        val observedClearances = mutableListOf<Float>()

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT
            ) {
                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        EmeraldBottomBar(
                            currentRoute = NavRoutes.DASHBOARD,
                            onNavigate = {},
                            onCenterFabClick = {},
                            compact = compact
                        )
                    }
                ) { innerPadding ->
                    val clearance = innerPadding.calculateBottomPadding()
                    observedClearances.add(clearance.value)
                    CompositionLocalProvider(LocalBottomBarClearance provides clearance) {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        composeTestRule.mainClock.advanceTimeBy(40L)
        composeTestRule.waitForIdle()
        val expandedBarHeight = composeTestRule.onNodeWithTag("floating_bottom_bar_surface").getUnclippedBoundsInRoot().height
        val initialClearance = observedClearances.last()
        assertTrue("Expanded clearance should be >= 90dp, got $initialClearance", initialClearance >= 90f)

        compact = true
        repeat(6) {
            composeTestRule.mainClock.advanceTimeBy(32L)
            composeTestRule.waitForIdle()
        }
        val compactBarHeight = composeTestRule.onNodeWithTag("floating_bottom_bar_surface").getUnclippedBoundsInRoot().height
        assertTrue(
            "Floating bottom bar surface should visually shrink (${compactBarHeight} < ${expandedBarHeight})",
            compactBarHeight <= expandedBarHeight - 14.dp
        )
        // Outer Scaffold innerPadding clearance must stay constant so NavHost/LazyColumn don't relayout per frame!
        observedClearances.forEach { recorded ->
            assertEquals("Scaffold bottom clearance jittered during animation", initialClearance, recorded, 0.5f)
        }
    }

    @Test
    fun encrypted_aqarfile_image_resolves_asynchronously_off_main_thread_for_ui() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val tempDir = Files.createTempDirectory("aqar_phase3e_img").toFile()
        try {
            val rawPngBytes = ByteArrayOutputStream().use { out ->
                val bmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
                bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                bmp.recycle()
                out.toByteArray()
            }
            val encryptedFile = File(tempDir, "secure_prop_photo.png.aqarfile")
            assertTrue(LocalFileCryptoEngine.encryptAndWriteAtomically(encryptedFile, rawPngBytes))

            var resolvedModel: Any? = null
            composeTestRule.setContent {
                EmeraldEstateTheme {
                    resolvedModel = rememberDisplayImageModel(
                        path = encryptedFile.absolutePath,
                        preferThumbnail = true
                    )
                    PropertyAvatar(
                        imagePath = encryptedFile.absolutePath,
                        accentColor = androidx.compose.ui.graphics.Color(0xFF047857),
                        contentDescription = "Secure Tower",
                        testTagPrefix = "sec_prop"
                    )
                }
            }

            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                resolvedModel is File && (resolvedModel as File).exists()
            }
            composeTestRule.waitForIdle()
            assertNotNull(resolvedModel)
            composeTestRule.onNodeWithTag("sec_prop_image", useUnmergedTree = true).assertIsDisplayed()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun horizontal_swipe_does_not_open_closed_drawer_while_menu_button_opens_it() {
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(officeName = "مكتب الاختبار"),
            properties = listOf(
                PropertyEntity(id = 1L, name = "برج الأمل", location = "الرياض", cardColorKey = PropertyCardColor.SAGE.name)
            ),
            metrics = DashboardMetrics(totalProperties = 1)
        )

        composeTestRule.setContent {
            EmeraldEstateTheme(languageCode = "ar") {
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                val isDrawerVisuallyActive by remember {
                    derivedStateOf {
                        drawerState.isOpen || drawerState.targetValue == DrawerValue.Open || drawerState.isAnimationRunning
                    }
                }
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = isDrawerVisuallyActive,
                    drawerContent = {
                        DashboardAlertsDrawerSheet(
                            uiState = state,
                            onCloseDrawer = { scope.launch { drawerState.close() } },
                            onMarkPaymentPaid = {},
                            onOpenFinancials = {},
                            onAssignTenantToUnit = {},
                            onOpenProperties = {},
                            onOpenMarketing = {},
                            isOpen = drawerState.isOpen,
                            isVisuallyActive = isDrawerVisuallyActive
                        )
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("dashboard_swipe_container")
                    ) {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("dashboard_alerts_menu_button")
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = "menu")
                        }
                        DashboardScreen(
                            uiState = state,
                            onAddTenantClick = {},
                            onAddPaymentClick = {},
                            onOpenFinancials = {},
                            onOpenProperties = {},
                            onExportPdf = {},
                            onExportExcel = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // Horizontal drags in both directions on main content must NOT pull open the closed drawer
        composeTestRule.onNodeWithTag("dashboard_swipe_container").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("drawer_marketing_button", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        composeTestRule.onNodeWithTag("dashboard_swipe_container").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("drawer_marketing_button", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Clicking menu button opens drawer intentionally
        composeTestRule.onNodeWithTag("dashboard_alerts_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_marketing_button").assertIsDisplayed()
    }

    @Test
    fun financials_section_switch_resets_scroll_to_top_without_retaining_previous_offset() {
        val now = System.currentTimeMillis()
        val payments = (1L..25L).map { idx ->
            PaymentEntity(
                id = idx,
                receiptNumber = "REC-$idx",
                tenantId = idx,
                tenantNameSnapshot = "مستأجر مالي $idx",
                category = PaymentCategory.RENT.name,
                amount = 2000.0,
                dueDateMillis = now + idx * 86_400_000L,
                status = PaymentStatus.PENDING.name
            )
        }
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س"),
            payments = payments,
            metrics = DashboardMetrics(totalPending = 50_000.0)
        )

        composeTestRule.setContent {
            EmeraldEstateTheme(languageCode = "ar") {
                FinancialsScreen(
                    uiState = state,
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
        composeTestRule.waitForIdle()

        // Scroll deeply down inside Receipts list
        composeTestRule.onNodeWithTag("tab_receipts").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        composeTestRule.waitForIdle()

        // Scroll back only to index 2 (sections bar) so top stat tiles (index 0) are still scrolled off-screen
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("المحصل").assertIsNotDisplayed()

        // Tap Expected Collections: LaunchedEffect(selectedSection) must reset scroll to item 0
        composeTestRule.onNodeWithTag("tab_expected_collections").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("المحصل").assertIsDisplayed()
        composeTestRule.onNodeWithTag("expected_collections_summary_card").assertIsDisplayed()
    }
}
