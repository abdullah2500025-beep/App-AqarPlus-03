package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.ContactExportTemplateEntity
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.FormDraftEntity
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TemplateCategory
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.ReceiptProvenance
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.TimeStatusRefreshHelper
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.ScheduledNotificationItem
import com.example.notifications.SystemNotificationPoster
import com.example.ui.HeroDashboardStatsCalculator
import com.example.ui.HeroPeriodKind
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.NavRoutes
import com.example.ui.components.NotificationsSheet
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.HeroFinancialOverviewCard
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.screens.TenantsScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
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
import java.io.File
import java.nio.file.Files
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.system.measureNanoTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class Phase52PerformanceAndConsistencyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repo: PropertyRepository
    private lateinit var workDir: File
    private lateinit var originalTimeZone: TimeZone
    private val dataStoreScopes = mutableListOf<CoroutineScope>()
    private val activeViewModels = mutableListOf<MainViewModel>()

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        Formatters.configure(dateFormatKey = "DD_MM_YYYY", numberFormatKey = "LATIN", languageCode = "ar")

        context = ApplicationProvider.getApplicationContext()
        workDir = Files.createTempDirectory("phase52_perf_test").toFile()
        val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreScopes += dsScope
        val ds = PreferenceDataStoreFactory.create(scope = dsScope) {
            File(workDir, "prefs_${UUID.randomUUID()}.preferences_pb")
        }
        settingsStore = SettingsDataStore(context, ds)
        runBlocking(Dispatchers.IO) {
            settingsStore.completeOnboarding(
                ownerName = "سعد",
                officeName = "عقار بلس",
                pinEnabled = false,
                pinCode = ""
            )
            settingsStore.updateAppPreferences(
                languageCode = "ar",
                dateFormatPattern = "dd/MM/yyyy",
                numberFormatMode = "LATIN",
                countryCode = "SA",
                currencyCode = "SAR",
                currencySymbol = "ر.س"
            )
        }
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PropertyRepository(context, db, settingsStore)
        TimeStatusRefreshHelper.clearCheckpoint(context)
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { vm ->
            runCatching {
                val m = vm.javaClass.getDeclaredMethod("onCleared")
                m.isAccessible = true
                m.invoke(vm)
            }
        }
        activeViewModels.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        dataStoreScopes.forEach { it.cancel() }
        dataStoreScopes.clear()
        runCatching { db.close() }
        TimeStatusRefreshHelper.clearCheckpoint(context)
        workDir.deleteRecursively()
        TimeZone.setDefault(originalTimeZone)
    }

    private fun createViewModel(): MainViewModel =
        MainViewModel.createForTest(context, settingsStore, db).also { activeViewModels += it }

    private fun awaitCondition(timeoutMs: Long = 15_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    private data class PortfolioDataset(
        val properties: List<PropertyEntity>,
        val units: List<UnitEntity>,
        val tenants: List<TenantEntity>,
        val schedules: List<PaymentScheduleEntity>,
        val installments: List<ScheduledInstallmentEntity>,
        val payments: List<PaymentEntity>,
        val collections: List<PaymentCollectionTransactionEntity>,
        val expenses: List<ExpenseEntity>,
        val tasks: List<TaskEventEntity>
    )

    private fun seedHeavyPortfolio(
        propertyCount: Int = 5,
        unitsPerProperty: Int = 12,
        monthsPerTenant: Int = 12
    ): PortfolioDataset = runBlocking {
        val today = RiyadhDate(2026, 6, 15)
        val properties = mutableListOf<PropertyEntity>()
        val units = mutableListOf<UnitEntity>()
        val tenants = mutableListOf<TenantEntity>()
        val schedules = mutableListOf<PaymentScheduleEntity>()
        val installments = mutableListOf<ScheduledInstallmentEntity>()
        val payments = mutableListOf<PaymentEntity>()
        val collections = mutableListOf<PaymentCollectionTransactionEntity>()
        val expenses = mutableListOf<ExpenseEntity>()
        val tasks = mutableListOf<TaskEventEntity>()

        for (pIdx in 1..propertyCount) {
            val pid = db.propertyDao().insertProperty(
                PropertyEntity(name = "برج $pIdx", location = "الرياض")
            )
            properties += PropertyEntity(id = pid, name = "برج $pIdx", location = "الرياض")

            for (uIdx in 1..unitsPerProperty) {
                val isMaint = uIdx == unitsPerProperty
                val uid = db.unitDao().insertUnit(
                    UnitEntity(
                        propertyId = pid,
                        unitNumber = "U-$pIdx-$uIdx",
                        floor = "${(uIdx - 1) / 4 + 1}",
                        status = if (isMaint) UnitStatus.MAINTENANCE.name else UnitStatus.OCCUPIED.name,
                        rentAmount = 2400.0
                    )
                )
                units += UnitEntity(
                    id = uid,
                    propertyId = pid,
                    unitNumber = "U-$pIdx-$uIdx",
                    floor = "${(uIdx - 1) / 4 + 1}",
                    status = if (isMaint) UnitStatus.MAINTENANCE.name else UnitStatus.OCCUPIED.name,
                    rentAmount = 2400.0
                )

                if (!isMaint) {
                    val leaseStart = today.minusDays(180).toStartOfDayMillis()
                    val leaseEnd = today.plusDays(185).toEndOfDayMillis()
                    val tid = db.tenantDao().insertTenant(
                        TenantEntity(
                            fullName = "مستأجر $pIdx-$uIdx",
                            primaryPhone = "050${pIdx}${uIdx.toString().padStart(6, '0')}",
                            unitId = uid,
                            propertyId = pid,
                            leaseStartMillis = leaseStart,
                            leaseEndMillis = leaseEnd,
                            rentAmount = 2400.0,
                            paymentCycle = PaymentCycle.MONTHLY.name,
                            isActive = true
                        )
                    )
                    tenants += TenantEntity(
                        id = tid,
                        fullName = "مستأجر $pIdx-$uIdx",
                        primaryPhone = "050${pIdx}${uIdx.toString().padStart(6, '0')}",
                        unitId = uid,
                        propertyId = pid,
                        leaseStartMillis = leaseStart,
                        leaseEndMillis = leaseEnd,
                        rentAmount = 2400.0,
                        paymentCycle = PaymentCycle.MONTHLY.name,
                        isActive = true
                    )

                    val schKey = "SCH-$tid"
                    val schId = db.paymentScheduleDao().insertSchedule(
                        PaymentScheduleEntity(
                            scheduleKey = schKey,
                            tenantId = tid,
                            propertyId = pid,
                            unitId = uid,
                            cycle = PaymentCycle.MONTHLY.name,
                            leaseStartMillis = leaseStart,
                            leaseEndMillis = leaseEnd,
                            baseAmountHalalas = 240_000L,
                            anchorDayOfMonth = 15,
                            totalScheduledHalalas = 240_000L * monthsPerTenant,
                            planSequence = 1,
                            isActive = true
                        )
                    )

                    for (m in 1..monthsPerTenant) {
                        val dueDate = today.plusDays((m - 6) * 30)
                        val isPaid = m <= 5
                        val instKey = "$schKey#$m"
                        val payStatus = when {
                            isPaid -> PaymentStatus.PAID
                            dueDate < today -> PaymentStatus.OVERDUE
                            else -> PaymentStatus.PENDING
                        }
                        val payEntity = PaymentEntity(
                            receiptNumber = "REC-$tid-$m",
                            tenantId = tid,
                            tenantNameSnapshot = "مستأجر $pIdx-$uIdx",
                            propertyId = pid,
                            propertyNameSnapshot = "برج $pIdx",
                            unitId = uid,
                            unitNumberSnapshot = "U-$pIdx-$uIdx",
                            category = PaymentCategory.RENT.name,
                            amount = 2400.0,
                            dueDateMillis = dueDate.toNoonMillis(),
                            paidDateMillis = if (isPaid) dueDate.toNoonMillis() else null,
                            status = payStatus.name,
                            scheduleId = schId,
                            installmentCode = "1/$m"
                        )
                        val payId = db.paymentDao().insertPayment(payEntity)
                        val instStatus = when {
                            isPaid -> InstallmentStatus.PAID.name
                            dueDate < today -> InstallmentStatus.OVERDUE.name
                            dueDate == today -> InstallmentStatus.DUE.name
                            else -> InstallmentStatus.SCHEDULED.name
                        }
                        val instId = db.scheduledInstallmentDao().insertInstallment(
                            ScheduledInstallmentEntity(
                                installmentKey = instKey,
                                scheduleId = schId,
                                scheduleKey = schKey,
                                tenantId = tid,
                                propertyId = pid,
                                unitId = uid,
                                tenantNameSnapshot = "مستأجر $pIdx-$uIdx",
                                propertyNameSnapshot = "برج $pIdx",
                                unitNumberSnapshot = "U-$pIdx-$uIdx",
                                periodIndex = m,
                                category = PaymentCategory.RENT.name,
                                title = "دفعة #$m",
                                dueDateIso = dueDate.toIsoDate(),
                                dueDateMillis = dueDate.toNoonMillis(),
                                periodStartMillis = dueDate.toStartOfDayMillis(),
                                periodEndMillis = dueDate.toEndOfDayMillis(),
                                expectedHalalas = 240_000L,
                                collectedHalalas = if (isPaid) 240_000L else 0L,
                                status = instStatus,
                                approvalState = InstallmentApprovalState.CONFIRMED.name,
                                legacyPaymentId = payId
                            )
                        )
                        db.paymentDao().updatePayment(payEntity.copy(id = payId, installmentId = instId))
                        if (isPaid) {
                            db.paymentCollectionDao().insertCollection(
                                PaymentCollectionTransactionEntity(
                                    transactionKey = "LEGACY_TX_$payId",
                                    installmentId = instId,
                                    installmentKey = instKey,
                                    tenantId = tid,
                                    propertyId = pid,
                                    unitId = uid,
                                    receiptNumber = "REC-$tid-$m",
                                    amountHalalas = 240_000L,
                                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                                    collectedAtMillis = dueDate.toNoonMillis(),
                                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                                    allocatedAtMillis = dueDate.toNoonMillis(),
                                    legacyPaymentId = payId
                                )
                            )
                        }
                    }
                }
            }
        }

        for (i in 1..25) {
            db.expenseDao().insertExpense(
                ExpenseEntity(
                    title = "صيانة $i",
                    category = ExpenseCategory.MAINTENANCE.name,
                    amount = 350.0,
                    dateMillis = today.minusDays(i).toNoonMillis(),
                    status = if (i % 2 == 0) ExpenseStatus.PAID.name else ExpenseStatus.PENDING.name
                )
            )
        }
        for (i in 1..30) {
            db.taskEventDao().insertTask(
                TaskEventEntity(
                    title = "مهمة متابعة $i",
                    category = TaskCategory.COLLECTION.name,
                    dueDateMillis = today.plusDays(i % 10).toNoonMillis(),
                    isCompleted = i % 3 == 0
                )
            )
        }

        PortfolioDataset(
            properties = db.propertyDao().getAllPropertiesOnce(),
            units = db.unitDao().getAllUnitsOnce(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            schedules = db.paymentScheduleDao().getAllSchedulesOnce(),
            installments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            collections = db.paymentCollectionDao().getAllCollectionsOnce(),
            expenses = db.expenseDao().getAllExpensesOnce(),
            tasks = db.taskEventDao().getAllTasksOnce()
        )
    }

    @Test
    fun `measure_benchmark_and_verify_financial_pipeline_and_mutations`() {
        val data = seedHeavyPortfolio()
        assertTrue("Expected >= 600 installments", data.installments.size >= 600)

        // Warmup JIT
        repeat(2) {
            val br = PaymentClaimBalanceResolver.resolve(data.installments, data.payments, data.collections)
            HeroDashboardStatsCalculator.computePortfolioSummary(
                payments = data.payments,
                collections = data.collections,
                installments = data.installments,
                balanceResolution = br
            )
            val seq = PaymentSequenceResolver.resolve(data.payments, data.schedules, data.installments, data.collections, emptyList())
            ReportsAnalyticsEngine.build(
                properties = data.properties,
                units = data.units,
                tenants = data.tenants,
                payments = data.payments,
                expenses = data.expenses,
                paymentSchedules = data.schedules,
                scheduledInstallments = data.installments,
                paymentCollections = data.collections,
                legalActions = emptyList(),
                sequenceResolution = seq,
                filter = ReportPeriodFilter()
            )
        }

        val balanceNs = measureNanoTime {
            repeat(5) {
                PaymentClaimBalanceResolver.resolve(data.installments, data.payments, data.collections)
            }
        }
        val preBr = PaymentClaimBalanceResolver.resolve(data.installments, data.payments, data.collections)
        val heroNs = measureNanoTime {
            repeat(5) {
                HeroDashboardStatsCalculator.computePortfolioSummary(
                    payments = data.payments,
                    collections = data.collections,
                    installments = data.installments,
                    balanceResolution = preBr
                )
            }
        }
        val seqNs = measureNanoTime {
            repeat(5) {
                PaymentSequenceResolver.resolve(data.payments, data.schedules, data.installments, data.collections, emptyList())
            }
        }
        val preSeq = PaymentSequenceResolver.resolve(data.payments, data.schedules, data.installments, data.collections, emptyList())
        val reportsNs = measureNanoTime {
            repeat(5) {
                ReportsAnalyticsEngine.build(
                    properties = data.properties,
                    units = data.units,
                    tenants = data.tenants,
                    payments = data.payments,
                    expenses = data.expenses,
                    paymentSchedules = data.schedules,
                    scheduledInstallments = data.installments,
                    paymentCollections = data.collections,
                    legalActions = emptyList(),
                    sequenceResolution = preSeq,
                    filter = ReportPeriodFilter()
                )
            }
        }

        val bootStartNs = System.nanoTime()
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.isUnlocked }
        val bootMs = (System.nanoTime() - bootStartNs) / 1_000_000.0

        // Subscribe to notificationLogsState and wait for full MainViewModel.init completion
        // (status refresh, default templates, contact export template, initial syncAndDispatch)
        val observedNotifLogs = AtomicReference<List<NotificationLogEntity>>(emptyList())
        val notifLogsJob = CoroutineScope(Dispatchers.Main.immediate).launch(
            start = CoroutineStart.UNDISPATCHED
        ) {
            vm.notificationLogsState.collect { logs ->
                observedNotifLogs.set(logs)
            }
        }
        awaitCondition {
            val st = vm.uiState.value
            st.communicationTemplates.isNotEmpty() &&
                st.contactExportTemplates.isNotEmpty() &&
                TimeStatusRefreshHelper.refreshStateFlow.value.lastRefreshedAtMillis > 0L &&
                observedNotifLogs.get().isNotEmpty()
        }
        // Wait until startup financialComputedFlow and uiState pipelines settle completely
        var stablePasses = 0
        var lastRecomputeSeen = vm.financialRecomputeCountForTest.get()
        var lastUiStateSeen = vm.uiState.value
        while (stablePasses < 2) {
            Thread.sleep(75L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val curRecompute = vm.financialRecomputeCountForTest.get()
            val curUiState = vm.uiState.value
            if (curRecompute == lastRecomputeSeen && curUiState == lastUiStateSeen) {
                stablePasses++
            } else {
                lastRecomputeSeen = curRecompute
                lastUiStateSeen = curUiState
                stablePasses = 0
            }
        }

        // Start measuring uiState emissions ONLY after skipping the immediate StateFlow replay
        val uiEmissionsCounter = AtomicInteger(0)
        val initialReplaySkipped = AtomicBoolean(false)
        val baselineFinancialRecompute = vm.financialRecomputeCountForTest.get()
        assertTrue("Expected at least one startup financial computation", baselineFinancialRecompute >= 1)
        val notifJob = CoroutineScope(Dispatchers.Main.immediate).launch(
            start = CoroutineStart.UNDISPATCHED
        ) {
            var skipFirst = true
            vm.uiState.collect {
                if (skipFirst) {
                    skipFirst = false
                    initialReplaySkipped.set(true)
                } else {
                    uiEmissionsCounter.incrementAndGet()
                }
            }
        }
        awaitCondition { initialReplaySkipped.get() }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val notifStartNs = System.nanoTime()
        runBlocking {
            for (i in 1..5) {
                db.notificationLogDao().insertIgnore(
                    NotificationLogEntity(
                        dedupKey = "bench_notif_$i",
                        notificationId = 5000 + i,
                        category = NotificationCategory.RENT_PAYMENT.name,
                        title = "Reminder $i",
                        body = "Body $i",
                        targetRoute = NavRoutes.DASHBOARD,
                        triggerAtMillis = 1_750_000_000_000L,
                        deliveredAtMillis = 1_750_000_000_000L
                    )
                )
            }
        }
        awaitCondition {
            val logs = observedNotifLogs.get()
            (1..5).all { i -> logs.any { it.dedupKey == "bench_notif_$i" && !it.isRead } }
        }

        runBlocking {
            db.notificationLogDao().markReadByDedupKey("bench_notif_1")
            db.notificationLogDao().updateContentAndResetDelivery(
                dedupKey = "bench_notif_2",
                title = "Updated Reminder 2",
                body = "Updated Body 2",
                targetRoute = NavRoutes.DASHBOARD,
                targetEntityId = null,
                triggerAtMillis = 1_750_000_100_000L,
                deliveredAt = 1_750_000_100_000L
            )
        }
        awaitCondition {
            val logs = observedNotifLogs.get()
            logs.any { it.dedupKey == "bench_notif_1" && it.isRead } &&
                logs.any { it.dedupKey == "bench_notif_2" && it.title == "Updated Reminder 2" }
        }

        runBlocking {
            db.notificationLogDao().deleteByDedupKey("bench_notif_1")
            db.notificationLogDao().deleteByDedupPrefix("bench_notif_")
        }
        awaitCondition {
            observedNotifLogs.get().none { it.dedupKey.startsWith("bench_notif_") }
        }

        Thread.sleep(150L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val notifElapsedMs = (System.nanoTime() - notifStartNs) / 1_000_000.0
        val uiEmissionsOnNotif = uiEmissionsCounter.get()
        assertEquals(0, uiEmissionsOnNotif)
        assertEquals(
            "Notification log mutations must never trigger financial recomputations",
            baselineFinancialRecompute,
            vm.financialRecomputeCountForTest.get()
        )

        // Measure immediate UI reflection on FIFO 3000 SAR rent receipt against 2400 SAR installment
        // Keep the same uiState collector attached to prove real financial mutations ARE still observed.
        val targetTenant = data.tenants.first()
        val openInstallmentsBefore = data.installments
            .filter { it.tenantId == targetTenant.id && it.collectedHalalas == 0L }
            .sortedBy { it.dueDateMillis }
        val firstOpenInst = openInstallmentsBefore[0]
        val secondOpenInst = openInstallmentsBefore[1]
        val initialCollected = vm.uiState.value.metrics.totalCollected

        val saveDone = AtomicBoolean(false)
        val mutStartNs = System.nanoTime()
        vm.savePayment(
            PaymentEntity(
                receiptNumber = "REC-BENCH-FIFO",
                tenantId = targetTenant.id,
                tenantNameSnapshot = targetTenant.fullName,
                propertyId = targetTenant.propertyId,
                unitId = targetTenant.unitId,
                category = PaymentCategory.RENT.name,
                amount = 3000.0,
                dueDateMillis = firstOpenInst.dueDateMillis,
                paidDateMillis = System.currentTimeMillis(),
                status = PaymentStatus.PAID.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            ),
            onCompleted = { saveDone.set(true) }
        )
        awaitCondition {
            if (!saveDone.get()) return@awaitCondition false
            val st = vm.uiState.value
            val i1 = st.scheduledInstallments.find { it.id == firstOpenInst.id }
            val i2 = st.scheduledInstallments.find { it.id == secondOpenInst.id }
            i1?.collectedHalalas == 240_000L &&
                i1.status == InstallmentStatus.PAID.name &&
                i2?.collectedHalalas == 60_000L &&
                i2.status == InstallmentStatus.PARTIALLY_PAID.name &&
                st.metrics.totalCollected > initialCollected + 2999.0 &&
                uiEmissionsCounter.get() > 0 &&
                vm.financialRecomputeCountForTest.get() > baselineFinancialRecompute
        }
        val mutMs = (System.nanoTime() - mutStartNs) / 1_000_000.0
        val uiEmissionsAfterFinancialMutation = uiEmissionsCounter.get()
        val financialRecomputesAfterMutation = vm.financialRecomputeCountForTest.get() - baselineFinancialRecompute
        notifJob.cancel()
        notifLogsJob.cancel()

        println(
            "PHASE52_METRIC " +
                "bootMs=${"%.2f".format(bootMs)} " +
                "balanceResolveAvgMs=${"%.2f".format(balanceNs / 5_000_000.0)} " +
                "heroSummaryAvgMs=${"%.2f".format(heroNs / 5_000_000.0)} " +
                "seqResolveAvgMs=${"%.2f".format(seqNs / 5_000_000.0)} " +
                "reportsBuildAvgMs=${"%.2f".format(reportsNs / 5_000_000.0)} " +
                "uiEmissionsOnNotif=$uiEmissionsOnNotif " +
                "uiEmissionsAfterFinMut=$uiEmissionsAfterFinancialMutation " +
                "finRecomputeDeltaOnNotif=0 " +
                "finRecomputeDeltaOnFinMut=$financialRecomputesAfterMutation " +
                "notifElapsedMs=${"%.2f".format(notifElapsedMs)} " +
                "fifoMutToUiMs=${"%.2f".format(mutMs)}"
        )
    }

    @Test
    fun `financialRecomputeCount_isZero_whenNonFinancialTablesChange`() {
        seedHeavyPortfolio(propertyCount = 2, unitsPerProperty = 4, monthsPerTenant = 6)
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady && vm.uiState.value.isUnlocked }
        // Let startup init settle completely
        Thread.sleep(300L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val initialRecomputeCount = vm.financialRecomputeCountForTest.get()
        assertTrue(initialRecomputeCount >= 1)

        val today = RiyadhDate.today()
        runBlocking {
            db.notificationLogDao().insertIgnore(
                NotificationLogEntity(
                    dedupKey = "nonfin_notif_1",
                    notificationId = 9001,
                    category = NotificationCategory.TASK_REMINDER.name,
                    title = "NonFin Notif",
                    body = "Body",
                    targetRoute = NavRoutes.DASHBOARD,
                    triggerAtMillis = 1_750_000_000_000L,
                    deliveredAtMillis = 1_750_000_000_000L
                )
            )
            db.formDraftDao().insertDraft(
                FormDraftEntity(
                    draftUuid = "draft-nonfin-1",
                    formType = "EXPENSE",
                    displayTitle = "Draft Expense",
                    payloadJson = "{\"amount\":\"250\"}",
                    status = "ACTIVE"
                )
            )
            db.taskEventDao().insertTask(
                TaskEventEntity(
                    title = "مهمة غير مالية",
                    category = TaskCategory.GENERAL.name,
                    dueDateMillis = today.plusDays(1).toNoonMillis(),
                    isCompleted = false
                )
            )
            db.communicationTemplateDao().insertTemplate(
                CommunicationTemplateEntity(
                    title = "قالب جديد",
                    category = TemplateCategory.RENT_REMINDER.name,
                    body = "محتوى"
                )
            )
            db.marketingLeadDao().insertLead(
                MarketingLeadEntity(
                    fullName = "عميل محتمل",
                    primaryPhone = "0550000001"
                )
            )
        }

        // Tasks & templates & drafts reflect in MainUiState cleanly without recomputing financials!
        awaitCondition {
            val st = vm.uiState.value
            st.tasks.any { it.title == "مهمة غير مالية" } &&
                st.activeDrafts.any { it.draftUuid == "draft-nonfin-1" } &&
                st.communicationTemplates.any { it.title == "قالب جديد" } &&
                st.marketingLeads.any { it.fullName == "عميل محتمل" }
        }
        Thread.sleep(150L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            "Non-financial changes must NEVER recompute financial pipelines",
            initialRecomputeCount,
            vm.financialRecomputeCountForTest.get()
        )
    }

    @Test
    fun `immediateUiConsistency_acrossAllFinancialAndContractMutations_andComposeScreens`() {
        val today = RiyadhDate.today()
        val propId: Long
        val unit1Id: Long
        val unit2Id: Long
        val tenant1Id: Long
        val inst1Id: Long
        val inst2Id: Long
        val inst3Id: Long
        val feeClaimId: Long
        val cancellableClaimId: Long

        runBlocking {
            propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج التجربة", location = "الرياض"))
            unit1Id = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "A1", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 2400.0)
            )
            unit2Id = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "A2", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 3000.0)
            )
            val leaseStart = today.minusDays(30).toStartOfDayMillis()
            val leaseEnd = today.plusDays(330).toEndOfDayMillis()
            tenant1Id = db.tenantDao().insertTenant(
                TenantEntity(
                    fullName = "مستأجر الاختبار المتسق",
                    primaryPhone = "0551112233",
                    propertyId = propId,
                    unitId = unit1Id,
                    leaseStartMillis = leaseStart,
                    leaseEndMillis = leaseEnd,
                    rentAmount = 2400.0,
                    paymentCycle = PaymentCycle.MONTHLY.name,
                    isActive = true
                )
            )
            val schId = db.paymentScheduleDao().insertSchedule(
                PaymentScheduleEntity(
                    scheduleKey = "SCH-MUT-1",
                    tenantId = tenant1Id,
                    propertyId = propId,
                    unitId = unit1Id,
                    cycle = PaymentCycle.MONTHLY.name,
                    leaseStartMillis = leaseStart,
                    leaseEndMillis = leaseEnd,
                    baseAmountHalalas = 240_000L,
                    anchorDayOfMonth = today.dayOfMonth,
                    totalScheduledHalalas = 720_000L,
                    planSequence = 1,
                    isActive = true
                )
            )
            suspend fun insertInst(idx: Int, d: RiyadhDate): Long {
                val payId = db.paymentDao().insertPayment(
                    PaymentEntity(
                        receiptNumber = "SCH-REC-$idx",
                        tenantId = tenant1Id,
                        tenantNameSnapshot = "مستأجر الاختبار المتسق",
                        propertyId = propId,
                        propertyNameSnapshot = "برج التجربة",
                        unitId = unit1Id,
                        unitNumberSnapshot = "A1",
                        category = PaymentCategory.RENT.name,
                        amount = 2400.0,
                        dueDateMillis = d.toNoonMillis(),
                        status = if (d < today) PaymentStatus.OVERDUE.name else PaymentStatus.PENDING.name,
                        scheduleId = schId,
                        installmentCode = "$idx/3"
                    )
                )
                val iid = db.scheduledInstallmentDao().insertInstallment(
                    ScheduledInstallmentEntity(
                        installmentKey = "SCH-MUT-1#$idx",
                        scheduleId = schId,
                        scheduleKey = "SCH-MUT-1",
                        tenantId = tenant1Id,
                        propertyId = propId,
                        unitId = unit1Id,
                        tenantNameSnapshot = "مستأجر الاختبار المتسق",
                        propertyNameSnapshot = "برج التجربة",
                        unitNumberSnapshot = "A1",
                        periodIndex = idx,
                        category = PaymentCategory.RENT.name,
                        title = "القسط $idx",
                        dueDateIso = d.toIsoDate(),
                        dueDateMillis = d.toNoonMillis(),
                        periodStartMillis = d.toStartOfDayMillis(),
                        periodEndMillis = d.toEndOfDayMillis(),
                        expectedHalalas = 240_000L,
                        collectedHalalas = 0L,
                        status = if (d < today) InstallmentStatus.OVERDUE.name else InstallmentStatus.SCHEDULED.name,
                        approvalState = InstallmentApprovalState.CONFIRMED.name,
                        legacyPaymentId = payId
                    )
                )
                val existingPay = db.paymentDao().getPaymentsForTenantOnce(tenant1Id).first { it.id == payId }
                db.paymentDao().updatePayment(existingPay.copy(installmentId = iid))
                return iid
            }
            inst1Id = insertInst(1, today.minusDays(5))
            inst2Id = insertInst(2, today.plusDays(1))
            inst3Id = insertInst(3, today.plusDays(31))

            feeClaimId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "FEE-OPEN-1",
                    tenantId = tenant1Id,
                    tenantNameSnapshot = "مستأجر الاختبار المتسق",
                    propertyId = propId,
                    propertyNameSnapshot = "برج التجربة",
                    unitId = unit1Id,
                    unitNumberSnapshot = "A1",
                    category = PaymentCategory.OTHER_FEE.name,
                    amount = 500.0,
                    dueDateMillis = today.toNoonMillis(),
                    status = PaymentStatus.PENDING.name
                )
            )
            cancellableClaimId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "CLAIM-CANCEL-1",
                    tenantId = tenant1Id,
                    tenantNameSnapshot = "مستأجر الاختبار المتسق",
                    propertyId = propId,
                    propertyNameSnapshot = "برج التجربة",
                    unitId = unit1Id,
                    unitNumberSnapshot = "A1",
                    category = PaymentCategory.OTHER_FEE.name,
                    amount = 300.0,
                    dueDateMillis = today.toNoonMillis(),
                    status = PaymentStatus.PENDING.name
                )
            )
        }

        val vm = createViewModel()
        awaitCondition {
            vm.uiState.value.isReady &&
                vm.uiState.value.isUnlocked &&
                vm.uiState.value.scheduledInstallments.size == 3
        }

        var activeTab by mutableIntStateOf(0) // 0=TenantDetail, 1=Tenants, 2=Hero
        composeTestRule.setContent {
            EmeraldEstateTheme {
                val st by vm.uiState.collectAsStateWithLifecycle()
                Column {
                    when (activeTab) {
                        0 -> TenantDetailScreen(
                            tenantId = tenant1Id,
                            uiState = st,
                            onCopyDocumentUri = { _, _, _ -> },
                            onUpdateTenant = {},
                            onEditTenant = {},
                            onRenewContract = { _, _, _ -> },
                            onVacateUnitWithReason = { _, _, _ -> },
                            onDeleteTenant = {},
                            onMarkPaymentPaid = { vm.markPaymentPaid(it) },
                            onExportSingleReceiptPdf = { _, _ -> },
                            onAddPaymentForTenant = {},
                            onBack = {},
                            onRevertPayment = { p, r, cb -> vm.revertPayment(p, r, cb) }
                        )
                        1 -> TenantsScreen(
                            uiState = st,
                            onAddTenantClick = {},
                            onOpenTenantDetail = {}
                        )
                        2 -> HeroFinancialOverviewCard(
                            metrics = st.metrics,
                            payments = st.payments,
                            collections = st.paymentCollectionTransactions,
                            installments = st.scheduledInstallments,
                            balanceResolution = st.balanceResolution,
                            currency = st.settings.currencySymbol,
                            isEn = false,
                            colors = com.example.ui.theme.AppColors.current,
                            onOpenFinancials = {}
                        )
                        3 -> FinancialsScreen(
                            uiState = st,
                            onAddPaymentClick = {},
                            onAddExpenseClick = {},
                            onMarkPaid = { vm.markPaymentPaid(it) },
                            onMarkExpensePaid = {},
                            onDeleteExpense = {},
                            onExportSingleReceiptPdf = { _, _ -> },
                            onRevertPayment = { p, r, cb -> vm.revertPayment(p, r, cb) },
                            onAllocateUnallocatedCollection = { txId, iId ->
                                vm.allocateUnallocatedCollectionToInstallment(txId, iId, today)
                            },
                            onCancelUnpaidClaim = { p, r, cb -> vm.cancelUnpaidClaim(p, r, cb) }
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        // Scroll TenantDetail LazyColumn to the schedule progress pill and verify 0/3 initially
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("tenant_detail_schedule_progress_pill"))
        composeTestRule.onNode(
            hasTestTag("tenant_detail_schedule_progress_pill") and hasAnyDescendant(hasText("0/3"))
        ).assertIsDisplayed()

        // 1) savePayment 3,000 SAR rent receipt -> FIFO 2,400 PAID on inst1 + 600 PARTIALLY_PAID on inst2
        val fifoDone = AtomicBoolean(false)
        vm.savePayment(
            PaymentEntity(
                receiptNumber = "REC-FIFO-3000",
                tenantId = tenant1Id,
                tenantNameSnapshot = "مستأجر الاختبار المتسق",
                propertyId = propId,
                unitId = unit1Id,
                category = PaymentCategory.RENT.name,
                amount = 3000.0,
                dueDateMillis = today.toNoonMillis(),
                paidDateMillis = today.toNoonMillis(),
                status = PaymentStatus.PAID.name,
                sourceSystem = ReceiptProvenance.SOURCE_DIRECT_RENT_RECEIPT
            ),
            onCompleted = { fifoDone.set(true) }
        )
        awaitCondition {
            val st = vm.uiState.value
            val i1 = st.scheduledInstallments.find { it.id == inst1Id }
            val i2 = st.scheduledInstallments.find { it.id == inst2Id }
            fifoDone.get() &&
                i1?.collectedHalalas == 240_000L &&
                i1.status == InstallmentStatus.PAID.name &&
                i2?.collectedHalalas == 60_000L &&
                i2.status == InstallmentStatus.PARTIALLY_PAID.name &&
                st.tenantScheduleProgressById[tenant1Id] == (1 to 3)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("tenant_detail_schedule_progress_pill"))
        composeTestRule.onNode(
            hasTestTag("tenant_detail_schedule_progress_pill") and hasAnyDescendant(hasText("1/3"))
        ).assertIsDisplayed()

        // Check TenantsScreen O(1) progress updates immediately too
        activeTab = 1
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("1/3").fetchSemanticsNodes().isNotEmpty())

        // Check HeroFinancialOverviewCard reflects collectedTotal immediately
        activeTab = 2
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_header_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hero_main_amount").assertIsDisplayed()
        assertEquals(3000.0, vm.uiState.value.metrics.totalCollected, 0.01)

        // 2) markPaymentPaid on feeClaimId -> immediate UI state reflection
        val feeEntity = vm.uiState.value.payments.first { it.id == feeClaimId }
        vm.markPaymentPaid(feeEntity)
        awaitCondition {
            val st = vm.uiState.value
            st.payments.firstOrNull { it.id == feeClaimId }?.statusEnum == PaymentStatus.PAID &&
                st.metrics.totalCollected == 3500.0
        }

        // 3) revertPayment on paid fee -> immediate UI state reflection back to REVERSED
        val paidFee = vm.uiState.value.payments.first { it.id == feeClaimId }
        val revertDone = AtomicBoolean(false)
        vm.revertPayment(paidFee, "اختبار التراجع الفوري") { revertDone.set(true) }
        awaitCondition {
            val st = vm.uiState.value
            revertDone.get() &&
                st.payments.firstOrNull { it.id == feeClaimId }?.statusEnum == PaymentStatus.REVERSED &&
                st.metrics.totalCollected == 3000.0
        }

        // 4) confirmUnifiedPayment on inst3 (remaining 2400 -> pay 2400) -> immediate UI reflection
        val inst3Claim = vm.uiState.value.payments.first { it.installmentId == inst3Id }
        val unifiedDone = AtomicBoolean(false)
        vm.confirmUnifiedPayment(
            sourcePayments = listOf(inst3Claim),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = 2400.0,
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            notes = "سداد موحد",
            onCompleted = { unifiedDone.set(true) }
        )
        awaitCondition {
            val st = vm.uiState.value
            val i3 = st.scheduledInstallments.find { it.id == inst3Id }
            unifiedDone.get() &&
                i3?.collectedHalalas == 240_000L &&
                i3.status == InstallmentStatus.PAID.name &&
                st.metrics.totalCollected == 5400.0
        }

        // 5) cancelUnpaidClaim -> immediate UI suppression
        val openCancelClaim = vm.uiState.value.payments.first { it.id == cancellableClaimId }
        val cancelDone = AtomicBoolean(false)
        vm.cancelUnpaidClaim(openCancelClaim, "مطالبة ملغاة للاختبار", onCompleted = { cancelDone.set(true) })
        awaitCondition {
            val st = vm.uiState.value
            cancelDone.get() &&
                st.payments.none { it.id == cancellableClaimId }
        }

        // 6) allocateUnallocatedCollectionToInstallment -> immediate allocation on inst2
        val unallocTxId = runBlocking {
            db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "UNALLOC-TEST-TX-1",
                    installmentId = null,
                    tenantId = tenant1Id,
                    propertyId = propId,
                    unitId = unit1Id,
                    receiptNumber = "REC-UNALLOC-900",
                    amountHalalas = 90_000L,
                    paymentMethod = PaymentMethod.CASH.name,
                    collectedAtMillis = today.toNoonMillis(),
                    allocationStatus = CollectionAllocationStatus.UNALLOCATED_REVIEW.name,
                    allocatedAtMillis = null
                )
            )
        }
        awaitCondition {
            vm.uiState.value.paymentCollectionTransactions.any { it.id == unallocTxId }
        }
        vm.allocateUnallocatedCollectionToInstallment(unallocTxId, inst2Id, today)
        awaitCondition {
            val st = vm.uiState.value
            val i2 = st.scheduledInstallments.find { it.id == inst2Id }
            val tx = st.paymentCollectionTransactions.find { it.id == unallocTxId }
            tx?.allocationStatus == CollectionAllocationStatus.ALLOCATED.name &&
                i2?.collectedHalalas == 150_000L
        }

        // 7) renewTenantContract + vacateTenantUnit + saveTenant -> immediate UI state reflection
        val t1Before = vm.uiState.value.tenants.first { it.id == tenant1Id }
        val newLeaseEnd = t1Before.leaseEndMillis + 180L * 86_400_000L
        vm.renewTenantContract(t1Before, newLeaseEnd, 2600.0)
        awaitCondition {
            val t = vm.uiState.value.tenants.first { it.id == tenant1Id }
            t.leaseEndMillis == newLeaseEnd && t.rentAmount == 2600.0
        }

        val t1Renewed = vm.uiState.value.tenants.first { it.id == tenant1Id }
        vm.vacateTenantUnit(t1Renewed, "انتهاء العقد", applyFee = false)
        awaitCondition {
            val st = vm.uiState.value
            val t = st.tenants.first { it.id == tenant1Id }
            val u = st.units.first { it.id == unit1Id }
            !t.isActive && u.statusEnum == UnitStatus.VACANT
        }

        val tenant2Saved = AtomicBoolean(false)
        vm.saveTenant(
            tenant = TenantEntity(
                fullName = "مستأجر جديد فوري",
                primaryPhone = "0559998877",
                propertyId = propId,
                unitId = unit2Id,
                leaseStartMillis = today.toStartOfDayMillis(),
                leaseEndMillis = today.plusDays(365).toEndOfDayMillis(),
                rentAmount = 3000.0,
                paymentCycle = PaymentCycle.MONTHLY.name,
                isActive = true
            ),
            customItems = emptyList(),
            generateInitialPayments = true,
            firstDueDateMillis = today.toNoonMillis(),
            onSaved = { if (it) tenant2Saved.set(true) }
        )
        awaitCondition {
            tenant2Saved.get() &&
                vm.uiState.value.tenants.any { it.fullName == "مستأجر جديد فوري" } &&
                vm.uiState.value.units.first { it.id == unit2Id }.statusEnum == UnitStatus.OCCUPIED
        }
    }

    @Test
    fun `notificationScheduler_cancelsAllManagedCategoriesOnDisableAndPrunesStale_whilePreservingTestLogs`() = runBlocking {
        val categories = listOf(
            NotificationCategory.RENT_PAYMENT,
            NotificationCategory.CONTRACT_EXPIRY,
            NotificationCategory.TASK_REMINDER,
            NotificationCategory.MAINTENANCE
        )
        val managedIds = categories.mapIndexed { idx, cat ->
            val nid = 6100 + idx
            db.notificationLogDao().insertIgnore(
                NotificationLogEntity(
                    dedupKey = "managed_${cat.name}_$idx",
                    notificationId = nid,
                    category = cat.name,
                    title = "Managed ${cat.name}",
                    body = "Body",
                    targetRoute = NavRoutes.DASHBOARD,
                    triggerAtMillis = 1_750_000_000_000L,
                    deliveredAtMillis = 1_750_000_000_000L,
                    systemDelivered = true
                )
            )
            nid
        }
        val testNotifId = 6999
        db.notificationLogDao().insertIgnore(
            NotificationLogEntity(
                dedupKey = "test_notification_123",
                notificationId = testNotifId,
                category = NotificationCategory.RENT_PAYMENT.name,
                title = "Test Diag",
                body = "Body",
                targetRoute = NavRoutes.DASHBOARD,
                triggerAtMillis = 1_750_000_000_000L,
                deliveredAtMillis = 1_750_000_000_000L,
                systemDelivered = true
            )
        )

        val cancelledIds = mutableListOf<Int>()
        val fakePoster = object : SystemNotificationPoster {
            override fun postNotification(context: Context, item: ScheduledNotificationItem): Boolean = true
            override fun cancelNotification(context: Context, notificationId: Int) {
                cancelledIds += notificationId
            }
        }

        // Master toggle OFF -> cancels ALL 4 categories, preserves test_notification_*
        settingsStore.updateNotificationPreferences(
            notificationsEnabled = false,
            notifyRentDue = true,
            notifyContractExpiry = true,
            notifyTasks = true,
            notifyMaintenance = true,
            rentReminderDaysBefore = 3,
            contractReminderDaysBefore = 30,
            reminderHourOfDay = 9
        )
        LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "test_disable_all",
            poster = fakePoster,
            database = db,
            settingsStore = settingsStore,
            schedulePlatformAlarm = false,
            skipTimeStatusRefresh = true
        )
        assertTrue("All 4 categories must be cancelled", managedIds.all { it in cancelledIds })
        assertFalse("test_notification_* must not be cancelled", testNotifId in cancelledIds)
        val afterDisable = db.notificationLogDao().getAllLogsOnce()
        assertTrue(afterDisable.filter { !it.dedupKey.startsWith("test_notification_") }.all { !it.systemDelivered })

        // Master toggle ON with empty DB -> stale logs across all 4 categories pruned, test log preserved
        cancelledIds.clear()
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
        LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "test_prune_stale",
            poster = fakePoster,
            database = db,
            settingsStore = settingsStore,
            schedulePlatformAlarm = false,
            skipTimeStatusRefresh = true
        )
        assertTrue("All stale managed categories must be cancelled & pruned", managedIds.all { it in cancelledIds })
        val afterPrune = db.notificationLogDao().getAllLogsOnce()
        assertEquals(listOf("test_notification_123"), afterPrune.map { it.dedupKey })
    }

    @Test
    fun `notificationLogsState_deliversLogsOnlyToCollector_andRepositoryStartupFastPathsSkipUnnecessaryWrites`() {
        val vm = createViewModel()
        awaitCondition { vm.uiState.value.isReady }

        var collectedLogs = emptyList<NotificationLogEntity>()
        val collectJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            vm.notificationLogsState.collect { collectedLogs = it }
        }
        runBlocking {
            db.notificationLogDao().insertIgnore(
                NotificationLogEntity(
                    dedupKey = "sheet_log_1",
                    notificationId = 7101,
                    category = NotificationCategory.RENT_PAYMENT.name,
                    title = "إشعار السجل",
                    body = "تفاصيل الإشعار",
                    targetRoute = NavRoutes.DASHBOARD,
                    triggerAtMillis = 1_750_000_000_000L,
                    deliveredAtMillis = 1_750_000_000_000L
                )
            )
        }
        awaitCondition { collectedLogs.any { it.dedupKey == "sheet_log_1" } }
        assertTrue("MainUiState must stay free of notificationLogs", vm.uiState.value.notificationLogs.isEmpty())

        composeTestRule.setContent {
            EmeraldEstateTheme {
                NotificationsSheet(
                    uiState = vm.uiState.value,
                    notificationLogs = collectedLogs,
                    onDismiss = {},
                    onOpenFinancials = {},
                    onOpenArchive = {},
                    onOpenProperties = {},
                    onMarkNotificationRead = {},
                    onMarkAllRead = {},
                    onDismissLog = {}
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(15_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithText("إشعار السجل", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("إشعار السجل", substring = true).performScrollTo().assertIsDisplayed()
        collectJob.cancel()

        // Startup read-only fast paths verify
        runBlocking {
            val cleanReport = repo.reclassifyLegacyFeeBondsSafely()
            assertEquals(0, cleanReport.reclassifiedCount)
            assertEquals(0, cleanReport.clearedCodeCount)

            db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "LEG-FEE-1",
                    tenantNameSnapshot = "مستأجر قديم",
                    category = PaymentCategory.RENT.name,
                    amount = 200.0,
                    dueDateMillis = RiyadhDate.today().toNoonMillis(),
                    status = PaymentStatus.PAID.name,
                    installmentCode = "1/1",
                    notes = "عمولة سعي المكتب"
                )
            )
            val updatedReport = repo.reclassifyLegacyFeeBondsSafely()
            assertEquals(1, updatedReport.reclassifiedCount)

            // Seed default contact export template once, then verify idempotent fast-path
            repo.seedDefaultContactExportTemplateIfEmpty("ar")
            val countAfterFirst = db.contactExportTemplateDao().getAllTemplatesOnce().size
            assertEquals(1, countAfterFirst)
            repo.seedDefaultContactExportTemplateIfEmpty("ar")
            assertEquals(1, db.contactExportTemplateDao().getAllTemplatesOnce().size)
        }
    }

    @Test
    fun `reportsAnalyticsEngine_reusingPrecomputedBalanceResolution_matchesFullCompute`() {
        val data = seedHeavyPortfolio(propertyCount = 2, unitsPerProperty = 5, monthsPerTenant = 6)
        val seq = PaymentSequenceResolver.resolve(data.payments, data.schedules, data.installments, data.collections, emptyList())
        val br = PaymentClaimBalanceResolver.resolve(data.installments, data.payments, data.collections)

        val baseline = ReportsAnalyticsEngine.build(
            properties = data.properties,
            units = data.units,
            tenants = data.tenants,
            payments = data.payments,
            expenses = data.expenses,
            paymentSchedules = data.schedules,
            scheduledInstallments = data.installments,
            paymentCollections = data.collections,
            legalActions = emptyList(),
            sequenceResolution = seq,
            filter = ReportPeriodFilter()
        )
        val precomputed = ReportsAnalyticsEngine.build(
            properties = data.properties,
            units = data.units,
            tenants = data.tenants,
            payments = data.payments,
            expenses = data.expenses,
            paymentSchedules = data.schedules,
            scheduledInstallments = data.installments,
            paymentCollections = data.collections,
            legalActions = emptyList(),
            sequenceResolution = seq,
            filter = ReportPeriodFilter(),
            precomputedBalanceResolution = br
        )
        assertEquals(baseline.kpis.grossCashInflowTotal, precomputed.kpis.grossCashInflowTotal, 0.001)
        assertEquals(baseline.kpis.collectedTotal, precomputed.kpis.collectedTotal, 0.001)
        assertEquals(baseline.kpis.otherOperatingCollectedTotal, precomputed.kpis.otherOperatingCollectedTotal, 0.001)
        assertEquals(baseline.kpis.pendingTotal, precomputed.kpis.pendingTotal, 0.001)
        assertEquals(baseline.kpis.overdueTotal, precomputed.kpis.overdueTotal, 0.001)
        assertEquals(baseline.kpis.netProfit, precomputed.kpis.netProfit, 0.001)
        assertEquals(baseline.kpis.rentCollectedTotal, precomputed.kpis.rentCollectedTotal, 0.001)
    }
}
