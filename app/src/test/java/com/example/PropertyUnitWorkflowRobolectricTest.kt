package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertySaveResult
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitNumberingHelper
import com.example.data.local.UnitSaveResult
import com.example.data.local.UnitStatus
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.screens.ContractsArchiveScreen
import com.example.ui.screens.PropertiesScreen
import com.example.ui.screens.PropertyFormSheet
import com.example.ui.screens.TenantsScreen
import com.example.ui.screens.UnitDetailScreen
import com.example.ui.screens.UnitFormSheet
import com.example.ui.theme.EmeraldEstateTheme
import java.io.File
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
        composeTestRule.onNodeWithText("وحدة 202").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasText("وحدة 101")).fetchSemanticsNodes().isNotEmpty())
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
        composeTestRule.onNodeWithText("تفاصيل العقار").assertIsDisplayed()
        composeTestRule.onNodeWithText("ملاحظات: بجوار الحديقة").assertIsDisplayed()
        composeTestRule.onNodeWithText("وحدة 101").assertIsDisplayed()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_2")).fetchSemanticsNodes().isNotEmpty())

        // 3. Open property 2 -> property 1 closes immediately (never two open cards overlapping)
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_toggle_2"))
        composeTestRule.onNodeWithTag("property_toggle_2").performClick()
        composeTestRule.waitForIdle()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithTag("property_details_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_card_21").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("وحدة 201").assertIsDisplayed()

        // 4. Leaving section (e.g. opening unit detail / switching tabs) and returning keeps cards collapsed
        composeTestRule.onNodeWithTag("unit_card_21").performClick()
        composeTestRule.waitForIdle()
        assertEquals(21L, openedUnitId)

        routeActive = true
        composeTestRule.waitForIdle()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_1")).fetchSemanticsNodes().isNotEmpty())
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_details_2")).fetchSemanticsNodes().isNotEmpty())

        // 5. Opening property 1 again works and tapping header again collapses it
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
}
