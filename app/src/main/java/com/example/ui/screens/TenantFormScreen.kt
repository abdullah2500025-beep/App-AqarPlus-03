package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CustomScheduleDraft
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.DelimitedPathCodec
import com.example.data.local.LeadAndTenantDedupHelper
import com.example.data.local.PaymentCycle
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.ResponsiblePersonDraft
import com.example.data.local.TenantEntity
import com.example.data.local.TenantType
import com.example.data.local.TenantVatMode
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.domain.payments.RiyadhDate
import com.example.forms.UnitSmartSelectionField
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.notifications.NotificationPlanner
import com.example.ui.components.DetailTopBar
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.emeraldSwitchColors
import com.example.ui.components.safeRequestFocus
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import java.io.File
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.round

private enum class LeaseDurationPreset(val arabicLabel: String, val englishLabel: String, val months: Int) {
    THREE_MONTHS("3 أشهر", "3 Months", 3),
    SIX_MONTHS("6 أشهر", "6 Months", 6),
    ONE_YEAR("سنة", "1 Year", 12),
    TWO_YEARS("سنتان", "2 Years", 24),
    CUSTOM("مخصص", "Custom", 0);

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

private sealed interface ContactPickTarget {
    data object Primary : ContactPickTarget
    data class Extra(val index: Int) : ContactPickTarget
    data class Responsible(val index: Int) : ContactPickTarget
    data class ResponsibleExtra(val responsibleIndex: Int, val phoneIndex: Int) : ContactPickTarget
}

private fun addMonthsToTenantFormMillis(startMillis: Long, months: Int): Long {
    return Calendar.getInstance().apply {
        timeInMillis = startMillis
        add(Calendar.MONTH, months)
    }.timeInMillis
}

private fun detectTenantDurationPreset(startMillis: Long, endMillis: Long): LeaseDurationPreset {
    val toleranceMillis = 3L * 86_400_000L
    return LeaseDurationPreset.entries
        .filter { it != LeaseDurationPreset.CUSTOM }
        .firstOrNull { preset ->
            val expectedEnd = addMonthsToTenantFormMillis(startMillis, preset.months)
            abs(expectedEnd - endMillis) <= toleranceMillis
        } ?: LeaseDurationPreset.CUSTOM
}

private fun extractPickedPhoneContact(context: Context, uri: Uri): Pair<String, String>? {
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val phone = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                if (phone.isNotBlank() || name.isNotBlank()) phone to name else null
            } else {
                null
            }
        }
    }.getOrNull()
}

