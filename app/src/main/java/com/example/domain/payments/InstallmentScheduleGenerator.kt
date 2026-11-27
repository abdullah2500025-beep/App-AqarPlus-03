package com.example.domain.payments

import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle

/**
 * Deterministic schedule generator covering MONTHLY, QUARTERLY, SEMI_ANNUALLY, ANNUALLY, and CUSTOM
 * payment cycles with device-timezone Proleptic Gregorian calendar math, anchor-day preservation, leap-year support,
 * exact halala allocation, and idempotent installment keys.
 */
object InstallmentScheduleGenerator {

    fun generate(request: ScheduleGenerationRequest): GeneratedSchedulePlan {
        val isEn = request.languageCode == "en"
        val startDate = RiyadhDate.fromEpochMillis(request.leaseStartMillis)
        val endDate = RiyadhDate.fromEpochMillis(request.leaseEndMillis)

        val errors = mutableListOf<String>()
        if (request.scheduleKey.isBlank()) {
            errors.add(if (isEn) "Schedule key is required" else "مفتاح الجدول مطلوب")
        }
        if (endDate < startDate) {
            errors.add(
                if (isEn) "Lease end date must not precede start date"
                else "تاريخ نهاية العقد لا يمكن أن يسبق تاريخ البداية"
            )
        }
        if (request.amountHalalas < 0L) {
            errors.add(if (isEn) "Rent amount cannot be negative" else "قيمة الإيجار لا يمكن أن تكون سالبة")
        }

        if (request.cycle == PaymentCycle.CUSTOM) {
            return generateCustom(request, startDate, endDate, errors, isEn)
        }

        if (request.amountHalalas == 0L && request.brokerageFeeHalalas <= 0L) {
            errors.add(if (isEn) "Rent amount must be greater than zero" else "يجب إدخال قيمة إيجار أكبر من صفر")
        }

        val firstDue = request.firstDueDateMillis?.let { RiyadhDate.fromEpochMillis(it) } ?: startDate
        if (!request.allowHistoricalDates && firstDue < request.today) {
            errors.add(
                if (isEn) "Historical due dates are disabled for this schedule"
                else "تواريخ الاستحقاق السابقة غير مسموحة لهذا الجدول"
            )
        }
        if (firstDue > endDate) {
            errors.add(
                if (isEn) "First due date exceeds lease end date"
                else "تاريخ أول دفعة يتجاوز تاريخ نهاية العقد"
            )
        }

        if (errors.isNotEmpty()) {
            val emptySchedule = PaymentScheduleRecord(
                scheduleKey = request.scheduleKey,
                tenantId = request.tenantId,
                leaseGroupId = request.leaseGroupId,
                propertyId = request.propertyId,
                unitId = request.unitId,
                cycle = request.cycle,
                leaseStartMillis = request.leaseStartMillis,
                leaseEndMillis = request.leaseEndMillis,
                baseAmountHalalas = request.amountHalalas,
                amountMode = request.amountMode,
                anchorDayOfMonth = firstDue.dayOfMonth,
                totalScheduledHalalas = 0L
            )
            return GeneratedSchedulePlan(emptySchedule, emptyList(), errors)
        }

        val intervalMonths = request.cycle.monthsInterval.coerceAtLeast(1)
        val anchorDay = firstDue.dayOfMonth

        data class RawSlot(
            val dueDate: RiyadhDate,
            val periodEndDate: RiyadhDate,
            val isProrated: Boolean,
            val coveredDays: Int,
            val fullPeriodDays: Int
        )

        val slots = mutableListOf<RawSlot>()
        var periodIdx = 0
        while (true) {
            val periodStart = firstDue.addMonthsPreservingAnchor(periodIdx * intervalMonths, anchorDay)
            if (periodIdx == 0 && periodStart == endDate && startDate == endDate) {
                slots.add(RawSlot(periodStart, endDate, isProrated = false, coveredDays = 1, fullPeriodDays = 1))
                break
            }
            if (periodStart >= endDate) {
                break
            }

            val nextPeriodStart = firstDue.addMonthsPreservingAnchor((periodIdx + 1) * intervalMonths, anchorDay)
            val fullCycleLastDay = nextPeriodStart.minusDays(1)
            val coversFullPeriod = nextPeriodStart <= endDate || endDate == fullCycleLastDay

            if (coversFullPeriod) {
                val periodEnd = if (endDate < nextPeriodStart) endDate else fullCycleLastDay
                val totalDays = periodStart.daysUntil(nextPeriodStart).coerceAtLeast(1)
                slots.add(
                    RawSlot(
                        dueDate = periodStart,
                        periodEndDate = periodEnd,
                        isProrated = false,
                        coveredDays = totalDays,
                        fullPeriodDays = totalDays
                    )
                )
            } else {
                // Partial trailing tail (periodStart < endDate < fullCycleLastDay)
                val fullPeriodDays = periodStart.daysUntil(nextPeriodStart).coerceAtLeast(1)
                val coveredDays = (periodStart.daysUntil(endDate) + 1).coerceAtLeast(1)
                when (request.partialFinalPolicy) {
                    PartialFinalInstallmentPolicy.EXCLUDE_PARTIAL_TAIL -> {
                        if (periodIdx == 0) {
                            slots.add(
                                RawSlot(
                                    dueDate = periodStart,
                                    periodEndDate = endDate,
                                    isProrated = false,
                                    coveredDays = coveredDays,
                                    fullPeriodDays = fullPeriodDays
                                )
                            )
                        }
                        break
                    }
                    PartialFinalInstallmentPolicy.PRORATE_BY_DAYS -> {
                        slots.add(
                            RawSlot(
                                dueDate = periodStart,
                                periodEndDate = endDate,
                                isProrated = true,
                                coveredDays = coveredDays,
                                fullPeriodDays = fullPeriodDays
                            )
                        )
                        break
                    }
                    PartialFinalInstallmentPolicy.INCLUDE_FULL_PERIOD -> {
                        slots.add(
                            RawSlot(
                                dueDate = periodStart,
                                periodEndDate = endDate,
                                isProrated = false,
                                coveredDays = coveredDays,
                                fullPeriodDays = fullPeriodDays
                            )
                        )
                        break
                    }
                }
            }
            periodIdx++
            if (periodIdx > 1200) break // Safety guard against pathological date ranges
        }

        val amountsHalalas: List<Long> = when (request.amountMode) {
            ScheduleAmountMode.TOTAL_CONTRACT -> {
                if (slots.isEmpty()) emptyList()
                else MoneyHalala.allocateTotalEvenly(request.amountHalalas, slots.size)
            }
            ScheduleAmountMode.PER_INSTALLMENT -> {
                slots.map { slot ->
                    if (slot.isProrated) {
                        MoneyHalala.allocateProRata(
                            periodAmountHalalas = request.amountHalalas,
                            coveredDays = slot.coveredDays,
                            totalPeriodDays = slot.fullPeriodDays
                        )
                    } else {
                        request.amountHalalas
                    }
                }
            }
        }

        val installments = mutableListOf<ScheduledInstallmentRecord>()
        if (request.brokerageFeeHalalas > 0L) {
            val feeDue = startDate
            installments.add(
                ScheduledInstallmentRecord(
                    installmentKey = buildInstallmentKey(request.scheduleKey, PaymentCategory.BROKERAGE_FEE, 0, feeDue),
                    scheduleKey = request.scheduleKey,
                    tenantId = request.tenantId,
                    leaseGroupId = request.leaseGroupId,
                    propertyId = request.propertyId,
                    unitId = request.unitId,
                    tenantNameSnapshot = request.tenantNameSnapshot,
                    propertyNameSnapshot = request.propertyNameSnapshot,
                    unitNumberSnapshot = request.unitNumberSnapshot,
                    periodIndex = 0,
                    category = PaymentCategory.BROKERAGE_FEE,
                    title = if (isEn) "Brokerage Commission Fee" else "عمولة السعي / الوساطة للعقد",
                    dueDate = feeDue,
                    dueDateMillis = feeDue.toStartOfDayMillis(),
                    periodStartMillis = feeDue.toStartOfDayMillis(),
                    periodEndMillis = feeDue.toEndOfDayMillis(),
                    expectedHalalas = request.brokerageFeeHalalas,
                    status = InstallmentStatusAutoUpdater.resolveInitialStatus(feeDue, request.today),
                    isHistorical = feeDue < request.today,
                    notes = if (isEn) "Contract brokerage fee" else "عمولة الوساطة العقارية"
                )
            )
        }

        slots.forEachIndexed { idx, slot ->
            val periodNumber = idx + 1
            val expected = amountsHalalas[idx]
            if (expected > 0L) {
                val baseTitle = if (isEn) {
                    "Rent Installment #$periodNumber (${request.cycle.name.lowercase().replace('_', ' ')})"
                } else {
                    "دفعة إيجار #$periodNumber (${request.cycle.arabicLabel})"
                }
                val title = if (slot.isProrated) {
                    if (isEn) "$baseTitle - Prorated" else "$baseTitle - جزئية"
                } else {
                    baseTitle
                }
                installments.add(
                    ScheduledInstallmentRecord(
                        installmentKey = buildInstallmentKey(request.scheduleKey, PaymentCategory.RENT, periodNumber, slot.dueDate),
                        scheduleKey = request.scheduleKey,
                        tenantId = request.tenantId,
                        leaseGroupId = request.leaseGroupId,
                        propertyId = request.propertyId,
                        unitId = request.unitId,
                        tenantNameSnapshot = request.tenantNameSnapshot,
                        propertyNameSnapshot = request.propertyNameSnapshot,
                        unitNumberSnapshot = request.unitNumberSnapshot,
                        periodIndex = periodNumber,
                        category = PaymentCategory.RENT,
                        title = title,
                        dueDate = slot.dueDate,
                        dueDateMillis = slot.dueDate.toStartOfDayMillis(),
                        periodStartMillis = slot.dueDate.toStartOfDayMillis(),
                        periodEndMillis = slot.periodEndDate.toEndOfDayMillis(),
                        expectedHalalas = expected,
                        status = InstallmentStatusAutoUpdater.resolveInitialStatus(slot.dueDate, request.today),
                        isHistorical = slot.dueDate < request.today,
                        isProratedFinal = slot.isProrated
                    )
                )
            }
        }

        val totalScheduled = installments.sumOf { it.expectedHalalas }
        val schedule = PaymentScheduleRecord(
            scheduleKey = request.scheduleKey,
            tenantId = request.tenantId,
            leaseGroupId = request.leaseGroupId,
            propertyId = request.propertyId,
            unitId = request.unitId,
            cycle = request.cycle,
            leaseStartMillis = request.leaseStartMillis,
            leaseEndMillis = request.leaseEndMillis,
            baseAmountHalalas = request.amountHalalas,
            amountMode = request.amountMode,
            anchorDayOfMonth = anchorDay,
            totalScheduledHalalas = totalScheduled
        )
        return GeneratedSchedulePlan(schedule, installments)
    }

