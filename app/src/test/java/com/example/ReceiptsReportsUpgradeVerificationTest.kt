package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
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
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentOriginType
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentSequenceInfo
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.RiyadhDate
import com.example.domain.receipts.AmountInWordsConverter
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.QrCodeEncoder
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptExportQuality
import com.example.domain.receipts.ReceiptSectionBlock
import com.example.domain.receipts.ReceiptTemplateType
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportPeriodPreset
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.components.receipts.ReceiptTemplatePreviewCard
import com.example.ui.screens.CompanyInfoScreen
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.ReceiptAndReportCustomizationCard
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.ComprehensiveExcelReportGenerator
import com.example.utils.ComprehensivePdfReportGenerator
import com.example.utils.Formatters
import com.example.utils.ReceiptCanvasRenderer
import com.example.utils.ReportChartBitmapRenderer
import com.example.utils.ReportExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp", shadows = [ShadowTestPdfDocument::class])
class ReceiptsReportsUpgradeVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var settingsStore: SettingsDataStore
    private val openDbs = mutableListOf<AppDatabase>()
    private val dbNames = mutableListOf<String>()

    private fun dateMillis(y: Int, m: Int, d: Int): Long =
        RiyadhDate(y, m, d).toStartOfDayMillis() + 12 * 3_600_000L

    private fun createIsolatedRepo(prefix: String = "upgr"): Pair<AppDatabase, PropertyRepository> {
        val dbName = "${prefix}_${System.nanoTime()}.db"
        dbNames.add(dbName)
        val db = Room.databaseBuilder(app, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        openDbs.add(db)
        Migration13To14Executor.installIntegrityTriggers(db.openHelper.writableDatabase)
        return db to PropertyRepository(app, db, settingsStore)
    }

    private fun createDummyLogoFile(): File {
        val f = File(app.cacheDir, "test_logo_${System.nanoTime()}.png")
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.parseColor("#065F46"))
        FileOutputStream(f).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        return f
    }

    private fun sampleSettings(
        docLang: String = "AR",
        template: String = ReceiptTemplateType.MODERN_FINANCIAL.key,
        logoPath: String = ""
    ) = CompanySettings(
        officeName = "مكتب الأصالة العقارية",
        ownerName = "فيصل العتيبي",
        companyPhone = "0550009988",
        companyEmail = "finance@asala.sa",
        companyAddress = "الرياض - حي الياسمين",
        currencyCode = "SAR",
        currencySymbol = "ر.س",
        crNumber = "1010998877",
        vatNumber = "300556677800003",
        taxRatePercent = 15.0,
        languageCode = "ar",
        numberFormatMode = NumberFormatOption.LATIN.name,
        receiptTemplateStyle = template,
        receiptDocumentLanguage = docLang,
        reportDefaultLanguage = docLang,
        receiptShowLogo = logoPath.isNotBlank(),
        logoPath = logoPath,
        receiptShowTaxInfo = true,
        receiptShowVatBreakdown = true,
        receiptShowQrCode = true,
        receiptShowAmountInWords = true,
        receiptShowInstallmentNumber = true,
        receiptShowSignature = true,
        receiptShowRemainingBalance = true,
        receiptNumberPrefix = "AQR",
        receiptNumberPadding = 4,
        receiptNumberIncludeYear = true,
        receiptExportQuality = ReceiptExportQuality.HIGH.key
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        settingsStore = SettingsDataStore(app)
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
    }

    @After
    fun tearDown() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        openDbs.forEach { runCatching { it.close() } }
        openDbs.clear()
        dbNames.forEach { app.deleteDatabase(it) }
        dbNames.clear()
        runBlocking(Dispatchers.IO) { settingsStore.clearAllSettings() }
    }

    @Test
    fun `installment numbering partial payments remainder debt keep exact installmentCode and exclude adhoc`() = runBlocking {
        val (db, repo) = createIsolatedRepo("inst_num")
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الأفق", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "204", floor = "2", status = UnitStatus.OCCUPIED.name, rentAmount = 3500.0)
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "عبدالرحمن السديري",
                primaryPhone = "0551122334",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                rentAmount = 3500.0,
                paymentCycle = PaymentCycle.MONTHLY.name
            )
        )
        val scheduleId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-12",
                planSequence = 12,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 3, 1),
                baseAmountHalalas = 350_000L,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 700_000L
            )
        )
        val pay1Id = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-001",
                tenantId = tenantId,
                tenantNameSnapshot = "عبدالرحمن السديري",
                propertyId = propId,
                propertyNameSnapshot = "برج الأفق",
                unitId = unitId,
                unitNumberSnapshot = "204",
                category = PaymentCategory.RENT.name,
                amount = 3500.0,
                dueDateMillis = dateMillis(2026, 1, 1),
                paidDateMillis = dateMillis(2026, 1, 1),
                status = PaymentStatus.PAID.name,
                scheduleId = scheduleId
            )
        )
        val pay2Id = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-002",
                tenantId = tenantId,
                tenantNameSnapshot = "عبدالرحمن السديري",
                propertyId = propId,
                propertyNameSnapshot = "برج الأفق",
                unitId = unitId,
                unitNumberSnapshot = "204",
                category = PaymentCategory.RENT.name,
                amount = 3500.0,
                dueDateMillis = dateMillis(2026, 2, 1),
                status = PaymentStatus.PENDING.name,
                scheduleId = scheduleId
            )
        )
        val adhocId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "FEE-777",
                tenantId = tenantId,
                tenantNameSnapshot = "عبدالرحمن السديري",
                propertyId = propId,
                propertyNameSnapshot = "برج الأفق",
                unitId = unitId,
                unitNumberSnapshot = "204",
                category = PaymentCategory.OTHER_FEE.name,
                amount = 500.0,
                dueDateMillis = dateMillis(2026, 2, 10),
                paidDateMillis = dateMillis(2026, 2, 10),
                status = PaymentStatus.PAID.name
            )
        )
        val inst1Id = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-12-1",
                scheduleId = scheduleId,
                scheduleKey = "SCH-12",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "عبدالرحمن السديري",
                periodIndex = 1,
                dueDateIso = "2026-01-01",
                dueDateMillis = dateMillis(2026, 1, 1),
                periodStartMillis = dateMillis(2026, 1, 1),
                periodEndMillis = dateMillis(2026, 1, 31),
                expectedHalalas = 350_000L,
                collectedHalalas = 350_000L,
                status = InstallmentStatus.PAID.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name,
                legacyPaymentId = pay1Id
            )
        )
        val inst2Id = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-12-2",
                scheduleId = scheduleId,
                scheduleKey = "SCH-12",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "عبدالرحمن السديري",
                periodIndex = 2,
                dueDateIso = "2026-02-01",
                dueDateMillis = dateMillis(2026, 2, 1),
                periodStartMillis = dateMillis(2026, 2, 1),
                periodEndMillis = dateMillis(2026, 2, 28),
                expectedHalalas = 350_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                originType = InstallmentOriginType.NEW_SCHEDULE.name,
                legacyPaymentId = pay2Id
            )
        )
        db.paymentDao().updatePayment(db.paymentDao().getAllPaymentsOnce().first { it.id == pay1Id }.copy(installmentId = inst1Id, installmentCode = "12/1"))
        db.paymentDao().updatePayment(db.paymentDao().getAllPaymentsOnce().first { it.id == pay2Id }.copy(installmentId = inst2Id, installmentCode = "12/2"))

        val seqRes = PaymentSequenceResolver.resolve(
            payments = db.paymentDao().getAllPaymentsOnce(),
            schedules = db.paymentScheduleDao().getAllSchedulesOnce(),
            installments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            customSchedules = emptyList()
        )
        assertEquals("12/1", seqRes.sequenceForPayment(pay1Id)?.installmentCode())
        assertEquals("12/2", seqRes.sequenceForPayment(pay2Id)?.installmentCode())
        assertEquals("", seqRes.sequenceForPayment(adhocId)?.installmentCode().orEmpty())

        // Ad-hoc receipt doc must NOT fabricate an installment number
        val adhocDoc = ReceiptDocumentBuilder.build(
            payment = db.paymentDao().getAllPaymentsOnce().first { it.id == adhocId },
            settings = sampleSettings(),
            sequenceInfo = seqRes.sequenceForPayment(adhocId)
        )
        assertEquals("", adhocDoc.installmentCode)
        assertEquals("", adhocDoc.installmentLabel)

        // Partial payment on installment 2 -> partial receipt + remainder debt share "12/2" with unique receipt numbers
        val pay2 = db.paymentDao().getAllPaymentsOnce().first { it.id == pay2Id }
        val result = repo.confirmPaymentsUnified(
            sourcePayments = listOf(pay2),
            extraItems = emptyList(),
            isPartial = true,
            paidAmount = 1500.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            userNotes = "دفعة أولى من القسط"
        )
        assertEquals("12/2", result.paidReceipt.installmentCode)
        assertNotNull(result.createdDebt)
        val debt = result.createdDebt!!
        assertEquals("12/2", debt.installmentCode)
        assertEquals(2000.0, debt.amount, 0.01)
        assertNotEquals(result.paidReceipt.receiptNumber, debt.receiptNumber)
        assertTrue(debt.receiptNumber.startsWith("DEBT-"))
    }

    @Test
    fun `all 3 receipt templates render valid pdf png vat math logo and non-transposed qr`() = runBlocking {
        val logoFile = createDummyLogoFile()
        try {
            val settings = sampleSettings(docLang = "AR", logoPath = logoFile.absolutePath)
            val payment = PaymentEntity(
                id = 501L,
                receiptNumber = "AQR-2026-0501",
                tenantId = 10L,
                tenantNameSnapshot = "نايف الشمري",
                propertyId = 1L,
                propertyNameSnapshot = "برج النخيل",
                unitId = 2L,
                unitNumberSnapshot = "305",
                category = PaymentCategory.RENT.name,
                amount = 1150.0,
                dueDateMillis = dateMillis(2026, 3, 1),
                paidDateMillis = dateMillis(2026, 3, 1),
                status = PaymentStatus.PAID.name,
                paymentMethod = PaymentMethod.MADA.name,
                notes = "سداد شامل الضريبة",
                scheduleId = 1L,
                installmentId = 2L,
                installmentCode = "12/2",
                issuedByName = "خالد المحاسب"
            )
            val seqInfo = PaymentSequenceInfo(index = 2, total = 4, planSequence = 12)
            val tenant = TenantEntity(
                id = 10L,
                fullName = "نايف الشمري",
                primaryPhone = "0501234567",
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                rentAmount = 1150.0
            )

            // QR orientation & bitmap consistency check
            val qr = QrCodeEncoder.encode("AQARPLUS|AQR-2026-0501|1150.00|SAR")
            assertTrue(qr.size >= 21)
            var foundAsymmetric = false
            var sampleX = -1
            var sampleY = -1
            for (y in 9 until qr.size - 9) {
                for (x in 9 until qr.size - 9) {
                    if (qr.isDark(x, y) != qr.isDark(y, x)) {
                        foundAsymmetric = true
                        sampleX = x
                        sampleY = y
                        break
                    }
                }
                if (foundAsymmetric) break
            }
            assertTrue("QR payload must contain non-symmetric data modules", foundAsymmetric)
            // Verify 3 finder patterns + white inner rings exist at exact (col=x, row=y) positions
            assertTrue(qr.isDark(3, 3) && qr.isDark(qr.size - 4, 3) && qr.isDark(3, qr.size - 4))
            assertFalse(qr.isDark(1, 1) || qr.isDark(qr.size - 2, 1) || qr.isDark(1, qr.size - 2))
            val qrBmp = qr.toBitmap(pixelSize = 330, darkColor = Color.BLACK, lightColor = Color.WHITE, quietModules = 2)
            assertEquals(330, qrBmp.width)
            assertEquals(330, qrBmp.height)
            qrBmp.recycle()

            for (template in ReceiptTemplateType.entries) {
                val docData = ReceiptDocumentBuilder.build(
                    payment = payment,
                    settings = settings,
                    sequenceInfo = seqInfo,
                    tenant = tenant,
                    remainingBalanceAmount = 2350.0,
                    activeEmployeeName = "خالد المحاسب",
                    templateOverride = template,
                    languageOverride = DocumentLanguage.ARABIC
                )
                val vat = docData.vatBreakdown
                assertNotNull(vat)
                assertTrue(vat!!.subtotalFormatted.contains("1,000"))
                assertTrue(vat.vatAmountFormatted.contains("150"))
                assertEquals("12/2", docData.installmentCode)
                assertEquals("خالد المحاسب", docData.issuedByName)

                val pdfFile = ReportExporter.generateSingleReceiptPdf(
                    context = app,
                    settings = settings,
                    payment = payment,
                    sequenceInfo = seqInfo,
                    tenant = tenant,
                    remainingBalanceAmount = 2350.0,
                    activeEmployeeName = "خالد المحاسب",
                    templateOverride = template,
                    languageOverride = DocumentLanguage.BILINGUAL
                )
                assertTrue(pdfFile.exists() && pdfFile.length() > 100L)
                assertTrue(pdfFile.readText().startsWith("%PDF-1.4"))
                pdfFile.delete()

                val pngFile = ReportExporter.generateSingleReceiptImage(
                    context = app,
                    settings = settings,
                    payment = payment,
                    sequenceInfo = seqInfo,
                    tenant = tenant,
                    remainingBalanceAmount = 2350.0,
                    activeEmployeeName = "خالد المحاسب",
                    templateOverride = template,
                    languageOverride = DocumentLanguage.ENGLISH,
                    asJpeg = false
                )
                assertTrue(pngFile.exists() && pngFile.length() > 1024L)
                val header = pngFile.inputStream().use { ByteArray(4).apply { it.read(this) } }
                assertEquals(0x89.toByte(), header[0])
                assertEquals(0x50.toByte(), header[1])
                assertEquals(0x4E.toByte(), header[2])
                assertEquals(0x47.toByte(), header[3])
                val decoded = BitmapFactory.decodeFile(pngFile.absolutePath)
                assertNotNull(decoded)
                assertEquals(ReceiptExportQuality.HIGH.imageWidthPx, decoded.width)
                decoded.recycle()
                pngFile.delete()
            }
        } finally {
            logoFile.delete()
        }
    }

    @Test
    fun `bilingual localization and amount in words preserve Arabic English and Bilingual without mutating global Formatters`() {
        Formatters.configure("YYYY_MM_DD", NumberFormatOption.LATIN.name, "ar")
        val arWords = AmountInWordsConverter.toArabicWords(1250.50, "SAR", "ر.س")
        val enWords = AmountInWordsConverter.toEnglishWords(1250.50, "SAR", "ر.س")
        assertTrue(arWords.contains("ريال") && arWords.contains("هللة"))
        assertTrue(enWords.contains("One Thousand") && enWords.contains("Halalas"))

        val baseSettings = sampleSettings()
        val samplePayment = PaymentEntity(
            id = 99L,
            receiptNumber = "REC-099",
            tenantNameSnapshot = "سارة الحربي",
            propertyNameSnapshot = "الواحة",
            unitNumberSnapshot = "101",
            amount = 2000.0,
            dueDateMillis = dateMillis(2026, 5, 1),
            paidDateMillis = dateMillis(2026, 5, 1),
            status = PaymentStatus.PAID.name
        )

        val arDoc = ReceiptDocumentBuilder.build(samplePayment, baseSettings, languageOverride = DocumentLanguage.ARABIC)
        val enDoc = ReceiptDocumentBuilder.build(samplePayment, baseSettings, languageOverride = DocumentLanguage.ENGLISH)
        val biDoc = ReceiptDocumentBuilder.build(samplePayment, baseSettings, languageOverride = DocumentLanguage.BILINGUAL)

        assertTrue(arDoc.formatting.isRtl)
        assertEquals("سند قبض مالي", arDoc.receiptTitle)
        assertFalse(enDoc.formatting.isRtl)
        assertEquals("Payment Receipt", enDoc.receiptTitle)
        assertTrue(biDoc.formatting.isRtl)
        assertEquals("سند قبض مالي | Payment Receipt", biDoc.receiptTitle)
        assertEquals("1,234", Formatters.formatNumber(1234.0))
    }

    @Test
    fun `reports analytics engine exports pdf xlsx charts and large portfolio under budget with 100pct reconciliation`() = runBlocking {
        val now = dateMillis(2026, 6, 15)
        val props = (1..4).map { i -> PropertyEntity(id = i.toLong(), name = "عقار $i", location = "الرياض") }
        val units = (1..8).map { i ->
            UnitEntity(
                id = i.toLong(),
                propertyId = ((i - 1) / 2 + 1).toLong(),
                unitNumber = "U-$i",
                floor = "1",
                status = if (i <= 6) UnitStatus.OCCUPIED.name else UnitStatus.VACANT.name,
                rentAmount = 3000.0
            )
        }
        val tenants = (1..6).map { i ->
            TenantEntity(
                id = i.toLong(),
                fullName = "مستأجر $i",
                primaryPhone = "05500000$i",
                propertyId = ((i - 1) / 2 + 1).toLong(),
                unitId = i.toLong(),
                leaseStartMillis = dateMillis(2025, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                rentAmount = 3000.0,
                isActive = true
            )
        }
        val payments = mutableListOf<PaymentEntity>()
        for (i in 1..220) {
            val month = ((i - 1) % 6) + 1
            val day = ((i - 1) % 25) + 1
            val propIdx = ((i - 1) % 4) + 1
            val unitIdx = ((i - 1) % 6) + 1
            val status = when {
                i % 10 == 0 -> PaymentStatus.OVERDUE
                i % 7 == 0 -> PaymentStatus.PENDING
                else -> PaymentStatus.PAID
            }
            val dueMs = dateMillis(2026, month, day)
            payments += PaymentEntity(
                id = i.toLong(),
                receiptNumber = "BULK-$i",
                tenantId = unitIdx.toLong(),
                tenantNameSnapshot = "مستأجر $unitIdx",
                propertyId = propIdx.toLong(),
                propertyNameSnapshot = "عقار $propIdx",
                unitId = unitIdx.toLong(),
                unitNumberSnapshot = "U-$unitIdx",
                category = PaymentCategory.RENT.name,
                amount = 1000.0 + (i % 5) * 100.0,
                dueDateMillis = if (status == PaymentStatus.OVERDUE) dateMillis(2026, 4, 1) else dueMs,
                paidDateMillis = if (status == PaymentStatus.PAID) dueMs else null,
                status = status.name,
                paymentMethod = if (i % 2 == 0) PaymentMethod.BANK_TRANSFER.name else PaymentMethod.MADA.name,
                issuedByName = "فريق التحصيل"
            )
        }
        // Add a 2025 record to verify period filtering
        payments += PaymentEntity(
            id = 999L,
            receiptNumber = "OLD-2025",
            tenantId = 1L,
            tenantNameSnapshot = "مستأجر 1",
            propertyId = 1L,
            propertyNameSnapshot = "عقار 1",
            unitId = 1L,
            unitNumberSnapshot = "U-1",
            category = PaymentCategory.RENT.name,
            amount = 9000.0,
            dueDateMillis = dateMillis(2025, 11, 1),
            paidDateMillis = dateMillis(2025, 11, 1),
            status = PaymentStatus.PAID.name
        )
        val expenses = (1..40).map { i ->
            ExpenseEntity(
                id = i.toLong(),
                propertyId = ((i - 1) % 4 + 1).toLong(),
                unitId = ((i - 1) % 6 + 1).toLong(),
                title = "صيانة $i",
                category = ExpenseCategory.MAINTENANCE.name,
                amount = 250.0,
                dateMillis = dateMillis(2026, ((i - 1) % 6) + 1, 12),
                status = if (i % 4 == 0) ExpenseStatus.PENDING.name else ExpenseStatus.PAID.name
            )
        }
        val legal = listOf(
            LegalActionEntity(
                id = 1L,
                tenantId = 2L,
                propertyId = 1L,
                unitId = 2L,
                actionType = LegalActionType.ENFORCEMENT_REQUEST.name,
                status = LegalActionStatus.IN_PROGRESS.name,
                title = "مطالبة تنفيذية",
                claimedAmount = 5000.0,
                actionDateMillis = dateMillis(2026, 5, 10)
            )
        )
        val seqRes = PaymentSequenceResolver.resolve(payments, emptyList(), emptyList(), emptyList(), emptyList())

        val startMs = System.currentTimeMillis()
        val snap2026 = ReportsAnalyticsEngine.build(
            properties = props,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = emptyList(),
            scheduledInstallments = emptyList(),
            paymentCollections = emptyList(),
            legalActions = legal,
            sequenceResolution = seqRes,
            filter = ReportPeriodFilter(preset = ReportPeriodPreset.SPECIFIC_YEAR, year = 2026)
        )
        assertTrue(snap2026.reconciliation.isReconciled)
        assertEquals(220, snap2026.kpis.paymentsCount)
        assertEquals(40, snap2026.filteredExpenses.size)
        assertEquals(1, snap2026.legalSummary.totalProcedures)
        assertTrue(snap2026.agingBuckets.sumOf { it.amount } > 0.0)

        val snap2025 = ReportsAnalyticsEngine.build(
            properties = props,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = emptyList(),
            scheduledInstallments = emptyList(),
            paymentCollections = emptyList(),
            legalActions = legal,
            sequenceResolution = seqRes,
            filter = ReportPeriodFilter(preset = ReportPeriodPreset.SPECIFIC_YEAR, year = 2025)
        )
        assertEquals(9000.0, snap2025.kpis.collectedTotal, 0.01)

        val snapMarch = ReportsAnalyticsEngine.build(
            properties = props,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = emptyList(),
            scheduledInstallments = emptyList(),
            paymentCollections = emptyList(),
            legalActions = legal,
            sequenceResolution = seqRes,
            filter = ReportPeriodFilter(preset = ReportPeriodPreset.SPECIFIC_MONTH, year = 2026, monthOneBased = 3)
        )
        assertTrue(snapMarch.kpis.paymentsCount in 1..60)

        val snapCustom = ReportsAnalyticsEngine.build(
            properties = props,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            paymentSchedules = emptyList(),
            scheduledInstallments = emptyList(),
            paymentCollections = emptyList(),
            legalActions = legal,
            sequenceResolution = seqRes,
            filter = ReportPeriodFilter(
                preset = ReportPeriodPreset.CUSTOM_RANGE,
                customStartMillis = dateMillis(2026, 1, 1),
                customEndMillis = dateMillis(2026, 3, 31)
            )
        )
        assertTrue(snapCustom.kpis.paymentsCount < snap2026.kpis.paymentsCount)

        // Chart bitmap generation + PDF + XLSX across languages
        val settings = sampleSettings()
        val fmt = DocumentFormattingContext.forReport(settings, DocumentLanguage.BILINGUAL)
        val fonts = ReceiptCanvasRenderer.resolveFonts(app, settings)
        val chartBmp = ReportChartBitmapRenderer.renderMonthlyCashflowBitmap(snap2026, fmt, fonts)
        assertEquals(1080, chartBmp.width)
        chartBmp.recycle()

        val pdfBi = ComprehensivePdfReportGenerator.generate(app, settings, snap2026, seqRes, DocumentLanguage.BILINGUAL)
        val pdfEn = ComprehensivePdfReportGenerator.generate(app, settings, snap2026, seqRes, DocumentLanguage.ENGLISH)
        assertTrue(pdfBi.exists() && pdfBi.readText().startsWith("%PDF-1.4"))
        assertTrue(pdfEn.exists() && pdfEn.readText().startsWith("%PDF-1.4"))
        pdfBi.delete()
        pdfEn.delete()

        val xlsxBi = ComprehensiveExcelReportGenerator.generate(app, settings, snap2026, seqRes, tenants, DocumentLanguage.BILINGUAL)
        assertTrue(xlsxBi.exists() && xlsxBi.length() > 1000L)
        val xmlEntries = linkedMapOf<String, ByteArray>()
        ZipInputStream(xlsxBi.inputStream()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                xmlEntries[entry.name] = zin.readBytes()
                zin.closeEntry()
            }
        }
        assertTrue(xmlEntries.containsKey("[Content_Types].xml"))
        assertTrue(xmlEntries.containsKey("xl/workbook.xml"))
        assertTrue(xmlEntries.keys.count { it.startsWith("xl/worksheets/sheet") } >= 6)
        val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        xmlEntries.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }.forEach { (name, bytes) ->
            val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
            assertNotNull("XML entry $name must parse cleanly", doc)
        }
        xlsxBi.delete()

        val elapsed = System.currentTimeMillis() - startMs
        assertTrue("Large portfolio analytics + PDF + XLSX took too long: ${elapsed}ms", elapsed < 15_000L)
    }

    @Test
    fun `backup json and restore preserve planSequence installmentCode issuedByName and receipt customization settings`() = runBlocking {
        val (srcDb, _) = createIsolatedRepo("v18_src")
        val propId = srcDb.propertyDao().insertProperty(PropertyEntity(name = "مجمع الواحة", location = "جدة"))
        val unitId = srcDb.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "A1", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2500.0)
        )
        val tenantId = srcDb.tenantDao().insertTenant(
            TenantEntity(
                fullName = "فهد الدوسري",
                primaryPhone = "0554433221",
                propertyId = propId,
                unitId = unitId,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                rentAmount = 2500.0
            )
        )
        val schId = srcDb.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "SCH-77",
                planSequence = 77,
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = dateMillis(2026, 1, 1),
                leaseEndMillis = dateMillis(2026, 12, 31),
                baseAmountHalalas = 250_000L,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 3_000_000L
            )
        )
        val instId = srcDb.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "INST-77-3",
                scheduleId = schId,
                scheduleKey = "SCH-77",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "فهد الدوسري",
                periodIndex = 3,
                dueDateIso = "2026-03-01",
                dueDateMillis = dateMillis(2026, 3, 1),
                periodStartMillis = dateMillis(2026, 3, 1),
                periodEndMillis = dateMillis(2026, 3, 31),
                expectedHalalas = 250_000L,
                collectedHalalas = 250_000L,
                status = InstallmentStatus.PAID.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name
            )
        )
        srcDb.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "AQR-2026-0077",
                tenantId = tenantId,
                tenantNameSnapshot = "فهد الدوسري",
                propertyId = propId,
                propertyNameSnapshot = "مجمع الواحة",
                unitId = unitId,
                unitNumberSnapshot = "A1",
                amount = 2500.0,
                dueDateMillis = dateMillis(2026, 3, 1),
                paidDateMillis = dateMillis(2026, 3, 1),
                status = PaymentStatus.PAID.name,
                scheduleId = schId,
                installmentId = instId,
                installmentCode = "77/3",
                issuedByName = "سالم المشرف"
            )
        )

        val customOrder = "${ReceiptSectionBlock.AMOUNT_HIGHLIGHT.key},${ReceiptSectionBlock.HEADER_BRANDING.key},${ReceiptSectionBlock.QR_AND_SIGNATURES.key}"
        val richSettings = sampleSettings(docLang = "BILINGUAL", template = ReceiptTemplateType.EXECUTIVE_PROFESSIONAL.key).copy(
            receiptCurrencyFormat = "SYMBOL_AND_CODE",
            receiptDefaultShareFormat = "IMAGE",
            receiptElementOrderJoined = customOrder,
            receiptExportQuality = ReceiptExportQuality.ULTRA.key
        )
        val snapshot = BackupSnapshot(
            exportedAtMillis = dateMillis(2026, 6, 1),
            settings = richSettings,
            properties = srcDb.propertyDao().getAllPropertiesOnce(),
            units = srcDb.unitDao().getAllUnitsOnce(),
            tenants = srcDb.tenantDao().getAllTenantsOnce(),
            customSchedules = emptyList(),
            payments = srcDb.paymentDao().getAllPaymentsOnce(),
            expenses = emptyList(),
            paymentSchedules = srcDb.paymentScheduleDao().getAllSchedulesOnce(),
            scheduledInstallments = srcDb.scheduledInstallmentDao().getAllInstallmentsOnce()
        )
        val json = BackupManager.encodeToJson(snapshot)
        val decoded = BackupManager.decodeFromJson(json)
        val (dstDb, dstRepo) = createIsolatedRepo("v18_dst")
        dstRepo.restoreBackupSnapshot(decoded)

        val restoredSettings = dstRepo.companySettings.first()
        assertEquals(ReceiptTemplateType.EXECUTIVE_PROFESSIONAL.key, restoredSettings.receiptTemplateStyle)
        assertEquals("BILINGUAL", restoredSettings.receiptDocumentLanguage)
        assertEquals("BILINGUAL", restoredSettings.reportDefaultLanguage)
        assertEquals("AQR", restoredSettings.receiptNumberPrefix)
        assertEquals(ReceiptExportQuality.ULTRA.key, restoredSettings.receiptExportQuality)
        assertEquals("IMAGE", restoredSettings.receiptDefaultShareFormat)
        assertEquals("SYMBOL_AND_CODE", restoredSettings.receiptCurrencyFormat)

        val restoredSchedules = dstDb.paymentScheduleDao().getAllSchedulesOnce()
        assertEquals(1, restoredSchedules.size)
        assertEquals(77, restoredSchedules.first().planSequence)

        val restoredPayments = dstDb.paymentDao().getAllPaymentsOnce()
        assertEquals(1, restoredPayments.size)
        assertEquals("77/3", restoredPayments.first().installmentCode)
        assertEquals("سالم المشرف", restoredPayments.first().issuedByName)
        assertEquals(restoredSchedules.first().id, restoredPayments.first().scheduleId)
    }

    @Test
    fun `upgraded compose screens render receipt templates customization studio and period reports cleanly`() {
        val settings = sampleSettings(docLang = "AR")
        val state = MainUiState(
            settings = settings,
            properties = listOf(PropertyEntity(id = 1L, name = "برج العليا", location = "الرياض")),
            units = listOf(UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)),
            tenants = listOf(TenantEntity(id = 20L, fullName = "عمر السبيعي", primaryPhone = "0551122334", propertyId = 1L, unitId = 10L, leaseStartMillis = dateMillis(2026, 1, 1), leaseEndMillis = dateMillis(2026, 12, 31), rentAmount = 3000.0)),
            payments = listOf(
                PaymentEntity(
                    id = 30L,
                    receiptNumber = "AQR-2026-0030",
                    tenantId = 20L,
                    tenantNameSnapshot = "عمر السبيعي",
                    propertyId = 1L,
                    propertyNameSnapshot = "برج العليا",
                    unitId = 10L,
                    unitNumberSnapshot = "101",
                    amount = 3000.0,
                    dueDateMillis = dateMillis(2026, 3, 1),
                    paidDateMillis = dateMillis(2026, 3, 1),
                    status = PaymentStatus.PAID.name,
                    installmentCode = "1/1",
                    issuedByName = "فيصل العتيبي"
                )
            ),
            metrics = DashboardMetrics()
        )

        var exportedFilter: ReportPeriodFilter? = null
        var exportedLang: DocumentLanguage? = null
        var excelExported = false

        composeRule.setContent {
            EmeraldEstateTheme {
                ReportsScreen(
                    uiState = state,
                    onExportPdf = { _, _ -> },
                    onExportContractsPdf = { _, _ -> },
                    onExportExcel = { _ -> },
                    onExportComprehensivePdf = { filter, docLang, _, _ ->
                        exportedFilter = filter
                        exportedLang = docLang
                    },
                    onExportComprehensiveExcel = { _, _, _ -> excelExported = true }
                )
            }
        }
        assertEquals(0, composeRule.onAllNodes(hasTestTag("reports_period_preset_SPECIFIC_MONTH")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("reports_export_pdf")).fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("reports_topbar_period_lang_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_period_preset_SPECIFIC_MONTH").performScrollTo().performClick()
        composeRule.onNodeWithTag("reports_doc_lang_BILINGUAL").performScrollTo().performClick()
        composeRule.onNodeWithTag("reports_period_lang_apply_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val listNode = composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
        listNode.performScrollToNode(hasTestTag("reports_reconciliation_card"))
        composeRule.onNodeWithTag("reports_reconciliation_card").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("chart_monthly_cashflow"))
        composeRule.onNodeWithTag("chart_monthly_cashflow").assertIsDisplayed()

        composeRule.onNodeWithTag("reports_topbar_export_share_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_export_pdf").performScrollTo().performClick()
        composeRule.onNodeWithTag("reports_export_excel").performScrollTo().performClick()

        assertEquals(ReportPeriodPreset.SPECIFIC_MONTH, exportedFilter?.preset)
        assertEquals(DocumentLanguage.BILINGUAL, exportedLang)
        assertTrue(excelExported)
    }

    @Test
    fun `reports screen unified top bar back button custom range date picker and exporting disabled states`() {
        val baseState = MainUiState(
            settings = sampleSettings(docLang = "AR").copy(languageCode = "ar"),
            properties = listOf(PropertyEntity(id = 1L, name = "برج العليا", location = "الرياض")),
            units = listOf(UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)),
            tenants = listOf(TenantEntity(id = 20L, fullName = "عمر السبيعي", primaryPhone = "0551122334", propertyId = 1L, unitId = 10L, leaseStartMillis = dateMillis(2026, 1, 1), leaseEndMillis = dateMillis(2026, 12, 31), rentAmount = 3000.0)),
            metrics = DashboardMetrics(),
            isExporting = true
        )
        var backClicked = false
        var exportClickedWhileLoading = false

        composeRule.setContent {
            EmeraldEstateTheme {
                ReportsScreen(
                    uiState = baseState,
                    onExportPdf = { _, _ -> exportClickedWhileLoading = true },
                    onExportContractsPdf = { _, _ -> exportClickedWhileLoading = true },
                    onExportExcel = { _ -> exportClickedWhileLoading = true },
                    onExportLegalPdf = { _, _ -> exportClickedWhileLoading = true },
                    onBack = { backClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("التقارير والتحليلات").assertIsDisplayed()
        composeRule.onNodeWithTag("reports_back_button").assertIsDisplayed().performClick()
        assertTrue(backClicked)

        // Verify custom range opens shared EmeraldDatePickerDialog via unified ReportSecondaryActionButton
        composeRule.onNodeWithTag("reports_topbar_period_lang_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_period_lang_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("reports_period_preset_CUSTOM_RANGE").performScrollTo().performClick()
        composeRule.onNodeWithTag("reports_custom_start_date").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_picker_confirm_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_custom_end_date").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_picker_confirm_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_period_lang_apply_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        // Verify all export buttons are disabled while isExporting == true
        composeRule.onNodeWithTag("reports_topbar_export_share_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_export_share_sheet").assertIsDisplayed()
        listOf(
            "reports_export_pdf",
            "reports_export_contracts_pdf",
            "reports_email_pdf",
            "reports_email_contracts_pdf",
            "reports_export_excel",
            "reports_export_legal_pdf"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsNotEnabled()
        }
        assertTrue(!exportClickedWhileLoading)
    }

    @Test
    fun `receipt template preview cards and customization studio save template selection`() {
        val settings = sampleSettings(docLang = "BILINGUAL")
        val payment = PaymentEntity(
            id = 88L,
            receiptNumber = "AQR-2026-0088",
            tenantNameSnapshot = "يوسف المري",
            propertyNameSnapshot = "مجمع النور",
            unitNumberSnapshot = "B2",
            amount = 2300.0,
            dueDateMillis = dateMillis(2026, 4, 1),
            paidDateMillis = dateMillis(2026, 4, 1),
            status = PaymentStatus.PAID.name,
            installmentCode = "5/2"
        )
        var savedSettings: CompanySettings? = null

        composeRule.setContent {
            EmeraldEstateTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ReceiptTemplateType.entries.forEach { tpl ->
                        ReceiptTemplatePreviewCard(
                            data = ReceiptDocumentBuilder.build(
                                payment = payment,
                                settings = settings,
                                templateOverride = tpl,
                                languageOverride = DocumentLanguage.BILINGUAL
                            )
                        )
                    }
                    ReceiptAndReportCustomizationCard(
                        settings = settings,
                        onSaveReceiptAndReportPrefs = { _, _, _, _, _, _, _, _, _ -> },
                        onSaveFullCustomization = { savedSettings = it },
                        onRestoreDefaults = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("receipt_preview_EXECUTIVE_PROFESSIONAL").assertExists()
        assertTrue(composeRule.onAllNodes(hasTestTag("receipt_preview_MODERN_FINANCIAL")).fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("receipt_preview_MOBILE_VERTICAL").assertExists()
        composeRule.onNodeWithTag("receipt_customization_studio_card").assertExists()
        composeRule.onNodeWithTag("receipt_style_EXECUTIVE_PROFESSIONAL").performScrollTo().performClick()
        composeRule.onNodeWithTag("save_receipt_customization_button").performScrollTo().performClick()
        assertEquals(ReceiptTemplateType.EXECUTIVE_PROFESSIONAL.key, savedSettings?.receiptTemplateStyle)
    }

    @Test
    fun `receipt customization studio is excluded from CompanyInfoScreen`() {
        val settings = sampleSettings(docLang = "BILINGUAL").copy(
            receiptTemplateStyle = ReceiptTemplateType.EXECUTIVE_PROFESSIONAL.key
        )

        composeRule.setContent {
            EmeraldEstateTheme {
                CompanyInfoScreen(
                    settings = settings,
                    onUploadLogo = {},
                    onRemoveLogo = {},
                    onSaveCompanyInfo = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSaveLeadRoutingSettings = { _, _ -> },
                    onSaveReceiptAndReportPrefs = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("receipt_customization_studio_card")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("receipt_style_EXECUTIVE_PROFESSIONAL")).fetchSemanticsNodes().size)
    }

    @Test
    fun `financials receipt preview uses Settings directly without template or language selectors`() {
        val settings = sampleSettings(docLang = "BILINGUAL").copy(
            receiptTemplateStyle = ReceiptTemplateType.EXECUTIVE_PROFESSIONAL.key
        )
        val payment = PaymentEntity(
            id = 99L,
            receiptNumber = "AQR-2026-0099",
            tenantNameSnapshot = "فهد العتيبي",
            propertyNameSnapshot = "برج النخيل",
            unitNumberSnapshot = "A1",
            amount = 2500.0,
            dueDateMillis = dateMillis(2026, 4, 1),
            paidDateMillis = dateMillis(2026, 4, 1),
            status = PaymentStatus.PAID.name
        )

        composeRule.setContent {
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = MainUiState(
                        settings = settings,
                        payments = listOf(payment),
                        metrics = DashboardMetrics()
                    ),
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onDeletePayment = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportPdf = {},
                    onExportExcel = {},
                    onExportSingleReceiptPdf = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("payment_card_99"))
        composeRule.onNodeWithTag("payment_card_99").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("receipt_preview_share_pdf_button").assertExists()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("receipt_style_EXECUTIVE_PROFESSIONAL")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("receipt_doc_lang_AR")).fetchSemanticsNodes().size)
    }
}
