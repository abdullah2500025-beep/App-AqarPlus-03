package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.NotificationCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.notifications.AndroidSystemNotificationPoster
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.NotificationDeepLinkRequest
import com.example.notifications.NotificationDeepLinkResolver
import com.example.notifications.NotificationIntentExtras
import com.example.notifications.NotificationPlanner
import com.example.notifications.ScheduledNotificationItem
import com.example.ui.components.NavRoutes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class NotificationDeepLinkRobolectricTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repository: PropertyRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getInstance(context)
        settingsStore = SettingsDataStore(context)
        repository = PropertyRepository(context, db, settingsStore)

        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            db.clearAllTables()
            settingsStore.clearAllSettings()
            settingsStore.completeOnboarding(
                ownerName = "فيصل السديري",
                officeName = "مكتب الرؤية العقاري",
                pinEnabled = false,
                pinCode = ""
            )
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
        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notifManager.cancelAll()
    }

    @After
    fun tearDown() {
        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notifManager.cancelAll()
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            db.clearAllTables()
            settingsStore.clearAllSettings()
        }
    }

    private fun waitForText(text: String, timeoutMs: Long = 10_000L) {
        composeTestRule.waitUntil(timeoutMillis = timeoutMs) {
            composeTestRule.onAllNodesWithText(text, substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
    }

    private fun assertTextAbsent(text: String) {
        assertTrue(
            "Expected text '$text' not to be displayed",
            composeTestRule.onAllNodesWithText(text, substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun planner_and_NotificationHelper_createDistinctPendingIntents_usingIdsNotNames() {
        runBlocking {
            val now = System.currentTimeMillis()
            val prop = PropertyEntity(id = 1L, name = "برج الأفق", location = "الرياض")
            val unitA = UnitEntity(id = 11L, propertyId = 1L, unitNumber = "A101", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
            val unitB = UnitEntity(id = 12L, propertyId = 1L, unitNumber = "B202", status = UnitStatus.OCCUPIED.name, rentAmount = 4500.0)

            // Deliberately identical tenant names to verify routing uses IDs and NEVER tenant names.
            val tenantA = TenantEntity(
                id = 101L,
                fullName = "محمد العتيبي",
                primaryPhone = "0551110001",
                unitId = 11L,
                propertyId = 1L,
                leaseStartMillis = now - 60 * 86_400_000L,
                leaseEndMillis = now + 300 * 86_400_000L,
                rentAmount = 3000.0
            )
            val tenantB = TenantEntity(
                id = 202L,
                fullName = "محمد العتيبي",
                primaryPhone = "0552220002",
                unitId = 12L,
                propertyId = 1L,
                leaseStartMillis = now - 60 * 86_400_000L,
                leaseEndMillis = now + 300 * 86_400_000L,
                rentAmount = 4500.0
            )

            // Multiple payments for multiple tenants
            val payA1 = PaymentEntity(
                id = 1001L,
                receiptNumber = "REC-A1",
                tenantId = 101L,
                installmentId = 5001L,
                tenantNameSnapshot = "محمد العتيبي",
                propertyId = 1L,
                propertyNameSnapshot = "برج الأفق",
                unitId = 11L,
                unitNumberSnapshot = "A101",
                amount = 3000.0,
                dueDateMillis = now - 2 * 86_400_000L,
                status = PaymentStatus.OVERDUE.name
            )
            val payA2 = PaymentEntity(
                id = 1002L,
                receiptNumber = "REC-A2",
                tenantId = 101L,
                installmentId = 5002L,
                tenantNameSnapshot = "اسم قديم مختلف",
                propertyId = 1L,
                propertyNameSnapshot = "برج الأفق",
                unitId = 11L,
                unitNumberSnapshot = "A101",
                amount = 3000.0,
                dueDateMillis = now,
                status = PaymentStatus.PENDING.name
            )
            val payB1 = PaymentEntity(
                id = 2001L,
                receiptNumber = "REC-B1",
                tenantId = 202L,
                installmentId = 6001L,
                tenantNameSnapshot = "محمد العتيبي",
                propertyId = 1L,
                propertyNameSnapshot = "برج الأفق",
                unitId = 12L,
                unitNumberSnapshot = "B202",
                amount = 4500.0,
                dueDateMillis = now - 1 * 86_400_000L,
                status = PaymentStatus.OVERDUE.name
            )
            val payB2 = PaymentEntity(
                id = 2002L,
                receiptNumber = "REC-B2",
                tenantId = 202L,
                installmentId = 6002L,
                tenantNameSnapshot = "محمد العتيبي",
                propertyId = 1L,
                propertyNameSnapshot = "برج الأفق",
                unitId = 12L,
                unitNumberSnapshot = "B202",
                amount = 4500.0,
                dueDateMillis = now,
                status = PaymentStatus.PENDING.name
            )

            val plan = NotificationPlanner.computePlan(
                properties = listOf(prop),
                units = listOf(unitA, unitB),
                tenants = listOf(tenantA, tenantB),
                payments = listOf(payA1, payA2, payB1, payB2),
                expenses = emptyList(),
                tasks = emptyList(),
                settings = CompanySettings(),
                nowMillis = now
            )

            val itemA1 = plan.dueItems.first { it.paymentId == 1001L }
            val itemA2 = plan.dueItems.first { it.paymentId == 1002L }
            val itemB1 = plan.dueItems.first { it.paymentId == 2001L }
            val itemB2 = plan.dueItems.first { it.paymentId == 2002L }

            assertEquals(NavRoutes.tenantDetail(101L), itemA1.targetRoute)
            assertEquals(1001L, itemA1.targetEntityId)
            assertEquals(101L, itemA1.tenantId)
            assertEquals(5001L, itemA1.installmentId)
            assertEquals(1001L, itemA1.paymentId)

            assertEquals(NavRoutes.tenantDetail(101L), itemA2.targetRoute)
            assertEquals(1002L, itemA2.targetEntityId)
            assertEquals(101L, itemA2.tenantId)
            assertEquals(5002L, itemA2.installmentId)

            assertEquals(NavRoutes.tenantDetail(202L), itemB1.targetRoute)
            assertEquals(2001L, itemB1.targetEntityId)
            assertEquals(202L, itemB1.tenantId)
            assertEquals(6001L, itemB1.installmentId)

            assertEquals(NavRoutes.tenantDetail(202L), itemB2.targetRoute)
            assertEquals(2002L, itemB2.targetEntityId)
            assertEquals(202L, itemB2.tenantId)
            assertEquals(6002L, itemB2.installmentId)

            // Post all 4 notifications and verify each PendingIntent & saved Intent is strictly distinct
            assertTrue(AndroidSystemNotificationPoster.postNotification(context, itemA1))
            assertTrue(AndroidSystemNotificationPoster.postNotification(context, itemA2))
            assertTrue(AndroidSystemNotificationPoster.postNotification(context, itemB1))
            assertTrue(AndroidSystemNotificationPoster.postNotification(context, itemB2))

            val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val posted = Shadows.shadowOf(notifManager).allNotifications
            assertEquals(4, posted.size)

            val byPaymentId = posted.associateBy { notification ->
                Shadows.shadowOf(notification.contentIntent).savedIntent
                    .getLongExtra(NotificationIntentExtras.EXTRA_PAYMENT_ID, -1L)
            }
            assertEquals(setOf(1001L, 1002L, 2001L, 2002L), byPaymentId.keys)

            val piA1 = byPaymentId.getValue(1001L).contentIntent
            val piA2 = byPaymentId.getValue(1002L).contentIntent
            val piB1 = byPaymentId.getValue(2001L).contentIntent
            val piB2 = byPaymentId.getValue(2002L).contentIntent

            assertNotEquals(piA1, piA2)
            assertNotEquals(piA1, piB1)
            assertNotEquals(piB1, piB2)

            val intentA1 = Shadows.shadowOf(piA1).savedIntent
            val intentB1 = Shadows.shadowOf(piB1).savedIntent
            assertFalse("Intents must not filterEqual across notifications", intentA1.filterEquals(intentB1))
            assertEquals(101L, intentA1.getLongExtra(NotificationIntentExtras.EXTRA_TENANT_ID, -1L))
            assertEquals(1001L, intentA1.getLongExtra(NotificationIntentExtras.EXTRA_TARGET_ENTITY_ID, -1L))
            assertEquals(5001L, intentA1.getLongExtra(NotificationIntentExtras.EXTRA_INSTALLMENT_ID, -1L))
            assertEquals(202L, intentB1.getLongExtra(NotificationIntentExtras.EXTRA_TENANT_ID, -1L))
            assertEquals(2001L, intentB1.getLongExtra(NotificationIntentExtras.EXTRA_TARGET_ENTITY_ID, -1L))
            assertEquals(6001L, intentB1.getLongExtra(NotificationIntentExtras.EXTRA_INSTALLMENT_ID, -1L))
        }
    }

    @Test
    fun coldStart_foreground_and_background_tapIntents_openIntendedTenantDirectly() {
        val now = System.currentTimeMillis()
        var propId = 0L
        var unitAId = 0L
        var unitBId = 0L
        var tenantAId = 0L
        var tenantBId = 0L
        var payAId = 0L
        var payB1Id = 0L
        var payB2Id = 0L

        runBlocking {
            propId = db.propertyDao().insertProperty(
                PropertyEntity(name = "مجمع الواحة", location = "جدة")
            )
            unitAId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "U-101", status = UnitStatus.OCCUPIED.name, rentAmount = 3200.0)
            )
            unitBId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "U-202", status = UnitStatus.OCCUPIED.name, rentAmount = 4800.0)
            )
            // Same fullName on both tenants to prove name-based matching is NEVER used
            tenantAId = db.tenantDao().insertTenant(
                TenantEntity(
                    fullName = "خالد القحطاني",
                    primaryPhone = "0501119911",
                    unitId = unitAId,
                    propertyId = propId,
                    leaseStartMillis = now - 30 * 86_400_000L,
                    leaseEndMillis = now + 330 * 86_400_000L,
                    rentAmount = 3200.0
                )
            )
            tenantBId = db.tenantDao().insertTenant(
                TenantEntity(
                    fullName = "خالد القحطاني",
                    primaryPhone = "0502229922",
                    unitId = unitBId,
                    propertyId = propId,
                    leaseStartMillis = now - 30 * 86_400_000L,
                    leaseEndMillis = now + 330 * 86_400_000L,
                    rentAmount = 4800.0
                )
            )
            payAId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-DEEP-A1",
                    tenantId = tenantAId,
                    tenantNameSnapshot = "خالد القحطاني",
                    propertyId = propId,
                    propertyNameSnapshot = "مجمع الواحة",
                    unitId = unitAId,
                    unitNumberSnapshot = "U-101",
                    amount = 3200.0,
                    dueDateMillis = now - 86_400_000L,
                    status = PaymentStatus.OVERDUE.name
                )
            )
            payB1Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-DEEP-B1",
                    tenantId = tenantBId,
                    tenantNameSnapshot = "خالد القحطاني",
                    propertyId = propId,
                    propertyNameSnapshot = "مجمع الواحة",
                    unitId = unitBId,
                    unitNumberSnapshot = "U-202",
                    amount = 4800.0,
                    dueDateMillis = now - 2 * 86_400_000L,
                    status = PaymentStatus.OVERDUE.name
                )
            )
            payB2Id = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-DEEP-B2",
                    tenantId = tenantBId,
                    tenantNameSnapshot = "خالد القحطاني",
                    propertyId = propId,
                    propertyNameSnapshot = "مجمع الواحة",
                    unitId = unitBId,
                    unitNumberSnapshot = "U-202",
                    amount = 4800.0,
                    dueDateMillis = now,
                    status = PaymentStatus.PENDING.name
                )
            )
        }

        val summary = runBlocking {
            LocalNotificationScheduler.syncAndDispatch(
                context = context,
                triggerSource = "phase7_test",
                nowMillis = now,
                database = db,
                settingsStore = settingsStore,
                schedulePlatformAlarm = false
            )
        }
        assertEquals(3, summary.postedToSystemCount)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = Shadows.shadowOf(notifManager).allNotifications
        val intentByPaymentId = posted.associate { notif ->
            val saved = Shadows.shadowOf(notif.contentIntent).savedIntent
            saved.getLongExtra(NotificationIntentExtras.EXTRA_PAYMENT_ID, -1L) to saved
        }
        val tapIntentA = intentByPaymentId.getValue(payAId)
        val tapIntentB1 = intentByPaymentId.getValue(payB1Id)
        val tapIntentB2 = intentByPaymentId.getValue(payB2Id)

        // 1. Cold start (app closed) tapping Tenant B payment B1 opens Tenant B directly
        val controller: ActivityController<MainActivity> =
            Robolectric.buildActivity(MainActivity::class.java, Intent(tapIntentB1)).setup()
        try {
            waitForText("0502229922")
            composeTestRule.onNodeWithText("0502229922", substring = true).assertIsDisplayed()
            assertTextAbsent("0501119911")

            // 2. App in background -> user taps Tenant A payment notification -> onNewIntent switches to Tenant A
            controller.pause()
            controller.newIntent(Intent(tapIntentA))
            controller.resume()
            waitForText("0501119911")
            composeTestRule.onNodeWithText("0501119911", substring = true).assertIsDisplayed()
            assertTextAbsent("0502229922")

            // 3. App open in foreground -> user taps Tenant B second payment (B2) -> switches to Tenant B
            controller.newIntent(Intent(tapIntentB2))
            waitForText("0502229922")
            composeTestRule.onNodeWithText("0502229922", substring = true).assertIsDisplayed()
            assertTextAbsent("0501119911")
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun deletedTenantNotification_doesNotOpenMissingProfile_routesToHistoricalDestination() {
        val now = System.currentTimeMillis()
        var tenantToDelete: TenantEntity? = null
        var payId = 0L

        runBlocking {
            val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج التاريخ", location = "الدمام"))
            val unitId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "H-303", status = UnitStatus.OCCUPIED.name, rentAmount = 2700.0)
            )
            val insertedTenantId = db.tenantDao().insertTenant(
                TenantEntity(
                    fullName = "طارق المحذوف",
                    primaryPhone = "0559998877",
                    unitId = unitId,
                    propertyId = propId,
                    leaseStartMillis = now - 40 * 86_400_000L,
                    leaseEndMillis = now + 300 * 86_400_000L,
                    rentAmount = 2700.0
                )
            )
            tenantToDelete = db.tenantDao().getTenantById(insertedTenantId)
            payId = db.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "REC-DEL-1",
                    tenantId = insertedTenantId,
                    tenantNameSnapshot = "طارق المحذوف",
                    propertyId = propId,
                    propertyNameSnapshot = "برج التاريخ",
                    unitId = unitId,
                    unitNumberSnapshot = "H-303",
                    amount = 2700.0,
                    dueDateMillis = now - 86_400_000L,
                    status = PaymentStatus.OVERDUE.name
                )
            )
        }

        // Capture the posted tap intent while the tenant still exists
        runBlocking {
            LocalNotificationScheduler.syncAndDispatch(
                context = context,
                triggerSource = "before_delete",
                nowMillis = now,
                database = db,
                settingsStore = settingsStore,
                schedulePlatformAlarm = false
            )
        }
        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val staleTapIntent = Shadows.shadowOf(
            Shadows.shadowOf(notifManager).allNotifications.single {
                Shadows.shadowOf(it.contentIntent).savedIntent
                    .getLongExtra(NotificationIntentExtras.EXTRA_PAYMENT_ID, -1L) == payId
            }.contentIntent
        ).savedIntent

        // Now delete the tenant before the user taps the notification
        runBlocking {
            repository.deleteTenant(tenantToDelete!!)
        }

        val controller = Robolectric.buildActivity(MainActivity::class.java, Intent(staleTapIntent)).setup()
        try {
            // Wait for historical financial destination to render & confirm missing-profile dead-end is NOT shown
            waitForText("تم حذف السجل المرتبط")
            assertTextAbsent("سجل المستأجر غير متاح")
            assertTextAbsent("Tenant Record Unavailable")
            composeTestRule.onNodeWithText("الإدارة المالية", substring = true).assertIsDisplayed()
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun resolver_resolvesInstallmentAndPaymentIds_andPreservesWorkingRoutes() {
        val now = System.currentTimeMillis()
        val prop = PropertyEntity(id = 1L, name = "عمارة النور", location = "الرياض")
        val unit1 = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", status = UnitStatus.MAINTENANCE.name, rentAmount = 2500.0)
        val tenant1 = TenantEntity(id = 51L, fullName = "اسم متطابق", primaryPhone = "0550000051", unitId = 10L, propertyId = 1L, leaseStartMillis = now, leaseEndMillis = now + 86_400_000L, rentAmount = 2500.0)
        val tenant2 = TenantEntity(id = 52L, fullName = "اسم متطابق", primaryPhone = "0550000052", unitId = 10L, propertyId = 1L, leaseStartMillis = now, leaseEndMillis = now + 86_400_000L, rentAmount = 2500.0)
        val installmentForTenant2 = ScheduledInstallmentEntity(
            id = 702L,
            installmentKey = "INST-702",
            tenantId = 52L,
            tenantNameSnapshot = "اسم متطابق",
            dueDateMillis = now,
            periodStartMillis = now,
            periodEndMillis = now,
            expectedHalalas = 250_000L
        )
        val paymentLinkedByInstallmentOnly = PaymentEntity(
            id = 802L,
            receiptNumber = "R-802",
            tenantId = null,
            installmentId = 702L,
            tenantNameSnapshot = "اسم مختلف تماماً",
            amount = 2500.0,
            dueDateMillis = now,
            status = PaymentStatus.PENDING.name
        )

        // 1. Resolves tenantId via paymentId -> installmentId even when payment.tenantId is null and name differs
        val byInstallment = NotificationDeepLinkResolver.resolve(
            request = NotificationDeepLinkRequest(
                navRoute = NavRoutes.FINANCIALS,
                category = NotificationCategory.RENT_PAYMENT.name,
                targetEntityId = 802L,
                paymentId = 802L
            ),
            tenants = listOf(tenant1, tenant2),
            payments = listOf(paymentLinkedByInstallmentOnly),
            scheduledInstallments = listOf(installmentForTenant2),
            units = listOf(unit1)
        )
        assertEquals(NavRoutes.tenantDetail(52L), byInstallment.route)
        assertFalse(byInstallment.redirectedFromDeletedEntity)

        // 2. Preserves existing working routes
        val contractExpiry = NotificationDeepLinkResolver.resolve(
            request = NotificationDeepLinkRequest(
                navRoute = NavRoutes.CONTRACTS_ARCHIVE,
                category = NotificationCategory.CONTRACT_EXPIRY.name,
                targetEntityId = 51L,
                tenantId = 51L
            ),
            tenants = listOf(tenant1, tenant2),
            payments = emptyList(),
            scheduledInstallments = emptyList(),
            units = listOf(unit1)
        )
        assertEquals(NavRoutes.CONTRACTS_ARCHIVE, contractExpiry.route)

        val taskReminder = NotificationDeepLinkResolver.resolve(
            request = NotificationDeepLinkRequest(
                navRoute = NavRoutes.CALENDAR_TASKS,
                category = NotificationCategory.TASK_REMINDER.name,
                targetEntityId = 301L
            ),
            tenants = listOf(tenant1),
            payments = emptyList(),
            scheduledInstallments = emptyList(),
            units = listOf(unit1)
        )
        assertEquals(NavRoutes.CALENDAR_TASKS, taskReminder.route)

        val maintenanceExpense = NotificationDeepLinkResolver.resolve(
            request = NotificationDeepLinkRequest(
                navRoute = NavRoutes.FINANCIALS,
                category = NotificationCategory.MAINTENANCE.name,
                targetEntityId = 201L
            ),
            tenants = listOf(tenant1),
            payments = emptyList(),
            scheduledInstallments = emptyList(),
            units = listOf(unit1)
        )
        assertEquals(NavRoutes.FINANCIALS, maintenanceExpense.route)

        val maintenanceUnit = NotificationDeepLinkResolver.resolve(
            request = NotificationDeepLinkRequest(
                navRoute = NavRoutes.unitDetail(10L),
                category = NotificationCategory.MAINTENANCE.name,
                targetEntityId = 10L
            ),
            tenants = listOf(tenant1),
            payments = emptyList(),
            scheduledInstallments = emptyList(),
            units = listOf(unit1)
        )
        assertEquals(NavRoutes.unitDetail(10L), maintenanceUnit.route)

        val testNotification = NotificationDeepLinkResolver.resolve(
            request = NotificationDeepLinkRequest(
                navRoute = NavRoutes.DASHBOARD,
                category = NotificationCategory.RENT_PAYMENT.name
            ),
            tenants = listOf(tenant1),
            payments = emptyList(),
            scheduledInstallments = emptyList(),
            units = listOf(unit1)
        )
        assertEquals(NavRoutes.DASHBOARD, testNotification.route)

        // 3. Planner also preserves tasks/maintenance/contracts routes
        val plan = NotificationPlanner.computePlan(
            properties = listOf(prop),
            units = listOf(unit1),
            tenants = listOf(tenant1),
            payments = emptyList(),
            expenses = listOf(ExpenseEntity(id = 201L, title = "إصلاح", category = ExpenseCategory.MAINTENANCE.name, amount = 500.0, dateMillis = now, status = ExpenseStatus.PENDING.name)),
            tasks = listOf(TaskEventEntity(id = 301L, title = "معاينة", category = TaskCategory.VIEWING.name, dueDateMillis = now - 60_000L, isCompleted = false)),
            settings = CompanySettings(),
            nowMillis = now
        )
        assertEquals(NavRoutes.CONTRACTS_ARCHIVE, plan.dueItems.first { it.category == NotificationCategory.CONTRACT_EXPIRY }.targetRoute)
        assertEquals(NavRoutes.CALENDAR_TASKS, plan.dueItems.first { it.category == NotificationCategory.TASK_REMINDER }.targetRoute)
        assertEquals(NavRoutes.FINANCIALS, plan.dueItems.first { it.category == NotificationCategory.MAINTENANCE && it.targetEntityId == 201L }.targetRoute)
        assertEquals(NavRoutes.unitDetail(10L), plan.dueItems.first { it.category == NotificationCategory.MAINTENANCE && it.targetEntityId == 10L }.targetRoute)
    }
}
