package com.example.domain.receipts

import com.example.data.local.CompanySettings
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.PaymentSequenceInfo
import java.util.Calendar
import kotlin.math.round

data class ReceiptDetailPair(
    val label: String,
    val value: String,
    val isHighlighted: Boolean = false
)

data class ReceiptVatBreakdown(
    val subtotalLabel: String,
    val subtotalFormatted: String,
    val vatRateLabel: String,
    val vatAmountFormatted: String,
    val totalFormatted: String
)

data class ReceiptDocumentData(
    val templateType: ReceiptTemplateType,
    val formatting: DocumentFormattingContext,
    val orderedSections: List<ReceiptSectionBlock>,
    val exportQuality: ReceiptExportQuality,
    val paymentId: Long,
    val receiptTitle: String,
    val receiptNumber: String,
    val statusText: String,
    val isPaid: Boolean,
    val isOverdue: Boolean,
    val officeName: String,
    val officePhone: String,
    val officeEmail: String,
    val officeAddress: String,
    val crNumber: String,
    val vatNumber: String,
    val logoPath: String,
    val showLogo: Boolean,
    val showTaxInfo: Boolean,
    val showSignature: Boolean,
    val showQrCode: Boolean,
    val amountFormatted: String,
    val amountNumeric: Double,
    val amountInWords: String,
    val vatBreakdown: ReceiptVatBreakdown?,
    val installmentCode: String,
    val installmentLabel: String,
    val remainingBalanceFormatted: String,
    val remainingBalanceNumeric: Double,
    val tenantName: String,
    val tenantPhone: String,
    val propertyAndUnit: String,
    val categoryText: String,
    val paymentMethodText: String,
    val paymentDateText: String,
    val dueDateText: String,
    val issuedByName: String,
    val notesText: String,
    val footerNote: String,
    val qrPayload: String,
    val qrMatrix: QrCodeMatrix,
    val verificationHint: String
) {
    val hasPartiesData: Boolean
        get() = tenantName.isNotBlank() || tenantPhone.isNotBlank() || propertyAndUnit.isNotBlank()

    val hasInstallmentOrBalanceData: Boolean
        get() = installmentLabel.isNotBlank() || remainingBalanceFormatted.isNotBlank()

    val hasNotesOrFooterData: Boolean
        get() = notesText.isNotBlank() || footerNote.isNotBlank()
}

object ReceiptNumberFormatter {
    fun formatPreview(
        prefix: String,
        padding: Int,
        includeYear: Boolean,
        sequenceSample: Int = 42,
        yearMillis: Long = System.currentTimeMillis()
    ): String {
        val cleanPrefix = prefix.trim().ifBlank { "REC" }
        val padded = sequenceSample.coerceAtLeast(1).toString().padStart(padding.coerceIn(2, 8), '0')
        return if (includeYear) {
            val year = Calendar.getInstance().apply { timeInMillis = yearMillis }.get(Calendar.YEAR)
            "$cleanPrefix-$year-$padded"
        } else {
            "$cleanPrefix-$padded"
        }
    }

