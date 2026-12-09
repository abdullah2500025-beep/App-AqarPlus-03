package com.example.domain.payments

import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.RentBasis
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import kotlin.math.abs

enum class ReconciliationSeverity {
    WARNING,
    BLOCKING_CONFLICT
}

data class ReconciliationIssue(
    val severity: ReconciliationSeverity,
    val code: String,
    val entityType: String,
    val entityId: Long,
    val messageAr: String,
    val messageEn: String
)

data class DuplicatePaymentCluster(
    val tenantId: Long?,
    val category: PaymentCategory,
    val dueDate: RiyadhDate,
    val amountHalalas: Long,
    val paymentIds: List<Long>
)

data class BalanceReconciliationSummary(
    val legacyPaymentsCount: Int,
    val legacyCustomItemsCount: Int,
    val prePaymentsExpectedHalalas: Long,
    val prePaymentsCollectedHalalas: Long,
    val prePaymentsRemainingHalalas: Long,
    val unmaterializedCustomItemsHalalas: Long,
    val postMigratedFromPaymentsExpectedHalalas: Long,
    val postMigratedFromPaymentsCollectedHalalas: Long,
    val postMigratedFromPaymentsRemainingHalalas: Long,
    val postTotalExpectedIncludingMissingCustomHalalas: Long,
    val isLegacyPaymentsBalanceExactMatch: Boolean,
    val confirmedLegacyExpectedHalalas: Long = 0L,
    val confirmedBackfilledExpectedHalalas: Long = 0L,
    val allocatedCollectedHalalas: Long = 0L,
    val unallocatedCollectedHalalas: Long = 0L,
    val totalActualCollectedHalalas: Long = 0L,
    val confirmedRemainingHalalas: Long = 0L,
    val confirmedOverdueHalalas: Long = 0L,
    val pendingReviewExpectedHalalas: Long = 0L,
    val cancelledExpectedHalalas: Long = 0L,
    val backfilledInstallmentsCount: Int = 0,
    val pendingReviewInstallmentsCount: Int = 0,
    val unallocatedTransactionsCount: Int = 0,
    val partialSingleRowCount: Int = 0,
    val skippedPostEvictionCount: Int = 0,
    val skippedNonContractContactCount: Int = 0
)

data class LegacyReconciliationPlan(
    val schedules: List<PaymentScheduleRecord>,
    val installments: List<ScheduledInstallmentRecord>,
    val transactions: List<CollectionTransactionRecord>,
    val duplicateClusters: List<DuplicatePaymentCluster>,
    val issues: List<ReconciliationIssue>,
    val balanceSummary: BalanceReconciliationSummary
) {
    val hasBlockingConflicts: Boolean
        get() = issues.any { it.severity == ReconciliationSeverity.BLOCKING_CONFLICT }

    val warnings: List<ReconciliationIssue>
        get() = issues.filter { it.severity == ReconciliationSeverity.WARNING }

    val canMigrateSafely: Boolean
        get() = !hasBlockingConflicts && balanceSummary.isLegacyPaymentsBalanceExactMatch
}

/**
 * Pure deterministic planner and auditor that converts legacy v13 (`tenants`, `payments`,
 * `custom_schedules`, `person_unit_roles`) records into separated Schedule / Installment /
 * CollectionTransaction records with strict corroborative proof checks, zero false auto-debt,
 * single-row partial preservation, nullable unallocated historical receipts, and exact halala math.
 */
object LegacyScheduleReconciler {

    private val WAIVER_OR_SETTLEMENT_KEYWORDS = listOf(
        "free", "gratis", "waiv", "discount", "settl", "excuse",
        "مجاني", "مجاناً", "مجانا", "إعفاء", "اعفاء", "خصم",
        "مسامح", "تخفيض", "سداد كامل", "شامل المدة", "خالص", "مقاصة", "تصفية"
    )

    private val PARTIAL_KEYWORDS = listOf(
        "partial", "installment part", "remaining",
        "جزئي", "دفعة جزئية", "متبقي", "باقي", "تكميلي", "تحت الحساب"
    )

    private data class ContractAnalysis(
        val tenant: TenantEntity,
        val scheduleKey: String,
        val resolvedPropertyId: Long?,
        val resolvedPropertyName: String,
        val resolvedUnitId: Long?,
        val resolvedUnitNumber: String,
        val rawRentHalalas: Long,
        val provenInstallmentExpectedHalalas: Long?,
        val annualUnitTrapSuspected: Boolean,
        val hasAdvancePayment: Boolean,
        val hasWaiverNote: Boolean,
        val hasLumpSumCoveringContract: Boolean,
        val allowAutoConfirmedBackfill: Boolean,
        val isMsTodo: Boolean,
        val leaseStartDate: RiyadhDate,
        val leaseEndDate: RiyadhDate,
        val effectiveEndDate: RiyadhDate,
        val theoreticalSlots: List<ScheduledInstallmentRecord>,
        val skippedPostEvictionSlots: Int
    )

    private data class DuplicateClusterKey(
        val tenantId: Long?,
        val category: PaymentCategory,
        val dueDate: RiyadhDate,
        val amountHalalas: Long
    )

