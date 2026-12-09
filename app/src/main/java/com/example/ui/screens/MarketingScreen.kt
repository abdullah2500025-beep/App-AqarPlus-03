package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CustomScheduleDraft
import com.example.data.local.DelimitedPathCodec
import com.example.data.local.LeadAndTenantDedupHelper
import com.example.data.local.LeadApprovalResult
import com.example.data.local.LeadSaveResult
import com.example.data.local.LeadStatus
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.MediaBatchCopyResult
import com.example.data.local.OfferMediaHelper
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.safeRequestFocus
import com.example.localization.formatFloorDisplay
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import java.io.File
import java.util.Calendar

@Composable
fun MarketingScreen(
    uiState: MainUiState,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onSaveOffer: (MarketingOfferEntity) -> Unit,
    onDeleteOffer: (MarketingOfferEntity) -> Unit,
    onConvertLeadToTenant: (TenantEntity, List<CustomScheduleDraft>) -> Unit,
    onOpenCompanyInfo: () -> Unit,
    onSaveLead: (MarketingLeadEntity, ((LeadSaveResult) -> Unit)?) -> Unit = { _, _ -> },
    onUpdateLeadStatus: (MarketingLeadEntity, LeadStatus) -> Unit = { _, _ -> },
    onDeleteLead: (MarketingLeadEntity) -> Unit = {},
    onApproveLead: (
        lead: MarketingLeadEntity,
        targetUnitId: Long?,
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        rentAmountOverride: Double?,
        paymentCycle: PaymentCycle,
        brokerageFee: Double,
        securityDeposit: Double,
        earlyCancellationFee: Double,
        approvalNote: String,
        onResult: ((LeadApprovalResult) -> Unit)?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onOpenTenantDetail: (Long) -> Unit = {},
    onOpenUnitDetail: (Long) -> Unit = {},
    onCopyOrderedMediaUris: (List<Uri>, String, (MediaBatchCopyResult) -> Unit) -> Unit = { _, _, _ -> },
    initialTab: Int = 0,
    isRouteActive: Boolean = true,
    onApproveLeadWithFirstDue: ((
        lead: MarketingLeadEntity,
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
        onResult: ((LeadApprovalResult) -> Unit)?
    ) -> Unit)? = null
) {
    val colors = AppColors.current
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    val tabStateHolder = rememberSaveableStateHolder()
    var editingOffer by remember { mutableStateOf<MarketingOfferEntity?>(null) }
    var showOfferSheet by remember { mutableStateOf(false) }

    var editingLead by remember { mutableStateOf<MarketingLeadEntity?>(null) }
    var showLeadSheet by remember { mutableStateOf(false) }
    var approvingLead by remember { mutableStateOf<MarketingLeadEntity?>(null) }

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = colors.surface,
                contentColor = colors.primaryAccent
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            text = tr("المهتمون (${uiState.marketingLeads.size})", "Leads (${uiState.marketingLeads.size})"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("marketing_tab_leads")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(tr("العروض", "Offers"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("marketing_tab_offers")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(tr("تسجيل مهتم", "Add Lead"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("marketing_tab_lead")
                )
            }

            tabStateHolder.SaveableStateProvider(selectedTab) {
                when (selectedTab) {
                    0 -> MarketingLeadsTab(
                        uiState = uiState,
                        onCreateLead = {
                            editingLead = null
                            showLeadSheet = true
                        },
                        onEditLead = {
                            editingLead = it
                            showLeadSheet = true
                        },
                        onUpdateLeadStatus = onUpdateLeadStatus,
                        onDeleteLead = onDeleteLead,
                        onApproveLead = { approvingLead = it },
                        onOpenTenantDetail = onOpenTenantDetail,
                        onOpenUnitDetail = onOpenUnitDetail
                    )
                    1 -> MarketingOffersTab(
                        uiState = uiState,
                        onCreateOffer = {
                            editingOffer = null
                            showOfferSheet = true
                        },
                        onEditOffer = {
                            editingOffer = it
                            showOfferSheet = true
                        },
                        onDeleteOffer = onDeleteOffer
                    )
                    else -> NewLeadSubmissionTab(
                        uiState = uiState,
                        onCopyDocumentUri = onCopyDocumentUri,
                        onSaveLead = onSaveLead,
                        onApproveLead = onApproveLead,
                        onConvertLeadToTenant = onConvertLeadToTenant,
                        onLeadSavedOrApproved = { selectedTab = 0 },
                        onOpenCompanyInfo = onOpenCompanyInfo
                    )
                }
            }
        }

    if (showOfferSheet) {
        MarketingOfferFormSheet(
            existing = editingOffer,
            properties = uiState.properties,
            units = uiState.units,
            currency = uiState.settings.currencySymbol,
            officeName = uiState.settings.officeName,
            onCopyDocumentUri = onCopyDocumentUri,
            onCopyOrderedMediaUris = onCopyOrderedMediaUris,
            onDismiss = { showOfferSheet = false },
            onSave = { offer ->
                onSaveOffer(offer)
                showOfferSheet = false
            }
        )
    }

    if (showLeadSheet) {
        MarketingLeadFormSheet(
            existing = editingLead,
            properties = uiState.properties,
            units = uiState.units,
            existingLeads = uiState.marketingLeads,
            existingTenants = uiState.tenants,
            currency = uiState.settings.currencySymbol,
            onCopyDocumentUri = onCopyDocumentUri,
            onDismiss = { showLeadSheet = false },
            onSave = { lead, onResult ->
                onSaveLead(lead) { result ->
                    onResult(result)
                }
            }
        )
    }

    approvingLead?.let { targetLead ->
        ApproveLeadBottomSheet(
            lead = targetLead,
            properties = uiState.properties,
            units = uiState.units,
            existingTenants = uiState.tenants,
            currency = uiState.settings.currencySymbol,
            onDismiss = { approvingLead = null },
            onOpenExistingTenant = { tenantId ->
                approvingLead = null
                onOpenTenantDetail(tenantId)
            },
            onConfirmApprove = { unitId, startMs, endMs, rentOverride, cycle, brok, sec, early, note, onResult ->
                onApproveLead(
                    targetLead,
                    unitId,
                    startMs,
                    endMs,
                    rentOverride,
                    cycle,
                    brok,
                    sec,
                    early,
                    note
                ) { res ->
                    onResult(res)
                }
            },
            onConfirmApproveWithFirstDue = onApproveLeadWithFirstDue?.let { callback ->
                { unitId, startMs, endMs, rentOverride, cycle, brok, sec, early, note, firstDue, onResult ->
                    callback(
                        targetLead,
                        unitId,
                        startMs,
                        endMs,
                        rentOverride,
                        cycle,
                        brok,
                        sec,
                        early,
                        note,
                        firstDue
                    ) { res ->
                        onResult(res)
                    }
                }
            }
        )
    }
    }
}

@Composable
private fun MarketingOffersTab(
    uiState: MainUiState,
    onCreateOffer: () -> Unit,
    onEditOffer: (MarketingOfferEntity) -> Unit,
    onDeleteOffer: (MarketingOfferEntity) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val currency = uiState.settings.currencySymbol
    val vacantUnits = uiState.units.filter { it.statusEnum == UnitStatus.VACANT }
    var shareErrorDialog by remember { mutableStateOf<Pair<MarketingOfferEntity, String>?>(null) }
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.primaryAccent.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            tr("قوالب تسويق الوحدات المتاحة", "Available Unit Marketing Templates"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            tr(
                                "جهز العرض بعدة صور وفيديوهات مع النص الإعلاني لمشاركتها بالترتيب عبر واتساب وتطبيقات المراسلة (${vacantUnits.size} وحدة شاغرة)",
                                "Prepare offers with multiple photos, videos, and ad copy to share in order on WhatsApp and messaging apps (${vacantUnits.size} vacant units)"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onCreateOffer,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.testTag("add_marketing_offer_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("عرض جديد", "New Offer"), color = colors.onPrimary)
                    }
                }
            }
        }

        if (uiState.marketingOffers.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Campaign,
                    title = tr("لا توجد قوالب عروض محفوظة بعد", "No marketing offer templates saved yet"),
                    subtitle = tr(
                        "أضف قالب عرض لوحدة شاغرة يتضمن صوراً وفيديوهات متعددة ورسالة جاهزة لإرسالها للعملاء المهتمين.",
                        "Create an offer template for a vacant unit with multiple photos, videos, and a ready message for prospective tenants."
                    ),
                    actionLabel = tr("إنشاء قالب عرض الآن", "Create Offer Template Now"),
                    onActionClick = onCreateOffer
                )
            }
        } else {
            items(uiState.marketingOffers, key = { it.id }) { offer ->
                val orderedMedia = offer.orderedMediaPaths
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offer_card_${offer.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(offer.title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                val loc = listOf(offer.propertyNameSnapshot, offer.unitNumberSnapshot).filter { it.isNotBlank() }
                                    .joinToString(tr(" - وحدة ", " - Unit "))
                                if (loc.isNotBlank()) {
                                    Text(loc, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                }
                            }
                            if (offer.rentAmount > 0.0) {
                                StatusPill(
                                    text = Formatters.formatAmount(offer.rentAmount, currency),
                                    containerColor = colors.successBg,
                                    contentColor = colors.successText,
                                    borderColor = colors.successBorder
                                )
                            }
                        }

                        if (orderedMedia.isNotEmpty()) {
                            val photosCount = orderedMedia.count { !OfferMediaHelper.isVideoPath(it) }
                            val videosCount = orderedMedia.count { OfferMediaHelper.isVideoPath(it) }
                            Text(
                                text = tr(
                                    "الوسائط المرفقة بالترتيب: ${photosCount} صورة • ${videosCount} فيديو",
                                    "Ordered media attachments: $photosCount photo(s) • $videosCount video(s)"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            val mediaScrollState = rememberScrollState()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(mediaScrollState),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                orderedMedia.forEachIndexed { idx, path ->
                                    val file = remember(path) { File(path) }
                                    val isMissing = remember(path) { !file.exists() || file.length() <= 0L }
                                    val isVideo = OfferMediaHelper.isVideoPath(path)
                                    Box(
                                        modifier = Modifier
                                            .size(76.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    isMissing -> colors.errorContainer
                                                    isVideo -> colors.primary.copy(alpha = 0.14f)
                                                    else -> colors.canvasBg
                                                }
                                            )
                                    ) {
                                        when {
                                            isMissing -> {
                                                Column(
                                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(Icons.Rounded.BrokenImage, contentDescription = tr("ملف تالف", "Corrupt file"), tint = colors.error, modifier = Modifier.size(20.dp))
                                                    Text(tr("مفقود", "Missing"), style = MaterialTheme.typography.labelSmall, color = colors.error)
                                                }
                                            }
                                            isVideo -> {
                                                Column(
                                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(Icons.Rounded.VideoLibrary, contentDescription = tr("فيديو ${idx + 1}", "Video ${idx + 1}"), tint = colors.primaryAccent)
                                                    Text(tr("فيديو", "Video"), style = MaterialTheme.typography.labelSmall, color = colors.primaryAccent)
                                                }
                                            }
                                            else -> {
                                                val ctx = androidx.compose.ui.platform.LocalContext.current
                                                val resolvedThumb = com.example.ui.components.rememberDisplayImageModel(
                                                    path = file.absolutePath,
                                                    preferThumbnail = true
                                                )
                                                val thumbReq = remember(resolvedThumb, file, ctx) {
                                                    coil.request.ImageRequest.Builder(ctx)
                                                        .data(resolvedThumb ?: file)
                                                        .size(220, 220)
                                                        .crossfade(false)
                                                        .build()
                                                }
                                                AsyncImage(
                                                    model = thumbReq,
                                                    contentDescription = tr("صورة ${idx + 1}", "Photo ${idx + 1}"),
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isMissing) colors.error else colors.primary,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(4.dp)
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onPrimary,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = offer.offerMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    when (val result = ReportExporter.shareOfferToWhatsApp(
                                        context = context,
                                        message = offer.offerMessage,
                                        mediaPaths = orderedMedia
                                    )) {
                                        is ReportExporter.OfferShareResult.Success -> Unit
                                        is ReportExporter.OfferShareResult.AttachmentFailure -> {
                                            shareErrorDialog = offer to result.message
                                        }
                                        is ReportExporter.OfferShareResult.NoTargetApp -> {
                                            shareErrorDialog = offer to result.message
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_offer_whatsapp_${offer.id}")
                            ) {
                                WhatsAppIcon(contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("إرسال عبر واتساب", "Send via WhatsApp"), color = colors.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = {
                                    when (val result = ReportExporter.shareOfferToChooser(
                                        context = context,
                                        message = offer.offerMessage,
                                        mediaPaths = orderedMedia
                                    )) {
                                        is ReportExporter.OfferShareResult.Success -> Unit
                                        is ReportExporter.OfferShareResult.AttachmentFailure -> {
                                            shareErrorDialog = offer to result.message
                                        }
                                        is ReportExporter.OfferShareResult.NoTargetApp -> {
                                            shareErrorDialog = offer to result.message
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("share_offer_apps_${offer.id}")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = tr("مشاركة لتطبيقات أخرى", "Share to other apps"), tint = colors.primaryAccent)
                            }
                            IconButton(onClick = { onEditOffer(offer) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = tr("تعديل", "Edit"), tint = colors.primaryAccent)
                            }
                            IconButton(onClick = { onDeleteOffer(offer) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    shareErrorDialog?.let { (failedOffer, errorMessage) ->
        AlertDialog(
            onDismissRequest = { shareErrorDialog = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.error)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr("تعذر إرسال مرفقات العرض", "Failed to share offer media"), color = colors.textPrimary)
                }
            },
            text = {
                Text(
                    text = tr(
                        "$errorMessage\n\nلم يتم الإرسال بنص فقط حفاظاً على ظهور الوسائط للعميل. يمكنك تعديل العرض لإعادة إرفاق الملفات أو حذف الملف التالف.",
                        "$errorMessage\n\nText-only sending was skipped to ensure media reaches the client. Edit the offer to re-attach or remove the corrupt file."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        shareErrorDialog = null
                        onEditOffer(failedOffer)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("fix_offer_media_button")
                ) {
                    Text(tr("تعديل المرفقات", "Edit Attachments"), color = colors.onPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { shareErrorDialog = null }) {
                    Text(tr("إغلاق", "Close"), color = colors.textPrimary)
                }
            },
            modifier = Modifier.testTag("offer_share_error_dialog")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketingOfferFormSheet(
    existing: MarketingOfferEntity?,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    currency: String,
    officeName: String,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onCopyOrderedMediaUris: (List<Uri>, String, (MediaBatchCopyResult) -> Unit) -> Unit = { uris, prefix, onComplete ->
        // Fallback compatibility path if caller didn't wire batch copy
        if (uris.isEmpty()) {
            onComplete(MediaBatchCopyResult(emptyList(), emptyList()))
        } else {
            val collected = mutableListOf<com.example.data.local.CopiedMediaItem>()
            var remaining = uris.size
            uris.forEachIndexed { idx, uri ->
                onCopyDocumentUri(uri, prefix) { path, mime ->
                    val isVid = mime.startsWith("video/") || OfferMediaHelper.isVideoPath(path)
                    collected.add(
                        com.example.data.local.CopiedMediaItem(
                            filePath = path,
                            mimeType = mime,
                            displayName = File(path).name.ifBlank { "media_$idx" },
                            isVideo = isVid
                        )
                    )
                    remaining--
                    if (remaining == 0) {
                        onComplete(MediaBatchCopyResult(collected, emptyList()))
                    }
                }
            }
        }
    },
    onDismiss: () -> Unit,
    onSave: (MarketingOfferEntity) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val vacantFirst = remember(units, existing) {
        units
            .filter { it.statusEnum.isLeasable || it.id == existing?.unitId }
            .sortedBy { if (it.statusEnum == UnitStatus.VACANT) 0 else 1 }
    }
    var selectedUnit by remember {
        mutableStateOf(units.find { it.id == existing?.unitId } ?: vacantFirst.firstOrNull())
    }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var rentText by remember {
        mutableStateOf(
            (existing?.rentAmount ?: selectedUnit?.rentAmount)?.takeIf { it > 0 }?.toInt()?.toString() ?: ""
        )
    }
    var message by remember {
        mutableStateOf(
            existing?.offerMessage ?: buildDefaultOfferMessage(
                unit = selectedUnit,
                property = properties.find { it.id == selectedUnit?.propertyId },
                currency = currency,
                officeName = officeName,
                lang = lang
            )
        )
    }
    val orderedMediaPaths = remember {
        mutableStateListOf<String>().apply {
            existing?.orderedMediaPaths?.let { addAll(it) }
        }
    }
    var mediaErrorMsg by remember { mutableStateOf<String?>(null) }

    fun handlePickedMedia(uris: List<Uri>, prefix: String) {
        if (uris.isEmpty()) return
        onCopyOrderedMediaUris(uris, prefix) { batch ->
            batch.copiedItems.forEach { item ->
                if (!orderedMediaPaths.contains(item.filePath)) {
                    orderedMediaPaths.add(item.filePath)
                }
            }
            mediaErrorMsg = if (batch.failedItems.isNotEmpty()) {
                val reasons = batch.failedItems.joinToString("\n") { "• ${it.reason}" }
                lLang(lang, "فشل إرفاق ${batch.failedItems.size} ملف:\n$reasons", "Failed to attach ${batch.failedItems.size} file(s):\n$reasons")
            } else {
                null
            }
        }
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15)
    ) { uris ->
        handlePickedMedia(uris, "offer_img")
    }

    val multiVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        handlePickedMedia(uris, "offer_vid")
    }

    val mixedMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15)
    ) { uris ->
        handlePickedMedia(uris, "offer_media")
    }

    val titleFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }
    val messageFocus = remember { FocusRequester() }

    val photosCount = orderedMediaPaths.count { !OfferMediaHelper.isVideoPath(it) }
    val videosCount = orderedMediaPaths.count { OfferMediaHelper.isVideoPath(it) }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(
                text = if (existing == null) tr("إنشاء قالب عرض وحدة للإيجار", "Create Rental Offer Template") else tr("تعديل قالب العرض", "Edit Offer Template"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            UnitSmartSelectionField(
                label = tr("الوحدة المتاحة للتأجير", "Available Unit"),
                units = vacantFirst,
                properties = properties,
                selectedUnitId = selectedUnit?.id,
                onSelectUnit = { chosen ->
                    selectedUnit = chosen
                    if (chosen != null) {
                        val prop = properties.find { it.id == chosen.propertyId }
                        if (title.isBlank()) {
                            title = if (lang == "en") {
                                "Offer: ${prop?.name ?: ""} - Unit ${chosen.unitNumber}"
                            } else {
                                "عرض ${prop?.name ?: ""} - وحدة ${chosen.unitNumber}"
                            }
                        }
                        rentText = chosen.rentAmount.toInt().toString()
                        message = buildDefaultOfferMessage(chosen, prop, currency, officeName, lang)
                    }
                },
                allowUnassignedOption = true,
                unassignedTitle = lLang(lang, "عرض عام غير مرتبط بوحدة", "General offer (no specific unit)"),
                showRentInSubtitle = true,
                currencySymbol = currency,
                leadingIcon = Icons.Rounded.Apartment,
                testTag = "offer_unit_selector"
            )

            EmeraldTextField(
                value = title,
                onValueChange = { title = it },
                label = tr("عنوان العرض", "Offer Title"),
                placeholder = tr("مثال: شقة فاخرة للإيجار - برج النخيل", "e.g., Luxury Apartment for Rent - Al Nakheel Tower"),
                required = true,
                imeAction = ImeAction.Next,
                focusRequester = titleFocus,
                nextFocusRequester = rentFocus
            )

            EmeraldTextField(
                value = rentText,
                onValueChange = { rentText = it },
                label = tr("السعر المطلوب للإيجار ($currency)", "Asking Rent ($currency)"),
                placeholder = "3500",
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next,
                focusRequester = rentFocus,
                nextFocusRequester = messageFocus
            )

            Text(
                text = tr("الوسائط المرفقة ($photosCount صور • $videosCount فيديو)", "Attached Media ($photosCount photos • $videosCount videos)"),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        multiPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.primaryAccent),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("offer_pick_photos_button")
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("صور ($photosCount)", "Photos ($photosCount)"), color = colors.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = {
                        multiVideoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (videosCount > 0) colors.successBorder else colors.primaryAccent),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("offer_pick_videos_button")
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("فيديوهات ($videosCount)", "Videos ($videosCount)"), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            OutlinedButton(
                onClick = {
                    mixedMediaPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.inputBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offer_pick_mixed_button")
            ) {
                Icon(Icons.Rounded.PermMedia, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("إضافة صور وفيديوهات معاً بالترتيب", "Add photos & videos together in order"), color = colors.textPrimary)
            }

            if (mediaErrorMsg != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.errorContainer,
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offer_media_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = mediaErrorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { mediaErrorMsg = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق التنبيه", "Close alert"), tint = colors.error, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (orderedMediaPaths.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offer_ordered_media_list")
                ) {
                    Text(
                        text = tr("ترتيب الإرسال الفعلي (يمكنك تقديم أو تأخير أي ملف):", "Sending order (move files up or down):"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                    orderedMediaPaths.forEachIndexed { idx, path ->
                        val file = File(path)
                        val isMissing = !file.exists() || file.length() <= 0L
                        val isVideo = OfferMediaHelper.isVideoPath(path)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isMissing) colors.errorContainer else colors.canvasBg,
                            border = BorderStroke(1.dp, if (isMissing) colors.error else colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offer_media_item_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isMissing) colors.error else colors.primary
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isMissing) {
                                    Icon(Icons.Rounded.BrokenImage, contentDescription = tr("ملف تالف", "Corrupt file"), tint = colors.error, modifier = Modifier.size(36.dp))
                                } else if (isVideo) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.VideoLibrary, contentDescription = tr("فيديو", "Video"), tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                                    }
                                } else {
                                    val ctx = androidx.compose.ui.platform.LocalContext.current
                                    val resolvedThumb = com.example.ui.components.rememberDisplayImageModel(
                                        path = file.absolutePath,
                                        preferThumbnail = true
                                    )
                                    val thumbReq = remember(resolvedThumb, file, ctx) {
                                        coil.request.ImageRequest.Builder(ctx)
                                            .data(resolvedThumb ?: file)
                                            .size(120, 120)
                                            .crossfade(false)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = thumbReq,
                                        contentDescription = tr("صورة", "Photo"),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isVideo) tr("فيديو #${idx + 1}", "Video #${idx + 1}") else tr("صورة #${idx + 1}", "Photo #${idx + 1}"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isMissing) colors.error else colors.textPrimary
                                    )
                                    Text(
                                        text = if (isMissing) tr("الملف غير متاح أو فارغ — يرجى إزالته", "File unavailable or empty — please remove") else file.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMissing) colors.error else colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            val item = orderedMediaPaths.removeAt(idx)
                                            orderedMediaPaths.add(idx - 1, item)
                                        }
                                    },
                                    enabled = idx > 0,
                                    modifier = Modifier.testTag("offer_media_move_up_$idx")
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = tr("تقديم الترتيب", "Move up"), tint = if (idx > 0) colors.primaryAccent else colors.textMuted.copy(alpha = 0.35f))
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < orderedMediaPaths.lastIndex) {
                                            val item = orderedMediaPaths.removeAt(idx)
                                            orderedMediaPaths.add(idx + 1, item)
                                        }
                                    },
                                    enabled = idx < orderedMediaPaths.lastIndex,
                                    modifier = Modifier.testTag("offer_media_move_down_$idx")
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = tr("تأخير الترتيب", "Move down"), tint = if (idx < orderedMediaPaths.lastIndex) colors.primaryAccent else colors.textMuted.copy(alpha = 0.35f))
                                }
                                IconButton(
                                    onClick = { orderedMediaPaths.removeAt(idx) },
                                    modifier = Modifier.testTag("offer_media_remove_$idx")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف المرفق", "Remove attachment"), tint = colors.error)
                                }
                            }
                        }
                    }
                }
            }

            EmeraldTextField(
                value = message,
                onValueChange = { message = it },
                label = tr("رسالة العرض الجاهزة للواتساب وتطبيقات المراسلة", "Offer Message Ready for WhatsApp & Messaging Apps"),
                placeholder = tr("اكتب تفاصيل الوحدة والمميزات والسعر...", "Write unit details, highlights, and rent price..."),
                imeAction = ImeAction.Done,
                focusRequester = messageFocus,
                singleLine = false
            )

            Button(
                onClick = {
                    val missingItems = orderedMediaPaths.filter {
                        val f = File(it)
                        !f.exists() || f.length() <= 0L
                    }
                    if (missingItems.isNotEmpty()) {
                        mediaErrorMsg = lLang(
                            lang,
                            "يوجد ${missingItems.size} مرفق غير صالح أو مفقود. يرجى إزالته أو استبداله قبل الحفظ.",
                            "${missingItems.size} attachment(s) are invalid or missing. Remove or replace them before saving."
                        )
                        return@Button
                    }
                    val prop = properties.find { it.id == selectedUnit?.propertyId }
                    val orderedList = orderedMediaPaths.toList()
                    val photosOnly = orderedList.filterNot { OfferMediaHelper.isVideoPath(it) }
                    val videosOnly = orderedList.filter { OfferMediaHelper.isVideoPath(it) }
                    onSave(
                        MarketingOfferEntity(
                            id = existing?.id ?: 0L,
                            title = title.ifBlank { lLang(lang, "عرض تأجير وحدة", "Unit Rental Offer") }.trim(),
                            propertyId = prop?.id,
                            propertyNameSnapshot = prop?.name ?: "",
                            unitId = selectedUnit?.id,
                            unitNumberSnapshot = selectedUnit?.unitNumber ?: "",
                            rentAmount = rentText.toDoubleOrNull() ?: 0.0,
                            offerMessage = message.trim(),
                            photoPathsJoined = DelimitedPathCodec.encodePaths(photosOnly, pipeSingleSeparator = true),
                            videoPath = DelimitedPathCodec.encodePaths(videosOnly, pipeSingleSeparator = true),
                            orderedMediaPathsJoined = DelimitedPathCodec.encodePaths(orderedList, pipeSingleSeparator = true)
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_offer_button")
            ) {
                Text(tr("حفظ قالب العرض", "Save Offer Template"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
            }
    }
}

private fun buildDefaultOfferMessage(
    unit: UnitEntity?,
    property: PropertyEntity?,
    currency: String,
    officeName: String,
    lang: String = "ar"
): String {
    if (lang == "en") {
        val office = officeName.ifBlank { "Property Management" }
        if (unit == null) return "Featured residential unit available for rent with $office. Reply to this message for details & viewing."
        return buildString {
            appendLine("Featured rental opportunity from $office")
            property?.let { appendLine("• Property: ${it.name} (${it.location})") }
            appendLine("• Unit: ${unit.unitNumber} - ${formatFloorDisplay(unit.floor, lang)}")
            appendLine("• Rent: ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.localizedLabel(lang)})")
            append("We're happy to answer inquiries and schedule a viewing.")
        }
    }
    if (unit == null) return "وحدة سكنية مميزة متاحة للإيجار لدى $officeName. للتواصل والمعاينة يرجى الرد على هذه الرسالة."
    return buildString {
        appendLine("فرصة تأجير مميزة من ${officeName.ifBlank { "إدارة الأملاك" }}")
        property?.let { appendLine("• العقار: ${it.name} (${it.location})") }
        appendLine("• الوحدة رقم: ${unit.unitNumber} - الدور ${unit.floor}")
        appendLine("• قيمة الإيجار: ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel})")
        append("للاستفسار وحجز موعد المعاينة يسعدنا تواصلكم.")
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun NewLeadSubmissionTab(
    uiState: MainUiState,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onSaveLead: (MarketingLeadEntity, ((LeadSaveResult) -> Unit)?) -> Unit,
    onApproveLead: (
        lead: MarketingLeadEntity,
        targetUnitId: Long?,
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        rentAmountOverride: Double?,
        paymentCycle: PaymentCycle,
        brokerageFee: Double,
        securityDeposit: Double,
        earlyCancellationFee: Double,
        approvalNote: String,
        onResult: ((LeadApprovalResult) -> Unit)?
    ) -> Unit,
    onConvertLeadToTenant: (TenantEntity, List<CustomScheduleDraft>) -> Unit,
    onLeadSavedOrApproved: () -> Unit,
    onOpenCompanyInfo: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val settings = uiState.settings
    val currency = settings.currencySymbol

    var selectedProperty by remember { mutableStateOf(uiState.properties.firstOrNull()) }
    val selectedUnitIds = remember { mutableStateListOf<Long>() }
    val propertyUnits = remember(selectedProperty, uiState.units) {
        val pid = selectedProperty?.id
        val base = if (pid == null) uiState.units else uiState.units.filter { it.propertyId == pid }
        base.filter { it.statusEnum.isLeasable }
    }

    var tenantType by rememberSaveable { mutableStateOf(TenantType.INDIVIDUAL) }
    var leadName by rememberSaveable { mutableStateOf("") }
    var primaryPhone by rememberSaveable { mutableStateOf("") }
    val extraPhones = remember { mutableStateListOf("") }
    var nationalIdNumber by rememberSaveable { mutableStateOf("") }
    var idDocPath by rememberSaveable { mutableStateOf("") }
    var birthDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var showBirthDatePicker by remember { mutableStateOf(false) }

    var rentAmountText by rememberSaveable { mutableStateOf("") }
    var paymentCycle by rememberSaveable { mutableStateOf(PaymentCycle.MONTHLY) }
    var customScheduleNote by rememberSaveable { mutableStateOf("") }
    var brokerageFeeText by rememberSaveable { mutableStateOf("") }
    var securityDepositText by rememberSaveable { mutableStateOf("") }
    var earlyCancelFeeText by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val cleanedExtraPhones = extraPhones.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    val liveDupLead = remember(primaryPhone, cleanedExtraPhones, nationalIdNumber, uiState.marketingLeads, lang) {
        LeadAndTenantDedupHelper.findDuplicateLead(
            primaryPhone = primaryPhone,
            secondaryPhone = cleanedExtraPhones.firstOrNull().orEmpty(),
            additionalPhones = cleanedExtraPhones,
            nationalIdNumber = nationalIdNumber,
            existingLeads = uiState.marketingLeads,
            languageCode = lang
        )
    }
    val liveDupTenant = remember(primaryPhone, cleanedExtraPhones, nationalIdNumber, uiState.tenants, lang) {
        LeadAndTenantDedupHelper.findDuplicateTenant(
            primaryPhone = primaryPhone,
            secondaryPhone = cleanedExtraPhones.firstOrNull().orEmpty(),
            additionalPhones = cleanedExtraPhones,
            nationalIdNumber = nationalIdNumber,
            existingTenants = uiState.tenants,
            languageCode = lang
        )
    }

    fun buildLeadEntity(status: LeadStatus = LeadStatus.NEW): MarketingLeadEntity {
        val primaryUnitId = selectedUnitIds.firstOrNull()
        val unitObj = propertyUnits.find { it.id == primaryUnitId } ?: uiState.units.find { it.id == primaryUnitId }
        val propObj = selectedProperty ?: unitObj?.let { u -> uiState.properties.find { it.id == u.propertyId } }
        val proposedRent = rentAmountText.toDoubleOrNull() ?: unitObj?.rentAmount ?: 0.0
        val extraList = extraPhones.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        return MarketingLeadEntity(
            fullName = leadName.trim(),
            primaryPhone = primaryPhone.trim(),
            secondaryPhone = LeadAndTenantDedupHelper.encodeExtraPhones(extraList),
            nationalIdNumber = nationalIdNumber.trim(),
            birthDateMillis = birthDateMillis,
            idDocumentPath = idDocPath,
            propertyId = propObj?.id,
            propertyNameSnapshot = propObj?.name ?: "",
            unitId = unitObj?.id,
            unitNumberSnapshot = unitObj?.unitNumber ?: "",
            desiredUnitIdsJoined = MarketingLeadEntity.encodeDesiredUnitsAndType(selectedUnitIds.toList(), tenantType),
            proposedRentAmount = proposedRent,
            paymentCycle = paymentCycle.name,
            customScheduleNote = customScheduleNote.trim(),
            brokerageFee = brokerageFeeText.toDoubleOrNull() ?: 0.0,
            securityDeposit = securityDepositText.toDoubleOrNull() ?: 0.0,
            earlyCancellationFee = earlyCancelFeeText.toDoubleOrNull() ?: 0.0,
            status = status.name,
            notes = notes.trim()
        )
    }

    fun resetForm() {
        tenantType = TenantType.INDIVIDUAL
        leadName = ""
        primaryPhone = ""
        extraPhones.clear()
        extraPhones.add("")
        nationalIdNumber = ""
        idDocPath = ""
        birthDateMillis = null
        rentAmountText = ""
        customScheduleNote = ""
        brokerageFeeText = ""
        securityDepositText = ""
        earlyCancelFeeText = ""
        notes = ""
        selectedUnitIds.clear()
        errorMsg = null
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

    fun buildLeadSummaryMessage(): String {
        val chosenUnits = propertyUnits.filter { it.id in selectedUnitIds }
        val unitsStr = if (chosenUnits.isEmpty()) {
            lLang(lang, "غير محددة", "Not specified")
        } else {
            chosenUnits.joinToString(lLang(lang, "، ", ", ")) { it.unitNumber }
        }
        val extraList = extraPhones.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (lang == "en") {
            return buildString {
                appendLine("*New Prospective Tenant Lead*")
                appendLine("• Type: ${tenantType.localizedLabel(lang)}")
                appendLine("• Name: ${leadName.ifBlank { "-" }}")
                appendLine("• Primary Phone: ${primaryPhone.ifBlank { "-" }}")
                if (extraList.isNotEmpty()) appendLine("• Additional Phone(s): ${extraList.joinToString(" • ")}")
                if (nationalIdNumber.isNotBlank()) {
                    val idLbl = if (tenantType == TenantType.COMPANY) "CR / Unified No." else "National ID"
                    appendLine("• $idLbl: $nationalIdNumber")
                }
                birthDateMillis?.let { appendLine("• Date of Birth: ${Formatters.formatDate(it)}") }
                appendLine("• Property: ${selectedProperty?.name ?: "-"}")
                appendLine("• Unit(s): $unitsStr")
                appendLine("• Rent Amount: ${rentAmountText.ifBlank { "0" }} $currency")
                appendLine("• Payment Cycle: ${paymentCycle.localizedLabel(lang)}${if (paymentCycle == PaymentCycle.CUSTOM && customScheduleNote.isNotBlank()) " ($customScheduleNote)" else ""}")
                appendLine("• Brokerage Fee: ${brokerageFeeText.ifBlank { "0" }} $currency")
                if (securityDepositText.isNotBlank()) appendLine("• Security Deposit: $securityDepositText $currency")
                appendLine("• Early Cancellation Fee: ${earlyCancelFeeText.ifBlank { "0" }} $currency")
                if (notes.isNotBlank()) appendLine("• Notes: $notes")
                if (idDocPath.isNotBlank()) appendLine("(ID photo attached)")
            }
        }
        return buildString {
            appendLine("*بيانات مهتم جديد بالاستئجار*")
            appendLine("• النوع: ${tenantType.localizedLabel(lang)}")
            appendLine("• الاسم: ${leadName.ifBlank { "-" }}")
            appendLine("• الجوال الأساسي: ${primaryPhone.ifBlank { "-" }}")
            if (extraList.isNotEmpty()) appendLine("• أرقام إضافية: ${extraList.joinToString(" • ")}")
            if (nationalIdNumber.isNotBlank()) {
                val idLbl = if (tenantType == TenantType.COMPANY) "السجل التجاري / الموحد" else "رقم الهوية"
                appendLine("• $idLbl: $nationalIdNumber")
            }
            birthDateMillis?.let { appendLine("• تاريخ الميلاد: ${Formatters.formatDate(it)}") }
            appendLine("• العمارة / العقار: ${selectedProperty?.name ?: "-"}")
            appendLine("• الوحدة / الوحدات: $unitsStr")
            appendLine("• قيمة الإيجار: ${rentAmountText.ifBlank { "0" }} $currency")
            appendLine("• نوع الدفعة: ${paymentCycle.arabicLabel}${if (paymentCycle == PaymentCycle.CUSTOM && customScheduleNote.isNotBlank()) " ($customScheduleNote)" else ""}")
            appendLine("• قيمة السعي: ${brokerageFeeText.ifBlank { "0" }} $currency")
            if (securityDepositText.isNotBlank()) appendLine("• قيمة التأمين: $securityDepositText $currency")
            appendLine("• رسوم فسخ العقد قبل انتهاء المدة: ${earlyCancelFeeText.ifBlank { "0" }} $currency")
            if (notes.isNotBlank()) appendLine("• الملاحظات: $notes")
            if (idDocPath.isNotBlank()) appendLine("(مرفق صورة الهوية)")
        }
    }

    val leadListState = rememberLazyListState()

    val leadNameFocus = remember { FocusRequester() }
    val primaryPhoneFocus = remember { FocusRequester() }
    val secondaryPhoneFocus = remember { FocusRequester() }
    val nationalIdFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }
    val brokerageFocus = remember { FocusRequester() }
    val customNoteFocus = remember { FocusRequester() }
    val securityFocus = remember { FocusRequester() }
    val earlyCancelFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    LazyColumn(
        state = leadListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Recipient configuration banner
        item {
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
                        Text(
                            text = if (settings.leadRecipientPhone.isNotBlank()) {
                                tr("المالك المستلم: ${settings.leadRecipientPhone}", "Recipient Owner: ${settings.leadRecipientPhone}")
                            } else {
                                tr("لم يُحدد رقم المالك المستلم بعد", "Recipient owner phone not set yet")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (settings.leadGroupLink.isNotBlank()) {
                                tr("رابط الجروب مهيأ للإرسال المباشر", "Group link configured for direct sharing")
                            } else {
                                tr("يمكنك ضبط رقم المالك ورابط الجروب من معلومات الشركة", "Configure owner phone & group link in Company Profile")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                    TextButton(onClick = onOpenCompanyInfo) {
                        Text(tr("تخصيص", "Configure"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("استمارة بيانات المهتم الجديد", "New Lead Registration Form"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

                    if (uiState.properties.isNotEmpty()) {
                        PropertySmartSelectionField(
                            label = tr("العمارة / العقار", "Property / Building"),
                            properties = uiState.properties,
                            selectedPropertyId = selectedProperty?.id,
                            onSelectProperty = { chosen ->
                                selectedProperty = chosen
                                selectedUnitIds.clear()
                            },
                            placeholder = tr("اختر العقار", "Select Property"),
                            leadingIcon = Icons.Rounded.Apartment,
                            testTag = "marketing_new_lead_property_selector"
                        )
                    }

                    if (propertyUnits.isNotEmpty()) {
                        Text(tr("رقم الوحدة (يمكن اختيار وحدة أو أكثر)", "Unit Number (select one or more)"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            propertyUnits.forEach { u ->
                                val picked = u.id in selectedUnitIds
                                FilterChip(
                                    selected = picked,
                                    onClick = {
                                        if (picked) {
                                            selectedUnitIds.remove(u.id)
                                        } else {
                                            selectedUnitIds.add(u.id)
                                            if (rentAmountText.isBlank()) {
                                                rentAmountText = u.rentAmount.toInt().toString()
                                            }
                                        }
                                    },
                                    label = {
                                        Text(
                                            tr(
                                                "وحدة ${u.unitNumber} (${u.statusEnum.arabicLabel})",
                                                "Unit ${u.unitNumber} (${u.statusEnum.localizedLabel(lang)})"
                                            )
                                        )
                                    },
                                    colors = emeraldFilterChipColors(),
                                    border = emeraldFilterChipBorder(picked)
                                )
                            }
                        }
                    }

                    // Tenant type selector (Individual vs Company)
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
                                    .testTag("lead_new_type_${typeOption.name}")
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
                        value = leadName,
                        onValueChange = { leadName = it; errorMsg = null },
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
                        focusRequester = leadNameFocus,
                        nextFocusRequester = primaryPhoneFocus,
                        testTag = "lead_name_input"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EmeraldTextField(
                            value = primaryPhone,
                            onValueChange = { primaryPhone = it; errorMsg = null },
                            label = tr("رقم المهتم الأساسي", "Primary Phone"),
                            placeholder = "05XXXXXXXX",
                            required = true,
                            keyboardType = KeyboardType.Phone,
                            leadingIcon = Icons.Rounded.Phone,
                            imeAction = ImeAction.Next,
                            focusRequester = primaryPhoneFocus,
                            nextFocusRequester = secondaryPhoneFocus,
                            modifier = Modifier.weight(1f),
                            testTag = "lead_primary_phone_input"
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
                                    .testTag("lead_new_add_phone_button")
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
                                testTag = "lead_new_extra_phone_input_$idx"
                            )
                            if (extraPhones.size > 1 || extraPhoneVal.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        if (extraPhones.size > 1) extraPhones.removeAt(idx)
                                        else extraPhones[0] = ""
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("lead_new_remove_phone_$idx")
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
                                tr("رقم الهوية", "National ID Number")
                            },
                            placeholder = if (tenantType == TenantType.COMPANY) "70XXXXXXXX" else "10XXXXXXXX",
                            keyboardType = KeyboardType.Number,
                            leadingIcon = Icons.Rounded.Badge,
                            imeAction = ImeAction.Next,
                            focusRequester = nationalIdFocus,
                            nextFocusRequester = rentFocus,
                            modifier = Modifier.weight(1f)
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

                    OptionalDatePickerField(
                        label = tr("تاريخ الميلاد", "Date of Birth"),
                        dateMillis = birthDateMillis,
                        onClick = { showBirthDatePicker = true },
                        onClear = { birthDateMillis = null }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldTextField(
                            value = rentAmountText,
                            onValueChange = { rentAmountText = it },
                            label = tr("قيمة الإيجار", "Rent Amount"),
                            placeholder = "3500",
                            keyboardType = KeyboardType.Decimal,
                            leadingIcon = Icons.Rounded.Handshake,
                            imeAction = ImeAction.Next,
                            focusRequester = rentFocus,
                            nextFocusRequester = brokerageFocus,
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
                            focusRequester = brokerageFocus,
                            onImeAction = {
                                safeRequestFocus(
                                    (paymentCycle == PaymentCycle.CUSTOM) to customNoteFocus,
                                    true to securityFocus
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    EmeraldDropdownSelector(
                        label = tr("نوع الدفعة", "Payment Cycle"),
                        selectedText = paymentCycle.localizedLabel(lang),
                        options = PaymentCycle.entries,
                        optionLabel = { it.localizedLabel(lang) },
                        onSelect = { paymentCycle = it },
                        leadingIcon = Icons.Rounded.EventRepeat
                    )

                    AnimatedVisibility(visible = paymentCycle == PaymentCycle.CUSTOM) {
                        EmeraldTextField(
                            value = customScheduleNote,
                            onValueChange = { customScheduleNote = it },
                            label = tr("تفاصيل الدفعة المخصصة", "Custom Schedule Details"),
                            placeholder = tr("مثال: 3 دفعات كل 4 أشهر", "e.g., 3 installments every 4 months"),
                            imeAction = ImeAction.Next,
                            focusRequester = customNoteFocus,
                            nextFocusRequester = securityFocus
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldTextField(
                            value = securityDepositText,
                            onValueChange = { securityDepositText = it },
                            label = tr("قيمة التأمين (اختياري)", "Security Deposit (Optional)"),
                            placeholder = "0",
                            keyboardType = KeyboardType.Decimal,
                            leadingIcon = Icons.Rounded.Security,
                            imeAction = ImeAction.Next,
                            focusRequester = securityFocus,
                            nextFocusRequester = earlyCancelFocus,
                            modifier = Modifier.weight(1f)
                        )
                        EmeraldTextField(
                            value = earlyCancelFeeText,
                            onValueChange = { earlyCancelFeeText = it },
                            label = tr("رسوم فسخ العقد المبكر", "Early Cancellation Fee"),
                            placeholder = "0",
                            keyboardType = KeyboardType.Decimal,
                            leadingIcon = Icons.Rounded.Gavel,
                            imeAction = ImeAction.Next,
                            focusRequester = earlyCancelFocus,
                            nextFocusRequester = notesFocus,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    EmeraldTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = tr("الملاحظات", "Notes"),
                        placeholder = tr("أي شروط إضافية أو ملاحظات حول المهتم...", "Any extra terms or notes about the lead..."),
                        leadingIcon = Icons.Rounded.Notes,
                        imeAction = ImeAction.Done,
                        focusRequester = notesFocus,
                        singleLine = false,
                        testTag = "lead_notes_input"
                    )

                    if (liveDupLead != null) {
                        Text(
                            text = liveDupLead.second,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.error
                        )
                    } else if (liveDupTenant != null) {
                        Text(
                            text = tr("تنبيه: ${liveDupTenant.second}", "Notice: ${liveDupTenant.second}"),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.amberText
                        )
                    }

                    if (errorMsg != null) {
                        Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = colors.error)
                    }

                    HorizontalDivider(color = colors.border)

                    Button(
                        onClick = {
                            if (leadName.isBlank() || primaryPhone.isBlank()) {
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
                            if (liveDupLead != null) {
                                errorMsg = liveDupLead.second
                                return@Button
                            }
                            onSaveLead(buildLeadEntity(LeadStatus.NEW)) { res ->
                                when (res) {
                                    is LeadSaveResult.Success -> {
                                        resetForm()
                                        onLeadSavedOrApproved()
                                    }
                                    is LeadSaveResult.ValidationError -> errorMsg = res.message
                                    is LeadSaveResult.DuplicateLead -> errorMsg = res.reason
                                    is LeadSaveResult.AlreadyApprovedLocked -> errorMsg = lLang(lang, "هذا المهتم معتمد مسبقاً", "This lead is already approved")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_lead_to_list_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.onSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("حفظ في قائمة المهتمين", "Save to Leads List"), color = colors.onSecondary, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            if (leadName.isBlank() || primaryPhone.isBlank()) {
                                errorMsg = lLang(lang, "يرجى إدخال اسم المهتم ورقم الجوال الأساسي", "Please enter the lead's name and primary phone")
                                return@Button
                            }
                            val msg = buildLeadSummaryMessage()
                            if (idDocPath.isNotBlank()) {
                                val res = ReportExporter.shareOfferToWhatsApp(
                                    context = context,
                                    message = msg,
                                    mediaPaths = listOf(idDocPath),
                                    targetPhone = settings.leadRecipientPhone
                                )
                                when (res) {
                                    is ReportExporter.OfferShareResult.AttachmentFailure -> errorMsg = res.message
                                    is ReportExporter.OfferShareResult.NoTargetApp -> errorMsg = res.message
                                    is ReportExporter.OfferShareResult.Success -> Unit
                                }
                            } else {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = msg,
                                    targetPhone = settings.leadRecipientPhone
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("send_lead_whatsapp_button")
                    ) {
                        WhatsAppIcon(contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("إرسال بيانات المهتم لواتساب المالك", "Send Lead Details to Owner WhatsApp"), color = colors.onPrimary)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (settings.leadGroupLink.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    ReportExporter.openExternalUrl(context, settings.leadGroupLink)
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.primaryAccent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("فتح الجروب", "Open Group"), color = colors.primaryAccent)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                if (leadName.isBlank() || primaryPhone.isBlank()) {
                                    errorMsg = lLang(lang, "يرجى إدخال اسم المهتم ورقم الجوال لتحويله لمستأجر", "Please enter the lead's name and phone to convert")
                                    return@OutlinedButton
                                }
                                if (tenantType == TenantType.COMPANY &&
                                    nationalIdNumber.isNotBlank() &&
                                    !LeadAndTenantDedupHelper.isValidCommercialRegNumber(nationalIdNumber)
                                ) {
                                    errorMsg = lLang(lang, "رقم السجل التجاري / الرقم الموحد يجب أن يكون 10 أرقام", "Commercial registration / unified number must be 10 digits")
                                    return@OutlinedButton
                                }
                                if (liveDupLead != null) {
                                    errorMsg = liveDupLead.second
                                    return@OutlinedButton
                                }
                                if (liveDupTenant != null) {
                                    errorMsg = liveDupTenant.second
                                    return@OutlinedButton
                                }
                                val primaryUnitId = selectedUnitIds.firstOrNull()
                                val unitObj = propertyUnits.find { it.id == primaryUnitId }
                                    ?: uiState.units.find { it.id == primaryUnitId }
                                if (unitObj == null || unitObj.statusEnum != UnitStatus.VACANT) {
                                    errorMsg = lLang(lang, "يرجى اختيار وحدة شاغرة لاعتماد المهتم وتحويله لمستأجر", "Please choose a vacant unit to approve and convert this lead")
                                    return@OutlinedButton
                                }
                                val now = System.currentTimeMillis()
                                val yearLater = Calendar.getInstance().apply { add(Calendar.YEAR, 1) }.timeInMillis
                                val rent = rentAmountText.toDoubleOrNull() ?: unitObj.rentAmount
                                val leadCandidate = buildLeadEntity(LeadStatus.NEW)
                                onApproveLead(
                                    leadCandidate,
                                    unitObj.id,
                                    now,
                                    yearLater,
                                    rent,
                                    paymentCycle,
                                    brokerageFeeText.toDoubleOrNull() ?: 0.0,
                                    securityDepositText.toDoubleOrNull() ?: 0.0,
                                    earlyCancelFeeText.toDoubleOrNull() ?: 0.0,
                                    lLang(lang, "اعتماد مباشر من نموذج تسجيل المهتم", "Approved directly from lead registration form")
                                ) { res ->
                                    when (res) {
                                        is LeadApprovalResult.Success -> {
                                            resetForm()
                                            onLeadSavedOrApproved()
                                        }
                                        is LeadApprovalResult.ValidationError -> errorMsg = res.message
                                        is LeadApprovalResult.DuplicateLead -> errorMsg = res.reason
                                        is LeadApprovalResult.DuplicateTenant -> errorMsg = res.reason
                                        is LeadApprovalResult.AlreadyApproved -> errorMsg = lLang(lang, "تم اعتماد هذا المهتم مسبقاً", "This lead is already approved")
                                        is LeadApprovalResult.UnitNotAvailable -> errorMsg = res.reason
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.inputBorder),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("approve_lead_from_form_button")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("اعتماد كمستأجر", "Approve as Tenant"), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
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
