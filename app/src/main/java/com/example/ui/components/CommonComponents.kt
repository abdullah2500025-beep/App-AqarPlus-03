package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Domain
import androidx.compose.material.icons.rounded.HolidayVillage
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Villa
import androidx.compose.material.icons.rounded.Warehouse
import androidx.compose.material.icons.rounded.WarningAmber
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PropertyType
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import android.net.Uri
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.example.R
import com.example.data.local.ExpenseStatus
import com.example.data.local.NotificationCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.localization.formatFloorDisplay
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.notifications.NotificationPermissionHelper
import com.example.notifications.NotificationPermissionState
import com.example.notifications.NotificationPlanner
import com.example.ui.ExportedFileInfo
import com.example.ui.MainUiState
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.wcagContrastRatio
import com.example.utils.Formatters
import java.util.Calendar
import java.util.Locale

@Composable
fun emeraldSwitchColors() = androidx.compose.material3.SwitchDefaults.colors(
    checkedThumbColor = AppColors.current.onPrimary,
    checkedTrackColor = AppColors.current.primary,
    checkedBorderColor = AppColors.current.primary,
    uncheckedThumbColor = AppColors.current.textMuted,
    uncheckedTrackColor = AppColors.current.surfaceSubtle,
    uncheckedBorderColor = AppColors.current.inputBorder
)

@Composable
fun emeraldFilterChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = AppColors.current.surfaceSubtle,
    labelColor = AppColors.current.textPrimary,
    iconColor = AppColors.current.textMuted,
    selectedContainerColor = AppColors.current.primary,
    selectedLabelColor = AppColors.current.onPrimary,
    selectedLeadingIconColor = AppColors.current.onPrimary
)

@Composable
fun emeraldFilterChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = AppColors.current.inputBorder.copy(alpha = 0.7f),
    selectedBorderColor = AppColors.current.primary,
    borderWidth = 1.dp,
    selectedBorderWidth = 1.dp
)

@Composable
fun CompactExpandableNavChip(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedContainerColor: Color = AppColors.current.primary,
    selectedContentColor: Color = AppColors.current.onPrimary,
    unselectedContainerColor: Color = AppColors.current.surfaceSubtle,
    unselectedContentColor: Color = AppColors.current.textMuted,
    selectedBorderColor: Color = selectedContainerColor,
    unselectedBorderColor: Color = AppColors.current.inputBorder.copy(alpha = 0.7f),
    iconSize: Dp = 18.dp,
    labelTestTag: String? = null
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) selectedContainerColor else unselectedContainerColor,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "compactNavChipContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) selectedContentColor else unselectedContentColor,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "compactNavChipContent"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) selectedBorderColor else unselectedBorderColor,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "compactNavChipBorder"
    )
    val horizontalPadding by animateDpAsState(
        targetValue = if (selected) 14.dp else 12.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "compactNavChipPadding"
    )

    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
            .height(40.dp)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(iconSize)
            )
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(animationSpec = tween(durationMillis = 190, delayMillis = 30)) +
                    expandHorizontally(
                        animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
                        expandFrom = Alignment.Start
                    ),
                exit = fadeOut(animationSpec = tween(durationMillis = 140)) +
                    shrinkHorizontally(
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        shrinkTowards = Alignment.Start
                    )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                        modifier = if (labelTestTag != null) Modifier.testTag(labelTestTag) else Modifier
                    )
                }
            }
        }
    }
}

object NavRoutes {
    const val DASHBOARD = "dashboard"
    const val PROPERTIES = "properties"
    const val FINANCIALS = "financials"
    const val MORE = "more"
    const val TENANTS = "tenants"
    const val PROPERTY_DETAIL = "property_detail/{propertyId}"
    const val TENANT_DETAIL = "tenant_detail/{tenantId}"
    const val UNIT_DETAIL = "unit_detail/{unitId}"
    const val SETTINGS = "settings"
    const val COMPANY_INFO = "company_info"
    const val EXPECTED_COLLECTIONS = "expected_collections"
    const val CONTRACTS_ARCHIVE = "contracts_archive"
    const val REPORTS = "reports"
    const val BACKUP = "backup"
    const val MARKETING = "marketing"
    const val MARKETING_TAB_ROUTE = "marketing?tab={tab}"
    const val CALENDAR_TASKS = "calendar_tasks"
    const val COMMUNICATION_TEMPLATES = "communication_templates"
    const val DRAFTS = "drafts"
    const val USER_ACCOUNT = "user_account"
    const val ABOUT_APP = "about_app"

    fun propertyDetail(propertyId: Long) = "property_detail/$propertyId"
    fun tenantDetail(tenantId: Long) = "tenant_detail/$tenantId"
    fun unitDetail(unitId: Long) = "unit_detail/$unitId"
    fun marketing(tab: Int = 0) = "marketing?tab=$tab"
}

val LocalRouteActive = compositionLocalOf { true }

@Composable
fun ResetOnRouteLeaveEffect(
    isRouteActive: Boolean,
    listState: LazyListState? = null,
    scrollStates: List<ScrollState> = emptyList(),
    additionalLazyListStates: List<LazyListState> = emptyList(),
    onReset: () -> Unit = {}
) {
    // Route-leave UI/scroll/state reset permanently disabled to preserve user scroll, filters, and screen state.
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
fun SecondaryScreenTopBar(
    title: String,
    onBack: () -> Unit,
    trailingActions: (@Composable RowScope.() -> Unit)? = null
) {
    val colors = AppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .statusBarsPadding()
    ) {
        Surface(color = colors.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = tr("رجوع", "Back"),
                            tint = colors.textPrimary
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (trailingActions != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            content = trailingActions
                        )
                    }
                }
                HorizontalDivider(color = colors.border)
            }
        }
    }
}

