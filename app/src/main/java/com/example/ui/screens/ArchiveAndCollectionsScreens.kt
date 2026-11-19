package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.TenantEntity
import com.example.domain.payments.MoneyMath
import com.example.domain.payments.PaymentScheduleEngine
import com.example.domain.payments.RentInputMode
import com.example.domain.payments.SaudiCalendar
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
import com.example.ui.theme.resolvePropertyCardColors
import com.example.utils.Formatters
import java.util.Calendar

private enum class ContractArchiveTab(val label: String) {
    ACTIVE("النشطة"),
    EXPIRING_SOON("قريبة الانتهاء"),
    ENDED("المنتهية / الأرشيف")
}

@Composable
fun ContractsArchiveScreen(
    uiState: MainUiState,
    onRenewContract: (TenantEntity, Long, Double) -> Unit,
    onTerminateContract: (TenantEntity, Boolean) -> Unit,
    onOpenTenantDetail: (TenantEntity) -> Unit = {},
    onRenewContractExtended: ((TenantEntity, Long, Double, Long?, PaymentCycle?, RentInputMode) -> Unit)? = null
) {
    val colors = AppColors.current
    val currency = uiState.settings.currencySymbol
    var selectedTab by remember { mutableStateOf(ContractArchiveTab.ACTIVE) }

    val now = System.currentTimeMillis()
    val thirtyDaysMillis = 30L * 86_400_000L

    val activeList = remember(uiState.tenants) {
        uiState.tenants.filter { it.isActive && it.leaseEndMillis > now + thirtyDaysMillis }
    }
    val expiringList = remember(uiState.tenants) {
        uiState.tenants.filter { it.isActive && it.leaseEndMillis >= now && it.leaseEndMillis <= now + thirtyDaysMillis }
    }
    val endedList = remember(uiState.tenants) {
        uiState.tenants.filter { !it.isActive || it.leaseEndMillis < now }
    }

    val displayed = when (selectedTab) {
        ContractArchiveTab.ACTIVE -> activeList
        ContractArchiveTab.EXPIRING_SOON -> expiringList
        ContractArchiveTab.ENDED -> endedList
    }

    val propMap = remember(uiState.properties) { uiState.properties.associateBy { it.id } }
    val unitMap = remember(uiState.units) { uiState.units.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ContractArchiveTab.entries.forEach { tab ->
                    val count = when (tab) {
                        ContractArchiveTab.ACTIVE -> activeList.size
                        ContractArchiveTab.EXPIRING_SOON -> expiringList.size
                        ContractArchiveTab.ENDED -> endedList.size
                    }
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text("${tab.label} ($count)", maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary,
                            labelColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("archive_tab_${tab.name}")
                    )
                }
            }
        }

        if (displayed.isEmpty()) {
            item {
                val (icon, title, subtitle) = when (selectedTab) {
                    ContractArchiveTab.ACTIVE -> Triple(Icons.Rounded.EventAvailable, "لا توجد عقود نشطة", "أضف مستأجراً جديداً لبدء متابعة العقود النشطة.")
                    ContractArchiveTab.EXPIRING_SOON -> Triple(Icons.Rounded.EventBusy, "لا توجد عقود قريبة الانتهاء", "جميع العقود النشطة الحالية سارية لأكثر من 30 يوماً.")
                    ContractArchiveTab.ENDED -> Triple(Icons.Rounded.History, "الأرشيف فارغ", "ستظهر هنا العقود المنتهية أو المفسوخة للرجوع إليها في أي وقت.")
                }
                EmptyStateCard(icon = icon, title = title, subtitle = subtitle)
            }
        } else {
            items(displayed, key = { it.id }) { tenant ->
                val linkedUnit = tenant.unitId?.let { unitMap[it] }
                val linkedProperty = (tenant.propertyId ?: linkedUnit?.propertyId)?.let { propMap[it] }
                val propName = linkedProperty?.name ?: "غير محدد"
                val unitNum = linkedUnit?.unitNumber ?: "-"
                val daysLeft = Formatters.daysRemaining(tenant.leaseEndMillis)
                val cardColors = resolvePropertyCardColors(
                    colorEnum = linkedProperty?.cardColorEnum ?: PropertyCardColor.DEFAULT,
                    palette = colors
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardColors.container,
                    border = BorderStroke(1.dp, cardColors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenTenantDetail(tenant) }
                        .testTag("archive_contract_card_${tenant.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (linkedProperty != null) {
                                    PropertyAvatar(
                                        imagePath = linkedProperty.imagePath,
                                        accentColor = cardColors.accent,
                                        contentDescription = linkedProperty.name,
                                        size = 38.dp,
                                        cornerRadius = 10.dp
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tenant.fullName, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                    Text("$propName • وحدة $unitNum", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            when (selectedTab) {
                                ContractArchiveTab.ACTIVE -> StatusPill("ساري ($daysLeft يوم)", colors.successBg, colors.successText, colors.successBorder)
                                ContractArchiveTab.EXPIRING_SOON -> StatusPill("ينتهي خلال $daysLeft يوم", colors.amberBackground, colors.amberText, colors.amberBorder)
                                ContractArchiveTab.ENDED -> StatusPill("منتهي / مؤرشف", colors.errorContainer, colors.error)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "الفترة (عقد v${tenant.contractVersion}): ${Formatters.formatDate(tenant.leaseStartMillis)} ← ${Formatters.formatDate(tenant.leaseEndMillis)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            Text(
                                Formatters.formatAmount(tenant.rentAmount, currency),
                                style = MaterialTheme.typography.labelLarge,
                                color = cardColors.accent
                            )
                        }

                        if (tenant.evictionReason.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.errorContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "سبب الإخلاء: ${tenant.evictionReason}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.error,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = cardColors.border)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val newEnd = SaudiCalendar.addMonthsPreservingAnchor(
                                        maxOf(tenant.leaseEndMillis, System.currentTimeMillis()),
                                        12
                                    )
                                    if (onRenewContractExtended != null) {
                                        onRenewContractExtended(
                                            tenant,
                                            newEnd,
                                            tenant.rentAmount,
                                            null,
                                            tenant.cycleEnum,
                                            RentInputMode.PER_INSTALLMENT
                                        )
                                    } else {
                                        onRenewContract(tenant, newEnd, tenant.rentAmount)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تجديد سنة", color = colors.primary)
                            }
                            if (tenant.isActive) {
                                OutlinedButton(
                                    onClick = { onTerminateContract(tenant, false) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("أرشفة / إنهاء", color = colors.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
fun ExpectedCollectionsScreen(
    uiState: MainUiState,
    onMarkPaid: (PaymentEntity) -> Unit,
    onAddPaymentClick: () -> Unit,
    onRecordCollection: ((Long, Double, PaymentMethod, Long, String) -> Unit)? = null
) {
    val colors = AppColors.current
    val currency = uiState.settings.currencySymbol
    val metrics = uiState.metrics
    val now = System.currentTimeMillis()
    var collectingPayment by remember { mutableStateOf<PaymentEntity?>(null) }

    val pendingAndOverdue = remember(uiState.payments) {
        uiState.payments
            .filter { !it.isCancelled && !it.isPaidInFull && it.effectiveRemainingAmount > 0.0 }
            .sortedBy { it.dueDateMillis }
    }

    val activeMonthlyProjection = remember(uiState.tenants, uiState.payments) {
        uiState.tenants.filter { it.isActive }.sumOf { tenant ->
            when (tenant.cycleEnum) {
                PaymentCycle.MONTHLY -> tenant.rentAmount
                PaymentCycle.QUARTERLY -> tenant.rentAmount / 3.0
                PaymentCycle.SEMI_ANNUALLY -> tenant.rentAmount / 6.0
                PaymentCycle.ANNUALLY -> tenant.rentAmount / 12.0
                PaymentCycle.CUSTOM -> {
                    val months = ((tenant.leaseEndMillis - tenant.leaseStartMillis) / (30.0 * SaudiCalendar.DAY_MILLIS)).coerceAtLeast(1.0)
                    val total = if (tenant.totalContractRent > 0.0) tenant.totalContractRent else tenant.rentAmount
                    total / months
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.primary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إجمالي المتوقع تحصيله حالياً", style = MaterialTheme.typography.titleMedium, color = colors.onPrimary.copy(alpha = 0.9f))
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
                            Text("المتأخرات المستحقة", style = MaterialTheme.typography.labelMedium, color = colors.onPrimary.copy(alpha = 0.8f))
                            Text(Formatters.formatAmount(metrics.totalOverdue, currency), style = MaterialTheme.typography.titleMedium, color = colors.onPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("التقدير الشهري للعقود النشطة", style = MaterialTheme.typography.labelMedium, color = colors.onPrimary.copy(alpha = 0.8f))
                            Text(Formatters.formatAmount(activeMonthlyProjection, currency), style = MaterialTheme.typography.titleMedium, color = colors.onPrimary)
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الدفعات المجدولة والمستحقة (${pendingAndOverdue.size})", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            }
        }

        if (pendingAndOverdue.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Schedule,
                    title = "لا توجد مطالبات معلقة أو متأخرة",
                    subtitle = "جميع السندات المجدولة تم تحصيلها بالكامل.",
                    actionLabel = "إصدار سند مطالبة",
                    onActionClick = onAddPaymentClick
                )
            }
        } else {
            items(pendingAndOverdue, key = { it.id }) { payment ->
                val isOverdue = PaymentScheduleEngine.isPaymentOverdue(payment, now)
                val daysLate = if (isOverdue) SaudiCalendar.daysOverdue(payment.dueDateMillis, now) else 0
                val paidFraction = if (payment.amount > 0.0) (payment.effectivePaidAmount / payment.amount).toFloat().coerceIn(0f, 1f) else 0f

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, if (isOverdue) colors.error.copy(alpha = 0.35f) else colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val badge = if (payment.installmentsTotal > 0 && payment.installmentNumber > 0) {
                                    " • دفعة ${payment.installmentNumber}/${payment.installmentsTotal}"
                                } else ""
                                Text(payment.tenantNameSnapshot, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(
                                    "${payment.categoryEnum.arabicLabel}$badge • استحقاق ${Formatters.formatDate(payment.dueDateMillis)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (daysLate > 0) colors.error else colors.textMuted
                                )
                                if (daysLate > 0) {
                                    Text("متأخر $daysLate يوم", style = MaterialTheme.typography.labelSmall, color = colors.error, fontWeight = FontWeight.Bold)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Formatters.formatAmount(payment.effectiveRemainingAmount, currency), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                PaymentStatusPill(payment.status, payment.statusEnum.arabicLabel)
                            }
                        }

                        if (payment.statusEnum == PaymentStatus.PARTIALLY_PAID) {
                            LinearProgressIndicator(
                                progress = { paidFraction },
                                color = colors.primary,
                                trackColor = colors.primary.copy(alpha = 0.15f),
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                            )
                            Text(
                                "محصل ${Formatters.formatAmount(payment.effectivePaidAmount, currency)} من أصل ${Formatters.formatAmount(payment.amount, currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.successText
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onRecordCollection != null) {
                                OutlinedButton(
                                    onClick = { collectingPayment = payment },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.primary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Payments, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تحصيل جزئي/كلي", color = colors.primary)
                                }
                            }
                            Button(
                                onClick = { onMarkPaid(payment) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تحصيل المتبقي", color = colors.onPrimary)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    collectingPayment?.let { target ->
        var amountTxt by remember(target.id) {
            mutableStateOf(target.effectiveRemainingAmount.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() })
        }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { collectingPayment = null },
            containerColor = colors.surface,
            title = { Text("تحصيل دفعة - ${target.tenantNameSnapshot}", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المتبقي: ${Formatters.formatAmount(target.effectiveRemainingAmount, currency)}", color = colors.primary)
                    EmeraldTextField(
                        value = amountTxt,
                        onValueChange = { amountTxt = it; err = null },
                        label = "المبلغ المحصل",
                        keyboardType = KeyboardType.Decimal
                    )
                    if (err != null) Text(err!!, color = colors.error, style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = amountTxt.toDoubleOrNull()
                    if (amt == null || amt <= 0.0) {
                        err = "أدخل مبلغاً صحيحاً"
                    } else if (MoneyMath.toHalalas(amt) > MoneyMath.toHalalas(target.effectiveRemainingAmount)) {
                        err = "يتجاوز الرصيد المتبقي"
                    } else {
                        onRecordCollection?.invoke(target.id, amt, target.methodEnum, System.currentTimeMillis(), "")
                        collectingPayment = null
                    }
                }) {
                    Text("تسجيل", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { collectingPayment = null }) { Text("إلغاء", color = colors.textMuted) }
            }
        )
    }
}
