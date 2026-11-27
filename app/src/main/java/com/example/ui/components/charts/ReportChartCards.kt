package com.example.ui.components.charts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.reports.AnalyticsSnapshot
import com.example.domain.reports.BreakdownSlice
import com.example.domain.reports.MonthlyCashflowPoint
import com.example.domain.reports.OverdueAgingBucket
import com.example.domain.reports.PropertyPerformanceRow
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters

@Composable
fun MonthlyCashflowChartCard(
    monthlySeries: List<MonthlyCashflowPoint>,
    currencySymbol: String
) {
    val colors = AppColors.current
    val maxVal = (monthlySeries.maxOfOrNull { maxOf(it.collected, it.expenses) } ?: 1.0).coerceAtLeast(1.0)

    ChartCardContainer(
        title = tr("التدفق النقدي الشهري", "Monthly Cashflow"),
        subtitle = tr("المحصّل مقابل المصاريف خلال 6 أشهر", "Collected vs Expenses (6 Months)")
    ) {
        if (monthlySeries.isEmpty()) {
            EmptyChartNote()
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(130.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                monthlySeries.forEach { point ->
                    val colFrac = (point.collected / maxVal).toFloat().coerceIn(0.04f, 1f)
                    val expFrac = (point.expenses / maxVal).toFloat().coerceIn(0.04f, 1f)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(10.dp)
                                    .height((95f * colFrac).dp)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(colors.primaryAccent)
                            )
                            Box(
                                modifier = Modifier
                                    .width(10.dp)
                                    .height((95f * expFrac).dp)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(colors.error.copy(alpha = 0.78f))
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = point.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 1
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LegendDot(colors.primaryAccent, tr("محصل", "Collected"))
                LegendDot(colors.error.copy(alpha = 0.78f), tr("مصاريف", "Expenses"))
            }
        }
    }
}

@Composable
fun RevenueVsExpensesDonutCard(
    snapshot: AnalyticsSnapshot,
    currencySymbol: String
) {
    val colors = AppColors.current
    val kpis = snapshot.kpis
    val total = (kpis.collectedTotal + kpis.expensesTotal).coerceAtLeast(1.0)
    val revSweep = ((kpis.collectedTotal / total) * 360.0).toFloat()
    val expSweep = (360f - revSweep).coerceAtLeast(0f)

    ChartCardContainer(
        title = tr("الإيرادات مقابل المصاريف", "Revenue vs Expenses"),
        subtitle = tr("نسبة التوزيع المالي للفترة", "Period Financial Distribution")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Canvas(modifier = Modifier.size(92.dp)) {
                val strokeW = 16.dp.toPx()
                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                drawArc(
                    color = colors.progressTrack,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArc(
                    color = colors.primaryAccent,
                    startAngle = -90f,
                    sweepAngle = revSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW)
                )
                drawArc(
                    color = colors.error.copy(alpha = 0.85f),
                    startAngle = -90f + revSweep,
                    sweepAngle = expSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricLegendRow(colors.primaryAccent, tr("الإيرادات", "Revenue"), Formatters.formatAmount(kpis.collectedTotal, currencySymbol))
                MetricLegendRow(colors.error, tr("المصاريف", "Expenses"), Formatters.formatAmount(kpis.expensesTotal, currencySymbol))
                MetricLegendRow(colors.tertiary, tr("الصافي", "Net"), Formatters.formatAmount(kpis.netProfit, currencySymbol))
            }
        }
    }
}

@Composable
fun OccupancyStatusDonutCard(snapshot: AnalyticsSnapshot) {
    val colors = AppColors.current
    val kpis = snapshot.kpis
    val total = kpis.totalUnitsCount.coerceAtLeast(1)
    val occFrac = kpis.occupiedUnitsCount.toFloat() / total.toFloat()

    ChartCardContainer(
        title = tr("حالة إشغال الوحدات", "Unit Occupancy Status"),
        subtitle = tr("توزيع الوحدات المؤجرة والشاغرة والصيانة", "Occupied, Vacant & Maintenance")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(
                progress = { occFrac.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp)),
                color = colors.primaryAccent,
                trackColor = colors.progressTrack,
                strokeCap = StrokeCap.Round
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LegendDot(colors.primaryAccent, "${tr("مؤجرة", "Occupied")}: ${Formatters.formatCount(kpis.occupiedUnitsCount)}")
                LegendDot(colors.amberText, "${tr("شاغرة", "Vacant")}: ${Formatters.formatCount(kpis.vacantUnitsCount)}")
                LegendDot(colors.error, "${tr("صيانة", "Maint")}: ${Formatters.formatCount(kpis.maintenanceUnitsCount)}")
            }
        }
    }
}