    fun buildReconciliationPlan(
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        payments: List<PaymentEntity>,
        customSchedules: List<CustomScheduleItemEntity>,
        personUnitRoles: List<PersonUnitRoleEntity> = emptyList(),
        today: RiyadhDate = RiyadhDate.today()
    ): LegacyReconciliationPlan {
        val propMap = properties.associateBy { it.id }
        val unitMap = units.associateBy { it.id }
        val tenantMap = tenants.associateBy { it.id }

        val issues = mutableListOf<ReconciliationIssue>()
        var preExpectedHalalas = 0L
        var preCollectedHalalas = 0L

        // 1. Validate legacy numeric amounts & custom schedule references strictly
        for (pay in payments) {
            if (!pay.amount.isFinite() || pay.amount < 0.0) {
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.BLOCKING_CONFLICT,
                        code = "INVALID_PAYMENT_AMOUNT",
                        entityType = "PaymentEntity",
                        entityId = pay.id,
                        messageAr = "دفعة برقم (${pay.id}) تحتوي على مبلغ غير صالح أو سالب (${pay.amount}).",
                        messageEn = "Legacy payment (${pay.id}) has invalid or negative amount (${pay.amount})."
                    )
                )
            } else {
                val h = MoneyHalala.toHalalas(pay.amount)
                preExpectedHalalas += h
                if (pay.statusEnum == PaymentStatus.PAID) {
                    preCollectedHalalas += h
                }
            }
        }

        for (item in customSchedules) {
            if (!item.amount.isFinite() || item.amount < 0.0) {
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.BLOCKING_CONFLICT,
                        code = "INVALID_CUSTOM_SCHEDULE_AMOUNT",
                        entityType = "CustomScheduleItemEntity",
                        entityId = item.id,
                        messageAr = "عنصر جدولة مخصص (${item.id}) يحتوي على مبلغ غير صالح (${item.amount}).",
                        messageEn = "Custom schedule item (${item.id}) has invalid amount (${item.amount})."
                    )
                )
            }
            if (!tenantMap.containsKey(item.tenantId)) {
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.BLOCKING_CONFLICT,
                        code = "ORPHAN_CUSTOM_SCHEDULE_TENANT",
                        entityType = "CustomScheduleItemEntity",
                        entityId = item.id,
                        messageAr = "عنصر جدولة مخصص (${item.id}) مرتبط بمستأجر غير موجود (${item.tenantId}).",
                        messageEn = "Custom schedule item (${item.id}) references missing tenant (${item.tenantId})."
                    )
                )
            }
        }

        // Non-unique duplicate receipt warning (kept untouched without forced merge)
        val paidReceiptCounts = payments
            .filter { it.statusEnum == PaymentStatus.PAID && it.receiptNumber.isNotBlank() }
            .groupBy { it.receiptNumber.trim() }
        for ((receipt, list) in paidReceiptCounts) {
            if (list.size > 1) {
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.WARNING,
                        code = "DUPLICATE_RECEIPT_NUMBER",
                        entityType = "PaymentEntity",
                        entityId = list.first().id,
                        messageAr = "تكرار رقم السند ($receipt) في ${list.size} سجلات تاريخية؛ سيتم الحفاظ عليها كما هي دون دمج.",
                        messageEn = "Duplicate receipt number ($receipt) across ${list.size} legacy rows; preserved verbatim."
                    )
                )
            }
        }

        if (issues.any { it.severity == ReconciliationSeverity.BLOCKING_CONFLICT }) {
            val preRem = (preExpectedHalalas - preCollectedHalalas).coerceAtLeast(0L)
            return LegacyReconciliationPlan(
                schedules = emptyList(),
                installments = emptyList(),
                transactions = emptyList(),
                duplicateClusters = emptyList(),
                issues = issues,
                balanceSummary = BalanceReconciliationSummary(
                    legacyPaymentsCount = payments.size,
                    legacyCustomItemsCount = customSchedules.size,
                    prePaymentsExpectedHalalas = preExpectedHalalas,
                    prePaymentsCollectedHalalas = preCollectedHalalas,
                    prePaymentsRemainingHalalas = preRem,
                    unmaterializedCustomItemsHalalas = 0L,
                    postMigratedFromPaymentsExpectedHalalas = 0L,
                    postMigratedFromPaymentsCollectedHalalas = 0L,
                    postMigratedFromPaymentsRemainingHalalas = 0L,
                    postTotalExpectedIncludingMissingCustomHalalas = 0L,
                    isLegacyPaymentsBalanceExactMatch = false
                )
            )
        }

        val paymentsByTenantId = payments.groupBy { it.tenantId }
        val customByTenantId = customSchedules
            .sortedWith(compareBy({ it.tenantId }, { it.dueDateMillis }, { it.id }))
            .groupBy { it.tenantId }
        val rolesByTenantId = personUnitRoles.groupBy { it.tenantId }

        val schedulesByTenantId = linkedMapOf<Long, PaymentScheduleRecord>()
        val analysisByTenantId = linkedMapOf<Long, ContractAnalysis>()
        var skippedPostEvictionCount = 0
        var skippedNonContractContactCount = 0

        // 2. Analyze each TenantEntity and create parent schedule ONLY for real contract tenants
        for (tenant in tenants.sortedBy { it.id }) {
            val tPayments = paymentsByTenantId[tenant.id].orEmpty()
            val tCustom = customByTenantId[tenant.id].orEmpty()
            val tRoles = rolesByTenantId[tenant.id].orEmpty()
            val rawRentH = MoneyHalala.toHalalas(tenant.rentAmount.coerceAtLeast(0.0))

            // Non-contract contacts (e.g., OWNER / CONTACT_PERSON with 0 rent and no payments/custom schedules)
            val isPureNonContractContact = rawRentH == 0L && tPayments.isEmpty() && tCustom.isEmpty()
            if (isPureNonContractContact) {
                skippedNonContractContactCount++
                val roleLabel = tRoles.firstOrNull()?.role ?: "CONTACT"
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.WARNING,
                        code = "NON_CONTRACT_CONTACT_SKIPPED",
                        entityType = "TenantEntity",
                        entityId = tenant.id,
                        messageAr = "تم استبعاد سجل الشخص غير التعاقدي (${tenant.fullName} / $roleLabel) من توليد التزامات الإيجار.",
                        messageEn = "Skipped non-contract person (${tenant.fullName} / $roleLabel) with zero rent and no payments."
                    )
                )
                continue
            }

            val unit = tenant.unitId?.let { unitMap[it] }
            val propId = tenant.propertyId ?: unit?.propertyId
            val prop = propId?.let { propMap[it] }
            val scheduleKey = "LEGACY_TENANT_${tenant.id}"
            val leaseStartDate = RiyadhDate.fromEpochMillis(tenant.leaseStartMillis)
            val leaseEndDate = RiyadhDate.fromEpochMillis(tenant.leaseEndMillis)
            val evictedDate = tenant.evictedAtMillis?.let { RiyadhDate.fromEpochMillis(it) }
            val effectiveEndDate = if (evictedDate != null && evictedDate < leaseEndDate) evictedDate else leaseEndDate
            val isMsTodo = tenant.sourceSystem == "MICROSOFT_TODO"

            // Detect advance payments and waiver/settlement notes
            val hasAdvancePayment = tPayments.any { it.categoryEnum == PaymentCategory.ADVANCE }
            val hasWaiverNote = containsWaiverOrSettlementKeyword(tenant.notes) ||
                containsWaiverOrSettlementKeyword(tenant.evictionReason) ||
                tPayments.any { containsWaiverOrSettlementKeyword(it.notes) }

            // Corroborate per-installment rentAmount vs annual-unit trap
            val rentPayments = tPayments.filter { it.categoryEnum == PaymentCategory.RENT }
            val periodsPerYear = when (tenant.cycleEnum) {
                PaymentCycle.MONTHLY -> 12
                PaymentCycle.QUARTERLY -> 4
                PaymentCycle.SEMI_ANNUALLY -> 2
                PaymentCycle.ANNUALLY -> 1
                PaymentCycle.CUSTOM -> 0
            }
            val expectedDividedFromAnnual = if (periodsPerYear > 1 && rawRentH > 0L) rawRentH / periodsPerYear else 0L
            val unitAnnualSameAsTenantRent = unit != null &&
                unit.rentBasisEnum == RentBasis.ANNUAL &&
                unit.rentAmount > 0.0 &&
                abs(tenant.rentAmount - unit.rentAmount) < 0.01

            val corroboratedAtFullRawRent = rawRentH > 0L && rentPayments.any { MoneyHalala.toHalalas(it.amount) == rawRentH }
            val evidenceOfAnnualTotalDivide = expectedDividedFromAnnual > 0L && rentPayments.any { pay ->
                val ph = MoneyHalala.toHalalas(pay.amount)
                abs(ph - expectedDividedFromAnnual) <= 100L && ph < rawRentH
            }

            val annualUnitTrapSuspected = tenant.cycleEnum != PaymentCycle.CUSTOM &&
                tenant.cycleEnum != PaymentCycle.ANNUALLY &&
                rawRentH > 0L &&
                ((unitAnnualSameAsTenantRent && !corroboratedAtFullRawRent) || evidenceOfAnnualTotalDivide)

            if (annualUnitTrapSuspected) {
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.WARNING,
                        code = "ANNUAL_UNIT_RENT_TRAP_SUSPECTED",
                        entityType = "TenantEntity",
                        entityId = tenant.id,
                        messageAr = "قيمة الإيجار للعقد (${tenant.fullName}) تطابق الأساس السنوي للوحدة مع دورة ${tenant.cycleEnum.arabicLabel}؛ مُنع استكمال الأقساط تلقائياً لتجنب التضخيم.",
                        messageEn = "Tenant (${tenant.fullName}) rent matches annual unit rent under ${tenant.cycleEnum.name} cycle; blocked auto-backfill."
                    )
                )
            }

            val provenInstallmentExpectedHalalas = if (
                tenant.cycleEnum != PaymentCycle.CUSTOM &&
                rawRentH > 0L &&
                !annualUnitTrapSuspected
            ) {
                rawRentH
            } else {
                null
            }

            // Generate theoretical period slots up to leaseEndDate, then count & exclude post-eviction slots
            val fullLeaseSlots = if (tenant.cycleEnum != PaymentCycle.CUSTOM && rawRentH > 0L && leaseStartDate <= leaseEndDate) {
                InstallmentScheduleGenerator.generate(
                    ScheduleGenerationRequest(
                        scheduleKey = scheduleKey,
                        tenantId = tenant.id,
                        propertyId = propId,
                        unitId = tenant.unitId,
                        tenantNameSnapshot = tenant.fullName,
                        propertyNameSnapshot = prop?.name ?: "",
                        unitNumberSnapshot = unit?.unitNumber ?: "",
                        leaseStartMillis = tenant.leaseStartMillis,
                        leaseEndMillis = tenant.leaseEndMillis,
                        cycle = tenant.cycleEnum,
                        amountHalalas = rawRentH,
                        amountMode = ScheduleAmountMode.PER_INSTALLMENT,
                        partialFinalPolicy = PartialFinalInstallmentPolicy.EXCLUDE_PARTIAL_TAIL,
                        allowHistoricalDates = true,
                        today = today
                    )
                ).installments
            } else {
                emptyList()
            }

            val theoreticalSlots = if (evictedDate != null) {
                fullLeaseSlots.filter { it.dueDate <= effectiveEndDate }
            } else {
                fullLeaseSlots
            }
            val skippedPostEviction = fullLeaseSlots.size - theoreticalSlots.size
            skippedPostEvictionCount += skippedPostEviction

            val totalPaidRentHalalas = rentPayments
                .filter { it.statusEnum == PaymentStatus.PAID }
                .sumOf { MoneyHalala.toHalalas(it.amount) }

            val theoreticalTotal = theoreticalSlots.sumOf { it.expectedHalalas }
            val hasLumpSumRentPayment = provenInstallmentExpectedHalalas != null &&
                (rentPayments.any { it.statusEnum == PaymentStatus.PAID && MoneyHalala.toHalalas(it.amount) > provenInstallmentExpectedHalalas } ||
                    (theoreticalTotal > 0L && totalPaidRentHalalas >= theoreticalTotal))

            val hasMismatchedRentPayments = provenInstallmentExpectedHalalas != null &&
                rentPayments.any { MoneyHalala.toHalalas(it.amount) != provenInstallmentExpectedHalalas }

            val allowAutoConfirmedBackfill = tenant.isActive &&
                tenant.evictedAtMillis == null &&
                !leaseEndDate.let { it < today } &&
                tenant.cycleEnum != PaymentCycle.CUSTOM &&
                !isMsTodo &&
                provenInstallmentExpectedHalalas != null &&
                theoreticalSlots.isNotEmpty() &&
                !hasAdvancePayment &&
                !hasWaiverNote &&
                !hasLumpSumRentPayment &&
                !hasMismatchedRentPayments

            schedulesByTenantId[tenant.id] = PaymentScheduleRecord(
                scheduleKey = scheduleKey,
                tenantId = tenant.id,
                propertyId = propId,
                unitId = tenant.unitId,
                cycle = tenant.cycleEnum,
                leaseStartMillis = tenant.leaseStartMillis,
                leaseEndMillis = tenant.leaseEndMillis,
                baseAmountHalalas = rawRentH,
                amountMode = if (tenant.cycleEnum == PaymentCycle.CUSTOM) ScheduleAmountMode.TOTAL_CONTRACT else ScheduleAmountMode.PER_INSTALLMENT,
                anchorDayOfMonth = leaseStartDate.dayOfMonth,
                totalScheduledHalalas = 0L,
                isActive = tenant.isActive,
                createdAtMillis = tenant.createdAt,
                updatedAtMillis = tenant.createdAt,
                sourceOrigin = InstallmentOriginType.LEGACY_PAYMENT
            )

            analysisByTenantId[tenant.id] = ContractAnalysis(
                tenant = tenant,
                scheduleKey = scheduleKey,
                resolvedPropertyId = propId,
                resolvedPropertyName = prop?.name ?: "",
                resolvedUnitId = tenant.unitId,
                resolvedUnitNumber = unit?.unitNumber ?: "",
                rawRentHalalas = rawRentH,
                provenInstallmentExpectedHalalas = provenInstallmentExpectedHalalas,
                annualUnitTrapSuspected = annualUnitTrapSuspected,
                hasAdvancePayment = hasAdvancePayment,
                hasWaiverNote = hasWaiverNote,
                hasLumpSumCoveringContract = hasLumpSumRentPayment,
                allowAutoConfirmedBackfill = allowAutoConfirmedBackfill,
                isMsTodo = isMsTodo,
                leaseStartDate = leaseStartDate,
                leaseEndDate = leaseEndDate,
                effectiveEndDate = effectiveEndDate,
                theoreticalSlots = theoreticalSlots,
                skippedPostEvictionSlots = skippedPostEviction
            )
        }

        val installments = mutableListOf<ScheduledInstallmentRecord>()
        val transactions = mutableListOf<CollectionTransactionRecord>()
        val consumedCustomItemIds = mutableSetOf<Long>()
        val consumedPaymentIds = mutableSetOf<Long>()
        val coveredSlotKeys = mutableSetOf<Pair<Long, Int>>() // (tenantId, periodIndex)
        val tenantPeriodCounters = mutableMapOf<String, Int>()

        fun nextPeriodIndex(scheduleKey: String): Int {
            val next = (tenantPeriodCounters[scheduleKey] ?: 0) + 1
            tenantPeriodCounters[scheduleKey] = next
            return next
        }

        // Helper to resolve snapshots for any payment
        fun resolveSnapshots(pay: PaymentEntity): Triple<String, String, String> {
            val tenant = pay.tenantId?.let { tenantMap[it] }
            val unitId = pay.unitId ?: tenant?.unitId
            val unit = unitId?.let { unitMap[it] }
            val propId = pay.propertyId ?: tenant?.propertyId ?: unit?.propertyId
            val prop = propId?.let { propMap[it] }
            return Triple(
                pay.tenantNameSnapshot.ifBlank { tenant?.fullName ?: "" },
                pay.propertyNameSnapshot.ifBlank { prop?.name ?: "" },
                pay.unitNumberSnapshot.ifBlank { unit?.unitNumber ?: "" }
            )
        }

        fun buildTx(
            pay: PaymentEntity,
            installmentKey: String?,
            allocationStatus: CollectionAllocationStatus
        ): CollectionTransactionRecord {
            val (tName, pName, uNum) = resolveSnapshots(pay)
            val resolvedUnitId = pay.unitId ?: pay.tenantId?.let { tenantMap[it]?.unitId }
            val resolvedPropId = pay.propertyId ?: pay.tenantId?.let { tenantMap[it]?.propertyId } ?: resolvedUnitId?.let { unitMap[it]?.propertyId }
            val paidAt = pay.paidDateMillis ?: pay.createdAt.takeIf { it > 0L } ?: pay.dueDateMillis
            val internalRef = if (pay.receiptNumber.isBlank()) "INT-LEGACY-${pay.id}" else ""
            if (pay.paidDateMillis == null) {
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.WARNING,
                        code = "MISSING_PAID_DATE_HEALED",
                        entityType = "PaymentEntity",
                        entityId = pay.id,
                        messageAr = "السند (${pay.receiptNumber.ifBlank { internalRef }}) حالته مدفوع دون تاريخ سداد؛ تم اعتماد تاريخ الإنشاء/الاستحقاق.",
                        messageEn = "Paid payment (${pay.receiptNumber.ifBlank { internalRef }}) lacked paidDateMillis; defaulted safely."
                    )
                )
            }
            return CollectionTransactionRecord(
                transactionKey = "LEGACY_TX_${pay.id}",
                installmentId = null, // Populated in DB after ScheduledInstallmentEntity insert when ALLOCATED
                installmentKey = installmentKey,
                tenantId = pay.tenantId,
                propertyId = resolvedPropId,
                unitId = resolvedUnitId,
                receiptNumber = pay.receiptNumber, // Exact verbatim preservation!
                amountHalalas = MoneyHalala.toHalalas(pay.amount),
                paymentMethod = pay.methodEnum,
                collectedAtMillis = paidAt,
                recordedAtMillis = pay.createdAt,
                notes = pay.notes,
                legacyPaymentId = pay.id,
                tenantNameSnapshot = tName,
                propertyNameSnapshot = pName,
                unitNumberSnapshot = uNum,
                internalReferenceCode = internalRef,
                allocationStatus = allocationStatus,
                allocatedAtMillis = if (allocationStatus == CollectionAllocationStatus.ALLOCATED) paidAt else null
            )
        }

        val paymentsSorted = payments.sortedWith(compareBy({ it.tenantId ?: Long.MAX_VALUE }, { it.dueDateMillis }, { it.id }))

        // 3. Process payments for each periodic contract grouped by theoretical slots
        for ((tenantId, analysis) in analysisByTenantId) {
            if (analysis.tenant.cycleEnum == PaymentCycle.CUSTOM) continue
            val tPayments = paymentsSorted.filter { it.tenantId == tenantId }

            // Reserve tenantPeriodCounters baseline past theoretical slots count cleanly when needed
            val periodicRentPayments = tPayments.filter { it.categoryEnum == PaymentCategory.RENT }
            val matchedBySlotIndex = linkedMapOf<Int, MutableList<PaymentEntity>>()

            for (pay in periodicRentPayments) {
                val payDue = RiyadhDate.fromEpochMillis(pay.dueDateMillis)
                val matchingSlot = analysis.theoreticalSlots.firstOrNull { slot ->
                    val sStart = slot.dueDate
                    val sEnd = RiyadhDate.fromEpochMillis(slot.periodEndMillis)
                    payDue >= sStart && payDue <= sEnd
                }
                if (matchingSlot != null) {
                    matchedBySlotIndex.getOrPut(matchingSlot.periodIndex) { mutableListOf() }.add(pay)
                }
            }

            // Handle all slot-matched RENT payments under strict financial proof rules
            for ((slotIdx, slotPayments) in matchedBySlotIndex) {
                val slot = analysis.theoreticalSlots.first { it.periodIndex == slotIdx }
                slotPayments.forEach { consumedPaymentIds.add(it.id) }

                val paidInSlot = slotPayments.filter { it.statusEnum == PaymentStatus.PAID }
                val unpaidInSlot = slotPayments.filter { it.isUnpaidOpen }
                val provenE = analysis.provenInstallmentExpectedHalalas

                if (paidInSlot.isNotEmpty() && unpaidInSlot.isEmpty()) {
                    val sumPaid = paidInSlot.sumOf { MoneyHalala.toHalalas(it.amount) }
                    val canAllocateToPeriod = provenE != null &&
                        !analysis.hasAdvancePayment &&
                        !analysis.hasWaiverNote &&
                        sumPaid <= provenE &&
                        paidInSlot.all { MoneyHalala.toHalalas(it.amount) > 0L }

                    if (canAllocateToPeriod && provenE != null) {
                        val isFullyPaid = sumPaid == provenE
                        val hasPartialNote = containsPartialKeyword(analysis.tenant.notes) ||
                            paidInSlot.any { containsPartialKeyword(it.notes) }
                        val approvalState = when {
                            analysis.isMsTodo -> InstallmentApprovalState.PENDING_REVIEW
                            isFullyPaid && paidInSlot.size == 1 -> InstallmentApprovalState.CONFIRMED
                            isFullyPaid && paidInSlot.size > 1 -> InstallmentApprovalState.CONFIRMED
                            hasPartialNote -> InstallmentApprovalState.CONFIRMED
                            else -> InstallmentApprovalState.PENDING_REVIEW
                        }
                        val status = if (isFullyPaid) InstallmentStatus.PAID else InstallmentStatus.PARTIALLY_PAID
                        val instKey = "LEGACY_PAY_${paidInSlot.first().id}"
                        val periodIdx = nextPeriodIndex(analysis.scheduleKey)
                        val primary = paidInSlot.first()
                        val (tName, pName, uNum) = resolveSnapshots(primary)

                        installments.add(
                            ScheduledInstallmentRecord(
                                installmentKey = instKey,
                                scheduleKey = analysis.scheduleKey,
                                tenantId = tenantId,
                                propertyId = primary.propertyId ?: analysis.resolvedPropertyId,
                                unitId = primary.unitId ?: analysis.resolvedUnitId,
                                tenantNameSnapshot = tName,
                                propertyNameSnapshot = pName,
                                unitNumberSnapshot = uNum,
                                periodIndex = periodIdx,
                                category = PaymentCategory.RENT,
                                title = primary.notes.trim().ifBlank { slot.title },
                                dueDate = slot.dueDate,
                                dueDateMillis = slot.dueDateMillis,
                                periodStartMillis = slot.periodStartMillis,
                                periodEndMillis = slot.periodEndMillis,
                                expectedHalalas = provenE,
                                collectedHalalas = sumPaid,
                                status = status,
                                isHistorical = slot.dueDate < today,
                                legacyPaymentId = primary.id,
                                notes = primary.notes,
                                createdAtMillis = primary.createdAt,
                                approvalState = approvalState,
                                originType = InstallmentOriginType.LEGACY_PAYMENT,
                                reviewReason = when {
                                    approvalState == InstallmentApprovalState.CONFIRMED -> ""
                                    !isFullyPaid -> "تحصيل جزئي قديم أقل من قيمة القسط التعاقدي (تحقق من سبب الفرق)"
                                    else -> "يتطلب التحقق قبل الاعتماد"
                                }
                            )
                        )
                        paidInSlot.forEach { p ->
                            transactions.add(buildTx(p, instKey, CollectionAllocationStatus.ALLOCATED))
                        }
                        coveredSlotKeys.add(tenantId to slotIdx)
                    } else {
                        // Lump-sum (sumPaid > provenE), advance-mixed, waiver, or unproven E -> UNALLOCATED_HISTORICAL!
                        paidInSlot.forEach { p ->
                            transactions.add(buildTx(p, null, CollectionAllocationStatus.UNALLOCATED_HISTORICAL))
                        }
                        issues.add(
                            ReconciliationIssue(
                                severity = ReconciliationSeverity.WARNING,
                                code = "UNALLOCATED_HISTORICAL_PAID",
                                entityType = "PaymentEntity",
                                entityId = paidInSlot.first().id,
                                messageAr = "تم حفظ تحصيل (${paidInSlot.first().receiptNumber.ifBlank { "#${paidInSlot.first().id}" }}) كتحصيل تاريخي غير مخصص لقسط محدد.",
                                messageEn = "Preserved historical paid receipt (#${paidInSlot.first().id}) as UNALLOCATED_HISTORICAL."
                            )
                        )
                    }
                } else if (paidInSlot.isEmpty() && unpaidInSlot.isNotEmpty()) {
                    // Unpaid matching Rules 1..4
                    val competingMultiple = unpaidInSlot.size > 1
                    for (pay in unpaidInSlot) {
                        val aHalalas = MoneyHalala.toHalalas(pay.amount)
                        val dueDate = RiyadhDate.fromEpochMillis(pay.dueDateMillis)
                        val amountMismatchesE = provenE != null && aHalalas != provenE
                        val approval = when {
                            competingMultiple -> InstallmentApprovalState.PENDING_REVIEW
                            amountMismatchesE -> InstallmentApprovalState.PENDING_REVIEW
                            provenE == null -> InstallmentApprovalState.PENDING_REVIEW
                            analysis.isMsTodo || analysis.hasAdvancePayment || analysis.hasWaiverNote -> InstallmentApprovalState.PENDING_REVIEW
                            !analysis.tenant.isActive || analysis.tenant.evictedAtMillis != null -> InstallmentApprovalState.PENDING_REVIEW
                            else -> InstallmentApprovalState.CONFIRMED
                        }
                        val (tName, pName, uNum) = resolveSnapshots(pay)
                        val reason = when {
                            competingMultiple -> "تعارض عدة سجلات معلقة داخل نفس الفترة؛ يتطلب مراجعة"
                            amountMismatchesE -> "مبلغ السجل المعلق يختلف عن قيمة القسط المرجعي للعقد"
                            provenE == null -> "قيمة القسط التعاقدي غير مثبتة بالكامل"
                            analysis.isMsTodo -> "سجل مستورد من Microsoft To Do بانتظار المراجعة"
                            analysis.hasAdvancePayment || analysis.hasWaiverNote -> "يتأثر بسجل دفعة مقدمة أو ملاحظة إعفاء/تسوية"
                            !analysis.tenant.isActive || analysis.tenant.evictedAtMillis != null -> "سجل لعقد منتهي/مؤرشف بانتظار التحقق"
                            else -> ""
                        }
                        installments.add(
                            ScheduledInstallmentRecord(
                                installmentKey = "LEGACY_PAY_${pay.id}",
                                scheduleKey = analysis.scheduleKey,
                                tenantId = tenantId,
                                propertyId = pay.propertyId ?: analysis.resolvedPropertyId,
                                unitId = pay.unitId ?: analysis.resolvedUnitId,
                                tenantNameSnapshot = tName,
                                propertyNameSnapshot = pName,
                                unitNumberSnapshot = uNum,
                                periodIndex = nextPeriodIndex(analysis.scheduleKey),
                                category = PaymentCategory.RENT,
                                title = pay.notes.trim().ifBlank { slot.title },
                                dueDate = dueDate,
                                dueDateMillis = pay.dueDateMillis,
                                periodStartMillis = slot.periodStartMillis,
                                periodEndMillis = slot.periodEndMillis,
                                expectedHalalas = aHalalas,
                                collectedHalalas = 0L,
                                status = InstallmentStatusAutoUpdater.resolveInitialStatus(dueDate, today),
                                isHistorical = dueDate < today,
                                legacyPaymentId = pay.id,
                                notes = pay.notes,
                                createdAtMillis = pay.createdAt,
                                approvalState = approval,
                                originType = InstallmentOriginType.LEGACY_PAYMENT,
                                contractReferenceExpectedHalalas = if (amountMismatchesE) provenE else null,
                                reviewReason = reason
                            )
                        )
                    }
                    coveredSlotKeys.add(tenantId to slotIdx)
                } else {
                    // Mixed PAID + PENDING/OVERDUE in the exact same period ->
                    // Consolidate into at most ONE period obligation row without duplicating period debt
                    // and preserve ALL paid receipts/collections verbatim with an explicit conflict issue.
                    val sumPaid = paidInSlot.sumOf { MoneyHalala.toHalalas(it.amount) }
                    val paidRefs = paidInSlot.joinToString("، ") { p ->
                        val ref = p.receiptNumber.ifBlank { "#${p.id}" }
                        "$ref (${MoneyHalala.toBigDecimalMajor(MoneyHalala.toHalalas(p.amount))})"
                    }
                    val unpaidRefs = unpaidInSlot.joinToString("، ") { p ->
                        val ref = p.receiptNumber.ifBlank { "#${p.id}" }
                        "$ref (${MoneyHalala.toBigDecimalMajor(MoneyHalala.toHalalas(p.amount))})"
                    }
                    issues.add(
                        ReconciliationIssue(
                            severity = ReconciliationSeverity.WARNING,
                            code = "PAID_PENDING_SAME_PERIOD_CONFLICT",
                            entityType = "PaymentEntity",
                            entityId = unpaidInSlot.first().id,
                            messageAr = "تعارض في نفس الفترة بين تحصيل ($paidRefs) ومطالبة معلقة ($unpaidRefs)؛ تم توحيد التزام الفترة دون إنشاء قسط مكرر ودون حذف السندات.",
                            messageEn = "Same-period PAID ($paidRefs) + PENDING ($unpaidRefs) conflict consolidated into single reviewable period obligation without duplication or deletion."
                        )
                    )

                    if (provenE != null && sumPaid < provenE && unpaidInSlot.size == 1 && !analysis.hasAdvancePayment && !analysis.hasWaiverNote) {
                        val primary = paidInSlot.first()
                        val instKey = "LEGACY_PAY_${primary.id}"
                        val (tName, pName, uNum) = resolveSnapshots(primary)
                        installments.add(
                            ScheduledInstallmentRecord(
                                installmentKey = instKey,
                                scheduleKey = analysis.scheduleKey,
                                tenantId = tenantId,
                                propertyId = primary.propertyId ?: analysis.resolvedPropertyId,
                                unitId = primary.unitId ?: analysis.resolvedUnitId,
                                tenantNameSnapshot = tName,
                                propertyNameSnapshot = pName,
                                unitNumberSnapshot = uNum,
                                periodIndex = nextPeriodIndex(analysis.scheduleKey),
                                category = PaymentCategory.RENT,
                                title = primary.notes.trim().ifBlank { slot.title },
                                dueDate = slot.dueDate,
                                dueDateMillis = slot.dueDateMillis,
                                periodStartMillis = slot.periodStartMillis,
                                periodEndMillis = slot.periodEndMillis,
                                expectedHalalas = provenE,
                                collectedHalalas = sumPaid,
                                status = InstallmentStatus.PARTIALLY_PAID,
                                isHistorical = slot.dueDate < today,
                                legacyPaymentId = primary.id,
                                notes = primary.notes,
                                createdAtMillis = primary.createdAt,
                                approvalState = InstallmentApprovalState.PENDING_REVIEW,
                                originType = InstallmentOriginType.LEGACY_PAYMENT,
                                contractReferenceExpectedHalalas = MoneyHalala.toHalalas(unpaidInSlot.first().amount),
                                reviewReason = "تعارض تحصيل جزئي ($paidRefs) مع سجل متبقٍ/معلق ($unpaidRefs) في نفس الفترة — التزام واحد موحد للمراجعة"
                            )
                        )
                        paidInSlot.forEach { p -> transactions.add(buildTx(p, instKey, CollectionAllocationStatus.ALLOCATED)) }
                    } else if (provenE != null && sumPaid == provenE && !analysis.hasAdvancePayment && !analysis.hasWaiverNote) {
                        val primary = paidInSlot.first()
                        val instKey = "LEGACY_PAY_${primary.id}"
                        val (tName, pName, uNum) = resolveSnapshots(primary)
                        installments.add(
                            ScheduledInstallmentRecord(
                                installmentKey = instKey,
                                scheduleKey = analysis.scheduleKey,
                                tenantId = tenantId,
                                propertyId = primary.propertyId ?: analysis.resolvedPropertyId,
                                unitId = primary.unitId ?: analysis.resolvedUnitId,
                                tenantNameSnapshot = tName,
                                propertyNameSnapshot = pName,
                                unitNumberSnapshot = uNum,
                                periodIndex = nextPeriodIndex(analysis.scheduleKey),
                                category = PaymentCategory.RENT,
                                title = primary.notes.trim().ifBlank { slot.title },
                                dueDate = slot.dueDate,
                                dueDateMillis = slot.dueDateMillis,
                                periodStartMillis = slot.periodStartMillis,
                                periodEndMillis = slot.periodEndMillis,
                                expectedHalalas = provenE,
                                collectedHalalas = sumPaid,
                                status = InstallmentStatus.PAID,
                                isHistorical = slot.dueDate < today,
                                legacyPaymentId = primary.id,
                                notes = primary.notes,
                                createdAtMillis = primary.createdAt,
                                approvalState = InstallmentApprovalState.PENDING_REVIEW,
                                originType = InstallmentOriginType.LEGACY_PAYMENT,
                                contractReferenceExpectedHalalas = unpaidInSlot.sumOf { MoneyHalala.toHalalas(it.amount) },
                                reviewReason = "تعارض: الفترة مسددة ($paidRefs) مع وجود مطالبة معلقة منافسة ($unpaidRefs) — بانتظار المراجعة دون تكرار التزام"
                            )
                        )
                        paidInSlot.forEach { p -> transactions.add(buildTx(p, instKey, CollectionAllocationStatus.ALLOCATED)) }
                    } else {
                        paidInSlot.forEach { p ->
                            transactions.add(buildTx(p, null, CollectionAllocationStatus.UNALLOCATED_HISTORICAL))
                        }
                        val firstUnpaid = unpaidInSlot.first()
                        val consolidatedExpected = provenE ?: MoneyHalala.toHalalas(firstUnpaid.amount)
                        val dueD = RiyadhDate.fromEpochMillis(firstUnpaid.dueDateMillis)
                        val (uT, uP, uU) = resolveSnapshots(firstUnpaid)
                        installments.add(
                            ScheduledInstallmentRecord(
                                installmentKey = "LEGACY_PAY_${firstUnpaid.id}",
                                scheduleKey = analysis.scheduleKey,
                                tenantId = tenantId,
                                propertyId = firstUnpaid.propertyId ?: analysis.resolvedPropertyId,
                                unitId = firstUnpaid.unitId ?: analysis.resolvedUnitId,
                                tenantNameSnapshot = uT,
                                propertyNameSnapshot = uP,
                                unitNumberSnapshot = uU,
                                periodIndex = nextPeriodIndex(analysis.scheduleKey),
                                category = PaymentCategory.RENT,
                                title = firstUnpaid.notes.trim().ifBlank { slot.title },
                                dueDate = dueD,
                                dueDateMillis = firstUnpaid.dueDateMillis,
                                periodStartMillis = slot.periodStartMillis,
                                periodEndMillis = slot.periodEndMillis,
                                expectedHalalas = consolidatedExpected,
                                collectedHalalas = 0L,
                                status = InstallmentStatusAutoUpdater.resolveInitialStatus(dueD, today),
                                isHistorical = dueD < today,
                                legacyPaymentId = firstUnpaid.id,
                                notes = firstUnpaid.notes,
                                createdAtMillis = firstUnpaid.createdAt,
                                approvalState = InstallmentApprovalState.PENDING_REVIEW,
                                originType = InstallmentOriginType.LEGACY_PAYMENT,
                                contractReferenceExpectedHalalas = sumPaid,
                                reviewReason = "تعارض سجلات معلقة ($unpaidRefs) مع تحصيلات ($paidRefs) داخل نفس الفترة — قسط مراجعة موحد دون تكرار"
                            )
                        )
                    }
                    coveredSlotKeys.add(tenantId to slotIdx)
                }
            }
        }

        // 4. Process CUSTOM schedule contracts & strict 1-to-1 consumption of custom_schedules rows
        for ((tenantId, analysis) in analysisByTenantId) {
            if (analysis.tenant.cycleEnum != PaymentCycle.CUSTOM) continue
            val tCustom = customByTenantId[tenantId].orEmpty()
            val tRentPayments = paymentsSorted.filter { it.tenantId == tenantId && it.categoryEnum == PaymentCategory.RENT && it.id !in consumedPaymentIds }

            val customPayMatches = linkedMapOf<Long, PaymentEntity>() // custom.id -> matched payment
            val remainingPayments = tRentPayments.toMutableList()

            // Pass A: Exact (dueDate, amount) 1:1 match
            for (custom in tCustom) {
                val cDate = RiyadhDate.fromEpochMillis(custom.dueDateMillis)
                val cAmt = MoneyHalala.toHalalas(custom.amount)
                val matchIdx = remainingPayments.indexOfFirst { p ->
                    RiyadhDate.fromEpochMillis(p.dueDateMillis) == cDate &&
                        MoneyHalala.toHalalas(p.amount) == cAmt
                }
                if (matchIdx >= 0) {
                    val matchedPay = remainingPayments.removeAt(matchIdx)
                    customPayMatches[custom.id] = matchedPay
                    consumedCustomItemIds.add(custom.id)
                    consumedPaymentIds.add(matchedPay.id)
                }
            }

            // Pass B: Partial PAID match on same dueDate (pay.amount < custom.amount)
            for (custom in tCustom) {
                if (custom.id in consumedCustomItemIds) continue
                val cDate = RiyadhDate.fromEpochMillis(custom.dueDateMillis)
                val cAmt = MoneyHalala.toHalalas(custom.amount)
                val matchIdx = remainingPayments.indexOfFirst { p ->
                    p.statusEnum == PaymentStatus.PAID &&
                        RiyadhDate.fromEpochMillis(p.dueDateMillis) == cDate &&
                        MoneyHalala.toHalalas(p.amount) in 1L until cAmt
                }
                if (matchIdx >= 0) {
                    val matchedPay = remainingPayments.removeAt(matchIdx)
                    customPayMatches[custom.id] = matchedPay
                    consumedCustomItemIds.add(custom.id)
                    consumedPaymentIds.add(matchedPay.id)
                }
            }

            for ((customId, pay) in customPayMatches) {
                val custom = tCustom.first { it.id == customId }
                val cAmt = MoneyHalala.toHalalas(custom.amount)
                val pAmt = MoneyHalala.toHalalas(pay.amount)
                val isPaid = pay.statusEnum == PaymentStatus.PAID
                val dueDate = RiyadhDate.fromEpochMillis(pay.dueDateMillis)
                val (tName, pName, uNum) = resolveSnapshots(pay)
                val instKey = "LEGACY_PAY_${pay.id}"

                if (isPaid) {
                    val isPartial = pAmt < cAmt
                    val hasPartialNote = containsPartialKeyword(pay.notes) || containsPartialKeyword(analysis.tenant.notes)
                    val approval = if (isPartial && !hasPartialNote) InstallmentApprovalState.PENDING_REVIEW else InstallmentApprovalState.CONFIRMED
                    installments.add(
                        ScheduledInstallmentRecord(
                            installmentKey = instKey,
                            scheduleKey = analysis.scheduleKey,
                            tenantId = tenantId,
                            propertyId = pay.propertyId ?: analysis.resolvedPropertyId,
                            unitId = pay.unitId ?: analysis.resolvedUnitId,
                            tenantNameSnapshot = tName,
                            propertyNameSnapshot = pName,
                            unitNumberSnapshot = uNum,
                            periodIndex = nextPeriodIndex(analysis.scheduleKey),
                            category = PaymentCategory.RENT,
                            title = custom.label.ifBlank { pay.notes.trim().ifBlank { "دفعة مخصصة" } },
                            dueDate = dueDate,
                            dueDateMillis = pay.dueDateMillis,
                            periodStartMillis = pay.dueDateMillis,
                            periodEndMillis = pay.dueDateMillis,
                            expectedHalalas = cAmt,
                            collectedHalalas = pAmt,
                            status = if (isPartial) InstallmentStatus.PARTIALLY_PAID else InstallmentStatus.PAID,
                            isHistorical = dueDate < today,
                            legacyPaymentId = pay.id,
                            notes = pay.notes,
                            createdAtMillis = pay.createdAt,
                            approvalState = approval,
                            originType = InstallmentOriginType.LEGACY_PAYMENT,
                            reviewReason = if (approval == InstallmentApprovalState.PENDING_REVIEW) {
                                "تحصيل جزئي على جدولة مخصصة يتطلب مراجعة سبب الفرق"
                            } else {
                                ""
                            }
                        )
                    )
                    transactions.add(buildTx(pay, instKey, CollectionAllocationStatus.ALLOCATED))
                } else {
                    installments.add(
                        ScheduledInstallmentRecord(
                            installmentKey = instKey,
                            scheduleKey = analysis.scheduleKey,
                            tenantId = tenantId,
                            propertyId = pay.propertyId ?: analysis.resolvedPropertyId,
                            unitId = pay.unitId ?: analysis.resolvedUnitId,
                            tenantNameSnapshot = tName,
                            propertyNameSnapshot = pName,
                            unitNumberSnapshot = uNum,
                            periodIndex = nextPeriodIndex(analysis.scheduleKey),
                            category = PaymentCategory.RENT,
                            title = custom.label.ifBlank { pay.notes.trim().ifBlank { "دفعة مخصصة" } },
                            dueDate = dueDate,
                            dueDateMillis = pay.dueDateMillis,
                            periodStartMillis = pay.dueDateMillis,
                            periodEndMillis = pay.dueDateMillis,
                            expectedHalalas = pAmt,
                            collectedHalalas = 0L,
                            status = InstallmentStatusAutoUpdater.resolveInitialStatus(dueDate, today),
                            isHistorical = dueDate < today,
                            legacyPaymentId = pay.id,
                            notes = pay.notes,
                            createdAtMillis = pay.createdAt,
                            approvalState = InstallmentApprovalState.CONFIRMED,
                            originType = InstallmentOriginType.LEGACY_PAYMENT
                        )
                    )
                }
            }
        }

        // 5. Process ALL remaining unconsumed PaymentEntity rows
        // (Fees, ADVANCE, orphan/standalone payments, out-of-bounds periodic payments, unmatched CUSTOM payments)
        for (pay in paymentsSorted) {
            if (pay.id in consumedPaymentIds) continue
            consumedPaymentIds.add(pay.id)

            val tenant = pay.tenantId?.let { tenantMap[it] }
            val analysis = pay.tenantId?.let { analysisByTenantId[it] }
            val scheduleKey = if (analysis != null) analysis.scheduleKey else "LEGACY_STANDALONE"
            val (tName, pName, uNum) = resolveSnapshots(pay)
            val resolvedUnitId = pay.unitId ?: tenant?.unitId
            val resolvedPropId = pay.propertyId ?: tenant?.propertyId ?: resolvedUnitId?.let { unitMap[it]?.propertyId }
            val aHalalas = MoneyHalala.toHalalas(pay.amount)
            val dueDate = RiyadhDate.fromEpochMillis(pay.dueDateMillis)
            val isPaid = pay.statusEnum == PaymentStatus.PAID

            if (pay.tenantId != null && tenant == null) {
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.WARNING,
                        code = "ORPHAN_PAYMENT_TENANT",
                        entityType = "PaymentEntity",
                        entityId = pay.id,
                        messageAr = "سجل الدفعة (${pay.receiptNumber.ifBlank { "#${pay.id}" }}) يشير إلى مستأجر غير موجود (${pay.tenantId})؛ حُفظ ببياناته التاريخية.",
                        messageEn = "Payment (#${pay.id}) references missing tenant (${pay.tenantId}); preserved with snapshot."
                    )
                )
            }

            // ADVANCE payments never have period coverage proven in legacy DB!
            if (pay.categoryEnum == PaymentCategory.ADVANCE) {
                if (isPaid) {
                    transactions.add(buildTx(pay, null, CollectionAllocationStatus.UNALLOCATED_HISTORICAL))
                    issues.add(
                        ReconciliationIssue(
                            severity = ReconciliationSeverity.WARNING,
                            code = "UNALLOCATED_ADVANCE_PAYMENT",
                            entityType = "PaymentEntity",
                            entityId = pay.id,
                            messageAr = "دفعة مقدمة (${pay.receiptNumber.ifBlank { "#${pay.id}" }}) حُفظت كتحصيل تاريخي غير مخصص لعدم وجود نطاق تغطية مثبت.",
                            messageEn = "Advance payment (#${pay.id}) stored as UNALLOCATED_HISTORICAL without guessing period coverage."
                        )
                    )
                } else {
                    installments.add(
                        ScheduledInstallmentRecord(
                            installmentKey = "LEGACY_PAY_${pay.id}",
                            scheduleKey = scheduleKey,
                            tenantId = pay.tenantId,
                            propertyId = resolvedPropId,
                            unitId = resolvedUnitId,
                            tenantNameSnapshot = tName,
                            propertyNameSnapshot = pName,
                            unitNumberSnapshot = uNum,
                            periodIndex = nextPeriodIndex(scheduleKey),
                            category = PaymentCategory.ADVANCE,
                            title = pay.notes.trim().ifBlank { pay.categoryEnum.arabicLabel },
                            dueDate = dueDate,
                            dueDateMillis = pay.dueDateMillis,
                            periodStartMillis = pay.dueDateMillis,
                            periodEndMillis = pay.dueDateMillis,
                            expectedHalalas = aHalalas,
                            collectedHalalas = 0L,
                            status = InstallmentStatusAutoUpdater.resolveInitialStatus(dueDate, today),
                            isHistorical = dueDate < today,
                            legacyPaymentId = pay.id,
                            notes = pay.notes,
                            createdAtMillis = pay.createdAt,
                            approvalState = InstallmentApprovalState.PENDING_REVIEW,
                            originType = InstallmentOriginType.LEGACY_PAYMENT,
                            reviewReason = "دفعة مقدمة معلقة يتطلب تحديد القسط المغطى"
                        )
                    )
                }
                continue
            }

            // Unmatched periodic RENT outside lease bounds OR unmatched CUSTOM RENT payment
            val isPeriodicRentOutOfBounds = pay.categoryEnum == PaymentCategory.RENT &&
                analysis != null &&
                analysis.tenant.cycleEnum != PaymentCycle.CUSTOM
            val isUnmatchedCustomWithItems = pay.categoryEnum == PaymentCategory.RENT &&
                analysis != null &&
                analysis.tenant.cycleEnum == PaymentCycle.CUSTOM &&
                customByTenantId[analysis.tenant.id].orEmpty().isNotEmpty()

            if (isPeriodicRentOutOfBounds || isUnmatchedCustomWithItems) {
                if (isPaid) {
                    transactions.add(buildTx(pay, null, CollectionAllocationStatus.UNALLOCATED_HISTORICAL))
                    issues.add(
                        ReconciliationIssue(
                            severity = ReconciliationSeverity.WARNING,
                            code = if (isPeriodicRentOutOfBounds) "OUT_OF_BOUNDS_PAID_UNALLOCATED" else "UNMATCHED_CUSTOM_PAID_UNALLOCATED",
                            entityType = "PaymentEntity",
                            entityId = pay.id,
                            messageAr = "تحصيل (${pay.receiptNumber.ifBlank { "#${pay.id}" }}) خارج نطاق جدول العقد؛ حُفظ كتحصيل تاريخي غير مخصص.",
                            messageEn = "Paid receipt (#${pay.id}) outside contract schedule bounds; stored as UNALLOCATED_HISTORICAL."
                        )
                    )
                } else {
                    installments.add(
                        ScheduledInstallmentRecord(
                            installmentKey = "LEGACY_PAY_${pay.id}",
                            scheduleKey = scheduleKey,
                            tenantId = pay.tenantId,
                            propertyId = resolvedPropId,
                            unitId = resolvedUnitId,
                            tenantNameSnapshot = tName,
                            propertyNameSnapshot = pName,
                            unitNumberSnapshot = uNum,
                            periodIndex = nextPeriodIndex(scheduleKey),
                            category = pay.categoryEnum,
                            title = pay.notes.trim().ifBlank { pay.categoryEnum.arabicLabel },
                            dueDate = dueDate,
                            dueDateMillis = pay.dueDateMillis,
                            periodStartMillis = pay.dueDateMillis,
                            periodEndMillis = pay.dueDateMillis,
                            expectedHalalas = aHalalas,
                            collectedHalalas = 0L,
                            status = InstallmentStatusAutoUpdater.resolveInitialStatus(dueDate, today),
                            isHistorical = dueDate < today,
                            legacyPaymentId = pay.id,
                            notes = pay.notes,
                            createdAtMillis = pay.createdAt,
                            approvalState = InstallmentApprovalState.PENDING_REVIEW,
                            originType = InstallmentOriginType.LEGACY_PAYMENT,
                            contractReferenceExpectedHalalas = analysis?.provenInstallmentExpectedHalalas,
                            reviewReason = if (isPeriodicRentOutOfBounds) {
                                "تاريخ استحقاق خارج نطاق مدة العقد؛ يتطلب مراجعة"
                            } else {
                                "دفعة معلقة غير مطابقة لعنصر جدولة مخصصة؛ يتطلب مراجعة"
                            }
                        )
                    )
                }
                continue
            }

            // Fees (BROKERAGE_FEE, CANCELLATION_FEE, OTHER_FEE), orphan payments, or CUSTOM without custom_schedules rows:
            // Preserve cleanly 1:1 with exact balance and full receipt retention
            val instKey = "LEGACY_PAY_${pay.id}"
            val status = if (isPaid) InstallmentStatus.PAID else InstallmentStatusAutoUpdater.resolveInitialStatus(dueDate, today)
            val collected = if (isPaid) aHalalas else 0L
            installments.add(
                ScheduledInstallmentRecord(
                    installmentKey = instKey,
                    scheduleKey = scheduleKey,
                    tenantId = pay.tenantId,
                    propertyId = resolvedPropId,
                    unitId = resolvedUnitId,
                    tenantNameSnapshot = tName,
                    propertyNameSnapshot = pName,
                    unitNumberSnapshot = uNum,
                    periodIndex = nextPeriodIndex(scheduleKey),
                    category = pay.categoryEnum,
                    title = pay.notes.trim().ifBlank { pay.categoryEnum.arabicLabel },
                    dueDate = dueDate,
                    dueDateMillis = pay.dueDateMillis,
                    periodStartMillis = pay.dueDateMillis,
                    periodEndMillis = pay.dueDateMillis,
                    expectedHalalas = aHalalas,
                    collectedHalalas = collected,
                    status = status,
                    isHistorical = dueDate < today,
                    legacyPaymentId = pay.id,
                    notes = pay.notes,
                    createdAtMillis = pay.createdAt,
                    approvalState = InstallmentApprovalState.CONFIRMED,
                    originType = InstallmentOriginType.LEGACY_PAYMENT
                )
            )
            if (isPaid) {
                transactions.add(buildTx(pay, instKey, CollectionAllocationStatus.ALLOCATED))
            }
        }

        // 6. Materialize unconsumed custom_schedules rows strictly 1:1
        var unmaterializedCustomHalalas = 0L
        for (custom in customSchedules.sortedWith(compareBy({ it.tenantId }, { it.dueDateMillis }, { it.id }))) {
            if (custom.id in consumedCustomItemIds) continue
            consumedCustomItemIds.add(custom.id)
            val analysis = analysisByTenantId[custom.tenantId]
            val tenant = tenantMap[custom.tenantId]
            val resolvedUnit = tenant?.unitId?.let { unitMap[it] }
            val resolvedPropId = tenant?.propertyId ?: resolvedUnit?.propertyId
            val resolvedProp = resolvedPropId?.let { propMap[it] }
            val scheduleKey = "LEGACY_TENANT_${custom.tenantId}"
            val dueDate = RiyadhDate.fromEpochMillis(custom.dueDateMillis)
            val amountHalalas = MoneyHalala.toHalalas(custom.amount)
            val approval = if (analysis?.isMsTodo == true || tenant?.isActive == false) {
                InstallmentApprovalState.PENDING_REVIEW
            } else {
                InstallmentApprovalState.CONFIRMED
            }

            installments.add(
                ScheduledInstallmentRecord(
                    installmentKey = "LEGACY_CUSTOM_${custom.id}",
                    scheduleKey = scheduleKey,
                    tenantId = custom.tenantId,
                    propertyId = resolvedPropId,
                    unitId = tenant?.unitId,
                    tenantNameSnapshot = tenant?.fullName ?: "",
                    propertyNameSnapshot = resolvedProp?.name ?: "",
                    unitNumberSnapshot = resolvedUnit?.unitNumber ?: "",
                    periodIndex = nextPeriodIndex(scheduleKey),
                    category = PaymentCategory.RENT,
                    title = custom.label.ifBlank { "دفعة مجدولة" },
                    dueDate = dueDate,
                    dueDateMillis = custom.dueDateMillis,
                    periodStartMillis = custom.dueDateMillis,
                    periodEndMillis = custom.dueDateMillis,
                    expectedHalalas = amountHalalas,
                    collectedHalalas = 0L,
                    status = InstallmentStatusAutoUpdater.resolveInitialStatus(dueDate, today),
                    isHistorical = dueDate < today,
                    notes = custom.label,
                    approvalState = approval,
                    originType = InstallmentOriginType.LEGACY_CUSTOM_SCHEDULE,
                    reviewReason = if (approval == InstallmentApprovalState.PENDING_REVIEW) {
                        "عنصر جدولة مخصصة لعقد غير نشط/مستورد بانتظار الاعتماد"
                    } else {
                        ""
                    }
                )
            )
            unmaterializedCustomHalalas += amountHalalas
            issues.add(
                ReconciliationIssue(
                    severity = ReconciliationSeverity.WARNING,
                    code = "UNMATERIALIZED_CUSTOM_SCHEDULE_ITEM",
                    entityType = "CustomScheduleItemEntity",
                    entityId = custom.id,
                    messageAr = "عنصر جدولة مخصص (${custom.id}) لم يكن له مقابل في سجل المدفوعات؛ تم تحويله لقسط مجدول.",
                    messageEn = "Custom schedule item (${custom.id}) materialized into scheduled installment."
                )
            )
        }

        // 7. Complete missing periodic installments safely (MIGRATION_BACKFILL)
        var backfilledCount = 0
        for ((tenantId, analysis) in analysisByTenantId) {
            if (analysis.tenant.cycleEnum == PaymentCycle.CUSTOM) continue
            if (analysis.theoreticalSlots.isEmpty()) continue
            if (analysis.annualUnitTrapSuspected) continue // Never backfill unverified 12x annual amounts!
            if (analysis.hasLumpSumCoveringContract) continue // Covered or over-covered by lump-sum receipt

            val missingSlots = analysis.theoreticalSlots.filter { (tenantId to it.periodIndex) !in coveredSlotKeys }
            if (missingSlots.isEmpty()) continue

            // MS To Do imports have synthesized 1-year leaseEnd & incomplete payment tracking -> do not invent missing periods
            if (analysis.isMsTodo) continue

            val targetApproval = if (analysis.allowAutoConfirmedBackfill) {
                InstallmentApprovalState.CONFIRMED
            } else {
                InstallmentApprovalState.PENDING_REVIEW
            }
            val backfillReason = when {
                targetApproval == InstallmentApprovalState.CONFIRMED -> ""
                analysis.tenant.evictedAtMillis != null -> "فترة قبل الإخلاء غير مسجلة في المدفوعات؛ بانتظار المراجعة"
                !analysis.tenant.isActive || analysis.leaseEndDate < today -> "فترة لعقد منتهي/مؤرشف غير مسجلة بالمدفوعات؛ بانتظار المراجعة"
                analysis.hasAdvancePayment -> "فترة متأثرة بوجود دفعة مقدمة؛ بانتظار مراجعة التغطية"
                analysis.hasWaiverNote -> "العقد يحتوي على ملاحظة إعفاء/خصم/تسوية؛ بانتظار المراجعة"
                else -> "فترة مجدولة مستكملة بانتظار التحقق"
            }

            for (slot in missingSlots) {
                val periodIdx = nextPeriodIndex(analysis.scheduleKey)
                val bfKey = "MIG_BACKFILL_${tenantId}_${slot.dueDate.toIsoDate()}_${slot.periodIndex}"
                installments.add(
                    slot.copy(
                        installmentKey = bfKey,
                        scheduleKey = analysis.scheduleKey,
                        periodIndex = periodIdx,
                        status = InstallmentStatusAutoUpdater.resolveInitialStatus(slot.dueDate, today),
                        approvalState = targetApproval,
                        originType = InstallmentOriginType.MIGRATION_BACKFILL,
                        reviewReason = backfillReason
                    )
                )
                backfilledCount++
            }
        }

        // 8. Detect duplicate legacy payment clusters without deleting anything
        val duplicateClusters = paymentsSorted
            .groupBy { p ->
                DuplicateClusterKey(
                    tenantId = p.tenantId,
                    category = p.categoryEnum,
                    dueDate = RiyadhDate.fromEpochMillis(p.dueDateMillis),
                    amountHalalas = MoneyHalala.toHalalas(p.amount)
                )
            }
            .filterValues { it.size > 1 }
            .map { (k, group) ->
                issues.add(
                    ReconciliationIssue(
                        severity = ReconciliationSeverity.WARNING,
                        code = "DUPLICATE_LEGACY_PAYMENT_CANDIDATE",
                        entityType = "PaymentEntity",
                        entityId = group.first().id,
                        messageAr = "تم رصد ${group.size} دفعات متطابقة للمستأجر (${k.tenantId ?: "-"}) بتاريخ ${k.dueDate.toIsoDate()}؛ أُبقيت للمراجعة دون حذف.",
                        messageEn = "Detected ${group.size} duplicate payment entries for tenant (${k.tenantId ?: "-"}) on ${k.dueDate.toIsoDate()}; retained safely."
                    )
                )
                DuplicatePaymentCluster(
                    tenantId = k.tenantId,
                    category = k.category,
                    dueDate = k.dueDate,
                    amountHalalas = k.amountHalalas,
                    paymentIds = group.map { it.id }
                )
            }

        // 9. Finalize parent schedule totals from CONFIRMED active installments + compute 6/8 isolated metrics
        val finalizedSchedules = schedulesByTenantId.values.map { sch ->
            val confirmedSum = installments
                .filter { it.scheduleKey == sch.scheduleKey && it.isConfirmedActive }
                .sumOf { it.expectedHalalas }
            sch.copy(totalScheduledHalalas = confirmedSum)
        }

        val metrics = InstallmentStatusAutoUpdater.computePortfolioMetrics(installments, transactions, today)

        val totalLegacyDerivedExpected = installments
            .filter { it.originType == InstallmentOriginType.LEGACY_PAYMENT }
            .sumOf { it.expectedHalalas }
        val totalLegacyDerivedCollected = transactions.sumOf { it.amountHalalas }
        val preRemaining = (preExpectedHalalas - preCollectedHalalas).coerceAtLeast(0L)
        val postLegacyRemaining = (totalLegacyDerivedExpected - totalLegacyDerivedCollected).coerceAtLeast(0L)

        // Exact check: 100% of collected legacy halalas preserved + every payment row accounted for
        val exactMatch = (preCollectedHalalas == totalLegacyDerivedCollected) &&
            (consumedPaymentIds.size == payments.size)

        return LegacyReconciliationPlan(
            schedules = finalizedSchedules,
            installments = installments,
            transactions = transactions,
            duplicateClusters = duplicateClusters,
            issues = issues,
            balanceSummary = BalanceReconciliationSummary(
                legacyPaymentsCount = payments.size,
                legacyCustomItemsCount = customSchedules.size,
                prePaymentsExpectedHalalas = preExpectedHalalas,
                prePaymentsCollectedHalalas = preCollectedHalalas,
                prePaymentsRemainingHalalas = preRemaining,
                unmaterializedCustomItemsHalalas = unmaterializedCustomHalalas,
                postMigratedFromPaymentsExpectedHalalas = totalLegacyDerivedExpected,
                postMigratedFromPaymentsCollectedHalalas = totalLegacyDerivedCollected,
                postMigratedFromPaymentsRemainingHalalas = postLegacyRemaining,
                postTotalExpectedIncludingMissingCustomHalalas = totalLegacyDerivedExpected + unmaterializedCustomHalalas,
                isLegacyPaymentsBalanceExactMatch = exactMatch,
                confirmedLegacyExpectedHalalas = metrics.confirmedLegacyExpectedHalalas,
                confirmedBackfilledExpectedHalalas = metrics.confirmedBackfilledExpectedHalalas,
                allocatedCollectedHalalas = metrics.allocatedConfirmedCollectedHalalas + metrics.allocatedReviewOrCancelledCollectedHalalas,
                unallocatedCollectedHalalas = metrics.unallocatedCollectedHalalas,
                totalActualCollectedHalalas = metrics.totalCollectedHalalas,
                confirmedRemainingHalalas = metrics.totalRemainingActiveHalalas,
                confirmedOverdueHalalas = metrics.totalOverdueBalanceHalalas,
                pendingReviewExpectedHalalas = metrics.pendingReviewExpectedHalalas,
                cancelledExpectedHalalas = metrics.totalCancelledHalalas,
                backfilledInstallmentsCount = backfilledCount,
                pendingReviewInstallmentsCount = metrics.pendingReviewCount,
                unallocatedTransactionsCount = transactions.count {
                    it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_HISTORICAL ||
                        it.allocationStatus == CollectionAllocationStatus.UNALLOCATED_REVIEW
                },
                partialSingleRowCount = installments.count { it.status == InstallmentStatus.PARTIALLY_PAID },
                skippedPostEvictionCount = skippedPostEvictionCount,
                skippedNonContractContactCount = skippedNonContractContactCount
            )
        )
    }

    private fun containsWaiverOrSettlementKeyword(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        return WAIVER_OR_SETTLEMENT_KEYWORDS.any { lower.contains(it) }
    }

    private fun containsPartialKeyword(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        return PARTIAL_KEYWORDS.any { lower.contains(it) }
    }
}
