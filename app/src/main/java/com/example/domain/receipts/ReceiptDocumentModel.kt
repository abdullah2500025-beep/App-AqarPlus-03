package com.example.domain.receipts

import com.example.data.local.CompanySettings
import com.example.data.local.ExtraPaymentLineItem
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UserAccountEntity
import com.example.domain.payments.BalanceResolutionResult
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.PaymentBondClassifier
import com.example.domain.payments.PaymentClaimBalanceResolver
import com.example.domain.payments.PaymentSequenceInfo
import com.example.domain.payments.PaymentSequenceResolution
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

enum class ReceiptLineCategoryKind {
    RENT,
    COMMISSION_OR_FEE,
    SECURITY_DEPOSIT,
    DEBT_SETTLEMENT,
    OTHER_CHARGE;

    val isCommissionOrFee: Boolean
        get() = this == COMMISSION_OR_FEE || this == OTHER_CHARGE
}

data class ReceiptLineItem(
    val unitNumber: String,
    val description: String,
    val categoryKind: ReceiptLineCategoryKind,
    val dueAmount: Double,
    val paidAmount: Double,
    val remainingAmount: Double,
    val dueFormatted: String,
    val paidFormatted: String,
    val remainingFormatted: String
) {
    val isCommissionOrFee: Boolean
        get() = categoryKind.isCommissionOrFee
}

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

data class ResolvedReceiptContext(
    val tenant: TenantEntity?,
    val tenantPhone: String,
    val property: PropertyEntity?,
    val unit: UnitEntity?,
    val linkedUnits: List<UnitEntity>,
    val sequenceInfo: PaymentSequenceInfo?,
    val linkedInstallment: ScheduledInstallmentEntity?,
    val remainingBalanceAmount: Double,
    val activeEmployeeName: String
)

