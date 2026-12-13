package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.BalanceResolutionResult
import com.example.domain.payments.ClaimObligationGroup
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.TimeStatusRefreshHelper
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.resolvePropertyCardColors
import com.example.utils.Formatters
import com.example.utils.ReportExporter

@Composable
fun TenantsScreen(
    uiState: MainUiState,
    onAddTenantClick: () -> Unit,
    onOpenTenantDetail: (TenantEntity) -> Unit,
    onOpenContractsArchive: () -> Unit = {},
    isRouteActive: Boolean = true
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchVisible by rememberSaveable { mutableStateOf(false) }
    var selectedPropertyFilterId by rememberSaveable { mutableStateOf<Long?>(null) }
    var sortByProperty by rememberSaveable { mutableStateOf(false) }
    var showPropertyFilterMenu by remember { mutableStateOf(false) }
    var pullDownAccumulated by remember { mutableFloatStateOf(0f) }
    var filterMode by rememberSaveable { mutableStateOf("ALL") }
    val listState = rememberLazyListState()
    val emptyScrollState = rememberScrollState()
    val filterRowScrollState = rememberScrollState()

    val pullToSearchConnection = remember(listState, emptyScrollState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && pullDownAccumulated > 0f) {
                    pullDownAccumulated = 0f
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val atListTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                val atEmptyTop = emptyScrollState.value == 0
                if (available.y > 0f && consumed.y == 0f && (atListTop || atEmptyTop)) {
                    pullDownAccumulated += available.y
                    if (pullDownAccumulated >= 18f) {
                        isSearchVisible = true
                    }
                } else if (available.y <= 0f) {
                    pullDownAccumulated = 0f
                }
                return Offset.Zero
            }
        }
    }

    val timeRefreshSnapshot by TimeStatusRefreshHelper.refreshStateFlow.collectAsStateWithLifecycle()
    val unitsById = remember(uiState.units) { uiState.units.associateBy { it.id } }
    val propertiesById = remember(uiState.properties) { uiState.properties.associateBy { it.id } }
    val installmentsByTenantId = remember(uiState.hasPrecomputedTenantProgress, uiState.scheduledInstallments) {
        if (uiState.hasPrecomputedTenantProgress) emptyMap()
        else uiState.scheduledInstallments.groupBy { it.tenantId }
    }
    val paymentsByTenantId = remember(uiState.hasPrecomputedTenantProgress, uiState.payments) {
        if (uiState.hasPrecomputedTenantProgress) emptyMap()
        else uiState.payments.groupBy { it.tenantId }
    }
    val activeLegalCountByTenantId = remember(
        uiState.hasPrecomputedTenantProgress,
        uiState.activeLegalCountByTenantId,
        uiState.legalActions
    ) {
        if (uiState.hasPrecomputedTenantProgress) {
            uiState.activeLegalCountByTenantId
        } else {
            val counts = HashMap<Long, Int>()
            for (action in uiState.legalActions) {
                val tid = action.tenantId ?: continue
                if (!action.isClosed) {
                    counts[tid] = (counts[tid] ?: 0) + 1
                }
            }
            counts
        }
    }

    val nowMillis = remember(
        uiState.tenants,
        timeRefreshSnapshot.sequence,
        timeRefreshSnapshot.localDateIso,
        timeRefreshSnapshot.timeZoneId
    ) { System.currentTimeMillis() }
    val thirtyDaysMillis = 30L * 86_400_000L

    val filteredTenants = remember(
        uiState.tenants,
        searchQuery,
        selectedPropertyFilterId,
        sortByProperty,
        filterMode,
        nowMillis,
        unitsById,
        propertiesById
    ) {
        val base = uiState.tenants.filter { tenant ->
            val matchesSearch = searchQuery.isBlank() ||
                tenant.fullName.contains(searchQuery, ignoreCase = true) ||
                tenant.allPhones.any { it.contains(searchQuery) } ||
                tenant.nationalIdNumber.contains(searchQuery, ignoreCase = true) ||
                tenant.ejarContractNumber.contains(searchQuery, ignoreCase = true)
            val matchesProperty = selectedPropertyFilterId == null ||
                selectedPropertyFilterId in tenant.allPropertyIds(unitsById)
            val isArchived = !tenant.isActive || tenant.evictedAtMillis != null || tenant.leaseEndMillis < nowMillis
            val isExpiringSoon = tenant.isActive &&
                tenant.leaseEndMillis >= nowMillis &&
                tenant.leaseEndMillis <= nowMillis + thirtyDaysMillis
            val matchesFilter = when (filterMode) {
                "ACTIVE" -> tenant.isActive && tenant.leaseEndMillis >= nowMillis
                "EXPIRING_SOON" -> isExpiringSoon
                "ARCHIVED" -> isArchived
                else -> true
            }
            matchesSearch && matchesProperty && matchesFilter
        }
        when {
            sortByProperty -> base.sortedWith(
                compareBy<TenantEntity>(
                    { t ->
                        val propId = t.propertyId ?: t.allUnitIds.firstNotNullOfOrNull { unitsById[it]?.propertyId }
                        propertiesById[propId]?.name ?: "\uFFFF"
                    },
                    { t -> t.fullName }
                )
            )
            filterMode == "EXPIRING_SOON" -> base.sortedBy { it.leaseEndMillis }
            else -> base
        }
    }

    val selectedFilterPropName = selectedPropertyFilterId?.let { propertiesById[it]?.name }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
            .nestedScroll(pullToSearchConnection)
            .testTag("tenants_screen_root")
    ) {
        AnimatedVisibility(
            visible = isSearchVisible || searchQuery.isNotBlank() || selectedPropertyFilterId != null || sortByProperty
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            Text(
                                tr("بحث بالاسم أو رقم الجوال...", "Search by name or phone..."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted)
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    searchQuery = ""
                                    selectedPropertyFilterId = null
                                    sortByProperty = false
                                    showPropertyFilterMenu = false
                                    isSearchVisible = false
                                    pullDownAccumulated = 0f
                                    searchKeyboard?.hide()
                                    searchFocusManager.clearFocus()
                                },
                                modifier = Modifier.testTag("tenants_search_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = tr("إغلاق البحث", "Close search"),
                                    tint = colors.textMuted
                                )
                            }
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tenants_search_input")
                    )
                }

                Box {
                    val isFilterActive = selectedPropertyFilterId != null || sortByProperty
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isFilterActive) colors.primaryAccent.copy(alpha = 0.14f) else colors.fieldContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isFilterActive) colors.primaryAccent else colors.inputBorder
                        ),
                        modifier = Modifier.size(54.dp)
                    ) {
                        IconButton(
                            onClick = { showPropertyFilterMenu = true },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("tenants_property_filter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = tr("الفرز حسب العمارة", "Filter & Sort by Property"),
                                tint = if (isFilterActive) colors.primaryAccent else colors.textPrimary
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showPropertyFilterMenu,
                        onDismissRequest = { showPropertyFilterMenu = false },
                        modifier = Modifier.background(colors.surface)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FilterList,
                                        contentDescription = null,
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = tr("ترتيب حسب العمارة", "Sort by Building"),
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (sortByProperty) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            onClick = {
                                sortByProperty = !sortByProperty
                                showPropertyFilterMenu = false
                            },
                            modifier = Modifier.testTag("tenants_property_sort_toggle")
                        )
                        HorizontalDivider(color = colors.border)
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Apartment,
                                        contentDescription = null,
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = tr("جميع العمائر والعقارات", "All Properties"),
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selectedPropertyFilterId == null) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            onClick = {
                                selectedPropertyFilterId = null
                                showPropertyFilterMenu = false
                            },
                            modifier = Modifier.testTag("tenants_property_filter_all")
                        )
                        uiState.properties.forEach { prop ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = prop.name,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (selectedPropertyFilterId == prop.id) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                onClick = {
                                    selectedPropertyFilterId = prop.id
                                    showPropertyFilterMenu = false
                                },
                                modifier = Modifier.testTag("tenants_property_filter_${prop.id}")
                            )
                        }
                    }
                }
            }
        }

        if (selectedFilterPropName != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.primaryAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { selectedPropertyFilterId = null }
                        .testTag("tenants_selected_property_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Apartment, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(14.dp))
                        Text(
                            text = selectedFilterPropName,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primaryAccent
                        )
                        Icon(Icons.Rounded.Close, contentDescription = tr("مسح الفرز", "Clear filter"), tint = colors.primaryAccent, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(filterRowScrollState)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "ALL" to tr("الكل", "All"),
                "ACTIVE" to tr("عقود نشطة", "Active Leases"),
                "EXPIRING_SOON" to tr("قريبة الانتهاء", "Expiring Soon"),
                "ARCHIVED" to tr("العقود المؤرشفة", "Archived Contracts")
            ).forEach { (key, label) ->
                FilterChip(
                    selected = filterMode == key,
                    onClick = { filterMode = key },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    colors = emeraldFilterChipColors(),
                    border = emeraldFilterChipBorder(filterMode == key),
                    modifier = Modifier.testTag("tenants_filter_${key.lowercase()}")
                )
            }
        }

        if (filterMode == "ARCHIVED") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceSubtle,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenContractsArchive)
                    .testTag("tenants_open_full_archive_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tr("إدارة وتجديد الأرشيف الكامل للعقود", "Manage & Renew Full Contracts Archive"),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.primaryAccent
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredTenants.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(emptyScrollState)
                    .padding(16.dp)
                    .testTag("tenants_empty_list")
            ) {
                EmptyStateCard(
                    icon = Icons.Rounded.People,
                    title = when (filterMode) {
                        "ARCHIVED" -> tr("لا توجد عقود مؤرشفة", "No Archived Contracts")
                        "EXPIRING_SOON" -> tr("لا توجد عقود قريبة الانتهاء", "No Expiring Soon Leases")
                        else -> tr("لا يوجد مستأجرون", "No Tenants Found")
                    },
                    subtitle = when (filterMode) {
                        "ARCHIVED" -> tr("ستظهر العقود المنتهية أو المخلاة أو المؤرشفة هنا لسهولة الرجوع إليها.", "Ended, vacated, or expired leases will appear here for easy reference.")
                        "EXPIRING_SOON" -> tr("ستظهر هنا العقود النشطة التي تنتهي خلال 30 يوماً.", "Active contracts ending within 30 days will appear here.")
                        else -> tr(
                            "أضف مستأجراً واربطه بوحدة عقارية مع جدولة الدفعات والرسوم والمستندات.",
                            "Add a tenant and link them to a unit with payment schedules, fees, and documents."
                        )
                    },
                    actionLabel = if (filterMode == "ARCHIVED" || filterMode == "EXPIRING_SOON") null else tr("إضافة مستأجر جديد", "Add New Tenant"),
                    onActionClick = if (filterMode == "ARCHIVED" || filterMode == "EXPIRING_SOON") null else onAddTenantClick
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("tenants_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredTenants, key = { it.id }) { tenant ->
                    val linkedUnits = tenant.allUnitIds.mapNotNull { uid -> unitsById[uid] }
                    val resolvedPropId = tenant.propertyId ?: linkedUnits.firstOrNull()?.propertyId
                    val property = resolvedPropId?.let { id -> propertiesById[id] }
                    val progress = if (uiState.hasPrecomputedTenantProgress) {
                        uiState.tenantScheduleProgressById[tenant.id]
                    } else {
                        computeTenantScheduleProgress(
                            tenantId = tenant.id,
                            installments = installmentsByTenantId[tenant.id].orEmpty(),
                            payments = paymentsByTenantId[tenant.id].orEmpty(),
                            balanceResolution = uiState.balanceResolution
                        )
                    }
                    val activeLegalCount = activeLegalCountByTenantId[tenant.id] ?: 0
                    TenantCard(
                        tenant = tenant,
                        linkedUnits = linkedUnits,
                        property = property,
                        currency = uiState.settings.currencySymbol,
                        scheduleProgress = progress,
                        activeLegalCount = activeLegalCount,
                        nowMillis = nowMillis,
                        onClick = { onOpenTenantDetail(tenant) }
                    )
                }
            }
        }
    }
}

