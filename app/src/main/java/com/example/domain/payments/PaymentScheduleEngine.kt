package com.example.domain.payments

import com.example.data.local.CustomScheduleDraft
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.TenantEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

enum class RentInputMode(val arabicLabel: String) {
    TOTAL_CONTRACT("إجمالي قيمة العقد"),
    PER_INSTALLMENT("قيمة الدفعة الواحدة")
}

data class CustomIntervalSpec(
    val installmentsCount: Int,
    val intervalValue: Int,
    val intervalIsDays: Boolean = false
)

data class PlannedInstallment(
    val installmentNumber: Int,
    val installmentsTotal: Int,
    val dueDateMillis: Long,
    val amount: Double,
    val label: String,
    val scheduleUid: String,
    val category: PaymentCategory = PaymentCategory.RENT
)

object MoneyMath {
    private val HUNDRED = BigDecimal(100)

    fun toHalalas(amount: Double): Long {
        if (!amount.isFinite() || amount <= 0.0) return 0L
        return BigDecimal.valueOf(amount)
            .multiply(HUNDRED)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun toSignedHalalas(amount: Double): Long {
        if (!amount.isFinite()) return 0L
        return BigDecimal.valueOf(amount)
            .multiply(HUNDRED)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun fromHalalas(halalas: Long): Double {
        return BigDecimal.valueOf(halalas)
            .divide(HUNDRED, 2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun round(amount: Double): Double {
        if (!amount.isFinite()) return 0.0
        return BigDecimal.valueOf(amount)
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun add(a: Double, b: Double): Double =
        fromHalalas(toSignedHalalas(a) + toSignedHalalas(b))

    fun subtract(a: Double, b: Double): Double =
        fromHalalas((toSignedHalalas(a) - toSignedHalalas(b)).coerceAtLeast(0L))

    /**
     * Distributes [totalAmount] cleanly across [count] installments in halalas (0.01 precision),
     * placing any indivisible remainder halalas on the final installment so the exact sum
     * strictly equals [round(totalAmount)].
     */
    fun distributeTotal(totalAmount: Double, count: Int): List<Double> {
        if (count <= 0) return emptyList()
        val totalHalalas = toHalalas(totalAmount)
        if (count == 1) return listOf(fromHalalas(totalHalalas))
        val base = totalHalalas / count
        val remainder = totalHalalas % count
        return List(count) { idx ->
            val h = if (idx == count - 1) base + remainder else base
            fromHalalas(h)
        }
    }
}

object SaudiCalendar {
    const val DAY_MILLIS: Long = 86_400_000L
    private const val SAUDI_UTC_OFFSET_MILLIS: Long = 3L * 3_600_000L

    val timeZone: TimeZone
        get() = TimeZone.getTimeZone("Asia/Riyadh")

    fun newCalendar(millis: Long = System.currentTimeMillis()): Calendar {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
        }
    }

    fun startOfDay(millis: Long): Long {
        return newCalendar(millis).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun dayEpoch(millis: Long): Long {
        val dayStart = startOfDay(millis)
        return (dayStart + SAUDI_UTC_OFFSET_MILLIS) / DAY_MILLIS
    }

    fun atHourOfDay(millis: Long, hourOfDay: Int): Long {
        val safeHour = hourOfDay.coerceIn(0, 23)
        return newCalendar(millis).apply {
            set(Calendar.HOUR_OF_DAY, safeHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun dayOfMonth(millis: Long): Int = newCalendar(millis).get(Calendar.DAY_OF_MONTH)

    fun yearMonthPair(millis: Long): Pair<Int, Int> {
        val c = newCalendar(millis)
        return c.get(Calendar.YEAR) to c.get(Calendar.MONTH)
    }

    fun isSameMonth(m1: Long, m2: Long): Boolean = yearMonthPair(m1) == yearMonthPair(m2)

    fun daysBetween(startMillis: Long, endMillis: Long): Int {
        val diff = startOfDay(endMillis) - startOfDay(startMillis)
        return (diff / DAY_MILLIS).toInt()
    }

    fun daysOverdue(dueDateMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val diff = startOfDay(nowMillis) - startOfDay(dueDateMillis)
        return if (diff > 0L) (diff / DAY_MILLIS).toInt() else 0
    }

    fun addDays(baseMillis: Long, days: Int): Long {
        return newCalendar(startOfDay(baseMillis)).apply {
            add(Calendar.DAY_OF_YEAR, days)
        }.timeInMillis
    }

    /**
     * Advances from [baseMillis] by [monthsToAdd] in Asia/Riyadh calendar time while
     * preserving [anchorDay] across 28/29/30/31-day months (e.g. Jan 31 -> Feb 28/29 -> Mar 31).
     */
    fun addMonthsPreservingAnchor(
        baseMillis: Long,
        monthsToAdd: Int,
        anchorDay: Int = dayOfMonth(baseMillis)
    ): Long {
        val cal = newCalendar(startOfDay(baseMillis)).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthsToAdd)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, anchorDay.coerceIn(1, maxDay))
        }
        return cal.timeInMillis
    }

    fun fromYmd(year: Int, monthOneBased: Int, dayOfMonth: Int): Long {
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (monthOneBased - 1).coerceIn(0, 11))
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, maxDay))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}

object PaymentScheduleEngine {

    fun buildScheduleUid(
        tenantId: Long,
        contractVersion: Int,
        installmentIndex: Int
    ): String = "contract_${tenantId}_v${contractVersion}_n$installmentIndex"

    fun buildFeeUid(
        tenantId: Long,
        contractVersion: Int,
        category: PaymentCategory
    ): String = "contract_${tenantId}_v${contractVersion}_${category.name.lowercase()}"

    /**
     * Generates a list of due date timestamps strictly within [leaseStartMillis, leaseEndMillis].
     *
     * For periodic cycles (MONTHLY, QUARTERLY, SEMI_ANNUALLY, ANNUALLY), each installment marks
     * the start of a billing period starting at [firstDueDateMillis] (defaulting to leaseStartMillis),
     * so dates satisfy `dueDate < leaseEndDay` (e.g. 2026-01-01..2027-01-01 yields 12 monthly,
     * 4 quarterly, 2 semi-annual, or 1 annual installment). If the lease is ultra-short and no date
     * fell strictly before [leaseEndDay] while [effectiveFirstDue <= leaseEndDay], a single installment
     * at [effectiveFirstDue] is included.
     */
    fun generatePeriodicDueDates(
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        firstDueDateMillis: Long? = null,
        cycle: PaymentCycle,
        requestedCount: Int = 0
    ): List<Long> {
        val startDay = SaudiCalendar.startOfDay(leaseStartMillis)
        val endDay = SaudiCalendar.startOfDay(leaseEndMillis)
        if (endDay < startDay) return emptyList()

        val rawFirst = firstDueDateMillis?.let { SaudiCalendar.startOfDay(it) } ?: startDay
        val effectiveFirst = rawFirst.coerceIn(startDay, endDay)
        val anchorDay = SaudiCalendar.dayOfMonth(effectiveFirst)

        val stepMonths = cycle.monthsInterval.takeIf { it > 0 } ?: 1
        val maxInstallments = if (requestedCount > 0) requestedCount else 600
        val dates = mutableListOf<Long>()

        var stepIndex = 0
        while (dates.size < maxInstallments) {
            val candidate = if (stepIndex == 0) {
                effectiveFirst
            } else {
                SaudiCalendar.addMonthsPreservingAnchor(
                    baseMillis = effectiveFirst,
                    monthsToAdd = stepIndex * stepMonths,
                    anchorDay = anchorDay
                )
            }
            if (candidate < endDay || (stepIndex == 0 && endDay == effectiveFirst)) {
                dates.add(candidate)
            } else {
                break
            }
            stepIndex++
        }

        if (dates.isEmpty() && effectiveFirst <= endDay) {
            dates.add(effectiveFirst)
        }
        return dates
    }

    /**
     * Generates custom interval dates within [leaseStartMillis, leaseEndMillis] using user-specified
     * count and interval (in months or days), honoring anchor-day preservation.
     */
    fun generateCustomIntervalDueDates(
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        firstDueDateMillis: Long? = null,
        spec: CustomIntervalSpec
    ): List<Long> {
        val startDay = SaudiCalendar.startOfDay(leaseStartMillis)
        val endDay = SaudiCalendar.startOfDay(leaseEndMillis)
        if (endDay < startDay || spec.installmentsCount <= 0) return emptyList()

        val rawFirst = firstDueDateMillis?.let { SaudiCalendar.startOfDay(it) } ?: startDay
        val effectiveFirst = rawFirst.coerceIn(startDay, endDay)
        val anchorDay = SaudiCalendar.dayOfMonth(effectiveFirst)
        val safeInterval = spec.intervalValue.coerceAtLeast(1)

        val dates = mutableListOf<Long>()
        for (i in 0 until spec.installmentsCount.coerceAtMost(600)) {
            val candidate = when {
                i == 0 -> effectiveFirst
                spec.intervalIsDays -> SaudiCalendar.addDays(effectiveFirst, i * safeInterval)
                else -> SaudiCalendar.addMonthsPreservingAnchor(
                    baseMillis = effectiveFirst,
                    monthsToAdd = i * safeInterval,
                    anchorDay = anchorDay
                )
            }
            if (candidate <= endDay) {
                dates.add(candidate)
            } else {
                break
            }
        }
        return dates
    }

    /**
     * Converts existing draft/manual custom items or generated dates into validated [PlannedInstallment]s.
     */
    fun generateInstallmentPlan(
        tenantId: Long = 0L,
        contractVersion: Int = 1,
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        firstDueDateMillis: Long? = null,
        cycle: PaymentCycle,
        rentAmount: Double,
        totalContractRent: Double = 0.0,
        rentInputMode: RentInputMode = if (totalContractRent > 0.0) RentInputMode.TOTAL_CONTRACT else RentInputMode.PER_INSTALLMENT,
        requestedInstallmentsCount: Int = 0,
        customItems: List<CustomScheduleDraft> = emptyList(),
        customIntervalSpec: CustomIntervalSpec? = null
    ): List<PlannedInstallment> {
        val startDay = SaudiCalendar.startOfDay(leaseStartMillis)
        val endDay = SaudiCalendar.startOfDay(leaseEndMillis)
        if (endDay < startDay) return emptyList()

        if (cycle == PaymentCycle.CUSTOM) {
            if (customItems.isNotEmpty()) {
                val sorted = customItems
                    .filter { it.amount > 0.0 }
                    .map { item ->
                        val clampedDate = SaudiCalendar.startOfDay(item.dueDateMillis).coerceIn(startDay, endDay)
                        item.copy(dueDateMillis = clampedDate)
                    }
                    .sortedBy { it.dueDateMillis }
                if (sorted.isNotEmpty()) {
                    val total = sorted.size
                    return sorted.mapIndexed { idx, item ->
                        PlannedInstallment(
                            installmentNumber = idx + 1,
                            installmentsTotal = total,
                            dueDateMillis = item.dueDateMillis,
                            amount = MoneyMath.round(item.amount),
                            label = item.label.ifBlank { "دفعة مخصصة ${idx + 1}/$total" },
                            scheduleUid = buildScheduleUid(tenantId, contractVersion, idx + 1)
                        )
                    }
                }
            }
            if (customIntervalSpec != null) {
                val customDates = generateCustomIntervalDueDates(
                    leaseStartMillis = startDay,
                    leaseEndMillis = endDay,
                    firstDueDateMillis = firstDueDateMillis,
                    spec = customIntervalSpec
                )
                if (customDates.isEmpty()) return emptyList()
                val amounts = resolveAmountsForDates(
                    count = customDates.size,
                    rentAmount = rentAmount,
                    totalContractRent = totalContractRent,
                    rentInputMode = rentInputMode
                )
                return customDates.mapIndexed { idx, due ->
                    PlannedInstallment(
                        installmentNumber = idx + 1,
                        installmentsTotal = customDates.size,
                        dueDateMillis = due,
                        amount = amounts[idx],
                        label = "دفعة مخصصة ${idx + 1}/${customDates.size}",
                        scheduleUid = buildScheduleUid(tenantId, contractVersion, idx + 1)
                    )
                }
            }
        }

        val dates = generatePeriodicDueDates(
            leaseStartMillis = startDay,
            leaseEndMillis = endDay,
            firstDueDateMillis = firstDueDateMillis,
            cycle = cycle,
            requestedCount = requestedInstallmentsCount
        )
        if (dates.isEmpty()) return emptyList()

        val amounts = resolveAmountsForDates(
            count = dates.size,
            rentAmount = rentAmount,
            totalContractRent = totalContractRent,
            rentInputMode = rentInputMode
        )

        return dates.mapIndexed { idx, due ->
            val num = idx + 1
            PlannedInstallment(
                installmentNumber = num,
                installmentsTotal = dates.size,
                dueDateMillis = due,
                amount = amounts[idx],
                label = "دفعة إيجار $num/${dates.size} (${cycle.arabicLabel})",
                scheduleUid = buildScheduleUid(tenantId, contractVersion, num)
            )
        }
    }

    fun generatePlanForTenant(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft> = emptyList(),
        rentInputMode: RentInputMode = if (tenant.totalContractRent > 0.0) RentInputMode.TOTAL_CONTRACT else RentInputMode.PER_INSTALLMENT
    ): List<PlannedInstallment> {
        return generateInstallmentPlan(
            tenantId = tenant.id,
            contractVersion = tenant.contractVersion.coerceAtLeast(1),
            leaseStartMillis = tenant.leaseStartMillis,
            leaseEndMillis = tenant.leaseEndMillis,
            firstDueDateMillis = tenant.firstDueDateMillis,
            cycle = tenant.cycleEnum,
            rentAmount = tenant.rentAmount,
            totalContractRent = tenant.totalContractRent,
            rentInputMode = rentInputMode,
            requestedInstallmentsCount = if (tenant.cycleEnum == PaymentCycle.CUSTOM) tenant.installmentsCount else 0,
            customItems = customItems
        )
    }

    private fun resolveAmountsForDates(
        count: Int,
        rentAmount: Double,
        totalContractRent: Double,
        rentInputMode: RentInputMode
    ): List<Double> {
        if (count <= 0) return emptyList()
        return when (rentInputMode) {
            RentInputMode.TOTAL_CONTRACT -> {
                val effectiveTotal = if (totalContractRent > 0.0) totalContractRent else rentAmount
                MoneyMath.distributeTotal(effectiveTotal, count)
            }
            RentInputMode.PER_INSTALLMENT -> {
                val per = MoneyMath.round(rentAmount.coerceAtLeast(0.0))
                List(count) { per }
            }
        }
    }

    /**
     * Authoritative state machine for every installment / payment row.
     */
    fun evaluatePaymentStatus(
        amount: Double,
        paidAmount: Double,
        dueDateMillis: Long,
        isCancelled: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): PaymentStatus {
        if (isCancelled) return PaymentStatus.CANCELLED
        val totalHalalas = MoneyMath.toHalalas(amount)
        val paidHalalas = MoneyMath.toHalalas(paidAmount)
        if (totalHalalas > 0L && paidHalalas >= totalHalalas) {
            return PaymentStatus.PAID
        }
        if (paidHalalas > 0L) {
            return PaymentStatus.PARTIALLY_PAID
        }
        val dueDay = SaudiCalendar.startOfDay(dueDateMillis)
        val todayDay = SaudiCalendar.startOfDay(nowMillis)
        return when {
            dueDay < todayDay -> PaymentStatus.OVERDUE
            dueDay == todayDay -> PaymentStatus.DUE
            else -> PaymentStatus.SCHEDULED
        }
    }

    fun evaluateForEntity(
        payment: PaymentEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): PaymentStatus {
        return evaluatePaymentStatus(
            amount = payment.amount,
            paidAmount = payment.effectivePaidAmount,
            dueDateMillis = payment.dueDateMillis,
            isCancelled = payment.isCancelled,
            nowMillis = nowMillis
        )
    }

    fun isPaymentOverdue(
        payment: PaymentEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (payment.isCancelled || payment.isPaidInFull) return false
        if (payment.effectiveRemainingAmount <= 0.0) return false
        return payment.statusEnum == PaymentStatus.OVERDUE ||
            SaudiCalendar.startOfDay(payment.dueDateMillis) < SaudiCalendar.startOfDay(nowMillis)
    }

    fun isPaymentDueToday(
        payment: PaymentEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (payment.isCancelled || payment.isPaidInFull) return false
        if (payment.effectiveRemainingAmount <= 0.0) return false
        return payment.statusEnum == PaymentStatus.DUE ||
            SaudiCalendar.startOfDay(payment.dueDateMillis) == SaudiCalendar.startOfDay(nowMillis)
    }

    fun estimateInstallmentsCountForUi(
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        firstDueDateMillis: Long? = null,
        cycle: PaymentCycle,
        customCount: Int = 1
    ): Int {
        if (cycle == PaymentCycle.CUSTOM) return customCount.coerceAtLeast(1)
        return generatePeriodicDueDates(
            leaseStartMillis = leaseStartMillis,
            leaseEndMillis = leaseEndMillis,
            firstDueDateMillis = firstDueDateMillis,
            cycle = cycle
        ).size.coerceAtLeast(1)
    }

    fun detectExactInstallmentDeltaDays(expectedMillis: Long, actualMillis: Long): Long =
        abs(SaudiCalendar.startOfDay(expectedMillis) - SaudiCalendar.startOfDay(actualMillis)) / SaudiCalendar.DAY_MILLIS
}
