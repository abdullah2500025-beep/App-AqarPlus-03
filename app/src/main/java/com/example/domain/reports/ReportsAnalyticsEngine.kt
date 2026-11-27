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
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class ReportPeriodPreset(val key: String) {
    ALL_RECORDS("ALL_RECORDS"),
    CURRENT_YEAR("CURRENT_YEAR"),
    SPECIFIC_YEAR("SPECIFIC_YEAR"),
    SPECIFIC_MONTH("SPECIFIC_MONTH"),
    CUSTOM_RANGE("CUSTOM_RANGE");

    fun label(lang: String): String = when (this) {
        ALL_RECORDS -> if (lang == "en") "All Records" else "كافة الفترات"
        CURRENT_YEAR -> if (lang == "en") "Current Year" else "السنة الحالية"
        SPECIFIC_YEAR -> if (lang == "en") "Specific Year" else "سنة محددة"
        SPECIFIC_MONTH -> if (lang == "en") "Specific Month" else "شهر محدد"
        CUSTOM_RANGE -> if (lang == "en") "Custom Range" else "فترة مخصصة"
    }
}

data class ReportPeriodFilter(
    val preset: ReportPeriodPreset = ReportPeriodPreset.ALL_RECORDS,
    val year: Int = Calendar.getInstance().get(Calendar.YEAR),
    val monthOneBased: Int = Calendar.getInstance().get(Calendar.MONTH) + 1,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null
) {
    fun resolveRangeMillis(nowMillis: Long = System.currentTimeMillis()): Pair<Long?, Long?> {
        return when (preset) {
            ReportPeriodPreset.ALL_RECORDS -> null to null
            ReportPeriodPreset.CURRENT_YEAR -> {
                val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
                yearBounds(cal.get(Calendar.YEAR))
            }
            ReportPeriodPreset.SPECIFIC_YEAR -> yearBounds(year)
            ReportPeriodPreset.SPECIFIC_MONTH -> monthBounds(year, monthOneBased.coerceIn(1, 12))
            ReportPeriodPreset.CUSTOM_RANGE -> {
                val s = customStartMillis?.let { startOfDay(it) }
                val e = customEndMillis?.let { endOfDay(it) }
                if (s != null && e != null && s > e) {
                    endOfDay(e).let { startOfDay(e) to endOfDay(s) }
                } else {
                    s to e
                }
            }
        }
    }

    fun contains(millis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val (start, end) = resolveRangeMillis(nowMillis)
        if (start != null && millis < start) return false
        if (end != null && millis > end) return false
        return true
    }

    fun describePeriod(formatting: DocumentFormattingContext, nowMillis: Long = System.currentTimeMillis()): String {
        val f = formatting
        return when (preset) {
            ReportPeriodPreset.ALL_RECORDS -> f.label("كافة الفترات المسجلة", "All Recorded Periods")
            ReportPeriodPreset.CURRENT_YEAR -> {
                val y = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.YEAR)
                f.label("السنة الحالية (${f.formatInt(y)})", "Current Year (${f.formatInt(y)})")
            }
            ReportPeriodPreset.SPECIFIC_YEAR -> f.label("سنة ${f.formatInt(year)}", "Year ${f.formatInt(year)}")
            ReportPeriodPreset.SPECIFIC_MONTH -> {
                val m = monthOneBased.coerceIn(1, 12)
                val monthName = monthDisplayName(m, f.documentLanguage)
                f.label("$monthName ${f.formatInt(year)}", "$monthName ${f.formatInt(year)}")
            }
            ReportPeriodPreset.CUSTOM_RANGE -> {
                val (s, e) = resolveRangeMillis(nowMillis)
                when {
                    s != null && e != null -> "${f.formatDate(s)} - ${f.formatDate(e)}"
                    s != null -> f.label("من ${f.formatDate(s)}", "From ${f.formatDate(s)}")
                    e != null -> f.label("حتى ${f.formatDate(e)}", "Until ${f.formatDate(e)}")
                    else -> f.label("فترة مخصصة", "Custom Range")
                }
            }
        }
    }

    companion object {
        private val AR_MONTH_NAMES = arrayOf(
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
        )
        private val EN_MONTH_NAMES = arrayOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )

        fun monthDisplayName(monthOneBased: Int, docLang: DocumentLanguage): String {
            val idx = (monthOneBased - 1).coerceIn(0, 11)
            return when (docLang) {
                DocumentLanguage.ARABIC -> AR_MONTH_NAMES[idx]
                DocumentLanguage.ENGLISH -> EN_MONTH_NAMES[idx]
                DocumentLanguage.BILINGUAL -> "${AR_MONTH_NAMES[idx]} | ${EN_MONTH_NAMES[idx]}"
            }
        }

        private fun yearBounds(targetYear: Int): Pair<Long, Long> {
            val start = Calendar.getInstance().apply {
                clear()
                set(targetYear, Calendar.JANUARY, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val end = Calendar.getInstance().apply {
                clear()
                set(targetYear, Calendar.DECEMBER, 31, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis
            return start to end
        }

        private fun monthBounds(targetYear: Int, targetMonthOneBased: Int): Pair<Long, Long> {
            val cal = Calendar.getInstance().apply {
                clear()
                set(targetYear, targetMonthOneBased - 1, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            return start to cal.timeInMillis
        }

        private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        private fun endOfDay(millis: Long): Long = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }
}

data class ReportKpis(
    val collectedTotal: Double,
    val pendingTotal: Double,
    val overdueTotal: Double,
    val expectedTotal: Double,
    val totalBilled: Double,
    val collectionRate: Double,
    val expensesTotal: Double,
    val paidExpensesTotal: Double,
    val pendingExpensesTotal: Double,
    val netProfit: Double,
    val netMarginRatio: Double,
    val rentCollectedTotal: Double,
    val brokerageFeesTotal: Double,
    val cancellationFeesTotal: Double,
    val debtPendingOrOverdueTotal: Double,
    val totalProperties: Int,
    val totalUnits: Int,
    val leasableUnits: Int,
    val occupiedUnits: Int,
    val vacantUnits: Int,
    val maintenanceUnits: Int,
    val notEligibleUnits: Int,
    val occupancyRate: Double,
    val activeContractsCount: Int,
    val expiringSoonContractsCount: Int,
    val expiredContractsCount: Int,
    val companyTenantsCount: Int,
    val individualTenantsCount: Int,
    val averageUnitRent: Double,
    val paymentsCount: Int,
    val paidPaymentsCount: Int,
    val overduePaymentsCount: Int,
    val expensesCount: Int
)

data class MonthlyCashflowPoint(
    val year: Int,
    val monthOneBased: Int,
    val yearMonthKey: String,
    val collectedAmount: Double,
    val pendingAndOverdueAmount: Double,
    val expensesAmount: Double,
    val paidExpensesAmount: Double,
    val netAmount: Double,
    val receiptsCount: Int,
    val expensesCount: Int
)

data class AnnualCashflowPoint(
    val year: Int,
    val collectedAmount: Double,
    val pendingAndOverdueAmount: Double,
    val expensesAmount: Double,
    val paidExpensesAmount: Double,
    val netAmount: Double,
    val receiptsCount: Int,
    val expensesCount: Int
)

data class StatusBreakdownItem(
    val status: UnitStatus,
    val count: Int,
    val ratio: Double
)

data class MethodBreakdownItem(
    val method: PaymentMethod,
    val count: Int,
    val collectedAmount: Double,
    val totalAmount: Double,
    val ratio: Double
)

data class PaymentCategoryBreakdownItem(
    val category: PaymentCategory,
    val count: Int,
    val collectedAmount: Double,
    val pendingOrOverdueAmount: Double,
    val totalAmount: Double
)

data class ExpenseBreakdownItem(
    val category: ExpenseCategory,
    val count: Int,
    val paidAmount: Double,
    val pendingAmount: Double,
    val totalAmount: Double,
    val ratio: Double
)

data class PropertyPerformanceRow(
    val property: PropertyEntity,
    val totalUnits: Int,
    val leasableUnits: Int,
    val occupiedUnits: Int,
    val vacantUnits: Int,
    val maintenanceUnits: Int,
    val notEligibleUnits: Int,
    val occupancyRate: Double,
    val collectedAmount: Double,
    val pendingAmount: Double,
    val overdueAmount: Double,
    val totalExpensesAmount: Double,
    val paidExpensesAmount: Double,
    val netIncome: Double,
    val expectedMonthlyOrAnnualRentRoll: Double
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

data class TenantBalanceRow(
    val tenant: TenantEntity,
    val propertyName: String,
    val unitLabel: String,
    val totalExpectedOrBilled: Double,
    val totalCollected: Double,
    val totalPending: Double,
    val totalOverdue: Double,
    val unpaidBalance: Double,
    val paidInstallmentsCount: Int,
    val totalInstallmentsCount: Int,
    val nextDueDateMillis: Long?
)

enum class AgingBucket(val arLabel: String, val enLabel: String, val minDays: Int, val maxDays: Int?) {
    NOT_DUE_YET("مستحقات قادمة", "Upcoming / Not Yet Due", Int.MIN_VALUE, -1),
    DAYS_0_30("متأخر 0 - 30 يوماً", "Overdue 0 - 30 Days", 0, 30),
    DAYS_31_60("متأخر 31 - 60 يوماً", "Overdue 31 - 60 Days", 31, 60),
    DAYS_61_90("متأخر 61 - 90 يوماً", "Overdue 61 - 90 Days", 61, 90),
    DAYS_90_PLUS("متأخر +90 يوماً", "Overdue 90+ Days", 91, null);

    fun label(formatting: DocumentFormattingContext): String = formatting.label(arLabel, enLabel)
}

data class AgingBucketRow(
    val bucket: AgingBucket,
    val paymentsCount: Int,
    val amount: Double,
    val ratio: Double
)

data class InstallmentPlanTrackingRow(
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

data class LegalSummarySnapshot(
    val totalProcedures: Int,
    val activeProcedures: Int,
    val closedProcedures: Int,
    val enforcementOrEvictionCount: Int,
    val activeClaimedTotal: Double,
    val allClaimedTotal: Double
)

data class ReconciliationAudit(
    val kpiCollected: Double,
    val propertyAllocatedCollected: Double,
    val unallocatedCollected: Double,
    val monthlySumCollected: Double,
    val kpiTotalExpenses: Double,
    val propertyAllocatedExpenses: Double,
    val unallocatedExpenses: Double,
    val monthlySumExpenses: Double,
    val kpiPaidExpenses: Double,
    val kpiNetProfit: Double,
    val isReconciled: Boolean
)

data class ReportsAnalyticsSnapshot(
    val filter: ReportPeriodFilter,
    val generatedAtMillis: Long,
    val kpis: ReportKpis,
    val filteredPayments: List<PaymentEntity>,
    val filteredExpenses: List<ExpenseEntity>,
    val filteredInstallments: List<ScheduledInstallmentEntity>,
    val filteredLegalActions: List<LegalActionEntity>,
    val monthlySeries: List<MonthlyCashflowPoint>,
    val annualSeries: List<AnnualCashflowPoint>,
    val unitStatusBreakdown: List<StatusBreakdownItem>,
    val paymentMethodBreakdown: List<MethodBreakdownItem>,
    val paymentCategoryBreakdown: List<PaymentCategoryBreakdownItem>,
    val expenseCategoryBreakdown: List<ExpenseBreakdownItem>,
    val propertyPerformances: List<PropertyPerformanceRow>,
    val unitPerformances: List<UnitPerformanceRow>,
    val tenantBalances: List<TenantBalanceRow>,
    val agingBuckets: List<AgingBucketRow>,
    val installmentPlans: List<InstallmentPlanTrackingRow>,
    val legalSummary: LegalSummarySnapshot,
    val reconciliation: ReconciliationAudit
)

object ReportsAnalyticsEngine {

    private const val ONE_DAY_MILLIS = 86_400_000L

    fun build(
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>,
        paymentSchedules: List<PaymentScheduleEntity> = emptyList(),
        scheduledInstallments: List<ScheduledInstallmentEntity> = emptyList(),
        paymentCollections: List<PaymentCollectionTransactionEntity> = emptyList(),
        legalActions: List<LegalActionEntity> = emptyList(),
        sequenceResolution: PaymentSequenceResolution? = null,
        filter: ReportPeriodFilter = ReportPeriodFilter(),
        nowMillis: Long = System.currentTimeMillis()
    ): ReportsAnalyticsSnapshot {
        val propsById = properties.associateBy { it.id }
        val unitsById = units.associateBy { it.id }
        val tenantsById = tenants.associateBy { it.id }
        val activeTenantByUnit = buildActiveTenantByUnitMap(tenants)

        // Filter payments strictly by period: Paid uses paidDateMillis ?: dueDateMillis; Pending/Overdue uses dueDateMillis.
        val filteredPayments = payments.filter { p ->
            val effectiveMillis = if (p.statusEnum == PaymentStatus.PAID) {
                p.paidDateMillis ?: p.dueDateMillis
            } else {
                p.dueDateMillis
            }
            filter.contains(effectiveMillis, nowMillis)
        }.sortedByDescending { it.paidDateMillis ?: it.dueDateMillis }

        val filteredExpenses = expenses.filter { exp ->
            filter.contains(exp.dateMillis, nowMillis)
        }.sortedByDescending { it.dateMillis }

        val activeInstallments = scheduledInstallments.filter {
            it.status != InstallmentStatus.CANCELLED.name
        }
        val filteredInstallments = activeInstallments.filter { inst ->
            filter.contains(inst.dueDateMillis, nowMillis)
        }.sortedBy { it.dueDateMillis }

        val filteredLegalActions = legalActions.filter { la ->
            filter.contains(la.actionDateMillis, nowMillis)
        }.sortedByDescending { it.actionDateMillis }

        // Financial Totals
        val paidPayments = filteredPayments.filter { it.statusEnum == PaymentStatus.PAID }
        val pendingPayments = filteredPayments.filter { it.statusEnum == PaymentStatus.PENDING }
        val overduePayments = filteredPayments.filter { it.statusEnum == PaymentStatus.OVERDUE }

        val collectedTotal = paidPayments.sumOf { it.amount }
        val pendingTotal = pendingPayments.sumOf { it.amount }
        val overdueTotal = overduePayments.sumOf { it.amount }
        val expectedTotal = pendingTotal + overdueTotal
        val totalBilled = collectedTotal + expectedTotal
        val collectionRate = if (totalBilled > 0.0) (collectedTotal / totalBilled).coerceIn(0.0, 1.0) else 0.0

        val expensesTotal = filteredExpenses.sumOf { it.amount }
        val paidExpensesTotal = filteredExpenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
        val pendingExpensesTotal = filteredExpenses.filter { it.statusEnum == ExpenseStatus.PENDING }.sumOf { it.amount }
        val netProfit = collectedTotal - paidExpensesTotal
        val netMarginRatio = if (collectedTotal > 0.0) (netProfit / collectedTotal).coerceIn(-1.0, 1.0) else 0.0

        // Portfolio / Units KPIs
        val totalUnits = units.size
        val occupiedUnits = units.count { it.statusEnum == UnitStatus.OCCUPIED }
        val vacantUnits = units.count { it.statusEnum == UnitStatus.VACANT }
        val maintenanceUnits = units.count { it.statusEnum == UnitStatus.MAINTENANCE }
        val notEligibleUnits = units.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
        val leasableUnits = (totalUnits - notEligibleUnits).coerceAtLeast(0)
        val occupancyRate = if (leasableUnits > 0) (occupiedUnits.toDouble() / leasableUnits.toDouble()).coerceIn(0.0, 1.0) else 0.0
        val averageUnitRent = if (totalUnits > 0) units.sumOf { it.rentAmount } / totalUnits else 0.0

        val activeTenants = tenants.filter { it.isActive }
        val expiringSoonCount = activeTenants.count {
            it.leaseEndMillis >= nowMillis && (it.leaseEndMillis - nowMillis) <= 30L * ONE_DAY_MILLIS
        }
        val expiredContractsCount = tenants.count { !it.isActive || it.leaseEndMillis < nowMillis }

        val kpis = ReportKpis(
            collectedTotal = collectedTotal,
            pendingTotal = pendingTotal,
            overdueTotal = overdueTotal,
            expectedTotal = expectedTotal,
            totalBilled = totalBilled,
            collectionRate = collectionRate,
            expensesTotal = expensesTotal,
            paidExpensesTotal = paidExpensesTotal,
            pendingExpensesTotal = pendingExpensesTotal,
            netProfit = netProfit,
            netMarginRatio = netMarginRatio,
            rentCollectedTotal = paidPayments.filter { it.categoryEnum == PaymentCategory.RENT }.sumOf { it.amount },
            brokerageFeesTotal = filteredPayments.filter { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }.sumOf { it.amount },
            cancellationFeesTotal = filteredPayments.filter { it.categoryEnum == PaymentCategory.CANCELLATION_FEE }.sumOf { it.amount },
            debtPendingOrOverdueTotal = (pendingPayments + overduePayments).filter { it.categoryEnum == PaymentCategory.DEBT }.sumOf { it.amount },
            totalProperties = properties.size,
            totalUnits = totalUnits,
            leasableUnits = leasableUnits,
            occupiedUnits = occupiedUnits,
            vacantUnits = vacantUnits,
            maintenanceUnits = maintenanceUnits,
            notEligibleUnits = notEligibleUnits,
            occupancyRate = occupancyRate,
            activeContractsCount = activeTenants.size,
            expiringSoonContractsCount = expiringSoonCount,
            expiredContractsCount = expiredContractsCount,
            companyTenantsCount = tenants.count { it.isCompany },
            individualTenantsCount = tenants.count { !it.isCompany },
            averageUnitRent = averageUnitRent,
            paymentsCount = filteredPayments.size,
            paidPaymentsCount = paidPayments.size,
            overduePaymentsCount = overduePayments.size,
            expensesCount = filteredExpenses.size
        )

        // Monthly Cashflow Series
        val monthBuckets = sortedMapOf<String, MutableMonthAcc>()
        val cal = Calendar.getInstance()
        fun ensureMonth(millis: Long): MutableMonthAcc {
            cal.timeInMillis = millis
            val y = cal.get(Calendar.YEAR)
            val m = cal.get(Calendar.MONTH) + 1
            val key = String.format(Locale.US, "%04d-%02d", y, m)
            return monthBuckets.getOrPut(key) { MutableMonthAcc(y, m, key) }
        }
        filteredPayments.forEach { p ->
            val millis = if (p.statusEnum == PaymentStatus.PAID) (p.paidDateMillis ?: p.dueDateMillis) else p.dueDateMillis
            val acc = ensureMonth(millis)
            acc.receiptsCount++
            if (p.statusEnum == PaymentStatus.PAID) {
                acc.collected += p.amount
            } else {
                acc.pendingAndOverdue += p.amount
            }
        }
        filteredExpenses.forEach { exp ->
            val acc = ensureMonth(exp.dateMillis)
            acc.expensesCount++
            acc.expensesTotal += exp.amount
            if (exp.statusEnum == ExpenseStatus.PAID) {
                acc.paidExpenses += exp.amount
            }
        }
        val monthlySeries = monthBuckets.values.map { acc ->
            MonthlyCashflowPoint(
                year = acc.year,
                monthOneBased = acc.monthOneBased,
                yearMonthKey = acc.key,
                collectedAmount = acc.collected,
                pendingAndOverdueAmount = acc.pendingAndOverdue,
                expensesAmount = acc.expensesTotal,
                paidExpensesAmount = acc.paidExpenses,
                netAmount = acc.collected - acc.paidExpenses,
                receiptsCount = acc.receiptsCount,
                expensesCount = acc.expensesCount
            )
        }

        // Annual Cashflow Series
        val annualSeries = monthlySeries
            .groupBy { it.year }
            .toSortedMap()
            .map { (yr, pts) ->
                val col = pts.sumOf { it.collectedAmount }
                val paidExp = pts.sumOf { it.paidExpensesAmount }
                AnnualCashflowPoint(
                    year = yr,
                    collectedAmount = col,
                    pendingAndOverdueAmount = pts.sumOf { it.pendingAndOverdueAmount },
                    expensesAmount = pts.sumOf { it.expensesAmount },
                    paidExpensesAmount = paidExp,
                    netAmount = col - paidExp,
                    receiptsCount = pts.sumOf { it.receiptsCount },
                    expensesCount = pts.sumOf { it.expensesCount }
                )
            }

        // Unit Status Breakdown
        val unitStatusBreakdown = UnitStatus.entries.map { status ->
            val count = units.count { it.statusEnum == status }
            StatusBreakdownItem(
                status = status,
                count = count,
                ratio = if (totalUnits > 0) count.toDouble() / totalUnits.toDouble() else 0.0
            )
        }.filter { it.count > 0 || it.status == UnitStatus.OCCUPIED || it.status == UnitStatus.VACANT }

        // Payment Method Breakdown (based on collected paid payments; if none paid, show all recorded)
        val methodSource = if (paidPayments.isNotEmpty()) paidPayments else filteredPayments
        val methodDenom = methodSource.sumOf { it.amount }.coerceAtLeast(1.0)
        val paymentMethodBreakdown = PaymentMethod.entries.mapNotNull { method ->
            val group = filteredPayments.filter { it.methodEnum == method }
            if (group.isEmpty()) return@mapNotNull null
            val col = group.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val tot = group.sumOf { it.amount }
            val numForRatio = if (paidPayments.isNotEmpty()) col else tot
            MethodBreakdownItem(
                method = method,
                count = group.size,
                collectedAmount = col,
                totalAmount = tot,
                ratio = (numForRatio / methodDenom).coerceIn(0.0, 1.0)
            )
        }.sortedByDescending { it.collectedAmount }

        // Payment Category Breakdown
        val paymentCategoryBreakdown = PaymentCategory.entries.mapNotNull { cat ->
            val group = filteredPayments.filter { it.categoryEnum == cat }
            if (group.isEmpty()) return@mapNotNull null
            val col = group.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val unpaid = group.filter { it.statusEnum != PaymentStatus.PAID }.sumOf { it.amount }
            PaymentCategoryBreakdownItem(
                category = cat,
                count = group.size,
                collectedAmount = col,
                pendingOrOverdueAmount = unpaid,
                totalAmount = col + unpaid
            )
        }.sortedByDescending { it.totalAmount }

        // Expense Category Breakdown
        val expDenom = expensesTotal.coerceAtLeast(1.0)
        val expenseCategoryBreakdown = ExpenseCategory.entries.mapNotNull { cat ->
            val group = filteredExpenses.filter { it.categoryEnum == cat }
            if (group.isEmpty()) return@mapNotNull null
            val paidExp = group.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
            val pendExp = group.filter { it.statusEnum == ExpenseStatus.PENDING }.sumOf { it.amount }
            val tot = paidExp + pendExp
            ExpenseBreakdownItem(
                category = cat,
                count = group.size,
                paidAmount = paidExp,
                pendingAmount = pendExp,
                totalAmount = tot,
                ratio = (tot / expDenom).coerceIn(0.0, 1.0)
            )
        }.sortedByDescending { it.totalAmount }

        // Property Performance (strictly matched via payment.propertyId or unit.propertyId -> propsById)
        fun resolvePropertyIdForPayment(p: PaymentEntity): Long? {
            if (p.propertyId != null && propsById.containsKey(p.propertyId)) return p.propertyId
            val unitProp = p.unitId?.let { unitsById[it]?.propertyId }
            if (unitProp != null && propsById.containsKey(unitProp)) return unitProp
            val tenantProp = p.tenantId?.let { tenantsById[it]?.propertyId }
            if (tenantProp != null && propsById.containsKey(tenantProp)) return tenantProp
            return null
        }

        fun resolvePropertyIdForExpense(e: ExpenseEntity): Long? {
            if (e.propertyId != null && propsById.containsKey(e.propertyId)) return e.propertyId
            val unitProp = e.unitId?.let { unitsById[it]?.propertyId }
            if (unitProp != null && propsById.containsKey(unitProp)) return unitProp
            return null
        }

        val paymentsByPropId = filteredPayments.groupBy { resolvePropertyIdForPayment(it) }
        val expensesByPropId = filteredExpenses.groupBy { resolvePropertyIdForExpense(it) }
        val unitsByPropId = units.groupBy { it.propertyId }

        val propertyPerformances = properties.map { prop ->
            val propUnits = unitsByPropId[prop.id].orEmpty()
            val pLeasable = propUnits.count { it.statusEnum.isLeasable }
            val pOccupied = propUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
            val pVacant = propUnits.count { it.statusEnum == UnitStatus.VACANT }
            val pMaint = propUnits.count { it.statusEnum == UnitStatus.MAINTENANCE }
            val pNotElig = propUnits.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
            val pOccRate = if (pLeasable > 0) (pOccupied.toDouble() / pLeasable.toDouble()).coerceIn(0.0, 1.0) else 0.0

            val pPays = paymentsByPropId[prop.id].orEmpty()
            val pExps = expensesByPropId[prop.id].orEmpty()

            val pCol = pPays.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val pPend = pPays.filter { it.statusEnum == PaymentStatus.PENDING }.sumOf { it.amount }
            val pOver = pPays.filter { it.statusEnum == PaymentStatus.OVERDUE }.sumOf { it.amount }
            val pExpTot = pExps.sumOf { it.amount }
            val pExpPaid = pExps.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }

            PropertyPerformanceRow(
                property = prop,
                totalUnits = propUnits.size,
                leasableUnits = pLeasable,
                occupiedUnits = pOccupied,
                vacantUnits = pVacant,
                maintenanceUnits = pMaint,
                notEligibleUnits = pNotElig,
                occupancyRate = pOccRate,
                collectedAmount = pCol,
                pendingAmount = pPend,
                overdueAmount = pOver,
                totalExpensesAmount = pExpTot,
                paidExpensesAmount = pExpPaid,
                netIncome = pCol - pExpPaid,
                expectedMonthlyOrAnnualRentRoll = propUnits.sumOf { it.rentAmount }
            )
        }.sortedByDescending { it.netIncome }

        // Unit Performances
        val paymentsByUnitId = filteredPayments.groupBy { it.unitId }
        val expensesByUnitId = filteredExpenses.groupBy { it.unitId }
        val unitPerformances = units.map { unit ->
            val uPays = paymentsByUnitId[unit.id].orEmpty()
            val uExps = expensesByUnitId[unit.id].orEmpty()
            val col = uPays.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val unpaid = uPays.filter { it.statusEnum != PaymentStatus.PAID }.sumOf { it.amount }
            val expTot = uExps.sumOf { it.amount }
            val expPaid = uExps.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
            UnitPerformanceRow(
                unit = unit,
                propertyName = propsById[unit.propertyId]?.name.orEmpty(),
                activeTenantName = activeTenantByUnit[unit.id]?.fullName.orEmpty(),
                collectedAmount = col,
                pendingOrOverdueAmount = unpaid,
                expensesAmount = expTot,
                netIncome = col - expPaid
            )
        }.sortedWith(compareByDescending<UnitPerformanceRow> { it.collectedAmount }.thenByDescending { it.pendingOrOverdueAmount })

        // Tenant Balances (Strictly from tenants table, NEVER PersonUnitRoleEntity)
        val paymentsByTenantId = filteredPayments.groupBy { it.tenantId }
        val tenantBalances = tenants.map { tenant ->
            val tPays = paymentsByTenantId[tenant.id].orEmpty()
            val col = tPays.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }
            val pend = tPays.filter { it.statusEnum == PaymentStatus.PENDING }.sumOf { it.amount }
            val over = tPays.filter { it.statusEnum == PaymentStatus.OVERDUE }.sumOf { it.amount }
            val prog = sequenceResolution?.progressForTenant(tenant.id)
            val nextDue = tPays
                .filter { it.statusEnum != PaymentStatus.PAID }
                .minOfOrNull { it.dueDateMillis }
            val propName = tenant.propertyId?.let { propsById[it]?.name }
                ?: tenant.allUnitIds.firstOrNull()?.let { uid -> unitsById[uid]?.propertyId?.let { propsById[it]?.name } }
                ?: ""
            val unitLabel = tenant.allUnitIds.mapNotNull { uid -> unitsById[uid]?.unitNumber }.joinToString(", ")
            TenantBalanceRow(
                tenant = tenant,
                propertyName = propName,
                unitLabel = unitLabel,
                totalExpectedOrBilled = col + pend + over,
                totalCollected = col,
                totalPending = pend,
                totalOverdue = over,
                unpaidBalance = pend + over,
                paidInstallmentsCount = prog?.paidCount ?: tPays.count { it.statusEnum == PaymentStatus.PAID },
                totalInstallmentsCount = prog?.totalInstallments ?: tPays.size,
                nextDueDateMillis = nextDue
            )
        }.sortedWith(compareByDescending<TenantBalanceRow> { it.totalOverdue }.thenByDescending { it.unpaidBalance })

        // Overdue & Pending Aging Buckets
        val unpaidPayments = filteredPayments.filter { it.statusEnum != PaymentStatus.PAID }
        val unpaidDenom = unpaidPayments.sumOf { it.amount }.coerceAtLeast(1.0)
        val agingMap = AgingBucket.entries.associateWith { mutableListOf<PaymentEntity>() }
        unpaidPayments.forEach { p ->
            val daysPastDue = ((nowMillis - p.dueDateMillis) / ONE_DAY_MILLIS).toInt()
            val bucket = when {
                daysPastDue < 0 && p.statusEnum != PaymentStatus.OVERDUE -> AgingBucket.NOT_DUE_YET
                daysPastDue <= 30 -> AgingBucket.DAYS_0_30
                daysPastDue <= 60 -> AgingBucket.DAYS_31_60
                daysPastDue <= 90 -> AgingBucket.DAYS_61_90
                else -> AgingBucket.DAYS_90_PLUS
            }
            agingMap[bucket]?.add(p)
        }
        val agingBuckets = AgingBucket.entries.map { bucket ->
            val list = agingMap[bucket].orEmpty()
            val amt = list.sumOf { it.amount }
            AgingBucketRow(
                bucket = bucket,
                paymentsCount = list.size,
                amount = amt,
                ratio = if (unpaidPayments.isEmpty()) 0.0 else (amt / unpaidDenom).coerceIn(0.0, 1.0)
            )
        }

        // Installment Plan Tracking Rows
        val instByScheduleId = activeInstallments.groupBy { it.scheduleId }
        val installmentPlans = paymentSchedules
            .sortedWith(compareByDescending<PaymentScheduleEntity> { it.isActive }.thenByDescending { it.planSequence })
            .map { sch ->
                val schInst = instByScheduleId[sch.id].orEmpty()
                val relevantInst = if (filter.preset == ReportPeriodPreset.ALL_RECORDS) {
                    schInst
                } else {
                    schInst.filter { filter.contains(it.dueDateMillis, nowMillis) }.ifEmpty { schInst }
                }
                val expectedTot = relevantInst.sumOf { MoneyHalala.toBigDecimalMajor(it.expectedHalalas).toDouble() }
                val collectedTot = relevantInst.sumOf { MoneyHalala.toBigDecimalMajor(it.collectedHalalas).toDouble() }
                val remTot = relevantInst.sumOf {
                    MoneyHalala.toBigDecimalMajor((it.expectedHalalas - it.collectedHalalas).coerceAtLeast(0L)).toDouble()
                }
                val paidCount = relevantInst.count { it.status == InstallmentStatus.PAID.name }
                val partialCount = relevantInst.count { it.status == InstallmentStatus.PARTIALLY_PAID.name }
                val overdueCount = relevantInst.count { it.status == InstallmentStatus.OVERDUE.name }
                val scheduledCount = relevantInst.count {
                    it.status == InstallmentStatus.SCHEDULED.name || it.status == InstallmentStatus.DUE.name
                }
                val tName = tenantsById[sch.tenantId]?.fullName ?: relevantInst.firstOrNull()?.tenantNameSnapshot.orEmpty()
                val pName = sch.propertyId?.let { propsById[it]?.name } ?: relevantInst.firstOrNull()?.propertyNameSnapshot.orEmpty()
                val uNum = sch.unitId?.let { unitsById[it]?.unitNumber } ?: relevantInst.firstOrNull()?.unitNumberSnapshot.orEmpty()
                InstallmentPlanTrackingRow(
                    schedule = sch,
                    tenantName = tName,
                    propertyName = pName,
                    unitNumber = uNum,
                    totalInstallments = relevantInst.size,
                    paidCount = paidCount,
                    partialCount = partialCount,
                    overdueCount = overdueCount,
                    scheduledOrDueTodayCount = scheduledCount,
                    expectedTotal = expectedTot,
                    collectedTotal = collectedTot,
                    remainingTotal = remTot,
                    completionRatio = if (expectedTot > 0.0) (collectedTot / expectedTot).coerceIn(0.0, 1.0) else 0.0
                )
            }

        // Legal Procedures Summary (Reference-Only, Zero Double-Counting)
        val activeLegal = filteredLegalActions.filter { !it.isClosed }
        val closedLegal = filteredLegalActions.filter { it.isClosed }
        val enfCount = activeLegal.count {
            it.actionTypeEnum == LegalActionType.ENFORCEMENT_REQUEST ||
                it.actionTypeEnum == LegalActionType.EVICTION_PROCEDURE ||
                it.statusEnum == LegalActionStatus.ENFORCEMENT_ACTIVE
        }
        val legalSummary = LegalSummarySnapshot(
            totalProcedures = filteredLegalActions.size,
            activeProcedures = activeLegal.size,
            closedProcedures = closedLegal.size,
            enforcementOrEvictionCount = enfCount,
            activeClaimedTotal = activeLegal.sumOf { it.claimedAmount },
            allClaimedTotal = filteredLegalActions.sumOf { it.claimedAmount }
        )

        // Reconciliation Audit
        val propAllocatedCollected = propertyPerformances.sumOf { it.collectedAmount }
        val unallocatedCollected = paymentsByPropId[null].orEmpty()
            .filter { it.statusEnum == PaymentStatus.PAID }
            .sumOf { it.amount }
        val propAllocatedExpenses = propertyPerformances.sumOf { it.totalExpensesAmount }
        val unallocatedExpenses = expensesByPropId[null].orEmpty().sumOf { it.amount }
        val monthlyCollectedSum = monthlySeries.sumOf { it.collectedAmount }
        val monthlyExpensesSum = monthlySeries.sumOf { it.expensesAmount }

        val isReconciled =
            abs((propAllocatedCollected + unallocatedCollected) - collectedTotal) <= 0.01 &&
                abs((propAllocatedExpenses + unallocatedExpenses) - expensesTotal) <= 0.01 &&
                abs(monthlyCollectedSum - collectedTotal) <= 0.01 &&
                abs(monthlyExpensesSum - expensesTotal) <= 0.01

        val reconciliation = ReconciliationAudit(
            kpiCollected = collectedTotal,
            propertyAllocatedCollected = propAllocatedCollected,
            unallocatedCollected = unallocatedCollected,
            monthlySumCollected = monthlyCollectedSum,
            kpiTotalExpenses = expensesTotal,
            propertyAllocatedExpenses = propAllocatedExpenses,
            unallocatedExpenses = unallocatedExpenses,
            monthlySumExpenses = monthlyExpensesSum,
            kpiPaidExpenses = paidExpensesTotal,
            kpiNetProfit = netProfit,
            isReconciled = isReconciled
        )

        return ReportsAnalyticsSnapshot(
            filter = filter,
            generatedAtMillis = nowMillis,
            kpis = kpis,
            filteredPayments = filteredPayments,
            filteredExpenses = filteredExpenses,
            filteredInstallments = filteredInstallments,
            filteredLegalActions = filteredLegalActions,
            monthlySeries = monthlySeries,
            annualSeries = annualSeries,
            unitStatusBreakdown = unitStatusBreakdown,
            paymentMethodBreakdown = paymentMethodBreakdown,
            paymentCategoryBreakdown = paymentCategoryBreakdown,
            expenseCategoryBreakdown = expenseCategoryBreakdown,
            propertyPerformances = propertyPerformances,
            unitPerformances = unitPerformances,
            tenantBalances = tenantBalances,
            agingBuckets = agingBuckets,
            installmentPlans = installmentPlans,
            legalSummary = legalSummary,
            reconciliation = reconciliation
        )
    }

    private class MutableMonthAcc(
        val year: Int,
        val monthOneBased: Int,
        val key: String,
        var collected: Double = 0.0,
        var pendingAndOverdue: Double = 0.0,
        var expensesTotal: Double = 0.0,
        var paidExpenses: Double = 0.0,
        var receiptsCount: Int = 0,
        var expensesCount: Int = 0
    )
}
