package com.example

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.ResponsiblePersonDraft
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.TenantSaveResult
import com.example.data.local.TenantVatMode
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.ui.screens.TenantFormScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.LocalAppLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class TenantFormResponsiblePhonesAndVatTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `responsible person add phone button adds multiple phones and saves round trip`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PropertyRepository(app, db, SettingsDataStore(app))
            val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج النخيل", location = "الرياض"))
            val unitId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "101", status = UnitStatus.VACANT.name, rentAmount = 3000.0)
            )
            val prop = db.propertyDao().getPropertyById(propId)!!
            val unit = db.unitDao().getUnitById(unitId)!!

            var savedTenant: TenantEntity? = null
            var savedResponsibles: List<ResponsiblePersonDraft> = emptyList()

            composeRule.setContent {
                EmeraldEstateTheme {
                    CompositionLocalProvider(LocalAppLanguage provides "ar", LocalLayoutDirection provides LayoutDirection.Rtl) {
                        TenantFormScreen(
                            existing = null,
                            preselectedUnitId = unitId,
                            existingCustomItems = emptyList(),
                            properties = listOf(prop),
                            units = listOf(unit),
                            onCopyDocumentUri = { _, _, cb -> cb("", "") },
                            onDismiss = {},
                            onSave = { _, _, _ -> },
                            onSaveFull = { tenant, _, _, _, responsibles ->
                                savedTenant = tenant
                                savedResponsibles = responsibles
                            }
                        )
                    }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("tenant_name_input").performScrollTo().performTextInput("شركة المدار")
            composeRule.onNodeWithTag("tenant_primary_phone_input").performScrollTo().performTextInput("0551112233")

            // Add a responsible person and add two extra phone numbers via the "+" icon
            composeRule.onNodeWithTag("tenant_form_add_responsible_button").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("tenant_responsible_name_0").performScrollTo().performTextInput("أحمد السالم")
            composeRule.onNodeWithTag("tenant_responsible_phone_0").performScrollTo().performTextInput("0501111111")

            composeRule.onNodeWithTag("tenant_responsible_add_phone_0").performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_responsible_extra_phone_0_0").performScrollTo().performTextInput("0502222222")

            composeRule.onNodeWithTag("tenant_responsible_add_phone_0").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_responsible_extra_phone_0_1").performScrollTo().performTextInput("0503333333")

            // Remove the second extra phone and verify only the first remains
            composeRule.onNodeWithTag("tenant_responsible_remove_phone_0_1").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_responsible_extra_phone_0_1").assertDoesNotExist()

            composeRule.onNodeWithTag("save_tenant_button").performScrollTo().performClick()
            composeRule.waitForIdle()

            assertNotNull(savedTenant)
            assertEquals(1, savedResponsibles.size)
            assertEquals("أحمد السالم", savedResponsibles[0].name)
            assertEquals("0501111111", savedResponsibles[0].phone)
            assertEquals(listOf("0502222222"), savedResponsibles[0].extraPhones)

            val saveResult = repo.saveTenantChecked(
                tenant = savedTenant!!,
                customItems = emptyList(),
                generateInitialSchedulePayments = false,
                responsiblePersons = savedResponsibles,
                syncResponsiblePersons = true
            )
            assertTrue(saveResult is TenantSaveResult.Success)
            val tenantId = (saveResult as TenantSaveResult.Success).tenantId
            val storedRoles = db.personUnitRoleDao().getRolesForTenantOnce(tenantId)
            assertEquals(1, storedRoles.size)
            val role = storedRoles.first()
            assertEquals("0501111111", role.primaryPhoneOverride)
            assertEquals(listOf("0502222222"), role.extraPhoneOverrides)
            assertEquals(listOf("0501111111", "0502222222"), role.allOverridePhones)
        } finally {
            db.close()
        }
    }

    @Test
    fun `editing responsible person reloads primary and extra phones on TenantFormScreen`() {
        val existingTenant = TenantEntity(
            id = 5L,
            fullName = "فهد العتيبي",
            primaryPhone = "0550001111",
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_731_536_000_000L,
            rentAmount = 2500.0
        )
        val existingRole = PersonUnitRoleEntity(
            id = 9L,
            tenantId = 5L,
            personName = "خالد المحمد",
            phoneOverride = "0558880001||0558880002",
            role = UnitPersonRole.CONTACT_PERSON.name
        )

        var updatedResponsibles: List<ResponsiblePersonDraft> = emptyList()
        composeRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar", LocalLayoutDirection provides LayoutDirection.Rtl) {
                    TenantFormScreen(
                        existing = existingTenant,
                        preselectedUnitId = null,
                        existingCustomItems = emptyList(),
                        properties = emptyList(),
                        units = emptyList(),
                        existingResponsiblePersons = listOf(existingRole),
                        onCopyDocumentUri = { _, _, cb -> cb("", "") },
                        onDismiss = {},
                        onSave = { _, _, _ -> },
                        onSaveFull = { _, _, _, _, resps -> updatedResponsibles = resps }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tenant_responsible_extra_phone_0_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("save_tenant_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, updatedResponsibles.size)
        assertEquals("0558880001", updatedResponsibles[0].phone)
        assertEquals(listOf("0558880002"), updatedResponsibles[0].extraPhones)
    }

    @Test
    fun `vat toggle configures per-lease VAT state applies optional add-on calculation and drives receipt breakdown`() {
        var savedVatTenant: TenantEntity? = null
        var savedNoVatTenant: TenantEntity? = null

        composeRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar", LocalLayoutDirection provides LayoutDirection.Rtl) {
                    TenantFormScreen(
                        existing = null,
                        preselectedUnitId = null,
                        existingCustomItems = emptyList(),
                        properties = emptyList(),
                        units = emptyList(),
                        companyTaxRatePercent = 15.0,
                        onCopyDocumentUri = { _, _, cb -> cb("", "") },
                        onDismiss = {},
                        onSave = { tenant, _, _ -> savedVatTenant = tenant }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tenant_name_input").performScrollTo().performTextInput("مؤسسة الأفق")
        composeRule.onNodeWithTag("tenant_primary_phone_input").performScrollTo().performTextInput("0559998877")
        composeRule.onNodeWithTag("tenant_rent_input").performScrollTo().performTextInput("2000")

        // Default must be OFF
        composeRule.onNodeWithTag("tenant_vat_enabled_switch").performScrollTo().assertIsOff()

        // Enable VAT and choose "Add VAT to Rent" (+15% -> 2300)
        composeRule.onNodeWithTag("tenant_vat_enabled_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tenant_vat_enabled_switch").assertIsOn()
        composeRule.onNodeWithTag("tenant_vat_mode_exclusive").performScrollTo().performClick()
        composeRule.onNodeWithTag("tenant_vat_preview_box").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("save_tenant_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val enabledTenant = savedVatTenant!!
        assertTrue(enabledTenant.isVatEnabled)
        assertEquals(TenantVatMode.ENABLED, enabledTenant.vatMode)
        assertEquals(2300.0, enabledTenant.rentAmount, 0.01)
        assertEquals(15.0, enabledTenant.effectiveVatRatePercent(0.0), 0.01)

        // Receipt for VAT-enabled tenant computes VAT breakdown even when global receiptShowVatBreakdown is false
        val rentPayment = PaymentEntity(
            id = 101L,
            receiptNumber = "REC-101",
            tenantNameSnapshot = enabledTenant.fullName,
            category = PaymentCategory.RENT.name,
            amount = 2300.0,
            dueDateMillis = 1_760_000_000_000L,
            paidDateMillis = 1_760_000_000_000L,
            status = PaymentStatus.PAID.name
        )
        val taxedDoc = ReceiptDocumentBuilder.build(
            payment = rentPayment,
            settings = CompanySettings(taxRatePercent = 0.0, receiptShowVatBreakdown = false),
            tenant = enabledTenant,
            languageOverride = DocumentLanguage.ENGLISH
        )
        assertNotNull(taxedDoc.vatBreakdown)
        assertTrue(taxedDoc.vatBreakdown!!.subtotalFormatted.contains("2,000"))
        assertTrue(taxedDoc.vatBreakdown!!.vatAmountFormatted.contains("300"))

        // Security deposit remains exempt even on VAT-enabled tenant
        val depositDoc = ReceiptDocumentBuilder.build(
            payment = rentPayment.copy(category = PaymentCategory.SECURITY_DEPOSIT.name),
            settings = CompanySettings(taxRatePercent = 15.0, receiptShowVatBreakdown = true),
            tenant = enabledTenant
        )
        assertNull(depositDoc.vatBreakdown)

        // Explicit VAT OFF tenant overrides global VAT settings
        val disabledTenant = enabledTenant.copy(
            linkedUnitIdsJoined = TenantEntity.encodeLinkedUnitIds(
                unitIds = emptyList(),
                vatMode = TenantVatMode.DISABLED
            )
        )
        assertFalse(disabledTenant.isVatEnabled)
        assertEquals(TenantVatMode.DISABLED, disabledTenant.vatMode)
        val exemptDoc = ReceiptDocumentBuilder.build(
            payment = rentPayment,
            settings = CompanySettings(taxRatePercent = 15.0, receiptShowVatBreakdown = true),
            tenant = disabledTenant
        )
        assertNull(exemptDoc.vatBreakdown)
        savedNoVatTenant = disabledTenant
        assertNotNull(savedNoVatTenant)
    }
}
