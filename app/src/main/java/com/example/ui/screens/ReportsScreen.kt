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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportPeriodPreset
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.domain.reports.ReportsAnalyticsSnapshot
import com.example.localization.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.MainUiState
import com.example.ui.components.BadgedTopBarIconButton
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTopBar
import com.example.ui.components.LocalBottomBarClearance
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

@OptIn(ExperimentalLayoutApi::class)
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

    val totalAnalyticsRecords = uiState.payments.size +
        uiState.expenses.size +
        uiState.units.size +
        uiState.scheduledInstallments.size +
        uiState.paymentCollectionTransactions.size
    val isHeavyAnalyticsDataset = totalAnalyticsRecords > 120

    var lastSnapshot by remember { mutableStateOf<ReportsAnalyticsSnapshot?>(null) }
    val syncSnapshot = remember(
        isHeavyAnalyticsDataset,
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
        uiState.balanceResolution,
        filter
    ) {
        if (isHeavyAnalyticsDataset) {
            null
        } else {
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
                filter = filter,
                precomputedBalanceResolution = uiState.balanceResolution
            ).also { lastSnapshot = it }
        }
    }
    val asyncSnapshotState by produceState(
        initialValue = syncSnapshot ?: lastSnapshot,
        isHeavyAnalyticsDataset,
        syncSnapshot,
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
        uiState.balanceResolution,
        filter
    ) {
        if (!isHeavyAnalyticsDataset) {
            value = syncSnapshot
            return@produceState
        }
        val built = withContext(Dispatchers.Default) {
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
                filter = filter,
                precomputedBalanceResolution = uiState.balanceResolution
            )
        }
        lastSnapshot = built
        value = built
    }
    val snapshotState = syncSnapshot ?: asyncSnapshotState

    val formatting = remember(uiState.settings, selectedDocLang) {
        DocumentFormattingContext.forReport(uiState.settings, selectedDocLang)
    }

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

    val docLangDisplayLabel = when (selectedDocLang) {
        DocumentLanguage.ARABIC -> tr("عربي", "Arabic")
        DocumentLanguage.ENGLISH -> tr("إنجليزي", "English")
        DocumentLanguage.BILINGUAL -> tr("ثنائي اللغة", "Bilingual")
    }
    val periodSubtitle = "${filter.describePeriod(formatting)} • $docLangDisplayLabel"
    val bottomClearance = LocalBottomBarClearance.current

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .statusBarsPadding()
            ) {
                EmeraldTopBar(
                    title = tr("التقارير والتحليلات", "Reports & Analytics"),
                    subtitle = periodSubtitle,
                    leadingAction = onBack?.let { backAction ->
                        {
                            IconButton(
                                onClick = backAction,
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
                        }
                    },
                    trailingActions = {
                        BadgedTopBarIconButton(
                            icon = Icons.Rounded.CalendarMonth,
                            contentDescription = tr("الفترة الزمنية ولغة التقرير", "Report Time Period & Language"),
                            badgeCount = if (filter.preset != ReportPeriodPreset.ALL_RECORDS) 1 else 0,
                            tint = colors.primaryAccent,
                            badgeColor = colors.tertiary,
                            testTag = "reports_topbar_period_lang_button",
                            onClick = { showPeriodLangSheet = true }
                        )
                        if (uiState.isExporting) {
                            IconButton(
                                onClick = { showExportShareSheet = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reports_topbar_export_share_button")
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = colors.primaryAccent,
                                    strokeWidth = 2.dp
                                )
                            }
                        } else {
                            BadgedTopBarIconButton(
                                icon = Icons.Rounded.Share,
                                contentDescription = tr("تصدير ومشاركة التقارير الرسمية", "Export & Share Official Reports"),
                                tint = colors.primaryAccent,
                                testTag = "reports_topbar_export_share_button",
                                onClick = { showExportShareSheet = true }
                            )
                        }
                    }
                )
            }

            val activeSnapshot = snapshotState
            if (activeSnapshot == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primaryAccent)
                }
            } else {
                val snapshot = activeSnapshot
                val kpis = snapshot.kpis
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 16.dp,
                        end = 16.dp,
                        bottom = 16.dp + bottomClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

                // 2. Executive KPI Infographic Strip (period-aware via ReportsAnalyticsEngine)
                item(key = "reports_kpi_strip") {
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
            item(key = "reports_reconciliation") {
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
            item(key = "reports_chart_monthly") {
                MonthlyCashflowChartCard(
                    monthlySeries = snapshot.monthlySeries,
                    currencySymbol = currency
                )
            }

            item(key = "reports_chart_donut") {
                RevenueVsExpensesDonutCard(
                    snapshot = snapshot,
                    currencySymbol = currency
                )
            }

            item(key = "reports_chart_occupancy") {
                OccupancyStatusDonutCard(snapshot = snapshot)
            }

            item(key = "reports_chart_collection") {
                CollectionGaugeCard(
                    snapshot = snapshot,
                    currencySymbol = currency
                )
            }

            item(key = "reports_chart_methods") {
                PaymentMethodsChartCard(
                    breakdown = snapshot.paymentMethodBreakdown,
                    currencySymbol = currency
                )
            }

            item(key = "reports_chart_expenses") {
                ExpenseCategoriesChartCard(
                    breakdown = snapshot.expenseCategoryBreakdown,
                    currencySymbol = currency
                )
            }

            item(key = "reports_chart_leaderboard") {
                PropertyLeaderboardChartCard(
                    properties = snapshot.propertyPerformances,
                    currencySymbol = currency,
                    onOpenPropertyDetail = onOpenPropertyDetail
                )
            }

            item(key = "reports_chart_aging") {
                OverdueAgingChartCard(
                    agingBuckets = snapshot.agingBuckets,
                    currencySymbol = currency
                )
            }

            // 5. General Financial Summary Card (respects reportShowSummaryCards setting)
            if (uiState.settings.reportShowSummaryCards) {
                item(key = "reports_summary_card") {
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
                            ReportRow(tr("إجمالي النقد المحصل", "Gross Cash Collected"), Formatters.formatAmount(kpis.grossCashInflowTotal, currency), colors.primaryAccent, bold = true)
                            ReportRow(tr("إجمالي الإيرادات التشغيلية المحصلة", "Operating Collected Revenue"), Formatters.formatAmount(kpis.collectedTotal, currency), colors.successText)
                            ReportRow(tr("الإيجار المحصل", "Collected Rent"), Formatters.formatAmount(kpis.rentCollectedTotal, currency), colors.successText)
                            ReportRow(tr("الإيجار المستحق (معلق + متأخر)", "Due & Uncollected Rent"), Formatters.formatAmount(kpis.rentExpectedTotal, currency), colors.tertiary)
                            ReportRow(tr("إجمالي المصاريف والصيانات", "Total Maintenance & Expenses"), Formatters.formatAmount(kpis.expensesTotal, currency), colors.error)
                            HorizontalDivider(color = colors.border)
                            ReportRow(tr("صافي الدخل الفعلي (تشغيلي)", "Actual Net Operating Income"), Formatters.formatAmount(kpis.netProfit, currency), colors.primaryAccent, bold = true)
                            ReportRow(tr("المتوقع تحصيله (تشغيلي: معلق + متأخر)", "Expected Operating Collections"), Formatters.formatAmount(kpis.expectedTotal, currency), colors.tertiary)
                            ReportRow(tr("مديونية الأقساط الجزئية", "Partial Payment Debts"), Formatters.formatAmount(kpis.debtPendingOrOverdueTotal, currency), colors.error)
                            ReportRow(tr("عمولات السعي المسجلة", "Recorded Brokerage Fees"), Formatters.formatAmount(kpis.brokerageFeesTotal, currency), colors.textPrimary)
                            ReportRow(tr("رسوم الإلغاء المبكر", "Early Cancellation Fees"), Formatters.formatAmount(kpis.cancellationFeesTotal, currency), colors.textPrimary)
                            ReportRow(tr("رسوم إضافية ومرافق", "Other Fees & Utilities"), Formatters.formatAmount(kpis.otherFeesCollectedTotal, currency), colors.textPrimary)
                            HorizontalDivider(color = colors.border)
                            ReportRow(tr("مبالغ التأمين (أمانات مستردة - خارج الدخل)", "Security Deposits (Refundable - Excluded)"), Formatters.formatAmount(kpis.securityDepositsCollectedTotal, currency), colors.textMuted)
                            ReportRow(tr("العربون والدفعات المقدمة", "Earnest Money & Advances"), Formatters.formatAmount(kpis.advanceCollectedTotal, currency), colors.textMuted)
                            if (kpis.unallocatedCollectedTotal > 0.004) {
                                ReportRow(tr("تحصيلات غير مخصصة للمراجعة", "Unallocated Collections"), Formatters.formatAmount(kpis.unallocatedCollectedTotal, currency), colors.amberText)
                            }
                            if (kpis.eligibleUnallocatedCreditTotal > 0.004) {
                                ReportRow(tr("رصيد فائض مؤهل للترحيل (FIFO)", "Eligible Credit for Carryover"), Formatters.formatAmount(kpis.eligibleUnallocatedCreditTotal, currency), colors.primaryAccent)
                            }
                            if (kpis.manualReviewUnallocatedCreditTotal > 0.004) {
                                ReportRow(tr("رصيد فائض قيد المراجعة اليدوية", "Credit Pending Manual Review"), Formatters.formatAmount(kpis.manualReviewUnallocatedCreditTotal, currency), colors.amberText)
                            }
                            if (kpis.pendingReviewExpectedTotal > 0.004) {
                                ReportRow(tr("التزامات بانتظار الاعتماد (مراجعة)", "Pending Review Obligations"), Formatters.formatAmount(kpis.pendingReviewExpectedTotal, currency), colors.amberText)
                            }
                        }
                    }
                }
            }

            // 6. Installment Plans Tracking Card
            if (snapshot.installmentPlans.isNotEmpty()) {
                item(key = "reports_installment_plans") {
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
                item(key = "reports_tenant_balances") {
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
            item(key = "reports_legal_summary") {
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
                item(key = "reports_property_header") {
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

            item(key = "reports_bottom_spacer") { Spacer(modifier = Modifier.height(24.dp)) }
        }
            }
        }
    }

    if (showPeriodLangSheet) {
        EmeraldFormBottomSheet(
            onDismiss = { showPeriodLangSheet = false },
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reports_period_lang_sheet"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                    Column(modifier = Modifier.weight(1f)) {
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
                                .minimumInteractiveComponentSize()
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReportSecondaryActionButton(
                            label = filter.customStartMillis?.let { "${tr("من:", "From:")} ${Formatters.formatDate(it)}" }
                                ?: tr("تاريخ البداية", "Start Date"),
                            onClick = { showStartDatePicker = true },
                            accentHighlighted = false,
                            leadingIcon = { tint ->
                                Icon(
                                    imageVector = Icons.Rounded.DateRange,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reports_custom_start_date")
                        )
                        ReportSecondaryActionButton(
                            label = filter.customEndMillis?.let { "${tr("إلى:", "To:")} ${Formatters.formatDate(it)}" }
                                ?: tr("تاريخ النهاية", "End Date"),
                            onClick = { showEndDatePicker = true },
                            accentHighlighted = false,
                            leadingIcon = { tint ->
                                Icon(
                                    imageVector = Icons.Rounded.DateRange,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reports_custom_end_date")
                        )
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
                                .minimumInteractiveComponentSize()
                                .testTag("reports_doc_lang_${docLang.name}")
                        )
                    }
                }

                ReportPrimaryActionButton(
                    label = tr("تطبيق", "Apply"),
                    icon = Icons.Rounded.CheckCircle,
                    onClick = { showPeriodLangSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("reports_period_lang_apply_button")
                )
            }
        }
    }

    if (showExportShareSheet) {
        EmeraldFormBottomSheet(
            onDismiss = { showExportShareSheet = false },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val exportEnabled = !uiState.isExporting
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reports_export_share_sheet"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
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
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = colors.primaryAccent,
                            strokeWidth = 2.dp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReportPrimaryActionButton(
                        label = tr("تقرير مالي PDF", "Financial PDF"),
                        icon = Icons.Rounded.PictureAsPdf,
                        enabled = exportEnabled,
                        isLoading = uiState.isExporting,
                        onClick = { triggerFinancialPdf(false, false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reports_export_pdf")
                    )
                    ReportSecondaryActionButton(
                        label = tr("ملخص العقود PDF", "Contracts PDF"),
                        enabled = exportEnabled,
                        accentHighlighted = true,
                        onClick = { onExportContractsPdf(false, false) },
                        leadingIcon = { tint ->
                            Icon(
                                Icons.Rounded.Description,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reports_export_contracts_pdf")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReportSecondaryActionButton(
                        label = tr("واتساب المالي", "WhatsApp Financial"),
                        enabled = exportEnabled,
                        accentHighlighted = false,
                        onClick = { triggerFinancialPdf(true, false) },
                        leadingIcon = { tint ->
                            WhatsAppIcon(
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ReportSecondaryActionButton(
                        label = tr("إيميل المالي", "Email Financial"),
                        enabled = exportEnabled,
                        accentHighlighted = false,
                        onClick = { triggerFinancialPdf(false, true) },
                        leadingIcon = { tint ->
                            Icon(
                                Icons.Rounded.Email,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reports_email_pdf")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReportSecondaryActionButton(
                        label = tr("واتساب العقود", "WhatsApp Contracts"),
                        enabled = exportEnabled,
                        accentHighlighted = false,
                        onClick = { onExportContractsPdf(true, false) },
                        leadingIcon = { tint ->
                            WhatsAppIcon(
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ReportSecondaryActionButton(
                        label = tr("إيميل العقود", "Email Contracts"),
                        enabled = exportEnabled,
                        accentHighlighted = false,
                        onClick = { onExportContractsPdf(false, true) },
                        leadingIcon = { tint ->
                            Icon(
                                Icons.Rounded.Email,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reports_email_contracts_pdf")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReportSecondaryActionButton(
                        label = tr("ملف Excel", "Excel File"),
                        enabled = exportEnabled,
                        accentHighlighted = true,
                        onClick = { triggerExcelExport(false) },
                        leadingIcon = { tint ->
                            Icon(
                                Icons.Rounded.TableChart,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reports_export_excel")
                    )
                    ReportSecondaryActionButton(
                        label = tr("واتساب Excel", "WhatsApp Excel"),
                        enabled = exportEnabled,
                        accentHighlighted = false,
                        onClick = { triggerExcelExport(true) },
                        leadingIcon = { tint ->
                            WhatsAppIcon(
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReportSecondaryActionButton(
                        label = tr("ملف الإجراءات PDF", "Legal Dossier PDF"),
                        enabled = exportEnabled,
                        accentHighlighted = true,
                        onClick = { onExportLegalPdf(false, false) },
                        leadingIcon = { tint ->
                            Icon(
                                Icons.Rounded.Balance,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reports_export_legal_pdf")
                    )
                    ReportSecondaryActionButton(
                        label = tr("واتساب القانوني", "WhatsApp Legal"),
                        enabled = exportEnabled,
                        accentHighlighted = false,
                        onClick = { onExportLegalPdf(true, false) },
                        leadingIcon = { tint ->
                            WhatsAppIcon(
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showStartDatePicker) {
        EmeraldDatePickerDialog(
            title = tr("تاريخ البداية", "Start Date"),
            initialDateMillis = filter.customStartMillis ?: System.currentTimeMillis(),
            minYear = 1990,
            onDismiss = { showStartDatePicker = false },
            onConfirm = { picked ->
                filter = filter.copy(customStartMillis = picked)
                showStartDatePicker = false
            }
        )
    }

    if (showEndDatePicker) {
        EmeraldDatePickerDialog(
            title = tr("تاريخ النهاية", "End Date"),
            initialDateMillis = filter.customEndMillis ?: System.currentTimeMillis(),
            minYear = 1990,
            onDismiss = { showEndDatePicker = false },
            onConfirm = { picked ->
                filter = filter.copy(customEndMillis = picked)
                showEndDatePicker = false
            }
        )
    }
}

@Composable
private fun ReportPrimaryActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false
) {
    val colors = AppColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.primary.copy(alpha = 0.45f),
            disabledContentColor = colors.onPrimary.copy(alpha = 0.75f)
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = LocalContentColor.current,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LocalContentColor.current,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = LocalContentColor.current,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReportSecondaryActionButton(
    label: String,
    onClick: () -> Unit,
    leadingIcon: @Composable (tint: Color) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentHighlighted: Boolean = false
) {
    val colors = AppColors.current
    val resolvedBorder = when {
        !enabled -> colors.border.copy(alpha = 0.5f)
        accentHighlighted -> colors.primaryAccent
        else -> colors.border
    }
    val resolvedTextColor = when {
        !enabled -> colors.textMuted
        accentHighlighted -> colors.primaryAccent
        else -> colors.textPrimary
    }
    val resolvedIconTint = if (enabled) colors.primaryAccent else colors.textMuted

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, resolvedBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = resolvedTextColor,
            disabledContentColor = colors.textMuted
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        leadingIcon(resolvedIconTint)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (accentHighlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = resolvedTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
        color = colors.fieldContainer,
        border = BorderStroke(1.dp, colors.inputBorder),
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
