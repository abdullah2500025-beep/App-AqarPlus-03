package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.delay
import com.example.R
import com.example.data.local.ExpenseStatus
import com.example.data.local.NotificationCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.PaymentScheduleEngine
import com.example.domain.payments.SaudiCalendar
import com.example.notifications.NotificationPermissionHelper
import com.example.notifications.NotificationPermissionState
import com.example.notifications.NotificationPlanner
import com.example.ui.ExportedFileInfo
import com.example.ui.MainUiState
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import java.util.Calendar
import java.util.Locale

object NavRoutes {
    const val DASHBOARD = "dashboard"
    const val PROPERTIES = "properties"
    const val FINANCIALS = "financials"
    const val MORE = "more"
    const val TENANTS = "tenants"
    const val TENANT_DETAIL = "tenant_detail/{tenantId}"
    const val UNIT_DETAIL = "unit_detail/{unitId}"
    const val SETTINGS = "settings"
    const val COMPANY_INFO = "company_info"
    const val EXPECTED_COLLECTIONS = "expected_collections"
    const val CONTRACTS_ARCHIVE = "contracts_archive"
    const val REPORTS = "reports"
    const val BACKUP = "backup"
    const val MARKETING = "marketing"
    const val CALENDAR_TASKS = "calendar_tasks"
    const val COMMUNICATION_TEMPLATES = "communication_templates"
    const val USER_ACCOUNT = "user_account"
    const val ABOUT_APP = "about_app"

    fun tenantDetail(tenantId: Long) = "tenant_detail/$tenantId"
    fun unitDetail(unitId: Long) = "unit_detail/$unitId"
}

@Composable
fun EmeraldTopBar(
    title: String,
    subtitle: String? = null,
    leadingAction: (@Composable () -> Unit)? = null,
    trailingActions: (@Composable RowScope.() -> Unit)? = null
) {
    val colors = AppColors.current
    Surface(
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (leadingAction != null) {
                    leadingAction()
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (trailingActions != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        content = trailingActions
                    )
                }
            }
            HorizontalDivider(color = colors.border, thickness = 1.dp)
        }
    }
}

@Composable
fun BadgedTopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int = 0,
    tint: Color? = null,
    badgeColor: Color? = null,
    testTag: String = "",
    onClick: () -> Unit
) {
    val colors = AppColors.current
    Box(contentAlignment = Alignment.Center) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint ?: colors.textPrimary
            )
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(badgeColor ?: colors.error),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

val LocalBottomBarClearance = staticCompositionLocalOf { 0.dp }

private data class NotchedBarPaths(
    val fillPath: Path,
    val topContourPath: Path
)

private fun buildNotchedBottomBarPaths(
    width: Float,
    height: Float,
    topY: Float,
    cradleCenterY: Float,
    cradleRadius: Float,
    shoulderSpan: Float
): NotchedBarPaths {
    val cx = width / 2f
    val entryAngleDeg = 18.0
    val entryAngleRad = Math.toRadians(entryAngleDeg)
    val cosA = kotlin.math.cos(entryAngleRad).toFloat()
    val sinA = kotlin.math.sin(entryAngleRad).toFloat()

    val xStart = cx - cradleRadius - shoulderSpan
    val xEnd = cx + cradleRadius + shoulderSpan
    val axLeft = cx - cradleRadius * cosA
    val ayLeft = cradleCenterY + cradleRadius * sinA
    val axRight = cx + cradleRadius * cosA
    val ayRight = ayLeft

    val handleTop = shoulderSpan * 0.56f
    val handleArc = cradleRadius * 0.20f

    val topContour = Path().apply {
        moveTo(0f, topY)
        lineTo(xStart, topY)
        cubicTo(
            xStart + handleTop,
            topY,
            axLeft - handleArc * sinA,
            ayLeft - handleArc * cosA,
            axLeft,
            ayLeft
        )
        arcTo(
            rect = Rect(
                left = cx - cradleRadius,
                top = cradleCenterY - cradleRadius,
                right = cx + cradleRadius,
                bottom = cradleCenterY + cradleRadius
            ),
            startAngleDegrees = (180.0 - entryAngleDeg).toFloat(),
            sweepAngleDegrees = -(180.0 - 2.0 * entryAngleDeg).toFloat(),
            forceMoveTo = false
        )
        cubicTo(
            axRight + handleArc * sinA,
            ayRight - handleArc * cosA,
            xEnd - handleTop,
            topY,
            xEnd,
            topY
        )
        lineTo(width, topY)
    }

    val fillPath = Path().apply {
        addPath(topContour)
        lineTo(width, height)
        lineTo(0f, height)
        close()
    }

    return NotchedBarPaths(fillPath = fillPath, topContourPath = topContour)
}