internal fun computeTenantScheduleProgress(
    tenantId: Long,
    installments: List<ScheduledInstallmentEntity>,
    payments: List<PaymentEntity>,
    balanceResolution: BalanceResolutionResult? = null
): Pair<Int, Int>? {
    val tenantInstallments = installments.filter { it.tenantId == tenantId }
    val tenantPayments = payments.filter { it.tenantId == tenantId }
    val resolvedBalance = balanceResolution ?: PaymentClaimBalanceResolver.resolve(
        installments = tenantInstallments,
        payments = tenantPayments,
        transactions = emptyList()
    )
    val activeRentInstallments = resolvedBalance.rentInstallmentBalances.filter { ib ->
        ib.installment.tenantId == tenantId && !ib.isCancelled
    }
    if (activeRentInstallments.isNotEmpty()) {
        val paid = activeRentInstallments.count { ib ->
            !ib.isPendingReview &&
                ib.expectedHalalas > 0L &&
                ib.effectiveCollectedHalalas >= ib.expectedHalalas &&
                ib.remainingHalalas == 0L
        }
        return paid to activeRentInstallments.size
    }
    val installmentsById = tenantInstallments.filter { it.id > 0L }.associateBy { it.id }
    val seenLinkedInstallments = HashSet<Long>()
    val legacyContractClaims = resolvedBalance.claimBalances.filter { cb ->
        val payment = cb.payment
        payment.tenantId == tenantId &&
            payment.categoryEnum == PaymentCategory.RENT &&
            cb.obligationGroup != ClaimObligationGroup.REVERSED_OR_CANCELLED &&
            !cb.isDisplayOnlyConflict &&
            cb.linkedInstallmentId?.let { resolvedBalance.installmentBalanceFor(it)?.isCancelled == true } != true &&
            PaymentBondClassifier.classifyPayment(
                payment = payment,
                installmentsById = installmentsById
            ).isContractInstallment
    }.filter { cb ->
        val instId = cb.linkedInstallmentId
        if (instId != null && instId > 0L) seenLinkedInstallments.add(instId) else true
    }
    if (legacyContractClaims.isNotEmpty()) {
        val paid = legacyContractClaims.count { cb ->
            val isPendingReview = cb.linkedInstallmentId?.let {
                resolvedBalance.installmentBalanceFor(it)?.isPendingReview == true
            } ?: false
            !isPendingReview &&
                cb.effectiveExpectedHalalas > 0L &&
                cb.effectiveCollectedHalalas >= cb.effectiveExpectedHalalas &&
                cb.effectiveRemainingHalalas == 0L
        }
        return paid to legacyContractClaims.size
    }
    return null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TenantCard(
    tenant: TenantEntity,
    linkedUnits: List<UnitEntity>,
    property: PropertyEntity?,
    currency: String,
    scheduleProgress: Pair<Int, Int>?,
    activeLegalCount: Int = 0,
    nowMillis: Long,
    onClick: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val cardColors = resolvePropertyCardColors(
        colorEnum = property?.cardColorEnum ?: PropertyCardColor.DEFAULT,
        palette = colors
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardColors.container,
        border = BorderStroke(1.dp, cardColors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("tenant_card_${tenant.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(cardColors.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (tenant.isCompany) {
                            Icon(
                                imageVector = Icons.Rounded.Business,
                                contentDescription = tr("شركة", "Company"),
                                tint = cardColors.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = tenant.fullName.take(1),
                                style = MaterialTheme.typography.titleLarge,
                                color = cardColors.accent
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tenant.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (property != null && property.imagePath.isNotBlank()) {
                                PropertyAvatar(
                                    imagePath = property.imagePath,
                                    accentColor = cardColors.accent,
                                    contentDescription = property.name,
                                    size = 18.dp,
                                    cornerRadius = 5.dp,
                                    propertyType = property.typeEnum
                                )
                            }
                            Text(
                                text = buildString {
                                    append(property?.name ?: lLang(lang, "بدون عقار", "No Property"))
                                    if (linkedUnits.isNotEmpty()) {
                                        val joinedNumbers = linkedUnits.joinToString(if (lang == "en") ", " else "، ") { u ->
                                            formatUnitDisplayNumber(u.unitNumber, lang)
                                        }
                                        val unitLabel = if (linkedUnits.size > 1) {
                                            if (lang == "en") " • Units " else " • وحدات "
                                        } else {
                                            if (lang == "en") " • Unit " else " • وحدة "
                                        }
                                        append(unitLabel)
                                        append(joinedNumbers)
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                val isExpired = !tenant.isActive || tenant.evictedAtMillis != null || tenant.leaseEndMillis < nowMillis
                val isExpiringSoon = !isExpired && (tenant.leaseEndMillis - nowMillis) <= 30L * 86_400_000L
                StatusPill(
                    text = when {
                        isExpired -> tr("منتهي", "Ended")
                        isExpiringSoon -> tr("قريب الانتهاء", "Expiring Soon")
                        else -> tr("عقد نشط", "Active Lease")
                    },
                    containerColor = when {
                        isExpired -> colors.errorContainer
                        isExpiringSoon -> colors.amberBackground
                        else -> colors.successBg
                    },
                    contentColor = when {
                        isExpired -> colors.error
                        isExpiringSoon -> colors.amberText
                        else -> colors.successText
                    },
                    borderColor = when {
                        isExpired -> colors.error.copy(alpha = 0.4f)
                        isExpiringSoon -> colors.amberBorder
                        else -> colors.successBorder
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${Formatters.formatAmount(tenant.rentAmount, currency)} / ${tenant.cycleEnum.localizedLabel(lang)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = cardColors.accent
                )
                Text(
                    text = "${Formatters.formatDate(tenant.leaseStartMillis)} - ${Formatters.formatDate(tenant.leaseEndMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = cardColors.border)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (tenant.ejarContractNumber.isNotBlank()) {
                        StatusPill(
                            text = if (lang == "en") "Ejar: ${tenant.ejarContractNumber}" else "إيجار: ${tenant.ejarContractNumber}",
                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                            contentColor = colors.primaryAccent
                        )
                    } else if (tenant.allIdDocumentPaths.isNotEmpty() || tenant.allContractDocuments.isNotEmpty() || tenant.commercialRegistrationDocuments.isNotEmpty()) {
                        StatusPill(
                            text = tr("مستندات مرفقة", "Docs Attached"),
                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                            contentColor = colors.primaryAccent
                        )
                    }
                    if (scheduleProgress != null && scheduleProgress.second > 0) {
                        StatusPill(
                            text = "${scheduleProgress.first}/${scheduleProgress.second}",
                            containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                            contentColor = colors.primaryAccent,
                            modifier = Modifier.testTag("tenant_schedule_progress_pill_${tenant.id}")
                        )
                    }
                    if (activeLegalCount > 0) {
                        StatusPill(
                            text = if (lang == "en") "$activeLegalCount Legal" else "$activeLegalCount إجراء قانوني",
                            containerColor = colors.errorContainer,
                            contentColor = colors.error,
                            borderColor = colors.error.copy(alpha = 0.35f),
                            modifier = Modifier.testTag("tenant_legal_badge_${tenant.id}")
                        )
                    }
                    if (tenant.hasAc) {
                        StatusPill(
                            text = tr("مكيفة", "AC Included"),
                            containerColor = colors.successBg,
                            contentColor = colors.successText
                        )
                    } else if (tenant.brokerageFee > 0 || tenant.earlyCancellationFee > 0) {
                        StatusPill(
                            text = tr("رسوم وشرط جزائي", "Fees & Penalty"),
                            containerColor = colors.amberBackground,
                            contentColor = colors.amberText
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            ReportExporter.shareTextToWhatsApp(
                                context = context,
                                message = if (lang == "en") "Hello ${tenant.fullName}, " else "السلام عليكم ${tenant.fullName}، ",
                                targetPhone = tenant.primaryPhone
                            )
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        WhatsAppIcon(contentDescription = tr("واتساب", "WhatsApp"), tint = colors.secondaryAccent, modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = {
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${tenant.primaryPhone}"))
                            context.startActivity(dial)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = tr("اتصال", "Call"), tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun OptionalDatePickerField(
    label: String,
    dateMillis: Long?,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            if (dateMillis != null) {
                Text(
                    text = tr("مسح", "Clear"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.error,
                    modifier = Modifier.clickable(onClick = onClear)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.fieldContainer,
            border = BorderStroke(1.dp, colors.inputBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = dateMillis?.let { Formatters.formatDate(it) } ?: tr("اضغط لاختيار التاريخ", "Tap to select date"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (dateMillis != null) colors.textPrimary else colors.textMuted
                )
                Icon(Icons.Rounded.CalendarMonth, contentDescription = label, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun DatePickerField(
    label: String,
    dateMillis: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val colors = AppColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.fieldContainer,
            border = BorderStroke(1.dp, colors.inputBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .let { if (testTag != null) it.testTag(testTag) else it }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = Formatters.formatDate(dateMillis),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary
                )
                Icon(Icons.Rounded.CalendarMonth, contentDescription = label, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}
