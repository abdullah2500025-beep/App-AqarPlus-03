package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.TenantEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.resolvePropertyCardColors
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import java.io.File
import java.util.Calendar

private enum class TenantDetailSection(val arabicLabel: String, val englishLabel: String, val icon: ImageVector) {
    OVERVIEW("البيانات والعقد", "Profile & Lease", Icons.Rounded.Person),
    UTILITIES_NOTES("المرافق والملاحظات", "Utilities & Notes", Icons.Rounded.Bolt),
    DOCUMENTS("المستندات", "Documents", Icons.Rounded.Description),
    PAYMENTS("السندات", "Receipts", Icons.Rounded.Payments),
    ACTIONS("إجراءات العقد", "Lease Actions", Icons.Rounded.Tune);

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TenantDetailScreen(
    tenantId: Long,
    uiState: MainUiState,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onUpdateTenant: (TenantEntity) -> Unit,
    onEditTenant: (TenantEntity) -> Unit,
    onRenewContract: (TenantEntity, Long, Double) -> Unit,
    onVacateUnitWithReason: (TenantEntity, String, Boolean) -> Unit,
    onDeleteTenant: (TenantEntity) -> Unit,
    onMarkPaymentPaid: (PaymentEntity) -> Unit,
    onExportSingleReceiptPdf: (PaymentEntity, Boolean) -> Unit,
    onAddPaymentForTenant: (TenantEntity) -> Unit,
    onBack: () -> Unit,
    isRouteActive: Boolean = true
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val currency = uiState.settings.currencySymbol

    var selectedSection by remember { mutableStateOf(TenantDetailSection.OVERVIEW) }
    var showIdFullImage by remember { mutableStateOf(false) }
    var showRenewDialog by remember { mutableStateOf(false) }
    var showVacateDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val sectionStripScrollState = rememberScrollState()

    ResetOnRouteLeaveEffect(
        isRouteActive = LocalRouteActive.current && isRouteActive,
        listState = listState,
        scrollStates = listOf(sectionStripScrollState)
    ) {
        selectedSection = TenantDetailSection.OVERVIEW
        showIdFullImage = false
        showRenewDialog = false
        showVacateDialog = false
        showDeleteDialog = false
        showNotesDialog = false
    }

    val tenant = uiState.tenants.find { it.id == tenantId }
    if (tenant == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateCard(
                icon = Icons.Rounded.WarningAmber,
                title = tr("سجل المستأجر غير متاح", "Tenant Record Unavailable"),
                subtitle = tr("ربما تم حذف هذا السجل.", "This record may have been deleted."),
                actionLabel = tr("العودة", "Go Back"),
                onActionClick = onBack
            )
        }
        return
    }

    val unit = uiState.units.find { it.id == tenant.unitId }
    val property = uiState.properties.find { it.id == (unit?.propertyId ?: tenant.propertyId) }
    val customSchedules = remember(uiState.customSchedules, tenant.id) {
        uiState.customSchedules.filter { it.tenantId == tenant.id }
    }
    val tenantPayments = remember(uiState.payments, tenant.id) {
        uiState.payments.filter { it.tenantId == tenant.id }
    }
    val tenantRoles = remember(uiState.personUnitRoles, tenant.id) {
        uiState.personUnitRoles.filter { it.tenantId == tenant.id }
    }
    val tenantImportedAttachments = remember(uiState.importedAttachments, tenant.id) {
        uiState.importedAttachments.filter { it.tenantId == tenant.id }
    }

    val now = System.currentTimeMillis()
    val thirtyDays = 30L * 86_400_000L
    val isExpired = !tenant.isActive || tenant.leaseEndMillis < now
    val isExpiringSoon = tenant.isActive && tenant.leaseEndMillis >= now && (tenant.leaseEndMillis - now) <= thirtyDays

