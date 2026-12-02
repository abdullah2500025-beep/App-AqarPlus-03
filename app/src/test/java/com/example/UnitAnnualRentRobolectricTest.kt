package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.RentBasis
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.RiyadhDate
import com.example.ui.MainUiState
import com.example.ui.screens.UnitDetailScreen
import com.example.ui.theme.EmeraldEstateTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class UnitAnnualRentRobolectricTest {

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
    fun teardown() {
        db.close()
    }

    private fun dateMillis(year: Int, month: Int, day: Int): Long =
        RiyadhDate(year, month, day).toStartOfDayMillis()

    private suspend fun buildUiStateSnapshot(): MainUiState {
        return MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = repository.properties.first(),
            units = repository.units.first(),
            tenants = repository.tenants.first(),
            customSchedules = db.customScheduleDao().getAllSchedulesOnce(),
            payments = repository.payments.first(),
            expenses = repository.expenses.first(),
            paymentSchedules = repository.paymentSchedules.first(),
            scheduledInstallments = repository.scheduledInstallments.first(),
            contractScheduleAuditLogs = repository.contractScheduleAuditLogs.first()
        )
    }

    @Test
    fun `unit detail displays quarterly lease annual rent ignoring stale unit rent and brokerage deposit`() {
        val (unitId, state) = runBlocking {
            val propId = repository.saveProperty(
                PropertyEntity(name = "برج الياسمين", location = "الرياض", floorsCount = 2, expectedUnitsCount = 2)
            )
            val uId = repository.saveUnit(
                UnitEntity(
                    propertyId = propId,
                    unitNumber = "901",
                    floor = "1",
                    status = UnitStatus.VACANT.name,
                    rentAmount = 5000.0, // Stale initial asking amount
                    rentBasis = RentBasis.MONTHLY.name
                )
            )

            // Assign tenant: 6,000 quarterly (= 24,000/yr) + brokerage 1,500 + deposit 2,500
            repository.saveTenantWithSchedule(
                tenant = TenantEntity(
                    fullName = "عبدالله الحربي",
                    primaryPhone = "0501234567",
                    propertyId = propId,
                    unitId = uId,
                    leaseStartMillis = dateMillis(2026, 1, 1),
                    leaseEndMillis = dateMillis(2026, 12, 31),
                    rentAmount = 6000.0,
                    paymentCycle = PaymentCycle.QUARTERLY.name,
                    brokerageFee = 1500.0,
                    securityDeposit = 2500.0,
                    isActive = true
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = true,
                languageCode = "ar"
            )

            uId to buildUiStateSnapshot()
        }

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitDetailScreen(
                    unitId = unitId,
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

        // 6,000 quarterly * 4 = 24,000.00 (ignoring stale 5,000 * 12 and ignoring brokerage/deposit)
        composeTestRule.onNodeWithTag("unit_detail_annual_rent_value")
            .assertIsDisplayed()
            .assertTextContains("24,000", substring = true)
    }

    @Test
    fun `renewing contract preserves previous contract audit and updates unit annual rent cleanly`() {
        val (unitId, state) = runBlocking {
            val propId = repository.saveProperty(
                PropertyEntity(name = "مجمع النخيل", location = "جدة", floorsCount = 1, expectedUnitsCount = 2)
            )
            val uId = repository.saveUnit(
                UnitEntity(
                    propertyId = propId,
                    unitNumber = "202",
                    floor = "2",
                    status = UnitStatus.VACANT.name,
                    rentAmount = 12000.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )

            val tenantId = repository.saveTenantWithSchedule(
                tenant = TenantEntity(
                    fullName = "سعد القحطاني",
                    primaryPhone = "0559876543",
                    propertyId = propId,
                    unitId = uId,
                    leaseStartMillis = dateMillis(2025, 1, 1),
                    leaseEndMillis = dateMillis(2025, 12, 31),
                    rentAmount = 2000.0,
                    paymentCycle = PaymentCycle.MONTHLY.name,
                    isActive = true
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = true,
                languageCode = "ar"
            )

            val storedTenant = db.tenantDao().getTenantById(tenantId)!!
            val initialPayments = db.paymentDao().getPaymentsForTenantOnce(tenantId)
                .filter { it.category == PaymentCategory.RENT.name }
            assertTrue(initialPayments.isNotEmpty())
            repository.markPaymentPaid(initialPayments.first())

            // Renew contract for 2026 at 3,000/month (= 36,000/yr)
            repository.renewTenantContract(
                tenant = storedTenant,
                newEndMillis = dateMillis(2026, 12, 31),
                newRentAmount = 3000.0
            )

            val installmentsAfter = db.scheduledInstallmentDao().getAllInstallmentsOnce()
                .filter { it.tenantId == tenantId && it.category == PaymentCategory.RENT.name }
            val oldPaidOrYear1 = installmentsAfter.filter { it.expectedHalalas == 200000L }
            val newYear2 = installmentsAfter.filter { it.expectedHalalas == 300000L }
            assertEquals(12, oldPaidOrYear1.size)
            assertTrue(oldPaidOrYear1.any { it.status == InstallmentStatus.PAID.name })
            assertTrue(newYear2.isNotEmpty())

            val audits = repository.getContractScheduleAuditLogsOnce().filter { it.tenantId == tenantId }
            assertTrue(audits.isNotEmpty())
            assertTrue(audits.first().previousValuesSummary.contains("rentHalalas=200000"))

            uId to buildUiStateSnapshot()
        }

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitDetailScreen(
                    unitId = unitId,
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

        composeTestRule.onNodeWithTag("unit_detail_annual_rent_value")
            .assertIsDisplayed()
            .assertTextContains("36,000", substring = true)

        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("unit_detail_previous_contracts_card"))
        composeTestRule.onNodeWithTag("unit_detail_previous_contracts_card")
            .assertIsDisplayed()
    }

    @Test
    fun `vacating previous tenant and leasing new tenant preserves old contract and shows new annual rent`() {
        val (unitId, state) = runBlocking {
            val propId = repository.saveProperty(
                PropertyEntity(name = "عمائر السالمية", location = "الرياض", floorsCount = 1, expectedUnitsCount = 1)
            )
            val uId = repository.saveUnit(
                UnitEntity(
                    propertyId = propId,
                    unitNumber = "303",
                    floor = "3",
                    status = UnitStatus.VACANT.name,
                    rentAmount = 10000.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )

            val firstTenantId = repository.saveTenantWithSchedule(
                tenant = TenantEntity(
                    fullName = "فيصل الدوسري",
                    primaryPhone = "0503334444",
                    propertyId = propId,
                    unitId = uId,
                    leaseStartMillis = dateMillis(2025, 1, 1),
                    leaseEndMillis = dateMillis(2025, 12, 31),
                    rentAmount = 15000.0,
                    paymentCycle = PaymentCycle.SEMI_ANNUALLY.name,
                    isActive = true
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = true,
                languageCode = "ar"
            )
            val firstTenant = db.tenantDao().getTenantById(firstTenantId)!!
            val firstRentPayment = db.paymentDao().getPaymentsForTenantOnce(firstTenantId)
                .first { it.category == PaymentCategory.RENT.name }
            repository.markPaymentPaid(firstRentPayment)

            repository.vacateTenantUnit(
                tenant = firstTenant,
                reason = "انتهاء المدة والانتقال",
                applyCancellationFee = false,
                languageCode = "ar"
            )

            // Lease to new tenant at 40,000 annually
            repository.saveTenantWithSchedule(
                tenant = TenantEntity(
                    fullName = "ماجد السبيعي",
                    primaryPhone = "0556667777",
                    propertyId = propId,
                    unitId = uId,
                    leaseStartMillis = dateMillis(2026, 2, 1),
                    leaseEndMillis = dateMillis(2027, 1, 31),
                    rentAmount = 40000.0,
                    paymentCycle = PaymentCycle.ANNUALLY.name,
                    brokerageFee = 2000.0,
                    isActive = true
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = true,
                languageCode = "ar"
            )

            val preservedOldTenant = db.tenantDao().getTenantById(firstTenantId)!!
            assertFalse(preservedOldTenant.isActive)
            assertEquals(15000.0, preservedOldTenant.rentAmount, 0.01)

            uId to buildUiStateSnapshot()
        }

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitDetailScreen(
                    unitId = unitId,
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

        composeTestRule.onNodeWithTag("unit_detail_annual_rent_value")
            .assertIsDisplayed()
            .assertTextContains("40,000", substring = true)

        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("unit_detail_previous_contracts_card"))
        composeTestRule.onNodeWithTag("unit_detail_previous_contracts_card")
            .assertIsDisplayed()
        composeTestRule.onAllNodes(hasText("فيصل الدوسري", substring = true))[0].assertIsDisplayed()
    }

    @Test
    fun `unleased unit shows non misleading label instead of zero amount`() {
        val (unitId, state) = runBlocking {
            val propId = repository.saveProperty(
                PropertyEntity(name = "برج الورود", location = "الخبر", floorsCount = 1, expectedUnitsCount = 1)
            )
            val uId = repository.saveUnit(
                UnitEntity(
                    propertyId = propId,
                    unitNumber = "V1",
                    floor = "1",
                    status = UnitStatus.VACANT.name,
                    rentAmount = 0.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )
            uId to buildUiStateSnapshot()
        }

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitDetailScreen(
                    unitId = unitId,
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

        composeTestRule.onNodeWithTag("unit_detail_annual_rent_value")
            .assertIsDisplayed()
        composeTestRule.onNode(hasText("غير مؤجرة", substring = true)).assertIsDisplayed()
    }
}
