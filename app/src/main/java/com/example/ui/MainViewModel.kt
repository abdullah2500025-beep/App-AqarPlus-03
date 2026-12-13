package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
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
import com.example.domain.payments.BalanceResolutionResult
import com.example.domain.payments.ClaimBalanceResult
import com.example.domain.payments.ClaimObligationGroup
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentApprovalState
import com.example.domain.payments.InstallmentBalanceResult
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.InstallmentStatusAutoUpdater
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.OverpaymentHandlingPolicy
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.PaymentClaimBalanceResolver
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
import com.example.storage.LocalFileCryptoEngine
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
import androidx.annotation.VisibleForTesting
import com.example.security.AppSessionGuard
import com.example.security.PinChangeOutcome
import com.example.security.PinCredentialState
import com.example.security.PinSecurityEngine
import com.example.security.PinVerifyOutcome
import com.example.data.local.SecuritySettingsLoadResult
import com.example.utils.ReportExporter
import com.example.ui.screens.CancelClaimFeedbackBus
import com.example.ui.screens.PaymentReversalFeedbackBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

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
    val buckets: List<HeroPeriodChartBucket>,
    val operatingRevenueCollected: Double = collectedTotal,
    val securityDepositsCollected: Double = 0.0,
    val advanceCollected: Double = 0.0,
    val otherFeesCollected: Double = 0.0,
    val unallocatedCollected: Double = 0.0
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
    val totalCancellationFees: Double,
    val rentCollectedTotal: Double = totalCollected,
    val operatingRevenueCollected: Double = totalCollected,
    val securityDepositsCollected: Double = 0.0,
    val advanceCollected: Double = 0.0,
    val otherFeesCollected: Double = 0.0,
    val unallocatedCollected: Double = 0.0,
    val pendingReviewExpected: Double = 0.0,
    val securityDepositsPending: Double = 0.0,
    val advancePending: Double = 0.0
)

object HeroDashboardStatsCalculator {

    private val VALID_DIRECT_COLLECTION_STATUSES = setOf(
        CollectionAllocationStatus.ALLOCATED.name
    )

