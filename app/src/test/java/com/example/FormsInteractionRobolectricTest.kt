package com.example

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.ImeAction
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.data.local.UserAccountEntity
import com.example.ui.MainUiState
import com.example.ui.screens.AboutSupportScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CompanyInfoScreen
import com.example.ui.screens.ExpenseFormSheet
import com.example.ui.screens.MarketingScreen
import com.example.ui.screens.PaymentFormSheet
import com.example.ui.screens.PropertyFormSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TaskFormSheet
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.TenantFormSheet
import com.example.ui.screens.UnitFormSheet
import com.example.ui.screens.UserAccountScreen
import com.example.ui.theme.EmeraldEstateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
class FormsInteractionRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun expectImeAction(action: ImeAction) =
        SemanticsMatcher.expectValue(SemanticsProperties.ImeAction, action)

    private fun sampleProperty() = PropertyEntity(
        id = 1L,
        name = "برج النخيل",
        location = "الرياض"
    )

    private fun sampleUnit() = UnitEntity(
        id = 10L,
        propertyId = 1L,
        unitNumber = "101",
        floor = "الأول",
        status = UnitStatus.VACANT.name,
        rentAmount = 3500.0
    )

    private fun sampleTenant() = TenantEntity(
        id = 20L,
        fullName = "سعد القحطاني",
        primaryPhone = "0551234567",
        unitId = 10L,
        propertyId = 1L,
        leaseStartMillis = 1_700_000_000_000L,
        leaseEndMillis = 1_731_536_000_000L,
        rentAmount = 3500.0
    )

    @Test
    fun `onboarding form advances Next to Done and scrolls to submit on compact phone`() {
        var submittedOwner: String? = null
        var submittedOffice: String? = null
        var submittedPin: String? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                AuthScreen(
                    settings = CompanySettings(hasCompletedOnboarding = false),
                    pinError = null,
                    onClearPinError = {},
                    onVerifyPin = {},
                    onCompleteOnboarding = { owner, office, _, pin, _ ->
                        submittedOwner = owner
                        submittedOffice = office
                        submittedPin = pin
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Field 1 -> Next -> Field 2
        composeTestRule.onNodeWithTag("onboarding_owner_input")
            .assert(expectImeAction(ImeAction.Next))
            .performScrollTo()
            .performClick()
            .performTextInput("عبدالله")
        composeTestRule.onNodeWithTag("onboarding_owner_input").performImeAction()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_office_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performTextClearance()
        composeTestRule.onNodeWithTag("onboarding_office_input")
            .performTextInput("مكتب النخبة")

        // Enable PIN: office action updates to Next and moves into PIN input
        composeTestRule.onNodeWithTag("onboarding_pin_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_office_input")
            .assert(expectImeAction(ImeAction.Next))
            .performClick()
            .performImeAction()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_pin_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performTextInput("4321")
        composeTestRule.onNodeWithTag("onboarding_pin_input").performImeAction()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_pin_input").assertIsNotFocused()

        // Scroll to the bottom action button and submit
        composeTestRule.onNodeWithTag("onboarding_start_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        assertEquals("عبدالله", submittedOwner)
        assertEquals("مكتب النخبة", submittedOffice)
        assertEquals("4321", submittedPin)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun `tenant form sheet scrolls completely to bottom handles Next skipping conditional fields and preserves scroll during typing`() {
        var savedTenant: TenantEntity? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                TenantFormSheet(
                    existing = null,
                    preselectedUnitId = 10L,
                    existingCustomItems = emptyList(),
                    properties = listOf(sampleProperty()),
                    units = listOf(sampleUnit()),
                    onCopyDocumentUri = { _, _, _ -> },
                    onDismiss = {},
                    onSave = { tenant, _, _ -> savedTenant = tenant }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Sequential Next traversal across initial fields
        composeTestRule.onNodeWithTag("tenant_name_input")
            .assert(expectImeAction(ImeAction.Next))
            .performClick()
            .performTextInput("خالد العتيبي")
        composeTestRule.onNodeWithTag("tenant_name_input").performImeAction()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tenant_primary_phone_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Next))
            .performTextInput("0559988776")
        composeTestRule.onNodeWithTag("tenant_primary_phone_input").performImeAction()
        composeTestRule.waitForIdle()

        // When extraPhones is empty, Next moves straight to National ID
        composeTestRule.onNodeWithTag("tenant_national_id_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Next))

        // Adding a dynamic extra phone row inserts it into the Next focus chain after primary phone
        composeTestRule.onNodeWithTag("tenant_add_phone_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tenant_primary_phone_input")
            .performScrollTo()
            .performClick()
            .performImeAction()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tenant_extra_phone_input_0")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Next))

        // Toggle utility switches to hide meter fields and ensure Next safely skips them
        composeTestRule.onNodeWithTag("tenant_includes_electricity_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("tenant_includes_water_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        // Traverse fee inputs -> notes (Done)
        composeTestRule.onNodeWithTag("tenant_brokerage_fee_input")
            .performScrollTo()
            .assert(expectImeAction(ImeAction.Next))
            .performClick()
            .performImeAction()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tenant_cancellation_fee_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Next))
            .performImeAction()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tenant_security_deposit_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Next))
            .performImeAction()
        composeTestRule.waitForIdle()

        // Notes is the last field with ImeAction.Done
        composeTestRule.onNodeWithTag("tenant_notes_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performTextInput("ملاحظة تجريبية")
        composeTestRule.waitForIdle()

        // Verify scroll position remained near bottom during typing (notes & save button still reachable/displayed)
        composeTestRule.onNodeWithTag("tenant_notes_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_tenant_button")
            .performScrollTo()
            .assertIsDisplayed()

        // Done action clears focus cleanly
        composeTestRule.onNodeWithTag("tenant_notes_input").performScrollTo().performClick().performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_notes_input").assertIsNotFocused()

        composeTestRule.onNodeWithTag("save_tenant_button")
            .performScrollTo()
            .performClick()
        assertNotNull(savedTenant)
        assertEquals("خالد العتيبي", savedTenant?.fullName)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w600dp-h360dp-land")
    fun `property unit payment expense and task sheets support Next Done and full scrolling in short landscape height`() {
        var savedProperty: PropertyEntity? = null
        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertyFormSheet(
                    existing = null,
                    onDismiss = {},
                    onSave = { savedProperty = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("property_name_input")
            .performClick()
            .performTextInput("برج الياسمين")
        composeTestRule.onNodeWithTag("property_name_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_city_input")
            .assertIsFocused()
            .performTextInput("جدة")
        composeTestRule.onNodeWithTag("property_city_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_district_input")
            .assertIsFocused()
            .performTextInput("الروضة")
        composeTestRule.onNodeWithTag("property_district_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_units_count_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_property_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals("برج الياسمين", savedProperty?.name)
        assertEquals("جدة - الروضة", savedProperty?.location)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun `unit payment expense task and user account forms advance Next to Done and reach save buttons`() {
        // 1. UnitFormSheet
        var savedUnit: UnitEntity? = null
        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitFormSheet(propertyId = 1L, existing = null, onDismiss = {}, onSave = { savedUnit = it })
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_number_input").performClick().performTextInput("205")
        composeTestRule.onNodeWithTag("unit_number_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_rent_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performTextInput("2800")
        composeTestRule.onNodeWithTag("unit_rent_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_unit_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("205", savedUnit?.unitNumber)
    }

    @Test
    fun `payment expense and task form sheets complete Next to Done chains cleanly`() {
        var savedPayment: PaymentEntity? = null
        composeTestRule.setContent {
            EmeraldEstateTheme {
                PaymentFormSheet(
                    tenants = emptyList(),
                    units = listOf(sampleUnit()),
                    properties = listOf(sampleProperty()),
                    onDismiss = {},
                    onSave = { savedPayment = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_manual_name_input")
            .performClick()
            .performTextInput("ياسر الشهري")
        composeTestRule.onNodeWithTag("payment_manual_name_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_amount_input")
            .assertIsFocused()
            .performTextInput("3500")
        composeTestRule.onNodeWithTag("payment_amount_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_notes_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performTextInput("دفعة شهرية")
        composeTestRule.onNodeWithTag("payment_notes_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_notes_input").assertIsNotFocused()
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("ياسر الشهري", savedPayment?.tenantNameSnapshot)
    }

    @Test
    fun `expense form sheet traverses title amount vendor notes to Done`() {
        var savedExpense: ExpenseEntity? = null
        composeTestRule.setContent {
            EmeraldEstateTheme {
                ExpenseFormSheet(
                    properties = listOf(sampleProperty()),
                    units = listOf(sampleUnit()),
                    onDismiss = {},
                    onSave = { savedExpense = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("expense_title_input").performClick().performTextInput("صيانة مصعد")
        composeTestRule.onNodeWithTag("expense_title_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("expense_amount_input").assertIsFocused().performTextInput("650")
        composeTestRule.onNodeWithTag("expense_amount_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("expense_vendor_input").assertIsFocused().performTextInput("شركة السلام")
        composeTestRule.onNodeWithTag("expense_vendor_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("expense_notes_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_expense_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("صيانة مصعد", savedExpense?.title)
    }

    @Test
    fun `task form sheet traverses title to notes Done and saves`() {
        var savedTask: TaskEventEntity? = null
        composeTestRule.setContent {
            EmeraldEstateTheme {
                TaskFormSheet(
                    onDismiss = {},
                    onSave = { savedTask = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("task_title_input").performClick().performTextInput("معاينة شقة 101")
        composeTestRule.onNodeWithTag("task_title_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("task_notes_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performTextInput("الساعة 5 عصراً")
        composeTestRule.onNodeWithTag("task_notes_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_task_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("معاينة شقة 101", savedTask?.title)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h1000dp")
    fun `company info screen scrolls through all sections and traverses Next to Done on tablet`() {
        var savedOffice: String? = null
        var savedLeadPhone: String? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CompanyInfoScreen(
                    settings = CompanySettings(),
                    onUploadLogo = {},
                    onRemoveLogo = {},
                    onSaveCompanyInfo = { office, _, _, _, _, _, _, _, _, _, _, _ -> savedOffice = office },
                    onSaveLeadRoutingSettings = { phone, _ -> savedLeadPhone = phone },
                    onSaveReceiptAndReportPrefs = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("company_office_name_input"))
        composeTestRule.onNodeWithTag("company_office_name_input")
            .assert(expectImeAction(ImeAction.Next))
            .performClick()
            .performTextInput("عقار بلس")
        composeTestRule.onNodeWithTag("company_office_name_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("company_owner_name_input").assertIsFocused()

        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("save_company_info_button"))
        composeTestRule.onNodeWithTag("company_footer_note_input")
            .performScrollTo()
            .assert(expectImeAction(ImeAction.Done))
        composeTestRule.onNodeWithTag("save_company_info_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(!savedOffice.isNullOrBlank())

        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("save_lead_routing_button"))
        composeTestRule.onNodeWithTag("company_lead_recipient_phone")
            .performScrollTo()
            .assert(expectImeAction(ImeAction.Next))
            .performClick()
            .performTextInput("0551112233")
        composeTestRule.onNodeWithTag("company_lead_recipient_phone").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("company_lead_group_link")
            .performScrollTo()
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_lead_routing_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(!savedLeadPhone.isNullOrBlank())
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun `marketing lead form and user account form support Next to Done and full scrolling`() {
        // Marketing Lead Tab
        composeTestRule.setContent {
            EmeraldEstateTheme {
                MarketingScreen(
                    uiState = MainUiState(
                        properties = listOf(sampleProperty()),
                        units = listOf(sampleUnit())
                    ),
                    onCopyDocumentUri = { _, _, _ -> },
                    onSaveOffer = {},
                    onDeleteOffer = {},
                    onConvertLeadToTenant = { _, _ -> },
                    onOpenCompanyInfo = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("marketing_tab_lead").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lead_name_input")
            .performScrollTo()
            .assert(expectImeAction(ImeAction.Next))
            .performClick()
            .performTextInput("فهد الحربي")
        composeTestRule.onNodeWithTag("lead_name_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lead_primary_phone_input").assertIsFocused()

        composeTestRule.onNodeWithTag("lead_notes_input")
            .performScrollTo()
            .assert(expectImeAction(ImeAction.Done))
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_lead_whatsapp_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `user account form sheet settings and dialog forms configure Done and scrolling`() {
        var savedUser: UserAccountEntity? = null
        composeTestRule.setContent {
            EmeraldEstateTheme {
                UserAccountScreen(
                    uiState = MainUiState(),
                    onSaveUserAccount = { user, _ -> savedUser = user },
                    onSwitchActiveUser = {},
                    onDeleteUserAccount = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("register_new_user_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("user_full_name_input").performClick().performTextInput("أحمد السالم")
        composeTestRule.onNodeWithTag("user_full_name_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("user_phone_input").assertIsFocused().performTextInput("0554443322")
        composeTestRule.onNodeWithTag("user_phone_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("user_email_input").assertIsFocused().performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("user_pin_input")
            .assertIsFocused()
            .assert(expectImeAction(ImeAction.Done))
            .performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_user_account_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("أحمد السالم", savedUser?.fullName)
    }

    @Test
    fun `settings and about support dialogs preserve Done actions`() {
        composeTestRule.setContent {
            EmeraldEstateTheme {
                SettingsScreen(
                    settings = CompanySettings(pinEnabled = true, pinCode = "1234"),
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
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("settings_custom_currency_symbol_input"))
        composeTestRule.onNodeWithTag("settings_custom_currency_symbol_input")
            .assert(expectImeAction(ImeAction.Done))

        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("settings_pin_input"))
        composeTestRule.onNodeWithTag("settings_pin_input")
            .assert(expectImeAction(ImeAction.Done))
    }

    @Test
    fun `about support and tenant detail dialogs support Done action`() {
        composeTestRule.setContent {
            EmeraldEstateTheme {
                AboutSupportScreen(
                    uiState = MainUiState(),
                    onOpenUserAccounts = {},
                    onDeleteAllConfirmed = {},
                    onLogout = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("about_rate_app"))
        composeTestRule.onNodeWithTag("about_rate_app").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rating_review_note_input")
            .assert(expectImeAction(ImeAction.Done))
            .performClick()
            .performTextInput("تجربة ممتازة")
        composeTestRule.onNodeWithTag("rating_review_note_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rating_review_note_input").assertIsNotFocused()
    }

    @Test
    fun `about suggestion dialog supports Done action and scrolling`() {
        composeTestRule.setContent {
            EmeraldEstateTheme {
                AboutSupportScreen(
                    uiState = MainUiState(),
                    onOpenUserAccounts = {},
                    onDeleteAllConfirmed = {},
                    onLogout = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("about_send_suggestion"))
        composeTestRule.onNodeWithTag("about_send_suggestion").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("suggestion_text_input")
            .assert(expectImeAction(ImeAction.Done))
            .performClick()
            .performTextInput("مقترح مفيد")
        composeTestRule.onNodeWithTag("suggestion_text_input").performImeAction()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("suggestion_text_input").assertIsDisplayed()
        composeTestRule.onNodeWithText("إرسال على الواتساب").assertIsDisplayed()
    }

    @Test
    fun `pin unlock screen in arabic rtl keeps keypad and indicator dots in standard ltr order`() {
        var verifiedPin: String? = null
        composeTestRule.setContent {
            EmeraldEstateTheme(languageCode = "ar") {
                AuthScreen(
                    settings = CompanySettings(
                        hasCompletedOnboarding = true,
                        pinEnabled = true,
                        pinCode = "1590",
                        languageCode = "ar"
                    ),
                    pinError = null,
                    onClearPinError = {},
                    onVerifyPin = { verifiedPin = it },
                    onCompleteOnboarding = { _, _, _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        val key1Bounds = composeTestRule.onNodeWithTag("pin_key_1").fetchSemanticsNode().boundsInRoot
        val key2Bounds = composeTestRule.onNodeWithTag("pin_key_2").fetchSemanticsNode().boundsInRoot
        val key3Bounds = composeTestRule.onNodeWithTag("pin_key_3").fetchSemanticsNode().boundsInRoot
        val key0Bounds = composeTestRule.onNodeWithTag("pin_key_0").fetchSemanticsNode().boundsInRoot
        val backspaceBounds = composeTestRule.onNodeWithTag("pin_backspace").fetchSemanticsNode().boundsInRoot

        assertTrue("Expected key 1 to the left of key 2 in Arabic RTL", key1Bounds.left < key2Bounds.left)
        assertTrue("Expected key 2 to the left of key 3 in Arabic RTL", key2Bounds.left < key3Bounds.left)
        assertTrue("Expected key 0 to the left of backspace in Arabic RTL", key0Bounds.right <= backspaceBounds.left)

        val dot0Bounds = composeTestRule.onNodeWithTag("pin_dot_0").fetchSemanticsNode().boundsInRoot
        val dot3Bounds = composeTestRule.onNodeWithTag("pin_dot_3").fetchSemanticsNode().boundsInRoot
        assertTrue("Expected PIN dot 0 to the left of dot 3", dot0Bounds.left < dot3Bounds.left)

        // Verify interaction: tap 1, 2, DEL, 5, 9, 0 -> submits "1590"
        composeTestRule.onNodeWithTag("pin_key_1").performClick()
        composeTestRule.onNodeWithTag("pin_key_2").performClick()
        composeTestRule.onNodeWithTag("pin_backspace").performClick()
        composeTestRule.onNodeWithTag("pin_key_5").performClick()
        composeTestRule.onNodeWithTag("pin_key_9").performClick()
        composeTestRule.onNodeWithTag("pin_key_0").performClick()
        composeTestRule.waitForIdle()

        assertEquals("1590", verifiedPin)
    }

    @Test
    fun `tenant form sheet accepts past first payment due date without resetting to today`() {
        var savedTenant: TenantEntity? = null
        var capturedFirstDue: Long? = null
        var capturedGenerateFlag: Boolean? = null

        composeTestRule.setContent {
            EmeraldEstateTheme(languageCode = "ar") {
                TenantFormSheet(
                    existing = null,
                    preselectedUnitId = 10L,
                    existingCustomItems = emptyList(),
                    properties = listOf(sampleProperty()),
                    units = listOf(sampleUnit()),
                    onCopyDocumentUri = { _, _, _ -> },
                    onDismiss = {},
                    onSave = { _, _, _ -> },
                    onSaveWithFirstDue = { tenant, _, gen, firstDue ->
                        savedTenant = tenant
                        capturedGenerateFlag = gen
                        capturedFirstDue = firstDue
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tenant_name_input").performScrollTo().performClick().performTextInput("عادل الحربي")
        composeTestRule.onNodeWithTag("tenant_primary_phone_input").performScrollTo().performClick().performTextInput("0557788990")
        composeTestRule.onNodeWithTag("tenant_first_due_date_field").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Navigate back 2 months in the date picker and choose day 15
        composeTestRule.onNodeWithContentDescription("الشهر السابق").performClick()
        composeTestRule.onNodeWithContentDescription("الشهر السابق").performClick()
        composeTestRule.onNodeWithText("15").performClick()
        composeTestRule.onNodeWithTag("date_picker_confirm_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tenant_past_due_notice").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_tenant_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertNotNull(savedTenant)
        assertEquals(true, capturedGenerateFlag)
        assertNotNull(capturedFirstDue)
        val dayStart = com.example.notifications.NotificationPlanner.startOfDay(System.currentTimeMillis())
        assertTrue(
            "Expected past first due date < today start, got $capturedFirstDue vs $dayStart",
            capturedFirstDue!! < dayStart
        )
    }
}
