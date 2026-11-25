package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Villa
import androidx.compose.material.icons.rounded.Warehouse
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.LeadStatus
import com.example.data.local.LeaseGroupUnitCrossRef
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyType
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.localization.formatFloorDisplay
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.localizedLabel
import com.example.localization.tr
import androidx.compose.ui.graphics.lerp
import com.example.ui.theme.AppPalette
import com.example.ui.theme.ensureMinContrast
import com.example.utils.Formatters

val MatrixPhysicsEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
val MatrixArrowEaseOut = CubicBezierEasing(0f, 0f, 0.2f, 1f)

@Immutable
data class MatrixVisualTokens(
    val canvasSurface: Color,
    val surfaceContainer: Color,
    val surfaceContainerBorder: Color,
    val surfaceCard: Color,
    val cardBorder: Color,
    val emeraldDeep: Color,
    val emeraldContainer: Color,
    val onEmeraldDeep: Color,
    val onEmeraldContainer: Color,
    val emeraldSoftLabel: Color,
    val expandedCapsuleTop: Color,
    val expandedCapsuleBottom: Color,
    val expandedCapsuleBorder: Color,
    val expandedCapsuleTitle: Color,
    val expandedCapsuleSubtitle: Color,
    val occupiedTileBg: Color,
    val occupiedTileBorder: Color,
    val vacantTileBg: Color,
    val vacantTileBorder: Color,
    val maintTileBg: Color,
    val maintTileBorder: Color,
    val maintText: Color,
    val dotEmerald: Color,
    val dotAmber: Color,
    val dotBlue: Color,
    val dotError: Color,
    val dotMutedRing: Color,
    val textStrong: Color,
    val textSecondary: Color,
    val textMuted: Color
)

@Composable
fun rememberMatrixVisualTokens(colors: AppPalette): MatrixVisualTokens {
    return remember(colors) {
        val deepAnchor = if (colors.isDark) colors.primary else colors.primaryDeep
        val containerAnchor = if (colors.isDark) colors.primaryAccent else colors.primary
        val onDeep = ensureMinContrast(colors.onPrimary, deepAnchor, minRatio = 4.5, preferLight = true)
        val onContainer = ensureMinContrast(colors.onPrimary, containerAnchor, minRatio = 4.5, preferLight = true)
        val softOnDeep = lerp(onDeep, deepAnchor, 0.22f)
        val occupiedBg = if (!colors.isDark) {
            lerp(colors.surface, colors.surfaceSubtle, 0.65f)
        } else {
            colors.surfaceSubtle
        }
        val occupiedBorder = if (!colors.isDark) {
            lerp(colors.border, colors.primaryAccent, 0.22f)
        } else {
            colors.border
        }
        val capsuleTop = colors.surfaceSubtle
        val capsuleBottom = lerp(
            colors.surfaceSubtle,
            colors.primaryAccent,
            if (colors.isDark) 0.14f else 0.08f
        )

        MatrixVisualTokens(
            canvasSurface = colors.canvasBg,
            surfaceContainer = colors.surfaceSubtle,
            surfaceContainerBorder = colors.border,
            surfaceCard = colors.surface,
            cardBorder = colors.border,
            emeraldDeep = deepAnchor,
            emeraldContainer = containerAnchor,
            onEmeraldDeep = onDeep,
            onEmeraldContainer = onContainer,
            emeraldSoftLabel = softOnDeep,
            expandedCapsuleTop = capsuleTop,
            expandedCapsuleBottom = capsuleBottom,
            expandedCapsuleBorder = colors.primaryAccent.copy(alpha = if (colors.isDark) 0.45f else 0.35f),
            expandedCapsuleTitle = colors.textPrimary,
            expandedCapsuleSubtitle = colors.textMuted,
            occupiedTileBg = occupiedBg,
            occupiedTileBorder = occupiedBorder,
            vacantTileBg = colors.surface,
            vacantTileBorder = colors.inputBorder.copy(alpha = 0.75f),
            maintTileBg = colors.amberBackground,
            maintTileBorder = colors.amberBorder,
            maintText = colors.amberText,
            dotEmerald = colors.successText,
            dotAmber = if (colors.isDark) colors.amberText else colors.tertiary,
            dotBlue = colors.secondaryAccent,
            dotError = colors.error,
            dotMutedRing = colors.textMuted,
            textStrong = colors.textPrimary,
            textSecondary = colors.textMuted,
            textMuted = colors.textMuted
        )
    }
}

fun Modifier.matrixBouncePress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(durationMillis = 140, easing = MatrixPhysicsEasing),
        label = "matrix_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private fun Modifier.dashedRoundedBorder(
    color: Color,
    strokeWidth: Dp = 1.4.dp,
    cornerRadius: Dp = 12.dp,
    dashLength: Dp = 5.dp,
    gapLength: Dp = 4.dp
): Modifier = this.drawWithContent {
    drawContent()
    val strokePx = strokeWidth.toPx()
    val cornerPx = cornerRadius.toPx()
    val dashPx = dashLength.toPx()
    val gapPx = gapLength.toPx()
    drawRoundRect(
        color = color,
        cornerRadius = CornerRadius(cornerPx, cornerPx),
        style = Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f)
        )
    )
}

