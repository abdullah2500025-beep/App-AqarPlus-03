package com.example.domain.payments

import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentMethod
import java.math.BigDecimal

/**
 * Lifecycle status of a scheduled rent or fee installment (التزام مجدول).
 *
 * Strictly distinct from collected payment receipts:
 * - [SCHEDULED]: Future due date, 0 halalas collected.
 * - [DUE]: Due today (in device default timezone), 0 halalas collected.
 * - [OVERDUE]: Past due date, 0 halalas collected.
 * - [PARTIALLY_PAID]: 0 < collected < expected. Remains PARTIALLY_PAID even if past due;
 *   remaining unpaid balance contributes to overdue arrears when dueDate < today.
 * - [PAID]: collected >= expected (> 0). Never automatically reverted by date ticks.
 * - [CANCELLED]: Cancelled due to contract termination/edit; preserved in audit history.
 */
enum class InstallmentStatus(val arabicLabel: String, val englishLabel: String) {
    SCHEDULED("مجدولة", "Scheduled"),
    DUE("مستحقة اليوم", "Due Today"),
    OVERDUE("متأخرة", "Overdue"),
    PARTIALLY_PAID("مدفوعة جزئياً", "Partially Paid"),
    PAID("مسددة", "Paid"),
    CANCELLED("ملغاة", "Cancelled")
}

enum class InstallmentApprovalState(val arabicLabel: String, val englishLabel: String) {
    CONFIRMED("مؤكد", "Confirmed"),
    PENDING_REVIEW("بانتظار المراجعة", "Pending Review")
}

enum class InstallmentOriginType(val arabicLabel: String, val englishLabel: String) {
    LEGACY_PAYMENT("سجل دفعة سابق", "Legacy Payment"),
    LEGACY_CUSTOM_SCHEDULE("جدولة مخصصة سابقة", "Legacy Custom Schedule"),
    MIGRATION_BACKFILL("استكمال أقساط تلقائي", "Migration Backfill"),
    NEW_SCHEDULE("جدولة جديدة", "New Schedule"),
    MANUAL("إدخال يدوي", "Manual")
}

enum class CollectionAllocationStatus(val arabicLabel: String, val englishLabel: String) {
    ALLOCATED("مخصص لقسط", "Allocated"),
    UNALLOCATED_HISTORICAL("تحصيل تاريخي غير مخصص", "Unallocated Historical"),
    UNALLOCATED_REVIEW("تحصيل غير مخصص للمراجعة", "Unallocated Review"),
    REVERSED("تحصيل معكوس", "Reversed")
}

/**
 * Clarifies whether an input rent figure represents a single installment or full contract total.
 */
enum class ScheduleAmountMode {
    PER_INSTALLMENT,
    TOTAL_CONTRACT
}

/**
 * Controls how partial trailing periods at the end of a contract are handled.
 */
enum class PartialFinalInstallmentPolicy {
    /** Do not add an extra installment if remaining days form less than one full cycle period. */
    EXCLUDE_PARTIAL_TAIL,
    /** Add an extra pro-rated final installment proportional to covered lease days. */
    PRORATE_BY_DAYS,
    /** Add an extra full-period installment if any lease days extend past the last full cycle. */
    INCLUDE_FULL_PERIOD
}

/**
 * Explicit policy controlling overpayment protection on a single installment.
 */
enum class OverpaymentHandlingPolicy {
    /** Strictly reject any collection exceeding the installment remaining balance. */
    REJECT,
    /** Reject unless caller supplies explicit approval and adjustment note; never auto-spill to other installments. */
    REQUIRE_EXPLICIT_APPROVAL
}

data class CustomInstallmentSpec(
    val dueDateMillis: Long,
    val amountHalalas: Long,
    val label: String = "",
    val category: PaymentCategory = PaymentCategory.RENT
)

data class ScheduleGenerationRequest(
    val scheduleKey: String,
    val tenantId: Long,
    val leaseGroupId: Long? = null,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val tenantNameSnapshot: String,
    val propertyNameSnapshot: String = "",
    val unitNumberSnapshot: String = "",
    val leaseStartMillis: Long,
    val leaseEndMillis: Long,
    val cycle: PaymentCycle,
    val amountHalalas: Long,
    val amountMode: ScheduleAmountMode = ScheduleAmountMode.PER_INSTALLMENT,
    val partialFinalPolicy: PartialFinalInstallmentPolicy = PartialFinalInstallmentPolicy.EXCLUDE_PARTIAL_TAIL,
    val firstDueDateMillis: Long? = null,
    val allowHistoricalDates: Boolean = true,
    val customItems: List<CustomInstallmentSpec> = emptyList(),
    val brokerageFeeHalalas: Long = 0L,
    val languageCode: String = "ar",
    val today: RiyadhDate = RiyadhDate.today()
)

data class PaymentScheduleRecord(
    val scheduleId: Long = 0L,
    val scheduleKey: String,
    val tenantId: Long,
    val leaseGroupId: Long? = null,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val cycle: PaymentCycle,
    val leaseStartMillis: Long,
    val leaseEndMillis: Long,
    val baseAmountHalalas: Long,
    val amountMode: ScheduleAmountMode,
    val anchorDayOfMonth: Int,
    val totalScheduledHalalas: Long,
    val isActive: Boolean = true,
    val version: Int = 1,
    val planSequence: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = createdAtMillis,
    val sourceOrigin: InstallmentOriginType = InstallmentOriginType.NEW_SCHEDULE
)

