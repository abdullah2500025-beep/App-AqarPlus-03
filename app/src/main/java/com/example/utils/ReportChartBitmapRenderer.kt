package com.example.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.reports.AgingBucket
import com.example.domain.reports.ReportsAnalyticsSnapshot

object ReportChartBitmapRenderer {

    private val COLOR_BG = Color.parseColor("#FFFFFF")
    private val COLOR_CARD_BG = Color.parseColor("#F8FAFC")
    private val COLOR_BORDER = Color.parseColor("#CBD5E1")
    private val COLOR_TITLE = Color.parseColor("#0F172A")
    private val COLOR_MUTED = Color.parseColor("#64748B")
    private val COLOR_EMERALD = Color.parseColor("#059669")
    private val COLOR_EMERALD_DARK = Color.parseColor("#065F46")
    private val COLOR_RED = Color.parseColor("#DC2626")
    private val COLOR_AMBER = Color.parseColor("#D97706")
    private val COLOR_INDIGO = Color.parseColor("#4F46E5")
    private val COLOR_TEAL = Color.parseColor("#0F766E")
    private val COLOR_TRACK = Color.parseColor("#E2E8F0")

    fun renderMonthlyCashflowBitmap(
        snapshot: ReportsAnalyticsSnapshot,
        f: DocumentFormattingContext,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int = 1080,
        height: Int = 460
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val isRtl = f.isRtl
        drawCardShell(canvas, width, height)

        val title = f.label("التدفق النقدي الشهري (الإيرادات مقابل المصاريف)", "Monthly Cashflow (Revenue vs Expenses)")
        drawStatic(canvas, title, textPaint(COLOR_TITLE, 24f, fonts.bold), width - 48f, isRtl, 24f, 18f)

        val series = snapshot.monthlySeries.takeLast(8)
        if (series.isEmpty()) {
            drawEmptyMessage(canvas, f.label("لا توجد حركات مالية ضمن الفترة", "No transactions in period"), fonts, width, height, isRtl)
            return bmp
        }

        val maxVal = series.maxOfOrNull { maxOf(it.collectedAmount, it.expensesAmount, 1.0) } ?: 1.0
        val chartLeft = 36f
        val chartRight = width - 36f
        val chartTop = 86f
        val chartBottom = height - 86f
        val chartH = (chartBottom - chartTop).coerceAtLeast(60f)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TRACK
            strokeWidth = 2f
        }
        for (i in 0..3) {
            val y = chartTop + (chartH / 3f) * i
            canvas.drawLine(chartLeft, y, chartRight, y, gridPaint)
        }

