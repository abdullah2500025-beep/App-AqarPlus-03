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
    @Query("SELECT * FROM properties WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun getAllProperties(): Flow<List<PropertyEntity>>

    @Query("SELECT * FROM properties WHERE id = :propertyId AND isDeleted = 0")
    suspend fun getPropertyById(propertyId: Long): PropertyEntity?

    @Query("SELECT * FROM properties WHERE id = :propertyId")
    suspend fun getPropertyByIdRaw(propertyId: Long): PropertyEntity?

    @Query("SELECT * FROM properties")
    suspend fun getAllPropertiesRaw(): List<PropertyEntity>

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
    @Query("SELECT * FROM units WHERE isDeleted = 0 ORDER BY unitNumber ASC")
    fun getAllUnits(): Flow<List<UnitEntity>>

    @Query("SELECT * FROM units WHERE propertyId = :propertyId AND isDeleted = 0 ORDER BY unitNumber ASC")
    suspend fun getUnitsForPropertyOnce(propertyId: Long): List<UnitEntity>

    @Query("SELECT * FROM units WHERE propertyId = :propertyId ORDER BY unitNumber ASC")
    suspend fun getUnitsForPropertyRaw(propertyId: Long): List<UnitEntity>

    @Query("SELECT * FROM units WHERE id = :unitId AND isDeleted = 0")
    suspend fun getUnitById(unitId: Long): UnitEntity?

    @Query("SELECT * FROM units WHERE id = :unitId")
    suspend fun getUnitByIdRaw(unitId: Long): UnitEntity?

    @Query("SELECT * FROM units")
    suspend fun getAllUnitsRaw(): List<UnitEntity>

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
    @Query("SELECT * FROM tenants WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun getAllTenants(): Flow<List<TenantEntity>>

    @Query("SELECT * FROM tenants WHERE isDeleted = 0")
    suspend fun getAllTenantsOnce(): List<TenantEntity>

    @Query("SELECT * FROM tenants")
    suspend fun getAllTenantsRaw(): List<TenantEntity>

    @Query("SELECT * FROM tenants WHERE id = :tenantId AND isDeleted = 0")
    suspend fun getTenantById(tenantId: Long): TenantEntity?

    @Query("SELECT * FROM tenants WHERE id = :tenantId")
    suspend fun getTenantByIdRaw(tenantId: Long): TenantEntity?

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
    @Query("SELECT * FROM custom_schedules WHERE tenantId IN (SELECT id FROM tenants WHERE isDeleted = 0) ORDER BY dueDateMillis ASC")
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
    @Query("SELECT * FROM payments WHERE isDeleted = 0 ORDER BY dueDateMillis DESC, createdAt DESC")
    fun getAllPayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE isDeleted = 0")
    suspend fun getAllPaymentsOnce(): List<PaymentEntity>

    @Query("SELECT * FROM payments")
    suspend fun getAllPaymentsRaw(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE id = :paymentId AND isDeleted = 0")
    suspend fun getPaymentById(paymentId: Long): PaymentEntity?

    @Query("SELECT * FROM payments WHERE id = :paymentId")
    suspend fun getPaymentByIdRaw(paymentId: Long): PaymentEntity?

    @Query("SELECT * FROM payments WHERE tenantId = :tenantId AND isDeleted = 0 ORDER BY dueDateMillis ASC, installmentNumber ASC")
    suspend fun getPaymentsForTenantOnce(tenantId: Long): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE tenantId = :tenantId ORDER BY dueDateMillis ASC, installmentNumber ASC")
    suspend fun getPaymentsForTenantRaw(tenantId: Long): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE scheduleUid = :scheduleUid AND isDeleted = 0 LIMIT 1")
    suspend fun getPaymentByScheduleUid(scheduleUid: String): PaymentEntity?

    @Query("SELECT * FROM payments WHERE scheduleUid = :scheduleUid LIMIT 1")
    suspend fun getPaymentByScheduleUidRaw(scheduleUid: String): PaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPaymentIgnore(payment: PaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPaymentsIgnore(payments: List<PaymentEntity>)

    @Update
    suspend fun updatePayment(payment: PaymentEntity)

    @Delete
    suspend fun deletePayment(payment: PaymentEntity)

    @Query("DELETE FROM payments WHERE tenantId = :tenantId AND paidAmount <= 0.0 AND status NOT IN ('PAID', 'PARTIALLY_PAID', 'CANCELLED')")
    suspend fun deleteUnpaidForTenant(tenantId: Long)

    @Query("DELETE FROM payments WHERE tenantId = :tenantId AND dueDateMillis >= :fromMillis AND paidAmount <= 0.0 AND isManuallyEdited = 0 AND category = 'RENT' AND status NOT IN ('PAID', 'PARTIALLY_PAID', 'CANCELLED')")
    suspend fun deleteFutureUncollectedScheduledForTenant(tenantId: Long, fromMillis: Long)

    @Query("DELETE FROM payments")
    suspend fun deleteAll()
}

@Dao
interface PaymentCollectionDao {
    @Query("SELECT * FROM payment_collections WHERE isDeleted = 0 ORDER BY collectedAtMillis DESC, createdAt DESC")
    fun getAllCollections(): Flow<List<PaymentCollectionEntity>>

    @Query("SELECT * FROM payment_collections WHERE paymentId = :paymentId AND isDeleted = 0 ORDER BY collectedAtMillis DESC")
    suspend fun getCollectionsForPaymentOnce(paymentId: Long): List<PaymentCollectionEntity>

    @Query("SELECT * FROM payment_collections WHERE paymentId = :paymentId ORDER BY collectedAtMillis DESC")
    suspend fun getCollectionsForPaymentRaw(paymentId: Long): List<PaymentCollectionEntity>

    @Query("SELECT * FROM payment_collections WHERE tenantId = :tenantId AND isDeleted = 0 ORDER BY collectedAtMillis DESC")
    suspend fun getCollectionsForTenantOnce(tenantId: Long): List<PaymentCollectionEntity>

    @Query("SELECT * FROM payment_collections WHERE tenantId = :tenantId ORDER BY collectedAtMillis DESC")
    suspend fun getCollectionsForTenantRaw(tenantId: Long): List<PaymentCollectionEntity>

    @Query("SELECT * FROM payment_collections WHERE id = :id")
    suspend fun getCollectionByIdRaw(id: Long): PaymentCollectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: PaymentCollectionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollections(collections: List<PaymentCollectionEntity>)

    @Update
    suspend fun updateCollection(collection: PaymentCollectionEntity)

    @Query("DELETE FROM payment_collections WHERE paymentId = :paymentId")
    suspend fun deleteForPayment(paymentId: Long)

    @Query("DELETE FROM payment_collections WHERE id = :collectionId")
    suspend fun deleteById(collectionId: Long)

    @Query("DELETE FROM payment_collections")
    suspend fun deleteAll()
}

@Dao
interface ContractAuditLogDao {
    @Query("SELECT * FROM contract_audit_logs WHERE tenantId IN (SELECT id FROM tenants WHERE isDeleted = 0) ORDER BY createdAt DESC")
    fun getAllLogs(): Flow<List<ContractAuditLogEntity>>

    @Query("SELECT * FROM contract_audit_logs WHERE tenantId = :tenantId ORDER BY createdAt DESC")
    suspend fun getLogsForTenantOnce(tenantId: Long): List<ContractAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ContractAuditLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<ContractAuditLogEntity>)

    @Query("DELETE FROM contract_audit_logs")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY dateMillis DESC, createdAt DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE isDeleted = 0")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :expenseId")
    suspend fun getExpenseByIdRaw(expenseId: Long): ExpenseEntity?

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
    @Query("SELECT * FROM marketing_offers WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun getAllOffers(): Flow<List<MarketingOfferEntity>>

    @Query("SELECT * FROM marketing_offers WHERE id = :offerId")
    suspend fun getOfferByIdRaw(offerId: Long): MarketingOfferEntity?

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
interface MarketingLeadDao {
    @Query("SELECT * FROM marketing_leads WHERE isDeleted = 0 ORDER BY CASE WHEN status = 'APPROVED' THEN 1 ELSE 0 END ASC, updatedAt DESC, createdAt DESC")
    fun getAllLeads(): Flow<List<MarketingLeadEntity>>

    @Query("SELECT * FROM marketing_leads WHERE isDeleted = 0")
    suspend fun getAllLeadsOnce(): List<MarketingLeadEntity>

    @Query("SELECT * FROM marketing_leads WHERE id = :leadId AND isDeleted = 0")
    suspend fun getLeadById(leadId: Long): MarketingLeadEntity?

    @Query("SELECT * FROM marketing_leads WHERE id = :leadId")
    suspend fun getLeadByIdRaw(leadId: Long): MarketingLeadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLead(lead: MarketingLeadEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLeads(leads: List<MarketingLeadEntity>)

    @Update
    suspend fun updateLead(lead: MarketingLeadEntity)

    @Delete
    suspend fun deleteLead(lead: MarketingLeadEntity)

    @Query("DELETE FROM marketing_leads")
    suspend fun deleteAll()
}

@Dao
interface TaskEventDao {
    @Query("SELECT * FROM task_events WHERE isDeleted = 0 ORDER BY isCompleted ASC, dueDateMillis ASC")
    fun getAllTasks(): Flow<List<TaskEventEntity>>

    @Query("SELECT * FROM task_events WHERE id = :taskId")
    suspend fun getTaskByIdRaw(taskId: Long): TaskEventEntity?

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
    @Query("SELECT * FROM communication_templates WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun getAllTemplates(): Flow<List<CommunicationTemplateEntity>>

    @Query("SELECT * FROM communication_templates WHERE id = :templateId")
    suspend fun getTemplateByIdRaw(templateId: Long): CommunicationTemplateEntity?

    @Query("SELECT COUNT(*) FROM communication_templates WHERE isDeleted = 0")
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
    @Query("SELECT * FROM user_accounts WHERE isDeleted = 0 ORDER BY isCurrent DESC, createdAt DESC")
    fun getAllUsers(): Flow<List<UserAccountEntity>>

    @Query("SELECT * FROM user_accounts WHERE id = :userId")
    suspend fun getUserByIdRaw(userId: Long): UserAccountEntity?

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

    @Query("UPDATE user_accounts SET isCurrent = 1 WHERE id = :userId AND isDeleted = 0")
    suspend fun setCurrentUser(userId: Long)

    @Query("DELETE FROM user_accounts")
    suspend fun deleteAll()
}

@Dao
interface NotificationLogDao {
    @Query("SELECT * FROM notification_logs WHERE isDismissed = 0 ORDER BY deliveredAtMillis DESC, triggerAtMillis DESC")
    fun getVisibleLogs(): Flow<List<NotificationLogEntity>>

    @Query("SELECT * FROM notification_logs ORDER BY deliveredAtMillis DESC")
    suspend fun getAllLogsOnce(): List<NotificationLogEntity>

    @Query("SELECT * FROM notification_logs WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun getByDedupKey(dedupKey: String): NotificationLogEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: NotificationLogEntity): Long

    @Query("UPDATE notification_logs SET systemDelivered = 1, deliveredAtMillis = :deliveredAt WHERE dedupKey = :dedupKey AND systemDelivered = 0")
    suspend fun markSystemDelivered(dedupKey: String, deliveredAt: Long): Int

    @Query("UPDATE notification_logs SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE notification_logs SET isRead = 1 WHERE isDismissed = 0")
    suspend fun markAllRead()

    @Query("UPDATE notification_logs SET isDismissed = 1, isRead = 1 WHERE id = :id")
    suspend fun dismissLog(id: Long)

    @Query("SELECT notificationId FROM notification_logs WHERE dedupKey LIKE :prefix || '%'")
    suspend fun getNotificationIdsByPrefix(prefix: String): List<Int>

    @Query("DELETE FROM notification_logs WHERE dedupKey LIKE :prefix || '%'")
    suspend fun deleteByDedupPrefix(prefix: String)

    @Query("DELETE FROM notification_logs")
    suspend fun deleteAll()
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM activity_logs ORDER BY createdAt DESC, id DESC LIMIT 120")
    fun getAllActivityLogs(): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs ORDER BY createdAt DESC, id DESC")
    suspend fun getAllActivityLogsOnce(): List<ActivityLogEntity>

    @Query("SELECT * FROM activity_logs ORDER BY createdAt DESC, id DESC LIMIT :limit")
    suspend fun getRecentActivityLogsOnce(limit: Int = 50): List<ActivityLogEntity>

    @Query("SELECT * FROM activity_logs WHERE id = :id")
    suspend fun getById(id: Long): ActivityLogEntity?

    @Query("SELECT * FROM activity_logs WHERE id > :afterLogId AND isUndone = 0 AND operationType != 'UNDO_ACTION' AND entityType = :entityType AND entityId = :entityId")
    suspend fun getNewerActiveLogsForEntity(afterLogId: Long, entityType: String, entityId: Long): List<ActivityLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ActivityLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<ActivityLogEntity>)

    @Update
    suspend fun update(log: ActivityLogEntity)

    @Query("DELETE FROM activity_logs")
    suspend fun deleteAll()
}