    fun isRentCategory(category: PaymentCategory): Boolean = when (category) {
        PaymentCategory.RENT,
        PaymentCategory.DEBT -> true
        PaymentCategory.ADVANCE,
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

    fun deduplicateCollections(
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

    fun deduplicateUnlinkedCollections(
        collections: List<PaymentCollectionTransactionEntity>,
        paidPaymentIds: Set<Long> = emptySet()
    ): List<PaymentCollectionTransactionEntity> {
        return deduplicateCollections(collections).filter { tx ->
            val byLegacyId = tx.legacyPaymentId?.takeIf { it in paidPaymentIds }
            val byKeyId = ReportsAnalyticsEngine.extractLinkedPaymentIdFromKey(tx.transactionKey)
                ?.takeIf { it in paidPaymentIds }
            byLegacyId == null && byKeyId == null
        }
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

    private data class OperatingOpenClaim(
        val payment: PaymentEntity,
        val remainingDisplay: Double
    )

    private fun extractOperatingOpenClaims(
        resolvedBalances: BalanceResolutionResult,
        instById: Map<Long, ScheduledInstallmentEntity>,
        legacyPaymentIdToInst: Map<Long, ScheduledInstallmentEntity>
    ): List<OperatingOpenClaim> {
        val result = ArrayList<OperatingOpenClaim>()
        resolvedBalances.claimBalances.forEach { cb ->
            val payment = cb.payment
            if (!payment.isUnpaidOpen || payment.statusEnum == PaymentStatus.REVERSED) return@forEach
            if (!cb.isCanonical || cb.isDisplayOnlyConflict) return@forEach
            if (cb.obligationGroup == ClaimObligationGroup.REVERSED_OR_CANCELLED) return@forEach
            val linkedInst = cb.linkedInstallmentId?.let { instById[it] }
                ?: legacyPaymentIdToInst[payment.id]
            if (linkedInst != null && (linkedInst.status == InstallmentStatus.CANCELLED.name ||
                    linkedInst.approvalState == InstallmentApprovalState.PENDING_REVIEW.name)
            ) {
                return@forEach
            }
            val effectiveCategory = ReportsAnalyticsEngine.resolveBaseCategoryForPayment(payment, instById)
            if (!ReportsAnalyticsEngine.isOperatingRevenueCategory(effectiveCategory)) {
                return@forEach
            }
            val effectiveUnpaid = MoneyHalala.toDisplayDouble(cb.effectiveRemainingHalalas)
            if (effectiveUnpaid > 0.004) {
                result.add(OperatingOpenClaim(payment = payment, remainingDisplay = effectiveUnpaid))
            }
        }
        return result
    }

    private fun computePeriodStatsPrepared(
        period: HeroPeriodKind,
        paidPayments: List<PaymentEntity>,
        dedupAllUnlinked: List<PaymentCollectionTransactionEntity>,
        reallocatedHalalasByPaymentId: Map<Long, Long>,
        instById: Map<Long, ScheduledInstallmentEntity>,
        instByKey: Map<String, ScheduledInstallmentEntity>,
        operatingOpenClaims: List<OperatingOpenClaim>,
        nowMillis: Long,
        timeZone: TimeZone
    ): HeroPeriodStats {
        val (periodStart, periodEnd) = when (period) {
            HeroPeriodKind.WEEKLY -> weekBounds(nowMillis, timeZone)
            HeroPeriodKind.MONTHLY -> monthBounds(nowMillis, timeZone)
            HeroPeriodKind.YEARLY -> yearBounds(nowMillis, timeZone)
        }

        val rawBuckets = buildEmptyBuckets(period, periodStart, periodEnd, timeZone)
        val bucketPending = DoubleArray(rawBuckets.size)
        val bucketDueCount = IntArray(rawBuckets.size)
        var totalPending = 0.0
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

        val cashFlow = ReportsAnalyticsEngine.computeCashFlowSummary(
            paidPayments = paidPayments,
            unlinkedCollections = dedupAllUnlinked,
            reallocatedHalalasByPaymentId = reallocatedHalalasByPaymentId,
            instById = instById,
            instByKey = instByKey,
            bucketIndexResolver = ::findBucketIndex
        )

        operatingOpenClaims.forEach { claim ->
            val bIdx = findBucketIndex(claim.payment.dueDateMillis)
            if (bIdx >= 0) {
                totalPending += claim.remainingDisplay
                dueCount++
                bucketPending[bIdx] += claim.remainingDisplay
                bucketDueCount[bIdx]++
            }
        }

        val finalBuckets = rawBuckets.mapIndexed { idx, spec ->
            HeroPeriodChartBucket(
                index = idx,
                labelAr = spec.labelAr,
                labelEn = spec.labelEn,
                startMillis = spec.firstStart,
                endMillis = spec.firstEnd,
                collectedTotal = cashFlow.bucketCashByIndex[idx] ?: 0.0,
                rentCollected = cashFlow.bucketRentByIndex[idx] ?: 0.0,
                nonRentCollected = cashFlow.bucketNonRentByIndex[idx] ?: 0.0,
                pendingAmount = bucketPending[idx],
                paidCount = cashFlow.bucketPaidCountByIndex[idx] ?: 0,
                dueCount = bucketDueCount[idx]
            )
        }

        return HeroPeriodStats(
            period = period,
            startMillis = periodStart,
            endMillis = periodEnd,
            collectedTotal = cashFlow.grossCashInflowTotal,
            rentCollected = cashFlow.rentCollected,
            nonRentCollected = cashFlow.nonRentCollected,
            pendingAmount = totalPending,
            paidCount = cashFlow.totalCashEventsCount,
            dueCount = dueCount,
            buckets = finalBuckets,
            operatingRevenueCollected = cashFlow.operatingRevenueCollected,
            securityDepositsCollected = cashFlow.securityDepositsCollected,
            advanceCollected = cashFlow.advanceCollected,
            otherFeesCollected = cashFlow.otherFeesCollected,
            unallocatedCollected = cashFlow.unallocatedCollected
        )
    }

    fun computePeriodStats(
        period: HeroPeriodKind,
        payments: List<PaymentEntity>,
        collections: List<PaymentCollectionTransactionEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        installments: List<ScheduledInstallmentEntity> = emptyList(),
        balanceResolution: BalanceResolutionResult? = null
    ): HeroPeriodStats {
        val dedupPayments = deduplicatePayments(payments)
        val dedupCollections = deduplicateCollections(collections)
        val distinctInstallments = installments.distinctBy {
            it.installmentKey.ifBlank { "id:${it.id}" }
        }
        val instById = distinctInstallments.associateBy { it.id }
        val instByKey = distinctInstallments.associateBy { it.installmentKey }
        val legacyPaymentIdToInst = HashMap<Long, ScheduledInstallmentEntity>(distinctInstallments.size)
        for (inst in distinctInstallments) {
            val legacyId = inst.legacyPaymentId ?: continue
            legacyPaymentIdToInst.putIfAbsent(legacyId, inst)
        }
        val resolvedBalances = balanceResolution ?: PaymentClaimBalanceResolver.resolve(
            installments = distinctInstallments,
            payments = dedupPayments,
            transactions = dedupCollections
        )

        val collectionIndex = ReportsAnalyticsEngine.buildCollectionReconciliationIndex(
            dedupPaymentsAll = dedupPayments,
            dedupCollectionsAll = dedupCollections,
            instById = instById,
            instByKey = instByKey
        )
        val paidPayments = dedupPayments.filter { it.statusEnum == PaymentStatus.PAID }
        val operatingOpenClaims = extractOperatingOpenClaims(
            resolvedBalances = resolvedBalances,
            instById = instById,
            legacyPaymentIdToInst = legacyPaymentIdToInst
        )

        return computePeriodStatsPrepared(
            period = period,
            paidPayments = paidPayments,
            dedupAllUnlinked = collectionIndex.effectiveUnlinkedCollections,
            reallocatedHalalasByPaymentId = collectionIndex.reallocatedLegacyHalalasByPaymentId,
            instById = instById,
            instByKey = instByKey,
            operatingOpenClaims = operatingOpenClaims,
            nowMillis = nowMillis,
            timeZone = timeZone
        )
    }

    fun computePortfolioSummary(
        payments: List<PaymentEntity>,
        collections: List<PaymentCollectionTransactionEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        installments: List<ScheduledInstallmentEntity> = emptyList(),
        balanceResolution: BalanceResolutionResult? = null
    ): HeroPortfolioSummary {
        val dedupPayments = deduplicatePayments(payments)
        val dedupCollections = deduplicateCollections(collections)
        val distinctInstallments = installments.distinctBy {
            it.installmentKey.ifBlank { "id:${it.id}" }
        }
        val instById = distinctInstallments.associateBy { it.id }
        val instByKey = distinctInstallments.associateBy { it.installmentKey }
        val legacyPaymentIdToInst = HashMap<Long, ScheduledInstallmentEntity>(distinctInstallments.size)
        for (inst in distinctInstallments) {
            val legacyId = inst.legacyPaymentId ?: continue
            legacyPaymentIdToInst.putIfAbsent(legacyId, inst)
        }
        val resolvedBalances = balanceResolution ?: PaymentClaimBalanceResolver.resolve(
            installments = distinctInstallments,
            payments = dedupPayments,
            transactions = dedupCollections
        )

        val collectionIndex = ReportsAnalyticsEngine.buildCollectionReconciliationIndex(
            dedupPaymentsAll = dedupPayments,
            dedupCollectionsAll = dedupCollections,
            instById = instById,
            instByKey = instByKey
        )
        val dedupAllUnlinked = collectionIndex.effectiveUnlinkedCollections
        val reallocatedHalalasByPaymentId = collectionIndex.reallocatedLegacyHalalasByPaymentId

        val todayRiyadh = RiyadhDate.fromEpochMillis(nowMillis)
        fun isEffectivelyOverdue(payment: PaymentEntity): Boolean =
            payment.statusEnum == PaymentStatus.OVERDUE ||
                (payment.isUnpaidOpen &&
                    RiyadhDate.fromEpochMillis(payment.dueDateMillis) < todayRiyadh)

        val paidPayments = dedupPayments.filter { it.statusEnum == PaymentStatus.PAID }
        val cashFlow = ReportsAnalyticsEngine.computeCashFlowSummary(
            paidPayments = paidPayments,
            unlinkedCollections = dedupAllUnlinked,
            reallocatedHalalasByPaymentId = reallocatedHalalasByPaymentId,
            instById = instById,
            instByKey = instByKey
        )

        var totalPending = 0.0
        var totalOverdue = 0.0
        var overdueCount = 0
        var securityDepositsPending = 0.0
        var advancePending = 0.0
        val operatingOpenClaims = ArrayList<OperatingOpenClaim>()

        resolvedBalances.claimBalances.forEach { cb ->
            val p = cb.payment
            if (!p.isUnpaidOpen || p.statusEnum == PaymentStatus.REVERSED) return@forEach
            if (!cb.isCanonical || cb.isDisplayOnlyConflict) return@forEach
            if (cb.obligationGroup == ClaimObligationGroup.REVERSED_OR_CANCELLED) return@forEach
            val linkedInst = cb.linkedInstallmentId?.let { instById[it] }
                ?: legacyPaymentIdToInst[p.id]
            if (linkedInst != null && (linkedInst.status == InstallmentStatus.CANCELLED.name ||
                    linkedInst.approvalState == InstallmentApprovalState.PENDING_REVIEW.name)
            ) {
                return@forEach
            }
            val effectiveAmt = MoneyHalala.toDisplayDouble(cb.effectiveRemainingHalalas)
            if (effectiveAmt <= 0.004) return@forEach
            val effectiveCategory = ReportsAnalyticsEngine.resolveBaseCategoryForPayment(p, instById)
            if (!ReportsAnalyticsEngine.isOperatingRevenueCategory(effectiveCategory)) {
                when (effectiveCategory) {
                    PaymentCategory.SECURITY_DEPOSIT -> securityDepositsPending += effectiveAmt
                    PaymentCategory.ADVANCE -> advancePending += effectiveAmt
                    else -> Unit
                }
                return@forEach
            }
            operatingOpenClaims.add(OperatingOpenClaim(payment = p, remainingDisplay = effectiveAmt))
            if (isEffectivelyOverdue(p)) {
                totalOverdue += effectiveAmt
                overdueCount++
            } else {
                totalPending += effectiveAmt
            }
        }

        val weekStats = computePeriodStatsPrepared(
            period = HeroPeriodKind.WEEKLY,
            paidPayments = paidPayments,
            dedupAllUnlinked = dedupAllUnlinked,
            reallocatedHalalasByPaymentId = reallocatedHalalasByPaymentId,
            instById = instById,
            instByKey = instByKey,
            operatingOpenClaims = operatingOpenClaims,
            nowMillis = nowMillis,
            timeZone = timeZone
        )
        val monthStats = computePeriodStatsPrepared(
            period = HeroPeriodKind.MONTHLY,
            paidPayments = paidPayments,
            dedupAllUnlinked = dedupAllUnlinked,
            reallocatedHalalasByPaymentId = reallocatedHalalasByPaymentId,
            instById = instById,
            instByKey = instByKey,
            operatingOpenClaims = operatingOpenClaims,
            nowMillis = nowMillis,
            timeZone = timeZone
        )
        val yearStats = computePeriodStatsPrepared(
            period = HeroPeriodKind.YEARLY,
            paidPayments = paidPayments,
            dedupAllUnlinked = dedupAllUnlinked,
            reallocatedHalalasByPaymentId = reallocatedHalalasByPaymentId,
            instById = instById,
            instByKey = instByKey,
            operatingOpenClaims = operatingOpenClaims,
            nowMillis = nowMillis,
            timeZone = timeZone
        )

        val pendingReviewExpected = distinctInstallments
            .filter {
                it.status != InstallmentStatus.CANCELLED.name &&
                    it.approvalState == InstallmentApprovalState.PENDING_REVIEW.name
            }
            .sumOf { it.expectedHalalas } / 100.0

        return HeroPortfolioSummary(
            deduplicatedPayments = dedupPayments,
            weekStats = weekStats,
            monthStats = monthStats,
            yearStats = yearStats,
            totalCollected = cashFlow.grossCashInflowTotal,
            totalPending = totalPending,
            totalOverdue = totalOverdue,
            overdueCount = overdueCount,
            totalBrokerageFees = cashFlow.brokerageFeesCollected,
            totalCancellationFees = cashFlow.cancellationFeesCollected,
            rentCollectedTotal = cashFlow.rentCollected,
            operatingRevenueCollected = cashFlow.operatingRevenueCollected,
            securityDepositsCollected = cashFlow.securityDepositsCollected,
            advanceCollected = cashFlow.advanceCollected,
            otherFeesCollected = cashFlow.otherFeesCollected,
            unallocatedCollected = cashFlow.unallocatedCollected,
            pendingReviewExpected = pendingReviewExpected,
            securityDepositsPending = securityDepositsPending,
            advancePending = advancePending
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
    val notificationsBadgeCount: Int = 0,
    val rentCollectedTotal: Double = 0.0,
    val operatingRevenueCollected: Double = 0.0,
    val securityDepositsCollected: Double = 0.0,
    val advanceCollected: Double = 0.0,
    val otherFeesCollected: Double = 0.0,
    val unallocatedCollected: Double = 0.0,
    val pendingReviewExpected: Double = 0.0,
    val securityDepositsPending: Double = 0.0,
    val advancePending: Double = 0.0,
    val heroWeekStats: HeroPeriodStats? = null,
    val heroMonthStats: HeroPeriodStats? = null,
    val heroYearStats: HeroPeriodStats? = null,
    val heroStatsLocalDateIso: String = "",
    val heroStatsTimeZoneId: String = ""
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

enum class PinLockStatus {
    NONE,
    COOLDOWN_ACTIVE,
    PIN_CREDENTIAL_MISSING_OR_CORRUPT,
    DATASTORE_READ_ERROR
}

@Immutable
data class MainUiState(
    val isReady: Boolean = false,
    val isUnlocked: Boolean = false,
    val pinError: String? = null,
    val securityLoadError: Boolean = false,
    val securityLoadErrorMessage: String? = null,
    val pinCredentialState: PinCredentialState = PinCredentialState.NONE,
    val pinFailedAttempts: Int = 0,
    val pinLockoutRemainingMillis: Long = 0L,
    val pinLockStatus: PinLockStatus = PinLockStatus.NONE,
    val pinOperationError: String? = null,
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
    ),
    val balanceResolution: BalanceResolutionResult? = null,
    val tenantScheduleProgressById: Map<Long, Pair<Int, Int>> = emptyMap(),
    val activeLegalCountByTenantId: Map<Long, Int> = emptyMap(),
    val hasPrecomputedTenantProgress: Boolean = false
) {
    fun isCollectibleOpenClaim(payment: PaymentEntity): Boolean =
        balanceResolution?.isCollectibleOpenClaim(payment) ?: payment.isUnpaidOpen

    fun resolvedClaimAmount(payment: PaymentEntity): Double =
        balanceResolution?.resolvedDisplayAmount(payment) ?: payment.amount.coerceAtLeast(0.0)
}

class MainViewModel private constructor(
    application: Application,
    private val settingsStore: SettingsDataStore,
    customDatabase: AppDatabase? = null
) : AndroidViewModel(application) {

    @Suppress("unused")
    constructor(application: Application) : this(application, SettingsDataStore(application), null)

    companion object {
        @VisibleForTesting
        internal fun createForTest(
            application: Application,
            customSettingsStore: SettingsDataStore,
            customDatabase: AppDatabase? = null
        ): MainViewModel = MainViewModel(application, customSettingsStore, customDatabase)
    }

    private val database = customDatabase ?: AppDatabase.initializeAndVerify(application)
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
    private val _pinLockoutRemainingMillis = MutableStateFlow(0L)
    private val _pinOperationError = MutableStateFlow<String?>(null)
    private val _isExporting = MutableStateFlow(false)
    private val _exportedFileSheet = MutableStateFlow<ExportedFileInfo?>(null)
    val exportedFileSheet: StateFlow<ExportedFileInfo?> = _exportedFileSheet

    @Volatile
    private var securityClock: () -> Long = System::currentTimeMillis

    @Volatile
    private var latestLockProtectionRequired: Boolean = false

    private var lockoutCountdownJob: Job? = null

    @VisibleForTesting
    internal fun setSecurityClockForTest(clock: () -> Long) {
        securityClock = clock
    }

    @VisibleForTesting
    internal fun dispatchLifecycleStoppedForTest(activity: Activity) {
        appLifecycleCallbacks.onActivityStopped(activity)
    }

    @VisibleForTesting
    internal fun dispatchLifecycleResumedForTest(activity: Activity) {
        appLifecycleCallbacks.onActivityResumed(activity)
    }

    private val _installmentOperationState = MutableStateFlow<InstallmentOperationState>(InstallmentOperationState.Idle)
    val installmentOperationState: StateFlow<InstallmentOperationState> = _installmentOperationState.asStateFlow()
    private val installmentOperationLock = AtomicBoolean(false)
    private val activeReversalPaymentIds = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    private var _pendingLegacyBackupFile: File? = null
    private var _pendingLegacyBackupPassphrase: String? = null
    private val _pendingLegacyBackupRestore = MutableStateFlow<BackupRestoreInspection?>(null)
    val pendingLegacyBackupRestore: StateFlow<BackupRestoreInspection?> = _pendingLegacyBackupRestore

    private var _pendingEncryptedBackupFile: File? = null
    private val _pendingEncryptedRestorePrompt = MutableStateFlow(false)
    val pendingEncryptedRestorePrompt: StateFlow<Boolean> = _pendingEncryptedRestorePrompt.asStateFlow()

    @VisibleForTesting
    internal var inAppRestorePhaseHookForTest: ((AppDatabase.RestoreTxPhase) -> Unit)? = null

    @VisibleForTesting
    internal var inAppRestoreStopAfterPhaseForCrashTest: AppDatabase.RestoreTxPhase? = null

    @VisibleForTesting
    internal var inAppRestoreSettingsOverrideForTest: (suspend (SettingsDataStore, CompanySettings, Long) -> Unit)? = null

    private class SimulatedInAppCrashForTest : RuntimeException("Simulated process crash during in-app restore")

    private val _storageOptimizationStats = MutableStateFlow(StorageOptimizationStats())
    val storageOptimizationStats: StateFlow<StorageOptimizationStats> = _storageOptimizationStats.asStateFlow()

    private val _backupSizeEstimate = MutableStateFlow<BackupSizeEstimate?>(null)
    val backupSizeEstimate: StateFlow<BackupSizeEstimate?> = _backupSizeEstimate.asStateFlow()

    private val _lastBackupExportResult = MutableStateFlow<BackupArchiveExportResult?>(null)
    val lastBackupExportResult: StateFlow<BackupArchiveExportResult?> = _lastBackupExportResult.asStateFlow()

    private val backupOperationLock = AtomicBoolean(false)
    @Volatile
    private var lastBackupProgressEmitAtMs: Long = 0L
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

    private fun lockForSessionBoundary(clearError: Boolean = true) {
        _isUnlocked.value = false
        if (clearError && _pinLockoutRemainingMillis.value <= 0L) {
            _pinError.value = null
        }
        _pinOperationError.value = null
        _exportedFileSheet.value = null
        val appCtx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(appCtx) }
        }
    }

    private fun startOrUpdateLockoutCountdown(
        lockoutUntilMillis: Long,
        lockoutDurationMillis: Long
    ) {
        lockoutCountdownJob?.cancel()
        val initialRemaining = PinSecurityEngine.computeRemainingCooldownMillis(
            lockoutUntilWallMillis = lockoutUntilMillis,
            lockoutDurationMillis = lockoutDurationMillis,
            nowWallMillis = securityClock()
        )
        _pinLockoutRemainingMillis.value = initialRemaining
        if (initialRemaining <= 0L) {
            return
        }
        val initSecs = ((initialRemaining + 999L) / 1000L).toInt().coerceAtLeast(1)
        _pinError.value = m(
            "تم تجاوز عدد المحاولات المسموح به. انتظر $initSecs ثانية قبل المحاولة مرة أخرى.",
            "Too many failed attempts. Wait ${initSecs}s before trying again."
        )
        lockoutCountdownJob = viewModelScope.launch {
            while (isActive) {
                delay(500L)
                val currentRemaining = PinSecurityEngine.computeRemainingCooldownMillis(
                    lockoutUntilWallMillis = lockoutUntilMillis,
                    lockoutDurationMillis = lockoutDurationMillis,
                    nowWallMillis = securityClock()
                )
                _pinLockoutRemainingMillis.value = currentRemaining
                if (currentRemaining <= 0L) {
                    _pinError.value = null
                    break
                }
                val secs = ((currentRemaining + 999L) / 1000L).toInt().coerceAtLeast(1)
                _pinError.value = m(
                    "تم تجاوز عدد المحاولات المسموح به. انتظر $secs ثانية قبل المحاولة مرة أخرى.",
                    "Too many failed attempts. Wait ${secs}s before trying again."
                )
            }
        }
    }

    private fun syncLockoutCountdownFromStore() {
        viewModelScope.launch(Dispatchers.IO) {
            val sec = repository.readSecurityStateOnce()
            if (sec is SecuritySettingsLoadResult.Loaded) {
                val rem = PinSecurityEngine.computeRemainingCooldownMillis(
                    sec.lockoutUntilMillis,
                    sec.lockoutDurationMillis,
                    securityClock()
                )
                if (rem > 0L) {
                    startOrUpdateLockoutCountdown(sec.lockoutUntilMillis, sec.lockoutDurationMillis)
                } else if (_pinLockoutRemainingMillis.value > 0L) {
                    lockoutCountdownJob?.cancel()
                    _pinLockoutRemainingMillis.value = 0L
                    _pinError.value = null
                }
            }
        }
    }

    private val appLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) {
            if (activity.javaClass.name == "com.example.MainActivity") {
                AppSessionGuard.onActivityResumed()
                syncLockoutCountdownFromStore()
                refreshFinancialStatusesAndReschedule(
                    triggerSource = "app_resume",
                    forceRefresh = false,
                    resyncNotifications = false
                )
                restartMidnightWatcher()
            }
        }
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) {
            if (activity.javaClass.name == "com.example.MainActivity") {
                if (!AppSessionGuard.shouldSuppressLockOnStop(activity.isChangingConfigurations)) {
                    if (latestLockProtectionRequired || uiState.value.settings.pinEnabled || uiState.value.securityLoadError) {
                        lockForSessionBoundary()
                    }
                }
            }
        }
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
                val initialSecurity = repository.readSecurityStateOnce()
                if (initialSecurity is SecuritySettingsLoadResult.Loaded) {
                    latestLockProtectionRequired = initialSecurity.pinEnabled ||
                        initialSecurity.pinCredentialState != PinCredentialState.NONE
                    val remaining = PinSecurityEngine.computeRemainingCooldownMillis(
                        initialSecurity.lockoutUntilMillis,
                        initialSecurity.lockoutDurationMillis,
                        securityClock()
                    )
                    if (remaining > 0L) {
                        startOrUpdateLockoutCountdown(
                            initialSecurity.lockoutUntilMillis,
                            initialSecurity.lockoutDurationMillis
                        )
                    }
                    if (initialSecurity.hasCompletedOnboarding &&
                        !initialSecurity.pinEnabled &&
                        initialSecurity.pinCredentialState == PinCredentialState.NONE
                    ) {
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
                        forceRefresh = false
                    )
                    repository.seedDefaultTemplatesIfEmpty(initialSecurity.settings.languageCode)
                    repository.seedDefaultContactExportTemplateIfEmpty(initialSecurity.settings.languageCode)
                    if (initialSecurity.hasCompletedOnboarding) {
                        LocalNotificationScheduler.syncAndDispatch(
                            context = app,
                            triggerSource = "app_init",
                            database = database,
                            settingsStore = settingsStore,
                            skipTimeStatusRefresh = true
                        )
                    }
                } else {
                    // Fail-closed: never unlock or assume onboarding/PIN state when DataStore read fails.
                    latestLockProtectionRequired = true
                    _isUnlocked.value = false
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                latestLockProtectionRequired = true
                _isUnlocked.value = false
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
        lockoutCountdownJob?.cancel()
        AppSessionGuard.reset()
        inAppRestorePhaseHookForTest = null
        inAppRestoreStopAfterPhaseForCrashTest = null
        inAppRestoreSettingsOverrideForTest = null
        runCatching { _pendingEncryptedBackupFile?.delete() }
        _pendingEncryptedBackupFile = null
        runCatching { _pendingLegacyBackupFile?.delete() }
        _pendingLegacyBackupFile = null
        _pendingLegacyBackupPassphrase = null
        val app = getApplication<Application>()
        runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(app) }
        runCatching { File(app.cacheDir, "restore_staging").deleteRecursively() }
        runCatching { File(app.cacheDir, "inapp_restore_staging").deleteRecursively() }
        runCatching { File(app.cacheDir, "backup_export_staging").deleteRecursively() }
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
            try {
                if (!database.isOpen) return@launch
                val app = getApplication<Application>()
                if (cancelPrefixes.isNotEmpty()) {
                    LocalNotificationScheduler.cancelNotificationsForPrefixes(
                        context = app,
                        prefixes = cancelPrefixes,
                        database = database
                    )
                }
                if (!database.isOpen) return@launch
                LocalNotificationScheduler.syncAndDispatch(
                    context = app,
                    triggerSource = triggerSource,
                    database = database,
                    settingsStore = settingsStore,
                    skipTimeStatusRefresh = true
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: IllegalStateException) {
                // Database connection pool closed concurrently during recovery or ViewModel teardown.
            }
        }
    }

