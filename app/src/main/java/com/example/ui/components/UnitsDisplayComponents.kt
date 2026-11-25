package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Domain
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.localization.formatFloorDisplay
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.AppPalette
import com.example.utils.Formatters

enum class UnitsVisualizerMode(
    val arLabel: String,
    val enLabel: String,
    val icon: ImageVector
) {
    ELEVATION("الواجهة الرأسية", "Main Facade", Icons.Rounded.Domain),
    FLOOR_PLAN("مسقط الأدوار", "Floor Plan", Icons.Rounded.Layers),
    SMART_GRID("الشبكة الذكية", "Smart Grid", Icons.Rounded.GridView)
}

@Immutable
data class UnitsSegmentedTabItem<T>(
    val key: T,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun <T> UnitsSegmentedTabRow(
    items: List<UnitsSegmentedTabItem<T>>,
    selectedKey: T,
    onSelect: (T) -> Unit,
    colors: AppPalette,
    modifier: Modifier = Modifier
) {
    val tokens = rememberMatrixVisualTokens(colors)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceContainer,
        border = BorderStroke(1.dp, tokens.surfaceContainerBorder),
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = selectedKey == item.key
                val tabInteraction = remember(item.key) { MutableInteractionSource() }
                val bg by animateColorAsState(
                    targetValue = if (selected) tokens.surfaceCard else Color.Transparent,
                    animationSpec = tween(durationMillis = 220, easing = MatrixPhysicsEasing),
                    label = "seg_tab_bg_${item.testTag}"
                )
                val elev by animateDpAsState(
                    targetValue = if (selected) 2.dp else 0.dp,
                    animationSpec = tween(durationMillis = 220, easing = MatrixPhysicsEasing),
                    label = "seg_tab_elev_${item.testTag}"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (selected) tokens.emeraldDeep else tokens.textMuted,
                    animationSpec = tween(durationMillis = 200, easing = MatrixPhysicsEasing),
                    label = "seg_tab_fg_${item.testTag}"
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
                            onClick = { onSelect(item.key) }
                        )
                        .testTag(item.testTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = fgColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (selected) FontWeight.Black else FontWeight.Bold
                            ),
                            color = fgColor,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UnitsStatusFilterRow(
    totalCount: Int,
    occupiedCount: Int,
    vacantCount: Int,
    maintenanceCount: Int,
    notEligibleCount: Int,
    selectedStatus: UnitStatus?,
    onSelectAll: () -> Unit,
    onSelectStatus: (UnitStatus) -> Unit,
    colors: AppPalette,
    lang: String,
    modifier: Modifier = Modifier,
    viewingHoldCount: Int = 0,
    viewingHoldOnly: Boolean = false,
    onSelectViewingHold: (() -> Unit)? = null,
    tagPrefix: String = "filter_status",
    showNotEligibleWhenZero: Boolean = true
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val isEn = lang == "en"
    val scrollState = rememberScrollState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val allSelected = selectedStatus == null && !viewingHoldOnly
        val allInteraction = remember { MutableInteractionSource() }
        val allBg by animateColorAsState(
            targetValue = if (allSelected) tokens.emeraldDeep else tokens.surfaceContainer,
            animationSpec = tween(200, easing = MatrixPhysicsEasing),
            label = "${tagPrefix}_all_bg"
        )
        Surface(
            shape = CircleShape,
            color = allBg,
            border = BorderStroke(
                1.dp,
                if (allSelected) tokens.emeraldDeep else tokens.surfaceContainerBorder
            ),
            shadowElevation = if (allSelected) 2.dp else 0.dp,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .matrixBouncePress(allInteraction, pressedScale = 0.95f)
                .clip(CircleShape)
                .clickable(
                    interactionSource = allInteraction,
                    indication = null,
                    onClick = onSelectAll
                )
                .testTag("${tagPrefix}_all")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = tr("الكل", "All"),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Black
                    ),
                    color = if (allSelected) tokens.onEmeraldDeep else tokens.textStrong
                )
                Surface(
                    shape = CircleShape,
                    color = if (allSelected) tokens.emeraldContainer else tokens.surfaceCard
                ) {
                    Text(
                        text = Formatters.formatCount(totalCount),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (allSelected) tokens.onEmeraldContainer else tokens.textStrong,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        val statusEntries = buildList {
            add(Triple(UnitStatus.OCCUPIED, occupiedCount, tokens.dotEmerald))
            add(Triple(UnitStatus.VACANT, vacantCount, tokens.dotMutedRing))
            add(Triple(UnitStatus.MAINTENANCE, maintenanceCount, tokens.dotAmber))
            if (showNotEligibleWhenZero || notEligibleCount > 0) {
                add(Triple(UnitStatus.NOT_ELIGIBLE, notEligibleCount, tokens.textMuted))
            }
        }

        statusEntries.forEach { (status, count, dotColor) ->
            val selected = selectedStatus == status && !viewingHoldOnly
            val pillInteraction = remember(status) { MutableInteractionSource() }
            val pillBg by animateColorAsState(
                targetValue = if (selected) tokens.emeraldDeep else tokens.surfaceContainer,
                animationSpec = tween(200, easing = MatrixPhysicsEasing),
                label = "${tagPrefix}_${status.name}_bg"
            )
            Surface(
                shape = CircleShape,
                color = pillBg,
                border = BorderStroke(
                    1.dp,
                    if (selected) tokens.emeraldDeep else tokens.surfaceContainerBorder
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .matrixBouncePress(pillInteraction, pressedScale = 0.95f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = pillInteraction,
                        indication = null,
                        onClick = { onSelectStatus(status) }
                    )
                    .testTag("${tagPrefix}_${status.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    if (selected) tokens.onEmeraldDeep else tokens.textMuted,
                                    CircleShape
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (selected) tokens.onEmeraldDeep else dotColor)
                        )
                    }
                    Text(
                        text = if (isEn) {
                            "${status.localizedLabel(lang)} (${Formatters.formatCount(count)})"
                        } else {
                            "${status.arabicLabel} ($count)"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (selected) tokens.onEmeraldDeep else tokens.textStrong
                    )
                }
            }
        }

        if (viewingHoldCount > 0 && onSelectViewingHold != null) {
            val holdInteraction = remember { MutableInteractionSource() }
            val holdBg by animateColorAsState(
                targetValue = if (viewingHoldOnly) tokens.emeraldDeep else tokens.surfaceContainer,
                animationSpec = tween(200, easing = MatrixPhysicsEasing),
                label = "${tagPrefix}_hold_bg"
            )
            Surface(
                shape = CircleShape,
                color = holdBg,
                border = BorderStroke(
                    1.dp,
                    if (viewingHoldOnly) tokens.emeraldDeep else tokens.surfaceContainerBorder
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .matrixBouncePress(holdInteraction, pressedScale = 0.95f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = holdInteraction,
                        indication = null,
                        onClick = onSelectViewingHold
                    )
                    .testTag("${tagPrefix}_reserved_viewing")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (viewingHoldOnly) tokens.onEmeraldDeep else tokens.dotBlue)
                    )
                    Text(
                        text = if (isEn) {
                            "Viewing Hold (${Formatters.formatCount(viewingHoldCount)})"
                        } else {
                            "محجوزة / معاينة ($viewingHoldCount)"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (viewingHoldOnly) tokens.onEmeraldDeep else tokens.textStrong
                    )
                }
            }
        }
    }
}

