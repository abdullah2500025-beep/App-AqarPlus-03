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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.example.data.local.DashboardQuickShortcut
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.StatusPill
import com.example.localization.lLang
import com.example.localization.localizedSubtitle
import com.example.localization.localizedTitle
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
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
    onLockApp: () -> Unit,
    onOpenDrafts: () -> Unit = {},
    onUpdateDashboardQuickShortcuts: (List<String>) -> Unit = {},
    isRouteActive: Boolean = true,
    resetTick: Int = 0
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val settings = uiState.settings
    val metrics = uiState.metrics
    val currentUser = uiState.userAccounts.find { it.isCurrent } ?: uiState.userAccounts.firstOrNull()
    val listState = rememberLazyListState()

    val savedShortcuts = remember(settings.dashboardQuickShortcuts) {
        DashboardQuickShortcut.normalize(settings.dashboardQuickShortcuts)
    }
    var showShortcutsSheet by remember { mutableStateOf(false) }
    var draftShortcuts by remember(savedShortcuts) { mutableStateOf(savedShortcuts) }
    var handledResetTick by rememberSaveable { mutableIntStateOf(resetTick) }

    LaunchedEffect(resetTick) {
        if (resetTick != handledResetTick) {
            handledResetTick = resetTick
            showShortcutsSheet = false
            listState.animateScrollToItem(0)
        }
    }

    val bottomClearance = LocalBottomBarClearance.current

    LazyColumn(
        state = listState,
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
                shadowElevation = if (colors.isDark) 0.dp else 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenCompanyInfo)
                    .testTag("more_company_banner")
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
                        val logoContext = androidx.compose.ui.platform.LocalContext.current
                        val logoModel = remember(settings.logoPath) {
                            com.example.storage.FileOptimizationEngine.resolveDisplayImageModel(
                                logoContext,
                                settings.logoPath,
                                preferThumbnail = false
                            )
                        }
                        if (logoModel != null) {
                            val logoRequest = remember(logoModel, logoContext) {
                                coil.request.ImageRequest.Builder(logoContext)
                                    .data(logoModel)
                                    .size(256, 256)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = logoRequest,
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
                                settings.currencySymbol
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = tr("فتح", "Open"),
                        tint = colors.textMuted
                    )
                }
            }
        }

        item {
            Text(
                text = tr("الإدارة والعمليات", "Operations & Management"),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        item {
            val activeDraftsCount = uiState.activeDrafts.size
            MoreMenuItemCard(
                icon = Icons.Rounded.EditNote,
                title = tr("المسودات غير المكتملة", "Saved Drafts"),
                subtitle = tr("استكمال النماذج المحفوظة تلقائياً وحذف غير المطلوب منها", "Resume auto-saved incomplete forms or clean up old drafts"),
                badgeText = if (activeDraftsCount > 0) lLang(lang, "$activeDraftsCount مسودة", "$activeDraftsCount draft(s)") else null,
                accentTint = if (activeDraftsCount > 0) colors.primaryAccent else colors.textMuted,
                testTag = "more_drafts",
                onClick = onOpenDrafts
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.EventRepeat,
                title = tr("المتوقع تحصيله", "Expected Collections"),
                subtitle = tr("الدفعات المعلقة والمتأخرة وجدول الاستحقاقات القادمة", "Pending, overdue, and upcoming due payments"),
                badgeText = Formatters.formatAmount(metrics.expectedTotalCollections, settings.currencySymbol),
                accentTint = colors.tertiary,
                testTag = "more_expected_collections",
                onClick = onOpenExpectedCollections
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.People,
                title = tr("المستأجرون", "Tenants"),
                subtitle = tr("إدارة المستأجرين، الجداول المرنة، والوثائق المرفقة", "Manage tenants, flexible schedules, and documents"),
                badgeText = lLang(lang, "${metrics.activeTenantsCount} نشط", "${metrics.activeTenantsCount} active"),
                accentTint = colors.primaryAccent,
                testTag = "more_tenants",
                onClick = onOpenTenants
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Inventory2,
                title = tr("الأرشيف والعقود", "Contracts & Archive"),
                subtitle = tr("العقود النشطة، قريبة الانتهاء، والمنتهية مع خيار التجديد", "Active, expiring soon, and expired leases with renewal"),
                badgeText = if (metrics.expiringSoonContractsCount > 0) lLang(lang, "${metrics.expiringSoonContractsCount} قريب الانتهاء", "${metrics.expiringSoonContractsCount} expiring soon") else null,
                accentTint = if (metrics.expiringSoonContractsCount > 0) colors.error else colors.primaryAccent,
                testTag = "more_contracts_archive",
                onClick = onOpenContractsArchive
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Assessment,
                title = tr("التقارير والتحليلات", "Reports & Analytics"),
                subtitle = tr("رسوم بيانية وانفوجرافيك وتصدير PDF و Excel ومشاركتها", "Charts, analytics, and PDF / Excel export & sharing"),
                accentTint = colors.primaryAccent,
                testTag = "more_reports",
                onClick = onOpenReports
            )
        }

        item {
            val actionableLeadsCount = uiState.marketingLeads.count { it.statusEnum.isActionable }
            val marketingBadge = when {
                actionableLeadsCount > 0 -> lLang(lang, "$actionableLeadsCount مهتم", "$actionableLeadsCount leads")
                uiState.marketingOffers.isNotEmpty() -> lLang(lang, "${uiState.marketingOffers.size} عرض", "${uiState.marketingOffers.size} offers")
                else -> null
            }
            MoreMenuItemCard(
                icon = Icons.Rounded.Campaign,
                title = tr("التسويق العقاري والمهتمين", "Marketing & Leads"),
                subtitle = tr("قائمة المهتمين، اعتمادهم كمستأجرين، وعروض الوحدات المتاحة", "Prospect leads, tenant onboarding, and unit listings"),
                badgeText = marketingBadge,
                accentTint = colors.primaryAccent,
                testTag = "more_marketing",
                onClick = onOpenMarketing
            )
        }

        item {
            val totalTemplatesCount = uiState.communicationTemplates.size + uiState.contactExportTemplates.size
            MoreMenuItemCard(
                icon = Icons.Rounded.Forum,
                title = tr("النماذج وقوالب التواصل", "Templates"),
                subtitle = tr(
                    "نماذج تصدير جهات الاتصال وقوالب رسائل واتساب والإيميل",
                    "Contact export templates and WhatsApp / Email message templates"
                ),
                badgeText = lLang(lang, "$totalTemplatesCount نموذج", "$totalTemplatesCount templates"),
                accentTint = colors.tertiary,
                testTag = "more_communication_templates",
                onClick = onOpenCommunicationTemplates
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.CalendarMonth,
                title = tr("التقويم والمهام", "Calendar & Tasks"),
                subtitle = tr("جدول الاستحقاقات، انتهاء العقود، والمهام اليومية", "Due dates, lease expirations, and daily tasks"),
                badgeText = lLang(lang, "${uiState.tasks.count { !it.isCompleted }} نشطة", "${uiState.tasks.count { !it.isCompleted }} active"),
                accentTint = colors.primaryAccent,
                testTag = "more_calendar_tasks",
                onClick = onOpenCalendarTasks
            )
        }

        item {
            Text(
                text = tr("التخصيص والإعدادات والنسخ الاحتياطي", "Customization, Settings & Backup"),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        item {
            val shortcutNames = savedShortcuts.joinToString(" • ") { it.localizedTitle(lang) }
            MoreMenuItemCard(
                icon = Icons.Rounded.DashboardCustomize,
                title = tr("تخصيص الوصول السريع بالرئيسية", "Customize Home Quick Actions"),
                subtitle = lLang(lang, "اختر 4 اختصارات للعرض في الرئيسية: $shortcutNames", "Choose 4 shortcuts for the Home screen: $shortcutNames"),
                badgeText = "${savedShortcuts.size} / 4",
                accentTint = colors.secondaryAccent,
                testTag = "more_customize_quick_shortcuts",
                onClick = {
                    draftShortcuts = savedShortcuts
                    showShortcutsSheet = true
                }
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Business,
                title = tr("معلومات الشركة كاملة", "Company Profile & Branding"),
                subtitle = tr("الشعار، الهاتف، البريد، العنوان، السجل التجاري والضريبة", "Logo, phone, email, address, CR & VAT details"),
                accentTint = colors.primaryAccent,
                testTag = "more_company_info",
                onClick = onOpenCompanyInfo
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Settings,
                title = tr("إعدادات التطبيق", "App Settings"),
                subtitle = tr("اللغة، تنسيق التاريخ والأرقام، السمات، العملة والبلد، والحماية", "Language, date & numbers, themes, currency & security"),
                accentTint = colors.primaryAccent,
                testTag = "more_app_settings",
                onClick = onOpenSettings
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Backup,
                title = tr("النسخ الاحتياطي والاستعادة", "Backup, Restore & Import"),
                subtitle = tr("حفظ أو استرجاع بياناتك على الجهاز أو على جوجل درايف", "Save or restore data locally, on Google Drive, or Microsoft To Do"),
                badgeText = if (settings.lastBackupMillis > 0L) Formatters.formatDate(settings.lastBackupMillis) else tr("لم يُنسخ بعد", "Not backed up"),
                accentTint = colors.secondaryAccent,
                testTag = "more_backup",
                onClick = onOpenBackup
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.ManageAccounts,
                title = tr("الحسابات وتسجيل المستخدمين", "Accounts & Users"),
                subtitle = tr("تسجيل مستخدم جديد، التبديل بين الحسابات، وإدارة الصلاحيات", "Register users, switch accounts, and manage roles"),
                badgeText = if (uiState.userAccounts.isNotEmpty()) lLang(lang, "${uiState.userAccounts.size} حساب", "${uiState.userAccounts.size} accounts") else null,
                accentTint = colors.primaryAccent,
                testTag = "more_user_accounts",
                onClick = onOpenUserAccounts
            )
        }

        item {
            MoreMenuItemCard(
                icon = Icons.Rounded.Info,
                title = tr("حول التطبيق والدعم والمساعدة", "About, Support & Help"),
                subtitle = tr("بيانات المطور، التقييم، المقترحات، الخصوصية، حذف البيانات، وتسجيل الخروج", "Developer info, feedback, privacy, data wipe, and sign out"),
                accentTint = colors.primaryAccent,
                testTag = "more_about_app",
                onClick = onOpenAboutApp
            )
        }

        if (settings.pinEnabled) {
            item {
                MoreMenuItemCard(
                    icon = Icons.Rounded.Shield,
                    title = tr("قفل التطبيق الآن", "Lock App Now"),
                    subtitle = tr("تأمين الشاشة وطلب رمز PIN عند الفتح", "Lock screen and require PIN on reopen"),
                    accentTint = colors.error,
                    testTag = "more_lock_app",
                    onClick = onLockApp
                )
            }
        }

        item { Spacer(modifier = Modifier.height(76.dp)) }
    }

    if (showShortcutsSheet) {
        DashboardQuickShortcutsSheet(
            selectedShortcuts = draftShortcuts,
            onToggleShortcut = { shortcut ->
                draftShortcuts = if (shortcut in draftShortcuts) {
                    draftShortcuts.filter { it != shortcut }
                } else if (draftShortcuts.size < 4) {
                    draftShortcuts + shortcut
                } else {
                    draftShortcuts
                }
            },
            onResetDefault = {
                draftShortcuts = DashboardQuickShortcut.DEFAULT_SHORTCUTS
            },
            onSave = {
                onUpdateDashboardQuickShortcuts(draftShortcuts.map { it.name })
                showShortcutsSheet = false
            },
            onDismiss = { showShortcutsSheet = false }
        )
    }
}

@Composable
private fun DashboardQuickShortcutsSheet(
    selectedShortcuts: List<DashboardQuickShortcut>,
    onToggleShortcut: (DashboardQuickShortcut) -> Unit,
    onResetDefault: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    EmeraldFormBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.testTag("quick_shortcuts_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.primaryAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DashboardCustomize,
                            contentDescription = null,
                            tint = colors.primaryAccent
                        )
                    }
                    Column {
                        Text(
                            text = tr("تخصيص الوصول السريع", "Customize Quick Actions"),
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = tr("اختر 4 اختصارات للعرض في الصفحة الرئيسية", "Select 4 shortcuts to display on the Home screen"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
                StatusPill(
                    text = "${selectedShortcuts.size} / 4",
                    containerColor = if (selectedShortcuts.size == 4) colors.successBg else colors.amberBackground,
                    contentColor = if (selectedShortcuts.size == 4) colors.successText else colors.amberText
                )
            }

            if (selectedShortcuts.size < 4) {
                val remaining = 4 - selectedShortcuts.size
                Text(
                    text = tr("يرجى اختيار $remaining اختصارات إضافية لاستكمال 4 اختصارات.", "Please select $remaining more shortcut(s) to reach 4."),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.tertiary
                )
            } else {
                Text(
                    text = tr("اضغط على أي اختصار محدد لإلغاء تحديده ثم اختر البديل المطلوب.", "Tap any selected shortcut to deselect it, then pick a replacement."),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }

            DashboardQuickShortcut.entries.forEach { shortcut ->
                val isSelected = shortcut in selectedShortcuts
                val orderIndex = selectedShortcuts.indexOf(shortcut)
                val shortcutIcon = when (shortcut) {
                    DashboardQuickShortcut.ADD_TENANT -> Icons.Rounded.PersonAdd
                    DashboardQuickShortcut.ADD_PROPERTY -> Icons.Rounded.Apartment
                    DashboardQuickShortcut.ADD_PAYMENT -> Icons.Rounded.ReceiptLong
                    DashboardQuickShortcut.ADD_MAINTENANCE -> Icons.Rounded.Build
                    DashboardQuickShortcut.ADD_TASK -> Icons.Rounded.EventNote
                    DashboardQuickShortcut.ADD_LEAD -> Icons.Rounded.GroupAdd
                }
                val titleText = shortcut.localizedTitle(lang)
                val subtitleText = shortcut.localizedSubtitle(lang)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) colors.primaryAccent.copy(alpha = 0.1f) else colors.canvasBg,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) colors.primaryAccent else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onToggleShortcut(shortcut) }
                        .testTag("shortcut_option_${shortcut.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) colors.primaryAccent.copy(alpha = 0.16f)
                                    else colors.surfaceSubtle
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = shortcutIcon,
                                contentDescription = titleText,
                                tint = if (isSelected) colors.primaryAccent else colors.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                        }
                        if (isSelected) {
                            StatusPill(
                                text = "#${orderIndex + 1}",
                                containerColor = colors.primaryAccent.copy(alpha = 0.16f),
                                contentColor = colors.primaryAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (isSelected) tr("محدد", "Selected") else tr("غير محدد", "Not selected"),
                            tint = if (isSelected) colors.primaryAccent else colors.textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetDefault,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.inputBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reset_quick_shortcuts_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("الافتراضي", "Default"), color = colors.textPrimary)
                }
                Button(
                    onClick = onSave,
                    enabled = selectedShortcuts.size == 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.surfaceSubtle,
                        disabledContentColor = colors.textMuted
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("save_quick_shortcuts_button")
                ) {
                    Text(
                        text = tr("حفظ الاختصارات (4)", "Save Shortcuts (4)"),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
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
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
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
                    .background(accentTint.copy(alpha = 0.14f)),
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
                    containerColor = accentTint.copy(alpha = 0.14f),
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
