package com.example.domain.receipts

import com.example.data.local.CompanySettings
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.PaymentSequenceInfo
import com.example.localization.localizedLabel
import com.example.utils.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DocumentLanguage {
    ARABIC,
    ENGLISH,
    BILINGUAL;

    companion object {
        fun fromSetting(setting: String, appLanguageCode: String): DocumentLanguage = when (setting.uppercase(Locale.ROOT)) {
            "AR", "ARABIC" -> ARABIC
            "EN", "ENGLISH" -> ENGLISH
            "BILINGUAL", "2L" -> BILINGUAL
            else -> if (appLanguageCode == "en") ENGLISH else ARABIC
        }
    }
}

data class DocumentFormattingContext(
    val language: DocumentLanguage,
    val dateFormatPattern: String,
    val numberFormatMode: String,
    val currencySymbol: String,
    val currencyCode: String
) {
    val isRtl: Boolean
        get() = language != DocumentLanguage.ENGLISH

    val primaryLangCode: String
        get() = if (language == DocumentLanguage.ENGLISH) "en" else "ar"

    companion object {
        fun forReport(settings: CompanySettings, docLang: DocumentLanguage): DocumentFormattingContext =
            DocumentFormattingContext(
                language = docLang,
                dateFormatPattern = settings.dateFormatPattern,
                numberFormatMode = settings.numberFormatMode,
                currencySymbol = settings.currencySymbol,
                currencyCode = settings.currencyCode
            )

        fun forReceipt(settings: CompanySettings, docLang: DocumentLanguage): DocumentFormattingContext =
            DocumentFormattingContext(
                language = docLang,
                dateFormatPattern = if (settings.receiptDateFormat == "FOLLOW_APP") settings.dateFormatPattern else settings.receiptDateFormat,
                numberFormatMode = if (settings.receiptNumberFormat == "FOLLOW_APP") settings.numberFormatMode else settings.receiptNumberFormat,
                currencySymbol = settings.currencySymbol,
                currencyCode = settings.currencyCode
            )
    }
}

enum class ReceiptTemplateType(
    val key: String,
    private val titleAr: String,
    private val titleEn: String,
    private val subtitleAr: String,
    private val subtitleEn: String
) {
    CLASSIC_EMERALD(
        key = "CLASSIC_EMERALD",
        titleAr = "كلاسيكي زمردي",
        titleEn = "Classic Emerald",
        subtitleAr = "هوية زمردية متوازنة بشريط علوي وإطار رسمي",
        subtitleEn = "Balanced emerald header with formal receipt framing"
    ),
    MODERN_MINIMAL(
        key = "MODERN_MINIMAL",
        titleAr = "عصري بسيط",
        titleEn = "Modern Minimal",
        subtitleAr = "تصميم نظيف وخفيف بمساحات بيضاء واسعة",
        subtitleEn = "Clean modern typography with airy spacing"
    ),
    EXECUTIVE_BORDERED(
        key = "EXECUTIVE_BORDERED",
        titleAr = "تنفيذي مؤطر",
        titleEn = "Executive Bordered",
        subtitleAr = "إطار مزدوج وطابع مؤسسي رسمي للشركات",
        subtitleEn = "Double-framed executive voucher layout"
    );

    fun title(lang: String): String = if (lang == "en") titleEn else titleAr
    fun subtitle(lang: String): String = if (lang == "en") subtitleEn else subtitleAr

    companion object {
        fun resolve(key: String): ReceiptTemplateType = when (key.uppercase(Locale.ROOT)) {
            "MODERN_MINIMAL", "MODERN_FINANCIAL" -> MODERN_MINIMAL
            "EXECUTIVE_BORDERED" -> EXECUTIVE_BORDERED
            else -> CLASSIC_EMERALD
        }
    }
}

