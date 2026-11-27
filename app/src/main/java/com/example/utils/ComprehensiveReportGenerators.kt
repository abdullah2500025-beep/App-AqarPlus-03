package com.example.utils

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AppFontOption
import com.example.data.local.CompanySettings
import com.example.data.local.TenantEntity
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.reports.AnalyticsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ComprehensivePdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f

    suspend fun generate(
        context: Context,
        settings: CompanySettings,
        snapshot: AnalyticsSnapshot,
        sequenceResolution: PaymentSequenceResolution,
        documentLanguage: DocumentLanguage
    ): File = withContext(Dispatchers.IO) {
        val fmtCtx = DocumentFormattingContext.forReport(settings, documentLanguage)
        val isEn = documentLanguage == DocumentLanguage.ENGLISH
        val isRtl = documentLanguage != DocumentLanguage.ENGLISH
        Formatters.configure(fmtCtx.dateFormatPattern, fmtCtx.numberFormatMode, fmtCtx.primaryLangCode)

        val pdfDocument = PdfDocument()
        try {
            var pageNum = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas
            val contentW = PAGE_WIDTH - MARGIN * 2f

            val boldTypeface = resolveTypeface(context, settings, true)
            val regTypeface = resolveTypeface(context, settings, false)

            val headerPaint = Paint().apply { color = Color.parseColor("#0F5D3F") }
            val cardPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 16f
                typeface = boldTypeface
            }
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D1FAE5")
                textSize = 10f
                typeface = regTypeface
            }
            val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F5D3F")
                textSize = 12.5f
                typeface = boldTypeface
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 10.5f
                typeface = regTypeface
            }

            canvas.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 78f), 10f, 10f, headerPaint)
            val reportTitle = if (isEn) {
                "${settings.officeName.ifBlank { "Aqar Plus" }} — Comprehensive Report"
            } else {
                "${settings.officeName.ifBlank { "عقار بلس" }} — التقرير العقاري والمالي الشامل"
            }
            drawBlock(canvas, reportTitle, titlePaint, MARGIN + 12f, MARGIN + 14f, contentW - 24f, isRtl)
            drawBlock(
                canvas,
                "${snapshot.filter.describePeriod(fmtCtx)}  •  ${Formatters.formatDate(System.currentTimeMillis())}",
                subPaint,
                MARGIN + 12f,
                MARGIN + 42f,
                contentW - 24f,
                isRtl
            )

            var y = MARGIN + 94f
            val cur = settings.currencySymbol
            val kpis = snapshot.kpis
            val lines = listOf(
                label(documentLanguage, "إجمالي المحصل", "Total Collected") + ": " + Formatters.formatAmount(kpis.collectedTotal, cur),
                label(documentLanguage, "إجمالي المصاريف", "Total Expenses") + ": " + Formatters.formatAmount(kpis.expensesTotal, cur),
                label(documentLanguage, "صافي الدخل الفعلي", "Actual Net Profit") + ": " + Formatters.formatAmount(kpis.netProfit, cur),
                label(documentLanguage, "المستحق المتوقع", "Expected Receivables") + ": " + Formatters.formatAmount(kpis.expectedTotal, cur),
                label(documentLanguage, "نسبة التحصيل", "Collection Rate") + ": ${(kpis.collectionRate * 100).toInt()}%",
                label(documentLanguage, "الوحدات المؤجرة", "Occupied Units") + ": ${kpis.occupiedUnitsCount}/${kpis.totalUnitsCount}"
            )

            drawBlock(canvas, label(documentLanguage, "المؤشرات المالية", "Executive KPIs"), sectionPaint, MARGIN, y, contentW, isRtl)
            y += 22f
            val boxH = lines.size * 22f + 16f
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH), 8f, 8f, cardPaint)
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH), 8f, 8f, borderPaint)
            var ly = y + 10f
            lines.forEach { line ->
                drawBlock(canvas, line, bodyPaint, MARGIN + 12f, ly, contentW - 24f, isRtl)
                ly += 22f
            }
            y += boxH + 16f

            if (snapshot.propertyPerformances.isNotEmpty()) {
                drawBlock(canvas, label(documentLanguage, "أداء العقارات", "Property Performance"), sectionPaint, MARGIN, y, contentW, isRtl)
                y += 22f
                for (row in snapshot.propertyPerformances) {
                    if (y > PAGE_HEIGHT - MARGIN - 60f) {
                        pdfDocument.finishPage(page)
                        pageNum++
                        page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                        canvas = page.canvas
                        y = MARGIN
                    }
                    val rowText = "${row.property.name}  •  ${row.occupiedUnits}/${row.totalUnits}  •  " +
                        "${label(documentLanguage, "محصل", "Collected")}: ${Formatters.formatAmount(row.collectedAmount, cur)}  •  " +
                        "${label(documentLanguage, "مصاريف", "Expenses")}: ${Formatters.formatAmount(row.totalExpensesAmount, cur)}"
                    drawBlock(canvas, rowText, bodyPaint, MARGIN + 8f, y, contentW - 16f, isRtl)
                    y += 22f
                }
            }

            pdfDocument.finishPage(page)
            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
            val file = File(dir, "AqarPlus_Comprehensive_Report_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { pdfDocument.writeTo(it) }
            file
        } finally {
            pdfDocument.close()
        }
    }

    private fun label(lang: DocumentLanguage, ar: String, en: String): String = when (lang) {
        DocumentLanguage.BILINGUAL -> "$ar / $en"
        DocumentLanguage.ENGLISH -> en
        DocumentLanguage.ARABIC -> ar
    }

    private fun drawBlock(
        canvas: android.graphics.Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        w: Float,
        isRtl: Boolean
    ) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, w.toInt().coerceAtLeast(60))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun resolveTypeface(context: Context, settings: CompanySettings, bold: Boolean): Typeface {
        val opt = AppFontOption.fromKey(settings.appFontKey)
        val resId = when (opt) {
            AppFontOption.CAIRO -> if (bold) R.font.cairo_bold else R.font.cairo
            AppFontOption.TAJAWAL -> if (bold) R.font.tajawal_bold else R.font.tajawal
            AppFontOption.ALMARAI -> if (bold) R.font.almarai_bold else R.font.almarai
            AppFontOption.READEX_PRO -> if (bold) R.font.readex_pro_bold else R.font.readex_pro
            AppFontOption.AMIRI -> if (bold) R.font.amiri_bold else R.font.amiri
            AppFontOption.SAUDI -> if (bold) R.font.saudi_bold else R.font.saudi
            else -> 0
        }
        if (resId != 0) {
            runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()?.let { return it }
        }
        return if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
}

