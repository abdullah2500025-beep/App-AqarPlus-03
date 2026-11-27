package com.example.domain.receipts

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object AmountInWordsConverter {

    private data class CurrencyNames(
        val arSingular: String,
        val arDual: String,
        val arPlural: String,
        val arAccusative: String,
        val arSubSingular: String,
        val arSubDual: String,
        val arSubPlural: String,
        val arSubAccusative: String,
        val enSingular: String,
        val enPlural: String,
        val enSubSingular: String,
        val enSubPlural: String,
        val subDivisor: Int = 100
    )

    private val currencyMap = mapOf(
        "SAR" to CurrencyNames(
            arSingular = "ريال سعودي", arDual = "ريالان سعوديان", arPlural = "ريالات سعودية", arAccusative = "ريالاً سعودياً",
            arSubSingular = "هللة", arSubDual = "هللتان", arSubPlural = "هللات", arSubAccusative = "هللة",
            enSingular = "Saudi Riyal", enPlural = "Saudi Riyals",
            enSubSingular = "Halala", enSubPlural = "Halalas"
        ),
        "AED" to CurrencyNames(
            arSingular = "درهم إماراتي", arDual = "درهمان إماراتيان", arPlural = "دراهم إماراتية", arAccusative = "درهماً إماراتياً",
            arSubSingular = "فلس", arSubDual = "فلسان", arSubPlural = "فلوس", arSubAccusative = "فلساً",
            enSingular = "UAE Dirham", enPlural = "UAE Dirhams",
            enSubSingular = "Fils", enSubPlural = "Fils"
        ),
        "KWD" to CurrencyNames(
            arSingular = "دينار كويتي", arDual = "ديناران كويتيان", arPlural = "دنانير كويتية", arAccusative = "ديناراً كويتياً",
            arSubSingular = "فلس", arSubDual = "فلسان", arSubPlural = "فلوس", arSubAccusative = "فلساً",
            enSingular = "Kuwaiti Dinar", enPlural = "Kuwaiti Dinars",
            enSubSingular = "Fils", enSubPlural = "Fils",
            subDivisor = 1000
        ),
        "QAR" to CurrencyNames(
            arSingular = "ريال قطري", arDual = "ريالان قطريان", arPlural = "ريالات قطرية", arAccusative = "ريالاً قطرياً",
            arSubSingular = "درهم", arSubDual = "درهمان", arSubPlural = "دراهم", arSubAccusative = "درهماً",
            enSingular = "Qatari Riyal", enPlural = "Qatari Riyals",
            enSubSingular = "Dirham", enSubPlural = "Dirhams"
        ),
        "BHD" to CurrencyNames(
            arSingular = "دينار بحريني", arDual = "ديناران بحرينيان", arPlural = "دنانير بحرينية", arAccusative = "ديناراً بحرينياً",
            arSubSingular = "فلس", arSubDual = "فلسان", arSubPlural = "فلوس", arSubAccusative = "فلساً",
            enSingular = "Bahraini Dinar", enPlural = "Bahraini Dinars",
            enSubSingular = "Fils", enSubPlural = "Fils",
            subDivisor = 1000
        ),
        "OMR" to CurrencyNames(
            arSingular = "ريال عماني", arDual = "ريالان عمانيان", arPlural = "ريالات عمانية", arAccusative = "ريالاً عمانياً",
            arSubSingular = "بيسة", arSubDual = "بيستان", arSubPlural = "بيسات", arSubAccusative = "بيسة",
            enSingular = "Omani Rial", enPlural = "Omani Rials",
            enSubSingular = "Baisa", enSubPlural = "Baisas",
            subDivisor = 1000
        ),
        "EGP" to CurrencyNames(
            arSingular = "جنيه مصري", arDual = "جنيهان مصريان", arPlural = "جنيهات مصرية", arAccusative = "جنيهاً مصرياً",
            arSubSingular = "قرش", arSubDual = "قرشان", arSubPlural = "قروش", arSubAccusative = "قرشاً",
            enSingular = "Egyptian Pound", enPlural = "Egyptian Pounds",
            enSubSingular = "Piastre", enSubPlural = "Piastres"
        ),
        "JOD" to CurrencyNames(
            arSingular = "دينار أردني", arDual = "ديناران أردنيان", arPlural = "دنانير أردنية", arAccusative = "ديناراً أردنياً",
            arSubSingular = "قرش", arSubDual = "قرشان", arSubPlural = "قروش", arSubAccusative = "قرشاً",
            enSingular = "Jordanian Dinar", enPlural = "Jordanian Dinars",
            enSubSingular = "Piastre", enSubPlural = "Piastres"
        ),
        "USD" to CurrencyNames(
            arSingular = "دولار أمريكي", arDual = "دولاران أمريكيان", arPlural = "دولارات أمريكية", arAccusative = "دولاراً أمريكياً",
            arSubSingular = "سنت", arSubDual = "سنتان", arSubPlural = "سنتات", arSubAccusative = "سنتاً",
            enSingular = "US Dollar", enPlural = "US Dollars",
            enSubSingular = "Cent", enSubPlural = "Cents"
        ),
        "EUR" to CurrencyNames(
            arSingular = "يورو", arDual = "يورو", arPlural = "يورو", arAccusative = "يورو",
            arSubSingular = "سنت", arSubDual = "سنتان", arSubPlural = "سنتات", arSubAccusative = "سنتاً",
            enSingular = "Euro", enPlural = "Euros",
            enSubSingular = "Cent", enSubPlural = "Cents"
        )
    )

    private fun resolveCurrency(currencyCode: String, currencySymbol: String): CurrencyNames {
        currencyMap[currencyCode.uppercase()]?.let { return it }
        return when {
            currencySymbol.contains("د.إ") -> currencyMap.getValue("AED")
            currencySymbol.contains("د.ك") -> currencyMap.getValue("KWD")
            currencySymbol.contains("ر.ق") -> currencyMap.getValue("QAR")
            currencySymbol.contains("ج.م") -> currencyMap.getValue("EGP")
            currencySymbol.contains("$") -> currencyMap.getValue("USD")
            currencySymbol.contains("€") -> currencyMap.getValue("EUR")
            else -> currencyMap.getValue("SAR")
        }
    }

    fun toArabicWords(
        amount: Double,
        currencyCode: String = "SAR",
        currencySymbol: String = "ر.س"
    ): String {
        if (!amount.isFinite()) return "صفر"
        val cur = resolveCurrency(currencyCode, currencySymbol)
        val scale = if (cur.subDivisor == 1000) 3 else 2
        val bd = BigDecimal.valueOf(abs(amount)).setScale(scale, RoundingMode.HALF_UP)
        val integerPart = bd.toLong()
        val fractionPart = bd.remainder(BigDecimal.ONE)
            .movePointRight(scale)
            .toInt()
            .coerceIn(0, cur.subDivisor - 1)

        if (integerPart == 0L && fractionPart == 0) {
            return "صفر ${cur.arSingular} لا غير"
        }

        val parts = mutableListOf<String>()
        if (integerPart > 0L) {
            val words = arabicInteger(integerPart, feminine = false)
            val unitLabel = arabicCurrencyUnit(
                value = integerPart,
                singular = cur.arSingular,
                dual = cur.arDual,
                plural = cur.arPlural,
                accusative = cur.arAccusative
            )
            parts += if (integerPart == 1L || integerPart == 2L) unitLabel else "$words $unitLabel"
        }
        if (fractionPart > 0) {
            val subFeminine = cur.arSubSingular == "هللة" || cur.arSubSingular == "بيسة"
            val subWords = arabicInteger(fractionPart.toLong(), feminine = subFeminine)
            val subLabel = arabicCurrencyUnit(
                value = fractionPart.toLong(),
                singular = cur.arSubSingular,
                dual = cur.arSubDual,
                plural = cur.arSubPlural,
                accusative = cur.arSubAccusative
            )
            parts += if (fractionPart == 1 || fractionPart == 2) subLabel else "$subWords $subLabel"
        }

        val prefix = if (amount < 0.0) "سالب " else ""
        return prefix + parts.joinToString(" و") + " فقط لا غير"
    }

    fun toEnglishWords(
        amount: Double,
        currencyCode: String = "SAR",
        currencySymbol: String = "SAR"
    ): String {
        if (!amount.isFinite()) return "Zero Only"
        val cur = resolveCurrency(currencyCode, currencySymbol)
        val scale = if (cur.subDivisor == 1000) 3 else 2
        val bd = BigDecimal.valueOf(abs(amount)).setScale(scale, RoundingMode.HALF_UP)
        val integerPart = bd.toLong()
        val fractionPart = bd.remainder(BigDecimal.ONE)
            .movePointRight(scale)
            .toInt()
            .coerceIn(0, cur.subDivisor - 1)

        if (integerPart == 0L && fractionPart == 0) {
            return "Zero ${cur.enPlural} Only"
        }

        val parts = mutableListOf<String>()
        if (integerPart > 0L) {
            val unitLabel = if (integerPart == 1L) cur.enSingular else cur.enPlural
            parts += "${englishInteger(integerPart)} $unitLabel"
        }
        if (fractionPart > 0) {
            val subLabel = if (fractionPart == 1) cur.enSubSingular else cur.enSubPlural
            parts += "${englishInteger(fractionPart.toLong())} $subLabel"
        }

        val prefix = if (amount < 0.0) "Minus " else ""
        return prefix + parts.joinToString(" and ") + " Only"
    }

    private fun arabicCurrencyUnit(
        value: Long,
        singular: String,
        dual: String,
        plural: String,
        accusative: String
    ): String {
        val mod100 = (value % 100L).toInt()
        return when {
            value == 1L -> singular
            value == 2L -> dual
            mod100 in 3..10 -> plural
            mod100 in 11..99 -> accusative
            else -> singular
        }
    }

    private fun arabicInteger(number: Long, feminine: Boolean): String {
        if (number == 0L) return "صفر"
        if (number >= 1_000_000_000_000L) return number.toString()

        val groups = listOf(
            1_000_000_000L to listOf("مليار", "ملياران", "مليارات", "ملياراً"),
            1_000_000L to listOf("مليون", "مليونان", "ملايين", "مليوناً"),
            1_000L to listOf("ألف", "ألفان", "آلاف", "ألفاً")
        )

        var rem = number
        val segments = mutableListOf<String>()

        for ((divisor, forms) in groups) {
            if (rem >= divisor) {
                val count = rem / divisor
                rem %= divisor
                val segment = when {
                    count == 1L -> forms[0]
                    count == 2L -> forms[1]
                    count % 100L in 3..10 && count < 11L -> "${arabicUnder1000(count.toInt(), feminine = false)} ${forms[2]}"
                    count % 100L in 11..99 -> "${arabicUnder1000(count.toInt(), feminine = false)} ${forms[3]}"
                    else -> "${arabicUnder1000(count.toInt(), feminine = false)} ${forms[0]}"
                }
                segments += segment
            }
        }

        if (rem > 0L) {
            segments += arabicUnder1000(rem.toInt(), feminine = feminine)
        }

        return segments.joinToString(" و")
    }

    private fun arabicUnder1000(n: Int, feminine: Boolean): String {
        val onesMasc = arrayOf("", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة")
        val onesFem = arrayOf("", "واحدة", "اثنتان", "ثلاث", "أربع", "خمس", "ست", "سبع", "ثمان", "تسع")
        val teensMasc = arrayOf("عشرة", "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر")
        val teensFem = arrayOf("عشر", "إحدى عشرة", "اثنتا عشرة", "ثلاث عشرة", "أربع عشرة", "خمس عشرة", "ست عشرة", "سبع عشرة", "ثماني عشرة", "تسع عشرة")
        val tens = arrayOf("", "", "عشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون")
        val hundreds = arrayOf("", "مائة", "مائتان", "ثلاثمائة", "أربعمائة", "خمسمائة", "ستمائة", "سبعمائة", "ثمانمائة", "تسعمائة")

        val parts = mutableListOf<String>()
        val h = n / 100
        val rem = n % 100
        if (h > 0) parts += hundreds[h]

        val ones = if (feminine) onesFem else onesMasc
        val teens = if (feminine) teensFem else teensMasc

        when {
            rem == 0 -> Unit
            rem < 10 -> parts += ones[rem]
            rem in 10..19 -> parts += teens[rem - 10]
            else -> {
                val u = rem % 10
                val t = rem / 10
                if (u > 0) {
                    parts += "${ones[u]} و${tens[t]}"
                } else {
                    parts += tens[t]
                }
            }
        }
        return parts.joinToString(" و")
    }

    private fun englishInteger(number: Long): String {
        if (number == 0L) return "Zero"
        val scales = listOf(
            1_000_000_000L to "Billion",
            1_000_000L to "Million",
            1_000L to "Thousand"
        )
        var rem = number
        val parts = mutableListOf<String>()
        for ((div, label) in scales) {
            if (rem >= div) {
                val count = (rem / div).toInt()
                rem %= div
                parts += "${englishUnder1000(count)} $label"
            }
        }
        if (rem > 0L) {
            parts += englishUnder1000(rem.toInt())
        }
        return parts.joinToString(" ")
    }

    private fun englishUnder1000(n: Int): String {
        val ones = arrayOf(
            "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
            "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
            "Seventeen", "Eighteen", "Nineteen"
        )
        val tens = arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")

        val parts = mutableListOf<String>()
        val h = n / 100
        val rem = n % 100
        if (h > 0) {
            parts += "${ones[h]} Hundred"
        }
        when {
            rem == 0 -> Unit
            rem < 20 -> parts += ones[rem]
            else -> {
                val t = rem / 10
                val u = rem % 10
                parts += if (u > 0) "${tens[t]}-${ones[u]}" else tens[t]
            }
        }
        return parts.joinToString(" ")
    }
}