object ReceiptContextResolver {
    fun resolve(
        payment: PaymentEntity,
        tenants: List<TenantEntity>,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        payments: List<PaymentEntity>,
        scheduledInstallments: List<ScheduledInstallmentEntity>,
        sequenceResolution: PaymentSequenceResolution,
        userAccounts: List<UserAccountEntity>,
        ownerName: String,
        paymentCollections: List<PaymentCollectionTransactionEntity> = emptyList(),
        balanceResolution: BalanceResolutionResult? = null
    ): ResolvedReceiptContext {
        val resolvedBalances = balanceResolution ?: if (paymentCollections.isNotEmpty() || scheduledInstallments.isNotEmpty()) {
            PaymentClaimBalanceResolver.resolve(
                installments = scheduledInstallments,
                payments = payments,
                transactions = paymentCollections
            )
        } else {
            null
        }
        val tenant = payment.tenantId?.let { tid -> tenants.find { it.id == tid } }
        val property = payment.propertyId?.let { pid -> properties.find { it.id == pid } }
        val unit = payment.unitId?.let { uid -> units.find { it.id == uid } }
        val snapshotHasMultiUnits = payment.unitNumberSnapshot.contains("،") ||
            payment.unitNumberSnapshot.contains(",")
        val linkedUnits = when {
            unit != null && !snapshotHasMultiUnits -> listOf(unit)
            tenant != null && tenant.allUnitIds.isNotEmpty() -> {
                val matched = tenant.allUnitIds.mapNotNull { uid -> units.find { it.id == uid } }
                if (matched.isNotEmpty()) matched else listOfNotNull(unit)
            }
            else -> listOfNotNull(unit)
        }
        val sequenceInfo = sequenceResolution.sequenceForPayment(payment.id)
        val linkedInstallment = payment.installmentId?.let { iid ->
            scheduledInstallments.find { it.id == iid }
        }
        val sourceParentId = if (payment.sourceSystem == "PARTIAL_RECEIPT") {
            payment.sourceTaskId.toLongOrNull()
        } else null
        val remainingDebt = when {
            payment.statusEnum == PaymentStatus.REVERSED -> 0.0
            resolvedBalances != null && payment.installmentId != null -> {
                val ib = resolvedBalances.installmentBalanceFor(payment.installmentId)
                if (ib != null && !ib.isCancelled && !ib.isPendingReview) {
                    MoneyHalala.toDisplayDouble(ib.remainingHalalas.coerceAtLeast(0L))
                } else 0.0
            }
            resolvedBalances != null && payment.isUnpaidOpen -> {
                resolvedBalances.resolvedDisplayAmount(payment)
            }
            resolvedBalances != null && payment.statusEnum == PaymentStatus.PAID -> {
                val parentCb = sourceParentId?.let { resolvedBalances.claimBalanceFor(it) }
                if (parentCb != null) {
                    MoneyHalala.toDisplayDouble(parentCb.effectiveRemainingHalalas.coerceAtLeast(0L))
                } else {
                    payments
                        .filter { candidate ->
                            resolvedBalances.isCollectibleOpenClaim(candidate) && (
                                (sourceParentId != null && candidate.id == sourceParentId) ||
                                    (payment.receiptNumber.isNotBlank() &&
                                        candidate.tenantId == payment.tenantId &&
                                        candidate.categoryEnum == PaymentCategory.DEBT &&
                                        candidate.notes.contains(payment.receiptNumber))
                                )
                        }
                        .sumOf { resolvedBalances.resolvedDisplayAmount(it) }
                }
            }
            payment.installmentId != null -> payments
                .filter {
                    it.installmentId == payment.installmentId &&
                        it.isUnpaidOpen &&
                        (payment.statusEnum == PaymentStatus.PAID || it.id == payment.id)
                }
                .sumOf { it.amount }
            payment.statusEnum == PaymentStatus.PAID -> payments
                .filter { candidate ->
                    candidate.isUnpaidOpen && (
                        (sourceParentId != null && candidate.id == sourceParentId) ||
                            (payment.receiptNumber.isNotBlank() &&
                                candidate.tenantId == payment.tenantId &&
                                candidate.categoryEnum == PaymentCategory.DEBT &&
                                candidate.notes.contains(payment.receiptNumber))
                        )
                }
                .sumOf { it.amount }
            payment.isUnpaidOpen -> payment.amount.coerceAtLeast(0.0)
            else -> 0.0
        }
        val employee = userAccounts
            .firstOrNull { it.isCurrent }
            ?.fullName
            ?.trim()
            .orEmpty()
            .ifBlank { ownerName.trim() }
        return ResolvedReceiptContext(
            tenant = tenant,
            tenantPhone = tenant?.primaryPhone.orEmpty(),
            property = property,
            unit = unit,
            linkedUnits = linkedUnits,
            sequenceInfo = sequenceInfo,
            linkedInstallment = linkedInstallment,
            remainingBalanceAmount = remainingDebt,
            activeEmployeeName = employee
        )
    }
}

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
    val verificationHint: String,
    val contractNumber: String = "",
    val propertyName: String = "",
    val propertyAddress: String = "",
    val unitNumbersText: String = "",
    val unitDisplayLabel: String = "",
    val paymentLineItems: List<ReceiptLineItem> = emptyList(),
    val rentSubtotalFormatted: String = "",
    val commissionsAndFeesTotalFormatted: String = "",
    val hasSeparateCommissionsOrFees: Boolean = false,
    val isCommissionOrFeeReceipt: Boolean = false,
    val totalDueFormatted: String = "",
    val totalPaidFormatted: String = "",
    val totalRemainingTableFormatted: String = "",
    val hasTableRemainingColumn: Boolean = false
) {
    val hasPartiesData: Boolean
        get() = tenantName.isNotBlank() ||
            tenantPhone.isNotBlank() ||
            contractNumber.isNotBlank() ||
            propertyAndUnit.isNotBlank() ||
            propertyName.isNotBlank() ||
            propertyAddress.isNotBlank() ||
            unitDisplayLabel.isNotBlank()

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

    private val unifiedBatchRegex = Regex(
        """^(?:إيصال موحد لـ\s*\d+\s*سندات|Unified receipt for\s*\d+\s*items)\s*:\s*(.+)$"""
    )
    private val addedItemsRegex = Regex(
        """^(?:بنود مضافة|Added items)\s*:\s*(.+)$"""
    )
    private val partialSummaryRegex = Regex(
        """^(?:دفع(?:ة)?\s*جزئي(?:ة)?\s*[:|]?\s*الإجمالي|Partial payment\s*[:|]?\s*Total)\s*([0-9]+(?:[.,][0-9]+)*)\s*[•|]\s*(?:المدفوع|Paid)\s*([0-9]+(?:[.,][0-9]+)*)\s*[•|]\s*(?:المتبقي على السند|المتبقي مديونية|Remaining balance|Remaining debt)\s*([0-9]+(?:[.,][0-9]+)*)$"""
    )
    private val itemWithAmountRegex = Regex("""\+?\s*([^،,()]+?)\s*\(([0-9]+(?:[.,][0-9]+)?)\)""")

    private data class ParsedBatchNotes(
        val unifiedRefs: List<Pair<String, Double>>,
        val addedExtras: List<ExtraPaymentLineItem>,
        val partialTotal: Double?,
        val partialPaid: Double?,
        val partialRemaining: Double?,
        val remainingHumanNotes: String
    )

    private fun parseNum(raw: String): Double? =
        raw.trim().replace(",", "").toDoubleOrNull()

    private fun parseStructuredPaymentNotes(rawNotes: String): ParsedBatchNotes {
        if (rawNotes.isBlank()) {
            return ParsedBatchNotes(emptyList(), emptyList(), null, null, null, "")
        }
        val unifiedRefs = mutableListOf<Pair<String, Double>>()
        val addedExtras = mutableListOf<ExtraPaymentLineItem>()
        var partialTotal: Double? = null
        var partialPaid: Double? = null
        var partialRemaining: Double? = null
        val humanLines = mutableListOf<String>()

        rawNotes.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isBlank()) return@forEach

            val batchMatch = unifiedBatchRegex.matchEntire(trimmed)
            if (batchMatch != null) {
                val payload = batchMatch.groupValues[1]
                val found = itemWithAmountRegex.findAll(payload).mapNotNull { m ->
                    val ref = m.groupValues[1].trim()
                    val amt = parseNum(m.groupValues[2]) ?: return@mapNotNull null
                    if (ref.isNotBlank() && amt > 0.0) ref to amt else null
                }.toList()
                if (found.isNotEmpty()) {
                    unifiedRefs.addAll(found)
                    return@forEach
                }
            }

            val addedMatch = addedItemsRegex.matchEntire(trimmed)
            if (addedMatch != null) {
                val payload = addedMatch.groupValues[1]
                val found = itemWithAmountRegex.findAll(payload).mapNotNull { m ->
                    val title = m.groupValues[1].trim()
                    val amt = parseNum(m.groupValues[2]) ?: return@mapNotNull null
                    if (title.isNotBlank() && amt > 0.0) ExtraPaymentLineItem(title, amt) else null
                }.toList()
                if (found.isNotEmpty()) {
                    addedExtras.addAll(found)
                    return@forEach
                }
            }

            val normalizedForMatch = DocumentFormattingContext.toLatinDigits(trimmed)
            val partialMatch = partialSummaryRegex.matchEntire(normalizedForMatch)
            if (partialMatch != null) {
                val t = parseNum(partialMatch.groupValues[1])
                val p = parseNum(partialMatch.groupValues[2])
                val r = parseNum(partialMatch.groupValues[3])
                if (t != null && p != null && r != null) {
                    partialTotal = t
                    partialPaid = p
                    partialRemaining = r
                    return@forEach
                }
            }

            humanLines.add(trimmed)
        }

        return ParsedBatchNotes(
            unifiedRefs = unifiedRefs,
            addedExtras = addedExtras,
            partialTotal = partialTotal,
            partialPaid = partialPaid,
            partialRemaining = partialRemaining,
            remainingHumanNotes = humanLines.joinToString("\n").trim()
        )
    }

    private fun classifyKind(category: PaymentCategory): ReceiptLineCategoryKind = when (category) {
        PaymentCategory.RENT, PaymentCategory.ADVANCE -> ReceiptLineCategoryKind.RENT
        PaymentCategory.BROKERAGE_FEE, PaymentCategory.CANCELLATION_FEE -> ReceiptLineCategoryKind.COMMISSION_OR_FEE
        PaymentCategory.SECURITY_DEPOSIT -> ReceiptLineCategoryKind.SECURITY_DEPOSIT
        PaymentCategory.DEBT -> ReceiptLineCategoryKind.DEBT_SETTLEMENT
        PaymentCategory.OTHER_FEE -> ReceiptLineCategoryKind.OTHER_CHARGE
    }

    private fun classifyTextKind(title: String, fallback: ReceiptLineCategoryKind): ReceiptLineCategoryKind {
        val lower = title.lowercase(Locale.ROOT)
        return when {
            listOf("سعي", "عمولة", "وساطة", "سمسرة", "دلالة", "brokerage", "commission", "إلغاء", "فسخ", "جزائي", "cancellation", "termination", "penalty")
                .any { lower.contains(it) } -> ReceiptLineCategoryKind.COMMISSION_OR_FEE
            listOf("تأمين", "تامين", "deposit").any { lower.contains(it) } -> ReceiptLineCategoryKind.SECURITY_DEPOSIT
            listOf("مديونية", "debt", "arrears").any { lower.contains(it) } -> ReceiptLineCategoryKind.DEBT_SETTLEMENT
            listOf("إيجار", "ايجار", "أجرة", "دفعة", "rent").any { lower.contains(it) } -> ReceiptLineCategoryKind.RENT
            else -> fallback
        }
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0

    fun build(
        payment: PaymentEntity,
        settings: CompanySettings,
        sequenceInfo: PaymentSequenceInfo? = null,
        tenant: TenantEntity? = null,
        property: PropertyEntity? = null,
        unit: UnitEntity? = null,
        linkedUnits: List<UnitEntity> = emptyList(),
        linkedInstallment: ScheduledInstallmentEntity? = null,
        remainingBalanceAmount: Double = 0.0,
        activeEmployeeName: String = "",
        sourcePayments: List<PaymentEntity> = emptyList(),
        extraItems: List<ExtraPaymentLineItem> = emptyList(),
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
            PaymentStatus.REVERSED -> formatting.label("سند معكوس / مسترد", "Reversed Receipt")
        }

        val amount = payment.amount.coerceAtLeast(0.0)
        val amountFormatted = formatting.formatAmount(amount)
        val amountInWords = if (settings.receiptShowAmountInWords && amount > 0.0) {
            formatting.amountInWordsText(amount)
        } else {
            ""
        }

        // VAT must NEVER be added or calculated automatically unless explicitly enabled and rate > 0.
        // Refundable security deposits are always VAT-exempt, and per-tenant VAT overrides global defaults.
        val tenantVatMode = tenant?.vatMode ?: com.example.data.local.TenantVatMode.INHERIT
        val taxRate = when (tenantVatMode) {
            com.example.data.local.TenantVatMode.DISABLED -> 0.0
            com.example.data.local.TenantVatMode.ENABLED -> tenant?.effectiveVatRatePercent(settings.taxRatePercent) ?: 0.0
            com.example.data.local.TenantVatMode.INHERIT -> settings.taxRatePercent.coerceIn(0.0, 100.0)
        }
        val isVatActiveForReceipt = when (tenantVatMode) {
            com.example.data.local.TenantVatMode.DISABLED -> false
            com.example.data.local.TenantVatMode.ENABLED -> taxRate > 0.0
            com.example.data.local.TenantVatMode.INHERIT -> settings.receiptShowVatBreakdown && taxRate > 0.0
        }
        val isVatExempt = payment.categoryEnum == PaymentCategory.SECURITY_DEPOSIT
        val vatBreakdown = if (isVatActiveForReceipt && !isVatExempt) {
            val divisor = 1.0 + (taxRate / 100.0)
            val subtotal = round2(amount / divisor)
            val vatAmt = round2(amount - subtotal)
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

        // Strict installment numbering: unified "دفعة رقم X من Y" / "Payment #X of Y"
        // without duplicate formats or "قسط", and never fabricated for unlinked bonds.
        val canCarryInstallment = sequenceInfo != null ||
            PaymentBondClassifier.canCategoryCarryContractSequence(payment.categoryEnum, linkedInstallment)
        val rawInstallmentCode = when {
            !canCarryInstallment -> ""
            sequenceInfo != null && sequenceInfo.planSequence > 0 -> sequenceInfo.installmentCode()
            payment.installmentCode.isNotBlank() -> payment.installmentCode.trim()
            else -> ""
        }
        val installmentCodeDisplay = if (settings.receiptShowInstallmentNumber && rawInstallmentCode.isNotBlank()) {
            formatting.localizeDigits(rawInstallmentCode)
        } else {
            ""
        }
        val installmentLabel = if (settings.receiptShowInstallmentNumber && canCarryInstallment) {
            when {
                sequenceInfo != null && sequenceInfo.index > 0 -> {
                    val idxText = formatting.formatInt(sequenceInfo.index)
                    if (sequenceInfo.total > 0) {
                        val totText = formatting.formatInt(sequenceInfo.total)
                        formatting.label("دفعة رقم $idxText من $totText", "Payment #$idxText of $totText")
                    } else {
                        formatting.label("دفعة رقم $idxText", "Payment #$idxText")
                    }
                }
                rawInstallmentCode.isNotBlank() -> {
                    val parts = rawInstallmentCode.split("/").map { it.trim().toIntOrNull() }
                    val parsedIndex = if (parts.size == 2 && parts[1] != null && parts[1]!! > 0) {
                        parts[1]!!
                    } else null
                    if (parsedIndex != null) {
                        val idxText = formatting.formatInt(parsedIndex)
                        formatting.label("دفعة رقم $idxText", "Payment #$idxText")
                    } else {
                        formatting.label("دفعة رقم $installmentCodeDisplay", "Payment #$installmentCodeDisplay")
                    }
                }
                else -> ""
            }
        } else {
            ""
        }

        val isReversed = payment.statusEnum == PaymentStatus.REVERSED

        // Parse structured payment breakdown details cleanly (needed for partial summary fallback too)
        val parsedNotes = parseStructuredPaymentNotes(payment.notes)

        // Remaining balance for the contract installment / debt (never shown on a reversed receipt)
        val instRemaining = if (isReversed) {
            0.0
        } else {
            linkedInstallment?.let { inst ->
                val remHalalas = (inst.expectedHalalas - inst.collectedHalalas).coerceAtLeast(0L)
                MoneyHalala.toBigDecimalMajor(remHalalas).toDouble()
            } ?: 0.0
        }
        val noteRemaining = if (isReversed) {
            0.0
        } else {
            parsedNotes.partialRemaining?.coerceAtLeast(0.0) ?: 0.0
        }
        val effectiveRemaining = if (isReversed) {
            0.0
        } else {
            maxOf(remainingBalanceAmount.coerceAtLeast(0.0), instRemaining, noteRemaining)
        }
        val remainingFormatted = if (!isReversed && settings.receiptShowRemainingBalance && effectiveRemaining >= 0.01) {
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
        val resolvedContractNumber = tenant?.ejarContractNumber
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { formatting.localizeDigits(it) }
            .orEmpty()

        val resolvedPropName = if (settings.receiptShowUnitDetails) {
            payment.propertyNameSnapshot.trim()
                .ifBlank { property?.name?.trim().orEmpty() }
        } else ""
        val resolvedPropAddress = if (settings.receiptShowUnitDetails) {
            property?.effectiveLocation?.trim().orEmpty()
        } else ""

        val resolvedUnitNumbersRaw = if (settings.receiptShowUnitDetails) {
            val fromSnapshot = payment.unitNumberSnapshot.trim()
            val fromLinkedUnits = linkedUnits
                .map { it.unitNumber.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(formatting.label("، ", ", "))
            val fromSingleUnit = unit?.unitNumber?.trim().orEmpty()
            val chosen = when {
                fromSnapshot.isNotBlank() && (!fromSnapshot.contains("،") && !fromSnapshot.contains(",")) && linkedUnits.size > 1 && payment.unitId == null ->
                    fromLinkedUnits.ifBlank { fromSnapshot }
                fromSnapshot.isNotBlank() -> fromSnapshot
                fromLinkedUnits.isNotBlank() -> fromLinkedUnits
                else -> fromSingleUnit
            }
            chosen
        } else ""

        val localizedUnitNumbers = if (resolvedUnitNumbersRaw.isNotBlank()) {
            formatting.localizeDigits(resolvedUnitNumbersRaw)
        } else ""

        val isMultiUnitDisplay = resolvedUnitNumbersRaw.contains("،") ||
            resolvedUnitNumbersRaw.contains(",") ||
            resolvedUnitNumbersRaw.contains("•") ||
            linkedUnits.size > 1
        val unitDisplayLabel = if (localizedUnitNumbers.isNotBlank()) {
            if (isMultiUnitDisplay) {
                formatting.label("وحدات $localizedUnitNumbers", "Units $localizedUnitNumbers")
            } else {
                formatting.label("وحدة $localizedUnitNumbers", "Unit $localizedUnitNumbers")
            }
        } else ""

        val propertyAndUnit = if (settings.receiptShowUnitDetails) {
            listOfNotNull(
                resolvedPropName.takeIf { it.isNotBlank() },
                unitDisplayLabel.takeIf { it.isNotBlank() }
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

        val unitFallbackCell = localizedUnitNumbers.ifBlank { "—" }

        data class DraftLine(
            val unit: String,
            val desc: String,
            val kind: ReceiptLineCategoryKind,
            val due: Double
        )

        val draftLines = mutableListOf<DraftLine>()
        val cleanExplicitExtras = extraItems.filter { it.amount > 0.0 }
        val activeExtras = if (cleanExplicitExtras.isNotEmpty()) cleanExplicitExtras else parsedNotes.addedExtras

        if (sourcePayments.size > 1) {
            sourcePayments.forEach { src ->
                val srcUnit = src.unitNumberSnapshot.trim().ifBlank { resolvedUnitNumbersRaw }.let {
                    if (it.isNotBlank()) formatting.localizeDigits(it) else "—"
                }
                val refLabel = src.receiptNumber.trim().takeIf { it.isNotBlank() }?.let { formatting.localizeDigits(it) }
                val catLbl = formatting.paymentCategoryLabel(src.categoryEnum)
                val desc = if (refLabel != null) "$catLbl ($refLabel)" else catLbl
                draftLines += DraftLine(srcUnit, desc, classifyKind(src.categoryEnum), src.amount.coerceAtLeast(0.0))
            }
            activeExtras.forEach { ext ->
                draftLines += DraftLine(
                    unit = unitFallbackCell,
                    desc = ext.title.trim(),
                    kind = classifyTextKind(ext.title, ReceiptLineCategoryKind.OTHER_CHARGE),
                    due = ext.amount.coerceAtLeast(0.0)
                )
            }
        } else if (parsedNotes.unifiedRefs.isNotEmpty()) {
            parsedNotes.unifiedRefs.forEach { (ref, amt) ->
                val kind = classifyTextKind(ref, classifyKind(payment.categoryEnum))
                val desc = "${formatting.label("سند", "Ref")} ${formatting.localizeDigits(ref)}"
                draftLines += DraftLine(unitFallbackCell, desc, kind, amt.coerceAtLeast(0.0))
            }
            activeExtras.forEach { ext ->
                draftLines += DraftLine(
                    unit = unitFallbackCell,
                    desc = ext.title.trim(),
                    kind = classifyTextKind(ext.title, ReceiptLineCategoryKind.OTHER_CHARGE),
                    due = ext.amount.coerceAtLeast(0.0)
                )
            }
        } else if (activeExtras.isNotEmpty()) {
            val extrasSum = activeExtras.sumOf { it.amount.coerceAtLeast(0.0) }
            val knownTotal = parsedNotes.partialTotal?.takeIf { it >= amount } ?: maxOf(amount, extrasSum)
            val baseDue = round2((knownTotal - extrasSum).coerceAtLeast(0.0))
            val baseCat = formatting.paymentCategoryLabel(payment.categoryEnum)
            val baseDesc = if (installmentLabel.isNotBlank()) "$baseCat • $installmentLabel" else baseCat
            if (baseDue > 0.0) {
                draftLines += DraftLine(unitFallbackCell, baseDesc, classifyKind(payment.categoryEnum), baseDue)
            }
            activeExtras.forEach { ext ->
                draftLines += DraftLine(
                    unit = unitFallbackCell,
                    desc = ext.title.trim(),
                    kind = classifyTextKind(ext.title, ReceiptLineCategoryKind.OTHER_CHARGE),
                    due = ext.amount.coerceAtLeast(0.0)
                )
            }
        } else {
            val instExpected = linkedInstallment?.expectedHalalas?.takeIf { it > 0L }?.let {
                MoneyHalala.toBigDecimalMajor(it).toDouble()
            }
            val singleDue = when {
                parsedNotes.partialTotal != null && parsedNotes.partialTotal >= amount -> parsedNotes.partialTotal
                payment.statusEnum == PaymentStatus.PAID && instExpected != null && instExpected >= amount -> instExpected
                else -> amount
            }
            val catLbl = formatting.paymentCategoryLabel(payment.categoryEnum)
            val desc = if (installmentLabel.isNotBlank()) "$catLbl • $installmentLabel" else catLbl
            draftLines += DraftLine(unitFallbackCell, desc, classifyKind(payment.categoryEnum), singleDue)
        }

        // Allocate paid amount across lines accurately (FIFO)
        val totalDueRaw = round2(draftLines.sumOf { it.due })
        val totalPaidTarget = if (payment.statusEnum == PaymentStatus.PAID) amount else 0.0
        var remainingToAllocate = totalPaidTarget
        val paymentLineItems = draftLines.mapIndexed { idx, line ->
            val paidForLine = when {
                payment.statusEnum != PaymentStatus.PAID -> 0.0
                idx == draftLines.lastIndex -> round2(remainingToAllocate.coerceIn(0.0, line.due))
                else -> round2(minOf(line.due, remainingToAllocate))
            }
            remainingToAllocate = (remainingToAllocate - paidForLine).coerceAtLeast(0.0)
            val remForLine = if (isReversed) {
                0.0
            } else {
                round2((line.due - paidForLine).coerceAtLeast(0.0))
            }
            ReceiptLineItem(
                unitNumber = line.unit,
                description = line.desc,
                categoryKind = line.kind,
                dueAmount = line.due,
                paidAmount = paidForLine,
                remainingAmount = remForLine,
                dueFormatted = formatting.formatAmount(line.due),
                paidFormatted = formatting.formatAmount(paidForLine),
                remainingFormatted = if (!isReversed && remForLine >= 0.01) formatting.formatAmount(remForLine) else "—"
            )
        }

        val hasTableRemainingColumn = !isReversed && paymentLineItems.any { it.remainingAmount >= 0.01 }
        val totalRemainingTable = if (isReversed) 0.0 else round2(paymentLineItems.sumOf { it.remainingAmount })

        val rentSum = round2(
            paymentLineItems
                .filter { it.categoryKind == ReceiptLineCategoryKind.RENT || it.categoryKind == ReceiptLineCategoryKind.DEBT_SETTLEMENT }
                .sumOf { maxOf(it.paidAmount, it.dueAmount) }
        )
        val commissionsSum = round2(
            paymentLineItems
                .filter { it.isCommissionOrFee }
                .sumOf { maxOf(it.paidAmount, it.dueAmount) }
        )
        val isCommissionReceipt = payment.categoryEnum == PaymentCategory.BROKERAGE_FEE ||
            payment.categoryEnum == PaymentCategory.CANCELLATION_FEE
        val hasSeparateCommissionsOrFees = commissionsSum >= 0.01 &&
            (rentSum >= 0.01 || paymentLineItems.any { it.categoryKind == ReceiptLineCategoryKind.SECURITY_DEPOSIT })

        val notesText = if (settings.receiptShowNotes) {
            val hadStructuredData = parsedNotes.unifiedRefs.isNotEmpty() ||
                parsedNotes.addedExtras.isNotEmpty() ||
                parsedNotes.partialTotal != null
            if (hadStructuredData) parsedNotes.remainingHumanNotes else payment.notes.trim()
        } else ""
        val footerNote = settings.receiptFooterNote.trim()

        val qrPayload = buildString {
            append("AQARPLUS|")
            append("REC=").append(payment.receiptNumber.ifBlank { "ID${payment.id}" }).append("|")
            append("AMT=").append(String.format(Locale.US, "%.2f", amount))
            append(settings.currencyCode.ifBlank { "SAR" }).append("|")
            append("DT=").append(
                java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    .format(java.util.Date(payment.paidDateMillis ?: payment.dueDateMillis))
            )
            if (rawInstallmentCode.isNotBlank()) {
                append("|INST=").append(rawInstallmentCode)
            }
            if (resolvedContractNumber.isNotBlank()) {
                append("|CTR=").append(tenant?.ejarContractNumber?.trim().orEmpty())
            }
            if (resolvedTenantName.isNotBlank()) {
                append("|TEN=").append(resolvedTenantName.take(28))
            }
            if (settings.vatNumber.isNotBlank()) {
                append("|VAT=").append(settings.vatNumber.trim())
            }
        }
        val qrMatrix = QrCodeEncoder.encode(qrPayload)

        val totalDueToShow = if (abs(totalDueRaw - totalPaidTarget) >= 0.01 || paymentLineItems.size > 1) {
            formatting.formatAmount(totalDueRaw)
        } else ""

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
            categoryText = formatting.paymentCategoryLabel(payment.categoryEnum),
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
            ),
            contractNumber = resolvedContractNumber,
            propertyName = resolvedPropName,
            propertyAddress = resolvedPropAddress,
            unitNumbersText = localizedUnitNumbers,
            unitDisplayLabel = unitDisplayLabel,
            paymentLineItems = paymentLineItems,
            rentSubtotalFormatted = if (rentSum >= 0.01) formatting.formatAmount(rentSum) else "",
            commissionsAndFeesTotalFormatted = if (commissionsSum >= 0.01) formatting.formatAmount(commissionsSum) else "",
            hasSeparateCommissionsOrFees = hasSeparateCommissionsOrFees,
            isCommissionOrFeeReceipt = isCommissionReceipt,
            totalDueFormatted = totalDueToShow,
            totalPaidFormatted = formatting.formatAmount(totalPaidTarget),
            totalRemainingTableFormatted = if (totalRemainingTable >= 0.01) formatting.formatAmount(totalRemainingTable) else "",
            hasTableRemainingColumn = hasTableRemainingColumn
        )
    }

    fun buildSamplePreview(
        settings: CompanySettings,
        templateOverride: ReceiptTemplateType? = null,
        languageOverride: DocumentLanguage? = null
    ): ReceiptDocumentData {
        val now = System.currentTimeMillis()
        val isEn = languageOverride == DocumentLanguage.ENGLISH ||
            (languageOverride == null && settings.languageCode == "en")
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
            tenantNameSnapshot = if (isEn) "Fahad Al-Mansour" else "فهد بن عبدالعزيز المنصور",
            propertyId = 1L,
            propertyNameSnapshot = if (isEn) "Al-Nakheel Tower" else "برج النخيل السكني",
            unitId = 1L,
            unitNumberSnapshot = "302",
            category = PaymentCategory.RENT.name,
            amount = 2875.0,
            dueDateMillis = now - 86_400_000L * 2,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name,
            paymentMethod = com.example.data.local.PaymentMethod.BANK_TRANSFER.name,
            notes = if (isEn) "Quarterly partial settlement" else "سداد جزء من الدفعة المستحقة",
            scheduleId = 12L,
            installmentId = 24L,
            installmentCode = "12/2",
            issuedByName = settings.ownerName.ifBlank {
                if (isEn) "Khalid Al-Harbi" else "خالد الحربي"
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
                ejarContractNumber = "EJ-104928371",
                leaseStartMillis = now - 86_400_000L * 90,
                leaseEndMillis = now + 86_400_000L * 275,
                rentAmount = 3500.0
            ),
            property = PropertyEntity(
                id = 1L,
                name = samplePayment.propertyNameSnapshot,
                location = if (isEn) "Riyadh - Al Yasmin" else "الرياض - حي الياسمين",
                city = if (isEn) "Riyadh" else "الرياض",
                district = if (isEn) "Al Yasmin" else "حي الياسمين"
            ),
            unit = UnitEntity(
                id = 1L,
                propertyId = 1L,
                unitNumber = "302",
                floor = "3",
                rentAmount = 3500.0
            ),
            linkedInstallment = ScheduledInstallmentEntity(
                installmentKey = "INST-SAMPLE",
                scheduleId = 12L,
                scheduleKey = "SCH-12",
                tenantId = 1L,
                propertyId = 1L,
                unitId = 1L,
                tenantNameSnapshot = samplePayment.tenantNameSnapshot,
                periodIndex = 2,
                dueDateIso = "2026-04-01",
                dueDateMillis = samplePayment.dueDateMillis,
                periodStartMillis = samplePayment.dueDateMillis,
                periodEndMillis = samplePayment.dueDateMillis + 86_400_000L * 89,
                expectedHalalas = 350_000L,
                collectedHalalas = 287_500L
            ),
            remainingBalanceAmount = 625.0,
            activeEmployeeName = samplePayment.issuedByName,
            templateOverride = templateOverride,
            languageOverride = languageOverride
        )
    }
}
