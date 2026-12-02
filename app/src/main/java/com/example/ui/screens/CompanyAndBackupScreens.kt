package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneForwarded
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.AvailableCountries
import com.example.data.local.AvailableCurrencies
import com.example.data.local.CompanySettings
import com.example.migration.mstodo.MsToDoImportCoordinator
import com.example.ui.BackupProgressState
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldSwitchColors
import com.example.localization.lLang
import com.example.localization.localizedName
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import java.io.File
import kotlin.math.roundToInt

@Composable
fun CompanyInfoScreen(
    settings: CompanySettings,
    onSaveCompanyInfo: (
        officeName: String,
        ownerName: String,
        companyPhone: String,
        companyEmail: String,
        companyAddress: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String,
        crNumber: String,
        vatNumber: String,
        taxRatePercent: Double,
        receiptFooterNote: String
    ) -> Unit,
    onSaveLeadRoutingSettings: (leadRecipientPhone: String, leadGroupLink: String) -> Unit,
    onSaveReceiptAndReportPrefs: (
        receiptTemplateStyle: String,
        receiptShowLogo: Boolean,
        receiptShowTaxInfo: Boolean,
        receiptShowTenantPhone: Boolean,
        receiptShowUnitDetails: Boolean,
        receiptShowNotes: Boolean,
        reportShowSummaryCards: Boolean,
        reportShowExpensesSection: Boolean,
        reportShowContractsSection: Boolean
    ) -> Unit,
    onUploadLogo: (Uri) -> Unit,
    onRemoveLogo: () -> Unit,
    isRouteActive: Boolean = true,
    onSaveFullReceiptCustomization: ((CompanySettings) -> Unit)? = null,
    onRestoreDefaultReceiptSettings: (() -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    var officeName by remember(settings.officeName) { mutableStateOf(settings.officeName) }
    var ownerName by remember(settings.ownerName) { mutableStateOf(settings.ownerName) }
    var phone by remember(settings.companyPhone) { mutableStateOf(settings.companyPhone) }
    var email by remember(settings.companyEmail) { mutableStateOf(settings.companyEmail) }
    var address by remember(settings.companyAddress) { mutableStateOf(settings.companyAddress) }
    var crNumber by remember(settings.crNumber) { mutableStateOf(settings.crNumber) }
    var vatNumber by remember(settings.vatNumber) { mutableStateOf(settings.vatNumber) }
    var taxRateText by remember(settings.taxRatePercent) {
        mutableStateOf(
            if (settings.taxRatePercent <= 0.0) "0"
            else settings.taxRatePercent.toString().removeSuffix(".0")
        )
    }
    var footerNote by remember(settings.receiptFooterNote) { mutableStateOf(settings.receiptFooterNote) }
    var leadRecipientPhone by remember(settings.leadRecipientPhone) { mutableStateOf(settings.leadRecipientPhone) }
    var leadGroupLink by remember(settings.leadGroupLink) { mutableStateOf(settings.leadGroupLink) }
    var selectedCountry by remember(settings.countryCode) {
        mutableStateOf(AvailableCountries.find { it.code == settings.countryCode } ?: AvailableCountries.first())
    }
    var selectedCurrency by remember(settings.currencyCode) {
        mutableStateOf(AvailableCurrencies.find { it.code == settings.currencyCode } ?: AvailableCurrencies.first())
    }

    val listState = rememberLazyListState()
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive

    val officeFocus = remember { FocusRequester() }
    val ownerFocus = remember { FocusRequester() }
    val phoneFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    val addressFocus = remember { FocusRequester() }
    val crFocus = remember { FocusRequester() }
    val vatFocus = remember { FocusRequester() }
    val taxRateFocus = remember { FocusRequester() }
    val footerFocus = remember { FocusRequester() }
    val leadPhoneFocus = remember { FocusRequester() }
    val leadGroupFocus = remember { FocusRequester() }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadLogo(uri)
    }

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(tr("الهوية البصرية والشعار", "Visual Identity & Logo"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.12f))
                                .clickable {
                                    logoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val logoContext = androidx.compose.ui.platform.LocalContext.current
                            val logoModel = remember(settings.logoPath) {
                                com.example.storage.FileOptimizationEngine.resolveDisplayImageModel(
                                    logoContext,
                                    settings.logoPath,
                                    preferThumbnail = false
                                )
                            }
                            if (logoModel != null) {
                                AsyncImage(
                                    model = coil.request.ImageRequest.Builder(logoContext)
                                        .data(logoModel)
                                        .size(256, 256)
                                        .crossfade(false)
                                        .build(),
                                    contentDescription = tr("شعار الشركة", "Company Logo"),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.Image, contentDescription = tr("شعار الشركة", "Company Logo"), tint = colors.primaryAccent, modifier = Modifier.size(34.dp))
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(tr("شعار الشركة / المكتب", "Company / Office Logo"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text(tr("يظهر في رأس السندات والتقارير المالية المطبوعة.", "Displayed at the top of printed receipts and financial reports."), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        logoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.primaryAccent),
                                    modifier = Modifier.testTag("upload_company_logo_button")
                                ) {
                                    Icon(Icons.Rounded.Upload, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(tr("رفع الشعار", "Upload Logo"), color = colors.primaryAccent, style = MaterialTheme.typography.labelLarge)
                                }
                                if (settings.logoPath.isNotBlank()) {
                                    TextButton(onClick = onRemoveLogo) {
                                        Text(tr("إزالة", "Remove"), color = colors.error)
                                    }
                                }
                            }
                        }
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
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("البيانات الرسمية والتواصل", "Official Details & Contact"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

                    EmeraldTextField(
                        value = officeName,
                        onValueChange = { officeName = it },
                        label = tr("اسم المكتب / الشركة", "Office / Company Name"),
                        required = true,
                        leadingIcon = Icons.Rounded.Business,
                        imeAction = ImeAction.Next,
                        focusRequester = officeFocus,
                        nextFocusRequester = ownerFocus,
                        testTag = "company_office_name_input"
                    )

                    EmeraldTextField(
                        value = ownerName,
                        onValueChange = { ownerName = it },
                        label = tr("اسم المالك / المدير المسؤول", "Owner / Manager Name"),
                        leadingIcon = Icons.Rounded.Person,
                        imeAction = ImeAction.Next,
                        focusRequester = ownerFocus,
                        nextFocusRequester = phoneFocus,
                        testTag = "company_owner_name_input"
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = tr("رقم الهاتف", "Phone Number"),
                            placeholder = "05XXXXXXXX",
                            keyboardType = KeyboardType.Phone,
                            leadingIcon = Icons.Rounded.Phone,
                            imeAction = ImeAction.Next,
                            focusRequester = phoneFocus,
                            nextFocusRequester = emailFocus,
                            modifier = Modifier.weight(1f)
                        )
                        EmeraldTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = tr("البريد الإلكتروني", "Email Address"),
                            placeholder = "info@company.com",
                            keyboardType = KeyboardType.Email,
                            leadingIcon = Icons.Rounded.Email,
                            imeAction = ImeAction.Next,
                            focusRequester = emailFocus,
                            nextFocusRequester = addressFocus,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    EmeraldTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = tr("عنوان المكتب / المدينة", "Office Address / City"),
                        placeholder = tr("الرياض - طريق الملك فهد", "Riyadh - King Fahd Rd"),
                        leadingIcon = Icons.Rounded.LocationOn,
                        imeAction = ImeAction.Next,
                        focusRequester = addressFocus,
                        nextFocusRequester = crFocus
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldDropdownSelector(
                            label = tr("البلد", "Country"),
                            selectedText = selectedCountry.localizedName(lang),
                            options = AvailableCountries,
                            optionLabel = { it.localizedName(lang) },
                            onSelect = { selectedCountry = it },
                            leadingIcon = Icons.Rounded.Public,
                            modifier = Modifier.weight(1f)
                        )
                        EmeraldDropdownSelector(
                            label = tr("العملة", "Currency"),
                            selectedText = if (selectedCurrency.code == settings.currencyCode && settings.currencySymbol.isNotBlank()) {
                                settings.currencySymbol
                            } else {
                                selectedCurrency.symbol
                            },
                            options = AvailableCurrencies,
                            optionLabel = { "${it.localizedName(lang)} (${it.symbol})" },
                            onSelect = { selectedCurrency = it },
                            leadingIcon = Icons.Rounded.CurrencyExchange,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldTextField(
                            value = crNumber,
                            onValueChange = { crNumber = it },
                            label = tr("رقم السجل التجاري (CR)", "Commercial Reg. (CR)"),
                            placeholder = "1010XXXXXX",
                            keyboardType = KeyboardType.Number,
                            leadingIcon = Icons.Rounded.Numbers,
                            imeAction = ImeAction.Next,
                            focusRequester = crFocus,
                            nextFocusRequester = vatFocus,
                            modifier = Modifier.weight(1f)
                        )
                        EmeraldTextField(
                            value = vatNumber,
                            onValueChange = { vatNumber = it },
                            label = tr("الرقم الضريبي (VAT)", "Tax / VAT Number"),
                            placeholder = "300XXXXXXX00003",
                            keyboardType = KeyboardType.Number,
                            leadingIcon = Icons.Rounded.Receipt,
                            imeAction = ImeAction.Next,
                            focusRequester = vatFocus,
                            nextFocusRequester = taxRateFocus,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    EmeraldTextField(
                        value = taxRateText,
                        onValueChange = { taxRateText = it },
                        label = tr("نسبة ضريبة القيمة المضافة (%) — الافتراضي 0%", "VAT Tax Rate (%) — Default 0%"),
                        placeholder = "0",
                        keyboardType = KeyboardType.Decimal,
                        leadingIcon = Icons.Rounded.Percent,
                        imeAction = ImeAction.Next,
                        focusRequester = taxRateFocus,
                        nextFocusRequester = footerFocus
                    )

                    EmeraldTextField(
                        value = footerNote,
                        onValueChange = { footerNote = it },
                        label = tr("ملاحظة تذييل السندات والمطبوعات", "Receipt & Print Footer Note"),
                        leadingIcon = Icons.Rounded.Description,
                        imeAction = ImeAction.Done,
                        focusRequester = footerFocus,
                        testTag = "company_footer_note_input"
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val effectiveSymbol = if (selectedCurrency.code == settings.currencyCode && settings.currencySymbol.isNotBlank()) {
                                settings.currencySymbol
                            } else {
                                selectedCurrency.symbol
                            }
                            onSaveCompanyInfo(
                                officeName.ifBlank { "Aqar Plus | عقار بلس" },
                                ownerName,
                                phone,
                                email,
                                address,
                                selectedCountry.code,
                                selectedCurrency.code,
                                effectiveSymbol,
                                crNumber,
                                vatNumber,
                                taxRateText.trim().replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0,
                                footerNote
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_company_info_button")
                    ) {
                        Text(tr("حفظ معلومات الشركة", "Save Company Info"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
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
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PhoneForwarded, contentDescription = null, tint = colors.primaryAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(tr("مستلم بيانات المهتمين والتسويق", "Marketing & Lead Recipient"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text(tr("تخصيص رقم المالك ورابط جروب واتساب لإرسال بيانات المهتمين", "Configure owner number and WhatsApp group link for lead routing"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    EmeraldTextField(
                        value = leadRecipientPhone,
                        onValueChange = { leadRecipientPhone = it },
                        label = tr("رقم المالك / المستلم (واتساب)", "Owner / Recipient Phone (WhatsApp)"),
                        placeholder = tr("05XXXXXXXX أو 9665XXXXXXXX", "05XXXXXXXX or +9665XXXXXXXX"),
                        keyboardType = KeyboardType.Phone,
                        leadingIcon = Icons.Rounded.PhoneForwarded,
                        imeAction = ImeAction.Next,
                        focusRequester = leadPhoneFocus,
                        nextFocusRequester = leadGroupFocus,
                        testTag = "company_lead_recipient_phone"
                    )

                    EmeraldTextField(
                        value = leadGroupLink,
                        onValueChange = { leadGroupLink = it },
                        label = tr("رابط جروب العقارات / واتساب", "Properties / WhatsApp Group Link"),
                        placeholder = "https://chat.whatsapp.com/...",
                        keyboardType = KeyboardType.Uri,
                        leadingIcon = Icons.Rounded.Group,
                        imeAction = ImeAction.Done,
                        focusRequester = leadGroupFocus,
                        testTag = "company_lead_group_link"
                    )

                    Button(
                        onClick = { onSaveLeadRoutingSettings(leadRecipientPhone.trim(), leadGroupLink.trim()) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_lead_routing_button")
                    ) {
                        Text(tr("حفظ رقم المستلم ورابط الجروب", "Save Lead Routing Settings"), color = colors.onPrimary)
                    }
                }
            }
        }

        item {
            var expandReceiptStudio by remember { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expandReceiptStudio = !expandReceiptStudio }
                            .testTag("company_receipt_studio_card"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Receipt, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(tr("تخصيص الإيصال والتقارير", "Receipt & Report Customization"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(tr("قوالب الإيصالات، لغة المستندات، QR والتذييل", "Receipt templates, document language, QR & footer"), style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                            }
                        }
                        Text(
                            text = if (expandReceiptStudio) tr("إخفاء", "Hide") else tr("تخصيص", "Customize"),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = expandReceiptStudio) {
                        ReceiptAndReportCustomizationCard(
                            settings = settings,
                            onSaveReceiptAndReportPrefs = onSaveReceiptAndReportPrefs,
                            onSaveFullCustomization = onSaveFullReceiptCustomization,
                            onRestoreDefaults = onRestoreDefaultReceiptSettings
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
    }
}

@Composable
fun BackupScreen(
    uiState: MainUiState,
    onExportBackupToUri: (Uri) -> Unit,
    onShareBackupToGoogleDrive: () -> Unit,
    onRestoreBackupFromUri: (Uri) -> Unit,
    msToDoCoordinator: MsToDoImportCoordinator? = null,
    isRouteActive: Boolean = true,
    pendingLegacyRestore: com.example.utils.BackupRestoreInspection? = null,
    onConfirmLegacyRestore: () -> Unit = {},
    onCancelLegacyRestore: () -> Unit = {},
    backupSizeEstimate: com.example.utils.BackupSizeEstimate? = null,
    onRefreshBackupEstimate: () -> Unit = {},
    onExportBackupWithPassphrase: ((Uri, String?) -> Unit)? = null,
    onShareBackupWithPassphrase: ((String?) -> Unit)? = null,
    pendingEncryptedRestorePrompt: Boolean = false,
    onSubmitEncryptedRestorePassphrase: (String) -> Unit = {},
    onCancelEncryptedRestore: () -> Unit = {},
    backupProgress: BackupProgressState = BackupProgressState(),
    backupErrorMessage: String? = null,
    onDismissBackupError: () -> Unit = {}
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val settings = uiState.settings
    val listState = rememberLazyListState()
    var showMsToDoSheet by remember { mutableStateOf(false) }
    var encryptBackupEnabled by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var passphraseError by remember { mutableStateOf<String?>(null) }
    var restorePassphraseInput by remember { mutableStateOf("") }
    val isBackupBusy = backupProgress.isActive || uiState.isExporting

    androidx.compose.runtime.LaunchedEffect(isRouteActive, uiState.properties.size, uiState.tenants.size, uiState.payments.size) {
        if (isRouteActive && !isBackupBusy) {
            onRefreshBackupEstimate()
        }
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && !isBackupBusy) {
            val pass = exportPassphrase.takeIf { encryptBackupEnabled && it.isNotBlank() }
            if (onExportBackupWithPassphrase != null) {
                onExportBackupWithPassphrase(uri, pass)
            } else {
                onExportBackupToUri(uri)
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && !isBackupBusy) onRestoreBackupFromUri(uri)
    }

    fun validateAndLaunchDeviceBackup(baseName: String) {
        if (isBackupBusy) return
        if (encryptBackupEnabled && exportPassphrase.trim().length < 4) {
            passphraseError = lLang(lang, "أدخل كلمة مرور من 4 أحرف على الأقل للتشفير", "Enter at least 4 characters for encryption passphrase")
            return
        }
        passphraseError = null
        val ext = if (encryptBackupEnabled) "aqarenc" else "zip"
        createBackupLauncher.launch("${baseName}.$ext")
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!backupErrorMessage.isNullOrBlank() && !backupProgress.isActive) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.error.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tr("تعذر إتمام العملية", "Operation Failed"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.error
                            )
                            Text(
                                text = backupErrorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                modifier = Modifier.testTag("backup_error_message_text")
                            )
                        }
                        IconButton(
                            onClick = onDismissBackupError,
                            modifier = Modifier.testTag("dismiss_backup_error_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = tr("إغلاق التنبيه", "Dismiss error"),
                                tint = colors.textMuted
                            )
                        }
                    }
                }
            }
        }
        // Backup Status Summary
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = colors.primaryAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("حالة النسخة الاحتياطية", "Backup Status"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        }
                        if (uiState.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.primaryAccent, strokeWidth = 2.dp)
                        }
                    }

                    Text(
                        text = if (settings.lastBackupMillis > 0L)
                            tr("آخر نسخة احتياطية: ", "Last backup: ") + Formatters.formatDate(settings.lastBackupMillis)
                        else
                            tr("لم يتم إنشاء نسخة احتياطية بعد. يُنصح بحفظ نسخة دورية لتأمين بياناتك.", "No backup created yet. Periodic backups are recommended to safeguard your data."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(lLang(lang, "${uiState.properties.size} عقارات", "${uiState.properties.size} properties"), colors.surfaceSubtle, colors.textPrimary)
                        StatusPill(lLang(lang, "${uiState.tenants.size} مستأجرين", "${uiState.tenants.size} tenants"), colors.surfaceSubtle, colors.textPrimary)
                        StatusPill(lLang(lang, "${uiState.payments.size} سندات", "${uiState.payments.size} receipts"), colors.surfaceSubtle, colors.textPrimary)
                        StatusPill(lLang(lang, "${uiState.expenses.size} مصاريف", "${uiState.expenses.size} expenses"), colors.surfaceSubtle, colors.textPrimary)
                    }
                }
            }
        }

        // Pre-Backup Size Estimate & Encryption Protection
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backup_size_estimate_card")
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tr("تقدير الحجم الذكي والتشفير", "Smart Size Estimate & AES-256 Protection"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                tr("ضغط متعدد المستويات + إزالة التكرارات + استبعاد الكاش والمصغرات", "Multi-level compression + SHA-256 dedup + cache exclusion"),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                        IconButton(
                            onClick = onRefreshBackupEstimate,
                            enabled = !isBackupBusy,
                            modifier = Modifier.testTag("backup_refresh_estimate_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = tr("تحديث التقدير", "Refresh estimate"), tint = colors.primaryAccent)
                        }
                    }

                    if (backupSizeEstimate != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(tr("الحجم الأصلي", "Original Size"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Text(Formatters.formatFileSize(backupSizeEstimate.totalOriginalBytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.primaryAccent.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(tr("المتوقع بعد الضغط", "Est. Compressed"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Text(
                                        "${Formatters.formatFileSize(backupSizeEstimate.estimatedTotalArchiveBytes)} (-${String.format(java.util.Locale.US, "%.0f", backupSizeEstimate.estimatedSavingsPercent)}%)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (backupSizeEstimate.duplicateFilesCount > 0) {
                                tr(
                                    "المرفقات: ${backupSizeEstimate.uniqueFilesCount} فريد (تم منع تكرار ${backupSizeEstimate.duplicateFilesCount} ملف وتوفير ${Formatters.formatFileSize(backupSizeEstimate.duplicateSavedBytes)})",
                                    "Media: ${backupSizeEstimate.uniqueFilesCount} unique (${backupSizeEstimate.duplicateFilesCount} duplicates deduped, saved ${Formatters.formatFileSize(backupSizeEstimate.duplicateSavedBytes)})"
                                )
                            } else {
                                tr(
                                    "السجلات: ${backupSizeEstimate.totalRecordsCount} • المرفقات: ${backupSizeEstimate.uniqueFilesCount}",
                                    "Records: ${backupSizeEstimate.totalRecordsCount} • Attached files: ${backupSizeEstimate.uniqueFilesCount}"
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("تشفير النسخة الاحتياطية (AES-256-GCM)", "Encrypt Backup Archive (AES-256-GCM)"), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                            Text(tr("يُضغط الملف أولاً ثم يُشفّر بكلمة مرورك دون حفظها داخله", "Compressed first, then encrypted; key is never stored inside"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        }
                        androidx.compose.material3.Switch(
                            checked = encryptBackupEnabled,
                            enabled = !isBackupBusy,
                            onCheckedChange = {
                                encryptBackupEnabled = it
                                if (!it) passphraseError = null
                            },
                            colors = emeraldSwitchColors(),
                            modifier = Modifier.testTag("backup_encrypt_switch")
                        )
                    }

                    if (encryptBackupEnabled) {
                        EmeraldTextField(
                            value = exportPassphrase,
                            onValueChange = {
                                exportPassphrase = it
                                passphraseError = null
                            },
                            label = tr("كلمة مرور التشفير", "Encryption Passphrase"),
                            placeholder = tr("أدخل كلمة مرور قوية...", "Enter a strong passphrase..."),
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                            testTag = "backup_encrypt_passphrase_input"
                        )
                        if (passphraseError != null) {
                            Text(passphraseError!!, style = MaterialTheme.typography.labelMedium, color = colors.error)
                        }
                    }
                }
            }
        }

        // Local Device Backup
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Smartphone, contentDescription = null, tint = colors.primaryAccent)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(tr("النسخ الاحتياطي على الجهاز", "Device Local Backup"), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text(tr("حفظ أرشيف ZIP شامل للبيانات والصور والمستندات والخطوط في ذاكرة الهاتف", "Save a complete compressed archive with all data, images, documents, and fonts"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    Button(
                        onClick = {
                            validateAndLaunchDeviceBackup("AqarPlus_Backup_${Formatters.formatFileTimestamp()}")
                        },
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("backup_to_device_button")
                    ) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("حفظ نسخة احتياطية على الجهاز", "Save Backup to Device"), color = colors.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Google Drive Backup
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.secondaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = colors.secondaryAccent)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(tr("النسخ الاحتياطي على جوجل درايف", "Google Drive Backup"), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text(tr("رفع ملف النسخة الاحتياطية مباشرة إلى حسابك في Google Drive", "Upload the backup file directly to your Google Drive account"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    Button(
                        onClick = {
                            if (isBackupBusy) return@Button
                            if (encryptBackupEnabled && exportPassphrase.trim().length < 4) {
                                passphraseError = lLang(lang, "أدخل كلمة مرور من 4 أحرف على الأقل للتشفير", "Enter at least 4 characters for encryption passphrase")
                            } else {
                                passphraseError = null
                                val pass = exportPassphrase.takeIf { encryptBackupEnabled && it.isNotBlank() }
                                if (onShareBackupWithPassphrase != null) {
                                    onShareBackupWithPassphrase(pass)
                                } else {
                                    onShareBackupToGoogleDrive()
                                }
                            }
                        },
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("backup_to_drive_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = colors.onSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("رفع وحفظ في جوجل درايف", "Upload & Save to Google Drive"), color = colors.onSecondary, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            validateAndLaunchDeviceBackup("AqarPlus_Drive_Backup_${Formatters.formatFileTimestamp()}")
                        },
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.inputBorder),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("اختيار مجلد جوجل درايف عبر مستعرض الملفات", "Pick Google Drive Folder via Files"), color = colors.textPrimary)
                    }
                }
            }
        }

        // Restore Backup
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.tertiary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.RestorePage, contentDescription = null, tint = colors.tertiary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(tr("استعادة نسخة احتياطية", "Restore Backup"), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text(tr("اختر ملف النسخة (.zip أو .json) من ذاكرة الجهاز أو من Google Drive", "Select a (.zip or .json) backup file from device storage or Google Drive"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (!isBackupBusy) {
                                restoreBackupLauncher.launch(arrayOf("application/zip", "application/json", "*/*"))
                            }
                        },
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("restore_backup_button")
                    ) {
                        Icon(Icons.Rounded.RestorePage, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("استيراد واستعادة من الجهاز أو جوجل درايف", "Import & Restore from Device or Drive"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Microsoft To Do Data Migration
        item {
            val hasResumableBatch = uiState.importBatches.any {
                it.sourceSystem == "MICROSOFT_TODO" && it.status == "IN_PROGRESS"
            }
            val latestCompletedBatch = uiState.importBatches.firstOrNull {
                it.sourceSystem == "MICROSOFT_TODO" && it.status == "COMPLETED"
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ms_todo_backup_card")
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            MicrosoftToDoIcon(size = 28.dp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("استيراد البيانات من Microsoft To Do", "Import Data from Microsoft To Do"),
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                            Text(
                                text = tr(
                                    "ترحيل العقارات والشقق والإيجارات والمستأجرين والمرفقات إلى قاعدة البيانات المحلية بأمان وبصلاحية قراءة فقط.",
                                    "Migrate properties, units, rents, tenants, roles, and attachments locally with read-only access."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                        }
                    }

                    if (hasResumableBatch) {
                        StatusPill(
                            text = tr("يوجد استيراد غير مكتمل قابل للاستئناف", "Interrupted import ready to resume"),
                            containerColor = colors.amberBackground,
                            contentColor = colors.amberText
                        )
                    } else if (latestCompletedBatch != null) {
                        StatusPill(
                            text = lLang(
                                lang,
                                "آخر ترحيل: ${latestCompletedBatch.importedProperties} عقارات • ${latestCompletedBatch.importedUnits} وحدات • ${latestCompletedBatch.importedTenants} أشخاص",
                                "Last import: ${latestCompletedBatch.importedProperties} properties • ${latestCompletedBatch.importedUnits} units • ${latestCompletedBatch.importedTenants} people"
                            ),
                            containerColor = colors.successBg,
                            contentColor = colors.successText
                        )
                    }

                    Button(
                        onClick = { showMsToDoSheet = true },
                        enabled = msToDoCoordinator != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_ms_todo_import_button")
                    ) {
                        MicrosoftToDoIcon(size = 20.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasResumableBatch) {
                                tr("استئناف أو بدء استيراد Microsoft To Do", "Resume or Start Microsoft To Do Import")
                            } else {
                                tr("استيراد البيانات من Microsoft To Do", "Import Data from Microsoft To Do")
                            },
                            color = colors.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showMsToDoSheet && msToDoCoordinator != null) {
        MsToDoImportSheet(
            coordinator = msToDoCoordinator,
            onDismiss = { showMsToDoSheet = false }
        )
    }

    if (pendingLegacyRestore != null) {
        AlertDialog(
            onDismissRequest = onCancelLegacyRestore,
            modifier = Modifier.testTag("legacy_backup_restore_dialog"),
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textMuted,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.RestorePage,
                    contentDescription = null,
                    tint = colors.primaryAccent
                )
            },
            title = {
                Text(
                    text = lLang(
                        lang,
                        "تأكيد استعادة نسخة احتياطية قديمة (v${pendingLegacyRestore.schemaVersion})",
                        "Confirm Legacy Backup Restore (v${pendingLegacyRestore.schemaVersion})"
                    ),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = lLang(
                            lang,
                            "هذا الملف بصيغة قديمة (الإصدار ${pendingLegacyRestore.schemaVersion}) قبل نظام جدولة الأقساط v8، ويحتوي على:",
                            "This backup uses legacy format (v${pendingLegacyRestore.schemaVersion}) prior to v8 schedules and contains:"
                        )
                    )
                    Text(
                        text = lLang(
                            lang,
                            "• ${pendingLegacyRestore.propertiesCount} عقارات • ${pendingLegacyRestore.tenantsCount} مستأجرين • ${pendingLegacyRestore.paymentsCount} سندات قديمة",
                            "• ${pendingLegacyRestore.propertiesCount} properties • ${pendingLegacyRestore.tenantsCount} tenants • ${pendingLegacyRestore.paymentsCount} legacy receipts"
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = lLang(
                            lang,
                            "عند المتابعة سيتم استبدال البيانات الحالية، وإعادة بناء جداول الأقساط والتحصيلات ذرياً عبر مسار المصالحة مع الحفاظ على جميع السندات والإيصالات القديمة كما هي دون حذف أو دمج.",
                            "Proceeding will replace current live data and atomically reconcile installment schedules & collections while preserving every legacy receipt verbatim without deleting or merging."
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmLegacyRestore,
                    enabled = !isBackupBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("confirm_legacy_backup_restore_button")
                ) {
                    Text(
                        text = tr("تأكيد الاستعادة والمصالحة", "Confirm Restore & Reconcile"),
                        color = colors.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelLegacyRestore,
                    modifier = Modifier.testTag("cancel_legacy_backup_restore_button")
                ) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        )
    }

    if (pendingEncryptedRestorePrompt) {
        AlertDialog(
            onDismissRequest = onCancelEncryptedRestore,
            containerColor = colors.surface,
            title = {
                Text(
                    tr("استعادة نسخة مشفرة", "Decrypt Encrypted Backup"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr(
                            "هذه النسخة الاحتياطية محمية بتشفير AES-256-GCM. أدخل كلمة المرور لفك التشفير والتحقق من التكامل قبل الاستعادة.",
                            "This backup archive is sealed with AES-256-GCM encryption. Enter your passphrase to decrypt and verify integrity."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                    EmeraldTextField(
                        value = restorePassphraseInput,
                        onValueChange = { restorePassphraseInput = it },
                        label = tr("كلمة مرور فك التشفير", "Decryption Passphrase"),
                        placeholder = "••••••",
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                        testTag = "restore_encrypted_passphrase_input"
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val p = restorePassphraseInput
                        restorePassphraseInput = ""
                        onSubmitEncryptedRestorePassphrase(p)
                    },
                    enabled = restorePassphraseInput.isNotBlank() && !isBackupBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("confirm_encrypted_restore_button")
                ) {
                    Text(tr("فك التشفير والاستعادة", "Decrypt & Restore"), color = colors.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    restorePassphraseInput = ""
                    onCancelEncryptedRestore()
                }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        )
    }

    if (backupProgress.isActive) {
        BackupProgressDialog(progress = backupProgress)
    }
}

@Composable
private fun BackupProgressDialog(progress: BackupProgressState) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val targetFraction = progress.progressFraction.coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 140),
        label = "backup_progress_bar_anim"
    )
    val pctInt = (targetFraction * 100f).roundToInt().coerceIn(0, 100)
    val titleText = if (progress.isRestore) {
        tr("جاري استعادة النسخة الاحتياطية", "Restoring Backup Archive")
    } else {
        tr("جاري حفظ النسخة الاحتياطية", "Saving Backup Archive")
    }
    val stageText = if (lang == "en") {
        progress.stageEn.ifBlank { tr("Processing...", "Processing...") }
    } else {
        progress.stageAr.ifBlank { "جاري المعالجة..." }
    }
    val counterText = buildString {
        if (progress.totalCount > 0) {
            append(
                lLang(
                    lang,
                    "\u2066${progress.processedCount} / ${progress.totalCount}\u2069 عنصر",
                    "${progress.processedCount} / ${progress.totalCount} items"
                )
            )
        }
        if (progress.totalBytes > 0L) {
            if (isNotEmpty()) append(" • ")
            append("\u2066${Formatters.formatFileSize(progress.processedBytes)} / ${Formatters.formatFileSize(progress.totalBytes)}\u2069")
        }
        if (isEmpty()) {
            append(lLang(lang, "قيد التنفيذ...", "Working..."))
        }
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("backup_progress_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(90.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { animatedFraction },
                        modifier = Modifier.fillMaxSize(),
                        color = colors.primaryAccent,
                        trackColor = colors.surfaceSubtle,
                        strokeWidth = 6.dp,
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = "$pctInt%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.primaryAccent,
                        modifier = Modifier.testTag("backup_progress_percentage")
                    )
                }

                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = stageText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("backup_progress_stage")
                )

                LinearProgressIndicator(
                    progress = { animatedFraction },
                    color = colors.primaryAccent,
                    trackColor = colors.surfaceSubtle,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .testTag("backup_progress_bar")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceSubtle,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text(
                        text = counterText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("backup_progress_counter")
                    )
                }

                Text(
                    text = tr(
                        "يرجى الانتظار وعدم إغلاق التطبيق حتى اكتمال العملية.",
                        "Please wait and do not close the app until complete."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
