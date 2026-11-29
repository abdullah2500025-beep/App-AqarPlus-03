package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DelimitedPathCodec
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionEventEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
import com.example.data.local.LegalEventType
import com.example.data.local.PaymentEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.computeLegalLinkedDuesSummary
import com.example.domain.legal.LegalLinkBadgeState
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import java.io.File

internal enum class LegalFilterMode(val arabicLabel: String, val englishLabel: String) {
    ALL("الكل", "All"),
    ACTIVE("سارية", "Active"),
    ENFORCEMENT_EVICTION("تنفيذ وإخلاء", "Enforcement & Eviction"),
    CLOSED("مغلقة", "Closed");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

internal fun LazyListScope.tenantLegalActionsSection(
    tenant: TenantEntity,
    linkedUnits: List<UnitEntity>,
    allProperties: List<PropertyEntity>,
    allUnits: List<UnitEntity>,
    tenantInstallments: List<ScheduledInstallmentEntity>,
    tenantPayments: List<PaymentEntity>,
    legalActions: List<LegalActionEntity>,
    legalActionEvents: List<LegalActionEventEntity>,
    currency: String,
    lang: String,
    filterMode: LegalFilterMode,
    onFilterChange: (LegalFilterMode) -> Unit,
    onAddNewClick: () -> Unit,
    onEditAction: (LegalActionEntity) -> Unit,
    onAddTimelineEvent: (LegalActionEntity) -> Unit,
    onDeleteAction: (LegalActionEntity) -> Unit,
    onDeleteEvent: (LegalActionEventEntity) -> Unit,
    onExportLegalPdf: (Boolean, Boolean) -> Unit
) {
    val activeActions = legalActions.filter { !it.isClosed }
    val closedActions = legalActions.filter { it.isClosed }
    val enforcementCount = activeActions.count {
        it.actionTypeEnum == LegalActionType.ENFORCEMENT_REQUEST ||
            it.actionTypeEnum == LegalActionType.EVICTION_PROCEDURE ||
            it.statusEnum == LegalActionStatus.ENFORCEMENT_ACTIVE
    }
    val totalActiveClaimed = activeActions.sumOf { it.claimedAmount }

    val filteredActions = when (filterMode) {
        LegalFilterMode.ALL -> legalActions
        LegalFilterMode.ACTIVE -> activeActions
        LegalFilterMode.ENFORCEMENT_EVICTION -> activeActions.filter {
            it.actionTypeEnum == LegalActionType.ENFORCEMENT_REQUEST ||
                it.actionTypeEnum == LegalActionType.EVICTION_PROCEDURE ||
                it.statusEnum == LegalActionStatus.ENFORCEMENT_ACTIVE
        }
        LegalFilterMode.CLOSED -> closedActions
    }.sortedWith(compareByDescending<LegalActionEntity> { !it.isClosed }.thenByDescending { it.actionDateMillis }.thenByDescending { it.id })

    // 1. Legal Overview & Summary KPI Card + Action Controls
    item(key = "legal_summary_header") {
        LegalActionsHeaderSummaryCard(
            totalCount = legalActions.size,
            activeCount = activeActions.size,
            enforcementCount = enforcementCount,
            closedCount = closedActions.size,
            totalActiveClaimed = totalActiveClaimed,
            currency = currency,
            lang = lang,
            filterMode = filterMode,
            onFilterChange = onFilterChange,
            onAddNewClick = onAddNewClick,
            onExportLegalPdf = onExportLegalPdf
        )
    }

    if (filteredActions.isEmpty()) {
        item(key = "legal_empty_state") {
            EmptyStateCard(
                icon = Icons.Rounded.Balance,
                title = if (legalActions.isEmpty()) {
                    tr("لا توجد إجراءات قانونية مسجلة", "No Legal Procedures Recorded")
                } else {
                    tr("لا توجد إجراءات ضمن هذا التصنيف", "No Procedures Match This Filter")
                },
                subtitle = tr(
                    "يمكنك توثيق الإنذارات، المطالبات المالية، طلبات التنفيذ، إجراءات الإخلاء، والدعاوى والتسويات مع ربطها بالمستحقات والسجل الزمني.",
                    "Document notices, financial claims, enforcement petitions, evictions, lawsuits, and settlements linked to dues with a full timeline."
                ),
                actionLabel = tr("إضافة إجراء قانوني", "Add Legal Procedure"),
                onActionClick = onAddNewClick
            )
        }
    } else {
        items(filteredActions, key = { "legal_action_${it.id}" }) { action ->
            val eventsForAction = legalActionEvents
                .filter { it.legalActionId == action.id }
                .sortedWith(compareBy<LegalActionEventEntity> { it.eventDateMillis }.thenBy { it.createdAt }.thenBy { it.id })
            val resolvedUnit = action.unitId?.let { uid -> allUnits.find { it.id == uid } } ?: linkedUnits.firstOrNull()
            val resolvedProp = (action.propertyId ?: resolvedUnit?.propertyId)?.let { pid -> allProperties.find { it.id == pid } }
            val linkedDuesSummary = computeLegalLinkedDuesSummary(
                action = action,
                allInstallments = tenantInstallments,
                allPayments = tenantPayments
            )

            LegalActionCard(
                action = action,
                events = eventsForAction,
                resolvedUnit = resolvedUnit,
                resolvedProperty = resolvedProp,
                linkedDuesSummary = linkedDuesSummary,
                currency = currency,
                lang = lang,
                onEdit = { onEditAction(action) },
                onAddEvent = { onAddTimelineEvent(action) },
                onDeleteAction = { onDeleteAction(action) },
                onDeleteEvent = onDeleteEvent
            )
        }
    }
}

@Composable
private fun LegalActionsHeaderSummaryCard(
    totalCount: Int,
    activeCount: Int,
    enforcementCount: Int,
    closedCount: Int,
    totalActiveClaimed: Double,
    currency: String,
    lang: String,
    filterMode: LegalFilterMode,
    onFilterChange: (LegalFilterMode) -> Unit,
    onAddNewClick: () -> Unit,
    onExportLegalPdf: (Boolean, Boolean) -> Unit
) {
    val colors = AppColors.current
    val filterScroll = rememberScrollState()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tenant_legal_summary_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.primaryAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Balance,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = tr("الإجراءات القانونية والمطالبات", "Legal Procedures & Claims"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (lang == "en") {
                                "$totalCount total • $activeCount active • $closedCount closed"
                            } else {
                                "$totalCount إجمالي • $activeCount ساري • $closedCount مغلق"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }

            // 3 KPI Mini-Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LegalMiniKpiTile(
                    label = tr("إجراءات سارية", "Active"),
                    value = Formatters.formatCount(activeCount),
                    accent = if (activeCount > 0) colors.amberText else colors.textMuted,
                    modifier = Modifier.weight(1f)
                )
                LegalMiniKpiTile(
                    label = tr("تنفيذ / إخلاء", "Enforcement"),
                    value = Formatters.formatCount(enforcementCount),
                    accent = if (enforcementCount > 0) colors.error else colors.textMuted,
                    modifier = Modifier.weight(1f)
                )
                LegalMiniKpiTile(
                    label = tr("مطالبات سارية", "Claimed (Ref)"),
                    value = Formatters.formatAmount(totalActiveClaimed, currency),
                    accent = colors.primaryAccent,
                    modifier = Modifier.weight(1.4f)
                )
            }

