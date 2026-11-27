package com.example.domain.reports

import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import com.example.localization.localizedLabel
import com.example.utils.Formatters
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReportPeriodPreset(
    private val labelAr: String,
    private val labelEn: String
) {
    ALL_RECORDS("كافة السجلات", "All Records"),
    THIS_MONTH("هذا الشهر", "This Month"),
    LAST_30_DAYS("آخر 30 يوماً", "Last 30 Days"),
    THIS_QUARTER("هذا الربع", "This Quarter"),
    THIS_YEAR("هذا العام", "This Year"),
    SPECIFIC_YEAR("سنة محددة", "Specific Year"),
    SPECIFIC_MONTH("شهر محدد", "Specific Month"),
    CUSTOM_RANGE("نطاق مخصص", "Custom Range");

    fun label(lang: String): String = if (lang == "en") labelEn else labelAr
}

data class ReportPeriodFilter(
    val preset: ReportPeriodPreset = ReportPeriodPreset.ALL_RECORDS,
    val year: Int = Calendar.getInstance().get(Calendar.YEAR),
    val monthOneBased: Int = Calendar.getInstance().get(Calendar.MONTH) + 1,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null
) {
    fun resolveRangeMillis(nowMillis: Long = System.currentTimeMillis()): Pair<Long?, Long?> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (preset) {
            ReportPeriodPreset.ALL_RECORDS -> null to null
            ReportPeriodPreset.THIS_MONTH -> {
                val start = (cal.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    setStartOfDay()
                }.timeInMillis
                val end = (cal.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                    setEndOfDay()
                }.timeInMillis
                start to end
            }
            ReportPeriodPreset.LAST_30_DAYS -> {
                val start = (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -29)
                    setStartOfDay()
                }.timeInMillis
                val end = (cal.clone() as Calendar).apply { setEndOfDay() }.timeInMillis
                start to end
            }
            ReportPeriodPreset.THIS_QUARTER -> {
                val qMonth = (cal.get(Calendar.MONTH) / 3) * 3
                val start = (cal.clone() as Calendar).apply {
                    set(Calendar.MONTH, qMonth)
                    set(Calendar.DAY_OF_MONTH, 1)
                    setStartOfDay()
                }.timeInMillis
                val end = (cal.clone() as Calendar).apply {
                    set(Calendar.MONTH, qMonth + 2)
                    set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                    setEndOfDay()
                }.timeInMillis
                start to end
            }
            ReportPeriodPreset.THIS_YEAR -> yearBounds(cal.get(Calendar.YEAR))
            ReportPeriodPreset.SPECIFIC_YEAR -> yearBounds(year)
            ReportPeriodPreset.SPECIFIC_MONTH -> monthBounds(year, monthOneBased)
            ReportPeriodPreset.CUSTOM_RANGE -> customStartMillis to customEndMillis?.let { endOfDay(it) }
        }
    }

    fun contains(timestampMillis: Long, range: Pair<Long?, Long?> = resolveRangeMillis()): Boolean {
        val (start, end) = range
        if (start != null && timestampMillis < start) return false
        if (end != null && timestampMillis > end) return false
        return true
    }

    fun describePeriod(formatting: DocumentFormattingContext): String {
        val lang = formatting.primaryLangCode
        return when (preset) {
            ReportPeriodPreset.ALL_RECORDS -> if (lang == "en") "All Records" else "كافة السجلات"
            ReportPeriodPreset.THIS_MONTH -> if (lang == "en") "This Month" else "هذا الشهر"
            ReportPeriodPreset.LAST_30_DAYS -> if (lang == "en") "Last 30 Days" else "آخر 30 يوماً"
            ReportPeriodPreset.THIS_QUARTER -> if (lang == "en") "This Quarter" else "هذا الربع"
            ReportPeriodPreset.THIS_YEAR -> if (lang == "en") "Year ${Calendar.getInstance().get(Calendar.YEAR)}" else "عام ${Calendar.getInstance().get(Calendar.YEAR)}"
            ReportPeriodPreset.SPECIFIC_YEAR -> "$year"
            ReportPeriodPreset.SPECIFIC_MONTH -> "${monthDisplayName(monthOneBased, formatting.language)} $year"
            ReportPeriodPreset.CUSTOM_RANGE -> {
                val fromStr = customStartMillis?.let { Formatters.formatDate(it) } ?: "…"
                val toStr = customEndMillis?.let { Formatters.formatDate(it) } ?: "…"
                "$fromStr - $toStr"
            }
        }
    }

    companion object {
        fun monthDisplayName(monthOneBased: Int, docLang: DocumentLanguage): String {
            val idx = (monthOneBased - 1).coerceIn(0, 11)
            val locale = if (docLang == DocumentLanguage.ENGLISH) Locale.ENGLISH else Locale("ar")
            val months = DateFormatSymbols(locale).months
            return months.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: monthOneBased.toString()
        }

        private fun yearBounds(y: Int): Pair<Long, Long> {
            val start = Calendar.getInstance().apply {
                set(y, Calendar.JANUARY, 1)
                setStartOfDay()
            }.timeInMillis
            val end = Calendar.getInstance().apply {
                set(y, Calendar.DECEMBER, 31)
                setEndOfDay()
            }.timeInMillis
            return start to end
        }

        private fun monthBounds(y: Int, monthOneBased: Int): Pair<Long, Long> {
            val m = (monthOneBased - 1).coerceIn(0, 11)
            val startCal = Calendar.getInstance().apply {
                set(y, m, 1)
                setStartOfDay()
            }
            val endCal = (startCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                setEndOfDay()
            }
            return startCal.timeInMillis to endCal.timeInMillis
        }

        private fun endOfDay(millis: Long): Long = Calendar.getInstance().apply {
            timeInMillis = millis
            setEndOfDay()
        }.timeInMillis

        private fun Calendar.setStartOfDay() {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        private fun Calendar.setEndOfDay() {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
    }
}

data class AnalyticsKpis(
    val collectedTotal: Double = 0.0,
    val expensesTotal: Double = 0.0,
    val paidExpensesTotal: Double = 0.0,
    val pendingExpensesTotal: Double = 0.0,
    val netProfit: Double = 0.0,
    val expectedTotal: Double = 0.0,
    val debtPendingOrOverdueTotal: Double = 0.0,
    val brokerageFeesTotal: Double = 0.0,
    val cancellationFeesTotal: Double = 0.0,
    val collectionRate: Double = 0.0,
    val netMarginRatio: Double = 0.0,
    val averageUnitRent: Double = 0.0,
    val paidPaymentsCount: Int = 0,
    val paymentsCount: Int = 0,
    val totalUnitsCount: Int = 0,
    val occupiedUnitsCount: Int = 0,
    val vacantUnitsCount: Int = 0,
    val maintenanceUnitsCount: Int = 0
)

data class ReconciliationAudit(
    val isReconciled: Boolean = true,
    val kpiCollected: Double = 0.0,
    val kpiPaidExpenses: Double = 0.0,
    val kpiNetProfit: Double = 0.0
)

data class MonthlyCashflowPoint(
    val year: Int,
    val monthOneBased: Int,
    val label: String,
    val collected: Double,
    val expenses: Double
)

data class BreakdownSlice(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val amount: Double,
    val count: Int
)

data class PropertyPerformanceRow(
    val property: PropertyEntity,
    val totalUnits: Int,
    val occupiedUnits: Int,
    val occupancyRate: Double,
    val collectedAmount: Double,
    val totalExpensesAmount: Double
)

data class OverdueAgingBucket(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val amount: Double,
    val count: Int
)

data class InstallmentPlanSummary(
    val schedule: PaymentScheduleEntity,
    val tenantName: String,
    val totalInstallments: Int,
    val paidCount: Int,
    val collectedTotal: Double,
    val remainingTotal: Double,
    val completionRatio: Double
)

data class TenantBalanceRow(
    val tenant: TenantEntity,
    val propertyName: String,
    val unitLabel: String,
    val paidInstallmentsCount: Int,
    val totalInstallmentsCount: Int,
    val totalCollected: Double,
    val unpaidBalance: Double,
    val totalOverdue: Double
)

data class LegalSummarySnapshot(
    val totalProcedures: Int = 0,
    val activeProcedures: Int = 0,
    val enforcementOrEvictionCount: Int = 0,
    val closedProcedures: Int = 0,
    val activeClaimedTotal: Double = 0.0
)

data class AnalyticsSnapshot(
    val filter: ReportPeriodFilter,
    val kpis: AnalyticsKpis,
    val reconciliation: ReconciliationAudit,
    val monthlySeries: List<MonthlyCashflowPoint>,
    val paymentMethodBreakdown: List<BreakdownSlice>,
    val expenseCategoryBreakdown: List<BreakdownSlice>,
    val propertyPerformances: List<PropertyPerformanceRow>,
    val agingBuckets: List<OverdueAgingBucket>,
    val installmentPlans: List<InstallmentPlanSummary>,
    val tenantBalances: List<TenantBalanceRow>,
    val legalSummary: LegalSummarySnapshot,
    val filteredPayments: List<PaymentEntity>,
    val filteredExpenses: List<ExpenseEntity>
)

object ReportsAnalyticsEngine {

    fun build(
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>,
        paymentSchedules: List<PaymentScheduleEntity>,
        scheduledInstallments: List<ScheduledInstallmentEntity>,
        paymentCollections: List<PaymentCollectionTransactionEntity>,
        legalActions: List<LegalActionEntity>,
        sequenceResolution: PaymentSequenceResolution,
        filter: ReportPeriodFilter = ReportPeriodFilter()
    ): AnalyticsSnapshot {
        val now = System.currentTimeMillis()
        val range = filter.resolveRangeMillis(now)

        val filteredPayments = payments.filter { p ->
            val refMillis = p.paidDateMillis ?: p.dueDateMillis
            filter.contains(refMillis, range)
        }
        val filteredExpenses = expenses.filter { e ->
            filter.contains(e.dateMillis, range)
        }

        val paidPayments = filteredPayments.filter { it.statusEnum == PaymentStatus.PAID }
        val collectedTotal = paidPayments.sumOf { it.amount }
        val expectedTotal = filteredPayments
            .filter { it.statusEnum == PaymentStatus.PENDING || it.statusEnum == PaymentStatus.OVERDUE }
            .sumOf { it.amount }
        val debtTotal = filteredPayments
            .filter { it.categoryEnum == PaymentCategory.DEBT && it.statusEnum != PaymentStatus.PAID }
            .sumOf { it.amount }
        val brokerageTotal = paidPayments
            .filter { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }
            .sumOf { it.amount }
        val cancellationTotal = paidPayments
            .filter { it.categoryEnum == PaymentCategory.CANCELLATION_FEE }
            .sumOf { it.amount }

        val paidExpenses = filteredExpenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
        val pendingExpenses = filteredExpenses.filter { it.statusEnum != ExpenseStatus.PAID }.sumOf { it.amount }
        val expensesTotal = filteredExpenses.sumOf { it.amount }
        val netProfit = collectedTotal - paidExpenses
        val totalGrossPayments = collectedTotal + expectedTotal
        val collectionRate = if (totalGrossPayments > 0.0) (collectedTotal / totalGrossPayments).coerceIn(0.0, 1.0) else 0.0
        val netMarginRatio = if (collectedTotal > 0.0) (netProfit / collectedTotal).coerceIn(-1.0, 1.0) else 0.0

        val activeRents = units.filter { it.rentAmount > 0.0 }
        val avgRent = if (activeRents.isNotEmpty()) activeRents.map { it.rentAmount }.average() else 0.0
        val occupiedUnits = units.count { it.statusEnum == UnitStatus.OCCUPIED }
        val vacantUnits = units.count { it.statusEnum == UnitStatus.VACANT }
        val maintenanceUnits = units.count { it.statusEnum == UnitStatus.MAINTENANCE }

        val kpis = AnalyticsKpis(
            collectedTotal = collectedTotal,
            expensesTotal = expensesTotal,
            paidExpensesTotal = paidExpenses,
            pendingExpensesTotal = pendingExpenses,
            netProfit = netProfit,
            expectedTotal = expectedTotal,
            debtPendingOrOverdueTotal = debtTotal,
            brokerageFeesTotal = brokerageTotal,
            cancellationFeesTotal = cancellationTotal,
            collectionRate = collectionRate,
            netMarginRatio = netMarginRatio,
            averageUnitRent = avgRent,
            paidPaymentsCount = paidPayments.size,
            paymentsCount = filteredPayments.size,
            totalUnitsCount = units.size,
            occupiedUnitsCount = occupiedUnits,
            vacantUnitsCount = vacantUnits,
            maintenanceUnitsCount = maintenanceUnits
        )

        val propertyPerformances = properties.map { prop ->
            val propUnits = units.filter { it.propertyId == prop.id }
            val propOccupied = propUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
            val occRate = if (propUnits.isNotEmpty()) propOccupied.toDouble() / propUnits.size.toDouble() else 0.0
            val propCollected = paidPayments.filter { it.propertyId == prop.id }.sumOf { it.amount }
            val propExpenses = filteredExpenses.filter { it.propertyId == prop.id }.sumOf { it.amount }
            PropertyPerformanceRow(
                property = prop,
                totalUnits = propUnits.size,
                occupiedUnits = propOccupied,
                occupancyRate = occRate,
                collectedAmount = propCollected,
                totalExpensesAmount = propExpenses
            )
        }.sortedByDescending { it.collectedAmount }

        val reconciliation = ReconciliationAudit(
            isReconciled = kotlin.math.abs((collectedTotal - paidExpenses) - netProfit) < 0.01,
            kpiCollected = collectedTotal,
            kpiPaidExpenses = paidExpenses,
            kpiNetProfit = netProfit
        )

        val monthlySeries = buildMonthlySeries(paidPayments, filteredExpenses, now)

        val methodSlices = paidPayments.groupBy { it.methodEnum }
            .map { (method, list) ->
                BreakdownSlice(
                    key = method.name,
                    labelAr = method.localizedLabel("ar"),
                    labelEn = method.localizedLabel("en"),
                    amount = list.sumOf { it.amount },
                    count = list.size
                )
            }
            .sortedByDescending { it.amount }

        val expenseSlices = filteredExpenses.groupBy { it.categoryEnum }
            .map { (cat, list) ->
                BreakdownSlice(
                    key = cat.name,
                    labelAr = cat.localizedLabel("ar"),
                    labelEn = cat.localizedLabel("en"),
                    amount = list.sumOf { it.amount },
                    count = list.size
                )
            }
            .sortedByDescending { it.amount }

        val agingBuckets = buildAgingBuckets(filteredPayments, now)

        val tenantById = tenants.associateBy { it.id }
        val propById = properties.associateBy { it.id }
        val unitById = units.associateBy { it.id }
        val instBySchedule = scheduledInstallments.groupBy { it.scheduleId }

        val installmentPlans = paymentSchedules.map { schedule ->
            val list = instBySchedule[schedule.id].orEmpty()
            val paidCount = list.count { it.status == "PAID" }
            val collected = list.sumOf { it.collectedHalalas } / 100.0
            val remaining = list.sumOf { (it.expectedHalalas - it.collectedHalalas).coerceAtLeast(0L) } / 100.0
            val ratio = if (list.isNotEmpty()) paidCount.toDouble() / list.size.toDouble() else 0.0
            InstallmentPlanSummary(
                schedule = schedule,
                tenantName = tenantById[schedule.tenantId]?.fullName ?: "",
                totalInstallments = list.size,
                paidCount = paidCount,
                collectedTotal = collected,
                remainingTotal = remaining,
                completionRatio = ratio
            )
        }

        val tenantBalances = tenants.mapNotNull { tenant ->
            val tPayments = filteredPayments.filter { it.tenantId == tenant.id }
            val tInst = scheduledInstallments.filter { it.tenantId == tenant.id }
            if (tPayments.isEmpty() && tInst.isEmpty() && !tenant.isActive) return@mapNotNull null
            val tCollected = tPayments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val tUnpaid = tPayments.filter { it.statusEnum != PaymentStatus.PAID }.sumOf { it.amount }
            val tOverdue = tPayments.filter { it.statusEnum == PaymentStatus.OVERDUE }.sumOf { it.amount }
            val paidInstCount = tInst.count { it.status == "PAID" }
            TenantBalanceRow(
                tenant = tenant,
                propertyName = tenant.propertyId?.let { propById[it]?.name }.orEmpty(),
                unitLabel = tenant.unitId?.let { unitById[it]?.unitNumber }.orEmpty(),
                paidInstallmentsCount = paidInstCount,
                totalInstallmentsCount = tInst.size,
                totalCollected = tCollected,
                unpaidBalance = tUnpaid,
                totalOverdue = tOverdue
            )
        }.sortedByDescending { it.unpaidBalance }

        val activeLegal = legalActions.filter { !it.isClosed }
        val enforcementCount = activeLegal.count {
            it.actionType == LegalActionType.ENFORCEMENT_REQUEST.name ||
                it.actionType == LegalActionType.EVICTION_PROCEDURE.name ||
                it.status == LegalActionStatus.ENFORCEMENT_ACTIVE.name
        }
        val legalSummary = LegalSummarySnapshot(
            totalProcedures = legalActions.size,
            activeProcedures = activeLegal.size,
            enforcementOrEvictionCount = enforcementCount,
            closedProcedures = legalActions.size - activeLegal.size,
            activeClaimedTotal = activeLegal.sumOf { it.claimedAmount }
        )

        return AnalyticsSnapshot(
            filter = filter,
            kpis = kpis,
            reconciliation = reconciliation,
            monthlySeries = monthlySeries,
            paymentMethodBreakdown = methodSlices,
            expenseCategoryBreakdown = expenseSlices,
            propertyPerformances = propertyPerformances,
            agingBuckets = agingBuckets,
            installmentPlans = installmentPlans,
            tenantBalances = tenantBalances,
            legalSummary = legalSummary,
            filteredPayments = filteredPayments,
            filteredExpenses = filteredExpenses
        )
    }

    private fun buildMonthlySeries(
        paidPayments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>,
        nowMillis: Long
    ): List<MonthlyCashflowPoint> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -5)
        }
        val points = mutableListOf<MonthlyCashflowPoint>()
        val monthFmt = SimpleDateFormat("MMM", Locale.ENGLISH)
        repeat(6) {
            val y = cal.get(Calendar.YEAR)
            val mZero = cal.get(Calendar.MONTH)
            val start = (cal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val end = (cal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis

            val collected = paidPayments.filter { (it.paidDateMillis ?: it.dueDateMillis) in start..end }.sumOf { it.amount }
            val exp = expenses.filter { it.dateMillis in start..end }.sumOf { it.amount }
            points.add(
                MonthlyCashflowPoint(
                    year = y,
                    monthOneBased = mZero + 1,
                    label = monthFmt.format(Date(start)),
                    collected = collected,
                    expenses = exp
                )
            )
            cal.add(Calendar.MONTH, 1)
        }
        return points
    }

    private fun buildAgingBuckets(payments: List<PaymentEntity>, nowMillis: Long): List<OverdueAgingBucket> {
        val dayMs = 86_400_000L
        val overdue = payments.filter {
            it.statusEnum == PaymentStatus.OVERDUE ||
                (it.statusEnum == PaymentStatus.PENDING && it.dueDateMillis < nowMillis)
        }
        val b0To30 = overdue.filter { (nowMillis - it.dueDateMillis) <= 30 * dayMs }
        val b31To60 = overdue.filter { (nowMillis - it.dueDateMillis) in (30 * dayMs + 1)..(60 * dayMs) }
        val b61To90 = overdue.filter { (nowMillis - it.dueDateMillis) in (60 * dayMs + 1)..(90 * dayMs) }
        val b90Plus = overdue.filter { (nowMillis - it.dueDateMillis) > 90 * dayMs }

        return listOf(
            OverdueAgingBucket("0_30", "1 - 30 يوم", "1-30 Days", b0To30.sumOf { it.amount }, b0To30.size),
            OverdueAgingBucket("31_60", "31 - 60 يوم", "31-60 Days", b31To60.sumOf { it.amount }, b31To60.size),
            OverdueAgingBucket("61_90", "61 - 90 يوم", "61-90 Days", b61To90.sumOf { it.amount }, b61To90.size),
            OverdueAgingBucket("90_PLUS", "أكثر من 90 يوم", "90+ Days", b90Plus.sumOf { it.amount }, b90Plus.size)
        )
    }
}
