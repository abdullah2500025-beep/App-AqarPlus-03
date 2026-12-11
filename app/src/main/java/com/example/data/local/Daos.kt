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

    @Query("SELECT * FROM properties ORDER BY createdAt DESC")
    suspend fun getAllPropertiesOnce(): List<PropertyEntity>

    @Query("SELECT * FROM properties WHERE id = :propertyId")
    suspend fun getPropertyById(propertyId: Long): PropertyEntity?

    @Query("SELECT * FROM properties WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): PropertyEntity?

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

    @Query("SELECT * FROM units ORDER BY unitNumber ASC")
    suspend fun getAllUnitsOnce(): List<UnitEntity>

    @Query("SELECT * FROM units WHERE propertyId = :propertyId ORDER BY unitNumber ASC")
    suspend fun getUnitsForPropertyOnce(propertyId: Long): List<UnitEntity>

    @Query("SELECT * FROM units WHERE id = :unitId")
    suspend fun getUnitById(unitId: Long): UnitEntity?

    @Query("SELECT * FROM units WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): UnitEntity?

    @Query("UPDATE units SET propertyId = :targetPropertyId WHERE propertyId = :oldPropertyId")
    suspend fun reassignProperty(oldPropertyId: Long, targetPropertyId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUnit(unit: UnitEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUnits(units: List<UnitEntity>)

    @Update
    suspend fun updateUnit(unit: UnitEntity)

    @Query("UPDATE units SET status = :status, isManuallyEdited = CASE WHEN sourceSystem = 'MICROSOFT_TODO' THEN 1 ELSE isManuallyEdited END WHERE id = :unitId")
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

    @Query("SELECT * FROM tenants")
    suspend fun getAllTenantsOnce(): List<TenantEntity>

    @Query("SELECT * FROM tenants WHERE id = :tenantId")
    suspend fun getTenantById(tenantId: Long): TenantEntity?

    @Query("SELECT * FROM tenants WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): TenantEntity?

    @Query("UPDATE tenants SET propertyId = :targetPropertyId WHERE propertyId = :oldPropertyId")
    suspend fun reassignProperty(oldPropertyId: Long, targetPropertyId: Long)

    @Query("UPDATE tenants SET unitId = :targetUnitId WHERE unitId = :oldUnitId")
    suspend fun reassignUnit(oldUnitId: Long, targetUnitId: Long)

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

    @Query("SELECT * FROM custom_schedules ORDER BY dueDateMillis ASC")
    suspend fun getAllSchedulesOnce(): List<CustomScheduleItemEntity>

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

    @Query("SELECT * FROM payments ORDER BY dueDateMillis DESC, createdAt DESC")
    suspend fun getAllPaymentsOnce(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE tenantId = :tenantId ORDER BY dueDateMillis ASC, createdAt ASC")
    suspend fun getPaymentsForTenantOnce(tenantId: Long): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): PaymentEntity?

    @Query("UPDATE payments SET tenantId = :targetTenantId WHERE tenantId = :oldTenantId")
    suspend fun reassignTenant(oldTenantId: Long, targetTenantId: Long)

    @Query("UPDATE payments SET unitId = :targetUnitId WHERE unitId = :oldUnitId")
    suspend fun reassignUnit(oldUnitId: Long, targetUnitId: Long)

    @Query("UPDATE payments SET propertyId = :targetPropertyId WHERE propertyId = :oldPropertyId")
    suspend fun reassignProperty(oldPropertyId: Long, targetPropertyId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Update
    suspend fun updatePayment(payment: PaymentEntity)

    @Delete
    suspend fun deletePayment(payment: PaymentEntity)

    @Query("SELECT id FROM payments WHERE propertyId = :propertyId")
    suspend fun getIdsForPropertyOnce(propertyId: Long): List<Long>

    @Query("SELECT id FROM payments WHERE unitId = :unitId")
    suspend fun getIdsForUnitOnce(unitId: Long): List<Long>

    @Query("SELECT id FROM payments WHERE tenantId = :tenantId")
    suspend fun getIdsForTenantOnce(tenantId: Long): List<Long>

    @Query("DELETE FROM payments WHERE propertyId = :propertyId AND status IN ('PENDING', 'OVERDUE')")
    suspend fun deleteUnpaidForProperty(propertyId: Long)

    @Query("UPDATE payments SET propertyId = NULL, unitId = NULL WHERE propertyId = :propertyId")
    suspend fun clearPropertyAndUnitForProperty(propertyId: Long)

    @Query("DELETE FROM payments WHERE unitId = :unitId AND status IN ('PENDING', 'OVERDUE')")
    suspend fun deleteUnpaidForUnit(unitId: Long)

    @Query("UPDATE payments SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)

    @Query("UPDATE payments SET tenantId = NULL WHERE tenantId = :tenantId")
    suspend fun clearTenantReference(tenantId: Long)

    @Query("UPDATE payments SET installmentId = NULL WHERE installmentId = :installmentId")
    suspend fun clearInstallmentReference(installmentId: Long)

    @Query("UPDATE payments SET installmentId = NULL WHERE tenantId = :tenantId")
    suspend fun clearInstallmentReferenceForTenant(tenantId: Long)

    @Query("DELETE FROM payments WHERE tenantId = :tenantId AND status IN ('PENDING', 'OVERDUE')")
    suspend fun deleteUnpaidForTenant(tenantId: Long)

    @Query("DELETE FROM payments")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY dateMillis DESC, createdAt DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY dateMillis DESC, createdAt DESC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :expenseId LIMIT 1")
    suspend fun getExpenseById(expenseId: Long): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): ExpenseEntity?

    @Query("UPDATE expenses SET propertyId = :targetPropertyId WHERE propertyId = :oldPropertyId")
    suspend fun reassignProperty(oldPropertyId: Long, targetPropertyId: Long)

    @Query("UPDATE expenses SET unitId = :targetUnitId WHERE unitId = :oldUnitId")
    suspend fun reassignUnit(oldUnitId: Long, targetUnitId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Delete
    suspend fun deleteExpense(expense: ExpenseEntity)

    @Query("UPDATE expenses SET propertyId = NULL, unitId = NULL WHERE propertyId = :propertyId")
    suspend fun clearPropertyAndUnitForProperty(propertyId: Long)

    @Query("UPDATE expenses SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface MarketingOfferDao {
    @Query("SELECT * FROM marketing_offers ORDER BY createdAt DESC")
    fun getAllOffers(): Flow<List<MarketingOfferEntity>>

    @Query("SELECT * FROM marketing_offers")
    suspend fun getAllOffersOnce(): List<MarketingOfferEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOffer(offer: MarketingOfferEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOffers(offers: List<MarketingOfferEntity>)

    @Update
    suspend fun updateOffer(offer: MarketingOfferEntity)

    @Delete
    suspend fun deleteOffer(offer: MarketingOfferEntity)

    @Query("UPDATE marketing_offers SET propertyId = NULL, unitId = NULL WHERE propertyId = :propertyId")
    suspend fun clearPropertyAndUnitForProperty(propertyId: Long)

    @Query("UPDATE marketing_offers SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)

    @Query("DELETE FROM marketing_offers")
    suspend fun deleteAll()
}

@Dao
interface MarketingLeadDao {
    @Query("SELECT * FROM marketing_leads ORDER BY CASE WHEN status = 'APPROVED' THEN 1 ELSE 0 END ASC, updatedAt DESC, createdAt DESC")
    fun getAllLeads(): Flow<List<MarketingLeadEntity>>

    @Query("SELECT * FROM marketing_leads")
    suspend fun getAllLeadsOnce(): List<MarketingLeadEntity>

    @Query("SELECT * FROM marketing_leads WHERE id = :leadId")
    suspend fun getLeadById(leadId: Long): MarketingLeadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLead(lead: MarketingLeadEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLeads(leads: List<MarketingLeadEntity>)

    @Update
    suspend fun updateLead(lead: MarketingLeadEntity)

    @Delete
    suspend fun deleteLead(lead: MarketingLeadEntity)

    @Query("UPDATE marketing_leads SET propertyId = NULL, unitId = NULL, convertedUnitId = NULL, desiredUnitIdsJoined = '' WHERE propertyId = :propertyId")
    suspend fun clearPropertyAndUnitForProperty(propertyId: Long)

    @Query("UPDATE marketing_leads SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearDesiredUnitReference(unitId: Long)

    @Query("UPDATE marketing_leads SET convertedUnitId = NULL WHERE convertedUnitId = :unitId")
    suspend fun clearApprovedUnitReference(unitId: Long)

    @Query("UPDATE marketing_leads SET convertedTenantId = NULL WHERE convertedTenantId = :tenantId")
    suspend fun clearConvertedTenantReference(tenantId: Long)

    @Query("DELETE FROM marketing_leads")
    suspend fun deleteAll()
}

@Dao
interface TaskEventDao {
    @Query("SELECT * FROM task_events ORDER BY isCompleted ASC, dueDateMillis ASC")
    fun getAllTasks(): Flow<List<TaskEventEntity>>

    @Query("SELECT * FROM task_events ORDER BY isCompleted ASC, dueDateMillis ASC")
    suspend fun getAllTasksOnce(): List<TaskEventEntity>

    @Query("SELECT * FROM task_events WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): TaskEventEntity?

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
interface ContactExportTemplateDao {
    @Query("SELECT * FROM contact_export_templates ORDER BY isDefault DESC, updatedAtMillis DESC, id DESC")
    fun getAllTemplates(): Flow<List<ContactExportTemplateEntity>>

    @Query("SELECT * FROM contact_export_templates ORDER BY isDefault DESC, updatedAtMillis DESC, id DESC")
    suspend fun getAllTemplatesOnce(): List<ContactExportTemplateEntity>

    @Query("SELECT * FROM contact_export_templates WHERE id = :id LIMIT 1")
    suspend fun getTemplateById(id: Long): ContactExportTemplateEntity?

    @Query("SELECT * FROM contact_export_templates WHERE isDefault = 1 ORDER BY updatedAtMillis DESC, id DESC LIMIT 1")
    suspend fun getDefaultTemplateOnce(): ContactExportTemplateEntity?

    @Query("SELECT COUNT(*) FROM contact_export_templates")
    suspend fun getTemplateCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: ContactExportTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplates(templates: List<ContactExportTemplateEntity>)

    @Update
    suspend fun updateTemplate(template: ContactExportTemplateEntity)

    @Query("UPDATE contact_export_templates SET isDefault = 0 WHERE isDefault != 0")
    suspend fun clearAllDefaultFlags()

    @Query("UPDATE contact_export_templates SET isDefault = 1, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun setDefaultById(id: Long, updatedAtMillis: Long)

    @Query("DELETE FROM contact_export_templates WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM contact_export_templates")
    suspend fun deleteAll()
}

@Dao
interface UserAccountDao {
    @Query("SELECT * FROM user_accounts ORDER BY isCurrent DESC, createdAt DESC")
    fun getAllUsers(): Flow<List<UserAccountEntity>>

    @Query("SELECT * FROM user_accounts WHERE isCurrent = 1 ORDER BY createdAt DESC LIMIT 1")
    suspend fun getCurrentUserOnce(): UserAccountEntity?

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

    @Query("UPDATE notification_logs SET isRead = 1 WHERE dedupKey = :dedupKey")
    suspend fun markReadByDedupKey(dedupKey: String)

    @Query("UPDATE notification_logs SET isRead = 1 WHERE isDismissed = 0")
    suspend fun markAllRead()

    @Query("UPDATE notification_logs SET isDismissed = 1, isRead = 1 WHERE id = :id")
    suspend fun dismissLog(id: Long)

    @Query("DELETE FROM notification_logs WHERE dedupKey = :dedupKey")
    suspend fun deleteByDedupKey(dedupKey: String)

    @Query(
        "UPDATE notification_logs " +
            "SET title = :title, body = :body, targetRoute = :targetRoute, targetEntityId = :targetEntityId, " +
            "triggerAtMillis = :triggerAtMillis, deliveredAtMillis = :deliveredAt, systemDelivered = 0 " +
            "WHERE dedupKey = :dedupKey"
    )
    suspend fun updateContentAndResetDelivery(
        dedupKey: String,
        title: String,
        body: String,
        targetRoute: String,
        targetEntityId: Long?,
        triggerAtMillis: Long,
        deliveredAt: Long
    ): Int

    @Query("UPDATE notification_logs SET systemDelivered = 0 WHERE dedupKey = :dedupKey AND systemDelivered = 1")
    suspend fun resetSystemDeliveredByDedupKey(dedupKey: String): Int

    @Query("SELECT notificationId FROM notification_logs WHERE dedupKey LIKE :prefix || '%'")
    suspend fun getNotificationIdsByPrefix(prefix: String): List<Int>

    @Query("DELETE FROM notification_logs WHERE dedupKey LIKE :prefix || '%'")
    suspend fun deleteByDedupPrefix(prefix: String)

    @Query("DELETE FROM notification_logs")
    suspend fun deleteAll()
}

@Dao
interface LeaseGroupDao {
    @Query("SELECT * FROM lease_groups ORDER BY createdAt DESC")
    fun getAllLeaseGroups(): Flow<List<LeaseGroupEntity>>

    @Query("SELECT * FROM lease_groups")
    suspend fun getAllLeaseGroupsOnce(): List<LeaseGroupEntity>

    @Query("SELECT * FROM lease_groups WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): LeaseGroupEntity?

    @Query("UPDATE lease_groups SET propertyId = :targetPropertyId WHERE propertyId = :oldPropertyId")
    suspend fun reassignProperty(oldPropertyId: Long, targetPropertyId: Long)

    @Update
    suspend fun updateLeaseGroup(group: LeaseGroupEntity)

    @Delete
    suspend fun deleteLeaseGroup(group: LeaseGroupEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLeaseGroup(group: LeaseGroupEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLeaseGroups(groups: List<LeaseGroupEntity>)

    @Query("SELECT * FROM lease_group_units")
    fun getAllCrossRefs(): Flow<List<LeaseGroupUnitCrossRef>>

    @Query("SELECT * FROM lease_group_units")
    fun getAllLeaseGroupUnits(): Flow<List<LeaseGroupUnitCrossRef>>

    @Query("SELECT * FROM lease_group_units")
    suspend fun getAllCrossRefsOnce(): List<LeaseGroupUnitCrossRef>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(crossRef: LeaseGroupUnitCrossRef): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRefs(crossRefs: List<LeaseGroupUnitCrossRef>)

    @Query("DELETE FROM lease_group_units WHERE leaseGroupId = :leaseGroupId")
    suspend fun deleteCrossRefsForGroup(leaseGroupId: Long)

    @Query("DELETE FROM lease_group_units")
    suspend fun deleteAllCrossRefs()

    @Query("DELETE FROM lease_groups")
    suspend fun deleteAllGroups()

    @Query("SELECT id FROM lease_groups WHERE propertyId = :propertyId")
    suspend fun getGroupIdsForPropertyOnce(propertyId: Long): List<Long>

    @Query("DELETE FROM lease_groups WHERE propertyId = :propertyId")
    suspend fun deleteGroupsForProperty(propertyId: Long)

    @Query("SELECT * FROM lease_group_units WHERE unitId = :unitId")
    suspend fun getCrossRefsForUnitOnce(unitId: Long): List<LeaseGroupUnitCrossRef>

    @Query("SELECT COUNT(*) FROM lease_group_units WHERE leaseGroupId = :leaseGroupId")
    suspend fun countCrossRefsForGroupOnce(leaseGroupId: Long): Int

    @Query("DELETE FROM lease_group_units WHERE unitId = :unitId")
    suspend fun deleteCrossRefsForUnit(unitId: Long)

    @Query("DELETE FROM lease_groups WHERE id = :leaseGroupId")
    suspend fun deleteById(leaseGroupId: Long)

    @Query("DELETE FROM lease_groups")
    suspend fun deleteAllLeaseGroups()
}

@Dao
interface PersonUnitRoleDao {
    @Query("SELECT * FROM person_unit_roles ORDER BY isPrimaryContact DESC, createdAt ASC")
    fun getAllRoles(): Flow<List<PersonUnitRoleEntity>>

    @Query("SELECT * FROM person_unit_roles")
    suspend fun getAllRolesOnce(): List<PersonUnitRoleEntity>

    @Query("SELECT * FROM person_unit_roles WHERE unitId = :unitId ORDER BY isPrimaryContact DESC, createdAt ASC")
    suspend fun getRolesForUnitOnce(unitId: Long): List<PersonUnitRoleEntity>

    @Query("SELECT * FROM person_unit_roles WHERE tenantId = :tenantId")
    suspend fun getRolesForTenantOnce(tenantId: Long): List<PersonUnitRoleEntity>

    @Query("SELECT * FROM person_unit_roles WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): PersonUnitRoleEntity?

    @Query("UPDATE person_unit_roles SET tenantId = :targetTenantId WHERE tenantId = :oldTenantId")
    suspend fun reassignTenant(oldTenantId: Long, targetTenantId: Long)

    @Query("UPDATE person_unit_roles SET unitId = :targetUnitId WHERE unitId = :oldUnitId")
    suspend fun reassignUnit(oldUnitId: Long, targetUnitId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRole(role: PersonUnitRoleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoles(roles: List<PersonUnitRoleEntity>)

    @Delete
    suspend fun deleteRole(role: PersonUnitRoleEntity)

    @Query("DELETE FROM person_unit_roles WHERE tenantId = :tenantId AND isPrimaryContact = 0")
    suspend fun deleteSecondaryRolesForTenant(tenantId: Long)

    @Query("DELETE FROM person_unit_roles")
    suspend fun deleteAll()
    @Query("UPDATE person_unit_roles SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)
}

@Dao
interface ImportedAttachmentDao {
    @Query("SELECT * FROM imported_attachments ORDER BY createdAt DESC")
    fun getAllAttachments(): Flow<List<ImportedAttachmentEntity>>

    @Query("SELECT * FROM imported_attachments")
    suspend fun getAllAttachmentsOnce(): List<ImportedAttachmentEntity>

    @Query("SELECT * FROM imported_attachments WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceSystem: String, sourceKey: String): ImportedAttachmentEntity?

    @Query("SELECT * FROM imported_attachments WHERE sourceAttachmentId = :attachmentId LIMIT 1")
    suspend fun getBySourceAttachmentId(attachmentId: String): ImportedAttachmentEntity?

    @Query("SELECT * FROM imported_attachments WHERE sha256 = :sha256 AND validationStatus = 'VERIFIED' LIMIT 1")
    suspend fun getVerifiedBySha256(sha256: String): ImportedAttachmentEntity?

    @Query("UPDATE imported_attachments SET tenantId = :targetTenantId WHERE tenantId = :oldTenantId")
    suspend fun reassignTenant(oldTenantId: Long, targetTenantId: Long)

    @Query("UPDATE imported_attachments SET unitId = :targetUnitId WHERE unitId = :oldUnitId")
    suspend fun reassignUnit(oldUnitId: Long, targetUnitId: Long)

    @Query("UPDATE imported_attachments SET propertyId = :targetPropertyId WHERE propertyId = :oldPropertyId")
    suspend fun reassignProperty(oldPropertyId: Long, targetPropertyId: Long)

    @Query("UPDATE imported_attachments SET propertyId = NULL, unitId = NULL WHERE propertyId = :propertyId")
    suspend fun clearPropertyAndUnitForProperty(propertyId: Long)

    @Query("UPDATE imported_attachments SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)

    @Query("UPDATE imported_attachments SET tenantId = NULL WHERE tenantId = :tenantId")
    suspend fun clearTenantReference(tenantId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: ImportedAttachmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachments(attachments: List<ImportedAttachmentEntity>)

    @Update
    suspend fun updateAttachment(attachment: ImportedAttachmentEntity)

    @Delete
    suspend fun deleteAttachment(attachment: ImportedAttachmentEntity)

    @Query("DELETE FROM imported_attachments")
    suspend fun deleteAll()
}

@Dao
interface ImportBatchDao {
    @Query(
        "SELECT id, sourceSystem, accountEmail, accountName, status, totalItems, processedItems, " +
            "importedProperties, importedUnits, importedTenants, importedLeaseGroups, importedPayments, " +
            "importedAttachments, skippedDuplicates, needsReviewCount, failedFilesCount, " +
            "'' AS rawSnapshotJson, checkpointJson, startedAt, completedAt " +
            "FROM import_batches ORDER BY startedAt DESC"
    )
    fun getAllBatches(): Flow<List<ImportBatchEntity>>

    @Query("SELECT * FROM import_batches ORDER BY startedAt DESC")
    suspend fun getAllBatchesOnce(): List<ImportBatchEntity>

    @Query("SELECT * FROM import_batches WHERE status = 'IN_PROGRESS' ORDER BY startedAt DESC LIMIT 1")
    suspend fun getLatestInProgressBatch(): ImportBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(batch: ImportBatchEntity): Long

    @Update
    suspend fun updateBatch(batch: ImportBatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatches(batches: List<ImportBatchEntity>)

    @Query("SELECT * FROM import_item_logs WHERE sourceSystem = :sourceSystem AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getLogBySourceKey(sourceSystem: String, sourceKey: String): ImportItemLogEntity?

    @Query("SELECT * FROM import_item_logs WHERE batchId = :batchId")
    suspend fun getLogsForBatch(batchId: Long): List<ImportItemLogEntity>

    @Query("SELECT * FROM import_item_logs ORDER BY updatedAt DESC")
    fun getAllItemLogs(): Flow<List<ImportItemLogEntity>>

    @Query("SELECT * FROM import_item_logs ORDER BY updatedAt DESC")
    suspend fun getAllItemLogsOnce(): List<ImportItemLogEntity>

    @Query("SELECT * FROM import_item_logs")
    suspend fun getAllLogsOnce(): List<ImportItemLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItemLog(log: ImportItemLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<ImportItemLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItemLogs(logs: List<ImportItemLogEntity>)

    @Query("DELETE FROM import_item_logs")
    suspend fun deleteAllLogs()

    @Query("DELETE FROM import_batches")
    suspend fun deleteAllBatches()
}

@Dao
interface FormDraftDao {
    @Query("SELECT * FROM form_drafts WHERE status != 'APPROVED' ORDER BY updatedAtMillis DESC")
    fun getActiveDrafts(): Flow<List<FormDraftEntity>>

    @Query("SELECT * FROM form_drafts WHERE status != 'APPROVED' ORDER BY updatedAtMillis DESC")
    suspend fun getActiveDraftsOnce(): List<FormDraftEntity>

    @Query("SELECT * FROM form_drafts WHERE formType = :formType AND status != 'APPROVED' ORDER BY updatedAtMillis DESC")
    fun getActiveDraftsByFormType(formType: String): Flow<List<FormDraftEntity>>

    @Query("SELECT * FROM form_drafts ORDER BY updatedAtMillis DESC")
    suspend fun getAllDraftsOnce(): List<FormDraftEntity>

    @Query("SELECT * FROM form_drafts WHERE id = :id LIMIT 1")
    suspend fun getDraftByIdOnce(id: Long): FormDraftEntity?

    @Query("SELECT * FROM form_drafts WHERE draftUuid = :draftUuid LIMIT 1")
    suspend fun getDraftByUuidOnce(draftUuid: String): FormDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraft(draft: FormDraftEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDrafts(drafts: List<FormDraftEntity>)

    @Update
    suspend fun updateDraft(draft: FormDraftEntity)

    @Query(
        "UPDATE form_drafts SET status = 'APPROVED', convertedEntityId = :convertedEntityId, " +
            "approvedAtMillis = :approvedAtMillis, updatedAtMillis = :approvedAtMillis " +
            "WHERE id = :draftId AND status != 'APPROVED'"
    )
    suspend fun markDraftApprovedIfPending(
        draftId: Long,
        convertedEntityId: Long,
        approvedAtMillis: Long
    ): Int

    @Query("DELETE FROM form_drafts WHERE id = :draftId")
    suspend fun deleteDraftById(draftId: Long)

    @Delete
    suspend fun deleteDraft(draft: FormDraftEntity)

    @Query("DELETE FROM form_drafts")
    suspend fun deleteAll()
}

@Dao
interface PaymentScheduleDao {
    @Query("SELECT * FROM payment_schedules ORDER BY createdAtMillis DESC")
    fun getAllSchedules(): Flow<List<PaymentScheduleEntity>>

    @Query("SELECT * FROM payment_schedules ORDER BY createdAtMillis DESC")
    suspend fun getAllSchedulesOnce(): List<PaymentScheduleEntity>

    @Query("SELECT * FROM payment_schedules WHERE tenantId = :tenantId ORDER BY version DESC")
    suspend fun getSchedulesForTenantOnce(tenantId: Long): List<PaymentScheduleEntity>

    @Query("SELECT * FROM payment_schedules WHERE scheduleKey = :scheduleKey LIMIT 1")
    suspend fun getByScheduleKey(scheduleKey: String): PaymentScheduleEntity?

    @Query("SELECT COALESCE(MAX(planSequence), 0) FROM payment_schedules")
    suspend fun getMaxPlanSequenceOnce(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSchedule(schedule: PaymentScheduleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedules(schedules: List<PaymentScheduleEntity>)

    @Update
    suspend fun updateSchedule(schedule: PaymentScheduleEntity)

    @Query("SELECT * FROM payment_schedules WHERE propertyId = :propertyId")
    suspend fun getSchedulesForPropertyOnce(propertyId: Long): List<PaymentScheduleEntity>

    @Query("SELECT * FROM payment_schedules WHERE unitId = :unitId")
    suspend fun getSchedulesForUnitOnce(unitId: Long): List<PaymentScheduleEntity>

    @Query("SELECT COUNT(*) FROM scheduled_installments WHERE scheduleId = :scheduleId")
    suspend fun countInstallmentsForScheduleOnce(scheduleId: Long): Int

    @Query("UPDATE payment_schedules SET propertyId = NULL, unitId = NULL WHERE id = :scheduleId")
    suspend fun clearPropertyAndUnitById(scheduleId: Long)

    @Query("UPDATE payment_schedules SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)

    @Query("DELETE FROM payment_schedules WHERE id = :scheduleId")
    suspend fun deleteById(scheduleId: Long)

    @Query("DELETE FROM payment_schedules")
    suspend fun deleteAll()
}

@Dao
interface ScheduledInstallmentDao {
    @Query("SELECT * FROM scheduled_installments ORDER BY dueDateMillis ASC, periodIndex ASC")
    fun getAllInstallments(): Flow<List<ScheduledInstallmentEntity>>

    @Query("SELECT * FROM scheduled_installments ORDER BY dueDateMillis ASC, periodIndex ASC")
    suspend fun getAllInstallmentsOnce(): List<ScheduledInstallmentEntity>

    @Query("SELECT * FROM scheduled_installments WHERE approvalState = 'PENDING_REVIEW' AND status != 'CANCELLED' ORDER BY dueDateMillis ASC")
    fun getPendingReviewInstallments(): Flow<List<ScheduledInstallmentEntity>>

    @Query("SELECT * FROM scheduled_installments WHERE scheduleId = :scheduleId ORDER BY dueDateMillis ASC, periodIndex ASC")
    suspend fun getInstallmentsForScheduleOnce(scheduleId: Long): List<ScheduledInstallmentEntity>

    @Query("SELECT * FROM scheduled_installments WHERE tenantId = :tenantId ORDER BY dueDateMillis ASC, periodIndex ASC")
    suspend fun getInstallmentsForTenantOnce(tenantId: Long): List<ScheduledInstallmentEntity>

    @Query("SELECT * FROM scheduled_installments WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: Long): ScheduledInstallmentEntity?

    @Query("SELECT * FROM scheduled_installments WHERE installmentKey = :installmentKey LIMIT 1")
    suspend fun getByInstallmentKey(installmentKey: String): ScheduledInstallmentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInstallment(installment: ScheduledInstallmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstallments(installments: List<ScheduledInstallmentEntity>)

    @Update
    suspend fun updateInstallment(installment: ScheduledInstallmentEntity)

    @Query("SELECT * FROM scheduled_installments WHERE propertyId = :propertyId")
    suspend fun getInstallmentsForPropertyOnce(propertyId: Long): List<ScheduledInstallmentEntity>

    @Query("SELECT * FROM scheduled_installments WHERE unitId = :unitId")
    suspend fun getInstallmentsForUnitOnce(unitId: Long): List<ScheduledInstallmentEntity>

    @Query("UPDATE scheduled_installments SET propertyId = NULL, unitId = NULL WHERE propertyId = :propertyId")
    suspend fun clearPropertyAndUnitForProperty(propertyId: Long)

    @Query("UPDATE scheduled_installments SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)

    @Query("UPDATE scheduled_installments SET tenantId = NULL WHERE tenantId = :tenantId")
    suspend fun clearTenantReference(tenantId: Long)

    @Query("UPDATE scheduled_installments SET legacyPaymentId = NULL WHERE legacyPaymentId = :legacyPaymentId")
    suspend fun clearLegacyPaymentReference(legacyPaymentId: Long)

    @Query("DELETE FROM scheduled_installments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scheduled_installments")
    suspend fun deleteAll()
}

@Dao
interface PaymentCollectionDao {
    @Query("SELECT * FROM payment_collection_transactions ORDER BY collectedAtMillis DESC, id DESC")
    fun getAllCollections(): Flow<List<PaymentCollectionTransactionEntity>>

    @Query("SELECT * FROM payment_collection_transactions ORDER BY collectedAtMillis DESC, id DESC")
    suspend fun getAllCollectionsOnce(): List<PaymentCollectionTransactionEntity>

    @Query("SELECT * FROM payment_collection_transactions WHERE installmentId = :installmentId AND allocationStatus = 'ALLOCATED' ORDER BY collectedAtMillis ASC, id ASC")
    suspend fun getAllocatedCollectionsForInstallmentOnce(installmentId: Long): List<PaymentCollectionTransactionEntity>

    @Query("SELECT COALESCE(SUM(amountHalalas), 0) FROM payment_collection_transactions WHERE installmentId = :installmentId AND allocationStatus = 'ALLOCATED'")
    suspend fun getAllocatedSumForInstallmentOnce(installmentId: Long): Long

    @Query("SELECT * FROM payment_collection_transactions WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: Long): PaymentCollectionTransactionEntity?

    @Query("SELECT * FROM payment_collection_transactions WHERE transactionKey = :transactionKey LIMIT 1")
    suspend fun getByTransactionKey(transactionKey: String): PaymentCollectionTransactionEntity?

    @Query("SELECT * FROM payment_collection_transactions WHERE legacyPaymentId = :legacyPaymentId")
    suspend fun getByLegacyPaymentIdOnce(legacyPaymentId: Long): List<PaymentCollectionTransactionEntity>

    @Query("DELETE FROM payment_collection_transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCollection(tx: PaymentCollectionTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollections(txs: List<PaymentCollectionTransactionEntity>)

    @Update
    suspend fun updateCollection(tx: PaymentCollectionTransactionEntity)

    @Query("SELECT COUNT(*) FROM payment_collection_transactions WHERE installmentId = :installmentId")
    suspend fun countAnyForInstallmentOnce(installmentId: Long): Int

    @Query("UPDATE payment_collection_transactions SET propertyId = NULL, unitId = NULL WHERE propertyId = :propertyId")
    suspend fun clearPropertyAndUnitForProperty(propertyId: Long)

    @Query("UPDATE payment_collection_transactions SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)

    @Query("UPDATE payment_collection_transactions SET tenantId = NULL WHERE tenantId = :tenantId")
    suspend fun clearTenantReference(tenantId: Long)

    @Query("DELETE FROM payment_collection_transactions")
    suspend fun deleteAll()
}

@Dao
interface ContractScheduleAuditDao {
    @Query("SELECT * FROM contract_schedule_audit_logs ORDER BY createdAtMillis DESC, id DESC")
    fun getAllAuditLogs(): Flow<List<ContractScheduleAuditLogEntity>>

    @Query("SELECT * FROM contract_schedule_audit_logs ORDER BY createdAtMillis DESC, id DESC")
    suspend fun getAllAuditLogsOnce(): List<ContractScheduleAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: ContractScheduleAuditLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLogs(logs: List<ContractScheduleAuditLogEntity>)

    @Query("UPDATE contract_schedule_audit_logs SET tenantId = NULL WHERE tenantId = :tenantId")
    suspend fun clearTenantReference(tenantId: Long)

    @Query("DELETE FROM contract_schedule_audit_logs")
    suspend fun deleteAll()
}

@Dao
interface LegalActionDao {
    @Query("SELECT * FROM legal_actions ORDER BY actionDateMillis DESC, id DESC")
    fun getAllLegalActions(): Flow<List<LegalActionEntity>>

    @Query("SELECT * FROM legal_actions ORDER BY actionDateMillis DESC, id DESC")
    suspend fun getAllLegalActionsOnce(): List<LegalActionEntity>

    @Query("SELECT * FROM legal_actions WHERE tenantId = :tenantId ORDER BY actionDateMillis DESC, id DESC")
    fun getLegalActionsForTenant(tenantId: Long): Flow<List<LegalActionEntity>>

    @Query("SELECT * FROM legal_actions WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: Long): LegalActionEntity?

    @Query("UPDATE legal_actions SET propertyId = NULL, unitId = NULL WHERE propertyId = :propertyId")
    suspend fun clearPropertyAndUnitForProperty(propertyId: Long)

    @Query("UPDATE legal_actions SET unitId = NULL WHERE unitId = :unitId")
    suspend fun clearUnitReference(unitId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLegalAction(action: LegalActionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLegalActions(actions: List<LegalActionEntity>)

    @Update
    suspend fun updateLegalAction(action: LegalActionEntity)

    @Delete
    suspend fun deleteLegalAction(action: LegalActionEntity)

    @Query("DELETE FROM legal_actions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM legal_actions")
    suspend fun deleteAll()
}

@Dao
interface LegalActionEventDao {
    @Query("SELECT * FROM legal_action_events ORDER BY eventDateMillis DESC, id DESC")
    fun getAllEvents(): Flow<List<LegalActionEventEntity>>

    @Query("SELECT * FROM legal_action_events ORDER BY eventDateMillis DESC, id DESC")
    suspend fun getAllEventsOnce(): List<LegalActionEventEntity>

    @Query("SELECT * FROM legal_action_events WHERE legalActionId = :legalActionId ORDER BY eventDateMillis ASC, id ASC")
    fun getEventsForAction(legalActionId: Long): Flow<List<LegalActionEventEntity>>

    @Query("SELECT * FROM legal_action_events WHERE legalActionId = :legalActionId ORDER BY eventDateMillis ASC, id ASC")
    suspend fun getEventsForActionOnce(legalActionId: Long): List<LegalActionEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: LegalActionEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<LegalActionEventEntity>)

    @Update
    suspend fun updateEvent(event: LegalActionEventEntity)

    @Delete
    suspend fun deleteEvent(event: LegalActionEventEntity)

    @Query("DELETE FROM legal_action_events WHERE legalActionId = :legalActionId")
    suspend fun deleteEventsForAction(legalActionId: Long)

    @Query("DELETE FROM legal_action_events")
    suspend fun deleteAll()
}

@Dao
interface ManagedFileDao {
    @Query("SELECT * FROM managed_files ORDER BY updatedAtMillis DESC, id DESC")
    fun getAllManagedFiles(): Flow<List<ManagedFileEntity>>

    @Query("SELECT * FROM managed_files ORDER BY updatedAtMillis DESC, id DESC")
    suspend fun getAllManagedFilesOnce(): List<ManagedFileEntity>

    @Query("SELECT * FROM managed_files WHERE filePath = :filePath LIMIT 1")
    suspend fun getByFilePath(filePath: String): ManagedFileEntity?

    @Query("SELECT * FROM managed_files WHERE originalSha256 = :sha256 OR currentSha256 = :sha256 LIMIT 1")
    suspend fun getBySha256(sha256: String): ManagedFileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertManagedFile(entity: ManagedFileEntity): Long

    @Query("DELETE FROM managed_files WHERE filePath = :filePath")
    suspend fun deleteByFilePath(filePath: String)

    @Query("DELETE FROM managed_files")
    suspend fun deleteAll()
}
