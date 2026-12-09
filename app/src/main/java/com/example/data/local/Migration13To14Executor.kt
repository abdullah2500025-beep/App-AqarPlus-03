package com.example.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.annotation.VisibleForTesting
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.LegacyScheduleReconciler
import com.example.domain.payments.RiyadhDate

/**
 * Non-destructive schema + data migration executor for v13 -> v14.
 *
 * Guarantees:
 * - Preserves all v1..v13 legacy tables and rows (`payments`, `custom_schedules`, `tenants`, etc.) verbatim.
 * - Pre-flight schema check prevents overwriting pre-existing v14 tables or migrating corrupt amounts.
 * - Installs SQLite triggers preventing multi-installment allocation of the same collection row or
 *   exceeding an installment's remaining balance (`expectedHalalas`).
 * - Executes inside Room's single atomic transaction with automatic SQLite rollback on any error.
 */
internal object Migration13To14Executor {

    @VisibleForTesting
    internal var midMigrationFailureHook: (() -> Unit)? = null

    @VisibleForTesting
    internal var overrideTodayForTest: RiyadhDate? = null

    fun installIntegrityTriggers(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TRIGGER IF EXISTS `trg_pct_before_insert_validate_allocation`")
        db.execSQL("DROP TRIGGER IF EXISTS `trg_pct_before_update_validate_allocation`")

        db.execSQL(
            """
            CREATE TRIGGER `trg_pct_before_insert_validate_allocation`
            BEFORE INSERT ON `payment_collection_transactions`
            FOR EACH ROW
            BEGIN
                SELECT RAISE(ABORT, 'Collection amountHalalas must be positive')
                WHERE NEW.`amountHalalas` <= 0;

                SELECT RAISE(ABORT, 'Cannot insert new collection already marked REVERSED')
                WHERE NEW.`allocationStatus` = 'REVERSED';

                SELECT RAISE(ABORT, 'ALLOCATED transaction requires non-null installmentId')
                WHERE NEW.`allocationStatus` = 'ALLOCATED' AND NEW.`installmentId` IS NULL;

                SELECT RAISE(ABORT, 'UNALLOCATED transaction must have null installmentId')
                WHERE NEW.`allocationStatus` != 'ALLOCATED' AND NEW.`installmentId` IS NOT NULL;

                SELECT RAISE(ABORT, 'Cannot allocate collection to non-existent or CANCELLED installment')
                WHERE NEW.`allocationStatus` = 'ALLOCATED'
                  AND (
                    NOT EXISTS (SELECT 1 FROM `scheduled_installments` WHERE `id` = NEW.`installmentId`)
                    OR EXISTS (SELECT 1 FROM `scheduled_installments` WHERE `id` = NEW.`installmentId` AND `status` = 'CANCELLED')
                  );

                SELECT RAISE(ABORT, 'Total allocated collections exceed installment remaining balance')
                WHERE NEW.`allocationStatus` = 'ALLOCATED'
                  AND NEW.`isApprovedOverpaymentAdjustment` = 0
                  AND (
                    COALESCE((
                      SELECT SUM(`amountHalalas`)
                      FROM `payment_collection_transactions`
                      WHERE `installmentId` = NEW.`installmentId`
                        AND `allocationStatus` = 'ALLOCATED'
                    ), 0) + NEW.`amountHalalas`
                  ) > COALESCE((
                    SELECT `expectedHalalas` FROM `scheduled_installments` WHERE `id` = NEW.`installmentId`
                  ), -1);
            END
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TRIGGER `trg_pct_before_update_validate_allocation`
            BEFORE UPDATE ON `payment_collection_transactions`
            FOR EACH ROW
            BEGIN
                SELECT RAISE(ABORT, 'Collection amountHalalas must be positive')
                WHERE NEW.`amountHalalas` <= 0;

                SELECT RAISE(ABORT, 'REVERSED collection cannot be reactivated')
                WHERE OLD.`allocationStatus` = 'REVERSED' AND NEW.`allocationStatus` != 'REVERSED';

                SELECT RAISE(ABORT, 'Collection cannot be reassigned to a different installment')
                WHERE OLD.`installmentId` IS NOT NULL
                  AND (NEW.`installmentId` IS NULL OR NEW.`installmentId` != OLD.`installmentId`);

                SELECT RAISE(ABORT, 'ALLOCATED transaction requires non-null installmentId')
                WHERE NEW.`allocationStatus` = 'ALLOCATED' AND NEW.`installmentId` IS NULL;

                SELECT RAISE(ABORT, 'UNALLOCATED transaction must have null installmentId')
                WHERE NEW.`allocationStatus` NOT IN ('ALLOCATED', 'REVERSED') AND NEW.`installmentId` IS NOT NULL;

                SELECT RAISE(ABORT, 'Cannot allocate collection to non-existent or CANCELLED installment')
                WHERE NEW.`allocationStatus` = 'ALLOCATED'
                  AND (
                    NOT EXISTS (SELECT 1 FROM `scheduled_installments` WHERE `id` = NEW.`installmentId`)
                    OR EXISTS (SELECT 1 FROM `scheduled_installments` WHERE `id` = NEW.`installmentId` AND `status` = 'CANCELLED')
                  );

                SELECT RAISE(ABORT, 'Total allocated collections exceed installment remaining balance')
                WHERE NEW.`allocationStatus` = 'ALLOCATED'
                  AND NEW.`isApprovedOverpaymentAdjustment` = 0
                  AND (
                    COALESCE((
                      SELECT SUM(`amountHalalas`)
                      FROM `payment_collection_transactions`
                      WHERE `installmentId` = NEW.`installmentId`
                        AND `allocationStatus` = 'ALLOCATED'
                        AND `id` != OLD.`id`
                    ), 0) + NEW.`amountHalalas`
                  ) > COALESCE((
                    SELECT `expectedHalalas` FROM `scheduled_installments` WHERE `id` = NEW.`installmentId`
                  ), -1);
            END
            """.trimIndent()
        )
    }

