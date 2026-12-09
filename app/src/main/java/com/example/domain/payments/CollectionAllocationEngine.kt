package com.example.domain.payments

import com.example.data.local.PaymentMethod

enum class CollectionRejectionReason {
    NON_POSITIVE_AMOUNT,
    INSTALLMENT_CANCELLED,
    INSTALLMENT_PENDING_REVIEW,
    INSTALLMENT_ALREADY_PAID,
    DUPLICATE_TRANSACTION_KEY,
    OVERPAYMENT_NOT_ALLOWED,
    EXPLICIT_OVERPAYMENT_REQUIRES_APPROVAL_NOTE,
    INVALID_RECEIPT_NUMBER
}

data class CollectionRequest(
    val transactionKey: String,
    val receiptNumber: String,
    val amountHalalas: Long,
    val paymentMethod: PaymentMethod,
    val collectedAtMillis: Long,
    val recordedAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String = "",
    val notes: String = "",
    val overpaymentPolicy: OverpaymentHandlingPolicy = OverpaymentHandlingPolicy.REJECT,
    val explicitOverpaymentApproved: Boolean = false,
    val overpaymentApprovalNote: String = ""
)

sealed class CollectionOutcome {
    data class Success(
        val updatedInstallment: ScheduledInstallmentRecord,
        val createdTransaction: CollectionTransactionRecord,
        val previousRemainingHalalas: Long,
        val newRemainingHalalas: Long,
        val approvedOverpaymentDeltaHalalas: Long = 0L
    ) : CollectionOutcome()

    data class Rejected(
        val reason: CollectionRejectionReason,
        val messageAr: String,
        val messageEn: String
    ) : CollectionOutcome()
}

/**
 * Handles full, partial, and multi-part collections against a single [ScheduledInstallmentRecord].
 *
 * Guarantees:
 * - Each valid collection creates a standalone [CollectionTransactionRecord] with its own receipt number.
 * - Never auto-spills or reallocates excess amounts to other installments.
 * - Never duplicates an already recorded [CollectionRequest.transactionKey].
 * - Rejects silent overpayments strictly.
 */
object CollectionAllocationEngine {

