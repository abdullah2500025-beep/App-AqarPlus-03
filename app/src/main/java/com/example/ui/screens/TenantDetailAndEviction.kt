package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.DelimitedPathCodec
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionEventEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyCardColor
import com.example.data.local.ResponsiblePersonDraft
import com.example.data.local.TenantEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.toDomain
import com.example.domain.legal.LegalLinkBadgeState
import com.example.domain.legal.LegalLinkLookup
import com.example.domain.payments.BondClassification
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.TimeStatusRefreshHelper
import com.example.ui.MainUiState
import com.example.ui.components.CompactExpandableNavChip
import com.example.ui.components.DetailTopBar
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.PropertyAvatar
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
    OVERVIEW("البيانات", "Details", Icons.Rounded.Person),
    PAYMENTS("السندات", "Receipts", Icons.Rounded.Payments),
    DOCUMENTS("المستندات", "Documents", Icons.Rounded.Description),
    ATTACHMENTS("المرفقات", "Attachments", Icons.Rounded.AttachFile),
    LEGAL_ACTIONS("الإجراءات القانونية", "Legal Actions", Icons.Rounded.Balance),
    ACTIONS("الإجراءات", "Actions", Icons.Rounded.Tune);

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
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
    isRouteActive: Boolean = true,
    onBatchPayPayments: (List<PaymentEntity>) -> Unit = { list -> if (list.isNotEmpty()) onMarkPaymentPaid(list.first()) },
    onAddResponsiblePerson: ((TenantEntity, ResponsiblePersonDraft) -> Unit)? = null,
    onDeletePersonRole: ((PersonUnitRoleEntity) -> Unit)? = null,
    onSaveLegalAction: (LegalActionEntity, String?, String) -> Unit = { _, _, _ -> },
    onAddLegalActionEvent: (LegalActionEventEntity, Boolean) -> Unit = { _, _ -> },
    onDeleteLegalAction: (LegalActionEntity) -> Unit = {},
    onDeleteLegalActionEvent: (LegalActionEventEntity) -> Unit = {},
    onExportTenantLegalPdf: (TenantEntity, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onOpenContactExportTemplates: (() -> Unit)? = null,
    onLaunchContactInsertIntent: ((Intent) -> Boolean)? = null,
    onAppendTenantDocuments: ((Long, com.example.data.local.PropertyRepository.TenantDocumentField, List<Uri>) -> Unit)? = null,
    onCopyDocumentUrisOrdered: ((List<Uri>, String, (List<Pair<String, String>>) -> Unit) -> Unit)? = null,
    onDeleteTenantWithResult: ((TenantEntity, (Boolean) -> Unit) -> Unit)? = null,
    onRevertPayment: ((PaymentEntity, String, () -> Unit) -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val currency = uiState.settings.currencySymbol

    var selectedSection by rememberSaveable { mutableStateOf(TenantDetailSection.OVERVIEW) }
    var zoomedImagePath by remember { mutableStateOf<String?>(null) }
    var showRenewDialog by remember { mutableStateOf(false) }
    var showVacateDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDeleteBlockedDialog by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var showSecondaryContactDialog by remember { mutableStateOf(false) }
    var showLegalFormDialog by remember { mutableStateOf(false) }
    var showContactExportSheet by remember { mutableStateOf(false) }
    var pendingReversalPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var editingLegalAction by remember { mutableStateOf<LegalActionEntity?>(null) }
    var timelineTargetAction by remember { mutableStateOf<LegalActionEntity?>(null) }
    var legalFilterMode by rememberSaveable { mutableStateOf(LegalFilterMode.ALL) }
    val listState = rememberLazyListState()
    val sectionStripScrollState = rememberScrollState()

    val tenant = uiState.tenants.find { it.id == tenantId }
    if (tenant == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg)
        ) {
            DetailTopBar(
                title = tr("ملف المستأجر", "Tenant Profile"),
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
                    title = tr("سجل المستأجر غير متاح", "Tenant Record Unavailable"),
                    subtitle = tr("ربما تم حذف هذا السجل.", "This record may have been deleted."),
                    actionLabel = tr("العودة", "Go Back"),
                    onActionClick = onBack
                )
            }
        }
        return
    }

    val linkedUnits = remember(uiState.units, tenant.unitId, tenant.linkedUnitIdsJoined) {
        tenant.allUnitIds.mapNotNull { uid -> uiState.units.find { it.id == uid } }
    }
    val unit = linkedUnits.firstOrNull()
    val property = uiState.properties.find { it.id == (unit?.propertyId ?: tenant.propertyId) }
    var isPaymentsSortAscending by rememberSaveable(tenant.id) { mutableStateOf(true) }
    var showContractInstallments by rememberSaveable(tenant.id) { mutableStateOf(false) }
    var showAdditionalAmounts by rememberSaveable(tenant.id) { mutableStateOf(false) }
    var selectedPaymentIds by rememberSaveable(tenant.id) { mutableStateOf(setOf<Long>()) }

    val tenantPayments = remember(uiState.payments, tenant.id, isPaymentsSortAscending) {
        val raw = uiState.payments.filter { it.tenantId == tenant.id }
        if (isPaymentsSortAscending) {
            raw.sortedWith(compareBy({ it.dueDateMillis }, { it.createdAt }, { it.id }))
        } else {
            raw.sortedWith(compareByDescending<PaymentEntity> { it.dueDateMillis }.thenByDescending { it.createdAt }.thenByDescending { it.id })
        }
    }

    LaunchedEffect(tenantPayments, uiState.balanceResolution) {
        val unpaidIds = tenantPayments.filter { uiState.isCollectibleOpenClaim(it) }.map { it.id }.toSet()
        selectedPaymentIds = selectedPaymentIds.intersect(unpaidIds)
    }

    LaunchedEffect(selectedSection) {
        if (selectedSection != TenantDetailSection.PAYMENTS && selectedPaymentIds.isNotEmpty()) {
            selectedPaymentIds = emptySet()
        }
    }

    val effectiveRouteActive = LocalRouteActive.current && isRouteActive
    BackHandler(enabled = effectiveRouteActive && selectedSection == TenantDetailSection.PAYMENTS && selectedPaymentIds.isNotEmpty()) {
        selectedPaymentIds = emptySet()
    }
    val tenantRoles = remember(uiState.personUnitRoles, tenant.id) {
        uiState.personUnitRoles.filter { it.tenantId == tenant.id }
    }
    val tenantImportedAttachments = remember(uiState.importedAttachments, tenant.id) {
        uiState.importedAttachments.filter { it.tenantId == tenant.id }
    }
    val tenantInstallments = remember(uiState.scheduledInstallments, tenant.id) {
        uiState.scheduledInstallments.filter { it.tenantId == tenant.id }
    }
    val sortedContractInstallments = remember(tenantInstallments) {
        tenantInstallments
            .filter { PaymentBondClassifier.isContractScheduleInstallment(it) }
            .sortedWith(compareBy({ it.periodIndex.takeIf { p -> p > 0 } ?: Int.MAX_VALUE }, { it.dueDateMillis }))
    }
    val classifiedTenantPayments = remember(tenantPayments, uiState.paymentSequenceResolution) {
        tenantPayments.map { pay ->
            pay to uiState.paymentSequenceResolution.classificationForPayment(pay)
        }
    }
    val contractPaymentReceipts = remember(classifiedTenantPayments, uiState.balanceResolution) {
        classifiedTenantPayments.filter { (pay, cls) ->
            cls.isContractInstallment && (!pay.isUnpaidOpen || uiState.isCollectibleOpenClaim(pay))
        }
    }
    val additionalAmountReceipts = remember(classifiedTenantPayments, uiState.balanceResolution) {
        classifiedTenantPayments.filter { (pay, cls) ->
            !cls.isContractInstallment && (!pay.isUnpaidOpen || uiState.isCollectibleOpenClaim(pay))
        }
    }
    val tenantLegalActions = remember(uiState.legalActions, tenant.id) {
        uiState.legalActions.filter { it.tenantId == tenant.id }
    }
    val activeLegalActions = remember(tenantLegalActions) {
        tenantLegalActions.filter { !it.isClosed }
    }
    val tenantLegalEvents = remember(uiState.legalActionEvents, tenant.id) {
        uiState.legalActionEvents.filter { it.tenantId == tenant.id }
    }
    val legalLookup = remember(
        tenantLegalActions,
        uiState.scheduledInstallments,
        uiState.payments,
        uiState.paymentCollectionTransactions
    ) {
        LegalLinkLookup(
            legalActions = tenantLegalActions,
            installments = uiState.scheduledInstallments,
            payments = uiState.payments,
            collections = uiState.paymentCollectionTransactions
        )
    }

    val timeRefreshSnapshot by TimeStatusRefreshHelper.refreshStateFlow.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val thirtyDays = 30L * 86_400_000L
    val isExpired = !tenant.isActive || tenant.leaseEndMillis < now
    val isExpiringSoon = tenant.isActive && tenant.leaseEndMillis >= now && (tenant.leaseEndMillis - now) <= thirtyDays

    val latestTenant by androidx.compose.runtime.rememberUpdatedState(tenant)

    fun copySequentialFallback(
        uris: List<Uri>,
        prefix: String,
        onAllCopied: (List<Pair<String, String>>) -> Unit
    ) {
        if (uris.isEmpty()) return
        val results = MutableList<Pair<String, String>?>(uris.size) { null }
        fun step(index: Int) {
            if (index >= uris.size) {
                onAllCopied(results.filterNotNull())
                return
            }
            onCopyDocumentUri(uris[index], prefix) { path, mime ->
                if (path.isNotBlank()) {
                    results[index] = path to mime
                }
                step(index + 1)
            }
        }
        step(0)
    }

    val extraDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (onAppendTenantDocuments != null) {
                onAppendTenantDocuments(latestTenant.id, com.example.data.local.PropertyRepository.TenantDocumentField.EXTRA, uris)
            } else {
                copySequentialFallback(uris, "tenant_doc") { batch ->
                    if (batch.isNotEmpty()) {
                        val t = latestTenant
                        val merged = (t.extraDocuments + batch).distinctBy { it.first }
                        onUpdateTenant(t.copy(extraDocumentsJoined = DelimitedPathCodec.encodePathMimePairs(merged)))
                    }
                }
            }
        }
    }

    val idPhotosPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (onAppendTenantDocuments != null) {
                onAppendTenantDocuments(latestTenant.id, com.example.data.local.PropertyRepository.TenantDocumentField.ID, uris)
            } else {
                copySequentialFallback(uris, "tenant_id") { batch ->
                    if (batch.isNotEmpty()) {
                        val t = latestTenant
                        val merged = (t.allIdDocumentPaths + batch.map { it.first }).distinct()
                        onUpdateTenant(
                            t.copy(
                                idDocumentPath = merged.firstOrNull().orEmpty(),
                                idDocumentPathsJoined = DelimitedPathCodec.encodePaths(merged)
                            )
                        )
                    }
                }
            }
        }
    }

    val contractPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (onAppendTenantDocuments != null) {
                onAppendTenantDocuments(latestTenant.id, com.example.data.local.PropertyRepository.TenantDocumentField.CONTRACT, uris)
            } else {
                copySequentialFallback(uris, "tenant_contract") { batch ->
                    if (batch.isNotEmpty()) {
                        val t = latestTenant
                        val merged = (t.allContractDocuments + batch).distinctBy { it.first }
                        onUpdateTenant(
                            t.copy(
                                contractDocumentPath = merged.firstOrNull()?.first.orEmpty(),
                                contractDocumentMime = merged.firstOrNull()?.second.orEmpty(),
                                contractDocumentPathsJoined = DelimitedPathCodec.encodePathMimePairs(merged)
                            )
                        )
                    }
                }
            }
        }
    }

    val commercialRegPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (onAppendTenantDocuments != null) {
                onAppendTenantDocuments(latestTenant.id, com.example.data.local.PropertyRepository.TenantDocumentField.COMMERCIAL_REG, uris)
            } else {
                copySequentialFallback(uris, "tenant_commercial_reg") { batch ->
                    if (batch.isNotEmpty()) {
                        val t = latestTenant
                        val merged = (t.commercialRegistrationDocuments + batch).distinctBy { it.first }
                        onUpdateTenant(
                            t.copy(
                                commercialRegistrationPathsJoined = DelimitedPathCodec.encodePathMimePairs(merged)
                            )
                        )
                    }
                }
            }
        }
    }

    val unitsLabelText = remember(linkedUnits, lang) {
        if (linkedUnits.isEmpty()) null
        else {
            val joined = linkedUnits.joinToString(if (lang == "en") ", " else "، ") { formatUnitDisplayNumber(it.unitNumber, lang) }
            if (linkedUnits.size > 1) {
                if (lang == "en") "Units $joined" else "وحدات $joined"
            } else {
                if (lang == "en") "Unit $joined" else "وحدة $joined"
            }
        }
    }
    val subtitleText = remember(property?.name, unitsLabelText) {
        listOfNotNull(property?.name, unitsLabelText).joinToString(" • ").ifBlank { null }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
    ) {
        DetailTopBar(
            title = tenant.fullName,
            subtitle = subtitleText,
            onBack = onBack,
            onEdit = { onEditTenant(tenant) },
            onDelete = { showDeleteDialog = true },
            editLabel = tr("تعديل بيانات المستأجر", "Edit Tenant"),
            deleteLabel = tr("حذف سجل المستأجر", "Delete Tenant"),
            titleTag = "tenant_detail_title"
        )

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 16.dp,
                end = 16.dp,
                bottom = if (selectedSection == TenantDetailSection.PAYMENTS && selectedPaymentIds.isNotEmpty()) 96.dp else 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // 1. Compact Profile Hero Card
        item {
            val heroDaysRemaining = Formatters.daysRemaining(tenant.leaseEndMillis)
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
                                if (tenant.isCompany) {
                                    Icon(
                                        imageVector = Icons.Rounded.Business,
                                        contentDescription = tr("شركة", "Company"),
                                        tint = propCardColors.accent,
                                        modifier = Modifier.size(26.dp)
                                    )
                                } else {
                                    Text(
                                        text = tenant.fullName.take(1),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = propCardColors.accent
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = tenant.fullName,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (tenant.isCompany) {
                                        StatusPill(
                                            text = tenant.tenantTypeEnum.localizedLabel(lang),
                                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                            contentColor = colors.primaryAccent
                                        )
                                    }
                                }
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
                                            cornerRadius = 5.dp,
                                            propertyType = property.typeEnum
                                        )
                                    }
                                    Text(
                                        text = listOfNotNull(
                                            property?.name,
                                            unitsLabelText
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
                    }
                }
            }
        }

        // Organized Section Menu Strip directly below the Hero Card
        item {
            val coreDocsCount = tenant.allIdDocumentPaths.size +
                tenant.allContractDocuments.size +
                tenant.commercialRegistrationDocuments.size
            val attachmentsCount = tenant.extraDocuments.size + tenantImportedAttachments.size

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(sectionStripScrollState)
                    .testTag("tenant_sections_bar"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TenantDetailSection.entries.forEach { sec ->
                    val isSelected = selectedSection == sec
                    val contractTabCount = if (sortedContractInstallments.isNotEmpty()) {
                        sortedContractInstallments.size
                    } else {
                        contractPaymentReceipts.size
                    }
                    val badgeSuffix = when (sec) {
                        TenantDetailSection.PAYMENTS -> if (contractTabCount > 0) " ($contractTabCount)" else ""
                        TenantDetailSection.DOCUMENTS -> if (coreDocsCount > 0) " ($coreDocsCount)" else ""
                        TenantDetailSection.ATTACHMENTS -> if (attachmentsCount > 0) " ($attachmentsCount)" else ""
                        TenantDetailSection.LEGAL_ACTIONS -> if (tenantLegalActions.isNotEmpty()) " (${tenantLegalActions.size})" else ""
                        else -> ""
                    }
                    CompactExpandableNavChip(
                        selected = isSelected,
                        label = "${sec.localizedLabel(lang)}$badgeSuffix",
                        icon = sec.icon,
                        iconSize = 16.dp,
                        onClick = { selectedSection = sec },
                        modifier = Modifier.testTag("tenant_section_${sec.name}")
                    )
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
        if (activeLegalActions.isNotEmpty()) {
            item(key = "tenant_overview_legal_alert") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.amberBackground,
                    border = BorderStroke(1.dp, colors.amberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { selectedSection = TenantDetailSection.LEGAL_ACTIONS }
                        .testTag("tenant_overview_legal_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Balance, contentDescription = null, tint = colors.amberText, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (lang == "en") {
                                        "${activeLegalActions.size} Active Legal Procedure(s)"
                                    } else {
                                        "يوجد ${activeLegalActions.size} إجراء قانوني ساري"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.amberText
                                )
                                Text(
                                    text = activeLegalActions.first().let { firstAct ->
                                        "${firstAct.actionTypeEnum.localizedLabel(lang)} • ${firstAct.statusEnum.localizedLabel(lang)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = tr("فتح القسم", "Open"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryAccent
                        )
                    }
                }
            }
        }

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
                        Text(
                            text = tr("البيانات الشخصية والتواصل", "Personal & Contact Information"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = { showSecondaryContactDialog = true },
                            modifier = Modifier.testTag("add_secondary_contact_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = tr("إضافة مسؤول آخر", "Add Another Contact"),
                                color = colors.primaryAccent
                            )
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
                        val firstExtraPhone = tenant.extraPhones.firstOrNull().orEmpty()
                        TenantMetricTile(
                            icon = Icons.Rounded.PhoneInTalk,
                            label = tr("جوال إضافي / طوارئ", "Secondary / Emergency"),
                            value = firstExtraPhone.ifBlank { lLang(lang, "غير مسجل", "Not recorded") },
                            modifier = Modifier.weight(1f),
                            onCopy = if (firstExtraPhone.isNotBlank()) {
                                {
                                    clipboard.setText(AnnotatedString(firstExtraPhone))
                                    Toast.makeText(context, lLang(lang, "تم نسخ الرقم الإضافي", "Secondary phone copied"), Toast.LENGTH_SHORT).show()
                                }
                            } else null
                        )
                    }

                    if (tenant.extraPhones.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = tr("أرقام جوال إضافية أخرى", "Additional Phone Numbers"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tenant.extraPhones.drop(1).forEach { phoneItem ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.canvasBg,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneItem"))
                                                context.startActivity(dial)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.Phone, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(15.dp))
                                            Text(phoneItem, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                                            Icon(
                                                Icons.Rounded.ContentCopy,
                                                contentDescription = tr("نسخ", "Copy"),
                                                tint = colors.primaryAccent,
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clickable {
                                                        clipboard.setText(AnnotatedString(phoneItem))
                                                        Toast.makeText(context, lLang(lang, "تم نسخ الرقم", "Phone copied"), Toast.LENGTH_SHORT).show()
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TenantMetricTile(
                            icon = Icons.Rounded.Badge,
                            label = if (tenant.isCompany) {
                                tr("السجل التجاري / الرقم الموحد", "CR / Unified No.")
                            } else {
                                tr("رقم الهوية / الإقامة", "National ID / Iqama")
                            },
                            value = tenant.nationalIdNumber.ifBlank { lLang(lang, "غير مسجل", "Not recorded") },
                            modifier = Modifier.weight(1f),
                            onCopy = if (tenant.nationalIdNumber.isNotBlank()) {
                                {
                                    clipboard.setText(AnnotatedString(tenant.nationalIdNumber))
                                    Toast.makeText(context, lLang(lang, "تم نسخ الرقم", "Number copied"), Toast.LENGTH_SHORT).show()
                                }
                            } else null
                        )
                        TenantMetricTile(
                            icon = Icons.Rounded.Cake,
                            label = if (tenant.isCompany) tr("تاريخ التأسيس", "Est. Date") else tr("تاريخ الميلاد", "Date of Birth"),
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

                    // Ejar Contract Number & Payment Schedule Progress Banner
                    val detailScheduleProgress = if (uiState.hasPrecomputedTenantProgress) {
                        uiState.tenantScheduleProgressById[tenant.id]
                    } else {
                        computeTenantScheduleProgress(
                            tenantId = tenant.id,
                            installments = uiState.scheduledInstallments,
                            payments = tenantPayments,
                            balanceResolution = uiState.balanceResolution
                        )
                    }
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = tenant.ejarContractNumber.ifBlank { lLang(lang, "لم يُضف رقم عقد إيجار بعد", "No Ejar contract number added yet") },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (tenant.ejarContractNumber.isNotBlank()) colors.primaryAccent else colors.textMuted
                                        )
                                        if (detailScheduleProgress != null && detailScheduleProgress.second > 0) {
                                            StatusPill(
                                                text = "${detailScheduleProgress.first}/${detailScheduleProgress.second}",
                                                containerColor = colors.primaryAccent.copy(alpha = 0.14f),
                                                contentColor = colors.primaryAccent,
                                                modifier = Modifier.testTag("tenant_detail_schedule_progress_pill")
                                            )
                                        }
                                    }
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
                    if (tenant.vatMode != com.example.data.local.TenantVatMode.INHERIT) {
                        val effectiveVatRate = tenant.effectiveVatRatePercent(uiState.settings.taxRatePercent)
                        val vatRateLabel = if (effectiveVatRate % 1.0 == 0.0) {
                            effectiveVatRate.toInt().toString()
                        } else {
                            effectiveVatRate.toString()
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (tenant.isVatEnabled) colors.successBg else colors.canvasBg,
                            border = BorderStroke(
                                1.dp,
                                if (tenant.isVatEnabled) colors.successBorder else colors.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tenant_detail_vat_status_row")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = tr("ضريبة القيمة المضافة", "Value Added Tax (VAT)"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                                StatusPill(
                                    text = if (tenant.isVatEnabled) {
                                        if (lang == "en") "Enabled ($vatRateLabel%)" else "مفعلة ($vatRateLabel%)"
                                    } else {
                                        tr("غير مفعلة / معفى", "Disabled / Exempt")
                                    },
                                    containerColor = if (tenant.isVatEnabled) colors.primaryAccent.copy(alpha = 0.14f) else colors.surfaceSubtle,
                                    contentColor = if (tenant.isVatEnabled) colors.primaryAccent else colors.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (linkedUnits.isNotEmpty() || tenantRoles.isNotEmpty()) {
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
                            text = tr("الوحدات والمسؤولون المرتبطون", "Linked Units & Responsible Contacts"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )

                        if (linkedUnits.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                linkedUnits.forEach { u ->
                                    val propName = uiState.properties.find { it.id == u.propertyId }?.name
                                    val uNum = formatUnitDisplayNumber(u.unitNumber, lang)
                                    val chipLabel = listOfNotNull(
                                        propName,
                                        if (lang == "en") "Unit $uNum" else "وحدة $uNum"
                                    ).joinToString(" • ")
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.primaryAccent.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.Rounded.Home, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(15.dp))
                                            Text(chipLabel, style = MaterialTheme.typography.labelMedium, color = colors.primaryAccent)
                                        }
                                    }
                                }
                            }
                        }

                        tenantRoles.forEach { roleEntry ->
                            val linkedUnit = roleEntry.unitId?.let { uid -> uiState.units.find { it.id == uid } }
                            val linkedProp = linkedUnit?.let { u -> uiState.properties.find { it.id == u.propertyId } }
                            val primaryTitle = roleEntry.personName.ifBlank {
                                if (linkedUnit != null) {
                                    listOfNotNull(linkedProp?.name, formatUnitDisplayNumber(linkedUnit.unitNumber, lang)).joinToString(" • ")
                                } else {
                                    tr("جهة تواصل", "Contact")
                                }
                            }
                            val primaryRolePhone = roleEntry.primaryPhoneOverride
                            val extraRolePhones = roleEntry.extraPhoneOverrides
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tenant_role_card_${roleEntry.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(primaryTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                            if (primaryRolePhone.isNotBlank()) {
                                                Text(primaryRolePhone, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                                            }
                                            if (roleEntry.notes.isNotBlank()) {
                                                Text(roleEntry.notes, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (primaryRolePhone.isNotBlank()) {
                                                IconButton(
                                                    onClick = {
                                                        val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$primaryRolePhone"))
                                                        context.startActivity(dial)
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Call, contentDescription = tr("اتصال", "Call"), tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        ReportExporter.shareTextToWhatsApp(
                                                            context = context,
                                                            message = "",
                                                            targetPhone = primaryRolePhone
                                                        )
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    WhatsAppIcon(contentDescription = tr("واتساب", "WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                            StatusPill(
                                                text = roleEntry.roleEnum.localizedLabel(lang),
                                                containerColor = colors.primaryAccent.copy(alpha = 0.14f),
                                                contentColor = colors.primaryAccent
                                            )
                                            if (onDeletePersonRole != null && roleEntry.roleEnum != UnitPersonRole.TENANT) {
                                                IconButton(
                                                    onClick = { onDeletePersonRole(roleEntry) },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                        }
                                    }
                                    if (extraRolePhones.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            extraRolePhones.forEach { extraPhone ->
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = colors.surface,
                                                    border = BorderStroke(1.dp, colors.border),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable {
                                                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$extraPhone"))
                                                            context.startActivity(dial)
                                                        }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Phone, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(13.dp))
                                                        Text(extraPhone, style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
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
            }
        }
        // 2C. Unit Features & Utility Meters Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("مميزات الوحدة والمرافق والعدادات", "Amenities & Utility Meters"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)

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

        if (selectedSection == TenantDetailSection.DOCUMENTS) {
        // 3. National ID Photos, Lease Contract Copies, & Commercial Registration
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tenant_documents_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = tr("الهوية والعقد والمستندات", "ID & Lease Documents"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )

                    // National ID Photos Section (Multi-Photo)
                    val idPaths = remember(tenant.idDocumentPathsJoined, tenant.idDocumentPath) {
                        tenant.allIdDocumentPaths.filter { File(it).exists() }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Badge, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("صور الهوية الوطنية / الإقامة", "National ID / Iqama Photos"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        }
                        TextButton(onClick = {
                            idPhotosPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("إضافة صورة", "Add Photo"), color = colors.primaryAccent)
                        }
                    }

                    if (idPaths.isNotEmpty()) {
                        idPaths.forEachIndexed { idx, imgPath ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { zoomedImagePath = imgPath }
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (lang == "en") "ID Photo #${idx + 1}" else "صورة الهوية #${idx + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.textPrimary
                                        )
                                        Text(tr("اضغط للتكبير", "Tap to zoom"), style = MaterialTheme.typography.labelSmall, color = colors.primaryAccent)
                                    }
                                    val resolvedThumb = com.example.ui.components.rememberDisplayImageModel(
                                        path = imgPath,
                                        preferThumbnail = true
                                    )
                                    val cardThumbReq = remember(resolvedThumb, imgPath, context) {
                                        coil.request.ImageRequest.Builder(context)
                                            .data(resolvedThumb ?: File(imgPath))
                                            .size(480, 320)
                                            .crossfade(false)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = cardThumbReq,
                                        contentDescription = tr("صورة هوية المستأجر", "Tenant ID photo"),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(175.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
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
                                TextButton(onClick = {
                                    idPhotosPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) {
                                    Text(tr("إرفاق", "Attach"), color = colors.primaryAccent)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border)

                    // Contract Documents Section (Multi-File)
                    val contractList = remember(tenant.contractDocumentPathsJoined, tenant.contractDocumentPath, tenant.contractDocumentMime) {
                        tenant.allContractDocuments.filter { File(it.first).exists() }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("نسخ عقد الإيجار الموثق", "Signed Lease Copies"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        }
                        TextButton(onClick = { contractPicker.launch(arrayOf("application/pdf", "image/*")) }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("إضافة ملف", "Add File"), color = colors.primaryAccent)
                        }
                    }

                    if (contractList.isNotEmpty()) {
                        contractList.forEachIndexed { idx, (cPath, cMime) ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.primaryAccent.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        val mime = cMime.ifBlank { "*/*" }
                                        val opened = ReportExporter.openDocumentFile(context, cPath, mime)
                                        if (!opened) {
                                            Toast.makeText(context, lLang(lang, "تعذر فتح الملف مباشرة، جاري فتح خيارات المشاركة", "Unable to open directly, opening share sheet"), Toast.LENGTH_SHORT).show()
                                            ReportExporter.shareFile(context, File(cPath), mime, "${lLang(lang, "عقد الإيجار", "Lease Contract")} - ${tenant.fullName}")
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
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.primary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.onPrimary)
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = if (lang == "en") "Lease Copy #${idx + 1}" else "نسخة العقد #${idx + 1}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.textPrimary
                                            )
                                            Text(File(cPath).name, style = MaterialTheme.typography.labelSmall, color = colors.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = tr("فتح العقد", "Open contract"), tint = colors.primaryAccent)
                                }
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

                    // Commercial Registration Documents (if Company or already attached)
                    val crList = remember(tenant.commercialRegistrationPathsJoined) {
                        tenant.commercialRegistrationDocuments.filter { File(it.first).exists() }
                    }
                    if (tenant.isCompany || crList.isNotEmpty()) {
                        HorizontalDivider(color = colors.border)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Business, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("ملفات السجل التجاري", "Commercial Registration Files"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            }
                            TextButton(onClick = { commercialRegPicker.launch(arrayOf("application/pdf", "image/*")) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("إضافة السجل", "Add CR"), color = colors.primaryAccent)
                            }
                        }

                        if (crList.isNotEmpty()) {
                            crList.forEachIndexed { idx, (crPath, crMime) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.canvasBg,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val mime = crMime.ifBlank { "*/*" }
                                            val opened = ReportExporter.openDocumentFile(context, crPath, mime)
                                            if (!opened) {
                                                Toast.makeText(context, lLang(lang, "تعذر فتح الملف مباشرة، جاري فتح خيارات المشاركة", "Unable to open directly, opening share sheet"), Toast.LENGTH_SHORT).show()
                                                ReportExporter.shareFile(context, File(crPath), mime, "${lLang(lang, "السجل التجاري", "Commercial Registration")} - ${tenant.fullName}")
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Rounded.Business, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = if (lang == "en") "Commercial Reg. #${idx + 1}" else "السجل التجاري #${idx + 1}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = colors.textPrimary
                                                )
                                                Text(File(crPath).name, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = tr("فتح السجل", "Open CR"), tint = colors.primaryAccent)
                                    }
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { commercialRegPicker.launch(arrayOf("application/pdf", "image/*")) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tenant_detail_attach_cr_button")
                            ) {
                                Icon(Icons.Rounded.Business, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("إرفاق السجل التجاري", "Attach Commercial Registration"), color = colors.textPrimary)
                            }
                        }
                    }
                }
            }
        }
        }

        if (selectedSection == TenantDetailSection.ATTACHMENTS) {
        // 3B. Extra Documents & Imported Attachments Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tenant_attachments_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("المرفقات والملفات الإضافية", "Attachments & Additional Files"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        TextButton(onClick = { extraDocPicker.launch(arrayOf("application/pdf", "image/*")) }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("إرفاق ملف", "Attach File"), color = colors.primaryAccent)
                        }
                    }

                    if (tenant.extraDocuments.isEmpty() && tenantImportedAttachments.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Rounded.AttachFile,
                            title = tr("لا توجد مرفقات مسجلة", "No Attachments Recorded"),
                            subtitle = tr("يمكنك إرفاق صور، فواتير، أو ملفات PDF مرتبطة بهذا المستأجر.", "You can attach images, invoices, or PDF files linked to this tenant."),
                            actionLabel = tr("إرفاق ملف", "Attach File"),
                            onActionClick = { extraDocPicker.launch(arrayOf("application/pdf", "image/*")) }
                        )
                    }

                    // Extra Documents
                    if (tenant.extraDocuments.isNotEmpty()) {
                        Text(
                            if (lang == "en") "Additional Attachments (${tenant.extraDocuments.size})" else "مرفقات إضافية (${tenant.extraDocuments.size})",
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
                                            text = if (lang == "en") "Attachment #${idx + 1}: $fileName" else "مرفق #${idx + 1}: $fileName",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = DelimitedPathCodec.encodePathMimePairs(
                                                tenant.extraDocuments.filterIndexed { i, _ -> i != idx }
                                            )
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
        // 4A. Main Section: Contract Payment Receipts (دفعات العقد)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { isPaymentsSortAscending = !isPaymentsSortAscending }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("tenant_payments_sort_toggle")
                ) {
                    Text(
                        text = if (lang == "en") {
                            "Contract Payments (${contractPaymentReceipts.size})"
                        } else {
                            "دفعات العقد (${contractPaymentReceipts.size})"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = if (isPaymentsSortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = if (isPaymentsSortAscending) {
                            tr("ترتيب تصاعدي", "Ascending order")
                        } else {
                            tr("ترتيب تنازلي", "Descending order")
                        },
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                TextButton(
                    onClick = { onAddPaymentForTenant(tenant) },
                    modifier = Modifier.testTag("tenant_add_payment_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("إصدار سند", "Issue Receipt"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            }
        }

        val isSelectionMode = selectedPaymentIds.isNotEmpty()
        val toggleSelectionForPayment: (PaymentEntity) -> Unit = { target ->
            if (uiState.isCollectibleOpenClaim(target)) {
                selectedPaymentIds = if (target.id in selectedPaymentIds) {
                    selectedPaymentIds - target.id
                } else {
                    selectedPaymentIds + target.id
                }
            }
        }

        if (contractPaymentReceipts.isEmpty()) {
            item {
                if (additionalAmountReceipts.isEmpty() && sortedContractInstallments.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Payments,
                        title = tr("لا توجد دفعات عقد مسجلة لهذا المستأجر", "No Contract Payments Recorded for This Tenant"),
                        subtitle = tr("يمكنك تسجيل سند قبض أو دفعة مالية مباشرة من هنا.", "You can record a receipt or payment directly from here."),
                        actionLabel = tr("إصدار سند قبض", "Issue Receipt"),
                        onActionClick = { onAddPaymentForTenant(tenant) }
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr(
                                "لا توجد إيصالات دفعات عقد مسجلة حالياً؛ يمكنك مراجعة جدول دفعات العقد والمبالغ الإضافية أدناه.",
                                "No contract rent receipts recorded yet; see contract payment schedule and additional amounts below."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        } else {
            items(contractPaymentReceipts, key = { (pay, _) -> pay.id }) { (pay, classification) ->
                val seqInfo = uiState.paymentSequenceResolution.sequenceForPayment(pay.id)
                val instBadge = seqInfo?.displayBadgeLabel(lang)
                    ?: run {
                        val idx = pay.installmentCode.trim().split("/").getOrNull(1)?.toIntOrNull()
                        if (idx != null && idx > 0) {
                            if (lang == "en") "Payment #$idx" else "دفعة رقم $idx"
                        } else ""
                    }
                TenantPaymentBondCard(
                    pay = pay,
                    classification = classification,
                    instBadge = instBadge,
                    currency = currency,
                    lang = lang,
                    isSelectionMode = isSelectionMode,
                    isSelected = uiState.isCollectibleOpenClaim(pay) && pay.id in selectedPaymentIds,
                    legalLinkState = legalLookup.stateForPayment(pay.id),
                    onToggleSelection = { toggleSelectionForPayment(pay) },
                    onMarkPaymentPaid = { onMarkPaymentPaid(pay) },
                    onExportReceipt = { viaWhatsApp -> onExportSingleReceiptPdf(pay, viaWhatsApp) },
                    onRevert = if (onRevertPayment != null) {
                        { pendingReversalPayment = pay }
                    } else null,
                    displayAmount = uiState.resolvedClaimAmount(pay),
                    canCollect = uiState.isCollectibleOpenClaim(pay)
                )
            }
        }

        // 4B. Collapsible Contract Payment Installments Schedule (تقسيم دفعات العقد - قابلة للطي فوق المبالغ الإضافية)
        if (sortedContractInstallments.isNotEmpty()) {
            item(key = "tenant_contract_installments_card") {
                val todayRiyadh = remember(
                    timeRefreshSnapshot.sequence,
                    timeRefreshSnapshot.localDateIso,
                    timeRefreshSnapshot.timeZoneId
                ) { RiyadhDate.today() }
                val activeInstallments = remember(sortedContractInstallments, uiState.balanceResolution) {
                    sortedContractInstallments.filter { inst ->
                        val domainInst = inst.toDomain()
                        val ib = uiState.balanceResolution?.installmentBalanceFor(inst.id)
                        val isCancelled = ib?.isCancelled ?: (domainInst.status == InstallmentStatus.CANCELLED)
                        val isPendingReview = ib?.isPendingReview ?: (domainInst.approvalState == InstallmentApprovalState.PENDING_REVIEW)
                        !isCancelled && !isPendingReview
                    }
                }
                val totalExpected = remember(activeInstallments, uiState.balanceResolution) {
                    activeInstallments.sumOf { inst ->
                        uiState.balanceResolution?.installmentBalanceFor(inst.id)?.expectedHalalas ?: inst.expectedHalalas
                    } / 100.0
                }
                val totalCollected = remember(activeInstallments, uiState.balanceResolution) {
                    activeInstallments.sumOf { inst ->
                        uiState.balanceResolution?.installmentBalanceFor(inst.id)?.effectiveCollectedHalalas ?: inst.collectedHalalas
                    } / 100.0
                }
                val paidCount = remember(activeInstallments, uiState.balanceResolution, todayRiyadh) {
                    activeInstallments.count { inst ->
                        val ib = uiState.balanceResolution?.installmentBalanceFor(inst.id)
                        val effCollected = ib?.effectiveCollectedHalalas ?: inst.collectedHalalas
                        val effExpected = ib?.expectedHalalas ?: inst.expectedHalalas
                        val domainInst = inst.toDomain().copy(
                            expectedHalalas = effExpected,
                            collectedHalalas = effCollected
                        )
                        InstallmentStatusAutoUpdater.resolveStatus(domainInst, todayRiyadh) == InstallmentStatus.PAID
                    }
                }
                val progressRatio = if (totalExpected > 0.0) (totalCollected / totalExpected).toFloat().coerceIn(0f, 1f) else 0f

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .testTag("tenant_contract_installments_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showContractInstallments = !showContractInstallments }
                                .testTag("tenant_contract_installments_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Payments, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        tr(
                                            "دفعات العقد (${Formatters.formatCount(sortedContractInstallments.size)})",
                                            "Contract Payments (${Formatters.formatCount(sortedContractInstallments.size)})"
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        tr(
                                            "تقسيم دفعات الإيجار (${tenant.cycleEnum.localizedLabel(lang)})",
                                            "Contract rent installment breakdown (${tenant.cycleEnum.localizedLabel(lang)})"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(
                                    text = "${Formatters.formatCount(paidCount)}/${Formatters.formatCount(activeInstallments.size)}",
                                    containerColor = if (activeInstallments.isNotEmpty() && paidCount == activeInstallments.size) colors.successBg else colors.primaryAccent.copy(alpha = 0.12f),
                                    contentColor = if (activeInstallments.isNotEmpty() && paidCount == activeInstallments.size) colors.successText else colors.primaryAccent
                                )
                                Icon(
                                    imageVector = if (showContractInstallments) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showContractInstallments) {
                                        tr("طي دفعات العقد", "Collapse contract installments")
                                    } else {
                                        tr("عرض دفعات العقد", "Expand contract installments")
                                    },
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        // Collection progress on total contract installments
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    tr(
                                        "المسدد: ${Formatters.formatAmount(totalCollected, currency)}",
                                        "Collected: ${Formatters.formatAmount(totalCollected, currency)}"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    tr(
                                        "إجمالي العقد: ${Formatters.formatAmount(totalExpected, currency)}",
                                        "Total Rent: ${Formatters.formatAmount(totalExpected, currency)}"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progressRatio },
                                color = if (progressRatio >= 1f) colors.successText else colors.primaryAccent,
                                trackColor = colors.progressTrack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }

                        if (showContractInstallments) {
                            HorizontalDivider(color = colors.border)

                            sortedContractInstallments.forEachIndexed { idx, inst ->
                                val ib = uiState.balanceResolution?.installmentBalanceFor(inst.id)
                                val expectedHalalas = ib?.expectedHalalas ?: inst.expectedHalalas
                                val collectedHalalas = ib?.effectiveCollectedHalalas ?: inst.collectedHalalas
                                val remainingHalalas = ib?.remainingHalalas ?: (expectedHalalas - collectedHalalas).coerceAtLeast(0L)
                                val instExpected = MoneyHalala.toDisplayDouble(expectedHalalas)
                                val instCollected = MoneyHalala.toDisplayDouble(collectedHalalas)
                                val remaining = MoneyHalala.toDisplayDouble(remainingHalalas)
                                val domainInst = inst.toDomain().copy(
                                    expectedHalalas = expectedHalalas,
                                    collectedHalalas = collectedHalalas
                                )
                                val isPendingReview = ib?.isPendingReview ?: (domainInst.approvalState == InstallmentApprovalState.PENDING_REVIEW)
                                val effectiveStatus = when {
                                    ib?.isCancelled == true || domainInst.status == InstallmentStatus.CANCELLED -> "CANCELLED"
                                    isPendingReview -> "PENDING_REVIEW"
                                    else -> InstallmentStatusAutoUpdater.resolveStatus(domainInst, todayRiyadh).name
                                }
                                val displayPeriod = if (inst.periodIndex > 0) inst.periodIndex else idx + 1
                                val defaultTitle = if (lang == "en") "Payment #$displayPeriod" else "الدفعة #$displayPeriod"
                                val displayTitle = inst.title.ifBlank { defaultTitle }
                                val instLegalState = legalLookup.stateForInstallment(inst.id)

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.canvasBg,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("contract_installment_item_${inst.id}")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = displayTitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            val (pillBg, pillFg, pillLabel) = when (effectiveStatus) {
                                                "PAID" -> Triple(colors.successBg, colors.successText, tr("مسدد", "Paid"))
                                                "PARTIALLY_PAID" -> Triple(colors.amberBackground, colors.amberText, tr("مدفوع جزئياً", "Partially Paid"))
                                                "DUE" -> Triple(colors.amberBackground, colors.amberText, tr("مستحق اليوم", "Due Today"))
                                                "OVERDUE" -> Triple(colors.errorContainer, colors.error, tr("متأخر", "Overdue"))
                                                "PENDING_REVIEW" -> Triple(colors.primaryAccent.copy(alpha = 0.15f), colors.primaryAccent, tr("قيد المراجعة", "Under Review"))
                                                "CANCELLED" -> Triple(colors.canvasBg, colors.textMuted, tr("ملغى", "Cancelled"))
                                                else -> Triple(colors.canvasBg, colors.textMuted, tr("مجدول", "Scheduled"))
                                            }
                                            StatusPill(text = pillLabel, containerColor = pillBg, contentColor = pillFg)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = Formatters.formatDate(inst.dueDateMillis),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textMuted
                                            )
                                            Text(
                                                text = Formatters.formatAmount(instExpected, currency),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.primaryAccent
                                            )
                                        }
                                        if (instLegalState != LegalLinkBadgeState.NONE) {
                                            LegalLinkStatusBadge(
                                                state = instLegalState,
                                                modifier = Modifier.testTag("installment_legal_link_badge_${inst.id}")
                                            )
                                        }
                                        if (instCollected > 0.0 && remaining > 0.0) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    tr("المسدد: ${Formatters.formatAmount(instCollected, currency)}", "Paid: ${Formatters.formatAmount(instCollected, currency)}"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.successText
                                                )
                                                Text(
                                                    tr("المتبقي: ${Formatters.formatAmount(remaining, currency)}", "Remaining: ${Formatters.formatAmount(remaining, currency)}"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.amberText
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

        // 4C. Collapsible Additional Amounts Section (المبالغ الإضافية: عمولة السعي، التأمين، رسوم أخرى)
        if (additionalAmountReceipts.isNotEmpty()) {
            item(key = "tenant_additional_amounts_header") {
                val additionalTotal = remember(additionalAmountReceipts, uiState.balanceResolution) {
                    additionalAmountReceipts.sumOf { (pay, _) -> uiState.resolvedClaimAmount(pay) }
                }
                val typesSummary = remember(additionalAmountReceipts, lang) {
                    additionalAmountReceipts
                        .map { (_, cls) -> cls.effectiveCategory.localizedLabel(lang) }
                        .distinct()
                        .joinToString(" • ")
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .testTag("tenant_additional_amounts_section")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdditionalAmounts = !showAdditionalAmounts }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("tenant_additional_amounts_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = tr(
                                        "المبالغ الإضافية (${additionalAmountReceipts.size})",
                                        "Additional Amounts (${additionalAmountReceipts.size})"
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                StatusPill(
                                    text = Formatters.formatAmount(additionalTotal, currency),
                                    containerColor = colors.amberBackground,
                                    contentColor = colors.amberText,
                                    borderColor = colors.amberBorder
                                )
                            }
                            Text(
                                text = typesSummary,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (showAdditionalAmounts) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showAdditionalAmounts) {
                                tr("طي المبالغ الإضافية", "Collapse additional amounts")
                            } else {
                                tr("عرض المبالغ الإضافية", "Expand additional amounts")
                            },
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            if (showAdditionalAmounts) {
                items(additionalAmountReceipts, key = { (pay, _) -> "additional_${pay.id}" }) { (pay, classification) ->
                    TenantPaymentBondCard(
                        pay = pay,
                        classification = classification,
                        instBadge = "",
                        currency = currency,
                        lang = lang,
                        isSelectionMode = isSelectionMode,
                        isSelected = uiState.isCollectibleOpenClaim(pay) && pay.id in selectedPaymentIds,
                        legalLinkState = legalLookup.stateForPayment(pay.id),
                        onToggleSelection = { toggleSelectionForPayment(pay) },
                        onMarkPaymentPaid = { onMarkPaymentPaid(pay) },
                        onExportReceipt = { viaWhatsApp -> onExportSingleReceiptPdf(pay, viaWhatsApp) },
                        onRevert = if (onRevertPayment != null) {
                            { pendingReversalPayment = pay }
                        } else null,
                        displayAmount = uiState.resolvedClaimAmount(pay),
                        canCollect = uiState.isCollectibleOpenClaim(pay)
                    )
                }
            }
        }
        }

        if (selectedSection == TenantDetailSection.LEGAL_ACTIONS) {
            tenantLegalActionsSection(
                tenant = tenant,
                linkedUnits = linkedUnits,
                allProperties = uiState.properties,
                allUnits = uiState.units,
                tenantInstallments = tenantInstallments,
                tenantPayments = tenantPayments,
                legalActions = tenantLegalActions,
                legalActionEvents = tenantLegalEvents,
                currency = currency,
                lang = lang,
                filterMode = legalFilterMode,
                onFilterChange = { legalFilterMode = it },
                onAddNewClick = {
                    editingLegalAction = null
                    showLegalFormDialog = true
                },
                onEditAction = { act ->
                    editingLegalAction = act
                    showLegalFormDialog = true
                },
                onAddTimelineEvent = { act ->
                    timelineTargetAction = act
                },
                onDeleteAction = onDeleteLegalAction,
                onDeleteEvent = onDeleteLegalActionEvent,
                onExportLegalPdf = { viaWa, viaEmail ->
                    onExportTenantLegalPdf(tenant, viaWa, viaEmail)
                }
            )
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

                    if (tenant.isActive) {
                        OutlinedButton(
                            onClick = { showVacateDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("tenant_vacate_unit_button")
                        ) {
                            Icon(Icons.Rounded.ExitToApp, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("إخلاء الوحدة", "Vacate Unit"), color = colors.error)
                        }
                    }

                    OutlinedButton(
                        onClick = { showContactExportSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("tenant_export_to_contacts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContactPhone,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr("تصدير إلى جهات الاتصال", "Export to Contacts"),
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

        if (selectedSection == TenantDetailSection.PAYMENTS) {
            val selectedListForBatch = remember(tenantPayments, selectedPaymentIds, uiState.balanceResolution) {
                tenantPayments.filter { it.id in selectedPaymentIds && uiState.isCollectibleOpenClaim(it) }
            }
            val isBatchBarVisible = selectedListForBatch.isNotEmpty()
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isBatchBarVisible,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut()
                ) {
                    val selectedTotal = remember(selectedListForBatch, uiState.balanceResolution) {
                        selectedListForBatch.sumOf { uiState.resolvedClaimAmount(it) }
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.5.dp, colors.primaryAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tenant_payments_batch_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { selectedPaymentIds = emptySet() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tenant_payments_clear_selection_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("إلغاء التحديد", "Clear selection"), tint = colors.textMuted)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (lang == "en") {
                                        "Selected: ${selectedListForBatch.size} (${Formatters.formatAmount(selectedTotal, currency)})"
                                    } else {
                                        "المحدد: ${selectedListForBatch.size} (${Formatters.formatAmount(selectedTotal, currency)})"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = Formatters.formatAmount(selectedTotal, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.primaryAccent
                                )
                            }
                            Button(
                                onClick = {
                                    if (selectedListForBatch.isNotEmpty()) {
                                        onBatchPayPayments(selectedListForBatch)
                                        selectedPaymentIds = emptySet()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("tenant_payments_batch_collect_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tr("تحصيل المحدد", "Collect Selected"),
                                    color = colors.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLegalFormDialog) {
        LegalActionFormDialog(
            tenant = tenant,
            linkedUnits = linkedUnits,
            allProperties = uiState.properties,
            tenantInstallments = tenantInstallments,
            tenantPayments = tenantPayments,
            initialAction = editingLegalAction,
            currency = currency,
            onCopyDocumentUri = onCopyDocumentUri,
            onCopyDocumentUrisOrdered = onCopyDocumentUrisOrdered,
            onDismiss = {
                showLegalFormDialog = false
                editingLegalAction = null
            },
            onSave = { savedAction ->
                showLegalFormDialog = false
                editingLegalAction = null
                onSaveLegalAction(savedAction, null, savedAction.notes)
            }
        )
    }

    timelineTargetAction?.let { targetAction ->
        LegalTimelineEventDialog(
            action = targetAction,
            onCopyDocumentUri = onCopyDocumentUri,
            onCopyDocumentUrisOrdered = onCopyDocumentUrisOrdered,
            onDismiss = { timelineTargetAction = null },
            onSaveEvent = { newEvent, updateParent ->
                timelineTargetAction = null
                onAddLegalActionEvent(newEvent, updateParent)
            }
        )
    }

    if (showContactExportSheet) {
        ContactExportPreviewSheet(
            tenant = tenant,
            uiState = uiState,
            onDismiss = { showContactExportSheet = false },
            onOpenManageTemplates = onOpenContactExportTemplates,
            onLaunchInsertIntent = onLaunchContactInsertIntent
        )
    }

    // Full ID Image Dialog
    zoomedImagePath?.takeIf { it.isNotBlank() }?.let { imgPath ->
        Dialog(onDismissRequest = { zoomedImagePath = null }) {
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
                        IconButton(onClick = { zoomedImagePath = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق", "Close"), tint = colors.textPrimary)
                        }
                    }
                    val resolvedZoom = com.example.ui.components.rememberDisplayImageModel(
                        path = imgPath,
                        preferThumbnail = false
                    )
                    val zoomReq = remember(resolvedZoom, imgPath, context) {
                        coil.request.ImageRequest.Builder(context)
                            .data(resolvedZoom ?: File(imgPath))
                            .size(1400, 1400)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = zoomReq,
                        contentDescription = tr("صورة الهوية الكاملة", "Full ID Photo"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    OutlinedButton(
                        onClick = {
                            val opened = ReportExporter.openDocumentFile(context, imgPath, "image/*")
                            if (!opened) {
                                Toast.makeText(context, lLang(lang, "لا يوجد عارض صور متاح، جاري فتح المشاركة", "No image viewer available, opening share sheet"), Toast.LENGTH_SHORT).show()
                                ReportExporter.shareFile(context, File(imgPath), "image/*", "${lLang(lang, "صورة الهوية", "ID Photo")} - ${tenant.fullName}")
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
                    timeInMillis = tenant.leaseEndMillis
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
                                    timeInMillis = tenant.leaseEndMillis
                                    add(Calendar.MONTH, 6)
                                }.timeInMillis
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(tr("+ 6 أشهر", "+6 Months"), color = colors.primaryAccent) }
                        OutlinedButton(
                            onClick = {
                                newEndMillis = Calendar.getInstance().apply {
                                    timeInMillis = tenant.leaseEndMillis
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
                    if (onDeleteTenantWithResult != null) {
                        onDeleteTenantWithResult(tenant) { deleted ->
                            if (deleted) {
                                onBack()
                            } else {
                                showDeleteBlockedDialog = true
                            }
                        }
                    } else {
                        onDeleteTenant(tenant)
                        onBack()
                    }
                }) { Text(tr("حذف", "Delete"), color = colors.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
        )
    }

    if (showDeleteBlockedDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteBlockedDialog = false },
            containerColor = colors.surface,
            modifier = Modifier.testTag("tenant_delete_blocked_dialog"),
            title = {
                Text(
                    tr("يتعذر الحذف النهائي للمستأجر", "Cannot Permanently Delete Tenant"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    tr(
                        "يمتلك هذا المستأجر إيصالات أو تحصيلات أو إجراءات قانونية مرتبطة ولا يمكن حذفه نهائياً حفاظاً على السلامة المحاسبية. يمكنك أرشفة العقد أو إخلاء الوحدة بدلاً من ذلك.",
                        "This tenant has linked receipts, collections, or legal records and cannot be permanently deleted to preserve accounting integrity. You can archive the contract or vacate the unit instead."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                if (tenant.isActive) {
                    TextButton(
                        onClick = {
                            showDeleteBlockedDialog = false
                            showVacateDialog = true
                        },
                        modifier = Modifier.testTag("tenant_delete_blocked_vacate_button")
                    ) {
                        Text(
                            tr("أرشفة / إخلاء الوحدة", "Archive / Vacate Unit"),
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteBlockedDialog = false }) {
                    Text(tr("إغلاق", "Close"), color = colors.textMuted)
                }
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

    if (showSecondaryContactDialog) {
        var draftContactName by remember(tenant.id) { mutableStateOf("") }
        var draftSecondaryPhone by remember(tenant.id, tenant.secondaryPhone) { mutableStateOf(tenant.secondaryPhone) }
        var draftRole by remember(tenant.id) { mutableStateOf(UnitPersonRole.CONTACT_PERSON) }
        AlertDialog(
            onDismissRequest = { showSecondaryContactDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = {
                Text(
                    tr("إضافة مسؤول آخر", "Add Another Contact"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EmeraldTextField(
                        value = draftContactName,
                        onValueChange = { draftContactName = it },
                        label = tr("اسم المسؤول / الصفة (اختياري)", "Contact Name / Role (Optional)"),
                        placeholder = tr("مثال: الكفيل، الوكيل، الأخ...", "e.g., Guarantor, Agent, Relative..."),
                        imeAction = ImeAction.Next,
                        testTag = "secondary_contact_name_input"
                    )
                    EmeraldTextField(
                        value = draftSecondaryPhone,
                        onValueChange = { draftSecondaryPhone = it },
                        label = tr("رقم الجوال الإضافي", "Secondary Phone Number"),
                        placeholder = tr("05xxxxxxxx", "05xxxxxxxx"),
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done,
                        testTag = "secondary_contact_phone_input"
                    )
                    EmeraldDropdownSelector(
                        label = tr("الصفة / الدور", "Role"),
                        selectedText = draftRole.localizedLabel(lang),
                        options = UnitPersonRole.entries,
                        optionLabel = { it.localizedLabel(lang) },
                        onSelect = { draftRole = it }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleanedPhone = draftSecondaryPhone.trim()
                        val cleanedName = draftContactName.trim()
                        val updatedNotes = if (cleanedName.isNotBlank() && cleanedPhone.isNotBlank()) {
                            val entry = if (lang == "en") {
                                "Additional Contact: $cleanedName ($cleanedPhone)"
                            } else {
                                "مسؤول إضافي: $cleanedName ($cleanedPhone)"
                            }
                            if (tenant.notes.isBlank()) entry else "${tenant.notes}\n$entry"
                        } else {
                            tenant.notes
                        }
                        showSecondaryContactDialog = false
                        onUpdateTenant(
                            tenant.withAdditionalPhone(cleanedPhone).copy(notes = updatedNotes)
                        )
                        if (cleanedName.isNotBlank() || cleanedPhone.isNotBlank()) {
                            onAddResponsiblePerson?.invoke(
                                tenant,
                                ResponsiblePersonDraft(
                                    name = cleanedName,
                                    phone = cleanedPhone,
                                    role = draftRole
                                )
                            )
                        }
                    },
                    modifier = Modifier.testTag("secondary_contact_save_button")
                ) {
                    Text(tr("حفظ", "Save"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSecondaryContactDialog = false }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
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
                        if (lang == "en") {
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TenantPaymentBondCard(
    pay: PaymentEntity,
    classification: BondClassification,
    instBadge: String,
    currency: String,
    lang: String,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    legalLinkState: LegalLinkBadgeState,
    onToggleSelection: () -> Unit,
    onMarkPaymentPaid: () -> Unit,
    onExportReceipt: (viaWhatsApp: Boolean) -> Unit,
    onRevert: (() -> Unit)? = null,
    displayAmount: Double = pay.amount,
    canCollect: Boolean = pay.isUnpaidOpen
) {
    val colors = AppColors.current
    val canSelect = canCollect
    val categoryLabel = classification.effectiveCategory.localizedLabel(lang)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) colors.primaryAccent.copy(alpha = 0.08f) else colors.surface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) colors.primaryAccent else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = {
                    if (isSelectionMode && canSelect) onToggleSelection()
                },
                onLongClick = {
                    if (canSelect) onToggleSelection()
                }
            )
            .testTag("tenant_payment_card_${pay.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode && canSelect) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = tr("تحديد السند", "Select receipt"),
                        tint = if (isSelected) colors.primaryAccent else colors.textMuted,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (classification.isContractInstallment) {
                                "${pay.receiptNumber} • $categoryLabel"
                            } else {
                                pay.receiptNumber.ifBlank { categoryLabel }
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (classification.isContractInstallment && instBadge.isNotBlank()) {
                            StatusPill(
                                text = instBadge,
                                containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                contentColor = colors.primaryAccent,
                                modifier = Modifier.testTag("tenant_payment_installment_code_${pay.id}")
                            )
                        } else if (!classification.isContractInstallment) {
                            StatusPill(
                                text = categoryLabel,
                                containerColor = colors.amberBackground,
                                contentColor = colors.amberText,
                                borderColor = colors.amberBorder,
                                modifier = Modifier.testTag("tenant_additional_bond_type_${pay.id}")
                            )
                        }
                    }
                    if (!classification.isContractInstallment && pay.notes.isNotBlank()) {
                        Text(
                            text = pay.notes.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                    Text(
                        Formatters.formatAmount(displayAmount, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    PaymentStatusPill(pay.status, pay.statusEnum.localizedLabel(lang))
                    if (legalLinkState != LegalLinkBadgeState.NONE) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LegalLinkStatusBadge(
                            state = legalLinkState,
                            modifier = Modifier.testTag("payment_legal_link_badge_${pay.id}")
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val compactPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                if (canSelect) {
                    Button(
                        onClick = onMarkPaymentPaid,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        contentPadding = compactPadding,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("tenant_payment_confirm_${pay.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = tr("تأكيد", "Confirm"),
                            color = colors.onPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = { onExportReceipt(false) },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.primaryAccent),
                    contentPadding = compactPadding,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("tenant_payment_receipt_${pay.id}")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tr("الإيصال", "Receipt"),
                        color = colors.primaryAccent,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { onExportReceipt(true) },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.border),
                    contentPadding = compactPadding,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("tenant_payment_whatsapp_${pay.id}")
                ) {
                    WhatsAppIcon(contentDescription = null, tint = colors.secondaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tr("واتساب", "WhatsApp"),
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (pay.statusEnum == PaymentStatus.PAID && onRevert != null) {
                    IconButton(
                        onClick = onRevert,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("tenant_payment_revert_${pay.id}")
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

