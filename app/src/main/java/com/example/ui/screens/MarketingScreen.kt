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
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VideoLibrary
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.safeRequestFocus
import com.example.ui.theme.AppColors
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
    onOpenCompanyInfo: () -> Unit
) {
    val colors = AppColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingOffer by remember { mutableStateOf<MarketingOfferEntity?>(null) }
    var showOfferSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = colors.surface,
            contentColor = colors.primary
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("عروض الوحدات المتاحة", maxLines = 1) },
                modifier = Modifier.testTag("marketing_tab_offers")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("إرسال بيانات مهتم", maxLines = 1) },
                modifier = Modifier.testTag("marketing_tab_lead")
            )
        }

        if (selectedTab == 0) {
            MarketingOffersTab(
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
        } else {
            NewLeadSubmissionTab(
                uiState = uiState,
                onCopyDocumentUri = onCopyDocumentUri,
                onConvertLeadToTenant = onConvertLeadToTenant,
                onOpenCompanyInfo = onOpenCompanyInfo
            )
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
            onDismiss = { showOfferSheet = false },
            onSave = { offer ->
                onSaveOffer(offer)
                showOfferSheet = false
            }
        )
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
    val context = LocalContext.current
    val currency = uiState.settings.currencySymbol
    val vacantUnits = uiState.units.filter { it.statusEnum == UnitStatus.VACANT }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("قوالب تسويق الوحدات المتاحة", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            "جهز العرض بالصور والفيديو والرسالة التسويقية لإرساله بنقرة عبر واتساب (${vacantUnits.size} وحدة شاغرة)",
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
                        Text("عرض جديد", color = colors.onPrimary)
                    }
                }
            }
        }

        if (uiState.marketingOffers.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Campaign,
                    title = "لا توجد قوالب عروض محفوظة بعد",
                    subtitle = "أضف قالب عرض لوحدة شاغرة يتضمن صوراً وفيديو ورسالة جاهزة لإرسالها للعملاء المهتمين على واتساب.",
                    actionLabel = "إنشاء قالب عرض الآن",
                    onActionClick = onCreateOffer
                )
            }
        } else {
            items(uiState.marketingOffers, key = { it.id }) { offer ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(offer.title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                val loc = listOf(offer.propertyNameSnapshot, offer.unitNumberSnapshot).filter { it.isNotBlank() }.joinToString(" - وحدة ")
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

                        if (offer.photoPaths.isNotEmpty() || offer.videoPath.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                offer.photoPaths.forEach { path ->
                                    AsyncImage(
                                        model = File(path),
                                        contentDescription = "صورة وحدة",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                if (offer.videoPath.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.primary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Rounded.VideoLibrary, contentDescription = "فيديو", tint = colors.primary)
                                            Text("فيديو", style = MaterialTheme.typography.labelSmall, color = colors.primary)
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    val media = buildList {
                                        addAll(offer.photoPaths)
                                        if (offer.videoPath.isNotBlank()) add(offer.videoPath)
                                    }
                                    ReportExporter.shareOfferToWhatsApp(
                                        context = context,
                                        message = offer.offerMessage,
                                        mediaPaths = media
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                WhatsAppIcon(contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إرسال عبر واتساب", color = colors.onPrimary)
                            }
                            IconButton(onClick = { onEditOffer(offer) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = colors.primary)
                            }
                            IconButton(onClick = { onDeleteOffer(offer) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = colors.error)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarketingOfferFormSheet(
    existing: MarketingOfferEntity?,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    currency: String,
    officeName: String,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (MarketingOfferEntity) -> Unit
) {
    val colors = AppColors.current
    val vacantFirst = remember(units) {
        units.sortedBy { if (it.statusEnum == UnitStatus.VACANT) 0 else 1 }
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
                officeName = officeName
            )
        )
    }
    val photoPaths = remember {
        mutableStateListOf<String>().apply {
            existing?.photoPaths?.let { addAll(it) }
        }
    }
    var videoPath by remember { mutableStateOf(existing?.videoPath ?: "") }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        uris.forEach { uri ->
            onCopyDocumentUri(uri, "offer_img") { path, _ ->
                if (!photoPaths.contains(path)) photoPaths.add(path)
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onCopyDocumentUri(uri, "offer_vid") { path, _ ->
                videoPath = path
            }
        }
    }

    val titleFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }
    val messageFocus = remember { FocusRequester() }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(
                text = if (existing == null) "إنشاء قالب عرض وحدة للإيجار" else "تعديل قالب العرض",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            val unitLabel: (UnitEntity?) -> String = { u ->
                if (u == null) "عرض عام غير مرتبط بوحدة"
                else {
                    val p = properties.find { it.id == u.propertyId }
                    "${p?.name ?: "عقار"} - وحدة ${u.unitNumber} (${u.statusEnum.arabicLabel})"
                }
            }

            EmeraldDropdownSelector(
                label = "الوحدة المتاحة للتأجير",
                selectedText = unitLabel(selectedUnit),
                options = listOf<UnitEntity?>(null) + vacantFirst,
                optionLabel = unitLabel,
                onSelect = { chosen ->
                    selectedUnit = chosen
                    if (chosen != null) {
                        val prop = properties.find { it.id == chosen.propertyId }
                        if (title.isBlank()) title = "عرض ${prop?.name ?: ""} - وحدة ${chosen.unitNumber}"
                        rentText = chosen.rentAmount.toInt().toString()
                        message = buildDefaultOfferMessage(chosen, prop, currency, officeName)
                    }
                },
                leadingIcon = Icons.Rounded.Apartment
            )

            EmeraldTextField(
                value = title,
                onValueChange = { title = it },
                label = "عنوان العرض",
                placeholder = "مثال: شقة فاخرة للإيجار - برج النخيل",
                required = true,
                imeAction = ImeAction.Next,
                focusRequester = titleFocus,
                nextFocusRequester = rentFocus
            )

            EmeraldTextField(
                value = rentText,
                onValueChange = { rentText = it },
                label = "السعر المطلوب للإيجار ($currency)",
                placeholder = "3500",
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next,
                focusRequester = rentFocus,
                nextFocusRequester = messageFocus
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        multiPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.primary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إضافة صور (${photoPaths.size})", color = colors.primary)
                }
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (videoPath.isNotBlank()) colors.successBorder else colors.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (videoPath.isNotBlank()) "تم إرفاق فيديو ✓" else "إرفاق فيديو", color = colors.textPrimary)
                }
            }

            EmeraldTextField(
                value = message,
                onValueChange = { message = it },
                label = "رسالة العرض الجاهزة للواتساب",
                placeholder = "اكتب تفاصيل الوحدة والمميزات والسعر...",
                imeAction = ImeAction.Done,
                focusRequester = messageFocus,
                singleLine = false
            )

            Button(
                onClick = {
                    val prop = properties.find { it.id == selectedUnit?.propertyId }
                    onSave(
                        MarketingOfferEntity(
                            id = existing?.id ?: 0L,
                            title = title.ifBlank { "عرض تأجير وحدة" }.trim(),
                            propertyId = prop?.id,
                            propertyNameSnapshot = prop?.name ?: "",
                            unitId = selectedUnit?.id,
                            unitNumberSnapshot = selectedUnit?.unitNumber ?: "",
                            rentAmount = rentText.toDoubleOrNull() ?: 0.0,
                            offerMessage = message.trim(),
                            photoPathsJoined = photoPaths.joinToString("|"),
                            videoPath = videoPath
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("حفظ قالب العرض", color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
            }
    }
}

private fun buildDefaultOfferMessage(
    unit: UnitEntity?,
    property: PropertyEntity?,
    currency: String,
    officeName: String
): String {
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
    onConvertLeadToTenant: (TenantEntity, List<CustomScheduleDraft>) -> Unit,
    onOpenCompanyInfo: () -> Unit
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val settings = uiState.settings
    val currency = settings.currencySymbol

    var selectedProperty by remember { mutableStateOf(uiState.properties.firstOrNull()) }
    val selectedUnitIds = remember { mutableStateListOf<Long>() }
    val propertyUnits = remember(selectedProperty, uiState.units) {
        val pid = selectedProperty?.id
        if (pid == null) uiState.units else uiState.units.filter { it.propertyId == pid }
    }

    var leadName by remember { mutableStateOf("") }
    var primaryPhone by remember { mutableStateOf("") }
    var secondaryPhone by remember { mutableStateOf("") }
    var nationalIdNumber by remember { mutableStateOf("") }
    var idDocPath by remember { mutableStateOf("") }
    var birthDateMillis by remember { mutableStateOf<Long?>(null) }
    var showBirthDatePicker by remember { mutableStateOf(false) }

    var rentAmountText by remember { mutableStateOf("") }
    var paymentCycle by remember { mutableStateOf(PaymentCycle.MONTHLY) }
    var customScheduleNote by remember { mutableStateOf("") }
    var brokerageFeeText by remember { mutableStateOf("") }
    var securityDepositText by remember { mutableStateOf("") }
    var earlyCancelFeeText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
        val unitsStr = if (chosenUnits.isEmpty()) "غير محددة" else chosenUnits.joinToString("، ") { it.unitNumber }
        return buildString {
            appendLine("*بيانات مهتم جديد بالاستئجار*")
            appendLine("• الاسم: ${leadName.ifBlank { "-" }}")
            appendLine("• الجوال الأساسي: ${primaryPhone.ifBlank { "-" }}")
            if (secondaryPhone.isNotBlank()) appendLine("• جوال إضافي: $secondaryPhone")
            if (nationalIdNumber.isNotBlank()) appendLine("• رقم الهوية: $nationalIdNumber")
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
                            text = if (settings.leadRecipientPhone.isNotBlank()) "المالك المستلم: ${settings.leadRecipientPhone}" else "لم يُحدد رقم المالك المستلم بعد",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (settings.leadGroupLink.isNotBlank()) "رابط الجروب مهيأ للإرسال المباشر" else "يمكنك ضبط رقم المالك ورابط الجروب من معلومات الشركة",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                    TextButton(onClick = onOpenCompanyInfo) {
                        Text("تخصيص", color = colors.primary, fontWeight = FontWeight.Bold)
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
                    Text("استمارة بيانات المهتم الجديد", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

                    if (uiState.properties.isNotEmpty()) {
                        EmeraldDropdownSelector(
                            label = "العمارة / العقار",
                            selectedText = selectedProperty?.name ?: "اختر العقار",
                            options = uiState.properties,
                            optionLabel = { "${it.name} (${it.location})" },
                            onSelect = {
                                selectedProperty = it
                                selectedUnitIds.clear()
                            },
                            leadingIcon = Icons.Rounded.Apartment
                        )
                    }

                    if (propertyUnits.isNotEmpty()) {
                        Text("رقم الوحدة (يمكن اختيار وحدة أو أكثر)", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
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
                                    label = { Text("وحدة ${u.unitNumber} (${u.statusEnum.arabicLabel})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.primary,
                                        selectedLabelColor = colors.onPrimary,
                                        labelColor = colors.textPrimary
                                    )
                                )
                            }
                        }
                    }

                    EmeraldTextField(
                        value = leadName,
                        onValueChange = { leadName = it; errorMsg = null },
                        label = "اسم المهتم الكامل",
                        placeholder = "الاسم الثلاثي أو الرباعي",
                        required = true,
                        leadingIcon = Icons.Rounded.Person,
                        imeAction = ImeAction.Next,
                        focusRequester = leadNameFocus,
                        nextFocusRequester = primaryPhoneFocus,
                        testTag = "lead_name_input"
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldTextField(
                            value = primaryPhone,
                            onValueChange = { primaryPhone = it; errorMsg = null },
                            label = "رقم المهتم الأساسي",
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
                        EmeraldTextField(
                            value = secondaryPhone,
                            onValueChange = { secondaryPhone = it },
                            label = "الرقم الثانوي (اختياري)",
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
                            onValueChange = { nationalIdNumber = it },
                            label = "رقم الهوية",
                            placeholder = "10XXXXXXXX",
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

                    OptionalDatePickerField(
                        label = "تاريخ الميلاد",
                        dateMillis = birthDateMillis,
                        onClick = { showBirthDatePicker = true },
                        onClear = { birthDateMillis = null }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldTextField(
                            value = rentAmountText,
                            onValueChange = { rentAmountText = it },
                            label = "قيمة الإيجار",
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
                            label = "قيمة السعي",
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
                        label = "نوع الدفعة",
                        selectedText = paymentCycle.arabicLabel,
                        options = PaymentCycle.entries,
                        optionLabel = { it.arabicLabel },
                        onSelect = { paymentCycle = it },
                        leadingIcon = Icons.Rounded.EventRepeat
                    )

                    AnimatedVisibility(visible = paymentCycle == PaymentCycle.CUSTOM) {
                        EmeraldTextField(
                            value = customScheduleNote,
                            onValueChange = { customScheduleNote = it },
                            label = "تفاصيل الدفعة المخصصة",
                            placeholder = "مثال: 3 دفعات كل 4 أشهر",
                            imeAction = ImeAction.Next,
                            focusRequester = customNoteFocus,
                            nextFocusRequester = securityFocus
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldTextField(
                            value = securityDepositText,
                            onValueChange = { securityDepositText = it },
                            label = "قيمة التأمين (اختياري)",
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
                            label = "رسوم فسخ العقد المبكر",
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
                        label = "الملاحظات",
                        placeholder = "أي شروط إضافية أو ملاحظات حول المهتم...",
                        leadingIcon = Icons.Rounded.Notes,
                        imeAction = ImeAction.Done,
                        focusRequester = notesFocus,
                        singleLine = false,
                        testTag = "lead_notes_input"
                    )

                    if (errorMsg != null) {
                        Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = colors.error)
                    }

                    HorizontalDivider(color = colors.border)

                    Button(
                        onClick = {
                            if (leadName.isBlank() || primaryPhone.isBlank()) {
                                errorMsg = "يرجى إدخال اسم المهتم ورقم الجوال الأساسي"
                                return@Button
                            }
                            val msg = buildLeadSummaryMessage()
                            if (idDocPath.isNotBlank()) {
                                ReportExporter.shareOfferToWhatsApp(
                                    context = context,
                                    message = msg,
                                    mediaPaths = listOf(idDocPath),
                                    targetPhone = settings.leadRecipientPhone
                                )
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
                        Text("إرسال بيانات المهتم لواتساب المالك", color = colors.onPrimary)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (settings.leadGroupLink.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    ReportExporter.openExternalUrl(context, settings.leadGroupLink)
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("فتح الجروب", color = colors.primary)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                if (leadName.isBlank() || primaryPhone.isBlank()) {
                                    errorMsg = "يرجى إدخال اسم المهتم ورقم الجوال لتحويله لمستأجر"
                                    return@OutlinedButton
                                }
                                val now = System.currentTimeMillis()
                                val yearLater = Calendar.getInstance().apply { add(Calendar.YEAR, 1) }.timeInMillis
                                val primaryUnitId = selectedUnitIds.firstOrNull()
                                val unitObj = propertyUnits.find { it.id == primaryUnitId }
                                val rent = rentAmountText.toDoubleOrNull() ?: unitObj?.rentAmount ?: 0.0
                                onConvertLeadToTenant(
                                    TenantEntity(
                                        fullName = leadName.trim(),
                                        primaryPhone = primaryPhone.trim(),
                                        secondaryPhone = secondaryPhone.trim(),
                                        nationalIdNumber = nationalIdNumber.trim(),
                                        unitId = primaryUnitId,
                                        propertyId = selectedProperty?.id ?: unitObj?.propertyId,
                                        leaseStartMillis = now,
                                        leaseEndMillis = yearLater,
                                        rentAmount = rent,
                                        paymentCycle = paymentCycle.name,
                                        brokerageFee = brokerageFeeText.toDoubleOrNull() ?: 0.0,
                                        earlyCancellationFee = earlyCancelFeeText.toDoubleOrNull() ?: 0.0,
                                        securityDeposit = securityDepositText.toDoubleOrNull() ?: 0.0,
                                        birthDateMillis = birthDateMillis,
                                        idDocumentPath = idDocPath,
                                        notes = notes.trim()
                                    ),
                                    emptyList()
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("اعتماد كمستأجر", color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
