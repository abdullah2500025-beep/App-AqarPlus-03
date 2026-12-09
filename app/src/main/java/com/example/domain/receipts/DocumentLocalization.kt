package com.example.domain.receipts

import com.example.data.local.CompanySettings
import com.example.data.local.DateFormatOption
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseStatus
import com.example.data.local.NumberFormatOption
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyType
import com.example.data.local.UnitStatus
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DocumentLanguage(val key: String) {
    ARABIC("AR"),
    ENGLISH("EN"),
    BILINGUAL("BILINGUAL");

    val isArabicPrimary: Boolean
        get() = this != ENGLISH

    val isRtl: Boolean
        get() = this != ENGLISH

    companion object {
        fun fromSetting(docLanguageKey: String, uiLanguageCode: String): DocumentLanguage {
            return when (docLanguageKey.uppercase()) {
                "AR", "ARABIC" -> ARABIC
                "EN", "ENGLISH" -> ENGLISH
                "BILINGUAL", "AR_EN", "BOTH" -> BILINGUAL
                else -> if (uiLanguageCode.equals("en", ignoreCase = true)) ENGLISH else ARABIC
            }
        }

        fun fromRawKey(raw: String): DocumentLanguage? = when (raw.uppercase()) {
            "AR", "ARABIC" -> ARABIC
            "EN", "ENGLISH" -> ENGLISH
            "BILINGUAL", "AR_EN", "BOTH" -> BILINGUAL
            else -> null
        }
    }
}

enum class ReceiptTemplateType(
    val key: String,
    val legacyAlias: String,
    val arTitle: String,
    val enTitle: String,
    val arSubtitle: String,
    val enSubtitle: String
) {
    EXECUTIVE_PROFESSIONAL(
        key = "EXECUTIVE_PROFESSIONAL",
        legacyAlias = "EXECUTIVE_BORDERED",
        arTitle = "التنفيذي الفاخر",
        enTitle = "Executive Professional",
        arSubtitle = "إطار رسمي مزدوج مع جدول مالي وتوقيع وختم التحقق",
        enSubtitle = "Formal double-framed voucher with structured ledger & signature seal"
    ),
    MODERN_FINANCIAL(
        key = "MODERN_FINANCIAL",
        legacyAlias = "CLASSIC_EMERALD",
        arTitle = "المالي الحديث",
        enTitle = "Modern Financial",
        arSubtitle = "رأس بارز للمبلغ وشريط ملخصات وشبكة بيانات عصرية",
        enSubtitle = "Contemporary hero amount header, summary strip & modular detail grid"
    ),
    MOBILE_VERTICAL(
        key = "MOBILE_VERTICAL",
        legacyAlias = "MODERN_MINIMAL",
        arTitle = "العمودي للجوال",
        enTitle = "Mobile Vertical",
        arSubtitle = "تصميم طولي مركز ومريح للقراءة والمشاركة عبر واتساب",
        enSubtitle = "Centered vertical ticket layout optimized for mobile & WhatsApp sharing"
    );

    fun title(lang: String): String = if (lang == "en") enTitle else arTitle
    fun subtitle(lang: String): String = if (lang == "en") enSubtitle else arSubtitle

    companion object {
        fun resolve(raw: String?): ReceiptTemplateType {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.key == clean || it.legacyAlias == clean } ?: MODERN_FINANCIAL
        }
    }
}

enum class ReceiptExportQuality(
    val key: String,
    val arLabel: String,
    val enLabel: String,
    val imageWidthPx: Int,
    val jpegQuality: Int,
    val pdfScale: Float
) {
    STANDARD("STANDARD", "قياسية (سريعة)", "Standard (Fast)", 1240, 86, 1.0f),
    HIGH("HIGH", "عالية (موصى بها)", "High (Recommended)", 1680, 95, 1.35f),
    ULTRA("ULTRA", "فائقة الدقة (طباعة)", "Ultra HD (Print)", 2240, 100, 1.75f);

    fun label(lang: String): String = if (lang == "en") enLabel else arLabel

    companion object {
        fun resolve(raw: String?): ReceiptExportQuality =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: HIGH
    }
}