@Composable
fun DetailTopBar(
    title: String,
    subtitle: String? = null,
    statusBadgeText: String? = null,
    onBack: () -> Unit,
    onAddAction: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    addLabel: String = tr("إضافة", "Add"),
    editLabel: String = tr("تعديل", "Edit"),
    deleteLabel: String = tr("حذف", "Delete"),
    onShare: (() -> Unit)? = null,
    shareContentDescription: String = tr("مشاركة", "Share"),
    titleTag: String = "detail_top_bar_title"
) {
    val colors = AppColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = colors.surface,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = tr("رجوع", "Back"),
                        tint = colors.textPrimary
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag(titleTag)
                        )
                        if (!statusBadgeText.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.successBg,
                                border = BorderStroke(1.dp, colors.successBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colors.successText)
                                    )
                                    Text(
                                        text = statusBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.successText,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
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

                if (onShare != null) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("detail_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = shareContentDescription,
                            tint = colors.textMuted
                        )
                    }
                }

                if (onAddAction != null || onEdit != null || onDelete != null) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_more_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = tr("خيارات الملف", "Profile options"),
                                tint = colors.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = colors.surface
                        ) {
                            if (onAddAction != null) {
                                DropdownMenuItem(
                                    text = { Text(addLabel, color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primaryAccent)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onAddAction()
                                    },
                                    modifier = Modifier.testTag("detail_menu_add")
                                )
                            }
                            if (onEdit != null) {
                                DropdownMenuItem(
                                    text = { Text(editLabel, color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primaryAccent)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onEdit()
                                    },
                                    modifier = Modifier.testTag("detail_menu_edit")
                                )
                            }
                            if (onDelete != null) {
                                DropdownMenuItem(
                                    text = { Text(deleteLabel, color = colors.error, style = MaterialTheme.typography.bodyMedium) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.error)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
                                    },
                                    modifier = Modifier.testTag("detail_menu_delete")
                                )
                            }
                        }
                    }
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
            val resolvedBadgeBg = badgeColor ?: colors.error
            val badgeTextColor = if (wcagContrastRatio(Color.White, resolvedBadgeBg) >= 4.5) {
                Color.White
            } else {
                Color(0xFF0B1118)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .clip(CircleShape)
                    .background(resolvedBadgeBg)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeTextColor,
                    maxLines = 1
                )
            }
        }
    }
}

val LocalBottomBarClearance = staticCompositionLocalOf { 0.dp }

private fun buildFloatingNotchedBottomBarPath(
    width: Float,
    height: Float,
    topY: Float,
    cornerRadius: Float,
    cradleCenterY: Float,
    cradleRadius: Float,
    shoulderSpan: Float
): Path {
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

    val safeRadius = cornerRadius
        .coerceAtMost((xStart) * 0.8f)
        .coerceAtMost((height - topY) * 0.48f)
        .coerceAtLeast(0f)

    return Path().apply {
        // Start below top-left corner and trace top-left corner clockwise
        moveTo(0f, topY + safeRadius)
        arcTo(
            rect = Rect(0f, topY, safeRadius * 2f, topY + safeRadius * 2f),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )

        // Left shoulder into sculpted center cradle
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

        // Right shoulder into top-right corner
        lineTo(width - safeRadius, topY)
        arcTo(
            rect = Rect(width - safeRadius * 2f, topY, width, topY + safeRadius * 2f),
            startAngleDegrees = 270f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )

        // Right edge into bottom-right corner
        lineTo(width, height - safeRadius)
        arcTo(
            rect = Rect(width - safeRadius * 2f, height - safeRadius * 2f, width, height),
            startAngleDegrees = 0f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )

        // Bottom edge into bottom-left corner
        lineTo(safeRadius, height)
        arcTo(
            rect = Rect(0f, height - safeRadius * 2f, safeRadius * 2f, height),
            startAngleDegrees = 90f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )

        // Left edge back to top-left corner start
        close()
    }
}

private val BottomBarShadowLayers = listOf(
    12f to 0.022f,
    7f to 0.034f,
    3.5f to 0.048f,
    1.5f to 0.060f
)

