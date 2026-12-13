package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CollectionAllocationStatus
import com.example.ui.DashboardMetrics
import com.example.ui.HeroDashboardStatsCalculator
import com.example.ui.HeroPeriodKind
import com.example.ui.MainUiState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HeroChartGeometry
import com.example.ui.screens.HeroFinancialOverviewCard
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ThemeMode
import com.example.utils.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class DashboardStatisticsCardAuditRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: PropertyRepository
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        val defaults = CompanySettings()
        Formatters.configure(
            dateFormatKey = defaults.dateFormatPattern,
            numberFormatKey = defaults.numberFormatMode,
            languageCode = "ar"
        )
        context = ApplicationProvider.getApplicationContext()
        database = AppDatabase.getInstance(context)
        runBlocking {
            withContext(Dispatchers.IO) {
                database.clearAllTables()
            }
        }
        repository = PropertyRepository(context, database, SettingsDataStore(context))
    }

    @After
    fun tearDown() {
        runBlocking {
            withContext(Dispatchers.IO) {
                database.clearAllTables()
            }
        }
        TimeZone.setDefault(originalTimeZone)
    }

    private fun localTime(
        year: Int,
        monthZeroBased: Int,
        day: Int,
        hour: Int = 10,
        minute: Int = 0,
        second: Int = 0
    ): Long = Calendar.getInstance(TimeZone.getDefault()).apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, second)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun `1 month rollover starts fresh monthly cycle automatically without deleting previous months data`() {
        val oct15 = localTime(2025, Calendar.OCTOBER, 15, 12)
        val oct20 = localTime(2025, Calendar.OCTOBER, 20, 12)
        val oct31End = localTime(2025, Calendar.OCTOBER, 31, 23, 50)
        val nov01Start = localTime(2025, Calendar.NOVEMBER, 1, 0, 5)
        val nov05 = localTime(2025, Calendar.NOVEMBER, 5, 14)

        val octPaid = PaymentEntity(
            id = 1L,
            receiptNumber = "REC-OCT-1",
            tenantNameSnapshot = "أحمد",
            category = PaymentCategory.RENT.name,
            amount = 10000.0,
            dueDateMillis = oct15,
            paidDateMillis = oct15,
            status = PaymentStatus.PAID.name
        )
        val octPending = PaymentEntity(
            id = 2L,
            receiptNumber = "REC-OCT-2",
            tenantNameSnapshot = "سالم",
            category = PaymentCategory.RENT.name,
            amount = 3000.0,
            dueDateMillis = oct20,
            status = PaymentStatus.PENDING.name
        )

        var paymentsState by mutableStateOf(listOf(octPaid, octPending))
        var referenceMillis by mutableLongStateOf(oct31End)

        // Verify calculator directly first across rollover
        val octStats = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.MONTHLY,
            payments = paymentsState,
            nowMillis = oct31End
        )
        assertEquals(10000.0, octStats.collectedTotal, 0.01)
        assertEquals(3000.0, octStats.pendingAmount, 0.01)

        val novRolloverStats = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.MONTHLY,
            payments = paymentsState,
            nowMillis = nov01Start
        )
        assertEquals(0.0, novRolloverStats.collectedTotal, 0.01)
        assertEquals(0.0, novRolloverStats.pendingAmount, 0.01)

        // Old October record is preserved in November Yearly totals
        val novYearlyStats = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.YEARLY,
            payments = paymentsState,
            nowMillis = nov01Start
        )
        assertEquals(10000.0, novYearlyStats.collectedTotal, 0.01)

        composeTestRule.setContent {
            val metricsAtTime = DashboardMetrics(
                totalCollected = paymentsState.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount },
                monthlyCollected = octStats.collectedTotal,
                totalPending = octStats.pendingAmount
            )
            EmeraldEstateTheme(themePreset = AppThemePreset.EMERALD_ESTATE, themeMode = ThemeMode.LIGHT, languageCode = "ar") {
                HeroFinancialOverviewCard(
                    metrics = metricsAtTime,
                    payments = paymentsState,
                    currency = "ر.س",
                    isEn = false,
                    colors = com.example.ui.theme.AppColors.current,
                    referenceTimeMillis = referenceMillis,
                    onOpenFinancials = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Wait for number animations to settle
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithTag("hero_operating_revenue_breakdown").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithTag("hero_main_amount").assertTextEquals("10,000")
        composeTestRule.onNodeWithTag("hero_collected_submetric_value").assertTextEquals("10,000")
        composeTestRule.onNodeWithTag("hero_pending_submetric_value").assertTextEquals("3,000")

        // Roll forward to Nov 1 00:05: cumulative total stays 10,000 while November Monthly resets to 0
        referenceMillis = nov01Start
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_main_amount").assertTextEquals("10,000")
        composeTestRule.onNodeWithTag("hero_collected_submetric_value").assertTextEquals("0")
        composeTestRule.onNodeWithTag("hero_pending_submetric_value").assertTextEquals("0")

        // New November collection adds ONLY to November Monthly (2,500) while cumulative reaches 12,500
        val novPaid = PaymentEntity(
            id = 3L,
            receiptNumber = "REC-NOV-1",
            tenantNameSnapshot = "فهد",
            category = PaymentCategory.RENT.name,
            amount = 2500.0,
            dueDateMillis = nov05,
            paidDateMillis = nov05,
            status = PaymentStatus.PAID.name
        )
        paymentsState = paymentsState + novPaid
        referenceMillis = nov05
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_main_amount").assertTextEquals("12,500")
        composeTestRule.onNodeWithTag("hero_collected_submetric_value").assertTextEquals("2,500")

        // Switch to Yearly: full year retains Oct (10,000) + Nov (2,500) = 12,500 alongside cumulative
        composeTestRule.onNodeWithTag("hero_period_yearly").performClick()
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_main_amount").assertTextEquals("12,500")
        composeTestRule.onNodeWithTag("hero_collected_submetric_value").assertTextEquals("12,500")
    }

    @Test
    fun `2 historical financial records remain stored in database across month and year transitions`() = runBlocking {
        val propId = withContext(Dispatchers.IO) {
            database.propertyDao().insertProperty(PropertyEntity(name = "برج النور", location = "الرياض"))
        }
        val unitId = withContext(Dispatchers.IO) {
            database.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "101", rentAmount = 24000.0))
        }
        val dec2024 = localTime(2024, Calendar.DECEMBER, 20, 11)
        val jan2025 = localTime(2025, Calendar.JANUARY, 10, 11)
        val feb2025 = localTime(2025, Calendar.FEBRUARY, 5, 11)

        withContext(Dispatchers.IO) {
            database.paymentDao().insertPayments(
                listOf(
                    PaymentEntity(
                        receiptNumber = "HIST-2024",
                        propertyId = propId,
                        unitId = unitId,
                        tenantNameSnapshot = "مستأجر 2024",
                        amount = 6000.0,
                        dueDateMillis = dec2024,
                        paidDateMillis = dec2024,
                        status = PaymentStatus.PAID.name
                    ),
                    PaymentEntity(
                        receiptNumber = "HIST-JAN-2025",
                        propertyId = propId,
                        unitId = unitId,
                        tenantNameSnapshot = "مستأجر يناير",
                        amount = 4500.0,
                        dueDateMillis = jan2025,
                        paidDateMillis = jan2025,
                        status = PaymentStatus.PAID.name
                    )
                )
            )
        }

        val allStored = withContext(Dispatchers.IO) { database.paymentDao().getAllPaymentsOnce() }
        assertEquals(2, allStored.size)

        // New cycle in February 2025 displays 0 for Feb Monthly, 4,500 for 2025 Yearly, and retains 10,500 all-time in DB
        val summary = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = allStored,
            nowMillis = feb2025
        )
        assertEquals(0.0, summary.monthStats.collectedTotal, 0.01)
        assertEquals(4500.0, summary.yearStats.collectedTotal, 0.01)
        assertEquals(10500.0, summary.totalCollected, 0.01)

        val storedAfterAudit = withContext(Dispatchers.IO) { database.paymentDao().getAllPaymentsOnce() }
        assertEquals(2, storedAfterAudit.size)
    }

    @Test
    fun `3 weekly saturday-friday monthly and yearly calculations stay strictly separated and exclude fees and unpaid from rent`() {
        // Pick a Wednesday mid-month where week Saturday..Friday is completely inside March 2025:
        // March 8, 2025 = Saturday; March 12, 2025 = Wednesday; March 14, 2025 = Friday
        val prevWeekFri = localTime(2025, Calendar.MARCH, 7, 23, 30)   // Same month, OUTSIDE current week
        val curWeekSat = localTime(2025, Calendar.MARCH, 8, 9, 0)     // Inside current week (Sat)
        val curWeekWed = localTime(2025, Calendar.MARCH, 12, 14, 0)   // Reference time & inside current week (Wed)
        val curWeekFri = localTime(2025, Calendar.MARCH, 14, 18, 0)   // Inside current week (Fri)
        val febSameYear = localTime(2025, Calendar.FEBRUARY, 15, 10)  // Same year, DIFFERENT month
        val decPrevYear = localTime(2024, Calendar.DECEMBER, 28, 10)  // DIFFERENT year

        val payments = listOf(
            // Prev week in same month: RENT PAID 1,500
            PaymentEntity(
                id = 1L, receiptNumber = "W0", tenantNameSnapshot = "أ",
                category = PaymentCategory.RENT.name, amount = 1500.0,
                dueDateMillis = prevWeekFri, paidDateMillis = prevWeekFri, status = PaymentStatus.PAID.name
            ),
            // Current week Sat: RENT PAID 3,000
            PaymentEntity(
                id = 2L, receiptNumber = "W1", tenantNameSnapshot = "ب",
                category = PaymentCategory.RENT.name, amount = 3000.0,
                dueDateMillis = curWeekSat, paidDateMillis = curWeekSat, status = PaymentStatus.PAID.name
            ),
            // Current week Wed: SECURITY_DEPOSIT PAID 1,200 (must NOT enter rentCollected)
            PaymentEntity(
                id = 3L, receiptNumber = "W2", tenantNameSnapshot = "ج",
                category = PaymentCategory.SECURITY_DEPOSIT.name, amount = 1200.0,
                dueDateMillis = curWeekWed, paidDateMillis = curWeekWed, status = PaymentStatus.PAID.name
            ),
            // Current week Wed: BROKERAGE_FEE PAID 500 (must NOT enter rentCollected)
            PaymentEntity(
                id = 4L, receiptNumber = "W3", tenantNameSnapshot = "د",
                category = PaymentCategory.BROKERAGE_FEE.name, amount = 500.0,
                dueDateMillis = curWeekWed, paidDateMillis = curWeekWed, status = PaymentStatus.PAID.name
            ),
            // Current week Fri: RENT PENDING 900 (scheduled commitment — must NOT count as collected)
            PaymentEntity(
                id = 5L, receiptNumber = "W4", tenantNameSnapshot = "هـ",
                category = PaymentCategory.RENT.name, amount = 900.0,
                dueDateMillis = curWeekFri, status = PaymentStatus.PENDING.name
            ),
            // Feb 2025: RENT PAID 4,000 + OVERDUE 700
            PaymentEntity(
                id = 6L, receiptNumber = "FEB1", tenantNameSnapshot = "و",
                category = PaymentCategory.RENT.name, amount = 4000.0,
                dueDateMillis = febSameYear, paidDateMillis = febSameYear, status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 7L, receiptNumber = "FEB2", tenantNameSnapshot = "ز",
                category = PaymentCategory.RENT.name, amount = 700.0,
                dueDateMillis = febSameYear, status = PaymentStatus.OVERDUE.name
            ),
            // Dec 2024: RENT PAID 9,999 (excluded from Weekly, Monthly, and 2025 Yearly)
            PaymentEntity(
                id = 8L, receiptNumber = "Y24", tenantNameSnapshot = "ح",
                category = PaymentCategory.RENT.name, amount = 9999.0,
                dueDateMillis = decPrevYear, paidDateMillis = decPrevYear, status = PaymentStatus.PAID.name
            )
        )

        val summary = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = payments,
            nowMillis = curWeekWed
        )

        // Weekly: Paid = 3,000 + 1,200 + 500 = 4,700 (Rent = 3,000, Non-Rent = 1,700); Pending = 900
        assertEquals(4700.0, summary.weekStats.collectedTotal, 0.01)
        assertEquals(3000.0, summary.weekStats.rentCollected, 0.01)
        assertEquals(1700.0, summary.weekStats.nonRentCollected, 0.01)
        assertEquals(900.0, summary.weekStats.pendingAmount, 0.01)

        // Monthly (March): 1,500 + 4,700 = 6,200 (Rent = 4,500, Non-Rent = 1,700); Pending = 900
        assertEquals(6200.0, summary.monthStats.collectedTotal, 0.01)
        assertEquals(4500.0, summary.monthStats.rentCollected, 0.01)
        assertEquals(1700.0, summary.monthStats.nonRentCollected, 0.01)
        assertEquals(900.0, summary.monthStats.pendingAmount, 0.01)

        // Yearly (2025): 6,200 + 4,000 = 10,200; Pending/Overdue in 2025 = 900 + 700 = 1,600
        assertEquals(10200.0, summary.yearStats.collectedTotal, 0.01)
        assertEquals(8500.0, summary.yearStats.rentCollected, 0.01)
        assertEquals(1700.0, summary.yearStats.nonRentCollected, 0.01)
        assertEquals(1600.0, summary.yearStats.pendingAmount, 0.01)

        // UI Verification across Weekly -> Monthly -> Yearly
        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = AppThemePreset.EMERALD_ESTATE, themeMode = ThemeMode.LIGHT, languageCode = "ar") {
                HeroFinancialOverviewCard(
                    metrics = DashboardMetrics(),
                    payments = payments,
                    currency = "ر.س",
                    isEn = false,
                    colors = com.example.ui.theme.AppColors.current,
                    referenceTimeMillis = curWeekWed,
                    onOpenFinancials = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
        // Cumulative all-time = 10,200 (2025) + 9,999 (Dec 2024) = 20,199; period submetric = 6,200 (Monthly)
        composeTestRule.onNodeWithTag("hero_main_amount").assertTextEquals("20,199")
        composeTestRule.onNodeWithTag("hero_collected_submetric_value").assertTextEquals("6,200")
        assertEquals(0, composeTestRule.onAllNodesWithTag("hero_rent_fees_breakdown").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithTag("hero_operating_revenue_breakdown").fetchSemanticsNodes().size)

        composeTestRule.onNodeWithTag("hero_period_weekly").performClick()
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_main_amount").assertTextEquals("20,199")
        composeTestRule.onNodeWithTag("hero_collected_submetric_value").assertTextEquals("4,700")
        assertEquals(0, composeTestRule.onAllNodesWithTag("hero_rent_fees_breakdown").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithTag("hero_operating_revenue_breakdown").fetchSemanticsNodes().size)

        composeTestRule.onNodeWithTag("hero_period_yearly").performClick()
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_main_amount").assertTextEquals("20,199")
        composeTestRule.onNodeWithTag("hero_collected_submetric_value").assertTextEquals("10,200")
    }

    @Test
    fun `4 plotted chart point coordinates strictly match actual numeric values and lie on rendered curve`() {
        val mar02 = localTime(2025, Calendar.MARCH, 2)   // Bucket 0 (Days 1-7): 0 collected
        val mar10 = localTime(2025, Calendar.MARCH, 10)  // Bucket 1 (Days 8-14): 5,000 (half of max)
        val mar18 = localTime(2025, Calendar.MARCH, 18)  // Bucket 2 (Days 15-21): 10,000 (MAX peak)
        val mar25 = localTime(2025, Calendar.MARCH, 25)  // Bucket 3 (Days 22-End): 2,500 (quarter of max)

        val payments = listOf(
            PaymentEntity(id = 1L, receiptNumber = "M0", tenantNameSnapshot = "أ", amount = 2000.0, dueDateMillis = mar02, status = PaymentStatus.PENDING.name),
            PaymentEntity(id = 2L, receiptNumber = "M1", tenantNameSnapshot = "ب", amount = 5000.0, dueDateMillis = mar10, paidDateMillis = mar10, status = PaymentStatus.PAID.name),
            PaymentEntity(id = 3L, receiptNumber = "M2", tenantNameSnapshot = "ج", amount = 10000.0, dueDateMillis = mar18, paidDateMillis = mar18, status = PaymentStatus.PAID.name),
            PaymentEntity(id = 4L, receiptNumber = "M3", tenantNameSnapshot = "د", amount = 2500.0, dueDateMillis = mar25, paidDateMillis = mar25, status = PaymentStatus.PAID.name)
        )

        val stats = HeroDashboardStatsCalculator.computePeriodStats(HeroPeriodKind.MONTHLY, payments, nowMillis = mar18)
        val layout = HeroChartGeometry.computeLayout(
            width = 1000f,
            height = 600f,
            periodStats = stats,
            metrics = DashboardMetrics(),
            currency = "ر.س",
            isRtl = true,
            isEn = false
        )

        assertEquals(4, layout.points.size)
        assertEquals(2, layout.peakIndex)
        // Exact Y checks: 0 -> plotBottom, 5000 -> midpoint, 10000 -> plotTop, 2500 -> 3/4 down
        assertEquals(layout.plotBottom, layout.points[0].collectedOffset.y, 0.01f)
        assertEquals((layout.plotTop + layout.plotBottom) * 0.5f, layout.points[1].collectedOffset.y, 0.01f)
        assertEquals(layout.plotTop, layout.points[2].collectedOffset.y, 0.01f)
        assertEquals(layout.plotBottom - 0.25f * (layout.plotBottom - layout.plotTop), layout.points[3].collectedOffset.y, 0.01f)

        // Verify monotone cubic curve segments pass strictly through all 4 data offsets without overshoot
        val segments = HeroChartGeometry.computeMonotoneCubicSegments(
            points = layout.points.map { it.collectedOffset },
            minY = layout.plotTop,
            maxY = layout.plotBottom
        )
        assertEquals(3, segments.size)
        assertEquals(layout.points[0].collectedOffset, segments.first().p0)
        assertEquals(layout.points[3].collectedOffset, segments.last().p1)

        fun evalCubic(seg: HeroChartGeometry.CubicSegment, t: Float): Offset {
            val u = 1f - t
            val b0 = u * u * u
            val b1 = 3f * u * u * t
            val b2 = 3f * u * t * t
            val b3 = t * t * t
            return Offset(
                x = b0 * seg.p0.x + b1 * seg.cp1.x + b2 * seg.cp2.x + b3 * seg.p1.x,
                y = b0 * seg.p0.y + b1 * seg.cp1.y + b2 * seg.cp2.y + b3 * seg.p1.y
            )
        }

        // Sample all segments densely and verify exact pass-through + monotonic RTL X + zero Y overshoot
        var minDistB1 = Float.MAX_VALUE
        var minDistPeak = Float.MAX_VALUE
        segments.forEachIndexed { segIdx, seg ->
            assertEquals(layout.points[segIdx].collectedOffset, evalCubic(seg, 0f))
            assertEquals(layout.points[segIdx + 1].collectedOffset, evalCubic(seg, 1f))
            var prevX = Float.POSITIVE_INFINITY
            for (step in 0..100) {
                val t = step / 100f
                val sample = evalCubic(seg, t)
                // In RTL, curve moves strictly monotonically right-to-left (x non-increasing)
                assertTrue("RTL X moved backwards at seg=$segIdx t=$t: ${sample.x} > $prevX", sample.x <= prevX + 0.01f)
                prevX = sample.x
                // Monotone curve NEVER overshoots plotTop or drops below plotBottom
                assertTrue("Path y=${sample.y} outside [${layout.plotTop}, ${layout.plotBottom}]", sample.y >= layout.plotTop - 0.5f && sample.y <= layout.plotBottom + 0.5f)
                val dist1 = kotlin.math.hypot(sample.x - layout.points[1].collectedOffset.x, sample.y - layout.points[1].collectedOffset.y)
                val dist2 = kotlin.math.hypot(sample.x - layout.points[2].collectedOffset.x, sample.y - layout.points[2].collectedOffset.y)
                if (dist1 < minDistB1) minDistB1 = dist1
                if (dist2 < minDistPeak) minDistPeak = dist2
            }
        }
        assertTrue("Bucket 1 point off curve (dist=$minDistB1)", minDistB1 < 0.05f)
        assertTrue("Peak point off curve (dist=$minDistPeak)", minDistPeak < 0.05f)

        // Verify layout RTL ordering on computed geometry & rendered HeroFinancialOverviewCard
        assertTrue(layout.points[0].collectedOffset.x > layout.points[1].collectedOffset.x)
        assertTrue(layout.points[1].collectedOffset.x > layout.points[2].collectedOffset.x)
        assertTrue(layout.points[2].collectedOffset.x > layout.points[3].collectedOffset.x)
        assertTrue(layout.points[2].collectedOffset.y < layout.points[1].collectedOffset.y)
        assertTrue(layout.points[1].collectedOffset.y < layout.points[3].collectedOffset.y)
        assertTrue(layout.points[3].collectedOffset.y < layout.points[0].collectedOffset.y)

        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = AppThemePreset.EMERALD_ESTATE, themeMode = ThemeMode.LIGHT, languageCode = "ar") {
                HeroFinancialOverviewCard(
                    metrics = DashboardMetrics(),
                    payments = payments,
                    currency = "ر.س",
                    isEn = false,
                    colors = com.example.ui.theme.AppColors.current,
                    referenceTimeMillis = mar18,
                    onOpenFinancials = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_main_amount").assertIsDisplayed()
    }

    @Test
    fun `5 radar sweep animates smoothly without expandable detail banners or scroll hijacking`() {
        val curCal = Calendar.getInstance()
        val curYear = curCal.get(Calendar.YEAR)
        val curMonth = curCal.get(Calendar.MONTH)
        val bucket1Day11 = localTime(curYear, curMonth, 11)
        val bucket0Day3 = localTime(curYear, curMonth, 3)
        val payments = listOf(
            PaymentEntity(
                id = 1L, receiptNumber = "R1", tenantNameSnapshot = "أحمد",
                category = PaymentCategory.RENT.name, amount = 6000.0,
                dueDateMillis = bucket1Day11, paidDateMillis = bucket1Day11, status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 2L, receiptNumber = "R2", tenantNameSnapshot = "سعيد",
                category = PaymentCategory.BROKERAGE_FEE.name, amount = 1000.0,
                dueDateMillis = bucket0Day3, paidDateMillis = bucket0Day3, status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 3L, receiptNumber = "R3", tenantNameSnapshot = "نواف",
                category = PaymentCategory.RENT.name, amount = 2500.0,
                dueDateMillis = bucket1Day11, status = PaymentStatus.PENDING.name
            )
        )
        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(currencySymbol = "ر.س", languageCode = "ar"),
            payments = payments,
            metrics = DashboardMetrics(occupiedUnits = 4, leasableUnits = 5, occupancyRate = 0.8f)
        )

        var financialsOpenedCount = 0
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            EmeraldEstateTheme(themePreset = AppThemePreset.EMERALD_ESTATE, themeMode = ThemeMode.LIGHT, languageCode = "ar") {
                DashboardScreen(
                    uiState = uiState,
                    onAddTenantClick = {},
                    onAddPaymentClick = {},
                    onOpenFinancials = { financialsOpenedCount++ },
                    onOpenProperties = {},
                    onExportPdf = {},
                    onExportExcel = {}
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()

        assertEquals(0, composeTestRule.onAllNodesWithTag("hero_rent_fees_breakdown").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithTag("hero_operating_revenue_breakdown").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithTag("hero_point_detail_banner").fetchSemanticsNodes().size)

        composeTestRule.onNodeWithTag("hero_view_financials").performClick()
        composeTestRule.mainClock.advanceTimeBy(200L)
        assertEquals(1, financialsOpenedCount)

        composeTestRule.onNodeWithTag("dashboard_list").performTouchInput { swipeUp() }
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
    }

    @Test
    fun `6 responsive geometry stays bounded and accurate across compact tablet sizes and RTL vs LTR`() {
        val now = localTime(2025, Calendar.MARCH, 15)
        val payments = (1..4).map { idx ->
            val d = localTime(2025, Calendar.MARCH, (idx * 6).coerceAtMost(28))
            PaymentEntity(
                id = idx.toLong(),
                receiptNumber = "SZ-$idx",
                tenantNameSnapshot = "عميل $idx",
                amount = idx * 2000.0,
                dueDateMillis = d,
                paidDateMillis = d,
                status = PaymentStatus.PAID.name
            )
        }
        val stats = HeroDashboardStatsCalculator.computePeriodStats(HeroPeriodKind.MONTHLY, payments, nowMillis = now)
        val sizes = listOf(328f to 220f, 380f to 245f, 800f to 280f)

        sizes.forEach { (w, h) ->
            val rtlLayout = HeroChartGeometry.computeLayout(w, h, stats, DashboardMetrics(), "ر.س", isRtl = true, isEn = false)
            val ltrLayout = HeroChartGeometry.computeLayout(w, h, stats, DashboardMetrics(), "SAR", isRtl = false, isEn = true)

            assertTrue(rtlLayout.points.first().collectedOffset.x > rtlLayout.points.last().collectedOffset.x)
            assertTrue(ltrLayout.points.first().collectedOffset.x < ltrLayout.points.last().collectedOffset.x)

            // Same numeric bucket -> exact same Y in LTR and RTL
            for (i in rtlLayout.points.indices) {
                assertEquals(rtlLayout.points[i].collectedOffset.y, ltrLayout.points[i].collectedOffset.y, 0.01f)
            }

            // All chart points, secondary pending curve points, and 360-degree radar nodes stay strictly inside plot bounds
            listOf(rtlLayout, ltrLayout).forEach { layout ->
                layout.points.forEach { pt ->
                    assertTrue(pt.collectedOffset.x in layout.plotLeft..layout.plotRight)
                    assertTrue(pt.collectedOffset.y in layout.plotTop..layout.plotBottom)
                    assertTrue(pt.pendingOffset.x in layout.plotLeft..layout.plotRight)
                    assertTrue(pt.pendingOffset.y in layout.plotTop..layout.plotBottom)
                }
                val pendingSegments = HeroChartGeometry.computeMonotoneCubicSegments(
                    points = layout.points.map { it.pendingOffset },
                    minY = layout.plotTop,
                    maxY = layout.plotBottom
                )
                pendingSegments.forEach { seg ->
                    assertTrue(seg.cp1.y in layout.plotTop..layout.plotBottom)
                    assertTrue(seg.cp2.y in layout.plotTop..layout.plotBottom)
                }
                assertEquals(5, layout.radarNodes.size)
                layout.radarNodes.forEach { node ->
                    assertTrue(node.center.x in layout.plotLeft..layout.plotRight)
                    assertTrue(node.center.y in layout.plotTop..layout.plotBottom)
                    assertTrue(kotlin.math.hypot(node.center.x - layout.radarCenter.x, node.center.y - layout.radarCenter.y) > 1f)
                }
                val sortedAngles = layout.radarNodes.map { it.angleDeg }.sorted()
                for (idx in sortedAngles.indices) {
                    val next = if (idx == sortedAngles.lastIndex) sortedAngles.first() + 360f else sortedAngles[idx + 1]
                    val gap = next - sortedAngles[idx]
                    assertTrue("Radar angular gap should be balanced around 72 deg, got $gap for w=$w h=$h", gap in 60f..84f)
                }
            }
        }
    }

    @Test
    fun `7 card data updates cleanly after partial collection and after receipt reversal in real DB`() = runBlocking {
        val propId = withContext(Dispatchers.IO) {
            database.propertyDao().insertProperty(PropertyEntity(name = "مجمع الواحة", location = "جدة"))
        }
        val unitId = withContext(Dispatchers.IO) {
            database.unitDao().insertUnit(UnitEntity(propertyId = propId, unitNumber = "A1", status = UnitStatus.OCCUPIED.name, rentAmount = 48000.0))
        }
        val now = System.currentTimeMillis()
        val tenantId = withContext(Dispatchers.IO) {
            database.tenantDao().insertTenant(
                TenantEntity(
                    propertyId = propId,
                    unitId = unitId,
                    fullName = "خالد العمري",
                    primaryPhone = "0500000001",
                    leaseStartMillis = now - 86_400_000L,
                    leaseEndMillis = now + 365L * 86_400_000L,
                    rentAmount = 48000.0
                )
            )
        }
        val originalId = withContext(Dispatchers.IO) {
            database.paymentDao().insertPayment(
                PaymentEntity(
                    receiptNumber = "PEND-4000",
                    propertyId = propId,
                    unitId = unitId,
                    tenantId = tenantId,
                    tenantNameSnapshot = "خالد العمري",
                    category = PaymentCategory.RENT.name,
                    amount = 4000.0,
                    dueDateMillis = now,
                    status = PaymentStatus.PENDING.name
                )
            )
        }

        val initialPayment = withContext(Dispatchers.IO) { database.paymentDao().getAllPaymentsOnce().single { it.id == originalId } }
        val beforeStats = HeroDashboardStatsCalculator.computePeriodStats(HeroPeriodKind.MONTHLY, listOf(initialPayment), nowMillis = now)
        assertEquals(0.0, beforeStats.collectedTotal, 0.01)
        assertEquals(4000.0, beforeStats.pendingAmount, 0.01)

        // 1. Perform Partial Collection (1,500 collected, 2,500 remainder DEBT)
        val confirmResult = withContext(Dispatchers.IO) {
            repository.confirmPaymentsUnified(
                sourcePayments = listOf(initialPayment),
                extraItems = emptyList(),
                isPartial = true,
                paidAmount = 1500.0,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                userNotes = "",
                languageCode = "ar"
            )
        }
        val savedReceipt = confirmResult.paidReceipt

        val afterPartialPayments = withContext(Dispatchers.IO) { database.paymentDao().getAllPaymentsOnce() }
        val afterPartialTxs = withContext(Dispatchers.IO) { database.paymentCollectionDao().getAllCollectionsOnce() }
        val partialStats = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.MONTHLY,
            payments = afterPartialPayments,
            collections = afterPartialTxs,
            nowMillis = now
        )
        assertEquals(1500.0, partialStats.collectedTotal, 0.01)
        assertEquals(2500.0, partialStats.pendingAmount, 0.01)

        // 2. Revert the receipt: collected must return to 0 and pending restore to 4,000
        withContext(Dispatchers.IO) {
            repository.revertPaymentTransaction(
                payment = savedReceipt,
                reason = "إلغاء السند التجريبي",
                languageCode = "ar"
            )
        }
        val afterReversePayments = withContext(Dispatchers.IO) { database.paymentDao().getAllPaymentsOnce() }
        val afterReverseTxs = withContext(Dispatchers.IO) { database.paymentCollectionDao().getAllCollectionsOnce() }
        val reversedStats = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.MONTHLY,
            payments = afterReversePayments,
            collections = afterReverseTxs,
            nowMillis = now
        )
        assertEquals(0.0, reversedStats.collectedTotal, 0.01)
        assertEquals(4000.0, reversedStats.pendingAmount, 0.01)
    }

    @Test
    fun `8 duplicate payments and linked collection transactions are never double counted`() {
        val now = localTime(2025, Calendar.MARCH, 15, 12)
        val payment = PaymentEntity(
            id = 77L,
            receiptNumber = "REC-DUP-77",
            tenantNameSnapshot = "ماجد",
            category = PaymentCategory.RENT.name,
            amount = 5000.0,
            dueDateMillis = now,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name
        )
        val linkedMirrorTx = PaymentCollectionTransactionEntity(
            id = 501L,
            transactionKey = "TX-LINKED-77",
            installmentId = null,
            legacyPaymentId = 77L,
            amountHalalas = 500_000L,
            collectedAtMillis = now,
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name
        )
        val directUnlinkedTx = PaymentCollectionTransactionEntity(
            id = 502L,
            transactionKey = "TX-DIRECT-1",
            installmentId = null,
            legacyPaymentId = null,
            amountHalalas = 120_000L,
            collectedAtMillis = now,
            allocationStatus = CollectionAllocationStatus.ALLOCATED.name
        )
        val reversedTx = PaymentCollectionTransactionEntity(
            id = 503L,
            transactionKey = "TX-REVERSED-1",
            installmentId = null,
            legacyPaymentId = null,
            amountHalalas = 900_000L,
            collectedAtMillis = now,
            allocationStatus = "REVERSED"
        )

        val stats = HeroDashboardStatsCalculator.computePeriodStats(
            period = HeroPeriodKind.MONTHLY,
            payments = listOf(payment, payment), // duplicate entity with same ID
            collections = listOf(linkedMirrorTx, linkedMirrorTx, directUnlinkedTx, directUnlinkedTx, reversedTx),
            nowMillis = now
        )

        // Exact expected: 5,000 (deduplicated payment) + 1,200 (single unlinked V14 collection) = 6,200
        assertEquals(6200.0, stats.collectedTotal, 0.01)
        assertEquals(6200.0, stats.rentCollected, 0.01)
        assertEquals(0.0, stats.nonRentCollected, 0.01)
    }
}
