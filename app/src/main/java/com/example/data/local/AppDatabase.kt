package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Properties
import kotlin.math.abs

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

    data class DatabaseRecoveryDiagnostics(
        val failureMessage: String,
        val reconcileStatus: String,
        val stateFailureReason: String,
        val sourceVersion: Int,
        val sourceIdentityHash: String,
        val updatedAtMillis: Long,
        val stagingFilePath: String?,
        val stagingSizeBytes: Long,
        val liveDatabasePath: String?,
        val liveDatabaseSizeBytes: Long
    ) {
        val hasStagingSnapshot: Boolean
            get() = !stagingFilePath.isNullOrBlank() && stagingSizeBytes > 0L

        val hasLiveDatabase: Boolean
            get() = !liveDatabasePath.isNullOrBlank() && liveDatabaseSizeBytes > 0L
    }

    enum class RestoreTxPhase {
        PROMOTING_DB,
        DB_PROMOTED,
        ATTACHMENTS_PROMOTED,
        DB_VERIFIED,
        SETTINGS_COMMITTED,
        ROLLING_BACK
    }

    data class RestoreTransactionJournal(
        val txId: String,
        val phase: RestoreTxPhase,
        val archiveDirPath: String,
        val liveBatchDirPath: String = "",
        val previousSettingsSnapshotPath: String = "",
        val updatedAtMillis: Long = System.currentTimeMillis()
    )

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

        @Volatile
        private var VERIFIED_INSTANCE: AppDatabase? = null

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

        @VisibleForTesting
        internal var copyDatabaseToStagingHook: ((source: File, destTemp: File) -> Unit)? = null

        @VisibleForTesting
        internal var verifyStagingHook: ((stagingCandidate: File) -> Unit)? = null

        @VisibleForTesting
        internal var afterStagingCreatedHook: ((stagingFile: File) -> Unit)? = null

        @VisibleForTesting
        internal var midTransferFailureHook: ((tableName: String) -> Unit)? = null

        @VisibleForTesting
        internal var postTransferVerificationHook: ((targetDb: SupportSQLiteDatabase) -> Unit)? = null

        @VisibleForTesting
        internal fun stagingFileFor(context: Context): File {
            val dbFile = context.applicationContext.getDatabasePath(DATABASE_NAME)
            return File(dbFile.parentFile ?: context.applicationContext.filesDir, "${DATABASE_NAME}_legacy_reconcile.db")
        }

        @VisibleForTesting
        internal fun stagingTempFileFor(context: Context): File {
            val dbFile = context.applicationContext.getDatabasePath(DATABASE_NAME)
            return File(dbFile.parentFile ?: context.applicationContext.filesDir, "${DATABASE_NAME}_legacy_reconcile.tmp.db")
        }

        @VisibleForTesting
        internal fun reconcileStateFileFor(context: Context): File {
            val dbFile = context.applicationContext.getDatabasePath(DATABASE_NAME)
            return File(dbFile.parentFile ?: context.applicationContext.filesDir, "${DATABASE_NAME}_legacy_reconcile.state")
        }

        @VisibleForTesting
        internal var promoteRecoveryDatabaseHook: ((tempTarget: File) -> Unit)? = null

        @VisibleForTesting
        internal var rollbackArchivePrepareHook: ((archiveDir: File, stagedFiles: Map<File, File>) -> Unit)? = null

        @VisibleForTesting
        internal var rollbackArchivePromoteHook: ((dest: File) -> Unit)? = null

        @VisibleForTesting
        internal fun restoreTransactionJournalFileFor(context: Context): File {
            val appContext = context.applicationContext
            val dbFile = appContext.getDatabasePath(DATABASE_NAME)
            return File(dbFile.parentFile ?: appContext.filesDir, "${DATABASE_NAME}_restore_tx.journal")
        }

        @VisibleForTesting
        internal fun clearLegacyReconcileHooksForTest() {
            copyDatabaseToStagingHook = null
            verifyStagingHook = null
            afterStagingCreatedHook = null
            midTransferFailureHook = null
            postTransferVerificationHook = null
            promoteRecoveryDatabaseHook = null
            rollbackArchivePrepareHook = null
            rollbackArchivePromoteHook = null
        }

        fun getInstance(context: Context): AppDatabase = initializeAndVerify(context)

        private fun getOrBuildInstanceLocked(appContext: Context): AppDatabase {
            INSTANCE?.let { existing ->
                if (existing.isOpen) return existing
                runCatching { existing.close() }
                INSTANCE = null
                VERIFIED_INSTANCE = null
            }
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
            return try {
                if (legacyStagingFile != null) {
                    migrateRowsFromLegacySnapshot(appContext, instance, legacyStagingFile)
                }
                INSTANCE = instance
                instance
            } catch (e: Exception) {
                Log.e(TAG, "Failed initializing database instance cleanly.", e)
                runCatching { instance.close() }
                INSTANCE = null
                VERIFIED_INSTANCE = null
                throw e
            }
        }

        @VisibleForTesting
        internal fun resetInstanceForTest() {
            synchronized(this) {
                runCatching { INSTANCE?.close() }
                INSTANCE = null
                VERIFIED_INSTANCE = null
            }
        }

        private enum class ReconcileStatus {
            NONE,
            IN_PROGRESS,
            FAILED,
            COMPLETED
        }

        private data class ReconcileState(
            val status: ReconcileStatus = ReconcileStatus.NONE,
            val failureReason: String = "",
            val sourceVersion: Int = 0,
            val sourceIdentityHash: String = "",
            val updatedAtMillis: Long = 0L
        )

        private fun readReconcileState(stateFile: File): ReconcileState {
            if (!stateFile.exists() || stateFile.length() == 0L) {
                return ReconcileState()
            }
            return runCatching {
                val props = Properties()
                FileInputStream(stateFile).use { props.load(it) }
                val status = runCatching {
                    ReconcileStatus.valueOf(props.getProperty("status", ReconcileStatus.NONE.name))
                }.getOrDefault(ReconcileStatus.NONE)
                ReconcileState(
                    status = status,
                    failureReason = props.getProperty("failureReason", ""),
                    sourceVersion = props.getProperty("sourceVersion", "0").toIntOrNull() ?: 0,
                    sourceIdentityHash = props.getProperty("sourceIdentityHash", ""),
                    updatedAtMillis = props.getProperty("updatedAtMillis", "0").toLongOrNull() ?: 0L
                )
            }.getOrDefault(ReconcileState())
        }

        private fun writeReconcileState(
            stateFile: File,
            status: ReconcileStatus,
            failureReason: String = "",
            sourceVersion: Int = 0,
            sourceIdentityHash: String = ""
        ) {
            runCatching {
                stateFile.parentFile?.mkdirs()
                val props = Properties().apply {
                    setProperty("status", status.name)
                    setProperty("failureReason", failureReason)
                    setProperty("sourceVersion", sourceVersion.toString())
                    setProperty("sourceIdentityHash", sourceIdentityHash)
                    setProperty("updatedAtMillis", System.currentTimeMillis().toString())
                }
                val tempStateFile = File(stateFile.parentFile, "${stateFile.name}.tmp")
                FileOutputStream(tempStateFile).use { out ->
                    props.store(out, "AqarPlus legacy reconciliation state")
                    out.fd.sync()
                }
                if (stateFile.exists()) {
                    stateFile.delete()
                }
                if (!tempStateFile.renameTo(stateFile)) {
                    tempStateFile.copyTo(stateFile, overwrite = true)
                    tempStateFile.delete()
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed writing reconcile state file ${stateFile.path}", err)
            }
        }

        private fun prepareLegacySnapshotIfIncompatible(appContext: Context): File? {
            val dbFile = appContext.getDatabasePath(DATABASE_NAME)
            val dbDir = dbFile.parentFile ?: appContext.filesDir
            val stagingFile = stagingFileFor(appContext)
            val stagingTempFile = stagingTempFileFor(appContext)
            val stateFile = reconcileStateFileFor(appContext)

            // Only clean up incomplete temp copies; NEVER delete an existing stagingFile blindly at startup.
            deleteSqliteAuxFiles(stagingTempFile)

            val priorState = readReconcileState(stateFile)
            if (stagingFile.exists()) {
                if (priorState.status == ReconcileStatus.COMPLETED &&
                    dbFile.exists() &&
                    dbFile.length() > 0L &&
                    isCanonicalV20DatabaseIntact(dbFile)
                ) {
                    deleteSqliteAuxFiles(stagingFile)
                    stateFile.delete()
                    return null
                }

                val shouldResumeFromStaging =
                    priorState.status == ReconcileStatus.IN_PROGRESS ||
                        priorState.status == ReconcileStatus.FAILED ||
                        !dbFile.exists() ||
                        dbFile.length() == 0L ||
                        isDatabaseEmptyOfUserData(dbFile)

                if (shouldResumeFromStaging) {
                    return try {
                        verifyStagingSnapshot(stagingFile)
                        verifyStagingHook?.invoke(stagingFile)
                        // Only remove partial/empty live DB once stagingFile is verified intact.
                        if (dbFile.exists()) {
                            appContext.deleteDatabase(DATABASE_NAME)
                        }
                        writeReconcileState(
                            stateFile = stateFile,
                            status = ReconcileStatus.IN_PROGRESS,
                            sourceVersion = priorState.sourceVersion,
                            sourceIdentityHash = priorState.sourceIdentityHash
                        )
                        stagingFile
                    } catch (e: Exception) {
                        // Preserve stagingFile on verification failure so user/recovery tools can inspect it.
                        writeReconcileState(
                            stateFile = stateFile,
                            status = ReconcileStatus.FAILED,
                            failureReason = e.message ?: e::class.java.simpleName,
                            sourceVersion = priorState.sourceVersion,
                            sourceIdentityHash = priorState.sourceIdentityHash
                        )
                        throw IllegalStateException(
                            "Existing legacy staging snapshot '${stagingFile.name}' failed verification; refusing to reset to an empty database.",
                            e
                        )
                    }
                }
            }

            if (!dbFile.exists() || dbFile.length() == 0L) {
                if (priorState.status == ReconcileStatus.COMPLETED) {
                    stateFile.delete()
                }
                return null
            }

            if (!hasValidSqliteMagicHeader(dbFile)) {
                throw IllegalStateException(
                    "Existing database '${dbFile.name}' failed SQLite header verification; original database preserved untouched."
                )
            }

            val walFile = File("${dbFile.path}-wal")
            val shmFile = File("${dbFile.path}-shm")
            val hasPendingWal = walFile.exists() && walFile.length() > 0L
            val inspectTempFile = if (hasPendingWal) {
                File(
                    appContext.cacheDir,
                    "db_inspect_${System.currentTimeMillis()}_${System.nanoTime()}.db"
                )
            } else {
                null
            }

            var rawDb: SQLiteDatabase? = null
            var userVersion = 0
            var diskHash: String? = null
            try {
                if (inspectTempFile != null) {
                    inspectTempFile.parentFile?.mkdirs()
                    deleteSqliteAuxFiles(inspectTempFile)
                    dbFile.copyTo(inspectTempFile, overwrite = true)
                    walFile.copyTo(File("${inspectTempFile.path}-wal"), overwrite = true)
                    if (shmFile.exists()) {
                        shmFile.copyTo(File("${inspectTempFile.path}-shm"), overwrite = true)
                    }
                    rawDb = SQLiteDatabase.openDatabase(
                        inspectTempFile.path,
                        null,
                        SQLiteDatabase.OPEN_READWRITE,
                        FAIL_CLOSED_DB_ERROR_HANDLER
                    )
                } else {
                    rawDb = SQLiteDatabase.openDatabase(
                        dbFile.path,
                        null,
                        SQLiteDatabase.OPEN_READONLY,
                        FAIL_CLOSED_DB_ERROR_HANDLER
                    )
                }

                userVersion = rawDb.version
                diskHash = runCatching {
                    rawDb.rawQuery(
                        "SELECT identity_hash FROM room_master_table WHERE id = 42 LIMIT 1",
                        null
                    ).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull()

                if (userVersion in 1 until 12) {
                    // Valid v1..v11 schema: verify B-tree pages before Room migrates, then leave untouched.
                    verifyRawDatabaseIntegrity(rawDb, checkForeignKeys = false)
                    return null
                }

                if (userVersion == CURRENT_DB_VERSION && diskHash == EXPECTED_V20_IDENTITY_HASH) {
                    // Verify B-tree pages and foreign keys BEFORE Room/DefaultDatabaseErrorHandler can delete a corrupt file.
                    verifyRawDatabaseIntegrity(rawDb, checkForeignKeys = true)
                    return null
                }

                if ((userVersion == 12 && diskHash == EXPECTED_V12_IDENTITY_HASH) ||
                    (userVersion == 13 && diskHash == EXPECTED_V13_IDENTITY_HASH) ||
                    (userVersion == 14 && diskHash == EXPECTED_V14_IDENTITY_HASH) ||
                    (userVersion == 15 && diskHash == EXPECTED_V15_IDENTITY_HASH) ||
                    (userVersion == 16 && diskHash == EXPECTED_V16_IDENTITY_HASH) ||
                    (userVersion == 17 && diskHash == EXPECTED_V17_IDENTITY_HASH) ||
                    (userVersion == 18 && diskHash == EXPECTED_V18_IDENTITY_HASH) ||
                    (userVersion == 19 && diskHash == EXPECTED_V19_IDENTITY_HASH)
                ) {
                    verifyRawDatabaseIntegrity(rawDb, checkForeignKeys = false)
                    return null
                }

                Log.w(
                    TAG,
                    "Detected incompatible Room schema (version=$userVersion, hash=$diskHash, expected=$EXPECTED_V20_IDENTITY_HASH). Staging verified snapshot for reconciliation."
                )
                rawDb.close()
                rawDb = null
            } catch (e: Exception) {
                runCatching { rawDb?.close() }
                rawDb = null
                Log.e(TAG, "Failed inspecting existing database '${dbFile.name}'; preserving original database untouched.", e)
                throw IllegalStateException(
                    "Failed inspecting existing database '${dbFile.name}'; original database preserved untouched.",
                    e
                )
            } finally {
                runCatching { rawDb?.close() }
                if (inspectTempFile != null) {
                    deleteSqliteAuxFiles(inspectTempFile)
                }
            }

            return try {
                dbDir.mkdirs()
                deleteSqliteAuxFiles(stagingTempFile)

                val customCopyHook = copyDatabaseToStagingHook
                if (customCopyHook != null) {
                    customCopyHook.invoke(dbFile, stagingTempFile)
                } else {
                    copyDatabaseSnapshotAtomically(dbFile, stagingTempFile)
                }

                verifyStagingSnapshot(stagingTempFile)
                verifyStagingHook?.invoke(stagingTempFile)

                promoteTempStagingToFinal(stagingTempFile, stagingFile)
                verifyStagingSnapshot(stagingFile)

                writeReconcileState(
                    stateFile = stateFile,
                    status = ReconcileStatus.IN_PROGRESS,
                    sourceVersion = userVersion,
                    sourceIdentityHash = diskHash.orEmpty()
                )
                afterStagingCreatedHook?.invoke(stagingFile)

                // Delete original DATABASE_NAME ONLY after verified stagingFile and IN_PROGRESS state are durably written.
                appContext.deleteDatabase(DATABASE_NAME)
                stagingFile
            } catch (e: Exception) {
                deleteSqliteAuxFiles(stagingTempFile)
                Log.e(TAG, "Failed staging incompatible database; original database '${dbFile.name}' preserved untouched.", e)
                if (stagingFile.exists()) {
                    writeReconcileState(
                        stateFile = stateFile,
                        status = ReconcileStatus.FAILED,
                        failureReason = e.message ?: e::class.java.simpleName,
                        sourceVersion = userVersion,
                        sourceIdentityHash = diskHash.orEmpty()
                    )
                }
                throw IllegalStateException(
                    "Failed preparing verified legacy snapshot; original database preserved untouched.",
                    e
                )
            }
        }

        private fun copyDatabaseSnapshotAtomically(sourceDb: File, destTemp: File) {
            sourceDb.copyTo(destTemp, overwrite = true)
            val sourceWal = File("${sourceDb.path}-wal")
            if (sourceWal.exists() && sourceWal.length() > 0L) {
                val destWal = File("${destTemp.path}-wal")
                sourceWal.copyTo(destWal, overwrite = true)
                val sourceShm = File("${sourceDb.path}-shm")
                if (sourceShm.exists()) {
                    sourceShm.copyTo(File("${destTemp.path}-shm"), overwrite = true)
                }
                // Checkpoint copied WAL into destTemp so staging becomes a clean single-file snapshot.
                var walDb: SQLiteDatabase? = null
                try {
                    walDb = SQLiteDatabase.openDatabase(destTemp.path, null, SQLiteDatabase.OPEN_READWRITE)
                    walDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                    walDb.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
                } finally {
                    runCatching { walDb?.close() }
                }
                File("${destTemp.path}-wal").delete()
                File("${destTemp.path}-shm").delete()
                File("${destTemp.path}-journal").delete()
            }
        }

        private fun promoteTempStagingToFinal(stagingTempFile: File, stagingFile: File) {
            // Remove older staging ONLY after stagingTempFile has already passed full verification.
            if (stagingFile.exists()) {
                deleteSqliteAuxFiles(stagingFile)
            }
            if (!stagingTempFile.renameTo(stagingFile)) {
                stagingTempFile.copyTo(stagingFile, overwrite = true)
                deleteSqliteAuxFiles(stagingTempFile)
            } else {
                File("${stagingTempFile.path}-wal").delete()
                File("${stagingTempFile.path}-shm").delete()
                File("${stagingTempFile.path}-journal").delete()
            }
        }

        private fun hasValidSqliteMagicHeader(file: File): Boolean {
            if (!file.exists() || file.length() < 100L) return false
            val magic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
            val buffer = ByteArray(magic.size)
            FileInputStream(file).use { input ->
                var offset = 0
                while (offset < buffer.size) {
                    val read = input.read(buffer, offset, buffer.size - offset)
                    if (read <= 0) return false
                    offset += read
                }
            }
            return buffer.contentEquals(magic)
        }

        private fun verifyStagingSnapshot(candidateFile: File) {
            if (!hasValidSqliteMagicHeader(candidateFile)) {
                throw IllegalStateException("Staging snapshot '${candidateFile.name}' is missing or has an invalid SQLite header.")
            }
            var checkDb: SQLiteDatabase? = null
            try {
                checkDb = SQLiteDatabase.openDatabase(candidateFile.path, null, SQLiteDatabase.OPEN_READONLY)
                checkDb.rawQuery("PRAGMA integrity_check", null).use { c ->
                    if (!c.moveToFirst() || !c.getString(0).equals("ok", ignoreCase = true)) {
                        val msg = if (c.count > 0 && c.moveToFirst()) c.getString(0) else "no result"
                        throw IllegalStateException("Staging snapshot '${candidateFile.name}' failed PRAGMA integrity_check: $msg")
                    }
                }
                val tableNames = mutableListOf<String>()
                checkDb.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        tableNames.add(c.getString(0))
                    }
                }
                for (table in tableNames) {
                    checkDb.rawQuery("SELECT COUNT(*) FROM `$table`", null).use { c ->
                        if (!c.moveToFirst()) {
                            throw IllegalStateException("Unable to read row count from staging table '$table'.")
                        }
                        c.getLong(0)
                    }
                }
            } finally {
                runCatching { checkDb?.close() }
            }
        }

        private val orderedTargetTables = listOf(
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

        private fun isCanonicalV20DatabaseIntact(dbFile: File): Boolean {
            if (!hasValidSqliteMagicHeader(dbFile)) return false
            var rawDb: SQLiteDatabase? = null
            return runCatching {
                val openedDb = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
                rawDb = openedDb
                if (openedDb.version != CURRENT_DB_VERSION) return@runCatching false
                val hash = openedDb.rawQuery(
                    "SELECT identity_hash FROM room_master_table WHERE id = 42 LIMIT 1",
                    null
                ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
                if (hash != EXPECTED_V20_IDENTITY_HASH) return@runCatching false
                val integrityOk = openedDb.rawQuery("PRAGMA integrity_check", null).use { c ->
                    c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true) && !c.moveToNext()
                }
                if (!integrityOk) return@runCatching false
                val hasFkError = openedDb.rawQuery("PRAGMA foreign_key_check", null).use { c ->
                    c.moveToFirst()
                }
                !hasFkError
            }.getOrDefault(false).also {
                runCatching { rawDb?.close() }
            }
        }

        private fun isDatabaseEmptyOfUserData(dbFile: File): Boolean {
            if (!hasValidSqliteMagicHeader(dbFile)) return false
            var rawDb: SQLiteDatabase? = null
            return runCatching {
                val openedDb = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
                rawDb = openedDb
                val existingTables = mutableSetOf<String>()
                openedDb.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'",
                    null
                ).use { c ->
                    while (c.moveToNext()) existingTables.add(c.getString(0))
                }
                for (table in orderedTargetTables) {
                    if (table in existingTables) {
                        val hasRows = openedDb.rawQuery("SELECT EXISTS(SELECT 1 FROM `$table` LIMIT 1)", null).use { c ->
                            c.moveToFirst() && c.getInt(0) != 0
                        }
                        if (hasRows) return@runCatching false
                    }
                }
                true
            }.getOrDefault(false).also {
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

        private data class FinancialTableBaseline(
            val rowCount: Long,
            val doubleSum: Double = 0.0,
            val halalasSumA: Long = 0L,
            val halalasSumB: Long = 0L,
            val statusCounts: Map<String, Long> = emptyMap(),
            val activeCount: Long = 0L
        )

        private fun queryLegacyCount(legacyDb: SQLiteDatabase, sql: String): Long {
            return legacyDb.rawQuery(sql, null).use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            }
        }

        private fun queryLegacyDoubleSum(legacyDb: SQLiteDatabase, sql: String): Double {
            return legacyDb.rawQuery(sql, null).use { c ->
                if (c.moveToFirst()) c.getDouble(0) else 0.0
            }
        }

        private fun queryLegacyStatusCounts(legacyDb: SQLiteDatabase, sql: String): Map<String, Long> {
            val map = sortedMapOf<String, Long>()
            legacyDb.rawQuery(sql, null).use { c ->
                while (c.moveToNext()) {
                    val key = if (c.isNull(0)) "<NULL>" else c.getString(0)
                    map[key] = c.getLong(1)
                }
            }
            return map
        }

        private fun queryTargetCount(targetDb: SupportSQLiteDatabase, sql: String): Long {
            return targetDb.query(sql).use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            }
        }

        private fun queryTargetDoubleSum(targetDb: SupportSQLiteDatabase, sql: String): Double {
            return targetDb.query(sql).use { c ->
                if (c.moveToFirst()) c.getDouble(0) else 0.0
            }
        }

        private fun queryTargetStatusCounts(targetDb: SupportSQLiteDatabase, sql: String): Map<String, Long> {
            val map = sortedMapOf<String, Long>()
            targetDb.query(sql).use { c ->
                while (c.moveToNext()) {
                    val key = if (c.isNull(0)) "<NULL>" else c.getString(0)
                    map[key] = c.getLong(1)
                }
            }
            return map
        }

        private fun readLegacyColumns(legacyDb: SQLiteDatabase, tableName: String): Set<String> {
            val cols = mutableSetOf<String>()
            legacyDb.rawQuery("PRAGMA table_info(`$tableName`)", null).use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) {
                    cols.add(c.getString(nameIdx))
                }
            }
            return cols
        }

        private fun nonDeletedWhereClause(legacyColumns: Set<String>): String {
            return if ("isDeleted" in legacyColumns) {
                " WHERE COALESCE(isDeleted, 0) = 0"
            } else {
                ""
            }
        }

        private fun collectFinancialBaselines(
            legacyDb: SQLiteDatabase,
            legacyTables: Set<String>
        ): Map<String, FinancialTableBaseline> {
            val baselines = linkedMapOf<String, FinancialTableBaseline>()

            if ("payments" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "payments")
                val where = nonDeletedWhereClause(cols)
                val statusCounts = if ("status" in cols) {
                    queryLegacyStatusCounts(legacyDb, "SELECT status, COUNT(*) FROM `payments`$where GROUP BY status")
                } else {
                    emptyMap()
                }
                baselines["payments"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `payments`$where"),
                    doubleSum = if ("amount" in cols) queryLegacyDoubleSum(legacyDb, "SELECT COALESCE(SUM(amount), 0.0) FROM `payments`$where") else 0.0,
                    statusCounts = statusCounts
                )
            }

            if ("expenses" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "expenses")
                val where = nonDeletedWhereClause(cols)
                val statusCounts = if ("status" in cols) {
                    queryLegacyStatusCounts(legacyDb, "SELECT status, COUNT(*) FROM `expenses`$where GROUP BY status")
                } else {
                    emptyMap()
                }
                baselines["expenses"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `expenses`$where"),
                    doubleSum = if ("amount" in cols) queryLegacyDoubleSum(legacyDb, "SELECT COALESCE(SUM(amount), 0.0) FROM `expenses`$where") else 0.0,
                    statusCounts = statusCounts
                )
            }

            if ("custom_schedules" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "custom_schedules")
                val where = nonDeletedWhereClause(cols)
                baselines["custom_schedules"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `custom_schedules`$where"),
                    doubleSum = if ("amount" in cols) queryLegacyDoubleSum(legacyDb, "SELECT COALESCE(SUM(amount), 0.0) FROM `custom_schedules`$where") else 0.0
                )
            }

            if ("tenants" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "tenants")
                val where = nonDeletedWhereClause(cols)
                baselines["tenants"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `tenants`$where"),
                    doubleSum = if ("rentAmount" in cols) queryLegacyDoubleSum(legacyDb, "SELECT COALESCE(SUM(rentAmount), 0.0) FROM `tenants`$where") else 0.0,
                    activeCount = if ("isActive" in cols) queryLegacyCount(legacyDb, "SELECT COALESCE(SUM(CASE WHEN isActive != 0 THEN 1 ELSE 0 END), 0) FROM `tenants`$where") else 0L
                )
            }

            if ("units" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "units")
                val where = nonDeletedWhereClause(cols)
                baselines["units"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `units`$where"),
                    doubleSum = if ("rentAmount" in cols) queryLegacyDoubleSum(legacyDb, "SELECT COALESCE(SUM(rentAmount), 0.0) FROM `units`$where") else 0.0
                )
            }

            if ("payment_schedules" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "payment_schedules")
                val where = nonDeletedWhereClause(cols)
                baselines["payment_schedules"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `payment_schedules`$where"),
                    halalasSumA = if ("baseAmountHalalas" in cols) queryLegacyCount(legacyDb, "SELECT COALESCE(SUM(baseAmountHalalas), 0) FROM `payment_schedules`$where") else 0L,
                    halalasSumB = if ("totalScheduledHalalas" in cols) queryLegacyCount(legacyDb, "SELECT COALESCE(SUM(totalScheduledHalalas), 0) FROM `payment_schedules`$where") else 0L
                )
            }

            if ("scheduled_installments" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "scheduled_installments")
                val where = nonDeletedWhereClause(cols)
                val statusCounts = if ("status" in cols) {
                    queryLegacyStatusCounts(legacyDb, "SELECT status, COUNT(*) FROM `scheduled_installments`$where GROUP BY status")
                } else {
                    emptyMap()
                }
                baselines["scheduled_installments"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `scheduled_installments`$where"),
                    halalasSumA = if ("expectedHalalas" in cols) queryLegacyCount(legacyDb, "SELECT COALESCE(SUM(expectedHalalas), 0) FROM `scheduled_installments`$where") else 0L,
                    halalasSumB = if ("collectedHalalas" in cols) queryLegacyCount(legacyDb, "SELECT COALESCE(SUM(collectedHalalas), 0) FROM `scheduled_installments`$where") else 0L,
                    statusCounts = statusCounts
                )
            }

            if ("payment_collection_transactions" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "payment_collection_transactions")
                val where = nonDeletedWhereClause(cols)
                val statusCounts = if ("allocationStatus" in cols) {
                    queryLegacyStatusCounts(legacyDb, "SELECT allocationStatus, COUNT(*) FROM `payment_collection_transactions`$where GROUP BY allocationStatus")
                } else {
                    emptyMap()
                }
                baselines["payment_collection_transactions"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `payment_collection_transactions`$where"),
                    halalasSumA = if ("amountHalalas" in cols) queryLegacyCount(legacyDb, "SELECT COALESCE(SUM(amountHalalas), 0) FROM `payment_collection_transactions`$where") else 0L,
                    statusCounts = statusCounts
                )
            }

            if ("legal_actions" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "legal_actions")
                val where = nonDeletedWhereClause(cols)
                val statusCounts = if ("status" in cols) {
                    queryLegacyStatusCounts(legacyDb, "SELECT status, COUNT(*) FROM `legal_actions`$where GROUP BY status")
                } else {
                    emptyMap()
                }
                baselines["legal_actions"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `legal_actions`$where"),
                    doubleSum = if ("claimedAmount" in cols) queryLegacyDoubleSum(legacyDb, "SELECT COALESCE(SUM(claimedAmount), 0.0) FROM `legal_actions`$where") else 0.0,
                    statusCounts = statusCounts
                )
            }

            if ("legal_action_events" in legacyTables) {
                val cols = readLegacyColumns(legacyDb, "legal_action_events")
                val where = nonDeletedWhereClause(cols)
                baselines["legal_action_events"] = FinancialTableBaseline(
                    rowCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `legal_action_events`$where")
                )
            }

            return baselines
        }

        private fun migrateRowsFromLegacySnapshot(
            appContext: Context,
            instance: AppDatabase,
            legacyStagingFile: File
        ) {
            val stateFile = reconcileStateFileFor(appContext)
            var legacyDb: SQLiteDatabase? = null
            try {
                // Always verify staging snapshot integrity before attempting transfer.
                verifyStagingSnapshot(legacyStagingFile)

                val targetDb = instance.openHelper.writableDatabase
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

                val financialBaselines = collectFinancialBaselines(legacyDb, legacyTables)
                val expectedCountsByTable = linkedMapOf<String, Long>()

                targetDb.execSQL("PRAGMA foreign_keys = OFF")
                targetDb.beginTransaction()
                try {
                    for (tableName in orderedTargetTables) {
                        if (tableName !in legacyTables) continue
                        val copied = copyTableRows(
                            legacyDb = legacyDb,
                            targetDb = targetDb,
                            tableName = tableName
                        )
                        expectedCountsByTable[tableName] = copied
                    }
                    reconcileSoftDeletedParentLinks(legacyDb, legacyTables, targetDb)
                    postTransferVerificationHook?.invoke(targetDb)
                    verifyTransferredDatabase(
                        targetDb = targetDb,
                        expectedCountsByTable = expectedCountsByTable,
                        financialBaselines = financialBaselines
                    )
                    targetDb.setTransactionSuccessful()
                } finally {
                    targetDb.endTransaction()
                    targetDb.execSQL("PRAGMA foreign_keys = ON")
                }

                // Final post-commit integrity check with foreign keys enabled before deleting staging copy.
                verifyPostCommitIntegrity(targetDb)

                writeReconcileState(stateFile, ReconcileStatus.COMPLETED)
                deleteSqliteAuxFiles(legacyStagingFile)
                stateFile.delete()
            } catch (e: Exception) {
                Log.e(
                    TAG,
                    "Legacy row reconciliation failed; staging copy '${legacyStagingFile.name}' preserved for recovery.",
                    e
                )
                writeReconcileState(
                    stateFile = stateFile,
                    status = ReconcileStatus.FAILED,
                    failureReason = e.message ?: e::class.java.simpleName
                )
                throw IllegalStateException(
                    "Legacy database reconciliation failed safely; staging copy preserved: ${e.message}",
                    e
                )
            } finally {
                runCatching { legacyDb?.close() }
            }
        }

        private fun copyTableRows(
            legacyDb: SQLiteDatabase,
            targetDb: SupportSQLiteDatabase,
            tableName: String
        ): Long {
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
            if (targetColumns.isEmpty()) return 0L

            val legacyColumns = readLegacyColumns(legacyDb, tableName)
            if (legacyColumns.isEmpty()) return 0L

            val whereClause = nonDeletedWhereClause(legacyColumns)
            val expectedCount = queryLegacyCount(legacyDb, "SELECT COUNT(*) FROM `$tableName`$whereClause")
            var copiedCount = 0L

            legacyDb.rawQuery("SELECT * FROM `$tableName`$whereClause", null).use { cursor ->
                val cursorIndexByName = targetColumns.associate { col ->
                    col.name to cursor.getColumnIndex(col.name)
                }
                while (cursor.moveToNext()) {
                    midTransferFailureHook?.invoke(tableName)
                    val values = ContentValues(targetColumns.size)
                    for (col in targetColumns) {
                        val srcIdx = cursorIndexByName[col.name] ?: -1
                        if (srcIdx >= 0) {
                            when (cursor.getType(srcIdx)) {
                                Cursor.FIELD_TYPE_NULL -> {
                                    if (col.notNull) {
                                        throw IllegalStateException(
                                            "Refusing to fabricate default for NULL value in required legacy column '$tableName.${col.name}'."
                                        )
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
                            putDefaultForMissingSchemaColumn(values, tableName, col)
                        }
                    }
                    val insertedRowId = try {
                        targetDb.insert(tableName, SQLiteDatabase.CONFLICT_ABORT, values)
                    } catch (e: SQLiteConstraintException) {
                        throw IllegalStateException(
                            "Conflict/constraint violation detected transferring '$tableName' at row ${copiedCount + 1}; refusing silent ignore.",
                            e
                        )
                    }
                    if (insertedRowId <= 0L) {
                        throw IllegalStateException(
                            "Row insert failed on '$tableName' at row ${copiedCount + 1} (rowId=$insertedRowId); aborting transfer."
                        )
                    }
                    copiedCount++
                }
            }
            if (copiedCount != expectedCount) {
                throw IllegalStateException(
                    "Copied row count mismatch for '$tableName': expected=$expectedCount, copied=$copiedCount."
                )
            }
            return copiedCount
        }

        private fun putDefaultForMissingSchemaColumn(
            values: ContentValues,
            tableName: String,
            col: TargetColumnMeta
        ) {
            // Only non-financial schema-evolution columns absent in older Room table definitions may be populated.
            // Never fabricate financial amounts, payment/expense/legal statuses, or contract/payment dates.
            when {
                col.name in setOf(
                    "sourceSystem",
                    "sourceListId",
                    "sourceTaskId",
                    "sourceContentHash",
                    "notes",
                    "secondaryPhone",
                    "nationalIdNumber",
                    "idDocumentPath",
                    "contractDocumentPath",
                    "contractDocumentMime",
                    "evictionReason",
                    "extraDocumentsJoined",
                    "ejarContractNumber",
                    "electricityMeterNumber",
                    "waterMeterNumber",
                    "additionalPhonesJoined",
                    "linkedUnitIdsJoined",
                    "idDocumentPathsJoined",
                    "contractDocumentPathsJoined",
                    "commercialRegistrationPathsJoined",
                    "imagePath",
                    "city",
                    "district",
                    "floorUnitCountsJoined",
                    "acType",
                    "orderedMediaPathsJoined",
                    "personName",
                    "installmentCode",
                    "issuedByName",
                    "propertyNameSnapshot",
                    "unitNumberSnapshot",
                    "tenantNameSnapshot"
                ) -> values.put(col.name, "")
                col.name in setOf(
                    "isManuallyEdited",
                    "hideIneligibleUnits",
                    "hasAc",
                    "includesElectricity",
                    "includesWater"
                ) -> values.put(col.name, 0)
                col.name == "propertyType" && tableName == "properties" ->
                    values.put(col.name, PropertyType.APARTMENT_BUILDING.name)
                col.name in setOf("floorsCount", "expectedUnitsCount") && tableName == "properties" ->
                    values.put(col.name, 1)
                col.name == "cardColorKey" && tableName == "properties" ->
                    values.put(col.name, PropertyCardColor.DEFAULT.name)
                col.name == "unitNumberingStyle" && tableName == "properties" ->
                    values.put(col.name, UnitNumberingStyle.FLOOR_BASED.name)
                col.name == "floor" && tableName == "units" ->
                    values.put(col.name, "الأرضي")
                col.name == "tenantType" && tableName == "tenants" ->
                    values.put(col.name, TenantType.INDIVIDUAL.name)
                col.name in setOf("brokerageFee", "earlyCancellationFee", "securityDeposit") && tableName == "tenants" ->
                    values.put(col.name, 0.0)
                col.name == "planSequence" && tableName == "payment_schedules" ->
                    values.put(col.name, 0)
                col.name == "currencyCode" && tableName == "lease_groups" ->
                    values.put(col.name, "SAR")
                col.name == "mimeType" && tableName == "imported_attachments" ->
                    values.put(col.name, "application/octet-stream")
                col.name == "validationStatus" && tableName == "imported_attachments" ->
                    values.put(col.name, "VERIFIED")
                col.name == "category" && tableName == "imported_attachments" ->
                    values.put(col.name, "GENERAL")
                else -> throw IllegalStateException(
                    "Missing required column '$tableName.${col.name}' (type=${col.type}) in legacy schema; refusing to invent financial, legal, or date defaults."
                )
            }
        }

        private fun readSoftDeletedIds(
            legacyDb: SQLiteDatabase,
            legacyTables: Set<String>,
            tableName: String
        ): Set<Long> {
            if (tableName !in legacyTables) return emptySet()
            val cols = readLegacyColumns(legacyDb, tableName)
            if ("isDeleted" !in cols || "id" !in cols) return emptySet()
            val ids = linkedSetOf<Long>()
            legacyDb.rawQuery("SELECT id FROM `$tableName` WHERE COALESCE(isDeleted, 0) != 0", null).use { c ->
                while (c.moveToNext()) {
                    ids.add(c.getLong(0))
                }
            }
            return ids
        }

        private fun reconcileSoftDeletedParentLinks(
            legacyDb: SQLiteDatabase,
            legacyTables: Set<String>,
            targetDb: SupportSQLiteDatabase
        ) {
            val softDeletedUnitIds = readSoftDeletedIds(legacyDb, legacyTables, "units")
            if (softDeletedUnitIds.isNotEmpty()) {
                val idList = softDeletedUnitIds.joinToString(",")
                targetDb.execSQL("UPDATE tenants SET unitId = NULL WHERE unitId IN ($idList)")
                targetDb.execSQL("UPDATE legal_actions SET unitId = NULL WHERE unitId IN ($idList)")
            }
            val softDeletedPropertyIds = readSoftDeletedIds(legacyDb, legacyTables, "properties")
            if (softDeletedPropertyIds.isNotEmpty()) {
                val idList = softDeletedPropertyIds.joinToString(",")
                targetDb.execSQL("UPDATE legal_actions SET propertyId = NULL WHERE propertyId IN ($idList)")
            }
        }

        private fun verifyTransferredDatabase(
            targetDb: SupportSQLiteDatabase,
            expectedCountsByTable: Map<String, Long>,
            financialBaselines: Map<String, FinancialTableBaseline>
        ) {
            // 1. Verify exact per-table transferred row counts & distinct primary keys.
            for ((tableName, expectedCount) in expectedCountsByTable) {
                val actualCount = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `$tableName`")
                if (actualCount != expectedCount) {
                    throw IllegalStateException(
                        "Post-transfer row count mismatch in '$tableName': expected=$expectedCount, actual=$actualCount."
                    )
                }
                val distinctIds = queryTargetCount(targetDb, "SELECT COUNT(DISTINCT id) FROM `$tableName`")
                if (distinctIds != actualCount) {
                    throw IllegalStateException(
                        "Duplicate primary key detected in '$tableName': rows=$actualCount, distinctIds=$distinctIds."
                    )
                }
            }

            // 2. Verify zero foreign key violations across all migrated tables.
            targetDb.query("PRAGMA foreign_key_check").use { c ->
                if (c.moveToFirst()) {
                    val tbl = c.getString(0)
                    val rowId = c.getLong(1)
                    val parent = c.getString(2)
                    throw IllegalStateException(
                        "Foreign key violation after legacy transfer in '$tbl' (rowid=$rowId -> parent='$parent')."
                    )
                }
            }

            // 3. Verify canonical v20 room_master_table hash.
            val targetHash = targetDb.query("SELECT identity_hash FROM room_master_table WHERE id = 42 LIMIT 1").use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
            if (targetHash != EXPECTED_V20_IDENTITY_HASH) {
                throw IllegalStateException(
                    "Unexpected Room identity_hash after transfer: expected=$EXPECTED_V20_IDENTITY_HASH, actual=$targetHash."
                )
            }

            // 4. Verify financial & legal consistency (totals, halalas, statuses, active contracts).
            verifyFinancialAndLegalBaselines(targetDb, financialBaselines)

            // 5. Verify SQLite integrity inside transaction.
            targetDb.query("PRAGMA integrity_check").use { c ->
                if (!c.moveToFirst() || !c.getString(0).equals("ok", ignoreCase = true)) {
                    val msg = if (c.count > 0 && c.moveToFirst()) c.getString(0) else "no result"
                    throw IllegalStateException("Post-transfer PRAGMA integrity_check failed: $msg")
                }
            }
        }

        private fun verifyFinancialAndLegalBaselines(
            targetDb: SupportSQLiteDatabase,
            baselines: Map<String, FinancialTableBaseline>
        ) {
            val tolerance = 0.0001

            baselines["payments"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `payments`")
                val sum = queryTargetDoubleSum(targetDb, "SELECT COALESCE(SUM(amount), 0.0) FROM `payments`")
                val statuses = queryTargetStatusCounts(targetDb, "SELECT status, COUNT(*) FROM `payments` GROUP BY status")
                if (count != base.rowCount || abs(sum - base.doubleSum) > tolerance || statuses != base.statusCounts) {
                    throw IllegalStateException(
                        "Financial verification failed for 'payments': expected(count=${base.rowCount}, sum=${base.doubleSum}, statuses=${base.statusCounts}) != actual(count=$count, sum=$sum, statuses=$statuses)."
                    )
                }
            }

            baselines["expenses"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `expenses`")
                val sum = queryTargetDoubleSum(targetDb, "SELECT COALESCE(SUM(amount), 0.0) FROM `expenses`")
                val statuses = queryTargetStatusCounts(targetDb, "SELECT status, COUNT(*) FROM `expenses` GROUP BY status")
                if (count != base.rowCount || abs(sum - base.doubleSum) > tolerance || statuses != base.statusCounts) {
                    throw IllegalStateException(
                        "Financial verification failed for 'expenses': expected(count=${base.rowCount}, sum=${base.doubleSum}, statuses=${base.statusCounts}) != actual(count=$count, sum=$sum, statuses=$statuses)."
                    )
                }
            }

            baselines["custom_schedules"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `custom_schedules`")
                val sum = queryTargetDoubleSum(targetDb, "SELECT COALESCE(SUM(amount), 0.0) FROM `custom_schedules`")
                if (count != base.rowCount || abs(sum - base.doubleSum) > tolerance) {
                    throw IllegalStateException(
                        "Financial verification failed for 'custom_schedules': expected(count=${base.rowCount}, sum=${base.doubleSum}) != actual(count=$count, sum=$sum)."
                    )
                }
            }

            baselines["tenants"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `tenants`")
                val sum = queryTargetDoubleSum(targetDb, "SELECT COALESCE(SUM(rentAmount), 0.0) FROM `tenants`")
                val activeCount = queryTargetCount(targetDb, "SELECT COALESCE(SUM(CASE WHEN isActive != 0 THEN 1 ELSE 0 END), 0) FROM `tenants`")
                if (count != base.rowCount || abs(sum - base.doubleSum) > tolerance || activeCount != base.activeCount) {
                    throw IllegalStateException(
                        "Contract verification failed for 'tenants': expected(count=${base.rowCount}, rentSum=${base.doubleSum}, active=${base.activeCount}) != actual(count=$count, rentSum=$sum, active=$activeCount)."
                    )
                }
            }

            baselines["units"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `units`")
                val sum = queryTargetDoubleSum(targetDb, "SELECT COALESCE(SUM(rentAmount), 0.0) FROM `units`")
                if (count != base.rowCount || abs(sum - base.doubleSum) > tolerance) {
                    throw IllegalStateException(
                        "Financial verification failed for 'units': expected(count=${base.rowCount}, rentSum=${base.doubleSum}) != actual(count=$count, rentSum=$sum)."
                    )
                }
            }

            baselines["payment_schedules"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `payment_schedules`")
                val baseSum = queryTargetCount(targetDb, "SELECT COALESCE(SUM(baseAmountHalalas), 0) FROM `payment_schedules`")
                val totalSum = queryTargetCount(targetDb, "SELECT COALESCE(SUM(totalScheduledHalalas), 0) FROM `payment_schedules`")
                if (count != base.rowCount || baseSum != base.halalasSumA || totalSum != base.halalasSumB) {
                    throw IllegalStateException(
                        "Schedule verification failed for 'payment_schedules': expected(count=${base.rowCount}, base=${base.halalasSumA}, total=${base.halalasSumB}) != actual(count=$count, base=$baseSum, total=$totalSum)."
                    )
                }
            }

            baselines["scheduled_installments"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `scheduled_installments`")
                val expectedSum = queryTargetCount(targetDb, "SELECT COALESCE(SUM(expectedHalalas), 0) FROM `scheduled_installments`")
                val collectedSum = queryTargetCount(targetDb, "SELECT COALESCE(SUM(collectedHalalas), 0) FROM `scheduled_installments`")
                val statuses = queryTargetStatusCounts(targetDb, "SELECT status, COUNT(*) FROM `scheduled_installments` GROUP BY status")
                if (count != base.rowCount ||
                    expectedSum != base.halalasSumA ||
                    collectedSum != base.halalasSumB ||
                    statuses != base.statusCounts
                ) {
                    throw IllegalStateException(
                        "Installment verification failed for 'scheduled_installments': expected(count=${base.rowCount}, expectedH=${base.halalasSumA}, collectedH=${base.halalasSumB}, statuses=${base.statusCounts}) != actual(count=$count, expectedH=$expectedSum, collectedH=$collectedSum, statuses=$statuses)."
                    )
                }
            }

            baselines["payment_collection_transactions"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `payment_collection_transactions`")
                val amountSum = queryTargetCount(targetDb, "SELECT COALESCE(SUM(amountHalalas), 0) FROM `payment_collection_transactions`")
                val statuses = queryTargetStatusCounts(
                    targetDb,
                    "SELECT allocationStatus, COUNT(*) FROM `payment_collection_transactions` GROUP BY allocationStatus"
                )
                if (count != base.rowCount || amountSum != base.halalasSumA || statuses != base.statusCounts) {
                    throw IllegalStateException(
                        "Collection verification failed for 'payment_collection_transactions': expected(count=${base.rowCount}, sumH=${base.halalasSumA}, statuses=${base.statusCounts}) != actual(count=$count, sumH=$amountSum, statuses=$statuses)."
                    )
                }
            }

            baselines["legal_actions"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `legal_actions`")
                val sum = queryTargetDoubleSum(targetDb, "SELECT COALESCE(SUM(claimedAmount), 0.0) FROM `legal_actions`")
                val statuses = queryTargetStatusCounts(targetDb, "SELECT status, COUNT(*) FROM `legal_actions` GROUP BY status")
                if (count != base.rowCount || abs(sum - base.doubleSum) > tolerance || statuses != base.statusCounts) {
                    throw IllegalStateException(
                        "Legal records verification failed for 'legal_actions': expected(count=${base.rowCount}, claimedSum=${base.doubleSum}, statuses=${base.statusCounts}) != actual(count=$count, claimedSum=$sum, statuses=$statuses)."
                    )
                }
            }

            baselines["legal_action_events"]?.let { base ->
                val count = queryTargetCount(targetDb, "SELECT COUNT(*) FROM `legal_action_events`")
                if (count != base.rowCount) {
                    throw IllegalStateException(
                        "Legal events verification failed for 'legal_action_events': expected=${base.rowCount}, actual=$count."
                    )
                }
            }
        }

        private fun verifyPostCommitIntegrity(targetDb: SupportSQLiteDatabase) {
            targetDb.query("PRAGMA foreign_key_check").use { c ->
                if (c.moveToFirst()) {
                    throw IllegalStateException("Post-commit foreign key check failed on ${c.getString(0)}.")
                }
            }
            targetDb.query("PRAGMA integrity_check").use { c ->
                if (!c.moveToFirst() || !c.getString(0).equals("ok", ignoreCase = true)) {
                    throw IllegalStateException("Post-commit PRAGMA integrity_check failed.")
                }
            }
        }

        private val FAIL_CLOSED_DB_ERROR_HANDLER = DatabaseErrorHandler { dbObj ->
            Log.e(
                TAG,
                "SQLite reported corruption on '${dbObj.path}'; preserving all database files untouched for recovery."
            )
        }

        private fun verifyRawDatabaseIntegrity(rawDb: SQLiteDatabase, checkForeignKeys: Boolean) {
            rawDb.rawQuery("PRAGMA integrity_check", null).use { c ->
                val messages = mutableListOf<String>()
                while (c.moveToNext()) {
                    messages.add(c.getString(0))
                }
                if (messages.size != 1 || !messages[0].equals("ok", ignoreCase = true)) {
                    val detail = messages.firstOrNull()?.takeIf { it.isNotBlank() } ?: "no result"
                    throw IllegalStateException("Database PRAGMA integrity_check failed: $detail")
                }
            }
            if (checkForeignKeys) {
                rawDb.rawQuery("PRAGMA foreign_key_check", null).use { c ->
                    if (c.moveToFirst()) {
                        val tbl = c.getString(0)
                        val rowId = c.getLong(1)
                        val parent = c.getString(2)
                        throw IllegalStateException(
                            "Database PRAGMA foreign_key_check failed on '$tbl' (rowid=$rowId -> parent='$parent')."
                        )
                    }
                }
            }
        }

        private fun verifyOpenDatabaseIntegrity(sqlDb: SupportSQLiteDatabase) {
            sqlDb.query("PRAGMA integrity_check").use { c ->
                val messages = mutableListOf<String>()
                while (c.moveToNext()) {
                    messages.add(c.getString(0))
                }
                if (messages.size != 1 || !messages[0].equals("ok", ignoreCase = true)) {
                    val detail = messages.firstOrNull()?.takeIf { it.isNotBlank() } ?: "no result"
                    throw IllegalStateException("Database PRAGMA integrity_check failed: $detail")
                }
            }
            sqlDb.query("PRAGMA foreign_key_check").use { c ->
                if (c.moveToFirst()) {
                    val tbl = c.getString(0)
                    val rowId = c.getLong(1)
                    val parent = c.getString(2)
                    throw IllegalStateException(
                        "Database PRAGMA foreign_key_check failed on '$tbl' (rowid=$rowId -> parent='$parent')."
                    )
                }
            }
        }

        fun hasInitializedInstance(): Boolean = synchronized(this) {
            val current = INSTANCE
            current != null && current === VERIFIED_INSTANCE && current.isOpen
        }

        fun hasVerifiedInstance(): Boolean = hasInitializedInstance()

        fun closeAndClearCacheForRecovery() {
            synchronized(this) {
                runCatching { INSTANCE?.close() }
                INSTANCE = null
                VERIFIED_INSTANCE = null
            }
        }

        fun hasPendingRestoreTransaction(context: Context): Boolean = synchronized(this) {
            val journalFile = restoreTransactionJournalFileFor(context)
            journalFile.exists() && journalFile.length() > 0L
        }

        fun readRestoreTransactionJournal(context: Context): RestoreTransactionJournal? = synchronized(this) {
            val journalFile = restoreTransactionJournalFileFor(context)
            if (!journalFile.exists() || journalFile.length() <= 0L) {
                return@synchronized null
            }
            val props = Properties()
            FileInputStream(journalFile).use { props.load(it) }
            val txId = props.getProperty("txId", "").trim()
            val phaseName = props.getProperty("phase", "").trim()
            val archiveDirPath = props.getProperty("archiveDirPath", "").trim()
            if (txId.isEmpty() || phaseName.isEmpty() || archiveDirPath.isEmpty()) {
                throw IllegalStateException("Corrupt restore transaction journal '${journalFile.name}'.")
            }
            val phase = runCatching { RestoreTxPhase.valueOf(phaseName) }.getOrElse {
                throw IllegalStateException("Unknown restore transaction journal phase '$phaseName'.", it)
            }
            RestoreTransactionJournal(
                txId = txId,
                phase = phase,
                archiveDirPath = archiveDirPath,
                liveBatchDirPath = props.getProperty("liveBatchDirPath", "").trim(),
                previousSettingsSnapshotPath = props.getProperty("previousSettingsSnapshotPath", "").trim(),
                updatedAtMillis = props.getProperty("updatedAtMillis", "0").toLongOrNull() ?: 0L
            )
        }

        fun writeRestoreTransactionJournal(context: Context, journal: RestoreTransactionJournal) {
            synchronized(this) {
                val journalFile = restoreTransactionJournalFileFor(context)
                journalFile.parentFile?.mkdirs()
                val props = Properties().apply {
                    setProperty("txId", journal.txId)
                    setProperty("phase", journal.phase.name)
                    setProperty("archiveDirPath", journal.archiveDirPath)
                    setProperty("liveBatchDirPath", journal.liveBatchDirPath)
                    setProperty("previousSettingsSnapshotPath", journal.previousSettingsSnapshotPath)
                    setProperty("updatedAtMillis", System.currentTimeMillis().toString())
                }
                val tmpFile = File(journalFile.parentFile, "${journalFile.name}.tmp")
                FileOutputStream(tmpFile).use { out ->
                    props.store(out, "AqarPlus backup restore transaction journal")
                    out.fd.sync()
                }
                if (journalFile.exists()) {
                    journalFile.delete()
                }
                if (!tmpFile.renameTo(journalFile)) {
                    tmpFile.copyTo(journalFile, overwrite = true)
                    tmpFile.delete()
                }
            }
        }

        fun clearRestoreTransactionJournal(context: Context) {
            synchronized(this) {
                val journalFile = restoreTransactionJournalFileFor(context)
                journalFile.delete()
                File(journalFile.parentFile, "${journalFile.name}.tmp").delete()
            }
        }

        fun initializeAndVerify(context: Context): AppDatabase =
            initializeAndVerifyInternal(context, allowDuringActiveRestoreTx = false)

        internal fun initializeAndVerifyDuringRestoreTransaction(context: Context): AppDatabase =
            initializeAndVerifyInternal(context, allowDuringActiveRestoreTx = true)

        private fun initializeAndVerifyInternal(
            context: Context,
            allowDuringActiveRestoreTx: Boolean
        ): AppDatabase {
            val appContext = context.applicationContext
            val fastVerified = synchronized(this) {
                if (!allowDuringActiveRestoreTx && hasPendingRestoreTransaction(appContext)) {
                    val tx = runCatching { readRestoreTransactionJournal(appContext) }.getOrNull()
                    throw IllegalStateException(
                        "Pending interrupted backup restore transaction detected (txId=${tx?.txId ?: "unknown"}, phase=${tx?.phase ?: "CORRUPT"}); refusing database access until recovery completes."
                    )
                }
                val current = INSTANCE
                if (current != null && current === VERIFIED_INSTANCE && current.isOpen) {
                    current
                } else {
                    null
                }
            }
            if (fastVerified != null) return fastVerified

            return synchronized(this) {
                if (!allowDuringActiveRestoreTx && hasPendingRestoreTransaction(appContext)) {
                    val tx = runCatching { readRestoreTransactionJournal(appContext) }.getOrNull()
                    throw IllegalStateException(
                        "Pending interrupted backup restore transaction detected (txId=${tx?.txId ?: "unknown"}, phase=${tx?.phase ?: "CORRUPT"}); refusing database access until recovery completes."
                    )
                }
                val current = INSTANCE
                if (current != null && current === VERIFIED_INSTANCE && current.isOpen) {
                    return@synchronized current
                }
                val db = getOrBuildInstanceLocked(appContext)
                try {
                    val sqlDb = db.openHelper.writableDatabase
                    verifyOpenDatabaseIntegrity(sqlDb)
                    VERIFIED_INSTANCE = db
                    db
                } catch (e: Exception) {
                    if (INSTANCE === db) {
                        runCatching { db.close() }
                        INSTANCE = null
                    }
                    if (VERIFIED_INSTANCE === db) {
                        VERIFIED_INSTANCE = null
                    }
                    throw e
                }
            }
        }

        fun inspectRecoveryDiagnostics(
            context: Context,
            error: Throwable? = null
        ): DatabaseRecoveryDiagnostics {
            val appContext = context.applicationContext
            val dbFile = appContext.getDatabasePath(DATABASE_NAME)
            val stagingFile = stagingFileFor(appContext)
            val stateFile = reconcileStateFileFor(appContext)
            val state = readReconcileState(stateFile)
            val pendingJournalMsg = if (hasPendingRestoreTransaction(appContext)) {
                val tx = runCatching { readRestoreTransactionJournal(appContext) }.getOrNull()
                "Pending restore transaction (txId=${tx?.txId ?: "unknown"}, phase=${tx?.phase ?: "CORRUPT"})"
            } else {
                ""
            }
            val rawErrorMsg = generateSequence(error) { it.cause }
                .mapNotNull { it.message?.takeIf(String::isNotBlank) }
                .distinct()
                .joinToString(" -> ")
                .ifBlank { error?.let { it::class.java.simpleName }.orEmpty() }
            val combinedMsg = listOf(rawErrorMsg, pendingJournalMsg, state.failureReason)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" | ")
                .ifBlank { "Database initialization failed." }
            return DatabaseRecoveryDiagnostics(
                failureMessage = combinedMsg,
                reconcileStatus = state.status.name,
                stateFailureReason = state.failureReason,
                sourceVersion = state.sourceVersion,
                sourceIdentityHash = state.sourceIdentityHash,
                updatedAtMillis = state.updatedAtMillis,
                stagingFilePath = if (stagingFile.exists()) stagingFile.absolutePath else null,
                stagingSizeBytes = if (stagingFile.exists()) stagingFile.length() else 0L,
                liveDatabasePath = if (dbFile.exists()) dbFile.absolutePath else null,
                liveDatabaseSizeBytes = if (dbFile.exists()) dbFile.length() else 0L
            )
        }

        fun getPreservedStagingFileIfExists(context: Context): File? {
            val stagingFile = stagingFileFor(context.applicationContext)
            return if (stagingFile.exists() && stagingFile.length() > 0L) stagingFile else null
        }

        fun getPreservedLiveDatabaseFileIfExists(context: Context): File? {
            val dbFile = context.applicationContext.getDatabasePath(DATABASE_NAME)
            return if (dbFile.exists() && dbFile.length() > 0L) dbFile else null
        }

        fun createConsistentDatabaseExportCopy(
            sourceFile: File,
            destFile: File
        ): File {
            if (!sourceFile.exists() || sourceFile.length() <= 0L) {
                throw IllegalStateException("Source database file '${sourceFile.name}' is missing or empty.")
            }
            destFile.parentFile?.mkdirs()
            val workFile = File(destFile.parentFile, "${destFile.name}.work.tmp")
            deleteSqliteAuxFiles(workFile)

            val walFile = File("${sourceFile.path}-wal")
            val shmFile = File("${sourceFile.path}-shm")
            val hasNonEmptyWal = synchronized(this) {
                sourceFile.copyTo(workFile, overwrite = true)
                val walActive = walFile.exists() && walFile.length() > 0L
                if (walActive) {
                    walFile.copyTo(File("${workFile.path}-wal"), overwrite = true)
                    if (shmFile.exists()) {
                        shmFile.copyTo(File("${workFile.path}-shm"), overwrite = true)
                    }
                }
                walActive
            }

            try {
                if (hasNonEmptyWal) {
                    var walDb: SQLiteDatabase? = null
                    try {
                        walDb = SQLiteDatabase.openDatabase(workFile.path, null, SQLiteDatabase.OPEN_READWRITE)
                        walDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { c ->
                            if (c.moveToFirst() && c.getInt(0) != 0) {
                                throw IllegalStateException("WAL checkpoint reported busy frames while preparing export copy.")
                            }
                        }
                        walDb.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
                    } catch (e: Exception) {
                        throw IllegalStateException(
                            "Unable to checkpoint WAL frames into consistent export copy; refusing to copy DB without WAL.",
                            e
                        )
                    } finally {
                        runCatching { walDb?.close() }
                    }
                    File("${workFile.path}-wal").delete()
                    File("${workFile.path}-shm").delete()
                    File("${workFile.path}-journal").delete()
                }
                if (destFile.exists()) {
                    destFile.delete()
                }
                if (!workFile.renameTo(destFile)) {
                    workFile.copyTo(destFile, overwrite = true)
                    workFile.delete()
                }
                deleteSqliteAuxFiles(workFile)
                return destFile
            } catch (t: Throwable) {
                deleteSqliteAuxFiles(workFile)
                throw t
            }
        }

        fun isVerifiedV20DatabaseFile(file: File): Boolean = isCanonicalV20DatabaseIntact(file)

        private fun sha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun verifyOpenDatabaseIntegrityForRestore(db: AppDatabase) {
            synchronized(this) {
                verifyOpenDatabaseIntegrity(db.openHelper.writableDatabase)
            }
        }

        fun prepareArchiveDirectoryKeepingOpenInstance(
            context: Context,
            openDb: AppDatabase
        ): File {
            val appContext = context.applicationContext
            return synchronized(this) {
                runCatching {
                    openDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                }

                val dbFile = appContext.getDatabasePath(DATABASE_NAME)
                val stagingFile = stagingFileFor(appContext)
                val stateFile = reconcileStateFileFor(appContext)

                val archiveDir = File(
                    appContext.filesDir,
                    "database_recovery_archive/recovery_${System.currentTimeMillis()}_${System.nanoTime()}"
                ).apply { mkdirs() }

                val filesToArchive = listOf(
                    dbFile,
                    File("${dbFile.path}-wal"),
                    File("${dbFile.path}-shm"),
                    File("${dbFile.path}-journal"),
                    stagingFile,
                    File("${stagingFile.path}-wal"),
                    File("${stagingFile.path}-shm"),
                    File("${stagingFile.path}-journal"),
                    stateFile
                )
                for (src in filesToArchive) {
                    if (src.exists() && src.isFile && src.length() > 0L) {
                        val dest = File(archiveDir, src.name)
                        src.copyTo(dest, overwrite = true)
                        if (!dest.exists() || dest.length() != src.length() || sha256Hex(dest) != sha256Hex(src)) {
                            throw IllegalStateException("Archive verification failed while preserving '${src.name}'.")
                        }
                    }
                }
                archiveDir
            }
        }

        fun prepareRecoveryArchiveDirectory(context: Context): File {
            val appContext = context.applicationContext
            return synchronized(this) {
                runCatching { INSTANCE?.close() }
                INSTANCE = null
                VERIFIED_INSTANCE = null

                val dbFile = appContext.getDatabasePath(DATABASE_NAME)
                val stagingFile = stagingFileFor(appContext)
                val stateFile = reconcileStateFileFor(appContext)

                val archiveDir = File(
                    appContext.filesDir,
                    "database_recovery_archive/recovery_${System.currentTimeMillis()}_${System.nanoTime()}"
                ).apply { mkdirs() }

                val filesToArchive = listOf(
                    dbFile,
                    File("${dbFile.path}-wal"),
                    File("${dbFile.path}-shm"),
                    File("${dbFile.path}-journal"),
                    stagingFile,
                    File("${stagingFile.path}-wal"),
                    File("${stagingFile.path}-shm"),
                    File("${stagingFile.path}-journal"),
                    stateFile
                )
                for (src in filesToArchive) {
                    if (src.exists() && src.isFile && src.length() > 0L) {
                        val dest = File(archiveDir, src.name)
                        src.copyTo(dest, overwrite = true)
                        if (!dest.exists() || dest.length() != src.length() || sha256Hex(dest) != sha256Hex(src)) {
                            throw IllegalStateException("Archive verification failed while preserving '${src.name}'.")
                        }
                    }
                }
                archiveDir
            }
        }

        fun promoteVerifiedRecoveryDatabase(
            context: Context,
            verifiedSourceDbFile: File,
            preparedArchiveDir: File? = null
        ): File {
            if (!isCanonicalV20DatabaseIntact(verifiedSourceDbFile)) {
                throw IllegalStateException(
                    "Refusing to promote unverified recovery database '${verifiedSourceDbFile.name}'; existing files preserved untouched."
                )
            }
            val appContext = context.applicationContext
            return synchronized(this) {
                runCatching { INSTANCE?.close() }
                INSTANCE = null
                VERIFIED_INSTANCE = null

                val dbFile = appContext.getDatabasePath(DATABASE_NAME)
                val dbDir = dbFile.parentFile ?: appContext.filesDir
                dbDir.mkdirs()

                val stagingFile = stagingFileFor(appContext)
                val stateFile = reconcileStateFileFor(appContext)

                val archiveDir = preparedArchiveDir?.also {
                    require(it.exists() && it.isDirectory) {
                        "Prepared recovery archive directory '${it.absolutePath}' is missing."
                    }
                } ?: prepareRecoveryArchiveDirectory(appContext)

                val tempTarget = File(dbDir, "${DATABASE_NAME}.recovery_promote.tmp")
                deleteSqliteAuxFiles(tempTarget)
                try {
                    verifiedSourceDbFile.copyTo(tempTarget, overwrite = true)
                    if (!isCanonicalV20DatabaseIntact(tempTarget)) {
                        throw IllegalStateException("Copied recovery database failed post-copy verification.")
                    }
                    promoteRecoveryDatabaseHook?.invoke(tempTarget)
                    deleteSqliteAuxFiles(dbFile)
                    if (!tempTarget.renameTo(dbFile)) {
                        tempTarget.copyTo(dbFile, overwrite = true)
                        tempTarget.delete()
                    }
                    if (!isCanonicalV20DatabaseIntact(dbFile)) {
                        throw IllegalStateException("Promoted database '${dbFile.name}' failed final verification.")
                    }
                } catch (e: Exception) {
                    deleteSqliteAuxFiles(tempTarget)
                    throw e
                }

                // Clear active reconcile lock ONLY after the verified backup DB is in place and archived.
                deleteSqliteAuxFiles(stagingFile)
                stateFile.delete()
                File(stateFile.parentFile, "${stateFile.name}.tmp").delete()
                archiveDir
            }
        }

        private data class VerifiedStagedArchiveEntry(
            val dest: File,
            val stagedTemp: File,
            val expectedLength: Long,
            val expectedSha256: String
        )

        fun rollbackPromotedRecoveryDatabase(
            context: Context,
            archiveDir: File
        ) {
            if (!archiveDir.exists() || !archiveDir.isDirectory) {
                throw IllegalStateException("Recovery archive directory missing; cannot roll back promoted database.")
            }
            val appContext = context.applicationContext
            synchronized(this) {
                runCatching { INSTANCE?.close() }
                INSTANCE = null
                VERIFIED_INSTANCE = null

                val dbFile = appContext.getDatabasePath(DATABASE_NAME)
                val dbDir = dbFile.parentFile ?: appContext.filesDir
                dbDir.mkdirs()

                val stagingFile = stagingFileFor(appContext)
                val stateFile = reconcileStateFileFor(appContext)

                val restoreTargets = listOf(
                    dbFile,
                    File("${dbFile.path}-wal"),
                    File("${dbFile.path}-shm"),
                    File("${dbFile.path}-journal"),
                    stagingFile,
                    File("${stagingFile.path}-wal"),
                    File("${stagingFile.path}-shm"),
                    File("${stagingFile.path}-journal"),
                    stateFile
                )

                // Phase A: Prepare and strictly verify staged copies from archive BEFORE touching ANY live DB or staging files.
                val stagedEntries = mutableListOf<VerifiedStagedArchiveEntry>()
                try {
                    for (dest in restoreTargets) {
                        val archived = File(archiveDir, dest.name)
                        if (archived.exists() && archived.isFile) {
                            val expectedLen = archived.length()
                            if (expectedLen <= 0L) {
                                throw IllegalStateException("Archived recovery file '${archived.name}' is empty; aborting rollback before deleting live files.")
                            }
                            val expectedSha = sha256Hex(archived)
                            val stagedTemp = File(dest.parentFile ?: dbDir, "${dest.name}.rollback_stage.tmp")
                            stagedTemp.delete()
                            archived.copyTo(stagedTemp, overwrite = true)
                            if (!stagedTemp.exists() ||
                                stagedTemp.length() != expectedLen ||
                                sha256Hex(stagedTemp) != expectedSha
                            ) {
                                throw IllegalStateException("Staged archive copy failed integrity verification for '${archived.name}'.")
                            }
                            stagedEntries.add(
                                VerifiedStagedArchiveEntry(
                                    dest = dest,
                                    stagedTemp = stagedTemp,
                                    expectedLength = expectedLen,
                                    expectedSha256 = expectedSha
                                )
                            )
                        }
                    }

                    rollbackArchivePrepareHook?.invoke(
                        archiveDir,
                        stagedEntries.associate { it.dest to it.stagedTemp }
                    )

                    // Phase B: Only after ALL archived files are staged and verified, replace live targets and verify final files.
                    // Archive directory itself is NEVER deleted or modified.
                    deleteSqliteAuxFiles(dbFile)
                    deleteSqliteAuxFiles(stagingFile)
                    stateFile.delete()

                    for (entry in stagedEntries) {
                        rollbackArchivePromoteHook?.invoke(entry.dest)
                        entry.dest.parentFile?.mkdirs()
                        if (entry.dest.exists()) {
                            entry.dest.delete()
                        }
                        if (!entry.stagedTemp.renameTo(entry.dest)) {
                            entry.stagedTemp.copyTo(entry.dest, overwrite = true)
                            entry.stagedTemp.delete()
                        }
                        if (!entry.dest.exists() ||
                            entry.dest.length() != entry.expectedLength ||
                            sha256Hex(entry.dest) != entry.expectedSha256
                        ) {
                            throw IllegalStateException("Restored file '${entry.dest.name}' failed final post-rollback verification.")
                        }
                    }
                } finally {
                    for (entry in stagedEntries) {
                        runCatching { entry.stagedTemp.delete() }
                    }
                    for (dest in restoreTargets) {
                        runCatching {
                            File(dest.parentFile ?: dbDir, "${dest.name}.rollback_stage.tmp").delete()
                        }
                    }
                }
            }
        }
    }
}
