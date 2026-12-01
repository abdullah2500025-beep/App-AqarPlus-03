package com.example

import com.example.data.local.CompanySettings
import com.example.data.local.DateFormatOption
import com.example.data.local.NumberFormatOption
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.toDomain
import com.example.domain.payments.RiyadhDate
import com.example.notifications.NotificationPlanner
import com.example.utils.Formatters
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

class DeviceLocalDateTimePhase1Test {

    private lateinit var originalTimeZone: TimeZone

    @Before
    fun saveTimeZone() {
        originalTimeZone = TimeZone.getDefault()
        Formatters.configure(
            dateFormatKey = DateFormatOption.YYYY_MM_DD.key,
            numberFormatKey = NumberFormatOption.LATIN.key,
            languageCode = "en"
        )
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(originalTimeZone)
        Formatters.configure(
            dateFormatKey = DateFormatOption.YYYY_MM_DD.key,
            numberFormatKey = NumberFormatOption.LATIN.key,
            languageCode = "ar"
        )
    }

    private fun instantIn(tzId: String, year: Int, monthOneBased: Int, day: Int, hour: Int = 0, minute: Int = 0, second: Int = 0, millis: Int = 0): Long {
        return GregorianCalendar(TimeZone.getTimeZone(tzId), Locale.US).apply {
            clear()
            set(year, monthOneBased - 1, day, hour, minute, second)
            set(GregorianCalendar.MILLISECOND, millis)
        }.timeInMillis
    }

    @Test
    fun timezoneChange_updatesFormattersCacheAndUnifiedLocalCalendar() {
        // 2026-06-15 22:30:00 UTC is 2026-06-16 01:30 AM in Asia/Riyadh (UTC+3),
        // 2026-06-15 23:30 in Europe/London (BST UTC+1),
        // and 2026-06-15 18:30 in America/New_York (EDT UTC-4).
        val instant = instantIn("UTC", 2026, 6, 15, 22, 30, 0, 0)

        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        assertEquals(RiyadhDate(2026, 6, 16), RiyadhDate.fromEpochMillis(instant))
        assertEquals(RiyadhDate(2026, 6, 16).toEpochDay(), NotificationPlanner.dayEpoch(instant))
        assertEquals("2026/06/16", Formatters.formatDate(instant))
        assertTrue(Formatters.formatDateTime(instant).contains("01:30"))
        assertEquals("June 2026", Formatters.formatMonthYear(instant))
        assertEquals("20260616_013000", Formatters.formatFileTimestamp(instant))

        // Switch default timezone on the SAME thread; cached SimpleDateFormat instances must invalidate immediately.
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        assertEquals(RiyadhDate(2026, 6, 15), RiyadhDate.fromEpochMillis(instant))
        assertEquals(RiyadhDate(2026, 6, 15).toEpochDay(), NotificationPlanner.dayEpoch(instant))
        assertEquals("2026/06/15", Formatters.formatDate(instant))
        assertTrue(Formatters.formatDateTime(instant).contains("11:30"))
        assertEquals("20260615_233000", Formatters.formatFileTimestamp(instant))

        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        assertEquals(RiyadhDate(2026, 6, 15), RiyadhDate.fromEpochMillis(instant))
        assertEquals(RiyadhDate(2026, 6, 15).toEpochDay(), NotificationPlanner.dayEpoch(instant))
        assertEquals("2026/06/15", Formatters.formatDate(instant))
        assertTrue(Formatters.formatDateTime(instant).contains("06:30"))
        assertEquals("20260615_183000", Formatters.formatFileTimestamp(instant))
    }

    @Test
    fun notificationPlanner_dayEpochDoesNotShiftMinusOneInPositiveTimezones() {
        val sampleDate = RiyadhDate(2026, 5, 10)
        listOf("Asia/Riyadh", "Asia/Tokyo", "Europe/London", "UTC", "America/New_York").forEach { tzId ->
            TimeZone.setDefault(TimeZone.getTimeZone(tzId))
            val localMidnight = sampleDate.toStartOfDayMillis()
            val localLateNight = sampleDate.toEndOfDayMillis()
            assertEquals(sampleDate.toEpochDay(), NotificationPlanner.dayEpoch(localMidnight))
            assertEquals(sampleDate.toEpochDay(), NotificationPlanner.dayEpoch(localLateNight))
        }
    }

