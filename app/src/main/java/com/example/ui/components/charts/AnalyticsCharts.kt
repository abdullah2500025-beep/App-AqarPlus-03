package com.example.ui.components.charts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UnitStatus
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.reports.AgingBucket
import com.example.domain.reports.AgingBucketRow
import com.example.domain.reports.ExpenseBreakdownItem
import com.example.domain.reports.MethodBreakdownItem
import com.example.domain.reports.MonthlyCashflowPoint
import com.example.domain.reports.PropertyPerformanceRow
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportsAnalyticsSnapshot
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

@Composable
fun ChartCardContainer(
    title: String,
    subtitle: String = "",
    testTag: String = "",
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun ChartEmptyFallback(message: String) {
    val colors = AppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.canvasBg),
        contentAlignment = Alignment.Center
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
    }
}

/**
 * 1. Monthly Cashflow Grouped Bar Chart (Revenue vs Expenses + Net trend line) with tap inspection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlyCashflowChartCard(
    monthlySeries: List<MonthlyCashflowPoint>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val visibleSeries = remember(monthlySeries) { monthlySeries.takeLast(8) }
    var selectedIdx by remember(visibleSeries) { mutableIntStateOf((visibleSeries.size - 1).coerceAtLeast(0)) }

    ChartCardContainer(
        title = tr("التدفق النقدي الشهري (الإيرادات مقابل المصاريف)", "Monthly Cashflow Trend (Revenue vs Expenses)"),
        subtitle = tr("اضغط على أي شهر لعرض التفاصيل الدقيقة", "Tap any month bar to inspect details"),
        testTag = "chart_monthly_cashflow",
        modifier = modifier
    ) {
        if (visibleSeries.isEmpty()) {
            ChartEmptyFallback(tr("لا توجد حركات مالية ضمن الفترة المحددة", "No cashflow transactions in selected period"))
            return@ChartCardContainer
        }

        val maxVal = visibleSeries.maxOfOrNull { maxOf(it.collectedAmount, it.expensesAmount, 1.0) } ?: 1.0
        val revenueColor = colors.successText
        val expenseColor = colors.error
        val netColor = colors.primaryAccent
        val gridColor = colors.border

        // Selected month callout
        val selected = visibleSeries.getOrNull(selectedIdx) ?: visibleSeries.last()
        val docLang = if (lang == "en") DocumentLanguage.ENGLISH else DocumentLanguage.ARABIC
        val monthTitle = "${ReportPeriodFilter.monthDisplayName(selected.monthOneBased, docLang)} ${Formatters.formatCount(selected.year)}"
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.canvasBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(monthTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(
                        "${tr("السندات", "Receipts")}: ${Formatters.formatCount(selected.receiptsCount)} • ${tr("مصاريف", "Exp")}: ${Formatters.formatCount(selected.expensesCount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("+ ${Formatters.formatAmount(selected.collectedAmount, currencySymbol)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = revenueColor)
                    Text("- ${Formatters.formatAmount(selected.expensesAmount, currencySymbol)}", style = MaterialTheme.typography.labelMedium, color = expenseColor)
                    Text("${tr("الصافي:", "Net:")} ${Formatters.formatAmount(selected.netAmount, currencySymbol)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = netColor)
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp)
                .pointerInput(visibleSeries) {
                    detectTapGestures { offset ->
                        val slotW = size.width.toFloat() / visibleSeries.size.coerceAtLeast(1)
                        val tapped = (offset.x / slotW).toInt().coerceIn(0, visibleSeries.lastIndex)
                        selectedIdx = tapped
                    }
                }
        ) {
            val count = visibleSeries.size
            val slotW = size.width / count
            val topPad = 14.dp.toPx()
            val bottomPad = 8.dp.toPx()
            val chartH = (size.height - topPad - bottomPad).coerceAtLeast(20f)
            val baselineY = topPad + chartH

            // Horizontal dashed-feel gridlines
            for (g in 0..3) {
                val gy = topPad + (chartH / 3f) * g
                drawLine(color = gridColor.copy(alpha = 0.6f), start = Offset(0f, gy), end = Offset(size.width, gy), strokeWidth = 1.dp.toPx())
            }

            val netPoints = mutableListOf<Offset>()
            val barPairGap = 3.dp.toPx()
            val singleBarW = (slotW * 0.30f).coerceAtMost(22.dp.toPx())

            visibleSeries.forEachIndexed { idx, pt ->
                val center = idx * slotW + slotW / 2f
                if (idx == selectedIdx) {
                    drawRoundRect(
                        color = netColor.copy(alpha = 0.08f),
                        topLeft = Offset(idx * slotW + 2.dp.toPx(), 2.dp.toPx()),
                        size = Size(slotW - 4.dp.toPx(), size.height - 4.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }

                val revH = ((pt.collectedAmount / maxVal).toFloat().coerceIn(0f, 1f) * chartH).coerceAtLeast(3.dp.toPx())
                val expH = ((pt.expensesAmount / maxVal).toFloat().coerceIn(0f, 1f) * chartH).coerceAtLeast(3.dp.toPx())

                val leftBarX = center - singleBarW - barPairGap / 2f
                val rightBarX = center + barPairGap / 2f

                drawRoundRect(
                    color = revenueColor,
                    topLeft = Offset(leftBarX, baselineY - revH),
                    size = Size(singleBarW, revH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = expenseColor,
                    topLeft = Offset(rightBarX, baselineY - expH),
                    size = Size(singleBarW, expH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                val netRatio = (pt.netAmount.coerceAtLeast(0.0) / maxVal).toFloat().coerceIn(0f, 1f)
                netPoints.add(Offset(center, baselineY - chartH * netRatio))
            }

            if (netPoints.size >= 2) {
                val path = Path().apply {
                    moveTo(netPoints.first().x, netPoints.first().y)
                    for (i in 1 until netPoints.size) {
                        lineTo(netPoints[i].x, netPoints[i].y)
                    }
                }
                drawPath(path = path, color = netColor, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
            }
            netPoints.forEach { p ->
                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = p)
                drawCircle(color = netColor, radius = 2.6.dp.toPx(), center = p)
            }
        }

        // Month labels row
        Row(modifier = Modifier.fillMaxWidth()) {
            visibleSeries.forEachIndexed { idx, pt ->
                val isSelected = idx == selectedIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedIdx = idx },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${Formatters.formatCount(pt.monthOneBased)}/${Formatters.formatCount(pt.year % 100)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) colors.primaryAccent else colors.textMuted,
                        maxLines = 1
                    )
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LegendDot(revenueColor, tr("الإيرادات المحصلة", "Collected Revenue"))
            LegendDot(expenseColor, tr("المصاريف", "Expenses"))
            LegendDot(netColor, tr("مؤشر الصافي", "Net Trend"))
        }
    }
}

/**
 * 2. Revenue vs Expenses & Pending/Overdue Donut Chart with tap slice selection.
 */
