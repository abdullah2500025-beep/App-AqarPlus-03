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
import com.example.domain.payments.BalanceResolutionResult
import com.example.domain.payments.ClaimObligationGroup
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.payments.RiyadhDate
import com.example.domain.receipts.DocumentFormattingContext
import com.example.domain.receipts.DocumentLanguage
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.round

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
    val rentCollectedTotal: Double = 0.0,
    val rentPendingTotal: Double = 0.0,
    val rentOverdueTotal: Double = 0.0,
    val rentExpectedTotal: Double = 0.0,
    val otherFeesCollectedTotal: Double = 0.0,
    val securityDepositsCollectedTotal: Double = 0.0,
    val securityDepositsPendingTotal: Double = 0.0,
    val advanceCollectedTotal: Double = 0.0,
    val advancePendingTotal: Double = 0.0,
    val feesPendingOrOverdueTotal: Double = 0.0,
    val unallocatedCollectedTotal: Double = 0.0,
    val pendingReviewExpectedTotal: Double = 0.0,
    val grossCashInflowTotal: Double = 0.0,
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
    val expiringSoonContractsCount: Int = 0,
    val eligibleUnallocatedCreditTotal: Double = 0.0,
    val manualReviewUnallocatedCreditTotal: Double = 0.0
) {
    val totalUnits: Int get() = totalUnitsCount
    val occupiedUnits: Int get() = occupiedUnitsCount
    val vacantUnits: Int get() = vacantUnitsCount
    val maintenanceUnits: Int get() = maintenanceUnitsCount
    val leasableUnits: Int get() = (totalUnitsCount - notEligibleUnits).coerceAtLeast(0)
    val otherOperatingCollectedTotal: Double get() = brokerageFeesTotal + cancellationFeesTotal + otherFeesCollectedTotal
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
    val filteredLegalActions: List<LegalActionEntity>,
    val directAllocatedCollections: List<PaymentCollectionTransactionEntity> = emptyList(),
    val unallocatedCollections: List<PaymentCollectionTransactionEntity> = emptyList(),
    val reallocatedLegacyPaymentAmounts: Map<Long, Double> = emptyMap(),
    val remainingUnpaidAmountByPaymentId: Map<Long, Double> = emptyMap(),
    val collectionEffectiveCategoryById: Map<Long, PaymentCategory> = emptyMap()
)

data class NormalizedExportLedgerRow(
    val receiptNumber: String,
    val installmentCode: String,
    val tenantName: String,
    val propertyName: String,
    val unitNumber: String,
    val category: PaymentCategory,
    val isAllocatedFromAdvance: Boolean = false,
    val isDirectCollection: Boolean = false,
    val isUnallocatedCollection: Boolean = false,
    val paymentMethod: PaymentMethod,
    val issuedByName: String,
    val dueDateMillis: Long,
    val paidDateMillis: Long?,
    val statusAr: String,
    val statusEn: String,
    val amount: Double,
    val notes: String,
    val originalPayment: PaymentEntity? = null
)

typealias AnalyticsSnapshot = ReportsAnalyticsSnapshot

object ReportsAnalyticsEngine {

    private const val DAY_MS = 86_400_000L

    fun buildNormalizedLedgerRows(
        snapshot: ReportsAnalyticsSnapshot,
        sequenceResolution: PaymentSequenceResolution,
        tenants: List<TenantEntity> = emptyList(),
        properties: List<PropertyEntity> = emptyList(),
        units: List<UnitEntity> = emptyList()
    ): List<NormalizedExportLedgerRow> {
        val tenantById = linkedMapOf<Long, TenantEntity>().apply {
            tenants.forEach { put(it.id, it) }
            snapshot.tenantBalances.forEach { putIfAbsent(it.tenant.id, it.tenant) }
        }
        val propNameById = linkedMapOf<Long, String>().apply {
            properties.forEach { put(it.id, it.name) }
            snapshot.propertyPerformances.forEach { putIfAbsent(it.property.id, it.property.name) }
        }
        val unitNumById = linkedMapOf<Long, String>().apply {
            units.forEach { put(it.id, it.unitNumber) }
            snapshot.unitPerformances.forEach { putIfAbsent(it.unit.id, it.unit.unitNumber) }
        }

        val rows = mutableListOf<NormalizedExportLedgerRow>()

        snapshot.filteredPayments.forEach { p ->
            val effectiveAmt: Double?
            var statusAr: String
            var statusEn: String
            if (p.statusEnum == PaymentStatus.REVERSED) return@forEach
            if (p.statusEnum == PaymentStatus.PAID) {
                val reallocated = if (p.id > 0L) snapshot.reallocatedLegacyPaymentAmounts[p.id] ?: 0.0 else 0.0
                val remaining = (p.amount.coerceAtLeast(0.0) - reallocated).coerceAtLeast(0.0)
                effectiveAmt = if (remaining > 0.004) round(remaining * 100.0) / 100.0 else null
                statusAr = if (reallocated > 0.0) "مدفوع (المتبقي غير المخصص)" else p.statusEnum.arabicLabel
                statusEn = if (reallocated > 0.0) "Paid (Unallocated Rem.)" else "Paid"
            } else {
                val hasKey = p.id > 0L && snapshot.remainingUnpaidAmountByPaymentId.containsKey(p.id)
                val normalizedRem = if (p.id > 0L) snapshot.remainingUnpaidAmountByPaymentId[p.id] else p.amount.coerceAtLeast(0.0)
                effectiveAmt = if (p.id > 0L && !hasKey) null else (normalizedRem ?: p.amount.coerceAtLeast(0.0)).takeIf { it > 0.004 }
                statusAr = p.statusEnum.arabicLabel
                statusEn = when (p.statusEnum) {
                    PaymentStatus.PAID -> "Paid"
                    PaymentStatus.PENDING -> "Pending"
                    PaymentStatus.OVERDUE -> "Overdue"
                    PaymentStatus.REVERSED -> "Reversed"
                }
            }
            if (effectiveAmt == null) return@forEach

            val effectiveCategory = if (p.categoryEnum == PaymentCategory.ADVANCE &&
                !p.notes.contains("بنود مضافة:") &&
                !p.notes.contains("Added items:")
            ) {
                PaymentBondClassifier.detectUnambiguousFeeCategoryFromNotes(p.notes) ?: p.categoryEnum
            } else {
                p.categoryEnum
            }
            val seq = sequenceResolution.sequenceForPayment(p.id)
            val instCode = p.installmentCode.ifBlank { seq?.installmentCode().orEmpty() }
            rows += NormalizedExportLedgerRow(
                receiptNumber = p.receiptNumber,
                installmentCode = instCode,
                tenantName = p.tenantNameSnapshot.ifBlank { p.tenantId?.let { tenantById[it]?.fullName }.orEmpty() },
                propertyName = p.propertyNameSnapshot.ifBlank { p.propertyId?.let { propNameById[it] }.orEmpty() },
                unitNumber = p.unitNumberSnapshot.ifBlank { p.unitId?.let { unitNumById[it] }.orEmpty() },
                category = effectiveCategory,
                paymentMethod = p.methodEnum,
                issuedByName = p.issuedByName,
                dueDateMillis = p.dueDateMillis,
                paidDateMillis = p.paidDateMillis,
                statusAr = statusAr,
                statusEn = statusEn,
                amount = effectiveAmt,
                notes = p.notes,
                originalPayment = p
            )
        }

        snapshot.directAllocatedCollections.forEach { tx ->
            val amt = MoneyHalala.toDisplayDouble(tx.amountHalalas).coerceAtLeast(0.0)
            if (amt <= 0.004) return@forEach
            val cat = snapshot.collectionEffectiveCategoryById[tx.id] ?: PaymentCategory.RENT
            val seq = if (tx.id > 0L) sequenceResolution.sequenceForCollection(tx.id) else null
            val isFromAdvance = tx.legacyPaymentId != null &&
                snapshot.reallocatedLegacyPaymentAmounts.containsKey(tx.legacyPaymentId)
            val recNo = tx.receiptNumber.ifBlank { tx.internalReferenceCode.ifBlank { tx.transactionKey } }
            rows += NormalizedExportLedgerRow(
                receiptNumber = recNo,
                installmentCode = seq?.installmentCode().orEmpty(),
                tenantName = tx.tenantNameSnapshot.ifBlank { tx.tenantId?.let { tenantById[it]?.fullName }.orEmpty() },
                propertyName = tx.propertyNameSnapshot.ifBlank { tx.propertyId?.let { propNameById[it] }.orEmpty() },
                unitNumber = tx.unitNumberSnapshot.ifBlank { tx.unitId?.let { unitNumById[it] }.orEmpty() },
                category = cat,
                isAllocatedFromAdvance = isFromAdvance,
                isDirectCollection = true,
                paymentMethod = parseMethodSafe(tx.paymentMethod),
                issuedByName = "-",
                dueDateMillis = tx.collectedAtMillis,
                paidDateMillis = tx.collectedAtMillis,
                statusAr = if (isFromAdvance) "مدفوع (مُخصَّص من مقدم)" else "تحصيل مباشر",
                statusEn = if (isFromAdvance) "Paid (Allocated Adv.)" else "Direct Collection",
                amount = amt,
                notes = tx.notes
            )
        }

        snapshot.unallocatedCollections.forEach { tx ->
            val amt = MoneyHalala.toDisplayDouble(tx.amountHalalas).coerceAtLeast(0.0)
            if (amt <= 0.004) return@forEach
            val recNo = tx.receiptNumber.ifBlank { tx.internalReferenceCode.ifBlank { tx.transactionKey } }
            rows += NormalizedExportLedgerRow(
                receiptNumber = recNo,
                installmentCode = "",
                tenantName = tx.tenantNameSnapshot.ifBlank { tx.tenantId?.let { tenantById[it]?.fullName }.orEmpty() },
                propertyName = tx.propertyNameSnapshot.ifBlank { tx.propertyId?.let { propNameById[it] }.orEmpty() },
                unitNumber = tx.unitNumberSnapshot.ifBlank { tx.unitId?.let { unitNumById[it] }.orEmpty() },
                category = PaymentCategory.ADVANCE,
                isUnallocatedCollection = true,
                paymentMethod = parseMethodSafe(tx.paymentMethod),
                issuedByName = "-",
                dueDateMillis = tx.collectedAtMillis,
                paidDateMillis = tx.collectedAtMillis,
                statusAr = "تحصيل غير مخصص",
                statusEn = "Unallocated",
                amount = amt,
                notes = tx.notes
            )
        }

        return rows
    }

