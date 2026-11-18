package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.WhatsAppIcon
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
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
    onOpenUnitDetail: (UnitEntity) -> Unit
) {
    val colors = AppColors.current
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }
    var unitStatusFilter by remember { mutableStateOf<UnitStatus?>(null) }
    var expandedPropertyId by remember(uiState.properties) {
        mutableStateOf<Long?>(uiState.properties.firstOrNull()?.id)
    }
    var propertyToDelete by remember { mutableStateOf<PropertyEntity?>(null) }

    val filteredProperties = remember(uiState.properties, uiState.units, searchQuery) {
        if (searchQuery.isBlank()) uiState.properties
        else uiState.properties.filter { prop ->
            prop.name.contains(searchQuery, ignoreCase = true) ||
                prop.location.contains(searchQuery, ignoreCase = true) ||
                uiState.units.any { u -> u.propertyId == prop.id && u.unitNumber.contains(searchQuery, ignoreCase = true) }
        }
    }

    val filteredAllUnits = remember(uiState.units, uiState.properties, uiState.tenants, searchQuery, unitStatusFilter) {
        val propMap = uiState.properties.associateBy { it.id }
        uiState.units.filter { unit ->
            val matchesStatus = unitStatusFilter == null || unit.statusEnum == unitStatusFilter
            val tenant = uiState.tenants.find { it.unitId == unit.id && it.isActive }
            val propName = propMap[unit.propertyId]?.name ?: ""
            val matchesQuery = searchQuery.isBlank() ||
                unit.unitNumber.contains(searchQuery, ignoreCase = true) ||
                propName.contains(searchQuery, ignoreCase = true) ||
                (tenant?.fullName?.contains(searchQuery, ignoreCase = true) == true)
            matchesStatus && matchesQuery
        }
    }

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
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.weight(1f)
            ) {
                val searchFocusManager = LocalFocusManager.current
                val searchKeyboard = LocalSoftwareKeyboardController.current
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text("بحث بالعقار أو رقم الوحدة أو المستأجر...", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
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
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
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
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(4.dp))
                Text("عقار", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }

        // View Mode Toggle (List / Grid) & Unit Filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = !isGridView,
                    onClick = { isGridView = false },
                    label = { Text("قائمة", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(Icons.Rounded.ViewAgenda, contentDescription = "عرض قائمة", modifier = Modifier.size(16.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = colors.onPrimary,
                        selectedLeadingIconColor = colors.onPrimary,
                        labelColor = colors.textPrimary
                    ),
                    modifier = Modifier.testTag("units_view_list")
                )
                FilterChip(
                    selected = isGridView,
                    onClick = { isGridView = true },
                    label = { Text("شبكة", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(Icons.Rounded.GridView, contentDescription = "عرض شبكة", modifier = Modifier.size(16.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = colors.onPrimary,
                        selectedLeadingIconColor = colors.onPrimary,
                        labelColor = colors.textPrimary
                    ),
                    modifier = Modifier.testTag("units_view_grid")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = unitStatusFilter == UnitStatus.VACANT,
                    onClick = {
                        unitStatusFilter = if (unitStatusFilter == UnitStatus.VACANT) null else UnitStatus.VACANT
                        if (unitStatusFilter != null && !isGridView) isGridView = true
                    },
                    label = { Text("الشاغرة", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.amberBackground,
                        selectedLabelColor = colors.amberText,
                        labelColor = colors.textMuted
                    )
                )
                FilterChip(
                    selected = unitStatusFilter == UnitStatus.OCCUPIED,
                    onClick = {
                        unitStatusFilter = if (unitStatusFilter == UnitStatus.OCCUPIED) null else UnitStatus.OCCUPIED
                        if (unitStatusFilter != null && !isGridView) isGridView = true
                    },
                    label = { Text("المؤجرة", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.successBg,
                        selectedLabelColor = colors.successText,
                        labelColor = colors.textMuted
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredProperties.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.Apartment,
                    title = "لا توجد عقارات مسجلة",
                    subtitle = "أضف أول عقار أو مبنى ثم أضف الشقق والوحدات التابعة له لمتابعة الإشغال والإيجار.",
                    actionLabel = "إضافة عقار جديد",
                    onActionClick = onAddProperty
                )
            }
        } else if (isGridView) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "شبكة الوحدات (${filteredAllUnits.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        if (filteredProperties.size == 1) {
                            TextButton(onClick = { onAddUnit(filteredProperties.first()) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("إضافة وحدة", color = colors.primary)
                            }
                        }
                    }
                }

                if (filteredAllUnits.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.MeetingRoom,
                            title = "لا توجد وحدات مطابقة",
                            subtitle = "جرّب تغيير الفلتر أو إضافة وحدة جديدة داخل أحد العقارات.",
                            actionLabel = if (filteredProperties.isNotEmpty()) "إضافة وحدة" else null,
                            onActionClick = filteredProperties.firstOrNull()?.let { p -> { onAddUnit(p) } }
                        )
                    }
                } else {
                    items(filteredAllUnits.chunked(2)) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { unit ->
                                val prop = uiState.properties.find { it.id == unit.propertyId }
                                val activeTenant = uiState.tenants.find { it.unitId == unit.id && it.isActive }
                                val unitExpenses = uiState.expenses.filter { it.unitId == unit.id }
                                UnitGridCard(
                                    unit = unit,
                                    propertyName = prop?.name ?: "",
                                    activeTenant = activeTenant,
                                    unitExpenses = unitExpenses,
                                    currency = uiState.settings.currencySymbol,
                                    officeName = uiState.settings.officeName,
                                    onClick = { onOpenUnitDetail(unit) },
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredProperties, key = { it.id }) { property ->
                    val propUnits = uiState.units.filter {
                        it.propertyId == property.id && (unitStatusFilter == null || it.statusEnum == unitStatusFilter)
                    }
                    val allPropUnits = uiState.units.filter { it.propertyId == property.id }
                    val occupiedCount = allPropUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
                    val totalUnits = allPropUnits.size
                    val rate = if (totalUnits > 0) occupiedCount.toFloat() / totalUnits else 0f
                    val isExpanded = expandedPropertyId == property.id

                    PropertyCard(
                        property = property,
                        units = propUnits,
                        tenants = uiState.tenants,
                        expenses = uiState.expenses,
                        occupiedCount = occupiedCount,
                        totalUnitsCount = totalUnits,
                        occupancyRate = rate,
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
                        onOpenUnitDetail = onOpenUnitDetail
                    )
                }
            }
        }
    }

    propertyToDelete?.let { prop ->
        AlertDialog(
            onDismissRequest = { propertyToDelete = null },
            containerColor = colors.surface,
            title = { Text("حذف العقار", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Text(
                    "هل أنت متأكد من حذف \"${prop.name}\"؟ سيتم حذف جميع الوحدات المرتبطة به.",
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
                    Text("حذف", color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { propertyToDelete = null }) {
                    Text("إلغاء", color = colors.textMuted)
                }
            }
        )
    }
}

@Composable
private fun PropertyCard(
    property: PropertyEntity,
    units: List<UnitEntity>,
    tenants: List<TenantEntity>,
    expenses: List<ExpenseEntity>,
    occupiedCount: Int,
    totalUnitsCount: Int,
    occupancyRate: Float,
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
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, if (isExpanded) colors.primary.copy(alpha = 0.45f) else colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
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
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apartment,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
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
                                    text = property.location.ifBlank { "غير محدد" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    StatusPill(
                        text = property.typeEnum.arabicLabel,
                        containerColor = colors.primary.copy(alpha = 0.1f),
                        contentColor = colors.primary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الوحدات المسجلة: $totalUnitsCount / ${property.expectedUnitsCount}  •  مؤجرة: $occupiedCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                    Text(
                        text = "${(occupancyRate * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { occupancyRate },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = colors.primary,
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
                            Icon(Icons.Rounded.Edit, contentDescription = "تعديل العقار", tint = colors.textMuted, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onDeleteProperty, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف العقار", tint = colors.error, modifier = Modifier.size(20.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isExpanded) "إخفاء الوحدات" else "إدارة الوحدات ($totalUnitsCount)",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = colors.primary
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.canvasBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "قائمة الشقق والوحدات",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        OutlinedButton(
                            onClick = onAddUnit,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("add_unit_btn_${property.id}")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إضافة وحدة", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        }
                    }

                    if (units.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "لا توجد وحدات مضافة بعد لهذا العقار. اضغط على \"إضافة وحدة\" لبدء التسجيل.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        units.forEach { unit ->
                            val activeTenant = tenants.find { it.unitId == unit.id && it.isActive }
                            val unitExpenses = expenses.filter { it.unitId == unit.id }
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
                            .background(colors.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MeetingRoom, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("وحدة ${unit.unitNumber}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text(
                            text = "الدور: ${unit.floor} • ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
                StatusPill(
                    text = unit.statusEnum.arabicLabel,
                    containerColor = if (unit.statusEnum == UnitStatus.OCCUPIED) colors.successBg else colors.amberBackground,
                    contentColor = if (unit.statusEnum == UnitStatus.OCCUPIED) colors.successText else colors.amberText,
                    borderColor = if (unit.statusEnum == UnitStatus.OCCUPIED) colors.successBorder else colors.amberBorder
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeTenant != null) {
                    StatusPill(
                        text = "المستأجر: ${activeTenant.fullName}",
                        containerColor = colors.primary.copy(alpha = 0.1f),
                        contentColor = colors.primary
                    )
                }
                if (unitExpenses.isNotEmpty()) {
                    StatusPill(
                        text = if (openMaintenanceCount > 0) "صيانة مفتوحة ($openMaintenanceCount)" else "سجلات صيانة (${unitExpenses.size})",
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
                            border = BorderStroke(1.dp, colors.primary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp).testTag("unit_call_${unit.id}")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = "اتصال", tint = colors.primary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("اتصال", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                        }
                        OutlinedButton(
                            onClick = {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = "السلام عليكم ${activeTenant.fullName}، بخصوص وحدة ${unit.unitNumber} في $propertyName:",
                                    targetPhone = activeTenant.primaryPhone
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.secondary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp).testTag("unit_whatsapp_${unit.id}")
                        ) {
                            WhatsAppIcon(contentDescription = "واتساب", tint = colors.secondary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("واتساب", style = MaterialTheme.typography.labelMedium, color = colors.secondary)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onAssignTenantToUnit,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تسكين", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                        }
                        IconButton(
                            onClick = {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = "وحدة رقم ${unit.unitNumber} ($propertyName - الدور ${unit.floor}) متاحة للإيجار بقيمة ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel}) — ${officeName.ifBlank { "Aqar Plus" }}"
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            WhatsAppIcon(contentDescription = "مشاركة واتساب", tint = colors.secondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEditUnit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "تعديل الوحدة", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDeleteUnit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الوحدة", tint = colors.error, modifier = Modifier.size(18.dp))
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
                    text = "وحدة ${unit.unitNumber}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = unit.statusEnum.arabicLabel,
                    containerColor = if (unit.statusEnum == UnitStatus.OCCUPIED) colors.successBg else colors.amberBackground,
                    contentColor = if (unit.statusEnum == UnitStatus.OCCUPIED) colors.successText else colors.amberText,
                    borderColor = if (unit.statusEnum == UnitStatus.OCCUPIED) colors.successBorder else colors.amberBorder
                )
            }

            Text(
                text = propertyName.ifBlank { "عقار" },
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = Formatters.formatAmount(unit.rentAmount, currency),
                style = MaterialTheme.typography.titleMedium,
                color = colors.primary,
                fontWeight = FontWeight.ExtraBold
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(14.dp))
                Text(
                    text = activeTenant?.fullName ?: "بدون مستأجر",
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
                        text = if (openMaintenanceCount > 0) "$openMaintenanceCount صيانة مفتوحة" else "${unitExpenses.size} صيانة",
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
                            .background(colors.primary.copy(alpha = 0.1f))
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "اتصال", tint = colors.primary, modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = {
                            ReportExporter.shareTextToWhatsApp(
                                context = context,
                                message = "السلام عليكم ${activeTenant.fullName}، بخصوص وحدة ${unit.unitNumber}:",
                                targetPhone = activeTenant.primaryPhone
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.secondary.copy(alpha = 0.12f))
                    ) {
                        WhatsAppIcon(contentDescription = "واتساب", tint = colors.secondary, modifier = Modifier.size(17.dp))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onAssignTenant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.primary),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("تسكين", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                    }
                    IconButton(
                        onClick = {
                            ReportExporter.shareTextToWhatsApp(
                                context = context,
                                message = "وحدة ${unit.unitNumber} ($propertyName) متاحة للإيجار بسعر ${Formatters.formatAmount(unit.rentAmount, currency)} — ${officeName.ifBlank { "Aqar Plus" }}"
                            )
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.secondary.copy(alpha = 0.12f))
                    ) {
                        WhatsAppIcon(contentDescription = "مشاركة واتساب", tint = colors.secondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertyFormSheet(
    existing: PropertyEntity?,
    onDismiss: () -> Unit,
    onSave: (PropertyEntity) -> Unit
) {
    val colors = AppColors.current
    val nameFocus = remember { FocusRequester() }
    val locationFocus = remember { FocusRequester() }
    val unitsCountFocus = remember { FocusRequester() }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var location by remember { mutableStateOf(existing?.location ?: "") }
    var selectedType by remember { mutableStateOf(existing?.typeEnum ?: PropertyType.APARTMENT_BUILDING) }
    var unitsCountText by remember { mutableStateOf(existing?.expectedUnitsCount?.toString() ?: "4") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            Text(
                text = if (existing == null) "إضافة عقار جديد" else "تعديل بيانات العقار",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = "اسم العقار",
                placeholder = "مثال: برج النخيل السكني",
                required = true,
                leadingIcon = Icons.Rounded.Apartment,
                imeAction = ImeAction.Next,
                focusRequester = nameFocus,
                nextFocusRequester = locationFocus,
                testTag = "property_name_input"
            )

            EmeraldTextField(
                value = location,
                onValueChange = { location = it },
                label = "الموقع / العنوان",
                placeholder = "المدينة - الحي",
                leadingIcon = Icons.Rounded.LocationOn,
                imeAction = ImeAction.Next,
                focusRequester = locationFocus,
                nextFocusRequester = unitsCountFocus,
                testTag = "property_location_input"
            )

            EmeraldDropdownSelector(
                label = "نوع العقار",
                selectedText = selectedType.arabicLabel,
                options = PropertyType.entries,
                optionLabel = { it.arabicLabel },
                onSelect = { selectedType = it },
                leadingIcon = Icons.Rounded.HomeWork
            )

            EmeraldTextField(
                value = unitsCountText,
                onValueChange = { if (it.all { ch -> ch.isDigit() }) unitsCountText = it },
                label = "عدد الشقق / الفلل",
                placeholder = "4",
                keyboardType = KeyboardType.Number,
                leadingIcon = Icons.Rounded.MeetingRoom,
                imeAction = ImeAction.Done,
                focusRequester = unitsCountFocus,
                testTag = "property_units_count_input"
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
            }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "يرجى إدخال اسم العقار"
                    } else {
                        onSave(
                            PropertyEntity(
                                id = existing?.id ?: 0,
                                name = name.trim(),
                                location = location.trim(),
                                propertyType = selectedType.name,
                                expectedUnitsCount = unitsCountText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                createdAt = existing?.createdAt ?: System.currentTimeMillis()
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_property_button")
            ) {
                Text("حفظ العقار", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitFormSheet(
    propertyId: Long,
    existing: UnitEntity?,
    onDismiss: () -> Unit,
    onSave: (UnitEntity) -> Unit
) {
    val colors = AppColors.current
    val unitNumberFocus = remember { FocusRequester() }
    val floorFocus = remember { FocusRequester() }
    val rentFocus = remember { FocusRequester() }

    var unitNumber by remember { mutableStateOf(existing?.unitNumber ?: "") }
    var floor by remember { mutableStateOf(existing?.floor ?: "الأول") }
    var status by remember { mutableStateOf(existing?.statusEnum ?: UnitStatus.VACANT) }
    var rentAmountText by remember { mutableStateOf(existing?.rentAmount?.toInt()?.toString() ?: "") }
    var rentBasis by remember { mutableStateOf(existing?.rentBasisEnum ?: RentBasis.ANNUAL) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            Text(
                text = if (existing == null) "إضافة وحدة / شقة جديدة" else "تعديل تفاصيل الوحدة",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = unitNumber,
                onValueChange = { unitNumber = it; errorMsg = null },
                label = "رقم الشقة / الوحدة",
                placeholder = "مثال: 101 أو فيلا 3",
                required = true,
                leadingIcon = Icons.Rounded.MeetingRoom,
                imeAction = ImeAction.Next,
                focusRequester = unitNumberFocus,
                nextFocusRequester = floorFocus,
                testTag = "unit_number_input"
            )

            EmeraldTextField(
                value = floor,
                onValueChange = { floor = it },
                label = "الدور",
                placeholder = "الأرضي / الأول / الثاني",
                leadingIcon = Icons.Rounded.Layers,
                imeAction = ImeAction.Next,
                focusRequester = floorFocus,
                nextFocusRequester = rentFocus,
                testTag = "unit_floor_input"
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmeraldDropdownSelector(
                    label = "الحالة",
                    selectedText = status.arabicLabel,
                    options = UnitStatus.entries,
                    optionLabel = { it.arabicLabel },
                    onSelect = { status = it },
                    modifier = Modifier.weight(1f)
                )
                EmeraldDropdownSelector(
                    label = "دورة التسعير",
                    selectedText = rentBasis.arabicLabel,
                    options = RentBasis.entries,
                    optionLabel = { it.arabicLabel },
                    onSelect = { rentBasis = it },
                    modifier = Modifier.weight(1f)
                )
            }

            EmeraldTextField(
                value = rentAmountText,
                onValueChange = { rentAmountText = it; errorMsg = null },
                label = "القيمة الإيجارية",
                placeholder = "35000",
                required = true,
                keyboardType = KeyboardType.Decimal,
                leadingIcon = Icons.Rounded.Payments,
                imeAction = ImeAction.Done,
                focusRequester = rentFocus,
                testTag = "unit_rent_input"
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
            }

            Button(
                onClick = {
                    val parsedRent = rentAmountText.toDoubleOrNull()
                    if (unitNumber.isBlank() || parsedRent == null || parsedRent <= 0.0) {
                        errorMsg = "يرجى إدخال رقم الوحدة وقيمة إيجارية صحيحة"
                    } else {
                        onSave(
                            UnitEntity(
                                id = existing?.id ?: 0,
                                propertyId = existing?.propertyId ?: propertyId,
                                unitNumber = unitNumber.trim(),
                                floor = floor.trim().ifBlank { "الأرضي" },
                                status = status.name,
                                rentAmount = parsedRent,
                                rentBasis = rentBasis.name
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_unit_button")
            ) {
                Text("حفظ الوحدة", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
    }
}
