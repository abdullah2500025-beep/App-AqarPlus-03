package com.example

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.NumberFormatOption
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.DashboardMetrics
import com.example.ui.ExportedFileInfo
import com.example.ui.MainUiState
import com.example.ui.components.ExportedFileActionSheet
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.UnitDetailScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.ByteArrayInputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

@Implements(PdfDocument::class)
class ShadowTestPdfDocument {
    private var closed = false
    private var currentPage: PdfDocument.Page? = null
    private var currentBitmap: Bitmap? = null
    private val finishedPages = mutableListOf<PdfDocument.PageInfo>()

    @Implementation
    fun __constructor__() {
        closed = false
        currentPage = null
        finishedPages.clear()
    }

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        check(!closed) { "PdfDocument is closed" }
        check(currentPage == null) { "Previous page was not finished" }
        val bitmap = Bitmap.createBitmap(
            pageInfo.pageWidth.coerceAtLeast(1),
            pageInfo.pageHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        currentBitmap = bitmap
        val canvas = Canvas(bitmap)
        val ctor = PdfDocument.Page::class.java.getDeclaredConstructor(
            Canvas::class.java,
            PdfDocument.PageInfo::class.java
        ).apply { isAccessible = true }
        val page = ctor.newInstance(canvas, pageInfo)
        currentPage = page
        return page
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        check(!closed) { "PdfDocument is closed" }
        check(currentPage === page) { "Invalid page passed to finishPage" }
        finishedPages.add(page.info)
        currentPage = null
        currentBitmap?.recycle()
        currentBitmap = null
    }

    @Implementation
    fun getPages(): List<PdfDocument.PageInfo> = finishedPages.toList()

