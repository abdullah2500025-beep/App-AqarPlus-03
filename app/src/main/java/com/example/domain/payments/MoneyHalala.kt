package com.example.domain.payments

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Exact integer-halala financial arithmetic backed by [BigDecimal].
 *
 * All core monetary calculations in AqarPlus use exact minor units ([Long] halalas,
 * where 100 halalas = 1.00 major currency unit) or [BigDecimal] to eliminate floating-point drift.
 */
object MoneyHalala {

    const val HALALAS_PER_UNIT: Long = 100L
    private val HUNDRED = BigDecimal(HALALAS_PER_UNIT)

    fun toHalalas(amount: BigDecimal): Long {
        return amount
            .multiply(HUNDRED)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun toHalalas(legacyMajorAmount: Double): Long {
        require(legacyMajorAmount.isFinite()) { "Amount must be finite, was $legacyMajorAmount" }
        return toHalalas(BigDecimal.valueOf(legacyMajorAmount))
    }

    fun toBigDecimalMajor(halalas: Long): BigDecimal {
        return BigDecimal.valueOf(halalas, 2)
    }

    /**
     * Converts minor units to Double ONLY for legacy Room / UI display adapters.
     * Core domain math must never use Double.
     */
    fun toDisplayDouble(halalas: Long): Double {
        return toBigDecimalMajor(halalas).toDouble()
    }

    /**
     * Parses user-entered major currency text (supporting Arabic-Indic/Persian digits and Arabic
     * decimal separators) cleanly into exact halalas, or returns null if invalid.
     */
    fun parseMajorInputToHalalas(rawInput: String): Long? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val normalized = buildString(trimmed.length) {
            for (ch in trimmed) {
                when (ch) {
                    in '\u0660'..'\u0669' -> append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                    in '\u06F0'..'\u06F9' -> append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                    '\u066B' -> append('.') // Arabic decimal separator
                    '\u066C', ',', ' ', '\u00A0' -> Unit // Grouping separators ignored
                    else -> append(ch)
                }
            }
        }
        val decimal = normalized.toBigDecimalOrNull() ?: return null
        return runCatching { toHalalas(decimal) }.getOrNull()
    }

    /**
     * Distributes [totalHalalas] across [installmentCount] installments using exact integer
     * division, placing any remainder halalas cleanly on the final installment so the exact
     * sum of all installments strictly equals [totalHalalas].
     */
    fun allocateTotalEvenly(totalHalalas: Long, installmentCount: Int): List<Long> {
        require(totalHalalas >= 0L) { "totalHalalas must be non-negative: $totalHalalas" }
        require(installmentCount > 0) { "installmentCount must be positive: $installmentCount" }
        if (installmentCount == 1) return listOf(totalHalalas)
        val base = totalHalalas / installmentCount
        val remainder = totalHalalas % installmentCount
        return List(installmentCount) { index ->
            if (index == installmentCount - 1) base + remainder else base
        }
    }

    /**
     * Computes a pro-rated installment amount in halalas using [BigDecimal] HALF_UP rounding.
     */
    fun allocateProRata(
        periodAmountHalalas: Long,
        coveredDays: Int,
        totalPeriodDays: Int
    ): Long {
        require(periodAmountHalalas >= 0L) { "periodAmountHalalas must be non-negative" }
        require(coveredDays >= 0) { "coveredDays must be non-negative" }
        require(totalPeriodDays > 0) { "totalPeriodDays must be positive" }
        if (coveredDays == 0 || periodAmountHalalas == 0L) return 0L
        if (coveredDays >= totalPeriodDays) return periodAmountHalalas
        return BigDecimal.valueOf(periodAmountHalalas)
            .multiply(BigDecimal.valueOf(coveredDays.toLong()))
            .divide(BigDecimal.valueOf(totalPeriodDays.toLong()), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun calculateRemainingHalalas(expectedHalalas: Long, collectedHalalas: Long): Long {
        return (expectedHalalas - collectedHalalas).coerceAtLeast(0L)
    }

    fun percentageCollected(collectedHalalas: Long, expectedHalalas: Long): BigDecimal {
        if (expectedHalalas <= 0L) return BigDecimal.ZERO
        return BigDecimal.valueOf(collectedHalalas)
            .multiply(HUNDRED)
            .divide(BigDecimal.valueOf(expectedHalalas), 2, RoundingMode.HALF_UP)
            .coerceIn(BigDecimal.ZERO, HUNDRED)
    }
}