        val slotW = (chartRight - chartLeft) / series.size
        val barW = (slotW * 0.28f).coerceAtMost(38f)
        val revPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_EMERALD }
        val expPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_RED }
        val netLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INDIGO
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
        }
        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_INDIGO }
        val dotWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        val netPts = mutableListOf<Pair<Float, Float>>()
        val labelPaint = textPaint(COLOR_MUTED, 18f, fonts.regular)

        series.forEachIndexed { idx, pt ->
            val cx = chartLeft + idx * slotW + slotW / 2f
            val revH = ((pt.collectedAmount / maxVal).toFloat().coerceIn(0f, 1f) * chartH).coerceAtLeast(4f)
            val expH = ((pt.expensesAmount / maxVal).toFloat().coerceIn(0f, 1f) * chartH).coerceAtLeast(4f)

            canvas.drawRoundRect(
                RectF(cx - barW - 3f, chartBottom - revH, cx - 3f, chartBottom),
                6f, 6f, revPaint
            )
            canvas.drawRoundRect(
                RectF(cx + 3f, chartBottom - expH, cx + 3f + barW, chartBottom),
                6f, 6f, expPaint
            )
            val netRatio = (pt.netAmount.coerceAtLeast(0.0) / maxVal).toFloat().coerceIn(0f, 1f)
            netPts.add(cx to (chartBottom - chartH * netRatio))

            val monthLbl = f.localizeDigits("${pt.monthOneBased}/${pt.year % 100}")
            drawStatic(canvas, monthLbl, labelPaint, slotW, isRtl, chartLeft + idx * slotW, chartBottom + 8f, Layout.Alignment.ALIGN_CENTER)
        }

        if (netPts.size >= 2) {
            val path = Path().apply {
                moveTo(netPts.first().first, netPts.first().second)
                for (i in 1 until netPts.size) lineTo(netPts[i].first, netPts[i].second)
            }
            canvas.drawPath(path, netLinePaint)
        }
        netPts.forEach { (px, py) ->
            canvas.drawCircle(px, py, 7f, dotWhite)
            canvas.drawCircle(px, py, 5f, dotFill)
        }

        val legendText = listOf(
            f.label("■ الإيرادات المحصلة", "■ Collected"),
            f.label("■ المصاريف", "■ Expenses"),
            f.label("● الصافي", "● Net")
        ).joinToString("    ")
        drawStatic(canvas, legendText, textPaint(COLOR_MUTED, 18f, fonts.bold), width - 48f, isRtl, 24f, height - 38f, Layout.Alignment.ALIGN_CENTER)
        return bmp
    }

    fun renderRevenueVsExpensesDonutBitmap(
        snapshot: ReportsAnalyticsSnapshot,
        f: DocumentFormattingContext,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int = 540,
        height: Int = 340
    ): Bitmap {
        val kpis = snapshot.kpis
        val items = listOf(
            Triple(f.label("المحصل", "Collected"), kpis.collectedTotal, COLOR_EMERALD),
            Triple(f.label("المعلق", "Pending"), kpis.pendingTotal, COLOR_AMBER),
            Triple(f.label("المتأخر", "Overdue"), kpis.overdueTotal, COLOR_RED),
            Triple(f.label("المصاريف", "Expenses"), kpis.expensesTotal, COLOR_INDIGO)
        )
        return renderDonutCard(
            title = f.label("التوزيع المالي", "Financial Mix"),
            centerTop = f.formatPercent(kpis.collectionRate),
            centerSub = f.label("التحصيل", "Collection"),
            items = items.map { (lbl, valNum, col) ->
                DonutSlice(lbl, valNum, f.formatAmount(valNum), col)
            },
            f = f,
            fonts = fonts,
            width = width,
            height = height
        )
    }

    fun renderOccupancyDonutBitmap(
        snapshot: ReportsAnalyticsSnapshot,
        f: DocumentFormattingContext,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int = 540,
        height: Int = 340
    ): Bitmap {
        val kpis = snapshot.kpis
        val slices = listOf(
            DonutSlice(f.label("مؤجرة", "Occupied"), kpis.occupiedUnits.toDouble(), f.formatInt(kpis.occupiedUnits), COLOR_EMERALD_DARK),
            DonutSlice(f.label("شاغرة", "Vacant"), kpis.vacantUnits.toDouble(), f.formatInt(kpis.vacantUnits), COLOR_AMBER),
            DonutSlice(f.label("صيانة", "Maintenance"), kpis.maintenanceUnits.toDouble(), f.formatInt(kpis.maintenanceUnits), COLOR_RED),
            DonutSlice(f.label("غير مؤهلة", "Not Eligible"), kpis.notEligibleUnits.toDouble(), f.formatInt(kpis.notEligibleUnits), COLOR_MUTED)
        ).filter { it.value > 0.0 || it.label == f.label("مؤجرة", "Occupied") || it.label == f.label("شاغرة", "Vacant") }

        return renderDonutCard(
            title = f.label("إشغال الوحدات", "Unit Occupancy"),
            centerTop = f.formatPercent(kpis.occupancyRate),
            centerSub = f.label("إشغال", "Occupied"),
            items = slices,
            f = f,
            fonts = fonts,
            width = width,
            height = height
        )
    }

    fun renderExpenseCategoriesBitmap(
        snapshot: ReportsAnalyticsSnapshot,
        f: DocumentFormattingContext,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int = 540,
        height: Int = 340
    ): Bitmap {
        val palette = listOf(COLOR_RED, COLOR_AMBER, COLOR_INDIGO, COLOR_TEAL, COLOR_EMERALD)
        val bars = snapshot.expenseCategoryBreakdown.mapIndexed { idx, item ->
            BarRow(
                label = "${f.expenseCategoryLabel(item.category)} (${f.formatInt(item.count)})",
                valueLabel = "${f.formatAmount(item.totalAmount)} • ${f.formatPercent(item.ratio)}",
                ratio = item.ratio.toFloat(),
                color = palette[idx % palette.size]
            )
        }
        return renderHorizontalBarsCard(
            title = f.label("المصاريف حسب الفئة", "Expenses by Category"),
            rows = bars,
            emptyMsg = f.label("لا توجد مصاريف", "No expenses"),
            f = f,
            fonts = fonts,
            width = width,
            height = height
        )
    }

    fun renderPaymentMethodsBitmap(
        snapshot: ReportsAnalyticsSnapshot,
        f: DocumentFormattingContext,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int = 540,
        height: Int = 340
    ): Bitmap {
        val palette = listOf(COLOR_EMERALD_DARK, COLOR_EMERALD, COLOR_TEAL, COLOR_INDIGO, COLOR_AMBER)
        val bars = snapshot.paymentMethodBreakdown.mapIndexed { idx, item ->
            BarRow(
                label = "${f.paymentMethodLabel(item.method)} (${f.formatInt(item.count)})",
                valueLabel = "${f.formatAmount(item.collectedAmount)} • ${f.formatPercent(item.ratio)}",
                ratio = item.ratio.toFloat(),
                color = palette[idx % palette.size]
            )
        }
        return renderHorizontalBarsCard(
            title = f.label("وسائل الدفع", "Payment Methods"),
            rows = bars,
            emptyMsg = f.label("لا توجد دفعات", "No payments"),
            f = f,
            fonts = fonts,
            width = width,
            height = height
        )
    }

    fun renderOverdueAgingBitmap(
        snapshot: ReportsAnalyticsSnapshot,
        f: DocumentFormattingContext,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int = 1080,
        height: Int = 300
    ): Bitmap {
        val bars = snapshot.agingBuckets.filter { it.paymentsCount > 0 }.map { row ->
            val col = when (row.bucket) {
                AgingBucket.NOT_DUE_YET -> COLOR_EMERALD_DARK
                AgingBucket.DAYS_0_30 -> COLOR_AMBER
                AgingBucket.DAYS_31_60 -> COLOR_INDIGO
                AgingBucket.DAYS_61_90, AgingBucket.DAYS_90_PLUS -> COLOR_RED
            }
            BarRow(
                label = "${row.bucket.label(f)} (${f.formatInt(row.paymentsCount)})",
                valueLabel = "${f.formatAmount(row.amount)} • ${f.formatPercent(row.ratio)}",
                ratio = row.ratio.toFloat(),
                color = col
            )
        }
        return renderHorizontalBarsCard(
            title = f.label("تحليل أعمار الذمم والمتأخرات", "Receivables & Overdue Aging"),
            rows = bars,
            emptyMsg = f.label("لا توجد مستحقات معلقة أو متأخرة", "No unpaid receivables"),
            f = f,
            fonts = fonts,
            width = width,
            height = height
        )
    }

    private data class DonutSlice(val label: String, val value: Double, val valueFormatted: String, val color: Int)
    private data class BarRow(val label: String, val valueLabel: String, val ratio: Float, val color: Int)

    private fun renderDonutCard(
        title: String,
        centerTop: String,
        centerSub: String,
        items: List<DonutSlice>,
        f: DocumentFormattingContext,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int,
        height: Int
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val isRtl = f.isRtl
        drawCardShell(canvas, width, height)
        drawStatic(canvas, title, textPaint(COLOR_TITLE, 22f, fonts.bold), width - 40f, isRtl, 20f, 16f)

        val total = items.sumOf { it.value }
        val ringDia = 178f
        val ringX = if (isRtl) width - 24f - ringDia else 24f
        val ringY = 80f
        val rect = RectF(ringX + 14f, ringY + 14f, ringX + ringDia - 14f, ringY + ringDia - 14f)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 28f
        }
        if (total <= 0.0) {
            strokePaint.color = COLOR_TRACK
            canvas.drawArc(rect, 0f, 360f, false, strokePaint)
        } else {
            var start = -90f
            items.forEach { s ->
                val sweep = ((s.value / total) * 360.0).toFloat()
                if (sweep > 0f) {
                    strokePaint.color = s.color
                    canvas.drawArc(rect, start, sweep, false, strokePaint)
                    start += sweep
                }
            }
        }

        drawStatic(canvas, centerTop, textPaint(COLOR_TITLE, 22f, fonts.bold), ringDia - 40f, isRtl, ringX + 20f, ringY + 66f, Layout.Alignment.ALIGN_CENTER)
        drawStatic(canvas, centerSub, textPaint(COLOR_MUTED, 15f, fonts.regular), ringDia - 40f, isRtl, ringX + 20f, ringY + 96f, Layout.Alignment.ALIGN_CENTER)

        val legendW = width - ringDia - 64f
        val legendX = if (isRtl) 20f else ringX + ringDia + 20f
        var ly = 82f
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        items.take(5).forEach { s ->
            dotPaint.color = s.color
            val dotCx = if (isRtl) legendX + legendW - 8f else legendX + 8f
            canvas.drawCircle(dotCx, ly + 12f, 6f, dotPaint)
            val txtX = if (isRtl) legendX else legendX + 20f
            drawStatic(canvas, "${s.label}: ${s.valueFormatted}", textPaint(COLOR_TITLE, 16f, fonts.bold), legendW - 22f, isRtl, txtX, ly)
            ly += 48f
        }
        return bmp
    }

    private fun renderHorizontalBarsCard(
        title: String,
        rows: List<BarRow>,
        emptyMsg: String,
        f: DocumentFormattingContext,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int,
        height: Int
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val isRtl = f.isRtl
        drawCardShell(canvas, width, height)
        drawStatic(canvas, title, textPaint(COLOR_TITLE, 22f, fonts.bold), width - 40f, isRtl, 20f, 16f)

        if (rows.isEmpty()) {
            drawEmptyMessage(canvas, emptyMsg, fonts, width, height, isRtl)
            return bmp
        }

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TRACK }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val barLeft = 24f
        val barWidth = width - 48f
        var y = 70f
        val visible = rows.take(5)
        val step = ((height - 90f) / visible.size.coerceAtLeast(1)).coerceIn(42f, 56f)

        visible.forEach { row ->
            val ratio = row.ratio.coerceIn(0f, 1f)
            val txt = "${row.label}  •  ${row.valueLabel}"
            drawStatic(canvas, txt, textPaint(COLOR_TITLE, 16f, fonts.bold), barWidth, isRtl, barLeft, y)
            val barTop = y + 24f
            canvas.drawRoundRect(RectF(barLeft, barTop, barLeft + barWidth, barTop + 12f), 6f, 6f, trackPaint)
            if (ratio > 0f) {
                fillPaint.color = row.color
                val fillW = (barWidth * ratio).coerceAtLeast(10f)
                val fl = if (isRtl) barLeft + barWidth - fillW else barLeft
                canvas.drawRoundRect(RectF(fl, barTop, fl + fillW, barTop + 12f), 6f, 6f, fillPaint)
            }
            y += step
        }
        return bmp
    }

    private fun drawCardShell(canvas: Canvas, width: Int, height: Int) {
        canvas.drawColor(COLOR_BG)
        val r = RectF(2f, 2f, width - 2f, height - 2f)
        canvas.drawRoundRect(r, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_CARD_BG })
        canvas.drawRoundRect(r, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2f
        })
    }

    private fun drawEmptyMessage(
        canvas: Canvas,
        message: String,
        fonts: ReceiptCanvasRenderer.Fonts,
        width: Int,
        height: Int,
        isRtl: Boolean
    ) {
        drawStatic(
            canvas,
            message,
            textPaint(COLOR_MUTED, 19f, fonts.regular),
            width - 48f,
            isRtl,
            24f,
            height / 2f - 12f,
            Layout.Alignment.ALIGN_CENTER
        )
    }

    private fun textPaint(color: Int, size: Float, typeface: TypefacePairAlias): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = size
            this.typeface = typeface
            this.textAlign = Paint.Align.LEFT
        }

    private fun drawStatic(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        maxWidth: Float,
        isRtl: Boolean,
        leftX: Float,
        topY: Float,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ) {
        val layout = StaticLayout.Builder.obtain(text.ifEmpty { " " }, 0, text.length.coerceAtLeast(1), paint, maxWidth.toInt().coerceAtLeast(24))
            .setAlignment(alignment)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(leftX, topY)
        layout.draw(canvas)
        canvas.restore()
    }
}

private typealias TypefacePairAlias = android.graphics.Typeface
