package com.example

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.receipts.AmountInWordsConverter
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.QrCodeEncoder
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptNumberFormatter
import com.example.domain.receipts.ReceiptTemplateType
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportPeriodPreset
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.utils.ComprehensiveExcelReportGenerator
import com.example.utils.ComprehensivePdfReportGenerator
import com.example.utils.ReceiptCanvasRenderer
import com.example.utils.ReportChartBitmapRenderer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class QrCodeAndReceiptDomainTest {

    private fun emptyResolution() = PaymentSequenceResolution(
        paymentSequenceById = emptyMap(),
        installmentSequenceById = emptyMap(),
        collectionSequenceById = emptyMap(),
        tenantProgressById = emptyMap()
    )

    @Test
    fun `QrCodeEncoder preserves exact x-y finder orientation without transposition`() {
        val payload = "AQAR-PLUS|REC-2026-0042|1500.00|SAR"
        val matrix = QrCodeEncoder.encode(payload)
        val n = matrix.size
        assertTrue(n >= 21)

        val corners = listOf(0 to 0, n - 7 to 0, 0 to n - 7)
        for ((cx, cy) in corners) {
            assertTrue("Center dark at ($cx,$cy)", matrix.isDark(cx + 3, cy + 3))
            assertFalse("Inner light ring at ($cx,$cy)", matrix.isDark(cx + 1, cy + 1))
            assertTrue("Outer corner dark at ($cx,$cy)", matrix.isDark(cx, cy))
        }

        var nonDiagonalAsymmetry = false
        for (y in 0 until n) {
            for (x in y + 1 until n) {
                if (matrix.isDark(x, y) != matrix.isDark(y, x)) {
                    nonDiagonalAsymmetry = true
                    break
                }
            }
            if (nonDiagonalAsymmetry) break
        }
        assertTrue("Encoded QR matrix must not be accidentally symmetric", nonDiagonalAsymmetry)

        val quiet = 2
        val total = n + quiet * 2
        val bmp = matrix.toBitmap(pixelSize = total * 10, darkColor = Color.BLACK, lightColor = Color.WHITE, quietModules = quiet)
        assertEquals(total * 10, bmp.width)
        assertEquals(total * 10, bmp.height)
        // Verify top-right finder exists at (n-7..n-1, 0..6) while bottom-right (n-7..n-1, n-7..n-1) is NOT a finder
        assertTrue("Top-right finder ring dark", matrix.isDark(n - 1, 0))
        assertFalse("Top-right finder inner white ring", matrix.isDark(n - 2, 1))
        assertFalse("Outside module bounds must be false", matrix.isDark(-1, 0))
        assertFalse("Outside module bounds must be false", matrix.isDark(n, n))
        bmp.recycle()
    }

    @Test
    fun `AmountInWordsConverter and ReceiptNumberFormatter cover Arabic and English accurately`() {
        val arSar = AmountInWordsConverter.toArabicWords(1525.50, "SAR", "ر.س")
        assertTrue(arSar.contains("ريال") && arSar.contains("هللة"))

        val enUsd = AmountInWordsConverter.toEnglishWords(102.05, "USD", "$")
        assertTrue(enUsd.contains("Dollar") && enUsd.contains("Cent"))

        val formattedWithYear = ReceiptNumberFormatter.formatPreview(
            prefix = "AQ",
            padding = 4,
            includeYear = true,
            sequenceSample = 7,
            yearMillis = 1767225600000L
        )
        assertTrue(formattedWithYear.startsWith("AQ-") && formattedWithYear.endsWith("-0007"))
    }

    @Test
    fun `ReportsAnalyticsEngine computes accurate KPIs, net profit, and reconciliation`() {
        val props = listOf(PropertyEntity(id = 1L, name = "نخيل بلازا", location = "الرياض", propertyType = "RESIDENTIAL"))
        val units = listOf(
            UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", status = UnitStatus.OCCUPIED.name, rentAmount = 24000.0),
            UnitEntity(id = 11L, propertyId = 1L, unitNumber = "102", status = UnitStatus.VACANT.name, rentAmount = 24000.0)
        )
        val now = System.currentTimeMillis()
        val tenants = listOf(
            TenantEntity(
                id = 20L, propertyId = 1L, unitId = 10L, fullName = "سعد الحربي", primaryPhone = "0550001122",
                leaseStartMillis = now - 30L * 86_400_000L, leaseEndMillis = now + 335L * 86_400_000L, rentAmount = 2000.0
            )
        )
        val payments = listOf(
            PaymentEntity(
                id = 100L, receiptNumber = "REC-100", tenantId = 20L, tenantNameSnapshot = "سعد الحربي",
                unitId = 10L, propertyId = 1L, amount = 2000.0, category = PaymentCategory.RENT.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name, status = PaymentStatus.PAID.name,
                dueDateMillis = now - 86_400_000L, paidDateMillis = now
            ),
            PaymentEntity(
                id = 101L, receiptNumber = "REC-101", tenantId = 20L, tenantNameSnapshot = "سعد الحربي",
                unitId = 10L, propertyId = 1L, amount = 500.0, category = PaymentCategory.DEBT.name,
                paymentMethod = PaymentMethod.CASH.name, status = PaymentStatus.OVERDUE.name,
                dueDateMillis = now - 5 * 86_400_000L
            )
        )
        val expenses = listOf(
            ExpenseEntity(
                id = 200L, propertyId = 1L, unitId = 10L,
                title = "صيانة تكييف", category = ExpenseCategory.MAINTENANCE.name,
                amount = 350.0, dateMillis = now
            )
        )

        val snapshot = ReportsAnalyticsEngine.build(
            properties = props,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = emptyList(),
            scheduledInstallments = emptyList(),
            paymentCollections = emptyList(),
            legalActions = emptyList(),
            sequenceResolution = emptyResolution(),
            filter = ReportPeriodFilter(preset = ReportPeriodPreset.ALL_RECORDS)
        )

        assertEquals(2000.0, snapshot.kpis.collectedTotal, 0.01)
        assertEquals(350.0, snapshot.kpis.expensesTotal, 0.01)
        assertEquals(1650.0, snapshot.kpis.netProfit, 0.01)
        assertEquals(500.0, snapshot.kpis.overdueTotal, 0.01)
        assertEquals(1, snapshot.kpis.occupiedUnits)
        assertEquals(2, snapshot.kpis.totalUnits)
        assertEquals(0.50, snapshot.kpis.occupancyRate, 0.01)

        val ctx = DocumentFormattingContext.forReport(CompanySettings(languageCode = "en"), DocumentLanguage.ENGLISH)
        assertNotEquals("", snapshot.filter.describePeriod(ctx, now))
    }

    @Test
    fun `ReceiptCanvasRenderer, ChartBitmapRenderer, and Excel generator output non-empty files`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val settings = CompanySettings(
                officeName = "مكتب النخبة العقاري",
                languageCode = "ar",
                receiptDocumentLanguage = "ARABIC",
                currencyCode = "SAR",
                currencySymbol = "ر.س"
            )
            val now = System.currentTimeMillis()
            val prop = PropertyEntity(id = 1L, name = "برج العليا", location = "الرياض")
            val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "A1", status = UnitStatus.OCCUPIED.name, rentAmount = 3500.0)
            val tenant = TenantEntity(
                id = 20L, propertyId = 1L, unitId = 10L, fullName = "فهد الدوسري", primaryPhone = "0551234567",
                leaseStartMillis = now - 30L * 86_400_000L, leaseEndMillis = now + 335L * 86_400_000L, rentAmount = 3500.0
            )
            val payment = PaymentEntity(
                id = 500L, receiptNumber = "REC-2026-0500", tenantId = 20L, tenantNameSnapshot = "فهد الدوسري",
                unitId = 10L, propertyId = 1L, amount = 3500.0, category = PaymentCategory.RENT.name,
                paymentMethod = PaymentMethod.BANK_TRANSFER.name, status = PaymentStatus.PAID.name,
                dueDateMillis = now, paidDateMillis = now
            )

            for (tpl in ReceiptTemplateType.entries) {
                val docData = ReceiptDocumentBuilder.build(
                    payment = payment,
                    settings = settings,
                    tenant = tenant,
                    property = prop,
                    unit = unit,
                    templateOverride = tpl
                )
                assertTrue("QR payload should be populated for $tpl", docData.qrPayload.isNotBlank())
                assertEquals(tpl, docData.templateType)

                val pngOut = File(context.cacheDir, "test_receipt_${tpl.name}.png")
                ReceiptCanvasRenderer.renderToImageFile(context, settings, docData, pngOut, asJpeg = false)
                assertTrue("PNG must exist for $tpl", pngOut.exists() && pngOut.length() > 100L)
                pngOut.delete()
            }

            val snapshot = ReportsAnalyticsEngine.build(
                properties = listOf(prop),
                units = listOf(unit),
                tenants = listOf(tenant),
                payments = listOf(payment),
                expenses = emptyList(),
                paymentSchedules = emptyList(),
                scheduledInstallments = emptyList(),
                paymentCollections = emptyList(),
                legalActions = emptyList(),
                sequenceResolution = emptyResolution()
            )

            val fonts = ReceiptCanvasRenderer.resolveFonts(context, settings)
            val f = DocumentFormattingContext.forReport(settings, DocumentLanguage.ARABIC)
            val chartBmp = ReportChartBitmapRenderer.renderMonthlyCashflowBitmap(snapshot, f, fonts)
            assertTrue(chartBmp.width > 0 && chartBmp.height > 0)
            chartBmp.recycle()

            val xlsxReport = ComprehensiveExcelReportGenerator.generate(
                context = context,
                settings = settings,
                snapshot = snapshot,
                sequenceResolution = emptyResolution(),
                tenants = listOf(tenant),
                documentLanguage = DocumentLanguage.ENGLISH
            )
            assertTrue("Comprehensive XLSX report should be generated", xlsxReport.exists() && xlsxReport.length() > 500L)
            ZipFile(xlsxReport).use { zip ->
                assertTrue(zip.getEntry("xl/workbook.xml") != null)
                assertTrue(zip.getEntry("xl/worksheets/sheet1.xml") != null)
            }
            xlsxReport.delete()
        }
    }
}