enum class UnitUsageKind(
    val arabicLabel: String,
    val englishLabel: String,
    val arabicPluralLabel: String,
    val englishPluralLabel: String,
    val icon: ImageVector
) {
    APARTMENT("شقة سكنية", "Apartment", "شقق", "Apts", Icons.Rounded.Apartment),
    OFFICE("مكتب تجاري", "Commercial Office", "مكاتب", "Offices", Icons.Rounded.BusinessCenter),
    SHOP("محل تجاري", "Retail Shop", "محلات", "Shops", Icons.Rounded.Storefront),
    WAREHOUSE("مستودع", "Warehouse", "مستودعات", "Warehouses", Icons.Rounded.Warehouse),
    STUDIO("استوديو", "Studio", "استوديوهات", "Studios", Icons.Rounded.MeetingRoom),
    VILLA("فيلا", "Villa", "فلل", "Villas", Icons.Rounded.Villa),
    DUPLEX("دوبلكس", "Duplex", "دوبلكس", "Duplexes", Icons.Rounded.Home),
    ANNEX("ملحق", "Annex", "ملاحق", "Annexes", Icons.Rounded.Home),
    UNIT("وحدة", "Unit", "وحدات", "Units", Icons.Rounded.DoorFront);

    fun label(lang: String): String = if (lang == "en") englishLabel else arabicLabel
    fun pluralLabel(lang: String): String = if (lang == "en") englishPluralLabel else arabicPluralLabel
}

data class LinkedUnitPerson(
    val tenantId: Long?,
    val displayName: String,
    val phone: String,
    val role: UnitPersonRole,
    val isPrimaryContractTenant: Boolean,
    val tenantEntity: TenantEntity?
)

data class UnitMatrixContext(
    val unit: UnitEntity,
    val activeTenants: List<TenantEntity>,
    val linkedPersons: List<LinkedUnitPerson>,
    val usageKind: UnitUsageKind,
    val hasScheduledViewingLead: Boolean,
    val activeLeadNames: List<String>
) {
    val primaryTenant: TenantEntity?
        get() = activeTenants.firstOrNull()

    val primaryPersonName: String?
        get() = primaryTenant?.fullName?.takeIf { it.isNotBlank() }
            ?: linkedPersons.firstOrNull()?.displayName?.takeIf { it.isNotBlank() }

    val totalPeopleCount: Int
        get() = linkedPersons.size
}

object FloorMatrixHelper {

    fun normalizeAsciiDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Natural architectural elevation rank (multiplied by 10 to leave clean mezzanine slots):
     * Basement 2 -> -20, Basement 1 -> -10, Ground -> 0, Mezzanine -> 5,
     * First -> 10, Second -> 20, ..., Annex -> 10000, Roof -> 10100.
     */
    fun extractFloorSortRank(floor: String): Int {
        val raw = normalizeAsciiDigits(floor).trim().lowercase()
        raw.toIntOrNull()?.let { return it * 10 }

        val firstInt = Regex("-?\\d+").find(raw)?.value?.toIntOrNull()

        return when {
            raw.contains("قبو") || raw.contains("بدروم") || raw.contains("تسوية") ||
                raw.contains("سرداب") || raw.contains("basement") || Regex("^b\\d*$").matches(raw) -> {
                val depth = firstInt?.let { kotlin.math.abs(it) }?.coerceAtLeast(1) ?: 1
                -depth * 10
            }
            raw.contains("أرض") || raw.contains("ارض") || raw.contains("ground") || raw == "g" -> 0
            raw.contains("ميزان") || raw.contains("mezz") || raw == "m" || Regex("^m\\d+$").matches(raw) -> {
                5 + (firstInt?.coerceIn(0, 4) ?: 0)
            }
            raw.contains("سطح") || raw.contains("روف") || raw.contains("roof") -> 10100
            raw.contains("ملحق") || raw.contains("علوي") || raw.contains("annex") -> 10000
            firstInt != null -> firstInt * 10
            raw.contains("أول") || raw.contains("اول") || raw.contains("first") -> 10
            raw.contains("ثان") || raw.contains("second") -> 20
            raw.contains("ثالث") || raw.contains("third") -> 30
            raw.contains("رابع") || raw.contains("fourth") -> 40
            raw.contains("خامس") || raw.contains("fifth") -> 50
            raw.contains("سادس") || raw.contains("sixth") -> 60
            raw.contains("سابع") || raw.contains("seventh") -> 70
            raw.contains("ثامن") || raw.contains("eighth") -> 80
            raw.contains("تاسع") || raw.contains("ninth") -> 90
            raw.contains("عاشر") || raw.contains("tenth") -> 100
            else -> 9000
        }
    }

    fun unitNumberSortRank(unitNumber: String): Int {
        val asciiDigits = normalizeAsciiDigits(unitNumber).trim()
        return Regex("-?\\d+").find(asciiDigits)?.value?.toIntOrNull() ?: Int.MAX_VALUE
    }