object ComprehensiveExcelReportGenerator {

    suspend fun generate(
        context: Context,
        settings: CompanySettings,
        snapshot: AnalyticsSnapshot,
        sequenceResolution: PaymentSequenceResolution,
        tenants: List<TenantEntity>,
        documentLanguage: DocumentLanguage
    ): File = withContext(Dispatchers.IO) {
        val isRtl = documentLanguage != DocumentLanguage.ENGLISH
        val fmtCtx = DocumentFormattingContext.forReport(settings, documentLanguage)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "AqarPlus_Comprehensive_Analytics_${System.currentTimeMillis()}.xlsx")

        val rows = mutableListOf<List<Any>>()
        rows.add(listOf(if (isRtl) "البند" else "Metric", if (isRtl) "القيمة" else "Value"))
        rows.add(listOf(if (isRtl) "الفترة" else "Period", snapshot.filter.describePeriod(fmtCtx)))
        rows.add(listOf(if (isRtl) "إجمالي المحصل" else "Total Collected", snapshot.kpis.collectedTotal))
        rows.add(listOf(if (isRtl) "إجمالي المصاريف" else "Total Expenses", snapshot.kpis.expensesTotal))
        rows.add(listOf(if (isRtl) "صافي الدخل" else "Net Profit", snapshot.kpis.netProfit))
        rows.add(listOf(if (isRtl) "المستحق المتوقع" else "Expected Receivables", snapshot.kpis.expectedTotal))
        rows.add(listOf(if (isRtl) "عدد العقود/المستأجرين" else "Tenants Count", tenants.size))
        rows.add(emptyList())
        rows.add(listOf(if (isRtl) "العقار" else "Property", if (isRtl) "المحصل" else "Collected", if (isRtl) "المصاريف" else "Expenses"))
        snapshot.propertyPerformances.forEach { p ->
            rows.add(listOf(p.property.name, p.collectedAmount, p.totalExpensesAmount))
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            if (isRtl) {
                append("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>""")
            }
            append("<sheetData>")
            rows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                append("""<row r="$rowNum">""")
                row.forEachIndexed { cIdx, cellVal ->
                    val colRef = ('A' + cIdx).toString() + rowNum
                    when (cellVal) {
                        is Number -> append("""<c r="$colRef" t="n"><v>${String.format(Locale.US, "%.2f", cellVal.toDouble())}</v></c>""")
                        else -> append("""<c r="$colRef" t="inlineStr"><is><t>${escapeXml(cellVal.toString())}</t></is></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Analytics" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        val workbookRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypesXml)
            addEntry("_rels/.rels", rootRelsXml)
            addEntry("xl/workbook.xml", workbookXml)
            addEntry("xl/_rels/workbook.xml.rels", workbookRelsXml)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        file
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