@Composable
fun CollectionGaugeCard(
    snapshot: AnalyticsSnapshot,
    currencySymbol: String
) {
    val colors = AppColors.current
    val rate = snapshot.kpis.collectionRate.toFloat().coerceIn(0f, 1f)

    ChartCardContainer(
        title = tr("مؤشر كفاءة التحصيل", "Collection Efficiency Gauge"),
        subtitle = tr("نسبة السندات المحصلة من إجمالي المستحق", "Collected ratio of total receivables")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(86.dp)) {
                Canvas(modifier = Modifier.size(86.dp)) {
                    val strokeW = 10.dp.toPx()
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                    drawArc(
                        color = colors.progressTrack,
                        startAngle = 140f,
                        sweepAngle = 260f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = colors.primaryAccent,
                        startAngle = 140f,
                        sweepAngle = 260f * rate,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "${(rate * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetricLegendRow(colors.successText, tr("المحصل", "Collected"), Formatters.formatAmount(snapshot.kpis.collectedTotal, currencySymbol))
                MetricLegendRow(colors.tertiary, tr("المستحق", "Receivable"), Formatters.formatAmount(snapshot.kpis.expectedTotal, currencySymbol))
            }
        }
    }
}

@Composable
fun PaymentMethodsChartCard(
    breakdown: List<BreakdownSlice>,
    currencySymbol: String
) {
    BreakdownBarsCard(
        title = tr("طرق التحصيل", "Payment Methods"),
        subtitle = tr("توزيع المقبوضات حسب وسيلة الدفع", "Collections by payment method"),
        slices = breakdown,
        currencySymbol = currencySymbol,
        barColor = AppColors.current.primaryAccent
    )
}

@Composable
fun ExpenseCategoriesChartCard(
    breakdown: List<BreakdownSlice>,
    currencySymbol: String
) {
    BreakdownBarsCard(
        title = tr("تصنيفات المصاريف", "Expense Categories"),
        subtitle = tr("توزيع المصاريف والصيانات", "Maintenance & operating expenses"),
        slices = breakdown,
        currencySymbol = currencySymbol,
        barColor = AppColors.current.error.copy(alpha = 0.85f)
    )
}

@Composable
fun PropertyLeaderboardChartCard(
    properties: List<PropertyPerformanceRow>,
    currencySymbol: String,
    onOpenPropertyDetail: (Long) -> Unit
) {
    val colors = AppColors.current
    val maxVal = (properties.maxOfOrNull { it.collectedAmount } ?: 1.0).coerceAtLeast(1.0)

    ChartCardContainer(
        title = tr("تصنيف العقارات الأعلى تحصيلاً", "Top Properties Leaderboard"),
        subtitle = tr("ترتيب العقارات حسب الإيراد المحصل", "Ranked by collected revenue")
    ) {
        if (properties.isEmpty()) {
            EmptyChartNote()
        } else {
            properties.take(5).forEach { row ->
                val frac = (row.collectedAmount / maxVal).toFloat().coerceIn(0.03f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenPropertyDetail(row.property.id) }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = row.property.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = Formatters.formatAmount(row.collectedAmount, currencySymbol),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryAccent
                        )
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                        color = colors.primaryAccent,
                        trackColor = colors.progressTrack,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
fun OverdueAgingChartCard(
    agingBuckets: List<OverdueAgingBucket>,
    currencySymbol: String
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val maxAmt = (agingBuckets.maxOfOrNull { it.amount } ?: 1.0).coerceAtLeast(1.0)

    ChartCardContainer(
        title = tr("أعمار المتأخرات", "Overdue Aging Analysis"),
        subtitle = tr("توزيع الدفعات المتأخرة حسب مدة التأخير", "Overdue dues grouped by days past due")
    ) {
        if (agingBuckets.all { it.amount <= 0.0 }) {
            EmptyChartNote(tr("لا توجد متأخرات مستحقة حالياً", "No overdue balances currently"))
        } else {
            agingBuckets.forEach { bucket ->
                val frac = (bucket.amount / maxAmt).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${if (lang == "en") bucket.labelEn else bucket.labelAr} (${Formatters.formatCount(bucket.count)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = Formatters.formatAmount(bucket.amount, currencySymbol),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (bucket.amount > 0) colors.error else colors.textMuted
                        )
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        color = colors.error,
                        trackColor = colors.progressTrack,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownBarsCard(
    title: String,
    subtitle: String,
    slices: List<BreakdownSlice>,
    currencySymbol: String,
    barColor: Color
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val maxAmt = (slices.maxOfOrNull { it.amount } ?: 1.0).coerceAtLeast(1.0)

    ChartCardContainer(title = title, subtitle = subtitle) {
        if (slices.isEmpty()) {
            EmptyChartNote()
        } else {
            slices.forEach { slice ->
                val frac = (slice.amount / maxAmt).toFloat().coerceIn(0.03f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${if (lang == "en") slice.labelEn else slice.labelAr} (${Formatters.formatCount(slice.count)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = Formatters.formatAmount(slice.amount, currencySymbol),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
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
private fun ChartCardContainer(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            }
            content()
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = AppColors.current.textMuted)
    }
}

@Composable
private fun MetricLegendRow(color: Color, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendDot(color, label)
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = AppColors.current.textPrimary)
    }
}

@Composable
private fun EmptyChartNote(
    text: String = tr("لا توجد بيانات كافية في هذه الفترة", "No sufficient data in this period")
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = AppColors.current.textMuted
    )
}