    private val addedItemsRegex = Regex(
        """^(?:بنود مضافة|Added items)\s*:\s*(.+)$"""
    )
    private val itemWithAmountRegex = Regex("""\+?\s*([^،,()]+?)\s*\(([0-9]+(?:[.,][0-9]+)?)\)""")

    internal data class RevenueSlice(
        val category: PaymentCategory,
        val amount: Double,
        val propertyId: Long?,
        val unitId: Long?,
        val tenantId: Long?,
        val paymentMethod: PaymentMethod,
        val timestampMillis: Long
    )

    internal data class CashFlowSummary(
        val operatingRevenueSlices: List<RevenueSlice>,
        val operatingRevenueCollected: Double,
        val rentCollected: Double,
        val nonRentCollected: Double,
        val brokerageFeesCollected: Double,
        val cancellationFeesCollected: Double,
        val otherFeesCollected: Double,
        val securityDepositsCollected: Double,
        val advanceCollected: Double,
        val unallocatedCollected: Double,
        val grossCashInflowTotal: Double,
        val effectivePaidVouchersCount: Int,
        val directConfirmedCollectedCount: Int,
        val fullyReallocatedPaidVouchersCount: Int,
        val reallocatedAmountsMap: Map<Long, Double>,
        val directAllocatedList: List<PaymentCollectionTransactionEntity>,
        val unallocatedList: List<PaymentCollectionTransactionEntity>,
        val collectionCategoryById: Map<Long, PaymentCategory>,
        val totalCashEventsCount: Int,
        val bucketCashByIndex: Map<Int, Double> = emptyMap(),
        val bucketRentByIndex: Map<Int, Double> = emptyMap(),
        val bucketNonRentByIndex: Map<Int, Double> = emptyMap(),
        val bucketPaidCountByIndex: Map<Int, Int> = emptyMap()
    )