    fun execute(db: SupportSQLiteDatabase) {
        // 1. Pre-flight check: verify clean v13 baseline tables & absent target tables
        val existingTables = mutableSetOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
            while (c.moveToNext()) {
                existingTables.add(c.getString(0))
            }
        }
        val targetTables = listOf(
            "payment_schedules",
            "scheduled_installments",
            "payment_collection_transactions",
            "contract_schedule_audit_logs"
        )
        for (target in targetTables) {
            if (target in existingTables) {
                throw IllegalStateException("Pre-flight failed: target table '$target' already exists prior to MIGRATION_13_14.")
            }
        }
        for (required in listOf("properties", "units", "tenants", "payments", "custom_schedules")) {
            if (required !in existingTables) {
                throw IllegalStateException("Pre-flight failed: required legacy table '$required' is missing.")
            }
        }

        // 2. Read-only extract of legacy records
        val properties = readProperties(db)
        val units = readUnits(db)
        val tenants = readTenants(db)
        val payments = readPayments(db)
        val customSchedules = readCustomSchedules(db)
        val personUnitRoles = if ("person_unit_roles" in existingTables) readPersonUnitRoles(db) else emptyList()

        val today = overrideTodayForTest ?: RiyadhDate.today()
        val plan = LegacyScheduleReconciler.buildReconciliationPlan(
            properties = properties,
            units = units,
            tenants = tenants,
            payments = payments,
            customSchedules = customSchedules,
            personUnitRoles = personUnitRoles,
            today = today
        )
        if (!plan.canMigrateSafely) {
            val firstError = plan.issues.firstOrNull()?.messageEn ?: "Legacy reconciliation failed pre-flight validation."
            throw IllegalStateException("MIGRATION_13_14 aborted safely prior to schema mutation: $firstError")
        }

        // 3. Create v14 tables & exact Room indices (matching Entities.kt DDL 1:1)
        createV14Schema(db)
        installIntegrityTriggers(db)

