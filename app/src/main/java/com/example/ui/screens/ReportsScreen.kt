package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpenseCategory
import com.example.data.local.PaymentStatus
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.components.WhatsAppIcon
import com.example.ui.theme.AppColors
import com.example.utils.Formatters

@Composable
fun ReportsScreen(
    uiState: MainUiState,
    onExportPdf: (viaWhatsApp: Boolean, viaEmail: Boolean) -> Unit,
    onExportContractsPdf: (viaWhatsApp: Boolean, viaEmail: Boolean) -> Unit,
    onExportExcel: (viaWhatsApp: Boolean) -> Unit
) {
    val colors = AppColors.current
    val metrics = uiState.metrics
    val currency = uiState.settings.currencySymbol

    val totalBilled = metrics.totalCollected + metrics.totalPending + metrics.totalOverdue
    val collectionRatio = if (totalBilled > 0) (metrics.totalCollected / totalBilled).toFloat().coerceIn(0f, 1f) else 0f
    val netMarginRatio = if (metrics.totalCollected > 0) ((metrics.netProfit / metrics.totalCollected).toFloat()).coerceIn(0f, 1f) else 0f
    val averageRent = if (uiState.units.isNotEmpty()) uiState.units.sumOf { it.rentAmount } / uiState.units.size else 0.0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Visual KPI Infographic Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InfographicKpiTile(
                    title = "نسبة التحصيل",
                    value = "${(collectionRatio * 100).toInt()}%",
                    subtitle = "من إجمالي المطالبات",
                    accentColor = colors.primary,
                    modifier = Modifier.weight(1f)
                )
                InfographicKpiTile(
                    title = "صافي الهامش",
                    value = "${(netMarginRatio * 100).toInt()}%",
                    subtitle = "بعد خصم المصاريف",
                    accentColor = colors.successText,
                    modifier = Modifier.weight(1f)
                )
                InfographicKpiTile(
                    title = "متوسط الإيجار",
                    value = Formatters.formatNumber(averageRent),
                    subtitle = currency,
                    accentColor = colors.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 2. Occupancy Donut Infographic Chart
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PieChart, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("انفوجرافيك الإشغال والشواغر", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(124.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val occupiedSweep = metrics.occupancyRate * 360f
                            val vacantSweep = 360f - occupiedSweep
                            val occupiedColor = colors.primary
                            val vacantColor = colors.tertiary.copy(alpha = 0.7f)
                            val trackColor = colors.progressTrack

                            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                val strokeWidth = 18.dp.toPx()
                                if (metrics.leasableUnits == 0) {
                                    drawArc(
                                        color = trackColor,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                    )
                                } else {
                                    if (occupiedSweep > 0f) {
                                        drawArc(
                                            color = occupiedColor,
                                            startAngle = -90f,
                                            sweepAngle = occupiedSweep,
                                            useCenter = false,
                                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                        )
                                    }
                                    if (vacantSweep > 0f) {
                                        drawArc(
                                            color = vacantColor,
                                            startAngle = -90f + occupiedSweep,
                                            sweepAngle = vacantSweep,
                                            useCenter = false,
                                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                        )
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${(metrics.occupancyRate * 100).toInt()}%",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text("إشغال", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LegendMetricRow(
                                dotColor = colors.primary,
                                label = "وحدات مؤجرة",
                                value = "${metrics.occupiedUnits} من ${metrics.leasableUnits}"
                            )
                            LegendMetricRow(
                                dotColor = colors.tertiary,
                                label = "شاغرة متاحة",
                                value = "${metrics.vacantUnits} وحدة"
                            )
                            if (metrics.maintenanceUnits > 0) {
                                LegendMetricRow(
                                    dotColor = colors.error,
                                    label = "قيد الصيانة",
                                    value = "${metrics.maintenanceUnits} وحدة"
                                )
                            }
                            if (metrics.notEligibleUnits > 0) {
                                LegendMetricRow(
                                    dotColor = colors.textMuted,
                                    label = "غير مؤهلة للتأجير",
                                    value = "${metrics.notEligibleUnits} وحدة"
                                )
                            }
                            LegendMetricRow(
                                dotColor = colors.successText,
                                label = "عقود نشطة",
                                value = "${metrics.activeTenantsCount} عقد"
                            )
                            LegendMetricRow(
                                dotColor = colors.error,
                                label = "قريبة الانتهاء",
                                value = "${metrics.expiringSoonContractsCount} عقد"
                            )
                        }
                    }
                }
            }
        }

        // 3. Financial Bars Comparison Chart (Canvas)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("الرسم البياني للأداء المالي", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    }

                    val bars = listOf(
                        BarEntry("المحصل", metrics.totalCollected, colors.successText),
                        BarEntry("المعلق", metrics.totalPending, colors.tertiary),
                        BarEntry("المتأخر", metrics.totalOverdue, colors.error),
                        BarEntry("المصاريف", metrics.totalExpenses, Color(0xFF7C3AED)),
                        BarEntry("الصافي", metrics.netProfit.coerceAtLeast(0.0), colors.primary)
                    )
                    val maxVal = bars.maxOfOrNull { it.value }?.coerceAtLeast(1.0) ?: 1.0

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        val barCount = bars.size
                        val slotWidth = size.width / barCount
                        val barWidth = (slotWidth * 0.48f).coerceAtMost(42.dp.toPx())
                        val maxBarHeight = size.height - 14.dp.toPx()

                        bars.forEachIndexed { idx, entry ->
                            val ratio = (entry.value / maxVal).toFloat().coerceIn(0f, 1f)
                            val barH = (maxBarHeight * ratio).coerceAtLeast(6.dp.toPx())
                            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                            val top = size.height - barH

                            drawRoundRect(
                                color = entry.color.copy(alpha = 0.14f),
                                topLeft = Offset(left, 6.dp.toPx()),
                                size = Size(barWidth, size.height - 6.dp.toPx()),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                            drawRoundRect(
                                color = entry.color,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barH),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        bars.forEach { entry ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(entry.label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1)
                                Text(
                                    Formatters.formatNumber(entry.value),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = entry.color,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Expense Categories Breakdown Infographic
        if (uiState.expenses.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("توزيع الصيانات والمصاريف حسب الفئة", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        val totalExp = uiState.expenses.sumOf { it.amount }.coerceAtLeast(1.0)
                        ExpenseCategory.entries.forEach { cat ->
                            val catSum = uiState.expenses.filter { it.categoryEnum == cat }.sumOf { it.amount }
                            if (catSum > 0.0) {
                                val pct = (catSum / totalExp).toFloat().coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(cat.arabicLabel, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                        Text(
                                            "${Formatters.formatAmount(catSum, currency)} (${(pct * 100).toInt()}%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.tertiary
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { pct },
                                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                                        color = colors.tertiary,
                                        trackColor = colors.progressTrack,
                                        strokeCap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Summary Financial Performance Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("الملخص المالي العام", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

                    ReportRow("إجمالي الإيرادات المحصلة", Formatters.formatAmount(metrics.totalCollected, currency), colors.successText)
                    ReportRow("إجمالي الصيانات والمصاريف", Formatters.formatAmount(metrics.totalExpenses, currency), colors.error)
                    HorizontalDivider(color = colors.border)
                    ReportRow("صافي الدخل الفعلي", Formatters.formatAmount(metrics.netProfit, currency), colors.primary, bold = true)
                    ReportRow("المتوقع تحصيله (معلق + متأخر)", Formatters.formatAmount(metrics.expectedTotalCollections, currency), colors.tertiary)
                    ReportRow("عمولات السعي المسجلة", Formatters.formatAmount(metrics.totalBrokerageFees, currency), colors.textPrimary)
                    ReportRow("رسوم الإلغاء المبكر", Formatters.formatAmount(metrics.totalCancellationFees, currency), colors.textPrimary)
                }
            }
        }

        // 6. Export Actions (Financial PDF, Contracts Summary PDF, Excel, WhatsApp, Email)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تصدير ومشاركة التقارير الرسمية", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        if (uiState.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.primary, strokeWidth = 2.dp)
                        }
                    }

                    // Financial Statement PDF
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onExportPdf(false, false) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.weight(1f).testTag("reports_export_pdf")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تقرير مالي PDF", color = colors.onPrimary, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onExportContractsPdf(false, false) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier.weight(1f).testTag("reports_export_contracts_pdf")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ملخص العقود PDF", color = colors.primary, maxLines = 1)
                        }
                    }

                    // Share via WhatsApp & Email
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExportPdf(true, false) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("واتساب المالي", color = colors.textPrimary, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onExportPdf(false, true) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).testTag("reports_email_pdf")
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إيميل المالي", color = colors.textPrimary, maxLines = 1)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExportContractsPdf(true, false) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("واتساب العقود", color = colors.textPrimary, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onExportContractsPdf(false, true) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).testTag("reports_email_contracts_pdf")
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إيميل العقود", color = colors.textPrimary, maxLines = 1)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExportExcel(false) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).testTag("reports_export_excel")
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ملف Excel", color = colors.textPrimary)
                        }
                        OutlinedButton(
                            onClick = { onExportExcel(true) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("واتساب Excel", color = colors.textPrimary)
                        }
                    }
                }
            }
        }

        // 7. Property-by-Property Breakdown
        if (uiState.properties.isNotEmpty()) {
            item {
                Text("أداء العقارات (${uiState.properties.size})", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            }
            items(uiState.properties, key = { it.id }) { prop ->
                val propUnits = uiState.units.filter { it.propertyId == prop.id }
                val occupied = propUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
                val leasable = propUnits.count { it.statusEnum.isLeasable }
                val occupancy = if (leasable > 0) (occupied.toFloat() / leasable).coerceIn(0f, 1f) else 0f
                val propCollected = uiState.payments.filter { it.propertyId == prop.id && !it.isCancelled }.sumOf { it.effectivePaidAmount }
                val propExpenses = uiState.expenses.filter { it.propertyId == prop.id }.sumOf { it.amount }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Apartment, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prop.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(prop.location, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            }
                            Text("${(occupancy * 100).toInt()}% إشغال", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        }
                        LinearProgressIndicator(
                            progress = { occupancy },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                            color = colors.primary,
                            trackColor = colors.progressTrack,
                            strokeCap = StrokeCap.Round
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("محصل: ${Formatters.formatAmount(propCollected, currency)}", style = MaterialTheme.typography.labelMedium, color = colors.successText)
                            Text("مصاريف: ${Formatters.formatAmount(propExpenses, currency)}", style = MaterialTheme.typography.labelMedium, color = colors.error)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

private data class BarEntry(val label: String, val value: Double, val color: Color)

@Composable
private fun InfographicKpiTile(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LegendMetricRow(
    dotColor: Color,
    label: String,
    value: String
) {
    val colors = AppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        }
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.textPrimary)
    }
}

@Composable
private fun ReportRow(
    label: String,
    value: String,
    valueColor: Color,
    bold: Boolean = false
) {
    val colors = AppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (bold) colors.textPrimary else colors.textMuted
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}