    internal fun computeCashFlowSummary(
        paidPayments: List<PaymentEntity>,
        unlinkedCollections: List<PaymentCollectionTransactionEntity>,
        reallocatedHalalasByPaymentId: Map<Long, Long>,
        instById: Map<Long, ScheduledInstallmentEntity>,
        instByKey: Map<String, ScheduledInstallmentEntity>,
        bucketIndexResolver: ((Long) -> Int)? = null
    ): CashFlowSummary {
        val operatingRevenueSlices = mutableListOf<RevenueSlice>()
        var rentCollected = 0.0
        var nonRentCollected = 0.0
        var brokerageFeesCollected = 0.0
        var cancellationFeesCollected = 0.0
        var otherFeesCollected = 0.0
        var securityDepositsCollected = 0.0
        var advanceCollected = 0.0
        var unallocatedCollected = 0.0
        var directConfirmedCollectedCount = 0
        var effectivePaidVouchersCount = 0
        var fullyReallocatedPaidVouchersCount = 0
        var unallocatedCashEventsCount = 0
        val reallocatedAmountsMap = linkedMapOf<Long, Double>()
        val directAllocatedList = mutableListOf<PaymentCollectionTransactionEntity>()
        val unallocatedList = mutableListOf<PaymentCollectionTransactionEntity>()
        val collectionCategoryById = linkedMapOf<Long, PaymentCategory>()
        val bucketCashByIndex = mutableMapOf<Int, Double>()
        val bucketRentByIndex = mutableMapOf<Int, Double>()
        val bucketNonRentByIndex = mutableMapOf<Int, Double>()
        val bucketPaidCountByIndex = mutableMapOf<Int, Int>()

        fun recordBucketSlice(bIdx: Int, cat: PaymentCategory?, amt: Double) {
            if (bIdx < 0 || amt <= 0.0) return
            bucketCashByIndex[bIdx] = (bucketCashByIndex[bIdx] ?: 0.0) + amt
            if (cat != null && isRentObligationCategory(cat)) {
                bucketRentByIndex[bIdx] = (bucketRentByIndex[bIdx] ?: 0.0) + amt
            } else {
                bucketNonRentByIndex[bIdx] = (bucketNonRentByIndex[bIdx] ?: 0.0) + amt
            }
        }

        paidPayments.forEach { p ->
            if (p.statusEnum != PaymentStatus.PAID) return@forEach
            val ts = p.paidDateMillis ?: p.dueDateMillis
            val bIdx = bucketIndexResolver?.invoke(ts) ?: 0
            if (bucketIndexResolver != null && bIdx < 0) return@forEach

            val payHalalas = MoneyHalala.toHalalas(p.amount.coerceAtLeast(0.0))
            val reallocatedHalalas = if (p.id > 0L) {
                (reallocatedHalalasByPaymentId[p.id] ?: 0L).coerceIn(0L, payHalalas)
            } else {
                0L
            }
            if (reallocatedHalalas > 0L) {
                reallocatedAmountsMap[p.id] = MoneyHalala.toDisplayDouble(reallocatedHalalas)
            }
            val remainingHalalas = (payHalalas - reallocatedHalalas).coerceAtLeast(0L)
            if (remainingHalalas <= 0L) {
                fullyReallocatedPaidVouchersCount++
                return@forEach
            }
            effectivePaidVouchersCount++
            if (bucketIndexResolver != null && bIdx >= 0) {
                bucketPaidCountByIndex[bIdx] = (bucketPaidCountByIndex[bIdx] ?: 0) + 1
            }
            val remainingAmt = MoneyHalala.toDisplayDouble(remainingHalalas)
            val slices = splitPaidPaymentIntoCategorySlices(p.copy(amount = remainingAmt), instById)
            slices.forEach { (cat, sliceAmt) ->
                if (isRentObligationCategory(cat)) {
                    rentCollected += sliceAmt
                } else {
                    nonRentCollected += sliceAmt
                }
                if (isOperatingRevenueCategory(cat)) {
                    operatingRevenueSlices += RevenueSlice(
                        category = cat,
                        amount = sliceAmt,
                        propertyId = p.propertyId,
                        unitId = p.unitId,
                        tenantId = p.tenantId,
                        paymentMethod = p.methodEnum,
                        timestampMillis = ts
                    )
                }
                when (cat) {
                    PaymentCategory.BROKERAGE_FEE -> brokerageFeesCollected += sliceAmt
                    PaymentCategory.CANCELLATION_FEE -> cancellationFeesCollected += sliceAmt
                    PaymentCategory.OTHER_FEE -> otherFeesCollected += sliceAmt
                    PaymentCategory.SECURITY_DEPOSIT -> securityDepositsCollected += sliceAmt
                    PaymentCategory.ADVANCE -> advanceCollected += sliceAmt
                    else -> Unit
                }
                if (bucketIndexResolver != null && bIdx >= 0) {
                    recordBucketSlice(bIdx, cat, sliceAmt)
                }
            }
        }

        unlinkedCollections.forEach { tx ->
            if (tx.allocationStatus == CollectionAllocationStatus.REVERSED.name) return@forEach
            val amt = MoneyHalala.toDisplayDouble(tx.amountHalalas).coerceAtLeast(0.0)
            if (amt <= 0.0) return@forEach
            val bIdx = bucketIndexResolver?.invoke(tx.collectedAtMillis) ?: 0
            if (bucketIndexResolver != null && bIdx < 0) return@forEach

            val linkedInst = tx.installmentId?.let { instById[it] } ?: tx.installmentKey?.let { instByKey[it] }
            val isConfirmedAllocated = tx.allocationStatus == CollectionAllocationStatus.ALLOCATED.name &&
                (linkedInst == null ||
                    (linkedInst.status != InstallmentStatus.CANCELLED.name &&
                        linkedInst.approvalState != InstallmentApprovalState.PENDING_REVIEW.name))

            if (!isConfirmedAllocated) {
                unallocatedCollected += amt
                unallocatedList += tx
                nonRentCollected += amt
                unallocatedCashEventsCount++
                if (tx.id > 0L) {
                    collectionCategoryById[tx.id] = PaymentCategory.ADVANCE
                }
                if (bucketIndexResolver != null && bIdx >= 0) {
                    bucketPaidCountByIndex[bIdx] = (bucketPaidCountByIndex[bIdx] ?: 0) + 1
                    recordBucketSlice(bIdx, null, amt)
                }
            } else {
                directConfirmedCollectedCount++
                directAllocatedList += tx
                if (bucketIndexResolver != null && bIdx >= 0) {
                    bucketPaidCountByIndex[bIdx] = (bucketPaidCountByIndex[bIdx] ?: 0) + 1
                }
                val cat = linkedInst?.category
                    ?.let { c -> PaymentCategory.entries.find { it.name == c } }
                    ?: PaymentCategory.RENT
                if (tx.id > 0L) {
                    collectionCategoryById[tx.id] = cat
                }
                if (isRentObligationCategory(cat)) {
                    rentCollected += amt
                } else {
                    nonRentCollected += amt
                }
                val resolvedPropId = tx.propertyId ?: linkedInst?.propertyId
                val resolvedUnitId = tx.unitId ?: linkedInst?.unitId
                val resolvedTenantId = tx.tenantId ?: linkedInst?.tenantId
                if (isOperatingRevenueCategory(cat)) {
                    operatingRevenueSlices += RevenueSlice(
                        category = cat,
                        amount = amt,
                        propertyId = resolvedPropId,
                        unitId = resolvedUnitId,
                        tenantId = resolvedTenantId,
                        paymentMethod = parseMethodSafe(tx.paymentMethod),
                        timestampMillis = tx.collectedAtMillis
                    )
                }
                when (cat) {
                    PaymentCategory.BROKERAGE_FEE -> brokerageFeesCollected += amt
                    PaymentCategory.CANCELLATION_FEE -> cancellationFeesCollected += amt
                    PaymentCategory.OTHER_FEE -> otherFeesCollected += amt
                    PaymentCategory.SECURITY_DEPOSIT -> securityDepositsCollected += amt
                    PaymentCategory.ADVANCE -> advanceCollected += amt
                    else -> Unit
                }
                if (bucketIndexResolver != null && bIdx >= 0) {
                    recordBucketSlice(bIdx, cat, amt)
                }
            }
        }

        val operatingRevenueCollected = operatingRevenueSlices.sumOf { it.amount }
        val grossCashInflowTotal = operatingRevenueCollected +
            securityDepositsCollected +
            advanceCollected +
            unallocatedCollected

        return CashFlowSummary(
            operatingRevenueSlices = operatingRevenueSlices,
            operatingRevenueCollected = operatingRevenueCollected,
            rentCollected = rentCollected,
            nonRentCollected = nonRentCollected,
            brokerageFeesCollected = brokerageFeesCollected,
            cancellationFeesCollected = cancellationFeesCollected,
            otherFeesCollected = otherFeesCollected,
            securityDepositsCollected = securityDepositsCollected,
            advanceCollected = advanceCollected,
            unallocatedCollected = unallocatedCollected,
            grossCashInflowTotal = grossCashInflowTotal,
            effectivePaidVouchersCount = effectivePaidVouchersCount,
            directConfirmedCollectedCount = directConfirmedCollectedCount,
            fullyReallocatedPaidVouchersCount = fullyReallocatedPaidVouchersCount,
            reallocatedAmountsMap = reallocatedAmountsMap,
            directAllocatedList = directAllocatedList,
            unallocatedList = unallocatedList,
            collectionCategoryById = collectionCategoryById,
            totalCashEventsCount = effectivePaidVouchersCount + directConfirmedCollectedCount + unallocatedCashEventsCount,
            bucketCashByIndex = bucketCashByIndex,
            bucketRentByIndex = bucketRentByIndex,
            bucketNonRentByIndex = bucketNonRentByIndex,
            bucketPaidCountByIndex = bucketPaidCountByIndex
        )
    }