        // 4. Populate v14 tables deterministically
        val scheduleIdByKey = linkedMapOf<String, Long>()
        for (sch in plan.schedules) {
            val cv = ContentValues().apply {
                put("scheduleKey", sch.scheduleKey)
                put("tenantId", sch.tenantId)
                if (sch.leaseGroupId != null) put("leaseGroupId", sch.leaseGroupId) else putNull("leaseGroupId")
                if (sch.propertyId != null) put("propertyId", sch.propertyId) else putNull("propertyId")
                if (sch.unitId != null) put("unitId", sch.unitId) else putNull("unitId")
                put("cycle", sch.cycle.name)
                put("leaseStartMillis", sch.leaseStartMillis)
                put("leaseEndMillis", sch.leaseEndMillis)
                put("baseAmountHalalas", sch.baseAmountHalalas)
                put("amountMode", sch.amountMode.name)
                put("anchorDayOfMonth", sch.anchorDayOfMonth)
                put("totalScheduledHalalas", sch.totalScheduledHalalas)
                put("isActive", if (sch.isActive) 1 else 0)
                put("version", sch.version)
                put("sourceOrigin", sch.sourceOrigin.name)
                put("createdAtMillis", sch.createdAtMillis)
                put("updatedAtMillis", sch.updatedAtMillis)
            }
            val rowId = db.insert("payment_schedules", SQLiteDatabase.CONFLICT_ABORT, cv)
            if (rowId <= 0L) throw IllegalStateException("Failed inserting payment_schedule ${sch.scheduleKey}")
            scheduleIdByKey[sch.scheduleKey] = rowId
        }

        val installmentIdByKey = linkedMapOf<String, Long>()
        val nowMillis = System.currentTimeMillis()
        for (inst in plan.installments) {
            val parentScheduleId = scheduleIdByKey[inst.scheduleKey]
            val cv = ContentValues().apply {
                put("installmentKey", inst.installmentKey)
                if (parentScheduleId != null) put("scheduleId", parentScheduleId) else putNull("scheduleId")
                put("scheduleKey", inst.scheduleKey)
                if (inst.tenantId != null) put("tenantId", inst.tenantId) else putNull("tenantId")
                if (inst.leaseGroupId != null) put("leaseGroupId", inst.leaseGroupId) else putNull("leaseGroupId")
                if (inst.propertyId != null) put("propertyId", inst.propertyId) else putNull("propertyId")
                if (inst.unitId != null) put("unitId", inst.unitId) else putNull("unitId")
                put("tenantNameSnapshot", inst.tenantNameSnapshot)
                put("propertyNameSnapshot", inst.propertyNameSnapshot)
                put("unitNumberSnapshot", inst.unitNumberSnapshot)
                put("periodIndex", inst.periodIndex)
                put("category", inst.category.name)
                put("title", inst.title)
                put("dueDateIso", inst.dueDate.toIsoDate())
                put("dueDateMillis", inst.dueDateMillis)
                put("periodStartMillis", inst.periodStartMillis)
                put("periodEndMillis", inst.periodEndMillis)
                put("expectedHalalas", inst.expectedHalalas)
                if (inst.contractReferenceExpectedHalalas != null) {
                    put("contractReferenceExpectedHalalas", inst.contractReferenceExpectedHalalas)
                } else {
                    putNull("contractReferenceExpectedHalalas")
                }
                put("collectedHalalas", inst.collectedHalalas)
                put("status", inst.status.name)
                put("approvalState", inst.approvalState.name)
                put("originType", inst.originType.name)
                put("isHistorical", if (inst.isHistorical) 1 else 0)
                put("isProratedFinal", if (inst.isProratedFinal) 1 else 0)
                put("reviewReason", inst.reviewReason)
                if (inst.cancelledAtMillis != null) put("cancelledAtMillis", inst.cancelledAtMillis) else putNull("cancelledAtMillis")
                put("cancellationReason", inst.cancellationReason)
                if (inst.approvedAtMillis != null) put("approvedAtMillis", inst.approvedAtMillis) else putNull("approvedAtMillis")
                put("approvedBy", inst.approvedBy)
                if (inst.legacyPaymentId != null) put("legacyPaymentId", inst.legacyPaymentId) else putNull("legacyPaymentId")
                put("notes", inst.notes)
                put("createdAtMillis", inst.createdAtMillis)
                put("updatedAtMillis", nowMillis)
            }
            val rowId = db.insert("scheduled_installments", SQLiteDatabase.CONFLICT_ABORT, cv)
            if (rowId <= 0L) throw IllegalStateException("Failed inserting scheduled_installment ${inst.installmentKey}")
            installmentIdByKey[inst.installmentKey] = rowId
        }

