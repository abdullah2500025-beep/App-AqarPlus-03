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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.localization.localizeDefaultSystemText
import com.example.localization.localizeReceiptCategoryStyleLabel
import com.example.localization.tr
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.emeraldSwitchColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage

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
    val lang = LocalAppLanguage.current
    var templateStyle by remember(settings.receiptTemplateStyle) { mutableStateOf(settings.receiptTemplateStyle) }
    var showLogo by remember(settings.receiptShowLogo) { mutableStateOf(settings.receiptShowLogo) }
    var showTaxInfo by remember(settings.receiptShowTaxInfo) { mutableStateOf(settings.receiptShowTaxInfo) }
    var showTenantPhone by remember(settings.receiptShowTenantPhone) { mutableStateOf(settings.receiptShowTenantPhone) }
    var showUnitDetails by remember(settings.receiptShowUnitDetails) { mutableStateOf(settings.receiptShowUnitDetails) }
    var showNotes by remember(settings.receiptShowNotes) { mutableStateOf(settings.receiptShowNotes) }
    var showReportSummary by remember(settings.reportShowSummaryCards) { mutableStateOf(settings.reportShowSummaryCards) }
    var showReportExpenses by remember(settings.reportShowExpensesSection) { mutableStateOf(settings.reportShowExpensesSection) }
    var showReportContracts by remember(settings.reportShowContractsSection) { mutableStateOf(settings.reportShowContractsSection) }

    ResetOnRouteLeaveEffect(isRouteActive = LocalRouteActive.current) {
        templateStyle = settings.receiptTemplateStyle
        showLogo = settings.receiptShowLogo
        showTaxInfo = settings.receiptShowTaxInfo
        showTenantPhone = settings.receiptShowTenantPhone
        showUnitDetails = settings.receiptShowUnitDetails
        showNotes = settings.receiptShowNotes
        showReportSummary = settings.reportShowSummaryCards
        showReportExpenses = settings.reportShowExpensesSection
        showReportContracts = settings.reportShowContractsSection
    }

    val styleOptions = listOf(
        "CLASSIC_EMERALD" to localizeReceiptCategoryStyleLabel("CLASSIC_EMERALD", lang),
        "MODERN_MINIMAL" to localizeReceiptCategoryStyleLabel("MODERN_MINIMAL", lang),
        "EXECUTIVE_BORDERED" to localizeReceiptCategoryStyleLabel("EXECUTIVE_BORDERED", lang)
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = colors.primaryAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(tr("تخصيص شكل الإيصال والتقارير", "Receipt & Report Customization"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Text(tr("تحكم في التصميم والعناصر الظاهرة في سندات القبض والتقارير", "Control design and visible fields on receipts and reports"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                }
            }

            Text(tr("قالب تصميم الإيصال", "Receipt Template Style"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                styleOptions.forEach { (key, label) ->
                    FilterChip(
                        selected = templateStyle == key,
                        onClick = { templateStyle = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        colors = emeraldFilterChipColors(),
                        border = emeraldFilterChipBorder(templateStyle == key),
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
            val previewHeaderText = when (templateStyle) {
                "MODERN_MINIMAL" -> colors.textPrimary
                "EXECUTIVE_BORDERED" -> Color.White
                else -> colors.onPrimary
            }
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
                                    text = settings.officeName.ifBlank { tr("اسم المكتب العقاري", "Real Estate Office") },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = previewHeaderText
                                )
                                Text(
                                    text = tr("سند #REC-1042  •  مدفوع", "Receipt #REC-1042  •  Paid"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (templateStyle == "EXECUTIVE_BORDERED") Color(0xFFFDE68A) else previewHeaderText.copy(alpha = 0.8f)
                                )
                                if (showTaxInfo) {
                                    Text(
                                        text = tr("س.ت / ضريبي يظهر هنا", "CR / VAT info shown here"),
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
                                        .background(
                                            if (templateStyle == "MODERN_MINIMAL") {
                                                colors.primaryAccent.copy(alpha = 0.18f)
                                            } else {
                                                previewHeaderText.copy(alpha = 0.2f)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(tr("شعار", "Logo"), style = MaterialTheme.typography.labelSmall, color = previewHeaderText)
                                }
                            }
                        }
                    }

                    Text(tr("• المستأجر: نموذج مستأجر", "• Tenant: Sample Tenant"), style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                    if (showTenantPhone) {
                        Text(tr("• جوال المستأجر: 05XXXXXXXX", "• Tenant Phone: 05XXXXXXXX"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    }
                    if (showUnitDetails) {
                        Text(tr("• العقار / الوحدة: برج النخيل - 101", "• Property / Unit: Palm Tower - 101"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    }
                    if (showNotes) {
                        val localizedFooter = localizeDefaultSystemText(settings.receiptFooterNote, lang).take(28)
                        Text(
                            if (lang == "en") "• Notes & footer: $localizedFooter" else "• الملاحظات وتذييل الإيصال: $localizedFooter",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.border)
            Text(tr("محتويات سند القبض (الإيصال)", "Receipt Contents"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)

            CustomizationSwitchRow(tr("إظهار شعار الشركة في الإيصال والتقرير", "Show company logo on receipt & report"), showLogo) { showLogo = it }
            CustomizationSwitchRow(tr("إظهار السجل التجاري والرقم الضريبي", "Show CR & VAT registration numbers"), showTaxInfo) { showTaxInfo = it }
            CustomizationSwitchRow(tr("إظهار رقم جوال المستأجر في الإيصال", "Show tenant phone on receipt"), showTenantPhone) { showTenantPhone = it }
            CustomizationSwitchRow(tr("إظهار تفاصيل العقار والوحدة في الإيصال", "Show property & unit details on receipt"), showUnitDetails) { showUnitDetails = it }
            CustomizationSwitchRow(tr("إظهار الملاحظات وتذييل الإيصال", "Show notes and receipt footer"), showNotes) { showNotes = it }

            HorizontalDivider(color = colors.border)
            Text(tr("محتويات التقارير المالية PDF", "PDF Financial Report Contents"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)

            CustomizationSwitchRow(tr("إظهار بطاقة الملخص المالي في التقرير", "Show financial summary card in report"), showReportSummary) { showReportSummary = it }
            CustomizationSwitchRow(tr("إظهار قسم الصيانات والمصاريف", "Show maintenance & expenses section"), showReportExpenses) { showReportExpenses = it }
            CustomizationSwitchRow(tr("إظهار قسم ملخص عقود المستأجرين", "Show tenant contracts summary section"), showReportContracts) { showReportContracts = it }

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
                Text(tr("حفظ تخصيص الإيصال والتقارير", "Save Receipt & Report Customization"), color = colors.onPrimary)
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
            colors = emeraldSwitchColors()
        )
    }
}
