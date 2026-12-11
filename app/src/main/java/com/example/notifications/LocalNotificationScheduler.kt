package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.local.AppDatabase
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationLogEntity
import com.example.data.local.SettingsDataStore
import com.example.domain.payments.FinancialStatusRefreshOutcome
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.TimeStatusRefreshHelper
import com.example.ui.components.NavRoutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

data class NotificationDispatchSummary(
    val evaluatedDueCount: Int = 0,
    val postedToSystemCount: Int = 0,
    val skippedDuplicateCount: Int = 0,
    val scheduledFutureCount: Int = 0,
    val nextAlarmTriggerMillis: Long? = null
)

object LocalNotificationScheduler {

    private const val UNIQUE_PERIODIC_WORK = "aqar_plus_periodic_notifications"
    private const val UNIQUE_IMMEDIATE_WORK = "aqar_plus_immediate_notification_sync"
    const val UNIQUE_PERIODIC_STATUS_WORK = "aqar_plus_periodic_financial_status_refresh"
    const val UNIQUE_IMMEDIATE_STATUS_WORK = "aqar_plus_immediate_financial_status_refresh"
    private const val ALARM_REQUEST_CODE = 4401
    private const val MIDNIGHT_STATUS_ALARM_REQUEST_CODE = 4402
    private const val KEY_FORCE_REFRESH = "force_refresh"
    private val syncMutex = Mutex()

    suspend fun refreshFinancialStatusesOnly(
        context: Context,
        triggerSource: String,
        nowMillis: Long = System.currentTimeMillis(),
        database: AppDatabase = AppDatabase.initializeAndVerify(context),
        scheduleMidnightAlarm: Boolean = true,
        ensurePeriodicWork: Boolean = true,
        forceRefresh: Boolean = false
    ): FinancialStatusRefreshOutcome {
        val appContext = context.applicationContext
        val outcome = TimeStatusRefreshHelper.refreshIfDue(
            context = appContext,
            database = database,
            nowMillis = nowMillis,
            force = forceRefresh
        )
        if (ensurePeriodicWork) {
            ensurePeriodicStatusRefreshWork(appContext)
        }
        if (scheduleMidnightAlarm) {
            scheduleNextMidnightStatusAlarm(appContext, nowMillis)
        }
        return outcome
    }