    fun floorBadgeShortLabel(floor: String, lang: String): String {
        val raw = normalizeAsciiDigits(floor).trim()
        val lower = raw.lowercase()
        val firstInt = Regex("-?\\d+").find(lower)?.value?.toIntOrNull()
        val rank = extractFloorSortRank(raw)

        return when {
            rank < 0 -> {
                val depth = kotlin.math.abs(rank / 10).coerceAtLeast(1)
                if (lang == "en") "B$depth" else if (depth > 1 || firstInt != null) "ق$depth" else "قبو"
            }
            rank == 0 -> if (lang == "en") "G" else "أرضي"
            rank in 5..9 -> {
                val sub = rank - 5
                if (lang == "en") if (sub > 0) "M$sub" else "M" else if (sub > 0) "م$sub" else "ميزانين"
            }
            rank == 10000 -> if (lang == "en") "AX" else "ملحق"
            rank == 10100 -> if (lang == "en") "RF" else "سطح"
            raw.toIntOrNull() != null -> raw
            rank in 10..990 && rank % 10 == 0 -> (rank / 10).toString()
            else -> raw.take(4)
        }
    }

    fun floorDisplayRange(
        floorKeysInOrder: List<String>,
        lang: String
    ): String {
        if (floorKeysInOrder.isEmpty()) return ""
        val asc = floorKeysInOrder.sortedBy { extractFloorSortRank(it) }
        val minLabel = floorBadgeShortLabel(asc.first(), lang)
        val maxLabel = floorBadgeShortLabel(asc.last(), lang)
        return if (minLabel == maxLabel) minLabel else "$minLabel - $maxLabel"
    }

    fun inferUnitUsage(
        unit: UnitEntity,
        propertyType: PropertyType
    ): UnitUsageKind {
        val text = "${unit.unitNumber} ${unit.notes} ${unit.floor}".lowercase()
        return when {
            text.contains("مكتب") || text.contains("office") -> UnitUsageKind.OFFICE
            text.contains("محل") || text.contains("معرض") || text.contains("shop") || text.contains("store") -> UnitUsageKind.SHOP
            text.contains("مستودع") || text.contains("مخزن") || text.contains("warehouse") || text.contains("storage") -> UnitUsageKind.WAREHOUSE
            text.contains("استوديو") || text.contains("studio") -> UnitUsageKind.STUDIO
            text.contains("دوبلكس") || text.contains("duplex") -> UnitUsageKind.DUPLEX
            text.contains("فيلا") || text.contains("villa") -> UnitUsageKind.VILLA
            text.contains("ملحق") || text.contains("annex") -> UnitUsageKind.ANNEX
            propertyType == PropertyType.WAREHOUSE -> UnitUsageKind.WAREHOUSE
            propertyType == PropertyType.COMMERCIAL -> UnitUsageKind.OFFICE
            propertyType == PropertyType.VILLA || propertyType == PropertyType.VILLA_COMPLEX -> UnitUsageKind.VILLA
            propertyType == PropertyType.DUPLEX -> UnitUsageKind.DUPLEX
            else -> UnitUsageKind.APARTMENT
        }
    }

