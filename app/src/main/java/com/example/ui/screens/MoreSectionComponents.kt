package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.CompanySettings
import com.example.localization.lLang
import com.example.localization.tr
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import java.io.File

enum class MoreSectionGroup {
    OPERATIONS,
    FINANCIALS,
    MARKETING,
    CUSTOMIZATION,
    DATA_BACKUP,
    SETTINGS_SUPPORT;

    fun localizedTitle(lang: String): String = when (this) {
        OPERATIONS -> lLang(lang, "العمليات", "Operations")
        FINANCIALS -> lLang(lang, "المالية", "Financials")
        MARKETING -> lLang(lang, "التسويق", "Marketing")
        CUSTOMIZATION -> lLang(lang, "الهوية", "Identity")
        DATA_BACKUP -> lLang(lang, "النسخ", "Backup")
        SETTINGS_SUPPORT -> lLang(lang, "النظام", "System")
    }

    fun icon(): ImageVector = when (this) {
        OPERATIONS -> Icons.Rounded.People
        FINANCIALS -> Icons.Rounded.Assessment
        MARKETING -> Icons.Rounded.Campaign
        CUSTOMIZATION -> Icons.Rounded.DashboardCustomize
        DATA_BACKUP -> Icons.Rounded.Backup
        SETTINGS_SUPPORT -> Icons.Rounded.Settings
    }
}

@Composable
internal fun MoreIdentityBannerCard(
    uiState: MainUiState,
    onOpenCompanyInfo: () -> Unit
) {
    val colors = AppColors.current
    val settings = uiState.settings
    val metrics = uiState.metrics
    val currentUser = uiState.userAccounts.find { it.isCurrent } ?: uiState.userAccounts.firstOrNull()

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.heroGradientStart,
        border = BorderStroke(1.dp, colors.onHero.copy(alpha = 0.16f)),
        shadowElevation = if (colors.isDark) 0.dp else 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenCompanyInfo)
            .testTag("more_company_banner")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(colors.heroGradientStart, colors.heroGradientEnd)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, colors.onHero.copy(alpha = 0.25f)),
                    modifier = Modifier.size(56.dp, 50.dp)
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
                            model = logoModel,
                            contentDescription = tr("شعار الشركة", "Company Logo"),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.logo_aqar_plus),
                            contentDescription = tr("شعار Aqar Plus", "Aqar Plus Logo"),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = settings.officeName.ifBlank { "Aqar Plus | عقار بلس" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onHero,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            currentUser?.fullName?.takeIf { it.isNotBlank() }
                                ?: settings.ownerName.takeIf { it.isNotBlank() }
                                ?: tr("مساحة العمل العقارية", "Property Workspace"),
                            settings.currencySymbol
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onHero.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.onHero.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = tr("الهوية", "Profile"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onHero
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = tr("فتح معلومات الشركة", "Open Company Profile"),
                            tint = colors.onHero,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.onHero.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MoreHeroStatCell(
                        value = Formatters.formatCount(metrics.totalProperties),
                        label = tr("العقارات", "Properties"),
                        textColor = colors.onHero,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(24.dp)
                            .background(colors.onHero.copy(alpha = 0.22f))
                    )
                    MoreHeroStatCell(
                        value = Formatters.formatCount(metrics.activeTenantsCount),
                        label = tr("المستأجرون", "Tenants"),
                        textColor = colors.onHero,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(24.dp)
                            .background(colors.onHero.copy(alpha = 0.22f))
                    )
                    if (uiState.userAccounts.isNotEmpty()) {
                        MoreHeroStatCell(
                            value = Formatters.formatCount(uiState.userAccounts.size),
                            label = tr("المستخدمون", "Users"),
                            textColor = colors.onHero,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        MoreHeroStatCell(
                            value = Formatters.formatCount(metrics.totalUnits),
                            label = tr("الوحدات", "Units"),
                            textColor = colors.onHero,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MoreHeroStatCell(
    value: String,
    label: String,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.84f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Shared executive hero header card used across all More sub-screens for cohesive visual identity.
 */
@Composable
internal fun MoreSubScreenHeroCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    footerContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.heroGradientStart,
        border = BorderStroke(1.dp, colors.onHero.copy(alpha = 0.16f)),
        shadowElevation = if (colors.isDark) 0.dp else 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(colors.heroGradientStart, colors.heroGradientEnd)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.onHero.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.onHero,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.onHero,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!badgeText.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.onHero.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onHero,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onHero.copy(alpha = 0.86f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (trailingContent != null) {
                    trailingContent()
                }
            }
            if (footerContent != null) {
                footerContent()
            }
        }
    }
}

@Composable
internal fun MoreSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeContainerColor: Color? = null,
    badgeContentColor: Color? = null
) {
    val colors = AppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!badgeText.isNullOrBlank()) {
            StatusPill(
                text = badgeText,
                containerColor = badgeContainerColor ?: colors.primaryAccent.copy(alpha = 0.12f),
                contentColor = badgeContentColor ?: colors.primaryAccent
            )
        }
    }
}

