package com.example.domain.reports

import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionStatus
import com.example.data.local.LegalActionType
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.data.local.buildActiveTenantByUnitMap
import com.example.data.local.toDomain
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.payments.RiyadhDate
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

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

    fun describePeriod(
        formatting: DocumentFormattingContext,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val curYear = cal.get(Calendar.YEAR)
        return when (preset) {
            ReportPeriodPreset.ALL_RECORDS -> formatting.label("كافة السجلات", "All Records")
            ReportPeriodPreset.THIS_MONTH -> formatting.label("هذا الشهر", "This Month")
            ReportPeriodPreset.LAST_30_DAYS -> formatting.label("آخر 30 يوماً", "Last 30 Days")
            ReportPeriodPreset.THIS_QUARTER -> formatting.label("هذا الربع", "This Quarter")
            ReportPeriodPreset.THIS_YEAR -> formatting.label(
                "عام ${formatting.formatInt(curYear)}",
                "Year ${formatting.formatInt(curYear)}"
            )
            ReportPeriodPreset.SPECIFIC_YEAR -> formatting.formatInt(year)
            ReportPeriodPreset.SPECIFIC_MONTH ->
                "${monthDisplayName(monthOneBased, formatting.language)} ${formatting.formatInt(year)}"
            ReportPeriodPreset.CUSTOM_RANGE -> {
                val fromStr = customStartMillis?.let { formatting.formatDate(it) } ?: "…"
                val toStr = customEndMillis?.let { formatting.formatDate(it) } ?: "…"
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

enum class AgingBucket(
    val arLabel: String,
    val enLabel: String
) {
    NOT_DUE_YET("غير مستحقة بعد", "Not Due Yet"),
    DAYS_0_30("1 - 30 يوم", "1-30 Days"),
    DAYS_31_60("31 - 60 يوم", "31-60 Days"),
    DAYS_61_90("61 - 90 يوم", "61-90 Days"),
    DAYS_90_PLUS("أكثر من 90 يوم", "90+ Days");

    fun label(formatting: DocumentFormattingContext): String = formatting.label(arLabel, enLabel)
}

data class AgingBucketRow(
    val bucket: AgingBucket,
    val amount: Double,
    val paymentsCount: Int,
    val ratio: Double
)

data class MethodBreakdownItem(
    val method: PaymentMethod,
    val collectedAmount: Double,
    val count: Int,
    val ratio: Double
)

data class ExpenseBreakdownItem(
    val category: ExpenseCategory,
    val totalAmount: Double,
    val count: Int,
    val ratio: Double
)

data class UnitStatusBreakdownItem(
    val status: UnitStatus,
    val count: Int,
    val ratio: Double
)

data class AnalyticsKpis(
    val collectedTotal: Double = 0.0,
    val expensesTotal: Double = 0.0,
    val paidExpensesTotal: Double = 0.0,
    val pendingExpensesTotal: Double = 0.0,
    val netProfit: Double = 0.0,
    val pendingTotal: Double = 0.0,
    val overdueTotal: Double = 0.0,
    val expectedTotal: Double = 0.0,
    val debtPendingOrOverdueTotal: Double = 0.0,
    val brokerageFeesTotal: Double = 0.0,
    val cancellationFeesTotal: Double = 0.0,
    val collectionRate: Double = 0.0,
    val netMarginRatio: Double = 0.0,
    val averageUnitRent: Double = 0.0,
    val occupancyRate: Double = 0.0,
    val paidPaymentsCount: Int = 0,
    val paymentsCount: Int = 0,
    val totalProperties: Int = 0,
    val totalUnitsCount: Int = 0,
    val occupiedUnitsCount: Int = 0,
    val vacantUnitsCount: Int = 0,
    val maintenanceUnitsCount: Int = 0,
    val notEligibleUnits: Int = 0,
    val activeContractsCount: Int = 0,
    val expiringSoonContractsCount: Int = 0
) {
    val totalUnits: Int get() = totalUnitsCount
    val occupiedUnits: Int get() = occupiedUnitsCount
    val vacantUnits: Int get() = vacantUnitsCount
    val maintenanceUnits: Int get() = maintenanceUnitsCount
    val leasableUnits: Int get() = (totalUnitsCount - notEligibleUnits).coerceAtLeast(0)
}

data class ReconciliationAudit(
    val isReconciled: Boolean = true,
    val kpiCollected: Double = 0.0,
    val kpiPaidExpenses: Double = 0.0,
    val kpiNetProfit: Double = 0.0,
    val unallocatedCollected: Double = 0.0
)

data class MonthlyCashflowPoint(
    val year: Int,
    val monthOneBased: Int,
    val label: String,
    val collectedAmount: Double,
    val pendingAndOverdueAmount: Double,
    val expensesAmount: Double,
    val paidExpensesAmount: Double,
    val netAmount: Double,
    val receiptsCount: Int,
    val expensesCount: Int
) {
    val collected: Double get() = collectedAmount
    val expenses: Double get() = expensesAmount
}

data class AnnualCashflowPoint(
    val year: Int,
    val receiptsCount: Int,
    val expensesCount: Int,
    val collectedAmount: Double,
    val pendingAndOverdueAmount: Double,
    val expensesAmount: Double,
    val paidExpensesAmount: Double,
    val netAmount: Double
)

data class PropertyPerformanceRow(
    val property: PropertyEntity,
    val totalUnits: Int,
    val occupiedUnits: Int,
    val leasableUnits: Int,
    val vacantUnits: Int,
    val occupancyRate: Double,
    val collectedAmount: Double,
    val pendingAmount: Double,
    val overdueAmount: Double,
    val totalExpensesAmount: Double,
    val paidExpensesAmount: Double,
    val netIncome: Double
)

data class UnitPerformanceRow(
    val unit: UnitEntity,
    val propertyName: String,
    val activeTenantName: String,
    val collectedAmount: Double,
    val pendingOrOverdueAmount: Double,
    val expensesAmount: Double,
    val netIncome: Double
)

data class InstallmentPlanSummary(
    val schedule: PaymentScheduleEntity,
    val tenantName: String,
    val propertyName: String,
    val unitNumber: String,
    val totalInstallments: Int,
    val paidCount: Int,
    val partialCount: Int,
    val overdueCount: Int,
    val scheduledOrDueTodayCount: Int,
    val expectedTotal: Double,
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
    val totalPending: Double,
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

data class ReportsAnalyticsSnapshot(
    val generatedAtMillis: Long,
    val filter: ReportPeriodFilter,
    val kpis: AnalyticsKpis,
    val reconciliation: ReconciliationAudit,
    val monthlySeries: List<MonthlyCashflowPoint>,
    val annualSeries: List<AnnualCashflowPoint>,
    val paymentMethodBreakdown: List<MethodBreakdownItem>,
    val expenseCategoryBreakdown: List<ExpenseBreakdownItem>,
    val unitStatusBreakdown: List<UnitStatusBreakdownItem>,
    val propertyPerformances: List<PropertyPerformanceRow>,
    val unitPerformances: List<UnitPerformanceRow>,
    val agingBuckets: List<AgingBucketRow>,
    val installmentPlans: List<InstallmentPlanSummary>,
    val tenantBalances: List<TenantBalanceRow>,
    val legalSummary: LegalSummarySnapshot,
    val filteredPayments: List<PaymentEntity>,
    val filteredExpenses: List<ExpenseEntity>,
    val filteredLegalActions: List<LegalActionEntity>
)

typealias AnalyticsSnapshot = ReportsAnalyticsSnapshot

object ReportsAnalyticsEngine {

    private const val DAY_MS = 86_400_000L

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
    ): ReportsAnalyticsSnapshot {
        val now = System.currentTimeMillis()
        val range = filter.resolveRangeMillis(now)

        val filteredPayments = payments.filter { p ->
            val refMillis = p.paidDateMillis ?: p.dueDateMillis
            filter.contains(refMillis, range)
        }
        val filteredExpenses = expenses.filter { e ->
            filter.contains(e.dateMillis, range)
        }
        val filteredLegalActions = legalActions.filter { la ->
            filter.contains(la.actionDateMillis, range)
        }

        val todayRiyadh = RiyadhDate.fromEpochMillis(now)
        fun PaymentEntity.isEffectivelyOverdue(): Boolean =
            statusEnum == PaymentStatus.OVERDUE ||
                (statusEnum != PaymentStatus.PAID && RiyadhDate.fromEpochMillis(dueDateMillis) < todayRiyadh)

        val paidPayments = filteredPayments.filter { it.statusEnum == PaymentStatus.PAID }
        val overduePayments = filteredPayments.filter { it.isEffectivelyOverdue() }
        val pendingPayments = filteredPayments.filter { it.statusEnum != PaymentStatus.PAID && !it.isEffectivelyOverdue() }

        val collectedTotal = paidPayments.sumOf { it.amount }
        val pendingTotal = pendingPayments.sumOf { it.amount }
        val overdueTotal = overduePayments.sumOf { it.amount }
        val expectedTotal = pendingTotal + overdueTotal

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
        val notEligibleUnits = units.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
        val leasableUnits = (units.size - notEligibleUnits).coerceAtLeast(0)
        val occupancyRate = if (leasableUnits > 0) (occupiedUnits.toDouble() / leasableUnits.toDouble()).coerceIn(0.0, 1.0) else 0.0

        val activeTenants = tenants.filter { it.isActive }
        val expiringSoonContracts = activeTenants.count { tenant ->
            tenant.leaseEndMillis in now..(now + 30L * DAY_MS)
        }

        val kpis = AnalyticsKpis(
            collectedTotal = collectedTotal,
            expensesTotal = expensesTotal,
            paidExpensesTotal = paidExpenses,
            pendingExpensesTotal = pendingExpenses,
            netProfit = netProfit,
            pendingTotal = pendingTotal,
            overdueTotal = overdueTotal,
            expectedTotal = expectedTotal,
            debtPendingOrOverdueTotal = debtTotal,
            brokerageFeesTotal = brokerageTotal,
            cancellationFeesTotal = cancellationTotal,
            collectionRate = collectionRate,
            netMarginRatio = netMarginRatio,
            averageUnitRent = avgRent,
            occupancyRate = occupancyRate,
            paidPaymentsCount = paidPayments.size,
            paymentsCount = filteredPayments.size,
            totalProperties = properties.size,
            totalUnitsCount = units.size,
            occupiedUnitsCount = occupiedUnits,
            vacantUnitsCount = vacantUnits,
            maintenanceUnitsCount = maintenanceUnits,
            notEligibleUnits = notEligibleUnits,
            activeContractsCount = activeTenants.size,
            expiringSoonContractsCount = expiringSoonContracts
        )

        val propertyPerformances = properties.map { prop ->
            val propUnits = units.filter { it.propertyId == prop.id }
            val propOccupied = propUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
            val propVacant = propUnits.count { it.statusEnum == UnitStatus.VACANT }
            val propLeasable = propUnits.count { it.statusEnum != UnitStatus.NOT_ELIGIBLE }
            val occRate = if (propLeasable > 0) (propOccupied.toDouble() / propLeasable.toDouble()).coerceIn(0.0, 1.0) else 0.0

            val propPayments = filteredPayments.filter { it.propertyId == prop.id }
            val propCollected = propPayments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val propOverdue = propPayments.filter { it.isEffectivelyOverdue() }.sumOf { it.amount }
            val propPending = propPayments.filter { it.statusEnum != PaymentStatus.PAID && !it.isEffectivelyOverdue() }.sumOf { it.amount }

            val propExpenseList = filteredExpenses.filter { it.propertyId == prop.id }
            val propExpenses = propExpenseList.sumOf { it.amount }
            val propPaidExpenses = propExpenseList.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }

            PropertyPerformanceRow(
                property = prop,
                totalUnits = propUnits.size,
                occupiedUnits = propOccupied,
                leasableUnits = propLeasable,
                vacantUnits = propVacant,
                occupancyRate = occRate,
                collectedAmount = propCollected,
                pendingAmount = propPending,
                overdueAmount = propOverdue,
                totalExpensesAmount = propExpenses,
                paidExpensesAmount = propPaidExpenses,
                netIncome = propCollected - propPaidExpenses
            )
        }.sortedByDescending { it.netIncome }

        val tenantById = tenants.associateBy { it.id }
        val propById = properties.associateBy { it.id }
        val unitById = units.associateBy { it.id }
        val activeTenantByUnitId = buildActiveTenantByUnitMap(tenants)
            .mapValues { (_, tenant) -> tenant.fullName }

        val unitPerformances = units.map { unit ->
            val unitPayments = filteredPayments.filter { it.unitId == unit.id }
            val uCollected = unitPayments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val uUnpaid = unitPayments.filter { it.statusEnum != PaymentStatus.PAID }.sumOf { it.amount }
            val unitExps = filteredExpenses.filter { it.unitId == unit.id }
            val uExpenses = unitExps.sumOf { it.amount }
            val uPaidExpenses = unitExps.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
            UnitPerformanceRow(
                unit = unit,
                propertyName = propById[unit.propertyId]?.name.orEmpty(),
                activeTenantName = activeTenantByUnitId[unit.id].orEmpty(),
                collectedAmount = uCollected,
                pendingOrOverdueAmount = uUnpaid,
                expensesAmount = uExpenses,
                netIncome = uCollected - uPaidExpenses
            )
        }.sortedByDescending { it.collectedAmount }

        val allocatedCollected = propertyPerformances.sumOf { it.collectedAmount }
        val rawUnallocated = collectedTotal - allocatedCollected
        val unallocatedCollected = if (abs(rawUnallocated) < 0.01) 0.0 else rawUnallocated
        val reconciliation = ReconciliationAudit(
            isReconciled = abs((collectedTotal - paidExpenses) - netProfit) < 0.01 && abs(unallocatedCollected) < 0.01,
            kpiCollected = collectedTotal,
            kpiPaidExpenses = paidExpenses,
            kpiNetProfit = netProfit,
            unallocatedCollected = unallocatedCollected
        )

        val monthlySeries = buildMonthlySeries(filteredPayments, filteredExpenses, now)
        val annualSeries = buildAnnualSeries(filteredPayments, filteredExpenses)

        val methodDenominator = collectedTotal.takeIf { it > 0.0 } ?: 1.0
        val paymentMethodBreakdown = paidPayments.groupBy { it.methodEnum }
            .map { (method, list) ->
                val sum = list.sumOf { it.amount }
                MethodBreakdownItem(
                    method = method,
                    collectedAmount = sum,
                    count = list.size,
                    ratio = (sum / methodDenominator).coerceIn(0.0, 1.0)
                )
            }
            .sortedByDescending { it.collectedAmount }

        val expenseDenominator = expensesTotal.takeIf { it > 0.0 } ?: 1.0
        val expenseCategoryBreakdown = filteredExpenses.groupBy { it.categoryEnum }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amount }
                ExpenseBreakdownItem(
                    category = cat,
                    totalAmount = sum,
                    count = list.size,
                    ratio = (sum / expenseDenominator).coerceIn(0.0, 1.0)
                )
            }
            .sortedByDescending { it.totalAmount }

        val totalUnitCountDenom = units.size.toDouble().takeIf { it > 0.0 } ?: 1.0
        val unitStatusBreakdown = UnitStatus.entries.mapNotNull { status ->
            val count = units.count { it.statusEnum == status }
            if (count == 0 && status == UnitStatus.NOT_ELIGIBLE) null
            else UnitStatusBreakdownItem(
                status = status,
                count = count,
                ratio = (count.toDouble() / totalUnitCountDenom).coerceIn(0.0, 1.0)
            )
        }

        val agingBuckets = buildAgingBuckets(filteredPayments, now)

        val instBySchedule = scheduledInstallments.groupBy { it.scheduleId }
        val installmentPlans = paymentSchedules.map { schedule ->
            val list = instBySchedule[schedule.id].orEmpty().filter {
                it.status != InstallmentStatus.CANCELLED.name &&
                    it.approvalState != InstallmentApprovalState.PENDING_REVIEW.name
            }
            val resolvedStatuses = list.map { inst ->
                InstallmentStatusAutoUpdater.resolveStatus(inst.toDomain(), todayRiyadh)
            }
            val paidCount = resolvedStatuses.count { it == InstallmentStatus.PAID }
            val partialCount = resolvedStatuses.count { it == InstallmentStatus.PARTIALLY_PAID }
            val overdueCount = resolvedStatuses.count { it == InstallmentStatus.OVERDUE }
            val scheduledOrDueCount = resolvedStatuses.count {
                it == InstallmentStatus.SCHEDULED || it == InstallmentStatus.DUE
            }
            val expected = list.sumOf { it.expectedHalalas } / 100.0
            val collected = list.sumOf { it.collectedHalalas } / 100.0
            val remaining = list.sumOf { (it.expectedHalalas - it.collectedHalalas).coerceAtLeast(0L) } / 100.0
            val ratio = if (list.isNotEmpty()) paidCount.toDouble() / list.size.toDouble() else 0.0
            val tenant = schedule.tenantId?.let { tenantById[it] }
            InstallmentPlanSummary(
                schedule = schedule,
                tenantName = tenant?.fullName.orEmpty(),
                propertyName = propById[schedule.propertyId]?.name ?: tenant?.propertyId?.let { propById[it]?.name }.orEmpty(),
                unitNumber = unitById[schedule.unitId]?.unitNumber ?: tenant?.unitId?.let { unitById[it]?.unitNumber }.orEmpty(),
                totalInstallments = list.size,
                paidCount = paidCount,
                partialCount = partialCount,
                overdueCount = overdueCount,
                scheduledOrDueTodayCount = scheduledOrDueCount,
                expectedTotal = expected,
                collectedTotal = collected,
                remainingTotal = remaining,
                completionRatio = ratio
            )
        }

        val tenantBalances = tenants.mapNotNull { tenant ->
            val tPayments = filteredPayments.filter { it.tenantId == tenant.id }
            val tInst = scheduledInstallments.filter {
                it.tenantId == tenant.id && it.status != InstallmentStatus.CANCELLED.name
            }
            if (tPayments.isEmpty() && tInst.isEmpty() && !tenant.isActive) return@mapNotNull null
            val tCollected = tPayments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val tOverdue = tPayments.filter { it.isEffectivelyOverdue() }.sumOf { it.amount }
            val tPending = tPayments.filter { it.statusEnum != PaymentStatus.PAID && !it.isEffectivelyOverdue() }.sumOf { it.amount }
            val tUnpaid = tPending + tOverdue
            val paidInstCount = tInst.count {
                InstallmentStatusAutoUpdater.resolveStatus(it.toDomain(), todayRiyadh) == InstallmentStatus.PAID
            }
            TenantBalanceRow(
                tenant = tenant,
                propertyName = tenant.propertyId?.let { propById[it]?.name }.orEmpty(),
                unitLabel = tenant.unitId?.let { unitById[it]?.unitNumber }.orEmpty(),
                paidInstallmentsCount = paidInstCount,
                totalInstallmentsCount = tInst.size,
                totalCollected = tCollected,
                totalPending = tPending,
                unpaidBalance = tUnpaid,
                totalOverdue = tOverdue
            )
        }.sortedByDescending { it.unpaidBalance }

        val activeLegal = filteredLegalActions.filter { !it.isClosed }
        val enforcementCount = activeLegal.count {
            it.actionType == LegalActionType.ENFORCEMENT_REQUEST.name ||
                it.actionType == LegalActionType.EVICTION_PROCEDURE.name ||
                it.status == LegalActionStatus.ENFORCEMENT_ACTIVE.name
        }
        val legalSummary = LegalSummarySnapshot(
            totalProcedures = filteredLegalActions.size,
            activeProcedures = activeLegal.size,
            enforcementOrEvictionCount = enforcementCount,
            closedProcedures = filteredLegalActions.size - activeLegal.size,
            activeClaimedTotal = activeLegal.sumOf { it.claimedAmount }
        )

        return ReportsAnalyticsSnapshot(
            generatedAtMillis = now,
            filter = filter,
            kpis = kpis,
            reconciliation = reconciliation,
            monthlySeries = monthlySeries,
            annualSeries = annualSeries,
            paymentMethodBreakdown = paymentMethodBreakdown,
            expenseCategoryBreakdown = expenseCategoryBreakdown,
            unitStatusBreakdown = unitStatusBreakdown,
            propertyPerformances = propertyPerformances,
            unitPerformances = unitPerformances,
            agingBuckets = agingBuckets,
            installmentPlans = installmentPlans,
            tenantBalances = tenantBalances,
            legalSummary = legalSummary,
            filteredPayments = filteredPayments,
            filteredExpenses = filteredExpenses,
            filteredLegalActions = filteredLegalActions
        )
    }

    private fun buildMonthlySeries(
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>,
        nowMillis: Long
    ): List<MonthlyCashflowPoint> {
        val monthFmt = SimpleDateFormat("MMM", Locale.ENGLISH)
        val cal = Calendar.getInstance()

        val monthKeys = linkedSetOf<Pair<Int, Int>>()
        // Always include the last 6 months ending at nowMillis
        cal.timeInMillis = nowMillis
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, -5)
        repeat(6) {
            monthKeys.add(cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1))
            cal.add(Calendar.MONTH, 1)
        }
        // Also include any month present in filtered transactions
        payments.forEach { p ->
            cal.timeInMillis = p.paidDateMillis ?: p.dueDateMillis
            monthKeys.add(cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1))
        }
        expenses.forEach { e ->
            cal.timeInMillis = e.dateMillis
            monthKeys.add(cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1))
        }

        val sortedKeys = monthKeys.sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        return sortedKeys.map { (year, monthOneBased) ->
            val startCal = Calendar.getInstance().apply {
                set(year, monthOneBased - 1, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (startCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            val start = startCal.timeInMillis
            val end = endCal.timeInMillis

            val mPayments = payments.filter { (it.paidDateMillis ?: it.dueDateMillis) in start..end }
            val mExpenses = expenses.filter { it.dateMillis in start..end }

            val collected = mPayments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val pendingAndOverdue = mPayments.filter { it.statusEnum != PaymentStatus.PAID }.sumOf { it.amount }
            val expTotal = mExpenses.sumOf { it.amount }
            val expPaid = mExpenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }

            MonthlyCashflowPoint(
                year = year,
                monthOneBased = monthOneBased,
                label = monthFmt.format(Date(start)),
                collectedAmount = collected,
                pendingAndOverdueAmount = pendingAndOverdue,
                expensesAmount = expTotal,
                paidExpensesAmount = expPaid,
                netAmount = collected - expPaid,
                receiptsCount = mPayments.size,
                expensesCount = mExpenses.size
            )
        }
    }

    private fun buildAnnualSeries(
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>
    ): List<AnnualCashflowPoint> {
        val cal = Calendar.getInstance()
        val years = sortedSetOf<Int>()
        payments.forEach { p ->
            cal.timeInMillis = p.paidDateMillis ?: p.dueDateMillis
            years.add(cal.get(Calendar.YEAR))
        }
        expenses.forEach { e ->
            cal.timeInMillis = e.dateMillis
            years.add(cal.get(Calendar.YEAR))
        }
        return years.map { year ->
            val yPayments = payments.filter { p ->
                cal.timeInMillis = p.paidDateMillis ?: p.dueDateMillis
                cal.get(Calendar.YEAR) == year
            }
            val yExpenses = expenses.filter { e ->
                cal.timeInMillis = e.dateMillis
                cal.get(Calendar.YEAR) == year
            }
            val collected = yPayments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val pendingAndOverdue = yPayments.filter { it.statusEnum != PaymentStatus.PAID }.sumOf { it.amount }
            val expTotal = yExpenses.sumOf { it.amount }
            val expPaid = yExpenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
            AnnualCashflowPoint(
                year = year,
                receiptsCount = yPayments.size,
                expensesCount = yExpenses.size,
                collectedAmount = collected,
                pendingAndOverdueAmount = pendingAndOverdue,
                expensesAmount = expTotal,
                paidExpensesAmount = expPaid,
                netAmount = collected - expPaid
            )
        }
    }

    private fun buildAgingBuckets(payments: List<PaymentEntity>, nowMillis: Long): List<AgingBucketRow> {
        val unpaid = payments.filter { it.statusEnum != PaymentStatus.PAID }
        val totalUnpaid = unpaid.sumOf { it.amount }.takeIf { it > 0.0 } ?: 1.0
        val today = RiyadhDate.fromEpochMillis(nowMillis)
        val todayStartMillis = today.toStartOfDayMillis()

        val pastDue = unpaid.filter {
            it.statusEnum == PaymentStatus.OVERDUE || RiyadhDate.fromEpochMillis(it.dueDateMillis) < today
        }
        val pastDueIds = pastDue.mapTo(HashSet()) { it.id }
        val notDue = unpaid.filter { it.id !in pastDueIds }

        fun overdueElapsedMillis(p: PaymentEntity): Long {
            val dueStart = RiyadhDate.fromEpochMillis(p.dueDateMillis).toStartOfDayMillis()
            return (todayStartMillis - dueStart).coerceAtLeast(0L)
        }

        val b0To30 = pastDue.filter { overdueElapsedMillis(it) <= 30L * DAY_MS }
        val b31To60 = pastDue.filter { overdueElapsedMillis(it) in (30L * DAY_MS + 1L)..(60L * DAY_MS) }
        val b61To90 = pastDue.filter { overdueElapsedMillis(it) in (60L * DAY_MS + 1L)..(90L * DAY_MS) }
        val b90Plus = pastDue.filter { overdueElapsedMillis(it) > 90L * DAY_MS }

        fun row(bucket: AgingBucket, list: List<PaymentEntity>): AgingBucketRow {
            val amount = list.sumOf { it.amount }
            return AgingBucketRow(
                bucket = bucket,
                amount = amount,
                paymentsCount = list.size,
                ratio = (amount / totalUnpaid).coerceIn(0.0, 1.0)
            )
        }

        return listOf(
            row(AgingBucket.NOT_DUE_YET, notDue),
            row(AgingBucket.DAYS_0_30, b0To30),
            row(AgingBucket.DAYS_31_60, b31To60),
            row(AgingBucket.DAYS_61_90, b61To90),
            row(AgingBucket.DAYS_90_PLUS, b90Plus)
        )
    }
}
