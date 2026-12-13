package com.example

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.FormDraftEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.MoneyHalala
import com.example.forms.FormType
import com.example.localization.tr
import com.example.notifications.NotificationDeepLinkRequest
import com.example.notifications.NotificationDeepLinkResolver
import com.example.notifications.NotificationIntentExtras
import com.example.notifications.NotificationPermissionHelper
import com.example.security.AppSessionGuard
import com.example.ui.DatabaseRecoveryViewModel
import com.example.ui.DatabaseStartupState
import com.example.ui.ExportedFileInfo
import com.example.ui.MainViewModel
import com.example.ui.ThemeAppearanceState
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
import com.example.ui.components.SecondaryScreenTopBar
import com.example.utils.ReportExporter
import com.example.ui.screens.AboutSupportScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.CalendarTasksScreen
import com.example.ui.screens.CommunicationTemplatesScreen
import com.example.ui.screens.CompanyInfoScreen
import com.example.ui.screens.ContractsArchiveScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DatabaseRecoveryScreen
import com.example.ui.screens.DraftsScreen
import com.example.ui.screens.ExpectedCollectionsScreen
import com.example.ui.screens.ExpenseFormSheet
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.MarketingScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PaymentConfirmationSheet
import com.example.ui.screens.PaymentFormSheet
import com.example.ui.screens.PropertiesScreen
import com.example.ui.screens.PropertyDetailScreen
import com.example.ui.screens.PropertyFormSheet
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TaskFormSheet
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.TenantFormScreen
import com.example.ui.screens.TenantsScreen
import com.example.ui.screens.UnitDetailScreen
import com.example.ui.screens.UnitFormSheet
import com.example.ui.screens.UserAccountScreen
import com.example.ui.screens.LaunchSplashScreen
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeProvider
import com.example.utils.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingNotificationRequest by mutableStateOf<NotificationDeepLinkRequest?>(null)
    private var pendingNotificationEventId by mutableStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            applyNotificationIntent(intent)
        }
        setContent {
            EmeraldEstateRoot(
                pendingNotificationRequest = pendingNotificationRequest,
                pendingNotificationEventId = pendingNotificationEventId,
                minimumSplashMs = 0L,
                onConsumeNotificationRoute = {
                    pendingNotificationRequest = null
                }
            )
        }
    }

    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        AppSessionGuard.markExternalFlowStarting()
        try {
            @Suppress("DEPRECATION")
            super.startActivityForResult(intent, requestCode, options)
        } catch (t: Throwable) {
            AppSessionGuard.cancelPendingExternalFlow()
            throw t
        }
    }

    override fun startIntentSenderForResult(
        intent: IntentSender,
        requestCode: Int,
        fillInIntent: Intent?,
        flagsMask: Int,
        flagsValues: Int,
        extraFlags: Int,
        options: Bundle?
    ) {
        AppSessionGuard.markExternalFlowStarting()
        try {
            @Suppress("DEPRECATION")
            super.startIntentSenderForResult(intent, requestCode, fillInIntent, flagsMask, flagsValues, extraFlags, options)
        } catch (t: Throwable) {
            AppSessionGuard.cancelPendingExternalFlow()
            throw t
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyNotificationIntent(intent)
    }

    private fun applyNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val dataUri = intent.data
        val navRoute = intent.getStringExtra(NotificationIntentExtras.EXTRA_NAV_ROUTE)
        val dedupKey = intent.getStringExtra(NotificationIntentExtras.EXTRA_DEDUP_KEY)
            ?: dataUri?.getQueryParameter("dedupKey")
        val category = intent.getStringExtra(NotificationIntentExtras.EXTRA_CATEGORY)
        val targetEntityId = intent.getOptionalLongExtra(NotificationIntentExtras.EXTRA_TARGET_ENTITY_ID)
            ?: dataUri?.getQueryParameter("targetEntityId")?.toLongOrNull()?.takeIf { it > 0L }
        val tenantId = intent.getOptionalLongExtra(NotificationIntentExtras.EXTRA_TENANT_ID)
            ?: dataUri?.getQueryParameter("tenantId")?.toLongOrNull()?.takeIf { it > 0L }
        val installmentId = intent.getOptionalLongExtra(NotificationIntentExtras.EXTRA_INSTALLMENT_ID)
            ?: dataUri?.getQueryParameter("installmentId")?.toLongOrNull()?.takeIf { it > 0L }
        val paymentId = intent.getOptionalLongExtra(NotificationIntentExtras.EXTRA_PAYMENT_ID)
            ?: dataUri?.getQueryParameter("paymentId")?.toLongOrNull()?.takeIf { it > 0L }

        val hasDeepLinkPayload = !navRoute.isNullOrBlank() ||
            tenantId != null ||
            paymentId != null ||
            installmentId != null ||
            targetEntityId != null

        if (hasDeepLinkPayload) {
            pendingNotificationRequest = NotificationDeepLinkRequest(
                navRoute = navRoute,
                dedupKey = dedupKey,
                category = category,
                targetEntityId = targetEntityId,
                tenantId = tenantId,
                installmentId = installmentId,
                paymentId = paymentId
            )
            pendingNotificationEventId += 1L
        }
    }

    private fun Intent.getOptionalLongExtra(key: String): Long? {
        val extras = extras ?: return null
        if (!extras.containsKey(key)) return null
        val raw = extras.get(key)
        return when (raw) {
            is Number -> raw.toLong().takeIf { it > 0L }
            is String -> raw.toLongOrNull()?.takeIf { it > 0L }
            else -> null
        }
    }
}

@Composable
fun EmeraldEstateRoot(
    viewModel: MainViewModel? = null,
    pendingNotificationRoute: String? = null,
    pendingNotificationDedupKey: String? = null,
    pendingNotificationRequest: NotificationDeepLinkRequest? = null,
    pendingNotificationEventId: Long = 0L,
    minimumSplashMs: Long = 1150L,
    onConsumeNotificationRoute: () -> Unit = {}
) {
    if (viewModel != null) {
        EmeraldEstateThemedApp(
            viewModel = viewModel,
            pendingNotificationRoute = pendingNotificationRoute,
            pendingNotificationDedupKey = pendingNotificationDedupKey,
            pendingNotificationRequest = pendingNotificationRequest,
            pendingNotificationEventId = pendingNotificationEventId,
            minimumSplashMs = minimumSplashMs,
            onConsumeNotificationRoute = onConsumeNotificationRoute
        )
        return
    }

    val app = LocalContext.current.applicationContext as? Application
    val androidVmFactory = remember(app) {
        app?.let { ViewModelProvider.AndroidViewModelFactory(it) }
    }
    val recoveryViewModel: DatabaseRecoveryViewModel = viewModel(factory = androidVmFactory)
    val startupState by recoveryViewModel.startupState.collectAsStateWithLifecycle()

    when (val currentState = startupState) {
        is DatabaseStartupState.Ready -> {
            val mainViewModel: MainViewModel = viewModel(factory = androidVmFactory)
            EmeraldEstateThemedApp(
                viewModel = mainViewModel,
                pendingNotificationRoute = pendingNotificationRoute,
                pendingNotificationDedupKey = pendingNotificationDedupKey,
                pendingNotificationRequest = pendingNotificationRequest,
                pendingNotificationEventId = pendingNotificationEventId,
                minimumSplashMs = minimumSplashMs,
                onConsumeNotificationRoute = onConsumeNotificationRoute
            )
        }
        is DatabaseStartupState.Checking -> {
            val appearance by recoveryViewModel.themeAppearanceState.collectAsStateWithLifecycle()
            ReadOnlyThemeWrapper(appearance = appearance) {
                LaunchSplashScreen(isDark = AppColors.current.isDark)
            }
        }
        is DatabaseStartupState.Failed -> {
            val appearance by recoveryViewModel.themeAppearanceState.collectAsStateWithLifecycle()
            ReadOnlyThemeWrapper(appearance = appearance) {
                DatabaseRecoveryScreen(
                    recoveryViewModel = recoveryViewModel,
                    failureState = currentState
                )
            }
        }
    }
}

