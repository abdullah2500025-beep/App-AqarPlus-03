package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.FormDraftEntity
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitNumberingHelper
import com.example.data.local.UnitStatus
import com.example.localization.formatFloorDisplay
import com.example.localization.formatUnitDisplayNumber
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
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.ui.components.StatusPill
import com.example.forms.AttachmentHelper
import com.example.forms.DraftManager
import com.example.forms.DraftUpsertRequest
import com.example.forms.FormEngine
import com.example.forms.FormRenderer
import com.example.forms.FormSwitchTile
import com.example.forms.FormType
import com.example.forms.PropertyFormSchemaFactory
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
    onEditProperty: (PropertyEntity) -> Unit,
    onDeleteProperty: (PropertyEntity) -> Unit,
    onAddUnit: (PropertyEntity) -> Unit,
    onEditUnit: (UnitEntity) -> Unit,
    onDeleteUnit: (UnitEntity) -> Unit,
    onAssignTenantToUnit: (UnitEntity) -> Unit,
    onOpenUnitDetail: (UnitEntity) -> Unit,
    isRouteActive: Boolean = true
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }
    var unitStatusFilter by remember { mutableStateOf<UnitStatus?>(null) }
    var expandedPropertyId by remember { mutableStateOf<Long?>(null) }
    var lastExpandedPropertyId by remember { mutableStateOf<Long?>(null) }
    var propertyToDelete by remember { mutableStateOf<PropertyEntity?>(null) }
    val listState = rememberLazyListState()
    val gridListState = rememberLazyListState()
    val filterRowScrollState = rememberScrollState()
    val effectiveRouteActive = LocalRouteActive.current && isRouteActive

    // Reset all temporary search, filter, view mode, dialogs, expanded card, and scroll state on leaving the section
    ResetOnRouteLeaveEffect(
        isRouteActive = effectiveRouteActive,
        listState = listState,
        additionalLazyListStates = listOf(gridListState),
        scrollStates = listOf(filterRowScrollState)
    ) {
        searchQuery = ""
        isGridView = false
        unitStatusFilter = null
        expandedPropertyId = null
        lastExpandedPropertyId = null
        propertyToDelete = null
    }

    DisposableEffect(Unit) {
        onDispose {
            expandedPropertyId = null
            lastExpandedPropertyId = null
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

    val propMap = remember(uiState.properties) {
        uiState.properties.associateBy { it.id }
    }
    val unitsByPropertyId = remember(uiState.units) {
        uiState.units.groupBy { it.propertyId }
    }
    val activeTenantByUnitId = remember(uiState.tenants) {
        uiState.tenants.asSequence()
            .filter { it.isActive && it.unitId != null }
            .associateBy { it.unitId!! }
    }
    val expensesByUnitId = remember(uiState.expenses) {
        uiState.expenses.asSequence()
            .filter { it.unitId != null }
            .groupBy { it.unitId!! }
    }

    val filteredProperties = remember(uiState.properties, unitsByPropertyId, searchQuery) {
        if (searchQuery.isBlank()) uiState.properties
        else uiState.properties.filter { prop ->
            prop.name.contains(searchQuery, ignoreCase = true) ||
                prop.location.contains(searchQuery, ignoreCase = true) ||
                (unitsByPropertyId[prop.id]?.any { u -> u.unitNumber.contains(searchQuery, ignoreCase = true) } == true)
        }
    }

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

    val filteredAllUnits = remember(
        uiState.units,
        propMap,
        activeTenantByUnitId,
        searchQuery,
        unitStatusFilter
    ) {
        uiState.units.filter { unit ->
            val matchesStatus = unitStatusFilter == null || unit.statusEnum == unitStatusFilter
            val tenant = activeTenantByUnitId[unit.id]
            val propName = propMap[unit.propertyId]?.name ?: ""
            val matchesQuery = searchQuery.isBlank() ||
                unit.unitNumber.contains(searchQuery, ignoreCase = true) ||
                propName.contains(searchQuery, ignoreCase = true) ||
                (tenant?.fullName?.contains(searchQuery, ignoreCase = true) == true)
            matchesStatus && matchesQuery
        }
    }

    CompositionLocalProvider(LocalRouteActive provides effectiveRouteActive) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.fieldContainer,
                border = BorderStroke(1.dp, colors.inputBorder),
                modifier = Modifier.weight(1f)
            ) {
                val searchFocusManager = LocalFocusManager.current
                val searchKeyboard = LocalSoftwareKeyboardController.current
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(tr("بحث بالعقار أو رقم الوحدة أو المستأجر...", "Search property, unit, or tenant..."), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            searchKeyboard?.hide()
                            searchFocusManager.clearFocus()
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = colors.fieldContainer,
                        unfocusedContainerColor = colors.fieldContainer,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.primaryAccent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = onAddProperty,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .height(54.dp)
                    .testTag("add_property_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary)
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("عقار", "Property"), color = colors.onPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }

        // View Mode Toggle (List / Grid) & Unit Status Filters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(filterRowScrollState)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = !isGridView,
                onClick = {
                    isGridView = false
                    expandedPropertyId = null
                },
                label = { Text(tr("قائمة", "List"), style = MaterialTheme.typography.labelMedium) },
                leadingIcon = {
                    Icon(Icons.Rounded.ViewAgenda, contentDescription = tr("عرض قائمة", "List view"), modifier = Modifier.size(16.dp))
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
                },
                label = { Text(tr("شبكة", "Grid"), style = MaterialTheme.typography.labelMedium) },
                leadingIcon = {
                    Icon(Icons.Rounded.GridView, contentDescription = tr("عرض شبكة", "Grid view"), modifier = Modifier.size(16.dp))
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
                            text = if (isEn) "Units Grid (${Formatters.formatCount(filteredAllUnits.size)})" else "شبكة الوحدات (${filteredAllUnits.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        if (filteredProperties.size == 1) {
                            TextButton(onClick = { onAddUnit(filteredProperties.first()) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("إضافة وحدة", "Add Unit"), color = colors.primaryAccent)
                            }
                        }
                    }
                }

                if (filteredAllUnits.isEmpty()) {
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
                        items = filteredAllUnits.chunked(2),
                        key = { pair -> pair.joinToString("_") { u -> u.id.toString() } }
                    ) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { unit ->
                                val prop = propMap[unit.propertyId]
                                val activeTenant = activeTenantByUnitId[unit.id]
                                val unitExpenses = expensesByUnitId[unit.id] ?: emptyList()
                                UnitGridCard(
                                    unit = unit,
                                    propertyName = prop?.name ?: "",
                                    activeTenant = activeTenant,
                                    unitExpenses = unitExpenses,
                                    currency = uiState.settings.currencySymbol,
                                    officeName = uiState.settings.officeName,
                                    onClick = {
                                        expandedPropertyId = null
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
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 16.dp + bottomClearance
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredProperties, key = { it.id }) { property ->
                    val allPropUnits = unitsByPropertyId[property.id] ?: emptyList()
                    val propUnits = if (unitStatusFilter == null) {
                        allPropUnits
                    } else {
                        allPropUnits.filter { it.statusEnum == unitStatusFilter }
                    }
                    val occupiedCount = allPropUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
                    val vacantCount = allPropUnits.count { it.statusEnum == UnitStatus.VACANT }
                    val maintenanceCount = allPropUnits.count { it.statusEnum == UnitStatus.MAINTENANCE }
                    val notEligibleCount = allPropUnits.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
                    val leasableCount = (allPropUnits.size - notEligibleCount).coerceAtLeast(0)
                    val totalUnits = allPropUnits.size
                    val rate = if (leasableCount > 0) {
                        (occupiedCount.toFloat() / leasableCount.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val isExpanded = expandedPropertyId == property.id

                    PropertyCard(
                        property = property,
                        units = propUnits,
                        activeTenantByUnitId = activeTenantByUnitId,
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
                        onToggleExpand = {
                            expandedPropertyId = if (isExpanded) null else property.id
                        },
                        onEditProperty = { onEditProperty(property) },
                        onDeleteProperty = { propertyToDelete = property },
                        onAddUnit = { onAddUnit(property) },
                        onEditUnit = onEditUnit,
                        onDeleteUnit = onDeleteUnit,
                        onAssignTenantToUnit = onAssignTenantToUnit,
                        onOpenUnitDetail = { unit ->
                            expandedPropertyId = null
                            onOpenUnitDetail(unit)
                        }
                    )
                }
            }
        }
    }
    }

    propertyToDelete?.let { prop ->
        AlertDialog(
            onDismissRequest = { propertyToDelete = null },
            containerColor = colors.surface,
            title = { Text(tr("حذف العقار", "Delete Property"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Text(
                    if (isEn) "Are you sure you want to delete \"${prop.name}\"? All associated units will be deleted."
                    else "هل أنت متأكد من حذف \"${prop.name}\"؟ سيتم حذف جميع الوحدات المرتبطة به.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProperty(prop)
                        propertyToDelete = null
                    }
                ) {
                    Text(tr("حذف", "Delete"), color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { propertyToDelete = null }) {
                    Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                }
            }
        )
    }
}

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

@Composable
private fun PropertyCard(
    property: PropertyEntity,
    units: List<UnitEntity>,
    activeTenantByUnitId: Map<Long, TenantEntity>,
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
    onToggleExpand: () -> Unit,
    onEditProperty: () -> Unit,
    onDeleteProperty: () -> Unit,
    onAddUnit: () -> Unit,
    onEditUnit: (UnitEntity) -> Unit,
    onDeleteUnit: (UnitEntity) -> Unit,
    onAssignTenantToUnit: (UnitEntity) -> Unit,
    onOpenUnitDetail: (UnitEntity) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val cardColors = resolvePropertyCardColors(property.cardColorEnum, colors)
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
                    .clickable(onClick = onToggleExpand)
                    .padding(16.dp)
                    .testTag("property_toggle_${property.id}")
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
                            testTagPrefix = "property_avatar_${property.id}"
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
                val routeActive = LocalRouteActive.current
                LaunchedEffect(routeActive) {
                    if (!routeActive) {
                        cardPillScrollState.scrollTo(0)
                    }
                }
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
                    if (notEligibleCount > 0) {
                        StatusPill(
                            text = if (isEn) "Ineligible: ${Formatters.formatCount(notEligibleCount)}" else "غير مؤهلة: $notEligibleCount",
                            containerColor = colors.surfaceSubtle,
                            contentColor = colors.textMuted,
                            borderColor = colors.border
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { occupancyRate },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = cardColors.accent,
                    trackColor = colors.progressTrack,
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onEditProperty, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Rounded.Edit, contentDescription = tr("تعديل العقار", "Edit Property"), tint = colors.textMuted, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onDeleteProperty, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف العقار", "Delete Property"), tint = colors.error, modifier = Modifier.size(20.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isExpanded) {
                                tr("إخفاء الوحدات", "Hide Units")
                            } else if (isEn) {
                                "Manage Units (${Formatters.formatCount(totalUnitsCount)})"
                            } else {
                                "إدارة الوحدات ($totalUnitsCount)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = cardColors.accent
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, cardColors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tr("تفاصيل العقار", "Property Details"),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = "${property.typeEnum.localizedLabel(lang)} • ${property.location.ifBlank { tr("الموقع غير محدد", "Location unspecified") }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isEn) {
                                    "Floors: ${Formatters.formatCount(property.floorsCount)} • Recorded units: ${Formatters.formatCount(totalUnitsCount)} of ${Formatters.formatCount(property.expectedUnitsCount)} • Vacant: ${Formatters.formatCount(vacantCount)}"
                                } else {
                                    "عدد الأدوار: ${property.floorsCount} • الوحدات المسجلة: $totalUnitsCount من ${property.expectedUnitsCount} • الشاغرة المتاحة: $vacantCount"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            if (property.notes.isNotBlank()) {
                                Text(
                                    text = if (isEn) "Notes: ${property.notes}" else "ملاحظات: ${property.notes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isEn) "Units & Apartments (${Formatters.formatCount(units.size)})" else "قائمة الشقق والوحدات (${units.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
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
                    } else {
                        units.forEach { unit ->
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
                                onEditUnit = { onEditUnit(unit) },
                                onDeleteUnit = { onDeleteUnit(unit) },
                                onAssignTenantToUnit = { onAssignTenantToUnit(unit) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitListItemCard(
    unit: UnitEntity,
    propertyName: String,
    activeTenant: TenantEntity?,
    unitExpenses: List<ExpenseEntity>,
    currency: String,
    officeName: String,
    onOpenDetail: () -> Unit,
    onEditUnit: () -> Unit,
    onDeleteUnit: () -> Unit,
    onAssignTenantToUnit: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val context = LocalContext.current
    val openMaintenanceCount = unitExpenses.count { it.statusEnum == ExpenseStatus.PENDING }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("unit_card_${unit.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            .background(colors.primaryAccent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MeetingRoom, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            if (isEn) "Unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}" else "وحدة ${unit.unitNumber}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isEn) {
                                "${formatFloorDisplay(unit.floor, lang)} • ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.localizedLabel(lang)})"
                            } else {
                                "الدور: ${unit.floor} • ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel})"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
                val statusStyle = unitStatusStyle(unit.statusEnum, colors)
                StatusPill(
                    text = unit.statusEnum.localizedLabel(lang),
                    containerColor = statusStyle.container,
                    contentColor = statusStyle.content,
                    borderColor = statusStyle.border
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeTenant != null) {
                    StatusPill(
                        text = if (isEn) "Tenant: ${activeTenant.fullName}" else "المستأجر: ${activeTenant.fullName}",
                        containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                        contentColor = colors.primaryAccent
                    )
                }
                if (unitExpenses.isNotEmpty()) {
                    StatusPill(
                        text = if (openMaintenanceCount > 0) {
                            if (isEn) "Open Maint. (${Formatters.formatCount(openMaintenanceCount)})" else "صيانة مفتوحة ($openMaintenanceCount)"
                        } else {
                            if (isEn) "Maint. Logs (${Formatters.formatCount(unitExpenses.size)})" else "سجلات صيانة (${unitExpenses.size})"
                        },
                        containerColor = if (openMaintenanceCount > 0) colors.errorContainer else colors.surfaceSubtle,
                        contentColor = if (openMaintenanceCount > 0) colors.error else colors.textMuted
                    )
                }
            }

            HorizontalDivider(color = colors.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (activeTenant != null) {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${activeTenant.primaryPhone}")))
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp).testTag("unit_call_${unit.id}")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = tr("اتصال", "Call"), tint = colors.primaryAccent, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("اتصال", "Call"), style = MaterialTheme.typography.labelMedium, color = colors.primaryAccent)
                        }
                        OutlinedButton(
                            onClick = {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = if (isEn) {
                                        "Hello ${activeTenant.fullName}, regarding unit ${unit.unitNumber} at $propertyName:"
                                    } else {
                                        "السلام عليكم ${activeTenant.fullName}، بخصوص وحدة ${unit.unitNumber} في $propertyName:"
                                    },
                                    targetPhone = activeTenant.primaryPhone
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.secondaryAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp).testTag("unit_whatsapp_${unit.id}")
                        ) {
                            WhatsAppIcon(contentDescription = tr("واتساب", "WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("واتساب", "WhatsApp"), style = MaterialTheme.typography.labelMedium, color = colors.secondaryAccent)
                        }
                    } else if (unit.statusEnum == UnitStatus.VACANT) {
                        OutlinedButton(
                            onClick = onAssignTenantToUnit,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp).testTag("unit_assign_${unit.id}")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("تسكين", "Assign"), style = MaterialTheme.typography.labelMedium, color = colors.primaryAccent)
                        }
                        IconButton(
                            onClick = {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = if (isEn) {
                                        "Unit ${unit.unitNumber} ($propertyName - ${formatFloorDisplay(unit.floor, lang)}) available for rent at ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.localizedLabel(lang)}) — ${officeName.ifBlank { "Aqar Plus" }}"
                                    } else {
                                        "وحدة رقم ${unit.unitNumber} ($propertyName - الدور ${unit.floor}) متاحة للإيجار بقيمة ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel}) — ${officeName.ifBlank { "Aqar Plus" }}"
                                    }
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            WhatsAppIcon(contentDescription = tr("مشاركة واتساب", "Share on WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (unit.statusEnum == UnitStatus.MAINTENANCE) Icons.Rounded.Build else Icons.Rounded.Block,
                                contentDescription = null,
                                tint = if (unit.statusEnum == UnitStatus.MAINTENANCE) colors.error else colors.textMuted,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = when (unit.statusEnum) {
                                    UnitStatus.MAINTENANCE -> tr("قيد الصيانة", "Under Maintenance")
                                    UnitStatus.NOT_ELIGIBLE -> tr("غير متاحة للتأجير", "Not Available for Lease")
                                    UnitStatus.OCCUPIED -> tr("مؤجرة (بدون عقد نشط)", "Occupied (No Active Lease)")
                                    UnitStatus.VACANT -> ""
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (unit.statusEnum == UnitStatus.MAINTENANCE) colors.error else colors.textMuted
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEditUnit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = tr("تعديل الوحدة", "Edit Unit"), tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDeleteUnit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف الوحدة", "Delete Unit"), tint = colors.error, modifier = Modifier.size(18.dp))
                    }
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
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primaryAccent.copy(alpha = 0.12f))
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = tr("اتصال", "Call"), tint = colors.primaryAccent, modifier = Modifier.size(17.dp))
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
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.secondaryAccent.copy(alpha = 0.14f))
                    ) {
                        WhatsAppIcon(contentDescription = tr("واتساب", "WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(17.dp))
                    }
                }
            } else if (unit.statusEnum == UnitStatus.VACANT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onAssignTenant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.primaryAccent),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text(tr("تسكين", "Assign"), style = MaterialTheme.typography.labelSmall, color = colors.primaryAccent)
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
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.secondaryAccent.copy(alpha = 0.14f))
                    ) {
                        WhatsAppIcon(contentDescription = tr("مشاركة واتساب", "Share WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                Text(
                    text = when (unit.statusEnum) {
                        UnitStatus.MAINTENANCE -> tr("قيد الصيانة حالياً", "Under Maintenance")
                        UnitStatus.NOT_ELIGIBLE -> tr("غير متاحة للتأجير", "Ineligible for Lease")
                        UnitStatus.OCCUPIED -> tr("وحدة مؤجرة", "Occupied Unit")
                        UnitStatus.VACANT -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unit.statusEnum == UnitStatus.MAINTENANCE) colors.error else colors.textMuted
                )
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

    val effectiveIsEdit = existing != null || (initialDraft?.targetRecordId != null)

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
        val initialSnap = restoredDraft?.snapshot ?: PropertyFormSchemaFactory.initialSnapshot(existing)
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

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FormRenderer(
            engine = engine,
            showStatusPill = initialDraft != null,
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
                        if (existing == null) {
                            val selectedType = PropertyType.entries.find {
                                it.name == snap.string(PropertyFormSchemaFactory.KEY_TYPE)
                            } ?: PropertyType.APARTMENT_BUILDING
                            val parsedFloors = (snap.intOrNull(PropertyFormSchemaFactory.KEY_FLOORS_COUNT) ?: 1).coerceIn(1, 200)
                            val parsedUnits = (snap.intOrNull(PropertyFormSchemaFactory.KEY_UNITS_COUNT) ?: 1).coerceIn(1, 2000)
                            val previewUnits = remember(selectedType, parsedFloors, parsedUnits) {
                                UnitNumberingHelper.generateOrganizedUnits(
                                    propertyId = 0L,
                                    propertyType = selectedType,
                                    floorsCount = parsedFloors,
                                    targetTotalUnits = parsedUnits
                                )
                            }
                            if (previewUnits.isNotEmpty()) {
                                val previewSample = previewUnits.take(8).joinToString(if (isEn) ", " else "، ") {
                                    formatUnitDisplayNumber(it.unitNumber, lang)
                                } + if (previewUnits.size > 8) " ... (+${previewUnits.size - 8})" else ""
                                Text(
                                    text = if (isEn) "Numbering preview (${Formatters.formatCount(previewUnits.size)} units): $previewSample"
                                    else "معاينة الترقيم (${previewUnits.size} وحدة): $previewSample",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryAccent,
                                    modifier = Modifier.testTag("property_units_preview_text")
                                )
                            }
                        }
                    }

                    PropertyFormSchemaFactory.KEY_APPEARANCE -> {
                        val imagePath = snap.string(PropertyFormSchemaFactory.KEY_IMAGE_PATH)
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
                                        testTagPrefix = "property_form_avatar"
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitFormSheet(
    propertyId: Long,
    existing: UnitEntity?,
    existingUnitsInProperty: List<UnitEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (UnitEntity) -> Unit
) {
    val lang = LocalAppLanguage.current
    val colors = AppColors.current
    val unitNumberFocus = remember { FocusRequester() }
    val floorFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    var unitNumber by remember { mutableStateOf(existing?.unitNumber ?: "") }
    var floor by remember { mutableStateOf(existing?.floor ?: if (lang == "en") "1st" else "الأول") }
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
                nextFocusRequester = floorFocus,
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

            EmeraldTextField(
                value = floor,
                onValueChange = { floor = it },
                label = tr("الدور", "Floor"),
                placeholder = tr("الأرضي / الأول / الثاني", "Ground / 1st / 2nd"),
                leadingIcon = Icons.Rounded.Layers,
                imeAction = ImeAction.Next,
                focusRequester = floorFocus,
                nextFocusRequester = rentFocus,
                testTag = "unit_floor_input"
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
                                    floor = floor.trim().ifBlank { if (lang == "en") "1st" else "الأول" },
                                    status = status.name,
                                    rentAmount = parsedRent,
                                    rentBasis = rentBasis.name,
                                    notes = notes.trim()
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
