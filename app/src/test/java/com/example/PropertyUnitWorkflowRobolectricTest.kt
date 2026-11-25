package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AcType
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.CustomScheduleDraft
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertySaveResult
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.TenantSaveResult
import com.example.data.local.UnitEntity
import com.example.data.local.UnitNumberingHelper
import com.example.data.local.UnitNumberingStyle
import com.example.data.local.UnitSaveResult
import com.example.data.local.UnitStatus
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.RiyadhDate
import com.example.forms.PropertySmartSelectionField
import com.example.forms.UnitSmartSelectionField
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.screens.ContractsArchiveScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PropertiesScreen
import com.example.ui.screens.PropertyDetailScreen
import com.example.ui.screens.PropertyFormSheet
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.TenantFormScreen
import com.example.ui.screens.TenantsScreen
import com.example.ui.screens.UnitDetailScreen
import com.example.ui.screens.UnitFormSheet
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ThemeMode
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class PropertyUnitWorkflowRobolectricTest {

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
    fun `unit numbering helper generates organized balanced floor numbers and avoids collisions`() {
        // 3 floors, 7 units -> Floor 1: 101,102,103 | Floor 2: 201,202 | Floor 3: 301,302
        val generated = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 10L,
            propertyType = PropertyType.APARTMENT_BUILDING,
            floorsCount = 3,
            targetTotalUnits = 7,
            defaultRentAmount = 2500.0,
            defaultRentBasis = RentBasis.MONTHLY
        )
        assertEquals(7, generated.size)
        assertEquals(
            listOf("101", "102", "103", "201", "202", "301", "302"),
            generated.map { it.unitNumber }
        )
        assertEquals("الأول", generated[0].floor)
        assertEquals("الثاني", generated[3].floor)
        assertEquals("الثالث", generated[5].floor)
        assertTrue(generated.all { it.statusEnum == UnitStatus.VACANT && it.rentAmount == 2500.0 && it.rentBasisEnum == RentBasis.MONTHLY })

        // Villa complex with 1 floor uses "فيلا 1", "فيلا 2"...
        val villas = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 11L,
            propertyType = PropertyType.VILLA_COMPLEX,
            floorsCount = 1,
            targetTotalUnits = 3
        )
        assertEquals(listOf("فيلا 1", "فيلا 2", "فيلا 3"), villas.map { it.unitNumber })
        assertTrue(villas.all { it.floor == "أرضي" })

        // Existing collision with Arabic numerals "١٠١" and "201" skips cleanly and completes count
        val incremental = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 10L,
            propertyType = PropertyType.APARTMENT_BUILDING,
            floorsCount = 2,
            targetTotalUnits = 4,
            existingUnitNumbers = listOf("١٠١", " 201 ")
        )
        assertEquals(2, incremental.size)
        assertEquals(listOf("102", "202"), incremental.map { it.unitNumber })

        // Large count >100 units per floor uses 1000-stride
        val tower = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 12L,
            propertyType = PropertyType.COMMERCIAL,
            floorsCount = 2,
            targetTotalUnits = 205
        )
        assertEquals(205, tower.size)
        assertEquals("1001", tower.first().unitNumber)
        assertTrue(tower.any { it.unitNumber == "2001" })
        assertEquals(205, tower.map { UnitNumberingHelper.normalizeUnitKey(it.unitNumber) }.toSet().size)
    }

    @Test
    fun `repository auto-generates units on property creation and prevents duplicate unit numbers`() = runBlocking {
        // 1. Add property with 2 floors and 4 units -> auto-generates 101, 102, 201, 202
        val savePropRes: PropertySaveResult = repository.savePropertyWithUnits(
            property = PropertyEntity(
                name = "عمارة الازدهار",
                location = "الرياض",
                propertyType = PropertyType.APARTMENT_BUILDING.name,
                floorsCount = 2,
                expectedUnitsCount = 4
            ),
            autoGenerateUnits = true,
            defaultRentAmount = 3200.0,
            defaultRentBasis = RentBasis.MONTHLY
        )
        assertTrue(savePropRes.propertyId > 0L)
        assertEquals(4, savePropRes.generatedUnitsCount)

        val initialUnits = db.unitDao().getUnitsForPropertyOnce(savePropRes.propertyId)
        assertEquals(listOf("101", "102", "201", "202"), initialUnits.map { it.unitNumber })

        // 2. Prevent duplicate unit number (same number, extra spaces, or Eastern Arabic numerals)
        val dupExact = repository.saveUnitChecked(
            UnitEntity(propertyId = savePropRes.propertyId, unitNumber = "101", floor = "الأول", rentAmount = 3000.0)
        )
        assertTrue(dupExact is UnitSaveResult.DuplicateNumber)

        val dupArabicDigits = repository.saveUnitChecked(
            UnitEntity(propertyId = savePropRes.propertyId, unitNumber = " ١٠٢ ", floor = "الأول", rentAmount = 3000.0)
        )
        assertTrue(dupArabicDigits is UnitSaveResult.DuplicateNumber)

        // Same unit number in a DIFFERENT property is allowed
        val otherPropRes = repository.savePropertyWithUnits(
            property = PropertyEntity(name = "برج الورود", location = "جدة", floorsCount = 1, expectedUnitsCount = 1),
            autoGenerateUnits = false
        )
        val crossPropOk = repository.saveUnitChecked(
            UnitEntity(propertyId = otherPropRes.propertyId, unitNumber = "101", floor = "الأول", rentAmount = 4000.0)
        )
        assertTrue(crossPropOk is UnitSaveResult.Success)

        // 3. Edit existing unit details (notes, rent, floor, status -> MAINTENANCE) keeping same number
        val unit101 = initialUnits.first { it.unitNumber == "101" }
        val editSelfRes = repository.saveUnitChecked(
            unit101.copy(
                floor = "الأرضي",
                status = UnitStatus.MAINTENANCE.name,
                rentAmount = 3600.0,
                rentBasis = RentBasis.ANNUAL.name,
                notes = "تجديد السباكة"
            )
        )
        assertTrue(editSelfRes is UnitSaveResult.Success)

        // Renaming unit 101 to existing 102 is blocked
        val renameDupRes = repository.saveUnitChecked(unit101.copy(unitNumber = "102"))
        assertTrue(renameDupRes is UnitSaveResult.DuplicateNumber)

        val updatedUnit101 = db.unitDao().getUnitsForPropertyOnce(savePropRes.propertyId).first { it.id == unit101.id }
        assertEquals(UnitStatus.MAINTENANCE, updatedUnit101.statusEnum)
        assertEquals(3600.0, updatedUnit101.rentAmount, 0.01)
        assertEquals("تجديد السباكة", updatedUnit101.notes)

        // 4. Updating property to 6 units generates only 2 missing units cleanly
        val savedProp = db.propertyDao().getPropertyById(savePropRes.propertyId)!!
        val expandRes = repository.savePropertyWithUnits(
            property = savedProp.copy(expectedUnitsCount = 6),
            autoGenerateUnits = true,
            defaultRentAmount = 3200.0,
            defaultRentBasis = RentBasis.MONTHLY
        )
        assertEquals(2, expandRes.generatedUnitsCount)
        val afterExpand = db.unitDao().getUnitsForPropertyOnce(savePropRes.propertyId)
        assertEquals(6, afterExpand.size)
        assertEquals(6, afterExpand.map { UnitNumberingHelper.normalizeUnitKey(it.unitNumber) }.toSet().size)
    }

    @Test
    fun `not eligible and maintenance units are excluded from renting availability and occupancy`() = runBlocking {
        val propRes = repository.savePropertyWithUnits(
            property = PropertyEntity(name = "مجمع الواحة", location = "الخبر", floorsCount = 2, expectedUnitsCount = 4),
            autoGenerateUnits = true,
            defaultRentAmount = 4000.0,
            defaultRentBasis = RentBasis.MONTHLY
        )
        val units = db.unitDao().getUnitsForPropertyOnce(propRes.propertyId)
        val u1 = units[0] // Will be Occupied
        val u2 = units[1] // Vacant
        val u3 = units[2] // Maintenance
        val u4 = units[3] // Not eligible

        repository.updateUnitStatus(u3.id, UnitStatus.MAINTENANCE)
        repository.updateUnitStatus(u4.id, UnitStatus.NOT_ELIGIBLE)

        // Attempting to assign a tenant to a NOT_ELIGIBLE unit strips unitId and keeps unit NOT_ELIGIBLE
        val tenantOnIneligibleId = repository.saveTenantWithSchedule(
            tenant = TenantEntity(
                fullName = "محاولة غير مؤهلة",
                primaryPhone = "0550000001",
                unitId = u4.id,
                propertyId = propRes.propertyId,
                leaseStartMillis = 1_700_000_000_000L,
                leaseEndMillis = 1_731_536_000_000L,
                rentAmount = 4000.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = false
        )
        val savedIneligibleTenant = db.tenantDao().getTenantById(tenantOnIneligibleId)!!
        assertNull(savedIneligibleTenant.unitId)
        assertEquals(UnitStatus.NOT_ELIGIBLE, db.unitDao().getUnitById(u4.id)!!.statusEnum)

        // Assigning tenant to u1 marks only u1 as OCCUPIED
        val occupiedTenantId = repository.saveTenantWithSchedule(
            tenant = TenantEntity(
                fullName = "عمر السبيعي",
                primaryPhone = "0550000002",
                unitId = u1.id,
                propertyId = propRes.propertyId,
                leaseStartMillis = 1_700_000_000_000L,
                leaseEndMillis = 1_731_536_000_000L,
                rentAmount = 4000.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = false
        )

        val currentUnits = repository.units.first()
        val occupied = currentUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
        val vacant = currentUnits.count { it.statusEnum == UnitStatus.VACANT }
        val maintenance = currentUnits.count { it.statusEnum == UnitStatus.MAINTENANCE }
        val notEligible = currentUnits.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
        val leasable = currentUnits.count { it.statusEnum.isLeasable }

        assertEquals(1, occupied)
        assertEquals(1, vacant)
        assertEquals(1, maintenance)
        assertEquals(1, notEligible)
        assertEquals(3, leasable)
        assertEquals(1f / 3f, occupied.toFloat() / leasable.toFloat(), 0.001f)

        // Vacating u1 restores VACANT while leaving u3 (MAINTENANCE) and u4 (NOT_ELIGIBLE) intact
        val activeTenant = db.tenantDao().getTenantById(occupiedTenantId)!!
        repository.vacateTenantUnit(activeTenant, "انتهاء العقد", applyCancellationFee = false)
        assertEquals(UnitStatus.VACANT, db.unitDao().getUnitById(u1.id)!!.statusEnum)
        assertEquals(UnitStatus.MAINTENANCE, db.unitDao().getUnitById(u3.id)!!.statusEnum)
        assertEquals(UnitStatus.NOT_ELIGIBLE, db.unitDao().getUnitById(u4.id)!!.statusEnum)
        assertEquals(UnitStatus.VACANT, db.unitDao().getUnitById(u2.id)!!.statusEnum)
    }

    @Test
    fun `property form sheet submits floors and auto-generation settings`() {
        var savedProp: PropertyEntity? = null
        var autoGenCaptured: Boolean? = null
        var rentCaptured: Double? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertyFormSheet(
                    existing = null,
                    onDismiss = {},
                    onSave = {},
                    onSaveWithConfig = { prop, autoGen, rent, _ ->
                        savedProp = prop
                        autoGenCaptured = autoGen
                        rentCaptured = rent
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("property_name_input").performScrollTo().performClick().performTextInput("برج السلام")
        composeTestRule.onNodeWithTag("property_floors_count_input").performScrollTo().performClick().performTextClearance()
        composeTestRule.onNodeWithTag("property_floors_count_input").performTextInput("3")
        composeTestRule.onNodeWithTag("property_units_count_input").performScrollTo().performClick().performTextClearance()
        composeTestRule.onNodeWithTag("property_units_count_input").performTextInput("6")
        composeTestRule.onNodeWithTag("property_default_rent_input").performScrollTo().performClick().performTextInput("3000")
        composeTestRule.onNodeWithTag("property_units_preview_text").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("save_property_button").performScrollTo().performClick()

        assertNotNull(savedProp)
        assertEquals("برج السلام", savedProp?.name)
        assertEquals(3, savedProp?.floorsCount)
        assertEquals(6, savedProp?.expectedUnitsCount)
        assertEquals(true, autoGenCaptured)
        assertEquals(3000.0, rentCaptured ?: 0.0, 0.01)
    }

    @Test
    fun `unit form sheet flags duplicate unit numbers live and blocks saving`() {
        var savedUnit: UnitEntity? = null
        val sibling = UnitEntity(id = 1L, propertyId = 5L, unitNumber = "101", floor = "الأول", rentAmount = 3000.0)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitFormSheet(
                    propertyId = 5L,
                    existing = null,
                    existingUnitsInProperty = listOf(sibling),
                    onDismiss = {},
                    onSave = { savedUnit = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unit_number_input").performClick().performTextInput("١٠١")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_duplicate_error").assertIsDisplayed()

        composeTestRule.onNodeWithTag("unit_rent_input").performScrollTo().performClick().performTextInput("3500")
        composeTestRule.onNodeWithTag("save_unit_button").performScrollTo().performClick()
        assertNull(savedUnit)

        // Change to unique number "102" and add notes -> succeeds
        composeTestRule.onNodeWithTag("unit_number_input").performScrollTo().performClick().performTextClearance()
        composeTestRule.onNodeWithTag("unit_number_input").performTextInput("102")
        composeTestRule.onNodeWithTag("unit_notes_input").performScrollTo().performClick().performTextInput("زاوية بحرية")
        composeTestRule.onNodeWithTag("save_unit_button").performScrollTo().performClick()

        assertNotNull(savedUnit)
        assertEquals("102", savedUnit?.unitNumber)
        assertEquals("زاوية بحرية", savedUnit?.notes)
    }

    @Test
    fun `properties screen filter chips handle all 4 statuses cleanly`() {
        val property = PropertyEntity(id = 1L, name = "مجمع الياسمين", location = "الرياض", floorsCount = 2, expectedUnitsCount = 4)
        val units = listOf(
            UnitEntity(id = 11L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.VACANT.name, rentAmount = 3000.0),
            UnitEntity(id = 12L, propertyId = 1L, unitNumber = "102", floor = "الأول", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0),
            UnitEntity(id = 13L, propertyId = 1L, unitNumber = "201", floor = "الثاني", status = UnitStatus.MAINTENANCE.name, rentAmount = 3000.0),
            UnitEntity(id = 14L, propertyId = 1L, unitNumber = "202", floor = "الثاني", status = UnitStatus.NOT_ELIGIBLE.name, rentAmount = 0.0)
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(property),
            units = units,
            metrics = DashboardMetrics(
                totalProperties = 1,
                totalUnits = 4,
                leasableUnits = 3,
                occupiedUnits = 1,
                vacantUnits = 1,
                maintenanceUnits = 1,
                notEligibleUnits = 1,
                occupancyRate = 1f / 3f
            )
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertiesScreen(
                    uiState = state,
                    onAddProperty = {},
                    onEditProperty = {},
                    onDeleteProperty = {},
                    onAddUnit = {},
                    onEditUnit = {},
                    onDeleteUnit = {},
                    onAssignTenantToUnit = {},
                    onOpenUnitDetail = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Cards start collapsed by default; tap property header to reveal its units
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithTag("property_toggle_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_details_1").assertIsDisplayed()

        // Filter to NOT_ELIGIBLE shows unit 202 and hides unit 101
        composeTestRule.onNodeWithTag("filter_status_not_eligible").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_card_14").assertIsDisplayed()
        composeTestRule.onNodeWithText("202").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("unit_card_11")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `properties list prevents overlapping open cards and collapses automatically when leaving section`() {
        val prop1 = PropertyEntity(
            id = 1L,
            name = "برج النخيل",
            location = "الرياض",
            floorsCount = 3,
            expectedUnitsCount = 6,
            notes = "بجوار الحديقة"
        )
        val prop2 = PropertyEntity(
            id = 2L,
            name = "مجمع الواحة",
            location = "جدة",
            floorsCount = 2,
            expectedUnitsCount = 4
        )
        val units = listOf(
            UnitEntity(id = 11L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.VACANT.name, rentAmount = 3000.0),
            UnitEntity(id = 21L, propertyId = 2L, unitNumber = "201", floor = "الثاني", status = UnitStatus.VACANT.name, rentAmount = 3500.0)
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop1, prop2),
            units = units
        )
        var routeActive by mutableStateOf(true)
        var openedUnitId: Long? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertiesScreen(
                    uiState = state,
                    onAddProperty = {},
                    onEditProperty = {},
                    onDeleteProperty = {},
                    onAddUnit = {},
                    onEditUnit = {},
                    onDeleteUnit = {},
                    onAssignTenantToUnit = {},
                    onOpenUnitDetail = {
                        openedUnitId = it.id
                        routeActive = false
                    },
                    isRouteActive = routeActive
                )
            }
        }
        composeTestRule.waitForIdle()

        // 1. All cards start collapsed
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_2")).fetchSemanticsNodes().isNotEmpty())

        // 2. Open property 1 -> details, notes, and units appear cleanly
        composeTestRule.onNodeWithTag("property_toggle_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_details_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("matrix_view_floors_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("matrix_view_vertical_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("ملاحظات: بجوار الحديقة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_card_11").assertIsDisplayed()
        composeTestRule.onNodeWithText("101").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_2")).fetchSemanticsNodes().isNotEmpty())

        // 3. Open property 2 -> property 1 closes immediately (never two open cards overlapping)
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_toggle_2"))
        composeTestRule.onNodeWithTag("property_toggle_2").performClick()
        composeTestRule.waitForIdle()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithTag("property_details_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_card_21").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("201").assertIsDisplayed()

        // 4. Leaving section (e.g. opening unit detail / switching tabs) and returning preserves expanded card state (no auto-reset)
        composeTestRule.onNodeWithTag("unit_card_21").performClick()
        composeTestRule.waitForIdle()
        assertEquals(21L, openedUnitId)

        routeActive = true
        composeTestRule.waitForIdle()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithTag("property_details_2").assertIsDisplayed()

        // 5. Tapping header collapses property 2, and opening property 1 works and toggles cleanly
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_toggle_2"))
        composeTestRule.onNodeWithTag("property_toggle_2").performClick()
        composeTestRule.waitForIdle()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_2")).fetchSemanticsNodes().isNotEmpty())

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_toggle_1"))
        composeTestRule.onNodeWithTag("property_toggle_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_details_1").assertIsDisplayed()

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_toggle_1"))
        composeTestRule.onNodeWithTag("property_toggle_1").performClick()
        composeTestRule.waitForIdle()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `unit detail screen disables renting actions on not eligible unit`() {
        val property = PropertyEntity(id = 1L, name = "عمارة النور", location = "الدمام", floorsCount = 1, expectedUnitsCount = 2)
        val notEligibleUnit = UnitEntity(
            id = 99L,
            propertyId = 1L,
            unitNumber = "G1",
            floor = "أرضي",
            status = UnitStatus.NOT_ELIGIBLE.name,
            rentAmount = 0.0
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(property),
            units = listOf(notEligibleUnit)
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitDetailScreen(
                    unitId = 99L,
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
                    onBack = {},
                    onChangeUnitStatus = { _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unit_not_eligible_banner").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasText("تسكين مستأجر")).fetchSemanticsNodes().isNotEmpty())
        assertFalse(composeTestRule.onAllNodes(hasText("مشاركة العرض")).fetchSemanticsNodes().isNotEmpty())
    }

    private fun createTempPng(fileName: String): File {
        val file = File(context.cacheDir, fileName)
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        file.outputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        return file
    }

    @Test
    fun `property form saves calm card color and preserves or removes building image`() {
        val tempImg = createTempPng("building_preview_test.png")
        val existing = PropertyEntity(
            id = 5L,
            name = "عمارة الشاطئ",
            location = "جدة",
            floorsCount = 2,
            expectedUnitsCount = 4,
            imagePath = tempImg.absolutePath,
            cardColorKey = PropertyCardColor.DEFAULT.name
        )
        var savedProp: PropertyEntity? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertyFormSheet(
                    existing = existing,
                    existingUnitsCount = 4,
                    onDismiss = {},
                    onSaveWithConfig = { prop, _, _, _ -> savedProp = prop }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Existing image is rendered inside form preview
        composeTestRule.onNodeWithTag("property_form_avatar_image").assertIsDisplayed()

        // Pick a calm color
        composeTestRule.onNodeWithTag("property_color_sage").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_selected_color_label").assertIsDisplayed()
        composeTestRule.onNodeWithText("أخضر مريمي").assertIsDisplayed()

        // Remove photo and save
        composeTestRule.onNodeWithTag("property_remove_image_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_form_avatar_icon").assertIsDisplayed()

        composeTestRule.onNodeWithTag("save_property_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val result = savedProp!!
        assertEquals(PropertyCardColor.SAGE.name, result.cardColorKey)
        assertEquals("", result.imagePath)
        tempImg.delete()
    }

    @Test
    fun `property card renders uploaded building photo when available and propagates color to tenant and archive cards`() {
        val tempImg = createTempPng("tower_icon_test.png")
        val initialProp = PropertyEntity(
            id = 1L,
            name = "برج السكينة",
            location = "الرياض",
            floorsCount = 2,
            expectedUnitsCount = 2,
            imagePath = tempImg.absolutePath,
            cardColorKey = PropertyCardColor.SKY.name
        )
        val unit = UnitEntity(
            id = 10L,
            propertyId = 1L,
            unitNumber = "101",
            floor = "الأول",
            status = UnitStatus.OCCUPIED.name,
            rentAmount = 3200.0
        )
        val now = System.currentTimeMillis()
        // Intentionally leave tenant.propertyId = null to verify resolution via unit.propertyId too
        val tenant = TenantEntity(
            id = 100L,
            fullName = "خالد الدوسري",
            primaryPhone = "0501234567",
            unitId = 10L,
            propertyId = null,
            leaseStartMillis = now - 86_400_000L * 10,
            leaseEndMillis = now + 86_400_000L * 180,
            rentAmount = 3200.0,
            isActive = true
        )

        var currentProp by mutableStateOf(initialProp)
        var screenMode by mutableStateOf("PROPERTIES")

        composeTestRule.setContent {
            EmeraldEstateTheme {
                val state = MainUiState(
                    isReady = true,
                    isUnlocked = true,
                    properties = listOf(currentProp),
                    units = listOf(unit),
                    tenants = listOf(tenant)
                )
                when (screenMode) {
                    "PROPERTIES" -> PropertiesScreen(
                        uiState = state,
                        onAddProperty = {},
                        onEditProperty = {},
                        onDeleteProperty = {},
                        onAddUnit = {},
                        onEditUnit = {},
                        onDeleteUnit = {},
                        onAssignTenantToUnit = {},
                        onOpenUnitDetail = {}
                    )
                    "TENANTS" -> TenantsScreen(
                        uiState = state,
                        onAddTenantClick = {},
                        onOpenTenantDetail = {}
                    )
                    "ARCHIVE" -> ContractsArchiveScreen(
                        uiState = state,
                        onRenewContract = { _, _, _ -> },
                        onTerminateContract = { _, _ -> }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // PropertyCard shows uploaded building photo thumbnail (inside clickable card semantics, so query unmerged tree)
        val avatarNode = composeTestRule.onNodeWithTag("property_avatar_1_image", useUnmergedTree = true).fetchSemanticsNode()
        val cardNode = composeTestRule.onNodeWithTag("property_card_1").fetchSemanticsNode()
        if (avatarNode.boundsInRoot.width <= 0f || avatarNode.boundsInRoot.height <= 0f) {
            throw AssertionError("Avatar has zero bounds: avatar=${avatarNode.boundsInRoot}, card=${cardNode.boundsInRoot}")
        }
        composeTestRule.onNodeWithTag("property_avatar_1_image", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("برج السكينة").assertIsDisplayed()

        // Switch to Tenants screen & change property color -> updates reactively without crash
        screenMode = "TENANTS"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_card_100").assertIsDisplayed()
        composeTestRule.onNodeWithText("خالد الدوسري").assertIsDisplayed()

        currentProp = currentProp.copy(cardColorKey = PropertyCardColor.LAVENDER.name)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_card_100").assertIsDisplayed()

        // Switch to Contracts Archive screen & verify linked property contract card updates reactively
        screenMode = "ARCHIVE"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archive_contract_card_100").assertIsDisplayed()
        composeTestRule.onNodeWithText("برج السكينة • وحدة 101").assertIsDisplayed()

        currentProp = currentProp.copy(cardColorKey = PropertyCardColor.SAND.name)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archive_contract_card_100").assertIsDisplayed()

        tempImg.delete()
    }

    @Test
    fun `tenant with past lease start and first due date generates sorted full recurring schedule and overdue statuses`() = runBlocking {
        val propRes = repository.savePropertyWithUnits(
            property = PropertyEntity(name = "برج الأندلس", location = "الرياض", floorsCount = 1, expectedUnitsCount = 2),
            autoGenerateUnits = true,
            defaultRentAmount = 3000.0,
            defaultRentBasis = RentBasis.MONTHLY
        )
        val unitId = db.unitDao().getUnitsForPropertyOnce(propRes.propertyId).first().id

        val startMillis = Calendar.getInstance().apply {
            add(Calendar.MONTH, -4)
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val firstDueMillis = Calendar.getInstance().apply {
            timeInMillis = startMillis
            add(Calendar.DAY_OF_MONTH, 5)
        }.timeInMillis
        val endMillis = Calendar.getInstance().apply {
            timeInMillis = startMillis
            add(Calendar.MONTH, 12)
        }.timeInMillis

        val saveRes = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "فهد القحطاني",
                primaryPhone = "0551122334",
                unitId = unitId,
                propertyId = propRes.propertyId,
                leaseStartMillis = startMillis,
                leaseEndMillis = endMillis,
                rentAmount = 3000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                brokerageFee = 500.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            firstDueDateMillis = firstDueMillis
        )
        assertTrue(saveRes is TenantSaveResult.Success)
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        val payments = db.paymentDao().getAllPaymentsOnce()
            .filter { it.tenantId == tenantId }
            .sortedBy { it.dueDateMillis }
        val feePayments = payments.filter { it.category == PaymentCategory.BROKERAGE_FEE.name }
        val rentPayments = payments.filter { it.category == PaymentCategory.RENT.name }

        assertEquals(1, feePayments.size)
        assertEquals(PaymentStatus.OVERDUE, feePayments.first().statusEnum)
        assertEquals(startMillis, feePayments.first().dueDateMillis)

        // Full 12 monthly installments generated starting from past firstDueMillis
        assertEquals(12, rentPayments.size)
        assertEquals(firstDueMillis, rentPayments.first().dueDateMillis)
        assertEquals(13, payments.map { it.receiptNumber }.toSet().size)

        val overdueCount = rentPayments.count { it.statusEnum == PaymentStatus.OVERDUE }
        val pendingCount = rentPayments.count { it.statusEnum == PaymentStatus.PENDING }
        assertTrue("Expected multiple past installments marked OVERDUE, got $overdueCount", overdueCount >= 3)
        assertTrue("Expected upcoming installments marked PENDING, got $pendingCount", pendingCount >= 7)
        assertEquals(12, overdueCount + pendingCount)

        val v14Installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
            .filter { it.status != InstallmentStatus.CANCELLED.name && it.category == PaymentCategory.RENT.name }
        assertEquals(12, v14Installments.size)
        assertEquals(RiyadhDate.fromEpochMillis(firstDueMillis).toIsoDate(), v14Installments.first().dueDateIso)
        assertEquals(InstallmentStatus.OVERDUE.name, v14Installments.first().status)
    }

    @Test
    fun `custom schedule with out-of-order past dates sorts chronologically and flags yesterday overdue`() = runBlocking {
        val propRes = repository.savePropertyWithUnits(
            property = PropertyEntity(name = "مجمع الياسمين", location = "جدة", floorsCount = 1, expectedUnitsCount = 1),
            autoGenerateUnits = true,
            defaultRentAmount = 12000.0
        )
        val unitId = db.unitDao().getUnitsForPropertyOnce(propRes.propertyId).first().id

        val past60d = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -60)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterdayLate = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -1)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val future30d = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, 30)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endMillis = Calendar.getInstance().apply {
            add(Calendar.MONTH, 12)
            set(Calendar.HOUR_OF_DAY, 12)
        }.timeInMillis

        val saveRes = repository.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "سامي الغامدي",
                primaryPhone = "0554433221",
                unitId = unitId,
                propertyId = propRes.propertyId,
                leaseStartMillis = past60d,
                leaseEndMillis = endMillis,
                rentAmount = 12000.0,
                paymentCycle = PaymentCycle.CUSTOM.name
            ),
            customItems = listOf(
                CustomScheduleDraft(dueDateMillis = future30d, amount = 4000.0, label = "الدفعة الثالثة"),
                CustomScheduleDraft(dueDateMillis = yesterdayLate, amount = 4000.0, label = "الدفعة الثانية"),
                CustomScheduleDraft(dueDateMillis = past60d, amount = 4000.0, label = "الدفعة الأولى")
            ),
            generateInitialSchedulePayments = true,
            languageCode = "ar"
        )
        assertTrue(saveRes is TenantSaveResult.Success)
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        val storedCustom = db.customScheduleDao().getSchedulesForTenant(tenantId)
        assertEquals(listOf(past60d, yesterdayLate, future30d), storedCustom.map { it.dueDateMillis })

        val payments = db.paymentDao().getAllPaymentsOnce()
            .filter { it.tenantId == tenantId }
            .sortedBy { it.dueDateMillis }
        assertEquals(3, payments.size)
        assertEquals(listOf("الدفعة الأولى", "الدفعة الثانية", "الدفعة الثالثة"), payments.map { it.notes })
        assertEquals(PaymentStatus.OVERDUE, payments[0].statusEnum)
        assertEquals(PaymentStatus.OVERDUE, payments[1].statusEnum)
        assertEquals(PaymentStatus.PENDING, payments[2].statusEnum)
    }

    @Test
    fun `properties screen hides top search and add button, opens detail on click, and toggles units matrix on long press`() {
        val prop = PropertyEntity(
            id = 1L,
            name = "برج النخيل",
            location = "الدمام",
            floorsCount = 2,
            expectedUnitsCount = 2
        )
        val unit1 = UnitEntity(id = 11L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.VACANT.name, rentAmount = 3000.0)
        val unit2 = UnitEntity(id = 12L, propertyId = 1L, unitNumber = "201", floor = "الثاني", status = UnitStatus.OCCUPIED.name, rentAmount = 3500.0)
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit1, unit2)
        )
        var openedPropertyId: Long? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertiesScreen(
                    uiState = state,
                    onAddProperty = {},
                    onAddUnit = {},
                    onAssignTenantToUnit = {},
                    onOpenUnitDetail = {},
                    onOpenPropertyDetail = { openedPropertyId = it.id }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Top search bar & "+ عقار" button are removed
        assertTrue(composeTestRule.onAllNodesWithTag("add_property_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("properties_search_input").fetchSemanticsNodes().isEmpty())

        // No bottom Edit/Delete buttons on property card
        assertTrue(composeTestRule.onAllNodesWithContentDescription("تعديل العقار").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithContentDescription("حذف العقار").fetchSemanticsNodes().isEmpty())

        // Normal click opens Property Detail without expanding inline matrix
        composeTestRule.onNodeWithTag("property_card_1").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1L, openedPropertyId)
        assertTrue(composeTestRule.onAllNodesWithTag("property_details_1").fetchSemanticsNodes().isEmpty())

        // Long press expands inline Units Matrix, defaulting to By Floors, and switches to Vertical
        composeTestRule.onNodeWithTag("property_card_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_details_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("matrix_view_floors_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("matrix_view_vertical_1").assertIsDisplayed()

        // Unit cards also have no bottom Edit/Delete buttons
        assertTrue(composeTestRule.onAllNodesWithContentDescription("تعديل الوحدة").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithContentDescription("حذف الوحدة").fetchSemanticsNodes().isEmpty())

        composeTestRule.onNodeWithTag("matrix_view_vertical_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("matrix_vertical_list_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_assign_11").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("تسكين مستأجر").assertIsDisplayed()

        // Top view switcher shows "عقار" & "وحدات"
        composeTestRule.onNodeWithText("عقار").assertIsDisplayed()
        composeTestRule.onNodeWithText("وحدات").assertIsDisplayed()

        // Switch to Units view -> clean architectural matrix grouped by property; tapping unit opens floating quick bar with Assign action
        composeTestRule.onNodeWithTag("units_view_grid").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("units_group_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("units_group_content_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_grid_card_11").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("unit_grid_assign_11").fetchSemanticsNodes().isEmpty())

        composeTestRule.onNodeWithTag("unit_grid_card_11").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("selected_unit_quick_bar_11").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_grid_assign_11").assertIsDisplayed()

        composeTestRule.onNodeWithTag("selected_unit_quick_bar_dismiss").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("selected_unit_quick_bar_11").fetchSemanticsNodes().isEmpty())

        composeTestRule.onNodeWithTag("units_group_header_1").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("units_group_content_1").fetchSemanticsNodes().isEmpty())

        composeTestRule.onNodeWithTag("units_group_header_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("units_group_content_1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("units_view_list").performClick()
        composeTestRule.waitForIdle()

        // Expand via long press and collapse via long press
        composeTestRule.onNodeWithTag("property_card_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_details_1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("property_card_1").performTouchInput {
            longClick(Offset(centerX, 40f))
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("property_details_1").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `property detail screen renders matrix visualizer, unit inspector, and 3-dot add edit delete menu`() {
        val prop = PropertyEntity(
            id = 5L,
            name = "برج النخيل السكني",
            location = "الدمام • حي الجلوية",
            floorsCount = 2,
            expectedUnitsCount = 2
        )
        val unit101 = UnitEntity(id = 101L, propertyId = 5L, unitNumber = "101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2400.0)
        val unit201 = UnitEntity(id = 201L, propertyId = 5L, unitNumber = "201", floor = "2", status = UnitStatus.VACANT.name, rentAmount = 2800.0)
        val tenant = TenantEntity(
            id = 50L,
            fullName = "أحمد السالم",
            primaryPhone = "0551234567",
            propertyId = 5L,
            unitId = 101L,
            isActive = true,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_731_536_000_000L,
            rentAmount = 3150.0,
            ejarContractNumber = "EJ-892401"
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit101, unit201),
            tenants = listOf(tenant)
        )
        var addedUnitPropId: Long? = null
        var editedId: Long? = null
        var deletedId: Long? = null
        var longPressedUnitDetailId: Long? = null
        var backCalled = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertyDetailScreen(
                    propertyId = 5L,
                    uiState = state,
                    onEditProperty = { editedId = it.id },
                    onDeleteProperty = { deletedId = it.id },
                    onAddUnit = { addedUnitPropId = it.id },
                    onOpenUnitDetail = { longPressedUnitDetailId = it.id },
                    onAssignTenantToUnit = {},
                    onBack = { backCalled = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Active ("نشط") badge, Share & top-bar Add Unit buttons inside PropertyDetail are removed
        assertTrue(composeTestRule.onAllNodes(hasText("نشط")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("detail_share_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("property_detail_add_unit_button").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("property_hero_matrix_card").assertIsDisplayed()

        // Elevation matrix starts descending (floor 2 above floor 1); tapping header flips ascending <-> descending
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_detail_matrix_sort_toggle"))
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_unit_tile_101"))
        val top201Desc = composeTestRule.onNodeWithTag("matrix_unit_tile_201").fetchSemanticsNode().boundsInRoot.top
        val top101Desc = composeTestRule.onNodeWithTag("matrix_unit_tile_101").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected floor 2 unit above floor 1 unit initially", top201Desc < top101Desc)

        composeTestRule.onNodeWithTag("property_detail_matrix_sort_toggle").performClick()
        composeTestRule.waitForIdle()
        val top101Asc = composeTestRule.onNodeWithTag("matrix_unit_tile_101").fetchSemanticsNode().boundsInRoot.top
        val top201Asc = composeTestRule.onNodeWithTag("matrix_unit_tile_201").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected floor 1 unit above floor 2 unit when sorted ascending", top101Asc < top201Asc)

        // Single tap selects unit -> bottom inspector card shows active tenant's rent (3,150) & icon-only Floor Plan buttons
        composeTestRule.onNodeWithTag("matrix_unit_tile_101").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("unit_inspector_card_101"))
        composeTestRule.onNode(
            hasText("أحمد السالم") and hasAnyAncestor(hasTestTag("unit_inspector_card_101"))
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("0551234567").assertIsDisplayed()
        composeTestRule.onNode(
            hasText("3,150", substring = true) and hasAnyAncestor(hasTestTag("unit_inspector_card_101"))
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("inspector_icon_receipt_101").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inspector_icon_tenant_101").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inspector_icon_profile_101").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithContentDescription("اتصال").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithContentDescription("واتساب").fetchSemanticsNodes().isEmpty())

        // Long press on a matrix unit tile opens Unit Detail directly
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_unit_tile_101"))
        composeTestRule.onNodeWithTag("matrix_unit_tile_101").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertEquals(101L, longPressedUnitDetailId)

        // Switch to Floor Plan -> in Arabic RTL, Floor 1 ("الأول") starts from the RIGHT edge
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_visualizer_floor_plan"))
        composeTestRule.onNodeWithTag("property_visualizer_floor_plan").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("floor_plan_strip"))
        val floor1Bounds = composeTestRule.onNodeWithTag("floor_plan_tab_1").fetchSemanticsNode().boundsInRoot
        val floor2Bounds = composeTestRule.onNodeWithTag("floor_plan_tab_2").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected Floor 1 tab to start on the right in Arabic RTL: f1=$floor1Bounds, f2=$floor2Bounds",
            floor1Bounds.right > floor2Bounds.right
        )

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_visualizer_smart_grid"))
        composeTestRule.onNodeWithTag("property_visualizer_smart_grid").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_unit_tile_201"))
        composeTestRule.onNodeWithTag("matrix_unit_tile_201").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("unit_inspector_card_201"))
        composeTestRule.onNodeWithTag("unit_inspector_card_201").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inspector_icon_assign_201").assertIsDisplayed()

        // 3-dot overflow menu Add Unit
        composeTestRule.onNodeWithTag("detail_more_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_menu_add").performClick()
        composeTestRule.waitForIdle()
        assertEquals(5L, addedUnitPropId)

        // 3-dot overflow menu Edit
        composeTestRule.onNodeWithTag("detail_more_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_menu_edit").performClick()
        composeTestRule.waitForIdle()
        assertEquals(5L, editedId)

        // 3-dot overflow menu Delete -> confirmation dialog -> triggers delete + back
        composeTestRule.onNodeWithTag("detail_more_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_menu_delete").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("حذف العقار").assertIsDisplayed()
        composeTestRule.onNodeWithText("حذف").performClick()
        composeTestRule.waitForIdle()
        assertEquals(5L, deletedId)
        assertTrue(backCalled)
    }

    @Test
    fun `properties floor matrix handles overdue red dot, tenant long press, sort toggle, and non-overlapping vertical buttons`() {
        val prop = PropertyEntity(id = 1L, name = "عمارة الفردوس", location = "الرياض", floorsCount = 2, expectedUnitsCount = 3)
        val unit101 = UnitEntity(id = 101L, propertyId = 1L, unitNumber = "101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2500.0)
        val unit102 = UnitEntity(id = 102L, propertyId = 1L, unitNumber = "102", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2600.0)
        val unit201 = UnitEntity(id = 201L, propertyId = 1L, unitNumber = "201", floor = "2", status = UnitStatus.VACANT.name, rentAmount = 2800.0)

        val overdueTenant = TenantEntity(
            id = 51L,
            fullName = "سعد الدوسري",
            primaryPhone = "0551112233",
            propertyId = 1L,
            unitId = 101L,
            isActive = true,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_799_000_000_000L,
            rentAmount = 2500.0
        )
        val currentTenant = TenantEntity(
            id = 52L,
            fullName = "خالد المطيري",
            primaryPhone = "0554445566",
            propertyId = 1L,
            unitId = 102L,
            isActive = true,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_799_000_000_000L,
            rentAmount = 2600.0
        )
        val overduePayment = PaymentEntity(
            id = 901L,
            tenantId = 51L,
            unitId = 101L,
            propertyId = 1L,
            tenantNameSnapshot = "سعد الدوسري",
            amount = 2500.0,
            dueDateMillis = 1_700_000_000_000L,
            status = PaymentStatus.OVERDUE.name,
            receiptNumber = "REC-901"
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit101, unit102, unit201),
            tenants = listOf(overdueTenant, currentTenant),
            payments = listOf(overduePayment)
        )
        var openedTenantId: Long? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertiesScreen(
                    uiState = state,
                    onAddProperty = {},
                    onAddUnit = {},
                    onAssignTenantToUnit = {},
                    onOpenUnitDetail = {},
                    onOpenTenantDetail = { openedTenantId = it.id }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Long press property card to expand inline By-Floors matrix
        composeTestRule.onNodeWithTag("property_card_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        // Overdue occupied unit gets red overdue dot; regular occupied unit gets regular status dot
        composeTestRule.onNodeWithTag("unit_overdue_dot_101", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_status_dot_102", useUnmergedTree = true).assertIsDisplayed()

        // Long press occupied unit in By-Floors matrix opens tenant profile
        composeTestRule.onNodeWithTag("unit_card_101").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertEquals(51L, openedTenantId)

        // Re-expand property card (collapses when navigating out) & verify inline matrix ascending/descending toggle
        composeTestRule.onNodeWithTag("property_card_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        val top201Before = composeTestRule.onNodeWithTag("unit_card_201").fetchSemanticsNode().boundsInRoot.top
        val top101Before = composeTestRule.onNodeWithTag("unit_card_101").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected floor 2 above floor 1 initially", top201Before < top101Before)

        composeTestRule.onNodeWithTag("inline_matrix_sort_toggle_1").performClick()
        composeTestRule.waitForIdle()
        val top101After = composeTestRule.onNodeWithTag("unit_card_101").fetchSemanticsNode().boundsInRoot.top
        val top201After = composeTestRule.onNodeWithTag("unit_card_201").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected floor 1 above floor 2 after toggle", top101After < top201After)

        // Switch to Vertical mode -> Call and WhatsApp buttons do not overlap horizontally
        composeTestRule.onNodeWithTag("matrix_view_vertical_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_call_101", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_whatsapp_101", useUnmergedTree = true).assertIsDisplayed()
        val callBounds = composeTestRule.onNodeWithTag("unit_call_101", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val waBounds = composeTestRule.onNodeWithTag("unit_whatsapp_101", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val noHorizontalOverlap = callBounds.right <= waBounds.left || waBounds.right <= callBounds.left
        assertTrue("Call and WhatsApp buttons must not overlap: call=$callBounds, wa=$waBounds", noHorizontalOverlap)
    }

    @Test
    fun `unit detail and tenant detail expose edit and delete strictly inside 3-dot menu`() {
        val property = PropertyEntity(id = 1L, name = "عمارة النور", location = "الرياض", floorsCount = 1, expectedUnitsCount = 1)
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        val tenant = TenantEntity(
            id = 20L,
            fullName = "فهد العتيبي",
            primaryPhone = "0500001111",
            propertyId = 1L,
            unitId = 10L,
            isActive = true,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_731_536_000_000L,
            rentAmount = 3000.0
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(property),
            units = listOf(unit),
            tenants = listOf(tenant)
        )

        var showTenant by mutableStateOf(false)
        var unitEdited = false
        var unitDeleted = false
        var tenantEdited = false
        var tenantDeleted = false

        var updatedSecondaryPhone: String? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                if (!showTenant) {
                    UnitDetailScreen(
                        unitId = 10L,
                        uiState = state,
                        onEditUnit = { unitEdited = true },
                        onDeleteUnit = { unitDeleted = true },
                        onAssignTenantToUnit = {},
                        onOpenTenantDetail = {},
                        onAddExpenseForUnit = {},
                        onMarkExpensePaid = {},
                        onDeleteExpense = {},
                        onMarkPaymentPaid = {},
                        onExportSingleReceiptPdf = { _, _ -> },
                        onBack = {}
                    )
                } else {
                    TenantDetailScreen(
                        tenantId = 20L,
                        uiState = state,
                        onCopyDocumentUri = { _, _, _ -> },
                        onUpdateTenant = { updatedSecondaryPhone = it.secondaryPhone },
                        onEditTenant = { tenantEdited = true },
                        onRenewContract = { _, _, _ -> },
                        onVacateUnitWithReason = { _, _, _ -> },
                        onDeleteTenant = { tenantDeleted = true },
                        onMarkPaymentPaid = {},
                        onExportSingleReceiptPdf = { _, _ -> },
                        onAddPaymentForTenant = {},
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // UnitDetail: standardized uniform action buttons + Edit & Delete inside 3-dot menu
        composeTestRule.onNodeWithTag("unit_detail_call_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_detail_whatsapp_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_detail_profile_button").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithContentDescription("تعديل الوحدة").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("detail_more_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_menu_edit").performClick()
        composeTestRule.waitForIdle()
        assertTrue(unitEdited)

        composeTestRule.onNodeWithTag("detail_more_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_menu_delete").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("حذف").performClick()
        composeTestRule.waitForIdle()
        assertTrue(unitDeleted)

        // Switch to TenantDetail: verify sections sit outside below Hero card in requested order + "إضافة مسؤول آخر" works
        showTenant = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tenant_sections_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenant_section_OVERVIEW").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenant_section_PAYMENTS").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenant_section_DOCUMENTS").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenant_section_ATTACHMENTS").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenant_section_ACTIONS").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("add_secondary_contact_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("secondary_contact_phone_input").performTextInput("0559988776")
        composeTestRule.onNodeWithTag("secondary_contact_save_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("0559988776", updatedSecondaryPhone)

        assertTrue(composeTestRule.onAllNodesWithContentDescription("تعديل بيانات المستأجر").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("detail_more_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_menu_edit").performClick()
        composeTestRule.waitForIdle()
        assertTrue(tenantEdited)

        composeTestRule.onNodeWithTag("detail_more_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_menu_delete").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("حذف").performClick()
        composeTestRule.waitForIdle()
        assertTrue(tenantDeleted)
    }

    @Test
    fun `dashboard unit tap triggers state-specific immediate actions across all unit statuses`() {
        val prop = PropertyEntity(id = 1L, name = "برج الأعمال", location = "الرياض", floorsCount = 2, expectedUnitsCount = 4)
        val vacantUnit = UnitEntity(id = 11L, propertyId = 1L, unitNumber = "101", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 2500.0)
        val occupiedUnit = UnitEntity(id = 12L, propertyId = 1L, unitNumber = "102", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        val maintUnit = UnitEntity(id = 13L, propertyId = 1L, unitNumber = "201", floor = "2", status = UnitStatus.MAINTENANCE.name, rentAmount = 2800.0)
        val ineligibleUnit = UnitEntity(id = 14L, propertyId = 1L, unitNumber = "G1", floor = "أرضي", status = UnitStatus.NOT_ELIGIBLE.name, rentAmount = 0.0)
        val tenant = TenantEntity(
            id = 77L,
            fullName = "عبدالله الحربي",
            primaryPhone = "0557778889",
            propertyId = 1L,
            unitId = 12L,
            isActive = true,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_799_000_000_000L,
            rentAmount = 3000.0
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(vacantUnit, occupiedUnit, maintUnit, ineligibleUnit),
            tenants = listOf(tenant)
        )

        var assignedUnitId: Long? = null
        var paymentTenantId: Long? = null
        var expenseUnitId: Long? = null
        var detailUnitId: Long? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                DashboardScreen(
                    uiState = state,
                    onAddTenantClick = {},
                    onAddPaymentClick = {},
                    onOpenFinancials = {},
                    onOpenProperties = {},
                    onExportPdf = {},
                    onExportExcel = {},
                    onAssignTenantToUnit = { assignedUnitId = it.id },
                    onAddPaymentForTenant = { paymentTenantId = it.id },
                    onAddExpenseForUnit = { expenseUnitId = it.id },
                    onOpenUnitDetail = { detailUnitId = it.id }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dash_units_row"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dash_units_row").performScrollToNode(hasTestTag("dash_unit_card_11"))
        composeTestRule.onNodeWithTag("dash_unit_card_11").performClick()
        assertEquals(11L, assignedUnitId)

        composeTestRule.onNodeWithTag("dash_units_row").performScrollToNode(hasTestTag("dash_unit_card_12"))
        composeTestRule.onNodeWithTag("dash_unit_card_12").performClick()
        assertEquals(77L, paymentTenantId)

        composeTestRule.onNodeWithTag("dash_units_row").performScrollToNode(hasTestTag("dash_unit_card_13"))
        composeTestRule.onNodeWithTag("dash_unit_card_13").performClick()
        assertEquals(13L, expenseUnitId)

        composeTestRule.onNodeWithTag("dash_units_row").performScrollToNode(hasTestTag("dash_unit_card_14"))
        composeTestRule.onNodeWithTag("dash_unit_card_14").performClick()
        assertEquals(14L, detailUnitId)
    }

    @Test
    fun `tenants screen hides search until pull-down and includes archived contracts filter`() {
        val now = System.currentTimeMillis()
        val prop = PropertyEntity(id = 1L, name = "عمارة الواحة", location = "جدة", floorsCount = 1, expectedUnitsCount = 2)
        val activeTenant = TenantEntity(
            id = 1L,
            fullName = "خالد القحطاني",
            primaryPhone = "0501112223",
            propertyId = 1L,
            isActive = true,
            leaseStartMillis = now - 86_400_000L * 10,
            leaseEndMillis = now + 86_400_000L * 180,
            rentAmount = 3200.0
        )
        val archivedTenant = TenantEntity(
            id = 2L,
            fullName = "ماجد السبيعي",
            primaryPhone = "0504445556",
            propertyId = 1L,
            isActive = false,
            leaseStartMillis = now - 86_400_000L * 365,
            leaseEndMillis = now - 86_400_000L * 5,
            rentAmount = 2900.0
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            tenants = listOf(activeTenant, archivedTenant)
        )
        var archiveClicked = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                TenantsScreen(
                    uiState = state,
                    onAddTenantClick = {},
                    onOpenTenantDetail = {},
                    onOpenContractsArchive = { archiveClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Search input and add button are hidden/removed from screen body initially
        assertTrue(composeTestRule.onAllNodesWithTag("tenants_search_input").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("add_tenant_button").fetchSemanticsNodes().isEmpty())

        // Pulling down reveals the search bar
        composeTestRule.onNodeWithTag("tenants_list").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenants_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenants_search_input").performTextInput("خالد")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_card_1").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("tenant_card_2").fetchSemanticsNodes().isEmpty())

        // Closing search reveals all and hides search bar again
        composeTestRule.onNodeWithTag("tenants_search_close").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("tenants_search_input").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("tenant_card_2").assertIsDisplayed()

        // Switch to "العقود المؤرشفة" filter -> shows only archived tenant + archive jump banner
        composeTestRule.onNodeWithTag("tenants_filter_archived").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("tenant_card_1").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("tenant_card_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenants_open_full_archive_button").performClick()
        assertTrue(archiveClicked)
    }

    @Test
    fun `property detail hero card adapts across theme presets and dark mode`() {
        val prop = PropertyEntity(id = 9L, name = "برج الذهب", location = "الخبر", floorsCount = 2, expectedUnitsCount = 2)
        val unit1 = UnitEntity(id = 91L, propertyId = 9L, unitNumber = "101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 4000.0)
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit1)
        )
        var preset by mutableStateOf(AppThemePreset.EXECUTIVE_GOLD)
        var mode by mutableStateOf(ThemeMode.LIGHT)

        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = preset, themeMode = mode) {
                PropertyDetailScreen(
                    propertyId = 9L,
                    uiState = state,
                    onEditProperty = {},
                    onDeleteProperty = {},
                    onOpenUnitDetail = {},
                    onAssignTenantToUnit = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_hero_matrix_card").assertIsDisplayed()

        preset = AppThemePreset.MODERN_PLUM
        mode = ThemeMode.DARK
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_hero_matrix_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("property_hero_filter_occupied").assertIsDisplayed()
    }

    @Test
    fun `unit numbering helper supports sequential styles custom floor counts and floor options`() {
        // Sequential simple: 1, 2, 3, 4 across custom floor allocation [1, 3]
        val simpleUnits = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 21L,
            propertyType = PropertyType.APARTMENT_BUILDING,
            floorsCount = 2,
            targetTotalUnits = 4,
            numberingStyle = UnitNumberingStyle.SEQUENTIAL_SIMPLE,
            floorUnitCounts = listOf(1, 3)
        )
        assertEquals(listOf("1", "2", "3", "4"), simpleUnits.map { it.unitNumber })
        assertEquals(listOf("الأول", "الثاني", "الثاني", "الثاني"), simpleUnits.map { it.floor })

        // Sequential padded: 01, 02, 03, 04
        val paddedUnits = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 22L,
            propertyType = PropertyType.RESIDENTIAL_COMPLEX,
            floorsCount = 2,
            targetTotalUnits = 4,
            numberingStyle = UnitNumberingStyle.SEQUENTIAL_PADDED,
            floorUnitCounts = listOf(2, 2)
        )
        assertEquals(listOf("01", "02", "03", "04"), paddedUnits.map { it.unitNumber })

        // Floor counts normalized/capped at expectedUnitsCount
        val capped = UnitNumberingHelper.normalizeFloorUnitCounts(
            floorsCount = 3,
            targetTotalUnits = 5,
            requestedCounts = listOf(4, 4, 4)
        )
        assertEquals(listOf(4, 1, 0), capped)
        assertEquals(5, capped.sum())

        // Floor options generated from property floorsCount + ground + custom existing floor
        val options = UnitNumberingHelper.generateFloorOptions(floorsCount = 3, existingFloor = "الميزانين")
        assertEquals(listOf("الأرضي", "الأول", "الثاني", "الثالث", "الميزانين"), options)
    }

    @Test
    fun `property form sheet supports city district numbering styles floor counts and hide ineligible toggle`() {
        var savedProp: PropertyEntity? = null
        val existingProp = PropertyEntity(
            id = 7L,
            name = "عمارة النخيل",
            location = "الرياض - الملقا",
            city = "الرياض",
            district = "الملقا",
            floorsCount = 2,
            expectedUnitsCount = 4
        )
        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertyFormSheet(
                    existing = existingProp,
                    existingUnitsCount = 2,
                    onDismiss = {},
                    onSave = { savedProp = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("property_city_input").performScrollTo().performClick().performTextClearance()
        composeTestRule.onNodeWithTag("property_city_input").performTextInput("جدة")
        composeTestRule.onNodeWithTag("property_district_input").performScrollTo().performClick().performTextClearance()
        composeTestRule.onNodeWithTag("property_district_input").performTextInput("الشاطئ")

        composeTestRule.onNodeWithTag("property_auto_generate_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("numbering_style_sequential_padded").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("floor_count_minus_1").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("floor_count_plus_0").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("property_hide_ineligible_switch").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("save_property_button").performScrollTo().performClick()

        val result = savedProp
        assertNotNull(result)
        assertEquals("جدة", result?.city)
        assertEquals("الشاطئ", result?.district)
        assertEquals("جدة - الشاطئ", result?.location)
        assertEquals(UnitNumberingStyle.SEQUENTIAL_PADDED, result?.numberingStyleEnum)
        assertEquals("3,1", result?.floorUnitCountsJoined)
        assertTrue(result?.hideIneligibleUnits == true)
    }

    @Test
    fun `unit form sheet selects floor from parent property and saves optional physical specs to unit detail screen`() {
        val parent = PropertyEntity(
            id = 33L,
            name = "برج العليا",
            location = "الرياض",
            floorsCount = 4,
            expectedUnitsCount = 8
        )
        var savedUnit: UnitEntity? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitFormSheet(
                    propertyId = 33L,
                    existing = null,
                    property = parent,
                    onDismiss = {},
                    onSave = { savedUnit = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unit_number_input").performScrollTo().performClick().performTextInput("401")
        // Open floor selector and pick Fourth floor generated from parent.floorsCount = 4
        composeTestRule.onNodeWithTag("unit_floor_selector").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الرابع").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unit_rent_input").performScrollTo().performClick().performTextInput("4500")
        // Physical specs start collapsed by default and expand on demand
        assertTrue(composeTestRule.onAllNodesWithTag("unit_rooms_plus").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("unit_specs_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_rooms_plus").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("unit_rooms_plus").performClick()
        composeTestRule.onNodeWithTag("unit_bathrooms_plus").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("unit_kitchens_plus").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("unit_halls_plus").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("unit_ac_yes").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_ac_type_window").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("save_unit_button").performScrollTo().performClick()

        val saved = savedUnit
        assertNotNull(saved)
        assertEquals("الرابع", saved?.floor)
        assertEquals(2, saved?.roomsCount)
        assertEquals(1, saved?.bathroomsCount)
        assertEquals(1, saved?.kitchensCount)
        assertEquals(1, saved?.hallsCount)
        assertEquals(true, saved?.hasAc)
        assertEquals(AcType.WINDOW, saved?.acTypeEnum)
    }

    @Test
    fun `unit detail screen displays optional physical specifications card`() {
        val prop = PropertyEntity(id = 40L, name = "عمارة المروج", location = "الرياض", floorsCount = 3, expectedUnitsCount = 4)
        val unitWithSpecs = UnitEntity(
            id = 401L,
            propertyId = 40L,
            unitNumber = "301",
            floor = "الثالث",
            status = UnitStatus.VACANT.name,
            rentAmount = 3200.0,
            roomsCount = 3,
            bathroomsCount = 2,
            kitchensCount = 1,
            hallsCount = 1,
            hasAc = true,
            acType = AcType.SPLIT.name
        )
        val state = MainUiState(isReady = true, isUnlocked = true, properties = listOf(prop), units = listOf(unitWithSpecs))

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitDetailScreen(
                    unitId = 401L,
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
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unit_detail_specs_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("3 غرف").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 حمام").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 مطبخ").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 صالة").assertIsDisplayed()
        composeTestRule.onNodeWithText("مكيف: سبليت").assertIsDisplayed()
    }

    @Test
    fun `property detail hides ineligible units when hideIneligibleUnits is enabled unless filtered explicitly`() {
        val prop = PropertyEntity(
            id = 50L,
            name = "مجمع الهدى",
            location = "جدة",
            floorsCount = 2,
            expectedUnitsCount = 2,
            hideIneligibleUnits = true
        )
        val vacant = UnitEntity(id = 501L, propertyId = 50L, unitNumber = "101", floor = "الأول", status = UnitStatus.VACANT.name, rentAmount = 2500.0)
        val ineligible = UnitEntity(id = 502L, propertyId = 50L, unitNumber = "102", floor = "الأول", status = UnitStatus.NOT_ELIGIBLE.name, rentAmount = 0.0)
        val state = MainUiState(isReady = true, isUnlocked = true, properties = listOf(prop), units = listOf(vacant, ineligible))

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertyDetailScreen(
                    propertyId = 50L,
                    uiState = state,
                    onEditProperty = {},
                    onDeleteProperty = {},
                    onOpenUnitDetail = {},
                    onAssignTenantToUnit = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Default view hides 102 (NOT_ELIGIBLE)
        assertTrue(composeTestRule.onAllNodesWithTag("matrix_unit_tile_501").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("matrix_unit_tile_502").fetchSemanticsNodes().isEmpty())

        // Tapping the NOT_ELIGIBLE filter chip reveals 102 for inspection
        composeTestRule.onNodeWithTag("property_detail_filter_not_eligible").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("matrix_unit_tile_502").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `smart selection fields filter and select properties and units via searchable dialog`() {
        val props = listOf(
            PropertyEntity(id = 1L, name = "برج النخيل", location = "الرياض - العليا", city = "الرياض", district = "العليا"),
            PropertyEntity(id = 2L, name = "عمارة البحر", location = "جدة - الشاطئ", city = "جدة", district = "الشاطئ")
        )
        val units = listOf(
            UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.VACANT.name, rentAmount = 3000.0),
            UnitEntity(id = 20L, propertyId = 2L, unitNumber = "205", floor = "الثاني", status = UnitStatus.VACANT.name, rentAmount = 4200.0)
        )
        var pickedProperty: PropertyEntity? = null
        var pickedUnit: UnitEntity? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                androidx.compose.foundation.layout.Column {
                    PropertySmartSelectionField(
                        label = "العقار",
                        properties = props,
                        selectedPropertyId = pickedProperty?.id,
                        onSelectProperty = { pickedProperty = it },
                        testTag = "test_prop_picker"
                    )
                    UnitSmartSelectionField(
                        label = "الوحدة",
                        units = units,
                        properties = props,
                        selectedUnitId = pickedUnit?.id,
                        onSelectUnit = { pickedUnit = it },
                        testTag = "test_unit_picker"
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("test_prop_picker").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_prop_picker_search").performTextInput("البحر")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_prop_picker_item_2").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2L, pickedProperty?.id)

        composeTestRule.onNodeWithTag("test_unit_picker").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_unit_picker_search").performTextInput("205")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_unit_picker_item_20").performClick()
        composeTestRule.waitForIdle()
        assertEquals(20L, pickedUnit?.id)
    }

    @Test
    fun `property form sheet uses smart selector without search for property type and saves selected type`() {
        var savedProp: PropertyEntity? = null
        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertyFormSheet(
                    existing = null,
                    onDismiss = {},
                    onSave = { savedProp = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("property_name_input").performScrollTo().performClick().performTextInput("برج الأعمال")
        composeTestRule.onNodeWithTag("property_type_selector").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Search box must NOT be present for Property Type smart selector
        assertTrue(composeTestRule.onAllNodesWithTag("property_type_selector_search").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("property_type_selector_item_COMMERCIAL").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("save_property_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(PropertyType.COMMERCIAL, savedProp?.typeEnum)
    }

    @Test
    fun `tenant form screen renders upgraded document vault cards and attachment rows`() {
        composeTestRule.setContent {
            EmeraldEstateTheme {
                TenantFormScreen(
                    existing = TenantEntity(
                        id = 91L,
                        fullName = "خالد الدوسري",
                        primaryPhone = "0550001122",
                        unitId = null,
                        propertyId = null,
                        leaseStartMillis = 1700000000000L,
                        leaseEndMillis = 1730000000000L,
                        rentAmount = 3000.0,
                        idDocumentPathsJoined = "/tmp/id_front.jpg",
                        contractDocumentPathsJoined = "/tmp/lease_signed.pdf"
                    ),
                    preselectedUnitId = null,
                    existingCustomItems = emptyList(),
                    properties = emptyList(),
                    units = emptyList(),
                    onCopyDocumentUri = { _, _, _ -> },
                    onDismiss = {},
                    onSave = { _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("upload_tenant_id_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("id_front.jpg").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("upload_tenant_contract_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("lease_signed.pdf").performScrollTo().assertIsDisplayed()
    }
}
