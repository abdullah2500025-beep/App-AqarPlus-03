package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.ui.components.EmeraldBottomBar
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.NavRoutes
import com.example.ui.components.QuickAddActionSheet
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
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
class QuickAddAndBottomBarRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `EmeraldBottomBar displays notched center FAB without overlapping side tabs and navigates cleanly`() {
        var currentRoute by mutableStateOf(NavRoutes.DASHBOARD)
        var centerFabClicked = false

        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = AppThemePreset.EMERALD_ESTATE, themeMode = ThemeMode.LIGHT) {
                EmeraldBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = { currentRoute = it },
                    onCenterFabClick = { centerFabClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()

        val dashboardNode = composeTestRule.onNodeWithTag("nav_dashboard")
        val propertiesNode = composeTestRule.onNodeWithTag("nav_properties")
        val fabNode = composeTestRule.onNodeWithTag("center_quick_add_fab")
        val financialsNode = composeTestRule.onNodeWithTag("nav_financials")
        val moreNode = composeTestRule.onNodeWithTag("nav_more")

        dashboardNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        propertiesNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        fabNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        financialsNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        moreNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        // Ensure center FAB sits cleanly above the nav items without horizontally overlapping Properties or Financials tabs
        val fabBounds = fabNode.getUnclippedBoundsInRoot()
        val propertiesBounds = propertiesNode.getUnclippedBoundsInRoot()
        val financialsBounds = financialsNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Center FAB should sit higher than tab row top edge",
            fabBounds.top < propertiesBounds.top
        )
        assertTrue(
            "Center FAB must not horizontally collide with adjacent tabs",
            (propertiesBounds.left >= fabBounds.right || propertiesBounds.right <= fabBounds.left) &&
                (financialsBounds.left >= fabBounds.right || financialsBounds.right <= fabBounds.left)
        )

        propertiesNode.performClick()
        composeTestRule.waitForIdle()
        assertEquals(NavRoutes.PROPERTIES, currentRoute)

        financialsNode.performClick()
        composeTestRule.waitForIdle()
        assertEquals(NavRoutes.FINANCIALS, currentRoute)

        moreNode.performClick()
        composeTestRule.waitForIdle()
        assertEquals(NavRoutes.MORE, currentRoute)

        fabNode.performClick()
        composeTestRule.waitForIdle()
        assertTrue(centerFabClicked)
    }

    @Test
    fun `QuickAddActionSheet displays ordered grouped shortcuts with consistent spacing and fires all callbacks`() {
        val triggeredActions = mutableListOf<String>()
        var showSheet by mutableStateOf(true)

        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = AppThemePreset.EMERALD_ESTATE, themeMode = ThemeMode.DARK) {
                if (showSheet) {
                    QuickAddActionSheet(
                        onDismiss = { showSheet = false },
                        onAddProperty = { triggeredActions.add("property") },
                        onAddTenant = { triggeredActions.add("tenant") },
                        onAddPayment = { triggeredActions.add("payment") },
                        onAddExpense = { triggeredActions.add("expense") },
                        onAddTask = { triggeredActions.add("task") }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify all 5 shortcuts + section headings + close button are visible cleanly on 360x640 screen
        composeTestRule.onNodeWithText("إضافة سريعة").assertIsDisplayed()
        composeTestRule.onNodeWithText("العمليات اليومية السريعة").assertIsDisplayed()
        composeTestRule.onNodeWithText("العقارات والعقود والمتابعة").assertIsDisplayed()

        val paymentBounds = composeTestRule.onNodeWithTag("quick_add_payment").assertIsDisplayed().getUnclippedBoundsInRoot()
        val expenseBounds = composeTestRule.onNodeWithTag("quick_add_expense").assertIsDisplayed().getUnclippedBoundsInRoot()
        val propertyBounds = composeTestRule.onNodeWithTag("quick_add_property").assertIsDisplayed().getUnclippedBoundsInRoot()
        val tenantBounds = composeTestRule.onNodeWithTag("quick_add_tenant").assertIsDisplayed().getUnclippedBoundsInRoot()
        val taskBounds = composeTestRule.onNodeWithTag("quick_add_task").assertIsDisplayed().getUnclippedBoundsInRoot()

        // Top 2 tiles sit side-by-side at aligned vertical bounds, above the 3 ordered portfolio/operation rows
        assertEquals(paymentBounds.top.value, expenseBounds.top.value, 2f)
        assertEquals(paymentBounds.bottom.value, expenseBounds.bottom.value, 2f)
        assertTrue(paymentBounds.bottom < propertyBounds.top)
        assertTrue(propertyBounds.bottom < tenantBounds.top)
        assertTrue(tenantBounds.bottom < taskBounds.top)

        // Test every shortcut dismisses sheet and triggers its callback
        val shortcuts = listOf(
            "quick_add_payment" to "payment",
            "quick_add_expense" to "expense",
            "quick_add_property" to "property",
            "quick_add_tenant" to "tenant",
            "quick_add_task" to "task"
        )
        shortcuts.forEach { (tag, expectedAction) ->
            showSheet = true
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(tag).performClick()
            composeTestRule.waitForIdle()
            assertFalse("Sheet should dismiss after selecting $tag", showSheet)
            assertEquals(expectedAction, triggeredActions.last())
        }

        assertEquals(listOf("payment", "expense", "property", "tenant", "task"), triggeredActions)
    }

    @Test
    fun `Scaffold primary content extends behind EmeraldBottomBar cutout without rectangular gap`() {
        var capturedClearance = 0.dp

        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = AppThemePreset.EMERALD_ESTATE, themeMode = ThemeMode.LIGHT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("root_container")
                ) {
                    Scaffold(
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            Box(modifier = Modifier.testTag("bottom_bar_host")) {
                                EmeraldBottomBar(
                                    currentRoute = NavRoutes.DASHBOARD,
                                    onNavigate = {},
                                    onCenterFabClick = {}
                                )
                            }
                        }
                    ) { innerPadding ->
                        val topPadding = innerPadding.calculateTopPadding()
                        val clearance = innerPadding.calculateBottomPadding()
                        capturedClearance = clearance
                        CompositionLocalProvider(LocalBottomBarClearance provides clearance) {
                            val bottomClearance = LocalBottomBarClearance.current
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = topPadding)
                                    .testTag("primary_scroll_content"),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    top = 16.dp,
                                    end = 16.dp,
                                    bottom = 16.dp + bottomClearance
                                )
                            ) {
                                items(20) { index ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        Text("Item $index")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        val rootBounds = composeTestRule.onNodeWithTag("root_container").getUnclippedBoundsInRoot()
        val contentBounds = composeTestRule.onNodeWithTag("primary_scroll_content").getUnclippedBoundsInRoot()
        val bottomBarBounds = composeTestRule.onNodeWithTag("bottom_bar_host").getUnclippedBoundsInRoot()
        val floatingSurfaceBounds = composeTestRule.onNodeWithTag("floating_bottom_bar_surface").getUnclippedBoundsInRoot()

        assertTrue("Bottom bar clearance should exceed 80dp", capturedClearance >= 80.dp)
        assertTrue(
            "Floating bottom bar should be inset horizontally from screen edges",
            floatingSurfaceBounds.left > rootBounds.left + 12.dp &&
                floatingSurfaceBounds.right < rootBounds.right - 12.dp
        )
        assertTrue(
            "Floating bottom bar should float above the bottom edge of the root container",
            floatingSurfaceBounds.bottom < rootBounds.bottom - 4.dp
        )
        assertEquals(
            "Primary scroll container must extend behind the bottom bar all the way to root bottom",
            rootBounds.bottom.value,
            contentBounds.bottom.value,
            1f
        )
        assertTrue(
            "Content viewport must overlap behind bottom bar cutout top edge",
            contentBounds.bottom > bottomBarBounds.top
        )
    }
}