    suspend fun syncAndDispatch(
        context: Context,
        triggerSource: String,
        nowMillis: Long = System.currentTimeMillis(),
        poster: SystemNotificationPoster = AndroidSystemNotificationPoster,
        database: AppDatabase = AppDatabase.initializeAndVerify(context),
        settingsStore: SettingsDataStore = SettingsDataStore(context),
        schedulePlatformAlarm: Boolean = true,
        skipTimeStatusRefresh: Boolean = false
    ): NotificationDispatchSummary = syncMutex.withLock {
        val appContext = context.applicationContext
        if (!skipTimeStatusRefresh) {
            TimeStatusRefreshHelper.refreshTimeDependentStatuses(database, nowMillis)
        }
        if (schedulePlatformAlarm) {
            ensurePeriodicStatusRefreshWork(appContext)
            scheduleNextMidnightStatusAlarm(appContext, nowMillis)
        }
        val settings = settingsStore.settingsFlow.first()
        if (!settings.notificationsEnabled) {
            if (schedulePlatformAlarm) {
                cancelScheduledAlarm(appContext)
            }
            val existingLogs = database.notificationLogDao().getAllLogsOnce()
            for (log in existingLogs) {
                val isRentReminder = !log.dedupKey.startsWith("test_notification_") &&
                    log.category == NotificationCategory.RENT_PAYMENT.name &&
                    log.dedupKey.startsWith("pay_")
                if (isRentReminder) {
                    poster.cancelNotification(appContext, log.notificationId)
                    if (log.systemDelivered) {
                        database.notificationLogDao().resetSystemDeliveredByDedupKey(log.dedupKey)
                    }
                }
            }
            return@withLock NotificationDispatchSummary()
        }
        NotificationChannelHelper.ensureChannels(appContext, settings.languageCode)

        val properties = database.propertyDao().getAllProperties().first()
        val units = database.unitDao().getAllUnits().first()
        val tenants = database.tenantDao().getAllTenantsOnce()
        val payments = database.paymentDao().getAllPayments().first()
        val expenses = database.expenseDao().getAllExpenses().first()
        val tasks = database.taskEventDao().getAllTasks().first()
        val scheduledInstallments = database.scheduledInstallmentDao().getAllInstallmentsOnce()
        val collectionTransactions = database.paymentCollectionDao().getAllCollectionsOnce()
        val legalActions = database.legalActionDao().getAllLegalActionsOnce()
        val auditLogs = database.contractScheduleAuditDao().getAllAuditLogsOnce()
        val balanceResolution = PaymentClaimBalanceResolver.resolve(
            installments = scheduledInstallments,
            payments = payments,
            transactions = collectionTransactions,
            legalActions = legalActions,
            auditLogs = auditLogs
        )
        val logDao = database.notificationLogDao()

        val plan = NotificationPlanner.computePlan(
            properties = properties,
            units = units,
            tenants = tenants,
            payments = payments,
            expenses = expenses,
            tasks = tasks,
            settings = settings,
            nowMillis = nowMillis,
            scheduledInstallments = scheduledInstallments,
            collectionTransactions = collectionTransactions,
            legalActions = legalActions,
            balanceResolution = balanceResolution
        )

        val activePlanKeys = plan.allItems.asSequence().map { it.dedupKey }.toHashSet()
        val existingLogs = logDao.getAllLogsOnce()
        for (log in existingLogs) {
            if (log.category == NotificationCategory.RENT_PAYMENT.name &&
                log.dedupKey.startsWith("pay_") &&
                log.dedupKey !in activePlanKeys
            ) {
                poster.cancelNotification(appContext, log.notificationId)
                logDao.deleteByDedupKey(log.dedupKey)
            }
        }

        val nextTrigger = plan.nextTriggerMillis
        if (schedulePlatformAlarm) {
            if (nextTrigger != null && nextTrigger > nowMillis) {
                scheduleNextAlarm(appContext, nextTrigger)
            } else {
                cancelScheduledAlarm(appContext)
            }
        }

        val canPostSystem = NotificationPermissionHelper.canDispatchSystemNotifications(appContext)
        var postedCount = 0
        var skippedCount = 0

        for (item in plan.dueItems) {
            val existing = logDao.getByDedupKey(item.dedupKey)
            val contentChanged = existing != null && (
                existing.title != item.title ||
                    existing.body != item.body ||
                    existing.targetRoute != item.targetRoute ||
                    existing.targetEntityId != item.targetEntityId ||
                    existing.triggerAtMillis != item.triggerAtMillis
                )
            if (existing != null && existing.systemDelivered && !contentChanged) {
                skippedCount++
                continue
            }

            if (contentChanged) {
                logDao.updateContentAndResetDelivery(
                    dedupKey = item.dedupKey,
                    title = item.title,
                    body = item.body,
                    targetRoute = item.targetRoute,
                    targetEntityId = item.targetEntityId,
                    triggerAtMillis = item.triggerAtMillis,
                    deliveredAt = nowMillis
                )
            } else if (existing == null) {
                val insertedId = logDao.insertIgnore(
                    NotificationLogEntity(
                        dedupKey = item.dedupKey,
                        notificationId = item.notificationId,
                        category = item.category.name,
                        title = item.title,
                        body = item.body,
                        targetRoute = item.targetRoute,
                        targetEntityId = item.targetEntityId,
                        triggerAtMillis = item.triggerAtMillis,
                        deliveredAtMillis = nowMillis,
                        isRead = false,
                        isDismissed = false,
                        systemDelivered = false
                    )
                )
                if (insertedId == -1L) {
                    val concurrent = logDao.getByDedupKey(item.dedupKey)
                    if (concurrent != null && concurrent.systemDelivered &&
                        concurrent.title == item.title &&
                        concurrent.body == item.body &&
                        concurrent.targetRoute == item.targetRoute &&
                        concurrent.targetEntityId == item.targetEntityId &&
                        concurrent.triggerAtMillis == item.triggerAtMillis
                    ) {
                        skippedCount++
                        continue
                    }
                }
            }

            if (canPostSystem) {
                val posted = poster.postNotification(appContext, item)
                if (posted) {
                    val marked = logDao.markSystemDelivered(item.dedupKey, nowMillis)
                    if (marked > 0) {
                        postedCount++
                    }
                }
            }
        }

        return@withLock NotificationDispatchSummary(
            evaluatedDueCount = plan.dueItems.size,
            postedToSystemCount = postedCount,
            skippedDuplicateCount = skippedCount,
            scheduledFutureCount = plan.futureItems.size,
            nextAlarmTriggerMillis = nextTrigger
        )
    }

