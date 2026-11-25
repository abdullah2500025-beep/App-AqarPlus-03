package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.local.CompanySettings
import com.example.data.local.LeadStatus
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.components.FloorMatrixHelper
import com.example.ui.screens.PropertyDetailScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.LocalAppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EngineeringMatrixRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `floor sorting handles basement ground mezzanine numbered floors annex and roof`() {
        val ranks = listOf(
            "قبو 2" to FloorMatrixHelper.extractFloorSortRank("قبو 2"),
            "قبو 1" to FloorMatrixHelper.extractFloorSortRank("قبو 1"),
            "الأرضي" to FloorMatrixHelper.extractFloorSortRank("الأرضي"),
            "ميزانين" to FloorMatrixHelper.extractFloorSortRank("ميزانين"),
            "الأول" to FloorMatrixHelper.extractFloorSortRank("الأول"),
            "الثاني" to FloorMatrixHelper.extractFloorSortRank("الثاني"),
            "ملحق" to FloorMatrixHelper.extractFloorSortRank("ملحق"),
            "سطح" to FloorMatrixHelper.extractFloorSortRank("سطح")
        )
        for (i in 0 until ranks.size - 1) {
            assertTrue(
                "Expected ${ranks[i].first} (${ranks[i].second}) < ${ranks[i + 1].first} (${ranks[i + 1].second})",
                ranks[i].second < ranks[i + 1].second
            )
        }
        assertEquals("G", FloorMatrixHelper.floorBadgeShortLabel("الأرضي", "en"))
        assertEquals("أرضي", FloorMatrixHelper.floorBadgeShortLabel("الأرضي", "ar"))
        assertEquals("B2", FloorMatrixHelper.floorBadgeShortLabel("قبو 2", "en"))
        assertEquals("M", FloorMatrixHelper.floorBadgeShortLabel("ميزانين", "en"))
        assertEquals("RF", FloorMatrixHelper.floorBadgeShortLabel("سطح", "en"))
        assertEquals("AX", FloorMatrixHelper.floorBadgeShortLabel("ملحق", "en"))
    }

    @Test
    fun `large building starts collapsed except top floor expands all on toggle and supports quick bar navigation`() {
        val prop = PropertyEntity(
            id = 10L,
            name = "برج الأفق",
            location = "الرياض - العليا",
            propertyType = PropertyType.MIXED.name,
            floorsCount = 6,
            expectedUnitsCount = 8
        )
        val units = listOf(
            UnitEntity(id = 1L, propertyId = 10L, unitNumber = "مستودع B1", floor = "قبو 1", status = UnitStatus.VACANT.name, rentAmount = 1500.0),
            UnitEntity(id = 2L, propertyId = 10L, unitNumber = "مكتب G1", floor = "الأرضي", status = UnitStatus.OCCUPIED.name, rentAmount = 4000.0),
            UnitEntity(id = 3L, propertyId = 10L, unitNumber = "مكتب G2", floor = "الأرضي", status = UnitStatus.MAINTENANCE.name, rentAmount = 3500.0),
            UnitEntity(id = 4L, propertyId = 10L, unitNumber = "M1", floor = "ميزانين", status = UnitStatus.VACANT.name, rentAmount = 2800.0),
            UnitEntity(id = 5L, propertyId = 10L, unitNumber = "101", floor = "الأول", status = UnitStatus.OCCUPIED.name, rentAmount = 2500.0),
            UnitEntity(id = 6L, propertyId = 10L, unitNumber = "201", floor = "الثاني", status = UnitStatus.VACANT.name, rentAmount = 2600.0),
            UnitEntity(id = 7L, propertyId = 10L, unitNumber = "ملحق 1", floor = "ملحق", status = UnitStatus.OCCUPIED.name, rentAmount = 3200.0)
        )
        val multiUnitTenant = TenantEntity(
            id = 50L,
            fullName = "صالح باوزير",
            primaryPhone = "0550001111",
            unitId = 2L,
            linkedUnitIdsJoined = "5",
            propertyId = 10L,
            leaseStartMillis = 1000L,
            leaseEndMillis = 9999999999L,
            rentAmount = 4000.0,
            isActive = true
        )
        val extraRole = PersonUnitRoleEntity(
            id = 70L,
            tenantId = 50L,
            unitId = 2L,
            role = UnitPersonRole.CONTACT_PERSON.name,
            personName = "خالد المندوب"
        )
        val lead = MarketingLeadEntity(
            id = 80L,
            fullName = "فهد العمري",
            primaryPhone = "0558889999",
            propertyId = 10L,
            unitId = 6L,
            status = LeadStatus.VIEWING_SCHEDULED.name
        )

        var openedUnitDetailId: Long? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar", LocalLayoutDirection provides LayoutDirection.Rtl) {
                    PropertyDetailScreen(
                        propertyId = 10L,
                        uiState = MainUiState(
                            isReady = true,
                            isUnlocked = true,
                            properties = listOf(prop),
                            units = units,
                            tenants = listOf(multiUnitTenant),
                            personUnitRoles = listOf(extraRole),
                            marketingLeads = listOf(lead),
                            settings = CompanySettings(languageCode = "ar")
                        ),
                        onEditProperty = {},
                        onDeleteProperty = {},
                        onOpenUnitDetail = { openedUnitDetailId = it.id },
                        onAssignTenantToUnit = {},
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Floor 6+ building starts with top floor expanded (unit 7) and lower floors collapsed (unit 2 hidden until expanded)
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_unit_tile_7"))
        composeTestRule.onNodeWithTag("matrix_unit_tile_7").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("matrix_unit_tile_2").fetchSemanticsNodes().isEmpty())

        // Expand All reveals ground floor office unit 2
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_expand_collapse_all"))
        composeTestRule.onNodeWithTag("matrix_expand_collapse_all").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_unit_tile_2"))
        composeTestRule.onNodeWithTag("matrix_unit_tile_2").assertIsDisplayed()

        // Clicking unit 2 updates SelectedUnitQuickBar and UnitInspectorCard with multi-person details
        composeTestRule.onNodeWithTag("matrix_unit_tile_2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("selected_unit_quick_bar_2").assertIsDisplayed()
        composeTestRule.onNode(
            hasText("صالح ب.", substring = true) and hasAnyAncestor(hasTestTag("selected_unit_quick_bar_2"))
        ).assertIsDisplayed()

        // UnitInspectorCard lists both multi-person links without creating contracts
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("inspector_linked_persons_2"))
        composeTestRule.onNode(
            hasText("خالد المندوب", substring = true) and hasAnyAncestor(hasTestTag("inspector_linked_persons_2"))
        ).assertIsDisplayed()

        // Quick bar Details button opens UnitDetailScreen directly
        composeTestRule.onNodeWithTag("quick_bar_open_detail_2").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2L, openedUnitDetailId)

        // Dismiss quick bar, then tap maintenance unit 3 to re-open with maintenance badge
        composeTestRule.onNodeWithTag("selected_unit_quick_bar_dismiss").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("selected_unit_quick_bar_2").fetchSemanticsNodes().isEmpty())

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_unit_tile_3"))
        composeTestRule.onNodeWithTag("matrix_unit_tile_3").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("selected_unit_quick_bar_3").assertIsDisplayed()

        // Individual floor capsule collapses and re-expands cleanly
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("floor_expand_toggle_الأرضي"))
        composeTestRule.onNodeWithTag("floor_expand_toggle_الأرضي").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("matrix_unit_tile_2").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("floor_expand_toggle_الأرضي").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_unit_tile_2"))
        composeTestRule.onNodeWithTag("matrix_unit_tile_2").assertIsDisplayed()

        // Switching to Smart Grid and filtering by Viewing Hold keeps views synchronized
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_visualizer_smart_grid"))
        composeTestRule.onNodeWithTag("property_visualizer_smart_grid").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("property_detail_filter_reserved_viewing"))
        composeTestRule.onNodeWithTag("property_detail_filter_reserved_viewing").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("matrix_unit_tile_6"))
        composeTestRule.onNodeWithTag("matrix_unit_tile_6").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("matrix_unit_tile_5").fetchSemanticsNodes().isEmpty())
    }
}
