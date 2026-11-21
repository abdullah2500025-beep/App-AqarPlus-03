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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WaterDrop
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomScheduleDraft
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.emeraldSwitchColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.resolvePropertyCardColors
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.safeRequestFocus
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import java.util.Calendar
import kotlin.math.abs

private enum class ContractDurationPreset(val arabicLabel: String, val englishLabel: String, val months: Int) {
    THREE_MONTHS("3 أشهر", "3 Months", 3),
    SIX_MONTHS("6 أشهر", "6 Months", 6),
    ONE_YEAR("سنة", "1 Year", 12),
    TWO_YEARS("سنتان", "2 Years", 24),
    CUSTOM("مخصص", "Custom", 0);

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

private fun addMonthsToLocalMillis(startMillis: Long, months: Int): Long {
    return Calendar.getInstance().apply {
        timeInMillis = startMillis
        add(Calendar.MONTH, months)
    }.timeInMillis
}

private fun detectDurationPreset(startMillis: Long, endMillis: Long): ContractDurationPreset {
    val toleranceMillis = 3L * 86_400_000L
    return ContractDurationPreset.entries
        .filter { it != ContractDurationPreset.CUSTOM }
        .firstOrNull { preset ->
            val expectedEnd = addMonthsToLocalMillis(startMillis, preset.months)
            abs(expectedEnd - endMillis) <= toleranceMillis
        } ?: ContractDurationPreset.CUSTOM
}

@Composable
fun TenantsScreen(
    uiState: MainUiState,
    onAddTenantClick: () -> Unit,
    onOpenTenantDetail: (TenantEntity) -> Unit,
    isRouteActive: Boolean = true
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") }
    val listState = rememberLazyListState()

    ResetOnRouteLeaveEffect(
        isRouteActive = LocalRouteActive.current && isRouteActive,
        listState = listState
    ) {
        searchQuery = ""
        filterMode = "ALL"
    }

    val filteredTenants = remember(uiState.tenants, searchQuery, filterMode) {
        uiState.tenants.filter { tenant ->
            val matchesSearch = searchQuery.isBlank() ||
                tenant.fullName.contains(searchQuery, ignoreCase = true) ||
                tenant.primaryPhone.contains(searchQuery) ||
                tenant.secondaryPhone.contains(searchQuery)
            val matchesFilter = when (filterMode) {
                "ACTIVE" -> tenant.isActive
                "ENDED" -> !tenant.isActive
                else -> true
            }
            matchesSearch && matchesFilter
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.fieldContainer,
                border = BorderStroke(1.dp, colors.inputBorder),
                modifier = Modifier.weight(1f)
            ) {
                val searchFocusManager = LocalFocusManager.current
                val searchKeyboard = LocalSoftwareKeyboardController.current
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(tr("بحث بالاسم أو رقم الجوال...", "Search by name or phone..."), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            searchKeyboard?.hide()
                            searchFocusManager.clearFocus()
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = colors.fieldContainer,
                        unfocusedContainerColor = colors.fieldContainer,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.primaryAccent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = onAddTenantClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .height(54.dp)
                    .testTag("add_tenant_button")
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.onPrimary)
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("مستأجر", "Tenant"), color = colors.onPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "ALL" to tr("الكل", "All"),
                "ACTIVE" to tr("عقود نشطة", "Active Leases"),
                "ENDED" to tr("عقود منتهية", "Ended Leases")
            ).forEach { (key, label) ->
                FilterChip(
                    selected = filterMode == key,
                    onClick = { filterMode = key },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    colors = emeraldFilterChipColors(),
                    border = emeraldFilterChipBorder(filterMode == key)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredTenants.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.People,
                    title = tr("لا يوجد مستأجرون", "No Tenants Found"),
                    subtitle = tr(
                        "أضف مستأجراً واربطه بوحدة عقارية مع جدولة الدفعات والرسوم والمستندات.",
                        "Add a tenant and link them to a unit with payment schedules, fees, and documents."
                    ),
                    actionLabel = tr("إضافة مستأجر جديد", "Add New Tenant"),
                    onActionClick = onAddTenantClick
                )
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredTenants, key = { it.id }) { tenant ->
                    val unit = uiState.units.find { it.id == tenant.unitId }
                    val resolvedPropId = tenant.propertyId ?: unit?.propertyId
                    val property = resolvedPropId?.let { id -> uiState.properties.find { it.id == id } }
                    TenantCard(
                        tenant = tenant,
                        unit = unit,
                        property = property,
                        currency = uiState.settings.currencySymbol,
                        onClick = { onOpenTenantDetail(tenant) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TenantCard(
    tenant: TenantEntity,
    unit: UnitEntity?,
    property: PropertyEntity?,
    currency: String,
    onClick: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val cardColors = resolvePropertyCardColors(
        colorEnum = property?.cardColorEnum ?: PropertyCardColor.DEFAULT,
        palette = colors
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardColors.container,
        border = BorderStroke(1.dp, cardColors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("tenant_card_${tenant.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                            .background(cardColors.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tenant.fullName.take(1),
                            style = MaterialTheme.typography.titleLarge,
                            color = cardColors.accent
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tenant.fullName,
                            style = MaterialTheme.typography.titleMedium,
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
                                    accentColor = cardColors.accent,
                                    contentDescription = property.name,
                                    size = 18.dp,
                                    cornerRadius = 5.dp
                                )
                            }
                            Text(
                                text = buildString {
                                    append(property?.name ?: lLang(lang, "بدون عقار", "No Property"))
                                    if (unit != null) {
                                        val unitNum = formatUnitDisplayNumber(unit.unitNumber, lang)
                                        append(if (lang == "en") " • Unit $unitNum" else " • وحدة $unitNum")
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                StatusPill(
                    text = if (tenant.isActive) tr("عقد نشط", "Active Lease") else tr("منتهي", "Ended"),
                    containerColor = if (tenant.isActive) colors.successBg else colors.amberBackground,
                    contentColor = if (tenant.isActive) colors.successText else colors.amberText,
                    borderColor = if (tenant.isActive) colors.successBorder else colors.amberBorder
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${Formatters.formatAmount(tenant.rentAmount, currency)} / ${tenant.cycleEnum.localizedLabel(lang)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = cardColors.accent
                )
                Text(
                    text = "${Formatters.formatDate(tenant.leaseStartMillis)} - ${Formatters.formatDate(tenant.leaseEndMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = cardColors.border)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    if (tenant.ejarContractNumber.isNotBlank()) {
                        StatusPill(
                            text = if (lang == "en") "Ejar: ${tenant.ejarContractNumber}" else "إيجار: ${tenant.ejarContractNumber}",
                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                            contentColor = colors.primaryAccent
                        )
                    } else if (tenant.idDocumentPath.isNotBlank() || tenant.contractDocumentPath.isNotBlank()) {
                        StatusPill(
                            text = tr("مستندات مرفقة", "Docs Attached"),
                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                            contentColor = colors.primaryAccent
                        )
                    }
                    if (tenant.hasAc) {
                        StatusPill(
                            text = tr("مكيفة", "AC Included"),
                            containerColor = colors.successBg,
                            contentColor = colors.successText
                        )
                    } else if (tenant.brokerageFee > 0 || tenant.earlyCancellationFee > 0) {
                        StatusPill(
                            text = tr("رسوم وشرط جزائي", "Fees & Penalty"),
                            containerColor = colors.amberBackground,
                            contentColor = colors.amberText
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            ReportExporter.shareTextToWhatsApp(
                                context = context,
                                message = if (lang == "en") "Hello ${tenant.fullName}, " else "السلام عليكم ${tenant.fullName}، ",
                                targetPhone = tenant.primaryPhone
                            )
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        WhatsAppIcon(contentDescription = tr("واتساب", "WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = {
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${tenant.primaryPhone}"))
                            context.startActivity(dial)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = tr("اتصال", "Call"), tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun TenantFormSheet(
    existing: TenantEntity?,
    preselectedUnitId: Long?,
    existingCustomItems: List<CustomScheduleItemEntity>,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (TenantEntity, List<CustomScheduleDraft>, Boolean) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val availableUnits = remember(units, existing) {
        units.filter { it.statusEnum == UnitStatus.VACANT || it.id == existing?.unitId }
    }
    val initialUnit = availableUnits.find { it.id == (existing?.unitId ?: preselectedUnitId) }

    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var primaryPhone by remember { mutableStateOf(existing?.primaryPhone ?: "") }
    var secondaryPhone by remember { mutableStateOf(existing?.secondaryPhone ?: "") }
    var nationalIdNumber by remember { mutableStateOf(existing?.nationalIdNumber ?: "") }
    var ejarContractNumber by remember { mutableStateOf(existing?.ejarContractNumber ?: "") }
    var selectedUnit by remember { mutableStateOf(initialUnit) }

    val defaultStart = existing?.leaseStartMillis ?: System.currentTimeMillis()
    val defaultEnd = existing?.leaseEndMillis ?: addMonthsToLocalMillis(defaultStart, 12)

    var leaseStartMillis by remember { mutableStateOf(defaultStart) }
    var leaseEndMillis by remember { mutableStateOf(defaultEnd) }
    var durationPreset by remember {
        mutableStateOf(
            if (existing == null) ContractDurationPreset.ONE_YEAR
            else detectDurationPreset(defaultStart, defaultEnd)
        )
    }

    var hasAc by remember { mutableStateOf(existing?.hasAc ?: false) }
    var includesElectricity by remember { mutableStateOf(existing?.includesElectricity ?: false) }
    var electricityMeterNumber by remember { mutableStateOf(existing?.electricityMeterNumber ?: "") }
    var includesWater by remember { mutableStateOf(existing?.includesWater ?: false) }
    var waterMeterNumber by remember { mutableStateOf(existing?.waterMeterNumber ?: "") }

    var rentAmountText by remember {
        mutableStateOf(
            (existing?.rentAmount ?: initialUnit?.rentAmount)?.takeIf { it > 0 }?.toInt()?.toString() ?: ""
        )
    }
    var paymentCycle by remember { mutableStateOf(existing?.cycleEnum ?: PaymentCycle.MONTHLY) }
    var brokerageFeeText by remember { mutableStateOf(existing?.brokerageFee?.takeIf { it > 0 }?.toInt()?.toString() ?: "") }
    var earlyCancelFeeText by remember { mutableStateOf(existing?.earlyCancellationFee?.takeIf { it > 0 }?.toInt()?.toString() ?: "") }
    var securityDepositText by remember { mutableStateOf(existing?.securityDeposit?.takeIf { it > 0 }?.toInt()?.toString() ?: "") }
    var birthDateMillis by remember { mutableStateOf(existing?.birthDateMillis) }

    var idDocPath by remember { mutableStateOf(existing?.idDocumentPath ?: "") }
    var contractDocPath by remember { mutableStateOf(existing?.contractDocumentPath ?: "") }
    var contractDocMime by remember { mutableStateOf(existing?.contractDocumentMime ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val defaultFirstInstallmentLabel = tr("الدفعة الأولى", "Installment 1")
    val customDrafts = remember {
        mutableStateListOf<CustomScheduleDraft>().apply {
            if (existingCustomItems.isNotEmpty()) {
                addAll(existingCustomItems.map {
                    CustomScheduleDraft(it.id, it.dueDateMillis, it.amount, it.label)
                })
            } else {
                add(CustomScheduleDraft(dueDateMillis = System.currentTimeMillis(), amount = 0.0, label = defaultFirstInstallmentLabel))
            }
        }
    }

    var datePickerTarget by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val idImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onCopyDocumentUri(uri, "tenant_id") { path, _ ->
                idDocPath = path
            }
        }
    }

    val contractDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onCopyDocumentUri(uri, "tenant_contract") { path, mime ->
                contractDocPath = path
                contractDocMime = mime
            }
        }
    }

    val fullNameFocus = remember { FocusRequester() }
    val primaryPhoneFocus = remember { FocusRequester() }
    val secondaryPhoneFocus = remember { FocusRequester() }
    val nationalIdFocus = remember { FocusRequester() }
    val ejarFocus = remember { FocusRequester() }
    val electricityMeterFocus = remember { FocusRequester() }
    val waterMeterFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }
    val brokerageFocus = remember { FocusRequester() }
    val earlyCancelFocus = remember { FocusRequester() }
    val securityDepositFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            Text(
                text = if (existing == null) tr("تسجيل مستأجر وعقد جديد", "Register New Tenant & Lease") else tr("تعديل بيانات المستأجر", "Edit Tenant Details"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = fullName,
                onValueChange = { fullName = it; errorMsg = null },
                label = tr("اسم المستأجر", "Tenant Name"),
                placeholder = tr("الاسم الثلاثي أو الرباعي", "Full Name"),
                required = true,
                leadingIcon = Icons.Rounded.Person,
                imeAction = ImeAction.Next,
                focusRequester = fullNameFocus,
                nextFocusRequester = primaryPhoneFocus,
                testTag = "tenant_name_input"
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmeraldTextField(
                    value = primaryPhone,
                    onValueChange = { primaryPhone = it; errorMsg = null },
                    label = tr("الجوال الأساسي", "Primary Phone"),
                    placeholder = "05XXXXXXXX",
                    required = true,
                    keyboardType = KeyboardType.Phone,
                    leadingIcon = Icons.Rounded.Phone,
                    imeAction = ImeAction.Next,
                    focusRequester = primaryPhoneFocus,
                    nextFocusRequester = secondaryPhoneFocus,
                    modifier = Modifier.weight(1f),
                    testTag = "tenant_primary_phone_input"
                )
                EmeraldTextField(
                    value = secondaryPhone,
                    onValueChange = { secondaryPhone = it },
                    label = tr("هاتف إضافي / طوارئ", "Secondary / Emergency Phone"),
                    placeholder = "05XXXXXXXX",
                    keyboardType = KeyboardType.Phone,
                    leadingIcon = Icons.Rounded.PhoneInTalk,
                    imeAction = ImeAction.Next,
                    focusRequester = secondaryPhoneFocus,
                    nextFocusRequester = nationalIdFocus,
                    modifier = Modifier.weight(1f),
                    testTag = "tenant_secondary_phone_input"
                )
            }

            EmeraldTextField(
                value = nationalIdNumber,
                onValueChange = { nationalIdNumber = it },
                label = tr("رقم الهوية الوطنية / الإقامة", "National ID / Iqama Number"),
                placeholder = "10XXXXXXXX",
                keyboardType = KeyboardType.Number,
                leadingIcon = Icons.Rounded.Badge,
                imeAction = ImeAction.Next,
                focusRequester = nationalIdFocus,
                nextFocusRequester = ejarFocus
            )

            OptionalDatePickerField(
                label = tr("تاريخ الميلاد (اختياري)", "Date of Birth (Optional)"),
                dateMillis = birthDateMillis,
                onClick = { datePickerTarget = "BIRTH" },
                onClear = { birthDateMillis = null }
            )

            val unitLabel: (UnitEntity?) -> String = { unit ->
                if (unit == null) lLang(lang, "بدون وحدة محددة", "No specific unit")
                else {
                    val prop = properties.find { it.id == unit.propertyId }
                    val unitNum = formatUnitDisplayNumber(unit.unitNumber, lang)
                    if (lang == "en") "${prop?.name ?: "Property"} - Unit $unitNum"
                    else "${prop?.name ?: "عقار"} - وحدة $unitNum"
                }
            }
            EmeraldDropdownSelector(
                label = tr("الوحدة العقارية المرتبطة", "Linked Unit"),
                selectedText = unitLabel(selectedUnit),
                options = listOf<UnitEntity?>(null) + availableUnits,
                optionLabel = unitLabel,
                onSelect = { chosen ->
                    selectedUnit = chosen
                    if (chosen != null && rentAmountText.isBlank()) {
                        rentAmountText = chosen.rentAmount.toInt().toString()
                    }
                },
                leadingIcon = Icons.Rounded.Home
            )

            EmeraldTextField(
                value = ejarContractNumber,
                onValueChange = { ejarContractNumber = it },
                label = tr("رقم عقد منصة إيجار (اختياري)", "Ejar Contract Number (Optional)"),
                placeholder = tr("مثال: EJ-102938475", "e.g. EJ-102938475"),
                leadingIcon = Icons.Rounded.VerifiedUser,
                imeAction = ImeAction.Next,
                focusRequester = ejarFocus,
                onImeAction = {
                    safeRequestFocus(
                        !includesElectricity to electricityMeterFocus,
                        !includesWater to waterMeterFocus,
                        true to rentFocus
                    )
                },
                testTag = "tenant_ejar_contract_input"
            )

            // Organized & Easy Contract Period Card
            val durationDays = ((leaseEndMillis - leaseStartMillis) / 86_400_000L).toInt()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.canvasBg,
                border = BorderStroke(1.dp, if (leaseEndMillis <= leaseStartMillis) colors.error else colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("مدة وتواريخ العقد", "Lease Duration & Dates"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        StatusPill(
                            text = if (durationDays > 0) {
                                if (lang == "en") "$durationDays days" else "$durationDays يوم"
                            } else tr("تاريخ غير صالح", "Invalid date"),
                            containerColor = if (durationDays > 0) colors.primaryAccent.copy(alpha = 0.12f) else colors.errorContainer,
                            contentColor = if (durationDays > 0) colors.primaryAccent else colors.error
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ContractDurationPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = durationPreset == preset,
                                onClick = {
                                    durationPreset = preset
                                    if (preset != ContractDurationPreset.CUSTOM) {
                                        leaseEndMillis = addMonthsToLocalMillis(leaseStartMillis, preset.months)
                                    }
                                    errorMsg = null
                                },
                                label = { Text(preset.localizedLabel(lang), style = MaterialTheme.typography.labelMedium) },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(durationPreset == preset),
                                modifier = Modifier.testTag("duration_preset_${preset.name}")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DatePickerField(
                            label = tr("بداية العقد", "Lease Start"),
                            dateMillis = leaseStartMillis,
                            onClick = { datePickerTarget = "START" },
                            modifier = Modifier.weight(1f)
                        )
                        DatePickerField(
                            label = tr("نهاية العقد", "Lease End"),
                            dateMillis = leaseEndMillis,
                            onClick = { datePickerTarget = "END" },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    AnimatedVisibility(visible = durationPreset == ContractDurationPreset.CUSTOM) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = tr("إضافة مدة سريعة أو اختر التواريخ يدوياً:", "Quick extend or pick dates manually:"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    tr("+ شهر", "+1 Mo") to 1,
                                    tr("+ 3 أشهر", "+3 Mos") to 3,
                                    tr("+ 6 أشهر", "+6 Mos") to 6
                                ).forEach { (chipLabel, mCount) ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = colors.primaryAccent.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                leaseEndMillis = addMonthsToLocalMillis(
                                                    maxOf(leaseEndMillis, leaseStartMillis),
                                                    mCount
                                                )
                                                errorMsg = null
                                            }
                                    ) {
                                        Text(
                                            text = chipLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.primaryAccent,
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Unit Amenities & Utility Meters Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.canvasBg,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("مميزات الوحدة والمرافق والعدادات", "Unit Amenities & Utility Meters"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)

                    TenantToggleFeatureRow(
                        icon = Icons.Rounded.AcUnit,
                        title = tr("هل الوحدة مكيفة؟", "Is the unit air-conditioned?"),
                        subtitle = if (hasAc) tr("مجهزة بمكيفات", "Equipped with AC") else tr("بدون تكييف", "No AC"),
                        checked = hasAc,
                        onCheckedChange = { hasAc = it },
                        testTag = "tenant_has_ac_switch"
                    )

                    HorizontalDivider(color = colors.border)

                    TenantToggleFeatureRow(
                        icon = Icons.Rounded.Bolt,
                        title = tr("هل الإيجار شامل الكهرباء؟", "Does rent include electricity?"),
                        subtitle = if (includesElectricity) tr("الكهرباء مشمولة في قيمة الإيجار", "Electricity included in rent") else tr("فاتورة الكهرباء على المستأجر", "Tenant pays electricity"),
                        checked = includesElectricity,
                        onCheckedChange = { includesElectricity = it },
                        testTag = "tenant_includes_electricity_switch"
                    )

                    AnimatedVisibility(visible = !includesElectricity) {
                        EmeraldTextField(
                            value = electricityMeterNumber,
                            onValueChange = { electricityMeterNumber = it },
                            label = tr("رقم عداد الكهرباء", "Electricity Meter Number"),
                            placeholder = tr("مثال: ELEC-40192837", "e.g. ELEC-40192837"),
                            leadingIcon = Icons.Rounded.Speed,
                            imeAction = ImeAction.Next,
                            focusRequester = electricityMeterFocus,
                            onImeAction = {
                                safeRequestFocus(
                                    !includesWater to waterMeterFocus,
                                    true to rentFocus
                                )
                            },
                            testTag = "tenant_electricity_meter_input"
                        )
                    }

                    HorizontalDivider(color = colors.border)

                    TenantToggleFeatureRow(
                        icon = Icons.Rounded.WaterDrop,
                        title = tr("هل الإيجار شامل الماء؟", "Does rent include water?"),
                        subtitle = if (includesWater) tr("المياه مشمولة في قيمة الإيجار", "Water included in rent") else tr("فاتورة المياه على المستأجر", "Tenant pays water"),
                        checked = includesWater,
                        onCheckedChange = { includesWater = it },
                        testTag = "tenant_includes_water_switch"
                    )

                    AnimatedVisibility(visible = !includesWater) {
                        EmeraldTextField(
                            value = waterMeterNumber,
                            onValueChange = { waterMeterNumber = it },
                            label = tr("رقم عداد المياه", "Water Meter Number"),
                            placeholder = tr("مثال: WAT-883201", "e.g. WAT-883201"),
                            leadingIcon = Icons.Rounded.Speed,
                            imeAction = ImeAction.Next,
                            focusRequester = waterMeterFocus,
                            nextFocusRequester = rentFocus,
                            testTag = "tenant_water_meter_input"
                        )
                    }
                }
            }

            EmeraldTextField(
                value = rentAmountText,
                onValueChange = { rentAmountText = it; errorMsg = null },
                label = tr("قيمة الإيجار (للدفعة / العقد)", "Rent Amount (Per Cycle / Lease)"),
                placeholder = "3500",
                required = true,
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Handshake,
                imeAction = ImeAction.Next,
                focusRequester = rentFocus,
                nextFocusRequester = brokerageFocus,
                testTag = "tenant_rent_input"
            )

            EmeraldDropdownSelector(
                label = tr("دورة سداد الإيجار (الجدولة المالية المرنة)", "Payment Cycle (Flexible Schedule)"),
                selectedText = paymentCycle.localizedLabel(lang),
                options = PaymentCycle.entries,
                optionLabel = { it.localizedLabel(lang) },
                onSelect = { paymentCycle = it },
                leadingIcon = Icons.Rounded.EventRepeat,
                testTag = "tenant_payment_cycle_dropdown"
            )

            AnimatedVisibility(visible = paymentCycle == PaymentCycle.CUSTOM) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("جدول الدفعات المخصص", "Custom Payment Schedule"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            TextButton(
                                onClick = {
                                    customDrafts.add(
                                        CustomScheduleDraft(
                                            dueDateMillis = System.currentTimeMillis(),
                                            amount = 0.0,
                                            label = if (lang == "en") "Installment ${customDrafts.size + 1}" else "الدفعة ${customDrafts.size + 1}"
                                        )
                                    )
                                }
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Text(tr("إضافة دفعة", "Add Installment"), color = colors.primaryAccent)
                            }
                        }

                        val customLabelRequesters = remember(customDrafts.size) { List(customDrafts.size) { FocusRequester() } }
                        val customAmountRequesters = remember(customDrafts.size) { List(customDrafts.size) { FocusRequester() } }

                        customDrafts.forEachIndexed { idx, draft ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (lang == "en") "Installment #${idx + 1}" else "دفعة #${idx + 1}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.primaryAccent
                                        )
                                        if (customDrafts.size > 1) {
                                            IconButton(onClick = { customDrafts.removeAt(idx) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        EmeraldTextField(
                                            value = draft.label,
                                            onValueChange = { customDrafts[idx] = draft.copy(label = it) },
                                            label = tr("البيان", "Description"),
                                            imeAction = ImeAction.Next,
                                            focusRequester = customLabelRequesters[idx],
                                            nextFocusRequester = customAmountRequesters[idx],
                                            modifier = Modifier.weight(1f),
                                            testTag = "tenant_custom_label_$idx"
                                        )
                                        EmeraldTextField(
                                            value = if (draft.amount > 0) draft.amount.toInt().toString() else "",
                                            onValueChange = { txt ->
                                                customDrafts[idx] = draft.copy(amount = txt.toDoubleOrNull() ?: 0.0)
                                            },
                                            label = tr("المبلغ", "Amount"),
                                            keyboardType = KeyboardType.Decimal,
                                            imeAction = ImeAction.Next,
                                            focusRequester = customAmountRequesters[idx],
                                            onImeAction = {
                                                if (idx < customDrafts.lastIndex) {
                                                    safeRequestFocus(
                                                        true to customLabelRequesters[idx + 1],
                                                        true to brokerageFocus
                                                    )
                                                } else {
                                                    safeRequestFocus(true to brokerageFocus)
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            testTag = "tenant_custom_amount_$idx"
                                        )
                                    }
                                    DatePickerField(
                                        label = tr("تاريخ الاستحقاق", "Due Date"),
                                        dateMillis = draft.dueDateMillis,
                                        onClick = { datePickerTarget = "CUSTOM_$idx" }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(tr("الرسوم والعمولات والتأمين المرتبطة بالعقد", "Contract Fees, Commissions & Deposit"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmeraldTextField(
                    value = brokerageFeeText,
                    onValueChange = { brokerageFeeText = it },
                    label = tr("عمولة السعي / الوساطة", "Brokerage Commission"),
                    placeholder = "0",
                    keyboardType = KeyboardType.Decimal,
                    leadingIcon = Icons.Rounded.Handshake,
                    imeAction = ImeAction.Next,
                    focusRequester = brokerageFocus,
                    nextFocusRequester = earlyCancelFocus,
                    modifier = Modifier.weight(1f),
                    testTag = "tenant_brokerage_fee_input"
                )
                EmeraldTextField(
                    value = earlyCancelFeeText,
                    onValueChange = { earlyCancelFeeText = it },
                    label = tr("رسوم الإلغاء المبكر", "Early Cancellation Fee"),
                    placeholder = "0",
                    keyboardType = KeyboardType.Decimal,
                    leadingIcon = Icons.Rounded.Gavel,
                    imeAction = ImeAction.Next,
                    focusRequester = earlyCancelFocus,
                    nextFocusRequester = securityDepositFocus,
                    modifier = Modifier.weight(1f),
                    testTag = "tenant_cancellation_fee_input"
                )
            }
            EmeraldTextField(
                value = securityDepositText,
                onValueChange = { securityDepositText = it },
                label = tr("قيمة التأمين المسترد (اختياري)", "Refundable Security Deposit (Optional)"),
                placeholder = "0",
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Security,
                imeAction = ImeAction.Next,
                focusRequester = securityDepositFocus,
                nextFocusRequester = notesFocus,
                testTag = "tenant_security_deposit_input"
            )

            Text(tr("مستندات المستأجر والعقد", "Tenant & Contract Documents"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DocumentUploadCard(
                    title = tr("صورة الهوية / الإقامة", "ID / Iqama Photo"),
                    isUploaded = idDocPath.isNotBlank(),
                    onClick = {
                        idImagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    testTag = "upload_tenant_id_button",
                    modifier = Modifier.weight(1f)
                )
                DocumentUploadCard(
                    title = tr("نسخة عقد الإيجار الموثق", "Signed Lease Copy"),
                    isUploaded = contractDocPath.isNotBlank(),
                    onClick = {
                        contractDocPicker.launch(arrayOf("application/pdf", "image/*"))
                    },
                    testTag = "upload_tenant_contract_button",
                    modifier = Modifier.weight(1f)
                )
            }

            EmeraldTextField(
                value = notes,
                onValueChange = { notes = it },
                label = tr("ملاحظات العقد والمستأجر", "Lease & Tenant Notes"),
                placeholder = tr("أي شروط إضافية أو ملاحظات...", "Any special conditions or notes..."),
                leadingIcon = Icons.Rounded.Notes,
                imeAction = ImeAction.Done,
                focusRequester = notesFocus,
                singleLine = false,
                testTag = "tenant_notes_input"
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
            }

            Button(
                onClick = {
                    val rent = rentAmountText.toDoubleOrNull() ?: 0.0
                    if (fullName.isBlank() || primaryPhone.isBlank()) {
                        errorMsg = lLang(lang, "يرجى إدخال اسم المستأجر ورقم الجوال الأساسي", "Please enter tenant name and primary phone number")
                    } else if (leaseEndMillis <= leaseStartMillis) {
                        errorMsg = lLang(lang, "يجب أن يكون تاريخ نهاية العقد بعد تاريخ بداية العقد", "Lease end date must be after start date")
                    } else if (paymentCycle != PaymentCycle.CUSTOM && rent <= 0.0) {
                        errorMsg = lLang(lang, "يرجى إدخال قيمة الإيجار", "Please enter the rent amount")
                    } else {
                        val effectiveRent = if (paymentCycle == PaymentCycle.CUSTOM && rent <= 0.0) {
                            customDrafts.sumOf { it.amount }
                        } else {
                            rent
                        }
                        onSave(
                            TenantEntity(
                                id = existing?.id ?: 0,
                                fullName = fullName.trim(),
                                primaryPhone = primaryPhone.trim(),
                                secondaryPhone = secondaryPhone.trim(),
                                nationalIdNumber = nationalIdNumber.trim(),
                                ejarContractNumber = ejarContractNumber.trim(),
                                unitId = selectedUnit?.id,
                                propertyId = selectedUnit?.propertyId,
                                leaseStartMillis = leaseStartMillis,
                                leaseEndMillis = leaseEndMillis,
                                rentAmount = effectiveRent,
                                paymentCycle = paymentCycle.name,
                                brokerageFee = brokerageFeeText.toDoubleOrNull() ?: 0.0,
                                earlyCancellationFee = earlyCancelFeeText.toDoubleOrNull() ?: 0.0,
                                securityDeposit = securityDepositText.toDoubleOrNull() ?: 0.0,
                                birthDateMillis = birthDateMillis,
                                hasAc = hasAc,
                                includesElectricity = includesElectricity,
                                electricityMeterNumber = if (includesElectricity) "" else electricityMeterNumber.trim(),
                                includesWater = includesWater,
                                waterMeterNumber = if (includesWater) "" else waterMeterNumber.trim(),
                                idDocumentPath = idDocPath,
                                contractDocumentPath = contractDocPath,
                                contractDocumentMime = contractDocMime,
                                isActive = existing?.isActive ?: true,
                                notes = notes.trim(),
                                evictionReason = existing?.evictionReason ?: "",
                                evictedAtMillis = existing?.evictedAtMillis,
                                extraDocumentsJoined = existing?.extraDocumentsJoined ?: "",
                                createdAt = existing?.createdAt ?: System.currentTimeMillis()
                            ),
                            if (paymentCycle == PaymentCycle.CUSTOM) customDrafts.toList() else emptyList(),
                            existing == null
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_tenant_button")
            ) {
                Text(tr("حفظ بيانات المستأجر", "Save Tenant"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
            }
    }

    datePickerTarget?.let { target ->
        val rawLocalMillis = when {
            target == "START" -> leaseStartMillis
            target == "END" -> leaseEndMillis
            target == "BIRTH" -> birthDateMillis ?: Calendar.getInstance().apply { add(Calendar.YEAR, -30) }.timeInMillis
            target.startsWith("CUSTOM_") -> {
                val idx = target.removePrefix("CUSTOM_").toIntOrNull() ?: 0
                customDrafts.getOrNull(idx)?.dueDateMillis ?: System.currentTimeMillis()
            }
            else -> System.currentTimeMillis()
        }
        val pickerTitle = when {
            target == "START" -> tr("تاريخ بداية العقد", "Lease Start Date")
            target == "END" -> tr("تاريخ نهاية العقد", "Lease End Date")
            target == "BIRTH" -> tr("تاريخ الميلاد", "Date of Birth")
            else -> tr("تاريخ استحقاق الدفعة", "Payment Due Date")
        }
        EmeraldDatePickerDialog(
            title = pickerTitle,
            initialDateMillis = rawLocalMillis,
            minYear = if (target == "BIRTH") 1940 else 2000,
            maxYear = if (target == "BIRTH") 2030 else 2045,
            onDismiss = { datePickerTarget = null },
            onConfirm = { pickedMillis ->
                when {
                    target == "START" -> {
                        leaseStartMillis = pickedMillis
                        if (durationPreset != ContractDurationPreset.CUSTOM) {
                            leaseEndMillis = addMonthsToLocalMillis(pickedMillis, durationPreset.months)
                        } else if (leaseEndMillis <= pickedMillis) {
                            leaseEndMillis = addMonthsToLocalMillis(pickedMillis, 12)
                        }
                        errorMsg = null
                    }
                    target == "END" -> {
                        leaseEndMillis = pickedMillis
                        durationPreset = ContractDurationPreset.CUSTOM
                        errorMsg = null
                    }
                    target == "BIRTH" -> birthDateMillis = pickedMillis
                    target.startsWith("CUSTOM_") -> {
                        val idx = target.removePrefix("CUSTOM_").toIntOrNull()
                        if (idx != null && idx in customDrafts.indices) {
                            customDrafts[idx] = customDrafts[idx].copy(dueDateMillis = pickedMillis)
                        }
                    }
                }
                datePickerTarget = null
            }
        )
    }
}

@Composable
private fun TenantToggleFeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val colors = AppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(icon, contentDescription = null, tint = if (checked) colors.primaryAccent else colors.textMuted, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = emeraldSwitchColors(),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun OptionalDatePickerField(
    label: String,
    dateMillis: Long?,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            if (dateMillis != null) {
                Text(
                    text = tr("مسح", "Clear"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.error,
                    modifier = Modifier.clickable(onClick = onClear)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.fieldContainer,
            border = BorderStroke(1.dp, colors.inputBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = dateMillis?.let { Formatters.formatDate(it) } ?: tr("اضغط لاختيار التاريخ", "Tap to select date"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (dateMillis != null) colors.textPrimary else colors.textMuted
                )
                Icon(Icons.Rounded.CalendarMonth, contentDescription = label, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun DatePickerField(
    label: String,
    dateMillis: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.fieldContainer,
            border = BorderStroke(1.dp, colors.inputBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = Formatters.formatDate(dateMillis),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary
                )
                Icon(Icons.Rounded.CalendarMonth, contentDescription = label, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun DocumentUploadCard(
    title: String,
    isUploaded: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isUploaded) colors.successBg else colors.surface,
        border = BorderStroke(1.dp, if (isUploaded) colors.successBorder else colors.border),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isUploaded) Icons.Rounded.CheckCircle else Icons.Rounded.UploadFile,
                contentDescription = title,
                tint = if (isUploaded) colors.successText else colors.primaryAccent,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (isUploaded) colors.successText else colors.textPrimary,
                maxLines = 2
            )
            Text(
                text = if (isUploaded) tr("تم الإرفاق ✓", "Attached ✓") else tr("اضغط للرفع", "Tap to upload"),
                style = MaterialTheme.typography.labelSmall,
                color = if (isUploaded) colors.successText else colors.textMuted
            )
        }
    }
}
