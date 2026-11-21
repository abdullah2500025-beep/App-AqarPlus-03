package com.example.utils

import com.example.data.local.DateFormatOption
import com.example.data.local.NumberFormatOption
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    @Volatile
    private var currentDateOption: DateFormatOption = DateFormatOption.YYYY_MM_DD

    @Volatile
    private var currentNumberOption: NumberFormatOption = NumberFormatOption.LATIN

    @Volatile
    private var currentLanguageCode: String = "ar"

    fun configure(
        dateFormatKey: String,
        numberFormatKey: String,
        languageCode: String
    ) {
        currentDateOption = DateFormatOption.fromKey(dateFormatKey)
        currentNumberOption = NumberFormatOption.fromKey(numberFormatKey)
        currentLanguageCode = languageCode
    }

    fun isRtl(): Boolean = currentLanguageCode != "en"

    fun languageCode(): String = currentLanguageCode

    fun numberFormatMode(): NumberFormatOption = currentNumberOption

    private fun buildNumberFormat(): DecimalFormat {
        val symbols = if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            DecimalFormatSymbols(Locale("ar", "EG")).apply {
                zeroDigit = '\u0660'
                groupingSeparator = '\u066C'
                decimalSeparator = '\u066B'
            }
        } else {
            DecimalFormatSymbols(Locale.US)
        }
        return DecimalFormat("#,##0.##", symbols)
    }

    fun formatAmount(amount: Double, currencySymbol: String): String {
        val cleanCurrency = currencySymbol.trim()
        return if (cleanCurrency.isEmpty()) formatNumber(amount) else "${formatNumber(amount)} $cleanCurrency"
    }

    fun formatNumber(amount: Double): String {
        val safeAmount = if (amount.isFinite()) amount else 0.0
        return buildNumberFormat().format(safeAmount)
    }

    fun formatPercent(percent: Double): String {
        val safeValue = if (percent.isFinite()) percent else 0.0
        val symbols = if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            DecimalFormatSymbols(Locale("ar", "EG")).apply {
                zeroDigit = '\u0660'
                groupingSeparator = '\u066C'
                decimalSeparator = '\u066B'
            }
        } else {
            DecimalFormatSymbols(Locale.US)
        }
        val formatted = DecimalFormat("#,##0.#", symbols).format(safeValue)
        return "$formatted%"
    }

    fun formatCount(count: Int): String {
        val raw = count.toString()
        return if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(raw)
        } else {
            raw
        }
    }

    fun formatDisplayDigits(input: String): String {
        return if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(input)
        } else {
            toLatinDigits(input)
        }
    }

    fun formatDate(millis: Long): String {
        val locale = if (currentDateOption == DateFormatOption.DD_MMM_YYYY) {
            Locale(if (currentLanguageCode == "en") "en" else "ar")
        } else {
            Locale.US
        }
        val formatted = SimpleDateFormat(currentDateOption.pattern, locale).format(Date(millis))
        return if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(formatted)
        } else {
            formatted
        }
    }

    fun formatDateTime(millis: Long): String {
        val locale = Locale(if (currentLanguageCode == "en") "en" else "ar")
        val timeFormatted = SimpleDateFormat("hh:mm a", locale).format(Date(millis))
        val timeDisplay = if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(timeFormatted)
        } else {
            timeFormatted
        }
        return "${formatDate(millis)} • $timeDisplay"
    }

    fun formatMonthYear(millis: Long): String {
        val locale = Locale(if (currentLanguageCode == "en") "en" else "ar")
        val formatted = SimpleDateFormat("MMMM yyyy", locale).format(Date(millis))
        return if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(formatted)
        } else {
            formatted
        }
    }

    fun formatFileTimestamp(millis: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(millis))
    }

    fun sanitizeFileName(raw: String, fallback: String = "AqarPlus_File"): String {
        val latinized = toLatinDigits(raw.trim())
        val cleaned = buildString(latinized.length) {
            for (ch in latinized) {
                when {
                    ch.code < 0x20 || ch in charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|') -> append('_')
                    ch.isWhitespace() -> append('_')
                    else -> append(ch)
                }
            }
        }
            .replace(Regex("_+"), "_")
            .trim('_', '.', ' ')
            .take(64)
        return cleaned.ifBlank { fallback }
    }

    fun daysRemaining(endMillis: Long): Long {
        val diff = endMillis - System.currentTimeMillis()
        return diff / 86_400_000L
    }

    fun toLatinDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch - '\u0660')).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch - '\u06F0')).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun toEasternDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(('\u0660'.code + (ch - '0')).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun monthNames(isEn: Boolean = !isRtl()): List<String> = if (isEn) {
        listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
    } else {
        listOf(
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
        )
    }

    fun weekdayHeaders(isEn: Boolean = !isRtl()): List<String> = if (isEn) {
        listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    } else {
        listOf("أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")
    }
}