    fun ensurePeriodicWork(context: Context) {
        val appContext = context.applicationContext
        NotificationChannelHelper.ensureChannels(appContext)
        val request = PeriodicWorkRequestBuilder<NotificationSyncWorker>(6, TimeUnit.HOURS)
            .addTag("aqar_notifications_periodic")
            .build()
        try {
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } catch (_: IllegalStateException) {
            // WorkManager may not be initialized in isolated unit test setups
        }
    }

    fun enqueueImmediateSync(context: Context) {
        val appContext = context.applicationContext
        val request = OneTimeWorkRequestBuilder<NotificationSyncWorker>()
            .addTag("aqar_notifications_sync")
            .build()
        try {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        } catch (_: IllegalStateException) {
            // WorkManager may not be initialized in isolated unit test setups
        }
    }

    fun ensurePeriodicStatusRefreshWork(context: Context) {
        val appContext = context.applicationContext
        val request = PeriodicWorkRequestBuilder<FinancialStatusRefreshWorker>(4, TimeUnit.HOURS)
            .addTag("aqar_financial_status_periodic")
            .build()
        try {
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_STATUS_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } catch (_: IllegalStateException) {
            // WorkManager may not be initialized in isolated unit test setups
        }
    }

    fun enqueueImmediateStatusRefreshWork(context: Context, force: Boolean = false) {
        val appContext = context.applicationContext
        val request = OneTimeWorkRequestBuilder<FinancialStatusRefreshWorker>()
            .setInputData(workDataOf(KEY_FORCE_REFRESH to force))
            .addTag("aqar_financial_status_immediate")
            .build()
        try {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_STATUS_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        } catch (_: IllegalStateException) {
            // WorkManager may not be initialized in isolated unit test setups
        }
    }

    fun scheduleNextMidnightStatusAlarm(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val appContext = context.applicationContext
        val nextMidnight = RiyadhDate.nextMidnightMillis(nowMillis)
        scheduleAlarmAt(
            appContext = appContext,
            triggerAtMillis = nextMidnight,
            pendingIntent = buildMidnightStatusAlarmPendingIntent(appContext)
        )
        return nextMidnight
    }