    private data class NormalizedUnpaidPayment(
        val payment: PaymentEntity,
        val effectiveAmount: Double,
        val effectiveCategory: PaymentCategory,
        val isOverdue: Boolean
    )

    internal fun isOperatingRevenueCategory(category: PaymentCategory): Boolean = when (category) {
        PaymentCategory.RENT,
        PaymentCategory.DEBT,
        PaymentCategory.BROKERAGE_FEE,
        PaymentCategory.CANCELLATION_FEE,
        PaymentCategory.OTHER_FEE -> true
        PaymentCategory.SECURITY_DEPOSIT,
        PaymentCategory.ADVANCE -> false
    }

    internal fun isRentObligationCategory(category: PaymentCategory): Boolean =
        category == PaymentCategory.RENT || category == PaymentCategory.DEBT

    private fun classifyExtraItemTitle(title: String): PaymentCategory {
        val lower = title.lowercase(Locale.ROOT)
        return when {
            listOf("سعي", "عمولة", "وساطة", "سمسرة", "دلالة", "brokerage", "commission")
                .any { lower.contains(it) } -> PaymentCategory.BROKERAGE_FEE
            listOf("تأمين", "تامين", "deposit").any { lower.contains(it) } -> PaymentCategory.SECURITY_DEPOSIT
            listOf("إلغاء", "الغاء", "فسخ", "جزائي", "cancellation", "termination", "penalty")
                .any { lower.contains(it) } -> PaymentCategory.CANCELLATION_FEE
            listOf("عربون", "مقدم", "earnest", "advance").any { lower.contains(it) } -> PaymentCategory.ADVANCE
            else -> PaymentCategory.OTHER_FEE
        }
    }

    private fun extractAddedItemLines(rawNotes: String): List<Pair<PaymentCategory, Double>> {
        if (rawNotes.isBlank()) return emptyList()
        if (!rawNotes.contains("بنود مضافة:") && !rawNotes.contains("Added items:")) return emptyList()
        val parsed = mutableListOf<Pair<PaymentCategory, Double>>()
        rawNotes.lines().forEach { line ->
            val trimmed = line.trim()
            val match = addedItemsRegex.matchEntire(trimmed) ?: return@forEach
            val payload = match.groupValues[1]
            itemWithAmountRegex.findAll(payload).forEach { m ->
                val title = m.groupValues[1].trim()
                val amt = m.groupValues[2].trim().replace(",", "").toDoubleOrNull()
                if (title.isNotBlank() && amt != null && amt > 0.0) {
                    parsed += classifyExtraItemTitle(title) to amt
                }
            }
        }
        return parsed
    }

    internal fun resolveBaseCategoryForPayment(
        payment: PaymentEntity,
        instById: Map<Long, ScheduledInstallmentEntity>
    ): PaymentCategory {
        val rawCat = payment.categoryEnum
        if (rawCat == PaymentCategory.ADVANCE) {
            if (!payment.notes.contains("بنود مضافة:") && !payment.notes.contains("Added items:")) {
                return PaymentBondClassifier.detectUnambiguousFeeCategoryFromNotes(payment.notes)
                    ?: PaymentCategory.ADVANCE
            }
            return PaymentCategory.ADVANCE
        }
        if (rawCat != PaymentCategory.DEBT && rawCat != PaymentCategory.OTHER_FEE) return rawCat
        val linkedInstCat = payment.installmentId?.let { instById[it]?.category }
            ?.let { catName -> PaymentCategory.entries.find { it.name == catName } }
        return linkedInstCat ?: rawCat
    }

    internal fun splitPaidPaymentIntoCategorySlices(
        payment: PaymentEntity,
        instById: Map<Long, ScheduledInstallmentEntity>
    ): List<Pair<PaymentCategory, Double>> {
        val amt = payment.amount.coerceAtLeast(0.0)
        if (amt <= 0.0) return emptyList()
        val baseCat = resolveBaseCategoryForPayment(payment, instById)
        val extras = extractAddedItemLines(payment.notes)
        if (extras.isEmpty()) return listOf(baseCat to amt)

        val extrasSum = extras.sumOf { it.second }
        if (extrasSum <= 0.0) return listOf(baseCat to amt)

        return if (extrasSum <= amt + 0.005) {
            val remainder = round((amt - extrasSum).coerceAtLeast(0.0) * 100.0) / 100.0
            buildList {
                if (remainder > 0.0) add(baseCat to remainder)
                extras.forEach { (cat, eAmt) -> add(cat to eAmt) }
            }
        } else {
            val scale = amt / extrasSum
            extras.map { (cat, eAmt) -> cat to (round(eAmt * scale * 100.0) / 100.0) }
        }
    }

    private fun deduplicatePayments(payments: List<PaymentEntity>): List<PaymentEntity> {
        if (payments.size <= 1) return payments
        val seen = LinkedHashMap<String, PaymentEntity>(payments.size)
        payments.forEach { p ->
            val key = if (p.id > 0L) {
                "id:${p.id}"
            } else {
                "syn:${p.receiptNumber.trim()}|${p.tenantId}|${p.unitId}|${p.installmentId}|${p.category}|${p.status}|${p.amount}|${p.dueDateMillis}|${p.paidDateMillis}"
            }
            seen.putIfAbsent(key, p)
        }
        return seen.values.toList()
    }