    fun compactPersonName(fullName: String): String {
        val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> ""
            parts.size == 1 -> parts.first()
            else -> "${parts[0]} ${parts[1].first()}."
        }
    }

    fun buildUnitMatrixContextMap(
        units: List<UnitEntity>,
        propertyType: PropertyType,
        tenants: List<TenantEntity>,
        personUnitRoles: List<PersonUnitRoleEntity>,
        leaseGroupUnits: List<LeaseGroupUnitCrossRef>,
        marketingLeads: List<MarketingLeadEntity>
    ): Map<Long, UnitMatrixContext> {
        val tenantsById = tenants.associateBy { it.id }
        val activeTenantsByUnitId = LinkedHashMap<Long, MutableList<TenantEntity>>()
        tenants.asSequence().filter { it.isActive }.forEach { tenant ->
            tenant.allUnitIds.forEach { uid ->
                activeTenantsByUnitId.getOrPut(uid) { mutableListOf() }.add(tenant)
            }
        }

        val unitIdsByLeaseGroupId = leaseGroupUnits.groupBy(
            keySelector = { it.leaseGroupId },
            valueTransform = { it.unitId }
        )

        val rolesByUnitId = LinkedHashMap<Long, MutableList<PersonUnitRoleEntity>>()
        personUnitRoles.forEach { role ->
            role.unitId?.let { uid ->
                rolesByUnitId.getOrPut(uid) { mutableListOf() }.add(role)
            }
            role.leaseGroupId?.let { lgId ->
                unitIdsByLeaseGroupId[lgId].orEmpty().forEach { uid ->
                    rolesByUnitId.getOrPut(uid) { mutableListOf() }.add(role)
                }
            }
        }

        val viewingLeadsByUnitId = LinkedHashMap<Long, MutableList<String>>()
        marketingLeads.asSequence()
            .filter { it.statusEnum == LeadStatus.VIEWING_SCHEDULED }
            .forEach { lead ->
                val targetIds = (listOfNotNull(lead.unitId) + lead.desiredUnitIds).distinct()
                targetIds.forEach { uid ->
                    viewingLeadsByUnitId.getOrPut(uid) { mutableListOf() }.add(lead.fullName)
                }
            }

        val result = LinkedHashMap<Long, UnitMatrixContext>(units.size)
        for (unit in units) {
            val activeList = activeTenantsByUnitId[unit.id].orEmpty()
            val rolesList = rolesByUnitId[unit.id].orEmpty()

            val people = mutableListOf<LinkedUnitPerson>()
            val seenKeys = HashSet<String>()

            activeList.forEach { tenant ->
                val key = "T_${tenant.id}"
                if (seenKeys.add(key)) {
                    people.add(
                        LinkedUnitPerson(
                            tenantId = tenant.id,
                            displayName = tenant.fullName,
                            phone = tenant.primaryPhone,
                            role = UnitPersonRole.TENANT,
                            isPrimaryContractTenant = true,
                            tenantEntity = tenant
                        )
                    )
                }
            }

            rolesList.forEach { role ->
                val linkedTenant = tenantsById[role.tenantId]
                val name = role.personName.ifBlank { linkedTenant?.fullName.orEmpty() }.trim()
                val phone = role.phoneOverride.ifBlank { linkedTenant?.primaryPhone.orEmpty() }.trim()
                if (name.isNotBlank()) {
                    val key = if (role.personName.isBlank()) "T_${role.tenantId}" else "R_${role.tenantId}_${name.lowercase()}_${role.roleEnum.name}"
                    if (seenKeys.add(key)) {
                        people.add(
                            LinkedUnitPerson(
                                tenantId = linkedTenant?.id,
                                displayName = name,
                                phone = phone,
                                role = role.roleEnum,
                                isPrimaryContractTenant = false,
                                tenantEntity = linkedTenant
                            )
                        )
                    }
                }
            }

            val leadNames = viewingLeadsByUnitId[unit.id].orEmpty().distinct()
            result[unit.id] = UnitMatrixContext(
                unit = unit,
                activeTenants = activeList,
                linkedPersons = people,
                usageKind = inferUnitUsage(unit, propertyType),
                hasScheduledViewingLead = unit.statusEnum == UnitStatus.VACANT && leadNames.isNotEmpty(),
                activeLeadNames = leadNames
            )
        }
        return result
    }

    fun formatFloorSummaryText(
        unitsInFloor: List<UnitEntity>,
        contexts: Map<Long, UnitMatrixContext>,
        lang: String
    ): String {
        val total = unitsInFloor.size
        val isEn = lang == "en"
        val usages = unitsInFloor.mapNotNull { contexts[it.id]?.usageKind }.distinct()
        val unitWord = if (usages.size == 1) {
            usages.first().pluralLabel(lang)
        } else {
            if (isEn) "Units" else "وحدات"
        }

        val occ = unitsInFloor.count { it.statusEnum == UnitStatus.OCCUPIED }
        val vac = unitsInFloor.count { it.statusEnum == UnitStatus.VACANT }
        val maint = unitsInFloor.count { it.statusEnum == UnitStatus.MAINTENANCE }
        val inelig = unitsInFloor.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }

        val parts = mutableListOf<String>()
        if (occ > 0 && occ < total) {
            parts.add(if (isEn) "$occ Occ" else "$occ مؤجرة")
        }
        if (vac > 0 && vac < total) {
            parts.add(if (isEn) "$vac Vac" else "$vac شاغرة")
        }
        if (maint > 0) {
            parts.add(if (isEn) "$maint Maint" else "$maint صيانة")
        }
        if (inelig > 0 && inelig < total) {
            parts.add(if (isEn) "$inelig Hold" else "$inelig موقوفة")
        }

        val mixedUsageSnippet = if (parts.isEmpty() && usages.size > 1) {
            val groupedUsages = unitsInFloor
                .mapNotNull { contexts[it.id]?.usageKind }
                .groupingBy { it }
                .eachCount()
            groupedUsages.entries.joinToString(" • ") { (kind, count) ->
                if (count == 1) kind.label(lang).substringBefore(" ") else "$count ${kind.pluralLabel(lang)}"
            }
        } else ""

        val statusSnippet = when {
            parts.isNotEmpty() -> parts.joinToString(" • ")
            mixedUsageSnippet.isNotBlank() -> mixedUsageSnippet
            occ == total && total > 0 -> ""
            vac == total && total > 0 -> if (isEn) "All Vacant" else "شاغرة بالكامل"
            inelig == total && total > 0 -> if (isEn) "Not Eligible" else "غير مؤهلة"
            else -> ""
        }

        val countPrefix = if (isEn) "${Formatters.formatCount(total)} $unitWord" else "$total $unitWord"
        return if (statusSnippet.isNotBlank()) "$countPrefix ($statusSnippet)" else countPrefix
    }
}

