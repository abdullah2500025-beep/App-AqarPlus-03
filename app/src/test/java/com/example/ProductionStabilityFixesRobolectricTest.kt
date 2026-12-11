package com.example

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationLogEntity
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
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.legal.LegalLinkBadgeState
import com.example.domain.legal.LegalLinkLookup
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.payments.TimeStatusRefreshHelper
import com.example.domain.reports.AgingBucket
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.notifications.AndroidSystemNotificationPoster
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.NotificationAlarmReceiver
import com.example.notifications.NotificationChannelHelper
import com.example.notifications.ScheduledNotificationItem
import com.example.ui.MainViewModel
import com.example.ui.components.NavRoutes
import com.example.ui.screens.LegalLinkStatusBadge
import com.example.ui.screens.PaymentConfirmationSheet
import com.example.ui.theme.EmeraldEstateTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class ProductionStabilityFixesRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repository: PropertyRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsStore = SettingsDataStore(context)
        repository = PropertyRepository(
            context = context,
            database = db,
            settingsDataStore = settingsStore
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `1 rent due-date refresh upgrades stale pending payments and installments and reports align`() = runBlocking {
        val now = System.currentTimeMillis()
        val threeDaysAgo = now - 3L * 86_400_000L
        val tomorrow = now + 86_400_000L

        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج النخيل", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "101", rentAmount = 24000.0))
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "سعد الحربي",
                primaryPhone = "0550001111",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = threeDaysAgo - 30L * 86_400_000L,
                leaseEndMillis = now + 300L * 86_400_000L,
                rentAmount = 24000.0
            )
        )

        val overduePayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-PAST-1",
                tenantId = tenantId,
                tenantNameSnapshot = "سعد الحربي",
                propertyId = propId,
                propertyNameSnapshot = "برج النخيل",
                unitId = unitId,
                unitNumberSnapshot = "101",
                amount = 2000.0,
                dueDateMillis = threeDaysAgo,
                status = PaymentStatus.PENDING.name
            )
        )
        val paidPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-PAID-2",
                tenantId = tenantId,
                tenantNameSnapshot = "سعد الحربي",
                propertyId = propId,
                propertyNameSnapshot = "برج النخيل",
                unitId = unitId,
                unitNumberSnapshot = "101",
                amount = 2000.0,
                dueDateMillis = threeDaysAgo,
                paidDateMillis = threeDaysAgo,
                status = PaymentStatus.PAID.name
            )
        )
        val todayPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-TODAY-3",
                tenantId = tenantId,
                tenantNameSnapshot = "سعد الحربي",
                propertyId = propId,
                propertyNameSnapshot = "برج النخيل",
                unitId = unitId,
                unitNumberSnapshot = "101",
                amount = 2000.0,
                dueDateMillis = now,
                status = PaymentStatus.PENDING.name
            )
        )

        val scheduleId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "sched_1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = threeDaysAgo - 30L * 86_400_000L,
                leaseEndMillis = now + 300L * 86_400_000L,
                baseAmountHalalas = 200_000L,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 600_000L
            )
        )
        val instPastId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "inst_past",
                scheduleId = scheduleId,
                scheduleKey = "sched_1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                periodIndex = 1,
                dueDateMillis = threeDaysAgo,
                periodStartMillis = threeDaysAgo,
                periodEndMillis = threeDaysAgo + 86_400_000L,
                expectedHalalas = 200_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name
            )
        )
        val instTodayId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "inst_today",
                scheduleId = scheduleId,
                scheduleKey = "sched_1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                periodIndex = 2,
                dueDateMillis = now,
                periodStartMillis = now,
                periodEndMillis = tomorrow,
                expectedHalalas = 200_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name
            )
        )
        val instCancelledId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "inst_cancelled",
                scheduleId = scheduleId,
                scheduleKey = "sched_1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                periodIndex = 3,
                dueDateMillis = threeDaysAgo,
                periodStartMillis = threeDaysAgo,
                periodEndMillis = now,
                expectedHalalas = 200_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.CANCELLED.name
            )
        )

        val updatedCount = TimeStatusRefreshHelper.refreshTimeDependentStatuses(db, now)
        assertTrue(updatedCount >= 3)

        val allPaymentsAfterRefresh = db.paymentDao().getAllPaymentsOnce()
        assertEquals(PaymentStatus.OVERDUE.name, allPaymentsAfterRefresh.find { it.id == overduePayId }?.status)
        assertEquals(PaymentStatus.PAID.name, allPaymentsAfterRefresh.find { it.id == paidPayId }?.status)
        assertEquals(PaymentStatus.PENDING.name, allPaymentsAfterRefresh.find { it.id == todayPayId }?.status)

        assertEquals(InstallmentStatus.OVERDUE.name, db.scheduledInstallmentDao().getByIdOnce(instPastId)?.status)
        assertEquals(InstallmentStatus.DUE.name, db.scheduledInstallmentDao().getByIdOnce(instTodayId)?.status)
        assertEquals(InstallmentStatus.CANCELLED.name, db.scheduledInstallmentDao().getByIdOnce(instCancelledId)?.status)

        val snapshot = ReportsAnalyticsEngine.build(
            properties = db.propertyDao().getAllPropertiesOnce(),
            units = db.unitDao().getAllUnitsOnce(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            payments = allPaymentsAfterRefresh,
            expenses = emptyList(),
            paymentSchedules = db.paymentScheduleDao().getAllSchedulesOnce(),
            scheduledInstallments = db.scheduledInstallmentDao().getAllInstallmentsOnce(),
            paymentCollections = emptyList(),
            legalActions = emptyList(),
            sequenceResolution = PaymentSequenceResolution(
                paymentSequenceById = emptyMap(),
                installmentSequenceById = emptyMap(),
                tenantProgressById = emptyMap()
            )
        )
        assertEquals(2000.0, snapshot.kpis.overdueTotal, 0.01)
        assertEquals(2000.0, snapshot.kpis.pendingTotal, 0.01)
        assertEquals(2000.0, snapshot.kpis.collectedTotal, 0.01)

        // Due-today pending item stays in NOT_DUE_YET bucket (not DAYS_0_30)
        val notDueBucket = snapshot.agingBuckets.first { it.bucket == AgingBucket.NOT_DUE_YET }
        val days0to30Bucket = snapshot.agingBuckets.first { it.bucket == AgingBucket.DAYS_0_30 }
        assertEquals(1, notDueBucket.paymentsCount)
        assertEquals(1, days0to30Bucket.paymentsCount)

        // CANCELLED installment excluded from active installment plan count (2 active: instPast + instToday)
        assertEquals(1, snapshot.installmentPlans.size)
        assertEquals(2, snapshot.installmentPlans.first().totalInstallments)
        assertEquals(1, snapshot.installmentPlans.first().overdueCount)
        assertEquals(1, snapshot.installmentPlans.first().scheduledOrDueTodayCount)
    }

    @Test
    fun `2 financial confirmation sheet clears loading on confirm error and viewModel notifies onError`() {
        val samplePayment = PaymentEntity(
            id = 77L,
            receiptNumber = "REC-ERR-77",
            tenantNameSnapshot = "خالد",
            amount = 1500.0,
            dueDateMillis = System.currentTimeMillis(),
            status = PaymentStatus.PENDING.name
        )

        var errorEventState by mutableStateOf<Pair<Long, String>?>(null)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PaymentConfirmationSheet(
                    payments = listOf(samplePayment),
                    currency = "SAR",
                    settings = CompanySettings(languageCode = "en"),
                    onDismiss = {},
                    onConfirm = { _, _, _, _, _, _, _ ->
                        // Intentionally keep caller awaiting completion; error event arrives next
                    },
                    confirmErrorEvent = errorEventState
                )
            }
        }

        composeTestRule.onNodeWithTag("payment_confirm_submit_button").performClick()
        errorEventState = 1001L to "Simulated confirmation failure"
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Simulated confirmation failure").assertIsDisplayed()

        // Also check MainViewModel.confirmUnifiedPayment triggers onError for empty list
        val vm = MainViewModel(context)
        var capturedError: String? = null
        vm.confirmUnifiedPayment(
            sourcePayments = emptyList(),
            extraItems = emptyList(),
            isPartial = false,
            paidAmount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            notes = "",
            onError = { capturedError = it }
        )
        assertNotNull(capturedError)
    }

    @Test
    fun `3 deleting property and payment cleans up uncollected installments without restrict crash and preserves paid snapshots`() = runBlocking {
        val now = System.currentTimeMillis()
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "مجمع الياسمين", location = "جدة"))
        val unit1Id = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "A1", rentAmount = 30000.0, status = UnitStatus.OCCUPIED.name))
        val unit2Id = db.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "A2", rentAmount = 30000.0, status = UnitStatus.VACANT.name))
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "فهد العتيبي",
                primaryPhone = "0552223333",
                unitId = unit1Id,
                propertyId = propId,
                leaseStartMillis = now - 30L * 86_400_000L,
                leaseEndMillis = now + 335L * 86_400_000L,
                rentAmount = 30000.0,
                isActive = true
            )
        )

        val scheduleId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                scheduleKey = "sched_del",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unit1Id,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = now - 30L * 86_400_000L,
                leaseEndMillis = now + 335L * 86_400_000L,
                baseAmountHalalas = 250_000L,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = 500_000L
            )
        )

        val paidPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-PAID-KEEP",
                tenantId = tenantId,
                tenantNameSnapshot = "فهد العتيبي",
                propertyId = propId,
                propertyNameSnapshot = "مجمع الياسمين",
                unitId = unit1Id,
                unitNumberSnapshot = "A1",
                amount = 2500.0,
                dueDateMillis = now - 5L * 86_400_000L,
                paidDateMillis = now - 2L * 86_400_000L,
                status = PaymentStatus.PAID.name
            )
        )
        val unpaidPayId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-UNPAID-DROP",
                tenantId = tenantId,
                tenantNameSnapshot = "فهد العتيبي",
                propertyId = propId,
                propertyNameSnapshot = "مجمع الياسمين",
                unitId = unit1Id,
                unitNumberSnapshot = "A1",
                amount = 2500.0,
                dueDateMillis = now + 25L * 86_400_000L,
                status = PaymentStatus.PENDING.name
            )
        )

        val paidInstId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "inst_paid_keep",
                scheduleId = scheduleId,
                scheduleKey = "sched_del",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unit1Id,
                periodIndex = 1,
                dueDateMillis = now - 5L * 86_400_000L,
                periodStartMillis = now - 5L * 86_400_000L,
                periodEndMillis = now + 25L * 86_400_000L,
                expectedHalalas = 250_000L,
                collectedHalalas = 250_000L,
                status = InstallmentStatus.PAID.name,
                legacyPaymentId = paidPayId
            )
        )
        val uncollectedInstId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                installmentKey = "inst_unpaid_drop",
                scheduleId = scheduleId,
                scheduleKey = "sched_del",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unit1Id,
                periodIndex = 2,
                dueDateMillis = now + 25L * 86_400_000L,
                periodStartMillis = now + 25L * 86_400_000L,
                periodEndMillis = now + 55L * 86_400_000L,
                expectedHalalas = 250_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.SCHEDULED.name,
                legacyPaymentId = unpaidPayId
            )
        )

        // Collection tx with ON DELETE RESTRICT foreign key referencing prop/installment/payment
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "tx_keep",
                installmentId = paidInstId,
                installmentKey = "inst_paid_keep",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unit1Id,
                tenantNameSnapshot = "فهد العتيبي",
                propertyNameSnapshot = "مجمع الياسمين",
                unitNumberSnapshot = "A1",
                receiptNumber = "REC-PAID-KEEP",
                amountHalalas = 250_000L,
                collectedAtMillis = now - 2L * 86_400_000L,
                legacyPaymentId = paidPayId
            )
        )

        val prop = db.propertyDao().getPropertyById(propId)!!
        val prefixes = repository.deletePropertyCollectingNotificationPrefixes(prop)

        // Uncollected future installment and unpaid demand deleted; paid receipt, collected installment, and collection tx preserved with null property/unit FKs
        assertNull(db.propertyDao().getPropertyById(propId))
        assertNull(db.unitDao().getUnitById(unit1Id))
        assertNull(db.unitDao().getUnitById(unit2Id))
        assertNull(db.scheduledInstallmentDao().getByIdOnce(uncollectedInstId))
        assertNull(db.paymentDao().getAllPaymentsOnce().find { it.id == unpaidPayId })

        val preservedPaidPay = db.paymentDao().getAllPaymentsOnce().find { it.id == paidPayId }
        assertNotNull(preservedPaidPay)
        assertNull(preservedPaidPay?.propertyId)
        assertNull(preservedPaidPay?.unitId)
        assertEquals("مجمع الياسمين", preservedPaidPay?.propertyNameSnapshot)

        val preservedPaidInst = db.scheduledInstallmentDao().getByIdOnce(paidInstId)
        assertNotNull(preservedPaidInst)
        assertNull(preservedPaidInst?.propertyId)
        assertNull(preservedPaidInst?.unitId)

        val preservedTx = db.paymentCollectionDao().getAllCollectionsOnce().single()
        assertNull(preservedTx.propertyId)
        assertNull(preservedTx.unitId)
        assertTrue(prefixes.contains("pay_due_${unpaidPayId}_"))

        // Reversing/deleting a paid payment via legacy deletePayment routes to unified reversal: preserves REVERSED audit records, recomputes installment collected amount, and reopens a clean unpaid claim
        repository.deletePayment(preservedPaidPay!!)
        val reversedPay = db.paymentDao().getAllPaymentsOnce().find { it.id == paidPayId }
        assertEquals(PaymentStatus.REVERSED, reversedPay?.statusEnum)
        assertNull(reversedPay?.paidDateMillis)
        val reversedTx = db.paymentCollectionDao().getAllCollectionsOnce().single()
        assertEquals(com.example.domain.payments.CollectionAllocationStatus.REVERSED.name, reversedTx.allocationStatus)
        val recomputedInst = db.scheduledInstallmentDao().getByIdOnce(paidInstId)!!
        assertEquals(0L, recomputedInst.collectedHalalas)
        val reopenedClaimId = recomputedInst.legacyPaymentId
        assertNotNull(reopenedClaimId)
        assertTrue(reopenedClaimId != paidPayId)
        val reopenedClaim = db.paymentDao().getAllPaymentsOnce().find { it.id == reopenedClaimId }
        assertNotNull(reopenedClaim)
        assertTrue(reopenedClaim!!.isUnpaidOpen)
        assertEquals(2500.0, reopenedClaim.amount, 0.01)
        assertTrue(db.contractScheduleAuditDao().getAllAuditLogsOnce().any { it.actionType == "REVERSE_PAYMENT_COLLECTION" })
    }

    @Test
    fun `4 legal link lookup detects direct and indirect links and renders LegalLinkStatusBadge`() {
        val paymentDirect = PaymentEntity(
            id = 10L,
            receiptNumber = "R-10",
            tenantNameSnapshot = "م",
            amount = 1000.0,
            dueDateMillis = 1000L,
            status = PaymentStatus.OVERDUE.name,
            installmentId = null
        )
        val paymentViaInstallment = PaymentEntity(
            id = 11L,
            receiptNumber = "R-11",
            tenantNameSnapshot = "م",
            amount = 1000.0,
            dueDateMillis = 2000L,
            status = PaymentStatus.OVERDUE.name,
            installmentId = 20L
        )
        val paymentClosedOnly = PaymentEntity(
            id = 12L,
            receiptNumber = "R-12",
            tenantNameSnapshot = "م",
            amount = 1000.0,
            dueDateMillis = 3000L,
            status = PaymentStatus.PENDING.name
        )
        val installmentViaPayment = ScheduledInstallmentEntity(
            id = 20L,
            installmentKey = "k20",
            dueDateMillis = 2000L,
            periodStartMillis = 2000L,
            periodEndMillis = 3000L,
            expectedHalalas = 100_000L,
            legacyPaymentId = 10L
        )
        val installmentDirectClosed = ScheduledInstallmentEntity(
            id = 21L,
            installmentKey = "k21",
            dueDateMillis = 3000L,
            periodStartMillis = 3000L,
            periodEndMillis = 4000L,
            expectedHalalas = 100_000L
        )

        val activeAction = LegalActionEntity(
            id = 1L,
            tenantId = 1L,
            status = LegalActionStatus.IN_PROGRESS.name,
            linkedPaymentIdsJoined = "10",
            linkedInstallmentIdsJoined = "20"
        )
        val closedAction = LegalActionEntity(
            id = 2L,
            tenantId = 1L,
            status = LegalActionStatus.RESOLVED_CLOSED.name,
            linkedPaymentIdsJoined = "12",
            linkedInstallmentIdsJoined = "21"
        )

        val lookup = LegalLinkLookup(
            legalActions = listOf(activeAction, closedAction),
            installments = listOf(installmentViaPayment, installmentDirectClosed),
            payments = listOf(paymentDirect, paymentViaInstallment, paymentClosedOnly),
            collections = emptyList()
        )

        assertEquals(LegalLinkBadgeState.ACTIVE, lookup.stateForPayment(10L))
        assertEquals(LegalLinkBadgeState.ACTIVE, lookup.stateForPayment(11L))
        assertEquals(LegalLinkBadgeState.CLOSED_ONLY, lookup.stateForPayment(12L))
        assertEquals(LegalLinkBadgeState.NONE, lookup.stateForPayment(999L))

        assertEquals(LegalLinkBadgeState.ACTIVE, lookup.stateForInstallment(20L))
        assertEquals(LegalLinkBadgeState.CLOSED_ONLY, lookup.stateForInstallment(21L))
        assertEquals(LegalLinkBadgeState.NONE, lookup.stateForInstallment(888L))

        composeTestRule.setContent {
            EmeraldEstateTheme {
                LegalLinkStatusBadge(state = LegalLinkBadgeState.ACTIVE)
            }
        }
        composeTestRule.onNodeWithText("مرتبط بإجراء قانوني").assertIsDisplayed()
    }

    @Test
    fun `5 and 6 notification small icon is AqarPlus brand vector and channels & notifications are VISIBILITY_PUBLIC`() {
        val drawable = context.getDrawable(R.drawable.ic_notification_aqar)
        assertNotNull(drawable)

        // Ensure notification channels use VISIBILITY_PUBLIC
        NotificationChannelHelper.ensureChannels(context, "en")
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val rentChannel = nm.getNotificationChannel(NotificationCategory.RENT_PAYMENT.channelId)
        assertNotNull(rentChannel)
        assertEquals(Notification.VISIBILITY_PUBLIC, rentChannel.lockscreenVisibility)

        // Ensure posted notification uses AqarPlus icon and VISIBILITY_PUBLIC
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val item = ScheduledNotificationItem(
            dedupKey = "pay_due_999_20261129",
            notificationId = 99901,
            category = NotificationCategory.RENT_PAYMENT,
            title = "Rent Due",
            body = "Installment due today",
            targetRoute = NavRoutes.FINANCIALS,
            targetEntityId = 999L,
            triggerAtMillis = System.currentTimeMillis()
        )
        val posted = AndroidSystemNotificationPoster.postNotification(context, item)
        assertTrue(posted)
        val activeNotifications = Shadows.shadowOf(nm).allNotifications
        val postedNotification = activeNotifications.last()
        assertEquals(Notification.VISIBILITY_PUBLIC, postedNotification.visibility)
        assertEquals(R.drawable.ic_notification_aqar, postedNotification.smallIcon.resId)
    }

    @Test
    fun `7 notification scheduling cancels alarms cleanly and marks dedup log read`() = runBlocking {
        val futureTime = System.currentTimeMillis() + 3_600_000L
        LocalNotificationScheduler.scheduleNextAlarm(context, futureTime)

        val probeIntent = Intent(context, NotificationAlarmReceiver::class.java).apply {
            action = LocalNotificationScheduler.ACTION_DISPATCH_REMINDERS
        }
        val scheduledBeforeCancel = PendingIntent.getBroadcast(
            context,
            4401,
            probeIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNotNull(scheduledBeforeCancel)

        LocalNotificationScheduler.cancelScheduledAlarm(context)
        val scheduledAfterCancel = PendingIntent.getBroadcast(
            context,
            4401,
            probeIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull(scheduledAfterCancel)

        db.notificationLogDao().insertIgnore(
            NotificationLogEntity(
                dedupKey = "pay_due_42_20261129",
                notificationId = 4201,
                category = NotificationCategory.RENT_PAYMENT.name,
                title = "Due",
                body = "Rent due",
                targetRoute = NavRoutes.FINANCIALS,
                targetEntityId = 42L,
                triggerAtMillis = System.currentTimeMillis(),
                deliveredAtMillis = System.currentTimeMillis(),
                isRead = false,
                systemDelivered = true
            )
        )
        repository.markNotificationReadByDedupKey("pay_due_42_20261129")
        val updatedLog = db.notificationLogDao().getByDedupKey("pay_due_42_20261129")
        assertNotNull(updatedLog)
        assertTrue(updatedLog!!.isRead)
    }

    @Test
    fun `8 syncAndDispatch skipTimeStatusRefresh avoids duplicate status update and themeAppearanceState stays stable across data writes`() = runBlocking {
        val now = System.currentTimeMillis()
        val pastDue = now - 3L * 86_400_000L
        val payId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "REC-SKIP-8",
                tenantNameSnapshot = "فهد",
                amount = 1800.0,
                dueDateMillis = pastDue,
                status = PaymentStatus.PENDING.name
            )
        )

        // When skipTimeStatusRefresh=true, syncAndDispatch does not re-scan/update payment status
        LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "app_init_test",
            nowMillis = now,
            database = db,
            settingsStore = settingsStore,
            schedulePlatformAlarm = false,
            skipTimeStatusRefresh = true
        )
        assertEquals(PaymentStatus.PENDING.name, db.paymentDao().getAllPaymentsOnce().first { it.id == payId }.status)

        // Default (skipTimeStatusRefresh=false) still upgrades stale PENDING to OVERDUE
        LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "worker_test",
            nowMillis = now,
            database = db,
            settingsStore = settingsStore,
            schedulePlatformAlarm = false
        )
        assertEquals(PaymentStatus.OVERDUE.name, db.paymentDao().getAllPaymentsOnce().first { it.id == payId }.status)

        // themeAppearanceState only tracks appearance/language fields and ignores unrelated DB inserts
        val vm = MainViewModel(context)
        val initialAppearance = vm.themeAppearanceState.value
        vm.saveProperty(PropertyEntity(name = "عقار اختباري", location = "الرياض"), autoGenerateUnits = false)
        assertEquals(initialAppearance, vm.themeAppearanceState.value)
    }
}
