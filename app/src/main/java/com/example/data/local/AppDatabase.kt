package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        PaymentCollectionEntity::class,
        ContractAuditLogEntity::class,
        ActivityLogEntity::class
    ],
    version = 12,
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
    abstract fun userAccountDao(): UserAccountDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun paymentCollectionDao(): PaymentCollectionDao
    abstract fun contractAuditLogDao(): ContractAuditLogDao
    abstract fun activityLogDao(): ActivityLogDao

    companion object {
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

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tenants ADD COLUMN totalContractRent REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE tenants ADD COLUMN firstDueDateMillis INTEGER")
                db.execSQL("ALTER TABLE tenants ADD COLUMN installmentsCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tenants ADD COLUMN contractVersion INTEGER NOT NULL DEFAULT 1")

                db.execSQL("ALTER TABLE custom_schedules ADD COLUMN installmentIndex INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE payments ADD COLUMN scheduleUid TEXT")
                db.execSQL("ALTER TABLE payments ADD COLUMN installmentNumber INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payments ADD COLUMN installmentsTotal INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payments ADD COLUMN paidAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE payments ADD COLUMN isManuallyEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payments ADD COLUMN contractVersion INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE payments ADD COLUMN cancelledAtMillis INTEGER")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_payments_scheduleUid ON payments(scheduleUid)")

                db.execSQL("UPDATE payments SET paidAmount = amount WHERE status = 'PAID' AND paidAmount = 0.0")
                db.execSQL("UPDATE payments SET status = 'SCHEDULED' WHERE status = 'PENDING'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS payment_collections (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        paymentId INTEGER NOT NULL,
                        receiptNumber TEXT NOT NULL,
                        tenantId INTEGER,
                        propertyId INTEGER,
                        unitId INTEGER,
                        amount REAL NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        collectedAtMillis INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(paymentId) REFERENCES payments(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_collections_paymentId ON payment_collections(paymentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_collections_tenantId ON payment_collections(tenantId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_collections_propertyId ON payment_collections(propertyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_collections_unitId ON payment_collections(unitId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_payment_collections_receiptNumber ON payment_collections(receiptNumber)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS contract_audit_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        tenantId INTEGER NOT NULL,
                        contractVersion INTEGER NOT NULL,
                        actionType TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(tenantId) REFERENCES tenants(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contract_audit_logs_tenantId ON contract_audit_logs(tenantId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contract_audit_logs_createdAt ON contract_audit_logs(createdAt)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE properties ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE properties ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE units ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE units ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE tenants ADD COLUMN iconKey TEXT NOT NULL DEFAULT 'PERSON'")
                db.execSQL("ALTER TABLE tenants ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tenants ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE payments ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payments ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE payment_collections ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payment_collections ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE expenses ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE expenses ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE marketing_offers ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE marketing_offers ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE marketing_leads ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE marketing_leads ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE task_events ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE task_events ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE communication_templates ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE communication_templates ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL("ALTER TABLE user_accounts ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_accounts ADD COLUMN deletedAtMillis INTEGER")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS activity_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        actionUid TEXT NOT NULL,
                        operationType TEXT NOT NULL,
                        entityType TEXT NOT NULL,
                        entityId INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        beforeSnapshotJson TEXT NOT NULL,
                        afterSnapshotJson TEXT NOT NULL,
                        isUndoable INTEGER NOT NULL,
                        nonUndoableReason TEXT NOT NULL,
                        isUndone INTEGER NOT NULL,
                        undoneAtMillis INTEGER,
                        undoneByLogId INTEGER,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_logs_entityType ON activity_logs(entityType)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_logs_entityId ON activity_logs(entityId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_logs_createdAt ON activity_logs(createdAt)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "emerald_estate_db"
                )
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
                        MIGRATION_11_12
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