        // Intentional crash hook for automated rollback testing
        midMigrationFailureHook?.invoke()

        for (tx in plan.transactions) {
            val resolvedInstallmentId = if (tx.allocationStatus == CollectionAllocationStatus.ALLOCATED) {
                tx.installmentKey?.let { installmentIdByKey[it] }
                    ?: throw IllegalStateException("Allocated transaction ${tx.transactionKey} missing target installment ${tx.installmentKey}")
            } else {
                null
            }
            val cv = ContentValues().apply {
                put("transactionKey", tx.transactionKey)
                if (resolvedInstallmentId != null) put("installmentId", resolvedInstallmentId) else putNull("installmentId")
                if (tx.installmentKey != null && resolvedInstallmentId != null) {
                    put("installmentKey", tx.installmentKey)
                } else {
                    putNull("installmentKey")
                }
                if (tx.tenantId != null) put("tenantId", tx.tenantId) else putNull("tenantId")
                if (tx.propertyId != null) put("propertyId", tx.propertyId) else putNull("propertyId")
                if (tx.unitId != null) put("unitId", tx.unitId) else putNull("unitId")
                put("tenantNameSnapshot", tx.tenantNameSnapshot)
                put("propertyNameSnapshot", tx.propertyNameSnapshot)
                put("unitNumberSnapshot", tx.unitNumberSnapshot)
                put("receiptNumber", tx.receiptNumber)
                put("internalReferenceCode", tx.internalReferenceCode)
                put("amountHalalas", tx.amountHalalas)
                put("paymentMethod", tx.paymentMethod.name)
                put("collectedAtMillis", tx.collectedAtMillis)
                put("recordedAtMillis", tx.recordedAtMillis)
                put("referenceNumber", tx.referenceNumber)
                put("allocationStatus", tx.allocationStatus.name)
                if (resolvedInstallmentId != null) {
                    put("allocatedAtMillis", tx.allocatedAtMillis ?: tx.collectedAtMillis)
                } else {
                    putNull("allocatedAtMillis")
                }
                put("notes", tx.notes)
                put("isApprovedOverpaymentAdjustment", if (tx.isApprovedOverpaymentAdjustment) 1 else 0)
                if (tx.legacyPaymentId != null) put("legacyPaymentId", tx.legacyPaymentId) else putNull("legacyPaymentId")
            }
            val rowId = db.insert("payment_collection_transactions", SQLiteDatabase.CONFLICT_ABORT, cv)
            if (rowId <= 0L) throw IllegalStateException("Failed inserting payment_collection_transaction ${tx.transactionKey}")
        }

        // Insert migration summary audit entry
        val summary = plan.balanceSummary
        val auditCv = ContentValues().apply {
            put("auditKey", "AUDIT:MIGRATION_13_14:$nowMillis")
            putNull("tenantId")
            putNull("scheduleId")
            put("scheduleKey", "SYSTEM_MIGRATION_13_14")
            put("actionType", "MIGRATION_13_14")
            put("reason", "ترحيل آمن لجدولة الأقساط والتحصيلات من الإصدار 13 إلى 14")
            put(
                "previousValuesSummary",
                "payments=${payments.size},custom=${customSchedules.size},preExpectedH=${summary.prePaymentsExpectedHalalas},preCollectedH=${summary.prePaymentsCollectedHalalas}"
            )
            put(
                "newValuesSummary",
                "schedules=${plan.schedules.size},installments=${plan.installments.size},txs=${plan.transactions.size},backfill=${summary.backfilledInstallmentsCount},review=${summary.pendingReviewInstallmentsCount},unalloc=${summary.unallocatedTransactionsCount},actualCollectedH=${summary.totalActualCollectedHalalas}"
            )
            put("recalculatedInstallmentsCount", plan.installments.size)
            put("preservedPaidCount", plan.installments.count { it.status == com.example.domain.payments.InstallmentStatus.PAID })
            put("preservedPartialCount", summary.partialSingleRowCount)
            put("cancelledInstallmentsCount", 0)
            put("createdAtMillis", nowMillis)
        }
        db.insert("contract_schedule_audit_logs", SQLiteDatabase.CONFLICT_ABORT, auditCv)