@Composable
fun FloorCapsuleBadge(
    floorLabel: String,
    unitsCount: Int,
    isExpanded: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    colors: AppPalette,
    lang: String,
    modifier: Modifier = Modifier,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val shortCode = FloorMatrixHelper.floorBadgeShortLabel(floorLabel, lang)
    val interactionSource = remember { MutableInteractionSource() }

    val capsuleHeight by animateDpAsState(
        targetValue = if (isExpanded) 80.dp else 56.dp,
        animationSpec = tween(durationMillis = 250, easing = MatrixPhysicsEasing),
        label = "capsule_height"
    )
    val topBg by animateColorAsState(
        targetValue = if (isExpanded) tokens.expandedCapsuleTop else tokens.emeraldDeep,
        animationSpec = tween(durationMillis = 250, easing = MatrixPhysicsEasing),
        label = "capsule_top_bg"
    )
    val bottomBg by animateColorAsState(
        targetValue = if (isExpanded) tokens.expandedCapsuleBottom else tokens.emeraldDeep,
        animationSpec = tween(durationMillis = 250, easing = MatrixPhysicsEasing),
        label = "capsule_bottom_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isExpanded) tokens.expandedCapsuleBorder else tokens.emeraldContainer.copy(alpha = 0.55f),
        animationSpec = tween(durationMillis = 250, easing = MatrixPhysicsEasing),
        label = "capsule_border"
    )
    val labelColor by animateColorAsState(
        targetValue = if (isExpanded) tokens.expandedCapsuleSubtitle else tokens.emeraldSoftLabel,
        animationSpec = tween(durationMillis = 220, easing = MatrixPhysicsEasing),
        label = "capsule_label"
    )
    val codeColor by animateColorAsState(
        targetValue = if (isExpanded) tokens.expandedCapsuleTitle else tokens.onEmeraldDeep,
        animationSpec = tween(durationMillis = 220, easing = MatrixPhysicsEasing),
        label = "capsule_code"
    )
    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 250, easing = MatrixArrowEaseOut),
        label = "capsule_arrow_rotation"
    )

    Box(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.matrixBouncePress(interactionSource, pressedScale = 0.95f)
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            shadowElevation = if (isExpanded) 1.dp else 2.dp,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .width(50.dp)
                .height(capsuleHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(topBg, bottomBg)))
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick
                        )
                    } else Modifier
                )
        ) {
            Column(
                modifier = Modifier.padding(vertical = 6.dp, horizontal = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tr("الدور", "Floor"),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = labelColor,
                    maxLines = 1
                )
                Text(
                    text = shortCode,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = if (shortCode.length > 2) 12.sp else 16.sp,
                        lineHeight = if (shortCode.length > 2) 15.sp else 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = codeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showChevron) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = labelColor,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { rotationZ = arrowRotation }
                    )
                } else {
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }

        // Floating circular unit count badge at top-start when collapsed
        AnimatedVisibility(
            visible = !isExpanded,
            enter = scaleIn(tween(180, easing = MatrixPhysicsEasing)) + fadeIn(tween(160)),
            exit = scaleOut(tween(140, easing = MatrixPhysicsEasing)) + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-5).dp, y = (-5).dp)
        ) {
            Surface(
                shape = CircleShape,
                color = tokens.emeraldContainer,
                border = BorderStroke(2.dp, tokens.surfaceCard),
                shadowElevation = 2.dp,
                modifier = Modifier.size(20.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = Formatters.formatCount(unitsCount),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.onEmeraldContainer,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun FloorStatusDotsPill(
    unitsInFloor: List<UnitEntity>,
    contexts: Map<Long, UnitMatrixContext>,
    colors: AppPalette,
    modifier: Modifier = Modifier
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val maxDots = 10
    val shown = unitsInFloor.take(maxDots)
    val overflow = (unitsInFloor.size - maxDots).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.surfaceContainer,
        border = BorderStroke(1.dp, tokens.surfaceContainerBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            shown.forEach { unit ->
                val ctx = contexts[unit.id]
                val isWarehouseOrSpecial = ctx?.usageKind == UnitUsageKind.WAREHOUSE
                when {
                    ctx?.hasScheduledViewingLead == true -> {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(tokens.dotBlue)
                        )
                    }
                    unit.statusEnum == UnitStatus.MAINTENANCE -> {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(tokens.dotAmber)
                        )
                    }
                    unit.statusEnum == UnitStatus.VACANT -> {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .border(1.2.dp, tokens.dotMutedRing, CircleShape)
                        )
                    }
                    unit.statusEnum == UnitStatus.OCCUPIED && isWarehouseOrSpecial -> {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(tokens.dotBlue)
                        )
                    }
                    unit.statusEnum == UnitStatus.OCCUPIED -> {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(tokens.dotEmerald)
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(tokens.dotMutedRing.copy(alpha = 0.5f))
                        )
                    }
                }
            }
            if (overflow > 0) {
                Text(
                    text = "+$overflow",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = tokens.textMuted
                )
            }
        }
    }
}