    val notificationLogsState: StateFlow<List<NotificationLogEntity>> = repository.notificationLogs
        .catch { emit(emptyList()) }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    @VisibleForTesting
    internal val financialRecomputeCountForTest = AtomicInteger(0)

    private fun buildTenantScheduleProgressMap(
        installments: List<ScheduledInstallmentEntity>,
        balanceResolution: BalanceResolutionResult
    ): Map<Long, Pair<Int, Int>> {
        val rentInstByTenant = HashMap<Long, MutableList<InstallmentBalanceResult>>()
        for (ib in balanceResolution.rentInstallmentBalances) {
            if (!ib.isCancelled) {
                val tid = ib.installment.tenantId ?: continue
                rentInstByTenant.getOrPut(tid) { ArrayList() }.add(ib)
            }
        }
        val result = HashMap<Long, Pair<Int, Int>>()
        for ((tid, list) in rentInstByTenant) {
            if (list.isNotEmpty()) {
                val paid = list.count { ib ->
                    !ib.isPendingReview &&
                        ib.expectedHalalas > 0L &&
                        ib.effectiveCollectedHalalas >= ib.expectedHalalas &&
                        ib.remainingHalalas == 0L
                }
                result[tid] = paid to list.size
            }
        }

        val claimsByTenant = HashMap<Long, MutableList<ClaimBalanceResult>>()
        for (cb in balanceResolution.claimBalances) {
            val tid = cb.payment.tenantId ?: continue
            if (tid in result) continue
            if (cb.payment.categoryEnum == PaymentCategory.RENT &&
                cb.obligationGroup != ClaimObligationGroup.REVERSED_OR_CANCELLED &&
                !cb.isDisplayOnlyConflict
            ) {
                claimsByTenant.getOrPut(tid) { ArrayList() }.add(cb)
            }
        }
        if (claimsByTenant.isNotEmpty()) {
            val instByIdByTenant = HashMap<Long, HashMap<Long, ScheduledInstallmentEntity>>()
            for (inst in installments) {
                val tid = inst.tenantId ?: continue
                if (inst.id > 0L && tid in claimsByTenant) {
                    instByIdByTenant.getOrPut(tid) { HashMap() }[inst.id] = inst
                }
            }
            for ((tid, claims) in claimsByTenant) {
                val tInstById = instByIdByTenant[tid] ?: emptyMap()
                val seenLinkedInstallments = HashSet<Long>()
                val legacyClaims = claims.filter { cb ->
                    val p = cb.payment
                    val notCancelledInst = cb.linkedInstallmentId?.let {
                        balanceResolution.installmentBalanceFor(it)?.isCancelled == true
                    } != true
                    notCancelledInst &&
                        PaymentBondClassifier.classifyPayment(
                            payment = p,
                            installmentsById = tInstById
                        ).isContractInstallment
                }.filter { cb ->
                    val instId = cb.linkedInstallmentId
                    if (instId != null && instId > 0L) seenLinkedInstallments.add(instId) else true
                }
                if (legacyClaims.isNotEmpty()) {
                    val paid = legacyClaims.count { cb ->
                        val isPendingReview = cb.linkedInstallmentId?.let {
                            balanceResolution.installmentBalanceFor(it)?.isPendingReview == true
                        } ?: false
                        !isPendingReview &&
                            cb.effectiveExpectedHalalas > 0L &&
                            cb.effectiveCollectedHalalas >= cb.effectiveExpectedHalalas &&
                            cb.effectiveRemainingHalalas == 0L
                    }
                    result[tid] = paid to legacyClaims.size
                }
            }
        }
        return result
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

    private val nonFinancialBaseFlow = combine(
        repository.tasks,
        repository.communicationTemplates,
        repository.contactExportTemplates,
        repository.userAccounts,
        repository.marketingOffers
    ) { tasks, templates, contactExportTemplates, users, offers ->
        NonFinancialBaseTuple(
            tasks = tasks,
            templates = templates,
            contactExportTemplates = contactExportTemplates,
            users = users,
            marketingOffers = offers
        )
    }

    private val nonFinancialDataFlow = combine(
        nonFinancialBaseFlow,
        repository.marketingLeads,
        repository.legalActionEvents,
        migrationDataFlow
    ) { base, leads, legalActionEvents, migration ->
        NonFinancialBundle(
            marketingOffers = base.marketingOffers,
            marketingLeads = leads,
            tasks = base.tasks,
            communicationTemplates = base.templates,
            contactExportTemplates = base.contactExportTemplates,
            userAccounts = base.users,
            leaseGroups = migration.leaseGroups,
            leaseGroupUnits = migration.leaseGroupUnits,
            personUnitRoles = migration.personUnitRoles,
            importedAttachments = migration.importedAttachments,
            importBatches = migration.importBatches,
            activeDrafts = migration.activeDrafts,
            legalActionEvents = legalActionEvents
        )
    }.distinctUntilChanged()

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

    @Suppress("UNCHECKED_CAST")
    private val portfolioCoreBaseFlow = combine(
        repository.properties,
        repository.units,
        repository.tenants,
        repository.customSchedules,
        repository.payments,
        repository.expenses
    ) { values ->
        PortfolioCoreBase(
            properties = values[0] as List<PropertyEntity>,
            units = values[1] as List<UnitEntity>,
            tenants = values[2] as List<TenantEntity>,
            customSchedules = values[3] as List<CustomScheduleItemEntity>,
            payments = values[4] as List<PaymentEntity>,
            expenses = values[5] as List<ExpenseEntity>
        )
    }

    private val dayClockKeyFlow = TimeStatusRefreshHelper.refreshStateFlow
        .map { snapshot ->
            val dateIso = snapshot.localDateIso.ifBlank { RiyadhDate.today().toIsoDate() }
            val tzId = snapshot.timeZoneId.ifBlank { TimeZone.getDefault().id }
            "$dateIso|$tzId"
        }
        .distinctUntilChanged()

    private val financialInputsFlow = combine(
        portfolioCoreBaseFlow,
        scheduleDataFlow,
        repository.legalActions,
        dayClockKeyFlow
    ) { core, v14Schedules, legalActions, dayClockKey ->
        FinancialInputsBundle(
            properties = core.properties,
            units = core.units,
            tenants = core.tenants,
            customSchedules = core.customSchedules,
            payments = core.payments,
            expenses = core.expenses,
            paymentSchedules = v14Schedules.paymentSchedules,
            scheduledInstallments = v14Schedules.scheduledInstallments,
            paymentCollectionTransactions = v14Schedules.paymentCollectionTransactions,
            contractScheduleAuditLogs = v14Schedules.contractScheduleAuditLogs,
            legalActions = legalActions,
            dayClockKey = dayClockKey
        )
    }.distinctUntilChanged().conflate()

    private val financialComputedFlow = financialInputsFlow
        .map { inputs ->
            financialRecomputeCountForTest.incrementAndGet()
            val properties = inputs.properties
            val units = inputs.units
            val tenants = inputs.tenants
            val customSchedules = inputs.customSchedules
            val payments = inputs.payments
            val expenses = inputs.expenses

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
            val timeZone = TimeZone.getDefault()
            val todayRiyadh = RiyadhDate.fromEpochMillis(now)
            val (monthStartMillis, nextMonthStartMillis) = HeroDashboardStatsCalculator.monthBounds(now, timeZone)
            val balanceResolution = PaymentClaimBalanceResolver.resolve(
                installments = inputs.scheduledInstallments,
                payments = payments,
                transactions = inputs.paymentCollectionTransactions,
                legalActions = inputs.legalActions,
                auditLogs = inputs.contractScheduleAuditLogs
            )
            val portfolioSummary = HeroDashboardStatsCalculator.computePortfolioSummary(
                payments = payments,
                collections = inputs.paymentCollectionTransactions,
                nowMillis = now,
                timeZone = timeZone,
                installments = inputs.scheduledInstallments,
                balanceResolution = balanceResolution
            )

            val paidExpenses = expenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
            val pendingExpenses = expenses.filter { it.statusEnum == ExpenseStatus.PENDING }.sumOf { it.amount }
            val totalExpenses = expenses.sumOf { it.amount }
            val monthlyExpenses = expenses
                .filter { it.dateMillis in monthStartMillis until nextMonthStartMillis }
                .sumOf { it.amount }

            val thirtyDaysMillis = 30L * 86_400_000L
            val activeTenants = tenants.filter { it.isActive }
            val expiringSoonCount = activeTenants.count {
                it.leaseEndMillis >= now && (it.leaseEndMillis - now) <= thirtyDaysMillis
            }
            val expiredCount = tenants.count { !it.isActive || it.leaseEndMillis < now }
            val pendingExpensesCount = expenses.count { it.statusEnum == ExpenseStatus.PENDING }

            val baseMetrics = DashboardMetrics(
                totalProperties = properties.size,
                totalUnits = totalUnits,
                leasableUnits = leasableUnits,
                occupiedUnits = occupiedUnits,
                vacantUnits = vacantUnits,
                maintenanceUnits = maintenanceUnits,
                notEligibleUnits = notEligibleUnits,
                occupancyRate = occupancyRate,
                totalCollected = portfolioSummary.totalCollected,
                totalPending = portfolioSummary.totalPending,
                totalOverdue = portfolioSummary.totalOverdue,
                monthlyCollected = portfolioSummary.monthStats.collectedTotal,
                monthlyDueOrOverdue = portfolioSummary.monthStats.pendingAmount,
                weeklyCollected = portfolioSummary.weekStats.collectedTotal,
                weeklyDueOrOverdue = portfolioSummary.weekStats.pendingAmount,
                yearlyCollected = portfolioSummary.yearStats.collectedTotal,
                yearlyDueOrOverdue = portfolioSummary.yearStats.pendingAmount,
                totalExpenses = totalExpenses,
                monthlyExpenses = monthlyExpenses,
                pendingExpenses = pendingExpenses,
                netProfit = portfolioSummary.operatingRevenueCollected - paidExpenses,
                expectedTotalCollections = portfolioSummary.totalPending + portfolioSummary.totalOverdue,
                totalBrokerageFees = portfolioSummary.totalBrokerageFees,
                totalCancellationFees = portfolioSummary.totalCancellationFees,
                activeTenantsCount = activeTenants.size,
                expiringSoonContractsCount = expiringSoonCount,
                expiredContractsCount = expiredCount,
                overduePaymentsCount = portfolioSummary.overdueCount,
                notificationsBadgeCount = 0,
                rentCollectedTotal = portfolioSummary.rentCollectedTotal,
                operatingRevenueCollected = portfolioSummary.operatingRevenueCollected,
                securityDepositsCollected = portfolioSummary.securityDepositsCollected,
                advanceCollected = portfolioSummary.advanceCollected,
                otherFeesCollected = portfolioSummary.otherFeesCollected,
                unallocatedCollected = portfolioSummary.unallocatedCollected,
                pendingReviewExpected = portfolioSummary.pendingReviewExpected,
                securityDepositsPending = portfolioSummary.securityDepositsPending,
                advancePending = portfolioSummary.advancePending,
                heroWeekStats = portfolioSummary.weekStats,
                heroMonthStats = portfolioSummary.monthStats,
                heroYearStats = portfolioSummary.yearStats,
                heroStatsLocalDateIso = todayRiyadh.toIsoDate(),
                heroStatsTimeZoneId = timeZone.id
            )

            val portfolioCollectionMetrics = InstallmentStatusAutoUpdater.computePortfolioMetrics(
                installments = inputs.scheduledInstallments.map { it.toDomain() },
                transactions = inputs.paymentCollectionTransactions.map { it.toDomain() },
                today = todayRiyadh
            )
            val paymentSequenceResolution = PaymentSequenceResolver.resolve(
                payments = payments,
                schedules = inputs.paymentSchedules,
                installments = inputs.scheduledInstallments,
                collections = inputs.paymentCollectionTransactions,
                customSchedules = customSchedules
            )
            val tenantScheduleProgressById = buildTenantScheduleProgressMap(
                installments = inputs.scheduledInstallments,
                balanceResolution = balanceResolution
            )
            val activeLegalCountByTenantId = HashMap<Long, Int>()
            for (action in inputs.legalActions) {
                val tid = action.tenantId ?: continue
                if (!action.isClosed) {
                    activeLegalCountByTenantId[tid] = (activeLegalCountByTenantId[tid] ?: 0) + 1
                }
            }

            FinancialComputedBundle(
                inputs = inputs,
                nowMillis = now,
                vacantUnits = vacantUnits,
                maintenanceUnits = maintenanceUnits,
                overdueCount = portfolioSummary.overdueCount,
                expiringSoonCount = expiringSoonCount,
                pendingExpensesCount = pendingExpensesCount,
                baseMetrics = baseMetrics,
                portfolioCollectionMetrics = portfolioCollectionMetrics,
                paymentSequenceResolution = paymentSequenceResolution,
                balanceResolution = balanceResolution,
                tenantScheduleProgressById = tenantScheduleProgressById,
                activeLegalCountByTenantId = activeLegalCountByTenantId
            )
        }
        .flowOn(Dispatchers.Default)

    private data class ExtendedUiControl(
        val exporting: Boolean,
        val installmentOpState: InstallmentOperationState,
        val unlocked: Boolean,
        val pinError: String?,
        val lockoutRemainingMillis: Long,
        val pinOpError: String?
    )

    private val uiControlFlow = combine(
        _isExporting,
        _installmentOperationState,
        _isUnlocked,
        _pinError,
        _pinLockoutRemainingMillis
    ) { exporting, operationState, unlocked, pinError, lockoutRemainingMs ->
        Triple(exporting, operationState, Triple(unlocked, pinError, lockoutRemainingMs))
    }.combine(_pinOperationError) { triple, pinOpError ->
        ExtendedUiControl(
            exporting = triple.first,
            installmentOpState = triple.second,
            unlocked = triple.third.first,
            pinError = triple.third.second,
            lockoutRemainingMillis = triple.third.third,
            pinOpError = pinOpError
        )
    }.distinctUntilChanged()

    val uiState: StateFlow<MainUiState> = combine(
        financialComputedFlow,
        nonFinancialDataFlow,
        repository.securityState,
        uiControlFlow
    ) { fin, nonFin, securityLoad, controls ->
        val settings = when (securityLoad) {
            is SecuritySettingsLoadResult.Loaded -> securityLoad.settings
            is SecuritySettingsLoadResult.Error -> CompanySettings()
        }
        val securityErrorFlag = securityLoad is SecuritySettingsLoadResult.Error
        val securityErrorMessage = (securityLoad as? SecuritySettingsLoadResult.Error)?.message
        val credState = when (securityLoad) {
            is SecuritySettingsLoadResult.Loaded -> securityLoad.pinCredentialState
            is SecuritySettingsLoadResult.Error -> PinCredentialState.CORRUPT_OR_MISSING
        }
        val failedAttemptsCount = when (securityLoad) {
            is SecuritySettingsLoadResult.Loaded -> securityLoad.failedAttempts
            is SecuritySettingsLoadResult.Error -> 0
        }
        val isPinBroken = securityLoad is SecuritySettingsLoadResult.Loaded &&
            securityLoad.pinEnabled &&
            securityLoad.pinCredentialState == PinCredentialState.CORRUPT_OR_MISSING
        latestLockProtectionRequired = when (securityLoad) {
            is SecuritySettingsLoadResult.Loaded ->
                securityLoad.pinEnabled || securityLoad.pinCredentialState != PinCredentialState.NONE
            is SecuritySettingsLoadResult.Error -> true
        }
        val effectiveUnlocked = controls.unlocked && !securityErrorFlag && !isPinBroken
        val lockStatus = when {
            securityErrorFlag -> PinLockStatus.DATASTORE_READ_ERROR
            isPinBroken -> PinLockStatus.PIN_CREDENTIAL_MISSING_OR_CORRUPT
            controls.lockoutRemainingMillis > 0L -> PinLockStatus.COOLDOWN_ACTIVE
            else -> PinLockStatus.NONE
        }
        Formatters.configure(
            dateFormatKey = settings.dateFormatPattern,
            numberFormatKey = settings.numberFormatMode,
            languageCode = settings.languageCode
        )

        val todayStartForBadge = com.example.notifications.NotificationPlanner.startOfDay(fin.nowMillis)
        val rentWindowEnd = todayStartForBadge + settings.rentReminderDaysBefore.coerceIn(1, 14) * 86_400_000L
        val taskWindowEnd = todayStartForBadge + 7 * 86_400_000L
        val dueSoonPaymentsCount = fin.balanceResolution.claimBalances.count { cb ->
            val p = cb.payment
            p.statusEnum == PaymentStatus.PENDING &&
                p.dueDateMillis in todayStartForBadge..rentWindowEnd &&
                fin.balanceResolution.isCollectibleOpenClaim(p)
        }
        val dueTasksCount = nonFin.tasks.count {
            !it.isCompleted && it.dueDateMillis <= taskWindowEnd
        }
        val notificationsBadgeCount = fin.overdueCount +
            dueSoonPaymentsCount +
            fin.expiringSoonCount +
            dueTasksCount +
            fin.pendingExpensesCount +
            fin.maintenanceUnits +
            fin.vacantUnits

        val inputs = fin.inputs
        MainUiState(
            isReady = true,
            isUnlocked = effectiveUnlocked,
            pinError = controls.pinError,
            securityLoadError = securityErrorFlag,
            securityLoadErrorMessage = securityErrorMessage,
            pinCredentialState = credState,
            pinFailedAttempts = failedAttemptsCount,
            pinLockoutRemainingMillis = controls.lockoutRemainingMillis,
            pinLockStatus = lockStatus,
            pinOperationError = controls.pinOpError,
            properties = inputs.properties,
            units = inputs.units,
            tenants = inputs.tenants,
            customSchedules = inputs.customSchedules,
            payments = inputs.payments,
            expenses = inputs.expenses,
            marketingOffers = nonFin.marketingOffers,
            marketingLeads = nonFin.marketingLeads,
            tasks = nonFin.tasks,
            communicationTemplates = nonFin.communicationTemplates,
            contactExportTemplates = nonFin.contactExportTemplates,
            userAccounts = nonFin.userAccounts,
            notificationLogs = emptyList(),
            leaseGroups = nonFin.leaseGroups,
            leaseGroupUnits = nonFin.leaseGroupUnits,
            personUnitRoles = nonFin.personUnitRoles,
            importedAttachments = nonFin.importedAttachments,
            importBatches = nonFin.importBatches,
            activeDrafts = nonFin.activeDrafts,
            legalActions = inputs.legalActions,
            legalActionEvents = nonFin.legalActionEvents,
            settings = settings,
            metrics = fin.baseMetrics.copy(notificationsBadgeCount = notificationsBadgeCount),
            isExporting = controls.exporting,
            paymentSchedules = inputs.paymentSchedules,
            scheduledInstallments = inputs.scheduledInstallments,
            paymentCollectionTransactions = inputs.paymentCollectionTransactions,
            contractScheduleAuditLogs = inputs.contractScheduleAuditLogs,
            portfolioCollectionMetrics = fin.portfolioCollectionMetrics,
            installmentOperationState = controls.installmentOpState,
            paymentSequenceResolution = fin.paymentSequenceResolution,
            balanceResolution = fin.balanceResolution,
            tenantScheduleProgressById = fin.tenantScheduleProgressById,
            activeLegalCountByTenantId = fin.activeLegalCountByTenantId,
            hasPrecomputedTenantProgress = true
        )
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = CoroutineScope(viewModelScope.coroutineContext + Dispatchers.Default),
            started = SharingStarted.Eagerly,
            initialValue = MainUiState()
        )

    // --- Authentication / Local Security ---
    fun retrySecurityLoad() {
        repository.triggerSecurityReload()
        viewModelScope.launch(Dispatchers.IO) {
            val sec = repository.readSecurityStateOnce()
            if (sec is SecuritySettingsLoadResult.Loaded) {
                latestLockProtectionRequired = sec.pinEnabled || sec.pinCredentialState != PinCredentialState.NONE
                val rem = PinSecurityEngine.computeRemainingCooldownMillis(
                    sec.lockoutUntilMillis,
                    sec.lockoutDurationMillis,
                    securityClock()
                )
                if (rem > 0L) {
                    startOrUpdateLockoutCountdown(sec.lockoutUntilMillis, sec.lockoutDurationMillis)
                }
                if (sec.hasCompletedOnboarding &&
                    !sec.pinEnabled &&
                    sec.pinCredentialState == PinCredentialState.NONE
                ) {
                    _isUnlocked.value = true
                }
            }
        }
    }

    fun completeOnboarding(
        ownerName: String,
        officeName: String,
        pinEnabled: Boolean,
        pinCode: String,
        loadDemoData: Boolean
    ) {
        viewModelScope.launch {
            if (pinEnabled && !PinSecurityEngine.isValidPin(pinCode)) {
                _isUnlocked.value = false
                val msg = m(
                    "يجب إدخال رمز دخول صحيح مكوّن من 4 أرقام لتفعيل الحماية",
                    "Please enter a valid 4-digit PIN to enable protection"
                )
                _pinError.value = msg
                _toastMessage.emit(msg)
                return@launch
            }
            val savedOk = repository.completeOnboarding(ownerName, officeName, pinEnabled, pinCode)
            if (!savedOk) {
                _isUnlocked.value = false
                val msg = m(
                    "تعذر حفظ إعدادات الحماية. لم يتم فتح التطبيق.",
                    "Could not save security settings; the app remains locked."
                )
                _pinError.value = msg
                _toastMessage.emit(msg)
                return@launch
            }
            latestLockProtectionRequired = pinEnabled
            if (loadDemoData) {
                repository.seedDemoPortfolio()
            }
            _isUnlocked.value = true
            _pinError.value = null
            triggerNotificationResync(triggerSource = "onboarding_complete")
        }
    }

    fun verifyPin(enteredPin: String) {
        viewModelScope.launch {
            val now = securityClock()
            when (val outcome = repository.verifyAndMigratePin(enteredPin, now)) {
                is PinVerifyOutcome.Unlocked -> {
                    lockoutCountdownJob?.cancel()
                    _pinLockoutRemainingMillis.value = 0L
                    _pinError.value = null
                    _isUnlocked.value = true
                }
                is PinVerifyOutcome.IncorrectPin -> {
                    _isUnlocked.value = false
                    if (outcome.triggeredCooldownMillis > 0L) {
                        startOrUpdateLockoutCountdown(
                            lockoutUntilMillis = now + outcome.triggeredCooldownMillis,
                            lockoutDurationMillis = outcome.triggeredCooldownMillis
                        )
                    } else {
                        _pinError.value = m(
                            "رمز الدخول غير صحيح، حاول مرة أخرى (المتبقي ${outcome.remainingFreeAttempts} محاولات)",
                            "Incorrect PIN, please try again (${outcome.remainingFreeAttempts} attempt(s) left)"
                        )
                    }
                }
                is PinVerifyOutcome.CooldownActive -> {
                    _isUnlocked.value = false
                    startOrUpdateLockoutCountdown(
                        lockoutUntilMillis = now + outcome.remainingMillis,
                        lockoutDurationMillis = outcome.remainingMillis
                    )
                }
                is PinVerifyOutcome.CredentialMissingOrCorrupt -> {
                    _isUnlocked.value = false
                    _pinError.value = m(
                        "رمز الحماية مفقود أو تالف. لا يمكن تجاوز القفل دون المساس ببياناتك.",
                        "Stored PIN credential is missing or corrupted. Access cannot be bypassed."
                    )
                }
                is PinVerifyOutcome.DataStoreReadError -> {
                    _isUnlocked.value = false
                    _pinError.value = m(
                        "تعذر قراءة إعدادات الحماية من التخزين المحلي. أعد المحاولة.",
                        "Unable to read security settings from local storage. Please retry."
                    )
                }
                is PinVerifyOutcome.PinNotEnabled -> {
                    val sec = repository.readSecurityStateOnce()
                    if (sec is SecuritySettingsLoadResult.Loaded &&
                        sec.hasCompletedOnboarding &&
                        !sec.pinEnabled &&
                        sec.pinCredentialState == PinCredentialState.NONE
                    ) {
                        _isUnlocked.value = true
                        _pinError.value = null
                    } else {
                        _isUnlocked.value = false
                    }
                }
            }
        }
    }

    fun clearPinError() {
        if (_pinLockoutRemainingMillis.value <= 0L) {
            _pinError.value = null
        }
    }

    fun clearPinOperationError() {
        _pinOperationError.value = null
    }

    fun lockApp() {
        if (uiState.value.settings.pinEnabled || latestLockProtectionRequired) {
            lockForSessionBoundary()
        } else {
            _toastMessage.tryEmit(m("فعّل رمز الحماية أولاً من الإعدادات لقفل التطبيق", "Enable PIN protection in Settings first to lock the app"))
        }
    }

    fun logout() {
        lockForSessionBoundary()
    }

    fun unlockWithoutPin() {
        viewModelScope.launch {
            val sec = repository.readSecurityStateOnce()
            if (sec is SecuritySettingsLoadResult.Loaded &&
                sec.hasCompletedOnboarding &&
                !sec.pinEnabled &&
                sec.pinCredentialState == PinCredentialState.NONE
            ) {
                _isUnlocked.value = true
                _pinError.value = null
            } else {
                _isUnlocked.value = false
                _toastMessage.emit(
                    m(
                        "يتطلب الدخول التحقق من رمز الحماية أولاً",
                        "PIN verification is required before unlocking"
                    )
                )
            }
        }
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
            repository.renewTenantContract(tenant, newEndMillis, newRentAmount, languageCode = lang())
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
        deleteTenantWithResult(tenant) {}
    }

    fun deleteTenantWithResult(tenant: TenantEntity, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            when (val res = repository.deleteTenantResult(tenant)) {
                is PropertyRepository.TenantDeleteResult.Deleted -> {
                    triggerNotificationResync(
                        cancelPrefixes = res.cancelledNotificationPrefixes,
                        triggerSource = "delete_tenant"
                    )
                    _toastMessage.emit(m("تم حذف سجل المستأجر وتحرير الوحدة", "Tenant record deleted and unit freed"))
                    onResult(true)
                }
                is PropertyRepository.TenantDeleteResult.Blocked -> {
                    _toastMessage.emit(m(res.reasonAr, res.reasonEn))
                    onResult(false)
                }
            }
        }
    }