@Composable
private fun ReadOnlyThemeWrapper(
    appearance: ThemeAppearanceState,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val themePreset = AppThemePreset.fromKey(appearance.themeKey)
    val themeMode = if (!appearance.isLoaded) {
        if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
    } else {
        ThemeMode.fromKey(appearance.themeMode)
    }
    ThemeProvider(
        themeMode = themeMode,
        useDynamicColor = appearance.useDynamicColor,
        themePreset = themePreset,
        languageCode = appearance.languageCode,
        appFontKey = appearance.appFontKey,
        customFontPath = appearance.customFontPath,
        fontScale = appearance.fontScale,
        content = content
    )
}

@Composable
private fun EmeraldEstateThemedApp(
    viewModel: MainViewModel,
    pendingNotificationRoute: String? = null,
    pendingNotificationDedupKey: String? = null,
    pendingNotificationRequest: NotificationDeepLinkRequest? = null,
    pendingNotificationEventId: Long = 0L,
    minimumSplashMs: Long = 1150L,
    onConsumeNotificationRoute: () -> Unit = {}
) {
    val appearance by viewModel.themeAppearanceState.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val themePreset = AppThemePreset.fromKey(appearance.themeKey)
    val themeMode = if (!appearance.isLoaded) {
        if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
    } else {
        ThemeMode.fromKey(appearance.themeMode)
    }
    val onThemeModeChange = remember(viewModel) { { mode: ThemeMode -> viewModel.updateThemeMode(mode.name) } }
    val onDynamicColorChange = remember(viewModel) { { enabled: Boolean -> viewModel.updateUseDynamicColor(enabled) } }
    val onPresetChange = remember(viewModel) { { preset: AppThemePreset -> viewModel.updateTheme(preset.name) } }

    ThemeProvider(
        themeMode = themeMode,
        useDynamicColor = appearance.useDynamicColor,
        themePreset = themePreset,
        languageCode = appearance.languageCode,
        appFontKey = appearance.appFontKey,
        customFontPath = appearance.customFontPath,
        fontScale = appearance.fontScale,
        onThemeModeChange = onThemeModeChange,
        onDynamicColorChange = onDynamicColorChange,
        onPresetChange = onPresetChange
    ) {
        EmeraldEstateApp(
            viewModel = viewModel,
            pendingNotificationRoute = pendingNotificationRoute,
            pendingNotificationDedupKey = pendingNotificationDedupKey,
            pendingNotificationRequest = pendingNotificationRequest,
            pendingNotificationEventId = pendingNotificationEventId,
            minimumSplashMs = minimumSplashMs,
            onConsumeNotificationRoute = onConsumeNotificationRoute
        )
    }
}