    @Test
    fun midnightCrossing_transitionsDayBoundariesAndPaymentOverdueState() {
        listOf("Asia/Riyadh", "America/New_York").forEach { tzId ->
            TimeZone.setDefault(TimeZone.getTimeZone(tzId))
            val may10 = RiyadhDate(2026, 5, 10)
            val may11 = RiyadhDate(2026, 5, 11)

            val beforeMidnight = may10.toEndOfDayMillis() // 23:59:59.999
            val atMidnight = may11.toStartOfDayMillis()   // 00:00:00.000
            val calculatedNextMidnight = RiyadhDate.nextMidnightMillis(beforeMidnight)

            assertEquals(atMidnight, calculatedNextMidnight)
            assertFalse(RiyadhDate.isSameLocalDay(beforeMidnight, atMidnight))
            assertEquals(
                NotificationPlanner.dayEpoch(beforeMidnight) + 1L,
                NotificationPlanner.dayEpoch(atMidnight)
            )

            val paymentDueMay10 = PaymentEntity(
                id = 501L,
                receiptNumber = "R-501",
                tenantNameSnapshot = "Tenant A",
                amount = 1000.0,
                dueDateMillis = may10.toStartOfDayMillis(),
                status = PaymentStatus.PENDING.name
            )
            val settings = CompanySettings(
                notificationsEnabled = true,
                notifyRentDue = true,
                notifyContractExpiry = false,
                notifyTasks = false,
                notifyMaintenance = false,
                rentReminderDaysBefore = 0,
                reminderHourOfDay = 9,
                languageCode = "en"
            )

            // At 23:59:59.999 on May 10, payment is due today (already passed 09:00 AM), NOT overdue yet.
            val planBeforeMidnight = NotificationPlanner.computePlan(
                properties = emptyList(),
                units = emptyList(),
                tenants = emptyList(),
                payments = listOf(paymentDueMay10),
                expenses = emptyList(),
                tasks = emptyList(),
                settings = settings,
                nowMillis = beforeMidnight
            )
            assertTrue(planBeforeMidnight.allItems.any { it.dedupKey.startsWith("pay_due_501_") })
            assertFalse(planBeforeMidnight.allItems.any { it.dedupKey.startsWith("pay_overdue_501_") })

            // At 00:00:00.000 on May 11, payment crosses midnight and immediately becomes 1 day overdue.
            val planAtMidnight = NotificationPlanner.computePlan(
                properties = emptyList(),
                units = emptyList(),
                tenants = emptyList(),
                payments = listOf(paymentDueMay10),
                expenses = emptyList(),
                tasks = emptyList(),
                settings = settings,
                nowMillis = atMidnight
            )
            val overdueItem = planAtMidnight.dueItems.firstOrNull { it.dedupKey == "pay_overdue_501_b0" }
            assertTrue(overdueItem != null)
            assertTrue(overdueItem!!.body.contains("1 day(s) overdue"))
        }
    }

    @Test
    fun dstSpringForward23HourDay_maintainsExactCalendarDayAndReminderCalculations() {
        // US DST spring-forward: 2026-03-08 in America/New_York has 23 hours (02:00 jumps to 03:00).
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        val mar7 = RiyadhDate(2026, 3, 7)
        val mar8 = RiyadhDate(2026, 3, 8)
        val mar9 = RiyadhDate(2026, 3, 9)
        val mar11 = RiyadhDate(2026, 3, 11)

        // Exact 23-hour day check
        assertEquals(23L * 3_600_000L, mar9.toStartOfDayMillis() - mar8.toStartOfDayMillis())
        assertEquals(mar9.toStartOfDayMillis(), RiyadhDate.nextMidnightMillis(mar8.toStartOfDayMillis()))
        assertEquals(1, mar8.daysUntil(mar9))
        assertEquals(4L, Formatters.daysRemaining(endMillis = mar11.toStartOfDayMillis(), nowMillis = mar7.toStartOfDayMillis()))

        val settings = CompanySettings(
            notificationsEnabled = true,
            notifyRentDue = true,
            notifyContractExpiry = true,
            notifyTasks = false,
            notifyMaintenance = false,
            rentReminderDaysBefore = 3,
            contractReminderDaysBefore = 3,
            reminderHourOfDay = 9,
            languageCode = "en"
        )
        val paymentMar11 = PaymentEntity(
            id = 601L,
            receiptNumber = "R-601",
            tenantNameSnapshot = "DST Payment",
            amount = 2000.0,
            dueDateMillis = mar11.toStartOfDayMillis(),
            status = PaymentStatus.PENDING.name
        )
        val contractMar11 = TenantEntity(
            id = 602L,
            fullName = "DST Tenant",
            primaryPhone = "0500000000",
            leaseStartMillis = RiyadhDate(2025, 3, 11).toStartOfDayMillis(),
            leaseEndMillis = mar11.toStartOfDayMillis(),
            rentAmount = 2000.0,
            isActive = true
        )

        val nowMar8Morning = mar8.toAtHourMillis(8, 0)
        val plan = NotificationPlanner.computePlan(
            properties = emptyList(),
            units = emptyList(),
            tenants = listOf(contractMar11),
            payments = listOf(paymentMar11),
            expenses = emptyList(),
            tasks = emptyList(),
            settings = settings,
            nowMillis = nowMar8Morning
        )

        // 2026-03-11 minus 3 calendar days across spring-forward must land on 2026-03-08 09:00 local time.
        val upcomingPay = plan.futureItems.firstOrNull { it.dedupKey.startsWith("pay_upcoming_601_") }
        assertTrue(upcomingPay != null)
        assertEquals(mar8.toAtHourMillis(9, 0), upcomingPay!!.triggerAtMillis)

        // Contract due in 3 calendar days across 23h DST gap must still report "3 day(s) remaining" and exact triggers.
        val contract3d = plan.futureItems.firstOrNull { it.dedupKey.startsWith("contract_602_3d_") }
        assertTrue(contract3d != null)
        assertTrue(contract3d!!.body.contains("3 day(s) remaining"))
        assertEquals(mar8.toAtHourMillis(9, 0), contract3d.triggerAtMillis)
    }

