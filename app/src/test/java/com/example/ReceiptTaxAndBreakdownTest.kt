package com.example

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.ExtraPaymentLineItem
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.data.local.UserAccountEntity
import com.example.domain.payments.PaymentSequenceInfo
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptContextResolver
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptLineCategoryKind
import com.example.domain.receipts.ReceiptTemplateType
import com.example.ui.components.receipts.ReceiptTemplatePreviewCard
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.ReportExporter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp", shadows = [ShadowTestPdfDocument::class])
class ReceiptTaxAndBreakdownTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `default tax settings are 0 percent and disabled across CompanySettings DataStore and BackupManager`() = runBlocking {
        val defaults = CompanySettings()
        assertEquals(0.0, defaults.taxRatePercent, 0.0001)
        assertFalse(defaults.receiptShowVatBreakdown)

        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = SettingsDataStore(app)
        store.restoreFromBackup(CompanySettings())
        val loaded = store.settingsFlow.first()
        assertEquals(0.0, loaded.taxRatePercent, 0.0001)
        assertFalse(loaded.receiptShowVatBreakdown)

        // Legacy/minimal JSON without tax fields must default to 0% / false
        val minimalJson = """{"exportedAtMillis":1760000000000,"settings":{"officeName":"Test Office"}}"""
        val decodedMinimal = BackupManager.decodeFromJson(minimalJson)
        assertEquals(0.0, decodedMinimal.settings.taxRatePercent, 0.0001)
        assertFalse(decodedMinimal.settings.receiptShowVatBreakdown)

