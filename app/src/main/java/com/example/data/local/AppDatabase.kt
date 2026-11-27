package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

@Database(
    entities = [
        PropertyEntity::class,
        UnitEntity::class,
        TenantEntity::class,
        CustomScheduleItemEntity::class,
        PaymentEntity::class,
        ExpenseEntity::class,
        MarketingOfferEntity::class,
        MarketingLeadEntity::class,
        TaskEventEntity::class,
        CommunicationTemplateEntity::class,
        UserAccountEntity::class,
        NotificationLogEntity::class,
        LeaseGroupEntity::class,
        LeaseGroupUnitCrossRef::class,
        PersonUnitRoleEntity::class,
        ImportedAttachmentEntity::class,
        ImportBatchEntity::class,
        ImportItemLogEntity::class,
        FormDraftEntity::class,
        PaymentScheduleEntity::class,
        ScheduledInstallmentEntity::class,
        PaymentCollectionTransactionEntity::class,
        ContractScheduleAuditLogEntity::class,
        LegalActionEntity::class,
        LegalActionEventEntity::class,
        ManagedFileEntity::class,
        ContactExportTemplateEntity::class
    ],
    version = 20,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun propertyDao(): PropertyDao
    abstract fun unitDao(): UnitDao
    abstract fun tenantDao(): TenantDao
    abstract fun customScheduleDao(): CustomScheduleDao
    abstract fun paymentDao(): PaymentDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun marketingOfferDao(): MarketingOfferDao
    abstract fun marketingLeadDao(): MarketingLeadDao
    abstract fun taskEventDao(): TaskEventDao
    abstract fun communicationTemplateDao(): CommunicationTemplateDao
    abstract fun contactExportTemplateDao(): ContactExportTemplateDao
    abstract fun userAccountDao(): UserAccountDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun leaseGroupDao(): LeaseGroupDao
    abstract fun personUnitRoleDao(): PersonUnitRoleDao
    abstract fun importedAttachmentDao(): ImportedAttachmentDao
    abstract fun importBatchDao(): ImportBatchDao
    abstract fun formDraftDao(): FormDraftDao
    abstract fun paymentScheduleDao(): PaymentScheduleDao
    abstract fun scheduledInstallmentDao(): ScheduledInstallmentDao
    abstract fun paymentCollectionDao(): PaymentCollectionDao
    abstract fun contractScheduleAuditDao(): ContractScheduleAuditDao
    abstract fun legalActionDao(): LegalActionDao
    abstract fun legalActionEventDao(): LegalActionEventDao
    abstract fun managedFileDao(): ManagedFileDao

    companion object {
        private const val TAG = "AppDatabase"
        internal const val DATABASE_NAME = "emerald_estate_db"
        internal const val CURRENT_DB_VERSION = 20
        internal const val EXPECTED_V12_IDENTITY_HASH = "e3f12a0894d14cdc12c3dc1a60346c2b"
        internal const val EXPECTED_V13_IDENTITY_HASH = "df3b51c7855f1a4b02dd6b68d28ffe1a"
        internal const val EXPECTED_V14_IDENTITY_HASH = "55482358f7b32533ed13e69ad2a56f5e"
        internal const val EXPECTED_V15_IDENTITY_HASH = "b4032648f5229da79546b411e3e3aee3"
        internal const val EXPECTED_V16_IDENTITY_HASH = "2979a1571b3de4db9872a729a7869a1f"
        internal const val EXPECTED_V17_IDENTITY_HASH = "e6e886fbfec3d1b0e04b5871d2d2d643"
        internal const val EXPECTED_V18_IDENTITY_HASH = "bceb71f6a9d334b5492d8cfb2af17742"
        internal const val EXPECTED_V19_IDENTITY_HASH = "d73e292684b916c8e298cc243e9823dd"
        internal const val EXPECTED_V20_IDENTITY_HASH = "c10bd194c65766a14b5fc96b2e8d7577"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS expenses (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        category TEXT NOT NULL,
                        propertyId INTEGER,
                        propertyNameSnapshot TEXT NOT NULL,
                        unitId INTEGER,
                        unitNumberSnapshot TEXT NOT NULL,
                        amount REAL NOT NULL,
                        dateMillis INTEGER NOT NULL,
                        vendorName TEXT NOT NULL,
                        status TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_propertyId ON expenses(propertyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_unitId ON expenses(unitId)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tenants ADD COLUMN securityDeposit REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE tenants ADD COLUMN birthDateMillis INTEGER")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS marketing_offers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        propertyId INTEGER,
                        propertyNameSnapshot TEXT NOT NULL,
                        unitId INTEGER,
                        unitNumberSnapshot TEXT NOT NULL,
                        rentAmount REAL NOT NULL,
                        offerMessage TEXT NOT NULL,
                        photoPathsJoined TEXT NOT NULL,
                        videoPath TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS task_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        category TEXT NOT NULL,
                        dueDateMillis INTEGER NOT NULL,
                        isCompleted INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS communication_templates (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        category TEXT NOT NULL,
                        body TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tenants ADD COLUMN evictionReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tenants ADD COLUMN evictedAtMillis INTEGER")
                db.execSQL("ALTER TABLE tenants ADD COLUMN extraDocumentsJoined TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_accounts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        fullName TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        email TEXT NOT NULL,
                        role TEXT NOT NULL,
                        pinCode TEXT NOT NULL,
                        isCurrent INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tenants ADD COLUMN ejarContractNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tenants ADD COLUMN hasAc INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tenants ADD COLUMN includesElectricity INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tenants ADD COLUMN electricityMeterNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tenants ADD COLUMN includesWater INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tenants ADD COLUMN waterMeterNumber TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE properties ADD COLUMN floorsCount INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE properties ADD COLUMN imagePath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE properties ADD COLUMN cardColorKey TEXT NOT NULL DEFAULT 'DEFAULT'")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS marketing_leads (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        fullName TEXT NOT NULL,
                        primaryPhone TEXT NOT NULL,
                        secondaryPhone TEXT NOT NULL,
                        nationalIdNumber TEXT NOT NULL,
                        birthDateMillis INTEGER,
                        idDocumentPath TEXT NOT NULL,
                        propertyId INTEGER,
                        propertyNameSnapshot TEXT NOT NULL,
                        unitId INTEGER,
                        unitNumberSnapshot TEXT NOT NULL,
                        desiredUnitIdsJoined TEXT NOT NULL,
                        proposedRentAmount REAL NOT NULL,
                        paymentCycle TEXT NOT NULL,
                        customScheduleNote TEXT NOT NULL,
                        brokerageFee REAL NOT NULL,
                        securityDeposit REAL NOT NULL,
                        earlyCancellationFee REAL NOT NULL,
                        status TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        convertedTenantId INTEGER,
                        convertedUnitId INTEGER,
                        convertedUnitNumberSnapshot TEXT NOT NULL,
                        convertedPropertyNameSnapshot TEXT NOT NULL,
                        approvedAtMillis INTEGER,
                        approvalNote TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_marketing_leads_propertyId ON marketing_leads(propertyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_marketing_leads_unitId ON marketing_leads(unitId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_marketing_leads_convertedTenantId ON marketing_leads(convertedTenantId)")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE marketing_offers ADD COLUMN orderedMediaPathsJoined TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notification_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        dedupKey TEXT NOT NULL,
                        notificationId INTEGER NOT NULL,
                        category TEXT NOT NULL,
                        title TEXT NOT NULL,
                        body TEXT NOT NULL,
                        targetRoute TEXT NOT NULL,
                        targetEntityId INTEGER,
                        triggerAtMillis INTEGER NOT NULL,
                        deliveredAtMillis INTEGER NOT NULL,
                        isRead INTEGER NOT NULL,
                        isDismissed INTEGER NOT NULL,
                        systemDelivered INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_notification_logs_dedupKey ON notification_logs(dedupKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notification_logs_category ON notification_logs(category)")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lease_groups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        propertyId INTEGER,
                        title TEXT NOT NULL,
                        rentAmount REAL NOT NULL,
                        currencyCode TEXT NOT NULL,
                        paymentCycle TEXT NOT NULL,
                        dueDayOfMonth INTEGER,
                        dueMonthOfYear INTEGER,
                        reminderHour INTEGER,
                        reminderMinute INTEGER,
                        notes TEXT NOT NULL,
                        sourceSystem TEXT NOT NULL,
                        sourceListId TEXT NOT NULL,
                        sourceTaskId TEXT NOT NULL,
                        sourceBatchId INTEGER,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lease_groups_propertyId ON lease_groups(propertyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lease_groups_sourceBatchId ON lease_groups(sourceBatchId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lease_group_units (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        leaseGroupId INTEGER NOT NULL,
                        unitId INTEGER NOT NULL,
                        FOREIGN KEY(leaseGroupId) REFERENCES lease_groups(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(unitId) REFERENCES units(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_lease_group_units_leaseGroupId_unitId ON lease_group_units(leaseGroupId, unitId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lease_group_units_unitId ON lease_group_units(unitId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS person_unit_roles (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        tenantId INTEGER NOT NULL,
                        unitId INTEGER,
                        leaseGroupId INTEGER,
                        role TEXT NOT NULL,
                        isPrimaryContact INTEGER NOT NULL,
                        whatsappLink TEXT NOT NULL,
                        phoneOverride TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        sourceSystem TEXT NOT NULL,
                        sourceTaskId TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(tenantId) REFERENCES tenants(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(unitId) REFERENCES units(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_person_unit_roles_tenantId ON person_unit_roles(tenantId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_person_unit_roles_unitId ON person_unit_roles(unitId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_person_unit_roles_leaseGroupId ON person_unit_roles(leaseGroupId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS imported_attachments (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        propertyId INTEGER,
                        unitId INTEGER,
                        tenantId INTEGER,
                        leaseGroupId INTEGER,
                        fileName TEXT NOT NULL,
                        localPath TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        category TEXT NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        sha256 TEXT NOT NULL,
                        validationStatus TEXT NOT NULL,
                        failureReason TEXT NOT NULL,
                        externalUrl TEXT NOT NULL,
                        sourceSystem TEXT NOT NULL,
                        sourceListId TEXT NOT NULL,
                        sourceTaskId TEXT NOT NULL,
                        sourceAttachmentId TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_imported_attachments_tenantId ON imported_attachments(tenantId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_imported_attachments_unitId ON imported_attachments(unitId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_imported_attachments_propertyId ON imported_attachments(propertyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_imported_attachments_leaseGroupId ON imported_attachments(leaseGroupId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_imported_attachments_sha256 ON imported_attachments(sha256)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_imported_attachments_sourceAttachmentId ON imported_attachments(sourceAttachmentId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS import_batches (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sourceSystem TEXT NOT NULL,
                        accountEmail TEXT NOT NULL,
                        accountName TEXT NOT NULL,
                        status TEXT NOT NULL,
                        totalItems INTEGER NOT NULL,
                        processedItems INTEGER NOT NULL,
                        importedProperties INTEGER NOT NULL,
                        importedUnits INTEGER NOT NULL,
                        importedTenants INTEGER NOT NULL,
                        importedLeaseGroups INTEGER NOT NULL,
                        importedPayments INTEGER NOT NULL,
                        importedAttachments INTEGER NOT NULL,
                        skippedDuplicates INTEGER NOT NULL,
                        needsReviewCount INTEGER NOT NULL,
                        failedFilesCount INTEGER NOT NULL,
                        rawSnapshotJson TEXT NOT NULL,
                        checkpointJson TEXT NOT NULL,
                        startedAt INTEGER NOT NULL,
                        completedAt INTEGER
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS import_item_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        batchId INTEGER NOT NULL,
                        sourceSystem TEXT NOT NULL,
                        sourceKey TEXT NOT NULL,
                        contentHash TEXT NOT NULL,
                        entityType TEXT NOT NULL,
                        targetEntityId INTEGER,
                        status TEXT NOT NULL,
                        message TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        FOREIGN KEY(batchId) REFERENCES import_batches(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_import_item_logs_batchId ON import_item_logs(batchId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_import_item_logs_sourceSystem_sourceKey ON import_item_logs(sourceSystem, sourceKey)")
            }
        }

        internal val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE properties ADD COLUMN sourceSystem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE properties ADD COLUMN sourceListId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE properties ADD COLUMN sourceKey TEXT")
                db.execSQL("ALTER TABLE properties ADD COLUMN sourceContentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE properties ADD COLUMN lastSyncedAtMillis INTEGER")
                db.execSQL("ALTER TABLE properties ADD COLUMN isManuallyEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_properties_sourceSystem_sourceKey ON properties(sourceSystem, sourceKey)")

                db.execSQL("ALTER TABLE units ADD COLUMN sourceSystem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE units ADD COLUMN sourceListId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE units ADD COLUMN sourceTaskId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE units ADD COLUMN sourceKey TEXT")
                db.execSQL("ALTER TABLE units ADD COLUMN sourceContentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE units ADD COLUMN lastSyncedAtMillis INTEGER")
                db.execSQL("ALTER TABLE units ADD COLUMN isManuallyEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_units_sourceSystem_sourceKey ON units(sourceSystem, sourceKey)")

                db.execSQL("ALTER TABLE tenants ADD COLUMN sourceSystem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tenants ADD COLUMN sourceListId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tenants ADD COLUMN sourceTaskId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tenants ADD COLUMN sourceKey TEXT")
                db.execSQL("ALTER TABLE tenants ADD COLUMN sourceContentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tenants ADD COLUMN lastSyncedAtMillis INTEGER")
                db.execSQL("ALTER TABLE tenants ADD COLUMN isManuallyEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tenants_sourceSystem_sourceKey ON tenants(sourceSystem, sourceKey)")

                db.execSQL("ALTER TABLE payments ADD COLUMN sourceSystem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE payments ADD COLUMN sourceListId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE payments ADD COLUMN sourceTaskId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE payments ADD COLUMN sourceKey TEXT")
                db.execSQL("ALTER TABLE payments ADD COLUMN sourceContentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE payments ADD COLUMN lastSyncedAtMillis INTEGER")
                db.execSQL("ALTER TABLE payments ADD COLUMN isManuallyEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_payments_sourceSystem_sourceKey ON payments(sourceSystem, sourceKey)")

                db.execSQL("ALTER TABLE expenses ADD COLUMN sourceSystem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN sourceListId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN sourceTaskId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN sourceKey TEXT")
                db.execSQL("ALTER TABLE expenses ADD COLUMN sourceContentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN lastSyncedAtMillis INTEGER")
                db.execSQL("ALTER TABLE expenses ADD COLUMN isManuallyEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_expenses_sourceSystem_sourceKey ON expenses(sourceSystem, sourceKey)")

                db.execSQL("ALTER TABLE task_events ADD COLUMN sourceSystem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE task_events ADD COLUMN sourceListId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE task_events ADD COLUMN sourceTaskId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE task_events ADD COLUMN sourceKey TEXT")
                db.execSQL("ALTER TABLE task_events ADD COLUMN sourceContentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE task_events ADD COLUMN lastSyncedAtMillis INTEGER")
                db.execSQL("ALTER TABLE task_events ADD COLUMN isManuallyEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_task_events_sourceSystem_sourceKey ON task_events(sourceSystem, sourceKey)")

                db.execSQL("ALTER TABLE lease_groups ADD COLUMN sourceKey TEXT")
                db.execSQL("ALTER TABLE lease_groups ADD COLUMN sourceContentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE lease_groups ADD COLUMN lastSyncedAtMillis INTEGER")
                db.execSQL("ALTER TABLE lease_groups ADD COLUMN isManuallyEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_lease_groups_sourceSystem_sourceKey ON lease_groups(sourceSystem, sourceKey)")

                db.execSQL("ALTER TABLE person_unit_roles ADD COLUMN sourceKey TEXT")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_person_unit_roles_sourceSystem_sourceKey ON person_unit_roles(sourceSystem, sourceKey)")

                db.execSQL("ALTER TABLE imported_attachments ADD COLUMN sourceKey TEXT")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_imported_attachments_sourceSystem_sourceKey ON imported_attachments(sourceSystem, sourceKey)")
            }
        }

        internal val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `form_drafts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `draftUuid` TEXT NOT NULL,
                        `formType` TEXT NOT NULL,
                        `targetRecordId` INTEGER,
                        `status` TEXT NOT NULL,
                        `displayTitle` TEXT NOT NULL,
                        `summarySubtitle` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `customFieldsJson` TEXT NOT NULL,
                        `relationsJson` TEXT NOT NULL,
                        `attachmentsJson` TEXT NOT NULL,
                        `currentSectionIndex` INTEGER NOT NULL,
                        `lastFocusedFieldKey` TEXT NOT NULL,
                        `schemaVersion` INTEGER NOT NULL,
                        `convertedEntityId` INTEGER,
                        `approvedAtMillis` INTEGER,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_form_drafts_draftUuid` ON `form_drafts` (`draftUuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_form_drafts_formType_status` ON `form_drafts` (`formType`, `status`)")
            }
        }

        internal val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Migration13To14Executor.execute(db)
            }
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            columnDefinition: String
        ) {
            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) existingColumns.add(cursor.getString(nameIdx))
                }
            }
            if (columnName !in existingColumns) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDefinition")
            }
        }

        internal val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "properties", "city", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "properties", "district", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "properties", "hideIneligibleUnits", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "properties", "unitNumberingStyle", "TEXT NOT NULL DEFAULT 'FLOOR_BASED'")
                addColumnIfMissing(db, "properties", "floorUnitCountsJoined", "TEXT NOT NULL DEFAULT ''")

                addColumnIfMissing(db, "units", "roomsCount", "INTEGER")
                addColumnIfMissing(db, "units", "bathroomsCount", "INTEGER")
                addColumnIfMissing(db, "units", "kitchensCount", "INTEGER")
                addColumnIfMissing(db, "units", "hallsCount", "INTEGER")
                addColumnIfMissing(db, "units", "hasAc", "INTEGER")
                addColumnIfMissing(db, "units", "acType", "TEXT NOT NULL DEFAULT ''")
            }
        }

        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "tenants", "tenantType", "TEXT NOT NULL DEFAULT 'INDIVIDUAL'")
                addColumnIfMissing(db, "tenants", "additionalPhonesJoined", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tenants", "linkedUnitIdsJoined", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tenants", "idDocumentPathsJoined", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tenants", "contractDocumentPathsJoined", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tenants", "commercialRegistrationPathsJoined", "TEXT NOT NULL DEFAULT ''")

                addColumnIfMissing(db, "person_unit_roles", "personName", "TEXT NOT NULL DEFAULT ''")
            }
        }

        internal val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `legal_actions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tenantId` INTEGER NOT NULL,
                        `propertyId` INTEGER,
                        `unitId` INTEGER,
                        `leaseGroupId` INTEGER,
                        `ejarContractNumberSnapshot` TEXT NOT NULL,
                        `unitNumberSnapshot` TEXT NOT NULL,
                        `propertyNameSnapshot` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `caseOrRequestNumber` TEXT NOT NULL,
                        `authorityName` TEXT NOT NULL,
                        `financialPeriodLabel` TEXT NOT NULL,
                        `periodStartMillis` INTEGER,
                        `periodEndMillis` INTEGER,
                        `claimedAmount` REAL NOT NULL,
                        `linkedInstallmentIdsJoined` TEXT NOT NULL,
                        `linkedPaymentIdsJoined` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `actionDateMillis` INTEGER NOT NULL,
                        `nextFollowUpDateMillis` INTEGER,
                        `closedAtMillis` INTEGER,
                        `notes` TEXT NOT NULL,
                        `attachmentsJoined` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`tenantId`) REFERENCES `tenants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_actions_tenantId` ON `legal_actions` (`tenantId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_actions_propertyId` ON `legal_actions` (`propertyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_actions_unitId` ON `legal_actions` (`unitId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_actions_status` ON `legal_actions` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_actions_actionDateMillis` ON `legal_actions` (`actionDateMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `legal_action_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `legalActionId` INTEGER NOT NULL,
                        `tenantId` INTEGER NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `eventTitle` TEXT NOT NULL,
                        `stageStatus` TEXT NOT NULL,
                        `resultSummary` TEXT NOT NULL,
                        `eventDateMillis` INTEGER NOT NULL,
                        `nextFollowUpDateMillis` INTEGER,
                        `notes` TEXT NOT NULL,
                        `attachmentsJoined` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`legalActionId`) REFERENCES `legal_actions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_action_events_legalActionId` ON `legal_action_events` (`legalActionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_action_events_tenantId` ON `legal_action_events` (`tenantId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_action_events_eventDateMillis` ON `legal_action_events` (`eventDateMillis`)")
            }
        }

        internal val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "payment_schedules", "planSequence", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "payments", "scheduleId", "INTEGER")
                addColumnIfMissing(db, "payments", "installmentId", "INTEGER")
                addColumnIfMissing(db, "payments", "installmentCode", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "payments", "issuedByName", "TEXT NOT NULL DEFAULT ''")

                // Assign deterministic sequential planSequence numbers to existing schedules
                val scheduleIdsOrdered = mutableListOf<Long>()
                val existingPlanSeq = mutableMapOf<Long, Int>()
                db.query("SELECT id, planSequence FROM payment_schedules ORDER BY createdAtMillis ASC, id ASC").use { cursor ->
                    while (cursor.moveToNext()) {
                        val sid = cursor.getLong(0)
                        val seq = cursor.getInt(1)
                        scheduleIdsOrdered.add(sid)
                        existingPlanSeq[sid] = seq
                    }
                }
                var maxAssigned = existingPlanSeq.values.maxOrNull()?.coerceAtLeast(0) ?: 0
                for (sid in scheduleIdsOrdered) {
                    val current = existingPlanSeq[sid] ?: 0
                    val resolvedSeq = if (current > 0) current else {
                        maxAssigned += 1
                        maxAssigned
                    }
                    existingPlanSeq[sid] = resolvedSeq
                    if (current <= 0) {
                        db.execSQL("UPDATE payment_schedules SET planSequence = $resolvedSeq WHERE id = $sid")
                    }
                }

                // Backfill payment linkage & planSequence/installmentIndex from scheduled_installments
                db.query(
                    """
                    SELECT si.id, si.scheduleId, si.periodIndex, si.legacyPaymentId
                    FROM scheduled_installments si
                    WHERE si.legacyPaymentId IS NOT NULL
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val instId = cursor.getLong(0)
                        val schId = if (cursor.isNull(1)) null else cursor.getLong(1)
                        val periodIdx = cursor.getInt(2).coerceAtLeast(1)
                        val payId = cursor.getLong(3)
                        val planSeq = schId?.let { existingPlanSeq[it] } ?: 0
                        val code = if (planSeq > 0) "$planSeq/$periodIdx" else ""
                        val schSql = schId?.toString() ?: "NULL"
                        db.execSQL(
                            "UPDATE payments SET scheduleId = COALESCE(scheduleId, $schSql), installmentId = COALESCE(installmentId, $instId), installmentCode = CASE WHEN installmentCode = '' THEN '$code' ELSE installmentCode END WHERE id = $payId"
                        )
                    }
                }

                // Also backfill payments linked via payment_collection_transactions (e.g. split partial receipts)
                db.query(
                    """
                    SELECT pct.legacyPaymentId, pct.installmentId, si.scheduleId, si.periodIndex
                    FROM payment_collection_transactions pct
                    INNER JOIN scheduled_installments si ON si.id = pct.installmentId
                    WHERE pct.legacyPaymentId IS NOT NULL AND pct.installmentId IS NOT NULL
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val payId = cursor.getLong(0)
                        val instId = cursor.getLong(1)
                        val schId = if (cursor.isNull(2)) null else cursor.getLong(2)
                        val periodIdx = cursor.getInt(3).coerceAtLeast(1)
                        val planSeq = schId?.let { existingPlanSeq[it] } ?: 0
                        val code = if (planSeq > 0) "$planSeq/$periodIdx" else ""
                        val schSql = schId?.toString() ?: "NULL"
                        db.execSQL(
                            "UPDATE payments SET scheduleId = COALESCE(scheduleId, $schSql), installmentId = COALESCE(installmentId, $instId), installmentCode = CASE WHEN installmentCode = '' THEN '$code' ELSE installmentCode END WHERE id = $payId"
                        )
                    }
                }
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `managed_files` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `thumbnailPath` TEXT NOT NULL,
                        `originalSha256` TEXT NOT NULL,
                        `currentSha256` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `fileCategory` TEXT NOT NULL,
                        `originalSizeBytes` INTEGER NOT NULL,
                        `optimizedSizeBytes` INTEGER NOT NULL,
                        `isOptimized` INTEGER NOT NULL,
                        `isCompressedBeforeEncrypt` INTEGER NOT NULL,
                        `isEncryptedAtRest` INTEGER NOT NULL,
                        `duplicateHitCount` INTEGER NOT NULL,
                        `deduplicatedSavedBytes` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_managed_files_filePath` ON `managed_files` (`filePath`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_managed_files_originalSha256` ON `managed_files` (`originalSha256`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_managed_files_currentSha256` ON `managed_files` (`currentSha256`)")
            }
        }

        internal val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `contact_export_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `namePattern` TEXT NOT NULL,
                        `companyPattern` TEXT NOT NULL,
                        `notesPattern` TEXT NOT NULL,
                        `phonePattern` TEXT NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_contact_export_templates_isDefault` ON `contact_export_templates` (`isDefault`)"
                )
            }
        }

        internal val V14_INTEGRITY_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                Migration13To14Executor.installIntegrityTriggers(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                if (db.version >= 14) {
                    Migration13To14Executor.installIntegrityTriggers(db)
                }
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE?.let { return@synchronized it }
                val appContext = context.applicationContext
                val legacyStagingFile = prepareLegacySnapshotIfIncompatible(appContext)
                val instance = Room.databaseBuilder(
                    appContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addCallback(V14_INTEGRITY_CALLBACK)
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_19_20
                    )
                    .build()
                if (legacyStagingFile != null) {
                    migrateRowsFromLegacySnapshot(instance, legacyStagingFile)
                }
                INSTANCE = instance
                instance
            }
        }

        @VisibleForTesting
        internal fun resetInstanceForTest() {
            synchronized(this) {
                runCatching { INSTANCE?.close() }
                INSTANCE = null
            }
        }

        private fun prepareLegacySnapshotIfIncompatible(appContext: Context): File? {
            val dbFile = appContext.getDatabasePath(DATABASE_NAME)
            val stagingFile = File(dbFile.parentFile ?: appContext.filesDir, "${DATABASE_NAME}_legacy_reconcile.db")
            deleteSqliteAuxFiles(stagingFile)
            if (!dbFile.exists() || dbFile.length() == 0L) {
                return null
            }

            var rawDb: SQLiteDatabase? = null
            return try {
                rawDb = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE)
                val userVersion = rawDb.version
                if (userVersion in 1 until 12) {
                    // Valid v1..v11 schema: leave untouched for Room MIGRATION_1_2..MIGRATION_12_13
                    return null
                }

                val diskHash = runCatching {
                    rawDb.rawQuery(
                        "SELECT identity_hash FROM room_master_table WHERE id = 42 LIMIT 1",
                        null
                    ).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull()

                if (userVersion == 12 && diskHash == EXPECTED_V12_IDENTITY_HASH) {
                    // Canonical v12 schema: leave untouched for Room MIGRATION_12_13 -> MIGRATION_13_14
                    return null
                }

                if (userVersion == 13 && diskHash == EXPECTED_V13_IDENTITY_HASH) {
                    // Canonical v13 schema: leave untouched for Room MIGRATION_13_14
                    return null
                }

                if (userVersion == 14 && diskHash == EXPECTED_V14_IDENTITY_HASH) {
                    // Canonical v14 schema: leave untouched for Room MIGRATION_14_15
                    return null
                }

                if (userVersion == 15 && diskHash == EXPECTED_V15_IDENTITY_HASH) {
                    // Canonical v15 schema: leave untouched for Room MIGRATION_15_16
                    return null
                }

                if (userVersion == 16 && diskHash == EXPECTED_V16_IDENTITY_HASH) {
                    // Canonical v16 schema: leave untouched for Room MIGRATION_16_17
                    return null
                }

                if (userVersion == 17 && diskHash == EXPECTED_V17_IDENTITY_HASH) {
                    // Canonical v17 schema: leave untouched for Room MIGRATION_17_18
                    return null
                }

                if (userVersion == 18 && diskHash == EXPECTED_V18_IDENTITY_HASH) {
                    // Canonical v18 schema: leave untouched for Room MIGRATION_18_19
                    return null
                }

                if (userVersion == 19 && diskHash == EXPECTED_V19_IDENTITY_HASH) {
                    // Canonical v19 schema: leave untouched for Room MIGRATION_19_20
                    return null
                }

                if (userVersion == CURRENT_DB_VERSION && diskHash == EXPECTED_V20_IDENTITY_HASH) {
                    return null
                }

                Log.w(
                    TAG,
                    "Detected incompatible Room schema (version=$userVersion, hash=$diskHash, expected=$EXPECTED_V20_IDENTITY_HASH). Staging snapshot for reconciliation."
                )
                runCatching {
                    rawDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                }
                rawDb.close()
                rawDb = null

                dbFile.copyTo(stagingFile, overwrite = true)
                appContext.deleteDatabase(DATABASE_NAME)
                stagingFile
            } catch (e: Exception) {
                Log.e(TAG, "Failed inspecting existing database; resetting to clean Room schema.", e)
                runCatching { rawDb?.close() }
                rawDb = null
                runCatching {
                    if (dbFile.exists() && !stagingFile.exists()) {
                        dbFile.copyTo(stagingFile, overwrite = true)
                    }
                }
                appContext.deleteDatabase(DATABASE_NAME)
                if (stagingFile.exists()) stagingFile else null
            } finally {
                runCatching { rawDb?.close() }
            }
        }

        private fun deleteSqliteAuxFiles(baseFile: File) {
            baseFile.delete()
            File("${baseFile.path}-wal").delete()
            File("${baseFile.path}-shm").delete()
            File("${baseFile.path}-journal").delete()
        }

        private data class TargetColumnMeta(
            val name: String,
            val type: String,
            val notNull: Boolean
        )

        private fun migrateRowsFromLegacySnapshot(instance: AppDatabase, legacyStagingFile: File) {
            val targetDb = instance.openHelper.writableDatabase
            var legacyDb: SQLiteDatabase? = null
            try {
                legacyDb = SQLiteDatabase.openDatabase(
                    legacyStagingFile.path,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                )
                val legacyTables = mutableSetOf<String>()
                legacyDb.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        legacyTables.add(c.getString(0))
                    }
                }

                val orderedTargetTables = listOf(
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
                    "import_item_logs",
                    "form_drafts",
                    "payment_schedules",
                    "scheduled_installments",
                    "payment_collection_transactions",
                    "contract_schedule_audit_logs",
                    "legal_actions",
                    "legal_action_events",
                    "managed_files",
                    "contact_export_templates"
                )

                targetDb.execSQL("PRAGMA foreign_keys = OFF")
                targetDb.beginTransaction()
                try {
                    for (tableName in orderedTargetTables) {
                        if (tableName !in legacyTables) continue
                        copyTableRows(
                            legacyDb = legacyDb,
                            targetDb = targetDb,
                            tableName = tableName
                        )
                    }
                    cleanupOrphanedForeignKeys(targetDb)
                    targetDb.setTransactionSuccessful()
                } finally {
                    targetDb.endTransaction()
                    targetDb.execSQL("PRAGMA foreign_keys = ON")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Legacy row reconciliation failed; keeping clean canonical v13 schema.", e)
            } finally {
                runCatching { legacyDb?.close() }
                deleteSqliteAuxFiles(legacyStagingFile)
            }
        }

        private fun copyTableRows(
            legacyDb: SQLiteDatabase,
            targetDb: SupportSQLiteDatabase,
            tableName: String
        ) {
            val targetColumns = mutableListOf<TargetColumnMeta>()
            targetDb.query("PRAGMA table_info(`$tableName`)").use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                val typeIdx = c.getColumnIndexOrThrow("type")
                val notNullIdx = c.getColumnIndexOrThrow("notnull")
                while (c.moveToNext()) {
                    targetColumns.add(
                        TargetColumnMeta(
                            name = c.getString(nameIdx),
                            type = c.getString(typeIdx),
                            notNull = c.getInt(notNullIdx) != 0
                        )
                    )
                }
            }
            if (targetColumns.isEmpty()) return

            val legacyColumns = mutableSetOf<String>()
            legacyDb.rawQuery("PRAGMA table_info(`$tableName`)", null).use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) {
                    legacyColumns.add(c.getString(nameIdx))
                }
            }
            if (legacyColumns.isEmpty()) return

            val whereClause = if ("isDeleted" in legacyColumns) {
                " WHERE COALESCE(isDeleted, 0) = 0"
            } else {
                ""
            }

            legacyDb.rawQuery("SELECT * FROM `$tableName`$whereClause", null).use { cursor ->
                val cursorIndexByName = targetColumns.associate { col ->
                    col.name to cursor.getColumnIndex(col.name)
                }
                while (cursor.moveToNext()) {
                    val values = ContentValues(targetColumns.size)
                    for (col in targetColumns) {
                        val srcIdx = cursorIndexByName[col.name] ?: -1
                        if (srcIdx >= 0) {
                            when (cursor.getType(srcIdx)) {
                                Cursor.FIELD_TYPE_NULL -> {
                                    if (col.notNull) {
                                        putDefaultForMissingColumn(values, tableName, col)
                                    } else {
                                        values.putNull(col.name)
                                    }
                                }
                                Cursor.FIELD_TYPE_INTEGER -> values.put(col.name, cursor.getLong(srcIdx))
                                Cursor.FIELD_TYPE_FLOAT -> values.put(col.name, cursor.getDouble(srcIdx))
                                Cursor.FIELD_TYPE_STRING -> {
                                    val strVal = cursor.getString(srcIdx)
                                    if (col.name == "sourceKey" && strVal.isBlank()) {
                                        values.putNull(col.name)
                                    } else {
                                        values.put(col.name, strVal)
                                    }
                                }
                                Cursor.FIELD_TYPE_BLOB -> values.put(col.name, cursor.getBlob(srcIdx))
                            }
                        } else if (col.notNull) {
                            putDefaultForMissingColumn(values, tableName, col)
                        }
                    }
                    targetDb.insert(tableName, SQLiteDatabase.CONFLICT_IGNORE, values)
                }
            }
        }

        private fun putDefaultForMissingColumn(
            values: ContentValues,
            tableName: String,
            col: TargetColumnMeta
        ) {
            when (col.name) {
                "propertyType" -> values.put(col.name, PropertyType.APARTMENT_BUILDING.name)
                "floorsCount", "expectedUnitsCount" -> values.put(col.name, 1)
                "cardColorKey" -> values.put(col.name, PropertyCardColor.DEFAULT.name)
                "unitNumberingStyle" -> values.put(col.name, UnitNumberingStyle.FLOOR_BASED.name)
                "hideIneligibleUnits" -> values.put(col.name, 0)
                "tenantType" -> values.put(col.name, TenantType.INDIVIDUAL.name)
                "floor" -> values.put(col.name, "الأرضي")
                "status" -> values.put(
                    col.name,
                    when (tableName) {
                        "units" -> UnitStatus.VACANT.name
                        "payments" -> PaymentStatus.PAID.name
                        "expenses" -> ExpenseStatus.PAID.name
                        "marketing_leads" -> LeadStatus.NEW.name
                        "import_batches" -> "COMPLETED"
                        else -> ""
                    }
                )
                "rentBasis" -> values.put(col.name, RentBasis.ANNUAL.name)
                "paymentCycle" -> values.put(col.name, PaymentCycle.MONTHLY.name)
                "isActive" -> values.put(col.name, 1)
                "category" -> values.put(
                    col.name,
                    when (tableName) {
                        "payments" -> PaymentCategory.RENT.name
                        "expenses" -> ExpenseCategory.MAINTENANCE.name
                        "task_events" -> TaskCategory.GENERAL.name
                        "communication_templates" -> TemplateCategory.CUSTOM.name
                        "notification_logs" -> NotificationCategory.RENT_PAYMENT.name
                        "imported_attachments" -> "GENERAL"
                        else -> ""
                    }
                )
                "paymentMethod" -> values.put(col.name, PaymentMethod.BANK_TRANSFER.name)
                "currencyCode" -> values.put(col.name, "SAR")
                "mimeType" -> values.put(col.name, "application/octet-stream")
                "validationStatus" -> values.put(col.name, "VERIFIED")
                "role" -> values.put(
                    col.name,
                    when (tableName) {
                        "user_accounts" -> UserRole.OWNER.name
                        "person_unit_roles" -> UnitPersonRole.TENANT.name
                        else -> ""
                    }
                )
                "createdAt", "updatedAt", "startedAt", "dueDateMillis", "dateMillis", "leaseStartMillis", "leaseEndMillis" ->
                    values.put(col.name, System.currentTimeMillis())
                else -> when {
                    col.type.contains("INT", ignoreCase = true) -> values.put(col.name, 0L)
                    col.type.contains("REAL", ignoreCase = true) ||
                        col.type.contains("FLOA", ignoreCase = true) ||
                        col.type.contains("DOUB", ignoreCase = true) -> values.put(col.name, 0.0)
                    else -> values.put(col.name, "")
                }
            }
        }

        private fun cleanupOrphanedForeignKeys(db: SupportSQLiteDatabase) {
            db.execSQL("DELETE FROM units WHERE propertyId NOT IN (SELECT id FROM properties)")
            db.execSQL("UPDATE tenants SET unitId = NULL WHERE unitId IS NOT NULL AND unitId NOT IN (SELECT id FROM units)")
            db.execSQL("DELETE FROM custom_schedules WHERE tenantId NOT IN (SELECT id FROM tenants)")
            db.execSQL("DELETE FROM lease_group_units WHERE leaseGroupId NOT IN (SELECT id FROM lease_groups) OR unitId NOT IN (SELECT id FROM units)")
            db.execSQL("DELETE FROM person_unit_roles WHERE tenantId NOT IN (SELECT id FROM tenants) OR (unitId IS NOT NULL AND unitId NOT IN (SELECT id FROM units))")
            db.execSQL("DELETE FROM import_item_logs WHERE batchId NOT IN (SELECT id FROM import_batches)")
            db.execSQL("DELETE FROM payment_schedules WHERE tenantId NOT IN (SELECT id FROM tenants)")
            db.execSQL("UPDATE scheduled_installments SET scheduleId = NULL WHERE scheduleId IS NOT NULL AND scheduleId NOT IN (SELECT id FROM payment_schedules)")
            db.execSQL("UPDATE payment_collection_transactions SET installmentId = NULL, allocationStatus = 'UNALLOCATED_REVIEW' WHERE installmentId IS NOT NULL AND installmentId NOT IN (SELECT id FROM scheduled_installments)")
            db.execSQL("UPDATE contract_schedule_audit_logs SET scheduleId = NULL WHERE scheduleId IS NOT NULL AND scheduleId NOT IN (SELECT id FROM payment_schedules)")
            db.execSQL("DELETE FROM legal_actions WHERE tenantId NOT IN (SELECT id FROM tenants)")
            db.execSQL("UPDATE legal_actions SET propertyId = NULL WHERE propertyId IS NOT NULL AND propertyId NOT IN (SELECT id FROM properties)")
            db.execSQL("UPDATE legal_actions SET unitId = NULL WHERE unitId IS NOT NULL AND unitId NOT IN (SELECT id FROM units)")
            db.execSQL("DELETE FROM legal_action_events WHERE legalActionId NOT IN (SELECT id FROM legal_actions)")
        }
    }
}
