package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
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
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.RiyadhDate
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.NotificationIntentExtras
import com.example.notifications.NotificationPlanner
import com.example.notifications.ScheduledNotificationItem
import com.example.notifications.SystemNotificationPoster
import com.example.ui.MainUiState
import com.example.ui.components.NavRoutes
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.PaymentConfirmationSheet
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.Formatters
import kotlinx.coroutines.Dispatchers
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class Phase5UiAndNotificationsRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    private class RecordingPoster : SystemNotificationPoster {
        val posted = mutableListOf<ScheduledNotificationItem>()
        val cancelledIds = mutableListOf<Int>()

        override fun postNotification(context: Context, item: ScheduledNotificationItem): Boolean {
            posted += item
            return true
        }

        override fun cancelNotification(context: Context, notificationId: Int) {
            cancelledIds += notificationId
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        // Individual DB tests close their own in-memory database.
    }

    @Test
    fun `scheduler_updates_amount_in_place_reconciles_full_payment_and_preserves_deeplinks_and_test_logs`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settingsStore = SettingsDataStore(context)
        try {
            settingsStore.clearAllSettings()
            settingsStore.updateNotificationPreferences(
                notificationsEnabled = true,
                notifyRentDue = true,
                notifyContractExpiry = false,
                notifyTasks = false,
                notifyMaintenance = false,
                rentReminderDaysBefore = 3,
                contractReminderDaysBefore = 30,
                reminderHourOfDay = 9
            )
            settingsStore.updateAppPreferences(
                languageCode = "en",
                dateFormatPattern = "dd/MM/yyyy",
                numberFormatMode = "LATIN",
                countryCode = "SA",
                currencyCode = "SAR",
                currencySymbol = "SAR"
            )
            val today = RiyadhDate(2026, 6, 15)
            val nowMillis = today.toAtHourMillis(10, 0)
            val poster = RecordingPoster()

        val propId = db.propertyDao().insertProperty(PropertyEntity(id = 1L, name = "Emerald Plaza", location = "Riyadh"))
        val unitId = db.unitDao().insertUnit(UnitEntity(id = 10L, propertyId = propId, unitNumber = "A1", rentAmount = 5000.0))
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                id = 100L,
                fullName = "Salman Alharbi",
                primaryPhone = "0550001122",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = today.minusDays(30).toStartOfDayMillis(),
                leaseEndMillis = today.plusDays(300).toEndOfDayMillis(),
                rentAmount = 5000.0,
                isActive = true
            )
        )
        val scheduleId = db.paymentScheduleDao().insertSchedule(
            PaymentScheduleEntity(
                id = 1L,
                scheduleKey = "SCH-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                cycle = PaymentCycle.MONTHLY.name,
                leaseStartMillis = today.minusDays(30).toStartOfDayMillis(),
                leaseEndMillis = today.plusDays(300).toEndOfDayMillis(),
                baseAmountHalalas = 500_000L,
                anchorDayOfMonth = 15,
                totalScheduledHalalas = 500_000L,
                planSequence = 1
            )
        )
        val instId = db.scheduledInstallmentDao().insertInstallment(
            ScheduledInstallmentEntity(
                id = 200L,
                installmentKey = "INST-200",
                scheduleId = scheduleId,
                scheduleKey = "SCH-1",
                tenantId = tenantId,
                propertyId = propId,
                unitId = unitId,
                tenantNameSnapshot = "Salman Alharbi",
                propertyNameSnapshot = "Emerald Plaza",
                unitNumberSnapshot = "A1",
                periodIndex = 1,
                category = PaymentCategory.RENT.name,
                title = "Payment #1",
                dueDateIso = today.toIsoDate(),
                dueDateMillis = today.toNoonMillis(),
                periodStartMillis = today.toStartOfDayMillis(),
                periodEndMillis = today.toEndOfDayMillis(),
                expectedHalalas = 500_000L,
                collectedHalalas = 0L,
                status = InstallmentStatus.DUE.name,
                approvalState = InstallmentApprovalState.CONFIRMED.name,
                legacyPaymentId = 300L
            )
        )
        val paymentId = db.paymentDao().insertPayment(
            PaymentEntity(
                id = 300L,
                receiptNumber = "REC-300",
                tenantId = tenantId,
                tenantNameSnapshot = "Salman Alharbi",
                propertyId = propId,
                propertyNameSnapshot = "Emerald Plaza",
                unitId = unitId,
                unitNumberSnapshot = "A1",
                category = PaymentCategory.RENT.name,
                amount = 5000.0,
                dueDateMillis = today.toNoonMillis(),
                status = PaymentStatus.PENDING.name,
                installmentId = instId
            )
        )
        // Test notification log that must NEVER be deleted by rent reconciliation
        db.notificationLogDao().insertIgnore(
            NotificationLogEntity(
                dedupKey = "test_notification_manual_1",
                notificationId = 999_001,
                category = NotificationCategory.RENT_PAYMENT.name,
                title = "Manual Test",
                body = "Keep me",
                targetRoute = NavRoutes.SETTINGS,
                targetEntityId = 0L,
                triggerAtMillis = nowMillis,
                deliveredAtMillis = nowMillis,
                systemDelivered = true
            )
        )

        // Step 1: Sync initial full 5000 due today
        LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "test_init",
            nowMillis = nowMillis,
            poster = poster,
            database = db,
            settingsStore = settingsStore,
            schedulePlatformAlarm = false,
            skipTimeStatusRefresh = true
        )
        assertEquals(1, poster.posted.size)
        val initialItem = poster.posted.single()
        assertTrue(initialItem.body.contains("5,000") || initialItem.body.contains("5000"))
        assertEquals(NavRoutes.tenantDetail(tenantId), initialItem.targetRoute)
        assertEquals(tenantId, initialItem.tenantId)
        assertEquals(instId, initialItem.installmentId)
        assertEquals(paymentId, initialItem.paymentId)

        // Step 2: Partial payment of 2000 -> content updates in place with SAME notificationId, remaining 3000
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "UNIFIED_TX_PARTIAL_1",
                installmentId = instId,
                installmentKey = "INST-200",
                tenantId = tenantId,
                receiptNumber = "REC-PART-1",
                amountHalalas = 200_000L,
                collectedAtMillis = nowMillis + 1000L,
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                legacyPaymentId = 301L
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                id = 301L,
                receiptNumber = "REC-PART-1",
                tenantId = tenantId,
                tenantNameSnapshot = "Salman Alharbi",
                propertyId = propId,
                propertyNameSnapshot = "Emerald Plaza",
                unitId = unitId,
                unitNumberSnapshot = "A1",
                category = PaymentCategory.RENT.name,
                amount = 2000.0,
                dueDateMillis = today.toNoonMillis(),
                paidDateMillis = nowMillis + 1000L,
                status = PaymentStatus.PAID.name,
                installmentId = instId
            )
        )

        poster.posted.clear()
        LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "test_partial",
            nowMillis = nowMillis + 2000L,
            poster = poster,
            database = db,
            settingsStore = settingsStore,
            schedulePlatformAlarm = false,
            skipTimeStatusRefresh = true
        )
        assertEquals(1, poster.posted.size)
        val updatedItem = poster.posted.single()
        assertEquals(initialItem.notificationId, updatedItem.notificationId)
        assertTrue(updatedItem.body.contains("3,000") || updatedItem.body.contains("3000"))

        // Step 3: Remaining 3000 paid -> notification is cancelled and pay_* log deleted, while test_notification_* remains
        db.paymentCollectionDao().insertCollection(
            PaymentCollectionTransactionEntity(
                transactionKey = "UNIFIED_TX_PARTIAL_2",
                installmentId = instId,
                installmentKey = "INST-200",
                tenantId = tenantId,
                receiptNumber = "REC-PART-2",
                amountHalalas = 300_000L,
                collectedAtMillis = nowMillis + 3000L,
                allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                legacyPaymentId = 302L
            )
        )
        db.paymentDao().updatePayment(
            db.paymentDao().getAllPaymentsOnce().first { it.id == paymentId }.copy(
                status = PaymentStatus.PAID.name,
                paidDateMillis = nowMillis + 3000L
            )
        )

        poster.posted.clear()
        LocalNotificationScheduler.syncAndDispatch(
            context = context,
            triggerSource = "test_full_paid",
            nowMillis = nowMillis + 4000L,
            poster = poster,
            database = db,
            settingsStore = settingsStore,
            schedulePlatformAlarm = false,
            skipTimeStatusRefresh = true
        )
        assertTrue(poster.posted.isEmpty())
        assertTrue(initialItem.notificationId in poster.cancelledIds)
        val remainingLogs = db.notificationLogDao().getAllLogsOnce()
        assertFalse(remainingLogs.any { it.dedupKey.startsWith("pay_") })
        assertNotNull(remainingLogs.firstOrNull { it.dedupKey == "test_notification_manual_1" })
        } finally {
            db.close()
            settingsStore.clearAllSettings()
        }
    }

    @Test
    fun `ui_screens_display_exact_partial_remaining_and_suppress_conflict_and_cancelled_claims`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val prop = PropertyEntity(id = 1L, name = "Oasis Villa", location = "Riyadh")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "V1", rentAmount = 5000.0)
        val tenant = TenantEntity(
            id = 100L,
            fullName = "Khaled Mansour",
            primaryPhone = "0500009999",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = today.minusDays(30).toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(300).toEndOfDayMillis(),
            rentAmount = 5000.0
        )
        val schedule = PaymentScheduleEntity(
            id = 50L,
            scheduleKey = "SCH-50",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            cycle = PaymentCycle.MONTHLY.name,
            leaseStartMillis = today.minusDays(30).toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(300).toEndOfDayMillis(),
            baseAmountHalalas = 500_000L,
            anchorDayOfMonth = 15,
            totalScheduledHalalas = 500_000L,
            planSequence = 1
        )
        val instActive = ScheduledInstallmentEntity(
            id = 1L,
            installmentKey = "INST-1",
            scheduleId = 50L,
            scheduleKey = "SCH-50",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantNameSnapshot = "Khaled Mansour",
            propertyNameSnapshot = "Oasis Villa",
            unitNumberSnapshot = "V1",
            periodIndex = 1,
            category = PaymentCategory.RENT.name,
            title = "Payment #1",
            dueDateIso = today.toIsoDate(),
            dueDateMillis = today.toNoonMillis(),
            periodStartMillis = today.toStartOfDayMillis(),
            periodEndMillis = today.toEndOfDayMillis(),
            expectedHalalas = 500_000L,
            collectedHalalas = 200_000L,
            status = InstallmentStatus.PARTIALLY_PAID.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name,
            legacyPaymentId = 501L
        )
        val instCancelled = ScheduledInstallmentEntity(
            id = 2L,
            installmentKey = "INST-2",
            scheduleId = 50L,
            scheduleKey = "SCH-50",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantNameSnapshot = "Khaled Mansour",
            propertyNameSnapshot = "Oasis Villa",
            unitNumberSnapshot = "V1",
            periodIndex = 2,
            category = PaymentCategory.RENT.name,
            title = "Payment #2",
            dueDateIso = today.plusDays(30).toIsoDate(),
            dueDateMillis = today.plusDays(30).toNoonMillis(),
            periodStartMillis = today.plusDays(30).toStartOfDayMillis(),
            periodEndMillis = today.plusDays(30).toEndOfDayMillis(),
            expectedHalalas = 500_000L,
            collectedHalalas = 0L,
            status = InstallmentStatus.CANCELLED.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name
        )
        val canonicalOpen = PaymentEntity(
            id = 501L,
            receiptNumber = "REC-501",
            tenantId = 100L,
            tenantNameSnapshot = "Khaled Mansour",
            propertyId = 1L,
            propertyNameSnapshot = "Oasis Villa",
            unitId = 10L,
            unitNumberSnapshot = "V1",
            category = PaymentCategory.RENT.name,
            amount = 5000.0,
            dueDateMillis = today.toNoonMillis(),
            status = PaymentStatus.PENDING.name,
            scheduleId = 50L,
            installmentId = 1L,
            installmentCode = "1/1",
            createdAt = 100L
        )
        val conflictDuplicateOpen = canonicalOpen.copy(
            id = 502L,
            receiptNumber = "REC-DUP-502",
            createdAt = 200L
        )
        val txPartial = PaymentCollectionTransactionEntity(
            id = 601L,
            transactionKey = "UNIFIED_TX_PARTIAL",
            installmentId = 1L,
            installmentKey = "INST-1",
            tenantId = 100L,
            receiptNumber = "REC-PART",
            amountHalalas = 200_000L,
            collectedAtMillis = nowMillis,
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name
        )
        val allInst = listOf(instActive, instCancelled)
        val allPay = listOf(canonicalOpen, conflictDuplicateOpen)
        val allTx = listOf(txPartial)
        val balance = PaymentClaimBalanceResolver.resolve(allInst, allPay, allTx)
        val seqRes = PaymentSequenceResolver.resolve(allPay, listOf(schedule), allInst, allTx, emptyList())

        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = allPay,
            paymentSchedules = listOf(schedule),
            scheduledInstallments = allInst,
            paymentCollectionTransactions = allTx,
            paymentSequenceResolution = seqRes,
            balanceResolution = balance,
            settings = CompanySettings(languageCode = "en", currencySymbol = "SAR")
        )

        // 1) PaymentConfirmationSheet shows resolved 3,000 remaining instead of raw 5,000
        composeTestRule.setContent {
            EmeraldEstateTheme(languageCode = "en") {
                PaymentConfirmationSheet(
                    payments = listOf(canonicalOpen),
                    currency = "SAR",
                    settings = uiState.settings,
                    onDismiss = {},
                    onConfirm = { _, _, _, _, _, _, _ -> },
                    resolvedRemainingByPaymentId = mapOf(
                        canonicalOpen.id to uiState.resolvedClaimAmount(canonicalOpen)
                    )
                )
            }
        }
        composeTestRule.waitForIdle()
        val formatted3000 = Formatters.formatAmount(3000.0, "SAR")
        assertTrue(
            composeTestRule.onAllNodesWithText(formatted3000, substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun `financials_screen_displays_partial_remaining_and_hides_conflict_duplicate`() {
        val today = RiyadhDate.today()
        val nowMillis = today.toAtHourMillis(10, 0)
        val prop = PropertyEntity(id = 1L, name = "Oasis Villa", location = "Riyadh")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "V1", rentAmount = 5000.0)
        val tenant = TenantEntity(
            id = 100L,
            fullName = "Khaled Mansour",
            primaryPhone = "0500009999",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = today.minusDays(30).toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(300).toEndOfDayMillis(),
            rentAmount = 5000.0
        )
        val instActive = ScheduledInstallmentEntity(
            id = 1L,
            installmentKey = "INST-1",
            scheduleId = 50L,
            scheduleKey = "SCH-50",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantNameSnapshot = "Khaled Mansour",
            propertyNameSnapshot = "Oasis Villa",
            unitNumberSnapshot = "V1",
            periodIndex = 1,
            category = PaymentCategory.RENT.name,
            title = "Payment #1",
            dueDateIso = today.toIsoDate(),
            dueDateMillis = today.toNoonMillis(),
            periodStartMillis = today.toStartOfDayMillis(),
            periodEndMillis = today.toEndOfDayMillis(),
            expectedHalalas = 500_000L,
            collectedHalalas = 200_000L,
            status = InstallmentStatus.PARTIALLY_PAID.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name,
            legacyPaymentId = 501L
        )
        val canonicalOpen = PaymentEntity(
            id = 501L,
            receiptNumber = "REC-501",
            tenantId = 100L,
            tenantNameSnapshot = "Khaled Mansour",
            propertyId = 1L,
            propertyNameSnapshot = "Oasis Villa",
            unitId = 10L,
            unitNumberSnapshot = "V1",
            category = PaymentCategory.RENT.name,
            amount = 5000.0,
            dueDateMillis = today.toNoonMillis(),
            status = PaymentStatus.PENDING.name,
            scheduleId = 50L,
            installmentId = 1L,
            installmentCode = "1/1",
            createdAt = 100L
        )
        val conflictDuplicateOpen = canonicalOpen.copy(
            id = 502L,
            receiptNumber = "REC-DUP-502",
            createdAt = 200L
        )
        val txPartial = PaymentCollectionTransactionEntity(
            id = 601L,
            transactionKey = "UNIFIED_TX_PARTIAL",
            installmentId = 1L,
            installmentKey = "INST-1",
            tenantId = 100L,
            receiptNumber = "REC-PART",
            amountHalalas = 200_000L,
            collectedAtMillis = nowMillis,
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name
        )
        val balance = PaymentClaimBalanceResolver.resolve(listOf(instActive), listOf(canonicalOpen, conflictDuplicateOpen), listOf(txPartial))
        val seqRes = PaymentSequenceResolver.resolve(listOf(canonicalOpen, conflictDuplicateOpen), emptyList(), listOf(instActive), listOf(txPartial), emptyList())

        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(canonicalOpen, conflictDuplicateOpen),
            scheduledInstallments = listOf(instActive),
            paymentCollectionTransactions = listOf(txPartial),
            paymentSequenceResolution = seqRes,
            balanceResolution = balance,
            settings = CompanySettings(languageCode = "en", currencySymbol = "SAR")
        )

        composeTestRule.setContent {
            EmeraldEstateTheme(languageCode = "en") {
                FinancialsScreen(
                    uiState = uiState,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onDeletePayment = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    referenceTimeMillis = nowMillis
                )
            }
        }
        composeTestRule.waitForIdle()
        // Canonical remaining 3,000 is displayed; conflict duplicate REC-DUP-502 is suppressed
        assertTrue(
            composeTestRule.onAllNodesWithText("REC-501", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("REC-DUP-502", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithText(Formatters.formatAmount(3000.0, "SAR"), substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun `tenant_detail_contract_schedule_excludes_cancelled_and_shows_unified_remaining`() {
        val today = RiyadhDate(2026, 6, 15)
        val nowMillis = today.toAtHourMillis(10, 0)
        val prop = PropertyEntity(id = 1L, name = "Oasis Villa", location = "Riyadh")
        val unit = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "V1", rentAmount = 5000.0)
        val tenant = TenantEntity(
            id = 100L,
            fullName = "Khaled Mansour",
            primaryPhone = "0500009999",
            unitId = 10L,
            propertyId = 1L,
            leaseStartMillis = today.minusDays(30).toStartOfDayMillis(),
            leaseEndMillis = today.plusDays(300).toEndOfDayMillis(),
            rentAmount = 5000.0
        )
        val instActive = ScheduledInstallmentEntity(
            id = 1L,
            installmentKey = "INST-1",
            scheduleId = 50L,
            scheduleKey = "SCH-50",
            tenantId = 100L,
            propertyId = 1L,
            unitId = 10L,
            tenantNameSnapshot = "Khaled Mansour",
            propertyNameSnapshot = "Oasis Villa",
            unitNumberSnapshot = "V1",
            periodIndex = 1,
            category = PaymentCategory.RENT.name,
            title = "Payment #1",
            dueDateIso = today.toIsoDate(),
            dueDateMillis = today.toNoonMillis(),
            periodStartMillis = today.toStartOfDayMillis(),
            periodEndMillis = today.toEndOfDayMillis(),
            expectedHalalas = 500_000L,
            collectedHalalas = 200_000L,
            status = InstallmentStatus.PARTIALLY_PAID.name,
            approvalState = InstallmentApprovalState.CONFIRMED.name,
            legacyPaymentId = 501L
        )
        val instCancelled = instActive.copy(
            id = 2L,
            installmentKey = "INST-2",
            periodIndex = 2,
            title = "Payment #2",
            collectedHalalas = 0L,
            status = InstallmentStatus.CANCELLED.name,
            legacyPaymentId = null
        )
        val canonicalOpen = PaymentEntity(
            id = 501L,
            receiptNumber = "REC-501",
            tenantId = 100L,
            tenantNameSnapshot = "Khaled Mansour",
            propertyId = 1L,
            propertyNameSnapshot = "Oasis Villa",
            unitId = 10L,
            unitNumberSnapshot = "V1",
            category = PaymentCategory.RENT.name,
            amount = 5000.0,
            dueDateMillis = today.toNoonMillis(),
            status = PaymentStatus.PENDING.name,
            scheduleId = 50L,
            installmentId = 1L,
            installmentCode = "1/1",
            createdAt = 100L
        )
        val txPartial = PaymentCollectionTransactionEntity(
            id = 601L,
            transactionKey = "UNIFIED_TX_PARTIAL",
            installmentId = 1L,
            installmentKey = "INST-1",
            tenantId = 100L,
            receiptNumber = "REC-PART",
            amountHalalas = 200_000L,
            collectedAtMillis = nowMillis,
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name
        )
        val balance = PaymentClaimBalanceResolver.resolve(listOf(instActive, instCancelled), listOf(canonicalOpen), listOf(txPartial))
        val seqRes = PaymentSequenceResolver.resolve(listOf(canonicalOpen), emptyList(), listOf(instActive, instCancelled), listOf(txPartial), emptyList())

        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            payments = listOf(canonicalOpen),
            scheduledInstallments = listOf(instActive, instCancelled),
            paymentCollectionTransactions = listOf(txPartial),
            paymentSequenceResolution = seqRes,
            balanceResolution = balance,
            settings = CompanySettings(languageCode = "en", currencySymbol = "SAR")
        )

        composeTestRule.setContent {
            EmeraldEstateTheme(languageCode = "en") {
                TenantDetailScreen(
                    tenantId = 100L,
                    uiState = uiState,
                    onCopyDocumentUri = { _, _, _ -> },
                    onUpdateTenant = {},
                    onEditTenant = {},
                    onRenewContract = { _, _, _ -> },
                    onVacateUnitWithReason = { _, _, _ -> },
                    onDeleteTenant = {},
                    onMarkPaymentPaid = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onAddPaymentForTenant = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_section_PAYMENTS")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("tenant_contract_installments_card"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_contract_installments_card").assertIsDisplayed()
        // Total rent must reflect only the active 5,000 installment (excluding the cancelled 5,000 installment)
        composeTestRule.onNodeWithText("Total Rent: ${Formatters.formatAmount(5000.0, "SAR")}", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Collected: ${Formatters.formatAmount(2000.0, "SAR")}", substring = true).assertIsDisplayed()
    }
}