@Composable
fun EmeraldBottomBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onCenterFabClick: () -> Unit,
    compact: Boolean = false
) {
    val colors = AppColors.current
    val isEn = LocalAppLanguage.current == "en"
    val compactProgress by animateFloatAsState(
        targetValue = if (compact) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1400f
        ),
        label = "bottom_bar_compact_progress"
    )
    val clampedProgress = compactProgress.coerceIn(0f, 1f)
    val topShoulderOffset = androidx.compose.ui.unit.lerp(24.dp, 18.dp, clampedProgress)
    val fabDiameter = androidx.compose.ui.unit.lerp(56.dp, 48.dp, clampedProgress)
    val fabIconSize = androidx.compose.ui.unit.lerp(28.dp, 24.dp, clampedProgress)
    val cradleRadiusDp = androidx.compose.ui.unit.lerp(34.dp, 28.dp, clampedProgress)
    val cradleCenterOffset = androidx.compose.ui.unit.lerp(28.dp, 23.dp, clampedProgress)
    val shoulderSpanDp = androidx.compose.ui.unit.lerp(13.dp, 11.dp, clampedProgress)
    val rowHeight = androidx.compose.ui.unit.lerp(64.dp, 52.dp, clampedProgress)
    val centerSpacerWidth = androidx.compose.ui.unit.lerp(78.dp, 66.dp, clampedProgress)
    val horizontalMargin = androidx.compose.ui.unit.lerp(16.dp, 24.dp, clampedProgress)
    val bottomMargin = androidx.compose.ui.unit.lerp(5.dp, 4.dp, clampedProgress)
    // Match EmeraldShapes.large (16.dp) corner radius across all four corners
    val cornerRadiusDp = 16.dp
    // Keep outer Scaffold bottomBar measure height fixed to the expanded footprint (24 + 64 + 5 = 93.dp)
    // so collapsing/expanding on scroll never forces NavHost or LazyColumn relayout per frame.
    val stableExpandedHeight = 93.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .heightIn(min = stableExpandedHeight)
            .padding(start = horizontalMargin, end = horizontalMargin, bottom = bottomMargin),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("floating_bottom_bar_surface")
                .drawWithCache {
                    val topY = topShoulderOffset.toPx()
                    val cornerRadius = cornerRadiusDp.toPx()
                    val cradleCenterY = cradleCenterOffset.toPx()
                    val cradleRadius = cradleRadiusDp.toPx()
                    val shoulderSpan = shoulderSpanDp.toPx()
                    val barPath = buildFloatingNotchedBottomBarPath(
                        width = size.width,
                        height = size.height,
                        topY = topY,
                        cornerRadius = cornerRadius,
                        cradleCenterY = cradleCenterY,
                        cradleRadius = cradleRadius,
                        shoulderSpan = shoulderSpan
                    )
                    val shadowBase = colors.shadowColor
                    val shadowOffsetPx = 2.dp.toPx()
                    val borderColor = colors.border.copy(alpha = if (colors.isDark) 0.9f else 0.8f)
                    val borderStroke = Stroke(
                        width = 1.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val shadowStrokes = BottomBarShadowLayers.map { (strokeDpValue, alpha) ->
                        (shadowBase.copy(alpha = alpha)) to Stroke(
                            width = strokeDpValue.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    }
                    onDrawBehind {
                        translate(top = shadowOffsetPx) {
                            shadowStrokes.forEach { (color, stroke) ->
                                drawPath(
                                    path = barPath,
                                    color = color,
                                    style = stroke
                                )
                            }
                        }
                        drawPath(
                            path = barPath,
                            color = colors.surface
                        )
                        drawPath(
                            path = barPath,
                            color = borderColor,
                            style = borderStroke
                        )
                    }
                }
        ) {

            // Bottom navigation items inside floating bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topShoulderOffset)
                    .height(rowHeight)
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
                    compact = compact,
                    compactProgress = clampedProgress,
                    onClick = { onNavigate(NavRoutes.DASHBOARD) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = if (isEn) "Properties" else "العقارات",
                    selected = currentRoute == NavRoutes.PROPERTIES,
                    selectedIcon = Icons.Rounded.Apartment,
                    unselectedIcon = Icons.Outlined.Apartment,
                    testTag = "nav_properties",
                    compact = compact,
                    compactProgress = clampedProgress,
                    onClick = { onNavigate(NavRoutes.PROPERTIES) },
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(centerSpacerWidth))

                BottomNavItem(
                    label = if (isEn) "Financials" else "المالية",
                    selected = currentRoute == NavRoutes.FINANCIALS,
                    selectedIcon = Icons.Rounded.AccountBalanceWallet,
                    unselectedIcon = Icons.Outlined.AccountBalanceWallet,
                    testTag = "nav_financials",
                    compact = compact,
                    compactProgress = clampedProgress,
                    onClick = { onNavigate(NavRoutes.FINANCIALS) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = if (isEn) "More" else "المزيد",
                    selected = currentRoute == NavRoutes.MORE,
                    selectedIcon = Icons.Rounded.GridView,
                    unselectedIcon = Icons.Outlined.GridView,
                    testTag = "nav_more",
                    compact = compact,
                    compactProgress = clampedProgress,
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
                    modifier = Modifier.size(fabIconSize)
                )
            }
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
    compact: Boolean = false,
    compactProgress: Float = if (compact) 1f else 0f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val progress = compactProgress.coerceIn(0f, 1f)
    val pillWidth = androidx.compose.ui.unit.lerp(50.dp, 42.dp, progress)
    val pillHeight = androidx.compose.ui.unit.lerp(30.dp, 25.dp, progress)
    val iconSize = androidx.compose.ui.unit.lerp(22.dp, 19.dp, progress)
    val verticalPad = androidx.compose.ui.unit.lerp(4.dp, 2.dp, progress)
    val labelGap = androidx.compose.ui.unit.lerp(2.dp, 1.dp, progress)
    val labelScale = androidx.compose.ui.util.lerp(1f, 0.88f, progress)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = verticalPad)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(pillHeight)
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) colors.primaryAccent.copy(alpha = 0.15f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (selected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = if (selected) colors.primaryAccent else colors.textMuted,
                modifier = Modifier.size(iconSize)
            )
        }
        Spacer(modifier = Modifier.height(labelGap))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primaryAccent else colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer {
                scaleX = labelScale
                scaleY = labelScale
                transformOrigin = TransformOrigin.Center
            }
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PaymentStatusPill(statusName: String, label: String) {
    val colors = AppColors.current
    when (statusName) {
        "PAID" -> StatusPill(label, colors.successBg, colors.successText, colors.successBorder)
        "OVERDUE" -> StatusPill(label, colors.errorContainer, colors.error, colors.error.copy(alpha = 0.25f))
        "REVERSED" -> StatusPill(label, colors.surfaceSubtle, colors.textMuted, colors.border)
        else -> StatusPill(label, colors.amberBackground, colors.amberText, colors.amberBorder)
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
    trailingIcon: (@Composable () -> Unit)? = null,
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
                    color = colors.primaryAccent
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
                        tint = if (isFocused) colors.primaryAccent else colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            trailingIcon = trailingIcon,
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
                focusedContainerColor = colors.fieldContainer,
                unfocusedContainerColor = colors.fieldContainer,
                focusedBorderColor = colors.primaryAccent,
                unfocusedBorderColor = colors.inputBorder,
                cursorColor = colors.primaryAccent,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedPlaceholderColor = colors.textMuted,
                unfocusedPlaceholderColor = colors.textMuted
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
    val routeActive = LocalRouteActive.current
    LaunchedEffect(routeActive) {
        if (!routeActive) {
            expanded = false
        }
    }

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
                    color = colors.primaryAccent
                )
            }
        }

        Box {
            val selectedBodyStyle = MaterialTheme.typography.bodyLarge
            val menuBodyStyle = MaterialTheme.typography.bodyMedium
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.fieldContainer,
                border = BorderStroke(if (expanded) 1.5.dp else 1.dp, if (expanded) colors.primaryAccent else colors.inputBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = true }
                    .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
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
                        val selectedAnnotated = remember(selectedText, selectedBodyStyle.fontSize) {
                            CurrencyDisplayHelper.buildAnnotatedTextWithSaudiRiyal(
                                text = selectedText,
                                baseFontSize = selectedBodyStyle.fontSize,
                                symbolScale = 1.22f
                            )
                        }
                        Text(
                            text = selectedAnnotated,
                            style = selectedBodyStyle,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = tr("فتح القائمة", "Open menu"),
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
                    val labelText = optionLabel(item)
                    val annotatedLabel = remember(labelText, menuBodyStyle.fontSize) {
                        CurrencyDisplayHelper.buildAnnotatedTextWithSaudiRiyal(
                            text = labelText,
                            baseFontSize = menuBodyStyle.fontSize,
                            symbolScale = 1.22f
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = annotatedLabel,
                                style = menuBodyStyle,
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
                    .background(colors.primaryAccent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primaryAccent,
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
    val taskAccent = if (colors.isDark) colors.secondaryAccent else colors.primaryDeep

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
                    accentTint = colors.primaryAccent
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = tr("إضافة سريعة", "Quick Add"),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = tr("اختر الإجراء المطلوب تسجيله فوراً", "Choose an action to record immediately"),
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
                    contentDescription = tr("إغلاق", "Close"),
                    tint = colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        HorizontalDivider(color = colors.border.copy(alpha = 0.7f))

        Text(
            text = tr("العمليات اليومية السريعة", "Daily Quick Actions"),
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
                title = tr("سند قبض / دفعة", "Payment Receipt"),
                subtitle = tr("إيجار، مقدم، أو سعي", "Rent, advance, or fee"),
                accentTint = colors.primaryAccent,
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
                title = tr("صيانة أو مصروف", "Maintenance / Expense"),
                subtitle = tr("إصلاحات ومرافق", "Repairs & utilities"),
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
            text = tr("العقارات والعقود والمتابعة", "Properties, Leases & Follow-up"),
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
                title = tr("إضافة عقار جديد", "Add New Property"),
                subtitle = tr("عمارة سكنية، مجمع فلل، أو مبنى تجاري", "Apartment building, villa complex, or commercial"),
                accentTint = colors.primaryAccent,
                testTag = "quick_add_property",
                onClick = {
                    onDismiss()
                    onAddProperty()
                }
            )
            QuickActionRow(
                icon = Icons.Rounded.PersonAdd,
                title = tr("إضافة مستأجر وعقد جديد", "Add New Tenant & Lease"),
                subtitle = tr("ربط بوحدة شاغرة، جدولة مرنة، ومرفقات العقد", "Link vacant unit, flexible schedule & attachments"),
                accentTint = colors.secondaryAccent,
                testTag = "quick_add_tenant",
                onClick = {
                    onDismiss()
                    onAddTenant()
                }
            )
            QuickActionRow(
                icon = Icons.Rounded.EventNote,
                title = tr("إنشاء مهمة / موعد بالتقويم", "New Calendar Task / Event"),
                subtitle = tr("معاينة، متابعة تحصيل، أو تذكير بموعد", "Viewing, collection follow-up, or reminder"),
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
    val tint = accentTint ?: colors.primaryAccent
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
    onOpenMarketing: () -> Unit,
    isOpen: Boolean = true,
    isVisuallyActive: Boolean = isOpen,
    onDrawerWidthMeasured: (Int) -> Unit = {}
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val currency = uiState.settings.currencySymbol

    ModalDrawerSheet(
        drawerContainerColor = colors.surface,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .width(256.dp)
            .widthIn(max = 256.dp)
            .fillMaxHeight()
            .onSizeChanged { onDrawerWidthMeasured(it.width) }
            .graphicsLayer { alpha = if (isVisuallyActive) 1f else 0f }
            .testTag("dashboard_drawer_sheet")
    ) {
        val drawerListState = rememberLazyListState()
        if (!isVisuallyActive) {
            Box(modifier = Modifier.fillMaxSize())
            return@ModalDrawerSheet
        }

        val overduePayments = remember(uiState.payments, uiState.balanceResolution) {
            uiState.payments.filter {
                it.statusEnum == PaymentStatus.OVERDUE && uiState.isCollectibleOpenClaim(it)
            }
        }
        val vacantUnits = remember(uiState.units) {
            uiState.units.filter { it.statusEnum == UnitStatus.VACANT }
        }
        val propMap = remember(uiState.properties) {
            uiState.properties.associateBy { it.id }
        }

        LazyColumn(
            state = drawerListState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "drawer_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primaryAccent.copy(alpha = 0.14f),
                        onClick = onCloseDrawer,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("drawer_close_menu_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Menu,
                                contentDescription = tr("إغلاق القائمة", "Close Menu"),
                                tint = colors.primaryAccent
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("القائمة السريعة والتنبيهات", "Quick Menu & Alerts"),
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tr("المتأخرات، الشواغر، والتسويق", "Overdue, Vacant & Marketing"),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Marketing Hub Shortcut inside the 3-line menu drawer
            item(key = "drawer_marketing_shortcut") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.primaryAccent.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f)),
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
                                Icon(Icons.Rounded.Campaign, contentDescription = tr("التسويق", "Marketing"), tint = colors.onPrimary, modifier = Modifier.size(22.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(tr("التسويق العقاري والمهتمين", "Real Estate Marketing & Leads"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.primaryAccent)
                                Text(tr("عروض الوحدات بالصور والفيديو وإرسال بيانات المهتمين", "Unit offers with photos/videos & lead sharing"), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            }
                        }
                    }
                }
            }

            item(key = "drawer_divider_1") {
                HorizontalDivider(color = colors.border)
            }

            // Section 1: Overdue Payments
            item(key = "drawer_overdue_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isEn) "Overdue (${Formatters.formatCount(overduePayments.size)})" else "المتأخرات (${overduePayments.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = tr("عرض المالية", "View Financials"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primaryAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onCloseDrawer()
                                onOpenFinancials()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                    )
                }
            }

            if (overduePayments.isEmpty()) {
                item(key = "drawer_overdue_empty") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.successBg,
                        border = BorderStroke(1.dp, colors.successBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("لا توجد دفعات متأخرة حالياً", "No overdue payments right now"), style = MaterialTheme.typography.bodyMedium, color = colors.successText)
                        }
                    }
                }
            } else {
                items(
                    items = overduePayments,
                    key = { "drawer_overdue_${it.id}" }
                ) { payment ->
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
                                Text(payment.tenantNameSnapshot, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${Formatters.formatAmount(uiState.resolvedClaimAmount(payment), currency)} • ${Formatters.formatDate(payment.dueDateMillis)}",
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
                                        onCloseDrawer()
                                        onMarkPaymentPaid(payment)
                                    }
                            ) {
                                Text(
                                    tr("تحصيل", "Collect"),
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

            item(key = "drawer_divider_2") {
                HorizontalDivider(color = colors.border)
            }

            // Section 2: Vacant Units
            item(key = "drawer_vacant_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DoorFront, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isEn) "Vacant (${Formatters.formatCount(vacantUnits.size)})" else "الشواغر (${vacantUnits.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = tr("كل الوحدات", "All Units"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primaryAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onCloseDrawer()
                                onOpenProperties()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                    )
                }
            }

            if (vacantUnits.isEmpty()) {
                item(key = "drawer_vacant_empty") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.successBg,
                        border = BorderStroke(1.dp, colors.successBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("جميع الوحدات مؤجرة بالكامل", "All units are fully occupied"), style = MaterialTheme.typography.bodyMedium, color = colors.successText)
                        }
                    }
                }
            } else {
                items(
                    items = vacantUnits,
                    key = { "drawer_vacant_${it.id}" }
                ) { unit ->
                    val propName = propMap[unit.propertyId]?.name ?: tr("عقار", "Property")
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.amberBackground,
                        border = BorderStroke(1.dp, colors.amberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onCloseDrawer()
                                onAssignTenantToUnit(unit)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (isEn) "$propName - Unit ${formatUnitDisplayNumber(unit.unitNumber, lang)}" else "$propName - وحدة ${unit.unitNumber}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (isEn) "Rent ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.localizedLabel(lang)})"
                                    else "إيجار ${Formatters.formatAmount(unit.rentAmount, currency)} (${unit.rentBasisEnum.arabicLabel})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.amberText
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.primaryAccent),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onCloseDrawer()
                                        onAssignTenantToUnit(unit)
                                    }
                            ) {
                                Text(
                                    tr("تسكين", "Assign"),
                                    color = colors.primaryAccent,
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

private enum class NotificationSheetFilter(val arabicLabel: String, val englishLabel: String) {
    ALL("الكل", "All"),
    RENT("الإيجارات", "Rent"),
    CONTRACTS("العقود", "Leases"),
    TASKS_MAINT("المهام والصيانة", "Tasks & Maint.")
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
    onDismissLog: (Long) -> Unit = {},
    notificationLogs: List<NotificationLogEntity> = uiState.notificationLogs
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"
    val colors = AppColors.current
    val context = LocalContext.current
    val currency = uiState.settings.currencySymbol
    val now = System.currentTimeMillis()
    val todayStart = NotificationPlanner.startOfDay(now)
    val dayMillis = 86_400_000L

    var selectedFilter by remember { mutableStateOf(NotificationSheetFilter.ALL) }
    val permissionState = NotificationPermissionHelper.resolvePermissionState(context)

    val rentLeadDays = uiState.settings.rentReminderDaysBefore.coerceIn(1, 14)
    val contractLeadDays = uiState.settings.contractReminderDaysBefore.coerceIn(1, 90)

    val overduePayments = uiState.payments.filter {
        uiState.isCollectibleOpenClaim(it) &&
            (it.statusEnum == PaymentStatus.OVERDUE || NotificationPlanner.startOfDay(it.dueDateMillis) < todayStart)
    }
    val dueSoonPayments = uiState.payments.filter {
        uiState.isCollectibleOpenClaim(it) &&
            it.statusEnum == PaymentStatus.PENDING &&
            NotificationPlanner.startOfDay(it.dueDateMillis) in todayStart..(todayStart + rentLeadDays * dayMillis)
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

    val visibleLogs = remember(notificationLogs, selectedFilter) {
        notificationLogs.filter { log ->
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

    val activeAlertsTotal = overduePayments.size + dueSoonPayments.size + expiringTenants.size +
        expiredActiveTenants.size + dueOpenTasks.size + pendingExpenses.size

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
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = colors.primaryAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(tr("مركز الإشعارات والتنبيهات", "Notifications & Alerts Center"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Text(
                        if (isEn) "${Formatters.formatCount(activeAlertsTotal)} active alerts" else "$activeAlertsTotal تنبيه نشط",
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
                    Icon(Icons.Rounded.Refresh, contentDescription = tr("فحص وجدولة الإشعارات", "Scan & Schedule Notifications"), tint = colors.primaryAccent)
                }
                IconButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("notifications_open_settings_button")
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = tr("إعدادات الإشعارات", "Notification Settings"), tint = colors.textMuted)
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
                                Text(tr("الإشعارات المحلية متوقفة", "Local Notifications Paused"), style = MaterialTheme.typography.titleMedium, color = colors.amberText)
                                Text(tr("فعّلها من الإعدادات لاستلام التنبيهات حتى عند إغلاق التطبيق", "Enable in settings to receive alerts even when closed"), style = MaterialTheme.typography.labelSmall, color = colors.amberText)
                            }
                        }
                        TextButton(onClick = {
                            onDismiss()
                            onOpenSettings()
                        }) {
                            Text(tr("تفعيل", "Enable"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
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
                                Text(tr("يلزم السماح بصلاحية الإشعارات", "Notification Permission Required"), style = MaterialTheme.typography.titleMedium, color = colors.error)
                                Text(
                                    tr("امنح التطبيق صلاحية الإشعارات لوصول تنبيهات الإيجار والعقود والمهام عند إغلاق التطبيق.", "Grant notification permission to receive rent, lease, and task alerts."),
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
                            Text(tr("منح صلاحية الإشعارات الآن", "Grant Permission Now"), color = colors.onPrimary, fontWeight = FontWeight.Bold)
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
                                Text(tr("إشعارات التطبيق محظورة من الجهاز", "Notifications Blocked by Device"), style = MaterialTheme.typography.titleMedium, color = colors.amberText)
                                Text(tr("افتح إعدادات النظام وفعّل الإشعارات لاستقبال التنبيهات المجدولة.", "Open system settings and enable notifications for scheduled alerts."), style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenSystemNotificationSettings,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.primaryAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("notifications_open_system_settings_button")
                        ) {
                            Text(tr("فتح إعدادات الإشعارات في الجهاز", "Open Device Notification Settings"), color = colors.primaryAccent)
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
                                tr("الإشعارات المحلية مفعّلة وتعمل بالخلفية", "Local notifications active in background"),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.successText
                            )
                        }
                        TextButton(
                            onClick = onTestNotification,
                            modifier = Modifier.testTag("notifications_test_button")
                        ) {
                            Text(tr("إشعار تجريبي", "Test Alert"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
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
                val isSelected = selectedFilter == filter
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedFilter = filter },
                    label = { Text(if (isEn) filter.englishLabel else filter.arabicLabel) },
                    colors = emeraldFilterChipColors(),
                    border = emeraldFilterChipBorder(isSelected),
                    modifier = Modifier.testTag("notif_filter_${filter.name}")
                )
            }
        }

        if (!hasLiveAlerts && visibleLogs.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.CheckCircle,
                title = tr("لا توجد تنبيهات جديدة", "No New Alerts"),
                subtitle = tr("جميع العقود والمدفوعات والمهام والوحدات في حالة مستقرة وممتازة.", "All leases, payments, tasks, and units are in good standing.")
            )
        } else {
            if (showRentSection) {
                overduePayments.forEach { p ->
                    val amountText = Formatters.formatAmount(uiState.resolvedClaimAmount(p), currency)
                    NotificationItemCard(
                        icon = Icons.Rounded.WarningAmber,
                        tint = colors.error,
                        title = if (isEn) "Overdue Payment: ${p.tenantNameSnapshot}" else "دفعة متأخرة: ${p.tenantNameSnapshot}",
                        subtitle = if (isEn) {
                            "Amount $amountText • Due ${Formatters.formatDate(p.dueDateMillis)}"
                        } else {
                            "مبلغ $amountText • استحقاق ${Formatters.formatDate(p.dueDateMillis)}"
                        },
                        onClick = {
                            onDismiss()
                            onOpenFinancials()
                        }
                    )
                }
                dueSoonPayments.forEach { p ->
                    val amountText = Formatters.formatAmount(uiState.resolvedClaimAmount(p), currency)
                    val days = Formatters.daysRemaining(p.dueDateMillis).coerceAtLeast(0L)
                    val timing = if (isEn) {
                        if (days == 0L) "Due today" else "${Formatters.formatCount(days.toInt())}d left"
                    } else {
                        if (days == 0L) "تستحق اليوم" else "متبقي $days يوم"
                    }
                    NotificationItemCard(
                        icon = Icons.Rounded.ReceiptLong,
                        tint = colors.tertiary,
                        title = if (isEn) "Rent Due Soon: ${p.tenantNameSnapshot}" else "استحقاق إيجار قريب: ${p.tenantNameSnapshot}",
                        subtitle = if (isEn) {
                            "$timing • Amount $amountText (${Formatters.formatDate(p.dueDateMillis)})"
                        } else {
                            "$timing • مبلغ $amountText (${Formatters.formatDate(p.dueDateMillis)})"
                        },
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
                        title = if (isEn) "Expired Lease: ${t.fullName}" else "عقد إيجار منتهٍ: ${t.fullName}",
                        subtitle = if (isEn) {
                            "Expired ${Formatters.formatDate(t.leaseEndMillis)} • Please renew or archive"
                        } else {
                            "انتهى في ${Formatters.formatDate(t.leaseEndMillis)} • يرجى التجديد أو الأرشفة"
                        },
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
                        title = if (isEn) {
                            if (days == 0L) "Lease Expires Today: ${t.fullName}" else "Lease Expiring Soon: ${t.fullName}"
                        } else {
                            if (days == 0L) "عقد ينتهي اليوم: ${t.fullName}" else "عقد قريب الانتهاء: ${t.fullName}"
                        },
                        subtitle = if (isEn) {
                            "${Formatters.formatCount(days.toInt())}d remaining • Ends ${Formatters.formatDate(t.leaseEndMillis)}"
                        } else {
                            "متبقي $days يوم • ينتهي في ${Formatters.formatDate(t.leaseEndMillis)}"
                        },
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
                        tint = if (isOverdueTask) colors.error else colors.primaryAccent,
                        title = if (isEn) {
                            "${if (isOverdueTask) "Overdue Task" else "Task Reminder"}: ${task.title}"
                        } else {
                            "${if (isOverdueTask) "مهمة متأخرة" else "تذكير مهمة"}: ${task.title}"
                        },
                        subtitle = "${task.categoryEnum.localizedLabel(lang)} • ${Formatters.formatDate(task.dueDateMillis)}",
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
                        title = if (isEn) "Pending Maint./Expense: ${e.title}" else "صيانة / مصروف مستحق: ${e.title}",
                        subtitle = if (isEn) {
                            "Amount: ${Formatters.formatAmount(e.amount, currency)} • ${Formatters.formatDate(e.dateMillis)}"
                        } else {
                            "المبلغ: ${Formatters.formatAmount(e.amount, currency)} • ${Formatters.formatDate(e.dateMillis)}"
                        },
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
                        title = if (isEn) "Unit Under Maintenance: ${formatUnitDisplayNumber(u.unitNumber, lang)}" else "وحدة قيد الصيانة: ${u.unitNumber}",
                        subtitle = if (isEn) {
                            "${formatFloorDisplay(u.floor, lang)} • Follow up on maintenance work"
                        } else {
                            "الدور ${u.floor} • يرجى متابعة أعمال الصيانة"
                        },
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
                        tint = colors.primaryAccent,
                        title = if (isEn) "Vacant Unit: ${formatUnitDisplayNumber(u.unitNumber, lang)}" else "وحدة شاغرة: ${u.unitNumber}",
                        subtitle = if (isEn) {
                            "${formatFloorDisplay(u.floor, lang)} • Set rent ${Formatters.formatAmount(u.rentAmount, currency)}"
                        } else {
                            "الدور ${u.floor} • الإيجار المحدد ${Formatters.formatAmount(u.rentAmount, currency)}"
                        },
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
                        text = if (isEn) "Sent Notifications Log (${Formatters.formatCount(visibleLogs.size)})" else "سجل الإشعارات المرسلة (${visibleLogs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    if (visibleLogs.any { !it.isRead }) {
                        TextButton(onClick = onMarkAllRead) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("تحديد كمقروء", "Mark Read"), color = colors.primaryAccent)
                        }
                    }
                }
                visibleLogs.take(15).forEach { log ->
                    val logTint = when (log.categoryEnum) {
                        NotificationCategory.RENT_PAYMENT -> colors.error
                        NotificationCategory.CONTRACT_EXPIRY -> colors.tertiary
                        NotificationCategory.TASK_REMINDER -> colors.primaryAccent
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
        color = if (isUnread) colors.primaryAccent.copy(alpha = 0.08f) else colors.canvasBg,
        border = BorderStroke(1.dp, if (isUnread) colors.primaryAccent.copy(alpha = 0.35f) else colors.border),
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
                                .background(colors.primaryAccent)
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
                Icon(Icons.Rounded.Close, contentDescription = tr("إخفاء الإشعار", "Dismiss notification"), tint = colors.textMuted, modifier = Modifier.size(18.dp))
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
    title: String? = null,
    initialDateMillis: Long,
    minYear: Int = 1950,
    maxYear: Int = 2045,
    hourOfDay: Int = 12,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val isEn = LocalAppLanguage.current == "en"
    val resolvedTitle = title ?: if (isEn) "Select Date" else "اختيار التاريخ"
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

    val monthNames = remember(isEn) { Formatters.monthNames(isEn) }
    val weekHeaders = remember(isEn) { Formatters.weekdayHeaders(isEn) }
    val weekdayNames = remember(isEn) {
        if (isEn) {
            mapOf(
                Calendar.SATURDAY to "Sat",
                Calendar.SUNDAY to "Sun",
                Calendar.MONDAY to "Mon",
                Calendar.TUESDAY to "Tue",
                Calendar.WEDNESDAY to "Wed",
                Calendar.THURSDAY to "Thu",
                Calendar.FRIDAY to "Fri"
            )
        } else {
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
    val selectedWeekdayName = weekdayNames[selectedCal.get(Calendar.DAY_OF_WEEK)] ?: ""
    val headerFormatted = if (isEn) {
        "$selectedWeekdayName, ${monthNames[selectedMonth]} ${selectedCal.get(Calendar.DAY_OF_MONTH)}, $selectedYear"
    } else {
        "$selectedWeekdayName، ${selectedCal.get(Calendar.DAY_OF_MONTH)} ${monthNames[selectedMonth]} $selectedYear"
    }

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
                        text = resolvedTitle,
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
                                        text = monthNames[displayedMonth],
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (viewMode == DatePickerViewMode.MONTHS) colors.onPrimary else colors.textPrimary
                                    )
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = tr("تغيير الشهر", "Change Month"),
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
                                        contentDescription = tr("تغيير السنة", "Change Year"),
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
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = tr("الشهر السابق", "Previous Month"), tint = colors.primaryAccent)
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
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = tr("الشهر التالي", "Next Month"), tint = colors.primaryAccent)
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
                                                text = monthNames[mIdx],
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
                                                        isToday -> colors.primaryAccent.copy(alpha = 0.14f)
                                                        else -> Color.Transparent
                                                    },
                                                    border = if (isToday && !isSelected) BorderStroke(1.dp, colors.primaryAccent) else null,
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
                            Icon(Icons.Rounded.Today, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("اليوم", "Today"), color = colors.primaryAccent)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onDismiss) {
                                Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                            }
                            Button(
                                onClick = { onConfirm(selectedCal.timeInMillis) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier.testTag("date_picker_confirm_button")
                            ) {
                                Text(tr("تأكيد", "Confirm"), color = colors.onPrimary)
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
    val isImage = fileInfo.mimeType.startsWith("image/", ignoreCase = true)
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
                        .background(colors.primaryAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isExcel -> Icons.Rounded.TableChart
                            isImage -> Icons.Rounded.Image
                            else -> Icons.Rounded.PictureAsPdf
                        },
                        contentDescription = fileInfo.formatLabel,
                        tint = colors.primaryAccent,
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
                        color = colors.primaryAccent,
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
                border = BorderStroke(1.dp, colors.primaryAccent),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("export_sheet_save_button")
            ) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEn) "Save" else "حفظ بالتنزيلات",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onShareFile,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.primaryAccent),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("export_sheet_share_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEn) "Share" else "مشاركة",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primaryAccent,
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
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("export_sheet_whatsapp_button")
            ) {
                WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEn) "WhatsApp" else "واتساب",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onShareEmail,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("export_sheet_email_button")
            ) {
                Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEn) "Email" else "بريد إلكتروني",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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

fun PropertyType.icon(): ImageVector = when (this) {
    PropertyType.APARTMENT_BUILDING -> Icons.Rounded.Apartment
    PropertyType.RESIDENTIAL_COMPLEX -> Icons.Rounded.Domain
    PropertyType.VILLA_COMPLEX -> Icons.Rounded.HolidayVillage
    PropertyType.VILLA -> Icons.Rounded.Villa
    PropertyType.DUPLEX -> Icons.Rounded.HomeWork
    PropertyType.RESIDENTIAL_TOWER -> Icons.Rounded.LocationCity
    PropertyType.COMMERCIAL -> Icons.Rounded.Business
    PropertyType.MIXED -> Icons.Rounded.Storefront
    PropertyType.WAREHOUSE -> Icons.Rounded.Warehouse
}

@Composable
fun rememberDisplayImageModel(
    path: String,
    preferThumbnail: Boolean = true
): Any? {
    val context = LocalContext.current
    val initialHint = remember(path) {
        when {
            path.isBlank() -> null
            path.startsWith("content://", ignoreCase = true) ||
                path.startsWith("http://", ignoreCase = true) ||
                path.startsWith("https://", ignoreCase = true) -> Uri.parse(path)
            else -> {
                val normalized = if (path.startsWith("file://", ignoreCase = true)) {
                    Uri.parse(path).path.orEmpty()
                } else {
                    path
                }
                if (normalized.isBlank() || normalized.endsWith(".aqarfile", ignoreCase = true)) {
                    null
                } else {
                    File(normalized)
                }
            }
        }
    }
    val resolved by produceState<Any?>(
        initialValue = initialHint,
        key1 = path,
        key2 = preferThumbnail,
        key3 = context
    ) {
        if (path.isBlank() ||
            path.startsWith("content://", ignoreCase = true) ||
            path.startsWith("http://", ignoreCase = true) ||
            path.startsWith("https://", ignoreCase = true)
        ) {
            value = initialHint
        } else {
            value = withContext(Dispatchers.IO) {
                com.example.storage.FileOptimizationEngine.resolveDisplayImageModel(
                    context = context,
                    path = path,
                    preferThumbnail = preferThumbnail
                )
            }
        }
    }
    return resolved
}

@Composable
fun PropertyAvatar(
    imagePath: String,
    accentColor: Color,
    contentDescription: String? = null,
    size: Dp = 46.dp,
    cornerRadius: Dp = 12.dp,
    testTagPrefix: String = "",
    propertyType: PropertyType = PropertyType.APARTMENT_BUILDING,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetSizePx = with(density) { size.roundToPx().coerceAtLeast(1) }
    val resolvedModel = rememberDisplayImageModel(imagePath, preferThumbnail = true)
    val imageRequest = remember(resolvedModel, targetSizePx, context) {
        resolvedModel?.let { model ->
            ImageRequest.Builder(context)
                .data(model)
                .size(targetSizePx, targetSizePx)
                .crossfade(false)
                .build()
        }
    }
    var showFallbackIcon by remember(imagePath, resolvedModel) { mutableStateOf(true) }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(accentColor.copy(alpha = 0.12f))
            .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest == null || showFallbackIcon) {
            Icon(
                imageVector = propertyType.icon(),
                contentDescription = if (imageRequest == null) contentDescription else null,
                tint = accentColor,
                modifier = Modifier
                    .size(size * 0.52f)
                    .then(
                        if (imageRequest == null && testTagPrefix.isNotBlank()) {
                            Modifier.testTag("${testTagPrefix}_icon")
                        } else {
                            Modifier
                        }
                    )
            )
        }
        if (imageRequest != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (testTagPrefix.isNotBlank()) Modifier.testTag("${testTagPrefix}_image") else Modifier)
            ) {
                AsyncImage(
                    model = imageRequest,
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



