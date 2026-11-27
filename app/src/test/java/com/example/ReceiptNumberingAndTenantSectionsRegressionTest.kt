package com.example

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
import com.example.data.local.Migration13To14Executor
import com.example.data.local.NumberFormatOption
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.RiyadhDate
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptTemplateType
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.components.receipts.ReceiptTemplatePreviewCard
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.ReportExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp", shadows = [ShadowTestPdfDocument::class])
class ReceiptNumberingAndTenantSectionsRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var settingsStore: SettingsDataStore
    private val openDbs = mutableListOf<AppDatabase>()
    private val dbNames = mutableListOf<String>()

    private fun dateMillis(y: Int, m: Int, d: Int): Long =
        RiyadhDate(y, m, d).toStartOfDayMillis() + 12 * 3_600_000L

    private fun createIsolatedRepo(prefix: String = "reg"): Pair<AppDatabase, PropertyRepository> {
        val dbName = "${prefix}_${System.nanoTime()}.db"
        dbNames.add(dbName)
        val db = Room.databaseBuilder(app, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        openDbs.add(db)
        Migration13To14Executor.installIntegrityTriggers(db.openHelper.writableDatabase)
        return db to PropertyRepository(app, db, settingsStore)
    }

    private fun baseSettings(docLang: String = "AR"): CompanySettings = CompanySettings(
        officeName = "مكتب النخبة العقارية",
        ownerName = "أحمد السبيعي",
        companyPhone = "0551234567",
        languageCode = "ar",
        currencyCode = "SAR",
        currencySymbol = "ر.س",
        numberFormatMode = NumberFormatOption.LATIN.key,
        receiptDocumentLanguage = docLang,
        receiptShowInstallmentNumber = true,
        receiptShowRemainingBalance = true
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        settingsStore = SettingsDataStore(app)
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
    }

    @After
    fun tearDown() {
        openDbs.forEach { runCatching { it.close() } }
        openDbs.clear()
        dbNames.forEach { runCatching { app.deleteDatabase(it) } }
        dbNames.clear()
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
    }

    @Test
    fun `receipt numbering never shows conflicting totals across all templates and handles partial overdue reversal`() = runBlocking {
        val (db, repo) = createIsolatedRepo("rec_unify")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الرواد", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "102", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "سعد القحطاني",
                primaryPhone = "0552233445",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                rentAmount = 3000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name
            )
        )
        val scheduleId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-2",
                planSequence = 2,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.QUARTERLY.name,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                baseAmountHalalas = 300_000L,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 1_200_000L
            )
        )

        val instIds = mutableListOf<Long>()
        val payIds = mutableListOf<Long>()
        for (i in 1..4) {
            val month = (i - 1) * 3 + 1
            val pId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-Q$i",
                    tenantId = tenantId,
                    tenantNameSnapshot = "سعد القحطاني",
                    propertyId = propId,
                    propertyNameSnapshot = "برج الرواد",
                    unitId = unitId,
                    unitNumberSnapshot = "102",
                    category = PaymentCategory.RENT.name,
                    amount = 3000.0,
                    dueDateMillis = dateMillis(2026, month, 1),
                    paidDateMillis = if (i == 1) dateMillis(2026, month, 1) else null,
                    status = if (i == 1) PaymentStatus.PAID.name else if (i == 2) PaymentStatus.OVERDUE.name else PaymentStatus.PENDING.name,
                    scheduleId = scheduleId,
                    // Intentionally seed stale/conflicting installmentCode "2/3" on payment 2 (reproducing 2/3 vs 2 من 4)
                    installmentCode = if (i == 2) "2/3" else "2/$i"
                )
            )
            payIds.add(pId)
            val iId = db.scheduledInstallmentDao().insertInstallment(
                ScheduledInstallmentEntity(
                    installmentKey = "INST-2-$i",
                    scheduleId = scheduleId,
                    scheduleKey = "SCH-2",
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    tenantNameSnapshot = "سعد القحطاني",
                    periodIndex = i,
                    dueDateIso = "2026-${month.toString().padStart(2, '0')}-01",
                    dueDateMillis = dateMillis(2026, month, 1),
                    periodStartMillis = dateMillis(2026, month, 1),
                    periodEndMillis = dateMillis(2026, month, 28),
                    expectedHalalas = 300_000L,
                    collectedHalalas = if (i == 1) 300_000L else 0L,
                    status = if (i == 1) InstallmentStatus.PAID.name else if (i == 2) InstallmentStatus.OVERDUE.name else InstallmentStatus.SCHEDULED.name,
                    approvalState = InstallmentApprovalState.CONFIRMED.name,
                    originType = InstallmentOriginType.NEW_SCHEDULE.name,
                    legacyPaymentId = pId
                )
            )
            instIds.add(iId)
            db.paymentDao().updatePayment(
                db.paymentDao().getAllPaymentsOnce().first { it.id == pId }.copy(installmentId = iId)
            )
        }

        // Ad-hoc fee payment must never get a contract payment sequence or inflate total
        val adhocId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "FEE-01",
                tenantId = tenantId,
                tenantNameSnapshot = "سعد القحطاني",
                propertyId = propId,
                propertyNameSnapshot = "برج الرواد",
                unitId = unitId,
                unitNumberSnapshot = "102",
                category = PaymentCategory.OTHER_FEE.name,
                amount = 250.0,
                dueDateMillis = dateMillis(2026, 4, 2),
                paidDateMillis = dateMillis(2026, 4, 2),
                status = PaymentStatus.PAID.name
            )
        )

        // Multiple partial collection transfers for installment #2 must NOT inflate total above 4
        val pay2Before = db.paymentDao().getAllPaymentsOnce().first { it.id == payIds[1] }
        val confirmResult = repo.confirmPaymentsUnified(
            sourcePayments = listOf(pay2Before),
            extraItems = emptyList(),
            isPartial = true,
            paidAmount = 1200.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            userNotes = "تحويل أول"
        )
        assertNotNull(confirmResult.createdDebt)
        val debtPay = confirmResult.createdDebt!!

        // Confirm second collection transaction directly on inst 2 to ensure multiple transactions don't increment total
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "EXTRA_TX_INST2",
                installmentId = instIds[1],
                installmentKey = "INST-2-2",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                receiptNumber = "REC-EXTRA",
                amountHalalas = 80_000L,
                paymentMethod = PaymentMethod.CASH.name,
                collectedAtMillis = dateMillis(2026, 4, 5),
                recordedAtMillis = dateMillis(2026, 4, 5),
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                allocatedAtMillis = dateMillis(2026, 4, 5),
                legacyPaymentId = debtPay.id
            )
        )

        val seqRes = PaymentSequenceResolver.resolve(
            payments = db.paymentDao().getAllPaymentsOnce(),
            schedules = db.paymentScheduleDao().getAllSchedulesOnce(),
            installments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        )

        val pay2Seq = seqRes.sequenceForPayment(confirmResult.paidReceipt.id)
        val debtSeq = seqRes.sequenceForPayment(debtPay.id)
        val overdueSeq = seqRes.sequenceForPayment(payIds[1])
        assertNotNull(pay2Seq)
        assertNotNull(debtSeq)
        assertNotNull(overdueSeq)
        assertEquals(2, pay2Seq!!.index)
        assertEquals(4, pay2Seq.total)
        assertEquals(2, debtSeq!!.index)
        assertEquals(4, debtSeq.total)
        assertEquals("", seqRes.sequenceForPayment(adhocId)?.installmentCode().orEmpty())

        // Verify all 3 templates build unified "دفعة رقم 2 من 4" without "2/3" or "قسط"
        val settingsAr = baseSettings("AR")
        val settingsEn = baseSettings("EN")
        for (tpl in ReceiptTemplateType.entries) {
            val docAr = ReceiptDocumentBuilder.build(
                payment = confirmResult.paidReceipt,
                settings = settingsAr,
                sequenceInfo = pay2Seq,
                linkedInstallment = db.scheduledInstallmentDao().getByIdOnce(instIds[1]),
                templateOverride = tpl,
                languageOverride = DocumentLanguage.ARABIC
            )
            assertEquals("دفعة رقم 2 من 4", docAr.installmentLabel)
            assertFalse("Receipt label must not contain conflicting 2/3", docAr.installmentLabel.contains("2/3"))
            assertFalse("Receipt label must not contain قسط", docAr.installmentLabel.contains("قسط"))

            val docEn = ReceiptDocumentBuilder.build(
                payment = debtPay,
                settings = settingsEn,
                sequenceInfo = debtSeq,
                templateOverride = tpl,
                languageOverride = DocumentLanguage.ENGLISH
            )
            assertEquals("Payment #2 of 4", docEn.installmentLabel)
            assertFalse(docEn.installmentLabel.contains("2/3"))

            val pdf = ReportExporter.generateSingleReceiptPdf(
                context = app,
                settings = settingsAr,
                payment = confirmResult.paidReceipt,
                sequenceInfo = pay2Seq,
                templateOverride = tpl,
                languageOverride = DocumentLanguage.ARABIC
            )
            assertTrue(pdf.exists() && pdf.length() > 100L)
            pdf.delete()
        }

        // Render all 3 Compose receipt template previews and verify unified label appears & no قسط / 2/3 appears
        composeRule.setContent {
            EmeraldEstateTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ReceiptTemplateType.entries.forEach { tpl ->
                        ReceiptTemplatePreviewCard(
                            data = ReceiptDocumentBuilder.build(
                                payment = confirmResult.paidReceipt,
                                settings = settingsAr,
                                sequenceInfo = pay2Seq,
                                templateOverride = tpl,
                                languageOverride = DocumentLanguage.ARABIC
                            )
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(3, composeRule.onAllNodesWithText("دفعة رقم 2 من 4").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasText("قسط", substring = true)).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasText("2/3", substring = true)).fetchSemanticsNodes().size)

        // Reverse/refund payment and verify schedule total remains 4 & sequence remains (2, 4)
        val reversal = repo.revertPaymentTransaction(
            payment = confirmResult.paidReceipt,
            reason = "استرداد تجريبي",
            languageCode = "ar"
        )
        assertTrue(reversal.wasPaid)
        val seqAfterReversal = PaymentSequenceResolver.resolve(
            payments = db.paymentDao().getAllPaymentsOnce(),
            schedules = db.paymentScheduleDao().getAllSchedulesOnce(),
            installments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        )
        val revSeq = seqAfterReversal.sequenceForPayment(confirmResult.paidReceipt.id)
        assertNotNull(revSeq)
        assertEquals(2, revSeq!!.index)
        assertEquals(4, revSeq.total)
    }

    @Test
    fun `tenant detail screen renders all 5 secondary sections and supports section interactions`() {
        val now = dateMillis(2026, 4, 10)
        val prop = PropertyEntity(id = 1L, name = "مجمع الياسمين", location = "جدة")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "A-101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2500.0)
        val dummyFile = File(app.cacheDir, "tenant_extra_doc.pdf").apply { writeText("%PDF-1.4\ndummy") }

        val tenant = TenantEntity(
            id = 20L,
            fullName = "ماجد الحربي",
            primaryPhone = "0559988776",
            propertyId = 1L,
            unitId = 10L,
            leaseStartMillis = dateMillis(2026, 1, 1),
            leaseEndMillis = dateMillis(2026, 12, 31),
            rentAmount = 2500.0,
            paymentCycle = PaymentCycle.QUARTERLY.name,
            notes = "ملاحظة اختبارية",
            extraDocumentsJoined = "${dummyFile.absolutePath}|application/pdf",
            isActive = true
        )
        val schedule = PaymentScheduleEntity(
            id = 5L,
            scheduleKey = "SCH-5",
            planSequence = 5,
            tenantId = 20L,
            propertyId = 1L,
            unitId = 10L,
            cycle = PaymentCycle.QUARTERLY.name,
            leaseStartMillis = dateMillis(2026, 1, 1),
            leaseEndMillis = dateMillis(2026, 12, 31),
            baseAmountHalalas = 250_000L,
            anchorDayOfMonth = 1,
            totalScheduledHalalas = 1_000_000L
        )
        val installments = (1..4).map { idx ->
            val month = (idx - 1) * 3 + 1
            ScheduledInstallmentEntity(
                id = 50L + idx,
                installmentKey = "INST-5-$idx",
                scheduleId = 5L,
                scheduleKey = "SCH-5",
                tenantId = 20L,
                propertyId = 1L,
                unitId = 10L,
                tenantNameSnapshot = "ماجد الحربي",
                periodIndex = idx,
                title = "دفعة إيجار #$idx",
                dueDateIso = "2026-${month.toString().padStart(2, '0')}-01",
                dueDateMillis = dateMillis(2026, month, 1),
                periodStartMillis = dateMillis(2026, month, 1),
                periodEndMillis = dateMillis(2026, month, 28),
                expectedHalalas = 250_000L,
                collectedHalalas = if (idx == 1) 250_000L else 0L,
                status = if (idx == 1) InstallmentStatus.PAID.name else InstallmentStatus.SCHEDULED.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name,
                legacyPaymentId = 100L + idx
            )
        }
        val payments = (1..4).map { idx ->
            val month = (idx - 1) * 3 + 1
            PaymentEntity(
                id = 100L + idx,
                receiptNumber = "AQR-2026-010$idx",
                tenantId = 20L,
                tenantNameSnapshot = "ماجد الحربي",
                propertyId = 1L,
                propertyNameSnapshot = "مجمع الياسمين",
                unitId = 10L,
                unitNumberSnapshot = "A-101",
                category = PaymentCategory.RENT.name,
                amount = 2500.0,
                dueDateMillis = dateMillis(2026, month, 1),
                paidDateMillis = if (idx == 1) dateMillis(2026, month, 1) else null,
                status = if (idx == 1) PaymentStatus.PAID.name else PaymentStatus.PENDING.name,
                scheduleId = 5L,
                installmentId = 50L + idx,
                installmentCode = "5/$idx"
            )
        }
        val legalAction = LegalActionEntity(
            id = 300L,
            tenantId = 20L,
            propertyId = 1L,
            unitId = 10L,
            actionType = LegalActionType.WARNING_NOTICE.name,
            status = LegalActionStatus.IN_PROGRESS.name,
            title = "إنذار سداد",
            claimedAmount = 2500.0,
            actionDateMillis = now
        )
        val seqResolution = PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = listOf(schedule),
            installments = installments,
            collections = emptyList(),
            customSchedules = emptyList()
        )
        val uiState = MainUiState(
            settings = baseSettings("AR"),
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments,
            paymentSchedules = listOf(schedule),
            scheduledInstallments = installments,
            legalActions = listOf(legalAction),
            paymentSequenceResolution = seqResolution,
            metrics = DashboardMetrics()
        )

        var receiptClicked = false
        var addPaymentClicked = false

        composeRule.setContent {
            EmeraldEstateTheme {
                TenantDetailScreen(
                    tenantId = 20L,
                    uiState = uiState,
                    onCopyDocumentUri = { _, _, _ -> },
                    onUpdateTenant = {},
                    onEditTenant = {},
                    onRenewContract = { _, _, _ -> },
                    onVacateUnitWithReason = { _, _, _ -> },
                    onDeleteTenant = {},
                    onMarkPaymentPaid = {},
                    onExportSingleReceiptPdf = { _, _ -> receiptClicked = true },
                    onAddPaymentForTenant = { addPaymentClicked = true },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 0. Overview renders
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_notes_card"))
        composeRule.onNodeWithTag("tenant_notes_card").assertIsDisplayed()

        // 1. DOCUMENTS section
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_sections_bar"))
        composeRule.onNodeWithTag("tenant_section_DOCUMENTS").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_documents_card"))
        composeRule.onNodeWithTag("tenant_documents_card").assertIsDisplayed()

        // 2. ATTACHMENTS section
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_sections_bar"))
        composeRule.onNodeWithTag("tenant_section_ATTACHMENTS").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_attachments_card"))
        composeRule.onNodeWithTag("tenant_attachments_card").assertIsDisplayed()

        // 3. PAYMENTS section (unified contract installments + payment receipts + unified دفعة badge)
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_sections_bar"))
        composeRule.onNodeWithTag("tenant_section_PAYMENTS").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_contract_installments_card"))
        composeRule.onNodeWithTag("tenant_contract_installments_card").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_add_payment_button"))
        composeRule.onNodeWithTag("tenant_add_payment_button").performClick()
        assertTrue(addPaymentClicked)

        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_payment_card_102"))
        composeRule.onNodeWithTag("tenant_payment_installment_code_102", useUnmergedTree = true)
            .assertExists()
        composeRule.onNodeWithText("دفعة 2 من 4", useUnmergedTree = true).assertExists()
        assertEquals(0, composeRule.onAllNodes(hasText("قسط", substring = true)).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("tenant_payment_receipt_102").performClick()
        assertTrue(receiptClicked)

        // 4. LEGAL_ACTIONS section
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_sections_bar"))
        composeRule.onNodeWithTag("tenant_section_LEGAL_ACTIONS").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_legal_summary_card"))
        composeRule.onNodeWithTag("tenant_legal_summary_card").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("legal_action_card_300"))
        composeRule.onNodeWithTag("legal_action_card_300").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("add_legal_action_button"))
        composeRule.onNodeWithTag("add_legal_action_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("legal_form_save_button").assertExists()
        composeRule.onNodeWithText("إلغاء").performClick()
        composeRule.waitForIdle()

        // 5. ACTIONS section
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_sections_bar"))
        composeRule.onNodeWithTag("tenant_section_ACTIONS").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_renew_contract_button"))
        composeRule.onNodeWithTag("tenant_renew_contract_button").assertIsDisplayed()
        composeRule.onNodeWithTag("tenant_vacate_unit_button").assertIsDisplayed()

        dummyFile.delete()
    }
}