    val extraDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onCopyDocumentUri(uri, "tenant_doc") { path, mime ->
                val updatedList = (tenant.extraDocuments + (path to mime))
                    .joinToString(";;") { "${it.first}|${it.second}" }
                onUpdateTenant(tenant.copy(extraDocumentsJoined = updatedList))
            }
        }
    }

    val contractPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onCopyDocumentUri(uri, "tenant_contract") { path, mime ->
                onUpdateTenant(tenant.copy(contractDocumentPath = path, contractDocumentMime = mime))
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Compact Profile Hero Card
        item {
            val heroDaysRemaining = Formatters.daysRemaining(tenant.leaseEndMillis)
            val attachedDocsCount = (if (tenant.idDocumentPath.isNotBlank()) 1 else 0) +
                (if (tenant.contractDocumentPath.isNotBlank()) 1 else 0) +
                tenant.extraDocuments.size
            val propCardColors = resolvePropertyCardColors(
                colorEnum = property?.cardColorEnum ?: PropertyCardColor.DEFAULT,
                palette = colors
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = propCardColors.container,
                border = BorderStroke(1.dp, propCardColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(propCardColors.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tenant.fullName.take(1),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = propCardColors.accent
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = tenant.fullName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (property != null && property.imagePath.isNotBlank()) {
                                        PropertyAvatar(
                                            imagePath = property.imagePath,
                                            accentColor = propCardColors.accent,
                                            contentDescription = property.name,
                                            size = 18.dp,
                                            cornerRadius = 5.dp
                                        )
                                    }
                                    Text(
                                        text = listOfNotNull(
                                            property?.name,
                                            unit?.let {
                                                val unitNum = formatUnitDisplayNumber(it.unitNumber, lang)
                                                if (lang == "en") "Unit $unitNum" else "وحدة $unitNum"
                                            }
                                        ).joinToString(" • ").ifBlank { lLang(lang, "غير مرتبط بوحدة حالياً", "Not currently linked to a unit") },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        when {
                            tenant.evictedAtMillis != null && !tenant.isActive ->
                                StatusPill(tr("تم الإخلاء", "Vacated"), colors.errorContainer, colors.error)
                            isExpired ->
                                StatusPill(tr("منتهي", "Expired"), colors.errorContainer, colors.error)
                            isExpiringSoon ->
                                StatusPill(tr("قريب الانتهاء", "Expiring Soon"), colors.amberBackground, colors.amberText, colors.amberBorder)
                            else ->
                                StatusPill(tr("عقد نشط", "Active Lease"), colors.successBg, colors.successText, colors.successBorder)
                        }
                    }

                    // Compact At-a-Glance Summary Strip
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = propCardColors.subtleSurface,
                        border = BorderStroke(1.dp, propCardColors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(tr("قيمة الإيجار", "Rent Amount"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(
                                    Formatters.formatAmount(tenant.rentAmount, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(tr("الدورة", "Cycle"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(tenant.cycleEnum.localizedLabel(lang), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(tr("صلاحية العقد", "Lease Validity"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(
                                    text = if (heroDaysRemaining >= 0) {
                                        if (lang == "en") "$heroDaysRemaining days" else "$heroDaysRemaining يوم"
                                    } else tr("منتهي", "Expired"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (heroDaysRemaining > 30) colors.successText else if (heroDaysRemaining >= 0) colors.amberText else colors.error
                                )
                            }
                        }
                    }

                    // Call, WhatsApp & Quick Edit Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${tenant.primaryPhone}"))
                                context.startActivity(dial)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("اتصال", "Call"), color = colors.onPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = if (lang == "en") "Hello ${tenant.fullName}, " else "مرحباً ${tenant.fullName}، ",
                                    targetPhone = tenant.primaryPhone
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("واتساب", "WhatsApp"), color = colors.primaryAccent)
                        }
                        OutlinedButton(
                            onClick = { onEditTenant(tenant) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = tr("تعديل", "Edit"), tint = colors.textPrimary, modifier = Modifier.size(17.dp))
                        }
                    }

                    // Organized Section Menu Strip
                    HorizontalDivider(color = colors.border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(sectionStripScrollState),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TenantDetailSection.entries.forEach { sec ->
                            val isSelected = selectedSection == sec
                            val badgeSuffix = when (sec) {
                                TenantDetailSection.DOCUMENTS -> if (attachedDocsCount > 0) " ($attachedDocsCount)" else ""
                                TenantDetailSection.PAYMENTS -> if (tenantPayments.isNotEmpty()) " (${tenantPayments.size})" else ""
                                else -> ""
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedSection = sec },
                                label = { Text("${sec.localizedLabel(lang)}$badgeSuffix", maxLines = 1) },
                                leadingIcon = {
                                    Icon(sec.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(isSelected),
                                modifier = Modifier.testTag("tenant_section_${sec.name}")
                            )
                        }
                    }
                }
            }
        }

        // Eviction Reason Banner if evicted (shown in OVERVIEW & ACTIONS)
        if ((selectedSection == TenantDetailSection.OVERVIEW || selectedSection == TenantDetailSection.ACTIONS) &&
            !tenant.isActive && (tenant.evictionReason.isNotBlank() || tenant.evictedAtMillis != null)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.errorContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.ExitToApp, contentDescription = null, tint = colors.error, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tr("سجل إخلاء الوحدة", "Unit Vacation Record"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.error)
                            tenant.evictedAtMillis?.let {
                                Text(
                                    if (lang == "en") "Vacated Date: ${Formatters.formatDate(it)}" else "تاريخ الإخلاء: ${Formatters.formatDate(it)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary
                                )
                            }
                            Text(
                                text = if (lang == "en") {
                                    "Reason: ${tenant.evictionReason.ifBlank { "No reason recorded" }}"
                                } else {
                                    "سبب الإخلاء: ${tenant.evictionReason.ifBlank { "لم يُسجل سبب محدد" }}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }

        if (selectedSection == TenantDetailSection.OVERVIEW) {

        // 2A. Personal & Contact Information Card (Executive 2-Column Tiles)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("البيانات الشخصية والتواصل", "Personal & Contact Information"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        TextButton(onClick = { onEditTenant(tenant) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("تعديل", "Edit"), color = colors.primaryAccent)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TenantMetricTile(
                            icon = Icons.Rounded.Phone,
                            label = tr("الجوال الأساسي", "Primary Phone"),
                            value = tenant.primaryPhone,
                            modifier = Modifier.weight(1f),
                            onCopy = {
                                clipboard.setText(AnnotatedString(tenant.primaryPhone))
                                Toast.makeText(context, lLang(lang, "تم نسخ رقم الجوال", "Phone number copied"), Toast.LENGTH_SHORT).show()
                            }
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.PhoneInTalk,
                            label = tr("جوال إضافي / طوارئ", "Secondary / Emergency"),
                            value = tenant.secondaryPhone.ifBlank { lLang(lang, "غير مسجل", "Not recorded") },
                            modifier = Modifier.weight(1f),
                            onCopy = if (tenant.secondaryPhone.isNotBlank()) {
                                {
                                    clipboard.setText(AnnotatedString(tenant.secondaryPhone))
                                    Toast.makeText(context, lLang(lang, "تم نسخ الرقم الإضافي", "Secondary phone copied"), Toast.LENGTH_SHORT).show()
                                }
                            } else null
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TenantMetricTile(
                            icon = Icons.Rounded.Badge,
                            label = tr("رقم الهوية / الإقامة", "National ID / Iqama"),
                            value = tenant.nationalIdNumber.ifBlank { lLang(lang, "غير مسجل", "Not recorded") },
                            modifier = Modifier.weight(1f),
                            onCopy = if (tenant.nationalIdNumber.isNotBlank()) {
                                {
                                    clipboard.setText(AnnotatedString(tenant.nationalIdNumber))
                                    Toast.makeText(context, lLang(lang, "تم نسخ رقم الهوية", "ID number copied"), Toast.LENGTH_SHORT).show()
                                }
                            } else null
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.Cake,
                            label = tr("تاريخ الميلاد", "Date of Birth"),
                            value = tenant.birthDateMillis?.let { Formatters.formatDate(it) } ?: lLang(lang, "غير مسجل", "Not recorded"),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2B. Contract, Ejar Number, Timeline Progress & Financial Grid
        item {
            val totalDuration = (tenant.leaseEndMillis - tenant.leaseStartMillis).coerceAtLeast(1L)
            val elapsed = (now - tenant.leaseStartMillis).coerceIn(0L, totalDuration)
            val progressFraction = (elapsed.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
            val remainingDays = Formatters.daysRemaining(tenant.leaseEndMillis)

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("تفاصيل العقد والمالية", "Lease & Financial Details"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        if (tenant.isActive) {
                            StatusPill(
                                text = if (remainingDays >= 0) {
                                    if (lang == "en") "$remainingDays days left" else "متبقي $remainingDays يوم"
                                } else {
                                    if (lang == "en") "Expired ${-remainingDays}d ago" else "منتهي منذ ${-remainingDays} يوم"
                                },
                                containerColor = if (remainingDays > 30) colors.successBg else if (remainingDays >= 0) colors.amberBackground else colors.errorContainer,
                                contentColor = if (remainingDays > 30) colors.successText else if (remainingDays >= 0) colors.amberText else colors.error
                            )
                        }
                    }

                    // Ejar Contract Number Highlight Banner
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primaryAccent.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(tr("رقم عقد منصة إيجار", "Ejar Contract Number"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Text(
                                        text = tenant.ejarContractNumber.ifBlank { lLang(lang, "لم يُضف رقم عقد إيجار بعد", "No Ejar contract number added yet") },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (tenant.ejarContractNumber.isNotBlank()) colors.primaryAccent else colors.textMuted
                                    )
                                }
                            }
                            if (tenant.ejarContractNumber.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(tenant.ejarContractNumber))
                                        Toast.makeText(context, lLang(lang, "تم نسخ رقم عقد إيجار", "Ejar number copied"), Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = tr("نسخ رقم عقد إيجار", "Copy Ejar number"), tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                }
                            } else {
                                TextButton(onClick = { onEditTenant(tenant) }) {
                                    Text(tr("إضافة", "Add"), color = colors.primaryAccent)
                                }
                            }
                        }
                    }

                    // Contract Duration Progress Timeline
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(tr("بداية العقد", "Lease Start"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(Formatters.formatDate(tenant.leaseStartMillis), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(tr("نهاية العقد", "Lease End"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(Formatters.formatDate(tenant.leaseEndMillis), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = if (isExpired) colors.error else if (isExpiringSoon) colors.tertiary else colors.primaryAccent,
                            trackColor = colors.progressTrack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }

                    // 2x2 Financial Metric Grid
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TenantMetricTile(
                            icon = Icons.Rounded.Payments,
                            label = if (lang == "en") "Rent (${tenant.cycleEnum.localizedLabel(lang)})" else "الإيجار (${tenant.cycleEnum.arabicLabel})",
                            value = Formatters.formatAmount(tenant.rentAmount, currency),
                            accentColor = colors.primaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.Security,
                            label = tr("التأمين المسترد", "Security Deposit"),
                            value = Formatters.formatAmount(tenant.securityDeposit, currency),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TenantMetricTile(
                            icon = Icons.Rounded.Handshake,
                            label = tr("عمولة السعي / الوساطة", "Brokerage Fee"),
                            value = Formatters.formatAmount(tenant.brokerageFee, currency),
                            modifier = Modifier.weight(1f)
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.Gavel,
                            label = tr("شرط الإلغاء المبكر", "Early Cancellation Fee"),
                            value = Formatters.formatAmount(tenant.earlyCancellationFee, currency),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (tenantRoles.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tenant_linked_units_roles_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = tr("الوحدات والأدوار المرتبطة", "Linked Units & Roles"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        tenantRoles.forEach { roleEntry ->
                            val linkedUnit = roleEntry.unitId?.let { uid -> uiState.units.find { it.id == uid } }
                            val linkedProp = linkedUnit?.let { u -> uiState.properties.find { it.id == u.propertyId } }
                            val unitTitle = if (linkedUnit != null) {
                                listOfNotNull(linkedProp?.name, formatUnitDisplayNumber(linkedUnit.unitNumber, lang)).joinToString(" • ")
                            } else {
                                tr("ملف مستورد", "Imported Record")
                            }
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
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(unitTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                        if (roleEntry.whatsappLink.isNotBlank()) {
                                            Text(roleEntry.whatsappLink, style = MaterialTheme.typography.labelSmall, color = colors.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    StatusPill(
                                        text = roleEntry.roleEnum.localizedLabel(lang),
                                        containerColor = colors.primaryAccent.copy(alpha = 0.14f),
                                        contentColor = colors.primaryAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        if (selectedSection == TenantDetailSection.UTILITIES_NOTES) {
        // 2C. Unit Features & Utility Meters Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("مميزات الوحدة والمرافق والعدادات", "Amenities & Utility Meters"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        TextButton(onClick = { onEditTenant(tenant) }) {
                            Text(tr("تعديل", "Edit"), color = colors.primaryAccent)
                        }
                    }

                    // AC Row
                    UtilityDetailRow(
                        icon = Icons.Rounded.AcUnit,
                        title = tr("التكييف", "Air Conditioning"),
                        statusText = if (tenant.hasAc) tr("الوحدة مكيفة", "AC Included") else tr("بدون تكييف", "No AC"),
                        isIncluded = tenant.hasAc,
                        meterNumber = "",
                        onCopyMeter = null
                    )

                    // Electricity Row
                    UtilityDetailRow(
                        icon = Icons.Rounded.Bolt,
                        title = tr("الكهرباء", "Electricity"),
                        statusText = if (tenant.includesElectricity) tr("شاملة الإيجار", "Included in Rent") else tr("غير شاملة (على المستأجر)", "Excluded (Tenant Pays)"),
                        isIncluded = tenant.includesElectricity,
                        meterNumber = tenant.electricityMeterNumber,
                        onCopyMeter = if (!tenant.includesElectricity && tenant.electricityMeterNumber.isNotBlank()) {
                            {
                                clipboard.setText(AnnotatedString(tenant.electricityMeterNumber))
                                Toast.makeText(context, lLang(lang, "تم نسخ رقم عداد الكهرباء", "Electricity meter copied"), Toast.LENGTH_SHORT).show()
                            }
                        } else null
                    )

                    // Water Row
                    UtilityDetailRow(
                        icon = Icons.Rounded.WaterDrop,
                        title = tr("المياه", "Water"),
                        statusText = if (tenant.includesWater) tr("شاملة الإيجار", "Included in Rent") else tr("غير شاملة (على المستأجر)", "Excluded (Tenant Pays)"),
                        isIncluded = tenant.includesWater,
                        meterNumber = tenant.waterMeterNumber,
                        onCopyMeter = if (!tenant.includesWater && tenant.waterMeterNumber.isNotBlank()) {
                            {
                                clipboard.setText(AnnotatedString(tenant.waterMeterNumber))
                                Toast.makeText(context, lLang(lang, "تم نسخ رقم عداد المياه", "Water meter copied"), Toast.LENGTH_SHORT).show()
                            }
                        } else null
                    )
                }
            }
        }

        // 2D. Dedicated Inline Editable Notes Card in Tenant Profile
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tenant_notes_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Notes, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("ملاحظات المستأجر والعقد", "Tenant & Lease Notes"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                        TextButton(
                            onClick = { showNotesDialog = true },
                            modifier = Modifier.testTag("edit_tenant_notes_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (tenant.notes.isBlank()) tr("إضافة ملاحظة", "Add Note") else tr("تعديل", "Edit"), color = colors.primaryAccent)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.canvasBg,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showNotesDialog = true }
                    ) {
                        Text(
                            text = tenant.notes.ifBlank { lLang(lang, "لا توجد ملاحظات مسجلة حالياً. اضغط هنا لإضافة ملاحظات أو شروط خاصة...", "No notes recorded yet. Tap here to add notes or special terms...") },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (tenant.notes.isBlank()) colors.textMuted else colors.textPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
        }

        if (selectedSection == TenantDetailSection.PAYMENTS) {
        // Custom Schedule if applicable
        if (tenant.cycleEnum == PaymentCycle.CUSTOM && customSchedules.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (lang == "en") "Custom Payment Schedule (${customSchedules.size})" else "الجدول المالي المخصص (${customSchedules.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        HorizontalDivider(color = colors.border)
                        customSchedules.forEach { item ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${item.label} • ${Formatters.formatDate(item.dueDateMillis)}", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                Text(Formatters.formatAmount(item.amount, currency), style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent)
                            }
                        }
                    }
                }
            }
        }
        }

        if (selectedSection == TenantDetailSection.DOCUMENTS) {
        // 3. Professional National ID Photo & Contract & Documents Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("الهوية والعقد والمستندات", "ID, Lease & Documents"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        TextButton(onClick = { extraDocPicker.launch(arrayOf("application/pdf", "image/*")) }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("إرفاق مستند", "Attach Document"), color = colors.primaryAccent)
                        }
                    }

                    // National ID Photo Card
                    if (tenant.idDocumentPath.isNotBlank() && File(tenant.idDocumentPath).exists()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showIdFullImage = true }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Badge, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tr("صورة الهوية الوطنية / الإقامة", "National ID / Iqama Photo"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                                    }
                                    Text(tr("اضغط للتكبير", "Tap to zoom"), style = MaterialTheme.typography.labelSmall, color = colors.primaryAccent)
                                }
                                AsyncImage(
                                    model = File(tenant.idDocumentPath),
                                    contentDescription = tr("صورة هوية المستأجر", "Tenant ID photo"),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                        }
                    } else {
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
                                Text(tr("لم يتم إرفاق صورة الهوية بعد", "No ID photo attached yet"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                TextButton(onClick = { onEditTenant(tenant) }) {
                                    Text(tr("إرفاق", "Attach"), color = colors.primaryAccent)
                                }
                            }
                        }
                    }

                    // Contract Document Card
                    if (tenant.contractDocumentPath.isNotBlank() && File(tenant.contractDocumentPath).exists()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.primaryAccent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    val mime = tenant.contractDocumentMime.ifBlank { "*/*" }
                                    val opened = ReportExporter.openDocumentFile(
                                        context,
                                        tenant.contractDocumentPath,
                                        mime
                                    )
                                    if (!opened) {
                                        Toast.makeText(context, lLang(lang, "تعذر فتح الملف مباشرة، جاري فتح خيارات المشاركة", "Unable to open directly, opening share sheet"), Toast.LENGTH_SHORT).show()
                                        ReportExporter.shareFile(context, File(tenant.contractDocumentPath), mime, "${lLang(lang, "عقد الإيجار", "Lease Contract")} - ${tenant.fullName}")
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.onPrimary)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(tr("نسخة عقد الإيجار الموثق", "Signed Lease Contract Copy"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                        Text(tr("اضغط لفتح ومعاينة العقد", "Tap to open and preview"), style = MaterialTheme.typography.labelMedium, color = colors.primaryAccent)
                                    }
                                }
                                Icon(Icons.Rounded.OpenInNew, contentDescription = tr("فتح العقد", "Open contract"), tint = colors.primaryAccent)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { contractPicker.launch(arrayOf("application/pdf", "image/*")) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("إرفاق نسخة عقد الإيجار", "Attach Lease Contract Copy"), color = colors.textPrimary)
                        }
                    }

                    // Extra Documents
                    if (tenant.extraDocuments.isNotEmpty()) {
                        Text(
                            if (lang == "en") "Additional Documents (${tenant.extraDocuments.size})" else "مستندات إضافية (${tenant.extraDocuments.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                        tenant.extraDocuments.forEachIndexed { idx, (path, mime) ->
                            val fileName = File(path).name
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val resolvedMime = mime.ifBlank { "*/*" }
                                        val opened = ReportExporter.openDocumentFile(context, path, resolvedMime)
                                        if (!opened) {
                                            Toast.makeText(context, lLang(lang, "تعذر فتح المستند مباشرة، جاري فتح خيارات المشاركة", "Unable to open document directly, opening share sheet"), Toast.LENGTH_SHORT).show()
                                            ReportExporter.shareFile(context, File(path), resolvedMime, fileName)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (lang == "en") "Document #${idx + 1}: $fileName" else "مستند #${idx + 1}: $fileName",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = tenant.extraDocuments
                                                .filterIndexed { i, _ -> i != idx }
                                                .joinToString(";;") { "${it.first}|${it.second}" }
                                            onUpdateTenant(tenant.copy(extraDocumentsJoined = updated))
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (tenantImportedAttachments.isNotEmpty()) {
                        Text(
                            text = if (lang == "en") "Imported Microsoft To Do Attachments (${tenantImportedAttachments.size})" else "المرفقات المستوردة من Microsoft To Do (${tenantImportedAttachments.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                        tenantImportedAttachments.forEach { att ->
                            val isVerified = att.validationStatus == "VERIFIED" && att.localPath.isNotBlank() && File(att.localPath).exists()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isVerified) colors.canvasBg else colors.errorContainer,
                                border = BorderStroke(1.dp, if (isVerified) colors.border else colors.error.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = isVerified || att.externalUrl.isNotBlank()) {
                                        if (isVerified) {
                                            val mime = att.mimeType.ifBlank { "*/*" }
                                            val opened = ReportExporter.openDocumentFile(context, att.localPath, mime)
                                            if (!opened) {
                                                Toast.makeText(context, lLang(lang, "تعذر فتح المستند مباشرة، جاري فتح خيارات المشاركة", "Unable to open document directly, opening share sheet"), Toast.LENGTH_SHORT).show()
                                                ReportExporter.shareFile(context, File(att.localPath), mime, att.fileName)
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
                                            imageVector = if (isVerified) Icons.Rounded.AttachFile else Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = if (isVerified) colors.primaryAccent else colors.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(att.fileName, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        }

        if (selectedSection == TenantDetailSection.PAYMENTS) {
        // 4. Tenant Payment Receipts Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (lang == "en") "Payment Receipts (${tenantPayments.size})" else "إيصالات وسندات الدفع (${tenantPayments.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                TextButton(onClick = { onAddPaymentForTenant(tenant) }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("إصدار سند", "Issue Receipt"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (tenantPayments.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Payments,
                    title = tr("لا توجد إيصالات مسجلة لهذا المستأجر", "No Receipts Recorded for This Tenant"),
                    subtitle = tr("يمكنك تسجيل سند قبض أو دفعة مالية مباشرة من هنا.", "You can record a receipt or payment directly from here."),
                    actionLabel = tr("إصدار سند قبض", "Issue Receipt"),
                    onActionClick = { onAddPaymentForTenant(tenant) }
                )
            }
        } else {
            items(tenantPayments, key = { it.id }) { pay ->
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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${pay.receiptNumber} • ${pay.categoryEnum.localizedLabel(lang)}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(
                                    if (lang == "en") {
                                        "Due: ${Formatters.formatDate(pay.dueDateMillis)} • ${pay.methodEnum.localizedLabel(lang)}"
                                    } else {
                                        "استحقاق: ${Formatters.formatDate(pay.dueDateMillis)} • ${pay.methodEnum.arabicLabel}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Formatters.formatAmount(pay.amount, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.primaryAccent)
                                Spacer(modifier = Modifier.height(2.dp))
                                PaymentStatusPill(pay.status, pay.statusEnum.localizedLabel(lang))
                            }
                        }

                        HorizontalDivider(color = colors.border)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (pay.statusEnum != PaymentStatus.PAID) {
                                Button(
                                    onClick = { onMarkPaymentPaid(pay) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(tr("تأكيد السداد", "Mark Paid"), color = colors.onPrimary)
                                }
                            }
                            OutlinedButton(
                                onClick = { onExportSingleReceiptPdf(pay, false) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.primaryAccent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("الإيصال PDF", "Receipt PDF"), color = colors.primaryAccent)
                            }
                            OutlinedButton(
                                onClick = { onExportSingleReceiptPdf(pay, true) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.weight(1f)
                            ) {
                                WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("واتساب", "WhatsApp"), color = colors.textPrimary)
                            }
                        }
                    }
                }
            }
        }
        }

        if (selectedSection == TenantDetailSection.ACTIONS) {
        // 5. Contract Lifecycle Actions: Renew, Vacate w/ Reason, Edit, Delete
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("إجراءات العقد والوحدة", "Lease & Unit Actions"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)

                    Button(
                        onClick = { showRenewDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("tenant_renew_contract_button")
                    ) {
                        Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isExpired || isExpiringSoon) tr("تجديد العقد وإعادة التفعيل", "Renew & Reactivate Lease") else tr("تمديد / تجديد العقد", "Extend / Renew Lease"),
                            color = colors.onPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onEditTenant(tenant) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("تعديل البيانات", "Edit Details"), color = colors.primaryAccent)
                        }
                        if (tenant.isActive) {
                            OutlinedButton(
                                onClick = { showVacateDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.error),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("tenant_vacate_unit_button")
                            ) {
                                Icon(Icons.Rounded.ExitToApp, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("إخلاء الوحدة", "Vacate Unit"), color = colors.error)
                            }
                        }
                    }

                    TextButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("حذف سجل المستأجر نهائياً", "Permanently Delete Tenant"), color = colors.error)
                    }
                }
            }
        }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    // Full ID Image Dialog
    if (showIdFullImage && tenant.idDocumentPath.isNotBlank()) {
        Dialog(onDismissRequest = { showIdFullImage = false }) {
            Surface(shape = RoundedCornerShape(18.dp), color = colors.surface) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (lang == "en") "ID Photo - ${tenant.fullName}" else "صورة الهوية - ${tenant.fullName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        IconButton(onClick = { showIdFullImage = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق", "Close"), tint = colors.textPrimary)
                        }
                    }
                    AsyncImage(
                        model = File(tenant.idDocumentPath),
                        contentDescription = tr("صورة الهوية الكاملة", "Full ID Photo"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    OutlinedButton(
                        onClick = {
                            val opened = ReportExporter.openDocumentFile(context, tenant.idDocumentPath, "image/*")
                            if (!opened) {
                                Toast.makeText(context, lLang(lang, "لا يوجد عارض صور متاح، جاري فتح المشاركة", "No image viewer available, opening share sheet"), Toast.LENGTH_SHORT).show()
                                ReportExporter.shareFile(context, File(tenant.idDocumentPath), "image/*", "${lLang(lang, "صورة الهوية", "ID Photo")} - ${tenant.fullName}")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("فتح في عارض الصور الخارجي", "Open in External Viewer"), color = colors.primaryAccent)
                    }
                }
            }
        }
    }

    // Renew Contract Dialog
    if (showRenewDialog) {
        var newEndMillis by remember {
            mutableLongStateOf(
                Calendar.getInstance().apply {
                    timeInMillis = maxOf(tenant.leaseEndMillis, System.currentTimeMillis())
                    add(Calendar.YEAR, 1)
                }.timeInMillis
            )
        }
        var newRentText by remember { mutableStateOf(tenant.rentAmount.toInt().toString()) }
        var showDatePicker by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showRenewDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = { Text(tr("تجديد عقد الإيجار", "Renew Lease Contract"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(tr("حدد تاريخ انتهاء العقد الجديد وقيمة الإيجار المعتمدة.", "Select the new lease end date and approved rent amount."), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                newEndMillis = Calendar.getInstance().apply {
                                    timeInMillis = maxOf(tenant.leaseEndMillis, System.currentTimeMillis())
                                    add(Calendar.MONTH, 6)
                                }.timeInMillis
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(tr("+ 6 أشهر", "+6 Months"), color = colors.primaryAccent) }
                        OutlinedButton(
                            onClick = {
                                newEndMillis = Calendar.getInstance().apply {
                                    timeInMillis = maxOf(tenant.leaseEndMillis, System.currentTimeMillis())
                                    add(Calendar.YEAR, 1)
                                }.timeInMillis
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(tr("+ سنة", "+1 Year"), color = colors.primaryAccent) }
                    }
                    DatePickerField(
                        label = tr("تاريخ الانتهاء الجديد", "New End Date"),
                        dateMillis = newEndMillis,
                        onClick = { showDatePicker = true }
                    )
                    EmeraldTextField(
                        value = newRentText,
                        onValueChange = { newRentText = it },
                        label = if (lang == "en") "New Rent Amount ($currency)" else "قيمة الإيجار الجديدة ($currency)",
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                        testTag = "renew_rent_input"
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val rentVal = newRentText.toDoubleOrNull() ?: tenant.rentAmount
                        showRenewDialog = false
                        onRenewContract(tenant, newEndMillis, rentVal)
                    }
                ) {
                    Text(tr("تأكيد التجديد", "Confirm Renewal"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenewDialog = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
        )

        if (showDatePicker) {
            EmeraldDatePickerDialog(
                title = tr("تاريخ انتهاء العقد الجديد", "New Lease End Date"),
                initialDateMillis = newEndMillis,
                onDismiss = { showDatePicker = false },
                onConfirm = { pickedMillis ->
                    newEndMillis = pickedMillis
                    showDatePicker = false
                }
            )
        }
    }

    // Vacate Unit & Reason Dialog
    if (showVacateDialog) {
        val reasonPresets = if (lang == "en") {
            listOf(
                "End of lease term",
                "Tenant requested early vacate",
                "Non-payment of rent",
                "Property maintenance or renovation"
            )
        } else {
            listOf(
                "انتهاء مدة العقد",
                "طلب المستأجر الإخلاء المبكر",
                "عدم سداد الإيجار",
                "صيانة أو إعادة تأهيل العقار"
            )
        }
        var reasonText by remember(lang) { mutableStateOf(reasonPresets.first()) }
        var applyPenalty by remember { mutableStateOf(tenant.earlyCancellationFee > 0.0) }

        AlertDialog(
            onDismissRequest = { showVacateDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = { Text(tr("إخلاء الوحدة السكنية", "Vacate Unit"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        tr(
                            "سيتم إنهاء عقد المستأجر وتحرير الوحدة لتصبح شاغرة في النظام مع حفظ سبب الإخلاء في الأرشيف.",
                            "The lease will be ended and the unit marked vacant, while archiving the vacation reason."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        reasonPresets.forEach { preset ->
                            FilterChip(
                                selected = reasonText == preset,
                                onClick = { reasonText = preset },
                                label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(reasonText == preset)
                            )
                        }
                    }
                    EmeraldTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = tr("سبب الإخلاء", "Vacation Reason"),
                        placeholder = tr("اكتب سبب الإخلاء بالتفصيل...", "Enter reason in detail..."),
                        required = true,
                        singleLine = false,
                        imeAction = ImeAction.Done,
                        testTag = "vacate_reason_input"
                    )
                    if (tenant.earlyCancellationFee > 0.0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = applyPenalty,
                                onCheckedChange = { applyPenalty = it },
                                colors = CheckboxDefaults.colors(checkedColor = colors.primary, checkmarkColor = colors.onPrimary)
                            )
                            Text(
                                text = if (lang == "en") {
                                    "Issue early cancellation fee claim (${Formatters.formatAmount(tenant.earlyCancellationFee, currency)})"
                                } else {
                                    "إصدار مطالبة بالشرط الجزائي (${Formatters.formatAmount(tenant.earlyCancellationFee, currency)})"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showVacateDialog = false
                        onVacateUnitWithReason(tenant, reasonText.ifBlank { lLang(lang, "إخلاء الوحدة", "Unit vacated") }, applyPenalty)
                    }
                ) {
                    Text(tr("تأكيد الإخلاء", "Confirm Vacate"), color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVacateDialog = false }) { Text(tr("تراجع", "Cancel"), color = colors.textMuted) }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = colors.surface,
            title = { Text(tr("حذف سجل المستأجر", "Delete Tenant Record"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Text(
                    if (lang == "en") {
                        "Are you sure you want to delete ${tenant.fullName}? The linked unit will be released."
                    } else {
                        "هل أنت متأكد من حذف بيانات ${tenant.fullName}؟ سيتم تحرير الوحدة المرتبطة."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    onDeleteTenant(tenant)
                    onBack()
                }) { Text(tr("حذف", "Delete"), color = colors.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
        )
    }

    if (showNotesDialog) {
        var draftNotes by remember(tenant.notes) { mutableStateOf(tenant.notes) }
        AlertDialog(
            onDismissRequest = { showNotesDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = { Text(tr("ملاحظات المستأجر والعقد", "Tenant & Lease Notes"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    EmeraldTextField(
                        value = draftNotes,
                        onValueChange = { draftNotes = it },
                        label = tr("نص الملاحظات", "Notes"),
                        placeholder = tr("اكتب الملاحظات، التنبيهات، أو الشروط الإضافية...", "Enter notes, reminders, or special terms..."),
                        singleLine = false,
                        imeAction = ImeAction.Done,
                        testTag = "tenant_notes_dialog_input"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showNotesDialog = false
                    onUpdateTenant(tenant.copy(notes = draftNotes.trim()))
                }) { Text(tr("حفظ الملاحظات", "Save Notes"), color = colors.primaryAccent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNotesDialog = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
        )
    }
}

@Composable
private fun TenantMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    onCopy: (() -> Unit)? = null
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.canvasBg,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(icon, contentDescription = null, tint = accentColor ?: colors.primaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onCopy != null) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = tr("نسخ", "Copy"),
                        tint = colors.primaryAccent,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(onClick = onCopy)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor ?: colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UtilityDetailRow(
    icon: ImageVector,
    title: String,
    statusText: String,
    isIncluded: Boolean,
    meterNumber: String,
    onCopyMeter: (() -> Unit)?
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.canvasBg,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isIncluded) colors.successText else colors.primaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                StatusPill(
                    text = statusText,
                    containerColor = if (isIncluded) colors.successBg else colors.amberBackground,
                    contentColor = if (isIncluded) colors.successText else colors.amberText
                )
            }
            if (!isIncluded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (meterNumber.isNotBlank()) {
                                if (lang == "en") "Meter No.: $meterNumber" else "رقم العداد: $meterNumber"
                            } else tr("لم يُسجل رقم العداد", "Meter number not recorded"),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (meterNumber.isNotBlank()) colors.textPrimary else colors.textMuted
                        )
                    }
                    if (onCopyMeter != null) {
                        TextButton(onClick = onCopyMeter) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("نسخ", "Copy"), color = colors.primaryAccent)
                        }
                    }
                }
            }
        }
    }
}