enum class ReceiptCurrencyDisplayMode(
    val key: String,
    private val labelAr: String,
    private val labelEn: String
) {
    SYMBOL("SYMBOL", "رمز العملة (ر.س)", "Symbol"),
    CODE("CODE", "رمز ISO (SAR)", "ISO Code"),
    BOTH("BOTH", "الرمز والكود معاً", "Symbol + Code");

    fun label(lang: String): String = if (lang == "en") labelEn else labelAr

    fun format(amount: Double, symbol: String, code: String): String {
        val formattedNumber = Formatters.formatNumber(amount)
        return when (this) {
            SYMBOL -> "$formattedNumber $symbol"
            CODE -> "$formattedNumber $code"
            BOTH -> "$formattedNumber $symbol ($code)"
        }
    }

    companion object {
        fun resolve(key: String): ReceiptCurrencyDisplayMode =
            entries.find { it.key.equals(key, ignoreCase = true) } ?: SYMBOL
    }
}

enum class ReceiptExportQuality(
    val key: String,
    private val labelAr: String,
    private val labelEn: String,
    val imageWidthPx: Int
) {
    STANDARD("STANDARD", "قياسية", "Standard", 1080),
    HIGH("HIGH", "عالية", "High", 1440),
    ULTRA("ULTRA", "فائقة للطباعة", "Ultra Print", 2160);

    fun label(lang: String): String = if (lang == "en") labelEn else labelAr

    companion object {
        fun resolve(key: String): ReceiptExportQuality =
            entries.find { it.key.equals(key, ignoreCase = true) } ?: HIGH
    }
}

enum class ReceiptSectionBlock(
    val key: String,
    private val labelAr: String,
    private val labelEn: String
) {
    HEADER_BRANDING("HEADER_BRANDING", "الترويسة والشعار", "Header & Branding"),
    AMOUNT_HIGHLIGHT("AMOUNT_HIGHLIGHT", "إبراز المبلغ والرقم", "Amount & Receipt No."),
    PARTIES_AND_PROPERTY("PARTIES_AND_PROPERTY", "المستأجر والعقار والوحدة", "Tenant, Property & Unit"),
    PAYMENT_BREAKDOWN("PAYMENT_BREAKDOWN", "تفاصيل السداد والضريبة", "Payment & VAT Breakdown"),
    INSTALLMENT_AND_BALANCE("INSTALLMENT_AND_BALANCE", "القسط والرصيد المتبقي", "Installment & Balance"),
    NOTES_AND_FOOTER("NOTES_AND_FOOTER", "الملاحظات والتذييل", "Notes & Footer"),
    QR_AND_SIGNATURES("QR_AND_SIGNATURES", "رمز التحقق والتوقيع", "QR Verification & Signatures");

    fun label(lang: String): String = if (lang == "en") labelEn else labelAr

    companion object {
        fun parseOrder(joined: String?): List<ReceiptSectionBlock> {
            val parsed = joined.orEmpty()
                .split(",")
                .mapNotNull { token -> entries.find { it.key == token.trim() } }
                .distinct()
                .toMutableList()
            for (block in entries) {
                if (block !in parsed) parsed.add(block)
            }
            return parsed
        }
    }
}

object ReceiptNumberFormatter {
    fun formatPreview(prefix: String, padding: Int, includeYear: Boolean): String {
        val cleanPrefix = prefix.trim().ifBlank { "REC" }
        val pad = padding.coerceIn(2, 8)
        val seq = "1".padStart(pad, '0')
        return if (includeYear) {
            val year = Calendar.getInstance().get(Calendar.YEAR)
            "$cleanPrefix-$year-$seq"
        } else {
            "$cleanPrefix-$seq"
        }
    }

    fun formatReceiptNumber(raw: String, prefix: String, padding: Int, includeYear: Boolean): String {
        val trimmed = raw.trim()
        if (trimmed.isNotBlank()) return trimmed
        return formatPreview(prefix, padding, includeYear)
    }
}

