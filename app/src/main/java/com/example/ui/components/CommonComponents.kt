package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import com.example.R
import com.example.data.local.ExpenseStatus
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import java.util.Calendar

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

@Composable
fun EmeraldBottomBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onCenterFabClick: () -> Unit
) {
    val colors = AppColors.current
    val isEn = LocalAppLanguage.current == "en"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colors.border, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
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

                Spacer(modifier = Modifier.width(68.dp))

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
        }

        // Raised Central Circular FAB
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-18).dp)
                .size(58.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = colors.primary.copy(alpha = 0.35f),
                    spotColor = colors.primary.copy(alpha = 0.35f)
                )
                .clip(CircleShape)
                .background(colors.primary)
                .border(3.dp, colors.surface, CircleShape)
                .clickable(onClick = onCenterFabClick)
                .testTag("center_quick_add_fab"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = if (isEn) "Quick add" else "إضافة سريعة",
                tint = colors.onPrimary,
                modifier = Modifier.size(30.dp)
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
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) colors.primary.copy(alpha = 0.14f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 4.dp),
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
            maxLines = 1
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
    when (statusName) {
        "PAID" -> StatusPill(label, colors.successBg, colors.successText, colors.successBorder)
        "OVERDUE" -> StatusPill(label, colors.errorContainer, colors.error, colors.error.copy(alpha = 0.25f))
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
    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
            Spacer(modifier = Modifier.height(4.dp))

            QuickActionRow(
                icon = Icons.Rounded.ReceiptLong,
                title = "تسجيل سند قبض / دفعة مالية",
                subtitle = "إيجار، دفعة مقدمة، عمولة سعي، أو شرط جزائي",
                testTag = "quick_add_payment",
                onClick = {
                    onDismiss()
                    onAddPayment()
                }
            )
            QuickActionRow(
                icon = Icons.Rounded.Build,
                title = "بلاغ صيانة أو مصروف عقاري",
                subtitle = "إصلاحات، فواتير مرافق، نظافة، أو رسوم تشغيلية",
                accentTint = colors.tertiary,
                testTag = "quick_add_expense",
                onClick = {
                    onDismiss()
                    onAddExpense()
                }
            )
            QuickActionRow(
                icon = Icons.Rounded.EventNote,
                title = "إنشاء مهمة / موعد بالتقويم",
                subtitle = "معاينة، متابعة تحصيل، أو تذكير بموعد مع Google Calendar",
                accentTint = colors.secondary,
                testTag = "quick_add_task",
                onClick = {
                    onDismiss()
                    onAddTask()
                }
            )
            QuickActionRow(
                icon = Icons.Rounded.PersonAdd,
                title = "إضافة مستأجر وعقد جديد",
                subtitle = "ربط بوحدة، جدولة مرنة، ومرفقات الهوية والعقد",
                testTag = "quick_add_tenant",
                onClick = {
                    onDismiss()
                    onAddTenant()
                }
            )
            QuickActionRow(
                icon = Icons.Rounded.Apartment,
                title = "إضافة عقار جديد",
                subtitle = "عمارة سكنية، مجمع فلل، أو مبنى تجاري",
                testTag = "quick_add_property",
                onClick = {
                    onDismiss()
                    onAddProperty()
                }
            )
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
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            }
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
    val overduePayments = uiState.payments.filter { it.statusEnum == PaymentStatus.OVERDUE }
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
                                Text(payment.tenantNameSnapshot, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${Formatters.formatAmount(payment.amount, currency)} • ${Formatters.formatDate(payment.dueDateMillis)}",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    uiState: MainUiState,
    onDismiss: () -> Unit,
    onOpenFinancials: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenProperties: () -> Unit
) {
    val colors = AppColors.current
    val currency = uiState.settings.currencySymbol
    val now = System.currentTimeMillis()
    val thirtyDays = 30L * 86_400_000L

    val overduePayments = uiState.payments.filter { it.statusEnum == PaymentStatus.OVERDUE }
    val expiringTenants = uiState.tenants.filter {
        it.isActive && it.leaseEndMillis >= now && (it.leaseEndMillis - now) <= thirtyDays
    }
    val vacantUnits = uiState.units.filter { it.statusEnum == UnitStatus.VACANT }
    val pendingExpenses = uiState.expenses.filter { it.statusEnum == ExpenseStatus.PENDING }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = colors.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("مركز الإشعارات والتنبيهات", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            }

            if (overduePayments.isEmpty() && expiringTenants.isEmpty() && vacantUnits.isEmpty() && pendingExpenses.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.CheckCircle,
                    title = "لا توجد تنبيهات جديدة",
                    subtitle = "جميع العقود والمدفوعات والوحدات في حالة مستقرة وممتازة."
                )
            } else {
                overduePayments.forEach { p ->
                    NotificationItemCard(
                        icon = Icons.Rounded.WarningAmber,
                        tint = colors.error,
                        title = "دفعة متأخرة: ${p.tenantNameSnapshot}",
                        subtitle = "مبلغ ${Formatters.formatAmount(p.amount, currency)} • استحقاق ${Formatters.formatDate(p.dueDateMillis)}",
                        onClick = {
                            onDismiss()
                            onOpenFinancials()
                        }
                    )
                }
                expiringTenants.forEach { t ->
                    val days = Formatters.daysRemaining(t.leaseEndMillis).coerceAtLeast(0)
                    NotificationItemCard(
                        icon = Icons.Rounded.EventBusy,
                        tint = colors.tertiary,
                        title = "عقد قريب الانتهاء: ${t.fullName}",
                        subtitle = "متبقي $days يوم • ينتهي في ${Formatters.formatDate(t.leaseEndMillis)}",
                        onClick = {
                            onDismiss()
                            onOpenArchive()
                        }
                    )
                }
                pendingExpenses.forEach { e ->
                    NotificationItemCard(
                        icon = Icons.Rounded.Build,
                        tint = colors.tertiary,
                        title = "صيانة / مصروف مستحق: ${e.title}",
                        subtitle = "المبلغ: ${Formatters.formatAmount(e.amount, currency)}",
                        onClick = {
                            onDismiss()
                            onOpenFinancials()
                        }
                    )
                }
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