    fun cancelMidnightStatusAlarm(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, NotificationAlarmReceiver::class.java).apply {
            action = ACTION_REFRESH_FINANCIAL_STATUSES
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            MIDNIGHT_STATUS_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun scheduleNextAlarm(context: Context, triggerAtMillis: Long) {
        val appContext = context.applicationContext
        scheduleAlarmAt(
            appContext = appContext,
            triggerAtMillis = triggerAtMillis,
            pendingIntent = buildAlarmPendingIntent(appContext)
        )
    }

    private fun scheduleAlarmAt(
        appContext: Context,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        try {
            if (canExact) {
                AlarmManagerCompat.setExactAndAllowWhileIdle(
                    alarmManager,
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                AlarmManagerCompat.setAndAllowWhileIdle(
                    alarmManager,
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            AlarmManagerCompat.setAndAllowWhileIdle(
                alarmManager,
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelScheduledAlarm(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val alarmIntent = Intent(appContext, NotificationAlarmReceiver::class.java).apply {
            action = ACTION_DISPATCH_REMINDERS
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            ALARM_REQUEST_CODE,
            alarmIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun cancelAllSystemNotifications(context: Context) {
        try {
            NotificationManagerCompat.from(context.applicationContext).cancelAll()
        } catch (_: Exception) {
            // Ignore cancellation errors on restricted environments
        }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, NotificationAlarmReceiver::class.java).apply {
            action = ACTION_DISPATCH_REMINDERS
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildMidnightStatusAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, NotificationAlarmReceiver::class.java).apply {
            action = ACTION_REFRESH_FINANCIAL_STATUSES
        }
        return PendingIntent.getBroadcast(
            context,
            MIDNIGHT_STATUS_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    suspend fun cancelNotificationsForPrefixes(
        context: Context,
        prefixes: List<String>,
        database: AppDatabase = AppDatabase.initializeAndVerify(context),
        poster: SystemNotificationPoster = AndroidSystemNotificationPoster
    ) {
        val logDao = database.notificationLogDao()
        for (prefix in prefixes) {
            val ids = logDao.getNotificationIdsByPrefix(prefix)
            ids.forEach { poster.cancelNotification(context, it) }
            logDao.deleteByDedupPrefix(prefix)
        }
    }

    suspend fun rescheduleAllAfterBoot(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        poster: SystemNotificationPoster = AndroidSystemNotificationPoster
    ): NotificationDispatchSummary {
        val appContext = context.applicationContext
        refreshFinancialStatusesOnly(
            context = appContext,
            triggerSource = "boot_or_time_reschedule",
            nowMillis = nowMillis,
            scheduleMidnightAlarm = true,
            ensurePeriodicWork = true,
            forceRefresh = true
        )
        NotificationChannelHelper.ensureChannels(appContext)
        ensurePeriodicWork(appContext)
        return syncAndDispatch(
            context = appContext,
            triggerSource = "boot_reschedule",
            nowMillis = nowMillis,
            poster = poster,
            skipTimeStatusRefresh = true
        )
    }

    fun dispatchTestNotification(
        context: Context,
        poster: SystemNotificationPoster = AndroidSystemNotificationPoster,
        languageCode: String = "ar"
    ): Boolean {
        val isEn = languageCode == "en"
        NotificationChannelHelper.ensureChannels(context.applicationContext, languageCode)
        val item = ScheduledNotificationItem(
            dedupKey = "test_notification_${System.currentTimeMillis() / 1000}",
            notificationId = 999901,
            category = NotificationCategory.RENT_PAYMENT,
            title = if (isEn) "Notification System Test • Aqar Plus" else "اختبار نظام الإشعارات • Aqar Plus",
            body = if (isEn) {
                "Local notifications are active and working reliably even when the app is closed."
            } else {
                "الإشعارات المحلية مفعّلة وتعمل بنجاح حتى عند إغلاق التطبيق."
            },
            triggerAtMillis = System.currentTimeMillis(),
            targetRoute = NavRoutes.DASHBOARD
        )
        return poster.postNotification(context.applicationContext, item)
    }

    const val ACTION_DISPATCH_REMINDERS = "com.example.notifications.ACTION_DISPATCH_REMINDERS"
    const val ACTION_REFRESH_FINANCIAL_STATUSES = "com.example.notifications.ACTION_REFRESH_FINANCIAL_STATUSES"

    internal fun shouldForceRefreshFromInput(workerParams: WorkerParameters): Boolean =
        workerParams.inputData.getBoolean(KEY_FORCE_REFRESH, false)
}

class FinancialStatusRefreshWorker(
    appContext: Context,
    private val workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            LocalNotificationScheduler.refreshFinancialStatusesOnly(
                context = applicationContext,
                triggerSource = "status_work_manager",
                forceRefresh = LocalNotificationScheduler.shouldForceRefreshFromInput(workerParams)
            )
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e("FinancialRefreshWorker", "Halted background status refresh because database verification failed.", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

class NotificationSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            LocalNotificationScheduler.syncAndDispatch(
                context = applicationContext,
                triggerSource = "work_manager"
            )
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e("NotificationSyncWorker", "Halted background notification sync because database verification failed.", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

class NotificationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        val pendingResult: PendingResult? = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                if (action == LocalNotificationScheduler.ACTION_REFRESH_FINANCIAL_STATUSES) {
                    LocalNotificationScheduler.refreshFinancialStatusesOnly(
                        context = context.applicationContext,
                        triggerSource = "midnight_status_alarm",
                        forceRefresh = true
                    )
                } else {
                    LocalNotificationScheduler.syncAndDispatch(
                        context = context.applicationContext,
                        triggerSource = "alarm_receiver"
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e("NotificationAlarm", "Halted alarm processing safely after database error.", t)
            } finally {
                pendingResult?.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val supported = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            "android.intent.action.QUICKBOOT_POWERON"
        )
        if (action !in supported) return

        val pendingResult: PendingResult? = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                LocalNotificationScheduler.rescheduleAllAfterBoot(
                    context = context.applicationContext
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e("BootCompletedReceiver", "Halted boot reschedule safely after database error.", t)
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
