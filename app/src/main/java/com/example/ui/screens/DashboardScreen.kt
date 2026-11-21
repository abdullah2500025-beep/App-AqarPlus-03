package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DashboardQuickShortcut
import com.example.data.local.PaymentStatus
import com.example.data.local.UnitStatus
import com.example.localization.localizedLabel
import com.example.localization.localizedSubtitle
import com.example.localization.localizedTitle
import com.example.localization.tr
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.resolvePropertyCardColors
import com.example.utils.Formatters

@Composable
fun DashboardScreen(
    uiState: MainUiState,
    onAddTenantClick: () -> Unit,
    onAddPaymentClick: () -> Unit,
    onAddMaintenanceClick: () -> Unit = {},
    onAddTaskClick: () -> Unit = {},
    onAddPropertyClick: () -> Unit = {},
    onAddLeadClick: () -> Unit = {},
    onOpenFinancials: () -> Unit,
    onOpenProperties: () -> Unit,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit,
    isRouteActive: Boolean = true
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val metrics = uiState.metrics
    val currency = uiState.settings.currencySymbol
    val animatedOccupancy by animateFloatAsState(
        targetValue = metrics.occupancyRate,
        animationSpec = tween(durationMillis = 500),
        label = "occupancy_progress"
    )
    val attentionPayments = uiState.payments
        .filter { it.statusEnum != PaymentStatus.PAID }
        .take(4)

    val listState = rememberLazyListState()
    val propertiesRowState = rememberLazyListState()
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive

    ResetOnRouteLeaveEffect(
        isRouteActive = effectiveRouteActive,
        listState = listState,
        additionalLazyListStates = listOf(propertiesRowState)
    )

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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Financial Overview Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (colors.isDark) 4.dp else 10.dp,
                        shape = RoundedCornerShape(20.dp),
                        ambientColor = colors.heroGradientStart.copy(alpha = 0.28f),
                        spotColor = colors.heroGradientEnd.copy(alpha = 0.28f)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(colors.heroGradientStart, colors.heroGradientEnd)
                        )
                    )
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr("إجمالي الدخل المحصل", "Total Collected Income"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onHero.copy(alpha = 0.88f)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.onHero.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = currency,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onHero,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                        .testTag("hero_currency_badge")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = Formatters.formatAmount(metrics.totalCollected, currency),
                            style = MaterialTheme.typography.displayLarge,
                            color = colors.onHero
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = colors.onHero.copy(alpha = 0.16f))
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            HeroSubMetric(
                                label = tr("تحصيل هذا الشهر", "This Month"),
                                value = Formatters.formatAmount(metrics.monthlyCollected, currency),
                                icon = Icons.Rounded.ArrowDownward,
                                iconTint = Color(0xFF86EFAC),
                                labelColor = colors.onHero.copy(alpha = 0.82f),
                                valueColor = colors.onHero,
                                badgeBg = colors.onHero.copy(alpha = 0.14f),
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(38.dp)
                                    .background(colors.onHero.copy(alpha = 0.16f))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            HeroSubMetric(
                                label = tr("مستحق / متأخر", "Due / Overdue"),
                                value = Formatters.formatAmount(
                                    metrics.totalPending + metrics.totalOverdue,
                                    currency
                                ),
                                icon = Icons.Rounded.ArrowUpward,
                                iconTint = Color(0xFFFDE68A),
                                labelColor = colors.onHero.copy(alpha = 0.82f),
                                valueColor = colors.onHero,
                                badgeBg = colors.onHero.copy(alpha = 0.14f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.16f))
                            .clickable(onClick = onOpenFinancials)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .testTag("hero_view_financials"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("عرض السندات والتقرير المالي المفصل", "View Receipts & Financial Report"),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onHero
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = tr("عرض السندات", "View Receipts"),
                            tint = colors.onHero,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 2. Quick Access Buttons (Customizable 4 shortcuts from MoreScreen)
        item {
            val activeShortcuts = DashboardQuickShortcut.normalize(uiState.settings.dashboardQuickShortcuts)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr("الوصول السريع", "Quick Access"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                activeShortcuts.chunked(2).forEach { rowShortcuts ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowShortcuts.forEach { shortcut ->
                            val (icon, accentColor, onClickAction) = when (shortcut) {
                                DashboardQuickShortcut.ADD_TENANT -> Triple(Icons.Rounded.PersonAdd, colors.primaryAccent, onAddTenantClick)
                                DashboardQuickShortcut.ADD_PROPERTY -> Triple(Icons.Rounded.Apartment, colors.primaryAccent, onAddPropertyClick)
                                DashboardQuickShortcut.ADD_PAYMENT -> Triple(Icons.Rounded.ReceiptLong, colors.primaryAccent, onAddPaymentClick)
                                DashboardQuickShortcut.ADD_MAINTENANCE -> Triple(Icons.Rounded.Build, colors.tertiary, onAddMaintenanceClick)
                                DashboardQuickShortcut.ADD_TASK -> Triple(Icons.Rounded.EventNote, colors.secondaryAccent, onAddTaskClick)
                                DashboardQuickShortcut.ADD_LEAD -> Triple(Icons.Rounded.GroupAdd, colors.secondaryAccent, onAddLeadClick)
                            }
                            QuickActionCard(
                                icon = icon,
                                title = shortcut.localizedTitle(lang),
                                subtitle = shortcut.localizedSubtitle(lang),
                                accentColor = accentColor,
                                testTag = shortcut.testTag,
                                onClick = onClickAction,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 3. Properties & Units Statistics Section
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenProperties)
                    .testTag("dash_properties_stats_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.primaryAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Apartment,
                                    contentDescription = null,
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = tr("إحصائيات العقارات والوحدات", "Portfolio Statistics"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = tr("نسبة الإشغال الحالية للمحفظة", "Current portfolio occupancy"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.primaryAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = Formatters.formatPercent((metrics.occupancyRate * 100).toDouble()),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.primaryAccent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { animatedOccupancy },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = colors.primaryAccent,
                        trackColor = colors.progressTrack,
                        strokeCap = StrokeCap.Round
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PortfolioStatTile(
                            icon = Icons.Rounded.Apartment,
                            label = tr("إجمالي العقارات", "Total Properties"),
                            count = Formatters.formatCount(metrics.totalProperties),
                            iconTint = colors.primaryAccent,
                            containerBg = colors.surfaceSubtle,
                            modifier = Modifier.weight(1f)
                        )
                        PortfolioStatTile(
                            icon = Icons.Rounded.DoorFront,
                            label = tr("إجمالي الوحدات", "Total Units"),
                            count = Formatters.formatCount(metrics.totalUnits),
                            iconTint = colors.textPrimary,
                            containerBg = colors.surfaceSubtle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PortfolioStatTile(
                            icon = Icons.Rounded.CheckCircle,
                            label = tr("الوحدات المشغولة", "Occupied Units"),
                            count = Formatters.formatCount(metrics.occupiedUnits),
                            iconTint = colors.successText,
                            containerBg = colors.successBg,
                            modifier = Modifier.weight(1f)
                        )
                        PortfolioStatTile(
                            icon = Icons.Rounded.MeetingRoom,
                            label = tr("الشاغرة المتاحة", "Available Vacant"),
                            count = Formatters.formatCount(metrics.vacantUnits),
                            iconTint = colors.tertiary,
                            containerBg = colors.amberBackground,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (metrics.maintenanceUnits > 0 || metrics.notEligibleUnits > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (isEn) {
                                "Maintenance: ${Formatters.formatCount(metrics.maintenanceUnits)} • Ineligible: ${Formatters.formatCount(metrics.notEligibleUnits)} • Leasable: ${Formatters.formatCount(metrics.leasableUnits)}"
                            } else {
                                "قيد الصيانة: ${metrics.maintenanceUnits} • غير مؤهلة للتأجير: ${metrics.notEligibleUnits} • المؤهلة للإشغال: ${metrics.leasableUnits}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }

        // 4. Properties Quick Strip
        if (uiState.properties.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("ملخص العقارات", "Properties Summary"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = tr("إدارة الكل", "Manage All"),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primaryAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenProperties)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    LazyRow(
                        state = propertiesRowState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.properties, key = { it.id }) { prop ->
                            val propUnits = uiState.units.filter { it.propertyId == prop.id }
                            val occupied = propUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
                            val vacant = propUnits.count { it.statusEnum == UnitStatus.VACANT }
                            val maintenance = propUnits.count { it.statusEnum == UnitStatus.MAINTENANCE }
                            val notEligible = propUnits.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
                            val propCardColors = resolvePropertyCardColors(prop.cardColorEnum, colors)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = propCardColors.container,
                                border = BorderStroke(1.dp, propCardColors.border),
                                modifier = Modifier
                                    .width(210.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onOpenProperties)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        PropertyAvatar(
                                            imagePath = prop.imagePath,
                                            accentColor = propCardColors.accent,
                                            contentDescription = prop.name,
                                            size = 36.dp,
                                            cornerRadius = 10.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = prop.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = prop.location.ifBlank { prop.typeEnum.localizedLabel(lang) },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isEn) "Occupied: ${Formatters.formatCount(occupied)}" else "مشغول: $occupied",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = propCardColors.accent
                                        )
                                        Text(
                                            text = if (isEn) "Vacant: ${Formatters.formatCount(vacant)}" else "شاغر: $vacant",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (vacant > 0) colors.tertiary else colors.textMuted
                                        )
                                    }
                                    if (maintenance > 0 || notEligible > 0) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = listOfNotNull(
                                                maintenance.takeIf { it > 0 }?.let {
                                                    if (isEn) "Maint: ${Formatters.formatCount(it)}" else "صيانة: $it"
                                                },
                                                notEligible.takeIf { it > 0 }?.let {
                                                    if (isEn) "Ineligible: ${Formatters.formatCount(it)}" else "غير مؤهلة: $it"
                                                }
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Vacancy / Overdue Amber Alert Card
        if (metrics.vacantUnits > 0 || metrics.totalOverdue > 0) {
            item {
                val hasOverdue = metrics.totalOverdue > 0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.amberBackground,
                    border = BorderStroke(1.dp, colors.amberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (hasOverdue) onOpenFinancials() else onOpenProperties()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.tertiary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (hasOverdue) Icons.Rounded.WarningAmber else Icons.Rounded.MeetingRoom,
                                contentDescription = null,
                                tint = colors.tertiary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasOverdue) {
                                    if (isEn) "Overdue payments of ${Formatters.formatAmount(metrics.totalOverdue, currency)}"
                                    else "متأخرات مستحقة بقيمة ${Formatters.formatAmount(metrics.totalOverdue, currency)}"
                                } else {
                                    if (isEn) "${Formatters.formatCount(metrics.vacantUnits)} vacant units ready to lease"
                                    else "توجد ${metrics.vacantUnits} وحدات شاغرة جاهزة للتأجير"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.amberText
                            )
                            Text(
                                text = if (metrics.vacantUnits > 0 && hasOverdue) {
                                    if (isEn) "Also ${Formatters.formatCount(metrics.vacantUnits)} vacant units available"
                                    else "كما توجد ${metrics.vacantUnits} وحدات فارغة متاحة للتسكين"
                                } else {
                                    tr("اضغط للمراجعة واتخاذ إجراء سريع", "Tap to review and take quick action")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.amberText.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = tr("انتقال", "Go"),
                            tint = colors.amberText
                        )
                    }
                }
            }
        }

        // 6. Quick Export Strip
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("تصدير التقارير:", "Export Reports:"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    ExportChip(
                        icon = Icons.Rounded.PictureAsPdf,
                        label = "PDF",
                        onClick = onExportPdf,
                        testTag = "dash_export_pdf",
                        modifier = Modifier.weight(1f)
                    )
                    ExportChip(
                        icon = Icons.Rounded.TableChart,
                        label = "Excel",
                        onClick = onExportExcel,
                        testTag = "dash_export_excel",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 7. Pending / Overdue Payments Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("الدفعات المستحقة والمتأخرة", "Due & Overdue Payments"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = tr("عرض الكل", "View All"),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primaryAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenFinancials)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (attentionPayments.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Description,
                    title = tr("لا توجد دفعات معلقة أو متأخرة", "No Pending or Overdue Payments"),
                    subtitle = tr("جميع السندات الحالية مسددة أو لم يتم تسجيل مطالبات بعد.", "All current receipts are settled or none recorded yet."),
                    actionLabel = tr("إصدار سند قبض", "Issue Payment Receipt"),
                    onActionClick = onAddPaymentClick
                )
            }
        } else {
            items(attentionPayments, key = { it.id }) { payment ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenFinancials)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = payment.tenantNameSnapshot,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isEn) {
                                    "${payment.categoryEnum.localizedLabel(lang)} • Due ${Formatters.formatDate(payment.dueDateMillis)}"
                                } else {
                                    "${payment.categoryEnum.arabicLabel} • استحقاق ${Formatters.formatDate(payment.dueDateMillis)}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatAmount(payment.amount, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            PaymentStatusPill(payment.status, payment.statusEnum.localizedLabel(lang))
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(36.dp)) }
    }
}

@Composable
private fun HeroSubMetric(
    label: String,
    value: String,
    icon: ImageVector,
    iconTint: Color,
    labelColor: Color,
    valueColor: Color,
    badgeBg: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.36f)),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = modifier
            .heightIn(min = 74.dp)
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
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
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
private fun PortfolioStatTile(
    icon: ImageVector,
    label: String,
    count: String,
    iconTint: Color,
    containerBg: Color,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerBg,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = count,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ExportChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.primaryAccent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.34f)),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = colors.primaryAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.primaryAccent
            )
        }
    }
}
