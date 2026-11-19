package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.LeadAndTenantDedupHelper
import com.example.data.local.LeadApprovalResult
import com.example.data.local.LeadSaveResult
import com.example.data.local.LeadStatus
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.theme.AppColors
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarketingLeadsTab(
    uiState: MainUiState,
    onCreateLead: () -> Unit,
    onEditLead: (MarketingLeadEntity) -> Unit,
    onUpdateLeadStatus: (MarketingLeadEntity, LeadStatus) -> Unit,
    onDeleteLead: (MarketingLeadEntity) -> Unit,
    onApproveLead: (MarketingLeadEntity) -> Unit,
    onOpenTenantDetail: (Long) -> Unit,
    onOpenUnitDetail: (Long) -> Unit
) {
    val colors = AppColors.current
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<LeadStatus?>(null) }
    var pendingDeleteLead by remember { mutableStateOf<MarketingLeadEntity?>(null) }

    val leads = uiState.marketingLeads
    val activeCount = remember(leads) { leads.count { it.statusEnum.isActionable } }
    val approvedCount = remember(leads) { leads.count { it.isApproved } }

    val filteredLeads = remember(leads, searchQuery, statusFilter) {
        val q = searchQuery.trim()
        leads.filter { lead ->
            val matchesStatus = statusFilter == null || lead.statusEnum == statusFilter
            val matchesQuery = q.isBlank() ||
                lead.fullName.contains(q, ignoreCase = true) ||
                lead.primaryPhone.contains(q) ||
                lead.secondaryPhone.contains(q) ||
                lead.nationalIdNumber.contains(q) ||
                lead.propertyNameSnapshot.contains(q, ignoreCase = true) ||
                lead.unitNumberSnapshot.contains(q, ignoreCase = true)
            matchesStatus && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Summary Banner + Add Lead Action
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "قائمة المهتمين بالعقارات والوحدات",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "متابعة المهتمين واعتمادهم كمستأجرين مع حفظ سجل التحويل",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onCreateLead,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.testTag("add_marketing_lead_button")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("مهتم جديد", color = colors.onPrimary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LeadMetricChip(
                            label = "الإجمالي",
                            count = leads.size,
                            containerColor = colors.surface,
                            contentColor = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        LeadMetricChip(
                            label = "قيد المتابعة",
                            count = activeCount,
                            containerColor = colors.amberBackground,
                            contentColor = colors.amberText,
                            modifier = Modifier.weight(1f)
                        )
                        LeadMetricChip(
                            label = "معتمد / محول",
                            count = approvedCount,
                            containerColor = colors.successBg,
                            contentColor = colors.successText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Search field
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "بحث بالاسم، الجوال، الهوية، أو الوحدة...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted)
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lead_search_input")
                )
            }
        }

        // Status filter chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("الكل (${leads.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = colors.onPrimary,
                        labelColor = colors.textPrimary
                    ),
                    modifier = Modifier.testTag("lead_filter_ALL")
                )
                LeadStatus.entries.forEach { st ->
                    val count = leads.count { it.statusEnum == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text("${st.arabicLabel} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary,
                            labelColor = colors.textPrimary
                        ),
                        modifier = Modifier.testTag("lead_filter_${st.name}")
                    )
                }
            }
        }

        if (filteredLeads.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Person,
                    title = if (leads.isEmpty()) "لا يوجد مهتمون مسجلون بعد" else "لا توجد نتائج مطابقة للبحث",
                    subtitle = if (leads.isEmpty()) {
                        "سجل بيانات العملاء المهتمين بالعقارات والوحدات لمتابعتهم واعتمادهم كمستأجرين بضغطة زر."
                    } else {
                        "جرب تغيير كلمات البحث أو تصفية الحالة لعرض المهتمين."
                    },
                    actionLabel = if (leads.isEmpty()) "إضافة مهتم جديد" else null,
                    onActionClick = if (leads.isEmpty()) onCreateLead else null
                )
            }
        } else {
            items(filteredLeads, key = { it.id }) { lead ->
                val liveUnit = lead.unitId?.let { uid -> uiState.units.find { it.id == uid } }
                val liveProperty = (lead.propertyId ?: liveUnit?.propertyId)?.let { pid ->
                    uiState.properties.find { it.id == pid }
                }
                val convertedTenant = lead.convertedTenantId?.let { tid ->
                    uiState.tenants.find { it.id == tid }
                }

                MarketingLeadCard(
                    lead = lead,
                    liveUnit = liveUnit,
                    liveProperty = liveProperty,
                    convertedTenant = convertedTenant,
                    currency = uiState.settings.currencySymbol,
                    onEdit = { onEditLead(lead) },
                    onUpdateStatus = { newStatus -> onUpdateLeadStatus(lead, newStatus) },
                    onRequestDelete = { pendingDeleteLead = lead },
                    onApprove = { onApproveLead(lead) },
                    onOpenTenantDetail = onOpenTenantDetail,
                    onOpenUnitDetail = onOpenUnitDetail
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    pendingDeleteLead?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteLead = null },
            title = { Text("حذف سجل المهتم") },
            text = { Text("هل تريد حذف سجل المهتم \"${target.fullName}\"؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteLead(target)
                        pendingDeleteLead = null
                    }
                ) {
                    Text("حذف", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteLead = null }) {
                    Text("إلغاء", color = colors.textPrimary)
                }
            }
        )
    }
}

