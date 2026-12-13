package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.Migration13To14Executor
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CashCreditProofResolver
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.CreditEligibilityStatus
import com.example.domain.payments.CreditRejectionReason
import com.example.domain.payments.FifoCarryoverEngine
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.LegacyScheduleReconciler
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.ReceiptProvenance
import com.example.domain.payments.RiyadhDate
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportPeriodPreset
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.ui.MainViewModel
import com.example.ui.screens.PaymentFormSheet
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class Phase51A1ClosureFixesTest {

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
        workDir = Files.createTempDirectory("phase51a1_closure_test").toFile()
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
        dataStoreScopes.forEach { it.cancel() }
        dataStoreScopes.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(150L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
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
        val tenantId: Long
    )

    private fun seedMonthlyLease(
        tenantName: String = "خالد العتيبي",
        monthlyRent: Double = 2400.0,
        months: Int = 3
    ): LeaseFixture = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الياسمين", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "A-101", status = UnitStatus.VACANT.name, rentAmount = monthlyRent)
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
            generateInitialSchedulePayments = true,
            languageCode = "ar"
        )
        LeaseFixture(propId, unitId, tenantId)
    }

    // 1. Historical unknown-source ADVANCE in UNALLOCATED_HISTORICAL must NOT enter FIFO or auto-renewal,
    // while preserving historical cash totals and original records.
    @Test
    fun `01_historicalUnknownSourceAdvanceInUnallocatedHistoricalNeverEntersFifoOrRenewalAndPreservesCashTotals`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)

        val unknownAdvPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-LEGACY-ADV-1",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.ADVANCE.name,
                amount = 3000.0,
                dueDateMillis = RiyadhDate(2026, 12, 1).toStartOfDayMillis(),
                paidDateMillis = RiyadhDate(2026, 12, 1).toStartOfDayMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                notes = "دفعة مقدمة تاريخية",
                sourceSystem = ""
            )
        )
        val unknownAdvTxId = db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "LEGACY_TX_$unknownAdvPayId",
                installmentId = null,
                tenantId = fixture.tenantId,
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                receiptNumber = "REC-LEGACY-ADV-1",
                amountHalalas = 300_000L,
                paymentMethod = PaymentMethod.CASH.name,
                collectedAtMillis = RiyadhDate(2026, 12, 1).toStartOfDayMillis(),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                legacyPaymentId = unknownAdvPayId
            )
        )

        val proof = CashCreditProofResolver.resolveAll(
            transactions = db.paymentCollectionDao().getAllCollectionsOnce(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
        )
        assertTrue(proof.eligibleAssessments.isEmpty())
        val review = proof.manualReviewAssessments.single()
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, review.status)
        assertTrue(review.reasons.contains(CreditRejectionReason.UNSUPPORTED_FEE_CATEGORY))

        val enginePlan = FifoCarryoverEngine.plan(
            tenantId = fixture.tenantId,
            installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId),
            payments = db.paymentDao().getAllPaymentsOnce(),
            transactions = db.paymentCollectionDao().getAllCollectionsOnce(),
            today = RiyadhDate(2027, 2, 1)
        )
        assertTrue(enginePlan.rootPlans.isEmpty())
        assertEquals(0L, enginePlan.totalAllocatedHalalas)

        val carryResult = repo.applyFifoCarryoverForTenant(fixture.tenantId, today = RiyadhDate(2027, 2, 1))
        assertFalse(carryResult.applied)
        assertEquals(0L, carryResult.allocatedTotalHalalas)

        // Renewing contract must also NOT auto-carry unknown historical ADVANCE
        val tenantEntity = db.tenantDao().getTenantById(fixture.tenantId)!!
        repo.renewTenantContract(
            tenant = tenantEntity,
            newEndMillis = RiyadhDate(2027, 6, 30).toEndOfDayMillis(),
            newRentAmount = 2400.0,
            languageCode = "ar"
        )

        val allInsts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
        assertTrue("Unknown ADVANCE must never pay any installment across FIFO or renewal", allInsts.all { it.collectedHalalas == 0L })

        val txAfter = db.paymentCollectionDao().getByTransactionKey("LEGACY_TX_$unknownAdvPayId")!!
        assertEquals(unknownAdvTxId, txAfter.id)
        assertEquals(CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name, txAfter.allocationStatus)
        val payAfter = db.paymentDao().getAllPaymentsOnce().first { it.id == unknownAdvPayId }
        assertEquals(PaymentCategory.ADVANCE.name, payAfter.category)

        // Historical cash totals stay preserved
        val report = ReportsAnalyticsEngine.build(
            properties = db.propertyDao().getAllPropertiesOnce(),
            units = db.unitDao().getAllUnitsOnce(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            expenses = emptyList(),
            paymentSchedules = db.paymentScheduleDao().getAllSchedulesOnce(),
            scheduledInstallments = allInsts,
            paymentCollections = db.paymentCollectionDao().getAllCollectionsOnce(),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolver.resolve(
                payments = db.paymentDao().getAllPaymentsOnce(),
                schedules = db.paymentScheduleDao().getAllSchedulesOnce(),
                installments = allInsts,
                collections = db.paymentCollectionDao().getAllCollectionsOnce(),
                customSchedules = emptyList()
            ),
            filter = ReportPeriodFilter(preset = ReportPeriodPreset.ALL_RECORDS)
        )
        assertEquals(3000.0, report.kpis.advanceCollectedTotal, 0.01)
        assertEquals(3000.0, report.kpis.grossCashInflowTotal, 0.01)
    }

    // 2. Explicitly documented contract rent ADVANCE (SOURCE_ADVANCE_RENT_CREDIT) remains eligible for FIFO
    @Test
    fun `02_confirmedContractAdvanceRemainsEligibleAndAllocatesFifo`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)

        val confirmedAdvId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-CONF-ADV-1",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.ADVANCE.name,
                amount = 3000.0,
                dueDateMillis = RiyadhDate(2026, 12, 1).toStartOfDayMillis(),
                paidDateMillis = RiyadhDate(2026, 12, 1).toStartOfDayMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                notes = "دفعة مقدمة عن الإيجار",
                sourceSystem = ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT
            )
        )
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "REM:LEGACY_TX_$confirmedAdvId:v1",
                installmentId = null,
                tenantId = fixture.tenantId,
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                receiptNumber = "REC-CONF-ADV-1",
                amountHalalas = 300_000L,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                collectedAtMillis = RiyadhDate(2026, 12, 1).toStartOfDayMillis(),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                notes = "[CREDIT_ROOT=LEGACY_TX_$confirmedAdvId|ORIG_H=300000]",
                legacyPaymentId = confirmedAdvId
            )
        )

        val proof = CashCreditProofResolver.resolveAll(
            transactions = db.paymentCollectionDao().getAllCollectionsOnce(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
        )
        assertEquals(1, proof.eligibleAssessments.size)
        assertEquals(CreditEligibilityStatus.ELIGIBLE_CASH_CREDIT, proof.eligibleAssessments.single().status)

        val carryResult = repo.applyFifoCarryoverForTenant(fixture.tenantId, today = RiyadhDate(2027, 2, 1))
        assertTrue(carryResult.applied)
        assertEquals(300_000L, carryResult.allocatedTotalHalalas)

        val insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertEquals(240_000L, insts[0].collectedHalalas)
        assertEquals(InstallmentStatus.PAID.name, insts[0].status)
        assertEquals(60_000L, insts[1].collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, insts[1].status)
    }

    // 3. Legacy ADVANCE containing earnest money or fees must NOT enter FIFO (even if provenance claimed rent credit)
    @Test
    fun `03_legacyAdvanceWithEarnestMoneyOrFeesNeverEntersFifo`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)

        val earnestPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-EARNEST-1",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.ADVANCE.name,
                amount = 1500.0,
                dueDateMillis = RiyadhDate(2026, 12, 5).toStartOfDayMillis(),
                paidDateMillis = RiyadhDate(2026, 12, 5).toStartOfDayMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                notes = "عربون حجز وحدة",
                sourceSystem = ""
            )
        )
        val feeTaintedAdvanceId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-ADV-FEE-2",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.ADVANCE.name,
                amount = 1200.0,
                dueDateMillis = RiyadhDate(2026, 12, 6).toStartOfDayMillis(),
                paidDateMillis = RiyadhDate(2026, 12, 6).toStartOfDayMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                notes = "دفعة مقدمة مع رسوم إدارية وتأمين مسترد",
                sourceSystem = ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT
            )
        )
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "LEGACY_TX_$earnestPayId",
                installmentId = null,
                tenantId = fixture.tenantId,
                receiptNumber = "REC-EARNEST-1",
                amountHalalas = 150_000L,
                paymentMethod = PaymentMethod.CASH.name,
                collectedAtMillis = RiyadhDate(2026, 12, 5).toStartOfDayMillis(),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                legacyPaymentId = earnestPayId
            )
        )
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "LEGACY_TX_$feeTaintedAdvanceId",
                installmentId = null,
                tenantId = fixture.tenantId,
                receiptNumber = "REC-ADV-FEE-2",
                amountHalalas = 120_000L,
                paymentMethod = PaymentMethod.CASH.name,
                collectedAtMillis = RiyadhDate(2026, 12, 6).toStartOfDayMillis(),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                legacyPaymentId = feeTaintedAdvanceId
            )
        )

        val proof = CashCreditProofResolver.resolveAll(
            transactions = db.paymentCollectionDao().getAllCollectionsOnce(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
        )
        assertTrue(proof.eligibleAssessments.isEmpty())
        assertEquals(2, proof.manualReviewAssessments.size)

        val carryResult = repo.applyFifoCarryoverForTenant(fixture.tenantId, today = RiyadhDate(2027, 2, 1))
        assertFalse(carryResult.applied)
        assertEquals(0L, carryResult.allocatedTotalHalalas)
        assertTrue(db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId).all { it.collectedHalalas == 0L })
    }

    // 4. Legacy migration (LegacyScheduleReconciler + Migration13To14Executor) does NOT convert unknown ADVANCE into confirmed rent credit
    @Test
    fun `04_legacyMigrationDoesNotConvertUnknownAdvanceIntoConfirmedRentCreditOrFifo`() {
        val prop = PropertyEntity(id = 1L, name = "عقار النور", location = "الرياض")
        val unit = UnitEntity(id = 2L, propertyId = 1L, unitNumber = "B-2", status = UnitStatus.OCCUPIED.name, rentAmount = 2000.0)
        val tenant = TenantEntity(
            id = 3L,
            propertyId = 1L,
            unitId = 2L,
            fullName = "سعد الدوسري",
            primaryPhone = "0550001122",
            leaseStartMillis = RiyadhDate(2026, 1, 1).toStartOfDayMillis(),
            leaseEndMillis = RiyadhDate(2026, 12, 31).toEndOfDayMillis(),
            rentAmount = 2000.0,
            paymentCycle = PaymentCycle.MONTHLY.name
        )
        val legacyUnknownAdvance = PaymentEntity(
            id = 55L,
            receiptNumber = "LEG-ADV-55",
            tenantId = 3L,
            tenantNameSnapshot = "سعد الدوسري",
            propertyId = 1L,
            unitId = 2L,
            category = PaymentCategory.ADVANCE.name,
            amount = 2000.0,
            dueDateMillis = RiyadhDate(2026, 2, 1).toStartOfDayMillis(),
            paidDateMillis = RiyadhDate(2026, 2, 1).toStartOfDayMillis(),
            status = PaymentStatus.PAID.name,
            paymentMethod = PaymentMethod.CASH.name,
            notes = "دفعة مقدمة من بيانات قديمة",
            sourceSystem = ""
        )

        val plan = LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(legacyUnknownAdvance),
            customSchedules = emptyList(),
            today = RiyadhDate(2026, 3, 1)
        )

        // Migrated transaction remains UNALLOCATED_HISTORICAL without installing any ADVANCE schedule installment
        assertTrue(plan.installments.none { it.category == PaymentCategory.ADVANCE })
        val migratedTx = plan.transactions.single { it.legacyPaymentId == 55L }
        assertEquals(CollectionAllocationStatus.UNALLOCATED_HISTORICAL, migratedTx.allocationStatus)
        assertEquals(200_000L, migratedTx.amountHalalas)

        // Proof & FIFO engine MUST still reject the migrated unknown ADVANCE
        val migratedTxEntity = PaymentCollectionTransactionEntity(
            id = 1L,
            transactionKey = migratedTx.transactionKey,
            installmentId = null,
            tenantId = 3L,
            receiptNumber = legacyUnknownAdvance.receiptNumber,
            amountHalalas = migratedTx.amountHalalas,
            collectedAtMillis = migratedTx.collectedAtMillis,
            allocationStatus = migratedTx.allocationStatus.name,
            legacyPaymentId = 55L
        )
        val proof = CashCreditProofResolver.classifyTransaction(
            transaction = migratedTxEntity,
            allTransactions = listOf(migratedTxEntity),
            payments = listOf(legacyUnknownAdvance)
        )
        assertEquals(CreditEligibilityStatus.NEEDS_MANUAL_REVIEW, proof.status)
        assertTrue(proof.reasons.contains(CreditRejectionReason.UNSUPPORTED_FEE_CATEGORY))

        // Verify Migration13To14Executor.execute on an actual v13 dataset keeps sourceSystem empty and isolates ADVANCE
        val rawDb: SupportSQLiteDatabase = db.openHelper.writableDatabase
        rawDb.execSQL("DELETE FROM payments")
        rawDb.execSQL("DELETE FROM tenants")
        rawDb.execSQL("DELETE FROM units")
        rawDb.execSQL("DELETE FROM properties")

        runBlocking {
            db.propertyDao().insertProperty(PropertyEntity(id = 1L, name = "برج الشرق", location = "الخبر"))
            db.unitDao().insertUnit(UnitEntity(id = 2L, propertyId = 1L, unitNumber = "U1", status = UnitStatus.OCCUPIED.name, rentAmount = 2000.0))
            db.tenantDao().insertTenant(
                TenantEntity(
                    id = 3L,
                    propertyId = 1L,
                    unitId = 2L,
                    fullName = "سعد الدوسري",
                    primaryPhone = "0550001122",
                    leaseStartMillis = RiyadhDate(2026, 1, 1).toStartOfDayMillis(),
                    leaseEndMillis = RiyadhDate(2026, 6, 30).toEndOfDayMillis(),
                    rentAmount = 2000.0,
                    paymentCycle = PaymentCycle.MONTHLY.name,
                    isActive = true
                )
            )
            db.paymentDao().insertPayment(
                PaymentEntity(
                    id = 55L,
                    receiptNumber = "LEG-ADV-55",
                    tenantId = 3L,
                    tenantNameSnapshot = "سعد الدوسري",
                    propertyId = 1L,
                    unitId = 2L,
                    category = PaymentCategory.ADVANCE.name,
                    amount = 2000.0,
                    dueDateMillis = RiyadhDate(2026, 2, 1).toStartOfDayMillis(),
                    paidDateMillis = RiyadhDate(2026, 2, 1).toStartOfDayMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    notes = "دفعة مقدمة غير محددة",
                    sourceSystem = ""
                )
            )
        }

        rawDb.execSQL("DROP TABLE IF EXISTS contract_schedule_audit_logs")
        rawDb.execSQL("DROP TABLE IF EXISTS payment_collection_transactions")
        rawDb.execSQL("DROP TABLE IF EXISTS scheduled_installments")
        rawDb.execSQL("DROP TABLE IF EXISTS payment_schedules")

        Migration13To14Executor.execute(rawDb)

        val migratedPayments = runBlocking { db.paymentDao().getAllPaymentsOnce() }
        val migratedPay = migratedPayments.first { it.id == 55L }
        assertEquals("", migratedPay.sourceSystem)
        assertFalse(ReceiptProvenance.isConfirmedContractAdvance(migratedPay))

        val migratedPlan = runBlocking {
            FifoCarryoverEngine.plan(
                tenantId = 3L,
                installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(3L),
                payments = migratedPayments,
                transactions = db.paymentCollectionDao().getAllCollectionsOnce(),
                today = RiyadhDate(2026, 3, 1)
            )
        }
        assertTrue(migratedPlan.rootPlans.isEmpty())
        assertEquals(0L, migratedPlan.totalAllocatedHalalas)
    }

    // 5. sourceKey in PaymentFormSheet must stay constant across retries after save failure
    @Test
    fun `05_paymentFormSheetPreservesSameSourceKeyAcrossRetriesAfterFailure`() {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.tenants.any { it.id == fixture.tenantId } }

        val capturedSourceKeys = mutableListOf<String?>()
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
                            capturedSourceKeys += payment.sourceKey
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

        val vmRepoField = MainViewModel::class.java.getDeclaredField("repository").apply { isAccessible = true }
        val vmRepo = vmRepoField.get(vm) as PropertyRepository

        // First attempt: transient DB failure triggers rollback & keeps form open
        vmRepo.midSavePaymentFailureHook = {
            throw IllegalStateException("فشل مؤقت أثناء الحفظ")
        }
        composeTestRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextReplacement("2400")
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()

        awaitCondition { capturedSourceKeys.size == 1 && errorEvent != null && !isSaving }
        composeTestRule.onNodeWithTag("payment_form_error_text").performScrollTo().assertIsDisplayed()
        assertTrue(sheetOpen)

        // Second attempt (still fails): sourceKey MUST still be identical
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()
        awaitCondition { capturedSourceKeys.size == 2 && !isSaving }

        // Third attempt (succeeds after clearing failure hook): sourceKey MUST still be identical
        vmRepo.midSavePaymentFailureHook = null
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()
        awaitCondition { capturedSourceKeys.size == 3 && !sheetOpen }

        assertEquals(3, capturedSourceKeys.size)
        val firstKey = capturedSourceKeys[0]
        assertNotNull(firstKey)
        assertFalse(firstKey.isNullOrBlank())
        assertEquals(firstKey, capturedSourceKeys[1])
        assertEquals(firstKey, capturedSourceKeys[2])

        val savedPayments = runBlocking { db.paymentDao().getPaymentsForTenantOnce(fixture.tenantId) }
            .filter { it.sourceSystem == ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT }
        assertEquals(1, savedPayments.size)
        assertEquals(firstKey, savedPayments.single().sourceKey)
    }

    // 6. Repeated save with the same sourceKey must NEVER create a duplicate receipt or allocation
    @Test
    fun `06_repeatedSaveWithSameSourceKeyBlocksDuplicateReceiptAndDuplicateAllocation`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)
        val stableKey = UUID.randomUUID().toString()

        val rentId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.RENT.name,
                amount = 2400.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT,
                sourceKey = stableKey
            )
        )
        assertTrue(rentId > 0L)

        var rentDupRejected = false
        try {
            repo.savePayment(
                PaymentEntity(
                    receiptNumber = "",
                    tenantId = fixture.tenantId,
                    tenantNameSnapshot = "خالد العتيبي",
                    propertyId = fixture.propertyId,
                    unitId = fixture.unitId,
                    category = PaymentCategory.RENT.name,
                    amount = 2400.0,
                    dueDateMillis = System.currentTimeMillis(),
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT,
                    sourceKey = stableKey
                )
            )
        } catch (_: IllegalStateException) {
            rentDupRejected = true
        }
        assertTrue("Repeated RENT save with same sourceKey must fail", rentDupRejected)

        // Also test blank sourceSystem deduplication (e.g., programmatic caller omitting sourceSystem)
        val blankKey = UUID.randomUUID().toString()
        val blankId = repo.savePayment(
            PaymentEntity(
                receiptNumber = "",
                tenantId = fixture.tenantId,
                tenantNameSnapshot = "خالد العتيبي",
                propertyId = fixture.propertyId,
                unitId = fixture.unitId,
                category = PaymentCategory.BROKERAGE_FEE.name,
                amount = 500.0,
                dueDateMillis = System.currentTimeMillis(),
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                sourceSystem = "",
                sourceKey = blankKey
            )
        )
        assertTrue(blankId > 0L)
        var blankDupRejected = false
        try {
            repo.savePayment(
                PaymentEntity(
                    receiptNumber = "",
                    tenantId = fixture.tenantId,
                    tenantNameSnapshot = "خالد العتيبي",
                    propertyId = fixture.propertyId,
                    unitId = fixture.unitId,
                    category = PaymentCategory.BROKERAGE_FEE.name,
                    amount = 500.0,
                    dueDateMillis = System.currentTimeMillis(),
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    sourceSystem = "",
                    sourceKey = blankKey
                )
            )
        } catch (_: IllegalStateException) {
            blankDupRejected = true
        }
        assertTrue("Repeated save with same sourceKey & blank sourceSystem must fail", blankDupRejected)

        val insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertEquals(240_000L, insts[0].collectedHalalas)
        assertEquals(0L, insts[1].collectedHalalas)
        assertEquals(1, db.paymentCollectionDao().getByLegacyPaymentIdOnce(rentId).size)
    }

    // 7. Reopening form (or saving another receipt after success) generates a new sourceKey
    @Test
    fun `07_newReceiptAfterClosingAndReopeningFormUsesNewSourceKey`() {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 3)
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.tenants.any { it.id == fixture.tenantId } }

        val capturedKeys = mutableListOf<String?>()
        var sheetOpen by mutableStateOf(true)
        var isSaving by mutableStateOf(false)
        var saveSuccessEvent by mutableStateOf<Long?>(null)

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
                        saveSuccessEvent = saveSuccessEvent,
                        onDismiss = { if (!isSaving) sheetOpen = false },
                        onSave = { payment ->
                            capturedKeys += payment.sourceKey
                            isSaving = true
                            vm.savePayment(
                                payment = payment,
                                onCompleted = {
                                    isSaving = false
                                    saveSuccessEvent = System.currentTimeMillis()
                                    sheetOpen = false
                                },
                                onError = {
                                    isSaving = false
                                }
                            )
                        }
                    )
                }
            }
        }

        // 1st receipt creation
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextReplacement("2400")
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()
        awaitCondition { capturedKeys.size == 1 && !sheetOpen }

        // Reopen form for 2nd distinct receipt creation
        composeTestRule.runOnUiThread { sheetOpen = true }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextReplacement("1200")
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()
        awaitCondition { capturedKeys.size == 2 && !sheetOpen }

        assertNotNull(capturedKeys[0])
        assertNotNull(capturedKeys[1])
        assertNotEquals(
            "Reopening PaymentFormSheet for a new receipt must issue a fresh sourceKey",
            capturedKeys[0],
            capturedKeys[1]
        )

        val directRentCount = runBlocking {
            db.paymentDao().getPaymentsForTenantOnce(fixture.tenantId)
                .count { it.sourceSystem == ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT }
        }
        assertEquals(2, directRentCount)
    }

    // 8. RENT receipt with explicit fee/earnest description must stop FIFO & reject without silent reclassification,
    // while general/vague words like "صيانة" or "تسعير" remain allowed on RENT.
    @Test
    fun `08_rentReceiptWithExplicitFeeDescriptionIsRejectedWithoutFifoAndGeneralWordsDoNotFalsePositive`() {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 2)
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.tenants.any { it.id == fixture.tenantId } }

        // A) Repository blocks explicit fee / earnest keywords on SOURCE_DIRECT_RENT_RECEIPT and blank-source RENT
        val explicitFeeNotes = listOf(
            "رسوم إدارية للمكتب",
            "عمولة سعي الوساطة",
            "عربون حجز أولي",
            "إيجار شهري مع رسوم إدارية وتأمين مسترد"
        )
        runBlocking {
            explicitFeeNotes.forEachIndexed { idx, badNote ->
                var rejected = false
                try {
                    repo.savePayment(
                        PaymentEntity(
                            receiptNumber = "",
                            tenantId = fixture.tenantId,
                            tenantNameSnapshot = "خالد العتيبي",
                            propertyId = fixture.propertyId,
                            unitId = fixture.unitId,
                            category = PaymentCategory.RENT.name,
                            amount = 2400.0,
                            dueDateMillis = System.currentTimeMillis(),
                            paidDateMillis = System.currentTimeMillis(),
                            status = PaymentStatus.PAID.name,
                            paymentMethod = PaymentMethod.CASH.name,
                            notes = badNote,
                            sourceSystem = if (idx % 2 == 0) ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT else ""
                        )
                    )
                } catch (_: IllegalArgumentException) {
                    rejected = true
                }
                assertTrue("Explicit non-rent description '$badNote' must reject RENT auto-allocation", rejected)
            }
        }
        // Verify nothing entered FIFO or got silently reclassified
        runBlocking {
            assertTrue(db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId).all { it.collectedHalalas == 0L })
            assertTrue(
                db.paymentDao().getPaymentsForTenantOnce(fixture.tenantId)
                    .none { it.statusEnum == PaymentStatus.PAID }
            )
        }

        // B) UI surfaces clear validation error and keeps PaymentFormSheet open when user enters explicit fee in RENT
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
        composeTestRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextReplacement("2400")
        composeTestRule.onNodeWithTag("payment_notes_input").performScrollTo().performTextReplacement("عمولة سعي إدارية")
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()

        awaitCondition { errorEvent != null && !isSaving }
        composeTestRule.onNodeWithTag("payment_form_error_text").performScrollTo().assertIsDisplayed()
        assertTrue(sheetOpen)

        // C) General non-fee wording ("ملاحظة صيانة بسيطة" / "تسعير جديد للموسم") must NOT false-positive
        runBlocking {
            val nonFeeNoteId = repo.savePayment(
                PaymentEntity(
                    receiptNumber = "",
                    tenantId = fixture.tenantId,
                    tenantNameSnapshot = "خالد العتيبي",
                    propertyId = fixture.propertyId,
                    unitId = fixture.unitId,
                    category = PaymentCategory.RENT.name,
                    amount = 2400.0,
                    dueDateMillis = System.currentTimeMillis(),
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name,
                    paymentMethod = PaymentMethod.CASH.name,
                    notes = "إيجار الشهر مع ملاحظة صيانة بسيطة وتسعير جديد",
                    sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
                )
            )
            assertTrue(nonFeeNoteId > 0L)
            val insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
                .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
            assertEquals(240_000L, insts[0].collectedHalalas)
        }
    }

    // 9. Normal RENT receipt continues working unchanged (3,000 vs 2,400 FIFO -> 2,400 + 600)
    @Test
    fun `09_normalRentReceiptContinuesAllocatingFifoUnchanged`() = runBlocking {
        val fixture = seedMonthlyLease(monthlyRent = 2400.0, months = 3)
        val savedId = repo.savePayment(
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
                notes = "سداد إيجار الشهر الأول وجزء من الثاني",
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            )
        )
        assertTrue(savedId > 0L)

        val insts = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(fixture.tenantId)
            .sortedWith(compareBy({ it.dueDateMillis }, { it.periodIndex }))
        assertEquals(240_000L, insts[0].collectedHalalas)
        assertEquals(InstallmentStatus.PAID.name, insts[0].status)
        assertEquals(60_000L, insts[1].collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, insts[1].status)
        assertEquals(0L, insts[2].collectedHalalas)
    }

    // 10. Tenant without an installment schedule receiving RENT receipt gets explicit handling without losing
    // the receipt or mutating its category/sourceSystem.
    @Test
    fun `10_tenantWithoutInstallmentScheduleHandlesRentReceiptExplicitlyWithoutLosingMeaning`() {
        val unscheduledTenantId = runBlocking {
            val propId = db.propertyDao().insertProperty(PropertyEntity(name = "مجمع الواحة", location = "جدة"))
            val unitId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "C-9", status = UnitStatus.OCCUPIED.name, rentAmount = 1800.0)
            )
            db.tenantDao().insertTenant(
                TenantEntity(
                    propertyId = propId,
                    unitId = unitId,
                    fullName = "سالم القحطاني",
                    primaryPhone = "0559988776",
                    leaseStartMillis = RiyadhDate(2027, 1, 1).toStartOfDayMillis(),
                    leaseEndMillis = RiyadhDate(2027, 12, 31).toEndOfDayMillis(),
                    rentAmount = 1800.0,
                    paymentCycle = PaymentCycle.MONTHLY.name
                )
            )
        }
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.tenants.any { it.id == unscheduledTenantId } }

        val toasts = mutableListOf<String>()
        val collectScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val toastJob = collectScope.launch {
            vm.toastMessage.collect { toasts += it }
        }

        var sheetOpen by mutableStateOf(true)
        var isSaving by mutableStateOf(false)

        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                if (sheetOpen) {
                    PaymentFormSheet(
                        tenants = state.tenants,
                        units = state.units,
                        properties = state.properties,
                        preselectedTenantId = unscheduledTenantId,
                        isSaving = isSaving,
                        hasScheduleForSelectedTenant = { tid ->
                            state.scheduledInstallments.any { inst ->
                                inst.tenantId == tid &&
                                    inst.category == PaymentCategory.RENT.name &&
                                    inst.status != InstallmentStatus.CANCELLED.name
                            }
                        },
                        onDismiss = { if (!isSaving) sheetOpen = false },
                        onSave = { payment ->
                            isSaving = true
                            vm.savePayment(
                                payment = payment,
                                onCompleted = {
                                    isSaving = false
                                    sheetOpen = false
                                },
                                onError = {
                                    isSaving = false
                                }
                            )
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        // Explicit no-schedule notice must be shown in UI (not the misleading FIFO hint)
        composeTestRule.onNodeWithTag("payment_no_schedule_hint").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextReplacement("1800")
        composeTestRule.onNodeWithTag("payment_notes_input").performScrollTo().performTextReplacement("إيجار مستلم قبل إعداد الجدول")
        composeTestRule.onNodeWithTag("save_payment_button").performScrollTo().performClick()

        awaitCondition { !sheetOpen && toasts.isNotEmpty() }
        toastJob.cancel()
        collectScope.cancel()

        // Explicit toast must inform the user about unscheduled review handling
        assertTrue(
            "Expected explanatory unscheduled-rent toast, got $toasts",
            toasts.any { it.contains("لا يملك جدول أقساط معتمد") || it.contains("no confirmed installment schedule") }
        )

        runBlocking {
            val savedPayments = db.paymentDao().getPaymentsForTenantOnce(unscheduledTenantId)
            assertEquals(1, savedPayments.size)
            val saved = savedPayments.single()
            assertEquals(PaymentCategory.RENT.name, saved.category)
            assertEquals(ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT, saved.sourceSystem)
            assertEquals(1800.0, saved.amount, 0.01)

            val slices = db.paymentCollectionDao().getByLegacyPaymentIdOnce(saved.id)
            assertEquals(1, slices.size)
            val slice = slices.single()
            assertEquals(CollectionAllocationStatus.UNALLOCATED_REVIEW.name, slice.allocationStatus)
            assertTrue(slice.notes.contains("[CREDIT_ROOT=LEGACY_TX_${saved.id}|ORIG_H=180000]"))
            assertTrue(slice.notes.contains("لا يوجد جدول أقساط معتمد للمستأجر"))

            val audits = db.contractScheduleAuditDao().getAllAuditLogsOnce()
                .filter { it.tenantId == unscheduledTenantId && it.actionType == "UNSCHEDULED_RENT_RECEIPT_SAVED" }
            assertEquals(1, audits.size)
        }
    }
}
