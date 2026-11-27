package com.example

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.Migration13To14Executor
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.RentBasis
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.LegacyScheduleReconciler
import com.example.domain.payments.RiyadhDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3MigrationTest {

    private lateinit var context: Application
    private val createdDbNames = mutableListOf<String>()

    private fun dateMillis(year: Int, month: Int, day: Int): Long {
        return RiyadhDate(year, month, day).toStartOfDayMillis()
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Migration13To14Executor.midMigrationFailureHook = null
        Migration13To14Executor.overrideTodayForTest = null
        AppDatabase.resetInstanceForTest()
    }

    @After
    fun tearDown() {
        Migration13To14Executor.midMigrationFailureHook = null
        Migration13To14Executor.overrideTodayForTest = null
        AppDatabase.resetInstanceForTest()
        createdDbNames.forEach { context.deleteDatabase(it) }
        createdDbNames.clear()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    private fun nextDbName(prefix: String): String {
        val name = "${prefix}_${System.nanoTime()}.db"
        createdDbNames.add(name)
        return name
    }

    private fun createAuthenticV13Database(
        dbName: String,
        seedBlock: (SupportSQLiteDatabase) -> Unit
    ) {
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(13) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `properties` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `location` TEXT NOT NULL, `propertyType` TEXT NOT NULL, `floorsCount` INTEGER NOT NULL, `expectedUnitsCount` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `imagePath` TEXT NOT NULL, `cardColorKey` TEXT NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceKey` TEXT, `sourceContentHash` TEXT NOT NULL, `lastSyncedAtMillis` INTEGER, `isManuallyEdited` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_properties_sourceSystem_sourceKey` ON `properties` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `units` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `propertyId` INTEGER NOT NULL, `unitNumber` TEXT NOT NULL, `floor` TEXT NOT NULL, `status` TEXT NOT NULL, `rentAmount` REAL NOT NULL, `rentBasis` TEXT NOT NULL, `notes` TEXT NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceKey` TEXT, `sourceContentHash` TEXT NOT NULL, `lastSyncedAtMillis` INTEGER, `isManuallyEdited` INTEGER NOT NULL, FOREIGN KEY(`propertyId`) REFERENCES `properties`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_units_propertyId` ON `units` (`propertyId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_units_sourceSystem_sourceKey` ON `units` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `tenants` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fullName` TEXT NOT NULL, `primaryPhone` TEXT NOT NULL, `secondaryPhone` TEXT NOT NULL, `nationalIdNumber` TEXT NOT NULL, `unitId` INTEGER, `propertyId` INTEGER, `leaseStartMillis` INTEGER NOT NULL, `leaseEndMillis` INTEGER NOT NULL, `rentAmount` REAL NOT NULL, `paymentCycle` TEXT NOT NULL, `brokerageFee` REAL NOT NULL, `earlyCancellationFee` REAL NOT NULL, `securityDeposit` REAL NOT NULL, `birthDateMillis` INTEGER, `idDocumentPath` TEXT NOT NULL, `contractDocumentPath` TEXT NOT NULL, `contractDocumentMime` TEXT NOT NULL, `isActive` INTEGER NOT NULL, `notes` TEXT NOT NULL, `evictionReason` TEXT NOT NULL, `evictedAtMillis` INTEGER, `extraDocumentsJoined` TEXT NOT NULL, `ejarContractNumber` TEXT NOT NULL, `hasAc` INTEGER NOT NULL, `includesElectricity` INTEGER NOT NULL, `electricityMeterNumber` TEXT NOT NULL, `includesWater` INTEGER NOT NULL, `waterMeterNumber` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceKey` TEXT, `sourceContentHash` TEXT NOT NULL, `lastSyncedAtMillis` INTEGER, `isManuallyEdited` INTEGER NOT NULL, FOREIGN KEY(`unitId`) REFERENCES `units`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tenants_unitId` ON `tenants` (`unitId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tenants_sourceSystem_sourceKey` ON `tenants` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_schedules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tenantId` INTEGER NOT NULL, `dueDateMillis` INTEGER NOT NULL, `amount` REAL NOT NULL, `label` TEXT NOT NULL, FOREIGN KEY(`tenantId`) REFERENCES `tenants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_schedules_tenantId` ON `custom_schedules` (`tenantId`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `receiptNumber` TEXT NOT NULL, `tenantId` INTEGER, `tenantNameSnapshot` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `category` TEXT NOT NULL, `amount` REAL NOT NULL, `dueDateMillis` INTEGER NOT NULL, `paidDateMillis` INTEGER, `status` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceKey` TEXT, `sourceContentHash` TEXT NOT NULL, `lastSyncedAtMillis` INTEGER, `isManuallyEdited` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_tenantId` ON `payments` (`tenantId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_unitId` ON `payments` (`unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_propertyId` ON `payments` (`propertyId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payments_sourceSystem_sourceKey` ON `payments` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `amount` REAL NOT NULL, `dateMillis` INTEGER NOT NULL, `vendorName` TEXT NOT NULL, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceKey` TEXT, `sourceContentHash` TEXT NOT NULL, `lastSyncedAtMillis` INTEGER, `isManuallyEdited` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_propertyId` ON `expenses` (`propertyId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_unitId` ON `expenses` (`unitId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_expenses_sourceSystem_sourceKey` ON `expenses` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `marketing_offers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `rentAmount` REAL NOT NULL, `offerMessage` TEXT NOT NULL, `photoPathsJoined` TEXT NOT NULL, `videoPath` TEXT NOT NULL, `orderedMediaPathsJoined` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `marketing_leads` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fullName` TEXT NOT NULL, `primaryPhone` TEXT NOT NULL, `secondaryPhone` TEXT NOT NULL, `nationalIdNumber` TEXT NOT NULL, `birthDateMillis` INTEGER, `idDocumentPath` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `desiredUnitIdsJoined` TEXT NOT NULL, `proposedRentAmount` REAL NOT NULL, `paymentCycle` TEXT NOT NULL, `customScheduleNote` TEXT NOT NULL, `brokerageFee` REAL NOT NULL, `securityDeposit` REAL NOT NULL, `earlyCancellationFee` REAL NOT NULL, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `convertedTenantId` INTEGER, `convertedUnitId` INTEGER, `convertedUnitNumberSnapshot` TEXT NOT NULL, `convertedPropertyNameSnapshot` TEXT NOT NULL, `approvedAtMillis` INTEGER, `approvalNote` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_marketing_leads_propertyId` ON `marketing_leads` (`propertyId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_marketing_leads_unitId` ON `marketing_leads` (`unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_marketing_leads_convertedTenantId` ON `marketing_leads` (`convertedTenantId`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `task_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `dueDateMillis` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceKey` TEXT, `sourceContentHash` TEXT NOT NULL, `lastSyncedAtMillis` INTEGER, `isManuallyEdited` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_task_events_sourceSystem_sourceKey` ON `task_events` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `communication_templates` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `body` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `user_accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fullName` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL, `role` TEXT NOT NULL, `pinCode` TEXT NOT NULL, `isCurrent` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `notification_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dedupKey` TEXT NOT NULL, `notificationId` INTEGER NOT NULL, `category` TEXT NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `targetRoute` TEXT NOT NULL, `targetEntityId` INTEGER, `triggerAtMillis` INTEGER NOT NULL, `deliveredAtMillis` INTEGER NOT NULL, `isRead` INTEGER NOT NULL, `isDismissed` INTEGER NOT NULL, `systemDelivered` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notification_logs_dedupKey` ON `notification_logs` (`dedupKey`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_logs_category` ON `notification_logs` (`category`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `lease_groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `propertyId` INTEGER, `title` TEXT NOT NULL, `rentAmount` REAL NOT NULL, `currencyCode` TEXT NOT NULL, `paymentCycle` TEXT NOT NULL, `dueDayOfMonth` INTEGER, `dueMonthOfYear` INTEGER, `reminderHour` INTEGER, `reminderMinute` INTEGER, `notes` TEXT NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceBatchId` INTEGER, `createdAt` INTEGER NOT NULL, `sourceKey` TEXT, `sourceContentHash` TEXT NOT NULL, `lastSyncedAtMillis` INTEGER, `isManuallyEdited` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lease_groups_propertyId` ON `lease_groups` (`propertyId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lease_groups_sourceBatchId` ON `lease_groups` (`sourceBatchId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_lease_groups_sourceSystem_sourceKey` ON `lease_groups` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `lease_group_units` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `leaseGroupId` INTEGER NOT NULL, `unitId` INTEGER NOT NULL, FOREIGN KEY(`leaseGroupId`) REFERENCES `lease_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`unitId`) REFERENCES `units`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_lease_group_units_leaseGroupId_unitId` ON `lease_group_units` (`leaseGroupId`, `unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lease_group_units_unitId` ON `lease_group_units` (`unitId`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `person_unit_roles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tenantId` INTEGER NOT NULL, `unitId` INTEGER, `leaseGroupId` INTEGER, `role` TEXT NOT NULL, `isPrimaryContact` INTEGER NOT NULL, `whatsappLink` TEXT NOT NULL, `phoneOverride` TEXT NOT NULL, `notes` TEXT NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `sourceKey` TEXT, FOREIGN KEY(`tenantId`) REFERENCES `tenants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`unitId`) REFERENCES `units`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_person_unit_roles_tenantId` ON `person_unit_roles` (`tenantId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_person_unit_roles_unitId` ON `person_unit_roles` (`unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_person_unit_roles_leaseGroupId` ON `person_unit_roles` (`leaseGroupId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_person_unit_roles_sourceSystem_sourceKey` ON `person_unit_roles` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `imported_attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `propertyId` INTEGER, `unitId` INTEGER, `tenantId` INTEGER, `leaseGroupId` INTEGER, `fileName` TEXT NOT NULL, `localPath` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `category` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `validationStatus` TEXT NOT NULL, `failureReason` TEXT NOT NULL, `externalUrl` TEXT NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceAttachmentId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `sourceKey` TEXT)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_tenantId` ON `imported_attachments` (`tenantId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_unitId` ON `imported_attachments` (`unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_propertyId` ON `imported_attachments` (`propertyId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_leaseGroupId` ON `imported_attachments` (`leaseGroupId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_sha256` ON `imported_attachments` (`sha256`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_sourceAttachmentId` ON `imported_attachments` (`sourceAttachmentId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_imported_attachments_sourceSystem_sourceKey` ON `imported_attachments` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `import_batches` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceSystem` TEXT NOT NULL, `accountEmail` TEXT NOT NULL, `accountName` TEXT NOT NULL, `status` TEXT NOT NULL, `totalItems` INTEGER NOT NULL, `processedItems` INTEGER NOT NULL, `importedProperties` INTEGER NOT NULL, `importedUnits` INTEGER NOT NULL, `importedTenants` INTEGER NOT NULL, `importedLeaseGroups` INTEGER NOT NULL, `importedPayments` INTEGER NOT NULL, `importedAttachments` INTEGER NOT NULL, `skippedDuplicates` INTEGER NOT NULL, `needsReviewCount` INTEGER NOT NULL, `failedFilesCount` INTEGER NOT NULL, `rawSnapshotJson` TEXT NOT NULL, `checkpointJson` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `import_item_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `batchId` INTEGER NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceKey` TEXT NOT NULL, `contentHash` TEXT NOT NULL, `entityType` TEXT NOT NULL, `targetEntityId` INTEGER, `status` TEXT NOT NULL, `message` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`batchId`) REFERENCES `import_batches`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_item_logs_batchId` ON `import_item_logs` (`batchId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_import_item_logs_sourceSystem_sourceKey` ON `import_item_logs` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `form_drafts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `draftUuid` TEXT NOT NULL, `formType` TEXT NOT NULL, `targetRecordId` INTEGER, `status` TEXT NOT NULL, `displayTitle` TEXT NOT NULL, `summarySubtitle` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `customFieldsJson` TEXT NOT NULL, `relationsJson` TEXT NOT NULL, `attachmentsJson` TEXT NOT NULL, `currentSectionIndex` INTEGER NOT NULL, `lastFocusedFieldKey` TEXT NOT NULL, `schemaVersion` INTEGER NOT NULL, `convertedEntityId` INTEGER, `approvedAtMillis` INTEGER, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_form_drafts_draftUuid` ON `form_drafts` (`draftUuid`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_form_drafts_formType_status` ON `form_drafts` (`formType`, `status`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
                        db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V13_IDENTITY_HASH}')")

                        seedBlock(db)
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    private fun verifyIntegrityAndForeignKeys(db: SupportSQLiteDatabase) {
        db.query("PRAGMA integrity_check").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("ok", c.getString(0).lowercase())
        }
        db.query("PRAGMA foreign_key_check").use { c ->
            assertFalse("Foreign key violation detected", c.moveToFirst())
        }
    }

    @Test
    fun `migration 13 to 14 atomic rollback leaves v13 untouched on mid-migration failure and succeeds on retry`() = runBlocking {
        val dbName = AppDatabase.DATABASE_NAME
        context.deleteDatabase(dbName)
        AppDatabase.resetInstanceForTest()

        val startMs = dateMillis(2026, 1, 1)
        val endMs = dateMillis(2026, 7, 1) // 6 monthly periods for active lease when today = 2026-03-15
        createAuthenticV13Database(dbName) { db ->
            db.execSQL("INSERT INTO properties VALUES (1, 'برج السعادة', 'الرياض', 'APARTMENT_BUILDING', 3, 6, '', 1700000000000, '', 'SAGE', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO units VALUES (10, 1, '101', 'الأول', 'OCCUPIED', 2500.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO tenants VALUES (100, 'أحمد الشهري', '0501112233', '', '1010101010', 10, 1, $startMs, $endMs, 2500.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 1, '', '', NULL, '', '', 0, 0, '', 0, '', $startMs, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (500, 'REC-500', 100, 'أحمد الشهري', 1, 'برج السعادة', 10, '101', 'RENT', 2500.0, $startMs, $startMs, 'PAID', 'BANK_TRANSFER', 'الشهر الأول', $startMs, '', '', '', NULL, '', NULL, 0)")
        }

        Migration13To14Executor.overrideTodayForTest = RiyadhDate(2026, 3, 15)
        Migration13To14Executor.midMigrationFailureHook = {
            throw IllegalStateException("Simulated disk full crash during MIGRATION_13_14")
        }

        // 1. Trigger AppDatabase.getInstance(context) which runs MIGRATION_13_14 via Room
        var failureCaught = false
        try {
            val brokenDb = AppDatabase.getInstance(context)
            brokenDb.openHelper.writableDatabase
            fail("Expected simulated mid-migration failure")
        } catch (e: Throwable) {
            failureCaught = true
        }
        assertTrue(failureCaught)
        AppDatabase.resetInstanceForTest()

        // 2. Inspect disk SQLite directly to verify 100% atomic rollback to v13
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(dbName).path,
            null,
            SQLiteDatabase.OPEN_READONLY
        ).use { raw ->
            assertEquals(13, raw.version)
            raw.rawQuery("SELECT identity_hash FROM room_master_table WHERE id = 42", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(AppDatabase.EXPECTED_V13_IDENTITY_HASH, c.getString(0))
            }
            val tables = mutableSetOf<String>()
            raw.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                while (c.moveToNext()) tables.add(c.getString(0))
            }
            assertFalse(tables.contains("payment_schedules"))
            assertFalse(tables.contains("scheduled_installments"))
            assertFalse(tables.contains("payment_collection_transactions"))
            assertFalse(tables.contains("contract_schedule_audit_logs"))

            val payCount = raw.rawQuery("SELECT COUNT(*) FROM payments", null).use { c -> c.moveToFirst(); c.getInt(0) }
            val tenantCount = raw.rawQuery("SELECT COUNT(*) FROM tenants", null).use { c -> c.moveToFirst(); c.getInt(0) }
            assertEquals(1, payCount)
            assertEquals(1, tenantCount)
        }

        // 3. Clear crash hook and retry authentic Room MIGRATION_13_14
        Migration13To14Executor.midMigrationFailureHook = null
        val migratedDb = AppDatabase.getInstance(context)
        val sqlDb = migratedDb.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(sqlDb)

        val currentHash = sqlDb.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
            assertTrue(c.moveToFirst())
            c.getString(0)
        }
        println("VERIFIED_V20_IDENTITY_HASH=$currentHash")
        assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, currentHash)

        // Legacy tables 100% preserved
        assertEquals(1, migratedDb.paymentDao().getAllPaymentsOnce().size)
        assertEquals("REC-500", migratedDb.paymentDao().getAllPaymentsOnce().first().receiptNumber)

        // Active monthly 6-period contract with 1 legacy payment backfills 5 remaining periods = 6 installments total
        val installments = migratedDb.scheduledInstallmentDao().getAllInstallmentsOnce()
        val collections = migratedDb.paymentCollectionDao().getAllCollectionsOnce()
        assertEquals(6, installments.size)
        assertEquals(1, installments.count { it.originType == InstallmentOriginType.LEGACY_PAYMENT.name && it.status == InstallmentStatus.PAID.name })
        assertEquals(5, installments.count { it.originType == InstallmentOriginType.MIGRATION_BACKFILL.name && it.approvalState == InstallmentApprovalState.CONFIRMED.name })
        assertEquals(1, collections.size)
        assertEquals("REC-500", collections.first().receiptNumber)
    }

    @Test
    fun `migration 13 to 14 protects edge cases sqlite triggers partial single rows and unallocated receipts`() = runBlocking {
        val dbName = nextDbName("phase3_edge_cases")
        Migration13To14Executor.overrideTodayForTest = RiyadhDate(2026, 6, 15)

        val jan1 = dateMillis(2026, 1, 1)
        val feb1 = dateMillis(2026, 2, 1)
        val mar1 = dateMillis(2026, 3, 1)
        val apr1 = dateMillis(2026, 4, 1)
        val jul1 = dateMillis(2026, 7, 1)
        val jan1_27 = dateMillis(2027, 1, 1)

        createAuthenticV13Database(dbName) { db ->
            db.execSQL("INSERT INTO properties VALUES (1, 'مجمع الأفق', 'الرياض', 'MIXED', 2, 6, '', $jan1, '', 'DEFAULT', '', '', NULL, '', NULL, 0)")

            // Unit 11: ANNUAL 36,000 unit rent vs MONTHLY 36,000 tenant rent -> trap guard
            db.execSQL("INSERT INTO units VALUES (11, 1, '101', 'الأول', 'OCCUPIED', 36000.0, 'ANNUAL', '', '', '', '', NULL, '', NULL, 0)")
            // Unit 12: MONTHLY 3,000 -> proven periodic rate (used for partial 1,000 + unpaid rules)
            db.execSQL("INSERT INTO units VALUES (12, 1, '102', 'الأول', 'OCCUPIED', 3000.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
            // Unit 13: Evicted contract + contact person
            db.execSQL("INSERT INTO units VALUES (13, 1, '103', 'الأول', 'VACANT', 2000.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
            // Unit 14: ADVANCE payment trap
            db.execSQL("INSERT INTO units VALUES (14, 1, '104', 'الأول', 'OCCUPIED', 2500.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")

            // Tenant 201: Annual trap (UI copied 36,000 into MONTHLY tenant; tenant paid 3,000 Jan)
            db.execSQL("INSERT INTO tenants VALUES (201, 'سعد السبيعي', '0501000201', '', '', 11, 1, $jan1, $jan1_27, 36000.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 1, '', '', NULL, '', '', 0, 0, '', 0, '', $jan1, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (301, 'REC-TRAP', 201, 'سعد السبيعي', 1, 'مجمع الأفق', 11, '101', 'RENT', 3000.0, $jan1, $jan1, 'PAID', 'CASH', '', $jan1, '', '', '', NULL, '', NULL, 0)")

            // Tenant 202: Proven 3,000/mo lease with:
            //   Jan: PAID 1,000 (partial!) -> must become SINGLE row (expected=300,000, collected=100,000, PARTIALLY_PAID)
            //   Feb: PENDING 1,500 (differs from 3,000) -> PENDING_REVIEW with contractReferenceExpectedHalalas=300,000
            //   Mar: TWO competing PENDING rows (3,000 & 3,000) -> both kept as PENDING_REVIEW
            db.execSQL("INSERT INTO tenants VALUES (202, 'ناصر القحطاني', '0501000202', '', '', 12, 1, $jan1, $apr1, 3000.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 1, '', '', NULL, '', '', 0, 0, '', 0, '', $jan1, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (302, 'REC-DUP', 202, 'ناصر القحطاني', 1, 'مجمع الأفق', 12, '102', 'RENT', 1000.0, $jan1, $jan1, 'PAID', 'MADA', '', $jan1, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (303, '', 202, 'ناصر القحطاني', 1, 'مجمع الأفق', 12, '102', 'RENT', 1500.0, $feb1, NULL, 'PENDING', 'BANK_TRANSFER', '', $jan1, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (304, 'REC-C1', 202, 'ناصر القحطاني', 1, 'مجمع الأفق', 12, '102', 'RENT', 3000.0, $mar1, NULL, 'PENDING', 'BANK_TRANSFER', '', $jan1, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (305, 'REC-C2', 202, 'ناصر القحطاني', 1, 'مجمع الأفق', 12, '102', 'RENT', 3000.0, $mar1, NULL, 'PENDING', 'BANK_TRANSFER', '', $jan1, '', '', '', NULL, '', NULL, 0)")

            // Tenant 203: Evicted Feb 15 on Jan..Jul lease -> Mar..Jun post-eviction MUST NOT exist
            val feb15 = dateMillis(2026, 2, 15)
            db.execSQL("INSERT INTO tenants VALUES (203, 'ياسر الدوسري', '0501000203', '', '', 13, 1, $jan1, $jul1, 2000.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 0, '', 'إخلاء', $feb15, '', '', 0, 0, '', 0, '', $jan1, '', '', '', NULL, '', NULL, 0)")

            // Tenant 204: Non-contract contact person (0 rent, 0 payments, OWNER role)
            db.execSQL("INSERT INTO tenants VALUES (204, 'المالك فهد', '0501000204', '', '', 13, 1, $jan1, $jan1_27, 0.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 0, '', '', NULL, '', '', 0, 0, '', 0, '', $jan1, 'MICROSOFT_TODO', '', '', 'ms-contact-1', '', NULL, 0)")
            db.execSQL("INSERT INTO person_unit_roles VALUES (1, 204, 13, NULL, 'OWNER', 1, '', '', '', 'MICROSOFT_TODO', '', $jan1, 'pur-204')")

            // Tenant 205: Contract with ADVANCE PAID 5,000 + duplicate receipt 'REC-DUP' & blank receipt ''
            db.execSQL("INSERT INTO tenants VALUES (205, 'طلال الحربي', '0501000205', '', '', 14, 1, $jan1, $jul1, 2500.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 1, '', '', NULL, '', '', 0, 0, '', 0, '', $jan1, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (306, 'REC-DUP', 205, 'طلال الحربي', 1, 'مجمع الأفق', 14, '104', 'ADVANCE', 5000.0, $jan1, $jan1, 'PAID', 'BANK_TRANSFER', 'تأمين ومقدم', $jan1, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (307, '', NULL, 'تحصيل عام', 1, 'مجمع الأفق', NULL, '', 'OTHER_FEE', 750.0, $jan1, $jan1, 'PAID', 'CASH', '', $jan1, '', '', '', NULL, '', NULL, 0)")
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
            .addMigrations(
                AppDatabase.MIGRATION_13_14,
                AppDatabase.MIGRATION_14_15,
                AppDatabase.MIGRATION_15_16,
                AppDatabase.MIGRATION_16_17,
                AppDatabase.MIGRATION_17_18,
                AppDatabase.MIGRATION_18_19,
                AppDatabase.MIGRATION_19_20
            )
            .allowMainThreadQueries()
            .build()
        val sqlDb = db.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(sqlDb)

        val schedules = db.paymentScheduleDao().getAllSchedulesOnce()
        val installments = db.scheduledInstallmentDao().getAllInstallmentsOnce()
        val collections = db.paymentCollectionDao().getAllCollectionsOnce()

        // Contact-only tenant 204 (0 rent, 0 payments, OWNER) must NOT create any schedule or installment
        assertFalse(schedules.any { it.tenantId == 204L })
        assertFalse(installments.any { it.tenantId == 204L })

        // Annual trap tenant 201: 3,000 PAID saved cleanly as UNALLOCATED_HISTORICAL, and NO 11 x 36,000 false debt created!
        val t201Inst = installments.filter { it.tenantId == 201L }
        assertTrue(t201Inst.isEmpty())
        val t201Tx = collections.filter { it.tenantId == 201L }
        assertEquals(1, t201Tx.size)
        assertNull(t201Tx.first().installmentId)
        assertEquals(CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name, t201Tx.first().allocationStatus)
        assertEquals(300_000L, t201Tx.first().amountHalalas)

        // Proven partial legacy payment on Tenant 202: single row (300,000 expected, 100,000 collected, PARTIALLY_PAID, PENDING_REVIEW)
        val t202Jan = installments.filter { it.tenantId == 202L && it.legacyPaymentId == 302L }
        assertEquals(1, t202Jan.size)
        assertEquals(300_000L, t202Jan.first().expectedHalalas)
        assertEquals(100_000L, t202Jan.first().collectedHalalas)
        assertEquals(InstallmentStatus.PARTIALLY_PAID.name, t202Jan.first().status)
        assertEquals(InstallmentApprovalState.PENDING_REVIEW.name, t202Jan.first().approvalState)

        // Tenant 202 Feb unpaid mismatch (1,500 vs 3,000)
        val t202Feb = installments.first { it.legacyPaymentId == 303L }
        assertEquals(150_000L, t202Feb.expectedHalalas)
        assertEquals(300_000L, t202Feb.contractReferenceExpectedHalalas)
        assertEquals(InstallmentApprovalState.PENDING_REVIEW.name, t202Feb.approvalState)

        // Tenant 202 Mar competing rows (304 & 305) -> both preserved in PENDING_REVIEW
        val t202Mar = installments.filter { it.legacyPaymentId == 304L || it.legacyPaymentId == 305L }
        assertEquals(2, t202Mar.size)
        assertTrue(t202Mar.all { it.approvalState == InstallmentApprovalState.PENDING_REVIEW.name })

        // Tenant 203 evicted Feb 15: post-eviction Mar..Jun NOT generated; pre-eviction Jan/Feb only in PENDING_REVIEW
        val t203Inst = installments.filter { it.tenantId == 203L }
        assertEquals(2, t203Inst.size)
        assertTrue(t203Inst.all { it.approvalState == InstallmentApprovalState.PENDING_REVIEW.name })

        // Tenant 205 ADVANCE payment (5,000 PAID) -> UNALLOCATED_HISTORICAL, duplicate 'REC-DUP' allowed, missing backfill goes PENDING_REVIEW (never CONFIRMED!)
        val t205Tx = collections.first { it.legacyPaymentId == 306L }
        assertNull(t205Tx.installmentId)
        assertEquals("REC-DUP", t205Tx.receiptNumber)
        assertEquals(CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name, t205Tx.allocationStatus)
        val t205Inst = installments.filter { it.tenantId == 205L }
        assertTrue(t205Inst.none { it.approvalState == InstallmentApprovalState.CONFIRMED.name })

        // Blank receipt (payment 307) preserved verbatim '' with internalReferenceCode fallback
        val pay307Tx = collections.first { it.legacyPaymentId == 307L }
        assertEquals("", pay307Tx.receiptNumber)
        assertEquals("INT-LEGACY-307", pay307Tx.internalReferenceCode)

        // Total collected halalas across ALL collection rows == exact legacy PAID total:
        // 3000 + 1000 + 5000 + 750 = 9750 SAR = 975,000 halalas
        assertEquals(975_000L, collections.sumOf { it.amountHalalas })

        // Condition 1 SQLite trigger enforcement tests:
        // (a) Over-allocating on t202Jan (expected=300k, already allocated=100k, try adding +250k -> total 350k > 300k) MUST fail at SQLite trigger level!
        try {
            sqlDb.execSQL(
                """
                INSERT INTO payment_collection_transactions (
                    transactionKey, installmentId, installmentKey, tenantId, receiptNumber, internalReferenceCode,
                    amountHalalas, paymentMethod, collectedAtMillis, recordedAtMillis, referenceNumber,
                    allocationStatus, allocatedAtMillis, notes, isApprovedOverpaymentAdjustment
                ) VALUES (
                    'TRIG-TEST-OVER', ${t202Jan.first().id}, '${t202Jan.first().installmentKey}', 202, 'REC-OVER', '',
                    250000, 'CASH', $jan1, $jan1, '', 'ALLOCATED', $jan1, '', 0
                )
                """.trimIndent()
            )
            fail("Expected SQLite trigger to block allocation exceeding remaining balance")
        } catch (_: SQLiteException) {
            // Expected trigger abort
        }

        // (b) Reassigning an already ALLOCATED tx (302) to another installment MUST fail at SQLite trigger level!
        val tx302 = collections.first { it.legacyPaymentId == 302L }
        try {
            sqlDb.execSQL(
                "UPDATE payment_collection_transactions SET installmentId = ${t202Feb.id} WHERE id = ${tx302.id}"
            )
            fail("Expected SQLite trigger to block cross-installment reassignment of existing collection")
        } catch (_: SQLiteException) {
            // Expected trigger abort
        }

        // (c) Deleting an installment that still has an allocated collection MUST be blocked by FK RESTRICT!
        try {
            sqlDb.execSQL("DELETE FROM scheduled_installments WHERE id = ${t202Jan.first().id}")
            fail("Expected FK RESTRICT to block deleting installment with allocated transaction")
        } catch (_: SQLiteException) {
            // Expected FK restrict abort
        }

        db.close()
    }

    @Test
    fun `migration 14 to 15 adds smart property and unit columns preserving all existing rows`() = runBlocking {
        val dbName = nextDbName("phase3_v14_to_v15")
        val now = dateMillis(2026, 5, 1)

        // Create an authentic v14 DB by migrating from v13 using a standalone v14 builder?
        // Easier & 100% authentic: seed v13 -> run MIGRATION_13_14 + stamp v14 hash/version -> reopen via AppDatabase(v15) with MIGRATION_14_15
        createAuthenticV13Database(dbName) { db ->
            db.execSQL("INSERT INTO properties VALUES (1, 'عمارة النخيل', 'الرياض - الملقا', 'APARTMENT_BUILDING', 3, 6, '', $now, '', 'DEFAULT', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO units VALUES (10, 1, '101', 'الأول', 'VACANT', 3000.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
        }
        android.database.sqlite.SQLiteDatabase.openDatabase(
            context.getDatabasePath(dbName).path,
            null,
            android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
        ).use { raw ->
            // Run v13 -> v14 on a SupportSQLiteDatabase wrapper via Room, or test MIGRATION_14_15 directly via createAuthenticV13Database + MIGRATION_13_14 + MIGRATION_14_15
            assertEquals(13, raw.version)
        }

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
            .addMigrations(AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16, AppDatabase.MIGRATION_16_17, AppDatabase.MIGRATION_17_18, AppDatabase.MIGRATION_18_19, AppDatabase.MIGRATION_19_20)
            .allowMainThreadQueries()
            .build()
        val sqlDb = migratedDb.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(sqlDb)

        val currentHash = sqlDb.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
            assertTrue(c.moveToFirst())
            c.getString(0)
        }
        assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, currentHash)

        val props = migratedDb.propertyDao().getAllPropertiesOnce()
        val units = migratedDb.unitDao().getAllUnitsOnce()
        assertEquals(1, props.size)
        assertEquals("عمارة النخيل", props.first().name)
        assertEquals("الرياض - الملقا", props.first().location)
        assertFalse(props.first().hideIneligibleUnits)
        assertEquals("FLOOR_BASED", props.first().unitNumberingStyle)

        assertEquals(1, units.size)
        assertEquals("101", units.first().unitNumber)
        assertNull(units.first().roomsCount)
        assertNull(units.first().hasAc)

        // Verify new v15 fields persist cleanly after migration
        migratedDb.propertyDao().updateProperty(
            props.first().copy(
                city = "الرياض",
                district = "الملقا",
                hideIneligibleUnits = true,
                unitNumberingStyle = "SEQUENTIAL_PADDED",
                floorUnitCountsJoined = "2,2,2"
            )
        )
        migratedDb.unitDao().updateUnit(
            units.first().copy(
                roomsCount = 3,
                bathroomsCount = 2,
                kitchensCount = 1,
                hallsCount = 1,
                hasAc = true,
                acType = "SPLIT"
            )
        )

        val updatedProp = migratedDb.propertyDao().getPropertyById(1L)!!
        val updatedUnit = migratedDb.unitDao().getUnitById(10L)!!
        assertEquals("الرياض", updatedProp.city)
        assertEquals("الملقا", updatedProp.district)
        assertTrue(updatedProp.hideIneligibleUnits)
        assertEquals("SEQUENTIAL_PADDED", updatedProp.unitNumberingStyle)
        assertEquals("2,2,2", updatedProp.floorUnitCountsJoined)

        assertEquals(3, updatedUnit.roomsCount)
        assertEquals(2, updatedUnit.bathroomsCount)
        assertEquals(1, updatedUnit.kitchensCount)
        assertEquals(1, updatedUnit.hallsCount)
        assertEquals(true, updatedUnit.hasAc)
        assertEquals("SPLIT", updatedUnit.acType)
        migratedDb.close()
    }

    @Test
    fun `migration 15 to 16 upgrades authentic v15 database to v16 preserving all rows and enabling company multi-doc and personName fields`() = runBlocking {
        val dbName = AppDatabase.DATABASE_NAME
        context.deleteDatabase(dbName)
        AppDatabase.resetInstanceForTest()

        val startMs = dateMillis(2026, 1, 1)
        val endMs = dateMillis(2026, 7, 1)
        createAuthenticV13Database(dbName) { db ->
            db.execSQL("INSERT INTO properties VALUES (1, 'مجمع الروضة', 'جدة', 'APARTMENT_BUILDING', 3, 6, 'ملاحظة', $startMs, '/tmp/prop.jpg', 'SAGE', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO units VALUES (10, 1, '101', 'الأول', 'OCCUPIED', 2500.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO units VALUES (11, 1, '102', 'الأول', 'VACANT', 2500.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO tenants VALUES (100, 'فهد السبيعي', '0501234567', '0551234567', '1098765432', 10, 1, $startMs, $endMs, 2500.0, 'MONTHLY', 500.0, 0.0, 1000.0, NULL, '/tmp/id1.jpg', '/tmp/contract1.pdf', 'application/pdf', 1, 'ملاحظة قديمة', '', NULL, '', 'EJAR-15', 1, 1, 'E-15', 0, '', $startMs, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO payments VALUES (500, 'REC-15', 100, 'فهد السبيعي', 1, 'مجمع الروضة', 10, '101', 'RENT', 2500.0, $startMs, $startMs, 'PAID', 'BANK_TRANSFER', '', $startMs, '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO person_unit_roles VALUES (7, 100, 10, NULL, 'CONTRACT_HOLDER', 1, '', '0501234567', 'مسؤول قديم', 'LOCAL', '', $startMs, 'pur-v15')")
        }

        // Advance authentically from v13 -> v15 (without touching v16 columns)
        val helper15 = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(15) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion < 14) AppDatabase.MIGRATION_13_14.migrate(db)
                        if (oldVersion < 15) AppDatabase.MIGRATION_14_15.migrate(db)
                        db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V15_IDENTITY_HASH}')")
                    }
                })
                .build()
        )
        helper15.writableDatabase.use { v15Sql ->
            assertEquals(15, v15Sql.version)
            val tenantCols = mutableSetOf<String>()
            v15Sql.query("PRAGMA table_info(`tenants`)").use { c ->
                val idx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) tenantCols.add(c.getString(idx))
            }
            assertFalse("v15 must not yet contain v16 tenantType", "tenantType" in tenantCols)
        }
        helper15.close()

        // Open through Room AppDatabase.getInstance -> MUST run MIGRATION_15_16 & MIGRATION_16_17 cleanly
        Migration13To14Executor.overrideTodayForTest = RiyadhDate(2026, 3, 15)
        val migratedDb = AppDatabase.getInstance(context)
        val sqlDb = migratedDb.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(sqlDb)

        sqlDb.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, c.getString(0))
        }

        // Existing rows preserved with expected v16 defaults
        val tenants = migratedDb.tenantDao().getAllTenantsOnce()
        assertEquals(1, tenants.size)
        val existingTenant = tenants.first()
        assertEquals("فهد السبيعي", existingTenant.fullName)
        assertEquals("INDIVIDUAL", existingTenant.tenantType)
        assertEquals("", existingTenant.additionalPhonesJoined)
        assertEquals("", existingTenant.linkedUnitIdsJoined)
        assertEquals("", existingTenant.idDocumentPathsJoined)
        assertEquals("", existingTenant.contractDocumentPathsJoined)
        assertEquals("", existingTenant.commercialRegistrationPathsJoined)
        assertEquals("/tmp/id1.jpg", existingTenant.idDocumentPath)
        assertEquals("/tmp/contract1.pdf", existingTenant.contractDocumentPath)

        val roles = migratedDb.personUnitRoleDao().getAllRolesOnce()
        assertEquals(1, roles.size)
        assertEquals("", roles.first().personName)

        // New v16 capabilities persist cleanly post-migration
        val newTenantId = migratedDb.tenantDao().insertTenant(
            TenantEntity(
                fullName = "شركة البنيان المحدودة",
                primaryPhone = "0550001111",
                secondaryPhone = "0550002222",
                additionalPhonesJoined = "0550002222||0550003333",
                nationalIdNumber = "7001234567",
                tenantType = "COMPANY",
                unitId = 10L,
                propertyId = 1L,
                linkedUnitIdsJoined = "10,11",
                leaseStartMillis = startMs,
                leaseEndMillis = endMs,
                rentAmount = 5000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                idDocumentPathsJoined = "/tmp/idA.jpg;;/tmp/idB.jpg",
                contractDocumentPathsJoined = "/tmp/c1.pdf|application/pdf",
                commercialRegistrationPathsJoined = "/tmp/cr1.pdf|application/pdf"
            )
        )
        migratedDb.personUnitRoleDao().insertRole(
            PersonUnitRoleEntity(
                tenantId = newTenantId,
                unitId = 10L,
                role = UnitPersonRole.PAYMENT_MANAGER.name,
                personName = "سامي المحاسب",
                phoneOverride = "0550004444",
                sourceSystem = "LOCAL"
            )
        )
        val savedCompany = migratedDb.tenantDao().getTenantById(newTenantId)!!
        assertTrue(savedCompany.isCompany)
        assertEquals(listOf(10L, 11L), savedCompany.allUnitIds)
        assertEquals(3, savedCompany.allPhones.size)
        assertEquals(1, savedCompany.commercialRegistrationDocuments.size)
        val savedRole = migratedDb.personUnitRoleDao().getRolesForTenantOnce(newTenantId).first()
        assertEquals("سامي المحاسب", savedRole.personName)
    }

    @Test
    fun `migration 16 to 17 upgrades authentic v16 database to v17 creating legal_actions and legal_action_events tables`() = runBlocking {
        val dbName = AppDatabase.DATABASE_NAME
        context.deleteDatabase(dbName)
        AppDatabase.resetInstanceForTest()

        val startMs = dateMillis(2026, 1, 1)
        val endMs = dateMillis(2026, 12, 31)
        createAuthenticV13Database(dbName) { db ->
            db.execSQL("INSERT INTO properties VALUES (1, 'برج القانون', 'الرياض', 'APARTMENT_BUILDING', 3, 6, '', $startMs, '', 'DEFAULT', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO units VALUES (10, 1, '101', 'الأول', 'OCCUPIED', 3000.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO tenants VALUES (100, 'خالد العتيبي', '0507778888', '', '1055667788', 10, 1, $startMs, $endMs, 3000.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 1, '', '', NULL, '', 'EJ-16', 1, 0, '', 1, '', $startMs, '', '', '', NULL, '', NULL, 0)")
        }

        val helper16 = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(16) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion < 14) AppDatabase.MIGRATION_13_14.migrate(db)
                        if (oldVersion < 15) AppDatabase.MIGRATION_14_15.migrate(db)
                        if (oldVersion < 16) AppDatabase.MIGRATION_15_16.migrate(db)
                        db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V16_IDENTITY_HASH}')")
                    }
                })
                .build()
        )
        helper16.writableDatabase.use { v16Sql ->
            assertEquals(16, v16Sql.version)
        }
        helper16.close()

        val migratedDb = AppDatabase.getInstance(context)
        val sqlDb = migratedDb.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(sqlDb)

        sqlDb.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, c.getString(0))
        }

        val actionId = migratedDb.legalActionDao().insertLegalAction(
            com.example.data.local.LegalActionEntity(
                tenantId = 100L,
                propertyId = 1L,
                unitId = 10L,
                title = "طلب تنفيذ إيجار متأخر",
                claimedAmount = 6000.0,
                caseOrRequestNumber = "461001",
                authorityName = "محكمة التنفيذ"
            )
        )
        migratedDb.legalActionEventDao().insertEvent(
            com.example.data.local.LegalActionEventEntity(
                legalActionId = actionId,
                tenantId = 100L,
                eventTitle = "رفع الطلب",
                resultSummary = "تم القيد"
            )
        )
        assertEquals(1, migratedDb.legalActionDao().getAllLegalActionsOnce().size)
        assertEquals(1, migratedDb.legalActionEventDao().getEventsForActionOnce(actionId).size)
    }

    @Test
    fun `migration 18 to 19 upgrades authentic v18 database to v19 creating managed_files table and preserving data`() = runBlocking {
        val dbName = AppDatabase.DATABASE_NAME
        context.deleteDatabase(dbName)
        AppDatabase.resetInstanceForTest()

        val startMs = dateMillis(2026, 1, 1)
        val endMs = dateMillis(2026, 12, 31)
        createAuthenticV13Database(dbName) { db ->
            db.execSQL("INSERT INTO properties VALUES (1, 'مجمع التحسين', 'الرياض', 'APARTMENT_BUILDING', 2, 4, '', $startMs, '/tmp/prop18.jpg', 'DEFAULT', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO units VALUES (10, 1, '101', 'الأول', 'OCCUPIED', 3000.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO tenants VALUES (100, 'سالم المطيري', '0508889999', '', '1077889900', 10, 1, $startMs, $endMs, 3000.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '/tmp/id18.jpg', '/tmp/c18.pdf', 'application/pdf', 1, '', '', NULL, '', 'EJ-18', 1, 0, '', 1, '', $startMs, '', '', '', NULL, '', NULL, 0)")
        }

        val helper18 = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(18) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion < 14) AppDatabase.MIGRATION_13_14.migrate(db)
                        if (oldVersion < 15) AppDatabase.MIGRATION_14_15.migrate(db)
                        if (oldVersion < 16) AppDatabase.MIGRATION_15_16.migrate(db)
                        if (oldVersion < 17) AppDatabase.MIGRATION_16_17.migrate(db)
                        if (oldVersion < 18) AppDatabase.MIGRATION_17_18.migrate(db)
                        db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V18_IDENTITY_HASH}')")
                    }
                })
                .build()
        )
        helper18.writableDatabase.use { v18Sql ->
            assertEquals(18, v18Sql.version)
        }
        helper18.close()

        val migratedDb = AppDatabase.getInstance(context)
        val sqlDb = migratedDb.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(sqlDb)

        sqlDb.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, c.getString(0))
        }

        // Existing v18 property and tenant preserved
        val props = migratedDb.propertyDao().getAllPropertiesOnce()
        val tenants = migratedDb.tenantDao().getAllTenantsOnce()
        assertEquals(1, props.size)
        assertEquals("مجمع التحسين", props.first().name)
        assertEquals("/tmp/prop18.jpg", props.first().imagePath)
        assertEquals(1, tenants.size)
        assertEquals("سالم المطيري", tenants.first().fullName)
        assertEquals("/tmp/id18.jpg", tenants.first().idDocumentPath)

        // New v19 managed_files table works cleanly
        migratedDb.managedFileDao().upsertManagedFile(
            com.example.data.local.ManagedFileEntity(
                filePath = "/tmp/prop18.jpg",
                thumbnailPath = "/tmp/thumb_prop18.jpg",
                originalSha256 = "abc123",
                currentSha256 = "def456",
                mimeType = "image/webp",
                fileCategory = "IMAGE",
                originalSizeBytes = 500_000L,
                optimizedSizeBytes = 80_000L,
                isOptimized = true
            )
        )
        val managed = migratedDb.managedFileDao().getByFilePath("/tmp/prop18.jpg")
        assertNotNull(managed)
        assertEquals(80_000L, managed?.optimizedSizeBytes)
        assertTrue(managed?.isOptimized == true)
    }

    @Test
    fun `migration 19 to 20 creates contact_export_templates table and preserves existing tables`() = runBlocking {
        val dbName = AppDatabase.DATABASE_NAME
        context.deleteDatabase(dbName)
        AppDatabase.resetInstanceForTest()

        val startMs = dateMillis(2026, 2, 1)
        val endMs = dateMillis(2027, 2, 1)
        createAuthenticV13Database(dbName) { db ->
            db.execSQL("INSERT INTO properties VALUES (1, 'مجمع المرجان', 'جدة - الشاطئ', 'APARTMENT_BUILDING', 3, 6, '', $startMs, '', 'DEFAULT', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO units VALUES (10, 1, '204', 'الثاني', 'OCCUPIED', 4200.0, 'MONTHLY', '', '', '', '', NULL, '', NULL, 0)")
            db.execSQL("INSERT INTO tenants VALUES (100, 'عبدالله الحربي', '0503334444', '', '1022334455', 10, 1, $startMs, $endMs, 4200.0, 'MONTHLY', 0.0, 0.0, 0.0, NULL, '', '', '', 1, '', '', NULL, '', 'EJ-19', 1, 0, '', 1, '', $startMs, '', '', '', NULL, '', NULL, 0)")
        }

        val helper19 = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(19) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion < 14) AppDatabase.MIGRATION_13_14.migrate(db)
                        if (oldVersion < 15) AppDatabase.MIGRATION_14_15.migrate(db)
                        if (oldVersion < 16) AppDatabase.MIGRATION_15_16.migrate(db)
                        if (oldVersion < 17) AppDatabase.MIGRATION_16_17.migrate(db)
                        if (oldVersion < 18) AppDatabase.MIGRATION_17_18.migrate(db)
                        if (oldVersion < 19) AppDatabase.MIGRATION_18_19.migrate(db)
                        db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V19_IDENTITY_HASH}')")
                    }
                })
                .build()
        )
        helper19.writableDatabase.use { v19Sql ->
            assertEquals(19, v19Sql.version)
        }
        helper19.close()

        val migratedDb = AppDatabase.getInstance(context)
        val sqlDb = migratedDb.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(sqlDb)

        sqlDb.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, c.getString(0))
        }

        // All v19 data preserved
        val props = migratedDb.propertyDao().getAllPropertiesOnce()
        val tenants = migratedDb.tenantDao().getAllTenantsOnce()
        assertEquals(1, props.size)
        assertEquals("مجمع المرجان", props.first().name)
        assertEquals(1, tenants.size)
        assertEquals("عبدالله الحربي", tenants.first().fullName)

        // New v20 contact_export_templates table exists and works
        val id = migratedDb.contactExportTemplateDao().insertTemplate(
            com.example.data.local.ContactExportTemplateEntity(
                name = "قالب مخصص بعد الترقية",
                namePattern = "{tenant_name} - {unit_no}",
                companyPattern = "{building_name}",
                notesPattern = "{rent_amount}\n{start_date_short}",
                phonePattern = "{phone}",
                isDefault = true
            )
        )
        assertTrue(id > 0L)
        val templates = migratedDb.contactExportTemplateDao().getAllTemplatesOnce()
        assertEquals(1, templates.size)
        assertEquals("قالب مخصص بعد الترقية", templates.first().name)
    }
}
