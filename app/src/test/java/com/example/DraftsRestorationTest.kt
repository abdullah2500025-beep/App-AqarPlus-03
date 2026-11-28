package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.SettingsDataStore
import com.example.data.local.UnitEntity
import com.example.forms.AttachmentKind
import com.example.forms.DraftApprovalResult
import com.example.forms.DraftManager
import com.example.forms.DraftUpsertRequest
import com.example.forms.ExpenseFormSchemaFactory
import com.example.forms.FormAttachment
import com.example.forms.FormDataSnapshot
import com.example.forms.FormType
import com.example.forms.PropertyFormSchemaFactory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DraftsRestorationTest {

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var repository: PropertyRepository
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsDataStore = SettingsDataStore(context)
        repository = PropertyRepository(
            context = context,
            database = db,
            settingsDataStore = settingsDataStore
        )
        tempDir = File(context.cacheDir, "drafts_restoration_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
        db.close()
    }

    @Test
    fun `expense edit draft preserves Portfolio General propertyId null, createdAt, and MS To Do sync fields`() = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج النخيل", location = "الرياض"))
        val properties = db.propertyDao().getAllPropertiesOnce()

        val originalCreatedAt = 1_700_000_123_456L
        val expenseId = db.expenseDao().insertExpense(
            ExpenseEntity(
                title = "صيانة عامة على المحفظة",
                category = ExpenseCategory.MAINTENANCE.name,
                propertyId = null, // explicit Portfolio General
                unitId = null,
                amount = 450.0,
                dateMillis = 1_750_000_000_000L,
                vendorName = "فني عام",
                status = ExpenseStatus.PAID.name,
                notes = "ملاحظة قديمة",
                createdAt = originalCreatedAt,
                sourceSystem = "MICROSOFT_TODO",
                sourceListId = "list-1",
                sourceTaskId = "task-1",
                sourceKey = "list-1:task-1",
                sourceContentHash = "hash-1",
                lastSyncedAtMillis = 1_750_000_000_100L,
                isManuallyEdited = false
            )
        )
        val existingExpense = db.expenseDao().getExpenseById(expenseId)!!

        // initialSnapshot MUST NOT auto-assign properties.first() when editing a Portfolio General expense
        val snap = ExpenseFormSchemaFactory.initialSnapshot(
            existing = existingExpense,
            preselectedUnitId = null,
            defaultCategory = ExpenseCategory.MAINTENANCE,
            properties = properties,
            units = emptyList()
        )
        assertEquals("", snap.string(ExpenseFormSchemaFactory.KEY_PROPERTY_ID))
        assertTrue(propId > 0L)

        // Save edit draft, restore it, change amount, and approve
        val updatedValues = LinkedHashMap(snap.values).apply {
            this[ExpenseFormSchemaFactory.KEY_AMOUNT] = "625.0"
        }
        val draft = repository.upsertFormDraft(
            DraftUpsertRequest(
                draftUuid = "exp-edit-uuid-1",
                formType = FormType.EXPENSE,
                targetRecordId = expenseId,
                snapshot = snap.copy(values = updatedValues),
                displayTitle = existingExpense.title
            )
        )
        val restored = DraftManager.restoreDraft(db.formDraftDao().getDraftByIdOnce(draft.id)!!, context)
        // Simulate stub existing like ExpenseFormSheet fallback when existing wasn't passed
        val stubExisting = ExpenseEntity(id = restored.targetRecordId!!, title = "", amount = 0.0, dateMillis = 0L)
        val mapped = ExpenseFormSchemaFactory.toEntity(restored.snapshot, stubExisting, properties, emptyList())

        val approval = repository.approveExpenseDraft(draft.id, draft.draftUuid, mapped)
        assertTrue(approval is DraftApprovalResult.Approved)

        val saved = db.expenseDao().getExpenseById(expenseId)!!
        assertNull(saved.propertyId)
        assertEquals(625.0, saved.amount, 0.01)
        assertEquals(originalCreatedAt, saved.createdAt)
        assertEquals("MICROSOFT_TODO", saved.sourceSystem)
        assertEquals("list-1:task-1", saved.sourceKey)
        assertTrue(saved.isManuallyEdited)

        val approvedDraft = db.formDraftDao().getDraftByIdOnce(draft.id)!!
        assertEquals("APPROVED", approvedDraft.status)
        assertEquals(expenseId, approvedDraft.convertedEntityId)
    }

    @Test
    fun `resuming edit draft after target record deletion creates a clean new record instead of silent loss`() = runBlocking {
        // 1) Property edit draft whose target was deleted before approval
        val oldPropId = db.propertyDao().insertProperty(
            PropertyEntity(name = "مجمع الزهور", location = "جدة - الروضة", expectedUnitsCount = 2)
        )
        val photoFile = File(tempDir, "facade.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val propSnap = FormDataSnapshot(
            values = linkedMapOf(
                PropertyFormSchemaFactory.KEY_NAME to "مجمع الزهور المحدث",
                PropertyFormSchemaFactory.KEY_CITY to "جدة",
                PropertyFormSchemaFactory.KEY_DISTRICT to "الروضة",
                PropertyFormSchemaFactory.KEY_TYPE to PropertyType.APARTMENT_BUILDING.name,
                PropertyFormSchemaFactory.KEY_FLOORS_COUNT to "1",
                PropertyFormSchemaFactory.KEY_UNITS_COUNT to "3",
                PropertyFormSchemaFactory.KEY_AUTO_GENERATE to true,
                PropertyFormSchemaFactory.KEY_DEFAULT_RENT to "24000",
                PropertyFormSchemaFactory.KEY_DEFAULT_RENT_BASIS to RentBasis.ANNUAL.name
            ),
            attachments = mapOf(
                PropertyFormSchemaFactory.KEY_IMAGE_PATH to listOf(
                    FormAttachment(
                        id = "img-1",
                        uriOrPath = photoFile.absolutePath,
                        displayName = "facade.jpg",
                        kind = AttachmentKind.IMAGE
                    )
                )
            )
        )
        val propDraft = repository.upsertFormDraft(
            DraftUpsertRequest(
                draftUuid = "prop-deleted-target-uuid",
                formType = FormType.PROPERTY,
                targetRecordId = oldPropId,
                snapshot = propSnap,
                displayTitle = "مجمع الزهور المحدث"
            )
        )

        // Target property deleted before user resumes & submits the draft
        db.propertyDao().deleteProperty(db.propertyDao().getPropertyById(oldPropId)!!)
        assertNull(db.propertyDao().getPropertyById(oldPropId))

        val restoredProp = DraftManager.restoreDraft(db.formDraftDao().getDraftByIdOnce(propDraft.id)!!, context)
        val normalizedPropSnap = PropertyFormSchemaFactory.normalizeRestoredSnapshot(restoredProp.snapshot)
        assertEquals(photoFile.absolutePath, normalizedPropSnap.string(PropertyFormSchemaFactory.KEY_IMAGE_PATH))

        val submission = PropertyFormSchemaFactory.toSubmission(
            snapshot = normalizedPropSnap,
            existing = PropertyEntity(id = restoredProp.targetRecordId!!, name = "", location = "")
        )
        val propApproval = repository.approvePropertyDraft(
            draftId = propDraft.id,
            draftUuid = propDraft.draftUuid,
            property = submission.entity,
            autoGenerateUnits = submission.autoGenerateUnits,
            defaultRentAmount = submission.defaultRentAmount,
            defaultRentBasis = submission.defaultRentBasis
        )
        assertTrue(propApproval is DraftApprovalResult.Approved)
        val propRes = (propApproval as DraftApprovalResult.Approved).data
        assertTrue(propRes.propertyId > 0L)
        assertNotEquals(oldPropId, propRes.propertyId)
        assertEquals(3, propRes.generatedUnitsCount)

        val recreatedProp = db.propertyDao().getPropertyById(propRes.propertyId)
        assertNotNull(recreatedProp)
        assertEquals("مجمع الزهور المحدث", recreatedProp!!.name)
        assertEquals(photoFile.absolutePath, recreatedProp.imagePath)

        // 2) Expense edit draft whose target was deleted before approval
        val oldExpId = db.expenseDao().insertExpense(
            ExpenseEntity(title = "مصروف مؤقت", amount = 100.0, dateMillis = 1_750_000_000_000L)
        )
        val expSnap = ExpenseFormSchemaFactory.initialSnapshot(
            existing = db.expenseDao().getExpenseById(oldExpId),
            preselectedUnitId = null,
            defaultCategory = ExpenseCategory.MAINTENANCE,
            properties = emptyList(),
            units = emptyList()
        )
        val expDraft = repository.upsertFormDraft(
            DraftUpsertRequest(
                draftUuid = "exp-deleted-target-uuid",
                formType = FormType.EXPENSE,
                targetRecordId = oldExpId,
                snapshot = expSnap,
                displayTitle = "مصروف مؤقت"
            )
        )
        db.expenseDao().deleteExpense(db.expenseDao().getExpenseById(oldExpId)!!)

        val expMapped = ExpenseFormSchemaFactory.toEntity(
            snapshot = DraftManager.restoreDraft(db.formDraftDao().getDraftByIdOnce(expDraft.id)!!, context).snapshot,
            existing = ExpenseEntity(id = oldExpId, title = "", amount = 0.0, dateMillis = 0L),
            properties = emptyList(),
            units = emptyList()
        )
        val expApproval = repository.approveExpenseDraft(expDraft.id, expDraft.draftUuid, expMapped)
        assertTrue(expApproval is DraftApprovalResult.Approved)
        val newExpId = (expApproval as DraftApprovalResult.Approved).convertedEntityId
        assertTrue(newExpId > 0L && newExpId != oldExpId)
        assertNotNull(db.expenseDao().getExpenseById(newExpId))
    }

    @Test
    fun `property edit preserves existing notes and createdAt even when stub entity is submitted`() = runBlocking {
        val originalCreatedAt = 1_690_000_000_000L
        val propId = db.propertyDao().insertProperty(
            PropertyEntity(
                name = "عمارة السلام",
                location = "الخبر - الحزام",
                city = "الخبر",
                district = "الحزام",
                notes = "ملاحظات صيانة السطح السنوية",
                createdAt = originalCreatedAt
            )
        )
        val snap = PropertyFormSchemaFactory.initialSnapshot(db.propertyDao().getPropertyById(propId))
        val submission = PropertyFormSchemaFactory.toSubmission(
            snapshot = snap.copy(values = LinkedHashMap(snap.values).apply {
                this[PropertyFormSchemaFactory.KEY_NAME] = "عمارة السلام المحدثة"
            }),
            existing = PropertyEntity(id = propId, name = "", location = "")
        )
        repository.savePropertyWithUnits(
            property = submission.entity,
            autoGenerateUnits = false
        )
        val updated = db.propertyDao().getPropertyById(propId)!!
        assertEquals("عمارة السلام المحدثة", updated.name)
        assertEquals("ملاحظات صيانة السطح السنوية", updated.notes)
        assertEquals(originalCreatedAt, updated.createdAt)
    }
}
