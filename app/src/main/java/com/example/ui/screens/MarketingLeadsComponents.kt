package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Business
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.local.TenantType
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.forms.PropertySmartSelectionField
import com.example.forms.UnitSmartSelectionField
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.domain.payments.RiyadhDate
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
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
    val lang = LocalAppLanguage.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf<LeadStatus?>(null) }
    var pendingDeleteLead by remember { mutableStateOf<MarketingLeadEntity?>(null) }
    val listState = rememberLazyListState()
    val filterRowScrollState = rememberScrollState()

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
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Summary Banner + Add Lead Action
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.primaryAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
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
                                text = tr("قائمة المهتمين بالعقارات والوحدات", "Property & Unit Leads"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = tr("متابعة المهتمين واعتمادهم كمستأجرين مع حفظ سجل التحويل", "Track leads, convert to tenants, and keep conversion audit logs"),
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
                            Text(tr("مهتم جديد", "New Lead"), color = colors.onPrimary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LeadMetricChip(
                            label = tr("الإجمالي", "Total"),
                            count = leads.size,
                            containerColor = colors.surface,
                            contentColor = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        LeadMetricChip(
                            label = tr("قيد المتابعة", "In Progress"),
                            count = activeCount,
                            containerColor = colors.amberBackground,
                            contentColor = colors.amberText,
                            modifier = Modifier.weight(1f)
                        )
                        LeadMetricChip(
                            label = tr("معتمد / محول", "Converted"),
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
                color = colors.fieldContainer,
                border = BorderStroke(1.dp, colors.inputBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            tr("بحث بالاسم، الجوال، الهوية، أو الوحدة...", "Search by name, phone, ID, or unit..."),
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
                        focusedContainerColor = colors.fieldContainer,
                        unfocusedContainerColor = colors.fieldContainer,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.primaryAccent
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
                    .horizontalScroll(filterRowScrollState),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text(tr("الكل (${leads.size})", "All (${leads.size})")) },
                    colors = emeraldFilterChipColors(),
                    border = emeraldFilterChipBorder(statusFilter == null),
                    modifier = Modifier.testTag("lead_filter_ALL")
                )
                LeadStatus.entries.forEach { st ->
                    val count = leads.count { it.statusEnum == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text("${st.localizedLabel(lang)} ($count)") },
                        colors = emeraldFilterChipColors(),
                        border = emeraldFilterChipBorder(statusFilter == st),
                        modifier = Modifier.testTag("lead_filter_${st.name}")
                    )
                }
            }
        }

        if (filteredLeads.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Person,
                    title = if (leads.isEmpty()) tr("لا يوجد مهتمون مسجلون بعد", "No leads registered yet") else tr("لا توجد نتائج مطابقة للبحث", "No matching leads found"),
                    subtitle = if (leads.isEmpty()) {
                        tr(
                            "سجل بيانات العملاء المهتمين بالعقارات والوحدات لمتابعتهم واعتمادهم كمستأجرين بضغطة زر.",
                            "Record prospective tenants to follow up and convert them into active leases with one tap."
                        )
                    } else {
                        tr("جرب تغيير كلمات البحث أو تصفية الحالة لعرض المهتمين.", "Try changing your search query or status filter.")
                    },
                    actionLabel = if (leads.isEmpty()) tr("إضافة مهتم جديد", "Add New Lead") else null,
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
            title = { Text(tr("حذف سجل المهتم", "Delete Lead Record")) },
            text = { Text(tr("هل تريد حذف سجل المهتم \"${target.fullName}\"؟", "Delete lead record \"${target.fullName}\"?")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteLead(target)
                        pendingDeleteLead = null
                    }
                ) {
                    Text(tr("حذف", "Delete"), color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteLead = null }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textPrimary)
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
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val statusEnum = lead.statusEnum

    val (pillBg, pillFg, pillBorder) = when (statusEnum) {
        LeadStatus.APPROVED -> Triple(colors.successBg, colors.successText, colors.successBorder)
        LeadStatus.VIEWING_SCHEDULED -> Triple(colors.primaryAccent.copy(alpha = 0.12f), colors.primaryAccent, colors.primaryAccent.copy(alpha = 0.3f))
        LeadStatus.CONTACTED -> Triple(colors.amberBackground, colors.amberText, colors.amberBorder)
        LeadStatus.CANCELLED -> Triple(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.25f))
        LeadStatus.NEW -> Triple(colors.secondaryAccent.copy(alpha = 0.14f), colors.secondaryAccent, colors.secondaryAccent.copy(alpha = 0.35f))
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
                            text = lead.fullName.take(1).ifBlank { tr("م", "L") },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = pillFg
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = lead.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (lead.isCompany) {
                                StatusPill(
                                    text = tr("شركة / مؤسسة", "Company"),
                                    containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                    contentColor = colors.primaryAccent,
                                    borderColor = colors.primaryAccent.copy(alpha = 0.35f)
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                append(lead.primaryPhone)
                                if (lead.extraPhones.isNotEmpty()) append(" • ${lead.extraPhones.joinToString(" • ")}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (lead.nationalIdNumber.isNotBlank()) {
                            Text(
                                text = if (lead.isCompany) {
                                    tr("سجل تجاري: ${lead.nationalIdNumber}", "CR: ${lead.nationalIdNumber}")
                                } else {
                                    tr("هوية: ${lead.nationalIdNumber}", "ID: ${lead.nationalIdNumber}")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.testTag("lead_status_pill_${lead.id}")) {
                    StatusPill(
                        text = statusEnum.localizedLabel(lang),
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
                        Icon(Icons.Rounded.Home, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = when {
                                    propertyLabel.isNotBlank() && unitLabel.isNotBlank() ->
                                        tr("$propertyLabel • وحدة $unitLabel", "$propertyLabel • Unit $unitLabel")
                                    unitLabel.isNotBlank() -> tr("وحدة $unitLabel", "Unit $unitLabel")
                                    propertyLabel.isNotBlank() ->
                                        tr("$propertyLabel • لم تُحدد وحدة", "$propertyLabel • Unit not specified")
                                    else -> tr("لم تُحدد وحدة مطلوبة بعد", "No requested unit selected yet")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            val rentToShow = if (lead.proposedRentAmount > 0.0) lead.proposedRentAmount else liveUnit?.rentAmount ?: 0.0
                            if (rentToShow > 0.0) {
                                Text(
                                    text = tr(
                                        "الإيجار المقترح: ${Formatters.formatAmount(rentToShow, currency)} • ${lead.cycleEnum.arabicLabel}",
                                        "Proposed Rent: ${Formatters.formatAmount(rentToShow, currency)} • ${lead.cycleEnum.localizedLabel(lang)}"
                                    ),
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
                            UnitStatus.MAINTENANCE -> Triple(colors.primaryAccent.copy(alpha = 0.1f), colors.primaryAccent, colors.primaryAccent.copy(alpha = 0.25f))
                            UnitStatus.NOT_ELIGIBLE -> Triple(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.25f))
                        }
                        StatusPill(
                            text = uStatus.localizedLabel(lang),
                            containerColor = uBg,
                            contentColor = uFg,
                            borderColor = uBrd
                        )
                    }
                }
            }

            if (lead.notes.isNotBlank()) {
                Text(
                    text = tr("ملاحظات: ${lead.notes}", "Notes: ${lead.notes}"),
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
                                text = tr("سجل الاعتماد والتحويل لمستأجر", "Approval & Tenant Conversion Log"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.successText
                            )
                        }
                        lead.approvedAtMillis?.let { ts ->
                            Text(
                                text = tr("تاريخ الاعتماد: ${Formatters.formatDate(ts)}", "Approved Date: ${Formatters.formatDate(ts)}"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary
                            )
                        }
                        val convProp = lead.convertedPropertyNameSnapshot.ifBlank { propertyLabel }
                        val convUnit = lead.convertedUnitNumberSnapshot.ifBlank { unitLabel }
                        if (convUnit.isNotBlank()) {
                            Text(
                                text = tr(
                                    "الوحدة المرتبطة: ${if (convProp.isNotBlank()) "$convProp • " else ""}وحدة $convUnit (مؤجرة)",
                                    "Linked Unit: ${if (convProp.isNotBlank()) "$convProp • " else ""}Unit $convUnit (Occupied)"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary
                            )
                        }
                        if (lead.convertedTenantId != null) {
                            Text(
                                text = tr(
                                    "المستأجر: ${convertedTenant?.fullName ?: lead.fullName} (#${lead.convertedTenantId})",
                                    "Tenant: ${convertedTenant?.fullName ?: lead.fullName} (#${lead.convertedTenantId})"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary
                            )
                        }
                        if (lead.approvalNote.isNotBlank()) {
                            Text(
                                text = tr("ملاحظة الاعتماد: ${lead.approvalNote}", "Approval Note: ${lead.approvalNote}"),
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
                                    Text(tr("ملف المستأجر", "Tenant Profile"), color = colors.successText, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                    Text(tr("عرض الوحدة", "View Unit"), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            label = { Text(st.localizedLabel(lang), style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surfaceSubtle,
                                selectedContainerColor = colors.primaryAccent.copy(alpha = 0.16f),
                                selectedLabelColor = colors.primaryAccent,
                                labelColor = colors.textMuted
                            ),
                            border = emeraldFilterChipBorder(statusEnum == st),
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
                        Text(tr("اعتماد المهتم", "Approve Lead"), color = colors.onPrimary, maxLines = 1)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                } else {
                    Text(
                        text = tr(
                            "تم الحفظ في سجل التحويل • ${Formatters.formatDate(lead.createdAt)}",
                            "Saved in conversion log • ${Formatters.formatDate(lead.createdAt)}"
                        ),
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
                                message = if (lang == "en") {
                                    "Hello ${lead.fullName}, regarding your inquiry about ${if (unitLabel.isNotBlank()) "Unit $unitLabel" else "the property"}"
                                } else {
                                    "السلام عليكم ${lead.fullName}، بخصوص استفساركم عن ${if (unitLabel.isNotBlank()) "وحدة $unitLabel" else "العقار"}"
                                },
                                targetPhone = lead.primaryPhone
                            )
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        WhatsAppIcon(contentDescription = tr("واتساب المهتم", "WhatsApp Lead"), tint = colors.secondaryAccent, modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = {
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${lead.primaryPhone}"))
                            context.startActivity(dial)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = tr("اتصال بالمهتم", "Call Lead"), tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                    }
                    if (!lead.isApproved) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_lead_button_${lead.id}")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = tr("تعديل المهتم", "Edit Lead"), tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = onRequestDelete,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_lead_button_${lead.id}")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف المهتم", "Delete Lead"), tint = colors.error, modifier = Modifier.size(20.dp))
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
    val lang = LocalAppLanguage.current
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

    var tenantType by remember(existing) { mutableStateOf(existing?.tenantTypeEnum ?: TenantType.INDIVIDUAL) }
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var primaryPhone by remember { mutableStateOf(existing?.primaryPhone ?: "") }
    val extraPhones = remember(existing) {
        mutableStateListOf<String>().apply {
            val initial = existing?.extraPhones.orEmpty()
            if (initial.isEmpty()) add("") else addAll(initial)
        }
    }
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

    val cleanedExtraPhones = extraPhones.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    // Live duplicate warning
    val liveDuplicateLead = remember(primaryPhone, cleanedExtraPhones, nationalIdNumber, existingLeads, existing, lang) {
        LeadAndTenantDedupHelper.findDuplicateLead(
            primaryPhone = primaryPhone,
            secondaryPhone = cleanedExtraPhones.firstOrNull().orEmpty(),
            additionalPhones = cleanedExtraPhones,
            nationalIdNumber = nationalIdNumber,
            existingLeads = existingLeads,
            excludeLeadId = existing?.id ?: 0L,
            languageCode = lang
        )
    }
    val liveDuplicateTenant = remember(primaryPhone, cleanedExtraPhones, nationalIdNumber, existingTenants, lang) {
        LeadAndTenantDedupHelper.findDuplicateTenant(
            primaryPhone = primaryPhone,
            secondaryPhone = cleanedExtraPhones.firstOrNull().orEmpty(),
            additionalPhones = cleanedExtraPhones,
            nationalIdNumber = nationalIdNumber,
            existingTenants = existingTenants,
            languageCode = lang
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
            text = if (existing == null) tr("تسجيل مهتم جديد", "Register New Lead") else tr("تعديل بيانات المهتم", "Edit Lead Details"),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary
        )

        UnitSmartSelectionField(
            label = tr("الوحدة المطلوبة", "Requested Unit"),
            units = leasableUnits,
            properties = properties,
            selectedUnitId = selectedUnit?.id,
            onSelectUnit = { chosen ->
                selectedUnit = chosen
                if (chosen != null) {
                    selectedProperty = properties.find { it.id == chosen.propertyId } ?: selectedProperty
                    if (proposedRentText.isBlank() && chosen.rentAmount > 0) {
                        proposedRentText = chosen.rentAmount.toInt().toString()
                    }
                }
            },
            allowUnassignedOption = true,
            unassignedTitle = lLang(lang, "غير محددة بعد (اهتمام عام)", "Not specified yet (general inquiry)"),
            leadingIcon = Icons.Rounded.Home,
            testTag = "lead_form_unit_dropdown"
        )

        if (selectedUnit == null && properties.isNotEmpty()) {
            PropertySmartSelectionField(
                label = tr("العقار المهتم به", "Property of Interest"),
                properties = properties,
                selectedPropertyId = selectedProperty?.id,
                onSelectProperty = { selectedProperty = it },
                placeholder = tr("اختر العقار", "Select Property"),
                leadingIcon = Icons.Rounded.Apartment,
                testTag = "lead_form_property_dropdown"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TenantType.entries.forEach { typeOption ->
                val isSelected = tenantType == typeOption
                val icon = if (typeOption == TenantType.COMPANY) Icons.Rounded.Business else Icons.Rounded.Person
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) colors.primaryAccent.copy(alpha = 0.14f) else colors.canvasBg,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) colors.primaryAccent else colors.border
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { tenantType = typeOption; errorMsg = null }
                        .testTag("lead_form_type_${typeOption.name}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) colors.primaryAccent else colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = typeOption.localizedLabel(lang),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) colors.primaryAccent else colors.textPrimary
                        )
                    }
                }
            }
        }

        EmeraldTextField(
            value = fullName,
            onValueChange = { fullName = it; errorMsg = null },
            label = if (tenantType == TenantType.COMPANY) {
                tr("اسم الشركة / المؤسسة", "Company / Entity Name")
            } else {
                tr("اسم المهتم الكامل", "Full Lead Name")
            },
            placeholder = if (tenantType == TenantType.COMPANY) {
                tr("مثال: شركة الآفاق التجارية", "e.g. Horizon Trading Co.")
            } else {
                tr("الاسم الثلاثي أو الرباعي", "Full name")
            },
            required = true,
            leadingIcon = if (tenantType == TenantType.COMPANY) Icons.Rounded.Business else Icons.Rounded.Person,
            imeAction = ImeAction.Next,
            focusRequester = nameFocus,
            nextFocusRequester = phoneFocus,
            testTag = "lead_form_name_input"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EmeraldTextField(
                value = primaryPhone,
                onValueChange = { primaryPhone = it; errorMsg = null },
                label = tr("الجوال الأساسي", "Primary Phone"),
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
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.primaryAccent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                modifier = Modifier.size(52.dp)
            ) {
                IconButton(
                    onClick = { extraPhones.add("") },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("lead_form_add_phone_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = tr("إضافة رقم جوال آخر", "Add another phone"),
                        tint = colors.primaryAccent
                    )
                }
            }
        }

        extraPhones.forEachIndexed { idx, extraPhoneVal ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmeraldTextField(
                    value = extraPhoneVal,
                    onValueChange = { extraPhones[idx] = it; errorMsg = null },
                    label = if (lang == "en") "Additional Phone #${idx + 1}" else "جوال إضافي #${idx + 1}",
                    placeholder = "05XXXXXXXX",
                    keyboardType = KeyboardType.Phone,
                    leadingIcon = Icons.Rounded.PhoneInTalk,
                    imeAction = ImeAction.Next,
                    focusRequester = if (idx == 0) secondaryPhoneFocus else null,
                    nextFocusRequester = nationalIdFocus,
                    modifier = Modifier.weight(1f),
                    testTag = "lead_form_extra_phone_input_$idx"
                )
                if (extraPhones.size > 1 || extraPhoneVal.isNotBlank()) {
                    IconButton(
                        onClick = {
                            if (extraPhones.size > 1) extraPhones.removeAt(idx)
                            else extraPhones[0] = ""
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lead_form_remove_phone_$idx")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = tr("حذف الرقم", "Remove phone"),
                            tint = colors.error
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            EmeraldTextField(
                value = nationalIdNumber,
                onValueChange = { nationalIdNumber = it; errorMsg = null },
                label = if (tenantType == TenantType.COMPANY) {
                    tr("السجل التجاري / الرقم الموحد", "CR / Unified Number")
                } else {
                    tr("رقم الهوية", "National ID")
                },
                placeholder = if (tenantType == TenantType.COMPANY) "70XXXXXXXX" else "10XXXXXXXX",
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
                border = BorderStroke(1.dp, if (idDocPath.isNotBlank()) colors.successBorder else colors.primaryAccent),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(
                    imageVector = if (idDocPath.isNotBlank()) Icons.Rounded.CheckCircle else Icons.Rounded.Image,
                    contentDescription = tr("صورة الهوية", "ID Photo"),
                    tint = if (idDocPath.isNotBlank()) colors.successText else colors.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (idDocPath.isNotBlank()) tr("الهوية ✓", "ID ✓") else tr("صورة الهوية", "ID Photo"), color = colors.textPrimary)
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
                        tr("تنبيه: ${liveDuplicateTenant.second}", "Notice: ${liveDuplicateTenant.second}"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.amberText
                    )
                }
            }
        }

        OptionalDatePickerField(
            label = tr("تاريخ الميلاد (اختياري)", "Date of Birth (Optional)"),
            dateMillis = birthDateMillis,
            onClick = { showBirthDatePicker = true },
            onClear = { birthDateMillis = null }
        )

        EmeraldDropdownSelector(
            label = tr("حالة الاهتمام والمتابعة", "Follow-up Status"),
            selectedText = leadStatus.localizedLabel(lang),
            options = listOf(
                LeadStatus.NEW,
                LeadStatus.CONTACTED,
                LeadStatus.VIEWING_SCHEDULED,
                LeadStatus.CANCELLED
            ),
            optionLabel = { it.localizedLabel(lang) },
            onSelect = { leadStatus = it },
            leadingIcon = Icons.Rounded.Verified
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EmeraldTextField(
                value = proposedRentText,
                onValueChange = { proposedRentText = it },
                label = tr("الإيجار المتفق عليه ($currency)", "Agreed Rent ($currency)"),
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
                label = tr("قيمة السعي", "Brokerage Fee"),
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Handshake,
                imeAction = ImeAction.Next,
                modifier = Modifier.weight(1f)
            )
        }

        EmeraldDropdownSelector(
            label = tr("دورة السداد المقترحة", "Proposed Payment Cycle"),
            selectedText = paymentCycle.localizedLabel(lang),
            options = PaymentCycle.entries,
            optionLabel = { it.localizedLabel(lang) },
            onSelect = { paymentCycle = it },
            leadingIcon = Icons.Rounded.EventRepeat
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EmeraldTextField(
                value = securityDepositText,
                onValueChange = { securityDepositText = it },
                label = tr("التأمين (اختياري)", "Deposit (Optional)"),
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Security,
                modifier = Modifier.weight(1f)
            )
            EmeraldTextField(
                value = earlyCancelFeeText,
                onValueChange = { earlyCancelFeeText = it },
                label = tr("رسوم الفسخ المبكر", "Early Cancel Fee"),
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Gavel,
                modifier = Modifier.weight(1f)
            )
        }

        EmeraldTextField(
            value = notes,
            onValueChange = { notes = it },
            label = tr("ملاحظات المهتم", "Lead Notes"),
            placeholder = tr("أوقات التفرغ للمعاينة، المتطلبات الخاصة...", "Preferred viewing times, special requests..."),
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
                    errorMsg = lLang(lang, "يرجى إدخال اسم المهتم ورقم الجوال الأساسي", "Please enter the lead's name and primary phone")
                    return@Button
                }
                if (tenantType == TenantType.COMPANY &&
                    nationalIdNumber.isNotBlank() &&
                    !LeadAndTenantDedupHelper.isValidCommercialRegNumber(nationalIdNumber)
                ) {
                    errorMsg = lLang(lang, "رقم السجل التجاري / الرقم الموحد يجب أن يكون 10 أرقام", "Commercial registration / unified number must be 10 digits")
                    return@Button
                }
                if (liveDuplicateLead != null) {
                    errorMsg = liveDuplicateLead.second
                    return@Button
                }
                val prop = selectedUnit?.let { u -> properties.find { it.id == u.propertyId } } ?: selectedProperty
                val desiredUnits = buildList {
                    selectedUnit?.id?.let { add(it) }
                    existing?.desiredUnitIds?.forEach { if (it !in this) add(it) }
                }
                val candidate = MarketingLeadEntity(
                    id = existing?.id ?: 0L,
                    fullName = fullName.trim(),
                    primaryPhone = primaryPhone.trim(),
                    secondaryPhone = LeadAndTenantDedupHelper.encodeExtraPhones(cleanedExtraPhones),
                    nationalIdNumber = nationalIdNumber.trim(),
                    birthDateMillis = birthDateMillis,
                    idDocumentPath = idDocPath,
                    propertyId = prop?.id,
                    propertyNameSnapshot = prop?.name ?: "",
                    unitId = selectedUnit?.id,
                    unitNumberSnapshot = selectedUnit?.unitNumber ?: "",
                    desiredUnitIdsJoined = MarketingLeadEntity.encodeDesiredUnitsAndType(desiredUnits, tenantType),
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
                        is LeadSaveResult.AlreadyApprovedLocked -> errorMsg = lLang(lang, "هذا المهتم معتمد مسبقاً", "This lead is already approved")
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
                text = if (existing == null) tr("حفظ في قائمة المهتمين", "Save to Leads List") else tr("حفظ التعديلات", "Save Changes"),
                color = colors.onPrimary,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }

    if (showBirthDatePicker) {
        val defaultBirth = birthDateMillis ?: Calendar.getInstance().apply { add(Calendar.YEAR, -30) }.timeInMillis
        EmeraldDatePickerDialog(
            title = tr("تاريخ الميلاد", "Date of Birth"),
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
    ) -> Unit,
    onConfirmApproveWithFirstDue: ((
        targetUnitId: Long?,
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        rentAmountOverride: Double?,
        paymentCycle: PaymentCycle,
        brokerageFee: Double,
        securityDeposit: Double,
        earlyCancellationFee: Double,
        approvalNote: String,
        firstDueDateMillis: Long?,
        onResult: (LeadApprovalResult) -> Unit
    ) -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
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
    var firstDueDateMillis by remember { mutableStateOf(leaseStartMillis) }
    var firstDueManuallyEdited by remember { mutableStateOf(false) }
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

    val preDetectedDupTenant = remember(lead, existingTenants, lang) {
        LeadAndTenantDedupHelper.findDuplicateTenant(
            primaryPhone = lead.primaryPhone,
            secondaryPhone = lead.extraPhones.firstOrNull().orEmpty(),
            additionalPhones = lead.extraPhones,
            nationalIdNumber = lead.nationalIdNumber,
            existingTenants = existingTenants,
            languageCode = lang
        )
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = tr("اعتماد المهتم وتحويله لمستأجر", "Approve Lead & Convert to Tenant"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        lead.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (lead.isCompany) {
                        StatusPill(
                            text = tr("شركة / مؤسسة", "Company"),
                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                            contentColor = colors.primaryAccent,
                            borderColor = colors.primaryAccent.copy(alpha = 0.35f)
                        )
                    }
                }
                Text(
                    text = buildString {
                        append(tr("الجوال: ${lead.primaryPhone}", "Phone: ${lead.primaryPhone}"))
                        if (lead.extraPhones.isNotEmpty()) append(" • ${lead.extraPhones.joinToString(" • ")}")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
                if (lead.nationalIdNumber.isNotBlank()) {
                    Text(
                        text = if (lead.isCompany) {
                            tr("السجل التجاري: ${lead.nationalIdNumber}", "CR Number: ${lead.nationalIdNumber}")
                        } else {
                            tr("رقم الهوية: ${lead.nationalIdNumber}", "National ID: ${lead.nationalIdNumber}")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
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
                            text = tr("منع التكرار: ${preDetectedDupTenant.second}", "Duplicate Prevention: ${preDetectedDupTenant.second}"),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.error
                        )
                    }
                    TextButton(onClick = { onOpenExistingTenant(preDetectedDupTenant.first.id) }) {
                        Text(tr("فتح ملف المستأجر المسجل", "Open Registered Tenant Profile"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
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
                        text = tr(
                            "الوحدة المطلوبة (${requestedUnit?.unitNumber}) حالتها حالياً «${requestedUnit?.statusEnum?.arabicLabel}». اختر وحدة شاغرة بديلة أدناه.",
                            "Requested unit (${requestedUnit?.unitNumber}) is currently «${requestedUnit?.statusEnum?.localizedLabel(lang)}». Choose an available vacant unit below."
                        ),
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
                    text = tr(
                        "لا توجد وحدات شاغرة متاحة للتأجير حالياً. يرجى إضافة وحدة شاغرة أو إخلاء وحدة قائمة أولاً.",
                        "No vacant units available for lease right now. Add a vacant unit or vacate an existing one first."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            UnitSmartSelectionField(
                label = tr("الوحدة الشاغرة للربط والتأجير", "Vacant Unit for Lease"),
                units = vacantUnits,
                properties = properties,
                selectedUnitId = selectedUnit?.id,
                onSelectUnit = { chosen ->
                    selectedUnit = chosen
                    if (chosen != null && rentText.isBlank() && chosen.rentAmount > 0.0) {
                        rentText = chosen.rentAmount.toInt().toString()
                    }
                    errorMsg = null
                },
                placeholder = lLang(lang, "اختر الوحدة الشاغرة", "Select Vacant Unit"),
                required = true,
                showRentInSubtitle = true,
                currencySymbol = currency,
                leadingIcon = Icons.Rounded.Home,
                testTag = "approve_lead_unit_dropdown"
            )
        }

        // Contract duration quick presets
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("مدة العقد وتواريخ الإيجار", "Contract Duration & Dates"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    tr("3 أشهر", "3 Months") to 3,
                    tr("6 أشهر", "6 Months") to 6,
                    tr("سنة", "1 Year") to 12,
                    tr("سنتان", "2 Years") to 24
                ).forEach { (lbl, months) ->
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
                        colors = emeraldFilterChipColors(),
                        border = emeraldFilterChipBorder(selectedMonths == months)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DatePickerField(
                    label = tr("بداية العقد", "Lease Start"),
                    dateMillis = leaseStartMillis,
                    onClick = { showDateTarget = "START" },
                    modifier = Modifier.weight(1f)
                )
                DatePickerField(
                    label = tr("نهاية العقد", "Lease End"),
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
                label = tr("قيمة الإيجار ($currency)", "Rent Amount ($currency)"),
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
                label = tr("السعي", "Brokerage"),
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Handshake,
                modifier = Modifier.weight(1f)
            )
        }

        EmeraldDropdownSelector(
            label = tr("دورة السداد", "Payment Cycle"),
            selectedText = paymentCycle.localizedLabel(lang),
            options = PaymentCycle.entries,
            optionLabel = { it.localizedLabel(lang) },
            onSelect = { paymentCycle = it },
            leadingIcon = Icons.Rounded.EventRepeat
        )

        AnimatedVisibility(visible = paymentCycle != PaymentCycle.CUSTOM) {
            DatePickerField(
                label = tr("تاريخ استحقاق أول دفعة", "First Payment Due Date"),
                dateMillis = firstDueDateMillis,
                onClick = { showDateTarget = "FIRST_DUE" },
                testTag = "approve_lead_first_due_field"
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EmeraldTextField(
                value = securityText,
                onValueChange = { securityText = it },
                label = tr("التأمين", "Deposit"),
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Security,
                modifier = Modifier.weight(1f)
            )
            EmeraldTextField(
                value = earlyCancelText,
                onValueChange = { earlyCancelText = it },
                label = tr("رسوم الفسخ المبكر", "Early Cancel Fee"),
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Gavel,
                modifier = Modifier.weight(1f)
            )
        }

        EmeraldTextField(
            value = approvalNote,
            onValueChange = { approvalNote = it },
            label = tr("ملاحظة الاعتماد والتحويل (اختياري)", "Approval & Conversion Note (Optional)"),
            placeholder = tr("مثال: تم تسليم المفاتيح وتوثيق العقد", "e.g., Keys handed over & lease documented"),
            leadingIcon = Icons.Rounded.Notes,
            imeAction = ImeAction.Done,
            singleLine = false,
            testTag = "approve_lead_note_input"
        )

        // Info summary of automated actions
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.primaryAccent.copy(alpha = 0.07f),
            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tr("الإجراءات التلقائية عند التأكيد:", "Automatic Actions on Confirm:"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
                Text(tr("• ربط المهتم بالوحدة المحددة وتحويل بياناته لمستأجر جديد", "• Link lead to selected unit and create tenant record"), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                Text(tr("• تحديث حالة الوحدة تلقائياً إلى «مؤجرة»", "• Automatically update unit status to «Occupied»"), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                Text(tr("• حفظ بيانات المهتم وسجل التحويل وعدم تكرار السجلات", "• Preserve conversion audit log without duplicate records"), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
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
                            Text(tr("فتح ملف المستأجر الموجود", "Open Existing Tenant Profile"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                val chosenUnit = selectedUnit
                if (chosenUnit == null) {
                    errorMsg = lLang(lang, "يرجى اختيار وحدة شاغرة للربط", "Please select a vacant unit")
                    return@Button
                }
                val parsedRent = rentText.toDoubleOrNull() ?: chosenUnit.rentAmount
                if (parsedRent <= 0.0) {
                    errorMsg = lLang(lang, "يرجى إدخال قيمة إيجار صحيحة أكبر من صفر", "Please enter a valid rent amount greater than zero")
                    return@Button
                }
                if (leaseEndMillis <= leaseStartMillis) {
                    errorMsg = lLang(lang, "تاريخ نهاية العقد يجب أن يكون بعد تاريخ البداية", "Lease end date must be after start date")
                    return@Button
                }
                if (paymentCycle != PaymentCycle.CUSTOM &&
                    RiyadhDate.fromEpochMillis(firstDueDateMillis) > RiyadhDate.fromEpochMillis(leaseEndMillis)
                ) {
                    errorMsg = lLang(lang, "تاريخ استحقاق أول دفعة لا يمكن أن يتجاوز تاريخ نهاية العقد", "First payment due date cannot exceed lease end date")
                    return@Button
                }
                val resultHandler: (LeadApprovalResult) -> Unit = { result ->
                    when (result) {
                        is LeadApprovalResult.Success -> onDismiss()
                        is LeadApprovalResult.ValidationError -> errorMsg = result.message
                        is LeadApprovalResult.DuplicateLead -> errorMsg = result.reason
                        is LeadApprovalResult.DuplicateTenant -> {
                            errorMsg = result.reason
                            duplicateTenantId = result.existingTenant.id
                        }
                        is LeadApprovalResult.AlreadyApproved -> errorMsg = lLang(lang, "تم اعتماد هذا المهتم مسبقاً", "This lead is already approved")
                        is LeadApprovalResult.UnitNotAvailable -> errorMsg = result.reason
                    }
                }
                val resolvedFirstDue = if (paymentCycle != PaymentCycle.CUSTOM) firstDueDateMillis else null
                if (onConfirmApproveWithFirstDue != null) {
                    onConfirmApproveWithFirstDue(
                        chosenUnit.id,
                        leaseStartMillis,
                        leaseEndMillis,
                        parsedRent,
                        paymentCycle,
                        brokerageText.toDoubleOrNull() ?: 0.0,
                        securityText.toDoubleOrNull() ?: 0.0,
                        earlyCancelText.toDoubleOrNull() ?: 0.0,
                        approvalNote,
                        resolvedFirstDue,
                        resultHandler
                    )
                } else {
                    onConfirmApprove(
                        chosenUnit.id,
                        leaseStartMillis,
                        leaseEndMillis,
                        parsedRent,
                        paymentCycle,
                        brokerageText.toDoubleOrNull() ?: 0.0,
                        securityText.toDoubleOrNull() ?: 0.0,
                        earlyCancelText.toDoubleOrNull() ?: 0.0,
                        approvalNote,
                        resultHandler
                    )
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
            Text(tr("تأكيد الاعتماد والتحويل لمستأجر", "Confirm Approval & Convert"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
        }
    }

    showDateTarget?.let { target ->
        val pickerTitle = when (target) {
            "START" -> tr("بداية العقد", "Lease Start")
            "FIRST_DUE" -> tr("تاريخ استحقاق أول دفعة", "First Payment Due Date")
            else -> tr("نهاية العقد", "Lease End")
        }
        val initialMillis = when (target) {
            "START" -> leaseStartMillis
            "FIRST_DUE" -> firstDueDateMillis
            else -> leaseEndMillis
        }
        EmeraldDatePickerDialog(
            title = pickerTitle,
            initialDateMillis = initialMillis,
            minYear = 1990,
            onDismiss = { showDateTarget = null },
            onConfirm = { picked ->
                when (target) {
                    "START" -> {
                        leaseStartMillis = picked
                        if (!firstDueManuallyEdited) {
                            firstDueDateMillis = picked
                        }
                        if (selectedMonths > 0) {
                            leaseEndMillis = Calendar.getInstance().apply {
                                timeInMillis = picked
                                add(Calendar.MONTH, selectedMonths)
                            }.timeInMillis
                        }
                    }
                    "FIRST_DUE" -> {
                        firstDueDateMillis = picked
                        firstDueManuallyEdited = true
                    }
                    else -> {
                        leaseEndMillis = picked
                        selectedMonths = 0
                    }
                }
                errorMsg = null
                showDateTarget = null
            }
        )
    }
}