    fun applyCollection(
        installment: ScheduledInstallmentRecord,
        existingTransactions: List<CollectionTransactionRecord>,
        request: CollectionRequest,
        today: RiyadhDate = RiyadhDate.today()
    ): CollectionOutcome {
        if (request.amountHalalas <= 0L) {
            return CollectionOutcome.Rejected(
                reason = CollectionRejectionReason.NON_POSITIVE_AMOUNT,
                messageAr = "يجب أن يكون مبلغ التحصيل أكبر من صفر.",
                messageEn = "Collection amount must be greater than zero."
            )
        }
        if (request.receiptNumber.isBlank()) {
            return CollectionOutcome.Rejected(
                reason = CollectionRejectionReason.INVALID_RECEIPT_NUMBER,
                messageAr = "رقم السند مطلوب لكل عملية تحصيل.",
                messageEn = "A receipt number is required for every collection transaction."
            )
        }
        if (installment.status == InstallmentStatus.CANCELLED) {
            return CollectionOutcome.Rejected(
                reason = CollectionRejectionReason.INSTALLMENT_CANCELLED,
                messageAr = "لا يمكن التحصيل على دفعة ملغاة.",
                messageEn = "Cannot collect payment against a cancelled installment."
            )
        }
        if (installment.approvalState == InstallmentApprovalState.PENDING_REVIEW) {
            return CollectionOutcome.Rejected(
                reason = CollectionRejectionReason.INSTALLMENT_PENDING_REVIEW,
                messageAr = "لا يمكن التحصيل على قسط بانتظار المراجعة والاعتماد. يرجى اعتماده أولاً.",
                messageEn = "Cannot collect payment against an unapproved (pending review) installment. Please confirm it first."
            )
        }
        if (existingTransactions.any { it.transactionKey == request.transactionKey }) {
            return CollectionOutcome.Rejected(
                reason = CollectionRejectionReason.DUPLICATE_TRANSACTION_KEY,
                messageAr = "عملية التحصيل هذه مسجلة مسبقاً.",
                messageEn = "This collection transaction has already been recorded."
            )
        }

        val currentCollected = existingTransactions
            .filter { it.installmentKey == installment.installmentKey }
            .sumOf { it.amountHalalas }
            .coerceAtLeast(installment.collectedHalalas)

        val remainingBefore = MoneyHalala.calculateRemainingHalalas(installment.expectedHalalas, currentCollected)
        if (remainingBefore == 0L || installment.status == InstallmentStatus.PAID) {
            return CollectionOutcome.Rejected(
                reason = CollectionRejectionReason.INSTALLMENT_ALREADY_PAID,
                messageAr = "هذه الدفعة مسددة بالكامل مسبقاً.",
                messageEn = "This installment is already fully paid."
            )
        }

        val overpaymentDelta = request.amountHalalas - remainingBefore
        var approvedOverpayment = false
        if (overpaymentDelta > 0L) {
            if (request.overpaymentPolicy == OverpaymentHandlingPolicy.REJECT || !request.explicitOverpaymentApproved) {
                return CollectionOutcome.Rejected(
                    reason = CollectionRejectionReason.OVERPAYMENT_NOT_ALLOWED,
                    messageAr = "المبلغ المدخل يتجاوز المتبقي من الدفعة (${MoneyHalala.toBigDecimalMajor(remainingBefore)}). لا يُسمح بالدفع الزائد دون إجراء موافقة صريح.",
                    messageEn = "Entered amount exceeds remaining installment balance (${MoneyHalala.toBigDecimalMajor(remainingBefore)}). Silent overpayment is blocked."
                )
            }
            if (request.overpaymentApprovalNote.isBlank()) {
                return CollectionOutcome.Rejected(
                    reason = CollectionRejectionReason.EXPLICIT_OVERPAYMENT_REQUIRES_APPROVAL_NOTE,
                    messageAr = "يلزم توضيح سبب اعتماد الدفع الزائد على هذه الدفعة.",
                    messageEn = "An explicit reason note is required when approving an overpayment adjustment."
                )
            }
            approvedOverpayment = true
        }

        val newCollectedTotal = currentCollected + request.amountHalalas
        val effectiveExpected = if (approvedOverpayment && newCollectedTotal > installment.expectedHalalas) {
            newCollectedTotal
        } else {
            installment.expectedHalalas
        }
        val provisional = installment.copy(
            expectedHalalas = effectiveExpected,
            collectedHalalas = newCollectedTotal
        )
        val updatedStatus = InstallmentStatusAutoUpdater.resolveStatus(provisional, today)
        val updatedInstallment = provisional.copy(status = updatedStatus)

        val txNotes = buildString {
            append(request.notes.trim())
            if (approvedOverpayment) {
                if (isNotEmpty()) append(" | ")
                append("Overpayment approved: ${request.overpaymentApprovalNote.trim()}")
            }
        }

        val transaction = CollectionTransactionRecord(
            transactionKey = request.transactionKey,
            installmentId = installment.installmentId,
            installmentKey = installment.installmentKey,
            tenantId = installment.tenantId,
            propertyId = installment.propertyId,
            unitId = installment.unitId,
            receiptNumber = request.receiptNumber.trim(),
            amountHalalas = request.amountHalalas,
            paymentMethod = request.paymentMethod,
            collectedAtMillis = request.collectedAtMillis,
            recordedAtMillis = request.recordedAtMillis,
            referenceNumber = request.referenceNumber.trim(),
            notes = txNotes,
            isApprovedOverpaymentAdjustment = approvedOverpayment
        )

        return CollectionOutcome.Success(
            updatedInstallment = updatedInstallment,
            createdTransaction = transaction,
            previousRemainingHalalas = remainingBefore,
            newRemainingHalalas = updatedInstallment.remainingHalalas,
            approvedOverpaymentDeltaHalalas = overpaymentDelta.coerceAtLeast(0L)
        )
    }
}