        // 5. Post-insert SQL verification inside same atomic transaction
        db.query("PRAGMA foreign_key_check").use { c ->
            if (c.moveToFirst()) {
                val tbl = c.getString(0)
                val rowId = c.getLong(1)
                val parent = c.getString(2)
                throw IllegalStateException("Foreign key violation after MIGRATION_13_14 on $tbl(rowid=$rowId -> $parent)")
            }
        }
        val sqlCollectedSum = db.query("SELECT COALESCE(SUM(amountHalalas), 0) FROM `payment_collection_transactions`").use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
        if (sqlCollectedSum != summary.prePaymentsCollectedHalalas) {
            throw IllegalStateException(
                "Collected balance mismatch after MIGRATION_13_14: expected=${summary.prePaymentsCollectedHalalas}, actual=$sqlCollectedSum"
            )
        }
    }

    private fun createV14Schema(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `payment_schedules` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `scheduleKey` TEXT NOT NULL,
                `tenantId` INTEGER NOT NULL,
                `leaseGroupId` INTEGER,
                `propertyId` INTEGER,
                `unitId` INTEGER,
                `cycle` TEXT NOT NULL,
                `leaseStartMillis` INTEGER NOT NULL,
                `leaseEndMillis` INTEGER NOT NULL,
                `baseAmountHalalas` INTEGER NOT NULL,
                `amountMode` TEXT NOT NULL,
                `anchorDayOfMonth` INTEGER NOT NULL,
                `totalScheduledHalalas` INTEGER NOT NULL,
                `isActive` INTEGER NOT NULL,
                `version` INTEGER NOT NULL,
                `sourceOrigin` TEXT NOT NULL,
                `createdAtMillis` INTEGER NOT NULL,
                `updatedAtMillis` INTEGER NOT NULL,
                FOREIGN KEY(`tenantId`) REFERENCES `tenants`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payment_schedules_scheduleKey` ON `payment_schedules` (`scheduleKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_schedules_tenantId` ON `payment_schedules` (`tenantId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_schedules_propertyId` ON `payment_schedules` (`propertyId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_schedules_unitId` ON `payment_schedules` (`unitId`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `scheduled_installments` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `installmentKey` TEXT NOT NULL,
                `scheduleId` INTEGER,
                `scheduleKey` TEXT NOT NULL,
                `tenantId` INTEGER,
                `leaseGroupId` INTEGER,
                `propertyId` INTEGER,
                `unitId` INTEGER,
                `tenantNameSnapshot` TEXT NOT NULL,
                `propertyNameSnapshot` TEXT NOT NULL,
                `unitNumberSnapshot` TEXT NOT NULL,
                `periodIndex` INTEGER NOT NULL,
                `category` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `dueDateIso` TEXT NOT NULL,
                `dueDateMillis` INTEGER NOT NULL,
                `periodStartMillis` INTEGER NOT NULL,
                `periodEndMillis` INTEGER NOT NULL,
                `expectedHalalas` INTEGER NOT NULL,
                `contractReferenceExpectedHalalas` INTEGER,
                `collectedHalalas` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                `approvalState` TEXT NOT NULL,
                `originType` TEXT NOT NULL,
                `isHistorical` INTEGER NOT NULL,
                `isProratedFinal` INTEGER NOT NULL,
                `reviewReason` TEXT NOT NULL,
                `cancelledAtMillis` INTEGER,
                `cancellationReason` TEXT NOT NULL,
                `approvedAtMillis` INTEGER,
                `approvedBy` TEXT NOT NULL,
                `legacyPaymentId` INTEGER,
                `notes` TEXT NOT NULL,
                `createdAtMillis` INTEGER NOT NULL,
                `updatedAtMillis` INTEGER NOT NULL,
                FOREIGN KEY(`scheduleId`) REFERENCES `payment_schedules`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_scheduled_installments_installmentKey` ON `scheduled_installments` (`installmentKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_installments_scheduleId` ON `scheduled_installments` (`scheduleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_installments_tenantId` ON `scheduled_installments` (`tenantId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_installments_propertyId` ON `scheduled_installments` (`propertyId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_installments_unitId` ON `scheduled_installments` (`unitId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_installments_legacyPaymentId` ON `scheduled_installments` (`legacyPaymentId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_installments_approvalState_status` ON `scheduled_installments` (`approvalState`, `status`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `payment_collection_transactions` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `transactionKey` TEXT NOT NULL,
                `installmentId` INTEGER,
                `installmentKey` TEXT,
                `tenantId` INTEGER,
                `propertyId` INTEGER,
                `unitId` INTEGER,
                `tenantNameSnapshot` TEXT NOT NULL,
                `propertyNameSnapshot` TEXT NOT NULL,
                `unitNumberSnapshot` TEXT NOT NULL,
                `receiptNumber` TEXT NOT NULL,
                `internalReferenceCode` TEXT NOT NULL,
                `amountHalalas` INTEGER NOT NULL,
                `paymentMethod` TEXT NOT NULL,
                `collectedAtMillis` INTEGER NOT NULL,
                `recordedAtMillis` INTEGER NOT NULL,
                `referenceNumber` TEXT NOT NULL,
                `allocationStatus` TEXT NOT NULL,
                `allocatedAtMillis` INTEGER,
                `notes` TEXT NOT NULL,
                `isApprovedOverpaymentAdjustment` INTEGER NOT NULL,
                `legacyPaymentId` INTEGER,
                FOREIGN KEY(`installmentId`) REFERENCES `scheduled_installments`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payment_collection_transactions_transactionKey` ON `payment_collection_transactions` (`transactionKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_collection_transactions_installmentId` ON `payment_collection_transactions` (`installmentId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_collection_transactions_tenantId` ON `payment_collection_transactions` (`tenantId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_collection_transactions_propertyId` ON `payment_collection_transactions` (`propertyId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_collection_transactions_unitId` ON `payment_collection_transactions` (`unitId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_collection_transactions_receiptNumber` ON `payment_collection_transactions` (`receiptNumber`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_collection_transactions_legacyPaymentId` ON `payment_collection_transactions` (`legacyPaymentId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_collection_transactions_allocationStatus` ON `payment_collection_transactions` (`allocationStatus`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `contract_schedule_audit_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `auditKey` TEXT NOT NULL,
                `tenantId` INTEGER,
                `scheduleId` INTEGER,
                `scheduleKey` TEXT NOT NULL,
                `actionType` TEXT NOT NULL,
                `reason` TEXT NOT NULL,
                `previousValuesSummary` TEXT NOT NULL,
                `newValuesSummary` TEXT NOT NULL,
                `recalculatedInstallmentsCount` INTEGER NOT NULL,
                `preservedPaidCount` INTEGER NOT NULL,
                `preservedPartialCount` INTEGER NOT NULL,
                `cancelledInstallmentsCount` INTEGER NOT NULL,
                `createdAtMillis` INTEGER NOT NULL,
                FOREIGN KEY(`scheduleId`) REFERENCES `payment_schedules`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_contract_schedule_audit_logs_auditKey` ON `contract_schedule_audit_logs` (`auditKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_contract_schedule_audit_logs_tenantId` ON `contract_schedule_audit_logs` (`tenantId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_contract_schedule_audit_logs_scheduleId` ON `contract_schedule_audit_logs` (`scheduleId`)")
    }

    private fun readProperties(db: SupportSQLiteDatabase): List<PropertyEntity> {
        val list = mutableListOf<PropertyEntity>()
        db.query("SELECT * FROM `properties`").use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iName = c.getColumnIndexOrThrow("name")
            val iLoc = c.getColumnIndexOrThrow("location")
            val iType = c.getColumnIndex("propertyType")
            val iCreated = c.getColumnIndex("createdAt")
            val iSrc = c.getColumnIndex("sourceSystem")
            while (c.moveToNext()) {
                list.add(
                    PropertyEntity(
                        id = c.getLong(iId),
                        name = c.getString(iName) ?: "",
                        location = c.getString(iLoc) ?: "",
                        propertyType = if (iType >= 0) c.getString(iType) ?: PropertyType.APARTMENT_BUILDING.name else PropertyType.APARTMENT_BUILDING.name,
                        createdAt = if (iCreated >= 0) c.getLong(iCreated) else 0L,
                        sourceSystem = if (iSrc >= 0) c.getString(iSrc) ?: "" else ""
                    )
                )
            }
        }
        return list
    }

    private fun readUnits(db: SupportSQLiteDatabase): List<UnitEntity> {
        val list = mutableListOf<UnitEntity>()
        db.query("SELECT * FROM `units`").use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iProp = c.getColumnIndexOrThrow("propertyId")
            val iNum = c.getColumnIndexOrThrow("unitNumber")
            val iRent = c.getColumnIndexOrThrow("rentAmount")
            val iBasis = c.getColumnIndex("rentBasis")
            val iStatus = c.getColumnIndex("status")
            while (c.moveToNext()) {
                list.add(
                    UnitEntity(
                        id = c.getLong(iId),
                        propertyId = c.getLong(iProp),
                        unitNumber = c.getString(iNum) ?: "",
                        status = if (iStatus >= 0) c.getString(iStatus) ?: UnitStatus.VACANT.name else UnitStatus.VACANT.name,
                        rentAmount = c.getDouble(iRent),
                        rentBasis = if (iBasis >= 0) c.getString(iBasis) ?: RentBasis.ANNUAL.name else RentBasis.ANNUAL.name
                    )
                )
            }
        }
        return list
    }

    private fun readTenants(db: SupportSQLiteDatabase): List<TenantEntity> {
        val list = mutableListOf<TenantEntity>()
        db.query("SELECT * FROM `tenants`").use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iName = c.getColumnIndexOrThrow("fullName")
            val iPhone = c.getColumnIndexOrThrow("primaryPhone")
            val iUnit = c.getColumnIndex("unitId")
            val iProp = c.getColumnIndex("propertyId")
            val iStart = c.getColumnIndexOrThrow("leaseStartMillis")
            val iEnd = c.getColumnIndexOrThrow("leaseEndMillis")
            val iRent = c.getColumnIndexOrThrow("rentAmount")
            val iCycle = c.getColumnIndexOrThrow("paymentCycle")
            val iActive = c.getColumnIndexOrThrow("isActive")
            val iNotes = c.getColumnIndex("notes")
            val iEvReason = c.getColumnIndex("evictionReason")
            val iEvAt = c.getColumnIndex("evictedAtMillis")
            val iCreated = c.getColumnIndex("createdAt")
            val iSrc = c.getColumnIndex("sourceSystem")
            while (c.moveToNext()) {
                list.add(
                    TenantEntity(
                        id = c.getLong(iId),
                        fullName = c.getString(iName) ?: "",
                        primaryPhone = c.getString(iPhone) ?: "",
                        unitId = if (iUnit >= 0 && !c.isNull(iUnit)) c.getLong(iUnit) else null,
                        propertyId = if (iProp >= 0 && !c.isNull(iProp)) c.getLong(iProp) else null,
                        leaseStartMillis = c.getLong(iStart),
                        leaseEndMillis = c.getLong(iEnd),
                        rentAmount = c.getDouble(iRent),
                        paymentCycle = c.getString(iCycle) ?: PaymentCycle.MONTHLY.name,
                        isActive = c.getInt(iActive) != 0,
                        notes = if (iNotes >= 0) c.getString(iNotes) ?: "" else "",
                        evictionReason = if (iEvReason >= 0) c.getString(iEvReason) ?: "" else "",
                        evictedAtMillis = if (iEvAt >= 0 && !c.isNull(iEvAt)) c.getLong(iEvAt) else null,
                        createdAt = if (iCreated >= 0) c.getLong(iCreated) else 0L,
                        sourceSystem = if (iSrc >= 0) c.getString(iSrc) ?: "" else ""
                    )
                )
            }
        }
        return list
    }

    private fun readPayments(db: SupportSQLiteDatabase): List<PaymentEntity> {
        val list = mutableListOf<PaymentEntity>()
        db.query("SELECT * FROM `payments`").use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iRec = c.getColumnIndexOrThrow("receiptNumber")
            val iTenant = c.getColumnIndex("tenantId")
            val iTName = c.getColumnIndex("tenantNameSnapshot")
            val iProp = c.getColumnIndex("propertyId")
            val iPName = c.getColumnIndex("propertyNameSnapshot")
            val iUnit = c.getColumnIndex("unitId")
            val iUNum = c.getColumnIndex("unitNumberSnapshot")
            val iCat = c.getColumnIndex("category")
            val iAmt = c.getColumnIndexOrThrow("amount")
            val iDue = c.getColumnIndexOrThrow("dueDateMillis")
            val iPaid = c.getColumnIndex("paidDateMillis")
            val iStatus = c.getColumnIndexOrThrow("status")
            val iMethod = c.getColumnIndex("paymentMethod")
            val iNotes = c.getColumnIndex("notes")
            val iCreated = c.getColumnIndex("createdAt")
            val iSrc = c.getColumnIndex("sourceSystem")
            while (c.moveToNext()) {
                list.add(
                    PaymentEntity(
                        id = c.getLong(iId),
                        receiptNumber = c.getString(iRec) ?: "",
                        tenantId = if (iTenant >= 0 && !c.isNull(iTenant)) c.getLong(iTenant) else null,
                        tenantNameSnapshot = if (iTName >= 0) c.getString(iTName) ?: "" else "",
                        propertyId = if (iProp >= 0 && !c.isNull(iProp)) c.getLong(iProp) else null,
                        propertyNameSnapshot = if (iPName >= 0) c.getString(iPName) ?: "" else "",
                        unitId = if (iUnit >= 0 && !c.isNull(iUnit)) c.getLong(iUnit) else null,
                        unitNumberSnapshot = if (iUNum >= 0) c.getString(iUNum) ?: "" else "",
                        category = if (iCat >= 0) c.getString(iCat) ?: PaymentCategory.RENT.name else PaymentCategory.RENT.name,
                        amount = c.getDouble(iAmt),
                        dueDateMillis = c.getLong(iDue),
                        paidDateMillis = if (iPaid >= 0 && !c.isNull(iPaid)) c.getLong(iPaid) else null,
                        status = c.getString(iStatus) ?: PaymentStatus.PAID.name,
                        paymentMethod = if (iMethod >= 0) c.getString(iMethod) ?: PaymentMethod.BANK_TRANSFER.name else PaymentMethod.BANK_TRANSFER.name,
                        notes = if (iNotes >= 0) c.getString(iNotes) ?: "" else "",
                        createdAt = if (iCreated >= 0) c.getLong(iCreated) else 0L,
                        sourceSystem = if (iSrc >= 0) c.getString(iSrc) ?: "" else ""
                    )
                )
            }
        }
        return list
    }

    private fun readCustomSchedules(db: SupportSQLiteDatabase): List<CustomScheduleItemEntity> {
        val list = mutableListOf<CustomScheduleItemEntity>()
        db.query("SELECT * FROM `custom_schedules`").use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iTenant = c.getColumnIndexOrThrow("tenantId")
            val iDue = c.getColumnIndexOrThrow("dueDateMillis")
            val iAmt = c.getColumnIndexOrThrow("amount")
            val iLabel = c.getColumnIndex("label")
            while (c.moveToNext()) {
                list.add(
                    CustomScheduleItemEntity(
                        id = c.getLong(iId),
                        tenantId = c.getLong(iTenant),
                        dueDateMillis = c.getLong(iDue),
                        amount = c.getDouble(iAmt),
                        label = if (iLabel >= 0) c.getString(iLabel) ?: "دفعة مجدولة" else "دفعة مجدولة"
                    )
                )
            }
        }
        return list
    }

    private fun readPersonUnitRoles(db: SupportSQLiteDatabase): List<PersonUnitRoleEntity> {
        val list = mutableListOf<PersonUnitRoleEntity>()
        db.query("SELECT * FROM `person_unit_roles`").use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iTenant = c.getColumnIndexOrThrow("tenantId")
            val iUnit = c.getColumnIndex("unitId")
            val iLg = c.getColumnIndex("leaseGroupId")
            val iRole = c.getColumnIndexOrThrow("role")
            while (c.moveToNext()) {
                list.add(
                    PersonUnitRoleEntity(
                        id = c.getLong(iId),
                        tenantId = c.getLong(iTenant),
                        unitId = if (iUnit >= 0 && !c.isNull(iUnit)) c.getLong(iUnit) else null,
                        leaseGroupId = if (iLg >= 0 && !c.isNull(iLg)) c.getLong(iLg) else null,
                        role = c.getString(iRole) ?: UnitPersonRole.TENANT.name
                    )
                )
            }
        }
        return list
    }
}
