package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.LeadApprovalResult
import com.example.data.local.LeadSaveResult
import com.example.data.local.LeadStatus
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.TenantSaveResult
import com.example.data.local.UnitEntity
import com.example.data.local.UnitSaveResult
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.screens.MarketingLeadFormSheet
import com.example.ui.screens.MarketingScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class MarketingLeadsWorkflowRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: PropertyRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PropertyRepository(context, db, SettingsDataStore(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `lead deduplication prevents duplicate leads with normalized phone formats or national id`() = runBlocking {
        val propId = repository.savePropertyWithUnits(
            property = PropertyEntity(
                name = "برج الياسمين",
                location = "الرياض",
                propertyType = PropertyType.APARTMENT_BUILDING.name,
                floorsCount = 2,
                expectedUnitsCount = 2,
                cardColorKey = PropertyCardColor.SAGE.name
            ),
            autoGenerateUnits = false
        ).propertyId
        val unitId = when (val u = repository.saveUnitChecked(
            UnitEntity(propertyId = propId, unitNumber = "101", floor = "الأول", rentAmount = 3200.0, status = UnitStatus.VACANT.name)
        )) {
            is UnitSaveResult.Success -> u.unitId
            else -> error("Unit save failed")
        }

        val firstLeadResult = repository.saveMarketingLeadChecked(
            MarketingLeadEntity(
                fullName = "عبدالرحمن السديري",
                primaryPhone = "0551234567",
                nationalIdNumber = "1098765432",
                propertyId = propId,
                propertyNameSnapshot = "برج الياسمين",
                unitId = unitId,
                unitNumberSnapshot = "101",
                proposedRentAmount = 3200.0,
                status = LeadStatus.NEW.name
            )
        )
        assertTrue(firstLeadResult is LeadSaveResult.Success)

        // Same phone in international +966 format -> blocked
        val dupInternational = repository.saveMarketingLeadChecked(
            MarketingLeadEntity(
                fullName = "عبدالرحمن آخر",
                primaryPhone = "+966 551 234 567",
                propertyId = propId,
                unitId = unitId
            )
        )
        assertTrue(dupInternational is LeadSaveResult.DuplicateLead)

        // Same phone in Eastern Arabic digits -> blocked
        val dupArabicDigits = repository.saveMarketingLeadChecked(
            MarketingLeadEntity(
                fullName = "اسم مشابه",
                primaryPhone = "٠٥٥١٢٣٤٥٦٧",
                propertyId = propId,
                unitId = unitId
            )
        )
        assertTrue(dupArabicDigits is LeadSaveResult.DuplicateLead)

        // Different phone, same National ID -> blocked
        val dupNationalId = repository.saveMarketingLeadChecked(
            MarketingLeadEntity(
                fullName = "مهتم بنفس الهوية",
                primaryPhone = "0509998887",
                nationalIdNumber = "١٠٩٨٧٦٥٤٣٢",
                propertyId = propId,
                unitId = unitId
            )
        )
        assertTrue(dupNationalId is LeadSaveResult.DuplicateLead)

        val storedLeads = repository.marketingLeads.first()
        assertEquals(1, storedLeads.size)
    }

    @Test
    fun `approving lead links unit converts to new tenant marks unit occupied and preserves conversion record`() = runBlocking {
        val propId = repository.savePropertyWithUnits(
            property = PropertyEntity(
                name = "عمارة النخيل",
                location = "جدة",
                propertyType = PropertyType.APARTMENT_BUILDING.name,
                floorsCount = 2,
                expectedUnitsCount = 1,
                cardColorKey = PropertyCardColor.SAGE.name
            ),
            autoGenerateUnits = false
        ).propertyId
        val unitId = when (val u = repository.saveUnitChecked(
            UnitEntity(propertyId = propId, unitNumber = "204", floor = "الثاني", rentAmount = 4500.0, status = UnitStatus.VACANT.name)
        )) {
            is UnitSaveResult.Success -> u.unitId
            else -> error("Unit save failed")
        }

        val leadId = (repository.saveMarketingLeadChecked(
            MarketingLeadEntity(
                fullName = "نورة القحطاني",
                primaryPhone = "0543219876",
                secondaryPhone = "0501112223",
                nationalIdNumber = "1045678901",
                propertyId = propId,
                propertyNameSnapshot = "عمارة النخيل",
                unitId = unitId,
                unitNumberSnapshot = "204",
                proposedRentAmount = 4400.0,
                paymentCycle = PaymentCycle.QUARTERLY.name,
                brokerageFee = 500.0,
                securityDeposit = 2000.0,
                earlyCancellationFee = 1000.0,
                status = LeadStatus.VIEWING_SCHEDULED.name,
                notes = "معاينة صباحية"
            )
        ) as LeadSaveResult.Success).leadId

        val lead = repository.marketingLeads.first().first { it.id == leadId }
        val now = System.currentTimeMillis()
        val nextYear = now + 365L * 24 * 60 * 60 * 1000

        val approval = repository.approveLeadAndConvertToTenant(
            lead = lead,
            targetUnitId = unitId,
            leaseStartMillis = now,
            leaseEndMillis = nextYear,
            rentAmountOverride = 4400.0,
            paymentCycle = PaymentCycle.QUARTERLY,
            brokerageFee = 500.0,
            securityDeposit = 2000.0,
            earlyCancellationFee = 1000.0,
            approvalNote = "تم استلام الدفعة الأولى"
        )

        assertTrue(approval is LeadApprovalResult.Success)
        val success = approval as LeadApprovalResult.Success
        assertEquals(unitId, success.unitId)
        assertEquals("204", success.unitNumber)

        // 1. New tenant created and linked
        val tenants = repository.tenants.first()
        assertEquals(1, tenants.size)
        val tenant = tenants.first()
        assertEquals(success.tenantId, tenant.id)
        assertEquals("نورة القحطاني", tenant.fullName)
        assertEquals("0543219876", tenant.primaryPhone)
        assertEquals("1045678901", tenant.nationalIdNumber)
        assertEquals(unitId, tenant.unitId)
        assertEquals(propId, tenant.propertyId)
        assertEquals(4400.0, tenant.rentAmount, 0.01)
        assertEquals(PaymentCycle.QUARTERLY.name, tenant.paymentCycle)

        // 2. Unit automatically updated to OCCUPIED
        val updatedUnit = repository.units.first().first { it.id == unitId }
        assertEquals(UnitStatus.OCCUPIED, updatedUnit.statusEnum)

        // 3. Lead preserved with full conversion audit trail
        val updatedLead = repository.marketingLeads.first().first { it.id == leadId }
        assertEquals(LeadStatus.APPROVED, updatedLead.statusEnum)
        assertEquals(tenant.id, updatedLead.convertedTenantId)
        assertEquals(unitId, updatedLead.convertedUnitId)
        assertEquals("204", updatedLead.convertedUnitNumberSnapshot)
        assertEquals("عمارة النخيل", updatedLead.convertedPropertyNameSnapshot)
        assertEquals("تم استلام الدفعة الأولى", updatedLead.approvalNote)
        assertNotNull(updatedLead.approvedAtMillis)

        // 4. Cannot re-approve, downgrade status, or delete approved lead
        val reApprove = repository.approveLeadAndConvertToTenant(
            lead = updatedLead,
            targetUnitId = unitId,
            leaseStartMillis = now,
            leaseEndMillis = nextYear
        )
        assertTrue(reApprove is LeadApprovalResult.AlreadyApproved)
        assertFalse(repository.updateMarketingLeadStatus(updatedLead, LeadStatus.CANCELLED))
        assertFalse(repository.deleteMarketingLead(updatedLead))
        assertEquals(1, repository.marketingLeads.first().size)
    }

    @Test
    fun `prevents creating duplicate tenant when approving lead or saving tenant directly`() = runBlocking {
        val propId = repository.savePropertyWithUnits(
            property = PropertyEntity(
                name = "مجمع الواحة",
                location = "الدمام",
                propertyType = PropertyType.APARTMENT_BUILDING.name,
                floorsCount = 1,
                expectedUnitsCount = 2,
                cardColorKey = PropertyCardColor.SAGE.name
            ),
            autoGenerateUnits = false
        ).propertyId
        val unit1Id = (repository.saveUnitChecked(
            UnitEntity(propertyId = propId, unitNumber = "101", rentAmount = 3000.0, status = UnitStatus.VACANT.name)
        ) as UnitSaveResult.Success).unitId
        val unit2Id = (repository.saveUnitChecked(
            UnitEntity(propertyId = propId, unitNumber = "102", rentAmount = 3000.0, status = UnitStatus.VACANT.name)
        ) as UnitSaveResult.Success).unitId

        val tenant1Res = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "خالد الدوسري",
                primaryPhone = "0560001112",
                nationalIdNumber = "1022334455",
                unitId = unit1Id,
                propertyId = propId,
                leaseStartMillis = 1000L,
                leaseEndMillis = 2000L,
                rentAmount = 3000.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = false
        )
        assertTrue(tenant1Res is TenantSaveResult.Success)

        // Duplicate direct tenant save is blocked
        val dupTenantDirect = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "خالد مكرر",
                primaryPhone = "966560001112",
                unitId = unit2Id,
                propertyId = propId,
                leaseStartMillis = 1000L,
                leaseEndMillis = 2000L,
                rentAmount = 3000.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = false
        )
        assertTrue(dupTenantDirect is TenantSaveResult.DuplicateTenant)

        // Lead with same phone as existing tenant cannot be approved into a duplicate tenant
        val leadId = (repository.saveMarketingLeadChecked(
            MarketingLeadEntity(
                fullName = "خالد الدوسري",
                primaryPhone = "0560001112",
                propertyId = propId,
                unitId = unit2Id,
                unitNumberSnapshot = "102",
                proposedRentAmount = 3000.0
            )
        ) as LeadSaveResult.Success).leadId

        val lead = repository.marketingLeads.first().first { it.id == leadId }
        val approvalResult = repository.approveLeadAndConvertToTenant(
            lead = lead,
            targetUnitId = unit2Id,
            leaseStartMillis = System.currentTimeMillis(),
            leaseEndMillis = System.currentTimeMillis() + 86_400_000L * 365
        )
        assertTrue(approvalResult is LeadApprovalResult.DuplicateTenant)
        // Unit 102 remains VACANT and only 1 tenant exists
        assertEquals(1, repository.tenants.first().size)
        val unit2 = repository.units.first().first { it.id == unit2Id }
        assertEquals(UnitStatus.VACANT, unit2.statusEnum)
    }

    @Test
    fun `backup manager roundtrip preserves marketing leads and conversion trail`() {
        val lead = MarketingLeadEntity(
            id = 42L,
            fullName = "ماجد الزهراني",
            primaryPhone = "0557778899",
            nationalIdNumber = "1088776655",
            propertyId = 1L,
            propertyNameSnapshot = "برج النخيل",
            unitId = 10L,
            unitNumberSnapshot = "301",
            proposedRentAmount = 5200.0,
            status = LeadStatus.APPROVED.name,
            convertedTenantId = 99L,
            convertedUnitId = 10L,
            convertedUnitNumberSnapshot = "301",
            convertedPropertyNameSnapshot = "برج النخيل",
            approvedAtMillis = 1700000000000L,
            approvalNote = "تم الاعتماد"
        )
        val json = BackupManager.encodeToJson(
            BackupSnapshot(
                exportedAtMillis = 1700000000000L,
                settings = CompanySettings(),
                properties = emptyList(),
                units = emptyList(),
                tenants = emptyList(),
                customSchedules = emptyList(),
                payments = emptyList(),
                expenses = emptyList(),
                marketingOffers = emptyList(),
                marketingLeads = listOf(lead),
                tasks = emptyList(),
                communicationTemplates = emptyList(),
                userAccounts = emptyList()
            )
        )
        val decoded = BackupManager.decodeFromJson(json)
        assertEquals(1, decoded.marketingLeads.size)
        val restored = decoded.marketingLeads.first()
        assertEquals("ماجد الزهراني", restored.fullName)
        assertEquals(LeadStatus.APPROVED, restored.statusEnum)
        assertEquals(99L, restored.convertedTenantId)
        assertEquals(10L, restored.convertedUnitId)
        assertEquals("تم الاعتماد", restored.approvalNote)
    }

    @Test
    fun `marketing leads ui displays leads allows approval conversion and shows duplicate warning`() {
        val property = PropertyEntity(
            id = 1L,
            name = "أبراج السلام",
            location = "الرياض",
            propertyType = PropertyType.APARTMENT_BUILDING.name,
            floorsCount = 3,
            expectedUnitsCount = 1,
            cardColorKey = PropertyCardColor.SAGE.name
        )
        val unit = UnitEntity(
            id = 11L,
            propertyId = 1L,
            unitNumber = "205",
            floor = "الثاني",
            rentAmount = 3800.0,
            status = UnitStatus.VACANT.name
        )
        val lead = MarketingLeadEntity(
            id = 5L,
            fullName = "سلطان العتيبي",
            primaryPhone = "0554443322",
            propertyId = 1L,
            propertyNameSnapshot = "أبراج السلام",
            unitId = 11L,
            unitNumberSnapshot = "205",
            proposedRentAmount = 3800.0,
            status = LeadStatus.VIEWING_SCHEDULED.name
        )

        var state by mutableStateOf(
            MainUiState(
                properties = listOf(property),
                units = listOf(unit),
                marketingLeads = listOf(lead)
            )
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                MarketingScreen(
                    uiState = state,
                    onCopyDocumentUri = { _, _, _ -> },
                    onSaveOffer = {},
                    onDeleteOffer = {},
                    onConvertLeadToTenant = { _, _ -> },
                    onOpenCompanyInfo = {},
                    onApproveLead = { targetLead, targetUnitId, startMs, endMs, rentOverride, cycle, _, _, _, note, onResult ->
                        val uid = targetUnitId ?: targetLead.unitId!!
                        val newTenant = TenantEntity(
                            id = 77L,
                            fullName = targetLead.fullName,
                            primaryPhone = targetLead.primaryPhone,
                            unitId = uid,
                            propertyId = 1L,
                            leaseStartMillis = startMs,
                            leaseEndMillis = endMs,
                            rentAmount = rentOverride ?: 3800.0,
                            paymentCycle = cycle.name
                        )
                        val updatedUnit = unit.copy(status = UnitStatus.OCCUPIED.name)
                        val updatedLead = targetLead.copy(
                            status = LeadStatus.APPROVED.name,
                            convertedTenantId = newTenant.id,
                            convertedUnitId = uid,
                            convertedUnitNumberSnapshot = updatedUnit.unitNumber,
                            convertedPropertyNameSnapshot = property.name,
                            approvedAtMillis = System.currentTimeMillis(),
                            approvalNote = note
                        )
                        state = state.copy(
                            units = listOf(updatedUnit),
                            tenants = listOf(newTenant),
                            marketingLeads = listOf(updatedLead)
                        )
                        onResult?.invoke(
                            LeadApprovalResult.Success(
                                leadId = targetLead.id,
                                tenantId = newTenant.id,
                                unitId = uid,
                                unitNumber = updatedUnit.unitNumber,
                                propertyName = property.name
                            )
                        )
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Lead card, status, and approve button are displayed
        composeTestRule.onNodeWithTag("lead_card_5").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lead_status_pill_5").assertIsDisplayed()
        composeTestRule.onNodeWithTag("approve_lead_button_5").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Confirm approval in bottom sheet
        composeTestRule.onNodeWithTag("confirm_approve_lead_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Lead is preserved with conversion record and tenant/unit links
        composeTestRule.onNodeWithTag("lead_conversion_record_5").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_converted_tenant_5").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_converted_unit_5").assertIsDisplayed()
        assertEquals(UnitStatus.OCCUPIED, state.units.first().statusEnum)
        assertEquals(1, state.tenants.size)
    }

    @Test
    fun `lead form sheet flags duplicate lead phone immediately`() {
        val existingLead = MarketingLeadEntity(
            id = 1L,
            fullName = "سالم الغامدي",
            primaryPhone = "0501231234"
        )
        composeTestRule.setContent {
            EmeraldEstateTheme {
                MarketingLeadFormSheet(
                    existing = null,
                    properties = emptyList(),
                    units = emptyList(),
                    existingLeads = listOf(existingLead),
                    existingTenants = emptyList(),
                    currency = "ر.س",
                    onCopyDocumentUri = { _, _, _ -> },
                    onDismiss = {},
                    onSave = { _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lead_form_name_input").performTextInput("عميل جديد")
        composeTestRule.onNodeWithTag("lead_form_phone_input").performTextInput("+966501231234")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lead_form_duplicate_error").performScrollTo().assertIsDisplayed()
    }
}
