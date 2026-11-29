package com.example.domain.payments

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.PaymentStatus
import com.example.data.local.toDomain

object TimeStatusRefreshHelper {

    suspend fun refreshTimeDependentStatuses(
        database: AppDatabase,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val today = RiyadhDate.fromEpochMillis(nowMillis)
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
}
