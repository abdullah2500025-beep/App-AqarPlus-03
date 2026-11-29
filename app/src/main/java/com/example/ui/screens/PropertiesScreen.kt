package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bathtub
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AcType
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.FormDraftEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitNumberingHelper
import com.example.data.local.UnitNumberingStyle
import com.example.data.local.UnitStatus
import com.example.localization.formatFloorDisplay
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.WhatsAppIcon
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FloorMatrixHelper
import com.example.ui.components.FloorStatusDotsPill
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.StatusPill
import com.example.forms.AttachmentHelper
import com.example.forms.DraftManager
import com.example.forms.DraftUpsertRequest
import com.example.forms.FormEngine
import com.example.forms.FormRenderer
import com.example.forms.FormSwitchTile
import com.example.forms.FormType
import com.example.forms.PropertyFormSchemaFactory
import com.example.forms.SmartSelectableItem
import com.example.forms.SmartSelectionFieldBinding
import com.example.forms.rememberFormDraftAutoSave
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.emeraldSwitchColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppPalette
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.resolvePropertyCardColors
import com.example.utils.Formatters
import com.example.utils.ReportExporter

@Composable
fun PropertiesScreen(
    uiState: MainUiState,
    onAddProperty: () -> Unit,
    onEditProperty: (PropertyEntity) -> Unit = {},
    onDeleteProperty: (PropertyEntity) -> Unit = {},
    onAddUnit: (PropertyEntity) -> Unit,
    onEditUnit: (UnitEntity) -> Unit = {},
    onDeleteUnit: (UnitEntity) -> Unit = {},
    onAssignTenantToUnit: (UnitEntity) -> Unit,
    onOpenUnitDetail: (UnitEntity) -> Unit,
    onOpenTenantDetail: (TenantEntity) -> Unit = {},
    onOpenPropertyDetail: (PropertyEntity) -> Unit = {},
    isRouteActive: Boolean = true,
    resetTick: Int = 0
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    var isGridView by rememberSaveable { mutableStateOf(false) }
    var unitStatusFilter by rememberSaveable { mutableStateOf<UnitStatus?>(null) }
    var expandedPropertyId by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastExpandedPropertyId by remember { mutableStateOf<Long?>(expandedPropertyId) }
    var collapsedUnitGroupIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val listState = rememberLazyListState()
    val gridListState = rememberLazyListState()
    val filterRowScrollState = rememberScrollState()
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive
    var handledResetTick by rememberSaveable { mutableIntStateOf(resetTick) }

    LaunchedEffect(resetTick) {
        if (resetTick != handledResetTick) {
            handledResetTick = resetTick
            isGridView = false
            unitStatusFilter = null
            expandedPropertyId = null
            collapsedUnitGroupIds = emptySet()
            filterRowScrollState.animateScrollTo(0)
            listState.animateScrollToItem(0)
            gridListState.scrollToItem(0)
        }
    }

    LaunchedEffect(uiState.properties) {
        if (expandedPropertyId != null && uiState.properties.none { it.id == expandedPropertyId }) {
            expandedPropertyId = null
        }
    }

    BackHandler(enabled = effectiveRouteActive && expandedPropertyId != null) {
        expandedPropertyId = null
    }

    val unitsByPropertyId = remember(uiState.units) {
        uiState.units.groupBy { it.propertyId }
    }
    val activeTenantByUnitId = remember(uiState.tenants) {
        com.example.data.local.buildActiveTenantByUnitMap(uiState.tenants)
    }
    val expensesByUnitId = remember(uiState.expenses) {
        uiState.expenses.asSequence()
            .filter { it.unitId != null }
            .groupBy { it.unitId!! }
    }
    val overdueTenantIds = remember(uiState.payments) {
        uiState.payments.asSequence()
            .filter { it.statusEnum == PaymentStatus.OVERDUE }
            .mapNotNull { it.tenantId }
            .toSet()
    }

    val filteredProperties = uiState.properties

    LaunchedEffect(expandedPropertyId, filteredProperties) {
        val targetId = expandedPropertyId
        val prevId = lastExpandedPropertyId
        if (targetId != null) {
            val targetIdx = filteredProperties.indexOfFirst { it.id == targetId }
            val prevIdx = prevId?.let { id -> filteredProperties.indexOfFirst { it.id == id } }
            if (targetIdx >= 0) {
                val collapsedAbove = prevIdx != null && prevIdx in 0 until targetIdx
                val isNotFirstVisible = targetIdx < listState.firstVisibleItemIndex
                if (collapsedAbove || isNotFirstVisible) {
                    listState.animateScrollToItem(targetIdx)
                }
            }
        }
        lastExpandedPropertyId = targetId
    }

    val propertiesById = remember(uiState.properties) {
        uiState.properties.associateBy { it.id }
    }
    val filteredAllUnits = remember(
        uiState.units,
        propertiesById,
        unitStatusFilter
    ) {
        uiState.units.filter { unit ->
            val prop = propertiesById[unit.propertyId]
            val hiddenByPropSetting = prop?.hideIneligibleUnits == true &&
                unitStatusFilter != UnitStatus.NOT_ELIGIBLE &&
                unit.statusEnum == UnitStatus.NOT_ELIGIBLE
            !hiddenByPropSetting && (unitStatusFilter == null || unit.statusEnum == unitStatusFilter)
        }
    }

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
    ) {
        // View Mode Toggle (List / Grid) & Unit Status Filters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(filterRowScrollState)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = !isGridView,
                onClick = {
                    isGridView = false
                    expandedPropertyId = null
                },
                label = { Text(tr("عقار", "Properties"), style = MaterialTheme.typography.labelMedium) },
                leadingIcon = {
                    Icon(Icons.Rounded.Apartment, contentDescription = tr("عرض العقارات", "Properties view"), modifier = Modifier.size(16.dp))
                },
                colors = emeraldFilterChipColors(),
                border = emeraldFilterChipBorder(!isGridView),
                modifier = Modifier.testTag("units_view_list")
            )
            FilterChip(
                selected = isGridView,
                onClick = {
                    isGridView = true
                    expandedPropertyId = null
                    collapsedUnitGroupIds = emptySet()
                },
                label = { Text(tr("وحدات", "Units"), style = MaterialTheme.typography.labelMedium) },
                leadingIcon = {
                    Icon(Icons.Rounded.MeetingRoom, contentDescription = tr("عرض الوحدات", "Units view"), modifier = Modifier.size(16.dp))
                },
                colors = emeraldFilterChipColors(),
                border = emeraldFilterChipBorder(isGridView),
                modifier = Modifier.testTag("units_view_grid")
            )
            FilterChip(
                selected = unitStatusFilter == UnitStatus.VACANT,
                onClick = {
                    unitStatusFilter = if (unitStatusFilter == UnitStatus.VACANT) null else UnitStatus.VACANT
                },
                label = { Text(tr("الشاغرة", "Vacant"), style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.amberBackground,
                    selectedLabelColor = colors.amberText,
                    labelColor = colors.textMuted
                ),
                border = emeraldFilterChipBorder(unitStatusFilter == UnitStatus.VACANT),
                modifier = Modifier.testTag("filter_status_vacant")
            )
            FilterChip(
                selected = unitStatusFilter == UnitStatus.OCCUPIED,
                onClick = {
                    unitStatusFilter = if (unitStatusFilter == UnitStatus.OCCUPIED) null else UnitStatus.OCCUPIED
                },
                label = { Text(tr("المؤجرة", "Occupied"), style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.successBg,
                    selectedLabelColor = colors.successText,
                    labelColor = colors.textMuted
                ),
                border = emeraldFilterChipBorder(unitStatusFilter == UnitStatus.OCCUPIED),
                modifier = Modifier.testTag("filter_status_occupied")
            )
            FilterChip(
                selected = unitStatusFilter == UnitStatus.MAINTENANCE,
                onClick = {
                    unitStatusFilter = if (unitStatusFilter == UnitStatus.MAINTENANCE) null else UnitStatus.MAINTENANCE
                },
                label = { Text(tr("صيانة", "Maintenance"), style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.errorContainer,
                    selectedLabelColor = colors.error,
                    labelColor = colors.textMuted
                ),
                border = emeraldFilterChipBorder(unitStatusFilter == UnitStatus.MAINTENANCE),
                modifier = Modifier.testTag("filter_status_maintenance")
            )
            FilterChip(
                selected = unitStatusFilter == UnitStatus.NOT_ELIGIBLE,
                onClick = {
                    unitStatusFilter = if (unitStatusFilter == UnitStatus.NOT_ELIGIBLE) null else UnitStatus.NOT_ELIGIBLE
                },
                label = { Text(tr("غير مؤهلة", "Ineligible"), style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.surfaceSubtle,
                    selectedLabelColor = colors.textPrimary,
                    labelColor = colors.textMuted
                ),
                border = emeraldFilterChipBorder(unitStatusFilter == UnitStatus.NOT_ELIGIBLE),
                modifier = Modifier.testTag("filter_status_not_eligible")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        val bottomClearance = LocalBottomBarClearance.current

        if (filteredProperties.isEmpty()) {
            Box(
                modifier = Modifier.padding(
                    start = 16.dp,
                    top = 16.dp,
                    end = 16.dp,
                    bottom = 16.dp + bottomClearance
                )
            ) {
                EmptyStateCard(
                    icon = Icons.Rounded.Apartment,
                    title = tr("لا توجد عقارات مسجلة", "No Properties Yet"),
                    subtitle = tr("أضف أول عقار أو مبنى ثم أضف الشقق والوحدات التابعة له لمتابعة الإشغال والإيجار.", "Add your first building or property, then add apartments and units to track occupancy and rent."),
                    actionLabel = tr("إضافة عقار جديد", "Add New Property"),
                    onActionClick = onAddProperty
                )
            }
        } else if (isGridView) {
            val groupedPropertyUnits = remember(
                filteredProperties,
                unitsByPropertyId,
                unitStatusFilter
            ) {
                filteredProperties.mapNotNull { prop ->
                    val propUnits = (unitsByPropertyId[prop.id] ?: emptyList())
                        .filter { unit ->
                            val matchesFilter = unitStatusFilter == null || unit.statusEnum == unitStatusFilter
                            val hiddenByPropSetting = prop.hideIneligibleUnits &&
                                unitStatusFilter != UnitStatus.NOT_ELIGIBLE &&
                                unit.statusEnum == UnitStatus.NOT_ELIGIBLE
                            matchesFilter && !hiddenByPropSetting
                        }
                        .sortedWith(
                            compareBy<UnitEntity> { extractFloorSortRank(it.floor) }
                                .thenBy { it.unitNumber }
                        )
                    if (unitStatusFilter != null && propUnits.isEmpty()) {
                        null
                    } else {
                        prop to propUnits
                    }
                }
            }

            LazyColumn(
                state = gridListState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 16.dp + bottomClearance
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isEn) "Units by Property (${Formatters.formatCount(filteredAllUnits.size)})" else "الوحدات حسب العقار (${filteredAllUnits.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        if (filteredProperties.size == 1) {
                            IconButton(
                                onClick = { onAddUnit(filteredProperties.first()) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.primaryAccent.copy(alpha = 0.12f))
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = tr("إضافة وحدة", "Add Unit"),
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                if (groupedPropertyUnits.isEmpty() || (unitStatusFilter != null && filteredAllUnits.isEmpty())) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.MeetingRoom,
                            title = tr("لا توجد وحدات مطابقة", "No Matching Units"),
                            subtitle = tr("جرّب تغيير الفلتر أو إضافة وحدة جديدة داخل أحد العقارات.", "Try changing the filter or adding a unit inside a property."),
                            actionLabel = if (filteredProperties.isNotEmpty()) tr("إضافة وحدة", "Add Unit") else null,
                            onActionClick = filteredProperties.firstOrNull()?.let { p -> { onAddUnit(p) } }
                        )
                    }
                } else {
                    items(
                        items = groupedPropertyUnits,
                        key = { (prop, _) -> "unit_group_${prop.id}" },
                        contentType = { "unit_group" }
                    ) { (property, propUnits) ->
                        val isGroupExpanded = property.id !in collapsedUnitGroupIds
                        val cardColors = resolvePropertyCardColors(property.cardColorEnum, colors)

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardColors.container,
                            border = BorderStroke(1.dp, cardColors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("units_group_${property.id}")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            collapsedUnitGroupIds = if (isGroupExpanded) {
                                                collapsedUnitGroupIds + property.id
                                            } else {
                                                collapsedUnitGroupIds - property.id
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("units_group_header_${property.id}"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        PropertyAvatar(
                                            imagePath = property.imagePath,
                                            accentColor = cardColors.accent,
                                            contentDescription = property.name,
                                            size = 38.dp,
                                            cornerRadius = 10.dp,
                                            propertyType = property.typeEnum
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = property.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isEn) {
                                                    "${Formatters.formatCount(propUnits.size)} units"
                                                } else {
                                                    "${propUnits.size} وحدة"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.textMuted
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        IconButton(
                                            onClick = { onAddUnit(property) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = tr("إضافة وحدة", "Add Unit"),
                                                tint = cardColors.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isGroupExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (isGroupExpanded) {
                                                tr("إغلاق قائمة الوحدات", "Collapse units group")
                                            } else {
                                                tr("فتح قائمة الوحدات", "Expand units group")
                                            },
                                            tint = cardColors.accent
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = isGroupExpanded,
                                    enter = expandVertically(
                                        animationSpec = tween(durationMillis = 180),
                                        expandFrom = Alignment.Top
                                    ) + fadeIn(animationSpec = tween(durationMillis = 150)),
                                    exit = ExitTransition.None
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(cardColors.subtleSurface)
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("units_group_content_${property.id}"),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (propUnits.isEmpty()) {
                                            Text(
                                                text = tr("لا توجد وحدات مضافة بعد لهذا العقار.", "No units added to this property yet."),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textMuted,
                                                modifier = Modifier.padding(4.dp)
                                            )
                                        } else {
                                            propUnits.chunked(2).forEach { pair ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    pair.forEach { unit ->
                                                        val activeTenant = activeTenantByUnitId[unit.id]
                                                        val unitExpenses = expensesByUnitId[unit.id] ?: emptyList()
                                                        UnitGridCard(
                                                            unit = unit,
                                                            propertyName = property.name,
                                                            activeTenant = activeTenant,
                                                            unitExpenses = unitExpenses,
                                                            currency = uiState.settings.currencySymbol,
                                                            officeName = uiState.settings.officeName,
                                                            onClick = {
                                                                onOpenUnitDetail(unit)
                                                            },
                                                            onAssignTenant = { onAssignTenantToUnit(unit) },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    if (pair.size == 1) {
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
        } else {
            val propertySummaries = remember(filteredProperties, unitsByPropertyId, unitStatusFilter) {
                filteredProperties.map { property ->
                    val allPropUnits = unitsByPropertyId[property.id] ?: emptyList()
                    val propUnits = allPropUnits.filter { unit ->
                        val matchesFilter = unitStatusFilter == null || unit.statusEnum == unitStatusFilter
                        val hiddenByPropSetting = property.hideIneligibleUnits &&
                            unitStatusFilter != UnitStatus.NOT_ELIGIBLE &&
                            unit.statusEnum == UnitStatus.NOT_ELIGIBLE
                        matchesFilter && !hiddenByPropSetting
                    }
                    var occupiedCount = 0
                    var vacantCount = 0
                    var maintenanceCount = 0
                    var notEligibleCount = 0
                    allPropUnits.forEach { u ->
                        when (u.statusEnum) {
                            UnitStatus.OCCUPIED -> occupiedCount++
                            UnitStatus.VACANT -> vacantCount++
                            UnitStatus.MAINTENANCE -> maintenanceCount++
                            UnitStatus.NOT_ELIGIBLE -> notEligibleCount++
                        }
                    }
                    val leasableCount = (allPropUnits.size - notEligibleCount).coerceAtLeast(0)
                    val totalUnits = allPropUnits.size
                    val rate = if (leasableCount > 0) {
                        (occupiedCount.toFloat() / leasableCount.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    PropertyCardSummary(
                        property = property,
                        filteredUnits = propUnits,
                        occupiedCount = occupiedCount,
                        vacantCount = vacantCount,
                        maintenanceCount = maintenanceCount,
                        notEligibleCount = notEligibleCount,
                        leasableCount = leasableCount,
                        totalUnitsCount = totalUnits,
                        occupancyRate = rate
                    )
                }
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 16.dp + bottomClearance
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = propertySummaries,
                    key = { it.property.id },
                    contentType = { "property_card" }
                ) { summary ->
                    val property = summary.property
                    val propUnits = summary.filteredUnits
                    val occupiedCount = summary.occupiedCount
                    val vacantCount = summary.vacantCount
                    val maintenanceCount = summary.maintenanceCount
                    val notEligibleCount = summary.notEligibleCount
                    val leasableCount = summary.leasableCount
                    val totalUnits = summary.totalUnitsCount
                    val rate = summary.occupancyRate
                    val isExpanded = expandedPropertyId == property.id

                    PropertyCard(
                        property = property,
                        units = propUnits,
                        activeTenantByUnitId = activeTenantByUnitId,
                        overdueTenantIds = overdueTenantIds,
                        expensesByUnitId = expensesByUnitId,
                        occupiedCount = occupiedCount,
                        vacantCount = vacantCount,
                        maintenanceCount = maintenanceCount,
                        notEligibleCount = notEligibleCount,
                        leasableCount = leasableCount,
                        totalUnitsCount = totalUnits,
                        occupancyRate = rate,
                        hasActiveStatusFilter = unitStatusFilter != null,
                        onClearStatusFilter = { unitStatusFilter = null },
                        currency = uiState.settings.currencySymbol,
                        officeName = uiState.settings.officeName,
                        isExpanded = isExpanded,
                        onOpenPropertyDetail = {
                            onOpenPropertyDetail(property)
                        },
                        onToggleExpand = {
                            expandedPropertyId = if (isExpanded) null else property.id
                        },
                        onAddUnit = { onAddUnit(property) },
                        onAssignTenantToUnit = onAssignTenantToUnit,
                        onOpenUnitDetail = { unit ->
                            onOpenUnitDetail(unit)
                        },
                        onOpenTenantDetail = { tenant ->
                            onOpenTenantDetail(tenant)
                        }
                    )
                }
            }
        }
    }
    }
}

private data class PropertyCardSummary(
    val property: PropertyEntity,
    val filteredUnits: List<UnitEntity>,
    val occupiedCount: Int,
    val vacantCount: Int,
    val maintenanceCount: Int,
    val notEligibleCount: Int,
    val leasableCount: Int,
    val totalUnitsCount: Int,
    val occupancyRate: Float
)

private data class UnitStatusStyle(
    val container: Color,
    val content: Color,
    val border: Color
)

@Composable
private fun unitStatusStyle(status: UnitStatus, colors: AppPalette): UnitStatusStyle = when (status) {
    UnitStatus.OCCUPIED -> UnitStatusStyle(colors.successBg, colors.successText, colors.successBorder)
    UnitStatus.VACANT -> UnitStatusStyle(colors.amberBackground, colors.amberText, colors.amberBorder)
    UnitStatus.MAINTENANCE -> UnitStatusStyle(colors.errorContainer, colors.error, colors.error.copy(alpha = 0.35f))
    UnitStatus.NOT_ELIGIBLE -> UnitStatusStyle(colors.surfaceSubtle, colors.textMuted, colors.border)
}

private enum class InlineUnitsMatrixMode {
    BY_FLOORS,
    VERTICAL
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PropertyCard(
    property: PropertyEntity,
    units: List<UnitEntity>,
    activeTenantByUnitId: Map<Long, TenantEntity>,
    overdueTenantIds: Set<Long>,
    expensesByUnitId: Map<Long, List<ExpenseEntity>>,
    occupiedCount: Int,
    vacantCount: Int,
    maintenanceCount: Int,
    notEligibleCount: Int,
    leasableCount: Int,
    totalUnitsCount: Int,
    occupancyRate: Float,
    hasActiveStatusFilter: Boolean,
    onClearStatusFilter: () -> Unit,
    currency: String,
    officeName: String,
    isExpanded: Boolean,
    onOpenPropertyDetail: () -> Unit,
    onToggleExpand: () -> Unit,
    onAddUnit: () -> Unit,
    onAssignTenantToUnit: (UnitEntity) -> Unit,
    onOpenUnitDetail: (UnitEntity) -> Unit,
    onOpenTenantDetail: (TenantEntity) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val cardColors = resolvePropertyCardColors(property.cardColorEnum, colors)
    var matrixModeName by rememberSaveable(property.id) {
        mutableStateOf(InlineUnitsMatrixMode.BY_FLOORS.name)
    }
    val matrixMode = InlineUnitsMatrixMode.entries.find { it.name == matrixModeName }
        ?: InlineUnitsMatrixMode.BY_FLOORS
    var sortUnitsAscending by rememberSaveable(property.id) {
        mutableStateOf(false)
    }
    var inlineFloorExpandEncoded by rememberSaveable(property.id) { mutableStateOf("") }
    val inlineFloorOverrides = remember(inlineFloorExpandEncoded) {
        if (inlineFloorExpandEncoded.isBlank()) {
            emptyMap()
        } else {
            inlineFloorExpandEncoded.split("||").mapNotNull { entry ->
                val eq = entry.lastIndexOf('=')
                if (eq > 0) entry.substring(0, eq) to (entry.substring(eq + 1) == "1") else null
            }.toMap()
        }
    }
    fun updateInlineFloorOverrides(updated: Map<String, Boolean>) {
        inlineFloorExpandEncoded = updated.entries.joinToString("||") { "${it.key}=${if (it.value) "1" else "0"}" }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardColors.container,
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = if (isExpanded) cardColors.accent.copy(alpha = 0.65f) else cardColors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .testTag("property_card_${property.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = onOpenPropertyDetail,
                        onLongClick = onToggleExpand,
                        onClickLabel = tr("فتح ملف العقار", "Open property profile"),
                        onLongClickLabel = tr("توسيع أو طي مخطط الوحدات", "Toggle units matrix")
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PropertyAvatar(
                            imagePath = property.imagePath,
                            accentColor = cardColors.accent,
                            contentDescription = property.name,
                            size = 46.dp,
                            cornerRadius = 12.dp,
                            testTagPrefix = "property_avatar_${property.id}",
                            propertyType = property.typeEnum
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = property.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = property.location.ifBlank { tr("غير محدد", "Unspecified") },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    StatusPill(
                        text = property.typeEnum.localizedLabel(lang),
                        containerColor = cardColors.accent.copy(alpha = 0.12f),
                        contentColor = cardColors.accent
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isEn) {
                            "Floors: ${Formatters.formatCount(property.floorsCount)}  •  Units: ${Formatters.formatCount(totalUnitsCount)}  •  Leasable: ${Formatters.formatCount(leasableCount)}"
                        } else {
                            "الأدوار: ${property.floorsCount}  •  الوحدات: $totalUnitsCount  •  المؤهلة للتأجير: $leasableCount"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                    Text(
                        text = Formatters.formatPercent((occupancyRate * 100).toDouble()),
                        style = MaterialTheme.typography.labelLarge,
                        color = cardColors.accent
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                val cardPillScrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(cardPillScrollState),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        text = if (isEn) "Occupied: ${Formatters.formatCount(occupiedCount)}" else "مؤجرة: $occupiedCount",
                        containerColor = colors.successBg,
                        contentColor = colors.successText,
                        borderColor = colors.successBorder
                    )
                    StatusPill(
                        text = if (isEn) "Vacant: ${Formatters.formatCount(vacantCount)}" else "شاغرة: $vacantCount",
                        containerColor = colors.amberBackground,
                        contentColor = colors.amberText,
                        borderColor = colors.amberBorder
                    )
                    if (maintenanceCount > 0) {
                        StatusPill(
                            text = if (isEn) "Maint: ${Formatters.formatCount(maintenanceCount)}" else "صيانة: $maintenanceCount",
                            containerColor = colors.errorContainer,
                            contentColor = colors.error
                        )
                    }
                    if (notEligibleCount > 0 && (!property.hideIneligibleUnits || hasActiveStatusFilter)) {
                        StatusPill(
                            text = if (isEn) "Ineligible: ${Formatters.formatCount(notEligibleCount)}" else "غير مؤهلة: $notEligibleCount",
                            containerColor = colors.surfaceSubtle,
                            contentColor = colors.textMuted,
                            borderColor = colors.border
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { occupancyRate },
                        modifier = Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = cardColors.accent,
                        trackColor = colors.progressTrack,
                        strokeCap = StrokeCap.Round
                    )
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("property_toggle_${property.id}")
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) {
                                tr("طي مخطط الوحدات", "Collapse units matrix")
                            } else {
                                tr("توسيع مخطط الوحدات", "Expand units matrix")
                            },
                            tint = cardColors.accent
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(
                    animationSpec = tween(durationMillis = 180),
                    expandFrom = Alignment.Top
                ) + fadeIn(animationSpec = tween(durationMillis = 150)),
                exit = ExitTransition.None
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cardColors.subtleSurface)
                        .padding(14.dp)
                        .testTag("property_details_${property.id}"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (property.notes.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, cardColors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isEn) "Notes: ${property.notes}" else "ملاحظات: ${property.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { sortUnitsAscending = !sortUnitsAscending }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("inline_matrix_sort_toggle_${property.id}")
                        ) {
                            Text(
                                text = if (isEn) "Units Matrix (${Formatters.formatCount(units.size)})" else "مخطط الوحدات (${units.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Icon(
                                imageVector = if (sortUnitsAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                contentDescription = if (sortUnitsAscending) {
                                    tr("ترتيب تصاعدي", "Ascending order")
                                } else {
                                    tr("ترتيب تنازلي", "Descending order")
                                },
                                tint = cardColors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = onAddUnit,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("add_unit_btn_${property.id}")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("إضافة وحدة", "Add Unit"), style = MaterialTheme.typography.labelLarge, color = colors.primaryAccent)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = matrixMode == InlineUnitsMatrixMode.BY_FLOORS,
                            onClick = { matrixModeName = InlineUnitsMatrixMode.BY_FLOORS.name },
                            label = { Text(tr("حسب الأدوار", "By Floors"), style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(matrixMode == InlineUnitsMatrixMode.BY_FLOORS),
                            modifier = Modifier.testTag("matrix_view_floors_${property.id}")
                        )
                        FilterChip(
                            selected = matrixMode == InlineUnitsMatrixMode.VERTICAL,
                            onClick = { matrixModeName = InlineUnitsMatrixMode.VERTICAL.name },
                            label = { Text(tr("عمودي", "Vertical"), style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(Icons.Rounded.ViewAgenda, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(matrixMode == InlineUnitsMatrixMode.VERTICAL),
                            modifier = Modifier.testTag("matrix_view_vertical_${property.id}")
                        )
                    }

                    if (units.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (hasActiveStatusFilter && totalUnitsCount > 0) {
                                        tr("لا توجد وحدات مطابقة للتصفية الحالية داخل هذا العقار.", "No units match the current filter in this property.")
                                    } else {
                                        tr("لا توجد وحدات مضافة بعد لهذا العقار. اضغط على \"إضافة وحدة\" لبدء التسجيل.", "No units added to this property yet. Tap \"Add Unit\" to get started.")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted
                                )
                                if (hasActiveStatusFilter && totalUnitsCount > 0) {
                                    TextButton(
                                        onClick = onClearStatusFilter,
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(tr("إظهار جميع الوحدات", "Show All Units"), color = colors.primaryAccent)
                                    }
                                }
                            }
                        }
                    } else if (matrixMode == InlineUnitsMatrixMode.BY_FLOORS) {
                        val floorGroups = remember(units, sortUnitsAscending) {
                            val grouped = units.groupBy { it.floor.ifBlank { "1" } }.entries
                            if (sortUnitsAscending) {
                                grouped.sortedBy { extractFloorSortRank(it.key) }
                            } else {
                                grouped.sortedByDescending { extractFloorSortRank(it.key) }
                            }
                        }
                        val expandAllInlineByDefault = hasActiveStatusFilter || (floorGroups.size <= 4 && units.size <= 16)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, cardColors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .padding(10.dp)
                                    .testTag("inline_matrix_floors_${property.id}"),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                floorGroups.forEach { (floorLabel, floorUnits) ->
                                    val orderedFloorUnits = remember(floorUnits, sortUnitsAscending) {
                                        if (sortUnitsAscending) {
                                            floorUnits.sortedWith(compareBy<UnitEntity> { unitNumberSortRank(it.unitNumber) }.thenBy { it.unitNumber })
                                        } else {
                                            floorUnits.sortedWith(compareByDescending<UnitEntity> { unitNumberSortRank(it.unitNumber) }.thenByDescending { it.unitNumber })
                                        }
                                    }
                                    val isFloorOpen = inlineFloorOverrides[floorLabel]
                                        ?: (expandAllInlineByDefault || floorLabel == floorGroups.firstOrNull()?.key)

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isFloorOpen) colors.primary.copy(alpha = 0.35f) else colors.border
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        val next = inlineFloorOverrides.toMutableMap()
                                                        next[floorLabel] = !isFloorOpen
                                                        updateInlineFloorOverrides(next)
                                                    }
                                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                                    .testTag("inline_floor_toggle_${property.id}_${floorLabel}"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (isFloorOpen) colors.primary else colors.surfaceSubtle,
                                                    border = if (isFloorOpen) null else BorderStroke(1.dp, colors.border)
                                                ) {
                                                    Text(
                                                        text = "${FloorMatrixHelper.floorBadgeShortLabel(floorLabel, lang)} (${Formatters.formatCount(orderedFloorUnits.size)})",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = if (isFloorOpen) colors.onPrimary else colors.primaryAccent,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                                Text(
                                                    text = formatFloorDisplay(floorLabel, lang),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                FloorStatusDotsPill(
                                                    unitsInFloor = orderedFloorUnits,
                                                    contexts = emptyMap(),
                                                    colors = colors
                                                )
                                                Icon(
                                                    imageVector = if (isFloorOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                    contentDescription = if (isFloorOpen) tr("طي الدور", "Collapse floor") else tr("توسيع الدور", "Expand floor"),
                                                    tint = colors.primaryAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }

                                            AnimatedVisibility(
                                                visible = isFloorOpen,
                                                enter = expandVertically() + fadeIn(),
                                                exit = shrinkVertically() + fadeOut()
                                            ) {
                                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                                    val cols = when {
                                                        maxWidth >= 520.dp -> 5
                                                        maxWidth >= 300.dp -> 4
                                                        else -> 3
                                                    }
                                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        orderedFloorUnits.chunked(cols).forEach { rowUnits ->
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                rowUnits.forEach { unit ->
                                                                    val activeTenant = activeTenantByUnitId[unit.id]
                                                                    val hasOverdue = activeTenant != null && activeTenant.id in overdueTenantIds
                                                                    InlineFloorMatrixUnitTile(
                                                                        unit = unit,
                                                                        tenant = activeTenant,
                                                                        hasOverduePayment = hasOverdue,
                                                                        colors = colors,
                                                                        lang = lang,
                                                                        onClick = { onOpenUnitDetail(unit) },
                                                                        onLongClick = if (activeTenant != null) {
                                                                            { onOpenTenantDetail(activeTenant) }
                                                                        } else null,
                                                                        modifier = Modifier.weight(1f)
                                                                    )
                                                                }
                                                                repeat((cols - rowUnits.size).coerceAtLeast(0)) {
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
                    } else {
                        val orderedUnits = remember(units, sortUnitsAscending) {
                            if (sortUnitsAscending) {
                                units.sortedWith(
                                    compareBy<UnitEntity> { extractFloorSortRank(it.floor) }
                                        .thenBy { unitNumberSortRank(it.unitNumber) }
                                        .thenBy { it.unitNumber }
                                )
                            } else {
                                units.sortedWith(
                                    compareByDescending<UnitEntity> { extractFloorSortRank(it.floor) }
                                        .thenByDescending { unitNumberSortRank(it.unitNumber) }
                                        .thenByDescending { it.unitNumber }
                                )
                            }
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("matrix_vertical_list_${property.id}")
                        ) {
                            orderedUnits.forEach { unit ->
                                val activeTenant = activeTenantByUnitId[unit.id]
                                val unitExpenses = expensesByUnitId[unit.id] ?: emptyList()
                                UnitListItemCard(
                                    unit = unit,
                                    propertyName = property.name,
                                    activeTenant = activeTenant,
                                    unitExpenses = unitExpenses,
                                    currency = currency,
                                    officeName = officeName,
                                    onOpenDetail = { onOpenUnitDetail(unit) },
                                    onAssignTenantToUnit = { onAssignTenantToUnit(unit) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InlineFloorMatrixUnitTile(
    unit: UnitEntity,
    tenant: TenantEntity?,
    hasOverduePayment: Boolean,
    colors: AppPalette,
    lang: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isEn = lang == "en"
    val statusColor = when {
        hasOverduePayment -> colors.error
        unit.statusEnum == UnitStatus.OCCUPIED -> colors.successText
        unit.statusEnum == UnitStatus.VACANT -> colors.primaryAccent
        unit.statusEnum == UnitStatus.MAINTENANCE -> colors.tertiary
        else -> colors.textMuted
    }
    val tileBg = when (unit.statusEnum) {
        UnitStatus.OCCUPIED -> colors.surfaceSubtle
        UnitStatus.VACANT -> colors.surface
        UnitStatus.MAINTENANCE -> colors.amberBackground
        UnitStatus.NOT_ELIGIBLE -> colors.surfaceSubtle.copy(alpha = 0.72f)
    }
    val tileBorder = when {
        hasOverduePayment -> colors.error.copy(alpha = 0.55f)
        unit.statusEnum == UnitStatus.VACANT -> colors.primaryAccent.copy(alpha = 0.25f)
        unit.statusEnum == UnitStatus.MAINTENANCE -> colors.amberBorder.copy(alpha = 0.65f)
        else -> colors.border
    }
    val centerIcon = FloorMatrixHelper.unitStatusIcon(unit.statusEnum)
    val bottomText = when {
        tenant != null -> compactTenantDisplayName(tenant.fullName)
        else -> unit.statusEnum.localizedLabel(lang)
    }
    val unitNumDisplay = formatUnitDisplayNumber(unit.unitNumber, lang)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tileBg,
        border = BorderStroke(1.dp, tileBorder),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics {
                contentDescription = if (isEn) {
                    "Unit $unitNumDisplay - $bottomText"
                } else {
                    "وحدة $unitNumDisplay - $bottomText"
                }
            }
            .testTag("unit_card_${unit.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = unitNumDisplay,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = when (unit.statusEnum) {
                        UnitStatus.MAINTENANCE -> colors.amberText
                        UnitStatus.NOT_ELIGIBLE, UnitStatus.VACANT -> colors.textMuted
                        UnitStatus.OCCUPIED -> colors.textPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unit.statusEnum == UnitStatus.VACANT) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .border(1.4.dp, colors.primaryAccent, CircleShape)
                            .testTag("unit_status_dot_${unit.id}")
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                            .testTag(if (hasOverduePayment) "unit_overdue_dot_${unit.id}" else "unit_status_dot_${unit.id}")
                    )
                }
            }

            Icon(
                imageVector = centerIcon,
                contentDescription = null,
                tint = when (unit.statusEnum) {
                    UnitStatus.OCCUPIED -> colors.textPrimary.copy(alpha = 0.78f)
                    UnitStatus.VACANT -> colors.primaryAccent
                    UnitStatus.MAINTENANCE -> colors.tertiary
                    UnitStatus.NOT_ELIGIBLE -> colors.textMuted
                },
                modifier = Modifier.size(20.dp)
            )

            Text(
                text = bottomText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (unit.statusEnum == UnitStatus.VACANT || unit.statusEnum == UnitStatus.MAINTENANCE) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Medium
                },
                color = when (unit.statusEnum) {
                    UnitStatus.VACANT -> colors.primaryAccent
                    UnitStatus.MAINTENANCE -> colors.amberText
                    else -> colors.textMuted
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun compactTenantDisplayName(fullName: String): String =
    FloorMatrixHelper.compactPersonName(fullName)

@Composable
private fun UnitListItemCard(
    unit: UnitEntity,
    propertyName: String,
    activeTenant: TenantEntity?,
    unitExpenses: List<ExpenseEntity>,
    currency: String,
    officeName: String,
    onOpenDetail: () -> Unit,
    onAssignTenantToUnit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val context = LocalContext.current
    val openMaintenanceCount = unitExpenses.count { it.statusEnum == ExpenseStatus.PENDING }
    val statusStyle = unitStatusStyle(unit.statusEnum, colors)
    val displayRent = if (unit.rentAmount > 0.0) unit.rentAmount else (activeTenant?.rentAmount ?: 0.0)
    val paymentLabel = if (activeTenant != null) {
        activeTenant.cycleEnum.localizedLabel(lang)
    } else {
        unit.rentBasisEnum.localizedLabel(lang)
    }
    val subtitleDetails = if (isEn) {
        "${formatFloorDisplay(unit.floor, lang)} • ${Formatters.formatAmount(displayRent, currency)} • $paymentLabel"
    } else {
        "الدور: ${unit.floor} • ${Formatters.formatAmount(displayRent, currency)} • $paymentLabel"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("unit_card_${unit.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(statusStyle.container),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = FloorMatrixHelper.unitStatusIcon(unit.statusEnum),
                            contentDescription = null,
                            tint = statusStyle.content,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isEn) "Unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}" else "وحدة ${unit.unitNumber}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleDetails,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                StatusPill(
                    text = unit.statusEnum.localizedLabel(lang),
                    containerColor = statusStyle.container,
                    contentColor = statusStyle.content,
                    borderColor = statusStyle.border
                )
            }

            HorizontalDivider(color = colors.border)

            if (activeTenant != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = activeTenant.fullName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val callLabel = tr("اتصال", "Call")
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${activeTenant.primaryPhone}")))
                                }
                                .semantics { contentDescription = callLabel }
                                .testTag("unit_call_${unit.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.primaryAccent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Call,
                                    contentDescription = null,
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        val whatsappLabel = tr("واتساب", "WhatsApp")
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    ReportExporter.shareTextToWhatsApp(
                                        context = context,
                                        message = if (isEn) {
                                            "Hello ${activeTenant.fullName}, regarding unit ${unit.unitNumber} at $propertyName:"
                                        } else {
                                            "السلام عليكم ${activeTenant.fullName}، بخصوص وحدة ${unit.unitNumber} في $propertyName:"
                                        },
                                        targetPhone = activeTenant.primaryPhone
                                    )
                                }
                                .semantics { contentDescription = whatsappLabel }
                                .testTag("unit_whatsapp_${unit.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.secondaryAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                WhatsAppIcon(
                                    contentDescription = null,
                                    tint = colors.secondaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            } else if (unit.statusEnum == UnitStatus.VACANT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onAssignTenantToUnit,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("unit_assign_${unit.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HowToReg,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr("تسكين مستأجر", "Assign Tenant"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            ReportExporter.shareTextToWhatsApp(
                                context = context,
                                message = if (isEn) {
                                    "Unit ${unit.unitNumber} ($propertyName - ${formatFloorDisplay(unit.floor, lang)}) available for rent at ${Formatters.formatAmount(displayRent, currency)} (${unit.rentBasisEnum.localizedLabel(lang)}) — ${officeName.ifBlank { "Aqar Plus" }}"
                                } else {
                                    "وحدة رقم ${unit.unitNumber} ($propertyName - الدور ${unit.floor}) متاحة للإيجار بقيمة ${Formatters.formatAmount(displayRent, currency)} (${unit.rentBasisEnum.arabicLabel}) — ${officeName.ifBlank { "Aqar Plus" }}"
                                }
                            )
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondaryAccent.copy(alpha = 0.14f))
                    ) {
                        WhatsAppIcon(contentDescription = tr("مشاركة واتساب", "Share on WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (unit.statusEnum) {
                            UnitStatus.MAINTENANCE -> if (openMaintenanceCount > 0) {
                                if (isEn) "${Formatters.formatCount(openMaintenanceCount)} open maintenance records" else "$openMaintenanceCount طلب صيانة قيد التنفيذ"
                            } else {
                                tr("الوحدة تحت الصيانة", "Unit currently under maintenance")
                            }
                            else -> tr("غير مؤهلة للتأجير", "Excluded from leasing")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unit.statusEnum == UnitStatus.MAINTENANCE) colors.error else colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun UnitGridCard(
    unit: UnitEntity,
    propertyName: String,
    activeTenant: TenantEntity?,
    unitExpenses: List<ExpenseEntity>,
    currency: String,
    officeName: String,
    onClick: () -> Unit,
    onAssignTenant: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val context = LocalContext.current
    val openMaintenanceCount = unitExpenses.count { it.statusEnum == ExpenseStatus.PENDING }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("unit_grid_card_${unit.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEn) "Unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}" else "وحدة ${unit.unitNumber}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val gridStatusStyle = unitStatusStyle(unit.statusEnum, colors)
                StatusPill(
                    text = unit.statusEnum.localizedLabel(lang),
                    containerColor = gridStatusStyle.container,
                    contentColor = gridStatusStyle.content,
                    borderColor = gridStatusStyle.border
                )
            }

            Text(
                text = propertyName.ifBlank { tr("عقار", "Property") },
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = Formatters.formatAmount(unit.rentAmount, currency),
                style = MaterialTheme.typography.titleMedium,
                color = colors.primaryAccent,
                fontWeight = FontWeight.ExtraBold
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(14.dp))
                Text(
                    text = activeTenant?.fullName ?: tr("بدون مستأجر", "No Tenant"),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (activeTenant != null) colors.textPrimary else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (openMaintenanceCount > 0 || unitExpenses.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        Icons.Rounded.Build,
                        contentDescription = null,
                        tint = if (openMaintenanceCount > 0) colors.error else colors.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (openMaintenanceCount > 0) {
                            if (isEn) "${Formatters.formatCount(openMaintenanceCount)} open maint." else "$openMaintenanceCount صيانة مفتوحة"
                        } else {
                            if (isEn) "${Formatters.formatCount(unitExpenses.size)} maint." else "${unitExpenses.size} صيانة"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (openMaintenanceCount > 0) colors.error else colors.textMuted
                    )
                }
            }

            HorizontalDivider(color = colors.border)

            if (activeTenant != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${activeTenant.primaryPhone}")))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primaryAccent.copy(alpha = 0.12f))
                            .testTag("unit_grid_call_${unit.id}")
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = tr("اتصال", "Call"), tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            ReportExporter.shareTextToWhatsApp(
                                context = context,
                                message = if (isEn) {
                                    "Hello ${activeTenant.fullName}, regarding unit ${unit.unitNumber}:"
                                } else {
                                    "السلام عليكم ${activeTenant.fullName}، بخصوص وحدة ${unit.unitNumber}:"
                                },
                                targetPhone = activeTenant.primaryPhone
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondaryAccent.copy(alpha = 0.14f))
                            .testTag("unit_grid_whatsapp_${unit.id}")
                    ) {
                        WhatsAppIcon(contentDescription = tr("واتساب", "WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(18.dp))
                    }
                }
            } else if (unit.statusEnum == UnitStatus.VACANT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onAssignTenant,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primary)
                            .testTag("unit_grid_assign_${unit.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HowToReg,
                            contentDescription = tr("تسكين مستأجر", "Assign Tenant"),
                            tint = colors.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            ReportExporter.shareTextToWhatsApp(
                                context = context,
                                message = if (isEn) {
                                    "Unit ${unit.unitNumber} ($propertyName) available for rent at ${Formatters.formatAmount(unit.rentAmount, currency)} — ${officeName.ifBlank { "Aqar Plus" }}"
                                } else {
                                    "وحدة ${unit.unitNumber} ($propertyName) متاحة للإيجار بسعر ${Formatters.formatAmount(unit.rentAmount, currency)} — ${officeName.ifBlank { "Aqar Plus" }}"
                                }
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondaryAccent.copy(alpha = 0.14f))
                            .testTag("unit_grid_share_${unit.id}")
                    ) {
                        WhatsAppIcon(contentDescription = tr("مشاركة واتساب", "Share WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (unit.statusEnum == UnitStatus.MAINTENANCE) Icons.Rounded.Build else Icons.Rounded.Block,
                        contentDescription = unit.statusEnum.localizedLabel(lang),
                        tint = if (unit.statusEnum == UnitStatus.MAINTENANCE) colors.error else colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PropertyFormSheet(
    existing: PropertyEntity?,
    existingUnitsCount: Int = 0,
    initialDraft: FormDraftEntity? = null,
    onAutoSaveDraft: ((DraftUpsertRequest) -> Unit)? = null,
    onApproveWithDraft: ((draftId: Long?, draftUuid: String, property: PropertyEntity, autoGenerateUnits: Boolean, defaultRentAmount: Double, defaultRentBasis: RentBasis) -> Unit)? = null,
    onCopyImageUri: (Uri, String, (String, String) -> Unit) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
    onSave: (PropertyEntity) -> Unit = {},
    onSaveWithConfig: ((PropertyEntity, Boolean, Double, RentBasis) -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val context = LocalContext.current

    val effectiveIsEdit = existing != null

    val schema = remember(existing?.id, existingUnitsCount, initialDraft?.targetRecordId) {
        PropertyFormSchemaFactory.createSchema(
            isEdit = effectiveIsEdit,
            existingUnitsCount = existingUnitsCount
        )
    }

    val restoredDraft = remember(initialDraft?.id, initialDraft?.draftUuid) {
        initialDraft?.let { DraftManager.restoreDraft(it, context) }
    }

    val engine = remember(existing?.id, initialDraft?.id, initialDraft?.draftUuid) {
        val initialSnap = restoredDraft?.snapshot?.let(PropertyFormSchemaFactory::normalizeRestoredSnapshot)
            ?: PropertyFormSchemaFactory.initialSnapshot(existing)
        FormEngine(
            schema = schema,
            initialSnapshot = initialSnap,
            isEditMode = effectiveIsEdit
        )
    }

    val formState by engine.state.collectAsState()

    val draftSession = rememberFormDraftAutoSave(
        formType = FormType.PROPERTY,
        engine = engine,
        initialDraft = initialDraft,
        targetRecordId = existing?.id ?: initialDraft?.targetRecordId,
        formState = formState,
        languageCode = lang,
        onAutoSaveDraft = onAutoSaveDraft
    )

    val buildingPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            AttachmentHelper.takePersistableReadPermissionIfPossible(context, uri)
            onCopyImageUri(uri, "property_photo") { path, displayName ->
                engine.updateValue(PropertyFormSchemaFactory.KEY_IMAGE_PATH, path)
                val attachment = AttachmentHelper.fromExistingPath(path, displayName)
                engine.setAttachments(
                    PropertyFormSchemaFactory.KEY_IMAGE_PATH,
                    listOfNotNull(attachment)
                )
            }
        }
    }

    val propertyTypeItems = remember(lang) {
        PropertyType.entries.map { type ->
            val subtitle = when (type) {
                PropertyType.APARTMENT_BUILDING -> lLang(lang, "مبنى متعدد الشقق السكنية", "Multi-apartment residential building")
                PropertyType.RESIDENTIAL_COMPLEX -> lLang(lang, "مجموعة مبانٍ ووحدات متكاملة", "Integrated multi-building compound")
                PropertyType.VILLA_COMPLEX -> lLang(lang, "مجمع فلل سكنية مستقلة أو متصلة", "Detached or linked villas compound")
                PropertyType.VILLA -> lLang(lang, "وحدة فيلا مستقلة بتفاصيلها", "Standalone residential villa")
                PropertyType.DUPLEX -> lLang(lang, "وحدة سكنية مكونة من طابقين", "Two-story duplex residence")
                PropertyType.RESIDENTIAL_TOWER -> lLang(lang, "برج سكني متعدد الأدوار", "High-rise residential tower")
                PropertyType.COMMERCIAL -> lLang(lang, "مكاتب، معارض أو محلات تجارية", "Offices, showrooms, or retail")
                PropertyType.MIXED -> lLang(lang, "وحدات سكنية ومحلات تجارية معاً", "Combined residential & retail")
                PropertyType.WAREHOUSE -> lLang(lang, "مستودعات تخزين أو معارض واسعة", "Storage warehouses or showrooms")
            }
            val badge = when (type) {
                PropertyType.COMMERCIAL, PropertyType.WAREHOUSE -> lLang(lang, "تجاري", "Commercial")
                PropertyType.MIXED -> lLang(lang, "مختلط", "Mixed")
                else -> lLang(lang, "سكني", "Residential")
            }
            SmartSelectableItem(
                id = type.name,
                title = type.localizedLabel(lang),
                subtitle = subtitle,
                badge = badge
            )
        }
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FormRenderer(
            engine = engine,
            showStatusPill = initialDraft != null,
            smartSelectionBindings = mapOf(
                PropertyFormSchemaFactory.KEY_TYPE to SmartSelectionFieldBinding(
                    items = propertyTypeItems,
                    selectedId = formState.snapshot.string(PropertyFormSchemaFactory.KEY_TYPE),
                    searchable = false,
                    onSelect = { chosen ->
                        engine.updateValue(PropertyFormSchemaFactory.KEY_TYPE, chosen.id)
                    }
                )
            ),
            onCustomFieldContent = { field, formState ->
                val snap = formState.snapshot
                when (field.key) {
                    PropertyFormSchemaFactory.KEY_AUTO_GENERATE -> {
                        val parsedFloors = (snap.intOrNull(PropertyFormSchemaFactory.KEY_FLOORS_COUNT) ?: 1).coerceIn(1, 200)
                        val parsedUnits = (snap.intOrNull(PropertyFormSchemaFactory.KEY_UNITS_COUNT) ?: 1).coerceIn(1, 2000)
                        val autoGenChecked = snap.boolean(PropertyFormSchemaFactory.KEY_AUTO_GENERATE)
                        val subtitle = if (existing == null) {
                            if (isEn) "Organized numbering across ${Formatters.formatCount(parsedFloors)} floors"
                            else "ترقيم منظم وتلقائي عبر $parsedFloors دور"
                        } else {
                            if (isEn) "Add ${Formatters.formatCount(parsedUnits - existingUnitsCount)} units without duplicates"
                            else "إضافة ${parsedUnits - existingUnitsCount} وحدة بدون تكرار الأرقام الحالية"
                        }
                        FormSwitchTile(
                            title = if (existing == null) tr("توليد الوحدات تلقائياً", "Auto-generate Units")
                            else tr("توليد الوحدات الناقصة تلقائياً", "Auto-generate Missing Units"),
                            subtitle = subtitle,
                            checked = autoGenChecked,
                            onCheckedChange = { engine.updateValue(PropertyFormSchemaFactory.KEY_AUTO_GENERATE, it) },
                            leadingIcon = Icons.Rounded.AutoAwesome,
                            testTag = "property_auto_generate_switch"
                        )
                    }

                    PropertyFormSchemaFactory.KEY_UNITS_PREVIEW -> {
                        val selectedType = PropertyType.entries.find {
                            it.name == snap.string(PropertyFormSchemaFactory.KEY_TYPE)
                        } ?: PropertyType.APARTMENT_BUILDING
                        val parsedFloors = (snap.intOrNull(PropertyFormSchemaFactory.KEY_FLOORS_COUNT) ?: 1).coerceIn(1, 200)
                        val parsedUnits = (snap.intOrNull(PropertyFormSchemaFactory.KEY_UNITS_COUNT) ?: 1).coerceIn(1, 2000)
                        val selectedStyle = UnitNumberingStyle.entries.find {
                            it.name == snap.string(PropertyFormSchemaFactory.KEY_NUMBERING_STYLE)
                        } ?: UnitNumberingStyle.FLOOR_BASED
                        val rawFloorCounts = UnitNumberingHelper.parseFloorUnitCounts(
                            snap.string(PropertyFormSchemaFactory.KEY_FLOOR_COUNTS)
                        )
                        val effectiveFloorCounts = remember(parsedFloors, parsedUnits, rawFloorCounts) {
                            UnitNumberingHelper.normalizeFloorUnitCounts(
                                floorsCount = parsedFloors,
                                targetTotalUnits = parsedUnits,
                                requestedCounts = rawFloorCounts
                            )
                        }
                        val allocatedSum = effectiveFloorCounts.sum()
                        var showAllFloorsInAllocation by remember { mutableStateOf(false) }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // 1. Brand-Aligned Unit Numbering Format Selector
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surface.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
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
                                                    imageVector = Icons.Rounded.FormatListNumbered,
                                                    contentDescription = null,
                                                    tint = colors.primaryAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = tr("صيغة الترقيم التسلسلي", "Unit Numbering Style"),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary
                                                )
                                                Text(
                                                    text = tr("اختر نمط تسمية أرقام الوحدات", "Choose unit numbering pattern"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                        }
                                        StatusPill(
                                            text = Formatters.formatDisplayDigits(selectedStyle.examplePreview),
                                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                            contentColor = colors.primaryAccent,
                                            borderColor = colors.primaryAccent.copy(alpha = 0.25f)
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        UnitNumberingStyle.entries.forEach { style ->
                                            val selected = selectedStyle == style
                                            val styleTitle = when (style) {
                                                UnitNumberingStyle.SEQUENTIAL_SIMPLE -> tr("ترقيم تسلسلي بسيط", "Simple Sequential")
                                                UnitNumberingStyle.SEQUENTIAL_PADDED -> tr("تسلسلي بصفر بادئ", "Zero-Padded Sequential")
                                                UnitNumberingStyle.FLOOR_BASED -> tr("ترقيم حسب الدور", "Floor-Based Numbering")
                                            }
                                            val styleHint = when (style) {
                                                UnitNumberingStyle.SEQUENTIAL_SIMPLE -> tr("أرقام متتابعة مباشرة من 1 لجميع الوحدات", "Direct sequential numbers from 1")
                                                UnitNumberingStyle.SEQUENTIAL_PADDED -> tr("خانتان موحدتان مثل 01، 02، 03 لترتيب أنيق", "Unified 2-digit format like 01, 02, 03")
                                                UnitNumberingStyle.FLOOR_BASED -> tr("رقم الدور متبوعاً بالوحدة مثل 101 و201", "Floor prefix + unit index e.g. 101, 201")
                                            }
                                            val badgePreview = Formatters.formatDisplayDigits(style.examplePreview)

                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) colors.primaryAccent.copy(alpha = 0.09f) else colors.canvasBg,
                                                border = BorderStroke(
                                                    width = if (selected) 1.5.dp else 1.dp,
                                                    color = if (selected) colors.primaryAccent else colors.border
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        engine.updateValue(PropertyFormSchemaFactory.KEY_NUMBERING_STYLE, style.name)
                                                    }
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("numbering_style_${style.name.lowercase()}")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(9.dp))
                                                            .background(
                                                                if (selected) {
                                                                    Brush.horizontalGradient(
                                                                        listOf(colors.primary, colors.primaryAccent)
                                                                    )
                                                                } else {
                                                                    Brush.horizontalGradient(
                                                                        listOf(colors.surfaceSubtle, colors.surfaceSubtle)
                                                                    )
                                                                }
                                                            )
                                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = badgePreview,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (selected) colors.onPrimary else colors.textPrimary,
                                                            maxLines = 1
                                                        )
                                                    }

                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = styleTitle,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                                            color = if (selected) colors.primaryAccent else colors.textPrimary
                                                        )
                                                        Text(
                                                            text = styleHint,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.textMuted,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }

                                                    Icon(
                                                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                        contentDescription = null,
                                                        tint = if (selected) colors.primaryAccent else colors.border,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Per-floor unit allocation capped at parsedUnits
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surface.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tr("توزيع الوحدات على الأدوار", "Units Per Floor"),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textPrimary
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            StatusPill(
                                                text = if (isEn) "$allocatedSum / $parsedUnits" else "$allocatedSum / $parsedUnits وحدة",
                                                containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                                contentColor = colors.primaryAccent
                                            )
                                            if (rawFloorCounts.isNotEmpty()) {
                                                TextButton(
                                                    onClick = {
                                                        engine.updateValue(PropertyFormSchemaFactory.KEY_FLOOR_COUNTS, "")
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(30.dp)
                                                ) {
                                                    Text(
                                                        tr("توازن تلقائي", "Auto Balance"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.primaryAccent
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val visibleFloorCount = if (showAllFloorsInAllocation || parsedFloors <= 8) {
                                        parsedFloors
                                    } else {
                                        8
                                    }
                                    val isSingleVilla = (selectedType == PropertyType.VILLA_COMPLEX || selectedType == PropertyType.VILLA) &&
                                        parsedFloors == 1 &&
                                        selectedStyle == UnitNumberingStyle.FLOOR_BASED

                                    for (idx in 0 until visibleFloorCount) {
                                        val floorNum = idx + 1
                                        val floorLabel = if (isSingleVilla) {
                                            tr("الأرضي", "Ground")
                                        } else {
                                            formatFloorDisplay(UnitNumberingHelper.floorArabicName(floorNum), lang)
                                        }
                                        val currentVal = effectiveFloorCounts.getOrElse(idx) { 0 }
                                        val canIncrement = allocatedSum < parsedUnits
                                        val canDecrement = currentVal > 0 && allocatedSum > 1

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = if (isEn) "Floor: $floorLabel" else "الدور $floorLabel",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textPrimary
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        if (canDecrement) {
                                                            val next = effectiveFloorCounts.toMutableList().apply {
                                                                this[idx] = (currentVal - 1).coerceAtLeast(0)
                                                            }
                                                            engine.updateValue(
                                                                PropertyFormSchemaFactory.KEY_FLOOR_COUNTS,
                                                                UnitNumberingHelper.encodeFloorUnitCounts(next)
                                                            )
                                                        }
                                                    },
                                                    enabled = canDecrement,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("floor_count_minus_$idx")
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(colors.surfaceSubtle)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Remove,
                                                            contentDescription = tr("إنقاص وحدات الدور", "Decrease floor units"),
                                                            tint = if (canDecrement) colors.textPrimary else colors.textMuted.copy(alpha = 0.4f),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = currentVal.toString(),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.primaryAccent,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier
                                                        .width(34.dp)
                                                        .testTag("floor_count_value_$idx")
                                                )
                                                IconButton(
                                                    onClick = {
                                                        if (canIncrement) {
                                                            val next = effectiveFloorCounts.toMutableList().apply {
                                                                this[idx] = currentVal + 1
                                                            }
                                                            engine.updateValue(
                                                                PropertyFormSchemaFactory.KEY_FLOOR_COUNTS,
                                                                UnitNumberingHelper.encodeFloorUnitCounts(next)
                                                            )
                                                        }
                                                    },
                                                    enabled = canIncrement,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("floor_count_plus_$idx")
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(colors.primaryAccent.copy(alpha = if (canIncrement) 0.14f else 0.05f))
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Add,
                                                            contentDescription = tr("زيادة وحدات الدور", "Increase floor units"),
                                                            tint = if (canIncrement) colors.primaryAccent else colors.textMuted.copy(alpha = 0.4f),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (parsedFloors > 8) {
                                        TextButton(
                                            onClick = { showAllFloorsInAllocation = !showAllFloorsInAllocation },
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text(
                                                text = if (showAllFloorsInAllocation) {
                                                    tr("إظهار أدوار أقل", "Show fewer floors")
                                                } else {
                                                    tr("عرض جميع الأدوار ($parsedFloors)", "Show all $parsedFloors floors")
                                                },
                                                color = colors.primaryAccent,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. Live Numbering Sequence Preview
                            val previewUnits = remember(selectedType, parsedFloors, parsedUnits, selectedStyle, effectiveFloorCounts) {
                                UnitNumberingHelper.generateOrganizedUnits(
                                    propertyId = 0L,
                                    propertyType = selectedType,
                                    floorsCount = parsedFloors,
                                    targetTotalUnits = parsedUnits,
                                    numberingStyle = selectedStyle,
                                    floorUnitCounts = effectiveFloorCounts
                                )
                            }
                            if (previewUnits.isNotEmpty()) {
                                val previewSample = previewUnits.take(8).joinToString(if (isEn) ", " else "، ") {
                                    formatUnitDisplayNumber(it.unitNumber, lang)
                                } + if (previewUnits.size > 8) " ... (+${previewUnits.size - 8})" else ""
                                Text(
                                    text = if (isEn) "Sequence preview (${Formatters.formatCount(previewUnits.size)} units): $previewSample"
                                    else "التعداد الناتج (${previewUnits.size} وحدة): $previewSample",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryAccent,
                                    modifier = Modifier.testTag("property_units_preview_text")
                                )
                            }
                        }
                    }

                    PropertyFormSchemaFactory.KEY_APPEARANCE -> {
                        val imagePath = snap.string(PropertyFormSchemaFactory.KEY_IMAGE_PATH)
                        val selectedType = PropertyType.entries.find {
                            it.name == snap.string(PropertyFormSchemaFactory.KEY_TYPE)
                        } ?: PropertyType.APARTMENT_BUILDING
                        val selectedColor = PropertyCardColor.entries.find {
                            it.name == snap.string(PropertyFormSchemaFactory.KEY_CARD_COLOR)
                        } ?: PropertyCardColor.DEFAULT
                        val previewThemeColors = resolvePropertyCardColors(selectedColor, colors)

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = previewThemeColors.container,
                            border = BorderStroke(1.dp, previewThemeColors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = previewThemeColors.accent, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = tr("تخصيص مظهر العقار", "Customize Property Appearance"),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary
                                        )
                                    }
                                    Text(
                                        text = selectedColor.localizedLabel(lang),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = previewThemeColors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("property_selected_color_label")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PropertyAvatar(
                                        imagePath = imagePath,
                                        accentColor = previewThemeColors.accent,
                                        contentDescription = tr("صورة العمارة", "Property Photo"),
                                        size = 54.dp,
                                        cornerRadius = 14.dp,
                                        testTagPrefix = "property_form_avatar",
                                        propertyType = selectedType
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = tr("صورة العمارة (أيقونة العقار)", "Property Image (Avatar)"),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textPrimary
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    buildingPhotoPicker.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, previewThemeColors.accent.copy(alpha = 0.6f)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("property_pick_image_button")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.AddPhotoAlternate,
                                                    contentDescription = null,
                                                    tint = previewThemeColors.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (imagePath.isBlank()) tr("رفع صورة", "Upload Photo") else tr("تغيير الصورة", "Change Photo"),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = previewThemeColors.accent
                                                )
                                            }
                                            if (imagePath.isNotBlank()) {
                                                IconButton(
                                                    onClick = {
                                                        engine.updateValue(PropertyFormSchemaFactory.KEY_IMAGE_PATH, "")
                                                        engine.setAttachments(PropertyFormSchemaFactory.KEY_IMAGE_PATH, emptyList())
                                                    },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("property_remove_image_button")
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = tr("إزالة صورة العمارة", "Remove Property Photo"),
                                                        tint = colors.error,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = previewThemeColors.border)

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = tr("لون بطاقة العقار (ينعكس تلقائياً على المستأجرين والعقود)", "Property Card Color (applies to tenants & leases)"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textMuted
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        PropertyCardColor.entries.forEach { colorOption ->
                                            val isSelected = selectedColor == colorOption
                                            val swatchTheme = resolvePropertyCardColors(colorOption, colors)
                                            val swatchBg = if (colorOption == PropertyCardColor.DEFAULT) {
                                                colors.surface
                                            } else {
                                                Color(colorOption.hexColor).copy(alpha = 0.24f)
                                            }
                                            val ringColor = if (isSelected) swatchTheme.accent else colors.border
                                            val colorLabel = colorOption.localizedLabel(lang)
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        engine.updateValue(PropertyFormSchemaFactory.KEY_CARD_COLOR, colorOption.name)
                                                    }
                                                    .semantics { contentDescription = colorLabel }
                                                    .testTag("property_color_${colorOption.name.lowercase()}")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(swatchBg)
                                                        .border(
                                                            width = if (isSelected) 2.2.dp else 1.2.dp,
                                                            color = ringColor,
                                                            shape = CircleShape
                                                        )
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = swatchTheme.accent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    } else if (colorOption != PropertyCardColor.DEFAULT) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(14.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(colorOption.hexColor).copy(alpha = 0.72f))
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
                }
            },
            onSubmitValid = { snapshot ->
                draftSession.markSubmitted()
                val resolvedExisting = existing ?: initialDraft?.targetRecordId?.let { targetId ->
                    PropertyEntity(
                        id = targetId,
                        name = "",
                        location = ""
                    )
                }
                val submission = PropertyFormSchemaFactory.toSubmission(
                    snapshot = snapshot,
                    existing = resolvedExisting
                )
                if (onApproveWithDraft != null) {
                    onApproveWithDraft(
                        draftSession.initialDraftId,
                        draftSession.draftUuid,
                        submission.entity,
                        submission.autoGenerateUnits,
                        submission.defaultRentAmount,
                        submission.defaultRentBasis
                    )
                } else if (onSaveWithConfig != null) {
                    onSaveWithConfig(
                        submission.entity,
                        submission.autoGenerateUnits,
                        submission.defaultRentAmount,
                        submission.defaultRentBasis
                    )
                } else {
                    onSave(submission.entity)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnitFormSheet(
    propertyId: Long,
    existing: UnitEntity?,
    existingUnitsInProperty: List<UnitEntity> = emptyList(),
    property: PropertyEntity? = null,
    onDismiss: () -> Unit,
    onSave: (UnitEntity) -> Unit
) {
    val lang = LocalAppLanguage.current
    val colors = AppColors.current
    val unitNumberFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    val floorOptions = remember(property?.floorsCount, existing?.floor) {
        UnitNumberingHelper.generateFloorOptions(
            floorsCount = property?.floorsCount ?: 1,
            existingFloor = existing?.floor
        )
    }
    val defaultFloor = remember(existing?.floor, property?.floorsCount, property?.typeEnum) {
        existing?.floor?.takeIf { it.isNotBlank() }
            ?: if ((property?.floorsCount ?: 1) == 1 && (property?.typeEnum == PropertyType.VILLA || property?.typeEnum == PropertyType.VILLA_COMPLEX)) {
                "الأرضي"
            } else {
                "الأول"
            }
    }

    var unitNumber by remember { mutableStateOf(existing?.unitNumber ?: "") }
    var floor by remember { mutableStateOf(defaultFloor) }
    var status by remember { mutableStateOf(existing?.statusEnum ?: UnitStatus.VACANT) }
    var rentAmountText by remember {
        mutableStateOf(
            existing?.rentAmount?.let { amt ->
                if (amt % 1.0 == 0.0) amt.toInt().toString() else amt.toString()
            } ?: ""
        )
    }
    var rentBasis by remember { mutableStateOf(existing?.rentBasisEnum ?: RentBasis.ANNUAL) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var roomsCount by remember { mutableStateOf(existing?.roomsCount) }
    var bathroomsCount by remember { mutableStateOf(existing?.bathroomsCount) }
    var kitchensCount by remember { mutableStateOf(existing?.kitchensCount) }
    var hallsCount by remember { mutableStateOf(existing?.hallsCount) }
    var hasAc by remember { mutableStateOf(existing?.hasAc) }
    var acType by remember { mutableStateOf(existing?.acTypeEnum ?: AcType.SPLIT) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val candidateKey = UnitNumberingHelper.normalizeUnitKey(unitNumber)
    val isDuplicateNumber = candidateKey.isNotBlank() && existingUnitsInProperty.any { sibling ->
        sibling.id != (existing?.id ?: 0L) &&
            UnitNumberingHelper.normalizeUnitKey(sibling.unitNumber) == candidateKey
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            Text(
                text = if (existing == null) tr("إضافة وحدة / شقة جديدة", "Add New Unit / Apt") else tr("تعديل تفاصيل الوحدة", "Edit Unit Details"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = unitNumber,
                onValueChange = { unitNumber = it; errorMsg = null },
                label = tr("رقم الشقة / الوحدة", "Unit / Apt Number"),
                placeholder = tr("مثال: 101 أو فيلا 3", "e.g., 101 or Villa 3"),
                required = true,
                leadingIcon = Icons.Rounded.MeetingRoom,
                imeAction = ImeAction.Next,
                focusRequester = unitNumberFocus,
                nextFocusRequester = rentFocus,
                testTag = "unit_number_input"
            )

            if (isDuplicateNumber) {
                Text(
                    text = if (lang == "en") {
                        "Warning: Unit \"${unitNumber.trim()}\" already exists in this property"
                    } else {
                        "تنبيه: رقم الوحدة \"${unitNumber.trim()}\" مسجل مسبقاً في هذا العقار"
                    },
                    color = colors.error,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.testTag("unit_duplicate_error")
                )
            }

            EmeraldDropdownSelector(
                label = tr("الدور", "Floor"),
                selectedText = formatFloorDisplay(floor, lang),
                options = floorOptions,
                optionLabel = { formatFloorDisplay(it, lang) },
                onSelect = { floor = it },
                leadingIcon = Icons.Rounded.Layers,
                testTag = "unit_floor_selector"
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmeraldDropdownSelector(
                    label = tr("الحالة", "Status"),
                    selectedText = status.localizedLabel(lang),
                    options = UnitStatus.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { status = it },
                    modifier = Modifier.weight(1f)
                )
                EmeraldDropdownSelector(
                    label = tr("دورة التسعير", "Billing Basis"),
                    selectedText = rentBasis.localizedLabel(lang),
                    options = RentBasis.entries,
                    optionLabel = { it.localizedLabel(lang) },
                    onSelect = { rentBasis = it },
                    modifier = Modifier.weight(1f)
                )
            }

            if (status == UnitStatus.NOT_ELIGIBLE || status == UnitStatus.MAINTENANCE) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (status == UnitStatus.MAINTENANCE) colors.errorContainer else colors.surfaceSubtle,
                    border = BorderStroke(1.dp, if (status == UnitStatus.MAINTENANCE) colors.error.copy(alpha = 0.35f) else colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (status == UnitStatus.NOT_ELIGIBLE) {
                            tr("الوحدة غير المؤهلة للتأجير لا تظهر كوحدة متاحة للتسكين ولا تدخل ضمن حساب الوحدات المتاحة للإيجار.", "Ineligible units are excluded from available units and occupancy calculations.")
                        } else {
                            tr("الوحدة تحت الصيانة ولا تُحتسب ضمن الوحدات الشاغرة الجاهزة للتأجير حتى تعود لحالة شاغرة.", "Units under maintenance cannot be leased until marked vacant.")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (status == UnitStatus.MAINTENANCE) colors.error else colors.textMuted,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            EmeraldTextField(
                value = rentAmountText,
                onValueChange = { rentAmountText = it; errorMsg = null },
                label = tr("القيمة الإيجارية", "Rent Amount"),
                placeholder = "35000",
                required = status.isLeasable,
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Payments,
                imeAction = ImeAction.Done,
                focusRequester = rentFocus,
                testTag = "unit_rent_input"
            )

            // Optional Unit Physical Specs (Collapsible on demand)
            var isSpecsExpanded by remember { mutableStateOf(false) }
            val configuredSpecsSummary = remember(roomsCount, bathroomsCount, kitchensCount, hallsCount, lang) {
                buildList {
                    roomsCount?.let { add(lLang(lang, "$it غرف", "$it Rooms")) }
                    bathroomsCount?.let { add(lLang(lang, "$it حمام", "$it Baths")) }
                    kitchensCount?.let { add(lLang(lang, "$it مطبخ", "$it Kitchens")) }
                    hallsCount?.let { add(lLang(lang, "$it صالة", "$it Halls")) }
                }
            }
            val specsChevronRotation by animateFloatAsState(
                targetValue = if (isSpecsExpanded) 180f else 0f,
                animationSpec = tween(220),
                label = "unit_specs_chevron"
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(
                    width = if (isSpecsExpanded || configuredSpecsSummary.isNotEmpty()) 1.2.dp else 1.dp,
                    color = if (isSpecsExpanded || configuredSpecsSummary.isNotEmpty()) {
                        colors.primaryAccent.copy(alpha = 0.4f)
                    } else {
                        colors.border
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { isSpecsExpanded = !isSpecsExpanded }
                            .minimumInteractiveComponentSize()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("unit_specs_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("مواصفات الوحدة (اختياري)", "Unit Specifications (Optional)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (configuredSpecsSummary.isNotEmpty()) {
                                    configuredSpecsSummary.joinToString(" • ")
                                } else {
                                    tr(
                                        "اضغط لتحديد الغرف، دورات المياه، المطابخ والصالات",
                                        "Tap to set rooms, bathrooms, kitchens & halls"
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (configuredSpecsSummary.isNotEmpty()) colors.primaryAccent else colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (configuredSpecsSummary.isNotEmpty()) {
                            StatusPill(
                                text = Formatters.formatCount(configuredSpecsSummary.size),
                                containerColor = colors.primaryAccent.copy(alpha = 0.14f),
                                contentColor = colors.primaryAccent
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = if (isSpecsExpanded) tr("طي المواصفات", "Collapse specs") else tr("توسيع المواصفات", "Expand specs"),
                                tint = colors.textPrimary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(specsChevronRotation)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isSpecsExpanded,
                        enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(color = colors.border)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UnitOptionalCounterCard(
                                    label = tr("الغرف", "Rooms"),
                                    icon = Icons.Rounded.Bed,
                                    count = roomsCount,
                                    onChange = { roomsCount = it },
                                    testTagPrefix = "unit_rooms",
                                    modifier = Modifier.weight(1f)
                                )
                                UnitOptionalCounterCard(
                                    label = tr("دورات المياه", "Bathrooms"),
                                    icon = Icons.Rounded.Bathtub,
                                    count = bathroomsCount,
                                    onChange = { bathroomsCount = it },
                                    testTagPrefix = "unit_bathrooms",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UnitOptionalCounterCard(
                                    label = tr("المطابخ", "Kitchens"),
                                    icon = Icons.Rounded.Kitchen,
                                    count = kitchensCount,
                                    onChange = { kitchensCount = it },
                                    testTagPrefix = "unit_kitchens",
                                    modifier = Modifier.weight(1f)
                                )
                                UnitOptionalCounterCard(
                                    label = tr("الصالات", "Halls"),
                                    icon = Icons.Rounded.Weekend,
                                    count = hallsCount,
                                    onChange = { hallsCount = it },
                                    testTagPrefix = "unit_halls",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Brand-Aligned Air Conditioning Availability & Type Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(
                    width = if (hasAc != null) 1.2.dp else 1.dp,
                    color = when (hasAc) {
                        true -> colors.primaryAccent.copy(alpha = 0.5f)
                        false -> colors.error.copy(alpha = 0.35f)
                        null -> colors.border
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val acStatusPillText = when (hasAc) {
                        true -> acType.localizedLabel(lang)
                        false -> tr("لا يتوفر", "No AC")
                        null -> tr("غير محدد", "Unspecified")
                    }
                    val acPillContainer = when (hasAc) {
                        true -> colors.successBg
                        false -> colors.errorContainer
                        null -> colors.surfaceSubtle
                    }
                    val acPillContent = when (hasAc) {
                        true -> colors.successText
                        false -> colors.error
                        null -> colors.textMuted
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        when (hasAc) {
                                            true -> colors.primaryAccent.copy(alpha = 0.14f)
                                            false -> colors.errorContainer
                                            null -> colors.surfaceSubtle
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AcUnit,
                                    contentDescription = null,
                                    tint = when (hasAc) {
                                        true -> colors.primaryAccent
                                        false -> colors.error
                                        null -> colors.textMuted
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = tr("توفر المكيفات (اختياري)", "Air Conditioning (Optional)"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = tr("تجهيز التكييف ونوعه في الوحدة", "Cooling availability & AC unit type"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                        StatusPill(
                            text = acStatusPillText,
                            containerColor = acPillContainer,
                            contentColor = acPillContent
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        data class AcAvailabilityOption(
                            val value: Boolean?,
                            val label: String,
                            val icon: ImageVector,
                            val tag: String,
                            val accent: Color,
                            val bgTint: Color
                        )
                        val acOptions = listOf(
                            AcAvailabilityOption(
                                value = null,
                                label = tr("غير محدد", "Unspecified"),
                                icon = Icons.Rounded.HelpOutline,
                                tag = "unit_ac_unspecified",
                                accent = colors.textPrimary,
                                bgTint = colors.surfaceSubtle
                            ),
                            AcAvailabilityOption(
                                value = true,
                                label = tr("يتوفر مكيف", "Available"),
                                icon = Icons.Rounded.AcUnit,
                                tag = "unit_ac_yes",
                                accent = colors.primaryAccent,
                                bgTint = colors.primaryAccent.copy(alpha = 0.12f)
                            ),
                            AcAvailabilityOption(
                                value = false,
                                label = tr("لا يتوفر", "No AC"),
                                icon = Icons.Rounded.Block,
                                tag = "unit_ac_no",
                                accent = colors.error,
                                bgTint = colors.errorContainer
                            )
                        )

                        acOptions.forEach { opt ->
                            val selected = hasAc == opt.value
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) opt.bgTint else colors.canvasBg,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) opt.accent else colors.border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 66.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { hasAc = opt.value }
                                    .minimumInteractiveComponentSize()
                                    .testTag(opt.tag)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = opt.icon,
                                        contentDescription = null,
                                        tint = if (selected) opt.accent else colors.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = opt.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) opt.accent else colors.textMuted,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = hasAc == true,
                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.primaryAccent.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.22f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = tr("نوع المكيف المركب", "Installed AC Type"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primaryAccent
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AcType.entries.forEach { option ->
                                        val selected = acType == option
                                        val typeHint = when (option) {
                                            AcType.SPLIT -> tr("وحدة جدارية منفصلة", "Wall-mounted split")
                                            AcType.WINDOW -> tr("مكيف شباك تقليدي", "Window-mounted unit")
                                        }
                                        val typeIcon = when (option) {
                                            AcType.SPLIT -> Icons.Rounded.AcUnit
                                            AcType.WINDOW -> Icons.Rounded.GridView
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) colors.surface else colors.surface.copy(alpha = 0.65f),
                                            border = BorderStroke(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) colors.primaryAccent else colors.border
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { acType = option }
                                                .minimumInteractiveComponentSize()
                                                .testTag("unit_ac_type_${option.name.lowercase()}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = typeIcon,
                                                    contentDescription = null,
                                                    tint = if (selected) colors.primaryAccent else colors.textMuted,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = option.localizedLabel(lang),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (selected) colors.primaryAccent else colors.textPrimary
                                                    )
                                                    Text(
                                                        text = typeHint,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = null,
                                                        tint = colors.primaryAccent,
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
            }

            EmeraldTextField(
                value = notes,
                onValueChange = { notes = it },
                label = tr("ملاحظات الوحدة (اختياري)", "Unit Notes (Optional)"),
                placeholder = tr("تفاصيل المساحة، التكييف، أو سبب الحالة...", "Area details, AC, or status notes..."),
                leadingIcon = Icons.Rounded.Notes,
                imeAction = ImeAction.Done,
                focusRequester = notesFocus,
                singleLine = false,
                testTag = "unit_notes_input"
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
            }

            val errNoNum = tr("يرجى إدخال رقم الشقة أو الوحدة", "Please enter a unit or apartment number")
            val errDupNum = if (lang == "en") {
                "Unit \"${unitNumber.trim()}\" already exists in this property"
            } else {
                "رقم الوحدة \"${unitNumber.trim()}\" مسجل مسبقاً في هذا العقار، يرجى اختيار رقم آخر"
            }
            val errBadRent = tr("يرجى إدخال قيمة إيجارية صحيحة", "Please enter a valid rent amount")
            val errZeroRent = tr("يرجى إدخال قيمة إيجارية أكبر من صفر", "Please enter a rent amount greater than zero")

            Button(
                onClick = {
                    val trimmedNum = unitNumber.trim()
                    val parsedRent = if (rentAmountText.isBlank() && !status.isAvailableForRent) {
                        0.0
                    } else {
                        rentAmountText.toDoubleOrNull()
                    }
                    when {
                        trimmedNum.isBlank() -> errorMsg = errNoNum
                        isDuplicateNumber -> errorMsg = errDupNum
                        parsedRent == null || parsedRent < 0.0 -> errorMsg = errBadRent
                        existing == null && status == UnitStatus.VACANT && parsedRent <= 0.0 -> errorMsg = errZeroRent
                        else -> {
                            onSave(
                                UnitEntity(
                                    id = existing?.id ?: 0,
                                    propertyId = existing?.propertyId ?: propertyId,
                                    unitNumber = trimmedNum,
                                    floor = floor.trim().ifBlank { "الأول" },
                                    status = status.name,
                                    rentAmount = parsedRent,
                                    rentBasis = rentBasis.name,
                                    notes = notes.trim(),
                                    roomsCount = roomsCount,
                                    bathroomsCount = bathroomsCount,
                                    kitchensCount = kitchensCount,
                                    hallsCount = hallsCount,
                                    hasAc = hasAc,
                                    acType = if (hasAc == true) acType.name else ""
                                )
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_unit_button")
            ) {
                Text(tr("حفظ الوحدة", "Save Unit"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
            }
    }
}

@Composable
private fun UnitOptionalCounterCard(
    label: String,
    icon: ImageVector,
    count: Int?,
    onChange: (Int?) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(15.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        when {
                            count == null -> Unit
                            count <= 0 -> onChange(null)
                            else -> onChange(count - 1)
                        }
                    },
                    enabled = count != null,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("${testTagPrefix}_minus")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceSubtle)
                    ) {
                        Icon(
                            Icons.Rounded.Remove,
                            contentDescription = label,
                            tint = if (count != null) colors.textPrimary else colors.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = count?.toString() ?: "—",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (count != null) colors.primaryAccent else colors.textMuted,
                    modifier = Modifier.testTag("${testTagPrefix}_value")
                )
                IconButton(
                    onClick = {
                        onChange(((count ?: 0) + 1).coerceAtMost(50))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("${testTagPrefix}_plus")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primaryAccent.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = label,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
