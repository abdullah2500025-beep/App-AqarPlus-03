package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Domain
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.RentBasis
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.localization.formatFloorDisplay
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.MainUiState
import com.example.ui.components.ArchitecturalFloorStripCard
import com.example.ui.components.ArchitecturalMatrixUnitTile
import com.example.ui.components.DetailTopBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FloorMatrixHelper
import com.example.ui.components.FloorStatusDotsPill
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.MatrixArrowEaseOut
import com.example.ui.components.MatrixPhysicsEasing
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.SelectedUnitQuickBar
import com.example.ui.components.StatusPill
import com.example.ui.components.UnitMatrixContext
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.matrixBouncePress
import com.example.ui.components.rememberMatrixVisualTokens
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppPalette
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalThemeController
import com.example.ui.theme.ensureMinContrast
import com.example.ui.theme.relativeLuminance
import com.example.ui.theme.resolvePropertyCardColors
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import kotlin.math.roundToInt

private enum class PropertyVisualizerMode(
    val arLabel: String,
    val enLabel: String,
    val icon: ImageVector
) {
    ELEVATION("الواجهة الرئيسية", "Main Facade", Icons.Rounded.Domain),
    FLOOR_PLAN("مسقط الأدوار", "Floor Plan", Icons.Rounded.Layers),
    SMART_GRID("الشبكة الذكية", "Smart Grid", Icons.Rounded.GridView)
}