@Composable
fun EmeraldBottomBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onCenterFabClick: () -> Unit
) {
    val colors = AppColors.current
    val isEn = LocalAppLanguage.current == "en"
    val topShoulderOffset = 24.dp
    val fabDiameter = 56.dp
    val cradleRadiusDp = 34.dp
    val cradleCenterOffset = 28.dp
    val shoulderSpanDp = 13.dp

    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Sculpted notched bar canvas covering bar area + bottom navigation insets
        Canvas(modifier = Modifier.matchParentSize()) {
            val topY = topShoulderOffset.toPx()
            val cradleCenterY = cradleCenterOffset.toPx()
            val cradleRadius = cradleRadiusDp.toPx()
            val shoulderSpan = shoulderSpanDp.toPx()
            val paths = buildNotchedBottomBarPaths(
                width = size.width,
                height = size.height,
                topY = topY,
                cradleCenterY = cradleCenterY,
                cradleRadius = cradleRadius,
                shoulderSpan = shoulderSpan
            )

            // Soft multi-pass shadow rim following the notched cradle contour
            val shadowBase = if (colors.isDark) Color.Black else Color(0xFF0F172A)
            listOf(
                10.dp to 0.022f,
                6.dp to 0.032f,
                3.dp to 0.045f,
                1.5.dp to 0.055f
            ).forEach { (strokeDp, alpha) ->
                drawPath(
                    path = paths.topContourPath,
                    color = shadowBase.copy(alpha = alpha),
                    style = Stroke(
                        width = strokeDp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Main sculpted surface
            drawPath(
                path = paths.fillPath,
                color = colors.surface
            )

            // Crisp hairline border tracing shoulders and cradle arc
            drawPath(
                path = paths.topContourPath,
                color = colors.border.copy(alpha = if (colors.isDark) 0.9f else 0.75f),
                style = Stroke(
                    width = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        // Bottom navigation items below top shoulder, respecting system navigation bar insets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topShoulderOffset)
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(
                label = if (isEn) "Home" else "الرئيسية",
                selected = currentRoute == NavRoutes.DASHBOARD,
                selectedIcon = Icons.Rounded.Dashboard,
                unselectedIcon = Icons.Outlined.Dashboard,
                testTag = "nav_dashboard",
                onClick = { onNavigate(NavRoutes.DASHBOARD) },
                modifier = Modifier.weight(1f)
            )
            BottomNavItem(
                label = if (isEn) "Properties" else "العقارات",
                selected = currentRoute == NavRoutes.PROPERTIES,
                selectedIcon = Icons.Rounded.Apartment,
                unselectedIcon = Icons.Outlined.Apartment,
                testTag = "nav_properties",
                onClick = { onNavigate(NavRoutes.PROPERTIES) },
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(78.dp))

            BottomNavItem(
                label = if (isEn) "Financials" else "المالية",
                selected = currentRoute == NavRoutes.FINANCIALS,
                selectedIcon = Icons.Rounded.AccountBalanceWallet,
                unselectedIcon = Icons.Outlined.AccountBalanceWallet,
                testTag = "nav_financials",
                onClick = { onNavigate(NavRoutes.FINANCIALS) },
                modifier = Modifier.weight(1f)
            )
            BottomNavItem(
                label = if (isEn) "More" else "المزيد",
                selected = currentRoute == NavRoutes.MORE,
                selectedIcon = Icons.Rounded.GridView,
                unselectedIcon = Icons.Outlined.GridView,
                testTag = "nav_more",
                onClick = { onNavigate(NavRoutes.MORE) },
                modifier = Modifier.weight(1f)
            )
        }

        // Floating Circular Quick-Add Button nestled symmetrically in the curved cradle
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(fabDiameter)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = colors.primary.copy(alpha = 0.32f),
                    spotColor = colors.primary.copy(alpha = 0.36f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.primary,
                            lerp(colors.primary, colors.primaryDeep, 0.28f)
                        )
                    )
                )
                .clickable(onClick = onCenterFabClick)
                .testTag("center_quick_add_fab"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = if (isEn) "Quick add" else "إضافة سريعة",
                tint = colors.onPrimary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(50.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) colors.primary.copy(alpha = 0.13f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (selected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = if (selected) colors.primary else colors.textMuted,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color? = null
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = borderColor?.let { BorderStroke(1.dp, it) }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

@Composable
fun PaymentStatusPill(statusName: String, label: String) {
    val colors = AppColors.current
    when (PaymentStatus.fromKey(statusName)) {
        PaymentStatus.PAID -> StatusPill(label, colors.successBg, colors.successText, colors.successBorder)
        PaymentStatus.OVERDUE -> StatusPill(label, colors.errorContainer, colors.error, colors.error.copy(alpha = 0.25f))
        PaymentStatus.DUE -> StatusPill(label, colors.amberBackground, colors.amberText, colors.amberBorder)
        PaymentStatus.PARTIALLY_PAID -> StatusPill(label, colors.primary.copy(alpha = 0.12f), colors.primary, colors.primary.copy(alpha = 0.35f))
        PaymentStatus.SCHEDULED -> StatusPill(label, colors.surfaceSubtle, colors.primaryDeep, colors.border)
        PaymentStatus.CANCELLED -> StatusPill(label, colors.surfaceSubtle, colors.textMuted, colors.border)
    }
}

fun safeRequestFocus(
    vararg targets: Pair<Boolean, FocusRequester>,
    fallback: () -> Unit = {}
) {
    for ((isVisible, requester) in targets) {
        if (isVisible) {
            try {
                requester.requestFocus()
                return
            } catch (_: IllegalStateException) {
                // Target not attached in composition; continue to next target.
            }
        }
    }
    fallback()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmeraldFormBottomSheet(
    onDismiss: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(contentPadding),
            verticalArrangement = verticalArrangement,
            content = content
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmeraldTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    required: Boolean = false,
    leadingIcon: ImageVector? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    nextFocusRequester: FocusRequester? = null,
    singleLine: Boolean = true,
    readOnly: Boolean = false,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = AppColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    var isFocused by remember { mutableStateOf(false) }
    var lastBroughtImeBottom by remember { mutableIntStateOf(-1) }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isFocused, imeBottom) {
        if (isFocused) {
            if (imeBottom < lastBroughtImeBottom) {
                lastBroughtImeBottom = imeBottom
            }
            if (lastBroughtImeBottom == -1 || imeBottom > lastBroughtImeBottom) {
                lastBroughtImeBottom = imeBottom
                delay(60)
                val extraBottomPx = with(density) { 24.dp.toPx() }
                val targetRect = if (fieldSize.width > 0 && fieldSize.height > 0) {
                    Rect(0f, 0f, fieldSize.width.toFloat(), fieldSize.height.toFloat() + extraBottomPx)
                } else {
                    null
                }
                bringIntoViewRequester.bringIntoView(targetRect)
            }
        } else {
            lastBroughtImeBottom = -1
        }
    }

    val effectiveImeAction = if (readOnly) ImeAction.None else imeAction
    val handleNext: KeyboardActionScope.() -> Unit = {
        when {
            onImeAction != null -> onImeAction()
            nextFocusRequester != null -> safeRequestFocus(true to nextFocusRequester) {
                focusManager.moveFocus(FocusDirection.Next)
            }
            else -> focusManager.moveFocus(FocusDirection.Next)
        }
    }
    val handleDone: KeyboardActionScope.() -> Unit = {
        if (onImeAction != null) {
            onImeAction()
        } else {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { fieldSize = it }
            .bringIntoViewRequester(bringIntoViewRequester)
    ) {
        Row(
            modifier = Modifier.padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            if (required) {
                Text(
                    text = " *",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary
                )
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                if (placeholder.isNotBlank()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                }
            },
            leadingIcon = leadingIcon?.let {
                {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            singleLine = singleLine,
            readOnly = readOnly,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = effectiveImeAction
            ),
            keyboardActions = KeyboardActions(
                onNext = handleNext,
                onDone = handleDone,
                onSearch = handleDone,
                onGo = handleDone,
                onSend = handleDone
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.border,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { isFocused = it.isFocused }
                .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
        )
    }
}

@Composable
fun <T> EmeraldDropdownSelector(
    label: String,
    selectedText: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    required: Boolean = false,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = AppColors.current
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            if (required) {
                Text(
                    text = " *",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary
                )
            }
        }

        Box {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, if (expanded) colors.primary else colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = true }
                    .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (leadingIcon != null) {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            text = selectedText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "فتح القائمة",
                        tint = colors.textMuted
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(colors.surface)
            ) {
                options.forEach { item ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = optionLabel(item),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                        },
                        onClick = {
                            onSelect(item)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onActionClick)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddActionSheet(
    onDismiss: () -> Unit,
    onAddProperty: () -> Unit,
    onAddTenant: () -> Unit,
    onAddPayment: () -> Unit,
    onAddExpense: () -> Unit,
    onAddTask: () -> Unit = {}
) {
    val colors = AppColors.current
    val taskAccent = if (colors.isDark) colors.secondary else colors.primaryDeep

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                QuickActionIconBadge(
                    icon = Icons.Rounded.AddCircle,
                    accentTint = colors.primary
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "إضافة سريعة",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "اختر الإجراء المطلوب تسجيله فوراً",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("quick_add_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "إغلاق",
                    tint = colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        HorizontalDivider(color = colors.border.copy(alpha = 0.7f))

        Text(
            text = "العمليات اليومية السريعة",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textMuted
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickAddGridTile(
                icon = Icons.Rounded.ReceiptLong,
                title = "سند قبض / دفعة",
                subtitle = "إيجار، مقدم، أو سعي",
                accentTint = colors.primary,
                testTag = "quick_add_payment",
                onClick = {
                    onDismiss()
                    onAddPayment()
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            QuickAddGridTile(
                icon = Icons.Rounded.Build,
                title = "صيانة أو مصروف",
                subtitle = "إصلاحات ومرافق",
                accentTint = colors.tertiary,
                testTag = "quick_add_expense",
                onClick = {
                    onDismiss()
                    onAddExpense()
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }

        Text(
            text = "العقارات والعقود والمتابعة",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textMuted,
            modifier = Modifier.padding(top = 2.dp)
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            QuickActionRow(
                icon = Icons.Rounded.Apartment,
                title = "إضافة عقار جديد",
                subtitle = "عمارة سكنية، مجمع فلل، أو مبنى تجاري",
                accentTint = colors.primary,
                testTag = "quick_add_property",
                onClick = {
                    onDismiss()
                    onAddProperty()
                }
            )
            QuickActionRow(
                icon = Icons.Rounded.PersonAdd,
                title = "إضافة مستأجر وعقد جديد",
                subtitle = "ربط بوحدة شاغرة، جدولة مرنة، ومرفقات العقد",
                accentTint = colors.secondary,
                testTag = "quick_add_tenant",
                onClick = {
                    onDismiss()
                    onAddTenant()
                }
            )
            QuickActionRow(
                icon = Icons.Rounded.EventNote,
                title = "إنشاء مهمة / موعد بالتقويم",
                subtitle = "معاينة، متابعة تحصيل، أو تذكير بموعد",
                accentTint = taskAccent,
                testTag = "quick_add_task",
                onClick = {
                    onDismiss()
                    onAddTask()
                }
            )
        }
    }
}

@Composable
private fun QuickActionIconBadge(
    icon: ImageVector,
    accentTint: Color
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentTint.copy(alpha = 0.16f),
                        accentTint.copy(alpha = 0.08f)
                    )
                )
            )
            .border(1.dp, accentTint.copy(alpha = 0.24f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentTint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun QuickAddGridTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentTint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceSubtle.copy(alpha = if (colors.isDark) 0.55f else 0.72f),
        border = BorderStroke(1.dp, accentTint.copy(alpha = 0.24f)),
        modifier = modifier
            .heightIn(min = 108.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickActionIconBadge(
                    icon = icon,
                    accentTint = accentTint
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentTint: Color? = null,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = AppColors.current
    val tint = accentTint ?: colors.primary
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickActionIconBadge(
                icon = icon,
                accentTint = tint
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun DashboardAlertsDrawerSheet(
    uiState: MainUiState,
    onCloseDrawer: () -> Unit,
    onMarkPaymentPaid: (PaymentEntity) -> Unit,
    onOpenFinancials: () -> Unit,
    onAssignTenantToUnit: (UnitEntity) -> Unit,
    onOpenProperties: () -> Unit,
    onOpenMarketing: () -> Unit
) {
    val colors = AppColors.current
    val currency = uiState.settings.currencySymbol
    val nowMillis = System.currentTimeMillis()
    val overduePayments = uiState.payments.filter { PaymentScheduleEngine.isPaymentOverdue(it, nowMillis) }
    val vacantUnits = uiState.units.filter { it.statusEnum == UnitStatus.VACANT }
    val propMap = remember(uiState.properties) { uiState.properties.associateBy { it.id } }

    ModalDrawerSheet(
        drawerContainerColor = colors.surface,
        modifier = Modifier.width(320.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Menu, contentDescription = null, tint = colors.primary)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("القائمة السريعة والتنبيهات", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        Text("المتأخرات، الشواغر، والتسويق", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                    }
                }
            }

            // Marketing Hub Shortcut inside the 3-line menu drawer
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.primary.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onCloseDrawer()
                        onOpenMarketing()
                    }
                    .testTag("drawer_marketing_button")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Campaign, contentDescription = "التسويق", tint = colors.onPrimary, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("التسويق العقاري والمهتمين", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.primary)
                            Text("عروض الوحدات بالصور والفيديو وإرسال بيانات المهتمين", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            // Section 1: Overdue Payments
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("المتأخرات (${overduePayments.size})", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                Text(
                    text = "عرض المالية",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.clickable {
                        onCloseDrawer()
                        onOpenFinancials()
                    }
                )
            }

            if (overduePayments.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.successBg,
                    border = BorderStroke(1.dp, colors.successBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("لا توجد دفعات متأخرة حالياً", style = MaterialTheme.typography.bodyMedium, color = colors.successText)
                    }
                }
            } else {
                overduePayments.forEach { payment ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.errorContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val daysLate = SaudiCalendar.daysOverdue(payment.dueDateMillis, nowMillis)
                                val partialHint = if (payment.statusEnum == PaymentStatus.PARTIALLY_PAID) " (متبقي من ${Formatters.formatAmount(payment.amount, currency)})" else ""
                                Text(payment.tenantNameSnapshot, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${Formatters.formatAmount(payment.effectiveRemainingAmount, currency)}$partialHint • متأخر $daysLate يوم • ${Formatters.formatDate(payment.dueDateMillis)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.error
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onMarkPaymentPaid(payment)
                                        onCloseDrawer()
                                    }
                            ) {
                                Text(
                                    "تحصيل",
                                    color = colors.onPrimary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            // Section 2: Vacant Units
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DoorFront, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("الشواغر (${vacantUnits.size})", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                Text(
                    text = "كل الوحدات",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.clickable {
                        onCloseDrawer()
                        onOpenProperties()
                    }
                )
            }

            if (vacantUnits.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.successBg,
                    border = BorderStroke(1.dp, colors.successBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("جميع الوحدات مؤجرة بالكامل", style = MaterialTheme.typography.bodyMedium, color = colors.successText)
                    }
                }
            } else {
                vacantUnits.forEach { unit ->
                    val propName = propMap[unit.propertyId]?.name ?: "عقار"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.amberBackground,
                        border = BorderStroke(1.dp, colors.amberBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$propName - وحدة ${unit.unitNumber}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "إيجار ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.amberText
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onCloseDrawer()
                                        onAssignTenantToUnit(unit)
                                    }
                            ) {
                                Text(
                                    "تسكين",
                                    color = colors.primary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class NotificationSheetFilter(val arabicLabel: String) {
    ALL("الكل"),
    RENT("الإيجارات"),
    CONTRACTS("العقود"),
    TASKS_MAINT("المهام والصيانة")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    uiState: MainUiState,
    onDismiss: () -> Unit,
    onOpenFinancials: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenProperties: () -> Unit,
    onOpenTasks: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onOpenSystemNotificationSettings: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    onTestNotification: () -> Unit = {},
    onMarkNotificationRead: (Long) -> Unit = {},
    onMarkAllRead: () -> Unit = {},
    onDismissLog: (Long) -> Unit = {}
) {
    val colors = AppColors.current
    val context = LocalContext.current
    val currency = uiState.settings.currencySymbol
    val now = System.currentTimeMillis()
    val todayStart = SaudiCalendar.startOfDay(now)
    val dayMillis = SaudiCalendar.DAY_MILLIS

    var selectedFilter by remember { mutableStateOf(NotificationSheetFilter.ALL) }
    val permissionState = NotificationPermissionHelper.resolvePermissionState(context)

    val rentLeadDays = uiState.settings.rentReminderDaysBefore.coerceIn(1, 14)
    val contractLeadDays = uiState.settings.contractReminderDaysBefore.coerceIn(1, 90)

    val overduePayments = uiState.payments.filter {
        PaymentScheduleEngine.isPaymentOverdue(it, now)
    }
    val dueSoonPayments = uiState.payments.filter {
        !it.isCancelled &&
            !it.isPaidInFull &&
            it.effectiveRemainingAmount > 0.0 &&
            !PaymentScheduleEngine.isPaymentOverdue(it, now) &&
            SaudiCalendar.startOfDay(it.dueDateMillis) in todayStart..(todayStart + rentLeadDays * dayMillis)
    }
    val expiredActiveTenants = uiState.tenants.filter {
        it.isActive && NotificationPlanner.startOfDay(it.leaseEndMillis) < todayStart
    }
    val expiringTenants = uiState.tenants.filter {
        val endStart = NotificationPlanner.startOfDay(it.leaseEndMillis)
        it.isActive && endStart >= todayStart && (endStart - todayStart) <= contractLeadDays * dayMillis
    }
    val dueOpenTasks = uiState.tasks.filter {
        !it.isCompleted &&
            NotificationPlanner.startOfDay(it.dueDateMillis) <= todayStart + 7 * dayMillis
    }
    val pendingExpenses = uiState.expenses.filter { it.statusEnum == ExpenseStatus.PENDING }
    val maintenanceUnits = uiState.units.filter { it.statusEnum == UnitStatus.MAINTENANCE }
    val vacantUnits = uiState.units.filter { it.statusEnum == UnitStatus.VACANT }

    val visibleLogs = remember(uiState.notificationLogs, selectedFilter) {
        uiState.notificationLogs.filter { log ->
            when (selectedFilter) {
                NotificationSheetFilter.ALL -> true
                NotificationSheetFilter.RENT -> log.categoryEnum == NotificationCategory.RENT_PAYMENT
                NotificationSheetFilter.CONTRACTS -> log.categoryEnum == NotificationCategory.CONTRACT_EXPIRY
                NotificationSheetFilter.TASKS_MAINT ->
                    log.categoryEnum == NotificationCategory.TASK_REMINDER ||
                        log.categoryEnum == NotificationCategory.MAINTENANCE
            }
        }
    }

    val showRentSection = selectedFilter == NotificationSheetFilter.ALL || selectedFilter == NotificationSheetFilter.RENT
    val showContractsSection = selectedFilter == NotificationSheetFilter.ALL || selectedFilter == NotificationSheetFilter.CONTRACTS
    val showTasksMaintSection = selectedFilter == NotificationSheetFilter.ALL || selectedFilter == NotificationSheetFilter.TASKS_MAINT
    val showVacantSection = selectedFilter == NotificationSheetFilter.ALL

    val hasLiveAlerts =
        (showRentSection && (overduePayments.isNotEmpty() || dueSoonPayments.isNotEmpty())) ||
            (showContractsSection && (expiredActiveTenants.isNotEmpty() || expiringTenants.isNotEmpty())) ||
            (showTasksMaintSection && (dueOpenTasks.isNotEmpty() || pendingExpenses.isNotEmpty() || maintenanceUnits.isNotEmpty())) ||
            (showVacantSection && vacantUnits.isNotEmpty())

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = colors.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("مركز الإشعارات والتنبيهات", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Text(
                        "${overduePayments.size + dueSoonPayments.size + expiringTenants.size + expiredActiveTenants.size + dueOpenTasks.size + pendingExpenses.size} تنبيه نشط",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onSyncNow,
                    modifier = Modifier.testTag("notifications_sync_now_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "فحص وجدولة الإشعارات", tint = colors.primary)
                }
                IconButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("notifications_open_settings_button")
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "إعدادات الإشعارات", tint = colors.textMuted)
                }
            }
        }

        // System Permission & Status Card
        when {
            !uiState.settings.notificationsEnabled -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.amberBackground,
                    border = BorderStroke(1.dp, colors.amberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notifications_disabled_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = colors.amberText)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("الإشعارات المحلية متوقفة", style = MaterialTheme.typography.titleMedium, color = colors.amberText)
                                Text("فعّلها من الإعدادات لاستلام التنبيهات حتى عند إغلاق التطبيق", style = MaterialTheme.typography.labelSmall, color = colors.amberText)
                            }
                        }
                        TextButton(onClick = {
                            onDismiss()
                            onOpenSettings()
                        }) {
                            Text("تفعيل", color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            permissionState == NotificationPermissionState.RUNTIME_PERMISSION_REQUIRED -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.errorContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notifications_permission_banner")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = colors.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("يلزم السماح بصلاحية الإشعارات", style = MaterialTheme.typography.titleMedium, color = colors.error)
                                Text(
                                    "امنح التطبيق صلاحية الإشعارات لوصول تنبيهات الإيجار والعقود والمهام عند إغلاق التطبيق.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary
                                )
                            }
                        }
                        Button(
                            onClick = onRequestNotificationPermission,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("notifications_grant_permission_button")
                        ) {
                            Text("منح صلاحية الإشعارات الآن", color = colors.onPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            permissionState == NotificationPermissionState.SYSTEM_DISABLED -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.amberBackground,
                    border = BorderStroke(1.dp, colors.amberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notifications_system_disabled_banner")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = colors.amberText)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("إشعارات التطبيق محظورة من الجهاز", style = MaterialTheme.typography.titleMedium, color = colors.amberText)
                                Text("افتح إعدادات النظام وفعّل الإشعارات لاستقبال التنبيهات المجدولة.", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenSystemNotificationSettings,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("notifications_open_system_settings_button")
                        ) {
                            Text("فتح إعدادات الإشعارات في الجهاز", color = colors.primary)
                        }
                    }
                }
            }
            else -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.successBg,
                    border = BorderStroke(1.dp, colors.successBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notifications_active_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = colors.successText, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "الإشعارات المحلية مفعّلة وتعمل بالخلفية",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.successText
                            )
                        }
                        TextButton(
                            onClick = onTestNotification,
                            modifier = Modifier.testTag("notifications_test_button")
                        ) {
                            Text("إشعار تجريبي", color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NotificationSheetFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.arabicLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = colors.onPrimary,
                        labelColor = colors.textPrimary
                    ),
                    modifier = Modifier.testTag("notif_filter_${filter.name}")
                )
            }
        }

        if (!hasLiveAlerts && visibleLogs.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.CheckCircle,
                title = "لا توجد تنبيهات جديدة",
                subtitle = "جميع العقود والمدفوعات والمهام والوحدات في حالة مستقرة وممتازة."
            )
        } else {
            if (showRentSection) {
                overduePayments.forEach { p ->
                    val daysLate = SaudiCalendar.daysOverdue(p.dueDateMillis, now)
                    val partialNote = if (p.statusEnum == PaymentStatus.PARTIALLY_PAID) " (متبقي)" else ""
                    NotificationItemCard(
                        icon = Icons.Rounded.WarningAmber,
                        tint = colors.error,
                        title = "دفعة متأخرة ($daysLate يوم): ${p.tenantNameSnapshot}",
                        subtitle = "مبلغ ${Formatters.formatAmount(p.effectiveRemainingAmount, currency)}$partialNote • استحقاق ${Formatters.formatDate(p.dueDateMillis)}",
                        onClick = {
                            onDismiss()
                            onOpenFinancials()
                        }
                    )
                }
                dueSoonPayments.forEach { p ->
                    val days = Formatters.daysRemaining(p.dueDateMillis).coerceAtLeast(0L)
                    val timing = if (days == 0L) "تستحق اليوم" else "متبقي $days يوم"
                    val partialNote = if (p.statusEnum == PaymentStatus.PARTIALLY_PAID) " (متبقي)" else ""
                    NotificationItemCard(
                        icon = Icons.Rounded.ReceiptLong,
                        tint = colors.tertiary,
                        title = "استحقاق إيجار قريب: ${p.tenantNameSnapshot}",
                        subtitle = "$timing • مبلغ ${Formatters.formatAmount(p.effectiveRemainingAmount, currency)}$partialNote (${Formatters.formatDate(p.dueDateMillis)})",
                        onClick = {
                            onDismiss()
                            onOpenFinancials()
                        }
                    )
                }
            }

            if (showContractsSection) {
                expiredActiveTenants.forEach { t ->
                    NotificationItemCard(
                        icon = Icons.Rounded.EventBusy,
                        tint = colors.error,
                        title = "عقد إيجار منتهٍ: ${t.fullName}",
                        subtitle = "انتهى في ${Formatters.formatDate(t.leaseEndMillis)} • يرجى التجديد أو الأرشفة",
                        onClick = {
                            onDismiss()
                            onOpenArchive()
                        }
                    )
                }
                expiringTenants.forEach { t ->
                    val days = Formatters.daysRemaining(t.leaseEndMillis).coerceAtLeast(0L)
                    NotificationItemCard(
                        icon = Icons.Rounded.EventBusy,
                        tint = colors.tertiary,
                        title = if (days == 0L) "عقد ينتهي اليوم: ${t.fullName}" else "عقد قريب الانتهاء: ${t.fullName}",
                        subtitle = "متبقي $days يوم • ينتهي في ${Formatters.formatDate(t.leaseEndMillis)}",
                        onClick = {
                            onDismiss()
                            onOpenArchive()
                        }
                    )
                }
            }

            if (showTasksMaintSection) {
                dueOpenTasks.forEach { task ->
                    val taskDay = NotificationPlanner.startOfDay(task.dueDateMillis)
                    val isOverdueTask = taskDay < todayStart
                    NotificationItemCard(
                        icon = Icons.Rounded.EventNote,
                        tint = if (isOverdueTask) colors.error else colors.primary,
                        title = "${if (isOverdueTask) "مهمة متأخرة" else "تذكير مهمة"}: ${task.title}",
                        subtitle = "${task.categoryEnum.arabicLabel} • ${Formatters.formatDate(task.dueDateMillis)}",
                        onClick = {
                            onDismiss()
                            onOpenTasks()
                        }
                    )
                }
                pendingExpenses.forEach { e ->
                    NotificationItemCard(
                        icon = Icons.Rounded.Build,
                        tint = colors.tertiary,
                        title = "صيانة / مصروف مستحق: ${e.title}",
                        subtitle = "المبلغ: ${Formatters.formatAmount(e.amount, currency)} • ${Formatters.formatDate(e.dateMillis)}",
                        onClick = {
                            onDismiss()
                            onOpenFinancials()
                        }
                    )
                }
                maintenanceUnits.forEach { u ->
                    NotificationItemCard(
                        icon = Icons.Rounded.Build,
                        tint = colors.tertiary,
                        title = "وحدة قيد الصيانة: ${u.unitNumber}",
                        subtitle = "الدور ${u.floor} • يرجى متابعة أعمال الصيانة",
                        onClick = {
                            onDismiss()
                            onOpenProperties()
                        }
                    )
                }
            }

            if (showVacantSection) {
                vacantUnits.forEach { u ->
                    NotificationItemCard(
                        icon = Icons.Rounded.DoorFront,
                        tint = colors.primary,
                        title = "وحدة شاغرة: ${u.unitNumber}",
                        subtitle = "الدور ${u.floor} • الإيجار المحدد ${Formatters.formatAmount(u.rentAmount, currency)}",
                        onClick = {
                            onDismiss()
                            onOpenProperties()
                        }
                    )
                }
            }

            // Persisted Notification Delivery Log Section
            if (visibleLogs.isNotEmpty()) {
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "سجل الإشعارات المرسلة (${visibleLogs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    if (visibleLogs.any { !it.isRead }) {
                        TextButton(onClick = onMarkAllRead) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تحديد كمقروء", color = colors.primary)
                        }
                    }
                }
                visibleLogs.take(15).forEach { log ->
                    val logTint = when (log.categoryEnum) {
                        NotificationCategory.RENT_PAYMENT -> colors.error
                        NotificationCategory.CONTRACT_EXPIRY -> colors.tertiary
                        NotificationCategory.TASK_REMINDER -> colors.primary
                        NotificationCategory.MAINTENANCE -> colors.tertiary
                    }
                    NotificationLogCard(
                        title = log.title,
                        body = log.body,
                        timestampLabel = Formatters.formatDateTime(log.deliveredAtMillis),
                        isUnread = !log.isRead,
                        tint = logTint,
                        onClick = {
                            onMarkNotificationRead(log.id)
                            onDismiss()
                            when {
                                log.targetRoute == NavRoutes.FINANCIALS -> onOpenFinancials()
                                log.targetRoute == NavRoutes.CONTRACTS_ARCHIVE -> onOpenArchive()
                                log.targetRoute == NavRoutes.CALENDAR_TASKS -> onOpenTasks()
                                else -> onOpenProperties()
                            }
                        },
                        onDismissLog = { onDismissLog(log.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationLogCard(
    title: String,
    body: String,
    timestampLabel: String,
    isUnread: Boolean,
    tint: Color,
    onClick: () -> Unit,
    onDismissLog: () -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isUnread) colors.primary.copy(alpha = 0.06f) else colors.canvasBg,
        border = BorderStroke(1.dp, if (isUnread) colors.primary.copy(alpha = 0.3f) else colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isUnread) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(body, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(timestampLabel, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            }
            IconButton(onClick = onDismissLog) {
                Icon(Icons.Rounded.Close, contentDescription = "إخفاء الإشعار", tint = colors.textMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun NotificationItemCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.canvasBg,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
            }
        }
    }
}

@Composable
fun WhatsAppIcon(
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
    modifier: Modifier = Modifier
) {
    Icon(
        painter = painterResource(id = R.drawable.ic_whatsapp),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
    )
}

private enum class DatePickerViewMode { CALENDAR, MONTHS, YEARS }

@Composable
fun EmeraldDatePickerDialog(
    title: String = "اختيار التاريخ",
    initialDateMillis: Long,
    minYear: Int = 1950,
    maxYear: Int = 2045,
    hourOfDay: Int = 12,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val colors = AppColors.current
    val initialCal = remember(initialDateMillis) {
        Calendar.getInstance().apply { timeInMillis = initialDateMillis }
    }
    val todayCal = remember { Calendar.getInstance() }
    val todayY = todayCal.get(Calendar.YEAR)
    val todayM = todayCal.get(Calendar.MONTH)
    val todayD = todayCal.get(Calendar.DAY_OF_MONTH)

    var selectedYear by remember(initialDateMillis) { mutableIntStateOf(initialCal.get(Calendar.YEAR).coerceIn(minYear, maxYear)) }
    var selectedMonth by remember(initialDateMillis) { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var selectedDay by remember(initialDateMillis) { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }

    var displayedYear by remember(initialDateMillis) { mutableIntStateOf(selectedYear) }
    var displayedMonth by remember(initialDateMillis) { mutableIntStateOf(selectedMonth) }
    var viewMode by remember { mutableStateOf(DatePickerViewMode.CALENDAR) }

    val arabicMonths = remember {
        listOf(
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
        )
    }
    val weekHeaders = remember { listOf("سبت", "أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة") }
    val arabicWeekdays = remember {
        mapOf(
            Calendar.SATURDAY to "السبت",
            Calendar.SUNDAY to "الأحد",
            Calendar.MONDAY to "الإثنين",
            Calendar.TUESDAY to "الثلاثاء",
            Calendar.WEDNESDAY to "الأربعاء",
            Calendar.THURSDAY to "الخميس",
            Calendar.FRIDAY to "الجمعة"
        )
    }

    fun clampDayForMonth(y: Int, m: Int, d: Int): Int {
        val maxD = Calendar.getInstance().apply { set(y, m, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
        return d.coerceIn(1, maxD)
    }

    val selectedCal = remember(selectedYear, selectedMonth, selectedDay) {
        val safeDay = clampDayForMonth(selectedYear, selectedMonth, selectedDay)
        Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, safeDay, hourOfDay, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val selectedWeekdayName = arabicWeekdays[selectedCal.get(Calendar.DAY_OF_WEEK)] ?: ""
    val headerFormatted = "$selectedWeekdayName، ${selectedCal.get(Calendar.DAY_OF_MONTH)} ${arabicMonths[selectedMonth]} $selectedYear"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("emerald_date_picker_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header banner
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.primary)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onPrimary.copy(alpha = 0.85f)
                    )
                    Text(
                        text = headerFormatted,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimary
                    )
                }

                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Month + Year quick switcher & arrows
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (viewMode == DatePickerViewMode.MONTHS) colors.primary else colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        viewMode = if (viewMode == DatePickerViewMode.MONTHS) DatePickerViewMode.CALENDAR else DatePickerViewMode.MONTHS
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = arabicMonths[displayedMonth],
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (viewMode == DatePickerViewMode.MONTHS) colors.onPrimary else colors.textPrimary
                                    )
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "تغيير الشهر",
                                        tint = if (viewMode == DatePickerViewMode.MONTHS) colors.onPrimary else colors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (viewMode == DatePickerViewMode.YEARS) colors.primary else colors.canvasBg,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        viewMode = if (viewMode == DatePickerViewMode.YEARS) DatePickerViewMode.CALENDAR else DatePickerViewMode.YEARS
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = displayedYear.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (viewMode == DatePickerViewMode.YEARS) colors.onPrimary else colors.textPrimary
                                    )
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "تغيير السنة",
                                        tint = if (viewMode == DatePickerViewMode.YEARS) colors.onPrimary else colors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    viewMode = DatePickerViewMode.CALENDAR
                                    if (displayedMonth == 0) {
                                        if (displayedYear > minYear) {
                                            displayedMonth = 11
                                            displayedYear -= 1
                                        }
                                    } else {
                                        displayedMonth -= 1
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "الشهر السابق", tint = colors.primary)
                            }
                            IconButton(
                                onClick = {
                                    viewMode = DatePickerViewMode.CALENDAR
                                    if (displayedMonth == 11) {
                                        if (displayedYear < maxYear) {
                                            displayedMonth = 0
                                            displayedYear += 1
                                        }
                                    } else {
                                        displayedMonth += 1
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "الشهر التالي", tint = colors.primary)
                            }
                        }
                    }

                    // Body: Calendar Grid OR Month Selector OR Year Selector
                    when (viewMode) {
                        DatePickerViewMode.MONTHS -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(236.dp)
                            ) {
                                gridItems((0..11).toList()) { mIdx ->
                                    val isCurrent = mIdx == displayedMonth
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isCurrent) colors.primary else colors.canvasBg,
                                        border = BorderStroke(1.dp, if (isCurrent) colors.primary else colors.border),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                displayedMonth = mIdx
                                                selectedMonth = mIdx
                                                selectedYear = displayedYear
                                                selectedDay = clampDayForMonth(displayedYear, mIdx, selectedDay)
                                                viewMode = DatePickerViewMode.CALENDAR
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = arabicMonths[mIdx],
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isCurrent) colors.onPrimary else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        DatePickerViewMode.YEARS -> {
                            val yearsList = remember(minYear, maxYear) { (minYear..maxYear).toList() }
                            val yearIdx = (displayedYear - minYear).coerceAtLeast(0)
                            val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = (yearIdx - 3).coerceAtLeast(0))
                            LaunchedEffect(viewMode) {
                                gridState.scrollToItem((yearIdx - 3).coerceAtLeast(0))
                            }
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(236.dp)
                            ) {
                                gridItems(yearsList) { yr ->
                                    val isCurrent = yr == displayedYear
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isCurrent) colors.primary else colors.canvasBg,
                                        border = BorderStroke(1.dp, if (isCurrent) colors.primary else colors.border),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                displayedYear = yr
                                                selectedYear = yr
                                                selectedDay = clampDayForMonth(yr, displayedMonth, selectedDay)
                                                viewMode = DatePickerViewMode.CALENDAR
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = yr.toString(),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isCurrent) colors.onPrimary else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        DatePickerViewMode.CALENDAR -> {
                            val monthCal = remember(displayedYear, displayedMonth) {
                                Calendar.getInstance().apply {
                                    set(Calendar.YEAR, displayedYear)
                                    set(Calendar.MONTH, displayedMonth)
                                    set(Calendar.DAY_OF_MONTH, 1)
                                }
                            }
                            val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                            val firstOffset = monthCal.get(Calendar.DAY_OF_WEEK) % 7
                            val totalCells = ((firstOffset + daysInMonth + 6) / 7) * 7
                            val weeks = (0 until totalCells).chunked(7)

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    weekHeaders.forEach { header ->
                                        Text(
                                            text = header,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                weeks.forEach { week ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        week.forEach { cellIdx ->
                                            val dayNum = cellIdx - firstOffset + 1
                                            if (dayNum in 1..daysInMonth) {
                                                val isSelected = displayedYear == selectedYear &&
                                                    displayedMonth == selectedMonth &&
                                                    dayNum == selectedDay
                                                val isToday = displayedYear == todayY &&
                                                    displayedMonth == todayM &&
                                                    dayNum == todayD
                                                Surface(
                                                    shape = CircleShape,
                                                    color = when {
                                                        isSelected -> colors.primary
                                                        isToday -> colors.primary.copy(alpha = 0.1f)
                                                        else -> Color.Transparent
                                                    },
                                                    border = if (isToday && !isSelected) BorderStroke(1.dp, colors.primary) else null,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(38.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            selectedYear = displayedYear
                                                            selectedMonth = displayedMonth
                                                            selectedDay = dayNum
                                                        }
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = dayNum.toString(),
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                                            color = if (isSelected) colors.onPrimary else colors.textPrimary
                                                        )
                                                    }
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.weight(1f).height(38.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border)

                    // Quick shortcut + Confirm/Cancel row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                displayedYear = todayY.coerceIn(minYear, maxYear)
                                displayedMonth = todayM
                                selectedYear = displayedYear
                                selectedMonth = todayM
                                selectedDay = todayD
                                viewMode = DatePickerViewMode.CALENDAR
                            }
                        ) {
                            Icon(Icons.Rounded.Today, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("اليوم", color = colors.primary)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onDismiss) {
                                Text("إلغاء", color = colors.textMuted)
                            }
                            Button(
                                onClick = { onConfirm(selectedCal.timeInMillis) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                            ) {
                                Text("تأكيد", color = colors.onPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExportedFileActionSheet(
    fileInfo: ExportedFileInfo,
    onDismiss: () -> Unit,
    onOpenFile: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onSaveAsPicker: () -> Unit,
    onShareFile: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareEmail: () -> Unit
) {
    val colors = AppColors.current
    val isEn = LocalAppLanguage.current == "en"
    val isExcel = fileInfo.formatLabel.equals("XLSX", ignoreCase = true)
    val sizeKb = ((fileInfo.file.length() + 1023L) / 1024L).coerceAtLeast(1L)
    val sizeText = if (isEn) "${sizeKb} KB" else "${Formatters.formatCount(sizeKb.toInt())} كيلوبايت"

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.canvasBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isExcel) Icons.Rounded.TableChart else Icons.Rounded.PictureAsPdf,
                        contentDescription = fileInfo.formatLabel,
                        tint = colors.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isEn) "File Ready (${fileInfo.formatLabel})" else "تم تجهيز الملف (${fileInfo.formatLabel})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = fileInfo.file.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${fileInfo.title} • $sizeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Button(
            onClick = onOpenFile,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("export_sheet_open_button")
        ) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isEn) "Open & Preview File" else "فتح ومعاينة الملف",
                color = colors.onPrimary,
                fontWeight = FontWeight.Bold
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onSaveToDownloads,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.primary),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("export_sheet_save_button")
            ) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEn) "Save" else "حفظ بالتنزيلات",
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onShareFile,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.primary),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("export_sheet_share_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEn) "Share" else "مشاركة",
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onShareWhatsApp,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("export_sheet_whatsapp_button")
            ) {
                WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEn) "WhatsApp" else "واتساب",
                    color = colors.textPrimary,
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = onShareEmail,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("export_sheet_email_button")
            ) {
                Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEn) "Email" else "بريد إلكتروني",
                    color = colors.textPrimary,
                    maxLines = 1
                )
            }
        }

        TextButton(
            onClick = onSaveAsPicker,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .testTag("export_sheet_save_as_button")
        ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isEn) "Choose custom folder (Save As...)" else "حفظ في مجلد مخصص أو Google Drive...",
                color = colors.textMuted
            )
        }
    }
}

@Composable
fun PropertyAvatar(
    imagePath: String,
    accentColor: Color,
    contentDescription: String? = null,
    size: Dp = 46.dp,
    cornerRadius: Dp = 12.dp,
    testTagPrefix: String = "",
    modifier: Modifier = Modifier
) {
    val imageFile = remember(imagePath) {
        imagePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
    }
    var showFallbackIcon by remember(imagePath) { mutableStateOf(true) }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(accentColor.copy(alpha = 0.12f))
            .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        if (imageFile == null || showFallbackIcon) {
            Icon(
                imageVector = Icons.Rounded.Apartment,
                contentDescription = if (imageFile == null) contentDescription else null,
                tint = accentColor,
                modifier = Modifier
                    .size(size * 0.52f)
                    .then(
                        if (imageFile == null && testTagPrefix.isNotBlank()) {
                            Modifier.testTag("${testTagPrefix}_icon")
                        } else {
                            Modifier
                        }
                    )
            )
        }
        if (imageFile != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (testTagPrefix.isNotBlank()) Modifier.testTag("${testTagPrefix}_image") else Modifier)
            ) {
                AsyncImage(
                    model = imageFile,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    onSuccess = { showFallbackIcon = false },
                    onError = { showFallbackIcon = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}



