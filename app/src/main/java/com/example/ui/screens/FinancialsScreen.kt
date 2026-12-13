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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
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
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.ReceiptProvenance
import com.example.ui.MainUiState
import com.example.ui.components.CompactExpandableNavChip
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
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.receipts.ReceiptTemplatePreviewCard
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizeDefaultSystemText
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.domain.legal.LegalLinkBadgeState
import com.example.domain.legal.LegalLinkLookup
import com.example.domain.payments.PaymentSequenceInfo
import com.example.domain.payments.RiyadhDate
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptContextResolver
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptTemplateType
import com.example.notifications.NotificationPlanner
import com.example.ui.theme.LocalAppLanguage
import java.util.UUID
import com.example.ui.theme.AppColors
import com.example.utils.Formatters
import androidx.compose.material.icons.rounded.Image
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal data class CancelClaimFeedbackSignal(
    val eventId: Long,
    val paymentId: Long,
    val cancelled: Boolean,
    val message: String
)

internal object CancelClaimFeedbackBus {
    private val _events = MutableSharedFlow<CancelClaimFeedbackSignal>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    fun emitSuccess(paymentId: Long) {
        _events.tryEmit(
            CancelClaimFeedbackSignal(
                eventId = System.nanoTime(),
                paymentId = paymentId,
                cancelled = true,
                message = ""
            )
        )
    }