@Composable
fun PropertyDetailScreen(
    propertyId: Long,
    uiState: MainUiState,
    onEditProperty: (PropertyEntity) -> Unit,
    onDeleteProperty: (PropertyEntity) -> Unit,
    onAddUnit: (PropertyEntity) -> Unit = {},
    onOpenUnitDetail: (UnitEntity) -> Unit,
    onAssignTenantToUnit: (UnitEntity) -> Unit,
    onOpenTenantDetail: (TenantEntity) -> Unit = {},
    onAddPaymentForTenant: (TenantEntity) -> Unit = {},
    onAddExpenseForUnit: (UnitEntity) -> Unit = {},
    onBack: () -> Unit,
    isRouteActive: Boolean = true
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val matrixTokens = rememberMatrixVisualTokens(colors)
    val currency = uiState.settings.currencySymbol
    val officeName = uiState.settings.officeName

    val listState = rememberLazyListState()
    val filterScrollState = rememberScrollState()
    val floorStripScrollState = rememberScrollState()

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var visualizerModeName by rememberSaveable(propertyId) {
        mutableStateOf(PropertyVisualizerMode.ELEVATION.name)
    }
    val visualizerMode = PropertyVisualizerMode.entries.find { it.name == visualizerModeName }
        ?: PropertyVisualizerMode.ELEVATION
    var isMatrixSortAscending by rememberSaveable(propertyId, visualizerModeName) {
        mutableStateOf(visualizerMode != PropertyVisualizerMode.ELEVATION)
    }
    var statusFilterName by rememberSaveable(propertyId) { mutableStateOf<String?>(null) }
    var viewingHoldFilterOnly by rememberSaveable(propertyId) { mutableStateOf(false) }
    val statusFilter: UnitStatus? = statusFilterName?.let { key ->
        UnitStatus.entries.find { it.name == key }
    }
    var selectedUnitId by rememberSaveable(propertyId) { mutableStateOf<Long?>(null) }
    var isQuickBarVisible by rememberSaveable(propertyId) { mutableStateOf(false) }
    var selectedFloor by rememberSaveable(propertyId) { mutableStateOf<String?>(null) }
    var floorExpandOverridesEncoded by rememberSaveable(propertyId) { mutableStateOf("") }

    val floorExpandOverrides = remember(floorExpandOverridesEncoded) {
        if (floorExpandOverridesEncoded.isBlank()) {
            emptyMap()
        } else {
            floorExpandOverridesEncoded.split("||").mapNotNull { entry ->
                val eq = entry.lastIndexOf('=')
                if (eq > 0) {
                    entry.substring(0, eq) to (entry.substring(eq + 1) == "1")
                } else null
            }.toMap()
        }
    }

    fun updateFloorExpandOverrides(updated: Map<String, Boolean>) {
        floorExpandOverridesEncoded = updated.entries.joinToString("||") { "${it.key}=${if (it.value) "1" else "0"}" }
    }

    val effectiveRouteActive = LocalRouteActive.current && isRouteActive
    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
    val property = uiState.properties.find { it.id == propertyId }
    if (property == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg)
        ) {
            DetailTopBar(
                title = tr("ملف العقار", "Property Profile"),
                onBack = onBack
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    icon = Icons.Rounded.WarningAmber,
                    title = tr("العقار غير موجود", "Property Not Found"),
                    subtitle = tr("ربما تم حذف هذا العقار من النظام.", "This property may have been deleted."),
                    actionLabel = tr("رجوع", "Back"),
                    onActionClick = onBack
                )
            }
        }
        return@CompositionLocalProvider
    }

    val cardColors = resolvePropertyCardColors(property.cardColorEnum, colors)
    val propertyUnits = remember(uiState.units, property.id, isMatrixSortAscending) {
        val raw = uiState.units.filter { it.propertyId == property.id }
        if (isMatrixSortAscending) {
            raw.sortedWith(
                compareBy<UnitEntity> { extractFloorSortRank(it.floor) }
                    .thenBy { unitNumberSortRank(it.unitNumber) }
                    .thenBy { it.unitNumber }
            )
        } else {
            raw.sortedWith(
                compareByDescending<UnitEntity> { extractFloorSortRank(it.floor) }
                    .thenByDescending { unitNumberSortRank(it.unitNumber) }
                    .thenByDescending { it.unitNumber }
            )
        }
    }
    val unitMatrixContexts = remember(
        propertyUnits,
        property.typeEnum,
        uiState.tenants,
        uiState.personUnitRoles,
        uiState.leaseGroupUnits,
        uiState.marketingLeads
    ) {
        FloorMatrixHelper.buildUnitMatrixContextMap(
            units = propertyUnits,
            propertyType = property.typeEnum,
            tenants = uiState.tenants,
            personUnitRoles = uiState.personUnitRoles,
            leaseGroupUnits = uiState.leaseGroupUnits,
            marketingLeads = uiState.marketingLeads
        )
    }
    val activeTenantByUnitId = remember(unitMatrixContexts) {
        unitMatrixContexts.mapNotNull { (unitId, ctx) ->
            ctx.primaryTenant?.let { unitId to it }
        }.toMap()
    }
    val expensesByUnitId = remember(uiState.expenses) {
        uiState.expenses.asSequence()
            .filter { it.unitId != null }
            .groupBy { it.unitId!! }
    }
    val paymentsByTenantId = remember(uiState.payments) {
        uiState.payments.groupBy { it.tenantId }
    }
    val overdueTenantIds = remember(uiState.payments) {
        uiState.payments.asSequence()
            .filter { it.statusEnum == PaymentStatus.OVERDUE }
            .mapNotNull { it.tenantId }
            .toSet()
    }

    val occupiedCount = remember(propertyUnits) { propertyUnits.count { it.statusEnum == UnitStatus.OCCUPIED } }
    val vacantCount = remember(propertyUnits) { propertyUnits.count { it.statusEnum == UnitStatus.VACANT } }
    val maintenanceCount = remember(propertyUnits) { propertyUnits.count { it.statusEnum == UnitStatus.MAINTENANCE } }
    val notEligibleCount = remember(propertyUnits) { propertyUnits.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE } }
    val viewingHoldCount = remember(unitMatrixContexts) {
        unitMatrixContexts.values.count { it.hasScheduledViewingLead }
    }
    val leasableCount = remember(propertyUnits.size, notEligibleCount) {
        (propertyUnits.size - notEligibleCount).coerceAtLeast(0)
    }
    val occupancyRate = remember(occupiedCount, leasableCount) {
        if (leasableCount > 0) {
            (occupiedCount.toFloat() / leasableCount.toFloat()).coerceIn(0f, 1f)
        } else 0f
    }
    val occupancyPctInt = remember(occupancyRate) {
        (occupancyRate * 100f).roundToInt().coerceIn(0, 100)
    }

    val occupiedMonthlyYield = remember(propertyUnits) {
        propertyUnits
            .filter { it.statusEnum == UnitStatus.OCCUPIED }
            .sumOf { if (it.rentBasisEnum == RentBasis.ANNUAL) it.rentAmount / 12.0 else it.rentAmount }
    }
    val totalMonthlyPotential = remember(propertyUnits) {
        propertyUnits
            .filter { it.statusEnum != UnitStatus.NOT_ELIGIBLE }
            .sumOf { if (it.rentBasisEnum == RentBasis.ANNUAL) it.rentAmount / 12.0 else it.rentAmount }
    }

    val displayableUnits = remember(propertyUnits, property.hideIneligibleUnits, statusFilter) {
        if (property.hideIneligibleUnits && statusFilter != UnitStatus.NOT_ELIGIBLE) {
            propertyUnits.filter { it.statusEnum != UnitStatus.NOT_ELIGIBLE }
        } else {
            propertyUnits
        }
    }

    val floorGroups = remember(displayableUnits, isMatrixSortAscending) {
        val grouped = displayableUnits.groupBy { it.floor.ifBlank { "الأول" } }.entries
        if (isMatrixSortAscending) {
            grouped.sortedBy { extractFloorSortRank(it.key) }
        } else {
            grouped.sortedByDescending { extractFloorSortRank(it.key) }
        }
    }

    val filteredUnits = remember(displayableUnits, statusFilter, viewingHoldFilterOnly, unitMatrixContexts) {
        when {
            viewingHoldFilterOnly -> displayableUnits.filter { unitMatrixContexts[it.id]?.hasScheduledViewingLead == true }
            statusFilter == null -> displayableUnits
            else -> displayableUnits.filter { it.statusEnum == statusFilter }
        }
    }

    LaunchedEffect(floorGroups, visualizerMode) {
        if (floorGroups.isNotEmpty() && (selectedFloor == null || floorGroups.none { it.key == selectedFloor })) {
            selectedFloor = floorGroups.first().key
        }
    }

    LaunchedEffect(visualizerMode) {
        if (visualizerMode == PropertyVisualizerMode.FLOOR_PLAN && floorGroups.isNotEmpty()) {
            if (selectedFloor == null || floorGroups.none { it.key == selectedFloor }) {
                selectedFloor = floorGroups.first().key
            }
            floorStripScrollState.scrollTo(0)
        }
    }

    LaunchedEffect(filteredUnits, displayableUnits) {
        val currentValid = filteredUnits.any { it.id == selectedUnitId }
        if (!currentValid) {
            selectedUnitId = filteredUnits.firstOrNull()?.id ?: displayableUnits.firstOrNull()?.id
        }
    }

    val inspectedUnit = displayableUnits.find { it.id == selectedUnitId }
        ?: filteredUnits.firstOrNull()
        ?: displayableUnits.firstOrNull()
    val inspectedContext = inspectedUnit?.let { unitMatrixContexts[it.id] }
    val pendingPropertyExpenses = remember(propertyUnits, expensesByUnitId) {
        propertyUnits.flatMap { expensesByUnitId[it.id].orEmpty() }
            .filter { it.statusEnum == ExpenseStatus.PENDING }
    }
    val pendingExpensesTotal = remember(pendingPropertyExpenses) {
        pendingPropertyExpenses.sumOf { it.amount }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(matrixTokens.canvasSurface)
    ) {
        DetailTopBar(
            title = property.name,
            onBack = onBack,
            onAddAction = { onAddUnit(property) },
            onEdit = { onEditProperty(property) },
            onDelete = { showDeleteConfirm = true },
            addLabel = tr("إضافة وحدة", "Add Unit"),
            editLabel = tr("تعديل العقار", "Edit Property"),
            deleteLabel = tr("حذف العقار", "Delete Property"),
            titleTag = "property_detail_title"
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Property Info Ribbon
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PropertyAvatar(
                        imagePath = property.imagePath,
                        accentColor = cardColors.accent,
                        contentDescription = property.name,
                        size = 46.dp,
                        cornerRadius = 12.dp,
                        propertyType = property.typeEnum
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = property.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = listOfNotNull(
                                    property.location.ifBlank { tr("الموقع غير محدد", "Location unspecified") },
                                    property.typeEnum.localizedLabel(lang),
                                    if (isEn) "${Formatters.formatCount(property.floorsCount)} Floors" else "${property.floorsCount} أدوار"
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 2. Hero Matrix Summary Card (Occupancy Ring + Monthly Yield + 4 Interactive Status Counters)
            item {
                PropertyHeroMatrixCard(
                    occupancyRate = occupancyRate,
                    occupancyPctInt = occupancyPctInt,
                    occupiedCount = occupiedCount,
                    leasableCount = leasableCount,
                    totalUnitsCount = propertyUnits.size,
                    occupiedMonthlyYield = occupiedMonthlyYield,
                    totalMonthlyPotential = totalMonthlyPotential,
                    vacantCount = vacantCount,
                    maintenanceCount = maintenanceCount,
                    notEligibleCount = notEligibleCount,
                    currency = currency,
                    activeStatusFilter = statusFilter,
                    onFilterSelected = { target ->
                        viewingHoldFilterOnly = false
                        statusFilterName = if (statusFilter == target) null else target.name
                    },
                    colors = colors,
                    isEn = isEn
                )
            }

            // 3. Visualizer Mode Segmented Switcher & Status Filter Pills (code.html:131-179)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = matrixTokens.surfaceContainer,
                        border = BorderStroke(1.dp, matrixTokens.surfaceContainerBorder),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PropertyVisualizerMode.entries.forEach { mode ->
                                val selected = visualizerMode == mode
                                val tabInteraction = remember(mode) { MutableInteractionSource() }
                                val bg by animateColorAsState(
                                    targetValue = if (selected) matrixTokens.surfaceCard else Color.Transparent,
                                    animationSpec = tween(durationMillis = 220, easing = MatrixPhysicsEasing),
                                    label = "vis_mode_bg"
                                )
                                val elev by animateDpAsState(
                                    targetValue = if (selected) 2.dp else 0.dp,
                                    animationSpec = tween(durationMillis = 220, easing = MatrixPhysicsEasing),
                                    label = "vis_mode_elev"
                                )
                                val contentColor by animateColorAsState(
                                    targetValue = if (selected) matrixTokens.emeraldDeep else matrixTokens.textMuted,
                                    animationSpec = tween(durationMillis = 200, easing = MatrixPhysicsEasing),
                                    label = "vis_mode_fg"
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = bg,
                                    shadowElevation = elev,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .matrixBouncePress(tabInteraction, pressedScale = 0.98f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(
                                            interactionSource = tabInteraction,
                                            indication = null,
                                            onClick = { visualizerModeName = mode.name }
                                        )
                                        .testTag("property_visualizer_${mode.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = mode.icon,
                                            contentDescription = null,
                                            tint = contentColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = if (isEn) mode.enLabel else mode.arLabel,
                                            fontSize = 10.5.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                                            color = contentColor,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(filterScrollState)
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val allSelected = statusFilter == null && !viewingHoldFilterOnly
                        val allInteraction = remember { MutableInteractionSource() }
                        val allBg by animateColorAsState(
                            targetValue = if (allSelected) matrixTokens.emeraldDeep else matrixTokens.surfaceContainer,
                            animationSpec = tween(200, easing = MatrixPhysicsEasing),
                            label = "all_pill_bg"
                        )
                        Surface(
                            shape = CircleShape,
                            color = allBg,
                            border = BorderStroke(
                                1.dp,
                                if (allSelected) matrixTokens.emeraldDeep else matrixTokens.surfaceContainerBorder
                            ),
                            shadowElevation = if (allSelected) 2.dp else 0.dp,
                            modifier = Modifier
                                .matrixBouncePress(allInteraction, pressedScale = 0.95f)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = allInteraction,
                                    indication = null,
                                    onClick = {
                                        statusFilterName = null
                                        viewingHoldFilterOnly = false
                                    }
                                )
                                .testTag("property_detail_filter_all")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = tr("الكل", "All"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (allSelected) matrixTokens.onEmeraldDeep else matrixTokens.textStrong
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (allSelected) matrixTokens.emeraldContainer else matrixTokens.surfaceCard
                                ) {
                                    Text(
                                        text = Formatters.formatCount(propertyUnits.size),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (allSelected) matrixTokens.onEmeraldContainer else matrixTokens.textStrong,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        listOf(
                            Triple(UnitStatus.OCCUPIED, occupiedCount, matrixTokens.dotEmerald),
                            Triple(UnitStatus.VACANT, vacantCount, matrixTokens.dotMutedRing),
                            Triple(UnitStatus.MAINTENANCE, maintenanceCount, matrixTokens.dotAmber),
                            Triple(UnitStatus.NOT_ELIGIBLE, notEligibleCount, matrixTokens.textMuted)
                        ).forEach { (status, count, dotColor) ->
                            val selected = statusFilter == status && !viewingHoldFilterOnly
                            val pillInteraction = remember(status) { MutableInteractionSource() }
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) matrixTokens.emeraldDeep else matrixTokens.surfaceContainer,
                                animationSpec = tween(200, easing = MatrixPhysicsEasing),
                                label = "status_pill_${status.name}"
                            )
                            Surface(
                                shape = CircleShape,
                                color = pillBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) matrixTokens.emeraldDeep else matrixTokens.surfaceContainerBorder
                                ),
                                modifier = Modifier
                                    .matrixBouncePress(pillInteraction, pressedScale = 0.95f)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = pillInteraction,
                                        indication = null,
                                        onClick = {
                                            viewingHoldFilterOnly = false
                                            statusFilterName = if (selected) null else status.name
                                        }
                                    )
                                    .testTag("property_detail_filter_${status.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (status == UnitStatus.VACANT) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    1.5.dp,
                                                    if (selected) matrixTokens.onEmeraldDeep else matrixTokens.textMuted,
                                                    CircleShape
                                                )
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) matrixTokens.onEmeraldDeep else dotColor)
                                        )
                                    }
                                    Text(
                                        text = if (isEn) {
                                            "${status.localizedLabel(lang)} (${Formatters.formatCount(count)})"
                                        } else {
                                            "${status.arabicLabel} ($count)"
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) matrixTokens.onEmeraldDeep else matrixTokens.textStrong
                                    )
                                }
                            }
                        }

                        if (viewingHoldCount > 0) {
                            val holdInteraction = remember { MutableInteractionSource() }
                            val holdBg by animateColorAsState(
                                targetValue = if (viewingHoldFilterOnly) matrixTokens.emeraldDeep else matrixTokens.surfaceContainer,
                                animationSpec = tween(200, easing = MatrixPhysicsEasing),
                                label = "hold_pill_bg"
                            )
                            Surface(
                                shape = CircleShape,
                                color = holdBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (viewingHoldFilterOnly) matrixTokens.emeraldDeep else matrixTokens.surfaceContainerBorder
                                ),
                                modifier = Modifier
                                    .matrixBouncePress(holdInteraction, pressedScale = 0.95f)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = holdInteraction,
                                        indication = null,
                                        onClick = {
                                            statusFilterName = null
                                            viewingHoldFilterOnly = !viewingHoldFilterOnly
                                        }
                                    )
                                    .testTag("property_detail_filter_reserved_viewing")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (viewingHoldFilterOnly) matrixTokens.onEmeraldDeep else matrixTokens.dotBlue)
                                    )
                                    Text(
                                        text = if (isEn) {
                                            "Viewing Hold (${Formatters.formatCount(viewingHoldCount)})"
                                        } else {
                                            "محجوزة / معاينة ($viewingHoldCount)"
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (viewingHoldFilterOnly) matrixTokens.onEmeraldDeep else matrixTokens.textStrong
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Interactive Architectural Matrix Section (Header + Lazy Floor Cards / Mode Body)
            if (propertyUnits.isEmpty()) {
                item(key = "matrix_empty") {
                    EmptyStateCard(
                        icon = Icons.Rounded.MeetingRoom,
                        title = tr("لا توجد وحدات مسجلة في هذا العقار", "No Units Added Yet"),
                        subtitle = tr("لا توجد وحدات مسجلة بعد لعرض المخطط المعماري وتفاصيل الإشغال.", "No units are added yet to display the building matrix and occupancy details.")
                    )
                }
            } else {
                val floorRangeText = FloorMatrixHelper.floorDisplayRange(floorGroups.map { it.key }, lang)
                val expandAllByDefault = floorGroups.size <= 4 && displayableUnits.size <= 16
                val activeFilterForMatching = if (viewingHoldFilterOnly) null else statusFilter

                fun isFloorExpanded(floorName: String, unitsInFloor: List<UnitEntity>): Boolean {
                    floorExpandOverrides[floorName]?.let { return it }
                    if (viewingHoldFilterOnly) {
                        return unitsInFloor.any { unitMatrixContexts[it.id]?.hasScheduledViewingLead == true }
                    }
                    if (activeFilterForMatching != null) {
                        return unitsInFloor.any { it.statusEnum == activeFilterForMatching }
                    }
                    return expandAllByDefault || floorName == floorGroups.firstOrNull()?.key
                }

                val allExpandedNow = floorGroups.isNotEmpty() && floorGroups.all { (fName, uList) ->
                    isFloorExpanded(fName, uList)
                }

                val distinctFloorSizes = floorGroups.map { it.value.size }.distinct()
                val distributionMetricValue = if (distinctFloorSizes.size == 1 && distinctFloorSizes.first() > 0) {
                    Formatters.formatCount(distinctFloorSizes.first())
                } else {
                    Formatters.formatCount(filteredUnits.size)
                }
                val distributionMetricLabel = if (distinctFloorSizes.size == 1 && distinctFloorSizes.first() > 0) {
                    if (isEn) "Units / Floor" else "وحدة / دور"
                } else {
                    if (isEn) "Total Units" else "إجمالي الوحدات"
                }

                val compactElevation = visualizerMode == PropertyVisualizerMode.ELEVATION &&
                    floorGroups.size <= 4 &&
                    displayableUnits.size <= 16

                if (compactElevation) {
                    item(key = "property_detail_matrix_compact") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ArchitecturalMatrixHeaderCard(
                                visualizerMode = visualizerMode,
                                isMatrixSortAscending = isMatrixSortAscending,
                                onToggleSort = { isMatrixSortAscending = !isMatrixSortAscending },
                                floorRangeText = floorRangeText,
                                floorCount = floorGroups.size,
                                showExpandAll = floorGroups.size > 1,
                                allExpandedNow = allExpandedNow,
                                onToggleExpandAll = {
                                    val targetExpanded = !allExpandedNow
                                    updateFloorExpandOverrides(
                                        floorGroups.associate { it.key to targetExpanded }
                                    )
                                },
                                distributionMetricValue = distributionMetricValue,
                                distributionMetricLabel = distributionMetricLabel,
                                colors = colors,
                                isEn = isEn
                            )
                            floorGroups.forEach { (floorName, unitsInFloor) ->
                                val matchingOnFloor = when {
                                    viewingHoldFilterOnly -> unitsInFloor.filter { unitMatrixContexts[it.id]?.hasScheduledViewingLead == true }
                                    statusFilter != null -> unitsInFloor.filter { it.statusEnum == statusFilter }
                                    else -> unitsInFloor
                                }
                                val expanded = isFloorExpanded(floorName, unitsInFloor)
                                ArchitecturalFloorStripCard(
                                    floorName = floorName,
                                    unitsInFloor = unitsInFloor,
                                    displayUnits = matchingOnFloor,
                                    contexts = unitMatrixContexts,
                                    isExpanded = expanded,
                                    onToggleExpand = {
                                        val next = floorExpandOverrides.toMutableMap()
                                        next[floorName] = !expanded
                                        updateFloorExpandOverrides(next)
                                    },
                                    selectedUnitId = inspectedUnit?.id,
                                    activeStatusFilter = statusFilter,
                                    onSelectUnit = { unit ->
                                        selectedUnitId = unit.id
                                        isQuickBarVisible = true
                                    },
                                    onLongClickUnit = { unit -> onOpenUnitDetail(unit) },
                                    colors = colors,
                                    lang = lang,
                                    accentColor = colors.primary,
                                    onAccentColor = colors.onPrimary,
                                    overdueTenantIds = overdueTenantIds
                                )
                            }
                        }
                    }
                } else {
                    item(key = "property_detail_matrix_header") {
                        ArchitecturalMatrixHeaderCard(
                            visualizerMode = visualizerMode,
                            isMatrixSortAscending = isMatrixSortAscending,
                            onToggleSort = { isMatrixSortAscending = !isMatrixSortAscending },
                            floorRangeText = floorRangeText,
                            floorCount = floorGroups.size,
                            showExpandAll = visualizerMode == PropertyVisualizerMode.ELEVATION && floorGroups.size > 1,
                            allExpandedNow = allExpandedNow,
                            onToggleExpandAll = {
                                val targetExpanded = !allExpandedNow
                                updateFloorExpandOverrides(
                                    floorGroups.associate { it.key to targetExpanded }
                                )
                            },
                            distributionMetricValue = distributionMetricValue,
                            distributionMetricLabel = distributionMetricLabel,
                            colors = colors,
                            isEn = isEn
                        )
                    }
                }

                when (visualizerMode) {
                    PropertyVisualizerMode.ELEVATION -> {
                        if (!compactElevation) {
                            items(
                                items = floorGroups,
                                key = { "elev_floor_${it.key}" }
                            ) { (floorName, unitsInFloor) ->
                                val matchingOnFloor = when {
                                    viewingHoldFilterOnly -> unitsInFloor.filter { unitMatrixContexts[it.id]?.hasScheduledViewingLead == true }
                                    statusFilter != null -> unitsInFloor.filter { it.statusEnum == statusFilter }
                                    else -> unitsInFloor
                                }
                                val expanded = isFloorExpanded(floorName, unitsInFloor)
                                ArchitecturalFloorStripCard(
                                    floorName = floorName,
                                    unitsInFloor = unitsInFloor,
                                    displayUnits = matchingOnFloor,
                                    contexts = unitMatrixContexts,
                                    isExpanded = expanded,
                                    onToggleExpand = {
                                        val next = floorExpandOverrides.toMutableMap()
                                        next[floorName] = !expanded
                                        updateFloorExpandOverrides(next)
                                    },
                                    selectedUnitId = inspectedUnit?.id,
                                    activeStatusFilter = statusFilter,
                                    onSelectUnit = { unit ->
                                        selectedUnitId = unit.id
                                        isQuickBarVisible = true
                                    },
                                    onLongClickUnit = { unit -> onOpenUnitDetail(unit) },
                                    colors = colors,
                                    lang = lang,
                                    accentColor = colors.primary,
                                    onAccentColor = colors.onPrimary,
                                    overdueTenantIds = overdueTenantIds
                                )
                            }
                        }
                    }

                    PropertyVisualizerMode.FLOOR_PLAN -> {
                        item(key = "matrix_floor_plan_body") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = matrixTokens.surfaceCard,
                                border = BorderStroke(1.dp, matrixTokens.cardBorder),
                                shadowElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(floorStripScrollState)
                                            .testTag("floor_plan_strip"),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        floorGroups.forEach { (floorName, unitsInFloor) ->
                                            val isFloorSelected = selectedFloor == floorName
                                            val occ = unitsInFloor.count { it.statusEnum == UnitStatus.OCCUPIED }
                                            val tabInteraction = remember(floorName) { MutableInteractionSource() }
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isFloorSelected) matrixTokens.emeraldDeep else matrixTokens.surfaceContainer,
                                                border = BorderStroke(
                                                    width = 1.dp,
                                                    color = if (isFloorSelected) matrixTokens.emeraldDeep else matrixTokens.surfaceContainerBorder
                                                ),
                                                modifier = Modifier
                                                    .matrixBouncePress(tabInteraction, pressedScale = 0.95f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable(
                                                        interactionSource = tabInteraction,
                                                        indication = null,
                                                        onClick = { selectedFloor = floorName }
                                                    )
                                                    .testTag("floor_plan_tab_${floorName}")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = formatFloorDisplay(floorName, lang),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isFloorSelected) matrixTokens.onEmeraldDeep else matrixTokens.textStrong
                                                    )
                                                    Text(
                                                        text = if (isEn) "$occ/${unitsInFloor.size} Occ." else "$occ/${unitsInFloor.size} مؤجرة",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isFloorSelected) matrixTokens.emeraldSoftLabel else matrixTokens.textMuted
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    AnimatedContent(
                                        targetState = selectedFloor,
                                        transitionSpec = {
                                            (slideInHorizontally(tween(240, easing = MatrixPhysicsEasing)) { it / 6 } +
                                                fadeIn(tween(240, easing = MatrixPhysicsEasing))) togetherWith
                                                (slideOutHorizontally(tween(180, easing = MatrixPhysicsEasing)) { -it / 6 } +
                                                    fadeOut(tween(160, easing = MatrixPhysicsEasing)))
                                        },
                                        label = "floor_plan_units_transition"
                                    ) { activeFloorKey ->
                                        val rawCurrentFloorUnits = floorGroups.find { it.key == activeFloorKey }?.value.orEmpty()
                                        val currentFloorUnits = when {
                                            viewingHoldFilterOnly -> rawCurrentFloorUnits.filter { unitMatrixContexts[it.id]?.hasScheduledViewingLead == true }
                                            statusFilter != null -> rawCurrentFloorUnits.filter { it.statusEnum == statusFilter }
                                            else -> rawCurrentFloorUnits
                                        }

                                        if (currentFloorUnits.isEmpty()) {
                                            Text(
                                                tr("لا توجد وحدات مطابقة في هذا الدور.", "No matching units on this floor."),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = matrixTokens.textMuted,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            )
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                currentFloorUnits.chunked(2).forEach { pair ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        pair.forEach { unit ->
                                                            val ctx = unitMatrixContexts[unit.id]
                                                            val isOverdueUnit = overdueTenantIds.isNotEmpty() &&
                                                                ctx?.activeTenants?.any { it.id in overdueTenantIds } == true
                                                            ArchitecturalMatrixUnitTile(
                                                                unit = unit,
                                                                context = ctx,
                                                                isSelected = inspectedUnit?.id == unit.id,
                                                                isOverdue = isOverdueUnit,
                                                                dimmed = false,
                                                                onClick = {
                                                                    selectedUnitId = unit.id
                                                                    isQuickBarVisible = true
                                                                },
                                                                onLongClick = { onOpenUnitDetail(unit) },
                                                                colors = colors,
                                                                lang = lang,
                                                                showRentAmount = true,
                                                                showStatusBadge = true,
                                                                currency = currency,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                        }
                                                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    PropertyVisualizerMode.SMART_GRID -> {
                        if (filteredUnits.isEmpty()) {
                            item(key = "matrix_smart_grid_empty") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = matrixTokens.surfaceCard,
                                    border = BorderStroke(1.dp, matrixTokens.cardBorder),
                                    shadowElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (isEn) "No units match the current filter." else "لا توجد وحدات مطابقة للتصفية الحالية.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = matrixTokens.textMuted,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            val smartGridFloors = floorGroups.mapNotNull { (floorName, unitsOnFloor) ->
                                val visibleOnFloor = when {
                                    viewingHoldFilterOnly -> unitsOnFloor.filter { unitMatrixContexts[it.id]?.hasScheduledViewingLead == true }
                                    statusFilter != null -> unitsOnFloor.filter { it.statusEnum == statusFilter }
                                    else -> unitsOnFloor
                                }
                                if (visibleOnFloor.isEmpty()) null else floorName to visibleOnFloor
                            }
                            items(
                                items = smartGridFloors,
                                key = { "smart_grid_floor_${it.first}" }
                            ) { (floorName, visibleOnFloor) ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = matrixTokens.surfaceCard,
                                    border = BorderStroke(1.dp, matrixTokens.cardBorder),
                                    shadowElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp)
                                    ) {
                                        val gridCols = when {
                                            maxWidth >= 680.dp -> 5
                                            maxWidth >= 500.dp -> 4
                                            else -> 3
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = matrixTokens.expandedCapsuleTop,
                                                    border = BorderStroke(1.dp, matrixTokens.expandedCapsuleBorder),
                                                    modifier = Modifier.weight(1f, fill = false)
                                                ) {
                                                    Text(
                                                        text = "${formatFloorDisplay(floorName, lang)} • ${Formatters.formatCount(visibleOnFloor.size)}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = matrixTokens.expandedCapsuleTitle,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                FloorStatusDotsPill(
                                                    unitsInFloor = visibleOnFloor,
                                                    contexts = unitMatrixContexts,
                                                    colors = colors
                                                )
                                            }
                                            visibleOnFloor.chunked(gridCols).forEach { rowUnits ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    rowUnits.forEach { unit ->
                                                        val ctx = unitMatrixContexts[unit.id]
                                                        val isOverdueUnit = overdueTenantIds.isNotEmpty() &&
                                                            ctx?.activeTenants?.any { it.id in overdueTenantIds } == true
                                                        ArchitecturalMatrixUnitTile(
                                                            unit = unit,
                                                            context = ctx,
                                                            isSelected = inspectedUnit?.id == unit.id,
                                                            isOverdue = isOverdueUnit,
                                                            dimmed = false,
                                                            onClick = {
                                                                selectedUnitId = unit.id
                                                                isQuickBarVisible = true
                                                            },
                                                            onLongClick = { onOpenUnitDetail(unit) },
                                                            colors = colors,
                                                            lang = lang,
                                                            showRentAmount = true,
                                                            showStatusBadge = true,
                                                            currency = currency,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    repeat((gridCols - rowUnits.size).coerceAtLeast(0)) {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Interactive Unit Inspector Card
            if (inspectedUnit != null) {
                item(key = "unit_inspector_${inspectedUnit.id}") {
                    val activeTenant = activeTenantByUnitId[inspectedUnit.id]
                    val unitExpenses = expensesByUnitId[inspectedUnit.id].orEmpty()
                    val tenantPayments = activeTenant?.let { paymentsByTenantId[it.id].orEmpty() }.orEmpty()
                    UnitInspectorCard(
                        unit = inspectedUnit,
                        unitContext = inspectedContext,
                        propertyName = property.name,
                        activeTenant = activeTenant,
                        unitExpenses = unitExpenses,
                        tenantPayments = tenantPayments,
                        currency = currency,
                        officeName = officeName,
                        colors = colors,
                        lang = lang,
                        iconOnlyActions = true,
                        onOpenUnitDetail = { onOpenUnitDetail(inspectedUnit) },
                        onOpenTenantDetail = { activeTenant?.let(onOpenTenantDetail) },
                        onAssignTenant = { onAssignTenantToUnit(inspectedUnit) },
                        onNewReceipt = { activeTenant?.let(onAddPaymentForTenant) },
                        onLogMaintenance = { onAddExpenseForUnit(inspectedUnit) }
                    )
                }

                val linkedPersons = inspectedContext?.linkedPersons.orEmpty()
                val activeTenantForLinked = activeTenantByUnitId[inspectedUnit.id]
                if (linkedPersons.isNotEmpty() && (linkedPersons.size > 1 || activeTenantForLinked == null)) {
                    item(key = "unit_inspector_linked_${inspectedUnit.id}") {
                        UnitInspectorLinkedPersonsCard(
                            unitId = inspectedUnit.id,
                            linkedPersons = linkedPersons,
                            colors = colors,
                            lang = lang,
                            onOpenLinkedTenant = onOpenTenantDetail
                        )
                    }
                }
            }

            // 6. Maintenance & Property Notes Summary
            if (pendingPropertyExpenses.isNotEmpty() || property.notes.isNotBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (pendingPropertyExpenses.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.amberBackground,
                                border = BorderStroke(1.dp, colors.amberBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.surface.copy(alpha = 0.7f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Engineering, contentDescription = null, tint = colors.amberText)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isEn) {
                                                "${Formatters.formatCount(pendingPropertyExpenses.size)} Pending Maintenance Requests"
                                            } else {
                                                "${pendingPropertyExpenses.size} طلبات صيانة قيد التنفيذ"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.amberText
                                        )
                                        Text(
                                            text = if (isEn) {
                                                "Total pending: ${Formatters.formatAmount(pendingExpensesTotal, currency)}"
                                            } else {
                                                "التكلفة المقدرة: ${Formatters.formatAmount(pendingExpensesTotal, currency)}"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        if (property.notes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = tr("ملاحظات العقار", "Property Notes"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.primaryAccent
                                    )
                                    Text(
                                        text = property.notes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "property_bottom_spacer") { Spacer(modifier = Modifier.height(24.dp)) }
        }

        AnimatedVisibility(
            visible = inspectedContext != null && isQuickBarVisible,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 250, easing = MatrixArrowEaseOut),
                initialOffsetY = { fullHeight -> fullHeight + fullHeight / 2 }
            ) + fadeIn(tween(durationMillis = 220, easing = MatrixArrowEaseOut)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 220, easing = MatrixPhysicsEasing),
                targetOffsetY = { fullHeight -> fullHeight + fullHeight / 2 }
            ) + fadeOut(tween(durationMillis = 180, easing = MatrixPhysicsEasing))
        ) {
            inspectedContext?.let { ctx ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(matrixTokens.canvasSurface)
                ) {
                    SelectedUnitQuickBar(
                        context = ctx,
                        colors = colors,
                        lang = lang,
                        onOpenUnitDetail = { onOpenUnitDetail(ctx.unit) },
                        onDismiss = { isQuickBarVisible = false }
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surface,
            title = { Text(tr("حذف العقار", "Delete Property"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Text(
                    if (isEn) "Are you sure you want to delete \"${property.name}\"? All associated units will be deleted."
                    else "هل أنت متأكد من حذف \"${property.name}\"؟ سيتم حذف جميع الوحدات المرتبطة به.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteProperty(property)
                    onBack()
                }) {
                    Text(tr("حذف", "Delete"), color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        )
    }
    }
}

@Composable
private fun PropertyHeroMatrixCard(
    occupancyRate: Float,
    occupancyPctInt: Int,
    occupiedCount: Int,
    leasableCount: Int,
    totalUnitsCount: Int,
    occupiedMonthlyYield: Double,
    totalMonthlyPotential: Double,
    vacantCount: Int,
    maintenanceCount: Int,
    notEligibleCount: Int,
    currency: String,
    activeStatusFilter: UnitStatus?,
    onFilterSelected: (UnitStatus) -> Unit,
    colors: AppPalette,
    isEn: Boolean
) {
    val themeState = LocalThemeController.current.state
    val useDynamic = themeState.useDynamicColor && themeState.supportsDynamicColor
    val heroStart = colors.heroGradientStart
    val heroEnd = lerp(colors.heroGradientEnd, Color.Black, if (colors.isDark) 0.16f else 0.14f)

    val rawAccent = when {
        useDynamic -> if (relativeLuminance(colors.primary) >= relativeLuminance(colors.secondary)) colors.primary else colors.secondary
        themeState.themePreset == AppThemePreset.EMERALD_ESTATE -> Color(0xFF34D399)
        themeState.themePreset == AppThemePreset.ROYAL_NAVY -> Color(0xFF60A5FA)
        themeState.themePreset == AppThemePreset.EXECUTIVE_GOLD -> Color(0xFFFBBF24)
        themeState.themePreset == AppThemePreset.MODERN_PLUM -> Color(0xFFA78BFA)
        else -> colors.primaryAccent
    }
    val heroAccent = ensureMinContrast(
        foreground = if (useDynamic) lerp(rawAccent, Color.White, 0.36f) else rawAccent,
        background = heroEnd,
        minRatio = 4.5,
        preferLight = true
    )
    val heroForeground = ensureMinContrast(
        foreground = colors.onHero,
        background = heroEnd,
        minRatio = 4.5,
        preferLight = true
    )
    val heroSubtleText = lerp(heroAccent, Color.White, 0.52f).copy(alpha = 0.88f)
    val tileContainerColor = lerp(heroEnd, Color.Black, 0.28f).copy(alpha = 0.38f)
    val selectedTileColor = heroAccent.copy(alpha = 0.26f)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, heroAccent.copy(alpha = 0.30f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(heroStart, lerp(heroStart, heroEnd, 0.5f), heroEnd)))
            .testTag("property_hero_matrix_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.size(58.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 6.dp.toPx()
                            drawArc(
                                color = heroForeground.copy(alpha = 0.20f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = heroAccent,
                                startAngle = -90f,
                                sweepAngle = 360f * occupancyRate,
                                useCenter = false,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = if (isEn) "$occupancyPctInt%" else "${Formatters.formatDisplayDigits(occupancyPctInt.toString())}%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = heroForeground
                        )
                    }

                    Column {
                        Text(
                            text = tr("معدل الإشغال الكلي", "Overall Occupancy"),
                            style = MaterialTheme.typography.labelSmall,
                            color = heroSubtleText
                        )
                        Text(
                            text = if (isEn) {
                                "$occupiedCount of $leasableCount units"
                            } else {
                                "$occupiedCount من أصل $leasableCount وحدة"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = heroForeground
                        )
                        if (totalUnitsCount > leasableCount) {
                            Text(
                                text = if (isEn) "Total $totalUnitsCount units" else "إجمالي $totalUnitsCount وحدة",
                                style = MaterialTheme.typography.labelSmall,
                                color = heroSubtleText.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = tr("العائد الشهري المتوقع", "Monthly Rent Yield"),
                        style = MaterialTheme.typography.labelSmall,
                        color = heroSubtleText
                    )
                    Text(
                        text = Formatters.formatAmount(occupiedMonthlyYield, currency),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = heroForeground
                    )
                    Text(
                        text = if (isEn) {
                            "of ${Formatters.formatAmount(totalMonthlyPotential, currency)}"
                        } else {
                            "من أصل ${Formatters.formatAmount(totalMonthlyPotential, currency)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = heroSubtleText.copy(alpha = 0.8f)
                    )
                }
            }

            HorizontalDivider(color = heroForeground.copy(alpha = 0.16f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(UnitStatus.OCCUPIED, occupiedCount, tr("مؤجرة", "Occupied")),
                    Triple(UnitStatus.VACANT, vacantCount, tr("شاغرة", "Vacant")),
                    Triple(UnitStatus.MAINTENANCE, maintenanceCount, tr("صيانة", "Maint.")),
                    Triple(UnitStatus.NOT_ELIGIBLE, notEligibleCount, tr("موقوفة", "Ineligible"))
                ).forEach { (status, count, label) ->
                    val isSelected = activeStatusFilter == status
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) selectedTileColor else tileContainerColor,
                        border = BorderStroke(
                            width = if (isSelected) 1.2.dp else 1.dp,
                            color = if (isSelected) heroAccent else heroForeground.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onFilterSelected(status) }
                            .testTag("property_hero_filter_${status.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = Formatters.formatCount(count),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isSelected) lerp(heroAccent, Color.White, 0.45f) else heroForeground
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = heroSubtleText,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArchitecturalMatrixHeaderCard(
    visualizerMode: PropertyVisualizerMode,
    isMatrixSortAscending: Boolean,
    onToggleSort: () -> Unit,
    floorRangeText: String,
    floorCount: Int,
    showExpandAll: Boolean,
    allExpandedNow: Boolean,
    onToggleExpandAll: () -> Unit,
    distributionMetricValue: String,
    distributionMetricLabel: String,
    colors: AppPalette,
    isEn: Boolean
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val toggleAllInteraction = remember { MutableInteractionSource() }
    val toggleIconRotation by animateFloatAsState(
        targetValue = if (allExpandedNow) 0f else 180f,
        animationSpec = tween(durationMillis = 250, easing = MatrixArrowEaseOut),
        label = "toggle_all_icon_rot"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceCard.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, tokens.cardBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("property_detail_matrix_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSort)
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .testTag("property_detail_matrix_sort_toggle")
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.surfaceContainer,
                    border = BorderStroke(1.dp, tokens.cardBorder),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Architecture,
                            contentDescription = null,
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when (visualizerMode) {
                                PropertyVisualizerMode.ELEVATION -> tr("مصفوفة الواجهة الهندسية", "Architectural Facade Matrix")
                                PropertyVisualizerMode.FLOOR_PLAN -> tr("مسقط الأدوار الهندسي", "2D Architectural Floor Plan")
                                PropertyVisualizerMode.SMART_GRID -> tr("شبكة الوحدات الذكية", "Smart Units Grid")
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.textStrong,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = if (isMatrixSortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = if (isMatrixSortAscending) {
                                tr("ترتيب تصاعدي", "Ascending order")
                            } else {
                                tr("ترتيب تنازلي", "Descending order")
                            },
                            tint = tokens.emeraldContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (floorRangeText.isNotBlank()) {
                        Text(
                            text = if (isEn) {
                                "Range ($floorRangeText) • ${Formatters.formatCount(floorCount)} Floors"
                            } else {
                                "المعتمدة ($floorRangeText)"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showExpandAll) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.surfaceContainer,
                        border = BorderStroke(1.dp, tokens.cardBorder),
                        modifier = Modifier
                            .matrixBouncePress(toggleAllInteraction, pressedScale = 0.95f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = toggleAllInteraction,
                                indication = null,
                                onClick = onToggleExpandAll
                            )
                            .testTag("matrix_expand_collapse_all")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (allExpandedNow) {
                                    tr("طي الأدوار", "Collapse")
                                } else {
                                    tr("توسيع الأدوار", "Expand All")
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.textStrong
                            )
                            Icon(
                                imageVector = Icons.Rounded.UnfoldMore,
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier
                                    .size(14.dp)
                                    .graphicsLayer { rotationZ = toggleIconRotation }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(tokens.cardBorder)
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = distributionMetricValue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = tokens.textStrong
                    )
                    Text(
                        text = distributionMetricLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitInspectorLinkedPersonsCard(
    unitId: Long,
    linkedPersons: List<com.example.ui.components.LinkedUnitPerson>,
    colors: AppPalette,
    lang: String,
    onOpenLinkedTenant: (TenantEntity) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inspector_linked_persons_$unitId")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.People,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = tr("الأشخاص المرتبطون بالوحدة", "Linked Persons (${linkedPersons.size})"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                linkedPersons.forEach { person ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surfaceSubtle,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .then(
                                if (person.tenantEntity != null) {
                                    Modifier.clickable { onOpenLinkedTenant(person.tenantEntity) }
                                } else Modifier
                            )
                    ) {
                        Text(
                            text = "${person.displayName} • ${person.role.localizedLabel(lang)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitInspectorCard(
    unit: UnitEntity,
    unitContext: UnitMatrixContext?,
    propertyName: String,
    activeTenant: TenantEntity?,
    unitExpenses: List<ExpenseEntity>,
    tenantPayments: List<com.example.data.local.PaymentEntity>,
    currency: String,
    officeName: String,
    colors: AppPalette,
    lang: String,
    iconOnlyActions: Boolean = true,
    onOpenUnitDetail: () -> Unit,
    onOpenTenantDetail: () -> Unit,
    onAssignTenant: () -> Unit,
    onNewReceipt: () -> Unit,
    onLogMaintenance: () -> Unit
) {
    val isEn = lang == "en"
    val context = LocalContext.current
    val overdueCount = tenantPayments.count { it.statusEnum == PaymentStatus.OVERDUE }
    val pendingExpenseCount = unitExpenses.count { it.statusEnum == ExpenseStatus.PENDING }
    val effectiveRent = activeTenant?.rentAmount ?: unit.rentAmount
    val usageLabel = unitContext?.usageKind?.label(lang)

    val (pillBg, pillText, pillBorder) = when {
        unitContext?.hasScheduledViewingLead == true -> Triple(colors.secondaryAccent.copy(alpha = 0.14f), colors.secondaryAccent, colors.secondaryAccent.copy(alpha = 0.35f))
        unit.statusEnum == UnitStatus.OCCUPIED -> Triple(colors.successBg, colors.successText, colors.successBorder)
        unit.statusEnum == UnitStatus.VACANT -> Triple(colors.amberBackground, colors.amberText, colors.amberBorder)
        unit.statusEnum == UnitStatus.MAINTENANCE -> Triple(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.4f))
        else -> Triple(colors.surfaceSubtle, colors.textMuted, colors.border)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("unit_inspector_card_${unit.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pillBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatUnitDisplayNumber(unit.unitNumber, lang),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = pillText,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isEn) "Unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}" else "وحدة ${unit.unitNumber}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            StatusPill(
                                text = if (unitContext?.hasScheduledViewingLead == true) tr("محجوزة / معاينة", "Viewing Hold") else unit.statusEnum.localizedLabel(lang),
                                containerColor = pillBg,
                                contentColor = pillText,
                                borderColor = pillBorder
                            )
                        }
                        Text(
                            text = listOfNotNull(
                                usageLabel,
                                formatFloorDisplay(unit.floor, lang),
                                unit.rentBasisEnum.localizedLabel(lang)
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }

                IconButton(
                    onClick = onOpenUnitDetail,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("inspector_open_unit_${unit.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = tr("ملف الوحدة الكامل", "Open Unit Profile"),
                        tint = colors.primaryAccent
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceSubtle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (activeTenant != null) {
                            Text(
                                text = tr("المستأجر الحالي", "Current Tenant"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenTenantDetail)
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = activeTenant.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (activeTenant.primaryPhone.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Phone,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = activeTenant.primaryPhone,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = when (unit.statusEnum) {
                                    UnitStatus.VACANT -> tr("الوحدة جاهزة للتأجير", "Unit Ready for Lease")
                                    UnitStatus.MAINTENANCE -> tr("أعمال الصيانة", "Maintenance Status")
                                    UnitStatus.NOT_ELIGIBLE -> tr("وحدة موقوفة / مستبعدة", "Excluded Unit")
                                    UnitStatus.OCCUPIED -> tr("بدون عقد نشط", "No Active Lease")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (pendingExpenseCount > 0) {
                                    if (isEn) "$pendingExpenseCount open maintenance records" else "$pendingExpenseCount طلب صيانة مفتوح"
                                } else {
                                    unit.notes.ifBlank { tr("اضغط على ملف الوحدة لعرض كافة السجلات", "Open unit profile for full records") }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = tr("القيمة الإيجارية", "Rent"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        Text(
                            text = Formatters.formatAmount(effectiveRent, currency),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.primaryAccent
                        )
                        if (activeTenant != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (overdueCount > 0) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = if (overdueCount > 0) colors.error else colors.successText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (overdueCount > 0) {
                                        if (isEn) "$overdueCount overdue" else "$overdueCount متأخرة"
                                    } else {
                                        tr("السداد منتظم", "Payments On Track")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (overdueCount > 0) colors.error else colors.successText
                                )
                            }
                        }
                    }
                }
            }


            if (activeTenant != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceSubtle.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(15.dp))
                            Text(
                                text = if (activeTenant.ejarContractNumber.isNotBlank()) {
                                    if (isEn) "Ejar: ${activeTenant.ejarContractNumber}" else "عقد إيجار: ${activeTenant.ejarContractNumber}"
                                } else {
                                    tr("دورة السداد: ${activeTenant.cycleEnum.arabicLabel}", "Cycle: ${activeTenant.cycleEnum.localizedLabel(lang)}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = if (isEn) "Ends ${Formatters.formatDate(activeTenant.leaseEndMillis)}" else "ينتهي ${Formatters.formatDate(activeTenant.leaseEndMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            val shareVacantUnit: () -> Unit = {
                ReportExporter.shareTextToWhatsApp(
                    context = context,
                    message = if (isEn) {
                        "Unit ${unit.unitNumber} ($propertyName - ${formatFloorDisplay(unit.floor, lang)}) available for rent at ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.localizedLabel(lang)}) — ${officeName.ifBlank { "Aqar Plus" }}"
                    } else {
                        "وحدة رقم ${unit.unitNumber} ($propertyName - الدور ${unit.floor}) متاحة للإيجار بقيمة ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel}) — ${officeName.ifBlank { "Aqar Plus" }}"
                    }
                )
            }

            if (iconOnlyActions) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        activeTenant != null -> {
                            InspectorIconActionButton(
                                icon = Icons.Rounded.ReceiptLong,
                                contentDescription = tr("سند قبض جديد", "New Receipt"),
                                tint = colors.onPrimary,
                                containerColor = colors.primary,
                                borderColor = colors.primary,
                                testTag = "inspector_icon_receipt_${unit.id}",
                                onClick = onNewReceipt,
                                modifier = Modifier.weight(1f)
                            )
                            InspectorIconActionButton(
                                icon = Icons.Rounded.Person,
                                contentDescription = tr("المستأجر", "Tenant"),
                                tint = colors.primaryAccent,
                                containerColor = colors.surfaceSubtle,
                                borderColor = colors.border,
                                testTag = "inspector_icon_tenant_${unit.id}",
                                onClick = onOpenTenantDetail,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        unit.statusEnum == UnitStatus.VACANT -> {
                            InspectorIconActionButton(
                                icon = Icons.Rounded.HowToReg,
                                contentDescription = tr("تسكين مستأجر", "Assign Tenant"),
                                tint = colors.onPrimary,
                                containerColor = colors.primary,
                                borderColor = colors.primary,
                                testTag = "inspector_icon_assign_${unit.id}",
                                onClick = onAssignTenant,
                                modifier = Modifier.weight(1f)
                            )
                            val shareLabel = tr("مشاركة", "Share")
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceSubtle,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = shareVacantUnit)
                                    .semantics { contentDescription = shareLabel }
                                    .testTag("inspector_icon_share_${unit.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    WhatsAppIcon(contentDescription = null, tint = colors.secondaryAccent, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        else -> {
                            InspectorIconActionButton(
                                icon = Icons.Rounded.Build,
                                contentDescription = tr("تسجيل صيانة", "Log Maint."),
                                tint = colors.onPrimary,
                                containerColor = colors.primary,
                                borderColor = colors.primary,
                                testTag = "inspector_icon_maint_${unit.id}",
                                onClick = onLogMaintenance,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    InspectorIconActionButton(
                        icon = Icons.Rounded.Info,
                        contentDescription = tr("ملف الوحدة", "Unit Profile"),
                        tint = colors.primaryAccent,
                        containerColor = colors.surfaceSubtle,
                        borderColor = colors.primaryAccent,
                        testTag = "inspector_icon_profile_${unit.id}",
                        onClick = onOpenUnitDetail,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when {
                        activeTenant != null -> {
                            Button(
                                onClick = onNewReceipt,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("سند قبض جديد", "New Receipt"), color = colors.onPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenTenantDetail,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("المستأجر", "Tenant"), color = colors.textPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                        unit.statusEnum == UnitStatus.VACANT -> {
                            Button(
                                onClick = onAssignTenant,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Rounded.HowToReg, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("تسكين مستأجر", "Assign Tenant"), color = colors.onPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = shareVacantUnit,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                WhatsAppIcon(contentDescription = null, tint = colors.secondaryAccent, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("مشاركة", "Share"), color = colors.textPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                        else -> {
                            Button(
                                onClick = onLogMaintenance,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Rounded.Build, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("تسجيل صيانة", "Log Maint."), color = colors.onPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenUnitDetail,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        modifier = Modifier.height(46.dp)
                    ) {
                        Text(tr("ملف الوحدة", "Unit Profile"), color = colors.primaryAccent, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color,
    borderColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

internal fun extractFloorSortRank(floor: String): Int =
    FloorMatrixHelper.extractFloorSortRank(floor)

internal fun unitNumberSortRank(unitNumber: String): Int =
    FloorMatrixHelper.unitNumberSortRank(unitNumber)

