package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.theme.AppColors
import com.example.utils.Formatters
import com.example.utils.ReportExporter

@Composable
fun UnitDetailScreen(
    unitId: Long,
    uiState: MainUiState,
    onEditUnit: (UnitEntity) -> Unit,
    onDeleteUnit: (UnitEntity) -> Unit,
    onAssignTenantToUnit: (UnitEntity) -> Unit,
    onOpenTenantDetail: (TenantEntity) -> Unit,
    onAddExpenseForUnit: (UnitEntity) -> Unit,
    onMarkExpensePaid: (ExpenseEntity) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit,
    onMarkPaymentPaid: (PaymentEntity) -> Unit,
    onExportSingleReceiptPdf: (PaymentEntity, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val currency = uiState.settings.currencySymbol

    val unit = uiState.units.find { it.id == unitId }
    if (unit == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateCard(
                icon = Icons.Rounded.WarningAmber,
                title = "الوحدة غير موجودة",
                subtitle = "ربما تم حذف هذه الوحدة من النظام.",
                actionLabel = "رجوع",
                onActionClick = onBack
            )
        }
        return
    }

    val property = uiState.properties.find { it.id == unit.propertyId }
    val activeTenant = uiState.tenants.find { it.unitId == unit.id && it.isActive }
    val unitExpenses = remember(uiState.expenses, unit.id) {
        uiState.expenses.filter { it.unitId == unit.id }
    }
    val unitPayments = remember(uiState.payments, unit.id) {
        uiState.payments.filter { it.unitId == unit.id }
    }
    val pendingMaintenanceCount = unitExpenses.count { it.statusEnum == ExpenseStatus.PENDING }
    val totalMaintenanceCost = unitExpenses.sumOf { it.amount }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Unit Overview Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.DoorFront, contentDescription = null, tint = colors.primary, modifier = Modifier.size(28.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("وحدة ${unit.unitNumber}", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                                Text(
                                    text = "${property?.name ?: "عقار"} • الدور ${unit.floor}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted
                                )
                            }
                        }

                        val occupied = unit.statusEnum == UnitStatus.OCCUPIED
                        StatusPill(
                            text = unit.statusEnum.arabicLabel,
                            containerColor = if (occupied) colors.successBg else colors.amberBackground,
                            contentColor = if (occupied) colors.successText else colors.amberText,
                            borderColor = if (occupied) colors.successBorder else colors.amberBorder
                        )
                    }

                    HorizontalDivider(color = colors.border)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("القيمة الإيجارية", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                            Text(
                                "${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel})",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("حالات الصيانة", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                            Text(
                                text = if (pendingMaintenanceCount > 0) "$pendingMaintenanceCount قيد التنفيذ" else "${unitExpenses.size} سجل",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (pendingMaintenanceCount > 0) colors.error else colors.textPrimary
                            )
                        }
                    }

                    if (unit.notes.isNotBlank()) {
                        Text("ملاحظات: ${unit.notes}", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onEditUnit(unit) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تعديل الوحدة", color = colors.primary)
                        }
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("حذف الوحدة", color = colors.error)
                        }
                    }
                }
            }
        }

        // 2. Current Tenant Card
        item {
            Text("المستأجر الحالي", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
        }

        item {
            if (activeTenant != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenTenantDetail(activeTenant) }
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.primary)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(activeTenant.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    Text(activeTenant.primaryPhone, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                    Text(
                                        "ينتهي في ${Formatters.formatDate(activeTenant.leaseEndMillis)} • ${activeTenant.cycleEnum.arabicLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.primary
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${activeTenant.primaryPhone}"))
                                    context.startActivity(dial)
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("اتصال", color = colors.onPrimary)
                            }
                            OutlinedButton(
                                onClick = {
                                    ReportExporter.shareTextToWhatsApp(
                                        context = context,
                                        message = "مرحباً ${activeTenant.fullName}، بخصوص وحدة ${unit.unitNumber} في ${property?.name ?: ""}: ",
                                        targetPhone = activeTenant.primaryPhone
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("واتساب", color = colors.primary)
                            }
                            OutlinedButton(
                                onClick = { onOpenTenantDetail(activeTenant) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("ملف المستأجر", color = colors.textPrimary)
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.amberBackground,
                    border = BorderStroke(1.dp, colors.amberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("الوحدة شاغرة حالياً", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.amberText)
                        Text("لا يوجد مستأجر مرتبط بهذه الوحدة. يمكنك تسكين مستأجر جديد أو مشاركة عرض الوحدة للتأجير.", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onAssignTenantToUnit(unit) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تسكين مستأجر", color = colors.onPrimary)
                            }
                            OutlinedButton(
                                onClick = {
                                    val msg = "وحدة متاحة للإيجار: ${property?.name ?: ""} - وحدة ${unit.unitNumber} (الدور ${unit.floor}) بقيمة ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel})"
                                    ReportExporter.shareTextToWhatsApp(context, msg)
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("مشاركة العرض", color = colors.primary)
                            }
                        }
                    }
                }
            }
        }

        // 3. Maintenance Cases for Unit
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("حالات الصيانة والمصاريف (${unitExpenses.size})", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    if (unitExpenses.isNotEmpty()) {
                        Text("الإجمالي: ${Formatters.formatAmount(totalMaintenanceCost, currency)}", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                    }
                }
                Button(
                    onClick = { onAddExpenseForUnit(unit) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("unit_add_maintenance_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("تسجيل صيانة", color = colors.onPrimary)
                }
            }
        }

        if (unitExpenses.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Build,
                    title = "لا توجد حالات صيانة مسجلة للوحدة",
                    subtitle = "سجّل طلبات الصيانة والإصلاحات الخاصة بهذه الوحدة لمتابعة التكاليف وحالة الإنجاز.",
                    actionLabel = "إضافة حالة صيانة",
                    onActionClick = { onAddExpenseForUnit(unit) }
                )
            }
        } else {
            items(unitExpenses, key = { "u_exp_${it.id}" }) { exp ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exp.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(
                                    listOfNotNull(
                                        exp.categoryEnum.arabicLabel,
                                        Formatters.formatDate(exp.dateMillis),
                                        exp.vendorName.takeIf { it.isNotBlank() }
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Formatters.formatAmount(exp.amount, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.error)
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusPill(
                                    text = exp.statusEnum.arabicLabel,
                                    containerColor = if (exp.statusEnum == ExpenseStatus.PAID) colors.successBg else colors.amberBackground,
                                    contentColor = if (exp.statusEnum == ExpenseStatus.PAID) colors.successText else colors.amberText,
                                    borderColor = if (exp.statusEnum == ExpenseStatus.PAID) colors.successBorder else colors.amberBorder
                                )
                            }
                        }
                        if (exp.notes.isNotBlank()) {
                            Text(exp.notes, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (exp.statusEnum != ExpenseStatus.PAID) {
                                TextButton(onClick = { onMarkExpensePaid(exp) }) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("اعتماد السداد والإنجاز", color = colors.primary)
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }
                            IconButton(onClick = { onDeleteExpense(exp) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = colors.error)
                            }
                        }
                    }
                }
            }
        }

        // 4. Unit Payment History
        if (unitPayments.isNotEmpty()) {
            item {
                Text("سجل السندات والدفعات للوحدة (${unitPayments.size})", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            }
            items(unitPayments, key = { "u_pay_${it.id}" }) { pay ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${pay.receiptNumber} • ${pay.tenantNameSnapshot}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("${pay.categoryEnum.arabicLabel} • ${Formatters.formatDate(pay.dueDateMillis)}", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Formatters.formatAmount(pay.amount, currency), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                                PaymentStatusPill(pay.status, pay.statusEnum.arabicLabel)
                            }
                            if (pay.statusEnum != PaymentStatus.PAID) {
                                IconButton(onClick = { onMarkPaymentPaid(pay) }) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "تحصيل", tint = colors.primary)
                                }
                            } else {
                                IconButton(onClick = { onExportSingleReceiptPdf(pay, false) }) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "سند PDF", tint = colors.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surface,
            title = { Text("حذف الوحدة", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = { Text("هل أنت متأكد من حذف وحدة ${unit.unitNumber}؟", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteUnit(unit)
                    onBack()
                }) { Text("حذف", color = colors.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("إلغاء", color = colors.textMuted) }
            }
        )
    }
}