enum class ReceiptSectionBlock(
    val key: String,
    val arLabel: String,
    val enLabel: String
) {
    HEADER_BRANDING("HEADER_BRANDING", "ترويسة الشركة والشعار", "Company Header & Logo"),
    AMOUNT_HIGHLIGHT("AMOUNT_HIGHLIGHT", "المبلغ والتفقيط والحالة", "Amount, Words & Status"),
    PARTIES_AND_PROPERTY("PARTIES_AND_PROPERTY", "بيانات المستأجر والعقار", "Tenant & Property Details"),
    PAYMENT_BREAKDOWN("PAYMENT_BREAKDOWN", "تفاصيل الدفعة والضريبة", "Payment & Tax Breakdown"),
    INSTALLMENT_AND_BALANCE("INSTALLMENT_AND_BALANCE", "رقم الدفعة والرصيد المتبقي", "Payment # & Balance"),
    NOTES_AND_FOOTER("NOTES_AND_FOOTER", "الملاحظات والتذييل", "Notes & Footer"),
    QR_AND_SIGNATURES("QR_AND_SIGNATURES", "رمز QR والتوقيع والختم", "QR Verification & Signatures");

    fun label(lang: String): String = if (lang == "en") enLabel else arLabel

    companion object {
        val DEFAULT_ORDER: List<ReceiptSectionBlock> = entries.toList()
        val DEFAULT_ORDER_JOINED: String = DEFAULT_ORDER.joinToString(",") { it.key }

        fun parseOrder(joined: String?): List<ReceiptSectionBlock> {
            val parsed = joined.orEmpty()
                .split(",")
                .mapNotNull { token -> entries.firstOrNull { it.key == token.trim() } }
                .distinct()
            val missing = entries.filter { it !in parsed }
            return parsed + missing
        }
    }
}

enum class ReceiptCurrencyDisplayMode(val key: String, val arLabel: String, val enLabel: String) {
    SYMBOL("SYMBOL", "رمز العملة فقط (ر.س)", "Symbol Only"),
    SYMBOL_AND_CODE("SYMBOL_AND_CODE", "الرمز والاختصار (ر.س SAR)", "Symbol & ISO Code");

    fun label(lang: String): String = if (lang == "en") enLabel else arLabel

    companion object {
        fun resolve(raw: String?): ReceiptCurrencyDisplayMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SYMBOL
    }
}

/**
 * Immutable formatting & localization context for Receipts, Charts, PDF, and Excel exports.
 * Never mutates global UI [com.example.utils.Formatters].
 */
