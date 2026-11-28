package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CompanySettings
import com.example.data.local.DateFormatOption
import com.example.data.local.NumberFormatOption
import com.example.domain.receipts.ReceiptCurrencyDisplayMode
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptExportQuality
import com.example.domain.receipts.ReceiptNumberFormatter
import com.example.domain.receipts.ReceiptSectionBlock
import com.example.domain.receipts.ReceiptTemplateType
import com.example.localization.tr
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.emeraldSwitchColors
import com.example.ui.components.receipts.ReceiptTemplatePreviewCard
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage

@OptIn(ExperimentalLayoutApi::class)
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
    ) -> Unit,
    onSaveFullCustomization: ((CompanySettings) -> Unit)? = null,
    onRestoreDefaults: (() -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current

    var selectedTemplate by remember(settings.receiptTemplateStyle) {
        mutableStateOf(ReceiptTemplateType.resolve(settings.receiptTemplateStyle))
    }
    var docLanguage by remember(settings.receiptDocumentLanguage) {
        mutableStateOf(settings.receiptDocumentLanguage)
    }
    var reportDefaultLanguage by remember(settings.reportDefaultLanguage) {
        mutableStateOf(settings.reportDefaultLanguage)
    }
    var receiptDateFmt by remember(settings.receiptDateFormat) {
        mutableStateOf(settings.receiptDateFormat)
    }
    var receiptNumberFmt by remember(settings.receiptNumberFormat) {
        mutableStateOf(settings.receiptNumberFormat)
    }
    var currencyDisplayMode by remember(settings.receiptCurrencyFormat) {
        mutableStateOf(ReceiptCurrencyDisplayMode.resolve(settings.receiptCurrencyFormat))
    }
    var exportQuality by remember(settings.receiptExportQuality) {
        mutableStateOf(ReceiptExportQuality.resolve(settings.receiptExportQuality))
    }
    var defaultShareFormat by remember(settings.receiptDefaultShareFormat) {
        mutableStateOf(settings.receiptDefaultShareFormat)
    }
    var defaultShareTemplate by remember(settings.receiptDefaultShareTemplate) {
        mutableStateOf(settings.receiptDefaultShareTemplate)
    }

    var numberPrefix by remember(settings.receiptNumberPrefix) { mutableStateOf(settings.receiptNumberPrefix) }
    var numberPadding by remember(settings.receiptNumberPadding) { mutableIntStateOf(settings.receiptNumberPadding) }
    var numberIncludeYear by remember(settings.receiptNumberIncludeYear) { mutableStateOf(settings.receiptNumberIncludeYear) }
    var footerNote by remember(settings.receiptFooterNote) { mutableStateOf(settings.receiptFooterNote) }

    var showLogo by remember(settings.receiptShowLogo) { mutableStateOf(settings.receiptShowLogo) }
    var showTaxInfo by remember(settings.receiptShowTaxInfo) { mutableStateOf(settings.receiptShowTaxInfo) }
    var showQrCode by remember(settings.receiptShowQrCode) { mutableStateOf(settings.receiptShowQrCode) }
    var showAmountInWords by remember(settings.receiptShowAmountInWords) { mutableStateOf(settings.receiptShowAmountInWords) }
    var showInstallmentNumber by remember(settings.receiptShowInstallmentNumber) { mutableStateOf(settings.receiptShowInstallmentNumber) }
    var showSignature by remember(settings.receiptShowSignature) { mutableStateOf(settings.receiptShowSignature) }
    var showTenantPhone by remember(settings.receiptShowTenantPhone) { mutableStateOf(settings.receiptShowTenantPhone) }
    var showUnitDetails by remember(settings.receiptShowUnitDetails) { mutableStateOf(settings.receiptShowUnitDetails) }
    var showPaymentMethod by remember(settings.receiptShowPaymentMethod) { mutableStateOf(settings.receiptShowPaymentMethod) }
    var showIssuedBy by remember(settings.receiptShowIssuedBy) { mutableStateOf(settings.receiptShowIssuedBy) }
    var showRemainingBalance by remember(settings.receiptShowRemainingBalance) { mutableStateOf(settings.receiptShowRemainingBalance) }
    var showVatBreakdown by remember(settings.receiptShowVatBreakdown) { mutableStateOf(settings.receiptShowVatBreakdown) }
    var showNotes by remember(settings.receiptShowNotes) { mutableStateOf(settings.receiptShowNotes) }

    var sectionOrder by remember(settings.receiptElementOrderJoined) {
        mutableStateOf(ReceiptSectionBlock.parseOrder(settings.receiptElementOrderJoined))
    }

    var showReportSummary by remember(settings.reportShowSummaryCards) { mutableStateOf(settings.reportShowSummaryCards) }
    var showReportExpenses by remember(settings.reportShowExpensesSection) { mutableStateOf(settings.reportShowExpensesSection) }
    var showReportContracts by remember(settings.reportShowContractsSection) { mutableStateOf(settings.reportShowContractsSection) }

    var showAdvancedStudio by remember { mutableStateOf(false) }

    val draftSettings = remember(
        settings,
        selectedTemplate,
        docLanguage,
        reportDefaultLanguage,
        receiptDateFmt,
        receiptNumberFmt,
        currencyDisplayMode,
        exportQuality,
        defaultShareFormat,
        defaultShareTemplate,
        numberPrefix,
        numberPadding,
        numberIncludeYear,
        footerNote,
        showLogo,
        showTaxInfo,
        showQrCode,
        showAmountInWords,
        showInstallmentNumber,
        showSignature,
        showTenantPhone,
        showUnitDetails,
        showPaymentMethod,
        showIssuedBy,
        showRemainingBalance,
        showVatBreakdown,
        showNotes,
        sectionOrder
    ) {
        settings.copy(
            receiptTemplateStyle = selectedTemplate.key,
            receiptDocumentLanguage = docLanguage,
            reportDefaultLanguage = reportDefaultLanguage,
            receiptDateFormat = receiptDateFmt,
            receiptNumberFormat = receiptNumberFmt,
            receiptCurrencyFormat = currencyDisplayMode.key,
            receiptExportQuality = exportQuality.key,
            receiptDefaultShareFormat = defaultShareFormat,
            receiptDefaultShareTemplate = defaultShareTemplate,
            receiptNumberPrefix = numberPrefix.trim().ifBlank { "REC" },
            receiptNumberPadding = numberPadding.coerceIn(2, 8),
            receiptNumberIncludeYear = numberIncludeYear,
            receiptFooterNote = footerNote,
            receiptShowLogo = showLogo,
            receiptShowTaxInfo = showTaxInfo,
            receiptShowQrCode = showQrCode,
            receiptShowAmountInWords = showAmountInWords,
            receiptShowInstallmentNumber = showInstallmentNumber,
            receiptShowSignature = showSignature,
            receiptShowTenantPhone = showTenantPhone,
            receiptShowUnitDetails = showUnitDetails,
            receiptShowPaymentMethod = showPaymentMethod,
            receiptShowIssuedBy = showIssuedBy,
            receiptShowRemainingBalance = showRemainingBalance,
            receiptShowVatBreakdown = showVatBreakdown,
            receiptShowNotes = showNotes,
            receiptElementOrderJoined = sectionOrder.joinToString(",") { it.key },
            reportShowSummaryCards = showReportSummary,
            reportShowExpensesSection = showReportExpenses,
            reportShowContractsSection = showReportContracts
        )
    }

    val livePreviewData = remember(draftSettings) {
        ReceiptDocumentBuilder.buildSamplePreview(draftSettings)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("receipt_customization_studio_card")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primaryAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = colors.primaryAccent)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            tr("استوديو تخصيص الإيصال والتقارير", "Receipt & Report Studio"),
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            tr("3 قوالب احترافية، لغة مستقلة، QR تحقق، وترتيب العناصر", "3 distinct templates, independent language, QR verify & layout order"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            // 1. Three Distinct Receipt Templates Selector
            Text(
                tr("اختر قالب تصميم سند القبض", "Choose Receipt Template"),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReceiptTemplateType.entries.forEach { template ->
                    val isSelected = selectedTemplate == template
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) colors.primaryAccent.copy(alpha = 0.1f) else colors.canvasBg,
                        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.primaryAccent else colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedTemplate = template }
                            .testTag("receipt_style_${template.key}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = template.title(lang),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) colors.primaryAccent else colors.textPrimary
                                )
                                Text(
                                    text = template.subtitle(lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = tr("محدد", "Selected"),
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Live Interactive Preview using actual ReceiptTemplatePreviewCard
            Text(
                tr("معاينة فورية مطابقة للتصدير", "Live Export-Accurate Preview"),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            ReceiptTemplatePreviewCard(
                data = livePreviewData,
                modifier = Modifier.fillMaxWidth()
            )

            // 3. Independent Document & Report Languages
            HorizontalDivider(color = colors.border)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("لغة الإيصالات والتقارير (مستقلة عن الواجهة)", "Document & Report Language (Independent)"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            }
            Text(tr("لغة سندات القبض الافتراضية", "Default Receipt Document Language"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "FOLLOW_APP" to tr("تلقائي (الواجهة)", "Follow App"),
                    "AR" to tr("عربي", "Arabic"),
                    "EN" to tr("إنجليزي", "English"),
                    "BILINGUAL" to tr("ثنائي اللغة", "Bilingual AR+EN")
                ).forEach { (key, label) ->
                    val active = docLanguage == key
                    FilterChip(
                        selected = active,
                        onClick = { docLanguage = key },
                        label = { Text(label, maxLines = 1) },
                        colors = emeraldFilterChipColors(),
                        border = emeraldFilterChipBorder(active),
                        modifier = Modifier.testTag("receipt_doc_lang_$key")
                    )
                }
            }

            Text(tr("لغة التقارير المالية الافتراضية", "Default Comprehensive Report Language"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "FOLLOW_APP" to tr("تلقائي (الواجهة)", "Follow App"),
                    "AR" to tr("عربي", "Arabic"),
                    "EN" to tr("إنجليزي", "English"),
                    "BILINGUAL" to tr("ثنائي اللغة", "Bilingual AR+EN")
                ).forEach { (key, label) ->
                    val active = reportDefaultLanguage == key
                    FilterChip(
                        selected = active,
                        onClick = { reportDefaultLanguage = key },
                        label = { Text(label, maxLines = 1) },
                        colors = emeraldFilterChipColors(),
                        border = emeraldFilterChipBorder(active),
                        modifier = Modifier.testTag("report_doc_lang_$key")
                    )
                }
            }

            // 4. Core Receipt Elements Visibility
            HorizontalDivider(color = colors.border)
            Text(tr("العناصر الظاهرة في سند القبض", "Visible Receipt Elements"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)

            CustomizationSwitchRow(tr("إظهار شعار الشركة", "Show Company Logo"), showLogo) { showLogo = it }
            CustomizationSwitchRow(tr("إظهار السجل التجاري والرقم الضريبي", "Show CR & VAT Numbers"), showTaxInfo) { showTaxInfo = it }
            val vatToggleLabel = if (settings.taxRatePercent > 0.0) {
                val rateStr = if (settings.taxRatePercent % 1.0 == 0.0) settings.taxRatePercent.toInt().toString() else settings.taxRatePercent.toString()
                tr("إظهار تفصيل الضريبة ($rateStr%)", "Show VAT Breakdown ($rateStr%)")
            } else {
                tr("إظهار تفصيل الضريبة (الافتراضي 0% - غير مفعلة)", "Show VAT Breakdown (Default 0% - Off)")
            }
            CustomizationSwitchRow(vatToggleLabel, showVatBreakdown) { showVatBreakdown = it }
            CustomizationSwitchRow(tr("إظهار رمز التحقق QR بالايصال", "Show Offline Verification QR"), showQrCode) { showQrCode = it }
            CustomizationSwitchRow(tr("إظهار المبلغ مكتوباً بالحروف (التفقيط)", "Show Amount in Words"), showAmountInWords) { showAmountInWords = it }
            CustomizationSwitchRow(tr("إظهار رقم الدفعة المرتبطة (مثال 2 من 4)", "Show Linked Payment # (e.g. 2 of 4)"), showInstallmentNumber) { showInstallmentNumber = it }
            CustomizationSwitchRow(tr("إظهار الرصيد المتبقي بعد الدفع", "Show Remaining Balance"), showRemainingBalance) { showRemainingBalance = it }
            CustomizationSwitchRow(tr("إظهار جوال المستأجر", "Show Tenant Phone"), showTenantPhone) { showTenantPhone = it }
            CustomizationSwitchRow(tr("إظهار بيانات العقار والوحدة", "Show Property & Unit"), showUnitDetails) { showUnitDetails = it }
            CustomizationSwitchRow(tr("إظهار طريقة الدفع", "Show Payment Method"), showPaymentMethod) { showPaymentMethod = it }
            CustomizationSwitchRow(tr("إظهار اسم محرر السند / الموظف", "Show Issued-By Name"), showIssuedBy) { showIssuedBy = it }
            CustomizationSwitchRow(tr("إظهار التوقيع وختم التحصيل", "Show Collector Signature Block"), showSignature) { showSignature = it }
            CustomizationSwitchRow(tr("إظهار الملاحظات وتذييل الإيصال", "Show Notes & Footer"), showNotes) { showNotes = it }

            // 5. Expandable Advanced Studio (Numbering, Export Quality, Share Defaults, Section Order, Format Overrides)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.canvasBg,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAdvancedStudio = !showAdvancedStudio }
                            .padding(vertical = 4.dp)
                            .testTag("receipt_advanced_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                tr("خيارات متقدمة (الترقيم، الجودة، الترتيب، التنسيق)", "Advanced (Numbering, Quality, Order, Formats)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        Icon(
                            if (showAdvancedStudio) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = colors.textMuted
                        )
                    }

                    AnimatedVisibility(visible = showAdvancedStudio) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Receipt Numbering Rules
                            HorizontalDivider(color = colors.border)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Numbers, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr("ترقيم السندات", "Receipt Numbering"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                                }
                                StatusPill(
                                    text = ReceiptNumberFormatter.formatPreview(numberPrefix, numberPadding, numberIncludeYear),
                                    containerColor = colors.primaryAccent.copy(alpha = 0.14f),
                                    contentColor = colors.primaryAccent
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                EmeraldTextField(
                                    value = numberPrefix,
                                    onValueChange = { if (it.length <= 8) numberPrefix = it.uppercase() },
                                    label = tr("البادئة (Prefix)", "Prefix"),
                                    placeholder = "REC",
                                    imeAction = ImeAction.Done,
                                    modifier = Modifier.weight(1f),
                                    testTag = "receipt_prefix_input"
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr("عدد الخانات", "Digits"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf(3, 4, 5, 6).forEach { pad ->
                                            val active = numberPadding == pad
                                            FilterChip(
                                                selected = active,
                                                onClick = { numberPadding = pad },
                                                label = { Text("$pad") },
                                                colors = emeraldFilterChipColors(),
                                                border = emeraldFilterChipBorder(active)
                                            )
                                        }
                                    }
                                }
                            }
                            CustomizationSwitchRow(tr("تضمين السنة في رقم السند", "Include Year in Receipt Number"), numberIncludeYear) {
                                numberIncludeYear = it
                            }

                            EmeraldTextField(
                                value = footerNote,
                                onValueChange = { footerNote = it },
                                label = tr("نص تذييل الإيصال", "Receipt Footer Note"),
                                placeholder = tr("شكراً لتعاملكم معنا...", "Thank you for your business..."),
                                imeAction = ImeAction.Done,
                                testTag = "receipt_footer_note_input"
                            )

                            // Export Quality & Share Defaults
                            HorizontalDivider(color = colors.border)
                            Text(tr("جودة التصدير (PDF وصورة)", "Export Quality (PDF & Image)"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ReceiptExportQuality.entries.forEach { q ->
                                    val active = exportQuality == q
                                    FilterChip(
                                        selected = active,
                                        onClick = { exportQuality = q },
                                        label = { Text(q.label(lang)) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(active),
                                        modifier = Modifier.testTag("receipt_quality_${q.key}")
                                    )
                                }
                            }

                            Text(tr("صيغة المشاركة الافتراضية", "Default Share Format"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("PDF" to tr("ملف PDF", "PDF Document"), "IMAGE" to tr("صورة PNG", "Image (PNG)")).forEach { (fmt, lbl) ->
                                    val active = defaultShareFormat == fmt
                                    FilterChip(
                                        selected = active,
                                        onClick = { defaultShareFormat = fmt },
                                        label = { Text(lbl) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(active),
                                        modifier = Modifier.weight(1f).testTag("receipt_share_format_$fmt")
                                    )
                                }
                            }

                            Text(tr("قالب المشاركة السريعة الافتراضي", "Default Quick Share Template"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = defaultShareTemplate == "FOLLOW_DEFAULT",
                                    onClick = { defaultShareTemplate = "FOLLOW_DEFAULT" },
                                    label = { Text(tr("نفس القالب النشط", "Same as Selected")) },
                                    colors = emeraldFilterChipColors(),
                                    border = emeraldFilterChipBorder(defaultShareTemplate == "FOLLOW_DEFAULT")
                                )
                                ReceiptTemplateType.entries.forEach { tpl ->
                                    val active = defaultShareTemplate == tpl.key
                                    FilterChip(
                                        selected = active,
                                        onClick = { defaultShareTemplate = tpl.key },
                                        label = { Text(tpl.title(lang)) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(active)
                                    )
                                }
                            }

                            // Date / Number / Currency Overrides for Receipts
                            HorizontalDivider(color = colors.border)
                            Text(tr("تنسيق التاريخ والأرقام والعملة داخل السند", "Receipt Date, Digit & Currency Format"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    "FOLLOW_APP" to tr("تاريخ تلقائي", "App Date"),
                                    DateFormatOption.YYYY_MM_DD.key to "YYYY/MM/DD",
                                    DateFormatOption.DD_MM_YYYY.key to "DD/MM/YYYY",
                                    DateFormatOption.DD_MMM_YYYY.key to "18 Nov 2026"
                                ).forEach { (key, lbl) ->
                                    val active = receiptDateFmt == key
                                    FilterChip(
                                        selected = active,
                                        onClick = { receiptDateFmt = key },
                                        label = { Text(lbl) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(active)
                                    )
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    "FOLLOW_APP" to tr("أرقام تلقائية", "App Digits"),
                                    NumberFormatOption.LATIN.name to "1234",
                                    NumberFormatOption.ARABIC_EASTERN.name to "١٢٣٤"
                                ).forEach { (key, lbl) ->
                                    val active = receiptNumberFmt == key
                                    FilterChip(
                                        selected = active,
                                        onClick = { receiptNumberFmt = key },
                                        label = { Text(lbl) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(active)
                                    )
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ReceiptCurrencyDisplayMode.entries.forEach { mode ->
                                    val active = currencyDisplayMode == mode
                                    FilterChip(
                                        selected = active,
                                        onClick = { currencyDisplayMode = mode },
                                        label = { Text(mode.label(lang)) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(active)
                                    )
                                }
                            }

                            // Section Order Reordering
                            HorizontalDivider(color = colors.border)
                            Text(tr("ترتيب أقسام سند القبض", "Receipt Section Order"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                sectionOrder.forEachIndexed { idx, block ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.surface,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${idx + 1}. ${block.label(lang)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        if (idx > 0) {
                                                            val mutable = sectionOrder.toMutableList()
                                                            val item = mutable.removeAt(idx)
                                                            mutable.add(idx - 1, item)
                                                            sectionOrder = mutable
                                                        }
                                                    },
                                                    enabled = idx > 0,
                                                    modifier = Modifier.size(34.dp).testTag("section_up_${block.key}")
                                                ) {
                                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = tr("أعلى", "Move up"), modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (idx < sectionOrder.lastIndex) {
                                                            val mutable = sectionOrder.toMutableList()
                                                            val item = mutable.removeAt(idx)
                                                            mutable.add(idx + 1, item)
                                                            sectionOrder = mutable
                                                        }
                                                    },
                                                    enabled = idx < sectionOrder.lastIndex,
                                                    modifier = Modifier.size(34.dp).testTag("section_down_${block.key}")
                                                ) {
                                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = tr("أسفل", "Move down"), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. PDF Report Contents Toggles
            HorizontalDivider(color = colors.border)
            Text(tr("محتويات التقارير المالية", "Financial Report Sections"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            CustomizationSwitchRow(tr("إظهار بطاقات الملخص المالي في التقرير", "Show financial summary cards in report"), showReportSummary) { showReportSummary = it }
            CustomizationSwitchRow(tr("إظهار قسم الصيانات والمصاريف", "Show maintenance & expenses section"), showReportExpenses) { showReportExpenses = it }
            CustomizationSwitchRow(tr("إظهار قسم ملخص عقود المستأجرين", "Show tenant contracts summary section"), showReportContracts) { showReportContracts = it }

            // 7. Save & Restore Defaults Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (onRestoreDefaults != null) {
                    OutlinedButton(
                        onClick = onRestoreDefaults,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(0.42f)
                            .heightIn(min = 48.dp)
                            .testTag("restore_receipt_defaults_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("افتراضي", "Reset"), color = colors.textPrimary, maxLines = 1)
                    }
                }
                Button(
                    onClick = {
                        if (onSaveFullCustomization != null) {
                            onSaveFullCustomization(draftSettings)
                        } else {
                            onSaveReceiptAndReportPrefs(
                                selectedTemplate.key,
                                showLogo,
                                showTaxInfo,
                                showTenantPhone,
                                showUnitDetails,
                                showNotes,
                                showReportSummary,
                                showReportExpenses,
                                showReportContracts
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .weight(if (onRestoreDefaults != null) 0.58f else 1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_receipt_customization_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        tr("حفظ التخصيص", "Save Customization"),
                        color = colors.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = emeraldSwitchColors()
        )
    }
}