            // Anti-double-debt explanatory note
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.primaryAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = tr(
                            "المبالغ المطالب بها مرجعية ومربوطة بالمستحقات دون إنشاء مديونية مزدوجة في التقارير المالية.",
                            "Claimed amounts are reference-linked to existing dues without duplicating financial debt."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }

            // Primary CTA + PDF Dossier Export Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddNewClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("add_legal_action_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("إضافة إجراء قانوني", "Add Procedure"),
                        color = colors.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { onExportLegalPdf(false, false) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.primaryAccent),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tenant_legal_export_pdf_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = tr("تصدير PDF", "Export PDF"),
                        color = colors.primaryAccent,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (totalCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onExportLegalPdf(true, false) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("مشاركة واتساب", "WhatsApp PDF"), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onExportLegalPdf(false, true) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("إرسال إيميل", "Email PDF"), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Filter Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(filterScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LegalFilterMode.entries.forEach { mode ->
                    val selected = filterMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onFilterChange(mode) },
                        label = { Text(mode.localizedLabel(lang), maxLines = 1) },
                        colors = emeraldFilterChipColors(),
                        border = emeraldFilterChipBorder(selected),
                        modifier = Modifier.testTag("legal_filter_${mode.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun LegalMiniKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.canvasBg,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun legalStatusStyle(status: LegalActionStatus): Triple<Color, Color, Color> {
    val colors = AppColors.current
    return when (status) {
        LegalActionStatus.RESOLVED_CLOSED -> Triple(colors.successBg, colors.successText, colors.successBorder)
        LegalActionStatus.CANCELLED -> Triple(colors.surfaceSubtle, colors.textMuted, colors.border)
        LegalActionStatus.ENFORCEMENT_ACTIVE -> Triple(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.35f))
        LegalActionStatus.SETTLEMENT_AGREED -> Triple(colors.primaryAccent.copy(alpha = 0.14f), colors.primaryAccent, colors.primaryAccent.copy(alpha = 0.35f))
        else -> Triple(colors.amberBackground, colors.amberText, colors.amberBorder)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegalActionCard(
    action: LegalActionEntity,
    events: List<LegalActionEventEntity>,
    resolvedUnit: UnitEntity?,
    resolvedProperty: PropertyEntity?,
    linkedDuesSummary: com.example.data.local.LegalLinkedDuesSummary,
    currency: String,
    lang: String,
    onEdit: () -> Unit,
    onAddEvent: () -> Unit,
    onDeleteAction: () -> Unit,
    onDeleteEvent: (LegalActionEventEntity) -> Unit
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var timelineExpanded by rememberSaveable(action.id) { mutableStateOf(true) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val statusEnum = action.statusEnum
    val (statusBg, statusText, statusBorder) = legalStatusStyle(statusEnum)

    val unitText = resolvedUnit?.let { formatUnitDisplayNumber(it.unitNumber, lang) }
        ?: action.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let { formatUnitDisplayNumber(it, lang) }
    val propText = resolvedProperty?.name ?: action.propertyNameSnapshot.takeIf { it.isNotBlank() }
    val hasLinkedDues = linkedDuesSummary.linkedInstallmentsCount > 0 || linkedDuesSummary.linkedPaymentsCount > 0

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, if (action.isClosed) colors.border else statusBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("legal_action_card_${action.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header: Type & Status Pills + Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = action.actionTypeEnum.localizedLabel(lang),
                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                            contentColor = colors.primaryAccent
                        )
                        StatusPill(
                            text = statusEnum.localizedLabel(lang),
                            containerColor = statusBg,
                            contentColor = statusText,
                            borderColor = statusBorder
                        )
                    }
                    Text(
                        text = action.title.ifBlank { action.actionTypeEnum.localizedLabel(lang) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
                Text(
                    text = Formatters.formatDate(action.actionDateMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }

            // Contract, Property & Unit Context Pills
            val contractUnitSummary = listOfNotNull(
                propText,
                unitText?.let { if (lang == "en") "Unit $it" else "وحدة $it" },
                action.ejarContractNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                    if (lang == "en") "Ejar #$it" else "عقد إيجار #$it"
                }
            ).joinToString(" • ")

            if (contractUnitSummary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Text(
                            text = contractUnitSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Request/Case # and Competent Authority
            if (action.caseOrRequestNumber.isNotBlank() || action.authorityName.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (action.caseOrRequestNumber.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(action.caseOrRequestNumber))
                                    Toast.makeText(
                                        context,
                                        lLang(lang, "تم نسخ رقم الطلب / القضية", "Case / Request number copied"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr("رقم الطلب / القضية", "Case / Request #"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Text(
                                        text = action.caseOrRequestNumber,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.Rounded.ContentCopy, contentDescription = tr("نسخ", "Copy"), tint = colors.primaryAccent, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                    if (action.authorityName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(tr("الجهة المختصة", "Authority"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(
                                    text = action.authorityName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Financial Period & Claimed Amount + Live Linked Dues Reconciliation
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.primaryAccent.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("الفترة المالية المشمولة", "Financial Period Covered"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            val periodStr = buildString {
                                append(action.financialPeriodLabel.ifBlank { tr("غير محددة", "Not specified") })
                                if (action.periodStartMillis != null && action.periodEndMillis != null) {
                                    append(" (${Formatters.formatDate(action.periodStartMillis)} - ${Formatters.formatDate(action.periodEndMillis)})")
                                }
                            }
                            Text(periodStr, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(tr("المبلغ المطالب به", "Claimed Amount"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            Text(
                                text = Formatters.formatAmount(action.claimedAmount, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                        }
                    }

                    if (hasLinkedDues) {
                        HorizontalDivider(color = colors.primaryAccent.copy(alpha = 0.16f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (lang == "en") {
                                    "Linked: ${linkedDuesSummary.linkedInstallmentsCount} payments • ${linkedDuesSummary.linkedPaymentsCount} receipts"
                                } else {
                                    "مربوط بـ ${linkedDuesSummary.linkedInstallmentsCount} دفعة • ${linkedDuesSummary.linkedPaymentsCount} سند"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primaryAccent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (lang == "en") {
                                    "Live Remaining: ${Formatters.formatAmount(linkedDuesSummary.totalLinkedRemainingAmount, currency)}"
                                } else {
                                    "المتبقي فعلياً: ${Formatters.formatAmount(linkedDuesSummary.totalLinkedRemainingAmount, currency)}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (linkedDuesSummary.totalLinkedRemainingAmount <= 0.01) colors.successText else colors.error
                            )
                        }
                        val progress = if (linkedDuesSummary.totalLinkedOriginalAmount > 0.0) {
                            (linkedDuesSummary.totalLinkedCollectedAmount / linkedDuesSummary.totalLinkedOriginalAmount).toFloat().coerceIn(0f, 1f)
                        } else 0f
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = colors.successText,
                            trackColor = colors.progressTrack,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }

            // Follow-up & Closure Dates
            if (action.nextFollowUpDateMillis != null || action.closedAtMillis != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    action.nextFollowUpDateMillis?.let { followMillis ->
                        StatusPill(
                            text = if (lang == "en") {
                                "Next Follow-up: ${Formatters.formatDate(followMillis)}"
                            } else {
                                "موعد المتابعة: ${Formatters.formatDate(followMillis)}"
                            },
                            containerColor = colors.amberBackground,
                            contentColor = colors.amberText,
                            borderColor = colors.amberBorder
                        )
                    }
                    action.closedAtMillis?.let { closedMillis ->
                        StatusPill(
                            text = if (lang == "en") {
                                "Closed: ${Formatters.formatDate(closedMillis)}"
                            } else {
                                "تاريخ الإغلاق: ${Formatters.formatDate(closedMillis)}"
                            },
                            containerColor = colors.successBg,
                            contentColor = colors.successText,
                            borderColor = colors.successBorder
                        )
                    }
                }
            }

            // Notes
            if (action.notes.isNotBlank()) {
                Text(
                    text = action.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            }

            // Offline Attachments
            val attachments = action.attachmentsList.filter { File(it.first).exists() }
            if (attachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("المرفقات والمستندات (${attachments.size})", "Attachments (${attachments.size})"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    attachments.forEach { (path, mime) ->
                        LegalAttachmentRow(path = path, mime = mime, lang = lang)
                    }
                }
            }

            // Chronological Timeline Section
            HorizontalDivider(color = colors.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { timelineExpanded = !timelineExpanded }
                    .padding(vertical = 4.dp)
                    .testTag("toggle_legal_timeline_${action.id}"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Timeline, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (lang == "en") "Chronological Timeline (${events.size})" else "السجل الزمني للمراحل والنتائج (${events.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
                Icon(
                    imageVector = if (timelineExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = tr("تبديل عرض السجل الزمني", "Toggle timeline"),
                    tint = colors.primaryAccent
                )
            }

            if (timelineExpanded) {
                if (events.isEmpty()) {
                    Text(
                        text = tr("لا توجد أحداث مسجلة بعد.", "No timeline events recorded yet."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        events.forEachIndexed { idx, ev ->
                            val evStatusStyle = legalStatusStyle(ev.stageStatusEnum)
                            val evAttachments = ev.attachmentsList.filter { File(it.first).exists() }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("legal_event_item_${ev.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(evStatusStyle.first),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = evStatusStyle.second
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = ev.eventTitle,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = Formatters.formatDate(ev.eventDateMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textMuted
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            StatusPill(
                                                text = ev.eventTypeEnum.localizedLabel(lang),
                                                containerColor = colors.surfaceSubtle,
                                                contentColor = colors.textPrimary
                                            )
                                            StatusPill(
                                                text = ev.stageStatusEnum.localizedLabel(lang),
                                                containerColor = evStatusStyle.first,
                                                contentColor = evStatusStyle.second
                                            )
                                        }
                                        if (ev.resultSummary.isNotBlank()) {
                                            Text(
                                                text = ev.resultSummary,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.primaryAccent
                                            )
                                        }
                                        if (ev.notes.isNotBlank()) {
                                            Text(
                                                text = ev.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textMuted
                                            )
                                        }
                                        evAttachments.forEach { (ePath, eMime) ->
                                            LegalAttachmentRow(path = ePath, mime = eMime, lang = lang)
                                        }
                                    }
                                    if (events.size > 1) {
                                        IconButton(
                                            onClick = { onDeleteEvent(ev) },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("delete_legal_event_${ev.id}")
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = tr("حذف الحدث", "Delete event"),
                                                tint = colors.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddEvent,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                        .testTag("add_legal_event_button_${action.id}")
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tr("تحديث المرحلة", "Add Stage"),
                        color = colors.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onEdit,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.primaryAccent),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 48.dp)
                        .testTag("edit_legal_action_button_${action.id}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("تعديل", "Edit"), color = colors.primaryAccent, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("delete_legal_action_button_${action.id}")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف الإجراء", "Delete procedure"), tint = colors.error, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surface,
            title = { Text(tr("حذف الإجراء القانوني", "Delete Legal Procedure"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Text(
                    tr(
                        "سيتم حذف هذا الإجراء وسجله الزمني نهائياً دون التأثير على المستحقات أو السندات المالية.",
                        "This procedure and its timeline will be permanently deleted without affecting financial dues or receipts."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteAction()
                }) {
                    Text(tr("حذف", "Delete"), color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        )
    }
}

@Composable
private fun LegalAttachmentRow(
    path: String,
    mime: String,
    lang: String
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val fileName = remember(path) { File(path).name }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.canvasBg,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                val resolvedMime = mime.ifBlank { "*/*" }
                val opened = ReportExporter.openDocumentFile(context, path, resolvedMime)
                if (!opened) {
                    Toast.makeText(
                        context,
                        lLang(lang, "تعذر فتح المستند مباشرة، جاري فتح المشاركة", "Unable to open directly, opening share sheet"),
                        Toast.LENGTH_SHORT
                    ).show()
                    ReportExporter.shareFile(context, File(path), resolvedMime, fileName)
                }
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(fileName, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.OpenInNew, contentDescription = tr("فتح المرفق", "Open attachment"), tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LegalActionFormDialog(
    tenant: TenantEntity,
    linkedUnits: List<UnitEntity>,
    allProperties: List<PropertyEntity>,
    tenantInstallments: List<ScheduledInstallmentEntity>,
    tenantPayments: List<PaymentEntity>,
    initialAction: LegalActionEntity?,
    currency: String,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (LegalActionEntity) -> Unit,
    onCopyDocumentUrisOrdered: ((List<Uri>, String, (List<Pair<String, String>>) -> Unit) -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val isEditing = initialAction != null

    var actionType by remember(initialAction) { mutableStateOf(initialAction?.actionTypeEnum ?: LegalActionType.WARNING_NOTICE) }
    var title by remember(initialAction) { mutableStateOf(initialAction?.title ?: "") }
    var selectedUnitId by remember(initialAction) { mutableStateOf(initialAction?.unitId ?: linkedUnits.firstOrNull()?.id ?: tenant.unitId) }
    var caseNumber by remember(initialAction) { mutableStateOf(initialAction?.caseOrRequestNumber ?: "") }
    var authorityName by remember(initialAction) { mutableStateOf(initialAction?.authorityName ?: "") }
    var financialPeriodLabel by remember(initialAction) { mutableStateOf(initialAction?.financialPeriodLabel ?: "") }
    var periodStartMillis by remember(initialAction) { mutableStateOf(initialAction?.periodStartMillis) }
    var periodEndMillis by remember(initialAction) { mutableStateOf(initialAction?.periodEndMillis) }
    var claimedAmountText by remember(initialAction) {
        mutableStateOf(
            if (initialAction != null && initialAction.claimedAmount > 0.0) {
                if (initialAction.claimedAmount % 1.0 == 0.0) {
                    initialAction.claimedAmount.toLong().toString()
                } else {
                    String.format(java.util.Locale.US, "%.2f", initialAction.claimedAmount)
                }
            } else {
                ""
            }
        )
    }
    var selectedInstallmentIds by remember(initialAction) {
        mutableStateOf(initialAction?.linkedInstallmentIds?.toSet() ?: emptySet())
    }
    var selectedPaymentIds by remember(initialAction) {
        mutableStateOf(initialAction?.linkedPaymentIds?.toSet() ?: emptySet())
    }
    var status by remember(initialAction) { mutableStateOf(initialAction?.statusEnum ?: LegalActionStatus.OPEN) }
    var actionDateMillis by remember(initialAction) { mutableLongStateOf(initialAction?.actionDateMillis ?: System.currentTimeMillis()) }
    var followUpDateMillis by remember(initialAction) { mutableStateOf(initialAction?.nextFollowUpDateMillis) }
    var notes by remember(initialAction) { mutableStateOf(initialAction?.notes ?: "") }
    var attachments by remember(initialAction) { mutableStateOf(initialAction?.attachmentsList ?: emptyList()) }

    var showActionDatePicker by remember { mutableStateOf(false) }
    var showFollowUpPicker by remember { mutableStateOf(false) }
    var showPeriodStartPicker by remember { mutableStateOf(false) }
    var showPeriodEndPicker by remember { mutableStateOf(false) }

    val latestAttachments by androidx.compose.runtime.rememberUpdatedState(attachments)
    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (onCopyDocumentUrisOrdered != null) {
            onCopyDocumentUrisOrdered(uris, "legal_docs") { batch ->
                if (batch.isNotEmpty()) {
                    attachments = (latestAttachments + batch).distinctBy { it.first }
                }
            }
        } else {
            val acc = MutableList<Pair<String, String>?>(uris.size) { null }
            fun step(index: Int) {
                if (index >= uris.size) {
                    val done = acc.filterNotNull()
                    if (done.isNotEmpty()) attachments = (latestAttachments + done).distinctBy { it.first }
                    return
                }
                onCopyDocumentUri(uris[index], "legal_docs") { path, mime ->
                    if (path.isNotBlank()) acc[index] = path to mime
                    step(index + 1)
                }
            }
            step(0)
        }
    }

    val openInstallments = remember(tenantInstallments) {
        tenantInstallments.filter { it.status != "CANCELLED" }.sortedBy { it.dueDateMillis }
    }
    val sortedPayments = remember(tenantPayments) {
        tenantPayments.sortedBy { it.dueDateMillis }
    }

    fun computeSuggestedFromLinkedDues(): Pair<Double, String> {
        val pickedInsts = openInstallments.filter { it.id in selectedInstallmentIds }
        val legacyCovered = pickedInsts.mapNotNull { it.legacyPaymentId }.toSet()
        val pickedPays = sortedPayments.filter { it.id in selectedPaymentIds && it.id !in legacyCovered }
        val instRemaining = pickedInsts.sumOf { ((it.expectedHalalas - it.collectedHalalas).coerceAtLeast(0L)) / 100.0 }
        val payRemaining = pickedPays.sumOf {
            if (it.status == com.example.data.local.PaymentStatus.PAID.name) 0.0 else it.amount
        }.let { rem -> if (rem > 0.0) rem else pickedPays.sumOf { it.amount } }
        val total = instRemaining + payRemaining

        val allDates = pickedInsts.map { it.dueDateMillis } + pickedPays.map { it.dueDateMillis }
        val periodText = if (allDates.isNotEmpty()) {
            val minD = allDates.minOrNull()!!
            val maxD = allDates.maxOrNull()!!
            if (minD == maxD) Formatters.formatDate(minD)
            else "${Formatters.formatDate(minD)} - ${Formatters.formatDate(maxD)}"
        } else {
            ""
        }
        return total to periodText
    }

    val authorityPresets = if (lang == "en") {
        listOf("Enforcement Court", "General Court", "Ejar Platform", "Appellate Court", "Amicable Settlement")
    } else {
        listOf("محكمة التنفيذ", "المحكمة العامة", "منصة إيجار", "محكمة الاستئناف", "تسوية ودية")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 20.dp)
            .widthIn(min = 280.dp, max = 600.dp)
            .imePadding(),
        containerColor = colors.surface,
        title = {
            Text(
                text = if (isEditing) tr("تعديل الإجراء القانوني", "Edit Legal Procedure") else tr("إضافة إجراء قانوني", "Add Legal Procedure"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EmeraldDropdownSelector(
                    label = tr("نوع الإجراء القانوني", "Procedure Type"),
                    selectedText = actionType.localizedLabel(lang),
                    options = LegalActionType.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { chosen ->
                        actionType = chosen
                        if (title.isBlank()) {
                            title = chosen.localizedLabel(lang)
                        }
                    },
                    required = true,
                    testTag = "legal_form_type_selector"
                )

                EmeraldTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = tr("عنوان الإجراء", "Procedure Title"),
                    placeholder = actionType.localizedLabel(lang),
                    testTag = "legal_form_title_input"
                )

                if (linkedUnits.isNotEmpty()) {
                    val selectedUnitObj = linkedUnits.find { it.id == selectedUnitId } ?: linkedUnits.firstOrNull()
                    EmeraldDropdownSelector(
                        label = tr("الوحدة والعقد المرتبطان", "Linked Unit & Contract"),
                        selectedText = selectedUnitObj?.let { u ->
                            val prop = allProperties.find { it.id == u.propertyId }?.name
                            listOfNotNull(prop, formatUnitDisplayNumber(u.unitNumber, lang)).joinToString(" • ")
                        } ?: tr("غير محدد", "Not selected"),
                        options = linkedUnits,
                        optionLabel = { u ->
                            val prop = allProperties.find { it.id == u.propertyId }?.name
                            listOfNotNull(prop, formatUnitDisplayNumber(u.unitNumber, lang)).joinToString(" • ")
                        },
                        onSelect = { selectedUnitId = it.id },
                        testTag = "legal_form_unit_selector"
                    )
                }

                EmeraldDropdownSelector(
                    label = tr("حالة الإجراء", "Procedure Status"),
                    selectedText = status.localizedLabel(lang),
                    options = LegalActionStatus.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { status = it },
                    required = true,
                    testTag = "legal_form_status_selector"
                )

                // Link Dues Section (Installments & Receipts)
                if (openInstallments.isNotEmpty() || sortedPayments.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.canvasBg,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(17.dp))
                                    Text(
                                        tr("ربط بالمستحقات والسندات (دون تكرار)", "Link Dues & Receipts (No Double Debt)"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                            if (openInstallments.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    openInstallments.forEach { inst ->
                                        val isPicked = inst.id in selectedInstallmentIds
                                        val rem = ((inst.expectedHalalas - inst.collectedHalalas).coerceAtLeast(0L)) / 100.0
                                        FilterChip(
                                            selected = isPicked,
                                            onClick = {
                                                selectedInstallmentIds = if (isPicked) selectedInstallmentIds - inst.id else selectedInstallmentIds + inst.id
                                            },
                                            label = {
                                                Text(
                                                    "#${inst.periodIndex} • ${Formatters.formatDate(inst.dueDateMillis)} (${Formatters.formatAmount(rem, currency)})",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            colors = emeraldFilterChipColors(),
                                            border = emeraldFilterChipBorder(isPicked),
                                            modifier = Modifier.testTag("legal_link_installment_${inst.id}")
                                        )
                                    }
                                }
                            }
                            if (sortedPayments.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    sortedPayments.forEach { pay ->
                                        val isPicked = pay.id in selectedPaymentIds
                                        FilterChip(
                                            selected = isPicked,
                                            onClick = {
                                                selectedPaymentIds = if (isPicked) selectedPaymentIds - pay.id else selectedPaymentIds + pay.id
                                            },
                                            label = {
                                                Text(
                                                    "${pay.receiptNumber} • ${Formatters.formatAmount(pay.amount, currency)} (${pay.statusEnum.localizedLabel(lang)})",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            colors = emeraldFilterChipColors(),
                                            border = emeraldFilterChipBorder(isPicked),
                                            modifier = Modifier.testTag("legal_link_payment_${pay.id}")
                                        )
                                    }
                                }
                            }
                            if (selectedInstallmentIds.isNotEmpty() || selectedPaymentIds.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        val (suggestedAmt, suggestedPeriod) = computeSuggestedFromLinkedDues()
                                        if (suggestedAmt > 0.0) {
                                            claimedAmountText = if (suggestedAmt % 1.0 == 0.0) {
                                                suggestedAmt.toLong().toString()
                                            } else {
                                                String.format(java.util.Locale.US, "%.2f", suggestedAmt)
                                            }
                                        }
                                        if (suggestedPeriod.isNotBlank()) {
                                            financialPeriodLabel = suggestedPeriod
                                        }
                                    },
                                    modifier = Modifier.testTag("legal_autofill_from_dues_button")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(tr("تعبئة المبلغ والفترة من المختار", "Auto-fill Claim & Period"), color = colors.primaryAccent)
                                }
                            }
                        }
                    }
                }

                EmeraldTextField(
                    value = financialPeriodLabel,
                    onValueChange = { financialPeriodLabel = it },
                    label = tr("الفترة المالية / أشهر الإيجار", "Financial Period / Rent Months"),
                    placeholder = tr("مثال: إيجار مارس - مايو 2026", "e.g. Mar - May 2026 Rent"),
                    testTag = "legal_form_period_input"
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionalDatePickerField(
                        label = tr("من تاريخ", "Period Start"),
                        dateMillis = periodStartMillis,
                        onClick = { showPeriodStartPicker = true },
                        onClear = { periodStartMillis = null },
                        modifier = Modifier.weight(1f)
                    )
                    OptionalDatePickerField(
                        label = tr("إلى تاريخ", "Period End"),
                        dateMillis = periodEndMillis,
                        onClick = { showPeriodEndPicker = true },
                        onClear = { periodEndMillis = null },
                        modifier = Modifier.weight(1f)
                    )
                }

                EmeraldTextField(
                    value = claimedAmountText,
                    onValueChange = { claimedAmountText = it },
                    label = if (lang == "en") "Claimed Amount ($currency)" else "المبلغ المطالب به ($currency)",
                    placeholder = "0",
                    keyboardType = KeyboardType.Decimal,
                    testTag = "legal_form_claimed_amount_input"
                )

                EmeraldTextField(
                    value = caseNumber,
                    onValueChange = { caseNumber = it },
                    label = tr("رقم الطلب / القضية", "Request / Case Number"),
                    placeholder = tr("مثال: 461029384", "e.g. 461029384"),
                    testTag = "legal_form_case_number_input"
                )

                EmeraldTextField(
                    value = authorityName,
                    onValueChange = { authorityName = it },
                    label = tr("الجهة المختصة", "Competent Authority"),
                    placeholder = tr("محكمة التنفيذ / منصة إيجار / المحكمة العامة...", "Enforcement Court / Ejar / General Court..."),
                    testTag = "legal_form_authority_input"
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    authorityPresets.forEach { preset ->
                        FilterChip(
                            selected = authorityName == preset,
                            onClick = { authorityName = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(authorityName == preset)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DatePickerField(
                        label = tr("تاريخ الإجراء", "Procedure Date"),
                        dateMillis = actionDateMillis,
                        onClick = { showActionDatePicker = true },
                        modifier = Modifier.weight(1f),
                        testTag = "legal_form_action_date"
                    )
                    OptionalDatePickerField(
                        label = tr("المتابعة القادمة", "Next Follow-up"),
                        dateMillis = followUpDateMillis,
                        onClick = { showFollowUpPicker = true },
                        onClear = { followUpDateMillis = null },
                        modifier = Modifier.weight(1f)
                    )
                }

                EmeraldTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = tr("ملاحظات وتفاصيل", "Notes & Details"),
                    singleLine = false,
                    imeAction = ImeAction.Done,
                    testTag = "legal_form_notes_input"
                )

                // Attachments Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr("المرفقات (${attachments.size})", "Attachments (${attachments.size})"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    TextButton(onClick = { attachmentPicker.launch(arrayOf("application/pdf", "image/*")) }) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("إرفاق مستند", "Attach File"), color = colors.primaryAccent)
                    }
                }
                attachments.forEachIndexed { idx, (path, _) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(File(path).name, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { attachments = attachments.filterIndexed { i, _ -> i != idx } }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Remove"), tint = colors.error, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosenUnit = linkedUnits.find { it.id == selectedUnitId } ?: linkedUnits.firstOrNull()
                    val resolvedPropId = chosenUnit?.propertyId ?: initialAction?.propertyId ?: tenant.propertyId
                    val resolvedPropName = allProperties.find { it.id == resolvedPropId }?.name ?: initialAction?.propertyNameSnapshot.orEmpty()
                    val claimedAmt = claimedAmountText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val savedEntity = LegalActionEntity(
                        id = initialAction?.id ?: 0L,
                        tenantId = tenant.id,
                        propertyId = resolvedPropId,
                        unitId = selectedUnitId,
                        leaseGroupId = initialAction?.leaseGroupId,
                        ejarContractNumberSnapshot = tenant.ejarContractNumber.ifBlank { initialAction?.ejarContractNumberSnapshot.orEmpty() },
                        unitNumberSnapshot = chosenUnit?.unitNumber ?: initialAction?.unitNumberSnapshot.orEmpty(),
                        propertyNameSnapshot = resolvedPropName,
                        actionType = actionType.name,
                        title = title.trim().ifBlank { actionType.localizedLabel(lang) },
                        caseOrRequestNumber = caseNumber.trim(),
                        authorityName = authorityName.trim(),
                        financialPeriodLabel = financialPeriodLabel.trim(),
                        periodStartMillis = periodStartMillis,
                        periodEndMillis = periodEndMillis,
                        claimedAmount = claimedAmt,
                        linkedInstallmentIdsJoined = selectedInstallmentIds.sorted().joinToString(","),
                        linkedPaymentIdsJoined = selectedPaymentIds.sorted().joinToString(","),
                        status = status.name,
                        actionDateMillis = actionDateMillis,
                        nextFollowUpDateMillis = followUpDateMillis,
                        closedAtMillis = if (status.isClosedState) (initialAction?.closedAtMillis ?: System.currentTimeMillis()) else null,
                        notes = notes.trim(),
                        attachmentsJoined = DelimitedPathCodec.encodePathMimePairs(attachments),
                        createdAt = initialAction?.createdAt ?: System.currentTimeMillis()
                    )
                    onSave(savedEntity)
                },
                modifier = Modifier.testTag("legal_form_save_button")
            ) {
                Text(tr("حفظ الإجراء", "Save"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
            }
        }
    )

    if (showActionDatePicker) {
        EmeraldDatePickerDialog(
            title = tr("تاريخ الإجراء", "Procedure Date"),
            initialDateMillis = actionDateMillis,
            onDismiss = { showActionDatePicker = false },
            onConfirm = { picked ->
                actionDateMillis = picked
                showActionDatePicker = false
            }
        )
    }
    if (showFollowUpPicker) {
        EmeraldDatePickerDialog(
            title = tr("موعد المتابعة القادم", "Next Follow-up Date"),
            initialDateMillis = followUpDateMillis ?: System.currentTimeMillis(),
            onDismiss = { showFollowUpPicker = false },
            onConfirm = { picked ->
                followUpDateMillis = picked
                showFollowUpPicker = false
            }
        )
    }
    if (showPeriodStartPicker) {
        EmeraldDatePickerDialog(
            title = tr("بداية الفترة المالية", "Period Start Date"),
            initialDateMillis = periodStartMillis ?: System.currentTimeMillis(),
            onDismiss = { showPeriodStartPicker = false },
            onConfirm = { picked ->
                periodStartMillis = picked
                showPeriodStartPicker = false
            }
        )
    }
    if (showPeriodEndPicker) {
        EmeraldDatePickerDialog(
            title = tr("نهاية الفترة المالية", "Period End Date"),
            initialDateMillis = periodEndMillis ?: System.currentTimeMillis(),
            onDismiss = { showPeriodEndPicker = false },
            onConfirm = { picked ->
                periodEndMillis = picked
                showPeriodEndPicker = false
            }
        )
    }
}

@Composable
fun LegalTimelineEventDialog(
    action: LegalActionEntity,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSaveEvent: (LegalActionEventEntity, Boolean) -> Unit,
    onCopyDocumentUrisOrdered: ((List<Uri>, String, (List<Pair<String, String>>) -> Unit) -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current

    var eventType by remember(action.id) { mutableStateOf(LegalEventType.STAGE_UPDATE) }
    var eventTitle by remember(action.id) { mutableStateOf("") }
    var stageStatus by remember(action.id) { mutableStateOf(action.statusEnum) }
    var resultSummary by remember(action.id) { mutableStateOf("") }
    var eventDateMillis by remember(action.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var nextFollowUpMillis by remember(action.id) { mutableStateOf(action.nextFollowUpDateMillis) }
    var notes by remember(action.id) { mutableStateOf("") }
    var updateParent by remember(action.id) { mutableStateOf(true) }
    var attachments by remember(action.id) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showFollowUpPicker by remember { mutableStateOf(false) }

    val latestEventAttachments by androidx.compose.runtime.rememberUpdatedState(attachments)
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (onCopyDocumentUrisOrdered != null) {
            onCopyDocumentUrisOrdered(uris, "legal_event_docs") { batch ->
                if (batch.isNotEmpty()) {
                    attachments = (latestEventAttachments + batch).distinctBy { it.first }
                }
            }
        } else {
            val acc = MutableList<Pair<String, String>?>(uris.size) { null }
            fun step(index: Int) {
                if (index >= uris.size) {
                    val done = acc.filterNotNull()
                    if (done.isNotEmpty()) attachments = (latestEventAttachments + done).distinctBy { it.first }
                    return
                }
                onCopyDocumentUri(uris[index], "legal_event_docs") { path, mime ->
                    if (path.isNotBlank()) acc[index] = path to mime
                    step(index + 1)
                }
            }
            step(0)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 20.dp)
            .widthIn(min = 280.dp, max = 560.dp)
            .imePadding(),
        containerColor = colors.surface,
        title = {
            Text(
                text = tr("إضافة مرحلة / تحديث للسجل الزمني", "Add Timeline Stage / Update"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EmeraldDropdownSelector(
                    label = tr("نوع التحديث", "Event Type"),
                    selectedText = eventType.localizedLabel(lang),
                    options = LegalEventType.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { eventType = it },
                    testTag = "legal_event_type_selector"
                )
                EmeraldTextField(
                    value = eventTitle,
                    onValueChange = { eventTitle = it },
                    label = tr("عنوان الحدث / المرحلة", "Stage / Event Title"),
                    placeholder = eventType.localizedLabel(lang),
                    testTag = "legal_event_title_input"
                )
                EmeraldDropdownSelector(
                    label = tr("حالة الإجراء في هذه المرحلة", "Status at This Stage"),
                    selectedText = stageStatus.localizedLabel(lang),
                    options = LegalActionStatus.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { stageStatus = it },
                    testTag = "legal_event_status_selector"
                )
                EmeraldTextField(
                    value = resultSummary,
                    onValueChange = { resultSummary = it },
                    label = tr("النتيجة / ما تم", "Outcome / Result"),
                    placeholder = tr("مثال: تم التبليغ / صدر قرار تنفيذ / سداد جزئي...", "e.g. Served / Writ issued / Partial settlement..."),
                    testTag = "legal_event_result_input"
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DatePickerField(
                        label = tr("تاريخ الحدث", "Event Date"),
                        dateMillis = eventDateMillis,
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f)
                    )
                    OptionalDatePickerField(
                        label = tr("متابعة قادمة", "Next Follow-up"),
                        dateMillis = nextFollowUpMillis,
                        onClick = { showFollowUpPicker = true },
                        onClear = { nextFollowUpMillis = null },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = updateParent,
                        onCheckedChange = { updateParent = it },
                        colors = CheckboxDefaults.colors(checkedColor = colors.primary, checkmarkColor = colors.onPrimary)
                    )
                    Text(
                        text = tr("تحديث الحالة الحالية للإجراء القانوني تلقائياً", "Update parent procedure status automatically"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
                EmeraldTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = tr("ملاحظات", "Notes"),
                    singleLine = false,
                    imeAction = ImeAction.Done,
                    testTag = "legal_event_notes_input"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr("مرفقات المرحلة (${attachments.size})", "Stage Attachments (${attachments.size})"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    TextButton(onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("إرفاق", "Attach"), color = colors.primaryAccent)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val eventEntity = LegalActionEventEntity(
                        legalActionId = action.id,
                        tenantId = action.tenantId,
                        eventType = eventType.name,
                        eventTitle = eventTitle.trim().ifBlank { eventType.localizedLabel(lang) },
                        stageStatus = stageStatus.name,
                        resultSummary = resultSummary.trim(),
                        eventDateMillis = eventDateMillis,
                        nextFollowUpDateMillis = nextFollowUpMillis,
                        notes = notes.trim(),
                        attachmentsJoined = DelimitedPathCodec.encodePathMimePairs(attachments)
                    )
                    onSaveEvent(eventEntity, updateParent)
                },
                modifier = Modifier.testTag("legal_event_save_button")
            ) {
                Text(tr("حفظ التحديث", "Save Update"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
            }
        }
    )

    if (showDatePicker) {
        EmeraldDatePickerDialog(
            title = tr("تاريخ الحدث", "Event Date"),
            initialDateMillis = eventDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                eventDateMillis = picked
                showDatePicker = false
            }
        )
    }
    if (showFollowUpPicker) {
        EmeraldDatePickerDialog(
            title = tr("موعد المتابعة القادم", "Next Follow-up Date"),
            initialDateMillis = nextFollowUpMillis ?: System.currentTimeMillis(),
            onDismiss = { showFollowUpPicker = false },
            onConfirm = { picked ->
                nextFollowUpMillis = picked
                showFollowUpPicker = false
            }
        )
    }
}

@Composable
fun LegalLinkStatusBadge(
    state: LegalLinkBadgeState,
    modifier: Modifier = Modifier
) {
    if (state == LegalLinkBadgeState.NONE) return
    val colors = AppColors.current
    when (state) {
        LegalLinkBadgeState.ACTIVE -> StatusPill(
            text = tr("مرتبط بإجراء قانوني", "Linked to Legal"),
            containerColor = colors.amberBackground,
            contentColor = colors.amberText,
            borderColor = colors.amberBorder,
            modifier = modifier
        )
        LegalLinkBadgeState.CLOSED_ONLY -> StatusPill(
            text = tr("إجراء قانوني مغلق", "Closed Legal"),
            containerColor = colors.surfaceSubtle,
            contentColor = colors.textMuted,
            borderColor = colors.border,
            modifier = modifier
        )
        LegalLinkBadgeState.NONE -> Unit
    }
}
