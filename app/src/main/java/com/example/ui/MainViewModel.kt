package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.ContactExportTemplateDeleteResult
import com.example.data.local.ContactExportTemplateEntity
import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.CustomScheduleDraft
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.FormDraftEntity
import com.example.data.local.ImportBatchEntity
import com.example.data.local.ImportedAttachmentEntity
import com.example.data.local.InstallmentCollectionOperationResult
import com.example.data.local.LeadApprovalResult
import com.example.data.local.LeadSaveResult
import com.example.data.local.LeadStatus
import com.example.data.local.LeaseGroupEntity
import com.example.data.local.LeaseGroupUnitCrossRef
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionEventEntity
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.MediaBatchCopyResult
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PendingReviewConfirmationResult
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertySaveResult
import com.example.data.local.RentBasis
import com.example.data.local.ResponsiblePersonDraft
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.TenantSaveResult
import com.example.data.local.UnitEntity
import com.example.data.local.UnitSaveResult
import com.example.data.local.UnitStatus
import com.example.data.local.UserAccountEntity
import com.example.data.local.toDomain
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.OverpaymentHandlingPolicy
import com.example.domain.payments.PaymentSequenceInfo
import com.example.domain.payments.PaymentSequenceResolution
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.payments.PortfolioCollectionMetrics
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.TimeStatusRefreshHelper
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptContextResolver
import com.example.domain.receipts.ReceiptTemplateType
import com.example.domain.receipts.ResolvedReceiptContext
import com.example.domain.reports.ReportPeriodFilter
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.forms.DraftApprovalResult
import com.example.forms.DraftUpsertRequest
import com.example.localization.localizedLabel
import com.example.migration.mstodo.MsToDoImportCoordinator
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.NotificationPermissionHelper
import com.example.storage.StorageOptimizationStats
import com.example.utils.BackupArchiveExportResult
import com.example.utils.BackupInvalidPassphraseOrCorruptException
import com.example.utils.BackupManager
import com.example.utils.BackupPassphraseRequiredException
import com.example.utils.BackupRestoreInspection
import com.example.utils.BackupSizeEstimate
import com.example.utils.BackupSnapshot
import com.example.utils.ComprehensiveExcelReportGenerator
import com.example.utils.ComprehensivePdfReportGenerator
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import com.example.ui.screens.PaymentReversalFeedbackBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class HeroPeriodKind {
    WEEKLY,
    MONTHLY,
    YEARLY
}

@Immutable
data class HeroPeriodChartBucket(
    val index: Int,
    val labelAr: String,
    val labelEn: String,
    val startMillis: Long,
    val endMillis: Long,
    val collectedTotal: Double,
    val rentCollected: Double,
    val nonRentCollected: Double,
    val pendingAmount: Double,
    val paidCount: Int,
    val dueCount: Int
)

@Immutable
data class HeroPeriodStats(
    val period: HeroPeriodKind,
    val startMillis: Long,
    val endMillis: Long,
    val collectedTotal: Double,
    val rentCollected: Double,
    val nonRentCollected: Double,
    val pendingAmount: Double,
    val paidCount: Int,
    val dueCount: Int,
    val buckets: List<HeroPeriodChartBucket>
)

data class HeroPortfolioSummary(
    val deduplicatedPayments: List<PaymentEntity>,
    val weekStats: HeroPeriodStats,
    val monthStats: HeroPeriodStats,
    val yearStats: HeroPeriodStats,
    val totalCollected: Double,
    val totalPending: Double,
    val totalOverdue: Double,
    val overdueCount: Int,
    val totalBrokerageFees: Double,
    val totalCancellationFees: Double
)

object HeroDashboardStatsCalculator {

    private val VALID_DIRECT_COLLECTION_STATUSES = setOf(
        CollectionAllocationStatus.ALLOCATED.name,
        CollectionAllocationStatus.UNALLOCATED_REVIEW.name
    )

    fun isRentCategory(category: PaymentCategory): Boolean = when (category) {
        PaymentCategory.RENT,
        PaymentCategory.ADVANCE,
        PaymentCategory.DEBT -> true
        PaymentCategory.SECURITY_DEPOSIT,
        PaymentCategory.BROKERAGE_FEE,
        PaymentCategory.CANCELLATION_FEE,
        PaymentCategory.OTHER_FEE -> false
    }

    fun deduplicatePayments(payments: List<PaymentEntity>): List<PaymentEntity> {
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

    fun deduplicateUnlinkedCollections(
        collections: List<PaymentCollectionTransactionEntity>
    ): List<PaymentCollectionTransactionEntity> {
        if (collections.isEmpty()) return emptyList()
        val seen = LinkedHashMap<String, PaymentCollectionTransactionEntity>(collections.size)
        collections.forEach { tx ->
            if (tx.legacyPaymentId != null) return@forEach
            if (tx.amountHalalas <= 0L) return@forEach
            if (tx.allocationStatus !in VALID_DIRECT_COLLECTION_STATUSES) return@forEach
            val key = if (tx.id > 0L) {
                "id:${tx.id}"
            } else {
                "tx:${tx.transactionKey.trim()}|${tx.installmentId}|${tx.collectedAtMillis}|${tx.amountHalalas}"
            }
            seen.putIfAbsent(key, tx)
        }
        return seen.values.toList()
    }

    /** Saturday-first 7-day local week bounds `[satStart, nextSatStart)` matching app calendar convention. */
    fun weekBounds(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val daysSinceSaturday = get(Calendar.DAY_OF_WEEK) % 7
            add(Calendar.DAY_OF_MONTH, -daysSinceSaturday)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 7)
        val end = cal.timeInMillis
        return start to end
    }

    /** Local calendar month bounds `[day1 00:00:00.000, nextMonthDay1 00:00:00.000)`. */
    fun monthBounds(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        val end = cal.timeInMillis
        return start to end
    }

    /** Local calendar year bounds `[Jan1 00:00:00.000, nextJan1 00:00:00.000)`. */
    fun yearBounds(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.YEAR, 1)
        val end = cal.timeInMillis
        return start to end
    }

    fun computePeriodStats(
        period: HeroPeriodKind,
        payments: List<PaymentEntity>,
        collections: List<PaymentCollectionTransactionEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): HeroPeriodStats {
        val dedupPayments = deduplicatePayments(payments)
        val unlinkedCollections = deduplicateUnlinkedCollections(collections)

        val (periodStart, periodEnd) = when (period) {
            HeroPeriodKind.WEEKLY -> weekBounds(nowMillis, timeZone)
            HeroPeriodKind.MONTHLY -> monthBounds(nowMillis, timeZone)
            HeroPeriodKind.YEARLY -> yearBounds(nowMillis, timeZone)
        }

        val rawBuckets = buildEmptyBuckets(period, periodStart, periodEnd, timeZone)
        val bucketCollected = DoubleArray(rawBuckets.size)
        val bucketRentCollected = DoubleArray(rawBuckets.size)
        val bucketNonRentCollected = DoubleArray(rawBuckets.size)
        val bucketPending = DoubleArray(rawBuckets.size)
        val bucketPaidCount = IntArray(rawBuckets.size)
        val bucketDueCount = IntArray(rawBuckets.size)

        var totalCollected = 0.0
        var rentCollected = 0.0
        var nonRentCollected = 0.0
        var totalPending = 0.0
        var paidCount = 0
        var dueCount = 0

        fun findBucketIndex(ts: Long): Int {
            if (ts !in periodStart until periodEnd) return -1
            for (i in rawBuckets.indices) {
                if (ts >= rawBuckets[i].firstStart && ts < rawBuckets[i].firstEnd) {
                    return i
                }
            }
            return -1
        }

        dedupPayments.forEach { payment ->
            val amt = payment.amount.coerceAtLeast(0.0)
            if (payment.statusEnum == PaymentStatus.PAID) {
                val effectiveTs = payment.paidDateMillis ?: payment.dueDateMillis
                val bIdx = findBucketIndex(effectiveTs)
                if (bIdx >= 0) {
                    totalCollected += amt
                    paidCount++
                    bucketCollected[bIdx] += amt
                    bucketPaidCount[bIdx]++
                    if (isRentCategory(payment.categoryEnum)) {
                        rentCollected += amt
                        bucketRentCollected[bIdx] += amt
                    } else {
                        nonRentCollected += amt
                        bucketNonRentCollected[bIdx] += amt
                    }
                }
            } else {
                val bIdx = findBucketIndex(payment.dueDateMillis)
                if (bIdx >= 0) {
                    totalPending += amt
                    dueCount++
                    bucketPending[bIdx] += amt
                    bucketDueCount[bIdx]++
                }
            }
        }

        unlinkedCollections.forEach { tx ->
            val amt = MoneyHalala.toDisplayDouble(tx.amountHalalas).coerceAtLeast(0.0)
            val bIdx = findBucketIndex(tx.collectedAtMillis)
            if (bIdx >= 0 && amt > 0.0) {
                totalCollected += amt
                rentCollected += amt
                paidCount++
                bucketCollected[bIdx] += amt
                bucketRentCollected[bIdx] += amt
                bucketPaidCount[bIdx]++
            }
        }

        val finalBuckets = rawBuckets.mapIndexed { idx, spec ->
            HeroPeriodChartBucket(
                index = idx,
                labelAr = spec.labelAr,
                labelEn = spec.labelEn,
                startMillis = spec.firstStart,
                endMillis = spec.firstEnd,
                collectedTotal = bucketCollected[idx],
                rentCollected = bucketRentCollected[idx],
                nonRentCollected = bucketNonRentCollected[idx],
                pendingAmount = bucketPending[idx],
                paidCount = bucketPaidCount[idx],
                dueCount = bucketDueCount[idx]
            )
        }

        return HeroPeriodStats(
            period = period,
            startMillis = periodStart,
            endMillis = periodEnd,
            collectedTotal = totalCollected,
            rentCollected = rentCollected,
            nonRentCollected = nonRentCollected,
            pendingAmount = totalPending,
            paidCount = paidCount,
            dueCount = dueCount,
            buckets = finalBuckets
        )
    }

    fun computePortfolioSummary(
        payments: List<PaymentEntity>,
        collections: List<PaymentCollectionTransactionEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): HeroPortfolioSummary {
        val dedupPayments = deduplicatePayments(payments)
        val unlinkedCollections = deduplicateUnlinkedCollections(collections)

        val weekStats = computePeriodStats(HeroPeriodKind.WEEKLY, dedupPayments, unlinkedCollections, nowMillis, timeZone)
        val monthStats = computePeriodStats(HeroPeriodKind.MONTHLY, dedupPayments, unlinkedCollections, nowMillis, timeZone)
        val yearStats = computePeriodStats(HeroPeriodKind.YEARLY, dedupPayments, unlinkedCollections, nowMillis, timeZone)

        val todayRiyadh = RiyadhDate.fromEpochMillis(nowMillis)
        fun isEffectivelyOverdue(payment: PaymentEntity): Boolean =
            payment.statusEnum == PaymentStatus.OVERDUE ||
                (payment.statusEnum != PaymentStatus.PAID &&
                    RiyadhDate.fromEpochMillis(payment.dueDateMillis) < todayRiyadh)

        val paidPayments = dedupPayments.filter { it.statusEnum == PaymentStatus.PAID }
        val overduePayments = dedupPayments.filter { isEffectivelyOverdue(it) }
        val pendingPayments = dedupPayments.filter { it.statusEnum != PaymentStatus.PAID && !isEffectivelyOverdue(it) }

        val totalCollected = paidPayments.sumOf { it.amount } +
            unlinkedCollections.sumOf { MoneyHalala.toDisplayDouble(it.amountHalalas) }
        val totalPending = pendingPayments.sumOf { it.amount }
        val totalOverdue = overduePayments.sumOf { it.amount }

        return HeroPortfolioSummary(
            deduplicatedPayments = dedupPayments,
            weekStats = weekStats,
            monthStats = monthStats,
            yearStats = yearStats,
            totalCollected = totalCollected,
            totalPending = totalPending,
            totalOverdue = totalOverdue,
            overdueCount = overduePayments.size,
            totalBrokerageFees = paidPayments.filter { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }.sumOf { it.amount },
            totalCancellationFees = paidPayments.filter { it.categoryEnum == PaymentCategory.CANCELLATION_FEE }.sumOf { it.amount }
        )
    }

    private data class BucketSpec(
        val labelAr: String,
        val labelEn: String,
        val firstStart: Long,
        val firstEnd: Long
    )

    private fun buildEmptyBuckets(
        period: HeroPeriodKind,
        periodStart: Long,
        periodEnd: Long,
        timeZone: TimeZone
    ): List<BucketSpec> {
        val cal = Calendar.getInstance(timeZone)
        return when (period) {
            HeroPeriodKind.WEEKLY -> {
                val arLabels = listOf("السبت", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")
                val enLabels = listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")
                cal.timeInMillis = periodStart
                List(7) { i ->
                    val s = cal.timeInMillis
                    cal.add(Calendar.DAY_OF_MONTH, 1)
                    val e = cal.timeInMillis.coerceAtMost(periodEnd)
                    BucketSpec(arLabels[i], enLabels[i], s, e)
                }
            }
            HeroPeriodKind.MONTHLY -> {
                val sliceBounds = listOf(1 to 8, 8 to 15, 15 to 22)
                val arLabels = listOf("١-٧", "٨-١٤", "١٥-٢١", "٢٢-نهاية")
                val enLabels = listOf("1-7", "8-14", "15-21", "22-End")
                buildList {
                    sliceBounds.forEachIndexed { idx, (startDay, endDay) ->
                        cal.timeInMillis = periodStart
                        cal.set(Calendar.DAY_OF_MONTH, startDay)
                        val s = cal.timeInMillis
                        cal.set(Calendar.DAY_OF_MONTH, endDay)
                        val e = cal.timeInMillis.coerceAtMost(periodEnd)
                        add(BucketSpec(arLabels[idx], enLabels[idx], s, e))
                    }
                    cal.timeInMillis = periodStart
                    cal.set(Calendar.DAY_OF_MONTH, 22)
                    add(BucketSpec(arLabels[3], enLabels[3], cal.timeInMillis, periodEnd))
                }
            }
            HeroPeriodKind.YEARLY -> {
                val arLabels = listOf(
                    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
                    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
                )
                val enLabels = listOf(
                    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
                    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
                )
                cal.timeInMillis = periodStart
                List(12) { i ->
                    val s = cal.timeInMillis
                    cal.add(Calendar.MONTH, 1)
                    val e = cal.timeInMillis.coerceAtMost(periodEnd)
                    BucketSpec(arLabels[i], enLabels[i], s, e)
                }
            }
        }
    }
}

@Immutable
data class DashboardMetrics(
    val totalProperties: Int = 0,
    val totalUnits: Int = 0,
    val leasableUnits: Int = 0,
    val occupiedUnits: Int = 0,
    val vacantUnits: Int = 0,
    val maintenanceUnits: Int = 0,
    val notEligibleUnits: Int = 0,
    val occupancyRate: Float = 0f,
    val totalCollected: Double = 0.0,
    val totalPending: Double = 0.0,
    val totalOverdue: Double = 0.0,
    val monthlyCollected: Double = 0.0,
    val monthlyDueOrOverdue: Double = 0.0,
    val weeklyCollected: Double = 0.0,
    val weeklyDueOrOverdue: Double = 0.0,
    val yearlyCollected: Double = 0.0,
    val yearlyDueOrOverdue: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val monthlyExpenses: Double = 0.0,
    val pendingExpenses: Double = 0.0,
    val netProfit: Double = 0.0,
    val expectedTotalCollections: Double = 0.0,
    val totalBrokerageFees: Double = 0.0,
    val totalCancellationFees: Double = 0.0,
    val activeTenantsCount: Int = 0,
    val expiringSoonContractsCount: Int = 0,
    val expiredContractsCount: Int = 0,
    val overduePaymentsCount: Int = 0,
    val notificationsBadgeCount: Int = 0
)

data class ExportedFileInfo(
    val file: File,
    val mimeType: String,
    val title: String,
    val formatLabel: String,
    val shareMessage: String,
    val emailSubject: String = title,
    val emailBody: String = "",
    val recipientEmail: String = ""
)

@Immutable
sealed class InstallmentOperationState {
    data object Idle : InstallmentOperationState()
    data object Loading : InstallmentOperationState()
    data class Success(
        val operation: String,
        val message: String,
        val timestampMillis: Long = System.currentTimeMillis()
    ) : InstallmentOperationState()

    data class Error(
        val operation: String,
        val code: String,
        val message: String,
        val timestampMillis: Long = System.currentTimeMillis()
    ) : InstallmentOperationState()
}

@Immutable
data class ThemeAppearanceState(
    val themeMode: String = CompanySettings().themeMode,
    val useDynamicColor: Boolean = CompanySettings().useDynamicColor,
    val themeKey: String = CompanySettings().themeKey,
    val languageCode: String = CompanySettings().languageCode,
    val appFontKey: String = CompanySettings().appFontKey,
    val customFontPath: String = CompanySettings().customFontPath,
    val fontScale: Float = CompanySettings().fontScale,
    val isLoaded: Boolean = false
)

@Immutable
data class BackupProgressState(
    val isActive: Boolean = false,
    val isRestore: Boolean = false,
    val progressFraction: Float = 0f,
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val processedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val stageAr: String = "",
    val stageEn: String = ""
)

