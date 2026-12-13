package com.example.domain.payments

import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity

/**
 * Explicit machine-readable receipt provenance stored in [PaymentEntity.sourceSystem]
 * without modifying Room schema.
 *
 * Keeps legacy ambiguous [PaymentCategory.ADVANCE] rows isolated while giving new
 * [PaymentFormSheet] receipts deterministic accounting behavior.
 */
object ReceiptProvenance {
    const val SOURCE_DIRECT_RENT_RECEIPT = "DIRECT_RENT_RECEIPT"
    const val SOURCE_ADVANCE_RENT_CREDIT = "ADVANCE_RENT_CREDIT"
    const val SOURCE_DIRECT_ADDITIONAL_RECEIPT = "DIRECT_ADDITIONAL_RECEIPT"
    const val SOURCE_PAYMENT_FORM = "PAYMENT_FORM"

    private val EARNEST_OR_DEPOSIT_KEYWORDS = listOf(
        "عربون",
        "earnest"
    )

    private val EXPLICIT_NON_RENT_FEE_PHRASES = listOf(
        "عمولة سعي", "عمولة السعي", "عمولة وساطة", "عمولة الوساطة",
        "تأمين مسترد", "مبلغ تأمين", "تأمين عقد", "تأمين الوحدة", "تأمين العقار",
        "شرط جزائي", "إلغاء مبكر", "الغاء مبكر", "فسخ مبكر", "فسخ عقد",
        "رسوم إدارية", "رسوم ادارية", "رسوم العقد", "رسوم عقد",
        "رسوم خدمة", "رسوم خدمات", "رسوم صيانة", "رسوم نظافة",
        "رسوم مكتب", "رسوم حكومية", "رسوم كهرباء", "رسوم مياه",
        "security deposit", "refundable deposit", "damage deposit",
        "early cancellation", "termination fee", "cancellation fee",
        "admin fee", "administrative fee", "service fee",
        "maintenance fee", "cleaning fee", "utility fee", "other fee",
        "brokerage", "commission"
    )

    private val BOUNDED_EXPLICIT_FEE_AR_REGEX = Regex(
        """(?:^|[\s,،.+:/()\-])(?:و|ل|ب|ف)?(?:ال)?(?:سعي|وساطة|سمسرة|دلالة|عمولة|تأمين|تامين|رسوم)(?=$|[\s,،.+:/()\-])"""
    )

    private val BOUNDED_ENGLISH_FEE_REGEX = Regex(
        """\b(?:fees?|penalties|penalty)\b""",
        RegexOption.IGNORE_CASE
    )

    fun containsEarnestKeyword(notes: String): Boolean {
        if (notes.isBlank()) return false
        val lower = notes.lowercase()
        return EARNEST_OR_DEPOSIT_KEYWORDS.any { lower.contains(it) }
    }

    /**
     * Detects explicit earnest money, brokerage commission, security deposit, cancellation penalty,
     * or explicit administrative/service/other fee wording using bounded/phrase matching so vague or
     * unrelated words (e.g. "تسعير", "صيانة" without "رسوم") do not trigger false rejections.
     */
    fun containsExplicitNonRentFeeOrEarnest(notes: String): Boolean {
        val trimmed = notes.trim()
        if (trimmed.isBlank()) return false
        if (containsEarnestKeyword(trimmed)) return true
        if (PaymentBondClassifier.detectUnambiguousFeeCategoryFromNotes(trimmed) != null) return true
        val lower = trimmed.lowercase()
        if (EXPLICIT_NON_RENT_FEE_PHRASES.any { lower.contains(it) }) return true
        if (BOUNDED_EXPLICIT_FEE_AR_REGEX.containsMatchIn(lower)) return true
        if (BOUNDED_ENGLISH_FEE_REGEX.containsMatchIn(lower)) return true
        return false
    }

    fun isConfirmedContractAdvance(payment: PaymentEntity): Boolean {
        if (payment.categoryEnum != PaymentCategory.ADVANCE) return false
        if (payment.sourceSystem != SOURCE_ADVANCE_RENT_CREDIT) return false
        if (containsExplicitNonRentFeeOrEarnest(payment.notes)) return false
        return true
    }

    fun isExplicitAdditionalReceipt(payment: PaymentEntity): Boolean {
        return payment.sourceSystem == SOURCE_DIRECT_ADDITIONAL_RECEIPT
    }

    fun isDirectFormRentReceipt(payment: PaymentEntity): Boolean {
        return payment.categoryEnum == PaymentCategory.RENT &&
            payment.sourceSystem == SOURCE_DIRECT_RENT_RECEIPT
    }
}