    fun emitFailure(paymentId: Long, message: String) {
        _events.tryEmit(
            CancelClaimFeedbackSignal(
                eventId = System.nanoTime(),
                paymentId = paymentId,
                cancelled = false,
                message = message
            )
        )
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun FinancialsScreen(
    uiState: MainUiState,
    onAddPaymentClick: () -> Unit,
    onAddExpenseClick: () -> Unit,
    onMarkPaid: (PaymentEntity) -> Unit,
    onDeletePayment: (PaymentEntity) -> Unit = {},
    onMarkExpensePaid: (ExpenseEntity) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit,
    onExportPdf: (viaWhatsApp: Boolean) -> Unit = {},
    onExportExcel: (viaWhatsApp: Boolean) -> Unit = {},
    onExportSingleReceiptPdf: (PaymentEntity, Boolean) -> Unit,
    onBatchPay: (List<PaymentEntity>) -> Unit = {},
    isRouteActive: Boolean = true,
    resetTick: Int = 0,
    onExportSingleReceiptImage: ((PaymentEntity, Boolean, ReceiptTemplateType?, DocumentLanguage?) -> Unit)? = null,
    onExportSingleReceiptPdfWithOptions: ((PaymentEntity, Boolean, ReceiptTemplateType?, DocumentLanguage?) -> Unit)? = null,
    onRevertPayment: ((PaymentEntity, String, () -> Unit) -> Unit)? = null,
    referenceTimeMillis: Long? = null,
    onAllocateUnallocatedCollection: ((transactionId: Long, targetInstallmentId: Long) -> Unit)? = null,
    onCancelUnpaidClaim: ((PaymentEntity, String, () -> Unit) -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    var selectedSection by rememberSaveable { mutableStateOf(0) } // 0 = Receipts, 1 = Maintenance & Expenses, 2 = Debts, 3 = Expected Collections, 4 = Unallocated Collections
    var statusFilter by rememberSaveable { mutableStateOf<PaymentStatus?>(null) }
    var categoryFilter by rememberSaveable { mutableStateOf<PaymentCategory?>(null) }
    var receiptPreview by remember { mutableStateOf<PaymentEntity?>(null) }
    var pendingReversalPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var pendingCancelClaimPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var selectedPaymentIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var showTodaysDueDetails by rememberSaveable { mutableStateOf(false) }
    var allocateTargetCollection by remember { mutableStateOf<PaymentCollectionTransactionEntity?>(null) }

    val effectiveNowMillis = rememberCurrentLocalDayMillis(referenceTimeMillis)
    val todaysDueSummary = rememberTodaysDueSummary(uiState, effectiveNowMillis)

    val listState = rememberLazyListState()
    val filterRowScrollState = rememberScrollState()
    val sectionRowScrollState = rememberScrollState()
    var handledResetTick by rememberSaveable { mutableIntStateOf(resetTick) }
    var lastScrolledSection by rememberSaveable { mutableIntStateOf(selectedSection) }

    LaunchedEffect(resetTick) {
        if (resetTick != handledResetTick) {
            handledResetTick = resetTick
            selectedSection = 0
            lastScrolledSection = 0
            statusFilter = null
            categoryFilter = null
            receiptPreview = null
            showTodaysDueDetails = false
            selectedPaymentIds = emptyList()
            filterRowScrollState.animateScrollTo(0)
            sectionRowScrollState.animateScrollTo(0)
            listState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(selectedSection) {
        if (selectedSection != lastScrolledSection) {
            lastScrolledSection = selectedSection
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(uiState.payments, uiState.balanceResolution) {
        val validUnpaidIds = uiState.payments
            .asSequence()
            .filter { uiState.isCollectibleOpenClaim(it) }
            .map { it.id }
            .toHashSet()
        if (selectedPaymentIds.any { it !in validUnpaidIds }) {
            selectedPaymentIds = selectedPaymentIds.filter { it in validUnpaidIds }
        }
    }

    val effectiveRouteActive = LocalRouteActive.current && isRouteActive
    BackHandler(enabled = effectiveRouteActive && selectedPaymentIds.isNotEmpty()) {
        selectedPaymentIds = emptyList()
    }

    val currency = uiState.settings.currencySymbol
    val metrics = uiState.metrics
    val legalLookup = remember(
        uiState.legalActions,
        uiState.scheduledInstallments,
        uiState.payments,
        uiState.paymentCollectionTransactions
    ) {
        LegalLinkLookup(
            legalActions = uiState.legalActions,
            installments = uiState.scheduledInstallments,
            payments = uiState.payments,
            collections = uiState.paymentCollectionTransactions
        )
    }

    val debtPaymentsAll = remember(uiState.payments) {
        uiState.payments.filter { it.categoryEnum == PaymentCategory.DEBT }
    }
    val unpaidDebts = remember(debtPaymentsAll, uiState.balanceResolution) {
        debtPaymentsAll.filter { uiState.isCollectibleOpenClaim(it) }
    }
    val paidDebts = remember(debtPaymentsAll) {
        debtPaymentsAll.filter { it.statusEnum == PaymentStatus.PAID }
    }
    val expectedPendingPayments = remember(uiState.payments, uiState.balanceResolution) {
        uiState.payments
            .filter { uiState.isCollectibleOpenClaim(it) }
            .sortedBy { it.dueDateMillis }
    }
    val unallocatedCollections = remember(uiState.paymentCollectionTransactions) {
        uiState.paymentCollectionTransactions
            .filter { tx ->
                tx.amountHalalas > 0L && (
                    tx.allocationStatus == CollectionAllocationStatus.UNALLOCATED_REVIEW.name ||
                        tx.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name
                    )
            }
            .sortedByDescending { it.collectedAtMillis }
    }
    val activeMonthlyProjection = remember(uiState.tenants) {
        uiState.tenants.filter { it.isActive }.sumOf { tenant ->
            when (tenant.cycleEnum.monthsInterval) {
                1 -> tenant.rentAmount
                3 -> tenant.rentAmount / 3.0
                6 -> tenant.rentAmount / 6.0
                12 -> tenant.rentAmount / 12.0
                else -> tenant.rentAmount / 12.0
            }
        }
    }

    val receiptSectionBase = remember(uiState.payments, categoryFilter, uiState.balanceResolution) {
        uiState.payments.filter { p ->
            val allowDebtVisibility = categoryFilter == PaymentCategory.DEBT ||
                p.categoryEnum != PaymentCategory.DEBT ||
                p.statusEnum == PaymentStatus.PAID
            val allowOpenClaimVisibility = !p.isUnpaidOpen || uiState.isCollectibleOpenClaim(p)
            allowDebtVisibility && allowOpenClaimVisibility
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
    val selectedPayments = remember(uiState.payments, selectedIdSet, uiState.balanceResolution) {
        uiState.payments.filter { it.id in selectedIdSet && uiState.isCollectibleOpenClaim(it) }
    }
    val isSelectionMode = selectedPayments.isNotEmpty()

    fun togglePaymentSelection(payment: PaymentEntity) {
        if (!uiState.isCollectibleOpenClaim(payment)) return
        selectedPaymentIds = if (payment.id in selectedIdSet) {
            selectedPaymentIds.filter { it != payment.id }
        } else if (selectedSection in setOf(0, 2, 3)) {
            selectedPaymentIds + payment.id
        } else {
            selectedPaymentIds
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
                    label = tr("إجمالي النقد المحصل", "Gross Cash Collected"),
                    amount = Formatters.formatAmount(metrics.totalCollected, currency),
                    bgColor = colors.successBg,
                    textColor = colors.successText,
                    valueTestTag = "financials_gross_cash_value",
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("الإيراد التشغيلي المحصل", "Operating Revenue Collected"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            Text(
                                text = Formatters.formatAmount(metrics.operatingRevenueCollected, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.successText,
                                modifier = Modifier.testTag("financials_operating_revenue_value")
                            )
                        }
                        Box(modifier = Modifier.width(1.dp).height(30.dp).background(colors.border))
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(
                                text = tr("غير مخصص / أمانات", "Unallocated / Deposits"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            Text(
                                text = Formatters.formatAmount(
                                    (metrics.totalCollected - metrics.operatingRevenueCollected).coerceAtLeast(0.0),
                                    currency
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.testTag("financials_non_operating_cash_value")
                            )
                        }
                    }
                    HorizontalDivider(color = colors.border)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
        }

        // Section Switcher: Receipts vs Maintenance & Expenses vs Debts vs Expected Collections
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(sectionRowScrollState)
                    .testTag("financials_sections_bar"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactExpandableNavChip(
                    selected = selectedSection == 0,
                    label = if (lang == "en") "Receipts & Payments (${receiptSectionBase.size})" else "السندات والدفعات (${receiptSectionBase.size})",
                    icon = Icons.Rounded.ReceiptLong,
                    onClick = {
                        selectedSection = 0
                        selectedPaymentIds = emptyList()
                    },
                    modifier = Modifier.testTag("tab_receipts")
                )
                CompactExpandableNavChip(
                    selected = selectedSection == 1,
                    label = if (lang == "en") "Maintenance & Expenses (${uiState.expenses.size})" else "الصيانات والمصاريف (${uiState.expenses.size})",
                    icon = Icons.Rounded.Build,
                    onClick = {
                        selectedSection = 1
                        selectedPaymentIds = emptyList()
                    },
                    modifier = Modifier.testTag("tab_expenses")
                )
                CompactExpandableNavChip(
                    selected = selectedSection == 2,
                    label = if (lang == "en") "Debts (${unpaidDebts.size})" else "المديونية (${unpaidDebts.size})",
                    icon = Icons.Rounded.RequestQuote,
                    onClick = {
                        selectedSection = 2
                        selectedPaymentIds = emptyList()
                    },
                    modifier = Modifier.testTag("tab_debts")
                )
                CompactExpandableNavChip(
                    selected = selectedSection == 3,
                    label = tr("المتوقع تحصيله", "Expected Collections"),
                    icon = Icons.Rounded.Schedule,
                    onClick = {
                        selectedSection = 3
                        selectedPaymentIds = emptyList()
                    },
                    modifier = Modifier.testTag("tab_expected_collections")
                )
                CompactExpandableNavChip(
                    selected = selectedSection == 4,
                    label = if (lang == "en") "Unallocated (${unallocatedCollections.size})" else "تحصيلات غير مخصصة (${unallocatedCollections.size})",
                    icon = Icons.Rounded.AccountBalanceWallet,
                    onClick = {
                        selectedSection = 4
                        selectedPaymentIds = emptyList()
                    },
                    modifier = Modifier.testTag("tab_unallocated_collections")
                )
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
                            .horizontalScroll(filterRowScrollState)
                            .testTag("receipts_filter_bar"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isAllSelected = statusFilter == null && categoryFilter == null
                        CompactExpandableNavChip(
                            selected = isAllSelected,
                            label = tr("الكل", "All"),
                            icon = Icons.Rounded.SelectAll,
                            onClick = {
                                statusFilter = null
                                categoryFilter = null
                            },
                            modifier = Modifier.testTag("receipt_filter_all")
                        )
                        PaymentStatus.entries.forEach { st ->
                            val statusIcon = when (st) {
                                PaymentStatus.PAID -> Icons.Rounded.CheckCircle
                                PaymentStatus.PENDING -> Icons.Rounded.Schedule
                                PaymentStatus.OVERDUE -> Icons.Rounded.WarningAmber
                                PaymentStatus.REVERSED -> Icons.AutoMirrored.Rounded.Undo
                            }
                            CompactExpandableNavChip(
                                selected = statusFilter == st,
                                label = st.localizedLabel(lang),
                                icon = statusIcon,
                                onClick = { statusFilter = if (statusFilter == st) null else st },
                                modifier = Modifier.testTag("receipt_filter_status_${st.name}")
                            )
                        }
                        PaymentCategory.entries.forEach { cat ->
                            val categoryIcon = when (cat) {
                                PaymentCategory.RENT -> Icons.Rounded.Home
                                PaymentCategory.ADVANCE -> Icons.Rounded.Payments
                                PaymentCategory.SECURITY_DEPOSIT -> Icons.Rounded.Shield
                                PaymentCategory.BROKERAGE_FEE -> Icons.Rounded.Handshake
                                PaymentCategory.CANCELLATION_FEE -> Icons.Rounded.Cancel
                                PaymentCategory.DEBT -> Icons.Rounded.RequestQuote
                                PaymentCategory.OTHER_FEE -> Icons.Rounded.Tune
                            }
                            CompactExpandableNavChip(
                                selected = categoryFilter == cat,
                                label = cat.localizedLabel(lang),
                                icon = categoryIcon,
                                onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                                selectedContainerColor = colors.heroGradientEnd,
                                selectedContentColor = colors.onHero,
                                unselectedContainerColor = colors.surface,
                                modifier = Modifier.testTag("receipt_filter_category_${cat.name}")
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
                if (filteredPayments.any { uiState.isCollectibleOpenClaim(it) } && !isSelectionMode) {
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
                    val classification = uiState.paymentSequenceResolution.classificationForPayment(payment)
                    val seqInfo = if (classification.isContractInstallment) {
                        uiState.paymentSequenceResolution.sequenceForPayment(payment.id)
                    } else null
                    val instCode = seqInfo?.displayBadgeLabel(lang)
                        ?: if (classification.isContractInstallment) {
                            val idx = payment.installmentCode.trim().split("/").getOrNull(1)?.toIntOrNull()
                            if (idx != null && idx > 0) {
                                if (lang == "en") "Payment #$idx" else "دفعة رقم $idx"
                            } else ""
                        } else ""
                    PaymentItemCard(
                        payment = payment,
                        currency = currency,
                        displayAmount = uiState.resolvedClaimAmount(payment),
                        canCollect = uiState.isCollectibleOpenClaim(payment),
                        installmentCode = instCode,
                        legalLinkState = legalLookup.stateForPayment(payment.id),
                        isSelectionMode = isSelectionMode,
                        isSelected = payment.id in selectedIdSet,
                        onToggleSelect = { togglePaymentSelection(payment) },
                        onMarkPaid = { onMarkPaid(payment) },
                        onPreviewReceipt = { receiptPreview = payment },
                        onDelete = { pendingReversalPayment = payment },
                        onCancelClaim = if (onCancelUnpaidClaim != null) ({ pendingCancelClaimPayment = payment }) else null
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
        } else if (selectedSection == 2) {
            // Section 2: Debts List (قائمة المديونية)
            item {
                val totalUnpaidDebt = remember(unpaidDebts, uiState.balanceResolution) {
                    unpaidDebts.sumOf { uiState.resolvedClaimAmount(it) }
                }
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
                        subtitle = tr("المتبقي من الدفعات الجزئية يظل على القسط الأصلي، بينما تظهر هنا أي مديونيات مسجلة يدوياً أو مرحلة.", "Remaining balances from partial payments stay on the original installment, while manually recorded or carried debts appear here."),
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
                        val classification = uiState.paymentSequenceResolution.classificationForPayment(debt)
                        val seqInfo = if (classification.isContractInstallment) {
                            uiState.paymentSequenceResolution.sequenceForPayment(debt.id)
                        } else null
                        val instCode = seqInfo?.displayBadgeLabel(lang)
                            ?: if (classification.isContractInstallment) {
                                val idx = debt.installmentCode.trim().split("/").getOrNull(1)?.toIntOrNull()
                                if (idx != null && idx > 0) {
                                    if (lang == "en") "Payment #$idx" else "دفعة رقم $idx"
                                } else ""
                            } else ""
                        PaymentItemCard(
                            payment = debt,
                            currency = currency,
                            displayAmount = uiState.resolvedClaimAmount(debt),
                            canCollect = uiState.isCollectibleOpenClaim(debt),
                            installmentCode = instCode,
                            legalLinkState = legalLookup.stateForPayment(debt.id),
                            isSelectionMode = isSelectionMode,
                            isSelected = debt.id in selectedIdSet,
                            onToggleSelect = { togglePaymentSelection(debt) },
                            onMarkPaid = { onMarkPaid(debt) },
                            onPreviewReceipt = { receiptPreview = debt },
                            onDelete = { pendingReversalPayment = debt },
                            onCancelClaim = if (onCancelUnpaidClaim != null) ({ pendingCancelClaimPayment = debt }) else null,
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
                        val classification = uiState.paymentSequenceResolution.classificationForPayment(debt)
                        val seqInfo = if (classification.isContractInstallment) {
                            uiState.paymentSequenceResolution.sequenceForPayment(debt.id)
                        } else null
                        val instCode = seqInfo?.displayBadgeLabel(lang)
                            ?: if (classification.isContractInstallment) {
                                val idx = debt.installmentCode.trim().split("/").getOrNull(1)?.toIntOrNull()
                                if (idx != null && idx > 0) {
                                    if (lang == "en") "Payment #$idx" else "دفعة رقم $idx"
                                } else ""
                            } else ""
                        PaymentItemCard(
                            payment = debt,
                            currency = currency,
                            displayAmount = uiState.resolvedClaimAmount(debt),
                            canCollect = uiState.isCollectibleOpenClaim(debt),
                            installmentCode = instCode,
                            legalLinkState = legalLookup.stateForPayment(debt.id),
                            isSelectionMode = isSelectionMode,
                            isSelected = debt.id in selectedIdSet,
                            onToggleSelect = { togglePaymentSelection(debt) },
                            onMarkPaid = { onMarkPaid(debt) },
                            onPreviewReceipt = { receiptPreview = debt },
                            onDelete = { pendingReversalPayment = debt },
                            onCancelClaim = if (onCancelUnpaidClaim != null) ({ pendingCancelClaimPayment = debt }) else null,
                            cardTestTag = "debt_card_${debt.id}"
                        )
                    }
                }
            }
        } else if (selectedSection == 3) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expected_collections_summary_card")
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            tr("إجمالي المتوقع تحصيله حالياً", "Total Expected Collections"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onPrimary.copy(alpha = 0.9f)
                        )
                        Text(
                            Formatters.formatAmount(metrics.expectedTotalCollections, currency),
                            style = MaterialTheme.typography.displayMedium,
                            color = colors.onPrimary
                        )
                        HorizontalDivider(color = colors.onPrimary.copy(alpha = 0.2f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    tr("المتأخرات المستحقة", "Overdue Balance"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onPrimary.copy(alpha = 0.8f)
                                )
                                Text(
                                    Formatters.formatAmount(metrics.totalOverdue, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onPrimary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    tr("التقدير الشهري للعقود النشطة", "Monthly Active Lease Est."),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onPrimary.copy(alpha = 0.8f)
                                )
                                Text(
                                    Formatters.formatAmount(activeMonthlyProjection, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onPrimary
                                )
                            }
                        }
                    }
                }
            }

            item {
                TodaysDueExpectedItemCard(
                    summary = todaysDueSummary,
                    currency = currency,
                    onClick = { showTodaysDueDetails = true }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (lang == "en") {
                            "Scheduled & Due Payments (${expectedPendingPayments.size})"
                        } else {
                            "الدفعات المجدولة والمستحقة (${expectedPendingPayments.size})"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            }

            if (expectedPendingPayments.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Schedule,
                        title = tr("لا توجد مطالبات معلقة أو متأخرة", "No Pending or Overdue Claims"),
                        subtitle = tr("جميع السندات المجدولة تم تحصيلها بالكامل.", "All scheduled receipts have been collected in full."),
                        actionLabel = tr("إصدار سند مطالبة", "Issue Claim Receipt"),
                        onActionClick = onAddPaymentClick
                    )
                }
            } else {
                items(expectedPendingPayments, key = { "expected_${it.id}" }) { payment ->
                    val classification = uiState.paymentSequenceResolution.classificationForPayment(payment)
                    val seqInfo = if (classification.isContractInstallment) {
                        uiState.paymentSequenceResolution.sequenceForPayment(payment.id)
                    } else null
                    val instCode = seqInfo?.displayBadgeLabel(lang)
                        ?: if (classification.isContractInstallment) {
                            val idx = payment.installmentCode.trim().split("/").getOrNull(1)?.toIntOrNull()
                            if (idx != null && idx > 0) {
                                if (lang == "en") "Payment #$idx" else "دفعة رقم $idx"
                            } else ""
                        } else ""
                    PaymentItemCard(
                        payment = payment,
                        currency = currency,
                        displayAmount = uiState.resolvedClaimAmount(payment),
                        canCollect = uiState.isCollectibleOpenClaim(payment),
                        installmentCode = instCode,
                        legalLinkState = legalLookup.stateForPayment(payment.id),
                        isSelectionMode = isSelectionMode,
                        isSelected = payment.id in selectedIdSet,
                        onToggleSelect = { togglePaymentSelection(payment) },
                        onMarkPaid = { onMarkPaid(payment) },
                        onPreviewReceipt = { receiptPreview = payment },
                        onDelete = { pendingReversalPayment = payment },
                        cardTestTag = "expected_payment_card_${payment.id}"
                    )
                }
            }
        } else if (selectedSection == 4) {
            // Section 4: Unallocated Collections (UNALLOCATED_REVIEW & UNALLOCATED_HISTORICAL)
            item {
                val historicalTotal = remember(unallocatedCollections) {
                    MoneyHalala.toDisplayDouble(
                        unallocatedCollections
                            .filter { it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name }
                            .sumOf { it.amountHalalas }
                    )
                }
                val reviewTotal = remember(unallocatedCollections) {
                    MoneyHalala.toDisplayDouble(
                        unallocatedCollections
                            .filter { it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_REVIEW.name }
                            .sumOf { it.amountHalalas }
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.amberBackground,
                    border = BorderStroke(1.dp, colors.amberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unallocated_collections_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tr("تحصيلات غير مخصصة", "Unallocated Collections"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.amberText
                        )
                        Text(
                            text = tr(
                                "التحصيلات التاريخية تدخل ضمن إجمالي النقد المحصل دون تخصيص تلقائي للأقساط. يمكنك التخصيص يدوياً لقسط مؤكد عند الحاجة.",
                                "Historical collections remain in Gross Cash Collected without auto-allocation. You may manually allocate any item to a confirmed installment."
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.amberText.copy(alpha = 0.9f)
                        )
                        HorizontalDivider(color = colors.amberBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    tr("تاريخية (ضمن إجمالي النقد)", "Historical (In Gross Cash)"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    Formatters.formatAmount(historicalTotal, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    tr("للمراجعة المالية", "Pending Allocation Review"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    Formatters.formatAmount(reviewTotal, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.amberText
                                )
                            }
                        }
                    }
                }
            }

            if (unallocatedCollections.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = tr("لا توجد تحصيلات غير مخصصة", "No Unallocated Collections"),
                        subtitle = tr("جميع التحصيلات الحالية مخصصة على أقساطها المعتمدة.", "All current collection transactions are allocated to confirmed installments."),
                        actionLabel = tr("عرض السندات", "View Receipts"),
                        onActionClick = { selectedSection = 0 }
                    )
                }
            } else {
                items(unallocatedCollections, key = { "unalloc_${it.id}_${it.transactionKey}" }) { tx ->
                    val isHistorical = tx.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name
                    val statusBadgeText = if (isHistorical) {
                        tr("تحصيل تاريخي غير مخصص", "Unallocated Historical")
                    } else {
                        tr("للمراجعة والتخصيص", "Unallocated Review")
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unallocated_collection_card_${tx.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = tx.receiptNumber.ifBlank { tx.internalReferenceCode.ifBlank { "#${tx.id}" } },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.primaryAccent
                                        )
                                        StatusPill(
                                            text = statusBadgeText,
                                            containerColor = if (isHistorical) colors.surfaceSubtle else colors.amberBackground,
                                            contentColor = if (isHistorical) colors.textPrimary else colors.amberText,
                                            borderColor = if (isHistorical) colors.border else colors.amberBorder
                                        )
                                    }
                                    Text(
                                        text = tx.tenantNameSnapshot.ifBlank { tr("تحصيل غير مرتبط بمستأجر", "Unlinked Collection") },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    val propUnit = listOf(
                                        tx.propertyNameSnapshot,
                                        tx.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                                            val formatted = formatUnitDisplayNumber(it, lang)
                                            if (lang == "en") "Unit $formatted" else "وحدة $formatted"
                                        }
                                    ).filter { !it.isNullOrBlank() }.joinToString(" • ")
                                    if (propUnit.isNotBlank()) {
                                        Text(propUnit, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = Formatters.formatAmount(MoneyHalala.toDisplayDouble(tx.amountHalalas), currency),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.primaryAccent
                                    )
                                    Text(
                                        text = Formatters.formatDate(tx.collectedAtMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            if (tx.notes.isNotBlank()) {
                                Text(
                                    text = localizeDefaultSystemText(tx.notes, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (onAllocateUnallocatedCollection != null) {
                                HorizontalDivider(color = colors.border)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(
                                        onClick = { allocateTargetCollection = tx },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.primaryAccent),
                                        modifier = Modifier.testTag("allocate_unallocated_button_${tx.id}")
                                    ) {
                                        Icon(Icons.Rounded.Payments, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tr("تخصيص لقسط", "Allocate to Installment"), color = colors.primaryAccent)
                                    }
                                }
                            }
                        }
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
        val selectedTotal = remember(selectedPayments, uiState.balanceResolution) {
            selectedPayments.sumOf { uiState.resolvedClaimAmount(it) }
        }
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
                val visibleUnpaid = when (selectedSection) {
                    2 -> unpaidDebts
                    3 -> expectedPendingPayments
                    else -> filteredPayments.filter { uiState.isCollectibleOpenClaim(it) }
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
        val ctx = ReceiptContextResolver.resolve(
            payment = payment,
            tenants = uiState.tenants,
            properties = uiState.properties,
            units = uiState.units,
            payments = uiState.payments,
            scheduledInstallments = uiState.scheduledInstallments,
            sequenceResolution = uiState.paymentSequenceResolution,
            userAccounts = uiState.userAccounts,
            ownerName = uiState.settings.ownerName,
            paymentCollections = uiState.paymentCollectionTransactions,
            balanceResolution = uiState.balanceResolution
        )
        ReceiptPreviewSheet(
            payment = payment,
            tenantPhone = ctx.tenantPhone,
            settings = uiState.settings,
            tenant = ctx.tenant,
            property = ctx.property,
            unit = ctx.unit,
            linkedUnits = ctx.linkedUnits,
            sequenceInfo = ctx.sequenceInfo,
            linkedInstallment = ctx.linkedInstallment,
            remainingBalanceAmount = ctx.remainingBalanceAmount,
            activeEmployeeName = ctx.activeEmployeeName,
            onDismiss = { receiptPreview = null },
            onSharePdf = { viaWa, tpl, docLang ->
                receiptPreview = null
                if (onExportSingleReceiptPdfWithOptions != null) {
                    onExportSingleReceiptPdfWithOptions(payment, viaWa, tpl, docLang)
                } else {
                    onExportSingleReceiptPdf(payment, viaWa)
                }
            },
            onShareImage = if (onExportSingleReceiptImage != null) {
                { viaWa, tpl, docLang ->
                    receiptPreview = null
                    onExportSingleReceiptImage(payment, viaWa, tpl, docLang)
                }
            } else null
        )
    }

    pendingReversalPayment?.let { targetPayment ->
        PaymentReversalSheet(
            payment = targetPayment,
            currency = currency,
            onDismiss = { pendingReversalPayment = null },
            onConfirmReversal = { pay, reason, onComplete ->
                if (onRevertPayment != null) {
                    onRevertPayment(pay, reason, onComplete)
                } else {
                    PaymentReversalFeedbackBus.emitFailure(
                        pay.id,
                        if (lang == "en") {
                            "Reversal handler is unavailable; physical deletion is disabled."
                        } else {
                            "مسار التراجع غير متاح؛ تم إيقاف الحذف الفيزيائي للسندات."
                        }
                    )
                }
            }
        )
    }

    pendingCancelClaimPayment?.let { targetClaim ->
        var cancelReason by remember(targetClaim.id) { mutableStateOf("") }
        var cancelError by remember(targetClaim.id) { mutableStateOf<String?>(null) }
        var isSubmittingCancel by remember(targetClaim.id) { mutableStateOf(false) }
        val blankErr = tr("يرجى إدخال سبب إلغاء المطالبة.", "Please enter a cancellation reason.")
        val unavailableErr = tr("إجراء الإلغاء غير متاح حالياً.", "Cancellation handler unavailable.")
        val genericCancelErr = tr(
            "تعذر إلغاء المطالبة. يرجى التحقق من حالة المطالبة والمحاولة مرة أخرى.",
            "Could not cancel claim. Please check the claim status and try again."
        )

        LaunchedEffect(targetClaim.id) {
            CancelClaimFeedbackBus.events.collect { signal ->
                if (signal.paymentId == targetClaim.id) {
                    isSubmittingCancel = false
                    if (signal.cancelled) {
                        pendingCancelClaimPayment = null
                    } else {
                        cancelError = signal.message.ifBlank { genericCancelErr }
                    }
                }
            }
        }

        AlertDialog(
            onDismissRequest = { if (!isSubmittingCancel) pendingCancelClaimPayment = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp),
            containerColor = colors.surface,
            title = {
                Text(
                    text = tr("إلغاء مطالبة غير مسددة", "Cancel Unpaid Claim"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("cancel_unpaid_claim_dialog"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = tr(
                            "سيتم إلغاء هذه المطالبة غير المسددة والقسط غير المحصل المرتبط بها مع توثيق السبب في سجل المراجعة.",
                            "This will cancel this unpaid claim and its uncollected installment while logging the reason in the audit trail."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    Text(
                        text = "${targetClaim.tenantNameSnapshot} • ${Formatters.formatAmount(targetClaim.amount, currency)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    EmeraldTextField(
                        value = cancelReason,
                        onValueChange = {
                            cancelReason = it
                            cancelError = null
                        },
                        label = tr("سبب الإلغاء *", "Cancellation Reason *"),
                        placeholder = tr("مثال: تعديل العقد أو مطالبة مكررة", "e.g. Contract update or duplicate claim"),
                        required = true,
                        readOnly = isSubmittingCancel,
                        imeAction = ImeAction.Done,
                        testTag = "cancel_unpaid_claim_reason_input"
                    )
                    if (cancelError != null) {
                        Text(
                            text = cancelError!!,
                            color = colors.error,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.testTag("cancel_unpaid_claim_error")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSubmittingCancel) return@Button
                        val trimmed = cancelReason.trim()
                        if (trimmed.isBlank()) {
                            cancelError = blankErr
                            return@Button
                        }
                        val handler = onCancelUnpaidClaim
                        if (handler == null) {
                            cancelError = unavailableErr
                            return@Button
                        }
                        cancelError = null
                        isSubmittingCancel = true
                        try {
                            handler(targetClaim, trimmed) {
                                isSubmittingCancel = false
                                pendingCancelClaimPayment = null
                            }
                        } catch (t: Throwable) {
                            isSubmittingCancel = false
                            cancelError = t.message?.takeIf { it.isNotBlank() } ?: genericCancelErr
                        }
                    },
                    enabled = !isSubmittingCancel,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error),
                    modifier = Modifier.testTag("cancel_unpaid_claim_confirm_button")
                ) {
                    if (isSubmittingCancel) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(16.dp)
                                .testTag("cancel_unpaid_claim_loading"),
                            strokeWidth = 2.dp,
                            color = colors.onError
                        )
                    } else {
                        Text(tr("تأكيد الإلغاء", "Confirm Cancel"), color = colors.onError)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isSubmittingCancel) pendingCancelClaimPayment = null },
                    enabled = !isSubmittingCancel,
                    modifier = Modifier.testTag("cancel_unpaid_claim_dismiss_button")
                ) {
                    Text(tr("تراجع", "Back"), color = colors.textMuted)
                }
            }
        )
    }

    if (showTodaysDueDetails) {
        TodaysDueDetailsSheet(
            summary = todaysDueSummary,
            currency = currency,
            onDismiss = { showTodaysDueDetails = false },
            onCollectItem = { item ->
                showTodaysDueDetails = false
                onMarkPaid(item.actionPayment)
            }
        )
    }

    allocateTargetCollection?.let { targetTx ->
        val effectiveBalanceResolution = remember(
            uiState.balanceResolution,
            uiState.scheduledInstallments,
            uiState.payments,
            uiState.paymentCollectionTransactions
        ) {
            uiState.balanceResolution ?: PaymentClaimBalanceResolver.resolve(
                installments = uiState.scheduledInstallments,
                payments = uiState.payments,
                transactions = uiState.paymentCollectionTransactions
            )
        }
        val candidateInstallments = remember(
            uiState.scheduledInstallments,
            effectiveBalanceResolution,
            targetTx.tenantId
        ) {
            val confirmedOpen = uiState.scheduledInstallments.mapNotNull { inst ->
                val ib = effectiveBalanceResolution.installmentBalanceFor(inst.id)
                val isCancelled = ib?.isCancelled ?: (inst.status == InstallmentStatus.CANCELLED.name)
                val isPendingReview = ib?.isPendingReview
                    ?: (inst.approvalState != InstallmentApprovalState.CONFIRMED.name)
                val remainingHalalas = ib?.remainingHalalas
                    ?: (inst.expectedHalalas - inst.collectedHalalas).coerceAtLeast(0L)
                if (!isCancelled && !isPendingReview && remainingHalalas > 0L) {
                    inst to remainingHalalas
                } else {
                    null
                }
            }
            val matchingTenant = if (targetTx.tenantId != null) {
                confirmedOpen.filter { it.first.tenantId == targetTx.tenantId }
            } else {
                emptyList()
            }
            (if (matchingTenant.isNotEmpty()) matchingTenant else confirmedOpen)
                .sortedBy { it.first.dueDateMillis }
        }
        AlertDialog(
            onDismissRequest = { allocateTargetCollection = null },
            containerColor = colors.surface,
            title = {
                Text(
                    tr("تخصيص التحصيل لقسط", "Allocate Collection to Installment"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = tr(
                            "اختر القسط المؤكد لتخصيص ${Formatters.formatAmount(MoneyHalala.toDisplayDouble(targetTx.amountHalalas), currency)} يدوياً:",
                            "Select a confirmed installment to manually allocate ${Formatters.formatAmount(MoneyHalala.toDisplayDouble(targetTx.amountHalalas), currency)}:"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    if (candidateInstallments.isEmpty()) {
                        Text(
                            text = tr(
                                "لا توجد أقساط مؤكدة مفتوحة برصيد متبقٍ لتخصيصها.",
                                "No open confirmed installments with remaining balance are available."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.error
                        )
                    } else {
                        candidateInstallments.take(12).forEach { (inst, remainingHalalas) ->
                            val remainingAmt = MoneyHalala.toDisplayDouble(remainingHalalas)
                            val exceedsRemaining = targetTx.amountHalalas > remainingHalalas &&
                                !targetTx.isApprovedOverpaymentAdjustment
                            val canAllocate = !exceedsRemaining
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (canAllocate) colors.canvasBg else colors.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (canAllocate) colors.border else colors.error.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = canAllocate) {
                                        if (canAllocate) {
                                            onAllocateUnallocatedCollection?.invoke(targetTx.id, inst.id)
                                            allocateTargetCollection = null
                                        }
                                    }
                                    .testTag("allocate_target_installment_${inst.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = inst.title.ifBlank { inst.installmentKey },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (canAllocate) colors.textPrimary else colors.textMuted
                                        )
                                        Text(
                                            text = "${inst.tenantNameSnapshot} • ${Formatters.formatDate(inst.dueDateMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                        if (exceedsRemaining) {
                                            Text(
                                                text = tr(
                                                    "مبلغ السند يتجاوز المتبقي من القسط",
                                                    "Voucher exceeds remaining installment balance"
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.error
                                            )
                                        }
                                    }
                                    Text(
                                        text = Formatters.formatAmount(remainingAmt, currency),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (canAllocate) colors.primaryAccent else colors.error
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { allocateTargetCollection = null }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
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
    modifier: Modifier = Modifier,
    valueTestTag: String? = null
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
                overflow = TextOverflow.Ellipsis,
                modifier = if (valueTestTag != null) Modifier.testTag(valueTestTag) else Modifier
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
    displayAmount: Double = payment.amount,
    canCollect: Boolean = payment.isUnpaidOpen,
    installmentCode: String = "",
    legalLinkState: LegalLinkBadgeState = LegalLinkBadgeState.NONE,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onMarkPaid: () -> Unit,
    onPreviewReceipt: () -> Unit,
    onDelete: () -> Unit,
    onCancelClaim: (() -> Unit)? = null,
    cardTestTag: String = "payment_card_${payment.id}"
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val canSelect = canCollect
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        if (installmentCode.isNotBlank()) {
                            StatusPill(
                                text = installmentCode,
                                containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                contentColor = colors.primaryAccent,
                                modifier = Modifier.testTag("payment_installment_code_${payment.id}")
                            )
                        }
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
                        text = Formatters.formatAmount(displayAmount, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (payment.categoryEnum == PaymentCategory.DEBT && canSelect) colors.error else colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    PaymentStatusPill(payment.status, payment.statusEnum.localizedLabel(lang))
                    if (legalLinkState != LegalLinkBadgeState.NONE) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LegalLinkStatusBadge(
                            state = legalLinkState,
                            modifier = Modifier.testTag("payment_legal_link_badge_${payment.id}")
                        )
                    }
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
                    if (payment.statusEnum == PaymentStatus.PAID) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("payment_revert_button_${payment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = tr("تراجع / استرداد السند", "Reverse / Refund Receipt"),
                                tint = colors.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else if (payment.isUnpaidOpen && onCancelClaim != null) {
                        IconButton(
                            onClick = onCancelClaim,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("payment_cancel_claim_button_${payment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cancel,
                                contentDescription = tr("إلغاء المطالبة غير المسددة", "Cancel Unpaid Claim"),
                                tint = colors.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReceiptPreviewSheet(
    payment: PaymentEntity,
    tenantPhone: String,
    settings: CompanySettings,
    tenant: TenantEntity? = null,
    property: PropertyEntity? = null,
    unit: UnitEntity? = null,
    linkedUnits: List<UnitEntity> = emptyList(),
    sequenceInfo: PaymentSequenceInfo? = null,
    linkedInstallment: com.example.data.local.ScheduledInstallmentEntity? = null,
    remainingBalanceAmount: Double = 0.0,
    activeEmployeeName: String = "",
    onDismiss: () -> Unit,
    onSharePdf: (viaWhatsApp: Boolean, template: ReceiptTemplateType, docLang: DocumentLanguage) -> Unit,
    onShareImage: ((viaWhatsApp: Boolean, template: ReceiptTemplateType, docLang: DocumentLanguage) -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val selectedTemplate = remember(settings.receiptTemplateStyle) {
        ReceiptTemplateType.resolve(settings.receiptTemplateStyle)
    }
    val selectedDocLang = remember(settings.receiptDocumentLanguage, settings.languageCode) {
        DocumentLanguage.fromSetting(settings.receiptDocumentLanguage, settings.languageCode)
    }

    val effectiveTenant = remember(tenant, tenantPhone, payment) {
        tenant ?: if (tenantPhone.isNotBlank()) {
            TenantEntity(
                id = payment.tenantId ?: 0L,
                fullName = payment.tenantNameSnapshot,
                primaryPhone = tenantPhone,
                leaseStartMillis = 0L,
                leaseEndMillis = 0L,
                rentAmount = 0.0
            )
        } else null
    }
    val previewData = remember(
        payment,
        settings,
        sequenceInfo,
        effectiveTenant,
        property,
        unit,
        linkedUnits,
        linkedInstallment,
        remainingBalanceAmount,
        activeEmployeeName,
        selectedTemplate,
        selectedDocLang
    ) {
        ReceiptDocumentBuilder.build(
            payment = payment,
            settings = settings,
            sequenceInfo = sequenceInfo,
            tenant = effectiveTenant,
            property = property,
            unit = unit,
            linkedUnits = linkedUnits,
            linkedInstallment = linkedInstallment,
            remainingBalanceAmount = remainingBalanceAmount,
            activeEmployeeName = activeEmployeeName,
            templateOverride = selectedTemplate,
            languageOverride = selectedDocLang
        )
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ReceiptTemplatePreviewCard(data = previewData, modifier = Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { onSharePdf(false, selectedTemplate, selectedDocLang) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("receipt_preview_share_pdf_button")
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("مشاركة السند PDF", "Share Receipt PDF"), color = colors.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { onSharePdf(true, selectedTemplate, selectedDocLang) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.primaryAccent),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("إرسال واتساب", "Send WhatsApp"), color = colors.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (onShareImage != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onShareImage(false, selectedTemplate, selectedDocLang) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("تصدير كصورة PNG", "Export PNG Image"), color = colors.textPrimary, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onShareImage(true, selectedTemplate, selectedDocLang) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    WhatsAppIcon(contentDescription = null, tint = colors.secondaryAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("صورة واتساب", "WhatsApp Image"), color = colors.textPrimary, maxLines = 1)
                }
            }
        }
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
    onSave: (PaymentEntity) -> Unit,
    isSaving: Boolean = false,
    saveErrorEvent: Pair<Long, String>? = null,
    hasScheduleForSelectedTenant: ((Long) -> Boolean)? = null,
    saveSuccessEvent: Long? = null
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
    var advanceAsRentCredit by remember(initialTenant?.id) { mutableStateOf(initialTenant != null) }
    var amountText by remember {
        mutableStateOf(initialTenant?.rentAmount?.toInt()?.toString() ?: "")
    }
    var status by remember { mutableStateOf(PaymentStatus.PAID) }
    var method by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var dueDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submissionSourceKey by remember { mutableStateOf(UUID.randomUUID().toString()) }
    val manualNameFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    LaunchedEffect(saveErrorEvent) {
        saveErrorEvent?.let { (_, msg) ->
            errorMsg = msg
        }
    }

    LaunchedEffect(saveSuccessEvent) {
        if (saveSuccessEvent != null) {
            submissionSourceKey = UUID.randomUUID().toString()
        }
    }

    EmeraldFormBottomSheet(
        onDismiss = {
            submissionSourceKey = UUID.randomUUID().toString()
            onDismiss()
        },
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
                        errorMsg = null
                        if (chosen != null) {
                            manualTenantName = chosen.fullName
                            advanceAsRentCredit = true
                            if (category == PaymentCategory.RENT) {
                                amountText = chosen.rentAmount.toInt().toString()
                            } else if (category == PaymentCategory.BROKERAGE_FEE) {
                                amountText = chosen.brokerageFee.toInt().toString()
                            } else if (category == PaymentCategory.SECURITY_DEPOSIT) {
                                if (chosen.securityDeposit > 0) amountText = chosen.securityDeposit.toInt().toString()
                            } else if (category == PaymentCategory.CANCELLATION_FEE) {
                                amountText = chosen.earlyCancellationFee.toInt().toString()
                            }
                        } else {
                            manualTenantName = ""
                            advanceAsRentCredit = false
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
                    errorMsg = null
                    selectedTenant?.let { t ->
                        when (newCat) {
                            PaymentCategory.RENT -> amountText = t.rentAmount.toInt().toString()
                            PaymentCategory.ADVANCE -> advanceAsRentCredit = true
                            PaymentCategory.BROKERAGE_FEE -> if (t.brokerageFee > 0) amountText = t.brokerageFee.toInt().toString()
                            PaymentCategory.SECURITY_DEPOSIT -> if (t.securityDeposit > 0) amountText = t.securityDeposit.toInt().toString()
                            PaymentCategory.CANCELLATION_FEE -> if (t.earlyCancellationFee > 0) amountText = t.earlyCancellationFee.toInt().toString()
                            else -> {}
                        }
                    }
                    if (newCat == PaymentCategory.ADVANCE && selectedTenant == null) {
                        advanceAsRentCredit = false
                    }
                },
                leadingIcon = Icons.Rounded.ReceiptLong,
                testTag = "payment_category_selector"
            )

            if (category == PaymentCategory.ADVANCE) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tr("تصنيف الدفعة المقدمة", "Advance Classification"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textMuted
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val rentSelected = advanceAsRentCredit
                        Surface(
                            onClick = {
                                advanceAsRentCredit = true
                                errorMsg = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (rentSelected) colors.primary.copy(alpha = 0.12f) else colors.surface,
                            border = BorderStroke(1.dp, if (rentSelected) colors.primary else colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("payment_advance_purpose_rent_credit")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = tr("دفعة مقدمة للإيجار", "Contract Rent Advance"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (rentSelected) colors.primary else colors.textPrimary,
                                    fontWeight = if (rentSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 2
                                )
                            }
                        }
                        val additionalSelected = !advanceAsRentCredit
                        Surface(
                            onClick = {
                                advanceAsRentCredit = false
                                errorMsg = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (additionalSelected) colors.primary.copy(alpha = 0.12f) else colors.surface,
                            border = BorderStroke(1.dp, if (additionalSelected) colors.primary else colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("payment_advance_purpose_additional")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = tr("عربون / مبلغ إضافي خارج الإيجار", "Earnest / Additional Non-Rent"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (additionalSelected) colors.primary else colors.textPrimary,
                                    fontWeight = if (additionalSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            val currentTenantId = selectedTenant?.id
            val tenantHasSchedule = when {
                currentTenantId == null -> false
                hasScheduleForSelectedTenant != null -> hasScheduleForSelectedTenant(currentTenantId)
                else -> true
            }
            if (status == PaymentStatus.PAID &&
                (category == PaymentCategory.RENT || (category == PaymentCategory.ADVANCE && advanceAsRentCredit))
            ) {
                if (selectedTenant != null && tenantHasSchedule) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_fifo_hint")
                    ) {
                        Text(
                            text = tr(
                                "سيتم توزيع السند تلقائياً (FIFO) على أقدم الأقساط المستحقة أولاً، وحفظ أي فائض كرصيد إيجار للمستأجر.",
                                "This receipt will auto-allocate FIFO to the oldest open installments, keeping any surplus as rent credit."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                } else if (category == PaymentCategory.RENT && hasScheduleForSelectedTenant != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_no_schedule_hint")
                    ) {
                        Text(
                            text = tr(
                                "لا يوجد جدول أقساط معتمد لهذا المستأجر؛ سيتم حفظ السند مع مصدره الصحيح كتحصيل إيجار غير مخصص للمراجعة دون توزيع تلقائي.",
                                "No confirmed installment schedule exists for this tenant; this rent receipt will be saved for review preserving its source without FIFO allocation."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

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
                    options = PaymentStatus.entries.filter { it != PaymentStatus.REVERSED },
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { status = it; errorMsg = null },
                    modifier = Modifier.weight(1f)
                )
                EmeraldDropdownSelector(
                    label = tr("طريقة الدفع", "Payment Method"),
                    selectedText = method.localizedLabel(lang),
                    options = PaymentMethod.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { method = it; errorMsg = null },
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
                onValueChange = { notes = it; errorMsg = null },
                label = tr("ملاحظات", "Notes"),
                placeholder = tr("تفاصيل إضافية (اختياري)", "Additional details (optional)"),
                imeAction = ImeAction.Done,
                focusRequester = notesFocus,
                testTag = "payment_notes_input"
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = colors.error,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.testTag("payment_form_error_text")
                )
            }

            Button(
                onClick = {
                    val parsedHalalas = MoneyHalala.parseMajorInputToHalalas(amountText)
                    val amount = parsedHalalas?.takeIf { it > 0L }?.let { MoneyHalala.toDisplayDouble(it) }
                    val nameSnapshot = selectedTenant?.fullName ?: manualTenantName.trim()
                    val trimmedNotes = notes.trim()
                    when {
                        nameSnapshot.isBlank() || amount == null || amount <= 0.0 -> {
                            errorMsg = lLang(lang, "يرجى تحديد المستأجر وإدخال مبلغ صحيح", "Please select a tenant and enter a valid amount")
                        }
                        category == PaymentCategory.ADVANCE && advanceAsRentCredit && selectedTenant == null -> {
                            errorMsg = lLang(
                                lang,
                                "لا يمكن تسجيل دفعة مقدمة للإيجار بدون تحديد مستأجر نشط.",
                                "Cannot record a contract rent advance without selecting an active tenant."
                            )
                        }
                        category == PaymentCategory.ADVANCE && advanceAsRentCredit && ReceiptProvenance.containsEarnestKeyword(trimmedNotes) -> {
                            errorMsg = lLang(
                                lang,
                                "العربون والمبالغ غير الإيجارية تُسجّل كـ \"عربون / مبلغ إضافي خارج الإيجار\".",
                                "Earnest money must be recorded under Earnest / Additional Non-Rent."
                            )
                        }
                        else -> {
                            val unit = selectedTenant?.unitId?.let { uid -> units.find { it.id == uid } }
                            val prop = (unit?.propertyId ?: selectedTenant?.propertyId)?.let { pid -> properties.find { it.id == pid } }
                            val resolvedSourceSystem = when {
                                category == PaymentCategory.RENT -> ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
                                category == PaymentCategory.ADVANCE && advanceAsRentCredit -> ReceiptProvenance.SOURCE_ADVANCE_RENT_CREDIT
                                category == PaymentCategory.ADVANCE -> ReceiptProvenance.SOURCE_DIRECT_ADDITIONAL_RECEIPT
                                else -> ReceiptProvenance.SOURCE_PAYMENT_FORM
                            }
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
                                    notes = trimmedNotes,
                                    sourceSystem = resolvedSourceSystem,
                                    sourceKey = submissionSourceKey
                                )
                            )
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_payment_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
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
