package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.FormDraftEntity
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TemplateCategory
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserRole
import com.example.forms.FormType
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.screens.AboutSupportScreen
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.CalendarTasksScreen
import com.example.ui.screens.CommunicationTemplatesScreen
import com.example.ui.screens.CompanyInfoScreen
import com.example.ui.screens.DraftsScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UserAccountScreen
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ThemeMode
import com.example.utils.BackupSizeEstimate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class MoreSectionReorganizationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun buildUiState(
        language: String = "ar",
        pinEnabled: Boolean = true,
        lastBackupMillis: Long = 0L
    ): MainUiState {
        val sampleUser = UserAccountEntity(
            id = 1L,
            fullName = if (language == "en") "Abdullah" else "عبدالله",
            phone = "0500000001",
            email = "owner@aqarplus.test",
            role = UserRole.OWNER.name,
            pinCode = if (pinEnabled) "1234" else "",
            isCurrent = true
        )
        val sampleTask = TaskEventEntity(
            id = 11L,
            title = if (language == "en") "Inspect Unit 202" else "معاينة شقة 202",
            category = TaskCategory.MAINTENANCE.name,
            dueDateMillis = System.currentTimeMillis() + 86_400_000L
        )
        val sampleTemplate = CommunicationTemplateEntity(
            id = 21L,
            title = if (language == "en") "Rent Reminder" else "تذكير سداد",
            category = TemplateCategory.RENT_REMINDER.name,
            body = if (language == "en") "Hello {name}" else "مرحباً {الاسم}"
        )
        val sampleDraft = FormDraftEntity(
            id = 31L,
            draftUuid = "draft-uuid-31",
            formType = FormType.PROPERTY.name,
            displayTitle = if (language == "en") "Al Nakheel Tower" else "برج النخيل"
        )
        return MainUiState(
            settings = CompanySettings(
                officeName = if (language == "en") "Aqar Elite Office" else "مكتب نخبة العقار",
                ownerName = if (language == "en") "Abdullah" else "عبدالله",
                languageCode = language,
                currencySymbol = if (language == "en") "SAR" else "ر.س",
                pinEnabled = pinEnabled,
                pinCode = if (pinEnabled) "1234" else "",
                lastBackupMillis = lastBackupMillis
            ),
            metrics = DashboardMetrics(
                totalProperties = 4,
                totalUnits = 16,
                occupiedUnits = 12,
                vacantUnits = 4,
                activeTenantsCount = 12,
                overduePaymentsCount = 2,
                expiringSoonContractsCount = 1,
                expectedTotalCollections = 48000.0
            ),
            userAccounts = listOf(sampleUser),
            tasks = listOf(sampleTask),
            communicationTemplates = listOf(sampleTemplate),
            activeDrafts = listOf(sampleDraft)
        )
    }

    private fun scrollToTag(tag: String) {
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag(tag))
        composeTestRule.waitForIdle()
    }

    private fun boundsOf(tag: String): Rect {
        val node: SemanticsNode = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()
        return node.boundsInRoot
    }

    private fun assertNoOverlap(a: Rect, b: Rect, label: String) {
        val horizontalOverlap = a.left < b.right - 1f && a.right > b.left + 1f
        val verticalOverlap = a.top < b.bottom - 1f && a.bottom > b.top + 1f
        assertFalse("Unexpected bounds overlap for $label: $a vs $b", horizontalOverlap && verticalOverlap)
    }

    @Test
    fun `more workspace hub displays all destinations cleanly and invokes every action callback`() {
        val clicked = mutableListOf<String>()

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                MoreScreen(
                    uiState = buildUiState(language = "ar", pinEnabled = true),
                    onOpenSettings = { clicked += "settings" },
                    onOpenCompanyInfo = { clicked += "company" },
                    onOpenExpectedCollections = { clicked += "expected" },
                    onOpenTenants = { clicked += "tenants" },
                    onOpenContractsArchive = { clicked += "archive" },
                    onOpenReports = { clicked += "reports" },
                    onOpenMarketing = { clicked += "marketing" },
                    onOpenCommunicationTemplates = { clicked += "templates" },
                    onOpenCalendarTasks = { clicked += "calendar" },
                    onOpenBackup = { clicked += "backup" },
                    onOpenUserAccounts = { clicked += "accounts" },
                    onOpenAboutApp = { clicked += "about" },
                    onLockApp = { clicked += "lock" },
                    onOpenDrafts = { clicked += "drafts" },
                    onUpdateDashboardQuickShortcuts = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        val expectedClickTargets = listOf(
            "more_company_banner" to "company",
            "more_drafts" to "drafts",
            "more_expected_collections" to "expected",
            "more_tenants" to "tenants",
            "more_contracts_archive" to "archive",
            "more_reports" to "reports",
            "more_marketing" to "marketing",
            "more_communication_templates" to "templates",
            "more_calendar_tasks" to "calendar",
            "more_company_info" to "company",
            "more_app_settings" to "settings",
            "more_backup" to "backup",
            "more_user_accounts" to "accounts",
            "more_about_app" to "about",
            "more_lock_app" to "lock"
        )

        expectedClickTargets.forEach { (tag, key) ->
            scrollToTag(tag)
            composeTestRule.onAllNodesWithTag(tag).assertCountEquals(1)
            composeTestRule.onNodeWithTag(tag).performClick()
            composeTestRule.waitForIdle()
            assertTrue("Expected callback '$key' to fire for '$tag'", key in clicked)
        }

        // Quick shortcuts sheet launch & save
        scrollToTag("more_customize_quick_shortcuts")
        composeTestRule.onNodeWithTag("more_customize_quick_shortcuts").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_shortcuts_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_quick_shortcuts_button").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `more hub cards avoid overlap, respect lock visibility, and reset scroll cleanly`() {
        var resetTick by mutableIntStateOf(0)
        var pinEnabled by mutableStateOf(false)
        var minTouchPx = 0f

        composeTestRule.setContent {
            minTouchPx = with(LocalDensity.current) { 48.dp.toPx() }
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                MoreScreen(
                    uiState = buildUiState(language = "ar", pinEnabled = pinEnabled),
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
                    resetTick = resetTick
                )
            }
        }

        composeTestRule.waitForIdle()

        // Lock row must be hidden when pinEnabled = false
        assertEquals(0, composeTestRule.onAllNodesWithTag("more_lock_app").fetchSemanticsNodes().size)
        pinEnabled = true
        composeTestRule.waitForIdle()
        scrollToTag("more_lock_app")
        composeTestRule.onNodeWithTag("more_lock_app").assertIsDisplayed()

        // Cards are non-overlapping and meet minimum 48dp touch height
        resetTick += 1
        composeTestRule.waitForIdle()
        scrollToTag("more_tenants")
        val draftsRect = boundsOf("more_drafts")
        val expectedRect = boundsOf("more_expected_collections")
        val tenantsRect = boundsOf("more_tenants")
        assertNoOverlap(draftsRect, expectedRect, "Drafts vs Expected")
        assertNoOverlap(expectedRect, tenantsRect, "Expected vs Tenants")
        assertTrue(draftsRect.height >= minTouchPx)
        assertTrue(expectedRect.height >= minTouchPx)
        assertTrue(tenantsRect.height >= minTouchPx)

        // Scroll deep down hides banner, resetTick returns to top banner
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(10)
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("more_company_banner").fetchSemanticsNodes().isEmpty())
        resetTick += 1
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_company_banner").assertIsDisplayed()
    }

    @Test
    fun `all 4 themes, dark and light modes, RTL and LTR, and compact vs tablet widths render without issues`() {
        var preset by mutableStateOf(AppThemePreset.EMERALD_ESTATE)
        var mode by mutableStateOf(ThemeMode.LIGHT)
        var lang by mutableStateOf("ar")
        var widthDp by mutableStateOf(412.dp)
        var measuredDirection: LayoutDirection? = null

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = preset,
                themeMode = mode,
                languageCode = lang
            ) {
                measuredDirection = LocalLayoutDirection.current
                Box(modifier = Modifier.width(widthDp).fillMaxHeight()) {
                    MoreScreen(
                        uiState = buildUiState(language = lang, pinEnabled = true, lastBackupMillis = 1730000000000L),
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
                }
            }
        }

        AppThemePreset.entries.forEach { currentPreset ->
            listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { currentMode ->
                preset = currentPreset
                mode = currentMode
                lang = "ar"
                widthDp = 360.dp
                composeTestRule.waitForIdle()
                assertEquals(LayoutDirection.Rtl, measuredDirection)
                composeTestRule.onNodeWithTag("more_company_banner").assertIsDisplayed()
                scrollToTag("more_about_app")
                composeTestRule.onNodeWithTag("more_about_app").assertIsDisplayed()
                scrollToTag("more_company_banner")
            }
        }

        lang = "en"
        mode = ThemeMode.DARK
        preset = AppThemePreset.ROYAL_NAVY
        widthDp = 840.dp
        composeTestRule.waitForIdle()
        assertEquals(LayoutDirection.Ltr, measuredDirection)
        composeTestRule.onNodeWithTag("more_company_banner").assertIsDisplayed()
        scrollToTag("more_backup")
        composeTestRule.onNodeWithTag("more_backup").assertIsDisplayed()
    }

    @Test
    fun `SettingsScreen renders themes, receipt studio, PIN lock, and storage controls accessibly`() {
        var savedCustomSettings: CompanySettings? = null
        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                SettingsScreen(
                    settings = buildUiState(language = "ar").settings,
                    onSavePreferences = { _, _, _, _, _, _ -> },
                    onSelectFont = {},
                    onImportCustomFont = {},
                    onRemoveCustomFont = {},
                    onUpdatePinSecurity = { _, _ -> },
                    onLockNow = {},
                    onLoadDemoData = {},
                    onClearAllData = {},
                    onSaveFullReceiptCustomization = { savedCustomSettings = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        scrollToTag("settings_theme_EMERALD_ESTATE")
        composeTestRule.onNodeWithTag("settings_theme_EMERALD_ESTATE").assertIsDisplayed()

        // Expand Receipt & Report Studio and save customization
        scrollToTag("settings_receipt_studio_toggle")
        composeTestRule.onNodeWithTag("settings_receipt_studio_toggle").performClick()
        composeTestRule.waitForIdle()
        scrollToTag("receipt_customization_studio_card")
        composeTestRule.onNodeWithTag("receipt_customization_studio_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_receipt_customization_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(savedCustomSettings != null)

        // Verify PIN input and Storage card remain accessible
        scrollToTag("settings_pin_input")
        composeTestRule.onNodeWithTag("settings_pin_input").assertIsDisplayed()
        scrollToTag("settings_storage_dashboard_card")
        composeTestRule.onNodeWithTag("settings_storage_dashboard_card").assertIsDisplayed()
    }

    @Test
    fun `CompanyInfoScreen and BackupScreen render and handle receipt studio and backup actions`() {
        var savedFull: CompanySettings? = null
        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EXECUTIVE_GOLD,
                themeMode = ThemeMode.DARK,
                languageCode = "en"
            ) {
                CompanyInfoScreen(
                    settings = buildUiState(language = "en").settings,
                    onSaveCompanyInfo = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSaveLeadRoutingSettings = { _, _ -> },
                    onSaveReceiptAndReportPrefs = { _, _, _, _, _, _, _, _, _ -> },
                    onUploadLogo = {},
                    onRemoveLogo = {},
                    onSaveFullReceiptCustomization = { savedFull = it },
                    onRestoreDefaultReceiptSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        scrollToTag("upload_company_logo_button")
        composeTestRule.onNodeWithTag("upload_company_logo_button").assertIsDisplayed()
        scrollToTag("company_receipt_studio_card")
        composeTestRule.onNodeWithTag("company_receipt_studio_card").performClick()
        composeTestRule.waitForIdle()
        scrollToTag("receipt_customization_studio_card")
        composeTestRule.onNodeWithTag("receipt_customization_studio_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_receipt_customization_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(savedFull != null)
    }

    @Test
    fun `redeveloped BackupScreen renders smart estimate, encryption toggle, export buttons, and To Do card`() {
        val estimate = BackupSizeEstimate(
            totalRecordsCount = 24,
            referencedFilesCount = 4,
            uniqueFilesCount = 3,
            duplicateFilesCount = 1,
            missingFilesCount = 0,
            rawJsonBytes = 40_000L,
            rawMediaBytes = 120_000L,
            duplicateSavedBytes = 20_000L,
            estimatedJsonCompressedBytes = 12_000L,
            estimatedMediaArchiveBytes = 80_000L,
            estimatedTotalArchiveBytes = 92_000L,
            estimatedSavingsBytes = 68_000L,
            estimatedSavingsPercent = 42.5,
            recommendedSplitArchive = false
        )

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.ROYAL_NAVY,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                BackupScreen(
                    uiState = buildUiState(language = "ar", lastBackupMillis = 1730000000000L),
                    onExportBackupToUri = {},
                    onShareBackupToGoogleDrive = {},
                    onRestoreBackupFromUri = {},
                    backupSizeEstimate = estimate
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("backup_size_estimate_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("backup_encrypt_switch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("backup_encrypt_passphrase_input").assertIsDisplayed()

        scrollToTag("backup_to_device_button")
        composeTestRule.onNodeWithTag("backup_to_device_button").assertIsDisplayed()
        scrollToTag("backup_to_drive_button")
        composeTestRule.onNodeWithTag("backup_to_drive_button").assertIsDisplayed()
        scrollToTag("restore_backup_button")
        composeTestRule.onNodeWithTag("restore_backup_button").assertIsDisplayed()
        scrollToTag("ms_todo_backup_card")
        composeTestRule.onNodeWithTag("ms_todo_backup_card").assertIsDisplayed()
    }

    @Test
    fun `UserAccountScreen and AboutSupportScreen render inset groups and forms cleanly`() {
        var screen by mutableStateOf("users")

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                if (screen == "users") {
                    UserAccountScreen(
                        uiState = buildUiState(language = "ar"),
                        onSaveUserAccount = { _, _ -> },
                        onSwitchActiveUser = {},
                        onDeleteUserAccount = {}
                    )
                } else {
                    AboutSupportScreen(
                        uiState = buildUiState(language = "ar"),
                        onOpenUserAccounts = {},
                        onDeleteAllConfirmed = {},
                        onLogout = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("register_new_user_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("user_full_name_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_user_account_button").assertIsDisplayed()

        screen = "about"
        composeTestRule.waitForIdle()
        scrollToTag("about_support_help")
        composeTestRule.onNodeWithTag("about_support_help").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("تخصيص الإيصال والتقارير", substring = true).assertIsDisplayed()
        scrollToTag("about_logout_button")
        composeTestRule.onNodeWithTag("about_logout_button").assertIsDisplayed()
        scrollToTag("about_delete_all_button")
        composeTestRule.onNodeWithTag("about_delete_all_button").assertIsDisplayed()
    }

    @Test
    fun `CalendarTasksScreen, CommunicationTemplatesScreen, and DraftsScreen render and act cleanly`() {
        var screen by mutableStateOf("calendar")

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.MODERN_PLUM,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                val state = buildUiState(language = "ar")
                when (screen) {
                    "calendar" -> CalendarTasksScreen(
                        uiState = state,
                        onSaveTask = {},
                        onToggleTask = {},
                        onDeleteTask = {}
                    )
                    "templates" -> CommunicationTemplatesScreen(
                        uiState = state,
                        onSaveTemplate = {},
                        onDeleteTemplate = {}
                    )
                    else -> DraftsScreen(
                        drafts = state.activeDrafts,
                        onResumeDraft = {},
                        onDeleteDraft = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_calendar_task_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("calendar_month_grid").assertIsDisplayed()
        scrollToTag("sync_task_google_calendar_11")
        composeTestRule.onNodeWithTag("sync_task_google_calendar_11").assertIsDisplayed()

        screen = "templates"
        composeTestRule.waitForIdle()
        scrollToTag("add_template_button")
        composeTestRule.onNodeWithTag("add_template_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("تذكير سداد").performScrollTo().assertIsDisplayed()

        screen = "drafts"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drafts_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("draft_card_31").assertIsDisplayed()
        composeTestRule.onNodeWithTag("resume_draft_31").assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_draft_31").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_delete_draft_button").assertIsDisplayed()
    }
}
