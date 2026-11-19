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
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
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
    onRemoveLogo: () -> Unit
) {
    val colors = AppColors.current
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
                    Text("الهوية البصرية والشعار", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.primary.copy(alpha = 0.1f))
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
                                    contentDescription = "شعار الشركة",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.Image, contentDescription = "شعار الشركة", tint = colors.primary, modifier = Modifier.size(34.dp))
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("شعار الشركة / المكتب", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("يظهر في رأس السندات والتقارير المالية المطبوعة.", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        logoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.primary),
                                    modifier = Modifier.testTag("upload_company_logo_button")
                                ) {
                                    Icon(Icons.Rounded.Upload, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("رفع الشعار", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                                }
                                if (settings.logoPath.isNotBlank()) {
                                    TextButton(onClick = onRemoveLogo) {
                                        Text("إزالة", color = colors.error)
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
                    Text("البيانات الرسمية والتواصل", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

                    EmeraldTextField(
                        value = officeName,
                        onValueChange = { officeName = it },
                        label = "اسم المكتب / الشركة",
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
                        label = "اسم المالك / المدير المسؤول",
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
                            label = "رقم الهاتف",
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
                            label = "البريد الإلكتروني",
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
                        label = "عنوان المكتب / المدينة",
                        placeholder = "الرياض - طريق الملك فهد",
                        leadingIcon = Icons.Rounded.LocationOn,
                        imeAction = ImeAction.Next,
                        focusRequester = addressFocus,
                        nextFocusRequester = crFocus
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldDropdownSelector(
                            label = "البلد",
                            selectedText = selectedCountry.arabicName,
                            options = AvailableCountries,
                            optionLabel = { it.arabicName },
                            onSelect = { selectedCountry = it },
                            leadingIcon = Icons.Rounded.Public,
                            modifier = Modifier.weight(1f)
                        )
                        EmeraldDropdownSelector(
                            label = "العملة",
                            selectedText = selectedCurrency.code,
                            options = AvailableCurrencies,
                            optionLabel = { "${it.arabicName} (${it.symbol})" },
                            onSelect = { selectedCurrency = it },
                            leadingIcon = Icons.Rounded.CurrencyExchange,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmeraldTextField(
                            value = crNumber,
                            onValueChange = { crNumber = it },
                            label = "رقم السجل التجاري (CR)",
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
                            label = "الرقم الضريبي (VAT)",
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
                        label = "نسبة ضريبة القيمة المضافة (%)",
                        keyboardType = KeyboardType.Decimal,
                        leadingIcon = Icons.Rounded.Percent,
                        imeAction = ImeAction.Next,
                        focusRequester = taxRateFocus,
                        nextFocusRequester = footerFocus
                    )

                    EmeraldTextField(
                        value = footerNote,
                        onValueChange = { footerNote = it },
                        label = "ملاحظة تذييل السندات والمطبوعات",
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
                        Text("حفظ معلومات الشركة", color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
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
                        Icon(Icons.Rounded.PhoneForwarded, contentDescription = null, tint = colors.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("مستلم بيانات المهتمين والتسويق", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text("تخصيص رقم المالك ورابط جروب واتساب لإرسال بيانات المهتمين", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    EmeraldTextField(
                        value = leadRecipientPhone,
                        onValueChange = { leadRecipientPhone = it },
                        label = "رقم المالك / المستلم (واتساب)",
                        placeholder = "05XXXXXXXX أو 9665XXXXXXXX",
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
                        label = "رابط جروب العقارات / واتساب",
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
                        Text("حفظ رقم المستلم ورابط الجروب", color = colors.onPrimary)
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

@Composable
fun BackupScreen(
    uiState: MainUiState,
    onExportBackupToUri: (Uri) -> Unit,
    onShareBackupToGoogleDrive: () -> Unit,
    onRestoreBackupFromUri: (Uri) -> Unit
) {
    val colors = AppColors.current
    val settings = uiState.settings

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
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = colors.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("حالة النسخة الاحتياطية", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        }
                        if (uiState.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.primary, strokeWidth = 2.dp)
                        }
                    }

                    Text(
                        text = if (settings.lastBackupMillis > 0L)
                            "آخر نسخة احتياطية: ${Formatters.formatDate(settings.lastBackupMillis)}"
                        else
                            "لم يتم إنشاء نسخة احتياطية بعد. يُنصح بحفظ نسخة دورية لتأمين بياناتك.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("${uiState.properties.size} عقارات", colors.surfaceSubtle, colors.textPrimary)
                        StatusPill("${uiState.tenants.size} مستأجرين", colors.surfaceSubtle, colors.textPrimary)
                        StatusPill("${uiState.payments.size} سندات", colors.surfaceSubtle, colors.textPrimary)
                        StatusPill("${uiState.expenses.size} مصاريف", colors.surfaceSubtle, colors.textPrimary)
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
                                .background(colors.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Smartphone, contentDescription = null, tint = colors.primary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("النسخ الاحتياطي على الجهاز", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text("حفظ ملف JSON مشمل لجميع البيانات في مجلد التنزيلات أو ذاكرة الهاتف", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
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
                        Text("حفظ نسخة احتياطية على الجهاز", color = colors.onPrimary, fontWeight = FontWeight.Bold)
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
                                .background(colors.secondary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = colors.secondary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("النسخ الاحتياطي على جوجل درايف", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text("رفع ملف النسخة الاحتياطية مباشرة إلى حسابك في Google Drive", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    Button(
                        onClick = onShareBackupToGoogleDrive,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.secondary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("backup_to_drive_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("رفع وحفظ في جوجل درايف", color = colors.onPrimary, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            createBackupLauncher.launch("AqarPlus_Drive_Backup_${Formatters.formatFileTimestamp()}.json")
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اختيار مجلد جوجل درايف عبر مستعرض الملفات", color = colors.textPrimary)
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
                            Text("استعادة نسخة احتياطية", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text("اختر ملف النسخة (.json) من ذاكرة الجهاز أو من Google Drive", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("restore_backup_button")
                    ) {
                        Icon(Icons.Rounded.RestorePage, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("استيراد واستعادة من الجهاز أو جوجل درايف", color = colors.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