    fun resolveDisplayReceiptNumber(
        rawReceiptNumber: String,
        paymentId: Long,
        settings: CompanySettings,
        formatting: DocumentFormattingContext,
        dateMillis: Long
    ): String {
        val trimmed = rawReceiptNumber.trim()
        val base = if (trimmed.isNotBlank()) {
            trimmed
        } else {
            formatPreview(
                prefix = settings.receiptNumberPrefix,
                padding = settings.receiptNumberPadding,
                includeYear = settings.receiptNumberIncludeYear,
                sequenceSample = paymentId.coerceAtLeast(1L).toInt(),
                yearMillis = dateMillis
            )
        }
        return formatting.localizeDigits(base)
    }
}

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
        val formatting = DocumentFormattingContext.fromSettings(settings, languageOverride)
        val template = templateOverride ?: ReceiptTemplateType.resolve(settings.receiptTemplateStyle)
        val orderedSections = ReceiptSectionBlock.parseOrder(settings.receiptElementOrderJoined)
        val exportQuality = ReceiptExportQuality.resolve(settings.receiptExportQuality)

        val dateForNumber = payment.paidDateMillis ?: payment.dueDateMillis
        val displayReceiptNo = ReceiptNumberFormatter.resolveDisplayReceiptNumber(
            rawReceiptNumber = payment.receiptNumber,
            paymentId = payment.id,
            settings = settings,
            formatting = formatting,
            dateMillis = dateForNumber
        )

        val receiptTitle = when (payment.statusEnum) {
            PaymentStatus.PAID -> formatting.label("سند قبض مالي", "Payment Receipt")
            PaymentStatus.OVERDUE -> formatting.label("مطالبة مالية متأخرة", "Overdue Payment Notice")
            PaymentStatus.PENDING -> formatting.label("إشعار استحقاق دفعة", "Payment Due Notice")
        }

        val amount = payment.amount.coerceAtLeast(0.0)
        val amountFormatted = formatting.formatAmount(amount)
        val amountInWords = if (settings.receiptShowAmountInWords && amount > 0.0) {
            formatting.amountInWordsText(amount)
        } else {
            ""
        }

        // Compute VAT breakdown only when enabled, taxRate > 0, and tax info is shown
        val taxRate = settings.taxRatePercent.coerceIn(0.0, 100.0)
        val vatBreakdown = if (settings.receiptShowTaxInfo && settings.receiptShowVatBreakdown && taxRate > 0.0) {
            val divisor = 1.0 + (taxRate / 100.0)
            val subtotal = round((amount / divisor) * 100.0) / 100.0
            val vatAmt = round((amount - subtotal) * 100.0) / 100.0
            ReceiptVatBreakdown(
                subtotalLabel = formatting.label("المبلغ قبل الضريبة", "Subtotal (Excl. VAT)"),
                subtotalFormatted = formatting.formatAmount(subtotal),
                vatRateLabel = formatting.label(
                    "ضريبة القيمة المضافة (${formatting.formatNumber(taxRate)}%)",
                    "VAT (${formatting.formatNumber(taxRate)}%)"
                ),
                vatAmountFormatted = formatting.formatAmount(vatAmt),
                totalFormatted = amountFormatted
            )
        } else {
            null
        }

        val bondClassification = PaymentBondClassifier.classifyPayment(
            payment = payment,
            installmentsById = linkedInstallment?.let { mapOf(it.id to it) }.orEmpty()
        )
        val allowContractSequence = bondClassification.isContractInstallment

        // Single authoritative payment sequence source: ONLY contract rent installments receive
        // "دفعة رقم X من Y". Brokerage commissions, security deposits, cancellation fees, and other
        // standalone fees never receive contract installment numbers.
        val parsedCodeParts = if (allowContractSequence) {
            payment.installmentCode.trim().split("/")
                .takeIf { it.size == 2 }
                ?.let { parts ->
                    val pSeq = parts[0].toIntOrNull() ?: 0
                    val pIdx = parts[1].toIntOrNull() ?: 0
                    if (pSeq > 0 && pIdx > 0) pSeq to pIdx else null
                }
        } else {
            null
        }
        val contractLinkedInstallment = linkedInstallment?.takeIf {
            PaymentBondClassifier.isContractScheduleInstallment(it)
        }
        val resolvedIndex = if (allowContractSequence) {
            when {
                sequenceInfo != null && sequenceInfo.index > 0 -> sequenceInfo.index
                contractLinkedInstallment != null && contractLinkedInstallment.periodIndex > 0 -> contractLinkedInstallment.periodIndex
                parsedCodeParts != null -> parsedCodeParts.second
                else -> 0
            }
        } else {
            0
        }
        val resolvedTotal = if (allowContractSequence) {
            when {
                sequenceInfo != null && sequenceInfo.total > 0 -> sequenceInfo.total
                else -> 0
            }
        } else {
            0
        }
        val rawInstallmentCode = if (allowContractSequence) {
            when {
                sequenceInfo != null && sequenceInfo.planSequence > 0 && sequenceInfo.index > 0 -> sequenceInfo.installmentCode()
                parsedCodeParts != null -> "${parsedCodeParts.first}/${parsedCodeParts.second}"
                else -> ""
            }
        } else {
            ""
        }
        val installmentCodeDisplay = if (settings.receiptShowInstallmentNumber && rawInstallmentCode.isNotBlank()) {
            formatting.localizeDigits(rawInstallmentCode)
        } else {
            ""
        }
        val installmentLabel = if (allowContractSequence && settings.receiptShowInstallmentNumber && (resolvedIndex > 0 || rawInstallmentCode.isNotBlank())) {
            if (resolvedIndex > 0 && resolvedTotal > 0) {
                val idxText = formatting.formatInt(resolvedIndex)
                val totText = formatting.formatInt(resolvedTotal)
                formatting.label("دفعة رقم $idxText من $totText", "Payment #$idxText of $totText")
            } else if (resolvedIndex > 0) {
                val idxText = formatting.formatInt(resolvedIndex)
                formatting.label("دفعة رقم $idxText", "Payment #$idxText")
            } else {
                formatting.label("دفعة رقم $installmentCodeDisplay", "Payment #$installmentCodeDisplay")
            }
        } else {
            ""
        }

        // Compute remaining balance cleanly from explicit arg or linked installment expected - collected
        val instRemaining = linkedInstallment?.let { inst ->
            val remHalalas = (inst.expectedHalalas - inst.collectedHalalas).coerceAtLeast(0L)
            MoneyHalala.toBigDecimalMajor(remHalalas).toDouble()
        } ?: 0.0
        val effectiveRemaining = maxOf(remainingBalanceAmount.coerceAtLeast(0.0), instRemaining)
        val remainingFormatted = if (settings.receiptShowRemainingBalance && effectiveRemaining >= 0.01) {
            formatting.formatAmount(effectiveRemaining)
        } else {
            ""
        }

        val resolvedTenantName = payment.tenantNameSnapshot.trim()
            .ifBlank { tenant?.fullName?.trim().orEmpty() }
        val resolvedTenantPhone = if (settings.receiptShowTenantPhone) {
            tenant?.primaryPhone?.trim()?.takeIf { it.isNotBlank() }?.let { formatting.localizeDigits(it) }.orEmpty()
        } else {
            ""
        }

        val resolvedPropName = payment.propertyNameSnapshot.trim()
            .ifBlank { property?.name?.trim().orEmpty() }
        val resolvedUnitNum = payment.unitNumberSnapshot.trim()
            .ifBlank { unit?.unitNumber?.trim().orEmpty() }
        val propertyAndUnit = if (settings.receiptShowUnitDetails) {
            listOfNotNull(
                resolvedPropName.takeIf { it.isNotBlank() },
                resolvedUnitNum.takeIf { it.isNotBlank() }?.let { u ->
                    formatting.label("وحدة $u", "Unit $u")
                }
            ).joinToString(" • ")
        } else {
            ""
        }

        val issuedBy = if (settings.receiptShowIssuedBy) {
            payment.issuedByName.trim()
                .ifBlank { activeEmployeeName.trim() }
                .ifBlank { settings.ownerName.trim() }
        } else {
            ""
        }

        val notesText = if (settings.receiptShowNotes) payment.notes.trim() else ""
        val footerNote = settings.receiptFooterNote.trim()

        val qrPayload = buildString {
            append("AQARPLUS|")
            append("REC=").append(payment.receiptNumber.ifBlank { "ID${payment.id}" }).append("|")
            append("AMT=").append(String.format(java.util.Locale.US, "%.2f", amount))
            append(settings.currencyCode.ifBlank { "SAR" }).append("|")
            append("DT=").append(
                java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                    .format(java.util.Date(payment.paidDateMillis ?: payment.dueDateMillis))
            )
            if (rawInstallmentCode.isNotBlank()) {
                append("|INST=").append(rawInstallmentCode)
            }
            if (resolvedTenantName.isNotBlank()) {
                append("|TEN=").append(resolvedTenantName.take(28))
            }
            if (settings.vatNumber.isNotBlank()) {
                append("|VAT=").append(settings.vatNumber.trim())
            }
        }
        val qrMatrix = QrCodeEncoder.encode(qrPayload)

        return ReceiptDocumentData(
            templateType = template,
            formatting = formatting,
            orderedSections = orderedSections,
            exportQuality = exportQuality,
            paymentId = payment.id,
            receiptTitle = receiptTitle,
            receiptNumber = displayReceiptNo,
            statusText = formatting.paymentStatusLabel(payment.statusEnum),
            isPaid = payment.statusEnum == PaymentStatus.PAID,
            isOverdue = payment.statusEnum == PaymentStatus.OVERDUE,
            officeName = settings.officeName.trim().ifBlank { formatting.label("عقار بلس", "Aqar Plus") },
            officePhone = settings.companyPhone.trim().let { if (it.isNotBlank()) formatting.localizeDigits(it) else "" },
            officeEmail = settings.companyEmail.trim(),
            officeAddress = settings.companyAddress.trim(),
            crNumber = if (settings.receiptShowTaxInfo) {
                settings.crNumber.trim().let { if (it.isNotBlank()) formatting.localizeDigits(it) else "" }
            } else "",
            vatNumber = if (settings.receiptShowTaxInfo) {
                settings.vatNumber.trim().let { if (it.isNotBlank()) formatting.localizeDigits(it) else "" }
            } else "",
            logoPath = settings.logoPath.trim(),
            showLogo = settings.receiptShowLogo,
            showTaxInfo = settings.receiptShowTaxInfo,
            showSignature = settings.receiptShowSignature,
            showQrCode = settings.receiptShowQrCode,
            amountFormatted = amountFormatted,
            amountNumeric = amount,
            amountInWords = amountInWords,
            vatBreakdown = vatBreakdown,
            installmentCode = installmentCodeDisplay,
            installmentLabel = installmentLabel,
            remainingBalanceFormatted = remainingFormatted,
            remainingBalanceNumeric = effectiveRemaining,
            tenantName = resolvedTenantName,
            tenantPhone = resolvedTenantPhone,
            propertyAndUnit = propertyAndUnit,
            categoryText = formatting.paymentCategoryLabel(bondClassification.effectiveCategory),
            paymentMethodText = if (settings.receiptShowPaymentMethod) {
                formatting.paymentMethodLabel(payment.methodEnum)
            } else "",
            paymentDateText = payment.paidDateMillis?.let { formatting.formatDate(it) }.orEmpty(),
            dueDateText = formatting.formatDate(payment.dueDateMillis),
            issuedByName = issuedBy,
            notesText = notesText,
            footerNote = footerNote,
            qrPayload = qrPayload,
            qrMatrix = qrMatrix,
            verificationHint = formatting.label(
                "امسح الرمز للتحقق من بيانات السند",
                "Scan QR to verify receipt data"
            )
        )
    }

    fun buildSamplePreview(
        settings: CompanySettings,
        templateOverride: ReceiptTemplateType? = null,
        languageOverride: DocumentLanguage? = null
    ): ReceiptDocumentData {
        val now = System.currentTimeMillis()
        val samplePayment = PaymentEntity(
            id = 42L,
            receiptNumber = ReceiptNumberFormatter.formatPreview(
                prefix = settings.receiptNumberPrefix,
                padding = settings.receiptNumberPadding,
                includeYear = settings.receiptNumberIncludeYear,
                sequenceSample = 42,
                yearMillis = now
            ),
            tenantId = 1L,
            tenantNameSnapshot = if (settings.languageCode == "en") "Fahad Al-Mansour" else "فهد بن عبدالعزيز المنصور",
            propertyId = 1L,
            propertyNameSnapshot = if (settings.languageCode == "en") "Al-Nakheel Tower" else "برج النخيل السكني",
            unitId = 1L,
            unitNumberSnapshot = "302",
            category = com.example.data.local.PaymentCategory.RENT.name,
            amount = 2875.0,
            dueDateMillis = now - 86_400_000L * 2,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name,
            paymentMethod = com.example.data.local.PaymentMethod.BANK_TRANSFER.name,
            notes = if (settings.languageCode == "en") "Quarterly partial settlement" else "سداد جزء من الدفعة المستحقة",
            scheduleId = 12L,
            installmentId = 24L,
            installmentCode = "12/2",
            issuedByName = settings.ownerName.ifBlank {
                if (settings.languageCode == "en") "Khalid Al-Harbi" else "خالد الحربي"
            }
        )
        return build(
            payment = samplePayment,
            settings = settings,
            sequenceInfo = PaymentSequenceInfo(index = 2, total = 4, planSequence = 12),
            tenant = TenantEntity(
                id = 1L,
                fullName = samplePayment.tenantNameSnapshot,
                primaryPhone = "0551234567",
                leaseStartMillis = now - 86_400_000L * 90,
                leaseEndMillis = now + 86_400_000L * 275,
                rentAmount = 3500.0
            ),
            remainingBalanceAmount = 625.0,
            activeEmployeeName = samplePayment.issuedByName,
            templateOverride = templateOverride,
            languageOverride = languageOverride
        )
    }
}
