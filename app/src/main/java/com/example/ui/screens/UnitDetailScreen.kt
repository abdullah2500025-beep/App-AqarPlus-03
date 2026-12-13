package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Bathtub
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Weekend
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.UnitAnnualRentResolver
import com.example.domain.payments.UnitContractHistoryItem
import com.example.domain.payments.UnitRentSource
import com.example.localization.formatFloorDisplay
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.MainUiState
import com.example.ui.components.DetailTopBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import java.io.File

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
    onBack: () -> Unit,
    onChangeUnitStatus: ((UnitEntity, UnitStatus) -> Unit)? = null,
    isRouteActive: Boolean = true,
    onRevertPayment: ((PaymentEntity, String, () -> Unit) -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val context = LocalContext.current
    val currency = uiState.settings.currencySymbol
    val listState = rememberLazyListState()
    val statusChipScrollState = rememberScrollState()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pendingReversalPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
    val unit = uiState.units.find { it.id == unitId }
    if (unit == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg)
        ) {
            DetailTopBar(
                title = tr("تفاصيل الوحدة", "Unit Details"),
                onBack = onBack
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    icon = Icons.Rounded.WarningAmber,
                    title = tr("الوحدة غير موجودة", "Unit Not Found"),
                    subtitle = tr("ربما تم حذف هذه الوحدة من النظام.", "This unit may have been deleted."),
                    actionLabel = tr("رجوع", "Back"),
                    onActionClick = onBack
                )
            }
        }
        return@CompositionLocalProvider
    }

    val property = uiState.properties.find { it.id == unit.propertyId }
    val activeTenant = uiState.tenants.find { it.isActive && unit.id in it.allUnitIds }
    val annualRentResolution = remember(
        unit,
        uiState.tenants,
        uiState.paymentSchedules,
        uiState.scheduledInstallments,
        uiState.customSchedules,
        uiState.payments
    ) {
        UnitAnnualRentResolver.resolve(
            unit = unit,
            tenants = uiState.tenants,
            schedules = uiState.paymentSchedules,
            installments = uiState.scheduledInstallments,
            customSchedules = uiState.customSchedules,
            payments = uiState.payments
        )
    }
    val contractHistory = remember(
        unit,
        uiState.tenants,
        uiState.paymentSchedules,
        uiState.scheduledInstallments,
        uiState.contractScheduleAuditLogs
    ) {
        UnitAnnualRentResolver.resolveContractHistory(
            unit = unit,
            tenants = uiState.tenants,
            schedules = uiState.paymentSchedules,
            installments = uiState.scheduledInstallments,
            auditLogs = uiState.contractScheduleAuditLogs
        )
    }
    val unitExpenses = remember(uiState.expenses, unit.id) {
        uiState.expenses.filter { it.unitId == unit.id }
    }
    val unitPayments = remember(uiState.payments, uiState.balanceResolution, unit.id) {
        uiState.payments
            .filter { it.unitId == unit.id && (!it.isUnpaidOpen || uiState.isCollectibleOpenClaim(it)) }
            .sortedWith(compareBy({ it.dueDateMillis }, { it.createdAt }, { it.id }))
    }
    val unitRoles = remember(uiState.personUnitRoles, unit.id) {
        uiState.personUnitRoles.filter { it.unitId == unit.id }
    }
    val unitLeaseGroupIds = remember(uiState.leaseGroupUnits, unit.id) {
        uiState.leaseGroupUnits.filter { it.unitId == unit.id }.map { it.leaseGroupId }.toSet()
    }
    val unitLeaseGroups = remember(uiState.leaseGroups, unitLeaseGroupIds) {
        uiState.leaseGroups.filter { it.id in unitLeaseGroupIds }
    }
    val unitImportedAttachments = remember(uiState.importedAttachments, unit.id) {
        uiState.importedAttachments.filter { it.unitId == unit.id }
    }
    val unitLegalActions = remember(uiState.legalActions, unit.id) {
        uiState.legalActions.filter { it.unitId == unit.id }
    }
    val pendingMaintenanceCount = remember(unitExpenses) {
        unitExpenses.count { it.statusEnum == ExpenseStatus.PENDING }
    }
    val totalMaintenanceCost = remember(unitExpenses) {
        unitExpenses.sumOf { it.amount }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
    ) {
        DetailTopBar(
            title = if (isEn) "Unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}" else "تفاصيل وحدة ${unit.unitNumber}",
            subtitle = property?.name,
            onBack = onBack,
            onEdit = { onEditUnit(unit) },
            onDelete = { showDeleteConfirm = true },
            editLabel = tr("تعديل الوحدة", "Edit Unit"),
            deleteLabel = tr("حذف الوحدة", "Delete Unit"),
            titleTag = "unit_detail_title"
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // 1. Unit Overview Hero Card
        item(key = "unit_overview_hero") {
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
                                    .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.DoorFront, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(28.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    if (isEn) "Unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}" else "وحدة ${unit.unitNumber}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isEn) {
                                        "${property?.name ?: "Property"} • ${formatFloorDisplay(unit.floor, lang)}"
                                    } else {
                                        "${property?.name ?: "عقار"} • الدور ${unit.floor}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted
                                )
                            }
                        }

                        val (pillBg, pillText, pillBorder) = when (unit.statusEnum) {
                            UnitStatus.OCCUPIED -> Triple(colors.successBg, colors.successText, colors.successBorder)
                            UnitStatus.VACANT -> Triple(colors.amberBackground, colors.amberText, colors.amberBorder)
                            UnitStatus.MAINTENANCE -> Triple(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.4f))
                            UnitStatus.NOT_ELIGIBLE -> Triple(colors.surfaceSubtle, colors.textMuted, colors.border)
                        }
                        StatusPill(
                            text = unit.statusEnum.localizedLabel(lang),
                            containerColor = pillBg,
                            contentColor = pillText,
                            borderColor = pillBorder
                        )
                    }

                    HorizontalDivider(color = colors.border)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val rentLabel = if (annualRentResolution.isAskingPrice) {
                                tr("الإيجار السنوي المعروض", "Asking Annual Rent")
                            } else {
                                tr("الإيجار السنوي", "Annual Rent")
                            }
                            Text(
                                text = rentLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted,
                                modifier = Modifier.testTag("unit_detail_annual_rent_label")
                            )
                            val rentValueText = when {
                                annualRentResolution.annualRentAmount != null ->
                                    Formatters.formatAmount(annualRentResolution.annualRentAmount, currency)
                                annualRentResolution.source == UnitRentSource.UNAVAILABLE_NOT_ELIGIBLE ->
                                    tr("غير مؤهلة للتأجير", "Not Eligible")
                                unit.statusEnum == UnitStatus.MAINTENANCE ->
                                    tr("غير مؤجرة (صيانة)", "Unleased (Maintenance)")
                                else ->
                                    tr("غير مؤجرة — غير محدد", "Unleased — Not Set")
                            }
                            Text(
                                text = rentValueText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (annualRentResolution.isActiveLease) colors.primaryAccent else colors.textPrimary,
                                modifier = Modifier.testTag("unit_detail_annual_rent_value")
                            )
                            val rentSourceSubtitle = when {
                                annualRentResolution.isActiveLease -> {
                                    val cycle = annualRentResolution.cycle
                                    val perInst = annualRentResolution.perInstallmentAmount
                                    val periods = annualRentResolution.periodsPerYear
                                    when {
                                        cycle == PaymentCycle.CUSTOM -> {
                                            if (isEn) {
                                                "Active lease • Custom (${Formatters.formatCount(annualRentResolution.installmentCount)} rent payments)"
                                            } else {
                                                "من العقد النشط • دفعات مخصصة (${annualRentResolution.installmentCount} دفعات إيجار)"
                                            }
                                        }
                                        cycle != null && perInst != null && periods != null && periods > 1 -> {
                                            if (isEn) {
                                                "Active lease • ${cycle.localizedLabel("en")} (${Formatters.formatAmount(perInst, currency)} × $periods)"
                                            } else {
                                                "من العقد النشط • ${cycle.arabicLabel} (${Formatters.formatAmount(perInst, currency)} × $periods)"
                                            }
                                        }
                                        cycle != null -> {
                                            if (isEn) "Active lease • ${cycle.localizedLabel("en")}" else "من العقد النشط • ${cycle.arabicLabel}"
                                        }
                                        else -> tr("من العقد النشط", "From active lease")
                                    }
                                }
                                annualRentResolution.isAskingPrice ->
                                    tr("سعر معروض للوحدة الشاغرة (غير مؤجرة)", "Configured asking price (unleased)")
                                unit.statusEnum == UnitStatus.MAINTENANCE ->
                                    tr("الوحدة قيد الصيانة ولا يوجد عقد نشط", "Under maintenance — no active lease")
                                else ->
                                    tr("لا يوجد عقد إيجار نشط", "No active lease contract")
                            }
                            Text(
                                text = rentSourceSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                modifier = Modifier.testTag("unit_detail_rent_source_label")
                            )
                            val contractTotal = annualRentResolution.contractTotalRentAmount
                            val annualVal = annualRentResolution.annualRentAmount
                            val showContractTotalNote = annualRentResolution.isActiveLease &&
                                contractTotal != null &&
                                annualVal != null &&
                                kotlin.math.abs(contractTotal - annualVal) >= 1.0
                            if (annualRentResolution.isMultiUnitSharedLease || showContractTotalNote) {
                                val noteParts = buildList {
                                    if (annualRentResolution.isMultiUnitSharedLease) {
                                        add(
                                            if (isEn) "Shared lease across ${annualRentResolution.sharedUnitCount} units"
                                            else "عقد مشترك يشمل ${annualRentResolution.sharedUnitCount} وحدات"
                                        )
                                    }
                                    if (showContractTotalNote && contractTotal != null) {
                                        add(
                                            if (isEn) {
                                                "Contract rent (${Formatters.formatCount(annualRentResolution.installmentCount)} payments): ${Formatters.formatAmount(contractTotal, currency)}"
                                            } else {
                                                "إجمالي إيجار العقد (${annualRentResolution.installmentCount} دفعات): ${Formatters.formatAmount(contractTotal, currency)}"
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = noteParts.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primaryAccent,
                                    modifier = Modifier.testTag("unit_detail_contract_total_note")
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(tr("حالات الصيانة", "Maintenance"), style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                            Text(
                                text = if (pendingMaintenanceCount > 0) {
                                    if (isEn) "${Formatters.formatCount(pendingMaintenanceCount)} Pending" else "$pendingMaintenanceCount قيد التنفيذ"
                                } else {
                                    if (isEn) "${Formatters.formatCount(unitExpenses.size)} Records" else "${unitExpenses.size} سجل"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (pendingMaintenanceCount > 0) colors.error else colors.textPrimary
                            )
                        }
                    }

                    if (unit.hasAnyPhysicalSpecs) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceSubtle,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unit_detail_specs_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = tr("مواصفات الوحدة", "Unit Specifications"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    unit.roomsCount?.let { count ->
                                        UnitSpecBadge(
                                            icon = Icons.Rounded.Bed,
                                            text = if (isEn) "${Formatters.formatCount(count)} Rooms" else "$count غرف"
                                        )
                                    }
                                    unit.bathroomsCount?.let { count ->
                                        UnitSpecBadge(
                                            icon = Icons.Rounded.Bathtub,
                                            text = if (isEn) "${Formatters.formatCount(count)} Bath" else "$count حمام"
                                        )
                                    }
                                    unit.kitchensCount?.let { count ->
                                        UnitSpecBadge(
                                            icon = Icons.Rounded.Kitchen,
                                            text = if (isEn) "${Formatters.formatCount(count)} Kitchen" else "$count مطبخ"
                                        )
                                    }
                                    unit.hallsCount?.let { count ->
                                        UnitSpecBadge(
                                            icon = Icons.Rounded.Weekend,
                                            text = if (isEn) "${Formatters.formatCount(count)} Hall" else "$count صالة"
                                        )
                                    }
                                    unit.hasAc?.let { hasAc ->
                                        val acLabel = if (hasAc) {
                                            val typeText = unit.acTypeEnum?.localizedLabel(lang)
                                            if (typeText != null) {
                                                if (isEn) "AC: $typeText" else "مكيف: $typeText"
                                            } else {
                                                tr("يتوفر مكيف", "AC Available")
                                            }
                                        } else {
                                            tr("بدون مكيف", "No AC")
                                        }
                                        UnitSpecBadge(
                                            icon = Icons.Rounded.AcUnit,
                                            text = acLabel,
                                            highlighted = hasAc
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (unit.notes.isNotBlank()) {
                        Text(
                            if (isEn) "Notes: ${unit.notes}" else "ملاحظات: ${unit.notes}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }

                    if (onChangeUnitStatus != null && activeTenant == null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                tr("تغيير حالة الوحدة السريع", "Quick Unit Status Change"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(statusChipScrollState),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    UnitStatus.VACANT,
                                    UnitStatus.MAINTENANCE,
                                    UnitStatus.NOT_ELIGIBLE
                                ).forEach { targetStatus ->
                                    val selected = unit.statusEnum == targetStatus
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onChangeUnitStatus(unit, targetStatus) },
                                        label = { Text(targetStatus.localizedLabel(lang)) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(selected),
                                        modifier = Modifier.testTag("unit_detail_status_${targetStatus.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Current Tenant Card
        item {
            Text(tr("المستأجر الحالي", "Current Tenant"), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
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
                                        .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.primaryAccent)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(activeTenant.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    Text(activeTenant.primaryPhone, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                    Text(
                                        if (isEn) {
                                            "Ends ${Formatters.formatDate(activeTenant.leaseEndMillis)} • ${activeTenant.cycleEnum.localizedLabel(lang)}"
                                        } else {
                                            "ينتهي في ${Formatters.formatDate(activeTenant.leaseEndMillis)} • ${activeTenant.cycleEnum.arabicLabel}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.primaryAccent
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UnitActionPrimaryButton(
                                text = tr("اتصال", "Call"),
                                iconVector = Icons.Rounded.Call,
                                onClick = {
                                    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${activeTenant.primaryPhone}"))
                                    context.startActivity(dial)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("unit_detail_call_button")
                            )
                            UnitActionSecondaryButton(
                                text = tr("واتساب", "WhatsApp"),
                                accentColor = colors.primaryAccent,
                                borderColor = colors.primaryAccent,
                                leadingIconContent = {
                                    WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    ReportExporter.shareTextToWhatsApp(
                                        context = context,
                                        message = if (isEn) {
                                            "Hello ${activeTenant.fullName}, regarding unit ${unit.unitNumber} at ${property?.name ?: ""}: "
                                        } else {
                                            "مرحباً ${activeTenant.fullName}، بخصوص وحدة ${unit.unitNumber} في ${property?.name ?: ""}: "
                                        },
                                        targetPhone = activeTenant.primaryPhone
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("unit_detail_whatsapp_button")
                            )
                            UnitActionSecondaryButton(
                                text = tr("ملف المستأجر", "Profile"),
                                accentColor = colors.textPrimary,
                                borderColor = colors.border,
                                onClick = { onOpenTenantDetail(activeTenant) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("unit_detail_profile_button")
                            )
                        }
                    }
                }
            } else if (unit.statusEnum == UnitStatus.NOT_ELIGIBLE) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceSubtle,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unit_not_eligible_banner")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Block, contentDescription = null, tint = colors.textMuted)
                            Text(tr("الوحدة غير مؤهلة للتأجير", "Unit Ineligible for Lease"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                        Text(
                            tr("هذه الوحدة مستبعدة من الوحدات المتاحة للتأجير ولا تُحتسب ضمن نسبة الإشغال أو عروض التسويق.", "This unit is excluded from available units, occupancy calculations, and marketing offers."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                        if (onChangeUnitStatus != null) {
                            UnitActionPrimaryButton(
                                text = tr("إتاحة للتأجير (شاغرة)", "Make Vacant"),
                                onClick = { onChangeUnitStatus(unit, UnitStatus.VACANT) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unit_detail_make_vacant_button")
                            )
                        }
                    }
                }
            } else if (unit.statusEnum == UnitStatus.MAINTENANCE) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.errorContainer,
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unit_maintenance_banner")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Build, contentDescription = null, tint = colors.error)
                            Text(tr("الوحدة قيد الصيانة حالياً", "Unit Currently Under Maintenance"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.error)
                        }
                        Text(
                            tr("لا يمكن تسكين مستأجر جديد قبل اكتمال أعمال الصيانة وتحويل الحالة إلى شاغرة.", "A new tenant cannot be assigned until maintenance is completed and the unit is marked vacant."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onChangeUnitStatus != null) {
                                UnitActionPrimaryButton(
                                    text = tr("تعيين كشاغرة", "Mark Vacant"),
                                    onClick = { onChangeUnitStatus(unit, UnitStatus.VACANT) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("unit_detail_mark_vacant_button")
                                )
                            }
                            UnitActionSecondaryButton(
                                text = tr("تسجيل صيانة", "Log Maintenance"),
                                accentColor = colors.error,
                                borderColor = colors.error.copy(alpha = 0.5f),
                                onClick = { onAddExpenseForUnit(unit) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("unit_detail_log_maintenance_button")
                            )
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
                        Text(tr("الوحدة شاغرة حالياً", "Unit Currently Vacant"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.amberText)
                        Text(tr("لا يوجد مستأجر مرتبط بهذه الوحدة. يمكنك تسكين مستأجر جديد أو مشاركة عرض الوحدة للتأجير.", "No tenant is assigned to this unit. Assign a tenant or share this listing."), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UnitActionPrimaryButton(
                                text = tr("تسكين مستأجر", "Assign Tenant"),
                                iconVector = Icons.Rounded.PersonAdd,
                                onClick = { onAssignTenantToUnit(unit) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("unit_detail_assign_button")
                            )
                            UnitActionSecondaryButton(
                                text = tr("مشاركة العرض", "Share Offer"),
                                accentColor = colors.primaryAccent,
                                borderColor = colors.primaryAccent,
                                leadingIconContent = {
                                    WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    val pricePartEn = annualRentResolution.annualRentAmount?.let {
                                        " at ${Formatters.formatAmount(it, currency)} / year"
                                    } ?: ""
                                    val pricePartAr = annualRentResolution.annualRentAmount?.let {
                                        " بإيجار سنوي ${Formatters.formatAmount(it, currency)}"
                                    } ?: ""
                                    val msg = if (isEn) {
                                        "Unit available for rent: ${property?.name ?: ""} - Unit ${unit.unitNumber} (${formatFloorDisplay(unit.floor, lang)})$pricePartEn"
                                    } else {
                                        "وحدة متاحة للإيجار: ${property?.name ?: ""} - وحدة ${unit.unitNumber} (الدور ${unit.floor})$pricePartAr"
                                    }
                                    ReportExporter.shareTextToWhatsApp(context, msg)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("unit_detail_share_offer_button")
                            )
                        }
                    }
                }
            }
        }

        // 2A. Preserved Previous Contracts & Schedule Change Audit History
        if (contractHistory.isNotEmpty()) {
            item(key = "unit_previous_contracts_section") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unit_detail_previous_contracts_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = tr("سجل العقود السابقة وتعديلات العقد", "Previous Contracts & Lease History"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }

                        contractHistory.take(8).forEach { historyItem ->
                            when (historyItem) {
                                is UnitContractHistoryItem.PreviousTenantContract -> {
                                    val t = historyItem.tenant
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.canvasBg,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onOpenTenantDetail(t) }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = t.fullName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                StatusPill(
                                                    text = tr("عقد سابق", "Previous Lease"),
                                                    containerColor = colors.surfaceSubtle,
                                                    contentColor = colors.textMuted,
                                                    borderColor = colors.border
                                                )
                                            }
                                            Text(
                                                text = if (isEn) {
                                                    "${Formatters.formatDate(t.leaseStartMillis)} - ${Formatters.formatDate(t.leaseEndMillis)} • ${historyItem.cycle.localizedLabel("en")}"
                                                } else {
                                                    "${Formatters.formatDate(t.leaseStartMillis)} - ${Formatters.formatDate(t.leaseEndMillis)} • ${historyItem.cycle.arabicLabel}"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textMuted
                                            )
                                            historyItem.annualizedRentAmount?.let { annualHist ->
                                                Text(
                                                    text = if (isEn) {
                                                        "Annual Rent: ${Formatters.formatAmount(annualHist, currency)}"
                                                    } else {
                                                        "الإيجار السنوي السابق: ${Formatters.formatAmount(annualHist, currency)}"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.primaryAccent
                                                )
                                            }
                                            if (historyItem.preservedTotalInstallmentsCount > 0) {
                                                Text(
                                                    text = if (isEn) {
                                                        "Preserved installments: ${historyItem.preservedPaidInstallmentsCount}/${historyItem.preservedTotalInstallmentsCount} paid"
                                                    } else {
                                                        "الدفعات المحفوظة: ${historyItem.preservedPaidInstallmentsCount} مدفوعة من ${historyItem.preservedTotalInstallmentsCount}"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                            if (t.evictionReason.isNotBlank()) {
                                                Text(
                                                    text = if (isEn) "Reason: ${t.evictionReason}" else "السبب: ${t.evictionReason}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                        }
                                    }
                                }
                                is UnitContractHistoryItem.ContractAuditRecord -> {
                                    val log = historyItem.auditLog
                                    val actionLabel = when (log.actionType) {
                                        "MODIFY_OR_RENEW" -> tr("تجديد / تعديل عقد", "Contract Renewed / Modified")
                                        "TERMINATE" -> tr("إنهاء عقد", "Contract Terminated")
                                        else -> tr("تحديث جدولة", "Schedule Update")
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.canvasBg,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = listOfNotNull(
                                                        actionLabel,
                                                        historyItem.tenantName.takeIf { it.isNotBlank() }
                                                    ).joinToString(" • "),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = Formatters.formatDate(log.createdAtMillis),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                            if (historyItem.previousRentAmount != null || historyItem.newRentAmount != null) {
                                                val prevPart = historyItem.previousRentAmount?.let { Formatters.formatAmount(it, currency) } ?: "-"
                                                val newPart = historyItem.newRentAmount?.let { Formatters.formatAmount(it, currency) } ?: "-"
                                                Text(
                                                    text = if (isEn) {
                                                        "Rent: $prevPart -> $newPart" + (historyItem.previousEndIso?.let { " • Prev end: $it" } ?: "")
                                                    } else {
                                                        "الإيجار: $prevPart ← $newPart" + (historyItem.previousEndIso?.let { " • نهاية سابقة: $it" } ?: "")
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                            if (log.preservedPaidCount > 0 || log.preservedPartialCount > 0) {
                                                Text(
                                                    text = if (isEn) {
                                                        "Preserved ${log.preservedPaidCount} paid, ${log.preservedPartialCount} partial installments"
                                                    } else {
                                                        "تم الحفاظ على ${log.preservedPaidCount} دفعة مسددة و${log.preservedPartialCount} جزئية"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.primaryAccent
                                                )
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

        // 2B. Linked People & Roles + Multi-Unit Lease Groups + Imported Attachments
        if (unitLeaseGroups.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("مجموعة الإيجار المستوردة", "Imported Lease Group"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        unitLeaseGroups.forEach { group ->
                            val reminderStr = if (group.reminderHour != null && group.reminderMinute != null) {
                                String.format(java.util.Locale.US, "%02d:%02d", group.reminderHour, group.reminderMinute)
                            } else null
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(group.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    Text(
                                        text = "${Formatters.formatAmount(group.rentAmount, currency)} (${group.cycleEnum.localizedLabel(lang)})" +
                                            (group.dueDayOfMonth?.let { " • " + lLang(lang, "يوم الاستحقاق: $it", "Due day: $it") } ?: "") +
                                            (reminderStr?.let { " • " + lLang(lang, "تذكير $it", "Reminder $it") } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                    if (group.notes.isNotBlank()) {
                                        Text(group.notes, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (unitRoles.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unit_linked_roles_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = tr("الأشخاص والأدوار المرتبطة بالوحدة", "Linked People & Roles"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        unitRoles.forEach { roleEntry ->
                            val person = uiState.tenants.find { it.id == roleEntry.tenantId }
                            val displayName = roleEntry.personName.ifBlank {
                                person?.fullName ?: tr("مسؤول", "Contact")
                            }
                            val phoneToUse = roleEntry.primaryPhoneOverride.ifBlank { person?.primaryPhone.orEmpty() }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (person != null) Modifier.clickable { onOpenTenantDetail(person) } else Modifier
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                            StatusPill(
                                                text = roleEntry.roleEnum.localizedLabel(lang),
                                                containerColor = colors.primaryAccent.copy(alpha = 0.14f),
                                                contentColor = colors.primaryAccent
                                            )
                                            if (roleEntry.isPrimaryContact) {
                                                StatusPill(
                                                    text = tr("رئيسي", "Primary"),
                                                    containerColor = colors.successBg,
                                                    contentColor = colors.successText
                                                )
                                            }
                                        }
                                        if (phoneToUse.isNotBlank()) {
                                            Text(
                                                text = Formatters.formatDisplayDigits(phoneToUse),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textMuted
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (phoneToUse.isNotBlank()) {
                                            IconButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneToUse")))
                                                    }
                                                },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(Icons.Rounded.Call, contentDescription = tr("اتصال", "Call"), tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        if (roleEntry.whatsappLink.isNotBlank() || phoneToUse.isNotBlank()) {
                                            IconButton(
                                                onClick = {
                                                    val waUrl = roleEntry.whatsappLink
                                                    if (waUrl.isNotBlank()) {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                                                        }
                                                    } else {
                                                        ReportExporter.shareTextToWhatsApp(
                                                            context,
                                                            lLang(lang, "مرحباً $displayName، بخصوص الوحدة ${unit.unitNumber}.", "Hello $displayName, regarding Unit ${unit.unitNumber}."),
                                                            phoneToUse
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                WhatsAppIcon(contentDescription = tr("واتساب", "WhatsApp"), tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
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

        if (unitLegalActions.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unit_legal_actions_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Balance, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                            Text(
                                text = tr("الإجراءات القانونية المرتبطة بالوحدة (${unitLegalActions.size})", "Legal Procedures Linked to Unit (${unitLegalActions.size})"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        unitLegalActions.forEach { action ->
                            val actionTenant = uiState.tenants.find { it.id == action.tenantId }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (actionTenant != null) Modifier.clickable { onOpenTenantDetail(actionTenant) } else Modifier
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = action.title.ifBlank { action.actionTypeEnum.localizedLabel(lang) },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                actionTenant?.fullName,
                                                action.caseOrRequestNumber.takeIf { it.isNotBlank() }?.let { "#$it" }
                                            ).joinToString(" • ").ifBlank { Formatters.formatDate(action.actionDateMillis) },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted
                                        )
                                    }
                                    StatusPill(
                                        text = action.statusEnum.localizedLabel(lang),
                                        containerColor = if (action.isClosed) colors.successBg else colors.amberBackground,
                                        contentColor = if (action.isClosed) colors.successText else colors.amberText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (unitImportedAttachments.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("المرفقات المستوردة للوحدة", "Unit Imported Attachments"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        unitImportedAttachments.forEach { att ->
                            val isVerified = remember(att.id, att.validationStatus, att.localPath) {
                                att.validationStatus == "VERIFIED" && att.localPath.isNotBlank() && File(att.localPath).exists()
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isVerified) colors.canvasBg else colors.errorContainer,
                                border = BorderStroke(1.dp, if (isVerified) colors.border else colors.error.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = isVerified || att.externalUrl.isNotBlank()) {
                                        if (isVerified) {
                                            val opened = ReportExporter.openDocumentFile(context, att.localPath, att.mimeType.ifBlank { "*/*" })
                                            if (!opened) {
                                                Toast.makeText(context, lLang(lang, "تعذر فتح الملف مباشرة، جاري فتح خيارات المشاركة", "Unable to open directly, opening share sheet"), Toast.LENGTH_SHORT).show()
                                                ReportExporter.shareFile(context, File(att.localPath), att.mimeType.ifBlank { "*/*" }, att.fileName)
                                            }
                                        } else if (att.externalUrl.isNotBlank()) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(att.externalUrl)))
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            imageVector = if (isVerified) Icons.Rounded.AttachFile else Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = if (isVerified) colors.primaryAccent else colors.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(att.fileName, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = if (isVerified) att.category else att.failureReason.ifBlank { tr("تعذر تنزيل المرفق", "Failed to download attachment") },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isVerified) colors.textMuted else colors.error
                                            )
                                        }
                                    }
                                    if (isVerified || att.externalUrl.isNotBlank()) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = tr("فتح", "Open"), tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                    }
                                }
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
                    Text(
                        if (isEn) "Maintenance & Expenses (${Formatters.formatCount(unitExpenses.size)})" else "حالات الصيانة والمصاريف (${unitExpenses.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    if (unitExpenses.isNotEmpty()) {
                        Text(
                            if (isEn) "Total: ${Formatters.formatAmount(totalMaintenanceCost, currency)}" else "الإجمالي: ${Formatters.formatAmount(totalMaintenanceCost, currency)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }
                }
                UnitActionPrimaryButton(
                    text = tr("تسجيل صيانة", "Log Maint."),
                    iconVector = Icons.Rounded.Add,
                    onClick = { onAddExpenseForUnit(unit) },
                    modifier = Modifier.testTag("unit_add_maintenance_button")
                )
            }
        }

        if (unitExpenses.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Build,
                    title = tr("لا توجد حالات صيانة مسجلة للوحدة", "No Maintenance Recorded"),
                    subtitle = tr("سجّل طلبات الصيانة والإصلاحات الخاصة بهذه الوحدة لمتابعة التكاليف وحالة الإنجاز.", "Record repairs and maintenance requests for this unit to track costs."),
                    actionLabel = tr("إضافة حالة صيانة", "Add Maintenance"),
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
                                        exp.categoryEnum.localizedLabel(lang),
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
                                    text = exp.statusEnum.localizedLabel(lang),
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (exp.statusEnum != ExpenseStatus.PAID) {
                                UnitActionSecondaryButton(
                                    text = tr("اعتماد السداد والإنجاز", "Mark Paid & Completed"),
                                    accentColor = colors.primaryAccent,
                                    borderColor = colors.primaryAccent,
                                    leadingIconContent = {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                    },
                                    onClick = { onMarkExpensePaid(exp) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            IconButton(
                                onClick = { onDeleteExpense(exp) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error)
                            }
                        }
                    }
                }
            }
        }

        // 4. Unit Payment History
        if (unitPayments.isNotEmpty()) {
            item {
                Text(
                    if (isEn) "Unit Payment Receipts (${Formatters.formatCount(unitPayments.size)})" else "سجل السندات والدفعات للوحدة (${unitPayments.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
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
                            Text("${pay.categoryEnum.localizedLabel(lang)} • ${Formatters.formatDate(pay.dueDateMillis)}", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Formatters.formatAmount(uiState.resolvedClaimAmount(pay), currency), style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent)
                                PaymentStatusPill(pay.status, pay.statusEnum.localizedLabel(lang))
                            }
                            if (uiState.isCollectibleOpenClaim(pay)) {
                                IconButton(onClick = { onMarkPaymentPaid(pay) }) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = tr("تحصيل", "Collect"), tint = colors.primaryAccent)
                                }
                            } else if (pay.statusEnum == PaymentStatus.PAID) {
                                IconButton(onClick = { onExportSingleReceiptPdf(pay, false) }) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = tr("سند PDF", "Receipt PDF"), tint = colors.primaryAccent)
                                }
                            }
                            if (pay.statusEnum == PaymentStatus.PAID && onRevertPayment != null) {
                                IconButton(
                                    onClick = { pendingReversalPayment = pay },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("unit_payment_revert_${pay.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = tr("تراجع / استرداد السند", "Reverse / Refund Receipt"),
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

        item(key = "unit_bottom_spacer") { Spacer(modifier = Modifier.height(24.dp)) }
    }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surface,
            title = { Text(tr("حذف الوحدة", "Delete Unit"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Text(
                    if (isEn) "Are you sure you want to delete unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}?"
                    else "هل أنت متأكد من حذف وحدة ${unit.unitNumber}؟",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteUnit(unit)
                    onBack()
                }) { Text(tr("حذف", "Delete"), color = colors.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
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
                        if (isEn) {
                            "Reversal handler is unavailable."
                        } else {
                            "مسار التراجع غير متاح حالياً."
                        }
                    )
                }
            }
        )
    }
    }
}

@Composable
private fun UnitActionPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val colors = AppColors.current
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        modifier = modifier.height(48.dp)
    ) {
        if (iconVector != null) {
            Icon(iconVector, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UnitActionSecondaryButton(
    text: String,
    accentColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIconContent: (@Composable () -> Unit)? = null
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        modifier = modifier.height(48.dp)
    ) {
        if (leadingIconContent != null) {
            leadingIconContent()
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UnitSpecBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    highlighted: Boolean = false
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) colors.primaryAccent.copy(alpha = 0.12f) else colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) colors.primaryAccent.copy(alpha = 0.35f) else colors.border
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) colors.primaryAccent else colors.textMuted,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = if (highlighted) colors.primaryAccent else colors.textPrimary
            )
        }
    }
}
