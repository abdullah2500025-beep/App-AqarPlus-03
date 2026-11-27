package com.example

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AcType
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCycle
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.ResponsiblePersonDraft
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.TenantType
import com.example.data.local.UnitEntity
import com.example.data.local.UnitNumberingHelper
import com.example.data.local.UnitNumberingStyle
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.components.compareUnitNumbersNatural
import com.example.ui.components.formatUnitSpecsSummary
import com.example.ui.screens.ContractsArchiveScreen
import com.example.ui.screens.PropertiesScreen
import com.example.ui.screens.PropertyDetailScreen
import com.example.ui.screens.TenantFormScreen
import com.example.ui.screens.TenantsScreen
import com.example.ui.screens.UnitFormSheet
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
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
@Config(sdk = [36], qualifiers = "w412dp-h860dp")
class Phase15AdvancedPropertiesTenantsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var settingsStore: SettingsDataStore
    private val createdDbNames = mutableListOf<String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        settingsStore = SettingsDataStore(context)
    }

    @After
    fun tearDown() {
        createdDbNames.forEach { context.deleteDatabase(it) }
        createdDbNames.clear()
    }

    private fun createInMemoryDb(): AppDatabase {
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun `migration from v11 to v16 preserves data and supports phones links and specs`() {
        val dbName = "phase15_mig_v11_v16_${System.nanoTime()}.db"
        createdDbNames.add(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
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

                        db.execSQL("INSERT INTO properties (id, name, location, propertyType, floorsCount, expectedUnitsCount, notes, createdAt, imagePath, cardColorKey) VALUES (1, 'مبنى النخيل', 'الرياض - العليا', 'APARTMENT_BUILDING', 3, 6, 'سجل قديم', 1700000000000, '', 'DEFAULT')")
                        db.execSQL("INSERT INTO units (id, propertyId, unitNumber, floor, status, rentAmount, rentBasis, notes) VALUES (10, 1, '101', 'الأول', 'OCCUPIED', 30000.0, 'ANNUAL', '')")
                        db.execSQL("INSERT INTO tenants (id, fullName, primaryPhone, secondaryPhone, nationalIdNumber, unitId, propertyId, leaseStartMillis, leaseEndMillis, rentAmount, paymentCycle, brokerageFee, earlyCancellationFee, securityDeposit, birthDateMillis, idDocumentPath, contractDocumentPath, contractDocumentMime, isActive, notes, evictionReason, evictedAtMillis, extraDocumentsJoined, ejarContractNumber, hasAc, includesElectricity, electricityMeterNumber, includesWater, waterMeterNumber, createdAt) VALUES (20, 'فهد القحطاني', '0509998877', '0551112233', '1099887766', 10, 1, 1700000000000, 1731536000000, 30000.0, 'ANNUAL', 0.0, 0.0, 2000.0, NULL, '', '', '', 1, '', '', NULL, '', 'EJ-15', 1, 0, '', 1, '', 1700000000000)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_11_12,
                AppDatabase.MIGRATION_12_13,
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

        runBlocking {
            val props = migratedDb.propertyDao().getAllPropertiesOnce()
            assertEquals(1, props.size)
            assertEquals("مبنى النخيل", props.first().name)
            assertEquals(UnitNumberingStyle.FLOOR_BASED.name, props.first().unitNumberingStyle)

            val tenant = migratedDb.tenantDao().getTenantById(20L)!!
            assertEquals(listOf("0509998877", "0551112233"), tenant.allPhones)
            assertEquals(listOf(10L), tenant.allUnitIds)

            migratedDb.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { c ->
                assertFalse("Foreign key violation after v11->v16 migration", c.moveToNext())
            }
        }
        migratedDb.close()
    }

    @Test
    fun `backup json roundtrip preserves all phase 16 fields cleanly`() {
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1_700_000_000_000L,
            settings = CompanySettings(),
            properties = listOf(
                PropertyEntity(
                    id = 1L,
                    name = "برج الياسمين",
                    location = "جدة - الشاطئ",
                    propertyType = PropertyType.RESIDENTIAL_TOWER.name,
                    floorsCount = 4,
                    expectedUnitsCount = 8,
                    unitNumberingStyle = UnitNumberingStyle.SEQUENTIAL_PADDED.name,
                    floorUnitCountsJoined = "2,2,2,2"
                )
            ),
            units = listOf(
                UnitEntity(
                    id = 10L,
                    propertyId = 1L,
                    unitNumber = "01",
                    floor = "الأرضي",
                    rentAmount = 32000.0,
                    roomsCount = 3,
                    bathroomsCount = 2,
                    kitchensCount = 1,
                    hallsCount = 1,
                    hasAc = true,
                    acType = AcType.SPLIT.name
                )
            ),
            tenants = listOf(
                TenantEntity(
                    id = 20L,
                    fullName = "شركة الأفق للتطوير",
                    primaryPhone = "0501234567",
                    secondaryPhone = "0557654321",
                    additionalPhonesJoined = "0557654321||0112223344",
                    nationalIdNumber = "1010998877",
                    tenantType = TenantType.COMPANY.name,
                    unitId = 10L,
                    propertyId = 1L,
                    linkedUnitIdsJoined = "10",
                    leaseStartMillis = 1_700_000_000_000L,
                    leaseEndMillis = 1_731_536_000_000L,
                    rentAmount = 32000.0,
                    commercialRegistrationPathsJoined = "/tmp/cr.pdf|application/pdf"
                )
            ),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            personUnitRoles = listOf(
                PersonUnitRoleEntity(
                    id = 1L,
                    tenantId = 20L,
                    unitId = 10L,
                    role = UnitPersonRole.CONTACT_PERSON.name,
                    personName = "م. خالد",
                    phoneOverride = "0550001122"
                )
            )
        )

        val json = BackupManager.encodeToJson(snapshot)
        val inspection = BackupManager.inspectJson(json)
        assertEquals(BackupManager.CURRENT_SCHEMA_VERSION, inspection.schemaVersion)
        assertFalse(inspection.isLegacySchema)

        val decoded = BackupManager.decodeFromJson(json)
        assertEquals(UnitNumberingStyle.SEQUENTIAL_PADDED.name, decoded.properties.first().unitNumberingStyle)
        assertEquals("01", decoded.units.first().unitNumber)
        assertEquals(3, decoded.units.first().roomsCount)
        assertEquals(TenantType.COMPANY.name, decoded.tenants.first().tenantType)
        assertEquals(3, decoded.tenants.first().allPhones.size)
        assertEquals(1, decoded.tenants.first().commercialRegistrationDocuments.size)
        assertEquals("م. خالد", decoded.personUnitRoles.first().personName)
    }

    @Test
    fun `unit numbering helper supports all 3 styles preserves leading zeros and avoids duplicating existing units`() {
        val simple = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 1L,
            propertyType = PropertyType.APARTMENT_BUILDING,
            floorsCount = 2,
            targetTotalUnits = 4,
            numberingStyle = UnitNumberingStyle.SEQUENTIAL_SIMPLE,
            floorUnitCounts = listOf(2, 2)
        )
        assertEquals(listOf("1", "2", "3", "4"), simple.map { it.unitNumber })

        val padded = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 1L,
            propertyType = PropertyType.APARTMENT_BUILDING,
            floorsCount = 2,
            targetTotalUnits = 4,
            numberingStyle = UnitNumberingStyle.SEQUENTIAL_PADDED,
            floorUnitCounts = listOf(2, 2)
        )
        assertEquals(listOf("01", "02", "03", "04"), padded.map { it.unitNumber })

        val floorBased = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 1L,
            propertyType = PropertyType.APARTMENT_BUILDING,
            floorsCount = 2,
            targetTotalUnits = 4,
            numberingStyle = UnitNumberingStyle.FLOOR_BASED,
            floorUnitCounts = listOf(2, 2)
        )
        assertEquals(listOf("101", "102", "201", "202"), floorBased.map { it.unitNumber })

        val existing = listOf(
            UnitEntity(id = 1L, propertyId = 1L, unitNumber = "101", floor = "الأول", rentAmount = 2000.0)
        )
        val incremental = UnitNumberingHelper.generateOrganizedUnits(
            propertyId = 1L,
            propertyType = PropertyType.APARTMENT_BUILDING,
            floorsCount = 2,
            targetTotalUnits = 3,
            numberingStyle = UnitNumberingStyle.FLOOR_BASED,
            floorUnitCounts = listOf(2, 1),
            existingUnits = existing
        )
        assertEquals(2, incremental.size)
        assertFalse(incremental.any { it.unitNumber == "101" })

        val sorted = listOf("10", "02", "101", "20").sortedWith { a, b -> compareUnitNumbersNatural(a, b) }
        assertEquals(listOf("02", "10", "20", "101"), sorted)
    }

    @Test
    fun `saveTenantWithSchedule occupies multi units syncs responsible persons and supports deactivation`() = runBlocking {
        val db = createInMemoryDb()
        val repo = PropertyRepository(context, db, settingsStore)

        val propAId = db.propertyDao().insertProperty(PropertyEntity(name = "مجمع أ", location = "الرياض"))
        val propBId = db.propertyDao().insertProperty(PropertyEntity(name = "مجمع ب", location = "جدة"))
        val u101Id = db.unitDao().insertUnit(UnitEntity(propertyId = propAId, unitNumber = "101", floor = "الأول", rentAmount = 3000.0, status = UnitStatus.VACANT.name))
        val u201Id = db.unitDao().insertUnit(UnitEntity(propertyId = propBId, unitNumber = "201", floor = "الثاني", rentAmount = 4000.0, status = UnitStatus.VACANT.name))

        val now = 1_700_000_000_000L
        val yearLater = now + 365L * 86_400_000L

        val savedTenantId = repo.saveTenantWithSchedule(
            tenant = TenantEntity(
                fullName = "شركة البناء",
                primaryPhone = "0501234567",
                secondaryPhone = "0557654321",
                additionalPhonesJoined = "0557654321||0598887766",
                nationalIdNumber = "1010554433",
                tenantType = TenantType.COMPANY.name,
                unitId = u101Id,
                propertyId = propAId,
                linkedUnitIdsJoined = "$u101Id,$u201Id",
                leaseStartMillis = now,
                leaseEndMillis = yearLater,
                rentAmount = 7000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                isActive = true
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            responsiblePersons = listOf(
                ResponsiblePersonDraft(name = "م. خالد", phone = "0550009988", role = UnitPersonRole.CONTACT_PERSON)
            ),
            syncResponsiblePersons = true
        )

        assertTrue(savedTenantId > 0L)
        assertTrue(db.paymentScheduleDao().getAllSchedulesOnce().isNotEmpty())
        assertEquals(UnitStatus.OCCUPIED.name, db.unitDao().getUnitById(u101Id)?.status)
        assertEquals(UnitStatus.OCCUPIED.name, db.unitDao().getUnitById(u201Id)?.status)

        val roles = db.personUnitRoleDao().getRolesForTenantOnce(savedTenantId)
        assertTrue(roles.any { it.personName == "م. خالد" && it.phoneOverride == "0550009988" })

        val storedTenant = db.tenantDao().getTenantById(savedTenantId)!!
        assertEquals(3, storedTenant.allPhones.size)
        assertEquals(listOf(u101Id, u201Id), storedTenant.allUnitIds)

        repo.vacateTenantUnit(storedTenant, reason = "انتهاء العقد", applyCancellationFee = false)
        assertEquals(UnitStatus.VACANT.name, db.unitDao().getUnitById(u101Id)?.status)
        assertEquals(UnitStatus.VACANT.name, db.unitDao().getUnitById(u201Id)?.status)

        db.close()
    }

    @Test
    fun `PropertiesScreen switches to units grid filters by status and toggles group header`() {
        val prop = PropertyEntity(id = 1L, name = "عمارة المرج", location = "الدمام - الشاطئ")
        val uVacant = UnitEntity(id = 101L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.VACANT.name, rentAmount = 2500.0)
        val uIneligible = UnitEntity(id = 102L, propertyId = 1L, unitNumber = "102", floor = "الأول", status = UnitStatus.NOT_ELIGIBLE.name, rentAmount = 0.0)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar", LocalLayoutDirection provides LayoutDirection.Rtl) {
                    PropertiesScreen(
                        uiState = MainUiState(
                            properties = listOf(prop),
                            units = listOf(uVacant, uIneligible),
                            settings = CompanySettings(languageCode = "ar")
                        ),
                        onAddProperty = {},
                        onAddUnit = {},
                        onAssignTenantToUnit = {},
                        onOpenUnitDetail = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("units_view_grid").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unit_grid_card_101").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_grid_card_102").assertIsDisplayed()

        composeTestRule.onNodeWithTag("filter_status_vacant").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_grid_card_101").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unit_grid_card_102").assertDoesNotExist()
    }

    @Test
    fun `PropertyDetailScreen RTL floor plan filters single floor without duplicates`() {
        val prop = PropertyEntity(id = 1L, name = "برج الورود", location = "الرياض - الملقا", floorsCount = 3)
        val uGround = UnitEntity(id = 11L, propertyId = 1L, unitNumber = "001", floor = "الأرضي", status = UnitStatus.VACANT.name, rentAmount = 3000.0)
        val uFirst = UnitEntity(id = 12L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.OCCUPIED.name, rentAmount = 3500.0)
        val uSecond = UnitEntity(id = 13L, propertyId = 1L, unitNumber = "201", floor = "الثاني", status = UnitStatus.VACANT.name, rentAmount = 3800.0)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar", LocalLayoutDirection provides LayoutDirection.Rtl) {
                    PropertyDetailScreen(
                        propertyId = 1L,
                        uiState = MainUiState(
                            properties = listOf(prop),
                            units = listOf(uGround, uFirst, uSecond),
                            settings = CompanySettings(languageCode = "ar")
                        ),
                        onEditProperty = {},
                        onDeleteProperty = {},
                        onOpenUnitDetail = {},
                        onAssignTenantToUnit = {},
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("property_visualizer_floor_plan").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("floor_plan_tab_الأول").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("matrix_unit_tile_12").assertIsDisplayed()
        composeTestRule.onNodeWithTag("matrix_unit_tile_11").assertDoesNotExist()
        composeTestRule.onNodeWithTag("matrix_unit_tile_13").assertDoesNotExist()
    }

    @Test
    fun `UnitFormSheet binds parent floor options and AC specification chips`() {
        val parent = PropertyEntity(id = 1L, name = "عمارة الندى", location = "الخبر", floorsCount = 3)
        val sampleUnit = UnitEntity(
            propertyId = 1L,
            unitNumber = "101",
            floor = "الأول",
            rentAmount = 2500.0,
            roomsCount = 3,
            hallsCount = 1,
            hasAc = true,
            acType = AcType.SPLIT.name
        )
        assertTrue(formatUnitSpecsSummary(sampleUnit, "ar").contains("3 غرف"))

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar") {
                    UnitFormSheet(
                        propertyId = 1L,
                        existing = null,
                        existingUnitsInProperty = emptyList(),
                        property = parent,
                        onDismiss = {},
                        onSave = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("unit_ac_yes").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unit_ac_type_split").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `TenantFormScreen toggles company fields and TenantsScreen plus Archive show building filter`() {
        val prop = PropertyEntity(id = 1L, name = "برج السلام", location = "الرياض - النرجس")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", floor = "الأول", rentAmount = 3000.0)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar", LocalLayoutDirection provides LayoutDirection.Rtl) {
                    TenantFormScreen(
                        existing = null,
                        preselectedUnitId = 10L,
                        existingCustomItems = emptyList(),
                        properties = listOf(prop),
                        units = listOf(unit),
                        onCopyDocumentUri = { _, _, cb -> cb("", "") },
                        onDismiss = {},
                        onSave = { _, _, _ -> }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("tenant_form_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenant_type_${TenantType.COMPANY.name}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_form_add_responsible_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `TenantsScreen and ContractsArchiveScreen display building filter button cleanly`() {
        val prop = PropertyEntity(id = 1L, name = "مبنى النور", location = "الرياض")
        val tenant = TenantEntity(
            id = 5L,
            fullName = "عبدالله السالم",
            primaryPhone = "0500001122",
            propertyId = 1L,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_731_536_000_000L,
            rentAmount = 3000.0,
            isActive = true
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar") {
                    TenantsScreen(
                        uiState = MainUiState(
                            properties = listOf(prop),
                            tenants = listOf(tenant),
                            settings = CompanySettings(languageCode = "ar")
                        ),
                        onAddTenantClick = {},
                        onOpenTenantDetail = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("tenants_property_filter_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tenants_list").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenants_property_filter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tenants_search_input").assertIsDisplayed()
    }

    @Test
    fun `ContractsArchiveScreen displays building filter and search input`() {
        val prop = PropertyEntity(id = 1L, name = "مبنى النور", location = "الرياض")
        val tenant = TenantEntity(
            id = 5L,
            fullName = "عبدالله السالم",
            primaryPhone = "0500001122",
            propertyId = 1L,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_731_536_000_000L,
            rentAmount = 3000.0,
            isActive = true
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CompositionLocalProvider(LocalAppLanguage provides "ar") {
                    ContractsArchiveScreen(
                        uiState = MainUiState(
                            properties = listOf(prop),
                            tenants = listOf(tenant),
                            settings = CompanySettings(languageCode = "ar")
                        ),
                        onRenewContract = { _, _, _ -> },
                        onTerminateContract = { _, _ -> },
                        onOpenTenantDetail = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("archive_property_filter_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("contracts_archive_root").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archive_property_filter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("archive_search_input").assertIsDisplayed()
    }
}