        // Explicit tax settings inside backup must remain preserved
        val explicitSnapshot = BackupSnapshot(
            exportedAtMillis = 1760000000000L,
            settings = CompanySettings(
                officeName = "Taxed Office",
                taxRatePercent = 15.0,
                receiptShowVatBreakdown = true
            ),
            properties = emptyList(),
            units = emptyList(),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )
        val decodedExplicit = BackupManager.decodeFromJson(BackupManager.encodeToJson(explicitSnapshot))
        assertEquals(15.0, decodedExplicit.settings.taxRatePercent, 0.0001)
        assertTrue(decodedExplicit.settings.receiptShowVatBreakdown)
    }

    @Test
    fun `receipts do not apply VAT unless enabled and rate gt 0 and deposits are always VAT exempt`() {
        val payment = PaymentEntity(
            id = 10L,
            receiptNumber = "REC-2026-0010",
            tenantNameSnapshot = "خالد المطيري",
            category = PaymentCategory.RENT.name,
            amount = 2300.0,
            dueDateMillis = 1_760_000_000_000L,
            paidDateMillis = 1_760_000_000_000L,
            status = PaymentStatus.PAID.name
        )

        // 1) Default settings (0% and false) -> no VAT
        val defaultDoc = ReceiptDocumentBuilder.build(payment = payment, settings = CompanySettings())
        assertNull(defaultDoc.vatBreakdown)

        // 2) Rate set (15%) but display toggle still false -> no VAT
        val toggleOffDoc = ReceiptDocumentBuilder.build(
            payment = payment,
            settings = CompanySettings(taxRatePercent = 15.0, receiptShowVatBreakdown = false)
        )
        assertNull(toggleOffDoc.vatBreakdown)

        // 3) Explicitly enabled with 15% on RENT -> VAT breakdown computed accurately
        val taxedDoc = ReceiptDocumentBuilder.build(
            payment = payment,
            settings = CompanySettings(taxRatePercent = 15.0, receiptShowVatBreakdown = true),
            languageOverride = DocumentLanguage.ENGLISH
        )
        val taxedBreakdown = taxedDoc.vatBreakdown
        assertNotNull(taxedBreakdown)
        assertTrue(taxedBreakdown!!.subtotalFormatted.contains("2,000"))
        assertTrue(taxedBreakdown.vatAmountFormatted.contains("300"))

        // 4) Security deposit remains VAT-exempt even when VAT is enabled
        val depositPayment = payment.copy(category = PaymentCategory.SECURITY_DEPOSIT.name)
        val depositDoc = ReceiptDocumentBuilder.build(
            payment = depositPayment,
            settings = CompanySettings(taxRatePercent = 15.0, receiptShowVatBreakdown = true)
        )
        assertNull(depositDoc.vatBreakdown)
    }

    @Test
    fun `adhoc fees and commissions never receive installment numbering while contract rent uses دفعة رقم`() {
        val now = 1_760_000_000_000L
        val settings = CompanySettings(
            officeName = "مكتب الأصالة العقاري",
            receiptShowInstallmentNumber = true
        )

        val adhocCategories = listOf(
            PaymentCategory.BROKERAGE_FEE,
            PaymentCategory.SECURITY_DEPOSIT,
            PaymentCategory.CANCELLATION_FEE,
            PaymentCategory.OTHER_FEE
        )
        for (cat in adhocCategories) {
            val feePayment = PaymentEntity(
                id = 50L + cat.ordinal,
                receiptNumber = "FEE-${cat.ordinal}",
                tenantNameSnapshot = "فهد العنزي",
                category = cat.name,
                amount = 1000.0,
                dueDateMillis = now,
                paidDateMillis = now,
                status = PaymentStatus.PAID.name,
                installmentCode = "9/1" // stale/accidental code must still be suppressed
            )
            val doc = ReceiptDocumentBuilder.build(payment = feePayment, settings = settings)
            assertEquals("Category $cat must have empty installmentLabel", "", doc.installmentLabel)
            assertEquals("Category $cat must have empty installmentCode", "", doc.installmentCode)
        }

        val rentPayment = PaymentEntity(
            id = 60L,
            receiptNumber = "REC-060",
            tenantNameSnapshot = "فهد العنزي",
            category = PaymentCategory.RENT.name,
            amount = 3000.0,
            dueDateMillis = now,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name,
            scheduleId = 2L,
            installmentId = 10L,
            installmentCode = "2/1"
        )
        val seq = PaymentSequenceInfo(index = 1, total = 12, planSequence = 2)
        for (tpl in ReceiptTemplateType.entries) {
            val doc = ReceiptDocumentBuilder.build(
                payment = rentPayment,
                settings = settings,
                sequenceInfo = seq,
                templateOverride = tpl,
                languageOverride = DocumentLanguage.ARABIC
            )
            assertEquals("دفعة رقم 1 من 12", doc.installmentLabel)
            assertFalse(doc.installmentLabel.contains("قسط"))
            assertFalse(doc.installmentLabel.contains("2/1"))
        }
    }

    @Test
    fun `unified multi-unit partial payment separates rent and commission across preview and PDF-PNG exports`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val settingsStore = SettingsDataStore(app)
            val repo = PropertyRepository(app, db, settingsStore)
            val propId = db.propertyDao().insertProperty(
                PropertyEntity(
                    name = "مجمع الواحة التجاري",
                    location = "الرياض - طريق الملك فهد",
                    city = "الرياض",
                    district = "العليا"
                )
            )
            val u1Id = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "A-101", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
            )
            val u2Id = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "A-102", status = UnitStatus.OCCUPIED.name, rentAmount = 2000.0)
            )
            val now = 1_760_000_000_000L
            val tenantId = db.tenantDao().insertTenant(
                TenantEntity(
                    propertyId = propId,
                    unitId = u1Id,
                    linkedUnitIdsJoined = "$u1Id,$u2Id",
                    fullName = "شركة الأفق للتجارة",
                    primaryPhone = "0554433221",
                    ejarContractNumber = "EJ-99887766",
                    leaseStartMillis = now - 30L * 86_400_000L,
                    leaseEndMillis = now + 335L * 86_400_000L,
                    rentAmount = 5000.0,
                    paymentCycle = PaymentCycle.MONTHLY.name
                )
            )

            val p1Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "DUE-101",
                    tenantId = tenantId,
                    tenantNameSnapshot = "شركة الأفق للتجارة",
                    propertyId = propId,
                    propertyNameSnapshot = "مجمع الواحة التجاري",
                    unitId = u1Id,
                    unitNumberSnapshot = "A-101",
                    category = PaymentCategory.RENT.name,
                    amount = 3000.0,
                    dueDateMillis = now,
                    status = PaymentStatus.PENDING.name
                )
            )
            val p2Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "DUE-102",
                    tenantId = tenantId,
                    tenantNameSnapshot = "شركة الأفق للتجارة",
                    propertyId = propId,
                    propertyNameSnapshot = "مجمع الواحة التجاري",
                    unitId = u2Id,
                    unitNumberSnapshot = "A-102",
                    category = PaymentCategory.RENT.name,
                    amount = 2000.0,
                    dueDateMillis = now,
                    status = PaymentStatus.PENDING.name
                )
            )

            val allInserted = db.paymentDao().getAllPaymentsOnce()
            val p1 = allInserted.first { it.id == p1Id }
            val p2 = allInserted.first { it.id == p2Id }

            // Total due: 3000 + 2000 rent + 500 brokerage commission = 5500; partial paid = 4200 -> remaining = 1300
            val confirmResult = repo.confirmPaymentsUnified(
                sourcePayments = listOf(p1, p2),
                extraItems = listOf(ExtraPaymentLineItem(title = "عمولة سعي", amount = 500.0)),
                isPartial = true,
                paidAmount = 4200.0,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                userNotes = "تحويل بنكي معتمد",
                languageCode = "ar"
            )

            val allProperties = db.propertyDao().getAllPropertiesOnce()
            val allUnits = db.unitDao().getAllUnitsOnce()
            val allTenants = db.tenantDao().getAllTenantsOnce()
            val allPayments = db.paymentDao().getAllPaymentsOnce()

            val settings = CompanySettings(
                officeName = "مكتب النخبة",
                taxRatePercent = 0.0,
                receiptShowVatBreakdown = false,
                receiptShowTenantPhone = true,
                receiptShowUnitDetails = true,
                receiptShowRemainingBalance = true
            )

            val resolvedCtx = ReceiptContextResolver.resolve(
                payment = confirmResult.paidReceipt,
                tenants = allTenants,
                properties = allProperties,
                units = allUnits,
                payments = allPayments,
                scheduledInstallments = emptyList<ScheduledInstallmentEntity>(),
                sequenceResolution = PaymentSequenceResolution(emptyMap(), emptyMap(), emptyMap(), emptyMap()),
                userAccounts = emptyList<UserAccountEntity>(),
                ownerName = "سليمان المدير"
            )

            assertEquals(2, resolvedCtx.linkedUnits.size)
            assertEquals(1300.0, resolvedCtx.remainingBalanceAmount, 0.01)

            val docs = mutableListOf<com.example.domain.receipts.ReceiptDocumentData>()
            for (tpl in ReceiptTemplateType.entries) {
                val doc = ReceiptDocumentBuilder.build(
                    payment = confirmResult.paidReceipt,
                    settings = settings,
                    sequenceInfo = resolvedCtx.sequenceInfo,
                    tenant = resolvedCtx.tenant,
                    property = resolvedCtx.property,
                    unit = resolvedCtx.unit,
                    linkedUnits = resolvedCtx.linkedUnits,
                    linkedInstallment = resolvedCtx.linkedInstallment,
                    remainingBalanceAmount = resolvedCtx.remainingBalanceAmount,
                    activeEmployeeName = resolvedCtx.activeEmployeeName,
                    templateOverride = tpl,
                    languageOverride = DocumentLanguage.ARABIC
                )
                docs += doc

                assertNull("Default 0% VAT must stay null", doc.vatBreakdown)
                assertEquals("EJ-99887766", doc.contractNumber)
                assertEquals("مجمع الواحة التجاري", doc.propertyName)
                assertEquals("الرياض - العليا", doc.propertyAddress)
                assertTrue(doc.unitNumbersText.contains("A-101") && doc.unitNumbersText.contains("A-102"))
                assertTrue(doc.unitDisplayLabel.startsWith("وحدات"))
                assertTrue(doc.paymentLineItems.size >= 3)
                assertTrue(doc.paymentLineItems.any { it.categoryKind == ReceiptLineCategoryKind.COMMISSION_OR_FEE })
                assertTrue(doc.hasSeparateCommissionsOrFees)
                assertTrue(doc.hasTableRemainingColumn)
                assertEquals(1300.0, doc.remainingBalanceNumeric, 0.01)
                assertTrue("Human user notes preserved cleanly", doc.notesText.contains("تحويل بنكي معتمد"))
                assertFalse("Auto prefix stripped from notes section", doc.notesText.contains("إيصال موحد لـ"))

                val pdf = ReportExporter.generateSingleReceiptPdf(
                    context = app,
                    settings = settings,
                    payment = confirmResult.paidReceipt,
                    tenantPhone = resolvedCtx.tenantPhone,
                    sequenceInfo = resolvedCtx.sequenceInfo,
                    tenant = resolvedCtx.tenant,
                    property = resolvedCtx.property,
                    unit = resolvedCtx.unit,
                    linkedUnits = resolvedCtx.linkedUnits,
                    linkedInstallment = resolvedCtx.linkedInstallment,
                    remainingBalanceAmount = resolvedCtx.remainingBalanceAmount,
                    activeEmployeeName = resolvedCtx.activeEmployeeName,
                    templateOverride = tpl,
                    languageOverride = DocumentLanguage.ARABIC
                )
                assertTrue("PDF should exist for $tpl", pdf.exists() && pdf.length() > 100L)
                pdf.delete()

                val png = ReportExporter.generateSingleReceiptImage(
                    context = app,
                    settings = settings,
                    payment = confirmResult.paidReceipt,
                    tenantPhone = resolvedCtx.tenantPhone,
                    sequenceInfo = resolvedCtx.sequenceInfo,
                    tenant = resolvedCtx.tenant,
                    property = resolvedCtx.property,
                    unit = resolvedCtx.unit,
                    linkedUnits = resolvedCtx.linkedUnits,
                    linkedInstallment = resolvedCtx.linkedInstallment,
                    remainingBalanceAmount = resolvedCtx.remainingBalanceAmount,
                    activeEmployeeName = resolvedCtx.activeEmployeeName,
                    templateOverride = tpl,
                    languageOverride = DocumentLanguage.ARABIC,
                    asJpeg = false
                )
                val bmp = BitmapFactory.decodeFile(png.absolutePath)
                assertNotNull("PNG must decode cleanly for $tpl", bmp)
                assertTrue(bmp.width > 0 && bmp.height > 0)
                bmp.recycle()
                png.delete()
            }

            composeRule.setContent {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    docs.forEach { d ->
                        ReceiptTemplatePreviewCard(data = d)
                    }
                }
            }
            composeRule.waitForIdle()
            assertEquals(3, composeRule.onAllNodesWithText("EJ-99887766", substring = true).fetchSemanticsNodes().size)
            assertEquals(3, composeRule.onAllNodes(hasText("عمولة سعي", substring = true)).fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodes(hasText("قسط", substring = true)).fetchSemanticsNodes().size)
        } finally {
            db.close()
        }
    }
}