    private fun deduplicateCollections(
        collections: List<PaymentCollectionTransactionEntity>
    ): List<PaymentCollectionTransactionEntity> {
        if (collections.isEmpty()) return emptyList()
        val seen = LinkedHashMap<String, PaymentCollectionTransactionEntity>(collections.size)
        collections.forEach { tx ->
            if (tx.amountHalalas <= 0L) return@forEach
            if (tx.allocationStatus == "REVERSED") return@forEach
            val key = if (tx.id > 0L) {
                "id:${tx.id}"
            } else {
                "tx:${tx.transactionKey.trim()}|${tx.installmentId}|${tx.collectedAtMillis}|${tx.amountHalalas}"
            }
            seen.putIfAbsent(key, tx)
        }
        return seen.values.toList()
    }

    internal fun extractLinkedPaymentIdFromKey(transactionKey: String): Long? {
        val trimmed = transactionKey.trim()
        val unwrapped = if (trimmed.startsWith("CARRY:") || trimmed.startsWith("REM:")) {
            trimmed.substringAfter(':').substringBefore(':')
        } else {
            trimmed
        }
        return when {
            unwrapped.startsWith("LEGACY_TX_") -> unwrapped.removePrefix("LEGACY_TX_").toLongOrNull()
            unwrapped.startsWith("UNIFIED_TX_") -> {
                unwrapped.removePrefix("UNIFIED_TX_").substringBefore('_').toLongOrNull()
            }
            else -> null
        }
    }

    private fun parseMethodSafe(name: String): PaymentMethod =
        PaymentMethod.entries.find { it.name == name } ?: PaymentMethod.CASH

    internal data class CollectionReconciliationIndex(
        val effectiveUnlinkedCollections: List<PaymentCollectionTransactionEntity>,
        val reallocatedLegacyHalalasByPaymentId: Map<Long, Long>
    )