@Composable
fun ArchitecturalFloorStripCard(
    floorName: String,
    unitsInFloor: List<UnitEntity>,
    displayUnits: List<UnitEntity>,
    contexts: Map<Long, UnitMatrixContext>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    selectedUnitId: Long?,
    activeStatusFilter: UnitStatus?,
    onSelectUnit: (UnitEntity) -> Unit,
    onLongClickUnit: (UnitEntity) -> Unit,
    colors: AppPalette,
    lang: String,
    accentColor: Color = colors.primary,
    onAccentColor: Color = colors.onPrimary,
    overdueTenantIds: Set<Long> = emptySet(),
    testTagPrefix: String = "floor_card",
    tileTagPrefix: String = "matrix_unit_tile",
    floorToggleTagPrefix: String = "floor_expand_toggle",
    useUnitDotTestTags: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val summaryText = FloorMatrixHelper.formatFloorSummaryText(unitsInFloor, contexts, lang)
    val summaryInteraction = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(tween(durationMillis = 250, easing = MatrixPhysicsEasing))
            .testTag("${testTagPrefix}_${floorName}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FloorCapsuleBadge(
            floorLabel = floorName,
            unitsCount = unitsInFloor.size,
            isExpanded = isExpanded,
            accentColor = accentColor,
            onAccentColor = onAccentColor,
            colors = colors,
            lang = lang,
            onClick = onToggleExpand,
            modifier = Modifier.testTag("${floorToggleTagPrefix}_${floorName}")
        )

        AnimatedContent(
            targetState = isExpanded,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                if (targetState) {
                    fadeIn(tween(durationMillis = 240, easing = MatrixPhysicsEasing)) togetherWith
                        fadeOut(tween(durationMillis = 120, easing = MatrixPhysicsEasing))
                } else {
                    fadeIn(tween(durationMillis = 190, delayMillis = 110, easing = MatrixPhysicsEasing)) togetherWith
                        fadeOut(tween(durationMillis = 220, easing = MatrixPhysicsEasing))
                }.using(
                    SizeTransform(clip = false) { _, _ ->
                        tween(durationMillis = 250, easing = MatrixPhysicsEasing)
                    }
                )
            },
            label = "floor_strip_content_${floorName}"
        ) { expandedNow ->
            if (!expandedNow) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tokens.surfaceCard,
                    border = BorderStroke(1.dp, tokens.cardBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .matrixBouncePress(summaryInteraction, pressedScale = 0.98f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = summaryInteraction,
                            indication = null,
                            onClick = onToggleExpand
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FloorStatusDotsPill(
                                unitsInFloor = unitsInFloor,
                                contexts = contexts,
                                colors = colors
                            )
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tokens.textStrong,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = tr("توسيع", "Expand"),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tokens.textMuted
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            } else {
                if (displayUnits.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.vacantTileBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .dashedRoundedBorder(color = tokens.vacantTileBorder, cornerRadius = 12.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = tr("لا توجد وحدات مطابقة بهذا الدور", "No matching units on this floor"),
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textMuted
                            )
                        }
                    }
                } else {
                    val slideDirection = if (isRtl) 1f else -1f
                    val enterShiftPx = with(density) { 12.dp.toPx() } * slideDirection
                    val exitShiftPx = with(density) { 10.dp.toPx() } * slideDirection
                    val transition = this.transition

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val cols = when {
                            maxWidth >= 600.dp -> 6
                            maxWidth >= 460.dp -> 5
                            else -> 4
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            displayUnits.chunked(cols).forEachIndexed { rowIndex, rowUnits ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowUnits.forEachIndexed { colIndex, unit ->
                                        val tileIndex = rowIndex * cols + colIndex
                                        val slot = tileIndex % 4
                                        val enterDelay = 15 + slot * 20
                                        val exitDelay = slot * 20

                                        val tileProgress by transition.animateFloat(
                                            transitionSpec = {
                                                if (targetState == EnterExitState.Visible) {
                                                    tween(
                                                        durationMillis = 260,
                                                        delayMillis = enterDelay,
                                                        easing = MatrixPhysicsEasing
                                                    )
                                                } else {
                                                    tween(
                                                        durationMillis = 180,
                                                        delayMillis = exitDelay,
                                                        easing = MatrixPhysicsEasing
                                                    )
                                                }
                                            },
                                            label = "unit_physics_${unit.id}"
                                        ) { state ->
                                            if (state == EnterExitState.Visible) 1f else 0f
                                        }

                                        val isEntering = transition.targetState == EnterExitState.Visible
                                        val tx = if (isEntering) {
                                            (1f - tileProgress) * enterShiftPx
                                        } else {
                                            (1f - tileProgress) * exitShiftPx
                                        }
                                        val sc = if (isEntering) {
                                            0.97f + 0.03f * tileProgress
                                        } else {
                                            0.96f + 0.04f * tileProgress
                                        }

                                        val ctx = contexts[unit.id]
                                        val tenantId = ctx?.primaryTenant?.id
                                        val hasOverdue = tenantId != null && tenantId in overdueTenantIds
                                        ArchitecturalMatrixUnitTile(
                                            unit = unit,
                                            context = ctx,
                                            isSelected = selectedUnitId == unit.id,
                                            dimmed = activeStatusFilter != null && unit.statusEnum != activeStatusFilter,
                                            hasOverduePayment = hasOverdue,
                                            exposeStatusDotTag = useUnitDotTestTags,
                                            onClick = { onSelectUnit(unit) },
                                            onLongClick = { onLongClickUnit(unit) },
                                            colors = colors,
                                            lang = lang,
                                            testTag = "${tileTagPrefix}_${unit.id}",
                                            modifier = Modifier
                                                .weight(1f)
                                                .graphicsLayer {
                                                    translationX = tx
                                                    scaleX = sc
                                                    scaleY = sc
                                                    alpha = tileProgress.coerceIn(0f, 1f)
                                                }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArchitecturalMatrixUnitTile(
    unit: UnitEntity,
    context: UnitMatrixContext?,
    isSelected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    colors: AppPalette,
    lang: String,
    modifier: Modifier = Modifier,
    hasOverduePayment: Boolean = false,
    exposeStatusDotTag: Boolean = false,
    showRentAmount: Boolean = false,
    showStatusBadge: Boolean = false,
    currency: String = "",
    testTag: String = "matrix_unit_tile_${unit.id}"
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val interactionSource = remember { MutableInteractionSource() }
    val hasViewingHold = context?.hasScheduledViewingLead == true
    val isMaintenance = unit.statusEnum == UnitStatus.MAINTENANCE
    val isVacant = unit.statusEnum == UnitStatus.VACANT && !hasViewingHold
    val isWarehouse = context?.usageKind == UnitUsageKind.WAREHOUSE

    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 1.02f else 1f,
        animationSpec = tween(durationMillis = 220, easing = MatrixPhysicsEasing),
        label = "unit_selection_scale"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.dp else 1.dp,
        animationSpec = tween(durationMillis = 200, easing = MatrixPhysicsEasing),
        label = "unit_border_width"
    )

    val tileBg = when {
        isMaintenance -> tokens.maintTileBg
        hasViewingHold -> tokens.occupiedTileBg
        isVacant -> tokens.vacantTileBg
        unit.statusEnum == UnitStatus.NOT_ELIGIBLE -> colors.surfaceSubtle
        else -> tokens.occupiedTileBg
    }

    val solidBorderColor = when {
        isSelected -> tokens.emeraldContainer
        isMaintenance -> tokens.maintTileBorder
        hasViewingHold -> tokens.dotBlue.copy(alpha = 0.7f)
        unit.statusEnum == UnitStatus.NOT_ELIGIBLE -> colors.border
        else -> tokens.occupiedTileBorder
    }

    val useDashedVacantBorder = isVacant && !isSelected
    val usageKind = context?.usageKind ?: UnitUsageKind.UNIT

    val tileIcon = when {
        isMaintenance -> Icons.Rounded.Handyman
        unit.statusEnum == UnitStatus.NOT_ELIGIBLE -> Icons.Rounded.Block
        hasViewingHold -> Icons.Rounded.BookmarkAdded
        isWarehouse -> Icons.Rounded.Inventory2
        usageKind != UnitUsageKind.UNIT -> usageKind.icon
        unit.statusEnum == UnitStatus.OCCUPIED -> Icons.Rounded.DoorFront
        else -> Icons.Rounded.MeetingRoom
    }

    val iconTint = when {
        isMaintenance -> tokens.maintText
        hasViewingHold -> tokens.dotBlue
        isVacant -> tokens.dotMutedRing
        unit.statusEnum == UnitStatus.NOT_ELIGIBLE -> tokens.textMuted
        else -> tokens.textSecondary
    }

    val statusDotColor = when {
        hasOverduePayment -> tokens.dotError
        hasViewingHold -> tokens.dotBlue
        unit.statusEnum == UnitStatus.OCCUPIED -> tokens.dotEmerald
        isMaintenance -> tokens.dotAmber
        else -> tokens.dotMutedRing
    }

    val peopleCount = context?.totalPeopleCount ?: 0
    val primaryPerson = context?.primaryPersonName
    val shortBottomLabel = when {
        isMaintenance -> tr("صيانة", "Maint.")
        primaryPerson != null -> {
            val base = FloorMatrixHelper.compactPersonName(primaryPerson)
            if (peopleCount > 1) "$base +${peopleCount - 1}" else base
        }
        hasViewingHold -> tr("معاينة", "Viewing")
        else -> unit.statusEnum.localizedLabel(lang)
    }
    val effectiveRent = context?.primaryTenant?.rentAmount ?: unit.rentAmount
    val compactMode = !showRentAmount && !showStatusBadge

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tileBg,
        border = if (useDashedVacantBorder) null else BorderStroke(borderWidth, solidBorderColor),
        shadowElevation = if (isSelected) 6.dp else 1.dp,
        modifier = modifier
            .then(
                if (compactMode) Modifier.height(80.dp) else Modifier.defaultMinSize(minHeight = 96.dp)
            )
            .graphicsLayer {
                scaleX = selectionScale
                scaleY = selectionScale
            }
            .matrixBouncePress(interactionSource, pressedScale = 0.95f)
            .alpha(if (dimmed) 0.4f else 1f)
            .then(
                if (useDashedVacantBorder) {
                    Modifier.dashedRoundedBorder(color = tokens.vacantTileBorder, cornerRadius = 12.dp)
                } else Modifier
            )
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    when {
                        isMaintenance -> {
                            Icon(
                                imageVector = Icons.Rounded.Build,
                                contentDescription = null,
                                tint = tokens.maintText,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                        isWarehouse -> {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = tokens.dotMutedRing,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                        isVacant -> {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .border(1.2.dp, tokens.textMuted, CircleShape)
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor)
                                    .then(
                                        if (exposeStatusDotTag) {
                                            Modifier.testTag(if (hasOverduePayment) "unit_overdue_dot_${unit.id}" else "unit_status_dot_${unit.id}")
                                        } else Modifier
                                    )
                            )
                        }
                    }
                    if (peopleCount > 1) {
                        Icon(
                            imageVector = Icons.Rounded.People,
                            contentDescription = null,
                            tint = tokens.emeraldContainer,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }

                Text(
                    text = formatUnitDisplayNumber(unit.unitNumber, lang),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = when {
                        isMaintenance -> tokens.maintText
                        isSelected -> tokens.emeraldContainer
                        isVacant -> tokens.textSecondary
                        else -> tokens.textStrong
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = tileIcon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(if (isMaintenance) 19.dp else 17.dp)
            )

            Text(
                text = shortBottomLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (isMaintenance) FontWeight.ExtraBold else FontWeight.Bold
                ),
                color = when {
                    isMaintenance -> tokens.maintText
                    isVacant -> tokens.textMuted
                    else -> tokens.textSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            if (showStatusBadge) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusDotColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (hasViewingHold) tr("محجوزة / معاينة", "Viewing Hold") else unit.statusEnum.localizedLabel(lang),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isMaintenance) tokens.maintText else statusDotColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (showRentAmount) {
                Text(
                    text = Formatters.formatAmount(effectiveRent, currency),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = tokens.emeraldContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SelectedUnitQuickBar(
    context: UnitMatrixContext,
    colors: AppPalette,
    lang: String,
    onOpenUnitDetail: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    propertySubtitle: String? = null,
    onAssignTenant: (() -> Unit)? = null,
    assignButtonTestTag: String? = null,
    applyNavigationBarsPadding: Boolean = true
) {
    val tokens = rememberMatrixVisualTokens(colors)
    val isEn = lang == "en"

    AnimatedContent(
        targetState = context,
        contentKey = { it.unit.id },
        transitionSpec = {
            (slideInVertically(tween(200, easing = MatrixArrowEaseOut)) { it / 3 } +
                fadeIn(tween(200, easing = MatrixArrowEaseOut))) togetherWith
                (slideOutVertically(tween(150, easing = MatrixPhysicsEasing)) { -it / 4 } +
                    fadeOut(tween(140, easing = MatrixPhysicsEasing)))
        },
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        label = "quick_bar_unit_switch"
    ) { activeCtx ->
        val activeUnit = activeCtx.unit
        val usageText = activeCtx.usageKind.label(lang)
        val floorText = formatFloorDisplay(activeUnit.floor, lang)
        val (pillBg, pillText, pillBorder) = when {
            activeCtx.hasScheduledViewingLead -> Triple(
                tokens.surfaceContainer,
                tokens.dotBlue,
                tokens.dotBlue.copy(alpha = 0.35f)
            )
            activeUnit.statusEnum == UnitStatus.OCCUPIED -> Triple(
                colors.successBg,
                colors.successText,
                colors.successBorder
            )
            activeUnit.statusEnum == UnitStatus.MAINTENANCE -> Triple(
                colors.amberBackground,
                colors.amberText,
                colors.amberBorder
            )
            else -> Triple(
                tokens.surfaceContainer,
                tokens.textSecondary,
                tokens.cardBorder
            )
        }
        val statusText = if (activeCtx.hasScheduledViewingLead) {
            tr("معاينة / حجز", "Viewing")
        } else {
            activeUnit.statusEnum.localizedLabel(lang)
        }

        val titleText = when {
            activeCtx.primaryPersonName != null -> {
                val base = FloorMatrixHelper.compactPersonName(activeCtx.primaryPersonName!!)
                if (activeCtx.totalPeopleCount > 1) "$base (+${activeCtx.totalPeopleCount - 1})" else base
            }
            else -> if (isEn) "Unit ${formatUnitDisplayNumber(activeUnit.unitNumber, lang)}" else "وحدة ${activeUnit.unitNumber}"
        }
        val subtitlePieces = listOfNotNull(
            propertySubtitle?.takeIf { it.isNotBlank() },
            usageText,
            floorText
        )
        val buttonInteraction = remember { MutableInteractionSource() }
        val assignInteraction = remember { MutableInteractionSource() }
        val closeInteraction = remember { MutableInteractionSource() }

        Surface(
            color = tokens.surfaceCard.copy(alpha = 0.97f),
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, tokens.emeraldDeep.copy(alpha = 0.16f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("selected_unit_quick_bar_${activeUnit.id}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.emeraldDeep,
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = formatUnitDisplayNumber(activeUnit.unitNumber, lang),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = tokens.onEmeraldDeep,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Black
                            ),
                            color = tokens.textStrong,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusPill(
                            text = statusText,
                            containerColor = pillBg,
                            contentColor = pillText,
                            borderColor = pillBorder
                        )
                    }
                    Text(
                        text = subtitlePieces.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (activeUnit.statusEnum == UnitStatus.VACANT && onAssignTenant != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.surfaceContainer,
                        border = BorderStroke(1.dp, tokens.emeraldContainer.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .height(36.dp)
                            .matrixBouncePress(assignInteraction, pressedScale = 0.96f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = assignInteraction,
                                indication = null,
                                onClick = onAssignTenant
                            )
                            .then(
                                if (!assignButtonTestTag.isNullOrBlank()) {
                                    Modifier.testTag("${assignButtonTestTag}_${activeUnit.id}")
                                } else Modifier
                            )
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = tr("تسكين", "Assign"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tokens.emeraldContainer
                            )
                        }
                    }
                }

                Button(
                    onClick = onOpenUnitDetail,
                    interactionSource = buttonInteraction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.emeraldContainer),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .matrixBouncePress(buttonInteraction, pressedScale = 0.96f)
                        .testTag("quick_bar_open_detail_${activeUnit.id}")
                ) {
                    Text(
                        text = tr("التفاصيل", "Details"),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.onEmeraldContainer
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = tokens.onEmeraldContainer,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.surfaceContainer,
                    modifier = Modifier
                        .size(32.dp)
                        .matrixBouncePress(closeInteraction, pressedScale = 0.92f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            onClick = onDismiss
                        )
                        .semantics { contentDescription = if (isEn) "Dismiss quick bar" else "إغلاق بطاقة المعاينة" }
                        .testTag("selected_unit_quick_bar_dismiss")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = tokens.textMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
