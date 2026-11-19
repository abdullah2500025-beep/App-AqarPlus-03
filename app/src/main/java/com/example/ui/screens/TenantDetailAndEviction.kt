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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.material3.FilterChipDefaults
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
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionEntity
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
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.theme.AppColors
import com.example.ui.theme.resolvePropertyCardColors
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import java.io.File
import java.util.Calendar

private enum class TenantDetailSection(val label: String, val icon: ImageVector) {
    OVERVIEW("البيانات والعقد", Icons.Rounded.Person),
    UTILITIES_NOTES("المرافق والملاحظات", Icons.Rounded.Bolt),
    DOCUMENTS("المستندات", Icons.Rounded.Description),
    PAYMENTS("السندات", Icons.Rounded.Payments),
    ACTIONS("إجراءات العقد", Icons.Rounded.Tune)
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
    onRecordCollection: (Long, Double, PaymentMethod, Long, String) -> Unit = { _, _, _, _, _ -> },
    onEditInstallment: (Long, Long, Double, String) -> Unit = { _, _, _, _ -> },
    onCancelInstallment: (Long, String) -> Unit = { _, _ -> },
    onAddFutureInstallment: (TenantEntity, Long, Double, PaymentCategory, String) -> Unit = { _, _, _, _, _ -> },
    onRenewContractExtended: ((TenantEntity, Long, Double, Long?, PaymentCycle?, RentInputMode) -> Unit)? = null,
    onExportCollectionReceiptPdf: (PaymentEntity, PaymentCollectionEntity, Boolean) -> Unit = { payment, _, viaWa ->
        onExportSingleReceiptPdf(payment, viaWa)
    }
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val currency = uiState.settings.currencySymbol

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
                title = "سجل المستأجر غير متاح",
                subtitle = "ربما تم حذف هذا السجل.",
                actionLabel = "العودة",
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
        uiState.payments.filter { it.tenantId == tenant.id }.sortedBy { it.dueDateMillis }
    }
    val tenantCollections = remember(uiState.paymentCollections, tenant.id) {
        uiState.paymentCollections.filter { it.tenantId == tenant.id }
    }
    val tenantAuditLogs = remember(uiState.contractAuditLogs, tenant.id) {
        uiState.contractAuditLogs.filter { it.tenantId == tenant.id }
    }

    val now = System.currentTimeMillis()
    val thirtyDays = 30L * SaudiCalendar.DAY_MILLIS
    val isExpired = !tenant.isActive || tenant.leaseEndMillis < now
    val isExpiringSoon = tenant.isActive && tenant.leaseEndMillis >= now && (tenant.leaseEndMillis - now) <= thirtyDays

    var selectedSection by remember { mutableStateOf(TenantDetailSection.OVERVIEW) }
    var showIdFullImage by remember { mutableStateOf(false) }
    var showRenewDialog by remember { mutableStateOf(false) }
    var showVacateDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var collectingPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var editingPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var showAddInstallmentDialog by remember { mutableStateOf(false) }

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
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                            unit?.let { "وحدة ${it.unitNumber}" }
                                        ).joinToString(" • ").ifBlank { "غير مرتبط بوحدة حالياً" },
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
                                StatusPill("تم الإخلاء", colors.errorContainer, colors.error)
                            isExpired ->
                                StatusPill("منتهي", colors.errorContainer, colors.error)
                            isExpiringSoon ->
                                StatusPill("قريب الانتهاء", colors.amberBackground, colors.amberText, colors.amberBorder)
                            else ->
                                StatusPill("عقد نشط", colors.successBg, colors.successText, colors.successBorder)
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
                                Text("قيمة الإيجار", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(
                                    Formatters.formatAmount(tenant.rentAmount, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("الدورة", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(tenant.cycleEnum.arabicLabel, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("صلاحية العقد", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(
                                    text = if (heroDaysRemaining >= 0) "$heroDaysRemaining يوم" else "منتهي",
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
                            Text("اتصال", color = colors.onPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = "مرحباً ${tenant.fullName}، ",
                                    targetPhone = tenant.primaryPhone
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("واتساب", color = colors.primary)
                        }
                        OutlinedButton(
                            onClick = { onEditTenant(tenant) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = colors.textPrimary, modifier = Modifier.size(17.dp))
                        }
                    }

                    // Organized Section Menu Strip
                    HorizontalDivider(color = colors.border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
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
                                label = { Text("${sec.label}$badgeSuffix", maxLines = 1) },
                                leadingIcon = {
                                    Icon(sec.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary,
                                    selectedLeadingIconColor = colors.onPrimary,
                                    labelColor = colors.textPrimary
                                ),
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
                            Text("سجل إخلاء الوحدة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.error)
                            tenant.evictedAtMillis?.let {
                                Text("تاريخ الإخلاء: ${Formatters.formatDate(it)}", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                            }
                            Text(
                                text = "سبب الإخلاء: ${tenant.evictionReason.ifBlank { "لم يُسجل سبب محدد" }}",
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
                        Text("البيانات الشخصية والتواصل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        TextButton(onClick = { onEditTenant(tenant) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تعديل", color = colors.primary)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TenantMetricTile(
                            icon = Icons.Rounded.Phone,
                            label = "الجوال الأساسي",
                            value = tenant.primaryPhone,
                            modifier = Modifier.weight(1f),
                            onCopy = {
                                clipboard.setText(AnnotatedString(tenant.primaryPhone))
                                Toast.makeText(context, "تم نسخ رقم الجوال", Toast.LENGTH_SHORT).show()
                            }
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.PhoneInTalk,
                            label = "جوال إضافي / طوارئ",
                            value = tenant.secondaryPhone.ifBlank { "غير مسجل" },
                            modifier = Modifier.weight(1f),
                            onCopy = if (tenant.secondaryPhone.isNotBlank()) {
                                {
                                    clipboard.setText(AnnotatedString(tenant.secondaryPhone))
                                    Toast.makeText(context, "تم نسخ الرقم الإضافي", Toast.LENGTH_SHORT).show()
                                }
                            } else null
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TenantMetricTile(
                            icon = Icons.Rounded.Badge,
                            label = "رقم الهوية / الإقامة",
                            value = tenant.nationalIdNumber.ifBlank { "غير مسجل" },
                            modifier = Modifier.weight(1f),
                            onCopy = if (tenant.nationalIdNumber.isNotBlank()) {
                                {
                                    clipboard.setText(AnnotatedString(tenant.nationalIdNumber))
                                    Toast.makeText(context, "تم نسخ رقم الهوية", Toast.LENGTH_SHORT).show()
                                }
                            } else null
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.Cake,
                            label = "تاريخ الميلاد",
                            value = tenant.birthDateMillis?.let { Formatters.formatDate(it) } ?: "غير مسجل",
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
                        Text("تفاصيل العقد والمالية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        if (tenant.isActive) {
                            StatusPill(
                                text = if (remainingDays >= 0) "متبقي $remainingDays يوم" else "منتهي منذ ${-remainingDays} يوم",
                                containerColor = if (remainingDays > 30) colors.successBg else if (remainingDays >= 0) colors.amberBackground else colors.errorContainer,
                                contentColor = if (remainingDays > 30) colors.successText else if (remainingDays >= 0) colors.amberText else colors.error
                            )
                        }
                    }

                    // Ejar Contract Number Highlight Banner
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("رقم عقد منصة إيجار", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Text(
                                        text = tenant.ejarContractNumber.ifBlank { "لم يُضف رقم عقد إيجار بعد" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (tenant.ejarContractNumber.isNotBlank()) colors.primary else colors.textMuted
                                    )
                                }
                            }
                            if (tenant.ejarContractNumber.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(tenant.ejarContractNumber))
                                        Toast.makeText(context, "تم نسخ رقم عقد إيجار", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ رقم عقد إيجار", tint = colors.primary, modifier = Modifier.size(18.dp))
                                }
                            } else {
                                TextButton(onClick = { onEditTenant(tenant) }) {
                                    Text("إضافة", color = colors.primary)
                                }
                            }
                        }
                    }

                    // Contract Duration Progress Timeline
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("بداية العقد", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(Formatters.formatDate(tenant.leaseStartMillis), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("نهاية العقد", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(Formatters.formatDate(tenant.leaseEndMillis), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = if (isExpired) colors.error else if (isExpiringSoon) Color(0xFFD97706) else colors.primary,
                            trackColor = colors.border,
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
                            label = "الإيجار (${tenant.cycleEnum.arabicLabel})",
                            value = Formatters.formatAmount(tenant.rentAmount, currency),
                            accentColor = colors.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.Security,
                            label = "التأمين المسترد",
                            value = Formatters.formatAmount(tenant.securityDeposit, currency),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TenantMetricTile(
                            icon = Icons.Rounded.Handshake,
                            label = "عمولة السعي / الوساطة",
                            value = Formatters.formatAmount(tenant.brokerageFee, currency),
                            modifier = Modifier.weight(1f)
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.Gavel,
                            label = "شرط الإلغاء المبكر",
                            value = Formatters.formatAmount(tenant.earlyCancellationFee, currency),
                            modifier = Modifier.weight(1f)
                        )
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
                        Text("مميزات الوحدة والمرافق والعدادات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        TextButton(onClick = { onEditTenant(tenant) }) {
                            Text("تعديل", color = colors.primary)
                        }
                    }

                    // AC Row
                    UtilityDetailRow(
                        icon = Icons.Rounded.AcUnit,
                        title = "التكييف",
                        statusText = if (tenant.hasAc) "الوحدة مكيفة" else "بدون تكييف",
                        isIncluded = tenant.hasAc,
                        meterNumber = "",
                        onCopyMeter = null
                    )

                    // Electricity Row
                    UtilityDetailRow(
                        icon = Icons.Rounded.Bolt,
                        title = "الكهرباء",
                        statusText = if (tenant.includesElectricity) "شاملة الإيجار" else "غير شاملة (على المستأجر)",
                        isIncluded = tenant.includesElectricity,
                        meterNumber = tenant.electricityMeterNumber,
                        onCopyMeter = if (!tenant.includesElectricity && tenant.electricityMeterNumber.isNotBlank()) {
                            {
                                clipboard.setText(AnnotatedString(tenant.electricityMeterNumber))
                                Toast.makeText(context, "تم نسخ رقم عداد الكهرباء", Toast.LENGTH_SHORT).show()
                            }
                        } else null
                    )

                    // Water Row
                    UtilityDetailRow(
                        icon = Icons.Rounded.WaterDrop,
                        title = "المياه",
                        statusText = if (tenant.includesWater) "شاملة الإيجار" else "غير شاملة (على المستأجر)",
                        isIncluded = tenant.includesWater,
                        meterNumber = tenant.waterMeterNumber,
                        onCopyMeter = if (!tenant.includesWater && tenant.waterMeterNumber.isNotBlank()) {
                            {
                                clipboard.setText(AnnotatedString(tenant.waterMeterNumber))
                                Toast.makeText(context, "تم نسخ رقم عداد المياه", Toast.LENGTH_SHORT).show()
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
                            Icon(Icons.Rounded.Notes, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ملاحظات المستأجر والعقد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                        TextButton(
                            onClick = { showNotesDialog = true },
                            modifier = Modifier.testTag("edit_tenant_notes_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (tenant.notes.isBlank()) "إضافة ملاحظة" else "تعديل", color = colors.primary)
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
                            text = tenant.notes.ifBlank { "لا توجد ملاحظات مسجلة حالياً. اضغط هنا لإضافة ملاحظات أو شروط خاصة..." },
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
                        Text("الجدول المالي المخصص (${customSchedules.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        HorizontalDivider(color = colors.border)
                        customSchedules.forEach { item ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${item.label} • ${Formatters.formatDate(item.dueDateMillis)}", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                Text(Formatters.formatAmount(item.amount, currency), style = MaterialTheme.typography.labelLarge, color = colors.primary)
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
                        Text("الهوية والعقد والمستندات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        TextButton(onClick = { extraDocPicker.launch(arrayOf("application/pdf", "image/*")) }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إرفاق مستند", color = colors.primary)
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
                                        Icon(Icons.Rounded.Badge, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("صورة الهوية الوطنية / الإقامة", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                                    }
                                    Text("اضغط للتكبير", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                                }
                                AsyncImage(
                                    model = File(tenant.idDocumentPath),
                                    contentDescription = "صورة هوية المستأجر",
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
                                Text("لم يتم إرفاق صورة الهوية بعد", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                TextButton(onClick = { onEditTenant(tenant) }) {
                                    Text("إرفاق", color = colors.primary)
                                }
                            }
                        }
                    }

                    // Contract Document Card
                    if (tenant.contractDocumentPath.isNotBlank() && File(tenant.contractDocumentPath).exists()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.primary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.3f)),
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
                                        Toast.makeText(context, "تعذر فتح الملف مباشرة، جاري فتح خيارات المشاركة", Toast.LENGTH_SHORT).show()
                                        ReportExporter.shareFile(context, File(tenant.contractDocumentPath), mime, "عقد الإيجار - ${tenant.fullName}")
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
                                        Text("نسخة عقد الإيجار الموثق", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                        Text("اضغط لفتح ومعاينة العقد", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                                    }
                                }
                                Icon(Icons.Rounded.OpenInNew, contentDescription = "فتح العقد", tint = colors.primary)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { contractPicker.launch(arrayOf("application/pdf", "image/*")) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إرفاق نسخة عقد الإيجار", color = colors.textPrimary)
                        }
                    }

                    // Extra Documents
                    if (tenant.extraDocuments.isNotEmpty()) {
                        Text("مستندات إضافية (${tenant.extraDocuments.size})", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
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
                                            Toast.makeText(context, "تعذر فتح المستند مباشرة، جاري فتح خيارات المشاركة", Toast.LENGTH_SHORT).show()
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
                                        Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "مستند #${idx + 1}: $fileName",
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
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = colors.error, modifier = Modifier.size(18.dp))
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
        // Tenant Financial Summary Card
        val activeTenantPayments = tenantPayments.filter { !it.isCancelled }
        val totalBilled = activeTenantPayments.sumOf { it.amount }
        val totalPaidByTenant = activeTenantPayments.sumOf { it.effectivePaidAmount }
        val totalRemainingByTenant = activeTenantPayments.filter { !it.isPaidInFull }.sumOf { it.effectiveRemainingAmount }
        val tenantPayFraction = if (totalBilled > 0.0) (totalPaidByTenant / totalBilled).toFloat().coerceIn(0f, 1f) else 0f

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المجدول: ${Formatters.formatAmount(totalBilled, currency)}", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        Text("المحصل: ${Formatters.formatAmount(totalPaidByTenant, currency)}", style = MaterialTheme.typography.labelSmall, color = colors.successText)
                        Text(
                            "المتبقي: ${Formatters.formatAmount(totalRemainingByTenant, currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { tenantPayFraction },
                        color = colors.primary,
                        trackColor = colors.primary.copy(alpha = 0.15f),
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }

        // 4. Tenant Payment Receipts Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "جدول الدفعات (${tenantPayments.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = { showAddInstallmentDialog = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("دفعة مستقبلية", color = colors.primary, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = { onAddPaymentForTenant(tenant) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("سند يدوي", color = colors.textMuted)
                    }
                }
            }
        }

        if (tenantPayments.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Payments,
                    title = "لا توجد إيصالات مسجلة لهذا المستأجر",
                    subtitle = "يمكنك تسجيل سند قبض أو دفعة مالية مباشرة من هنا.",
                    actionLabel = "إصدار سند قبض",
                    onActionClick = { onAddPaymentForTenant(tenant) }
                )
            }
        } else {
            items(tenantPayments, key = { it.id }) { pay ->
                val daysLate = if (PaymentScheduleEngine.isPaymentOverdue(pay, now)) SaudiCalendar.daysOverdue(pay.dueDateMillis, now) else 0
                val itemCollections = tenantCollections.filter { it.paymentId == pay.id }
                val payFrac = if (pay.amount > 0.0) (pay.effectivePaidAmount / pay.amount).toFloat().coerceIn(0f, 1f) else 0f

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, if (daysLate > 0) colors.error.copy(alpha = 0.35f) else colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val badge = if (pay.installmentsTotal > 0 && pay.installmentNumber > 0) " • دفعة ${pay.installmentNumber}/${pay.installmentsTotal}" else ""
                                Text("${pay.receiptNumber}$badge • ${pay.categoryEnum.arabicLabel}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(
                                    "استحقاق: ${Formatters.formatDate(pay.dueDateMillis)} • ${pay.methodEnum.arabicLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                                if (daysLate > 0) {
                                    Text("متأخر $daysLate يوم", style = MaterialTheme.typography.labelSmall, color = colors.error, fontWeight = FontWeight.Bold)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                val displayedAmt = if (!pay.isPaidInFull && !pay.isCancelled && pay.effectivePaidAmount > 0.0) {
                                    pay.effectiveRemainingAmount
                                } else {
                                    pay.amount
                                }
                                Text(Formatters.formatAmount(displayedAmt, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (pay.isCancelled) colors.textMuted else colors.primary)
                                Spacer(modifier = Modifier.height(2.dp))
                                PaymentStatusPill(pay.status, pay.statusEnum.arabicLabel)
                            }
                        }

                        if (pay.statusEnum == PaymentStatus.PARTIALLY_PAID) {
                            LinearProgressIndicator(
                                progress = { payFrac },
                                color = colors.primary,
                                trackColor = colors.primary.copy(alpha = 0.15f),
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                            )
                            Text(
                                "محصل ${Formatters.formatAmount(pay.effectivePaidAmount, currency)} من أصل ${Formatters.formatAmount(pay.amount, currency)} • المتبقي ${Formatters.formatAmount(pay.effectiveRemainingAmount, currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.successText
                            )
                        }

                        if (itemCollections.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("الإيصالات الصادرة (${itemCollections.size}):", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                itemCollections.forEach { col ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${col.receiptNumber} • ${Formatters.formatAmount(col.amount, currency)} (${Formatters.formatDate(col.collectedAtMillis)})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row {
                                            IconButton(onClick = { onExportCollectionReceiptPdf(pay, col, false) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = "PDF", tint = colors.primary, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = { onExportCollectionReceiptPdf(pay, col, true) }, modifier = Modifier.size(28.dp)) {
                                                WhatsAppIcon(contentDescription = "واتساب", tint = colors.secondary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = colors.border)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!pay.isCancelled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { onExportSingleReceiptPdf(pay, false) }) {
                                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("الإيصال PDF", color = colors.primary)
                                    }
                                    IconButton(onClick = { onExportSingleReceiptPdf(pay, true) }) {
                                        WhatsAppIcon(contentDescription = "واتساب", tint = colors.secondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }
                            if (!pay.hasCollections && !pay.isCancelled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { editingPayment = pay }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "تعديل الدفعة", tint = colors.primary)
                                    }
                                    IconButton(onClick = { onCancelInstallment(pay.id, "إلغاء من ملف المستأجر") }) {
                                        Icon(Icons.Rounded.Cancel, contentDescription = "إلغاء الدفعة", tint = colors.error)
                                    }
                                }
                            }
                        }

                        if (!pay.isPaidInFull && !pay.isCancelled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { collectingPayment = pay },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Payments, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تحصيل", color = colors.onPrimary)
                                }
                                OutlinedButton(
                                    onClick = { onMarkPaymentPaid(pay) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.successText),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تأكيد السداد", color = colors.successText)
                                }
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
                    Text("إجراءات العقد والوحدة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)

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
                            text = if (isExpired || isExpiringSoon) "تجديد العقد وإعادة التفعيل" else "تمديد / تجديد العقد",
                            color = colors.onPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onEditTenant(tenant) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تعديل البيانات", color = colors.primary)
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
                                Text("إخلاء الوحدة", color = colors.error)
                            }
                        }
                    }

                    TextButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("حذف سجل المستأجر نهائياً", color = colors.error)
                    }
                }
            }
        }

        if (tenantAuditLogs.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("سجل أحداث العقد (${tenantAuditLogs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                        HorizontalDivider(color = colors.border)
                        tenantAuditLogs.forEach { log ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "v${log.contractVersion} • ${log.summary}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    Formatters.formatDate(log.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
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
                        Text("صورة الهوية - ${tenant.fullName}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        IconButton(onClick = { showIdFullImage = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = colors.textPrimary)
                        }
                    }
                    AsyncImage(
                        model = File(tenant.idDocumentPath),
                        contentDescription = "صورة الهوية الكاملة",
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
                                Toast.makeText(context, "لا يوجد عارض صور متاح، جاري فتح المشاركة", Toast.LENGTH_SHORT).show()
                                ReportExporter.shareFile(context, File(tenant.idDocumentPath), "image/*", "صورة الهوية - ${tenant.fullName}")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("فتح في عارض الصور الخارجي", color = colors.primary)
                    }
                }
            }
        }
    }

    // Renew Contract Dialog
    if (showRenewDialog) {
        val baseStart = maxOf(tenant.leaseEndMillis, System.currentTimeMillis())
        var newEndMillis by remember {
            mutableLongStateOf(SaudiCalendar.addMonthsPreservingAnchor(baseStart, 12))
        }
        var renewFirstDueMillis by remember { mutableLongStateOf(baseStart) }
        var renewCycle by remember { mutableStateOf(tenant.cycleEnum) }
        var renewMode by remember { mutableStateOf(RentInputMode.PER_INSTALLMENT) }
        var newRentText by remember { mutableStateOf(tenant.rentAmount.toInt().toString()) }
        var renewPickerTarget by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showRenewDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = { Text("تجديد عقد الإيجار", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("حدد تاريخ انتهاء العقد الجديد ودورية السداد وقيمة الإيجار المعتمدة.", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { newEndMillis = SaudiCalendar.addMonthsPreservingAnchor(baseStart, 6) },
                            modifier = Modifier.weight(1f)
                        ) { Text("+ 6 أشهر", color = colors.primary) }
                        OutlinedButton(
                            onClick = { newEndMillis = SaudiCalendar.addMonthsPreservingAnchor(baseStart, 12) },
                            modifier = Modifier.weight(1f)
                        ) { Text("+ سنة", color = colors.primary) }
                    }
                    DatePickerField(
                        label = "تاريخ الانتهاء الجديد",
                        dateMillis = newEndMillis,
                        onClick = { renewPickerTarget = "END" }
                    )
                    DatePickerField(
                        label = "تاريخ أول استحقاق للفترة الجديدة",
                        dateMillis = renewFirstDueMillis,
                        onClick = { renewPickerTarget = "FIRST_DUE" }
                    )
                    EmeraldDropdownSelector(
                        label = "دورة السداد",
                        selectedText = renewCycle.arabicLabel,
                        options = PaymentCycle.entries.filter { it != PaymentCycle.CUSTOM },
                        optionLabel = { it.arabicLabel },
                        onSelect = { renewCycle = it },
                        leadingIcon = Icons.Rounded.EventRepeat
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = renewMode == RentInputMode.PER_INSTALLMENT,
                            onClick = { renewMode = RentInputMode.PER_INSTALLMENT },
                            label = { Text("لكل دفعة") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = renewMode == RentInputMode.TOTAL_CONTRACT,
                            onClick = { renewMode = RentInputMode.TOTAL_CONTRACT },
                            label = { Text("إجمالي العقد") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    EmeraldTextField(
                        value = newRentText,
                        onValueChange = { newRentText = it },
                        label = if (renewMode == RentInputMode.TOTAL_CONTRACT) "إجمالي الإيجار الجديد ($currency)" else "قيمة الدفعة الجديدة ($currency)",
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
                        if (onRenewContractExtended != null) {
                            onRenewContractExtended(
                                tenant,
                                newEndMillis,
                                rentVal,
                                renewFirstDueMillis,
                                renewCycle,
                                renewMode
                            )
                        } else {
                            onRenewContract(tenant, newEndMillis, rentVal)
                        }
                    }
                ) {
                    Text("تأكيد التجديد", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenewDialog = false }) { Text("إلغاء", color = colors.textMuted) }
            }
        )

        renewPickerTarget?.let { target ->
            EmeraldDatePickerDialog(
                title = if (target == "END") "تاريخ انتهاء العقد الجديد" else "تاريخ أول استحقاق",
                initialDateMillis = if (target == "END") newEndMillis else renewFirstDueMillis,
                onDismiss = { renewPickerTarget = null },
                onConfirm = { pickedMillis ->
                    if (target == "END") newEndMillis = pickedMillis
                    else renewFirstDueMillis = pickedMillis.coerceIn(baseStart, newEndMillis)
                    renewPickerTarget = null
                }
            )
        }
    }

    // Vacate Unit & Reason Dialog
    if (showVacateDialog) {
        val reasonPresets = listOf(
            "انتهاء مدة العقد",
            "طلب المستأجر الإخلاء المبكر",
            "عدم سداد الإيجار",
            "صيانة أو إعادة تأهيل العقار"
        )
        var reasonText by remember { mutableStateOf(reasonPresets.first()) }
        var applyPenalty by remember { mutableStateOf(tenant.earlyCancellationFee > 0.0) }

        AlertDialog(
            onDismissRequest = { showVacateDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = { Text("إخلاء الوحدة السكنية", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "سيتم إنهاء عقد المستأجر وتحرير الوحدة لتصبح شاغرة في النظام مع حفظ سبب الإخلاء في الأرشيف.",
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
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary,
                                    labelColor = colors.textPrimary
                                )
                            )
                        }
                    }
                    EmeraldTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = "سبب الإخلاء",
                        placeholder = "اكتب سبب الإخلاء بالتفصيل...",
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
                                colors = CheckboxDefaults.colors(checkedColor = colors.primary)
                            )
                            Text(
                                text = "إصدار مطالبة بالشرط الجزائي (${Formatters.formatAmount(tenant.earlyCancellationFee, currency)})",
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
                        onVacateUnitWithReason(tenant, reasonText.ifBlank { "إخلاء الوحدة" }, applyPenalty)
                    }
                ) {
                    Text("تأكيد الإخلاء", color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVacateDialog = false }) { Text("تراجع", color = colors.textMuted) }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = colors.surface,
            title = { Text("حذف سجل المستأجر", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = { Text("هل أنت متأكد من حذف بيانات ${tenant.fullName}؟ سيتم تحرير الوحدة المرتبطة.", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    onDeleteTenant(tenant)
                    onBack()
                }) { Text("حذف", color = colors.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("إلغاء", color = colors.textMuted) }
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
            title = { Text("ملاحظات المستأجر والعقد", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    EmeraldTextField(
                        value = draftNotes,
                        onValueChange = { draftNotes = it },
                        label = "نص الملاحظات",
                        placeholder = "اكتب الملاحظات، التنبيهات، أو الشروط الإضافية...",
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
                }) { Text("حفظ الملاحظات", color = colors.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNotesDialog = false }) { Text("إلغاء", color = colors.textMuted) }
            }
        )
    }

    collectingPayment?.let { target ->
        var amountTxt by remember(target.id) {
            mutableStateOf(target.effectiveRemainingAmount.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() })
        }
        var method by remember(target.id) { mutableStateOf(target.methodEnum) }
        var notesTxt by remember(target.id) { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { collectingPayment = null },
            containerColor = colors.surface,
            title = { Text("تحصيل دفعة - ${target.receiptNumber}", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المتبقي للتحصيل: ${Formatters.formatAmount(target.effectiveRemainingAmount, currency)}", color = colors.primary)
                    EmeraldTextField(
                        value = amountTxt,
                        onValueChange = { amountTxt = it; err = null },
                        label = "المبلغ المحصل",
                        keyboardType = KeyboardType.Decimal
                    )
                    EmeraldDropdownSelector(
                        label = "طريقة الدفع",
                        selectedText = method.arabicLabel,
                        options = PaymentMethod.entries,
                        optionLabel = { it.arabicLabel },
                        onSelect = { method = it }
                    )
                    EmeraldTextField(
                        value = notesTxt,
                        onValueChange = { notesTxt = it },
                        label = "ملاحظة (اختياري)",
                        imeAction = ImeAction.Done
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
                        onRecordCollection(target.id, amt, method, System.currentTimeMillis(), notesTxt.trim())
                        collectingPayment = null
                    }
                }) {
                    Text("تسجيل التحصيل", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { collectingPayment = null }) { Text("إلغاء", color = colors.textMuted) }
            }
        )
    }

    editingPayment?.let { target ->
        var dueMillis by remember(target.id) { mutableLongStateOf(target.dueDateMillis) }
        var amountTxt by remember(target.id) {
            mutableStateOf(target.amount.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() })
        }
        var notesTxt by remember(target.id) { mutableStateOf(target.notes) }
        var showDuePicker by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { editingPayment = null },
            containerColor = colors.surface,
            title = { Text("تعديل الدفعة - ${target.receiptNumber}", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DatePickerField(
                        label = "تاريخ الاستحقاق",
                        dateMillis = dueMillis,
                        onClick = { showDuePicker = true }
                    )
                    EmeraldTextField(
                        value = amountTxt,
                        onValueChange = { amountTxt = it; err = null },
                        label = "قيمة الدفعة",
                        keyboardType = KeyboardType.Decimal
                    )
                    EmeraldTextField(
                        value = notesTxt,
                        onValueChange = { notesTxt = it },
                        label = "ملاحظات",
                        imeAction = ImeAction.Done
                    )
                    if (err != null) Text(err!!, color = colors.error, style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = amountTxt.toDoubleOrNull()
                    if (amt == null || amt <= 0.0) {
                        err = "أدخل مبلغاً صحيحاً"
                    } else {
                        onEditInstallment(target.id, dueMillis, amt, notesTxt.trim())
                        editingPayment = null
                    }
                }) {
                    Text("حفظ التعديل", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPayment = null }) { Text("إلغاء", color = colors.textMuted) }
            }
        )

        if (showDuePicker) {
            EmeraldDatePickerDialog(
                title = "تاريخ الاستحقاق",
                initialDateMillis = dueMillis,
                onDismiss = { showDuePicker = false },
                onConfirm = { picked ->
                    dueMillis = picked
                    showDuePicker = false
                }
            )
        }
    }

    if (showAddInstallmentDialog) {
        var dueMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var amountTxt by remember { mutableStateOf(tenant.rentAmount.takeIf { it > 0 }?.toInt()?.toString() ?: "") }
        var category by remember { mutableStateOf(PaymentCategory.RENT) }
        var notesTxt by remember { mutableStateOf("") }
        var showDuePicker by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddInstallmentDialog = false },
            containerColor = colors.surface,
            title = { Text("إضافة دفعة مستقبلية للعقد", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmeraldDropdownSelector(
                        label = "نوع الدفعة",
                        selectedText = category.arabicLabel,
                        options = PaymentCategory.entries,
                        optionLabel = { it.arabicLabel },
                        onSelect = { category = it }
                    )
                    DatePickerField(
                        label = "تاريخ الاستحقاق",
                        dateMillis = dueMillis,
                        onClick = { showDuePicker = true }
                    )
                    EmeraldTextField(
                        value = amountTxt,
                        onValueChange = { amountTxt = it; err = null },
                        label = "المبلغ ($currency)",
                        keyboardType = KeyboardType.Decimal
                    )
                    EmeraldTextField(
                        value = notesTxt,
                        onValueChange = { notesTxt = it },
                        label = "ملاحظات",
                        imeAction = ImeAction.Done
                    )
                    if (err != null) Text(err!!, color = colors.error, style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = amountTxt.toDoubleOrNull()
                    if (amt == null || amt <= 0.0) {
                        err = "أدخل مبلغاً صحيحاً"
                    } else {
                        onAddFutureInstallment(tenant, dueMillis, amt, category, notesTxt.trim())
                        showAddInstallmentDialog = false
                    }
                }) {
                    Text("إضافة الدفعة", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddInstallmentDialog = false }) { Text("إلغاء", color = colors.textMuted) }
            }
        )

        if (showDuePicker) {
            EmeraldDatePickerDialog(
                title = "تاريخ الاستحقاق",
                initialDateMillis = dueMillis,
                onDismiss = { showDuePicker = false },
                onConfirm = { picked ->
                    dueMillis = picked
                    showDuePicker = false
                }
            )
        }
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
                    Icon(icon, contentDescription = null, tint = accentColor ?: colors.primary, modifier = Modifier.size(16.dp))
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
                        contentDescription = "نسخ",
                        tint = colors.primary,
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
                        tint = if (isIncluded) colors.successText else colors.primary,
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
                            text = if (meterNumber.isNotBlank()) "رقم العداد: $meterNumber" else "لم يُسجل رقم العداد",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (meterNumber.isNotBlank()) colors.textPrimary else colors.textMuted
                        )
                    }
                    if (onCopyMeter != null) {
                        TextButton(onClick = onCopyMeter) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("نسخ", color = colors.primary)
                        }
                    }
                }
            }
        }
    }
}