    private fun generateCustom(
        request: ScheduleGenerationRequest,
        startDate: RiyadhDate,
        endDate: RiyadhDate,
        errors: MutableList<String>,
        isEn: Boolean
    ): GeneratedSchedulePlan {
        if (request.customItems.isEmpty() && request.brokerageFeeHalalas <= 0L) {
            errors.add(if (isEn) "Custom schedule requires at least one installment" else "الجدول المخصص يتطلب دفعة واحدة على الأقل")
        }
        request.customItems.forEachIndexed { idx, spec ->
            if (spec.amountHalalas <= 0L) {
                errors.add(
                    if (isEn) "Custom installment #${idx + 1} amount must be positive"
                    else "مبلغ الدفعة المخصصة #${idx + 1} يجب أن يكون أكبر من صفر"
                )
            }
            val itemDate = RiyadhDate.fromEpochMillis(spec.dueDateMillis)
            if (!request.allowHistoricalDates && itemDate < request.today) {
                errors.add(
                    if (isEn) "Installment #${idx + 1} cannot have a historical date"
                    else "الدفعة #${idx + 1} لا يمكن أن تكون بتاريخ سابق"
                )
            }
            if (itemDate > endDate) {
                errors.add(
                    if (isEn) "Installment #${idx + 1} due date exceeds lease end date"
                    else "تاريخ استحقاق الدفعة #${idx + 1} يتجاوز نهاية العقد"
                )
            }
        }

        if (errors.isNotEmpty()) {
            val emptySchedule = PaymentScheduleRecord(
                scheduleKey = request.scheduleKey,
                tenantId = request.tenantId,
                leaseGroupId = request.leaseGroupId,
                propertyId = request.propertyId,
                unitId = request.unitId,
                cycle = PaymentCycle.CUSTOM,
                leaseStartMillis = request.leaseStartMillis,
                leaseEndMillis = request.leaseEndMillis,
                baseAmountHalalas = request.amountHalalas,
                amountMode = request.amountMode,
                anchorDayOfMonth = startDate.dayOfMonth,
                totalScheduledHalalas = 0L
            )
            return GeneratedSchedulePlan(emptySchedule, emptyList(), errors)
        }

        val installments = mutableListOf<ScheduledInstallmentRecord>()
        if (request.brokerageFeeHalalas > 0L) {
            installments.add(
                ScheduledInstallmentRecord(
                    installmentKey = buildInstallmentKey(request.scheduleKey, PaymentCategory.BROKERAGE_FEE, 0, startDate),
                    scheduleKey = request.scheduleKey,
                    tenantId = request.tenantId,
                    leaseGroupId = request.leaseGroupId,
                    propertyId = request.propertyId,
                    unitId = request.unitId,
                    tenantNameSnapshot = request.tenantNameSnapshot,
                    propertyNameSnapshot = request.propertyNameSnapshot,
                    unitNumberSnapshot = request.unitNumberSnapshot,
                    periodIndex = 0,
                    category = PaymentCategory.BROKERAGE_FEE,
                    title = if (isEn) "Brokerage Commission Fee" else "عمولة السعي / الوساطة للعقد",
                    dueDate = startDate,
                    dueDateMillis = startDate.toStartOfDayMillis(),
                    expectedHalalas = request.brokerageFeeHalalas,
                    status = InstallmentStatusAutoUpdater.resolveInitialStatus(startDate, request.today),
                    isHistorical = startDate < request.today
                )
            )
        }

        val sortedSpecs = request.customItems.sortedBy { it.dueDateMillis }
        sortedSpecs.forEachIndexed { idx, spec ->
            val periodNumber = idx + 1
            val dueDate = RiyadhDate.fromEpochMillis(spec.dueDateMillis)
            val label = spec.label.trim().ifBlank {
                if (isEn) "Custom Installment #$periodNumber" else "دفعة مخصصة #$periodNumber"
            }
            installments.add(
                ScheduledInstallmentRecord(
                    installmentKey = buildInstallmentKey(request.scheduleKey, spec.category, periodNumber, dueDate),
                    scheduleKey = request.scheduleKey,
                    tenantId = request.tenantId,
                    leaseGroupId = request.leaseGroupId,
                    propertyId = request.propertyId,
                    unitId = request.unitId,
                    tenantNameSnapshot = request.tenantNameSnapshot,
                    propertyNameSnapshot = request.propertyNameSnapshot,
                    unitNumberSnapshot = request.unitNumberSnapshot,
                    periodIndex = periodNumber,
                    category = spec.category,
                    title = label,
                    dueDate = dueDate,
                    dueDateMillis = dueDate.toStartOfDayMillis(),
                    periodStartMillis = dueDate.toStartOfDayMillis(),
                    periodEndMillis = dueDate.toEndOfDayMillis(),
                    expectedHalalas = spec.amountHalalas,
                    status = InstallmentStatusAutoUpdater.resolveInitialStatus(dueDate, request.today),
                    isHistorical = dueDate < request.today,
                    notes = spec.label.trim()
                )
            )
        }

        val totalScheduled = installments.sumOf { it.expectedHalalas }
        val schedule = PaymentScheduleRecord(
            scheduleKey = request.scheduleKey,
            tenantId = request.tenantId,
            leaseGroupId = request.leaseGroupId,
            propertyId = request.propertyId,
            unitId = request.unitId,
            cycle = PaymentCycle.CUSTOM,
            leaseStartMillis = request.leaseStartMillis,
            leaseEndMillis = request.leaseEndMillis,
            baseAmountHalalas = totalScheduled,
            amountMode = ScheduleAmountMode.TOTAL_CONTRACT,
            anchorDayOfMonth = startDate.dayOfMonth,
            totalScheduledHalalas = totalScheduled
        )
        return GeneratedSchedulePlan(schedule, installments)
    }

    fun buildInstallmentKey(
        scheduleKey: String,
        category: PaymentCategory,
        periodIndex: Int,
        dueDate: RiyadhDate
    ): String {
        return "$scheduleKey:${category.name}:$periodIndex:${dueDate.toIsoDate()}"
    }
}
