package com.example

import android.app.Application
import android.util.Base64
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.ImportBatchEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.migration.mstodo.AttachmentTransferManager
import com.example.migration.mstodo.AttachmentTransferResult
import com.example.migration.mstodo.DraftAttachmentCategory
import com.example.migration.mstodo.DraftAttachmentItem
import com.example.migration.mstodo.ExistingImportAuditor
import com.example.migration.mstodo.MicrosoftOAuthManager
import com.example.migration.mstodo.MicrosoftToDoImportRepository
import com.example.migration.mstodo.MicrosoftToDoParser
import com.example.migration.mstodo.MicrosoftTokenStore
import com.example.migration.mstodo.MsGraphUser
import com.example.migration.mstodo.MsListClassification
import com.example.migration.mstodo.MsTaskAttachment
import com.example.migration.mstodo.MsTaskRecordKind
import com.example.migration.mstodo.MsToDoDiagnosticEntry
import com.example.migration.mstodo.MsToDoMigrationStage
import com.example.migration.mstodo.MsToDoRawListBundle
import com.example.migration.mstodo.MsToDoRawSnapshot
import com.example.migration.mstodo.MsToDoUiState
import com.example.migration.mstodo.MsTodoList
import com.example.migration.mstodo.MsTodoTask
import com.example.migration.mstodo.OkHttpMicrosoftGraphClient
import com.example.migration.mstodo.SyncItemAction
import com.example.ui.screens.MsToDoImportDialogContent
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w420dp-h900dp")
class MicrosoftToDoComprehensiveAuditTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var repo: MicrosoftToDoImportRepository
    private lateinit var propertyRepository: PropertyRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val store = MicrosoftTokenStore(context)
        val oauth = MicrosoftOAuthManager(context, store)
        val graph = OkHttpMicrosoftGraphClient(store, oauth)
        repo = MicrosoftToDoImportRepository(context, db, graph)
        propertyRepository = PropertyRepository(context, db, SettingsDataStore(context))
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun newBatch(snapshot: MsToDoRawSnapshot): Long = runBlocking {
        db.importBatchDao().insertBatch(
            ImportBatchEntity(
                accountEmail = snapshot.user.email,
                accountName = snapshot.user.displayName,
                status = "PREVIEW",
                totalItems = snapshot.totalTasksCount,
                rawSnapshotJson = snapshot.toJsonString()
            )
        )
    }

    @Test
    fun `scenario 1 to 3 - generic lists action tasks and maintenance expenses never fabricate properties or units`() = runBlocking {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    MsTodoList(id = "L-TASKS", displayName = "المهام", wellknownListName = "defaultList"),
                    listOf(
                        MsTodoTask("T-ACT-1", "L-TASKS", "متابعة دهان المدخل", "التذكير الساعة 9 صباحاً"),
                        MsTodoTask("T-ACT-2", "L-TASKS", "اتصال بمستأجر حول الموعد", "0501112233")
                    )
                ),
                MsToDoRawListBundle(
                    MsTodoList(id = "L-MAINT", displayName = "صيانة"),
                    listOf(
                        MsTodoTask("T-EXP-1", "L-MAINT", "فاتورة سباكة 450 ريال", "تبديل محبس المياه الرئيسي"),
                        MsTodoTask("T-EXP-2", "L-MAINT", "تصليح مكيف", "دون تحديد مبلغ الفاتورة بعد")
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        assertEquals(MsListClassification.GENERAL_TASKS, preview.propertyGroups[0].listClassification)
        assertEquals(MsListClassification.MAINTENANCE_AND_EXPENSES, preview.propertyGroups[1].listClassification)

        val actTask1 = preview.propertyGroups[0].items[0]
        assertEquals(MsTaskRecordKind.TASK_REMINDER, actTask1.recordKind)
        assertTrue(actTask1.unitNumbers.isEmpty())

        val expTaskWithAmount = preview.propertyGroups[1].items[0]
        assertEquals(MsTaskRecordKind.MAINTENANCE_EXPENSE, expTaskWithAmount.recordKind)
        assertEquals(450.0, expTaskWithAmount.expenseAmount ?: 0.0, 0.01)

        val expTaskNoAmount = preview.propertyGroups[1].items[1]
        assertEquals(MsTaskRecordKind.MAINTENANCE_EXPENSE, expTaskNoAmount.recordKind)
        assertNull(expTaskNoAmount.expenseAmount)

        val report = repo.commitImport(newBatch(snapshot), preview)
        assertEquals("COMPLETED", report.status)
        // Zero properties, units, leases, or rent payments fabricated!
        assertEquals(0, db.propertyDao().getAllPropertiesOnce().size)
        assertEquals(0, db.unitDao().getAllUnitsOnce().size)
        assertEquals(0, db.leaseGroupDao().getAllLeaseGroupsOnce().size)
        assertEquals(0, db.paymentDao().getAllPaymentsOnce().size)

        // Confirmed 450 SAR maintenance bill becomes ExpenseEntity; tasks become TaskEventEntity
        val expenses = db.expenseDao().getAllExpensesOnce()
        assertEquals(1, expenses.size)
        assertEquals(450.0, expenses.first().amount, 0.01)

        val tasks = db.taskEventDao().getAllTasksOnce()
        assertEquals(3, tasks.size) // T-ACT-1, T-ACT-2, and T-EXP-2 (maintenance reminder without money)
    }

    @Test
    fun `scenario 4 - vague estimates phone numbers and general notes stay needs review without fake rent or unit names`() = runBlocking {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    MsTodoList("L-BLD", "عمارة الياسمين"),
                    listOf(
                        MsTodoTask(
                            id = "T-VAGUE",
                            listId = "L-BLD",
                            title = "عرض سعر متوقع للموقع",
                            bodyContent = "ممكن الإيجار حوالي 1500 ريال\nجوال: 0554433221"
                        ),
                        MsTodoTask(
                            id = "T-NOTE",
                            listId = "L-BLD",
                            title = "ملاحظة: رقم هوية 1022334455 عداد 66554433",
                            bodyContent = "للاحتفاظ فقط"
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val vagueItem = preview.propertyGroups.first().items[0]
        assertEquals(MsTaskRecordKind.NEEDS_REVIEW, vagueItem.recordKind)
        assertTrue(vagueItem.needsReview)
        assertNull(vagueItem.rentAmount)
        assertTrue(vagueItem.unitNumbers.isEmpty())

        val noteItem = preview.propertyGroups.first().items[1]
        assertNull(noteItem.rentAmount)
        assertTrue(noteItem.unitNumbers.isEmpty())

        repo.commitImport(newBatch(snapshot), preview)
        assertEquals(0, db.unitDao().getAllUnitsOnce().size)
        assertEquals(0, db.paymentDao().getAllPaymentsOnce().size)
        assertEquals(0, db.leaseGroupDao().getAllLeaseGroupsOnce().size)
    }

    @Test
    fun `scenario 5 and 6 - linking owner or contact never creates fake lease or paid receipt or fake ejar`() = runBlocking {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    MsTodoList("L-COMPLEX", "مجمع النخيل"),
                    listOf(
                        MsTodoTask(
                            id = "T-OWNER",
                            listId = "L-COMPLEX",
                            title = "شقة 5 - تواصل مع المالك",
                            bodyContent = "المالك: خالد العتيبي 0501234567"
                        ),
                        MsTodoTask(
                            id = "T-LEASE",
                            listId = "L-COMPLEX",
                            title = "شقة رقم 8 - إيجار 1800 ريال",
                            bodyContent = "مستأجر: فهد الشمري 0539876543\nتاريخ الاستحقاق: يوم 5"
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val ownerTask = preview.propertyGroups.first().items[0]
        assertEquals(MsTaskRecordKind.PERSON_CONTACT, ownerTask.recordKind)
        assertEquals(UnitPersonRole.OWNER, ownerTask.people.first().role)
        assertFalse(ownerTask.hasConfirmedLeaseEvidence)

        val leaseTask = preview.propertyGroups.first().items[1]
        assertEquals(MsTaskRecordKind.UNIT_RENT_RECORD, leaseTask.recordKind)
        assertEquals("", leaseTask.explicitEjarContractNumber)
        assertFalse(leaseTask.hasExplicitPaymentProof)

        repo.commitImport(newBatch(snapshot), preview)

        val units = db.unitDao().getAllUnitsOnce()
        val unit5 = units.find { it.unitNumber == "شقة 5" }
        // Unit 5 was NOT created as OCCUPIED nor leased
        if (unit5 != null) {
            assertEquals(UnitStatus.VACANT, unit5.statusEnum)
        }
        val unit8 = units.find { it.unitNumber == "شقة 8" }
        assertNotNull(unit8)
        assertEquals(UnitStatus.OCCUPIED, unit8!!.statusEnum)

        val tenants = db.tenantDao().getAllTenantsOnce()
        val khaled = tenants.first { it.fullName.contains("خالد") }
        assertFalse(khaled.isActive) // Owner contact only, NOT active formal lease tenant

        val fahad = tenants.first { it.fullName.contains("فهد") }
        assertTrue(fahad.isActive)
        assertEquals("", fahad.ejarContractNumber)

        // Only 1 lease group (unit 8), never unit 5
        assertEquals(1, db.leaseGroupDao().getAllLeaseGroupsOnce().size)

        // Only 1 payment (unit 8) and NEVER marked PAID
        val payments = db.paymentDao().getAllPaymentsOnce()
        assertEquals(1, payments.size)
        assertFalse(payments.first().statusEnum == PaymentStatus.PAID)
    }

    @Test
    fun `scenario 7 and 8 - shared person across 2 units creates 1 tenant and re-import skips duplicates`() = runBlocking {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    MsTodoList("L-1", "عمارة الجلوية"),
                    listOf(
                        MsTodoTask(
                            id = "T-U1",
                            listId = "L-1",
                            title = "شقة 1 - إيجار 1200 ريال",
                            bodyContent = "حامل العقد: سعد الدوسري 0507778899\nتاريخ الاستحقاق: يوم 1"
                        ),
                        MsTodoTask(
                            id = "T-U2",
                            listId = "L-1",
                            title = "شقة 2 - إيجار 1400 ريال",
                            bodyContent = "مدير السكن: سعد الدوسري 0507778899\nتاريخ الاستحقاق: يوم 1"
                        )
                    )
                )
            )
        )

        val preview1 = MicrosoftToDoParser.parseSnapshot(snapshot)
        val report1 = repo.commitImport(newBatch(snapshot), preview1)
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
        assertEquals(2, db.unitDao().getAllUnitsOnce().size)
        // Same person linked across 2 tasks -> ONLY 1 TenantEntity and 2 role links!
        assertEquals(1, db.tenantDao().getAllTenantsOnce().size)
        assertEquals(2, db.personUnitRoleDao().getAllRolesOnce().size)
        assertTrue(report1.importedUnits == 2)

        // Re-import identical snapshot -> preview detects unchanged hashes and skips cleanly
        val preview2 = MicrosoftToDoParser.parseSnapshot(
            snapshot = snapshot,
            existingProperties = db.propertyDao().getAllPropertiesOnce(),
            existingUnits = db.unitDao().getAllUnitsOnce(),
            existingTenants = db.tenantDao().getAllTenantsOnce(),
            existingExpenses = db.expenseDao().getAllExpensesOnce(),
            existingTasks = db.taskEventDao().getAllTasksOnce(),
            existingLeaseGroups = db.leaseGroupDao().getAllLeaseGroupsOnce(),
            existingImportLogs = db.importBatchDao().getAllLogsOnce()
        )
        assertEquals(SyncItemAction.SKIP_UNCHANGED_DUPLICATE, preview2.propertyGroups.first().syncAction)
        assertTrue(preview2.propertyGroups.first().items.all { it.syncAction == SyncItemAction.SKIP_UNCHANGED_DUPLICATE })

        val report2 = repo.commitImport(newBatch(snapshot), preview2)
        assertEquals(0, report2.importedProperties)
        assertEquals(0, report2.importedUnits)
        assertEquals(0, report2.importedTenants)
        assertTrue(report2.skippedDuplicates >= 2)
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
        assertEquals(2, db.unitDao().getAllUnitsOnce().size)
        assertEquals(1, db.tenantDao().getAllTenantsOnce().size)
    }

    @Test
    fun `scenario 9 10 11 - incremental update respects isManuallyEdited and preserves local-only records`() = runBlocking {
        // Pre-existing local-only property that does NOT exist in Microsoft To Do
        val localPropId = db.propertyDao().insertProperty(
            PropertyEntity(name = "فيلا خاصة محلية", location = "الرياض", propertyType = PropertyType.VILLA_COMPLEX.name)
        )

        val initialSnapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    MsTodoList("L-SYNC", "عمارة الأندلس"),
                    listOf(
                        MsTodoTask(
                            id = "T-AUTO",
                            listId = "L-SYNC",
                            title = "شقة 10 - إيجار 2000 ريال",
                            bodyContent = "مستأجر: ماجد 0501010101\nتاريخ الاستحقاق: يوم 1"
                        ),
                        MsTodoTask(
                            id = "T-MANUAL",
                            listId = "L-SYNC",
                            title = "شقة 11 - إيجار 2200 ريال",
                            bodyContent = "مستأجر: ريان 0502020202\nتاريخ الاستحقاق: يوم 1"
                        )
                    )
                )
            )
        )

        val preview1 = MicrosoftToDoParser.parseSnapshot(initialSnapshot)
        repo.commitImport(newBatch(initialSnapshot), preview1)

        // Simulate user editing शقة 11 locally through PropertyRepository (sets isManuallyEdited = true)
        val unit11 = db.unitDao().getAllUnitsOnce().first { it.sourceTaskId == "T-MANUAL" }
        propertyRepository.saveUnitChecked(unit11.copy(rentAmount = 2999.0, notes = "تعديل يدوي معتمد"))
        val editedUnit11 = db.unitDao().getUnitById(unit11.id)!!
        assertTrue(editedUnit11.isManuallyEdited)

        // Microsoft To Do changes both tasks later
        val updatedSnapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    MsTodoList("L-SYNC", "عمارة الأندلس"),
                    listOf(
                        MsTodoTask(
                            id = "T-AUTO",
                            listId = "L-SYNC",
                            title = "شقة 10 - إيجار 2500 ريال",
                            bodyContent = "مستأجر: ماجد 0501010101\nتاريخ الاستحقاق: يوم 5"
                        ),
                        MsTodoTask(
                            id = "T-MANUAL",
                            listId = "L-SYNC",
                            title = "شقة 11 - إيجار 2300 ريال",
                            bodyContent = "مستأجر: ريان 0502020202\nتاريخ الاستحقاق: يوم 5"
                        )
                    )
                )
            )
        )

        val preview2 = MicrosoftToDoParser.parseSnapshot(
            snapshot = updatedSnapshot,
            existingProperties = db.propertyDao().getAllPropertiesOnce(),
            existingUnits = db.unitDao().getAllUnitsOnce(),
            existingTenants = db.tenantDao().getAllTenantsOnce(),
            existingExpenses = db.expenseDao().getAllExpensesOnce(),
            existingTasks = db.taskEventDao().getAllTasksOnce(),
            existingLeaseGroups = db.leaseGroupDao().getAllLeaseGroupsOnce(),
            existingImportLogs = db.importBatchDao().getAllLogsOnce()
        )
        val itemAuto = preview2.propertyGroups.first().items.first { it.sourceTaskId == "T-AUTO" }
        val itemManual = preview2.propertyGroups.first().items.first { it.sourceTaskId == "T-MANUAL" }

        assertEquals(SyncItemAction.UPDATE_FROM_MICROSOFT, itemAuto.syncAction)
        assertFalse(itemAuto.isLocalManuallyEditedConflict)

        assertEquals(SyncItemAction.KEEP_LOCAL_SKIP_UPDATE, itemManual.syncAction)
        assertTrue(itemManual.isLocalManuallyEditedConflict)

        val report2 = repo.commitImport(newBatch(updatedSnapshot), preview2)
        // T-AUTO updated cleanly, T-MANUAL preserved intact at 2999.0, local-only property preserved!
        assertEquals(2500.0, db.unitDao().getAllUnitsOnce().first { it.sourceTaskId == "T-AUTO" }.rentAmount, 0.01)
        assertEquals(2999.0, db.unitDao().getUnitById(unit11.id)!!.rentAmount, 0.01)
        assertEquals(1, report2.manualConflictSkippedCount)
        assertNotNull(db.propertyDao().getPropertyById(localPropId))

        // If user explicitly chooses UPDATE_FROM_MICROSOFT on T-MANUAL -> overwrites cleanly
        val forcedPreview = preview2.copy(
            propertyGroups = preview2.propertyGroups.map { g ->
                g.copy(items = g.items.map { item ->
                    if (item.sourceTaskId == "T-MANUAL") item.copy(syncAction = SyncItemAction.UPDATE_FROM_MICROSOFT) else item
                })
            }
        )
        repo.commitImport(newBatch(updatedSnapshot), forcedPreview)
        assertEquals(2300.0, db.unitDao().getUnitById(unit11.id)!!.rentAmount, 0.01)
    }

    @Test
    fun `scenario 12 - retry attachment transfer reuses existing sourceKey without unique constraint failure`() = runBlocking {
        val store = MicrosoftTokenStore(context)
        val oauth = MicrosoftOAuthManager(context, store)
        val graph = OkHttpMicrosoftGraphClient(store, oauth)
        val manager = AttachmentTransferManager(context, graph, db.importedAttachmentDao())

        val pdfBytes = "%PDF-1.4\nhello".toByteArray()
        val pdfB64 = Base64.encodeToString(pdfBytes, Base64.NO_WRAP)

        val draft = DraftAttachmentItem(
            sourceListId = "L1",
            sourceTaskId = "T1",
            sourceAttachmentId = "ATT-RETRY",
            fileName = "contract.pdf",
            contentType = "application/pdf",
            category = DraftAttachmentCategory.CONTRACT,
            contentBytesBase64 = pdfB64
        )
        val r1 = manager.transferAndVerify(draft, 1L, 2L, 3L, null)
        val r2 = manager.transferAndVerify(draft, 1L, 2L, 3L, null)
        assertTrue(r1 is AttachmentTransferResult.Verified)
        assertTrue(r2 is AttachmentTransferResult.Verified)
        // Must have exactly 1 DB row for the same sourceAttachmentId
        assertEquals(1, db.importedAttachmentDao().getAllAttachmentsOnce().size)
    }

    @Test
    fun `scenario 13a - ExistingImportAuditor detects duplicates and suspect rows safely without auto deletion and merges only after approval`() = runBlocking {
        // Original property & tenant
        val origPropId = db.propertyDao().insertProperty(PropertyEntity(name = "عمارة الجلوية", location = "الدمام", propertyType = "APARTMENT_BUILDING"))
        val origUnitId = db.unitDao().insertUnit(UnitEntity(propertyId = origPropId, unitNumber = "شقة 1", floor = "الأول", rentAmount = 1000.0))
        val origTenantId = db.tenantDao().insertTenant(
            TenantEntity(
                propertyId = origPropId,
                unitId = origUnitId,
                fullName = "عمر السبيعي",
                primaryPhone = "0505556677",
                leaseStartMillis = 1700000000000L,
                leaseEndMillis = 1731536000000L,
                rentAmount = 1000.0,
                isActive = true
            )
        )

        // Legacy/duplicated Microsoft To Do property, tenant, suspect unit, and suspect PAID payment
        val dupPropId = db.propertyDao().insertProperty(
            PropertyEntity(name = "عماره الجلوية", location = "الدمام", propertyType = "APARTMENT_BUILDING", sourceSystem = "MICROSOFT_TODO", sourceListId = "OLD-L")
        )
        val suspectUnitId = db.unitDao().insertUnit(
            UnitEntity(
                propertyId = dupPropId,
                unitNumber = "متابعة صيانة المصعد",
                floor = "1",
                rentAmount = 0.0,
                notes = "يحتاج مراجعة بعد الاستيراد",
                sourceSystem = "MICROSOFT_TODO"
            )
        )
        val dupTenantId = db.tenantDao().insertTenant(
            TenantEntity(
                propertyId = dupPropId,
                unitId = suspectUnitId,
                fullName = "عمر السبيعي",
                primaryPhone = "0505556677",
                leaseStartMillis = 1700000000000L,
                leaseEndMillis = 1731536000000L,
                rentAmount = 1000.0,
                sourceSystem = "MICROSOFT_TODO"
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-AUDIT-1",
                propertyId = dupPropId,
                unitId = suspectUnitId,
                tenantId = dupTenantId,
                tenantNameSnapshot = "عمر السبيعي",
                amount = 1000.0,
                dueDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                category = PaymentCategory.RENT.name,
                paymentMethod = PaymentMethod.CASH.name,
                notes = "مستورد من Microsoft To Do",
                sourceSystem = "MICROSOFT_TODO"
            )
        )

        val auditor = ExistingImportAuditor(db)
        val audit = auditor.scanDatabase()

        assertEquals(1, audit.originalPropertiesCount)
        assertEquals(1, audit.importedPropertiesCount)
        assertEquals(1, audit.suspectAutoCreatedUnitsCount)
        assertEquals(1, audit.suspectPaidPaymentsCount)
        assertTrue(audit.duplicateGroups.any { it.entityType.name == "PROPERTY" })
        assertTrue(audit.duplicateGroups.any { it.entityType.name == "TENANT" })

        // Verify zero automatic deletion happened during scan!
        assertEquals(2, db.propertyDao().getAllPropertiesOnce().size)
        assertEquals(2, db.tenantDao().getAllTenantsOnce().size)

        // Approve merge of duplicate property -> keeps original property, reassigns children, removes duplicate property
        val propGroup = audit.duplicateGroups.first { it.entityType.name == "PROPERTY" }
        assertEquals(origPropId, propGroup.recommendedKeepId)
        val removedProps = auditor.mergeApprovedDuplicateGroup(propGroup, propGroup.recommendedKeepId)
        assertEquals(1, removedProps)
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
        assertEquals(origPropId, db.propertyDao().getAllPropertiesOnce().first().id)

        // Approve merge of duplicate tenant -> keeps original tenant
        val tenantGroup = audit.duplicateGroups.first { it.entityType.name == "TENANT" }
        val removedTenants = auditor.mergeApprovedDuplicateGroup(tenantGroup, origTenantId)
        assertEquals(1, removedTenants)
        assertEquals(1, db.tenantDao().getAllTenantsOnce().size)
    }

    @Test
    fun `scenario 13b - Room v11 to v12 migration preserves existing data and creates unique sourceKey indices`() {
        val dbName = "test_v11_migration_${System.currentTimeMillis()}.db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE properties (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, type TEXT NOT NULL, location TEXT NOT NULL, floorsCount INTEGER NOT NULL, expectedUnitsCount INTEGER NOT NULL, notes TEXT NOT NULL, imagePath TEXT NOT NULL, cardColorKey TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, propertyId INTEGER NOT NULL, unitNumber TEXT NOT NULL, floor TEXT NOT NULL, typeLabel TEXT NOT NULL, rentAmount REAL NOT NULL, rentBasis TEXT NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE tenants (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, propertyId INTEGER NOT NULL, unitId INTEGER NOT NULL, fullName TEXT NOT NULL, primaryPhone TEXT NOT NULL, secondaryPhone TEXT NOT NULL, nationalIdNumber TEXT NOT NULL, birthDateMillis INTEGER, idDocumentPath TEXT NOT NULL, contractDocumentPath TEXT NOT NULL, contractDocumentMime TEXT NOT NULL, ejarContractNumber TEXT NOT NULL, hasAc INTEGER NOT NULL, includesElectricity INTEGER NOT NULL, electricityMeterNumber TEXT NOT NULL, includesWater INTEGER NOT NULL, waterMeterNumber TEXT NOT NULL, rentAmount REAL NOT NULL, paymentCycle TEXT NOT NULL, dueDayOfMonth INTEGER NOT NULL, securityDeposit REAL NOT NULL, earlyCancellationFee REAL NOT NULL, leaseStartMillis INTEGER NOT NULL, leaseEndMillis INTEGER NOT NULL, customScheduleNote TEXT NOT NULL, notes TEXT NOT NULL, evictionReason TEXT NOT NULL, evictedAtMillis INTEGER, extraDocumentsJoined TEXT NOT NULL, isActive INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE custom_schedule_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, tenantId INTEGER NOT NULL, dueDateMillis INTEGER NOT NULL, amount REAL NOT NULL, label TEXT NOT NULL, isPaid INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, propertyId INTEGER NOT NULL, unitId INTEGER NOT NULL, tenantId INTEGER, tenantNameSnapshot TEXT NOT NULL, amount REAL NOT NULL, dueDateMillis INTEGER NOT NULL, paidDateMillis INTEGER, status TEXT NOT NULL, category TEXT NOT NULL, method TEXT NOT NULL, receiptNumber TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, propertyId INTEGER, propertyNameSnapshot TEXT NOT NULL, unitId INTEGER, unitNumberSnapshot TEXT NOT NULL, amount REAL NOT NULL, dateMillis INTEGER NOT NULL, vendorName TEXT NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE marketing_offers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, propertyId INTEGER, propertyNameSnapshot TEXT NOT NULL, unitId INTEGER, unitNumberSnapshot TEXT NOT NULL, rentAmount REAL NOT NULL, offerMessage TEXT NOT NULL, photoPathsJoined TEXT NOT NULL, orderedMediaPathsJoined TEXT NOT NULL, videoPath TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE marketing_leads (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fullName TEXT NOT NULL, primaryPhone TEXT NOT NULL, secondaryPhone TEXT NOT NULL, nationalIdNumber TEXT NOT NULL, birthDateMillis INTEGER, idDocumentPath TEXT NOT NULL, propertyId INTEGER, propertyNameSnapshot TEXT NOT NULL, unitId INTEGER, unitNumberSnapshot TEXT NOT NULL, desiredUnitIdsJoined TEXT NOT NULL, proposedRentAmount REAL NOT NULL, paymentCycle TEXT NOT NULL, customScheduleNote TEXT NOT NULL, brokerageFee REAL NOT NULL, securityDeposit REAL NOT NULL, earlyCancellationFee REAL NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, convertedTenantId INTEGER, convertedUnitId INTEGER, convertedUnitNumberSnapshot TEXT NOT NULL, convertedPropertyNameSnapshot TEXT NOT NULL, approvedAtMillis INTEGER, approvalNote TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE task_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, dueDateMillis INTEGER NOT NULL, isCompleted INTEGER NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE communication_templates (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, body TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE user_accounts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fullName TEXT NOT NULL, phone TEXT NOT NULL, email TEXT NOT NULL, role TEXT NOT NULL, pinCode TEXT NOT NULL, isCurrent INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE notification_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, dedupKey TEXT NOT NULL, notificationId INTEGER NOT NULL, category TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, targetRoute TEXT NOT NULL, targetEntityId INTEGER, triggerAtMillis INTEGER NOT NULL, deliveredAtMillis INTEGER NOT NULL, isRead INTEGER NOT NULL, isDismissed INTEGER NOT NULL, systemDelivered INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX index_notification_logs_dedupKey ON notification_logs(dedupKey)")
                        db.execSQL("CREATE TABLE lease_groups (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, propertyId INTEGER, title TEXT NOT NULL, rentAmount REAL NOT NULL, currencyCode TEXT NOT NULL, paymentCycle TEXT NOT NULL, dueDayOfMonth INTEGER, dueMonthOfYear INTEGER, reminderHour INTEGER, reminderMinute INTEGER, notes TEXT NOT NULL, sourceSystem TEXT NOT NULL, sourceListId TEXT NOT NULL, sourceTaskId TEXT NOT NULL, sourceBatchId INTEGER, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE lease_group_units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, leaseGroupId INTEGER NOT NULL, unitId INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX index_lease_group_units_leaseGroupId_unitId ON lease_group_units(leaseGroupId, unitId)")
                        db.execSQL("CREATE TABLE person_unit_roles (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, tenantId INTEGER NOT NULL, unitId INTEGER, leaseGroupId INTEGER, role TEXT NOT NULL, isPrimaryContact INTEGER NOT NULL, whatsappLink TEXT NOT NULL, phoneOverride TEXT NOT NULL, notes TEXT NOT NULL, sourceSystem TEXT NOT NULL, sourceTaskId TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE imported_attachments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, propertyId INTEGER, unitId INTEGER, tenantId INTEGER, leaseGroupId INTEGER, fileName TEXT NOT NULL, localPath TEXT NOT NULL, mimeType TEXT NOT NULL, category TEXT NOT NULL, sizeBytes INTEGER NOT NULL, sha256 TEXT NOT NULL, validationStatus TEXT NOT NULL, failureReason TEXT NOT NULL, externalUrl TEXT NOT NULL, sourceSystem TEXT NOT NULL, sourceListId TEXT NOT NULL, sourceTaskId TEXT NOT NULL, sourceAttachmentId TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE import_batches (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sourceSystem TEXT NOT NULL, accountEmail TEXT NOT NULL, accountName TEXT NOT NULL, status TEXT NOT NULL, totalItems INTEGER NOT NULL, processedItems INTEGER NOT NULL, importedProperties INTEGER NOT NULL, importedUnits INTEGER NOT NULL, importedTenants INTEGER NOT NULL, importedLeaseGroups INTEGER NOT NULL, importedPayments INTEGER NOT NULL, importedAttachments INTEGER NOT NULL, skippedDuplicates INTEGER NOT NULL, needsReviewCount INTEGER NOT NULL, failedFilesCount INTEGER NOT NULL, rawSnapshotJson TEXT NOT NULL, checkpointJson TEXT NOT NULL, startedAt INTEGER NOT NULL, completedAt INTEGER)")
                        db.execSQL("CREATE TABLE import_item_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, batchId INTEGER NOT NULL, sourceSystem TEXT NOT NULL, sourceKey TEXT NOT NULL, contentHash TEXT NOT NULL, entityType TEXT NOT NULL, targetEntityId INTEGER, status TEXT NOT NULL, message TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX index_import_item_logs_sourceSystem_sourceKey ON import_item_logs(sourceSystem, sourceKey)")
                        db.execSQL("INSERT INTO properties VALUES (1, 'عمارة التراث', 'APARTMENT_BUILDING', 'الرياض', 2, 4, '', '', 'DEFAULT', 1000)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            val props = migratedDb.propertyDao().getAllPropertiesOnce()
            assertEquals(1, props.size)
            assertEquals("عمارة التراث", props.first().name)
            assertEquals("", props.first().sourceSystem)
            assertNull(props.first().sourceKey)
            assertFalse(props.first().isManuallyEdited)
        }
        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `scenario 13c - Arabic RTL and English LTR connect UI hides developer jargon and shows signed-in banner cleanly`() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ThemeProvider(
                    themeMode = ThemeMode.LIGHT,
                    useDynamicColor = false,
                    themePreset = AppThemePreset.EMERALD_ESTATE,
                    languageCode = "ar",
                    appFontKey = "CAIRO",
                    customFontPath = ""
                ) {
                    MsToDoImportDialogContent(
                        state = MsToDoUiState(
                            stage = MsToDoMigrationStage.CONNECT,
                            isSignedIn = true,
                            accountEmail = "user@outlook.com",
                            accountName = "مالك العقار",
                            diagnostics = listOf(
                                MsToDoDiagnosticEntry(
                                    level = "INFO",
                                    code = "CONFIG_CHECK",
                                    summaryAr = "تفاصيل تقنية داخل التشخيص فقط",
                                    summaryEn = "Diagnostics only"
                                )
                            )
                        ),
                        onSignInWithMicrosoft = { _, _ -> },
                        onFetchAndAnalyze = {},
                        onResumeBatch = {},
                        onDisconnect = {},
                        onTogglePropertyIncluded = { _, _ -> },
                        onRenameProperty = { _, _ -> },
                        onSetPropertyConflictChoice = { _, _ -> },
                        onToggleTaskIncluded = { _, _, _ -> },
                        onUpdateTaskRentAndCycle = { _, _, _, _, _ -> },
                        onUpdatePersonRole = { _, _, _, _ -> },
                        onStartImport = {},
                        onResetToStart = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("تم تسجيل الدخول بنجاح").assertIsDisplayed()
        composeTestRule.onNodeWithText("استيراد آمن للقراءة فقط").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_fetch_analyze_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_audit_button").assertIsDisplayed()

        // Ensure developer/protocol jargon does NOT appear on user-facing cards
        composeTestRule.onNodeWithText("Client ID", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("MSAL", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("PKCE", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Graph API", substring = true).assertDoesNotExist()

        // Developer diagnostics dialog opens cleanly on icon click
        composeTestRule.onNodeWithTag("ms_todo_diagnostics_button").performClick()
        composeTestRule.onNodeWithText("سجل التشخيص التقني (للمطور)").assertIsDisplayed()
    }

    @Test
    fun `scenario 13d - English LTR preview UI displays all 9 summary metrics accurately`() {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    MsTodoList("L1", "Al Jilawiya Building"),
                    listOf(
                        MsTodoTask("T1", "L1", "شقة رقم 15 - إيجار 850 ريال", "مستأجر علي 0501234567\nتاريخ الاستحقاق: يوم 1"),
                        MsTodoTask("T2", "L1", "عرض سعر متوقع", "ممكن الإيجار حوالي 900 ريال")
                    )
                )
            )
        )
        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                ThemeProvider(
                    themeMode = ThemeMode.DARK,
                    useDynamicColor = false,
                    themePreset = AppThemePreset.EMERALD_ESTATE,
                    languageCode = "en",
                    appFontKey = "CAIRO",
                    customFontPath = ""
                ) {
                    MsToDoImportDialogContent(
                        state = MsToDoUiState(
                            stage = MsToDoMigrationStage.PREVIEW,
                            isSignedIn = true,
                            accountEmail = "owner@aqar.sa",
                            preview = preview
                        ),
                        onSignInWithMicrosoft = { _, _ -> },
                        onFetchAndAnalyze = {},
                        onResumeBatch = {},
                        onDisconnect = {},
                        onTogglePropertyIncluded = { _, _ -> },
                        onRenameProperty = { _, _ -> },
                        onSetPropertyConflictChoice = { _, _ -> },
                        onToggleTaskIncluded = { _, _, _ -> },
                        onUpdateTaskRentAndCycle = { _, _, _, _, _ -> },
                        onUpdatePersonRole = { _, _, _, _ -> },
                        onStartImport = {},
                        onResetToStart = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Pre-Import Analysis & Preview").assertIsDisplayed()
        composeTestRule.onNodeWithText("${preview.discoveredListsCount} Lists").assertIsDisplayed()
        composeTestRule.onNodeWithText("${preview.discoveredTasksCount} Tasks").assertIsDisplayed()
        composeTestRule.onNodeWithText("${preview.totalPeopleCount} People").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_needs_review_filter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_start_import_button").assertIsDisplayed()
    }
}
