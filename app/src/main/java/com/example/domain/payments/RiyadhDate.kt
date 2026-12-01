package com.example.domain.payments

import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * Proleptic Gregorian civil local calendar date (`LocalDate` equivalent) using the device's
 * current default [TimeZone] (`TimeZone.getDefault()`).
 *
 * Architectural distinction:
 * - Civil dates ([RiyadhDate] / [AppLocalDate], `dueDateIso`) represent calendar dates
 *   (`yyyy-MM-dd`) evaluated in the device's active local timezone.
 * - Epoch timestamps (`nowMillis`, `paidDateMillis`, `createdAt`, `deliveredAtMillis`) represent
 *   actual instants (`Instant`).
 *
 * Compatible with Android minSdk 24 without requiring core-library desugaring and immune to
 * Hijri/non-Gregorian locale calendars while staying unified with device report & date filters.
 */
typealias AppLocalDate = RiyadhDate

data class RiyadhDate(
    val year: Int,
    val month: Int,
    val dayOfMonth: Int
) : Comparable<RiyadhDate> {

    init {
        require(month in 1..12) { "Invalid month: $month" }
        val maxDay = daysInMonth(year, month)
        require(dayOfMonth in 1..maxDay) {
            "Invalid dayOfMonth $dayOfMonth for $year-$month (max $maxDay)"
        }
    }

    override fun compareTo(other: RiyadhDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return dayOfMonth.compareTo(other.dayOfMonth)
    }

    /**
     * Advances by [monthsToAdd] months while preserving the contract [anchorDayOfMonth].
     * Example: anchor 31 starting 2024-01-31 -> +1m = 2024-02-29 -> +2m = 2024-03-31 -> +3m = 2024-04-30.
     */
    fun addMonthsPreservingAnchor(
        monthsToAdd: Int,
        anchorDayOfMonth: Int = dayOfMonth
    ): RiyadhDate {
        require(anchorDayOfMonth in 1..31) { "Invalid anchorDayOfMonth: $anchorDayOfMonth" }
        val zeroBasedMonth = (year * 12L) + (month - 1L) + monthsToAdd.toLong()
        val targetYear = Math.floorDiv(zeroBasedMonth, 12L).toInt()
        val targetMonth = Math.floorMod(zeroBasedMonth, 12L).toInt() + 1
        val clampedDay = anchorDayOfMonth.coerceAtMost(daysInMonth(targetYear, targetMonth))
        return RiyadhDate(targetYear, targetMonth, clampedDay)
    }

    fun plusDays(days: Int): RiyadhDate {
        return fromEpochDay(toEpochDay() + days.toLong())
    }

    fun minusDays(days: Int): RiyadhDate {
        return fromEpochDay(toEpochDay() - days.toLong())
    }

    fun daysUntil(other: RiyadhDate): Int {
        return (other.toEpochDay() - toEpochDay()).toInt()
    }

    fun toStartOfDayMillis(): Long = createCalendar(year, month, dayOfMonth, 0, 0, 0, 0).timeInMillis

    fun toNoonMillis(): Long = createCalendar(year, month, dayOfMonth, 12, 0, 0, 0).timeInMillis

    fun toEndOfDayMillis(): Long = createCalendar(year, month, dayOfMonth, 23, 59, 59, 999).timeInMillis

    fun toAtHourMillis(hourOfDay: Int, minute: Int = 0): Long = createCalendar(
        year = year,
        month = month,
        day = dayOfMonth,
        hour = hourOfDay.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        second = 0,
        millis = 0
    ).timeInMillis

    /**
     * Howard Hinnant's exact civil-to-days algorithm (days since 1970-01-01).
     */
    fun toEpochDay(): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val mAdjusted = month + if (month > 2) -3 else 9
        val doy = (153L * mAdjusted + 2L) / 5L + dayOfMonth - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    fun toIsoDate(): String {
        val yStr = year.toString().padStart(4, '0')
        val mStr = month.toString().padStart(2, '0')
        val dStr = dayOfMonth.toString().padStart(2, '0')
        return "$yStr-$mStr-$dStr"
    }

    companion object {
        val RIYADH_ZONE_ID: String
            get() = TimeZone.getDefault().id
        val RIYADH_TIME_ZONE: TimeZone
            get() = TimeZone.getDefault()

        fun deviceTimeZone(): TimeZone = TimeZone.getDefault()

        fun isLeapYear(year: Int): Boolean {
            return (year % 4 == 0) && (year % 100 != 0 || year % 400 == 0)
        }

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> error("Invalid month: $month")
        }

        fun today(nowMillis: Long = System.currentTimeMillis()): RiyadhDate {
            return fromEpochMillis(nowMillis)
        }

        fun fromEpochMillis(epochMillis: Long): RiyadhDate {
            val cal = GregorianCalendar(TimeZone.getDefault(), Locale.US).apply {
                timeInMillis = epochMillis
            }
            return RiyadhDate(
                year = cal.get(GregorianCalendar.YEAR),
                month = cal.get(GregorianCalendar.MONTH) + 1,
                dayOfMonth = cal.get(GregorianCalendar.DAY_OF_MONTH)
            )
        }

        fun parseIsoDate(isoDate: String): RiyadhDate? {
            val trimmed = isoDate.trim()
            if (trimmed.length < 10) return null
            val datePart = trimmed.substring(0, 10)
            val parts = datePart.split('-')
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            return runCatching { RiyadhDate(y, m, d) }.getOrNull()
        }

        fun startOfDayMillis(epochMillis: Long = System.currentTimeMillis()): Long {
            return fromEpochMillis(epochMillis).toStartOfDayMillis()
        }

        fun endOfDayMillis(epochMillis: Long = System.currentTimeMillis()): Long {
            return fromEpochMillis(epochMillis).toEndOfDayMillis()
        }

        fun nextMidnightMillis(nowMillis: Long = System.currentTimeMillis()): Long {
            return fromEpochMillis(nowMillis).plusDays(1).toStartOfDayMillis()
        }

        fun atHourOfDayMillis(
            epochMillis: Long,
            hourOfDay: Int,
            minute: Int = 0
        ): Long {
            return fromEpochMillis(epochMillis).toAtHourMillis(hourOfDay, minute)
        }

        fun daysBetween(startMillis: Long, endMillis: Long): Int {
            return fromEpochMillis(startMillis).daysUntil(fromEpochMillis(endMillis))
        }

        fun daysRemainingFrom(
            endMillis: Long,
            nowMillis: Long = System.currentTimeMillis()
        ): Int {
            return fromEpochMillis(nowMillis).daysUntil(fromEpochMillis(endMillis))
        }

        fun isSameLocalDay(firstMillis: Long, secondMillis: Long): Boolean {
            return fromEpochMillis(firstMillis) == fromEpochMillis(secondMillis)
        }

        fun isMidnightLocalTime(epochMillis: Long): Boolean {
            val cal = GregorianCalendar(TimeZone.getDefault(), Locale.US).apply {
                timeInMillis = epochMillis
            }
            return cal.get(GregorianCalendar.HOUR_OF_DAY) == 0 &&
                cal.get(GregorianCalendar.MINUTE) == 0 &&
                cal.get(GregorianCalendar.SECOND) == 0
        }

        fun fromEpochDay(epochDay: Long): RiyadhDate {
            val z = epochDay + 719468L
            val era = (if (z >= 0) z else z - 146096L) / 146097L
            val doe = z - era * 146097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            val y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + if (mp < 10L) 3L else -9L
            val finalYear = y + if (m <= 2L) 1L else 0L
            return RiyadhDate(finalYear.toInt(), m.toInt(), d.toInt())
        }

        private fun createCalendar(
            year: Int,
            month: Int,
            day: Int,
            hour: Int,
            minute: Int,
            second: Int,
            millis: Int
        ): GregorianCalendar {
            return GregorianCalendar(TimeZone.getDefault(), Locale.US).apply {
                clear()
                set(year, month - 1, day, hour, minute, second)
                set(GregorianCalendar.MILLISECOND, millis)
            }
        }
    }
}
