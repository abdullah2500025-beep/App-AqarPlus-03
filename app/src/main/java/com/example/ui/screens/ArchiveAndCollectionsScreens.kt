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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.TenantEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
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
    onOpenTenantDetail: (TenantEntity) -> Unit = {}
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
                val propName = tenant.propertyId?.let { propMap[it]?.name } ?: "غير محدد"
                val unitNum = tenant.unitId?.let { unitMap[it]?.unitNumber } ?: "-"
                val daysLeft = Formatters.daysRemaining(tenant.leaseEndMillis)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenTenantDetail(tenant) }
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tenant.fullName, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                Text("$propName • وحدة $unitNum", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            }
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
                                "الفترة: ${Formatters.formatDate(tenant.leaseStartMillis)} ← ${Formatters.formatDate(tenant.leaseEndMillis)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            Text(
                                Formatters.formatAmount(tenant.rentAmount, currency),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.primary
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

                        HorizontalDivider(color = colors.border)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val newEnd = Calendar.getInstance().apply {
                                        timeInMillis = maxOf(tenant.leaseEndMillis, System.currentTimeMillis())
                                        add(Calendar.YEAR, 1)
                                    }.timeInMillis
                                    onRenewContract(tenant, newEnd, tenant.rentAmount)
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
    onAddPaymentClick: () -> Unit
) {
    val colors = AppColors.current
    val currency = uiState.settings.currencySymbol
    val metrics = uiState.metrics

    val pendingAndOverdue = remember(uiState.payments) {
        uiState.payments
            .filter { it.statusEnum != PaymentStatus.PAID }
            .sortedBy { it.dueDateMillis }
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
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(payment.tenantNameSnapshot, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(
                                    "${payment.categoryEnum.arabicLabel} • استحقاق ${Formatters.formatDate(payment.dueDateMillis)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Formatters.formatAmount(payment.amount, currency), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                PaymentStatusPill(payment.status, payment.statusEnum.arabicLabel)
                            }
                        }

                        Button(
                            onClick = { onMarkPaid(payment) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تأكيد التحصيل وإصدار السند", color = colors.onPrimary)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}