@Composable
fun RevenueVsExpensesDonutCard(
    snapshot: ReportsAnalyticsSnapshot,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val kpis = snapshot.kpis
    val collectedLabel = tr("المحصل", "Collected")
    val pendingLabel = tr("المعلق", "Pending")
    val overdueLabel = tr("المتأخر", "Overdue")
    val expensesLabel = tr("المصاريف", "Expenses")
    val slices = remember(kpis, colors, collectedLabel, pendingLabel, overdueLabel, expensesLabel) {
        listOf(
            Triple(collectedLabel, kpis.collectedTotal, colors.successText),
            Triple(pendingLabel, kpis.pendingTotal, colors.tertiary),
            Triple(overdueLabel, kpis.overdueTotal, colors.error),
            Triple(expensesLabel, kpis.expensesTotal, colors.secondaryAccent)
        )
    }
    val totalSum = slices.sumOf { it.second }
    var selectedSlice by remember { mutableIntStateOf(0) }

    ChartCardContainer(
        title = tr("توزيع التدفق المالي العام", "Financial Mix Donut"),
        subtitle = tr("مقارنة التحصيل والمستحقات والمصاريف", "Collected vs Pending, Overdue & Expenses"),
        testTag = "chart_revenue_vs_expenses",
        modifier = modifier
    ) {
        if (totalSum <= 0.0) {
            ChartEmptyFallback(tr("لا توجد قيم مالية للعرض", "No financial amounts to chart"))
            return@ChartCardContainer
        }

        val activeSlice = slices.getOrNull(selectedSlice) ?: slices.first()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .pointerInput(slices) {
                            detectTapGestures { offset ->
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val angle = ((atan2(offset.y - cy, offset.x - cx) * 180.0 / PI) + 450.0) % 360.0
                                var acc = 0.0
                                slices.forEachIndexed { idx, (_, v, _) ->
                                    val sweep = (v / totalSum) * 360.0
                                    if (angle in acc..(acc + sweep)) {
                                        selectedSlice = idx
                                        return@detectTapGestures
                                    }
                                    acc += sweep
                                }
                            }
                        }
                ) {
                    val strokeW = 22.dp.toPx()
                    var startAngle = -90f
                    slices.forEachIndexed { idx, (_, value, sliceColor) ->
                        if (value > 0.0) {
                            val sweep = ((value / totalSum) * 360.0).toFloat()
                            drawArc(
                                color = sliceColor,
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(
                                    width = if (idx == selectedSlice) strokeW + 4.dp.toPx() else strokeW,
                                    cap = StrokeCap.Butt
                                )
                            )
                            startAngle += sweep
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        activeSlice.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1
                    )
                    Text(
                        "${((activeSlice.second / totalSum) * 100).toInt()}%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = activeSlice.third
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                slices.forEachIndexed { idx, (label, amount, col) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (idx == selectedSlice) col.copy(alpha = 0.1f) else Color.Transparent)
                            .clickable { selectedSlice = idx }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot(col, label)
                        Text(
                            Formatters.formatAmount(amount, currencySymbol),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3. Unit Occupancy Donut & Status Breakdown Card.
 */
@Composable
fun OccupancyStatusDonutCard(
    snapshot: ReportsAnalyticsSnapshot,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val kpis = snapshot.kpis

    ChartCardContainer(
        title = tr("حالة الوحدات ومعدل الإشغال", "Unit Occupancy & Status Breakdown"),
        subtitle = tr("تحسب نسبة الإشغال من الوحدات القابلة للتأجير فقط", "Occupancy calculated across leasable units only"),
        testTag = "chart_occupancy_donut",
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(modifier = Modifier.size(126.dp), contentAlignment = Alignment.Center) {
                val occSweep = (kpis.occupancyRate * 360.0).toFloat().coerceIn(0f, 360f)
                val vacSweep = (360f - occSweep).coerceAtLeast(0f)
                val track = colors.progressTrack
                val occColor = colors.primaryAccent
                val vacColor = colors.tertiary.copy(alpha = 0.65f)
                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    val strokeW = 18.dp.toPx()
                    if (kpis.leasableUnits == 0) {
                        drawArc(color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = Stroke(strokeW))
                    } else {
                        if (occSweep > 0f) {
                            drawArc(color = occColor, startAngle = -90f, sweepAngle = occSweep, useCenter = false, style = Stroke(strokeW))
                        }
                        if (vacSweep > 0f) {
                            drawArc(color = vacColor, startAngle = -90f + occSweep, sweepAngle = vacSweep, useCenter = false, style = Stroke(strokeW))
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${(kpis.occupancyRate * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(tr("إشغال", "Occupied"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                snapshot.unitStatusBreakdown.forEach { item ->
                    val statusColor = when (item.status) {
                        UnitStatus.OCCUPIED -> colors.primaryAccent
                        UnitStatus.VACANT -> colors.tertiary
                        UnitStatus.MAINTENANCE -> colors.error
                        UnitStatus.NOT_ELIGIBLE -> colors.textMuted
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot(statusColor, item.status.localizedLabel(lang))
                        Text(
                            "${Formatters.formatCount(item.count)} (${(item.ratio * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

/**
 * 4. Collection Progress Radial Gauge & Installment Completion.
 */
@Composable
fun CollectionGaugeCard(
    snapshot: ReportsAnalyticsSnapshot,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val kpis = snapshot.kpis
    val rate = kpis.collectionRate.toFloat().coerceIn(0f, 1f)
    val gaugeColor = when {
        rate >= 0.8f -> colors.successText
        rate >= 0.5f -> colors.primaryAccent
        else -> colors.amberText
    }
    val trackColor = colors.progressTrack

    ChartCardContainer(
        title = tr("مؤشر تقدم التحصيل", "Collection Progress Gauge"),
        subtitle = tr("نسبة المحصل الفعلي من إجمالي الفواتير والمطالبات", "Actual collected share of total billed dues"),
        testTag = "chart_collection_gauge",
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(modifier = Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    val strokeW = 16.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = 140f,
                        sweepAngle = 260f,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    if (rate > 0f) {
                        drawArc(
                            color = gaugeColor,
                            startAngle = 140f,
                            sweepAngle = 260f * rate,
                            useCenter = false,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(rate * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = gaugeColor)
                    Text(tr("تحصيل", "Collected"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricPairRow(tr("المحصل الفعلي", "Collected"), Formatters.formatAmount(kpis.collectedTotal, currencySymbol), colors.successText)
                MetricPairRow(tr("قيد الانتظار", "Pending"), Formatters.formatAmount(kpis.pendingTotal, currencySymbol), colors.tertiary)
                MetricPairRow(tr("متأخر السداد", "Overdue"), Formatters.formatAmount(kpis.overdueTotal, currencySymbol), colors.error)
                MetricPairRow(tr("خطط الأقساط", "Installment Plans"), Formatters.formatCount(snapshot.installmentPlans.size), colors.primaryAccent)
            }
        }
    }
}

/**
 * 5. Payment Methods Breakdown Horizontal Bars.
 */
@Composable
fun PaymentMethodsChartCard(
    breakdown: List<MethodBreakdownItem>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val palette = listOf(colors.primaryAccent, colors.successText, colors.tertiary, colors.secondaryAccent, colors.amberText)

    ChartCardContainer(
        title = tr("التحصيل حسب وسيلة الدفع", "Collections by Payment Method"),
        testTag = "chart_payment_methods",
        modifier = modifier
    ) {
        if (breakdown.isEmpty()) {
            ChartEmptyFallback(tr("لا توجد دفعات مصنفة حسب وسيلة الدفع", "No payment method data available"))
            return@ChartCardContainer
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            breakdown.forEachIndexed { idx, item ->
                val barColor = palette[idx % palette.size]
                val pct = item.ratio.toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${item.method.localizedLabel(lang)} (${Formatters.formatCount(item.count)})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            "${Formatters.formatAmount(item.collectedAmount, currencySymbol)} • ${(pct * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { pct },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = barColor,
                        trackColor = colors.progressTrack,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * 6. Expense Categories Donut + Category Progress Bars.
 */
@Composable
fun ExpenseCategoriesChartCard(
    breakdown: List<ExpenseBreakdownItem>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val palette = listOf(colors.error, colors.tertiary, colors.secondaryAccent, colors.amberText, colors.primaryAccent)

    ChartCardContainer(
        title = tr("توزيع المصاريف والصيانة حسب الفئة", "Expense Categories Breakdown"),
        testTag = "chart_expense_categories",
        modifier = modifier
    ) {
        if (breakdown.isEmpty()) {
            ChartEmptyFallback(tr("لا توجد مصاريف مسجلة في هذه الفترة", "No expenses recorded in this period"))
            return@ChartCardContainer
        }
        val totalExp = breakdown.sumOf { it.totalAmount }.coerceAtLeast(1.0)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    val strokeW = 16.dp.toPx()
                    var start = -90f
                    breakdown.forEachIndexed { idx, item ->
                        val sweep = ((item.totalAmount / totalExp) * 360.0).toFloat()
                        if (sweep > 0f) {
                            drawArc(
                                color = palette[idx % palette.size],
                                startAngle = start,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(strokeW)
                            )
                            start += sweep
                        }
                    }
                }
                Text(
                    Formatters.formatNumber(totalExp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                breakdown.forEachIndexed { idx, item ->
                    val c = palette[idx % palette.size]
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            LegendDot(c, item.category.localizedLabel(lang))
                            Text(
                                "${Formatters.formatAmount(item.totalAmount, currencySymbol)} (${(item.ratio * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { item.ratio.toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = c,
                            trackColor = colors.progressTrack
                        )
                    }
                }
            }
        }
    }
}

/**
 * 7. Property Revenue vs Net Income Leaderboard Horizontal Bars (Interactive drill-down).
 */
@Composable
fun PropertyLeaderboardChartCard(
    properties: List<PropertyPerformanceRow>,
    currencySymbol: String,
    onOpenPropertyDetail: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current

    ChartCardContainer(
        title = tr("ترتيب العقارات حسب صافي الدخل", "Property Net Income Leaderboard"),
        subtitle = tr("اضغط على أي عقار لفتح ملفه التفصيلي", "Tap a property bar to open its portfolio detail"),
        testTag = "chart_property_leaderboard",
        modifier = modifier
    ) {
        if (properties.isEmpty()) {
            ChartEmptyFallback(tr("لا توجد عقارات مسجلة", "No properties recorded"))
            return@ChartCardContainer
        }
        val maxAbs = properties.maxOfOrNull { maxOf(it.collectedAmount, kotlin.math.abs(it.netIncome), 1.0) } ?: 1.0
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            properties.take(8).forEach { row ->
                val ratio = (row.netIncome.coerceAtLeast(0.0) / maxAbs).toFloat().coerceIn(0f, 1f)
                val barColor = if (row.netIncome >= 0.0) colors.primaryAccent else colors.error
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenPropertyDetail(row.property.id) }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            row.property.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            Formatters.formatAmount(row.netIncome, currencySymbol),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = barColor,
                        trackColor = colors.progressTrack,
                        strokeCap = StrokeCap.Round
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${tr("محصل:", "Col:")} ${Formatters.formatNumber(row.collectedAmount)} • ${tr("مصاريف:", "Exp:")} ${Formatters.formatNumber(row.paidExpensesAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        Text(
                            "${tr("إشغال:", "Occ:")} ${(row.occupancyRate * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primaryAccent
                        )
                    }
                }
            }
        }
    }
}

/**
 * 8. Overdue & Receivables Aging Buckets Chart.
 */
@Composable
fun OverdueAgingChartCard(
    agingBuckets: List<AgingBucketRow>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val nonZero = agingBuckets.filter { it.paymentsCount > 0 }

    ChartCardContainer(
        title = tr("تحليل أعمار الذمم والمتأخرات", "Receivables & Overdue Aging"),
        subtitle = tr("توزيع الدفعات غير المسددة حسب عدد أيام الاستحقاق", "Unpaid invoices grouped by days past due"),
        testTag = "chart_overdue_aging",
        modifier = modifier
    ) {
        if (nonZero.isEmpty()) {
            ChartEmptyFallback(tr("ممتاز! لا توجد ذمم متأخرة أو مستحقات معلقة", "Great! No pending or overdue receivables"))
            return@ChartCardContainer
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            agingBuckets.filter { it.paymentsCount > 0 }.forEach { row ->
                val barColor = when (row.bucket) {
                    AgingBucket.NOT_DUE_YET -> colors.primaryAccent
                    AgingBucket.DAYS_0_30 -> colors.tertiary
                    AgingBucket.DAYS_31_60 -> colors.amberText
                    AgingBucket.DAYS_61_90, AgingBucket.DAYS_90_PLUS -> colors.error
                }
                val label = if (lang == "en") row.bucket.enLabel else row.bucket.arLabel
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "$label (${Formatters.formatCount(row.paymentsCount)})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            Formatters.formatAmount(row.amount, currencySymbol),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { row.ratio.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = barColor,
                        trackColor = colors.progressTrack,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val colors = AppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MetricPairRow(label: String, value: String, valueColor: Color) {
    val colors = AppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = valueColor)
    }
}