data class ReceiptDocumentData(
    val template: ReceiptTemplateType,
    val documentLanguage: DocumentLanguage,
    val currencyMode: ReceiptCurrencyDisplayMode,
    val exportQuality: ReceiptExportQuality,
    val sectionOrder: List<ReceiptSectionBlock>,
    val officeName: String,
    val companyPhone: String,
    val companyAddress: String,
    val crNumber: String,
    val vatNumber: String,
    val logoPath: String,
    val receiptNumber: String,
    val statusLabel: String,
    val isPaid: Boolean,
    val formattedAmount: String,
    val amountInWords: String,
    val subtotalFormatted: String,
    val vatFormatted: String,
    val vatPercentLabel: String,
    val paidDateFormatted: String,
    val dueDateFormatted: String,
    val tenantName: String,
    val tenantPhone: String,
    val propertyName: String,
    val unitLabel: String,
    val categoryLabel: String,
    val paymentMethodLabel: String,
    val installmentLabel: String,
    val remainingBalanceFormatted: String,
    val hasRemainingBalance: Boolean,
    val issuedByName: String,
    val notes: String,
    val footerNote: String,
    val qrPayload: String,
    val showLogo: Boolean,
    val showTaxInfo: Boolean,
    val showVatBreakdown: Boolean,
    val showQrCode: Boolean,
    val showAmountInWords: Boolean,
    val showInstallmentNumber: Boolean,
    val showRemainingBalance: Boolean,
    val showTenantPhone: Boolean,
    val showUnitDetails: Boolean,
    val showPaymentMethod: Boolean,
    val showIssuedBy: Boolean,
    val showSignature: Boolean,
    val showNotes: Boolean
)

object ReceiptDocumentBuilder {