@Composable
private fun LeadMetricChip(
    label: String,
    count: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = Formatters.formatCount(count),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarketingLeadCard(
    lead: MarketingLeadEntity,
    liveUnit: UnitEntity?,
    liveProperty: PropertyEntity?,
    convertedTenant: TenantEntity?,
    currency: String,
    onEdit: () -> Unit,
    onUpdateStatus: (LeadStatus) -> Unit,
    onRequestDelete: () -> Unit,
    onApprove: () -> Unit,
    onOpenTenantDetail: (Long) -> Unit,
    onOpenUnitDetail: (Long) -> Unit
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val statusEnum = lead.statusEnum

    val (pillBg, pillFg, pillBorder) = when (statusEnum) {
        LeadStatus.APPROVED -> Triple(colors.successBg, colors.successText, colors.successBorder)
        LeadStatus.VIEWING_SCHEDULED -> Triple(colors.primary.copy(alpha = 0.12f), colors.primary, colors.primary.copy(alpha = 0.3f))
        LeadStatus.CONTACTED -> Triple(colors.amberBackground, colors.amberText, colors.amberBorder)
        LeadStatus.CANCELLED -> Triple(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.25f))
        LeadStatus.NEW -> Triple(colors.secondary.copy(alpha = 0.14f), colors.secondary, colors.secondary.copy(alpha = 0.35f))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(
            width = if (lead.isApproved) 1.5.dp else 1.dp,
            color = if (lead.isApproved) colors.successBorder else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lead_card_${lead.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row: Avatar, Name, Phone, Status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(pillFg.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lead.fullName.take(1).ifBlank { "م" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = pillFg
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = lead.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(lead.primaryPhone)
                                if (lead.secondaryPhone.isNotBlank()) append(" • ${lead.secondaryPhone}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (lead.nationalIdNumber.isNotBlank()) {
                            Text(
                                text = "هوية: ${lead.nationalIdNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.testTag("lead_status_pill_${lead.id}")) {
                    StatusPill(
                        text = statusEnum.arabicLabel,
                        containerColor = pillBg,
                        contentColor = pillFg,
                        borderColor = pillBorder
                    )
                }
            }

            // Requested Property & Unit Cardlet
            val propertyLabel = liveProperty?.name ?: lead.propertyNameSnapshot
            val unitLabel = liveUnit?.unitNumber ?: lead.unitNumberSnapshot
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.canvasBg,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Home, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = when {
                                    propertyLabel.isNotBlank() && unitLabel.isNotBlank() -> "$propertyLabel • وحدة $unitLabel"
                                    unitLabel.isNotBlank() -> "وحدة $unitLabel"
                                    propertyLabel.isNotBlank() -> "$propertyLabel • لم تُحدد وحدة"
                                    else -> "لم تُحدد وحدة مطلوبة بعد"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            val rentToShow = if (lead.proposedRentAmount > 0.0) lead.proposedRentAmount else liveUnit?.rentAmount ?: 0.0
                            if (rentToShow > 0.0) {
                                Text(
                                    text = "الإيجار المقترح: ${Formatters.formatAmount(rentToShow, currency)} • ${lead.cycleEnum.arabicLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                    if (liveUnit != null) {
                        val uStatus = liveUnit.statusEnum
                        val (uBg, uFg, uBrd) = when (uStatus) {
                            UnitStatus.VACANT -> Triple(colors.successBg, colors.successText, colors.successBorder)
                            UnitStatus.OCCUPIED -> Triple(colors.amberBackground, colors.amberText, colors.amberBorder)
                            UnitStatus.MAINTENANCE -> Triple(colors.primary.copy(alpha = 0.1f), colors.primary, colors.primary.copy(alpha = 0.25f))
                            UnitStatus.NOT_ELIGIBLE -> Triple(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.25f))
                        }
                        StatusPill(
                            text = uStatus.arabicLabel,
                            containerColor = uBg,
                            contentColor = uFg,
                            borderColor = uBrd
                        )
                    }
                }
            }

            if (lead.notes.isNotBlank()) {
                Text(
                    text = "ملاحظات: ${lead.notes}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            }

            // Conversion Audit Record when APPROVED
            if (lead.isApproved) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.successBg.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, colors.successBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lead_conversion_record_${lead.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = colors.successText, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "سجل الاعتماد والتحويل لمستأجر",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.successText
                            )
                        }
                        lead.approvedAtMillis?.let { ts ->
                            Text(
                                text = "تاريخ الاعتماد: ${Formatters.formatDate(ts)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary
                            )
                        }
                        val convProp = lead.convertedPropertyNameSnapshot.ifBlank { propertyLabel }
                        val convUnit = lead.convertedUnitNumberSnapshot.ifBlank { unitLabel }
                        if (convUnit.isNotBlank()) {
                            Text(
                                text = "الوحدة المرتبطة: ${if (convProp.isNotBlank()) "$convProp • " else ""}وحدة $convUnit (مؤجرة)",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary
                            )
                        }
                        if (lead.convertedTenantId != null) {
                            Text(
                                text = "المستأجر: ${convertedTenant?.fullName ?: lead.fullName} (#${lead.convertedTenantId})",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary
                            )
                        }
                        if (lead.approvalNote.isNotBlank()) {
                            Text(
                                text = "ملاحظة الاعتماد: ${lead.approvalNote}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (lead.convertedTenantId != null) {
                                OutlinedButton(
                                    onClick = { onOpenTenantDetail(lead.convertedTenantId) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.successBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_converted_tenant_${lead.id}")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = colors.successText, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ملف المستأجر", color = colors.successText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            val targetUid = lead.convertedUnitId ?: lead.unitId
                            if (targetUid != null) {
                                OutlinedButton(
                                    onClick = { onOpenUnitDetail(targetUid) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_converted_unit_${lead.id}")
                                ) {
                                    Text("عرض الوحدة", color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            } else {
                // Quick Follow-Up Status Selector for actionable/cancelled leads
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        LeadStatus.NEW,
                        LeadStatus.CONTACTED,
                        LeadStatus.VIEWING_SCHEDULED,
                        LeadStatus.CANCELLED
                    ).forEach { st ->
                        FilterChip(
                            selected = statusEnum == st,
                            onClick = { if (statusEnum != st) onUpdateStatus(st) },
                            label = { Text(st.arabicLabel, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary.copy(alpha = 0.16f),
                                selectedLabelColor = colors.primary,
                                labelColor = colors.textMuted
                            ),
                            modifier = Modifier.testTag("lead_quick_status_${lead.id}_${st.name}")
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            // Bottom Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!lead.isApproved) {
                    Button(
                        onClick = onApprove,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("approve_lead_button_${lead.id}")
                    ) {
                        Icon(Icons.Rounded.HowToReg, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اعتماد المهتم", color = colors.onPrimary, maxLines = 1)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                } else {
                    Text(
                        text = "تم الحفظ في سجل التحويل • ${Formatters.formatDate(lead.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            ReportExporter.shareTextToWhatsApp(
                                context = context,
                                message = "السلام عليكم ${lead.fullName}، بخصوص استفساركم عن ${if (unitLabel.isNotBlank()) "وحدة $unitLabel" else "العقار"}",
                                targetPhone = lead.primaryPhone
                            )
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        WhatsAppIcon(contentDescription = "واتساب المهتم", tint = colors.secondary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = {
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${lead.primaryPhone}"))
                            context.startActivity(dial)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "اتصال بالمهتم", tint = colors.primary, modifier = Modifier.size(20.dp))
                    }
                    if (!lead.isApproved) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_lead_button_${lead.id}")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "تعديل المهتم", tint = colors.primary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = onRequestDelete,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_lead_button_${lead.id}")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف المهتم", tint = colors.error, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MarketingLeadFormSheet(
    existing: MarketingLeadEntity?,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    existingLeads: List<MarketingLeadEntity>,
    existingTenants: List<TenantEntity>,
    currency: String,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (MarketingLeadEntity, (LeadSaveResult) -> Unit) -> Unit
) {
    val colors = AppColors.current
    val leasableUnits = remember(units, existing) {
        units.filter { it.statusEnum.isLeasable || it.id == existing?.unitId }
            .sortedBy { if (it.statusEnum == UnitStatus.VACANT) 0 else 1 }
    }

    var selectedUnit by remember {
        mutableStateOf(units.find { it.id == existing?.unitId })
    }
    var selectedProperty by remember {
        mutableStateOf(
            properties.find { it.id == (existing?.propertyId ?: selectedUnit?.propertyId) }
                ?: properties.firstOrNull()
        )
    }

    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var primaryPhone by remember { mutableStateOf(existing?.primaryPhone ?: "") }
    var secondaryPhone by remember { mutableStateOf(existing?.secondaryPhone ?: "") }
    var nationalIdNumber by remember { mutableStateOf(existing?.nationalIdNumber ?: "") }
    var idDocPath by remember { mutableStateOf(existing?.idDocumentPath ?: "") }
    var birthDateMillis by remember { mutableStateOf(existing?.birthDateMillis) }
    var showBirthDatePicker by remember { mutableStateOf(false) }

    var proposedRentText by remember {
        mutableStateOf(
            (existing?.proposedRentAmount?.takeIf { it > 0 } ?: selectedUnit?.rentAmount?.takeIf { it > 0 })
                ?.toInt()?.toString() ?: ""
        )
    }
    var paymentCycle by remember { mutableStateOf(existing?.cycleEnum ?: PaymentCycle.MONTHLY) }
    var brokerageFeeText by remember { mutableStateOf(existing?.brokerageFee?.takeIf { it > 0 }?.toInt()?.toString() ?: "") }
    var securityDepositText by remember { mutableStateOf(existing?.securityDeposit?.takeIf { it > 0 }?.toInt()?.toString() ?: "") }
    var earlyCancelFeeText by remember { mutableStateOf(existing?.earlyCancellationFee?.takeIf { it > 0 }?.toInt()?.toString() ?: "") }
    var leadStatus by remember {
        mutableStateOf(
            existing?.statusEnum?.takeIf { it != LeadStatus.APPROVED } ?: LeadStatus.NEW
        )
    }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Live duplicate warning
    val liveDuplicateLead = remember(primaryPhone, secondaryPhone, nationalIdNumber, existingLeads, existing) {
        LeadAndTenantDedupHelper.findDuplicateLead(
            primaryPhone = primaryPhone,
            secondaryPhone = secondaryPhone,
            nationalIdNumber = nationalIdNumber,
            existingLeads = existingLeads,
            excludeLeadId = existing?.id ?: 0L
        )
    }
    val liveDuplicateTenant = remember(primaryPhone, secondaryPhone, nationalIdNumber, existingTenants) {
        LeadAndTenantDedupHelper.findDuplicateTenant(
            primaryPhone = primaryPhone,
            secondaryPhone = secondaryPhone,
            nationalIdNumber = nationalIdNumber,
            existingTenants = existingTenants
        )
    }

    val idImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onCopyDocumentUri(uri, "lead_id") { path, _ ->
                idDocPath = path
            }
        }
    }

    val nameFocus = remember { FocusRequester() }
    val phoneFocus = remember { FocusRequester() }
    val secondaryPhoneFocus = remember { FocusRequester() }
    val nationalIdFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (existing == null) "تسجيل مهتم جديد" else "تعديل بيانات المهتم",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary
        )

        val unitOptionLabel: (UnitEntity?) -> String = { u ->
            if (u == null) "غير محددة بعد (اهتمام عام)"
            else {
                val prop = properties.find { it.id == u.propertyId }
                "${prop?.name ?: "عقار"} - وحدة ${u.unitNumber} (${u.statusEnum.arabicLabel})"
            }
        }

        EmeraldDropdownSelector(
            label = "الوحدة المطلوبة",
            selectedText = unitOptionLabel(selectedUnit),
            options = listOf<UnitEntity?>(null) + leasableUnits,
            optionLabel = unitOptionLabel,
            onSelect = { chosen ->
                selectedUnit = chosen
                if (chosen != null) {
                    selectedProperty = properties.find { it.id == chosen.propertyId } ?: selectedProperty
                    if (proposedRentText.isBlank() && chosen.rentAmount > 0) {
                        proposedRentText = chosen.rentAmount.toInt().toString()
                    }
                }
            },
            leadingIcon = Icons.Rounded.Home,
            testTag = "lead_form_unit_dropdown"
        )

        if (selectedUnit == null && properties.isNotEmpty()) {
            EmeraldDropdownSelector(
                label = "العقار المهتم به",
                selectedText = selectedProperty?.name ?: "اختر العقار",
                options = properties,
                optionLabel = { "${it.name} (${it.location})" },
                onSelect = { selectedProperty = it },
                leadingIcon = Icons.Rounded.Apartment
            )
        }

        EmeraldTextField(
            value = fullName,
            onValueChange = { fullName = it; errorMsg = null },
            label = "اسم المهتم الكامل",
            placeholder = "الاسم الثلاثي أو الرباعي",
            required = true,
            leadingIcon = Icons.Rounded.Person,
            imeAction = ImeAction.Next,
            focusRequester = nameFocus,
            nextFocusRequester = phoneFocus,
            testTag = "lead_form_name_input"
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EmeraldTextField(
                value = primaryPhone,
                onValueChange = { primaryPhone = it; errorMsg = null },
                label = "الجوال الأساسي",
                placeholder = "05XXXXXXXX",
                required = true,
                keyboardType = KeyboardType.Phone,
                leadingIcon = Icons.Rounded.Phone,
                imeAction = ImeAction.Next,
                focusRequester = phoneFocus,
                nextFocusRequester = secondaryPhoneFocus,
                modifier = Modifier.weight(1f),
                testTag = "lead_form_phone_input"
            )
            EmeraldTextField(
                value = secondaryPhone,
                onValueChange = { secondaryPhone = it; errorMsg = null },
                label = "جوال إضافي",
                placeholder = "05XXXXXXXX",
                keyboardType = KeyboardType.Phone,
                leadingIcon = Icons.Rounded.PhoneInTalk,
                imeAction = ImeAction.Next,
                focusRequester = secondaryPhoneFocus,
                nextFocusRequester = nationalIdFocus,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            EmeraldTextField(
                value = nationalIdNumber,
                onValueChange = { nationalIdNumber = it; errorMsg = null },
                label = "رقم الهوية",
                placeholder = "10XXXXXXXX",
                keyboardType = KeyboardType.Number,
                leadingIcon = Icons.Rounded.Badge,
                imeAction = ImeAction.Next,
                focusRequester = nationalIdFocus,
                nextFocusRequester = rentFocus,
                modifier = Modifier.weight(1f),
                testTag = "lead_form_national_id_input"
            )
            OutlinedButton(
                onClick = {
                    idImagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (idDocPath.isNotBlank()) colors.successBorder else colors.primary),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(
                    imageVector = if (idDocPath.isNotBlank()) Icons.Rounded.CheckCircle else Icons.Rounded.Image,
                    contentDescription = "صورة الهوية",
                    tint = if (idDocPath.isNotBlank()) colors.successText else colors.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (idDocPath.isNotBlank()) "الهوية ✓" else "صورة الهوية", color = colors.textPrimary)
            }
        }

        if (liveDuplicateLead != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.errorContainer,
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lead_form_duplicate_error")
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(liveDuplicateLead.second, style = MaterialTheme.typography.labelMedium, color = colors.error)
                }
            }
        } else if (liveDuplicateTenant != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.amberBackground,
                border = BorderStroke(1.dp, colors.amberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.amberText, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "تنبيه: ${liveDuplicateTenant.second}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.amberText
                    )
                }
            }
        }

        OptionalDatePickerField(
            label = "تاريخ الميلاد (اختياري)",
            dateMillis = birthDateMillis,
            onClick = { showBirthDatePicker = true },
            onClear = { birthDateMillis = null }
        )

        EmeraldDropdownSelector(
            label = "حالة الاهتمام والمتابعة",
            selectedText = leadStatus.arabicLabel,
            options = listOf(
                LeadStatus.NEW,
                LeadStatus.CONTACTED,
                LeadStatus.VIEWING_SCHEDULED,
                LeadStatus.CANCELLED
            ),
            optionLabel = { it.arabicLabel },
            onSelect = { leadStatus = it },
            leadingIcon = Icons.Rounded.Verified
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EmeraldTextField(
                value = proposedRentText,
                onValueChange = { proposedRentText = it },
                label = "الإيجار المتفق عليه ($currency)",
                placeholder = "3500",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Handshake,
                imeAction = ImeAction.Next,
                focusRequester = rentFocus,
                nextFocusRequester = notesFocus,
                modifier = Modifier.weight(1f)
            )
            EmeraldTextField(
                value = brokerageFeeText,
                onValueChange = { brokerageFeeText = it },
                label = "قيمة السعي",
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Handshake,
                imeAction = ImeAction.Next,
                modifier = Modifier.weight(1f)
            )
        }

        EmeraldDropdownSelector(
            label = "دورة السداد المقترحة",
            selectedText = paymentCycle.arabicLabel,
            options = PaymentCycle.entries,
            optionLabel = { it.arabicLabel },
            onSelect = { paymentCycle = it },
            leadingIcon = Icons.Rounded.EventRepeat
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EmeraldTextField(
                value = securityDepositText,
                onValueChange = { securityDepositText = it },
                label = "التأمين (اختياري)",
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Security,
                modifier = Modifier.weight(1f)
            )
            EmeraldTextField(
                value = earlyCancelFeeText,
                onValueChange = { earlyCancelFeeText = it },
                label = "رسوم الفسخ المبكر",
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Gavel,
                modifier = Modifier.weight(1f)
            )
        }

        EmeraldTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "ملاحظات المهتم",
            placeholder = "أوقات التفرغ للمعاينة، المتطلبات الخاصة...",
            leadingIcon = Icons.Rounded.Notes,
            imeAction = ImeAction.Done,
            focusRequester = notesFocus,
            singleLine = false,
            testTag = "lead_form_notes_input"
        )

        if (errorMsg != null) {
            Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = colors.error)
        }

        Button(
            onClick = {
                if (fullName.isBlank() || primaryPhone.isBlank()) {
                    errorMsg = "يرجى إدخال اسم المهتم ورقم الجوال الأساسي"
                    return@Button
                }
                if (liveDuplicateLead != null) {
                    errorMsg = liveDuplicateLead.second
                    return@Button
                }
                val prop = selectedUnit?.let { u -> properties.find { it.id == u.propertyId } } ?: selectedProperty
                val candidate = MarketingLeadEntity(
                    id = existing?.id ?: 0L,
                    fullName = fullName.trim(),
                    primaryPhone = primaryPhone.trim(),
                    secondaryPhone = secondaryPhone.trim(),
                    nationalIdNumber = nationalIdNumber.trim(),
                    birthDateMillis = birthDateMillis,
                    idDocumentPath = idDocPath,
                    propertyId = prop?.id,
                    propertyNameSnapshot = prop?.name ?: "",
                    unitId = selectedUnit?.id,
                    unitNumberSnapshot = selectedUnit?.unitNumber ?: "",
                    proposedRentAmount = proposedRentText.toDoubleOrNull() ?: selectedUnit?.rentAmount ?: 0.0,
                    paymentCycle = paymentCycle.name,
                    brokerageFee = brokerageFeeText.toDoubleOrNull() ?: 0.0,
                    securityDeposit = securityDepositText.toDoubleOrNull() ?: 0.0,
                    earlyCancellationFee = earlyCancelFeeText.toDoubleOrNull() ?: 0.0,
                    status = leadStatus.name,
                    notes = notes.trim(),
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
                onSave(candidate) { result ->
                    when (result) {
                        is LeadSaveResult.Success -> onDismiss()
                        is LeadSaveResult.ValidationError -> errorMsg = result.message
                        is LeadSaveResult.DuplicateLead -> errorMsg = result.reason
                        is LeadSaveResult.AlreadyApprovedLocked -> errorMsg = "هذا المهتم معتمد مسبقاً"
                    }
                }
            },
            enabled = liveDuplicateLead == null,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_lead_form_button")
        ) {
            Text(
                text = if (existing == null) "حفظ في قائمة المهتمين" else "حفظ التعديلات",
                color = colors.onPrimary,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }

    if (showBirthDatePicker) {
        val defaultBirth = birthDateMillis ?: Calendar.getInstance().apply { add(Calendar.YEAR, -30) }.timeInMillis
        EmeraldDatePickerDialog(
            title = "تاريخ الميلاد",
            initialDateMillis = defaultBirth,
            minYear = 1940,
            maxYear = 2030,
            onDismiss = { showBirthDatePicker = false },
            onConfirm = { pickedMillis ->
                birthDateMillis = pickedMillis
                showBirthDatePicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApproveLeadBottomSheet(
    lead: MarketingLeadEntity,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    existingTenants: List<TenantEntity>,
    currency: String,
    onDismiss: () -> Unit,
    onOpenExistingTenant: (Long) -> Unit,
    onConfirmApprove: (
        targetUnitId: Long?,
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        rentAmountOverride: Double?,
        paymentCycle: PaymentCycle,
        brokerageFee: Double,
        securityDeposit: Double,
        earlyCancellationFee: Double,
        approvalNote: String,
        onResult: (LeadApprovalResult) -> Unit
    ) -> Unit
) {
    val colors = AppColors.current
    val vacantUnits = remember(units) { units.filter { it.statusEnum == UnitStatus.VACANT } }
    val requestedUnit = remember(units, lead) { lead.unitId?.let { id -> units.find { it.id == id } } }
    val requestedUnitUnavailable = requestedUnit != null && requestedUnit.statusEnum != UnitStatus.VACANT

    var selectedUnit by remember {
        mutableStateOf(
            if (requestedUnit != null && requestedUnit.statusEnum == UnitStatus.VACANT) requestedUnit
            else vacantUnits.firstOrNull()
        )
    }
    var leaseStartMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var selectedMonths by remember { mutableStateOf(12) }
    var leaseEndMillis by remember {
        mutableStateOf(
            Calendar.getInstance().apply {
                timeInMillis = leaseStartMillis
                add(Calendar.MONTH, 12)
            }.timeInMillis
        )
    }
    var rentText by remember {
        val baseRent = lead.proposedRentAmount.takeIf { it > 0.0 } ?: selectedUnit?.rentAmount ?: 0.0
        mutableStateOf(if (baseRent > 0.0) baseRent.toInt().toString() else "")
    }
    var paymentCycle by remember { mutableStateOf(lead.cycleEnum) }
    var brokerageText by remember {
        mutableStateOf(lead.brokerageFee.takeIf { it > 0.0 }?.toInt()?.toString() ?: "")
    }
    var securityText by remember {
        mutableStateOf(lead.securityDeposit.takeIf { it > 0.0 }?.toInt()?.toString() ?: "")
    }
    var earlyCancelText by remember {
        mutableStateOf(lead.earlyCancellationFee.takeIf { it > 0.0 }?.toInt()?.toString() ?: "")
    }
    var approvalNote by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var duplicateTenantId by remember { mutableStateOf<Long?>(null) }
    var showDateTarget by remember { mutableStateOf<String?>(null) }

    val preDetectedDupTenant = remember(lead, existingTenants) {
        LeadAndTenantDedupHelper.findDuplicateTenant(
            primaryPhone = lead.primaryPhone,
            secondaryPhone = lead.secondaryPhone,
            nationalIdNumber = lead.nationalIdNumber,
            existingTenants = existingTenants
        )
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "اعتماد المهتم وتحويله لمستأجر",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary
        )

        // Lead summary
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.canvasBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(lead.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text("الجوال: ${lead.primaryPhone}", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                if (lead.nationalIdNumber.isNotBlank()) {
                    Text("رقم الهوية: ${lead.nationalIdNumber}", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                }
            }
        }

        if (preDetectedDupTenant != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.errorContainer,
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("approve_duplicate_tenant_banner")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "منع التكرار: ${preDetectedDupTenant.second}",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.error
                        )
                    }
                    TextButton(onClick = { onOpenExistingTenant(preDetectedDupTenant.first.id) }) {
                        Text("فتح ملف المستأجر المسجل", color = colors.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (requestedUnitUnavailable) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.amberBackground,
                border = BorderStroke(1.dp, colors.amberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.amberText, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "الوحدة المطلوبة (${requestedUnit?.unitNumber}) حالتها حالياً «${requestedUnit?.statusEnum?.arabicLabel}». اختر وحدة شاغرة بديلة أدناه.",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.amberText
                    )
                }
            }
        }

        if (vacantUnits.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.errorContainer,
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "لا توجد وحدات شاغرة متاحة للتأجير حالياً. يرجى إضافة وحدة شاغرة أو إخلاء وحدة قائمة أولاً.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            val unitLabel: (UnitEntity?) -> String = { u ->
                if (u == null) "اختر الوحدة الشاغرة"
                else {
                    val prop = properties.find { it.id == u.propertyId }
                    "${prop?.name ?: "عقار"} - وحدة ${u.unitNumber} (${Formatters.formatAmount(u.rentAmount, currency)})"
                }
            }
            EmeraldDropdownSelector(
                label = "الوحدة الشاغرة للربط والتأجير",
                selectedText = unitLabel(selectedUnit),
                options = vacantUnits,
                optionLabel = { u -> unitLabel(u) },
                onSelect = { chosen ->
                    selectedUnit = chosen
                    if (rentText.isBlank() && chosen.rentAmount > 0.0) {
                        rentText = chosen.rentAmount.toInt().toString()
                    }
                    errorMsg = null
                },
                required = true,
                leadingIcon = Icons.Rounded.Home,
                testTag = "approve_lead_unit_dropdown"
            )
        }

        // Contract duration quick presets
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("مدة العقد وتواريخ الإيجار", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("3 أشهر" to 3, "6 أشهر" to 6, "سنة" to 12, "سنتان" to 24).forEach { (lbl, months) ->
                    FilterChip(
                        selected = selectedMonths == months,
                        onClick = {
                            selectedMonths = months
                            leaseEndMillis = Calendar.getInstance().apply {
                                timeInMillis = leaseStartMillis
                                add(Calendar.MONTH, months)
                            }.timeInMillis
                        },
                        label = { Text(lbl) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary,
                            labelColor = colors.textPrimary
                        )
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DatePickerField(
                    label = "بداية العقد",
                    dateMillis = leaseStartMillis,
                    onClick = { showDateTarget = "START" },
                    modifier = Modifier.weight(1f)
                )
                DatePickerField(
                    label = "نهاية العقد",
                    dateMillis = leaseEndMillis,
                    onClick = { showDateTarget = "END" },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EmeraldTextField(
                value = rentText,
                onValueChange = { rentText = it; errorMsg = null },
                label = "قيمة الإيجار ($currency)",
                placeholder = "3500",
                required = true,
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Handshake,
                modifier = Modifier.weight(1f),
                testTag = "approve_lead_rent_input"
            )
            EmeraldTextField(
                value = brokerageText,
                onValueChange = { brokerageText = it },
                label = "السعي",
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Handshake,
                modifier = Modifier.weight(1f)
            )
        }

        EmeraldDropdownSelector(
            label = "دورة السداد",
            selectedText = paymentCycle.arabicLabel,
            options = PaymentCycle.entries,
            optionLabel = { it.arabicLabel },
            onSelect = { paymentCycle = it },
            leadingIcon = Icons.Rounded.EventRepeat
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EmeraldTextField(
                value = securityText,
                onValueChange = { securityText = it },
                label = "التأمين",
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Security,
                modifier = Modifier.weight(1f)
            )
            EmeraldTextField(
                value = earlyCancelText,
                onValueChange = { earlyCancelText = it },
                label = "رسوم الفسخ المبكر",
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Gavel,
                modifier = Modifier.weight(1f)
            )
        }

        EmeraldTextField(
            value = approvalNote,
            onValueChange = { approvalNote = it },
            label = "ملاحظة الاعتماد والتحويل (اختياري)",
            placeholder = "مثال: تم تسليم المفاتيح وتوثيق العقد",
            leadingIcon = Icons.Rounded.Notes,
            imeAction = ImeAction.Done,
            singleLine = false,
            testTag = "approve_lead_note_input"
        )

        // Info summary of automated actions
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.primary.copy(alpha = 0.07f),
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "الإجراءات التلقائية عند التأكيد:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary
                )
                Text("• ربط المهتم بالوحدة المحددة وتحويل بياناته لمستأجر جديد", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                Text("• تحديث حالة الوحدة تلقائياً إلى «مؤجرة»", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                Text("• حفظ بيانات المهتم وسجل التحويل وعدم تكرار السجلات", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
            }
        }

        if (errorMsg != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.errorContainer,
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = colors.error)
                    duplicateTenantId?.let { tid ->
                        TextButton(onClick = { onOpenExistingTenant(tid) }) {
                            Text("فتح ملف المستأجر الموجود", color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                val chosenUnit = selectedUnit
                if (chosenUnit == null) {
                    errorMsg = "يرجى اختيار وحدة شاغرة للربط"
                    return@Button
                }
                val parsedRent = rentText.toDoubleOrNull() ?: chosenUnit.rentAmount
                if (parsedRent <= 0.0) {
                    errorMsg = "يرجى إدخال قيمة إيجار صحيحة أكبر من صفر"
                    return@Button
                }
                onConfirmApprove(
                    chosenUnit.id,
                    leaseStartMillis,
                    leaseEndMillis,
                    parsedRent,
                    paymentCycle,
                    brokerageText.toDoubleOrNull() ?: 0.0,
                    securityText.toDoubleOrNull() ?: 0.0,
                    earlyCancelText.toDoubleOrNull() ?: 0.0,
                    approvalNote
                ) { result ->
                    when (result) {
                        is LeadApprovalResult.Success -> onDismiss()
                        is LeadApprovalResult.ValidationError -> errorMsg = result.message
                        is LeadApprovalResult.DuplicateLead -> errorMsg = result.reason
                        is LeadApprovalResult.DuplicateTenant -> {
                            errorMsg = result.reason
                            duplicateTenantId = result.existingTenant.id
                        }
                        is LeadApprovalResult.AlreadyApproved -> errorMsg = "تم اعتماد هذا المهتم مسبقاً"
                        is LeadApprovalResult.UnitNotAvailable -> errorMsg = result.reason
                    }
                }
            },
            enabled = vacantUnits.isNotEmpty() && preDetectedDupTenant == null,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("confirm_approve_lead_button")
        ) {
            Icon(Icons.Rounded.HowToReg, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("تأكيد الاعتماد والتحويل لمستأجر", color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
        }
    }

    showDateTarget?.let { target ->
        EmeraldDatePickerDialog(
            title = if (target == "START") "بداية العقد" else "نهاية العقد",
            initialDateMillis = if (target == "START") leaseStartMillis else leaseEndMillis,
            onDismiss = { showDateTarget = null },
            onConfirm = { picked ->
                if (target == "START") {
                    leaseStartMillis = picked
                    if (selectedMonths > 0) {
                        leaseEndMillis = Calendar.getInstance().apply {
                            timeInMillis = picked
                            add(Calendar.MONTH, selectedMonths)
                        }.timeInMillis
                    }
                } else {
                    leaseEndMillis = picked
                    selectedMonths = 0
                }
                showDateTarget = null
            }
        )
    }
}
