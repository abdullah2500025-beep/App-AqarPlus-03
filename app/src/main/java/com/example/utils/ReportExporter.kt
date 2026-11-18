package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.CalendarContract
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ReportExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    suspend fun generateFinancialReportPdf(
        context: Context,
        settings: CompanySettings,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity> = emptyList()
    ): File = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas
        var pageNumber = 1

        val emeraldPaint = Paint().apply {
            color = Color.parseColor("#146342")
            style = Paint.Style.FILL
        }
        val lightEmeraldBg = Paint().apply {
            color = Color.parseColor("#ECFDF5")
            style = Paint.Style.FILL
        }
        val cardBorderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val rowAltPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val headerSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 11f
            textAlign = Paint.Align.RIGHT
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 10.5f
            textAlign = Paint.Align.RIGHT
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
        }

        canvas.drawRoundRect(
            RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 102f),
            12f,
            12f,
            emeraldPaint
        )

        val logoBitmap = if (settings.receiptShowLogo) loadBitmap(settings.logoPath) else null
        if (logoBitmap != null) {
            val logoSize = 64f
            val dest = RectF(
                MARGIN + 16f,
                MARGIN + 18f,
                MARGIN + 16f + logoSize,
                MARGIN + 18f + logoSize
            )
            canvas.drawBitmap(logoBitmap, null, dest, null)
            logoBitmap.recycle()
        }

        val textRight = PAGE_WIDTH - MARGIN - 16f
        canvas.drawText(
            settings.officeName.ifBlank { "تقرير إدارة العقارات" },
            textRight,
            MARGIN + 32f,
            titlePaint
        )
        canvas.drawText(
            "التقرير المالي الشامل وسجل السندات والصيانة  •  ${Formatters.formatDate(System.currentTimeMillis())}",
            textRight,
            MARGIN + 52f,
            headerSubPaint
        )
        val regInfo = if (settings.receiptShowTaxInfo) {
            listOfNotNull(
                settings.crNumber.takeIf { it.isNotBlank() }?.let { "س.ت: $it" },
                settings.vatNumber.takeIf { it.isNotBlank() }?.let { "ضريبي: $it" },
                settings.companyPhone.takeIf { it.isNotBlank() }?.let { "هاتف: $it" }
            ).joinToString("  |  ")
        } else {
            settings.companyPhone.takeIf { it.isNotBlank() }?.let { "هاتف: $it" } ?: ""
        }
        if (regInfo.isNotBlank()) {
            canvas.drawText(regInfo, textRight, MARGIN + 72f, headerSubPaint)
        }
        if (settings.companyAddress.isNotBlank()) {
            canvas.drawText(settings.companyAddress, textRight, MARGIN + 90f, headerSubPaint)
        }

        var y = MARGIN + 122f

        val paidTotal = payments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
        val pendingTotal = payments.filter { it.statusEnum == PaymentStatus.PENDING }.sumOf { it.amount }
        val overdueTotal = payments.filter { it.statusEnum == PaymentStatus.OVERDUE }.sumOf { it.amount }
        val expensesTotal = expenses.sumOf { it.amount }
        val netTotal = paidTotal - expensesTotal
        val cur = settings.currencySymbol

        if (settings.reportShowSummaryCards) {
            canvas.drawText("ملخص المحفظة المالية والعقارية", PAGE_WIDTH - MARGIN, y, sectionPaint)
            y += 10f

            val boxRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 86f)
            canvas.drawRoundRect(boxRect, 8f, 8f, lightEmeraldBg)
            canvas.drawRoundRect(boxRect, 8f, 8f, cardBorderPaint)

            val col1X = PAGE_WIDTH - MARGIN - 14f
            val col2X = PAGE_WIDTH / 2f + 10f
            canvas.drawText("إجمالي المحصل: ${Formatters.formatAmount(paidTotal, cur)}", col1X, y + 22f, bodyPaint)
            canvas.drawText("الصيانات والمصاريف: ${Formatters.formatAmount(expensesTotal, cur)}", col1X, y + 42f, bodyPaint)
            canvas.drawText("صافي الدخل المحصل: ${Formatters.formatAmount(netTotal, cur)}", col1X, y + 62f, bodyPaint)

            canvas.drawText("المبالغ المعلقة: ${Formatters.formatAmount(pendingTotal, cur)}", col2X, y + 22f, bodyPaint)
            canvas.drawText("المتأخرات: ${Formatters.formatAmount(overdueTotal, cur)}", col2X, y + 42f, bodyPaint)
            canvas.drawText("العقارات: ${properties.size} | الوحدات: ${units.size} | المستأجرين: ${tenants.size}", col2X, y + 62f, bodyPaint)

            y += 106f
        }

        canvas.drawText("سجل السندات والمدفوعات (${payments.size})", PAGE_WIDTH - MARGIN, y, sectionPaint)
        y += 12f

        fun drawTableHeader(targetCanvas: Canvas, topY: Float): Float {
            targetCanvas.drawRect(MARGIN, topY, PAGE_WIDTH - MARGIN, topY + 24f, emeraldPaint)
            val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            targetCanvas.drawText("رقم السند", PAGE_WIDTH - MARGIN - 8f, topY + 16f, thPaint)
            targetCanvas.drawText("المستأجر", PAGE_WIDTH - MARGIN - 90f, topY + 16f, thPaint)
            targetCanvas.drawText("البيان / الفئة", PAGE_WIDTH - MARGIN - 205f, topY + 16f, thPaint)
            targetCanvas.drawText("التاريخ", PAGE_WIDTH - MARGIN - 315f, topY + 16f, thPaint)
            targetCanvas.drawText("الحالة", PAGE_WIDTH - MARGIN - 395f, topY + 16f, thPaint)
            targetCanvas.drawText("المبلغ", PAGE_WIDTH - MARGIN - 460f, topY + 16f, thPaint)
            return topY + 24f
        }

        y = drawTableHeader(canvas, y)

        payments.forEachIndexed { index, payment ->
            if (y > PAGE_HEIGHT - 60f) {
                pdfDocument.finishPage(page)
                pageNumber++
                page = pdfDocument.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                canvas = page.canvas
                y = MARGIN
                y = drawTableHeader(canvas, y)
            }

            if (index % 2 == 1) {
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f, rowAltPaint)
            }
            canvas.drawLine(MARGIN, y + 24f, PAGE_WIDTH - MARGIN, y + 24f, dividerPaint)

            canvas.drawText(payment.receiptNumber.take(12), PAGE_WIDTH - MARGIN - 8f, y + 16f, bodyPaint)
            canvas.drawText(payment.tenantNameSnapshot.take(16), PAGE_WIDTH - MARGIN - 90f, y + 16f, bodyPaint)
            canvas.drawText(payment.categoryEnum.arabicLabel.take(16), PAGE_WIDTH - MARGIN - 205f, y + 16f, bodyPaint)
            canvas.drawText(Formatters.formatDate(payment.dueDateMillis), PAGE_WIDTH - MARGIN - 315f, y + 16f, mutedPaint)
            canvas.drawText(payment.statusEnum.arabicLabel, PAGE_WIDTH - MARGIN - 395f, y + 16f, bodyPaint)
            canvas.drawText(Formatters.formatAmount(payment.amount, cur), PAGE_WIDTH - MARGIN - 460f, y + 16f, bodyPaint)
            y += 24f
        }

        // Expenses Section
        if (settings.reportShowExpensesSection && expenses.isNotEmpty()) {
            y += 20f
            if (y > PAGE_HEIGHT - 100f) {
                pdfDocument.finishPage(page)
                pageNumber++
                page = pdfDocument.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                canvas = page.canvas
                y = MARGIN
            }
            canvas.drawText("سجل الصيانات والمصاريف (${expenses.size})", PAGE_WIDTH - MARGIN, y, sectionPaint)
            y += 14f

            expenses.forEach { expense ->
                if (y > PAGE_HEIGHT - 50f) {
                    pdfDocument.finishPage(page)
                    pageNumber++
                    page = pdfDocument.startPage(
                        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                    )
                    canvas = page.canvas
                    y = MARGIN
                }
                val loc = listOf(expense.propertyNameSnapshot, expense.unitNumberSnapshot).filter { it.isNotBlank() }.joinToString(" - ")
                val line = "${expense.title} (${expense.categoryEnum.arabicLabel}) | $loc | ${Formatters.formatAmount(expense.amount, cur)} | ${Formatters.formatDate(expense.dateMillis)} | ${expense.statusEnum.arabicLabel}"
                val staticLayout = StaticLayout.Builder.obtain(line, 0, line.length, mutedPaint, (PAGE_WIDTH - 2 * MARGIN).toInt())
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build()
                canvas.save()
                canvas.translate(MARGIN, y)
                staticLayout.draw(canvas)
                canvas.restore()
                y += staticLayout.height + 6f
            }
        }

        // Tenants & Fees Section
        if (settings.reportShowContractsSection && tenants.isNotEmpty()) {
            y += 18f
            if (y > PAGE_HEIGHT - 100f) {
                pdfDocument.finishPage(page)
                pageNumber++
                page = pdfDocument.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                canvas = page.canvas
                y = MARGIN
            }
            canvas.drawText("ملخص عقود المستأجرين والرسوم المرتبطة", PAGE_WIDTH - MARGIN, y, sectionPaint)
            y += 14f

            tenants.forEach { tenant ->
                if (y > PAGE_HEIGHT - 50f) {
                    pdfDocument.finishPage(page)
                    pageNumber++
                    page = pdfDocument.startPage(
                        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                    )
                    canvas = page.canvas
                    y = MARGIN
                }
                val line = "${tenant.fullName} | ${tenant.primaryPhone} | الإيجار: ${Formatters.formatAmount(tenant.rentAmount, cur)} (${tenant.cycleEnum.arabicLabel}) | سعي: ${Formatters.formatAmount(tenant.brokerageFee, cur)} | إلغاء مبكر: ${Formatters.formatAmount(tenant.earlyCancellationFee, cur)}"
                val staticLayout = StaticLayout.Builder.obtain(line, 0, line.length, mutedPaint, (PAGE_WIDTH - 2 * MARGIN).toInt())
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build()
                canvas.save()
                canvas.translate(MARGIN, y)
                staticLayout.draw(canvas)
                canvas.restore()
                y += staticLayout.height + 8f
            }
        }

        pdfDocument.finishPage(page)

        val dir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(dir, "Emerald_Estate_Report_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()
        file
    }

    suspend fun generateSingleReceiptPdf(
        context: Context,
        settings: CompanySettings,
        payment: PaymentEntity,
        tenantPhone: String = ""
    ): File = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, 580, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val templateStyle = settings.receiptTemplateStyle
        val isMinimal = templateStyle == "MODERN_MINIMAL"
        val isExecutive = templateStyle == "EXECUTIVE_BORDERED"

        val headerBgColor = when {
            isExecutive -> Color.parseColor("#1E293B")
            isMinimal -> Color.parseColor("#F1F5F9")
            else -> Color.parseColor("#146342")
        }
        val accentColor = when {
            isExecutive -> Color.parseColor("#B45309")
            else -> Color.parseColor("#146342")
        }

        val headerPaint = Paint().apply { color = headerBgColor }
        val accentPaint = Paint().apply { color = accentColor }
        val borderPaint = Paint().apply {
            color = if (isExecutive) Color.parseColor("#B45309") else Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = if (isExecutive) 2.5f else 1.5f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isMinimal) Color.parseColor("#0F172A") else Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                isMinimal -> Color.parseColor("#475569")
                isExecutive -> Color.parseColor("#FDE68A")
                else -> Color.parseColor("#D1FAE5")
            }
            textSize = 11f
            textAlign = Paint.Align.RIGHT
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 11f
            textAlign = Paint.Align.RIGHT
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        canvas.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, 544f), 14f, 14f, borderPaint)
        canvas.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 94f), 14f, 14f, headerPaint)
        if (isMinimal || isExecutive) {
            canvas.drawRect(MARGIN, MARGIN + 90f, PAGE_WIDTH - MARGIN, MARGIN + 95f, accentPaint)
        }

        val logoBitmap = if (settings.receiptShowLogo) loadBitmap(settings.logoPath) else null
        if (logoBitmap != null) {
            canvas.drawBitmap(
                logoBitmap,
                null,
                RectF(MARGIN + 16f, MARGIN + 14f, MARGIN + 80f, MARGIN + 78f),
                null
            )
            logoBitmap.recycle()
        }

        val rightX = PAGE_WIDTH - MARGIN - 18f
        canvas.drawText(settings.officeName.ifBlank { "سند قبض مالي" }, rightX, MARGIN + 34f, titlePaint)
        canvas.drawText("سند رقم: ${payment.receiptNumber}  •  الحالة: ${payment.statusEnum.arabicLabel}", rightX, MARGIN + 56f, subPaint)
        val taxLine = if (settings.receiptShowTaxInfo) {
            listOfNotNull(
                settings.crNumber.takeIf { it.isNotBlank() }?.let { "س.ت: $it" },
                settings.vatNumber.takeIf { it.isNotBlank() }?.let { "ر.ض: $it" },
                settings.companyPhone.takeIf { it.isNotBlank() }?.let { "هاتف: $it" }
            ).joinToString("  |  ")
        } else {
            settings.companyPhone.takeIf { it.isNotBlank() }?.let { "هاتف: $it" } ?: ""
        }
        if (taxLine.isNotBlank()) {
            canvas.drawText(taxLine, rightX, MARGIN + 76f, subPaint)
        }

        var y = MARGIN + 126f
        val rows = buildList {
            add("استلمنا من السيد / السادة:" to payment.tenantNameSnapshot)
            if (settings.receiptShowTenantPhone && tenantPhone.isNotBlank()) {
                add("رقم جوال المستأجر:" to tenantPhone)
            }
            if (settings.receiptShowUnitDetails) {
                val unitDesc = listOf(payment.propertyNameSnapshot, payment.unitNumberSnapshot)
                    .filter { it.isNotBlank() }
                    .joinToString(" - ")
                    .ifBlank { "غير محدد" }
                add("العقار / الوحدة:" to unitDesc)
            }
            add("مبلغ وقدره:" to Formatters.formatAmount(payment.amount, settings.currencySymbol))
            add("وذلك عن:" to payment.categoryEnum.arabicLabel)
            add("طريقة الدفع:" to payment.methodEnum.arabicLabel)
            add("تاريخ الاستحقاق:" to Formatters.formatDate(payment.dueDateMillis))
            add("تاريخ السداد:" to (payment.paidDateMillis?.let { Formatters.formatDate(it) } ?: "غير مسدد بعد"))
            if (settings.receiptShowNotes) {
                add("ملاحظات:" to payment.notes.ifBlank { "-" })
            }
        }

        rows.forEach { (label, value) ->
            canvas.drawText(label, rightX, y, labelPaint)
            canvas.drawText(value, rightX - 155f, y, valuePaint)
            canvas.drawLine(MARGIN + 16f, y + 10f, PAGE_WIDTH - MARGIN - 16f, y + 10f, dividerPaint)
            y += 35f
        }

        if (settings.receiptShowNotes && settings.receiptFooterNote.isNotBlank()) {
            canvas.drawText(settings.receiptFooterNote, rightX, 526f, labelPaint)
        }

        pdfDocument.finishPage(page)
        val dir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(dir, "Receipt_${payment.receiptNumber}.pdf")
        FileOutputStream(file).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
        file
    }

    /**
     * Generates a genuine OOXML (.xlsx) Excel workbook with 4 sheets including Maintenance & Expenses.
     */
    suspend fun generateExcelWorkbook(
        context: Context,
        settings: CompanySettings,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity> = emptyList()
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(dir, "Emerald_Estate_Data_${System.currentTimeMillis()}.xlsx")

        val paidTotal = payments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
        val pendingTotal = payments.filter { it.statusEnum == PaymentStatus.PENDING }.sumOf { it.amount }
        val overdueTotal = payments.filter { it.statusEnum == PaymentStatus.OVERDUE }.sumOf { it.amount }
        val expensesTotal = expenses.sumOf { it.amount }
        val brokerageTotal = payments.filter { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }.sumOf { it.amount }
        val penaltyTotal = payments.filter { it.categoryEnum == PaymentCategory.CANCELLATION_FEE }.sumOf { it.amount }

        val summaryRows = listOf(
            listOf("اسم المكتب / الشركة", settings.officeName),
            listOf("المالك", settings.ownerName),
            listOf("الهاتف", settings.companyPhone),
            listOf("العنوان", settings.companyAddress),
            listOf("السجل التجاري", settings.crNumber),
            listOf("الرقم الضريبي", settings.vatNumber),
            listOf("العملة", "${settings.currencyCode} (${settings.currencySymbol})"),
            listOf("تاريخ التقرير", Formatters.formatDate(System.currentTimeMillis())),
            listOf("عدد العقارات", properties.size.toString()),
            listOf("إجمالي الوحدات", units.size.toString()),
            listOf("إجمالي المستأجرين", tenants.size.toString()),
            listOf("إجمالي المحصل", Formatters.formatNumber(paidTotal)),
            listOf("إجمالي المعلق", Formatters.formatNumber(pendingTotal)),
            listOf("إجمالي المتأخر", Formatters.formatNumber(overdueTotal)),
            listOf("إجمالي الصيانات والمصاريف", Formatters.formatNumber(expensesTotal)),
            listOf("صافي الربح المحصل", Formatters.formatNumber(paidTotal - expensesTotal)),
            listOf("إجمالي عمولات السعي", Formatters.formatNumber(brokerageTotal)),
            listOf("إجمالي رسوم الإلغاء المبكر", Formatters.formatNumber(penaltyTotal))
        )

        val paymentRows = mutableListOf(
            listOf("رقم السند", "المستأجر", "العقار", "الوحدة", "الفئة", "المبلغ", "تاريخ الاستحقاق", "تاريخ السداد", "الحالة", "طريقة السداد", "ملاحظات")
        )
        payments.forEach { p ->
            paymentRows.add(
                listOf(
                    p.receiptNumber,
                    p.tenantNameSnapshot,
                    p.propertyNameSnapshot,
                    p.unitNumberSnapshot,
                    p.categoryEnum.arabicLabel,
                    Formatters.formatNumber(p.amount),
                    Formatters.formatDate(p.dueDateMillis),
                    p.paidDateMillis?.let { Formatters.formatDate(it) } ?: "-",
                    p.statusEnum.arabicLabel,
                    p.methodEnum.arabicLabel,
                    p.notes
                )
            )
        }

        val tenantRows = mutableListOf(
            listOf("اسم المستأجر", "الجوال الأساسي", "جوال الطوارئ", "رقم الهوية", "بداية العقد", "نهاية العقد", "الإيجار", "دورة السداد", "عمولة السعي", "رسوم الإلغاء المبكر", "الحالة")
        )
        tenants.forEach { t ->
            tenantRows.add(
                listOf(
                    t.fullName,
                    t.primaryPhone,
                    t.secondaryPhone,
                    t.nationalIdNumber,
                    Formatters.formatDate(t.leaseStartMillis),
                    Formatters.formatDate(t.leaseEndMillis),
                    Formatters.formatNumber(t.rentAmount),
                    t.cycleEnum.arabicLabel,
                    Formatters.formatNumber(t.brokerageFee),
                    Formatters.formatNumber(t.earlyCancellationFee),
                    if (t.isActive) "نشط" else "منتهي"
                )
            )
        }

        val expenseRows = mutableListOf(
            listOf("البيان", "الفئة", "العقار", "الوحدة", "المبلغ", "التاريخ", "المورد / الفني", "الحالة", "ملاحظات")
        )
        expenses.forEach { e ->
            expenseRows.add(
                listOf(
                    e.title,
                    e.categoryEnum.arabicLabel,
                    e.propertyNameSnapshot,
                    e.unitNumberSnapshot,
                    Formatters.formatNumber(e.amount),
                    Formatters.formatDate(e.dateMillis),
                    e.vendorName,
                    e.statusEnum.arabicLabel,
                    e.notes
                )
            )
        }

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml())
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml())
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml())
            writeZipEntry(zip, "xl/styles.xml", stylesXml())
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", worksheetXml(summaryRows))
            writeZipEntry(zip, "xl/worksheets/sheet2.xml", worksheetXml(paymentRows))
            writeZipEntry(zip, "xl/worksheets/sheet3.xml", worksheetXml(tenantRows))
            writeZipEntry(zip, "xl/worksheets/sheet4.xml", worksheetXml(expenseRows))
        }
        file
    }

    suspend fun generateContractsSummaryPdf(
        context: Context,
        settings: CompanySettings,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>
    ): File = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        var pageNumber = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas

        val emeraldPaint = Paint().apply { color = Color.parseColor("#146342") }
        val cardBgPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 11f
            textAlign = Paint.Align.RIGHT
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 10.5f
            textAlign = Paint.Align.RIGHT
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
        }

        canvas.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 88f), 12f, 12f, emeraldPaint)
        val logoBitmap = if (settings.receiptShowLogo) loadBitmap(settings.logoPath) else null
        if (logoBitmap != null) {
            canvas.drawBitmap(
                logoBitmap,
                null,
                RectF(MARGIN + 16f, MARGIN + 14f, MARGIN + 72f, MARGIN + 70f),
                null
            )
            logoBitmap.recycle()
        }
        val rightX = PAGE_WIDTH - MARGIN - 16f
        canvas.drawText(settings.officeName.ifBlank { "Aqar Plus" }, rightX, MARGIN + 30f, titlePaint)
        canvas.drawText(
            "ملخص العقود الإيجارية والضمانات والرسوم  •  ${Formatters.formatDate(System.currentTimeMillis())}",
            rightX,
            MARGIN + 52f,
            subPaint
        )
        canvas.drawText(
            "إجمالي العقود: ${tenants.size}  |  نشط: ${tenants.count { it.isActive }}  |  منتهي/مؤرشف: ${tenants.count { !it.isActive }}",
            rightX,
            MARGIN + 72f,
            subPaint
        )

        var y = MARGIN + 108f
        val propMap = properties.associateBy { it.id }
        val unitMap = units.associateBy { it.id }
        val cur = settings.currencySymbol
        val now = System.currentTimeMillis()
        val thirtyDays = 30L * 86_400_000L

        tenants.forEach { t ->
            if (y > PAGE_HEIGHT - 125f) {
                pdfDocument.finishPage(page)
                pageNumber++
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = MARGIN
            }
            val propName = t.propertyId?.let { propMap[it]?.name } ?: "غير محدد"
            val unitNum = t.unitId?.let { unitMap[it]?.unitNumber } ?: "-"
            val statusText = when {
                !t.isActive || t.leaseEndMillis < now -> "منتهي / مؤرشف"
                (t.leaseEndMillis - now) <= thirtyDays -> "قريب الانتهاء"
                else -> "ساري / نشط"
            }
            val paidForTenant = payments.filter { it.tenantId == t.id && it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 92f)
            canvas.drawRoundRect(rect, 8f, 8f, cardBgPaint)
            canvas.drawRoundRect(rect, 8f, 8f, borderPaint)

            val innerRight = PAGE_WIDTH - MARGIN - 12f
            canvas.drawText("${t.fullName}  ($statusText)", innerRight, y + 20f, sectionPaint)
            canvas.drawText("العقار: $propName  |  الوحدة: $unitNum  |  الجوال: ${t.primaryPhone}", innerRight, y + 38f, bodyPaint)
            canvas.drawText(
                "الفترة: ${Formatters.formatDate(t.leaseStartMillis)} ← ${Formatters.formatDate(t.leaseEndMillis)}  |  الإيجار: ${Formatters.formatAmount(t.rentAmount, cur)} (${t.cycleEnum.arabicLabel})",
                innerRight,
                y + 56f,
                mutedPaint
            )
            canvas.drawText(
                "التأمين: ${Formatters.formatAmount(t.securityDeposit, cur)}  |  السعي: ${Formatters.formatAmount(t.brokerageFee, cur)}  |  فسخ مبكر: ${Formatters.formatAmount(t.earlyCancellationFee, cur)}  |  المحصل: ${Formatters.formatAmount(paidForTenant, cur)}",
                innerRight,
                y + 74f,
                mutedPaint
            )
            y += 102f
        }

        pdfDocument.finishPage(page)
        val dir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(dir, "Emerald_Estate_Contracts_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
        file
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun shareViaEmail(
        context: Context,
        file: File? = null,
        mimeType: String = "application/pdf",
        subject: String,
        body: String,
        recipientEmail: String = ""
    ) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (file != null) mimeType else "text/plain"
            if (recipientEmail.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
            }
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            if (file != null && file.exists()) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        try {
            context.startActivity(Intent.createChooser(intent, "إرسال عبر البريد الإلكتروني"))
        } catch (_: Exception) {
        }
    }

    fun shareToWhatsAppOrChooser(context: Context, file: File, mimeType: String, message: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            setPackage("com.whatsapp")
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(waIntent)
        } catch (_: Exception) {
            shareFile(context, file, mimeType, message)
        }
    }

    fun shareOfferToWhatsApp(
        context: Context,
        message: String,
        mediaPaths: List<String>,
        targetPhone: String = ""
    ) {
        val validFiles = mediaPaths.map { File(it) }.filter { it.exists() }
        if (validFiles.isEmpty()) {
            shareTextToWhatsApp(context, message, targetPhone)
            return
        }

        val uris = ArrayList<Uri>(validFiles.map {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
        })

        val waIntent = if (uris.size == 1) {
            val file = validFiles.first()
            val mime = if (file.extension.lowercase() in listOf("mp4", "mov", "mkv", "webm", "3gp")) "video/*" else "image/*"
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                setPackage("com.whatsapp")
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                setPackage("com.whatsapp")
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        try {
            context.startActivity(waIntent)
        } catch (_: Exception) {
            val fallback = Intent(waIntent).apply { setPackage(null) }
            try {
                context.startActivity(Intent.createChooser(fallback, "مشاركة العرض العقاري"))
            } catch (_: Exception) {
            }
        }
    }

    fun shareTextToWhatsApp(
        context: Context,
        message: String,
        targetPhone: String = ""
    ) {
        val digits = targetPhone.filter { it.isDigit() }
        if (digits.isNotBlank()) {
            val intl = if (digits.startsWith("0") && digits.length == 10) "966${digits.drop(1)}" else digits
            val uri = Uri.parse("https://wa.me/$intl?text=${Uri.encode(message)}")
            val viewIntent = Intent(Intent.ACTION_VIEW, uri)
            try {
                context.startActivity(viewIntent)
                return
            } catch (_: Exception) {
            }
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.whatsapp")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        try {
            context.startActivity(sendIntent)
        } catch (_: Exception) {
            val chooser = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            try {
                context.startActivity(Intent.createChooser(chooser, "مشاركة عبر واتساب"))
            } catch (_: Exception) {
            }
        }
    }

    fun openExternalUrl(context: Context, url: String) {
        if (url.isBlank()) return
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
        } catch (_: Exception) {
        }
    }

    fun shareToGoogleDriveOrChooser(context: Context, file: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val driveIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            setPackage("com.google.android.apps.docs")
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(driveIntent)
        } catch (_: Exception) {
            shareFile(context, file, "application/json", title)
        }
    }

    fun openDocumentFile(context: Context, filePath: String, mimeType: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "فتح المستند"))
        } catch (_: Exception) {
        }
    }

    fun syncTaskToGoogleCalendar(
        context: Context,
        title: String,
        description: String,
        startMillis: Long,
        endMillis: Long = startMillis + 3_600_000L,
        allDay: Boolean = false
    ): Boolean {
        val baseIntent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
        }
        val googleCalIntent = Intent(baseIntent).apply {
            setPackage("com.google.android.calendar")
        }
        return try {
            context.startActivity(googleCalIntent)
            true
        } catch (_: Exception) {
            try {
                context.startActivity(Intent.createChooser(baseIntent, "مزامنة مع تقويم Google"))
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun loadBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun colName(index: Int): String {
        var idx = index
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.insert(0, ('A' + (idx % 26)))
            idx = idx / 26 - 1
        }
        return sb.toString()
    }

    private fun worksheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews><sheetData>""")
        rows.forEachIndexed { rIdx, cols ->
            val rowNum = rIdx + 1
            sb.append("""<row r="$rowNum">""")
            cols.forEachIndexed { cIdx, value ->
                val ref = "${colName(cIdx)}$rowNum"
                sb.append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(value)}</t></is></c>""")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet4.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="الملخص المالي" sheetId="1" r:id="rId1"/>
    <sheet name="السندات والمدفوعات" sheetId="2" r:id="rId2"/>
    <sheet name="المستأجرين والرسوم" sheetId="3" r:id="rId3"/>
    <sheet name="الصيانات والمصاريف" sheetId="4" r:id="rId4"/>
  </sheets>
</workbook>"""

    private fun workbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet4.xml"/>
  <Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="1"><font><sz val="11"/><name val="Arial"/></font></fonts>
  <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/></cellXfs>
</styleSheet>"""
}
