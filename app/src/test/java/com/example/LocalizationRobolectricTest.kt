package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.NotificationCategory
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.localization.localizedLabel
import com.example.localization.localizedTitle
import com.example.notifications.NotificationPlanner
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeProvider
import com.example.utils.Formatters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h800dp")
class LocalizationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `switching language in SettingsScreen updates UI text and LayoutDirection immediately`() {
        var settingsState by mutableStateOf(CompanySettings(languageCode = "ar"))
        var observedDirection by mutableStateOf(LayoutDirection.Rtl)

        composeTestRule.setContent {
            ThemeProvider(
                themeMode = ThemeMode.LIGHT,
                useDynamicColor = false,
                themePreset = AppThemePreset.EMERALD_ESTATE,
                languageCode = settingsState.languageCode,
                appFontKey = settingsState.appFontKey,
                customFontPath = settingsState.customFontPath
            ) {
                observedDirection = LocalLayoutDirection.current
                SettingsScreen(
                    settings = settingsState,
                    onSavePreferences = { langCode, dateFmt, numFmt, country, curCode, curSym ->
                        settingsState = settingsState.copy(
                            languageCode = langCode,
                            dateFormatPattern = dateFmt,
                            numberFormatMode = numFmt,
                            countryCode = country,
                            currencyCode = curCode,
                            currencySymbol = curSym
                        )
                    },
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
        assertEquals(LayoutDirection.Rtl, observedDirection)

        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("settings_language_dropdown"))
        composeTestRule.onNodeWithTag("settings_language_dropdown").performClick()
        composeTestRule.onNodeWithText("English").performClick()
        composeTestRule.waitForIdle()

        assertEquals("en", settingsState.languageCode)
        assertEquals(LayoutDirection.Ltr, observedDirection)
        composeTestRule.onNodeWithText("App Language").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("settings_notifications_card"))
        composeTestRule.onNodeWithText("Local Notifications & Reminders").assertIsDisplayed()
    }

    @Test
    fun `selected language persists in SettingsDataStore across new instance`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val storeA = SettingsDataStore(context)
        storeA.updateAppPreferences(
            languageCode = "en",
            dateFormatPattern = "DD_MM_YYYY",
            numberFormatMode = "LATIN",
            countryCode = "SA",
            currencyCode = "SAR",
            currencySymbol = "SAR"
        )

        val storeB = SettingsDataStore(context)
        val loaded = storeB.settingsFlow.first()
        assertEquals("en", loaded.languageCode)
        assertEquals("DD_MM_YYYY", loaded.dateFormatPattern)
        assertEquals("SAR", loaded.currencySymbol)

        // Restore default Arabic so subsequent tests start cleanly
        storeB.updateAppPreferences(
            languageCode = "ar",
            dateFormatPattern = "YYYY_MM_DD",
            numberFormatMode = "LATIN",
            countryCode = "SA",
            currencyCode = "SAR",
            currencySymbol = "ر.س"
        )
    }

    @Test
    fun `English enums formatters and notification planner emit zero Arabic characters`() {
        val arabicCharRegex = Regex("[\\u0600-\\u06FF]")
        Formatters.configure("DD_MMM_YYYY", "LATIN", "en")

        assertFalse(Formatters.isRtl())
        assertEquals("en", Formatters.languageCode())
        val formattedDate = Formatters.formatDate(1735689600000L)
        assertFalse("English date contained Arabic: $formattedDate", arabicCharRegex.containsMatchIn(formattedDate))

        PropertyType.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        UnitStatus.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        PaymentCycle.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        PaymentCategory.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        PaymentStatus.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        PaymentMethod.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        ExpenseCategory.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        ExpenseStatus.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        TaskCategory.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        NotificationCategory.entries.forEach {
            val label = it.localizedTitle("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }
        UnitPersonRole.entries.forEach {
            val label = it.localizedLabel("en")
            assertFalse(arabicCharRegex.containsMatchIn(label))
        }

        val now = 1735689600000L
        val plan = NotificationPlanner.computePlan(
            properties = listOf(PropertyEntity(id = 1, name = "Al Jaluwiyah Tower", location = "Khobar")),
            units = listOf(UnitEntity(id = 10, propertyId = 1, unitNumber = "15", rentAmount = 850.0, status = UnitStatus.VACANT.name)),
            tenants = listOf(
                TenantEntity(
                    id = 20,
                    unitId = 10,
                    propertyId = 1,
                    fullName = "Sami Al-Harbi",
                    primaryPhone = "0551234567",
                    leaseStartMillis = now - 330L * 86_400_000L,
                    leaseEndMillis = now + 5L * 86_400_000L,
                    rentAmount = 850.0,
                    isActive = true
                )
            ),
            payments = listOf(
                PaymentEntity(
                    id = 30,
                    receiptNumber = "RCP-30",
                    tenantId = 20,
                    unitId = 10,
                    propertyId = 1,
                    tenantNameSnapshot = "Sami Al-Harbi",
                    unitNumberSnapshot = "15",
                    propertyNameSnapshot = "Al Jaluwiyah Tower",
                    amount = 850.0,
                    dueDateMillis = now - 2L * 86_400_000L,
                    status = PaymentStatus.OVERDUE.name
                )
            ),
            expenses = listOf(
                ExpenseEntity(
                    id = 40,
                    propertyId = 1,
                    unitId = 10,
                    title = "AC Repair",
                    amount = 200.0,
                    dateMillis = now,
                    status = ExpenseStatus.PENDING.name
                )
            ),
            tasks = listOf(
                TaskEventEntity(
                    id = 50,
                    title = "Collect Rent",
                    dueDateMillis = now,
                    isCompleted = false
                )
            ),
            settings = CompanySettings(languageCode = "en", currencySymbol = "SAR"),
            nowMillis = now
        )

        assertTrue(plan.allItems.isNotEmpty())
        plan.allItems.forEach { item ->
            assertFalse("Notification title in EN contains Arabic: ${item.title}", arabicCharRegex.containsMatchIn(item.title))
            assertFalse("Notification body in EN contains Arabic: ${item.body}", arabicCharRegex.containsMatchIn(item.body))
        }
    }
}
