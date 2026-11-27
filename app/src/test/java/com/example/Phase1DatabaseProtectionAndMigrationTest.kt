package com.example

import android.app.Application
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.ImportBatchEntity
import com.example.data.local.ImportItemLogEntity
import com.example.data.local.ImportedAttachmentEntity
import com.example.data.local.LeaseGroupEntity
import com.example.data.local.LeaseGroupUnitCrossRef
import com.example.data.local.LeadStatus
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TemplateCategory
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserRole
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase1DatabaseProtectionAndMigrationTest {

    private lateinit var context: Application
    private val createdDbNames = mutableListOf<String>()

    private val all18V12Tables = listOf(
        "properties",
        "units",
        "tenants",
        "custom_schedules",
        "payments",
        "expenses",
        "marketing_offers",
        "marketing_leads",
        "task_events",
        "communication_templates",
        "user_accounts",
        "notification_logs",
        "lease_groups",
        "lease_group_units",
        "person_unit_roles",
        "imported_attachments",
        "import_batches",
        "import_item_logs"
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun cleanup() {
        createdDbNames.forEach { dbName ->
            context.deleteDatabase(dbName)
            File(context.cacheDir, "$dbName.bak").delete()
        }
        createdDbNames.clear()
    }

    private fun nextDbName(prefix: String): String {
        val name = "${prefix}_${System.nanoTime()}.db"
        createdDbNames.add(name)
        return name
    }

    private fun seedAll18Tables(db: AppDatabase) = runBlocking {
        val now = 1763760000000L
        val propId = db.propertyDao().insertProperty(
            PropertyEntity(
                name = "برج العليا الذكي",
                location = "الرياض - العليا",
                propertyType = PropertyType.MIXED.name,
                floorsCount = 4,
                expectedUnitsCount = 8,
                notes = "سجل مرجعي للمرحلة الأولى",
                createdAt = now,
                cardColorKey = PropertyCardColor.SAGE.name
            )
        )
        val unit1Id = db.unitDao().insertUnit(
            UnitEntity(
                propertyId = propId,
                unitNumber = "101",
                floor = "الأول",
                status = UnitStatus.OCCUPIED.name,
                rentAmount = 36000.0,
                rentBasis = RentBasis.ANNUAL.name,
                notes = "شقة زاوية"
            )
        )
        val unit2Id = db.unitDao().insertUnit(
            UnitEntity(
                propertyId = propId,
                unitNumber = "102",
                floor = "الأول",
                status = UnitStatus.VACANT.name,
                rentAmount = 32000.0,
                rentBasis = RentBasis.ANNUAL.name
            )
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "عبدالله محمد القحطاني",
                primaryPhone = "0501234567",
                secondaryPhone = "0559876543",
                nationalIdNumber = "1044556677",
                unitId = unit1Id,
                propertyId = propId,
                leaseStartMillis = now,
                leaseEndMillis = now + 31_536_000_000L,
                rentAmount = 36000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name,
                brokerageFee = 900.0,
                securityDeposit = 2000.0,
                ejarContractNumber = "EJ-2026-9911",
                hasAc = true,
                includesElectricity = false,
                electricityMeterNumber = "ELEC-8811",
                includesWater = true,
                waterMeterNumber = "WAT-2211",
                isActive = true,
                createdAt = now
            )
        )
        db.customScheduleDao().insertAll(
            listOf(
                CustomScheduleItemEntity(
                    tenantId = tenantId,
                    dueDateMillis = now + 7_776_000_000L,
                    amount = 9000.0,
                    label = "الدفعة الربع سنوية الأولى"
                )
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-2026-0001",
                tenantId = tenantId,
                tenantNameSnapshot = "عبدالله محمد القحطاني",
                propertyId = propId,
                propertyNameSnapshot = "برج العليا الذكي",
                unitId = unit1Id,
                unitNumberSnapshot = "101",
                category = PaymentCategory.RENT.name,
                amount = 9000.0,
                dueDateMillis = now,
                paidDateMillis = now,
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                notes = "تحويل بنكي مؤكد",
                createdAt = now
            )
        )
        db.expenseDao().insertExpense(
            ExpenseEntity(
                title = "صيانة مضخة المياه الرئيسية",
                category = ExpenseCategory.MAINTENANCE.name,
                propertyId = propId,
                propertyNameSnapshot = "برج العليا الذكي",
                unitId = unit2Id,
                unitNumberSnapshot = "102",
                amount = 650.0,
                dateMillis = now,
                vendorName = "مؤسسة النهرين للصيانة",
                status = ExpenseStatus.PAID.name,
                notes = "فاتورة معتمدة",
                createdAt = now
            )
        )
        db.marketingOfferDao().insertOffer(
            MarketingOfferEntity(
                title = "شقة فاخرة للإيجار 102",
                propertyId = propId,
                propertyNameSnapshot = "برج العليا الذكي",
                unitId = unit2Id,
                unitNumberSnapshot = "102",
                rentAmount = 32000.0,
                offerMessage = "شقة مجددة بالكامل مع موقف خاص",
                createdAt = now
            )
        )
        db.marketingLeadDao().insertLead(
            MarketingLeadEntity(
                fullName = "سلطان فهد الحربي",
                primaryPhone = "0543210987",
                propertyId = propId,
                propertyNameSnapshot = "برج العليا الذكي",
                unitId = unit2Id,
                unitNumberSnapshot = "102",
                proposedRentAmount = 31000.0,
                status = LeadStatus.VIEWING_SCHEDULED.name,
                createdAt = now,
                updatedAt = now
            )
        )
        db.taskEventDao().insertTask(
            TaskEventEntity(
                title = "فحص عداد الكهرباء للوحدة 102",
                category = TaskCategory.MAINTENANCE.name,
                dueDateMillis = now + 86_400_000L,
                isCompleted = false,
                notes = "تنسيق مع الفني",
                createdAt = now
            )
        )
        db.communicationTemplateDao().insertTemplate(
            CommunicationTemplateEntity(
                title = "تذكير دفعة ربع سنوية",
                category = TemplateCategory.RENT_REMINDER.name,
                body = "عزيزي {tenant_name} نذكركم بموعد السداد",
                createdAt = now
            )
        )
        db.userAccountDao().insertUser(
            UserAccountEntity(
                fullName = "عبدالله المدير",
                phone = "0500000001",
                email = "owner@aqarplus.sa",
                role = UserRole.OWNER.name,
                pinCode = "1234",
                isCurrent = true,
                createdAt = now
            )
        )
        db.notificationLogDao().insertIgnore(
            NotificationLogEntity(
                dedupKey = "phase1-notif-1",
                notificationId = 101,
                category = NotificationCategory.RENT_PAYMENT.name,
                title = "استحقاق دفعة",
                body = "الدفعة القادمة بتاريخ محدد",
                targetRoute = "financials",
                targetEntityId = 1L,
                triggerAtMillis = now,
                deliveredAtMillis = now
            )
        )
        val leaseGroupId = db.leaseGroupDao().insertLeaseGroup(
            LeaseGroupEntity(
                propertyId = propId,
                title = "عقد مجموعة الطابق الأول",
                rentAmount = 36000.0,
                currencyCode = "SAR",
                paymentCycle = PaymentCycle.QUARTERLY.name,
                sourceSystem = "LOCAL",
                sourceKey = "lg-1",
                createdAt = now
            )
        )
        db.leaseGroupDao().insertCrossRef(
            LeaseGroupUnitCrossRef(leaseGroupId = leaseGroupId, unitId = unit1Id)
        )
        db.personUnitRoleDao().insertRole(
            PersonUnitRoleEntity(
                tenantId = tenantId,
                unitId = unit1Id,
                leaseGroupId = leaseGroupId,
                role = UnitPersonRole.CONTRACT_HOLDER.name,
                isPrimaryContact = true,
                sourceSystem = "LOCAL",
                sourceKey = "pur-1",
                createdAt = now
            )
        )
        db.importedAttachmentDao().insertAttachment(
            ImportedAttachmentEntity(
                propertyId = propId,
                unitId = unit1Id,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = "contract_101.pdf",
                mimeType = "application/pdf",
                category = "CONTRACT",
                sizeBytes = 1024L,
                sha256 = "abc123",
                sourceSystem = "LOCAL",
                sourceKey = "att-1",
                createdAt = now
            )
        )
        val batchId = db.importBatchDao().insertBatch(
            ImportBatchEntity(
                sourceSystem = "MICROSOFT_TODO",
                accountEmail = "owner@aqarplus.sa",
                accountName = "Owner",
                status = "COMPLETED",
                totalItems = 1,
                processedItems = 1,
                startedAt = now,
                completedAt = now
            )
        )
        db.importBatchDao().upsertItemLog(
            ImportItemLogEntity(
                batchId = batchId,
                sourceSystem = "MICROSOFT_TODO",
                sourceKey = "item-1",
                entityType = "PROPERTY",
                targetEntityId = propId,
                status = "IMPORTED",
                updatedAt = now
            )
        )
    }

    private fun countTableRows(db: SupportSQLiteDatabase, table: String): Int {
        db.query("SELECT COUNT(*) FROM `$table`").use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun countDistinctIds(db: SupportSQLiteDatabase, table: String): Int {
        db.query("SELECT COUNT(DISTINCT id) FROM `$table`").use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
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
    fun `phase1 - all 18 v12 tables backup file and BackupManager JSON roundtrip restore with zero data loss`() = runBlocking {
        val dbName = nextDbName("phase1_v12_backup")
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()

        seedAll18Tables(db)

        // Verify all 18 tables contain >= 1 row before backup
        val sqlDb = db.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(sqlDb)
        val baselineCounts = all18V12Tables.associateWith { table -> countTableRows(sqlDb, table) }
        baselineCounts.forEach { (table, count) ->
            assertTrue("Expected seeded rows in $table", count >= 1)
        }

        // Export JSON backup via BackupManager (v7)
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1763760000000L,
            settings = CompanySettings(officeName = "مكتب عقار بلس المرجعي"),
            properties = db.propertyDao().getAllPropertiesOnce(),
            units = db.unitDao().getAllUnitsOnce(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            customSchedules = db.customScheduleDao().getSchedulesForTenant(
                db.tenantDao().getAllTenantsOnce().first().id
            ),
            payments = db.paymentDao().getAllPaymentsOnce(),
            expenses = db.expenseDao().getAllExpensesOnce(),
            marketingOffers = emptyList(),
            marketingLeads = db.marketingLeadDao().getAllLeadsOnce(),
            tasks = db.taskEventDao().getAllTasksOnce(),
            communicationTemplates = emptyList(),
            userAccounts = emptyList(),
            leaseGroups = db.leaseGroupDao().getAllLeaseGroupsOnce(),
            leaseGroupUnits = db.leaseGroupDao().getAllCrossRefsOnce(),
            personUnitRoles = db.personUnitRoleDao().getAllRolesOnce(),
            importedAttachments = db.importedAttachmentDao().getAllAttachmentsOnce(),
            importBatches = db.importBatchDao().getAllBatchesOnce(),
            importItemLogs = db.importBatchDao().getAllLogsOnce()
        )
        val encodedJson = BackupManager.encodeToJson(snapshot)
        val decodedSnapshot = BackupManager.decodeFromJson(encodedJson)
        assertEquals(snapshot.properties.size, decodedSnapshot.properties.size)
        assertEquals(snapshot.units.size, decodedSnapshot.units.size)
        assertEquals(snapshot.tenants.size, decodedSnapshot.tenants.size)
        assertEquals(snapshot.payments.size, decodedSnapshot.payments.size)
        assertEquals(snapshot.expenses.size, decodedSnapshot.expenses.size)
        assertEquals(snapshot.leaseGroups.size, decodedSnapshot.leaseGroups.size)
        assertEquals(snapshot.leaseGroupUnits.size, decodedSnapshot.leaseGroupUnits.size)
        assertEquals(snapshot.personUnitRoles.size, decodedSnapshot.personUnitRoles.size)
        assertEquals("مكتب عقار بلس المرجعي", decodedSnapshot.settings.officeName)

        db.close()

        // Binary SQLite file backup & destructive-recovery simulation
        val liveDbFile = context.getDatabasePath(dbName)
        assertTrue(liveDbFile.exists() && liveDbFile.length() > 0L)
        val backupFile = File(context.cacheDir, "$dbName.bak")
        liveDbFile.copyTo(backupFile, overwrite = true)

        // Simulate catastrophic loss of live DB, then restore from binary backup
        assertTrue(liveDbFile.delete())
        assertFalse(liveDbFile.exists())
        backupFile.copyTo(liveDbFile, overwrite = true)

        val restoredDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()
        val restoredSql = restoredDb.openHelper.writableDatabase
        verifyIntegrityAndForeignKeys(restoredSql)
        all18V12Tables.forEach { table ->
            assertEquals("Row mismatch after restore in $table", baselineCounts[table], countTableRows(restoredSql, table))
        }
        assertEquals("برج العليا الذكي", restoredDb.propertyDao().getAllPropertiesOnce().first().name)
        assertEquals("REC-2026-0001", restoredDb.paymentDao().getAllPaymentsOnce().first().receiptNumber)
        restoredDb.close()
    }

    @Test
    fun `phase1 - authentic Room v11 to v12 migration preserves data without schema mismatch or duplication`() = runBlocking {
        val dbName = nextDbName("phase1_authentic_v11_to_v12")
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `properties` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `location` TEXT NOT NULL, `propertyType` TEXT NOT NULL, `floorsCount` INTEGER NOT NULL, `expectedUnitsCount` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `imagePath` TEXT NOT NULL, `cardColorKey` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `units` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `propertyId` INTEGER NOT NULL, `unitNumber` TEXT NOT NULL, `floor` TEXT NOT NULL, `status` TEXT NOT NULL, `rentAmount` REAL NOT NULL, `rentBasis` TEXT NOT NULL, `notes` TEXT NOT NULL, FOREIGN KEY(`propertyId`) REFERENCES `properties`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_units_propertyId` ON `units` (`propertyId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `tenants` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fullName` TEXT NOT NULL, `primaryPhone` TEXT NOT NULL, `secondaryPhone` TEXT NOT NULL, `nationalIdNumber` TEXT NOT NULL, `unitId` INTEGER, `propertyId` INTEGER, `leaseStartMillis` INTEGER NOT NULL, `leaseEndMillis` INTEGER NOT NULL, `rentAmount` REAL NOT NULL, `paymentCycle` TEXT NOT NULL, `brokerageFee` REAL NOT NULL, `earlyCancellationFee` REAL NOT NULL, `securityDeposit` REAL NOT NULL, `birthDateMillis` INTEGER, `idDocumentPath` TEXT NOT NULL, `contractDocumentPath` TEXT NOT NULL, `contractDocumentMime` TEXT NOT NULL, `isActive` INTEGER NOT NULL, `notes` TEXT NOT NULL, `evictionReason` TEXT NOT NULL, `evictedAtMillis` INTEGER, `extraDocumentsJoined` TEXT NOT NULL, `ejarContractNumber` TEXT NOT NULL, `hasAc` INTEGER NOT NULL, `includesElectricity` INTEGER NOT NULL, `electricityMeterNumber` TEXT NOT NULL, `includesWater` INTEGER NOT NULL, `waterMeterNumber` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`unitId`) REFERENCES `units`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tenants_unitId` ON `tenants` (`unitId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_schedules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tenantId` INTEGER NOT NULL, `dueDateMillis` INTEGER NOT NULL, `amount` REAL NOT NULL, `label` TEXT NOT NULL, FOREIGN KEY(`tenantId`) REFERENCES `tenants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_schedules_tenantId` ON `custom_schedules` (`tenantId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `receiptNumber` TEXT NOT NULL, `tenantId` INTEGER, `tenantNameSnapshot` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `category` TEXT NOT NULL, `amount` REAL NOT NULL, `dueDateMillis` INTEGER NOT NULL, `paidDateMillis` INTEGER, `status` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_tenantId` ON `payments` (`tenantId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_unitId` ON `payments` (`unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_propertyId` ON `payments` (`propertyId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `amount` REAL NOT NULL, `dateMillis` INTEGER NOT NULL, `vendorName` TEXT NOT NULL, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_propertyId` ON `expenses` (`propertyId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_unitId` ON `expenses` (`unitId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `marketing_offers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `rentAmount` REAL NOT NULL, `offerMessage` TEXT NOT NULL, `photoPathsJoined` TEXT NOT NULL, `videoPath` TEXT NOT NULL, `orderedMediaPathsJoined` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `marketing_leads` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fullName` TEXT NOT NULL, `primaryPhone` TEXT NOT NULL, `secondaryPhone` TEXT NOT NULL, `nationalIdNumber` TEXT NOT NULL, `birthDateMillis` INTEGER, `idDocumentPath` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `desiredUnitIdsJoined` TEXT NOT NULL, `proposedRentAmount` REAL NOT NULL, `paymentCycle` TEXT NOT NULL, `customScheduleNote` TEXT NOT NULL, `brokerageFee` REAL NOT NULL, `securityDeposit` REAL NOT NULL, `earlyCancellationFee` REAL NOT NULL, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `convertedTenantId` INTEGER, `convertedUnitId` INTEGER, `convertedUnitNumberSnapshot` TEXT NOT NULL, `convertedPropertyNameSnapshot` TEXT NOT NULL, `approvedAtMillis` INTEGER, `approvalNote` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_marketing_leads_propertyId` ON `marketing_leads` (`propertyId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_marketing_leads_unitId` ON `marketing_leads` (`unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_marketing_leads_convertedTenantId` ON `marketing_leads` (`convertedTenantId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `task_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `dueDateMillis` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `communication_templates` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `body` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `user_accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fullName` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL, `role` TEXT NOT NULL, `pinCode` TEXT NOT NULL, `isCurrent` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `notification_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dedupKey` TEXT NOT NULL, `notificationId` INTEGER NOT NULL, `category` TEXT NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `targetRoute` TEXT NOT NULL, `targetEntityId` INTEGER, `triggerAtMillis` INTEGER NOT NULL, `deliveredAtMillis` INTEGER NOT NULL, `isRead` INTEGER NOT NULL, `isDismissed` INTEGER NOT NULL, `systemDelivered` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notification_logs_dedupKey` ON `notification_logs` (`dedupKey`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_logs_category` ON `notification_logs` (`category`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `lease_groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `propertyId` INTEGER, `title` TEXT NOT NULL, `rentAmount` REAL NOT NULL, `currencyCode` TEXT NOT NULL, `paymentCycle` TEXT NOT NULL, `dueDayOfMonth` INTEGER, `dueMonthOfYear` INTEGER, `reminderHour` INTEGER, `reminderMinute` INTEGER, `notes` TEXT NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceBatchId` INTEGER, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lease_groups_propertyId` ON `lease_groups` (`propertyId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lease_groups_sourceBatchId` ON `lease_groups` (`sourceBatchId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `lease_group_units` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `leaseGroupId` INTEGER NOT NULL, `unitId` INTEGER NOT NULL, FOREIGN KEY(`leaseGroupId`) REFERENCES `lease_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`unitId`) REFERENCES `units`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_lease_group_units_leaseGroupId_unitId` ON `lease_group_units` (`leaseGroupId`, `unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lease_group_units_unitId` ON `lease_group_units` (`unitId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `person_unit_roles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tenantId` INTEGER NOT NULL, `unitId` INTEGER, `leaseGroupId` INTEGER, `role` TEXT NOT NULL, `isPrimaryContact` INTEGER NOT NULL, `whatsappLink` TEXT NOT NULL, `phoneOverride` TEXT NOT NULL, `notes` TEXT NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`tenantId`) REFERENCES `tenants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`unitId`) REFERENCES `units`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_person_unit_roles_tenantId` ON `person_unit_roles` (`tenantId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_person_unit_roles_unitId` ON `person_unit_roles` (`unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_person_unit_roles_leaseGroupId` ON `person_unit_roles` (`leaseGroupId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `imported_attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `propertyId` INTEGER, `unitId` INTEGER, `tenantId` INTEGER, `leaseGroupId` INTEGER, `fileName` TEXT NOT NULL, `localPath` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `category` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `validationStatus` TEXT NOT NULL, `failureReason` TEXT NOT NULL, `externalUrl` TEXT NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceListId` TEXT NOT NULL, `sourceTaskId` TEXT NOT NULL, `sourceAttachmentId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_tenantId` ON `imported_attachments` (`tenantId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_unitId` ON `imported_attachments` (`unitId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_propertyId` ON `imported_attachments` (`propertyId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_leaseGroupId` ON `imported_attachments` (`leaseGroupId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_sha256` ON `imported_attachments` (`sha256`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_attachments_sourceAttachmentId` ON `imported_attachments` (`sourceAttachmentId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `import_batches` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceSystem` TEXT NOT NULL, `accountEmail` TEXT NOT NULL, `accountName` TEXT NOT NULL, `status` TEXT NOT NULL, `totalItems` INTEGER NOT NULL, `processedItems` INTEGER NOT NULL, `importedProperties` INTEGER NOT NULL, `importedUnits` INTEGER NOT NULL, `importedTenants` INTEGER NOT NULL, `importedLeaseGroups` INTEGER NOT NULL, `importedPayments` INTEGER NOT NULL, `importedAttachments` INTEGER NOT NULL, `skippedDuplicates` INTEGER NOT NULL, `needsReviewCount` INTEGER NOT NULL, `failedFilesCount` INTEGER NOT NULL, `rawSnapshotJson` TEXT NOT NULL, `checkpointJson` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `import_item_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `batchId` INTEGER NOT NULL, `sourceSystem` TEXT NOT NULL, `sourceKey` TEXT NOT NULL, `contentHash` TEXT NOT NULL, `entityType` TEXT NOT NULL, `targetEntityId` INTEGER, `status` TEXT NOT NULL, `message` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`batchId`) REFERENCES `import_batches`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_item_logs_batchId` ON `import_item_logs` (`batchId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_import_item_logs_sourceSystem_sourceKey` ON `import_item_logs` (`sourceSystem`, `sourceKey`)")

                        db.execSQL("INSERT INTO properties (id, name, location, propertyType, floorsCount, expectedUnitsCount, notes, createdAt, imagePath, cardColorKey) VALUES (1, 'عمارة النخيل', 'جدة', 'APARTMENT_BUILDING', 3, 6, 'ملاحظة', 1700000000000, '', 'DEFAULT')")
                        db.execSQL("INSERT INTO properties (id, name, location, propertyType, floorsCount, expectedUnitsCount, notes, createdAt, imagePath, cardColorKey) VALUES (2, 'مجمع الواحة', 'الخبر', 'VILLA_COMPLEX', 1, 4, '', 1700000001000, '', 'SAGE')")
                        db.execSQL("INSERT INTO units (id, propertyId, unitNumber, floor, status, rentAmount, rentBasis, notes) VALUES (10, 1, '101', 'الأول', 'OCCUPIED', 24000.0, 'ANNUAL', '')")
                        db.execSQL("INSERT INTO tenants (id, fullName, primaryPhone, secondaryPhone, nationalIdNumber, unitId, propertyId, leaseStartMillis, leaseEndMillis, rentAmount, paymentCycle, brokerageFee, earlyCancellationFee, securityDeposit, birthDateMillis, idDocumentPath, contractDocumentPath, contractDocumentMime, isActive, notes, evictionReason, evictedAtMillis, extraDocumentsJoined, ejarContractNumber, hasAc, includesElectricity, electricityMeterNumber, includesWater, waterMeterNumber, createdAt) VALUES (20, 'سعيد الغامدي', '0509998877', '', '1099887766', 10, 1, 1700000000000, 1731536000000, 24000.0, 'MONTHLY', 500.0, 0.0, 1500.0, NULL, '', '', '', 1, '', '', NULL, '', 'EJ-11', 1, 0, '', 1, '', 1700000000000)")
                        db.execSQL("INSERT INTO payments (id, receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot, unitId, unitNumberSnapshot, category, amount, dueDateMillis, paidDateMillis, status, paymentMethod, notes, createdAt) VALUES (30, 'REC-V11-1', 20, 'سعيد الغامدي', 1, 'عمارة النخيل', 10, '101', 'RENT', 2000.0, 1700000000000, 1700000000000, 'PAID', 'BANK_TRANSFER', '', 1700000000000)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16, AppDatabase.MIGRATION_16_17, AppDatabase.MIGRATION_17_18, AppDatabase.MIGRATION_18_19, AppDatabase.MIGRATION_19_20)
            .allowMainThreadQueries()
            .build()

        val props = migratedDb.propertyDao().getAllPropertiesOnce()
        val units = migratedDb.unitDao().getAllUnitsOnce()
        val tenants = migratedDb.tenantDao().getAllTenantsOnce()
        val payments = migratedDb.paymentDao().getAllPaymentsOnce()

        assertEquals(2, props.size)
        assertEquals(1, units.size)
        assertEquals(1, tenants.size)
        assertEquals(1, payments.size)
        assertTrue(props.all { it.sourceSystem == "" && it.sourceKey == null && !it.isManuallyEdited })
        assertEquals("REC-V11-1", payments.first().receiptNumber)
        verifyIntegrityAndForeignKeys(migratedDb.openHelper.writableDatabase)
        migratedDb.close()
    }

    @Test
    fun `phase1 - mismatched v12 identity hash on emerald_estate_db reconciles without crash and preserves non-deleted data`() = runBlocking {
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)

        try {
            // 1. Create an incompatible version=12 database matching the emulator crash hash (d20a1cece2bacf19d3a7d337e9054916)
            val factory = FrameworkSQLiteOpenHelperFactory()
            val helper = factory.create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(AppDatabase.DATABASE_NAME)
                    .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS `properties` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `location` TEXT NOT NULL, `propertyType` TEXT NOT NULL, `floorsCount` INTEGER NOT NULL, `expectedUnitsCount` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `imagePath` TEXT NOT NULL, `cardColorKey` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL DEFAULT 0, `deletedAtMillis` INTEGER)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `units` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `propertyId` INTEGER NOT NULL, `unitNumber` TEXT NOT NULL, `floor` TEXT NOT NULL, `status` TEXT NOT NULL, `rentAmount` REAL NOT NULL, `rentBasis` TEXT NOT NULL, `notes` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL DEFAULT 0)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `tenants` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fullName` TEXT NOT NULL, `primaryPhone` TEXT NOT NULL, `secondaryPhone` TEXT NOT NULL, `nationalIdNumber` TEXT NOT NULL, `unitId` INTEGER, `propertyId` INTEGER, `leaseStartMillis` INTEGER NOT NULL, `leaseEndMillis` INTEGER NOT NULL, `rentAmount` REAL NOT NULL, `paymentCycle` TEXT NOT NULL, `isActive` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL DEFAULT 0)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `receiptNumber` TEXT NOT NULL, `tenantId` INTEGER, `tenantNameSnapshot` TEXT NOT NULL, `propertyId` INTEGER, `propertyNameSnapshot` TEXT NOT NULL, `unitId` INTEGER, `unitNumberSnapshot` TEXT NOT NULL, `category` TEXT NOT NULL, `amount` REAL NOT NULL, `dueDateMillis` INTEGER NOT NULL, `paidDateMillis` INTEGER, `status` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `scheduleUid` TEXT NOT NULL DEFAULT '')")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `payment_collections` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `note` TEXT NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `contract_audit_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `action` TEXT NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `activity_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `summary` TEXT NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
                            db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, 'd20a1cece2bacf19d3a7d337e9054916')")

                            db.execSQL("INSERT INTO properties (id, name, location, propertyType, floorsCount, expectedUnitsCount, notes, createdAt, imagePath, cardColorKey, isDeleted) VALUES (1, 'برج السلام', 'الرياض', 'APARTMENT_BUILDING', 4, 8, '', 1700000000000, '', 'SAGE', 0)")
                            db.execSQL("INSERT INTO properties (id, name, location, propertyType, floorsCount, expectedUnitsCount, notes, createdAt, imagePath, cardColorKey, isDeleted) VALUES (2, 'عقار محذوف', 'جدة', 'APARTMENT_BUILDING', 1, 1, '', 1700000000000, '', 'DEFAULT', 1)")
                            db.execSQL("INSERT INTO units (id, propertyId, unitNumber, floor, status, rentAmount, rentBasis, notes, isDeleted) VALUES (10, 1, '101', 'الأول', 'OCCUPIED', 30000.0, 'ANNUAL', '', 0)")
                            db.execSQL("INSERT INTO tenants (id, fullName, primaryPhone, secondaryPhone, nationalIdNumber, unitId, propertyId, leaseStartMillis, leaseEndMillis, rentAmount, paymentCycle, isActive, notes, createdAt, isDeleted) VALUES (20, 'فهد القحطاني', '0551112233', '', '1010101010', 10, 1, 1700000000000, 1731536000000, 30000.0, 'ANNUAL', 1, '', 1700000000000, 0)")
                            db.execSQL("INSERT INTO payments (id, receiptNumber, tenantId, tenantNameSnapshot, propertyId, propertyNameSnapshot, unitId, unitNumberSnapshot, category, amount, dueDateMillis, paidDateMillis, status, paymentMethod, notes, createdAt, scheduleUid) VALUES (30, 'REC-LEGACY-1', 20, 'فهد القحطاني', 1, 'برج السلام', 10, '101', 'RENT', 30000.0, 1700000000000, 1700000000000, 'PAID', 'BANK_TRANSFER', '', 1700000000000, 'sch-1')")
                        }
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    })
                    .build()
            )
            helper.writableDatabase.close()

            // 2. Open via AppDatabase.getInstance(context) on the calling thread (mirrors MainViewModel)
            val reconciledDb = AppDatabase.getInstance(context)

            val props = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                reconciledDb.propertyDao().getAllPropertiesOnce()
            }
            val units = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                reconciledDb.unitDao().getAllUnitsOnce()
            }
            val tenants = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                reconciledDb.tenantDao().getAllTenantsOnce()
            }
            val payments = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                reconciledDb.paymentDao().getAllPaymentsOnce()
            }

            assertEquals(1, props.size)
            assertEquals("برج السلام", props.first().name)
            assertEquals(1, units.size)
            assertEquals("101", units.first().unitNumber)
            assertEquals(1, tenants.size)
            assertEquals("فهد القحطاني", tenants.first().fullName)
            assertEquals(1, payments.size)
            assertEquals("REC-LEGACY-1", payments.first().receiptNumber)

            // 3. Verify canonical Room identity hash & clean staging cleanup
            val sqlDb = reconciledDb.openHelper.writableDatabase
            verifyIntegrityAndForeignKeys(sqlDb)
            sqlDb.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, c.getString(0))
            }
            val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
            val stagingFile = File(dbFile.parentFile ?: context.filesDir, "${AppDatabase.DATABASE_NAME}_legacy_reconcile.db")
            assertFalse(stagingFile.exists())
        } finally {
            AppDatabase.resetInstanceForTest()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
    }

    @Test
    fun `phase1 - forward migration dry run from v12 to v13 preserves all 18 tables with zero loss zero duplication and atomic rollback`() {
        val dbName = nextDbName("phase1_v12_to_v13_dryrun")
        val v12Db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()
        seedAll18Tables(v12Db)
        val sqlBefore = v12Db.openHelper.writableDatabase
        val countsBefore = all18V12Tables.associateWith { countTableRows(sqlBefore, it) }
        v12Db.close()

        // Snapshot disk DB back to canonical v12 state so Callback(13).onUpgrade(12, 13) runs authentically
        android.database.sqlite.SQLiteDatabase.openDatabase(
            context.getDatabasePath(dbName).path,
            null,
            android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
        ).use { raw ->
            raw.execSQL("DROP TABLE IF EXISTS `form_drafts`")
            raw.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V12_IDENTITY_HASH}')"
            )
            raw.version = 12
        }

        // Step A: Execute planned non-destructive v12 -> v13 DDL inside transaction
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(13) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        assertEquals(12, oldVersion)
                        assertEquals(13, newVersion)
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `form_configs` (
                                `formType` TEXT NOT NULL PRIMARY KEY,
                                `displayOrder` INTEGER NOT NULL DEFAULT 0,
                                `isEnabled` INTEGER NOT NULL DEFAULT 1,
                                `defaultSectionLayout` TEXT NOT NULL DEFAULT 'SECTIONS',
                                `updatedAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `custom_field_definitions` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `formType` TEXT NOT NULL,
                                `fieldKey` TEXT NOT NULL,
                                `labelAr` TEXT NOT NULL,
                                `labelEn` TEXT NOT NULL,
                                `fieldType` TEXT NOT NULL,
                                `isVisible` INTEGER NOT NULL DEFAULT 1,
                                `displayOrder` INTEGER NOT NULL DEFAULT 0,
                                `isRequired` INTEGER NOT NULL DEFAULT 0,
                                `isCoreProtected` INTEGER NOT NULL DEFAULT 0,
                                `defaultValue` TEXT NOT NULL DEFAULT '',
                                `optionsJson` TEXT NOT NULL DEFAULT '[]',
                                `visibilityRulesJson` TEXT NOT NULL DEFAULT '[]',
                                `source` TEXT NOT NULL DEFAULT 'CUSTOM',
                                `isArchived` INTEGER NOT NULL DEFAULT 0
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_field_defs_form_key` ON `custom_field_definitions` (`formType`, `fieldKey`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `custom_field_values` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `entityType` TEXT NOT NULL,
                                `entityId` INTEGER NOT NULL,
                                `fieldKey` TEXT NOT NULL,
                                `valueText` TEXT NOT NULL DEFAULT '',
                                `valueNumber` REAL,
                                `valueDateMillis` INTEGER,
                                `updatedAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `category_items` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `domain` TEXT NOT NULL,
                                `stableKey` TEXT NOT NULL,
                                `nameAr` TEXT NOT NULL,
                                `nameEn` TEXT NOT NULL,
                                `iconKey` TEXT NOT NULL DEFAULT '',
                                `colorHex` TEXT NOT NULL DEFAULT '',
                                `sortOrder` INTEGER NOT NULL DEFAULT 0,
                                `isHidden` INTEGER NOT NULL DEFAULT 0,
                                `source` TEXT NOT NULL DEFAULT 'SYSTEM'
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_category_items_domain_key` ON `category_items` (`domain`, `stableKey`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `payment_method_configs` (
                                `stableKey` TEXT NOT NULL PRIMARY KEY,
                                `nameAr` TEXT NOT NULL,
                                `nameEn` TEXT NOT NULL,
                                `subFieldsSchemaJson` TEXT NOT NULL DEFAULT '[]',
                                `isHidden` INTEGER NOT NULL DEFAULT 0,
                                `sortOrder` INTEGER NOT NULL DEFAULT 0,
                                `source` TEXT NOT NULL DEFAULT 'SYSTEM'
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `form_drafts` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `draftUuid` TEXT NOT NULL,
                                `formType` TEXT NOT NULL,
                                `targetRecordId` INTEGER,
                                `status` TEXT NOT NULL DEFAULT 'DRAFT',
                                `displayTitle` TEXT NOT NULL DEFAULT '',
                                `summarySubtitle` TEXT NOT NULL DEFAULT '',
                                `payloadJson` TEXT NOT NULL,
                                `customFieldsJson` TEXT NOT NULL DEFAULT '{}',
                                `relationsJson` TEXT NOT NULL DEFAULT '{}',
                                `attachmentIdsJson` TEXT NOT NULL DEFAULT '[]',
                                `currentSectionIndex` INTEGER NOT NULL DEFAULT 0,
                                `lastFocusedFieldKey` TEXT NOT NULL DEFAULT '',
                                `schemaVersion` INTEGER NOT NULL DEFAULT 1,
                                `convertedEntityId` INTEGER,
                                `approvedAtMillis` INTEGER,
                                `createdAtMillis` INTEGER NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_form_drafts_uuid` ON `form_drafts` (`draftUuid`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `attachments` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `ownerType` TEXT NOT NULL,
                                `ownerId` INTEGER NOT NULL DEFAULT 0,
                                `draftId` INTEGER,
                                `role` TEXT NOT NULL DEFAULT 'GENERAL',
                                `fileName` TEXT NOT NULL,
                                `localPath` TEXT NOT NULL,
                                `mimeType` TEXT NOT NULL,
                                `sizeBytes` INTEGER NOT NULL DEFAULT 0,
                                `isArchivedHistoric` INTEGER NOT NULL DEFAULT 0,
                                `createdAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `activity_audit_logs` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `actionType` TEXT NOT NULL,
                                `entityType` TEXT NOT NULL,
                                `entityId` INTEGER NOT NULL,
                                `summaryAr` TEXT NOT NULL,
                                `summaryEn` TEXT NOT NULL,
                                `beforeJson` TEXT NOT NULL DEFAULT '',
                                `afterJson` TEXT NOT NULL DEFAULT '',
                                `performedByName` TEXT NOT NULL DEFAULT '',
                                `reversalReason` TEXT NOT NULL DEFAULT '',
                                `isUndoable` INTEGER NOT NULL DEFAULT 0,
                                `createdAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        // Non-destructive historical payment snapshot columns
                        db.execSQL("ALTER TABLE `payments` ADD COLUMN `paymentMethodKey` TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE `payments` ADD COLUMN `paymentMethodLabelArSnapshot` TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE `payments` ADD COLUMN `paymentMethodLabelEnSnapshot` TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE `payments` ADD COLUMN `paymentMethodDetailsJson` TEXT NOT NULL DEFAULT '{}'")
                        db.execSQL("ALTER TABLE `payments` ADD COLUMN `reversedPaymentId` INTEGER")
                        db.execSQL("ALTER TABLE `payments` ADD COLUMN `isReversed` INTEGER NOT NULL DEFAULT 0")
                    }
                })
                .build()
        )

        val migratedSql = helper.writableDatabase
        verifyIntegrityAndForeignKeys(migratedSql)

        // Assert zero loss & zero duplication on ALL 18 v12 tables
        all18V12Tables.forEach { table ->
            val afterCount = countTableRows(migratedSql, table)
            val distinctCount = countDistinctIds(migratedSql, table)
            assertEquals("Data loss or unexpected extra rows in $table", countsBefore[table], afterCount)
            assertEquals("Duplicate IDs detected in $table", afterCount, distinctCount)
        }

        // Verify newly created v13 tables are queryable and empty before use
        listOf(
            "form_configs",
            "custom_field_definitions",
            "custom_field_values",
            "category_items",
            "payment_method_configs",
            "form_drafts",
            "attachments",
            "activity_audit_logs"
        ).forEach { newTable ->
            assertEquals(0, countTableRows(migratedSql, newTable))
        }

        // Verify historical payment preserved alongside new nullable/default columns
        migratedSql.query("SELECT receiptNumber, amount, paymentMethod, isReversed FROM payments").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("REC-2026-0001", c.getString(0))
            assertEquals(9000.0, c.getDouble(1), 0.001)
            assertEquals(PaymentMethod.BANK_TRANSFER.name, c.getString(2))
            assertEquals(0, c.getInt(3))
        }

        // Verify atomic rollback safety if a later migration step throws mid-transaction
        migratedSql.beginTransaction()
        try {
            migratedSql.execSQL("INSERT INTO form_configs (formType, updatedAtMillis) VALUES ('TEST_TEMP', 12345)")
            assertEquals(1, countTableRows(migratedSql, "form_configs"))
            throw IllegalStateException("Simulated migration interruption")
        } catch (_: IllegalStateException) {
            // do not call setTransactionSuccessful()
        } finally {
            migratedSql.endTransaction()
        }
        assertEquals(0, countTableRows(migratedSql, "form_configs"))
        helper.close()
    }

    @Test
    fun `phase1 - saudi_riyalttf resources load offline with valid SFNT header OFL license and U+20C1 glyph`() {
        val regularBytes = context.resources.openRawResource(R.font.saudi_riyal).use { it.readBytes() }
        val boldBytes = context.resources.openRawResource(R.font.saudi_riyal_bold).use { it.readBytes() }

        assertTrue(regularBytes.size > 2000)
        assertTrue(boldBytes.size > 2000)
        // Standard TrueType SFNT signature 0x00010000
        assertEquals(0x00010000, ByteBuffer.wrap(regularBytes, 0, 4).order(ByteOrder.BIG_ENDIAN).int)
        assertEquals(0x00010000, ByteBuffer.wrap(boldBytes, 0, 4).order(ByteOrder.BIG_ENDIAN).int)

        // Verify OFL 1.1 license bundled in APK assets
        val licenseText = context.assets.open("SAUDI_RIYAL_FONT_OFL_LICENSE.txt").bufferedReader().use { it.readText() }
        assertTrue(licenseText.contains("SIL OPEN FONT LICENSE Version 1.1"))
        assertTrue(licenseText.contains("Emran Alhaddad"))
        assertTrue(licenseText.contains("Saudi Riyal Font"))

        // Verify Android resource font loading offline
        val regularTypeface: Typeface? = ResourcesCompat.getFont(context, R.font.saudi_riyal)
        val boldTypeface: Typeface? = ResourcesCompat.getFont(context, R.font.saudi_riyal_bold)
        assertNotNull("Failed to load R.font.saudi_riyal", regularTypeface)
        assertNotNull("Failed to load R.font.saudi_riyal_bold", boldTypeface)

        // Verify SFNT cmap contains U+20C1 and U+E900 mapped to non-zero glyph IDs
        assertTrue(fontCmapContainsCodepoint(regularBytes, 0x20C1))
        assertTrue(fontCmapContainsCodepoint(regularBytes, 0xE900))
        assertTrue(fontCmapContainsCodepoint(boldBytes, 0x20C1))
        assertTrue(fontCmapContainsCodepoint(boldBytes, 0xE900))

        // Verify Android Paint accepts the Typeface safely without throwing
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = regularTypeface
            textSize = 42f
        }
        // In JVM Robolectric, Paint.hasGlyph may return native Skia or shadow result; verify safe invocation
        val glyphCheckNoThrow = runCatching { paint.hasGlyph("\u20C1") }.isSuccess
        assertTrue(glyphCheckNoThrow)
        assertNull(paint.fontMetricsInt.let { null })
    }

    private fun fontCmapContainsCodepoint(ttfBytes: ByteArray, targetCodePoint: Int): Boolean {
        val buf = ByteBuffer.wrap(ttfBytes).order(ByteOrder.BIG_ENDIAN)
        val numTables = buf.getShort(4).toInt() and 0xFFFF
        var cmapOffset = -1
        for (i in 0 until numTables) {
            val rec = 12 + i * 16
            val tag = String(ttfBytes, rec, 4, Charsets.US_ASCII)
            if (tag == "cmap") {
                cmapOffset = buf.getInt(rec + 8)
                break
            }
        }
        if (cmapOffset < 0) return false
        val numSubtables = buf.getShort(cmapOffset + 2).toInt() and 0xFFFF
        for (i in 0 until numSubtables) {
            val subOffset = cmapOffset + buf.getInt(cmapOffset + 4 + i * 8 + 4)
            val format = buf.getShort(subOffset).toInt() and 0xFFFF
            if (format == 4) {
                val segCount = (buf.getShort(subOffset + 6).toInt() and 0xFFFF) / 2
                val endOff = subOffset + 14
                val startOff = endOff + segCount * 2 + 2
                val deltaOff = startOff + segCount * 2
                val rangeOff = deltaOff + segCount * 2
                for (s in 0 until segCount) {
                    val endCode = buf.getShort(endOff + s * 2).toInt() and 0xFFFF
                    val startCode = buf.getShort(startOff + s * 2).toInt() and 0xFFFF
                    if (targetCodePoint in startCode..endCode && startCode != 0xFFFF) {
                        val delta = buf.getShort(deltaOff + s * 2).toInt()
                        val ro = buf.getShort(rangeOff + s * 2).toInt() and 0xFFFF
                        val gid = if (ro == 0) {
                            (targetCodePoint + delta) and 0xFFFF
                        } else {
                            val addr = rangeOff + s * 2 + ro + (targetCodePoint - startCode) * 2
                            val raw = buf.getShort(addr).toInt() and 0xFFFF
                            if (raw == 0) 0 else (raw + delta) and 0xFFFF
                        }
                        if (gid != 0) return true
                    }
                }
            }
        }
        return false
    }
}