data class DocumentFormattingContext(
    val documentLanguage: DocumentLanguage,
    val dateFormatPattern: String,
    val numberFormatOption: NumberFormatOption,
    val currencyCode: String,
    val currencySymbol: String,
    val currencyDisplayMode: ReceiptCurrencyDisplayMode
) {
    val isRtl: Boolean
        get() = documentLanguage.isRtl

    val language: DocumentLanguage
        get() = documentLanguage

    val primaryLangCode: String
        get() = if (documentLanguage == DocumentLanguage.ENGLISH) "en" else "ar"

    fun label(ar: String, en: String, separator: String = " | "): String = when (documentLanguage) {
        DocumentLanguage.ARABIC -> ar
        DocumentLanguage.ENGLISH -> en
        DocumentLanguage.BILINGUAL -> if (ar == en) ar else "$ar$separator$en"
    }

    fun stackedLabel(ar: String, en: String): String = when (documentLanguage) {
        DocumentLanguage.ARABIC -> ar
        DocumentLanguage.ENGLISH -> en
        DocumentLanguage.BILINGUAL -> if (ar == en) ar else "$ar\n$en"
    }

    fun localizeDigits(input: String): String {
        return if (numberFormatOption == NumberFormatOption.ARABIC_EASTERN && documentLanguage != DocumentLanguage.ENGLISH) {
            toEasternDigits(input)
        } else {
            toLatinDigits(input)
        }
    }

    fun formatNumber(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        val useEastern = numberFormatOption == NumberFormatOption.ARABIC_EASTERN &&
            documentLanguage != DocumentLanguage.ENGLISH
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = if (useEastern) '٬' else ','
            decimalSeparator = if (useEastern) '٫' else '.'
        }
        val df = DecimalFormat("#,##0.##", symbols)
        return localizeDigits(df.format(safe))
    }

    fun formatPercent(fraction01: Double): String {
        val pct = (fraction01.coerceIn(0.0, 1.0) * 100.0)
        return "${formatNumber(pct)}%"
    }

    fun effectiveCurrencyToken(): String {
        val sym = currencySymbol.ifBlank { "ر.س" }
        return when {
            documentLanguage == DocumentLanguage.ENGLISH -> {
                val enSym = if (sym == "ر.س" && currencyCode.equals("SAR", true)) "SAR" else sym
                if (currencyDisplayMode == ReceiptCurrencyDisplayMode.SYMBOL_AND_CODE &&
                    currencyCode.isNotBlank() &&
                    !enSym.equals(currencyCode, ignoreCase = true)
                ) {
                    "$enSym ($currencyCode)"
                } else enSym
            }
            currencyDisplayMode == ReceiptCurrencyDisplayMode.SYMBOL_AND_CODE && currencyCode.isNotBlank() ->
                "$sym $currencyCode"
            else -> sym
        }
    }

    fun formatAmount(amount: Double): String = "${formatNumber(amount)} ${effectiveCurrencyToken()}"

    fun formatInt(value: Int): String = localizeDigits(value.toString())

    fun formatDate(millis: Long): String {
        val localTz = java.util.TimeZone.getDefault()
        val formatted = when (dateFormatPattern) {
            DateFormatOption.DD_MM_YYYY.key ->
                SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { timeZone = localTz }.format(Date(millis))
            DateFormatOption.DD_MMM_YYYY.key -> {
                val cal = java.util.Calendar.getInstance(localTz).apply { timeInMillis = millis }
                val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
                val year = cal.get(java.util.Calendar.YEAR)
                val monthIdx = cal.get(java.util.Calendar.MONTH).coerceIn(0, 11)
                val monthName = if (documentLanguage == DocumentLanguage.ENGLISH) {
                    EN_MONTHS[monthIdx]
                } else {
                    AR_MONTHS[monthIdx]
                }
                "$day $monthName $year"
            }
            else -> SimpleDateFormat("yyyy/MM/dd", Locale.US).apply { timeZone = localTz }.format(Date(millis))
        }
        return localizeDigits(formatted)
    }

    fun formatDateTime(millis: Long): String {
        val pattern = when (dateFormatPattern) {
            DateFormatOption.DD_MM_YYYY.key,
            DateFormatOption.DD_MMM_YYYY.key -> "dd/MM/yyyy HH:mm"
            else -> "yyyy/MM/dd HH:mm"
        }
        val formatted = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = java.util.TimeZone.getDefault()
        }.format(Date(millis))
        return localizeDigits(formatted)
    }

    fun paymentCategoryLabel(cat: PaymentCategory): String = label(
        ar = cat.arabicLabel,
        en = when (cat) {
            PaymentCategory.RENT -> "Rent Installment"
            PaymentCategory.ADVANCE -> "Advance Payment"
            PaymentCategory.BROKERAGE_FEE -> "Brokerage Commission"
            PaymentCategory.CANCELLATION_FEE -> "Early Cancellation Fee"
            PaymentCategory.SECURITY_DEPOSIT -> "Security Deposit"
            PaymentCategory.DEBT -> "Pending Debt / Arrears"
            PaymentCategory.OTHER_FEE -> "Other Fee"
        }
    )

    fun paymentStatusLabel(status: PaymentStatus): String = label(
        ar = status.arabicLabel,
        en = when (status) {
            PaymentStatus.PAID -> "Paid"
            PaymentStatus.PENDING -> "Pending"
            PaymentStatus.OVERDUE -> "Overdue"
            PaymentStatus.REVERSED -> "Reversed"
        }
    )

    fun paymentMethodLabel(method: PaymentMethod): String = label(
        ar = method.arabicLabel,
        en = when (method) {
            PaymentMethod.BANK_TRANSFER -> "Bank Transfer"
            PaymentMethod.MADA -> "Mada / Card"
            PaymentMethod.CASH -> "Cash"
            PaymentMethod.CHEQUE -> "Cheque"
            PaymentMethod.EJAR_PLATFORM -> "Ejar Platform"
        }
    )

    fun expenseCategoryLabel(cat: ExpenseCategory): String = label(
        ar = cat.arabicLabel,
        en = when (cat) {
            ExpenseCategory.MAINTENANCE -> "Maintenance & Repairs"
            ExpenseCategory.UTILITIES -> "Utilities & Electricity"
            ExpenseCategory.CLEANING -> "Cleaning & Security"
            ExpenseCategory.TAX_FEES -> "Taxes & Gov Fees"
            ExpenseCategory.OTHER -> "Other Expenses"
        }
    )

    fun expenseStatusLabel(status: ExpenseStatus): String = label(
        ar = status.arabicLabel,
        en = when (status) {
            ExpenseStatus.PAID -> "Paid"
            ExpenseStatus.PENDING -> "Pending"
        }
    )

    fun paymentCycleLabel(cycle: PaymentCycle): String = label(
        ar = cycle.arabicLabel,
        en = when (cycle) {
            PaymentCycle.MONTHLY -> "Monthly"
            PaymentCycle.QUARTERLY -> "Quarterly"
            PaymentCycle.SEMI_ANNUALLY -> "Semi-Annual"
            PaymentCycle.ANNUALLY -> "Annual"
            PaymentCycle.CUSTOM -> "Custom Schedule"
        }
    )

    fun unitStatusLabel(status: UnitStatus): String = label(
        ar = status.arabicLabel,
        en = when (status) {
            UnitStatus.VACANT -> "Vacant"
            UnitStatus.OCCUPIED -> "Occupied"
            UnitStatus.MAINTENANCE -> "Maintenance"
            UnitStatus.NOT_ELIGIBLE -> "Not Eligible"
        }
    )

    fun propertyTypeLabel(type: PropertyType): String = label(
        ar = type.arabicLabel,
        en = when (type) {
            PropertyType.APARTMENT_BUILDING -> "Residential Building"
            PropertyType.RESIDENTIAL_COMPLEX -> "Residential Complex"
            PropertyType.VILLA_COMPLEX -> "Villa Compound"
            PropertyType.VILLA -> "Villa"
            PropertyType.DUPLEX -> "Duplex"
            PropertyType.RESIDENTIAL_TOWER -> "Residential Tower"
            PropertyType.COMMERCIAL -> "Commercial Building"
            PropertyType.MIXED -> "Mixed Residential/Commercial"
            PropertyType.WAREHOUSE -> "Warehouse / Showroom"
        }
    )

    fun legalActionTypeLabel(type: com.example.data.local.LegalActionType): String =
        label(ar = type.arabicLabel, en = type.englishLabel)

    fun legalActionStatusLabel(status: com.example.data.local.LegalActionStatus): String =
        label(ar = status.arabicLabel, en = status.englishLabel)

    fun amountInWordsText(amount: Double): String {
        val ar = AmountInWordsConverter.toArabicWords(amount, currencyCode, currencySymbol)
        val en = AmountInWordsConverter.toEnglishWords(amount, currencyCode, currencyCode.ifBlank { currencySymbol })
        return when (documentLanguage) {
            DocumentLanguage.ARABIC -> ar
            DocumentLanguage.ENGLISH -> en
            DocumentLanguage.BILINGUAL -> "$ar\n$en"
        }
    }

    companion object {
        private val AR_MONTHS = arrayOf(
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
        )
        private val EN_MONTHS = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        fun fromSettings(
            settings: CompanySettings,
            languageOverride: DocumentLanguage? = null
        ): DocumentFormattingContext {
            val docLang = languageOverride ?: DocumentLanguage.fromSetting(
                docLanguageKey = settings.receiptDocumentLanguage,
                uiLanguageCode = settings.languageCode
            )
            val dateFmt = if (settings.receiptDateFormat.equals("FOLLOW_APP", true) || settings.receiptDateFormat.isBlank()) {
                settings.dateFormatPattern
            } else {
                settings.receiptDateFormat
            }
            val numFmtKey = if (settings.receiptNumberFormat.equals("FOLLOW_APP", true) || settings.receiptNumberFormat.isBlank()) {
                settings.numberFormatMode
            } else {
                settings.receiptNumberFormat
            }
            return DocumentFormattingContext(
                documentLanguage = docLang,
                dateFormatPattern = dateFmt,
                numberFormatOption = NumberFormatOption.fromKey(numFmtKey),
                currencyCode = settings.currencyCode,
                currencySymbol = settings.currencySymbol,
                currencyDisplayMode = ReceiptCurrencyDisplayMode.resolve(settings.receiptCurrencyFormat)
            )
        }

        fun forReport(
            settings: CompanySettings,
            languageOverride: DocumentLanguage? = null
        ): DocumentFormattingContext {
            val docLang = languageOverride ?: DocumentLanguage.fromSetting(
                docLanguageKey = settings.reportDefaultLanguage,
                uiLanguageCode = settings.languageCode
            )
            return DocumentFormattingContext(
                documentLanguage = docLang,
                dateFormatPattern = settings.dateFormatPattern,
                numberFormatOption = NumberFormatOption.fromKey(settings.numberFormatMode),
                currencyCode = settings.currencyCode,
                currencySymbol = settings.currencySymbol,
                currencyDisplayMode = ReceiptCurrencyDisplayMode.SYMBOL
            )
        }

        fun toLatinDigits(input: String): String {
            if (input.isEmpty()) return input
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                    in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                    '٫' -> sb.append('.')
                    '٬' -> sb.append(',')
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun toEasternDigits(input: String): String {
            if (input.isEmpty()) return input
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    in '0'..'9' -> sb.append((0x0660 + (ch.code - '0'.code)).toChar())
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }
    }
}