    @Test
    fun dstFallBack25HourDay_maintainsExactCalendarDayAndOverdueBucket() {
        // US DST fall-back: 2026-11-01 in America/New_York has 25 hours (01:00 occurs twice).
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        val oct31 = RiyadhDate(2026, 10, 31)
        val nov1 = RiyadhDate(2026, 11, 1)
        val nov2 = RiyadhDate(2026, 11, 2)

        assertEquals(25L * 3_600_000L, nov2.toStartOfDayMillis() - nov1.toStartOfDayMillis())
        assertEquals(nov2.toStartOfDayMillis(), RiyadhDate.nextMidnightMillis(nov1.toStartOfDayMillis()))
        assertEquals(1L, Formatters.daysRemaining(endMillis = nov2.toStartOfDayMillis(), nowMillis = nov1.toStartOfDayMillis()))
        assertEquals(2L, Formatters.daysRemaining(endMillis = nov2.toStartOfDayMillis(), nowMillis = oct31.toStartOfDayMillis()))

        val taskDueNov1Midnight = nov1.toStartOfDayMillis()
        assertTrue(RiyadhDate.isMidnightLocalTime(taskDueNov1Midnight))
        assertEquals(
            nov1.toAtHourMillis(9, 0),
            NotificationPlanner.resolveTaskTriggerMillis(taskDueNov1Midnight, defaultHour = 9)
        )

        val overdueTask = TaskEventEntity(
            id = 701L,
            title = "Inspect HVAC",
            category = TaskCategory.MAINTENANCE.name,
            dueDateMillis = oct31.toStartOfDayMillis(),
            isCompleted = false
        )
        val settings = CompanySettings(
            notificationsEnabled = true,
            notifyRentDue = false,
            notifyContractExpiry = false,
            notifyTasks = true,
            notifyMaintenance = false,
            reminderHourOfDay = 9,
            languageCode = "en"
        )
        val plan = NotificationPlanner.computePlan(
            properties = emptyList(),
            units = emptyList(),
            tenants = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            tasks = listOf(overdueTask),
            settings = settings,
            nowMillis = nov2.toAtHourMillis(10, 0)
        )
        assertTrue(plan.dueItems.any { it.dedupKey == "task_overdue_701_b0" })
    }

    @Test
    fun civilDueDateAndLegacyEpochMillis_stayConsistentAcrossTimezoneChanges() {
        val originalRiyadhTz = TimeZone.getTimeZone("Asia/Riyadh")
        TimeZone.setDefault(originalRiyadhTz)
        val legacyDueMillis = RiyadhDate(2026, 7, 1).toStartOfDayMillis()

        val entity = ScheduledInstallmentEntity(
            id = 801L,
            installmentKey = "k_801",
            dueDateIso = "2026-07-01",
            dueDateMillis = legacyDueMillis,
            periodStartMillis = legacyDueMillis,
            periodEndMillis = RiyadhDate(2026, 7, 31).toEndOfDayMillis(),
            expectedHalalas = 100_000L
        )

        // Switching timezone must preserve the civil ISO dueDate and must NOT rewrite or shift stored legacy epochMillis to noon.
        listOf("Asia/Riyadh", "Europe/London", "America/New_York", "UTC").forEach { tzId ->
            TimeZone.setDefault(TimeZone.getTimeZone(tzId))
            val domain = entity.toDomain()
            assertEquals(RiyadhDate(2026, 7, 1), domain.dueDate)
            assertEquals(legacyDueMillis, domain.dueDateMillis)
            assertEquals("2026-07-01", domain.dueDate.toIsoDate())
        }
    }
}