@Composable
fun UnitsArchitecturalHeaderCard(
    visualizerMode: UnitsVisualizerMode,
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
    lang: String,
    modifier: Modifier = Modifier,
    cardTestTag: String = "property_detail_matrix_card",
    sortTestTag: String = "property_detail_matrix_sort_toggle",
    toggleAllTestTag: String = "matrix_expand_collapse_all"
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val isEn = lang == "en"
    val toggleAllInteraction = remember { MutableInteractionSource() }
    val toggleIconRotation by animateFloatAsState(
        targetValue = if (allExpandedNow) 0f else 180f,
        animationSpec = tween(durationMillis = 250, easing = MatrixArrowEaseOut),
        label = "arch_toggle_all_rot"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceCard.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, tokens.cardBorder),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag(cardTestTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSort)
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .testTag(sortTestTag)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.surfaceContainer,
                    border = BorderStroke(1.dp, tokens.cardBorder),
                    modifier = Modifier.size(32.dp)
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
                                UnitsVisualizerMode.ELEVATION -> tr("مصفوفة الواجهة الهندسية", "Architectural Facade Matrix")
                                UnitsVisualizerMode.FLOOR_PLAN -> tr("مسقط الأدوار الهندسي", "2D Architectural Floor Plan")
                                UnitsVisualizerMode.SMART_GRID -> tr("شبكة الوحدات الذكية", "Smart Units Grid")
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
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
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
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
                            .defaultMinSize(minHeight = 40.dp)
                            .matrixBouncePress(toggleAllInteraction, pressedScale = 0.95f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = toggleAllInteraction,
                                indication = null,
                                onClick = onToggleExpandAll
                            )
                            .testTag(toggleAllTestTag)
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
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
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
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Black
                        ),
                        color = tokens.textStrong
                    )
                    Text(
                        text = distributionMetricLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.textMuted
                    )
                }
            }
        }
    }
}

