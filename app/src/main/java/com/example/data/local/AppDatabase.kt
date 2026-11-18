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
        TaskEventEntity::class,
        CommunicationTemplateEntity::class,
        UserAccountEntity::class
    ],
    version = 5,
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
    abstract fun taskEventDao(): TaskEventDao
    abstract fun communicationTemplateDao(): CommunicationTemplateDao
    abstract fun userAccountDao(): UserAccountDao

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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "emerald_estate_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
