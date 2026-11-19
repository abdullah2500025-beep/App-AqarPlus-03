package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppFontOption
import com.example.data.local.AppLanguageOption
import com.example.data.local.AvailableCountries
import com.example.data.local.AvailableCurrencies
import com.example.data.local.CompanySettings
import com.example.data.local.DateFormatOption
import com.example.data.local.NumberFormatOption
import com.example.notifications.NotificationPermissionHelper
import com.example.notifications.NotificationPermissionState
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalThemeController
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.fontFamilyForOption
import com.example.ui.theme.paletteForPreset
import com.example.utils.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: CompanySettings,
    onSavePreferences: (
        languageCode: String,
        dateFormatPattern: String,
        numberFormatMode: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String
    ) -> Unit,
    onSelectFont: (String) -> Unit,
    onImportCustomFont: (Uri) -> Unit,
    onRemoveCustomFont: () -> Unit,
    onUpdatePinSecurity: (Boolean, String) -> Unit,
    onLockNow: () -> Unit,
    onLoadDemoData: () -> Unit,
    onClearAllData: () -> Unit,
    onUpdateNotificationPrefs: (
        notificationsEnabled: Boolean,
        notifyRentDue: Boolean,
        notifyContractExpiry: Boolean,
        notifyTasks: Boolean,
        notifyMaintenance: Boolean,
        rentReminderDaysBefore: Int,
        contractReminderDaysBefore: Int,
        reminderHourOfDay: Int
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRequestNotificationPermission: () -> Unit = {},
    onOpenSystemNotificationSettings: () -> Unit = {},
    onTestNotification: () -> Unit = {},
    onSyncNotificationsNow: () -> Unit = {}
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val themeController = LocalThemeController.current
    val themeState = themeController.state

    var selectedLang by remember(settings.languageCode) {
        mutableStateOf(AppLanguageOption.fromCode(settings.languageCode))
    }
    var selectedDateFmt by remember(settings.dateFormatPattern) {
        mutableStateOf(DateFormatOption.fromKey(settings.dateFormatPattern))
    }
    var selectedNumFmt by remember(settings.numberFormatMode) {
        mutableStateOf(NumberFormatOption.fromKey(settings.numberFormatMode))
    }
    var selectedCountry by remember(settings.countryCode) {
        mutableStateOf(
            AvailableCountries.find { it.code == settings.countryCode } ?: AvailableCountries.first()
        )
    }
    var selectedCurrency by remember(settings.currencyCode) {
        mutableStateOf(
            AvailableCurrencies.find { it.code == settings.currencyCode } ?: AvailableCurrencies.first()
        )
    }
    var currencySymbolText by remember(settings.currencySymbol) {
        mutableStateOf(settings.currencySymbol)
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCustomFont(uri)
        }
    }

    var pinEnabled by remember(settings.pinEnabled) { mutableStateOf(settings.pinEnabled) }
    var pinCode by remember(settings.pinCode) { mutableStateOf(settings.pinCode) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    var notificationsEnabled by remember(settings.notificationsEnabled) { mutableStateOf(settings.notificationsEnabled) }
    var notifyRentDue by remember(settings.notifyRentDue) { mutableStateOf(settings.notifyRentDue) }
    var notifyContractExpiry by remember(settings.notifyContractExpiry) { mutableStateOf(settings.notifyContractExpiry) }
    var notifyTasks by remember(settings.notifyTasks) { mutableStateOf(settings.notifyTasks) }
    var notifyMaintenance by remember(settings.notifyMaintenance) { mutableStateOf(settings.notifyMaintenance) }
    var rentLeadDays by remember(settings.rentReminderDaysBefore) { mutableStateOf(settings.rentReminderDaysBefore) }
    var contractLeadDays by remember(settings.contractReminderDaysBefore) { mutableStateOf(settings.contractReminderDaysBefore) }
    var reminderHour by remember(settings.reminderHourOfDay) { mutableStateOf(settings.reminderHourOfDay) }

    val notifPermissionState = NotificationPermissionHelper.resolvePermissionState(context)

    fun persistNotifPrefs(
        enabled: Boolean = notificationsEnabled,
        rent: Boolean = notifyRentDue,
        contracts: Boolean = notifyContractExpiry,
        tasks: Boolean = notifyTasks,
        maint: Boolean = notifyMaintenance,
        rentDays: Int = rentLeadDays,
        contractDays: Int = contractLeadDays,
        hour: Int = reminderHour
    ) {
        onUpdateNotificationPrefs(
            enabled,
            rent,
            contracts,
            tasks,
            maint,
            rentDays,
            contractDays,
            hour
        )
    }

    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Themes & Material 3 Dynamic Color Provider Section
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("السمات والمظهر (Theme Provider)", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text("التبديل بين الوضع النهاري والليلي وألوان Material 3 الديناميكية", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    // Light / Dark / System Mode Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val icon = when (mode) {
                                ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                ThemeMode.DARK -> Icons.Rounded.DarkMode
                                ThemeMode.SYSTEM -> Icons.Rounded.SettingsBrightness
                            }
                            FilterChip(
                                selected = themeState.themeMode == mode,
                                onClick = { themeController.setThemeMode(mode) },
                                label = { Text(mode.arabicLabel, maxLines = 1) },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary,
                                    selectedLeadingIconColor = colors.onPrimary,
                                    labelColor = colors.textPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_mode_${mode.name}")
                            )
                        }
                    }

                    // Material 3 Dynamic Color Toggle
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.canvasBg,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("ألوان النظام الديناميكية (Material 3)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text(
                                        if (themeState.supportsDynamicColor)
                                            "استخلاص الألوان تلقائياً من خلفية جهازك"
                                        else
                                            "متاح على أندرويد 12 فأحدث (يتم استخدام السمات المخصصة)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            Switch(
                                checked = themeState.useDynamicColor,
                                enabled = themeState.supportsDynamicColor,
                                onCheckedChange = { themeController.setUseDynamicColor(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = colors.onPrimary, checkedTrackColor = colors.primary),
                                modifier = Modifier.testTag("dynamic_color_switch")
                            )
                        }
                    }

                    // Curated Brand Presets (adapt automatically to Light/Dark mode)
                    AnimatedVisibility(visible = !themeState.useDynamicColor || !themeState.supportsDynamicColor) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("سمات الهوية اللونية", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            AppThemePreset.entries.chunked(2).forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowPresets.forEach { preset ->
                                        ThemePresetCard(
                                            preset = preset,
                                            isDarkPreview = themeState.isDark,
                                            selected = preset == themeState.themePreset,
                                            onClick = { themeController.setThemePreset(preset) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Language, Date, Numbers, Country & Currency
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("اللغة والتنسيق والعملة والبلد", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

                    EmeraldDropdownSelector(
                        label = "لغة التطبيق (Language)",
                        selectedText = selectedLang.label,
                        options = AppLanguageOption.entries,
                        optionLabel = { it.label },
                        onSelect = { selectedLang = it },
                        leadingIcon = Icons.Rounded.Language,
                        testTag = "settings_language_dropdown"
                    )

                    EmeraldDropdownSelector(
                        label = "تنسيق التاريخ",
                        selectedText = selectedDateFmt.exampleArabic,
                        options = DateFormatOption.entries,
                        optionLabel = { it.exampleArabic },
                        onSelect = { selectedDateFmt = it },
                        leadingIcon = Icons.Rounded.CalendarMonth,
                        testTag = "settings_date_format_dropdown"
                    )

                    EmeraldDropdownSelector(
                        label = "تنسيق الأرقام",
                        selectedText = selectedNumFmt.arabicLabel,
                        options = NumberFormatOption.entries,
                        optionLabel = { it.arabicLabel },
                        onSelect = { selectedNumFmt = it },
                        leadingIcon = Icons.Rounded.Pin,
                        testTag = "settings_number_format_dropdown"
                    )

                    EmeraldDropdownSelector(
                        label = "البلد",
                        selectedText = selectedCountry.arabicName,
                        options = AvailableCountries,
                        optionLabel = { it.arabicName },
                        onSelect = { country ->
                            selectedCountry = country
                            AvailableCurrencies.find { it.code == country.defaultCurrencyCode }?.let {
                                selectedCurrency = it
                                currencySymbolText = it.symbol
                            }
                        },
                        leadingIcon = Icons.Rounded.Public,
                        testTag = "settings_country_dropdown"
                    )

                    EmeraldDropdownSelector(
                        label = "العملة المستخدمة",
                        selectedText = "${selectedCurrency.arabicName} (${selectedCurrency.code})",
                        options = AvailableCurrencies,
                        optionLabel = { "${it.arabicName} (${it.symbol} - ${it.code})" },
                        onSelect = { chosen ->
                            selectedCurrency = chosen
                            currencySymbolText = chosen.symbol
                        },
                        leadingIcon = Icons.Rounded.CurrencyExchange,
                        testTag = "settings_currency_dropdown"
                    )

                    // Currency Symbol Selector + Custom Symbol Input + Live Preview
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("رمز العملة المعروض (اختر الرمز أو اكتب رمزاً مخصصاً)", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        val quickSymbols = remember(selectedCurrency) {
                            (selectedCurrency.altSymbols + listOf("﷼", "$", "€", "£", "₺")).distinct()
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickSymbols.forEach { sym ->
                                FilterChip(
                                    selected = currencySymbolText == sym,
                                    onClick = { currencySymbolText = sym },
                                    label = { Text(sym, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.primary,
                                        selectedLabelColor = colors.onPrimary,
                                        labelColor = colors.textPrimary
                                    )
                                )
                            }
                        }
                        EmeraldTextField(
                            value = currencySymbolText,
                            onValueChange = { currencySymbolText = it },
                            label = "رمز العملة المخصص",
                            placeholder = "مثال: ﷼ أو SAR أو $",
                            leadingIcon = Icons.Rounded.CurrencyExchange,
                            imeAction = ImeAction.Done,
                            testTag = "settings_custom_currency_symbol_input"
                        )
                        val previewSymbol = currencySymbolText.trim().ifBlank { selectedCurrency.symbol }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.primary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "معاينة التنسيق المالي: ${Formatters.formatAmount(3500.0, previewSymbol)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onSavePreferences(
                                selectedLang.code,
                                selectedDateFmt.key,
                                selectedNumFmt.key,
                                selectedCountry.code,
                                selectedCurrency.code,
                                currencySymbolText.trim().ifBlank { selectedCurrency.symbol }
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_preferences_button")
                    ) {
                        Text("حفظ تفضيلات اللغة والتنسيق والعملة", color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        // 2B. App Font Selection & Custom Font Upload (.ttf / .otf)
        item {
            val activeFontOption = AppFontOption.fromKey(settings.appFontKey)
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
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.TextFields, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("خط البرنامج والخطوط المخصصة", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text("اختر من الخطوط المدمجة أو أضف ملف خط جديد (.ttf / .otf)", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    AppFontOption.entries.filter { it != AppFontOption.CUSTOM }.forEach { fontOpt ->
                        val isSelected = activeFontOption == fontOpt
                        val previewFamily = fontFamilyForOption(fontOpt.name, settings.customFontPath)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) colors.primary.copy(alpha = 0.1f) else colors.canvasBg,
                            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.primary else colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectFont(fontOpt.name) }
                                .testTag("settings_font_${fontOpt.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fontOpt.arabicName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = previewFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${fontOpt.description} • معاينة: 123,450 ${settings.currencySymbol}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = previewFamily),
                                        color = colors.textMuted
                                    )
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "مفعل", tint = colors.primary)
                                }
                            }
                        }
                    }

                    // Custom Font Tile if imported
                    if (settings.customFontPath.isNotBlank()) {
                        val isCustomSelected = activeFontOption == AppFontOption.CUSTOM
                        val customFamily = fontFamilyForOption(AppFontOption.CUSTOM.name, settings.customFontPath)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCustomSelected) colors.primary.copy(alpha = 0.1f) else colors.canvasBg,
                            border = BorderStroke(if (isCustomSelected) 1.5.dp else 1.dp, if (isCustomSelected) colors.primary else colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectFont(AppFontOption.CUSTOM.name) }
                                .testTag("settings_font_CUSTOM")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.FontDownload, contentDescription = null, tint = colors.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "خط مستورد: ${settings.customFontName.ifBlank { "خط مخصص" }}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = customFamily),
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "معاينة: Aqar Plus • عقار بلس 123,450 ${settings.currencySymbol}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = customFamily),
                                            color = colors.textMuted
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isCustomSelected) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "مفعل", tint = colors.primary)
                                    }
                                    IconButton(onClick = onRemoveCustomFont) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الخط المخصص", tint = colors.error)
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-opentype", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("import_custom_font_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("استيراد وتثبيت خط جديد (.ttf / .otf)", color = colors.primary)
                    }
                }
            }
        }

        // 2C. Local Notifications & Background Reminders
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_notifications_card")
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (notificationsEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("الإشعارات والتنبيهات المحلية", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                                Text("تعمل تلقائياً على الهاتف حتى عند إغلاق التطبيق", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            }
                        }
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { enabled ->
                                notificationsEnabled = enabled
                                persistNotifPrefs(enabled = enabled)
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.onPrimary, checkedTrackColor = colors.primary),
                            modifier = Modifier.testTag("settings_notifications_master_switch")
                        )
                    }

                    // System Permission Status Card
                    when (notifPermissionState) {
                        NotificationPermissionState.RUNTIME_PERMISSION_REQUIRED -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.errorContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "يتطلب Android 13+ السماح بصلاحية الإشعارات لإظهار تنبيهات الاستحقاقات والمهام.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.error
                                    )
                                    Button(
                                        onClick = onRequestNotificationPermission,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("settings_request_notification_permission_button")
                                    ) {
                                        Text("السماح بصلاحية الإشعارات", color = colors.onPrimary)
                                    }
                                }
                            }
                        }
                        NotificationPermissionState.SYSTEM_DISABLED -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.amberBackground,
                                border = BorderStroke(1.dp, colors.amberBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "الإشعارات معطلة من إعدادات نظام أندرويد لهذا التطبيق.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.amberText
                                    )
                                    OutlinedButton(
                                        onClick = onOpenSystemNotificationSettings,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.primary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("settings_open_system_notification_settings_button")
                                    ) {
                                        Text("فتح إعدادات الإشعارات في النظام", color = colors.primary)
                                    }
                                }
                            }
                        }
                        NotificationPermissionState.GRANTED -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.successBg,
                                border = BorderStroke(1.dp, colors.successBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "صلاحية النظام مفعّلة • الجدولة التلقائية تعمل بعد إعادة التشغيل",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.successText
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = notificationsEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NotificationToggleRow(
                                title = "إشعارات الإيجارات والاستحقاقات والدفعات",
                                subtitle = "تنبيه قبل الاستحقاق، يوم السداد، والمتأخرات",
                                checked = notifyRentDue,
                                testTag = "settings_notify_rent_switch",
                                onCheckedChange = {
                                    notifyRentDue = it
                                    persistNotifPrefs(rent = it)
                                }
                            )
                            NotificationToggleRow(
                                title = "إشعارات انتهاء وتجديد العقود",
                                subtitle = "تنبيهات متعددة قبل نهاية العقد وعند الانتهاء",
                                checked = notifyContractExpiry,
                                testTag = "settings_notify_contracts_switch",
                                onCheckedChange = {
                                    notifyContractExpiry = it
                                    persistNotifPrefs(contracts = it)
                                }
                            )
                            NotificationToggleRow(
                                title = "إشعارات المهام والمواعيد العقارية",
                                subtitle = "تذكير في موعد المهمة وتنبيه المهام المتأخرة",
                                checked = notifyTasks,
                                testTag = "settings_notify_tasks_switch",
                                onCheckedChange = {
                                    notifyTasks = it
                                    persistNotifPrefs(tasks = it)
                                }
                            )
                            NotificationToggleRow(
                                title = "إشعارات الصيانة والمصروفات المستحقة",
                                subtitle = "متابعة طلبات الصيانة المعلقة والوحدات قيد الصيانة",
                                checked = notifyMaintenance,
                                testTag = "settings_notify_maintenance_switch",
                                onCheckedChange = {
                                    notifyMaintenance = it
                                    persistNotifPrefs(maint = it)
                                }
                            )

                            Text("التذكير المسبق للدفعات والإيجارات", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(1, 3, 7).forEach { days ->
                                    FilterChip(
                                        selected = rentLeadDays == days,
                                        onClick = {
                                            rentLeadDays = days
                                            persistNotifPrefs(rentDays = days)
                                        },
                                        label = { Text(if (days == 1) "قبل يوم واحد" else "قبل $days أيام") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.primary,
                                            selectedLabelColor = colors.onPrimary,
                                            labelColor = colors.textPrimary
                                        ),
                                        modifier = Modifier.testTag("settings_rent_lead_$days")
                                    )
                                }
                            }

                            Text("التذكير المسبق لانتهاء العقود", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(7, 15, 30).forEach { days ->
                                    FilterChip(
                                        selected = contractLeadDays == days,
                                        onClick = {
                                            contractLeadDays = days
                                            persistNotifPrefs(contractDays = days)
                                        },
                                        label = { Text("قبل $days يوماً") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.primary,
                                            selectedLabelColor = colors.onPrimary,
                                            labelColor = colors.textPrimary
                                        ),
                                        modifier = Modifier.testTag("settings_contract_lead_$days")
                                    )
                                }
                            }

                            Text("وقت إرسال التذكيرات اليومية", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    8 to "8 صباحاً",
                                    9 to "9 صباحاً",
                                    12 to "12 ظهراً",
                                    17 to "5 مساءً"
                                ).forEach { (hourVal, hourLabel) ->
                                    FilterChip(
                                        selected = reminderHour == hourVal,
                                        onClick = {
                                            reminderHour = hourVal
                                            persistNotifPrefs(hour = hourVal)
                                        },
                                        label = { Text(hourLabel) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.primary,
                                            selectedLabelColor = colors.onPrimary,
                                            labelColor = colors.textPrimary
                                        ),
                                        modifier = Modifier.testTag("settings_reminder_hour_$hourVal")
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onTestNotification,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("test_notification_button")
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("إشعار تجريبي", color = colors.onPrimary)
                                }
                                OutlinedButton(
                                    onClick = onSyncNotificationsNow,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("sync_notifications_now_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("فحص وجدولة", color = colors.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Local Security & PIN Lock
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("قفل التطبيق برمز دخول (PIN)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text("حماية البيانات العقارية والمالية محلياً", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            }
                        }
                        Switch(
                            checked = pinEnabled,
                            onCheckedChange = { enabled ->
                                pinEnabled = enabled
                                if (!enabled) {
                                    onUpdatePinSecurity(false, "")
                                    pinError = null
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.onPrimary, checkedTrackColor = colors.primary)
                        )
                    }

                    AnimatedVisibility(visible = pinEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            EmeraldTextField(
                                value = pinCode,
                                onValueChange = { input ->
                                    if (input.length <= 4 && input.all { it.isDigit() }) {
                                        pinCode = input
                                        pinError = null
                                    }
                                },
                                label = "رمز الحماية (4 أرقام)",
                                placeholder = "••••",
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done,
                                leadingIcon = Icons.Rounded.Lock,
                                testTag = "settings_pin_input"
                            )
                            if (pinError != null) {
                                Text(pinError!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        if (pinCode.length != 4) {
                                            pinError = "يجب أن يتكون الرمز من 4 أرقام"
                                        } else {
                                            onUpdatePinSecurity(true, pinCode)
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("تحديث الرمز", color = colors.onPrimary)
                                }
                                OutlinedButton(
                                    onClick = onLockNow,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.primary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("قفل الآن", color = colors.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Data Utilities
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إدارة قاعدة البيانات المحلية", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    OutlinedButton(
                        onClick = onLoadDemoData,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primary),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تحميل بيانات تجريبية للمعاينة", color = colors.primary)
                    }
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مسح جميع البيانات المحلية", color = colors.error)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surface,
            title = { Text("تأكيد مسح البيانات", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = { Text("سيتم حذف كافة العقارات والوحدات والمستأجرين والسندات والمصاريف من الهاتف نهائياً.", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearAllData()
                }) { Text("مسح الكل", color = colors.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("إلغاء", color = colors.textMuted) }
            }
        )
    }
}

@Composable
private fun ThemePresetCard(
    preset: AppThemePreset,
    isDarkPreview: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColors = AppColors.current
    val preview = paletteForPreset(preset, isDarkPreview)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeColors.primary.copy(alpha = 0.08f) else activeColors.canvasBg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) activeColors.primary else activeColors.border),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("settings_theme_${preset.name}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(preview.canvasBg)
                    .border(1.dp, preview.border, RoundedCornerShape(10.dp))
                    .padding(6.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(preview.primary)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(preview.surface)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(preview.surface)
                        )
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "مفعل",
                        tint = preview.onPrimary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .size(16.dp)
                    )
                }
            }

            Text(
                text = preset.arabicName,
                style = MaterialTheme.typography.labelLarge,
                color = activeColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.canvasBg,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedThumbColor = colors.onPrimary, checkedTrackColor = colors.primary),
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}
