package com.example

import android.app.Application
import android.util.Base64
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ImportBatchEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.UnitStatus
import com.example.migration.mstodo.AttachmentActualFormat
import com.example.migration.mstodo.AttachmentExtractionStatus
import com.example.migration.mstodo.AttachmentTextExtractor
import com.example.migration.mstodo.FinancialObligationKind
import com.example.migration.mstodo.MicrosoftOAuthManager
import com.example.migration.mstodo.MicrosoftToDoImportRepository
import com.example.migration.mstodo.MicrosoftToDoParser
import com.example.migration.mstodo.MicrosoftTokenStore
import com.example.migration.mstodo.MsGraphUser
import com.example.migration.mstodo.MsListClassification
import com.example.migration.mstodo.MsTaskAttachment
import com.example.migration.mstodo.MsTaskRecordKind
import com.example.migration.mstodo.MsToDoContextualAggregator
import com.example.migration.mstodo.MsToDoMigrationStage
import com.example.migration.mstodo.MsToDoRawListBundle
import com.example.migration.mstodo.MsToDoRawSnapshot
import com.example.migration.mstodo.MsToDoUiState
import com.example.migration.mstodo.MsTodoList
import com.example.migration.mstodo.MsTodoTask
import com.example.migration.mstodo.OkHttpMicrosoftGraphClient
import com.example.migration.mstodo.SyncItemAction
import com.example.migration.mstodo.TaskLifecycleState
import com.example.migration.mstodo.TaskTemporalStatus
import com.example.migration.mstodo.TenantTenureStatus
import com.example.migration.mstodo.UtilityFieldType
import com.example.ui.screens.MsToDoImportDialogContent
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w420dp-h1600dp")
class MicrosoftToDoPhase3ContextualTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var repo: MicrosoftToDoImportRepository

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
    }

    @After
    fun tearDown() {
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
    fun `1_and_2 - list name apartment 1 Al-Dabab splits property and inherits unit context for unlabelled tasks`() = runBlocking {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-DABAB", "شقة 1 الضباب"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-RENT",
                            listId = "L-DABAB",
                            title = "إيجار شهري 2500 ريال - سعد الحربي",
                            bodyContent = "المستأجر: سعد الحربي 0501112233\nتاريخ الاستحقاق: 2026-06-01"
                        ),
                        MsTodoTask(
                            id = "T-UTIL",
                            listId = "L-DABAB",
                            title = "معلومات المرافق والعقد",
                            bodyContent = "رقم حساب الكهرباء: 3001122334\nرقم عداد الكهرباء: EL-554433"
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val group = preview.propertyGroups.single()

        assertEquals("الضباب", group.propertyName)
        assertNotEquals("شقة 1 الضباب", group.propertyName)
        assertEquals(MsListClassification.PROPERTY, group.listClassification)
        assertNotNull(group.listContext)
        assertTrue(group.listContext!!.isSingleUnitList)
        assertEquals("شقة 1", group.listContext!!.parsedUnitName)
        assertEquals("الضباب", group.listContext!!.parsedPropertyName)

        // Both tasks inherit "شقة 1" because list is single-unit and tasks didn't repeat the unit
        val rentTask = group.items[0]
        assertEquals(listOf("شقة 1"), rentTask.unitNumbers)
        assertTrue(rentTask.inheritedUnitFromList)
        assertEquals(MsTaskRecordKind.UNIT_RENT_RECORD, rentTask.recordKind)
        assertTrue(rentTask.hasConfirmedLeaseEvidence)

        val utilTask = group.items[1]
        assertEquals(listOf("شقة 1"), utilTask.unitNumbers)
        assertTrue(utilTask.inheritedUnitFromList)

        val unitSummary = preview.contextualUnitSummaries.single()
        assertEquals("الضباب", unitSummary.propertyName)
        assertEquals("شقة 1", unitSummary.unitLabel)
        assertTrue(unitSummary.isInheritedFromListName)
        assertEquals("3001122334", unitSummary.utilities.first { it.fieldType == UtilityFieldType.ELECTRICITY_ACCOUNT }.value)
        assertEquals("EL-554433", unitSummary.utilities.first { it.fieldType == UtilityFieldType.ELECTRICITY_METER }.value)

        // Commit to DB and confirm property name is "الضباب" and unit is "شقة 1" with electricity meter
        repo.commitImport(newBatch(snapshot), preview)
        val props = db.propertyDao().getAllPropertiesOnce()
        assertEquals(1, props.size)
        assertEquals("الضباب", props.single().name)
        val units = db.unitDao().getAllUnitsOnce()
        assertEquals(1, units.size)
        assertEquals("شقة 1", units.single().unitNumber)
        val tenant = db.tenantDao().getAllTenantsOnce().single()
        assertEquals("سعد الحربي", tenant.fullName)
        assertEquals("EL-554433", tenant.electricityMeterNumber)
    }

    @Test
    fun `3 - multi unit building never inherits unit across unrelated notes or tasks`() {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-BLD", "عمارة العليا"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-U1",
                            listId = "L-BLD",
                            title = "شقة 101 - إيجار 2000 ريال",
                            bodyContent = "المستأجر: خالد علي 0551112233"
                        ),
                        MsTodoTask(
                            id = "T-NOTE-NOUNIT",
                            listId = "L-BLD",
                            title = "ملاحظة عامة: موعد صيانة المصعد",
                            bodyContent = "متابعة شركة المصاعد الأسبوع القادم"
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val group = preview.propertyGroups.single()
        assertFalse(group.listContext!!.isSingleUnitList)
        assertTrue(group.items[1].unitNumbers.isEmpty())
        assertFalse(group.items[1].inheritedUnitFromList)
    }

    @Test
    fun `4_and_5_and_11 - all five temporal states, completedDateTime separation from dueDateTime and payment proof, and undated tasks preserved`() = runBlocking {
        val refToday = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse("2026-05-15")!!.time

        val completedScheduled = MsToDoContextualAggregator.classifyTaskTemporalStatus(
            isCompleted = true,
            dueDateIso = "2026-05-01",
            dueDateMillis = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse("2026-05-01")!!.time,
            isExplicitlyOverdue = false,
            referenceTodayMillis = refToday
        )
        val overdueUnpaid = MsToDoContextualAggregator.classifyTaskTemporalStatus(
            isCompleted = false,
            dueDateIso = "2026-05-01",
            dueDateMillis = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse("2026-05-01")!!.time,
            isExplicitlyOverdue = false,
            referenceTodayMillis = refToday
        )
        val upcoming = MsToDoContextualAggregator.classifyTaskTemporalStatus(
            isCompleted = false,
            dueDateIso = "2026-06-01",
            dueDateMillis = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse("2026-06-01")!!.time,
            isExplicitlyOverdue = false,
            referenceTodayMillis = refToday
        )
        val completedGeneral = MsToDoContextualAggregator.classifyTaskTemporalStatus(
            isCompleted = true,
            dueDateIso = "",
            dueDateMillis = null,
            isExplicitlyOverdue = false,
            referenceTodayMillis = refToday
        )
        val openNote = MsToDoContextualAggregator.classifyTaskTemporalStatus(
            isCompleted = false,
            dueDateIso = "",
            dueDateMillis = null,
            isExplicitlyOverdue = false,
            referenceTodayMillis = refToday
        )

        assertEquals(TaskTemporalStatus.COMPLETED_WITH_DUE_DATE, completedScheduled)
        assertEquals(TaskTemporalStatus.OVERDUE_UNPAID, overdueUnpaid)
        assertEquals(TaskTemporalStatus.UPCOMING, upcoming)
        assertEquals(TaskTemporalStatus.COMPLETED_GENERAL, completedGeneral)
        assertEquals(TaskTemporalStatus.OPEN_NOTE_OR_FOLLOWUP, openNote)

        // End-to-end check: completing a task with completedDateTime WITHOUT payment proof NEVER produces PAID payment!
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-PAY", "شقة 2 النرجس"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-COMP-NOPROOF",
                            listId = "L-PAY",
                            title = "دفعة إيجار مارس 3000 ريال",
                            bodyContent = "المستأجر: ناصر السبيعي 0509988776\nملاحظة: متابعة التحصيل",
                            status = "completed",
                            dueDateIso = "2026-03-01T00:00:00",
                            completedDateTimeIso = "2026-03-04T11:15:00"
                        ),
                        MsTodoTask(
                            id = "T-OVERDUE",
                            listId = "L-PAY",
                            title = "دفعة إيجار أبريل متأخرة 3000 ريال - غير مسدد",
                            bodyContent = "المستأجر: ناصر السبيعي 0509988776",
                            status = "notStarted",
                            dueDateIso = "2026-04-01T00:00:00"
                        ),
                        MsTodoTask(
                            id = "T-UNDATED",
                            listId = "L-PAY",
                            title = "ملاحظة: فحص مكيف الصالة",
                            bodyContent = "بدون تاريخ استحقاق",
                            status = "notStarted"
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val group = preview.propertyGroups.single()

        val firstItem = group.items[0]
        assertTrue(firstItem.isTaskCompleted)
        assertEquals("2026-03-01T00:00:00", firstItem.dueDateIso)
        assertEquals("2026-03-04T11:15:00", firstItem.completedDateTimeIso)
        assertFalse(firstItem.hasExplicitPaymentProof)
        assertEquals(TaskTemporalStatus.COMPLETED_WITH_DUE_DATE, firstItem.temporalStatus)

        val secondItem = group.items[1]
        assertFalse(secondItem.hasExplicitPaymentProof) // "غير مسدد" MUST NOT trigger payment proof!
        assertEquals(TaskTemporalStatus.OVERDUE_UNPAID, secondItem.temporalStatus)

        val thirdItem = group.items[2]
        assertEquals(TaskTemporalStatus.OPEN_NOTE_OR_FOLLOWUP, thirdItem.temporalStatus)
        assertEquals(3, preview.tasksCountAudit.totalTasks) // undated task never dropped!

        repo.commitImport(newBatch(snapshot), preview)
        val payments = db.paymentDao().getAllPaymentsOnce()
        // Completed without proof MUST NOT become PaymentStatus.PAID with paidDateMillis!
        assertTrue(payments.none { it.statusEnum == PaymentStatus.PAID })
        assertTrue(payments.all { it.paidDateMillis == null })
    }

    @Test
    fun `6_and_8 - quarterly recurrence cycle analysis separates cycles and stopping recurrence never implies eviction`() {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-REC", "شقة 4 الروضة"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-Q1",
                            listId = "L-REC",
                            title = "إيجار ربع سنوي 6000 ريال - سامي الحربي",
                            bodyContent = "المستأجر: سامي الحربي 0552233445\nتم السداد بتحويل بنكي",
                            status = "completed",
                            dueDateIso = "2025-01-01",
                            completedDateTimeIso = "2025-01-02T10:00:00",
                            recurrencePatternType = "absoluteMonthly",
                            recurrenceInterval = 3,
                            recurrenceRangeType = "endDate",
                            recurrenceStartDate = "2025-01-01",
                            recurrenceEndDate = "2025-10-01"
                        ),
                        MsTodoTask(
                            id = "T-Q1-CANCELLED",
                            listId = "L-REC",
                            title = "ملغاة - إيجار ربع سنوي 6000 ريال - سامي الحربي",
                            bodyContent = "تم إلغاء المهمة المكررة",
                            status = "notStarted",
                            dueDateIso = "2025-04-01"
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val q1 = preview.propertyGroups.single().items[0]
        val cancelled = preview.propertyGroups.single().items[1]

        assertNotNull(q1.recurrenceAnalysis)
        assertEquals("absoluteMonthly", q1.recurrenceAnalysis!!.patternType)
        assertEquals(3, q1.recurrenceAnalysis!!.interval)
        assertEquals("2025-01-01", q1.recurrenceAnalysis!!.startDateIso)
        assertEquals("2025-10-01", q1.recurrenceAnalysis!!.endDateIso)
        assertEquals(4, q1.recurrenceAnalysis!!.expectedOccurrencesCount) // Jan, Apr, Jul, Oct
        assertEquals(1, q1.recurrenceAnalysis!!.completedWithProofCount)
        assertTrue(q1.recurrenceAnalysis!!.stopDoesNotImplyEviction)
        assertFalse(q1.evictionConfirmed)

        assertEquals(TaskLifecycleState.CANCELLED, cancelled.lifecycleState)
        assertEquals(1, preview.tasksCountAudit.cancelledCount)
        assertTrue(preview.tasksCountAudit.isBalanced)
    }

    @Test
    fun `7_and_8 - former tenant vs current tenant preserves both without overwriting occupied status or duplicating unit`() = runBlocking {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-TEN", "شقة 5 الملقا"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-CURR",
                            listId = "L-TEN",
                            title = "المستأجر الحالي: عبد الله الدوسري - إيجار 2800 ريال",
                            bodyContent = "المستأجر الحالي: عبد الله الدوسري 0503334445\nعقد ساري حتى 2027-01-01"
                        ),
                        MsTodoTask(
                            id = "T-FORMER",
                            listId = "L-TEN",
                            title = "المستأجر السابق: طارق الزهراني - مديونية سابقة",
                            bodyContent = "المستأجر السابق: طارق الزهراني 0558889990\nمديونية: 1200 ريال متبقية في الذمة\nغادر سابقاً"
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val summary = preview.contextualUnitSummaries.single()
        assertEquals(1, summary.currentTenants.size)
        assertEquals("عبد الله الدوسري", summary.currentTenants.single().person.fullName)
        assertEquals(TenantTenureStatus.CURRENT_TENANT, summary.currentTenants.single().person.tenureStatus)

        assertEquals(1, summary.formerTenants.size)
        assertEquals("طارق الزهراني", summary.formerTenants.single().person.fullName)
        assertEquals(TenantTenureStatus.FORMER_TENANT, summary.formerTenants.single().person.tenureStatus)
        assertTrue(summary.hasActiveDebtOrArrears)

        // Persist and confirm: 1 property, 1 unit (OCCUPIED!), current tenant active, former tenant preserved as inactive!
        repo.commitImport(newBatch(snapshot), preview)
        val units = db.unitDao().getAllUnitsOnce()
        assertEquals(1, units.size)
        assertEquals(UnitStatus.OCCUPIED, units.single().statusEnum)

        val tenants = db.tenantDao().getAllTenantsOnce()
        val currentDb = tenants.find { it.fullName.contains("عبد الله") }
        val formerDb = tenants.find { it.fullName.contains("طارق") }
        assertNotNull(currentDb)
        assertTrue(currentDb!!.isActive)
        assertNotNull(formerDb)
        assertFalse(formerDb!!.isActive)
    }

    @Test
    fun `9_and_10_and_12 - utilities and financial obligations extracted from notes and DOCX TXT and JSON attachments with source attribution and proof checks`() = runBlocking {
        val docxBytes = buildDocxBytes(
            paragraphs = listOf(
                "ملحق عقد شقة 7",
                "بداية العقد: 2026-01-01",
                "نهاية العقد: 2027-01-01",
                "رقم حساب المياه: W-ACC-778899",
                "رقم عداد المياه: WM-445566",
                "رقم المشترك: SUB-990011"
            ),
            tableRows = listOf(
                listOf("التأمين", "", "3000 ريال"),
                listOf("رسوم إلغاء مبكر", "1500 ريال", "غير مسدد")
            )
        )

        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-OBL", "شقة 7 النخيل"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-MAIN",
                            listId = "L-OBL",
                            title = "عقد الإيجار - ماجد التميمي - إيجار 3000 ريال",
                            bodyContent = """
                                المستأجر: ماجد التميمي 0507766554
                                رقم حساب الكهرباء: 3009988776
                                رقم عداد الكهرباء: EL-112233
                                عمولة سعي: 1000 ريال
                                طريقة الدفع: تحويل بنكي كل 3 أشهر
                                رقم مجهول دون وصف:
                                55443322
                            """.trimIndent(),
                            attachments = listOf(
                                MsTaskAttachment(
                                    id = "ATT-DOCX",
                                    name = "lease_appendix.docx",
                                    contentType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    size = docxBytes.size.toLong(),
                                    contentBytesBase64 = Base64.encodeToString(docxBytes, Base64.NO_WRAP)
                                ),
                                MsTaskAttachment(
                                    id = "ATT-IMG",
                                    name = "meter_photo.jpg",
                                    contentType = "image/jpeg",
                                    size = 64,
                                    contentBytesBase64 = Base64.encodeToString(
                                        byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()),
                                        Base64.NO_WRAP
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val item = preview.propertyGroups.single().items.single()
        val unitSummary = preview.contextualUnitSummaries.single()

        // Disambiguated utility fields across task body + DOCX attachment text
        assertEquals("3009988776", unitSummary.utilities.first { it.fieldType == UtilityFieldType.ELECTRICITY_ACCOUNT }.value)
        assertEquals("EL-112233", unitSummary.utilities.first { it.fieldType == UtilityFieldType.ELECTRICITY_METER }.value)
        assertEquals("W-ACC-778899", unitSummary.utilities.first { it.fieldType == UtilityFieldType.WATER_ACCOUNT }.value)
        assertEquals("WM-445566", unitSummary.utilities.first { it.fieldType == UtilityFieldType.WATER_METER }.value)
        assertEquals("SUB-990011", unitSummary.utilities.first { it.fieldType == UtilityFieldType.SUBSCRIBER_NUMBER }.value)

        // Source attribution points directly to lease_appendix.docx
        assertTrue(unitSummary.utilities.any { it.sourceLabel.contains("lease_appendix.docx") })
        assertEquals("2026-01-01", unitSummary.contractStartDateIso)
        assertEquals("2027-01-01", unitSummary.contractEndDateIso)

        // Financial obligations extracted WITHOUT marking unpaid brokerage / deposit / cancellation fee as PAID!
        val deposit = unitSummary.obligations.first { it.kind == FinancialObligationKind.SECURITY_DEPOSIT }
        assertEquals(3000.0, deposit.amount ?: 0.0, 0.01)
        assertFalse(deposit.isPaid)
        assertTrue(deposit.sourceLabel.contains("lease_appendix.docx"))
        assertTrue(deposit.rawSnippet.contains("التأمين"))

        val brokerage = unitSummary.obligations.first { it.kind == FinancialObligationKind.BROKERAGE }
        assertEquals(1000.0, brokerage.amount ?: 0.0, 0.01)
        assertFalse(brokerage.isPaid)

        val cancelFee = unitSummary.obligations.first { it.kind == FinancialObligationKind.EARLY_CANCELLATION }
        assertEquals(1500.0, cancelFee.amount ?: 0.0, 0.01)
        assertFalse(cancelFee.isPaid)
        assertFalse(cancelFee.hasExplicitPaymentProof)
        assertTrue(cancelFee.rawSnippet.contains("غير مسدد"))
        assertTrue(cancelFee.sourceLabel.contains("lease_appendix.docx"))

        val payTerms = unitSummary.obligations.first { it.kind == FinancialObligationKind.PAYMENT_METHOD_TERMS }
        assertTrue(payTerms.description.contains("تحويل بنكي"))

        // Bare number 55443322 NEVER turned into a phone or meter -> isolated in reviewQueue!
        assertFalse(unitSummary.utilities.any { it.value == "55443322" })
        assertFalse(item.people.any { it.primaryPhone.contains("55443322") })
        assertTrue(preview.reviewQueue.any { it.rawValue == "55443322" })

        // Image attachment queued as OCR-pending in reviewQueue (no OCR fabricated)
        assertTrue(preview.reviewQueue.any { it.rawValue == "meter_photo.jpg" })
    }

    @Test
    fun `13_and_14 - ActiveTasksCountAudit reconciles totals and conflicting rents enter review queue`() {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-MIX", "عمارة البستان"),
                    tasks = listOf(
                        MsTodoTask("T1", "L-MIX", "شقة 1 - إيجار 2000 ريال", "المستأجر: علي 0501111111\nتم السداد", status = "completed", dueDateIso = "2026-02-01", completedDateTimeIso = "2026-02-02"),
                        MsTodoTask("T2", "L-MIX", "شقة 1 - إيجار 2500 ريال", "المستأجر: علي 0501111111", status = "notStarted", dueDateIso = "2026-03-01"),
                        MsTodoTask("T3", "L-MIX", "شقة 2 - إيجار 3000 ريال", "المستأجر: بدر 0502222222", status = "notStarted", dueDateIso = "2099-01-01"),
                        MsTodoTask("T4", "L-MIX", "تبديل قفل البوابة", "بدون موعد", status = "completed"),
                        MsTodoTask("T5", "L-MIX", "ملاحظة: متابعة دهان الدرج", "متابعة عامة", status = "notStarted"),
                        MsTodoTask("T6", "L-MIX", "ملغاة: شقة 3", "تم إلغاء المهمة", status = "notStarted")
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val audit = preview.tasksCountAudit

        assertEquals(6, audit.totalTasks)
        assertEquals(audit.totalTasks, audit.completedTasks + audit.incompleteTasks)
        assertEquals(audit.totalTasks, audit.tasksWithDueDate + audit.tasksWithoutDueDate)
        assertEquals(audit.totalTasks, audit.auditPartitionSum)
        assertTrue(audit.isBalanced)
        assertEquals(1, audit.completedWithDueDateCount)
        assertEquals(1, audit.overdueUnpaidCount)
        assertEquals(1, audit.upcomingCount)
        assertEquals(1, audit.completedGeneralCount)
        assertEquals(1, audit.openNotesOrFollowUpsCount)
        assertEquals(1, audit.cancelledCount)

        // Conflicting rent (2000 vs 2500) for شقة 1 isolated into reviewQueue
        assertTrue(preview.reviewQueue.any { it.unitLabel == "شقة 1" && it.reasonAr.contains("تعارض") })
    }

    @Test
    fun `15_and_16 - idempotent re-import creates zero duplicates and protects manual edits`() = runBlocking {
        val snapshot1 = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-IDEM", "شقة 9 الصحافة"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-IDEM",
                            listId = "L-IDEM",
                            title = "عقد شقة 9 - إيجار 2200 ريال - ياسر الحربي",
                            bodyContent = "المستأجر: ياسر الحربي 0504455667\nعداد الكهرباء: EL-9090"
                        )
                    )
                )
            )
        )

        val preview1 = MicrosoftToDoParser.parseSnapshot(snapshot1)
        val report1 = repo.commitImport(newBatch(snapshot1), preview1)
        assertEquals(1, report1.importedProperties)
        assertEquals(1, report1.importedUnits)

        // Re-import identical snapshot
        val logs = db.importBatchDao().getAllLogsOnce()
        val preview2 = MicrosoftToDoParser.parseSnapshot(
            snapshot = snapshot1,
            existingProperties = db.propertyDao().getAllPropertiesOnce(),
            existingUnits = db.unitDao().getAllUnitsOnce(),
            existingTenants = db.tenantDao().getAllTenantsOnce(),
            existingLeaseGroups = db.leaseGroupDao().getAllLeaseGroupsOnce(),
            existingImportLogs = logs
        )
        assertEquals(SyncItemAction.SKIP_UNCHANGED_DUPLICATE, preview2.propertyGroups.single().items.single().syncAction)
        val report2 = repo.commitImport(newBatch(snapshot1), preview2)
        assertEquals(0, report2.importedProperties)
        assertEquals(0, report2.importedUnits)
        assertEquals(1, db.unitDao().getAllUnitsOnce().size)

        // Manually edit unit & lease group, then change remote task -> KEEP_LOCAL_SKIP_UPDATE protects manual edits!
        val unitEdited = db.unitDao().getAllUnitsOnce().single().copy(rentAmount = 3333.0, isManuallyEdited = true)
        db.unitDao().updateUnit(unitEdited)

        val snapshotModified = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-IDEM", "شقة 9 الصحافة"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-IDEM",
                            listId = "L-IDEM",
                            title = "عقد شقة 9 - إيجار 2400 ريال - ياسر الحربي",
                            bodyContent = "المستأجر: ياسر الحربي 0504455667\nعداد الكهرباء: EL-9090"
                        )
                    )
                )
            )
        )
        val preview3 = MicrosoftToDoParser.parseSnapshot(
            snapshot = snapshotModified,
            existingProperties = db.propertyDao().getAllPropertiesOnce(),
            existingUnits = db.unitDao().getAllUnitsOnce(),
            existingTenants = db.tenantDao().getAllTenantsOnce(),
            existingLeaseGroups = db.leaseGroupDao().getAllLeaseGroupsOnce(),
            existingImportLogs = db.importBatchDao().getAllLogsOnce()
        )
        val modifiedTask = preview3.propertyGroups.single().items.single()
        assertTrue(modifiedTask.isLocalManuallyEditedConflict)
        assertEquals(SyncItemAction.KEEP_LOCAL_SKIP_UPDATE, modifiedTask.syncAction)
        repo.commitImport(newBatch(snapshotModified), preview3)
        assertEquals(3333.0, db.unitDao().getAllUnitsOnce().single().rentAmount, 0.01)
    }

    @Test
    fun `17 - DOCX extraction preserves empty middle and leading table cells to maintain column order`() {
        val docxBytes = buildDocxBytes(
            paragraphs = listOf("جدول البيانات"),
            tableRows = listOf(
                listOf("البند", "الحالة", "المبلغ"),
                listOf("التأمين", "", "مسترد"),
                listOf("", "EL-554433", ""),
                listOf("", "", "")
            )
        )
        val res = AttachmentTextExtractor.extractFromBytes(
            bytes = docxBytes,
            fileName = "columns.docx",
            declaredMimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
        assertEquals(AttachmentActualFormat.DOCX, res.actualFormat)
        assertEquals(AttachmentExtractionStatus.EXTRACTED, res.status)
        val lines = res.extractedText.lines()
        assertTrue("Expected empty middle cell preserved: $lines", lines.any { it == "التأمين |  | مسترد" })
        assertTrue("Expected leading empty cell preserved: $lines", lines.any { it == " | EL-554433" })
        assertFalse("All-empty rows should be omitted", lines.any { it == " |  | " })
    }

    @Test
    fun `preview UI displays contextual summary, task audit card, and review queue section`() {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-UI", "شقة 3 العليا"),
                    tasks = listOf(
                        MsTodoTask("T-UI-1", "L-UI", "إيجار شهري 2600 ريال", "المستأجر: سامي 0503344556\n55667788")
                    )
                )
            )
        )
        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)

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
                        onSetListClassification = { _, _ -> },
                        onSetPropertyConflictChoice = { _, _ -> },
                        onToggleTaskIncluded = { _, _, _ -> },
                        onUpdateTaskRecordKind = { _, _, _ -> },
                        onUpdateTaskSyncAction = { _, _, _ -> },
                        onUpdateTaskRentAndCycle = { _, _, _, _, _ -> },
                        onUpdatePersonRole = { _, _, _, _ -> },
                        onStartImport = {},
                        onResetToStart = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ms_todo_tasks_audit_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_contextual_unit_summary").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_review_queue_section").assertIsDisplayed()
        composeTestRule.onNodeWithText("بيانات تحتاج مراجعة", substring = true).assertIsDisplayed()
    }

    @Test
    fun `fix1 - single unit list distinguishes explicit mismatched unit from inherited unit`() {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-DABAB-CONF", "شقة 1 الضباب"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-INHERIT",
                            listId = "L-DABAB-CONF",
                            title = "إيجار شهري 2500 ريال - سعد الحربي",
                            bodyContent = "المستأجر: سعد الحربي 0501112233"
                        ),
                        MsTodoTask(
                            id = "T-EXPLICIT-OTHER",
                            listId = "L-DABAB-CONF",
                            title = "شقة 2 - إيجار شهري 2900 ريال",
                            bodyContent = "المستأجر: بدر القحطاني 0551234567"
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val group = preview.propertyGroups.single()

        val inheritedItem = group.items[0]
        assertEquals(listOf("شقة 1"), inheritedItem.unitNumbers)
        assertTrue(inheritedItem.inheritedUnitFromList)

        val explicitMismatchItem = group.items[1]
        assertEquals(listOf("شقة 2"), explicitMismatchItem.unitNumbers)
        assertFalse(explicitMismatchItem.inheritedUnitFromList)
        assertTrue(preview.reviewQueue.any { it.sourceTaskId == "T-EXPLICIT-OTHER" && it.reasonAr.contains("تعارض وحدة") })
    }

    @Test
    fun `fix2 - person deduplication merges title and body variants with phone while keeping distinct similar names separate`() {
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-PPL", "شقة 8 الياسمين"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-TITLE-BODY",
                            listId = "L-PPL",
                            title = "المستأجر الحالي: عبدالله الدوسري - إيجار 2800 ريال",
                            bodyContent = """
                                المستأجر الحالي: عبد الله الدوسري 0503334445
                                المالك: فهد السالم 0550001122
                                ساكن: محمد علي 0501112223
                                ساكن: محمد علي 0554445556
                            """.trimIndent()
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val item = preview.propertyGroups.single().items.single()
        val summary = preview.contextualUnitSummaries.single()

        assertEquals(1, summary.currentTenants.size)
        assertEquals("0503334445", summary.currentTenants.single().person.primaryPhone)
        assertFalse(summary.currentTenants.single().person.fullName.contains("2800"))
        assertEquals(TenantTenureStatus.CURRENT_TENANT, summary.currentTenants.single().person.tenureStatus)

        assertEquals(1, summary.associatedRoles.size)
        assertEquals("فهد السالم", summary.associatedRoles.single().person.fullName)

        // Two different residents named "محمد علي" with distinct phones MUST NOT be merged
        val mohammeds = item.people.filter { it.fullName == "محمد علي" }
        assertEquals(2, mohammeds.size)
        assertEquals(setOf("0501112223", "0554445556"), mohammeds.map { it.primaryPhone }.toSet())
    }

    @Test
    fun `fix3 - pipe delimited financial obligations from DOCX and notes keep categories unpaid status and source`() {
        val docxBytes = buildDocxBytes(
            paragraphs = listOf("جدول الالتزامات المالية"),
            tableRows = listOf(
                listOf("رسوم إلغاء مبكر", "1500 ريال", "غير مسدد"),
                listOf("التأمين", "3000 ريال"),
                listOf("السعي", "500 ريال"),
                listOf("مديونية", "2000 ريال")
            )
        )

        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList("L-TBL", "شقة 10 حطين"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-TBL",
                            listId = "L-TBL",
                            title = "تفاصيل التعاقد - إيجار 4000 ريال",
                            bodyContent = "المستأجر: فهد العتيبي 0509988112",
                            attachments = listOf(
                                MsTaskAttachment(
                                    id = "ATT-TBL",
                                    name = "obligations_table.docx",
                                    contentType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    size = docxBytes.size.toLong(),
                                    contentBytesBase64 = Base64.encodeToString(docxBytes, Base64.NO_WRAP)
                                )
                            )
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val obligations = preview.contextualUnitSummaries.single().obligations

        val cancel = obligations.first { it.kind == FinancialObligationKind.EARLY_CANCELLATION }
        assertEquals(1500.0, cancel.amount ?: 0.0, 0.01)
        assertFalse(cancel.isPaid)
        assertFalse(cancel.hasExplicitPaymentProof)
        assertTrue(cancel.rawSnippet.contains("رسوم إلغاء مبكر | 1500 ريال | غير مسدد"))
        assertTrue(cancel.sourceLabel.contains("obligations_table.docx"))

        val deposit = obligations.first { it.kind == FinancialObligationKind.SECURITY_DEPOSIT }
        assertEquals(3000.0, deposit.amount ?: 0.0, 0.01)
        assertFalse(deposit.isPaid)
        assertTrue(deposit.rawSnippet.contains("التأمين | 3000 ريال"))

        val brokerage = obligations.first { it.kind == FinancialObligationKind.BROKERAGE }
        assertEquals(500.0, brokerage.amount ?: 0.0, 0.01)
        assertFalse(brokerage.isPaid)
        assertTrue(brokerage.rawSnippet.contains("السعي | 500 ريال"))

        val arrears = obligations.first { it.kind == FinancialObligationKind.DEBT_ARREARS }
        assertEquals(2000.0, arrears.amount ?: 0.0, 0.01)
        assertFalse(arrears.isPaid)
        assertTrue(arrears.rawSnippet.contains("مديونية | 2000 ريال"))
    }

    private fun buildDocxBytes(
        paragraphs: List<String>,
        tableRows: List<List<String>>
    ): ByteArray {
        val docXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
            paragraphs.forEach { p ->
                append("""<w:p><w:r><w:t>${escapeXml(p)}</w:t></w:r></w:p>""")
            }
            if (tableRows.isNotEmpty()) {
                append("""<w:tbl>""")
                tableRows.forEach { row ->
                    append("""<w:tr>""")
                    row.forEach { cell ->
                        append("""<w:tc><w:p><w:r><w:t>${escapeXml(cell)}</w:t></w:r></w:p></w:tc>""")
                    }
                    append("""</w:tr>""")
                }
                append("""</w:tbl>""")
            }
            append("""</w:body></w:document>""")
        }
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("[Content_Types].xml"))
            zos.write("""<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"></Types>""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
