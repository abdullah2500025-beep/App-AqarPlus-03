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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.FormatSize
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
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppFontOption
import com.example.data.local.AppFontScaleOption
import com.example.data.local.AppLanguageOption
import com.example.data.local.AvailableCountries
import com.example.data.local.AvailableCurrencies
import com.example.data.local.CompanySettings
import com.example.data.local.DEFAULT_APP_FONT_SCALE
import com.example.data.local.DateFormatOption
import com.example.data.local.MAX_APP_FONT_SCALE
import com.example.data.local.MIN_APP_FONT_SCALE
import com.example.data.local.NumberFormatOption
import com.example.data.local.normalizeAppFontScale
import com.example.notifications.NotificationPermissionHelper
import com.example.notifications.NotificationPermissionState
import com.example.ui.components.CurrencyDisplayHelper
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.SaudiRiyalBadgePill
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.emeraldSwitchColors
import com.example.localization.lLang
import com.example.localization.localizedDescription
import com.example.localization.localizedLabel
import com.example.localization.localizedName
import com.example.localization.localizedSubtitle
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalThemeController
import com.example.ui.theme.SaudiRiyalFontFamily
import com.example.ui.theme.SaudiRiyalFontSupport
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.fontFamilyForOption
import com.example.ui.theme.typographyForAppFont
import com.example.utils.Formatters
import kotlin.math.abs
import kotlin.math.roundToInt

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
    onFontScaleChange: (Float) -> Unit = {},
    onImportCustomFont: (Uri) -> Unit,
    onRemoveCustomFont: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onUpdatePinSecurity: (Boolean, String) -> Unit = { _, _ -> },
    onLockNow: () -> Unit,
    onLoadDemoData: () -> Unit,
    onClearAllData: () -> Unit,
    onEnablePin: (newPin: String) -> Unit = { _ -> },
    onChangePin: (currentPin: String, newPin: String) -> Unit = { _, _ -> },
    onDisablePin: (currentPin: String) -> Unit = { _ -> },
    pinSecurityError: String? = null,
    pinLockoutRemainingMillis: Long = 0L,
    onClearPinSecurityError: () -> Unit = {},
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
    onSyncNotificationsNow: () -> Unit = {},
    isRouteActive: Boolean = true,
    onSaveFullReceiptCustomization: ((CompanySettings) -> Unit)? = null,
    onRestoreDefaultReceiptSettings: (() -> Unit)? = null,
    onSaveReceiptAndReportPrefs: ((
        receiptTemplateStyle: String,
        receiptShowLogo: Boolean,
        receiptShowTaxInfo: Boolean,
        receiptShowTenantPhone: Boolean,
        receiptShowUnitDetails: Boolean,
        receiptShowNotes: Boolean,
        reportShowSummaryCards: Boolean,
        reportShowExpensesSection: Boolean,
        reportShowContractsSection: Boolean
    ) -> Unit)? = null,
    storageStats: com.example.storage.StorageOptimizationStats = com.example.storage.StorageOptimizationStats(),
    onRefreshStorageStats: () -> Unit = {},
    onOptimizeExistingFiles: () -> Unit = {},
    onCleanOrphanFiles: (List<String>) -> Unit = {},
    onClearCaches: () -> Unit = {},
    onUpdateStorageOptimizationPrefs: (autoOptimize: Boolean, compressBeforeEncrypt: Boolean) -> Unit = { _, _ -> }
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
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

    var pendingEnablePinSetup by remember(settings.pinEnabled) { mutableStateOf(false) }
    var currentPinInput by remember { mutableStateOf("") }
    var newPinInput by remember(settings.pinEnabled) { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var disableDialogPinInput by remember { mutableStateOf("") }
    var disableDialogLocalError by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showOrphanReviewDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.pinEnabled) {
        if (!settings.pinEnabled) {
            showDisablePinDialog = false
            disableDialogPinInput = ""
            disableDialogLocalError = null
            currentPinInput = ""
            newPinInput = ""
        } else {
            pendingEnablePinSetup = false
            currentPinInput = ""
            newPinInput = ""
        }
    }
    var autoOptimizePref by remember(settings.autoOptimizeMediaOnImport) {
        mutableStateOf(settings.autoOptimizeMediaOnImport)
    }
    var localEncryptPref by remember(settings.compressBeforeEncryptLocal) {
        mutableStateOf(settings.compressBeforeEncryptLocal)
    }

    LaunchedEffect(isRouteActive) {
        if (isRouteActive) {
            onRefreshStorageStats()
        }
    }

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
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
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
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(tr("السمات والمظهر (Theme Provider)", "Themes & Appearance"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text(tr("التبديل بين الوضع النهاري والليلي وألوان Material 3 الديناميكية", "Switch between light/dark modes and Material 3 dynamic colors"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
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
                            val isModeSelected = themeState.themeMode == mode
                            FilterChip(
                                selected = isModeSelected,
                                onClick = { themeController.setThemeMode(mode) },
                                label = { Text(mode.localizedLabel(lang), maxLines = 1) },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(isModeSelected),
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
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.primaryAccent)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(tr("ألوان النظام الديناميكية (Material 3)", "Dynamic System Colors (Material 3)"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text(
                                        if (themeState.supportsDynamicColor)
                                            tr("استخلاص الألوان تلقائياً من خلفية جهازك", "Automatically match colors from your device wallpaper")
                                        else
                                            tr("متاح على أندرويد 12 فأحدث (يتم استخدام السمات المخصصة)", "Available on Android 12+ (using curated themes)"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            Switch(
                                checked = themeState.useDynamicColor,
                                enabled = themeState.supportsDynamicColor,
                                onCheckedChange = { themeController.setUseDynamicColor(it) },
                                colors = emeraldSwitchColors(),
                                modifier = Modifier.testTag("dynamic_color_switch")
                            )
                        }
                    }

                    // Curated Brand Presets (adapt automatically to Light/Dark mode)
                    AnimatedVisibility(visible = !themeState.useDynamicColor || !themeState.supportsDynamicColor) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(tr("سمات الهوية اللونية", "Color Identity Presets"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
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

        // 2. App Font Selection & Custom Font Upload (.ttf / .otf)
        item {
            val activeFontOption = AppFontOption.fromKey(settings.appFontKey)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.TextFields, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(tr("خط البرنامج والخطوط المخصصة", "App Typography & Custom Fonts"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text(tr("اختر من الخطوط المدمجة أو أضف ملف خط جديد (.ttf / .otf)", "Choose a built-in typeface or import a custom font file (.ttf / .otf)"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    val riyalGlyphSupportedInFonts = remember { SaudiRiyalFontSupport.isGlyphSupported(context) }
                    AppFontOption.entries.filter { it != AppFontOption.CUSTOM }.forEach { fontOpt ->
                        val isSelected = activeFontOption == fontOpt
                        val previewFamily = fontFamilyForOption(fontOpt.name, settings.customFontPath)
                        val currencyTokenSpec = CurrencyDisplayHelper.resolveSpec(
                            context = context,
                            amount = 123450.0,
                            currencySymbol = if (fontOpt == AppFontOption.SAUDI && riyalGlyphSupportedInFonts) {
                                SaudiRiyalFontSupport.SYMBOL_STRING
                            } else {
                                settings.currencySymbol
                            }
                        )
                        val previewPrefix = tr("معاينة", "Preview")
                        val previewBodyText = buildAnnotatedString {
                            append("${fontOpt.localizedDescription(lang)} • $previewPrefix: ")
                            append(
                                CurrencyDisplayHelper.buildComposeCurrencyAnnotatedString(
                                    spec = currencyTokenSpec,
                                    baseTextStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = previewFamily),
                                    symbolWeight = FontWeight.Bold,
                                    symbolScale = 1.2f
                                )
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) colors.primaryAccent.copy(alpha = 0.1f) else colors.canvasBg,
                            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.primaryAccent else colors.border),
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
                                        text = fontOpt.localizedName(lang),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = previewFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = previewBodyText,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = previewFamily),
                                        color = colors.textMuted
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (fontOpt == AppFontOption.SAUDI && riyalGlyphSupportedInFonts) {
                                        SaudiRiyalBadgePill(
                                            currencySymbol = SaudiRiyalFontSupport.SYMBOL_STRING,
                                            accentColor = colors.primaryAccent
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = tr("مفعل", "Active"), tint = colors.primaryAccent)
                                    }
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
                            color = if (isCustomSelected) colors.primaryAccent.copy(alpha = 0.1f) else colors.canvasBg,
                            border = BorderStroke(if (isCustomSelected) 1.5.dp else 1.dp, if (isCustomSelected) colors.primaryAccent else colors.border),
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
                                    Icon(Icons.Rounded.FontDownload, contentDescription = null, tint = colors.primaryAccent)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        val fallbackCustomName = tr("خط مخصص", "Custom Font")
                                        Text(
                                            text = tr("خط مستورد: ${settings.customFontName.ifBlank { fallbackCustomName }}", "Imported Font: ${settings.customFontName.ifBlank { fallbackCustomName }}"),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = customFamily),
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = tr("معاينة: Aqar Plus • عقار بلس 123,450 ${settings.currencySymbol}", "Preview: Aqar Plus 123,450 ${settings.currencySymbol}"),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = customFamily),
                                            color = colors.textMuted
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isCustomSelected) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = tr("مفعل", "Active"), tint = colors.primaryAccent)
                                    }
                                    IconButton(onClick = onRemoveCustomFont) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف الخط المخصص", "Delete custom font"), tint = colors.error)
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-opentype", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("import_custom_font_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr("استيراد وتثبيت خط جديد (.ttf / .otf)", "Import & Install Custom Font (.ttf / .otf)"),
                            color = colors.primaryAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.7f))

                    // App Font Scale Controls (works identically across built-in & custom fonts)
                    var selectedFontScale by remember(settings.fontScale) {
                        mutableFloatStateOf(normalizeAppFontScale(settings.fontScale))
                    }
                    val scalePercent = (selectedFontScale * 100f).roundToInt()
                    val isDefaultScale = abs(selectedFontScale - DEFAULT_APP_FONT_SCALE) < 0.015f
                    val previewTypography = remember(
                        settings.appFontKey,
                        settings.customFontPath,
                        selectedFontScale,
                        lang
                    ) {
                        typographyForAppFont(
                            appFontKey = settings.appFontKey,
                            customFontPath = settings.customFontPath,
                            fontScale = selectedFontScale,
                            languageCode = lang
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.canvasBg,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_font_scale_section")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.FormatSize,
                                            contentDescription = null,
                                            tint = colors.primaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = tr("حجم خط التطبيق", "App Font Size"),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = tr(
                                                "يطبق على الخط المحدد سواء المدمج أو المخصص",
                                                "Applies to both built-in and custom fonts"
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = colors.primaryAccent.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.30f)),
                                        modifier = Modifier.testTag("settings_font_scale_badge")
                                    ) {
                                        Text(
                                            text = "$scalePercent%",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (!isDefaultScale) {
                                        TextButton(
                                            onClick = {
                                                selectedFontScale = DEFAULT_APP_FONT_SCALE
                                                onFontScaleChange(DEFAULT_APP_FONT_SCALE)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.testTag("settings_font_scale_reset")
                                        ) {
                                            Text(
                                                text = tr("إعادة", "Reset"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.primaryAccent
                                            )
                                        }
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AppFontScaleOption.entries.forEach { presetOpt ->
                                    val isPresetSelected = abs(selectedFontScale - presetOpt.scale) < 0.03f
                                    FilterChip(
                                        selected = isPresetSelected,
                                        onClick = {
                                            selectedFontScale = presetOpt.scale
                                            onFontScaleChange(presetOpt.scale)
                                        },
                                        label = {
                                            Text(
                                                text = "${tr(presetOpt.arabicLabel, presetOpt.englishLabel)} ${(presetOpt.scale * 100f).roundToInt()}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(isPresetSelected),
                                        modifier = Modifier.testTag("settings_font_scale_${presetOpt.name}")
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "A-",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textMuted
                                )
                                Slider(
                                    value = selectedFontScale,
                                    onValueChange = { raw ->
                                        val snapped = normalizeAppFontScale((raw * 100f).roundToInt() / 100f)
                                        selectedFontScale = snapped
                                        onFontScaleChange(snapped)
                                    },
                                    valueRange = MIN_APP_FONT_SCALE..MAX_APP_FONT_SCALE,
                                    steps = 8,
                                    colors = SliderDefaults.colors(
                                        thumbColor = colors.primaryAccent,
                                        activeTrackColor = colors.primaryAccent,
                                        inactiveTrackColor = colors.border
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_font_scale_slider")
                                )
                                Text(
                                    text = "A+",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }

                            // Live Typography Hierarchy + Bilingual + Currency Preview
                            val activeFontLabel = if (activeFontOption == AppFontOption.CUSTOM) {
                                settings.customFontName.ifBlank { tr("خط مخصص", "Custom Font") }
                            } else {
                                activeFontOption.localizedName(lang)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.border.copy(alpha = 0.8f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_font_live_preview")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tr("معاينة فورية للهرمية البصرية", "Live Typography Preview"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                        StatusPill(
                                            text = activeFontLabel,
                                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                            contentColor = colors.primaryAccent
                                        )
                                    }
                                    Text(
                                        text = tr("إجمالي التحصيل الشهري • Aqar Plus", "Monthly Collection Overview • Aqar Plus"),
                                        style = previewTypography.titleLarge,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = tr(
                                            "تفاصيل العقد والوحدة السكنية مع أرقام واضحة 123,450",
                                            "Lease details and property metrics with crisp digits 123,450"
                                        ),
                                        style = previewTypography.bodyMedium,
                                        color = colors.textMuted
                                    )
                                    val liveCurrencySpec = CurrencyDisplayHelper.resolveSpec(
                                        context = context,
                                        amount = 123450.0,
                                        currencySymbol = settings.currencySymbol
                                    )
                                    Text(
                                        text = CurrencyDisplayHelper.buildComposeCurrencyAnnotatedString(
                                            spec = liveCurrencySpec,
                                            baseTextStyle = previewTypography.headlineMedium,
                                            symbolWeight = FontWeight.Bold,
                                            symbolColor = colors.primaryAccent
                                        ),
                                        style = previewTypography.headlineMedium,
                                        color = colors.primaryAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Language, Date, Numbers, Country & Currency
        item {
            val activeCurrencySymbol = currencySymbolText.trim().ifBlank { selectedCurrency.symbol }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Language, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(tr("اللغة والتنسيق والعملة والبلد", "Language, Formatting, Country & Currency"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text(tr("تخصيص لغة التطبيق وتنسيق التاريخ والأرقام ورمز العملة", "Customize app language, date & number formatting, and currency symbol"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }

                    EmeraldDropdownSelector(
                        label = tr("لغة التطبيق (Language)", "App Language"),
                        selectedText = selectedLang.localizedLabel(lang),
                        options = AppLanguageOption.entries,
                        optionLabel = { it.localizedLabel(lang) },
                        onSelect = { chosenLang ->
                            selectedLang = chosenLang
                            onSavePreferences(
                                chosenLang.code,
                                selectedDateFmt.key,
                                selectedNumFmt.key,
                                selectedCountry.code,
                                selectedCurrency.code,
                                activeCurrencySymbol
                            )
                        },
                        leadingIcon = Icons.Rounded.Language,
                        testTag = "settings_language_dropdown"
                    )

                    EmeraldDropdownSelector(
                        label = tr("تنسيق التاريخ", "Date Format"),
                        selectedText = selectedDateFmt.localizedLabel(lang),
                        options = DateFormatOption.entries,
                        optionLabel = { it.localizedLabel(lang) },
                        onSelect = { selectedDateFmt = it },
                        leadingIcon = Icons.Rounded.CalendarMonth,
                        testTag = "settings_date_format_dropdown"
                    )

                    EmeraldDropdownSelector(
                        label = tr("تنسيق الأرقام", "Number Format"),
                        selectedText = selectedNumFmt.localizedLabel(lang),
                        options = NumberFormatOption.entries,
                        optionLabel = { it.localizedLabel(lang) },
                        onSelect = { selectedNumFmt = it },
                        leadingIcon = Icons.Rounded.Pin,
                        testTag = "settings_number_format_dropdown"
                    )

                    EmeraldDropdownSelector(
                        label = tr("البلد", "Country"),
                        selectedText = selectedCountry.localizedName(lang),
                        options = AvailableCountries,
                        optionLabel = { it.localizedName(lang) },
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
                        label = tr("العملة المستخدمة", "Currency"),
                        selectedText = activeCurrencySymbol,
                        options = AvailableCurrencies,
                        optionLabel = { "${it.localizedName(lang)} (${it.symbol})" },
                        onSelect = { chosen ->
                            selectedCurrency = chosen
                            currencySymbolText = chosen.symbol
                        },
                        leadingIcon = Icons.Rounded.CurrencyExchange,
                        testTag = "settings_currency_dropdown"
                    )

                    // Currency Symbol Selector + Custom Symbol Input + Live Preview
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("رمز العملة المعروض (اختر الرمز أو اكتب رمزاً مخصصاً)", "Displayed Currency Symbol (Pick or enter custom)"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        val riyalGlyphOk = remember { SaudiRiyalFontSupport.isGlyphSupported(context) }
                        val quickSymbols = remember(selectedCurrency, riyalGlyphOk) {
                            val newRiyal = if (riyalGlyphOk) listOf(SaudiRiyalFontSupport.SYMBOL_STRING) else emptyList()
                            (newRiyal + selectedCurrency.altSymbols + listOf("﷼", "$", "€", "£", "₺"))
                                .distinct()
                                .filter { it != SaudiRiyalFontSupport.SYMBOL_STRING || riyalGlyphOk }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickSymbols.forEach { sym ->
                                val isSymbolSelected = currencySymbolText == sym
                                val isNewRiyal = sym == SaudiRiyalFontSupport.SYMBOL_STRING
                                val newRiyalSpoken = tr("رمز الريال السعودي الجديد", "New Saudi Riyal Symbol")
                                FilterChip(
                                    selected = isSymbolSelected,
                                    onClick = { currencySymbolText = sym },
                                    label = {
                                        if (isNewRiyal) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Text(
                                                    text = sym,
                                                    fontFamily = SaudiRiyalFontFamily,
                                                    fontSize = MaterialTheme.typography.titleMedium.fontSize * 1.15f,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = tr("جديد", "New"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        } else {
                                            Text(sym, fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    colors = emeraldFilterChipColors(),
                                    border = emeraldFilterChipBorder(isSymbolSelected),
                                    modifier = if (isNewRiyal) {
                                        Modifier
                                            .semantics { contentDescription = newRiyalSpoken }
                                            .testTag("settings_currency_chip_saudi_riyal_new")
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }
                        EmeraldTextField(
                            value = currencySymbolText,
                            onValueChange = { currencySymbolText = it },
                            label = tr("رمز العملة المخصص", "Custom Currency Symbol"),
                            placeholder = tr("مثال: ر.س أو ﷼ أو $", "e.g., SAR, ﷼, or $"),
                            leadingIcon = Icons.Rounded.CurrencyExchange,
                            trailingIcon = if (SaudiRiyalFontSupport.isSaudiRiyalCurrency(activeCurrencySymbol)) {
                                {
                                    SaudiRiyalBadgePill(
                                        currencySymbol = activeCurrencySymbol,
                                        accentColor = colors.primaryAccent,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            imeAction = ImeAction.Done,
                            testTag = "settings_custom_currency_symbol_input"
                        )
                        val previewSpec = remember(activeCurrencySymbol, lang) {
                            CurrencyDisplayHelper.resolveSpec(
                                context = context,
                                amount = 3500.0,
                                currencySymbol = activeCurrencySymbol
                            )
                        }
                        val previewLabelStyle = MaterialTheme.typography.labelLarge
                        val amountPreviewText = remember(previewSpec, previewLabelStyle, lang) {
                            buildAnnotatedString {
                                append(if (lang == "en") "Amount Preview: " else "معاينة التنسيق المالي: ")
                                append(
                                    CurrencyDisplayHelper.buildComposeCurrencyAnnotatedString(
                                        spec = previewSpec,
                                        baseTextStyle = previewLabelStyle,
                                        symbolWeight = FontWeight.Bold,
                                        symbolScale = 1.25f
                                    )
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.primaryAccent.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = amountPreviewText,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.primaryAccent,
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
                                activeCurrencySymbol
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_preferences_button")
                    ) {
                        Text(tr("حفظ تفضيلات اللغة والتنسيق والعملة", "Save Language, Formatting & Currency"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        // 4. Local Notifications & Background Reminders
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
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
                                    .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (notificationsEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                    contentDescription = null,
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(tr("الإشعارات والتنبيهات المحلية", "Local Notifications & Reminders"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                                Text(tr("تعمل تلقائياً على الهاتف حتى عند إغلاق التطبيق", "Run automatically on-device even when the app is closed"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            }
                        }
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { enabled ->
                                notificationsEnabled = enabled
                                persistNotifPrefs(enabled = enabled)
                            },
                            colors = emeraldSwitchColors(),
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
                                        tr("يتطلب Android 13+ السماح بصلاحية الإشعارات لإظهار تنبيهات الاستحقاقات والمهام.", "Android 13+ requires notification permission to show due date & task alerts."),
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
                                        Text(tr("السماح بصلاحية الإشعارات", "Allow Notification Permission"), color = colors.onPrimary)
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
                                        tr("الإشعارات معطلة من إعدادات نظام أندرويد لهذا التطبيق.", "Notifications are disabled in Android system settings for this app."),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.amberText
                                    )
                                    OutlinedButton(
                                        onClick = onOpenSystemNotificationSettings,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.primaryAccent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("settings_open_system_notification_settings_button")
                                    ) {
                                        Text(tr("فتح إعدادات الإشعارات في النظام", "Open System Notification Settings"), color = colors.primaryAccent)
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
                                        tr("صلاحية النظام مفعّلة • الجدولة التلقائية تعمل بعد إعادة التشغيل", "System permission granted • Auto-scheduling survives reboot"),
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
                                title = tr("إشعارات الإيجارات والاستحقاقات والدفعات", "Rent & Payment Due Alerts"),
                                subtitle = tr("تنبيه قبل الاستحقاق، يوم السداد، والمتأخرات", "Notify before due date, on due day, and when overdue"),
                                checked = notifyRentDue,
                                testTag = "settings_notify_rent_switch",
                                onCheckedChange = {
                                    notifyRentDue = it
                                    persistNotifPrefs(rent = it)
                                }
                            )
                            NotificationToggleRow(
                                title = tr("إشعارات انتهاء وتجديد العقود", "Contract Expiry & Renewal Alerts"),
                                subtitle = tr("تنبيهات متعددة قبل نهاية العقد وعند الانتهاء", "Reminders before contract end and on expiry"),
                                checked = notifyContractExpiry,
                                testTag = "settings_notify_contracts_switch",
                                onCheckedChange = {
                                    notifyContractExpiry = it
                                    persistNotifPrefs(contracts = it)
                                }
                            )
                            NotificationToggleRow(
                                title = tr("إشعارات المهام والمواعيد العقارية", "Tasks & Appointments Alerts"),
                                subtitle = tr("تذكير في موعد المهمة وتنبيه المهام المتأخرة", "Remind on due time and alert for overdue tasks"),
                                checked = notifyTasks,
                                testTag = "settings_notify_tasks_switch",
                                onCheckedChange = {
                                    notifyTasks = it
                                    persistNotifPrefs(tasks = it)
                                }
                            )
                            NotificationToggleRow(
                                title = tr("إشعارات الصيانة والمصروفات المستحقة", "Maintenance & Expense Alerts"),
                                subtitle = tr("متابعة طلبات الصيانة المعلقة والوحدات قيد الصيانة", "Track pending maintenance requests and units under repair"),
                                checked = notifyMaintenance,
                                testTag = "settings_notify_maintenance_switch",
                                onCheckedChange = {
                                    notifyMaintenance = it
                                    persistNotifPrefs(maint = it)
                                }
                            )

                            Text(tr("التذكير المسبق للدفعات والإيجارات", "Advance Rent Reminder"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(1, 3, 7).forEach { days ->
                                    val isSelected = rentLeadDays == days
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            rentLeadDays = days
                                            persistNotifPrefs(rentDays = days)
                                        },
                                        label = { Text(if (days == 1) tr("قبل يوم واحد", "1 day before") else tr("قبل $days أيام", "$days days before")) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(isSelected),
                                        modifier = Modifier.testTag("settings_rent_lead_$days")
                                    )
                                }
                            }

                            Text(tr("التذكير المسبق لانتهاء العقود", "Advance Contract Expiry Reminder"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(7, 15, 30).forEach { days ->
                                    val isSelected = contractLeadDays == days
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            contractLeadDays = days
                                            persistNotifPrefs(contractDays = days)
                                        },
                                        label = { Text(tr("قبل $days يوماً", "$days days before")) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(isSelected),
                                        modifier = Modifier.testTag("settings_contract_lead_$days")
                                    )
                                }
                            }

                            Text(tr("وقت إرسال التذكيرات اليومية", "Daily Reminder Time"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    8 to tr("8 صباحاً", "8:00 AM"),
                                    9 to tr("9 صباحاً", "9:00 AM"),
                                    12 to tr("12 ظهراً", "12:00 PM"),
                                    17 to tr("5 مساءً", "5:00 PM")
                                ).forEach { (hourVal, hourLabel) ->
                                    val isSelected = reminderHour == hourVal
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            reminderHour = hourVal
                                            persistNotifPrefs(hour = hourVal)
                                        },
                                        label = { Text(hourLabel) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(isSelected),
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
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("test_notification_button")
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr("إشعار تجريبي", "Test Alert"), color = colors.onPrimary)
                                }
                                OutlinedButton(
                                    onClick = onSyncNotificationsNow,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.primaryAccent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("sync_notifications_now_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr("فحص وجدولة", "Scan & Schedule"), color = colors.primaryAccent)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4B. Receipt & Report Customization Studio
        item {
            var expandReceiptStudio by remember { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expandReceiptStudio = !expandReceiptStudio }
                            .testTag("settings_receipt_studio_toggle"),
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
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(tr("تخصيص الإيصالات والتقارير", "Receipts & Reports Customization"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(tr("القوالب الثلاثة، لغة المستندات، QR، وجودة التصدير", "3 templates, document language, QR & export quality"), style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                            }
                        }
                        Text(
                            text = if (expandReceiptStudio) tr("إخفاء", "Hide") else tr("تخصيص", "Customize"),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    AnimatedVisibility(visible = expandReceiptStudio) {
                        ReceiptAndReportCustomizationCard(
                            settings = settings,
                            onSaveReceiptAndReportPrefs = onSaveReceiptAndReportPrefs ?: { _, _, _, _, _, _, _, _, _ -> },
                            onSaveFullCustomization = onSaveFullReceiptCustomization,
                            onRestoreDefaults = onRestoreDefaultReceiptSettings
                        )
                    }
                }
            }
        }

        // 5. Local Security & PIN Lock
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth()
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
                                    .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(tr("قفل التطبيق برمز دخول (PIN)", "PIN App Lock"), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(tr("حماية البيانات العقارية والمالية محلياً", "Protect property & financial records locally"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            }
                        }
                        Switch(
                            checked = settings.pinEnabled || pendingEnablePinSetup,
                            onCheckedChange = { enabled ->
                                onClearPinSecurityError()
                                pinError = null
                                if (settings.pinEnabled) {
                                    // Never disable directly from the toggle; require current PIN confirmation.
                                    if (!enabled) {
                                        disableDialogPinInput = ""
                                        disableDialogLocalError = null
                                        showDisablePinDialog = true
                                    }
                                } else {
                                    pendingEnablePinSetup = enabled
                                    newPinInput = ""
                                }
                            },
                            colors = emeraldSwitchColors(),
                            modifier = Modifier.testTag("settings_pin_lock_switch")
                        )
                    }

                    AnimatedVisibility(visible = settings.pinEnabled || pendingEnablePinSetup) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (settings.pinEnabled) {
                                EmeraldTextField(
                                    value = currentPinInput,
                                    onValueChange = { input ->
                                        if (input.length <= 4 && input.all { it in '0'..'9' }) {
                                            currentPinInput = input
                                            pinError = null
                                            onClearPinSecurityError()
                                        }
                                    },
                                    label = tr("رمز الحماية الحالي (4 أرقام)", "Current Security PIN (4 digits)"),
                                    placeholder = "••••",
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Next,
                                    leadingIcon = Icons.Rounded.Lock,
                                    testTag = "settings_current_pin_input"
                                )
                            }
                            EmeraldTextField(
                                value = newPinInput,
                                onValueChange = { input ->
                                    if (input.length <= 4 && input.all { it in '0'..'9' }) {
                                        newPinInput = input
                                        pinError = null
                                        onClearPinSecurityError()
                                    }
                                },
                                label = if (settings.pinEnabled) {
                                    tr("رمز الحماية الجديد (4 أرقام)", "New Security PIN (4 digits)")
                                } else {
                                    tr("تعيين رمز الحماية (4 أرقام)", "Set Security PIN (4 digits)")
                                },
                                placeholder = "••••",
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done,
                                leadingIcon = Icons.Rounded.Pin,
                                testTag = "settings_pin_input"
                            )
                            val displayedError = pinError ?: pinSecurityError
                            if (pinLockoutRemainingMillis > 0L) {
                                val remSecs = ((pinLockoutRemainingMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
                                Text(
                                    text = tr(
                                        "التحقق موقوف مؤقتاً لمدة $remSecs ثانية بعد عدة محاولات خاطئة.",
                                        "Verification temporarily locked for ${remSecs}s after failed attempts."
                                    ),
                                    color = colors.error,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.testTag("settings_pin_lockout_text")
                                )
                            } else if (!displayedError.isNullOrBlank()) {
                                Text(
                                    text = displayedError,
                                    color = colors.error,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.testTag("settings_pin_error_text")
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                val isCooldown = pinLockoutRemainingMillis > 0L
                                Button(
                                    onClick = {
                                        if (settings.pinEnabled) {
                                            if (!com.example.security.PinSecurityEngine.isValidPin(currentPinInput)) {
                                                pinError = lLang(lang, "أدخل الرمز الحالي المكوّن من 4 أرقام", "Enter current 4-digit PIN")
                                            } else if (!com.example.security.PinSecurityEngine.isValidPin(newPinInput)) {
                                                pinError = lLang(lang, "يجب أن يتكون الرمز الجديد من 4 أرقام", "New PIN must be 4 digits")
                                            } else {
                                                onChangePin(currentPinInput, newPinInput)
                                            }
                                        } else {
                                            if (!com.example.security.PinSecurityEngine.isValidPin(newPinInput)) {
                                                pinError = lLang(lang, "يجب أن يتكون الرمز من 4 أرقام", "PIN must be 4 digits")
                                            } else {
                                                onEnablePin(newPinInput)
                                            }
                                        }
                                    },
                                    enabled = !isCooldown,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_save_pin_button")
                                ) {
                                    Text(
                                        text = if (settings.pinEnabled) tr("تحديث الرمز", "Update PIN") else tr("تفعيل الرمز", "Enable PIN"),
                                        color = colors.onPrimary
                                    )
                                }
                                if (settings.pinEnabled) {
                                    OutlinedButton(
                                        onClick = onLockNow,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.primaryAccent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("settings_lock_now_button")
                                    ) {
                                        Text(tr("قفل الآن", "Lock Now"), color = colors.primaryAccent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Storage, Compression & Memory Optimization Dashboard
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_storage_dashboard_card")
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
                                    .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Storage, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    tr("محرك ضغط الملفات والذاكرة", "File Optimization & Memory"),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    tr("تحليل التخزين، التكرارات، الكاش وتنظيف الملفات", "Storage analytics, SHA-256 dedup & cache control"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefreshStorageStats,
                            modifier = Modifier.testTag("settings_storage_refresh_button")
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = tr("تحديث الإحصائيات", "Refresh stats"),
                                tint = colors.primaryAccent
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StorageMetricTile(
                            label = tr("الملفات المحسّنة", "Optimized Files"),
                            value = "${storageStats.optimizedFilesCount} / ${storageStats.totalTrackedFiles}",
                            subValue = if (storageStats.duplicateHitsCount > 0) {
                                tr("تكرارات مُوفرة: ${storageStats.duplicateHitsCount}", "Deduped: ${storageStats.duplicateHitsCount}")
                            } else {
                                tr("فحص SHA-256 مفعل", "SHA-256 dedup active")
                            },
                            modifier = Modifier.weight(1f)
                        )
                        StorageMetricTile(
                            label = tr("الحجم الحالي / الأصلي", "Current / Original"),
                            value = Formatters.formatFileSize(storageStats.totalCurrentBytes),
                            subValue = tr("الأصل: ${Formatters.formatFileSize(storageStats.totalOriginalBytes)}", "Orig: ${Formatters.formatFileSize(storageStats.totalOriginalBytes)}"),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StorageMetricTile(
                            label = tr("المساحة الموفّرة", "Space Saved"),
                            value = Formatters.formatFileSize(storageStats.totalSavedBytes),
                            subValue = String.format(java.util.Locale.US, "%.1f%%", storageStats.savingsPercent),
                            highlightAccent = true,
                            modifier = Modifier.weight(1f)
                        )
                        StorageMetricTile(
                            label = tr("الكاش والمصغّرات", "Cache & Thumbs"),
                            value = Formatters.formatFileSize(storageStats.cacheSizeBytes + storageStats.thumbnailsSizeBytes),
                            subValue = tr("${storageStats.thumbnailsCount} مصغّرة", "${storageStats.thumbnailsCount} thumbnails"),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (!storageStats.lastErrorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = storageStats.lastErrorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    NotificationToggleRow(
                        title = tr("ضغط الصور تلقائياً عند الاستيراد", "Auto-Optimize Media on Import"),
                        subtitle = tr("تقليل الأبعاد والحجم دون فقدان وضوح العقود والهويات", "Smart resize & WebP compression preserving legibility"),
                        checked = autoOptimizePref,
                        testTag = "settings_auto_optimize_switch",
                        onCheckedChange = { enabled ->
                            autoOptimizePref = enabled
                            onUpdateStorageOptimizationPrefs(enabled, localEncryptPref)
                        }
                    )

                    NotificationToggleRow(
                        title = tr("ضغط ثم تشفير الملفات الجديدة محلياً (AES-256)", "Compress & Encrypt Local Files (AES-256)"),
                        subtitle = tr("تشفير المرفقات الجديدة على الجهاز بعد ضغطها", "Compress payloads before local AES-256-GCM sealing"),
                        checked = localEncryptPref,
                        testTag = "settings_local_encrypt_switch",
                        onCheckedChange = { enabled ->
                            localEncryptPref = enabled
                            onUpdateStorageOptimizationPrefs(autoOptimizePref, enabled)
                        }
                    )

                    Button(
                        onClick = onOptimizeExistingFiles,
                        enabled = !storageStats.isOptimizing,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_optimize_files_button")
                    ) {
                        if (storageStats.isOptimizing) {
                            CircularProgressIndicator(
                                color = colors.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("جاري التحسين بالخلفية...", "Optimizing in background..."), color = colors.onPrimary)
                        } else {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("تحسين وضغط الملفات الحالية الآن", "Optimize Existing Files Now"), color = colors.onPrimary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClearCaches,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_clear_cache_button")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                tr("تفريغ الكاش", "Clear Cache"),
                                color = colors.primaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { showOrphanReviewDialog = true },
                            enabled = storageStats.orphanFilesCount > 0,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (storageStats.orphanFilesCount > 0) colors.amberBorder else colors.border
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_clean_orphans_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = if (storageStats.orphanFilesCount > 0) colors.amberText else colors.textMuted,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                tr("يتيمة (${storageStats.orphanFilesCount})", "Orphans (${storageStats.orphanFilesCount})"),
                                color = if (storageStats.orphanFilesCount > 0) colors.amberText else colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 7. Data Utilities
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(tr("إدارة قاعدة البيانات المحلية", "Local Database Utilities"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text(tr("تحميل بيانات تجريبية أو مسح التخزين المحلي", "Load sample demo data or wipe local storage"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        }
                    }
                    OutlinedButton(
                        onClick = onLoadDemoData,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("تحميل بيانات تجريبية للمعاينة", "Load Demo Sample Data"), color = colors.primaryAccent)
                    }
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("مسح جميع البيانات المحلية", "Clear All Local Data"), color = colors.error)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }
    }

    if (showOrphanReviewDialog) {
        AlertDialog(
            onDismissRequest = { showOrphanReviewDialog = false },
            containerColor = colors.surface,
            title = {
                Text(
                    tr("تنظيف الملفات غير المرتبطة", "Review Unreferenced Files"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            "تم العثور على ${storageStats.orphanFilesCount} ملفاً غير مرتبط بأي سجل نشط (${Formatters.formatFileSize(storageStats.orphanFilesBytes)}). لن يتم حذف أي ملف مرتبط بأكثر من سجل.",
                            "Found ${storageStats.orphanFilesCount} unreferenced files (${Formatters.formatFileSize(storageStats.orphanFilesBytes)}). No active or shared record attachment will be touched."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                    storageStats.orphanCandidates.take(5).forEach { cand ->
                        Text(
                            text = "• ${cand.fileName} (${Formatters.formatFileSize(cand.sizeBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (storageStats.orphanCandidates.size > 5) {
                        Text(
                            text = tr("وغيرها (${storageStats.orphanCandidates.size - 5})...", "and ${storageStats.orphanCandidates.size - 5} more..."),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOrphanReviewDialog = false
                        onCleanOrphanFiles(storageStats.orphanCandidates.map { it.filePath })
                    },
                    modifier = Modifier.testTag("settings_confirm_clean_orphans")
                ) {
                    Text(tr("حذف الملفات اليتيمة", "Clean Orphan Files"), color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showOrphanReviewDialog = false }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surface,
            title = { Text(tr("تأكيد مسح البيانات", "Confirm Data Wipe"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = { Text(tr("سيتم حذف كافة العقارات والوحدات والمستأجرين والسندات والمصاريف من الهاتف نهائياً.", "All properties, units, tenants, receipts, and expenses will be permanently deleted from this device."), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearAllData()
                }) { Text(tr("مسح الكل", "Delete All"), color = colors.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
        )
    }

    if (showDisablePinDialog && settings.pinEnabled) {
        val isCooldown = pinLockoutRemainingMillis > 0L
        AlertDialog(
            onDismissRequest = {
                showDisablePinDialog = false
                disableDialogPinInput = ""
                disableDialogLocalError = null
                onClearPinSecurityError()
            },
            containerColor = colors.surface,
            title = {
                Text(
                    tr("التحقق لإيقاف قفل التطبيق", "Verify PIN to Disable Lock"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("settings_disable_pin_dialog")
                ) {
                    Text(
                        tr(
                            "أدخل رمز الحماية الحالي لإلغاء تفعيل قفل التطبيق.",
                            "Enter your current security PIN to disable app lock."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                    EmeraldTextField(
                        value = disableDialogPinInput,
                        onValueChange = { input ->
                            if (input.length <= 4 && input.all { it in '0'..'9' }) {
                                disableDialogPinInput = input
                                disableDialogLocalError = null
                                onClearPinSecurityError()
                            }
                        },
                        label = tr("رمز الحماية الحالي", "Current PIN"),
                        placeholder = "••••",
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                        leadingIcon = Icons.Rounded.Lock,
                        testTag = "settings_disable_pin_current_input"
                    )
                    val dialogError = disableDialogLocalError ?: pinSecurityError
                    if (isCooldown) {
                        val remSecs = ((pinLockoutRemainingMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
                        Text(
                            text = tr(
                                "التحقق موقوف مؤقتاً لمدة $remSecs ثانية.",
                                "Temporarily locked for ${remSecs}s."
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.error,
                            modifier = Modifier.testTag("settings_disable_pin_error_text")
                        )
                    } else if (!dialogError.isNullOrBlank()) {
                        Text(
                            text = dialogError,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.error,
                            modifier = Modifier.testTag("settings_disable_pin_error_text")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isCooldown,
                    onClick = {
                        if (!com.example.security.PinSecurityEngine.isValidPin(disableDialogPinInput)) {
                            disableDialogLocalError = lLang(lang, "أدخل رمز الحماية الحالي المكوّن من 4 أرقام", "Enter current 4-digit PIN")
                        } else {
                            onDisablePin(disableDialogPinInput)
                        }
                    },
                    modifier = Modifier.testTag("settings_confirm_disable_pin_button")
                ) {
                    Text(
                        tr("إيقاف القفل", "Disable Lock"),
                        color = if (isCooldown) colors.textMuted else colors.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDisablePinDialog = false
                        disableDialogPinInput = ""
                        disableDialogLocalError = null
                        onClearPinSecurityError()
                    },
                    modifier = Modifier.testTag("settings_cancel_disable_pin_button")
                ) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        )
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
                colors = emeraldSwitchColors(),
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}