    fun build(
        payment: PaymentEntity,
        settings: CompanySettings,
        sequenceInfo: PaymentSequenceInfo? = null,
        tenant: TenantEntity? = null,
        property: PropertyEntity? = null,
        unit: UnitEntity? = null,
        linkedInstallment: ScheduledInstallmentEntity? = null,
        remainingBalanceAmount: Double = 0.0,
        activeEmployeeName: String = "",
        templateOverride: ReceiptTemplateType? = null,
        languageOverride: DocumentLanguage? = null
    ): ReceiptDocumentData {
        val docLang = languageOverride ?: DocumentLanguage.fromSetting(settings.receiptDocumentLanguage, settings.languageCode)
        val fmtCtx = DocumentFormattingContext.forReceipt(settings, docLang)
        Formatters.configure(fmtCtx.dateFormatPattern, fmtCtx.numberFormatMode, fmtCtx.primaryLangCode)

        val template = templateOverride ?: ReceiptTemplateType.resolve(settings.receiptTemplateStyle)
        val currencyMode = ReceiptCurrencyDisplayMode.resolve(settings.receiptCurrencyFormat)
        val exportQuality = ReceiptExportQuality.resolve(settings.receiptExportQuality)
        val sectionOrder = ReceiptSectionBlock.parseOrder(settings.receiptElementOrderJoined)
        val langCode = fmtCtx.primaryLangCode

        val receiptNum = ReceiptNumberFormatter.formatReceiptNumber(
            raw = payment.receiptNumber,
            prefix = settings.receiptNumberPrefix,
            padding = settings.receiptNumberPadding,
            includeYear = settings.receiptNumberIncludeYear
        )
        val paidMillis = payment.paidDateMillis ?: payment.dueDateMillis
        val paidDateText = formatDateWithPattern(paidMillis, fmtCtx.dateFormatPattern, langCode)
        val dueDateText = formatDateWithPattern(payment.dueDateMillis, fmtCtx.dateFormatPattern, langCode)

        val taxRate = settings.taxRatePercent.coerceIn(0.0, 100.0)
        val vatIncluded = settings.vatNumber.isNotBlank() && taxRate > 0.0
        val baseAmount = if (vatIncluded) payment.amount / (1.0 + taxRate / 100.0) else payment.amount
        val vatAmount = (payment.amount - baseAmount).coerceAtLeast(0.0)

        val installmentLabel = when {
            sequenceInfo != null -> {
                val seqText = sequenceInfo.displayBadgeLabel(langCode)
                if (docLang == DocumentLanguage.BILINGUAL) {
                    "${sequenceInfo.displayBadgeLabel("ar")} / ${sequenceInfo.displayBadgeLabel("en")}"
                } else {
                    seqText
                }
            }
            linkedInstallment != null -> {
                val idx = linkedInstallment.periodIndex.coerceAtLeast(1)
                when (docLang) {
                    DocumentLanguage.ENGLISH -> "Installment #$idx"
                    DocumentLanguage.BILINGUAL -> "الدفعة #$idx / Installment #$idx"
                    DocumentLanguage.ARABIC -> "الدفعة رقم $idx"
                }
            }
            payment.installmentCode.isNotBlank() -> payment.installmentCode
            else -> ""
        }

        val statusLabel = when (docLang) {
            DocumentLanguage.BILINGUAL -> "${payment.statusEnum.localizedLabel("ar")} / ${payment.statusEnum.localizedLabel("en")}"
            DocumentLanguage.ENGLISH -> payment.statusEnum.localizedLabel("en")
            DocumentLanguage.ARABIC -> payment.statusEnum.localizedLabel("ar")
        }
        val categoryLabel = when (docLang) {
            DocumentLanguage.BILINGUAL -> "${payment.categoryEnum.localizedLabel("ar")} / ${payment.categoryEnum.localizedLabel("en")}"
            DocumentLanguage.ENGLISH -> payment.categoryEnum.localizedLabel("en")
            DocumentLanguage.ARABIC -> payment.categoryEnum.localizedLabel("ar")
        }
        val methodLabel = when (docLang) {
            DocumentLanguage.BILINGUAL -> "${payment.methodEnum.localizedLabel("ar")} / ${payment.methodEnum.localizedLabel("en")}"
            DocumentLanguage.ENGLISH -> payment.methodEnum.localizedLabel("en")
            DocumentLanguage.ARABIC -> payment.methodEnum.localizedLabel("ar")
        }

        val tenantName = tenant?.fullName?.ifBlank { null } ?: payment.tenantNameSnapshot.ifBlank { "-" }
        val tenantPhone = tenant?.primaryPhone.orEmpty()
        val propertyName = property?.name?.ifBlank { null } ?: payment.propertyNameSnapshot.ifBlank { "-" }
        val unitLabel = unit?.unitNumber?.ifBlank { null } ?: payment.unitNumberSnapshot.ifBlank { "-" }
        val issuedBy = payment.issuedByName.ifBlank { activeEmployeeName.ifBlank { settings.ownerName } }

        val amountFormatted = currencyMode.format(payment.amount, settings.currencySymbol, settings.currencyCode)
        val amountWords = buildAmountWordsLabel(payment.amount, settings.currencySymbol, settings.currencyCode, docLang)
        val qrPayload = "AQARPLUS|REC=$receiptNum|AMT=${String.format(Locale.US, "%.2f", payment.amount)}|CUR=${settings.currencyCode}|DATE=$paidMillis|TENANT=$tenantName"

        return ReceiptDocumentData(
            template = template,
            documentLanguage = docLang,
            currencyMode = currencyMode,
            exportQuality = exportQuality,
            sectionOrder = sectionOrder,
            officeName = settings.officeName.ifBlank { "Aqar Plus" },
            companyPhone = settings.companyPhone,
            companyAddress = settings.companyAddress,
            crNumber = settings.crNumber,
            vatNumber = settings.vatNumber,
            logoPath = settings.logoPath,
            receiptNumber = receiptNum,
            statusLabel = statusLabel,
            isPaid = payment.statusEnum == PaymentStatus.PAID,
            formattedAmount = amountFormatted,
            amountInWords = amountWords,
            subtotalFormatted = currencyMode.format(baseAmount, settings.currencySymbol, settings.currencyCode),
            vatFormatted = currencyMode.format(vatAmount, settings.currencySymbol, settings.currencyCode),
            vatPercentLabel = "${Formatters.formatNumber(taxRate)}%",
            paidDateFormatted = paidDateText,
            dueDateFormatted = dueDateText,
            tenantName = tenantName,
            tenantPhone = tenantPhone,
            propertyName = propertyName,
            unitLabel = unitLabel,
            categoryLabel = categoryLabel,
            paymentMethodLabel = methodLabel,
            installmentLabel = installmentLabel,
            remainingBalanceFormatted = currencyMode.format(remainingBalanceAmount.coerceAtLeast(0.0), settings.currencySymbol, settings.currencyCode),
            hasRemainingBalance = remainingBalanceAmount > 0.009,
            issuedByName = issuedBy,
            notes = payment.notes,
            footerNote = settings.receiptFooterNote,
            qrPayload = qrPayload,
            showLogo = settings.receiptShowLogo,
            showTaxInfo = settings.receiptShowTaxInfo,
            showVatBreakdown = settings.receiptShowVatBreakdown && vatIncluded,
            showQrCode = settings.receiptShowQrCode,
            showAmountInWords = settings.receiptShowAmountInWords,
            showInstallmentNumber = settings.receiptShowInstallmentNumber && installmentLabel.isNotBlank(),
            showRemainingBalance = settings.receiptShowRemainingBalance && remainingBalanceAmount > 0.009,
            showTenantPhone = settings.receiptShowTenantPhone && tenantPhone.isNotBlank(),
            showUnitDetails = settings.receiptShowUnitDetails,
            showPaymentMethod = settings.receiptShowPaymentMethod,
            showIssuedBy = settings.receiptShowIssuedBy && issuedBy.isNotBlank(),
            showSignature = settings.receiptShowSignature,
            showNotes = settings.receiptShowNotes
        )
    }

