package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.FormDraftEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.forms.DraftApprovalResult
import com.example.forms.FormType
import com.example.localization.tr
import com.example.notifications.NotificationChannelHelper
import com.example.notifications.NotificationIntentExtras
import com.example.notifications.NotificationPermissionHelper
import com.example.notifications.NotificationPlanner
import com.example.ui.ExportedFileInfo
import com.example.ui.MainViewModel
import com.example.ui.components.BadgedTopBarIconButton
import com.example.ui.components.DashboardAlertsDrawerSheet
import com.example.ui.components.EmeraldBottomBar
import com.example.ui.components.EmeraldTopBar
import com.example.ui.components.ExportedFileActionSheet
import com.example.ui.components.LocalBottomBarClearance
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.NavRoutes
import com.example.ui.components.NotificationsSheet
import com.example.ui.components.QuickAddActionSheet
import com.example.utils.ReportExporter
import com.example.ui.screens.AboutSupportScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.CalendarTasksScreen
import com.example.ui.screens.CommunicationTemplatesScreen
import com.example.ui.screens.CompanyInfoScreen
import com.example.ui.screens.ContractsArchiveScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DraftsScreen
import com.example.ui.screens.ExpectedCollectionsScreen
import com.example.ui.screens.ExpenseFormSheet
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.MarketingScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PaymentFormSheet
import com.example.ui.screens.PropertiesScreen
import com.example.ui.screens.PropertyFormSheet
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TaskFormSheet
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.TenantFormSheet
import com.example.ui.screens.TenantsScreen
import com.example.ui.screens.UnitDetailScreen
import com.example.ui.screens.UnitFormSheet
import com.example.ui.screens.UserAccountScreen
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeProvider
import com.example.utils.Formatters
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingNotificationRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationChannelHelper.ensureChannels(this)
        pendingNotificationRoute = intent?.getStringExtra(NotificationIntentExtras.EXTRA_NAV_ROUTE)
        setContent {
            EmeraldEstateRoot(
                pendingNotificationRoute = pendingNotificationRoute,
                onConsumeNotificationRoute = { pendingNotificationRoute = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(NotificationIntentExtras.EXTRA_NAV_ROUTE)?.let { route ->
            pendingNotificationRoute = route
        }
    }
}

@Composable
fun EmeraldEstateRoot(
    viewModel: MainViewModel = viewModel(),
    pendingNotificationRoute: String? = null,
    onConsumeNotificationRoute: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val themePreset = AppThemePreset.fromKey(uiState.settings.themeKey)
    val themeMode = ThemeMode.fromKey(uiState.settings.themeMode)

    ThemeProvider(
        themeMode = themeMode,
        useDynamicColor = uiState.settings.useDynamicColor,
        themePreset = themePreset,
        languageCode = uiState.settings.languageCode,
        appFontKey = uiState.settings.appFontKey,
        customFontPath = uiState.settings.customFontPath,
        onThemeModeChange = { mode -> viewModel.updateThemeMode(mode.name) },
        onDynamicColorChange = { enabled -> viewModel.updateUseDynamicColor(enabled) },
        onPresetChange = { preset -> viewModel.updateTheme(preset.name) }
    ) {
        EmeraldEstateApp(
            viewModel = viewModel,
            pendingNotificationRoute = pendingNotificationRoute,
            onConsumeNotificationRoute = onConsumeNotificationRoute
        )
    }
}

@Composable
private fun EmeraldEstateApp(
    viewModel: MainViewModel,
    pendingNotificationRoute: String? = null,
    onConsumeNotificationRoute: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val exportedFileSheet by viewModel.exportedFileSheet.collectAsStateWithLifecycle()
    val pendingLegacyRestore by viewModel.pendingLegacyBackupRestore.collectAsStateWithLifecycle()
    val colors = AppColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }

    fun requestNotificationPermissionOrOpenSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationPermissionHelper.hasPostNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!NotificationPermissionHelper.areSystemNotificationsEnabled(context)) {
            context.startActivity(NotificationPermissionHelper.buildAppNotificationSettingsIntent(context))
        } else {
            viewModel.syncNotificationsNow(showFeedback = true)
        }
    }

    var pendingSaveFile by remember { mutableStateOf<ExportedFileInfo?>(null) }
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExporter.MIME_PDF)
    ) { destUri ->
        val info = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && info != null) {
            viewModel.saveExportedFileToUri(info, destUri)
        }
    }
    val saveXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExporter.MIME_XLSX)
    ) { destUri ->
        val info = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && info != null) {
            viewModel.saveExportedFileToUri(info, destUri)
        }
    }

    fun launchSaveAsPicker(info: ExportedFileInfo) {
        pendingSaveFile = info
        if (info.mimeType == ReportExporter.MIME_XLSX) {
            saveXlsxLauncher.launch(info.file.name)
        } else {
            savePdfLauncher.launch(info.file.name)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (!uiState.isReady) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = colors.primaryAccent)
        }
        return
    }

    if (!uiState.isUnlocked) {
        AuthScreen(
            settings = uiState.settings,
            userAccounts = uiState.userAccounts,
            pinError = uiState.pinError,
            onClearPinError = viewModel::clearPinError,
            onVerifyPin = viewModel::verifyPin,
            onUnlockWithoutPin = viewModel::unlockWithoutPin,
            onSwitchUser = viewModel::switchActiveUser,
            onCompleteOnboarding = viewModel::completeOnboarding
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NavRoutes.DASHBOARD
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var showQuickAddSheet by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }

    var editingProperty by remember { mutableStateOf<PropertyEntity?>(null) }
    var resumingPropertyDraft by remember { mutableStateOf<FormDraftEntity?>(null) }
    var showPropertyForm by remember { mutableStateOf(false) }

    var unitTargetPropertyId by remember { mutableStateOf<Long?>(null) }
    var editingUnit by remember { mutableStateOf<UnitEntity?>(null) }
    var showUnitForm by remember { mutableStateOf(false) }

    var editingTenant by remember { mutableStateOf<TenantEntity?>(null) }
    var preselectedUnitIdForTenant by remember { mutableStateOf<Long?>(null) }
    var showTenantForm by remember { mutableStateOf(false) }

    var preselectedTenantIdForPayment by remember { mutableStateOf<Long?>(null) }
    var showPaymentForm by remember { mutableStateOf(false) }
    var preselectedUnitIdForExpense by remember { mutableStateOf<Long?>(null) }
    var defaultExpenseCategory by remember { mutableStateOf(ExpenseCategory.MAINTENANCE) }
    var resumingExpenseDraft by remember { mutableStateOf<FormDraftEntity?>(null) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var showExpenseForm by remember { mutableStateOf(false) }
    var showTaskForm by remember { mutableStateOf(false) }

    val primaryTabs = setOf(
        NavRoutes.DASHBOARD,
        NavRoutes.PROPERTIES,
        NavRoutes.FINANCIALS,
        NavRoutes.MORE
    )
    val isPrimaryTab = currentRoute in primaryTabs

    fun navigateTab(route: String) {
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(NavRoutes.DASHBOARD) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    fun navigateSubScreen(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(pendingNotificationRoute, uiState.isReady, uiState.isUnlocked) {
        val target = pendingNotificationRoute
        if (target != null && uiState.isReady && uiState.isUnlocked) {
            when (target) {
                NavRoutes.DASHBOARD, NavRoutes.PROPERTIES, NavRoutes.FINANCIALS, NavRoutes.MORE -> navigateTab(target)
                else -> navigateSubScreen(target)
            }
            onConsumeNotificationRoute()
        }
    }

    val isEn = LocalAppLanguage.current == "en"

    val topBarTitle = when {
        currentRoute == NavRoutes.DASHBOARD -> uiState.settings.officeName.ifBlank { "Aqar Plus" }
        currentRoute == NavRoutes.PROPERTIES -> tr("العقارات والوحدات", "Properties & Units")
        currentRoute == NavRoutes.FINANCIALS -> tr("السندات والمالية", "Receipts & Financials")
        currentRoute == NavRoutes.MORE -> tr("المزيد والإدارة", "More & Management")
        currentRoute == NavRoutes.TENANTS -> tr("المستأجرون والعقود", "Tenants & Leases")
        currentRoute == NavRoutes.SETTINGS -> tr("إعدادات التطبيق", "App Settings")
        currentRoute == NavRoutes.COMPANY_INFO -> tr("معلومات الشركة كاملة", "Company Profile")
        currentRoute == NavRoutes.EXPECTED_COLLECTIONS -> tr("المتوقع تحصيله", "Expected Collections")
        currentRoute == NavRoutes.CONTRACTS_ARCHIVE -> tr("الأرشيف والعقود", "Contracts Archive")
        currentRoute == NavRoutes.REPORTS -> tr("التقارير والتحليلات", "Reports & Analytics")
        currentRoute == NavRoutes.BACKUP -> tr("النسخ الاحتياطي والاستعادة", "Backup & Restore")
        currentRoute == NavRoutes.MARKETING || currentRoute.startsWith(NavRoutes.MARKETING) -> tr("التسويق والمهتمين", "Marketing & Leads")
        currentRoute == NavRoutes.CALENDAR_TASKS -> tr("التقويم والمهام", "Calendar & Tasks")
        currentRoute == NavRoutes.COMMUNICATION_TEMPLATES -> tr("قوالب التواصل", "Message Templates")
        currentRoute == NavRoutes.DRAFTS -> tr("المسودات غير المكتملة", "Saved Drafts")
        currentRoute == NavRoutes.USER_ACCOUNT -> tr("تسجيل مستخدم والحسابات", "Users & Accounts")
        currentRoute == NavRoutes.ABOUT_APP -> tr("حول التطبيق والدعم", "About & Support")
        currentRoute.startsWith("tenant_detail") -> tr("ملف المستأجر", "Tenant Profile")
        currentRoute.startsWith("unit_detail") -> tr("تفاصيل الوحدة", "Unit Details")
        else -> "Aqar Plus"
    }

    val topBarSubtitle = when (currentRoute) {
        NavRoutes.DASHBOARD -> if (uiState.settings.ownerName.isNotBlank()) {
            tr("مرحباً، ${uiState.settings.ownerName}", "Welcome, ${uiState.settings.ownerName}")
        } else {
            tr("لوحة التحكم التنفيذية", "Executive Dashboard")
        }
        NavRoutes.PROPERTIES -> if (isEn) {
            "${Formatters.formatCount(uiState.properties.size)} Properties • ${Formatters.formatCount(uiState.units.size)} Units"
        } else {
            "${uiState.properties.size} عقارات • ${uiState.units.size} وحدة"
        }
        NavRoutes.FINANCIALS -> tr("إدارة الإيرادات والصيانات", "Revenue & Maintenance Management")
        NavRoutes.MORE -> tr("الإعدادات، الأرشيف، التقارير والنسخ الاحتياطي", "Settings, Archive, Reports & Backup")
        else -> null
    }

    val todayStartForBadge = remember(uiState.payments, uiState.tasks) {
        NotificationPlanner.startOfDay(System.currentTimeMillis())
    }
    val dueSoonPaymentsCount = uiState.payments.count {
        it.statusEnum == PaymentStatus.PENDING &&
            NotificationPlanner.startOfDay(it.dueDateMillis) in todayStartForBadge..(todayStartForBadge + uiState.settings.rentReminderDaysBefore.coerceIn(1, 14) * 86_400_000L)
    }
    val dueTasksCount = uiState.tasks.count {
        !it.isCompleted && NotificationPlanner.startOfDay(it.dueDateMillis) <= todayStartForBadge + 7 * 86_400_000L
    }
    val pendingExpensesCount = uiState.expenses.count { it.statusEnum == ExpenseStatus.PENDING }
    val maintenanceUnitsCount = uiState.units.count { it.statusEnum == UnitStatus.MAINTENANCE }

    val drawerBadgeCount = uiState.metrics.overduePaymentsCount + uiState.metrics.vacantUnits
    val notificationsBadgeCount = uiState.metrics.overduePaymentsCount +
        dueSoonPaymentsCount +
        uiState.metrics.expiringSoonContractsCount +
        dueTasksCount +
        pendingExpensesCount +
        maintenanceUnitsCount +
        uiState.metrics.vacantUnits

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentRoute == NavRoutes.DASHBOARD,
        drawerContent = {
            DashboardAlertsDrawerSheet(
                uiState = uiState,
                onCloseDrawer = { scope.launch { drawerState.close() } },
                onMarkPaymentPaid = viewModel::markPaymentPaid,
                onOpenFinancials = { navigateTab(NavRoutes.FINANCIALS) },
                onAssignTenantToUnit = { unit ->
                    editingTenant = null
                    preselectedUnitIdForTenant = unit.id
                    showTenantForm = true
                },
                onOpenMarketing = { navigateSubScreen(NavRoutes.MARKETING) },
                onOpenProperties = { navigateTab(NavRoutes.PROPERTIES) },
                isOpen = !drawerState.isClosed
            )
        }
        ) {
            Scaffold(
                containerColor = colors.canvasBg,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    Box(
                        modifier = Modifier
                            .background(colors.surface)
                            .statusBarsPadding()
                    ) {
                        if (!isPrimaryTab) {
                            Surface(color = colors.surface) {
                                Column {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { navController.popBackStack() },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = tr("رجوع", "Back"),
                                                tint = colors.textPrimary
                                            )
                                        }
                                        Text(
                                            text = topBarTitle,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (currentRoute == NavRoutes.SETTINGS) {
                                            BadgedTopBarIconButton(
                                                icon = Icons.Rounded.CalendarMonth,
                                                contentDescription = tr("التقويم والمهام", "Calendar & Tasks"),
                                                badgeCount = uiState.tasks.count { !it.isCompleted },
                                                tint = colors.primaryAccent,
                                                badgeColor = colors.primary,
                                                testTag = "settings_calendar_tasks_button",
                                                onClick = { navigateSubScreen(NavRoutes.CALENDAR_TASKS) }
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = colors.border)
                                }
                            }
                    } else {
                        EmeraldTopBar(
                            title = topBarTitle,
                            subtitle = topBarSubtitle,
                            leadingAction = if (currentRoute == NavRoutes.DASHBOARD) {
                                {
                                    BadgedTopBarIconButton(
                                        icon = Icons.Rounded.Menu,
                                        contentDescription = tr("المتأخرات والشواغر", "Overdue & Vacant"),
                                        badgeCount = drawerBadgeCount,
                                        badgeColor = colors.tertiary,
                                        testTag = "dashboard_alerts_menu_button",
                                        onClick = { scope.launch { drawerState.open() } }
                                    )
                                }
                            } else null,
                            trailingActions = {
                                when (currentRoute) {
                                    NavRoutes.DASHBOARD -> {
                                        BadgedTopBarIconButton(
                                            icon = Icons.Rounded.Notifications,
                                            contentDescription = tr("الإشعارات", "Notifications"),
                                            badgeCount = notificationsBadgeCount,
                                            badgeColor = colors.error,
                                            testTag = "dashboard_notifications_button",
                                            onClick = { showNotificationsSheet = true }
                                        )
                                    }
                                    NavRoutes.PROPERTIES -> {
                                        BadgedTopBarIconButton(
                                            icon = Icons.Rounded.People,
                                            contentDescription = tr("المستأجرين", "Tenants"),
                                            badgeCount = uiState.metrics.activeTenantsCount,
                                            tint = colors.primaryAccent,
                                            badgeColor = colors.primary,
                                            testTag = "properties_tenants_button",
                                            onClick = { navigateSubScreen(NavRoutes.TENANTS) }
                                        )
                                    }
                                    NavRoutes.FINANCIALS -> {
                                        BadgedTopBarIconButton(
                                            icon = Icons.Rounded.Assessment,
                                            contentDescription = tr("التقارير", "Reports"),
                                            tint = colors.primaryAccent,
                                            testTag = "financials_reports_button",
                                            onClick = { navigateSubScreen(NavRoutes.REPORTS) }
                                        )
                                    }
                                    NavRoutes.MORE -> {
                                        BadgedTopBarIconButton(
                                            icon = Icons.Rounded.PersonAdd,
                                            contentDescription = tr("تسجيل مستخدم", "Register User"),
                                            badgeCount = uiState.userAccounts.size,
                                            tint = colors.primaryAccent,
                                            badgeColor = colors.primary,
                                            testTag = "more_register_user_button",
                                            onClick = { navigateSubScreen(NavRoutes.USER_ACCOUNT) }
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            },
            bottomBar = {
                if (isPrimaryTab) {
                    EmeraldBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = ::navigateTab,
                        onCenterFabClick = { showQuickAddSheet = true }
                    )
                }
            }
        ) { innerPadding ->
            val topPadding = innerPadding.calculateTopPadding()
            val bottomClearance = if (isPrimaryTab) innerPadding.calculateBottomPadding() else 0.dp
            val contentInsetsModifier = if (isPrimaryTab) {
                Modifier
                    .fillMaxSize()
                    .padding(top = topPadding)
                    .consumeWindowInsets(PaddingValues(top = topPadding))
                    .imePadding()
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .imePadding()
            }
            CompositionLocalProvider(LocalBottomBarClearance provides bottomClearance) {
                Box(
                    modifier = contentInsetsModifier,
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = NavRoutes.DASHBOARD,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                    composable(NavRoutes.DASHBOARD) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            DashboardScreen(
                                uiState = uiState,
                                onAddTenantClick = {
                                    editingTenant = null
                                    preselectedUnitIdForTenant = null
                                    showTenantForm = true
                                },
                                onAddPaymentClick = {
                                    preselectedTenantIdForPayment = null
                                    showPaymentForm = true
                                },
                                onAddMaintenanceClick = {
                                    preselectedUnitIdForExpense = null
                                    defaultExpenseCategory = ExpenseCategory.MAINTENANCE
                                    showExpenseForm = true
                                },
                                onAddTaskClick = {
                                    showTaskForm = true
                                },
                                onAddPropertyClick = {
                                    editingProperty = null
                                    showPropertyForm = true
                                },
                                onAddLeadClick = {
                                    navigateSubScreen(NavRoutes.marketing(2))
                                },
                                onOpenFinancials = { navigateTab(NavRoutes.FINANCIALS) },
                                onOpenProperties = { navigateTab(NavRoutes.PROPERTIES) },
                                onExportPdf = { viewModel.exportAndSharePdf(viaWhatsApp = false) },
                                onExportExcel = { viewModel.exportAndShareExcel(viaWhatsApp = false) },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.PROPERTIES) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            PropertiesScreen(
                                uiState = uiState,
                                onAddProperty = {
                                    editingProperty = null
                                    showPropertyForm = true
                                },
                                onEditProperty = { prop ->
                                    editingProperty = prop
                                    showPropertyForm = true
                                },
                                onDeleteProperty = viewModel::deleteProperty,
                                onAddUnit = { prop ->
                                    unitTargetPropertyId = prop.id
                                    editingUnit = null
                                    showUnitForm = true
                                },
                                onEditUnit = { unit ->
                                    unitTargetPropertyId = unit.propertyId
                                    editingUnit = unit
                                    showUnitForm = true
                                },
                                onDeleteUnit = viewModel::deleteUnit,
                                onAssignTenantToUnit = { unit ->
                                    editingTenant = null
                                    preselectedUnitIdForTenant = unit.id
                                    showTenantForm = true
                                },
                                onOpenUnitDetail = { unit ->
                                    navigateSubScreen(NavRoutes.unitDetail(unit.id))
                                },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.FINANCIALS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            FinancialsScreen(
                                uiState = uiState,
                                onAddPaymentClick = {
                                    preselectedTenantIdForPayment = null
                                    showPaymentForm = true
                                },
                                onAddExpenseClick = {
                                    preselectedUnitIdForExpense = null
                                    showExpenseForm = true
                                },
                                onMarkPaid = viewModel::markPaymentPaid,
                                onDeletePayment = viewModel::deletePayment,
                                onMarkExpensePaid = viewModel::markExpensePaid,
                                onDeleteExpense = viewModel::deleteExpense,
                                onExportPdf = { viaWa -> viewModel.exportAndSharePdf(viaWa) },
                                onExportExcel = { viaWa -> viewModel.exportAndShareExcel(viaWa) },
                                onExportSingleReceiptPdf = { payment, viaWa ->
                                    viewModel.exportSingleReceiptPdf(payment, viaWa)
                                },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.MORE) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            MoreScreen(
                                uiState = uiState,
                                onOpenSettings = { navigateSubScreen(NavRoutes.SETTINGS) },
                                onOpenCompanyInfo = { navigateSubScreen(NavRoutes.COMPANY_INFO) },
                                onOpenExpectedCollections = { navigateSubScreen(NavRoutes.EXPECTED_COLLECTIONS) },
                                onOpenTenants = { navigateSubScreen(NavRoutes.TENANTS) },
                                onOpenContractsArchive = { navigateSubScreen(NavRoutes.CONTRACTS_ARCHIVE) },
                                onOpenReports = { navigateSubScreen(NavRoutes.REPORTS) },
                                onOpenMarketing = { navigateSubScreen(NavRoutes.MARKETING) },
                                onOpenCommunicationTemplates = { navigateSubScreen(NavRoutes.COMMUNICATION_TEMPLATES) },
                                onOpenCalendarTasks = { navigateSubScreen(NavRoutes.CALENDAR_TASKS) },
                                onOpenBackup = { navigateSubScreen(NavRoutes.BACKUP) },
                                onOpenUserAccounts = { navigateSubScreen(NavRoutes.USER_ACCOUNT) },
                                onOpenAboutApp = { navigateSubScreen(NavRoutes.ABOUT_APP) },
                                onLockApp = viewModel::lockApp,
                                onOpenDrafts = { navigateSubScreen(NavRoutes.DRAFTS) },
                                onUpdateDashboardQuickShortcuts = viewModel::updateDashboardQuickShortcuts,
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.DRAFTS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            DraftsScreen(
                                drafts = uiState.activeDrafts,
                                onResumeDraft = { draft ->
                                    when (FormType.entries.find { it.name == draft.formType }) {
                                        FormType.EXPENSE -> {
                                            editingExpense = draft.targetRecordId?.let { id ->
                                                uiState.expenses.find { it.id == id }
                                            }
                                            resumingExpenseDraft = draft
                                            preselectedUnitIdForExpense = null
                                            showExpenseForm = true
                                        }
                                        FormType.PROPERTY -> {
                                            editingProperty = draft.targetRecordId?.let { id ->
                                                uiState.properties.find { it.id == id }
                                            }
                                            resumingPropertyDraft = draft
                                            showPropertyForm = true
                                        }
                                        else -> {}
                                    }
                                },
                                onDeleteDraft = { draft -> viewModel.deleteFormDraft(draft.id) },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.TENANTS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            TenantsScreen(
                                uiState = uiState,
                                onAddTenantClick = {
                                    editingTenant = null
                                    preselectedUnitIdForTenant = null
                                    showTenantForm = true
                                },
                                onOpenTenantDetail = { tenant ->
                                    navigateSubScreen(NavRoutes.tenantDetail(tenant.id))
                                },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(
                        route = NavRoutes.TENANT_DETAIL,
                        arguments = listOf(navArgument("tenantId") { type = NavType.LongType })
                    ) { backStack ->
                        val isEntryActive = backStackEntry?.let { it.id == backStack.id } ?: true
                        val tenantId = backStack.arguments?.getLong("tenantId") ?: -1L
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            TenantDetailScreen(
                                tenantId = tenantId,
                                uiState = uiState,
                                onCopyDocumentUri = viewModel::copyDocumentUri,
                                onUpdateTenant = { updated -> viewModel.saveTenant(updated, emptyList(), false) },
                                onEditTenant = { tenant ->
                                    editingTenant = tenant
                                    preselectedUnitIdForTenant = null
                                    showTenantForm = true
                                },
                                onRenewContract = viewModel::renewTenantContract,
                                onVacateUnitWithReason = viewModel::vacateTenantUnit,
                                onDeleteTenant = viewModel::deleteTenant,
                                onMarkPaymentPaid = viewModel::markPaymentPaid,
                                onExportSingleReceiptPdf = { payment, viaWa ->
                                    viewModel.exportSingleReceiptPdf(payment, viaWa)
                                },
                                onAddPaymentForTenant = { tenant ->
                                    preselectedTenantIdForPayment = tenant.id
                                    showPaymentForm = true
                                },
                                onBack = { navController.popBackStack() },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(
                        route = NavRoutes.UNIT_DETAIL,
                        arguments = listOf(navArgument("unitId") { type = NavType.LongType })
                    ) { backStack ->
                        val isEntryActive = backStackEntry?.let { it.id == backStack.id } ?: true
                        val unitId = backStack.arguments?.getLong("unitId") ?: -1L
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            UnitDetailScreen(
                                unitId = unitId,
                                uiState = uiState,
                                onEditUnit = { unit ->
                                    unitTargetPropertyId = unit.propertyId
                                    editingUnit = unit
                                    showUnitForm = true
                                },
                                onDeleteUnit = viewModel::deleteUnit,
                                onAssignTenantToUnit = { unit ->
                                    editingTenant = null
                                    preselectedUnitIdForTenant = unit.id
                                    showTenantForm = true
                                },
                                onOpenTenantDetail = { tenant ->
                                    navigateSubScreen(NavRoutes.tenantDetail(tenant.id))
                                },
                                onAddExpenseForUnit = { unit ->
                                    preselectedUnitIdForExpense = unit.id
                                    showExpenseForm = true
                                },
                                onMarkExpensePaid = viewModel::markExpensePaid,
                                onDeleteExpense = viewModel::deleteExpense,
                                onMarkPaymentPaid = viewModel::markPaymentPaid,
                                onExportSingleReceiptPdf = { payment, viaWa ->
                                    viewModel.exportSingleReceiptPdf(payment, viaWa)
                                },
                                onBack = { navController.popBackStack() },
                                onChangeUnitStatus = viewModel::updateUnitStatus,
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.SETTINGS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            SettingsScreen(
                                settings = uiState.settings,
                                onSavePreferences = viewModel::updateAppPreferences,
                                onSelectFont = viewModel::updateFontPreference,
                                onImportCustomFont = viewModel::importCustomFontUri,
                                onRemoveCustomFont = viewModel::removeCustomFont,
                                onUpdatePinSecurity = viewModel::updatePinSecurity,
                                onLockNow = viewModel::lockApp,
                                onLoadDemoData = viewModel::loadDemoData,
                                onClearAllData = viewModel::clearAllData,
                                onUpdateNotificationPrefs = { enabled, rent, contracts, tasks, maint, rentDays, contractDays, hour ->
                                    viewModel.updateNotificationPreferences(
                                        enabled, rent, contracts, tasks, maint, rentDays, contractDays, hour
                                    )
                                    if (enabled && !NotificationPermissionHelper.hasPostNotificationPermission(context)) {
                                        requestNotificationPermissionOrOpenSettings()
                                    }
                                },
                                onRequestNotificationPermission = ::requestNotificationPermissionOrOpenSettings,
                                onOpenSystemNotificationSettings = {
                                    context.startActivity(NotificationPermissionHelper.buildAppNotificationSettingsIntent(context))
                                },
                                onTestNotification = {
                                    if (!NotificationPermissionHelper.canDispatchSystemNotifications(context)) {
                                        requestNotificationPermissionOrOpenSettings()
                                    } else {
                                        viewModel.sendTestNotification()
                                    }
                                },
                                onSyncNotificationsNow = { viewModel.syncNotificationsNow(showFeedback = true) },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.COMPANY_INFO) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            CompanyInfoScreen(
                                settings = uiState.settings,
                                onSaveCompanyInfo = viewModel::updateCompanyInfo,
                                onSaveLeadRoutingSettings = viewModel::updateLeadRoutingSettings,
                                onSaveReceiptAndReportPrefs = viewModel::updateReceiptAndReportPreferences,
                                onUploadLogo = viewModel::uploadCompanyLogo,
                                onRemoveLogo = viewModel::removeCompanyLogo,
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.EXPECTED_COLLECTIONS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            ExpectedCollectionsScreen(
                                uiState = uiState,
                                onMarkPaid = viewModel::markPaymentPaid,
                                onAddPaymentClick = {
                                    preselectedTenantIdForPayment = null
                                    showPaymentForm = true
                                },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.CONTRACTS_ARCHIVE) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            ContractsArchiveScreen(
                                uiState = uiState,
                                onOpenTenantDetail = { tenant ->
                                    navigateSubScreen(NavRoutes.tenantDetail(tenant.id))
                                },
                                onRenewContract = viewModel::renewTenantContract,
                                onTerminateContract = viewModel::terminateContractWithPenalty,
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.REPORTS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            ReportsScreen(
                                uiState = uiState,
                                onExportPdf = { viaWa, viaEmail -> viewModel.exportAndSharePdf(viaWa, viaEmail) },
                                onExportContractsPdf = { viaWa, viaEmail -> viewModel.exportContractsSummaryPdf(viaWa, viaEmail) },
                                onExportExcel = { viaWa -> viewModel.exportAndShareExcel(viaWa) },
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.BACKUP) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            BackupScreen(
                                uiState = uiState,
                                onExportBackupToUri = viewModel::exportBackupToUri,
                                onShareBackupToGoogleDrive = viewModel::shareBackupToGoogleDrive,
                                onRestoreBackupFromUri = viewModel::restoreBackupFromUri,
                                msToDoCoordinator = viewModel.msToDoCoordinator,
                                isRouteActive = isEntryActive,
                                pendingLegacyRestore = pendingLegacyRestore,
                                onConfirmLegacyRestore = viewModel::confirmPendingLegacyRestore,
                                onCancelLegacyRestore = viewModel::cancelPendingLegacyRestore
                            )
                        }
                    }

                    composable(
                        route = NavRoutes.MARKETING_TAB_ROUTE,
                        arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
                    ) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        val initialTab = entry.arguments?.getInt("tab") ?: 0
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            MarketingScreen(
                                uiState = uiState,
                                onCopyDocumentUri = viewModel::copyDocumentUri,
                                onSaveOffer = viewModel::saveMarketingOffer,
                                onDeleteOffer = viewModel::deleteMarketingOffer,
                                onConvertLeadToTenant = { tenant, drafts ->
                                    viewModel.saveTenant(tenant, drafts, true)
                                    navigateSubScreen(NavRoutes.TENANTS)
                                },
                                onOpenCompanyInfo = { navigateSubScreen(NavRoutes.COMPANY_INFO) },
                                onSaveLead = viewModel::saveMarketingLead,
                                onUpdateLeadStatus = viewModel::updateMarketingLeadStatus,
                                onDeleteLead = viewModel::deleteMarketingLead,
                                onApproveLead = viewModel::approveLeadAndConvertToTenant,
                                onOpenTenantDetail = { tenantId ->
                                    navigateSubScreen(NavRoutes.tenantDetail(tenantId))
                                },
                                onOpenUnitDetail = { unitId ->
                                    navigateSubScreen(NavRoutes.unitDetail(unitId))
                                },
                                onCopyOrderedMediaUris = viewModel::copyOrderedMediaUris,
                                initialTab = initialTab,
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.CALENDAR_TASKS) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            CalendarTasksScreen(
                                uiState = uiState,
                                onSaveTask = viewModel::saveTask,
                                onToggleTask = viewModel::toggleTaskCompleted,
                                onDeleteTask = viewModel::deleteTask,
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.COMMUNICATION_TEMPLATES) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            CommunicationTemplatesScreen(
                                uiState = uiState,
                                onSaveTemplate = viewModel::saveCommunicationTemplate,
                                onDeleteTemplate = viewModel::deleteCommunicationTemplate,
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.USER_ACCOUNT) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            UserAccountScreen(
                                uiState = uiState,
                                onSaveUserAccount = viewModel::saveUserAccount,
                                onSwitchActiveUser = viewModel::switchActiveUser,
                                onDeleteUserAccount = viewModel::deleteUserAccount,
                                isRouteActive = isEntryActive
                            )
                        }
                    }

                    composable(NavRoutes.ABOUT_APP) { entry ->
                        val isEntryActive = backStackEntry?.let { it.id == entry.id } ?: true
                        CompositionLocalProvider(LocalRouteActive provides isEntryActive) {
                            AboutSupportScreen(
                                uiState = uiState,
                                onOpenUserAccounts = { navigateSubScreen(NavRoutes.USER_ACCOUNT) },
                                onDeleteAllConfirmed = viewModel::deleteAllDataAndAccounts,
                                onLogout = viewModel::logout,
                                isRouteActive = isEntryActive
                            )
                        }
                    }
                }
            }
            }
        }
    }

    if (showNotificationsSheet) {
        NotificationsSheet(
            uiState = uiState,
            onDismiss = { showNotificationsSheet = false },
            onOpenFinancials = { navigateTab(NavRoutes.FINANCIALS) },
            onOpenArchive = { navigateSubScreen(NavRoutes.CONTRACTS_ARCHIVE) },
            onOpenProperties = { navigateTab(NavRoutes.PROPERTIES) },
            onOpenTasks = { navigateSubScreen(NavRoutes.CALENDAR_TASKS) },
            onOpenSettings = { navigateSubScreen(NavRoutes.SETTINGS) },
            onRequestNotificationPermission = ::requestNotificationPermissionOrOpenSettings,
            onOpenSystemNotificationSettings = {
                context.startActivity(NotificationPermissionHelper.buildAppNotificationSettingsIntent(context))
            },
            onSyncNow = { viewModel.syncNotificationsNow(showFeedback = true) },
            onTestNotification = {
                if (!NotificationPermissionHelper.canDispatchSystemNotifications(context)) {
                    requestNotificationPermissionOrOpenSettings()
                } else {
                    viewModel.sendTestNotification()
                }
            },
            onMarkNotificationRead = viewModel::markNotificationRead,
            onMarkAllRead = viewModel::markAllNotificationsRead,
            onDismissLog = viewModel::dismissNotificationLog
        )
    }

    if (showQuickAddSheet) {
        QuickAddActionSheet(
            onDismiss = { showQuickAddSheet = false },
            onAddProperty = {
                editingProperty = null
                showPropertyForm = true
            },
            onAddTenant = {
                editingTenant = null
                preselectedUnitIdForTenant = null
                showTenantForm = true
            },
            onAddPayment = {
                preselectedTenantIdForPayment = null
                showPaymentForm = true
            },
            onAddExpense = {
                preselectedUnitIdForExpense = null
                defaultExpenseCategory = ExpenseCategory.MAINTENANCE
                showExpenseForm = true
            },
            onAddTask = {
                showTaskForm = true
            }
        )
    }

    if (showPropertyForm) {
        val targetProperty = editingProperty ?: resumingPropertyDraft?.targetRecordId?.let { tid ->
            uiState.properties.find { it.id == tid }
        }
        val existingPropUnitsCount = targetProperty?.let { prop ->
            uiState.units.count { it.propertyId == prop.id }
        } ?: 0
        PropertyFormSheet(
            existing = targetProperty,
            existingUnitsCount = existingPropUnitsCount,
            initialDraft = resumingPropertyDraft,
            onAutoSaveDraft = viewModel::upsertFormDraft,
            onApproveWithDraft = { draftId, draftUuid, prop, autoGenerateUnits, defaultRent, defaultBasis ->
                viewModel.approvePropertyDraft(
                    draftId = draftId,
                    draftUuid = draftUuid,
                    property = prop,
                    autoGenerateUnits = autoGenerateUnits,
                    defaultRentAmount = defaultRent,
                    defaultRentBasis = defaultBasis
                )
                showPropertyForm = false
                resumingPropertyDraft = null
                editingProperty = null
            },
            onCopyImageUri = viewModel::copyDocumentUri,
            onDismiss = {
                showPropertyForm = false
                resumingPropertyDraft = null
                editingProperty = null
            },
            onSave = { prop ->
                viewModel.saveProperty(prop)
                showPropertyForm = false
                resumingPropertyDraft = null
                editingProperty = null
            },
            onSaveWithConfig = { prop, autoGenerateUnits, defaultRent, defaultBasis ->
                viewModel.saveProperty(
                    property = prop,
                    autoGenerateUnits = autoGenerateUnits,
                    defaultRentAmount = defaultRent,
                    defaultRentBasis = defaultBasis
                )
                showPropertyForm = false
                resumingPropertyDraft = null
                editingProperty = null
            }
        )
    }

    if (showUnitForm && unitTargetPropertyId != null) {
        val targetPropertyUnits = uiState.units.filter { it.propertyId == unitTargetPropertyId }
        UnitFormSheet(
            propertyId = unitTargetPropertyId!!,
            existing = editingUnit,
            existingUnitsInProperty = targetPropertyUnits,
            onDismiss = { showUnitForm = false },
            onSave = { unit ->
                viewModel.saveUnit(unit) { saved ->
                    if (saved) showUnitForm = false
                }
            }
        )
    }

    if (showTenantForm) {
        val existingCustom = editingTenant?.let { t ->
            uiState.customSchedules.filter { it.tenantId == t.id }
        } ?: emptyList()

        TenantFormSheet(
            existing = editingTenant,
            preselectedUnitId = preselectedUnitIdForTenant,
            existingCustomItems = existingCustom,
            properties = uiState.properties,
            units = uiState.units,
            onCopyDocumentUri = viewModel::copyDocumentUri,
            onDismiss = { showTenantForm = false },
            onSave = { tenant, customDrafts, generateInitial ->
                viewModel.saveTenant(tenant, customDrafts, generateInitial)
                showTenantForm = false
            }
        )
    }

    if (showPaymentForm) {
        PaymentFormSheet(
            tenants = uiState.tenants,
            units = uiState.units,
            properties = uiState.properties,
            preselectedTenantId = preselectedTenantIdForPayment,
            onDismiss = {
                showPaymentForm = false
                preselectedTenantIdForPayment = null
            },
            onSave = { payment ->
                viewModel.savePayment(payment)
                showPaymentForm = false
                preselectedTenantIdForPayment = null
            }
        )
    }

    if (showExpenseForm) {
        val targetExpense = editingExpense ?: resumingExpenseDraft?.targetRecordId?.let { tid ->
            uiState.expenses.find { it.id == tid }
        }
        ExpenseFormSheet(
            existing = targetExpense,
            preselectedUnitId = preselectedUnitIdForExpense,
            defaultCategory = defaultExpenseCategory,
            properties = uiState.properties,
            units = uiState.units,
            initialDraft = resumingExpenseDraft,
            onAutoSaveDraft = viewModel::upsertFormDraft,
            onApproveWithDraft = { draftId, draftUuid, expense ->
                viewModel.approveExpenseDraft(
                    draftId = draftId,
                    draftUuid = draftUuid,
                    expense = expense
                )
                showExpenseForm = false
                preselectedUnitIdForExpense = null
                resumingExpenseDraft = null
                editingExpense = null
            },
            onDismiss = {
                showExpenseForm = false
                preselectedUnitIdForExpense = null
                resumingExpenseDraft = null
                editingExpense = null
            },
            onSave = { expense ->
                viewModel.saveExpense(expense)
                showExpenseForm = false
                preselectedUnitIdForExpense = null
                resumingExpenseDraft = null
                editingExpense = null
            }
        )
    }

    if (showTaskForm) {
        TaskFormSheet(
            onDismiss = { showTaskForm = false },
            onSave = { task ->
                viewModel.saveTask(task)
                showTaskForm = false
            }
        )
    }

    exportedFileSheet?.let { info ->
        ExportedFileActionSheet(
            fileInfo = info,
            onDismiss = viewModel::dismissExportedFileSheet,
            onOpenFile = { viewModel.openExportedFile(info) },
            onSaveToDownloads = {
                viewModel.saveExportedFileToDownloads(info) { needSaf ->
                    launchSaveAsPicker(needSaf)
                }
            },
            onSaveAsPicker = { launchSaveAsPicker(info) },
            onShareFile = { viewModel.shareExportedFile(info) },
            onShareWhatsApp = { viewModel.shareExportedFileWhatsApp(info) },
            onShareEmail = { viewModel.shareExportedFileEmail(info) }
        )
    }
}
