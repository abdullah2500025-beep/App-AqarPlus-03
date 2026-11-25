package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizeDefaultSystemText
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.domain.payments.RiyadhDate
import com.example.notifications.NotificationPlanner
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.AppColors
import com.example.utils.Formatters
import java.io.File

@Composable
fun FinancialsScreen(
    uiState: MainUiState,
    onAddPaymentClick: () -> Unit,
    onAddExpenseClick: () -> Unit,
    onMarkPaid: (PaymentEntity) -> Unit,
    onDeletePayment: (PaymentEntity) -> Unit,
    onMarkExpensePaid: (ExpenseEntity) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit,
    onExportPdf: (viaWhatsApp: Boolean) -> Unit,
    onExportExcel: (viaWhatsApp: Boolean) -> Unit,
    onExportSingleReceiptPdf: (PaymentEntity, Boolean) -> Unit,
    onBatchPay: (List<PaymentEntity>) -> Unit = {},
    isRouteActive: Boolean = true,
    resetTick: Int = 0
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    var selectedSection by rememberSaveable { mutableStateOf(0) } // 0 = Receipts, 1 = Maintenance & Expenses, 2 = Debts
    var statusFilter by rememberSaveable { mutableStateOf<PaymentStatus?>(null) }
    var categoryFilter by rememberSaveable { mutableStateOf<PaymentCategory?>(null) }
    var receiptPreview by remember { mutableStateOf<PaymentEntity?>(null) }
    var selectedPaymentIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }

    val listState = rememberLazyListState()
    val filterRowScrollState = rememberScrollState()
    val sectionRowScrollState = rememberScrollState()
    var handledResetTick by rememberSaveable { mutableIntStateOf(resetTick) }

    LaunchedEffect(resetTick) {
        if (resetTick != handledResetTick) {
            handledResetTick = resetTick
            selectedSection = 0
            statusFilter = null
            categoryFilter = null
            receiptPreview = null
            selectedPaymentIds = emptyList()
            filterRowScrollState.animateScrollTo(0)
            sectionRowScrollState.animateScrollTo(0)
            listState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(uiState.payments) {
        val validUnpaidIds = uiState.payments
            .asSequence()
            .filter { it.statusEnum != PaymentStatus.PAID }
            .map { it.id }
            .toHashSet()
        if (selectedPaymentIds.any { it !in validUnpaidIds }) {
            selectedPaymentIds = selectedPaymentIds.filter { it in validUnpaidIds }
        }
    }

    BackHandler(enabled = selectedPaymentIds.isNotEmpty()) {
        selectedPaymentIds = emptyList()
    }

    val currency = uiState.settings.currencySymbol
    val metrics = uiState.metrics

    val debtPaymentsAll = remember(uiState.payments) {
        uiState.payments.filter { it.categoryEnum == PaymentCategory.DEBT }
    }
    val unpaidDebts = remember(debtPaymentsAll) {
        debtPaymentsAll.filter { it.statusEnum != PaymentStatus.PAID }
    }
    val paidDebts = remember(debtPaymentsAll) {
        debtPaymentsAll.filter { it.statusEnum == PaymentStatus.PAID }
    }

    val receiptSectionBase = remember(uiState.payments, categoryFilter) {
        uiState.payments.filter { p ->
            categoryFilter == PaymentCategory.DEBT ||
                p.categoryEnum != PaymentCategory.DEBT ||
                p.statusEnum == PaymentStatus.PAID
        }
    }

    val filteredPayments = remember(receiptSectionBase, statusFilter, categoryFilter) {
        receiptSectionBase.filter { p ->
            val okStatus = statusFilter == null || p.statusEnum == statusFilter
            val okCat = categoryFilter == null || p.categoryEnum == categoryFilter
            okStatus && okCat
        }
    }

    val selectedIdSet = remember(selectedPaymentIds) { selectedPaymentIds.toHashSet() }
    val selectedPayments = remember(uiState.payments, selectedIdSet) {
        uiState.payments.filter { it.id in selectedIdSet && it.statusEnum != PaymentStatus.PAID }
    }
    val isSelectionMode = selectedPayments.isNotEmpty()

    fun togglePaymentSelection(payment: PaymentEntity) {
        if (payment.statusEnum == PaymentStatus.PAID) return
        selectedPaymentIds = if (payment.id in selectedIdSet) {
            selectedPaymentIds.filter { it != payment.id }
        } else {
            selectedPaymentIds + payment.id
        }
    }

    val bottomClearance = LocalBottomBarClearance.current

    Box(modifier = Modifier.fillMaxSize().background(colors.canvasBg)) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = 16.dp + bottomClearance + if (isSelectionMode) 88.dp else 0.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FinanceStatTile(
                    label = tr("المحصل", "Collected"),
                    amount = Formatters.formatAmount(metrics.totalCollected, currency),
                    bgColor = colors.successBg,
                    textColor = colors.successText,
                    modifier = Modifier.weight(1f)
                )
                FinanceStatTile(
                    label = tr("معلق", "Pending"),
                    amount = Formatters.formatAmount(metrics.totalPending, currency),
                    bgColor = colors.amberBackground,
                    textColor = colors.amberText,
                    modifier = Modifier.weight(1f)
                )
                FinanceStatTile(
                    label = tr("متأخر", "Overdue"),
                    amount = Formatters.formatAmount(metrics.totalOverdue, currency),
                    bgColor = colors.errorContainer,
                    textColor = colors.error,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(tr("صافي الدخل (بعد المصاريف)", "Net Income (After Expenses)"), style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                        Text(Formatters.formatAmount(metrics.netProfit, currency), style = MaterialTheme.typography.titleMedium, color = colors.primaryAccent)
                    }
                    Box(modifier = Modifier.width(1.dp).height(30.dp).background(colors.border))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(tr("الصيانات والمصاريف", "Maintenance & Expenses"), style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                        Text(Formatters.formatAmount(metrics.totalExpenses, currency), style = MaterialTheme.typography.titleMedium, color = colors.tertiary)
                    }
                }
            }
        }

        // Section Switcher: Receipts vs Maintenance & Expenses vs Debts
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(sectionRowScrollState),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedSection == 0,
                    onClick = {
                        selectedSection = 0
                        selectedPaymentIds = emptyList()
                    },
                    label = {
                        Text(
                            if (lang == "en") "Receipts & Payments (${receiptSectionBase.size})" else "السندات والدفعات (${receiptSectionBase.size})"
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = emeraldFilterChipColors(),
                    border = emeraldFilterChipBorder(selectedSection == 0),
                    modifier = Modifier.testTag("tab_receipts")
                )
                FilterChip(
                    selected = selectedSection == 1,
                    onClick = {
                        selectedSection = 1
                        selectedPaymentIds = emptyList()
                    },
                    label = {
                        Text(
                            if (lang == "en") "Maintenance & Expenses (${uiState.expenses.size})" else "الصيانات والمصاريف (${uiState.expenses.size})"
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = emeraldFilterChipColors(),
                    border = emeraldFilterChipBorder(selectedSection == 1),
                    modifier = Modifier.testTag("tab_expenses")
                )
                FilterChip(
                    selected = selectedSection == 2,
                    onClick = {
                        selectedSection = 2
                        selectedPaymentIds = emptyList()
                    },
                    label = {
                        Text(
                            if (lang == "en") "Debts (${unpaidDebts.size})" else "المديونية (${unpaidDebts.size})"
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.RequestQuote, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = emeraldFilterChipColors(),
                    border = emeraldFilterChipBorder(selectedSection == 2),
                    modifier = Modifier.testTag("tab_debts")
                )
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("تصدير ومشاركة التقارير", "Export & Share Reports"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        if (uiState.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.primaryAccent, strokeWidth = 2.dp)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onExportPdf(false) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("export_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("تصدير PDF", "Export PDF"), style = MaterialTheme.typography.labelLarge, color = colors.onPrimary)
                        }
                        OutlinedButton(
                            onClick = { onExportExcel(false) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("export_excel_button")
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("ملف Excel", "Excel File"), style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExportPdf(true) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).testTag("share_whatsapp_pdf_button")
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("واتساب PDF", "WhatsApp PDF"), style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                        }
                        OutlinedButton(
                            onClick = { onExportExcel(true) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).testTag("share_whatsapp_excel_button")
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("واتساب Excel", "WhatsApp Excel"), style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                        }
                    }
                }
            }
        }

        if (selectedSection == 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("السندات والدفعات", "Receipts & Payments"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        Button(
                            onClick = onAddPaymentClick,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.testTag("add_payment_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("سند جديد", "New Receipt"), color = colors.onPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(filterRowScrollState),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text(tr("الكل", "All")) },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(statusFilter == null)
                        )
                        PaymentStatus.entries.forEach { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st },
                                label = { Text(st.localizedLabel(lang)) },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(statusFilter == st)
                            )
                        }
                        PaymentCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                                label = { Text(cat.localizedLabel(lang)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.heroGradientEnd,
                                    selectedLabelColor = colors.onHero,
                                    containerColor = colors.surface,
                                    labelColor = colors.textPrimary
                                ),
                                border = emeraldFilterChipBorder(categoryFilter == cat)
                            )
                        }
                    }
                }
            }

            if (filteredPayments.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.ReceiptLong,
                        title = tr("لا توجد سندات مطابقة", "No Matching Receipts"),
                        subtitle = tr("سجّل سند قبض للإيجار أو الدفعات المقدمة أو العمولات لمتابعة التحصيل.", "Record a receipt for rent, advance deposits, or fees to track collections."),
                        actionLabel = tr("تسجيل سند قبض", "Record Receipt"),
                        onActionClick = onAddPaymentClick
                    )
                }
            } else {
                if (filteredPayments.any { it.statusEnum != PaymentStatus.PAID } && !isSelectionMode) {
                    item {
                        Text(
                            text = tr("تلميح: اضغط مطولاً على السندات غير المدفوعة لتحديد مجموعة ودفعها معاً", "Tip: Long-press unpaid receipts to select a batch and pay together"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                items(filteredPayments, key = { it.id }) { payment ->
                    PaymentItemCard(
                        payment = payment,
                        currency = currency,
                        isSelectionMode = isSelectionMode,
                        isSelected = payment.id in selectedIdSet,
                        onToggleSelect = { togglePaymentSelection(payment) },
                        onMarkPaid = { onMarkPaid(payment) },
                        onPreviewReceipt = { receiptPreview = payment },
                        onDelete = { onDeletePayment(payment) }
                    )
                }
            }
        } else if (selectedSection == 1) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("الصيانات والمصاريف", "Maintenance & Expenses"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Button(
                        onClick = onAddExpenseClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.testTag("add_expense_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("مصروف جديد", "New Expense"), color = colors.onPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (uiState.expenses.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Build,
                        title = tr("لا توجد صيانات أو مصاريف مسجلة", "No Maintenance or Expenses Recorded"),
                        subtitle = tr("سجّل تكاليف الصيانة وفواتير الخدمات لحساب صافي الدخل الفعلي بدقة.", "Log repair costs and utility bills to track accurate net profit."),
                        actionLabel = tr("إضافة صيانة / مصروف", "Add Maintenance / Expense"),
                        onActionClick = onAddExpenseClick
                    )
                }
            } else {
                items(uiState.expenses, key = { "exp_${it.id}" }) { expense ->
                    ExpenseItemCard(
                        expense = expense,
                        currency = currency,
                        onMarkPaid = { onMarkExpensePaid(expense) },
                        onDelete = { onDeleteExpense(expense) }
                    )
                }
            }
        } else {
            // Section 2: Debts List (قائمة المديونية)
            item {
                val totalUnpaidDebt = remember(unpaidDebts) { unpaidDebts.sumOf { it.amount } }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.amberBackground,
                    border = BorderStroke(1.dp, colors.amberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debts_summary_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("إجمالي المديونيات المتبقية", "Total Outstanding Debts"),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.amberText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = Formatters.formatAmount(totalUnpaidDebt, currency),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.error
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.amberBorder)
                        ) {
                            Text(
                                text = if (lang == "en") "${unpaidDebts.size} active" else "${unpaidDebts.size} متبقية",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.amberText,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            if (unpaidDebts.isEmpty() && paidDebts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.RequestQuote,
                        title = tr("لا توجد مديونيات مسجلة", "No Debts Recorded"),
                        subtitle = tr("عند اختيار الدفع الجزئي لأي سند، سيُدرج الفرق المتبقي هنا تلقائياً لمتابعة تحصيله.", "When selecting Partial payment on any receipt, the remaining balance will appear here automatically."),
                        actionLabel = tr("عرض السندات", "View Receipts"),
                        onActionClick = { selectedSection = 0 }
                    )
                }
            } else {
                if (unpaidDebts.isNotEmpty()) {
                    item {
                        Text(
                            text = tr("مديونيات مستحقة للتحصيل", "Active Debts Due"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                    items(unpaidDebts, key = { "debt_${it.id}" }) { debt ->
                        PaymentItemCard(
                            payment = debt,
                            currency = currency,
                            isSelectionMode = isSelectionMode,
                            isSelected = debt.id in selectedIdSet,
                            onToggleSelect = { togglePaymentSelection(debt) },
                            onMarkPaid = { onMarkPaid(debt) },
                            onPreviewReceipt = { receiptPreview = debt },
                            onDelete = { onDeletePayment(debt) },
                            cardTestTag = "debt_card_${debt.id}"
                        )
                    }
                }
                if (paidDebts.isNotEmpty()) {
                    item {
                        Text(
                            text = tr("مديونيات تم سدادها", "Settled Debts"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textMuted
                        )
                    }
                    items(paidDebts, key = { "debt_paid_${it.id}" }) { debt ->
                        PaymentItemCard(
                            payment = debt,
                            currency = currency,
                            isSelectionMode = isSelectionMode,
                            isSelected = false,
                            onToggleSelect = {},
                            onMarkPaid = { onMarkPaid(debt) },
                            onPreviewReceipt = { receiptPreview = debt },
                            onDelete = { onDeletePayment(debt) },
                            cardTestTag = "debt_card_${debt.id}"
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    // Floating Batch Selection Action Bar
    AnimatedVisibility(
        visible = isSelectionMode,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp + bottomClearance)
    ) {
        val selectedTotal = remember(selectedPayments) { selectedPayments.sumOf { it.amount } }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            shadowElevation = 8.dp,
            border = BorderStroke(1.5.dp, colors.primaryAccent),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("batch_payment_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { selectedPaymentIds = emptyList() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("إلغاء التحديد", "Clear Selection"), tint = colors.textMuted)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (lang == "en") "${selectedPayments.size} selected" else "تم تحديد ${selectedPayments.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                    Text(
                        text = Formatters.formatAmount(selectedTotal, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.primaryAccent
                    )
                }
                val visibleUnpaid = if (selectedSection == 2) {
                    unpaidDebts
                } else {
                    filteredPayments.filter { it.statusEnum != PaymentStatus.PAID }
                }
                if (visibleUnpaid.size > selectedPayments.size) {
                    IconButton(
                        onClick = { selectedPaymentIds = visibleUnpaid.map { it.id }.distinct() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_select_all_button")
                    ) {
                        Icon(
                            Icons.Rounded.SelectAll,
                            contentDescription = tr("تحديد الكل", "Select All"),
                            tint = colors.primaryAccent
                        )
                    }
                }
                Button(
                    onClick = { onBatchPay(selectedPayments) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("batch_pay_confirm_button")
                ) {
                    Icon(Icons.Rounded.Payments, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("دفع المحدد", "Pay Selected"),
                        color = colors.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
    }

    receiptPreview?.let { payment ->
        val phone = payment.tenantId?.let { tid -> uiState.tenants.find { it.id == tid }?.primaryPhone } ?: ""
        ReceiptPreviewSheet(
            payment = payment,
            tenantPhone = phone,
            settings = uiState.settings,
            onDismiss = { receiptPreview = null },
            onSharePdf = { viaWa ->
                receiptPreview = null
                onExportSingleReceiptPdf(payment, viaWa)
            }
        )
    }
}

@Composable
private fun FinanceStatTile(
    label: String,
    amount: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = textColor.copy(alpha = 0.85f))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = amount,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExpenseItemCard(
    expense: ExpenseEntity,
    currency: String,
    onMarkPaid: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(expense.categoryEnum.localizedLabel(lang), style = MaterialTheme.typography.labelMedium, color = colors.tertiary)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(expense.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    val target = listOf(expense.propertyNameSnapshot, formatUnitDisplayNumber(expense.unitNumberSnapshot, lang))
                        .filter { it.isNotBlank() }
                        .joinToString(" - ")
                    if (target.isNotBlank()) {
                        Text(target, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatAmount(expense.amount, currency),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.error
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    StatusPill(
                        text = expense.statusEnum.localizedLabel(lang),
                        containerColor = if (expense.statusEnum == ExpenseStatus.PAID) colors.successBg else colors.amberBackground,
                        contentColor = if (expense.statusEnum == ExpenseStatus.PAID) colors.successText else colors.amberText,
                        borderColor = if (expense.statusEnum == ExpenseStatus.PAID) colors.successBorder else colors.amberBorder
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = colors.border)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = listOfNotNull(
                        Formatters.formatDate(expense.dateMillis),
                        expense.vendorName.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (expense.statusEnum != ExpenseStatus.PAID) {
                        TextButton(onClick = onMarkPaid) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("اعتماد السداد", "Mark Paid"), color = colors.primaryAccent, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaymentItemCard(
    payment: PaymentEntity,
    currency: String,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onMarkPaid: () -> Unit,
    onPreviewReceipt: () -> Unit,
    onDelete: () -> Unit,
    cardTestTag: String = "payment_card_${payment.id}"
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val canSelect = payment.statusEnum != PaymentStatus.PAID
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) colors.primaryAccent.copy(alpha = 0.08f) else colors.surface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) colors.primaryAccent else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = {
                    if (isSelectionMode && canSelect) onToggleSelect() else onPreviewReceipt()
                },
                onLongClick = {
                    if (canSelect) onToggleSelect()
                }
            )
            .testTag(cardTestTag)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                if (isSelectionMode && canSelect) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = tr("تحديد السند", "Select receipt"),
                        tint = if (isSelected) colors.primaryAccent else colors.textMuted,
                        modifier = Modifier
                            .padding(end = 10.dp, top = 2.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = payment.receiptNumber,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primaryAccent
                        )
                        Text("•", color = colors.textMuted)
                        Text(
                            text = payment.categoryEnum.localizedLabel(lang),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = payment.tenantNameSnapshot,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    if (payment.unitNumberSnapshot.isNotBlank() || payment.propertyNameSnapshot.isNotBlank()) {
                        val unitText = payment.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                            val formatted = formatUnitDisplayNumber(it, lang)
                            if (lang == "en") "Unit $formatted" else "وحدة $formatted"
                        } ?: ""
                        Text(
                            text = listOf(payment.propertyNameSnapshot, unitText).filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                    if (payment.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = localizeDefaultSystemText(payment.notes, lang),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatAmount(payment.amount, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (payment.categoryEnum == PaymentCategory.DEBT && canSelect) colors.error else colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    PaymentStatusPill(payment.status, payment.statusEnum.localizedLabel(lang))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = colors.border)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (lang == "en") {
                        "Due: ${Formatters.formatDate(payment.dueDateMillis)} • ${payment.methodEnum.localizedLabel(lang)}"
                    } else {
                        "استحقاق: ${Formatters.formatDate(payment.dueDateMillis)} • ${payment.methodEnum.arabicLabel}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canSelect) {
                        TextButton(
                            onClick = onMarkPaid,
                            modifier = Modifier.testTag("payment_mark_paid_button_${payment.id}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (payment.categoryEnum == PaymentCategory.DEBT) {
                                    tr("سداد المديونية", "Pay Debt")
                                } else {
                                    tr("تأكيد السداد", "Mark Paid")
                                },
                                color = colors.primaryAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        TextButton(onClick = onPreviewReceipt) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("السند", "Receipt"), color = colors.primaryAccent)
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف السند", "Delete Receipt"), tint = colors.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReceiptPreviewSheet(
    payment: PaymentEntity,
    tenantPhone: String,
    settings: CompanySettings,
    onDismiss: () -> Unit,
    onSharePdf: (viaWhatsApp: Boolean) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val headerBg = when (settings.receiptTemplateStyle) {
        "MODERN_MINIMAL" -> colors.surface
        "EXECUTIVE_BORDERED" -> colors.heroGradientEnd
        else -> colors.primary
    }
    val headerTextColor = when (settings.receiptTemplateStyle) {
        "MODERN_MINIMAL" -> colors.textPrimary
        "EXECUTIVE_BORDERED" -> colors.onHero
        else -> colors.onPrimary
    }
    val headerSubColor = when (settings.receiptTemplateStyle) {
        "MODERN_MINIMAL" -> colors.textMuted
        "EXECUTIVE_BORDERED" -> colors.onHero.copy(alpha = 0.85f)
        else -> colors.onPrimary.copy(alpha = 0.85f)
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = headerBg,
                border = when (settings.receiptTemplateStyle) {
                    "MODERN_MINIMAL" -> BorderStroke(1.5.dp, colors.primaryAccent)
                    "EXECUTIVE_BORDERED" -> BorderStroke(2.dp, colors.secondaryAccent)
                    else -> null
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.officeName.ifBlank { lLang(lang, "سند قبض مالي", "Payment Receipt") },
                            style = MaterialTheme.typography.titleLarge,
                            color = headerTextColor
                        )
                        if (settings.receiptShowTaxInfo) {
                            if (settings.crNumber.isNotBlank()) {
                                Text(
                                    if (lang == "en") "CR: ${settings.crNumber}" else "س.ت: ${settings.crNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = headerSubColor
                                )
                            }
                            if (settings.vatNumber.isNotBlank()) {
                                Text(
                                    if (lang == "en") "VAT No.: ${settings.vatNumber}" else "الرقم الضريبي: ${settings.vatNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = headerSubColor
                                )
                            }
                        }
                    }
                    val logoFile = remember(settings.receiptShowLogo, settings.logoPath) {
                        if (settings.receiptShowLogo && settings.logoPath.isNotBlank()) {
                            File(settings.logoPath).takeIf { it.exists() }
                        } else null
                    }
                    if (logoFile != null) {
                        AsyncImage(
                            model = logoFile,
                            contentDescription = tr("شعار الشركة", "Company Logo"),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.canvasBg,
                border = BorderStroke(
                    width = if (settings.receiptTemplateStyle == "EXECUTIVE_BORDERED") 2.dp else 1.dp,
                    color = if (settings.receiptTemplateStyle == "EXECUTIVE_BORDERED") colors.primaryAccent else colors.border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReceiptRow(tr("رقم السند", "Receipt No."), payment.receiptNumber)
                    ReceiptRow(tr("اسم المستأجر", "Tenant Name"), payment.tenantNameSnapshot)
                    if (settings.receiptShowTenantPhone && tenantPhone.isNotBlank()) {
                        ReceiptRow(tr("جوال المستأجر", "Tenant Phone"), tenantPhone)
                    }
                    if (settings.receiptShowUnitDetails && (payment.propertyNameSnapshot.isNotBlank() || payment.unitNumberSnapshot.isNotBlank())) {
                        val unitText = payment.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                            val formatted = formatUnitDisplayNumber(it, lang)
                            if (lang == "en") "Unit $formatted" else "وحدة $formatted"
                        } ?: ""
                        ReceiptRow(
                            tr("العقار والوحدة", "Property & Unit"),
                            listOf(payment.propertyNameSnapshot, unitText).filter { it.isNotBlank() }.joinToString(" - ")
                        )
                    }
                    ReceiptRow(tr("البيان / الفئة", "Category"), payment.categoryEnum.localizedLabel(lang))
                    ReceiptRow(tr("المبلغ", "Amount"), Formatters.formatAmount(payment.amount, settings.currencySymbol))
                    ReceiptRow(tr("الحالة", "Status"), payment.statusEnum.localizedLabel(lang))
                    ReceiptRow(tr("طريقة الدفع", "Payment Method"), payment.methodEnum.localizedLabel(lang))
                    ReceiptRow(tr("تاريخ الاستحقاق", "Due Date"), Formatters.formatDate(payment.dueDateMillis))
                    if (payment.paidDateMillis != null) {
                        ReceiptRow(tr("تاريخ السداد", "Paid Date"), Formatters.formatDate(payment.paidDateMillis))
                    }
                    if (settings.receiptShowNotes && payment.notes.isNotBlank()) {
                        ReceiptRow(tr("ملاحظات", "Notes"), localizeDefaultSystemText(payment.notes, lang))
                    }
                }
            }

            if (settings.receiptFooterNote.isNotBlank()) {
                Text(
                    text = localizeDefaultSystemText(settings.receiptFooterNote, lang),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onSharePdf(false) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("مشاركة السند PDF", "Share Receipt PDF"), color = colors.onPrimary)
                }
                OutlinedButton(
                    onClick = { onSharePdf(true) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.primaryAccent),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("إرسال واتساب", "Send WhatsApp"), color = colors.primaryAccent)
                }
            }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    val colors = AppColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        Text(value, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentFormSheet(
    tenants: List<TenantEntity>,
    units: List<UnitEntity>,
    properties: List<PropertyEntity>,
    preselectedTenantId: Long? = null,
    onDismiss: () -> Unit,
    onSave: (PaymentEntity) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val initialTenant = remember(tenants, preselectedTenantId) {
        if (preselectedTenantId != null) tenants.find { it.id == preselectedTenantId }
        else tenants.firstOrNull()
    }
    var selectedTenant by remember { mutableStateOf<TenantEntity?>(initialTenant) }
    var manualTenantName by remember { mutableStateOf(initialTenant?.fullName ?: "") }
    var category by remember { mutableStateOf(PaymentCategory.RENT) }
    var amountText by remember {
        mutableStateOf(initialTenant?.rentAmount?.toInt()?.toString() ?: "")
    }
    var status by remember { mutableStateOf(PaymentStatus.PAID) }
    var method by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var dueDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val manualNameFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            Text(tr("تسجيل سند قبض / دفعة مالية", "Record Receipt / Payment"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

            if (tenants.isNotEmpty()) {
                EmeraldDropdownSelector(
                    label = tr("المستأجر", "Tenant"),
                    selectedText = selectedTenant?.fullName ?: tr("مستأجر خارجي / يدوي", "External / Manual Payer"),
                    options = tenants + listOf<TenantEntity?>(null),
                    optionLabel = { it?.fullName ?: lLang(lang, "إدخال اسم يدوياً", "Enter Name Manually") },
                    onSelect = { chosen ->
                        selectedTenant = chosen
                        if (chosen != null) {
                            manualTenantName = chosen.fullName
                            if (category == PaymentCategory.RENT) {
                                amountText = chosen.rentAmount.toInt().toString()
                            } else if (category == PaymentCategory.BROKERAGE_FEE) {
                                amountText = chosen.brokerageFee.toInt().toString()
                            } else if (category == PaymentCategory.CANCELLATION_FEE) {
                                amountText = chosen.earlyCancellationFee.toInt().toString()
                            }
                        } else {
                            manualTenantName = ""
                        }
                    },
                    leadingIcon = Icons.Rounded.Person
                )
            }

            if (selectedTenant == null) {
                EmeraldTextField(
                    value = manualTenantName,
                    onValueChange = { manualTenantName = it; errorMsg = null },
                    label = tr("اسم الدافع / المستأجر", "Payer / Tenant Name"),
                    placeholder = tr("أدخل الاسم", "Enter name"),
                    required = true,
                    leadingIcon = Icons.Rounded.Person,
                    imeAction = ImeAction.Next,
                    focusRequester = manualNameFocus,
                    nextFocusRequester = amountFocus,
                    testTag = "payment_manual_name_input"
                )
            }

            EmeraldDropdownSelector(
                label = tr("نوع الدفعة / السند", "Payment / Receipt Type"),
                selectedText = category.localizedLabel(lang),
                options = PaymentCategory.entries,
                optionLabel = { it.localizedLabel(lang) },
                onSelect = { newCat ->
                    category = newCat
                    selectedTenant?.let { t ->
                        when (newCat) {
                            PaymentCategory.RENT -> amountText = t.rentAmount.toInt().toString()
                            PaymentCategory.BROKERAGE_FEE -> if (t.brokerageFee > 0) amountText = t.brokerageFee.toInt().toString()
                            PaymentCategory.CANCELLATION_FEE -> if (t.earlyCancellationFee > 0) amountText = t.earlyCancellationFee.toInt().toString()
                            else -> {}
                        }
                    }
                },
                leadingIcon = Icons.Rounded.ReceiptLong
            )

            EmeraldTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = tr("المبلغ", "Amount"),
                placeholder = "2500",
                required = true,
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Payments,
                imeAction = ImeAction.Next,
                focusRequester = amountFocus,
                nextFocusRequester = notesFocus,
                testTag = "payment_amount_input"
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmeraldDropdownSelector(
                    label = tr("حالة السداد", "Payment Status"),
                    selectedText = status.localizedLabel(lang),
                    options = PaymentStatus.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { status = it },
                    modifier = Modifier.weight(1f)
                )
                EmeraldDropdownSelector(
                    label = tr("طريقة الدفع", "Payment Method"),
                    selectedText = method.localizedLabel(lang),
                    options = PaymentMethod.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { method = it },
                    modifier = Modifier.weight(1f)
                )
            }

            DatePickerField(
                label = tr("تاريخ الاستحقاق / السند", "Due / Receipt Date"),
                dateMillis = dueDateMillis,
                onClick = { showDatePicker = true }
            )

            EmeraldTextField(
                value = notes,
                onValueChange = { notes = it },
                label = tr("ملاحظات", "Notes"),
                placeholder = tr("تفاصيل إضافية (اختياري)", "Additional details (optional)"),
                imeAction = ImeAction.Done,
                focusRequester = notesFocus,
                testTag = "payment_notes_input"
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
            }

            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull()
                    val nameSnapshot = selectedTenant?.fullName ?: manualTenantName.trim()
                    if (nameSnapshot.isBlank() || amount == null || amount <= 0.0) {
                        errorMsg = lLang(lang, "يرجى تحديد المستأجر وإدخال مبلغ صحيح", "Please select a tenant and enter a valid amount")
                    } else {
                        val unit = selectedTenant?.unitId?.let { uid -> units.find { it.id == uid } }
                        val prop = (unit?.propertyId ?: selectedTenant?.propertyId)?.let { pid -> properties.find { it.id == pid } }
                        onSave(
                            PaymentEntity(
                                receiptNumber = "",
                                tenantId = selectedTenant?.id,
                                tenantNameSnapshot = nameSnapshot,
                                propertyId = prop?.id,
                                propertyNameSnapshot = prop?.name ?: "",
                                unitId = unit?.id,
                                unitNumberSnapshot = unit?.unitNumber ?: "",
                                category = category.name,
                                amount = amount,
                                dueDateMillis = dueDateMillis,
                                paidDateMillis = if (status == PaymentStatus.PAID) System.currentTimeMillis() else null,
                                status = status.name,
                                paymentMethod = method.name,
                                notes = notes.trim()
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_payment_button")
            ) {
                Text(tr("حفظ السند", "Save Receipt"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
            }
    }

    if (showDatePicker) {
        EmeraldDatePickerDialog(
            title = tr("تاريخ الاستحقاق / السند", "Due / Receipt Date"),
            initialDateMillis = dueDateMillis,
            minYear = 1990,
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedMillis ->
                dueDateMillis = pickedMillis
                val now = System.currentTimeMillis()
                val isPast = NotificationPlanner.startOfDay(pickedMillis) < NotificationPlanner.startOfDay(now) &&
                    RiyadhDate.fromEpochMillis(pickedMillis) < RiyadhDate.fromEpochMillis(now)
                if (status == PaymentStatus.PENDING && isPast) {
                    status = PaymentStatus.OVERDUE
                } else if (status == PaymentStatus.OVERDUE && !isPast) {
                    status = PaymentStatus.PENDING
                }
                showDatePicker = false
            }
        )
    }
}