    internal fun buildCollectionReconciliationIndex(
        dedupPaymentsAll: List<PaymentEntity>,
        dedupCollectionsAll: List<PaymentCollectionTransactionEntity>,
        instById: Map<Long, ScheduledInstallmentEntity>,
        instByKey: Map<String, ScheduledInstallmentEntity>
    ): CollectionReconciliationIndex {
        val paidPaymentsById = dedupPaymentsAll
            .asSequence()
            .filter { it.statusEnum == PaymentStatus.PAID && it.id > 0L }
            .associateBy { it.id }

        val effectiveUnlinked = mutableListOf<PaymentCollectionTransactionEntity>()
        val reallocatedByPaymentId = mutableMapOf<Long, Long>()

        dedupCollectionsAll.forEach { tx ->
            if (tx.amountHalalas <= 0L || tx.allocationStatus == "REVERSED") return@forEach
            val linkedPaidPaymentId = tx.legacyPaymentId ?: extractLinkedPaymentIdFromKey(tx.transactionKey)
            val linkedPaidPayment = linkedPaidPaymentId?.let { paidPaymentsById[it] }

            if (linkedPaidPayment == null) {
                effectiveUnlinked += tx
                return@forEach
            }

            val linkedInst = tx.installmentId?.let { instById[it] } ?: tx.installmentKey?.let { instByKey[it] }
            val isConfirmedActiveAlloc = tx.allocationStatus == CollectionAllocationStatus.ALLOCATED.name &&
                linkedInst != null &&
                linkedInst.status != InstallmentStatus.CANCELLED.name &&
                linkedInst.approvalState != InstallmentApprovalState.PENDING_REVIEW.name

            if (!isConfirmedActiveAlloc || linkedInst == null) {
                val isUnallocatedStatus =
                    tx.allocationStatus == CollectionAllocationStatus.UNALLOCATED_REVIEW.name ||
                        tx.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL.name
                if (isUnallocatedStatus) {
                    val baseCategory = resolveBaseCategoryForPayment(linkedPaidPayment, instById)
                    val isDedicatedNonInstallmentReceiptMirror =
                        baseCategory == PaymentCategory.ADVANCE ||
                            baseCategory == PaymentCategory.SECURITY_DEPOSIT ||
                            baseCategory == PaymentCategory.BROKERAGE_FEE ||
                            baseCategory == PaymentCategory.CANCELLATION_FEE ||
                            baseCategory == PaymentCategory.OTHER_FEE
                    if (!isDedicatedNonInstallmentReceiptMirror) {
                        effectiveUnlinked += tx
                        val prev = reallocatedByPaymentId[linkedPaidPayment.id] ?: 0L
                        reallocatedByPaymentId[linkedPaidPayment.id] = prev + tx.amountHalalas
                    }
                }
                return@forEach
            }

            val targetCategory = PaymentCategory.entries.find { it.name == linkedInst.category }
            val basePaymentCategory = resolveBaseCategoryForPayment(linkedPaidPayment, instById)
            val isHistoricalReallocatedToConfirmedInst =
                (linkedPaidPayment.categoryEnum == PaymentCategory.ADVANCE && targetCategory != PaymentCategory.ADVANCE) ||
                    (linkedPaidPayment.installmentId == null &&
                        linkedInst.legacyPaymentId != linkedPaidPayment.id &&
                        basePaymentCategory != targetCategory) ||
                    (linkedPaidPayment.installmentId == null &&
                        linkedInst.legacyPaymentId != linkedPaidPayment.id &&
                        tx.allocatedAtMillis != null &&
                        tx.allocatedAtMillis != tx.collectedAtMillis &&
                        !linkedPaidPayment.notes.contains("بنود مضافة:") &&
                        !linkedPaidPayment.notes.contains("Added items:"))

            if (isHistoricalReallocatedToConfirmedInst) {
                effectiveUnlinked += tx
                val prev = reallocatedByPaymentId[linkedPaidPayment.id] ?: 0L
                reallocatedByPaymentId[linkedPaidPayment.id] = prev + tx.amountHalalas
            }
        }

        return CollectionReconciliationIndex(
            effectiveUnlinkedCollections = effectiveUnlinked,
            reallocatedLegacyHalalasByPaymentId = reallocatedByPaymentId
        )
    }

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
        filter: ReportPeriodFilter = ReportPeriodFilter(),
        precomputedBalanceResolution: BalanceResolutionResult? = null
    ): ReportsAnalyticsSnapshot {
        val now = System.currentTimeMillis()
        val range = filter.resolveRangeMillis(now)

        val dedupPaymentsAll = deduplicatePayments(payments)
        val dedupCollectionsAll = deduplicateCollections(paymentCollections)
        val distinctInstallments = scheduledInstallments.distinctBy {
            it.installmentKey.ifBlank { "id:${it.id}" }
        }
        val instById = distinctInstallments.associateBy { it.id }
        val instByKey = distinctInstallments.associateBy { it.installmentKey }
        val legacyPaymentIdToInst = HashMap<Long, ScheduledInstallmentEntity>(distinctInstallments.size)
        for (inst in distinctInstallments) {
            val legacyId = inst.legacyPaymentId ?: continue
            legacyPaymentIdToInst.putIfAbsent(legacyId, inst)
        }

        val balanceResolution = precomputedBalanceResolution ?: PaymentClaimBalanceResolver.resolve(
            installments = distinctInstallments,
            payments = dedupPaymentsAll,
            transactions = dedupCollectionsAll,
            legalActions = legalActions
        )

        val collectionIndex = buildCollectionReconciliationIndex(
            dedupPaymentsAll = dedupPaymentsAll,
            dedupCollectionsAll = dedupCollectionsAll,
            instById = instById,
            instByKey = instByKey
        )
        val unlinkedCollectionsAll = collectionIndex.effectiveUnlinkedCollections
        val reallocatedHalalasByPaymentId = collectionIndex.reallocatedLegacyHalalasByPaymentId

        val filteredPayments = dedupPaymentsAll.filter { p ->
            val refMillis = p.paidDateMillis ?: p.dueDateMillis
            filter.contains(refMillis, range)
        }
        val filteredExpenses = expenses.filter { e ->
            filter.contains(e.dateMillis, range)
        }
        val filteredLegalActions = legalActions.filter { la ->
            filter.contains(la.actionDateMillis, range)
        }
        val filteredUnlinkedCollections = unlinkedCollectionsAll.filter { tx ->
            filter.contains(tx.collectedAtMillis, range)
        }

        val todayRiyadh = RiyadhDate.fromEpochMillis(now)
        fun PaymentEntity.isEffectivelyOverdue(): Boolean =
            statusEnum == PaymentStatus.OVERDUE ||
                (isUnpaidOpen && RiyadhDate.fromEpochMillis(dueDateMillis) < todayRiyadh)

        val paidPayments = filteredPayments.filter { it.statusEnum == PaymentStatus.PAID }

        val cashFlow = computeCashFlowSummary(
            paidPayments = paidPayments,
            unlinkedCollections = filteredUnlinkedCollections,
            reallocatedHalalasByPaymentId = reallocatedHalalasByPaymentId,
            instById = instById,
            instByKey = instByKey
        )
        val operatingRevenueSlices = cashFlow.operatingRevenueSlices
        val securityDepositsCollected = cashFlow.securityDepositsCollected
        val advanceCollected = cashFlow.advanceCollected
        val unallocatedCollected = cashFlow.unallocatedCollected
        val directConfirmedCollectedCount = cashFlow.directConfirmedCollectedCount
        val effectivePaidPaymentVouchersCount = cashFlow.effectivePaidVouchersCount
        val fullyReallocatedPaidVouchersCount = cashFlow.fullyReallocatedPaidVouchersCount
        val reallocatedAmountsMap = cashFlow.reallocatedAmountsMap
        val directAllocatedList = cashFlow.directAllocatedList
        val unallocatedList = cashFlow.unallocatedList
        val collectionCategoryById = cashFlow.collectionCategoryById

        // Unified open receivables: sourced directly from PaymentClaimBalanceResolver to show exact remaining balances
        // after partial collections & FIFO carryovers while suppressing PAID, CANCELLED, PENDING_REVIEW, and conflict duplicates.
        val unpaidPaymentsNormalized = balanceResolution.claimBalances.mapNotNull { cb ->
            val p = cb.payment
            val refMillis = p.paidDateMillis ?: p.dueDateMillis
            if (!filter.contains(refMillis, range)) return@mapNotNull null
            if (!p.isUnpaidOpen || p.statusEnum == PaymentStatus.REVERSED) return@mapNotNull null
            if (!cb.isCanonical || cb.isDisplayOnlyConflict) return@mapNotNull null
            if (cb.obligationGroup == ClaimObligationGroup.REVERSED_OR_CANCELLED) return@mapNotNull null
            val linkedInst = cb.linkedInstallmentId?.let { instById[it] }
                ?: legacyPaymentIdToInst[p.id]
            if (linkedInst != null && (linkedInst.status == InstallmentStatus.CANCELLED.name ||
                    linkedInst.approvalState == InstallmentApprovalState.PENDING_REVIEW.name)
            ) {
                return@mapNotNull null
            }
            val remainingHalalas = cb.effectiveRemainingHalalas
            if (remainingHalalas <= 0L) return@mapNotNull null
            val remainingAmt = MoneyHalala.toDisplayDouble(remainingHalalas)
            if (remainingAmt <= 0.004) return@mapNotNull null
            NormalizedUnpaidPayment(
                payment = p,
                effectiveAmount = round(remainingAmt * 100.0) / 100.0,
                effectiveCategory = resolveBaseCategoryForPayment(p, instById),
                isOverdue = p.isEffectivelyOverdue()
            )
        }

        val operatingUnpaid = unpaidPaymentsNormalized.filter { isOperatingRevenueCategory(it.effectiveCategory) }
        val securityDepositPending = unpaidPaymentsNormalized
            .filter { it.effectiveCategory == PaymentCategory.SECURITY_DEPOSIT }
            .sumOf { it.effectiveAmount }
        val advancePending = unpaidPaymentsNormalized
            .filter { it.effectiveCategory == PaymentCategory.ADVANCE }
            .sumOf { it.effectiveAmount }

        val overdueUnpaid = operatingUnpaid.filter { it.isOverdue }
        val pendingUnpaid = operatingUnpaid.filter { !it.isOverdue }

        val collectedTotal = cashFlow.operatingRevenueCollected
        val rentCollectedTotal = cashFlow.rentCollected
        val brokerageTotal = cashFlow.brokerageFeesCollected
        val cancellationTotal = cashFlow.cancellationFeesCollected
        val otherFeesCollectedTotal = cashFlow.otherFeesCollected

        val pendingTotal = pendingUnpaid.sumOf { it.effectiveAmount }
        val overdueTotal = overdueUnpaid.sumOf { it.effectiveAmount }
        val expectedTotal = pendingTotal + overdueTotal

        val rentPendingTotal = pendingUnpaid
            .filter { isRentObligationCategory(it.effectiveCategory) }
            .sumOf { it.effectiveAmount }
        val rentOverdueTotal = overdueUnpaid
            .filter { isRentObligationCategory(it.effectiveCategory) }
            .sumOf { it.effectiveAmount }
        val rentExpectedTotal = rentPendingTotal + rentOverdueTotal

        val debtTotal = operatingUnpaid
            .filter { it.payment.categoryEnum == PaymentCategory.DEBT }
            .sumOf { it.effectiveAmount }
        val feesPendingOrOverdueTotal = operatingUnpaid
            .filter {
                it.effectiveCategory == PaymentCategory.BROKERAGE_FEE ||
                    it.effectiveCategory == PaymentCategory.CANCELLATION_FEE ||
                    it.effectiveCategory == PaymentCategory.OTHER_FEE
            }
            .sumOf { it.effectiveAmount }

        val pendingReviewExpectedTotal = distinctInstallments
            .filter { inst ->
                inst.status != InstallmentStatus.CANCELLED.name &&
                    inst.approvalState == InstallmentApprovalState.PENDING_REVIEW.name &&
                    filter.contains(inst.dueDateMillis, range)
            }
            .sumOf { it.expectedHalalas } / 100.0

        val grossCashInflowTotal = cashFlow.grossCashInflowTotal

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

        val paidVouchersCount = effectivePaidPaymentVouchersCount + directConfirmedCollectedCount
        val totalVouchersCount = (filteredPayments.size - fullyReallocatedPaidVouchersCount).coerceAtLeast(0) + directConfirmedCollectedCount
        val remainingUnpaidMap = linkedMapOf<Long, Double>()
        unpaidPaymentsNormalized.forEach { n ->
            if (n.payment.id > 0L) {
                remainingUnpaidMap[n.payment.id] = n.effectiveAmount
            }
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
            rentCollectedTotal = rentCollectedTotal,
            rentPendingTotal = rentPendingTotal,
            rentOverdueTotal = rentOverdueTotal,
            rentExpectedTotal = rentExpectedTotal,
            otherFeesCollectedTotal = otherFeesCollectedTotal,
            securityDepositsCollectedTotal = securityDepositsCollected,
            securityDepositsPendingTotal = securityDepositPending,
            advanceCollectedTotal = advanceCollected,
            advancePendingTotal = advancePending,
            feesPendingOrOverdueTotal = feesPendingOrOverdueTotal,
            unallocatedCollectedTotal = unallocatedCollected,
            pendingReviewExpectedTotal = pendingReviewExpectedTotal,
            grossCashInflowTotal = grossCashInflowTotal,
            collectionRate = collectionRate,
            netMarginRatio = netMarginRatio,
            averageUnitRent = avgRent,
            occupancyRate = occupancyRate,
            paidPaymentsCount = paidVouchersCount,
            paymentsCount = totalVouchersCount,
            totalProperties = properties.size,
            totalUnitsCount = units.size,
            occupiedUnitsCount = occupiedUnits,
            vacantUnitsCount = vacantUnits,
            maintenanceUnitsCount = maintenanceUnits,
            notEligibleUnits = notEligibleUnits,
            activeContractsCount = activeTenants.size,
            expiringSoonContractsCount = expiringSoonContracts,
            eligibleUnallocatedCreditTotal = MoneyHalala.toDisplayDouble(
                balanceResolution.portfolioSummary.eligibleUnallocatedCreditHalalas
            ),
            manualReviewUnallocatedCreditTotal = MoneyHalala.toDisplayDouble(
                balanceResolution.portfolioSummary.manualReviewUnallocatedCreditHalalas
            )
        )

        val propertyPerformances = properties.map { prop ->
            val propUnits = units.filter { it.propertyId == prop.id }
            val propOccupied = propUnits.count { it.statusEnum == UnitStatus.OCCUPIED }
            val propVacant = propUnits.count { it.statusEnum == UnitStatus.VACANT }
            val propLeasable = propUnits.count { it.statusEnum != UnitStatus.NOT_ELIGIBLE }
            val occRate = if (propLeasable > 0) (propOccupied.toDouble() / propLeasable.toDouble()).coerceIn(0.0, 1.0) else 0.0

            val propCollected = operatingRevenueSlices.filter { it.propertyId == prop.id }.sumOf { it.amount }
            val propOverdue = overdueUnpaid.filter { it.payment.propertyId == prop.id }.sumOf { it.effectiveAmount }
            val propPending = pendingUnpaid.filter { it.payment.propertyId == prop.id }.sumOf { it.effectiveAmount }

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
            val uCollected = operatingRevenueSlices.filter { it.unitId == unit.id }.sumOf { it.amount }
            val uUnpaid = operatingUnpaid.filter { it.payment.unitId == unit.id }.sumOf { it.effectiveAmount }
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
        val propertyUnallocatedCollected = if (abs(rawUnallocated) < 0.01) 0.0 else rawUnallocated
        val reconciliation = ReconciliationAudit(
            isReconciled = abs((collectedTotal - paidExpenses) - netProfit) < 0.01 && abs(propertyUnallocatedCollected) < 0.01,
            kpiCollected = collectedTotal,
            kpiPaidExpenses = paidExpenses,
            kpiNetProfit = netProfit,
            unallocatedCollected = propertyUnallocatedCollected
        )

        val monthlySeries = buildMonthlySeries(operatingRevenueSlices, operatingUnpaid, filteredExpenses, now)
        val annualSeries = buildAnnualSeries(operatingRevenueSlices, operatingUnpaid, filteredExpenses)

        val methodDenominator = collectedTotal.takeIf { it > 0.0 } ?: 1.0
        val paymentMethodBreakdown = operatingRevenueSlices.groupBy { it.paymentMethod }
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

        val agingBuckets = buildAgingBuckets(operatingUnpaid, now)

        val instBySchedule = distinctInstallments.groupBy { it.scheduleId }
        val installmentPlans = paymentSchedules.map { schedule ->
            val list = instBySchedule[schedule.id].orEmpty().filter {
                it.status != InstallmentStatus.CANCELLED.name &&
                    it.approvalState != InstallmentApprovalState.PENDING_REVIEW.name
            }
            val resolvedBalancesForPlan = list.map { inst ->
                val ib = if (inst.id > 0L) balanceResolution.installmentBalanceFor(inst.id) else null
                val expectedH = ib?.expectedHalalas ?: inst.expectedHalalas
                val collectedH = ib?.effectiveCollectedHalalas ?: inst.collectedHalalas
                val remainingH = ib?.remainingHalalas ?: (expectedH - collectedH).coerceAtLeast(0L)
                val status = InstallmentStatusAutoUpdater.resolveStatus(
                    inst.toDomain().copy(expectedHalalas = expectedH, collectedHalalas = collectedH),
                    todayRiyadh
                )
                Triple(status, expectedH to collectedH, remainingH)
            }
            val paidCount = resolvedBalancesForPlan.count { it.first == InstallmentStatus.PAID }
            val partialCount = resolvedBalancesForPlan.count { it.first == InstallmentStatus.PARTIALLY_PAID }
            val overdueCount = resolvedBalancesForPlan.count { it.first == InstallmentStatus.OVERDUE }
            val scheduledOrDueCount = resolvedBalancesForPlan.count {
                it.first == InstallmentStatus.SCHEDULED || it.first == InstallmentStatus.DUE
            }
            val expected = resolvedBalancesForPlan.sumOf { it.second.first } / 100.0
            val collected = resolvedBalancesForPlan.sumOf { it.second.second } / 100.0
            val remaining = resolvedBalancesForPlan.sumOf { it.third } / 100.0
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
            val tSlices = operatingRevenueSlices.filter { it.tenantId == tenant.id }
            val tUnpaidList = operatingUnpaid.filter { it.payment.tenantId == tenant.id }
            val tInst = distinctInstallments.filter {
                it.tenantId == tenant.id &&
                    it.status != InstallmentStatus.CANCELLED.name &&
                    it.approvalState != InstallmentApprovalState.PENDING_REVIEW.name
            }
            if (tSlices.isEmpty() && tUnpaidList.isEmpty() && tInst.isEmpty() && !tenant.isActive) return@mapNotNull null
            val tCollected = tSlices.sumOf { it.amount }
            val tOverdue = tUnpaidList.filter { it.isOverdue }.sumOf { it.effectiveAmount }
            val tPending = tUnpaidList.filter { !it.isOverdue }.sumOf { it.effectiveAmount }
            val tUnpaid = tPending + tOverdue
            val paidInstCount = tInst.count { inst ->
                val ib = if (inst.id > 0L) balanceResolution.installmentBalanceFor(inst.id) else null
                val expectedH = ib?.expectedHalalas ?: inst.expectedHalalas
                val collectedH = ib?.effectiveCollectedHalalas ?: inst.collectedHalalas
                InstallmentStatusAutoUpdater.resolveStatus(
                    inst.toDomain().copy(expectedHalalas = expectedH, collectedHalalas = collectedH),
                    todayRiyadh
                ) == InstallmentStatus.PAID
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
            filteredLegalActions = filteredLegalActions,
            directAllocatedCollections = directAllocatedList,
            unallocatedCollections = unallocatedList,
            reallocatedLegacyPaymentAmounts = reallocatedAmountsMap,
            remainingUnpaidAmountByPaymentId = remainingUnpaidMap,
            collectionEffectiveCategoryById = collectionCategoryById
        )
    }

    private fun buildMonthlySeries(
        revenueSlices: List<RevenueSlice>,
        unpaidList: List<NormalizedUnpaidPayment>,
        expenses: List<ExpenseEntity>,
        nowMillis: Long
    ): List<MonthlyCashflowPoint> {
        val localTz = TimeZone.getDefault()
        val monthFmt = SimpleDateFormat("MMM", Locale.ENGLISH).apply {
            timeZone = localTz
        }
        val cal = Calendar.getInstance(localTz)

        val monthKeys = linkedSetOf<Pair<Int, Int>>()
        cal.timeInMillis = nowMillis
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, -5)
        repeat(6) {
            monthKeys.add(cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1))
            cal.add(Calendar.MONTH, 1)
        }
        revenueSlices.forEach { s ->
            cal.timeInMillis = s.timestampMillis
            monthKeys.add(cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1))
        }
        unpaidList.forEach { u ->
            cal.timeInMillis = u.payment.dueDateMillis
            monthKeys.add(cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1))
        }
        expenses.forEach { e ->
            cal.timeInMillis = e.dateMillis
            monthKeys.add(cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1))
        }

        val sortedKeys = monthKeys.sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        return sortedKeys.map { (year, monthOneBased) ->
            val startCal = Calendar.getInstance(localTz).apply {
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

            val mSlices = revenueSlices.filter { it.timestampMillis in start..end }
            val mUnpaid = unpaidList.filter { it.payment.dueDateMillis in start..end }
            val mExpenses = expenses.filter { it.dateMillis in start..end }

            val collected = mSlices.sumOf { it.amount }
            val pendingAndOverdue = mUnpaid.sumOf { it.effectiveAmount }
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
                receiptsCount = mSlices.size + mUnpaid.size,
                expensesCount = mExpenses.size
            )
        }
    }

    private fun buildAnnualSeries(
        revenueSlices: List<RevenueSlice>,
        unpaidList: List<NormalizedUnpaidPayment>,
        expenses: List<ExpenseEntity>
    ): List<AnnualCashflowPoint> {
        val cal = Calendar.getInstance(TimeZone.getDefault())
        val years = sortedSetOf<Int>()
        revenueSlices.forEach { s ->
            cal.timeInMillis = s.timestampMillis
            years.add(cal.get(Calendar.YEAR))
        }
        unpaidList.forEach { u ->
            cal.timeInMillis = u.payment.dueDateMillis
            years.add(cal.get(Calendar.YEAR))
        }
        expenses.forEach { e ->
            cal.timeInMillis = e.dateMillis
            years.add(cal.get(Calendar.YEAR))
        }
        return years.map { year ->
            val ySlices = revenueSlices.filter { s ->
                cal.timeInMillis = s.timestampMillis
                cal.get(Calendar.YEAR) == year
            }
            val yUnpaid = unpaidList.filter { u ->
                cal.timeInMillis = u.payment.dueDateMillis
                cal.get(Calendar.YEAR) == year
            }
            val yExpenses = expenses.filter { e ->
                cal.timeInMillis = e.dateMillis
                cal.get(Calendar.YEAR) == year
            }
            val collected = ySlices.sumOf { it.amount }
            val pendingAndOverdue = yUnpaid.sumOf { it.effectiveAmount }
            val expTotal = yExpenses.sumOf { it.amount }
            val expPaid = yExpenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
            AnnualCashflowPoint(
                year = year,
                receiptsCount = ySlices.size + yUnpaid.size,
                expensesCount = yExpenses.size,
                collectedAmount = collected,
                pendingAndOverdueAmount = pendingAndOverdue,
                expensesAmount = expTotal,
                paidExpensesAmount = expPaid,
                netAmount = collected - expPaid
            )
        }
    }

    private fun buildAgingBuckets(
        unpaid: List<NormalizedUnpaidPayment>,
        nowMillis: Long
    ): List<AgingBucketRow> {
        val totalUnpaid = unpaid.sumOf { it.effectiveAmount }.takeIf { it > 0.0 } ?: 1.0
        val today = RiyadhDate.fromEpochMillis(nowMillis)
        val todayStartMillis = today.toStartOfDayMillis()

        val pastDue = unpaid.filter { it.isOverdue }
        val pastDuePaymentIds = pastDue.mapTo(HashSet()) { it.payment.id }
        val notDue = unpaid.filter { it.payment.id !in pastDuePaymentIds }

        fun overdueElapsedMillis(p: PaymentEntity): Long {
            val dueStart = RiyadhDate.fromEpochMillis(p.dueDateMillis).toStartOfDayMillis()
            return (todayStartMillis - dueStart).coerceAtLeast(0L)
        }

        val b0To30 = pastDue.filter { overdueElapsedMillis(it.payment) <= 30L * DAY_MS }
        val b31To60 = pastDue.filter { overdueElapsedMillis(it.payment) in (30L * DAY_MS + 1L)..(60L * DAY_MS) }
        val b61To90 = pastDue.filter { overdueElapsedMillis(it.payment) in (60L * DAY_MS + 1L)..(90L * DAY_MS) }
        val b90Plus = pastDue.filter { overdueElapsedMillis(it.payment) > 90L * DAY_MS }

        fun row(bucket: AgingBucket, list: List<NormalizedUnpaidPayment>): AgingBucketRow {
            val amount = list.sumOf { it.effectiveAmount }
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
