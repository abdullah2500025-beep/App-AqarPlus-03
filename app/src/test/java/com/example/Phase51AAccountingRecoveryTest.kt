package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.InstallmentCollectionOperationResult
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CashCreditProofResolver
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.ReceiptProvenance
import com.example.domain.payments.RiyadhDate
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.ui.MainViewModel
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.PaymentFormSheet
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.TimeZone
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class Phase51AAccountingRecoveryTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repo: PropertyRepository
    private lateinit var workDir: File
    private lateinit var originalTimeZone: TimeZone
    private val dataStoreScopes = mutableListOf<CoroutineScope>()
    private val activeViewModels = mutableListOf<MainViewModel>()

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        Formatters.configure(dateFormatKey = "DD_MM_YYYY", numberFormatKey = "LATIN", languageCode = "ar")

        context = ApplicationProvider.getApplicationContext()
        workDir = Files.createTempDirectory("phase51a_accounting_test").toFile()
        val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreScopes += dsScope
        val ds = PreferenceDataStoreFactory.create(scope = dsScope) {
            File(workDir, "prefs_${UUID.randomUUID()}.preferences_pb")
        }
        settingsStore = SettingsDataStore(context, ds)
        runBlocking(Dispatchers.IO) {
            settingsStore.completeOnboarding(
                ownerName = "فيصل",
                officeName = "مكتب النخبة",
                pinEnabled = false,
                pinCode = ""
            )
            settingsStore.updateAppPreferences(
                languageCode = "ar",
                dateFormatPattern = "dd/MM/yyyy",
                numberFormatMode = "LATIN",
                countryCode = "SA",
                currencyCode = "SAR",
                currencySymbol = "ر.س"
            )
        }
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PropertyRepository(context, db, settingsStore)
    }

    @After
    fun tearDown() {
        repo.midSavePaymentFailureHook = null
        activeViewModels.forEach { vm ->
            runCatching {
                val m = vm.javaClass.getDeclaredMethod("onCleared")
                m.isAccessible = true
                m.invoke(vm)
            }
        }
        activeViewModels.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        dataStoreScopes.forEach { it.cancel() }
        dataStoreScopes.clear()
        runCatching { db.close() }
        workDir.deleteRecursively()
        TimeZone.setDefault(originalTimeZone)
    }

    private fun createViewModel(): MainViewModel =
        MainViewModel.createForTest(context, settingsStore, db).also { activeViewModels += it }

    private fun awaitCondition(timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    private data class LeaseFixture(
        val propertyId: Long,
        val unitId: Long,
        val tenantId: Long,
        val installments: List<ScheduledInstallmentEntity>,
        val initialOpenClaims: List<PaymentEntity>
    )

    private fun seedMonthlyLease(
        tenantName: String = "خالد العتيبي",
        monthlyRent: Double = 2400.0,
        months: Int = 4,
        generateClaims: Boolean = true
    ): LeaseFixture = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الياسمين", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "A-204", status = UnitStatus.VACANT.name, rentAmount = monthlyRent)
        )
        val start = RiyadhDate(2027, 1, 1)
        val end = RiyadhDate(2027, months.coerceIn(1, 12), 28)
        val tenantId = repo.saveTenantWithSchedule(
            tenant = TenantEntity(
                propertyId = propId,
                unitId = unitId,
                fullName = tenantName,
                primaryPhone = "0550001122",
                leaseStartMillis = start.toStartOfDayMillis(),
                leaseEndMillis = end.toEndOfDayMillis(),
                rentAmount = monthlyRent,
                paymentCycle = PaymentCycle.MONTHLY.name
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = generateClaims,
            languageCode = "ar"
        )
        val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
            .filter { it.category == PaymentCategory.RENT.name }
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }, { it.id }))
        val openClaims = db.paymentDao().getPaymentsForTenantOnce(tenantId)
            .filter { it.categoryEnum == PaymentCategory.RENT && it.isUnpaidOpen }
            .sortedBy { it.dueDateMillis }
        LeaseFixture(propId, unitId, tenantId, installments, openClaims)
    }

    // 1. Test 3,000 SAR receipt vs 2,400 SAR installment via PaymentFormSheet -> ViewModel -> Repository
    @Test
    fun `01_rentReceipt3000Vs2400InstallmentAutoAllocatesFifoViaPaymentFormSheet`() {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 3)
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.tenants.any { it.id == fixture.tenantId } }

        var sheetOpen by mutableStateOf(true)
        var isSaving by mutableStateOf(false)
        var errEvent by mutableStateOf<Pair<Long, String>?>(null)

        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                if (sheetOpen) {
                    PaymentFormSheet(
                        tenants = state.tenants,
                        units = state.units,
                        properties = state.properties,
                        preselectedTenantId = fixture.tenantId,
                        isSaving = isSaving,
                        saveErrorEvent = errEvent,
                        onDismiss = { if (!isSaving) sheetOpen = false },
                        onSave = { payment ->
                            isSaving = true
                            vm.savePayment(
                                payment = payment,
                                onCompleted = {
                                    isSaving = false
                                    sheetOpen = false
                                },
                                onError = { msg ->
                                    isSaving = false
                                    errEvent = System.currentTimeMillis() to msg
                                }
                            )
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_fifo_hint").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextReplacement("3000")
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()

        awaitCondition { !sheetOpen }
        awaitCondition {
            val insts = runBlocking {
                db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
                    .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
            }
            insts.getOrNull(0)?.collectedHalalas == 240_000L && insts.getOrNull(1)?.collectedHalalas == 60_000L
        }

        val updatedInsts = runBlocking {
            db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
                .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        }
        assertEquals(240_000L, updatedInsts[0].collectedHalalas)
        assertEquals(InstallmentStatus.PAID.name, updatedInsts[0].status)
        assertEquals(60_000L, updatedInsts[1].collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, updatedInsts[1].status)
        assertEquals(0L, updatedInsts[2].collectedHalalas)
    }

    // 2. Test full 2,400 on first + partial 600 on second, plus subsequent 1,800 collection
    @Test
    fun `02_full2400FirstAndPartial600SecondThenCollectRemaining1800WithoutDoubleCounting`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 3)
        val paidId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.RENT.name,
                amount = 3000.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            )
        )
        assertTrue(paidId > 0L)

        val vm = createViewModel()
        awaitCondition {
            vm.uiState.value.isReady &&
                vm.uiState.value.payments.any { it.id == paidId } &&
                vm.uiState.value.scheduledInstallments.any { it.id == fixture.installments[1].id && it.collectedHalalas == 60_000L }
        }
        val state = vm.uiState.value
        val claim1 = state.payments.first { it.id == fixture.initialOpenClaims[0].id }
        val claim2 = state.payments.first { it.id == fixture.initialOpenClaims[1].id }

        assertFalse("First installment is fully settled so its open claim must not be collectible", state.isCollectibleOpenClaim(claim1))
        assertTrue("Second installment has 1,800 SAR remaining so its open claim must be collectible", state.isCollectibleOpenClaim(claim2))
        assertEquals(0.0, state.resolvedClaimAmount(claim1), 0.001)
        assertEquals(1800.0, state.resolvedClaimAmount(claim2), 0.001)

        // Collect remaining 1,800 on claim2 via confirmPaymentsUnified
        val result = repo.confirmPaymentsUnified(
            sourcePayments = listOf(claim2),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = 1800.0,
            paymentMethod = PaymentMethod.CASH,
            userNotes = "استكمال القسط الثاني",
            languageCode = "ar"
        )
        assertEquals(1800.0, result.paidReceipt.amount, 0.001)

        val inst2After = db.scheduledInstallmentDao().getByIdOnce(fixture.installments[1].id)!!
        assertEquals(240_000L, inst2After.collectedHalalas)
        assertEquals(InstallmentStatus.PAID.name, inst2After.status)

        val allInstallments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        val allPayments = db.paymentDao().getAllPaymentsOnce()
        val allCollections = db.paymentCollectionDao().getAllCollectionsOnce()
        val allSchedules = db.paymentScheduleDao().getAllSchedulesOnce()
        val analytics = ReportsAnalyticsEngine.build(
            properties = db.propertyDao().getAllPropertiesOnce(),
            units = db.unitDao().getAllUnitsOnce(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            payments = allPayments,
            expenses = emptyList(),
            paymentSchedules = allSchedules,
            scheduledInstallments = allInstallments,
            paymentCollections = allCollections,
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(
                payments = allPayments,
                schedules = allSchedules,
                installments = allInstallments,
                collections = allCollections,
                customSchedules = emptyList()
            )
        )
        assertEquals(4800.0, analytics.kpis.rentCollectedTotal, 0.001)
    }

    // 3. Test receipt less than single installment value
    @Test
    fun `03_receiptLessThanSingleInstallmentRecordsPartialPaymentAndLeavesSecondUntouched`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)
        val savedId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.RENT.name,
                amount = 900.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            )
        )
        assertTrue(savedId > 0L)
        val insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertEquals(90_000L, insts[0].collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, insts[0].status)
        assertEquals(0L, insts[1].collectedHalalas)
        assertEquals(InstallmentStatus.SCHEDULED.name, insts[1].status)
    }

    // 4. Test single receipt covering multiple installments
    @Test
    fun `04_singleReceipt6000CoversMultipleInstallmentsFifoDeterministically`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 4)
        val savedId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.RENT.name,
                amount = 6000.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            )
        )
        val insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertEquals(240_000L, insts[0].collectedHalalas)
        assertEquals(InstallmentStatus.PAID.name, insts[0].status)
        assertEquals(240_000L, insts[1].collectedHalalas)
        assertEquals(InstallmentStatus.PAID.name, insts[1].status)
        assertEquals(120_000L, insts[2].collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, insts[2].status)
        assertEquals(0L, insts[3].collectedHalalas)

        val seq = PaymentSequenceResolver.resolve(
            payments = db.paymentDao().getAllPaymentsOnce(),
            schedules = db.paymentScheduleDao().getAllSchedulesOnce(),
            installments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        ).sequenceForPayment(savedId)
        assertNotNull(seq)
        assertEquals(1, seq!!.index)
    }

    // 5. Test surplus exceeding all active obligations
    @Test
    fun `05_surplusExceedingAllObligationsCreatesUnallocatedRemainderWithoutOverAllocation`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)
        val savedId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.RENT.name,
                amount = 10_000.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            )
        )

        val insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertEquals(240_000L, insts[0].collectedHalalas)
        assertEquals(240_000L, insts[1].collectedHalalas)

        val txs = db.paymentCollectionDao().getByLegacyPaymentIdOnce(savedId)
        val allocatedSum = txs.filter { it.allocationStatus == CollectionAllocationStatus.ALLOCATED.name }.sumOf { it.amountHalalas }
        val remainderTxs = txs.filter { it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name }
        assertEquals(480_000L, allocatedSum)
        assertEquals(1, remainderTxs.size)
        assertEquals(520_000L, remainderTxs.first().amountHalalas)
        assertTrue(remainderTxs.first().notes.contains("[CREDIT_ROOT=LEGACY_TX_$savedId|ORIG_H=1000000]"))

        // Subsequent new installment added -> FIFO carryover consumes surplus cleanly
        val schedule = db.paymentScheduleDao().getSchedulesForTenantOnce(fixture.tenantId).first { it.isActive }
        val extraDate = RiyadhDate(2027, 3, 1)
        db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                scheduleId = schedule.id,
                scheduleKey = schedule.scheduleKey,
                installmentKey = "${schedule.scheduleKey}:inst:extra:3",
                tenantId = fixture.tenantId,
                unitId = fixture.unitId,
                propertyId = fixture.propertyId,
                periodIndex = 3,
                dueDateIso = extraDate.toIsoDate(),
                dueDateMillis = extraDate.toStartOfDayMillis(),
                periodStartMillis = extraDate.toStartOfDayMillis(),
                periodEndMillis = RiyadhDate(2027, 3, 31).toEndOfDayMillis(),
                category = PaymentCategory.RENT.name,
                expectedHalalas = 240_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name
            )
        )
        val carryRes = repo.applyFifoCarryoverForTenant(fixture.tenantId)
        assertTrue(carryRes.applied)
        assertEquals(240_000L, carryRes.allocatedTotalHalalas)
        assertEquals(280_000L, carryRes.remainingSurplusHalalas)
    }

    // 6. Test new confirmed contract ADVANCE (must reduce rent and MUST NOT appear in "المبالغ الإضافية")
    @Test
    fun `06_newConfirmedContractAdvanceReducesRentFifoAndExcludedFromAdditionalAmountsUi`() {
        val fixture = seedMonthlyLease(tenantName = "ماجد الحربي", monthlyRent = 2400.0, months = 3)
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.tenants.any { it.id == fixture.tenantId } }

        var sheetOpen by mutableStateOf(true)
        var showTenantDetail by mutableStateOf(false)
        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                if (sheetOpen) {
                    PaymentFormSheet(
                        tenants = state.tenants,
                        units = state.units,
                        properties = state.properties,
                        preselectedTenantId = fixture.tenantId,
                        onDismiss = { sheetOpen = false },
                        onSave = { payment ->
                            vm.savePayment(
                                payment = payment,
                                onCompleted = {
                                    sheetOpen = false
                                    showTenantDetail = true
                                }
                            )
                        }
                    )
                }
                if (showTenantDetail) {
                    TenantDetailScreen(
                        tenantId = fixture.tenantId,
                        uiState = state,
                        onCopyDocumentUri = { _, _, _ -> },
                        onUpdateTenant = {},
                        onEditTenant = {},
                        onRenewContract = { _, _, _ -> },
                        onVacateUnitWithReason = { _, _, _ -> },
                        onDeleteTenant = {},
                        onMarkPaymentPaid = {},
                        onExportSingleReceiptPdf = { _, _ -> },
                        onAddPaymentForTenant = {},
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_category_selector").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("دفعة مقدمة", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_advance_purpose_rent_credit").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextReplacement("3000")
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()

        awaitCondition { showTenantDetail }
        awaitCondition {
            val insts = runBlocking {
                db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
                    .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
            }
            insts[0].collectedHalalas == 240_000L && insts[1].collectedHalalas == 60_000L
        }

        val savedAdv = runBlocking {
            db.paymentDao().getPaymentsForTenantOnce(fixture.tenantId)
                .first { it.categoryEnum == PaymentCategory.ADVANCE && it.statusEnum == PaymentStatus.PAID }
        }
        assertEquals(ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT, savedAdv.sourceSystem)

        // Open "السندات" tab in TenantDetailScreen and verify ADVANCE is NOT in "المبالغ الإضافية"
        composeTestRule.onNodeWithTag("tenant_section_PAYMENTS").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithText("المبالغ الإضافية", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().size
        )
        assertTrue(
            composeTestRule.onAllNodesWithText(savedAdv.receiptNumber, substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    // 7. Test legacy ambiguous ADVANCE excluded from automatic rent FIFO carryover
    @Test
    fun `07_legacyAmbiguousAdvanceExcludedFromAutoRentFifoAndIsolated`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)
        val legacyId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "RCP-OLD-AMB-1",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.ADVANCE.name,
                amount = 3000.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                notes = "دفعة خاصة متفق عليها",
                sourceSystem = ""
            )
        )
        val legacyTxs = db.paymentCollectionDao().getByLegacyPaymentIdOnce(legacyId)
        assertEquals(1, legacyTxs.size)
        assertEquals(CollectionAllocationStatus.UNALLOCATED_REVIEW.name, legacyTxs.first().allocationStatus)

        val carryResult = repo.applyFifoCarryoverForTenant(fixture.tenantId)
        assertFalse(carryResult.applied)
        assertEquals(0L, carryResult.allocatedTotalHalalas)

        val insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
        assertTrue(insts.all { it.collectedHalalas == 0L })

        val savedLegacy = db.paymentDao().getAllPaymentsOnce().first { it.id == legacyId }
        val bondCls = com.example.domain.payments.PaymentBondClassifier.classifyPayment(savedLegacy)
        assertFalse("Legacy ambiguous ADVANCE must not classify as contract rent installment", bondCls.isContractInstallment)

        val proof = CashCreditProofResolver.resolveAll(
            transactions = db.paymentCollectionDao().getAllCollectionsOnce(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            installments = insts
        )
        val isolated = proof.eligibleAssessments.none { it.rootKey == "LEGACY_TX_$legacyId" }
        assertTrue("Legacy ambiguous ADVANCE must not become eligible auto-rent credit", isolated)
    }

    // 8. Test fees, security deposit, and earnest money ("عربون") kept out of rent / shown in "المبالغ الإضافية"
    @Test
    fun `08_feesSecurityDepositAndEarnestMoneyStayInAdditionalAmountsOutsideRent`() {
        val fixture = seedMonthlyLease(tenantName = "فهد السبيعي", monthlyRent = 2400.0, months = 2)
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.tenants.any { it.id == fixture.tenantId } }

        runBlocking {
            // Earnest money ("عربون") stored via SOURCE_DIRECT_ADDITIONAL_RECEIPT
            repo.savePayment(
                PaymentEntity(
                    receiptNumber = "",
                    tenantId = fixture.tenantId,
                    tenantNameSnapshot = "فهد السبيعي",
                    propertyId = fixture.propertyId,
                    unitId = fixture.unitId,
                    category = PaymentCategory.ADVANCE.name,
                    amount = 1000.0,
                    dueDateMillis = System.currentTimeMillis(),
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    notes = "عربون حجز مبدئي",
                    sourceSystem = ReceiptProvenance.SOURCE_DIRECT_ADDITIONAL_RECEIPT
                )
            )
            // Brokerage fee
            repo.savePayment(
                PaymentEntity(
                    receiptNumber = "",
                    tenantId = fixture.tenantId,
                    tenantNameSnapshot = "فهد السبيعي",
                    propertyId = fixture.propertyId,
                    unitId = fixture.unitId,
                    category = PaymentCategory.BROKERAGE_FEE.name,
                    amount = 500.0,
                    dueDateMillis = System.currentTimeMillis(),
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name
                )
            )
            // Security deposit
            repo.savePayment(
                PaymentEntity(
                    receiptNumber = "",
                    tenantId = fixture.tenantId,
                    tenantNameSnapshot = "فهد السبيعي",
                    propertyId = fixture.propertyId,
                    unitId = fixture.unitId,
                    category = PaymentCategory.SECURITY_DEPOSIT.name,
                    amount = 1500.0,
                    dueDateMillis = System.currentTimeMillis(),
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name
                )
            )
        }

        val instsAfter = runBlocking { db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId) }
        assertTrue("Rent installments must remain 0 collected", instsAfter.all { it.collectedHalalas == 0L })

        awaitCondition {
            vm.uiState.value.payments.count { it.tenantId == fixture.tenantId && it.statusEnum == PaymentStatus.PAID } == 3
        }

        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                TenantDetailScreen(
                    tenantId = fixture.tenantId,
                    uiState = state,
                    onCopyDocumentUri = { _, _, _ -> },
                    onUpdateTenant = {},
                    onEditTenant = {},
                    onRenewContract = { _, _, _ -> },
                    onVacateUnitWithReason = { _, _, _ -> },
                    onDeleteTenant = {},
                    onMarkPaymentPaid = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onAddPaymentForTenant = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_section_PAYMENTS").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasText("المبالغ الإضافية (3)", substring = true))
        composeTestRule.onNodeWithText("المبالغ الإضافية (3)", substring = true, useUnmergedTree = true)
            .assertIsDisplayed()
    }

    // 9. Test mid-transaction failure rolls back atomically and preserves PaymentFormSheet open with error
    @Test
    fun `09_midTransactionFailureRollsBackAtomicallyAndKeepsPaymentFormSheetOpen`() {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)
        val initialPaymentsCount = runBlocking { db.paymentDao().getAllPaymentsOnce().size }
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.tenants.any { it.id == fixture.tenantId } }

        // A) Verify atomic rollback in PropertyRepository when midSavePaymentFailureHook throws
        repo.midSavePaymentFailureHook = {
            throw IllegalStateException("تعذر إتمام التخصيص المحاسبي في قاعدة البيانات")
        }
        var thrownMsg: String? = null
        runBlocking {
            try {
                repo.savePayment(
                    PaymentEntity(
                        receiptNumber = "",
                        tenantId = fixture.tenantId,
                        tenantNameSnapshot = "خالد العتيبي",
                        propertyId = fixture.propertyId,
                        unitId = fixture.unitId,
                        category = PaymentCategory.RENT.name,
                        amount = 3000.0,
                        dueDateMillis = System.currentTimeMillis(),
                        paidDateMillis = System.currentTimeMillis(),
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.CASH.name,
                        sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
                    )
                )
            } catch (t: Throwable) {
                thrownMsg = t.message
            }
        }
        assertNotNull(thrownMsg)
        repo.midSavePaymentFailureHook = null

        runBlocking {
            assertEquals(initialPaymentsCount, db.paymentDao().getAllPaymentsOnce().size)
            assertEquals(0, db.paymentCollectionDao().getAllCollectionsOnce().size)
            assertTrue(db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId).all { it.collectedHalalas == 0L })
        }

        // B) Verify ViewModel + PaymentFormSheet keeps sheet open and shows error when savePayment fails
        var sheetOpen by mutableStateOf(true)
        var isSaving by mutableStateOf(false)
        var errorEvent by mutableStateOf<Pair<Long, String>?>(null)

        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                if (sheetOpen) {
                    PaymentFormSheet(
                        tenants = state.tenants,
                        units = state.units,
                        properties = state.properties,
                        preselectedTenantId = fixture.tenantId,
                        isSaving = isSaving,
                        saveErrorEvent = errorEvent,
                        onDismiss = { if (!isSaving) sheetOpen = false },
                        onSave = { payment ->
                            isSaving = true
                            vm.savePayment(
                                payment = payment,
                                onCompleted = {
                                    isSaving = false
                                    sheetOpen = false
                                },
                                onError = { msg ->
                                    isSaving = false
                                    errorEvent = System.currentTimeMillis() to msg
                                }
                            )
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        var capturedError: String? = null
        vm.savePayment(
            payment = PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                category = PaymentCategory.ADVANCE.name,
                amount = 1000.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                notes = "عربون",
                sourceSystem = ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT
            ),
            onCompleted = { sheetOpen = false },
            onError = { msg ->
                isSaving = false
                capturedError = msg
                errorEvent = System.currentTimeMillis() to msg
            }
        )
        awaitCondition { capturedError != null && errorEvent != null }
        composeTestRule.onNodeWithTag("payment_form_error_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().assertIsDisplayed().assertIsEnabled()
        assertTrue(sheetOpen)
    }

    // 10. Test reversal of distributed FIFO & ADVANCE receipts restores installments and preserves audit trail
    @Test
    fun `10_reversalOfDistributedFifoAndAdvanceReceiptsRestoresInstallmentsAndAuditTrail`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 3)

        val rentPaidId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.RENT.name,
                amount = 3000.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            )
        )
        val advPaidId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.ADVANCE.name,
                amount = 2400.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                sourceSystem = ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT
            )
        )

        var insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertEquals(240_000L, insts[0].collectedHalalas)
        assertEquals(240_000L, insts[1].collectedHalalas)
        assertEquals(60_000L, insts[2].collectedHalalas)

        // Reverse ADVANCE receipt first
        val advEntity = db.paymentDao().getAllPaymentsOnce().first { it.id == advPaidId }
        val advReversal = repo.revertPaymentTransaction(advEntity, "خطأ في إدخال الدفعة المقدمة", "ar")
        assertTrue(advReversal.wasPaid)

        insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertEquals(240_000L, insts[0].collectedHalalas)
        assertEquals(60_000L, insts[1].collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, insts[1].status)
        assertEquals(0L, insts[2].collectedHalalas)
        assertEquals(InstallmentStatus.SCHEDULED.name, insts[2].status)

        // Reverse distributed RENT receipt
        val rentEntity = db.paymentDao().getAllPaymentsOnce().first { it.id == rentPaidId }
        val rentReversal = repo.revertPaymentTransaction(rentEntity, "شيك مرتجع", "ar")
        assertTrue(rentReversal.wasPaid)

        insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertTrue(insts.all { it.collectedHalalas == 0L && it.status == InstallmentStatus.SCHEDULED.name })

        // Verify original receipts preserved as REVERSED (not deleted) & audit trail exists
        val allPayments = db.paymentDao().getPaymentsForTenantOnce(fixture.tenantId)
        assertEquals(PaymentStatus.REVERSED.name, allPayments.first { it.id == advPaidId }.status)
        assertEquals(PaymentStatus.REVERSED.name, allPayments.first { it.id == rentPaidId }.status)
        val audits = db.contractScheduleAuditDao().getAllAuditLogsOnce().filter { it.tenantId == fixture.tenantId }
        assertTrue(audits.any { it.actionType == "REVERSE_PAYMENT_COLLECTION" })
    }

    // 11. Test duplicate allocation and duplicate receipt prevention
    @Test
    fun `11_duplicateAllocationAndDuplicateReceiptPrevention`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)

        // A) Duplicate sourceKey blocked on savePayment
        val firstId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.RENT.name,
                amount = 6000.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT,
                sourceKey = "UNIQUE_SRC_KEY_11"
            )
        )
        assertTrue(firstId > 0L)

        var dupRejected = false
        try {
            repo.savePayment(
                PaymentEntity(
                    receiptNumber = "",
                    tenantId = fixture.tenantId,
                    tenantNameSnapshot = "خالد العتيبي",
                    propertyId = fixture.propertyId,
                    unitId = fixture.unitId,
                    category = PaymentCategory.RENT.name,
                    amount = 6000.0,
                    dueDateMillis = System.currentTimeMillis(),
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT,
                    sourceKey = "UNIQUE_SRC_KEY_11"
                )
            )
        } catch (_: IllegalStateException) {
            dupRejected = true
        }
        assertTrue("Duplicate sourceKey insert must be rejected", dupRejected)

        // B) Double applyFifoCarryoverForTenant does nothing
        val secondCarry = repo.applyFifoCarryoverForTenant(fixture.tenantId)
        assertFalse(secondCarry.applied)

        // C) Double allocateUnallocatedCollectionToInstallment on same transaction rejects second time
        val schedule = db.paymentScheduleDao().getSchedulesForTenantOnce(fixture.tenantId).first { it.isActive }
        val extraDate = RiyadhDate(2027, 3, 1)
        val extraInstId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                scheduleId = schedule.id,
                scheduleKey = schedule.scheduleKey,
                installmentKey = "${schedule.scheduleKey}:inst:dup:3",
                tenantId = fixture.tenantId,
                unitId = fixture.unitId,
                propertyId = fixture.propertyId,
                periodIndex = 3,
                dueDateIso = extraDate.toIsoDate(),
                dueDateMillis = extraDate.toStartOfDayMillis(),
                periodStartMillis = extraDate.toStartOfDayMillis(),
                periodEndMillis = RiyadhDate(2027, 3, 31).toEndOfDayMillis(),
                category = PaymentCategory.RENT.name,
                expectedHalalas = 240_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name
            )
        )
        val remTx = db.paymentCollectionDao().getByLegacyPaymentIdOnce(firstId)
            .first { it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name }
        val alloc1 = repo.allocateUnallocatedCollectionToInstallment(remTx.id, extraInstId)
        assertTrue(alloc1 is InstallmentCollectionOperationResult.Success)
        val alloc2 = repo.allocateUnallocatedCollectionToInstallment(remTx.id, extraInstId)
        assertTrue(alloc2 is InstallmentCollectionOperationResult.Rejected)

        // D) Attempting confirmPaymentsUnified on an already-settled open claim rejects cleanly
        val settledClaim = fixture.initialOpenClaims.first()
        var settledClaimRejected = false
        try {
            repo.confirmPaymentsUnified(
                sourcePayments = listOf(settledClaim),
                extraItems = emptyList(),
                isPartial = false,
                paidAmount = 2400.0,
                paymentMethod = PaymentMethod.CASH,
                userNotes = "",
                languageCode = "ar"
            )
        } catch (_: IllegalStateException) {
            settledClaimRejected = true
        }
        assertTrue("Collecting an already-settled claim must be rejected", settledClaimRejected)
    }

    // 12. Test immediate UI updates in TenantDetailScreen & FinancialsScreen after collection + error retention
    @Test
    fun `12_immediateUiUpdatesInTenantDetailAndFinancialsScreenAfterCollectionAndErrorRetention`() {
        val fixture = seedMonthlyLease(tenantName = "طارق الدوسري", monthlyRent = 2400.0, months = 2)
        val vm = createViewModel()
        awaitCondition {
            vm.uiState.value.isReady &&
                vm.uiState.value.scheduledInstallments.count { it.tenantId == fixture.tenantId } == 2
        }

        var showSheet by mutableStateOf(false)
        var isSaving by mutableStateOf(false)
        var saveErrorEvent by mutableStateOf<Pair<Long, String>?>(null)

        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.weight(1f)) {
                        FinancialsScreen(
                            uiState = state,
                            onAddPaymentClick = { showSheet = true },
                            onAddExpenseClick = {},
                            onMarkPaid = {},
                            onMarkExpensePaid = {},
                            onDeleteExpense = {},
                            onExportSingleReceiptPdf = { _, _ -> }
                        )
                    }
                    androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.weight(1f)) {
                        TenantDetailScreen(
                            tenantId = fixture.tenantId,
                            uiState = state,
                            onCopyDocumentUri = { _, _, _ -> },
                            onUpdateTenant = {},
                            onEditTenant = {},
                            onRenewContract = { _, _, _ -> },
                            onVacateUnitWithReason = { _, _, _ -> },
                            onDeleteTenant = {},
                            onMarkPaymentPaid = {},
                            onExportSingleReceiptPdf = { _, _ -> },
                            onAddPaymentForTenant = { showSheet = true },
                            onBack = {}
                        )
                    }
                    if (showSheet) {
                        PaymentFormSheet(
                            tenants = state.tenants,
                            units = state.units,
                            properties = state.properties,
                            preselectedTenantId = fixture.tenantId,
                            isSaving = isSaving,
                            saveErrorEvent = saveErrorEvent,
                            onDismiss = { if (!isSaving) showSheet = false },
                            onSave = { payment ->
                                isSaving = true
                                vm.savePayment(
                                    payment = payment,
                                    onCompleted = {
                                        isSaving = false
                                        showSheet = false
                                    },
                                    onError = { err ->
                                        isSaving = false
                                        saveErrorEvent = System.currentTimeMillis() to err
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        assertTrue(vm.uiState.value.isCollectibleOpenClaim(fixture.initialOpenClaims[0]))
        assertEquals(2400.0, vm.uiState.value.resolvedClaimAmount(fixture.initialOpenClaims[1]), 0.001)

        var completed = false
        vm.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "طارق الدوسري",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.RENT.name,
                amount = 3000.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            ),
            onCompleted = { completed = true }
        )

        awaitCondition {
            completed &&
                vm.uiState.value.resolvedClaimAmount(fixture.initialOpenClaims[0]) == 0.0 &&
                vm.uiState.value.resolvedClaimAmount(fixture.initialOpenClaims[1]) == 1800.0 &&
                vm.uiState.value.payments.any {
                    it.tenantId == fixture.tenantId &&
                        it.statusEnum == PaymentStatus.PAID &&
                        it.amount == 3000.0
                }
        }
        composeTestRule.waitForIdle()

        val latestState = vm.uiState.value
        assertFalse(latestState.isCollectibleOpenClaim(fixture.initialOpenClaims[0]))
        assertEquals(1800.0, latestState.resolvedClaimAmount(fixture.initialOpenClaims[1]), 0.001)
        assertTrue(
            composeTestRule.onAllNodesWithText("3,000", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("1,800", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Verify PaymentFormSheet error retention when save fails
        showSheet = true
        composeTestRule.waitForIdle()
        saveErrorEvent = System.currentTimeMillis() to "خطأ تجريبي في الحفظ"
        awaitCondition {
            composeTestRule.onAllNodesWithTag("payment_form_error_text", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("payment_form_error_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().assertIsDisplayed().assertIsEnabled()
        assertTrue(showSheet)
    }
}
