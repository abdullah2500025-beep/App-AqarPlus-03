package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.TenantEntity
import com.example.domain.legal.LegalLinkBadgeState
import com.example.domain.legal.LegalLinkLookup
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.TimeStatusRefreshHelper
import com.example.domain.payments.TodaysDueItem
import com.example.domain.payments.TodaysDueSummary
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptContextResolver
import com.example.domain.receipts.ReceiptTemplateType
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.PropertyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.resolvePropertyCardColors
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.TimeZone

private enum class ContractArchiveTab(val arabicLabel: String, val englishLabel: String) {
    ACTIVE("النشطة", "Active"),
    EXPIRING_SOON("قريبة الانتهاء", "Expiring Soon"),
    ENDED("المنتهية / الأرشيف", "Ended / Archived");

    fun localizedLabel(lang: String): String = if (lang == "en") englishLabel else arabicLabel
}

@Composable
fun ContractsArchiveScreen(
    uiState: MainUiState,
    onRenewContract: (TenantEntity, Long, Double) -> Unit,
    onTerminateContract: (TenantEntity, Boolean) -> Unit,
    onOpenTenantDetail: (TenantEntity) -> Unit = {},
    isRouteActive: Boolean = true,
    onTerminateContractWithReason: ((TenantEntity, Boolean, String) -> Unit)? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val currency = uiState.settings.currencySymbol
    var selectedTab by rememberSaveable { mutableStateOf(ContractArchiveTab.ACTIVE) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchVisible by rememberSaveable { mutableStateOf(false) }
    var selectedPropertyFilterId by rememberSaveable { mutableStateOf<Long?>(null) }
    var sortByProperty by rememberSaveable { mutableStateOf(false) }
    var showPropertyFilterMenu by remember { mutableStateOf(false) }
    var pullDownAccumulated by remember { mutableFloatStateOf(0f) }
    var terminateTargetTenant by remember { mutableStateOf<TenantEntity?>(null) }
    var terminationReason by remember { mutableStateOf("") }
    var applyEarlyCancellationFee by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var lastArchiveTab by rememberSaveable { mutableStateOf(selectedTab) }
    LaunchedEffect(selectedTab) {
        if (selectedTab != lastArchiveTab) {
            lastArchiveTab = selectedTab
            listState.scrollToItem(0)
        }
    }

    val pullToSearchConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && pullDownAccumulated > 0f) {
                    pullDownAccumulated = 0f
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val atListTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (available.y > 0f && consumed.y == 0f && atListTop) {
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

    val propMap = remember(uiState.properties) { uiState.properties.associateBy { it.id } }
    val unitMap = remember(uiState.units) { uiState.units.associateBy { it.id } }

    val now = rememberCurrentLocalDayMillis()
    val thirtyDaysMillis = 30L * 86_400_000L

    val matchingTenants = remember(uiState.tenants, searchQuery, selectedPropertyFilterId, sortByProperty, unitMap, propMap) {
        val base = uiState.tenants.filter { tenant ->
            val matchesSearch = searchQuery.isBlank() ||
                tenant.fullName.contains(searchQuery, ignoreCase = true) ||
                tenant.allPhones.any { it.contains(searchQuery) } ||
                tenant.nationalIdNumber.contains(searchQuery, ignoreCase = true) ||
                tenant.ejarContractNumber.contains(searchQuery, ignoreCase = true)
            val matchesProperty = selectedPropertyFilterId == null ||
                selectedPropertyFilterId in tenant.allPropertyIds(unitMap)
            matchesSearch && matchesProperty
        }
        if (sortByProperty) {
            base.sortedWith(
                compareBy<TenantEntity>(
                    { t ->
                        val propId = t.propertyId ?: t.allUnitIds.firstNotNullOfOrNull { unitMap[it]?.propertyId }
                        propMap[propId]?.name ?: "\uFFFF"
                    },
                    { t -> t.fullName }
                )
            )
        } else {
            base
        }
    }

    val activeList = remember(matchingTenants, now) {
        matchingTenants.filter { it.isActive && it.evictedAtMillis == null && it.leaseEndMillis > now + thirtyDaysMillis }
    }
    val expiringList = remember(matchingTenants, now) {
        matchingTenants
            .filter { it.isActive && it.evictedAtMillis == null && it.leaseEndMillis >= now && it.leaseEndMillis <= now + thirtyDaysMillis }
            .let { list -> if (sortByProperty) list else list.sortedBy { it.leaseEndMillis } }
    }
    val endedList = remember(matchingTenants, now) {
        matchingTenants.filter { !it.isActive || it.evictedAtMillis != null || it.leaseEndMillis < now }
    }

    val displayed = when (selectedTab) {
        ContractArchiveTab.ACTIVE -> activeList
        ContractArchiveTab.EXPIRING_SOON -> expiringList
        ContractArchiveTab.ENDED -> endedList
    }

    val selectedFilterPropName = selectedPropertyFilterId?.let { propMap[it]?.name }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
            .nestedScroll(pullToSearchConnection)
            .testTag("contracts_archive_root")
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
                                tr("بحث في العقود بالاسم أو الجوال أو رقم إيجار...", "Search contracts by name, phone, or Ejar..."),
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
                                modifier = Modifier.testTag("archive_search_close")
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
                            .testTag("archive_search_input")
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
                                .testTag("archive_property_filter_button")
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
                            modifier = Modifier.testTag("archive_property_sort_toggle")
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
                            modifier = Modifier.testTag("archive_property_filter_all")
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
                                modifier = Modifier.testTag("archive_property_filter_${prop.id}")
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.primaryAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { selectedPropertyFilterId = null }
                        .testTag("archive_selected_property_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Apartment, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(14.dp))
                        Text(selectedFilterPropName, style = MaterialTheme.typography.labelMedium, color = colors.primaryAccent)
                        Icon(Icons.Rounded.Close, contentDescription = tr("مسح الفرز", "Clear filter"), tint = colors.primaryAccent, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ContractArchiveTab.entries.forEach { tab ->
                        val count = when (tab) {
                            ContractArchiveTab.ACTIVE -> activeList.size
                            ContractArchiveTab.EXPIRING_SOON -> expiringList.size
                            ContractArchiveTab.ENDED -> endedList.size
                        }
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text("${tab.localizedLabel(lang)} ($count)", maxLines = 1) },
                            colors = emeraldFilterChipColors(),
                            border = emeraldFilterChipBorder(selectedTab == tab),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("archive_tab_${tab.name}")
                        )
                    }
                }
            }

            if (displayed.isEmpty()) {
                item {
                    val (icon, title, subtitle) = when (selectedTab) {
                        ContractArchiveTab.ACTIVE -> Triple(
                            Icons.Rounded.EventAvailable,
                            tr("لا توجد عقود نشطة", "No Active Contracts"),
                            tr("أضف مستأجراً جديداً لبدء متابعة العقود النشطة.", "Add a new tenant to start tracking active contracts.")
                        )
                        ContractArchiveTab.EXPIRING_SOON -> Triple(
                            Icons.Rounded.EventBusy,
                            tr("لا توجد عقود قريبة الانتهاء", "No Contracts Expiring Soon"),
                            tr("جميع العقود النشطة الحالية سارية لأكثر من 30 يوماً.", "All current active contracts remain valid for more than 30 days.")
                        )
                        ContractArchiveTab.ENDED -> Triple(
                            Icons.Rounded.History,
                            tr("الأرشيف فارغ", "Archive Is Empty"),
                            tr("ستظهر هنا العقود المنتهية أو المفسوخة للرجوع إليها في أي وقت.", "Ended or terminated contracts will appear here for reference.")
                        )
                    }
                    EmptyStateCard(icon = icon, title = title, subtitle = subtitle)
                }
            } else {
                items(displayed, key = { it.id }) { tenant ->
                    val linkedUnits = tenant.allUnitIds.mapNotNull { unitMap[it] }
                    val linkedUnit = linkedUnits.firstOrNull()
                    val linkedProperty = (tenant.propertyId ?: linkedUnit?.propertyId)?.let { propMap[it] }
                    val propName = linkedProperty?.name ?: lLang(lang, "غير محدد", "Unspecified")
                    val unitNum = if (linkedUnits.isNotEmpty()) {
                        linkedUnits.joinToString(if (lang == "en") ", " else "، ") { formatUnitDisplayNumber(it.unitNumber, lang) }
                    } else "-"
                    val daysLeft = Formatters.daysRemaining(tenant.leaseEndMillis)
                    val cardColors = resolvePropertyCardColors(
                        colorEnum = linkedProperty?.cardColorEnum ?: PropertyCardColor.DEFAULT,
                        palette = colors
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardColors.container,
                        border = BorderStroke(1.dp, cardColors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenTenantDetail(tenant) }
                            .testTag("archive_contract_card_${tenant.id}")
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (linkedProperty != null) {
                                        PropertyAvatar(
                                            imagePath = linkedProperty.imagePath,
                                            accentColor = cardColors.accent,
                                            contentDescription = linkedProperty.name,
                                            size = 38.dp,
                                            cornerRadius = 10.dp
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tenant.fullName, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                        Text(
                                            text = if (linkedUnits.size > 1) {
                                                if (lang == "en") "$propName • Units $unitNum" else "$propName • وحدات $unitNum"
                                            } else {
                                                if (lang == "en") "$propName • Unit $unitNum" else "$propName • وحدة $unitNum"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textMuted
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                when (selectedTab) {
                                    ContractArchiveTab.ACTIVE -> StatusPill(
                                        if (lang == "en") "Active (${daysLeft}d)" else "ساري ($daysLeft يوم)",
                                        colors.successBg, colors.successText, colors.successBorder
                                    )
                                    ContractArchiveTab.EXPIRING_SOON -> StatusPill(
                                        if (lang == "en") "Ends in ${daysLeft}d" else "ينتهي خلال $daysLeft يوم",
                                        colors.amberBackground, colors.amberText, colors.amberBorder
                                    )
                                    ContractArchiveTab.ENDED -> StatusPill(
                                        tr("منتهي / مؤرشف", "Ended / Archived"),
                                        colors.errorContainer, colors.error
                                    )
                                }
                            }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                if (lang == "en") {
                                    "Term: ${Formatters.formatDate(tenant.leaseStartMillis)} → ${Formatters.formatDate(tenant.leaseEndMillis)}"
                                } else {
                                    "الفترة: ${Formatters.formatDate(tenant.leaseStartMillis)} ← ${Formatters.formatDate(tenant.leaseEndMillis)}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted
                            )
                            Text(
                                Formatters.formatAmount(tenant.rentAmount, currency),
                                style = MaterialTheme.typography.labelLarge,
                                color = cardColors.accent
                            )
                        }

                        if (tenant.evictionReason.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.errorContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (lang == "en") "Vacation reason: ${tenant.evictionReason}" else "سبب الإخلاء: ${tenant.evictionReason}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.error,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = cardColors.border)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val newEnd = Calendar.getInstance().apply {
                                        timeInMillis = tenant.leaseEndMillis
                                        add(Calendar.YEAR, 1)
                                    }.timeInMillis
                                    onRenewContract(tenant, newEnd, tenant.rentAmount)
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.primaryAccent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("تجديد سنة", "Renew 1 Year"), color = colors.primaryAccent)
                            }
                            if (tenant.isActive) {
                                OutlinedButton(
                                    onClick = {
                                        terminateTargetTenant = tenant
                                        terminationReason = ""
                                        applyEarlyCancellationFee = false
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("archive_terminate_contract_button_${tenant.id}")
                                ) {
                                    Text(tr("أرشفة / إنهاء", "Archive / End"), color = colors.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    terminateTargetTenant?.let { target ->
        AlertDialog(
            onDismissRequest = { terminateTargetTenant = null },
            containerColor = colors.surface,
            title = {
                Text(
                    tr("أرشفة / إنهاء العقد", "Archive / End Contract"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (lang == "en") {
                            "End lease for ${target.fullName} and archive this contract? Future uncollected rent installments will be cancelled while preserving paid receipts and arrears."
                        } else {
                            "هل تريد إنهاء عقد ${target.fullName} وأرشفته؟ سيتم إلغاء الأقساط المستقبلية غير المحصلة مع الاحتفاظ بالسندات المدفوعة والمتأخرات."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    EmeraldTextField(
                        value = terminationReason,
                        onValueChange = { terminationReason = it },
                        label = tr("سبب الإنهاء / الإخلاء", "Termination / Vacate Reason"),
                        placeholder = tr("اختياري", "Optional"),
                        testTag = "archive_termination_reason_input"
                    )
                    if (target.earlyCancellationFee > 0.0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { applyEarlyCancellationFee = !applyEarlyCancellationFee }
                        ) {
                            Checkbox(
                                checked = applyEarlyCancellationFee,
                                onCheckedChange = { applyEarlyCancellationFee = it },
                                colors = CheckboxDefaults.colors(checkedColor = colors.primaryAccent)
                            )
                            Text(
                                text = tr(
                                    "تطبيق الشرط الجزائي (${Formatters.formatAmount(target.earlyCancellationFee, currency)})",
                                    "Apply early cancellation fee (${Formatters.formatAmount(target.earlyCancellationFee, currency)})"
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val reason = terminationReason.trim()
                        val feeApplied = applyEarlyCancellationFee && target.earlyCancellationFee > 0.0
                        terminateTargetTenant = null
                        if (onTerminateContractWithReason != null) {
                            onTerminateContractWithReason(target, feeApplied, reason)
                        } else {
                            onTerminateContract(target, feeApplied)
                        }
                    },
                    modifier = Modifier.testTag("archive_confirm_terminate_button")
                ) {
                    Text(tr("تأكيد الإنهاء", "Confirm End"), color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { terminateTargetTenant = null }) {
                    Text(tr("تراجع", "Cancel"), color = colors.textMuted)
                }
            }
        )
    }
}

private enum class PaidReceiptSortOrder {
    NEWEST_PAID,
    OLDEST_PAID,
    HIGHEST_AMOUNT,
    LOWEST_AMOUNT
}

@Composable
fun ExpectedCollectionsScreen(
    uiState: MainUiState,
    onMarkPaid: (PaymentEntity) -> Unit,
    onAddPaymentClick: () -> Unit,
    isRouteActive: Boolean = true,
    onRevertPayment: ((PaymentEntity, String, () -> Unit) -> Unit)? = null,
    onExportSingleReceiptPdf: (PaymentEntity, Boolean) -> Unit = { _, _ -> },
    onExportSingleReceiptPdfWithOptions: ((PaymentEntity, Boolean, ReceiptTemplateType?, DocumentLanguage?) -> Unit)? = null,
    onExportSingleReceiptImage: ((PaymentEntity, Boolean, ReceiptTemplateType?, DocumentLanguage?) -> Unit)? = null,
    referenceTimeMillis: Long? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val currency = uiState.settings.currencySymbol
    val metrics = uiState.metrics
    val listState = rememberLazyListState()
    val effectiveNowMillis = rememberCurrentLocalDayMillis(referenceTimeMillis)
    val todaysDueSummary = rememberTodaysDueSummary(uiState, effectiveNowMillis)
    var showTodaysDueDetails by rememberSaveable { mutableStateOf(false) }

    val legalLookup = remember(
        uiState.legalActions,
        uiState.scheduledInstallments,
        uiState.payments,
        uiState.paymentCollectionTransactions
    ) {
        LegalLinkLookup(
            legalActions = uiState.legalActions,
            installments = uiState.scheduledInstallments,
            payments = uiState.payments,
            collections = uiState.paymentCollectionTransactions
        )
    }

    var showPaidReceipts by rememberSaveable { mutableStateOf(false) }
    var paidSortOrder by rememberSaveable { mutableStateOf(PaidReceiptSortOrder.NEWEST_PAID) }
    var paidCategoryFilter by rememberSaveable { mutableStateOf<PaymentCategory?>(null) }
    var paidMethodFilter by rememberSaveable { mutableStateOf<PaymentMethod?>(null) }
    var paidPropertyFilterId by rememberSaveable { mutableStateOf<Long?>(null) }

    var receiptPreview by remember { mutableStateOf<PaymentEntity?>(null) }
    var pendingReversalPayment by remember { mutableStateOf<PaymentEntity?>(null) }

    val pendingAndOverdue = remember(uiState.payments, uiState.balanceResolution) {
        uiState.payments
            .filter { uiState.isCollectibleOpenClaim(it) }
            .sortedBy { it.dueDateMillis }
    }

    val allPaidReceipts = remember(uiState.payments) {
        uiState.payments.filter { it.statusEnum == PaymentStatus.PAID }
    }

    val filteredPaidReceipts = remember(
        allPaidReceipts,
        paidSortOrder,
        paidCategoryFilter,
        paidMethodFilter,
        paidPropertyFilterId
    ) {
        val filtered = allPaidReceipts.filter { p ->
            (paidCategoryFilter == null || p.categoryEnum == paidCategoryFilter) &&
                (paidMethodFilter == null || p.methodEnum == paidMethodFilter) &&
                (paidPropertyFilterId == null || p.propertyId == paidPropertyFilterId)
        }
        when (paidSortOrder) {
            PaidReceiptSortOrder.NEWEST_PAID -> filtered.sortedByDescending { it.paidDateMillis ?: it.dueDateMillis }
            PaidReceiptSortOrder.OLDEST_PAID -> filtered.sortedBy { it.paidDateMillis ?: it.dueDateMillis }
            PaidReceiptSortOrder.HIGHEST_AMOUNT -> filtered.sortedByDescending { it.amount }
            PaidReceiptSortOrder.LOWEST_AMOUNT -> filtered.sortedBy { it.amount }
        }
    }
    val filteredPaidTotal = remember(filteredPaidReceipts) {
        filteredPaidReceipts.sumOf { it.amount }
    }

    val activeMonthlyProjection = remember(uiState.tenants) {
        uiState.tenants.filter { it.isActive }.sumOf { tenant ->
            when (tenant.cycleEnum.monthsInterval) {
                1 -> tenant.rentAmount
                3 -> tenant.rentAmount / 3.0
                6 -> tenant.rentAmount / 6.0
                12 -> tenant.rentAmount / 12.0
                else -> tenant.rentAmount / 12.0
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header Switcher: Expected Collections vs Paid Receipts Icon Toggle
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (!showPaidReceipts) colors.primary else Color.Transparent,
                        onClick = { showPaidReceipts = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("expected_collections_tab_pending")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = tr("المتوقع تحصيله", "Expected Collections"),
                                tint = if (!showPaidReceipts) colors.onPrimary else colors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr("المتوقع تحصيله", "Expected"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (!showPaidReceipts) colors.onPrimary else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (showPaidReceipts) colors.primary else colors.primaryAccent.copy(alpha = 0.08f),
                        border = if (showPaidReceipts) null else BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.28f)),
                        onClick = { showPaidReceipts = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("expected_collections_paid_receipts_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ReceiptLong,
                                contentDescription = tr("الإيصالات المدفوعة", "Paid Receipts"),
                                tint = if (showPaidReceipts) colors.onPrimary else colors.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (lang == "en") {
                                    "Paid Receipts (${allPaidReceipts.size})"
                                } else {
                                    "الإيصالات المدفوعة (${allPaidReceipts.size})"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (showPaidReceipts) colors.onPrimary else colors.primaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (!showPaidReceipts) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            tr("إجمالي المتوقع تحصيله حالياً", "Total Expected Collections"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onPrimary.copy(alpha = 0.9f)
                        )
                        Text(
                            Formatters.formatAmount(metrics.expectedTotalCollections, currency),
                            style = MaterialTheme.typography.displayMedium,
                            color = colors.onPrimary
                        )
                        HorizontalDivider(color = colors.onPrimary.copy(alpha = 0.2f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    tr("المتأخرات المستحقة", "Overdue Balance"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onPrimary.copy(alpha = 0.8f)
                                )
                                Text(
                                    Formatters.formatAmount(metrics.totalOverdue, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onPrimary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    tr("التقدير الشهري للعقود النشطة", "Monthly Active Lease Est."),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onPrimary.copy(alpha = 0.8f)
                                )
                                Text(
                                    Formatters.formatAmount(activeMonthlyProjection, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onPrimary
                                )
                            }
                        }
                    }
                }
            }

            item {
                TodaysDueExpectedItemCard(
                    summary = todaysDueSummary,
                    currency = currency,
                    onClick = { showTodaysDueDetails = true }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (lang == "en") "Scheduled & Due Payments (${pendingAndOverdue.size})" else "الدفعات المجدولة والمستحقة (${pendingAndOverdue.size})",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )
                }
            }

            if (pendingAndOverdue.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Schedule,
                        title = tr("لا توجد مطالبات معلقة أو متأخرة", "No Pending or Overdue Claims"),
                        subtitle = tr("جميع السندات المجدولة تم تحصيلها بالكامل.", "All scheduled receipts have been collected in full."),
                        actionLabel = tr("إصدار سند مطالبة", "Issue Claim Receipt"),
                        onActionClick = onAddPaymentClick
                    )
                }
            } else {
                items(pendingAndOverdue, key = { it.id }) { payment ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(payment.tenantNameSnapshot, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text(
                                        if (lang == "en") {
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
                                        Formatters.formatAmount(uiState.resolvedClaimAmount(payment), currency),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.textPrimary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    PaymentStatusPill(payment.status, payment.statusEnum.localizedLabel(lang))
                                    val expectedLegalState = legalLookup.stateForPayment(payment.id)
                                    if (expectedLegalState != LegalLinkBadgeState.NONE) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LegalLinkStatusBadge(
                                            state = expectedLegalState,
                                            modifier = Modifier.testTag("expected_payment_legal_link_badge_${payment.id}")
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = { onMarkPaid(payment) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("تأكيد التحصيل وإصدار السند", "Confirm Payment & Issue Receipt"), color = colors.onPrimary)
                            }
                        }
                    }
                }
            }
        } else {
            // Paid Receipts View with Sort/Filter + Receipt + Revert
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            tr("إجمالي الإيصالات المدفوعة المطابقة", "Total Matching Paid Receipts"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onPrimary.copy(alpha = 0.9f)
                        )
                        Text(
                            Formatters.formatAmount(filteredPaidTotal, currency),
                            style = MaterialTheme.typography.displayMedium,
                            color = colors.onPrimary
                        )
                        HorizontalDivider(color = colors.onPrimary.copy(alpha = 0.2f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                if (lang == "en") "Matching Receipts: ${filteredPaidReceipts.size}" else "عدد الإيصالات المطابقة: ${filteredPaidReceipts.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onPrimary.copy(alpha = 0.92f)
                            )
                            Text(
                                if (lang == "en") "All Paid: ${allPaidReceipts.size}" else "إجمالي المدفوعة: ${allPaidReceipts.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onPrimary.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // Sorting & Filtering Controls
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paid_receipts_controls")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Sort, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Text(
                                tr("الفرز والترتيب", "Sort Order"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                PaidReceiptSortOrder.NEWEST_PAID to tr("الأحدث دفعاً", "Newest"),
                                PaidReceiptSortOrder.OLDEST_PAID to tr("الأقدم دفعاً", "Oldest"),
                                PaidReceiptSortOrder.HIGHEST_AMOUNT to tr("الأعلى مبلغاً", "Highest Amount"),
                                PaidReceiptSortOrder.LOWEST_AMOUNT to tr("الأقل مبلغاً", "Lowest Amount")
                            ).forEach { (order, label) ->
                                val selected = paidSortOrder == order
                                val sortTag = when (order) {
                                    PaidReceiptSortOrder.NEWEST_PAID -> "paid_sort_newest"
                                    PaidReceiptSortOrder.OLDEST_PAID -> "paid_sort_oldest"
                                    PaidReceiptSortOrder.HIGHEST_AMOUNT -> "paid_sort_highest"
                                    PaidReceiptSortOrder.LOWEST_AMOUNT -> "paid_sort_lowest"
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { paidSortOrder = order },
                                    label = { Text(label) },
                                    colors = emeraldFilterChipColors(),
                                    border = emeraldFilterChipBorder(selected),
                                    modifier = Modifier.testTag(sortTag)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.FilterList, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                            Text(
                                tr("تصفية الإيصالات", "Filter Receipts"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val noFilter = paidCategoryFilter == null && paidMethodFilter == null && paidPropertyFilterId == null
                            FilterChip(
                                selected = noFilter,
                                onClick = {
                                    paidCategoryFilter = null
                                    paidMethodFilter = null
                                    paidPropertyFilterId = null
                                },
                                label = { Text(tr("الكل", "All")) },
                                colors = emeraldFilterChipColors(),
                                border = emeraldFilterChipBorder(noFilter),
                                modifier = Modifier.testTag("paid_filter_all")
                            )
                            PaymentCategory.entries.forEach { cat ->
                                val active = paidCategoryFilter == cat
                                FilterChip(
                                    selected = active,
                                    onClick = { paidCategoryFilter = if (active) null else cat },
                                    label = { Text(cat.localizedLabel(lang)) },
                                    colors = emeraldFilterChipColors(),
                                    border = emeraldFilterChipBorder(active),
                                    modifier = Modifier.testTag("paid_filter_cat_${cat.name}")
                                )
                            }
                            PaymentMethod.entries.forEach { method ->
                                val active = paidMethodFilter == method
                                FilterChip(
                                    selected = active,
                                    onClick = { paidMethodFilter = if (active) null else method },
                                    label = { Text(method.localizedLabel(lang)) },
                                    colors = emeraldFilterChipColors(),
                                    border = emeraldFilterChipBorder(active),
                                    modifier = Modifier.testTag("paid_filter_method_${method.name}")
                                )
                            }
                            if (uiState.properties.size > 1) {
                                uiState.properties.forEach { prop ->
                                    val active = paidPropertyFilterId == prop.id
                                    FilterChip(
                                        selected = active,
                                        onClick = { paidPropertyFilterId = if (active) null else prop.id },
                                        label = { Text(prop.name) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(active),
                                        modifier = Modifier.testTag("paid_filter_prop_${prop.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filteredPaidReceipts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.ReceiptLong,
                        title = tr("لا توجد إيصالات مدفوعة مطابقة", "No Matching Paid Receipts"),
                        subtitle = tr("جرّب تغيير خيارات الفرز أو التصفية لعرض الإيصالات المدفوعة.", "Adjust your sort or filter options to view paid receipts."),
                        actionLabel = tr("إظهار الكل", "Show All"),
                        onActionClick = {
                            paidCategoryFilter = null
                            paidMethodFilter = null
                            paidPropertyFilterId = null
                        }
                    )
                }
            } else {
                items(filteredPaidReceipts, key = { "paid_${it.id}" }) { payment ->
                    val classification = uiState.paymentSequenceResolution.classificationForPayment(payment)
                    val seqInfo = if (classification.isContractInstallment) {
                        uiState.paymentSequenceResolution.sequenceForPayment(payment.id)
                    } else null
                    val instCode = seqInfo?.displayBadgeLabel(lang)
                        ?: if (classification.isContractInstallment) {
                            val idx = payment.installmentCode.trim().split("/").getOrNull(1)?.toIntOrNull()
                            if (idx != null && idx > 0) {
                                if (lang == "en") "Payment #$idx" else "دفعة رقم $idx"
                            } else ""
                        } else ""
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paid_receipt_card_${payment.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = payment.receiptNumber.ifBlank { "#${payment.id}" },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.primaryAccent
                                        )
                                        Text("•", color = colors.textMuted)
                                        Text(
                                            text = payment.categoryEnum.localizedLabel(lang),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.textMuted
                                        )
                                        if (instCode.isNotBlank()) {
                                            StatusPill(
                                                text = instCode,
                                                containerColor = colors.primaryAccent.copy(alpha = 0.12f),
                                                contentColor = colors.primaryAccent
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = payment.tenantNameSnapshot,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    if (payment.propertyNameSnapshot.isNotBlank() || payment.unitNumberSnapshot.isNotBlank()) {
                                        val unitText = payment.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                                            val formatted = formatUnitDisplayNumber(it, lang)
                                            if (lang == "en") "Unit $formatted" else "وحدة $formatted"
                                        } ?: ""
                                        Text(
                                            text = listOf(payment.propertyNameSnapshot, unitText).filter { it.isNotBlank() }.joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted
                                        )
                                    }
                                    Text(
                                        text = if (lang == "en") {
                                            "Paid: ${Formatters.formatDate(payment.paidDateMillis ?: payment.dueDateMillis)} • ${payment.methodEnum.localizedLabel(lang)}"
                                        } else {
                                            "تاريخ الدفع: ${Formatters.formatDate(payment.paidDateMillis ?: payment.dueDateMillis)} • ${payment.methodEnum.arabicLabel}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textMuted
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = Formatters.formatAmount(payment.amount, currency),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.primaryAccent
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    PaymentStatusPill(payment.status, payment.statusEnum.localizedLabel(lang))
                                    val paidLegalState = legalLookup.stateForPayment(payment.id)
                                    if (paidLegalState != LegalLinkBadgeState.NONE) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LegalLinkStatusBadge(
                                            state = paidLegalState,
                                            modifier = Modifier.testTag("paid_payment_legal_link_badge_${payment.id}")
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = colors.border)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { receiptPreview = payment },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("paid_receipt_btn_${payment.id}")
                                ) {
                                    Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr("السند", "Receipt"), color = colors.onPrimary, fontWeight = FontWeight.Bold)
                                }

                                if (payment.statusEnum == PaymentStatus.PAID) {
                                    OutlinedButton(
                                        onClick = { pendingReversalPayment = payment },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("paid_revert_btn_${payment.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                                            contentDescription = null,
                                            tint = colors.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tr("التراجع", "Revert"), color = colors.error, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    receiptPreview?.let { payment ->
        val ctx = ReceiptContextResolver.resolve(
            payment = payment,
            tenants = uiState.tenants,
            properties = uiState.properties,
            units = uiState.units,
            payments = uiState.payments,
            scheduledInstallments = uiState.scheduledInstallments,
            sequenceResolution = uiState.paymentSequenceResolution,
            userAccounts = uiState.userAccounts,
            ownerName = uiState.settings.ownerName,
            paymentCollections = uiState.paymentCollectionTransactions,
            balanceResolution = uiState.balanceResolution
        )
        ReceiptPreviewSheet(
            payment = payment,
            tenantPhone = ctx.tenantPhone,
            settings = uiState.settings,
            tenant = ctx.tenant,
            property = ctx.property,
            unit = ctx.unit,
            linkedUnits = ctx.linkedUnits,
            sequenceInfo = ctx.sequenceInfo,
            linkedInstallment = ctx.linkedInstallment,
            remainingBalanceAmount = ctx.remainingBalanceAmount,
            activeEmployeeName = ctx.activeEmployeeName,
            onDismiss = { receiptPreview = null },
            onSharePdf = { viaWa, tpl, docLang ->
                receiptPreview = null
                if (onExportSingleReceiptPdfWithOptions != null) {
                    onExportSingleReceiptPdfWithOptions(payment, viaWa, tpl, docLang)
                } else {
                    onExportSingleReceiptPdf(payment, viaWa)
                }
            },
            onShareImage = if (onExportSingleReceiptImage != null) {
                { viaWa, tpl, docLang ->
                    receiptPreview = null
                    onExportSingleReceiptImage(payment, viaWa, tpl, docLang)
                }
            } else null
        )
    }

    pendingReversalPayment?.let { targetPayment ->
        PaymentReversalSheet(
            payment = targetPayment,
            currency = currency,
            onDismiss = { pendingReversalPayment = null },
            onConfirmReversal = { pay, reason, onComplete ->
                if (onRevertPayment != null) {
                    onRevertPayment(pay, reason, onComplete)
                } else {
                    PaymentReversalFeedbackBus.emitFailure(
                        pay.id,
                        if (lang == "en") {
                            "Reversal handler is unavailable; physical deletion is disabled."
                        } else {
                            "مسار التراجع غير متاح؛ تم إيقاف الحذف الفيزيائي للسندات."
                        }
                    )
                }
            }
        )
    }

    if (showTodaysDueDetails) {
        TodaysDueDetailsSheet(
            summary = todaysDueSummary,
            currency = currency,
            onDismiss = { showTodaysDueDetails = false },
            onCollectItem = { item ->
                showTodaysDueDetails = false
                onMarkPaid(item.actionPayment)
            }
        )
    }
}

@Composable
internal fun rememberCurrentLocalDayMillis(referenceTimeMillis: Long? = null): Long {
    if (referenceTimeMillis != null) {
        return referenceTimeMillis
    }
    val refreshSnapshot by TimeStatusRefreshHelper.refreshStateFlow.collectAsStateWithLifecycle()
    val initialSeq = remember { refreshSnapshot.sequence }
    var clockTickMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                clockTickMillis = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(clockTickMillis) {
        val waitMs = (RiyadhDate.nextMidnightMillis(clockTickMillis) - clockTickMillis + 50L)
            .coerceIn(50L, 86_400_050L)
        delay(waitMs)
        clockTickMillis = System.currentTimeMillis()
    }

    return if (refreshSnapshot.sequence > initialSeq && refreshSnapshot.lastRefreshedAtMillis > clockTickMillis) {
        refreshSnapshot.lastRefreshedAtMillis
    } else {
        clockTickMillis
    }
}

@Composable
internal fun rememberTodaysDueSummary(
    uiState: MainUiState,
    effectiveNowMillis: Long
): TodaysDueSummary {
    val activeDayIso = RiyadhDate.fromEpochMillis(effectiveNowMillis).toIsoDate()
    val activeTzId = TimeZone.getDefault().id
    return remember(
        uiState.scheduledInstallments,
        uiState.paymentCollectionTransactions,
        uiState.payments,
        uiState.tenants,
        uiState.properties,
        uiState.units,
        uiState.legalActions,
        uiState.paymentSequenceResolution,
        uiState.balanceResolution,
        activeDayIso,
        activeTzId
    ) {
        InstallmentStatusAutoUpdater.computeTodaysDueSummary(
            scheduledInstallments = uiState.scheduledInstallments,
            collectionTransactions = uiState.paymentCollectionTransactions,
            payments = uiState.payments,
            tenants = uiState.tenants,
            properties = uiState.properties,
            units = uiState.units,
            sequenceResolution = uiState.paymentSequenceResolution,
            nowMillis = effectiveNowMillis,
            balanceResolution = uiState.balanceResolution,
            legalActions = uiState.legalActions
        )
    }
}

@Composable
internal fun TodaysDueExpectedItemCard(
    summary: TodaysDueSummary,
    currency: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val hasDueToday = summary.duePaymentsCount > 0 && summary.totalDueHalalas > 0L

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasDueToday) colors.primaryAccent.copy(alpha = 0.45f) else colors.border
        ),
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("todays_due_expected_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasDueToday) colors.primaryAccent.copy(alpha = 0.14f) else colors.surfaceSubtle
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Today,
                                contentDescription = tr("مستحق اليوم", "Today's Due"),
                                tint = if (hasDueToday) colors.primaryAccent else colors.textMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = tr("مستحق اليوم", "Today's Due"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = summary.localDate.toIsoDate(),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }
                }

                StatusPill(
                    text = if (hasDueToday) {
                        tr("عرض القائمة", "View List")
                    } else {
                        tr("محدّث", "Up to date")
                    },
                    containerColor = if (hasDueToday) colors.amberBackground else colors.successBg,
                    contentColor = if (hasDueToday) colors.amberText else colors.successText,
                    borderColor = if (hasDueToday) colors.amberBorder else colors.successBorder
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tr("إجمالي المستحق اليوم", "Total Due Today"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                    Text(
                        text = Formatters.formatAmount(summary.totalDueAmount, currency),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (hasDueToday) colors.primaryAccent else colors.textPrimary,
                        modifier = Modifier.testTag("todays_due_total_amount")
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = tr("فتح تفاصيل مستحق اليوم", "Open Today's Due Details"),
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(24.dp)
                )
            }

            HorizontalDivider(color = colors.border.copy(alpha = 0.7f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.canvasBg,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Payments,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = tr("عدد الدفعات", "Due Payments"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            Text(
                                text = if (lang == "en") "${summary.duePaymentsCount}" else "${summary.duePaymentsCount} دفعة",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.testTag("todays_due_payments_count")
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.canvasBg,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.People,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = tr("عدد المستأجرين", "Due Tenants"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            Text(
                                text = if (lang == "en") "${summary.dueTenantsCount}" else "${summary.dueTenantsCount} مستأجر",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.testTag("todays_due_tenants_count")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TodaysDueDetailsSheet(
    summary: TodaysDueSummary,
    currency: String,
    onDismiss: () -> Unit,
    onCollectItem: (TodaysDueItem) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("مستحق اليوم", "Today's Due"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.testTag("todays_due_sheet_title")
                )
                Text(
                    text = if (lang == "en") {
                        "${summary.localDate.toIsoDate()} • ${summary.duePaymentsCount} payments • ${summary.dueTenantsCount} tenants"
                    } else {
                        "${summary.localDate.toIsoDate()} • ${summary.duePaymentsCount} دفعة • ${summary.dueTenantsCount} مستأجر"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("todays_due_sheet_close")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = tr("إغلاق", "Close"),
                    tint = colors.textMuted
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = tr("إجمالي المتبقي المستحق اليوم", "Total Remaining Due Today"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onPrimary.copy(alpha = 0.85f)
                    )
                    Text(
                        text = Formatters.formatAmount(summary.totalDueAmount, currency),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimary
                    )
                }
                Text(
                    text = if (lang == "en") {
                        "${summary.duePaymentsCount} / ${summary.dueTenantsCount} tenants"
                    } else {
                        "${summary.duePaymentsCount} دفعة / ${summary.dueTenantsCount} مستأجر"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onPrimary.copy(alpha = 0.92f)
                )
            }
        }

        if (summary.items.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.EventAvailable,
                title = tr("لا توجد دفعات مستحقة اليوم", "No Payments Due Today"),
                subtitle = tr(
                    "جميع أقساط الإيجار المستحقة لهذا اليوم مسددة بالكامل أو لا توجد مستحقات مجدولة اليوم.",
                    "All rent installments due today are settled or none are scheduled for today."
                )
            )
        } else {
            summary.items.forEach { item ->
                val isPartial = item.status == InstallmentStatus.PARTIALLY_PAID
                val statusLabel = if (isPartial) {
                    tr("محصل جزئياً", "Partially Collected")
                } else {
                    tr("غير محصل (مستحق اليوم)", "Uncollected (Due Today)")
                }
                val locationLine = listOfNotNull(
                    item.propertyName.takeIf { it.isNotBlank() },
                    item.unitNumber.takeIf { it.isNotBlank() }?.let { formatUnitDisplayNumber(it, lang) }
                ).joinToString(" • ")

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("todays_due_detail_item_${item.uniqueKey}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = item.tenantName.ifBlank { tr("مستأجر غير محدد", "Unknown Tenant") },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                if (locationLine.isNotBlank()) {
                                    Text(
                                        text = locationLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                }
                                Text(
                                    text = item.installmentLabel(lang),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            StatusPill(
                                text = statusLabel,
                                containerColor = if (isPartial) colors.amberBackground else colors.primaryAccent.copy(alpha = 0.14f),
                                contentColor = if (isPartial) colors.amberText else colors.primaryAccent,
                                borderColor = if (isPartial) colors.amberBorder else colors.primaryAccent.copy(alpha = 0.3f)
                            )
                        }

                        HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = tr("المبلغ المستحق", "Due Amount"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = Formatters.formatAmount(item.expectedAmount, currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = tr("المبلغ المتبقي", "Remaining Amount"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = Formatters.formatAmount(item.remainingAmount, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }

                        Button(
                            onClick = { onCollectItem(item) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("todays_due_collect_button_${item.uniqueKey}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr("تحصيل المستحق", "Collect Due Payment"),
                                color = colors.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