@Composable
internal fun MoreInsetCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
internal fun MoreInsetDivider() {
    val colors = AppColors.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 14.dp),
        color = colors.border.copy(alpha = 0.5f)
    )
}

@Composable
internal fun MoreInsetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeContainerColor: Color? = null,
    badgeContentColor: Color? = null,
    isWhatsAppIcon: Boolean = false,
    testTag: String = ""
) {
    val colors = AppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accentTint.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            if (isWhatsAppIcon) {
                WhatsAppIcon(
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!badgeText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(
                text = badgeText,
                containerColor = badgeContainerColor ?: colors.surfaceSubtle,
                contentColor = badgeContentColor ?: colors.textMuted
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
internal fun MoreSpotlightGridTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentTint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlightText: String? = null,
    badgeText: String? = null,
    badgeContainerColor: Color? = null,
    badgeContentColor: Color? = null,
    emphasized: Boolean = false
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (emphasized) {
            accentTint.copy(alpha = if (colors.isDark) 0.13f else 0.06f)
        } else {
            colors.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (emphasized) accentTint.copy(alpha = 0.28f) else colors.border.copy(alpha = 0.85f)
        ),
        shadowElevation = if (colors.isDark || emphasized) 0.dp else 1.5.dp,
        modifier = modifier
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accentTint.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (!badgeText.isNullOrBlank()) {
                    StatusPill(
                        text = badgeText,
                        containerColor = badgeContainerColor ?: accentTint.copy(alpha = 0.13f),
                        contentColor = badgeContentColor ?: accentTint
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!highlightText.isNullOrBlank()) {
                    Text(
                        text = highlightText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun MoreSecurityLockRow(
    onLockApp: () -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.errorContainer.copy(alpha = if (colors.isDark) 0.34f else 0.72f),
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.32f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onLockApp)
            .testTag("more_lock_app")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.error.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = tr("قفل التطبيق الآن", "Lock App Now"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.error,
                    maxLines = 1
                )
                Text(
                    text = tr("تأمين الشاشة وطلب رمز PIN عند الفتح", "Lock screen and require PIN on reopen"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.error.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun ReceiptStudioBottomSheet(
    settings: CompanySettings,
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onSaveFullCustomization: ((CompanySettings) -> Unit)?,
    onRestoreDefaults: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val colors = AppColors.current
    EmeraldFormBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.testTag("more_receipt_studio_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.primaryAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.primaryAccent
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("استوديو تخصيص السندات والتقارير", "Receipts & Reports Customization Studio"),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = tr("القوالب الثلاثة، لغة المستندات، التوقيع ورمز التحقق QR", "3 receipt templates, document language, signature & QR verification"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                }
            }

            ReceiptAndReportCustomizationCard(
                settings = settings,
                onSaveReceiptAndReportPrefs = onSaveReceiptAndReportPrefs,
                onSaveFullCustomization = onSaveFullCustomization,
                onRestoreDefaults = onRestoreDefaults
            )
        }
    }
}
