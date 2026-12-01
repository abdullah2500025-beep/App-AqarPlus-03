package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.notifications.BootCompletedReceiver
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.NotificationAlarmReceiver
import com.example.notifications.NotificationChannelHelper
import com.example.notifications.NotificationIntentExtras
import com.example.notifications.NotificationPermissionHelper
import com.example.notifications.NotificationPermissionState
import com.example.notifications.NotificationPlanner
import com.example.notifications.NotificationSyncWorker
import com.example.ui.MainUiState
import com.example.ui.components.NavRoutes
import com.example.ui.components.NotificationsSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EmeraldEstateTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class NotificationsSystemRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repository: PropertyRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsStore = SettingsDataStore(context)
        repository = PropertyRepository(context, db, settingsStore)

        // Reset app singleton DB so receivers using AppDatabase.getInstance(context) start clean
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            AppDatabase.getInstance(context).clearAllTables()
            settingsStore.clearAllSettings()
            settingsStore.updateNotificationPreferences(
                notificationsEnabled = true,
                notifyRentDue = true,
                notifyContractExpiry = true,
                notifyTasks = true,
                notifyMaintenance = true,
                rentReminderDaysBefore = 3,
                contractReminderDaysBefore = 30,
                reminderHourOfDay = 9
            )
        }
    }

    @After
    fun tearDown() {
        drainNotificationBackgroundWork()
        db.close()
        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notifManager.cancelAll()
    }

    private fun drainNotificationBackgroundWork() {
        runCatching {
            WorkManager.getInstance(context).cancelAllWork().result.get()
        }
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val active = runCatching {
                WorkManager.getInstance(context)
                    .getWorkInfosForUniqueWork("aqar_plus_periodic_notifications")
                    .get() +
                    WorkManager.getInstance(context)
                        .getWorkInfosForUniqueWork("aqar_plus_immediate_notification_sync")
                        .get()
            }.getOrDefault(emptyList())
            if (active.none { it.state == WorkInfo.State.RUNNING }) break
            Thread.sleep(20)
        }
        runBlocking {
            runCatching {
                LocalNotificationScheduler.syncAndDispatch(
                    context = context,
                    triggerSource = "test_drain_barrier",
                    nowMillis = System.currentTimeMillis(),
                    database = AppDatabase.getInstance(context),
                    settingsStore = settingsStore,
                    schedulePlatformAlarm = false
                )
            }
        }
        runCatching {
            WorkManager.getInstance(context).pruneWork().result.get()
        }
    }

    private fun fixedTime(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun grantPostNotificationsPermission() {
        val app = context.applicationContext as android.app.Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun denyPostNotificationsPermission() {
        val app = context.applicationContext as android.app.Application
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun planner_computesRentDueUpcomingOverdue_contracts_tasks_and_maintenance_andSkipsPaidOrCompleted() {
        val now = fixedTime(2026, Calendar.JUNE, 15, 10, 0)
        val prop = PropertyEntity(id = 1L, name = "برج النخيل", location = "الرياض")
        val maintUnit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "205", status = UnitStatus.MAINTENANCE.name, rentAmount = 3200.0)
        val occupiedUnit = UnitEntity(id = 11L, propertyId = 1L, unitNumber = "101", status = UnitStatus.OCCUPIED.name, rentAmount = 3500.0)

        // Tenants: expiring in 7 days + already expired active tenant + archived tenant
        val expiringTenant = TenantEntity(
            id = 20L, fullName = "سالم الغامدي", primaryPhone = "0550001111",
            unitId = 11L, propertyId = 1L,
            leaseStartMillis = fixedTime(2025, Calendar.JUNE, 22, 9),
            leaseEndMillis = fixedTime(2026, Calendar.JUNE, 22, 9),
            rentAmount = 3500.0,
            isActive = true
        )
        val expiredTenant = TenantEntity(
            id = 21L, fullName = "خالد الدوسري", primaryPhone = "0550002222",
            unitId = 11L, propertyId = 1L,
            leaseStartMillis = fixedTime(2025, Calendar.JUNE, 1, 9),
            leaseEndMillis = fixedTime(2026, Calendar.JUNE, 10, 9),
            rentAmount = 3500.0,
            isActive = true
        )
        val archivedTenant = TenantEntity(
            id = 22L, fullName = "مؤرشف سابق", primaryPhone = "0550003333",
            unitId = null, propertyId = 1L,
            leaseStartMillis = fixedTime(2025, Calendar.MAY, 1, 9),
            leaseEndMillis = fixedTime(2026, Calendar.JUNE, 10, 9),
            rentAmount = 3000.0,
            isActive = false
        )

        val payments = listOf(
            // Overdue
            PaymentEntity(
                id = 101L, receiptNumber = "R-1", tenantNameSnapshot = "سالم الغامدي",
                propertyNameSnapshot = "برج النخيل", unitNumberSnapshot = "101",
                amount = 3500.0, dueDateMillis = fixedTime(2026, Calendar.JUNE, 12, 9),
                status = PaymentStatus.OVERDUE.name
            ),
            // Due today (already past 9:00 AM trigger at 10:00 AM)
            PaymentEntity(
                id = 102L, receiptNumber = "R-2", tenantNameSnapshot = "فهد العتيبي",
                propertyNameSnapshot = "برج النخيل", unitNumberSnapshot = "102",
                amount = 4200.0, dueDateMillis = fixedTime(2026, Calendar.JUNE, 15, 0),
                status = PaymentStatus.PENDING.name
            ),
            // Upcoming in 5 days -> future advance notification in 2 days (with 3-day lead)
            PaymentEntity(
                id = 103L, receiptNumber = "R-3", tenantNameSnapshot = "محمد الحربي",
                propertyNameSnapshot = "برج النخيل", unitNumberSnapshot = "103",
                amount = 5000.0, dueDateMillis = fixedTime(2026, Calendar.JUNE, 20, 0),
                status = PaymentStatus.PENDING.name
            ),
            // Already paid -> must NOT generate any notification
            PaymentEntity(
                id = 104L, receiptNumber = "R-4", tenantNameSnapshot = "مدفوع مسبقاً",
                amount = 3000.0, dueDateMillis = fixedTime(2026, Calendar.JUNE, 10, 0),
                status = PaymentStatus.PAID.name
            )
        )

        val expenses = listOf(
            ExpenseEntity(
                id = 201L, title = "إصلاح تكييف الدور الثاني",
                category = ExpenseCategory.MAINTENANCE.name,
                propertyId = 1L, propertyNameSnapshot = "برج النخيل",
                amount = 750.0, dateMillis = fixedTime(2026, Calendar.JUNE, 15, 9),
                status = ExpenseStatus.PENDING.name
            ),
            ExpenseEntity(
                id = 202L, title = "فاتورة مسددة",
                category = ExpenseCategory.MAINTENANCE.name,
                amount = 400.0, dateMillis = fixedTime(2026, Calendar.JUNE, 15, 9),
                status = ExpenseStatus.PAID.name
            )
        )

        val tasks = listOf(
            TaskEventEntity(
                id = 301L, title = "معاينة شقة 205",
                category = TaskCategory.VIEWING.name,
                dueDateMillis = fixedTime(2026, Calendar.JUNE, 15, 9),
                isCompleted = false
            ),
            TaskEventEntity(
                id = 302L, title = "مهمة مستقبلية",
                category = TaskCategory.COLLECTION.name,
                dueDateMillis = fixedTime(2026, Calendar.JUNE, 18, 11),
                isCompleted = false
            ),
            TaskEventEntity(
                id = 303L, title = "مهمة مكتملة",
                category = TaskCategory.GENERAL.name,
                dueDateMillis = fixedTime(2026, Calendar.JUNE, 14, 9),
                isCompleted = true
            )
        )

        val plan = NotificationPlanner.computePlan(
            properties = listOf(prop),
            units = listOf(maintUnit, occupiedUnit),
            tenants = listOf(expiringTenant, expiredTenant, archivedTenant),
            payments = payments,
            expenses = expenses,
            tasks = tasks,
            settings = CompanySettings(),
            nowMillis = now
        )

        // Due items assertions
        assertTrue(plan.dueItems.any { it.dedupKey.startsWith("pay_overdue_101_") })
        assertTrue(plan.dueItems.any { it.dedupKey.startsWith("pay_due_102_") })
        assertTrue(plan.dueItems.any { it.dedupKey.startsWith("contract_20_7d_") })
        assertTrue(plan.dueItems.any { it.dedupKey.startsWith("contract_expired_21_") })
        assertTrue(plan.dueItems.any { it.dedupKey.startsWith("expense_201_") })
        assertTrue(plan.dueItems.any { it.dedupKey.startsWith("unit_maint_10_") })
        assertTrue(plan.dueItems.any { it.dedupKey.startsWith("task_due_301_") })

        // Paid / archived / completed exclusions
        assertFalse(plan.allItems.any { it.targetEntityId == 104L && it.category == NotificationCategory.RENT_PAYMENT })
        assertFalse(plan.allItems.any { it.targetEntityId == 22L && it.category == NotificationCategory.CONTRACT_EXPIRY })
        assertFalse(plan.allItems.any { it.targetEntityId == 202L && it.category == NotificationCategory.MAINTENANCE })
        assertFalse(plan.allItems.any { it.targetEntityId == 303L && it.category == NotificationCategory.TASK_REMINDER })

        // Future items assertions (advance payment reminder, due day payment, future task, future contract milestones)
        assertTrue(plan.futureItems.any { it.dedupKey.startsWith("pay_upcoming_103_") })
        assertTrue(plan.futureItems.any { it.dedupKey.startsWith("pay_due_103_") })
        assertTrue(plan.futureItems.any { it.dedupKey.startsWith("task_due_302_") })
        assertTrue(plan.futureItems.any { it.dedupKey.startsWith("contract_20_3d_") })
        assertNotNull(plan.nextTriggerMillis)
    }

    @Test
    fun deduplication_repeatedSyncAcrossForegroundWorkerAndAlarm_postsEachNotificationStrictlyOnce() = runBlocking {
        grantPostNotificationsPermission()
        val now = fixedTime(2026, Calendar.JUNE, 15, 10, 0)

        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-DEDUP-1",
                tenantNameSnapshot = "عميل اختبار التكرار",
                amount = 2500.0,
                dueDateMillis = fixedTime(2026, Calendar.JUNE, 13, 9),
                status = PaymentStatus.OVERDUE.name
            )
        )
        db.taskEventDao().insertTask(
            TaskEventEntity(
                title = "متابعة صيانة المصعد",
                category = TaskCategory.MAINTENANCE.name,
                dueDateMillis = fixedTime(2026, Calendar.JUNE, 15, 9),
                isCompleted = false
            )
        )

        val firstSummary = LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "foreground_open",
            nowMillis = now,
            database = db,
            settingsStore = settingsStore
        )
        assertEquals(2, firstSummary.evaluatedDueCount)
        assertEquals(2, firstSummary.postedToSystemCount)
        assertEquals(0, firstSummary.skippedDuplicateCount)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val postedAfterFirst = Shadows.shadowOf(notifManager).allNotifications.size
        assertEquals(2, postedAfterFirst)

        // Second sync (e.g. WorkManager or Alarm waking up slightly later same day)
        val secondSummary = LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "work_manager",
            nowMillis = now + 60_000L,
            database = db,
            settingsStore = settingsStore
        )
        assertEquals(2, secondSummary.evaluatedDueCount)
        assertEquals(0, secondSummary.postedToSystemCount)
        assertEquals(2, secondSummary.skippedDuplicateCount)

        // Logs table remains deduplicated at 2 rows
        assertEquals(2, db.notificationLogDao().getAllLogsOnce().size)
        assertEquals(2, Shadows.shadowOf(notifManager).allNotifications.size)
    }

    @Test
    @Config(sdk = [36])
    fun android13Plus_permissionDeniedBlocksSystemPost_thenGrantingPermissionDeliversPendingAlertsOnce() = runBlocking {
        denyPostNotificationsPermission()
        assertEquals(
            NotificationPermissionState.RUNTIME_PERMISSION_REQUIRED,
            NotificationPermissionHelper.resolvePermissionState(context)
        )

        val now = fixedTime(2026, Calendar.JUNE, 15, 10, 0)
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-PERM-1",
                tenantNameSnapshot = "مستأجر الصلاحية",
                amount = 1800.0,
                dueDateMillis = fixedTime(2026, Calendar.JUNE, 15, 8),
                status = PaymentStatus.PENDING.name
            )
        )

        val deniedSummary = LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "while_denied",
            nowMillis = now,
            database = db,
            settingsStore = settingsStore
        )
        assertEquals(1, deniedSummary.evaluatedDueCount)
        assertEquals(0, deniedSummary.postedToSystemCount)
        val logsWhileDenied = db.notificationLogDao().getAllLogsOnce()
        assertEquals(1, logsWhileDenied.size)
        assertFalse(logsWhileDenied.first().systemDelivered)

        // User grants POST_NOTIFICATIONS runtime permission
        grantPostNotificationsPermission()
        assertEquals(
            NotificationPermissionState.GRANTED,
            NotificationPermissionHelper.resolvePermissionState(context)
        )

        val grantedSummary = LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "after_permission_grant",
            nowMillis = now + 5_000L,
            database = db,
            settingsStore = settingsStore
        )
        assertEquals(1, grantedSummary.postedToSystemCount)
        assertTrue(db.notificationLogDao().getAllLogsOnce().first().systemDelivered)

        // Subsequent sync does not duplicate
        val repeatSummary = LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "repeat",
            nowMillis = now + 10_000L,
            database = db,
            settingsStore = settingsStore
        )
        assertEquals(0, repeatSummary.postedToSystemCount)
        assertEquals(1, repeatSummary.skippedDuplicateCount)
    }

    @Test
    @Config(sdk = [30])
    fun android11AndOlder_postsNotificationsAndCreatesChannelsWithoutRuntimePermission() = runBlocking {
        assertFalse(NotificationPermissionHelper.requiresRuntimePermission())
        assertTrue(NotificationPermissionHelper.canDispatchSystemNotifications(context))

        val now = fixedTime(2026, Calendar.JUNE, 15, 10, 0)
        db.expenseDao().insertExpense(
            ExpenseEntity(
                title = "تغيير مضخة المياه",
                category = ExpenseCategory.MAINTENANCE.name,
                amount = 950.0,
                dateMillis = fixedTime(2026, Calendar.JUNE, 15, 9),
                status = ExpenseStatus.PENDING.name
            )
        )

        val summary = LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "api30_legacy",
            nowMillis = now,
            database = db,
            settingsStore = settingsStore
        )
        assertEquals(1, summary.postedToSystemCount)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertEquals(4, notifManager.notificationChannels.size)
        assertEquals(1, Shadows.shadowOf(notifManager).allNotifications.size)
    }

    @Test
    fun appClosed_futureEventSchedulesAlarm_andAlarmReceiverDeliversWithPendingIntentDeepLink() = runBlocking {
        grantPostNotificationsPermission()
        val appDb = AppDatabase.getInstance(context)
        val now = System.currentTimeMillis()
        val futureDue = now + 2 * 86_400_000L

        // Seed app singleton DB directly (app closed scenario)
        appDb.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-ALARM-1",
                tenantNameSnapshot = "فهد السبيعي",
                amount = 4000.0,
                dueDateMillis = futureDue,
                status = PaymentStatus.PENDING.name
            )
        )

        // First sync schedules the next AlarmManager trigger for future reminder
        val initialSummary = LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "schedule_future",
            nowMillis = now,
            database = appDb,
            settingsStore = settingsStore
        )
        assertTrue(initialSummary.scheduledFutureCount > 0)
        assertNotNull(initialSummary.nextAlarmTriggerMillis)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val scheduledAlarm = Shadows.shadowOf(alarmManager).nextScheduledAlarm
        assertNotNull("Expected AlarmManager wakeup to be scheduled for future due date", scheduledAlarm)

        // Simulate device passing due date while app is completely closed and AlarmReceiver waking up
        appDb.taskEventDao().insertTask(
            TaskEventEntity(
                title = "تسليم مفاتيح الشقة",
                category = TaskCategory.VIEWING.name,
                dueDateMillis = now - 60_000L,
                isCompleted = false
            )
        )
        NotificationAlarmReceiver().onReceive(
            context,
            Intent(LocalNotificationScheduler.ACTION_DISPATCH_REMINDERS)
        )
        // Wait briefly for goAsync IO coroutine to complete
        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        var attempts = 0
        while (Shadows.shadowOf(notifManager).allNotifications.isEmpty() && attempts < 30) {
            Thread.sleep(50)
            attempts++
        }
        val posted = Shadows.shadowOf(notifManager).allNotifications
        assertTrue("Expected NotificationAlarmReceiver to deliver notification when app is closed", posted.isNotEmpty())

        // Verify contentIntent carries deep link route
        val pendingIntent = posted.first().contentIntent
        assertNotNull(pendingIntent)
        val savedIntent = Shadows.shadowOf(pendingIntent).savedIntent
        assertEquals(NavRoutes.CALENDAR_TASKS, savedIntent.getStringExtra(NotificationIntentExtras.EXTRA_NAV_ROUTE))
        drainNotificationBackgroundWork()
    }

    @Test
    fun backgroundWorker_NotificationSyncWorker_dispatchesDueNotifications() = runBlocking {
        grantPostNotificationsPermission()
        val appDb = AppDatabase.getInstance(context)
        appDb.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-WORKER-1",
                tenantNameSnapshot = "عميل الخلفية",
                amount = 3100.0,
                dueDateMillis = System.currentTimeMillis() - 86_400_000L,
                status = PaymentStatus.OVERDUE.name
            )
        )

        val worker = TestListenableWorkerBuilder<NotificationSyncWorker>(context).build()
        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), result)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifications = Shadows.shadowOf(notifManager).allNotifications
        assertEquals(1, notifications.size)
        val shadowNotif = Shadows.shadowOf(notifications.first())
        assertTrue(shadowNotif.contentTitle.toString().contains("عميل الخلفية"))
    }

    @Test
    fun deviceReboot_BootCompletedReceiver_reschedulesPeriodicWorkAlarmAndDispatchesMissedDue() = runBlocking {
        grantPostNotificationsPermission()
        val appDb = AppDatabase.getInstance(context)
        val futureDue = System.currentTimeMillis() + 5 * 86_400_000L
        appDb.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-BOOT-FUTURE",
                tenantNameSnapshot = "عقد بعد إعادة التشغيل",
                amount = 6000.0,
                dueDateMillis = futureDue,
                status = PaymentStatus.PENDING.name
            )
        )
        appDb.expenseDao().insertExpense(
            ExpenseEntity(
                title = "صيانة عاجلة بعد التشغيل",
                category = ExpenseCategory.MAINTENANCE.name,
                amount = 500.0,
                dateMillis = System.currentTimeMillis() - 3600_000L,
                status = ExpenseStatus.PENDING.name
            )
        )

        BootCompletedReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        var attempts = 0
        while (Shadows.shadowOf(notifManager).allNotifications.isEmpty() && attempts < 30) {
            Thread.sleep(50)
            attempts++
        }

        // Missed maintenance item delivered & future rent alarm re-scheduled
        assertTrue(Shadows.shadowOf(notifManager).allNotifications.isNotEmpty())
        assertNotNull(Shadows.shadowOf(alarmManager).nextScheduledAlarm)

        // WorkManager periodic work re-enqueued
        val workInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("aqar_plus_periodic_notifications").get()
        assertTrue(workInfos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING })
        drainNotificationBackgroundWork()
    }

    @Test
    fun notificationsSheet_showsPermissionBannerFiltersAndAlerts_andTriggersActions() {
        denyPostNotificationsPermission()
        var requestedPermission = false
        var testedNotification = false
        var syncedNow = false
        var openedTasks = false

        val state = MainUiState(
            payments = listOf(
                PaymentEntity(
                    id = 1L,
                    receiptNumber = "R-10",
                    tenantNameSnapshot = "أحمد السالم",
                    amount = 3000.0,
                    dueDateMillis = System.currentTimeMillis() - 2 * 86_400_000L,
                    status = PaymentStatus.OVERDUE.name
                )
            ),
            tasks = listOf(
                TaskEventEntity(
                    id = 2L,
                    title = "زيارة فنية للشقة",
                    category = TaskCategory.MAINTENANCE.name,
                    dueDateMillis = System.currentTimeMillis(),
                    isCompleted = false
                )
            ),
            notificationLogs = listOf(
                NotificationLogEntity(
                    id = 5L,
                    dedupKey = "pay_overdue_1_b0",
                    notificationId = 5001,
                    category = NotificationCategory.RENT_PAYMENT.name,
                    title = "دفعة متأخرة: أحمد السالم",
                    body = "يرجى المتابعة والتحصيل",
                    targetRoute = NavRoutes.FINANCIALS,
                    triggerAtMillis = System.currentTimeMillis(),
                    deliveredAtMillis = System.currentTimeMillis(),
                    isRead = false
                )
            )
        )

        var sheetVersion by mutableIntStateOf(0)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                key(sheetVersion) {
                    NotificationsSheet(
                        uiState = state,
                        onDismiss = {},
                        onOpenFinancials = {},
                        onOpenArchive = {},
                        onOpenProperties = {},
                        onOpenTasks = { openedTasks = true },
                        onRequestNotificationPermission = { requestedPermission = true },
                        onSyncNow = { syncedNow = true },
                        onTestNotification = { testedNotification = true }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("notifications_permission_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notifications_grant_permission_button").performClick()
        assertTrue(requestedPermission)

        composeTestRule.onNodeWithTag("notifications_sync_now_button").performClick()
        assertTrue(syncedNow)

        // Filter to Tasks & Maintenance and click task alert
        composeTestRule.onNodeWithTag("notif_filter_TASKS_MAINT").performClick()
        composeTestRule.onNodeWithText("تذكير مهمة: زيارة فنية للشقة").assertIsDisplayed().performClick()
        assertTrue(openedTasks)

        // Now grant permission and recompose sheet to verify active banner + test button render cleanly
        grantPostNotificationsPermission()
        sheetVersion++
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notifications_active_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notifications_test_button").performClick()
        assertTrue(testedNotification)
    }

    @Test
    fun settingsScreen_allowsConfiguringNotificationCategoriesLeadDaysAndTesting() {
        grantPostNotificationsPermission()
        var lastRentDays = -1
        var testedFromSettings = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                SettingsScreen(
                    settings = CompanySettings(),
                    onSavePreferences = { _, _, _, _, _, _ -> },
                    onSelectFont = {},
                    onImportCustomFont = {},
                    onRemoveCustomFont = {},
                    onUpdatePinSecurity = { _, _ -> },
                    onLockNow = {},
                    onLoadDemoData = {},
                    onClearAllData = {},
                    onUpdateNotificationPrefs = { _, _, _, _, _, rentDays, _, _ ->
                        lastRentDays = rentDays
                    },
                    onTestNotification = { testedFromSettings = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("settings_notifications_card"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_rent_lead_7")
            .performScrollTo()
            .performClick()
        assertEquals(7, lastRentDays)

        composeTestRule.onNodeWithTag("test_notification_button")
            .performScrollTo()
            .performClick()
        assertTrue(testedFromSettings)
    }
}