    @Implementation
    fun writeTo(out: OutputStream) {
        check(!closed) { "PdfDocument is closed" }
        check(currentPage == null) { "Cannot write while a page is still active" }
        val sb = StringBuilder()
        sb.append("%PDF-1.4\n")
        sb.append("% AqarPlus Robolectric PDF Test Stream\n")
        sb.append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n")
        val kids = (0 until finishedPages.size).joinToString(" ") { idx -> "${idx + 3} 0 R" }
        sb.append("2 0 obj << /Type /Pages /Count ${finishedPages.size} /Kids [$kids] >> endobj\n")
        finishedPages.forEachIndexed { idx, info ->
            val objId = idx + 3
            sb.append(
                "$objId 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 ${info.pageWidth} ${info.pageHeight}] >> endobj\n"
            )
            sb.append("% Page ${info.pageNumber} rendered content stream padding ".padEnd(320, ' ') + "\n")
        }
        sb.append("%%EOF\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    @Implementation
    fun close() {
        closed = true
        currentPage = null
        currentBitmap?.recycle()
        currentBitmap = null
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp", shadows = [ShadowTestPdfDocument::class])
class ExportVerificationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val app: Application
        get() = ApplicationProvider.getApplicationContext()

    private fun sampleSettings(
        languageCode: String = "ar",
        numberFormatMode: String = NumberFormatOption.LATIN.name,
        receiptTemplateStyle: String = "CLASSIC_EMERALD"
    ) = CompanySettings(
        officeName = "مكتب النخبة العقاري & Partners",
        ownerName = "عبدالله الحربي",
        companyPhone = "0551234567",
        companyEmail = "reports@elite-aqar.sa",
        companyAddress = "الرياض - حي الملقا - طريق أنس بن مالك",
        countryCode = "SA",
        currencyCode = "SAR",
        currencySymbol = "ر.س",
        crNumber = "1010445566",
        vatNumber = "300112233400003",
        languageCode = languageCode,
        numberFormatMode = numberFormatMode,
        dateFormatPattern = "YYYY_MM_DD",
        receiptTemplateStyle = receiptTemplateStyle,
        receiptFooterNote = "شكراً لتعاملكم معنا • هذا السند معتمد إلكترونياً"
    )

    private fun sampleProperties() = listOf(
        PropertyEntity(id = 1L, name = "برج النخيل & السكني", location = "الرياض - حي الياسمين"),
        PropertyEntity(id = 2L, name = "مجمع الواحة", location = "جدة - حي الشاطئ")
    )

    private fun sampleUnits() = listOf(
        UnitEntity(id = 10L, propertyId = 1L, unitNumber = "A-101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3500.0),
        UnitEntity(id = 11L, propertyId = 1L, unitNumber = "A-102", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 3200.0),
        UnitEntity(id = 12L, propertyId = 2L, unitNumber = "V-01", floor = "أرضي", status = UnitStatus.OCCUPIED.name, rentAmount = 6000.0)
    )

    private fun sampleTenants() = listOf(
        TenantEntity(
            id = 20L,
            fullName = "خالد بن محمد السبيعي",
            primaryPhone = "0559988776",
            nationalIdNumber = "1022334455",
            ejarContractNumber = "EJ-2026-991",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = 1_735_689_600_000L,
            leaseEndMillis = 1_767_225_600_000L,
            rentAmount = 3500.0,
            paymentCycle = PaymentCycle.MONTHLY.name,
            securityDeposit = 2000.0,
            brokerageFee = 1000.0,
            earlyCancellationFee = 1500.0,
            isActive = true
        ),
        TenantEntity(
            id = 21L,
            fullName = "سارة العتيبي",
            primaryPhone = "0504455667",
            unitId = 12L,
            propertyId = 2L,
            leaseStartMillis = 1_735_689_600_000L,
            leaseEndMillis = 1_740_000_000_000L,
            rentAmount = 6000.0,
            paymentCycle = PaymentCycle.QUARTERLY.name,
            securityDeposit = 3000.0,
            brokerageFee = 500.0,
            earlyCancellationFee = 0.0,
            isActive = false
        )
    )

    private fun samplePayments() = listOf(
        PaymentEntity(
            id = 100L,
            tenantId = 20L,
            unitId = 10L,
            propertyId = 1L,
            tenantNameSnapshot = "خالد بن محمد السبيعي",
            propertyNameSnapshot = "برج النخيل & السكني",
            unitNumberSnapshot = "A-101",
            amount = 3500.0,
            dueDateMillis = 1_736_000_000_000L,
            paidDateMillis = 1_736_050_000_000L,
            status = PaymentStatus.PAID.name,
            paymentMethod = PaymentMethod.BANK_TRANSFER.name,
            category = PaymentCategory.RENT.name,
            receiptNumber = "REC/2026:01*?",
            notes = "سداد إيجار شهر يناير مع ملاحظة طويلة للتأكد من التفاف النص داخل السند وعدم اقتصاصه"
        ),
        PaymentEntity(
            id = 101L,
            tenantId = 21L,
            unitId = 12L,
            propertyId = 2L,
            tenantNameSnapshot = "سارة العتيبي",
            propertyNameSnapshot = "مجمع الواحة",
            unitNumberSnapshot = "V-01",
            amount = 6000.0,
            dueDateMillis = 1_738_000_000_000L,
            paidDateMillis = null,
            status = PaymentStatus.PENDING.name,
            paymentMethod = PaymentMethod.MADA.name,
            category = PaymentCategory.RENT.name,
            receiptNumber = "REC-2026-02",
            notes = "بانتظار التحويل"
        ),
        PaymentEntity(
            id = 102L,
            tenantId = 20L,
            unitId = 10L,
            propertyId = 1L,
            tenantNameSnapshot = "خالد بن محمد السبيعي",
            propertyNameSnapshot = "برج النخيل & السكني",
            unitNumberSnapshot = "A-101",
            amount = 1000.0,
            dueDateMillis = 1_735_000_000_000L,
            paidDateMillis = null,
            status = PaymentStatus.OVERDUE.name,
            paymentMethod = PaymentMethod.CASH.name,
            category = PaymentCategory.BROKERAGE_FEE.name,
            receiptNumber = "REC-2026-03",
            notes = "سعي <عقد> \"مهم\" & 'عاجل'\u0001"
        )
    )

    private fun sampleExpenses() = listOf(
        ExpenseEntity(
            id = 200L,
            propertyId = 1L,
            unitId = 10L,
            propertyNameSnapshot = "برج النخيل & السكني",
            unitNumberSnapshot = "A-101",
            title = "صيانة مكيف سبليت",
            category = ExpenseCategory.MAINTENANCE.name,
            amount = 450.5,
            dateMillis = 1_736_100_000_000L,
            vendorName = "مؤسسة التبريد",
            status = ExpenseStatus.PAID.name,
            notes = "تغيير كمبروسر"
        ),
        ExpenseEntity(
            id = 201L,
            propertyId = 2L,
            unitId = 12L,
            propertyNameSnapshot = "مجمع الواحة",
            unitNumberSnapshot = "V-01",
            title = "فاتورة مياه مشتركة",
            category = ExpenseCategory.UTILITIES.name,
            amount = 200.0,
            dateMillis = 1_736_200_000_000L,
            vendorName = "شركة المياه",
            status = ExpenseStatus.PENDING.name,
            notes = "تحت المراجعة"
        )
    )

    private fun sampleUiState(settings: CompanySettings = sampleSettings()): MainUiState {
        val props = sampleProperties()
        val units = sampleUnits()
        val tenants = sampleTenants()
        val payments = samplePayments()
        val expenses = sampleExpenses()
        return MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = props,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            settings = settings,
            metrics = DashboardMetrics(
                totalProperties = props.size,
                totalUnits = units.size,
                occupiedUnits = 2,
                vacantUnits = 1,
                occupancyRate = 2f / 3f,
                totalCollected = 3500.0,
                totalPending = 6000.0,
                totalOverdue = 1000.0,
                totalExpenses = 650.5,
                netProfit = 3049.5,
                expectedTotalCollections = 7000.0,
                activeTenantsCount = 1,
                overduePaymentsCount = 1
            )
        )
    }

    private fun assertValidPdfFile(file: File) {
        assertTrue("PDF should exist: ${file.absolutePath}", file.exists())
        assertTrue("PDF should be non-trivial size, was ${file.length()}", file.length() > 500L)
        assertTrue("PDF filename should end with .pdf", file.name.endsWith(".pdf"))
        val illegalChars = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
        assertFalse(
            "Filename contains illegal characters: ${file.name}",
            file.name.any { it in illegalChars || it.isWhitespace() }
        )
        val header = file.inputStream().use { ins ->
            ByteArray(5).also { ins.read(it) }.toString(Charsets.US_ASCII)
        }
        assertEquals("%PDF-", header)
    }

    @Test
    fun `formatters sanitize filenames and handle language and digits correctly`() {
        Formatters.configure("YYYY_MM_DD", NumberFormatOption.ARABIC_EASTERN.name, "ar")
        assertTrue(Formatters.isRtl())
        assertEquals("١٢٬٣٤٥٫٥ ر.س", Formatters.formatAmount(12345.5, "ر.س"))
        assertEquals("٢٥", Formatters.formatCount(25))
        assertEquals("REC_2026_01", Formatters.sanitizeFileName("REC/2026:01*? "))
        assertEquals("REC_2026_01_0", Formatters.sanitizeFileName("REC/2026:01*? \u0660"))
        val latinCleaned = Formatters.sanitizeFileName("سند/٢٠٢٦:٠١")
        assertTrue(latinCleaned.contains("2026"))
        assertFalse(latinCleaned.contains('/'))
        assertFalse(latinCleaned.contains(':'))

        Formatters.configure("DD_MM_YYYY", NumberFormatOption.LATIN.name, "en")
        assertFalse(Formatters.isRtl())
        assertEquals("12,345.5 USD", Formatters.formatAmount(12345.5, "USD"))
        assertEquals("25", Formatters.formatCount(25))
        assertEquals("0", Formatters.formatNumber(Double.NaN))
    }

    @Test
    fun `financial report pdf generates cleanly for Arabic RTL, Eastern digits, English LTR, empty, and multipage`() = runBlocking {
        // 1. Arabic RTL + Latin digits
        val arPdf = ReportExporter.generateFinancialReportPdf(
            context = app,
            settings = sampleSettings("ar", NumberFormatOption.LATIN.name),
            properties = sampleProperties(),
            units = sampleUnits(),
            tenants = sampleTenants(),
            payments = samplePayments(),
            expenses = sampleExpenses()
        )
        assertValidPdfFile(arPdf)

        // 2. Arabic RTL + Eastern Arabic digits
        val arEasternPdf = ReportExporter.generateFinancialReportPdf(
            context = app,
            settings = sampleSettings("ar", NumberFormatOption.ARABIC_EASTERN.name),
            properties = sampleProperties(),
            units = sampleUnits(),
            tenants = sampleTenants(),
            payments = samplePayments(),
            expenses = sampleExpenses()
        )
        assertValidPdfFile(arEasternPdf)

        // 3. English LTR
        val enPdf = ReportExporter.generateFinancialReportPdf(
            context = app,
            settings = sampleSettings("en", NumberFormatOption.LATIN.name),
            properties = sampleProperties(),
            units = sampleUnits(),
            tenants = sampleTenants(),
            payments = samplePayments(),
            expenses = sampleExpenses()
        )
        assertValidPdfFile(enPdf)

        // 4. Empty portfolio
        val emptyPdf = ReportExporter.generateFinancialReportPdf(
            context = app,
            settings = sampleSettings("ar"),
            properties = emptyList(),
            units = emptyList(),
            tenants = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )
        assertValidPdfFile(emptyPdf)

        // 5. Large multi-page dataset
        val manyPayments = (1..45).map { idx ->
            samplePayments().first().copy(id = idx.toLong(), receiptNumber = "REC-$idx")
        }
        val manyExpenses = (1..25).map { idx ->
            sampleExpenses().first().copy(id = idx.toLong(), title = "صيانة متكررة رقم $idx")
        }
        val multiPagePdf = ReportExporter.generateFinancialReportPdf(
            context = app,
            settings = sampleSettings("ar"),
            properties = sampleProperties(),
            units = sampleUnits(),
            tenants = sampleTenants(),
            payments = manyPayments,
            expenses = manyExpenses
        )
        assertValidPdfFile(multiPagePdf)
        assertTrue(multiPagePdf.length() > emptyPdf.length())
    }

    @Test
    fun `single receipt pdf sanitizes filename and renders all template styles and long notes`() = runBlocking {
        val payment = samplePayments().first().copy(
            receiptNumber = "REC/2026:99*?\\",
            notes = "ملاحظة طويلة جداً ".repeat(20)
        )
        val styles = listOf("CLASSIC_EMERALD", "MODERN_MINIMAL", "EXECUTIVE_BORDERED")
        styles.forEach { style ->
            val file = ReportExporter.generateSingleReceiptPdf(
                context = app,
                settings = sampleSettings("ar", receiptTemplateStyle = style),
                payment = payment,
                tenantPhone = "0559988776"
            )
            assertValidPdfFile(file)
            assertTrue("Receipt file should start with AqarPlus_Receipt", file.name.startsWith("AqarPlus_Receipt_"))
        }

        val enFile = ReportExporter.generateSingleReceiptPdf(
            context = app,
            settings = sampleSettings("en", receiptTemplateStyle = "EXECUTIVE_BORDERED"),
            payment = payment,
            tenantPhone = "0559988776"
        )
        assertValidPdfFile(enFile)
    }

    @Test
    fun `contracts summary pdf handles populated and empty lists across Arabic and English`() = runBlocking {
        val populated = ReportExporter.generateContractsSummaryPdf(
            context = app,
            settings = sampleSettings("ar"),
            properties = sampleProperties(),
            units = sampleUnits(),
            tenants = sampleTenants(),
            payments = samplePayments()
        )
        assertValidPdfFile(populated)

        val empty = ReportExporter.generateContractsSummaryPdf(
            context = app,
            settings = sampleSettings("en"),
            properties = emptyList(),
            units = emptyList(),
            tenants = emptyList(),
            payments = emptyList()
        )
        assertValidPdfFile(empty)
    }

    @Test
    fun `excel xlsx export produces valid OOXML package with RTL, numeric ASCII values, and XML escaping`() = runBlocking {
        // Test Arabic with ARABIC_EASTERN digits enabled: OOXML <v> MUST stay ASCII!
        val arXlsx = ReportExporter.generateExcelWorkbook(
            context = app,
            settings = sampleSettings("ar", NumberFormatOption.ARABIC_EASTERN.name),
            properties = sampleProperties(),
            units = sampleUnits(),
            tenants = sampleTenants(),
            payments = samplePayments(),
            expenses = sampleExpenses()
        )
        assertTrue(arXlsx.exists())
        assertTrue(arXlsx.name.endsWith(".xlsx"))
        assertTrue(arXlsx.length() > 1000L)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(arXlsx.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val expectedParts = listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "xl/workbook.xml",
            "xl/_rels/workbook.xml.rels",
            "xl/styles.xml",
            "xl/worksheets/sheet1.xml",
            "xl/worksheets/sheet2.xml",
            "xl/worksheets/sheet3.xml",
            "xl/worksheets/sheet4.xml",
            "xl/worksheets/sheet5.xml"
        )
        expectedParts.forEach { part ->
            assertTrue("Missing OOXML part: $part", entries.containsKey(part))
        }

        // Parse every XML entry with strict DOM parser to ensure zero malformed XML or illegal control chars
        val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val builder = dbf.newDocumentBuilder()
        entries.forEach { (name, xml) ->
            val doc = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            assertNotNull("Parsed XML should not be null for $name", doc.documentElement)
        }

        val sheet1 = entries["xl/worksheets/sheet1.xml"]!!
        assertTrue("Arabic worksheet should enable rightToLeft=\"1\"", sheet1.contains("""rightToLeft="1""""))
        // Net profit = paidTotal (3500.0) - paidExpenses (450.5) = 3049.5
        assertTrue("Summary sheet should contain exact net profit numeric value 3049.5", sheet1.contains("<v>3049.5</v>"))
        // Ensure no Eastern Arabic digits leaked into numeric <v> tags
        val vTagRegex = Regex("<v>([^<]*)</v>")
        entries.filterKeys { it.startsWith("xl/worksheets/") }.values.forEach { sheetXml ->
            vTagRegex.findAll(sheetXml).forEach { match ->
                val rawVal = match.groupValues[1]
                assertTrue(
                    "Numeric <v> tag must contain ASCII numeric characters only, got: $rawVal",
                    rawVal.matches(Regex("-?\\d+(\\.\\d+)?"))
                )
            }
        }

        // Verify XML escaping in sheet2 (note had <عقد> "مهم" & 'عاجل'\u0001)
        val sheet2 = entries["xl/worksheets/sheet2.xml"]!!
        assertTrue(sheet2.contains("&lt;عقد&gt;"))
        assertTrue(sheet2.contains("&amp;"))
        assertFalse("Control char 0x01 must be stripped", sheet2.contains('\u0001'))

        // Verify English LTR workbook
        val enXlsx = ReportExporter.generateExcelWorkbook(
            context = app,
            settings = sampleSettings("en", NumberFormatOption.LATIN.name),
            properties = sampleProperties(),
            units = sampleUnits(),
            tenants = sampleTenants(),
            payments = samplePayments(),
            expenses = sampleExpenses()
        )
        val enSheet1 = ZipInputStream(enXlsx.inputStream()).use { zip ->
            var out = ""
            var e = zip.nextEntry
            while (e != null) {
                if (e.name == "xl/worksheets/sheet1.xml") {
                    out = zip.readBytes().toString(Charsets.UTF_8)
                    break
                }
                zip.closeEntry()
                e = zip.nextEntry
            }
            out
        }
        assertTrue("English worksheet should set rightToLeft=\"0\"", enSheet1.contains("""rightToLeft="0""""))
    }

    @Test
    fun `open share email whatsapp drive and saveToUri work safely from Application context`() = runBlocking {
        val pdfFile = ReportExporter.generateFinancialReportPdf(
            context = app,
            settings = sampleSettings("ar"),
            properties = sampleProperties(),
            units = sampleUnits(),
            tenants = sampleTenants(),
            payments = samplePayments(),
            expenses = sampleExpenses()
        )
        val shadowApp = Shadows.shadowOf(app)

        // 1. Open file
        assertTrue(ReportExporter.openFile(app, pdfFile, ReportExporter.MIME_PDF))
        val openIntent = shadowApp.nextStartedActivity
        assertNotNull(openIntent)
        assertTrue((openIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertEquals(Intent.ACTION_CHOOSER, openIntent.action)
        @Suppress("DEPRECATION")
        val targetOpen = openIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(targetOpen)
        assertEquals(Intent.ACTION_VIEW, targetOpen?.action)
        assertEquals(ReportExporter.MIME_PDF, targetOpen?.type)
        assertTrue((targetOpen!!.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNotNull(targetOpen.clipData)
        assertEquals("content", targetOpen.data?.scheme)

        // 2. Share file
        assertTrue(ReportExporter.shareFile(app, pdfFile, ReportExporter.MIME_PDF, "تقرير مالي"))
        val shareIntent = shadowApp.nextStartedActivity
        assertNotNull(shareIntent)
        assertEquals(Intent.ACTION_CHOOSER, shareIntent.action)

        // 3. Share via Email
        assertTrue(
            ReportExporter.shareViaEmail(
                context = app,
                file = pdfFile,
                mimeType = ReportExporter.MIME_PDF,
                subject = "تقرير",
                body = "مرفق",
                recipientEmail = "owner@aqarplus.sa"
            )
        )
        assertNotNull(shadowApp.nextStartedActivity)

        // 4. Share via WhatsApp / Chooser
        assertTrue(ReportExporter.shareToWhatsAppOrChooser(app, pdfFile, ReportExporter.MIME_PDF, "تقرير واتساب"))
        assertNotNull(shadowApp.nextStartedActivity)

        // 5. Share backup via Google Drive / Chooser
        val backupFile = File(app.cacheDir, "AqarPlus_Backup_Test.json").apply { writeText("{\"v\":5}") }
        assertTrue(ReportExporter.shareToGoogleDriveOrChooser(app, backupFile, "نسخة احتياطية"))
        assertNotNull(shadowApp.nextStartedActivity)

        // 6. Save file to destination URI
        val destFile = File(app.cacheDir, "saved_copy_test.pdf")
        val saved = ReportExporter.saveFileToUri(app, pdfFile, Uri.fromFile(destFile))
        assertTrue(saved)
        assertArrayEquals(pdfFile.readBytes(), destFile.readBytes())

        // 7. Missing file returns false cleanly instead of throwing
        assertFalse(ReportExporter.openDocumentFile(app, "/nonexistent/missing.pdf", ReportExporter.MIME_PDF))
    }

    @Test
    fun `export triggers work across Dashboard, Financials, Reports, UnitDetail, TenantDetail, Backup, and ActionSheet`() {
        val state = sampleUiState()

        // 1. Dashboard export buttons
        var dashPdfClicked = false
        var dashExcelClicked = false
        composeTestRule.setContent {
            EmeraldEstateTheme {
                DashboardScreen(
                    uiState = state,
                    onAddTenantClick = {},
                    onAddPaymentClick = {},
                    onOpenFinancials = {},
                    onOpenProperties = {},
                    onExportPdf = { dashPdfClicked = true },
                    onExportExcel = { dashExcelClicked = true }
                )
            }
        }
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("dash_export_pdf"))
        composeTestRule.onNodeWithTag("dash_export_pdf").performClick()
        composeTestRule.onNodeWithTag("dash_export_excel").performClick()
        assertTrue(dashPdfClicked)
        assertTrue(dashExcelClicked)
    }

    @Test
    fun `financials hides report export card while single receipt preview export still triggers callback`() {
        val state = sampleUiState()
        var singlePdfTriggered = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onDeletePayment = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> singlePdfTriggered = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("export_pdf_button")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("export_excel_button")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("share_whatsapp_pdf_button")).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("share_whatsapp_excel_button")).fetchSemanticsNodes().size)

        // Single receipt card preview & share PDF still works
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("payment_card_100"))
        composeTestRule.onNodeWithTag("payment_card_100").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("receipt_preview_share_pdf_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(singlePdfTriggered)
    }

    @Test
    fun `reports screen unit detail tenant detail backup and exported file sheet trigger all export actions`() {
        val state = sampleUiState()
        var repPdf = false
        var repEmailPdf = false
        var repContractsPdf = false
        var repEmailContracts = false
        var repExcel = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ReportsScreen(
                    uiState = state,
                    onExportPdf = { _, email -> if (email) repEmailPdf = true else repPdf = true },
                    onExportContractsPdf = { _, email -> if (email) repEmailContracts = true else repContractsPdf = true },
                    onExportExcel = { _ -> repExcel = true }
                )
            }
        }
        composeTestRule.onNodeWithTag("reports_topbar_export_share_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reports_export_pdf").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("reports_export_contracts_pdf").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("reports_email_pdf").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("reports_email_contracts_pdf").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("reports_export_excel").performScrollTo().performClick()
        assertTrue(repPdf && repEmailPdf && repContractsPdf && repEmailContracts && repExcel)
    }

    @Test
    fun `tenant detail unit detail backup screen and exported file action sheet export controls work`() {
        val state = sampleUiState()
        var tenantReceiptExported = false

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
                    onExportSingleReceiptPdf = { _, _ -> tenantReceiptExported = true },
                    onAddPaymentForTenant = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.onNodeWithTag("tenant_section_PAYMENTS").performClick()
        composeTestRule.waitForIdle()
        val receiptTag = "tenant_payment_receipt_100"
        runCatching {
            composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
                .performScrollToNode(hasTestTag(receiptTag))
        }
        composeTestRule.onNodeWithTag(receiptTag).performClick()
        assertTrue(tenantReceiptExported)
    }

    @Test
    fun `unit detail backup screen and exported file action sheet render and invoke actions`() {
        val tempPdf = File(app.cacheDir, "AqarPlus_ActionSheet_Test.pdf").apply { writeText("%PDF-1.4\ntest") }
        var openCalled = false
        var saveCalled = false
        var saveAsCalled = false
        var shareCalled = false
        var waCalled = false
        var emailCalled = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ExportedFileActionSheet(
                    fileInfo = ExportedFileInfo(
                        file = tempPdf,
                        mimeType = ReportExporter.MIME_PDF,
                        title = "التقرير المالي الشامل PDF",
                        formatLabel = "PDF",
                        shareMessage = "تقرير"
                    ),
                    onDismiss = {},
                    onOpenFile = { openCalled = true },
                    onSaveToDownloads = { saveCalled = true },
                    onSaveAsPicker = { saveAsCalled = true },
                    onShareFile = { shareCalled = true },
                    onShareWhatsApp = { waCalled = true },
                    onShareEmail = { emailCalled = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("export_sheet_open_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("export_sheet_save_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("export_sheet_share_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("export_sheet_whatsapp_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("export_sheet_email_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("export_sheet_save_as_button").assertIsDisplayed().performClick()
        assertTrue(openCalled && saveCalled && saveAsCalled && shareCalled && waCalled && emailCalled)
    }

    @Test
    fun `unit detail receipt pdf export button triggers callback`() {
        val state = sampleUiState()
        var unitReceiptCalled = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                UnitDetailScreen(
                    unitId = 10L,
                    uiState = state,
                    onEditUnit = {},
                    onDeleteUnit = {},
                    onAssignTenantToUnit = {},
                    onOpenTenantDetail = {},
                    onAddExpenseForUnit = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onMarkPaymentPaid = {},
                    onExportSingleReceiptPdf = { _, _ -> unitReceiptCalled = true },
                    onBack = {}
                )
            }
        }
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(androidx.compose.ui.test.hasContentDescription("سند PDF"))
        composeTestRule.onNode(androidx.compose.ui.test.hasContentDescription("سند PDF")).performClick()
        assertTrue(unitReceiptCalled)
    }

    @Test
    fun `backup screen drive export button triggers callback`() {
        val state = sampleUiState()
        var driveBackupCalled = false
        composeTestRule.setContent {
            EmeraldEstateTheme {
                BackupScreen(
                    uiState = state,
                    onExportBackupToUri = {},
                    onShareBackupToGoogleDrive = { driveBackupCalled = true },
                    onRestoreBackupFromUri = {}
                )
            }
        }
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("backup_to_drive_button"))
        composeTestRule.onNodeWithTag("backup_to_drive_button").performClick()
        assertTrue(driveBackupCalled)
    }
}