    fun terminateContractWithPenalty(tenant: TenantEntity, applyFee: Boolean) {
        vacateTenantUnit(tenant, "", applyFee)
    }

    fun terminateContractWithPenalty(tenant: TenantEntity, applyFee: Boolean, reason: String) {
        vacateTenantUnit(tenant, reason, applyFee)
    }

    fun vacateTenantUnit(tenant: TenantEntity, reason: String, applyFee: Boolean) {
        viewModelScope.launch {
            val cancelPrefixes = repository.vacateTenantUnitCollectingNotificationPrefixes(tenant, reason, applyFee, lang())
            triggerNotificationResync(
                cancelPrefixes = cancelPrefixes,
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
    fun savePayment(
        payment: PaymentEntity,
        onCompleted: (Long) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val outcome = repository.savePaymentWithOutcome(payment)
                val savedId = outcome.paymentId
                val cancel = if (payment.id != 0L && payment.statusEnum == PaymentStatus.PAID) {
                    listOf("pay_upcoming_${payment.id}_", "pay_due_${payment.id}_", "pay_overdue_${payment.id}_")
                } else emptyList()
                triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_payment")
                _toastMessage.emit(
                    when {
                        outcome.unallocatedNoScheduleRent -> m(
                            "تم حفظ سند الإيجار (${outcome.receiptNumber}) كتحصيل غير مخصص للمراجعة لأن المستأجر لا يملك جدول أقساط معتمد لتوزيعه تلقائياً.",
                            "Rent receipt (${outcome.receiptNumber}) saved as unallocated for review because the tenant has no confirmed installment schedule."
                        )
                        payment.id == 0L -> m("تم تسجيل السند بنجاح", "Receipt saved successfully")
                        else -> m("تم تحديث السند", "Receipt updated")
                    }
                )
                onCompleted(savedId)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: m("تعذر حفظ السند المالي.", "Could not save financial receipt.")
                _toastMessage.emit(msg)
                onError(msg)
            }
        }
    }

    fun markPaymentPaid(payment: PaymentEntity) {
        viewModelScope.launch {
            try {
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
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: m("تعذر تأكيد سداد السند.", "Could not confirm payment for receipt.")
                _toastMessage.emit(msg)
            }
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
                } else if (isPartial) {
                    m(
                        "تم إصدار إيصال السداد الجزئي ${result.paidReceipt.receiptNumber} مع إبقاء المتبقي على القسط الأصلي",
                        "Partial payment receipt ${result.paidReceipt.receiptNumber} issued; remaining balance kept on original installment"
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
                val fallbackMsg = m(
                    "تعذر تأكيد السداد، يرجى المحاولة مرة أخرى.",
                    "Could not confirm payment. Please try again."
                )
                val detailedMsg = t.localizedMessage?.takeIf { it.isNotBlank() } ?: fallbackMsg
                _toastMessage.emit(detailedMsg)
                onError?.invoke(detailedMsg)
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
                if (result.rejectedUnpaidReversal) {
                    val unpaidRejectedMsg = m(
                        "التراجع المحاسبي متاح فقط للإيصالات المدفوعة. لإزالة مطالبة مفتوحة استخدم إلغاء المطالبة.",
                        "Accounting reversal is only allowed for paid receipts. Use Cancel Claim for unpaid open demands."
                    )
                    _toastMessage.emit(unpaidRejectedMsg)
                    PaymentReversalFeedbackBus.emitFailure(payment.id, unpaidRejectedMsg)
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
                val toast = m(
                    "تم التراجع عن السند ${payment.receiptNumber} وإرجاعه من المالية والحسابات",
                    "Receipt ${payment.receiptNumber} reversed from financials and accounting"
                )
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

    fun cancelUnpaidClaim(
        payment: PaymentEntity,
        reason: String,
        onCompleted: (() -> Unit)? = null,
        onResult: ((PropertyRepository.UnpaidClaimCancellationResult) -> Unit)? = null
    ) {
        val trimmedReason = reason.trim()
        if (trimmedReason.isBlank()) {
            val missingReasonMsg = m(
                "يرجى إدخال سبب إلغاء المطالبة قبل التأكيد.",
                "Please enter a cancellation reason before confirming."
            )
            viewModelScope.launch { _toastMessage.emit(missingReasonMsg) }
            CancelClaimFeedbackBus.emitFailure(payment.id, missingReasonMsg)
            onResult?.invoke(
                PropertyRepository.UnpaidClaimCancellationResult(
                    paymentId = payment.id,
                    cancelled = false,
                    rejected = true,
                    rejectionReason = missingReasonMsg
                )
            )
            return
        }
        if (!activeReversalPaymentIds.add(payment.id)) {
            val inProgressMsg = m(
                "عملية إلغاء هذه المطالبة قيد التنفيذ حالياً.",
                "Cancellation for this claim is already in progress."
            )
            CancelClaimFeedbackBus.emitFailure(payment.id, inProgressMsg)
            onResult?.invoke(
                PropertyRepository.UnpaidClaimCancellationResult(
                    paymentId = payment.id,
                    cancelled = false,
                    rejected = true,
                    rejectionReason = inProgressMsg
                )
            )
            return
        }
        viewModelScope.launch {
            var resultDispatched = false
            try {
                val result = repository.cancelUnpaidClaim(
                    payment = payment,
                    reason = trimmedReason,
                    languageCode = lang()
                )
                if (result.rejected || !result.cancelled) {
                    val rejectMsg = result.rejectionReason.ifBlank {
                        m("تعذر إلغاء المطالبة المفتوحة.", "Could not cancel unpaid claim.")
                    }
                    _toastMessage.emit(rejectMsg)
                    CancelClaimFeedbackBus.emitFailure(payment.id, rejectMsg)
                    onResult?.invoke(
                        result.copy(
                            cancelled = false,
                            rejected = true,
                            rejectionReason = rejectMsg
                        )
                    )
                    resultDispatched = true
                    return@launch
                }
                triggerNotificationResync(
                    cancelPrefixes = listOf(
                        "pay_upcoming_${payment.id}_",
                        "pay_due_${payment.id}_",
                        "pay_overdue_${payment.id}_"
                    ),
                    triggerSource = "cancel_unpaid_claim"
                )
                _toastMessage.emit(
                    m(
                        "تم إلغاء المطالبة ${payment.receiptNumber} بنجاح",
                        "Unpaid claim ${payment.receiptNumber} cancelled"
                    )
                )
                CancelClaimFeedbackBus.emitSuccess(payment.id)
                onResult?.invoke(result)
                resultDispatched = true
                onCompleted?.invoke()
            } catch (ce: CancellationException) {
                if (!resultDispatched) {
                    val interruptedMsg = m(
                        "تم إيقاف عملية إلغاء المطالبة قبل اكتمالها.",
                        "Claim cancellation was interrupted before completion."
                    )
                    CancelClaimFeedbackBus.emitFailure(payment.id, interruptedMsg)
                    onResult?.invoke(
                        PropertyRepository.UnpaidClaimCancellationResult(
                            paymentId = payment.id,
                            cancelled = false,
                            rejected = true,
                            rejectionReason = interruptedMsg
                        )
                    )
                    resultDispatched = true
                }
                throw ce
            } catch (e: Exception) {
                val errMsg = m(
                    "تعذر إلغاء المطالبة: ${e.message ?: "خطأ غير متوقع"}",
                    "Failed to cancel claim: ${e.message ?: "unexpected error"}"
                )
                _toastMessage.emit(errMsg)
                CancelClaimFeedbackBus.emitFailure(payment.id, errMsg)
                onResult?.invoke(
                    PropertyRepository.UnpaidClaimCancellationResult(
                        paymentId = payment.id,
                        cancelled = false,
                        rejected = true,
                        rejectionReason = errMsg
                    )
                )
                resultDispatched = true
            } finally {
                activeReversalPaymentIds.remove(payment.id)
                if (!resultDispatched) {
                    val fallbackMsg = m("تعذر إلغاء المطالبة المفتوحة.", "Could not cancel unpaid claim.")
                    CancelClaimFeedbackBus.emitFailure(payment.id, fallbackMsg)
                    onResult?.invoke(
                        PropertyRepository.UnpaidClaimCancellationResult(
                            paymentId = payment.id,
                            cancelled = false,
                            rejected = true,
                            rejectionReason = fallbackMsg
                        )
                    )
                }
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
                    if (t is CancellationException) throw t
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
                    if (t is CancellationException) throw t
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
                    if (t is CancellationException) throw t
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

    fun enablePinSecurity(newPin: String, onResult: ((PinChangeOutcome) -> Unit)? = null) {
        viewModelScope.launch {
            _pinOperationError.value = null
            val outcome = repository.enablePin(newPin)
            when (outcome) {
                is PinChangeOutcome.Success -> {
                    latestLockProtectionRequired = true
                    _toastMessage.emit(m("تم تفعيل رمز الحماية المحلي بنجاح", "Local PIN lock enabled"))
                }
                is PinChangeOutcome.InvalidPinFormat -> {
                    val msg = m("يجب أن يتكون رمز الحماية من 4 أرقام", "PIN must be 4 digits")
                    _pinOperationError.value = msg
                    _toastMessage.emit(msg)
                }
                is PinChangeOutcome.AlreadyEnabled -> {
                    val msg = m("رمز الحماية مفعّل بالفعل؛ أدخل الرمز الحالي للتغيير", "PIN lock is already active; verify current PIN to update")
                    _pinOperationError.value = msg
                    _toastMessage.emit(msg)
                }
                else -> {
                    val msg = m("تعذر حفظ رمز الحماية", "Failed to save PIN lock")
                    _pinOperationError.value = msg
                    _toastMessage.emit(msg)
                }
            }
            onResult?.invoke(outcome)
        }
    }

    fun changePinSecurity(
        currentPin: String,
        newPin: String,
        onResult: ((PinChangeOutcome) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _pinOperationError.value = null
            val now = securityClock()
            val outcome = repository.changePin(currentPin, newPin, now)
            handlePinChangeOutcome(
                outcome = outcome,
                nowMillis = now,
                successMsg = m("تم تحديث رمز الحماية بنجاح", "Security PIN updated successfully")
            )
            onResult?.invoke(outcome)
        }
    }

    fun disablePinSecurity(
        currentPin: String,
        onResult: ((PinChangeOutcome) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _pinOperationError.value = null
            val now = securityClock()
            val outcome = repository.disablePin(currentPin, now)
            if (outcome is PinChangeOutcome.Success) {
                latestLockProtectionRequired = false
                lockoutCountdownJob?.cancel()
                _pinLockoutRemainingMillis.value = 0L
                _pinError.value = null
            }
            handlePinChangeOutcome(
                outcome = outcome,
                nowMillis = now,
                successMsg = m("تم التحقق من الرمز وإيقاف القفل المحلي", "Current PIN verified and lock disabled")
            )
            onResult?.invoke(outcome)
        }
    }

    private suspend fun handlePinChangeOutcome(
        outcome: PinChangeOutcome,
        nowMillis: Long,
        successMsg: String
    ) {
        when (outcome) {
            is PinChangeOutcome.Success -> {
                lockoutCountdownJob?.cancel()
                _pinLockoutRemainingMillis.value = 0L
                _pinError.value = null
                _pinOperationError.value = null
                _toastMessage.emit(successMsg)
            }
            is PinChangeOutcome.InvalidCurrentPin -> {
                val msg = m("رمز الحماية الحالي غير صحيح", "Current PIN is incorrect")
                _pinOperationError.value = msg
                _toastMessage.emit(msg)
            }
            is PinChangeOutcome.InvalidPinFormat -> {
                val msg = m("يجب أن يتكون الرمز الجديد من 4 أرقام", "New PIN must be 4 digits")
                _pinOperationError.value = msg
                _toastMessage.emit(msg)
            }
            is PinChangeOutcome.CooldownActive -> {
                startOrUpdateLockoutCountdown(
                    lockoutUntilMillis = nowMillis + outcome.remainingMillis,
                    lockoutDurationMillis = outcome.remainingMillis
                )
                val secs = ((outcome.remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
                val msg = m(
                    "محاولات خاطئة متكررة. انتظر $secs ثانية قبل إعادة المحاولة.",
                    "Too many failed attempts. Wait ${secs}s before retrying."
                )
                _pinOperationError.value = msg
                _toastMessage.emit(msg)
            }
            is PinChangeOutcome.CredentialMissingOrCorrupt -> {
                val msg = m("بيانات رمز الحماية غير صالحة أو تالفة", "Stored PIN credential is invalid or missing")
                _pinOperationError.value = msg
                _toastMessage.emit(msg)
            }
            is PinChangeOutcome.AlreadyEnabled,
            is PinChangeOutcome.PersistenceFailed -> {
                val msg = m("تعذر تحديث إعدادات الحماية", "Unable to update PIN settings")
                _pinOperationError.value = msg
                _toastMessage.emit(msg)
            }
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
                    triggerSource = "manual_sync",
                    database = database,
                    settingsStore = settingsStore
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
                LocalFileCryptoEngine.clearDecryptedViewCache(getApplication())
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
            latestLockProtectionRequired = false
            lockoutCountdownJob?.cancel()
            _pinLockoutRemainingMillis.value = 0L
            AppSessionGuard.reset()
            lockForSessionBoundary()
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
                if (t is CancellationException) throw t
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
    private suspend fun buildCurrentBackupSnapshot(now: Long): BackupSnapshot = withContext(Dispatchers.IO) {
        val settings = settingsStore.readReliableSettingsSnapshot()
        BackupSnapshot(
            exportedAtMillis = now,
            settings = settings,
            properties = database.propertyDao().getAllPropertiesOnce(),
            units = database.unitDao().getAllUnitsOnce(),
            tenants = database.tenantDao().getAllTenantsOnce(),
            customSchedules = database.customScheduleDao().getAllSchedulesOnce(),
            payments = database.paymentDao().getAllPaymentsOnce(),
            expenses = database.expenseDao().getAllExpensesOnce(),
            marketingOffers = database.marketingOfferDao().getAllOffersOnce(),
            marketingLeads = database.marketingLeadDao().getAllLeadsOnce(),
            tasks = database.taskEventDao().getAllTasksOnce(),
            communicationTemplates = database.communicationTemplateDao().getAllTemplates().first(),
            userAccounts = database.userAccountDao().getAllUsers().first(),
            leaseGroups = database.leaseGroupDao().getAllLeaseGroupsOnce(),
            leaseGroupUnits = database.leaseGroupDao().getAllCrossRefsOnce(),
            personUnitRoles = database.personUnitRoleDao().getAllRolesOnce(),
            importedAttachments = database.importedAttachmentDao().getAllAttachmentsOnce(),
            importBatches = database.importBatchDao().getAllBatchesOnce(),
            importItemLogs = database.importBatchDao().getAllItemLogsOnce(),
            formDrafts = database.formDraftDao().getAllDraftsOnce(),
            paymentSchedules = repository.getPaymentSchedulesOnce(),
            scheduledInstallments = repository.getScheduledInstallmentsOnce(),
            paymentCollectionTransactions = repository.getPaymentCollectionTransactionsOnce(),
            contractScheduleAuditLogs = repository.getContractScheduleAuditLogsOnce(),
            legalActions = repository.getLegalActionsOnce(),
            legalActionEvents = repository.getLegalActionEventsOnce(),
            contactExportTemplates = database.contactExportTemplateDao().getAllTemplatesOnce(),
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
        val nowMs = System.currentTimeMillis()
        val stageChanged = candidate.stageAr != current.stageAr || candidate.stageEn != current.stageEn
        val significantDelta = (clampedFraction - current.progressFraction) >= 0.02f
        val timeElapsed = (nowMs - lastBackupProgressEmitAtMs) >= 50L
        val isTerminalOrStart = !current.isActive ||
            current.isRestore != candidate.isRestore ||
            clampedFraction >= 0.99f ||
            clampedFraction <= 0.05f
        if (isTerminalOrStart || stageChanged || significantDelta || timeElapsed) {
            lastBackupProgressEmitAtMs = nowMs
            _backupProgress.value = candidate.copy(progressFraction = clampedFraction)
        }
    }

    private fun snapshotRestoredBatchDirs(filesDir: File): Set<String> {
        val root = File(filesDir, "restored_backup_files")
        if (!root.exists() || !root.isDirectory) return emptySet()
        return root.listFiles()?.filter { it.isDirectory }?.map { it.name }?.toHashSet() ?: emptySet()
    }

    private fun cleanupNewlyCreatedRestoredBatchDirs(filesDir: File, beforeNames: Set<String>) {
        val root = File(filesDir, "restored_backup_files")
        if (!root.exists() || !root.isDirectory) return
        root.listFiles()?.forEach { child ->
            if (child.isDirectory && child.name !in beforeNames) {
                runCatching { child.deleteRecursively() }
            }
        }
    }

    private fun computeFileSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        BufferedInputStream(FileInputStream(file), 16 * 1024).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun verifySafBackupWrite(
        context: Context,
        uri: Uri,
        expectedBytes: Long,
        expectedSha256: String,
        expectEncrypted: Boolean
    ) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(16 * 1024)
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            val head = ByteArray(12)
            var headLen = 0
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                if (headLen < head.size) {
                    val copyLen = minOf(read, head.size - headLen)
                    System.arraycopy(buf, 0, head, headLen, copyLen)
                    headLen += copyLen
                }
                digest.update(buf, 0, read)
                total += read
            }
            val headerOk = if (expectEncrypted) {
                headLen >= 8 && head.copyOfRange(0, 8).contentEquals("AQARENC1".toByteArray(Charsets.US_ASCII))
            } else {
                headLen >= 2 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()
            }
            if (!headerOk) {
                throw IllegalStateException("Saved backup file header verification failed")
            }
            if (total != expectedBytes) {
                throw IllegalStateException("Saved backup file size mismatch ($total vs $expectedBytes)")
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha.equals(expectedSha256, ignoreCase = true)) {
                throw IllegalStateException("Saved backup file readback checksum mismatch")
            }
        } ?: throw IllegalStateException("Unable to read back saved backup file for verification")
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
            lower.contains("missing or unreadable attachment") -> m(
                "تعذر إنشاء النسخة الاحتياطية لأن بعض المرفقات مفقودة أو غير قابلة للقراءة.",
                "Backup failed because one or more attachments are missing or unreadable."
            )
            lower.contains("newer backup schemaversion") || lower.contains("unsupported") -> m(
                "إصدار النسخة الاحتياطية غير مدعوم في هذا الإصدار من التطبيق.",
                "This backup schema version is not supported by this version of the app."
            ) + preservedSuffix
            lower.contains("checksum mismatch") -> m(
                "فشل التحقق من تطابق البصمة الرقمية (SHA-256) لبعض مرفقات النسخة الاحتياطية.",
                "SHA-256 checksum verification failed for one or more backup attachments."
            ) + preservedSuffix
            lower.contains("missing backup.json") || lower.contains("missing file entry") || lower.contains("unrecognized") -> m(
                "ملف النسخة الاحتياطية غير مكتمل أو بصيغة غير صالحة.",
                "Backup archive is incomplete or in an unsupported format."
            ) + preservedSuffix
            lower.contains("enospc") || lower.contains("no space") || lower.contains("insufficient storage") -> m(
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
        lastBackupProgressEmitAtMs = 0L
        _backupProgress.value = BackupProgressState(
            isActive = true,
            isRestore = false,
            progressFraction = 0.02f,
            stageAr = "جاري تجهيز البيانات للنسخ الاحتياطي...",
            stageEn = "Preparing backup snapshot..."
        )
        viewModelScope.launch {
            var operationSucceeded = false
            var stageFile: File? = null
            try {
                val now = System.currentTimeMillis()
                val exportResult = withContext(Dispatchers.IO) {
                    val snapshot = buildCurrentBackupSnapshot(now)
                    val stageDir = File(context.cacheDir, "backup_export_staging").apply { if (!exists()) mkdirs() }
                    val ext = if (!passphrase.isNullOrBlank()) "aqarenc" else "zip"
                    val localStage = File(stageDir, "export_${now}_${System.nanoTime()}.$ext")
                    stageFile = localStage

                    val progressMapper: (com.example.utils.BackupProgressUpdate) -> Unit = { upd ->
                        updateBackupProgressMonotonic(
                            BackupProgressState(
                                isActive = true,
                                isRestore = false,
                                progressFraction = (0.04f + upd.fraction * 0.72f).coerceIn(0.04f, 0.76f),
                                processedCount = upd.processedCount,
                                totalCount = upd.totalCount,
                                processedBytes = upd.processedBytes,
                                totalBytes = upd.totalBytes,
                                stageAr = upd.stageAr,
                                stageEn = upd.stageEn
                            )
                        )
                    }

                    val writeResult = BufferedOutputStream(localStage.outputStream(), 16 * 1024).use { outputStream ->
                        if (!passphrase.isNullOrBlank()) {
                            BackupManager.writeEncryptedBackupArchive(outputStream, snapshot, passphrase, onProgress = progressMapper)
                        } else {
                            BackupManager.writeBackupArchive(outputStream, snapshot, onProgress = progressMapper)
                        }
                    }

                    if (writeResult.missingFilesCount > 0 || writeResult.unreadableFileNames.isNotEmpty()) {
                        val sample = (writeResult.missingFileNames + writeResult.unreadableFileNames).distinct().take(3).joinToString(", ")
                        throw IllegalStateException("Missing or unreadable attachment(s) detected (${writeResult.missingFilesCount + writeResult.unreadableFileNames.size}): $sample")
                    }
                    if (!localStage.exists() || localStage.length() <= 0L || writeResult.compressedArchiveBytes <= 0L) {
                        error("Written backup archive is empty")
                    }

                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = false,
                            progressFraction = 0.80f,
                            processedCount = writeResult.includedFilesCount.coerceAtLeast(1),
                            totalCount = writeResult.includedFilesCount.coerceAtLeast(1),
                            processedBytes = localStage.length(),
                            totalBytes = localStage.length(),
                            stageAr = "جاري التحقق من سلامة الأرشيف...",
                            stageEn = "Verifying archive integrity..."
                        )
                    )

                    BackupManager.verifyWrittenBackupArchive(
                        archiveFile = localStage,
                        passphrase = passphrase,
                        expectManifestFileCount = writeResult.includedFilesCount
                    )
                    val stageSha = computeFileSha256Hex(localStage)
                    val stageBytes = localStage.length()

                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = false,
                            progressFraction = 0.88f,
                            processedCount = writeResult.includedFilesCount.coerceAtLeast(1),
                            totalCount = writeResult.includedFilesCount.coerceAtLeast(1),
                            processedBytes = 0L,
                            totalBytes = stageBytes,
                            stageAr = "جاري نسخ النسخة إلى الموقع المختار...",
                            stageEn = "Writing verified backup to destination..."
                        )
                    )

                    try {
                        context.contentResolver.openOutputStream(uri)?.use { destOut ->
                            val buf = ByteArray(16 * 1024)
                            BufferedInputStream(FileInputStream(localStage), 16 * 1024).use { srcIn ->
                                while (true) {
                                    val read = srcIn.read(buf)
                                    if (read <= 0) break
                                    destOut.write(buf, 0, read)
                                }
                                destOut.flush()
                            }
                        } ?: error("Cannot open output stream for destination file")

                        updateBackupProgressMonotonic(
                            BackupProgressState(
                                isActive = true,
                                isRestore = false,
                                progressFraction = 0.95f,
                                processedCount = writeResult.includedFilesCount.coerceAtLeast(1),
                                totalCount = writeResult.includedFilesCount.coerceAtLeast(1),
                                processedBytes = stageBytes,
                                totalBytes = stageBytes,
                                stageAr = "جاري التحقق النهائي من الملف المحفوظ...",
                                stageEn = "Verifying written destination file..."
                            )
                        )
                        verifySafBackupWrite(
                            context = context,
                            uri = uri,
                            expectedBytes = stageBytes,
                            expectedSha256 = stageSha,
                            expectEncrypted = !passphrase.isNullOrBlank()
                        )
                    } catch (t: Throwable) {
                        runCatching { context.contentResolver.delete(uri, null, null) }
                        throw t
                    }
                    writeResult.copy(compressedArchiveBytes = stageBytes)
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
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val reason = buildBackupFailureReason(t, isRestore = false)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                runCatching { stageFile?.delete() }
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
        lastBackupProgressEmitAtMs = 0L
        _backupProgress.value = BackupProgressState(
            isActive = true,
            isRestore = false,
            progressFraction = 0.02f,
            stageAr = "جاري تجهيز ملف النسخة للمشاركة...",
            stageEn = "Preparing backup archive for upload..."
        )
        viewModelScope.launch {
            var stageFile: File? = null
            var publishedOutFile: File? = null
            var shareSucceeded = false
            try {
                val now = System.currentTimeMillis()
                val ext = if (!passphrase.isNullOrBlank()) "aqarenc" else "zip"
                val (file, exportResult) = withContext(Dispatchers.IO) {
                    val snapshot = buildCurrentBackupSnapshot(now)
                    val dir = File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
                    val localStage = File(dir, ".stage_AqarPlus_Backup_${now}_${System.nanoTime()}.$ext")
                    stageFile = localStage
                    val outFile = File(dir, "AqarPlus_Backup_${Formatters.formatFileTimestamp(now)}.$ext")
                    val progressMapper: (com.example.utils.BackupProgressUpdate) -> Unit = { upd ->
                        updateBackupProgressMonotonic(
                            BackupProgressState(
                                isActive = true,
                                isRestore = false,
                                progressFraction = (0.04f + upd.fraction * 0.80f).coerceIn(0.04f, 0.84f),
                                processedCount = upd.processedCount,
                                totalCount = upd.totalCount,
                                processedBytes = upd.processedBytes,
                                totalBytes = upd.totalBytes,
                                stageAr = upd.stageAr,
                                stageEn = upd.stageEn
                            )
                        )
                    }
                    val res = BufferedOutputStream(localStage.outputStream(), 16 * 1024).use { out ->
                        if (!passphrase.isNullOrBlank()) {
                            BackupManager.writeEncryptedBackupArchive(out, snapshot, passphrase, onProgress = progressMapper)
                        } else {
                            BackupManager.writeBackupArchive(out, snapshot, onProgress = progressMapper)
                        }
                    }
                    if (res.missingFilesCount > 0 || res.unreadableFileNames.isNotEmpty()) {
                        val sample = (res.missingFileNames + res.unreadableFileNames).distinct().take(3).joinToString(", ")
                        throw IllegalStateException("Missing or unreadable attachment(s) detected (${res.missingFilesCount + res.unreadableFileNames.size}): $sample")
                    }
                    if (!localStage.exists() || localStage.length() <= 0L || res.compressedArchiveBytes <= 0L) {
                        error("Generated backup file is empty")
                    }
                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = false,
                            progressFraction = 0.90f,
                            processedCount = res.includedFilesCount.coerceAtLeast(1),
                            totalCount = res.includedFilesCount.coerceAtLeast(1),
                            processedBytes = localStage.length(),
                            totalBytes = localStage.length(),
                            stageAr = "جاري التحقق من سلامة النسخة قبل الرفع...",
                            stageEn = "Verifying archive integrity before upload..."
                        )
                    )
                    BackupManager.verifyWrittenBackupArchive(
                        archiveFile = localStage,
                        passphrase = passphrase,
                        expectManifestFileCount = res.includedFilesCount
                    )
                    if (outFile.exists()) outFile.delete()
                    if (!localStage.renameTo(outFile)) {
                        error("Failed to finalize backup share file")
                    }
                    stageFile = null
                    publishedOutFile = outFile
                    outFile to res.copy(compressedArchiveBytes = outFile.length())
                }

                val shared = ReportExporter.shareToGoogleDriveOrChooser(
                    context = context,
                    file = file,
                    title = m("نسخة احتياطية - ${state.settings.officeName}", "Backup - ${state.settings.officeName}")
                )
                shareSucceeded = shared
                if (shared) {
                    _lastBackupExportResult.value = exportResult
                    updateBackupProgressMonotonic(
                        BackupProgressState(
                            isActive = true,
                            isRestore = false,
                            progressFraction = 1.0f,
                            processedCount = exportResult.includedFilesCount.coerceAtLeast(1),
                            totalCount = exportResult.includedFilesCount.coerceAtLeast(1),
                            processedBytes = file.length(),
                            totalBytes = file.length(),
                            stageAr = "تم تجهيز النسخة وفتح نافذة المشاركة",
                            stageEn = "Backup prepared and opened in Share Sheet"
                        )
                    )
                    _toastMessage.emit(
                        m(
                            "تم تجهيز ملف النسخة وفتح نافذة المشاركة؛ أكمل الرفع من التطبيق المختار.",
                            "Backup prepared and share sheet opened; finish uploading in the chosen app."
                        )
                    )
                } else {
                    val shareErr = m("تعذر فتح تطبيق المشاركة لرفع النسخة الاحتياطية", "Unable to open share sheet for backup upload")
                    _backupErrorMessage.value = shareErr
                    _toastMessage.emit(shareErr)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val reason = buildBackupFailureReason(t, isRestore = false)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                runCatching { stageFile?.delete() }
                if (!shareSucceeded) {
                    runCatching { publishedOutFile?.delete() }
                }
                _backupProgress.value = BackupProgressState()
                _isExporting.value = false
                backupOperationLock.set(false)
            }
        }
    }

    private fun writePersistedSettingsSnapshotForRestore(archiveDir: File, settings: CompanySettings): File {
        val target = File(archiveDir, "previous_settings_snapshot.json")
        val tmp = File(archiveDir, "previous_settings_snapshot.json.tmp")
        val payload = SettingsDataStore.encodeSettingsSnapshotJson(settings).toByteArray(Charsets.UTF_8)
        FileOutputStream(tmp).use { out ->
            out.write(payload)
            out.fd.sync()
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    private fun promoteIsolatedAttachmentsForRestore(isolatedBatchDir: File, finalLiveBatchDir: File) {
        finalLiveBatchDir.mkdirs()
        val isolatedCanonical = runCatching { isolatedBatchDir.canonicalPath }.getOrDefault(isolatedBatchDir.absolutePath)
        isolatedBatchDir.walkTopDown()
            .filter { it.isFile }
            .forEach { src ->
                val srcCanonical = runCatching { src.canonicalPath }.getOrDefault(src.absolutePath)
                val rel = srcCanonical.removePrefix(isolatedCanonical).trimStart(File.separatorChar)
                val dest = File(finalLiveBatchDir, rel)
                dest.parentFile?.mkdirs()
                src.copyTo(dest, overwrite = true)
                if (!dest.exists() || !dest.isFile || !dest.canRead() || dest.length() != src.length()) {
                    throw IllegalStateException("Failed verifying promoted attachment file: ${dest.name}")
                }
            }
    }

    private suspend fun executeJournaledInAppRestore(
        context: Context,
        stagingFile: File,
        passphrase: String?,
        extractStartFraction: Float,
        extractSpanFraction: Float,
        triggerSource: String,
        successStageAr: String,
        successStageEn: String,
        successToast: String
    ) {
        val tempRestoreDbName = "${AppDatabase.DATABASE_NAME}_inapp_restore_temp.db"
        val isolatedWorkspace = File(
            context.cacheDir,
            "inapp_restore_staging/extracted_${System.currentTimeMillis()}_${System.nanoTime()}"
        )
        try {
            withContext(Dispatchers.IO) {
                val previousSettingsSnapshot = settingsStore.readReliableSettingsSnapshot()
                isolatedWorkspace.mkdirs()

                val stagedSnapshot = BackupManager.readBackupArchiveFromFile(
                    file = stagingFile,
                    targetFilesDir = isolatedWorkspace,
                    passphrase = passphrase,
                    onProgress = { upd ->
                        updateBackupProgressMonotonic(
                            BackupProgressState(
                                isActive = true,
                                isRestore = true,
                                progressFraction = (extractStartFraction + upd.fraction * extractSpanFraction)
                                    .coerceIn(extractStartFraction, extractStartFraction + extractSpanFraction),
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
                ensureActive()

                val isolatedBatchDir = File(isolatedWorkspace, "restored_backup_files")
                    .listFiles()
                    ?.firstOrNull { it.isDirectory }
                BackupManager.verifyRestoredSnapshotAttachments(
                    snapshot = stagedSnapshot,
                    expectedBatchDir = isolatedBatchDir
                )

                val hasExtractedFiles = isolatedBatchDir?.walkTopDown()?.any { it.isFile } == true
                val finalLiveBatchDir = if (hasExtractedFiles && isolatedBatchDir != null) {
                    File(context.filesDir, "restored_backup_files/${isolatedBatchDir.name}")
                } else {
                    null
                }
                val preparedLiveSnapshot = if (hasExtractedFiles && isolatedBatchDir != null && finalLiveBatchDir != null) {
                    BackupManager.rebaseSnapshotBatchDirectory(
                        snapshot = stagedSnapshot,
                        fromBatchDir = isolatedBatchDir,
                        toBatchDir = finalLiveBatchDir
                    )
                } else {
                    stagedSnapshot
                }

                // Stage 2: Verify full restore + legacy reconciliation + foreign keys in a disposable temp Room DB
                context.deleteDatabase(tempRestoreDbName)
                val tempDb = Room.databaseBuilder(
                    context,
                    AppDatabase::class.java,
                    tempRestoreDbName
                )
                    .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
                    .build()
                try {
                    PropertyRepository(context, tempDb, settingsStore).restoreBackupSnapshot(
                        snapshot = preparedLiveSnapshot,
                        applySettingsToDataStore = false
                    )
                } finally {
                    runCatching { tempDb.close() }
                }

                val tempDbFile = context.getDatabasePath(tempRestoreDbName)
                SQLiteDatabase.openDatabase(
                    tempDbFile.path,
                    null,
                    SQLiteDatabase.OPEN_READWRITE
                ).use { raw ->
                    raw.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                    raw.rawQuery("PRAGMA foreign_key_check", null).use { c ->
                        if (c.moveToFirst()) {
                            throw IllegalStateException("Restored backup failed foreign_key_check on ${c.getString(0)}.")
                        }
                    }
                    raw.rawQuery("PRAGMA integrity_check", null).use { c ->
                        if (!c.moveToFirst() || !c.getString(0).equals("ok", ignoreCase = true) || c.moveToNext()) {
                            throw IllegalStateException("Restored backup failed PRAGMA integrity_check.")
                        }
                    }
                }
                context.deleteDatabase(tempRestoreDbName)
                ensureActive()

                // Stage 3: Capture pre-restore DB snapshot + archive + settings snapshot + Transaction Journal
                val preRestoreSnapshot = buildCurrentBackupSnapshot(System.currentTimeMillis())
                val archiveDir = AppDatabase.prepareArchiveDirectoryKeepingOpenInstance(context, database)
                val settingsSnapshotFile = writePersistedSettingsSnapshotForRestore(archiveDir, previousSettingsSnapshot)
                val txId = "inapp_restore_${System.currentTimeMillis()}_${System.nanoTime()}"
                var journal = AppDatabase.RestoreTransactionJournal(
                    txId = txId,
                    phase = AppDatabase.RestoreTxPhase.PROMOTING_DB,
                    archiveDirPath = archiveDir.absolutePath,
                    liveBatchDirPath = finalLiveBatchDir?.absolutePath.orEmpty(),
                    previousSettingsSnapshotPath = settingsSnapshotFile.absolutePath
                )
                AppDatabase.writeRestoreTransactionJournal(context, journal)

                var settingsMutationAttempted = false
                try {
                    val commitBase = extractStartFraction + extractSpanFraction
                    val commitSpan = (0.96f - commitBase).coerceAtLeast(0.15f)
                    repository.restoreBackupSnapshot(
                        snapshot = preparedLiveSnapshot,
                        applySettingsToDataStore = false
                    ) { frac, processed, total, stageAr, stageEn ->
                        updateBackupProgressMonotonic(
                            BackupProgressState(
                                isActive = true,
                                isRestore = true,
                                progressFraction = (commitBase + frac * commitSpan).coerceIn(commitBase, 0.96f),
                                processedCount = processed,
                                totalCount = total,
                                processedBytes = stagingFile.length(),
                                totalBytes = stagingFile.length(),
                                stageAr = stageAr,
                                stageEn = stageEn
                            )
                        )
                    }
                    AppDatabase.verifyOpenDatabaseIntegrityForRestore(database)

                    journal = journal.copy(phase = AppDatabase.RestoreTxPhase.DB_PROMOTED)
                    AppDatabase.writeRestoreTransactionJournal(context, journal)
                    if (inAppRestoreStopAfterPhaseForCrashTest == AppDatabase.RestoreTxPhase.DB_PROMOTED) {
                        runCatching { database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() } }
                        AppDatabase.closeAndClearCacheForRecovery()
                        throw SimulatedInAppCrashForTest()
                    }
                    inAppRestorePhaseHookForTest?.invoke(AppDatabase.RestoreTxPhase.DB_PROMOTED)
                    ensureActive()

                    if (hasExtractedFiles && isolatedBatchDir != null && finalLiveBatchDir != null) {
                        promoteIsolatedAttachmentsForRestore(isolatedBatchDir, finalLiveBatchDir)
                        journal = journal.copy(phase = AppDatabase.RestoreTxPhase.ATTACHMENTS_PROMOTED)
                        AppDatabase.writeRestoreTransactionJournal(context, journal)
                        if (inAppRestoreStopAfterPhaseForCrashTest == AppDatabase.RestoreTxPhase.ATTACHMENTS_PROMOTED) {
                            runCatching { database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() } }
                            AppDatabase.closeAndClearCacheForRecovery()
                            throw SimulatedInAppCrashForTest()
                        }
                        inAppRestorePhaseHookForTest?.invoke(AppDatabase.RestoreTxPhase.ATTACHMENTS_PROMOTED)
                        ensureActive()
                    }

                    journal = journal.copy(phase = AppDatabase.RestoreTxPhase.DB_VERIFIED)
                    AppDatabase.writeRestoreTransactionJournal(context, journal)
                    if (inAppRestoreStopAfterPhaseForCrashTest == AppDatabase.RestoreTxPhase.DB_VERIFIED) {
                        runCatching { database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() } }
                        AppDatabase.closeAndClearCacheForRecovery()
                        throw SimulatedInAppCrashForTest()
                    }
                    inAppRestorePhaseHookForTest?.invoke(AppDatabase.RestoreTxPhase.DB_VERIFIED)
                    ensureActive()

                    val commitMillis = System.currentTimeMillis()
                    settingsMutationAttempted = true
                    val overrideAction = inAppRestoreSettingsOverrideForTest
                    if (overrideAction != null) {
                        overrideAction.invoke(settingsStore, preparedLiveSnapshot.settings, commitMillis)
                    } else {
                        settingsStore.restoreFromBackupAtomically(preparedLiveSnapshot.settings, commitMillis)
                    }
                    journal = journal.copy(phase = AppDatabase.RestoreTxPhase.SETTINGS_COMMITTED)
                    AppDatabase.writeRestoreTransactionJournal(context, journal)
                    if (inAppRestoreStopAfterPhaseForCrashTest == AppDatabase.RestoreTxPhase.SETTINGS_COMMITTED) {
                        runCatching { database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() } }
                        AppDatabase.closeAndClearCacheForRecovery()
                        throw SimulatedInAppCrashForTest()
                    }
                    inAppRestorePhaseHookForTest?.invoke(AppDatabase.RestoreTxPhase.SETTINGS_COMMITTED)
                    ensureActive()

                    runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(context) }
                    AppDatabase.clearRestoreTransactionJournal(context)
                } catch (postErr: Throwable) {
                    if (postErr is SimulatedInAppCrashForTest) {
                        throw postErr
                    }
                    val rollbackFailure = withContext(NonCancellable) {
                        runCatching {
                            AppDatabase.writeRestoreTransactionJournal(
                                context,
                                journal.copy(phase = AppDatabase.RestoreTxPhase.ROLLING_BACK)
                            )
                        }
                        var settingsRollbackErr: Throwable? = null
                        if (settingsMutationAttempted) {
                            val res = runCatching {
                                settingsStore.restoreFromBackupAtomically(
                                    previousSettingsSnapshot,
                                    previousSettingsSnapshot.lastBackupMillis
                                )
                            }
                            if (res.isFailure) settingsRollbackErr = res.exceptionOrNull()
                        }
                        val attachmentsRollback = runCatching {
                            if (finalLiveBatchDir != null && finalLiveBatchDir.exists()) {
                                finalLiveBatchDir.deleteRecursively()
                            }
                            if (finalLiveBatchDir != null && finalLiveBatchDir.exists()) {
                                throw IllegalStateException("Failed removing promoted attachment directory: ${finalLiveBatchDir.name}")
                            }
                        }
                        val dbRollback = runCatching {
                            repository.restoreBackupSnapshot(
                                snapshot = preRestoreSnapshot,
                                applySettingsToDataStore = false
                            )
                            AppDatabase.verifyOpenDatabaseIntegrityForRestore(database)
                        }.recoverCatching {
                            AppDatabase.rollbackPromotedRecoveryDatabase(context, archiveDir)
                        }
                        runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(context) }
                        if (settingsRollbackErr == null && attachmentsRollback.isSuccess && dbRollback.isSuccess) {
                            runCatching { AppDatabase.clearRestoreTransactionJournal(context) }
                            null
                        } else {
                            settingsRollbackErr
                                ?: attachmentsRollback.exceptionOrNull()
                                ?: dbRollback.exceptionOrNull()
                        }
                    }
                    if (postErr is CancellationException) {
                        throw postErr
                    }
                    if (rollbackFailure != null) {
                        postErr.addSuppressed(rollbackFailure)
                    }
                    throw postErr
                }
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
            triggerNotificationResync(triggerSource = triggerSource)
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
                    stageAr = successStageAr,
                    stageEn = successStageEn
                )
            )
            _toastMessage.emit(successToast)
        } finally {
            runCatching { isolatedWorkspace.deleteRecursively() }
            runCatching { context.deleteDatabase(tempRestoreDbName) }
        }
    }

    fun restoreBackupFromUri(uri: Uri, passphrase: String? = null) {
        if (!tryAcquireBackupOperationLock()) return
        val context = getApplication<Application>()
        _backupErrorMessage.value = null
        _isExporting.value = true
        lastBackupProgressEmitAtMs = 0L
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
                    _pendingLegacyBackupPassphrase = passphrase
                    _pendingLegacyBackupRestore.value = archiveInspection.inspection
                    keepStagingForConfirmation = true
                    return@launch
                }

                executeJournaledInAppRestore(
                    context = context,
                    stagingFile = stagingFile!!,
                    passphrase = passphrase,
                    extractStartFraction = 0.18f,
                    extractSpanFraction = 0.48f,
                    triggerSource = "restore_backup",
                    successStageAr = "تمت استعادة النسخة الاحتياطية والتحقق منها",
                    successStageEn = "Backup restored and verified",
                    successToast = m("تمت استعادة النسخة الاحتياطية بنجاح", "Backup restored successfully")
                )
            } catch (_: SimulatedInAppCrashForTest) {
                // Leave on-disk journal/DB/attachments/archive in simulated crash state for startup recovery tests.
            } catch (_: BackupPassphraseRequiredException) {
                _pendingEncryptedBackupFile?.delete()
                _pendingEncryptedBackupFile = stagingFile
                _pendingEncryptedRestorePrompt.value = true
                keepStagingForConfirmation = true
            } catch (ce: CancellationException) {
                runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(context) }
                throw ce
            } catch (t: Throwable) {
                runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(context) }
                val reason = buildBackupFailureReason(t, isRestore = true)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                if (!keepStagingForConfirmation) {
                    runCatching { stagingFile?.delete() }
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
        lastBackupProgressEmitAtMs = 0L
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
                    _pendingLegacyBackupPassphrase = passphrase
                    _pendingLegacyBackupRestore.value = archiveInspection.inspection
                    keepStagingForLegacy = true
                    return@launch
                }
                executeJournaledInAppRestore(
                    context = context,
                    stagingFile = stagingFile,
                    passphrase = passphrase,
                    extractStartFraction = 0.12f,
                    extractSpanFraction = 0.54f,
                    triggerSource = "restore_encrypted_backup",
                    successStageAr = "تم فك التشفير واستعادة النسخة بنجاح",
                    successStageEn = "Encrypted backup decrypted and verified",
                    successToast = m("تم فك التشفير واستعادة النسخة الاحتياطية بنجاح", "Encrypted backup decrypted and restored")
                )
            } catch (_: SimulatedInAppCrashForTest) {
                // Leave on-disk journal/DB/attachments/archive in simulated crash state for startup recovery tests.
            } catch (ce: CancellationException) {
                runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(context) }
                throw ce
            } catch (t: Throwable) {
                runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(context) }
                val reason = buildBackupFailureReason(t, isRestore = true)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                if (!keepStagingForLegacy && _pendingEncryptedBackupFile == null) {
                    runCatching { stagingFile.delete() }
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
            _pendingLegacyBackupPassphrase = null
            _pendingLegacyBackupRestore.value = null
            backupOperationLock.set(false)
            return
        }
        val legacyVersion = _pendingLegacyBackupRestore.value?.schemaVersion ?: 7
        val legacyPassphrase = _pendingLegacyBackupPassphrase
        _pendingLegacyBackupFile = null
        _pendingLegacyBackupPassphrase = null
        _pendingLegacyBackupRestore.value = null
        val context = getApplication<Application>()
        _backupErrorMessage.value = null
        _isExporting.value = true
        lastBackupProgressEmitAtMs = 0L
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
                executeJournaledInAppRestore(
                    context = context,
                    stagingFile = stagingFile,
                    passphrase = legacyPassphrase,
                    extractStartFraction = 0.05f,
                    extractSpanFraction = 0.50f,
                    triggerSource = "restore_legacy_backup_v$legacyVersion",
                    successStageAr = "تمت استعادة النسخة القديمة ومصالحة الجداول",
                    successStageEn = "Legacy backup restored and verified",
                    successToast = m(
                        "تمت استعادة النسخة القديمة (v$legacyVersion) ومصالحة جدول الأقساط بنجاح",
                        "Legacy backup (v$legacyVersion) restored and schedules reconciled successfully"
                    )
                )
            } catch (_: SimulatedInAppCrashForTest) {
                // Leave on-disk journal/DB/attachments/archive in simulated crash state for startup recovery tests.
            } catch (ce: CancellationException) {
                runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(context) }
                throw ce
            } catch (t: Throwable) {
                runCatching { LocalFileCryptoEngine.clearDecryptedViewCache(context) }
                val reason = buildBackupFailureReason(t, isRestore = true)
                _backupErrorMessage.value = reason
                _toastMessage.emit(reason)
            } finally {
                runCatching { stagingFile.delete() }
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
        _pendingLegacyBackupPassphrase = null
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
            } catch (ce: CancellationException) {
                throw ce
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
                        precomputedBalanceResolution = state.balanceResolution
                    )
                }
                val file = ReportExporter.generateFinancialReportPdf(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    payments = state.payments,
                    expenses = state.expenses,
                    legalActions = state.legalActions,
                    paymentSchedules = state.paymentSchedules,
                    scheduledInstallments = state.scheduledInstallments,
                    paymentCollections = state.paymentCollectionTransactions,
                    sequenceResolution = state.paymentSequenceResolution,
                    analyticsSnapshot = snapshot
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
                        precomputedBalanceResolution = state.balanceResolution
                    )
                }
                val file = ReportExporter.generateExcelWorkbook(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    payments = state.payments,
                    expenses = state.expenses,
                    legalActions = state.legalActions,
                    legalActionEvents = state.legalActionEvents,
                    paymentSchedules = state.paymentSchedules,
                    scheduledInstallments = state.scheduledInstallments,
                    paymentCollections = state.paymentCollectionTransactions,
                    sequenceResolution = state.paymentSequenceResolution,
                    analyticsSnapshot = snapshot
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
        ownerName = state.settings.ownerName,
        paymentCollections = state.paymentCollectionTransactions,
        balanceResolution = state.balanceResolution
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
                        filter = filter,
                        precomputedBalanceResolution = state.balanceResolution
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
                        filter = filter,
                        precomputedBalanceResolution = state.balanceResolution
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

private data class PortfolioCoreBase(
    val properties: List<PropertyEntity>,
    val units: List<UnitEntity>,
    val tenants: List<TenantEntity>,
    val customSchedules: List<CustomScheduleItemEntity>,
    val payments: List<PaymentEntity>,
    val expenses: List<ExpenseEntity>
)

private data class FinancialInputsBundle(
    val properties: List<PropertyEntity>,
    val units: List<UnitEntity>,
    val tenants: List<TenantEntity>,
    val customSchedules: List<CustomScheduleItemEntity>,
    val payments: List<PaymentEntity>,
    val expenses: List<ExpenseEntity>,
    val paymentSchedules: List<PaymentScheduleEntity>,
    val scheduledInstallments: List<ScheduledInstallmentEntity>,
    val paymentCollectionTransactions: List<PaymentCollectionTransactionEntity>,
    val contractScheduleAuditLogs: List<ContractScheduleAuditLogEntity>,
    val legalActions: List<LegalActionEntity>,
    val dayClockKey: String
)

private data class FinancialComputedBundle(
    val inputs: FinancialInputsBundle,
    val nowMillis: Long,
    val vacantUnits: Int,
    val maintenanceUnits: Int,
    val overdueCount: Int,
    val expiringSoonCount: Int,
    val pendingExpensesCount: Int,
    val baseMetrics: DashboardMetrics,
    val portfolioCollectionMetrics: PortfolioCollectionMetrics,
    val paymentSequenceResolution: PaymentSequenceResolution,
    val balanceResolution: BalanceResolutionResult,
    val tenantScheduleProgressById: Map<Long, Pair<Int, Int>>,
    val activeLegalCountByTenantId: Map<Long, Int>
)

private data class NonFinancialBaseTuple(
    val tasks: List<TaskEventEntity>,
    val templates: List<CommunicationTemplateEntity>,
    val contactExportTemplates: List<ContactExportTemplateEntity>,
    val users: List<UserAccountEntity>,
    val marketingOffers: List<MarketingOfferEntity>
)

private data class NonFinancialBundle(
    val marketingOffers: List<MarketingOfferEntity>,
    val marketingLeads: List<MarketingLeadEntity>,
    val tasks: List<TaskEventEntity>,
    val communicationTemplates: List<CommunicationTemplateEntity>,
    val contactExportTemplates: List<ContactExportTemplateEntity>,
    val userAccounts: List<UserAccountEntity>,
    val leaseGroups: List<LeaseGroupEntity>,
    val leaseGroupUnits: List<LeaseGroupUnitCrossRef>,
    val personUnitRoles: List<PersonUnitRoleEntity>,
    val importedAttachments: List<ImportedAttachmentEntity>,
    val importBatches: List<ImportBatchEntity>,
    val activeDrafts: List<FormDraftEntity>,
    val legalActionEvents: List<LegalActionEventEntity>
)
