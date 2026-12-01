package com.example.domain.payments

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.PaymentStatus
import com.example.data.local.toDomain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

data class FinancialStatusRefreshOutcome(
    val updatedCount: Int,
    val skippedBecauseCurrent: Boolean,
    val localDateIso: String,
    val timeZoneId: String
)

data class FinancialRefreshStateSnapshot(
    val sequence: Long = 0L,
    val localDateIso: String = "",
    val timeZoneId: String = "",
    val lastRefreshedAtMillis: Long = 0L,
    val lastUpdatedCount: Int = 0
)

object TimeStatusRefreshHelper {

    private const val PREFS_NAME = "aqar_financial_status_refresh_prefs"
    private const val KEY_LAST_DAY_TZ = "last_completed_day_tz_key"

    private val refreshMutex = Mutex()
    private val inMemoryLastDayTzByDbHash = ConcurrentHashMap<Int, String>()

    private val _refreshStateFlow = MutableStateFlow(FinancialRefreshStateSnapshot())
    val refreshStateFlow: StateFlow<FinancialRefreshStateSnapshot> = _refreshStateFlow.asStateFlow()

    suspend fun refreshTimeDependentStatuses(
        database: AppDatabase,
        nowMillis: Long = System.currentTimeMillis()
    ): Int = refreshMutex.withLock {
        val today = RiyadhDate.fromEpochMillis(nowMillis)
        val updatedCount = runRefreshTransactionLocked(database, nowMillis, today)
        emitSnapshotLocked(today, nowMillis, updatedCount)
        updatedCount
    }

    suspend fun refreshIfDue(
        context: Context,
        database: AppDatabase,
        nowMillis: Long = System.currentTimeMillis(),
        force: Boolean = false
    ): FinancialStatusRefreshOutcome = refreshMutex.withLock {
        val today = RiyadhDate.fromEpochMillis(nowMillis)
        val localDateIso = today.toIsoDate()
        val timeZoneId = TimeZone.getDefault().id
        val dayTzKey = "$localDateIso|$timeZoneId"
        val isPersistentDb = runCatching {
            !database.openHelper.databaseName.isNullOrBlank()
        }.getOrDefault(false)

        if (!force) {
            val savedKey = if (isPersistentDb) {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_LAST_DAY_TZ, null)
            } else {
                inMemoryLastDayTzByDbHash[System.identityHashCode(database)]
            }
            if (savedKey == dayTzKey) {
                val currentSnapshot = _refreshStateFlow.value
                if (currentSnapshot.localDateIso != localDateIso || currentSnapshot.timeZoneId != timeZoneId) {
                    emitSnapshotLocked(today, nowMillis, 0)
                }
                return@withLock FinancialStatusRefreshOutcome(
                    updatedCount = 0,
                    skippedBecauseCurrent = true,
                    localDateIso = localDateIso,
                    timeZoneId = timeZoneId
                )
            }
        }

        val updatedCount = runRefreshTransactionLocked(database, nowMillis, today)
        if (isPersistentDb) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_DAY_TZ, dayTzKey)
                .apply()
        } else {
            inMemoryLastDayTzByDbHash[System.identityHashCode(database)] = dayTzKey
        }
        emitSnapshotLocked(today, nowMillis, updatedCount)

        FinancialStatusRefreshOutcome(
            updatedCount = updatedCount,
            skippedBecauseCurrent = false,
            localDateIso = localDateIso,
            timeZoneId = timeZoneId
        )
    }

    fun clearCheckpoint(context: Context? = null) {
        inMemoryLastDayTzByDbHash.clear()
        context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.remove(KEY_LAST_DAY_TZ)
            ?.apply()
    }

    private suspend fun runRefreshTransactionLocked(
        database: AppDatabase,
        nowMillis: Long,
        today: RiyadhDate
    ): Int {
        var updatedCount = 0

        database.withTransaction {
            val paymentDao = database.paymentDao()
            val allPayments = paymentDao.getAllPaymentsOnce()
            for (payment in allPayments) {
                if (payment.statusEnum == PaymentStatus.PENDING) {
                    val dueDate = RiyadhDate.fromEpochMillis(payment.dueDateMillis)
                    if (dueDate < today) {
                        paymentDao.updatePayment(
                            payment.copy(status = PaymentStatus.OVERDUE.name)
                        )
                        updatedCount++
                    }
                }
            }

            val installmentDao = database.scheduledInstallmentDao()
            val allInstallments = installmentDao.getAllInstallmentsOnce()
            for (inst in allInstallments) {
                if (inst.status == InstallmentStatus.PAID.name ||
                    inst.status == InstallmentStatus.CANCELLED.name
                ) {
                    continue
                }
                val resolved = InstallmentStatusAutoUpdater.resolveStatus(inst.toDomain(), today)
                if (resolved.name != inst.status) {
                    installmentDao.updateInstallment(
                        inst.copy(
                            status = resolved.name,
                            updatedAtMillis = nowMillis
                        )
                    )
                    updatedCount++
                }
            }
        }

        return updatedCount
    }

    private fun emitSnapshotLocked(
        today: RiyadhDate,
        nowMillis: Long,
        updatedCount: Int
    ) {
        val prev = _refreshStateFlow.value
        _refreshStateFlow.value = FinancialRefreshStateSnapshot(
            sequence = prev.sequence + 1L,
            localDateIso = today.toIsoDate(),
            timeZoneId = TimeZone.getDefault().id,
            lastRefreshedAtMillis = nowMillis,
            lastUpdatedCount = updatedCount
        )
    }
}