    fun buildSamplePreview(settings: CompanySettings): ReceiptDocumentData {
        val now = System.currentTimeMillis()
        val samplePayment = PaymentEntity(
            id = 1L,
            receiptNumber = ReceiptNumberFormatter.formatPreview(
                settings.receiptNumberPrefix,
                settings.receiptNumberPadding,
                settings.receiptNumberIncludeYear
            ),
            tenantId = 1L,
            tenantNameSnapshot = if (settings.languageCode == "en") "Mohammed Al-Qahtani" else "محمد القحطاني",
            propertyId = 1L,
            propertyNameSnapshot = if (settings.languageCode == "en") "Al-Nakhil Tower" else "برج النخيل",
            unitId = 1L,
            unitNumberSnapshot = "102",
            amount = 4500.0,
            dueDateMillis = now,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name,
            paymentMethod = PaymentMethod.BANK_TRANSFER.name,
            notes = if (settings.languageCode == "en") "Monthly rent payment #2" else "سداد إيجار شهر ربيع الثاني",
            installmentCode = "1/2",
            issuedByName = settings.ownerName.ifBlank { if (settings.languageCode == "en") "System Manager" else "إدارة العقار" }
        )
        return build(
            payment = samplePayment,
            settings = settings,
            tenant = TenantEntity(
                id = 1L,
                fullName = samplePayment.tenantNameSnapshot,
                primaryPhone = "0551234567",
                leaseStartMillis = now,
                leaseEndMillis = now + 31_536_000_000L,
                rentAmount = 4500.0
            ),
            remainingBalanceAmount = 1500.0
        )
    }

    private fun formatDateWithPattern(millis: Long, patternKey: String, langCode: String): String {
        val pattern = when (patternKey) {
            "DD_MM_YYYY" -> "dd/MM/yyyy"
            "DD_MMM_YYYY" -> "dd MMM yyyy"
            else -> "yyyy/MM/dd"
        }
        val locale = if (langCode == "en") Locale.ENGLISH else Locale("ar")
        return SimpleDateFormat(pattern, locale).format(Date(millis))
    }

    private fun buildAmountWordsLabel(
        amount: Double,
        symbol: String,
        code: String,
        docLang: DocumentLanguage
    ): String {
        val formatted = Formatters.formatNumber(amount)
        return when (docLang) {
            DocumentLanguage.ENGLISH -> "Only $formatted $code"
            DocumentLanguage.BILINGUAL -> "فقط $formatted $symbol / Only $formatted $code"
            DocumentLanguage.ARABIC -> "فقط $formatted $symbol لا غير"
        }
    }
}
