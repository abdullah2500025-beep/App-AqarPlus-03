package com.example

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.CompanySettings
import com.example.data.local.DashboardQuickShortcut
import com.example.data.local.PropertyCardColor
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppPalette
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.paletteForPreset
import com.example.ui.theme.paletteFromDynamicColorScheme
import com.example.ui.theme.resolvePropertyCardColors
import com.example.ui.theme.wcagContrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h800dp")
class ThemeContrastAndCustomizationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun assertPaletteContrast(label: String, palette: AppPalette) {
        fun check(pairName: String, fg: Color, bg: Color, minRatio: Double = 4.5) {
            val ratio = wcagContrastRatio(fg, bg)
            assertTrue(
                "$label [$pairName] contrast ratio $ratio is below $minRatio",
                ratio >= minRatio
            )
        }

        check("textPrimary on surface", palette.textPrimary, palette.surface)
        check("textPrimary on canvasBg", palette.textPrimary, palette.canvasBg)
        check("textMuted on surface", palette.textMuted, palette.surface)
        check("textMuted on canvasBg", palette.textMuted, palette.canvasBg)
        check("textMuted on surfaceSubtle", palette.textMuted, palette.surfaceSubtle)

        check("primaryAccent on surface", palette.primaryAccent, palette.surface)
        check("primaryAccent on canvasBg", palette.primaryAccent, palette.canvasBg)
        check("primaryAccent on surfaceSubtle", palette.primaryAccent, palette.surfaceSubtle)

        check("secondaryAccent on surface", palette.secondaryAccent, palette.surface)
        check("secondaryAccent on canvasBg", palette.secondaryAccent, palette.canvasBg)
        check("secondaryAccent on surfaceSubtle", palette.secondaryAccent, palette.surfaceSubtle)

        check("tertiary on surface", palette.tertiary, palette.surface)
        check("tertiary on canvasBg", palette.tertiary, palette.canvasBg)

        check("error on surface", palette.error, palette.surface)
        check("error on canvasBg", palette.error, palette.canvasBg)
        check("error on errorContainer", palette.error, palette.errorContainer)

        check("successText on successBg", palette.successText, palette.successBg)
        check("amberText on amberBackground", palette.amberText, palette.amberBackground)

