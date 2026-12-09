package com.example

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.security.PinVerifyOutcome
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.DatabaseRecoveryViewModel
import com.example.ui.DatabaseStartupState
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h915dp")
class Phase3ARecoveryFlowRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        cleanupAll()
    }

    @After
    fun tearDown() {
        cleanupAll()
    }

    private fun cleanupAll() {
        AppDatabase.clearLegacyReconcileHooksForTest()
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        context.deleteDatabase("${AppDatabase.DATABASE_NAME}_recovery_restore_temp.db")
        deleteWithAux(AppDatabase.stagingFileFor(context))
        deleteWithAux(AppDatabase.stagingTempFileFor(context))
        AppDatabase.reconcileStateFileFor(context).delete()
        File(AppDatabase.reconcileStateFileFor(context).parentFile, "${AppDatabase.reconcileStateFileFor(context).name}.tmp").delete()
        val txJournal = AppDatabase.restoreTransactionJournalFileFor(context)
        txJournal.delete()
        File(txJournal.parentFile, "${txJournal.name}.tmp").delete()
        File(context.filesDir, "database_recovery_archive").deleteRecursively()
        File(context.filesDir, "restored_backup_files").deleteRecursively()
        File(context.cacheDir, "recovery_exports").deleteRecursively()
        File(context.cacheDir, "recovery_restore_staging").deleteRecursively()
        runBlocking(Dispatchers.IO) {
            SettingsDataStore(context).clearAllSettings()
        }
    }

    private fun deleteWithAux(base: File) {
        base.delete()
        File("${base.path}-wal").delete()
        File("${base.path}-shm").delete()
        File("${base.path}-journal").delete()
    }

    private fun seedIncompatibleConflictingDatabase() = runBlocking {
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
            .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
            .allowMainThreadQueries()
            .build()
        val now = 1765000000000L
        val propId = seedDb.propertyDao().insertProperty(
            PropertyEntity(
                name = "برج الاسترداد",
                location = "الرياض",
                propertyType = PropertyType.APARTMENT_BUILDING.name,
                floorsCount = 2,
                expectedUnitsCount = 4,
                cardColorKey = PropertyCardColor.SAGE.name,
                createdAt = now
            )
        )
        val unitId = seedDb.unitDao().insertUnit(
            UnitEntity(
                propertyId = propId,
                unitNumber = "101",
                floor = "الأول",
                status = UnitStatus.OCCUPIED.name,
                rentAmount = 24000.0,
                rentBasis = RentBasis.ANNUAL.name
            )
        )
        val tenantId = seedDb.tenantDao().insertTenant(
            TenantEntity(
                fullName = "فهد السبيعي",
                primaryPhone = "0503334455",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = now - 86_400_000L * 20,
                leaseEndMillis = now + 86_400_000L * 340,
                rentAmount = 24000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                isActive = true,
                createdAt = now
            )
        )
        seedDb.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-REC-1",
                tenantId = tenantId,
                tenantNameSnapshot = "فهد السبيعي",
                propertyId = propId,
                propertyNameSnapshot = "برج الاسترداد",
                unitId = unitId,
                unitNumberSnapshot = "101",
                category = PaymentCategory.RENT.name,
                amount = 2000.0,
                dueDateMillis = now,
                status = PaymentStatus.PENDING.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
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
                    'REC-DUP-A', $tenantId, 'فهد السبيعي', $propId, 'برج الاسترداد',
                    $unitId, '101', 'RENT', 1000.0, $now, NULL,
                    'PENDING', 'CASH', '', $now, 'MICROSOFT_TODO', '', '',
                    'dup-recovery-key', '', NULL, 0, NULL, NULL, '', ''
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
                    'REC-DUP-B', $tenantId, 'فهد السبيعي', $propId, 'برج الاسترداد',
                    $unitId, '101', 'RENT', 1500.0, $now, NULL,
                    'PENDING', 'CASH', '', $now, 'MICROSOFT_TODO', '', '',
                    'dup-recovery-key', '', NULL, 0, NULL, NULL, '', ''
                )
                """.trimIndent()
            )
        }
    }

    private fun waitUntil(timeoutMs: Long = 10_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(30L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    @Test
    fun `permanent database failure opens independent recovery UI instead of crashing and blocks financial functions`() {
        seedIncompatibleConflictingDatabase()
        val stagingFile = AppDatabase.stagingFileFor(context)

        composeTestRule.setContent {
            EmeraldEstateRoot()
        }

        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("database_recovery_screen", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("database_recovery_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recovery_failure_headline").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recovery_failure_reason").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recovery_retry_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recovery_export_staging_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recovery_restore_backup_button").assertIsDisplayed()

        // Financial UI and MainViewModel navigation must NEVER open while DB initialization has failed.
        assertTrue(
            composeTestRule.onAllNodesWithTag("nav_dashboard", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithTag("nav_financials", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertFalse(AppDatabase.hasInitializedInstance())
        assertTrue(stagingFile.exists())
        assertTrue(AppDatabase.reconcileStateFileFor(context).readText().contains("status=FAILED"))
    }

    @Test
    fun `retry button recovers when transient failure clears and export preserves staging bytes without deletion`() {
        runBlocking {
            val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
                .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
                .allowMainThreadQueries()
                .build()
            seedDb.propertyDao().insertProperty(PropertyEntity(name = "برج المحاولة", location = "جدة"))
            seedDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            seedDb.close()
        }
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(AppDatabase.DATABASE_NAME).path,
            null,
            SQLiteDatabase.OPEN_READWRITE
        ).use { raw ->
            raw.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, 'incompatible_legacy_v20_hash')"
            )
        }
        AppDatabase.midTransferFailureHook = { table ->
            if (table == "properties") {
                throw IllegalStateException("Transient I/O failure for recovery retry test")
            }
        }

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }

        val stagingFile = AppDatabase.stagingFileFor(context)
        assertTrue(stagingFile.exists())
        val expectedStagingBytes = stagingFile.readBytes()

        // Verify exporting staging copies exact bytes without modifying/deleting stagingFile.
        val exportedDest = File(context.cacheDir, "exported_staging_copy.db").apply { delete() }
        recoveryVm.exportPreservedDatabaseToUri(Uri.fromFile(exportedDest), preferStaging = true)
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && exportedDest.exists() && exportedDest.length() > 0L }
        assertArrayEquals(expectedStagingBytes, exportedDest.readBytes())
        assertTrue("Staging copy must remain preserved after export", stagingFile.exists())

        // Keep transient hook active so EmeraldEstateRoot lands on DatabaseRecoveryScreen, then clear and tap Retry.
        composeTestRule.setContent {
            EmeraldEstateRoot()
        }
        composeTestRule.waitUntil(timeoutMillis = 15_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("recovery_retry_button", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        AppDatabase.clearLegacyReconcileHooksForTest()
        composeTestRule.onNodeWithTag("recovery_retry_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 15_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("database_recovery_screen", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty() && AppDatabase.hasInitializedInstance()
        }
        runBlocking {
            val props = AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce()
            assertEquals(1, props.size)
            assertEquals("برج المحاولة", props.first().name)
        }
    }

    @Test
    fun `restoring valid backup in recovery flow archives broken staging enforces PIN lock and rejects corrupt backup`() {
        runBlocking {
            SettingsDataStore(context).completeOnboarding("مالك", "مكتب النخبة", true, "4826")
        }

        // Create a permanently corrupt staging file + IN_PROGRESS state (no valid live DB).
        val stagingFile = AppDatabase.stagingFileFor(context)
        stagingFile.parentFile?.mkdirs()
        stagingFile.writeBytes("CORRUPT_STAGING_CANNOT_OPEN".repeat(16).toByteArray())
        val stateFile = AppDatabase.reconcileStateFileFor(context)
        stateFile.writeText("status=IN_PROGRESS\n")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        assertTrue(stagingFile.exists())

        // 1. Corrupt backup attempt MUST fail safely and leave staging + state untouched.
        val badBackupFile = File(context.cacheDir, "invalid_backup.aqarbackup")
        badBackupFile.writeText("NOT_A_VALID_BACKUP_FILE")
        recoveryVm.beginRestoreFromUri(Uri.fromFile(badBackupFile))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }
        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)
        assertTrue(stagingFile.exists())
        assertTrue(stateFile.exists())

        // 2. Valid backup inspection & confirmed restore rebuilds clean v20 DB, archives old recovery artifacts, and transitions to Ready.
        val now = 1765000000000L
        val snapshot = BackupSnapshot(
            exportedAtMillis = now,
            settings = CompanySettings(officeName = "مكتب النخبة المستعاد", ownerName = "أحمد"),
            properties = listOf(
                PropertyEntity(
                    id = 1L,
                    name = "عقار مستعاد من النسخة",
                    location = "الدمام",
                    propertyType = PropertyType.APARTMENT_BUILDING.name,
                    floorsCount = 2,
                    expectedUnitsCount = 2,
                    createdAt = now
                )
            ),
            units = listOf(
                UnitEntity(
                    id = 1L,
                    propertyId = 1L,
                    unitNumber = "1A",
                    floor = "الأول",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 3000.0,
                    rentBasis = RentBasis.MONTHLY.name
                )
            ),
            tenants = listOf(
                TenantEntity(
                    id = 1L,
                    fullName = "سعد القحطاني",
                    primaryPhone = "0551234567",
                    unitId = 1L,
                    propertyId = 1L,
                    leaseStartMillis = now - 86_400_000L * 10,
                    leaseEndMillis = now + 86_400_000L * 355,
                    rentAmount = 3000.0,
                    paymentCycle = PaymentCycle.MONTHLY.name,
                    isActive = true,
                    createdAt = now
                )
            ),
            customSchedules = emptyList(),
            payments = listOf(
                PaymentEntity(
                    id = 1L,
                    receiptNumber = "REC-RESTORED-1",
                    tenantId = 1L,
                    tenantNameSnapshot = "سعد القحطاني",
                    propertyId = 1L,
                    propertyNameSnapshot = "عقار مستعاد من النسخة",
                    unitId = 1L,
                    unitNumberSnapshot = "1A",
                    category = PaymentCategory.RENT.name,
                    amount = 3000.0,
                    dueDateMillis = now,
                    status = PaymentStatus.PENDING.name,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    createdAt = now
                )
            ),
            expenses = emptyList()
        )
        val validBackupFile = File(context.cacheDir, "valid_recovery_backup.json")
        validBackupFile.writeText(BackupManager.encodeToJson(snapshot))

        recoveryVm.beginRestoreFromUri(Uri.fromFile(validBackupFile))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }
        val inspection = recoveryVm.recoveryUiState.value.pendingRestoreInspection
        assertNotNull(inspection)
        assertEquals(1, inspection!!.propertiesCount)
        assertEquals(1, inspection.paymentsCount)

        recoveryVm.confirmPendingRestore()
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Ready }

        // Archived copy of the broken staging file must be preserved in database_recovery_archive!
        val archiveRoot = File(context.filesDir, "database_recovery_archive")
        val archivedStaging = archiveRoot.walkTopDown().find { it.name == stagingFile.name }
        assertNotNull("Original staging file must be archived before cleanup", archivedStaging)

        runBlocking {
            val db = AppDatabase.getInstance(context)
            assertEquals("عقار مستعاد من النسخة", db.propertyDao().getAllPropertiesOnce().single().name)
            assertEquals("REC-RESTORED-1", db.paymentDao().getAllPaymentsOnce().single().receiptNumber)
        }

        // Launch root UI -> PIN lock MUST still be enforced (no financial screens bypassed).
        composeTestRule.setContent {
            EmeraldEstateRoot()
        }
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("pin_dots_row", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("pin_dots_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pin_keypad_container").assertIsDisplayed()
        assertTrue(
            "Dashboard must NOT bypass PIN lock after backup recovery",
            composeTestRule.onAllNodesWithTag("nav_dashboard", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    private fun buildValidSnapshot(officeName: String = "مكتب جديد للاستعادة", propertyName: String = "عقار جديد"): BackupSnapshot {
        val now = 1765000000000L
        return BackupSnapshot(
            exportedAtMillis = now,
            settings = CompanySettings(officeName = officeName, ownerName = "صاحب النسخة", themeKey = "GOLD", languageCode = "ar"),
            properties = listOf(
                PropertyEntity(
                    id = 1L,
                    name = propertyName,
                    location = "الرياض",
                    propertyType = PropertyType.APARTMENT_BUILDING.name,
                    floorsCount = 2,
                    expectedUnitsCount = 2,
                    createdAt = now
                )
            ),
            units = listOf(
                UnitEntity(
                    id = 1L,
                    propertyId = 1L,
                    unitNumber = "101",
                    floor = "الأول",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 3000.0,
                    rentBasis = RentBasis.MONTHLY.name
                )
            ),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )
    }

    private fun setupCorruptStagingState(markerContent: String = "CORRUPT_STAGING_BLOCK") {
        val stagingFile = AppDatabase.stagingFileFor(context)
        stagingFile.parentFile?.mkdirs()
        stagingFile.writeBytes(markerContent.repeat(12).toByteArray())
        AppDatabase.reconcileStateFileFor(context).writeText("status=IN_PROGRESS\n")
    }

    @Test
    fun `audit 4 - corrupt or missing-attachment backup in confirmPendingRestore never modifies SettingsDataStore or live files`() {
        val settingsStore = SettingsDataStore(context)
        runBlocking {
            settingsStore.completeOnboarding("سالم الأصلي", "مكتب الأصالة العقاري", true, "7391")
            settingsStore.updateLastBackupMillis(1700000000123L)
        }
        setupCorruptStagingState()

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }

        // Zip backup archive referencing a missing file under aqar_backup_files/ so inspect succeeds if lenient OR confirm fails on attachment verification.
        val missingRefSnapshot = buildValidSnapshot(officeName = "مكتب تالف لا يجب تطبيقه")
            .let { snap ->
                snap.copy(
                    properties = listOf(snap.properties.first().copy(imagePath = "aqar_backup_files/missing_logo.png"))
                )
            }
        val corruptZip = File(context.cacheDir, "missing_attachment_backup.zip")
        ZipOutputStream(corruptZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_JSON_ENTRY))
            zos.write(BackupManager.encodeToJson(missingRefSnapshot).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        recoveryVm.beginRestoreFromUri(Uri.fromFile(corruptZip))
        waitUntil {
            !recoveryVm.recoveryUiState.value.isBusy &&
                (recoveryVm.recoveryUiState.value.pendingRestoreInspection != null ||
                    recoveryVm.recoveryUiState.value.operationError != null)
        }
        if (recoveryVm.recoveryUiState.value.pendingRestoreInspection != null) {
            recoveryVm.confirmPendingRestore()
            waitUntil { !recoveryVm.recoveryUiState.value.isBusy }
        }

        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)
        assertTrue(AppDatabase.stagingFileFor(context).exists())

        val afterSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب الأصالة العقاري", afterSettings.officeName)
        assertEquals("سالم الأصلي", afterSettings.ownerName)
        assertTrue(afterSettings.pinEnabled)
        assertTrue(afterSettings.hasPinConfigured)
        assertTrue(runBlocking { settingsStore.verifyAndMigratePin("7391") is PinVerifyOutcome.Unlocked })
        assertEquals(1700000000123L, afterSettings.lastBackupMillis)
        assertFalse(
            "No attachment files should leak into live filesDir on failed restore",
            File(context.filesDir, "restored_backup_files").walkTopDown().any { it.isFile }
        )
    }

    @Test
    fun `audit 5 - temp restore DB foreign key failure aborts before promotion keeping original DB staging and SettingsDataStore intact`() {
        val settingsStore = SettingsDataStore(context)
        runBlocking {
            settingsStore.completeOnboarding("المالك الأصلي", "مكتب الثبات", false, "")
        }
        setupCorruptStagingState("STAGING_MUST_STAY_INTACT")
        val stagingFile = AppDatabase.stagingFileFor(context)
        val expectedStagingBytes = stagingFile.readBytes()

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }

        // Snapshot with unit referencing non-existent propertyId=9999L -> fails Room FK / verification on tempDb.
        val badFkSnapshot = buildValidSnapshot(officeName = "مكتب مرفوض بسبب FK").copy(
            units = listOf(
                UnitEntity(
                    id = 1L,
                    propertyId = 9999L,
                    unitNumber = "ERR-FK",
                    rentAmount = 1000.0
                )
            )
        )
        val badFkBackup = File(context.cacheDir, "bad_fk_backup.json")
        badFkBackup.writeText(BackupManager.encodeToJson(badFkSnapshot))

        recoveryVm.beginRestoreFromUri(Uri.fromFile(badFkBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }

        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)
        assertFalse(AppDatabase.hasInitializedInstance())
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        assertEquals("مكتب الثبات", runBlocking { settingsStore.settingsFlow.first() }.officeName)
        assertFalse(context.getDatabasePath(AppDatabase.DATABASE_NAME).exists())
    }

    @Test
    fun `audit 6 - promotion hook failure after verification preserves original DB staging and SettingsDataStore`() {
        val settingsStore = SettingsDataStore(context)
        runBlocking {
            settingsStore.completeOnboarding("أصيل", "مكتب ما قبل الترقية", true, "1122")
        }
        seedIncompatibleConflictingDatabase()
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val stagingFile = AppDatabase.stagingFileFor(context)

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        assertTrue(stagingFile.exists())
        val expectedStagingBytes = stagingFile.readBytes()

        AppDatabase.promoteRecoveryDatabaseHook = { _ ->
            throw IllegalStateException("Simulated disk error during DB file promotion")
        }

        val validBackup = File(context.cacheDir, "promote_fail_backup.json")
        validBackup.writeText(BackupManager.encodeToJson(buildValidSnapshot(officeName = "مكتب الترقية الفاشلة")))
        recoveryVm.beginRestoreFromUri(Uri.fromFile(validBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }

        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)
        assertFalse(AppDatabase.hasInitializedInstance())
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        if (dbFile.exists()) {
            val propsInLive = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { raw ->
                raw.rawQuery("SELECT COUNT(*) FROM `properties`", null).use { c ->
                    if (c.moveToFirst()) c.getLong(0) else -1L
                }
            }
            assertEquals("Failed promotion must NOT populate live database with backup rows", 0L, propsInLive)
        }
        assertEquals("مكتب ما قبل الترقية", runBlocking { settingsStore.settingsFlow.first() }.officeName)
    }

    @Test
    fun `audit 7 - post-promotion commit failure rolls back cleanly to archived recovery state and stays recoverable`() {
        val settingsStore = SettingsDataStore(context)
        runBlocking {
            settingsStore.completeOnboarding("صاحب المكتب الأصلي", "المكتب المحمي", true, "5566")
        }
        // Seed a recoverable v20 legacy staging snapshot (no duplicate conflict) so we can verify rollback + later recovery!
        runBlocking {
            val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
                .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
                .allowMainThreadQueries()
                .build()
            seedDb.propertyDao().insertProperty(PropertyEntity(name = "عقار الأرشيف الأصلي", location = "الخبر"))
            seedDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            seedDb.close()
        }
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(AppDatabase.DATABASE_NAME).path,
            null,
            SQLiteDatabase.OPEN_READWRITE
        ).use { raw ->
            raw.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, 'incompatible_legacy_v20_hash')")
        }
        AppDatabase.midTransferFailureHook = { tbl ->
            if (tbl == "properties") throw IllegalStateException("Initial transient lock")
        }

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val stagingFile = AppDatabase.stagingFileFor(context)
        assertTrue(stagingFile.exists())
        val expectedStagingBytes = stagingFile.readBytes()

        // Clear reconcile hook so retry could recover, but inject post-promotion failure on backup restore!
        AppDatabase.clearLegacyReconcileHooksForTest()
        recoveryVm.postPromotionCommitHook = {
            throw IllegalStateException("Simulated post-promotion attachment/settings commit crash")
        }

        val backupFile = File(context.cacheDir, "post_promo_fail.json")
        backupFile.writeText(BackupManager.encodeToJson(buildValidSnapshot(officeName = "مكتب لم يكتمل التزامه")))
        recoveryVm.beginRestoreFromUri(Uri.fromFile(backupFile))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }

        // Must roll back to failed recovery state with original staging restored & SettingsDataStore untouched.
        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)
        assertFalse(AppDatabase.hasInitializedInstance())
        assertTrue("Rollback must restore staging file from archive", stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        val errMsg = recoveryVm.recoveryUiState.value.operationError.orEmpty()
        assertTrue(
            "Expected rollback archive reference in error message, got: $errMsg",
            errMsg.contains("archive", ignoreCase = true) || errMsg.contains("الأرشيف")
        )
        val settingsAfterRollback = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("المكتب المحمي", settingsAfterRollback.officeName)
        assertTrue(settingsAfterRollback.hasPinConfigured)
        assertTrue(runBlocking { settingsStore.verifyAndMigratePin("5566") is PinVerifyOutcome.Unlocked })

        // Now verify the rolled-back state is STILL genuinely recoverable via Retry!
        recoveryVm.postPromotionCommitHook = null
        recoveryVm.retryDatabaseInitialization()
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Ready }
        runBlocking {
            val props = AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce()
            assertEquals("عقار الأرشيف الأصلي", props.single().name)
        }
    }

    @Test
    fun `audit 9 - share original DB UI button appears when staging absent and share copy preserves uncheckpointed WAL frames`() {
        // Seed live DB with canonical v20 + corrupt payments B-tree page + WAL frame (no staging file exists).
        runBlocking {
            val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
                .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
                .allowMainThreadQueries()
                .build()
            seedDb.propertyDao().insertProperty(PropertyEntity(name = "برج مشاركة الأصل", location = "مكة"))
            seedDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            seedDb.close()
        }
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val walFile = File("${dbFile.path}-wal")
        var capMain = ByteArray(0)
        var capWal = ByteArray(0)
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.rawQuery("PRAGMA journal_mode=WAL", null).use { it.moveToFirst() }
            raw.rawQuery("PRAGMA wal_autocheckpoint=0", null).use { it.moveToFirst() }
            raw.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            raw.execSQL(
                "INSERT INTO `properties` (name, location, propertyType, floorsCount, expectedUnitsCount, notes, createdAt, imagePath, cardColorKey, city, district, hideIneligibleUnits, unitNumberingStyle, floorUnitCountsJoined, sourceSystem, sourceListId, sourceKey, sourceContentHash, lastSyncedAtMillis, isManuallyEdited) " +
                    "VALUES ('عقار WAL للمشاركة', 'مكة', 'APARTMENT_BUILDING', 1, 1, '', 1765000000000, '', 'DEFAULT', '', '', 0, 'FLOOR_BASED', '', '', '', NULL, '', NULL, 0)"
            )
            // Also force failure on recovery startup without creating staging: drop units index/corrupt unused page or force failure via hook?
            // Let's write WAL first, keep WAL bytes, then corrupt an unused table rootpage isn't empty — let's use SQLite page corruption on `expenses` rootpage!
            var pageSize = 4096
            var expensesRoot = 0
            raw.rawQuery("PRAGMA page_size", null).use { c -> if (c.moveToFirst()) pageSize = c.getInt(0) }
            raw.rawQuery("SELECT rootpage FROM sqlite_master WHERE type='table' AND name='expenses' LIMIT 1", null).use { c ->
                if (c.moveToFirst()) expensesRoot = c.getInt(0)
            }
            capMain = dbFile.readBytes()
            capWal = walFile.readBytes()
            assertTrue("Expected non-empty WAL before corrupting main page", capWal.isNotEmpty())
            assertTrue(
                "Expected valid expenses root page > 1 within capMain (root=$expensesRoot, pageSize=$pageSize, len=${capMain.size})",
                expensesRoot > 1 && (expensesRoot * pageSize) <= capMain.size
            )
            for (i in (expensesRoot - 1) * pageSize until expensesRoot * pageSize) {
                capMain[i] = 0x7E.toByte()
            }
        }
        dbFile.writeBytes(capMain)
        walFile.writeBytes(capWal)
        assertFalse(AppDatabase.stagingFileFor(context).exists())

        composeTestRule.setContent {
            EmeraldEstateRoot()
        }
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("recovery_share_original_button", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("recovery_export_original_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recovery_share_original_button").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithTag("recovery_export_staging_button", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithTag("recovery_share_staging_button", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Share copy creation merges WAL records safely.
        val vm = DatabaseRecoveryViewModel(context)
        waitUntil { vm.startupState.value is DatabaseStartupState.Failed }
        val shareCopyResult = runBlocking { vm.prepareStagingShareCopy(preferStaging = false) }
        assertTrue(shareCopyResult.isSuccess)
        val shareFile = shareCopyResult.getOrThrow()
        assertTrue(shareFile.exists())
        SQLiteDatabase.openDatabase(shareFile.path, null, SQLiteDatabase.OPEN_READONLY).use { shareRaw ->
            shareRaw.rawQuery(
                "SELECT COUNT(*) FROM `properties` WHERE name = 'عقار WAL للمشاركة'",
                null
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1L, c.getLong(0))
            }
        }
    }

    @Test
    fun `audit 10 - concurrency guard blocks overlapping share or export and never deletes active share files`() {
        seedIncompatibleConflictingDatabase()
        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }

        // Prepare first active share file.
        val firstShare = runBlocking { recoveryVm.prepareStagingShareCopy(preferStaging = true) }.getOrThrow()
        assertTrue(firstShare.exists())

        // Second sequential share file must receive a distinct file AND preserve the first share file in use!
        val secondShare = runBlocking { recoveryVm.prepareStagingShareCopy(preferStaging = true) }.getOrThrow()
        assertNotEquals(firstShare.absolutePath, secondShare.absolutePath)
        assertTrue("Previous active share file must NOT be deleted prematurely", firstShare.exists())
        assertTrue(secondShare.exists())

        // Now start confirmPendingRestore blocked inside promoteRecoveryDatabaseHook to test concurrent lock contention.
        val enteredHook = CountDownLatch(1)
        val releaseHook = CountDownLatch(1)
        AppDatabase.promoteRecoveryDatabaseHook = { _ ->
            enteredHook.countDown()
            releaseHook.await(8, TimeUnit.SECONDS)
        }
        val backupFile = File(context.cacheDir, "concurrent_lock_backup.json")
        backupFile.writeText(BackupManager.encodeToJson(buildValidSnapshot(officeName = "مكتب التزامن")))
        recoveryVm.beginRestoreFromUri(Uri.fromFile(backupFile))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        assertTrue("confirmPendingRestore should reach promotion hook", enteredHook.await(8, TimeUnit.SECONDS))
        assertTrue("UI must report busy while operationLock is held", recoveryVm.recoveryUiState.value.isBusy)

        // Concurrent share & export while locked must fail/be ignored cleanly AND preserve existing share files!
        val concurrentShareResult = runBlocking(Dispatchers.IO) {
            async { recoveryVm.prepareStagingShareCopy(preferStaging = true) }.await()
        }
        assertTrue("Overlapping prepareStagingShareCopy must be rejected while locked", concurrentShareResult.isFailure)

        val blockedExportDest = File(context.cacheDir, "blocked_during_restore.db").apply { delete() }
        recoveryVm.exportPreservedDatabaseToUri(Uri.fromFile(blockedExportDest), preferStaging = true)
        assertFalse("Overlapping export must not run while restore holds lock", blockedExportDest.exists())
        assertTrue(firstShare.exists())
        assertTrue(secondShare.exists())

        releaseHook.countDown()
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Ready }
        assertTrue("Active share files remain intact unless pruned after 24h", firstShare.exists() && secondShare.exists())
    }

    private fun seedRecoverableLegacyStaging(propertyName: String = "عقار الأرشيف الأصلي"): ByteArray {
        runBlocking {
            val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
                .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
                .allowMainThreadQueries()
                .build()
            seedDb.propertyDao().insertProperty(PropertyEntity(name = propertyName, location = "الخبر"))
            seedDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            seedDb.close()
        }
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(AppDatabase.DATABASE_NAME).path,
            null,
            SQLiteDatabase.OPEN_READWRITE
        ).use { raw ->
            raw.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, 'incompatible_legacy_v20_hash')"
            )
        }
        AppDatabase.midTransferFailureHook = { tbl ->
            if (tbl == "properties") throw IllegalStateException("Initial transient lock")
        }
        return byteArrayOf()
    }

    @Test
    fun `hasInitializedInstance synchronizes with initializeAndVerify and closeAndClearCacheForRecovery`() {
        runBlocking {
            val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
                .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
                .allowMainThreadQueries()
                .build()
            seedDb.propertyDao().insertProperty(PropertyEntity(name = "برج التزامن", location = "الرياض"))
            seedDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            seedDb.close()
        }
        AppDatabase.initializeAndVerify(context)
        assertTrue(AppDatabase.hasInitializedInstance())
        assertTrue(AppDatabase.hasVerifiedInstance())

        // Verify hasInitializedInstance uses the exact Companion monitor lock held by initializeAndVerify/closeAndClearCacheForRecovery.
        val enteredLock = CountDownLatch(1)
        val releaseLock = CountDownLatch(1)
        val checkFinished = CountDownLatch(1)
        val holderThread = Thread {
            synchronized(AppDatabase) {
                enteredLock.countDown()
                releaseLock.await(5, TimeUnit.SECONDS)
            }
        }
        val readerThread = Thread {
            assertTrue(enteredLock.await(5, TimeUnit.SECONDS))
            assertTrue(AppDatabase.hasInitializedInstance())
            checkFinished.countDown()
        }
        holderThread.start()
        readerThread.start()
        assertTrue(enteredLock.await(5, TimeUnit.SECONDS))
        assertFalse(
            "hasInitializedInstance must block while AppDatabase companion monitor is held",
            checkFinished.await(150, TimeUnit.MILLISECONDS)
        )
        releaseLock.countDown()
        assertTrue(checkFinished.await(5, TimeUnit.SECONDS))
        holderThread.join(5_000L)
        readerThread.join(5_000L)

        // Concurrent init/close cycles + reader probes must never throw or leave torn verified state.
        val stopReaders = AtomicBoolean(false)
        runBlocking {
            val readers = (1..4).map {
                async(Dispatchers.IO) {
                    while (!stopReaders.get()) {
                        val init = AppDatabase.hasInitializedInstance()
                        val ver = AppDatabase.hasVerifiedInstance()
                        // Both can transition between iterations, so simply verify neither call fails under lock contention.
                        if (init && !ver) {
                            Thread.yield()
                        }
                    }
                }
            }
            repeat(6) {
                AppDatabase.initializeAndVerify(context)
                assertTrue(AppDatabase.hasInitializedInstance())
                AppDatabase.closeAndClearCacheForRecovery()
                assertFalse(AppDatabase.hasInitializedInstance())
                assertFalse(AppDatabase.hasVerifiedInstance())
            }
            stopReaders.set(true)
            readers.awaitAll()
        }
        AppDatabase.initializeAndVerify(context)
        assertTrue(AppDatabase.hasInitializedInstance())
        AppDatabase.closeAndClearCacheForRecovery()
        assertFalse(AppDatabase.hasInitializedInstance())
    }

    @Test
    fun `confirmPendingRestore does not update SettingsDataStore before initializeAndVerify succeeds`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000001000L
        runBlocking {
            settingsStore.completeOnboarding("سالم الأصلي", "مكتب ما قبل الترقية النهائية", true, "3344")
            settingsStore.updateLastBackupMillis(initialBackupMillis)
        }
        seedRecoverableLegacyStaging("عقار قبل التحقق")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        AppDatabase.clearLegacyReconcileHooksForTest()

        var dbWasVerifiedBeforeSettingsTouch = false
        var settingsWereUntouchedWhenVerified = false
        recoveryVm.postPromotionCommitHook = {
            dbWasVerifiedBeforeSettingsTouch =
                AppDatabase.hasInitializedInstance() && AppDatabase.hasVerifiedInstance()
            val currentSettings = runBlocking { settingsStore.settingsFlow.first() }
            settingsWereUntouchedWhenVerified =
                currentSettings.officeName == "مكتب ما قبل الترقية النهائية" &&
                    currentSettings.ownerName == "سالم الأصلي" &&
                    currentSettings.lastBackupMillis == initialBackupMillis
        }

        val restoreCalledAfterVerification = AtomicBoolean(false)
        recoveryVm.restoreSettingsAtomicallyOverride = { store, incomingSettings, commitMillis ->
            assertTrue(
                "AppDatabase.initializeAndVerify must already have succeeded before SettingsDataStore mutation",
                AppDatabase.hasInitializedInstance() && AppDatabase.hasVerifiedInstance()
            )
            val preCommitSettings = store.settingsFlow.first()
            assertEquals("مكتب ما قبل الترقية النهائية", preCommitSettings.officeName)
            assertEquals(initialBackupMillis, preCommitSettings.lastBackupMillis)
            restoreCalledAfterVerification.set(true)
            store.restoreFromBackupAtomically(incomingSettings, commitMillis)
        }

        val backupFile = File(context.cacheDir, "order_check_backup.json")
        backupFile.writeText(
            BackupManager.encodeToJson(
                buildValidSnapshot(officeName = "مكتب بعد التحقق فقط", propertyName = "عقار النسخة المعتمدة")
            )
        )
        recoveryVm.beginRestoreFromUri(Uri.fromFile(backupFile))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Ready }

        assertTrue(dbWasVerifiedBeforeSettingsTouch)
        assertTrue(settingsWereUntouchedWhenVerified)
        assertTrue(restoreCalledAfterVerification.get())
        assertFalse(AppDatabase.hasPendingRestoreTransaction(context))
        val finalSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب بعد التحقق فقط", finalSettings.officeName)
        assertTrue(finalSettings.lastBackupMillis > initialBackupMillis)
    }

    @Test
    fun `atomic settings write failure rolls back DB and attachments cleanly without leaving partial or mixed state`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000002000L
        runBlocking {
            settingsStore.completeOnboarding("خالد الأصلي", "مكتب الأصل المتماسك", true, "6677")
            settingsStore.updateLastBackupMillis(initialBackupMillis)
        }
        seedRecoverableLegacyStaging("عقار التراجع عن الإعدادات")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        recoveryVm.settingsStore = settingsStore
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val stagingFile = AppDatabase.stagingFileFor(context)
        assertTrue(stagingFile.exists())
        val expectedStagingBytes = stagingFile.readBytes()

        AppDatabase.clearLegacyReconcileHooksForTest()
        // Trigger real single-transaction DataStore failure right inside restoreFromBackupAtomically before DataStore commits!
        recoveryVm.postPromotionCommitHook = {
            settingsStore.forceDataStoreWriteErrorForTest = IllegalStateException("Simulated DataStore atomic commit I/O failure")
        }

        val snapshotWithAttachment = buildValidSnapshot(
            officeName = "مكتب فاشل في الإعدادات",
            propertyName = "عقار لن يُعتمد"
        ).let { snap ->
            snap.copy(
                settings = snap.settings.copy(ownerName = "مالك جزئي مرفوض", themeKey = "GOLD", taxRatePercent = 15.0),
                properties = listOf(snap.properties.first().copy(imagePath = "aqar_backup_files/atomic_fail_photo.txt"))
            )
        }
        val zipBackup = File(context.cacheDir, "restore_atomic_settings_fail.zip")
        ZipOutputStream(zipBackup.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_JSON_ENTRY))
            zos.write(BackupManager.encodeToJson(snapshotWithAttachment).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("files/atomic_fail_photo.txt"))
            zos.write("photo-bytes".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        recoveryVm.beginRestoreFromUri(Uri.fromFile(zipBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }

        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)
        assertFalse(AppDatabase.hasInitializedInstance())
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        assertFalse(
            "Promoted attachment directory must be rolled back on atomic DataStore failure",
            File(context.filesDir, "restored_backup_files").walkTopDown().any { it.isFile }
        )

        val rolledBackSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب الأصل المتماسك", rolledBackSettings.officeName)
        assertEquals("خالد الأصلي", rolledBackSettings.ownerName)
        assertEquals("EMERALD_ESTATE", rolledBackSettings.themeKey)
        assertEquals(0.0, rolledBackSettings.taxRatePercent, 0.0001)
        assertEquals(initialBackupMillis, rolledBackSettings.lastBackupMillis)
        assertTrue(runBlocking { settingsStore.verifyAndMigratePin("6677") is PinVerifyOutcome.Unlocked })

        // While forceDataStoreWriteErrorForTest also blocked immediate settings rollback, journal remains ROLLING_BACK and archive remains preserved.
        val archiveRoot = File(context.filesDir, "database_recovery_archive")
        assertTrue(archiveRoot.exists() && archiveRoot.listFiles()?.isNotEmpty() == true)
        assertTrue(AppDatabase.hasPendingRestoreTransaction(context))

        // Clear DataStore write error: 1st retry resolves pending journal (stays Failed to block auto-open), 2nd retry opens original DB cleanly.
        settingsStore.forceDataStoreWriteErrorForTest = null
        recoveryVm.postPromotionCommitHook = null
        recoveryVm.retryDatabaseInitialization()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && !AppDatabase.hasPendingRestoreTransaction(context) }
        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)

        recoveryVm.retryDatabaseInitialization()
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Ready }
        runBlocking {
            val props = AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce()
            assertEquals("عقار التراجع عن الإعدادات", props.single().name)
        }
    }

    @Test
    fun `atomic settings override failure rolls back SettingsDataStore attachments and DB without mixed state`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000003000L
        runBlocking {
            settingsStore.completeOnboarding("فيصل الأصلي", "مكتب قبل التحديث المزدوج", true, "7788")
            settingsStore.updateLastBackupMillis(initialBackupMillis)
        }
        seedRecoverableLegacyStaging("عقار عدم الخلط")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val stagingFile = AppDatabase.stagingFileFor(context)
        assertTrue(stagingFile.exists())
        val expectedStagingBytes = stagingFile.readBytes()

        AppDatabase.clearLegacyReconcileHooksForTest()
        var overrideFired = false
        recoveryVm.restoreSettingsAtomicallyOverride = { _, _, _ ->
            overrideFired = true
            throw IllegalStateException("Simulated atomic settings+timestamp commit failure")
        }

        val snapshotWithAttachment = buildValidSnapshot(
            officeName = "مكتب جديد يجب التراجع عنه",
            propertyName = "عقار مرفقات لن يعتمد"
        ).let { snap ->
            snap.copy(
                settings = snap.settings.copy(ownerName = "مالك جديد مؤقت", themeKey = "GOLD"),
                properties = listOf(snap.properties.first().copy(imagePath = "aqar_backup_files/prop_photo.txt"))
            )
        }
        val zipBackup = File(context.cacheDir, "backup_millis_fail.zip")
        ZipOutputStream(zipBackup.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_JSON_ENTRY))
            zos.write(BackupManager.encodeToJson(snapshotWithAttachment).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("files/prop_photo.txt"))
            zos.write("photo-bytes".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        recoveryVm.beginRestoreFromUri(Uri.fromFile(zipBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }

        assertTrue("Settings override hook must have executed after promotion", overrideFired)
        val archiveRoot = File(context.filesDir, "database_recovery_archive")
        assertTrue(archiveRoot.exists() && archiveRoot.listFiles()?.isNotEmpty() == true)
        assertTrue(recoveryVm.startupState.value is DatabaseStartupState.Failed)
        assertFalse(AppDatabase.hasInitializedInstance())
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        assertFalse(
            "Promoted attachment directory must be rolled back on settings commit failure",
            File(context.filesDir, "restored_backup_files").walkTopDown().any { it.isFile }
        )

        val rolledBackSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب قبل التحديث المزدوج", rolledBackSettings.officeName)
        assertEquals("فيصل الأصلي", rolledBackSettings.ownerName)
        assertEquals("EMERALD_ESTATE", rolledBackSettings.themeKey)
        assertEquals(initialBackupMillis, rolledBackSettings.lastBackupMillis)
        assertTrue(runBlocking { settingsStore.verifyAndMigratePin("7788") is PinVerifyOutcome.Unlocked })

        recoveryVm.restoreSettingsAtomicallyOverride = null
        recoveryVm.retryDatabaseInitialization()
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Ready }
        runBlocking {
            val props = AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce()
            assertEquals("عقار عدم الخلط", props.single().name)
        }
    }

    @Test
    fun `recovery archive and recoverability remain intact across failures at promotion hook post-verification and settings steps`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000004000L
        runBlocking {
            settingsStore.completeOnboarding("سعود الأصلي", "مكتب التعافي الدائم", true, "9911")
            settingsStore.updateLastBackupMillis(initialBackupMillis)
        }
        seedRecoverableLegacyStaging("عقار التعافي المستمر")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val stagingFile = AppDatabase.stagingFileFor(context)
        val expectedStagingBytes = stagingFile.readBytes()
        AppDatabase.clearLegacyReconcileHooksForTest()

        val validBackup = File(context.cacheDir, "multi_fail_recovery.json")
        validBackup.writeText(
            BackupManager.encodeToJson(buildValidSnapshot(officeName = "مكتب محاولات متكررة"))
        )

        // Failure 1: Promotion hook failure
        AppDatabase.promoteRecoveryDatabaseHook = { _ ->
            throw IllegalStateException("Failure step 1: promotion")
        }
        recoveryVm.beginRestoreFromUri(Uri.fromFile(validBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }
        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        assertEquals("مكتب التعافي الدائم", runBlocking { settingsStore.settingsFlow.first() }.officeName)

        // Failure 2: Post-verification hook failure
        AppDatabase.promoteRecoveryDatabaseHook = null
        recoveryVm.postPromotionCommitHook = {
            throw IllegalStateException("Failure step 2: post-verification hook")
        }
        recoveryVm.beginRestoreFromUri(Uri.fromFile(validBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }
        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        assertEquals("مكتب التعافي الدائم", runBlocking { settingsStore.settingsFlow.first() }.officeName)

        // Failure 3: Atomic settings commit failure
        recoveryVm.postPromotionCommitHook = null
        recoveryVm.restoreSettingsAtomicallyOverride = { _, _, _ ->
            throw IllegalStateException("Failure step 3: atomic settings commit")
        }
        recoveryVm.beginRestoreFromUri(Uri.fromFile(validBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }
        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        val afterSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب التعافي الدائم", afterSettings.officeName)
        assertEquals(initialBackupMillis, afterSettings.lastBackupMillis)

        // Finally: Retry still recovers the original archived DB cleanly!
        recoveryVm.restoreSettingsAtomicallyOverride = null
        recoveryVm.retryDatabaseInitialization()
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Ready }
        runBlocking {
            val props = AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce()
            assertEquals("عقار التعافي المستمر", props.single().name)
        }
    }

    @Test
    fun `scenario 1 - process crash after DB promotion and verification before settings blocks external DB access and rolls back on next startup`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000011000L
        runBlocking {
            settingsStore.completeOnboarding("طارق الأصلي", "مكتب قبل الانهيار ١", true, "1470")
            settingsStore.updateLastBackupMillis(initialBackupMillis)
        }
        seedRecoverableLegacyStaging("عقار قبل الانهيار بعد الترقية")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val stagingFile = AppDatabase.stagingFileFor(context)
        val expectedStagingBytes = stagingFile.readBytes()
        AppDatabase.clearLegacyReconcileHooksForTest()

        // Crash right after DB_VERIFIED before SettingsDataStore mutation!
        recoveryVm.stopAfterJournalPhaseForCrashTest = AppDatabase.RestoreTxPhase.DB_VERIFIED

        val crashBackup = buildValidSnapshot(
            officeName = "مكتب لم تُحفظ إعداداته",
            propertyName = "عقار الترقية المنقطعة"
        ).let { snap ->
            snap.copy(
                properties = listOf(snap.properties.first().copy(imagePath = "aqar_backup_files/crashed_img.txt"))
            )
        }
        val zipBackup = File(context.cacheDir, "crash_after_db_verified.zip")
        ZipOutputStream(zipBackup.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_JSON_ENTRY))
            zos.write(BackupManager.encodeToJson(crashBackup).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("files/crashed_img.txt"))
            zos.write("orphaned-bytes".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        recoveryVm.beginRestoreFromUri(Uri.fromFile(zipBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }
        recoveryVm.confirmPendingRestore()
        waitUntil { AppDatabase.hasPendingRestoreTransaction(context) && !recoveryVm.recoveryUiState.value.isBusy }

        // While journal is pending, external callers (Workers/Receivers/MainViewModel) MUST be blocked from accessing the restored DB!
        assertFalse(AppDatabase.hasInitializedInstance())
        val externalAccessBlocked = runCatching { AppDatabase.initializeAndVerify(context) }.isFailure
        assertTrue("External AppDatabase.initializeAndVerify must refuse access while restore tx journal is pending", externalAccessBlocked)

        // Simulate fresh app launch: new DatabaseRecoveryViewModel detects journal, rolls back DB + attachments + staging, and stays in Failed (blocking financial UI).
        val restartedVm = DatabaseRecoveryViewModel(context)
        waitUntil {
            restartedVm.startupState.value is DatabaseStartupState.Failed &&
                !restartedVm.recoveryUiState.value.isBusy &&
                !AppDatabase.hasPendingRestoreTransaction(context)
        }
        assertFalse(AppDatabase.hasInitializedInstance())
        assertTrue("Original staging snapshot must be restored on startup crash recovery", stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        assertFalse(
            "Orphaned attachments from crashed restore must be removed on startup",
            File(context.filesDir, "restored_backup_files").walkTopDown().any { it.isFile }
        )
        val afterCrashSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب قبل الانهيار ١", afterCrashSettings.officeName)
        assertEquals(initialBackupMillis, afterCrashSettings.lastBackupMillis)

        // Explicit retry after resolution recovers the original database cleanly.
        restartedVm.retryDatabaseInitialization()
        waitUntil { restartedVm.startupState.value is DatabaseStartupState.Ready }
        runBlocking {
            val props = AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce()
            assertEquals("عقار قبل الانهيار بعد الترقية", props.single().name)
        }
    }

    @Test
    fun `scenario 2 - process crash after SETTINGS_COMMITTED before completion rolls back all settings DB and attachments on startup`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000022000L
        val richInitialSettings = CompanySettings(
            officeName = "شركة الثقة العقارية",
            ownerName = "بندر التميمي",
            companyPhone = "0509998877",
            companyEmail = "trust@aqar.sa",
            companyAddress = "طريق الملك فهد - الرياض",
            countryCode = "AE",
            currencyCode = "AED",
            currencySymbol = "د.إ",
            crNumber = "CR-998877",
            vatNumber = "VAT-300400500",
            taxRatePercent = 5.0,
            receiptFooterNote = "تذييل السند الأصلي المحفوظ",
            themeKey = "EMERALD_NIGHT",
            themeMode = "DARK",
            languageCode = "en",
            dateFormatPattern = "DD_MM_YYYY",
            numberFormatMode = "ARABIC_EASTERN",
            receiptNumberPrefix = "INV-ORIG",
            receiptNumberPadding = 6,
            receiptShowQrCode = false,
            rentReminderDaysBefore = 7,
            fontScale = 1.12f,
            lastBackupMillis = initialBackupMillis
        )
        runBlocking {
            settingsStore.completeOnboarding("بندر التميمي", "شركة الثقة العقارية", true, "2580")
            settingsStore.restoreFromBackupAtomically(richInitialSettings, initialBackupMillis)
        }
        seedRecoverableLegacyStaging("عقار ما قبل الانهيار بعد الإعدادات")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val stagingFile = AppDatabase.stagingFileFor(context)
        val expectedStagingBytes = stagingFile.readBytes()
        AppDatabase.clearLegacyReconcileHooksForTest()

        // Force simulated process crash right AFTER SETTINGS_COMMITTED journal write!
        recoveryVm.stopAfterJournalPhaseForCrashTest = AppDatabase.RestoreTxPhase.SETTINGS_COMMITTED

        val incomingSnapshot = buildValidSnapshot(
            officeName = "مكتب النسخة المنقطعة",
            propertyName = "عقار النسخة المنقطعة"
        ).let { snap ->
            snap.copy(
                settings = CompanySettings(
                    officeName = "مكتب النسخة المنقطعة",
                    ownerName = "شخص مختلف",
                    countryCode = "OM",
                    currencyCode = "OMR",
                    currencySymbol = "ر.ع",
                    taxRatePercent = 15.0,
                    themeKey = "GOLD",
                    languageCode = "ar",
                    receiptNumberPrefix = "NEW-PFX",
                    receiptShowQrCode = true,
                    rentReminderDaysBefore = 1,
                    fontScale = 0.88f
                ),
                properties = listOf(snap.properties.first().copy(imagePath = "aqar_backup_files/post_settings_crash.png"))
            )
        }
        val zipBackup = File(context.cacheDir, "crash_after_settings.zip")
        ZipOutputStream(zipBackup.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_JSON_ENTRY))
            zos.write(BackupManager.encodeToJson(incomingSnapshot).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("files/post_settings_crash.png"))
            zos.write("crash-img".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        recoveryVm.beginRestoreFromUri(Uri.fromFile(zipBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }
        recoveryVm.confirmPendingRestore()
        waitUntil {
            AppDatabase.hasPendingRestoreTransaction(context) &&
                runCatching { AppDatabase.readRestoreTransactionJournal(context)?.phase }.getOrNull() ==
                AppDatabase.RestoreTxPhase.SETTINGS_COMMITTED &&
                !recoveryVm.recoveryUiState.value.isBusy
        }

        // Verify disk truly held the committed backup settings prior to restart recovery!
        val midCrashSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب النسخة المنقطعة", midCrashSettings.officeName)
        assertEquals("NEW-PFX", midCrashSettings.receiptNumberPrefix)
        assertTrue(midCrashSettings.lastBackupMillis > initialBackupMillis)

        // Fresh startup ViewModel MUST detect SETTINGS_COMMITTED journal and roll back EVERYTHING cleanly!
        val restartedVm = DatabaseRecoveryViewModel(context)
        waitUntil {
            restartedVm.startupState.value is DatabaseStartupState.Failed &&
                !restartedVm.recoveryUiState.value.isBusy &&
                !AppDatabase.hasPendingRestoreTransaction(context)
        }

        val rolledBack = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("شركة الثقة العقارية", rolledBack.officeName)
        assertEquals("بندر التميمي", rolledBack.ownerName)
        assertEquals("AED", rolledBack.currencyCode)
        assertEquals("CR-998877", rolledBack.crNumber)
        assertEquals(5.0, rolledBack.taxRatePercent, 0.0001)
        assertEquals("EMERALD_NIGHT", rolledBack.themeKey)
        assertEquals("DARK", rolledBack.themeMode)
        assertEquals("en", rolledBack.languageCode)
        assertEquals("INV-ORIG", rolledBack.receiptNumberPrefix)
        assertEquals(6, rolledBack.receiptNumberPadding)
        assertFalse(rolledBack.receiptShowQrCode)
        assertEquals(7, rolledBack.rentReminderDaysBefore)
        assertEquals(1.12f, rolledBack.fontScale, 0.001f)
        assertEquals(initialBackupMillis, rolledBack.lastBackupMillis)
        assertTrue(runBlocking { settingsStore.verifyAndMigratePin("2580") is PinVerifyOutcome.Unlocked })
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        assertFalse(File(context.filesDir, "restored_backup_files").walkTopDown().any { it.isFile })

        restartedVm.retryDatabaseInitialization()
        waitUntil { restartedVm.startupState.value is DatabaseStartupState.Ready }
        runBlocking {
            assertEquals("عقار ما قبل الانهيار بعد الإعدادات", AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce().single().name)
        }
    }

    @Test
    fun `scenario 3 - failure reading pre-restore settings snapshot aborts immediately before DB promotion or archive creation`() {
        val settingsStore = SettingsDataStore(context)
        runBlocking {
            settingsStore.completeOnboarding("مالك سليم", "مكتب محمي من القراءة الفاشلة", true, "3690")
        }
        seedRecoverableLegacyStaging("عقار محمي من القراءة الفاشلة")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        recoveryVm.settingsStore = settingsStore
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val stagingFile = AppDatabase.stagingFileFor(context)
        val expectedStagingBytes = stagingFile.readBytes()
        val archiveRoot = File(context.filesDir, "database_recovery_archive")
        assertFalse(archiveRoot.exists() && archiveRoot.listFiles()?.isNotEmpty() == true)

        var dbPromotionHookCalled = false
        AppDatabase.promoteRecoveryDatabaseHook = { _ -> dbPromotionHookCalled = true }
        settingsStore.forceDataStoreReadErrorForTest = IllegalStateException("Corrupted DataStore cannot read snapshot")

        val validBackup = File(context.cacheDir, "read_fail_abort.json")
        validBackup.writeText(BackupManager.encodeToJson(buildValidSnapshot(officeName = "نسخة مرفوضة")))
        recoveryVm.beginRestoreFromUri(Uri.fromFile(validBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }

        assertFalse("Database promotion must NEVER execute if pre-restore settings snapshot read fails", dbPromotionHookCalled)
        assertFalse("Archive must not even be created when Stage 0 snapshot read fails", archiveRoot.exists() && archiveRoot.listFiles()?.isNotEmpty() == true)
        assertFalse(AppDatabase.hasPendingRestoreTransaction(context))
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        settingsStore.forceDataStoreReadErrorForTest = null
        assertEquals("مكتب محمي من القراءة الفاشلة", runBlocking { settingsStore.settingsFlow.first() }.officeName)
    }

    @Test
    fun `scenario 5 - DataStore rollback failure keeps journal and archive intact and startup retries resolution when healthy`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000055000L
        runBlocking {
            settingsStore.completeOnboarding("عادل الأصلي", "مكتب الأرشيف عند فشل التراجع", true, "4545")
            settingsStore.updateLastBackupMillis(initialBackupMillis)
        }
        seedRecoverableLegacyStaging("عقار التعافي بعد فشل تراجع الإعدادات")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        recoveryVm.settingsStore = settingsStore
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val stagingFile = AppDatabase.stagingFileFor(context)
        val expectedStagingBytes = stagingFile.readBytes()
        AppDatabase.clearLegacyReconcileHooksForTest()

        // Forward settings commit succeeds, THEN afterSettingsCommittedHook fails AND DataStore write error causes rollback write to fail too!
        recoveryVm.afterSettingsCommittedHook = {
            settingsStore.forceDataStoreWriteErrorForTest = IllegalStateException("DataStore locked during rollback")
            throw IllegalStateException("Simulated failure right after settings commit")
        }

        val backupFile = File(context.cacheDir, "rollback_settings_fail.json")
        backupFile.writeText(BackupManager.encodeToJson(buildValidSnapshot(officeName = "مكتب يجب استبداله بالتراجع")))
        recoveryVm.beginRestoreFromUri(Uri.fromFile(backupFile))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }

        // Both journal (ROLLING_BACK) and archiveDir MUST remain intact on disk!
        assertTrue("Pending journal must NOT be deleted when settings rollback fails", AppDatabase.hasPendingRestoreTransaction(context))
        assertEquals(
            AppDatabase.RestoreTxPhase.ROLLING_BACK,
            AppDatabase.readRestoreTransactionJournal(context)?.phase
        )
        val archiveRoot = File(context.filesDir, "database_recovery_archive")
        assertTrue("Archive directory must remain preserved when rollback fails", archiveRoot.exists() && archiveRoot.listFiles()?.isNotEmpty() == true)

        // Clear transient DataStore write lock and restart -> pending journal resolves completely!
        settingsStore.forceDataStoreWriteErrorForTest = null
        val restartedVm = DatabaseRecoveryViewModel(context)
        waitUntil {
            restartedVm.startupState.value is DatabaseStartupState.Failed &&
                !restartedVm.recoveryUiState.value.isBusy &&
                !AppDatabase.hasPendingRestoreTransaction(context)
        }

        val recoveredSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب الأرشيف عند فشل التراجع", recoveredSettings.officeName)
        assertEquals("عادل الأصلي", recoveredSettings.ownerName)
        assertEquals(initialBackupMillis, recoveredSettings.lastBackupMillis)
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())

        restartedVm.retryDatabaseInitialization()
        waitUntil { restartedVm.startupState.value is DatabaseStartupState.Ready }
        runBlocking {
            assertEquals("عقار التعافي بعد فشل تراجع الإعدادات", AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce().single().name)
        }
    }

    @Test
    fun `scenario 6 and 7 - DB rollback failures during prepare and promote never delete live DB prematurely and preserve archiveDir`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000066000L
        runBlocking {
            settingsStore.completeOnboarding("نايف الأصلي", "مكتب التراجع الآمن لقاعدة البيانات", true, "8520")
            settingsStore.updateLastBackupMillis(initialBackupMillis)
        }
        seedRecoverableLegacyStaging("عقار سلامة الأرشيف")

        val recoveryVm = DatabaseRecoveryViewModel(context)
        waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val stagingFile = AppDatabase.stagingFileFor(context)
        val expectedStagingBytes = stagingFile.readBytes()
        AppDatabase.clearLegacyReconcileHooksForTest()

        // Scenario 6: Fail inside Phase A (rollbackArchivePrepareHook) AFTER live promoted DB is written!
        var liveDbBytesBeforeRollbackAttempt: ByteArray? = null
        recoveryVm.postPromotionCommitHook = {
            liveDbBytesBeforeRollbackAttempt = dbFile.readBytes()
            AppDatabase.rollbackArchivePrepareHook = { _, _ ->
                throw IllegalStateException("Simulated Phase A archive prepare/verify failure")
            }
            throw IllegalStateException("Trigger rollback")
        }

        val validBackup = File(context.cacheDir, "db_rollback_phase_ab.json")
        validBackup.writeText(BackupManager.encodeToJson(buildValidSnapshot(officeName = "مكتب اختبار Phase AB", propertyName = "عقار الترقية المؤقتة")))
        recoveryVm.beginRestoreFromUri(Uri.fromFile(validBackup))
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }
        recoveryVm.confirmPendingRestore()
        waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.operationError != null }

        // Phase A failure MUST NOT delete live DB before archive preparation completes!
        assertTrue("Live DB must NOT be deleted when Phase A archive verification fails", dbFile.exists())
        assertArrayEquals(liveDbBytesBeforeRollbackAttempt!!, dbFile.readBytes())
        assertTrue("Journal must stay ROLLING_BACK", AppDatabase.hasPendingRestoreTransaction(context))
        val archiveDir = File(AppDatabase.readRestoreTransactionJournal(context)!!.archiveDirPath)
        assertTrue("Archive directory must remain intact on Phase A failure", archiveDir.exists() && archiveDir.listFiles()?.isNotEmpty() == true)

        // Scenario 7: Clear Phase A hook, fail inside Phase B (rollbackArchivePromoteHook), verify archiveDir stays intact, then succeed!
        AppDatabase.rollbackArchivePrepareHook = null
        var promoteHookFired = false
        AppDatabase.rollbackArchivePromoteHook = { dest ->
            if (!promoteHookFired) {
                promoteHookFired = true
                throw IllegalStateException("Simulated Phase B failure promoting ${dest.name}")
            }
        }
        val midVm = DatabaseRecoveryViewModel(context)
        waitUntil { !midVm.recoveryUiState.value.isBusy && midVm.startupState.value is DatabaseStartupState.Failed }
        assertTrue(promoteHookFired)
        assertTrue("Pending journal remains until Phase B succeeds cleanly", AppDatabase.hasPendingRestoreTransaction(context))
        assertTrue("Archive directory must NEVER be deleted on Phase B failure", archiveDir.exists() && archiveDir.listFiles()?.isNotEmpty() == true)

        // Finally clear Phase B hook and retry -> rollback completes, then retry opens original DB cleanly!
        AppDatabase.rollbackArchivePromoteHook = null
        midVm.retryDatabaseInitialization()
        waitUntil { !midVm.recoveryUiState.value.isBusy && !AppDatabase.hasPendingRestoreTransaction(context) }
        assertTrue(stagingFile.exists())
        assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
        assertTrue("Archive directory remains preserved even after successful rollback", archiveDir.exists())

        midVm.retryDatabaseInitialization()
        waitUntil { midVm.startupState.value is DatabaseStartupState.Ready }
        runBlocking {
            assertEquals("عقار سلامة الأرشيف", AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce().single().name)
        }
    }

    @Test
    fun `scenario 8 - coroutine CancellationException at every post-promotion stage rolls back cleanly and releases locks`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000088000L
        val stageNames = listOf("afterDbPromoted", "afterAttachmentsPromoted", "postPromotionCommit", "afterSettingsCommitted")

        for ((idx, stageName) in stageNames.withIndex()) {
            cleanupAll()
            runBlocking {
                settingsStore.completeOnboarding("سلمان الأصلي $idx", "مكتب الإلغاء $idx", true, "1212")
                settingsStore.updateLastBackupMillis(initialBackupMillis)
            }
            seedRecoverableLegacyStaging("عقار قبل الإلغاء $idx")

            val recoveryVm = DatabaseRecoveryViewModel(context)
            recoveryVm.settingsStore = settingsStore
            waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Failed }
            val stagingFile = AppDatabase.stagingFileFor(context)
            val expectedStagingBytes = stagingFile.readBytes()
            AppDatabase.clearLegacyReconcileHooksForTest()

            var cancelHookFired = false
            when (stageName) {
                "afterDbPromoted" -> recoveryVm.afterDbPromotedHook = {
                    cancelHookFired = true
                    recoveryVm.activeRestoreJobForTest?.cancel()
                }
                "afterAttachmentsPromoted" -> recoveryVm.afterAttachmentsPromotedHook = {
                    cancelHookFired = true
                    recoveryVm.activeRestoreJobForTest?.cancel()
                }
                "postPromotionCommit" -> recoveryVm.postPromotionCommitHook = {
                    cancelHookFired = true
                    recoveryVm.activeRestoreJobForTest?.cancel()
                }
                "afterSettingsCommitted" -> recoveryVm.afterSettingsCommittedHook = {
                    cancelHookFired = true
                    recoveryVm.activeRestoreJobForTest?.cancel()
                }
            }

            val snapWithAttachment = buildValidSnapshot(
                officeName = "مكتب ملغى $idx",
                propertyName = "عقار ملغى $idx"
            ).let { snap ->
                snap.copy(
                    properties = listOf(snap.properties.first().copy(imagePath = "aqar_backup_files/cancel_$idx.txt"))
                )
            }
            val zipBackup = File(context.cacheDir, "cancel_stage_$idx.zip")
            ZipOutputStream(zipBackup.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry(BackupManager.BACKUP_JSON_ENTRY))
                zos.write(BackupManager.encodeToJson(snapWithAttachment).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("files/cancel_$idx.txt"))
                zos.write("cancel-img-$idx".toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            recoveryVm.beginRestoreFromUri(Uri.fromFile(zipBackup))
            waitUntil { !recoveryVm.recoveryUiState.value.isBusy && recoveryVm.recoveryUiState.value.pendingRestoreInspection != null }

            recoveryVm.confirmPendingRestore()
            waitUntil {
                val job = recoveryVm.activeRestoreJobForTest
                job != null && job.isCompleted && !recoveryVm.recoveryUiState.value.isBusy
            }

            assertTrue("Cancellation hook for $stageName must have fired", cancelHookFired)
            val archiveRoot = File(context.filesDir, "database_recovery_archive")
            assertTrue("Archive directory must be preserved after cancellation at $stageName", archiveRoot.exists() && archiveRoot.listFiles()?.isNotEmpty() == true)

            // Clear hooks and verify full NonCancellable rollback + lock release!
            recoveryVm.afterDbPromotedHook = null
            recoveryVm.afterAttachmentsPromotedHook = null
            recoveryVm.postPromotionCommitHook = null
            recoveryVm.afterSettingsCommittedHook = null

            assertTrue("Startup state must remain Failed on cancellation at $stageName", recoveryVm.startupState.value is DatabaseStartupState.Failed)
            assertFalse("Journal must be cleared after clean NonCancellable rollback at $stageName", AppDatabase.hasPendingRestoreTransaction(context))
            assertTrue("Original staging snapshot must be restored at $stageName", stagingFile.exists())
            assertArrayEquals(expectedStagingBytes, stagingFile.readBytes())
            assertFalse(
                "Attachments must be deleted on cancellation at $stageName",
                File(context.filesDir, "restored_backup_files").walkTopDown().any { it.isFile }
            )
            val s = runBlocking { settingsStore.settingsFlow.first() }
            assertEquals("مكتب الإلغاء $idx", s.officeName)
            assertEquals(initialBackupMillis, s.lastBackupMillis)

            // Verify operationLock was released by recovering via Retry!
            recoveryVm.retryDatabaseInitialization()
            waitUntil { recoveryVm.startupState.value is DatabaseStartupState.Ready }
            runBlocking {
                assertEquals("عقار قبل الإلغاء $idx", AppDatabase.getInstance(context).propertyDao().getAllPropertiesOnce().single().name)
            }
        }
    }

    @Test
    fun `scenario 9 - repeated interrupted crash recovery preserves all financial legal records attachments and settings`() {
        val settingsStore = SettingsDataStore(context)
        val initialBackupMillis = 1700000099000L
        val richSettings = CompanySettings(
            officeName = "مكتب الثبات الشامل",
            ownerName = "وليد الحربي",
            companyPhone = "0554433221",
            countryCode = "SA",
            currencyCode = "SAR",
            currencySymbol = "ر.س",
            taxRatePercent = 15.0,
            receiptNumberPrefix = "AQ-LEGAL",
            receiptNumberPadding = 5,
            languageCode = "ar",
            themeKey = "EMERALD_ESTATE",
            lastBackupMillis = initialBackupMillis
        )
        runBlocking {
            settingsStore.completeOnboarding("وليد الحربي", "مكتب الثبات الشامل", true, "9090")
            settingsStore.restoreFromBackupAtomically(richSettings, initialBackupMillis)
        }

        val backupSnap = buildValidSnapshot(officeName = "نسخة منقطعة متكررة", propertyName = "عقار مؤقت")
            .let { s ->
                s.copy(
                    settings = s.settings.copy(receiptNumberPrefix = "BROKEN", taxRatePercent = 99.0),
                    properties = listOf(s.properties.first().copy(imagePath = "aqar_backup_files/repeated_crash.txt"))
                )
            }
        val zipFile = File(context.cacheDir, "repeated_crash_backup.zip")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_JSON_ENTRY))
            zos.write(BackupManager.encodeToJson(backupSnap).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("files/repeated_crash.txt"))
            zos.write("tmp".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        var rollbackFailures = 0

        // Seed comprehensive pre-restore DB containing PropertyEntity, UnitEntity, TenantEntity, PaymentEntity, LegalActionEntity!
        runBlocking {
            val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
                .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
                .allowMainThreadQueries()
                .build()
            val now = 1765000000000L
            val propId = seedDb.propertyDao().insertProperty(
                PropertyEntity(name = "مجمع البيانات المالية الكاملة", location = "جدة", floorsCount = 3, expectedUnitsCount = 6, createdAt = now)
            )
            val unitId = seedDb.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "B-204", floor = "الثاني", status = UnitStatus.OCCUPIED.name, rentAmount = 36000.0, rentBasis = RentBasis.ANNUAL.name)
            )
            val tenantId = seedDb.tenantDao().insertTenant(
                TenantEntity(
                    fullName = "عبدالله الزهراني",
                    primaryPhone = "0567788990",
                    unitId = unitId,
                    propertyId = propId,
                    leaseStartMillis = now - 86_400_000L * 30,
                    leaseEndMillis = now + 86_400_000L * 335,
                    rentAmount = 36000.0,
                    paymentCycle = PaymentCycle.QUARTERLY.name,
                    isActive = true,
                    createdAt = now
                )
            )
            seedDb.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-SAFE-901",
                    tenantId = tenantId,
                    tenantNameSnapshot = "عبدالله الزهراني",
                    propertyId = propId,
                    propertyNameSnapshot = "مجمع البيانات المالية الكاملة",
                    unitId = unitId,
                    unitNumberSnapshot = "B-204",
                    category = PaymentCategory.RENT.name,
                    amount = 9000.0,
                    dueDateMillis = now,
                    status = PaymentStatus.PAID.name,
                    paidDateMillis = now,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    createdAt = now
                )
            )
            seedDb.legalActionDao().insertLegalAction(
                LegalActionEntity(
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    unitNumberSnapshot = "B-204",
                    propertyNameSnapshot = "مجمع البيانات المالية الكاملة",
                    actionType = LegalActionType.ENFORCEMENT_REQUEST.name,
                    title = "مطالبة تنفيذ إيجار",
                    caseOrRequestNumber = "NJZ-445566",
                    claimedAmount = 9000.0,
                    status = LegalActionStatus.IN_PROGRESS.name,
                    actionDateMillis = now,
                    createdAt = now,
                    updatedAt = now
                )
            )
            seedDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            seedDb.close()
        }
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(AppDatabase.DATABASE_NAME).path,
            null,
            SQLiteDatabase.OPEN_READWRITE
        ).use { raw ->
            raw.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, 'incompatible_legacy_v20_hash')")
        }
        AppDatabase.midTransferFailureHook = { tbl ->
            if (tbl == "properties") throw IllegalStateException("Transient migration interrupt")
        }

        val secondVm = DatabaseRecoveryViewModel(context)
        waitUntil { secondVm.startupState.value is DatabaseStartupState.Failed }
        AppDatabase.clearLegacyReconcileHooksForTest()
        secondVm.stopAfterJournalPhaseForCrashTest = AppDatabase.RestoreTxPhase.SETTINGS_COMMITTED
        secondVm.beginRestoreFromUri(Uri.fromFile(zipFile))
        waitUntil { !secondVm.recoveryUiState.value.isBusy && secondVm.recoveryUiState.value.pendingRestoreInspection != null }
        secondVm.confirmPendingRestore()
        waitUntil { AppDatabase.hasPendingRestoreTransaction(context) && !secondVm.recoveryUiState.value.isBusy }
        secondVm.stopAfterJournalPhaseForCrashTest = null

        // Now interrupt crash recovery twice!
        secondVm.crashRecoveryRollbackHook = { phase ->
            rollbackFailures++
            if (rollbackFailures <= 2) {
                throw IllegalStateException("Simulated crash #$rollbackFailures during recovery phase=$phase")
            }
        }
        // Recovery attempt 1 (fails)
        secondVm.retryDatabaseInitialization()
        waitUntil { !secondVm.recoveryUiState.value.isBusy && rollbackFailures == 1 }
        assertTrue(AppDatabase.hasPendingRestoreTransaction(context))
        assertEquals(AppDatabase.RestoreTxPhase.ROLLING_BACK, AppDatabase.readRestoreTransactionJournal(context)?.phase)

        // Recovery attempt 2 (fails)
        secondVm.retryDatabaseInitialization()
        waitUntil { !secondVm.recoveryUiState.value.isBusy && rollbackFailures == 2 }
        assertTrue(AppDatabase.hasPendingRestoreTransaction(context))

        // Recovery attempt 3 (succeeds -> resolves journal & lands on Failed so user explicitly retries to open)
        secondVm.retryDatabaseInitialization()
        waitUntil { !secondVm.recoveryUiState.value.isBusy && rollbackFailures == 3 && !AppDatabase.hasPendingRestoreTransaction(context) }
        assertTrue(secondVm.startupState.value is DatabaseStartupState.Failed)

        // Attempt 4 opens verified recovered DB!
        secondVm.retryDatabaseInitialization()
        waitUntil { secondVm.startupState.value is DatabaseStartupState.Ready }

        // Verify ALL financial, legal, attachment-free, and settings records remained completely intact!
        val finalSettings = runBlocking { settingsStore.settingsFlow.first() }
        assertEquals("مكتب الثبات الشامل", finalSettings.officeName)
        assertEquals("وليد الحربي", finalSettings.ownerName)
        assertEquals(15.0, finalSettings.taxRatePercent, 0.0001)
        assertEquals("AQ-LEGAL", finalSettings.receiptNumberPrefix)
        assertEquals(5, finalSettings.receiptNumberPadding)
        assertEquals(initialBackupMillis, finalSettings.lastBackupMillis)
        assertFalse(File(context.filesDir, "restored_backup_files").walkTopDown().any { it.isFile })

        runBlocking {
            val db = AppDatabase.getInstance(context)
            assertEquals("مجمع البيانات المالية الكاملة", db.propertyDao().getAllPropertiesOnce().single().name)
            assertEquals("B-204", db.unitDao().getAllUnitsOnce().single().unitNumber)
            assertEquals("عبدالله الزهراني", db.tenantDao().getAllTenantsOnce().single().fullName)
            val payment = db.paymentDao().getAllPaymentsOnce().single()
            assertEquals("REC-SAFE-901", payment.receiptNumber)
            assertEquals(9000.0, payment.amount, 0.001)
            val legal = db.legalActionDao().getAllLegalActionsOnce().single()
            assertEquals("NJZ-445566", legal.caseOrRequestNumber)
            assertEquals(9000.0, legal.claimedAmount, 0.001)
        }
    }
}
