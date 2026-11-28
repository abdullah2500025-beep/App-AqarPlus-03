package com.example.ui.screens

import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppFontOption
import com.example.data.local.AppFontScaleOption
import com.example.data.local.CompanySettings
import com.example.data.local.DEFAULT_APP_FONT_SCALE
import com.example.data.local.MAX_APP_FONT_SCALE
import com.example.data.local.MIN_APP_FONT_SCALE
import com.example.data.local.normalizeAppFontScale
import com.example.localization.localizedDescription
import com.example.localization.localizedLabel
import com.example.localization.localizedName
import com.example.localization.localizedSubtitle
import com.example.localization.tr
import com.example.notifications.NotificationPermissionState
import com.example.storage.StorageOptimizationStats
import com.example.ui.components.CurrencyDisplayHelper
import com.example.ui.components.SaudiRiyalBadgePill
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.emeraldSwitchColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SaudiRiyalFontSupport
import com.example.ui.theme.ThemeController
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeState
import com.example.ui.theme.fontFamilyForOption
import com.example.ui.theme.paletteForPreset
import com.example.ui.theme.typographyForAppFont
import com.example.utils.Formatters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun SettingsAppearanceSection(
    themeState: ThemeState,
    themeController: ThemeController
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MoreSectionHeader(
            title = tr("السمات والمظهر العام", "Themes & Appearance"),
            badgeText = themeState.themeMode.localizedLabel(lang)
        )
        MoreInsetCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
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
                            label = { Text(mode.localizedLabel(lang), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(isModeSelected),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_mode_${mode.name}")
                        )
                    }
                }

                HorizontalDivider(color = colors.border.copy(alpha = 0.45f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.13f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(19.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(tr("ألوان النظام الديناميكية (Material 3)", "Dynamic System Colors (Material 3)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(
                                if (themeState.supportsDynamicColor)
                                    tr("استخلاص الألوان تلقائياً من خلفية جهازك", "Automatically match colors from your device wallpaper")
                                else
                                    tr("متاح على أندرويد 12 فأحدث (يتم استخدام السمات المخصصة)", "Available on Android 12+ (using curated themes)"),
                                style = MaterialTheme.typography.labelSmall,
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

                AnimatedVisibility(visible = !themeState.useDynamicColor || !themeState.supportsDynamicColor) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(color = colors.border.copy(alpha = 0.45f))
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsTypographySection(
    settings: CompanySettings,
    context: Context,
    onSelectFont: (String) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onLaunchCustomFontPicker: () -> Unit,
    onRemoveCustomFont: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val activeFontOption = AppFontOption.fromKey(settings.appFontKey)
    val riyalGlyphSupportedInFonts = remember { SaudiRiyalFontSupport.isGlyphSupported(context) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MoreSectionHeader(
            title = tr("الخطوط وحجم النص", "Typography & Font Size"),
            badgeText = if (activeFontOption == AppFontOption.CUSTOM) {
                settings.customFontName.ifBlank { tr("خط مخصص", "Custom Font") }
            } else {
                activeFontOption.localizedName(lang)
            }
        )
        MoreInsetCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) colors.primaryAccent.copy(alpha = 0.09f) else colors.canvasBg,
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.primaryAccent else colors.border.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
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

                if (settings.customFontPath.isNotBlank()) {
                    val isCustomSelected = activeFontOption == AppFontOption.CUSTOM
                    val customFamily = fontFamilyForOption(AppFontOption.CUSTOM.name, settings.customFontPath)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCustomSelected) colors.primaryAccent.copy(alpha = 0.09f) else colors.canvasBg,
                        border = BorderStroke(if (isCustomSelected) 1.5.dp else 1.dp, if (isCustomSelected) colors.primaryAccent else colors.border.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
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
                                IconButton(
                                    onClick = onRemoveCustomFont,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف الخط المخصص", "Delete custom font"), tint = colors.error)
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onLaunchCustomFontPicker,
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

                HorizontalDivider(color = colors.border.copy(alpha = 0.55f))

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
                                        fontWeight = FontWeight.Bold,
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
                            Text("A-", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = colors.textMuted)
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
                            Text("A+", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.primaryAccent)
                        }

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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsNotificationsSection(
    notificationsEnabled: Boolean,
    notifyRentDue: Boolean,
    notifyContractExpiry: Boolean,
    notifyTasks: Boolean,
    notifyMaintenance: Boolean,
    rentLeadDays: Int,
    contractLeadDays: Int,
    reminderHour: Int,
    notifPermissionState: NotificationPermissionState,
    onToggleMaster: (Boolean) -> Unit,
    onToggleRent: (Boolean) -> Unit,
    onToggleContracts: (Boolean) -> Unit,
    onToggleTasks: (Boolean) -> Unit,
    onToggleMaintenance: (Boolean) -> Unit,
    onSelectRentLead: (Int) -> Unit,
    onSelectContractLead: (Int) -> Unit,
    onSelectReminderHour: (Int) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onTestNotification: () -> Unit,
    onSyncNotificationsNow: () -> Unit
) {
    val colors = AppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MoreSectionHeader(
            title = tr("مركز الإشعارات والتنبيهات", "Notifications & Reminders"),
            badgeText = if (notificationsEnabled) tr("مفعّلة", "Active") else tr("متوقفة", "Paused"),
            badgeContainerColor = if (notificationsEnabled) colors.successBg else colors.surfaceSubtle,
            badgeContentColor = if (notificationsEnabled) colors.successText else colors.textMuted
        )
        MoreInsetCard(
            modifier = Modifier.testTag("settings_notifications_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            Text(
                                tr("الإشعارات والتنبيهات المحلية", "Local Notifications & Reminders"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                tr("تعمل تلقائياً على الهاتف حتى عند إغلاق التطبيق", "Run automatically on-device even when the app is closed"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = onToggleMaster,
                        colors = emeraldSwitchColors(),
                        modifier = Modifier.testTag("settings_notifications_master_switch")
                    )
                }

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
                                    onClick = onRequestPermission,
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
                                    onClick = onOpenSystemSettings,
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
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border.copy(alpha = 0.8f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                SettingsInsetToggleRow(
                                    title = tr("إشعارات الإيجارات والاستحقاقات والدفعات", "Rent & Payment Due Alerts"),
                                    subtitle = tr("تنبيه قبل الاستحقاق، يوم السداد، والمتأخرات", "Notify before due date, on due day, and when overdue"),
                                    checked = notifyRentDue,
                                    testTag = "settings_notify_rent_switch",
                                    onCheckedChange = onToggleRent
                                )
                                HorizontalDivider(color = colors.border.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 12.dp))
                                SettingsInsetToggleRow(
                                    title = tr("إشعارات انتهاء وتجديد العقود", "Contract Expiry & Renewal Alerts"),
                                    subtitle = tr("تنبيهات متعددة قبل نهاية العقد وعند الانتهاء", "Reminders before contract end and on expiry"),
                                    checked = notifyContractExpiry,
                                    testTag = "settings_notify_contracts_switch",
                                    onCheckedChange = onToggleContracts
                                )
                                HorizontalDivider(color = colors.border.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 12.dp))
                                SettingsInsetToggleRow(
                                    title = tr("إشعارات المهام والمواعيد العقارية", "Tasks & Appointments Alerts"),
                                    subtitle = tr("تذكير في موعد المهمة وتنبيه المهام المتأخرة", "Remind on due time and alert for overdue tasks"),
                                    checked = notifyTasks,
                                    testTag = "settings_notify_tasks_switch",
                                    onCheckedChange = onToggleTasks
                                )
                                HorizontalDivider(color = colors.border.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 12.dp))
                                SettingsInsetToggleRow(
                                    title = tr("إشعارات الصيانة والمصروفات المستحقة", "Maintenance & Expense Alerts"),
                                    subtitle = tr("متابعة طلبات الصيانة المعلقة والوحدات قيد الصيانة", "Track pending maintenance requests and units under repair"),
                                    checked = notifyMaintenance,
                                    testTag = "settings_notify_maintenance_switch",
                                    onCheckedChange = onToggleMaintenance
                                )
                            }
                        }

                        Text(tr("التذكير المسبق للدفعات والإيجارات", "Advance Rent Reminder"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(1, 3, 7).forEach { days ->
                                val isSelected = rentLeadDays == days
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onSelectRentLead(days) },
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
                                    onClick = { onSelectContractLead(days) },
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
                                    onClick = { onSelectReminderHour(hourVal) },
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
                                Text(tr("إشعار تجريبي", "Test Alert"), color = colors.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                Text(tr("فحص وجدولة", "Scan & Schedule"), color = colors.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsStorageSection(
    storageStats: StorageOptimizationStats,
    autoOptimizePref: Boolean,
    localEncryptPref: Boolean,
    onRefreshStorageStats: () -> Unit,
    onToggleAutoOptimize: (Boolean) -> Unit,
    onToggleLocalEncrypt: (Boolean) -> Unit,
    onOptimizeExistingFiles: () -> Unit,
    onClearCaches: () -> Unit,
    onReviewOrphans: () -> Unit
) {
    val colors = AppColors.current
    val savingsProgress = (storageStats.savingsPercent / 100.0).toFloat().coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MoreSectionHeader(
            title = tr("التخزين الذكي وضغط الملفات", "Smart Storage & Optimization"),
            badgeText = String.format(Locale.US, "%.0f%% %s", storageStats.savingsPercent, tr("توفير", "saved"))
        )
        MoreInsetCard(
            modifier = Modifier.testTag("settings_storage_dashboard_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                tr("تحليل التخزين، التكرارات، الكاش وتنظيف الملفات", "Storage analytics, SHA-256 dedup & cache control"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefreshStorageStats,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_storage_refresh_button")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = tr("تحديث الإحصائيات", "Refresh stats"),
                            tint = colors.primaryAccent
                        )
                    }
                }

                if (storageStats.totalOriginalBytes > 0L) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                tr("كفاءة الضغط والاستخدام", "Compression Efficiency"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            Text(
                                "${Formatters.formatFileSize(storageStats.totalCurrentBytes)} / ${Formatters.formatFileSize(storageStats.totalOriginalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (1f - savingsProgress).coerceIn(0.05f, 1f) },
                            color = colors.primaryAccent,
                            trackColor = colors.progressTrack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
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
                        subValue = String.format(Locale.US, "%.1f%%", storageStats.savingsPercent),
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

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.border.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsInsetToggleRow(
                            title = tr("ضغط الصور تلقائياً عند الاستيراد", "Auto-Optimize Media on Import"),
                            subtitle = tr("تقليل الأبعاد والحجم دون فقدان وضوح العقود والهويات", "Smart resize & WebP compression preserving legibility"),
                            checked = autoOptimizePref,
                            testTag = "settings_auto_optimize_switch",
                            onCheckedChange = onToggleAutoOptimize
                        )
                        HorizontalDivider(color = colors.border.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 12.dp))
                        SettingsInsetToggleRow(
                            title = tr("ضغط ثم تشفير الملفات الجديدة محلياً (AES-256)", "Compress & Encrypt Local Files (AES-256)"),
                            subtitle = tr("تشفير المرفقات الجديدة على الجهاز بعد ضغطها", "Compress payloads before local AES-256-GCM sealing"),
                            checked = localEncryptPref,
                            testTag = "settings_local_encrypt_switch",
                            onCheckedChange = onToggleLocalEncrypt
                        )
                    }
                }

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
                        CircularProgressIndicator(color = colors.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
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
                        Text(tr("تفريغ الكاش", "Clear Cache"), color = colors.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = onReviewOrphans,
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
}

@Composable
internal fun StorageMetricTile(
    label: String,
    value: String,
    subValue: String,
    highlightAccent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlightAccent) colors.primaryAccent.copy(alpha = 0.08f) else colors.canvasBg,
        border = BorderStroke(1.dp, if (highlightAccent) colors.primaryAccent.copy(alpha = 0.35f) else colors.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlightAccent) colors.primaryAccent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(subValue, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ThemePresetCard(
    preset: AppThemePreset,
    isDarkPreview: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColors = AppColors.current
    val lang = LocalAppLanguage.current
    val preview = paletteForPreset(preset, isDarkPreview)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeColors.primaryAccent.copy(alpha = 0.1f) else activeColors.canvasBg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) activeColors.primaryAccent else activeColors.border),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("settings_theme_${preset.name}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(preview.canvasBg)
                    .border(1.dp, preview.border, RoundedCornerShape(10.dp))
                    .padding(6.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(preview.heroGradientStart)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(preview.surface)
                                .border(0.75.dp, preview.border, RoundedCornerShape(4.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(horizontal = 4.dp)
                                    .width(14.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(preview.primaryAccent)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(preview.surface)
                                .border(0.75.dp, preview.border, RoundedCornerShape(4.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(horizontal = 4.dp)
                                    .width(14.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(preview.secondaryAccent)
                            )
                        }
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = tr("مفعل", "Active"),
                        tint = preview.onHero,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(16.dp)
                    )
                }
            }

            Text(
                text = preset.localizedName(lang),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = activeColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = preset.localizedSubtitle(lang),
                style = MaterialTheme.typography.labelSmall,
                color = activeColors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SettingsInsetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = AppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = emeraldSwitchColors(),
            modifier = Modifier.testTag(testTag)
        )
    }
}
