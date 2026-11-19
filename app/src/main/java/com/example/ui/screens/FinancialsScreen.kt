package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.local.PaymentCollectionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.MoneyMath
import com.example.domain.payments.PaymentScheduleEngine
import com.example.domain.payments.SaudiCalendar
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.theme.AppColors
import com.example.utils.Formatters
import java.io.File

private enum class PaymentDateRangeFilter(val label: String) {
    ALL("كل التواريخ"),
    TODAY("اليوم"),
    THIS_MONTH("هذا الشهر"),
    OVERDUE_ONLY("متأخرة فقط"),
    NEXT_30_DAYS("خلال 30 يوم")
}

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
    onRecordCollection: (Long, Double, PaymentMethod, Long, String) -> Unit = { _, _, _, _, _ -> },
    onEditInstallment: (Long, Long, Double, String) -> Unit = { _, _, _, _ -> },
    onCancelInstallment: (Long, String) -> Unit = { _, _ -> },
    onExportCollectionReceiptPdf: (PaymentEntity, PaymentCollectionEntity, Boolean) -> Unit = { payment, _, viaWa ->
        onExportSingleReceiptPdf(payment, viaWa)
    }
) {
    val colors = AppColors.current
    var selectedSection by remember { mutableStateOf(0) } // 0 = Receipts, 1 = Maintenance & Expenses
    var statusFilter by remember { mutableStateOf<PaymentStatus?>(null) }
    var categoryFilter by remember { mutableStateOf<PaymentCategory?>(null) }
    var propertyFilterId by remember { mutableStateOf<Long?>(null) }
    var unitFilterId by remember { mutableStateOf<Long?>(null) }
    var tenantFilterId by remember { mutableStateOf<Long?>(null) }
    var contractStatusFilter by remember { mutableStateOf("ALL") } // ALL, ACTIVE, ENDED
    var dateRangeFilter by remember { mutableStateOf(PaymentDateRangeFilter.ALL) }
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var receiptPreviewId by remember { mutableStateOf<Long?>(null) }

    val currency = uiState.settings.currencySymbol
    val metrics = uiState.metrics
    val now = System.currentTimeMillis()
    val tenantMap = remember(uiState.tenants) { uiState.tenants.associateBy { it.id } }

    val filteredPayments = remember(
        uiState.payments,
        statusFilter,
        categoryFilter,
        propertyFilterId,
        unitFilterId,
        tenantFilterId,
        contractStatusFilter,
        dateRangeFilter,
        tenantMap
    ) {
        val todayStart = SaudiCalendar.startOfDay(now)
        val thirtyDaysAhead = todayStart + 30L * SaudiCalendar.DAY_MILLIS
        uiState.payments.filter { p ->
            val okStatus = statusFilter == null || p.statusEnum == statusFilter
            val okCat = categoryFilter == null || p.categoryEnum == categoryFilter
            val okProp = propertyFilterId == null || p.propertyId == propertyFilterId
            val okUnit = unitFilterId == null || p.unitId == unitFilterId
            val okTenant = tenantFilterId == null || p.tenantId == tenantFilterId
            val linkedTenant = p.tenantId?.let { tenantMap[it] }
            val okContract = when (contractStatusFilter) {
                "ACTIVE" -> linkedTenant?.isActive == true
                "ENDED" -> linkedTenant != null && !linkedTenant.isActive
                else -> true
            }
            val dueDay = SaudiCalendar.startOfDay(p.dueDateMillis)
            val okDate = when (dateRangeFilter) {
                PaymentDateRangeFilter.ALL -> true
                PaymentDateRangeFilter.TODAY -> dueDay == todayStart
                PaymentDateRangeFilter.THIS_MONTH -> SaudiCalendar.isSameMonth(p.dueDateMillis, now)
                PaymentDateRangeFilter.OVERDUE_ONLY -> PaymentScheduleEngine.isPaymentOverdue(p, now)
                PaymentDateRangeFilter.NEXT_30_DAYS -> !p.isCancelled && !p.isPaidInFull && dueDay in todayStart..thirtyDaysAhead
            }
            okStatus && okCat && okProp && okUnit && okTenant && okContract && okDate
        }
    }

    val bottomClearance = LocalBottomBarClearance.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = 16.dp + bottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FinanceStatTile(
                    label = "المحصل الفعلي",
                    amount = Formatters.formatAmount(metrics.totalCollected, currency),
                    bgColor = colors.successBg,
                    textColor = colors.successText,
                    modifier = Modifier.weight(1f)
                )
                FinanceStatTile(
                    label = "المتوقع المتبقي",
                    amount = Formatters.formatAmount(metrics.expectedTotalCollections, currency),
                    bgColor = colors.amberBackground,
                    textColor = colors.amberText,
                    modifier = Modifier.weight(1f)
                )
                FinanceStatTile(
                    label = "المتأخرات",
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("صافي الدخل (بعد المصاريف)", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                            Text(Formatters.formatAmount(metrics.netProfit, currency), style = MaterialTheme.typography.titleMedium, color = colors.primary)
                        }
                        Box(modifier = Modifier.width(1.dp).height(30.dp).background(colors.border))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("مستحق اليوم", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                            Text(Formatters.formatAmount(metrics.totalDueToday, currency), style = MaterialTheme.typography.titleMedium, color = colors.tertiary)
                        }
                    }
                    if (metrics.totalPartiallyPaidRemaining > 0.0 || metrics.totalExpenses > 0.0) {
                        HorizontalDivider(color = colors.border)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "متبقي سداد جزئي: ${Formatters.formatAmount(metrics.totalPartiallyPaidRemaining, currency)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary
                            )
                            Text(
                                "المصاريف: ${Formatters.formatAmount(metrics.totalExpenses, currency)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }
        }

        // Section Switcher: Receipts vs Maintenance & Expenses
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    label = { Text("السندات والدفعات (${uiState.payments.size})") },
                    leadingIcon = { Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = colors.onPrimary,
                        selectedLeadingIconColor = colors.onPrimary,
                        labelColor = colors.textPrimary
                    ),
                    modifier = Modifier.weight(1f).testTag("tab_receipts")
                )
                FilterChip(
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    label = { Text("الصيانات والمصاريف (${uiState.expenses.size})") },
                    leadingIcon = { Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = colors.onPrimary,
                        selectedLeadingIconColor = colors.onPrimary,
                        labelColor = colors.textPrimary
                    ),
                    modifier = Modifier.weight(1f).testTag("tab_expenses")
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
                        Text("تصدير ومشاركة التقارير", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        if (uiState.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.primary, strokeWidth = 2.dp)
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
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تصدير PDF", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { onExportExcel(false) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("export_excel_button")
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ملف Excel", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExportPdf(true) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).testTag("share_whatsapp_pdf_button")
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("واتساب PDF", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                        }
                        OutlinedButton(
                            onClick = { onExportExcel(true) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f).testTag("share_whatsapp_excel_button")
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("واتساب Excel", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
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
                        Text("السندات والدفعات (${filteredPayments.size})", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { showAdvancedFilters = !showAdvancedFilters },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (showAdvancedFilters) colors.primary else colors.border),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("toggle_advanced_payment_filters")
                            ) {
                                Icon(Icons.Rounded.FilterList, contentDescription = "تصفية", tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تصفية", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                            }
                            Button(
                                onClick = onAddPaymentClick,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.testTag("add_payment_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("سند جديد", color = colors.onPrimary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("الكل") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = colors.onPrimary,
                                labelColor = colors.textPrimary
                            )
                        )
                        PaymentStatus.entries.forEach { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st },
                                label = { Text(st.arabicLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary,
                                    labelColor = colors.textPrimary
                                )
                            )
                        }
                        PaymentCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                                label = { Text(cat.arabicLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primaryDeep,
                                    selectedLabelColor = Color.White,
                                    labelColor = colors.textPrimary
                                )
                            )
                        }
                    }

                    if (showAdvancedFilters) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                val selectedProp = uiState.properties.find { it.id == propertyFilterId }
                                val propertyUnits = remember(uiState.units, propertyFilterId) {
                                    if (propertyFilterId == null) uiState.units
                                    else uiState.units.filter { it.propertyId == propertyFilterId }
                                }
                                val selectedUnit = propertyUnits.find { it.id == unitFilterId }
                                val selectedTenant = uiState.tenants.find { it.id == tenantFilterId }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmeraldDropdownSelector(
                                        label = "العقار",
                                        selectedText = selectedProp?.name ?: "كل العقارات",
                                        options = listOf<PropertyEntity?>(null) + uiState.properties,
                                        optionLabel = { it?.name ?: "كل العقارات" },
                                        onSelect = { chosen ->
                                            propertyFilterId = chosen?.id
                                            unitFilterId = null
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    EmeraldDropdownSelector(
                                        label = "الوحدة",
                                        selectedText = selectedUnit?.let { "وحدة ${it.unitNumber}" } ?: "كل الوحدات",
                                        options = listOf<UnitEntity?>(null) + propertyUnits,
                                        optionLabel = { it?.let { u -> "وحدة ${u.unitNumber}" } ?: "كل الوحدات" },
                                        onSelect = { chosen -> unitFilterId = chosen?.id },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                EmeraldDropdownSelector(
                                    label = "المستأجر",
                                    selectedText = selectedTenant?.fullName ?: "كل المستأجرين",
                                    options = listOf<TenantEntity?>(null) + uiState.tenants,
                                    optionLabel = { it?.fullName ?: "كل المستأجرين" },
                                    onSelect = { chosen -> tenantFilterId = chosen?.id }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("ALL" to "كل العقود", "ACTIVE" to "عقود نشطة", "ENDED" to "منتهية/مؤرشفة").forEach { (key, label) ->
                                        FilterChip(
                                            selected = contractStatusFilter == key,
                                            onClick = { contractStatusFilter = key },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PaymentDateRangeFilter.entries.forEach { range ->
                                        FilterChip(
                                            selected = dateRangeFilter == range,
                                            onClick = { dateRangeFilter = range },
                                            label = { Text(range.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                if (propertyFilterId != null || unitFilterId != null || tenantFilterId != null || contractStatusFilter != "ALL" || dateRangeFilter != PaymentDateRangeFilter.ALL) {
                                    TextButton(onClick = {
                                        propertyFilterId = null
                                        unitFilterId = null
                                        tenantFilterId = null
                                        contractStatusFilter = "ALL"
                                        dateRangeFilter = PaymentDateRangeFilter.ALL
                                    }) {
                                        Text("مسح الفلاتر المتقدمة", color = colors.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (filteredPayments.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "لا توجد سندات مطابقة",
                        subtitle = "سجّل سند قبض للإيجار أو الدفعات المقدمة أو العمولات لمتابعة التحصيل.",
                        actionLabel = "تسجيل سند قبض",
                        onActionClick = onAddPaymentClick
                    )
                }
            } else {
                items(filteredPayments, key = { it.id }) { payment ->
                    PaymentItemCard(
                        payment = payment,
                        currency = currency,
                        onCollectOrPreview = { receiptPreviewId = payment.id },
                        onMarkPaid = { onMarkPaid(payment) },
                        onDelete = { onDeletePayment(payment) }
                    )
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الصيانات والمصاريف", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Button(
                        onClick = onAddExpenseClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.testTag("add_expense_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("مصروف جديد", color = colors.onPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (uiState.expenses.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Build,
                        title = "لا توجد صيانات أو مصاريف مسجلة",
                        subtitle = "سجّل تكاليف الصيانة وفواتير الخدمات لحساب صافي الدخل الفعلي بدقة.",
                        actionLabel = "إضافة صيانة / مصروف",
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
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    val activePreviewPayment = receiptPreviewId?.let { id -> uiState.payments.find { it.id == id } }
    activePreviewPayment?.let { payment ->
        val phone = payment.tenantId?.let { tid -> uiState.tenants.find { it.id == tid }?.primaryPhone } ?: ""
        val collectionsForPayment = remember(uiState.paymentCollections, payment.id) {
            uiState.paymentCollections.filter { it.paymentId == payment.id }
        }
        ReceiptPreviewSheet(
            payment = payment,
            collections = collectionsForPayment,
            tenantPhone = phone,
            settings = uiState.settings,
            onDismiss = { receiptPreviewId = null },
            onRecordCollection = { amount, method, dateMillis, notes ->
                onRecordCollection(payment.id, amount, method, dateMillis, notes)
            },
            onEditInstallment = { newDue, newAmount, newNotes ->
                onEditInstallment(payment.id, newDue, newAmount, newNotes)
            },
            onCancelInstallment = { reason ->
                onCancelInstallment(payment.id, reason)
                receiptPreviewId = null
            },
            onSharePdf = { viaWa ->
                receiptPreviewId = null
                onExportSingleReceiptPdf(payment, viaWa)
            },
            onShareCollectionPdf = { col, viaWa ->
                onExportCollectionReceiptPdf(payment, col, viaWa)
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
                    Text(expense.categoryEnum.arabicLabel, style = MaterialTheme.typography.labelMedium, color = colors.tertiary)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(expense.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    val target = listOf(expense.propertyNameSnapshot, expense.unitNumberSnapshot)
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
                        text = expense.statusEnum.arabicLabel,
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
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("اعتماد السداد", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = colors.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentItemCard(
    payment: PaymentEntity,
    currency: String,
    onCollectOrPreview: () -> Unit,
    onMarkPaid: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppColors.current
    val now = System.currentTimeMillis()
    val isOverdue = PaymentScheduleEngine.isPaymentOverdue(payment, now)
    val daysLate = if (isOverdue) SaudiCalendar.daysOverdue(payment.dueDateMillis, now) else 0
    val paidFraction = if (payment.amount > 0.0) {
        (payment.effectivePaidAmount / payment.amount).toFloat().coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, if (isOverdue) colors.error.copy(alpha = 0.35f) else colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onCollectOrPreview)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = payment.receiptNumber,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary
                        )
                        if (payment.installmentsTotal > 0 && payment.installmentNumber > 0) {
                            StatusPill(
                                text = "دفعة ${payment.installmentNumber}/${payment.installmentsTotal}",
                                containerColor = colors.surfaceSubtle,
                                contentColor = colors.textMuted
                            )
                        }
                        Text(
                            text = payment.categoryEnum.arabicLabel,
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
                        Text(
                            text = listOf(payment.propertyNameSnapshot, "وحدة ${payment.unitNumberSnapshot}").filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    val primaryDisplayAmount = if (!payment.isPaidInFull && !payment.isCancelled && payment.effectivePaidAmount > 0.0) {
                        payment.effectiveRemainingAmount
                    } else {
                        payment.amount
                    }
                    Text(
                        text = Formatters.formatAmount(primaryDisplayAmount, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (payment.isCancelled) colors.textMuted else colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    PaymentStatusPill(payment.status, payment.statusEnum.arabicLabel)
                }
            }

            if (payment.statusEnum == PaymentStatus.PARTIALLY_PAID) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { paidFraction },
                    color = colors.primary,
                    trackColor = colors.primary.copy(alpha = 0.15f),
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "المحصل: ${Formatters.formatAmount(payment.effectivePaidAmount, currency)} من ${Formatters.formatAmount(payment.amount, currency)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.successText
                    )
                    Text(
                        "المتبقي: ${Formatters.formatAmount(payment.effectiveRemainingAmount, currency)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
            }

            if (daysLate > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "متأخر $daysLate يوم عن موعد الاستحقاق",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.error
                )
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
                    text = "استحقاق: ${Formatters.formatDate(payment.dueDateMillis)} • ${payment.methodEnum.arabicLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!payment.isPaidInFull && !payment.isCancelled) {
                        TextButton(onClick = onCollectOrPreview) {
                            Icon(Icons.Rounded.Payments, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تحصيل", color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = onMarkPaid) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تأكيد السداد", color = colors.successText, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        TextButton(onClick = onCollectOrPreview) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("السند", color = colors.primary)
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف السند", tint = colors.error, modifier = Modifier.size(18.dp))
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
    collections: List<PaymentCollectionEntity>,
    tenantPhone: String,
    settings: CompanySettings,
    onDismiss: () -> Unit,
    onRecordCollection: (Double, PaymentMethod, Long, String) -> Unit,
    onEditInstallment: (Long, Double, String) -> Unit,
    onCancelInstallment: (String) -> Unit,
    onSharePdf: (viaWhatsApp: Boolean) -> Unit,
    onShareCollectionPdf: (PaymentCollectionEntity, Boolean) -> Unit
) {
    val colors = AppColors.current
    val headerBg = when (settings.receiptTemplateStyle) {
        "MODERN_MINIMAL" -> colors.surface
        "EXECUTIVE_BORDERED" -> colors.primaryDeep
        else -> colors.primary
    }
    val headerTextColor = if (settings.receiptTemplateStyle == "MODERN_MINIMAL") colors.textPrimary else Color.White
    val headerSubColor = if (settings.receiptTemplateStyle == "MODERN_MINIMAL") colors.textMuted else Color.White.copy(alpha = 0.85f)

    var showCollectForm by remember(payment.id) { mutableStateOf(!payment.isPaidInFull && !payment.isCancelled) }
    var collectAmountText by remember(payment.id, payment.effectiveRemainingAmount) {
        mutableStateOf(
            payment.effectiveRemainingAmount.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            } ?: ""
        )
    }
    var collectMethod by remember(payment.id) { mutableStateOf(payment.methodEnum) }
    var collectDateMillis by remember(payment.id) { mutableStateOf(System.currentTimeMillis()) }
    var collectNotes by remember(payment.id) { mutableStateOf("") }
    var collectError by remember { mutableStateOf<String?>(null) }

    var showEditForm by remember(payment.id) { mutableStateOf(false) }
    var editDueDateMillis by remember(payment.id, payment.dueDateMillis) { mutableStateOf(payment.dueDateMillis) }
    var editAmountText by remember(payment.id, payment.amount) {
        mutableStateOf(if (payment.amount % 1.0 == 0.0) payment.amount.toInt().toString() else payment.amount.toString())
    }
    var editNotes by remember(payment.id, payment.notes) { mutableStateOf(payment.notes) }
    var editError by remember { mutableStateOf<String?>(null) }

    var datePickerTarget by remember { mutableStateOf<String?>(null) }
    val daysLate = if (PaymentScheduleEngine.isPaymentOverdue(payment)) SaudiCalendar.daysOverdue(payment.dueDateMillis) else 0

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = headerBg,
                border = when (settings.receiptTemplateStyle) {
                    "MODERN_MINIMAL" -> BorderStroke(1.5.dp, colors.primary)
                    "EXECUTIVE_BORDERED" -> BorderStroke(2.dp, colors.secondary)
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
                            text = settings.officeName.ifBlank { "سند قبض مالي" },
                            style = MaterialTheme.typography.titleLarge,
                            color = headerTextColor
                        )
                        if (settings.receiptShowTaxInfo) {
                            if (settings.crNumber.isNotBlank()) {
                                Text("س.ت: ${settings.crNumber}", style = MaterialTheme.typography.labelMedium, color = headerSubColor)
                            }
                            if (settings.vatNumber.isNotBlank()) {
                                Text("الرقم الضريبي: ${settings.vatNumber}", style = MaterialTheme.typography.labelMedium, color = headerSubColor)
                            }
                        }
                    }
                    if (settings.receiptShowLogo && settings.logoPath.isNotBlank() && File(settings.logoPath).exists()) {
                        AsyncImage(
                            model = File(settings.logoPath),
                            contentDescription = "شعار الشركة",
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
                    color = if (settings.receiptTemplateStyle == "EXECUTIVE_BORDERED") colors.primary else colors.border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReceiptRow("رقم السند / الدفعة", payment.receiptNumber)
                    if (payment.installmentsTotal > 0 && payment.installmentNumber > 0) {
                        ReceiptRow("الترتيب في العقد", "الدفعة ${payment.installmentNumber} من ${payment.installmentsTotal}")
                    }
                    ReceiptRow("اسم المستأجر", payment.tenantNameSnapshot)
                    if (settings.receiptShowTenantPhone && tenantPhone.isNotBlank()) {
                        ReceiptRow("جوال المستأجر", tenantPhone)
                    }
                    if (settings.receiptShowUnitDetails && (payment.propertyNameSnapshot.isNotBlank() || payment.unitNumberSnapshot.isNotBlank())) {
                        ReceiptRow(
                            "العقار والوحدة",
                            listOf(payment.propertyNameSnapshot, "وحدة ${payment.unitNumberSnapshot}").filter { it.isNotBlank() }.joinToString(" - ")
                        )
                    }
                    ReceiptRow("البيان / الفئة", payment.categoryEnum.arabicLabel)
                    ReceiptRow("قيمة الدفعة الكلية", Formatters.formatAmount(payment.amount, settings.currencySymbol))
                    if (payment.effectivePaidAmount > 0.0 || payment.statusEnum == PaymentStatus.PARTIALLY_PAID) {
                        ReceiptRow("المحصل حتى الآن", Formatters.formatAmount(payment.effectivePaidAmount, settings.currencySymbol))
                        ReceiptRow("المتبقي للتحصيل", Formatters.formatAmount(payment.effectiveRemainingAmount, settings.currencySymbol))
                    }
                    ReceiptRow("الحالة", payment.statusEnum.arabicLabel)
                    if (daysLate > 0) {
                        ReceiptRow("التأخير", "$daysLate يوم")
                    }
                    ReceiptRow("طريقة الدفع", payment.methodEnum.arabicLabel)
                    ReceiptRow("تاريخ الاستحقاق", Formatters.formatDate(payment.dueDateMillis))
                    if (payment.paidDateMillis != null) {
                        ReceiptRow("تاريخ السداد", Formatters.formatDate(payment.paidDateMillis))
                    }
                    if (settings.receiptShowNotes && payment.notes.isNotBlank()) {
                        ReceiptRow("ملاحظات", payment.notes)
                    }
                }
            }

            // Section: Record full or partial collection
            if (!payment.isPaidInFull && !payment.isCancelled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تحصيل دفعة (كلي أو جزئي)", style = MaterialTheme.typography.titleMedium, color = colors.primary)
                            TextButton(onClick = { showCollectForm = !showCollectForm }) {
                                Text(if (showCollectForm) "إخفاء" else "فتح", color = colors.primary)
                            }
                        }

                        if (showCollectForm) {
                            val remaining = payment.effectiveRemainingAmount
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        collectAmountText = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()
                                        collectError = null
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("المتبقي كاملاً", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val half = MoneyMath.round(remaining / 2.0)
                                        collectAmountText = if (half % 1.0 == 0.0) half.toInt().toString() else half.toString()
                                        collectError = null
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("نصف المتبقي", style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            EmeraldTextField(
                                value = collectAmountText,
                                onValueChange = { collectAmountText = it; collectError = null },
                                label = "المبلغ المحصل",
                                placeholder = Formatters.formatAmount(remaining, settings.currencySymbol),
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Next,
                                testTag = "collect_amount_input"
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EmeraldDropdownSelector(
                                    label = "طريقة الدفع",
                                    selectedText = collectMethod.arabicLabel,
                                    options = PaymentMethod.entries,
                                    optionLabel = { it.arabicLabel },
                                    onSelect = { collectMethod = it },
                                    modifier = Modifier.weight(1f)
                                )
                                DatePickerField(
                                    label = "تاريخ التحصيل",
                                    dateMillis = collectDateMillis,
                                    onClick = { datePickerTarget = "COLLECT" },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            EmeraldTextField(
                                value = collectNotes,
                                onValueChange = { collectNotes = it },
                                label = "ملاحظة الإيصال (اختياري)",
                                imeAction = ImeAction.Done
                            )

                            if (collectError != null) {
                                Text(collectError!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
                            }

                            Button(
                                onClick = {
                                    val amt = collectAmountText.toDoubleOrNull()
                                    when {
                                        amt == null || amt <= 0.0 -> {
                                            collectError = "يرجى إدخال مبلغ صحيح أكبر من الصفر"
                                        }
                                        MoneyMath.toHalalas(amt) > MoneyMath.toHalalas(remaining) -> {
                                            collectError = "المبلغ يتجاوز الرصيد المتبقي (${Formatters.formatAmount(remaining, settings.currencySymbol)})"
                                        }
                                        else -> {
                                            onRecordCollection(amt, collectMethod, collectDateMillis, collectNotes.trim())
                                            collectError = null
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirm_collection_button")
                            ) {
                                Icon(Icons.Rounded.Payments, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تسجيل التحصيل وإصدار إيصال", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Section: Single installment edit / cancel
            if (!payment.isCancelled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (payment.hasCollections) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                                Text(
                                    "تعديل المبلغ أو إلغاء الدفعة مقفل لوجود تحصيلات مسجلة عليها",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showEditForm = !showEditForm },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("edit_installment_button")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تعديل الدفعة", color = colors.primary)
                                }
                                OutlinedButton(
                                    onClick = { onCancelInstallment("إلغاء يدوي من الشاشة المالية") },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f).testTag("cancel_installment_button")
                                ) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("إلغاء الدفعة", color = colors.error)
                                }
                            }

                            if (showEditForm) {
                                DatePickerField(
                                    label = "تاريخ الاستحقاق الجديد",
                                    dateMillis = editDueDateMillis,
                                    onClick = { datePickerTarget = "EDIT_DUE" }
                                )
                                EmeraldTextField(
                                    value = editAmountText,
                                    onValueChange = { editAmountText = it; editError = null },
                                    label = "قيمة الدفعة الجديدة",
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next,
                                    testTag = "edit_installment_amount_input"
                                )
                                EmeraldTextField(
                                    value = editNotes,
                                    onValueChange = { editNotes = it },
                                    label = "ملاحظات",
                                    imeAction = ImeAction.Done
                                )
                                if (editError != null) {
                                    Text(editError!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
                                }
                                Button(
                                    onClick = {
                                        val parsedAmt = editAmountText.toDoubleOrNull()
                                        if (parsedAmt == null || parsedAmt <= 0.0) {
                                            editError = "يرجى إدخال مبلغ صحيح"
                                        } else {
                                            onEditInstallment(editDueDateMillis, parsedAmt, editNotes.trim())
                                            showEditForm = false
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier.fillMaxWidth().testTag("save_installment_edit_button")
                                ) {
                                    Text("حفظ تعديل الدفعة", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // Section: Split Collection Receipts History
            if (collections.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("سجل التحصيلات والإيصالات (${collections.size})", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        collections.forEach { col ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(col.receiptNumber, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                                        Text(
                                            "${Formatters.formatAmount(col.amount, settings.currencySymbol)} • ${Formatters.formatDate(col.collectedAtMillis)} • ${PaymentMethod.fromKey(col.paymentMethod).arabicLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = { onShareCollectionPdf(col, false) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "PDF الإيصال", tint = colors.primary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onShareCollectionPdf(col, true) }, modifier = Modifier.size(34.dp)) {
                                            WhatsAppIcon(contentDescription = "واتساب الإيصال", tint = colors.secondary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (settings.receiptFooterNote.isNotBlank()) {
                Text(
                    text = settings.receiptFooterNote,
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
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مشاركة السند PDF", color = Color.White)
                }
                OutlinedButton(
                    onClick = { onSharePdf(true) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.primary),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إرسال واتساب", color = colors.primary)
                }
            }
    }

    datePickerTarget?.let { target ->
        val initMillis = if (target == "COLLECT") collectDateMillis else editDueDateMillis
        EmeraldDatePickerDialog(
            title = if (target == "COLLECT") "تاريخ التحصيل" else "تاريخ الاستحقاق الجديد",
            initialDateMillis = initMillis,
            onDismiss = { datePickerTarget = null },
            onConfirm = { picked ->
                if (target == "COLLECT") collectDateMillis = picked else editDueDateMillis = picked
                datePickerTarget = null
            }
        )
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
            Text("تسجيل سند قبض / دفعة مالية", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

            if (tenants.isNotEmpty()) {
                EmeraldDropdownSelector(
                    label = "المستأجر",
                    selectedText = selectedTenant?.fullName ?: "مستأجر خارجي / يدوي",
                    options = tenants + listOf<TenantEntity?>(null),
                    optionLabel = { it?.fullName ?: "إدخال اسم يدوياً" },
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
                    label = "اسم الدافع / المستأجر",
                    placeholder = "أدخل الاسم",
                    required = true,
                    leadingIcon = Icons.Rounded.Person,
                    imeAction = ImeAction.Next,
                    focusRequester = manualNameFocus,
                    nextFocusRequester = amountFocus,
                    testTag = "payment_manual_name_input"
                )
            }

            EmeraldDropdownSelector(
                label = "نوع الدفعة / السند",
                selectedText = category.arabicLabel,
                options = PaymentCategory.entries,
                optionLabel = { it.arabicLabel },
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
                label = "المبلغ",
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
                    label = "حالة السداد",
                    selectedText = status.arabicLabel,
                    options = listOf(PaymentStatus.SCHEDULED, PaymentStatus.DUE, PaymentStatus.OVERDUE, PaymentStatus.PAID),
                    optionLabel = { it.arabicLabel },
                    onSelect = { status = it },
                    modifier = Modifier.weight(1f)
                )
                EmeraldDropdownSelector(
                    label = "طريقة الدفع",
                    selectedText = method.arabicLabel,
                    options = PaymentMethod.entries,
                    optionLabel = { it.arabicLabel },
                    onSelect = { method = it },
                    modifier = Modifier.weight(1f)
                )
            }

            DatePickerField(
                label = "تاريخ الاستحقاق / السند",
                dateMillis = dueDateMillis,
                onClick = { showDatePicker = true }
            )

            EmeraldTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "ملاحظات",
                placeholder = "تفاصيل إضافية (اختياري)",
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
                        errorMsg = "يرجى تحديد المستأجر وإدخال مبلغ صحيح"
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
                                paidAmount = if (status == PaymentStatus.PAID) amount else 0.0,
                                dueDateMillis = dueDateMillis,
                                paidDateMillis = if (status == PaymentStatus.PAID) System.currentTimeMillis() else null,
                                status = status.name,
                                paymentMethod = method.name,
                                notes = notes.trim(),
                                isManuallyEdited = true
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
                Text("حفظ السند", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
    }

    if (showDatePicker) {
        EmeraldDatePickerDialog(
            title = "تاريخ الاستحقاق / السند",
            initialDateMillis = dueDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedMillis ->
                dueDateMillis = pickedMillis
                showDatePicker = false
            }
        )
    }
}