@Immutable
data class MainUiState(
    val isReady: Boolean = false,
    val isUnlocked: Boolean = false,
    val pinError: String? = null,
    val properties: List<PropertyEntity> = emptyList(),
    val units: List<UnitEntity> = emptyList(),
    val tenants: List<TenantEntity> = emptyList(),
    val customSchedules: List<CustomScheduleItemEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val marketingOffers: List<MarketingOfferEntity> = emptyList(),
    val marketingLeads: List<MarketingLeadEntity> = emptyList(),
    val tasks: List<TaskEventEntity> = emptyList(),
    val communicationTemplates: List<CommunicationTemplateEntity> = emptyList(),
    val contactExportTemplates: List<ContactExportTemplateEntity> = emptyList(),
    val userAccounts: List<UserAccountEntity> = emptyList(),
    val notificationLogs: List<NotificationLogEntity> = emptyList(),
    val leaseGroups: List<LeaseGroupEntity> = emptyList(),
    val leaseGroupUnits: List<LeaseGroupUnitCrossRef> = emptyList(),
    val personUnitRoles: List<PersonUnitRoleEntity> = emptyList(),
    val importedAttachments: List<ImportedAttachmentEntity> = emptyList(),
    val importBatches: List<ImportBatchEntity> = emptyList(),
    val activeDrafts: List<FormDraftEntity> = emptyList(),
    val legalActions: List<LegalActionEntity> = emptyList(),
    val legalActionEvents: List<LegalActionEventEntity> = emptyList(),
    val settings: CompanySettings = CompanySettings(),
    val metrics: DashboardMetrics = DashboardMetrics(),
    val isExporting: Boolean = false,
    val paymentSchedules: List<PaymentScheduleEntity> = emptyList(),
    val scheduledInstallments: List<ScheduledInstallmentEntity> = emptyList(),
    val paymentCollectionTransactions: List<PaymentCollectionTransactionEntity> = emptyList(),
    val contractScheduleAuditLogs: List<ContractScheduleAuditLogEntity> = emptyList(),
    val portfolioCollectionMetrics: PortfolioCollectionMetrics = PortfolioCollectionMetrics(
        totalExpectedActiveHalalas = 0L,
        totalCollectedHalalas = 0L,
        totalRemainingActiveHalalas = 0L,
        totalScheduledFutureHalalas = 0L,
        totalDueTodayHalalas = 0L,
        totalOverdueBalanceHalalas = 0L,
        totalPartiallyPaidRemainingHalalas = 0L,
        totalCancelledHalalas = 0L,
        paidCount = 0,
        partiallyPaidCount = 0,
        dueTodayCount = 0,
        overdueCount = 0,
        scheduledCount = 0,
        cancelledCount = 0
    ),
    val installmentOperationState: InstallmentOperationState = InstallmentOperationState.Idle,
    val paymentSequenceResolution: PaymentSequenceResolution = PaymentSequenceResolution(
        paymentSequenceById = emptyMap(),
        installmentSequenceById = emptyMap(),
        collectionSequenceById = emptyMap(),
        tenantProgressById = emptyMap()
    )
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    private val repository = PropertyRepository(application, database, settingsStore)

    val msToDoCoordinator = MsToDoImportCoordinator(
        context = application,
        database = database,
        scope = viewModelScope,
        languageProvider = { uiState.value.settings.languageCode }
    ) {
        val s = uiState.value
        Triple(s.properties, s.units, s.tenants)
    }

    private val _isUnlocked = MutableStateFlow(false)
    private val _pinError = MutableStateFlow<String?>(null)
    private val _isExporting = MutableStateFlow(false)
    private val _exportedFileSheet = MutableStateFlow<ExportedFileInfo?>(null)
    val exportedFileSheet: StateFlow<ExportedFileInfo?> = _exportedFileSheet

    private val _installmentOperationState = MutableStateFlow<InstallmentOperationState>(InstallmentOperationState.Idle)
    val installmentOperationState: StateFlow<InstallmentOperationState> = _installmentOperationState.asStateFlow()
    private val installmentOperationLock = AtomicBoolean(false)
    private val activeReversalPaymentIds = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    private var _pendingLegacyBackupFile: File? = null
    private val _pendingLegacyBackupRestore = MutableStateFlow<BackupRestoreInspection?>(null)
    val pendingLegacyBackupRestore: StateFlow<BackupRestoreInspection?> = _pendingLegacyBackupRestore

    private var _pendingEncryptedBackupFile: File? = null
    private val _pendingEncryptedRestorePrompt = MutableStateFlow(false)
    val pendingEncryptedRestorePrompt: StateFlow<Boolean> = _pendingEncryptedRestorePrompt.asStateFlow()

    private val _storageOptimizationStats = MutableStateFlow(StorageOptimizationStats())
    val storageOptimizationStats: StateFlow<StorageOptimizationStats> = _storageOptimizationStats.asStateFlow()

    private val _backupSizeEstimate = MutableStateFlow<BackupSizeEstimate?>(null)
    val backupSizeEstimate: StateFlow<BackupSizeEstimate?> = _backupSizeEstimate.asStateFlow()

    private val _lastBackupExportResult = MutableStateFlow<BackupArchiveExportResult?>(null)
    val lastBackupExportResult: StateFlow<BackupArchiveExportResult?> = _lastBackupExportResult.asStateFlow()

    private val backupOperationLock = AtomicBoolean(false)
    private val _backupProgress = MutableStateFlow(BackupProgressState())
    val backupProgress: StateFlow<BackupProgressState> = _backupProgress.asStateFlow()

    private val _backupErrorMessage = MutableStateFlow<String?>(null)
    val backupErrorMessage: StateFlow<String?> = _backupErrorMessage.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage = _toastMessage.asSharedFlow()

    val themeAppearanceState: StateFlow<ThemeAppearanceState> = repository.companySettings
        .catch { emit(CompanySettings()) }
        .map { s ->
            ThemeAppearanceState(
                themeMode = s.themeMode,
                useDynamicColor = s.useDynamicColor,
                themeKey = s.themeKey,
                languageCode = s.languageCode,
                appFontKey = s.appFontKey,
                customFontPath = s.customFontPath,
                fontScale = s.fontScale,
                isLoaded = true
            )
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ThemeAppearanceState()
        )

    private fun lang(): String = uiState.value.settings.languageCode
    private fun isEn(): Boolean = lang() == "en"
    private fun m(ar: String, en: String): String = if (isEn()) en else ar

    private var midnightRefreshJob: Job? = null
    private var timeChangeReceiverRegistered = false
    private var lifecycleCallbacksRegistered = false

    private val systemTimeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_TIME_CHANGED ||
                action == Intent.ACTION_TIMEZONE_CHANGED ||
                action == Intent.ACTION_DATE_CHANGED
            ) {
                refreshFinancialStatusesAndReschedule(
                    triggerSource = "system_broadcast_$action",
                    forceRefresh = true,
                    resyncNotifications = true
                )
                restartMidnightWatcher()
            }
        }
    }

    private val appLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) {
            if (activity.javaClass.name == "com.example.MainActivity") {
                refreshFinancialStatusesAndReschedule(
                    triggerSource = "app_resume",
                    forceRefresh = false,
                    resyncNotifications = false
                )
                restartMidnightWatcher()
            }
        }
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    init {
        val app = getApplication<Application>()
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
            }
            ContextCompat.registerReceiver(
                app,
                systemTimeChangeReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            timeChangeReceiverRegistered = true
        }
        runCatching {
            app.registerActivityLifecycleCallbacks(appLifecycleCallbacks)
            lifecycleCallbacksRegistered = true
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val initialSettings = repository.companySettings.first()
                if (initialSettings.hasCompletedOnboarding && !initialSettings.pinEnabled) {
                    _isUnlocked.value = true
                }
                LocalNotificationScheduler.ensurePeriodicWork(app)
                repository.reclassifyLegacyFeeBondsSafely()
                LocalNotificationScheduler.refreshFinancialStatusesOnly(
                    context = app,
                    triggerSource = "app_init",
                    database = database,
                    scheduleMidnightAlarm = true,
                    ensurePeriodicWork = true,
                    forceRefresh = true
                )
                repository.seedDefaultTemplatesIfEmpty(initialSettings.languageCode)
                repository.seedDefaultContactExportTemplateIfEmpty(initialSettings.languageCode)
                if (initialSettings.hasCompletedOnboarding) {
                    LocalNotificationScheduler.syncAndDispatch(
                        context = app,
                        triggerSource = "app_init",
                        skipTimeStatusRefresh = true
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep initialization resilient so uiState can still emit safely.
            }
        }
        restartMidnightWatcher()
    }

    fun refreshFinancialStatusesAndReschedule(
        triggerSource: String = "manual",
        forceRefresh: Boolean = false,
        resyncNotifications: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val app = getApplication<Application>()
                LocalNotificationScheduler.refreshFinancialStatusesOnly(
                    context = app,
                    triggerSource = triggerSource,
                    database = database,
                    scheduleMidnightAlarm = true,
                    ensurePeriodicWork = true,
                    forceRefresh = forceRefresh
                )
                if (resyncNotifications) {
                    val currentSettings = repository.companySettings.first()
                    if (currentSettings.hasCompletedOnboarding) {
                        LocalNotificationScheduler.syncAndDispatch(
                            context = app,
                            triggerSource = triggerSource,
                            database = database,
                            settingsStore = settingsStore,
                            skipTimeStatusRefresh = true
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep background catch-up resilient.
            }
        }
    }

    private fun restartMidnightWatcher() {
        midnightRefreshJob?.cancel()
        midnightRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val now = System.currentTimeMillis()
                val nextMidnight = RiyadhDate.nextMidnightMillis(now)
                val waitMillis = (nextMidnight - now).coerceAtLeast(1_000L)
                delay(waitMillis)
                val afterWake = System.currentTimeMillis()
                runCatching {
                    LocalNotificationScheduler.refreshFinancialStatusesOnly(
                        context = getApplication(),
                        triggerSource = "in_app_midnight",
                        nowMillis = afterWake,
                        database = database,
                        scheduleMidnightAlarm = true,
                        ensurePeriodicWork = true,
                        forceRefresh = true
                    )
                }
            }
        }
    }

    override fun onCleared() {
        midnightRefreshJob?.cancel()
        val app = getApplication<Application>()
        if (timeChangeReceiverRegistered) {
            runCatching { app.unregisterReceiver(systemTimeChangeReceiver) }
            timeChangeReceiverRegistered = false
        }
        if (lifecycleCallbacksRegistered) {
            runCatching { app.unregisterActivityLifecycleCallbacks(appLifecycleCallbacks) }
            lifecycleCallbacksRegistered = false
        }
        super.onCleared()
    }

    private fun triggerNotificationResync(
        cancelPrefixes: List<String> = emptyList(),
        triggerSource: String = "mutation"
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            if (cancelPrefixes.isNotEmpty()) {
                LocalNotificationScheduler.cancelNotificationsForPrefixes(
                    context = app,
                    prefixes = cancelPrefixes,
                    database = database
                )
            }
            LocalNotificationScheduler.syncAndDispatch(
                context = app,
                triggerSource = triggerSource
            )
        }
    }

    private data class MigrationDataQuint(
        val leaseGroups: List<LeaseGroupEntity>,
        val leaseGroupUnits: List<LeaseGroupUnitCrossRef>,
        val personUnitRoles: List<PersonUnitRoleEntity>,
        val importedAttachments: List<ImportedAttachmentEntity>,
        val importBatches: List<ImportBatchEntity>,
        val activeDrafts: List<FormDraftEntity>
    )

    private val migrationDataFlow = combine(
        repository.leaseGroups,
        repository.leaseGroupUnits,
        repository.personUnitRoles,
        repository.importedAttachments,
        repository.importBatches,
        repository.activeDrafts
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        MigrationDataQuint(
            leaseGroups = values[0] as List<LeaseGroupEntity>,
            leaseGroupUnits = values[1] as List<LeaseGroupUnitCrossRef>,
            personUnitRoles = values[2] as List<PersonUnitRoleEntity>,
            importedAttachments = values[3] as List<ImportedAttachmentEntity>,
            importBatches = values[4] as List<ImportBatchEntity>,
            activeDrafts = values[5] as List<FormDraftEntity>
        )
    }

    private data class ExtraDataHex(
        val tasks: List<TaskEventEntity>,
        val templates: List<CommunicationTemplateEntity>,
        val contactExportTemplates: List<ContactExportTemplateEntity>,
        val users: List<UserAccountEntity>,
        val leads: List<MarketingLeadEntity>,
        val notificationLogs: List<NotificationLogEntity>,
        val migration: MigrationDataQuint,
        val legalActions: List<LegalActionEntity>,
        val legalActionEvents: List<LegalActionEventEntity>
    )

    private val extraBaseFlow = combine(
        repository.tasks,
        repository.communicationTemplates,
        repository.userAccounts,
        repository.marketingLeads,
        repository.notificationLogs
    ) { tasks, templates, users, leads, logs ->
        listOf(tasks, templates, users, leads, logs)
    }

    @Suppress("UNCHECKED_CAST")
    private val extraDataFlow = combine(
        extraBaseFlow,
        migrationDataFlow,
        repository.legalActions,
        repository.legalActionEvents,
        repository.contactExportTemplates
    ) { base, migration, legalActions, legalActionEvents, contactExportTemplates ->
        ExtraDataHex(
            tasks = base[0] as List<TaskEventEntity>,
            templates = base[1] as List<CommunicationTemplateEntity>,
            contactExportTemplates = contactExportTemplates,
            users = base[2] as List<UserAccountEntity>,
            leads = base[3] as List<MarketingLeadEntity>,
            notificationLogs = base[4] as List<NotificationLogEntity>,
            migration = migration,
            legalActions = legalActions,
            legalActionEvents = legalActionEvents
        )
    }

    private data class ScheduleDataQuad(
        val paymentSchedules: List<PaymentScheduleEntity>,
        val scheduledInstallments: List<ScheduledInstallmentEntity>,
        val paymentCollectionTransactions: List<PaymentCollectionTransactionEntity>,
        val contractScheduleAuditLogs: List<ContractScheduleAuditLogEntity>
    )

    private val scheduleDataFlow = combine(
        repository.paymentSchedules,
        repository.scheduledInstallments,
        repository.paymentCollectionTransactions,
        repository.contractScheduleAuditLogs
    ) { schedules, installments, transactions, auditLogs ->
        ScheduleDataQuad(
            paymentSchedules = schedules,
            scheduledInstallments = installments,
            paymentCollectionTransactions = transactions,
            contractScheduleAuditLogs = auditLogs
        )
    }

    private val uiControlFlow = combine(
        _isExporting,
        _installmentOperationState,
        TimeStatusRefreshHelper.refreshStateFlow
    ) { exporting, operationState, refreshSnapshot ->
        Triple(
            exporting,
            operationState,
            "${refreshSnapshot.sequence}:${refreshSnapshot.localDateIso}:${refreshSnapshot.timeZoneId}"
        )
    }

    private val coreDataFlow = combine(
        repository.properties,
        repository.units,
        repository.tenants,
        repository.customSchedules,
        repository.payments,
        repository.expenses,
        repository.marketingOffers,
        extraDataFlow,
        scheduleDataFlow
    ) { values ->
        val extra = values[7] as ExtraDataHex
        val v14Schedules = values[8] as ScheduleDataQuad
        @Suppress("UNCHECKED_CAST")
        CoreDataBundle(
            properties = values[0] as List<PropertyEntity>,
            units = values[1] as List<UnitEntity>,
            tenants = values[2] as List<TenantEntity>,
            customSchedules = values[3] as List<CustomScheduleItemEntity>,
            payments = values[4] as List<PaymentEntity>,
            expenses = values[5] as List<ExpenseEntity>,
            marketingOffers = values[6] as List<MarketingOfferEntity>,
            marketingLeads = extra.leads,
            tasks = extra.tasks,
            communicationTemplates = extra.templates,
            contactExportTemplates = extra.contactExportTemplates,
            userAccounts = extra.users,
            notificationLogs = extra.notificationLogs,
            leaseGroups = extra.migration.leaseGroups,
            leaseGroupUnits = extra.migration.leaseGroupUnits,
            personUnitRoles = extra.migration.personUnitRoles,
            importedAttachments = extra.migration.importedAttachments,
            importBatches = extra.migration.importBatches,
            activeDrafts = extra.migration.activeDrafts,
            legalActions = extra.legalActions,
            legalActionEvents = extra.legalActionEvents,
            paymentSchedules = v14Schedules.paymentSchedules,
            scheduledInstallments = v14Schedules.scheduledInstallments,
            paymentCollectionTransactions = v14Schedules.paymentCollectionTransactions,
            contractScheduleAuditLogs = v14Schedules.contractScheduleAuditLogs
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        coreDataFlow,
        repository.companySettings.catch { emit(CompanySettings()) },
        _isUnlocked,
        _pinError,
        uiControlFlow
    ) { bundle, settings, unlocked, pinError, controls ->
        val (exporting, installmentOpState, _) = controls
        Formatters.configure(
            dateFormatKey = settings.dateFormatPattern,
            numberFormatKey = settings.numberFormatMode,
            languageCode = settings.languageCode
        )

        val properties = bundle.properties
        val units = bundle.units
        val tenants = bundle.tenants
        val customSchedules = bundle.customSchedules
        val payments = bundle.payments
        val expenses = bundle.expenses

        val totalUnits = units.size
        val occupiedUnits = units.count { it.statusEnum == UnitStatus.OCCUPIED }
        val vacantUnits = units.count { it.statusEnum == UnitStatus.VACANT }
        val maintenanceUnits = units.count { it.statusEnum == UnitStatus.MAINTENANCE }
        val notEligibleUnits = units.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
        val leasableUnits = (totalUnits - notEligibleUnits).coerceAtLeast(0)
        val occupancyRate = if (leasableUnits > 0) {
            (occupiedUnits.toFloat() / leasableUnits.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val now = System.currentTimeMillis()
        val todayRiyadh = RiyadhDate.fromEpochMillis(now)
        val (monthStartMillis, nextMonthStartMillis) = HeroDashboardStatsCalculator.monthBounds(now)
        val portfolioSummary = HeroDashboardStatsCalculator.computePortfolioSummary(
            payments = payments,
            collections = bundle.paymentCollectionTransactions,
            nowMillis = now
        )
        val dedupPayments = portfolioSummary.deduplicatedPayments

        fun isSameMonth(millis: Long): Boolean =
            millis in monthStartMillis until nextMonthStartMillis

        val monthlyCollected = portfolioSummary.monthStats.collectedTotal
        val monthlyDueOrOverdue = portfolioSummary.monthStats.pendingAmount
        val weeklyCollected = portfolioSummary.weekStats.collectedTotal
        val weeklyDueOrOverdue = portfolioSummary.weekStats.pendingAmount
        val yearlyCollected = portfolioSummary.yearStats.collectedTotal
        val yearlyDueOrOverdue = portfolioSummary.yearStats.pendingAmount

        val paidExpenses = expenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
        val pendingExpenses = expenses.filter { it.statusEnum == ExpenseStatus.PENDING }.sumOf { it.amount }
        val totalExpenses = expenses.sumOf { it.amount }
        val monthlyExpenses = expenses
            .filter { isSameMonth(it.dateMillis) }
            .sumOf { it.amount }

        val totalCollected = portfolioSummary.totalCollected
        val totalPending = portfolioSummary.totalPending
        val totalOverdue = portfolioSummary.totalOverdue

        val thirtyDaysMillis = 30L * 86_400_000L
        val activeTenants = tenants.filter { it.isActive }
        val expiringSoonCount = activeTenants.count {
            it.leaseEndMillis >= now && (it.leaseEndMillis - now) <= thirtyDaysMillis
        }
        val expiredCount = tenants.count { !it.isActive || it.leaseEndMillis < now }

        val todayStartForBadge = com.example.notifications.NotificationPlanner.startOfDay(now)
        val rentWindowEnd = todayStartForBadge + settings.rentReminderDaysBefore.coerceIn(1, 14) * 86_400_000L
        val taskWindowEnd = todayStartForBadge + 7 * 86_400_000L
        val dueSoonPaymentsCount = dedupPayments.count {
            it.statusEnum == PaymentStatus.PENDING &&
                it.dueDateMillis in todayStartForBadge..rentWindowEnd
        }
        val dueTasksCount = bundle.tasks.count {
            !it.isCompleted && it.dueDateMillis <= taskWindowEnd
        }
        val pendingExpensesCount = expenses.count { it.statusEnum == ExpenseStatus.PENDING }
        val notificationsBadgeCount = portfolioSummary.overdueCount +
            dueSoonPaymentsCount +
            expiringSoonCount +
            dueTasksCount +
            pendingExpensesCount +
            maintenanceUnits +
            vacantUnits

        val metrics = DashboardMetrics(
            totalProperties = properties.size,
            totalUnits = totalUnits,
            leasableUnits = leasableUnits,
            occupiedUnits = occupiedUnits,
            vacantUnits = vacantUnits,
            maintenanceUnits = maintenanceUnits,
            notEligibleUnits = notEligibleUnits,
            occupancyRate = occupancyRate,
            totalCollected = totalCollected,
            totalPending = totalPending,
            totalOverdue = totalOverdue,
            monthlyCollected = monthlyCollected,
            monthlyDueOrOverdue = monthlyDueOrOverdue,
            weeklyCollected = weeklyCollected,
            weeklyDueOrOverdue = weeklyDueOrOverdue,
            yearlyCollected = yearlyCollected,
            yearlyDueOrOverdue = yearlyDueOrOverdue,
            totalExpenses = totalExpenses,
            monthlyExpenses = monthlyExpenses,
            pendingExpenses = pendingExpenses,
            netProfit = totalCollected - paidExpenses,
            expectedTotalCollections = totalPending + totalOverdue,
            totalBrokerageFees = portfolioSummary.totalBrokerageFees,
            totalCancellationFees = portfolioSummary.totalCancellationFees,
            activeTenantsCount = activeTenants.size,
            expiringSoonContractsCount = expiringSoonCount,
            expiredContractsCount = expiredCount,
            overduePaymentsCount = portfolioSummary.overdueCount,
            notificationsBadgeCount = notificationsBadgeCount
        )

        val portfolioCollectionMetrics = InstallmentStatusAutoUpdater.computePortfolioMetrics(
            installments = bundle.scheduledInstallments.map { it.toDomain() },
            transactions = bundle.paymentCollectionTransactions.map { it.toDomain() },
            today = todayRiyadh
        )
        val paymentSequenceResolution = PaymentSequenceResolver.resolve(
            payments = payments,
            schedules = bundle.paymentSchedules,
            installments = bundle.scheduledInstallments,
            collections = bundle.paymentCollectionTransactions,
            customSchedules = customSchedules
        )

        MainUiState(
            isReady = true,
            isUnlocked = unlocked,
            pinError = pinError,
            properties = properties,
            units = units,
            tenants = tenants,
            customSchedules = customSchedules,
            payments = payments,
            expenses = expenses,
            marketingOffers = bundle.marketingOffers,
            marketingLeads = bundle.marketingLeads,
            tasks = bundle.tasks,
            communicationTemplates = bundle.communicationTemplates,
            contactExportTemplates = bundle.contactExportTemplates,
            userAccounts = bundle.userAccounts,
            notificationLogs = bundle.notificationLogs,
            leaseGroups = bundle.leaseGroups,
            leaseGroupUnits = bundle.leaseGroupUnits,
            personUnitRoles = bundle.personUnitRoles,
            importedAttachments = bundle.importedAttachments,
            importBatches = bundle.importBatches,
            activeDrafts = bundle.activeDrafts,
            legalActions = bundle.legalActions,
            legalActionEvents = bundle.legalActionEvents,
            settings = settings,
            metrics = metrics,
            isExporting = exporting,
            paymentSchedules = bundle.paymentSchedules,
            scheduledInstallments = bundle.scheduledInstallments,
            paymentCollectionTransactions = bundle.paymentCollectionTransactions,
            contractScheduleAuditLogs = bundle.contractScheduleAuditLogs,
            portfolioCollectionMetrics = portfolioCollectionMetrics,
            installmentOperationState = installmentOpState,
            paymentSequenceResolution = paymentSequenceResolution
        )
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = MainUiState()
        )

    // --- Authentication / Local Security ---
    fun completeOnboarding(
        ownerName: String,
        officeName: String,
        pinEnabled: Boolean,
        pinCode: String,
        loadDemoData: Boolean
    ) {
        viewModelScope.launch {
            repository.completeOnboarding(ownerName, officeName, pinEnabled, pinCode)
            if (loadDemoData) {
                repository.seedDemoPortfolio()
            }
            _isUnlocked.value = true
            _pinError.value = null
            triggerNotificationResync(triggerSource = "onboarding_complete")
        }
    }

    fun verifyPin(enteredPin: String) {
        val expected = uiState.value.settings.pinCode
        if (enteredPin == expected || expected.isBlank()) {
            _isUnlocked.value = true
            _pinError.value = null
        } else {
            _pinError.value = m("رمز الدخول غير صحيح، حاول مرة أخرى", "Incorrect PIN, please try again")
        }
    }

    fun clearPinError() {
        _pinError.value = null
    }

    fun lockApp() {
        if (uiState.value.settings.pinEnabled) {
            _isUnlocked.value = false
            _pinError.value = null
        } else {
            _toastMessage.tryEmit(m("فعّل رمز الحماية أولاً من الإعدادات لقفل التطبيق", "Enable PIN protection in Settings first to lock the app"))
        }
    }

    fun logout() {
        _isUnlocked.value = false
        _pinError.value = null
    }

    fun unlockWithoutPin() {
        _isUnlocked.value = true
        _pinError.value = null
    }

    // --- Properties & Units ---
    fun saveProperty(
        property: PropertyEntity,
        autoGenerateUnits: Boolean = property.id == 0L,
        defaultRentAmount: Double = 0.0,
        defaultRentBasis: RentBasis = RentBasis.ANNUAL
    ) {
        viewModelScope.launch {
            val result = repository.savePropertyWithUnits(
                property = property,
                autoGenerateUnits = autoGenerateUnits,
                defaultRentAmount = defaultRentAmount,
                defaultRentBasis = defaultRentBasis
            )
            val msg = when {
                property.id == 0L && result.generatedUnitsCount > 0 ->
                    m("تمت إضافة العقار وتوليد ${result.generatedUnitsCount} وحدة تلقائياً", "Property added with ${result.generatedUnitsCount} auto-generated units")
                property.id == 0L -> m("تمت إضافة العقار بنجاح", "Property added successfully")
                result.generatedUnitsCount > 0 ->
                    m("تم تحديث العقار وتوليد ${result.generatedUnitsCount} وحدة إضافية", "Property updated and ${result.generatedUnitsCount} additional units generated")
                else -> m("تم تحديث بيانات العقار", "Property details updated")
            }
            _toastMessage.emit(msg)
        }
    }

    // --- Form Drafts & Atomic Final Approval (Phase E) ---
    fun upsertFormDraft(request: DraftUpsertRequest) {
        viewModelScope.launch {
            repository.upsertFormDraft(request)
        }
    }

    fun deleteFormDraft(draftId: Long) {
        viewModelScope.launch {
            repository.deleteFormDraft(draftId)
            _toastMessage.emit(m("تم حذف المسودة", "Draft deleted"))
        }
    }

    fun approveExpenseDraft(
        draftId: Long?,
        draftUuid: String?,
        expense: ExpenseEntity,
        onResult: ((DraftApprovalResult<Long>) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.approveExpenseDraft(draftId, draftUuid, expense)
            when (result) {
                is DraftApprovalResult.Approved -> {
                    val cancel = if (expense.id != 0L && expense.statusEnum == ExpenseStatus.PAID) {
                        listOf("expense_${expense.id}_")
                    } else emptyList()
                    triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "approve_expense_draft")
                    _toastMessage.emit(
                        if (expense.id == 0L) m("تم تسجيل المصروف / الصيانة بنجاح", "Expense / maintenance saved successfully")
                        else m("تم تحديث المصروف", "Expense updated")
                    )
                }
                is DraftApprovalResult.AlreadyApproved -> {
                    _toastMessage.emit(
                        m("تم اعتماد هذه المسودة مسبقاً ولا يمكن تكرار إنشائها", "This draft was already approved; duplicate prevented")
                    )
                }
            }
            onResult?.invoke(result)
        }
    }

    fun approvePropertyDraft(
        draftId: Long?,
        draftUuid: String?,
        property: PropertyEntity,
        autoGenerateUnits: Boolean = property.id == 0L,
        defaultRentAmount: Double = 0.0,
        defaultRentBasis: RentBasis = RentBasis.ANNUAL,
        onResult: ((DraftApprovalResult<PropertySaveResult>) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.approvePropertyDraft(
                draftId = draftId,
                draftUuid = draftUuid,
                property = property,
                autoGenerateUnits = autoGenerateUnits,
                defaultRentAmount = defaultRentAmount,
                defaultRentBasis = defaultRentBasis
            )
            when (result) {
                is DraftApprovalResult.Approved -> {
                    val data = result.data
                    val msg = when {
                        property.id == 0L && data.generatedUnitsCount > 0 ->
                            m("تمت إضافة العقار وتوليد ${data.generatedUnitsCount} وحدة تلقائياً", "Property added with ${data.generatedUnitsCount} auto-generated units")
                        property.id == 0L -> m("تمت إضافة العقار بنجاح", "Property added successfully")
                        data.generatedUnitsCount > 0 ->
                            m("تم تحديث العقار وتوليد ${data.generatedUnitsCount} وحدة إضافية", "Property updated and ${data.generatedUnitsCount} additional units generated")
                        else -> m("تم تحديث بيانات العقار", "Property details updated")
                    }
                    _toastMessage.emit(msg)
                }
                is DraftApprovalResult.AlreadyApproved -> {
                    _toastMessage.emit(
                        m("تم اعتماد هذه المسودة مسبقاً ولا يمكن تكرار إنشائها", "This draft was already approved; duplicate prevented")
                    )
                }
            }
            onResult?.invoke(result)
        }
    }

    fun deleteProperty(property: PropertyEntity) {
        viewModelScope.launch {
            val cancelPrefixes = repository.deletePropertyCollectingNotificationPrefixes(property)
            triggerNotificationResync(cancelPrefixes = cancelPrefixes, triggerSource = "delete_property")
            _toastMessage.emit(m("تم حذف العقار", "Property deleted"))
        }
    }

    fun saveUnit(unit: UnitEntity, onSaved: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            when (val result = repository.saveUnitChecked(unit)) {
                is UnitSaveResult.Success -> {
                    val cancel = if (unit.id != 0L && unit.statusEnum != UnitStatus.MAINTENANCE) {
                        listOf("unit_maint_${unit.id}_")
                    } else emptyList()
                    triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_unit")
                    _toastMessage.emit(
                        if (unit.id == 0L) m("تمت إضافة الوحدة بنجاح", "Unit added successfully")
                        else m("تم تحديث بيانات الوحدة", "Unit details updated")
                    )
                    onSaved?.invoke(true)
                }
                is UnitSaveResult.DuplicateNumber -> {
                    _toastMessage.emit(
                        m(
                            "رقم الوحدة \"${result.unitNumber}\" موجود مسبقاً في هذا العقار",
                            "Unit number \"${result.unitNumber}\" already exists in this property"
                        )
                    )
                    onSaved?.invoke(false)
                }
            }
        }
    }

    fun updateUnitStatus(unit: UnitEntity, newStatus: UnitStatus) {
        viewModelScope.launch {
            repository.updateUnitStatus(unit.id, newStatus)
            val cancel = if (newStatus != UnitStatus.MAINTENANCE) listOf("unit_maint_${unit.id}_") else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "unit_status")
            val statusLabel = newStatus.localizedLabel(lang())
            _toastMessage.emit(
                m(
                    "تم تحديث حالة الوحدة ${unit.unitNumber} إلى: $statusLabel",
                    "Unit ${unit.unitNumber} status updated to: $statusLabel"
                )
            )
        }
    }

    fun deleteUnit(unit: UnitEntity) {
        viewModelScope.launch {
            val cancelPrefixes = repository.deleteUnitCollectingNotificationPrefixes(unit)
            triggerNotificationResync(cancelPrefixes = cancelPrefixes, triggerSource = "delete_unit")
            _toastMessage.emit(m("تم حذف الوحدة", "Unit deleted"))
        }
    }

    // --- Tenants & Schedules ---
    fun saveTenant(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialPayments: Boolean,
        firstDueDateMillis: Long? = null,
        responsiblePersons: List<ResponsiblePersonDraft> = emptyList(),
        syncResponsiblePersons: Boolean = false,
        onSaved: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (
                val result = repository.saveTenantChecked(
                    tenant = tenant,
                    customItems = customItems,
                    generateInitialSchedulePayments = generateInitialPayments,
                    languageCode = lang(),
                    firstDueDateMillis = firstDueDateMillis,
                    responsiblePersons = responsiblePersons,
                    syncResponsiblePersons = syncResponsiblePersons
                )
            ) {
                is TenantSaveResult.Success -> {
                    triggerNotificationResync(triggerSource = "save_tenant")
                    _toastMessage.emit(
                        if (tenant.id == 0L) m("تم تسجيل المستأجر والعقد بنجاح", "Tenant and lease saved successfully")
                        else m("تم تحديث بيانات المستأجر", "Tenant details updated")
                    )
                    onSaved?.invoke(true)
                }
                is TenantSaveResult.DuplicateTenant -> {
                    _toastMessage.emit(result.reason)
                    onSaved?.invoke(false)
                }
            }
        }
    }

    fun addResponsiblePersonForTenant(tenant: TenantEntity, draft: ResponsiblePersonDraft) {
        viewModelScope.launch {
            repository.addResponsiblePersonForTenant(tenant.id, tenant.unitId, draft)
            _toastMessage.emit(m("تمت إضافة المسؤول بنجاح", "Responsible person added"))
        }
    }

    fun deletePersonUnitRole(role: PersonUnitRoleEntity) {
        viewModelScope.launch {
            repository.deletePersonUnitRole(role)
            _toastMessage.emit(m("تم حذف جهة التواصل", "Contact removed"))
        }
    }

    fun renewTenantContract(tenant: TenantEntity, newEndMillis: Long, newRentAmount: Double) {
        viewModelScope.launch {
            repository.renewTenantContract(tenant, newEndMillis, newRentAmount)
            triggerNotificationResync(
                cancelPrefixes = listOf("contract_${tenant.id}_", "contract_expired_${tenant.id}_"),
                triggerSource = "renew_contract"
            )
            _toastMessage.emit(
                m("تم تجديد عقد ${tenant.fullName} بنجاح", "Lease for ${tenant.fullName} renewed successfully")
            )
        }
    }

    fun deleteTenant(tenant: TenantEntity) {
        viewModelScope.launch {
            val cancelPrefixes = repository.deleteTenantCollectingNotificationPrefixes(tenant)
            triggerNotificationResync(cancelPrefixes = cancelPrefixes, triggerSource = "delete_tenant")
            _toastMessage.emit(m("تم حذف سجل المستأجر وتحرير الوحدة", "Tenant record deleted and unit freed"))
        }
    }

    fun terminateContractWithPenalty(tenant: TenantEntity, applyFee: Boolean) {
        vacateTenantUnit(tenant, "", applyFee)
    }

    fun vacateTenantUnit(tenant: TenantEntity, reason: String, applyFee: Boolean) {
        viewModelScope.launch {
            repository.vacateTenantUnit(tenant, reason, applyFee, lang())
            triggerNotificationResync(
                cancelPrefixes = listOf("contract_${tenant.id}_", "contract_expired_${tenant.id}_"),
                triggerSource = "vacate_unit"
            )
            _toastMessage.emit(
                if (applyFee && tenant.earlyCancellationFee > 0)
                    m("تم إخلاء الوحدة وتسجيل السبب وإصدار مطالبة الشرط الجزائي", "Unit vacated, reason recorded, and cancellation fee issued")
                else
                    m("تم إخلاء الوحدة وتحريرها بنجاح", "Unit vacated and marked vacant successfully")
            )
        }
    }

    // --- Payments & Receipts ---
    fun savePayment(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.savePayment(payment)
            val cancel = if (payment.id != 0L && payment.statusEnum == PaymentStatus.PAID) {
                listOf("pay_upcoming_${payment.id}_", "pay_due_${payment.id}_", "pay_overdue_${payment.id}_")
            } else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_payment")
            _toastMessage.emit(
                if (payment.id == 0L) m("تم تسجيل السند بنجاح", "Receipt saved successfully")
                else m("تم تحديث السند", "Receipt updated")
            )
        }
    }

    fun markPaymentPaid(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.markPaymentPaid(payment)
            triggerNotificationResync(
                cancelPrefixes = listOf(
                    "pay_upcoming_${payment.id}_",
                    "pay_due_${payment.id}_",
                    "pay_overdue_${payment.id}_"
                ),
                triggerSource = "mark_payment_paid"
            )
            _toastMessage.emit(
                m("تم تأكيد سداد السند ${payment.receiptNumber}", "Receipt ${payment.receiptNumber} marked as paid")
            )
        }
    }

    fun confirmUnifiedPayment(
        sourcePayments: List<PaymentEntity>,
        extraItems: List<com.example.data.local.ExtraPaymentLineItem>,
        isPartial: Boolean,
        paidAmount: Double,
        paymentMethod: PaymentMethod,
        notes: String,
        onCompleted: ((PropertyRepository.UnifiedPaymentConfirmationResult) -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        if (sourcePayments.isEmpty()) {
            onError?.invoke(
                m("لا توجد سندات محددة لتأكيد السداد.", "No receipts selected for payment confirmation.")
            )
            return
        }
        viewModelScope.launch {
            try {
                val result = repository.confirmPaymentsUnified(
                    sourcePayments = sourcePayments,
                    extraItems = extraItems,
                    isPartial = isPartial,
                    paidAmount = paidAmount,
                    paymentMethod = paymentMethod,
                    userNotes = notes,
                    languageCode = lang()
                )
                val cancelPrefixes = sourcePayments.flatMap { p ->
                    listOf(
                        "pay_upcoming_${p.id}_",
                        "pay_due_${p.id}_",
                        "pay_overdue_${p.id}_"
                    )
                }
                triggerNotificationResync(
                    cancelPrefixes = cancelPrefixes,
                    triggerSource = "confirm_unified_payment"
                )
                val msg = if (result.createdDebt != null) {
                    m(
                        "تم إصدار الإيصال ${result.paidReceipt.receiptNumber} وإضافة المتبقي (${Formatters.formatAmount(result.createdDebt.amount, uiState.value.settings.currencySymbol)}) لقائمة المديونية",
                        "Receipt ${result.paidReceipt.receiptNumber} issued and remaining balance (${Formatters.formatAmount(result.createdDebt.amount, uiState.value.settings.currencySymbol)}) added to Debts"
                    )
                } else {
                    m(
                        "تم تأكيد السداد وإصدار الإيصال رقم ${result.paidReceipt.receiptNumber}",
                        "Payment confirmed and receipt #${result.paidReceipt.receiptNumber} issued"
                    )
                }
                _toastMessage.emit(msg)
                onCompleted?.invoke(result)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val errorMsg = m(
                    "تعذر تأكيد السداد، يرجى المحاولة مرة أخرى.",
                    "Could not confirm payment. Please try again."
                )
                _toastMessage.emit(errorMsg)
                onError?.invoke(t.localizedMessage?.takeIf { it.isNotBlank() } ?: errorMsg)
            }
        }
    }

    fun deletePayment(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.deletePayment(payment)
            triggerNotificationResync(
                cancelPrefixes = listOf(
                    "pay_upcoming_${payment.id}_",
                    "pay_due_${payment.id}_",
                    "pay_overdue_${payment.id}_"
                ),
                triggerSource = "delete_payment"
            )
            _toastMessage.emit(m("تم حذف السند", "Receipt deleted"))
        }
    }

    fun revertPayment(
        payment: PaymentEntity,
        reason: String,
        onCompleted: (() -> Unit)? = null
    ) {
        val trimmedReason = reason.trim()
        if (trimmedReason.isBlank()) {
            val missingReasonMsg = m(
                "يرجى إدخال سبب التراجع قبل التأكيد.",
                "Please enter a reversal reason before confirming."
            )
            viewModelScope.launch { _toastMessage.emit(missingReasonMsg) }
            PaymentReversalFeedbackBus.emitFailure(payment.id, missingReasonMsg)
            return
        }
        if (!activeReversalPaymentIds.add(payment.id)) {
            return
        }
        viewModelScope.launch {
            try {
                val result = repository.revertPaymentTransaction(
                    payment = payment,
                    reason = trimmedReason,
                    languageCode = lang()
                )
                if (result.alreadyProcessed) {
                    val alreadyMsg = m(
                        "تمت معالجة السند ${payment.receiptNumber} مسبقاً",
                        "Receipt ${payment.receiptNumber} has already been processed"
                    )
                    _toastMessage.emit(alreadyMsg)
                    PaymentReversalFeedbackBus.emitFailure(payment.id, alreadyMsg)
                    return@launch
                }
                triggerNotificationResync(
                    cancelPrefixes = buildList {
                        add("pay_upcoming_${payment.id}_")
                        add("pay_due_${payment.id}_")
                        add("pay_overdue_${payment.id}_")
                        result.cleanedRemainderDebtId?.let { debtId ->
                            add("pay_upcoming_${debtId}_")
                            add("pay_due_${debtId}_")
                            add("pay_overdue_${debtId}_")
                        }
                    },
                    triggerSource = "revert_payment"
                )
                val toast = if (result.wasPaid) {
                    m(
                        "تم التراجع عن السند ${payment.receiptNumber} وإرجاعه من المالية والحسابات",
                        "Receipt ${payment.receiptNumber} reversed from financials and accounting"
                    )
                } else {
                    m(
                        "تم إلغاء السند ${payment.receiptNumber}",
                        "Receipt ${payment.receiptNumber} cancelled"
                    )
                }
                _toastMessage.emit(toast)
                onCompleted?.invoke()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val errMsg = m(
                    "تعذر التراجع عن السند: ${e.message ?: "خطأ غير متوقع"}",
                    "Failed to reverse receipt: ${e.message ?: "unexpected error"}"
                )
                _toastMessage.emit(errMsg)
                PaymentReversalFeedbackBus.emitFailure(payment.id, errMsg)
            } finally {
                activeReversalPaymentIds.remove(payment.id)
            }
        }
    }

    // --- V14 Installments, Collections & Review Workflow (Programmatic Wiring, Phase 3B) ---
    fun clearInstallmentOperationState() {
        _installmentOperationState.value = InstallmentOperationState.Idle
    }

    fun recordInstallmentCollectionFromMajorText(
        installmentId: Long,
        amountText: String,
        receiptNumber: String,
        paymentMethod: PaymentMethod,
        collectedAtMillis: Long = System.currentTimeMillis(),
        transactionKey: String = "TX-${UUID.randomUUID()}",
        referenceNumber: String = "",
        notes: String = "",
        overpaymentPolicy: OverpaymentHandlingPolicy = OverpaymentHandlingPolicy.REJECT,
        explicitOverpaymentApproved: Boolean = false,
        overpaymentApprovalNote: String = "",
        today: RiyadhDate = RiyadhDate.today()
    ) {
        val parsedHalalas = MoneyHalala.parseMajorInputToHalalas(amountText)
        if (parsedHalalas == null || parsedHalalas <= 0L) {
            val msg = m(
                "يرجى إدخال مبلغ تحصيل صحيح أكبر من صفر بالهللات.",
                "Please enter a valid positive collection amount."
            )
            _installmentOperationState.value = InstallmentOperationState.Error(
                operation = "RECORD_COLLECTION",
                code = "NON_POSITIVE_AMOUNT",
                message = msg
            )
            _toastMessage.tryEmit(msg)
            return
        }
        recordInstallmentCollection(
            installmentId = installmentId,
            amountHalalas = parsedHalalas,
            receiptNumber = receiptNumber,
            paymentMethod = paymentMethod,
            collectedAtMillis = collectedAtMillis,
            transactionKey = transactionKey,
            referenceNumber = referenceNumber,
            notes = notes,
            overpaymentPolicy = overpaymentPolicy,
            explicitOverpaymentApproved = explicitOverpaymentApproved,
            overpaymentApprovalNote = overpaymentApprovalNote,
            today = today
        )
    }

    fun recordInstallmentCollection(
        installmentId: Long,
        amountHalalas: Long,
        receiptNumber: String,
        paymentMethod: PaymentMethod,
        collectedAtMillis: Long = System.currentTimeMillis(),
        transactionKey: String = "TX-${UUID.randomUUID()}",
        referenceNumber: String = "",
        notes: String = "",
        overpaymentPolicy: OverpaymentHandlingPolicy = OverpaymentHandlingPolicy.REJECT,
        explicitOverpaymentApproved: Boolean = false,
        overpaymentApprovalNote: String = "",
        today: RiyadhDate = RiyadhDate.today()
    ) {
        if (installmentId <= 0L) {
            val msg = m("معرف القسط غير صالح.", "Invalid installment identifier.")
            _installmentOperationState.value = InstallmentOperationState.Error(
                operation = "RECORD_COLLECTION",
                code = "INVALID_INSTALLMENT_ID",
                message = msg
            )
            _toastMessage.tryEmit(msg)
            return
        }
        if (amountHalalas <= 0L) {
            val msg = m("يجب أن يكون مبلغ التحصيل أكبر من صفر.", "Collection amount must be greater than zero.")
            _installmentOperationState.value = InstallmentOperationState.Error(
                operation = "RECORD_COLLECTION",
                code = "NON_POSITIVE_AMOUNT",
                message = msg
            )
            _toastMessage.tryEmit(msg)
            return
        }
        val cleanReceipt = receiptNumber.trim()
        if (cleanReceipt.isBlank()) {
            val msg = m("رقم السند مطلوب لكل عملية تحصيل.", "A receipt number is required for every collection.")
            _installmentOperationState.value = InstallmentOperationState.Error(
                operation = "RECORD_COLLECTION",
                code = "INVALID_RECEIPT_NUMBER",
                message = msg
            )
            _toastMessage.tryEmit(msg)
            return
        }
        if (!installmentOperationLock.compareAndSet(false, true)) {
            return
        }
        _installmentOperationState.value = InstallmentOperationState.Loading
        runCatching {
            viewModelScope.launch {
                try {
                    val result = repository.recordInstallmentCollection(
                        installmentId = installmentId,
                        amountHalalas = amountHalalas,
                        receiptNumber = cleanReceipt,
                        paymentMethod = paymentMethod,
                        collectedAtMillis = collectedAtMillis,
                        transactionKey = transactionKey,
                        referenceNumber = referenceNumber,
                        notes = notes,
                        overpaymentPolicy = overpaymentPolicy,
                        explicitOverpaymentApproved = explicitOverpaymentApproved,
                        overpaymentApprovalNote = overpaymentApprovalNote,
                        today = today
                    )
                    when (result) {
                        is InstallmentCollectionOperationResult.Success -> {
                            val msg = m(
                                "تم تسجيل التحصيل رقم ${result.transaction.receiptNumber} بنجاح",
                                "Collection ${result.transaction.receiptNumber} recorded successfully"
                            )
                            _installmentOperationState.value = InstallmentOperationState.Success(
                                operation = "RECORD_COLLECTION",
                                message = msg
                            )
                            _toastMessage.emit(msg)
                            triggerNotificationResync(triggerSource = "record_installment_collection")
                        }
                        is InstallmentCollectionOperationResult.Rejected -> {
                            val msg = m(result.messageAr, result.messageEn)
                            _installmentOperationState.value = InstallmentOperationState.Error(
                                operation = "RECORD_COLLECTION",
                                code = result.code,
                                message = msg
                            )
                            _toastMessage.emit(msg)
                        }
                    }
                } catch (t: Throwable) {
                    val msg = m(
                        "تعذر تسجيل التحصيل: ${t.localizedMessage ?: "خطأ غير متوقع"}",
                        "Failed to record collection: ${t.localizedMessage ?: "Unexpected error"}"
                    )
                    _installmentOperationState.value = InstallmentOperationState.Error(
                        operation = "RECORD_COLLECTION",
                        code = "UNEXPECTED_ERROR",
                        message = msg
                    )
                    _toastMessage.emit(msg)
                } finally {
                    installmentOperationLock.set(false)
                }
            }
        }.onFailure {
            installmentOperationLock.set(false)
        }
    }

    fun allocateUnallocatedCollectionToInstallment(
        transactionId: Long,
        targetInstallmentId: Long,
        today: RiyadhDate = RiyadhDate.today()
    ) {
        if (transactionId <= 0L || targetInstallmentId <= 0L) {
            val msg = m("معرف التحصيل أو القسط غير صالح.", "Invalid transaction or target installment identifier.")
            _installmentOperationState.value = InstallmentOperationState.Error(
                operation = "ALLOCATE_COLLECTION",
                code = "INVALID_IDENTIFIERS",
                message = msg
            )
            _toastMessage.tryEmit(msg)
            return
        }
        if (!installmentOperationLock.compareAndSet(false, true)) {
            return
        }
        _installmentOperationState.value = InstallmentOperationState.Loading
        runCatching {
            viewModelScope.launch {
                try {
                    val result = repository.allocateUnallocatedCollectionToInstallment(
                        transactionId = transactionId,
                        targetInstallmentId = targetInstallmentId,
                        today = today
                    )
                    when (result) {
                        is InstallmentCollectionOperationResult.Success -> {
                            val msg = m(
                                "تم تخصيص التحصيل للقسط بنجاح",
                                "Collection allocated to installment successfully"
                            )
                            _installmentOperationState.value = InstallmentOperationState.Success(
                                operation = "ALLOCATE_COLLECTION",
                                message = msg
                            )
                            _toastMessage.emit(msg)
                            triggerNotificationResync(triggerSource = "allocate_collection")
                        }
                        is InstallmentCollectionOperationResult.Rejected -> {
                            val msg = m(result.messageAr, result.messageEn)
                            _installmentOperationState.value = InstallmentOperationState.Error(
                                operation = "ALLOCATE_COLLECTION",
                                code = result.code,
                                message = msg
                            )
                            _toastMessage.emit(msg)
                        }
                    }
                } catch (t: Throwable) {
                    val msg = m(
                        "تعذر تخصيص التحصيل: ${t.localizedMessage ?: "خطأ غير متوقع"}",
                        "Failed to allocate collection: ${t.localizedMessage ?: "Unexpected error"}"
                    )
                    _installmentOperationState.value = InstallmentOperationState.Error(
                        operation = "ALLOCATE_COLLECTION",
                        code = "UNEXPECTED_ERROR",
                        message = msg
                    )
                    _toastMessage.emit(msg)
                } finally {
                    installmentOperationLock.set(false)
                }
            }
        }.onFailure {
            installmentOperationLock.set(false)
        }
    }

    fun confirmPendingReviewInstallment(
        installmentId: Long,
        approvedBy: String = uiState.value.settings.ownerName.ifBlank { "SYSTEM_USER" },
        reviewNote: String = "",
        today: RiyadhDate = RiyadhDate.today()
    ) {
        if (installmentId <= 0L) {
            val msg = m("معرف القسط قيد المراجعة غير صالح.", "Invalid installment identifier.")
            _installmentOperationState.value = InstallmentOperationState.Error(
                operation = "CONFIRM_PENDING_REVIEW",
                code = "INVALID_INSTALLMENT_ID",
                message = msg
            )
            _toastMessage.tryEmit(msg)
            return
        }
        if (!installmentOperationLock.compareAndSet(false, true)) {
            return
        }
        _installmentOperationState.value = InstallmentOperationState.Loading
        runCatching {
            viewModelScope.launch {
                try {
                    val result = repository.confirmPendingReviewInstallment(
                        installmentId = installmentId,
                        approvedBy = approvedBy,
                        reviewNote = reviewNote,
                        today = today
                    )
                    when (result) {
                        is PendingReviewConfirmationResult.Confirmed -> {
                            val msg = m(
                                "تم اعتماد القسط والتحقق من ${result.verifiedCollectionsCount} تحصيلات مرتبطة ذرياً",
                                "Installment confirmed; ${result.verifiedCollectionsCount} linked collections verified atomically"
                            )
                            _installmentOperationState.value = InstallmentOperationState.Success(
                                operation = "CONFIRM_PENDING_REVIEW",
                                message = msg
                            )
                            _toastMessage.emit(msg)
                            triggerNotificationResync(triggerSource = "confirm_pending_review")
                        }
                        is PendingReviewConfirmationResult.Rejected -> {
                            val msg = m(result.messageAr, result.messageEn)
                            _installmentOperationState.value = InstallmentOperationState.Error(
                                operation = "CONFIRM_PENDING_REVIEW",
                                code = result.code,
                                message = msg
                            )
                            _toastMessage.emit(msg)
                        }
                    }
                } catch (t: Throwable) {
                    val msg = m(
                        "تعذر اعتماد القسط: ${t.localizedMessage ?: "خطأ غير متوقع"}",
                        "Failed to confirm pending-review installment: ${t.localizedMessage ?: "Unexpected error"}"
                    )
                    _installmentOperationState.value = InstallmentOperationState.Error(
                        operation = "CONFIRM_PENDING_REVIEW",
                        code = "UNEXPECTED_ERROR",
                        message = msg
                    )
                    _toastMessage.emit(msg)
                } finally {
                    installmentOperationLock.set(false)
                }
            }
        }.onFailure {
            installmentOperationLock.set(false)
        }
    }

    suspend fun computePortfolioMetricsSnapshot(today: RiyadhDate = RiyadhDate.today()): PortfolioCollectionMetrics {
        return repository.computePortfolioMetricsSnapshot(today)
    }

    // --- Maintenance & Expenses ---
    fun saveExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.saveExpense(expense)
            val cancel = if (expense.id != 0L && expense.statusEnum == ExpenseStatus.PAID) {
                listOf("expense_${expense.id}_")
            } else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_expense")
            _toastMessage.emit(
                if (expense.id == 0L) m("تم تسجيل المصروف / الصيانة بنجاح", "Expense / maintenance saved successfully")
                else m("تم تحديث المصروف", "Expense updated")
            )
        }
    }

    fun markExpensePaid(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.markExpensePaid(expense)
            triggerNotificationResync(
                cancelPrefixes = listOf("expense_${expense.id}_"),
                triggerSource = "mark_expense_paid"
            )
            _toastMessage.emit(m("تم اعتماد سداد المصروف", "Expense marked as paid"))
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.deleteExpense(expense)
            triggerNotificationResync(
                cancelPrefixes = listOf("expense_${expense.id}_"),
                triggerSource = "delete_expense"
            )
            _toastMessage.emit(m("تم حذف سجل المصروف", "Expense record deleted"))
        }
    }

    // --- Settings, Themes, Localization & Company Info ---
    fun updateCompanyInfo(
        officeName: String,
        ownerName: String,
        companyPhone: String,
        companyEmail: String,
        companyAddress: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String,
        crNumber: String,
        vatNumber: String,
        taxRatePercent: Double,
        receiptFooterNote: String
    ) {
        viewModelScope.launch {
            repository.updateCompanyInfo(
                officeName = officeName,
                ownerName = ownerName,
                companyPhone = companyPhone,
                companyEmail = companyEmail,
                companyAddress = companyAddress,
                countryCode = countryCode,
                currencyCode = currencyCode,
                currencySymbol = currencySymbol,
                crNumber = crNumber,
                vatNumber = vatNumber,
                taxRatePercent = taxRatePercent,
                receiptFooterNote = receiptFooterNote
            )
            _toastMessage.emit(m("تم حفظ معلومات الشركة والضريبة بنجاح", "Company & tax details saved successfully"))
        }
    }

    fun updateAppPreferences(
        languageCode: String,
        dateFormatPattern: String,
        numberFormatMode: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences(
                languageCode = languageCode,
                dateFormatPattern = dateFormatPattern,
                numberFormatMode = numberFormatMode,
                countryCode = countryCode,
                currencyCode = currencyCode,
                currencySymbol = currencySymbol
            )
            _toastMessage.emit(
                if (languageCode == "en") "Language, format, and currency preferences saved"
                else "تم حفظ إعدادات اللغة والتنسيق والعملة"
            )
        }
    }

    fun updatePinSecurity(enabled: Boolean, pinCode: String) {
        viewModelScope.launch {
            repository.updatePinSecurity(enabled, pinCode)
            _toastMessage.emit(
                if (enabled) m("تم تفعيل رمز الحماية المحلي", "Local PIN lock enabled")
                else m("تم إيقاف رمز الحماية", "Local PIN lock disabled")
            )
        }
    }

    fun uploadCompanyLogo(uri: Uri) {
        viewModelScope.launch {
            val saved = repository.copyUriToInternalFile(uri, "company_logo")
            if (saved != null) {
                repository.updateLogoPath(saved.first)
                _toastMessage.emit(m("تم تحديث شعار الشركة بنجاح", "Company logo updated successfully"))
            } else {
                _toastMessage.emit(m("تعذر حفظ الشعار", "Unable to save logo"))
            }
        }
    }

    fun removeCompanyLogo() {
        viewModelScope.launch {
            repository.updateLogoPath("")
            _toastMessage.emit(m("تمت إزالة شعار الشركة", "Company logo removed"))
        }
    }

    fun updateTheme(themeKey: String) {
        viewModelScope.launch {
            repository.updateTheme(themeKey)
        }
    }

    fun updateThemeMode(themeMode: String) {
        viewModelScope.launch {
            repository.updateThemeMode(themeMode)
        }
    }

    fun updateUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUseDynamicColor(enabled)
        }
    }

    fun updateDashboardQuickShortcuts(shortcutKeys: List<String>) {
        viewModelScope.launch {
            repository.updateDashboardQuickShortcuts(shortcutKeys)
            _toastMessage.emit(m("تم تحديث اختصارات الوصول السريع بالرئيسية", "Dashboard quick shortcuts updated"))
        }
    }

    fun updateFontPreference(appFontKey: String) {
        viewModelScope.launch {
            if (appFontKey == "CUSTOM" && uiState.value.settings.customFontPath.isBlank()) {
                _toastMessage.emit(m("يرجى اختيار ملف خط (TTF / OTF) من جهازك أولاً", "Please pick a TTF / OTF font file from your device first"))
                return@launch
            }
            repository.updateFontPreference(appFontKey = appFontKey)
            _toastMessage.emit(m("تم تحديث خط التطبيق", "App font updated"))
        }
    }

    fun updateFontScale(fontScale: Float) {
        viewModelScope.launch {
            repository.updateFontScale(fontScale)
        }
    }

    fun importCustomFontUri(uri: Uri) {
        viewModelScope.launch {
            val saved = repository.copyCustomFontFromUri(uri)
            if (saved != null) {
                repository.updateFontPreference(
                    appFontKey = "CUSTOM",
                    customFontPath = saved.first,
                    customFontName = saved.second
                )
                _toastMessage.emit(m("تم تثبيت وتفعيل الخط: ${saved.second}", "Custom font installed: ${saved.second}"))
            } else {
                _toastMessage.emit(m("ملف الخط غير صالح، يرجى اختيار ملف TTF أو OTF", "Invalid font file, please choose a TTF or OTF file"))
            }
        }
    }

    fun removeCustomFont() {
        viewModelScope.launch {
            repository.updateFontPreference(
                appFontKey = "CAIRO",
                customFontPath = "",
                customFontName = ""
            )
            _toastMessage.emit(m("تمت إزالة الخط المخصص والعودة إلى خط القاهرة", "Custom font removed, reverted to Cairo"))
        }
    }

    fun updateLeadRoutingSettings(leadRecipientPhone: String, leadGroupLink: String) {
        viewModelScope.launch {
            repository.updateLeadRoutingSettings(leadRecipientPhone, leadGroupLink)
            _toastMessage.emit(m("تم حفظ إعدادات مستلم بيانات المهتمين ورابط الجروب", "Lead recipient and group link settings saved"))
        }
    }

    fun updateReceiptAndReportPreferences(
        receiptTemplateStyle: String,
        receiptShowLogo: Boolean,
        receiptShowTaxInfo: Boolean,
        receiptShowTenantPhone: Boolean,
        receiptShowUnitDetails: Boolean,
        receiptShowNotes: Boolean,
        reportShowSummaryCards: Boolean,
        reportShowExpensesSection: Boolean,
        reportShowContractsSection: Boolean
    ) {
        viewModelScope.launch {
            repository.updateReceiptAndReportPreferences(
                receiptTemplateStyle = receiptTemplateStyle,
                receiptShowLogo = receiptShowLogo,
                receiptShowTaxInfo = receiptShowTaxInfo,
                receiptShowTenantPhone = receiptShowTenantPhone,
                receiptShowUnitDetails = receiptShowUnitDetails,
                receiptShowNotes = receiptShowNotes,
                reportShowSummaryCards = reportShowSummaryCards,
                reportShowExpensesSection = reportShowExpensesSection,
                reportShowContractsSection = reportShowContractsSection
            )
            _toastMessage.emit(m("تم حفظ إعدادات تخصيص الإيصال والتقارير", "Receipt and report preferences saved"))
        }
    }

    fun saveFullReceiptCustomization(updatedSettings: CompanySettings) {
        viewModelScope.launch {
            repository.saveFullReceiptCustomization(updatedSettings)
            _toastMessage.emit(
                m(
                    "تم حفظ إعدادات تخصيص الإيصالات والتقارير بنجاح",
                    "Receipt and report customization saved successfully"
                )
            )
        }
    }

    fun restoreDefaultReceiptSettings() {
        viewModelScope.launch {
            repository.restoreDefaultReceiptSettings()
            _toastMessage.emit(
                m(
                    "تمت استعادة الإعدادات الافتراضية للإيصالات والتقارير",
                    "Default receipt and report settings restored"
                )
            )
        }
    }

    // --- Local Notifications Management ---
    fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        notifyRentDue: Boolean,
        notifyContractExpiry: Boolean,
        notifyTasks: Boolean,
        notifyMaintenance: Boolean,
        rentReminderDaysBefore: Int,
        contractReminderDaysBefore: Int,
        reminderHourOfDay: Int
    ) {
        viewModelScope.launch {
            repository.updateNotificationPreferences(
                notificationsEnabled = notificationsEnabled,
                notifyRentDue = notifyRentDue,
                notifyContractExpiry = notifyContractExpiry,
                notifyTasks = notifyTasks,
                notifyMaintenance = notifyMaintenance,
                rentReminderDaysBefore = rentReminderDaysBefore,
                contractReminderDaysBefore = contractReminderDaysBefore,
                reminderHourOfDay = reminderHourOfDay
            )
            val app = getApplication<Application>()
            if (notificationsEnabled) {
                LocalNotificationScheduler.ensurePeriodicWork(app)
                triggerNotificationResync(triggerSource = "prefs_updated")
                _toastMessage.emit(m("تم حفظ إعدادات الإشعارات وتحديث الجدولة المحلية", "Notification preferences saved and local schedule updated"))
            } else {
                withContext(Dispatchers.IO) {
                    LocalNotificationScheduler.cancelScheduledAlarm(app)
                    LocalNotificationScheduler.cancelAllSystemNotifications(app)
                }
                _toastMessage.emit(m("تم إيقاف الإشعارات المحلية", "Local notifications turned off"))
            }
        }
    }

    fun syncNotificationsNow(showFeedback: Boolean = true) {
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) {
                LocalNotificationScheduler.syncAndDispatch(
                    context = getApplication(),
                    triggerSource = "manual_sync"
                )
            }
            if (showFeedback) {
                val msg = when {
                    !uiState.value.settings.notificationsEnabled ->
                        m("الإشعارات معطلة من الإعدادات", "Notifications are disabled in Settings")
                    !NotificationPermissionHelper.canDispatchSystemNotifications(getApplication()) ->
                        m("يرجى منح صلاحية الإشعارات من إعدادات النظام لعرضها", "Please grant notification permission in system settings")
                    summary.postedToSystemCount > 0 ->
                        m(
                            "تم إرسال ${summary.postedToSystemCount} إشعار جديد وجدولة ${summary.scheduledFutureCount} تنبيه قادم",
                            "Sent ${summary.postedToSystemCount} new notification(s) and scheduled ${summary.scheduledFutureCount} upcoming alert(s)"
                        )
                    summary.scheduledFutureCount > 0 ->
                        m(
                            "لا توجد إشعارات جديدة الآن • مجدول ${summary.scheduledFutureCount} تنبيه قادم",
                            "No new alerts due now • ${summary.scheduledFutureCount} upcoming reminder(s) scheduled"
                        )
                    else ->
                        m("جميع الاستحقاقات والمهام محدّثة ولا توجد تنبيهات جديدة", "All dues and tasks are up to date with no new alerts")
                }
                _toastMessage.emit(msg)
            }
        }
    }

    fun sendTestNotification() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            if (!NotificationPermissionHelper.canDispatchSystemNotifications(app)) {
                _toastMessage.emit(m("يرجى تفعيل صلاحية الإشعارات أولاً لإظهار الإشعار التجريبي", "Please enable notification permission first to show the test alert"))
                return@launch
            }
            val currentLang = lang()
            val posted = withContext(Dispatchers.IO) {
                LocalNotificationScheduler.dispatchTestNotification(app, languageCode = currentLang)
            }
            _toastMessage.emit(
                if (posted) m("تم إرسال إشعار تجريبي إلى شريط إشعارات الجهاز", "Test notification sent to device status bar")
                else m("تعذر إرسال الإشعار التجريبي، تحقق من صلاحية الإشعارات", "Failed to send test notification, check notification permissions")
            )
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        viewModelScope.launch {
            if (granted) {
                triggerNotificationResync(triggerSource = "permission_granted")
                _toastMessage.emit(m("تم تفعيل صلاحية الإشعارات بنجاح", "Notification permission granted"))
            } else {
                _toastMessage.emit(m("تم رفض صلاحية الإشعارات؛ يمكنك تفعيلها لاحقاً من الإعدادات", "Notification permission denied; you can enable it later in Settings"))
            }
        }
    }

    fun markNotificationRead(id: Long) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    fun markNotificationReadByDedupKey(dedupKey: String) {
        if (dedupKey.isBlank()) return
        viewModelScope.launch {
            repository.markNotificationReadByDedupKey(dedupKey)
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
            _toastMessage.emit(m("تم تحديد جميع الإشعارات كمقروءة", "All notifications marked as read"))
        }
    }

    fun dismissNotificationLog(id: Long) {
        viewModelScope.launch {
            repository.dismissNotificationLog(id)
        }
    }

    // --- User Accounts ---
    fun saveUserAccount(user: UserAccountEntity, makeCurrent: Boolean) {
        viewModelScope.launch {
            repository.saveUserAccount(user, makeCurrent)
            _toastMessage.emit(
                if (user.id == 0L) m("تم تسجيل المستخدم الجديد بنجاح", "New user registered successfully")
                else m("تم تحديث بيانات المستخدم", "User profile updated")
            )
        }
    }

    fun switchActiveUser(user: UserAccountEntity) {
        viewModelScope.launch {
            repository.switchActiveUser(user)
            _toastMessage.emit(m("تم التبديل إلى حساب ${user.fullName}", "Switched to ${user.fullName}'s account"))
        }
    }

    fun deleteUserAccount(user: UserAccountEntity) {
        viewModelScope.launch {
            repository.deleteUserAccount(user)
            _toastMessage.emit(m("تم حذف حساب المستخدم", "User account deleted"))
        }
    }

    // --- Marketing Offers ---
    fun saveMarketingOffer(offer: MarketingOfferEntity) {
        viewModelScope.launch {
            repository.saveMarketingOffer(offer)
            _toastMessage.emit(
                if (offer.id == 0L) m("تم حفظ قالب العرض العقاري", "Property offer template saved")
                else m("تم تحديث العرض العقاري", "Property offer updated")
            )
        }
    }

    fun deleteMarketingOffer(offer: MarketingOfferEntity) {
        viewModelScope.launch {
            repository.deleteMarketingOffer(offer)
            _toastMessage.emit(m("تم حذف قالب العرض", "Offer template deleted"))
        }
    }

    // --- Marketing Leads & Conversion ---
    fun saveMarketingLead(
        lead: MarketingLeadEntity,
        onResult: ((LeadSaveResult) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.saveMarketingLeadChecked(lead, lang())
            when (result) {
                is LeadSaveResult.Success -> {
                    _toastMessage.emit(
                        if (lead.id == 0L) m("تمت إضافة المهتم إلى القائمة بنجاح", "Lead added successfully")
                        else m("تم تحديث بيانات المهتم", "Lead details updated")
                    )
                }
                is LeadSaveResult.ValidationError -> _toastMessage.emit(result.message)
                is LeadSaveResult.DuplicateLead -> _toastMessage.emit(result.reason)
                is LeadSaveResult.AlreadyApprovedLocked -> _toastMessage.emit(
                    m("هذا المهتم معتمد مسبقاً ومحفوظ في سجل التحويل", "This lead is already approved and locked in conversion records")
                )
            }
            onResult?.invoke(result)
        }
    }

    fun updateMarketingLeadStatus(lead: MarketingLeadEntity, newStatus: LeadStatus) {
        viewModelScope.launch {
            val updated = repository.updateMarketingLeadStatus(lead, newStatus)
            if (updated) {
                val statusLabel = newStatus.localizedLabel(lang())
                _toastMessage.emit(m("تم تحديث حالة المهتم إلى: $statusLabel", "Lead status updated to: $statusLabel"))
            }
        }
    }

    fun deleteMarketingLead(lead: MarketingLeadEntity) {
        viewModelScope.launch {
            val deleted = repository.deleteMarketingLead(lead)
            if (deleted) {
                _toastMessage.emit(m("تم حذف سجل المهتم", "Lead record deleted"))
            } else {
                _toastMessage.emit(m("لا يمكن حذف سجل مهتم معتمد حفاظاً على سجل التحويل", "Cannot delete an approved lead to preserve conversion history"))
            }
        }
    }

    fun approveLeadAndConvertToTenant(
        lead: MarketingLeadEntity,
        targetUnitId: Long?,
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        rentAmountOverride: Double? = null,
        paymentCycle: PaymentCycle = lead.cycleEnum,
        brokerageFee: Double = lead.brokerageFee,
        securityDeposit: Double = lead.securityDeposit,
        earlyCancellationFee: Double = lead.earlyCancellationFee,
        approvalNote: String = "",
        firstDueDateMillis: Long? = null,
        onResult: ((LeadApprovalResult) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.approveLeadAndConvertToTenant(
                lead = lead,
                targetUnitId = targetUnitId,
                leaseStartMillis = leaseStartMillis,
                leaseEndMillis = leaseEndMillis,
                rentAmountOverride = rentAmountOverride,
                paymentCycle = paymentCycle,
                brokerageFee = brokerageFee,
                securityDeposit = securityDeposit,
                earlyCancellationFee = earlyCancellationFee,
                approvalNote = approvalNote,
                languageCode = lang(),
                firstDueDateMillis = firstDueDateMillis
            )
            when (result) {
                is LeadApprovalResult.Success -> {
                    triggerNotificationResync(triggerSource = "lead_approved")
                    _toastMessage.emit(
                        m(
                            "تم اعتماد المهتم وتحويله لمستأجر وتحديث حالة الوحدة ${result.unitNumber} إلى مؤجرة",
                            "Lead converted to tenant and unit ${result.unitNumber} marked occupied"
                        )
                    )
                }
                is LeadApprovalResult.ValidationError -> _toastMessage.emit(result.message)
                is LeadApprovalResult.DuplicateLead -> _toastMessage.emit(result.reason)
                is LeadApprovalResult.DuplicateTenant -> _toastMessage.emit(result.reason)
                is LeadApprovalResult.AlreadyApproved -> _toastMessage.emit(
                    m("تم اعتماد هذا المهتم مسبقاً وحفظ سجل تحويله", "This lead has already been approved")
                )
                is LeadApprovalResult.UnitNotAvailable -> _toastMessage.emit(result.reason)
            }
            onResult?.invoke(result)
        }
    }

    // --- Calendar & Tasks ---
    fun saveTask(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.saveTask(task)
            val cancel = if (task.id != 0L && task.isCompleted) {
                listOf("task_due_${task.id}_", "task_overdue_${task.id}_")
            } else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_task")
            _toastMessage.emit(
                if (task.id == 0L) m("تمت إضافة المهمة وتفعيل تذكيرها المحلي", "Task added and local reminder enabled")
                else m("تم تحديث المهمة", "Task updated")
            )
        }
    }

    fun toggleTaskCompleted(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(task)
            val cancel = if (!task.isCompleted) {
                listOf("task_due_${task.id}_", "task_overdue_${task.id}_")
            } else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "toggle_task")
        }
    }

    fun deleteTask(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.deleteTask(task)
            triggerNotificationResync(
                cancelPrefixes = listOf("task_due_${task.id}_", "task_overdue_${task.id}_"),
                triggerSource = "delete_task"
            )
            _toastMessage.emit(m("تم حذف المهمة", "Task deleted"))
        }
    }

    // --- Communication Templates ---
    fun saveCommunicationTemplate(template: CommunicationTemplateEntity) {
        viewModelScope.launch {
            repository.saveCommunicationTemplate(template)
            _toastMessage.emit(
                if (template.id == 0L) m("تم حفظ قالب التواصل", "Communication template saved")
                else m("تم تحديث القالب", "Template updated")
            )
        }
    }

    fun deleteCommunicationTemplate(template: CommunicationTemplateEntity) {
        viewModelScope.launch {
            repository.deleteCommunicationTemplate(template)
            _toastMessage.emit(m("تم حذف قالب التواصل", "Communication template deleted"))
        }
    }

    // --- Contact Export Templates ---
    fun saveContactExportTemplate(template: ContactExportTemplateEntity) {
        viewModelScope.launch {
            repository.saveContactExportTemplate(template)
            _toastMessage.emit(
                if (template.id == 0L) m("تم حفظ نموذج تصدير جهات الاتصال", "Contact export template saved")
                else m("تم تحديث نموذج تصدير جهات الاتصال", "Contact export template updated")
            )
        }
    }

    fun setDefaultContactExportTemplate(templateId: Long) {
        viewModelScope.launch {
            if (repository.setDefaultContactExportTemplate(templateId)) {
                _toastMessage.emit(m("تم تعيين النموذج الافتراضي", "Default template updated"))
            }
        }
    }

    fun duplicateContactExportTemplate(template: ContactExportTemplateEntity) {
        viewModelScope.launch {
            repository.duplicateContactExportTemplate(template, lang())
            _toastMessage.emit(m("تم نسخ نموذج التصدير", "Template duplicated"))
        }
    }

    fun deleteContactExportTemplate(template: ContactExportTemplateEntity) {
        viewModelScope.launch {
            when (repository.deleteContactExportTemplate(template.id)) {
                ContactExportTemplateDeleteResult.Deleted ->
                    _toastMessage.emit(m("تم حذف نموذج التصدير", "Contact export template deleted"))
                ContactExportTemplateDeleteResult.CannotDeleteDefault ->
                    _toastMessage.emit(
                        m(
                            "لا يمكن حذف النموذج الافتراضي قبل تعيين نموذج افتراضي بديل",
                            "Cannot delete the default template until another default is assigned"
                        )
                    )
                ContactExportTemplateDeleteResult.NotFound -> Unit
            }
        }
    }

    fun copyDocumentUri(uri: Uri, prefix: String, onCopied: (String, String) -> Unit) {
        viewModelScope.launch {
            val result = repository.copyUriToInternalFile(uri, prefix)
            if (result != null) {
                onCopied(result.first, result.second)
                _toastMessage.emit(m("تم إرفاق الملف بنجاح", "File attached successfully"))
            } else {
                _toastMessage.emit(m("فشل إرفاق الملف: تعذر قراءته أو الملف فارغ", "Failed to attach file: unreadable or empty"))
            }
        }
    }

    fun copyDocumentUrisOrdered(
        uris: List<Uri>,
        prefix: String,
        onCopiedBatch: (List<Pair<String, String>>) -> Unit
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val batch = repository.copyDocumentUrisOrdered(uris, prefix)
            if (batch.isNotEmpty()) {
                onCopiedBatch(batch)
                val msg = if (batch.size == 1) {
                    m("تم إرفاق الملف بنجاح", "File attached successfully")
                } else {
                    m("تم إرفاق ${batch.size} ملفات بالترتيب بنجاح", "Attached ${batch.size} files in order")
                }
                _toastMessage.emit(msg)
            } else {
                _toastMessage.emit(m("فشل إرفاق الملفات: تعذر قراءتها أو فارغة", "Failed to attach files: unreadable or empty"))
            }
        }
    }

    fun appendTenantDocuments(
        tenantId: Long,
        field: PropertyRepository.TenantDocumentField,
        uris: List<Uri>
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val batch = repository.appendTenantDocuments(tenantId, field, uris)
            if (batch.isNotEmpty()) {
                val msg = if (batch.size == 1) {
                    m("تم إرفاق الملف بنجاح", "File attached successfully")
                } else {
                    m("تم إرفاق ${batch.size} ملفات بالترتيب بنجاح", "Attached ${batch.size} files in order")
                }
                _toastMessage.emit(msg)
            } else {
                _toastMessage.emit(m("فشل إرفاق الملفات: تعذر قراءتها أو فارغة", "Failed to attach files: unreadable or empty"))
            }
        }
    }

    fun copyOrderedMediaUris(
        uris: List<Uri>,
        prefix: String,
        onComplete: (MediaBatchCopyResult) -> Unit
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val batch = repository.copyOrderedMediaUris(uris, prefix, lang())
            if (batch.failedItems.isNotEmpty()) {
                val firstFail = batch.failedItems.first()
                val summary = if (batch.copiedItems.isNotEmpty()) {
                    m(
                        "تم إرفاق ${batch.copiedItems.size} ملف، وفشل ${batch.failedItems.size}: ${firstFail.reason}",
                        "Attached ${batch.copiedItems.size} file(s), ${batch.failedItems.size} failed: ${firstFail.reason}"
                    )
                } else {
                    firstFail.reason
                }
                _toastMessage.emit(summary)
            } else if (batch.copiedItems.isNotEmpty()) {
                _toastMessage.emit(
                    m(
                        "تم إرفاق ${batch.copiedItems.size} وسائط بنجاح بالترتيب المحدد",
                        "Attached ${batch.copiedItems.size} media file(s) in selected order"
                    )
                )
            }
            onComplete(batch)
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            repository.seedDemoPortfolio()
            triggerNotificationResync(triggerSource = "load_demo")
            _toastMessage.emit(m("تم تحميل البيانات النموذجية بنجاح", "Demo data loaded successfully"))
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
            withContext(Dispatchers.IO) {
                LocalNotificationScheduler.cancelScheduledAlarm(getApplication())
                LocalNotificationScheduler.cancelAllSystemNotifications(getApplication())
            }
            _toastMessage.emit(m("تم مسح جميع البيانات", "All portfolio data cleared"))
        }
    }

    fun deleteAllDataAndAccounts() {
        viewModelScope.launch {
            repository.wipeAllDataAndAccounts()
            withContext(Dispatchers.IO) {
                LocalNotificationScheduler.cancelScheduledAlarm(getApplication())
                LocalNotificationScheduler.cancelAllSystemNotifications(getApplication())
            }
            _isUnlocked.value = false
            _pinError.value = null
            _toastMessage.emit(m("تم حذف جميع البيانات والحسابات وإعادة ضبط التطبيق", "All data and accounts wiped; app reset"))
        }
    }

    // --- Storage Optimization & Memory Dashboard ---
    fun refreshStorageOptimizationStats(includeOrphanScan: Boolean = true) {
        viewModelScope.launch {
            if (includeOrphanScan) {
                _storageOptimizationStats.value = _storageOptimizationStats.value.copy(isScanningOrphans = true)
            }
            val computed = runCatching {
                repository.getStorageOptimizationStats(includeOrphanScan = includeOrphanScan)
            }.getOrNull()
            if (computed != null) {
                _storageOptimizationStats.value = computed.copy(
                    isOptimizing = _storageOptimizationStats.value.isOptimizing,
                    isScanningOrphans = false,
                    lastRunTimestampMillis = _storageOptimizationStats.value.lastRunTimestampMillis
                )
            } else {
                _storageOptimizationStats.value = _storageOptimizationStats.value.copy(isScanningOrphans = false)
            }
        }
    }

    fun optimizeExistingFilesNow() {
        if (_storageOptimizationStats.value.isOptimizing) return
        viewModelScope.launch {
            _storageOptimizationStats.value = _storageOptimizationStats.value.copy(isOptimizing = true, lastErrorMessage = null)
            try {
                val report = repository.optimizeExistingFiles()
                val refreshed = repository.getStorageOptimizationStats(includeOrphanScan = true)
                _storageOptimizationStats.value = refreshed.copy(
                    isOptimizing = false,
                    lastRunTimestampMillis = System.currentTimeMillis(),
                    lastErrorMessage = if (report.failedCount > 0) {
                        m("تعذر ضغط ${report.failedCount} ملف وتم التراجع بأمان", "${report.failedCount} files failed safely with rollback")
                    } else null
                )
                val savedLabel = Formatters.formatFileSize(report.bytesSaved)
                _toastMessage.emit(
                    if (report.optimizedCount > 0) {
                        m(
                            "تم تحسين ${report.optimizedCount} ملف وتوفير $savedLabel",
                            "Optimized ${report.optimizedCount} files and saved $savedLabel"
                        )
                    } else {
                        m("جميع الملفات محسّنة بالفعل", "All managed files are already optimized")
                    }
                )
            } catch (t: Throwable) {
                _storageOptimizationStats.value = _storageOptimizationStats.value.copy(
                    isOptimizing = false,
                    lastErrorMessage = t.localizedMessage ?: m("فشل تحسين الملفات", "Optimization failed")
                )
                _toastMessage.emit(m("حدث خطأ أثناء تحسين الملفات وتم الحفاظ على الأصل", "Optimization failed safely; originals preserved"))
            }
        }
    }

    fun cleanOrphanFiles(paths: List<String>) {
        if (paths.isEmpty()) return
        viewModelScope.launch {
            val deletedCount = repository.cleanOrphanFiles(paths)
            refreshStorageOptimizationStats(includeOrphanScan = true)
            _toastMessage.emit(
                m(
                    "تم حذف $deletedCount ملف غير مرتبط بأمان",
                    "Safely removed $deletedCount unreferenced files"
                )
            )
        }
    }

    fun clearNonCriticalCachesNow() {
        viewModelScope.launch {
            val freed = repository.clearNonCriticalCaches()
            refreshStorageOptimizationStats(includeOrphanScan = true)
            _toastMessage.emit(
                m(
                    "تم تفريغ الكاش والصور المصغرة وتوفير ${Formatters.formatFileSize(freed)}",
                    "Cleared cache and thumbnails (${Formatters.formatFileSize(freed)})"
                )
            )
        }
    }

    fun updateStorageOptimizationPrefs(
        autoOptimizeMediaOnImport: Boolean,
        compressBeforeEncryptLocal: Boolean
    ) {
        viewModelScope.launch {
            repository.updateStorageOptimizationPrefs(autoOptimizeMediaOnImport, compressBeforeEncryptLocal)
        }
    }

    // --- Backup & Restore (Device / Google Drive / Encrypted / Size Estimation) ---
    private suspend fun buildCurrentBackupSnapshot(now: Long): BackupSnapshot {
        val state = uiState.value
        val extra = withContext(Dispatchers.IO) {
            BackupExtraTables(
                itemLogs = database.importBatchDao().getAllItemLogsOnce(),
                formDrafts = database.formDraftDao().getAllDraftsOnce(),
                paymentSchedules = repository.getPaymentSchedulesOnce(),
                scheduledInstallments = repository.getScheduledInstallmentsOnce(),
                paymentCollectionTransactions = repository.getPaymentCollectionTransactionsOnce(),
                contractScheduleAuditLogs = repository.getContractScheduleAuditLogsOnce(),
                legalActions = repository.getLegalActionsOnce(),
                legalActionEvents = repository.getLegalActionEventsOnce()
            )
        }
        return BackupSnapshot(
            exportedAtMillis = now,
            settings = state.settings,
            properties = state.properties,
            units = state.units,
            tenants = state.tenants,
            customSchedules = state.customSchedules,
            payments = state.payments,
            expenses = state.expenses,
            marketingOffers = state.marketingOffers,
            marketingLeads = state.marketingLeads,
            tasks = state.tasks,
            communicationTemplates = state.communicationTemplates,
            userAccounts = state.userAccounts,
            leaseGroups = state.leaseGroups,
            leaseGroupUnits = state.leaseGroupUnits,
            personUnitRoles = state.personUnitRoles,
            importedAttachments = state.importedAttachments,
            importBatches = state.importBatches,
            importItemLogs = extra.itemLogs,
            formDrafts = extra.formDrafts,
            paymentSchedules = extra.paymentSchedules,
            scheduledInstallments = extra.scheduledInstallments,
            paymentCollectionTransactions = extra.paymentCollectionTransactions,
            contractScheduleAuditLogs = extra.contractScheduleAuditLogs,
            legalActions = extra.legalActions,
            legalActionEvents = extra.legalActionEvents,
            contactExportTemplates = state.contactExportTemplates,
            sourceSchemaVersion = BackupManager.CURRENT_SCHEMA_VERSION,
            hasV8SchedulePayload = true
        )
    }

    fun dismissBackupError() {
        _backupErrorMessage.value = null
    }

    private fun tryAcquireBackupOperationLock(): Boolean {
        if (!backupOperationLock.compareAndSet(false, true)) {
            _toastMessage.tryEmit(
                m(
                    "توجد عملية نسخ احتياطي أو استعادة قيد التنفيذ حالياً، يرجى الانتظار حتى اكتمالها",
                    "A backup or restore operation is already in progress. Please wait for it to finish."
                )
            )
            return false
        }
        return true
    }

    private fun updateBackupProgressMonotonic(candidate: BackupProgressState) {
        val current = _backupProgress.value
        val clampedFraction = if (current.isActive && current.isRestore == candidate.isRestore) {
            candidate.progressFraction.coerceIn(current.progressFraction, 1.0f)
        } else {
            candidate.progressFraction.coerceIn(0f, 1.0f)
        }
        _backupProgress.value = candidate.copy(progressFraction = clampedFraction)
    }

    private fun buildBackupFailureReason(t: Throwable, isRestore: Boolean): String {
        val rawDetail = t.localizedMessage?.trim().orEmpty().take(160)
        val lower = rawDetail.lowercase()
        val preservedSuffix = if (isRestore) {
            m(" بقيت بياناتك الحالية سليمة دون أي تغيير.", " Your existing data remains intact.")
        } else {
            ""
        }
        return when {
            t is BackupPassphraseRequiredException -> m(
                "هذه النسخة مشفرة وتتطلب إدخال كلمة المرور لفك التشفير.",
                "This backup archive is encrypted and requires a passphrase."
            )
            t is BackupInvalidPassphraseOrCorruptException -> m(
                "كلمة مرور فك التشفير غير صحيحة أو أن ملف التشفير تالف.",
                "Incorrect decryption passphrase or corrupted encrypted archive."
            ) + preservedSuffix
            lower.contains("checksum mismatch") -> m(
                "فشل التحقق من تطابق البصمة الرقمية (SHA-256) لبعض مرفقات النسخة الاحتياطية.",
                "SHA-256 checksum verification failed for one or more backup attachments."
            ) + preservedSuffix
            lower.contains("missing backup.json") || lower.contains("missing file entry") || lower.contains("unrecognized") || lower.contains("unsupported") -> m(
                "ملف النسخة الاحتياطية غير مكتمل أو بصيغة غير صالحة.",
                "Backup archive is incomplete or in an unsupported format."
            ) + preservedSuffix
            lower.contains("enospc") || lower.contains("no space") -> m(
                "لا توجد مساحة تخزين كافية لإتمام العملية.",
                "Insufficient storage space to complete the operation."
            ) + preservedSuffix
            rawDetail.isNotBlank() -> {
                val base = if (isRestore) {
                    m("تعذرت استعادة النسخة الاحتياطية", "Backup restore failed")
                } else {
                    m("تعذر حفظ النسخة الاحتياطية", "Backup creation failed")
                }
                "$base: $rawDetail.$preservedSuffix"
            }
            else -> {
                val base = if (isRestore) {
                    m("تعذرت استعادة النسخة الاحتياطية لسبب غير متوقع.", "Backup restore failed due to an unexpected error.")
                } else {
                    m("تعذر حفظ النسخة الاحتياطية لسبب غير متوقع.", "Backup creation failed due to an unexpected error.")
                }
                "$base$preservedSuffix"
            }
        }
    }

    private fun queryUriSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) c.getLong(idx) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
    }

    fun refreshBackupSizeEstimate() {
        if (backupOperationLock.get()) return
        viewModelScope.launch {
            val est = runCatching {
                val snapshot = withContext(Dispatchers.IO) {
                    buildCurrentBackupSnapshot(System.currentTimeMillis())
                }
                withContext(Dispatchers.IO) {
                    BackupManager.estimateBackupArchive(snapshot)
                }
            }.getOrNull()
            if (est != null) {
                _backupSizeEstimate.value = est
            }
        }
    }

    fun exportBackupToUri(uri: Uri, passphrase: String? = null) {
        if (!tryAcquireBackupOperationLock()) return
        val context = getApplication<Application>()
        _backupErrorMessage.value = null
        _isExporting.value = true
        _backupProgress.value = BackupProgressState(
            isActive = true,
            isRestore = false,
            progressFraction = 0.02f,
            stageAr = "جاري تجهيز البيانات للنسخ الاحتياطي...",
            stageEn = "Preparing backup snapshot..."
        )
        viewModelScope.launch {
            var operationSucceeded = false
            try {
                val now = System.currentTimeMillis()
                val exportResult = withContext(Dispatchers.IO) {
                    val snapshot = buildCurrentBackupSnapshot(now)
                    val writeResult = context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        val progressMapper: (com.example.utils.BackupProgressUpdate) -> Unit = { upd ->
                            updateBackupProgressMonotonic(
                                BackupProgressState(
                                    isActive = true,
                                    isRestore = false,
                                    progressFraction = (0.04f + upd.fraction * 0.86f).coerceIn(0.04f, 0.90f),
                                    processedCount = upd.processedCount,
                                    totalCount = upd.totalCount,
                                    processedBytes = upd.processedBytes,
                                    totalBytes = upd.totalBytes,
                                    stageAr = upd.stageAr,
                                    stageEn = upd.stageEn
                                )
                            )
                        }
                        if (!passphrase.isNullOrBlank()) {
                            BackupManager.writeEncryptedBackupArchive(outputStream, snapshot, passphrase, onProgress = progressMapper)
                        } else {
                            BackupManager.writeBackupArchive(outputStream, snapshot, onProgress = progressMapper)
                        }
                    } ?: error("Cannot open output stream for destination file")

                    if (writeResult.compressedArchiveBytes <= 0L) {
                        error("Written backup archive is empty")
                    }

                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = false,
                            progressFraction = 0.94f,
                            processedCount = writeResult.includedFilesCount.coerceAtLeast(1),
                            totalCount = writeResult.includedFilesCount.coerceAtLeast(1),
                            processedBytes = writeResult.compressedArchiveBytes,
                            totalBytes = writeResult.compressedArchiveBytes,
                            stageAr = "جاري التحقق النهائي من سلامة الملف المحفوظ...",
                            stageEn = "Verifying saved backup archive integrity..."
                        )
                    )

                    val streamCheck = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { readBack ->
                            BackupManager.verifyBackupStreamHeader(
                                inputStream = readBack,
                                expectEncrypted = !passphrase.isNullOrBlank()
                            )
                        }
                    }.getOrNull()
                    if (streamCheck == false) {
                        error("Saved backup file header verification failed")
                    }
                    writeResult
                }

                _lastBackupExportResult.value = exportResult
                repository.updateLastBackupMillis(now)
                updateBackupProgressMonotonic(
                    BackupProgressState(
                        isActive = true,
                        isRestore = false,
                        progressFraction = 1.0f,
                        processedCount = exportResult.includedFilesCount.coerceAtLeast(1),
                        totalCount = exportResult.includedFilesCount.coerceAtLeast(1),
                        processedBytes = exportResult.compressedArchiveBytes,
                        totalBytes = exportResult.compressedArchiveBytes,
                        stageAr = "اكتمل حفظ النسخة الاحتياطية والتحقق منها",
                        stageEn = "Backup saved and verified"
                    )
                )
                operationSucceeded = true

                val savedBytes = (exportResult.originalPayloadBytes - exportResult.compressedArchiveBytes).coerceAtLeast(0L)
                val msg = if (exportResult.isEncrypted) {
                    m(
                        "تم حفظ النسخة المشفرة (${Formatters.formatFileSize(exportResult.compressedArchiveBytes)}) بنجاح",
                        "Encrypted backup saved (${Formatters.formatFileSize(exportResult.compressedArchiveBytes)})"
                    )
                } else if (exportResult.includedFilesCount > 0) {
                    m(
                        "تم حفظ النسخة مع ${exportResult.includedFilesCount} مرفق وتوفير ${Formatters.formatFileSize(savedBytes)}",
                        "Backup saved with ${exportResult.includedFilesCount} files (saved ${Formatters.formatFileSize(savedBytes)})"
                    )
                } else {
                    m("تم حفظ النسخة الاحتياطية بنجاح", "Backup saved successfully")
                }
                _toastMessage.emit(msg)
            } catch (t: Throwable) {
                val reason = buildBackupFailureReason(t, isRestore = false)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                _backupProgress.value = BackupProgressState()
                _isExporting.value = false
                backupOperationLock.set(false)
                if (operationSucceeded) {
                    refreshBackupSizeEstimate()
                }
            }
        }
    }

    fun shareBackupToGoogleDrive(passphrase: String? = null) {
        if (!tryAcquireBackupOperationLock()) return
        val state = uiState.value
        val context = getApplication<Application>()
        _backupErrorMessage.value = null
        _isExporting.value = true
        _backupProgress.value = BackupProgressState(
            isActive = true,
            isRestore = false,
            progressFraction = 0.02f,
            stageAr = "جاري تجهيز ملف النسخة للمشاركة...",
            stageEn = "Preparing backup archive for upload..."
        )
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val ext = if (!passphrase.isNullOrBlank()) "aqarenc" else "zip"
                val (file, exportResult) = withContext(Dispatchers.IO) {
                    val snapshot = buildCurrentBackupSnapshot(now)
                    val dir = File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
                    val outFile = File(dir, "AqarPlus_Backup_${Formatters.formatFileTimestamp(now)}.$ext")
                    val progressMapper: (com.example.utils.BackupProgressUpdate) -> Unit = { upd ->
                        updateBackupProgressMonotonic(
                            BackupProgressState(
                                isActive = true,
                                isRestore = false,
                                progressFraction = (0.04f + upd.fraction * 0.84f).coerceIn(0.04f, 0.88f),
                                processedCount = upd.processedCount,
                                totalCount = upd.totalCount,
                                processedBytes = upd.processedBytes,
                                totalBytes = upd.totalBytes,
                                stageAr = upd.stageAr,
                                stageEn = upd.stageEn
                            )
                        )
                    }
                    val res = outFile.outputStream().use { out ->
                        if (!passphrase.isNullOrBlank()) {
                            BackupManager.writeEncryptedBackupArchive(out, snapshot, passphrase, onProgress = progressMapper)
                        } else {
                            BackupManager.writeBackupArchive(out, snapshot, onProgress = progressMapper)
                        }
                    }
                    if (!outFile.exists() || outFile.length() <= 0L || res.compressedArchiveBytes <= 0L) {
                        error("Generated backup file is empty")
                    }
                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = false,
                            progressFraction = 0.93f,
                            processedCount = res.includedFilesCount.coerceAtLeast(1),
                            totalCount = res.includedFilesCount.coerceAtLeast(1),
                            processedBytes = outFile.length(),
                            totalBytes = outFile.length(),
                            stageAr = "جاري التحقق من سلامة النسخة قبل الرفع...",
                            stageEn = "Verifying archive integrity before upload..."
                        )
                    )
                    BackupManager.inspectBackupFile(outFile, passphrase = passphrase)
                    outFile to res
                }

                _lastBackupExportResult.value = exportResult
                repository.updateLastBackupMillis(now)
                updateBackupProgressMonotonic(
                    BackupProgressState(
                        isActive = true,
                        isRestore = false,
                        progressFraction = 1.0f,
                        processedCount = exportResult.includedFilesCount.coerceAtLeast(1),
                        totalCount = exportResult.includedFilesCount.coerceAtLeast(1),
                        processedBytes = file.length(),
                        totalBytes = file.length(),
                        stageAr = "اكتمل تجهيز النسخة والتحقق منها",
                        stageEn = "Backup verified and ready to share"
                    )
                )

                val shared = ReportExporter.shareToGoogleDriveOrChooser(
                    context = context,
                    file = file,
                    title = m("نسخة احتياطية - ${state.settings.officeName}", "Backup - ${state.settings.officeName}")
                )
                if (!shared) {
                    val shareErr = m("تعذر فتح تطبيق المشاركة لرفع النسخة الاحتياطية", "Unable to open share sheet for backup upload")
                    _backupErrorMessage.value = shareErr
                    _toastMessage.emit(shareErr)
                }
            } catch (t: Throwable) {
                val reason = buildBackupFailureReason(t, isRestore = false)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                _backupProgress.value = BackupProgressState()
                _isExporting.value = false
                backupOperationLock.set(false)
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri, passphrase: String? = null) {
        if (!tryAcquireBackupOperationLock()) return
        val context = getApplication<Application>()
        _backupErrorMessage.value = null
        _isExporting.value = true
        _backupProgress.value = BackupProgressState(
            isActive = true,
            isRestore = true,
            progressFraction = 0.02f,
            stageAr = "جاري قراءة ملف النسخة الاحتياطية...",
            stageEn = "Reading backup file..."
        )
        viewModelScope.launch {
            var stagingFile: File? = null
            var keepStagingForConfirmation = false
            try {
                val totalStreamBytes = withContext(Dispatchers.IO) { queryUriSize(context, uri) }
                stagingFile = withContext(Dispatchers.IO) {
                    val stagingDir = File(context.cacheDir, "restore_staging").apply { if (!exists()) mkdirs() }
                    val target = File(stagingDir, "pending_restore_${System.currentTimeMillis()}_${System.nanoTime()}.bak")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().buffered(16 * 1024).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var copied = 0L
                            var sinceReport = 0L
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                copied += read
                                sinceReport += read
                                if (sinceReport >= 64L * 1024L) {
                                    sinceReport = 0L
                                    val copyRatio = if (totalStreamBytes > 0L) {
                                        (copied.toFloat() / totalStreamBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0.5f
                                    }
                                    updateBackupProgressMonotonic(
                                        BackupProgressState(
                                            isActive = true,
                                            isRestore = true,
                                            progressFraction = 0.02f + copyRatio * 0.12f,
                                            processedCount = 0,
                                            totalCount = 1,
                                            processedBytes = copied,
                                            totalBytes = maxOf(totalStreamBytes, copied),
                                            stageAr = "جاري نسخ وقراءة ملف النسخة...",
                                            stageEn = "Copying & reading backup file..."
                                        )
                                    )
                                }
                            }
                        }
                    } ?: error("Cannot read backup file")
                    target
                }

                updateBackupProgressMonotonic(
                    BackupProgressState(
                        isActive = true,
                        isRestore = true,
                        progressFraction = 0.16f,
                        processedCount = 0,
                        totalCount = 1,
                        processedBytes = stagingFile.length(),
                        totalBytes = stagingFile.length(),
                        stageAr = "جاري فحص محتويات النسخة والتوقيع...",
                        stageEn = "Inspecting backup format & envelope..."
                    )
                )

                val archiveInspection = withContext(Dispatchers.IO) {
                    BackupManager.inspectBackupFile(stagingFile!!, passphrase = passphrase)
                }
                if (archiveInspection.inspection.isLegacySchema) {
                    _pendingLegacyBackupFile?.delete()
                    _pendingLegacyBackupFile = stagingFile
                    _pendingLegacyBackupRestore.value = archiveInspection.inspection
                    keepStagingForConfirmation = true
                    return@launch
                }

                val snapshot = withContext(Dispatchers.IO) {
                    BackupManager.readBackupArchiveFromFile(
                        file = stagingFile!!,
                        targetFilesDir = context.filesDir,
                        passphrase = passphrase,
                        onProgress = { upd ->
                            updateBackupProgressMonotonic(
                                BackupProgressState(
                                    isActive = true,
                                    isRestore = true,
                                    progressFraction = (0.18f + upd.fraction * 0.48f).coerceIn(0.18f, 0.66f),
                                    processedCount = upd.processedCount,
                                    totalCount = upd.totalCount,
                                    processedBytes = upd.processedBytes,
                                    totalBytes = upd.totalBytes,
                                    stageAr = upd.stageAr,
                                    stageEn = upd.stageEn
                                )
                            )
                        }
                    )
                }

                repository.restoreBackupSnapshot(snapshot) { frac, processed, total, stageAr, stageEn ->
                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = true,
                            progressFraction = (0.66f + frac * 0.30f).coerceIn(0.66f, 0.96f),
                            processedCount = processed,
                            totalCount = total,
                            processedBytes = stagingFile?.length() ?: 0L,
                            totalBytes = stagingFile?.length() ?: 0L,
                            stageAr = stageAr,
                            stageEn = stageEn
                        )
                    )
                }

                updateBackupProgressMonotonic(
                    BackupProgressState(
                        isActive = true,
                        isRestore = true,
                        progressFraction = 0.98f,
                        processedCount = 1,
                        totalCount = 1,
                        processedBytes = stagingFile.length(),
                        totalBytes = stagingFile.length(),
                        stageAr = "جاري مزامنة الإشعارات والتحقق النهائي...",
                        stageEn = "Syncing schedules & finalizing verification..."
                    )
                )
                triggerNotificationResync(triggerSource = "restore_backup")
                refreshStorageOptimizationStats(includeOrphanScan = true)
                updateBackupProgressMonotonic(
                    BackupProgressState(
                        isActive = true,
                        isRestore = true,
                        progressFraction = 1.0f,
                        processedCount = 1,
                        totalCount = 1,
                        processedBytes = stagingFile.length(),
                        totalBytes = stagingFile.length(),
                        stageAr = "تمت استعادة النسخة الاحتياطية والتحقق منها",
                        stageEn = "Backup restored and verified"
                    )
                )
                _toastMessage.emit(m("تمت استعادة النسخة الاحتياطية بنجاح", "Backup restored successfully"))
            } catch (_: BackupPassphraseRequiredException) {
                _pendingEncryptedBackupFile?.delete()
                _pendingEncryptedBackupFile = stagingFile
                _pendingEncryptedRestorePrompt.value = true
                keepStagingForConfirmation = true
            } catch (t: Throwable) {
                val reason = buildBackupFailureReason(t, isRestore = true)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                if (!keepStagingForConfirmation) {
                    stagingFile?.delete()
                }
                _backupProgress.value = BackupProgressState()
                _isExporting.value = false
                backupOperationLock.set(false)
            }
        }
    }

    fun submitPendingEncryptedRestorePassphrase(passphrase: String) {
        if (!tryAcquireBackupOperationLock()) return
        val stagingFile = _pendingEncryptedBackupFile ?: run {
            _pendingEncryptedRestorePrompt.value = false
            backupOperationLock.set(false)
            return
        }
        val context = getApplication<Application>()
        _backupErrorMessage.value = null
        _isExporting.value = true
        _backupProgress.value = BackupProgressState(
            isActive = true,
            isRestore = true,
            progressFraction = 0.05f,
            processedBytes = 0L,
            totalBytes = stagingFile.length(),
            stageAr = "جاري التحقق من كلمة المرور وفك التشفير...",
            stageEn = "Verifying passphrase & decrypting archive..."
        )
        viewModelScope.launch {
            var keepStagingForLegacy = false
            try {
                val archiveInspection = withContext(Dispatchers.IO) {
                    BackupManager.inspectBackupFile(stagingFile, passphrase = passphrase)
                }
                _pendingEncryptedBackupFile = null
                _pendingEncryptedRestorePrompt.value = false
                if (archiveInspection.inspection.isLegacySchema) {
                    _pendingLegacyBackupFile?.delete()
                    _pendingLegacyBackupFile = stagingFile
                    _pendingLegacyBackupRestore.value = archiveInspection.inspection
                    keepStagingForLegacy = true
                    return@launch
                }
                val snapshot = withContext(Dispatchers.IO) {
                    BackupManager.readBackupArchiveFromFile(
                        file = stagingFile,
                        targetFilesDir = context.filesDir,
                        passphrase = passphrase,
                        onProgress = { upd ->
                            updateBackupProgressMonotonic(
                                BackupProgressState(
                                    isActive = true,
                                    isRestore = true,
                                    progressFraction = (0.12f + upd.fraction * 0.54f).coerceIn(0.12f, 0.66f),
                                    processedCount = upd.processedCount,
                                    totalCount = upd.totalCount,
                                    processedBytes = upd.processedBytes,
                                    totalBytes = upd.totalBytes,
                                    stageAr = upd.stageAr,
                                    stageEn = upd.stageEn
                                )
                            )
                        }
                    )
                }
                repository.restoreBackupSnapshot(snapshot) { frac, processed, total, stageAr, stageEn ->
                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = true,
                            progressFraction = (0.66f + frac * 0.30f).coerceIn(0.66f, 0.96f),
                            processedCount = processed,
                            totalCount = total,
                            processedBytes = stagingFile.length(),
                            totalBytes = stagingFile.length(),
                            stageAr = stageAr,
                            stageEn = stageEn
                        )
                    )
                }
                triggerNotificationResync(triggerSource = "restore_encrypted_backup")
                refreshStorageOptimizationStats(includeOrphanScan = true)
                updateBackupProgressMonotonic(
                    BackupProgressState(
                        isActive = true,
                        isRestore = true,
                        progressFraction = 1.0f,
                        processedCount = 1,
                        totalCount = 1,
                        processedBytes = stagingFile.length(),
                        totalBytes = stagingFile.length(),
                        stageAr = "تم فك التشفير واستعادة النسخة بنجاح",
                        stageEn = "Encrypted backup decrypted and verified"
                    )
                )
                _toastMessage.emit(m("تم فك التشفير واستعادة النسخة الاحتياطية بنجاح", "Encrypted backup decrypted and restored"))
            } catch (t: Throwable) {
                val reason = buildBackupFailureReason(t, isRestore = true)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                if (!keepStagingForLegacy && _pendingEncryptedBackupFile == null) {
                    stagingFile.delete()
                }
                _backupProgress.value = BackupProgressState()
                _isExporting.value = false
                backupOperationLock.set(false)
            }
        }
    }

    fun cancelPendingEncryptedRestore() {
        if (backupOperationLock.get()) return
        _pendingEncryptedBackupFile?.delete()
        _pendingEncryptedBackupFile = null
        _pendingEncryptedRestorePrompt.value = false
    }

    fun confirmPendingLegacyRestore() {
        if (!tryAcquireBackupOperationLock()) return
        val stagingFile = _pendingLegacyBackupFile ?: run {
            _pendingLegacyBackupRestore.value = null
            backupOperationLock.set(false)
            return
        }
        val legacyVersion = _pendingLegacyBackupRestore.value?.schemaVersion ?: 7
        _pendingLegacyBackupFile = null
        _pendingLegacyBackupRestore.value = null
        val context = getApplication<Application>()
        _backupErrorMessage.value = null
        _isExporting.value = true
        _backupProgress.value = BackupProgressState(
            isActive = true,
            isRestore = true,
            progressFraction = 0.05f,
            processedBytes = 0L,
            totalBytes = stagingFile.length(),
            stageAr = "جاري فك واستعادة النسخة القديمة (v$legacyVersion)...",
            stageEn = "Extracting legacy backup (v$legacyVersion)..."
        )
        viewModelScope.launch {
            try {
                val snapshot = withContext(Dispatchers.IO) {
                    BackupManager.readBackupArchiveFromFile(
                        file = stagingFile,
                        targetFilesDir = context.filesDir,
                        onProgress = { upd ->
                            updateBackupProgressMonotonic(
                                BackupProgressState(
                                    isActive = true,
                                    isRestore = true,
                                    progressFraction = (0.05f + upd.fraction * 0.50f).coerceIn(0.05f, 0.55f),
                                    processedCount = upd.processedCount,
                                    totalCount = upd.totalCount,
                                    processedBytes = upd.processedBytes,
                                    totalBytes = upd.totalBytes,
                                    stageAr = upd.stageAr,
                                    stageEn = upd.stageEn
                                )
                            )
                        }
                    )
                }
                repository.restoreBackupSnapshot(snapshot) { frac, processed, total, stageAr, stageEn ->
                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = true,
                            progressFraction = (0.55f + frac * 0.41f).coerceIn(0.55f, 0.96f),
                            processedCount = processed,
                            totalCount = total,
                            processedBytes = stagingFile.length(),
                            totalBytes = stagingFile.length(),
                            stageAr = stageAr,
                            stageEn = stageEn
                        )
                    )
                }
                triggerNotificationResync(triggerSource = "restore_legacy_backup_v$legacyVersion")
                refreshStorageOptimizationStats(includeOrphanScan = true)
                updateBackupProgressMonotonic(
                    BackupProgressState(
                        isActive = true,
                        isRestore = true,
                        progressFraction = 1.0f,
                        processedCount = 1,
                        totalCount = 1,
                        processedBytes = stagingFile.length(),
                        totalBytes = stagingFile.length(),
                        stageAr = "تمت استعادة النسخة القديمة ومصالحة الجداول",
                        stageEn = "Legacy backup restored and verified"
                    )
                )
                _toastMessage.emit(
                    m(
                        "تمت استعادة النسخة القديمة (v$legacyVersion) ومصالحة جدول الأقساط بنجاح",
                        "Legacy backup (v$legacyVersion) restored and schedules reconciled successfully"
                    )
                )
            } catch (t: Throwable) {
                val reason = buildBackupFailureReason(t, isRestore = true)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                stagingFile.delete()
                _backupProgress.value = BackupProgressState()
                _isExporting.value = false
                backupOperationLock.set(false)
            }
        }
    }

    fun cancelPendingLegacyRestore() {
        if (backupOperationLock.get()) return
        _pendingLegacyBackupFile?.delete()
        _pendingLegacyBackupFile = null
        _pendingLegacyBackupRestore.value = null
    }

    private data class BackupExtraTables(
        val itemLogs: List<com.example.data.local.ImportItemLogEntity>,
        val formDrafts: List<FormDraftEntity>,
        val paymentSchedules: List<com.example.data.local.PaymentScheduleEntity>,
        val scheduledInstallments: List<com.example.data.local.ScheduledInstallmentEntity>,
        val paymentCollectionTransactions: List<com.example.data.local.PaymentCollectionTransactionEntity>,
        val contractScheduleAuditLogs: List<com.example.data.local.ContractScheduleAuditLogEntity>,
        val legalActions: List<LegalActionEntity>,
        val legalActionEvents: List<LegalActionEventEntity>
    )

    // --- Legal Actions & Chronological Timeline ---
    fun saveLegalAction(
        action: LegalActionEntity,
        initialEventTitle: String? = null,
        initialEventNotes: String = ""
    ) {
        val isNew = action.id == 0L
        viewModelScope.launch {
            repository.saveLegalAction(
                action = action,
                initialEventTitle = initialEventTitle,
                initialEventNotes = initialEventNotes,
                languageCode = lang()
            )
            _toastMessage.emit(
                if (isNew) {
                    m("تم حفظ الإجراء القانوني وإضافته إلى السجل الزمني", "Legal procedure saved and logged to timeline")
                } else {
                    m("تم تحديث بيانات الإجراء القانوني", "Legal procedure updated")
                }
            )
        }
    }

    fun addLegalActionEvent(
        event: LegalActionEventEntity,
        updateParentStatus: Boolean = true
    ) {
        viewModelScope.launch {
            repository.addLegalActionTimelineEvent(
                event = event,
                updateParentStatus = updateParentStatus
            )
            _toastMessage.emit(m("تم تسجيل التحديث في السجل الزمني", "Timeline event recorded"))
        }
    }

    fun deleteLegalAction(action: LegalActionEntity) {
        viewModelScope.launch {
            repository.deleteLegalAction(action)
            _toastMessage.emit(m("تم حذف الإجراء القانوني", "Legal procedure deleted"))
        }
    }

    fun deleteLegalActionEvent(event: LegalActionEventEntity) {
        viewModelScope.launch {
            repository.deleteLegalActionEvent(event)
            _toastMessage.emit(m("تم حذف الحدث من السجل الزمني", "Timeline event deleted"))
        }
    }

    fun exportLegalActionsPdf(
        tenantId: Long? = null,
        viaWhatsApp: Boolean = false,
        viaEmail: Boolean = false
    ) {
        val state = uiState.value
        val context = getApplication<Application>()
        val targetTenant = tenantId?.let { id -> state.tenants.find { it.id == id } }
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateLegalActionsPdf(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    legalActions = state.legalActions,
                    legalActionEvents = state.legalActionEvents,
                    targetTenant = targetTenant
                )
                val title = if (targetTenant != null) {
                    m(
                        "ملف الإجراءات القانونية - ${targetTenant.fullName}",
                        "Legal Procedures Dossier - ${targetTenant.fullName}"
                    )
                } else {
                    m(
                        "سجل الإجراءات القانونية والمطالبات - ${state.settings.officeName}",
                        "Legal Procedures & Claims Register - ${state.settings.officeName}"
                    )
                }
                val emailBody = m(
                    "مرفق لكم ملف متابعة الإجراءات القانونية والسجل الزمني الصادر بتاريخ ${Formatters.formatDate(System.currentTimeMillis())}.",
                    "Attached is the legal procedures and timeline tracking dossier issued on ${Formatters.formatDate(System.currentTimeMillis())}."
                )
                when {
                    viaWhatsApp -> {
                        val ok = ReportExporter.shareToWhatsAppOrChooser(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            message = title
                        )
                        if (!ok) _toastMessage.emit(m("تعذر مشاركة ملف الإجراءات عبر واتساب", "Unable to share legal dossier via WhatsApp"))
                    }
                    viaEmail -> {
                        val ok = ReportExporter.shareViaEmail(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            subject = title,
                            body = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                        if (!ok) _toastMessage.emit(m("تعذر إرسال ملف الإجراءات عبر البريد الإلكتروني", "Unable to send legal dossier via email"))
                    }
                    else -> {
                        _exportedFileSheet.value = ExportedFileInfo(
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            title = m("ملف الإجراءات القانونية PDF", "Legal Procedures Dossier PDF"),
                            formatLabel = "PDF",
                            shareMessage = title,
                            emailSubject = title,
                            emailBody = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                    }
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("تعذر إنشاء ملف الإجراءات القانونية PDF", "Error generating legal procedures PDF"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    // --- Reports Export, Preview, Save & Sharing ---
    fun dismissExportedFileSheet() {
        _exportedFileSheet.value = null
    }

    fun openExportedFile(info: ExportedFileInfo) {
        val context = getApplication<Application>()
        val opened = ReportExporter.openFile(context, info.file, info.mimeType)
        if (!opened) {
            _toastMessage.tryEmit(
                m(
                    "لا يوجد تطبيق مثبت لفتح ملفات ${info.formatLabel}؛ يمكنك حفظ الملف أو مشاركته",
                    "No installed app to open ${info.formatLabel} files; you can save or share the file instead"
                )
            )
        }
    }

    fun shareExportedFile(info: ExportedFileInfo) {
        val context = getApplication<Application>()
        val shared = ReportExporter.shareFile(context, info.file, info.mimeType, info.title)
        if (!shared) {
            _toastMessage.tryEmit(m("تعذر فتح نافذة مشاركة الملف", "Unable to open file share sheet"))
        }
    }

    fun shareExportedFileWhatsApp(info: ExportedFileInfo) {
        val context = getApplication<Application>()
        val shared = ReportExporter.shareToWhatsAppOrChooser(
            context = context,
            file = info.file,
            mimeType = info.mimeType,
            message = info.shareMessage
        )
        if (!shared) {
            _toastMessage.tryEmit(m("تعذر مشاركة الملف عبر واتساب", "Unable to share file via WhatsApp"))
        }
    }

    fun shareExportedFileEmail(info: ExportedFileInfo) {
        val context = getApplication<Application>()
        val shared = ReportExporter.shareViaEmail(
            context = context,
            file = info.file,
            mimeType = info.mimeType,
            subject = info.emailSubject,
            body = info.emailBody.ifBlank { info.shareMessage },
            recipientEmail = info.recipientEmail
        )
        if (!shared) {
            _toastMessage.tryEmit(m("تعذر فتح تطبيق البريد الإلكتروني", "Unable to open email app"))
        }
    }

    fun saveExportedFileToDownloads(info: ExportedFileInfo, onNeedSafPicker: (ExportedFileInfo) -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val savedUri = ReportExporter.saveFileToDownloads(context, info.file, info.mimeType)
            if (savedUri != null) {
                _exportedFileSheet.value = null
                _toastMessage.emit(m("تم حفظ الملف في مجلد التنزيلات (Downloads/AqarPlus)", "File saved to Downloads/AqarPlus"))
            } else {
                onNeedSafPicker(info)
            }
        }
    }

    fun saveExportedFileToUri(info: ExportedFileInfo, destUri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val saved = ReportExporter.saveFileToUri(context, info.file, destUri)
            if (saved) {
                _exportedFileSheet.value = null
                _toastMessage.emit(m("تم حفظ الملف بنجاح", "File saved successfully"))
            } else {
                _toastMessage.emit(m("تعذر حفظ الملف في المسار المحدد", "Unable to save file to selected location"))
            }
        }
    }

    fun exportAndSharePdf(viaWhatsApp: Boolean = false, viaEmail: Boolean = false) {
        val state = uiState.value
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateFinancialReportPdf(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    payments = state.payments,
                    expenses = state.expenses,
                    legalActions = state.legalActions
                )
                val title = m(
                    "التقرير المالي الشامل - ${state.settings.officeName}",
                    "Comprehensive Financial Report - ${state.settings.officeName}"
                )
                val emailBody = m(
                    "مرفق لكم التقرير المالي الشامل الصادر بتاريخ ${Formatters.formatDate(System.currentTimeMillis())}.",
                    "Attached is the comprehensive financial report issued on ${Formatters.formatDate(System.currentTimeMillis())}."
                )
                when {
                    viaWhatsApp -> {
                        val ok = ReportExporter.shareToWhatsAppOrChooser(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            message = title
                        )
                        if (!ok) _toastMessage.emit(m("تعذر مشاركة ملف PDF عبر واتساب", "Unable to share PDF via WhatsApp"))
                    }
                    viaEmail -> {
                        val ok = ReportExporter.shareViaEmail(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            subject = title,
                            body = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                        if (!ok) _toastMessage.emit(m("تعذر إرسال التقرير عبر البريد الإلكتروني", "Unable to send report via email"))
                    }
                    else -> {
                        _exportedFileSheet.value = ExportedFileInfo(
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            title = m("التقرير المالي الشامل PDF", "Comprehensive Financial Report PDF"),
                            formatLabel = "PDF",
                            shareMessage = title,
                            emailSubject = title,
                            emailBody = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                    }
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("حدث خطأ أثناء إنشاء ملف PDF", "Error generating PDF file"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportContractsSummaryPdf(viaWhatsApp: Boolean = false, viaEmail: Boolean = false) {
        val state = uiState.value
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateContractsSummaryPdf(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    payments = state.payments
                )
                val title = m(
                    "ملخص العقود الإيجارية - ${state.settings.officeName}",
                    "Lease Contracts Summary - ${state.settings.officeName}"
                )
                val emailBody = m(
                    "مرفق لكم ملخص العقود السارية والمنتهية والضمانات بتاريخ ${Formatters.formatDate(System.currentTimeMillis())}.",
                    "Attached is the active/expired lease contracts and deposits summary dated ${Formatters.formatDate(System.currentTimeMillis())}."
                )
                when {
                    viaWhatsApp -> {
                        val ok = ReportExporter.shareToWhatsAppOrChooser(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            message = title
                        )
                        if (!ok) _toastMessage.emit(m("تعذر مشاركة تقرير العقود عبر واتساب", "Unable to share contracts report via WhatsApp"))
                    }
                    viaEmail -> {
                        val ok = ReportExporter.shareViaEmail(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            subject = title,
                            body = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                        if (!ok) _toastMessage.emit(m("تعذر إرسال تقرير العقود عبر البريد الإلكتروني", "Unable to send contracts report via email"))
                    }
                    else -> {
                        _exportedFileSheet.value = ExportedFileInfo(
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            title = m("ملخص العقود الإيجارية PDF", "Lease Contracts Summary PDF"),
                            formatLabel = "PDF",
                            shareMessage = title,
                            emailSubject = title,
                            emailBody = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                    }
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("حدث خطأ أثناء إنشاء تقرير العقود PDF", "Error generating contracts PDF report"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportAndShareExcel(viaWhatsApp: Boolean = false) {
        val state = uiState.value
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateExcelWorkbook(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    payments = state.payments,
                    expenses = state.expenses,
                    legalActions = state.legalActions,
                    legalActionEvents = state.legalActionEvents
                )
                val title = m(
                    "كشف الحسابات Excel - ${state.settings.officeName}",
                    "Excel Accounts Workbook - ${state.settings.officeName}"
                )
                if (viaWhatsApp) {
                    val ok = ReportExporter.shareToWhatsAppOrChooser(
                        context = context,
                        file = file,
                        mimeType = ReportExporter.MIME_XLSX,
                        message = title
                    )
                    if (!ok) _toastMessage.emit(m("تعذر مشاركة ملف Excel عبر واتساب", "Unable to share Excel file via WhatsApp"))
                } else {
                    _exportedFileSheet.value = ExportedFileInfo(
                        file = file,
                        mimeType = ReportExporter.MIME_XLSX,
                        title = m("ملف الحسابات والبيانات Excel", "Accounts & Portfolio Excel Workbook"),
                        formatLabel = "XLSX",
                        shareMessage = title,
                        emailSubject = title,
                        emailBody = m(
                            "مرفق لكم ملف البيانات المالية بصيغة Excel (XLSX).",
                            "Attached is the financial portfolio data workbook in Excel (XLSX) format."
                        ),
                        recipientEmail = state.settings.companyEmail
                    )
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("حدث خطأ أثناء إنشاء ملف Excel", "Error generating Excel workbook"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    private fun resolveSingleReceiptContext(
        state: MainUiState,
        payment: PaymentEntity
    ): ResolvedReceiptContext = ReceiptContextResolver.resolve(
        payment = payment,
        tenants = state.tenants,
        properties = state.properties,
        units = state.units,
        payments = state.payments,
        scheduledInstallments = state.scheduledInstallments,
        sequenceResolution = state.paymentSequenceResolution,
        userAccounts = state.userAccounts,
        ownerName = state.settings.ownerName
    )

    fun exportComprehensivePdf(
        filter: ReportPeriodFilter = ReportPeriodFilter(),
        documentLanguage: DocumentLanguage? = null,
        viaWhatsApp: Boolean = false,
        viaEmail: Boolean = false
    ) {
        val state = uiState.value
        val context = getApplication<Application>()
        val effectiveDocLang = documentLanguage ?: DocumentLanguage.fromSetting(
            state.settings.reportDefaultLanguage,
            state.settings.languageCode
        )
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val snapshot = withContext(Dispatchers.Default) {
                    ReportsAnalyticsEngine.build(
                        properties = state.properties,
                        units = state.units,
                        tenants = state.tenants,
                        payments = state.payments,
                        expenses = state.expenses,
                        paymentSchedules = state.paymentSchedules,
                        scheduledInstallments = state.scheduledInstallments,
                        paymentCollections = state.paymentCollectionTransactions,
                        legalActions = state.legalActions,
                        sequenceResolution = state.paymentSequenceResolution,
                        filter = filter
                    )
                }
                val file = ComprehensivePdfReportGenerator.generate(
                    context = context,
                    settings = state.settings,
                    snapshot = snapshot,
                    sequenceResolution = state.paymentSequenceResolution,
                    documentLanguage = effectiveDocLang
                )
                val title = m(
                    "التقرير العقاري والمالي الشامل - ${state.settings.officeName}",
                    "Comprehensive Real Estate & Financial Report - ${state.settings.officeName}"
                )
                val emailBody = m(
                    "مرفق لكم التقرير العقاري والمالي والتحليلي الشامل الصادر بتاريخ ${Formatters.formatDate(System.currentTimeMillis())}.",
                    "Attached is the comprehensive real estate, financial & analytics report issued on ${Formatters.formatDate(System.currentTimeMillis())}."
                )
                when {
                    viaWhatsApp -> {
                        val ok = ReportExporter.shareToWhatsAppOrChooser(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            message = title
                        )
                        if (!ok) _toastMessage.emit(m("تعذر مشاركة التقرير الشامل عبر واتساب", "Unable to share comprehensive report via WhatsApp"))
                    }
                    viaEmail -> {
                        val ok = ReportExporter.shareViaEmail(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            subject = title,
                            body = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                        if (!ok) _toastMessage.emit(m("تعذر إرسال التقرير الشامل عبر البريد الإلكتروني", "Unable to send comprehensive report via email"))
                    }
                    else -> {
                        _exportedFileSheet.value = ExportedFileInfo(
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            title = m("التقرير التحليلي والمالي الشامل PDF", "Comprehensive Financial & Analytics Report PDF"),
                            formatLabel = "PDF",
                            shareMessage = title,
                            emailSubject = title,
                            emailBody = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                    }
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("تعذر إنشاء التقرير الشامل PDF", "Error generating comprehensive PDF report"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportComprehensiveExcel(
        filter: ReportPeriodFilter = ReportPeriodFilter(),
        documentLanguage: DocumentLanguage? = null,
        viaWhatsApp: Boolean = false
    ) {
        val state = uiState.value
        val context = getApplication<Application>()
        val effectiveDocLang = documentLanguage ?: DocumentLanguage.fromSetting(
            state.settings.reportDefaultLanguage,
            state.settings.languageCode
        )
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val snapshot = withContext(Dispatchers.Default) {
                    ReportsAnalyticsEngine.build(
                        properties = state.properties,
                        units = state.units,
                        tenants = state.tenants,
                        payments = state.payments,
                        expenses = state.expenses,
                        paymentSchedules = state.paymentSchedules,
                        scheduledInstallments = state.scheduledInstallments,
                        paymentCollections = state.paymentCollectionTransactions,
                        legalActions = state.legalActions,
                        sequenceResolution = state.paymentSequenceResolution,
                        filter = filter
                    )
                }
                val file = ComprehensiveExcelReportGenerator.generate(
                    context = context,
                    settings = state.settings,
                    snapshot = snapshot,
                    sequenceResolution = state.paymentSequenceResolution,
                    tenants = state.tenants,
                    documentLanguage = effectiveDocLang
                )
                val title = m(
                    "مصنف التحليلات والحسابات الشامل Excel - ${state.settings.officeName}",
                    "Comprehensive Analytics & Accounts Excel Workbook - ${state.settings.officeName}"
                )
                if (viaWhatsApp) {
                    val ok = ReportExporter.shareToWhatsAppOrChooser(
                        context = context,
                        file = file,
                        mimeType = ReportExporter.MIME_XLSX,
                        message = title
                    )
                    if (!ok) _toastMessage.emit(m("تعذر مشاركة ملف Excel الشامل عبر واتساب", "Unable to share comprehensive Excel file via WhatsApp"))
                } else {
                    _exportedFileSheet.value = ExportedFileInfo(
                        file = file,
                        mimeType = ReportExporter.MIME_XLSX,
                        title = m("مصنف التحليلات والحسابات Excel", "Comprehensive Analytics Excel Workbook"),
                        formatLabel = "XLSX",
                        shareMessage = title,
                        emailSubject = title,
                        emailBody = m(
                            "مرفق لكم مصنف التحليلات والحسابات الشامل بصيغة Excel (XLSX).",
                            "Attached is the comprehensive analytics and accounts workbook in Excel (XLSX) format."
                        ),
                        recipientEmail = state.settings.companyEmail
                    )
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("تعذر إنشاء مصنف Excel الشامل", "Error generating comprehensive Excel workbook"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportSingleReceiptPdf(
        payment: PaymentEntity,
        viaWhatsApp: Boolean = false,
        templateOverride: ReceiptTemplateType? = null,
        languageOverride: DocumentLanguage? = null
    ) {
        val state = uiState.value
        val context = getApplication<Application>()
        val ctx = resolveSingleReceiptContext(state, payment)
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateSingleReceiptPdf(
                    context = context,
                    settings = state.settings,
                    payment = payment,
                    tenantPhone = ctx.tenantPhone,
                    sequenceInfo = ctx.sequenceInfo,
                    tenant = ctx.tenant,
                    property = ctx.property,
                    unit = ctx.unit,
                    linkedUnits = ctx.linkedUnits,
                    linkedInstallment = ctx.linkedInstallment,
                    remainingBalanceAmount = ctx.remainingBalanceAmount,
                    activeEmployeeName = ctx.activeEmployeeName,
                    templateOverride = templateOverride,
                    languageOverride = languageOverride
                )
                val msg = m(
                    "سند قبض رقم ${payment.receiptNumber} - ${payment.tenantNameSnapshot}",
                    "Payment Receipt #${payment.receiptNumber} - ${payment.tenantNameSnapshot}"
                )
                if (viaWhatsApp) {
                    val ok = ReportExporter.shareToWhatsAppOrChooser(
                        context = context,
                        file = file,
                        mimeType = ReportExporter.MIME_PDF,
                        message = msg
                    )
                    if (!ok) _toastMessage.emit(m("تعذر مشاركة السند عبر واتساب", "Unable to share receipt via WhatsApp"))
                } else {
                    _exportedFileSheet.value = ExportedFileInfo(
                        file = file,
                        mimeType = ReportExporter.MIME_PDF,
                        title = m("سند قبض رقم ${payment.receiptNumber}", "Payment Receipt #${payment.receiptNumber}"),
                        formatLabel = "PDF",
                        shareMessage = msg,
                        emailSubject = msg,
                        emailBody = m(
                            "مرفق لكم إيصال الدفع المالي رقم ${payment.receiptNumber}.",
                            "Attached is payment receipt #${payment.receiptNumber}."
                        ),
                        recipientEmail = state.settings.companyEmail
                    )
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("تعذر إنشاء سند PDF", "Unable to generate receipt PDF"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportSingleReceiptImage(
        payment: PaymentEntity,
        viaWhatsApp: Boolean = false,
        templateOverride: ReceiptTemplateType? = null,
        languageOverride: DocumentLanguage? = null,
        asJpeg: Boolean = false
    ) {
        val state = uiState.value
        val context = getApplication<Application>()
        val ctx = resolveSingleReceiptContext(state, payment)
        val mime = if (asJpeg) ReportExporter.MIME_JPEG else ReportExporter.MIME_PNG
        val fmtLabel = if (asJpeg) "JPG" else "PNG"
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateSingleReceiptImage(
                    context = context,
                    settings = state.settings,
                    payment = payment,
                    tenantPhone = ctx.tenantPhone,
                    sequenceInfo = ctx.sequenceInfo,
                    tenant = ctx.tenant,
                    property = ctx.property,
                    unit = ctx.unit,
                    linkedUnits = ctx.linkedUnits,
                    linkedInstallment = ctx.linkedInstallment,
                    remainingBalanceAmount = ctx.remainingBalanceAmount,
                    activeEmployeeName = ctx.activeEmployeeName,
                    templateOverride = templateOverride,
                    languageOverride = languageOverride,
                    asJpeg = asJpeg
                )
                val msg = m(
                    "صورة سند قبض رقم ${payment.receiptNumber} - ${payment.tenantNameSnapshot}",
                    "Payment Receipt Image #${payment.receiptNumber} - ${payment.tenantNameSnapshot}"
                )
                if (viaWhatsApp) {
                    val ok = ReportExporter.shareToWhatsAppOrChooser(
                        context = context,
                        file = file,
                        mimeType = mime,
                        message = msg
                    )
                    if (!ok) _toastMessage.emit(m("تعذر مشاركة صورة السند عبر واتساب", "Unable to share receipt image via WhatsApp"))
                } else {
                    _exportedFileSheet.value = ExportedFileInfo(
                        file = file,
                        mimeType = mime,
                        title = m("صورة سند قبض رقم ${payment.receiptNumber}", "Receipt Image #${payment.receiptNumber}"),
                        formatLabel = fmtLabel,
                        shareMessage = msg,
                        emailSubject = msg,
                        emailBody = m(
                            "مرفق لكم صورة إيصال الدفع المالي رقم ${payment.receiptNumber}.",
                            "Attached is payment receipt image #${payment.receiptNumber}."
                        ),
                        recipientEmail = state.settings.companyEmail
                    )
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("تعذر إنشاء صورة الإيصال", "Unable to generate receipt image"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun shareSingleReceiptWithTenant(
        payment: PaymentEntity,
        templateOverride: ReceiptTemplateType? = null,
        languageOverride: DocumentLanguage? = null,
        asImage: Boolean = false
    ) {
        val state = uiState.value
        val context = getApplication<Application>()
        val ctx = resolveSingleReceiptContext(state, payment)
        val mime = if (asImage) ReportExporter.MIME_PNG else ReportExporter.MIME_PDF
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = if (asImage) {
                    ReportExporter.generateSingleReceiptImage(
                        context = context,
                        settings = state.settings,
                        payment = payment,
                        tenantPhone = ctx.tenantPhone,
                        sequenceInfo = ctx.sequenceInfo,
                        tenant = ctx.tenant,
                        property = ctx.property,
                        unit = ctx.unit,
                        linkedUnits = ctx.linkedUnits,
                        linkedInstallment = ctx.linkedInstallment,
                        remainingBalanceAmount = ctx.remainingBalanceAmount,
                        activeEmployeeName = ctx.activeEmployeeName,
                        templateOverride = templateOverride,
                        languageOverride = languageOverride,
                        asJpeg = false
                    )
                } else {
                    ReportExporter.generateSingleReceiptPdf(
                        context = context,
                        settings = state.settings,
                        payment = payment,
                        tenantPhone = ctx.tenantPhone,
                        sequenceInfo = ctx.sequenceInfo,
                        tenant = ctx.tenant,
                        property = ctx.property,
                        unit = ctx.unit,
                        linkedUnits = ctx.linkedUnits,
                        linkedInstallment = ctx.linkedInstallment,
                        remainingBalanceAmount = ctx.remainingBalanceAmount,
                        activeEmployeeName = ctx.activeEmployeeName,
                        templateOverride = templateOverride,
                        languageOverride = languageOverride
                    )
                }
                val msg = m(
                    "سند قبض رقم ${payment.receiptNumber} - ${payment.tenantNameSnapshot} (${Formatters.formatAmount(payment.amount, state.settings.currencySymbol)})",
                    "Payment Receipt #${payment.receiptNumber} - ${payment.tenantNameSnapshot} (${Formatters.formatAmount(payment.amount, state.settings.currencySymbol)})"
                )
                val ok = ReportExporter.shareToWhatsAppOrChooser(
                    context = context,
                    file = file,
                    mimeType = mime,
                    message = msg
                )
                if (!ok) {
                    val fallback = ReportExporter.shareFile(
                        context = context,
                        file = file,
                        mimeType = mime,
                        title = m("مشاركة الإيصال مع المستأجر", "Share Receipt with Tenant")
                    )
                    if (!fallback) {
                        _toastMessage.emit(m("تعذر مشاركة الإيصال", "Unable to share receipt"))
                    }
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("تعذر إنشاء الإيصال للمشاركة", "Unable to prepare receipt for sharing"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun downloadSingleReceiptPdf(
        payment: PaymentEntity,
        onNeedSafPicker: (ExportedFileInfo) -> Unit
    ) = downloadSingleReceipt(
        payment = payment,
        templateOverride = null,
        languageOverride = null,
        asImage = false,
        onNeedSafPicker = onNeedSafPicker
    )

    fun downloadSingleReceipt(
        payment: PaymentEntity,
        templateOverride: ReceiptTemplateType? = null,
        languageOverride: DocumentLanguage? = null,
        asImage: Boolean = false,
        onNeedSafPicker: (ExportedFileInfo) -> Unit
    ) {
        val state = uiState.value
        val context = getApplication<Application>()
        val ctx = resolveSingleReceiptContext(state, payment)
        val mime = if (asImage) ReportExporter.MIME_PNG else ReportExporter.MIME_PDF
        val fmtLabel = if (asImage) "PNG" else "PDF"
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = if (asImage) {
                    ReportExporter.generateSingleReceiptImage(
                        context = context,
                        settings = state.settings,
                        payment = payment,
                        tenantPhone = ctx.tenantPhone,
                        sequenceInfo = ctx.sequenceInfo,
                        tenant = ctx.tenant,
                        property = ctx.property,
                        unit = ctx.unit,
                        linkedUnits = ctx.linkedUnits,
                        linkedInstallment = ctx.linkedInstallment,
                        remainingBalanceAmount = ctx.remainingBalanceAmount,
                        activeEmployeeName = ctx.activeEmployeeName,
                        templateOverride = templateOverride,
                        languageOverride = languageOverride,
                        asJpeg = false
                    )
                } else {
                    ReportExporter.generateSingleReceiptPdf(
                        context = context,
                        settings = state.settings,
                        payment = payment,
                        tenantPhone = ctx.tenantPhone,
                        sequenceInfo = ctx.sequenceInfo,
                        tenant = ctx.tenant,
                        property = ctx.property,
                        unit = ctx.unit,
                        linkedUnits = ctx.linkedUnits,
                        linkedInstallment = ctx.linkedInstallment,
                        remainingBalanceAmount = ctx.remainingBalanceAmount,
                        activeEmployeeName = ctx.activeEmployeeName,
                        templateOverride = templateOverride,
                        languageOverride = languageOverride
                    )
                }
                val savedUri = ReportExporter.saveFileToDownloads(context, file, mime)
                if (savedUri != null) {
                    _toastMessage.emit(
                        m(
                            if (asImage) "تم حفظ صورة الإيصال في التنزيلات (Downloads/AqarPlus)"
                            else "تم تحميل الإيصال في مجلد التنزيلات (Downloads/AqarPlus)",
                            if (asImage) "Receipt image saved to Downloads/AqarPlus"
                            else "Receipt downloaded to Downloads/AqarPlus"
                        )
                    )
                } else {
                    val msg = m(
                        "سند قبض رقم ${payment.receiptNumber} - ${payment.tenantNameSnapshot}",
                        "Payment Receipt #${payment.receiptNumber} - ${payment.tenantNameSnapshot}"
                    )
                    onNeedSafPicker(
                        ExportedFileInfo(
                            file = file,
                            mimeType = mime,
                            title = m("سند قبض رقم ${payment.receiptNumber}", "Payment Receipt #${payment.receiptNumber}"),
                            formatLabel = fmtLabel,
                            shareMessage = msg,
                            emailSubject = msg,
                            emailBody = msg,
                            recipientEmail = state.settings.companyEmail
                        )
                    )
                }
            } catch (_: Exception) {
                _toastMessage.emit(m("تعذر تحميل الإيصال", "Unable to download receipt"))
            } finally {
                _isExporting.value = false
            }
        }
    }
}

private data class CoreDataBundle(
    val properties: List<PropertyEntity>,
    val units: List<UnitEntity>,
    val tenants: List<TenantEntity>,
    val customSchedules: List<CustomScheduleItemEntity>,
    val payments: List<PaymentEntity>,
    val expenses: List<ExpenseEntity>,
    val marketingOffers: List<MarketingOfferEntity>,
    val marketingLeads: List<MarketingLeadEntity>,
    val tasks: List<TaskEventEntity>,
    val communicationTemplates: List<CommunicationTemplateEntity>,
    val contactExportTemplates: List<ContactExportTemplateEntity>,
    val userAccounts: List<UserAccountEntity>,
    val notificationLogs: List<NotificationLogEntity>,
    val leaseGroups: List<LeaseGroupEntity>,
    val leaseGroupUnits: List<LeaseGroupUnitCrossRef>,
    val personUnitRoles: List<PersonUnitRoleEntity>,
    val importedAttachments: List<ImportedAttachmentEntity>,
    val importBatches: List<ImportBatchEntity>,
    val activeDrafts: List<FormDraftEntity>,
    val paymentSchedules: List<PaymentScheduleEntity>,
    val scheduledInstallments: List<ScheduledInstallmentEntity>,
    val paymentCollectionTransactions: List<PaymentCollectionTransactionEntity>,
    val contractScheduleAuditLogs: List<ContractScheduleAuditLogEntity>,
    val legalActions: List<LegalActionEntity>,
    val legalActionEvents: List<LegalActionEventEntity>
)
