package com.example.utils

import com.example.data.local.DateFormatOption
import com.example.data.local.NumberFormatOption
import com.example.domain.payments.RiyadhDate
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Formatters {
    @Volatile
    private var currentDateOption: DateFormatOption = DateFormatOption.YYYY_MM_DD

    @Volatile
    private var currentNumberOption: NumberFormatOption = NumberFormatOption.LATIN

    @Volatile
    private var currentLanguageCode: String = "ar"

    @Volatile
    private var configVersion: Int = 0

    private class ThreadFormatterCache(
        var version: Int = -1,
        var timeZoneId: String = "",
        var numberFormat: DecimalFormat? = null,
        var percentFormat: DecimalFormat? = null,
        var dateFormat: SimpleDateFormat? = null,
        var timeFormat: SimpleDateFormat? = null,
        var monthYearFormat: SimpleDateFormat? = null,
        var fileTimestampFormat: SimpleDateFormat? = null
    )

    private val threadCache = object : ThreadLocal<ThreadFormatterCache>() {
        override fun initialValue(): ThreadFormatterCache = ThreadFormatterCache()
    }

    private fun localCache(): ThreadFormatterCache {
        val cache = threadCache.get()!!
        val ver = configVersion
        val tzId = TimeZone.getDefault().id
        if (cache.version != ver || cache.timeZoneId != tzId) {
            cache.version = ver
            cache.timeZoneId = tzId
            cache.numberFormat = null
            cache.percentFormat = null
            cache.dateFormat = null
            cache.timeFormat = null
            cache.monthYearFormat = null
            cache.fileTimestampFormat = null
        }
        return cache
    }

    fun configure(
        dateFormatKey: String,
        numberFormatKey: String,
        languageCode: String
    ) {
        val nextDate = DateFormatOption.fromKey(dateFormatKey)
        val nextNum = NumberFormatOption.fromKey(numberFormatKey)
        if (currentDateOption != nextDate || currentNumberOption != nextNum || currentLanguageCode != languageCode) {
            currentDateOption = nextDate
            currentNumberOption = nextNum
            currentLanguageCode = languageCode
            configVersion++
        }
    }

    fun isRtl(): Boolean = currentLanguageCode != "en"

    fun languageCode(): String = currentLanguageCode

    fun numberFormatMode(): NumberFormatOption = currentNumberOption

    private fun buildSymbols(): DecimalFormatSymbols {
        return if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            DecimalFormatSymbols(Locale("ar", "EG")).apply {
                zeroDigit = '\u0660'
                groupingSeparator = '\u066C'
                decimalSeparator = '\u066B'
            }
        } else {
            DecimalFormatSymbols(Locale.US)
        }
    }

    private fun getNumberFormat(): DecimalFormat {
        val cache = localCache()
        return cache.numberFormat ?: DecimalFormat("#,##0.##", buildSymbols()).also {
            cache.numberFormat = it
        }
    }

    private fun getPercentFormat(): DecimalFormat {
        val cache = localCache()
        return cache.percentFormat ?: DecimalFormat("#,##0.#", buildSymbols()).also {
            cache.percentFormat = it
        }
    }

    fun formatAmount(amount: Double, currencySymbol: String): String {
        val cleanCurrency = currencySymbol.trim()
        return if (cleanCurrency.isEmpty()) formatNumber(amount) else "${formatNumber(amount)} $cleanCurrency"
    }

    fun formatNumber(amount: Double): String {
        val safeAmount = if (amount.isFinite()) amount else 0.0
        return getNumberFormat().format(safeAmount)
    }

    fun formatPercent(percent: Double): String {
        val safeValue = if (percent.isFinite()) percent else 0.0
        val formatted = getPercentFormat().format(safeValue)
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

    fun formatFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "${formatCount(safe.toInt())} B"
            safe < 1024L * 1024L -> "${formatNumber(safe / 1024.0)} KB"
            safe < 1024L * 1024L * 1024L -> "${formatNumber(safe / (1024.0 * 1024.0))} MB"
            else -> "${formatNumber(safe / (1024.0 * 1024.0 * 1024.0))} GB"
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
        val cache = localCache()
        val sdf = cache.dateFormat ?: run {
            val locale = if (currentDateOption == DateFormatOption.DD_MMM_YYYY) {
                Locale(if (currentLanguageCode == "en") "en" else "ar")
            } else {
                Locale.US
            }
            SimpleDateFormat(currentDateOption.pattern, locale).apply {
                timeZone = TimeZone.getDefault()
            }.also { cache.dateFormat = it }
        }
        val formatted = sdf.format(Date(millis))
        return if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(formatted)
        } else {
            formatted
        }
    }

    fun formatDateTime(millis: Long): String {
        val cache = localCache()
        val sdf = cache.timeFormat ?: run {
            val locale = Locale(if (currentLanguageCode == "en") "en" else "ar")
            SimpleDateFormat("hh:mm a", locale).apply {
                timeZone = TimeZone.getDefault()
            }.also { cache.timeFormat = it }
        }
        val timeFormatted = sdf.format(Date(millis))
        val timeDisplay = if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(timeFormatted)
        } else {
            timeFormatted
        }
        return "${formatDate(millis)} • $timeDisplay"
    }

    fun formatMonthYear(millis: Long): String {
        val cache = localCache()
        val sdf = cache.monthYearFormat ?: run {
            val locale = Locale(if (currentLanguageCode == "en") "en" else "ar")
            SimpleDateFormat("MMMM yyyy", locale).apply {
                timeZone = TimeZone.getDefault()
            }.also { cache.monthYearFormat = it }
        }
        val formatted = sdf.format(Date(millis))
        return if (currentNumberOption == NumberFormatOption.ARABIC_EASTERN) {
            toEasternDigits(formatted)
        } else {
            formatted
        }
    }

    fun formatFileTimestamp(millis: Long = System.currentTimeMillis()): String {
        val cache = localCache()
        val sdf = cache.fileTimestampFormat ?: SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }.also {
            cache.fileTimestampFormat = it
        }
        return sdf.format(Date(millis))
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
        return RiyadhDate.daysRemainingFrom(endMillis).toLong()
    }

    fun daysRemaining(endMillis: Long, nowMillis: Long): Long {
        return RiyadhDate.daysRemainingFrom(endMillis, nowMillis).toLong()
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