@Composable
private fun EmeraldEstateApp(
    viewModel: MainViewModel,
    pendingNotificationRoute: String? = null,
    pendingNotificationDedupKey: String? = null,
    pendingNotificationRequest: NotificationDeepLinkRequest? = null,
    pendingNotificationEventId: Long = 0L,
    minimumSplashMs: Long = 1150L,
    onConsumeNotificationRoute: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val exportedFileSheet by viewModel.exportedFileSheet.collectAsStateWithLifecycle()
    val pendingLegacyRestore by viewModel.pendingLegacyBackupRestore.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageOptimizationStats.collectAsStateWithLifecycle()
    val backupSizeEstimate by viewModel.backupSizeEstimate.collectAsStateWithLifecycle()
    val pendingEncryptedRestorePrompt by viewModel.pendingEncryptedRestorePrompt.collectAsStateWithLifecycle()
    val backupProgress by viewModel.backupProgress.collectAsStateWithLifecycle()
    val backupErrorMessage by viewModel.backupErrorMessage.collectAsStateWithLifecycle()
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
            AppSessionGuard.markExternalFlowStarting()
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
    val savePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExporter.MIME_PNG)
    ) { destUri ->
        val info = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && info != null) {
            viewModel.saveExportedFileToUri(info, destUri)
        }
    }
    val saveJpegLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExporter.MIME_JPEG)
    ) { destUri ->
        val info = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && info != null) {
            viewModel.saveExportedFileToUri(info, destUri)
        }
    }

    fun launchSaveAsPicker(info: ExportedFileInfo) {
        pendingSaveFile = info
        when (info.mimeType) {
            ReportExporter.MIME_XLSX -> saveXlsxLauncher.launch(info.file.name)
            ReportExporter.MIME_PNG -> savePngLauncher.launch(info.file.name)
            ReportExporter.MIME_JPEG -> saveJpegLauncher.launch(info.file.name)
            else -> savePdfLauncher.launch(info.file.name)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var splashMinimumElapsed by remember(minimumSplashMs) {
        mutableStateOf(minimumSplashMs <= 0L)
    }
    LaunchedEffect(minimumSplashMs) {
        if (minimumSplashMs > 0L) {
            delay(minimumSplashMs)
            splashMinimumElapsed = true
        }
    }

    if (!uiState.isReady || !splashMinimumElapsed) {
        LaunchSplashScreen(isDark = colors.isDark)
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
            onCompleteOnboarding = viewModel::completeOnboarding,
            securityLoadError = uiState.securityLoadError,
            securityLoadErrorMessage = uiState.securityLoadErrorMessage,
            pinCredentialState = uiState.pinCredentialState,
            pinLockoutRemainingMillis = uiState.pinLockoutRemainingMillis,
            onRetrySecurityLoad = viewModel::retrySecurityLoad
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NavRoutes.DASHBOARD
    val activeEntryId = backStackEntry?.id
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var drawerWidthPx by remember { mutableIntStateOf(0) }
    val isDrawerVisuallyActive by remember {
        derivedStateOf {
            val off = drawerState.currentOffset
            !off.isNaN() && (
                drawerState.isOpen ||
                    drawerState.targetValue == DrawerValue.Open ||
                    drawerState.isAnimationRunning ||
                    (drawerWidthPx > 0 && kotlin.math.abs(off) < drawerWidthPx - 0.5f)
                )
        }
    }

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
    var isSavingPayment by remember { mutableStateOf(false) }
    var paymentFormErrorEvent by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var pendingPaymentsForConfirmation by remember { mutableStateOf<List<PaymentEntity>>(emptyList()) }
    var confirmPaymentErrorEvent by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var preselectedUnitIdForExpense by remember { mutableStateOf<Long?>(null) }
    var defaultExpenseCategory by remember { mutableStateOf(ExpenseCategory.MAINTENANCE) }
    var resumingExpenseDraft by remember { mutableStateOf<FormDraftEntity?>(null) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var showExpenseForm by remember { mutableStateOf(false) }
    var showTaskForm by remember { mutableStateOf(false) }

    var dashboardResetTick by remember { mutableIntStateOf(0) }
    var propertiesResetTick by remember { mutableIntStateOf(0) }
    var financialsResetTick by remember { mutableIntStateOf(0) }
    var moreResetTick by remember { mutableIntStateOf(0) }

    var lastNavRouteAttempt by remember { mutableStateOf<String?>(null) }
    var lastNavTimestampMs by remember { mutableLongStateOf(0L) }
    var lastPopEntryId by remember { mutableStateOf<String?>(null) }
    var lastPopTimestampMs by remember { mutableLongStateOf(0L) }

    val primaryTabs = remember {
        setOf(
            NavRoutes.DASHBOARD,
            NavRoutes.PROPERTIES,
            NavRoutes.FINANCIALS,
            NavRoutes.MORE
        )
    }
    val isPrimaryTab = currentRoute in primaryTabs

    var drawerCloseJob by remember { mutableStateOf<Job?>(null) }
    var pendingDrawerActionJob by remember { mutableStateOf<Job?>(null) }

    fun closeDrawerOnly() {
        if (pendingDrawerActionJob?.isActive == true) return
        if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open || drawerState.isAnimationRunning) {
            drawerCloseJob?.cancel()
            drawerCloseJob = scope.launch { drawerState.close() }
        }
    }

    fun toggleDrawerFromButton() {
        pendingDrawerActionJob?.cancel()
        pendingDrawerActionJob = null
        drawerCloseJob?.cancel()
        drawerCloseJob = scope.launch {
            if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open) {
                drawerState.close()
            } else {
                drawerState.open()
            }
        }
    }

    fun closeDrawerAndRun(action: () -> Unit) {
        drawerCloseJob?.cancel()
        pendingDrawerActionJob?.cancel()
        if (drawerState.isClosed && !isDrawerVisuallyActive) {
            action()
            return
        }
        pendingDrawerActionJob = scope.launch {
            try {
                if (!drawerState.isClosed || drawerState.targetValue != DrawerValue.Closed) {
                    drawerState.close()
                }
                snapshotFlow { drawerState.isClosed && !isDrawerVisuallyActive }
                    .first { it }
                action()
            } finally {
                pendingDrawerActionJob = null
            }
        }
    }

    fun resolveConcreteRoute(entry: NavBackStackEntry?): String? {
        val pattern = entry?.destination?.route ?: return null
        val args = entry.arguments
        return when (pattern) {
            NavRoutes.PROPERTY_DETAIL ->
                args?.getLong("propertyId", -1L)?.takeIf { it >= 0L }?.let { NavRoutes.propertyDetail(it) } ?: pattern
            NavRoutes.UNIT_DETAIL ->
                args?.getLong("unitId", -1L)?.takeIf { it >= 0L }?.let { NavRoutes.unitDetail(it) } ?: pattern
            NavRoutes.TENANT_DETAIL ->
                args?.getLong("tenantId", -1L)?.takeIf { it >= 0L }?.let { NavRoutes.tenantDetail(it) } ?: pattern
            NavRoutes.MARKETING_TAB_ROUTE ->
                NavRoutes.marketing(args?.getInt("tab", 0) ?: 0)
            else -> pattern
        }
    }

    var isBottomBarCompact by remember { mutableStateOf(false) }
    var bottomBarScrollAccumulator by remember { mutableFloatStateOf(0f) }

    fun navigateTab(route: String) {
        closeDrawerOnly()
        showQuickAddSheet = false
        showNotificationsSheet = false
        isBottomBarCompact = false
        bottomBarScrollAccumulator = 0f
        val activeRoute = navController.currentBackStackEntry?.destination?.route ?: currentRoute
        if (activeRoute != route) {
            val now = SystemClock.elapsedRealtime()
            if (lastNavRouteAttempt == route && (now - lastNavTimestampMs) < 250L) return
            lastNavRouteAttempt = route
            lastNavTimestampMs = now
            navController.navigate(route) {
                popUpTo(NavRoutes.DASHBOARD) {
                    inclusive = (route == NavRoutes.DASHBOARD)
                    saveState = false
                }
                launchSingleTop = true
                restoreState = false
            }
        } else {
            when (route) {
                NavRoutes.DASHBOARD -> dashboardResetTick++
                NavRoutes.PROPERTIES -> propertiesResetTick++
                NavRoutes.FINANCIALS -> financialsResetTick++
                NavRoutes.MORE -> moreResetTick++
            }
        }
    }

    fun navigateSubScreen(route: String) {
        closeDrawerOnly()
        showQuickAddSheet = false
        showNotificationsSheet = false
        val currentEntry = navController.currentBackStackEntry
        if (resolveConcreteRoute(currentEntry) == route) return
        val now = SystemClock.elapsedRealtime()
        if (lastNavRouteAttempt == route && (now - lastNavTimestampMs) < 350L) return
        lastNavRouteAttempt = route
        lastNavTimestampMs = now
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    fun safePopBackStack() {
        val currentEntry = navController.currentBackStackEntry ?: return
        if (navController.previousBackStackEntry == null) return
        if (!currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val now = SystemClock.elapsedRealtime()
        if (lastPopEntryId == currentEntry.id && (now - lastPopTimestampMs) < 350L) return
        lastPopEntryId = currentEntry.id
        lastPopTimestampMs = now
        navController.popBackStack()
    }

    LaunchedEffect(pendingPaymentsForConfirmation) {
        if (pendingPaymentsForConfirmation.isEmpty()) {
            confirmPaymentErrorEvent = null
        }
    }

    val isEn = LocalAppLanguage.current == "en"

    val effectiveNotificationRequest = pendingNotificationRequest ?: pendingNotificationRoute?.let { legacyRoute ->
        NotificationDeepLinkRequest(
            navRoute = legacyRoute,
            dedupKey = pendingNotificationDedupKey
        )
    }

    LaunchedEffect(
        pendingNotificationEventId,
        effectiveNotificationRequest,
        uiState.isReady,
        uiState.isUnlocked
    ) {
        val request = effectiveNotificationRequest
        if (request != null && uiState.isReady && uiState.isUnlocked) {
            snapshotFlow { navController.currentBackStackEntry != null }.first { it }
            request.dedupKey?.let { viewModel.markNotificationReadByDedupKey(it) }
            val resolved = NotificationDeepLinkResolver.resolve(
                request = request,
                tenants = uiState.tenants,
                payments = uiState.payments,
                scheduledInstallments = uiState.scheduledInstallments,
                units = uiState.units
            )
            when (resolved.route) {
                NavRoutes.DASHBOARD, NavRoutes.PROPERTIES, NavRoutes.FINANCIALS, NavRoutes.MORE -> navigateTab(resolved.route)
                else -> navigateSubScreen(resolved.route)
            }
            if (resolved.redirectedFromDeletedEntity) {
                val msg = if (resolved.route == NavRoutes.CONTRACTS_ARCHIVE) {
                    if (isEn) "Tenant record was deleted — opened historical contracts archive."
                    else "تم حذف سجل المستأجر — تم فتح أرشيف العقود التاريخي."
                } else {
                    if (isEn) "Record was deleted — opened historical financial ledger."
                    else "تم حذف السجل المرتبط — تم عرض السجل المالي التاريخي."
                }
                snackbarHostState.showSnackbar(msg)
            }
            onConsumeNotificationRoute()
        }
    }

    val notificationsBadgeCount = uiState.metrics.notificationsBadgeCount
    val drawerBadgeCount = uiState.metrics.overduePaymentsCount + uiState.metrics.vacantUnits

    val anyModalOverlayOpen = showQuickAddSheet ||
        showNotificationsSheet ||
        showPropertyForm ||
        showUnitForm ||
        showTenantForm ||
        showPaymentForm ||
        pendingPaymentsForConfirmation.isNotEmpty() ||
        showExpenseForm ||
        showTaskForm ||
        exportedFileSheet != null ||
        backupProgress.isActive

    LaunchedEffect(anyModalOverlayOpen) {
        if (anyModalOverlayOpen && (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open || drawerState.isAnimationRunning)) {
            pendingDrawerActionJob?.cancel()
            pendingDrawerActionJob = null
            drawerCloseJob?.cancel()
            drawerState.close()
        }
    }

    fun isEntryActiveFor(entry: NavBackStackEntry): Boolean =
        (activeEntryId == null || entry.id == activeEntryId) &&
            !anyModalOverlayOpen &&
            !isDrawerVisuallyActive

    val stableOnNavigateTab = remember(navController) { { route: String -> navigateTab(route) } }
    val stableOnOpenQuickAdd = remember { { showQuickAddSheet = true } }
    val stableOnCloseDrawer = remember { { closeDrawerOnly() } }
    val stableDrawerMarkPayment = remember {
        { payment: PaymentEntity ->
            closeDrawerAndRun { pendingPaymentsForConfirmation = listOf(payment) }
        }
    }
    val stableDrawerOpenFinancials = remember(navController) {
        { closeDrawerAndRun { navigateTab(NavRoutes.FINANCIALS) } }
    }
    val stableDrawerAssignTenant = remember {
        { unit: UnitEntity ->
            closeDrawerAndRun {
                editingTenant = null
                preselectedUnitIdForTenant = unit.id
                showTenantForm = true
            }
        }
    }
    val stableDrawerOpenMarketing = remember(navController) {
        { closeDrawerAndRun { navigateSubScreen(NavRoutes.MARKETING) } }
    }
    val stableDrawerOpenProperties = remember(navController) {
        { closeDrawerAndRun { navigateTab(NavRoutes.PROPERTIES) } }
    }

    LaunchedEffect(currentRoute) {
        isBottomBarCompact = false
        bottomBarScrollAccumulator = 0f
    }

    val bottomBarScrollConnection = remember(isPrimaryTab) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!isPrimaryTab) return Offset.Zero
                val dy = consumed.y
                if (dy < -0.5f) {
                    if (bottomBarScrollAccumulator > 0f) bottomBarScrollAccumulator = 0f
                    bottomBarScrollAccumulator += dy
                    if (bottomBarScrollAccumulator <= -24f && !isBottomBarCompact) {
                        isBottomBarCompact = true
                        bottomBarScrollAccumulator = 0f
                    }
                } else if (dy > 0.5f) {
                    if (bottomBarScrollAccumulator < 0f) bottomBarScrollAccumulator = 0f
                    bottomBarScrollAccumulator += dy
                    if (bottomBarScrollAccumulator >= 24f && isBottomBarCompact) {
                        isBottomBarCompact = false
                        bottomBarScrollAccumulator = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !anyModalOverlayOpen && isDrawerVisuallyActive,
        drawerContent = {
            DashboardAlertsDrawerSheet(
                uiState = uiState,
                onCloseDrawer = stableOnCloseDrawer,
                onMarkPaymentPaid = stableDrawerMarkPayment,
                onOpenFinancials = stableDrawerOpenFinancials,
                onAssignTenantToUnit = stableDrawerAssignTenant,
                onOpenMarketing = stableDrawerOpenMarketing,
                onOpenProperties = stableDrawerOpenProperties,
                isOpen = drawerState.isOpen,
                isVisuallyActive = isDrawerVisuallyActive,
                onDrawerWidthMeasured = { measuredWidth ->
                    if (measuredWidth > 0 && measuredWidth != drawerWidthPx) {
                        drawerWidthPx = measuredWidth
                    }
                }
            )
        }
    ) {
        Scaffold(
            containerColor = colors.canvasBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (isPrimaryTab) {
                    EmeraldBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = stableOnNavigateTab,
                        onCenterFabClick = stableOnOpenQuickAdd,
                        compact = isBottomBarCompact
                    )
                }
            }
        ) { innerPadding ->
            val bottomClearance = if (isPrimaryTab) innerPadding.calculateBottomPadding() else 0.dp
            CompositionLocalProvider(LocalBottomBarClearance provides bottomClearance) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(bottomBarScrollConnection)
                        .imePadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = NavRoutes.DASHBOARD,
                        enterTransition = { fadeIn(animationSpec = tween(140)) },
                        exitTransition = { fadeOut(animationSpec = tween(100)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(140)) },
                        popExitTransition = { fadeOut(animationSpec = tween(100)) },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        composable(NavRoutes.DASHBOARD) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.surface)
                                            .statusBarsPadding()
                                    ) {
                                        EmeraldTopBar(
                                            title = uiState.settings.officeName.ifBlank { "Aqar Plus" },
                                            subtitle = if (uiState.settings.ownerName.isNotBlank()) {
                                                tr("مرحباً، ${uiState.settings.ownerName}", "Welcome, ${uiState.settings.ownerName}")
                                            } else {
                                                tr("لوحة التحكم التنفيذية", "Executive Dashboard")
                                            },
                                            leadingAction = {
                                                BadgedTopBarIconButton(
                                                    icon = Icons.Rounded.Menu,
                                                    contentDescription = tr("المتأخرات والشواغر", "Overdue & Vacant"),
                                                    badgeCount = drawerBadgeCount,
                                                    badgeColor = colors.tertiary,
                                                    testTag = "dashboard_alerts_menu_button",
                                                    onClick = {
                                                        if (!anyModalOverlayOpen) {
                                                            toggleDrawerFromButton()
                                                        }
                                                    }
                                                )
                                            },
                                            trailingActions = {
                                                BadgedTopBarIconButton(
                                                    icon = Icons.Rounded.Notifications,
                                                    contentDescription = tr("الإشعارات", "Notifications"),
                                                    badgeCount = notificationsBadgeCount,
                                                    badgeColor = colors.error,
                                                    testTag = "dashboard_notifications_button",
                                                    onClick = { showNotificationsSheet = true }
                                                )
                                            }
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                            onAssignTenantToUnit = { unit ->
                                                editingTenant = null
                                                preselectedUnitIdForTenant = unit.id
                                                showTenantForm = true
                                            },
                                            onAddPaymentForTenant = { tenant ->
                                                preselectedTenantIdForPayment = tenant.id
                                                showPaymentForm = true
                                            },
                                            onAddExpenseForUnit = { unit ->
                                                preselectedUnitIdForExpense = unit.id
                                                defaultExpenseCategory = ExpenseCategory.MAINTENANCE
                                                showExpenseForm = true
                                            },
                                            onOpenUnitDetail = { unit ->
                                                navigateSubScreen(NavRoutes.unitDetail(unit.id))
                                            },
                                            isRouteActive = entryActive,
                                            resetTick = dashboardResetTick
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.PROPERTIES) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.surface)
                                            .statusBarsPadding()
                                    ) {
                                        EmeraldTopBar(
                                            title = tr("العقارات والوحدات", "Properties & Units"),
                                            subtitle = if (isEn) {
                                                "${Formatters.formatCount(uiState.properties.size)} Properties • ${Formatters.formatCount(uiState.units.size)} Units"
                                            } else {
                                                "${uiState.properties.size} عقارات • ${uiState.units.size} وحدة"
                                            },
                                            trailingActions = {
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
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                            onOpenTenantDetail = { tenant ->
                                                navigateSubScreen(NavRoutes.tenantDetail(tenant.id))
                                            },
                                            onOpenPropertyDetail = { prop ->
                                                navigateSubScreen(NavRoutes.propertyDetail(prop.id))
                                            },
                                            isRouteActive = entryActive,
                                            resetTick = propertiesResetTick
                                        )
                                    }
                                }
                            }
                        }

                        composable(
                            route = NavRoutes.PROPERTY_DETAIL,
                            arguments = listOf(navArgument("propertyId") { type = NavType.LongType })
                        ) { backStack ->
                            val entryActive = isEntryActiveFor(backStack)
                            val propertyId = backStack.arguments?.getLong("propertyId") ?: -1L
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    PropertyDetailScreen(
                                        propertyId = propertyId,
                                        uiState = uiState,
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
                                        onOpenUnitDetail = { unit ->
                                            navigateSubScreen(NavRoutes.unitDetail(unit.id))
                                        },
                                        onAssignTenantToUnit = { unit ->
                                            editingTenant = null
                                            preselectedUnitIdForTenant = unit.id
                                            showTenantForm = true
                                        },
                                        onOpenTenantDetail = { tenant ->
                                            navigateSubScreen(NavRoutes.tenantDetail(tenant.id))
                                        },
                                        onAddPaymentForTenant = { tenant ->
                                            preselectedTenantIdForPayment = tenant.id
                                            showPaymentForm = true
                                        },
                                        onAddExpenseForUnit = { unit ->
                                            preselectedUnitIdForExpense = unit.id
                                            showExpenseForm = true
                                        },
                                        onBack = ::safePopBackStack,
                                        isRouteActive = entryActive
                                    )
                                }
                            }
                        }

                        composable(NavRoutes.FINANCIALS) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.surface)
                                            .statusBarsPadding()
                                    ) {
                                        EmeraldTopBar(
                                            title = tr("السندات والمالية", "Receipts & Financials"),
                                            subtitle = tr("إدارة الإيرادات والصيانات", "Revenue & Maintenance Management"),
                                            trailingActions = {
                                                BadgedTopBarIconButton(
                                                    icon = Icons.Rounded.Assessment,
                                                    contentDescription = tr("التقارير", "Reports"),
                                                    tint = colors.primaryAccent,
                                                    testTag = "financials_reports_button",
                                                    onClick = { navigateSubScreen(NavRoutes.REPORTS) }
                                                )
                                            }
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                            onMarkPaid = { payment -> pendingPaymentsForConfirmation = listOf(payment) },
                                            onMarkExpensePaid = viewModel::markExpensePaid,
                                            onDeleteExpense = viewModel::deleteExpense,
                                            onExportPdf = { viaWa -> viewModel.exportComprehensivePdf(viaWhatsApp = viaWa) },
                                            onExportExcel = { viaWa -> viewModel.exportComprehensiveExcel(viaWhatsApp = viaWa) },
                                            onExportSingleReceiptPdf = { payment, viaWa ->
                                                viewModel.exportSingleReceiptPdf(payment, viaWa)
                                            },
                                            onBatchPay = { selectedList ->
                                                if (selectedList.isNotEmpty()) {
                                                    pendingPaymentsForConfirmation = selectedList
                                                }
                                            },
                                            isRouteActive = entryActive,
                                            resetTick = financialsResetTick,
                                            onExportSingleReceiptPdfWithOptions = { payment, viaWa, tpl, docLang ->
                                                viewModel.exportSingleReceiptPdf(payment, viaWa, tpl, docLang)
                                            },
                                            onExportSingleReceiptImage = { payment, viaWa, tpl, docLang ->
                                                viewModel.exportSingleReceiptImage(payment, viaWa, tpl, docLang)
                                            },
                                            onRevertPayment = { payment, reason, onComplete ->
                                                viewModel.revertPayment(payment, reason, onComplete)
                                            },
                                            onAllocateUnallocatedCollection = { txId, instId ->
                                                viewModel.allocateUnallocatedCollectionToInstallment(txId, instId)
                                            },
                                            onCancelUnpaidClaim = { payment, reason, onComplete ->
                                                viewModel.cancelUnpaidClaim(payment, reason, onComplete)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.MORE) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.surface)
                                            .statusBarsPadding()
                                    ) {
                                        EmeraldTopBar(
                                            title = tr("المزيد والإدارة", "More & Management"),
                                            subtitle = tr("الإعدادات، الأرشيف، التقارير والنسخ الاحتياطي", "Settings, Archive, Reports & Backup"),
                                            trailingActions = {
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
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                            isRouteActive = entryActive,
                                            resetTick = moreResetTick
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.DRAFTS) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("المسودات غير المكتملة", "Saved Drafts"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                            isRouteActive = entryActive
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.TENANTS) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("المستأجرون والعقود", "Tenants & Leases"),
                                        onBack = ::safePopBackStack,
                                        trailingActions = {
                                            BadgedTopBarIconButton(
                                                icon = Icons.Rounded.PersonAdd,
                                                contentDescription = tr("إضافة مستأجر", "Add Tenant"),
                                                tint = colors.primaryAccent,
                                                testTag = "add_tenant_button",
                                                onClick = {
                                                    editingTenant = null
                                                    preselectedUnitIdForTenant = null
                                                    showTenantForm = true
                                                }
                                            )
                                        }
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                            onOpenContractsArchive = { navigateSubScreen(NavRoutes.CONTRACTS_ARCHIVE) },
                                            isRouteActive = entryActive
                                        )
                                    }
                                }
                            }
                        }

                        composable(
                            route = NavRoutes.TENANT_DETAIL,
                            arguments = listOf(navArgument("tenantId") { type = NavType.LongType })
                        ) { backStack ->
                            val entryActive = isEntryActiveFor(backStack)
                            val tenantId = backStack.arguments?.getLong("tenantId") ?: -1L
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    TenantDetailScreen(
                                        tenantId = tenantId,
                                        uiState = uiState,
                                        onCopyDocumentUri = viewModel::copyDocumentUri,
                                        onAppendTenantDocuments = viewModel::appendTenantDocuments,
                                        onCopyDocumentUrisOrdered = viewModel::copyDocumentUrisOrdered,
                                        onUpdateTenant = { updated -> viewModel.saveTenant(updated, emptyList(), false) },
                                        onEditTenant = { tenant ->
                                            editingTenant = tenant
                                            preselectedUnitIdForTenant = null
                                            showTenantForm = true
                                        },
                                        onRenewContract = viewModel::renewTenantContract,
                                        onVacateUnitWithReason = viewModel::vacateTenantUnit,
                                        onDeleteTenant = viewModel::deleteTenant,
                                        onMarkPaymentPaid = { payment -> pendingPaymentsForConfirmation = listOf(payment) },
                                        onBatchPayPayments = { selectedList ->
                                            if (selectedList.isNotEmpty()) {
                                                pendingPaymentsForConfirmation = selectedList
                                            }
                                        },
                                        onExportSingleReceiptPdf = { payment, viaWa ->
                                            viewModel.exportSingleReceiptPdf(payment, viaWa)
                                        },
                                        onAddPaymentForTenant = { tenant ->
                                            preselectedTenantIdForPayment = tenant.id
                                            showPaymentForm = true
                                        },
                                        onBack = ::safePopBackStack,
                                        isRouteActive = entryActive,
                                        onAddResponsiblePerson = viewModel::addResponsiblePersonForTenant,
                                        onDeletePersonRole = viewModel::deletePersonUnitRole,
                                        onSaveLegalAction = viewModel::saveLegalAction,
                                        onAddLegalActionEvent = viewModel::addLegalActionEvent,
                                        onDeleteLegalAction = viewModel::deleteLegalAction,
                                        onDeleteLegalActionEvent = viewModel::deleteLegalActionEvent,
                                        onExportTenantLegalPdf = { tenant, viaWa, viaEmail ->
                                            viewModel.exportLegalActionsPdf(tenantId = tenant.id, viaWhatsApp = viaWa, viaEmail = viaEmail)
                                        },
                                        onOpenContactExportTemplates = {
                                            navigateSubScreen(NavRoutes.COMMUNICATION_TEMPLATES)
                                        },
                                        onDeleteTenantWithResult = viewModel::deleteTenantWithResult,
                                        onRevertPayment = { payment, reason, onComplete ->
                                            viewModel.revertPayment(payment, reason, onComplete)
                                        }
                                    )
                                }
                            }
                        }

                        composable(
                            route = NavRoutes.UNIT_DETAIL,
                            arguments = listOf(navArgument("unitId") { type = NavType.LongType })
                        ) { backStack ->
                            val entryActive = isEntryActiveFor(backStack)
                            val unitId = backStack.arguments?.getLong("unitId") ?: -1L
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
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
                                        onMarkPaymentPaid = { payment -> pendingPaymentsForConfirmation = listOf(payment) },
                                        onExportSingleReceiptPdf = { payment, viaWa ->
                                            viewModel.exportSingleReceiptPdf(payment, viaWa)
                                        },
                                        onBack = ::safePopBackStack,
                                        onChangeUnitStatus = viewModel::updateUnitStatus,
                                        isRouteActive = entryActive,
                                        onRevertPayment = { payment, reason, onComplete ->
                                            viewModel.revertPayment(payment, reason, onComplete)
                                        }
                                    )
                                }
                            }
                        }

                        composable(NavRoutes.SETTINGS) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("إعدادات التطبيق", "App Settings"),
                                        onBack = ::safePopBackStack,
                                        trailingActions = {
                                            val openTasksBadge = remember(uiState.tasks) { uiState.tasks.count { !it.isCompleted } }
                                            BadgedTopBarIconButton(
                                                icon = Icons.Rounded.CalendarMonth,
                                                contentDescription = tr("التقويم والمهام", "Calendar & Tasks"),
                                                badgeCount = openTasksBadge,
                                                tint = colors.primaryAccent,
                                                badgeColor = colors.primary,
                                                testTag = "settings_calendar_tasks_button",
                                                onClick = { navigateSubScreen(NavRoutes.CALENDAR_TASKS) }
                                            )
                                        }
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        SettingsScreen(
                                            settings = uiState.settings,
                                            onSavePreferences = viewModel::updateAppPreferences,
                                            onSelectFont = viewModel::updateFontPreference,
                                            onFontScaleChange = viewModel::updateFontScale,
                                            onImportCustomFont = viewModel::importCustomFontUri,
                                            onRemoveCustomFont = viewModel::removeCustomFont,
                                            onEnablePin = { newPin -> viewModel.enablePinSecurity(newPin) },
                                            onChangePin = { currentPin, newPin ->
                                                viewModel.changePinSecurity(currentPin, newPin)
                                            },
                                            onDisablePin = { currentPin -> viewModel.disablePinSecurity(currentPin) },
                                            pinSecurityError = uiState.pinOperationError,
                                            pinLockoutRemainingMillis = uiState.pinLockoutRemainingMillis,
                                            onClearPinSecurityError = viewModel::clearPinOperationError,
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
                                            isRouteActive = entryActive,
                                            onSaveFullReceiptCustomization = viewModel::saveFullReceiptCustomization,
                                            onRestoreDefaultReceiptSettings = viewModel::restoreDefaultReceiptSettings,
                                            onSaveReceiptAndReportPrefs = viewModel::updateReceiptAndReportPreferences,
                                            storageStats = storageStats,
                                            onRefreshStorageStats = { viewModel.refreshStorageOptimizationStats(includeOrphanScan = true) },
                                            onOptimizeExistingFiles = viewModel::optimizeExistingFilesNow,
                                            onCleanOrphanFiles = viewModel::cleanOrphanFiles,
                                            onClearCaches = viewModel::clearNonCriticalCachesNow,
                                            onUpdateStorageOptimizationPrefs = viewModel::updateStorageOptimizationPrefs
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.COMPANY_INFO) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("معلومات الشركة كاملة", "Company Profile"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        CompanyInfoScreen(
                                            settings = uiState.settings,
                                            onSaveCompanyInfo = viewModel::updateCompanyInfo,
                                            onSaveLeadRoutingSettings = viewModel::updateLeadRoutingSettings,
                                            onSaveReceiptAndReportPrefs = viewModel::updateReceiptAndReportPreferences,
                                            onUploadLogo = viewModel::uploadCompanyLogo,
                                            onRemoveLogo = viewModel::removeCompanyLogo,
                                            isRouteActive = entryActive,
                                            onSaveFullReceiptCustomization = viewModel::saveFullReceiptCustomization,
                                            onRestoreDefaultReceiptSettings = viewModel::restoreDefaultReceiptSettings
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.EXPECTED_COLLECTIONS) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("المتوقع تحصيله", "Expected Collections"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        ExpectedCollectionsScreen(
                                            uiState = uiState,
                                            onMarkPaid = { payment -> pendingPaymentsForConfirmation = listOf(payment) },
                                            onAddPaymentClick = {
                                                preselectedTenantIdForPayment = null
                                                showPaymentForm = true
                                            },
                                            isRouteActive = entryActive,
                                            onRevertPayment = { payment, reason, onComplete ->
                                                viewModel.revertPayment(payment, reason, onComplete)
                                            },
                                            onExportSingleReceiptPdf = { payment, viaWa ->
                                                viewModel.exportSingleReceiptPdf(payment, viaWa)
                                            },
                                            onExportSingleReceiptPdfWithOptions = { payment, viaWa, tpl, docLang ->
                                                viewModel.exportSingleReceiptPdf(payment, viaWa, tpl, docLang)
                                            },
                                            onExportSingleReceiptImage = { payment, viaWa, tpl, docLang ->
                                                viewModel.exportSingleReceiptImage(payment, viaWa, tpl, docLang)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.CONTRACTS_ARCHIVE) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("الأرشيف والعقود", "Contracts Archive"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        ContractsArchiveScreen(
                                            uiState = uiState,
                                            onOpenTenantDetail = { tenant ->
                                                navigateSubScreen(NavRoutes.tenantDetail(tenant.id))
                                            },
                                            onRenewContract = viewModel::renewTenantContract,
                                            onTerminateContract = viewModel::terminateContractWithPenalty,
                                            isRouteActive = entryActive,
                                            onTerminateContractWithReason = viewModel::terminateContractWithPenalty
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.REPORTS) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    ReportsScreen(
                                        uiState = uiState,
                                        onExportPdf = { viaWa, viaEmail -> viewModel.exportComprehensivePdf(viaWhatsApp = viaWa, viaEmail = viaEmail) },
                                        onExportContractsPdf = { viaWa, viaEmail -> viewModel.exportContractsSummaryPdf(viaWa, viaEmail) },
                                        onExportExcel = { viaWa -> viewModel.exportComprehensiveExcel(viaWhatsApp = viaWa) },
                                        isRouteActive = entryActive,
                                        onExportLegalPdf = { viaWa, viaEmail ->
                                            viewModel.exportLegalActionsPdf(tenantId = null, viaWhatsApp = viaWa, viaEmail = viaEmail)
                                        },
                                        onExportComprehensivePdf = { filter, docLang, viaWa, viaEmail ->
                                            viewModel.exportComprehensivePdf(filter, docLang, viaWa, viaEmail)
                                        },
                                        onExportComprehensiveExcel = { filter, docLang, viaWa ->
                                            viewModel.exportComprehensiveExcel(filter, docLang, viaWa)
                                        },
                                        onOpenPropertyDetail = { propId ->
                                            navigateSubScreen(NavRoutes.propertyDetail(propId))
                                        },
                                        onBack = ::safePopBackStack
                                    )
                                }
                            }
                        }

                        composable(NavRoutes.BACKUP) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("النسخ الاحتياطي والاستعادة", "Backup & Restore"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        BackupScreen(
                                            uiState = uiState,
                                            onExportBackupToUri = viewModel::exportBackupToUri,
                                            onShareBackupToGoogleDrive = viewModel::shareBackupToGoogleDrive,
                                            onRestoreBackupFromUri = viewModel::restoreBackupFromUri,
                                            msToDoCoordinator = viewModel.msToDoCoordinator,
                                            isRouteActive = entryActive,
                                            pendingLegacyRestore = pendingLegacyRestore,
                                            onConfirmLegacyRestore = viewModel::confirmPendingLegacyRestore,
                                            onCancelLegacyRestore = viewModel::cancelPendingLegacyRestore,
                                            backupSizeEstimate = backupSizeEstimate,
                                            onRefreshBackupEstimate = viewModel::refreshBackupSizeEstimate,
                                            onExportBackupWithPassphrase = { uri, pass -> viewModel.exportBackupToUri(uri, pass) },
                                            onShareBackupWithPassphrase = { pass -> viewModel.shareBackupToGoogleDrive(pass) },
                                            pendingEncryptedRestorePrompt = pendingEncryptedRestorePrompt,
                                            onSubmitEncryptedRestorePassphrase = viewModel::submitPendingEncryptedRestorePassphrase,
                                            onCancelEncryptedRestore = viewModel::cancelPendingEncryptedRestore,
                                            backupProgress = backupProgress,
                                            backupErrorMessage = backupErrorMessage,
                                            onDismissBackupError = viewModel::dismissBackupError
                                        )
                                    }
                                }
                            }
                        }

                        composable(
                            route = NavRoutes.MARKETING_TAB_ROUTE,
                            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
                        ) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            val initialTab = entry.arguments?.getInt("tab") ?: 0
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("التسويق والمهتمين", "Marketing & Leads"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                            onApproveLead = { lead, unitId, startMs, endMs, rentOverride, cycle, brok, sec, early, note, onResult ->
                                                viewModel.approveLeadAndConvertToTenant(
                                                    lead = lead,
                                                    targetUnitId = unitId,
                                                    leaseStartMillis = startMs,
                                                    leaseEndMillis = endMs,
                                                    rentAmountOverride = rentOverride,
                                                    paymentCycle = cycle,
                                                    brokerageFee = brok,
                                                    securityDeposit = sec,
                                                    earlyCancellationFee = early,
                                                    approvalNote = note,
                                                    onResult = onResult
                                                )
                                            },
                                            onApproveLeadWithFirstDue = { lead, unitId, startMs, endMs, rentOverride, cycle, brok, sec, early, note, firstDue, onResult ->
                                                viewModel.approveLeadAndConvertToTenant(
                                                    lead = lead,
                                                    targetUnitId = unitId,
                                                    leaseStartMillis = startMs,
                                                    leaseEndMillis = endMs,
                                                    rentAmountOverride = rentOverride,
                                                    paymentCycle = cycle,
                                                    brokerageFee = brok,
                                                    securityDeposit = sec,
                                                    earlyCancellationFee = early,
                                                    approvalNote = note,
                                                    firstDueDateMillis = firstDue,
                                                    onResult = onResult
                                                )
                                            },
                                            onOpenTenantDetail = { tenantId ->
                                                navigateSubScreen(NavRoutes.tenantDetail(tenantId))
                                            },
                                            onOpenUnitDetail = { unitId ->
                                                navigateSubScreen(NavRoutes.unitDetail(unitId))
                                            },
                                            onCopyOrderedMediaUris = viewModel::copyOrderedMediaUris,
                                            initialTab = initialTab,
                                            isRouteActive = entryActive
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.CALENDAR_TASKS) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("التقويم والمهام", "Calendar & Tasks"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        CalendarTasksScreen(
                                            uiState = uiState,
                                            onSaveTask = viewModel::saveTask,
                                            onToggleTask = viewModel::toggleTaskCompleted,
                                            onDeleteTask = viewModel::deleteTask,
                                            isRouteActive = entryActive
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.COMMUNICATION_TEMPLATES) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("النماذج وقوالب التواصل", "Templates"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        CommunicationTemplatesScreen(
                                            uiState = uiState,
                                            onSaveTemplate = viewModel::saveCommunicationTemplate,
                                            onDeleteTemplate = viewModel::deleteCommunicationTemplate,
                                            isRouteActive = entryActive,
                                            onSaveContactExportTemplate = viewModel::saveContactExportTemplate,
                                            onSetDefaultContactExportTemplate = viewModel::setDefaultContactExportTemplate,
                                            onDuplicateContactExportTemplate = viewModel::duplicateContactExportTemplate,
                                            onDeleteContactExportTemplate = viewModel::deleteContactExportTemplate
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.USER_ACCOUNT) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("تسجيل مستخدم والحسابات", "Users & Accounts"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        UserAccountScreen(
                                            uiState = uiState,
                                            onSaveUserAccount = viewModel::saveUserAccount,
                                            onSwitchActiveUser = viewModel::switchActiveUser,
                                            onDeleteUserAccount = viewModel::deleteUserAccount,
                                            isRouteActive = entryActive
                                        )
                                    }
                                }
                            }
                        }

                        composable(NavRoutes.ABOUT_APP) { entry ->
                            val entryActive = isEntryActiveFor(entry)
                            CompositionLocalProvider(LocalRouteActive provides entryActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                ) {
                                    SecondaryScreenTopBar(
                                        title = tr("حول التطبيق والدعم", "About & Support"),
                                        onBack = ::safePopBackStack
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        AboutSupportScreen(
                                            uiState = uiState,
                                            onOpenUserAccounts = { navigateSubScreen(NavRoutes.USER_ACCOUNT) },
                                            onDeleteAllConfirmed = viewModel::deleteAllDataAndAccounts,
                                            onLogout = viewModel::logout,
                                            isRouteActive = entryActive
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

    BackHandler(enabled = isDrawerVisuallyActive) {
        pendingDrawerActionJob?.cancel()
        pendingDrawerActionJob = null
        drawerCloseJob?.cancel()
        drawerCloseJob = scope.launch { drawerState.close() }
    }

    if (showNotificationsSheet) {
        val notificationLogs by viewModel.notificationLogsState.collectAsStateWithLifecycle()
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
            onDismissLog = viewModel::dismissNotificationLog,
            notificationLogs = notificationLogs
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
        val targetProperty = uiState.properties.find { it.id == unitTargetPropertyId }
        val targetPropertyUnits = uiState.units.filter { it.propertyId == unitTargetPropertyId }
        UnitFormSheet(
            propertyId = unitTargetPropertyId!!,
            existing = editingUnit,
            existingUnitsInProperty = targetPropertyUnits,
            property = targetProperty,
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
        val existingRoles = editingTenant?.let { t ->
            uiState.personUnitRoles.filter { it.tenantId == t.id }
        } ?: emptyList()

        TenantFormScreen(
            existing = editingTenant,
            preselectedUnitId = preselectedUnitIdForTenant,
            existingCustomItems = existingCustom,
            properties = uiState.properties,
            units = uiState.units,
            onCopyDocumentUri = viewModel::copyDocumentUri,
            onCopyDocumentUrisOrdered = viewModel::copyDocumentUrisOrdered,
            onDismiss = {
                showTenantForm = false
                editingTenant = null
                preselectedUnitIdForTenant = null
            },
            onSave = { tenant, customDrafts, generateInitial ->
                viewModel.saveTenant(
                    tenant = tenant,
                    customItems = customDrafts,
                    generateInitialPayments = generateInitial,
                    onSaved = { ok ->
                        if (ok) {
                            showTenantForm = false
                            editingTenant = null
                            preselectedUnitIdForTenant = null
                        }
                    }
                )
            },
            onSaveWithFirstDue = { tenant, customDrafts, generateInitial, firstDue ->
                viewModel.saveTenant(
                    tenant = tenant,
                    customItems = customDrafts,
                    generateInitialPayments = generateInitial,
                    firstDueDateMillis = firstDue,
                    onSaved = { ok ->
                        if (ok) {
                            showTenantForm = false
                            editingTenant = null
                            preselectedUnitIdForTenant = null
                        }
                    }
                )
            },
            existingResponsiblePersons = existingRoles,
            companyTaxRatePercent = uiState.settings.taxRatePercent,
            currencySymbol = uiState.settings.currencySymbol,
            onSaveFull = { tenant, customDrafts, generateInitial, firstDue, responsibleDrafts ->
                viewModel.saveTenant(
                    tenant = tenant,
                    customItems = customDrafts,
                    generateInitialPayments = generateInitial,
                    firstDueDateMillis = firstDue,
                    responsiblePersons = responsibleDrafts,
                    syncResponsiblePersons = true,
                    onSaved = { ok ->
                        if (ok) {
                            showTenantForm = false
                            editingTenant = null
                            preselectedUnitIdForTenant = null
                        }
                    }
                )
            }
        )
    }

    if (showPaymentForm) {
        PaymentFormSheet(
            tenants = uiState.tenants,
            units = uiState.units,
            properties = uiState.properties,
            preselectedTenantId = preselectedTenantIdForPayment,
            isSaving = isSavingPayment,
            saveErrorEvent = paymentFormErrorEvent,
            hasScheduleForSelectedTenant = { tid ->
                uiState.scheduledInstallments.any { inst ->
                    inst.tenantId == tid &&
                        com.example.domain.payments.PaymentBondClassifier.isContractScheduleInstallment(inst) &&
                        inst.approvalState == com.example.domain.payments.InstallmentApprovalState.CONFIRMED.name
                }
            },
            onDismiss = {
                if (!isSavingPayment) {
                    showPaymentForm = false
                    preselectedTenantIdForPayment = null
                    paymentFormErrorEvent = null
                }
            },
            onSave = { payment ->
                if (isSavingPayment) return@PaymentFormSheet
                isSavingPayment = true
                paymentFormErrorEvent = null
                viewModel.savePayment(
                    payment = payment,
                    onCompleted = {
                        isSavingPayment = false
                        showPaymentForm = false
                        preselectedTenantIdForPayment = null
                        paymentFormErrorEvent = null
                    },
                    onError = { errMsg ->
                        isSavingPayment = false
                        paymentFormErrorEvent = System.currentTimeMillis() to errMsg
                    }
                )
            }
        )
    }

    if (pendingPaymentsForConfirmation.isNotEmpty()) {
        val firstPending = pendingPaymentsForConfirmation.firstOrNull()
        val pendingIds = pendingPaymentsForConfirmation.map { it.id }.toSet()
        val targetTenant = firstPending?.tenantId?.let { tid -> uiState.tenants.find { it.id == tid } }
        val targetTenantPhone = targetTenant?.primaryPhone.orEmpty()
        val targetProperty = firstPending?.propertyId?.let { pid -> uiState.properties.find { it.id == pid } }
        val targetUnit = firstPending?.unitId?.let { uid -> uiState.units.find { it.id == uid } }
        val targetLinkedUnits = (pendingPaymentsForConfirmation.mapNotNull { it.unitId } +
            targetTenant?.allUnitIds.orEmpty())
            .distinct()
            .mapNotNull { uid -> uiState.units.find { it.id == uid } }
        val targetSeqInfo = firstPending?.let { uiState.paymentSequenceResolution.sequenceForPayment(it.id) }
        val targetLinkedInstallment = firstPending?.installmentId?.let { iid ->
            uiState.scheduledInstallments.find { it.id == iid }
        }
        val resolvedRemainingByPaymentId = pendingPaymentsForConfirmation.associate { p ->
            p.id to uiState.resolvedClaimAmount(p)
        }
        val targetRemainingBalance = firstPending?.installmentId?.let { iid ->
            val ib = uiState.balanceResolution?.installmentBalanceFor(iid)
            if (ib != null) {
                val selectedForInst = pendingPaymentsForConfirmation
                    .filter { it.installmentId == iid }
                    .sumOf { resolvedRemainingByPaymentId[it.id] ?: uiState.resolvedClaimAmount(it) }
                (MoneyHalala.toDisplayDouble(ib.remainingHalalas) - selectedForInst).coerceAtLeast(0.0)
            } else {
                uiState.payments
                    .filter {
                        it.installmentId == iid &&
                            uiState.isCollectibleOpenClaim(it) &&
                            it.id !in pendingIds
                    }
                    .sumOf { uiState.resolvedClaimAmount(it) }
            }
        } ?: 0.0
        val activeEmployee = uiState.userAccounts
            .firstOrNull { it.isCurrent }
            ?.fullName
            ?.trim()
            .orEmpty()
            .ifBlank { uiState.settings.ownerName.trim() }

        PaymentConfirmationSheet(
            payments = pendingPaymentsForConfirmation,
            currency = uiState.settings.currencySymbol,
            settings = uiState.settings,
            tenantPhone = targetTenantPhone,
            onDismiss = {
                confirmPaymentErrorEvent = null
                pendingPaymentsForConfirmation = emptyList()
            },
            onConfirm = { sourcePayments, extraItems, isPartial, paidAmount, paymentMethod, notes, onResult ->
                viewModel.confirmUnifiedPayment(
                    sourcePayments = sourcePayments,
                    extraItems = extraItems,
                    isPartial = isPartial,
                    paidAmount = paidAmount,
                    paymentMethod = paymentMethod,
                    notes = notes,
                    onCompleted = { result ->
                        onResult(result.paidReceipt)
                    },
                    onError = { errorMsg ->
                        confirmPaymentErrorEvent = System.currentTimeMillis() to errorMsg
                    }
                )
            },
            onShareReceipt = { receipt ->
                viewModel.shareSingleReceiptWithTenant(receipt)
            },
            onDownloadReceipt = { receipt ->
                viewModel.downloadSingleReceiptPdf(receipt) { needSaf ->
                    launchSaveAsPicker(needSaf)
                }
            },
            sequenceInfo = targetSeqInfo,
            tenantEntity = targetTenant,
            propertyEntity = targetProperty,
            unitEntity = targetUnit,
            linkedUnits = targetLinkedUnits,
            linkedInstallment = targetLinkedInstallment,
            remainingBalanceAmount = targetRemainingBalance,
            activeEmployeeName = activeEmployee,
            onShareReceiptWithOptions = { receipt, tpl, docLang, asImage ->
                viewModel.shareSingleReceiptWithTenant(receipt, tpl, docLang, asImage)
            },
            onDownloadReceiptWithOptions = { receipt, tpl, docLang, asImage ->
                viewModel.downloadSingleReceipt(receipt, tpl, docLang, asImage) { needSaf ->
                    launchSaveAsPicker(needSaf)
                }
            },
            confirmErrorEvent = confirmPaymentErrorEvent,
            resolvedRemainingByPaymentId = resolvedRemainingByPaymentId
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
