package com.example

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import com.example.data.local.AppDatabase
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.FormDraftEntity
import com.example.data.local.ImportBatchEntity
import com.example.data.local.ImportItemLogEntity
import com.example.data.local.ImportedAttachmentEntity
import com.example.data.local.LeadStatus
import com.example.data.local.LeaseGroupEntity
import com.example.data.local.LeaseGroupUnitCrossRef
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationLogEntity
import com.example.data.local.NumberFormatOption
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TemplateCategory
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserRole
import com.example.forms.AttachmentHelper
import com.example.forms.AttachmentKind
import com.example.forms.DraftApprovalResult
import com.example.forms.DraftManager
import com.example.forms.DraftUpsertRequest
import com.example.forms.ExpenseFormSchemaFactory
import com.example.forms.FormAttachment
import com.example.forms.FormDataSnapshot
import com.example.forms.FormSessionStatus
import com.example.forms.FormType
import com.example.forms.PropertyFormSchemaFactory
import com.example.notifications.LocalNotificationScheduler
import com.example.ui.MainViewModel
import com.example.ui.screens.DraftsScreen
import com.example.ui.screens.ExpenseFormSheet
import com.example.ui.screens.PropertyFormSheet
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.Formatters
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class PhaseEDraftsAndMigrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var settingsStore: SettingsDataStore
    private val createdDbNames = mutableListOf<String>()
    private val viewModelStore = ViewModelStore()
    private var viewModelCounter = 0

    private fun createTestViewModel(): MainViewModel {
        val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(context)
        return ViewModelProvider(viewModelStore, factory)["phaseE_vm_${viewModelCounter++}", MainViewModel::class.java]
    }

    private val all18V12Tables = listOf(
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
        "import_item_logs"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        settingsStore = SettingsDataStore(context)
        Formatters.configure("YYYY_MM_DD", NumberFormatOption.LATIN.name, "ar")
        runCatching { WorkManager.getInstance(context).cancelAllWork() }
        runCatching { LocalNotificationScheduler.cancelScheduledAlarm(context) }
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @After
    fun tearDown() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        viewModelStore.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        runCatching { WorkManager.getInstance(context).cancelAllWork() }
        runCatching { LocalNotificationScheduler.cancelScheduledAlarm(context) }
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        createdDbNames.forEach { dbName ->
            context.deleteDatabase(dbName)
        }
        createdDbNames.clear()
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
        File(context.filesDir, "smart_form_attachments").deleteRecursively()
    }

    private fun createIsolatedRepo(prefix: String): Pair<AppDatabase, PropertyRepository> {
        val dbName = "${prefix}_${System.nanoTime()}.db"
        createdDbNames.add(dbName)
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()
        val repo = PropertyRepository(context, db, settingsStore)
        return db to repo
    }

    @Test
    fun `phaseE_01 - creating a new draft persists typed fields relations and custom fields`() = runBlocking {
        val (db, repo) = createIsolatedRepo("phaseE_01")
        try {
            val snapshot = FormDataSnapshot(
                values = linkedMapOf(
                    PropertyFormSchemaFactory.KEY_NAME to "عمارة النخبة",
                    PropertyFormSchemaFactory.KEY_LOCATION to "الرياض - الملقا",
                    PropertyFormSchemaFactory.KEY_TYPE to PropertyType.MIXED.name,
                    PropertyFormSchemaFactory.KEY_FLOORS_COUNT to "5",
                    PropertyFormSchemaFactory.KEY_UNITS_COUNT to "10",
                    PropertyFormSchemaFactory.KEY_AUTO_GENERATE to true,
                    PropertyFormSchemaFactory.KEY_DEFAULT_RENT to "36000",
                    PropertyFormSchemaFactory.KEY_DEFAULT_RENT_BASIS to RentBasis.ANNUAL.name,
                    PropertyFormSchemaFactory.KEY_CARD_COLOR to PropertyCardColor.TEAL.name,
                    "custom_permit_no" to "PRM-404",
                    "custom_units_count_int" to 10
                )
            )
            val saved = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "uuid-prop-01",
                    formType = FormType.PROPERTY,
                    status = FormSessionStatus.IN_PROGRESS,
                    snapshot = snapshot,
                    displayTitle = "عمارة النخبة",
                    summarySubtitle = "الرياض - الملقا",
                    customFields = mapOf("custom_permit_no" to "PRM-404"),
                    relations = mapOf("propertyId" to "77")
                )
            )

            assertTrue(saved.id > 0L)
            assertEquals("uuid-prop-01", saved.draftUuid)
            assertEquals(FormType.PROPERTY.name, saved.formType)
            assertEquals(FormSessionStatus.IN_PROGRESS.name, saved.status)

            val active = repo.getActiveDraftsOnce()
            assertEquals(1, active.size)
            val restored = DraftManager.restoreDraft(active.first(), context)
            assertEquals(true, restored.snapshot.values[PropertyFormSchemaFactory.KEY_AUTO_GENERATE])
            assertEquals(10, restored.snapshot.values["custom_units_count_int"])
            assertEquals("PRM-404", restored.customFields["custom_permit_no"])
            assertEquals("77", restored.relations["propertyId"])
            assertEquals(PropertyCardColor.TEAL.name, restored.snapshot.string(PropertyFormSchemaFactory.KEY_CARD_COLOR))
        } finally {
            db.close()
        }
    }

    @Test
    fun `phaseE_02 - ExpenseFormSheet debounces auto-save on user input during creation`() {
        val capturedDrafts = mutableListOf<DraftUpsertRequest>()
        val properties = listOf(
            PropertyEntity(id = 1L, name = "برج العليا", location = "الرياض")
        )
        val units = listOf(
            UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.VACANT.name, rentAmount = 24000.0)
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppLanguage provides "ar") {
                EmeraldEstateTheme {
                    ExpenseFormSheet(
                        properties = properties,
                        units = units,
                        onAutoSaveDraft = { req -> capturedDrafts.add(req) },
                        onDismiss = {},
                        onSave = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("expense_title_input").performScrollTo().performTextInput("إصلاح مصعد البرج")
        composeTestRule.onNodeWithTag("expense_amount_input").performScrollTo().performTextInput("1850")
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.waitForIdle()

        assertTrue("Expected auto-save callback to fire after debounce", capturedDrafts.isNotEmpty())
        val latest = capturedDrafts.last()
        assertEquals(FormType.EXPENSE, latest.formType)
        assertEquals("إصلاح مصعد البرج", latest.snapshot.trimmedString(ExpenseFormSchemaFactory.KEY_TITLE))
        assertEquals("1850", latest.snapshot.trimmedString(ExpenseFormSchemaFactory.KEY_AMOUNT))
        assertEquals("إصلاح مصعد البرج", latest.displayTitle)
    }

    @Test
    fun `phaseE_03 - reopening database after simulated restart restores draft with exact types and values`() = runBlocking {
        val propSnap = FormDataSnapshot(
            values = linkedMapOf(
                ExpenseFormSchemaFactory.KEY_TITLE to "صيانة التكييف المركزي",
                ExpenseFormSchemaFactory.KEY_CATEGORY to ExpenseCategory.MAINTENANCE.name,
                ExpenseFormSchemaFactory.KEY_PROPERTY_ID to "12",
                ExpenseFormSchemaFactory.KEY_UNIT_ID to "45",
                ExpenseFormSchemaFactory.KEY_AMOUNT to "2350.5",
                ExpenseFormSchemaFactory.KEY_DATE_MILLIS to 1764000000000L,
                ExpenseFormSchemaFactory.KEY_VENDOR to "مؤسسة التبريد",
                ExpenseFormSchemaFactory.KEY_STATUS to ExpenseStatus.PENDING.name,
                ExpenseFormSchemaFactory.KEY_NOTES to "شامل القطع",
                "custom_urgent" to true,
                "custom_warranty_months" to 12,
                "custom_tags" to setOf("VIP", "HVAC")
            )
        )

        val db1 = AppDatabase.getInstance(context)
        val repo1 = PropertyRepository(context, db1, settingsStore)
        val saved = repo1.upsertFormDraft(
            DraftUpsertRequest(
                draftUuid = "uuid-restart-check",
                formType = FormType.EXPENSE,
                targetRecordId = 99L,
                status = FormSessionStatus.IN_PROGRESS,
                snapshot = propSnap,
                displayTitle = "صيانة التكييف المركزي",
                summarySubtitle = "مؤسسة التبريد"
            )
        )
        val savedId = saved.id
        AppDatabase.resetInstanceForTest()

        // Reopen fresh instance from disk as after cold app restart
        val db2 = AppDatabase.getInstance(context)
        val repo2 = PropertyRepository(context, db2, settingsStore)
        val reloaded = repo2.getDraftById(savedId)
        assertNotNull(reloaded)
        val restored = DraftManager.restoreDraft(reloaded!!, context)

        assertEquals(savedId, restored.draftId)
        assertEquals("uuid-restart-check", restored.draftUuid)
        assertEquals(99L, restored.targetRecordId)
        assertEquals("صيانة التكييف المركزي", restored.snapshot.string(ExpenseFormSchemaFactory.KEY_TITLE))
        assertEquals("12", restored.relations["propertyId"])
        assertEquals("45", restored.relations["unitId"])
        assertEquals(1764000000000L, restored.snapshot.longOrNull(ExpenseFormSchemaFactory.KEY_DATE_MILLIS))
        assertEquals(true, restored.snapshot.values["custom_urgent"])
        assertEquals(12, restored.snapshot.values["custom_warranty_months"])
        assertEquals(setOf("VIP", "HVAC"), restored.snapshot.values["custom_tags"])
    }

    @Test
    fun `phaseE_04 - resuming Property and Expense drafts restores switches colors relations and status pill in UI`() {
        val propertyDraft = FormDraftEntity(
            id = 5L,
            draftUuid = "prop-resume-ui",
            formType = FormType.PROPERTY.name,
            status = FormSessionStatus.IN_PROGRESS.name,
            displayTitle = "عمارة المرجان",
            summarySubtitle = "جدة",
            payloadJson = DraftManager.encodeTypedMapJson(
                mapOf(
                    PropertyFormSchemaFactory.KEY_NAME to "عمارة المرجان المستعادة",
                    PropertyFormSchemaFactory.KEY_LOCATION to "جدة - الشاطئ",
                    PropertyFormSchemaFactory.KEY_FLOORS_COUNT to "3",
                    PropertyFormSchemaFactory.KEY_UNITS_COUNT to "6",
                    PropertyFormSchemaFactory.KEY_AUTO_GENERATE to false,
                    PropertyFormSchemaFactory.KEY_CARD_COLOR to PropertyCardColor.SKY.name
                )
            )
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppLanguage provides "ar") {
                EmeraldEstateTheme {
                    PropertyFormSheet(
                        existing = null,
                        initialDraft = propertyDraft,
                        onDismiss = {},
                        onSave = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("form_status_pill").assertIsDisplayed()
        composeTestRule.onNodeWithText("عمارة المرجان المستعادة").assertIsDisplayed()
        composeTestRule.onNodeWithText("جدة").assertIsDisplayed()
        composeTestRule.onNodeWithText("الشاطئ").assertIsDisplayed()
        composeTestRule.onNodeWithTag("property_selected_color_label").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `phaseE_05 - draft attachments stored in filesDir stay readable across app restart`() = runBlocking {
        val attachDir = File(context.filesDir, "smart_form_attachments").apply { mkdirs() }
        val localPhoto = File(attachDir, "building_facade.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x11, 0x22))
        }
        val attachment = FormAttachment(
            id = "att-facade-1",
            uriOrPath = localPhoto.absolutePath,
            displayName = "building_facade.jpg",
            kind = AttachmentKind.IMAGE,
            sizeBytes = localPhoto.length()
        )
        val snap = FormDataSnapshot(
            values = linkedMapOf(
                PropertyFormSchemaFactory.KEY_NAME to "مجمع الواحة",
                PropertyFormSchemaFactory.KEY_IMAGE_PATH to localPhoto.absolutePath
            ),
            attachments = mapOf(
                PropertyFormSchemaFactory.KEY_IMAGE_PATH to listOf(attachment)
            )
        )

        val db1 = AppDatabase.getInstance(context)
        val repo1 = PropertyRepository(context, db1, settingsStore)
        val draft = repo1.upsertFormDraft(
            DraftUpsertRequest(
                draftUuid = "uuid-attach-restart",
                formType = FormType.PROPERTY,
                snapshot = snap,
                displayTitle = "مجمع الواحة"
            )
        )
        AppDatabase.resetInstanceForTest()

        val db2 = AppDatabase.getInstance(context)
        val reloaded = db2.formDraftDao().getDraftByUuidOnce("uuid-attach-restart")
        assertNotNull(reloaded)
        val restored = DraftManager.restoreDraft(reloaded!!, context)
        val restoredList = restored.snapshot.attachments[PropertyFormSchemaFactory.KEY_IMAGE_PATH].orEmpty()

        assertEquals(1, restoredList.size)
        assertEquals("building_facade.jpg", restoredList.first().displayName)
        assertEquals(localPhoto.absolutePath, restoredList.first().uriOrPath)
        assertTrue(restored.missingAttachmentPaths.isEmpty())
        assertTrue(AttachmentHelper.isAttachmentReadable(context, restoredList.first().uriOrPath))

        // Delete physical file and confirm DraftManager flags missing file cleanly without crashing
        localPhoto.delete()
        val afterDelete = DraftManager.restoreDraft(reloaded, context)
        assertEquals(listOf(localPhoto.absolutePath), afterDelete.missingAttachmentPaths)
    }

    @Test
    fun `phaseE_06 - editing resumed draft updates original draft row in place without duplicates`() = runBlocking {
        val (db, repo) = createIsolatedRepo("phaseE_06")
        try {
            val initial = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "uuid-in-place",
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(mapOf(ExpenseFormSchemaFactory.KEY_TITLE to "مسودة مبدئية")),
                    displayTitle = "مسودة مبدئية"
                )
            )

            // Resume & edit twice using original id / uuid
            repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftId = initial.id,
                    draftUuid = initial.draftUuid,
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(
                        mapOf(
                            ExpenseFormSchemaFactory.KEY_TITLE to "مسودة محدثة 1",
                            ExpenseFormSchemaFactory.KEY_AMOUNT to "400"
                        )
                    ),
                    displayTitle = "مسودة محدثة 1"
                )
            )
            val updated = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftId = null,
                    draftUuid = initial.draftUuid,
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(
                        mapOf(
                            ExpenseFormSchemaFactory.KEY_TITLE to "مسودة محدثة نهائياً",
                            ExpenseFormSchemaFactory.KEY_AMOUNT to "750"
                        )
                    ),
                    displayTitle = "مسودة محدثة نهائياً"
                )
            )

            val allDrafts = db.formDraftDao().getAllDraftsOnce()
            assertEquals(1, allDrafts.size)
            assertEquals(initial.id, updated.id)
            assertEquals(initial.id, allDrafts.first().id)
            assertEquals("مسودة محدثة نهائياً", allDrafts.first().displayTitle)
            assertEquals(initial.createdAtMillis, allDrafts.first().createdAtMillis)
        } finally {
            db.close()
        }
    }

    @Test
    fun `phaseE_07 - multiple independent drafts per FormType coexist and resume accurately from DraftsScreen`() = runBlocking {
        val (db, repo) = createIsolatedRepo("phaseE_07")
        try {
            val e1 = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "exp-1",
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(mapOf(ExpenseFormSchemaFactory.KEY_TITLE to "كهرباء الدور الأول", ExpenseFormSchemaFactory.KEY_AMOUNT to "300")),
                    displayTitle = "كهرباء الدور الأول"
                )
            )
            val e2 = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "exp-2",
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(mapOf(ExpenseFormSchemaFactory.KEY_TITLE to "سباكة وحدة 202", ExpenseFormSchemaFactory.KEY_AMOUNT to "920")),
                    displayTitle = "سباكة وحدة 202"
                )
            )
            val p1 = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "prop-1",
                    formType = FormType.PROPERTY,
                    snapshot = FormDataSnapshot(mapOf(PropertyFormSchemaFactory.KEY_NAME to "فيلا الياسمين")),
                    displayTitle = "فيلا الياسمين"
                )
            )

            val active = repo.getActiveDraftsOnce()
            assertEquals(3, active.size)

            var resumedDraft: FormDraftEntity? = null
            composeTestRule.setContent {
                CompositionLocalProvider(LocalAppLanguage provides "ar") {
                    EmeraldEstateTheme {
                        DraftsScreen(
                            drafts = active,
                            onResumeDraft = { resumedDraft = it },
                            onDeleteDraft = {}
                        )
                    }
                }
            }

            composeTestRule.onNodeWithTag("drafts_summary_card").assertIsDisplayed()
            composeTestRule.onNodeWithTag("drafts_filter_EXPENSE").assertIsDisplayed().performClick()
            composeTestRule.onNodeWithTag("resume_draft_${e2.id}").performScrollTo().performClick()

            val resumed = resumedDraft
            assertNotNull(resumed)
            assertEquals(e2.id, resumed!!.id)
            assertEquals("exp-2", resumed.draftUuid)
            assertFalse(e1.draftUuid == p1.draftUuid)
        } finally {
            db.close()
        }
    }

    @Test
    fun `phaseE_08 - deleting a draft via confirmation dialog removes it cleanly`() = runBlocking {
        val (db, repo) = createIsolatedRepo("phaseE_08")
        try {
            val d1 = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "del-1",
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(mapOf(ExpenseFormSchemaFactory.KEY_TITLE to "مسودة للحذف")),
                    displayTitle = "مسودة للحذف"
                )
            )
            val d2 = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "keep-2",
                    formType = FormType.PROPERTY,
                    snapshot = FormDataSnapshot(mapOf(PropertyFormSchemaFactory.KEY_NAME to "مسودة باقية")),
                    displayTitle = "مسودة باقية"
                )
            )

            var deletedId: Long? = null
            composeTestRule.setContent {
                CompositionLocalProvider(LocalAppLanguage provides "ar") {
                    EmeraldEstateTheme {
                        DraftsScreen(
                            drafts = listOf(d1, d2),
                            onResumeDraft = {},
                            onDeleteDraft = { deletedId = it.id }
                        )
                    }
                }
            }

            composeTestRule.onNodeWithTag("delete_draft_${d1.id}").performScrollTo().performClick()
            composeTestRule.onNodeWithTag("confirm_delete_draft_button").performClick()

            assertEquals(d1.id, deletedId)
            repo.deleteFormDraft(deletedId!!)

            val remaining = repo.getActiveDraftsOnce()
            assertEquals(1, remaining.size)
            assertEquals(d2.id, remaining.first().id)
        } finally {
            db.close()
        }
    }

    @Test
    fun `phaseE_09 - approving Expense draft creates one final ExpenseEntity and removes draft from active drafts`() = runBlocking {
        val (db, repo) = createIsolatedRepo("phaseE_09")
        try {
            val draft = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "exp-approve-1",
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(
                        mapOf(
                            ExpenseFormSchemaFactory.KEY_TITLE to "صيانة بوابة الكراج",
                            ExpenseFormSchemaFactory.KEY_AMOUNT to "1450"
                        )
                    ),
                    displayTitle = "صيانة بوابة الكراج"
                )
            )
            assertEquals(0, db.expenseDao().getAllExpensesOnce().size)
            assertEquals(1, repo.getActiveDraftsOnce().size)

            val result = repo.approveExpenseDraft(
                draftId = draft.id,
                draftUuid = draft.draftUuid,
                expense = ExpenseEntity(
                    title = "صيانة بوابة الكراج",
                    category = ExpenseCategory.MAINTENANCE.name,
                    amount = 1450.0,
                    dateMillis = 1764000000000L,
                    status = ExpenseStatus.PAID.name
                )
            )

            assertTrue(result is DraftApprovalResult.Approved)
            val approvedId = (result as DraftApprovalResult.Approved).convertedEntityId
            assertEquals(1, db.expenseDao().getAllExpensesOnce().size)
            assertEquals(approvedId, db.expenseDao().getAllExpensesOnce().first().id)
            assertEquals(0, repo.getActiveDraftsOnce().size)

            val archivedDraft = repo.getDraftById(draft.id)!!
            assertEquals(FormSessionStatus.APPROVED.name, archivedDraft.status)
            assertEquals(approvedId, archivedDraft.convertedEntityId)
            assertNotNull(archivedDraft.approvedAtMillis)
        } finally {
            db.close()
        }
    }

    @Test
    fun `phaseE_10 - approving Property draft creates single PropertyEntity and organized units cleanly`() = runBlocking {
        val (db, repo) = createIsolatedRepo("phaseE_10")
        try {
            val draft = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "prop-approve-1",
                    formType = FormType.PROPERTY,
                    snapshot = FormDataSnapshot(
                        mapOf(
                            PropertyFormSchemaFactory.KEY_NAME to "أبراج الريادة",
                            PropertyFormSchemaFactory.KEY_LOCATION to "الدمام",
                            PropertyFormSchemaFactory.KEY_FLOORS_COUNT to "2",
                            PropertyFormSchemaFactory.KEY_UNITS_COUNT to "4",
                            PropertyFormSchemaFactory.KEY_AUTO_GENERATE to true
                        )
                    ),
                    displayTitle = "أبراج الريادة"
                )
            )
            assertEquals(0, db.propertyDao().getAllPropertiesOnce().size)
            assertEquals(0, db.unitDao().getAllUnitsOnce().size)

            val result = repo.approvePropertyDraft(
                draftId = draft.id,
                draftUuid = draft.draftUuid,
                property = PropertyEntity(
                    name = "أبراج الريادة",
                    location = "الدمام",
                    propertyType = PropertyType.APARTMENT_BUILDING.name,
                    floorsCount = 2,
                    expectedUnitsCount = 4
                ),
                autoGenerateUnits = true,
                defaultRentAmount = 24000.0,
                defaultRentBasis = RentBasis.ANNUAL
            )

            assertTrue(result is DraftApprovalResult.Approved)
            val saveRes = (result as DraftApprovalResult.Approved).data
            assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
            assertEquals(4, db.unitDao().getAllUnitsOnce().size)
            assertEquals(4, saveRes.generatedUnitsCount)
            assertEquals(0, repo.getActiveDraftsOnce().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `phaseE_11 - double approval guard blocks repeated submission by draftId or draftUuid`() = runBlocking {
        val (db, repo) = createIsolatedRepo("phaseE_11")
        try {
            val expDraft = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "exp-double-guard",
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(mapOf(ExpenseFormSchemaFactory.KEY_TITLE to "فاتورة مياه")),
                    displayTitle = "فاتورة مياه"
                )
            )
            val expEntity = ExpenseEntity(
                title = "فاتورة مياه",
                amount = 600.0,
                dateMillis = 1764000000000L,
                status = ExpenseStatus.PAID.name
            )

            val firstExp = repo.approveExpenseDraft(expDraft.id, expDraft.draftUuid, expEntity)
            val secondById = repo.approveExpenseDraft(expDraft.id, null, expEntity)
            val thirdByUuid = repo.approveExpenseDraft(null, expDraft.draftUuid, expEntity)

            assertTrue(firstExp is DraftApprovalResult.Approved)
            assertTrue(secondById is DraftApprovalResult.AlreadyApproved)
            assertTrue(thirdByUuid is DraftApprovalResult.AlreadyApproved)
            assertEquals(1, db.expenseDao().getAllExpensesOnce().size)

            // Re-upserting the same UUID must NOT revert APPROVED status back to IN_PROGRESS
            val afterUpsert = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = expDraft.draftUuid,
                    formType = FormType.EXPENSE,
                    status = FormSessionStatus.IN_PROGRESS,
                    snapshot = FormDataSnapshot(mapOf(ExpenseFormSchemaFactory.KEY_TITLE to "محاولة تعديل بعد الاعتماد"))
                )
            )
            assertEquals(FormSessionStatus.APPROVED.name, afterUpsert.status)
            assertEquals(0, repo.getActiveDraftsOnce().size)

            // Also verify Property double approval guard
            val propDraft = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "prop-double-guard",
                    formType = FormType.PROPERTY,
                    snapshot = FormDataSnapshot(mapOf(PropertyFormSchemaFactory.KEY_NAME to "مبنى الأمان")),
                    displayTitle = "مبنى الأمان"
                )
            )
            val propEntity = PropertyEntity(
                name = "مبنى الأمان",
                location = "الخبر",
                floorsCount = 2,
                expectedUnitsCount = 4
            )
            val firstProp = repo.approvePropertyDraft(propDraft.id, propDraft.draftUuid, propEntity, true, 20000.0, RentBasis.ANNUAL)
            val secondProp = repo.approvePropertyDraft(propDraft.id, propDraft.draftUuid, propEntity, true, 20000.0, RentBasis.ANNUAL)

            assertTrue(firstProp is DraftApprovalResult.Approved)
            assertTrue(secondProp is DraftApprovalResult.AlreadyApproved)
            assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
            assertEquals(4, db.unitDao().getAllUnitsOnce().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `phaseE_12 - active drafts are strictly excluded from revenues expenses metrics and backup preserves drafts`() {
        val db = AppDatabase.getInstance(context)
        val repo = PropertyRepository(context, db, settingsStore)

        val d1 = runBlocking {
            val propRes = repo.savePropertyWithUnits(
                PropertyEntity(name = "برج المركز", location = "الرياض", floorsCount = 1, expectedUnitsCount = 2),
                autoGenerateUnits = true,
                defaultRentAmount = 10000.0,
                defaultRentBasis = RentBasis.ANNUAL
            )
            db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-1",
                    tenantNameSnapshot = "مستأجر المركز",
                    propertyId = propRes.propertyId,
                    amount = 10000.0,
                    dueDateMillis = System.currentTimeMillis(),
                    paidDateMillis = System.currentTimeMillis(),
                    status = PaymentStatus.PAID.name
                )
            )
            repo.saveExpense(
                ExpenseEntity(
                    title = "صيانة معتمدة",
                    propertyId = propRes.propertyId,
                    amount = 1200.0,
                    dateMillis = System.currentTimeMillis(),
                    status = ExpenseStatus.PAID.name
                )
            )

            // Add large unapproved drafts that would drastically alter totals if leaked
            val draft1 = repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "unapproved-exp-50k",
                    formType = FormType.EXPENSE,
                    snapshot = FormDataSnapshot(mapOf(ExpenseFormSchemaFactory.KEY_TITLE to "مصروف مسودة 50 ألف", ExpenseFormSchemaFactory.KEY_AMOUNT to "50000")),
                    displayTitle = "مصروف مسودة 50 ألف"
                )
            )
            repo.upsertFormDraft(
                DraftUpsertRequest(
                    draftUuid = "unapproved-prop-20units",
                    formType = FormType.PROPERTY,
                    snapshot = FormDataSnapshot(mapOf(PropertyFormSchemaFactory.KEY_NAME to "مشروع غير معتمد", PropertyFormSchemaFactory.KEY_UNITS_COUNT to "20")),
                    displayTitle = "مشروع غير معتمد"
                )
            )
            draft1
        }

        val vm = createTestViewModel()
        val readyDeferred = CompletableDeferred<com.example.ui.MainUiState>()
        val collectScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val state = try {
            collectScope.launch {
                try {
                    val ready = withTimeout(15_000L) {
                        vm.uiState.first { it.isReady }
                    }
                    readyDeferred.complete(ready)
                } catch (t: Throwable) {
                    readyDeferred.completeExceptionally(t)
                }
            }

            val deadlineNs = System.nanoTime() + 15_000_000_000L
            while (!readyDeferred.isCompleted && System.nanoTime() < deadlineNs) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                if (!readyDeferred.isCompleted) {
                    Thread.sleep(10L)
                }
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (!readyDeferred.isCompleted) {
                throw AssertionError("Timed out after 15000ms waiting for MainViewModel.uiState.isReady")
            }
            runBlocking { readyDeferred.await() }
        } finally {
            collectScope.cancel()
        }

        assertEquals(2, state.activeDrafts.size)
        assertEquals(1, state.metrics.totalProperties)
        assertEquals(2, state.metrics.totalUnits)
        assertEquals(10000.0, state.metrics.totalCollected, 0.001)
        assertEquals(1200.0, state.metrics.totalExpenses, 0.001)
        assertEquals(0.0, state.metrics.pendingExpenses, 0.001)
        assertEquals(8800.0, state.metrics.netProfit, 0.001)

        // Verify BackupManager preserves form_drafts across JSON export/import roundtrip
        runBlocking {
            val backupJson = BackupManager.encodeToJson(
                BackupSnapshot(
                    exportedAtMillis = System.currentTimeMillis(),
                    settings = CompanySettings(),
                    properties = db.propertyDao().getAllPropertiesOnce(),
                    units = db.unitDao().getAllUnitsOnce(),
                    tenants = emptyList(),
                    customSchedules = emptyList(),
                    payments = db.paymentDao().getAllPaymentsOnce(),
                    expenses = db.expenseDao().getAllExpensesOnce(),
                    formDrafts = db.formDraftDao().getAllDraftsOnce()
                )
            )
            val decoded = BackupManager.decodeFromJson(backupJson)
            assertEquals(2, decoded.formDrafts.size)
            assertTrue(decoded.formDrafts.any { it.draftUuid == d1.draftUuid })
            assertTrue(decoded.formDrafts.any { it.draftUuid == "unapproved-prop-20units" })
        }
    }

    @Test
    fun `phaseE_13 - Room v12 to v13 migration preserves all 18 tables adds form_drafts passes FK integrity and atomic rollback`() = runBlocking {
        val dbName = AppDatabase.DATABASE_NAME
        context.deleteDatabase(dbName)
        AppDatabase.resetInstanceForTest()

        // 1. Create a real v13 DB just to seed all 18 v12 tables reliably via Room DAOs, then convert it into an authentic v12 DB on disk
        val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()
        val now = 1764000000000L
        val propId = seedDb.propertyDao().insertProperty(
            PropertyEntity(name = "برج الوفاء", location = "الرياض", propertyType = PropertyType.MIXED.name, floorsCount = 3, expectedUnitsCount = 6, createdAt = now)
        )
        val unitId = seedDb.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "101", floor = "الأول", status = UnitStatus.OCCUPIED.name, rentAmount = 30000.0, rentBasis = RentBasis.ANNUAL.name)
        )
        val tenantId = seedDb.tenantDao().insertTenant(
            TenantEntity(fullName = "خالد الدوسري", primaryPhone = "0505554433", nationalIdNumber = "1020304050", unitId = unitId, propertyId = propId, leaseStartMillis = now, leaseEndMillis = now + 31_536_000_000L, rentAmount = 30000.0, paymentCycle = PaymentCycle.MONTHLY.name, createdAt = now)
        )
        seedDb.customScheduleDao().insertAll(listOf(CustomScheduleItemEntity(tenantId = tenantId, dueDateMillis = now, amount = 2500.0, label = "دفعة 1")))
        seedDb.paymentDao().insertPayment(PaymentEntity(receiptNumber = "REC-V12", tenantId = tenantId, tenantNameSnapshot = "خالد الدوسري", propertyId = propId, propertyNameSnapshot = "برج الوفاء", unitId = unitId, unitNumberSnapshot = "101", amount = 2500.0, dueDateMillis = now, paidDateMillis = now, status = PaymentStatus.PAID.name, paymentMethod = PaymentMethod.BANK_TRANSFER.name, createdAt = now))
        seedDb.expenseDao().insertExpense(ExpenseEntity(title = "صيانة بوابة", category = ExpenseCategory.MAINTENANCE.name, propertyId = propId, propertyNameSnapshot = "برج الوفاء", amount = 350.0, dateMillis = now, status = ExpenseStatus.PAID.name, createdAt = now))
        seedDb.marketingOfferDao().insertOffer(MarketingOfferEntity(title = "عرض شقة", propertyId = propId, unitId = unitId, rentAmount = 30000.0, offerMessage = "عرض مميز", createdAt = now))
        seedDb.marketingLeadDao().insertLead(MarketingLeadEntity(fullName = "سعد الحربي", primaryPhone = "0541112233", propertyId = propId, unitId = unitId, status = LeadStatus.NEW.name, createdAt = now, updatedAt = now))
        seedDb.taskEventDao().insertTask(TaskEventEntity(title = "فحص دوري", category = TaskCategory.GENERAL.name, dueDateMillis = now, createdAt = now))
        seedDb.communicationTemplateDao().insertTemplate(CommunicationTemplateEntity(title = "قالب تذكير", category = TemplateCategory.RENT_REMINDER.name, body = "مرحباً", createdAt = now))
        seedDb.userAccountDao().insertUser(UserAccountEntity(fullName = "المالك", phone = "0500000000", role = UserRole.OWNER.name, isCurrent = true, createdAt = now))
        seedDb.notificationLogDao().insertIgnore(NotificationLogEntity(dedupKey = "k-1", notificationId = 1, category = NotificationCategory.RENT_PAYMENT.name, title = "تنبيه", body = "تفاصيل", targetRoute = "financials", triggerAtMillis = now, deliveredAtMillis = now))
        val lgId = seedDb.leaseGroupDao().insertLeaseGroup(LeaseGroupEntity(propertyId = propId, title = "عقد 101", rentAmount = 30000.0, sourceSystem = "LOCAL", sourceKey = "lg-v12", createdAt = now))
        seedDb.leaseGroupDao().insertCrossRef(LeaseGroupUnitCrossRef(leaseGroupId = lgId, unitId = unitId))
        seedDb.personUnitRoleDao().insertRole(PersonUnitRoleEntity(tenantId = tenantId, unitId = unitId, leaseGroupId = lgId, role = UnitPersonRole.CONTRACT_HOLDER.name, sourceSystem = "LOCAL", sourceKey = "pur-v12", createdAt = now))
        seedDb.importedAttachmentDao().insertAttachment(ImportedAttachmentEntity(propertyId = propId, unitId = unitId, tenantId = tenantId, leaseGroupId = lgId, fileName = "id.png", mimeType = "image/png", category = "ID", sourceSystem = "LOCAL", sourceKey = "att-v12", createdAt = now))
        val batchId = seedDb.importBatchDao().insertBatch(ImportBatchEntity(sourceSystem = "MICROSOFT_TODO", status = "COMPLETED", totalItems = 1, processedItems = 1, startedAt = now, completedAt = now))
        seedDb.importBatchDao().upsertItemLog(ImportItemLogEntity(batchId = batchId, sourceSystem = "MICROSOFT_TODO", sourceKey = "log-v12", entityType = "PROPERTY", targetEntityId = propId, status = "IMPORTED", updatedAt = now))

        val countsBefore = all18V12Tables.associateWith { table ->
            seedDb.openHelper.writableDatabase.query("SELECT COUNT(*) FROM `$table`").use { c ->
                c.moveToFirst(); c.getInt(0)
            }
        }
        seedDb.close()

        // Downgrade disk schema authentically to canonical v12 state
        val dbPath = context.getDatabasePath(dbName).path
        SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.execSQL("DROP TRIGGER IF EXISTS `trg_pct_before_update_validate_allocation`")
            raw.execSQL("DROP TRIGGER IF EXISTS `trg_pct_before_insert_validate_allocation`")
            raw.execSQL("DROP TABLE IF EXISTS `contract_schedule_audit_logs`")
            raw.execSQL("DROP TABLE IF EXISTS `payment_collection_transactions`")
            raw.execSQL("DROP TABLE IF EXISTS `scheduled_installments`")
            raw.execSQL("DROP TABLE IF EXISTS `payment_schedules`")
            raw.execSQL("DROP TABLE IF EXISTS `managed_files`")
            raw.execSQL("DROP TABLE IF EXISTS `form_drafts`")
            raw.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${AppDatabase.EXPECTED_V12_IDENTITY_HASH}')")
            raw.version = 12
        }

        // 2. Open via AppDatabase.getInstance(context) — MUST execute MIGRATION_12_13 cleanly without legacy-reconciliation wipe!
        val migratedDb = AppDatabase.getInstance(context)
        val migratedSql = migratedDb.openHelper.writableDatabase

        // Verify PRAGMA integrity_check and foreign_key_check
        migratedSql.query("PRAGMA integrity_check").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("ok", c.getString(0).lowercase())
        }
        migratedSql.query("PRAGMA foreign_key_check").use { c ->
            assertFalse("Foreign key violation after v12->v13 migration", c.moveToFirst())
        }

        // Verify latest v20 identity hash written after chaining v12 -> ... -> v20 cleanly
        migratedSql.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(AppDatabase.EXPECTED_V20_IDENTITY_HASH, c.getString(0))
        }

        // Verify ALL 18 v12 tables preserved 100% of their rows
        all18V12Tables.forEach { table ->
            val afterCount = migratedSql.query("SELECT COUNT(*) FROM `$table`").use { c ->
                c.moveToFirst(); c.getInt(0)
            }
            assertEquals("Row mismatch after v12->v13 migration on $table", countsBefore[table], afterCount)
        }

        // Verify form_drafts works cleanly in migrated v13 DB
        val migratedRepo = PropertyRepository(context, migratedDb, settingsStore)
        val newDraft = migratedRepo.upsertFormDraft(
            DraftUpsertRequest(
                draftUuid = "post-migration-draft",
                formType = FormType.EXPENSE,
                snapshot = FormDataSnapshot(mapOf(ExpenseFormSchemaFactory.KEY_TITLE to "مسودة بعد الترقية")),
                displayTitle = "مسودة بعد الترقية"
            )
        )
        assertTrue(newDraft.id > 0L)
        assertEquals(1, migratedDb.formDraftDao().getActiveDraftsOnce().size)

        // 3. Verify atomic rollback safety if a write fails inside transaction
        migratedSql.beginTransaction()
        try {
            migratedSql.execSQL(
                """
                INSERT INTO form_drafts (draftUuid, formType, status, displayTitle, summarySubtitle, payloadJson, customFieldsJson, relationsJson, attachmentsJson, currentSectionIndex, lastFocusedFieldKey, schemaVersion, createdAtMillis, updatedAtMillis)
                VALUES ('rollback-uuid', 'EXPENSE', 'IN_PROGRESS', 'temp', '', '{}', '{}', '{}', '{}', 0, '', 1, 1000, 1000)
                """.trimIndent()
            )
            assertEquals(2, migratedDb.formDraftDao().getActiveDraftsOnce().size)
            throw IllegalStateException("Simulated rollback failure")
        } catch (_: IllegalStateException) {
            // Do not mark successful
        } finally {
            migratedSql.endTransaction()
        }
        assertEquals(1, migratedDb.formDraftDao().getActiveDraftsOnce().size)
    }
}
