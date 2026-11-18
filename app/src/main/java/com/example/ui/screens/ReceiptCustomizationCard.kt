package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CompanySettings
import com.example.ui.theme.AppColors

@Composable
fun ReceiptAndReportCustomizationCard(
    settings: CompanySettings,
    onSaveReceiptAndReportPrefs: (
        receiptTemplateStyle: String,
        receiptShowLogo: Boolean,
        receiptShowTaxInfo: Boolean,
        receiptShowTenantPhone: Boolean,
        receiptShowUnitDetails: Boolean,
        receiptShowNotes: Boolean,
        reportShowSummaryCards: Boolean,
        reportShowExpensesSection: Boolean,
        reportShowContractsSection: Boolean
    ) -> Unit
) {
    val colors = AppColors.current
    var templateStyle by remember(settings.receiptTemplateStyle) { mutableStateOf(settings.receiptTemplateStyle) }
    var showLogo by remember(settings.receiptShowLogo) { mutableStateOf(settings.receiptShowLogo) }
    var showTaxInfo by remember(settings.receiptShowTaxInfo) { mutableStateOf(settings.receiptShowTaxInfo) }
    var showTenantPhone by remember(settings.receiptShowTenantPhone) { mutableStateOf(settings.receiptShowTenantPhone) }
    var showUnitDetails by remember(settings.receiptShowUnitDetails) { mutableStateOf(settings.receiptShowUnitDetails) }
    var showNotes by remember(settings.receiptShowNotes) { mutableStateOf(settings.receiptShowNotes) }
    var showReportSummary by remember(settings.reportShowSummaryCards) { mutableStateOf(settings.reportShowSummaryCards) }
    var showReportExpenses by remember(settings.reportShowExpensesSection) { mutableStateOf(settings.reportShowExpensesSection) }
    var showReportContracts by remember(settings.reportShowContractsSection) { mutableStateOf(settings.reportShowContractsSection) }

    val styleOptions = listOf(
        "CLASSIC_EMERALD" to "كلاسيكي زمردي",
        "MODERN_MINIMAL" to "عصري بسيط",
        "EXECUTIVE_BORDERED" to "تنفيذي مؤطر"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = colors.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("تخصيص شكل الإيصال والتقارير", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Text("تحكم في التصميم والعناصر الظاهرة في سندات القبض والتقارير", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                }
            }

            Text("قالب تصميم الإيصال", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                styleOptions.forEach { (key, label) ->
                    FilterChip(
                        selected = templateStyle == key,
                        onClick = { templateStyle = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary,
                            labelColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f).testTag("receipt_style_$key")
                    )
                }
            }

            // Live Mini Receipt Preview
            val previewHeaderColor = when (templateStyle) {
                "EXECUTIVE_BORDERED" -> Color(0xFF1E293B)
                "MODERN_MINIMAL" -> colors.canvasBg
                else -> colors.primary
            }
            val previewHeaderText = if (templateStyle == "MODERN_MINIMAL") colors.textPrimary else Color.White
            val previewBorderColor = if (templateStyle == "EXECUTIVE_BORDERED") Color(0xFFB45309) else colors.border

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.canvasBg,
                border = BorderStroke(if (templateStyle == "EXECUTIVE_BORDERED") 2.dp else 1.dp, previewBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(previewHeaderColor)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = settings.officeName.ifBlank { "اسم المكتب العقاري" },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = previewHeaderText
                                )
                                Text(
                                    text = "سند #REC-1042  •  مدفوع",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (templateStyle == "EXECUTIVE_BORDERED") Color(0xFFFDE68A) else previewHeaderText.copy(alpha = 0.8f)
                                )
                                if (showTaxInfo) {
                                    Text(
                                        text = "س.ت / ضريبي يظهر هنا",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = previewHeaderText.copy(alpha = 0.75f)
                                    )
                                }
                            }
                            if (showLogo) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.primary.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("شعار", style = MaterialTheme.typography.labelSmall, color = previewHeaderText)
                                }
                            }
                        }
                    }

                    Text("• المستأجر: نموذج مستأجر", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                    if (showTenantPhone) {
                        Text("• جوال المستأجر: 05XXXXXXXX", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    }
                    if (showUnitDetails) {
                        Text("• العقار / الوحدة: برج النخيل - 101", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    }
                    if (showNotes) {
                        Text("• الملاحظات وتذييل الإيصال: ${settings.receiptFooterNote.take(28)}", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    }
                }
            }

            HorizontalDivider(color = colors.border)
            Text("محتويات سند القبض (الإيصال)", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)

            CustomizationSwitchRow("إظهار شعار الشركة في الإيصال والتقرير", showLogo) { showLogo = it }
            CustomizationSwitchRow("إظهار السجل التجاري والرقم الضريبي", showTaxInfo) { showTaxInfo = it }
            CustomizationSwitchRow("إظهار رقم جوال المستأجر في الإيصال", showTenantPhone) { showTenantPhone = it }
            CustomizationSwitchRow("إظهار تفاصيل العقار والوحدة في الإيصال", showUnitDetails) { showUnitDetails = it }
            CustomizationSwitchRow("إظهار الملاحظات وتذييل الإيصال", showNotes) { showNotes = it }

            HorizontalDivider(color = colors.border)
            Text("محتويات التقارير المالية PDF", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)

            CustomizationSwitchRow("إظهار بطاقة الملخص المالي في التقرير", showReportSummary) { showReportSummary = it }
            CustomizationSwitchRow("إظهار قسم الصيانات والمصاريف", showReportExpenses) { showReportExpenses = it }
            CustomizationSwitchRow("إظهار قسم ملخص عقود المستأجرين", showReportContracts) { showReportContracts = it }

            Button(
                onClick = {
                    onSaveReceiptAndReportPrefs(
                        templateStyle,
                        showLogo,
                        showTaxInfo,
                        showTenantPhone,
                        showUnitDetails,
                        showNotes,
                        showReportSummary,
                        showReportExpenses,
                        showReportContracts
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_receipt_customization_button")
            ) {
                Text("حفظ تخصيص الإيصال والتقارير", color = colors.onPrimary)
            }
        }
    }
}

@Composable
private fun CustomizationSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = AppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = colors.onPrimary, checkedTrackColor = colors.primary)
        )
    }
}
