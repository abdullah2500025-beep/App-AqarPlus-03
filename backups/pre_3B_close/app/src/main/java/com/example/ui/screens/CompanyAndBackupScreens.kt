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
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AvailableCountries
import com.example.data.local.AvailableCurrencies
import com.example.data.local.CompanySettings
import com.example.migration.mstodo.MsToDoImportCoordinator
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.ui.components.StatusPill
import com.example.localization.lLang
import com.example.localization.localizedName
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import java.io.File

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
    isRouteActive: Boolean = true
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
    var taxRateText by remember(settings.taxRatePercent) { mutableStateOf(settings.taxRatePercent.toString()) }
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

    ResetOnRouteLeaveEffect(
        isRouteActive = effectiveRouteActive,
        listState = listState
    ) {
        officeName = settings.officeName
        ownerName = settings.ownerName
        phone = settings.companyPhone
        email = settings.companyEmail
        address = settings.companyAddress
        crNumber = settings.crNumber
        vatNumber = settings.vatNumber
        taxRateText = settings.taxRatePercent.toString()
        footerNote = settings.receiptFooterNote
        leadRecipientPhone = settings.leadRecipientPhone
        leadGroupLink = settings.leadGroupLink
        selectedCountry = AvailableCountries.find { it.code == settings.countryCode } ?: AvailableCountries.first()
        selectedCurrency = AvailableCurrencies.find { it.code == settings.currencyCode } ?: AvailableCurrencies.first()
    }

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
                            if (settings.logoPath.isNotBlank() && File(settings.logoPath).exists()) {
                                AsyncImage(
                                    model = File(settings.logoPath),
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
                        label = tr("نسبة ضريبة القيمة المضافة (%)", "VAT Tax Rate (%)"),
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
                                taxRateText.toDoubleOrNull() ?: 15.0,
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
            ReceiptAndReportCustomizationCard(
                settings = settings,
                onSaveReceiptAndReportPrefs = onSaveReceiptAndReportPrefs
            )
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
    onCancelLegacyRestore: () -> Unit = {}
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val settings = uiState.settings
    val listState = rememberLazyListState()
    var showMsToDoSheet by remember { mutableStateOf(false) }

    ResetOnRouteLeaveEffect(
        isRouteActive = LocalRouteActive.current && isRouteActive,
        listState = listState
    ) {
        showMsToDoSheet = false
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackupToUri(uri)
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onRestoreBackupFromUri(uri)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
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
                            Text(tr("حفظ ملف JSON مشمل لجميع البيانات في مجلد التنزيلات أو ذاكرة الهاتف", "Save a complete JSON backup file to Downloads or device storage"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    Button(
                        onClick = {
                            createBackupLauncher.launch("AqarPlus_Backup_${Formatters.formatFileTimestamp()}.json")
                        },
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
                        onClick = onShareBackupToGoogleDrive,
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
                            createBackupLauncher.launch("AqarPlus_Drive_Backup_${Formatters.formatFileTimestamp()}.json")
                        },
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
                            Text(tr("اختر ملف النسخة (.json) من ذاكرة الجهاز أو من Google Drive", "Select a (.json) backup file from device storage or Google Drive"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
                        },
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
}
