package com.example.domain.legal

import com.example.data.local.LegalActionEntity
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.ScheduledInstallmentEntity

enum class LegalLinkBadgeState {
    NONE,
    ACTIVE,
    CLOSED_ONLY
}

class LegalLinkLookup(
    legalActions: List<LegalActionEntity>,
    installments: List<ScheduledInstallmentEntity>,
    payments: List<PaymentEntity>,
    collections: List<PaymentCollectionTransactionEntity> = emptyList()
) {
    private val activeInstallmentIds = HashSet<Long>()
    private val closedInstallmentIds = HashSet<Long>()
    private val activePaymentIds = HashSet<Long>()
    private val closedPaymentIds = HashSet<Long>()

    init {
        val paymentIdsByInstallmentId = HashMap<Long, MutableSet<Long>>()
        val installmentIdsByPaymentId = HashMap<Long, MutableSet<Long>>()

        fun linkPair(installmentId: Long?, paymentId: Long?) {
            if (installmentId == null || installmentId <= 0L || paymentId == null || paymentId <= 0L) return
            paymentIdsByInstallmentId.getOrPut(installmentId) { HashSet() }.add(paymentId)
            installmentIdsByPaymentId.getOrPut(paymentId) { HashSet() }.add(installmentId)
        }

        for (inst in installments) {
            linkPair(inst.id, inst.legacyPaymentId)
        }
        for (pay in payments) {
            linkPair(pay.installmentId, pay.id)
        }
        for (tx in collections) {
            linkPair(tx.installmentId, tx.legacyPaymentId)
        }

        for (action in legalActions) {
            val targetInstSet = if (action.isClosed) closedInstallmentIds else activeInstallmentIds
            val targetPaySet = if (action.isClosed) closedPaymentIds else activePaymentIds

            for (instId in action.linkedInstallmentIds) {
                targetInstSet.add(instId)
                paymentIdsByInstallmentId[instId]?.let { targetPaySet.addAll(it) }
            }
            for (payId in action.linkedPaymentIds) {
                targetPaySet.add(payId)
                installmentIdsByPaymentId[payId]?.let { targetInstSet.addAll(it) }
            }
        }
    }

    fun stateForInstallment(installmentId: Long): LegalLinkBadgeState = when {
        installmentId in activeInstallmentIds -> LegalLinkBadgeState.ACTIVE
        installmentId in closedInstallmentIds -> LegalLinkBadgeState.CLOSED_ONLY
        else -> LegalLinkBadgeState.NONE
    }

    fun stateForPayment(paymentId: Long): LegalLinkBadgeState = when {
        paymentId in activePaymentIds -> LegalLinkBadgeState.ACTIVE
        paymentId in closedPaymentIds -> LegalLinkBadgeState.CLOSED_ONLY
        else -> LegalLinkBadgeState.NONE
    }
}