data class ScheduledInstallmentRecord(
    val installmentId: Long = 0L,
    val installmentKey: String,
    val scheduleId: Long = 0L,
    val scheduleKey: String,
    val tenantId: Long?,
    val leaseGroupId: Long? = null,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val tenantNameSnapshot: String,
    val propertyNameSnapshot: String = "",
    val unitNumberSnapshot: String = "",
    val periodIndex: Int,
    val category: PaymentCategory = PaymentCategory.RENT,
    val title: String,
    val dueDate: RiyadhDate,
    val dueDateMillis: Long = dueDate.toStartOfDayMillis(),
    val periodStartMillis: Long = dueDateMillis,
    val periodEndMillis: Long = dueDateMillis,
    val expectedHalalas: Long,
    val collectedHalalas: Long = 0L,
    val status: InstallmentStatus = InstallmentStatus.SCHEDULED,
    val isHistorical: Boolean = false,
    val isProratedFinal: Boolean = false,
    val cancelledAtMillis: Long? = null,
    val cancellationReason: String = "",
    val legacyPaymentId: Long? = null,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val approvalState: InstallmentApprovalState = InstallmentApprovalState.CONFIRMED,
    val originType: InstallmentOriginType = InstallmentOriginType.NEW_SCHEDULE,
    val contractReferenceExpectedHalalas: Long? = null,
    val reviewReason: String = "",
    val approvedAtMillis: Long? = null,
    val approvedBy: String = ""
) {
    val isConfirmedActive: Boolean
        get() = approvalState == InstallmentApprovalState.CONFIRMED && status != InstallmentStatus.CANCELLED

    val remainingHalalas: Long
        get() = if (status == InstallmentStatus.CANCELLED) {
            0L
        } else {
            MoneyHalala.calculateRemainingHalalas(expectedHalalas, collectedHalalas)
        }

    fun isPastDue(today: RiyadhDate): Boolean {
        return isConfirmedActive &&
            status != InstallmentStatus.PAID &&
            remainingHalalas > 0L &&
            dueDate < today
    }

    fun overdueBalanceHalalas(today: RiyadhDate): Long {
        return if (isPastDue(today)) remainingHalalas else 0L
    }
}

/**
 * Independent financial collection record linked 1:1 (or null if unallocated historical)
 * to at most one scheduled installment, each preserving its original verbatim receipt number.
 */
data class CollectionTransactionRecord(
    val transactionId: Long = 0L,
    val transactionKey: String,
    val installmentId: Long? = null,
    val installmentKey: String? = null,
    val tenantId: Long?,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val receiptNumber: String,
    val amountHalalas: Long,
    val paymentMethod: PaymentMethod,
    /** Date the funds were actually received from the tenant. */
    val collectedAtMillis: Long,
    /** System timestamp when the entry was recorded in AqarPlus. */
    val recordedAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String = "",
    val notes: String = "",
    val isApprovedOverpaymentAdjustment: Boolean = false,
    val legacyPaymentId: Long? = null,
    val tenantNameSnapshot: String = "",
    val propertyNameSnapshot: String = "",
    val unitNumberSnapshot: String = "",
    val internalReferenceCode: String = "",
    val allocationStatus: CollectionAllocationStatus = CollectionAllocationStatus.ALLOCATED,
    val allocatedAtMillis: Long? = collectedAtMillis
)

data class ContractScheduleAuditEntry(
    val auditKey: String,
    val tenantId: Long,
    val scheduleKey: String,
    val actionType: String,
    val reason: String,
    val previousValuesSummary: String,
    val newValuesSummary: String,
    val recalculatedInstallmentsCount: Int,
    val preservedPaidCount: Int,
    val preservedPartialCount: Int,
    val cancelledInstallmentsCount: Int,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class GeneratedSchedulePlan(
    val schedule: PaymentScheduleRecord,
    val installments: List<ScheduledInstallmentRecord>,
    val validationErrors: List<String> = emptyList()
) {
    val isValid: Boolean
        get() = validationErrors.isEmpty()
}

data class PortfolioCollectionMetrics(
    val totalExpectedActiveHalalas: Long,
    val totalCollectedHalalas: Long,
    val totalRemainingActiveHalalas: Long,
    val totalScheduledFutureHalalas: Long,
    val totalDueTodayHalalas: Long,
    val totalOverdueBalanceHalalas: Long,
    val totalPartiallyPaidRemainingHalalas: Long,
    val totalCancelledHalalas: Long,
    val paidCount: Int,
    val partiallyPaidCount: Int,
    val dueTodayCount: Int,
    val overdueCount: Int,
    val scheduledCount: Int,
    val cancelledCount: Int,
    val confirmedLegacyExpectedHalalas: Long = 0L,
    val confirmedBackfilledExpectedHalalas: Long = 0L,
    val allocatedConfirmedCollectedHalalas: Long = 0L,
    val allocatedReviewOrCancelledCollectedHalalas: Long = 0L,
    val unallocatedCollectedHalalas: Long = 0L,
    val pendingReviewExpectedHalalas: Long = 0L,
    val pendingReviewCount: Int = 0
)
