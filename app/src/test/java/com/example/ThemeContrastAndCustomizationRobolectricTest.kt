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
import androidx.compose.ui.test.onNodeWithText
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppFontOption
import com.example.data.local.AppFontScaleOption
import com.example.data.local.AvailableCurrencies
import com.example.data.local.CompanySettings
import com.example.data.local.DashboardQuickShortcut
import com.example.data.local.MAX_APP_FONT_SCALE
import com.example.data.local.MIN_APP_FONT_SCALE
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.normalizeAppFontScale
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import androidx.compose.ui.unit.sp
import java.util.Calendar
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AlmaraiFontFamily
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.AppPalette
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ReadexProFontFamily
import com.example.ui.theme.SaudiFontFamily
import com.example.ui.theme.SaudiRiyalFontSupport
import com.example.ui.theme.TajawalFontFamily
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.fontFamilyForOption
import com.example.ui.theme.paletteForPreset
import com.example.ui.theme.paletteFromDynamicColorScheme
import com.example.ui.theme.resolvePropertyCardColors
import com.example.ui.theme.typographyForAppFont
import com.example.ui.theme.wcagContrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
        composeTestRule.onNodeWithTag("hero_currency_badge")
            .assertIsDisplayed()
            .assertTextEquals(SaudiRiyalFontSupport.SYMBOL_STRING)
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
        composeTestRule.onNodeWithTag("settings_currency_chip_saudi_riyal_new").performScrollTo().assertIsDisplayed()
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

    @Test
    fun `HeroFinancialOverviewCard toggles monthly and yearly views while preserving data and actions`() {
        val cal = Calendar.getInstance()
        val nowMillis = cal.timeInMillis
        val currentYear = cal.get(Calendar.YEAR)

        val payments = listOf(
            PaymentEntity(
                id = 1,
                receiptNumber = "REC-101",
                tenantNameSnapshot = "أحمد",
                amount = 2125.0,
                dueDateMillis = nowMillis,
                paidDateMillis = nowMillis,
                status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 2,
                receiptNumber = "REC-102",
                tenantNameSnapshot = "سالم",
                amount = 63900.0,
                dueDateMillis = nowMillis,
                paidDateMillis = nowMillis,
                status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 3,
                receiptNumber = "REC-103",
                tenantNameSnapshot = "خالد",
                amount = 8200.0,
                dueDateMillis = nowMillis,
                status = PaymentStatus.PENDING.name
            )
        )

        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(currencySymbol = "ر.س", languageCode = "ar"),
            payments = payments,
            metrics = DashboardMetrics(
                totalCollected = 66025.0,
                monthlyCollected = 2125.0,
                totalPending = 8200.0,
                expectedTotalCollections = 8200.0
            )
        )

        var financialsClicked = false
        var activeLanguage by mutableStateOf("ar")

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = activeLanguage
            ) {
                DashboardScreen(
                    uiState = uiState,
                    onAddTenantClick = {},
                    onAddPaymentClick = {},
                    onOpenFinancials = { financialsClicked = true },
                    onOpenProperties = {},
                    onExportPdf = {},
                    onExportExcel = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_currency_badge")
            .assertIsDisplayed()
            .assertTextEquals(SaudiRiyalFontSupport.SYMBOL_STRING)
        composeTestRule.onNodeWithTag("hero_progress_percentage").assertIsDisplayed().assertTextEquals("89%")
        composeTestRule.onNodeWithText("نسبة التحصيل الشهري").assertIsDisplayed()
        composeTestRule.onNodeWithText("تحصيل هذا الشهر").assertIsDisplayed()

        // Switch to Yearly
        composeTestRule.onNodeWithTag("hero_period_yearly").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("نسبة التحصيل السنوي").assertIsDisplayed()
        composeTestRule.onNodeWithText("تحصيل هذا العام").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hero_period_date_label").assertIsDisplayed()
        composeTestRule.onNodeWithText("العام الحالي، $currentYear").assertIsDisplayed()

        // Switch back to Monthly
        composeTestRule.onNodeWithTag("hero_period_monthly").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("نسبة التحصيل الشهري").assertIsDisplayed()

        // Verify English localization on Hero Card
        activeLanguage = "en"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Total Collected Income").assertIsDisplayed()
        composeTestRule.onNodeWithText("Monthly Collection Rate").assertIsDisplayed()

        // Verify footer click action remains intact
        composeTestRule.onNodeWithTag("hero_view_financials").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(financialsClicked)
    }

    @Test
    fun `saudi font appears in SettingsScreen and all 15 Material 3 typography slots apply active font with Arabic glyphs`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        // Verify all 6 bundled font resources load offline and map to expected families
        val expectedFamilies = mapOf(
            AppFontOption.CAIRO to Pair(CairoFontFamily, R.font.cairo),
            AppFontOption.TAJAWAL to Pair(TajawalFontFamily, R.font.tajawal),
            AppFontOption.ALMARAI to Pair(AlmaraiFontFamily, R.font.almarai),
            AppFontOption.READEX_PRO to Pair(ReadexProFontFamily, R.font.readex_pro),
            AppFontOption.AMIRI to Pair(AmiriFontFamily, R.font.amiri),
            AppFontOption.SAUDI to Pair(SaudiFontFamily, R.font.saudi)
        )

        expectedFamilies.forEach { (option, pair) ->
            val (family, resId) = pair
            assertEquals(family, fontFamilyForOption(option.key))
            val tf = ResourcesCompat.getFont(context, resId)
            assertNotNull("Bundled font failed to load for ${option.key}", tf)

            // Verify every single Material 3 typography role uses the active family
            val typo = typographyForAppFont(option.key)
            val allStyles = listOf(
                typo.displayLarge, typo.displayMedium, typo.displaySmall,
                typo.headlineLarge, typo.headlineMedium, typo.headlineSmall,
                typo.titleLarge, typo.titleMedium, typo.titleSmall,
                typo.bodyLarge, typo.bodyMedium, typo.bodySmall,
                typo.labelLarge, typo.labelMedium, typo.labelSmall
            )
            allStyles.forEach { style ->
                assertEquals("Font mismatch in typography role for ${option.key}", family, style.fontFamily)
            }
        }

        // Verify SettingsScreen lists Saudi Font and selecting it invokes onSelectFont("SAUDI")
        var selectedFontKey by mutableStateOf(AppFontOption.CAIRO.key)
        composeTestRule.setContent {
            EmeraldEstateTheme(appFontKey = selectedFontKey) {
                SettingsScreen(
                    settings = CompanySettings(appFontKey = selectedFontKey),
                    onSavePreferences = { _, _, _, _, _, _ -> },
                    onSelectFont = { selectedFontKey = it },
                    onImportCustomFont = {},
                    onRemoveCustomFont = {},
                    onUpdatePinSecurity = { _, _ -> },
                    onLockNow = {},
                    onLoadDemoData = {},
                    onClearAllData = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("settings_font_SAUDI"))
        composeTestRule.onNodeWithTag("settings_font_SAUDI")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(AppFontOption.SAUDI.key, selectedFontKey)
        assertTrue(AppFontOption.SAUDI.arabicName.contains("Saudi-Riyal"))
        assertTrue(AvailableCurrencies.first().altSymbols.contains(SaudiRiyalFontSupport.SYMBOL_STRING))

        // Verify new Saudi Riyal currency chip renders and is selectable
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("settings_currency_chip_saudi_riyal_new"))
        composeTestRule.onNodeWithTag("settings_currency_chip_saudi_riyal_new")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `HeroFinancialOverviewCard renders cleanly across all theme presets in light and dark modes`() {
        var presetState by mutableStateOf(AppThemePreset.EMERALD_ESTATE)
        var modeState by mutableStateOf(ThemeMode.LIGHT)
        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(currencySymbol = "ر.س", languageCode = "ar"),
            metrics = DashboardMetrics(
                totalCollected = 52000.0,
                monthlyCollected = 12000.0,
                totalPending = 4000.0,
                expectedTotalCollections = 4000.0
            )
        )

        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = presetState, themeMode = modeState) {
                DashboardScreen(
                    uiState = uiState,
                    onAddTenantClick = {},
                    onAddPaymentClick = {},
                    onOpenFinancials = {},
                    onOpenProperties = {},
                    onExportPdf = {},
                    onExportExcel = {}
                )
            }
        }

        AppThemePreset.entries.forEach { preset ->
            listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
                presetState = preset
                modeState = mode
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("hero_currency_badge").assertIsDisplayed()
                composeTestRule.onNodeWithTag("hero_progress_percentage").assertIsDisplayed()
                composeTestRule.onNodeWithTag("hero_view_financials").assertIsDisplayed()
            }
        }
    }

    @Test
    fun `typography hierarchy is monotonic, arabic-safe, and scales cleanly with fontScale for built-in and custom fonts`() {
        // Verify bounds clamping
        assertEquals(MIN_APP_FONT_SCALE, normalizeAppFontScale(0.4f), 0.0001f)
        assertEquals(MAX_APP_FONT_SCALE, normalizeAppFontScale(2.5f), 0.0001f)
        assertEquals(1.0f, normalizeAppFontScale(Float.NaN), 0.0001f)

        AppFontOption.entries.forEach { option ->
            val arDefault = typographyForAppFont(option.key, fontScale = 1.0f, languageCode = "ar")
            val arLarge = typographyForAppFont(option.key, fontScale = AppFontScaleOption.MEDIUM_LARGE.scale, languageCode = "ar")
            val enDefault = typographyForAppFont(option.key, fontScale = 1.0f, languageCode = "en")

            val arTierOrder = listOf(
                arDefault.displayLarge,
                arDefault.displayMedium,
                arDefault.displaySmall,
                arDefault.headlineLarge,
                arDefault.headlineMedium,
                arDefault.headlineSmall,
                arDefault.titleLarge,
                arDefault.titleMedium,
                arDefault.bodyLarge,
                arDefault.titleSmall,
                arDefault.bodyMedium,
                arDefault.labelLarge,
                arDefault.bodySmall,
                arDefault.labelMedium,
                arDefault.labelSmall
            )
            // Monotonic descending visual hierarchy + comfortable lineHeight > fontSize
            for (i in 0 until arTierOrder.lastIndex) {
                assertTrue(
                    "Hierarchy broken at index $i for ${option.key}: ${arTierOrder[i].fontSize} vs ${arTierOrder[i + 1].fontSize}",
                    arTierOrder[i].fontSize.value >= arTierOrder[i + 1].fontSize.value
                )
            }
            assertTrue(arDefault.headlineSmall.fontSize.value > arDefault.titleLarge.fontSize.value)
            assertTrue(arDefault.displaySmall.fontSize.value > arDefault.headlineLarge.fontSize.value)

            arTierOrder.forEach { style ->
                assertTrue("lineHeight must exceed fontSize for ${option.key}", style.lineHeight.value > style.fontSize.value)
                assertEquals("Arabic letterSpacing must remain 0.sp for ${option.key}", 0f, style.letterSpacing.value, 0.001f)
            }

            // Scaled typography multiplies both fontSize and lineHeight cleanly
            assertTrue(arLarge.bodyLarge.fontSize.value > arDefault.bodyLarge.fontSize.value)
            assertTrue(arLarge.headlineMedium.lineHeight.value > arDefault.headlineMedium.lineHeight.value)
            assertTrue(enDefault.headlineMedium.fontSize.value > enDefault.bodyMedium.fontSize.value)
        }
    }

    @Test
    fun `SettingsScreen font size presets and live preview work for built-in and custom fonts and BackupManager persists fontScale`() {
        var fontKey by mutableStateOf(AppFontOption.CAIRO.key)
        var fontScale by mutableStateOf(1.0f)

        composeTestRule.setContent {
            EmeraldEstateTheme(appFontKey = fontKey, fontScale = fontScale) {
                SettingsScreen(
                    settings = CompanySettings(
                        appFontKey = fontKey,
                        customFontPath = "/nonexistent/custom.ttf",
                        customFontName = "MyCustomArabicFont",
                        fontScale = fontScale
                    ),
                    onSavePreferences = { _, _, _, _, _, _ -> },
                    onSelectFont = { fontKey = it },
                    onFontScaleChange = { fontScale = it },
                    onImportCustomFont = {},
                    onRemoveCustomFont = {},
                    onUpdatePinSecurity = { _, _ -> },
                    onLockNow = {},
                    onLoadDemoData = {},
                    onClearAllData = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("settings_font_scale_section"))
        composeTestRule.onNodeWithTag("settings_font_scale_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_font_scale_badge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_font_scale_slider").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_font_live_preview").performScrollTo().assertIsDisplayed()

        // Select 112% Large preset chip
        composeTestRule.onNodeWithTag("settings_font_scale_MEDIUM_LARGE")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppFontScaleOption.MEDIUM_LARGE.scale, fontScale, 0.001f)
        composeTestRule.onNodeWithText("112%").assertIsDisplayed()

        // Switch active font to CUSTOM and verify font scale control stays active & updates to Small
        composeTestRule.onNodeWithTag("settings_font_CUSTOM")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppFontOption.CUSTOM.key, fontKey)

        composeTestRule.onNodeWithTag("settings_font_scale_SMALL")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppFontScaleOption.SMALL.scale, fontScale, 0.001f)
        composeTestRule.onNodeWithText("88%").assertIsDisplayed()

        // Reset button restores 100%
        composeTestRule.onNodeWithTag("settings_font_scale_reset")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(1.0f, fontScale, 0.001f)

        // Verify BackupManager JSON round-trip preserves fontScale
        val snapshot = BackupSnapshot(
            exportedAtMillis = 123456L,
            settings = CompanySettings(appFontKey = "SAUDI", fontScale = 1.24f),
            properties = emptyList(),
            units = emptyList(),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )
        val encoded = BackupManager.encodeToJson(snapshot)
        val decoded = BackupManager.decodeFromJson(encoded)
        assertEquals("SAUDI", decoded.settings.appFontKey)
        assertEquals(1.24f, decoded.settings.fontScale, 0.001f)
    }
}
