package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.MainUiState
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
import com.example.utils.Formatters
import java.io.File

@Composable
fun MoreScreen(
    uiState: MainUiState,
    onOpenSettings: () -> Unit,
    onOpenCompanyInfo: () -> Unit,
    onOpenExpectedCollections: () -> Unit,
    onOpenTenants: () -> Unit,
    onOpenContractsArchive: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenMarketing: () -> Unit,
    onOpenCommunicationTemplates: () -> Unit,
    onOpenCalendarTasks: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenUserAccounts: () -> Unit,
    onOpenAboutApp: () -> Unit,
    onLockApp: () -> Unit
) {
    val colors = AppColors.current
    val settings = uiState.settings
    val metrics = uiState.metrics
    val currentUser = uiState.userAccounts.find { it.isCurrent } ?: uiState.userAccounts.firstOrNull()

    val bottomClearance = LocalBottomBarClearance.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = 16.dp + bottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Office Identity Summary Banner
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenCompanyInfo)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.size(64.dp, 54.dp)
                    ) {
                        if (settings.logoPath.isNotBlank() && File(settings.logoPath).exists()) {
                            AsyncImage(
                                model = File(settings.logoPath),
                                contentDescription = "شعار الشركة",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.logo_aqar_plus),
                                contentDescription = "شعار Aqar Plus",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.officeName.ifBlank { "Aqar Plus | عقار بلس" },
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOfNotNull(
                                currentUser?.fullName?.takeIf { it.isNotBlank() } ?: settings.ownerName.takeIf { it.isNotBlank() },
                                "${settings.currencyCode} (${settings.currencySymbol})"
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "فتح",
                        tint = colors.textMuted
                    )
                }
            }
        }

        item {
            Text(
                text = "الإدارة والعمليات",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.EventRepeat,
                title = "المتوقع تحصيله",
                subtitle = "الدفعات المعلقة والمتأخرة وجدول الاستحقاقات القادمة",
                badgeText = Formatters.formatAmount(metrics.expectedTotalCollections, settings.currencySymbol),
                accentTint = colors.tertiary,
                testTag = "more_expected_collections",
                onClick = onOpenExpectedCollections
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.People,
                title = "المستأجرون",
                subtitle = "إدارة المستأجرين، الجداول المرنة، والوثائق المرفقة",
                badgeText = "${metrics.activeTenantsCount} نشط",
                accentTint = colors.primary,
                testTag = "more_tenants",
                onClick = onOpenTenants
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Inventory2,
                title = "الأرشيف والعقود",
                subtitle = "العقود النشطة، قريبة الانتهاء، والمنتهية مع خيار التجديد",
                badgeText = if (metrics.expiringSoonContractsCount > 0) "${metrics.expiringSoonContractsCount} قريب الانتهاء" else null,
                accentTint = if (metrics.expiringSoonContractsCount > 0) colors.error else colors.primary,
                testTag = "more_contracts_archive",
                onClick = onOpenContractsArchive
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Assessment,
                title = "التقارير والتحليلات",
                subtitle = "رسوم بيانية وانفوجرافيك وتصدير PDF و Excel ومشاركتها",
                accentTint = colors.primary,
                testTag = "more_reports",
                onClick = onOpenReports
            )
        }

        item {
            val actionableLeadsCount = uiState.marketingLeads.count { it.statusEnum.isActionable }
            val marketingBadge = when {
                actionableLeadsCount > 0 -> "$actionableLeadsCount مهتم"
                uiState.marketingOffers.isNotEmpty() -> "${uiState.marketingOffers.size} عرض"
                else -> null
            }
            MoreMenuItemCard(
                icon = Icons.Rounded.Campaign,
                title = "التسويق العقاري والمهتمين",
                subtitle = "قائمة المهتمين، اعتمادهم كمستأجرين، وعروض الوحدات المتاحة",
                badgeText = marketingBadge,
                accentTint = colors.primary,
                testTag = "more_marketing",
                onClick = onOpenMarketing
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Forum,
                title = "قوالب التواصل",
                subtitle = "رسائل جاهزة لتذكير الإيجار، التجديد، الصيانة عبر واتساب والإيميل",
                badgeText = "${uiState.communicationTemplates.size} قالب",
                accentTint = colors.tertiary,
                testTag = "more_communication_templates",
                onClick = onOpenCommunicationTemplates
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.CalendarMonth,
                title = "التقويم والمهام",
                subtitle = "جدول الاستحقاقات، انتهاء العقود، والمهام اليومية",
                badgeText = "${uiState.tasks.count { !it.isCompleted }} نشطة",
                accentTint = colors.primary,
                testTag = "more_calendar_tasks",
                onClick = onOpenCalendarTasks
            )
        }

        item {
            Text(
                text = "الإعدادات والنسخ الاحتياطي",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Business,
                title = "معلومات الشركة كاملة",
                subtitle = "الشعار، الهاتف، البريد، العنوان، السجل التجاري والضريبة",
                accentTint = colors.primary,
                testTag = "more_company_info",
                onClick = onOpenCompanyInfo
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Settings,
                title = "إعدادات التطبيق",
                subtitle = "اللغة، تنسيق التاريخ والأرقام، السمات، العملة والبلد، والحماية",
                accentTint = colors.primary,
                testTag = "more_app_settings",
                onClick = onOpenSettings
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Backup,
                title = "النسخ الاحتياطي والاستعادة",
                subtitle = "حفظ أو استرجاع بياناتك على الجهاز أو على جوجل درايف",
                badgeText = if (settings.lastBackupMillis > 0L) Formatters.formatDate(settings.lastBackupMillis) else "لم يُنسخ بعد",
                accentTint = colors.secondary,
                testTag = "more_backup",
                onClick = onOpenBackup
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.ManageAccounts,
                title = "الحسابات وتسجيل المستخدمين",
                subtitle = "تسجيل مستخدم جديد، التبديل بين الحسابات، وإدارة الصلاحيات",
                badgeText = if (uiState.userAccounts.isNotEmpty()) "${uiState.userAccounts.size} حساب" else null,
                accentTint = colors.primary,
                testTag = "more_user_accounts",
                onClick = onOpenUserAccounts
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Info,
                title = "حول التطبيق والدعم والمساعدة",
                subtitle = "بيانات المطور، التقييم، المقترحات، الخصوصية، حذف البيانات، وتسجيل الخروج",
                accentTint = colors.primary,
                testTag = "more_about_app",
                onClick = onOpenAboutApp
            )
        }

        if (settings.pinEnabled) {
            item {
                MoreMenuItemCard(
                    icon = Icons.Rounded.Shield,
                    title = "قفل التطبيق الآن",
                    subtitle = "تأمين الشاشة وطلب رمز PIN عند الفتح",
                    accentTint = colors.error,
                    testTag = "more_lock_app",
                    onClick = onLockApp
                )
            }
        }

        item { Spacer(modifier = Modifier.height(76.dp)) }
    }
}

@Composable
private fun MoreMenuItemCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    accentTint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    text = badgeText,
                    containerColor = accentTint.copy(alpha = 0.12f),
                    contentColor = accentTint
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
