package com.example.ui.components.receipts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptDocumentData
import com.example.domain.receipts.ReceiptSectionBlock
import com.example.domain.receipts.ReceiptTemplateType
import com.example.ui.theme.AppColors

@Composable
fun ReceiptTemplatePreviewCard(
    data: ReceiptDocumentData,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    val borderStroke = when (data.template) {
        ReceiptTemplateType.EXECUTIVE_BORDERED -> BorderStroke(2.dp, colors.primary)
        ReceiptTemplateType.MODERN_MINIMAL -> BorderStroke(1.dp, colors.border)
        ReceiptTemplateType.CLASSIC_EMERALD -> BorderStroke(1.2.dp, colors.primaryAccent.copy(alpha = 0.55f))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = borderStroke,
        modifier = modifier
            .fillMaxWidth()
            .testTag("receipt_template_preview_card_${data.template.key}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            data.sectionOrder.forEach { section ->
                when (section) {
                    ReceiptSectionBlock.HEADER_BRANDING -> {
                        val isMinimal = data.template == ReceiptTemplateType.MODERN_MINIMAL
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isMinimal) colors.canvasBg else colors.primary,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = data.officeName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isMinimal) colors.textPrimary else colors.onPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val voucherLabel = when (data.documentLanguage) {
                                        DocumentLanguage.BILINGUAL -> "سند قبض مالي / Payment Receipt"
                                        DocumentLanguage.ENGLISH -> "Payment Receipt"
                                        DocumentLanguage.ARABIC -> "سند قبض مالي"
                                    }
                                    Text(
                                        text = voucherLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMinimal) colors.textMuted else colors.onPrimary.copy(alpha = 0.86f)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Verified,
                                    contentDescription = null,
                                    tint = if (isMinimal) colors.primaryAccent else colors.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    ReceiptSectionBlock.AMOUNT_HIGHLIGHT -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.primaryAccent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "#${data.receiptNumber}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent
                                    )
                                    Text(
                                        text = data.statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (data.isPaid) colors.successText else colors.amberText
                                    )
                                }
                                Text(
                                    text = data.formattedAmount,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.textPrimary
                                )
                                if (data.showAmountInWords) {
                                    Text(
                                        text = data.amountInWords,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                            }
                        }
                    }

                    ReceiptSectionBlock.PARTIES_AND_PROPERTY -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            PreviewMetaRow(label(data.documentLanguage, "المستأجر", "Tenant"), data.tenantName)
                            if (data.showTenantPhone) {
                                PreviewMetaRow(label(data.documentLanguage, "الجوال", "Phone"), data.tenantPhone)
                            }
                            if (data.showUnitDetails) {
                                PreviewMetaRow(
                                    label(data.documentLanguage, "العقار والوحدة", "Property / Unit"),
                                    "${data.propertyName} • ${data.unitLabel}"
                                )
                            }
                            PreviewMetaRow(label(data.documentLanguage, "تاريخ السداد", "Paid Date"), data.paidDateFormatted)
                        }
                    }

                    ReceiptSectionBlock.PAYMENT_BREAKDOWN -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            PreviewMetaRow(label(data.documentLanguage, "البند", "Category"), data.categoryLabel)
                            if (data.showPaymentMethod) {
                                PreviewMetaRow(label(data.documentLanguage, "طريقة الدفع", "Method"), data.paymentMethodLabel)
                            }
                            if (data.showVatBreakdown) {
                                PreviewMetaRow(label(data.documentLanguage, "قبل الضريبة", "Subtotal"), data.subtotalFormatted)
                                PreviewMetaRow(
                                    label(data.documentLanguage, "ضريبة (${data.vatPercentLabel})", "VAT (${data.vatPercentLabel})"),
                                    data.vatFormatted
                                )
                            }
                        }
                    }

                    ReceiptSectionBlock.INSTALLMENT_AND_BALANCE -> {
                        if (data.showInstallmentNumber || data.showRemainingBalance || data.showIssuedBy) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (data.showInstallmentNumber) {
                                    PreviewMetaRow(label(data.documentLanguage, "الدفعة", "Installment"), data.installmentLabel)
                                }
                                if (data.showRemainingBalance) {
                                    PreviewMetaRow(label(data.documentLanguage, "المتبقي", "Balance Due"), data.remainingBalanceFormatted)
                                }
                                if (data.showIssuedBy) {
                                    PreviewMetaRow(label(data.documentLanguage, "المحرر", "Issued By"), data.issuedByName)
                                }
                            }
                        }
                    }

                    ReceiptSectionBlock.NOTES_AND_FOOTER -> {
                        if (data.showNotes && (data.notes.isNotBlank() || data.footerNote.isNotBlank())) {
                            HorizontalDivider(color = colors.border)
                            if (data.notes.isNotBlank()) {
                                Text(
                                    text = data.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }
                            if (data.footerNote.isNotBlank()) {
                                Text(
                                    text = data.footerNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }

                    ReceiptSectionBlock.QR_AND_SIGNATURES -> {
                        if (data.showQrCode || data.showSignature) {
                            HorizontalDivider(color = colors.border)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (data.showSignature) {
                                    Text(
                                        text = label(data.documentLanguage, "توقيع المحصل والختم", "Collector Signature"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(1.dp))
                                }
                                if (data.showQrCode) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.primaryAccent.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QrCode2,
                                            contentDescription = "QR",
                                            tint = colors.primaryAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewMetaRow(label: String, value: String) {
    val colors = AppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun label(docLang: DocumentLanguage, ar: String, en: String): String = when (docLang) {
    DocumentLanguage.BILINGUAL -> "$ar / $en"
    DocumentLanguage.ENGLISH -> en
    DocumentLanguage.ARABIC -> ar
}
