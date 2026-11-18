package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PropertyDao {
    @Query("SELECT * FROM properties ORDER BY createdAt DESC")
    fun getAllProperties(): Flow<List<PropertyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProperty(property: PropertyEntity): Long

    @Update
    suspend fun updateProperty(property: PropertyEntity)

    @Delete
    suspend fun deleteProperty(property: PropertyEntity)

    @Query("DELETE FROM properties")
    suspend fun deleteAll()
}

@Dao
interface UnitDao {
    @Query("SELECT * FROM units ORDER BY unitNumber ASC")
    fun getAllUnits(): Flow<List<UnitEntity>>

    @Query("SELECT * FROM units WHERE id = :unitId")
    suspend fun getUnitById(unitId: Long): UnitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUnit(unit: UnitEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUnits(units: List<UnitEntity>)

    @Update
    suspend fun updateUnit(unit: UnitEntity)

    @Query("UPDATE units SET status = :status WHERE id = :unitId")
    suspend fun updateUnitStatus(unitId: Long, status: String)

    @Delete
    suspend fun deleteUnit(unit: UnitEntity)

    @Query("DELETE FROM units")
    suspend fun deleteAll()
}

@Dao
interface TenantDao {
    @Query("SELECT * FROM tenants ORDER BY createdAt DESC")
    fun getAllTenants(): Flow<List<TenantEntity>>

    @Query("SELECT * FROM tenants WHERE id = :tenantId")
    suspend fun getTenantById(tenantId: Long): TenantEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTenant(tenant: TenantEntity): Long

    @Update
    suspend fun updateTenant(tenant: TenantEntity)

    @Delete
    suspend fun deleteTenant(tenant: TenantEntity)

    @Query("DELETE FROM tenants")
    suspend fun deleteAll()
}

@Dao
interface CustomScheduleDao {
    @Query("SELECT * FROM custom_schedules ORDER BY dueDateMillis ASC")
    fun getAllSchedules(): Flow<List<CustomScheduleItemEntity>>

    @Query("SELECT * FROM custom_schedules WHERE tenantId = :tenantId ORDER BY dueDateMillis ASC")
    suspend fun getSchedulesForTenant(tenantId: Long): List<CustomScheduleItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CustomScheduleItemEntity>)

    @Query("DELETE FROM custom_schedules WHERE tenantId = :tenantId")
    suspend fun deleteForTenant(tenantId: Long)

    @Query("DELETE FROM custom_schedules")
    suspend fun deleteAll()
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments ORDER BY dueDateMillis DESC, createdAt DESC")
    fun getAllPayments(): Flow<List<PaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Update
    suspend fun updatePayment(payment: PaymentEntity)

    @Delete
    suspend fun deletePayment(payment: PaymentEntity)

    @Query("DELETE FROM payments WHERE tenantId = :tenantId AND status != 'PAID'")
    suspend fun deleteUnpaidForTenant(tenantId: Long)

    @Query("DELETE FROM payments")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY dateMillis DESC, createdAt DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Delete
    suspend fun deleteExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface MarketingOfferDao {
    @Query("SELECT * FROM marketing_offers ORDER BY createdAt DESC")
    fun getAllOffers(): Flow<List<MarketingOfferEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOffer(offer: MarketingOfferEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOffers(offers: List<MarketingOfferEntity>)

    @Update
    suspend fun updateOffer(offer: MarketingOfferEntity)

    @Delete
    suspend fun deleteOffer(offer: MarketingOfferEntity)

    @Query("DELETE FROM marketing_offers")
    suspend fun deleteAll()
}

@Dao
interface TaskEventDao {
    @Query("SELECT * FROM task_events ORDER BY isCompleted ASC, dueDateMillis ASC")
    fun getAllTasks(): Flow<List<TaskEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<TaskEventEntity>)

    @Update
    suspend fun updateTask(task: TaskEventEntity)

    @Delete
    suspend fun deleteTask(task: TaskEventEntity)

    @Query("DELETE FROM task_events")
    suspend fun deleteAll()
}

@Dao
interface CommunicationTemplateDao {
    @Query("SELECT * FROM communication_templates ORDER BY createdAt DESC")
    fun getAllTemplates(): Flow<List<CommunicationTemplateEntity>>

    @Query("SELECT COUNT(*) FROM communication_templates")
    suspend fun getTemplateCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: CommunicationTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplates(templates: List<CommunicationTemplateEntity>)

    @Update
    suspend fun updateTemplate(template: CommunicationTemplateEntity)

    @Delete
    suspend fun deleteTemplate(template: CommunicationTemplateEntity)

    @Query("DELETE FROM communication_templates")
    suspend fun deleteAll()
}

@Dao
interface UserAccountDao {
    @Query("SELECT * FROM user_accounts ORDER BY isCurrent DESC, createdAt DESC")
    fun getAllUsers(): Flow<List<UserAccountEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserAccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsers(users: List<UserAccountEntity>)

    @Update
    suspend fun updateUser(user: UserAccountEntity)

    @Delete
    suspend fun deleteUser(user: UserAccountEntity)

    @Query("UPDATE user_accounts SET isCurrent = 0")
    suspend fun clearCurrentFlags()

    @Query("UPDATE user_accounts SET isCurrent = 1 WHERE id = :userId")
    suspend fun setCurrentUser(userId: Long)

    @Query("DELETE FROM user_accounts")
    suspend fun deleteAll()
}
