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
        return "${formatNumber(amount)} $currencySymbol"
    }

    fun formatNumber(amount: Double): String {
        return buildNumberFormat().format(amount)
    }

    fun formatCount(count: Int): String {
        val raw = count.toString()
        return if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(raw)
        } else {
            raw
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

    fun formatMonthYear(millis: Long): String {
        val locale = Locale(if (currentLanguageCode == "en") "en" else "ar")
        return SimpleDateFormat("MMMM yyyy", locale).format(Date(millis))
    }

    fun daysRemaining(endMillis: Long): Long {
        val diff = endMillis - System.currentTimeMillis()
        return diff / 86_400_000L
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
}