@Composable
fun PropertyUnitsMatrixBody(
    propertyId: Long,
    visualizerMode: UnitsVisualizerMode,
    floorGroups: List<Pair<String, List<UnitEntity>>>,
    contexts: Map<Long, UnitMatrixContext>,
    selectedUnitId: Long?,
    activeStatusFilter: UnitStatus?,
    floorExpandOverrides: Map<String, Boolean>,
    selectedFloor: String?,
    onSelectFloor: (String) -> Unit,
    onToggleFloor: (String, Boolean) -> Unit,
    onToggleAllFloors: (Boolean) -> Unit,
    isMatrixSortAscending: Boolean,
    onToggleSort: () -> Unit,
    onSelectUnit: (UnitEntity) -> Unit,
    onLongClickUnit: (UnitEntity) -> Unit,
    overdueTenantIds: Set<Long>,
    colors: AppPalette,
    lang: String,
    currency: String,
    modifier: Modifier = Modifier,
    tileTagPrefix: String = "unit_grid_card"
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val isEn = lang == "en"
    val allUnitsCount = floorGroups.sumOf { it.second.size }
    val expandAllByDefault = activeStatusFilter != null || (floorGroups.size <= 4 && allUnitsCount <= 16)

    fun isFloorExpanded(floorName: String, unitsOnFloor: List<UnitEntity>): Boolean {
        floorExpandOverrides[floorName]?.let { return it }
        if (activeStatusFilter != null) {
            return unitsOnFloor.any { it.statusEnum == activeStatusFilter }
        }
        return expandAllByDefault || floorName == floorGroups.firstOrNull()?.first
    }

    val allExpandedNow = floorGroups.isNotEmpty() && floorGroups.all { (floorName, unitsOnFloor) ->
        isFloorExpanded(floorName, unitsOnFloor)
    }

    val floorRangeText = FloorMatrixHelper.floorDisplayRange(floorGroups.map { it.first }, lang)
    val distinctSizes = floorGroups.map { it.second.size }.distinct()
    val metricValue = if (distinctSizes.size == 1 && distinctSizes.first() > 0) {
        Formatters.formatCount(distinctSizes.first())
    } else {
        Formatters.formatCount(allUnitsCount)
    }
    val metricLabel = if (distinctSizes.size == 1 && distinctSizes.first() > 0) {
        if (isEn) "Units / Floor" else "وحدة / دور"
    } else {
        if (isEn) "Total Units" else "إجمالي الوحدات"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        UnitsArchitecturalHeaderCard(
            visualizerMode = visualizerMode,
            isMatrixSortAscending = isMatrixSortAscending,
            onToggleSort = onToggleSort,
            floorRangeText = floorRangeText,
            floorCount = floorGroups.size,
            showExpandAll = visualizerMode == UnitsVisualizerMode.ELEVATION && floorGroups.size > 1,
            allExpandedNow = allExpandedNow,
            onToggleExpandAll = { onToggleAllFloors(!allExpandedNow) },
            distributionMetricValue = metricValue,
            distributionMetricLabel = metricLabel,
            colors = colors,
            lang = lang,
            cardTestTag = "units_matrix_header_$propertyId",
            sortTestTag = "units_matrix_sort_$propertyId",
            toggleAllTestTag = "units_matrix_expand_all_$propertyId"
        )

        when (visualizerMode) {
            UnitsVisualizerMode.ELEVATION -> {
                floorGroups.forEach { (floorName, unitsOnFloor) ->
                    val expanded = isFloorExpanded(floorName, unitsOnFloor)
                    ArchitecturalFloorStripCard(
                        floorName = floorName,
                        unitsInFloor = unitsOnFloor,
                        displayUnits = unitsOnFloor,
                        contexts = contexts,
                        isExpanded = expanded,
                        onToggleExpand = { onToggleFloor(floorName, !expanded) },
                        selectedUnitId = selectedUnitId,
                        activeStatusFilter = activeStatusFilter,
                        onSelectUnit = onSelectUnit,
                        onLongClickUnit = onLongClickUnit,
                        colors = colors,
                        lang = lang,
                        overdueTenantIds = overdueTenantIds,
                        testTagPrefix = "units_floor_card_${propertyId}",
                        tileTagPrefix = tileTagPrefix,
                        floorToggleTagPrefix = "units_floor_toggle_${propertyId}"
                    )
                }
            }

            UnitsVisualizerMode.FLOOR_PLAN -> {
                val floorScroll = rememberScrollState()
                val activeFloor = selectedFloor?.takeIf { key -> floorGroups.any { it.first == key } }
                    ?: floorGroups.firstOrNull()?.first
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tokens.surfaceCard,
                    border = BorderStroke(1.dp, tokens.cardBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(floorScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            floorGroups.forEach { (floorName, unitsOnFloor) ->
                                val isFloorSelected = activeFloor == floorName
                                val occ = unitsOnFloor.count { it.statusEnum == UnitStatus.OCCUPIED }
                                val tabInteraction = remember(floorName) { MutableInteractionSource() }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isFloorSelected) tokens.emeraldDeep else tokens.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isFloorSelected) tokens.emeraldDeep else tokens.surfaceContainerBorder
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .matrixBouncePress(tabInteraction, pressedScale = 0.95f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(
                                            interactionSource = tabInteraction,
                                            indication = null,
                                            onClick = { onSelectFloor(floorName) }
                                        )
                                        .testTag("units_floor_plan_tab_${propertyId}_${floorName}")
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
                                            color = if (isFloorSelected) tokens.onEmeraldDeep else tokens.textStrong
                                        )
                                        Text(
                                            text = if (isEn) "$occ/${unitsOnFloor.size} Occ." else "$occ/${unitsOnFloor.size} مؤجرة",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isFloorSelected) tokens.emeraldSoftLabel else tokens.textMuted
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = activeFloor,
                            transitionSpec = {
                                (slideInHorizontally(tween(240, easing = MatrixPhysicsEasing)) { it / 6 } +
                                    fadeIn(tween(240, easing = MatrixPhysicsEasing))) togetherWith
                                    (slideOutHorizontally(tween(180, easing = MatrixPhysicsEasing)) { -it / 6 } +
                                        fadeOut(tween(160, easing = MatrixPhysicsEasing)))
                            },
                            label = "units_floor_plan_${propertyId}"
                        ) { floorKey ->
                            val currentUnits = floorGroups.find { it.first == floorKey }?.second.orEmpty()
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                currentUnits.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { unit ->
                                            val ctx = contexts[unit.id]
                                            val hasOverdue = ctx?.activeTenants?.any { it.id in overdueTenantIds } == true
                                            ArchitecturalMatrixUnitTile(
                                                unit = unit,
                                                context = ctx,
                                                isSelected = selectedUnitId == unit.id,
                                                dimmed = false,
                                                hasOverduePayment = hasOverdue,
                                                onClick = { onSelectUnit(unit) },
                                                onLongClick = { onLongClickUnit(unit) },
                                                colors = colors,
                                                lang = lang,
                                                showRentAmount = true,
                                                showStatusBadge = false,
                                                currency = currency,
                                                testTag = "${tileTagPrefix}_${unit.id}",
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

            UnitsVisualizerMode.SMART_GRID -> {
                floorGroups.forEach { (floorName, unitsOnFloor) ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.surfaceCard,
                        border = BorderStroke(1.dp, tokens.cardBorder),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        ) {
                            val gridCols = when {
                                maxWidth >= 680.dp -> 5
                                maxWidth >= 480.dp -> 4
                                else -> 3
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatFloorDisplay(floorName, lang),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = tokens.emeraldContainer
                                    )
                                    FloorStatusDotsPill(
                                        unitsInFloor = unitsOnFloor,
                                        contexts = contexts,
                                        colors = colors
                                    )
                                }
                                unitsOnFloor.chunked(gridCols).forEach { rowUnits ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowUnits.forEach { unit ->
                                            val ctx = contexts[unit.id]
                                            val hasOverdue = ctx?.activeTenants?.any { it.id in overdueTenantIds } == true
                                            ArchitecturalMatrixUnitTile(
                                                unit = unit,
                                                context = ctx,
                                                isSelected = selectedUnitId == unit.id,
                                                dimmed = false,
                                                hasOverduePayment = hasOverdue,
                                                onClick = { onSelectUnit(unit) },
                                                onLongClick = { onLongClickUnit(unit) },
                                                colors = colors,
                                                lang = lang,
                                                showRentAmount = false,
                                                showStatusBadge = false,
                                                currency = currency,
                                                testTag = "${tileTagPrefix}_${unit.id}",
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
