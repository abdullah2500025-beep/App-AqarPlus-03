package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.example.data.local.CompanySettings
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptNumberFormatter
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.domain.reports.ReportsAnalyticsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ComprehensivePdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 28f
    private const val FOOTER_SPACE = 32f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2f * MARGIN

    private data class TableCol(
        val header: String,
        val width: Float,
        val align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    )

    suspend fun generate(
        context: Context,
        settings: CompanySettings,
        snapshot: ReportsAnalyticsSnapshot,
        sequenceResolution: PaymentSequenceResolution,
        documentLanguage: DocumentLanguage
    ): File = withContext(Dispatchers.IO) {
        val f = DocumentFormattingContext.forReport(settings, documentLanguage)
        val isRtl = f.isRtl
        val fonts = ReceiptCanvasRenderer.resolveFonts(context, settings)
        val periodDesc = snapshot.filter.describePeriod(f, snapshot.generatedAtMillis)
        val generatedStr = f.formatDateTime(snapshot.generatedAtMillis)

        val file = ReportExporter.createUniqueReportFile(
            context = context,
            prefix = "AqarPlus_Comprehensive_Report",
            suffix = documentLanguage.key,
            ext = "pdf"
        )

        val emeraldDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#065F46") }
        val emeraldLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#ECFDF5") }
        val slateCard = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val rowAltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val totalFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#ECFDF5") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        val heroTitlePaint = tp(Color.WHITE, 16f, fonts.bold)
        val heroSubPaint = tp(Color.parseColor("#D1FAE5"), 9.5f, fonts.regular)
        val sectionTitlePaint = tp(Color.parseColor("#0F172A"), 12.5f, fonts.bold)
        val subHeadingPaint = tp(Color.parseColor("#065F46"), 10.5f, fonts.bold)
        val thPaint = tp(Color.WHITE, 8.8f, fonts.bold)
        val bodyPaint = tp(Color.parseColor("#1E293B"), 8.6f, fonts.regular)
        val bodyBoldPaint = tp(Color.parseColor("#0F172A"), 8.8f, fonts.bold)
        val mutedPaint = tp(Color.parseColor("#64748B"), 8.2f, fonts.regular)
        val greenBoldPaint = tp(Color.parseColor("#047857"), 11f, fonts.bold)
        val redBoldPaint = tp(Color.parseColor("#B91C1C"), 11f, fonts.bold)

        val pdf = PdfDocument()
        try {
            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas
            var y = MARGIN

            fun drawFooter() {
                val fy = PAGE_HEIGHT - MARGIN - 16f
                canvas.drawLine(MARGIN, fy, PAGE_WIDTH - MARGIN, fy, dividerPaint)
                val brand = settings.officeName.ifBlank { f.label("عقار بلس", "Aqar Plus") }
                val leftStr = "$brand  •  $generatedStr"
                val pageLbl = f.label("صفحة ${f.formatInt(pageNum)}", "Page ${f.formatInt(pageNum)}")
                val half = CONTENT_WIDTH / 2f
                if (isRtl) {
                    drawStatic(canvas, layout(leftStr, mutedPaint, half, true, Layout.Alignment.ALIGN_NORMAL), MARGIN + half, fy + 4f)
                    drawStatic(canvas, layout(pageLbl, mutedPaint, half, true, Layout.Alignment.ALIGN_OPPOSITE), MARGIN, fy + 4f)
                } else {
                    drawStatic(canvas, layout(leftStr, mutedPaint, half, false, Layout.Alignment.ALIGN_NORMAL), MARGIN, fy + 4f)
                    drawStatic(canvas, layout(pageLbl, mutedPaint, half, false, Layout.Alignment.ALIGN_OPPOSITE), MARGIN + half, fy + 4f)
                }
            }

            fun newPage() {
                drawFooter()
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN
            }

            fun ensureSpace(needed: Float) {
                if (y + needed > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                    newPage()
                }
            }

            fun drawSectionHeader(ar: String, en: String, count: Int? = null) {
                val base = f.label(ar, en)
                val full = if (count != null) "$base (${f.formatInt(count)})" else base
                val l = layout(full, sectionTitlePaint, CONTENT_WIDTH, isRtl)
                ensureSpace(l.height + 54f)
                drawStatic(canvas, l, MARGIN, y)
                y += l.height + 4f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, Paint().apply {
                    color = Color.parseColor("#065F46")
                    strokeWidth = 1.6f
                })
                y += 8f
            }

            // -----------------------------------------------------------------
            // PAGE 1: COVER HEADER + EXECUTIVE KPIs + RECONCILIATION
            // -----------------------------------------------------------------
            val logoBmp = if (settings.receiptShowLogo && settings.logoPath.isNotBlank()) loadSafeBitmap(settings.logoPath) else null
            val logoBox = if (logoBmp != null) 56f else 0f
            val pad = 16f
            val hTextW = CONTENT_WIDTH - pad * 2f - (if (logoBmp != null) logoBox + 14f else 0f)
            val hTextX = if (isRtl) MARGIN + pad + (if (logoBmp != null) logoBox + 14f else 0f) else MARGIN + pad

            val officeTitle = settings.officeName.ifBlank { f.label("عقار بلس لإدارة الأملاك", "Aqar Plus Property Management") }
            val repTitle = f.label("التقرير العقاري والمالي والتحليلي الشامل", "Comprehensive Real Estate, Financial & Analytics Report")
            val metaLine = buildString {
                append(f.label("الفترة:", "Period:")).append(" ").append(periodDesc)
                append("  •  ").append(f.label("تاريخ الإصدار:", "Generated:")).append(" ").append(generatedStr)
            }
            val regLine = if (settings.receiptShowTaxInfo) {
                listOfNotNull(
                    settings.crNumber.takeIf { it.isNotBlank() }?.let { "${f.label("س.ت:", "CR:")} ${f.localizeDigits(it)}" },
                    settings.vatNumber.takeIf { it.isNotBlank() }?.let { "${f.label("الرقم الضريبي:", "VAT:")} ${f.localizeDigits(it)}" },
                    settings.companyPhone.takeIf { it.isNotBlank() }?.let { "${f.label("الهاتف:", "Tel:")} ${f.localizeDigits(it)}" }
                ).joinToString("  |  ")
            } else settings.companyPhone.takeIf { it.isNotBlank() }?.let { "${f.label("الهاتف:", "Tel:")} ${f.localizeDigits(it)}" }.orEmpty()

            val tL = layout(officeTitle, heroTitlePaint, hTextW, isRtl)
            val sL = layout(repTitle, tp(Color.WHITE, 12f, fonts.bold), hTextW, isRtl)
            val mL = layout(metaLine, heroSubPaint, hTextW, isRtl)
            val rL = if (regLine.isNotBlank()) layout(regLine, heroSubPaint, hTextW, isRtl) else null
            val bannerH = maxOf(96f, tL.height + sL.height + mL.height + (rL?.height ?: 0) + pad * 2f + 16f)

            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + bannerH), 12f, 12f, emeraldDark)
            if (logoBmp != null) {
                val lx = if (isRtl) MARGIN + pad else PAGE_WIDTH - MARGIN - pad - logoBox
                val ly = y + (bannerH - logoBox) / 2f
                canvas.drawBitmap(logoBmp, null, RectF(lx, ly, lx + logoBox, ly + logoBox), null)
                logoBmp.recycle()
            }
            var hy = y + pad
            drawStatic(canvas, tL, hTextX, hy); hy += tL.height + 4f
            drawStatic(canvas, sL, hTextX, hy); hy += sL.height + 4f
            drawStatic(canvas, mL, hTextX, hy); hy += mL.height + 3f
            rL?.let { drawStatic(canvas, it, hTextX, hy) }
            y += bannerH + 16f

            // Executive KPI Grid (2 columns x 4 rows)
            val k = snapshot.kpis
            drawSectionHeader("ملخص المؤشرات التنفيذية", "Executive Portfolio & Financial KPIs")
            val kpiTiles = listOf(
                Triple(f.label("إجمالي النقد المحصل", "Gross Cash Collected"), f.formatAmount(k.grossCashInflowTotal), Color.parseColor("#047857")),
                Triple(f.label("إجمالي الإيرادات التشغيلية المحصلة", "Operating Collected Revenue"), f.formatAmount(k.collectedTotal), Color.parseColor("#065F46")),
                Triple(f.label("الإيجار المحصل", "Collected Rent"), f.formatAmount(k.rentCollectedTotal), Color.parseColor("#065F46")),
                Triple(f.label("إيرادات تشغيلية أخرى (سعي/إلغاء/رسوم)", "Other Operating Revenue"), f.formatAmount(k.otherOperatingCollectedTotal), Color.parseColor("#0F766E")),
                Triple(f.label("صافي الدخل التشغيلي الفعلي", "Actual Net Operating Income"), f.formatAmount(k.netProfit), if (k.netProfit >= 0) Color.parseColor("#065F46") else Color.parseColor("#B91C1C")),
                Triple(f.label("المستحقات المؤكدة (معلق / متأخر)", "Confirmed Pending / Overdue"), f.formatAmount(k.expectedTotal), Color.parseColor("#B45309")),
                Triple(f.label("إجمالي المصاريف والصيانة", "Total Expenses & Maint."), f.formatAmount(k.expensesTotal), Color.parseColor("#B91C1C")),
                Triple(f.label("التأمينات المستردة (مستبعدة)", "Security Deposits (Excluded)"), f.formatAmount(k.securityDepositsCollectedTotal), Color.parseColor("#475569")),
                Triple(f.label("دفعات مقدمة غير مخصصة (مستبعدة)", "Unallocated Advances (Excl.)"), f.formatAmount(k.advanceCollectedTotal), Color.parseColor("#475569")),
                Triple(f.label("تحصيلات غير مخصصة", "Unallocated Collections"), f.formatAmount(k.unallocatedCollectedTotal), Color.parseColor("#64748B")),
                Triple(f.label("التزامات قيد المراجعة (مستبعدة)", "Pending Review (Excluded)"), f.formatAmount(k.pendingReviewExpectedTotal), Color.parseColor("#64748B")),
                Triple(f.label("معدل التحصيل", "Collection Rate"), "${f.formatPercent(k.collectionRate)} (${f.formatInt(k.paidPaymentsCount)}/${f.formatInt(k.paymentsCount)})", Color.parseColor("#065F46")),
                Triple(f.label("معدل إشغال الوحدات", "Unit Occupancy Rate"), "${f.formatPercent(k.occupancyRate)} (${f.formatInt(k.occupiedUnits)}/${f.formatInt(k.leasableUnits)})", Color.parseColor("#0F766E")),
                Triple(f.label("العقود النشطة / القريبة الانتهاء", "Active / Expiring Contracts"), "${f.formatInt(k.activeContractsCount)} / ${f.formatInt(k.expiringSoonContractsCount)}", Color.parseColor("#1E293B")),
                Triple(f.label("مطالبات قانونية (مرجعي)", "Legal Claims (Ref Only)"), "${f.formatAmount(snapshot.legalSummary.activeClaimedTotal)} (${f.formatInt(snapshot.legalSummary.activeProcedures)})", Color.parseColor("#64748B"))
            )
            val colGap = 10f
            val tileW = (CONTENT_WIDTH - colGap) / 2f
            kpiTiles.chunked(2).forEach { pair ->
                val l0 = pair[0]
                val l1 = pair.getOrNull(1)
                val cap0 = layout(l0.first, mutedPaint, tileW - 20f, isRtl)
                val val0 = layout(l0.second, tp(l0.third, 11.5f, fonts.bold), tileW - 20f, isRtl)
                val cap1 = l1?.let { layout(it.first, mutedPaint, tileW - 20f, isRtl) }
                val val1 = l1?.let { layout(it.second, tp(it.third, 11.5f, fonts.bold), tileW - 20f, isRtl) }
                val rowH = maxOf(
                    cap0.height + val0.height + 18f,
                    (cap1?.height ?: 0) + (val1?.height ?: 0) + 18f,
                    48f
                )
                ensureSpace(rowH + 8f)
                val x0 = if (isRtl) MARGIN + tileW + colGap else MARGIN
                val x1 = if (isRtl) MARGIN else MARGIN + tileW + colGap
                canvas.drawRoundRect(RectF(x0, y, x0 + tileW, y + rowH), 8f, 8f, slateCard)
                canvas.drawRoundRect(RectF(x0, y, x0 + tileW, y + rowH), 8f, 8f, borderPaint)
                drawStatic(canvas, cap0, x0 + 10f, y + 7f)
                drawStatic(canvas, val0, x0 + 10f, y + 10f + cap0.height)

                if (cap1 != null && val1 != null) {
                    canvas.drawRoundRect(RectF(x1, y, x1 + tileW, y + rowH), 8f, 8f, slateCard)
                    canvas.drawRoundRect(RectF(x1, y, x1 + tileW, y + rowH), 8f, 8f, borderPaint)
                    drawStatic(canvas, cap1, x1 + 10f, y + 7f)
                    drawStatic(canvas, val1, x1 + 10f, y + 10f + cap1.height)
                }
                y += rowH + 8f
            }

            // Reconciliation Banner
            val rec = snapshot.reconciliation
            val recText = if (rec.isReconciled) {
                f.label(
                    "✓ تم التحقق من التطابق المالي: مجموع العقارات والشهور مطابق تماماً لإجمالي السندات والمصاريف.",
                    "✓ Financial Reconciliation Verified: Property and monthly sums match ledger totals exactly."
                )
            } else {
                f.label(
                    "ملخص المطابقة: محصل غير مربوط بعقار = ${f.formatAmount(rec.unallocatedCollected)}",
                    "Reconciliation Note: Unallocated collected = ${f.formatAmount(rec.unallocatedCollected)}"
                )
            }
            val recL = layout(recText, tp(Color.parseColor("#065F46"), 8.8f, fonts.bold), CONTENT_WIDTH - 20f, isRtl)
            ensureSpace(recL.height + 24f)
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + recL.height + 14f), 8f, 8f, emeraldLight)
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + recL.height + 14f), 8f, 8f, borderPaint)
            drawStatic(canvas, recL, MARGIN + 10f, y + 7f)
            y += recL.height + 24f

            // -----------------------------------------------------------------
            // VISUAL ANALYTICS CHARTS (Crisp Embedded Bitmaps)
            // -----------------------------------------------------------------
            drawSectionHeader("الرسوم البيانية والتحليلات البصرية", "Visual Analytics & Infographics")

            val cashBmp = ReportChartBitmapRenderer.renderMonthlyCashflowBitmap(snapshot, f, fonts)
            val cashPdfH = 224f
            ensureSpace(cashPdfH + 12f)
            canvas.drawBitmap(cashBmp, null, RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + cashPdfH), null)
            cashBmp.recycle()
            y += cashPdfH + 12f

            val halfChartW = (CONTENT_WIDTH - 10f) / 2f
            val halfChartH = 168f
            ensureSpace(halfChartH + 12f)
            val mixBmp = ReportChartBitmapRenderer.renderRevenueVsExpensesDonutBitmap(snapshot, f, fonts)
            val occBmp = ReportChartBitmapRenderer.renderOccupancyDonutBitmap(snapshot, f, fonts)
            val leftChartX = MARGIN
            val rightChartX = MARGIN + halfChartW + 10f
            canvas.drawBitmap(if (isRtl) occBmp else mixBmp, null, RectF(leftChartX, y, leftChartX + halfChartW, y + halfChartH), null)
            canvas.drawBitmap(if (isRtl) mixBmp else occBmp, null, RectF(rightChartX, y, rightChartX + halfChartW, y + halfChartH), null)
            mixBmp.recycle()
            occBmp.recycle()
            y += halfChartH + 12f

            ensureSpace(halfChartH + 12f)
            val expBmp = ReportChartBitmapRenderer.renderExpenseCategoriesBitmap(snapshot, f, fonts)
            val methBmp = ReportChartBitmapRenderer.renderPaymentMethodsBitmap(snapshot, f, fonts)
            canvas.drawBitmap(if (isRtl) methBmp else expBmp, null, RectF(leftChartX, y, leftChartX + halfChartW, y + halfChartH), null)
            canvas.drawBitmap(if (isRtl) expBmp else methBmp, null, RectF(rightChartX, y, rightChartX + halfChartW, y + halfChartH), null)
            expBmp.recycle()
            methBmp.recycle()
            y += halfChartH + 12f

            val agingBmp = ReportChartBitmapRenderer.renderOverdueAgingBitmap(snapshot, f, fonts)
            val agingPdfH = 152f
            ensureSpace(agingPdfH + 14f)
            canvas.drawBitmap(agingBmp, null, RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + agingPdfH), null)
            agingBmp.recycle()
            y += agingPdfH + 16f

            // Helper to render paginated structured tables
            fun renderTable(
                cols: List<TableCol>,
                rows: List<List<String>>,
                emptyText: String,
                totalsRow: List<String>? = null,
                extraFooterRows: List<List<String>> = emptyList()
            ) {
                val positions = mutableListOf<Float>()
                if (isRtl) {
                    var cursor = PAGE_WIDTH - MARGIN
                    cols.forEach { c -> cursor -= c.width; positions.add(cursor) }
                } else {
                    var cursor = MARGIN
                    cols.forEach { c -> positions.add(cursor); cursor += c.width }
                }

                fun drawHeader(): Float {
                    val hLayouts = cols.map { c -> layout(c.header, thPaint, c.width - 8f, isRtl, c.align) }
                    val h = (hLayouts.maxOfOrNull { it.height } ?: 14) + 12f
                    ensureSpace(h + 26f)
                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + h, emeraldDark)
                    hLayouts.forEachIndexed { idx, l ->
                        drawStatic(canvas, l, positions[idx] + 4f, y + (h - l.height) / 2f)
                    }
                    y += h
                    return h
                }

                drawHeader()
                if (rows.isEmpty()) {
                    val el = layout(emptyText, mutedPaint, CONTENT_WIDTH - 16f, isRtl, Layout.Alignment.ALIGN_CENTER)
                    val rh = el.height + 16f
                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rh, slateCard)
                    canvas.drawLine(MARGIN, y + rh, PAGE_WIDTH - MARGIN, y + rh, dividerPaint)
                    drawStatic(canvas, el, MARGIN + 8f, y + 8f)
                    y += rh + 12f
                    return
                }

                rows.forEachIndexed { rIdx, row ->
                    val cellLayouts = row.mapIndexed { cIdx, txt ->
                        val col = cols[cIdx]
                        val p = if (cIdx == cols.lastIndex) bodyBoldPaint else bodyPaint
                        layout(txt.ifBlank { "-" }, p, col.width - 8f, isRtl, col.align)
                    }
                    val rh = (cellLayouts.maxOfOrNull { it.height } ?: 12) + 9f
                    if (y + rh > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                        newPage()
                        drawHeader()
                    }
                    if (rIdx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rh, rowAltPaint)
                    }
                    canvas.drawLine(MARGIN, y + rh, PAGE_WIDTH - MARGIN, y + rh, dividerPaint)
                    cellLayouts.forEachIndexed { cIdx, l ->
                        drawStatic(canvas, l, positions[cIdx] + 4f, y + (rh - l.height) / 2f)
                    }
                    y += rh
                }

                val allFooterRows = buildList {
                    if (totalsRow != null) add(totalsRow)
                    addAll(extraFooterRows)
                }
                allFooterRows.forEach { fRow ->
                    val tLayouts = fRow.mapIndexed { cIdx, txt ->
                        layout(txt, bodyBoldPaint, cols[cIdx].width - 8f, isRtl, cols[cIdx].align)
                    }
                    val th = (tLayouts.maxOfOrNull { it.height } ?: 12) + 10f
                    if (y + th > PAGE_HEIGHT - MARGIN - FOOTER_SPACE) {
                        newPage()
                        drawHeader()
                    }
                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + th, totalFillPaint)
                    canvas.drawLine(MARGIN, y + th, PAGE_WIDTH - MARGIN, y + th, dividerPaint)
                    tLayouts.forEachIndexed { cIdx, l ->
                        drawStatic(canvas, l, positions[cIdx] + 4f, y + (th - l.height) / 2f)
                    }
                    y += th
                }
                y += 14f
            }

            // -----------------------------------------------------------------
            // TABLE 1: REVENUES & RECEIPTS
            // -----------------------------------------------------------------
            val normalizedLedger = ReportsAnalyticsEngine.buildNormalizedLedgerRows(snapshot, sequenceResolution)
            drawSectionHeader("سجل الإيرادات والسندات والتحصيلات", "Revenues, Receipts & Collections Ledger", normalizedLedger.size)
            val paymentCols = listOf(
                TableCol(f.label("السند / القسط", "Receipt / Inst"), 86f),
                TableCol(f.label("المستأجر", "Tenant"), 104f),
                TableCol(f.label("البيان والوسيلة", "Category & Method"), 106f),
                TableCol(f.label("المُصدر", "Issued By"), 72f),
                TableCol(f.label("التاريخ", "Date"), 63f, Layout.Alignment.ALIGN_CENTER),
                TableCol(f.label("الحالة", "Status"), 44f, Layout.Alignment.ALIGN_CENTER),
                TableCol(f.label("المبلغ", "Amount"), 64f, Layout.Alignment.ALIGN_OPPOSITE)
            )
            val paymentRows = normalizedLedger.map { row ->
                val instCode = row.installmentCode
                val recNo = row.originalPayment?.let { p ->
                    ReceiptNumberFormatter.resolveDisplayReceiptNumber(
                        p.receiptNumber, p.id, settings, f, p.paidDateMillis ?: p.dueDateMillis
                    )
                } ?: f.localizeDigits(row.receiptNumber)
                val recAndInst = if (instCode.isNotBlank()) "$recNo\n${f.label("قسط", "Inst")} ${f.localizeDigits(instCode)}" else recNo
                val catAndMeth = "${f.paymentCategoryLabel(row.category)}\n${f.paymentMethodLabel(row.paymentMethod)}"
                listOf(
                    recAndInst,
                    row.tenantName,
                    catAndMeth,
                    row.issuedByName.ifBlank { "-" },
                    f.formatDate(row.paidDateMillis ?: row.dueDateMillis),
                    f.label(row.statusAr, row.statusEn),
                    f.formatAmount(row.amount)
                )
            }
            val separatedFooters = if (paymentRows.isNotEmpty()) {
                listOf(
                    listOf(f.label("إجمالي النقد المحصل", "Gross Cash Collected"), "", "", "", "", "", f.formatAmount(k.grossCashInflowTotal)),
                    listOf(f.label("الإيجار المحصل", "Collected Rent"), "", "", "", "", "", f.formatAmount(k.rentCollectedTotal)),
                    listOf(f.label("إيرادات تشغيلية أخرى", "Other Operating Rev."), "", "", "", "", "", f.formatAmount(k.otherOperatingCollectedTotal)),
                    listOf(f.label("التأمينات المستردة (مستبعدة)", "Deposits (Excluded)"), "", "", "", "", "", f.formatAmount(k.securityDepositsCollectedTotal)),
                    listOf(f.label("دفعات مقدمة غير مخصصة", "Advances (Excluded)"), "", "", "", "", "", f.formatAmount(k.advanceCollectedTotal)),
                    listOf(f.label("تحصيلات غير مخصصة", "Unallocated Coll."), "", "", "", "", "", f.formatAmount(k.unallocatedCollectedTotal)),
                    listOf(f.label("المستحقات المؤكدة غير المسددة", "Confirmed Unpaid"), "", "", "", "", "", f.formatAmount(k.expectedTotal))
                )
            } else {
                emptyList()
            }
            renderTable(
                cols = paymentCols,
                rows = paymentRows,
                emptyText = f.label("لا توجد سندات أو تحصيلات ضمن هذه الفترة", "No receipts or collections recorded in this period"),
                totalsRow = if (paymentRows.isNotEmpty()) listOf(
                    f.label("الإيراد التشغيلي المحصل", "Operating Collected Total"), "", "", "", "", "", f.formatAmount(k.collectedTotal)
                ) else null,
                extraFooterRows = separatedFooters
            )

            // -----------------------------------------------------------------
            // TABLE 2: EXPENSES & MAINTENANCE
            // -----------------------------------------------------------------
            if (settings.reportShowExpensesSection) {
                drawSectionHeader("سجل المصاريف والصيانة", "Expenses & Maintenance", snapshot.filteredExpenses.size)
                val expCols = listOf(
                    TableCol(f.label("البيان", "Title"), 134f),
                    TableCol(f.label("الفئة", "Category"), 95f),
                    TableCol(f.label("العقار / الوحدة", "Property / Unit"), 102f),
                    TableCol(f.label("التاريخ", "Date"), 68f, Layout.Alignment.ALIGN_CENTER),
                    TableCol(f.label("الحالة", "Status"), 66f, Layout.Alignment.ALIGN_CENTER),
                    TableCol(f.label("المبلغ", "Amount"), 74f, Layout.Alignment.ALIGN_OPPOSITE)
                ) // sum = 539f
                val expRows = snapshot.filteredExpenses.map { e ->
                    val loc = listOf(e.propertyNameSnapshot, e.unitNumberSnapshot).filter { it.isNotBlank() }.joinToString(" • ")
                    listOf(
                        e.title,
                        f.expenseCategoryLabel(e.categoryEnum),
                        loc,
                        f.formatDate(e.dateMillis),
                        f.expenseStatusLabel(e.statusEnum),
                        f.formatAmount(e.amount)
                    )
                }
                renderTable(
                    cols = expCols,
                    rows = expRows,
                    emptyText = f.label("لا توجد مصاريف في هذه الفترة", "No expenses in this period"),
                    totalsRow = if (expRows.isNotEmpty()) listOf(
                        f.label("إجمالي المصاريف", "Total Expenses"), "", "", "", "", f.formatAmount(k.expensesTotal)
                    ) else null
                )
            }

            // -----------------------------------------------------------------
            // TABLE 3: PROPERTY PERFORMANCE
            // -----------------------------------------------------------------
            drawSectionHeader("أداء العقارات", "Property Performance", snapshot.propertyPerformances.size)
            val propCols = listOf(
                TableCol(f.label("العقار", "Property"), 129f),
                TableCol(f.label("الوحدات / الإشغال", "Units / Occ"), 86f, Layout.Alignment.ALIGN_CENTER),
                TableCol(f.label("المحصل", "Collected"), 82f, Layout.Alignment.ALIGN_OPPOSITE),
                TableCol(f.label("غير مسدد", "Unpaid"), 80f, Layout.Alignment.ALIGN_OPPOSITE),
                TableCol(f.label("المصاريف", "Expenses"), 80f, Layout.Alignment.ALIGN_OPPOSITE),
                TableCol(f.label("صافي الدخل", "Net Income"), 82f, Layout.Alignment.ALIGN_OPPOSITE)
            ) // sum = 539f
            val propRows = snapshot.propertyPerformances.map { r ->
                listOf(
                    r.property.name,
                    "${f.formatInt(r.occupiedUnits)}/${f.formatInt(r.leasableUnits)} (${f.formatPercent(r.occupancyRate)})",
                    f.formatAmount(r.collectedAmount),
                    f.formatAmount(r.pendingAmount + r.overdueAmount),
                    f.formatAmount(r.totalExpensesAmount),
                    f.formatAmount(r.netIncome)
                )
            }
            renderTable(
                cols = propCols,
                rows = propRows,
                emptyText = f.label("لا توجد عقارات مسجلة", "No properties recorded")
            )

            // -----------------------------------------------------------------
            // TABLE 4: TENANT BALANCES & CONTRACTS
            // -----------------------------------------------------------------
            if (settings.reportShowContractsSection) {
                drawSectionHeader("أرصدة المستأجرين والعقود", "Tenant Balances & Contracts", snapshot.tenantBalances.size)
                val tenCols = listOf(
                    TableCol(f.label("المستأجر", "Tenant"), 129f),
                    TableCol(f.label("العقار / الوحدة", "Property / Unit"), 102f),
                    TableCol(f.label("الأقساط", "Inst."), 60f, Layout.Alignment.ALIGN_CENTER),
                    TableCol(f.label("المحصل", "Collected"), 82f, Layout.Alignment.ALIGN_OPPOSITE),
                    TableCol(f.label("المعلق", "Pending"), 82f, Layout.Alignment.ALIGN_OPPOSITE),
                    TableCol(f.label("المتأخر", "Overdue"), 84f, Layout.Alignment.ALIGN_OPPOSITE)
                ) // sum = 539f
                val tenRows = snapshot.tenantBalances.map { row ->
                    val loc = listOf(row.propertyName, row.unitLabel).filter { it.isNotBlank() }.joinToString(" • ")
                    listOf(
                        row.tenant.fullName,
                        loc,
                        "${f.formatInt(row.paidInstallmentsCount)}/${f.formatInt(row.totalInstallmentsCount)}",
                        f.formatAmount(row.totalCollected),
                        f.formatAmount(row.totalPending),
                        f.formatAmount(row.totalOverdue)
                    )
                }
                renderTable(
                    cols = tenCols,
                    rows = tenRows,
                    emptyText = f.label("لا يوجد مستأجرون مسجلون", "No tenants recorded")
                )
            }

            // -----------------------------------------------------------------
            // TABLE 5: INSTALLMENT PLAN TRACKING
            // -----------------------------------------------------------------
            if (snapshot.installmentPlans.isNotEmpty()) {
                drawSectionHeader("تتبع خطط الأقساط المجدولة", "Installment Plan Tracking", snapshot.installmentPlans.size)
                val planCols = listOf(
                    TableCol(f.label("الخطة", "Plan #"), 58f, Layout.Alignment.ALIGN_CENTER),
                    TableCol(f.label("المستأجر", "Tenant"), 135f),
                    TableCol(f.label("المدفوع / الكل", "Paid / Total"), 82f, Layout.Alignment.ALIGN_CENTER),
                    TableCol(f.label("المتوقع", "Expected"), 88f, Layout.Alignment.ALIGN_OPPOSITE),
                    TableCol(f.label("المحصل", "Collected"), 88f, Layout.Alignment.ALIGN_OPPOSITE),
                    TableCol(f.label("المتبقي", "Remaining"), 88f, Layout.Alignment.ALIGN_OPPOSITE)
                ) // sum = 539f
                val planRows = snapshot.installmentPlans.map { plan ->
                    val seqLbl = if (plan.schedule.planSequence > 0) "#${f.formatInt(plan.schedule.planSequence)}" else "#${f.formatInt(plan.schedule.id.toInt())}"
                    listOf(
                        seqLbl,
                        plan.tenantName.ifBlank { "-" },
                        "${f.formatInt(plan.paidCount)}/${f.formatInt(plan.totalInstallments)}",
                        f.formatAmount(plan.expectedTotal),
                        f.formatAmount(plan.collectedTotal),
                        f.formatAmount(plan.remainingTotal)
                    )
                }
                renderTable(cols = planCols, rows = planRows, emptyText = "")
            }

            // -----------------------------------------------------------------
            // TABLE 6: MONTHLY SUMMARY
            // -----------------------------------------------------------------
            if (snapshot.monthlySeries.isNotEmpty()) {
                drawSectionHeader("الملخص الشهري للتدفق النقدي", "Monthly Cashflow Summary", snapshot.monthlySeries.size)
                val monthCols = listOf(
                    TableCol(f.label("الشهر", "Month"), 115f),
                    TableCol(f.label("السندات", "Receipts"), 60f, Layout.Alignment.ALIGN_CENTER),
                    TableCol(f.label("المحصل", "Collected"), 94f, Layout.Alignment.ALIGN_OPPOSITE),
                    TableCol(f.label("غير مسدد", "Unpaid"), 90f, Layout.Alignment.ALIGN_OPPOSITE),
                    TableCol(f.label("المصاريف", "Expenses"), 90f, Layout.Alignment.ALIGN_OPPOSITE),
                    TableCol(f.label("الصافي", "Net"), 90f, Layout.Alignment.ALIGN_OPPOSITE)
                ) // sum = 539f
                val monthRows = snapshot.monthlySeries.map { pt ->
                    val mName = "${ReportPeriodFilter.monthDisplayName(pt.monthOneBased, documentLanguage)} ${f.formatInt(pt.year)}"
                    listOf(
                        mName,
                        f.formatInt(pt.receiptsCount),
                        f.formatAmount(pt.collectedAmount),
                        f.formatAmount(pt.pendingAndOverdueAmount),
                        f.formatAmount(pt.expensesAmount),
                        f.formatAmount(pt.netAmount)
                    )
                }
                renderTable(cols = monthCols, rows = monthRows, emptyText = "")
            }

            // -----------------------------------------------------------------
            // TABLE 7: LEGAL PROCEDURES REFERENCE (NO DOUBLE-COUNTING)
            // -----------------------------------------------------------------
            if (snapshot.filteredLegalActions.isNotEmpty()) {
                drawSectionHeader("سجل الإجراءات القانونية (مرجعي)", "Legal Procedures Reference", snapshot.filteredLegalActions.size)
                val legalCols = listOf(
                    TableCol(f.label("الإجراء", "Action"), 135f),
                    TableCol(f.label("العقار / الوحدة", "Property / Unit"), 115f),
                    TableCol(f.label("المرجع", "Ref #"), 75f),
                    TableCol(f.label("التاريخ", "Date"), 66f, Layout.Alignment.ALIGN_CENTER),
                    TableCol(f.label("الحالة", "Status"), 72f, Layout.Alignment.ALIGN_CENTER),
                    TableCol(f.label("المطالبة (مرجعي)", "Claim (Ref)"), 76f, Layout.Alignment.ALIGN_OPPOSITE)
                ) // sum = 539f
                val legalRows = snapshot.filteredLegalActions.map { la ->
                    val loc = listOf(la.propertyNameSnapshot, la.unitNumberSnapshot).filter { it.isNotBlank() }.joinToString(" • ")
                    listOf(
                        f.legalActionTypeLabel(la.actionTypeEnum),
                        loc,
                        la.caseOrRequestNumber.ifBlank { "-" },
                        f.formatDate(la.actionDateMillis),
                        f.legalActionStatusLabel(la.statusEnum),
                        f.formatAmount(la.claimedAmount)
                    )
                }
                renderTable(cols = legalCols, rows = legalRows, emptyText = "")
            }

            drawFooter()
            pdf.finishPage(page)
            FileOutputStream(file).use { out ->
                pdf.writeTo(out)
            }
        } finally {
            pdf.close()
        }
        file
    }

    private fun tp(color: Int, size: Float, typeface: Typeface): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = size
            this.typeface = typeface
            this.textAlign = Paint.Align.LEFT
        }

    private fun layout(
        text: String,
        paint: TextPaint,
        maxWidth: Float,
        isRtl: Boolean,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeText = text.ifEmpty { " " }
        return StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, maxWidth.toInt().coerceAtLeast(20))
            .setAlignment(alignment)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .setLineSpacing(1.5f, 1.05f)
            .build()
    }

    private fun drawStatic(canvas: Canvas, layout: StaticLayout, leftX: Float, topY: Float) {
        canvas.save()
        canvas.translate(leftX, topY)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun loadSafeBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val bytes = com.example.storage.LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(File(path))
            ?: return null
        if (bytes.isEmpty()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxDim / sample > 512) sample *= 2
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        }.getOrNull()
    }
}
