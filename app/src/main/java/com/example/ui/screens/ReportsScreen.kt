package com.example.ui.screens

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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportPeriodPreset
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.localization.tr
import com.example.ui.MainUiState
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.charts.CollectionGaugeCard
import com.example.ui.components.charts.ExpenseCategoriesChartCard
import com.example.ui.components.charts.MonthlyCashflowChartCard
import com.example.ui.components.charts.OccupancyStatusDonutCard
import com.example.ui.components.charts.OverdueAgingChartCard
import com.example.ui.components.charts.PaymentMethodsChartCard
import com.example.ui.components.charts.PropertyLeaderboardChartCard
import com.example.ui.components.charts.RevenueVsExpensesDonutCard
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    uiState: MainUiState,
    onExportPdf: (viaWhatsApp: Boolean, viaEmail: Boolean) -> Unit,
    onExportContractsPdf: (viaWhatsApp: Boolean, viaEmail: Boolean) -> Unit,
    onExportExcel: (viaWhatsApp: Boolean) -> Unit,
    isRouteActive: Boolean = true,
    onExportLegalPdf: (viaWhatsApp: Boolean, viaEmail: Boolean) -> Unit = { _, _ -> },
    onExportComprehensivePdf: ((ReportPeriodFilter, DocumentLanguage, Boolean, Boolean) -> Unit)? = null,
    onExportComprehensiveExcel: ((ReportPeriodFilter, DocumentLanguage, Boolean) -> Unit)? = null,
    onOpenPropertyDetail: (Long) -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val currency = uiState.settings.currencySymbol
    val listState = rememberLazyListState()
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive

    var filter by remember { mutableStateOf(ReportPeriodFilter()) }
    var selectedDocLang by remember(
        uiState.settings.reportDefaultLanguage,
        uiState.settings.languageCode
    ) {
        mutableStateOf(
            DocumentLanguage.fromSetting(
                uiState.settings.reportDefaultLanguage,
                uiState.settings.languageCode
            )
        )
    }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showPeriodLangSheet by remember { mutableStateOf(false) }
    var showExportShareSheet by remember { mutableStateOf(false) }

    val snapshot = remember(
        uiState.properties,
        uiState.units,
        uiState.tenants,
        uiState.payments,
        uiState.expenses,
        uiState.paymentSchedules,
        uiState.scheduledInstallments,
        uiState.paymentCollectionTransactions,
        uiState.legalActions,
        uiState.paymentSequenceResolution,
        filter
    ) {
        ReportsAnalyticsEngine.build(
            properties = uiState.properties,
            units = uiState.units,
            tenants = uiState.tenants,
            payments = uiState.payments,
            expenses = uiState.expenses,
            paymentSchedules = uiState.paymentSchedules,
            scheduledInstallments = uiState.scheduledInstallments,
            paymentCollections = uiState.paymentCollectionTransactions,
            legalActions = uiState.legalActions,
            sequenceResolution = uiState.paymentSequenceResolution,
            filter = filter
        )
    }

    val formatting = remember(uiState.settings, selectedDocLang) {
        DocumentFormattingContext.forReport(uiState.settings, selectedDocLang)
    }
    val kpis = snapshot.kpis

    val triggerFinancialPdf = { viaWa: Boolean, viaEmail: Boolean ->
        if (onExportComprehensivePdf != null) {
            onExportComprehensivePdf(filter, selectedDocLang, viaWa, viaEmail)
        } else {
            onExportPdf(viaWa, viaEmail)
        }
    }
    val triggerExcelExport = { viaWa: Boolean ->
        if (onExportComprehensiveExcel != null) {
            onExportComprehensiveExcel(filter, selectedDocLang, viaWa)
        } else {
            onExportExcel(viaWa)
        }
    }

    val docLangShortBadge = when (selectedDocLang) {
        DocumentLanguage.ARABIC -> tr("ع", "AR")
        DocumentLanguage.ENGLISH -> "EN"
        DocumentLanguage.BILINGUAL -> tr("ث", "2L")
    }
    val docLangDisplayLabel = when (selectedDocLang) {
        DocumentLanguage.ARABIC -> tr("عربي", "Arabic")
        DocumentLanguage.ENGLISH -> tr("إنجليزي", "English")
        DocumentLanguage.BILINGUAL -> tr("ثنائي اللغة", "Bilingual")
    }
    val periodSubtitle = "${filter.describePeriod(formatting)} • $docLangDisplayLabel"

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg)
        ) {
            // Top Bar with Section Title + Two Innovative Identity-Matched Action Icons
            Surface(
                color = colors.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onBack != null) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reports_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = tr("رجوع", "Back"),
                                    tint = colors.textPrimary
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = tr("التقارير والتحليلات", "Reports & Analytics"),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = periodSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primaryAccent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Action 1: Innovative Period & Export Language Pill-Badge Icon
                            ReportsTopBarPeriodIconButton(
                                badgeLabel = docLangShortBadge,
                                hasActivePeriodFilter = filter.preset != ReportPeriodPreset.ALL_RECORDS,
                                contentDescription = tr("الفترة الزمنية ولغة التقرير", "Report Time Period & Language"),
                                onClick = { showPeriodLangSheet = true },
                                modifier = Modifier.testTag("reports_topbar_period_lang_button")
                            )

                            // Action 2: Innovative Official Reports Export & Share Accent Icon
                            ReportsTopBarExportIconButton(
                                isExporting = uiState.isExporting,
                                contentDescription = tr("تصدير ومشاركة التقارير الرسمية", "Export & Share Official Reports"),
                                onClick = { showExportShareSheet = true },
                                modifier = Modifier.testTag("reports_topbar_export_share_button")
                            )
                        }
                    }
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

            // 2. Executive KPI Infographic Strip (period-aware via ReportsAnalyticsEngine)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    InfographicKpiTile(
                        title = tr("نسبة التحصيل", "Collection Rate"),
                        value = "${(kpis.collectionRate * 100).toInt()}%",
                        subtitle = "${Formatters.formatCount(kpis.paidPaymentsCount)}/${Formatters.formatCount(kpis.paymentsCount)} ${tr("سند", "vouchers")}",
                        accentColor = colors.primaryAccent,
                        modifier = Modifier.weight(1f)
                    )
                    InfographicKpiTile(
                        title = tr("صافي الهامش", "Net Margin"),
                        value = "${(kpis.netMarginRatio * 100).toInt()}%",
                        subtitle = Formatters.formatAmount(kpis.netProfit, currency),
                        accentColor = if (kpis.netProfit >= 0) colors.successText else colors.error,
                        modifier = Modifier.weight(1f)
                    )
                    InfographicKpiTile(
                        title = tr("متوسط الإيجار", "Avg. Rent"),
                        value = Formatters.formatNumber(kpis.averageUnitRent),
                        subtitle = currency,
                        accentColor = colors.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Reconciliation Audit Badge
            item {
                val rec = snapshot.reconciliation
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (rec.isReconciled) colors.primaryAccent.copy(alpha = 0.08f) else colors.amberBackground,
                    border = BorderStroke(
                        1.dp,
                        if (rec.isReconciled) colors.primaryAccent.copy(alpha = 0.35f) else colors.amberBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_reconciliation_card")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (rec.isReconciled) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                            contentDescription = null,
                            tint = if (rec.isReconciled) colors.successText else colors.amberText,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (rec.isReconciled) {
                                    tr("المطابقة المالية متطابقة 100%", "Financial Reconciliation Verified 100%")
                                } else {
                                    tr("تنبيه المطابقة المالية", "Reconciliation Audit Summary")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = tr(
                                    "المحصل: ${Formatters.formatAmount(rec.kpiCollected, currency)} • المصاريف المدفوعة: ${Formatters.formatAmount(rec.kpiPaidExpenses, currency)} • الصافي: ${Formatters.formatAmount(rec.kpiNetProfit, currency)}",
                                    "Collected: ${Formatters.formatAmount(rec.kpiCollected, currency)} • Paid Exp: ${Formatters.formatAmount(rec.kpiPaidExpenses, currency)} • Net: ${Formatters.formatAmount(rec.kpiNetProfit, currency)}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }

            // 4. Interactive Visual Analytics Charts
            item {
                MonthlyCashflowChartCard(
                    monthlySeries = snapshot.monthlySeries,
                    currencySymbol = currency
                )
            }

            item {
                RevenueVsExpensesDonutCard(
                    snapshot = snapshot,
                    currencySymbol = currency
                )
            }

            item {
                OccupancyStatusDonutCard(snapshot = snapshot)
            }

            item {
                CollectionGaugeCard(
                    snapshot = snapshot,
                    currencySymbol = currency
                )
            }

            item {
                PaymentMethodsChartCard(
                    breakdown = snapshot.paymentMethodBreakdown,
                    currencySymbol = currency
                )
            }

            item {
                ExpenseCategoriesChartCard(
                    breakdown = snapshot.expenseCategoryBreakdown,
                    currencySymbol = currency
                )
            }

            item {
                PropertyLeaderboardChartCard(
                    properties = snapshot.propertyPerformances,
                    currencySymbol = currency,
                    onOpenPropertyDetail = onOpenPropertyDetail
                )
            }

            item {
                OverdueAgingChartCard(
                    agingBuckets = snapshot.agingBuckets,
                    currencySymbol = currency
                )
            }

            // 5. General Financial Summary Card (respects reportShowSummaryCards setting)
            if (uiState.settings.reportShowSummaryCards) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(tr("الملخص المالي للفترة", "Period Financial Summary"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            }
                            ReportRow(tr("إجمالي الإيرادات المحصلة", "Total Collected Revenue"), Formatters.formatAmount(kpis.collectedTotal, currency), colors.successText)
                            ReportRow(tr("إجمالي المصاريف والصيانات", "Total Maintenance & Expenses"), Formatters.formatAmount(kpis.expensesTotal, currency), colors.error)
                            HorizontalDivider(color = colors.border)
                            ReportRow(tr("صافي الدخل الفعلي", "Actual Net Income"), Formatters.formatAmount(kpis.netProfit, currency), colors.primaryAccent, bold = true)
                            ReportRow(tr("المتوقع تحصيله (معلق + متأخر)", "Expected Collections (Pending + Overdue)"), Formatters.formatAmount(kpis.expectedTotal, currency), colors.tertiary)
                            ReportRow(tr("مديونية الأقساط الجزئية", "Partial Payment Debts"), Formatters.formatAmount(kpis.debtPendingOrOverdueTotal, currency), colors.error)
                            ReportRow(tr("عمولات السعي المسجلة", "Recorded Brokerage Fees"), Formatters.formatAmount(kpis.brokerageFeesTotal, currency), colors.textPrimary)
                            ReportRow(tr("رسوم الإلغاء المبكر", "Early Cancellation Fees"), Formatters.formatAmount(kpis.cancellationFeesTotal, currency), colors.textPrimary)
                        }
                    }
                }
            }

            // 6. Installment Plans Tracking Card
            if (snapshot.installmentPlans.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_installment_plans_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.EventNote, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tr(
                                        "تتبع خطط الأقساط (${Formatters.formatCount(snapshot.installmentPlans.size)})",
                                        "Installment Plans Tracking (${Formatters.formatCount(snapshot.installmentPlans.size)})"
                                    ),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary
                                )
                            }
                            snapshot.installmentPlans.take(6).forEach { plan ->
                                val seqNum = if (plan.schedule.planSequence > 0) plan.schedule.planSequence else plan.schedule.id.toInt()
                                val pct = plan.completionRatio.toFloat().coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "#${Formatters.formatCount(seqNum)} • ${plan.tenantName.ifBlank { "-" }}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${Formatters.formatCount(plan.paidCount)}/${Formatters.formatCount(plan.totalInstallments)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { pct },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                        color = colors.primaryAccent,
                                        trackColor = colors.progressTrack,
                                        strokeCap = StrokeCap.Round
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${tr("المحصل:", "Collected:")} ${Formatters.formatAmount(plan.collectedTotal, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.successText
                                        )
                                        Text(
                                            text = "${tr("المتبقي:", "Remaining:")} ${Formatters.formatAmount(plan.remainingTotal, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (plan.remainingTotal > 0) colors.tertiary else colors.textMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 7. Tenant Balances Summary Card
            if (uiState.settings.reportShowContractsSection && snapshot.tenantBalances.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_tenant_balances_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.People, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tr(
                                        "أرصدة المستأجرين (${Formatters.formatCount(snapshot.tenantBalances.size)})",
                                        "Tenant Balances (${Formatters.formatCount(snapshot.tenantBalances.size)})"
                                    ),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary
                                )
                            }
                            snapshot.tenantBalances.take(8).forEachIndexed { idx, row ->
                                if (idx > 0) HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.tenant.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val loc = listOf(row.propertyName, row.unitLabel).filter { it.isNotBlank() }.joinToString(" • ")
                                        Text(
                                            text = "$loc • ${Formatters.formatCount(row.paidInstallmentsCount)}/${Formatters.formatCount(row.totalInstallmentsCount)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = Formatters.formatAmount(row.totalCollected, currency),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.successText
                                        )
                                        if (row.unpaidBalance > 0.0) {
                                            Text(
                                                text = "${tr("متبقي:", "Due:")} ${Formatters.formatAmount(row.unpaidBalance, currency)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (row.totalOverdue > 0.0) colors.error else colors.tertiary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 8. Legal Procedures Summary (Reference Only - No Double Debt)
            item {
                val legal = snapshot.legalSummary
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_legal_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Balance, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("الإجراءات القانونية والمطالبات", "Legal Procedures & Claims"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        }
                        ReportRow(tr("إجمالي الإجراءات المسجلة", "Total Recorded Procedures"), Formatters.formatCount(legal.totalProcedures), colors.textPrimary)
                        ReportRow(tr("الإجراءات السارية", "Active Procedures"), Formatters.formatCount(legal.activeProcedures), if (legal.activeProcedures > 0) colors.amberText else colors.textMuted)
                        ReportRow(tr("طلبات التنفيذ والإخلاء النشطة", "Active Enforcement / Eviction"), Formatters.formatCount(legal.enforcementOrEvictionCount), if (legal.enforcementOrEvictionCount > 0) colors.error else colors.textMuted)
                        ReportRow(tr("الإجراءات المغلقة / المنتهية", "Closed / Resolved Procedures"), Formatters.formatCount(legal.closedProcedures), colors.successText)
                        HorizontalDivider(color = colors.border)
                        ReportRow(
                            tr("إجمالي المطالبات المرتبطة (مرجعي)", "Total Linked Claims (Ref)"),
                            Formatters.formatAmount(legal.activeClaimedTotal, currency),
                            colors.primaryAccent,
                            bold = true
                        )
                        Text(
                            text = tr(
                                "تنويه: المطالبات القانونية بيانات مرجعية مرتبطة بالمستحقات ولا تُجمع مجدداً ضمن صافي الدخل أو المديونيات.",
                                "Note: Legal claim amounts are reference-linked to existing dues and are never double-counted in financial totals."
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            // Official Reports Export & Share moved to Top Bar Sheet

            // 10. Property-by-Property Breakdown (period-filtered)
            if (snapshot.propertyPerformances.isNotEmpty()) {
                item {
                    Text(
                        if (lang == "en") "Property Performance (${snapshot.propertyPerformances.size})"
                        else "أداء العقارات (${snapshot.propertyPerformances.size})",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )
                }
                items(snapshot.propertyPerformances, key = { it.property.id }) { row ->
                    val occupancy = row.occupancyRate.toFloat().coerceIn(0f, 1f)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenPropertyDetail(row.property.id) }
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Apartment, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.property.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text(row.property.location, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                }
                                Text(
                                    if (lang == "en") "${(occupancy * 100).toInt()}% Occupied" else "${(occupancy * 100).toInt()}% إشغال",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.primaryAccent
                                )
                            }
                            LinearProgressIndicator(
                                progress = { occupancy },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                                color = colors.primaryAccent,
                                trackColor = colors.progressTrack,
                                strokeCap = StrokeCap.Round
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    if (lang == "en") "Collected: ${Formatters.formatAmount(row.collectedAmount, currency)}"
                                    else "محصل: ${Formatters.formatAmount(row.collectedAmount, currency)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.successText
                                )
                                Text(
                                    if (lang == "en") "Expenses: ${Formatters.formatAmount(row.totalExpensesAmount, currency)}"
                                    else "مصاريف: ${Formatters.formatAmount(row.totalExpensesAmount, currency)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.error
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
        }
    }

    if (showPeriodLangSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPeriodLangSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .navigationBarsPadding()
                    .testTag("reports_period_lang_sheet"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = tr("الفترة الزمنية للتقارير", "Report Time Period"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = filter.describePeriod(formatting),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primaryAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReportPeriodPreset.entries.forEach { preset ->
                        val selected = filter.preset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { filter = filter.copy(preset = preset) },
                            label = {
                                Text(
                                    text = preset.label(lang),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(selected),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("reports_period_preset_${preset.name}")
                        )
                    }
                }

                if (filter.preset == ReportPeriodPreset.SPECIFIC_YEAR ||
                    filter.preset == ReportPeriodPreset.SPECIFIC_MONTH
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PeriodStepperControl(
                            label = tr("السنة", "Year"),
                            valueText = Formatters.formatCount(filter.year),
                            onDecrement = { filter = filter.copy(year = (filter.year - 1).coerceAtLeast(2000)) },
                            onIncrement = { filter = filter.copy(year = (filter.year + 1).coerceAtMost(2100)) },
                            modifier = Modifier.weight(1f)
                        )
                        if (filter.preset == ReportPeriodPreset.SPECIFIC_MONTH) {
                            PeriodStepperControl(
                                label = tr("الشهر", "Month"),
                                valueText = ReportPeriodFilter.monthDisplayName(
                                    filter.monthOneBased,
                                    if (lang == "en") DocumentLanguage.ENGLISH else DocumentLanguage.ARABIC
                                ),
                                onDecrement = {
                                    val prev = if (filter.monthOneBased <= 1) 12 else filter.monthOneBased - 1
                                    filter = filter.copy(monthOneBased = prev)
                                },
                                onIncrement = {
                                    val next = if (filter.monthOneBased >= 12) 1 else filter.monthOneBased + 1
                                    filter = filter.copy(monthOneBased = next)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (filter.preset == ReportPeriodPreset.CUSTOM_RANGE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showStartDatePicker = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("reports_custom_start_date")
                        ) {
                            Icon(Icons.Rounded.DateRange, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = filter.customStartMillis?.let { "${tr("من:", "From:")} ${Formatters.formatDate(it)}" }
                                    ?: tr("تاريخ البداية", "Start Date"),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { showEndDatePicker = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("reports_custom_end_date")
                        ) {
                            Icon(Icons.Rounded.DateRange, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = filter.customEndMillis?.let { "${tr("إلى:", "To:")} ${Formatters.formatDate(it)}" }
                                    ?: tr("تاريخ النهاية", "End Date"),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.border)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tr("لغة التقرير المُصدّر", "Export Report Language"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DocumentLanguage.entries.forEach { docLang ->
                        val selected = selectedDocLang == docLang
                        FilterChip(
                            selected = selected,
                            onClick = { selectedDocLang = docLang },
                            label = {
                                val chipLabel = when (docLang) {
                                    DocumentLanguage.ARABIC -> tr("عربي", "Arabic")
                                    DocumentLanguage.ENGLISH -> tr("إنجليزي", "English")
                                    DocumentLanguage.BILINGUAL -> tr("ثنائي اللغة", "Bilingual")
                                }
                                Text(text = chipLabel, maxLines = 1)
                            },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(selected),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("reports_doc_lang_${docLang.name}")
                        )
                    }
                }

                Button(
                    onClick = { showPeriodLangSheet = false },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("reports_period_lang_apply_button")
                ) {
                    Text(
                        text = tr("تطبيق", "Apply"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showExportShareSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showExportShareSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            val twoColPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .navigationBarsPadding()
                    .testTag("reports_export_share_sheet"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = tr("تصدير ومشاركة التقارير الرسمية", "Export & Share Official Reports"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = periodSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primaryAccent
                            )
                        }
                    }
                    if (uiState.isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.primaryAccent, strokeWidth = 2.dp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { triggerFinancialPdf(false, false) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reports_export_pdf")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("تقرير مالي PDF", "Financial PDF"), style = MaterialTheme.typography.labelLarge, color = colors.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onExportContractsPdf(false, false) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reports_export_contracts_pdf")
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("ملخص العقود PDF", "Contracts PDF"), style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { triggerFinancialPdf(true, false) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("واتساب المالي", "WhatsApp Financial"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { triggerFinancialPdf(false, true) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reports_email_pdf")
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("إيميل المالي", "Email Financial"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onExportContractsPdf(true, false) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        WhatsAppIcon(contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("واتساب العقود", "WhatsApp Contracts"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onExportContractsPdf(false, true) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reports_email_contracts_pdf")
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("إيميل العقود", "Email Contracts"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { triggerExcelExport(false) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reports_export_excel")
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("ملف Excel", "Excel File"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { triggerExcelExport(true) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("واتساب Excel", "WhatsApp Excel"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onExportLegalPdf(false, false) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reports_export_legal_pdf")
                    ) {
                        Icon(Icons.Rounded.Balance, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("ملف الإجراءات PDF", "Legal Dossier PDF"), style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onExportLegalPdf(true, false) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = twoColPadding,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("واتساب القانوني", "WhatsApp Legal"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (showStartDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = filter.customStartMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    filter = filter.copy(customStartMillis = state.selectedDateMillis)
                    showStartDatePicker = false
                }) {
                    Text(tr("تأكيد", "Confirm"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showEndDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = filter.customEndMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    filter = filter.copy(customEndMillis = state.selectedDateMillis)
                    showEndDatePicker = false
                }) {
                    Text(tr("تأكيد", "Confirm"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun ReportsTopBarPeriodIconButton(
    badgeLabel: String,
    hasActivePeriodFilter: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(13.dp),
            color = colors.primaryAccent.copy(alpha = if (hasActivePeriodFilter) 0.16f else 0.10f),
            border = BorderStroke(
                width = 1.dp,
                color = colors.primaryAccent.copy(alpha = if (hasActivePeriodFilter) 0.50f else 0.26f)
            ),
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = contentDescription,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        if (hasActivePeriodFilter) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(1.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(colors.tertiary)
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .defaultMinSize(minWidth = 20.dp, minHeight = 16.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.primary)
                .padding(horizontal = 4.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeLabel,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ReportsTopBarExportIconButton(
    isExporting: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(colors.primary, colors.primaryAccent)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isExporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.onPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = contentDescription,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.45f)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .defaultMinSize(minWidth = 22.dp, minHeight = 15.dp)
        ) {
            Text(
                text = "PDF",
                fontSize = 8.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.primaryAccent,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun PeriodStepperControl(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.canvasBg,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = tr("السابق", "Previous"),
                    tint = colors.primaryAccent
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onIncrement,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = tr("التالي", "Next"),
                    tint = colors.primaryAccent
                )
            }
        }
    }
}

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
