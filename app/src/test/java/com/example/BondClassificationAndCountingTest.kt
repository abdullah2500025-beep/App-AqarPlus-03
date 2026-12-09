package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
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
import com.example.data.local.Migration13To14Executor
import com.example.data.local.NumberFormatOption
import com.example.data.local.PaymentCategory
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
import com.example.data.local.TenantSaveResult
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.FinancialBondType
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.RiyadhDate
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptTemplateType
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.computeTenantScheduleProgress
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.ReportExporter
import kotlinx.coroutines.Dispatchers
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
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp", shadows = [ShadowTestPdfDocument::class])
class BondClassificationAndCountingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var settingsStore: SettingsDataStore
    private val openDbs = mutableListOf<AppDatabase>()
    private val dbNames = mutableListOf<String>()

    private fun dateMillis(y: Int, m: Int, d: Int): Long =
        RiyadhDate(y, m, d).toStartOfDayMillis() + 12 * 3_600_000L

    private fun createIsolatedRepo(prefix: String): Pair<AppDatabase, PropertyRepository> {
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

    // 1. عقد سنوي من 12 دفعة مع عمولة سعي وتأمين + التحقق من شاشة تفاصيل المستأجر وقسم المبالغ الإضافية القابل للطي
    @Test
    fun `scenario 1 - annual 12 payment contract excludes brokerage and deposit from count and isolates them in collapsible section`() = runBlocking {
        val (db, repo) = createIsolatedRepo("sc1_annual")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج السحاب", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "401", floor = "4", status = UnitStatus.VACANT.name, rentAmount = 2500.0)
        )

        val leaseStart = dateMillis(2026, 1, 1)
        val leaseEnd = Calendar.getInstance().apply {
            timeInMillis = leaseStart
            add(Calendar.MONTH, 12)
        }.timeInMillis

        val saveRes = repo.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "عبدالله العتيبي",
                primaryPhone = "0551112233",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = leaseStart,
                leaseEndMillis = leaseEnd,
                rentAmount = 2500.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                brokerageFee = 750.0,
                securityDeposit = 2000.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            firstDueDateMillis = leaseStart
        )
        assertTrue(saveRes is TenantSaveResult.Success)
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        val tenant = db.tenantDao().getTenantById(tenantId)!!
        val payments = db.paymentDao().getAllPaymentsOnce().filter { it.tenantId == tenantId }.sortedBy { it.dueDateMillis }
        val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce().filter { it.tenantId == tenantId }

        val rentPayments = payments.filter { it.categoryEnum == PaymentCategory.RENT }
        val brokeragePayments = payments.filter { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }
        val depositPayments = payments.filter { it.categoryEnum == PaymentCategory.SECURITY_DEPOSIT }

        assertEquals(12, rentPayments.size)
        assertEquals(1, brokeragePayments.size)
        assertEquals(1, depositPayments.size)
        assertEquals(14, payments.size)
        // Scheduled installments table contains ONLY the 12 contract rent installments
        assertEquals(12, installments.size)
        assertTrue(installments.all { it.category == PaymentCategory.RENT.name })

        // Non-contract bonds must have no scheduleId/installmentId/installmentCode
        val brokerage = brokeragePayments.single()
        val deposit = depositPayments.single()
        assertNull(brokerage.scheduleId)
        assertNull(brokerage.installmentId)
        assertEquals("", brokerage.installmentCode)
        assertNull(deposit.scheduleId)
        assertNull(deposit.installmentId)
        assertEquals("", deposit.installmentCode)

        val seqRes = PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = schedules,
            installments = installments,
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        )

        // Contract progress counts 0 of 12, NOT 0 of 14
        val progress = seqRes.progressForTenant(tenantId)!!
        assertEquals(12, progress.totalInstallments)
        assertEquals(0, progress.paidCount)
        assertEquals(0 to 12, computeTenantScheduleProgress(tenantId, installments, payments))

        // Sequence numbering is strictly 1..12 of 12 for rent, null for brokerage & deposit
        assertNull(seqRes.sequenceForPayment(brokerage.id))
        assertNull(seqRes.sequenceForPayment(deposit.id))
        assertEquals(FinancialBondType.BROKERAGE_COMMISSION, seqRes.classificationForPayment(brokerage).bondType)
        assertEquals(FinancialBondType.SECURITY_DEPOSIT, seqRes.classificationForPayment(deposit).bondType)
        rentPayments.forEachIndexed { idx, p ->
            val seq = seqRes.sequenceForPayment(p.id)
            assertNotNull(seq)
            assertEquals(idx + 1, seq!!.index)
            assertEquals(12, seq.total)
        }

        // Compose TenantDetailScreen checks
        val prop = db.propertyDao().getPropertyById(propId)!!
        val unit = db.unitDao().getUnitById(unitId)!!
        val uiState = MainUiState(
            settings = baseSettings("AR"),
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = payments,
            paymentSchedules = schedules,
            scheduledInstallments = installments,
            paymentSequenceResolution = seqRes,
            metrics = DashboardMetrics()
        )

        composeRule.setContent {
            EmeraldEstateTheme {
                TenantDetailScreen(
                    tenantId = tenantId,
                    uiState = uiState,
                    onCopyDocumentUri = { _, _, _ -> },
                    onUpdateTenant = {},
                    onEditTenant = {},
                    onRenewContract = { _, _, _ -> },
                    onVacateUnitWithReason = { _, _, _ -> },
                    onDeleteTenant = {},
                    onMarkPaymentPaid = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onAddPaymentForTenant = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Tab badge shows 12 contract payments, NOT 14
        composeRule.onNodeWithTag("tenant_section_PAYMENTS")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tenant_section_PAYMENTS")
            .assertTextContains("(12)", substring = true)

        // Schedule card is collapsible directly above "المبالغ الإضافية" and starts collapsed
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_contract_installments_card"))
        composeRule.onNodeWithText("دفعات العقد (12)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("تقسيم دفعات الإيجار", substring = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("contract_installment_item_${installments.first().id}")).fetchSemanticsNodes().size)

        // Expand contract installments schedule
        composeRule.onNodeWithTag("tenant_contract_installments_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contract_installment_item_${installments.first().id}", useUnmergedTree = true).assertExists()

        // Collapse contract installments schedule again
        composeRule.onNodeWithTag("tenant_contract_installments_toggle").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("contract_installment_item_${installments.first().id}")).fetchSemanticsNodes().size)

        // Collapsible "المبالغ الإضافية (2)" is positioned directly below contract installments schedule and starts collapsed
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_additional_amounts_section"))
        composeRule.onNodeWithText("المبالغ الإضافية (2)", substring = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("tenant_payment_card_${brokerage.id}")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("tenant_payment_card_${deposit.id}")).fetchSemanticsNodes().size)

        // Expand "المبالغ الإضافية" and verify both brokerage & deposit appear with clear types & NO contract numbering
        composeRule.onNodeWithTag("tenant_additional_amounts_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_payment_card_${brokerage.id}"))
        composeRule.onNodeWithTag("tenant_additional_bond_type_${brokerage.id}", useUnmergedTree = true)
            .assertExists()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_payment_card_${deposit.id}"))
        composeRule.onNodeWithTag("tenant_additional_bond_type_${deposit.id}", useUnmergedTree = true)
            .assertExists()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("tenant_payment_installment_code_${brokerage.id}")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("tenant_payment_installment_code_${deposit.id}")).fetchSemanticsNodes().size)
    }

    // 2. عقد من 4 دفعات مع وجود رسوم إضافية
    @Test
    fun `scenario 2 - 4-payment quarterly contract with brokerage deposit and other fees stays strictly 4 contract payments`() = runBlocking {
        val (db, repo) = createIsolatedRepo("sc2_quarterly")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "مجمع الواحة", location = "جدة"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "202", floor = "2", status = UnitStatus.VACANT.name, rentAmount = 6000.0)
        )

        val leaseStart = dateMillis(2026, 1, 1)
        val leaseEnd = dateMillis(2026, 12, 31)
        val saveRes = repo.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "خالد الدوسري",
                primaryPhone = "0552223344",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = leaseStart,
                leaseEndMillis = leaseEnd,
                rentAmount = 6000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name,
                brokerageFee = 600.0,
                securityDeposit = 1500.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            firstDueDateMillis = leaseStart
        )
        assertTrue(saveRes is TenantSaveResult.Success)
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        // Add OTHER_FEE and CANCELLATION_FEE bonds for the same tenant
        val otherFeeId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "FEE-WATER-1",
                tenantId = tenantId,
                tenantNameSnapshot = "خالد الدوسري",
                propertyId = propId,
                propertyNameSnapshot = "مجمع الواحة",
                unitId = unitId,
                unitNumberSnapshot = "202",
                category = PaymentCategory.OTHER_FEE.name,
                amount = 300.0,
                dueDateMillis = dateMillis(2026, 2, 1),
                status = PaymentStatus.PENDING.name,
                notes = "رسوم صيانة ومرافق"
            )
        )
        val cancelFeeId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "FEE-CAN-1",
                tenantId = tenantId,
                tenantNameSnapshot = "خالد الدوسري",
                propertyId = propId,
                propertyNameSnapshot = "مجمع الواحة",
                unitId = unitId,
                unitNumberSnapshot = "202",
                category = PaymentCategory.CANCELLATION_FEE.name,
                amount = 1000.0,
                dueDateMillis = dateMillis(2026, 6, 1),
                status = PaymentStatus.PENDING.name,
                notes = "شرط جزائي"
            )
        )

        val payments = db.paymentDao().getAllPaymentsOnce().filter { it.tenantId == tenantId }
        val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce().filter { it.tenantId == tenantId }

        assertEquals(4, installments.size)
        val rentPayments = payments.filter { it.categoryEnum == PaymentCategory.RENT }.sortedBy { it.dueDateMillis }
        assertEquals(4, rentPayments.size)

        val seqRes = PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = schedules,
            installments = installments,
            collections = emptyList(),
            customSchedules = emptyList()
        )
        assertEquals(4, seqRes.progressForTenant(tenantId)?.totalInstallments)
        assertNull(seqRes.sequenceForPayment(otherFeeId))
        assertNull(seqRes.sequenceForPayment(cancelFeeId))
        rentPayments.forEachIndexed { idx, p ->
            val seq = seqRes.sequenceForPayment(p.id)!!
            assertEquals(idx + 1, seq.index)
            assertEquals(4, seq.total)
        }

        val otherDoc = ReceiptDocumentBuilder.build(
            payment = payments.first { it.id == otherFeeId },
            settings = baseSettings("AR"),
            sequenceInfo = seqRes.sequenceForPayment(otherFeeId),
            languageOverride = DocumentLanguage.ARABIC
        )
        assertEquals("", otherDoc.installmentLabel)
        assertEquals("", otherDoc.installmentCode)
        assertEquals(PaymentCategory.OTHER_FEE.arabicLabel, otherDoc.categoryText)
    }

    // 3. تحصيل عمولة السعي قبل الدفعة الأولى من العقد
    @Test
    fun `scenario 3 - collecting brokerage commission before 1st rent payment keeps 1st rent payment as 1 of 12`() = runBlocking {
        val (db, repo) = createIsolatedRepo("sc3_brokerage_first")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "أبراج النخيل", location = "الدمام"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "105", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 2000.0)
        )

        val leaseStart = dateMillis(2026, 1, 1)
        val leaseEnd = Calendar.getInstance().apply {
            timeInMillis = leaseStart
            add(Calendar.MONTH, 12)
        }.timeInMillis
        val saveRes = repo.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "فهد السالم",
                primaryPhone = "0553334455",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = leaseStart,
                leaseEndMillis = leaseEnd,
                rentAmount = 2000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                brokerageFee = 600.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            firstDueDateMillis = dateMillis(2026, 1, 5)
        )
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        val brokerageBefore = db.paymentDao().getAllPaymentsOnce()
            .single { it.tenantId == tenantId && it.categoryEnum == PaymentCategory.BROKERAGE_FEE }

        // Collect brokerage BEFORE collecting rent #1
        val brokerageConfirm = repo.confirmPaymentsUnified(
            sourcePayments = listOf(brokerageBefore),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = 600.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            userNotes = "تحصيل عمولة السعي مقدماً"
        )

        val paymentsAfterBrokerage = db.paymentDao().getAllPaymentsOnce().filter { it.tenantId == tenantId }
        val installmentsAfterBrokerage = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce().filter { it.tenantId == tenantId }

        val seqAfterBrokerage = PaymentSequenceResolver.resolve(
            payments = paymentsAfterBrokerage,
            schedules = schedules,
            installments = installmentsAfterBrokerage,
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        )

        // Brokerage paid receipt has NO installment label or sequence
        val brokerageSeq = seqAfterBrokerage.sequenceForPayment(brokerageConfirm.paidReceipt.id)
        assertNull(brokerageSeq)
        val brokerageReceiptDoc = ReceiptDocumentBuilder.build(
            payment = brokerageConfirm.paidReceipt,
            settings = baseSettings("AR"),
            sequenceInfo = brokerageSeq,
            languageOverride = DocumentLanguage.ARABIC
        )
        assertEquals("", brokerageReceiptDoc.installmentLabel)
        assertEquals("", brokerageReceiptDoc.installmentCode)
        assertEquals(PaymentCategory.BROKERAGE_FEE.arabicLabel, brokerageReceiptDoc.categoryText)

        // Contract progress is still 0/12 (NOT 1/13!)
        val progressBeforeRent = seqAfterBrokerage.progressForTenant(tenantId)!!
        assertEquals(0, progressBeforeRent.paidCount)
        assertEquals(12, progressBeforeRent.totalInstallments)

        // Now collect the 1st contract rent payment -> must still be "دفعة رقم 1 من 12", NEVER "2 من 13"
        val firstRent = paymentsAfterBrokerage
            .filter { it.categoryEnum == PaymentCategory.RENT }
            .minBy { it.dueDateMillis }
        val rent1Confirm = repo.confirmPaymentsUnified(
            sourcePayments = listOf(firstRent),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = 2000.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            userNotes = "سداد الإيجار الأول"
        )

        val finalPayments = db.paymentDao().getAllPaymentsOnce().filter { it.tenantId == tenantId }
        val finalInstallments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
        val finalSeqRes = PaymentSequenceResolver.resolve(
            payments = finalPayments,
            schedules = schedules,
            installments = finalInstallments,
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        )

        val rent1Seq = finalSeqRes.sequenceForPayment(rent1Confirm.paidReceipt.id)
        assertNotNull(rent1Seq)
        assertEquals(1, rent1Seq!!.index)
        assertEquals(12, rent1Seq.total)
        val rent1Doc = ReceiptDocumentBuilder.build(
            payment = rent1Confirm.paidReceipt,
            settings = baseSettings("AR"),
            sequenceInfo = rent1Seq,
            linkedInstallment = rent1Confirm.paidReceipt.installmentId?.let { id -> finalInstallments.find { it.id == id } },
            languageOverride = DocumentLanguage.ARABIC
        )
        assertEquals("دفعة رقم 1 من 12", rent1Doc.installmentLabel)
        assertEquals(1, finalSeqRes.progressForTenant(tenantId)!!.paidCount)
        assertEquals(12, finalSeqRes.progressForTenant(tenantId)!!.totalInstallments)
    }

    // 4. تحصيل التأمين بشكل مستقل
    @Test
    fun `scenario 4 - collecting security deposit independently creates clean deposit receipt with no installment sequence`() = runBlocking {
        val (db, repo) = createIsolatedRepo("sc4_deposit")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "دار السلام", location = "مكة"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "B1", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 3000.0)
        )
        val leaseStart = dateMillis(2026, 1, 1)
        val leaseEnd = dateMillis(2026, 12, 31)

        val saveRes = repo.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "يوسف الغامدي",
                primaryPhone = "0554445566",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = leaseStart,
                leaseEndMillis = leaseEnd,
                rentAmount = 3000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name,
                securityDeposit = 2500.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            firstDueDateMillis = leaseStart
        )
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        val depositBefore = db.paymentDao().getAllPaymentsOnce()
            .single { it.tenantId == tenantId && it.categoryEnum == PaymentCategory.SECURITY_DEPOSIT }
        val confirmDep = repo.confirmPaymentsUnified(
            sourcePayments = listOf(depositBefore),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = 2500.0,
            paymentMethod = PaymentMethod.CASH,
            userNotes = "استلام مبلغ التأمين"
        )

        val payments = db.paymentDao().getAllPaymentsOnce().filter { it.tenantId == tenantId }
        val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce().filter { it.tenantId == tenantId }

        val seqRes = PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = schedules,
            installments = installments,
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        )
        assertNull(seqRes.sequenceForPayment(confirmDep.paidReceipt.id))
        assertEquals(4, seqRes.progressForTenant(tenantId)?.totalInstallments)
        assertEquals(0, seqRes.progressForTenant(tenantId)?.paidCount)

        for (tpl in ReceiptTemplateType.entries) {
            val docAr = ReceiptDocumentBuilder.build(
                payment = confirmDep.paidReceipt,
                settings = baseSettings("AR"),
                sequenceInfo = seqRes.sequenceForPayment(confirmDep.paidReceipt.id),
                templateOverride = tpl,
                languageOverride = DocumentLanguage.ARABIC
            )
            assertEquals("مبلغ تأمين", docAr.categoryText)
            assertEquals("", docAr.installmentLabel)
            assertEquals("", docAr.installmentCode)

            val docEn = ReceiptDocumentBuilder.build(
                payment = confirmDep.paidReceipt,
                settings = baseSettings("EN"),
                sequenceInfo = seqRes.sequenceForPayment(confirmDep.paidReceipt.id),
                templateOverride = tpl,
                languageOverride = DocumentLanguage.ENGLISH
            )
            assertEquals("Security Deposit", docEn.categoryText)
            assertEquals("", docEn.installmentLabel)

            val pdf = ReportExporter.generateSingleReceiptPdf(
                context = app,
                settings = baseSettings("AR"),
                payment = confirmDep.paidReceipt,
                sequenceInfo = null,
                templateOverride = tpl,
                languageOverride = DocumentLanguage.ARABIC
            )
            assertTrue(pdf.exists() && pdf.length() > 100L)
            pdf.delete()
        }
    }

    // 5. سداد دفعة جزئية من دفعة عقد
    @Test
    fun `scenario 5 - partial payment of contract installment preserves 3 of 12 numbering and links remainder debt without inflating total`() = runBlocking {
        val (db, repo) = createIsolatedRepo("sc5_partial")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الأمل", location = "الخبر"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "303", floor = "3", status = UnitStatus.VACANT.name, rentAmount = 3000.0)
        )
        val leaseStart = dateMillis(2026, 1, 1)
        val leaseEnd = Calendar.getInstance().apply {
            timeInMillis = leaseStart
            add(Calendar.MONTH, 12)
        }.timeInMillis

        val saveRes = repo.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "نايف الشمري",
                primaryPhone = "0555556677",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = leaseStart,
                leaseEndMillis = leaseEnd,
                rentAmount = 3000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                brokerageFee = 900.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            firstDueDateMillis = leaseStart
        )
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        val thirdRent = db.paymentDao().getAllPaymentsOnce()
            .filter { it.tenantId == tenantId && it.categoryEnum == PaymentCategory.RENT }
            .sortedBy { it.dueDateMillis }[2]

        val partialResult = repo.confirmPaymentsUnified(
            sourcePayments = listOf(thirdRent),
            extraItems = emptyList(),
            isPartial = true,
            paidAmount = 1000.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            userNotes = "سداد جزئي للدفعة الثالثة"
        )
        val debt = partialResult.createdDebt!!

        val payments = db.paymentDao().getAllPaymentsOnce().filter { it.tenantId == tenantId }
        val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce().filter { it.tenantId == tenantId }

        val seqRes = PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = schedules,
            installments = installments,
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        )

        val paidSeq = seqRes.sequenceForPayment(partialResult.paidReceipt.id)!!
        val debtSeq = seqRes.sequenceForPayment(debt.id)!!
        assertEquals(3, paidSeq.index)
        assertEquals(12, paidSeq.total)
        assertEquals(3, debtSeq.index)
        assertEquals(12, debtSeq.total)
        assertTrue(seqRes.classificationForPayment(debt).isContractInstallment)
        assertEquals(12, seqRes.progressForTenant(tenantId)?.totalInstallments)

        val doc = ReceiptDocumentBuilder.build(
            payment = partialResult.paidReceipt,
            settings = baseSettings("AR"),
            sequenceInfo = paidSeq,
            linkedInstallment = partialResult.paidReceipt.installmentId?.let { id -> installments.find { it.id == id } },
            remainingBalanceAmount = debt.amount,
            languageOverride = DocumentLanguage.ARABIC
        )
        assertEquals("دفعة رقم 3 من 12", doc.installmentLabel)
        assertTrue(doc.remainingBalanceFormatted.contains("2,000") || doc.remainingBalanceFormatted.contains("2000"))
    }

    // 6. إصدار أكثر من إيصال لنفس دفعة العقد
    @Test
    fun `scenario 6 - multiple receipts issued for the same contract installment share identical numbering and never inflate total`() = runBlocking {
        val (db, repo) = createIsolatedRepo("sc6_multi_receipt")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "فلل الياسمين", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "V2", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 4000.0)
        )
        val leaseStart = dateMillis(2026, 1, 1)
        val leaseEnd = dateMillis(2026, 12, 31)

        val saveRes = repo.saveTenantChecked(
            tenant = TenantEntity(
                fullName = "بدر الحربي",
                primaryPhone = "0556667788",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = leaseStart,
                leaseEndMillis = leaseEnd,
                rentAmount = 4000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name,
                brokerageFee = 400.0,
                securityDeposit = 1000.0
            ),
            customItems = emptyList(),
            generateInitialSchedulePayments = true,
            languageCode = "ar",
            firstDueDateMillis = leaseStart
        )
        val tenantId = (saveRes as TenantSaveResult.Success).tenantId

        val secondRent = db.paymentDao().getAllPaymentsOnce()
            .filter { it.tenantId == tenantId && it.categoryEnum == PaymentCategory.RENT }
            .sortedBy { it.dueDateMillis }[1]

        // Receipt #1 for installment #2 (partial 1500 out of 4000)
        val r1 = repo.confirmPaymentsUnified(
            sourcePayments = listOf(secondRent),
            extraItems = emptyList(),
            isPartial = true,
            paidAmount = 1500.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            userNotes = "سداد جزئي أول"
        )
        val debt1 = r1.createdDebt!!

        // Receipt #2 for the same installment #2 (partial 1000 out of remaining 2500)
        val r2 = repo.confirmPaymentsUnified(
            sourcePayments = listOf(debt1),
            extraItems = emptyList(),
            isPartial = true,
            paidAmount = 1000.0,
            paymentMethod = PaymentMethod.CASH,
            userNotes = "سداد جزئي ثاني"
        )
        val debt2 = r2.createdDebt!!

        // Receipt #3 settling final 1500 of installment #2
        val r3 = repo.confirmPaymentsUnified(
            sourcePayments = listOf(debt2),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = 1500.0,
            paymentMethod = PaymentMethod.MADA,
            userNotes = "سداد المتبقي"
        )

        val payments = db.paymentDao().getAllPaymentsOnce().filter { it.tenantId == tenantId }
        val installments = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
        val schedules = db.paymentScheduleDao().getAllSchedulesOnce().filter { it.tenantId == tenantId }
        val collections = db.paymentCollectionDao().getAllCollectionsOnce().filter { it.tenantId == tenantId }

        val inst2 = installments.first { it.id == secondRent.installmentId }
        assertEquals(InstallmentStatus.PAID.name, inst2.status)
        assertEquals(400_000L, inst2.collectedHalalas)
        assertEquals(3, collections.count { it.installmentId == inst2.id })

        val seqRes = PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = schedules,
            installments = installments,
            collections = collections,
            customSchedules = emptyList()
        )

        listOf(r1.paidReceipt, r2.paidReceipt, r3.paidReceipt).forEach { receipt ->
            val seq = seqRes.sequenceForPayment(receipt.id)!!
            assertEquals(2, seq.index)
            assertEquals(4, seq.total)
            val doc = ReceiptDocumentBuilder.build(
                payment = receipt,
                settings = baseSettings("AR"),
                sequenceInfo = seq,
                linkedInstallment = inst2,
                languageOverride = DocumentLanguage.ARABIC
            )
            assertEquals("دفعة رقم 2 من 4", doc.installmentLabel)
        }
        // Total contract payments still strictly 4 (paidCount = 1 because installment #2 is now PAID)
        assertEquals(4, seqRes.progressForTenant(tenantId)?.totalInstallments)
        assertEquals(1, seqRes.progressForTenant(tenantId)?.paidCount)
    }

    // 7. عرض السندات القديمة بعد تصنيفها الآمن دون تعديل السجلات الملتبسة ودون حذف أي بيانات
    @Test
    fun `scenario 7 - legacy bonds are safely reclassified and rendered while preserving ambiguous records untouched`() = runBlocking {
        val (db, repo) = createIsolatedRepo("sc7_legacy")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "عمارة الخليج", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "11", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2000.0)
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "ماجد السهلي",
                primaryPhone = "0557778899",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = dateMillis(2025, 1, 1),
                leaseEndMillis = dateMillis(2025, 12, 31),
                rentAmount = 2000.0,
                paymentCycle = PaymentCycle.QUARTERLY.name
            )
        )
        val schId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-LEGACY-1",
                planSequence = 1,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.QUARTERLY.name,
                leaseStartMillis = dateMillis(2025, 1, 1),
                leaseEndMillis = dateMillis(2025, 12, 31),
                baseAmountHalalas = 200_000L,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 800_000L
            )
        )

        // Legacy polluted BROKERAGE_FEE inside scheduled_installments with periodIndex=0 and installmentCode="1/0"
        val legacyFeeInstId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-LEGACY-FEE",
                scheduleId = schId,
                scheduleKey = "SCH-LEGACY-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "ماجد السهلي",
                category = PaymentCategory.BROKERAGE_FEE.name,
                periodIndex = 0,
                title = "عمولة السعي",
                dueDateIso = "2025-01-01",
                dueDateMillis = dateMillis(2025, 1, 1),
                periodStartMillis = dateMillis(2025, 1, 1),
                periodEndMillis = dateMillis(2025, 1, 1),
                expectedHalalas = 50_000L,
                collectedHalalas = 50_000L,
                status = InstallmentStatus.PAID.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name
            )
        )
        val legacyBrokerageId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "OLD-BRK-1",
                tenantId = tenantId,
                tenantNameSnapshot = "ماجد السهلي",
                propertyId = propId,
                propertyNameSnapshot = "عمارة الخليج",
                unitId = unitId,
                unitNumberSnapshot = "11",
                category = PaymentCategory.BROKERAGE_FEE.name,
                amount = 500.0,
                dueDateMillis = dateMillis(2025, 1, 1),
                paidDateMillis = dateMillis(2025, 1, 1),
                status = PaymentStatus.PAID.name,
                scheduleId = schId,
                installmentId = legacyFeeInstId,
                installmentCode = "1/0",
                notes = "عمولة سعي 2.5%"
            )
        )

        // Legacy ADVANCE seeded as refundable security deposit ("تأمين مسترد")
        val legacyDepositId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "OLD-DEP-1",
                tenantId = tenantId,
                tenantNameSnapshot = "ماجد السهلي",
                propertyId = propId,
                propertyNameSnapshot = "عمارة الخليج",
                unitId = unitId,
                unitNumberSnapshot = "11",
                category = PaymentCategory.ADVANCE.name,
                amount = 1500.0,
                dueDateMillis = dateMillis(2025, 1, 1),
                paidDateMillis = dateMillis(2025, 1, 1),
                status = PaymentStatus.PAID.name,
                notes = "تأمين مسترد"
            )
        )

        // Legacy unlinked RENT wrongly recorded with clear brokerage note ("عمولة سعي للمكتب")
        val legacyMisclassifiedRentId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "OLD-MIS-1",
                tenantId = tenantId,
                tenantNameSnapshot = "ماجد السهلي",
                propertyId = propId,
                propertyNameSnapshot = "عمارة الخليج",
                unitId = unitId,
                unitNumberSnapshot = "11",
                category = PaymentCategory.RENT.name,
                amount = 350.0,
                dueDateMillis = dateMillis(2025, 1, 2),
                status = PaymentStatus.PENDING.name,
                notes = "عمولة سعي للمكتب"
            )
        )

        // Ambiguous legacy ADVANCE record with generic notes -> MUST NOT be guessed or modified
        val ambiguousAdvanceId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "OLD-AMB-1",
                tenantId = tenantId,
                tenantNameSnapshot = "ماجد السهلي",
                propertyId = propId,
                propertyNameSnapshot = "عمارة الخليج",
                unitId = unitId,
                unitNumberSnapshot = "11",
                category = PaymentCategory.ADVANCE.name,
                amount = 700.0,
                dueDateMillis = dateMillis(2025, 1, 3),
                status = PaymentStatus.PAID.name,
                notes = "دفعة خاصة متفق عليها"
            )
        )

        // 4 legitimate legacy quarterly contract installments
        val rentIds = mutableListOf<Long>()
        for (i in 1..4) {
            val month = (i - 1) * 3 + 1
            val instId = db.scheduledInstallmentDao().insertInstallment(
                ScheduledInstallmentEntity(
                    installmentKey = "INST-LEGACY-R$i",
                    scheduleId = schId,
                    scheduleKey = "SCH-LEGACY-1",
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    tenantNameSnapshot = "ماجد السهلي",
                    category = PaymentCategory.RENT.name,
                    periodIndex = i,
                    title = "دفعة إيجار #$i",
                    dueDateIso = "2025-${month.toString().padStart(2, '0')}-01",
                    dueDateMillis = dateMillis(2025, month, 1),
                    periodStartMillis = dateMillis(2025, month, 1),
                    periodEndMillis = dateMillis(2025, month, 28),
                    expectedHalalas = 200_000L,
                    collectedHalalas = if (i == 1) 200_000L else 0L,
                    status = if (i == 1) InstallmentStatus.PAID.name else InstallmentStatus.SCHEDULED.name,
                    approvalState = InstallmentApprovalState.CONFIRMED.name,
                    originType = InstallmentOriginType.NEW_SCHEDULE.name
                )
            )
            val pId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "OLD-RENT-$i",
                    tenantId = tenantId,
                    tenantNameSnapshot = "ماجد السهلي",
                    propertyId = propId,
                    propertyNameSnapshot = "عمارة الخليج",
                    unitId = unitId,
                    unitNumberSnapshot = "11",
                    category = PaymentCategory.RENT.name,
                    amount = 2000.0,
                    dueDateMillis = dateMillis(2025, month, 1),
                    paidDateMillis = if (i == 1) dateMillis(2025, month, 1) else null,
                    status = if (i == 1) PaymentStatus.PAID.name else PaymentStatus.PENDING.name,
                    scheduleId = schId,
                    installmentId = instId,
                    installmentCode = "1/$i"
                )
            )
            rentIds.add(pId)
        }

        // Run safe non-destructive legacy reclassification
        val report = repo.reclassifyLegacyFeeBondsSafely()
        assertTrue(report.clearedCodeCount >= 1)
        assertEquals(2, report.reclassifiedCount)
        assertTrue(report.preservedAmbiguousCount >= 1)

        // Idempotent second run changes nothing
        val secondReport = repo.reclassifyLegacyFeeBondsSafely()
        assertEquals(0, secondReport.clearedCodeCount)
        assertEquals(0, secondReport.reclassifiedCount)

        // Verify ALL 8 payment rows are still preserved (zero deletions)
        val afterPayments = db.paymentDao().getAllPaymentsOnce().filter { it.tenantId == tenantId }
        assertEquals(8, afterPayments.size)

        val afterBrokerage = afterPayments.first { it.id == legacyBrokerageId }
        assertEquals("", afterBrokerage.installmentCode)
        assertNull(afterBrokerage.scheduleId)
        assertNull(afterBrokerage.installmentId)

        val afterDeposit = afterPayments.first { it.id == legacyDepositId }
        assertEquals(PaymentCategory.SECURITY_DEPOSIT.name, afterDeposit.category)

        val afterMisclassified = afterPayments.first { it.id == legacyMisclassifiedRentId }
        assertEquals(PaymentCategory.BROKERAGE_FEE.name, afterMisclassified.category)

        val afterAmbiguous = afterPayments.first { it.id == ambiguousAdvanceId }
        assertEquals(PaymentCategory.ADVANCE.name, afterAmbiguous.category)

        val installmentsAfter = db.scheduledInstallmentDao().getInstallmentsForTenantOnce(tenantId)
        val schedulesAfter = db.paymentScheduleDao().getAllSchedulesOnce().filter { it.tenantId == tenantId }
        val seqRes = PaymentSequenceResolver.resolve(
            payments = afterPayments,
            schedules = schedulesAfter,
            installments = installmentsAfter,
            collections = emptyList(),
            customSchedules = emptyList()
        )

        // Contract count is strictly 4 (even though scheduled_installments still retains the historical BROKERAGE_FEE row!)
        assertEquals(4, seqRes.progressForTenant(tenantId)?.totalInstallments)
        assertEquals(1, seqRes.progressForTenant(tenantId)?.paidCount)
        assertNull(seqRes.sequenceForPayment(legacyBrokerageId))
        assertNull(seqRes.sequenceForPayment(legacyDepositId))
        assertNull(seqRes.sequenceForPayment(legacyMisclassifiedRentId))
        assertNull(seqRes.sequenceForPayment(ambiguousAdvanceId))
        rentIds.forEachIndexed { idx, id ->
            val seq = seqRes.sequenceForPayment(id)!!
            assertEquals(idx + 1, seq.index)
            assertEquals(4, seq.total)
        }

        // Verify ambiguous ADVANCE classifier stays ADVANCE and does not misclassify when ambiguous
        assertEquals(PaymentCategory.ADVANCE, PaymentBondClassifier.classifyPayment(afterAmbiguous).effectiveCategory)
    }
}
