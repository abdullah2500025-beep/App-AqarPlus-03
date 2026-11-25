package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DashboardQuickShortcut
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.localizedLabel
import com.example.localization.localizedSubtitle
import com.example.localization.localizedTitle
import com.example.localization.tr
import com.example.ui.DashboardMetrics
import com.example.ui.MainUiState
import com.example.ui.components.CurrencyDisplayHelper
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppPalette
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalThemeController
import com.example.ui.theme.SaudiRiyalFontFamily
import com.example.ui.theme.ThemeState
import com.example.ui.theme.ensureMinContrast
import com.example.ui.theme.relativeLuminance
import com.example.ui.theme.resolvePropertyCardColors
import com.example.utils.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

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
    onAssignTenantToUnit: (UnitEntity) -> Unit = {},
    onAddPaymentForTenant: (TenantEntity) -> Unit = {},
    onAddExpenseForUnit: (UnitEntity) -> Unit = {},
    onOpenUnitDetail: (UnitEntity) -> Unit = {},
    isRouteActive: Boolean = true,
    resetTick: Int = 0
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
    val attentionPayments = remember(uiState.payments) {
        uiState.payments
            .filter { it.statusEnum != PaymentStatus.PAID }
            .take(4)
    }

    val listState = rememberLazyListState()
    val propertiesRowState = rememberLazyListState()
    val unitsRowState = rememberLazyListState()
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive
    var handledResetTick by rememberSaveable { mutableIntStateOf(resetTick) }

    LaunchedEffect(resetTick) {
        if (resetTick != handledResetTick) {
            handledResetTick = resetTick
            listState.animateScrollToItem(0)
            propertiesRowState.animateScrollToItem(0)
            unitsRowState.animateScrollToItem(0)
        }
    }

    val propertyById = remember(uiState.properties) {
        uiState.properties.associateBy { it.id }
    }
    val unitsByPropertyId = remember(uiState.units) {
        uiState.units.groupBy { it.propertyId }
    }
    val activeTenantByUnitId = remember(uiState.tenants) {
        com.example.data.local.buildActiveTenantByUnitMap(uiState.tenants)
    }

    val bottomClearance = LocalBottomBarClearance.current

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
            .testTag("dashboard_list"),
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
            HeroFinancialOverviewCard(
                metrics = metrics,
                payments = uiState.payments,
                currency = currency,
                isEn = isEn,
                colors = colors,
                resetTick = resetTick,
                onOpenFinancials = onOpenFinancials
            )
        }

        // 2. Quick Access Buttons (Customizable 4 shortcuts from MoreScreen)
        item {
            val activeShortcuts = remember(uiState.settings.dashboardQuickShortcuts) {
                DashboardQuickShortcut.normalize(uiState.settings.dashboardQuickShortcuts)
            }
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
                            val propUnits = unitsByPropertyId[prop.id].orEmpty()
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
                                            cornerRadius = 10.dp,
                                            propertyType = prop.typeEnum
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

        // 4b. Quick Units Strip (State-aware instant actions on tap)
        if (uiState.units.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("الوحدات والإجراءات السريعة", "Units & Instant Actions"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = tr("كل الوحدات", "All Units"),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primaryAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenProperties)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    LazyRow(
                        state = unitsRowState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.testTag("dash_units_row")
                    ) {
                        items(uiState.units, key = { "dash_unit_${it.id}" }) { unit ->
                            val prop = propertyById[unit.propertyId]
                            val activeTenant = activeTenantByUnitId[unit.id]
                            val (statusBg, statusTextColor, statusBorder) = when (unit.statusEnum) {
                                UnitStatus.OCCUPIED -> Triple(colors.successBg, colors.successText, colors.successBorder)
                                UnitStatus.VACANT -> Triple(colors.amberBackground, colors.amberText, colors.amberBorder)
                                UnitStatus.MAINTENANCE -> Triple(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.35f))
                                UnitStatus.NOT_ELIGIBLE -> Triple(colors.surfaceSubtle, colors.textMuted, colors.border)
                            }
                            val (actionIcon, actionLabel) = when (unit.statusEnum) {
                                UnitStatus.VACANT -> Icons.Rounded.PersonAdd to tr("تسكين مباشر", "Assign Now")
                                UnitStatus.OCCUPIED -> if (activeTenant != null) {
                                    Icons.Rounded.ReceiptLong to tr("سند قبض", "New Receipt")
                                } else {
                                    Icons.Rounded.DoorFront to tr("تفاصيل الوحدة", "Unit Profile")
                                }
                                UnitStatus.MAINTENANCE -> Icons.Rounded.Build to tr("تسجيل صيانة", "Log Maint.")
                                UnitStatus.NOT_ELIGIBLE -> Icons.Rounded.DoorFront to tr("تفاصيل الوحدة", "Unit Profile")
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .width(196.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        when (unit.statusEnum) {
                                            UnitStatus.VACANT -> onAssignTenantToUnit(unit)
                                            UnitStatus.OCCUPIED -> activeTenant?.let(onAddPaymentForTenant) ?: onOpenUnitDetail(unit)
                                            UnitStatus.MAINTENANCE -> onAddExpenseForUnit(unit)
                                            UnitStatus.NOT_ELIGIBLE -> onOpenUnitDetail(unit)
                                        }
                                    }
                                    .testTag("dash_unit_card_${unit.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isEn) {
                                                "Unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}"
                                            } else {
                                                "وحدة ${unit.unitNumber}"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StatusPill(
                                            text = unit.statusEnum.localizedLabel(lang),
                                            containerColor = statusBg,
                                            contentColor = statusTextColor,
                                            borderColor = statusBorder
                                        )
                                    }

                                    Text(
                                        text = buildString {
                                            append(prop?.name ?: tr("عقار", "Property"))
                                            if (activeTenant != null) {
                                                append(" • ")
                                                append(activeTenant.fullName)
                                            }
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = statusBg.copy(alpha = 0.72f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = actionIcon,
                                                    contentDescription = null,
                                                    tint = statusTextColor,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = actionLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = statusTextColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                                contentDescription = null,
                                                tint = statusTextColor,
                                                modifier = Modifier.size(16.dp)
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

private enum class HeroIncomePeriod {
    MONTHLY,
    YEARLY
}

private data class HeroIncomeSnapshot(
    val dateLabel: String,
    val mainAmount: Double,
    val progressTitle: String,
    val percentage: Int,
    val progressFraction: Float,
    val targetGoal: Double,
    val collectedLabel: String,
    val collectedAmount: Double,
    val pendingLabel: String,
    val pendingAmount: Double
)

@Composable
private fun HeroFinancialOverviewCard(
    metrics: DashboardMetrics,
    payments: List<PaymentEntity>,
    currency: String,
    isEn: Boolean,
    colors: AppPalette,
    resetTick: Int = 0,
    onOpenFinancials: () -> Unit
) {
    val context = LocalContext.current
    var selectedPeriod by rememberSaveable { mutableStateOf(HeroIncomePeriod.MONTHLY) }
    var handledPeriodResetTick by rememberSaveable { mutableIntStateOf(resetTick) }
    LaunchedEffect(resetTick) {
        if (resetTick != handledPeriodResetTick) {
            handledPeriodResetTick = resetTick
            selectedPeriod = HeroIncomePeriod.MONTHLY
        }
    }
    val cleanCurrency = remember(currency) { currency.trim() }
    val (displayCurrencyToken, usesRiyalGlyph) = remember(cleanCurrency, context) {
        CurrencyDisplayHelper.resolveCurrencyBadgeSpec(context, cleanCurrency)
    }

    val snapshot = remember(metrics, payments, selectedPeriod, isEn) {
        val nowCal = Calendar.getInstance()
        val currentYear = nowCal.get(Calendar.YEAR)
        val locale = Locale(if (isEn) "en" else "ar")
        val dayMonthRaw = SimpleDateFormat("d MMMM", locale).format(Date(nowCal.timeInMillis))
        val dayMonth = Formatters.formatDisplayDigits(dayMonthRaw)
        val yearLabel = Formatters.formatDisplayDigits(currentYear.toString())

        val yearStartMillis = Calendar.getInstance().apply {
            set(currentYear, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextYearStartMillis = Calendar.getInstance().apply {
            set(currentYear + 1, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val yearlyCollectedFromPayments = if (payments.isNotEmpty()) {
            payments.sumOf { payment ->
                if (payment.statusEnum == PaymentStatus.PAID &&
                    (payment.paidDateMillis ?: payment.dueDateMillis) in yearStartMillis until nextYearStartMillis
                ) {
                    payment.amount
                } else {
                    0.0
                }
            }
        } else {
            metrics.totalCollected
        }

        val yearlyDueFromPayments = if (payments.isNotEmpty()) {
            payments.sumOf { payment ->
                val isOpen = payment.statusEnum == PaymentStatus.PENDING || payment.statusEnum == PaymentStatus.OVERDUE
                if (isOpen && (payment.dueDateMillis in yearStartMillis until nextYearStartMillis || payment.statusEnum == PaymentStatus.OVERDUE)) {
                    payment.amount
                } else {
                    0.0
                }
            }
        } else {
            metrics.totalPending + metrics.totalOverdue
        }

        val mainAmount: Double
        val collectedAmount: Double
        val pendingAmount: Double
        val dateLabel: String
        val progressTitle: String
        val collectedLabel: String

        if (selectedPeriod == HeroIncomePeriod.MONTHLY) {
            mainAmount = metrics.totalCollected
            collectedAmount = metrics.monthlyCollected
            pendingAmount = metrics.totalPending + metrics.totalOverdue
            dateLabel = if (isEn) "Today, $dayMonth" else "اليوم، $dayMonth"
            progressTitle = if (isEn) "Monthly Collection Rate" else "نسبة التحصيل الشهري"
            collectedLabel = if (isEn) "This Month" else "تحصيل هذا الشهر"
        } else {
            mainAmount = yearlyCollectedFromPayments
            collectedAmount = yearlyCollectedFromPayments
            pendingAmount = yearlyDueFromPayments
            dateLabel = if (isEn) "This Year, $yearLabel" else "العام الحالي، $yearLabel"
            progressTitle = if (isEn) "Annual Collection Rate" else "نسبة التحصيل السنوي"
            collectedLabel = if (isEn) "This Year" else "تحصيل هذا العام"
        }

        val targetGoal = (mainAmount + pendingAmount).coerceAtLeast(0.0)
        val rawFraction = if (targetGoal > 0.0) {
            (mainAmount / targetGoal).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
        val percentage = (rawFraction * 100f).roundToInt().coerceIn(0, 100)

        HeroIncomeSnapshot(
            dateLabel = dateLabel,
            mainAmount = mainAmount,
            progressTitle = progressTitle,
            percentage = percentage,
            progressFraction = rawFraction,
            targetGoal = targetGoal,
            collectedLabel = collectedLabel,
            collectedAmount = collectedAmount,
            pendingLabel = if (isEn) "Due / Overdue" else "مستحق / متأخر",
            pendingAmount = pendingAmount
        )
    }

    val animatedMainIncome by animateFloatAsState(
        targetValue = snapshot.mainAmount.toFloat(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "hero_main_income"
    )
    val animatedTargetGoal by animateFloatAsState(
        targetValue = snapshot.targetGoal.toFloat(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "hero_target_goal"
    )
    val animatedCollected by animateFloatAsState(
        targetValue = snapshot.collectedAmount.toFloat(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "hero_period_collected"
    )
    val animatedPending by animateFloatAsState(
        targetValue = snapshot.pendingAmount.toFloat(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "hero_period_pending"
    )
    val animatedProgressFraction by animateFloatAsState(
        targetValue = snapshot.progressFraction,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "hero_collection_progress"
    )
    val chartMorphFactor by animateFloatAsState(
        targetValue = if (selectedPeriod == HeroIncomePeriod.YEARLY) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "hero_chart_morph"
    )

    fun smoothAmount(animated: Float, target: Double): Double =
        if (abs(animated.toDouble() - target) < 0.5) target else animated.roundToLong().toDouble()

    val displayMainAmount = smoothAmount(animatedMainIncome, snapshot.mainAmount)
    val displayTargetGoal = smoothAmount(animatedTargetGoal, snapshot.targetGoal)
    val displayCollected = smoothAmount(animatedCollected, snapshot.collectedAmount)
    val displayPending = smoothAmount(animatedPending, snapshot.pendingAmount)
    val displayPercentInt = (animatedProgressFraction * 100f).roundToInt().coerceIn(0, 100)

    val themeState = LocalThemeController.current.state
    val heroTheme = remember(colors, themeState) {
        resolveHeroThemeColors(colors = colors, themeState = themeState)
    }
    val cardShape = RoundedCornerShape(20.dp)

    val mainNumberText = remember(displayMainAmount) { Formatters.formatNumber(displayMainAmount) }
    val headlineFontSize = when {
        mainNumberText.length <= 7 -> MaterialTheme.typography.displayLarge.fontSize
        mainNumberText.length <= 10 -> MaterialTheme.typography.displayMedium.fontSize
        else -> MaterialTheme.typography.displaySmall.fontSize
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (colors.isDark) 6.dp else 12.dp,
                shape = cardShape,
                ambientColor = heroTheme.gradEnd.copy(alpha = 0.38f),
                spotColor = heroTheme.gradEnd.copy(alpha = 0.38f)
            )
            .clip(cardShape)
            .border(1.dp, heroTheme.cardBorder, cardShape)
    ) {
        HeroFinTechCanvasBackdrop(
            heroTheme = heroTheme,
            yearlyFactor = chartMorphFactor,
            modifier = Modifier.matchParentSize()
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                // Header: Wallet + Main Total on Start, Frosted Segmented Period Pill on End
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(heroTheme.accent.copy(alpha = 0.20f))
                                .border(
                                    width = 1.dp,
                                    color = heroTheme.accentSoft.copy(alpha = 0.28f),
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = heroTheme.accentSoft,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("إجمالي الدخل المحصل", "Total Collected Income"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = heroTheme.subtleTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = mainNumberText,
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontSize = headlineFontSize,
                                        lineHeight = headlineFontSize * 1.15f,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = colors.onHero,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .alignByBaseline()
                                )
                                if (displayCurrencyToken.isNotEmpty()) {
                                    val spokenCurrency = if (usesRiyalGlyph) {
                                        tr("ريال سعودي", "SAR")
                                    } else {
                                        displayCurrencyToken
                                    }
                                    Text(
                                        text = displayCurrencyToken,
                                        style = if (usesRiyalGlyph) {
                                            MaterialTheme.typography.displayLarge.copy(
                                                fontFamily = SaudiRiyalFontFamily,
                                                fontSize = headlineFontSize,
                                                lineHeight = headlineFontSize * 1.1f,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else {
                                            MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        color = if (usesRiyalGlyph) heroTheme.accentSoft else heroTheme.mutedHero,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .alignByBaseline()
                                            .semantics { contentDescription = spokenCurrency }
                                            .testTag("hero_currency_badge")
                                    )
                                }
                            }
                        }
                    }

                    HeroPeriodSelectorPill(
                        selectedPeriod = selectedPeriod,
                        dateLabel = snapshot.dateLabel,
                        heroTheme = heroTheme,
                        onSelectPeriod = { selectedPeriod = it }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Collection Rate Progress Bar
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(heroTheme.accent)
                            )
                            Text(
                                text = snapshot.progressTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = heroTheme.subtleTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val goalSpec = remember(displayTargetGoal, cleanCurrency, isEn) {
                                CurrencyDisplayHelper.resolveSpec(
                                    context = context,
                                    amount = displayTargetGoal,
                                    currencySymbol = cleanCurrency
                                )
                            }
                            val goalBaseStyle = MaterialTheme.typography.labelSmall
                            val goalLabelText = remember(goalSpec, goalBaseStyle, isEn) {
                                buildAnnotatedString {
                                    append(if (isEn) "(Goal: " else "(الهدف: ")
                                    append(
                                        CurrencyDisplayHelper.buildComposeCurrencyAnnotatedString(
                                            spec = goalSpec,
                                            baseTextStyle = goalBaseStyle,
                                            symbolWeight = FontWeight.Bold,
                                            symbolScale = 1.25f
                                        )
                                    )
                                    append(")")
                                }
                            }
                            Text(
                                text = goalLabelText,
                                style = goalBaseStyle,
                                color = heroTheme.mutedHero.copy(alpha = 0.80f),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = Formatters.formatPercent(displayPercentInt.toDouble()),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = heroTheme.accentSoft,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("hero_progress_percentage")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(7.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(heroTheme.progressTrackBg)
                            .border(
                                width = 1.dp,
                                color = heroTheme.progressTrackBorder,
                                shape = RoundedCornerShape(999.dp)
                            )
                            .padding(1.5.dp)
                    ) {
                        val barFraction = animatedProgressFraction.coerceIn(0f, 1f)
                        if (barFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(barFraction)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(heroTheme.accent, heroTheme.accentSoft)
                                        )
                                    )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 2-Column Income Breakdown Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeroSubMetric(
                        label = snapshot.collectedLabel,
                        amountText = Formatters.formatNumber(displayCollected),
                        currencyText = displayCurrencyToken,
                        usesSaudiRiyalGlyph = usesRiyalGlyph,
                        icon = Icons.Rounded.ArrowDownward,
                        iconTint = heroTheme.accentSoft,
                        badgeBg = heroTheme.accent.copy(alpha = 0.18f),
                        badgeBorder = heroTheme.accent.copy(alpha = 0.30f),
                        labelColor = heroTheme.subtleTitle.copy(alpha = 0.86f),
                        valueColor = colors.onHero,
                        currencyColor = if (usesRiyalGlyph) heroTheme.accentSoft else heroTheme.subtleTitle.copy(alpha = 0.86f),
                        modifier = Modifier.weight(1f)
                    )

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 10.dp)
                            .width(1.dp)
                            .height(34.dp)
                            .background(heroTheme.dividerColor)
                    )

                    HeroSubMetric(
                        label = snapshot.pendingLabel,
                        amountText = Formatters.formatNumber(displayPending),
                        currencyText = displayCurrencyToken,
                        usesSaudiRiyalGlyph = usesRiyalGlyph,
                        icon = Icons.Rounded.ArrowUpward,
                        iconTint = heroTheme.pendingTint,
                        badgeBg = heroTheme.pendingAccent.copy(alpha = 0.18f),
                        badgeBorder = heroTheme.pendingAccent.copy(alpha = 0.30f),
                        labelColor = heroTheme.subtleTitle.copy(alpha = 0.86f),
                        valueColor = colors.onHero,
                        currencyColor = if (usesRiyalGlyph) heroTheme.pendingTint else heroTheme.subtleTitle.copy(alpha = 0.86f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Darker Theme-Tinted Translucent Footer Action Strip
            HorizontalDivider(
                thickness = 1.dp,
                color = heroTheme.pillDivider
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(heroTheme.footerBg)
                    .clickable(onClick = onOpenFinancials)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .testTag("hero_view_financials"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tr("عرض السندات والتقرير المالي المفصل", "View Receipts & Financial Report"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = heroTheme.footerText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = tr("عرض السندات", "View Receipts"),
                    tint = heroTheme.footerChevron,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private data class HeroThemeColors(
    val gradStart: Color,
    val gradMid: Color,
    val gradEnd: Color,
    val footerBg: Color,
    val cardBorder: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentTint: Color,
    val pendingAccent: Color,
    val pendingTint: Color,
    val subtleTitle: Color,
    val mutedHero: Color,
    val pillBg: Color,
    val pillBorder: Color,
    val pillDivider: Color,
    val pillActiveText: Color,
    val progressTrackBg: Color,
    val progressTrackBorder: Color,
    val dividerColor: Color,
    val footerText: Color,
    val footerChevron: Color
)

private fun resolveHeroThemeColors(
    colors: AppPalette,
    themeState: ThemeState
): HeroThemeColors {
    val useDynamic = themeState.useDynamicColor && themeState.supportsDynamicColor
    val isDark = colors.isDark

    if (useDynamic) {
        val gradStart = colors.heroGradientStart
        val gradMid = lerp(colors.heroGradientStart, colors.heroGradientEnd, 0.46f)
        val gradEnd = lerp(colors.heroGradientEnd, Color.Black, if (isDark) 0.16f else 0.22f)
        val footerBg = lerp(colors.heroGradientEnd, Color.Black, 0.36f).copy(alpha = 0.92f)

        val vividSeed = if (relativeLuminance(colors.primary) >= relativeLuminance(colors.secondary)) {
            colors.primary
        } else {
            colors.secondary
        }
        val accent = ensureMinContrast(
            lerp(vividSeed, Color.White, 0.42f),
            gradEnd,
            minRatio = 4.5,
            preferLight = true
        )
        val accentSoft = ensureMinContrast(
            lerp(accent, Color.White, 0.28f),
            gradEnd,
            minRatio = 5.8,
            preferLight = true
        )
        val accentTint = lerp(accentSoft, Color.White, 0.46f)
        val pendingAccent = ensureMinContrast(
            lerp(colors.tertiary, Color(0xFFFBBF24), 0.55f),
            gradEnd,
            minRatio = 4.5,
            preferLight = true
        )
        val pendingTint = lerp(pendingAccent, Color.White, 0.44f)

        return HeroThemeColors(
            gradStart = gradStart,
            gradMid = gradMid,
            gradEnd = gradEnd,
            footerBg = footerBg,
            cardBorder = accent.copy(alpha = if (isDark) 0.30f else 0.24f),
            accent = accent,
            accentSoft = accentSoft,
            accentTint = accentTint,
            pendingAccent = pendingAccent,
            pendingTint = pendingTint,
            subtleTitle = lerp(accentTint, Color.White, 0.35f).copy(alpha = 0.90f),
            mutedHero = accentTint.copy(alpha = 0.86f),
            pillBg = lerp(gradEnd, Color.Black, 0.45f).copy(alpha = 0.60f),
            pillBorder = accentSoft.copy(alpha = 0.20f),
            pillDivider = accentSoft.copy(alpha = 0.14f),
            pillActiveText = Color.White,
            progressTrackBg = lerp(gradEnd, Color.Black, 0.45f).copy(alpha = 0.55f),
            progressTrackBorder = accentSoft.copy(alpha = 0.16f),
            dividerColor = accentTint.copy(alpha = 0.18f),
            footerText = lerp(accentTint, Color.White, 0.55f).copy(alpha = 0.95f),
            footerChevron = accentTint.copy(alpha = 0.90f)
        )
    }

    return when (themeState.themePreset) {
        AppThemePreset.EMERALD_ESTATE -> {
            val gradStart = if (!isDark) Color(0xFF146342) else colors.heroGradientStart
            val gradMid = if (!isDark) Color(0xFF0E5035) else lerp(colors.heroGradientStart, colors.heroGradientEnd, 0.46f)
            val gradEnd = if (!isDark) Color(0xFF073824) else lerp(colors.heroGradientEnd, Color.Black, 0.14f)
            val footerBg = if (!isDark) Color(0xFF062C1D).copy(alpha = 0.92f) else lerp(colors.heroGradientEnd, Color.Black, 0.34f).copy(alpha = 0.92f)
            val accent = Color(0xFF34D399)
            val accentSoft = Color(0xFF6EE7B7)
            val accentTint = Color(0xFFA7F3D0)
            HeroThemeColors(
                gradStart = gradStart,
                gradMid = gradMid,
                gradEnd = gradEnd,
                footerBg = footerBg,
                cardBorder = accent.copy(alpha = if (isDark) 0.28f else 0.22f),
                accent = accent,
                accentSoft = accentSoft,
                accentTint = accentTint,
                pendingAccent = Color(0xFFFBBF24),
                pendingTint = Color(0xFFFDE68A),
                subtleTitle = Color(0xFFD1FAE5).copy(alpha = 0.90f),
                mutedHero = accentTint.copy(alpha = 0.85f),
                pillBg = Color(0xFF031F14).copy(alpha = 0.54f),
                pillBorder = accentSoft.copy(alpha = 0.18f),
                pillDivider = accentSoft.copy(alpha = 0.12f),
                pillActiveText = Color.White,
                progressTrackBg = Color(0xFF031F14).copy(alpha = 0.48f),
                progressTrackBorder = accentSoft.copy(alpha = 0.14f),
                dividerColor = accentTint.copy(alpha = 0.18f),
                footerText = Color(0xFFECFDF5).copy(alpha = 0.95f),
                footerChevron = accentTint.copy(alpha = 0.90f)
            )
        }

        AppThemePreset.ROYAL_NAVY -> {
            val gradStart = colors.heroGradientStart
            val gradMid = lerp(colors.heroGradientStart, colors.heroGradientEnd, 0.46f)
            val gradEnd = lerp(colors.heroGradientEnd, Color.Black, if (isDark) 0.16f else 0.22f)
            val footerBg = lerp(colors.heroGradientEnd, Color.Black, 0.36f).copy(alpha = 0.92f)
            val accent = Color(0xFF60A5FA)
            val accentSoft = Color(0xFF93C5FD)
            val accentTint = Color(0xFFDBEAFE)
            HeroThemeColors(
                gradStart = gradStart,
                gradMid = gradMid,
                gradEnd = gradEnd,
                footerBg = footerBg,
                cardBorder = accent.copy(alpha = if (isDark) 0.30f else 0.24f),
                accent = accent,
                accentSoft = accentSoft,
                accentTint = accentTint,
                pendingAccent = Color(0xFFFBBF24),
                pendingTint = Color(0xFFFDE68A),
                subtleTitle = Color(0xFFE0ECFF).copy(alpha = 0.90f),
                mutedHero = accentTint.copy(alpha = 0.86f),
                pillBg = Color(0xFF071128).copy(alpha = 0.56f),
                pillBorder = accentSoft.copy(alpha = 0.20f),
                pillDivider = accentSoft.copy(alpha = 0.14f),
                pillActiveText = Color.White,
                progressTrackBg = Color(0xFF071128).copy(alpha = 0.50f),
                progressTrackBorder = accentSoft.copy(alpha = 0.16f),
                dividerColor = accentTint.copy(alpha = 0.18f),
                footerText = Color(0xFFEFF6FF).copy(alpha = 0.95f),
                footerChevron = accentTint.copy(alpha = 0.90f)
            )
        }

        AppThemePreset.EXECUTIVE_GOLD -> {
            val gradStart = colors.heroGradientStart
            val gradMid = lerp(colors.heroGradientStart, colors.heroGradientEnd, 0.46f)
            val gradEnd = lerp(colors.heroGradientEnd, Color.Black, if (isDark) 0.18f else 0.24f)
            val footerBg = lerp(colors.heroGradientEnd, Color.Black, 0.38f).copy(alpha = 0.92f)
            val accent = Color(0xFFF59E0B)
            val accentSoft = Color(0xFFFCD34D)
            val accentTint = Color(0xFFFEF3C7)
            HeroThemeColors(
                gradStart = gradStart,
                gradMid = gradMid,
                gradEnd = gradEnd,
                footerBg = footerBg,
                cardBorder = accent.copy(alpha = if (isDark) 0.32f else 0.26f),
                accent = accent,
                accentSoft = accentSoft,
                accentTint = accentTint,
                pendingAccent = Color(0xFFFB923C),
                pendingTint = Color(0xFFFED7AA),
                subtleTitle = Color(0xFFFEF3C7).copy(alpha = 0.90f),
                mutedHero = accentTint.copy(alpha = 0.86f),
                pillBg = Color(0xFF240D02).copy(alpha = 0.58f),
                pillBorder = accentSoft.copy(alpha = 0.22f),
                pillDivider = accentSoft.copy(alpha = 0.15f),
                pillActiveText = Color.White,
                progressTrackBg = Color(0xFF240D02).copy(alpha = 0.52f),
                progressTrackBorder = accentSoft.copy(alpha = 0.18f),
                dividerColor = accentTint.copy(alpha = 0.18f),
                footerText = Color(0xFFFFFBEB).copy(alpha = 0.95f),
                footerChevron = accentTint.copy(alpha = 0.90f)
            )
        }

        AppThemePreset.MODERN_PLUM -> {
            val gradStart = colors.heroGradientStart
            val gradMid = lerp(colors.heroGradientStart, colors.heroGradientEnd, 0.46f)
            val gradEnd = lerp(colors.heroGradientEnd, Color.Black, if (isDark) 0.16f else 0.22f)
            val footerBg = lerp(colors.heroGradientEnd, Color.Black, 0.36f).copy(alpha = 0.92f)
            val accent = Color(0xFFA78BFA)
            val accentSoft = Color(0xFFC4B5FD)
            val accentTint = Color(0xFFEDE9FE)
            HeroThemeColors(
                gradStart = gradStart,
                gradMid = gradMid,
                gradEnd = gradEnd,
                footerBg = footerBg,
                cardBorder = accent.copy(alpha = if (isDark) 0.30f else 0.24f),
                accent = accent,
                accentSoft = accentSoft,
                accentTint = accentTint,
                pendingAccent = Color(0xFFFBBF24),
                pendingTint = Color(0xFFFDE68A),
                subtleTitle = Color(0xFFF3E8FF).copy(alpha = 0.90f),
                mutedHero = accentTint.copy(alpha = 0.86f),
                pillBg = Color(0xFF170738).copy(alpha = 0.56f),
                pillBorder = accentSoft.copy(alpha = 0.20f),
                pillDivider = accentSoft.copy(alpha = 0.14f),
                pillActiveText = Color.White,
                progressTrackBg = Color(0xFF170738).copy(alpha = 0.50f),
                progressTrackBorder = accentSoft.copy(alpha = 0.16f),
                dividerColor = accentTint.copy(alpha = 0.18f),
                footerText = Color(0xFFF5F3FF).copy(alpha = 0.95f),
                footerChevron = accentTint.copy(alpha = 0.90f)
            )
        }
    }
}

@Composable
private fun HeroPeriodSelectorPill(
    selectedPeriod: HeroIncomePeriod,
    dateLabel: String,
    heroTheme: HeroThemeColors,
    onSelectPeriod: (HeroIncomePeriod) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = heroTheme.pillBg,
        border = BorderStroke(1.dp, heroTheme.pillBorder)
    ) {
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .widthIn(min = 112.dp)
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeroPeriodChip(
                    label = tr("شهري", "Monthly"),
                    isSelected = selectedPeriod == HeroIncomePeriod.MONTHLY,
                    accentColor = heroTheme.accent,
                    activeTextColor = heroTheme.pillActiveText,
                    inactiveTextColor = heroTheme.accentTint.copy(alpha = 0.72f),
                    testTag = "hero_period_monthly",
                    onClick = { onSelectPeriod(HeroIncomePeriod.MONTHLY) }
                )
                HeroPeriodChip(
                    label = tr("سنوي", "Yearly"),
                    isSelected = selectedPeriod == HeroIncomePeriod.YEARLY,
                    accentColor = heroTheme.accent,
                    activeTextColor = heroTheme.pillActiveText,
                    inactiveTextColor = heroTheme.accentTint.copy(alpha = 0.72f),
                    testTag = "hero_period_yearly",
                    onClick = { onSelectPeriod(HeroIncomePeriod.YEARLY) }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(heroTheme.pillDivider)
            )
            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(heroTheme.accent)
                )
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = heroTheme.accentTint.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("hero_period_date_label")
                )
            }
        }
    }
}

@Composable
private fun HeroPeriodChip(
    label: String,
    isSelected: Boolean,
    accentColor: Color,
    activeTextColor: Color,
    inactiveTextColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) accentColor.copy(alpha = 0.28f) else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "period_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) accentColor.copy(alpha = 0.42f) else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "period_chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) activeTextColor else inactiveTextColor,
        animationSpec = tween(durationMillis = 200),
        label = "period_chip_text"
    )

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = isSelected }
            .padding(horizontal = 11.dp, vertical = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HeroFinTechCanvasBackdrop(
    heroTheme: HeroThemeColors,
    yearlyFactor: Float,
    modifier: Modifier = Modifier
) {
    val gradStart = heroTheme.gradStart
    val gradMid = heroTheme.gradMid
    val gradEnd = heroTheme.gradEnd
    val accentPrimary = heroTheme.accent
    val accentSoft = heroTheme.accentSoft
    val accentTint = heroTheme.accentTint
    val pendingAccent = heroTheme.pendingAccent

    Box(
        modifier = modifier.drawWithCache {
            val baseBrush = Brush.linearGradient(
                colors = listOf(gradStart, gradMid, gradEnd),
                start = Offset.Zero,
                end = Offset(size.width * 0.55f, size.height)
            )
            val sx = size.width / 380f
            val sy = size.height / 240f
            val unit = minOf(sx, sy)

            val gridStep = 20f * unit
            val gridColor = accentPrimary.copy(alpha = 0.045f)
            val radarCenter = Offset(110f * sx, 65f * sy)
            val radarGlowBrush = Brush.radialGradient(
                colors = listOf(
                    accentPrimary.copy(alpha = 0.095f),
                    Color.Transparent
                ),
                center = radarCenter,
                radius = 130f * unit
            )
            val dashedRingEffect = PathEffect.dashPathEffect(floatArrayOf(4f * unit, 4f * unit))
            val dashedRingStroke1 = Stroke(width = 1f, pathEffect = dashedRingEffect)
            val dashedRingStroke2 = Stroke(width = 0.8f, pathEffect = dashedRingEffect)
            val ringStroke1 = Stroke(width = 1f)

            val sweepRadius = 110f * unit
            val conePath = Path().apply {
                moveTo(radarCenter.x, radarCenter.y)
                val startRad = (-32.0) * PI / 180.0
                val steps = 10
                for (i in 0..steps) {
                    val a = startRad + (i.toDouble() / steps) * (32.0 * PI / 180.0)
                    lineTo(
                        radarCenter.x + (cos(a) * sweepRadius).toFloat(),
                        radarCenter.y + (sin(a) * sweepRadius).toFloat()
                    )
                }
                close()
            }
            val coneBrush = Brush.radialGradient(
                colors = listOf(
                    accentSoft.copy(alpha = 0.09f),
                    accentPrimary.copy(alpha = 0.02f),
                    Color.Transparent
                ),
                center = radarCenter,
                radius = sweepRadius
            )
            val sweepLineBrush = Brush.linearGradient(
                colors = listOf(
                    accentTint.copy(alpha = 0.14f),
                    accentPrimary.copy(alpha = 0.02f)
                ),
                start = radarCenter,
                end = Offset(radarCenter.x + sweepRadius, radarCenter.y)
            )

            val blips = listOf(
                Triple(65f, 0.0, accentPrimary),
                Triple(65f, 45.0, pendingAccent),
                Triple(65f, 90.0, accentSoft),
                Triple(50f, 180.0, pendingAccent),
                Triple(105f, 340.0, accentSoft)
            ).map { (dist, deg, blipColor) ->
                val rad = deg * PI / 180.0
                val bx = radarCenter.x + (cos(rad) * dist * unit).toFloat()
                val by = radarCenter.y + (sin(rad) * dist * unit).toFloat()
                Offset(bx, by) to blipColor
            }

            fun mx(m: Float, y: Float): Float = (m + (y - m) * yearlyFactor) * sx
            fun my(m: Float, y: Float): Float = (m + (y - m) * yearlyFactor) * sy

            val collectedLinePath = Path().apply {
                moveTo(0f, my(170f, 185f))
                cubicTo(
                    mx(60f, 70f), my(160f, 130f),
                    mx(110f, 140f), my(135f, 85f),
                    mx(170f, 210f), my(120f, 55f)
                )
                cubicTo(
                    mx(230f, 270f), my(105f, 38f),
                    mx(290f, 330f), my(85f, 30f),
                    size.width, my(75f, 25f)
                )
            }
            val collectedAreaPath = Path().apply {
                addPath(collectedLinePath)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            val collectedAreaBrush = Brush.verticalGradient(
                colors = listOf(
                    accentPrimary.copy(alpha = 0.115f),
                    accentPrimary.copy(alpha = 0.03f),
                    Color.Transparent
                )
            )

            val pendingLinePath = Path().apply {
                moveTo(0f, my(195f, 192f))
                cubicTo(
                    mx(65f, 80f), my(190f, 175f),
                    mx(120f, 150f), my(175f, 162f),
                    mx(190f, 220f), my(165f, 142f)
                )
                cubicTo(
                    mx(260f, 280f), my(155f, 128f),
                    mx(310f, 330f), my(148f, 118f),
                    size.width, my(135f, 108f)
                )
            }
            val pendingAreaPath = Path().apply {
                addPath(pendingLinePath)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            val pendingAreaBrush = Brush.verticalGradient(
                colors = listOf(
                    pendingAccent.copy(alpha = 0.07f),
                    Color.Transparent
                )
            )
            val pendingLineStroke = Stroke(
                width = 1.6f * unit,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.5f * unit, 4f * unit))
            )
            val collectedLineStroke = Stroke(
                width = 2.1f * unit,
                cap = StrokeCap.Round
            )
            val gaugeX = mx(290f, 330f)
            val collectedPeakY = my(85f, 30f)
            val pendingPeakY = my(148f, 118f)
            val midDot = Offset(mx(170f, 210f), my(120f, 55f))
            val pendingPeak = Offset(gaugeX, pendingPeakY)
            val collectedPeak = Offset(gaugeX, collectedPeakY)
            val gaugeDashEffect = PathEffect.dashPathEffect(floatArrayOf(3f * unit, 3.5f * unit))
            val blipStroke = Stroke(width = 0.8f * unit)
            val midDotStroke = Stroke(width = 0.9f * unit)
            val pendingPeakStroke = Stroke(width = 1f * unit)
            val collectedPeakStroke = Stroke(width = 1.1f * unit)

            onDrawBehind {
                drawRect(brush = baseBrush)

                if (gridStep >= 6f) {
                    var gx = gridStep
                    while (gx < size.width) {
                        drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 0.8f)
                        gx += gridStep
                    }
                    var gy = gridStep
                    while (gy < size.height) {
                        drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 0.8f)
                        gy += gridStep
                    }
                }

                drawCircle(
                    brush = radarGlowBrush,
                    center = radarCenter,
                    radius = 130f * unit
                )
                drawCircle(color = accentPrimary.copy(alpha = 0.08f), radius = 30f * unit, center = radarCenter, style = ringStroke1)
                drawCircle(color = accentSoft.copy(alpha = 0.07f), radius = 65f * unit, center = radarCenter, style = dashedRingStroke1)
                drawCircle(color = accentPrimary.copy(alpha = 0.055f), radius = 105f * unit, center = radarCenter, style = ringStroke1)
                drawCircle(color = accentPrimary.copy(alpha = 0.04f), radius = 145f * unit, center = radarCenter, style = dashedRingStroke2)

                drawLine(color = accentSoft.copy(alpha = 0.055f), start = Offset(0f, radarCenter.y), end = Offset(250f * sx, radarCenter.y), strokeWidth = 0.8f)
                drawLine(color = accentSoft.copy(alpha = 0.055f), start = Offset(radarCenter.x, 0f), end = Offset(radarCenter.x, 190f * sy), strokeWidth = 0.8f)

                rotate(degrees = 325f, pivot = radarCenter) {
                    drawPath(path = conePath, brush = coneBrush)
                    drawLine(
                        brush = sweepLineBrush,
                        start = radarCenter,
                        end = Offset(radarCenter.x + sweepRadius, radarCenter.y),
                        strokeWidth = 1.6f * unit,
                        cap = StrokeCap.Round
                    )
                }

                drawCircle(color = accentSoft.copy(alpha = 0.18f), radius = 2.5f * unit, center = radarCenter)
                blips.forEach { (center, blipColor) ->
                    drawCircle(color = blipColor.copy(alpha = 0.16f), radius = 2.3f * unit, center = center)
                    drawCircle(color = blipColor.copy(alpha = 0.12f), radius = 5.2f * unit, center = center, style = blipStroke)
                }

                drawPath(path = collectedAreaPath, brush = collectedAreaBrush)
                drawPath(path = pendingAreaPath, brush = pendingAreaBrush)
                drawPath(path = pendingLinePath, color = pendingAccent.copy(alpha = 0.28f), style = pendingLineStroke)
                drawPath(path = collectedLinePath, color = accentPrimary.copy(alpha = 0.34f), style = collectedLineStroke)

                drawLine(
                    color = accentSoft.copy(alpha = 0.20f),
                    start = Offset(gaugeX, collectedPeakY),
                    end = Offset(gaugeX, 200f * sy),
                    strokeWidth = 1f * unit,
                    pathEffect = gaugeDashEffect
                )

                drawCircle(color = accentTint.copy(alpha = 0.32f), radius = 2.8f * unit, center = midDot)
                drawCircle(color = accentPrimary.copy(alpha = 0.40f), radius = 2.8f * unit, center = midDot, style = midDotStroke)

                drawCircle(color = pendingAccent.copy(alpha = 0.38f), radius = 3.5f * unit, center = pendingPeak)
                drawCircle(color = Color.White.copy(alpha = 0.35f), radius = 3.5f * unit, center = pendingPeak, style = pendingPeakStroke)

                drawCircle(color = accentPrimary.copy(alpha = 0.45f), radius = 4f * unit, center = collectedPeak)
                drawCircle(color = Color.White.copy(alpha = 0.42f), radius = 4f * unit, center = collectedPeak, style = collectedPeakStroke)
            }
        }
    )
}

@Composable
private fun HeroSubMetric(
    label: String,
    amountText: String,
    currencyText: String,
    usesSaudiRiyalGlyph: Boolean,
    icon: ImageVector,
    iconTint: Color,
    badgeBg: Color,
    badgeBorder: Color,
    labelColor: Color,
    valueColor: Color,
    currencyColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(badgeBg)
                .border(1.dp, badgeBorder, CircleShape),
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val subAmountStyle = MaterialTheme.typography.titleSmall
                Text(
                    text = amountText,
                    style = subAmountStyle,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .alignByBaseline()
                )
                if (currencyText.isNotEmpty()) {
                    val spokenCurrency = if (usesSaudiRiyalGlyph) tr("ريال سعودي", "SAR") else currencyText
                    Text(
                        text = currencyText,
                        style = if (usesSaudiRiyalGlyph) {
                            subAmountStyle.copy(
                                fontFamily = SaudiRiyalFontFamily,
                                fontSize = subAmountStyle.fontSize * 1.25f,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        fontWeight = if (usesSaudiRiyalGlyph) FontWeight.Bold else FontWeight.Medium,
                        color = currencyColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .alignByBaseline()
                            .semantics { contentDescription = spokenCurrency }
                    )
                }
            }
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
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                color = colors.primaryAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
