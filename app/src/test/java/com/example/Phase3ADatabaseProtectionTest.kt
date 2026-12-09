package com.example

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionEventEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
import com.example.data.local.LegalEventType
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.forms.AttachmentHelper
import com.example.notifications.BootCompletedReceiver
import com.example.notifications.FinancialStatusRefreshWorker
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.NotificationAlarmReceiver
import com.example.notifications.NotificationSyncWorker
import com.example.ui.DatabaseRecoveryViewModel
import com.example.ui.DatabaseStartupState
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class Phase3ADatabaseProtectionTest {

    private lateinit var context: Application

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        cleanupDatabaseAndArtifacts()
    }

    @After
    fun tearDown() {
        cleanupDatabaseAndArtifacts()
    }

    private fun cleanupDatabaseAndArtifacts() {
        AppDatabase.clearLegacyReconcileHooksForTest()
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        deleteWithAux(AppDatabase.stagingFileFor(context))
        deleteWithAux(AppDatabase.stagingTempFileFor(context))
        AppDatabase.reconcileStateFileFor(context).delete()
        File(AppDatabase.reconcileStateFileFor(context).parentFile, "${AppDatabase.reconcileStateFileFor(context).name}.tmp").delete()
    }

    private fun deleteWithAux(base: File) {
        base.delete()
        File("${base.path}-wal").delete()
        File("${base.path}-shm").delete()
        File("${base.path}-journal").delete()
    }

    private data class SeededFinancialSummary(
        val propertyId: Long,
        val unitId: Long,
        val tenantId: Long,
        val scheduleId: Long,
        val inst1Id: Long,
        val inst2Id: Long,
        val legalActionId: Long
    )

    private fun createIncompatibleFullDatabase(
        mutateRawDb: ((SQLiteDatabase) -> Unit)? = null
    ): SeededFinancialSummary = runBlocking {
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)

        val seedDb = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DATABASE_NAME
        )
            .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
            .allowMainThreadQueries()
            .build()

        val now = 1765000000000L
        val propId = seedDb.propertyDao().insertProperty(
            PropertyEntity(
                name = "برج الأمان المالي",
                location = "الرياض",
                propertyType = PropertyType.APARTMENT_BUILDING.name,
                floorsCount = 3,
                expectedUnitsCount = 6,
                cardColorKey = PropertyCardColor.SAGE.name,
                createdAt = now
            )
        )
        val unitId = seedDb.unitDao().insertUnit(
            UnitEntity(
                propertyId = propId,
                unitNumber = "201",
                floor = "الثاني",
                status = UnitStatus.OCCUPIED.name,
                rentAmount = 36000.0,
                rentBasis = RentBasis.ANNUAL.name
            )
        )
        val tenantId = seedDb.tenantDao().insertTenant(
            TenantEntity(
                fullName = "خالد عبدالله الدوسري",
                primaryPhone = "0501112233",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = now - 86_400_000L * 30,
                leaseEndMillis = now + 86_400_000L * 335,
                rentAmount = 36000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                isActive = true,
                createdAt = now
            )
        )
        seedDb.customScheduleDao().insertAll(
            listOf(
                CustomScheduleItemEntity(
                    tenantId = tenantId,
                    dueDateMillis = now + 86_400_000L * 15,
                    amount = 3000.0,
                    label = "قسط مخصص 1"
                ),
                CustomScheduleItemEntity(
                    tenantId = tenantId,
                    dueDateMillis = now + 86_400_000L * 45,
                    amount = 3000.0,
                    label = "قسط مخصص 2"
                )
            )
        )
        val p1Id = seedDb.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-3A-001",
                tenantId = tenantId,
                tenantNameSnapshot = "خالد عبدالله الدوسري",
                propertyId = propId,
                propertyNameSnapshot = "برج الأمان المالي",
                unitId = unitId,
                unitNumberSnapshot = "201",
                category = PaymentCategory.RENT.name,
                amount = 1500.0,
                dueDateMillis = now - 86_400_000L * 20,
                paidDateMillis = now - 86_400_000L * 19,
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                createdAt = now
            )
        )
        val p2Id = seedDb.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-3A-002",
                tenantId = tenantId,
                tenantNameSnapshot = "خالد عبدالله الدوسري",
                propertyId = propId,
                propertyNameSnapshot = "برج الأمان المالي",
                unitId = unitId,
                unitNumberSnapshot = "201",
                category = PaymentCategory.RENT.name,
                amount = 2500.0,
                dueDateMillis = now + 86_400_000L * 10,
                paidDateMillis = null,
                status = PaymentStatus.PENDING.name,
                paymentMethod = PaymentMethod.CASH.name,
                createdAt = now
            )
        )
        seedDb.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-3A-003",
                tenantId = tenantId,
                tenantNameSnapshot = "خالد عبدالله الدوسري",
                propertyId = propId,
                propertyNameSnapshot = "برج الأمان المالي",
                unitId = unitId,
                unitNumberSnapshot = "201",
                category = PaymentCategory.RENT.name,
                amount = 1000.0,
                dueDateMillis = now - 86_400_000L * 5,
                paidDateMillis = null,
                status = PaymentStatus.OVERDUE.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                createdAt = now
            )
        )
        seedDb.expenseDao().insertExpense(
            ExpenseEntity(
                title = "صيانة مصعد",
                category = ExpenseCategory.MAINTENANCE.name,
                propertyId = propId,
                propertyNameSnapshot = "برج الأمان المالي",
                unitId = null,
                amount = 300.0,
                dateMillis = now - 86_400_000L * 4,
                vendorName = "شركة الصيانة",
                status = ExpenseStatus.PAID.name,
                createdAt = now
            )
        )
        seedDb.expenseDao().insertExpense(
            ExpenseEntity(
                title = "تمديدات كهرباء مستحقة",
                category = ExpenseCategory.UTILITIES.name,
                propertyId = propId,
                propertyNameSnapshot = "برج الأمان المالي",
                unitId = unitId,
                unitNumberSnapshot = "201",
                amount = 450.0,
                dateMillis = now - 86_400_000L * 2,
                vendorName = "مؤسسة الكهرباء",
                status = ExpenseStatus.PENDING.name,
                createdAt = now
            )
        )

        val scheduleId = seedDb.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-3A-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = now - 86_400_000L * 30,
                leaseEndMillis = now + 86_400_000L * 335,
                baseAmountHalalas = 300_000L,
                amountMode = "PER_INSTALLMENT",
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 3_600_000L,
                isActive = true,
                version = 1,
                planSequence = 1,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        val inst1Id = seedDb.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-3A-1",
                scheduleId = scheduleId,
                scheduleKey = "SCH-3A-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "خالد عبدالله الدوسري",
                propertyNameSnapshot = "برج الأمان المالي",
                unitNumberSnapshot = "201",
                periodIndex = 1,
                category = PaymentCategory.RENT.name,
                title = "القسط 1",
                dueDateIso = "2026-01-01",
                dueDateMillis = now - 86_400_000L * 20,
                periodStartMillis = now - 86_400_000L * 30,
                periodEndMillis = now,
                expectedHalalas = 300_000L,
                collectedHalalas = 300_000L,
                status = "PAID",
                approvalState = "CONFIRMED",
                legacyPaymentId = p1Id,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        val inst2Id = seedDb.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-3A-2",
                scheduleId = scheduleId,
                scheduleKey = "SCH-3A-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "خالد عبدالله الدوسري",
                propertyNameSnapshot = "برج الأمان المالي",
                unitNumberSnapshot = "201",
                periodIndex = 2,
                category = PaymentCategory.RENT.name,
                title = "القسط 2",
                dueDateIso = "2026-02-01",
                dueDateMillis = now + 86_400_000L * 10,
                periodStartMillis = now,
                periodEndMillis = now + 86_400_000L * 30,
                expectedHalalas = 300_000L,
                collectedHalalas = 150_000L,
                status = "PARTIAL",
                approvalState = "CONFIRMED",
                legacyPaymentId = p2Id,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        seedDb.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "TX-3A-1",
                installmentId = inst1Id,
                installmentKey = "INST-3A-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "خالد عبدالله الدوسري",
                propertyNameSnapshot = "برج الأمان المالي",
                unitNumberSnapshot = "201",
                receiptNumber = "REC-3A-001",
                internalReferenceCode = "INT-1",
                amountHalalas = 300_000L,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                collectedAtMillis = now - 86_400_000L * 19,
                recordedAtMillis = now - 86_400_000L * 19,
                allocationStatus = "ALLOCATED",
                allocatedAtMillis = now - 86_400_000L * 19,
                legacyPaymentId = p1Id
            )
        )
        seedDb.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "TX-3A-2",
                installmentId = inst2Id,
                installmentKey = "INST-3A-2",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "خالد عبدالله الدوسري",
                propertyNameSnapshot = "برج الأمان المالي",
                unitNumberSnapshot = "201",
                receiptNumber = "REC-3A-002",
                internalReferenceCode = "INT-2",
                amountHalalas = 150_000L,
                paymentMethod = PaymentMethod.CASH.name,
                collectedAtMillis = now - 86_400_000L * 1,
                recordedAtMillis = now - 86_400_000L * 1,
                allocationStatus = "ALLOCATED",
                allocatedAtMillis = now - 86_400_000L * 1,
                legacyPaymentId = p2Id
            )
        )
        seedDb.contractScheduleAuditDao().insertAuditLog(
            ContractScheduleAuditLogEntity(
                auditKey = "AUDIT-3A-1",
                tenantId = tenantId,
                scheduleId = scheduleId,
                scheduleKey = "SCH-3A-1",
                actionType = "CREATE_SCHEDULE",
                reason = "إنشاء جدولة مبدئية",
                previousValuesSummary = "none",
                newValuesSummary = "12x3000",
                createdAtMillis = now
            )
        )
        val legalActionId = seedDb.legalActionDao().insertLegalAction(
            LegalActionEntity(
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                ejarContractNumberSnapshot = "EJ-3A-77",
                unitNumberSnapshot = "201",
                propertyNameSnapshot = "برج الأمان المالي",
                actionType = LegalActionType.ENFORCEMENT_REQUEST.name,
                title = "طلب تنفيذ إيجار متأخر",
                caseOrRequestNumber = "CASE-2026-99",
                authorityName = "محكمة التنفيذ",
                claimedAmount = 4500.0,
                linkedInstallmentIdsJoined = "$inst2Id",
                linkedPaymentIdsJoined = "$p2Id",
                status = LegalActionStatus.ENFORCEMENT_ACTIVE.name,
                actionDateMillis = now - 86_400_000L * 3,
                createdAt = now,
                updatedAt = now
            )
        )
        seedDb.legalActionEventDao().insertEvent(
            LegalActionEventEntity(
                legalActionId = legalActionId,
                tenantId = tenantId,
                eventType = LegalEventType.CREATED.name,
                eventTitle = "قيد الطلب",
                stageStatus = LegalActionStatus.OPEN.name,
                eventDateMillis = now - 86_400_000L * 3,
                createdAt = now
            )
        )
        seedDb.legalActionEventDao().insertEvent(
            LegalActionEventEntity(
                legalActionId = legalActionId,
                tenantId = tenantId,
                eventType = LegalEventType.STAGE_UPDATE.name,
                eventTitle = "إصدار قرار تنفيذ",
                stageStatus = LegalActionStatus.ENFORCEMENT_ACTIVE.name,
                eventDateMillis = now - 86_400_000L * 1,
                createdAt = now
            )
        )

        seedDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        seedDb.close()

        val dbPath = context.getDatabasePath(AppDatabase.DATABASE_NAME).path
        SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            raw.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, 'incompatible_legacy_v20_hash')"
            )
            mutateRawDb?.invoke(raw)
        }

        SeededFinancialSummary(
            propertyId = propId,
            unitId = unitId,
            tenantId = tenantId,
            scheduleId = scheduleId,
            inst1Id = inst1Id,
            inst2Id = inst2Id,
            legalActionId = legalActionId
        )
    }

    private fun countRowsInRawDb(dbFile: File, tableName: String): Long {
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM `$tableName`", null).use { c ->
                return if (c.moveToFirst()) c.getLong(0) else 0L
            }
        }
    }

    @Test
    fun `test 1 - failure copying original database preserves original database and creates no empty database`() {
        createIncompatibleFullDatabase()
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val originalLength = dbFile.length()
        assertTrue(dbFile.exists() && originalLength > 0L)
        assertEquals(3L, countRowsInRawDb(dbFile, "payments"))

        AppDatabase.copyDatabaseToStagingHook = { _, destTemp ->
            destTemp.writeBytes(byteArrayOf(1, 2, 3, 4))
            throw IOException("Simulated disk I/O failure during copy")
        }

        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to fail when staging copy fails")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("original database preserved", ignoreCase = true))
        }

        // Original DB must still exist intact with all original rows, temp copy cleaned up.
        assertTrue(dbFile.exists())
        assertEquals(originalLength, dbFile.length())
        assertEquals(3L, countRowsInRawDb(dbFile, "payments"))
        assertEquals(1L, countRowsInRawDb(dbFile, "legal_actions"))
        assertFalse(AppDatabase.stagingTempFileFor(context).exists())

        // Once transient copy error resolves, startup reconciles cleanly without losing any data.
        AppDatabase.clearLegacyReconcileHooksForTest()
        val recovered = AppDatabase.getInstance(context)
        runBlocking {
            assertEquals(1, recovered.propertyDao().getAllPropertiesOnce().size)
            assertEquals(3, recovered.paymentDao().getAllPaymentsOnce().size)
            assertEquals(2, recovered.expenseDao().getAllExpensesOnce().size)
        }
    }

    @Test
    fun `test 2 - corrupt staging copy fails safely without deleting original or creating empty database`() {
        // Case A: Staging candidate corrupted during copy/verification -> original DB untouched.
        createIncompatibleFullDatabase()
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        assertEquals(3L, countRowsInRawDb(dbFile, "payments"))

        AppDatabase.copyDatabaseToStagingHook = { _, destTemp ->
            destTemp.writeBytes("CORRUPT_NOT_SQLITE_PAYLOAD".repeat(16).toByteArray())
        }

        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to reject corrupt staging candidate")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("original database preserved", ignoreCase = true))
        }

        assertTrue(dbFile.exists())
        assertEquals(3L, countRowsInRawDb(dbFile, "payments"))
        assertFalse(AppDatabase.stagingTempFileFor(context).exists())

        // Case B: Existing staging copy on disk is corrupt while live DB is missing -> fail closed, preserve stagingFile, never create empty DB.
        AppDatabase.clearLegacyReconcileHooksForTest()
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        val stagingFile = AppDatabase.stagingFileFor(context)
        stagingFile.parentFile?.mkdirs()
        stagingFile.writeBytes("TRUNCATED_CORRUPT_STAGING".repeat(12).toByteArray())
        val stateFile = AppDatabase.reconcileStateFileFor(context)
        stateFile.writeText("status=IN_PROGRESS\n")

        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to fail closed on corrupt existing staging snapshot")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("failed verification", ignoreCase = true))
        }

        // Corrupt staging file must remain for recovery/inspection, and live DB must NOT be left as an empty active DB.
        assertTrue(stagingFile.exists())
        assertTrue(stateFile.readText().contains("status=FAILED"))
        assertFalse(dbFile.exists())
    }

    @Test
    fun `test 3 - mid-transfer failure rolls back transaction preserves staging and avoids empty or partial database`() {
        createIncompatibleFullDatabase()
        val stagingFile = AppDatabase.stagingFileFor(context)
        val stateFile = AppDatabase.reconcileStateFileFor(context)
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)

        AppDatabase.midTransferFailureHook = { tableName ->
            if (tableName == "expenses") {
                throw IllegalStateException("Simulated mid-transfer failure on expenses")
            }
        }

        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to fail when mid-transfer throws")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("Simulated mid-transfer failure"))
        }

        // Staging copy & FAILED marker must be preserved; rolled-back target DB must contain 0 partial rows.
        assertTrue("Staging copy must not be deleted on failure", stagingFile.exists())
        assertTrue(stateFile.exists() && stateFile.readText().contains("status=FAILED"))
        assertEquals(0L, countRowsInRawDb(dbFile, "properties"))
        assertEquals(0L, countRowsInRawDb(dbFile, "payments"))
        assertEquals(3L, countRowsInRawDb(stagingFile, "payments"))
        assertEquals(1L, countRowsInRawDb(stagingFile, "legal_actions"))

        // Clear transient failure and confirm clean recovery from preserved staging copy.
        AppDatabase.clearLegacyReconcileHooksForTest()
        val recovered = AppDatabase.getInstance(context)
        runBlocking {
            assertEquals(1, recovered.propertyDao().getAllPropertiesOnce().size)
            assertEquals(3, recovered.paymentDao().getAllPaymentsOnce().size)
            assertEquals(2, recovered.expenseDao().getAllExpensesOnce().size)
        }
        assertFalse(stagingFile.exists())
    }

    @Test
    fun `test 4 - crash after staging creation with missing or empty live database recovers cleanly on restart`() {
        createIncompatibleFullDatabase()
        val stagingFile = AppDatabase.stagingFileFor(context)
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)

        // Case A: Simulate process kill right after staging is created, and live DB was already deleted.
        AppDatabase.afterStagingCreatedHook = { staged ->
            assertTrue(staged.exists())
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
            throw RuntimeException("Simulated process kill after staging creation")
        }

        try {
            AppDatabase.getInstance(context)
            fail("Expected simulated crash exception")
        } catch (_: IllegalStateException) {
        }

        assertTrue(stagingFile.exists())
        assertFalse(dbFile.exists())

        // Restart app -> must recover 100% from surviving stagingFile even with missing live DB.
        AppDatabase.clearLegacyReconcileHooksForTest()
        val recovered = AppDatabase.getInstance(context)
        runBlocking {
            assertEquals(1, recovered.propertyDao().getAllPropertiesOnce().size)
            assertEquals(3, recovered.paymentDao().getAllPaymentsOnce().size)
            assertEquals(2, recovered.expenseDao().getAllExpensesOnce().size)
        }
        assertFalse(stagingFile.exists())

        // Case B: Simulate an empty canonical v20 live DB on disk alongside a surviving stagingFile (no state file).
        cleanupDatabaseAndArtifacts()
        createIncompatibleFullDatabase()
        val snapshotBytes = dbFile.readBytes()
        stagingFile.writeBytes(snapshotBytes)
        context.deleteDatabase(AppDatabase.DATABASE_NAME)

        // Create an empty canonical v20 database at DATABASE_NAME
        val emptyDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
            .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
            .allowMainThreadQueries()
            .build()
        emptyDb.openHelper.writableDatabase.query("PRAGMA integrity_check").close()
        emptyDb.close()
        assertEquals(0L, countRowsInRawDb(dbFile, "payments"))

        // Restart -> getInstance must detect stagingFile + empty user tables and recover all records!
        val recoveredFromEmpty = AppDatabase.getInstance(context)
        runBlocking {
            assertEquals(3, recoveredFromEmpty.paymentDao().getAllPaymentsOnce().size)
            assertEquals(2, recoveredFromEmpty.expenseDao().getAllExpensesOnce().size)
            assertEquals(1, recoveredFromEmpty.paymentScheduleDao().getAllSchedulesOnce().size)
        }
        assertFalse(stagingFile.exists())
    }

    @Test
    fun `test 5 - restart with pre-existing staging copy after multiple interrupted attempts is idempotent`() {
        createIncompatibleFullDatabase()
        val stagingFile = AppDatabase.stagingFileFor(context)

        // Attempt 1 fails mid-transfer
        AppDatabase.midTransferFailureHook = { tbl ->
            if (tbl == "payment_schedules") throw IllegalStateException("Interrupted attempt #1")
        }
        runCatching { AppDatabase.getInstance(context) }
        assertTrue(stagingFile.exists())

        // Attempt 2 fails at post-transfer verification
        AppDatabase.clearLegacyReconcileHooksForTest()
        AppDatabase.postTransferVerificationHook = {
            throw IllegalStateException("Interrupted attempt #2")
        }
        runCatching { AppDatabase.getInstance(context) }
        assertTrue(stagingFile.exists())

        // Attempt 3 succeeds cleanly without duplicating any rows
        AppDatabase.clearLegacyReconcileHooksForTest()
        val db = AppDatabase.getInstance(context)
        runBlocking {
            assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
            assertEquals(1, db.unitDao().getAllUnitsOnce().size)
            assertEquals(1, db.tenantDao().getAllTenantsOnce().size)
            assertEquals(3, db.paymentDao().getAllPaymentsOnce().size)
            assertEquals(2, db.expenseDao().getAllExpensesOnce().size)
            assertEquals(1, db.paymentScheduleDao().getAllSchedulesOnce().size)
            assertEquals(2, db.scheduledInstallmentDao().getAllInstallmentsOnce().size)
            assertEquals(2, db.paymentCollectionDao().getAllCollectionsOnce().size)
            assertEquals(1, db.legalActionDao().getAllLegalActionsOnce().size)
            assertEquals(2, db.legalActionEventDao().getEventsForActionOnce(db.legalActionDao().getAllLegalActionsOnce().first().id).size)
        }
        assertFalse(stagingFile.exists())
        assertFalse(AppDatabase.reconcileStateFileFor(context).exists())
    }

    @Test
    fun `test 6 - final post-migration verification failure rolls back preserves staging and fails closed`() {
        createIncompatibleFullDatabase()
        val stagingFile = AppDatabase.stagingFileFor(context)
        val stateFile = AppDatabase.reconcileStateFileFor(context)
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)

        AppDatabase.postTransferVerificationHook = {
            throw IllegalStateException("Simulated final post-transfer verification error")
        }

        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to abort when post-transfer verification fails")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("Simulated final post-transfer verification error"))
        }

        // Staging copy must remain intact; transaction must be rolled back; state must record failure.
        assertTrue(stagingFile.exists())
        assertTrue(stateFile.exists() && stateFile.readText().contains("status=FAILED"))
        assertEquals(0L, countRowsInRawDb(dbFile, "payments"))
        assertEquals(0L, countRowsInRawDb(dbFile, "legal_actions"))
        assertEquals(3L, countRowsInRawDb(stagingFile, "payments"))
    }

    @Test
    fun `test 7 - conflicting rows during transfer are detected not silently ignored rolled back and staging preserved`() {
        // Legacy DB without unique index on payments(sourceSystem, sourceKey) containing 2 conflicting rows.
        createIncompatibleFullDatabase { raw ->
            raw.execSQL("DROP INDEX IF EXISTS `index_payments_sourceSystem_sourceKey`")
            raw.execSQL(
                """
                INSERT INTO `payments` (
                    receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot,
                    unitId, unitNumberSnapshot, category, amount, dueDateMillis, paidDateMillis,
                    status, paymentMethod, notes, createdAt, sourceSystem, sourceListId, sourceTaskId,
                    sourceKey, sourceContentHash, lastSyncedAtMillis, isManuallyEdited,
                    scheduleId, installmentId, installmentCode, issuedByName
                ) VALUES (
                    'REC-DUP-1', 1, 'خالد عبدالله الدوسري', 1, 'برج الأمان المالي',
                    1, '201', 'RENT', 500.0, 1765000000000, NULL,
                    'PENDING', 'BANK_TRANSFER', '', 1765000000000, 'MICROSOFT_TODO', '', '',
                    'shared-conflict-key', '', NULL, 0, NULL, NULL, '', ''
                )
                """.trimIndent()
            )
            raw.execSQL(
                """
                INSERT INTO `payments` (
                    receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot,
                    unitId, unitNumberSnapshot, category, amount, dueDateMillis, paidDateMillis,
                    status, paymentMethod, notes, createdAt, sourceSystem, sourceListId, sourceTaskId,
                    sourceKey, sourceContentHash, lastSyncedAtMillis, isManuallyEdited,
                    scheduleId, installmentId, installmentCode, issuedByName
                ) VALUES (
                    'REC-DUP-2', 1, 'خالد عبدالله الدوسري', 1, 'برج الأمان المالي',
                    1, '201', 'RENT', 750.0, 1765000000000, NULL,
                    'PENDING', 'BANK_TRANSFER', '', 1765000000000, 'MICROSOFT_TODO', '', '',
                    'shared-conflict-key', '', NULL, 0, NULL, NULL, '', ''
                )
                """.trimIndent()
            )
        }

        val stagingFile = AppDatabase.stagingFileFor(context)
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)

        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to fail on conflicting rows instead of silently ignoring via CONFLICT_IGNORE")
        } catch (expected: IllegalStateException) {
            assertTrue(
                "Expected conflict error message, got: ${expected.message}",
                expected.message.orEmpty().contains("Conflict", ignoreCase = true)
            )
        }

        // Rolled back cleanly, staging preserved with ALL 5 payments (3 seeded + 2 conflicting).
        assertTrue(stagingFile.exists())
        assertEquals(0L, countRowsInRawDb(dbFile, "payments"))
        assertEquals(5L, countRowsInRawDb(stagingFile, "payments"))
    }

    @Test
    fun `test 8 - all financial and legal records remain intact with zero mutation and null financial fields are rejected`() {
        val summary = createIncompatibleFullDatabase()
        val reconciledDb = AppDatabase.getInstance(context)

        runBlocking {
            // Payments: verify counts, amounts, statuses (PAID / PENDING / OVERDUE untouched!)
            val payments = reconciledDb.paymentDao().getAllPaymentsOnce().sortedBy { it.receiptNumber }
            assertEquals(3, payments.size)
            assertEquals(5000.0, payments.sumOf { it.amount }, 0.0001)
            assertEquals(PaymentStatus.PAID.name, payments[0].status)
            assertEquals(1500.0, payments[0].amount, 0.0001)
            assertEquals(PaymentStatus.PENDING.name, payments[1].status)
            assertEquals(2500.0, payments[1].amount, 0.0001)
            assertEquals(PaymentStatus.OVERDUE.name, payments[2].status)
            assertEquals(1000.0, payments[2].amount, 0.0001)

            // Expenses: verify PAID and PENDING preserved accurately
            val expenses = reconciledDb.expenseDao().getAllExpensesOnce().sortedBy { it.amount }
            assertEquals(2, expenses.size)
            assertEquals(750.0, expenses.sumOf { it.amount }, 0.0001)
            assertEquals(ExpenseStatus.PAID.name, expenses[0].status)
            assertEquals(ExpenseStatus.PENDING.name, expenses[1].status)

            // Custom schedules
            val custom = reconciledDb.customScheduleDao().getSchedulesForTenant(summary.tenantId)
            assertEquals(2, custom.size)
            assertEquals(6000.0, custom.sumOf { it.amount }, 0.0001)

            // Payment schedules, installments, collection transactions & audit logs
            val schedules = reconciledDb.paymentScheduleDao().getAllSchedulesOnce()
            assertEquals(1, schedules.size)
            assertEquals(300_000L, schedules.first().baseAmountHalalas)
            assertEquals(3_600_000L, schedules.first().totalScheduledHalalas)

            val installments = reconciledDb.scheduledInstallmentDao().getAllInstallmentsOnce().sortedBy { it.periodIndex }
            assertEquals(2, installments.size)
            assertEquals(600_000L, installments.sumOf { it.expectedHalalas })
            assertEquals(450_000L, installments.sumOf { it.collectedHalalas })
            assertEquals("PAID", installments[0].status)
            assertEquals("PARTIAL", installments[1].status)

            val collections = reconciledDb.paymentCollectionDao().getAllCollectionsOnce()
            assertEquals(2, collections.size)
            assertEquals(450_000L, collections.sumOf { it.amountHalalas })
            assertTrue(collections.all { it.allocationStatus == "ALLOCATED" })

            val audits = reconciledDb.contractScheduleAuditDao().getAllAuditLogsOnce()
            assertEquals(1, audits.size)

            // Legal actions & events
            val legalActions = reconciledDb.legalActionDao().getAllLegalActionsOnce()
            assertEquals(1, legalActions.size)
            val action = legalActions.first()
            assertEquals(4500.0, action.claimedAmount, 0.0001)
            assertEquals(LegalActionStatus.ENFORCEMENT_ACTIVE.name, action.status)
            assertEquals("${summary.inst2Id}", action.linkedInstallmentIdsJoined)

            val legalEvents = reconciledDb.legalActionEventDao().getEventsForActionOnce(action.id)
            assertEquals(2, legalEvents.size)
            assertNotNull(legalEvents.find { it.stageStatus == LegalActionStatus.ENFORCEMENT_ACTIVE.name })
        }

        val sqlDb = reconciledDb.openHelper.writableDatabase
        sqlDb.query("PRAGMA integrity_check").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("ok", c.getString(0).lowercase())
        }
        sqlDb.query("PRAGMA foreign_key_check").use { c ->
            assertFalse(c.moveToFirst())
        }

        // Part B: Verify NULL financial status in legacy DB is NEVER defaulted to PAID / 0.0 / now.
        cleanupDatabaseAndArtifacts()
        createIncompatibleFullDatabase { raw ->
            raw.execSQL("ALTER TABLE payments RENAME TO payments_old")
            raw.execSQL(
                """
                CREATE TABLE `payments` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `receiptNumber` TEXT NOT NULL,
                    `tenantId` INTEGER,
                    `tenantNameSnapshot` TEXT NOT NULL,
                    `propertyId` INTEGER,
                    `propertyNameSnapshot` TEXT NOT NULL,
                    `unitId` INTEGER,
                    `unitNumberSnapshot` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `amount` REAL NOT NULL,
                    `dueDateMillis` INTEGER NOT NULL,
                    `paidDateMillis` INTEGER,
                    `status` TEXT,
                    `paymentMethod` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `sourceSystem` TEXT NOT NULL,
                    `sourceListId` TEXT NOT NULL,
                    `sourceTaskId` TEXT NOT NULL,
                    `sourceKey` TEXT,
                    `sourceContentHash` TEXT NOT NULL,
                    `lastSyncedAtMillis` INTEGER,
                    `isManuallyEdited` INTEGER NOT NULL,
                    `scheduleId` INTEGER,
                    `installmentId` INTEGER,
                    `installmentCode` TEXT NOT NULL,
                    `issuedByName` TEXT NOT NULL
                )
                """.trimIndent()
            )
            raw.execSQL("INSERT INTO payments SELECT * FROM payments_old")
            raw.execSQL("DROP TABLE payments_old")
            raw.execSQL("UPDATE payments SET status = NULL WHERE receiptNumber = 'REC-3A-002'")
        }

        val stagingAfterNull = AppDatabase.stagingFileFor(context)
        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to refuse inventing PAID status for NULL legacy payment status")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("Refusing to fabricate default", ignoreCase = true))
        }
        assertTrue(stagingAfterNull.exists())
        assertEquals(0L, countRowsInRawDb(context.getDatabasePath(AppDatabase.DATABASE_NAME), "payments"))
    }

    @Test
    fun `test 9 - uncheckpointed WAL frames before staging copy are preserved and reconciled cleanly`() {
        val summary = createIncompatibleFullDatabase()
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val walFile = File("${dbFile.path}-wal")
        val shmFile = File("${dbFile.path}-shm")
        val walDueMillis = 1765500000000L
        val walExpenseDateMillis = 1765400000000L

        var capturedMainBytes = ByteArray(0)
        var capturedWalBytes = ByteArray(0)
        var capturedShmBytes = ByteArray(0)

        val walDb = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            walDb.rawQuery("PRAGMA journal_mode = WAL", null).use { it.moveToFirst() }
            walDb.rawQuery("PRAGMA wal_autocheckpoint = 0", null).use { it.moveToFirst() }
            walDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }

            // Write new critical financial records directly into WAL WITHOUT checkpointing to main dbFile.
            walDb.execSQL(
                """
                INSERT INTO `payments` (
                    receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot,
                    unitId, unitNumberSnapshot, category, amount, dueDateMillis, paidDateMillis,
                    status, paymentMethod, notes, createdAt, sourceSystem, sourceListId, sourceTaskId,
                    sourceKey, sourceContentHash, lastSyncedAtMillis, isManuallyEdited,
                    scheduleId, installmentId, installmentCode, issuedByName
                ) VALUES (
                    'REC-WAL-UNFLUSHED', ${summary.tenantId}, 'خالد عبدالله الدوسري', ${summary.propertyId}, 'برج الأمان المالي',
                    ${summary.unitId}, '201', 'RENT', 4250.0, $walDueMillis, NULL,
                    'PENDING', 'BANK_TRANSFER', 'WAL uncheckpointed test', 1765000000000, '', '', '',
                    NULL, '', NULL, 0, NULL, NULL, '', ''
                )
                """.trimIndent()
            )
            walDb.execSQL(
                """
                INSERT INTO `expenses` (
                    title, category, propertyId, propertyNameSnapshot, unitId, unitNumberSnapshot,
                    amount, dateMillis, vendorName, status, notes, createdAt,
                    sourceSystem, sourceListId, sourceTaskId, sourceKey, sourceContentHash,
                    lastSyncedAtMillis, isManuallyEdited
                ) VALUES (
                    'مصروف WAL غير مفرغ', 'MAINTENANCE', ${summary.propertyId}, 'برج الأمان المالي', ${summary.unitId}, '201',
                    980.0, $walExpenseDateMillis, 'مؤسسة الطوارئ', 'PENDING', '', 1765000000000,
                    '', '', '', NULL, '', NULL, 0
                )
                """.trimIndent()
            )

            assertTrue("WAL file must contain uncheckpointed frames on disk", walFile.exists() && walFile.length() > 0L)
            capturedMainBytes = dbFile.readBytes()
            capturedWalBytes = walFile.readBytes()
            capturedShmBytes = if (shmFile.exists()) shmFile.readBytes() else ByteArray(0)
        } finally {
            walDb.close()
        }

        // Restore the exact pre-close uncheckpointed snapshot (main DB + non-empty -wal) onto disk.
        dbFile.writeBytes(capturedMainBytes)
        walFile.writeBytes(capturedWalBytes)
        if (capturedShmBytes.isNotEmpty()) {
            shmFile.writeBytes(capturedShmBytes)
        } else {
            shmFile.delete()
        }
        assertTrue(walFile.exists() && walFile.length() > 0L)

        val reconciledDb = AppDatabase.getInstance(context)
        runBlocking {
            val payments = reconciledDb.paymentDao().getAllPaymentsOnce()
            assertEquals(4, payments.size)
            val walPayment = payments.find { it.receiptNumber == "REC-WAL-UNFLUSHED" }
            assertNotNull("Uncheckpointed WAL payment MUST survive reconciliation", walPayment)
            assertEquals(4250.0, walPayment!!.amount, 0.0001)
            assertEquals(walDueMillis, walPayment.dueDateMillis)
            assertEquals(PaymentStatus.PENDING.name, walPayment.status)

            val expenses = reconciledDb.expenseDao().getAllExpensesOnce()
            assertEquals(3, expenses.size)
            val walExpense = expenses.find { it.title == "مصروف WAL غير مفرغ" }
            assertNotNull("Uncheckpointed WAL expense MUST survive reconciliation", walExpense)
            assertEquals(980.0, walExpense!!.amount, 0.0001)
            assertEquals(walExpenseDateMillis, walExpense.dateMillis)
        }
    }

    @Test
    fun `test 10 - valid SQLite header with internally corrupted pages fails PRAGMA integrity_check and preserves files`() {
        createIncompatibleFullDatabase()
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val validSnapshotBytes = dbFile.readBytes()
        assertTrue(validSnapshotBytes.size > 8192)

        // Build a file that keeps the real SQLite format 3 header/page-1 intact while corrupting internal B-tree pages.
        val headerValidInternalCorrupt = validSnapshotBytes.copyOf()
        for (i in 4096 until headerValidInternalCorrupt.size) {
            headerValidInternalCorrupt[i] = 0xAD.toByte()
        }
        val magicHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        assertTrue(headerValidInternalCorrupt.copyOfRange(0, magicHeader.size).contentEquals(magicHeader))

        // Case A: Corrupt staging candidate during copy -> rejected by PRAGMA integrity_check, original DB untouched.
        AppDatabase.copyDatabaseToStagingHook = { _, destTemp ->
            destTemp.writeBytes(headerValidInternalCorrupt)
        }
        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to reject internally corrupted SQLite staging candidate")
        } catch (expected: IllegalStateException) {
            val hasIntegrityFailureInChain = generateSequence<Throwable>(expected) { it.cause }
                .any { it.message.orEmpty().contains("PRAGMA integrity_check", ignoreCase = true) }
            assertTrue("Expected PRAGMA integrity_check failure in cause chain, got: ${expected.message}", hasIntegrityFailureInChain)
        }

        assertTrue(dbFile.exists())
        assertEquals(3L, countRowsInRawDb(dbFile, "payments"))
        assertFalse(AppDatabase.stagingTempFileFor(context).exists())

        // Case B: Existing staging file has valid SQLite header but corrupted B-tree pages while live DB is missing -> fail closed.
        AppDatabase.clearLegacyReconcileHooksForTest()
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        val stagingFile = AppDatabase.stagingFileFor(context)
        stagingFile.parentFile?.mkdirs()
        stagingFile.writeBytes(headerValidInternalCorrupt)
        val stateFile = AppDatabase.reconcileStateFileFor(context)
        stateFile.writeText("status=IN_PROGRESS\n")

        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to fail closed on internally corrupted SQLite staging file")
        } catch (expected: IllegalStateException) {
            val hasIntegrityFailureInChain = generateSequence<Throwable>(expected) { it.cause }
                .any { it.message.orEmpty().contains("PRAGMA integrity_check", ignoreCase = true) }
            assertTrue("Expected PRAGMA integrity_check failure in cause chain", hasIntegrityFailureInChain)
        }

        assertTrue(stagingFile.exists())
        assertTrue(stateFile.readText().contains("status=FAILED"))
        assertFalse(dbFile.exists())
    }

    @Test
    fun `test 11 - interruption after writing IN_PROGRESS and before deleting original database recovers cleanly`() {
        createIncompatibleFullDatabase()
        val stagingFile = AppDatabase.stagingFileFor(context)
        val stateFile = AppDatabase.reconcileStateFileFor(context)
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)

        // Case A: Exception raised right AFTER IN_PROGRESS state is written, BEFORE deleteDatabase(DATABASE_NAME) executes.
        AppDatabase.afterStagingCreatedHook = { staged ->
            assertTrue(staged.exists())
            assertTrue(dbFile.exists())
            assertTrue(stateFile.readText().contains("status=IN_PROGRESS"))
            throw RuntimeException("Simulated kill after IN_PROGRESS before deleting original DB")
        }

        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to abort at afterStagingCreatedHook")
        } catch (_: IllegalStateException) {
        }

        // Both original incompatible DB and verified staging file must coexist without losing any rows.
        assertTrue(stagingFile.exists())
        assertTrue(dbFile.exists())
        assertEquals(3L, countRowsInRawDb(dbFile, "payments"))
        assertTrue(stateFile.readText().contains("status=FAILED"))

        // Next startup must resume safely from staging, replace old incompatible DB, and migrate with zero duplicates.
        AppDatabase.clearLegacyReconcileHooksForTest()
        val recovered = AppDatabase.getInstance(context)
        runBlocking {
            assertEquals(1, recovered.propertyDao().getAllPropertiesOnce().size)
            assertEquals(3, recovered.paymentDao().getAllPaymentsOnce().size)
            assertEquals(2, recovered.expenseDao().getAllExpensesOnce().size)
            assertEquals(1, recovered.legalActionDao().getAllLegalActionsOnce().size)
            assertEquals(2, recovered.legalActionEventDao().getEventsForActionOnce(recovered.legalActionDao().getAllLegalActionsOnce().first().id).size)
        }
        assertFalse(stagingFile.exists())
        assertFalse(stateFile.exists())

        // Case B: Hard process kill (SIGKILL) leaves status=IN_PROGRESS on disk with BOTH stagingFile and original incompatible dbFile coexisting.
        cleanupDatabaseAndArtifacts()
        createIncompatibleFullDatabase()
        stagingFile.parentFile?.mkdirs()
        stagingFile.writeBytes(dbFile.readBytes())
        stateFile.writeText("status=IN_PROGRESS\nsourceVersion=20\n")
        assertTrue(stagingFile.exists() && dbFile.exists())

        val recoveredFromKill = AppDatabase.getInstance(context)
        runBlocking {
            assertEquals(1, recoveredFromKill.propertyDao().getAllPropertiesOnce().size)
            assertEquals(3, recoveredFromKill.paymentDao().getAllPaymentsOnce().size)
            assertEquals(2, recoveredFromKill.expenseDao().getAllExpensesOnce().size)
            assertEquals(1, recoveredFromKill.legalActionDao().getAllLegalActionsOnce().size)
        }
        assertFalse(stagingFile.exists())
        assertFalse(stateFile.exists())
    }

    @Test
    fun `test 12 - preserves exact financial and legal timestamps and rejects missing mandatory financial or date columns`() {
        val now = 1765000000000L
        val summary = createIncompatibleFullDatabase()
        val reconciledDb = AppDatabase.getInstance(context)

        // Part A: Exact timestamp preservation across tenants, custom schedules, payments, expenses, schedules, installments, collections, legal actions & events.
        runBlocking {
            val tenant = reconciledDb.tenantDao().getAllTenantsOnce().single()
            assertEquals(now - 86_400_000L * 30, tenant.leaseStartMillis)
            assertEquals(now + 86_400_000L * 335, tenant.leaseEndMillis)
            assertEquals(now, tenant.createdAt)

            val custom = reconciledDb.customScheduleDao().getSchedulesForTenant(summary.tenantId).sortedBy { it.dueDateMillis }
            assertEquals(now + 86_400_000L * 15, custom[0].dueDateMillis)
            assertEquals(now + 86_400_000L * 45, custom[1].dueDateMillis)

            val payments = reconciledDb.paymentDao().getAllPaymentsOnce().sortedBy { it.receiptNumber }
            assertEquals(now - 86_400_000L * 20, payments[0].dueDateMillis)
            assertEquals(now - 86_400_000L * 19, payments[0].paidDateMillis)
            assertEquals(now, payments[0].createdAt)
            assertEquals(now + 86_400_000L * 10, payments[1].dueDateMillis)
            assertEquals(null, payments[1].paidDateMillis)
            assertEquals(now - 86_400_000L * 5, payments[2].dueDateMillis)
            assertEquals(null, payments[2].paidDateMillis)

            val expenses = reconciledDb.expenseDao().getAllExpensesOnce().sortedBy { it.amount }
            assertEquals(now - 86_400_000L * 4, expenses[0].dateMillis)
            assertEquals(now, expenses[0].createdAt)
            assertEquals(now - 86_400_000L * 2, expenses[1].dateMillis)

            val schedule = reconciledDb.paymentScheduleDao().getAllSchedulesOnce().single()
            assertEquals(now - 86_400_000L * 30, schedule.leaseStartMillis)
            assertEquals(now + 86_400_000L * 335, schedule.leaseEndMillis)
            assertEquals(now, schedule.createdAtMillis)
            assertEquals(now, schedule.updatedAtMillis)

            val installments = reconciledDb.scheduledInstallmentDao().getAllInstallmentsOnce().sortedBy { it.periodIndex }
            assertEquals("2026-01-01", installments[0].dueDateIso)
            assertEquals(now - 86_400_000L * 20, installments[0].dueDateMillis)
            assertEquals(now - 86_400_000L * 30, installments[0].periodStartMillis)
            assertEquals(now, installments[0].periodEndMillis)
            assertEquals("2026-02-01", installments[1].dueDateIso)
            assertEquals(now + 86_400_000L * 10, installments[1].dueDateMillis)

            val collections = reconciledDb.paymentCollectionDao().getAllCollectionsOnce().sortedBy { it.transactionKey }
            assertEquals(now - 86_400_000L * 19, collections[0].collectedAtMillis)
            assertEquals(now - 86_400_000L * 19, collections[0].recordedAtMillis)
            assertEquals(now - 86_400_000L * 19, collections[0].allocatedAtMillis)
            assertEquals(now - 86_400_000L * 1, collections[1].collectedAtMillis)

            val legalAction = reconciledDb.legalActionDao().getAllLegalActionsOnce().single()
            assertEquals(now - 86_400_000L * 3, legalAction.actionDateMillis)
            assertEquals(now, legalAction.createdAt)
            assertEquals(now, legalAction.updatedAt)

            val legalEvents = reconciledDb.legalActionEventDao().getEventsForActionOnce(legalAction.id).sortedBy { it.eventDateMillis }
            assertEquals(now - 86_400_000L * 3, legalEvents[0].eventDateMillis)
            assertEquals(now - 86_400_000L * 1, legalEvents[1].eventDateMillis)
        }

        // Part B: Missing mandatory financial column (payments.amount) is strictly rejected (never defaulted to 0.0).
        cleanupDatabaseAndArtifacts()
        createIncompatibleFullDatabase { raw ->
            raw.execSQL("ALTER TABLE payments RENAME TO payments_old")
            raw.execSQL(
                """
                CREATE TABLE `payments` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `receiptNumber` TEXT NOT NULL,
                    `tenantId` INTEGER,
                    `tenantNameSnapshot` TEXT NOT NULL,
                    `propertyId` INTEGER,
                    `propertyNameSnapshot` TEXT NOT NULL,
                    `unitId` INTEGER,
                    `unitNumberSnapshot` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `dueDateMillis` INTEGER NOT NULL,
                    `paidDateMillis` INTEGER,
                    `status` TEXT NOT NULL,
                    `paymentMethod` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `sourceSystem` TEXT NOT NULL,
                    `sourceListId` TEXT NOT NULL,
                    `sourceTaskId` TEXT NOT NULL,
                    `sourceKey` TEXT,
                    `sourceContentHash` TEXT NOT NULL,
                    `lastSyncedAtMillis` INTEGER,
                    `isManuallyEdited` INTEGER NOT NULL,
                    `scheduleId` INTEGER,
                    `installmentId` INTEGER,
                    `installmentCode` TEXT NOT NULL,
                    `issuedByName` TEXT NOT NULL
                )
                """.trimIndent()
            )
            raw.execSQL(
                """
                INSERT INTO payments (
                    id, receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot,
                    unitId, unitNumberSnapshot, category, dueDateMillis, paidDateMillis, status,
                    paymentMethod, notes, createdAt, sourceSystem, sourceListId, sourceTaskId, sourceKey,
                    sourceContentHash, lastSyncedAtMillis, isManuallyEdited, scheduleId, installmentId,
                    installmentCode, issuedByName
                ) SELECT
                    id, receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot,
                    unitId, unitNumberSnapshot, category, dueDateMillis, paidDateMillis, status,
                    paymentMethod, notes, createdAt, sourceSystem, sourceListId, sourceTaskId, sourceKey,
                    sourceContentHash, lastSyncedAtMillis, isManuallyEdited, scheduleId, installmentId,
                    installmentCode, issuedByName
                FROM payments_old
                """.trimIndent()
            )
            raw.execSQL("DROP TABLE payments_old")
        }

        val stagingMissingAmount = AppDatabase.stagingFileFor(context)
        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to reject legacy schema missing mandatory 'payments.amount' column")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("Missing required column 'payments.amount'", ignoreCase = true))
        }
        assertTrue(stagingMissingAmount.exists())
        assertTrue(AppDatabase.reconcileStateFileFor(context).readText().contains("status=FAILED"))
        assertEquals(0L, countRowsInRawDb(context.getDatabasePath(AppDatabase.DATABASE_NAME), "payments"))

        // Part C: Missing mandatory date column (expenses.dateMillis) is strictly rejected (never defaulted to now/0L).
        cleanupDatabaseAndArtifacts()
        createIncompatibleFullDatabase { raw ->
            raw.execSQL("ALTER TABLE expenses RENAME TO expenses_old")
            raw.execSQL(
                """
                CREATE TABLE `expenses` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `propertyId` INTEGER,
                    `propertyNameSnapshot` TEXT NOT NULL,
                    `unitId` INTEGER,
                    `unitNumberSnapshot` TEXT NOT NULL,
                    `amount` REAL NOT NULL,
                    `vendorName` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `sourceSystem` TEXT NOT NULL,
                    `sourceListId` TEXT NOT NULL,
                    `sourceTaskId` TEXT NOT NULL,
                    `sourceKey` TEXT,
                    `sourceContentHash` TEXT NOT NULL,
                    `lastSyncedAtMillis` INTEGER,
                    `isManuallyEdited` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            raw.execSQL(
                """
                INSERT INTO expenses (
                    id, title, category, propertyId, propertyNameSnapshot, unitId, unitNumberSnapshot,
                    amount, vendorName, status, notes, createdAt, sourceSystem, sourceListId,
                    sourceTaskId, sourceKey, sourceContentHash, lastSyncedAtMillis, isManuallyEdited
                ) SELECT
                    id, title, category, propertyId, propertyNameSnapshot, unitId, unitNumberSnapshot,
                    amount, vendorName, status, notes, createdAt, sourceSystem, sourceListId,
                    sourceTaskId, sourceKey, sourceContentHash, lastSyncedAtMillis, isManuallyEdited
                FROM expenses_old
                """.trimIndent()
            )
            raw.execSQL("DROP TABLE expenses_old")
        }

        val stagingMissingDate = AppDatabase.stagingFileFor(context)
        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to reject legacy schema missing mandatory 'expenses.dateMillis' column")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("Missing required column 'expenses.dateMillis'", ignoreCase = true))
        }
        assertTrue(stagingMissingDate.exists())
        assertTrue(AppDatabase.reconcileStateFileFor(context).readText().contains("status=FAILED"))
        assertEquals(0L, countRowsInRawDb(context.getDatabasePath(AppDatabase.DATABASE_NAME), "expenses"))
    }

    private fun corruptPaymentsBtreeKeepingV20HeaderAndMasterHash(dbFile: File) {
        var pageSize = 4096
        var paymentsRootPage = 0
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            raw.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
            raw.rawQuery("PRAGMA page_size", null).use { c ->
                if (c.moveToFirst()) pageSize = c.getInt(0)
            }
            raw.rawQuery("SELECT rootpage FROM sqlite_master WHERE type='table' AND name='payments' LIMIT 1", null).use { c ->
                if (c.moveToFirst()) paymentsRootPage = c.getInt(0)
            }
        }
        assertTrue("Expected valid payments root page > 1", paymentsRootPage > 1)
        val bytes = dbFile.readBytes()
        val startOffset = (paymentsRootPage - 1) * pageSize
        val endOffset = (paymentsRootPage * pageSize).coerceAtMost(bytes.size)
        assertTrue(startOffset in 4096 until bytes.size)
        for (i in startOffset until endOffset) {
            bytes[i] = 0x5A.toByte()
        }
        dbFile.writeBytes(bytes)
    }

    @Test
    fun `test 13 - canonical v20 db with valid identity hash and internal B-tree corruption fails verification and keeps instance null`() {
        createIncompatibleFullDatabase { raw ->
            raw.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V20_IDENTITY_HASH}')"
            )
        }
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        corruptPaymentsBtreeKeepingV20HeaderAndMasterHash(dbFile)

        // Pre-condition: raw file STILL looks like v20 with EXPECTED_V20_IDENTITY_HASH.
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { raw ->
            assertEquals(AppDatabase.CURRENT_DB_VERSION, raw.version)
            val diskHash = raw.rawQuery("SELECT identity_hash FROM room_master_table WHERE id=42 LIMIT 1", null)
                .use { c -> if (c.moveToFirst()) c.getString(0) else null }
            assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, diskHash)
        }

        val originalBytes = dbFile.readBytes()

        try {
            AppDatabase.initializeAndVerify(context)
            fail("Expected initializeAndVerify to reject internally corrupted v20 database")
        } catch (expected: Exception) {
            val hasCorruptionMsg = generateSequence<Throwable>(expected) { it.cause }
                .any { t ->
                    val m = t.message.orEmpty()
                    m.contains("integrity_check", ignoreCase = true) ||
                        m.contains("malformed", ignoreCase = true) ||
                        m.contains("corrupt", ignoreCase = true)
                }
            assertTrue("Expected integrity failure message, got: ${expected.message}", hasCorruptionMsg)
        }
        assertFalse(AppDatabase.hasInitializedInstance())
        assertFalse(AppDatabase.hasVerifiedInstance())

        // Even calling legacy getInstance(context) must fail closed on the same verified path.
        try {
            AppDatabase.getInstance(context)
            fail("Expected getInstance to fail closed on internally corrupted v20 database")
        } catch (_: Exception) {
        }
        assertFalse(AppDatabase.hasInitializedInstance())
        assertFalse(AppDatabase.hasVerifiedInstance())
        assertTrue(dbFile.exists())
        assertEquals(originalBytes.size, dbFile.readBytes().size)
    }

    @Test
    fun `test 14 - initializeAndVerify failure blocks background workers receivers and AttachmentManager from bypassing verification`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        createIncompatibleFullDatabase { raw ->
            raw.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V20_IDENTITY_HASH}')"
            )
        }
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        corruptPaymentsBtreeKeepingV20HeaderAndMasterHash(dbFile)

        // Direct scheduler calls fail closed.
        runBlocking {
            val refreshFailed = runCatching {
                LocalNotificationScheduler.refreshFinancialStatusesOnly(context, triggerSource = "test_corrupt")
            }
            assertTrue(refreshFailed.isFailure)

            val dispatchFailed = runCatching {
                LocalNotificationScheduler.syncAndDispatch(context, triggerSource = "test_corrupt")
            }
            assertTrue(dispatchFailed.isFailure)
        }
        assertFalse(AppDatabase.hasInitializedInstance())
        assertFalse(AppDatabase.hasVerifiedInstance())

        // WorkManager workers do NOT succeed and do NOT cache an unverified DB instance.
        val statusWorker = TestListenableWorkerBuilder<FinancialStatusRefreshWorker>(context).build()
        val syncWorker = TestListenableWorkerBuilder<NotificationSyncWorker>(context).build()
        runBlocking {
            val statusResult = statusWorker.doWork()
            val syncResult = syncWorker.doWork()
            assertFalse(statusResult is ListenableWorker.Result.Success)
            assertFalse(syncResult is ListenableWorker.Result.Success)
        }
        assertFalse(AppDatabase.hasInitializedInstance())
        assertFalse(AppDatabase.hasVerifiedInstance())

        // Receivers handle DB failure safely without crashing or initializing an unverified DB.
        NotificationAlarmReceiver().onReceive(
            context,
            Intent(LocalNotificationScheduler.ACTION_REFRESH_FINANCIAL_STATUSES)
        )
        BootCompletedReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        Thread.sleep(250L)
        assertFalse(AppDatabase.hasInitializedInstance())
        assertFalse(AppDatabase.hasVerifiedInstance())

        // AttachmentManager cannot ingest or force DB open on corrupt DB.
        val sampleImg = File(context.cacheDir, "corrupt_db_attachment.txt").apply {
            writeText("attachment bytes")
        }
        val attachmentResult = runBlocking {
            AttachmentHelper.copyUriToInternalAttachmentsAsync(context, Uri.fromFile(sampleImg), prefix = "test")
        }
        sampleImg.delete()
        assertEquals(null, attachmentResult)
        assertFalse(AppDatabase.hasInitializedInstance())

        // DatabaseRecoveryViewModel must see Failed, NOT Ready.
        val vm = DatabaseRecoveryViewModel(context)
        val deadline = System.currentTimeMillis() + 8_000L
        while (System.currentTimeMillis() < deadline && vm.startupState.value is DatabaseStartupState.Checking) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Recovery VM must stay Failed, was ${vm.startupState.value}", vm.startupState.value is DatabaseStartupState.Failed)
    }

    @Test
    fun `test 15 - concurrent initializeAndVerify calls serialize safely on healthy and corrupted databases`() = runBlocking {
        // Case A: Healthy DB with 8 concurrent callers -> all receive identical verified singleton instance.
        createIncompatibleFullDatabase()
        val startGateHealthy = CountDownLatch(1)
        val healthyDeferred = (1..8).map {
            async(Dispatchers.IO) {
                startGateHealthy.await(5, TimeUnit.SECONDS)
                AppDatabase.initializeAndVerify(context)
            }
        }
        startGateHealthy.countDown()
        val healthyInstances = healthyDeferred.awaitAll()
        assertEquals(8, healthyInstances.size)
        val firstHealthy = healthyInstances.first()
        healthyInstances.forEach { instance ->
            assertSame("All concurrent callers must receive the exact verified singleton", firstHealthy, instance)
        }
        assertTrue(AppDatabase.hasVerifiedInstance())

        // Case B: Corrupted v20 DB with 8 concurrent callers -> all fail closed and leave no cached instance.
        cleanupDatabaseAndArtifacts()
        createIncompatibleFullDatabase { raw ->
            raw.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V20_IDENTITY_HASH}')"
            )
        }
        corruptPaymentsBtreeKeepingV20HeaderAndMasterHash(context.getDatabasePath(AppDatabase.DATABASE_NAME))
        val startGateCorrupt = CountDownLatch(1)
        val corruptResults = (1..8).map {
            async(Dispatchers.IO) {
                startGateCorrupt.await(5, TimeUnit.SECONDS)
                runCatching { AppDatabase.initializeAndVerify(context) }
            }
        }
        startGateCorrupt.countDown()
        val outcomes = corruptResults.awaitAll()
        assertTrue("All concurrent callers must fail closed on corrupt DB", outcomes.all { it.isFailure })
        assertFalse(AppDatabase.hasInitializedInstance())
        assertFalse(AppDatabase.hasVerifiedInstance())
    }

    @Test
    fun `test 16 - exporting original DB with uncheckpointed WAL frames merges WAL data without modifying live files`() {
        val summary = createIncompatibleFullDatabase { raw ->
            raw.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V20_IDENTITY_HASH}')"
            )
        }
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val walFile = File("${dbFile.path}-wal")
        val walAmount = 7777.0

        // Add uncheckpointed WAL frame to the canonical v20 DB, plus B-tree corruption on expenses
        // so DatabaseRecoveryViewModel fails into original-DB recovery mode without creating staging.
        val walDb = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE)
        var capturedMain = ByteArray(0)
        var capturedWal = ByteArray(0)
        try {
            walDb.rawQuery("PRAGMA journal_mode = WAL", null).use { it.moveToFirst() }
            walDb.rawQuery("PRAGMA wal_autocheckpoint = 0", null).use { it.moveToFirst() }
            walDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            walDb.execSQL(
                """
                INSERT INTO `payments` (
                    receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot,
                    unitId, unitNumberSnapshot, category, amount, dueDateMillis, paidDateMillis,
                    status, paymentMethod, notes, createdAt, sourceSystem, sourceListId, sourceTaskId,
                    sourceKey, sourceContentHash, lastSyncedAtMillis, isManuallyEdited,
                    scheduleId, installmentId, installmentCode, issuedByName
                ) VALUES (
                    'REC-ORIG-WAL-EXPORT', ${summary.tenantId}, 'خالد عبدالله الدوسري', ${summary.propertyId}, 'برج الأمان المالي',
                    ${summary.unitId}, '201', 'RENT', $walAmount, 1765500000000, NULL,
                    'PENDING', 'CASH', 'uncheckpointed live wal', 1765000000000, '', '', '',
                    NULL, '', NULL, 0, NULL, NULL, '', ''
                )
                """.trimIndent()
            )
            assertTrue(walFile.exists() && walFile.length() > 0L)
            var pageSize = 4096
            var expensesRoot = 0
            walDb.rawQuery("PRAGMA page_size", null).use { c -> if (c.moveToFirst()) pageSize = c.getInt(0) }
            walDb.rawQuery("SELECT rootpage FROM sqlite_master WHERE type='table' AND name='expenses' LIMIT 1", null).use { c ->
                if (c.moveToFirst()) expensesRoot = c.getInt(0)
            }
            capturedMain = dbFile.readBytes()
            capturedWal = walFile.readBytes()
            assertTrue("Expected valid expenses root page > 1", expensesRoot > 1 && (expensesRoot * pageSize) <= capturedMain.size)
            for (i in (expensesRoot - 1) * pageSize until expensesRoot * pageSize) {
                capturedMain[i] = 0x5A.toByte()
            }
        } finally {
            walDb.close()
        }
        // Re-apply uncheckpointed live state so close() doesn't leave WAL empty.
        dbFile.writeBytes(capturedMain)
        walFile.writeBytes(capturedWal)
        assertFalse(AppDatabase.stagingFileFor(context).exists())

        val recoveryVm = DatabaseRecoveryViewModel(context)
        val vmDeadline = System.currentTimeMillis() + 8_000L
        while (System.currentTimeMillis() < vmDeadline && recoveryVm.startupState.value is DatabaseStartupState.Checking) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }
        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)
        assertFalse(AppDatabase.stagingFileFor(context).exists())

        val exportedFile = File(context.cacheDir, "exported_original_wal_merged.db").apply { delete() }
        recoveryVm.exportPreservedDatabaseToUri(Uri.fromFile(exportedFile), preferStaging = false)

        val deadline = System.currentTimeMillis() + 8_000L
        while (System.currentTimeMillis() < deadline && !exportedFile.exists()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue(exportedFile.exists() && exportedFile.length() > 0L)
        // Original WAL and DB remain intact on disk.
        assertTrue(walFile.exists() && walFile.length() == capturedWal.size.toLong())
        assertTrue(dbFile.exists() && dbFile.length() == capturedMain.size.toLong())

        // Standalone export contains the WAL-only payment record!
        assertFalse(File("${exportedFile.path}-wal").exists())
        SQLiteDatabase.openDatabase(exportedFile.path, null, SQLiteDatabase.OPEN_READONLY).use { exportedRaw ->
            exportedRaw.rawQuery(
                "SELECT amount FROM `payments` WHERE receiptNumber = 'REC-ORIG-WAL-EXPORT'",
                null
            ).use { c ->
                assertTrue("Exported DB must contain uncheckpointed WAL record", c.moveToFirst())
                assertEquals(walAmount, c.getDouble(0), 0.0001)
            }
        }
        exportedFile.delete()
    }
}