        check("onPrimary on primary", palette.onPrimary, palette.primary)
        check("onSecondary on secondary", palette.onSecondary, palette.secondary)
        check("onError on error", palette.onError, palette.error)
        check("onHero on heroGradientStart", palette.onHero, palette.heroGradientStart)
        check("onHero on heroGradientEnd", palette.onHero, palette.heroGradientEnd)
    }

    @Test
    fun `all preset palettes in light and dark modes meet WCAG AA text and accent contrast`() {
        AppThemePreset.entries.forEach { preset ->
            listOf(false, true).forEach { isDark ->
                val palette = paletteForPreset(preset, isDark)
                assertPaletteContrast("${preset.name}(dark=$isDark)", palette)

                PropertyCardColor.entries.forEach { cardColor ->
                    val cardColors = resolvePropertyCardColors(cardColor, palette)
                    val accentRatio = wcagContrastRatio(cardColors.accent, cardColors.container)
                    val titleRatio = wcagContrastRatio(palette.textPrimary, cardColors.container)
                    assertTrue(
                        "${preset.name}(dark=$isDark) card ${cardColor.name} accent contrast $accentRatio < 4.5",
                        accentRatio >= 4.5
                    )
                    assertTrue(
                        "${preset.name}(dark=$isDark) card ${cardColor.name} textPrimary contrast $titleRatio < 4.5",
                        titleRatio >= 4.5
                    )
                }
            }
        }
    }

    @Test
    fun `dynamic color palette adaptation enforces WCAG AA contrast even for low-contrast schemes`() {
        val trickyLightScheme = lightColorScheme(
            primary = Color(0xFF9BE8B0),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFFA7C7E7),
            onSecondary = Color(0xFFFFFFFF),
            tertiary = Color(0xFFFDE68A),
            surface = Color(0xFFFFFBFE),
            onSurface = Color(0xFF1C1B1F),
            surfaceVariant = Color(0xFFE7E0EC),
            onSurfaceVariant = Color(0xFF9CA3AF),
            background = Color(0xFFFFFBFE),
            error = Color(0xFFFCA5A5),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFEE2E2)
        )
        val trickyDarkScheme = darkColorScheme(
            primary = Color(0xFF065F46),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF1E3A8A),
            onSecondary = Color(0xFFFFFFFF),
            tertiary = Color(0xFF92400E),
            surface = Color(0xFF141218),
            onSurface = Color(0xFFE6E1E5),
            surfaceVariant = Color(0xFF49454F),
            onSurfaceVariant = Color(0xFF6B7280),
            background = Color(0xFF141218),
            error = Color(0xFF991B1B),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFF5C1519)
        )

        assertPaletteContrast("DynamicLightTricky", paletteFromDynamicColorScheme(trickyLightScheme, isDark = false))
        assertPaletteContrast("DynamicDarkTricky", paletteFromDynamicColorScheme(trickyDarkScheme, isDark = true))
    }

    @Test
    fun `currency displays only symbol without ISO code across Dashboard More and Settings`() {
        val settings = CompanySettings(
            officeName = "مكتب النخبة",
            countryCode = "SA",
            currencyCode = "SAR",
            currencySymbol = "ر.س"
        )
        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = settings,
            metrics = DashboardMetrics(
                totalCollected = 15000.0,
                monthlyCollected = 5000.0,
                totalPending = 2000.0,
                expectedTotalCollections = 2000.0
            )
        )

        var screenMode by mutableStateOf("DASHBOARD")

        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = AppThemePreset.EMERALD_ESTATE, themeMode = ThemeMode.LIGHT) {
                when (screenMode) {
                    "DASHBOARD" -> DashboardScreen(
                        uiState = uiState,
                        onAddTenantClick = {},
                        onAddPaymentClick = {},
                        onOpenFinancials = {},
                        onOpenProperties = {},
                        onExportPdf = {},
                        onExportExcel = {}
                    )
                    "MORE" -> MoreScreen(
                        uiState = uiState,
                        onOpenSettings = {},
                        onOpenCompanyInfo = {},
                        onOpenExpectedCollections = {},
                        onOpenTenants = {},
                        onOpenContractsArchive = {},
                        onOpenReports = {},
                        onOpenMarketing = {},
                        onOpenCommunicationTemplates = {},
                        onOpenCalendarTasks = {},
                        onOpenBackup = {},
                        onOpenUserAccounts = {},
                        onOpenAboutApp = {},
                        onLockApp = {}
                    )
                    "SETTINGS" -> SettingsScreen(
                        settings = settings,
                        onSavePreferences = { _, _, _, _, _, _ -> },
                        onSelectFont = {},
                        onImportCustomFont = {},
                        onRemoveCustomFont = {},
                        onUpdatePinSecurity = { _, _ -> },
                        onLockNow = {},
                        onLoadDemoData = {},
                        onClearAllData = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_currency_badge").assertIsDisplayed().assertTextEquals("ر.س")
        assertEquals(0, composeTestRule.onAllNodesWithText("SAR", substring = true).fetchSemanticsNodes().size)

        screenMode = "MORE"
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithText("SAR", substring = true).fetchSemanticsNodes().size)
        assertTrue(composeTestRule.onAllNodesWithText("ر.س", substring = true).fetchSemanticsNodes().isNotEmpty())

        screenMode = "SETTINGS"
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_currency_dropdown").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("SAR", substring = true).fetchSemanticsNodes().size)
        assertTrue(composeTestRule.onAllNodesWithText("ر.س", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `MoreScreen customizes 4 dashboard quick shortcuts and DashboardScreen renders updated shortcuts`() {
        var currentSettings by mutableStateOf(
            CompanySettings(dashboardQuickShortcuts = DashboardQuickShortcut.DEFAULT_KEYS)
        )
        var capturedSavedShortcuts: List<String>? = null
        var propertyShortcutClicked = false
        var leadShortcutClicked = false
        var activeTab by mutableStateOf("MORE")

        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = AppThemePreset.ROYAL_NAVY, themeMode = ThemeMode.DARK) {
                val state = MainUiState(
                    isReady = true,
                    isUnlocked = true,
                    settings = currentSettings
                )
                if (activeTab == "MORE") {
                    MoreScreen(
                        uiState = state,
                        onOpenSettings = {},
                        onOpenCompanyInfo = {},
                        onOpenExpectedCollections = {},
                        onOpenTenants = {},
                        onOpenContractsArchive = {},
                        onOpenReports = {},
                        onOpenMarketing = {},
                        onOpenCommunicationTemplates = {},
                        onOpenCalendarTasks = {},
                        onOpenBackup = {},
                        onOpenUserAccounts = {},
                        onOpenAboutApp = {},
                        onLockApp = {},
                        onUpdateDashboardQuickShortcuts = { updated ->
                            capturedSavedShortcuts = updated
                            currentSettings = currentSettings.copy(dashboardQuickShortcuts = updated)
                        }
                    )
                } else {
                    DashboardScreen(
                        uiState = state,
                        onAddTenantClick = {},
                        onAddPaymentClick = {},
                        onAddMaintenanceClick = {},
                        onAddTaskClick = {},
                        onAddPropertyClick = { propertyShortcutClicked = true },
                        onAddLeadClick = { leadShortcutClicked = true },
                        onOpenFinancials = {},
                        onOpenProperties = {},
                        onExportPdf = {},
                        onExportExcel = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("more_customize_quick_shortcuts"))
        composeTestRule.onNodeWithTag("more_customize_quick_shortcuts").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("quick_shortcuts_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_quick_shortcuts_button").assertIsEnabled()

        // Deselect 2 default items -> Save becomes disabled until 4 are chosen
        composeTestRule.onNodeWithTag("shortcut_option_ADD_PAYMENT").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("shortcut_option_ADD_TASK").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_quick_shortcuts_button").assertIsNotEnabled()

        // Select ADD_PROPERTY and ADD_LEAD -> Save becomes enabled with 4 shortcuts
        composeTestRule.onNodeWithTag("shortcut_option_ADD_PROPERTY").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("shortcut_option_ADD_LEAD").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_quick_shortcuts_button").performScrollTo().assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf("ADD_TENANT", "ADD_MAINTENANCE", "ADD_PROPERTY", "ADD_LEAD"),
            capturedSavedShortcuts
        )

        // Switch to Dashboard and verify the customized 4 shortcuts appear and trigger actions
        activeTab = "DASHBOARD"
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("dash_add_tenant"))
        composeTestRule.onNodeWithTag("dash_add_tenant").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("dash_add_maintenance"))
        composeTestRule.onNodeWithTag("dash_add_maintenance").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("dash_add_property"))
        composeTestRule.onNodeWithTag("dash_add_property").assertIsDisplayed().performClick()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("dash_add_lead"))
        composeTestRule.onNodeWithTag("dash_add_lead").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(propertyShortcutClicked)
        assertTrue(leadShortcutClicked)
    }
}
