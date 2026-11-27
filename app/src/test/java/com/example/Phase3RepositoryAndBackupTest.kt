package com.example

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.FormDraftEntity
import com.example.data.local.ImportBatchEntity
import com.example.data.local.ImportItemLogEntity
import com.example.data.local.ImportedAttachmentEntity
import com.example.data.local.InstallmentCollectionOperationResult
import com.example.data.local.LeaseGroupEntity
import com.example.data.local.LeaseGroupUnitCrossRef
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.Migration13To14Executor
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PendingReviewConfirmationResult
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.TenantType
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.data.local.UserAccountEntity
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.RiyadhDate
import com.example.ui.InstallmentOperationState
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.screens.BackupScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.BackupManager
import com.example.utils.BackupRestoreInspection
import com.example.utils.BackupSnapshot
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import android.os.Looper
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class Phase3RepositoryAndBackupTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var settingsStore: SettingsDataStore
    private val openDbs = mutableListOf<AppDatabase>()
    private val dbNames = mutableListOf<String>()
    private val viewModelStore = ViewModelStore()
    private var viewModelCounter = 0

    private fun dateMillis(year: Int, month: Int, day: Int): Long =
        RiyadhDate(year, month, day).toStartOfDayMillis()

    private fun createTestViewModel(): MainViewModel {
        val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(context)
        return ViewModelProvider(viewModelStore, factory)["test_vm_${viewModelCounter++}", MainViewModel::class.java]
    }

    private fun resetFileProviderCache() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            val cache = field.get(null) as? MutableMap<*, *>
            cache?.clear()
        }
    }

    @Before
    fun setUp() {
        resetFileProviderCache()
        context = ApplicationProvider.getApplicationContext()
        settingsStore = SettingsDataStore(context)
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
    }

    @After
    fun tearDown() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        viewModelStore.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        openDbs.forEach {
            runCatching { it.close() }
        }
        openDbs.clear()
        dbNames.forEach { context.deleteDatabase(it) }
        dbNames.clear()
        runCatching { AppDatabase.resetInstanceForTest() }
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
        resetFileProviderCache()
    }

    private fun createIsolatedRepository(prefix: String = "phase3b"): Pair<AppDatabase, PropertyRepository> {
        val dbName = "${prefix}_${System.nanoTime()}.db"
        dbNames.add(dbName)
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        openDbs.add(db)
        Migration13To14Executor.installIntegrityTriggers(db.openHelper.writableDatabase)
        val repo = PropertyRepository(context, db, settingsStore)
        return db to repo
    }

    private suspend fun seedSingleScheduleAndInstallment(
        db: AppDatabase,
        expectedHalalas: Long = 100_000L,
        approvalState: InstallmentApprovalState = InstallmentApprovalState.CONFIRMED,
        scheduleKey: String = "SCH-TEST-1",
        installmentKey: String = "INST-TEST-1",
        dueDate: RiyadhDate = RiyadhDate(2026, 6, 1)
    ): Pair<Long, Long> {
        val propId = db.propertyDao().insertProperty(
            PropertyEntity(name = "برج الاختبار", location = "الرياض", propertyType = PropertyType.APARTMENT_BUILDING.name)
        )
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 1000.0, rentBasis = RentBasis.MONTHLY.name)
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "أحمد محمد",
                primaryPhone = "0550001122",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                rentAmount = expectedHalalas / 100.0,
                paymentCycle = PaymentCycle.MONTHLY.name
            )
        )
        val scheduleId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = scheduleKey,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                baseAmountHalalas = expectedHalalas,
                anchorDayOfMonth = dueDate.dayOfMonth,
                totalScheduledHalalas = expectedHalalas,
                sourceOrigin = "NEW_SCHEDULE"
            )
        )
        val instId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = installmentKey,
                scheduleId = scheduleId,
                scheduleKey = scheduleKey,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "أحمد محمد",
                propertyNameSnapshot = "برج الاختبار",
                unitNumberSnapshot = "101",
                periodIndex = 1,
                category = PaymentCategory.RENT.name,
                title = "قسط اختبار",
                dueDateIso = dueDate.toIsoDate(),
                dueDateMillis = dueDate.toStartOfDayMillis(),
                periodStartMillis = dueDate.toStartOfDayMillis(),
                periodEndMillis = dueDate.toStartOfDayMillis(),
                expectedHalalas = expectedHalalas,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name,
                approvalState = approvalState.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name
            )
        )
        return scheduleId to instId
    }

    @Test
    fun condition1_repository_preventsDoubleAllocation_andPreventsOverpaymentExceedingRemaining() = runBlocking {
        val (db, repo) = createIsolatedRepository("cond1_protect")
        val (scheduleId, inst1Id) = seedSingleScheduleAndInstallment(
            db = db,
            expectedHalalas = 100_000L,
            installmentKey = "INST-1",
            dueDate = RiyadhDate(2026, 6, 1)
        )
        val inst1 = db.scheduledInstallmentDao().getByIdOnce(inst1Id)!!
        val inst2Id = db.scheduledInstallmentDao().insertInstallment(
            inst1.copy(
                id = 0L,
                installmentKey = "INST-2",
                periodIndex = 2,
                dueDateIso = "2026-07-01",
                dueDateMillis = dateMillis(2026, 7, 1)
            )
        )
        db.paymentScheduleDao().updateSchedule(
            db.paymentScheduleDao().getByScheduleKey("SCH-TEST-1")!!.copy(totalScheduledHalalas = 200_000L)
        )

        // Attempt direct recording exceeding remaining without explicit approval -> Rejected
        val overpayReject = repo.recordInstallmentCollection(
            installmentId = inst1Id,
            amountHalalas = 120_000L,
            receiptNumber = "REC-OVER-01",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            collectedAtMillis = dateMillis(2026, 6, 1),
            today = RiyadhDate(2026, 6, 1)
        )
        assertTrue(overpayReject is InstallmentCollectionOperationResult.Rejected)
        assertEquals("OVERPAYMENT_NOT_ALLOWED", (overpayReject as InstallmentCollectionOperationResult.Rejected).code)
        assertEquals(0L, db.paymentCollectionDao().getAllocatedSumForInstallmentOnce(inst1Id))

        // Record partial 600.00 SAR cleanly
        val firstPartial = repo.recordInstallmentCollection(
            installmentId = inst1Id,
            amountHalalas = 60_000L,
            receiptNumber = "REC-P1-9901",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            collectedAtMillis = dateMillis(2026, 6, 1),
            today = RiyadhDate(2026, 6, 1)
        )
        assertTrue(firstPartial is InstallmentCollectionOperationResult.Success)
        val tx1 = (firstPartial as InstallmentCollectionOperationResult.Success).transaction
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, firstPartial.installment.status)
        assertEquals(60_000L, firstPartial.installment.collectedHalalas)

        // Attempting to re-allocate already ALLOCATED tx1 to installment #2 MUST reject inside @Transaction
        val doubleAlloc = repo.allocateUnallocatedCollectionToInstallment(
            transactionId = tx1.id,
            targetInstallmentId = inst2Id,
            today = RiyadhDate(2026, 6, 1)
        )
        assertTrue(doubleAlloc is InstallmentCollectionOperationResult.Rejected)
        assertEquals("COLLECTION_ALREADY_ALLOCATED", (doubleAlloc as InstallmentCollectionOperationResult.Rejected).code)
        assertEquals(inst1Id, db.paymentCollectionDao().getByIdOnce(tx1.id)!!.installmentId)
        assertEquals(0L, db.paymentCollectionDao().getAllocatedSumForInstallmentOnce(inst2Id))

        // Recording 500.00 SAR on inst1 where only 400.00 SAR remains MUST reject
        val excessSecond = repo.recordInstallmentCollection(
            installmentId = inst1Id,
            amountHalalas = 50_000L,
            receiptNumber = "REC-P2-EXCESS",
            paymentMethod = PaymentMethod.CASH,
            collectedAtMillis = dateMillis(2026, 6, 2),
            today = RiyadhDate(2026, 6, 2)
        )
        assertTrue(excessSecond is InstallmentCollectionOperationResult.Rejected)
        assertEquals(60_000L, db.paymentCollectionDao().getAllocatedSumForInstallmentOnce(inst1Id))

        // Insert unallocated tx of 500.00 SAR and try allocating to inst1 (400.00 remaining) -> Rejected
        val oversizedUnallocId = db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "UNALLOC-OVERSIZE",
                installmentId = null,
                installmentKey = null,
                tenantId = inst1.tenantId,
                receiptNumber = "REC-UNALLOC-500",
                amountHalalas = 50_000L,
                collectedAtMillis = dateMillis(2026, 6, 3),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name
            )
        )
        val exceedUnallocResult = repo.allocateUnallocatedCollectionToInstallment(
            transactionId = oversizedUnallocId,
            targetInstallmentId = inst1Id,
            today = RiyadhDate(2026, 6, 3)
        )
        assertTrue(exceedUnallocResult is InstallmentCollectionOperationResult.Rejected)
        assertEquals("EXCEEDS_INSTALLMENT_REMAINING", (exceedUnallocResult as InstallmentCollectionOperationResult.Rejected).code)

        // Allocating exact remaining 400.00 SAR succeeds & preserves distinct verbatim receipts
        val exactUnallocId = db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "UNALLOC-EXACT-400",
                installmentId = null,
                installmentKey = null,
                tenantId = inst1.tenantId,
                receiptNumber = "REC-P2-EXACT",
                amountHalalas = 40_000L,
                collectedAtMillis = dateMillis(2026, 6, 4),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name
            )
        )
        val allocatedSuccess = repo.allocateUnallocatedCollectionToInstallment(
            transactionId = exactUnallocId,
            targetInstallmentId = inst1Id,
            today = RiyadhDate(2026, 6, 4)
        )
        assertTrue(allocatedSuccess is InstallmentCollectionOperationResult.Success)
        val inst1After = db.scheduledInstallmentDao().getByIdOnce(inst1Id)!!
        assertEquals(InstallmentStatus.PAID.name, inst1After.status)
        assertEquals(100_000L, inst1After.collectedHalalas)

        val linkedReceipts = db.paymentCollectionDao().getAllocatedCollectionsForInstallmentOnce(inst1Id)
            .map { it.receiptNumber }
            .toSet()
        assertEquals(setOf("REC-P1-9901", "REC-P2-EXACT"), linkedReceipts)
    }

    @Test
    fun condition2_confirmPendingReviewInstallment_reVerifiesCollectionsAtomically_preservesReceipts() = runBlocking {
        val (db, repo) = createIsolatedRepository("cond2_confirm")
        val (scheduleId, instId) = seedSingleScheduleAndInstallment(
            db = db,
            expectedHalalas = 100_000L,
            approvalState = InstallmentApprovalState.PENDING_REVIEW,
            scheduleKey = "SCH-REV-1",
            installmentKey = "INST-REV-1",
            dueDate = RiyadhDate(2026, 5, 1)
        )
        val inst = db.scheduledInstallmentDao().getByIdOnce(instId)!!
        // Stale schedule total to prove confirmPendingReviewInstallment recalculates parent totalScheduledHalalas atomically
        db.paymentScheduleDao().updateSchedule(
            db.paymentScheduleDao().getByScheduleKey("SCH-REV-1")!!.copy(totalScheduledHalalas = 999_999L)
        )
        // Unrelated unallocated tx that must NEVER be auto-reallocated during confirmation
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "UNALLOC-DO-NOT-TOUCH",
                installmentId = null,
                installmentKey = null,
                tenantId = inst.tenantId,
                receiptNumber = "REC-UNTOUCHED",
                amountHalalas = 50_000L,
                collectedAtMillis = dateMillis(2026, 5, 1),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name
            )
        )
        // Two valid allocated receipts linked to the pending-review installment (total 1000.00 SAR, while stale column shows 0)
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "TX-REV-A",
                installmentId = instId,
                installmentKey = "INST-REV-1",
                tenantId = inst.tenantId,
                receiptNumber = "OLD-VERBATIM-001",
                amountHalalas = 40_000L,
                collectedAtMillis = dateMillis(2026, 5, 1),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = dateMillis(2026, 5, 1)
            )
        )
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "TX-REV-B",
                installmentId = instId,
                installmentKey = "INST-REV-1",
                tenantId = inst.tenantId,
                receiptNumber = "OLD-VERBATIM-002",
                amountHalalas = 60_000L,
                collectedAtMillis = dateMillis(2026, 5, 2),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = dateMillis(2026, 5, 2)
            )
        )

        val result = repo.confirmPendingReviewInstallment(
            installmentId = instId,
            approvedBy = "المدير المالي",
            reviewNote = "تم التحقق من السندين",
            today = RiyadhDate(2026, 6, 1)
        )
        assertTrue(result is PendingReviewConfirmationResult.Confirmed)
        val confirmed = result as PendingReviewConfirmationResult.Confirmed
        assertEquals(2, confirmed.verifiedCollectionsCount)
        assertEquals(100_000L, confirmed.verifiedCollectedHalalas)
        assertEquals(InstallmentApprovalState.CONFIRMED.name, confirmed.updatedInstallment.approvalState)
        assertEquals(InstallmentStatus.PAID.name, confirmed.updatedInstallment.status)
        assertEquals("المدير المالي", confirmed.updatedInstallment.approvedBy)
        assertNotNull(confirmed.updatedInstallment.approvedAtMillis)
        assertEquals(100_000L, confirmed.updatedSchedule?.totalScheduledHalalas)

        // Original receipts verbatim + unallocated collection untouched
        val txsAfter = db.paymentCollectionDao().getAllCollectionsOnce()
        assertEquals("OLD-VERBATIM-001", txsAfter.first { it.transactionKey == "TX-REV-A" }.receiptNumber)
        assertEquals("OLD-VERBATIM-002", txsAfter.first { it.transactionKey == "TX-REV-B" }.receiptNumber)
        val untouched = txsAfter.first { it.transactionKey == "UNALLOC-DO-NOT-TOUCH" }
        assertNull(untouched.installmentId)
        assertEquals(CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name, untouched.allocationStatus)

        // Portfolio metrics + audit log reflect confirmed amounts & unallocated historical funds
        val metrics = repo.computePortfolioMetricsSnapshot(RiyadhDate(2026, 6, 1))
        assertEquals(100_000L, metrics.totalExpectedActiveHalalas)
        assertEquals(100_000L, metrics.allocatedConfirmedCollectedHalalas)
        assertEquals(50_000L, metrics.unallocatedCollectedHalalas)
        assertEquals(150_000L, metrics.totalCollectedHalalas)
        assertEquals(0, metrics.pendingReviewCount)

        val audits = db.contractScheduleAuditDao().getAllAuditLogsOnce()
        assertTrue(audits.any { it.actionType == "CONFIRM_PENDING_REVIEW" && it.scheduleId == scheduleId })

        // Verify Condition 2 also rejects confirming when linked collections exceed expected without overpayment flag
        val badInstId = db.scheduledInstallmentDao().insertInstallment(
            inst.copy(
                id = 0L,
                installmentKey = "INST-REV-OVERPAY",
                periodIndex = 2,
                expectedHalalas = 100_000L,
                collectedHalalas = 0L,
                approvalState = InstallmentApprovalState.PENDING_REVIEW.name,
                status = InstallmentStatus.SCHEDULED.name
            )
        )
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "TX-REV-OVER",
                installmentId = badInstId,
                installmentKey = "INST-REV-OVERPAY",
                tenantId = inst.tenantId,
                receiptNumber = "OVER-VERBATIM-9",
                amountHalalas = 75_000L,
                collectedAtMillis = dateMillis(2026, 5, 3),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = dateMillis(2026, 5, 3)
            )
        )
        // Simulate discrepancy where expected amount was lowered below already-linked collection
        val badInst = db.scheduledInstallmentDao().getByIdOnce(badInstId)!!
        db.scheduledInstallmentDao().updateInstallment(badInst.copy(expectedHalalas = 50_000L))
        val rejectedConfirm = repo.confirmPendingReviewInstallment(
            installmentId = badInstId,
            approvedBy = "مراجع",
            today = RiyadhDate(2026, 6, 1)
        )
        assertTrue(rejectedConfirm is PendingReviewConfirmationResult.Rejected)
        assertEquals("ALLOCATED_COLLECTIONS_EXCEED_EXPECTED", (rejectedConfirm as PendingReviewConfirmationResult.Rejected).code)
        assertEquals(InstallmentApprovalState.PENDING_REVIEW.name, db.scheduledInstallmentDao().getByIdOnce(badInstId)!!.approvalState)
    }

    @Test
    fun backupV8_roundTripPreservesNullableFields_andRestoresAll23TablesSafely() = runBlocking {
        val (sourceDb, _) = createIsolatedRepository("v8_src")
        val (_, instId) = seedSingleScheduleAndInstallment(
            db = sourceDb,
            expectedHalalas = 150_000L,
            scheduleKey = "SCH-V8-1",
            installmentKey = "INST-V8-1"
        )
        val inst = sourceDb.scheduledInstallmentDao().getByIdOnce(instId)!!
        sourceDb.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "TX-V8-ALLOC",
                installmentId = instId,
                installmentKey = inst.installmentKey,
                tenantId = inst.tenantId,
                receiptNumber = "V8-REC-01",
                amountHalalas = 100_000L,
                collectedAtMillis = dateMillis(2026, 6, 1),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = dateMillis(2026, 6, 1)
            )
        )
        sourceDb.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "TX-V8-HIST",
                installmentId = null,
                installmentKey = null,
                tenantId = inst.tenantId,
                receiptNumber = "V8-HIST-99",
                amountHalalas = 25_000L,
                collectedAtMillis = dateMillis(2025, 12, 15),
                allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                allocatedAtMillis = null
            )
        )
        sourceDb.contractScheduleAuditDao().insertAuditLog(
            ContractScheduleAuditLogEntity(
                auditKey = "AUDIT-V8-1",
                tenantId = inst.tenantId,
                scheduleId = inst.scheduleId,
                scheduleKey = inst.scheduleKey,
                actionType = "INITIAL_CREATE",
                reason = "إنشاء عقد اختبار",
                previousValuesSummary = "none",
                newValuesSummary = "created",
                createdAtMillis = 123456789L
            )
        )

        val snapshot = BackupSnapshot(
            exportedAtMillis = 1_780_000_000_000L,
            settings = CompanySettings(officeName = "مكتب الأصالة v8", ownerName = "سعود"),
            properties = sourceDb.propertyDao().getAllPropertiesOnce(),
            units = sourceDb.unitDao().getAllUnitsOnce(),
            tenants = sourceDb.tenantDao().getAllTenantsOnce(),
            customSchedules = sourceDb.customScheduleDao().getAllSchedulesOnce(),
            payments = sourceDb.paymentDao().getAllPaymentsOnce(),
            expenses = sourceDb.expenseDao().getAllExpensesOnce(),
            paymentSchedules = sourceDb.paymentScheduleDao().getAllSchedulesOnce(),
            scheduledInstallments = sourceDb.scheduledInstallmentDao().getAllInstallmentsOnce(),
            paymentCollectionTransactions = sourceDb.paymentCollectionDao().getAllCollectionsOnce(),
            contractScheduleAuditLogs = sourceDb.contractScheduleAuditDao().getAllAuditLogsOnce()
        )
        val json = BackupManager.encodeToJson(snapshot)
        val inspection = BackupManager.inspectJson(json)
        assertEquals(BackupManager.CURRENT_SCHEMA_VERSION, inspection.schemaVersion)
        assertFalse(inspection.isLegacySchema)
        assertEquals(1, inspection.schedulesCount)
        assertEquals(1, inspection.installmentsCount)
        assertEquals(2, inspection.collectionsCount)

        val decoded = BackupManager.decodeFromJson(json)
        assertEquals(BackupManager.CURRENT_SCHEMA_VERSION, decoded.sourceSchemaVersion)
        assertTrue(decoded.hasV8SchedulePayload)
        val histTx = decoded.paymentCollectionTransactions.first { it.transactionKey == "TX-V8-HIST" }
        assertNull(histTx.installmentId)
        assertNull(histTx.installmentKey)
        assertEquals("V8-HIST-99", histTx.receiptNumber)

        val (targetDb, targetRepo) = createIsolatedRepository("v8_dst")
        targetRepo.restoreBackupSnapshot(decoded)

        assertEquals("مكتب الأصالة v8", targetRepo.companySettings.first().officeName)
        assertEquals(1, targetDb.paymentScheduleDao().getAllSchedulesOnce().size)
        assertEquals(1, targetDb.scheduledInstallmentDao().getAllInstallmentsOnce().size)
        val restoredTxs = targetDb.paymentCollectionDao().getAllCollectionsOnce()
        assertEquals(2, restoredTxs.size)
        assertNull(restoredTxs.first { it.transactionKey == "TX-V8-HIST" }.installmentId)
        assertNotNull(restoredTxs.first { it.transactionKey == "TX-V8-ALLOC" }.installmentId)
        assertEquals(1, targetDb.contractScheduleAuditDao().getAllAuditLogsOnce().size)
    }

    @Test
    fun legacyBackupV7_and_V6_areDetected_reconciledSafely_andPreserveLegacyReceipts() = runBlocking {
        // Build authentic v7 JSON payload (without v8 schedule arrays)
        val v7Json = JSONObject().apply {
            put("schemaVersion", 7)
            put("app", "EmeraldEstate")
            put("exportedAtMillis", 1_750_000_000_000L)
            put("settings", JSONObject().apply {
                put("officeName", "مكتب التراث v7")
                put("ownerName", "خالد")
            })
            put("properties", JSONArray().put(JSONObject().apply {
                put("id", 10L)
                put("name", "عمارة الورود")
                put("location", "الدمام")
                put("propertyType", PropertyType.APARTMENT_BUILDING.name)
            }))
            put("units", JSONArray().put(JSONObject().apply {
                put("id", 20L)
                put("propertyId", 10L)
                put("unitNumber", "B2")
                put("floor", "2")
                put("status", UnitStatus.OCCUPIED.name)
                put("rentAmount", 10000.0)
                put("rentBasis", RentBasis.ANNUAL.name)
            }))
            // 4 quarterly periods: 2500.00 each, legacy saved only 1 partial row (1500.00) + 1 lump advance (500.00)
            put("tenants", JSONArray().put(JSONObject().apply {
                put("id", 30L)
                put("fullName", "طارق السبيعي")
                put("primaryPhone", "0559988776")
                put("unitId", 20L)
                put("propertyId", 10L)
                put("leaseStartMillis", dateMillis(2025, 1, 1))
                put("leaseEndMillis", dateMillis(2026, 1, 1))
                put("rentAmount", 2500.0)
                put("paymentCycle", PaymentCycle.QUARTERLY.name)
                put("isActive", true)
            }))
            put("customSchedules", JSONArray())
            put("payments", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", 401L)
                    put("receiptNumber", "LEG-V7-401")
                    put("tenantId", 30L)
                    put("tenantNameSnapshot", "طارق السبيعي")
                    put("propertyId", 10L)
                    put("propertyNameSnapshot", "عمارة الورود")
                    put("unitId", 20L)
                    put("unitNumberSnapshot", "B2")
                    put("category", PaymentCategory.RENT.name)
                    put("amount", 1500.0)
                    put("dueDateMillis", dateMillis(2025, 1, 1))
                    put("paidDateMillis", dateMillis(2025, 1, 2))
                    put("status", PaymentStatus.PAID.name)
                    put("paymentMethod", PaymentMethod.BANK_TRANSFER.name)
                    put("notes", "دفعة أولى قديمة")
                })
                put(JSONObject().apply {
                    put("id", 402L)
                    put("receiptNumber", "ADV-V7-402")
                    put("tenantId", 30L)
                    put("tenantNameSnapshot", "طارق السبيعي")
                    put("propertyId", 10L)
                    put("propertyNameSnapshot", "عمارة الورود")
                    put("unitId", 20L)
                    put("unitNumberSnapshot", "B2")
                    put("category", PaymentCategory.ADVANCE.name)
                    put("amount", 500.0)
                    put("dueDateMillis", dateMillis(2025, 3, 1))
                    put("paidDateMillis", dateMillis(2025, 3, 1))
                    put("status", PaymentStatus.PAID.name)
                    put("paymentMethod", PaymentMethod.CASH.name)
                    put("notes", "دفعة مقدمة قديمة")
                })
            })
            put("expenses", JSONArray())
        }.toString()

        val v7Inspection = BackupManager.inspectJson(v7Json)
        assertEquals(7, v7Inspection.schemaVersion)
        assertTrue(v7Inspection.isLegacySchema)
        assertEquals(1, v7Inspection.propertiesCount)
        assertEquals(1, v7Inspection.tenantsCount)
        assertEquals(2, v7Inspection.paymentsCount)

        val (db, repo) = createIsolatedRepository("legacy_v7")
        repo.restoreBackupSnapshot(BackupManager.decodeFromJson(v7Json))

        assertEquals("مكتب التراث v7", repo.companySettings.first().officeName)
        // Legacy payments are preserved intact verbatim
        val restoredLegacyPayments = db.paymentDao().getAllPaymentsOnce()
        assertEquals(2, restoredLegacyPayments.size)
        assertEquals(setOf("LEG-V7-401", "ADV-V7-402"), restoredLegacyPayments.map { it.receiptNumber }.toSet())

        // V14 schedules & installments reconstructed strictly per approved v7 rules + audit log
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce()
        val installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        val txs = db.paymentCollectionDao().getAllCollectionsOnce()
        val audits = db.contractScheduleAuditDao().getAllAuditLogsOnce()
        assertEquals(1, schedules.size)

        // All 4 quarterly periods (Jan/Apr/Jul/Oct 2025) must be materialized as PENDING_REVIEW RENT installments,
        // with collectedHalalas == 0L and NEVER auto-marked PAID or ALLOCATED.
        val rentInstallments = installments.filter { it.category == PaymentCategory.RENT.name }
        assertEquals(4, rentInstallments.size)
        assertTrue(rentInstallments.all { it.approvalState == InstallmentApprovalState.PENDING_REVIEW.name })
        assertTrue(rentInstallments.all { it.collectedHalalas == 0L })
        assertTrue(rentInstallments.none { it.status == InstallmentStatus.PAID.name })
        assertTrue(rentInstallments.all { it.expectedHalalas == 250_000L })

        // ADVANCE is NEVER turned into an installment or refundable security deposit
        assertTrue(installments.none { it.category == PaymentCategory.ADVANCE.name })
        assertEquals(0.0, db.tenantDao().getAllTenantsOnce().first().securityDeposit, 0.0001)

        // Both historical paid entries (RENT partial 1500 + ADVANCE 500) preserved verbatim as UNALLOCATED_HISTORICAL
        assertEquals(2, txs.size)
        assertEquals(200_000L, txs.sumOf { it.amountHalalas })
        assertTrue(txs.all { it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name })
        assertTrue(txs.all { it.installmentId == null && it.installmentKey == null })
        assertEquals(150_000L, txs.first { it.receiptNumber == "LEG-V7-401" }.amountHalalas)
        assertEquals(50_000L, txs.first { it.receiptNumber == "ADV-V7-402" }.amountHalalas)

        // Financial isolation: unallocated historical receipts & advance are NEVER counted as confirmed rent revenue
        val metrics = repo.computePortfolioMetricsSnapshot(RiyadhDate(2026, 6, 1))
        assertEquals(0L, metrics.allocatedConfirmedCollectedHalalas)
        assertEquals(200_000L, metrics.unallocatedCollectedHalalas)
        assertEquals(1_000_000L, metrics.pendingReviewExpectedHalalas)
        assertEquals(4, metrics.pendingReviewCount)

        assertTrue(audits.any { it.actionType == "RESTORE_LEGACY_V7" })

        // Verify v6 detection & restore compatibility as well
        val v6Json = JSONObject(v7Json).apply {
            put("schemaVersion", 6)
            put("settings", JSONObject().apply { put("officeName", "مكتب قديم v6") })
        }.toString()
        val v6Inspection = BackupManager.inspectJson(v6Json)
        assertEquals(6, v6Inspection.schemaVersion)
        assertTrue(v6Inspection.isLegacySchema)
        repo.restoreBackupSnapshot(BackupManager.decodeFromJson(v6Json))
        assertEquals("مكتب قديم v6", repo.companySettings.first().officeName)
        assertTrue(db.contractScheduleAuditDao().getAllAuditLogsOnce().any { it.actionType == "RESTORE_LEGACY_V6" })
    }

    @Test
    fun reconciler_v7QuarterlyPartialWithAdvance_isDeterministicAndIdempotentOnRepeatedRuns() {
        val prop = PropertyEntity(id = 10L, name = "عمارة الورود", location = "الدمام", propertyType = PropertyType.APARTMENT_BUILDING.name)
        val unit = UnitEntity(id = 20L, propertyId = 10L, unitNumber = "B2", floor = "2", status = UnitStatus.OCCUPIED.name, rentAmount = 10000.0, rentBasis = RentBasis.ANNUAL.name)
        val tenant = TenantEntity(
            id = 30L,
            fullName = "طارق السبيعي",
            primaryPhone = "0559988776",
            unitId = 20L,
            propertyId = 10L,
            leaseStartMillis = dateMillis(2025, 1, 1),
            leaseEndMillis = dateMillis(2026, 1, 1),
            rentAmount = 2500.0,
            paymentCycle = PaymentCycle.QUARTERLY.name,
            isActive = true
        )
        val payments = listOf(
            PaymentEntity(
                id = 401L,
                receiptNumber = "LEG-V7-401",
                tenantId = 30L,
                tenantNameSnapshot = "طارق السبيعي",
                propertyId = 10L,
                propertyNameSnapshot = "عمارة الورود",
                unitId = 20L,
                unitNumberSnapshot = "B2",
                category = PaymentCategory.RENT.name,
                amount = 1500.0,
                dueDateMillis = dateMillis(2025, 1, 1),
                paidDateMillis = dateMillis(2025, 1, 2),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                notes = "دفعة أولى قديمة"
            ),
            PaymentEntity(
                id = 402L,
                receiptNumber = "ADV-V7-402",
                tenantId = 30L,
                tenantNameSnapshot = "طارق السبيعي",
                propertyId = 10L,
                propertyNameSnapshot = "عمارة الورود",
                unitId = 20L,
                unitNumberSnapshot = "B2",
                category = PaymentCategory.ADVANCE.name,
                amount = 500.0,
                dueDateMillis = dateMillis(2025, 3, 1),
                paidDateMillis = dateMillis(2025, 3, 1),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name,
                notes = "دفعة مقدمة قديمة"
            )
        )
        val today = RiyadhDate(2026, 6, 1)

        val plan1 = com.example.domain.payments.LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments,
            customSchedules = emptyList(),
            today = today
        )
        val plan2 = com.example.domain.payments.LegacyScheduleReconciler.buildReconciliationPlan(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments,
            customSchedules = emptyList(),
            today = today
        )

        assertTrue(plan1.canMigrateSafely)
        assertEquals(
            plan1.schedules.map { it.copy(createdAtMillis = 0L) },
            plan2.schedules.map { it.copy(createdAtMillis = 0L) }
        )
        assertEquals(
            plan1.installments.map { it.copy(createdAtMillis = 0L) },
            plan2.installments.map { it.copy(createdAtMillis = 0L) }
        )
        assertEquals(plan1.transactions, plan2.transactions)
        assertEquals(plan1.balanceSummary, plan2.balanceSummary)
        assertEquals(4, plan1.installments.size)
        assertEquals(4, plan1.installments.map { it.installmentKey }.toSet().size)
        assertEquals(2, plan1.transactions.size)
        assertEquals(2, plan1.transactions.map { it.transactionKey }.toSet().size)
        assertTrue(plan1.transactions.all { it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL })
    }

    @Test
    fun restoreFailureMidTransaction_rollsBackDatabaseAndLeavesSettingsUntouched() = runBlocking {
        val (db, repo) = createIsolatedRepository("atomic_rollback")
        seedSingleScheduleAndInstallment(
            db = db,
            expectedHalalas = 100_000L,
            scheduleKey = "LIVE-SCH",
            installmentKey = "LIVE-INST"
        )
        repo.updateCompanyInfo(
            officeName = "المكتب الأصلي قبل الاستعادة",
            ownerName = "مالك حالي",
            companyPhone = "",
            companyEmail = "",
            companyAddress = "",
            countryCode = "SA",
            currencyCode = "SAR",
            currencySymbol = "ر.س",
            crNumber = "",
            vatNumber = "",
            taxRatePercent = 0.0,
            receiptFooterNote = ""
        )

        val incomingLegacySnapshot = BackupSnapshot(
            exportedAtMillis = 1_750_000_000_000L,
            settings = CompanySettings(officeName = "المكتب المنهار", ownerName = "غير مكتمل"),
            properties = listOf(PropertyEntity(id = 99L, name = "عقار جديد", location = "جدة", propertyType = PropertyType.APARTMENT_BUILDING.name)),
            units = emptyList(),
            tenants = listOf(
                TenantEntity(
                    id = 99L,
                    fullName = "مستأجر جديد",
                    primaryPhone = "0501112223",
                    leaseStartMillis = dateMillis(2026, 1, 1),
                    leaseEndMillis = dateMillis(2026, 12, 31),
                    rentAmount = 3000.0,
                    paymentCycle = PaymentCycle.MONTHLY.name
                )
            ),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            sourceSchemaVersion = 7,
            hasV8SchedulePayload = false
        )

        repo.midRestoreFailureHook = {
            throw RuntimeException("Simulated disk/power failure mid-restore")
        }
        try {
            repo.restoreBackupSnapshot(incomingLegacySnapshot)
            fail("Expected simulated mid-restore failure to abort transaction")
        } catch (expected: RuntimeException) {
            assertTrue(expected.message.orEmpty().contains("Simulated"))
        } finally {
            repo.midRestoreFailureHook = null
        }

        // Live Room rows & DataStore settings MUST remain 100% untouched
        val propsAfter = db.propertyDao().getAllPropertiesOnce()
        assertEquals(1, propsAfter.size)
        assertEquals("برج الاختبار", propsAfter.first().name)
        assertNotNull(db.paymentScheduleDao().getByScheduleKey("LIVE-SCH"))
        assertEquals(1, db.scheduledInstallmentDao().getAllInstallmentsOnce().size)
        assertEquals("المكتب الأصلي قبل الاستعادة", repo.companySettings.first().officeName)
    }

    @Test
    fun clearAllData_and_seedDemoPortfolio_respectRestrictForeignKeys() = runBlocking {
        val (db, repo) = createIsolatedRepository("fk_wipe_demo")
        val (_, instId) = seedSingleScheduleAndInstallment(db)
        val recordRes = repo.recordInstallmentCollection(
            installmentId = instId,
            amountHalalas = 50_000L,
            receiptNumber = "REC-FK-BLOCKER",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            collectedAtMillis = dateMillis(2026, 6, 1)
        )
        assertTrue(recordRes is InstallmentCollectionOperationResult.Success)

        // clearAllData must delete audit/collections/installments/schedules FIRST so RESTRICT FK never throws
        repo.clearAllData()
        assertEquals(0, db.paymentCollectionDao().getAllCollectionsOnce().size)
        assertEquals(0, db.scheduledInstallmentDao().getAllInstallmentsOnce().size)
        assertEquals(0, db.paymentScheduleDao().getAllSchedulesOnce().size)
        assertEquals(0, db.propertyDao().getAllPropertiesOnce().size)

        // Re-seed demo portfolio including RESTRICT collections, then wipe cleanly again
        repo.seedDemoPortfolio()
        assertTrue(db.paymentScheduleDao().getAllSchedulesOnce().isNotEmpty())
        assertTrue(db.scheduledInstallmentDao().getAllInstallmentsOnce().isNotEmpty())
        assertTrue(db.paymentCollectionDao().getAllCollectionsOnce().isNotEmpty())

        repo.seedDemoPortfolio()
        assertTrue(db.paymentScheduleDao().getAllSchedulesOnce().isNotEmpty())
    }

    @Test
    fun backupScreen_displaysLegacyConfirmationDialog_andInvokesConfirmAndCancelCallbacks() {
        var confirmedCount = 0
        var cancelledCount = 0
        val inspection = BackupRestoreInspection(
            schemaVersion = 7,
            isLegacySchema = true,
            propertiesCount = 3,
            tenantsCount = 5,
            paymentsCount = 12,
            schedulesCount = 0,
            installmentsCount = 0,
            collectionsCount = 0
        )

        composeRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar") {
                    BackupScreen(
                        uiState = MainUiState(settings = CompanySettings(languageCode = "ar")),
                        onExportBackupToUri = {},
                        onShareBackupToGoogleDrive = {},
                        onRestoreBackupFromUri = {},
                        pendingLegacyRestore = inspection,
                        onConfirmLegacyRestore = { confirmedCount++ },
                        onCancelLegacyRestore = { cancelledCount++ }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("legacy_backup_restore_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("cancel_legacy_backup_restore_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, cancelledCount)
        assertEquals(0, confirmedCount)

        composeRule.onNodeWithTag("confirm_legacy_backup_restore_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, confirmedCount)
    }

    @Test
    fun mainViewModel_exposesV14FlowsAndMetrics_validatesHalalas_guardsDoubleClicks_andExecutesActions() {
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        val db = AppDatabase.getInstance(context)
        openDbs.add(db)

        val (confirmedInstId, reviewInstId, unallocTxId) = runBlocking {
            val (_, cInstId) = seedSingleScheduleAndInstallment(
                db = db,
                expectedHalalas = 100_000L,
                approvalState = InstallmentApprovalState.CONFIRMED,
                scheduleKey = "VM-SCH-1",
                installmentKey = "VM-INST-CONFIRMED",
                dueDate = RiyadhDate(2026, 6, 1)
            )
            val confirmedInst = db.scheduledInstallmentDao().getByIdOnce(cInstId)!!
            val rInstId = db.scheduledInstallmentDao().insertInstallment(
                confirmedInst.copy(
                    id = 0L,
                    installmentKey = "VM-INST-REVIEW",
                    periodIndex = 2,
                    expectedHalalas = 100_000L,
                    collectedHalalas = 0L,
                    approvalState = InstallmentApprovalState.PENDING_REVIEW.name,
                    status = InstallmentStatus.OVERDUE.name,
                    dueDateIso = "2026-05-01",
                    dueDateMillis = dateMillis(2026, 5, 1)
                )
            )
            val reviewLinkedTxId = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "VM-TX-PRELINKED",
                    installmentId = rInstId,
                    installmentKey = "VM-INST-REVIEW",
                    tenantId = confirmedInst.tenantId,
                    receiptNumber = "REC-PRE-01",
                    amountHalalas = 50_000L,
                    collectedAtMillis = dateMillis(2026, 5, 2),
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    allocatedAtMillis = dateMillis(2026, 5, 2)
                )
            )
            assertTrue(reviewLinkedTxId > 0L)
            val uTxId = db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "VM-TX-UNALLOC",
                    installmentId = null,
                    installmentKey = null,
                    tenantId = confirmedInst.tenantId,
                    receiptNumber = "REC-UNALLOC-01",
                    amountHalalas = 40_000L,
                    collectedAtMillis = dateMillis(2026, 5, 15),
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name,
                    allocatedAtMillis = null
                )
            )
            Triple(cInstId, rInstId, uTxId)
        }

        val vm = createTestViewModel()
        var capturedState: MainUiState? = null
        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            capturedState = state
        }
        composeRule.waitUntil(10_000L) {
            val s = capturedState
            s != null &&
                s.isReady &&
                s.scheduledInstallments.size == 2 &&
                s.paymentCollectionTransactions.size == 2
        }
        val initialState = capturedState!!
        assertEquals(1, initialState.paymentSchedules.size)
        assertEquals(2, initialState.scheduledInstallments.size)
        assertEquals(2, initialState.paymentCollectionTransactions.size)
        assertEquals(100_000L, initialState.portfolioCollectionMetrics.totalExpectedActiveHalalas)
        assertEquals(40_000L, initialState.portfolioCollectionMetrics.unallocatedCollectedHalalas)
        assertEquals(1, initialState.portfolioCollectionMetrics.pendingReviewCount)

        // 1. Input validation: non-positive halalas & blank receipt must transition to Error cleanly
        vm.recordInstallmentCollection(
            installmentId = confirmedInstId,
            amountHalalas = 0L,
            receiptNumber = "REC-ZERO",
            paymentMethod = PaymentMethod.CASH,
            today = RiyadhDate(2026, 6, 1)
        )
        assertTrue(vm.installmentOperationState.value is InstallmentOperationState.Error)
        assertEquals("NON_POSITIVE_AMOUNT", (vm.installmentOperationState.value as InstallmentOperationState.Error).code)

        vm.recordInstallmentCollectionFromMajorText(
            installmentId = confirmedInstId,
            amountText = "-50",
            receiptNumber = "REC-NEG",
            paymentMethod = PaymentMethod.CASH,
            today = RiyadhDate(2026, 6, 1)
        )
        assertTrue(vm.installmentOperationState.value is InstallmentOperationState.Error)
        assertEquals("NON_POSITIVE_AMOUNT", (vm.installmentOperationState.value as InstallmentOperationState.Error).code)

        vm.recordInstallmentCollection(
            installmentId = confirmedInstId,
            amountHalalas = 60_000L,
            receiptNumber = "   ",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            today = RiyadhDate(2026, 6, 1)
        )
        assertTrue(vm.installmentOperationState.value is InstallmentOperationState.Error)
        assertEquals("INVALID_RECEIPT_NUMBER", (vm.installmentOperationState.value as InstallmentOperationState.Error).code)

        // 2. Double-click guard + atomic recording of 600.00 SAR partial collection
        vm.clearInstallmentOperationState()
        vm.recordInstallmentCollection(
            installmentId = confirmedInstId,
            amountHalalas = 60_000L,
            receiptNumber = "VM-REC-600",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            collectedAtMillis = dateMillis(2026, 6, 1),
            today = RiyadhDate(2026, 6, 1)
        )
        // Immediate back-to-back second click with identical payload before async finishes must be dropped by lock
        vm.recordInstallmentCollection(
            installmentId = confirmedInstId,
            amountHalalas = 60_000L,
            receiptNumber = "VM-REC-600-DUPCLICK",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            collectedAtMillis = dateMillis(2026, 6, 1),
            today = RiyadhDate(2026, 6, 1)
        )
        try {
            composeRule.waitUntil(10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                val op = vm.installmentOperationState.value
                if (op is InstallmentOperationState.Error) {
                    fail("Unexpected recordInstallmentCollection Error: ${op.code} - ${op.message}")
                }
                val s = capturedState
                op is InstallmentOperationState.Success &&
                    s?.scheduledInstallments?.firstOrNull { it.id == confirmedInstId }?.collectedHalalas == 60_000L
            }
        } catch (t: Throwable) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val s = capturedState
            val inst = s?.scheduledInstallments?.firstOrNull { it.id == confirmedInstId }
            throw AssertionError(
                "Timed out waiting for 60_000L collection. op=${vm.installmentOperationState.value}, " +
                    "stateReady=${s?.isReady}, instCollected=${inst?.collectedHalalas}, txCount=${s?.paymentCollectionTransactions?.size}",
                t
            )
        }
        assertEquals(3, capturedState.paymentCollectionTransactions.size)

        // 3. Allocate the remaining 400.00 SAR unallocated historical receipt cleanly
        vm.allocateUnallocatedCollectionToInstallment(
            transactionId = unallocTxId,
            targetInstallmentId = confirmedInstId,
            today = RiyadhDate(2026, 6, 1)
        )
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val op = vm.installmentOperationState.value
            if (op is InstallmentOperationState.Error) {
                fail("Unexpected allocateUnallocatedCollection Error: ${op.code} - ${op.message}")
            }
            val inst = capturedState.scheduledInstallments.firstOrNull { it.id == confirmedInstId }
            op is InstallmentOperationState.Success &&
                inst?.status == InstallmentStatus.PAID.name &&
                inst.collectedHalalas == 100_000L
        }

        // 4. Confirm the PENDING_REVIEW installment -> re-verifies 500.00 SAR linked collection & updates metrics atomically
        vm.confirmPendingReviewInstallment(
            installmentId = reviewInstId,
            approvedBy = "المدقق المالي",
            reviewNote = "مطابق",
            today = RiyadhDate(2026, 6, 1)
        )
        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val op = vm.installmentOperationState.value
            if (op is InstallmentOperationState.Error) {
                fail("Unexpected confirmPendingReview Error: ${op.code} - ${op.message}")
            }
            val s = capturedState
            val rev = s?.scheduledInstallments?.firstOrNull { it.id == reviewInstId }
            op is InstallmentOperationState.Success &&
                rev?.approvalState == InstallmentApprovalState.CONFIRMED.name &&
                s.portfolioCollectionMetrics.pendingReviewCount == 0
        }

        val snapshotMetrics = runBlocking { vm.computePortfolioMetricsSnapshot(RiyadhDate(2026, 6, 1)) }
        assertEquals(200_000L, snapshotMetrics.totalExpectedActiveHalalas)
        assertEquals(150_000L, snapshotMetrics.allocatedConfirmedCollectedHalalas)
        assertEquals(0L, snapshotMetrics.unallocatedCollectedHalalas)
        assertEquals(50_000L, snapshotMetrics.totalRemainingActiveHalalas)
        assertEquals(0, snapshotMetrics.pendingReviewCount)
        assertEquals(snapshotMetrics, capturedState.portfolioCollectionMetrics)
    }

    private fun awaitMainCondition(timeoutMillis: Long = 10_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun backupV8_full23Tables_verbatimEmptyAndDuplicateReceipts_andViewModelLegacyRestoreGate() {
        val (srcDb, _) = createIsolatedRepository("v8_full23_src")
        runBlocking {

        // Seed all 22 persisted backup tables + 1 ephemeral table (notification_logs) = all 23 Room entities
        val propId = srcDb.propertyDao().insertProperty(
            PropertyEntity(id = 1L, name = "مجمع الندى", location = "الرياض", propertyType = PropertyType.APARTMENT_BUILDING.name)
        )
        val unitId = srcDb.unitDao().insertUnit(
            UnitEntity(id = 2L, propertyId = propId, unitNumber = "A1", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2000.0, rentBasis = RentBasis.MONTHLY.name)
        )
        val tenantId = srcDb.tenantDao().insertTenant(
            TenantEntity(
                id = 3L,
                fullName = "سليمان العلي",
                primaryPhone = "0551122334",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                rentAmount = 2000.0,
                paymentCycle = PaymentCycle.MONTHLY.name
            )
        )
        srcDb.customScheduleDao().insertAll(
            listOf(CustomScheduleItemEntity(id = 4L, tenantId = tenantId, dueDateMillis = dateMillis(2026, 2, 1), amount = 500.0, label = "بند إضافي"))
        )
        srcDb.paymentDao().insertPayments(
            listOf(
                PaymentEntity(
                    id = 5L,
                    receiptNumber = "", // Verbatim empty historical receipt
                    tenantId = tenantId,
                    tenantNameSnapshot = "سليمان العلي",
                    propertyId = propId,
                    unitId = unitId,
                    category = PaymentCategory.RENT.name,
                    amount = 2000.0,
                    dueDateMillis = dateMillis(2026, 1, 1),
                    paidDateMillis = dateMillis(2026, 1, 1),
                    status = PaymentStatus.PAID.name
                ),
                PaymentEntity(
                    id = 6L,
                    receiptNumber = "DUP-REC-99",
                    tenantId = tenantId,
                    tenantNameSnapshot = "سليمان العلي",
                    propertyId = propId,
                    unitId = unitId,
                    category = PaymentCategory.RENT.name,
                    amount = 1000.0,
                    dueDateMillis = dateMillis(2026, 2, 1),
                    paidDateMillis = dateMillis(2026, 2, 1),
                    status = PaymentStatus.PAID.name
                ),
                PaymentEntity(
                    id = 7L,
                    receiptNumber = "DUP-REC-99", // Deliberate duplicate historical receipt
                    tenantId = tenantId,
                    tenantNameSnapshot = "سليمان العلي",
                    propertyId = propId,
                    unitId = unitId,
                    category = PaymentCategory.RENT.name,
                    amount = 1000.0,
                    dueDateMillis = dateMillis(2026, 3, 1),
                    paidDateMillis = dateMillis(2026, 3, 1),
                    status = PaymentStatus.PAID.name
                )
            )
        )
        srcDb.expenseDao().insertExpense(
            ExpenseEntity(id = 8L, title = "صيانة بوابة", category = "MAINTENANCE", propertyId = propId, amount = 350.0, dateMillis = dateMillis(2026, 1, 10))
        )
        srcDb.marketingOfferDao().insertOffer(
            MarketingOfferEntity(id = 9L, title = "عرض وحدة", propertyId = propId, unitId = unitId, rentAmount = 2000.0, offerMessage = "تفاصيل")
        )
        srcDb.marketingLeadDao().insertLead(
            MarketingLeadEntity(id = 10L, fullName = "مهتم 1", primaryPhone = "0509988776", propertyId = propId, unitId = unitId)
        )
        srcDb.taskEventDao().insertTask(
            TaskEventEntity(id = 11L, title = "مهمة متابعة", dueDateMillis = dateMillis(2026, 4, 1))
        )
        srcDb.communicationTemplateDao().insertTemplate(
            CommunicationTemplateEntity(id = 12L, title = "قالب ترحيب", category = "GREETING", body = "مرحباً")
        )
        srcDb.userAccountDao().insertUser(
            UserAccountEntity(id = 13L, fullName = "خالد المشرف", phone = "0550000013", isCurrent = true)
        )
        val lgId = srcDb.leaseGroupDao().insertLeaseGroup(
            LeaseGroupEntity(id = 14L, propertyId = propId, title = "مجموعة 1", rentAmount = 2000.0)
        )
        srcDb.leaseGroupDao().insertCrossRef(
            LeaseGroupUnitCrossRef(id = 15L, leaseGroupId = lgId, unitId = unitId)
        )
        srcDb.personUnitRoleDao().insertRole(
            PersonUnitRoleEntity(id = 16L, tenantId = tenantId, unitId = unitId, leaseGroupId = lgId, role = "RESIDENT")
        )
        srcDb.importedAttachmentDao().insertAttachment(
            ImportedAttachmentEntity(id = 17L, propertyId = propId, unitId = unitId, tenantId = tenantId, leaseGroupId = lgId, fileName = "contract.pdf", localPath = "/tmp/contract.pdf")
        )
        val batchId = srcDb.importBatchDao().insertBatch(
            ImportBatchEntity(id = 18L, status = "COMPLETED", totalItems = 1, processedItems = 1)
        )
        srcDb.importBatchDao().upsertItemLog(
            ImportItemLogEntity(id = 19L, batchId = batchId, sourceKey = "ITEM-1", contentHash = "H1", entityType = "TENANT", targetEntityId = tenantId, status = "OK", message = "ok")
        )
        srcDb.formDraftDao().insertDraft(
            FormDraftEntity(id = 20L, draftUuid = "DRAFT-V8-20", formType = "EXPENSE", status = "DRAFT", displayTitle = "مسودة مصروف")
        )
        val schId = srcDb.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                id = 21L,
                scheduleKey = "V8-FULL-SCH",
                tenantId = tenantId,
                leaseGroupId = lgId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                baseAmountHalalas = 200_000L,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 400_000L,
                sourceOrigin = "NEW_SCHEDULE"
            )
        )
        val inst1Id = srcDb.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                id = 22L,
                installmentKey = "V8-FULL-INST-1",
                scheduleId = schId,
                scheduleKey = "V8-FULL-SCH",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "سليمان العلي",
                periodIndex = 1,
                category = PaymentCategory.RENT.name,
                title = "قسط 1",
                dueDateIso = "2026-01-01",
                dueDateMillis = dateMillis(2026, 1, 1),
                periodStartMillis = dateMillis(2026, 1, 1),
                periodEndMillis = dateMillis(2026, 1, 31),
                expectedHalalas = 200_000L,
                collectedHalalas = 200_000L,
                status = InstallmentStatus.PAID.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.LEGACY_PAYMENT.name
            )
        )
        val inst2Id = srcDb.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                id = 23L,
                installmentKey = "V8-FULL-INST-2",
                scheduleId = schId,
                scheduleKey = "V8-FULL-SCH",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "سليمان العلي",
                periodIndex = 2,
                category = PaymentCategory.RENT.name,
                title = "قسط 2",
                dueDateIso = "2026-02-01",
                dueDateMillis = dateMillis(2026, 2, 1),
                periodStartMillis = dateMillis(2026, 2, 1),
                periodEndMillis = dateMillis(2026, 2, 28),
                expectedHalalas = 200_000L,
                collectedHalalas = 200_000L,
                status = InstallmentStatus.PAID.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.LEGACY_PAYMENT.name
            )
        )
        srcDb.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                id = 24L,
                transactionKey = "V8-TX-EMPTY-REC",
                installmentId = inst1Id,
                installmentKey = "V8-FULL-INST-1",
                tenantId = tenantId,
                receiptNumber = "", // Verbatim blank receipt preserved
                internalReferenceCode = "INT-LEGACY-5",
                amountHalalas = 200_000L,
                collectedAtMillis = dateMillis(2026, 1, 1),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = dateMillis(2026, 1, 1)
            )
        )
        srcDb.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                id = 25L,
                transactionKey = "V8-TX-DUP-A",
                installmentId = inst2Id,
                installmentKey = "V8-FULL-INST-2",
                tenantId = tenantId,
                receiptNumber = "DUP-REC-99",
                amountHalalas = 100_000L,
                collectedAtMillis = dateMillis(2026, 2, 1),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = dateMillis(2026, 2, 1)
            )
        )
        srcDb.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                id = 26L,
                transactionKey = "V8-TX-DUP-B",
                installmentId = inst2Id,
                installmentKey = "V8-FULL-INST-2",
                tenantId = tenantId,
                receiptNumber = "DUP-REC-99", // Duplicate receipt preserved verbatim without collision
                amountHalalas = 100_000L,
                collectedAtMillis = dateMillis(2026, 3, 1),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = dateMillis(2026, 3, 1)
            )
        )
        srcDb.contractScheduleAuditDao().insertAuditLog(
            ContractScheduleAuditLogEntity(
                id = 27L,
                auditKey = "V8-AUDIT-FULL",
                tenantId = tenantId,
                scheduleId = schId,
                scheduleKey = "V8-FULL-SCH",
                actionType = "FULL_V8_SEED",
                reason = "اختبار 23 جدولاً",
                previousValuesSummary = "baseline=empty",
                newValuesSummary = "seeded=full23"
            )
        )
        srcDb.notificationLogDao().insertIgnore(
            NotificationLogEntity(
                dedupKey = "EPHEMERAL-1",
                notificationId = 9001,
                category = "RENT_PAYMENT",
                title = "تذكير مؤقت",
                body = "سيتم مسحه عند الاستعادة",
                targetRoute = "payments",
                triggerAtMillis = dateMillis(2026, 1, 1),
                deliveredAtMillis = dateMillis(2026, 1, 1)
            )
        )

        }
        val (dstDb, dstRepo) = createIsolatedRepository("v8_full23_dst")
        runBlocking {
            val fullSnapshot = BackupSnapshot(
                exportedAtMillis = 1_790_000_000_000L,
                settings = CompanySettings(officeName = "شركة الاستعادة الشاملة", ownerName = "خالد المشرف"),
                properties = srcDb.propertyDao().getAllPropertiesOnce(),
                units = srcDb.unitDao().getAllUnitsOnce(),
                tenants = srcDb.tenantDao().getAllTenantsOnce(),
                customSchedules = srcDb.customScheduleDao().getAllSchedulesOnce(),
                payments = srcDb.paymentDao().getAllPaymentsOnce(),
                expenses = srcDb.expenseDao().getAllExpensesOnce(),
                marketingOffers = srcDb.marketingOfferDao().getAllOffers().first(),
                marketingLeads = srcDb.marketingLeadDao().getAllLeadsOnce(),
                tasks = srcDb.taskEventDao().getAllTasksOnce(),
                communicationTemplates = srcDb.communicationTemplateDao().getAllTemplates().first(),
                userAccounts = srcDb.userAccountDao().getAllUsers().first(),
                leaseGroups = srcDb.leaseGroupDao().getAllLeaseGroupsOnce(),
                leaseGroupUnits = srcDb.leaseGroupDao().getAllCrossRefsOnce(),
                personUnitRoles = srcDb.personUnitRoleDao().getAllRolesOnce(),
                importedAttachments = srcDb.importedAttachmentDao().getAllAttachmentsOnce(),
                importBatches = srcDb.importBatchDao().getAllBatchesOnce(),
                importItemLogs = srcDb.importBatchDao().getAllItemLogsOnce(),
                formDrafts = srcDb.formDraftDao().getAllDraftsOnce(),
                paymentSchedules = srcDb.paymentScheduleDao().getAllSchedulesOnce(),
                scheduledInstallments = srcDb.scheduledInstallmentDao().getAllInstallmentsOnce(),
                paymentCollectionTransactions = srcDb.paymentCollectionDao().getAllCollectionsOnce(),
                contractScheduleAuditLogs = srcDb.contractScheduleAuditDao().getAllAuditLogsOnce(),
                sourceSchemaVersion = BackupManager.CURRENT_SCHEMA_VERSION,
                hasV8SchedulePayload = true
            )

            val encodedJson = BackupManager.encodeToJson(fullSnapshot)
            val decodedSnapshot = BackupManager.decodeFromJson(encodedJson)
            dstDb.notificationLogDao().insertIgnore(
                NotificationLogEntity(
                    dedupKey = "PRE-EXISTING-NOTIF",
                    notificationId = 9002,
                    category = "RENT_PAYMENT",
                    title = "قديم",
                    body = "يجب تنظيفه",
                    targetRoute = "payments",
                    triggerAtMillis = 100L,
                    deliveredAtMillis = 100L
                )
            )
            dstRepo.restoreBackupSnapshot(decodedSnapshot)

            // Verify PRAGMA foreign_key_check is completely clean
            dstDb.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { c ->
                assertFalse("Expected zero foreign key violations across 23 tables", c.moveToFirst())
            }

            // Verify all 22 persisted backup tables + cleared 23rd ephemeral notification_logs table
            assertEquals(1, dstDb.propertyDao().getAllPropertiesOnce().size)
            assertEquals(1, dstDb.unitDao().getAllUnitsOnce().size)
            assertEquals(1, dstDb.tenantDao().getAllTenantsOnce().size)
            assertEquals(1, dstDb.customScheduleDao().getAllSchedulesOnce().size)
            assertEquals(3, dstDb.paymentDao().getAllPaymentsOnce().size)
            assertEquals(1, dstDb.expenseDao().getAllExpensesOnce().size)
            assertEquals(1, dstDb.marketingOfferDao().getAllOffers().first().size)
            assertEquals(1, dstDb.marketingLeadDao().getAllLeadsOnce().size)
            assertEquals(1, dstDb.taskEventDao().getAllTasksOnce().size)
            assertEquals(1, dstDb.communicationTemplateDao().getAllTemplates().first().size)
            assertEquals(1, dstDb.userAccountDao().getAllUsers().first().size)
            assertEquals(0, dstDb.notificationLogDao().getAllLogsOnce().size)
            assertEquals(1, dstDb.leaseGroupDao().getAllLeaseGroupsOnce().size)
            assertEquals(1, dstDb.leaseGroupDao().getAllCrossRefsOnce().size)
            assertEquals(1, dstDb.personUnitRoleDao().getAllRolesOnce().size)
            assertEquals(1, dstDb.importedAttachmentDao().getAllAttachmentsOnce().size)
            assertEquals(1, dstDb.importBatchDao().getAllBatchesOnce().size)
            assertEquals(1, dstDb.importBatchDao().getAllItemLogsOnce().size)
            assertEquals(1, dstDb.formDraftDao().getAllDraftsOnce().size)
            assertEquals(1, dstDb.paymentScheduleDao().getAllSchedulesOnce().size)
            assertEquals(2, dstDb.scheduledInstallmentDao().getAllInstallmentsOnce().size)
            val restoredTxs = dstDb.paymentCollectionDao().getAllCollectionsOnce()
            assertEquals(3, restoredTxs.size)
            assertEquals(1, dstDb.contractScheduleAuditDao().getAllAuditLogsOnce().size)

            // Exact halala sum & verbatim empty/duplicate receipts preserved
            assertEquals(400_000L, restoredTxs.sumOf { it.amountHalalas })
            assertEquals("", restoredTxs.first { it.transactionKey == "V8-TX-EMPTY-REC" }.receiptNumber)
            assertEquals(2, restoredTxs.count { it.receiptNumber == "DUP-REC-99" })
            assertEquals("شركة الاستعادة الشاملة", dstRepo.companySettings.first().officeName)
        }

        // Verify MainViewModel pre-restore inspection gate for legacy backup URI (does NOT overwrite live DB before confirmation)
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        val liveDb = AppDatabase.getInstance(context)
        openDbs.add(liveDb)
        runBlocking {
            seedSingleScheduleAndInstallment(liveDb, scheduleKey = "LIVE-BEFORE-GATE", installmentKey = "LIVE-INST-GATE")
        }
        val vm = createTestViewModel()

        val v7File = File(context.cacheDir, "legacy_v7_gate_test.json")
        v7File.writeText(
            JSONObject().apply {
                put("schemaVersion", 7)
                put("exportedAtMillis", 1_740_000_000_000L)
                put("settings", JSONObject().apply { put("officeName", "اسم قديم v7") })
                put("properties", JSONArray().put(JSONObject().apply {
                    put("id", 77L)
                    put("name", "عقار نسخة v7")
                    put("location", "مكة")
                }))
                put("units", JSONArray())
                put("tenants", JSONArray())
                put("customSchedules", JSONArray())
                put("payments", JSONArray())
                put("expenses", JSONArray())
            }.toString(),
            Charsets.UTF_8
        )
        try {
            vm.restoreBackupFromUri(Uri.fromFile(v7File))
            awaitMainCondition(10_000L) { vm.pendingLegacyBackupRestore.value != null }
            val pending = vm.pendingLegacyBackupRestore.value
            assertNotNull(pending)
            assertEquals(7, pending!!.schemaVersion)
            assertTrue(pending.isLegacySchema)
            // Live DB MUST NOT be modified before confirmPendingLegacyRestore()
            runBlocking {
                assertNotNull(liveDb.paymentScheduleDao().getByScheduleKey("LIVE-BEFORE-GATE"))
            }

            // Cancel leaves live DB untouched
            vm.cancelPendingLegacyRestore()
            assertNull(vm.pendingLegacyBackupRestore.value)
            runBlocking {
                assertNotNull(liveDb.paymentScheduleDao().getByScheduleKey("LIVE-BEFORE-GATE"))
            }

            // Re-open gate and Confirm -> reconciles & restores v7 safely into live DB + DataStore settings
            vm.restoreBackupFromUri(Uri.fromFile(v7File))
            awaitMainCondition(10_000L) { vm.pendingLegacyBackupRestore.value != null }
            assertNotNull(vm.pendingLegacyBackupRestore.value)
            val beforeConfirmBackupTs = runBlocking(Dispatchers.IO) { settingsStore.settingsFlow.first().lastBackupMillis }
            Thread.sleep(5L)
            vm.confirmPendingLegacyRestore()
            assertNull(vm.pendingLegacyBackupRestore.value)
            awaitMainCondition(10_000L) {
                val hasRestoredProp = runBlocking(Dispatchers.IO) {
                    liveDb.propertyDao().getAllPropertiesOnce().any { it.name == "عقار نسخة v7" }
                }
                val currentSettings = runBlocking(Dispatchers.IO) {
                    settingsStore.settingsFlow.first()
                }
                hasRestoredProp &&
                    currentSettings.officeName == "اسم قديم v7" &&
                    currentSettings.lastBackupMillis > beforeConfirmBackupTs
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(Dispatchers.IO) {
                assertTrue(liveDb.propertyDao().getAllPropertiesOnce().any { it.name == "عقار نسخة v7" })
                assertNull(liveDb.paymentScheduleDao().getByScheduleKey("LIVE-BEFORE-GATE"))
                assertEquals("اسم قديم v7", settingsStore.settingsFlow.first().officeName)
            }
        } finally {
            v7File.delete()
        }
    }

    @Test
    fun `phase16 - zip backup archive packages and restores images pdfs docs logo font company multi-unit tenant and rejects tampered files`() {
        val srcFilesRoot = File(context.filesDir, "zip_src_${System.nanoTime()}").apply { mkdirs() }
        val backupZip = File(context.cacheDir, "aqar_full_${System.nanoTime()}.zip")
        val targetFilesDir = File(context.filesDir, "zip_dst_${System.nanoTime()}").apply { mkdirs() }
        try {
            val propImg = File(srcFilesRoot, "prop_tower.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6)) }
            val logoFile = File(srcFilesRoot, "company_logo.png").apply { writeBytes(byteArrayOf(7, 8, 9, 10)) }
            val fontFile = File(srcFilesRoot, "custom_brand.ttf").apply { writeBytes(byteArrayOf(11, 12, 13, 14)) }
            val tenantId1 = File(srcFilesRoot, "id_front.jpg").apply { writeBytes("ID_FRONT_BYTES".toByteArray()) }
            val tenantId2 = File(srcFilesRoot, "id_back.jpg").apply { writeBytes("ID_BACK_BYTES".toByteArray()) }
            val contractPdf = File(srcFilesRoot, "lease_contract.pdf").apply { writeBytes("%PDF-1.4-CONTRACT".toByteArray()) }
            val crPdf = File(srcFilesRoot, "commercial_reg.pdf").apply { writeBytes("%PDF-1.4-CR".toByteArray()) }
            val extraDoc = File(srcFilesRoot, "appendix.pdf").apply { writeBytes("%PDF-1.4-EXTRA".toByteArray()) }
            val offerPhoto = File(srcFilesRoot, "offer_1.jpg").apply { writeBytes("OFFER_PHOTO".toByteArray()) }
            val offerVideo = File(srcFilesRoot, "offer_tour.mp4").apply { writeBytes("OFFER_VIDEO".toByteArray()) }
            val leadIdDoc = File(srcFilesRoot, "lead_id.png").apply { writeBytes("LEAD_ID".toByteArray()) }
            val importedAttFile = File(srcFilesRoot, "imported_doc.pdf").apply { writeBytes("IMPORTED_ATT".toByteArray()) }
            val draftAttFile = File(srcFilesRoot, "draft_photo.png").apply { writeBytes("DRAFT_PHOTO".toByteArray()) }

            val now = dateMillis(2026, 4, 1)
            val draftAttachmentsPayload = JSONObject().apply {
                put(
                    "receipt_photo",
                    JSONArray().put(
                        JSONObject().apply {
                            put("uriOrPath", draftAttFile.absolutePath)
                            put("displayName", "draft_photo.png")
                            put("mimeType", "image/png")
                        }
                    )
                )
            }.toString()
            val snapshot = BackupSnapshot(
                exportedAtMillis = now,
                settings = CompanySettings(
                    officeName = "مكتب الرؤية العقارية",
                    logoPath = logoFile.absolutePath,
                    appFontKey = "CUSTOM",
                    customFontPath = fontFile.absolutePath,
                    customFontName = "custom_brand.ttf"
                ),
                properties = listOf(
                    PropertyEntity(
                        id = 1L,
                        name = "برج الأعمال",
                        location = "الرياض - العليا",
                        city = "الرياض",
                        district = "العليا",
                        imagePath = propImg.absolutePath
                    )
                ),
                units = listOf(
                    UnitEntity(id = 10L, propertyId = 1L, unitNumber = "201", status = UnitStatus.OCCUPIED.name, rentAmount = 4000.0, rentBasis = RentBasis.MONTHLY.name),
                    UnitEntity(id = 11L, propertyId = 1L, unitNumber = "202", status = UnitStatus.OCCUPIED.name, rentAmount = 4000.0, rentBasis = RentBasis.MONTHLY.name)
                ),
                tenants = listOf(
                    TenantEntity(
                        id = 50L,
                        fullName = "شركة المدار المتقدم",
                        primaryPhone = "0501112233",
                        secondaryPhone = "0551112233",
                        additionalPhonesJoined = "0551112233||0549998877",
                        nationalIdNumber = "7009876543",
                        tenantType = TenantType.COMPANY.name,
                        unitId = 10L,
                        propertyId = 1L,
                        linkedUnitIdsJoined = "10,11",
                        leaseStartMillis = now,
                        leaseEndMillis = now + 31_536_000_000L,
                        rentAmount = 8000.0,
                        paymentCycle = PaymentCycle.MONTHLY.name,
                        idDocumentPath = tenantId1.absolutePath,
                        idDocumentPathsJoined = "${tenantId1.absolutePath};;${tenantId2.absolutePath}",
                        contractDocumentPath = contractPdf.absolutePath,
                        contractDocumentMime = "application/pdf",
                        contractDocumentPathsJoined = "${contractPdf.absolutePath}|application/pdf",
                        commercialRegistrationPathsJoined = "${crPdf.absolutePath}|application/pdf",
                        extraDocumentsJoined = "${extraDoc.absolutePath}|application/pdf"
                    )
                ),
                customSchedules = emptyList(),
                payments = emptyList(),
                expenses = emptyList(),
                marketingOffers = listOf(
                    MarketingOfferEntity(
                        id = 30L,
                        title = "مكاتب برج الأعمال",
                        propertyId = 1L,
                        rentAmount = 8000.0,
                        offerMessage = "مكاتب للإيجار",
                        photoPathsJoined = offerPhoto.absolutePath,
                        videoPath = offerVideo.absolutePath,
                        orderedMediaPathsJoined = "${offerPhoto.absolutePath}|${offerVideo.absolutePath}"
                    )
                ),
                marketingLeads = listOf(
                    MarketingLeadEntity(
                        id = 40L,
                        fullName = "شركة مهتمة",
                        primaryPhone = "0531112233",
                        idDocumentPath = leadIdDoc.absolutePath
                    )
                ),
                personUnitRoles = listOf(
                    PersonUnitRoleEntity(
                        id = 60L,
                        tenantId = 50L,
                        unitId = 10L,
                        role = UnitPersonRole.PAYMENT_MANAGER.name,
                        personName = "وليد المالي",
                        phoneOverride = "0567778899",
                        sourceSystem = "LOCAL"
                    )
                ),
                importedAttachments = listOf(
                    ImportedAttachmentEntity(
                        id = 70L,
                        tenantId = 50L,
                        unitId = 10L,
                        propertyId = 1L,
                        fileName = "imported_doc.pdf",
                        localPath = importedAttFile.absolutePath,
                        mimeType = "application/pdf",
                        sourceSystem = "LOCAL"
                    )
                ),
                formDrafts = listOf(
                    FormDraftEntity(
                        id = 80L,
                        draftUuid = "DRAFT-ATT-80",
                        formType = "EXPENSE",
                        status = "DRAFT",
                        displayTitle = "مسودة بمرفق",
                        attachmentsJson = draftAttachmentsPayload
                    )
                ),
                sourceSchemaVersion = BackupManager.CURRENT_SCHEMA_VERSION,
                hasV8SchedulePayload = true
            )

            val exportResult = backupZip.outputStream().use { out ->
                BackupManager.writeBackupArchive(out, snapshot)
            }
            assertEquals(13, exportResult.includedFilesCount)
            assertEquals(0, exportResult.missingFilesCount)
            assertTrue(BackupManager.isZipArchiveFile(backupZip))

            // Verify internal ZIP structure, manifest count, and portable token rewriting
            ZipFile(backupZip).use { zf ->
                val backupEntry = zf.getEntry(BackupManager.BACKUP_JSON_ENTRY)
                val manifestEntry = zf.getEntry(BackupManager.BACKUP_MANIFEST_ENTRY)
                assertNotNull(backupEntry)
                assertNotNull(manifestEntry)
                val jsonInsideZip = zf.getInputStream(backupEntry).bufferedReader().readText().replace("\\/", "/")
                assertTrue(jsonInsideZip.contains("aqar_backup_files/"))
                assertFalse(jsonInsideZip.contains(srcFilesRoot.absolutePath))
                val manifestObj = JSONObject(zf.getInputStream(manifestEntry).bufferedReader().readText())
                assertEquals(13, manifestObj.getInt("fileCount"))
                assertEquals(13, manifestObj.getJSONArray("files").length())
            }

            // Inspect ZIP metadata quickly
            val inspection = BackupManager.inspectBackupFile(backupZip)
            assertTrue(inspection.isZipArchive)
            assertEquals(1, inspection.inspection.propertiesCount)
            assertEquals(1, inspection.inspection.tenantsCount)
            assertFalse(inspection.inspection.isLegacySchema)

            // Delete all original source files cleanly before restoring to simulate fresh device / wiped app
            srcFilesRoot.deleteRecursively()
            assertFalse(propImg.exists())
            assertFalse(contractPdf.exists())
            assertFalse(crPdf.exists())
            assertFalse(logoFile.exists())
            assertFalse(fontFile.exists())
            assertFalse(draftAttFile.exists())

            val restoredSnapshot = BackupManager.readBackupArchiveFromFile(backupZip, targetFilesDir)
            val (dstDb, dstRepo) = createIsolatedRepository("zip_restore_dst")
            runBlocking {
                dstRepo.restoreBackupSnapshot(restoredSnapshot)
                val restoredSettings = dstRepo.companySettings.first()
                assertTrue(File(restoredSettings.logoPath).exists())
                assertTrue(File(restoredSettings.customFontPath).exists())
                assertTrue(restoredSettings.logoPath.startsWith(targetFilesDir.absolutePath))
                assertArrayEquals(byteArrayOf(7, 8, 9, 10), File(restoredSettings.logoPath).readBytes())
                assertArrayEquals(byteArrayOf(11, 12, 13, 14), File(restoredSettings.customFontPath).readBytes())

                // Verify directly against restored Room DB records and openability via FileProvider + stream
                val dbProps = dstDb.propertyDao().getAllPropertiesOnce()
                assertEquals(1, dbProps.size)
                val dbProp = dbProps.first()
                assertEquals(1L, dbProp.id)
                assertTrue(File(dbProp.imagePath).exists())
                assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6), File(dbProp.imagePath).readBytes())

                val dbUnits = dstDb.unitDao().getAllUnitsOnce()
                assertEquals(2, dbUnits.size)
                assertTrue(dbUnits.all { it.propertyId == dbProp.id })

                val dbTenant = dstDb.tenantDao().getTenantById(50L)!!
                assertTrue(dbTenant.isCompany)
                assertEquals(1L, dbTenant.propertyId)
                assertEquals(10L, dbTenant.unitId)
                assertEquals(listOf(10L, 11L), dbTenant.allUnitIds)
                assertEquals(3, dbTenant.allPhones.size)
                assertEquals(2, dbTenant.allIdDocumentPaths.size)

                val authority = "${context.packageName}.fileprovider"
                dbTenant.allIdDocumentPaths.forEach { p ->
                    val f = File(p)
                    assertTrue(f.exists() && f.length() > 0L)
                    val uri = FileProvider.getUriForFile(context, authority, f)
                    assertNotNull(uri)
                }
                val contractFile = File(dbTenant.allContractDocuments.first().first)
                assertEquals("application/pdf", dbTenant.allContractDocuments.first().second)
                assertEquals("%PDF-1.4-CONTRACT", contractFile.inputStream().bufferedReader().readText())
                assertNotNull(FileProvider.getUriForFile(context, authority, contractFile))
                assertEquals("%PDF-1.4-CR", File(dbTenant.commercialRegistrationDocuments.first().first).readText())
                assertEquals("%PDF-1.4-EXTRA", File(dbTenant.extraDocuments.first().first).readText())

                val dbRoles = dstDb.personUnitRoleDao().getRolesForTenantOnce(50L)
                assertEquals(1, dbRoles.size)
                assertEquals("وليد المالي", dbRoles.first().personName)
                assertEquals(10L, dbRoles.first().unitId)

                val dbOffer = dstDb.marketingOfferDao().getAllOffers().first().first()
                assertEquals(1L, dbOffer.propertyId)
                assertEquals(2, dbOffer.orderedMediaPaths.size)
                dbOffer.orderedMediaPaths.forEach { assertTrue(File(it).exists() && File(it).length() > 0L) }

                val dbLead = dstDb.marketingLeadDao().getAllLeadsOnce().first()
                assertTrue(File(dbLead.idDocumentPath).exists())

                val dbAtt = dstDb.importedAttachmentDao().getAllAttachmentsOnce().first { it.tenantId == 50L }
                assertEquals(10L, dbAtt.unitId)
                assertEquals(1L, dbAtt.propertyId)
                assertEquals("IMPORTED_ATT", File(dbAtt.localPath).readText())
                assertNotNull(FileProvider.getUriForFile(context, authority, File(dbAtt.localPath)))

                val dbDraft = dstDb.formDraftDao().getDraftByUuidOnce("DRAFT-ATT-80")!!
                val restoredDraftUri = JSONObject(dbDraft.attachmentsJson)
                    .getJSONArray("receipt_photo")
                    .getJSONObject(0)
                    .getString("uriOrPath")
                assertTrue(restoredDraftUri.startsWith(targetFilesDir.absolutePath))
                assertEquals("DRAFT_PHOTO", File(restoredDraftUri).readText())
            }

            // Verify SHA-256 verification rejects tampered ZIP payload
            val tamperedZip = File(context.cacheDir, "tampered_${System.nanoTime()}.zip")
            try {
                ZipFile(backupZip).use { srcZip ->
                    ZipOutputStream(tamperedZip.outputStream()).use { outZip ->
                        val entriesEnum = srcZip.entries()
                        while (entriesEnum.hasMoreElements()) {
                            val entry = entriesEnum.nextElement()
                            outZip.putNextEntry(ZipEntry(entry.name))
                            if (entry.name.startsWith("files/")) {
                                outZip.write("CORRUPTED_BYTES".toByteArray())
                            } else {
                                srcZip.getInputStream(entry).use { it.copyTo(outZip) }
                            }
                            outZip.closeEntry()
                        }
                    }
                }
                var failedChecksum = false
                try {
                    BackupManager.readBackupArchiveFromFile(tamperedZip, targetFilesDir)
                } catch (_: IllegalStateException) {
                    failedChecksum = true
                }
                assertTrue("Tampered ZIP attachment must fail SHA-256 verification", failedChecksum)
            } finally {
                tamperedZip.delete()
            }
        } finally {
            srcFilesRoot.deleteRecursively()
            targetFilesDir.deleteRecursively()
            backupZip.delete()
        }
    }
}
