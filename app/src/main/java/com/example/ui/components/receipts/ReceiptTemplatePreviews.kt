package com.example.ui.components.receipts

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.domain.receipts.QrCodeMatrix
import com.example.domain.receipts.ReceiptDocumentData
import com.example.domain.receipts.ReceiptSectionBlock
import com.example.domain.receipts.ReceiptTemplateType
import java.io.File

@Composable
fun ReceiptTemplatePreviewCard(
    data: ReceiptDocumentData,
    modifier: Modifier = Modifier
) {
    val direction = if (data.formatting.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        when (data.templateType) {
            ReceiptTemplateType.EXECUTIVE_PROFESSIONAL ->
                ExecutiveProfessionalReceiptPreview(data = data, modifier = modifier)
            ReceiptTemplateType.MODERN_FINANCIAL ->
                ModernFinancialReceiptPreview(data = data, modifier = modifier)
            ReceiptTemplateType.MOBILE_VERTICAL ->
                MobileVerticalReceiptPreview(data = data, modifier = modifier)
        }
    }
}

@Composable
private fun ReceiptQrCodeCanvas(
    matrix: QrCodeMatrix,
    sizeDp: Dp = 74.dp,
    darkColor: Color = Color(0xFF0F172A),
    lightColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(sizeDp),
        shape = RoundedCornerShape(8.dp),
        color = lightColor,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Canvas(modifier = Modifier.padding(6.dp)) {
            val dim = matrix.size.coerceAtLeast(1)
            val cell = minOf(size.width, size.height) / dim.toFloat()
            val offsetX = (size.width - cell * dim) / 2f
            val offsetY = (size.height - cell * dim) / 2f
            drawRect(color = lightColor)
            for (r in 0 until dim) {
                for (c in 0 until dim) {
                    if (matrix.isDark(c, r)) {
                        drawRect(
                            color = darkColor,
                            topLeft = Offset(offsetX + c * cell, offsetY + r * cell),
                            size = Size(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptLogoThumbnail(
    logoPath: String,
    sizeDp: Dp = 44.dp,
    monogram: String,
    tintBg: Color,
    tintFg: Color
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = with(density) { (sizeDp * 2).roundToPx().coerceAtLeast(96) }
    val bitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = logoPath,
        key2 = targetPx,
        key3 = context
    ) {
        value = if (logoPath.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val model = com.example.storage.FileOptimizationEngine.resolveDisplayImageModel(
                        context = context,
                        path = logoPath,
                        preferThumbnail = true
                    )
                    when (model) {
                        is File -> decodeSampledBitmapFile(model, targetPx)?.asImageBitmap()
                        else -> {
                            val bytes = com.example.storage.LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(File(logoPath))
                            if (bytes != null && bytes.isNotEmpty()) {
                                decodeSampledBitmapBytes(bytes, targetPx)?.asImageBitmap()
                            } else {
                                null
                            }
                        }
                    }
                }.getOrNull()
            }
        }
    }
    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = monogram,
            modifier = Modifier
                .size(sizeDp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White),
            contentScale = ContentScale.Crop
        )
    } else {
        Surface(
            modifier = Modifier.size(sizeDp),
            shape = RoundedCornerShape(10.dp),
            color = tintBg
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = monogram.take(2).uppercase(),
                    color = tintFg,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

// =====================================================================
// TEMPLATE 1: EXECUTIVE PROFESSIONAL (Formal Double-Framed Voucher)
// =====================================================================
@Composable
private fun ExecutiveProfessionalReceiptPreview(
    data: ReceiptDocumentData,
    modifier: Modifier = Modifier
) {
    val slateDark = Color(0xFF1E293B)
    val goldAccent = Color(0xFFB45309)
    val parchmentBg = Color(0xFFFFFDF9)
    val warmGoldFill = Color(0xFFFEF3C7)
    val f = data.formatting

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("receipt_preview_EXECUTIVE_PROFESSIONAL"),
        shape = RoundedCornerShape(14.dp),
        color = parchmentBg,
        border = BorderStroke(2.dp, slateDark),
        shadowElevation = 3.dp
    ) {
        Box(
            modifier = Modifier
                .padding(5.dp)
                .border(1.dp, goldAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                data.orderedSections.forEach { section ->
                    when (section) {
                        ReceiptSectionBlock.HEADER_BRANDING -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (data.showLogo) {
                                            ReceiptLogoThumbnail(
                                                logoPath = data.logoPath,
                                                sizeDp = 46.dp,
                                                monogram = data.officeName,
                                                tintBg = slateDark,
                                                tintFg = warmGoldFill
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = data.officeName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = slateDark,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = listOfNotNull(
                                                data.crNumber.takeIf { it.isNotBlank() }?.let { "${f.label("س.ت", "CR")}: $it" },
                                                data.vatNumber.takeIf { it.isNotBlank() }?.let { "${f.label("ر.ض", "VAT")}: $it" },
                                                data.officePhone.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFF475569)
                                                )
                                            }
                                            if (data.officeAddress.isNotBlank()) {
                                                Text(
                                                    text = data.officeAddress,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFF64748B)
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = slateDark
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = data.receiptTitle,
                                                color = warmGoldFill,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = data.receiptNumber,
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 1.5.dp, color = goldAccent.copy(alpha = 0.55f))
                            }
                        }

                        ReceiptSectionBlock.AMOUNT_HIGHLIGHT -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, goldAccent.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = f.label("المبلغ المستلم", "VOUCHER AMOUNT"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = goldAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = data.amountFormatted,
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = slateDark
                                            )
                                        }
                                        StatusBadgeChip(data.statusText, data.isPaid, data.isOverdue)
                                    }
                                    if (data.amountInWords.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = warmGoldFill.copy(alpha = 0.55f)
                                        ) {
                                            Text(
                                                text = "${f.label("فقط وقدره:", "Amount in Words:")} ${data.amountInWords}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color(0xFF78350F),
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ReceiptSectionBlock.PARTIES_AND_PROPERTY -> if (data.hasPartiesData) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (data.tenantName.isNotBlank()) {
                                        KeyValueLedgerRow(
                                            label = f.label("المستأجر / الدافع", "Received From"),
                                            value = data.tenantName,
                                            valueColor = slateDark
                                        )
                                    }
                                    if (data.tenantPhone.isNotBlank()) {
                                        KeyValueLedgerRow(
                                            label = f.label("رقم الجوال", "Phone"),
                                            value = data.tenantPhone,
                                            valueColor = slateDark
                                        )
                                    }
                                    if (data.contractNumber.isNotBlank()) {
                                        KeyValueLedgerRow(
                                            label = f.label("رقم العقد", "Contract No."),
                                            value = data.contractNumber,
                                            valueColor = slateDark
                                        )
                                    }
                                    val propText = listOfNotNull(
                                        data.propertyName.takeIf { it.isNotBlank() },
                                        data.propertyAddress.takeIf { it.isNotBlank() }
                                    ).joinToString(" — ")
                                    if (propText.isNotBlank()) {
                                        KeyValueLedgerRow(
                                            label = f.label("العقار والعنوان", "Property & Address"),
                                            value = propText,
                                            valueColor = slateDark
                                        )
                                    }
                                    if (data.unitNumbersText.isNotBlank()) {
                                        KeyValueLedgerRow(
                                            label = f.label("الوحدة / الوحدات", "Unit(s)"),
                                            value = data.unitNumbersText,
                                            valueColor = slateDark
                                        )
                                    }
                                }
                            }
                        }

                        ReceiptSectionBlock.PAYMENT_BREAKDOWN -> {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    KeyValueLedgerRow(
                                        label = f.label("بيان السند", "Category"),
                                        value = data.categoryText,
                                        valueColor = slateDark
                                    )
                                    if (data.paymentMethodText.isNotBlank()) {
                                        KeyValueLedgerRow(
                                            label = f.label("طريقة التحصيل", "Method"),
                                            value = data.paymentMethodText,
                                            valueColor = slateDark
                                        )
                                    }
                                    KeyValueLedgerRow(
                                        label = f.label("تاريخ الاستحقاق", "Due Date"),
                                        value = data.dueDateText,
                                        valueColor = slateDark
                                    )
                                    if (data.paymentDateText.isNotBlank()) {
                                        KeyValueLedgerRow(
                                            label = f.label("تاريخ التحصيل", "Paid Date"),
                                            value = data.paymentDateText,
                                            valueColor = slateDark
                                        )
                                    }
                                    if (data.issuedByName.isNotBlank()) {
                                        KeyValueLedgerRow(
                                            label = f.label("الموظف / المُصدر", "Issued By"),
                                            value = data.issuedByName,
                                            valueColor = slateDark
                                        )
                                    }
                                    if (data.paymentLineItems.isNotEmpty()) {
                                        HorizontalDivider(color = Color(0xFFE2E8F0))
                                        ReceiptBreakdownTableSection(
                                            data = data,
                                            accentColor = goldAccent,
                                            headerBg = Color(0xFFF8FAFC)
                                        )
                                    }
                                    data.vatBreakdown?.let { vat ->
                                        HorizontalDivider(color = Color(0xFFE2E8F0))
                                        KeyValueLedgerRow(vat.subtotalLabel, vat.subtotalFormatted, slateDark)
                                        KeyValueLedgerRow(vat.vatRateLabel, vat.vatAmountFormatted, slateDark)
                                    }
                                }
                            }
                        }

                        ReceiptSectionBlock.INSTALLMENT_AND_BALANCE -> if (data.hasInstallmentOrBalanceData) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (data.installmentLabel.isNotBlank()) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFEEF2FF),
                                        border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                                    ) {
                                        Text(
                                            text = data.installmentLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF3730A3),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                                if (data.remainingBalanceFormatted.isNotBlank()) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFFF7ED),
                                        border = BorderStroke(1.dp, Color(0xFFFED7AA))
                                    ) {
                                        Text(
                                            text = "${f.label("المتبقي:", "Balance:")} ${data.remainingBalanceFormatted}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF9A3412),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }

                        ReceiptSectionBlock.NOTES_AND_FOOTER -> if (data.hasNotesOrFooterData) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (data.notesText.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                    ) {
                                        Text(
                                            text = "${f.label("ملاحظات:", "Notes:")} ${data.notesText}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF334155),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp)
                                        )
                                    }
                                }
                                if (data.footerNote.isNotBlank()) {
                                    Text(
                                        text = data.footerNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF64748B),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        ReceiptSectionBlock.QR_AND_SIGNATURES -> if (data.showQrCode || data.showSignature) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                if (data.showSignature) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        SignatureLineBox(
                                            title = f.label("توقيع المُحصل", "Collector Signature"),
                                            subtitle = data.issuedByName.ifBlank { data.officeName },
                                            modifier = Modifier.weight(1f)
                                        )
                                        SignatureLineBox(
                                            title = f.label("الختم الرسمي", "Official Stamp"),
                                            subtitle = f.label("معتمد إلكترونياً", "Verified"),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                if (data.showQrCode) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        ReceiptQrCodeCanvas(matrix = data.qrMatrix, sizeDp = 64.dp, darkColor = slateDark)
                                        Text(
                                            text = f.label("تحقق QR", "Verify"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF64748B)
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

// =====================================================================
// TEMPLATE 2: MODERN FINANCIAL (Contemporary SaaS / Fintech Hero Card)
// =====================================================================
@Composable
private fun ModernFinancialReceiptPreview(
    data: ReceiptDocumentData,
    modifier: Modifier = Modifier
) {
    val emeraldDark = Color(0xFF065F46)
    val emeraldVibrant = Color(0xFF059669)
    val f = data.formatting

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("receipt_preview_MODERN_FINANCIAL"),
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFD1FAE5)),
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            data.orderedSections.forEach { section ->
                when (section) {
                    ReceiptSectionBlock.HEADER_BRANDING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (data.showLogo) {
                                    ReceiptLogoThumbnail(
                                        logoPath = data.logoPath,
                                        sizeDp = 42.dp,
                                        monogram = data.officeName,
                                        tintBg = Color(0xFFECFDF5),
                                        tintFg = emeraldDark
                                    )
                                }
                                Column {
                                    Text(
                                        text = data.officeName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        data.officePhone.takeIf { it.isNotBlank() },
                                        data.vatNumber.takeIf { it.isNotBlank() }?.let { "${f.label("ضريبي", "VAT")}: $it" }
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                            }
                            StatusBadgeChip(data.statusText, data.isPaid, data.isOverdue)
                        }
                    }

                    ReceiptSectionBlock.AMOUNT_HIGHLIGHT -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(emeraldDark, emeraldVibrant)
                                    )
                                )
                                .padding(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = data.receiptTitle,
                                        color = Color(0xFFD1FAE5),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = Color.White.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = data.receiptNumber,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = data.amountFormatted,
                                    color = Color.White,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (data.amountInWords.isNotBlank()) {
                                    Text(
                                        text = data.amountInWords,
                                        color = Color(0xFFECFDF5),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    ReceiptSectionBlock.PARTIES_AND_PROPERTY -> if (data.hasPartiesData) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (data.tenantName.isNotBlank() || data.tenantPhone.isNotBlank() || data.contractNumber.isNotBlank()) {
                                val sec = listOfNotNull(
                                    data.tenantPhone.takeIf { it.isNotBlank() },
                                    data.contractNumber.takeIf { it.isNotBlank() }?.let { "${f.label("عقد", "Contract")}: $it" }
                                ).joinToString(" • ")
                                ModularInfoTile(
                                    title = f.label("المستأجر والعقد", "Tenant & Contract"),
                                    primary = data.tenantName.ifBlank { data.contractNumber },
                                    secondary = if (data.tenantName.isNotBlank()) sec else data.tenantPhone,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (data.propertyAndUnit.isNotBlank() || data.propertyAddress.isNotBlank()) {
                                ModularInfoTile(
                                    title = f.label("الوحدة والعقار", "Property & Unit"),
                                    primary = data.propertyAndUnit.ifBlank { data.propertyAddress },
                                    secondary = if (data.propertyAndUnit.isNotBlank()) data.propertyAddress else "",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    ReceiptSectionBlock.PAYMENT_BREAKDOWN -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ModularInfoTile(
                                    title = f.label("الفئة والوسيلة", "Category & Method"),
                                    primary = data.categoryText,
                                    secondary = data.paymentMethodText,
                                    modifier = Modifier.weight(1f)
                                )
                                ModularInfoTile(
                                    title = f.label("التاريخ", "Date"),
                                    primary = data.paymentDateText.ifBlank { data.dueDateText },
                                    secondary = if (data.paymentDateText.isNotBlank()) {
                                        "${f.label("الاستحقاق:", "Due:")} ${data.dueDateText}"
                                    } else "",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (data.paymentLineItems.isNotEmpty() || data.issuedByName.isNotBlank() || data.vatBreakdown != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (data.paymentLineItems.isNotEmpty()) {
                                            ReceiptBreakdownTableSection(
                                                data = data,
                                                accentColor = emeraldDark,
                                                headerBg = Color(0xFFECFDF5)
                                            )
                                        }
                                        data.vatBreakdown?.let { vat ->
                                            HorizontalDivider(color = Color(0xFFE2E8F0))
                                            KeyValueLedgerRow(vat.subtotalLabel, vat.subtotalFormatted, Color(0xFF0F172A))
                                            KeyValueLedgerRow(vat.vatRateLabel, vat.vatAmountFormatted, Color(0xFF0F172A))
                                        }
                                        if (data.issuedByName.isNotBlank()) {
                                            KeyValueLedgerRow(
                                                label = f.label("أصدره", "Issued By"),
                                                value = data.issuedByName,
                                                valueColor = Color(0xFF0F172A)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ReceiptSectionBlock.INSTALLMENT_AND_BALANCE -> if (data.hasInstallmentOrBalanceData) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF0FDF4),
                            border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (data.installmentLabel.isNotBlank()) {
                                    Text(
                                        text = data.installmentLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = emeraldDark
                                    )
                                }
                                if (data.remainingBalanceFormatted.isNotBlank()) {
                                    Text(
                                        text = "${f.label("الرصيد المتبقي:", "Remaining:")} ${data.remainingBalanceFormatted}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB45309)
                                    )
                                }
                            }
                        }
                    }

                    ReceiptSectionBlock.NOTES_AND_FOOTER -> if (data.hasNotesOrFooterData) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (data.notesText.isNotBlank()) {
                                Text(
                                    text = "${f.label("ملاحظات:", "Notes:")} ${data.notesText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            }
                            if (data.footerNote.isNotBlank()) {
                                Text(
                                    text = data.footerNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }

                    ReceiptSectionBlock.QR_AND_SIGNATURES -> if (data.showQrCode || data.showSignature) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (data.showQrCode) {
                                    ReceiptQrCodeCanvas(matrix = data.qrMatrix, sizeDp = 62.dp, darkColor = emeraldDark)
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = data.verificationHint,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF0F172A)
                                    )
                                    if (data.showSignature) {
                                        Text(
                                            text = "${f.label("التوقيع المعتمد:", "Authorized:")} ${data.issuedByName.ifBlank { data.officeName }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF64748B)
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

// =====================================================================
// TEMPLATE 3: MOBILE VERTICAL (Centered Mobile / WhatsApp Ticket Card)
// =====================================================================
@Composable
private fun MobileVerticalReceiptPreview(
    data: ReceiptDocumentData,
    modifier: Modifier = Modifier
) {
    val tealAccent = Color(0xFF0F766E)
    val f = data.formatting

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("receipt_preview_MOBILE_VERTICAL"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
            shadowElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                data.orderedSections.forEach { section ->
                    when (section) {
                        ReceiptSectionBlock.HEADER_BRANDING -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (data.showLogo) {
                                    ReceiptLogoThumbnail(
                                        logoPath = data.logoPath,
                                        sizeDp = 48.dp,
                                        monogram = data.officeName,
                                        tintBg = tealAccent.copy(alpha = 0.12f),
                                        tintFg = tealAccent
                                    )
                                }
                                Text(
                                    text = data.officeName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "${data.receiptTitle} • ${data.receiptNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tealAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        ReceiptSectionBlock.AMOUNT_HIGHLIGHT -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                StatusBadgeChip(data.statusText, data.isPaid, data.isOverdue)
                                Text(
                                    text = data.amountFormatted,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A),
                                    textAlign = TextAlign.Center
                                )
                                if (data.amountInWords.isNotBlank()) {
                                    Text(
                                        text = data.amountInWords,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF475569),
                                        textAlign = TextAlign.Center
                                    )
                                }
                                TicketPerforatedDivider()
                            }
                        }

                        ReceiptSectionBlock.PARTIES_AND_PROPERTY -> if (data.hasPartiesData) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (data.tenantName.isNotBlank()) {
                                    KeyValueLedgerRow(f.label("المستأجر", "Tenant"), data.tenantName, Color(0xFF0F172A))
                                }
                                if (data.tenantPhone.isNotBlank()) {
                                    KeyValueLedgerRow(f.label("الجوال", "Phone"), data.tenantPhone, Color(0xFF0F172A))
                                }
                                if (data.contractNumber.isNotBlank()) {
                                    KeyValueLedgerRow(f.label("رقم العقد", "Contract"), data.contractNumber, Color(0xFF0F172A))
                                }
                                val propText = listOfNotNull(
                                    data.propertyName.takeIf { it.isNotBlank() },
                                    data.propertyAddress.takeIf { it.isNotBlank() }
                                ).joinToString(" — ")
                                if (propText.isNotBlank()) {
                                    KeyValueLedgerRow(f.label("العقار", "Property"), propText, Color(0xFF0F172A))
                                }
                                if (data.unitNumbersText.isNotBlank()) {
                                    KeyValueLedgerRow(f.label("الوحدة", "Unit(s)"), data.unitNumbersText, Color(0xFF0F172A))
                                }
                            }
                        }

                        ReceiptSectionBlock.PAYMENT_BREAKDOWN -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                KeyValueLedgerRow(f.label("البيان", "Item"), data.categoryText, Color(0xFF0F172A))
                                if (data.paymentMethodText.isNotBlank()) {
                                    KeyValueLedgerRow(f.label("الدفع", "Method"), data.paymentMethodText, Color(0xFF0F172A))
                                }
                                KeyValueLedgerRow(
                                    label = f.label("التاريخ", "Date"),
                                    value = data.paymentDateText.ifBlank { data.dueDateText },
                                    valueColor = Color(0xFF0F172A)
                                )
                                if (data.paymentLineItems.isNotEmpty()) {
                                    HorizontalDivider(color = Color(0xFFE2E8F0))
                                    ReceiptBreakdownTableSection(
                                        data = data,
                                        accentColor = tealAccent,
                                        headerBg = Color(0xFFF0FDFA),
                                        compact = true
                                    )
                                }
                                data.vatBreakdown?.let { vat ->
                                    KeyValueLedgerRow(vat.subtotalLabel, vat.subtotalFormatted, Color(0xFF0F172A))
                                    KeyValueLedgerRow(vat.vatRateLabel, vat.vatAmountFormatted, Color(0xFF0F172A))
                                }
                                if (data.issuedByName.isNotBlank()) {
                                    KeyValueLedgerRow(f.label("المُصدر", "Issued By"), data.issuedByName, Color(0xFF0F172A))
                                }
                            }
                        }

                        ReceiptSectionBlock.INSTALLMENT_AND_BALANCE -> if (data.hasInstallmentOrBalanceData) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (data.installmentLabel.isNotBlank()) {
                                    KeyValueLedgerRow(
                                        label = f.label("الدفعة", "Payment"),
                                        value = data.installmentLabel,
                                        valueColor = tealAccent
                                    )
                                }
                                if (data.remainingBalanceFormatted.isNotBlank()) {
                                    KeyValueLedgerRow(
                                        label = f.label("المتبقي", "Remaining"),
                                        value = data.remainingBalanceFormatted,
                                        valueColor = Color(0xFFB45309)
                                    )
                                }
                            }
                        }

                        ReceiptSectionBlock.NOTES_AND_FOOTER -> if (data.hasNotesOrFooterData) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (data.notesText.isNotBlank()) {
                                    Text(
                                        text = data.notesText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF475569),
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (data.footerNote.isNotBlank()) {
                                    Text(
                                        text = data.footerNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF64748B),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        ReceiptSectionBlock.QR_AND_SIGNATURES -> if (data.showQrCode) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ReceiptQrCodeCanvas(matrix = data.qrMatrix, sizeDp = 76.dp, darkColor = tealAccent)
                                Text(
                                    text = data.verificationHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF64748B),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketPerforatedDivider() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Color(0xFFE2E8F0))
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(2.dp)
                .padding(horizontal = 4.dp)
        ) {
            drawLine(
                color = Color(0xFFCBD5E1),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        }
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Color(0xFFE2E8F0))
        )
    }
}

@Composable
private fun StatusBadgeChip(
    text: String,
    isPaid: Boolean,
    isOverdue: Boolean
) {
    val bg = when {
        isPaid -> Color(0xFFDCFCE7)
        isOverdue -> Color(0xFFFEE2E2)
        else -> Color(0xFFFEF3C7)
    }
    val fg = when {
        isPaid -> Color(0xFF166534)
        isOverdue -> Color(0xFF991B1B)
        else -> Color(0xFF92400E)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun KeyValueLedgerRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFF64748B),
            modifier = Modifier.weight(0.45f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun ModularInfoTile(
    title: String,
    primary: String,
    secondary: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(
            modifier = Modifier.padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B)
            )
            if (primary.isNotBlank()) {
                Text(
                    text = primary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (secondary.isNotBlank()) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF475569)
                )
            }
        }
    }
}

@Composable
private fun SignatureLineBox(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF64748B)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            HorizontalDivider(thickness = 1.dp, color = Color(0xFF94A3B8))
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF334155),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReceiptBreakdownTableSection(
    data: ReceiptDocumentData,
    accentColor: Color,
    headerBg: Color,
    compact: Boolean = false
) {
    val f = data.formatting
    val hasRem = data.hasTableRemainingColumn
    val fontSize = if (compact) 10.sp else 11.sp
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = headerBg
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = f.label("الوحدة", "Unit"),
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.weight(0.16f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = f.label("البيان", "Item"),
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.weight(if (hasRem) 0.34f else 0.44f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = f.label("المستحق", "Due"),
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(if (hasRem) 0.17f else 0.20f),
                    maxLines = 1
                )
                Text(
                    text = f.label("المدفوع", "Paid"),
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(if (hasRem) 0.17f else 0.20f),
                    maxLines = 1
                )
                if (hasRem) {
                    Text(
                        text = f.label("المتبقي", "Rem."),
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFB45309),
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.16f),
                        maxLines = 1
                    )
                }
            }
        }

        data.paymentLineItems.forEachIndexed { idx, line ->
            val rowBg = if (line.isCommissionOrFee) Color(0xFFFFFBEB) else Color.Transparent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(rowBg)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = line.unitNumber,
                    fontSize = fontSize,
                    color = Color(0xFF334155),
                    modifier = Modifier.weight(0.16f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = line.description,
                    fontSize = fontSize,
                    fontWeight = if (line.isCommissionOrFee) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (line.isCommissionOrFee) Color(0xFF92400E) else Color(0xFF0F172A),
                    modifier = Modifier.weight(if (hasRem) 0.34f else 0.44f)
                )
                Text(
                    text = line.dueFormatted,
                    fontSize = fontSize,
                    color = Color(0xFF334155),
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(if (hasRem) 0.17f else 0.20f)
                )
                Text(
                    text = line.paidFormatted,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(if (hasRem) 0.17f else 0.20f)
                )
                if (hasRem) {
                    Text(
                        text = line.remainingFormatted,
                        fontSize = fontSize,
                        fontWeight = if (line.remainingAmount >= 0.01) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (line.remainingAmount >= 0.01) Color(0xFFB45309) else Color(0xFF94A3B8),
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.16f)
                    )
                }
            }
            if (idx < data.paymentLineItems.lastIndex) {
                HorizontalDivider(color = Color(0xFFF1F5F9))
            }
        }

        if (data.hasSeparateCommissionsOrFees) {
            HorizontalDivider(color = Color(0xFFE2E8F0))
            KeyValueLedgerRow(
                label = f.label("إجمالي الإيجار", "Rent Subtotal"),
                value = data.rentSubtotalFormatted,
                valueColor = Color(0xFF0F172A)
            )
            KeyValueLedgerRow(
                label = f.label("العمولات والرسوم (منفصلة)", "Commissions & Fees (Separate)"),
                value = data.commissionsAndFeesTotalFormatted,
                valueColor = Color(0xFF92400E)
            )
        } else if (data.isCommissionOrFeeReceipt) {
            KeyValueLedgerRow(
                label = f.label("تصنيف البند", "Classification"),
                value = f.label("عمولات ورسوم (منفصل عن الإيجار)", "Commissions & Fees (Separate from Rent)"),
                valueColor = Color(0xFF92400E)
            )
        }

        if (data.totalDueFormatted.isNotBlank()) {
            HorizontalDivider(color = Color(0xFFE2E8F0))
            KeyValueLedgerRow(
                label = f.label("الإجمالي المستحق", "Total Due"),
                value = data.totalDueFormatted,
                valueColor = Color(0xFF334155)
            )
        }
    }
}

private fun decodeSampledBitmapFile(file: File, targetMaxPx: Int): android.graphics.Bitmap? {
    if (!file.exists() || !file.isFile || file.length() <= 0L) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = computePowerOfTwoSampleSize(bounds.outWidth, bounds.outHeight, targetMaxPx)
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.absolutePath, opts)
}

private fun decodeSampledBitmapBytes(bytes: ByteArray, targetMaxPx: Int): android.graphics.Bitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = computePowerOfTwoSampleSize(bounds.outWidth, bounds.outHeight, targetMaxPx)
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

private fun computePowerOfTwoSampleSize(width: Int, height: Int, targetMaxPx: Int): Int {
    val safeTarget = targetMaxPx.coerceAtLeast(32)
    var sample = 1
    while ((width / sample) > safeTarget * 2 && (height / sample) > safeTarget * 2) {
        sample *= 2
    }
    return sample
}