@Composable
fun TenantFormSheet(
    existing: TenantEntity?,
    preselectedUnitId: Long?,
    existingCustomItems: List<CustomScheduleItemEntity>,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (TenantEntity, List<CustomScheduleDraft>, Boolean) -> Unit,
    existingFirstDueDateMillis: Long? = null,
    onSaveWithFirstDue: ((TenantEntity, List<CustomScheduleDraft>, Boolean, Long?) -> Unit)? = null,
    existingResponsiblePersons: List<PersonUnitRoleEntity> = emptyList(),
    onSaveFull: ((TenantEntity, List<CustomScheduleDraft>, Boolean, Long?, List<ResponsiblePersonDraft>) -> Unit)? = null,
    onCopyDocumentUrisOrdered: ((List<Uri>, String, (List<Pair<String, String>>) -> Unit) -> Unit)? = null,
    companyTaxRatePercent: Double = 0.0,
    currencySymbol: String = com.example.ui.theme.SaudiRiyalFontSupport.FALLBACK_SYMBOL
) {
    TenantFormScreen(
        existing = existing,
        preselectedUnitId = preselectedUnitId,
        existingCustomItems = existingCustomItems,
        properties = properties,
        units = units,
        onCopyDocumentUri = onCopyDocumentUri,
        onDismiss = onDismiss,
        onSave = onSave,
        existingFirstDueDateMillis = existingFirstDueDateMillis,
        onSaveWithFirstDue = onSaveWithFirstDue,
        existingResponsiblePersons = existingResponsiblePersons,
        onSaveFull = onSaveFull,
        onCopyDocumentUrisOrdered = onCopyDocumentUrisOrdered,
        companyTaxRatePercent = companyTaxRatePercent,
        currencySymbol = currencySymbol
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TenantFormScreen(
    existing: TenantEntity?,
    preselectedUnitId: Long?,
    existingCustomItems: List<CustomScheduleItemEntity>,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    onCopyDocumentUri: (Uri, String, (String, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (TenantEntity, List<CustomScheduleDraft>, Boolean) -> Unit,
    existingFirstDueDateMillis: Long? = null,
    onSaveWithFirstDue: ((TenantEntity, List<CustomScheduleDraft>, Boolean, Long?) -> Unit)? = null,
    existingResponsiblePersons: List<PersonUnitRoleEntity> = emptyList(),
    onSaveFull: ((TenantEntity, List<CustomScheduleDraft>, Boolean, Long?, List<ResponsiblePersonDraft>) -> Unit)? = null,
    onCopyDocumentUrisOrdered: ((List<Uri>, String, (List<Pair<String, String>>) -> Unit) -> Unit)? = null,
    companyTaxRatePercent: Double = 0.0,
    currencySymbol: String = com.example.ui.theme.SaudiRiyalFontSupport.FALLBACK_SYMBOL
) {
    BackHandler(onBack = onDismiss)

    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    val existingId: Long? = if (existing != null) existing.id else null
    val existingLinkedUnitsKey: String = if (existing != null) existing.linkedUnitIdsJoined else ""

    val existingUnitIdSet = remember(existingId, existingLinkedUnitsKey) {
        if (existing != null) existing.allUnitIds.toSet() else emptySet()
    }
    val availableUnits = remember(units, existingUnitIdSet, preselectedUnitId) {
        units.filter { unit ->
            unit.statusEnum == UnitStatus.VACANT ||
                unit.id in existingUnitIdSet ||
                unit.id == preselectedUnitId
        }
    }

    val defaultFirstInstallmentLabel = tr("الدفعة الأولى", "Installment 1")
    val defaults = remember(existingId, preselectedUnitId, existingFirstDueDateMillis, companyTaxRatePercent) {
        resolveTenantFormDefaults(
            existing = existing,
            preselectedUnitId = preselectedUnitId,
            availableUnits = availableUnits,
            existingCustomItems = existingCustomItems,
            existingFirstDueDateMillis = existingFirstDueDateMillis,
            defaultFirstInstallmentLabel = defaultFirstInstallmentLabel,
            companyTaxRatePercent = companyTaxRatePercent
        )
    }

    var tenantType by remember(existingId) { mutableStateOf(defaults.tenantType) }
    var fullName by remember(existingId) { mutableStateOf(defaults.fullName) }
    var primaryPhone by remember(existingId) { mutableStateOf(defaults.primaryPhone) }
    val extraPhones = remember(existingId) {
        mutableStateListOf<String>().apply { addAll(defaults.extraPhones) }
    }
    var nationalIdNumber by remember(existingId) { mutableStateOf(defaults.nationalIdNumber) }
    var ejarContractNumber by remember(existingId) { mutableStateOf(defaults.ejarContractNumber) }

    val selectedUnitIds = remember(existingId, preselectedUnitId) {
        mutableStateListOf<Long?>().apply { addAll(defaults.selectedUnitIds) }
    }

    val responsiblePersons = remember(existingId, existingResponsiblePersons) {
        mutableStateListOf<ResponsiblePersonDraft>().apply {
            existingResponsiblePersons
                .filter { it.roleEnum != UnitPersonRole.TENANT }
                .forEach { roleEntity ->
                    val decodedPhones = roleEntity.allOverridePhones
                    add(
                        ResponsiblePersonDraft(
                            id = roleEntity.id,
                            name = roleEntity.personName.ifBlank { roleEntity.notes.substringBefore("•").trim() },
                            phone = decodedPhones.firstOrNull().orEmpty(),
                            extraPhones = decodedPhones.drop(1),
                            role = roleEntity.roleEnum,
                            notes = roleEntity.notes
                        )
                    )
                }
        }
    }

    var leaseStartMillis by remember(existingId) { mutableStateOf(defaults.leaseStartMillis) }
    var leaseEndMillis by remember(existingId) { mutableStateOf(defaults.leaseEndMillis) }
    var firstDueDateMillis by remember(existingId, existingFirstDueDateMillis) {
        mutableStateOf(defaults.firstDueDateMillis)
    }
    var firstDueManuallyEdited by remember(existingId, existingFirstDueDateMillis) {
        mutableStateOf(defaults.firstDueManuallyEdited)
    }
    var customDatesManuallyEdited by remember(existingId) {
        mutableStateOf(defaults.customDatesManuallyEdited)
    }
    var durationPreset by remember(existingId) { mutableStateOf(defaults.durationPreset) }

    var hasAc by remember(existingId) { mutableStateOf(defaults.hasAc) }
    var includesElectricity by remember(existingId) { mutableStateOf(defaults.includesElectricity) }
    var electricityMeterNumber by remember(existingId) { mutableStateOf(defaults.electricityMeterNumber) }
    var includesWater by remember(existingId) { mutableStateOf(defaults.includesWater) }
    var waterMeterNumber by remember(existingId) { mutableStateOf(defaults.waterMeterNumber) }

    var rentAmountText by remember(existingId) { mutableStateOf(defaults.rentAmountText) }
    var paymentCycle by remember(existingId) { mutableStateOf(defaults.paymentCycle) }
    var vatEnabled by remember(existingId) { mutableStateOf(defaults.vatEnabled) }
    var vatRateText by remember(existingId) { mutableStateOf(defaults.vatRateText) }
    var vatAddOnTop by remember(existingId) { mutableStateOf(false) }
    var brokerageFeeText by remember(existingId) { mutableStateOf(defaults.brokerageFeeText) }
    var earlyCancelFeeText by remember(existingId) { mutableStateOf(defaults.earlyCancelFeeText) }
    var securityDepositText by remember(existingId) { mutableStateOf(defaults.securityDepositText) }
    var birthDateMillis by remember(existingId) { mutableStateOf(defaults.birthDateMillis) }

    val idDocPaths = remember(existingId) {
        mutableStateListOf<String>().apply { addAll(defaults.idDocPaths) }
    }
    val contractDocs = remember(existingId) {
        mutableStateListOf<Pair<String, String>>().apply { addAll(defaults.contractDocs) }
    }
    val commercialRegDocs = remember(existingId) {
        mutableStateListOf<Pair<String, String>>().apply { addAll(defaults.commercialRegDocs) }
    }

    var notes by remember(existingId) { mutableStateOf(defaults.notes) }

    val customDrafts = remember(existingId) {
        mutableStateListOf<CustomScheduleDraft>().apply { addAll(defaults.customDrafts) }
    }

    var datePickerTarget by remember { mutableStateOf<String?>(null) }
    var pendingContactTarget by remember { mutableStateOf<ContactPickTarget?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        val target = pendingContactTarget
        pendingContactTarget = null
        if (uri != null && target != null) {
            val picked = extractPickedPhoneContact(context, uri)
            if (picked != null) {
                val (pickedPhone, pickedName) = picked
                when (target) {
                    ContactPickTarget.Primary -> {
                        if (pickedPhone.isNotBlank()) primaryPhone = pickedPhone
                        if (fullName.isBlank() && pickedName.isNotBlank()) fullName = pickedName
                    }
                    is ContactPickTarget.Extra -> {
                        if (target.index in extraPhones.indices && pickedPhone.isNotBlank()) {
                            extraPhones[target.index] = pickedPhone
                        }
                    }
                    is ContactPickTarget.Responsible -> {
                        if (target.index in responsiblePersons.indices) {
                            val current = responsiblePersons[target.index]
                            responsiblePersons[target.index] = current.copy(
                                phone = pickedPhone.ifBlank { current.phone },
                                name = if (current.name.isBlank() && pickedName.isNotBlank()) pickedName else current.name
                            )
                        }
                    }
                    is ContactPickTarget.ResponsibleExtra -> {
                        if (target.responsibleIndex in responsiblePersons.indices && pickedPhone.isNotBlank()) {
                            val current = responsiblePersons[target.responsibleIndex]
                            if (target.phoneIndex in current.extraPhones.indices) {
                                val updatedExtra = current.extraPhones.toMutableList().apply {
                                    this[target.phoneIndex] = pickedPhone
                                }
                                responsiblePersons[target.responsibleIndex] = current.copy(extraPhones = updatedExtra)
                            }
                        }
                    }
                }
                errorMsg = null
            }
        }
    }

    fun launchContactPicker(target: ContactPickTarget) {
        pendingContactTarget = target
        runCatching {
            val pickIntent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            contactPickerLauncher.launch(pickIntent)
        }.onFailure {
            pendingContactTarget = null
        }
    }

    fun copyOrderedBatch(
        uris: List<Uri>,
        prefix: String,
        onCopied: (List<Pair<String, String>>) -> Unit
    ) {
        if (uris.isEmpty()) return
        if (onCopyDocumentUrisOrdered != null) {
            onCopyDocumentUrisOrdered(uris, prefix, onCopied)
        } else {
            val acc = MutableList<Pair<String, String>?>(uris.size) { null }
            fun step(index: Int) {
                if (index >= uris.size) {
                    onCopied(acc.filterNotNull())
                    return
                }
                onCopyDocumentUri(uris[index], prefix) { path, mime ->
                    if (path.isNotBlank()) acc[index] = path to mime
                    step(index + 1)
                }
            }
            step(0)
        }
    }

    val idImagesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        copyOrderedBatch(uris, "tenant_id") { batch ->
            batch.forEach { (path, _) ->
                if (path !in idDocPaths) idDocPaths.add(path)
            }
        }
    }

    val contractDocsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        copyOrderedBatch(uris, "tenant_contract") { batch ->
            batch.forEach { doc ->
                if (contractDocs.none { it.first == doc.first }) contractDocs.add(doc)
            }
        }
    }

    val commercialRegDocsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        copyOrderedBatch(uris, "tenant_commercial_reg") { batch ->
            batch.forEach { doc ->
                if (commercialRegDocs.none { it.first == doc.first }) commercialRegDocs.add(doc)
            }
        }
    }

    val fullNameFocus = remember { FocusRequester() }
    val primaryPhoneFocus = remember { FocusRequester() }
    val extraPhoneRequesters = remember(extraPhones.size) { List(extraPhones.size) { FocusRequester() } }
    val nationalIdFocus = remember { FocusRequester() }
    val ejarFocus = remember { FocusRequester() }
    val electricityMeterFocus = remember { FocusRequester() }
    val waterMeterFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }
    val brokerageFocus = remember { FocusRequester() }
    val earlyCancelFocus = remember { FocusRequester() }
    val securityDepositFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    Surface(
        color = colors.canvasBg,
        modifier = Modifier
            .fillMaxSize()
            .testTag("tenant_form_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            DetailTopBar(
                title = if (existing == null) {
                    tr("تسجيل مستأجر وعقد جديد", "Register New Tenant & Lease")
                } else {
                    tr("تعديل بيانات المستأجر", "Edit Tenant Details")
                },
                subtitle = if (tenantType == TenantType.COMPANY) {
                    tr("عقد تجاري / شركة", "Company / Commercial Lease")
                } else {
                    tr("عقد فردي / سكني", "Individual Lease")
                },
                onBack = onDismiss,
                titleTag = "tenant_form_title"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Tenant Type Selector (Individual vs Company)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("نوع المستأجر", "Tenant Type"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TenantType.entries.forEach { typeOption ->
                                val isSelected = tenantType == typeOption
                                val icon = if (typeOption == TenantType.COMPANY) Icons.Rounded.Business else Icons.Rounded.Person
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) colors.primaryAccent.copy(alpha = 0.14f) else colors.surface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) colors.primaryAccent else colors.border
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { tenantType = typeOption }
                                        .testTag("tenant_type_${typeOption.name}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (isSelected) colors.primaryAccent else colors.textMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = typeOption.localizedLabel(lang),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) colors.primaryAccent else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Full Name / Company Name
                    EmeraldTextField(
                        value = fullName,
                        onValueChange = { fullName = it; errorMsg = null },
                        label = if (tenantType == TenantType.COMPANY) {
                            tr("اسم الشركة / المؤسسة", "Company / Entity Name")
                        } else {
                            tr("اسم المستأجر", "Tenant Name")
                        },
                        placeholder = if (tenantType == TenantType.COMPANY) {
                            tr("مثال: شركة الآفاق التجارية", "e.g. Horizon Trading Co.")
                        } else {
                            tr("الاسم الثلاثي أو الرباعي", "Full Name")
                        },
                        required = true,
                        leadingIcon = if (tenantType == TenantType.COMPANY) Icons.Rounded.Business else Icons.Rounded.Person,
                        imeAction = ImeAction.Next,
                        focusRequester = fullNameFocus,
                        nextFocusRequester = primaryPhoneFocus,
                        testTag = "tenant_name_input"
                    )

                    // 3. Dynamic Phone Numbers + Contact Picker + "+" Button
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EmeraldTextField(
                                    value = primaryPhone,
                                    onValueChange = { primaryPhone = it; errorMsg = null },
                                    label = tr("رقم الجوال", "Mobile Number"),
                                    placeholder = "05XXXXXXXX",
                                    required = true,
                                    keyboardType = KeyboardType.Phone,
                                    leadingIcon = Icons.Rounded.Phone,
                                    imeAction = ImeAction.Next,
                                    focusRequester = primaryPhoneFocus,
                                    onImeAction = {
                                        safeRequestFocus(
                                            extraPhoneRequesters.isNotEmpty() to (extraPhoneRequesters.firstOrNull() ?: nationalIdFocus),
                                            true to nationalIdFocus
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                    testTag = "tenant_primary_phone_input"
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.primaryAccent.copy(alpha = 0.1f),
                                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.3f)),
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    IconButton(
                                        onClick = { launchContactPicker(ContactPickTarget.Primary) },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("tenant_pick_contact_phone_0")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Contacts,
                                            contentDescription = tr("استيراد من جهات الاتصال", "Import from Contacts"),
                                            tint = colors.primaryAccent
                                        )
                                    }
                                }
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
                                            .testTag("tenant_add_phone_button")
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
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    EmeraldTextField(
                                        value = extraPhoneVal,
                                        onValueChange = { extraPhones[idx] = it; errorMsg = null },
                                        label = if (lang == "en") "Additional Phone #${idx + 1}" else "جوال إضافي #${idx + 1}",
                                        placeholder = "05XXXXXXXX",
                                        keyboardType = KeyboardType.Phone,
                                        leadingIcon = Icons.Rounded.Phone,
                                        imeAction = ImeAction.Next,
                                        focusRequester = extraPhoneRequesters.getOrNull(idx),
                                        onImeAction = {
                                            val nextExtra = extraPhoneRequesters.getOrNull(idx + 1)
                                            safeRequestFocus(
                                                (nextExtra != null) to (nextExtra ?: nationalIdFocus),
                                                true to nationalIdFocus
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        testTag = "tenant_extra_phone_input_$idx"
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.primaryAccent.copy(alpha = 0.08f),
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.size(52.dp)
                                    ) {
                                        IconButton(
                                            onClick = { launchContactPicker(ContactPickTarget.Extra(idx)) },
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .testTag("tenant_pick_contact_extra_$idx")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Contacts,
                                                contentDescription = tr("استيراد من جهات الاتصال", "Import from Contacts"),
                                                tint = colors.primaryAccent
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { extraPhones.removeAt(idx) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("tenant_remove_phone_$idx")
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
                    }

                    // 4. Add Another Responsible Person Section
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("المسؤولون وجهات المتابعة", "Responsible Contacts"),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = tr("كفيل، ممثل شركة، موظف أو شخص متابع", "Guarantor, representative, employee, or follower"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                                TextButton(
                                    onClick = { responsiblePersons.add(ResponsiblePersonDraft()) },
                                    modifier = Modifier.testTag("tenant_form_add_responsible_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tr("إضافة مسؤول آخر", "Add Responsible"),
                                        color = colors.primaryAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            responsiblePersons.forEachIndexed { idx, resp ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.canvasBg,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (lang == "en") "Responsible #${idx + 1}" else "مسؤول #${idx + 1}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colors.primaryAccent
                                            )
                                            IconButton(
                                                onClick = { responsiblePersons.removeAt(idx) },
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .testTag("tenant_responsible_remove_$idx")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = tr("حذف المسؤول", "Remove responsible person"),
                                                    tint = colors.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        EmeraldTextField(
                                            value = resp.name,
                                            onValueChange = { newName ->
                                                responsiblePersons[idx] = responsiblePersons[idx].copy(name = newName)
                                            },
                                            label = tr("اسم المسؤول", "Responsible Name"),
                                            placeholder = tr("الاسم أو الصفة", "Name or title"),
                                            leadingIcon = Icons.Rounded.Person,
                                            imeAction = ImeAction.Next,
                                            testTag = "tenant_responsible_name_$idx"
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            EmeraldTextField(
                                                value = resp.phone,
                                                onValueChange = { newPhone ->
                                                    responsiblePersons[idx] = responsiblePersons[idx].copy(phone = newPhone)
                                                },
                                                label = tr("رقم الجوال", "Phone"),
                                                placeholder = "05XXXXXXXX",
                                                keyboardType = KeyboardType.Phone,
                                                leadingIcon = Icons.Rounded.Phone,
                                                imeAction = ImeAction.Next,
                                                modifier = Modifier.weight(1f),
                                                testTag = "tenant_responsible_phone_$idx"
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = colors.primaryAccent.copy(alpha = 0.08f),
                                                border = BorderStroke(1.dp, colors.border),
                                                modifier = Modifier.size(52.dp)
                                            ) {
                                                IconButton(
                                                    onClick = { launchContactPicker(ContactPickTarget.Responsible(idx)) },
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .testTag("tenant_responsible_pick_contact_$idx")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Contacts,
                                                        contentDescription = tr("استيراد من جهات الاتصال", "Import from Contacts"),
                                                        tint = colors.primaryAccent
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = colors.primaryAccent.copy(alpha = 0.12f),
                                                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                                                modifier = Modifier.size(52.dp)
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        val current = responsiblePersons[idx]
                                                        responsiblePersons[idx] = current.copy(extraPhones = current.extraPhones + "")
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .testTag("tenant_responsible_add_phone_$idx")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Add,
                                                        contentDescription = tr("إضافة رقم جوال آخر", "Add another phone"),
                                                        tint = colors.primaryAccent
                                                    )
                                                }
                                            }
                                        }

                                        resp.extraPhones.forEachIndexed { phoneIdx, extraPhoneVal ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.Bottom,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                EmeraldTextField(
                                                    value = extraPhoneVal,
                                                    onValueChange = { newExtraPhone ->
                                                        val current = responsiblePersons[idx]
                                                        if (phoneIdx in current.extraPhones.indices) {
                                                            val updatedList = current.extraPhones.toMutableList().apply {
                                                                this[phoneIdx] = newExtraPhone
                                                            }
                                                            responsiblePersons[idx] = current.copy(extraPhones = updatedList)
                                                        }
                                                    },
                                                    label = if (lang == "en") "Additional Phone #${phoneIdx + 1}" else "جوال إضافي #${phoneIdx + 1}",
                                                    placeholder = "05XXXXXXXX",
                                                    keyboardType = KeyboardType.Phone,
                                                    leadingIcon = Icons.Rounded.Phone,
                                                    imeAction = ImeAction.Next,
                                                    modifier = Modifier.weight(1f),
                                                    testTag = "tenant_responsible_extra_phone_${idx}_$phoneIdx"
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = colors.primaryAccent.copy(alpha = 0.08f),
                                                    border = BorderStroke(1.dp, colors.border),
                                                    modifier = Modifier.size(52.dp)
                                                ) {
                                                    IconButton(
                                                        onClick = {
                                                            launchContactPicker(
                                                                ContactPickTarget.ResponsibleExtra(
                                                                    responsibleIndex = idx,
                                                                    phoneIndex = phoneIdx
                                                                )
                                                            )
                                                        },
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .testTag("tenant_responsible_pick_contact_extra_${idx}_$phoneIdx")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Contacts,
                                                            contentDescription = tr("استيراد من جهات الاتصال", "Import from Contacts"),
                                                            tint = colors.primaryAccent
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        val current = responsiblePersons[idx]
                                                        if (phoneIdx in current.extraPhones.indices) {
                                                            val updatedList = current.extraPhones.toMutableList().apply {
                                                                removeAt(phoneIdx)
                                                            }
                                                            responsiblePersons[idx] = current.copy(extraPhones = updatedList)
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("tenant_responsible_remove_phone_${idx}_$phoneIdx")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = tr("حذف الرقم", "Remove phone"),
                                                        tint = colors.error
                                                    )
                                                }
                                            }
                                        }

                                        EmeraldDropdownSelector(
                                            label = tr("الصفة / الدور", "Role"),
                                            selectedText = resp.role.localizedLabel(lang),
                                            options = UnitPersonRole.entries,
                                            optionLabel = { it.localizedLabel(lang) },
                                            onSelect = { chosenRole ->
                                                responsiblePersons[idx] = responsiblePersons[idx].copy(role = chosenRole)
                                            },
                                            testTag = "tenant_responsible_role_$idx"
                                        )

                                        EmeraldTextField(
                                            value = resp.notes,
                                            onValueChange = { responsiblePersons[idx] = responsiblePersons[idx].copy(notes = it) },
                                            label = tr("ملاحظة (اختياري)", "Notes (Optional)"),
                                            placeholder = tr("تفاصيل إضافية عن المسؤول", "Optional notes"),
                                            imeAction = ImeAction.Done,
                                            testTag = "tenant_responsible_notes_$idx"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. National ID / CR No. & Optional Birth Date
                    EmeraldTextField(
                        value = nationalIdNumber,
                        onValueChange = { nationalIdNumber = it },
                        label = if (tenantType == TenantType.COMPANY) {
                            tr("رقم السجل التجاري / الموحد (اختياري)", "Commercial Reg. / Unified No. (Optional)")
                        } else {
                            tr("رقم الهوية الوطنية / الإقامة", "National ID / Iqama Number")
                        },
                        placeholder = if (tenantType == TenantType.COMPANY) "70XXXXXXXX" else "10XXXXXXXX",
                        keyboardType = KeyboardType.Number,
                        leadingIcon = Icons.Rounded.Badge,
                        imeAction = ImeAction.Next,
                        focusRequester = nationalIdFocus,
                        nextFocusRequester = ejarFocus,
                        testTag = "tenant_national_id_input"
                    )

                    OptionalDatePickerField(
                        label = if (tenantType == TenantType.COMPANY) {
                            tr("تاريخ تأسيس / اعتماد (اختياري)", "Establishment / Reference Date (Optional)")
                        } else {
                            tr("تاريخ الميلاد (اختياري)", "Date of Birth (Optional)")
                        },
                        dateMillis = birthDateMillis,
                        onClick = { datePickerTarget = "BIRTH" },
                        onClear = { birthDateMillis = null }
                    )

                    // 6. Multi-Unit Leasing Selector ("+" to add multiple units)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val selectedConcreteUnits = selectedUnitIds.mapNotNull { uid ->
                                availableUnits.find { it.id == uid }
                            }
                            selectedUnitIds.forEachIndexed { idx, slotUnitId ->
                                val otherSelectedIds = selectedUnitIds
                                    .filterIndexed { i, _ -> i != idx }
                                    .filterNotNull()
                                    .toSet()
                                val optionsForSlot = availableUnits.filter { candidate ->
                                    candidate.id == slotUnitId || candidate.id !in otherSelectedIds
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    UnitSmartSelectionField(
                                        label = if (idx == 0) {
                                            tr("الوحدة العقارية المرتبطة", "Linked Unit")
                                        } else {
                                            if (lang == "en") "Additional Unit #${idx + 1}" else "وحدة إضافية #${idx + 1}"
                                        },
                                        units = optionsForSlot,
                                        properties = properties,
                                        selectedUnitId = slotUnitId,
                                        onSelectUnit = { chosen ->
                                            selectedUnitIds[idx] = chosen?.id
                                            val newTotalRent = selectedUnitIds
                                                .mapNotNull { id -> availableUnits.find { it.id == id } }
                                                .sumOf { it.rentAmount }
                                            if (chosen != null && (rentAmountText.isBlank() || selectedUnitIds.count { it != null } > 1 && existing == null)) {
                                                if (newTotalRent > 0.0 && rentAmountText.isBlank()) {
                                                    rentAmountText = newTotalRent.toInt().toString()
                                                }
                                            }
                                        },
                                        allowUnassignedOption = idx == 0,
                                        unassignedTitle = lLang(lang, "بدون وحدة محددة", "No specific unit"),
                                        leadingIcon = Icons.Rounded.Home,
                                        modifier = Modifier.weight(1f),
                                        testTag = if (idx == 0) "tenant_linked_unit_selector" else "tenant_linked_unit_selector_$idx"
                                    )
                                    if (idx == 0) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = colors.primaryAccent.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                                            modifier = Modifier.size(52.dp)
                                        ) {
                                            IconButton(
                                                onClick = { selectedUnitIds.add(null) },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .testTag("tenant_add_unit_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = tr("إضافة وحدة أخرى", "Add another unit"),
                                                    tint = colors.primaryAccent
                                                )
                                            }
                                        }
                                    } else {
                                        IconButton(
                                            onClick = { selectedUnitIds.removeAt(idx) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("tenant_remove_unit_$idx")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = tr("حذف الوحدة", "Remove unit"),
                                                tint = colors.error
                                            )
                                        }
                                    }
                                }
                            }

                            val combinedUnitRent = selectedConcreteUnits.sumOf { it.rentAmount }
                            if (selectedConcreteUnits.size > 1 && combinedUnitRent > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.primaryAccent.copy(alpha = 0.1f),
                                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { rentAmountText = combinedUnitRent.toInt().toString() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (lang == "en") {
                                                "${selectedConcreteUnits.size} units • Combined rent: ${combinedUnitRent.toInt()}"
                                            } else {
                                                "تم ربط ${selectedConcreteUnits.size} وحدات • إجمالي إيجارها: ${combinedUnitRent.toInt()}"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.primaryAccent
                                        )
                                        Text(
                                            text = tr("اعتماد المجموع", "Apply Sum"),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 7. Ejar Contract Number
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

                    // 8. Lease Duration & Dates
                    val durationDays = ((leaseEndMillis - leaseStartMillis) / 86_400_000L).toInt()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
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
                                LeaseDurationPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = durationPreset == preset,
                                        onClick = {
                                            durationPreset = preset
                                            if (preset != LeaseDurationPreset.CUSTOM) {
                                                leaseEndMillis = addMonthsToTenantFormMillis(leaseStartMillis, preset.months)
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
                                    modifier = Modifier.weight(1f),
                                    testTag = "tenant_lease_start_field"
                                )
                                DatePickerField(
                                    label = tr("نهاية العقد", "Lease End"),
                                    dateMillis = leaseEndMillis,
                                    onClick = { datePickerTarget = "END" },
                                    modifier = Modifier.weight(1f),
                                    testTag = "tenant_lease_end_field"
                                )
                            }

                            AnimatedVisibility(visible = durationPreset == LeaseDurationPreset.CUSTOM) {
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
                                                        leaseEndMillis = addMonthsToTenantFormMillis(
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
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 9. Unit Amenities & Utility Meters
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(tr("مميزات الوحدة والمرافق والعدادات", "Unit Amenities & Utility Meters"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)

                            TenantFormToggleRow(
                                icon = Icons.Rounded.AcUnit,
                                title = tr("هل الوحدة مكيفة؟", "Is the unit air-conditioned?"),
                                subtitle = if (hasAc) tr("مجهزة بمكيفات", "Equipped with AC") else tr("بدون تكييف", "No AC"),
                                checked = hasAc,
                                onCheckedChange = { hasAc = it },
                                testTag = "tenant_has_ac_switch"
                            )

                            HorizontalDivider(color = colors.border)

                            TenantFormToggleRow(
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

                            TenantFormToggleRow(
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

                    // 10. Rent, Payment Cycle & Schedule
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

                    AnimatedVisibility(visible = paymentCycle != PaymentCycle.CUSTOM) {
                        val isFirstDuePast = NotificationPlanner.startOfDay(firstDueDateMillis) <
                            NotificationPlanner.startOfDay(System.currentTimeMillis())
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DatePickerField(
                                label = tr("تاريخ استحقاق أول دفعة", "First Payment Due Date"),
                                dateMillis = firstDueDateMillis,
                                onClick = { datePickerTarget = "FIRST_DUE" },
                                testTag = "tenant_first_due_date_field"
                            )
                            if (isFirstDuePast) {
                                Text(
                                    text = tr(
                                        "تنبيه: تاريخ الاستحقاق المختار قديم، وسيتم توليد الدفعات بدءاً منه وتصنيف المستحق سابقاً كمتأخر تلقائياً.",
                                        "Note: Selected due date is in the past; installments will be generated from this date and past-due ones marked Overdue."
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryAccent,
                                    modifier = Modifier.testTag("tenant_past_due_notice")
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = paymentCycle == PaymentCycle.CUSTOM) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surface,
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
                                            val nextDue = customDrafts.lastOrNull()?.dueDateMillis?.let { lastDue ->
                                                val candidate = addMonthsToTenantFormMillis(lastDue, 1)
                                                if (candidate <= leaseEndMillis) candidate else maxOf(lastDue, leaseEndMillis)
                                            } ?: leaseStartMillis
                                            customDrafts.add(
                                                CustomScheduleDraft(
                                                    dueDateMillis = nextDue,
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
                                        color = colors.canvasBg,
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

                    // 10B. Value Added Tax (VAT) Option
                    val parsedVatRate = (vatRateText.trim().replace(',', '.').toDoubleOrNull()
                        ?: (if (companyTaxRatePercent > 0.0) companyTaxRatePercent else 15.0))
                        .coerceIn(0.0, 100.0)
                    val formattedVatRate = if (parsedVatRate % 1.0 == 0.0) {
                        parsedVatRate.toInt().toString()
                    } else {
                        String.format(java.util.Locale.US, "%.2f", parsedVatRate).trimEnd('0').trimEnd('.')
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, if (vatEnabled) colors.primaryAccent.copy(alpha = 0.4f) else colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TenantFormToggleRow(
                                icon = Icons.Rounded.Percent,
                                title = tr("تفعيل ضريبة القيمة المضافة", "Enable Value Added Tax (VAT)"),
                                subtitle = if (vatEnabled) {
                                    if (lang == "en") {
                                        "VAT enabled for this lease ($formattedVatRate%)"
                                    } else {
                                        "الضريبة مفعلة على هذا العقد ($formattedVatRate%)"
                                    }
                                } else {
                                    tr("الضريبة غير مفعلة لهذا العقد (بدون ضريبة)", "VAT disabled for this lease (exempt / 0%)")
                                },
                                checked = vatEnabled,
                                onCheckedChange = { enabled ->
                                    vatEnabled = enabled
                                    if (enabled && (vatRateText.isBlank() || (vatRateText.toDoubleOrNull() ?: 0.0) <= 0.0)) {
                                        val fallbackRate = if (companyTaxRatePercent > 0.0) companyTaxRatePercent else 15.0
                                        vatRateText = if (fallbackRate % 1.0 == 0.0) fallbackRate.toInt().toString() else fallbackRate.toString()
                                    }
                                },
                                testTag = "tenant_vat_enabled_switch"
                            )

                            AnimatedVisibility(visible = vatEnabled) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HorizontalDivider(color = colors.border)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        EmeraldTextField(
                                            value = vatRateText,
                                            onValueChange = { vatRateText = it },
                                            label = tr("نسبة الضريبة (%)", "VAT Rate (%)"),
                                            placeholder = "15",
                                            keyboardType = KeyboardType.Decimal,
                                            leadingIcon = Icons.Rounded.Percent,
                                            imeAction = ImeAction.Next,
                                            modifier = Modifier.weight(1f),
                                            testTag = "tenant_vat_rate_input"
                                        )
                                        FilterChip(
                                            selected = abs(parsedVatRate - 15.0) < 0.01,
                                            onClick = { vatRateText = "15" },
                                            label = { Text("15%", style = MaterialTheme.typography.labelMedium) },
                                            colors = emeraldFilterChipColors(),
                                            border = emeraldFilterChipBorder(abs(parsedVatRate - 15.0) < 0.01),
                                            modifier = Modifier.testTag("tenant_vat_rate_chip_15")
                                        )
                                        FilterChip(
                                            selected = abs(parsedVatRate - 5.0) < 0.01,
                                            onClick = { vatRateText = "5" },
                                            label = { Text("5%", style = MaterialTheme.typography.labelMedium) },
                                            colors = emeraldFilterChipColors(),
                                            border = emeraldFilterChipBorder(abs(parsedVatRate - 5.0) < 0.01),
                                            modifier = Modifier.testTag("tenant_vat_rate_chip_5")
                                        )
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = !vatAddOnTop,
                                            onClick = { vatAddOnTop = false },
                                            label = {
                                                Text(
                                                    tr("المبلغ شامل الضريبة", "Rent Includes VAT"),
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            },
                                            colors = emeraldFilterChipColors(),
                                            border = emeraldFilterChipBorder(!vatAddOnTop),
                                            modifier = Modifier.testTag("tenant_vat_mode_inclusive")
                                        )
                                        FilterChip(
                                            selected = vatAddOnTop,
                                            onClick = { vatAddOnTop = true },
                                            label = {
                                                Text(
                                                    tr("إضافة الضريبة على الإيجار", "Add VAT to Rent"),
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            },
                                            colors = emeraldFilterChipColors(),
                                            border = emeraldFilterChipBorder(vatAddOnTop),
                                            modifier = Modifier.testTag("tenant_vat_mode_exclusive")
                                        )
                                    }

                                    val enteredRentVal = if (paymentCycle == PaymentCycle.CUSTOM) {
                                        rentAmountText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                                            ?: customDrafts.sumOf { it.amount }
                                    } else {
                                        rentAmountText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
                                    }
                                    if (enteredRentVal > 0.0 && parsedVatRate > 0.0) {
                                        val rateRatio = parsedVatRate / 100.0
                                        val (subtotalAmt, vatAmt, totalAmt) = if (vatAddOnTop) {
                                            val vat = round(enteredRentVal * rateRatio * 100.0) / 100.0
                                            val tot = round((enteredRentVal + vat) * 100.0) / 100.0
                                            Triple(enteredRentVal, vat, tot)
                                        } else {
                                            val sub = round((enteredRentVal / (1.0 + rateRatio)) * 100.0) / 100.0
                                            val vat = round((enteredRentVal - sub) * 100.0) / 100.0
                                            Triple(sub, vat, enteredRentVal)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = colors.canvasBg,
                                            border = BorderStroke(1.dp, colors.border),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("tenant_vat_preview_box")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        tr("المبلغ قبل الضريبة", "Subtotal (Excl. VAT)"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.textMuted
                                                    )
                                                    Text(
                                                        Formatters.formatAmount(subtotalAmt, currencySymbol),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colors.textPrimary
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        if (lang == "en") "VAT ($formattedVatRate%)" else "الضريبة المضافة ($formattedVatRate%)",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.textMuted
                                                    )
                                                    Text(
                                                        Formatters.formatAmount(vatAmt, currencySymbol),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colors.primaryAccent
                                                    )
                                                }
                                                HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        tr("الإجمالي شامل الضريبة", "Total (Incl. VAT)"),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.textPrimary
                                                    )
                                                    Text(
                                                        Formatters.formatAmount(totalAmt, currencySymbol),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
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

                    // 11. Contract Fees & Security Deposit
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

                    // 12. Multi-Photo & Multi-File Documents (ID, Lease Copy, Commercial Registration if Company)
                    val totalDocsCount = idDocPaths.size + contractDocs.size +
                        if (tenantType == TenantType.COMPANY || commercialRegDocs.isNotEmpty()) commercialRegDocs.size else 0
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceSubtle.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(colors.primary, colors.primaryAccent)
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderCopy,
                                            contentDescription = null,
                                            tint = colors.onPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = tr("مستندات المستأجر والعقد", "Tenant & Contract Documents"),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = tr("أرشيف الهوية والعقود الموثقة والمرفقات", "IDs, verified lease copies & attachments"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                }
                                StatusPill(
                                    text = if (totalDocsCount > 0) {
                                        tr("$totalDocsCount مرفق", "$totalDocsCount Files")
                                    } else {
                                        tr("اختياري", "Optional")
                                    },
                                    containerColor = if (totalDocsCount > 0) colors.successBg else colors.surface,
                                    contentColor = if (totalDocsCount > 0) colors.successText else colors.textMuted,
                                    borderColor = if (totalDocsCount > 0) colors.successBorder else colors.border
                                )
                            }

                            MultiDocumentUploadCard(
                                title = tr("صور الهوية / الإقامة", "ID / Iqama Photos"),
                                subtitle = tr("الوجه الأمامي والخلفي للهوية الوطنية أو الإقامة", "Front & back of National ID or Iqama"),
                                badgeHint = tr("صور", "Images"),
                                icon = Icons.Rounded.Badge,
                                filePaths = idDocPaths,
                                addLabel = tr("إضافة صورة", "Add Photo"),
                                onAddClick = {
                                    idImagesPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onRemoveAt = { idx -> idDocPaths.removeAt(idx) },
                                testTag = "upload_tenant_id_button",
                                removeTagPrefix = "tenant_id_doc_remove"
                            )

                            MultiDocumentUploadCard(
                                title = tr("نسخ عقد الإيجار الموثق", "Signed Lease Copies"),
                                subtitle = tr("عقد إيجار موحد PDF أو صور الصفحات الموقعة", "Ejar PDF contract or signed page photos"),
                                badgeHint = tr("PDF / صور", "PDF / Img"),
                                icon = Icons.Rounded.Description,
                                filePaths = contractDocs.map { it.first },
                                addLabel = tr("إضافة ملف", "Add File"),
                                onAddClick = {
                                    contractDocsPicker.launch(arrayOf("application/pdf", "image/*"))
                                },
                                onRemoveAt = { idx -> contractDocs.removeAt(idx) },
                                testTag = "upload_tenant_contract_button",
                                removeTagPrefix = "tenant_contract_doc_remove"
                            )

                            AnimatedVisibility(visible = tenantType == TenantType.COMPANY || commercialRegDocs.isNotEmpty()) {
                                MultiDocumentUploadCard(
                                    title = tr("صورة أو ملف السجل التجاري", "Commercial Registration (CR)"),
                                    subtitle = tr("نسخة السجل التجاري أو خطاب التفويض الرسمي", "Company CR certificate or authorization"),
                                    badgeHint = tr("PDF / صور", "PDF / Img"),
                                    icon = Icons.Rounded.Business,
                                    filePaths = commercialRegDocs.map { it.first },
                                    addLabel = tr("إضافة السجل", "Add CR File"),
                                    onAddClick = {
                                        commercialRegDocsPicker.launch(arrayOf("application/pdf", "image/*"))
                                    },
                                    onRemoveAt = { idx -> commercialRegDocs.removeAt(idx) },
                                    testTag = "upload_tenant_commercial_reg_button",
                                    removeTagPrefix = "tenant_commercial_reg_remove"
                                )
                            }
                        }
                    }

                    // 13. Notes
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
                            val firstDueBeyondEnd = paymentCycle != PaymentCycle.CUSTOM &&
                                RiyadhDate.fromEpochMillis(firstDueDateMillis) > RiyadhDate.fromEpochMillis(leaseEndMillis)
                            if (fullName.isBlank() || primaryPhone.isBlank()) {
                                errorMsg = lLang(lang, "يرجى إدخال اسم المستأجر ورقم الجوال", "Please enter tenant name and phone number")
                            } else if (tenantType == TenantType.COMPANY &&
                                nationalIdNumber.isNotBlank() &&
                                !LeadAndTenantDedupHelper.isValidCommercialRegNumber(nationalIdNumber)
                            ) {
                                errorMsg = lLang(lang, "رقم السجل التجاري / الرقم الموحد يجب أن يكون 10 أرقام", "Commercial registration / unified number must be 10 digits")
                            } else if (leaseEndMillis <= leaseStartMillis) {
                                errorMsg = lLang(lang, "يجب أن يكون تاريخ نهاية العقد بعد تاريخ بداية العقد", "Lease end date must be after start date")
                            } else if (firstDueBeyondEnd) {
                                errorMsg = lLang(lang, "تاريخ استحقاق أول دفعة لا يمكن أن يتجاوز تاريخ نهاية العقد", "First payment due date cannot exceed lease end date")
                            } else if (paymentCycle != PaymentCycle.CUSTOM && rent <= 0.0) {
                                errorMsg = lLang(lang, "يرجى إدخال قيمة الإيجار", "Please enter the rent amount")
                            } else {
                                val effectiveVatRate = (vatRateText.trim().replace(',', '.').toDoubleOrNull()
                                    ?: (if (companyTaxRatePercent > 0.0) companyTaxRatePercent else 15.0))
                                    .coerceIn(0.0, 100.0)
                                val vatMultiplier = if (vatEnabled && vatAddOnTop && effectiveVatRate > 0.0) {
                                    1.0 + (effectiveVatRate / 100.0)
                                } else {
                                    1.0
                                }
                                val rawEffectiveRent = if (paymentCycle == PaymentCycle.CUSTOM && rent <= 0.0) {
                                    customDrafts.sumOf { it.amount }
                                } else {
                                    rent
                                }
                                val effectiveRent = if (vatMultiplier != 1.0) {
                                    round(rawEffectiveRent * vatMultiplier * 100.0) / 100.0
                                } else {
                                    rawEffectiveRent
                                }
                                val draftsToSave = if (paymentCycle == PaymentCycle.CUSTOM) {
                                    customDrafts.sortedBy { it.dueDateMillis }.map { d ->
                                        if (vatMultiplier != 1.0 && d.amount > 0.0) {
                                            d.copy(amount = round(d.amount * vatMultiplier * 100.0) / 100.0)
                                        } else {
                                            d
                                        }
                                    }
                                } else {
                                    emptyList()
                                }
                                val resolvedFirstDue = if (paymentCycle != PaymentCycle.CUSTOM) firstDueDateMillis else null
                                val brokerageVal = brokerageFeeText.toDoubleOrNull() ?: 0.0
                                val existingSortedCustom = existingCustomItems.sortedBy { it.dueDateMillis }
                                val customChanged = paymentCycle == PaymentCycle.CUSTOM && (
                                    draftsToSave.size != existingSortedCustom.size ||
                                        draftsToSave.zip(existingSortedCustom).any { (d, e) ->
                                            d.dueDateMillis != e.dueDateMillis ||
                                                abs(d.amount - e.amount) > 0.01 ||
                                                d.label.trim() != e.label.trim()
                                        }
                                    )
                                val resolvedUnitIds = selectedUnitIds.filterNotNull().distinct()
                                val primaryUnitId = resolvedUnitIds.firstOrNull()
                                val primaryPropertyId = primaryUnitId?.let { uid ->
                                    units.find { it.id == uid }?.propertyId
                                } ?: existing?.propertyId

                                val cleanedExtraPhones = extraPhones.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                                val cleanedIdPaths = idDocPaths.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                                val cleanedContractDocs = contractDocs.filter { it.first.isNotBlank() }.distinctBy { it.first }
                                val cleanedCommercialRegDocs = commercialRegDocs.filter { it.first.isNotBlank() }.distinctBy { it.first }
                                val cleanedResponsibles = responsiblePersons
                                    .map { draft ->
                                        val mergedPhones = LeadAndTenantDedupHelper.mergeExtraPhones(
                                            listOf(draft.phone) + draft.extraPhones
                                        )
                                        draft.copy(
                                            name = draft.name.trim(),
                                            phone = mergedPhones.firstOrNull().orEmpty(),
                                            extraPhones = mergedPhones.drop(1),
                                            notes = draft.notes.trim()
                                        )
                                    }
                                    .filter { it.name.isNotBlank() || it.phone.isNotBlank() || it.extraPhones.isNotEmpty() }

                                val scheduleChanged = existing == null ||
                                    leaseStartMillis != existing.leaseStartMillis ||
                                    leaseEndMillis != existing.leaseEndMillis ||
                                    paymentCycle != existing.cycleEnum ||
                                    abs(effectiveRent - existing.rentAmount) > 0.01 ||
                                    abs(brokerageVal - existing.brokerageFee) > 0.01 ||
                                    firstDueManuallyEdited ||
                                    customChanged

                                val vatModeToSave = if (vatEnabled) TenantVatMode.ENABLED else TenantVatMode.DISABLED
                                val vatRateToSave = if (vatEnabled && effectiveVatRate > 0.0) effectiveVatRate else null

                                val savedEntity = buildSavedTenantEntity(
                                    existing = existing,
                                    fullName = fullName.trim(),
                                    primaryPhone = primaryPhone.trim(),
                                    cleanedExtraPhones = cleanedExtraPhones,
                                    nationalIdNumber = nationalIdNumber.trim(),
                                    ejarContractNumber = ejarContractNumber.trim(),
                                    primaryUnitId = primaryUnitId,
                                    primaryPropertyId = primaryPropertyId,
                                    leaseStartMillis = leaseStartMillis,
                                    leaseEndMillis = leaseEndMillis,
                                    effectiveRent = effectiveRent,
                                    paymentCycle = paymentCycle,
                                    brokerageVal = brokerageVal,
                                    earlyCancelFee = earlyCancelFeeText.toDoubleOrNull() ?: 0.0,
                                    securityDeposit = securityDepositText.toDoubleOrNull() ?: 0.0,
                                    birthDateMillis = birthDateMillis,
                                    hasAc = hasAc,
                                    includesElectricity = includesElectricity,
                                    electricityMeterNumber = if (includesElectricity) "" else electricityMeterNumber.trim(),
                                    includesWater = includesWater,
                                    waterMeterNumber = if (includesWater) "" else waterMeterNumber.trim(),
                                    cleanedIdPaths = cleanedIdPaths,
                                    cleanedContractDocs = cleanedContractDocs,
                                    cleanedCommercialRegDocs = cleanedCommercialRegDocs,
                                    notes = notes.trim(),
                                    tenantType = tenantType,
                                    resolvedUnitIds = resolvedUnitIds,
                                    vatMode = vatModeToSave,
                                    vatRatePercent = vatRateToSave
                                )

                                when {
                                    onSaveFull != null -> onSaveFull(savedEntity, draftsToSave, scheduleChanged, resolvedFirstDue, cleanedResponsibles)
                                    onSaveWithFirstDue != null -> onSaveWithFirstDue(savedEntity, draftsToSave, scheduleChanged, resolvedFirstDue)
                                    else -> onSave(savedEntity, draftsToSave, scheduleChanged)
                                }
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

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    datePickerTarget?.let { target ->
        val rawLocalMillis = when {
            target == "START" -> leaseStartMillis
            target == "END" -> leaseEndMillis
            target == "FIRST_DUE" -> firstDueDateMillis
            target == "BIRTH" -> birthDateMillis ?: Calendar.getInstance().apply { add(Calendar.YEAR, -30) }.timeInMillis
            target.startsWith("CUSTOM_") -> {
                val idx = target.removePrefix("CUSTOM_").toIntOrNull() ?: 0
                customDrafts.getOrNull(idx)?.dueDateMillis ?: leaseStartMillis
            }
            else -> System.currentTimeMillis()
        }
        val pickerTitle = when {
            target == "START" -> tr("تاريخ بداية العقد", "Lease Start Date")
            target == "END" -> tr("تاريخ نهاية العقد", "Lease End Date")
            target == "FIRST_DUE" -> tr("تاريخ استحقاق أول دفعة", "First Payment Due Date")
            target == "BIRTH" -> tr("تاريخ الميلاد", "Date of Birth")
            else -> tr("تاريخ استحقاق الدفعة", "Payment Due Date")
        }
        EmeraldDatePickerDialog(
            title = pickerTitle,
            initialDateMillis = rawLocalMillis,
            minYear = if (target == "BIRTH") 1940 else 1990,
            maxYear = if (target == "BIRTH") 2030 else 2045,
            onDismiss = { datePickerTarget = null },
            onConfirm = { pickedMillis ->
                when {
                    target == "START" -> {
                        leaseStartMillis = pickedMillis
                        if (!firstDueManuallyEdited) {
                            firstDueDateMillis = pickedMillis
                        }
                        if (!customDatesManuallyEdited && existingCustomItems.isEmpty() && customDrafts.size == 1) {
                            customDrafts[0] = customDrafts[0].copy(dueDateMillis = pickedMillis)
                        }
                        if (durationPreset != LeaseDurationPreset.CUSTOM) {
                            leaseEndMillis = addMonthsToTenantFormMillis(pickedMillis, durationPreset.months)
                        } else if (leaseEndMillis <= pickedMillis) {
                            leaseEndMillis = addMonthsToTenantFormMillis(pickedMillis, 12)
                        }
                        errorMsg = null
                    }
                    target == "END" -> {
                        leaseEndMillis = pickedMillis
                        durationPreset = LeaseDurationPreset.CUSTOM
                        errorMsg = null
                    }
                    target == "FIRST_DUE" -> {
                        firstDueDateMillis = pickedMillis
                        firstDueManuallyEdited = true
                        errorMsg = null
                    }
                    target == "BIRTH" -> birthDateMillis = pickedMillis
                    target.startsWith("CUSTOM_") -> {
                        val idx = target.removePrefix("CUSTOM_").toIntOrNull()
                        if (idx != null && idx in customDrafts.indices) {
                            customDrafts[idx] = customDrafts[idx].copy(dueDateMillis = pickedMillis)
                            customDatesManuallyEdited = true
                        }
                    }
                }
                datePickerTarget = null
            }
        )
    }
}

@Composable
private fun TenantFormToggleRow(
    icon: ImageVector,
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
private fun MultiDocumentUploadCard(
    title: String,
    subtitle: String,
    badgeHint: String,
    icon: ImageVector,
    filePaths: List<String>,
    addLabel: String,
    onAddClick: () -> Unit,
    onRemoveAt: (Int) -> Unit,
    testTag: String,
    removeTagPrefix: String
) {
    val colors = AppColors.current
    val hasFiles = filePaths.isNotEmpty()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(
            width = if (hasFiles) 1.3.dp else 1.dp,
            color = if (hasFiles) colors.primaryAccent.copy(alpha = 0.45f) else colors.border
        ),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (hasFiles) colors.successBg else colors.primaryAccent.copy(alpha = 0.11f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (hasFiles) colors.successText else colors.primaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            StatusPill(
                                text = if (hasFiles) "${filePaths.size}" else badgeHint,
                                containerColor = if (hasFiles) colors.successBg else colors.surfaceSubtle,
                                contentColor = if (hasFiles) colors.successText else colors.textMuted
                            )
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.primaryAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onAddClick)
                        .minimumInteractiveComponentSize()
                        .testTag(testTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = addLabel,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = addLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryAccent
                        )
                    }
                }
            }

            if (filePaths.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.border.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .clickable(onClick = onAddClick)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            tint = colors.primaryAccent.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tr("لم يتم إرفاق أي ملف بعد — اضغط للإضافة", "No files attached yet — tap to upload"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    filePaths.forEachIndexed { idx, path ->
                        val file = remember(path) { File(path) }
                        val displayName = file.name.ifBlank { "#${idx + 1}" }
                        val ext = displayName.substringAfterLast('.', "").lowercase()
                        val isPdf = ext == "pdf"
                        val isImage = ext in setOf("jpg", "jpeg", "png", "webp", "heic", "gif", "bmp")

                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(
                                            when {
                                                isPdf -> colors.errorContainer
                                                else -> colors.primaryAccent.copy(alpha = 0.12f)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isImage && (file.exists() || path.startsWith("content://"))) {
                                        val ctx = LocalContext.current
                                        val resolvedThumb = com.example.ui.components.rememberDisplayImageModel(
                                            path = path,
                                            preferThumbnail = true
                                        )
                                        val thumbModel = remember(resolvedThumb, file, path, ctx) {
                                            val data: Any = resolvedThumb ?: if (path.startsWith("content://")) {
                                                Uri.parse(path)
                                            } else {
                                                file
                                            }
                                            coil.request.ImageRequest.Builder(ctx)
                                                .data(data)
                                                .size(120, 120)
                                                .crossfade(false)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = thumbModel,
                                            contentDescription = displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.InsertDriveFile,
                                            contentDescription = null,
                                            tint = if (isPdf) colors.error else colors.primaryAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            isPdf -> "PDF • #${idx + 1}"
                                            isImage -> tr("صورة مرفقة • #${idx + 1}", "Image • #${idx + 1}")
                                            else -> tr("مستند • #${idx + 1}", "Document • #${idx + 1}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveAt(idx) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("${removeTagPrefix}_$idx")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(colors.errorContainer.copy(alpha = 0.75f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = tr("إزالة", "Remove"),
                                            tint = colors.error,
                                            modifier = Modifier.size(15.dp)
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

private data class TenantFormDefaults(
    val tenantType: TenantType,
    val fullName: String,
    val primaryPhone: String,
    val extraPhones: List<String>,
    val nationalIdNumber: String,
    val ejarContractNumber: String,
    val selectedUnitIds: List<Long?>,
    val leaseStartMillis: Long,
    val leaseEndMillis: Long,
    val firstDueDateMillis: Long,
    val firstDueManuallyEdited: Boolean,
    val customDatesManuallyEdited: Boolean,
    val durationPreset: LeaseDurationPreset,
    val hasAc: Boolean,
    val includesElectricity: Boolean,
    val electricityMeterNumber: String,
    val includesWater: Boolean,
    val waterMeterNumber: String,
    val rentAmountText: String,
    val paymentCycle: PaymentCycle,
    val vatEnabled: Boolean,
    val vatRateText: String,
    val brokerageFeeText: String,
    val earlyCancelFeeText: String,
    val securityDepositText: String,
    val birthDateMillis: Long?,
    val idDocPaths: List<String>,
    val contractDocs: List<Pair<String, String>>,
    val commercialRegDocs: List<Pair<String, String>>,
    val notes: String,
    val customDrafts: List<CustomScheduleDraft>
)

private fun resolveTenantFormDefaults(
    existing: TenantEntity?,
    preselectedUnitId: Long?,
    availableUnits: List<UnitEntity>,
    existingCustomItems: List<CustomScheduleItemEntity>,
    existingFirstDueDateMillis: Long?,
    defaultFirstInstallmentLabel: String,
    companyTaxRatePercent: Double = 0.0
): TenantFormDefaults {
    val selectedUnits: List<Long?> = if (existing != null && existing.allUnitIds.isNotEmpty()) {
        existing.allUnitIds
    } else {
        listOf(preselectedUnitId)
    }
    val firstUnitId = selectedUnits.firstOrNull()
    val initialUnit = availableUnits.find { it.id == firstUnitId }
    val defaultStart = if (existing != null) existing.leaseStartMillis else System.currentTimeMillis()
    val defaultEnd = if (existing != null) existing.leaseEndMillis else addMonthsToTenantFormMillis(defaultStart, 12)
    val initialRent = if (existing != null) {
        existing.rentAmount
    } else if (initialUnit != null) {
        initialUnit.rentAmount
    } else {
        null
    }
    val customList = if (existingCustomItems.isNotEmpty()) {
        existingCustomItems.sortedBy { it.dueDateMillis }.map {
            CustomScheduleDraft(it.id, it.dueDateMillis, it.amount, it.label)
        }
    } else {
        listOf(CustomScheduleDraft(dueDateMillis = defaultStart, amount = 0.0, label = defaultFirstInstallmentLabel))
    }
    val firstDueEdited = existingFirstDueDateMillis != null &&
        existing != null &&
        RiyadhDate.fromEpochMillis(existingFirstDueDateMillis) != RiyadhDate.fromEpochMillis(existing.leaseStartMillis)

    val initialVatEnabled = existing?.isVatEnabled ?: false
    val initialVatRate = existing?.customVatRatePercent
        ?: companyTaxRatePercent.takeIf { it > 0.0 }
        ?: 15.0
    val initialVatRateText = if (initialVatRate % 1.0 == 0.0) {
        initialVatRate.toInt().toString()
    } else {
        initialVatRate.toString()
    }

    return TenantFormDefaults(
        tenantType = if (existing != null) existing.tenantTypeEnum else TenantType.INDIVIDUAL,
        fullName = if (existing != null) existing.fullName else "",
        primaryPhone = if (existing != null) existing.primaryPhone else "",
        extraPhones = if (existing != null) existing.extraPhones else emptyList(),
        nationalIdNumber = if (existing != null) existing.nationalIdNumber else "",
        ejarContractNumber = if (existing != null) existing.ejarContractNumber else "",
        selectedUnitIds = selectedUnits,
        leaseStartMillis = defaultStart,
        leaseEndMillis = defaultEnd,
        firstDueDateMillis = existingFirstDueDateMillis ?: defaultStart,
        firstDueManuallyEdited = firstDueEdited,
        customDatesManuallyEdited = existing != null && existingCustomItems.isNotEmpty(),
        durationPreset = if (existing == null) LeaseDurationPreset.ONE_YEAR else detectTenantDurationPreset(defaultStart, defaultEnd),
        hasAc = if (existing != null) existing.hasAc else false,
        includesElectricity = if (existing != null) existing.includesElectricity else false,
        electricityMeterNumber = if (existing != null) existing.electricityMeterNumber else "",
        includesWater = if (existing != null) existing.includesWater else false,
        waterMeterNumber = if (existing != null) existing.waterMeterNumber else "",
        rentAmountText = formatInitialMoneyText(initialRent),
        paymentCycle = if (existing != null) existing.cycleEnum else PaymentCycle.MONTHLY,
        vatEnabled = initialVatEnabled,
        vatRateText = initialVatRateText,
        brokerageFeeText = formatInitialMoneyText(if (existing != null) existing.brokerageFee else null),
        earlyCancelFeeText = formatInitialMoneyText(if (existing != null) existing.earlyCancellationFee else null),
        securityDepositText = formatInitialMoneyText(if (existing != null) existing.securityDeposit else null),
        birthDateMillis = if (existing != null) existing.birthDateMillis else null,
        idDocPaths = if (existing != null) existing.allIdDocumentPaths else emptyList(),
        contractDocs = if (existing != null) existing.allContractDocuments else emptyList(),
        commercialRegDocs = if (existing != null) existing.commercialRegistrationDocuments else emptyList(),
        notes = if (existing != null) existing.notes else "",
        customDrafts = customList
    )
}

private fun formatInitialMoneyText(amount: Double?): String {
    if (amount == null || amount <= 0.0) return ""
    return amount.toInt().toString()
}

private fun buildSavedTenantEntity(
    existing: TenantEntity?,
    fullName: String,
    primaryPhone: String,
    cleanedExtraPhones: List<String>,
    nationalIdNumber: String,
    ejarContractNumber: String,
    primaryUnitId: Long?,
    primaryPropertyId: Long?,
    leaseStartMillis: Long,
    leaseEndMillis: Long,
    effectiveRent: Double,
    paymentCycle: PaymentCycle,
    brokerageVal: Double,
    earlyCancelFee: Double,
    securityDeposit: Double,
    birthDateMillis: Long?,
    hasAc: Boolean,
    includesElectricity: Boolean,
    electricityMeterNumber: String,
    includesWater: Boolean,
    waterMeterNumber: String,
    cleanedIdPaths: List<String>,
    cleanedContractDocs: List<Pair<String, String>>,
    cleanedCommercialRegDocs: List<Pair<String, String>>,
    notes: String,
    tenantType: TenantType,
    resolvedUnitIds: List<Long>,
    vatMode: TenantVatMode,
    vatRatePercent: Double?
): TenantEntity {
    val firstContractDoc = cleanedContractDocs.firstOrNull()
    val nowMillis = System.currentTimeMillis()
    return TenantEntity(
        id = if (existing != null) existing.id else 0L,
        fullName = fullName,
        primaryPhone = primaryPhone,
        secondaryPhone = cleanedExtraPhones.firstOrNull().orEmpty(),
        nationalIdNumber = nationalIdNumber,
        ejarContractNumber = ejarContractNumber,
        unitId = primaryUnitId,
        propertyId = primaryPropertyId,
        leaseStartMillis = leaseStartMillis,
        leaseEndMillis = leaseEndMillis,
        rentAmount = effectiveRent,
        paymentCycle = paymentCycle.name,
        brokerageFee = brokerageVal,
        earlyCancellationFee = earlyCancelFee,
        securityDeposit = securityDeposit,
        birthDateMillis = birthDateMillis,
        hasAc = hasAc,
        includesElectricity = includesElectricity,
        electricityMeterNumber = electricityMeterNumber,
        includesWater = includesWater,
        waterMeterNumber = waterMeterNumber,
        idDocumentPath = cleanedIdPaths.firstOrNull().orEmpty(),
        contractDocumentPath = if (firstContractDoc != null) firstContractDoc.first else "",
        contractDocumentMime = if (firstContractDoc != null) firstContractDoc.second else "",
        isActive = if (existing != null) existing.isActive else true,
        notes = notes,
        evictionReason = if (existing != null) existing.evictionReason else "",
        evictedAtMillis = if (existing != null) existing.evictedAtMillis else null,
        extraDocumentsJoined = if (existing != null) existing.extraDocumentsJoined else "",
        createdAt = if (existing != null) existing.createdAt else nowMillis,
        sourceSystem = if (existing != null) existing.sourceSystem else "",
        sourceListId = if (existing != null) existing.sourceListId else "",
        sourceTaskId = if (existing != null) existing.sourceTaskId else "",
        sourceKey = if (existing != null) existing.sourceKey else null,
        sourceContentHash = if (existing != null) existing.sourceContentHash else "",
        lastSyncedAtMillis = if (existing != null) existing.lastSyncedAtMillis else null,
        isManuallyEdited = if (existing != null) existing.isManuallyEdited else false,
        tenantType = tenantType.name,
        additionalPhonesJoined = LeadAndTenantDedupHelper.encodeExtraPhones(cleanedExtraPhones),
        linkedUnitIdsJoined = TenantEntity.encodeLinkedUnitIds(
            unitIds = resolvedUnitIds,
            vatMode = vatMode,
            vatRatePercent = vatRatePercent
        ),
        idDocumentPathsJoined = DelimitedPathCodec.encodePaths(cleanedIdPaths),
        contractDocumentPathsJoined = DelimitedPathCodec.encodePathMimePairs(cleanedContractDocs),
        commercialRegistrationPathsJoined = DelimitedPathCodec.encodePathMimePairs(cleanedCommercialRegDocs)
    )
}

