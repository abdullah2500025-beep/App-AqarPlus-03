package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionEventEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
import com.example.data.local.LegalEventType
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.data.local.computeLegalLinkedDuesSummary
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.ReportExporter
import kotlinx.coroutines.flow.first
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp", shadows = [ShadowTestPdfDocument::class])
class LegalActionsWorkflowRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repository: PropertyRepository

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        AppDatabase.resetInstanceForTest()
        db = AppDatabase.getInstance(context)
        settingsStore = SettingsDataStore(context)
        repository = PropertyRepository(context, db, settingsStore)
    }

    @After
    fun teardown() {
        db.close()
        AppDatabase.resetInstanceForTest()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun `multiple procedures per tenant timeline updates cascade delete and zero double debt`() = runBlocking {
        val now = System.currentTimeMillis()
        val propId = db.propertyDao().insertProperty(
            PropertyEntity(name = "برج العليا", location = "الرياض", propertyType = PropertyType.APARTMENT_BUILDING.name)
        )
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "202", floor = "الثاني", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "عبدالله المطيري",
                primaryPhone = "0551112233",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = now - 90L * 86_400_000L,
                leaseEndMillis = now + 275L * 86_400_000L,
                rentAmount = 3000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                ejarContractNumber = "EJ-9901"
            )
        )
        val overduePaymentId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-L-1",
                tenantId = tenantId,
                tenantNameSnapshot = "عبدالله المطيري",
                propertyId = propId,
                propertyNameSnapshot = "برج العليا",
                unitId = unitId,
                unitNumberSnapshot = "202",
                category = PaymentCategory.RENT.name,
                amount = 3000.0,
                dueDateMillis = now - 30L * 86_400_000L,
                status = PaymentStatus.OVERDUE.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name
            )
        )
        val instId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-L-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                periodIndex = 1,
                dueDateIso = "2026-10-01",
                dueDateMillis = now - 30L * 86_400_000L,
                periodStartMillis = now - 60L * 86_400_000L,
                periodEndMillis = now - 30L * 86_400_000L,
                expectedHalalas = 300_000L,
                collectedHalalas = 100_000L,
                status = "PARTIALLY_PAID",
                legacyPaymentId = overduePaymentId
            )
        )

        val action1Id = repository.saveLegalAction(
            action = LegalActionEntity(
                tenantId = tenantId,
                unitId = unitId,
                actionType = LegalActionType.WARNING_NOTICE.name,
                title = "إنذار رسمي بسداد متأخرات",
                caseOrRequestNumber = "WARN-101",
                authorityName = "منصة إيجار",
                financialPeriodLabel = "إيجار شهر أكتوبر",
                claimedAmount = 3000.0,
                linkedInstallmentIdsJoined = instId.toString(),
                linkedPaymentIdsJoined = overduePaymentId.toString(),
                status = LegalActionStatus.NOTICE_SENT.name
            ),
            languageCode = "ar"
        )
        val action2Id = repository.saveLegalAction(
            action = LegalActionEntity(
                tenantId = tenantId,
                unitId = unitId,
                actionType = LegalActionType.ENFORCEMENT_REQUEST.name,
                title = "طلب تنفيذ سند إيجاري",
                caseOrRequestNumber = "ENF-46200",
                authorityName = "محكمة التنفيذ",
                financialPeriodLabel = "إيجار شهر أكتوبر - نوفمبر",
                claimedAmount = 6000.0,
                status = LegalActionStatus.SUBMITTED.name
            ),
            languageCode = "ar"
        )

        val allActions = repository.getLegalActionsOnce()
        assertEquals(2, allActions.size)
        val saved1 = allActions.first { it.id == action1Id }
        assertEquals("EJ-9901", saved1.ejarContractNumberSnapshot)
        assertEquals("202", saved1.unitNumberSnapshot)
        assertEquals("برج العليا", saved1.propertyNameSnapshot)

        // Auto-created CREATED events
        assertEquals(1, db.legalActionEventDao().getEventsForActionOnce(action1Id).size)
        assertEquals(1, db.legalActionEventDao().getEventsForActionOnce(action2Id).size)

        // Add timeline stage event updating parent status to RESOLVED_CLOSED
        repository.addLegalActionTimelineEvent(
            event = LegalActionEventEntity(
                legalActionId = action1Id,
                tenantId = tenantId,
                eventType = LegalEventType.SETTLEMENT_RECORDED.name,
                eventTitle = "تسوية وسداد المبلغ",
                stageStatus = LegalActionStatus.RESOLVED_CLOSED.name,
                resultSummary = "تم السداد وإغلاق الإنذار"
            ),
            updateParentStatus = true
        )
        val reloaded1 = db.legalActionDao().getByIdOnce(action1Id)!!
        assertEquals(LegalActionStatus.RESOLVED_CLOSED.name, reloaded1.status)
        assertNotNull(reloaded1.closedAtMillis)
        assertEquals(2, db.legalActionEventDao().getEventsForActionOnce(action1Id).size)

        // Linked dues live summary uses existing installment without duplicating legacyPaymentId
        val linkedSummary = computeLegalLinkedDuesSummary(
            action = reloaded1,
            allInstallments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            allPayments = db.paymentDao().getAllPaymentsOnce()
        )
        assertEquals(1, linkedSummary.linkedInstallmentsCount)
        assertEquals(3000.0, linkedSummary.totalLinkedOriginalAmount, 0.01)
        assertEquals(1000.0, linkedSummary.totalLinkedCollectedAmount, 0.01)
        assertEquals(2000.0, linkedSummary.totalLinkedRemainingAmount, 0.01)

        // Financial metrics MUST NOT double-count legalActions.claimedAmount (3000 + 6000)
        val vmStore = androidx.lifecycle.ViewModelStore()
        try {
            val vm = MainViewModel(app)
            @Suppress("DEPRECATION")
            val provider = androidx.lifecycle.ViewModelProvider(
                vmStore,
                object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = vm as T
                }
            )
            val managedVm = provider[MainViewModel::class.java]
            val uiState = managedVm.uiState.first { it.isReady && it.legalActions.size == 2 }
            assertEquals(3000.0, uiState.metrics.totalOverdue, 0.01)
            assertEquals(0.0, uiState.metrics.totalCollected, 0.01)
            assertEquals(3000.0, uiState.metrics.expectedTotalCollections, 0.01)
            assertEquals(100_000L, uiState.portfolioCollectionMetrics.totalCollectedHalalas)
            assertEquals(200_000L, uiState.portfolioCollectionMetrics.totalRemainingActiveHalalas)
        } finally {
            vmStore.clear()
        }

        // Deleting action2 cascades its timeline events without affecting payments/installments
        repository.deleteLegalAction(allActions.first { it.id == action2Id })
        assertEquals(1, repository.getLegalActionsOnce().size)
        assertTrue(db.legalActionEventDao().getEventsForActionOnce(action2Id).isEmpty())
        assertEquals(1, db.paymentDao().getAllPaymentsOnce().size)
    }

    @Test
    fun `backup json and zip roundtrip preserves legal actions events and local attachments`() = runBlocking {
        val docsDir = File(context.filesDir, "legal_docs").apply { mkdirs() }
        val evDir = File(context.filesDir, "legal_event_docs").apply { mkdirs() }
        val actionDoc = File(docsDir, "notice_proof.pdf").apply { writeText("%PDF-1.4\nnotice") }
        val eventDoc = File(evDir, "ruling.pdf").apply { writeText("%PDF-1.4\nruling") }

        val tenant = TenantEntity(
            id = 42L,
            fullName = "فهد الدوسري",
            primaryPhone = "0504445566",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_730_000_000_000L,
            rentAmount = 4000.0
        )
        val prop = PropertyEntity(id = 1L, name = "عمارة النخيل", location = "جدة")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", rentAmount = 4000.0, status = UnitStatus.OCCUPIED.name)
        val action = LegalActionEntity(
            id = 77L,
            tenantId = 42L,
            propertyId = 1L,
            unitId = 10L,
            actionType = LegalActionType.LAWSUIT.name,
            title = "دعوى مطالبة مالية",
            caseOrRequestNumber = "CASE-77",
            authorityName = "المحكمة العامة",
            financialPeriodLabel = "الربع الأول 2026",
            claimedAmount = 12000.0,
            status = LegalActionStatus.IN_PROGRESS.name,
            attachmentsJoined = "${actionDoc.absolutePath}|application/pdf"
        )
        val event = LegalActionEventEntity(
            id = 99L,
            legalActionId = 77L,
            tenantId = 42L,
            eventType = LegalEventType.HEARING_OR_SESSION.name,
            eventTitle = "جلسة المرافعة الأولى",
            stageStatus = LegalActionStatus.IN_PROGRESS.name,
            resultSummary = "تأجلت لتقديم المذكرة",
            attachmentsJoined = "${eventDoc.absolutePath}|application/pdf"
        )

        val snapshot = BackupSnapshot(
            exportedAtMillis = System.currentTimeMillis(),
            settings = CompanySettings(officeName = "مكتب اختبار"),
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            legalActions = listOf(action),
            legalActionEvents = listOf(event),
            sourceSchemaVersion = BackupManager.CURRENT_SCHEMA_VERSION,
            hasV8SchedulePayload = true
        )

        val zipOut = ByteArrayOutputStream()
        val exportResult = BackupManager.writeBackupArchive(zipOut, snapshot)
        assertEquals(2, exportResult.includedFilesCount)

        val restoreRoot = File(context.cacheDir, "legal_restore_test_${System.currentTimeMillis()}").apply { mkdirs() }
        val tempZip = File(restoreRoot, "backup.zip").apply { writeBytes(zipOut.toByteArray()) }
        val restored = BackupManager.readBackupArchiveFromFile(tempZip, restoreRoot)

        assertEquals(1, restored.legalActions.size)
        assertEquals(1, restored.legalActionEvents.size)
        val rAction = restored.legalActions.first()
        val rEvent = restored.legalActionEvents.first()
        assertEquals("CASE-77", rAction.caseOrRequestNumber)
        assertTrue(File(rAction.attachmentsList.first().first).exists())
        assertTrue(File(rEvent.attachmentsList.first().first).exists())

        // Restore through PropertyRepository and verify DB records match
        repository.restoreBackupSnapshot(restored)
        val dbActions = repository.getLegalActionsOnce()
        val dbEvents = repository.getLegalActionEventsOnce()
        assertEquals(1, dbActions.size)
        assertEquals(1, dbEvents.size)
        assertEquals(dbActions.first().id, dbEvents.first().legalActionId)
        assertEquals("جلسة المرافعة الأولى", dbEvents.first().eventTitle)
    }

    @Test
    fun `pdf and excel sheet 6 exports include legal procedures cleanly`() = runBlocking {
        val settings = CompanySettings(officeName = "مكتب النخبة", languageCode = "ar", currencySymbol = "ر.س")
        val prop = PropertyEntity(id = 1L, name = "برج السلام", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", rentAmount = 3000.0, status = UnitStatus.OCCUPIED.name)
        val tenant = TenantEntity(
            id = 20L,
            fullName = "خالد السعيد",
            primaryPhone = "0500001122",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_730_000_000_000L,
            rentAmount = 3000.0
        )
        val payment = PaymentEntity(
            id = 5L,
            receiptNumber = "REC-1",
            tenantId = 20L,
            tenantNameSnapshot = "خالد السعيد",
            propertyId = 1L,
            propertyNameSnapshot = "برج السلام",
            unitId = 10L,
            unitNumberSnapshot = "101",
            amount = 3000.0,
            dueDateMillis = System.currentTimeMillis(),
            status = PaymentStatus.OVERDUE.name
        )
        val legalAction = LegalActionEntity(
            id = 11L,
            tenantId = 20L,
            propertyId = 1L,
            unitId = 10L,
            ejarContractNumberSnapshot = "EJ-2026",
            unitNumberSnapshot = "101",
            propertyNameSnapshot = "برج السلام",
            actionType = LegalActionType.ENFORCEMENT_REQUEST.name,
            title = "طلب تنفيذ إيجاري",
            caseOrRequestNumber = "46119900",
            authorityName = "محكمة التنفيذ",
            financialPeriodLabel = "مارس 2026",
            claimedAmount = 3000.0,
            status = LegalActionStatus.ENFORCEMENT_ACTIVE.name
        )
        val legalEvent = LegalActionEventEntity(
            id = 22L,
            legalActionId = 11L,
            tenantId = 20L,
            eventType = LegalEventType.RULING_OR_DECISION.name,
            eventTitle = "صدور أمر تنفيذ",
            stageStatus = LegalActionStatus.ENFORCEMENT_ACTIVE.name,
            resultSummary = "قرار 46"
        )

        val legalPdf = ReportExporter.generateLegalActionsPdf(
            context = context,
            settings = settings,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            legalActions = listOf(legalAction),
            legalActionEvents = listOf(legalEvent),
            targetTenant = tenant
        )
        assertTrue(legalPdf.exists() && legalPdf.length() > 100L)

        val financialPdf = ReportExporter.generateFinancialReportPdf(
            context = context,
            settings = settings,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(payment),
            expenses = emptyList(),
            legalActions = listOf(legalAction)
        )
        assertTrue(financialPdf.exists() && financialPdf.length() > 100L)

        val excelFile = ReportExporter.generateExcelWorkbook(
            context = context,
            settings = settings,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(payment),
            expenses = emptyList(),
            legalActions = listOf(legalAction),
            legalActionEvents = listOf(legalEvent)
        )
        assertTrue(excelFile.exists() && excelFile.length() > 200L)

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(excelFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue("Expected Sheet 6 for Legal Procedures", entries.containsKey("xl/worksheets/sheet6.xml"))
        val sheet6Xml = String(entries["xl/worksheets/sheet6.xml"]!!, Charsets.UTF_8)
        val workbookXml = String(entries["xl/workbook.xml"]!!, Charsets.UTF_8)
        assertTrue(sheet6Xml.contains("46119900"))
        assertTrue(sheet6Xml.contains("طلب تنفيذ إيجاري"))
        assertTrue(workbookXml.contains("الإجراءات القانونية"))
    }

    @Test
    fun `compose tenant detail places legal actions tab immediately before actions and opens add procedure dialog`() {
        val prop = PropertyEntity(id = 1L, name = "برج السلام", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", rentAmount = 3000.0, status = UnitStatus.OCCUPIED.name)
        val tenant = TenantEntity(
            id = 20L,
            fullName = "خالد السعيد",
            primaryPhone = "0500001122",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_730_000_000_000L,
            rentAmount = 3000.0,
            ejarContractNumber = "EJ-2026"
        )
        val existingAction = LegalActionEntity(
            id = 11L,
            tenantId = 20L,
            propertyId = 1L,
            unitId = 10L,
            actionType = LegalActionType.WARNING_NOTICE.name,
            title = "إنذار أول بالإخلاء أو السداد",
            caseOrRequestNumber = "W-900",
            authorityName = "منصة إيجار",
            financialPeriodLabel = "أبريل 2026",
            claimedAmount = 3000.0,
            status = LegalActionStatus.NOTICE_SENT.name
        )
        val existingEvent = LegalActionEventEntity(
            id = 22L,
            legalActionId = 11L,
            tenantId = 20L,
            eventType = LegalEventType.CREATED.name,
            eventTitle = "فتح الإنذار",
            stageStatus = LegalActionStatus.NOTICE_SENT.name,
            resultSummary = "تم الإرسال"
        )
        var savedNewAction: LegalActionEntity? = null
        var legalReportExported = false

        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            legalActions = listOf(existingAction),
            legalActionEvents = listOf(existingEvent),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س"),
            metrics = DashboardMetrics(totalProperties = 1, totalUnits = 1, occupiedUnits = 1, activeTenantsCount = 1)
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                TenantDetailScreen(
                    tenantId = 20L,
                    uiState = state,
                    onCopyDocumentUri = { _, _, _ -> },
                    onUpdateTenant = {},
                    onEditTenant = {},
                    onRenewContract = { _, _, _ -> },
                    onVacateUnitWithReason = { _, _, _ -> },
                    onDeleteTenant = {},
                    onMarkPaymentPaid = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onAddPaymentForTenant = {},
                    onBack = {},
                    onSaveLegalAction = { act, _, _ -> savedNewAction = act }
                )
            }
        }

        // Verify LEGAL_ACTIONS tab is rendered strictly BEFORE ACTIONS tab in strip
        val legalNode = composeTestRule.onNodeWithTag("tenant_section_LEGAL_ACTIONS")
        val actionsNode = composeTestRule.onNodeWithTag("tenant_section_ACTIONS")
        legalNode.performScrollTo()
        actionsNode.performScrollTo()
        val barTags = composeTestRule.onNodeWithTag("tenant_sections_bar")
            .fetchSemanticsNode()
            .children
            .mapNotNull { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null } }
        val legalIdx = barTags.indexOf("tenant_section_LEGAL_ACTIONS")
        val actionsIdx = barTags.indexOf("tenant_section_ACTIONS")
        assertTrue("Expected LEGAL_ACTIONS immediately before ACTIONS in $barTags", legalIdx >= 0 && actionsIdx == legalIdx + 1)

        // Switch to LEGAL_ACTIONS tab and verify existing action & timeline are displayed
        legalNode.performClick()
        composeTestRule.waitForIdle()
        val lazyList = composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
        lazyList.performScrollToNode(hasTestTag("tenant_legal_summary_card"))
        composeTestRule.onNodeWithTag("tenant_legal_summary_card").assertIsDisplayed()
        lazyList.performScrollToNode(hasTestTag("legal_action_card_11"))
        composeTestRule.onNodeWithTag("legal_action_card_11").assertIsDisplayed()
        composeTestRule.onNodeWithTag("legal_event_item_22").performScrollTo().assertIsDisplayed()

        // Scroll back to header card and open Add Procedure Dialog
        lazyList.performScrollToNode(hasTestTag("tenant_legal_summary_card"))
        composeTestRule.onNodeWithTag("add_legal_action_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("legal_form_title_input").performScrollTo().performTextInput("طلب تنفيذ ثاني")
        composeTestRule.onNodeWithTag("legal_form_case_number_input").performScrollTo().performTextInput("469988")
        composeTestRule.onNodeWithTag("legal_form_claimed_amount_input").performScrollTo().performTextInput("4500")
        composeTestRule.onNodeWithTag("legal_form_save_button").performClick()
        composeTestRule.waitForIdle()

        val created = savedNewAction
        assertNotNull(created)
        assertEquals("طلب تنفيذ ثاني", created!!.title)
        assertEquals("469988", created.caseOrRequestNumber)
        assertEquals(4500.0, created.claimedAmount, 0.01)
    }

    @Test
    fun `compose reports screen shows legal summary card and triggers legal dossier pdf export`() {
        val prop = PropertyEntity(id = 1L, name = "برج السلام", location = "الرياض")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", rentAmount = 3000.0, status = UnitStatus.OCCUPIED.name)
        val tenant = TenantEntity(
            id = 20L,
            fullName = "خالد السعيد",
            primaryPhone = "0500001122",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = 1_700_000_000_000L,
            leaseEndMillis = 1_730_000_000_000L,
            rentAmount = 3000.0,
            ejarContractNumber = "EJ-2026"
        )
        val existingAction = LegalActionEntity(
            id = 11L,
            tenantId = 20L,
            propertyId = 1L,
            unitId = 10L,
            actionType = LegalActionType.WARNING_NOTICE.name,
            title = "إنذار أول بالإخلاء أو السداد",
            caseOrRequestNumber = "W-900",
            authorityName = "منصة إيجار",
            financialPeriodLabel = "أبريل 2026",
            claimedAmount = 3000.0,
            status = LegalActionStatus.NOTICE_SENT.name
        )
        var legalReportExported = false
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            legalActions = listOf(existingAction),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س"),
            metrics = DashboardMetrics(totalProperties = 1, totalUnits = 1, occupiedUnits = 1, activeTenantsCount = 1)
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ReportsScreen(
                    uiState = state,
                    onExportPdf = { _, _ -> },
                    onExportContractsPdf = { _, _ -> },
                    onExportExcel = {},
                    onExportLegalPdf = { _, _ -> legalReportExported = true }
                )
            }
        }
        val repList = composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
        repList.performScrollToNode(hasTestTag("reports_legal_summary_card"))
        composeTestRule.onNodeWithTag("reports_legal_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reports_topbar_export_share_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reports_export_legal_pdf").performScrollTo().performClick()
        assertTrue(legalReportExported)
    }
}
